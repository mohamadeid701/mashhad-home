package shop.mashhad.home

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper

/**
 * Opens مشهد هوم after the box boots.
 * A normal app cannot force the manufacturer launcher to stay unset.
 * On Android 10 and later the start is allowed only once the user has turned on
 * «الفتح مع تشغيل البوكس» in settings (the "appear over other apps" permission).
 *
 * It opens early, so the box's own home screen shows as briefly as possible. A slow box may bring that
 * screen up later and cover ours, so it looks again a few times and reopens if ours is not in front.
 * It stops as soon as the user presses anything: the user is never fought over the screen.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        // After the launcher has updated itself Android closes it, so it comes back the same way.
        if (action != Intent.ACTION_BOOT_COMPLETED && action != QUICKBOOT && action != HTC_QUICKBOOT && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val app = context.applicationContext
        // The Home-button service opens the launcher at the start by itself. Two openers would fight.
        if (HomeKeyService.enabled(app) && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        HomeActivity.userActed = false
        HomeActivity.handedOver = false
        // Held open until the last look: once released, Android may freeze the app while it is covered.
        val store = HomeStore(app)
        val boot = action != Intent.ACTION_MY_PACKAGE_REPLACED
        if (boot) store.saveBootResult(HomeStore.BOOT_SEEN)
        val pending = goAsync()
        val handler = Handler(Looper.getMainLooper())
        LOOKS.forEachIndexed { index, at ->
            handler.postDelayed({
                if (!HomeActivity.userActed && !HomeActivity.inFront && !HomeActivity.handedOver) open(app)
                if (index == LOOKS.lastIndex) {
                    // Read back in settings: whether the box let us through.
                    if (boot && !HomeActivity.userActed) store.saveBootResult(if (HomeActivity.shown) HomeStore.BOOT_OPENED else HomeStore.BOOT_BLOCKED)
                    pending.finish()
                }
            }, at)
        }
    }

    private fun open(context: Context) {
        val home = Intent(context, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(home)
        } catch (_: RuntimeException) {
            // Android 10+ may block a background start. The saved home choices still remain.
        }
    }

    private companion object {
        /** Milliseconds after the boot signal. The last one stays well under the half minute Android allows. */
        val LOOKS = longArrayOf(1_000L, 6_000L, 12_000L, 25_000L)
        const val QUICKBOOT = "android.intent.action.QUICKBOOT_POWERON"
        const val HTC_QUICKBOOT = "com.htc.intent.action.QUICKBOOT_POWERON"
    }
}
