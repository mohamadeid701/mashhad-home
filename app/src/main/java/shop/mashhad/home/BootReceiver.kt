package shop.mashhad.home

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Opens مشهد هوم after the box boots.
 * A normal app cannot force the manufacturer launcher to stay unset.
 * This is the furthest a sideloaded launcher can go without system rights.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != QUICKBOOT && action != HTC_QUICKBOOT) return
        val home = Intent(context, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(home)
        } catch (_: RuntimeException) {
            // Android 10+ may block a background start. The saved home choices still remain.
        }
    }

    private companion object {
        const val QUICKBOOT = "android.intent.action.QUICKBOOT_POWERON"
        const val HTC_QUICKBOOT = "com.htc.intent.action.QUICKBOOT_POWERON"
    }
}
