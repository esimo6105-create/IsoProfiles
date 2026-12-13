package app.isoprofiles.browser

import android.content.Context
import androidx.webkit.WebViewCompat
import app.isoprofiles.data.AuditAction
import app.isoprofiles.data.AuditLogger
import app.isoprofiles.data.FingerprintDao
import app.isoprofiles.data.FingerprintEntity
import app.isoprofiles.data.ProfileRepository
import app.isoprofiles.fingerprint.ConsistencyValidator
import app.isoprofiles.fingerprint.ExitGeo
import app.isoprofiles.fingerprint.HardwareSnapshot
import app.isoprofiles.fingerprint.Issue
import app.isoprofiles.fingerprint.SessionFingerprintGenerator
import app.isoprofiles.fingerprint.Severity
import app.isoprofiles.model.FingerprintConfig
import app.isoprofiles.model.NetworkMode
import app.isoprofiles.model.Profile
import app.isoprofiles.model.ProxyConfig
import app.isoprofiles.model.ProxyType
import app.isoprofiles.model.RotationPolicy
import app.isoprofiles.model.SessionMode
import app.isoprofiles.net.ExitProbe
import app.isoprofiles.net.ProxyManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.util.TimeZone

sealed interface SessionState {
    data object Idle : SessionState
    data object Starting : SessionState
    data class Running(
        val session: BrowserSession,
        val profile: Profile,
        val fp: FingerprintConfig,
        val issues: List<Issue>,
    ) : SessionState
    data class Failed(val code: String) : SessionState
}

/** ينسّق: شبكة (فشل مغلق) ثم بصمة ثم تحقق اتساق ثم فتح الجلسة. ملف واحد في كل مرة. */
class SessionController(
    private val ctx: Context,
    private val profiles: ProfileRepository,
    private val proxyManager: ProxyManager,
    private val probe: ExitProbe,
    private val fpDao: FingerprintDao,
    private val validator: ConsistencyValidator,
    private val engine: BrowserEngine,
    private val audit: AuditLogger,
    private val salt: ByteArray,
) {
    private val generator = SessionFingerprintGenerator()
    private val _state = MutableStateFlow<SessionState>(SessionState.Idle)
    val state: StateFlow<SessionState> = _state

    private var current: BrowserSession? = null
    private var currentId: String? = null
    private var lastExitHash: String? = null          // في الذاكرة فقط

    suspend fun start(profileId: String) {
        val s = _state.value
        if (s is SessionState.Starting || s is SessionState.Running) return
        _state.value = SessionState.Starting
        _state.value = try {
            doStart(profileId)
        } catch (e: IllegalStateException) {
            fail(profileId, e.message ?: "INTERNAL")
        } catch (e: Exception) {
            fail(profileId, "INTERNAL")
        }
    }

    suspend fun stop(wipe: Boolean) {
        val s = current ?: return
        s.close(wipe)
        proxyManager.clear()
        audit.log(AuditAction.SESSION_END, currentId)
        current = null
        currentId = null
        _state.value = SessionState.Idle
    }

    fun dismissError() {
        if (_state.value is SessionState.Failed) _state.value = SessionState.Idle
    }

    private suspend fun doStart(id: String): SessionState {
        val p = profiles.get(id) ?: return fail(id, "NO_PROFILE")
        val hw = HardwareSnapshot.read(ctx)
        val major = WebViewCompat.getCurrentWebViewPackage(ctx)?.versionName
            ?.substringBefore('.')?.toIntOrNull() ?: return fail(id, "NO_WEBVIEW")

        // 1) الشبكة: فشل مغلق
        var proxy: ProxyConfig? = null
        if (p.networkMode == NetworkMode.APP_PROXY) {
            proxy = p.proxy ?: return fail(id, "NO_PROXY")
            if (proxy.type == ProxyType.SOCKS5 && !proxy.username.isNullOrBlank()) {
                return fail(id, "SOCKS_AUTH_UNSUPPORTED")   // يحتاج جسرًا محليًا (غير منفذ)
            }
        }
        val exit = probe.probe(proxy)
        if (!exit.ok) return fail(id, "PROXY_TEST_FAILED")

        val country = exit.country ?: p.manualCountry.trim().uppercase().ifEmpty { null }
            ?: return fail(id, "NO_GEO")
        val tz = exit.timezoneId ?: p.manualTimezone.trim().ifEmpty { null }
            ?: return fail(id, "NO_GEO")
        val verified = exit.country != null && exit.timezoneId != null

        if (proxy != null) {
            if (!proxyManager.apply(proxy)) return fail(id, "PROXY_APPLY_FAILED")
        } else {
            proxyManager.clear()
        }
        val geo = ExitGeo(exit.ip.orEmpty(), country, tz)

        // 2) البصمة: جديدة لكل جلسة، أو ثابتة (FIXED) ما دام كل شيء مطابقًا
        val cur = fpDao.current(id)?.let { Json.decodeFromString<FingerprintConfig>(it.configJson) }
        val override = p.languagesOverride.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val reuse = p.rotationPolicy == RotationPolicy.FIXED && cur != null &&
            cur.geoCountry.equals(geo.country, true) && cur.timezoneId == geo.timezoneId &&
            cur.hardwareHash == hw.hash() && cur.chromeMajor == major &&
            cur.webrtcBlocked == p.blockWebRtc && (override.isEmpty() || cur.languages == override)
        val fp = if (reuse && cur != null) cur else generator.generate(p, hw, major, geo).also {
            fpDao.makeCurrent(FingerprintEntity(it.id, id, it.seed, Json.encodeToString(it), true, it.createdAt))
            audit.log(AuditAction.FP_ROTATE, id)
        }

        // 3) الاتساق
        val issues = validator.validate(fp, hw, geo, TimeZone.getDefault().id).toMutableList()
        if (!verified) issues += Issue("GEO_UNVERIFIED", Severity.WARN)
        if (issues.any { it.severity == Severity.ERROR }) {
            proxyManager.clear()
            return fail(id, "FP_INCONSISTENT")
        }

        // 4) IP أُعيد استخدامه؟ بصمة جديدة مع IP قديم تربط الجلستين
        if (exit.ip != null) {
            val h = hash(exit.ip)
            if (h == lastExitHash) issues += Issue("IP_REUSED", Severity.WARN)
            lastExitHash = h
        }

        // 5) فتح الجلسة
        val session = engine.open(ctx, SessionRequest(p, fp, hw, proxy, p.sessionMode == SessionMode.EPHEMERAL))
        current = session
        currentId = id
        audit.log(AuditAction.SESSION_START, id)
        return SessionState.Running(session, p, fp, issues)
    }

    private suspend fun fail(id: String, code: String): SessionState {
        proxyManager.clear()
        audit.log(AuditAction.SESSION_BLOCKED, id, code)
        return SessionState.Failed(code)
    }

    private fun hash(ip: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt)
        return md.digest(ip.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
