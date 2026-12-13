package app.isoprofiles.model

import java.time.ZoneId

/** يعيد رموز أخطاء (تترجمها الواجهة). قائمة فارغة = صالح. */
fun validateProfile(p: Profile): List<String> {
    val e = mutableListOf<String>()
    if (p.name.isBlank() || p.name.length > 60) e += "NAME"
    if (p.networkMode == NetworkMode.APP_PROXY) {
        val px = p.proxy
        if (px == null) {
            e += "PROXY_REQUIRED"
        } else {
            if (px.host.isBlank() || px.host.any { it.isWhitespace() }) e += "PROXY_HOST"
            if (px.port !in 1..65535) e += "PROXY_PORT"
        }
    }
    if (!p.languagesOverride.all { it.isLetter() || it == '-' || it == ',' || it == ' ' }) e += "LANG_FORMAT"
    val c = p.manualCountry.trim()
    if (c.isNotEmpty() && !(c.length == 2 && c.all { it.isLetter() })) e += "COUNTRY_FORMAT"
    val tz = p.manualTimezone.trim()
    if (tz.isNotEmpty() && runCatching { ZoneId.of(tz) }.isFailure) e += "TZ_FORMAT"
    if (p.homeUrl.isNotBlank() && !p.homeUrl.trim().startsWith("https://")) e += "HOME_URL"
    return e
}
