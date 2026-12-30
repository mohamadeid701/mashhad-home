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
    fun ayahOf(day: LocalDate): Entry = ayat[Math.floorMod(day.toEpochDay(), ayat.size.toLong()).toInt()]
    fun hadithOf(day: LocalDate): Entry = hadith[Math.floorMod(day.toEpochDay(), hadith.size.toLong()).toInt()]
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

    fun format(day: LocalDate, shiftDays: Int): String {
        val hijri = HijrahDate.from(day.plusDays(shiftDays.toLong()))
        val month = MONTHS[hijri.get(ChronoField.MONTH_OF_YEAR) - 1]
        return "${hijri.get(ChronoField.DAY_OF_MONTH)} $month ${hijri.get(ChronoField.YEAR)} هـ"
    }
}

private fun lines(name: String): List<String> =
    (Daily::class.java.classLoader!!.getResourceAsStream(name) ?: error("missing $name"))
        .bufferedReader(Charsets.UTF_8).useLines { seq -> seq.filter { it.isNotBlank() }.toList() }
