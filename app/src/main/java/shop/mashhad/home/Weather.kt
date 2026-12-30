package shop.mashhad.home

import java.util.Locale

/**
 * The weather now in the chosen city: a temperature and a few words.
 * It comes from open-meteo.com, asked with the city's coordinates only. Nothing about the box or its user is sent.
 * Trial only for now: the owner still has to decide between this service's paid plan and his own server
 * before a public release (see docs/TRIAL-0.6.2.md).
 */
object Weather {
    data class Reading(val cityId: String, val atMillis: Long, val degrees: Int, val code: Int) {
        fun encode(): String = "$cityId|$atMillis|$degrees|$code"
    }

    const val FRESH_FOR = 60 * 60_000L

    /** After this long without a new answer, an old reading is no longer shown. */
    const val SHOWN_FOR = 6 * 60 * 60_000L
    const val RETRY_AFTER = 10 * 60_000L

    /** Right after the box starts the network is often not up yet, so the first failures are retried soon. */
    const val QUICK_RETRY = 60_000L
    const val QUICK_TRIES = 5

    fun retryAfter(failures: Int): Long = if (failures in 1..QUICK_TRIES) QUICK_RETRY else RETRY_AFTER

    fun url(city: City): String = String.format(
        Locale.ROOT,
        "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f&current=temperature_2m,weather_code",
        city.latitude, city.longitude,
    )

    /** Reads the two numbers out of the "current" part of the answer. Anything unexpected gives null. */
    fun parse(json: String, cityId: String, atMillis: Long): Reading? {
        if (ERROR.containsMatchIn(json)) return null
        val current = json.substringAfter("\"current\":", "")
        if (current.isEmpty()) return null
        val degrees = TEMPERATURE.find(current)?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
        val code = CODE.find(current)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        if (degrees < -90.0 || degrees > 65.0) return null
        return Reading(cityId, atMillis, Math.round(degrees).toInt(), code)
    }

    fun decode(raw: String?): Reading? {
        val p = raw?.split("|") ?: return null
        if (p.size != 4) return null
        return Reading(p[0], p[1].toLongOrNull() ?: return null, p[2].toIntOrNull() ?: return null, p[3].toIntOrNull() ?: return null)
    }

    /** The WMO weather code in a few Arabic words. */
    fun describe(code: Int): String = when (code) {
        0 -> "صافٍ"
        1 -> "صافٍ غالباً"
        2 -> "غائم جزئياً"
        3 -> "غائم"
        45, 48 -> "ضباب"
        51, 53, 55 -> "رذاذ"
        56, 57 -> "رذاذ متجمّد"
        61 -> "مطر خفيف"
        63 -> "مطر"
        65 -> "مطر غزير"
        66, 67 -> "مطر متجمّد"
        71 -> "ثلج خفيف"
        73 -> "ثلج"
        75 -> "ثلج كثيف"
        77 -> "حبيبات ثلج"
        80, 81 -> "زخّات مطر"
        82 -> "زخّات مطر غزيرة"
        85, 86 -> "زخّات ثلج"
        95, 96, 97, 99 -> "عاصفة رعدية"
        else -> ""
    }

    private val ERROR = Regex("\"error\"\\s*:\\s*true")
    private val TEMPERATURE = Regex("\"temperature_2m\"\\s*:\\s*(-?[0-9]+(?:\\.[0-9]+)?)")
    private val CODE = Regex("\"weather_code\"\\s*:\\s*([0-9]+)")
}
