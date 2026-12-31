package shop.mashhad.home

import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

/**
 * The ayah and hadith of the day, read from `mashhad-daily.txt`. That file is built by a script from
 * source collections (see docs/TRIAL-0.6.0.md). Its text is never typed or edited by hand.
 */
object Daily {
    data class Entry(val source: String, val text: String)

    private val all: Pair<List<Entry>, List<Entry>> by lazy {
        val ayat = ArrayList<Entry>()
        val hadith = ArrayList<Entry>()
        lines("mashhad-daily.txt").forEach { line ->
            val p = line.split("|", limit = 3)
            if (p.size == 3) (if (p[0] == "A") ayat else hadith).add(Entry(p[1], p[2]))
        }
        ayat to hadith
    }

    val ayat: List<Entry> get() = all.first
    val hadith: List<Entry> get() = all.second

    /** The same day shows the same two texts on every box, and the next day moves on by one. */
    fun ayahOf(day: LocalDate): Entry = ayat[day.toEpochDay().mod(ayat.size)]
    fun hadithOf(day: LocalDate): Entry = hadith[day.toEpochDay().mod(hadith.size)]
}

/** Adhkar from `mashhad-adhkar.txt`: a few groups, each a list of texts with how many times to say them. */
object Adhkar {
    data class Item(val count: Int, val text: String)
    data class Group(val title: String, val items: List<Item>)

    val groups: List<Group> by lazy {
        val out = ArrayList<Group>()
        var title = ""
        var items = ArrayList<Item>()
        fun close() {
            if (title.isNotEmpty()) out.add(Group(title, items))
        }
        lines("mashhad-adhkar.txt").forEach { line ->
            if (line.startsWith("=")) {
                close()
                title = line.substring(1)
                items = ArrayList()
            } else {
                val p = line.split("|", limit = 2)
                if (p.size == 2) items.add(Item(p[0].toIntOrNull() ?: 1, p[1]))
            }
        }
        close()
        out
    }
}

/** The Hijri date by the Umm al-Qura calendar. A country that sights the moon can be a day off, so the user can shift it. */
object Hijri {
    private val MONTHS = listOf(
        "محرّم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوّال", "ذو القعدة", "ذو الحجة",
    )

    data class Date(val day: Int, val month: Int, val year: Int)

    fun format(day: LocalDate, shiftDays: Int): String {
        val date = of(day.plusDays(shiftDays.toLong()))
        return "${date.day} ${MONTHS[date.month - 1]} ${date.year} هـ"
    }

    /** Umm al-Qura where the box has it. An old box that does not gets the arithmetic calendar, at most a day off. */
    fun of(day: LocalDate): Date = try {
        val hijri = HijrahDate.from(day)
        Date(hijri.get(ChronoField.DAY_OF_MONTH), hijri.get(ChronoField.MONTH_OF_YEAR), hijri.get(ChronoField.YEAR))
    } catch (_: Throwable) {
        tabular(day)
    }

    /** The arithmetic (civil) Islamic calendar: fixed 30-year cycle, no moon sighting and no tables. */
    fun tabular(day: LocalDate): Date {
        val julianDay = day.toEpochDay() + 2440588L
        var l = julianDay - 1948440L + 10632L
        val n = (l - 1) / 10631L
        l = l - 10631L * n + 354L
        val j = ((10985L - l) / 5316L) * ((50L * l) / 17719L) + (l / 5670L) * ((43L * l) / 15238L)
        l = l - ((30L - j) / 15L) * ((17719L * j) / 50L) - (j / 16L) * ((15238L * j) / 43L) + 29L
        val month = (24L * l) / 709L
        val dayOfMonth = l - (709L * month) / 24L
        val year = 30L * n + j - 30L
        return Date(dayOfMonth.toInt(), month.toInt(), year.toInt())
    }
}

private fun lines(name: String): List<String> =
    (Daily::class.java.classLoader!!.getResourceAsStream(name) ?: error("missing $name"))
        .bufferedReader(Charsets.UTF_8).useLines { seq -> seq.filter { it.isNotBlank() }.toList() }

/** The short adhkar the owner chose for the Ramadan look (2026-12-27). */
object ShortAdhkar {
    val ALL = listOf("سبحان الله", "الحمد لله", "لا إله إلا الله", "الله أكبر", "أستغفر الله")
}
