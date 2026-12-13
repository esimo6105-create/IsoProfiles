package app.isoprofiles

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.isoprofiles.data.SettingsStore
import app.isoprofiles.ui.AppRoot
import app.isoprofiles.ui.IsoTheme
import app.isoprofiles.ui.LockScreen

class MainActivity : AppCompatActivity() {
    private var unlocked by mutableStateOf(false)
    private lateinit var settings: SettingsStore

    private val vm: AppViewModel by viewModels {
        viewModelFactory { initializer { AppViewModel((application as IsoApp).container) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        settings = (application as IsoApp).container.settings
        if (settings.blockScreenshots) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        }
        setContent {
            IsoTheme {
                if (unlocked) AppRoot(vm) else LockScreen(onUnlock = { requestUnlock() })
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (!unlocked) requestUnlock()
    }

    override fun onStop() {
        super.onStop()
        if (settings.appLock) unlocked = false
    }

    private fun requestUnlock() {
        if (!settings.appLock) { unlocked = true; return }
        val auth = BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        // لا قفل شاشة على الجهاز: لا يمكن فرض القفل، فنفتح (ويُنصح بتفعيل قفل الشاشة)
        if (BiometricManager.from(this).canAuthenticate(auth) != BiometricManager.BIOMETRIC_SUCCESS) {
            unlocked = true
            return
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.unlock_title))
            .setAllowedAuthenticators(auth)
            .build()
        BiometricPrompt(
            this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    unlocked = true
                }
            }
        ).authenticate(info)
    }
}
