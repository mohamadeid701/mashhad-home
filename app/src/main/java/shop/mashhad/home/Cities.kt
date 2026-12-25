package shop.mashhad.home

import java.time.DateTimeException
import java.time.ZoneId

data class City(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val zone: String,
    val countryId: String,
    val countryName: String,
) {
    /** An old box may not know a newer zone name. Its own clock is then the best guess. */
    fun zoneId(): ZoneId = try {
        ZoneId.of(zone)
    } catch (_: DateTimeException) {
        ZoneId.systemDefault()
    }
}

data class Country(val id: String, val name: String)

/**
 * Countries and their cities, read from a text file inside the app (see scripts/build-cities.py).
 * The file is scanned when needed instead of keeping thousands of cities in memory on a small box.
 */
object Cities {
    private const val FILE = "/mashhad-cities.txt"
    private var last: City? = null

    val countries: List<Country> by lazy {
        val found = ArrayList<Country>()
        scan { country, city ->
            if (city == null) found += country
            true
        }
        found
    }

    fun countryById(id: String): Country? = if (id.isEmpty()) null else countries.firstOrNull { it.id == id }

    fun byId(id: String): City? {
        if (id.isEmpty()) return null
        last?.let { if (it.id == id) return it }
        var found: City? = null
        scan { _, city ->
            if (city?.id == id) found = city
            found == null
        }
        return found?.also { last = it }
    }

    /** Biggest cities first. */
    fun inCountry(countryId: String): List<City> {
        val found = ArrayList<City>()
        scan { country, city ->
            if (country.id == countryId && city != null) found += city
            country.id == countryId || found.isEmpty()
        }
        return found
    }

    /** The country a device clock is set to, so its owner does not scroll through the whole world. */
    fun countryOfZone(zone: String): Country? {
        var found: Country? = null
        scan { country, city ->
            if (city?.zone == zone) found = country
            found == null
        }
        return found
    }

    /** Calls [visit] for each country line (city is null) and city line until it returns false. */
    private inline fun scan(visit: (Country, City?) -> Boolean) {
        val stream = Cities::class.java.getResourceAsStream(FILE) ?: return
        stream.bufferedReader().use { reader ->
            var country = Country("", "")
            while (true) {
                val line = reader.readLine() ?: break
                val p = line.split('\t')
                val more = if (line.startsWith("=")) {
                    country = Country(p[0].substring(1), p[1])
                    visit(country, null)
                } else {
                    visit(country, City(p[0], p[1], p[2].toDouble(), p[3].toDouble(), p[4], country.id, country.name))
                }
                if (!more) break
            }
        }
    }
}
