package app.isoprofiles

import android.content.Context
import app.isoprofiles.browser.SessionController
import app.isoprofiles.browser.WebViewEngine
import app.isoprofiles.data.AuditLogger
import app.isoprofiles.data.KeystoreManager
import app.isoprofiles.data.ProfileRepository
import app.isoprofiles.data.SecretStore
import app.isoprofiles.data.SettingsStore
import app.isoprofiles.data.buildDb
import app.isoprofiles.env.WorkProfileDetector
import app.isoprofiles.fingerprint.ConsistencyValidator
import app.isoprofiles.net.AutoExitProbe
import app.isoprofiles.net.ExitProbe
import app.isoprofiles.net.ProxyManager
import app.isoprofiles.net.WebViewProxyManager

/** DI يدوي بسيط. */
class AppContainer(ctx: Context) {
    private val app = ctx.applicationContext
    val settings = SettingsStore(app)
    private val secrets = SecretStore(app, KeystoreManager())
    val db = buildDb(app, secrets.dbPassphrase())
    val audit = AuditLogger(db.audit())
    val engine = WebViewEngine()
    val profiles = ProfileRepository(db, engine, audit)
    val probe: ExitProbe = AutoExitProbe(settings)
    val proxyManager: ProxyManager = WebViewProxyManager()
    val detector = WorkProfileDetector(app)
    val sessions = SessionController(
        app, profiles, proxyManager, probe, db.fingerprints(),
        ConsistencyValidator(), engine, audit, secrets.ipSalt(),
    )
}
