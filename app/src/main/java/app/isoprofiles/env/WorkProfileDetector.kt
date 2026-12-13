package app.isoprofiles.env

import android.content.Context
import android.os.Build
import android.os.UserManager

enum class IsolationState { MANAGED_PROFILE, MAIN_PROFILE, UNKNOWN }

class WorkProfileDetector(private val ctx: Context) {
    /** للتنبيه فقط. لا نستخدم واجهات مخفية، فنُرجع UNKNOWN قبل Android 11. */
    fun detect(): IsolationState {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return IsolationState.UNKNOWN
        val um = ctx.getSystemService(Context.USER_SERVICE) as UserManager
        return if (um.isManagedProfile) IsolationState.MANAGED_PROFILE else IsolationState.MAIN_PROFILE
    }
}
