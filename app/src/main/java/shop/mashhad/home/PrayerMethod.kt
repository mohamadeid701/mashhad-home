package shop.mashhad.home

/**
 * How far the sun is below the horizon at fajr and isha, as published by each authority.
 * [ishaMinutes] replaces the isha angle where isha is a fixed time after maghrib.
 * The minute shifts are the safety margins an authority adds to its own timetable.
 */
enum class PrayerMethod(
    val id: String,
    val title: String,
    val fajrAngle: Double,
    val ishaAngle: Double,
    val ishaMinutes: Int = 0,
    val maghribAngle: Double = 0.0,
    val sunriseShift: Int = 0,
    val dhuhrShift: Int = 1,
    val asrShift: Int = 0,
    val maghribShift: Int = 0,
) {
    LEAGUE("mwl", "رابطة العالم الإسلامي", 18.0, 17.0),
    MAKKAH("makkah", "أم القرى، مكة", 18.5, 0.0, ishaMinutes = 90, dhuhrShift = 0),
    EGYPT("egypt", "الهيئة المصرية للمساحة", 19.5, 17.5),
    GULF("gulf", "دول الخليج", 19.5, 0.0, ishaMinutes = 90),
    DUBAI("dubai", "الإمارات", 18.2, 18.2, sunriseShift = -3, dhuhrShift = 3, asrShift = 3, maghribShift = 3),
    KUWAIT("kuwait", "الكويت", 18.0, 17.5, dhuhrShift = 0),
    QATAR("qatar", "قطر", 18.0, 0.0, ishaMinutes = 90, dhuhrShift = 0),
    JORDAN("jordan", "الأردن", 18.0, 18.0, maghribShift = 5),
    ALGERIA("algeria", "الجزائر", 18.0, 17.0, maghribShift = 3),
    TUNISIA("tunisia", "تونس", 18.0, 18.0, maghribShift = 3),
    MOROCCO("morocco", "المغرب", 19.1, 17.0, maghribShift = 4),
    TURKEY("turkey", "ديانت، تركيا", 18.0, 17.0, sunriseShift = -7, dhuhrShift = 5, asrShift = 4, maghribShift = 7),
    KARACHI("karachi", "جامعة كراتشي", 18.0, 18.0),
    AMERICA("isna", "أمريكا الشمالية (ISNA)", 15.0, 15.0),
    PARIS("paris", "مسجد باريس الكبير", 18.0, 18.0, maghribShift = 3),
    FRANCE("france", "مسلمو فرنسا 12°", 12.0, 12.0),
    RUSSIA("russia", "روسيا", 16.0, 15.0),
    MALAYSIA("malaysia", "ماليزيا (JAKIM)", 18.0, 18.0),
    INDONESIA("indonesia", "إندونيسيا وسنغافورة", 20.0, 18.0),
    TEHRAN("tehran", "جامعة طهران", 17.7, 14.0, maghribAngle = 4.5, dhuhrShift = 0),
    ;

    companion object {
        private val AFRICA = (
            "ao bf bi bj bw cd cf cg ci cm cv dj eg eh er et ga gh gm gn gq gw ke km lr ls ly mg ml mr mu mw mz na ne ng " +
                "re rw sc sd sl sn so ss st sz td tg tz ug yt za zm zw"
            ).split(" ").toSet()
        private val HANAFI_ASR = "af bd in kg kz pk tj tm uz".split(" ").toSet()

        fun byId(id: String): PrayerMethod? = entries.firstOrNull { it.id == id }

        /**
         * The country's own authority where it has a published method, otherwise the convention used in its region.
         * The Muslim World League is the fallback, as it is for most of Europe and the Far East.
         */
        fun ofCountry(countryId: String): PrayerMethod = when (countryId) {
            "sa", "ye", "bh", "om" -> MAKKAH
            "ae" -> DUBAI
            "kw" -> KUWAIT
            "qa" -> QATAR
            "jo" -> JORDAN
            "sy", "lb" -> EGYPT
            "dz" -> ALGERIA
            "tn" -> TUNISIA
            "ma" -> MOROCCO
            "tr" -> TURKEY
            "pk", "in", "bd", "af" -> KARACHI
            "us", "ca" -> AMERICA
            "fr" -> PARIS
            "ru" -> RUSSIA
            "my" -> MALAYSIA
            "id", "sg", "bn" -> INDONESIA
            "ir" -> TEHRAN
            in AFRICA -> EGYPT
            else -> LEAGUE
        }

        /** Hanafi asr starts later. It is the common practice in these countries. */
        fun hanafiAsr(countryId: String): Boolean = countryId in HANAFI_ASR
    }
}
