package app.isoprofiles

import app.isoprofiles.fingerprint.ConsistencyValidator
import app.isoprofiles.fingerprint.ExitGeo
import app.isoprofiles.fingerprint.FpScript
import app.isoprofiles.fingerprint.GeoTable
import app.isoprofiles.fingerprint.HardwareSnapshot
import app.isoprofiles.fingerprint.SessionFingerprintGenerator
import app.isoprofiles.fingerprint.Severity
import app.isoprofiles.model.NetworkMode
import app.isoprofiles.model.Profile
import app.isoprofiles.model.ProxyConfig
import app.isoprofiles.model.ProxyType
import app.isoprofiles.model.validateProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom

private class FakeGeoTable : GeoTable {
    override fun languagesFor(country: String, rnd: SecureRandom) = listOf("de-DE", "de")
}

class ConsistencyValidatorTest {
    private val hw = HardwareSnapshot("TestPhone", "14", 34, 8, 1080, 2400, 2.6f)
    private val geo = ExitGeo("203.0.113.5", "DE", "Europe/Berlin")   // عنوان من نطاق التوثيق
    private val gen = SessionFingerprintGenerator(FakeGeoTable())
    private val v = ConsistencyValidator()
    private val profile = Profile(id = "p1", name = "t", webProfileName = "p_1", createdAt = 0, updatedAt = 0)

    private fun fp() = gen.generate(profile, hw, 130, geo)   // 130 قيمة اختبار

    @Test fun validFingerprintHasNoErrors() {
        val issues = v.validate(fp(), hw, geo, "Europe/Berlin")
        assertTrue(issues.none { it.severity == Severity.ERROR })
    }

    @Test fun hardwareDriftIsRejected() {
        val codes = v.validate(fp(), hw.copy(cores = 4), geo, "Europe/Berlin").map { it.code }
        assertTrue("HW_CHANGED" in codes)
    }

    @Test fun geoMismatchIsRejected() {
        val fr = geo.copy(country = "FR", timezoneId = "Europe/Paris")
        val codes = v.validate(fp(), hw, fr, "Europe/Berlin").map { it.code }
        assertTrue("GEO_MISMATCH" in codes && "TZ_GEO_MISMATCH" in codes)
    }

    @Test fun eachSessionGetsFreshSeedsButSameHardware() {
        val a = fp(); val b = fp()
        assertNotEquals(a.canvasSeed, b.canvasSeed)
        assertNotEquals(a.audioSeed, b.audioSeed)
        assertEquals(a.hardwareHash, b.hardwareHash)
    }

    @Test fun deviceTimezoneDifferenceIsWarningOnly() {
        val issues = v.validate(fp(), hw, geo, "Asia/Riyadh")
        assertTrue(issues.any { it.code == "TZ_PARTIAL" && it.severity == Severity.WARN })
    }

    @Test fun languagesOverrideIsUsed() {
        val f = gen.generate(profile.copy(languagesOverride = "fr-FR, fr"), hw, 130, geo)
        assertEquals(listOf("fr-FR", "fr"), f.languages)
        assertTrue(v.validate(f, hw, geo, "Europe/Berlin").any { it.code == "LANG_GEO_MISMATCH" })
    }

    @Test(expected = IllegalArgumentException::class)
    fun scriptRejectsUnsafeLanguageValues() {
        FpScript.build(fp().copy(languages = listOf("en');x('")))
    }

    @Test fun profileValidation() {
        assertTrue("NAME" in validateProfile(profile.copy(name = " ")))
        assertTrue("PROXY_REQUIRED" in validateProfile(profile))
        val bad = profile.copy(proxy = ProxyConfig(ProxyType.HTTP, "h", 70000))
        assertTrue("PROXY_PORT" in validateProfile(bad))
        val ok = profile.copy(proxy = ProxyConfig(ProxyType.HTTP, "h", 8080))
        assertTrue(validateProfile(ok).isEmpty())
        assertTrue(validateProfile(profile.copy(networkMode = NetworkMode.SYSTEM_VPN)).isEmpty())
        assertTrue("HOME_URL" in validateProfile(ok.copy(homeUrl = "http://x")))
    }
}
