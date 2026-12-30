package shop.mashhad.home

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable

data class Launchable(
    val packageName: String,
    val label: String,
    val icon: Drawable,
    /** The wide TV picture of an app, when it ships one. */
    val banner: Drawable?,
    val intent: Intent,
)

object AppList {
    private var cachedFor: String? = null
    private var cached: List<Launchable> = emptyList()

    /**
     * The apps with their pictures. Loading the pictures is the slow part on a weak box, so the list is
     * kept until an app is installed, removed or updated.
     */
    fun load(context: Context): List<Launchable> {
        val key = fingerprint(context)
        if (key != cachedFor) {
            cached = read(context)
            cachedFor = key
        }
        return cached
    }

    private fun read(context: Context): List<Launchable> {
        val pm = context.packageManager
        return find(pm).map { (pkg, pair) ->
            val (info, category) = pair
            val activity = info.activityInfo
            Launchable(
                packageName = pkg,
                label = info.loadLabel(pm)?.toString().orEmpty().ifBlank { pkg },
                icon = info.loadIcon(pm),
                banner = activity.loadBanner(pm),
                intent = Intent(Intent.ACTION_MAIN)
                    .addCategory(category)
                    .setClassName(activity.packageName, activity.name)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.sortedBy { it.label.lowercase() }
    }

    /**
     * Changes when an app is installed, removed, or updated (an update moves its APK path).
     * It loads no icons, so it is cheap enough to check on every return to the home screen.
     */
    fun fingerprint(context: Context): String =
        find(context.packageManager)
            .map { (pkg, pair) -> "$pkg/${pair.first.activityInfo.name}@${pair.first.activityInfo.applicationInfo?.sourceDir}" }
            .sorted()
            .joinToString("|")

    private fun find(pm: PackageManager): Map<String, Pair<ResolveInfo, String>> {
        val chosen = LinkedHashMap<String, Pair<ResolveInfo, String>>()
        collect(pm, Intent.CATEGORY_LEANBACK_LAUNCHER, chosen)
        collect(pm, Intent.CATEGORY_LAUNCHER, chosen)
        return chosen
    }

    private fun collect(
        pm: PackageManager,
        category: String,
        into: MutableMap<String, Pair<ResolveInfo, String>>,
    ) {
        val query = Intent(Intent.ACTION_MAIN).addCategory(category)
        @Suppress("DEPRECATION")
        val found = pm.queryIntentActivities(query, 0)
        for (info in found) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg !in into) into[pkg] = info to category
        }
    }

    /**
     * Whether an app looks like the live TV app of a satellite receiver (often called DTV).
     * Only a guess from its name, used to list such apps first; the user makes the choice.
     */
    fun looksLikeLiveTv(packageName: String, label: String): Boolean {
        val text = "$packageName $label".lowercase()
        return LIVE_TV.any { it in text }
    }

    private val LIVE_TV = listOf("dtv", "dvb", "livetv", "live tv", "live channels", "tvinput", "satellite", "قنوات", "البث المباشر", "تلفزيون", "ستلايت", "دش")
}
