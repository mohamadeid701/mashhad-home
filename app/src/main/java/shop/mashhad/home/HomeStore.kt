package shop.mashhad.home

import android.content.Context

class HomeStore(context: Context) {
    private val sp = context.getSharedPreferences("home", Context.MODE_PRIVATE)

    fun load(): HomeState = HomeState.decode(sp.getString(KEY, null))

    fun save(state: HomeState) {
        sp.edit().putString(KEY, state.encode()).apply()
    }

    private companion object {
        const val KEY = "state"
    }
}
