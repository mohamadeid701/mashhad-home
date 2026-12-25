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
) {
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
            )
        }
    }
}