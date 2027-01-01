package shop.mashhad.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TrialLogicTest {
    @Test
    fun editionsAreTheThreePackagesFromTheMaxGradleFile() {
        assertEquals(
            listOf("com.mashhadmax.tv.play", "com.mashhadmax.tv", "com.mashhadmax.tv.lab"),
            MaxCatalog.editions.map { it.packageName },
        )
    }

    @Test
    fun officialUrlMustStayOnMashhadmax() {
        val live = """{"versionName":"1.3.15","url":"https://mashhadmax.com/download/max/mashhad-1.3.15.apk"}"""
        assertEquals("https://mashhadmax.com/download/max/mashhad-1.3.15.apk", MaxCatalog.officialApkUrl(live))
        assertNull(MaxCatalog.officialApkUrl("""{"url":"https://example.com/app.apk"}"""))
        assertNull(MaxCatalog.officialApkUrl("""{"url":"http://mashhadmax.com/download/max/a.apk"}"""))
    }

    @Test
    fun cardChoicesSurviveARoundTrip() {
        val state = HomeState(
            showMax = false,
            showPrayer = true,
            cityId = "makkah",
            chosenPackage = "com.mashhadmax.tv.lab",
            countryId = "sa",
            methodId = "mwl",
            asr = HomeState.HANAFI,
        )
        assertEquals(state, HomeState.decode(state.encode()))
        assertEquals(HomeState(), HomeState.decode(null))
        assertEquals("sa", HomeState.decode("1\n1\nmakkah\n").countryId)
        // Saved by 0.3.x, before the method could be chosen.
        val old = HomeState.decode("1\n1\nberlin\n\nde")
        assertEquals("berlin", old.cityId)
        assertEquals(PrayerMethod.LEAGUE, old.prayerMethod(Cities.byId("berlin")!!))
    }

    @Test
    fun lookChoicesSurviveARoundTripAndOlderBoxesKeepTheDefault() {
        val state = HomeState(countryId = "sa", cityId = "makkah", paletteId = Palette.GREEN.id, lanternsMove = false)
        assertEquals(state, HomeState.decode(state.encode()))
        assertEquals(Palette.GREEN, state.palette)
        // Saved by 0.5.0, before the look could be chosen in settings.
        val old = HomeState.decode("1\n1\nmakkah\n\nsa\n\n")
        assertEquals(Palette.DEFAULT, old.palette)
        assertTrue(old.lanternsMove)
        // An id this version does not know falls back instead of failing.
        assertEquals(Palette.DEFAULT, Palette.byId("blue"))
        assertEquals(listOf("mashhad", "horizon", "purple", "green", "navy", "wine", "mosque", "photos"), Palette.entries.map { it.id })
        // A box that never chose a look opens on the Mashhad one.
        assertEquals(Palette.MASHHAD, Palette.DEFAULT)
        assertTrue(Palette.entries.filter { it.ramadan }.size == 4)
    }

    @Test
    fun countriesLeadToTheirCities() {
        assertTrue(Cities.countries.size > 200)
        assertTrue(Cities.inCountry("sa").map { it.id }.containsAll(listOf("makkah", "riyadh", "jeddah")))
        assertEquals("لبنان", Cities.countryById("lb")?.name)
        val all = Cities.countries.flatMap { Cities.inCountry(it.id) }
        assertEquals(all.size, all.map { it.id }.toSet().size)
        Cities.countries.forEach { assertTrue(it.name, Cities.inCountry(it.id).isNotEmpty()) }
        all.forEach { java.time.ZoneId.of(it.zone) }
        assertNull(Cities.byId("nowhere"))
    }

    @Test
    fun citiesSavedByOlderVersionsStillExist() {
        val saved = "makkah madinah riyadh jeddah dammam cairo alexandria damascus aleppo beirut amman jerusalem baghdad sanaa " +
            "dubai doha kuwait manama muscat khartoum tripoli tunis algiers rabat nouakchott mogadishu djibouti moroni istanbul berlin"
        saved.split(" ").forEach { assertEquals(it, Cities.byId(it)?.id) }
    }

    @Test
    fun deviceClockSuggestsItsCountry() {
        assertEquals("de", Cities.countryOfZone("Europe/Berlin")?.id)
        assertEquals("sa", Cities.countryOfZone("Asia/Riyadh")?.id)
        assertEquals("us", Cities.countryOfZone("America/New_York")?.id)
        assertNull(Cities.countryOfZone("GMT"))
    }

    @Test
    fun methodFollowsTheCountry() {
        assertEquals(PrayerMethod.MAKKAH, PrayerMethod.ofCountry("sa"))
        assertEquals(PrayerMethod.EGYPT, PrayerMethod.ofCountry("eg"))
        assertEquals(PrayerMethod.TURKEY, PrayerMethod.ofCountry("tr"))
        assertEquals(PrayerMethod.LEAGUE, PrayerMethod.ofCountry("de"))
        assertTrue(PrayerMethod.hanafiAsr("pk"))
        assertEquals(PrayerMethod.entries.size, PrayerMethod.entries.map { it.id }.toSet().size)
    }

    @Test
    fun saudiIshaIsNinetyMinutesAfterMaghribAndTwoHoursInRamadan() {
        val makkah = Cities.byId("makkah")!!
        val usual = Prayer.times(makkah, LocalDate.of(2026, 12, 25))
        assertEquals(90, minutesApart(usual.maghrib, usual.isha))
        val ramadan = Prayer.times(makkah, LocalDate.of(2026, 3, 1))
        assertEquals(120, minutesApart(ramadan.maghrib, ramadan.isha))
    }

    @Test
    fun berlinSummerKeepsFajrAndIshaApart() {
        val june = Prayer.times(Cities.byId("berlin")!!, LocalDate.of(2026, 6, 21))
        assertTrue(june.fajr, june.fajr in "02:00".."03:15")
        assertTrue(june.isha, june.isha in "23:00".."23:59")
    }

    @Test
    fun everyCityHasTimesInOrderAllYear() {
        fun minutes(t: String) = t.split(":").let { it[0].toInt() * 60 + it[1].toInt() }
        Cities.countries.flatMap { Cities.inCountry(it.id) }.forEach { city ->
            for (month in 1..12) {
                val t = Prayer.times(city, LocalDate.of(2026, month, 21))
                val order = listOf(t.fajr, t.sunrise, t.dhuhr, t.asr, t.maghrib, t.isha).map { minutes(it) }
                // Dhuhr and asr may share a minute where the sun barely rises. The rest must be apart.
                // Going round the clock once from fajr to isha means the six times are in order.
                val steps = order.zipWithNext { a, b -> (b - a).mod(24 * 60) }
                assertTrue("${city.id} 2026-$month $t", steps.withIndex().all { (i, gap) -> gap > 0 || i == 2 } && steps.sum() < 24 * 60)
            }
        }
    }

    @Test
    fun makkahTimesStayWithinAMinuteOfTheLeagueReference() {
        val city = Cities.byId("makkah")!!
        val times = Prayer.times(city, LocalDate.of(2026, 12, 19), PrayerMethod.LEAGUE)
        assertTrue(minutesApart(times.fajr, "05:33") <= 1)
        assertTrue(minutesApart(times.sunrise, "06:53") <= 1)
        assertTrue(minutesApart(times.dhuhr, "12:18") <= 1)
        assertTrue(minutesApart(times.asr, "15:22") <= 1)
        assertTrue(minutesApart(times.maghrib, "17:43") <= 1)
        assertTrue(minutesApart(times.isha, "18:58") <= 1)
    }

    @Test
    fun nextPrayerIsTheFirstOneStillAhead() {
        val day = listOf("06:23", "12:26", "14:11", "16:27", "18:21")
        assertEquals(Prayer.Next(1, 263), Prayer.next(day, 8 * 60 + 3))
        assertEquals(Prayer.Next(2, 1), Prayer.next(day, 14 * 60 + 10))
        // The minute a prayer begins it is still the one shown.
        assertEquals(Prayer.Next(2, 0), Prayer.next(day, 14 * 60 + 11))
    }

    @Test
    fun afterIshaTheNextPrayerIsFajr() {
        val day = listOf("06:23", "12:26", "14:11", "16:27", "18:21")
        assertEquals(Prayer.Next(0, 6 * 60 + 23 + 60), Prayer.next(day, 23 * 60))
    }

    @Test
    fun nextPrayerWorksWhenIshaFallsAfterMidnight() {
        val summer = listOf("02:40", "13:10", "17:30", "21:35", "00:25")
        assertEquals(Prayer.Next(4, 55), Prayer.next(summer, 23 * 60 + 30))
        assertEquals(Prayer.Next(0, 130), Prayer.next(summer, 30))
    }

    @Test
    fun prayerTimesUseWesternDigitsOnAnArabicBox() {
        val saved = java.util.Locale.getDefault()
        java.util.Locale.setDefault(java.util.Locale("ar", "SA"))
        try {
            val times = Prayer.times(Cities.byId("makkah")!!, LocalDate.of(2026, 12, 25))
            assertTrue(times.fajr, Regex("[0-9]{2}:[0-9]{2}").matches(times.fajr))
        } finally {
            java.util.Locale.setDefault(saved)
        }
    }

    @Test
    fun theAppRowShowsOneMashhadOnly() {
        val playAndLab = listOf("com.mashhadmax.tv.lab", "com.mashhadmax.tv.play")
        assertEquals("com.mashhadmax.tv.play", MaxCatalog.forRow(playAndLab, ""))
        assertEquals("com.mashhadmax.tv.lab", MaxCatalog.forRow(playAndLab, "com.mashhadmax.tv.lab"))
        // Google Play first when it is installed, then the site edition (owner, 2026-12-30).
        assertEquals(MaxCatalog.PLAY, MaxCatalog.forRow(playAndLab + MaxCatalog.DOWNLOADER, "com.mashhadmax.tv.missing"))
        assertEquals(MaxCatalog.DOWNLOADER, MaxCatalog.forRow(listOf("com.mashhadmax.tv.lab", MaxCatalog.DOWNLOADER), ""))
        assertEquals(null, MaxCatalog.forRow(emptyList(), "com.mashhadmax.tv"))
    }

    @Test
    fun hijriDateFollowsUmmAlQuraAndCanBeShiftedADay() {
        val day = LocalDate.of(2026, 12, 30)
        assertEquals("21 رجب 1448 هـ", Hijri.format(day, 0))
        assertEquals("22 رجب 1448 هـ", Hijri.format(day, 1))
        assertEquals("20 رجب 1448 هـ", Hijri.format(day, -1))
        assertEquals("1 رمضان 1448 هـ", Hijri.format(LocalDate.of(2027, 2, 8), 0))
    }

    @Test
    fun everyDayHasAnAyahAndAHadithWithASource() {
        assertTrue(Daily.ayat.size >= 30)
        assertTrue(Daily.hadith.size >= 30)
        (Daily.ayat + Daily.hadith).forEach {
            assertTrue(it.text, it.text.length >= 8)
            assertTrue(it.source, it.source.isNotBlank())
        }
        assertTrue(Daily.ayat.all { it.source.startsWith("سورة ") })
        assertTrue(Daily.hadith.all { it.source.startsWith("رواه ") })
        val day = LocalDate.of(2026, 12, 30)
        assertEquals(Daily.ayahOf(day), Daily.ayahOf(day))
        assertTrue(Daily.ayahOf(day) != Daily.ayahOf(day.plusDays(1)))
        // A date before 1970 still lands inside the list.
        assertTrue(Daily.hadithOf(LocalDate.of(1960, 1, 1)) in Daily.hadith)
    }

    @Test
    fun adhkarGroupsLoadWithTheirCounts() {
        assertEquals(listOf("أذكار الصباح والمساء", "أذكار بعد الصلاة", "أذكار النوم", "أذكار الاستيقاظ"), Adhkar.groups.map { it.title })
        assertEquals(24, Adhkar.groups[0].items.size)
        assertTrue(Adhkar.groups.all { group -> group.items.all { it.count >= 1 && it.text.isNotBlank() } })
    }

    @Test
    fun newChoicesSurviveARoundTripAndOlderBoxesKeepTheirScreen() {
        val state = HomeState(cityId = "makkah", countryId = "sa", clock12 = true, hijriShift = -1, showDaily = false)
        assertEquals(state, HomeState.decode(state.encode()))
        // Saved by 0.5.1: nine fields.
        val old = HomeState.decode("1\n1\nmakkah\n\nsa\n\n\ngreen\n0")
        assertEquals(Palette.GREEN, old.palette)
        assertTrue(!old.clock12 && old.hijriShift == 0 && old.showDaily)
        assertEquals(1, HomeState.decode("1\n1\n\n\n\n\n\n\n1\n0\n9\n1").hijriShift)
    }

    @Test
    fun theCurrentPrayerIsTheOneThatBeganLast() {
        val day = listOf("05:37", "06:58", "12:24", "15:28", "17:49", "19:19")
        assertEquals(0, Prayer.current(day, 5 * 60 + 37))
        assertEquals(0, Prayer.current(day, 6 * 60 + 57))
        // After sunrise fajr is over.
        assertEquals(1, Prayer.current(day, 9 * 60))
        assertEquals(2, Prayer.current(day, 12 * 60 + 24))
        assertEquals(5, Prayer.current(day, 23 * 60))
        // After midnight it is still isha, until fajr.
        assertEquals(5, Prayer.current(day, 3 * 60))
    }

    @Test
    fun theTimeLeftCountsToThePrayerAfterTheCurrentOne() {
        val prayers = listOf("05:37", "12:24", "15:28", "17:49", "19:19")
        assertEquals(Prayer.Next(1, 4 * 60 + 24), Prayer.upcoming(prayers, 8 * 60))
        // At dhuhr itself the count is to asr, not zero.
        assertEquals(Prayer.Next(2, 184), Prayer.upcoming(prayers, 12 * 60 + 24))
        assertEquals(Prayer.Next(0, 5 * 60 + 37 + 60), Prayer.upcoming(prayers, 23 * 60))
    }

    @Test
    fun weatherAnswerIsReadAndBadAnswersAreDropped() {
        val ok = """{"latitude":21.4,"current_units":{"temperature_2m":"°C","weather_code":"wmo code"},"current":{"time":"2026-12-30T22:30","interval":900,"temperature_2m":23.6,"weather_code":2}}"""
        assertEquals(Weather.Reading("makkah", 5L, 24, 2), Weather.parse(ok, "makkah", 5L))
        assertEquals(-4, Weather.parse("""{"current":{"temperature_2m":-3.6,"weather_code":71}}""", "x", 0L)!!.degrees)
        assertEquals(null, Weather.parse("""{"reason":"Daily API request limit exceeded.","error":true}""", "x", 0L))
        assertEquals(null, Weather.parse("<html>", "x", 0L))
        assertEquals(null, Weather.parse("""{"current":{"temperature_2m":999,"weather_code":0}}""", "x", 0L))
        val reading = Weather.Reading("de-berlin", 123L, -2, 95)
        assertEquals(reading, Weather.decode(reading.encode()))
        assertEquals(null, Weather.decode("broken"))
        assertEquals("غائم جزئياً", Weather.describe(2))
        assertEquals("", Weather.describe(1234))
        // Coordinates are rounded to about a kilometre: the city, not a house.
        assertTrue(Weather.url(Cities.byId("makkah")!!).contains(Regex("latitude=[0-9]+\\.[0-9]{2}&longitude=[0-9]+\\.[0-9]{2}&")))
    }

    @Test
    fun oldBoxesGetAnArithmeticHijriDateAtMostADayOff() {
        // 1 Muharram 1 AH and a known modern date of the arithmetic calendar.
        assertEquals(Hijri.Date(1, 1, 1), Hijri.tabular(LocalDate.of(622, 7, 19)))
        for (day in listOf(LocalDate.of(2026, 12, 30), LocalDate.of(2027, 2, 8), LocalDate.of(2024, 3, 11), LocalDate.of(2030, 6, 1))) {
            val exact = Hijri.of(day)
            val near = (-1L..1L).map { Hijri.tabular(day.plusDays(it)) }
            assertTrue("$day $exact $near", exact in near)
        }
    }

    @Test
    fun aReceiversLiveTvAppIsListedFirstAndTheChoiceIsSaved() {
        assertTrue(AppList.looksLikeLiveTv("com.vendor.dtvplayer", "DTV"))
        assertTrue(AppList.looksLikeLiveTv("com.x.app", "Live TV"))
        assertTrue(AppList.looksLikeLiveTv("com.x.app", "قنوات الدش"))
        assertTrue(!AppList.looksLikeLiveTv("com.google.android.youtube.tv", "YouTube"))
        val state = HomeState(startPackage = "com.vendor.dtvplayer")
        assertEquals(state, HomeState.decode(state.encode()))
        assertEquals("", HomeState.decode("1\n1\nmakkah").startPackage)
    }

    @Test
    fun weatherIsAskedAgainSoonAfterTheFirstFailures() {
        assertEquals(Weather.RETRY_AFTER, Weather.retryAfter(0))
        assertEquals(Weather.QUICK_RETRY, Weather.retryAfter(1))
        assertEquals(Weather.QUICK_RETRY, Weather.retryAfter(5))
        assertEquals(Weather.RETRY_AFTER, Weather.retryAfter(6))
    }

    @Test
    fun anUpdateIsTakenOnlyFromOurOwnHostsAndOnlyWhenNewer() {
        val sha = "0a3f164e936af8c25d9ca04a2165fd641f41309b183e8fca75dcf25d2273956d"
        val offer = Updater.parse("code=21\nname=0.7.2\nurl=https://mashhad.shop/download/home72.apk\nsha256=$sha\n")!!
        assertEquals(21, offer.code)
        assertEquals("0.7.2", offer.name)
        assertTrue(Updater.newer(offer, 20))
        assertTrue(!Updater.newer(offer, 21))
        assertEquals(null, Updater.parse("code=21\nurl=http://mashhad.shop/a.apk\nsha256=$sha"))
        assertEquals(null, Updater.parse("code=21\nurl=https://example.com/a.apk\nsha256=$sha"))
        assertEquals(null, Updater.parse("code=21\nurl=https://mashhad.shop.evil.com/a.apk\nsha256=$sha"))
        assertEquals(null, Updater.parse("code=21\nurl=https://mashhad.shop/a.apk\nsha256=abc"))
        assertEquals(null, Updater.parse("<html>not found</html>"))
        assertEquals(true, HomeState.decode("1\n1\nmakkah").autoUpdate)
        val off = HomeState(autoUpdate = false)
        assertEquals(off, HomeState.decode(off.encode()))
    }

    @Test
    fun theAppRowKeepsTheUsersOrderAndMovesOneStepAtATime() {
        val apps = listOf("chrome", "kodi", "vlc", "youtube")
        assertEquals(listOf("vlc", "chrome", "kodi", "youtube"), AppList.ordered(apps, listOf("vlc", "gone"), { it }))
        assertEquals(apps, AppList.ordered(apps, emptyList(), { it }))
        assertEquals(listOf("chrome", "vlc", "kodi", "youtube"), AppList.moved(apps, "vlc", -1))
        assertEquals(listOf("chrome", "kodi", "youtube", "vlc"), AppList.moved(apps, "vlc", 1))
        assertEquals(apps, AppList.moved(apps, "chrome", -1))
        assertEquals(apps, AppList.moved(apps, "youtube", 1))
    }

    @Test
    fun onlyTheBoxesOwnHomeScreensAreCoveredNeverSettingsOrOurselves() {
        val homes = listOf("shop.mashhad.home.test", "com.google.android.tvlauncher", "com.android.tv.settings", "com.google.android.setupwraith", "com.vendor.launcher")
        assertEquals(setOf("com.google.android.tvlauncher", "com.vendor.launcher"), HomeKeyService.boxHomes(homes, "shop.mashhad.home.test"))
    }

    @Test
    fun atTheStartOnlyTheBoxesOwnScreenIsCoveredNeverAnAppTheUserOpened() {
        val homes = setOf("com.google.android.tvlauncher")
        assertTrue(HomeKeyService.uncovered(null, homes, shown = false))
        assertTrue(!HomeKeyService.uncovered(null, homes, shown = true))
        assertTrue(HomeKeyService.uncovered("com.google.android.tvlauncher", homes, shown = false))
        assertTrue(HomeKeyService.uncovered("com.google.android.tvlauncher", homes, shown = true))
        assertTrue(!HomeKeyService.uncovered("com.netflix.ninja", homes, shown = false))
        assertTrue(!HomeKeyService.uncovered("com.mashhadmax.tv", homes, shown = true))
    }

    @Test
    fun theSunStandsOnTheHorizonAtSunriseAndSunsetAndHighestNearDhuhr() {
        val makkah = listOf(337, 418, 744, 928, 1069, 1159)
        val path = SunPath(makkah)
        assertEquals(SunPath.HORIZON, path.y(418), 0.01f)
        assertEquals(SunPath.HORIZON, path.y(1069), 0.01f)
        assertTrue(path.y(744) < SunPath.HORIZON - 140f)
        assertTrue(path.y(337) > SunPath.HORIZON)
        assertTrue(path.y(1159) > SunPath.HORIZON)
        // Right to left, all day long.
        for (m in 338..1159) assertTrue(path.x(m) < path.x(m - 1))
        // Berlin in June: isha close to midnight or past it. Names never touch and never leave the screen.
        listOf(makkah, listOf(160, 283, 788, 1050, 1293, 1432), listOf(160, 283, 788, 1050, 1293, 12), listOf(370, 497, 730, 830, 962, 1075)).forEach { times ->
            val xs = SunPath(times).labels()
            for (i in 1 until xs.size) assertTrue("$times $xs", xs[i - 1] - xs[i] >= SunPath.APART - 0.01f)
            assertTrue("$times $xs", xs.first() <= 900f && xs.last() >= 60f)
            for (m in 0 until 1440) {
                val (at, share) = SunPath(times).sky(m)
                assertTrue("$times $m $at $share", at in 0..9 && share in 0f..1f)
                assertTrue(SunPath(times).x(m) in 0f..960f)
            }
        }
    }

    @Test
    fun theLightChangesWithoutAJumpAndTheOpeningEndsAtNow() {
        val path = SunPath(listOf(337, 418, 744, 928, 1069, 1159))
        assertEquals(1f, path.sunlight(744f), 0f)
        assertEquals(0f, path.sunlight(1200f), 0f)
        assertEquals(0.5f, path.sunlight(1069f + SunPath.DUSK / 2), 0.01f)
        var last = path.sunlight(0f)
        for (m in 1..1440) { val s = path.sunlight(m.toFloat()); assertTrue("$m", Math.abs(s - last) < 0.05f); last = s }
        // The way to now is always forward and never a whole day.
        for (m in 0 until 1440) assertTrue("$m ${path.opening(m)}", m - path.opening(m) in 15f..1320f)
    }

    @Test
    fun everyPhotoHasItsFileAndItsLicenceLine() {
        val folder = java.io.File("src/main/assets/photos")
        val page = java.io.File("../docs/PHOTOS.md").readText()
        assertEquals(Photo.entries.map { "${it.id}.webp" }.toSet(), folder.list()!!.toSet())
        assertEquals(Photo.entries.size, Photo.entries.map { it.id }.toSet().size)
        Photo.entries.forEach { p ->
            // Nobody's work goes in without its page, its maker and its licence written down.
            val line = page.lines().firstOrNull { "`${p.id}`" in it }
            assertTrue(p.id, line != null && p.by in line && "unsplash.com/photos/" in line && "Free to use under the Unsplash License" in line)
            assertEquals(p, Photo.byId(p.id))
        }
        assertEquals(6, Photo.OF_PRAYER.toSet().size)
        assertTrue(Photo.OF_PRAYER.last().hour == Photo.Hour.NIGHT && Photo.OF_PRAYER[2].hour == Photo.Hour.DAY)
        // Nothing chosen, an older saved choice, or a photo a later version took out: it changes with the prayers.
        assertEquals(null, Photo.byId("")); assertEquals(null, Photo.byId("gone"))
        assertEquals("", HomeState.decode(HomeState(cityId = "makkah").encode().substringBeforeLast("\n")).photoId)
        val state = HomeState(cityId = "makkah", countryId = "sa", paletteId = "photos", photoId = "quds_day")
        assertEquals(state, HomeState.decode(state.encode()))
    }

    @Test
    fun theLightNeverStandsStillAndComesBackFromIshaToFajr() {
        // Berlin on the last day of 2026, the night the owner saw it wait at isha. Then June, and Makkah.
        listOf(listOf(370, 497, 730, 830, 961, 1081), listOf(160, 283, 788, 1050, 1293, 12), listOf(337, 418, 744, 928, 1069, 1159)).forEach { times ->
            val path = SunPath(times)
            val fajr = times.first(); val isha = times.last(); val night = (fajr - isha).mod(1440)
            // Isha on the left, fajr on the right, and always closer to fajr by night.
            assertEquals(SunPath.ISHA_X, path.x(isha), 0.5f)
            for (g in 1 until night) assertTrue("$times $g", path.x((isha + g) % 1440) > path.x((isha + g - 1) % 1440))
            assertEquals(SunPath.FAJR_X, path.x(fajr), 0.5f)
            // No jump anywhere: not in place, not in light, not in stars, not at midnight, not at a prayer.
            for (m in 0 until 1440) {
                val a = m.toFloat(); val b = (m + 1) % 1440 * 1f
                assertTrue("$times x $m", Math.abs(path.x(a) - path.x(b)) < 5f)
                assertTrue("$times y $m", Math.abs(path.y(a) - path.y(b)) < 4f)
                listOf(path.starlight(a) - path.starlight(b), path.dawn(a) - path.dawn(b), path.dusk(a) - path.dusk(b), path.daylight(a) - path.daylight(b))
                    .forEachIndexed { i, d -> assertTrue("$times light $i at $m: $d", Math.abs(d) < 0.05f) }
            }
            // No light in the east before fajr.
            for (g in 1 until night) assertEquals(0f, path.dawn(((isha + g) % 1440).toFloat()), 0f)
            // The part between two prayers is the one the gold card names.
            val shown = times.map { "%02d:%02d".format(it / 60, it % 60) }
            for (m in 0 until 1440) assertEquals("$times $m", Prayer.current(shown, m), path.step(m.toFloat()).from)
        }
        val now = SunPath(listOf(370, 497, 730, 830, 961, 1081)).step(316f)
        assertEquals(5, now.from); assertEquals(0, now.to); assertTrue("${now.share}", now.share in 0.92f..0.94f)
    }

    @Test
    fun ramadanIsOneLookInFourColours() {
        assertEquals(5, Palette.LOOKS.size)
        assertEquals(4, Palette.RAMADAN.size)
        assertEquals(1, Palette.LOOKS.count { it.ramadan })
        // Every saved look still leads somewhere: a box that kept one of the four colours stays on it.
        Palette.entries.forEach { p -> assertTrue(p.id, p in Palette.LOOKS || p in Palette.RAMADAN) }
        assertEquals(Palette.DEFAULT, Palette.LOOKS.first())
    }

    @Test
    fun theWeatherLightsTheSkyAndAnUnknownCodeLeavesItClear() {
        assertEquals(0f, Air.of(0, 20).cover, 0f)
        assertEquals(0f, Air.of(1234, 20).cover, 0f)
        assertTrue(Air.of(3, 10).cover > Air.of(2, 10).cover)
        assertTrue(Air.of(65, 9).rain > Air.of(61, 9).rain)
        assertTrue(Air.of(73, -2).snow > 0f && Air.of(73, -2).rain == 0f)
        assertTrue(Air.of(45, 4).fog > 0f)
        // Every code that has words in Arabic, other than a clear sky, changes the picture too.
        (0..99).filter { Weather.describe(it).isNotEmpty() && it != 0 }.forEach { assertTrue("$it", Air.of(it, 20).cover > 0f) }
    }
}
