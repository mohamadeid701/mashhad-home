package shop.mashhad.home

import java.time.DateTimeException
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.util.Locale
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.tan

/**
 * Prayer times for a chosen city, computed on the device with the method of its country.
 * No location permission and no network.
 */
object Prayer {
    data class Times(val fajr: String, val sunrise: String, val dhuhr: String, val asr: String, val maghrib: String, val isha: String)

    fun times(
        city: City,
        date: LocalDate,
        method: PrayerMethod = PrayerMethod.ofCountry(city.countryId),
        hanafiAsr: Boolean = PrayerMethod.hanafiAsr(city.countryId),
    ): Times {
        val zone = city.zoneId()
        val offsetHours = zone.rules.getOffset(date.atTime(12, 0).atZone(zone).toInstant()).totalSeconds / 3600.0
        val day = Day(
            midnight = julian(date.year, date.monthValue, date.dayOfMonth) - offsetHours / 24.0,
            meanNoon = 12.0 + offsetHours - city.longitude / 15.0,
            latitude = latitudeWithSunset(city, date, offsetHours),
        )
        val sunrise = day.at(-1) { HORIZON }
        val sunset = day.at(1) { HORIZON }
        val night = 24.0 - (sunset - sunrise)

        // In a northern summer the sun may never reach the angle, or reach it in the middle of the night.
        // Fajr and isha then keep to their share of the night: angle / 60 (the angle-based rule).
        val earliestFajr = sunrise - night * method.fajrAngle / 60.0
        val fajr = day.at(-1) { -method.fajrAngle }.let { if (it.isNaN() || it < earliestFajr) earliestFajr else it }
        val isha = if (method.ishaMinutes > 0) {
            sunset + (method.ishaMinutes + ramadanMinutes(city, method, date)) / 60.0
        } else {
            val latestIsha = sunset + night * method.ishaAngle / 60.0
            day.at(1) { -method.ishaAngle }.let { if (it.isNaN() || it > latestIsha) latestIsha else it }
        }
        val maghrib = if (method.maghribAngle > 0) {
            day.at(1) { -method.maghribAngle }.let { if (it.isNaN()) sunset else it }
        } else {
            sunset
        }
        val shadow = if (hanafiAsr) 2.0 else 1.0
        val dhuhr = day.noon()
        // Where the noon sun only grazes the horizon, asr begins the moment dhuhr does.
        val asr = day.at(1) { decl -> Math.toDegrees(atan(1.0 / (shadow + tan(abs(Math.toRadians(day.latitude) - decl))))) }
            .coerceAtLeast(dhuhr + method.dhuhrShift / 60.0)

        return Times(
            fajr = clock(fajr),
            sunrise = clock(sunrise, method.sunriseShift),
            dhuhr = clock(dhuhr, method.dhuhrShift),
            asr = clock(asr, method.asrShift),
            maghrib = clock(maghrib, method.maghribShift),
            isha = clock(isha),
        )
    }

    /** Umm al-Qura moves isha to two hours after maghrib in Ramadan, inside Saudi Arabia. */
    private fun ramadanMinutes(city: City, method: PrayerMethod, date: LocalDate): Int {
        if (method != PrayerMethod.MAKKAH || city.countryId != "sa") return 0
        return try {
            if (HijrahDate.from(date).get(ChronoField.MONTH_OF_YEAR) == 9) 30 else 0
        } catch (_: DateTimeException) {
            0
        }
    }

    /** Near the poles the sun may not rise or set at all. Use the nearest latitude where it does. */
    private fun latitudeWithSunset(city: City, date: LocalDate, offsetHours: Double): Double {
        var latitude = city.latitude
        while (abs(latitude) > 60.0) {
            val day = Day(julian(date.year, date.monthValue, date.dayOfMonth) - offsetHours / 24.0, 12.0 + offsetHours - city.longitude / 15.0, latitude)
            if (!day.at(-1) { HORIZON }.isNaN() && !day.at(1) { HORIZON }.isNaN()) break
            latitude -= if (latitude > 0) 0.5 else -0.5
        }
        return latitude
    }

    /** One local day at one latitude. Times are hours after local midnight. */
    private class Day(val midnight: Double, val meanNoon: Double, val latitude: Double) {
        fun noon(): Double = meanNoon - sun(midnight + meanNoon / 24.0).second

