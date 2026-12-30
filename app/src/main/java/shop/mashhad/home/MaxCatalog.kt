package shop.mashhad.home

/**
 * Package ids taken from android-tv/max/build.gradle.kts in mohamadeid701/mashhad-tv
 * (applicationId com.mashhadmax.tv, play suffix .play, lab suffix .lab).
 * The older shop.mashhad.tv app is a different product and is not one of these three.
 */
object MaxCatalog {
    const val PLAY = "com.mashhadmax.tv.play"
    const val DOWNLOADER = "com.mashhadmax.tv"
    const val ACTIVITY = "com.mashhadmax.tv.MainActivity"
    /** The way in for a box with no browser: the Downloader app, with the code of mashhadmax.com/tv (owner, 2026-12-12). */
    const val DOWNLOADER_APP = "com.esaba.downloader"
    const val DOWNLOADER_CODE = "8733861"
    const val SITE = "mashhadmax.com/tv"
    const val OFFICIAL_INDEX = "https://mashhadmax.com/download/max/latest.json"

    data class Edition(val packageName: String, val title: String)

    val editions = listOf(
        // Owner, 2026-12-30: the Google Play edition comes first when it is installed, then the site edition.
        Edition("com.mashhadmax.tv.play", "جوجل بلاي"),
        Edition("com.mashhadmax.tv", "نسخة الموقع"),
        Edition("com.mashhadmax.tv.lab", "التجريبية"),
    )

    val packages = editions.map { it.packageName }.toSet()

    fun titleOf(packageName: String): String =
        editions.firstOrNull { it.packageName == packageName }?.title ?: packageName

    /** The one edition the app row shows: the saved one, else Google Play, else the site edition, else the lab one. */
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
