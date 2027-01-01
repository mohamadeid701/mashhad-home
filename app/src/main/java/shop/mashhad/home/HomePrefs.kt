package shop.mashhad.home

data class HomeState(
    val showMax: Boolean = true,
    val showPrayer: Boolean = true,
    val cityId: String = "",
    val chosenPackage: String = "",
    val countryId: String = "",
    /** Empty means automatic: the method and asr of the chosen country. */
    val methodId: String = "",
    val asr: String = "",
    /** Empty means the default colours. */
    val paletteId: String = "",
    val lanternsMove: Boolean = true,
    val clock12: Boolean = false,
    /** Days added to the Umm al-Qura date: -1, 0 or 1. */
    val hijriShift: Int = 0,
    /** The ayah and hadith card, or the dhikr arch in the Ramadan look. */
    val showDaily: Boolean = true,
    /** Off means the box asks no weather service at all. */
    val showWeather: Boolean = true,
    /** The app the box opens on after it starts, such as a receiver's satellite channels. Empty: the home screen. */
    val startPackage: String = "",
    /** Whether the launcher fetches its own newer versions. */
    val autoUpdate: Boolean = true,
    /** The Mashhad look over the cinema picture of the Mashhad app instead of the star lattice. */
    val cinema: Boolean = false,
    /** The photograph of the photo look. Empty: it changes with the prayers. */
    val photoId: String = "",
) {
    val palette: Palette get() = Palette.byId(paletteId)

    fun prayerMethod(city: City): PrayerMethod = PrayerMethod.byId(methodId) ?: PrayerMethod.ofCountry(city.countryId)

    fun hanafiAsr(city: City): Boolean = when (asr) {
        HANAFI -> true
        STANDARD -> false
        else -> PrayerMethod.hanafiAsr(city.countryId)
    }

    fun encode(): String = listOf(
        if (showMax) "1" else "0",
        if (showPrayer) "1" else "0",
        cityId,
        chosenPackage,
        countryId,
        methodId,
        asr,
        paletteId,
        if (lanternsMove) "1" else "0",
        if (clock12) "1" else "0",
        hijriShift.toString(),
        if (showDaily) "1" else "0",
        if (showWeather) "1" else "0",
        startPackage,
        if (autoUpdate) "1" else "0",
        if (cinema) "1" else "0",
        photoId,
    ).joinToString("\n")

    companion object {
        const val HANAFI = "hanafi"
        const val STANDARD = "standard"

        fun decode(raw: String?): HomeState {
            if (raw.isNullOrBlank()) return HomeState()
            val p = raw.split("\n")
            val cityId = p.getOrNull(2).orEmpty()
            val countryId = p.getOrNull(4).orEmpty().ifBlank {
                Cities.byId(cityId)?.countryId.orEmpty()
            }
            return HomeState(
                showMax = p.getOrNull(0) != "0",
                showPrayer = p.getOrNull(1) != "0",
                cityId = cityId,
                chosenPackage = p.getOrNull(3).orEmpty(),
                countryId = countryId,
                methodId = p.getOrNull(5).orEmpty(),
                asr = p.getOrNull(6).orEmpty(),
                paletteId = p.getOrNull(7).orEmpty(),
                lanternsMove = p.getOrNull(8) != "0",
                clock12 = p.getOrNull(9) == "1",
                hijriShift = (p.getOrNull(10)?.toIntOrNull() ?: 0).coerceIn(-1, 1),
                showDaily = p.getOrNull(11) != "0",
                showWeather = p.getOrNull(12) != "0",
                startPackage = p.getOrNull(13).orEmpty(),
                autoUpdate = p.getOrNull(14) != "0",
                cinema = p.getOrNull(15) == "1",
                photoId = p.getOrNull(16).orEmpty(),
            )
        }
    }
}