        /**
         * When the sun stands at an altitude, before noon ([side] -1) or after it (1). NaN if it never does.
         * The sun moves during the day, so its position is taken again at the time just found.
         */
        inline fun at(side: Int, altitude: (Double) -> Double): Double {
            var time = meanNoon + side * 6.0
            repeat(4) {
                val (decl, eqt) = sun(midnight + time / 24.0)
                time = meanNoon - eqt + side * hourAngle(latitude, decl, altitude(decl))
                if (time.isNaN()) return time
            }
            return time
        }
    }

    private const val HORIZON = -0.833

    private fun julian(y0: Int, m0: Int, d: Int): Double {
        var y = y0
        var m = m0
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = y / 100
        val b = 2 - a + a / 4
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + d + b - 1524.5
    }

    /** Declination in radians and the equation of time in hours. */
    private fun sun(jd: Double): Pair<Double, Double> {
        val day = jd - 2451545.0
        val g = Math.toRadians((357.529 + 0.98560028 * day) % 360.0)
        val q = (280.459 + 0.98564736 * day) % 360.0
        val l = (q + 1.915 * sin(g) + 0.020 * sin(2 * g)) % 360.0
        val e = Math.toRadians(23.439 - 0.00000036 * day)
        val lr = Math.toRadians(l)
        val ra = Math.toDegrees(atan2(cos(e) * sin(lr), cos(lr))).mod(360.0)
        val decl = asin(sin(e) * sin(lr))
        var dra = q - ra
        if (dra > 180) dra -= 360
        if (dra < -180) dra += 360
        return decl to dra / 15.0
    }

    private fun hourAngle(latitude: Double, decl: Double, altitude: Double): Double {
        val lat = Math.toRadians(latitude)
        val cosH = (sin(Math.toRadians(altitude)) - sin(lat) * sin(decl)) / (cos(lat) * cos(decl))
        return Math.toDegrees(acos(cosH)) / 15.0
    }

    private fun clock(hours: Double, shiftMinutes: Int = 0): String {
        val minutes = (round(hours * 60.0).toInt() + shiftMinutes).mod(24 * 60)
        // Western digits on every box, whatever its language, so the card matches the clock.
        return String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60)
    }

    /** One of the five prayers and how many minutes remain until it. */
    data class Next(val index: Int, val minutes: Int)

    /**
     * The prayer that comes next after [nowMinutes] (minutes since local midnight).
     * [prayers] are "HH:mm" in order: fajr, dhuhr, asr, maghrib, isha. After isha the next is fajr.
     * A prayer whose minute is now still counts as the current one, so it is not skipped.
     */
    fun next(prayers: List<String>, nowMinutes: Int): Next {
        var best = Next(0, Int.MAX_VALUE)
        prayers.forEachIndexed { index, value ->
            val parts = value.split(":")
            val at = parts[0].toInt() * 60 + parts[1].toInt()
            val wait = (at - nowMinutes).mod(24 * 60)
            if (wait < best.minutes) best = Next(index, wait)
        }
        return best
    }

    /**
     * Which of [times] ("HH:mm", in day order) began most recently. Before fajr that is isha, from last night.
     * The minute a time begins, it is already the current one.
     */
    fun current(times: List<String>, nowMinutes: Int): Int {
        var best = 0
        var since = Int.MAX_VALUE
        times.forEachIndexed { index, value ->
            val passed = (nowMinutes - minutesOf(value)).mod(24 * 60)
            if (passed < since) {
                since = passed
                best = index
            }
        }
        return best
    }

    /** The prayer after now, never the one beginning this very minute: that one is the current prayer. */
    fun upcoming(prayers: List<String>, nowMinutes: Int): Next {
        val next = next(prayers, (nowMinutes + 1).mod(24 * 60))
        return Next(next.index, next.minutes + 1)
    }

    private fun minutesOf(value: String): Int {
        val parts = value.split(":")
        return parts[0].toInt() * 60 + parts[1].toInt()
    }
}

internal fun minutesApart(a: String, b: String): Int {
    fun mins(s: String): Int {
        val p = s.split(":")
        return p[0].toInt() * 60 + p[1].toInt()
    }
    return abs(mins(a) - mins(b))
}
