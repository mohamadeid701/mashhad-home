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

    private companion object {
        const val KEY = "state"
        const val ASKED = "asked-open-at-boot"
        const val BOOT = "boot"
        const val WEATHER = "weather"
    }
}
