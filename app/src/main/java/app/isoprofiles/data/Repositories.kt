package app.isoprofiles.data

import android.content.Context
import app.isoprofiles.browser.SiteDataStore
import app.isoprofiles.model.Profile
import app.isoprofiles.model.validateProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

enum class AuditAction {
    PROFILE_CREATE, PROFILE_UPDATE, PROFILE_DELETE, PROFILE_DUPLICATE,
    SESSION_START, SESSION_END, SESSION_BLOCKED, FP_ROTATE,
}

/** يسجّل أكوادًا ثابتة فقط: لا نصوص حرة ولا روابط ولا IP. */
class AuditLogger(
    private val dao: AuditDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    suspend fun log(action: AuditAction, entityId: String? = null, code: String? = null) =
        dao.insert(AuditEntity(ts = clock(), action = action.name, entityId = entityId, code = code))

    suspend fun latest(n: Int) = dao.latest(n)

    suspend fun prune(days: Int) = dao.prune(clock() - days * 86_400_000L)
}

class ProfileRepository(
    private val db: AppDb,
    private val siteData: SiteDataStore,
    private val audit: AuditLogger,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun observeAll(): Flow<List<Profile>> =
        db.profiles().observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun get(id: String): Profile? = db.profiles().get(id)?.toDomain()

    /** مسودة غير محفوظة حتى يضغط المستخدم «حفظ». */
    fun newDraft(): Profile {
        val id = UUID.randomUUID().toString()
        val now = clock()
        return Profile(
            id = id, name = "",
            webProfileName = "p_" + id.replace("-", "").take(16),
            createdAt = now, updatedAt = now,
        )
    }

    fun validate(p: Profile): List<String> = validateProfile(p)

    suspend fun save(p: Profile) {
        val existed = db.profiles().get(p.id) != null
        val clean = p.copy(
            name = p.name.trim(),
            proxy = if (p.networkMode == app.isoprofiles.model.NetworkMode.APP_PROXY) p.proxy else null,
            updatedAt = clock(),
        )
        db.profiles().upsert(clean.toEntity())
        audit.log(if (existed) AuditAction.PROFILE_UPDATE else AuditAction.PROFILE_CREATE, p.id)
    }

    /** ينسخ الإعدادات فقط، لا الكوكيز ولا بيانات المواقع. */
    suspend fun duplicate(id: String) {
        val src = get(id) ?: return
        val d = newDraft()
        val copy = src.copy(
            id = d.id, webProfileName = d.webProfileName,
            name = src.name + " (copy)", createdAt = d.createdAt, updatedAt = d.updatedAt,
        )
        db.profiles().upsert(copy.toEntity())
        audit.log(AuditAction.PROFILE_DUPLICATE, copy.id)
    }

    suspend fun delete(id: String) {
        val p = get(id) ?: return
        db.profiles().delete(id)           // CASCADE يحذف البصمات
        siteData.wipe(p.webProfileName)    // يحذف كوكيز وتخزين الملف
        audit.log(AuditAction.PROFILE_DELETE, id)
    }
}

/** إعدادات عامة غير سرية. */
class SettingsStore(ctx: Context) {
    private val sp = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** عنوان https لخادم echo خاص بك. يعيد JSON: {"ip":"..","country":"DE","tz":"Europe/Berlin"} */
    var echoEndpoint: String
        get() = sp.getString("echo", "") ?: ""
        set(v) = sp.edit().putString("echo", v.trim()).apply()

    var appLock: Boolean
        get() = sp.getBoolean("lock", true)
        set(v) = sp.edit().putBoolean("lock", v).apply()

    var blockScreenshots: Boolean
        get() = sp.getBoolean("shots", true)
        set(v) = sp.edit().putBoolean("shots", v).apply()

    /** "system" أو "ar" أو "en" */
    var language: String
        get() = sp.getString("lang", "system") ?: "system"
        set(v) = sp.edit().putString("lang", v).apply()
}
