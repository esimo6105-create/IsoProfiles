package app.isoprofiles.model

import kotlinx.serialization.Serializable

enum class SessionMode { PERSISTENT, EPHEMERAL }
enum class RotationPolicy { PER_SESSION, FIXED }
enum class NetworkMode { APP_PROXY, SYSTEM_VPN }

/** HTTP يشمل وكلاء CONNECT لنفق HTTPS. SOCKS5 بدون مصادقة فقط في هذا الإصدار. */
enum class ProxyType { HTTP, SOCKS5 }

data class ProxyConfig(
    val type: ProxyType,
    val host: String,
    val port: Int,
    val username: String? = null,
    val password: String? = null,
)

/** ملف تعريف: كل الإعدادات القابلة للتعديل من الواجهة. الحقول النصية الفارغة = تلقائي. */
data class Profile(
    val id: String,
    val name: String,
    val notes: String = "",
    val webProfileName: String,
    val sessionMode: SessionMode = SessionMode.EPHEMERAL,
    val rotationPolicy: RotationPolicy = RotationPolicy.PER_SESSION,
    val networkMode: NetworkMode = NetworkMode.APP_PROXY,
    val proxy: ProxyConfig? = null,
    val blockWebRtc: Boolean = true,
    val languagesOverride: String = "",   // مثال: de-DE,de ; فارغ = من بلد الخروج
    val manualCountry: String = "",       // يُستخدم فقط إن لم تُضبط نقطة echo
    val manualTimezone: String = "",
    val homeUrl: String = "",
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
data class UaBrand(val brand: String, val version: String)

@Serializable
data class FingerprintConfig(
    val id: String,
    val profileId: String,
    val seed: Long,
    val createdAt: Long,
    val userAgent: String,
    val chromeMajor: Int,
    val uaBrands: List<UaBrand>,
    val languages: List<String>,
    val timezoneId: String,
    val geoCountry: String,
    val canvasSeed: Long,
    val audioSeed: Long,
    val webrtcBlocked: Boolean,
    val hardwareHash: String,   // بصمة القيم التي لا نغيّرها
)
