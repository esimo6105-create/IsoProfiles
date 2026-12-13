package app.isoprofiles.browser

import android.content.Context
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.GeolocationPermissions
import android.webkit.HttpAuthHandler
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProfileStore
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import app.isoprofiles.fingerprint.HardwareSnapshot
import app.isoprofiles.model.FingerprintConfig
import app.isoprofiles.model.Profile
import app.isoprofiles.model.ProxyConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

data class SessionRequest(
    val profile: Profile,
    val fingerprint: FingerprintConfig,
    val hardware: HardwareSnapshot,
    val proxy: ProxyConfig?,
    val ephemeral: Boolean,
)

interface BrowserSession {
    val view: View
    val url: StateFlow<String>
    fun load(url: String)
    fun goBack(): Boolean
    fun reload()
    suspend fun close(wipe: Boolean)
}

interface BrowserEngine {
    suspend fun open(ctx: Context, req: SessionRequest): BrowserSession
}

interface SiteDataStore {
    /** يحذف كوكيز وتخزين ملف WebView. يفشل إن كان قيد الاستخدام. */
    suspend fun wipe(webProfileName: String): Boolean
}

/** محرك MVP على WebView. يمكن استبداله لاحقًا بمحرك Chromium مخصص خلف الواجهة نفسها. */
class WebViewEngine : BrowserEngine, SiteDataStore {
    private val injector = WebViewFingerprintInjector()

    override suspend fun open(ctx: Context, req: SessionRequest): BrowserSession =
        withContext(Dispatchers.Main) {
            // فشل مغلق: بدون عزل تخزين وحقن عند بداية المستند لا نفتح الجلسة
            check(
                WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) &&
                    WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
            ) { "WEBVIEW_TOO_OLD" }

            val name = if (req.ephemeral) "e_" + req.fingerprint.id.replace("-", "").take(16)
            else req.profile.webProfileName

            val app = ctx.applicationContext
            ProfileStore.getInstance().getOrCreateProfile(name)
            val wv = WebView(app)
            WebViewCompat.setProfile(wv, name)            // قبل أي تحميل
            WebView.setWebContentsDebuggingEnabled(false)
            injector.applyNative(wv, req.fingerprint, req.hardware)
            val handle = injector.installScripts(wv, req.fingerprint)

            val loader = WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(app))
                .build()
            val url = MutableStateFlow("")
            wv.webViewClient = IsoClient(req.proxy, loader) { url.value = it }
            wv.webChromeClient = DenyAllChromeClient()
            WebViewSession(wv, handle, url, name, req.ephemeral, this@WebViewEngine)
        }

    override suspend fun wipe(webProfileName: String): Boolean = withContext(Dispatchers.Main) {
        runCatching { ProfileStore.getInstance().deleteProfile(webProfileName) }.getOrDefault(false)
    }
}

class WebViewSession(
    private val wv: WebView,
    private val script: ScriptHandler?,
    override val url: StateFlow<String>,
    private val webProfile: String,
    private val ephemeral: Boolean,
    private val store: SiteDataStore,
) : BrowserSession {
    override val view: View get() = wv

    override fun load(url: String) {
        val scheme = Uri.parse(url).scheme
        if (scheme == "https") wv.loadUrl(url)      // HTTPS فقط
    }

    override fun goBack(): Boolean {
        if (!wv.canGoBack()) return false
        wv.goBack()
        return true
    }

    override fun reload() = wv.reload()

    override suspend fun close(wipe: Boolean) {
        withContext(Dispatchers.Main) {
            script?.remove()
            wv.stopLoading()
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.destroy()
        }
        if (ephemeral || wipe) store.wipe(webProfile)
    }
}

private class IsoClient(
    private val proxy: ProxyConfig?,
    private val loader: WebViewAssetLoader,
    private val onUrl: (String) -> Unit,
) : WebViewClient() {

    // صفحة التشخيص المحلية: https://appassets.androidplatform.net/assets/diag.html
    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
        loader.shouldInterceptRequest(request.url)

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
        request.url.scheme != "https"            // نمنع http: وintent: وfile: وغيرها

    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) = onUrl(url)

    override fun onReceivedHttpAuthRequest(view: WebView, handler: HttpAuthHandler, host: String, realm: String) {
        val p = proxy
        val user = p?.username
        // مصادقة الوكيل فقط (تحقق من السلوك مع وكيل HTTP حقيقي). غير ذلك: إلغاء.
        if (p != null && !user.isNullOrBlank() && host == p.host) {
            handler.proceed(user, p.password.orEmpty())
        } else {
            handler.cancel()
        }
    }
}

private class DenyAllChromeClient : WebChromeClient() {
    override fun onPermissionRequest(request: PermissionRequest) = request.deny()

    override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) =
        callback.invoke(origin, false, false)
}
