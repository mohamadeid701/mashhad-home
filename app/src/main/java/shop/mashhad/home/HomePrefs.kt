package shop.mashhad.home

data class HomeState(
    val showMax: Boolean = true,
    val showPrayer: Boolean = true,
    val cityId: String = "",
    val chosenPackage: String = "",
) {
    fun encode(): String = listOf(
        if (showMax) "1" else "0",
        if (showPrayer) "1" else "0",
        cityId,
        chosenPackage,
    ).joinToString("\n")

    companion object {
        fun decode(raw: String?): HomeState {
            if (raw.isNullOrBlank()) return HomeState()
            val p = raw.split("\n")
            return HomeState(
                showMax = p.getOrNull(0) != "0",
                showPrayer = p.getOrNull(1) != "0",
                cityId = p.getOrNull(2).orEmpty(),
                chosenPackage = p.getOrNull(3).orEmpty(),
            )
        }
    }
}
