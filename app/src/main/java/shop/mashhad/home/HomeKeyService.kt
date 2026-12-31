package shop.mashhad.home

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Many Android TV boxes send the Home button to their own home screen whatever the user chose (the owner's
 * box does, 2026-12-31). This service, which the user turns on by hand in the box's accessibility settings,
 * brings مشهد هوم up instead. The owner approved building it for the trial on 2026-12-31.
 *
 * It does two things and nothing else:
 *  - it sees the Home button, and opens مشهد هوم;
 *  - it sees which app has come to the front, by package name only, and when that is the box's own home
 *    screen it opens مشهد هوم over it. That also covers the start of the box.
 * It cannot read what is on the screen (canRetrieveWindowContent is false), it looks at no other key,
 * and it keeps and sends nothing.
 *
 * Not for a Google Play edition until Google has approved this use.
 */
class HomeKeyService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var lastOpen = -10_000L
    private var boxHomes: Set<String> = emptySet()

    /** The last app seen in front. Null until the box reports the first change. */
    private var front: String? = null

    /** True from the start of the box until the last look, or until the user presses Home. */
    private var starting = false

    override fun onServiceConnected() {
        boxHomes = otherHomes(this)
        // Android starts this service with the box, before or after the box's own home screen is up, and some
        // boxes (the owner's) tell an app nothing else about the start. So it opens مشهد هوم by itself then.
        // Turned on by hand from our own settings, our screen has already been open: nothing to do.
        if (HomeActivity.shown || SystemClock.elapsedRealtime() > START_WINDOW) return
        starting = true
        LOOKS.forEachIndexed { index, at ->
            handler.postDelayed({
                if (starting && uncovered(front, boxHomes, HomeActivity.shown)) openAtStart()
                if (index == LOOKS.lastIndex) {
                    if (starting) HomeStore(this).saveBootResult(if (HomeActivity.shown) HomeStore.BOOT_BY_SERVICE else HomeStore.BOOT_SERVICE_BLOCKED)
                    starting = false
                }
            }, at)
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_HOME) return false
        if (event.action == KeyEvent.ACTION_UP) {
            starting = false
            // Home means our home screen, also when it is the first thing pressed after a start:
            // the app chosen in «ابدأ على» is for the start itself, not for this button.
            HomeStore(this).saveBoot(HomeActivity.bootId(this))
            open()
        }
        return true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val now = event.packageName?.toString() ?: return
        front = now
        if (boxHomes.isEmpty()) boxHomes = otherHomes(this)
        if (now !in boxHomes) return
        if (starting) openAtStart() else open()
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    /**
     * While the box is still starting, its own home screen may come up late and cover the app chosen in
     * «ابدأ على». That choice then counts as not used yet, so the user ends where he asked to start.
     */
    private fun openAtStart() {
        if (HomeActivity.shown) HomeStore(this).saveBoot(-1L)
        open()
    }

    private fun open() {
        val now = SystemClock.elapsedRealtime()
        // One press, or one screen change, opens once.
        if (now - lastOpen < 700L) return
        lastOpen = now
        val home = Intent(this, HomeActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(home)
        } catch (_: RuntimeException) {
            // The box refused. Nothing else to do from here.
        }
    }

    companion object {
        /** Milliseconds after the service starts with the box. Slow boxes bring their own screen up late. */
        private val LOOKS = longArrayOf(500L, 4_000L, 10_000L, 20_000L, 35_000L)

        /** Later than this the service was not started by the box starting. */
        private const val START_WINDOW = 5L * 60 * 1000

        /**
         * Whether مشهد هوم still has to be opened: the box's own screen is in front, or nothing has been
         * reported yet and ours has not been up. Any other app in front was opened by someone: leave it.
         */
        fun uncovered(front: String?, boxHomes: Set<String>, shown: Boolean): Boolean =
            if (front == null) !shown else front in boxHomes

        /** Whether the user has turned the service on in the box's settings. */
        fun enabled(context: Context): Boolean {
            val on = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            val mine = ComponentName(context, HomeKeyService::class.java)
            return on.split(':').any { ComponentName.unflattenFromString(it) == mine }
        }

        /**
         * The packages of the box's own home screens. A settings app that also answers as a home screen
         * (some boxes keep one for the first start) is left alone, or the user could never reach settings.
         */
        fun otherHomes(context: Context): Set<String> {
            val homes = context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            return boxHomes(homes.map { it.activityInfo.packageName }, context.packageName)
        }

        fun boxHomes(packages: List<String>, own: String): Set<String> =
            packages.filter { it != own && !it.contains("settings", ignoreCase = true) && !it.contains("setup", ignoreCase = true) }.toSet()
    }
}
