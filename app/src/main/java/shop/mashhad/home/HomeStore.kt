package shop.mashhad.home

import android.content.Context

class HomeStore(context: Context) {
    private val sp = context.getSharedPreferences("home", Context.MODE_PRIVATE)

    // Trial builds are shown to people, so a fresh one opens on Makkah and not on an empty card.
    private val fresh = if (context.packageName.endsWith(".test")) HomeState(countryId = "sa", cityId = "makkah") else HomeState()

    fun load(): HomeState = sp.getString(KEY, null)?.let { HomeState.decode(it) } ?: fresh

    fun save(state: HomeState) {
        sp.edit().putString(KEY, state.encode()).apply()
    }

    /** The last weather answer, kept so the screen has something to show before the next one arrives. */
    fun weather(): Weather.Reading? = Weather.decode(sp.getString(WEATHER, null))

    fun saveWeather(reading: Weather.Reading) {
        sp.edit().putString(WEATHER, reading.encode()).apply()
    }

    /** Which start of the box the start app was last opened for, so it opens once per start and no more. */
    fun lastBoot(): Long = sp.getLong(BOOT, -1L)

    fun saveBoot(id: Long) {
        sp.edit().putLong(BOOT, id).apply()
    }

    /** Whether the first-run question about opening with the box was already asked. */
    fun asked(): Boolean = sp.getBoolean(ASKED, false)

    fun saveAsked() {
        sp.edit().putBoolean(ASKED, true).apply()
    }

    /** The user's own order of the app row, as package names. Apps not named here follow in their usual order. */
    fun appOrder(): List<String> = sp.getString(ORDER, "").orEmpty().split("\n").filter { it.isNotBlank() }

    fun saveAppOrder(order: List<String>) {
        sp.edit().putString(ORDER, order.joinToString("\n")).apply()
    }

    /** What the last start of the box led to: nothing heard, signal heard, opened, or kept from opening. */
    fun bootResult(): Int = sp.getInt(BOOT_RESULT, 0)

    fun saveBootResult(result: Int) {
        sp.edit().putInt(BOOT_RESULT, result).apply()
    }

    companion object {
        const val BOOT_SEEN = 1
        const val BOOT_OPENED = 2
        const val BOOT_BLOCKED = 3
        const val BOOT_BY_SERVICE = 4
        const val BOOT_SERVICE_BLOCKED = 5
        private const val BOOT_RESULT = "boot-result"
        private const val ORDER = "app-order"
        private const val KEY = "state"
        private const val ASKED = "asked-open-at-boot"
        private const val BOOT = "boot"
        private const val WEATHER = "weather"
    }
}
