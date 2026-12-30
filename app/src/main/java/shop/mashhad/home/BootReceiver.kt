package shop.mashhad.home

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Opens مشهد هوم after the box boots.
 * A normal app cannot force the manufacturer launcher to stay unset.
 * On Android 10 and later the start is allowed only once the user has turned on
 * «الفتح مع تشغيل البوكس» in settings (the "appear over other apps" permission).
 * The box's own home screen starts first, so ours follows it a moment later.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != QUICKBOOT && action != HTC_QUICKBOOT) return
        val home = Intent(context, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pending = goAsync()
        // The box's own home screen comes up right after boot and would cover ours. Wait for it, then open.
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            open(context, home)
            pending.finish()
        }, WAIT)
    }

    private fun open(context: Context, home: Intent) {
        try {
            context.startActivity(home)
        } catch (_: RuntimeException) {
            // Android 10+ may block a background start. The saved home choices still remain.
        }
    }

    private companion object {
        const val WAIT = 6_000L
        const val QUICKBOOT = "android.intent.action.QUICKBOOT_POWERON"
        const val HTC_QUICKBOOT = "com.htc.intent.action.QUICKBOOT_POWERON"
    }
}
