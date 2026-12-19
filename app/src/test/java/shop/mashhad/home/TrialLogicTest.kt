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
            listOf("com.mashhadmax.tv", "com.mashhadmax.tv.play", "com.mashhadmax.tv.lab"),
            MaxCatalog.editions.map { it.packageName },
        )
    }

    @Test
    fun noInstalledEditionOffersTheOfficialDownload() {
        assertTrue(MaxCatalog.decide(emptyList(), "") is MaxCatalog.Action.Download)
    }

    @Test
    fun oneInstalledEditionOpensIt() {
        val action = MaxCatalog.decide(listOf("com.mashhadmax.tv.play"), "")
        assertEquals(MaxCatalog.Action.Open("com.mashhadmax.tv.play"), action)
    }

    @Test
    fun severalEditionsAskUntilAChoiceIsSaved() {
        val playAndLab = listOf("com.mashhadmax.tv.play", "com.mashhadmax.tv.lab")
        assertTrue(MaxCatalog.decide(playAndLab, "") is MaxCatalog.Action.Choose)
        assertEquals(
            MaxCatalog.Action.Open("com.mashhadmax.tv.lab"),
            MaxCatalog.decide(playAndLab, "com.mashhadmax.tv.lab"),
        )
        assertTrue(MaxCatalog.decide(playAndLab, "com.mashhadmax.tv.missing") is MaxCatalog.Action.Choose)
    }

    @Test
    fun downloaderEditionIsPreferredUntilTheUserPicksAnother() {
        val installed = MaxCatalog.packages.toList()
        assertEquals(MaxCatalog.Action.Open(MaxCatalog.DOWNLOADER), MaxCatalog.decide(installed, ""))
        assertEquals(
            MaxCatalog.Action.Open("com.mashhadmax.tv.play"),
            MaxCatalog.decide(installed, "com.mashhadmax.tv.play"),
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
        )
        assertEquals(state, HomeState.decode(state.encode()))
        assertEquals(HomeState(), HomeState.decode(null))
        assertEquals("sa", HomeState.decode("1\n1\nmakkah\n").countryId)
    }

    @Test
    fun countriesLeadToTheirCities() {
        assertTrue(Cities.countries.size >= 20)
        assertTrue(Cities.inCountry("sa").map { it.id }.containsAll(listOf("makkah", "riyadh", "jeddah")))
        assertEquals("لبنان", Cities.countryById("lb")?.name)
        Cities.all.forEach { city ->
            java.time.ZoneId.of(city.zone)
            assertEquals(city.countryId, Cities.countryById(city.countryId)?.id)
        }
    }

    @Test
    fun makkahTimesStayWithinAMinuteOfTheLeagueReference() {
        val city = Cities.byId("makkah")!!
        val times = Prayer.times(city, LocalDate.of(2026, 12, 19))
        assertTrue(minutesApart(times.fajr, "05:33") <= 1)
        assertTrue(minutesApart(times.sunrise, "06:53") <= 1)
        assertTrue(minutesApart(times.dhuhr, "12:18") <= 1)
        assertTrue(minutesApart(times.asr, "15:22") <= 1)
        assertTrue(minutesApart(times.maghrib, "17:43") <= 1)
        assertTrue(minutesApart(times.isha, "18:58") <= 1)
    }
}
