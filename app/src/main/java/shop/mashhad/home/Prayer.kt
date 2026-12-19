package shop.mashhad.home

import java.time.LocalDate
import java.time.ZoneId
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
 * Prayer times for a chosen city, computed on the device.
 * Muslim World League angles (fajr 18, isha 17) and Shafi asr.
 * No location permission and no network.
 */
object Prayer {
    data class Times(val fajr: String, val sunrise: String, val dhuhr: String, val asr: String, val maghrib: String, val isha: String)

    fun times(city: City, date: LocalDate): Times {
        val zone = ZoneId.of(city.zone)
        val offsetHours = zone.rules.getOffset(date.atTime(12, 0).atZone(zone).toInstant()).totalSeconds / 3600.0
        val jd = julian(date.year, date.monthValue, date.dayOfMonth) - city.longitude / 360.0
        val (decl, eqt) = sun(jd)
        val transit = 12.0 + offsetHours - city.longitude / 15.0 - eqt
        val fajr = hourAngle(city.latitude, decl, -18.0)
        val rise = hourAngle(city.latitude, decl, -0.833)
        val asrAlt = Math.toDegrees(atan(1.0 / (1.0 + tan(abs(Math.toRadians(city.latitude) - decl)))))
        val asr = hourAngle(city.latitude, decl, asrAlt)
        val isha = hourAngle(city.latitude, decl, -17.0)
        return Times(
            fajr = clock(transit - fajr),
            sunrise = clock(transit - rise),
            dhuhr = clock(transit),
            asr = clock(transit + asr),
            maghrib = clock(transit + rise),
            isha = clock(transit + isha),
        )
    }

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
        return Math.toDegrees(acos(cosH.coerceIn(-1.0, 1.0))) / 15.0
    }

    private fun clock(hours: Double): String {
        var h = hours % 24.0
        if (h < 0) h += 24.0
        var hh = h.toInt()
        var mm = round((h - hh) * 60.0).toInt()
        if (mm == 60) {
            hh += 1
            mm = 0
        }
        hh %= 24
        return "%02d:%02d".format(hh, mm)
    }
}

data class City(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val zone: String,
    val countryId: String,
    val countryName: String,
)

data class Country(val id: String, val name: String)

object Cities {
    val all = listOf(
        City("makkah", "مكة", 21.4225, 39.8262, "Asia/Riyadh", "sa", "السعودية"),
        City("madinah", "المدينة", 24.4672, 39.6112, "Asia/Riyadh", "sa", "السعودية"),
        City("riyadh", "الرياض", 24.7136, 46.6753, "Asia/Riyadh", "sa", "السعودية"),
        City("jeddah", "جدة", 21.5433, 39.1728, "Asia/Riyadh", "sa", "السعودية"),
        City("dammam", "الدمام", 26.4207, 50.0888, "Asia/Riyadh", "sa", "السعودية"),
        City("cairo", "القاهرة", 30.0444, 31.2357, "Africa/Cairo", "eg", "مصر"),
        City("alexandria", "الإسكندرية", 31.2001, 29.9187, "Africa/Cairo", "eg", "مصر"),
        City("damascus", "دمشق", 33.5138, 36.2765, "Asia/Damascus", "sy", "سوريا"),
        City("aleppo", "حلب", 36.2021, 37.1343, "Asia/Damascus", "sy", "سوريا"),
        City("beirut", "بيروت", 33.8938, 35.5018, "Asia/Beirut", "lb", "لبنان"),
        City("amman", "عمّان", 31.9454, 35.9284, "Asia/Amman", "jo", "الأردن"),
        City("jerusalem", "القدس", 31.7683, 35.2137, "Asia/Jerusalem", "ps", "فلسطين"),
        City("baghdad", "بغداد", 33.3152, 44.3661, "Asia/Baghdad", "iq", "العراق"),
        City("sanaa", "صنعاء", 15.3694, 44.1910, "Asia/Aden", "ye", "اليمن"),
        City("dubai", "دبي", 25.2048, 55.2708, "Asia/Dubai", "ae", "الإمارات"),
        City("doha", "الدوحة", 25.2854, 51.5310, "Asia/Qatar", "qa", "قطر"),
        City("kuwait", "الكويت", 29.3759, 47.9774, "Asia/Kuwait", "kw", "الكويت"),
        City("manama", "المنامة", 26.2235, 50.5876, "Asia/Bahrain", "bh", "البحرين"),
        City("muscat", "مسقط", 23.5880, 58.3829, "Asia/Muscat", "om", "عُمان"),
        City("khartoum", "الخرطوم", 15.5007, 32.5599, "Africa/Khartoum", "sd", "السودان"),
        City("tripoli", "طرابلس", 32.8872, 13.1913, "Africa/Tripoli", "ly", "ليبيا"),
        City("tunis", "تونس", 36.8065, 10.1815, "Africa/Tunis", "tn", "تونس"),
        City("algiers", "الجزائر", 36.7538, 3.0588, "Africa/Algiers", "dz", "الجزائر"),
        City("rabat", "الرباط", 34.0209, -6.8416, "Africa/Casablanca", "ma", "المغرب"),
        City("nouakchott", "نواكشوط", 18.0735, -15.9582, "Africa/Nouakchott", "mr", "موريتانيا"),
        City("mogadishu", "مقديشو", 2.0469, 45.3182, "Africa/Mogadishu", "so", "الصومال"),
        City("djibouti", "جيبوتي", 11.5721, 43.1456, "Africa/Djibouti", "dj", "جيبوتي"),
        City("moroni", "موروني", -11.7022, 43.2551, "Indian/Comoro", "km", "جزر القمر"),
        City("istanbul", "إسطنبول", 41.0082, 28.9784, "Europe/Istanbul", "tr", "تركيا"),
        City("berlin", "برلين", 52.5200, 13.4050, "Europe/Berlin", "de", "ألمانيا"),
    )

    val countries: List<Country> = all
        .map { Country(it.countryId, it.countryName) }
        .distinctBy { it.id }

    fun byId(id: String): City? = all.firstOrNull { it.id == id }

    fun countryById(id: String): Country? = countries.firstOrNull { it.id == id }

    fun inCountry(countryId: String): List<City> = all.filter { it.countryId == countryId }
}

internal fun minutesApart(a: String, b: String): Int {
    fun mins(s: String): Int {
        val p = s.split(":")
        return p[0].toInt() * 60 + p[1].toInt()
    }
    return abs(mins(a) - mins(b))
}
