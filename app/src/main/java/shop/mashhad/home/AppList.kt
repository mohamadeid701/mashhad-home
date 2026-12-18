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
    val intent: Intent,
)

object AppList {
    fun load(context: Context): List<Launchable> {
        val pm = context.packageManager
        val chosen = LinkedHashMap<String, Pair<ResolveInfo, String>>()
        collect(pm, Intent.CATEGORY_LEANBACK_LAUNCHER, chosen)
        collect(pm, Intent.CATEGORY_LAUNCHER, chosen)
        return chosen.map { (pkg, pair) ->
            val (info, category) = pair
            val activity = info.activityInfo
            Launchable(
                packageName = pkg,
                label = info.loadLabel(pm)?.toString().orEmpty().ifBlank { pkg },
                icon = info.loadIcon(pm),
                intent = Intent(Intent.ACTION_MAIN)
                    .addCategory(category)
                    .setClassName(activity.packageName, activity.name)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.sortedBy { it.label.lowercase() }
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
}
