package shop.mashhad.home

data class HomeState(
    val showMax: Boolean = true,
    val showPrayer: Boolean = true,
    val cityId: String = "",
    val chosenPackage: String = "",
    val countryId: String = "",
) {
    fun encode(): String = listOf(
        if (showMax) "1" else "0",
        if (showPrayer) "1" else "0",
        cityId,
        chosenPackage,
        countryId,
    ).joinToString("\n")

    companion object {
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
            )
        }
    }
}