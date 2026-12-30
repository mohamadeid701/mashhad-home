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

    private companion object {
        const val KEY = "state"
        const val WEATHER = "weather"
    }
}
