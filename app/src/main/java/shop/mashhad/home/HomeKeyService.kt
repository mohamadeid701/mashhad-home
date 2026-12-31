package shop.mashhad.home

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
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
    private var lastOpen = 0L
    private var boxHomes: Set<String> = emptySet()

    override fun onServiceConnected() {
        boxHomes = otherHomes(this)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_HOME) return false
        if (event.action == KeyEvent.ACTION_UP) open()
        return true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val front = event.packageName?.toString() ?: return
        if (front in boxHomes) open()
    }

    override fun onInterrupt() = Unit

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
