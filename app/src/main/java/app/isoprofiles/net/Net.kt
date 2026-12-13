package app.isoprofiles.net

import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import app.isoprofiles.data.SettingsStore
import app.isoprofiles.model.ProxyConfig
import app.isoprofiles.model.ProxyType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.Authenticator
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.net.Socket
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import androidx.webkit.ProxyConfig as WkProxyConfig

data class ExitProbeResult(val ok: Boolean, val ip: String?, val country: String?, val timezoneId: String?)

interface ExitProbe {
    suspend fun probe(cfg: ProxyConfig?): ExitProbeResult
}

@Serializable
private data class EchoResponse(val ip: String = "", val country: String = "", val tz: String = "")

/**
 * إن ضُبطت نقطة echo (https، خادمك أنت) نجلب IP والبلد والمنطقة الزمنية عبر الوكيل.
 * وإلا نكتفي بفحص إمكانية الوصول للوكيل، وتُؤخذ الجغرافيا يدويًا من إعدادات الملف.
 */
class AutoExitProbe(private val settings: SettingsStore) : ExitProbe {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun probe(cfg: ProxyConfig?): ExitProbeResult = withContext(Dispatchers.IO) {
        val endpoint = settings.echoEndpoint.trim()
        if (endpoint.isEmpty()) return@withContext reachability(cfg)
        if (!endpoint.startsWith("https://")) return@withContext ExitProbeResult(false, null, null, null)
        runCatching { echo(endpoint, cfg) }.getOrElse { ExitProbeResult(false, null, null, null) }
    }

    private fun reachability(cfg: ProxyConfig?): ExitProbeResult {
        if (cfg == null) return ExitProbeResult(true, null, null, null)
        return runCatching {
            Socket().use { it.connect(InetSocketAddress(cfg.host, cfg.port), 5_000) }
            ExitProbeResult(true, null, null, null)
        }.getOrElse { ExitProbeResult(false, null, null, null) }
    }

    private fun echo(endpoint: String, cfg: ProxyConfig?): ExitProbeResult {
        val b = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
        if (cfg != null) {
            val type = if (cfg.type == ProxyType.SOCKS5) Proxy.Type.SOCKS else Proxy.Type.HTTP
            b.proxy(Proxy(type, InetSocketAddress.createUnresolved(cfg.host, cfg.port)))
            val user = cfg.username
            if (!user.isNullOrBlank() && cfg.type == ProxyType.HTTP) {
                val pass = cfg.password.orEmpty()
                b.proxyAuthenticator { _, response ->
                    response.request.newBuilder()
                        .header("Proxy-Authorization", Credentials.basic(user, pass)).build()
                }
            }
            // SOCKS5 بمصادقة غير مدعوم في هذا الإصدار (يمنعه SessionController قبل الوصول إلى هنا)
        }
        b.build().newCall(Request.Builder().url(endpoint).build()).execute().use { r ->
            if (!r.isSuccessful) return ExitProbeResult(false, null, null, null)
            val e = json.decodeFromString<EchoResponse>(r.body?.string().orEmpty())
            if (e.ip.isBlank()) return ExitProbeResult(false, null, null, null)
            return ExitProbeResult(true, e.ip, e.country.ifBlank { null }, e.tz.ifBlank { null })
        }
    }
}

interface ProxyManager {
    suspend fun apply(cfg: ProxyConfig): Boolean
    suspend fun clear()
}

/** ProxyController يعمل على مستوى العملية كلها، لذلك نشغّل ملفًا واحدًا في كل مرة. */
class WebViewProxyManager : ProxyManager {
    private val direct = Executor { it.run() }

    override suspend fun apply(cfg: ProxyConfig): Boolean {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) return false
        val scheme = if (cfg.type == ProxyType.SOCKS5) "socks5" else "http"   // تحقق من دعم socks5 في إصدار المكتبة
        return try {
            // بلا addDirect(): لا رجوع للاتصال المباشر إن فشل الوكيل. يُتحقق منه في اختبار التسرب.
            val wk = WkProxyConfig.Builder().addProxyRule(scheme + "://" + cfg.host + ":" + cfg.port).build()
            suspendCoroutine { cont ->
                ProxyController.getInstance().setProxyOverride(wk, direct) { cont.resume(true) }
            }
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    override suspend fun clear() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) return
        suspendCoroutine<Unit> { cont ->
            ProxyController.getInstance().clearProxyOverride(direct) { cont.resume(Unit) }
        }
    }
}
