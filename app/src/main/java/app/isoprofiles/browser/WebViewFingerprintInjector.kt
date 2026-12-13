package app.isoprofiles.browser

import android.webkit.WebView
import androidx.webkit.ScriptHandler
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import app.isoprofiles.fingerprint.FpScript
import app.isoprofiles.fingerprint.HardwareSnapshot
import app.isoprofiles.model.FingerprintConfig

/** نقطتا التعديل: إعدادات WebView الأصلية (UA وClient Hints) وسكربت بداية المستند. */
class WebViewFingerprintInjector {

    fun applyNative(wv: WebView, fp: FingerprintConfig, hw: HardwareSnapshot) {
        val s = wv.settings
        s.userAgentString = fp.userAgent
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.allowFileAccess = false
        s.allowContentAccess = false
        s.setGeolocationEnabled(false)

        if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
            // تحقق من الأسماء الدقيقة لهذه الفئات في إصدار androidx.webkit المستخدم
            val brands = fp.uaBrands.map {
                UserAgentMetadata.BrandVersion.Builder()
                    .setBrand(it.brand)
                    .setMajorVersion(it.version)
                    .setFullVersion(it.version + ".0.0.0")
                    .build()
            }
            val md = UserAgentMetadata.Builder()
                .setBrandVersionList(brands)
                .setPlatform("Android")
                .setPlatformVersion(hw.release)
                .setModel(hw.model)
                .setMobile(true)
                .build()
            WebSettingsCompat.setUserAgentMetadata(s, md)
        }
    }

    fun installScripts(wv: WebView, fp: FingerprintConfig): ScriptHandler? {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return null
        return WebViewCompat.addDocumentStartJavaScript(wv, FpScript.build(fp), setOf("*"))
    }
}
