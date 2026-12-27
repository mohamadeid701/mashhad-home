package shop.mashhad.home

/**
 * Package ids taken from android-tv/max/build.gradle.kts in mohamadeid701/mashhad-tv
 * (applicationId com.mashhadmax.tv, play suffix .play, lab suffix .lab).
 * The older shop.mashhad.tv app is a different product and is not one of these three.
 */
object MaxCatalog {
    const val DOWNLOADER = "com.mashhadmax.tv"
    const val ACTIVITY = "com.mashhadmax.tv.MainActivity"
    const val OFFICIAL_INDEX = "https://mashhadmax.com/download/max/latest.json"

    data class Edition(val packageName: String, val title: String)

    val editions = listOf(
        Edition("com.mashhadmax.tv", "نسخة الدونلودر"),
        Edition("com.mashhadmax.tv.play", "جوجل بلاي"),
        Edition("com.mashhadmax.tv.lab", "التجريبية"),
    )

    val packages = editions.map { it.packageName }.toSet()

    fun titleOf(packageName: String): String =
        editions.firstOrNull { it.packageName == packageName }?.title ?: packageName

    sealed class Action {
        data class Open(val packageName: String) : Action()
        data object Choose : Action()
        data object Download : Action()
    }

    fun decide(installed: List<String>, savedPackage: String): Action {
        val present = editions.map { it.packageName }.filter { it in installed }
        return when {
            present.isEmpty() -> Action.Download
            savedPackage in present -> Action.Open(savedPackage)
            DOWNLOADER in present -> Action.Open(DOWNLOADER)
            present.size == 1 -> Action.Open(present[0])
            else -> Action.Choose
        }
    }

    /** The one edition the app row shows: the saved one, else the first installed in catalog order. */
    fun forRow(installed: List<String>, savedPackage: String): String? {
        val present = editions.map { it.packageName }.filter { it in installed }
        return if (savedPackage in present) savedPackage else present.firstOrNull()
    }

    fun officialApkUrl(json: String): String? {
        val match = URL.find(json)?.groupValues?.get(1) ?: return null
        if (!match.startsWith("https://mashhadmax.com/")) return null
        if (!match.endsWith(".apk")) return null
        return match
    }

    private val URL = Regex("\"url\"\\s*:\\s*\"(https://mashhadmax\\.com/[^\"]+\\.apk)\"")
}
