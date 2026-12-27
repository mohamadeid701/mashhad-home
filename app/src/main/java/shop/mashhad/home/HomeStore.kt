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

    private companion object {
        const val KEY = "state"
    }
}
