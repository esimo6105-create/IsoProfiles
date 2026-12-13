package app.isoprofiles.fingerprint

import android.content.Context
import android.os.Build
import app.isoprofiles.model.FingerprintConfig
import app.isoprofiles.model.Profile
import app.isoprofiles.model.UaBrand
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

/** القيم الحقيقية للجهاز. لا نغيّرها أبدًا. */
data class HardwareSnapshot(
    val model: String, val release: String, val sdk: Int, val cores: Int,
    val shortSidePx: Int, val longSidePx: Int, val density: Float,
) {
    fun hash(): String {
        val s = listOf(model, release, sdk, cores, shortSidePx, longSidePx, density).joinToString("|")
        return MessageDigest.getInstance("SHA-256").digest(s.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    companion object {
        fun read(ctx: Context): HardwareSnapshot {
            val dm = ctx.resources.displayMetrics
            return HardwareSnapshot(
                model = Build.MODEL, release = Build.VERSION.RELEASE, sdk = Build.VERSION.SDK_INT,
                cores = Runtime.getRuntime().availableProcessors(),
                shortSidePx = minOf(dm.widthPixels, dm.heightPixels),   // ثابتان مع التدوير
                longSidePx = maxOf(dm.widthPixels, dm.heightPixels),
                density = dm.density,
            )
        }
    }
}

/** جغرافيا الخروج: من خادم echo، أو يدويًا من إعدادات الملف. */
data class ExitGeo(val ip: String, val country: String, val timezoneId: String)

interface GeoTable {
    fun languagesFor(country: String, rnd: SecureRandom): List<String>
}

/** جدول محلي مبسّط: بلد -> قوائم لغات شائعة. وسّعه حسب حاجتك. */
object SimpleGeoTable : GeoTable {
    private val table: Map<String, List<List<String>>> = mapOf(
        "US" to listOf(listOf("en-US", "en")),
        "GB" to listOf(listOf("en-GB", "en")),
        "CA" to listOf(listOf("en-CA", "en"), listOf("fr-CA", "fr")),
        "AU" to listOf(listOf("en-AU", "en")),
        "DE" to listOf(listOf("de-DE", "de"), listOf("de-DE", "de", "en-US", "en")),
        "FR" to listOf(listOf("fr-FR", "fr")),
        "ES" to listOf(listOf("es-ES", "es")),
        "IT" to listOf(listOf("it-IT", "it")),
        "NL" to listOf(listOf("nl-NL", "nl")),
        "PL" to listOf(listOf("pl-PL", "pl")),
        "SE" to listOf(listOf("sv-SE", "sv")),
        "TR" to listOf(listOf("tr-TR", "tr")),
        "RU" to listOf(listOf("ru-RU", "ru")),
        "BR" to listOf(listOf("pt-BR", "pt")),
        "JP" to listOf(listOf("ja-JP", "ja")),
        "IN" to listOf(listOf("en-IN", "en"), listOf("hi-IN", "hi", "en-IN", "en")),
        "SA" to listOf(listOf("ar-SA", "ar")),
        "AE" to listOf(listOf("ar-AE", "ar"), listOf("en-AE", "en")),
        "EG" to listOf(listOf("ar-EG", "ar")),
    )

    override fun languagesFor(country: String, rnd: SecureRandom): List<String> {
        val opts = table[country.uppercase()] ?: listOf(listOf("en-US", "en"))
        return opts[rnd.nextInt(opts.size)]
    }
}

object UaBuilder {
    // الصيغة المختصرة لـ Chrome على أندرويد. تحقق من شكلها الحالي في وثائق Chrome قبل الاعتماد.
    // الطراز والإصدار الحقيقيان يخرجان عبر Client Hints فقط، وهما حقيقيان لأن العتاد ثابت.
    fun reducedChromeAndroid(major: Int) =
        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/$major.0.0.0 Mobile Safari/537.36"
}

class SessionFingerprintGenerator(
    private val geoTable: GeoTable = SimpleGeoTable,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** webViewMajor = إصدار WebView الحقيقي المثبّت (لا نخترع رقمًا). */
    fun generate(p: Profile, hw: HardwareSnapshot, webViewMajor: Int, geo: ExitGeo): FingerprintConfig {
        val r = SecureRandom()
        val grease = listOf("Not.A/Brand", "Not)A;Brand", "Not_A Brand")[r.nextInt(3)]
        val v = webViewMajor.toString()
        val override = p.languagesOverride.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        return FingerprintConfig(
            id = UUID.randomUUID().toString(), profileId = p.id,
            seed = r.nextLong(), createdAt = clock(),
            userAgent = UaBuilder.reducedChromeAndroid(webViewMajor), chromeMajor = webViewMajor,
            // الصيغة الدقيقة لـ GREASE تتبع خوارزمية Chromium؛ راجعها قبل الإطلاق
            uaBrands = listOf(UaBrand("Chromium", v), UaBrand("Google Chrome", v), UaBrand(grease, "24")),
            languages = override.ifEmpty { geoTable.languagesFor(geo.country, r) },
            timezoneId = geo.timezoneId, geoCountry = geo.country.uppercase(),
            canvasSeed = r.nextLong(), audioSeed = r.nextLong(),
            webrtcBlocked = p.blockWebRtc, hardwareHash = hw.hash(),
        )
    }
}

enum class Severity { ERROR, WARN }
data class Issue(val code: String, val severity: Severity)

class ConsistencyValidator {
    fun validate(fp: FingerprintConfig, hw: HardwareSnapshot, geo: ExitGeo, deviceTz: String): List<Issue> {
        val out = mutableListOf<Issue>()
        fun add(code: String, s: Severity) { out += Issue(code, s) }

        if (fp.hardwareHash != hw.hash()) add("HW_CHANGED", Severity.ERROR)
        if (!fp.userAgent.contains("Chrome/${fp.chromeMajor}.")) add("UA_VERSION_MISMATCH", Severity.ERROR)
        if (fp.uaBrands.none { it.version == fp.chromeMajor.toString() }) add("CH_BRAND_MISSING", Severity.ERROR)
        if (fp.languages.isEmpty()) add("LANG_EMPTY", Severity.ERROR)
        if (!fp.geoCountry.equals(geo.country, true)) add("GEO_MISMATCH", Severity.ERROR)
        if (fp.timezoneId != geo.timezoneId) add("TZ_GEO_MISMATCH", Severity.ERROR)

        // قيود WebView المعروفة وعدم تطابق إعدادات المستخدم: تحذير لا منع
        if (fp.timezoneId != deviceTz) add("TZ_PARTIAL", Severity.WARN)
        val sys = java.util.Locale.getDefault().toLanguageTag()
        val first = fp.languages.firstOrNull().orEmpty()
        if (!first.substringBefore('-').equals(sys.substringBefore('-'), true)) add("LANG_HEADER", Severity.WARN)
        val region = first.substringAfter('-', "").uppercase()
        if (region.isNotEmpty() && region != fp.geoCountry.uppercase()) add("LANG_GEO_MISMATCH", Severity.WARN)
        return out
    }
}
