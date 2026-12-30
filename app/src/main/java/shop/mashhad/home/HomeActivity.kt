package shop.mashhad.home

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Outline
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Date
import java.util.Locale

class HomeActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())

    /** Arabic names with western digits, the same digits the Mashhad app and the prayer card use. */
    private val arabic = Locale.forLanguageTag("ar-u-nu-latn")
    private val clock24 = SimpleDateFormat("HH:mm", arabic)
    private val clock12 = SimpleDateFormat("h:mm a", arabic)
    private val dateFormat = SimpleDateFormat("EEEE d MMMM yyyy", arabic)
    private lateinit var store: HomeStore
    private lateinit var look: Look
    private lateinit var root: FrameLayout

    /** The whole home screen: backdrop and content. Settings shrink it into a live preview. */
    private lateinit var stage: FrameLayout
    private lateinit var home: FrameLayout
    private var lanterns: List<Lantern> = emptyList()
    private var dhikr: DhikrArch? = null
    private var dailyCard: DailyCard? = null
    private var clockView: TextView? = null
    private var dateView: TextView? = null
    private var hijriView: TextView? = null
    private var prayerBoard: PrayerBoard? = null
    private var weatherBoard: WeatherBoard? = null
    private var weatherAsked = 0L
    private var overlay: View? = null
    private var homeGuide: View? = null
    private var overlayBack: (() -> Unit)? = null
    private var reader: Reader? = null
    private var previewing = false
    private var focusBeforeOverlay: View? = null
    private var shownKey: String? = null
    private val appTiles = LinkedHashMap<String, View>()

    private val tick = object : Runnable {
        override fun run() {
            val now = Date()
            val state = store.load()
            // The big clock is the box's own clock. The prayer card names its city itself.
            clockView?.text = (if (state.clock12) clock12 else clock24).format(now)
            dateView?.text = dateFormat.format(now)
            hijriView?.text = Hijri.format(LocalDate.now(), state.hijriShift)
            prayerBoard?.let { showPrayerTimes(it) }
            showWeather()
            val delay = 60_000L - (now.time % 60_000L)
            handler.postDelayed(this, delay.coerceIn(1_000L, 60_000L))
        }
    }

    /** Every 20 seconds the arch moves to the next dhikr, and the day card turns between ayah and hadith. */
    private val turn = object : Runnable {
        override fun run() {
            dhikr?.next()
            dailyCard?.let { flip(it) }
            handler.postDelayed(this, TURN_EVERY)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = HomeStore(this)
        look = Look(this)
        root = FrameLayout(this)
        stage = FrameLayout(this)
        root.addView(stage, match())
        setContentView(root)
        buildStage()
    }

    /** The backdrop of the chosen look, and the empty layer above it. */
    private fun buildStage() {
        Look.palette = store.load().palette
        lanterns.forEach { it.still() }
        stage.removeAllViews()
        root.setBackgroundColor(Look.NIGHT)
        if (Look.palette.ramadan) {
            stage.addView(NightSky(this, Look.palette), match())
            // The two hang in the empty stretch between the date and the two small buttons.
            lanterns = listOf(Lantern(this, Look.palette, 4_600L) to 250, Lantern(this, Look.palette, 5_700L) to 340).map { (lantern, x) ->
                stage.addView(lantern, FrameLayout.LayoutParams(dp(Lantern.WIDTH.toInt()), dp(Lantern.HEIGHT.toInt()), Gravity.TOP or Gravity.LEFT).apply {
                    leftMargin = dp(x - Lantern.WIDTH.toInt() / 2)
                })
                lantern
            }
        } else {
            lanterns = emptyList()
            // The same backdrop as the Mashhad app, so the box feels like one product.
            stage.addView(ImageView(this).apply {
                setImageResource(R.drawable.cinema_background)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }, match())
        }
        home = FrameLayout(this)
        stage.addView(home, match())
        shownKey = null
        showHome()
        moveLanterns()
    }

    override fun onResume() {
        super.onResume()
        // Back from the system's home-app screen: the guide behind it has done its work.
        homeGuide?.let { root.removeView(it) }
        homeGuide = null
        if (overlay == null) refreshHome()
        openStartApp()
        startClock()
        moveLanterns()
        handler.removeCallbacks(turn)
        handler.postDelayed(turn, TURN_EVERY)
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        handler.removeCallbacks(turn)
        lanterns.forEach { it.stop() }
        super.onPause()
    }

    /**
     * A satellite receiver's owner expects the box to start on the channels. If an app was chosen for that,
     * it opens the first time the home screen shows after the box starts, and only shortly after the start.
     * From then on, Home brings this screen.
     */
    private fun openStartApp() {
        val boot = bootId()
        if (boot == store.lastBoot()) return
        store.saveBoot(boot)
        val wanted = store.load().startPackage
        if (wanted.isEmpty() || android.os.SystemClock.elapsedRealtime() > START_WINDOW) return
        AppList.load(this).firstOrNull { it.packageName == wanted }?.let { launchApp(it) }
    }

    /** A number that changes each time the box starts. Before Android 7 it is the start time, to the minute. */
    private fun bootId(): Long {
        if (android.os.Build.VERSION.SDK_INT >= 24) {
            val count = android.provider.Settings.Global.getInt(contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1)
            if (count >= 0) return count.toLong()
        }
        return (System.currentTimeMillis() - android.os.SystemClock.elapsedRealtime()) / 120_000L
    }

    private fun moveLanterns() {
        val move = store.load().lanternsMove
        lanterns.forEach { if (move) it.start() else it.still() }
    }

    /** One timer only: rebuilding the screen must not leave a second one running. */
    private fun startClock() {
        handler.removeCallbacks(tick)
        tick.run()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        reader?.let { return readerKey(it, event) }
        val back = event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_ESCAPE
        if (back) {
            // Back goes one step: from a list inside settings to settings, and from there to the home screen.
            if (event.action == KeyEvent.ACTION_UP) overlayBack?.invoke()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    /** Rebuilds only when something changed, so returning from an app keeps the remote where it was. */
    private fun refreshHome() {
        if (homeKey() != shownKey) showHome()
    }

    /** Everything the home screen is built from: choices, the day, and installed apps. */
    private fun homeKey(): String {
        val state = store.load()
        val day = Cities.byId(state.cityId)?.let { LocalDate.now(it.zoneId()) }
        return listOf(state.encode(), day, LocalDate.now(), installedMax(), AppList.fingerprint(this)).joinToString("\n")
    }

    private fun showHome() {
        shownKey = homeKey()
        val focused = home.findFocus()
        val focusedApp = appTiles.entries.firstOrNull { it.value === focused }?.key
        appTiles.clear()
        prayerBoard = null
        weatherBoard = null
        dhikr = null
        dailyCard = null
        home.removeAllViews()
        // While a list or settings is open, the screen behind stays visible but out of the remote's reach.
        home.descendantFocusability = if (overlay == null) ViewGroup.FOCUS_AFTER_DESCENDANTS else ViewGroup.FOCUS_BLOCK_DESCENDANTS
        val state = store.load()
        val page = column().apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            // Inside the part of the picture every TV shows (about 5% is lost at each edge on some sets).
            setPadding(dp(40), dp(27), dp(40), dp(17))
        }
        home.addView(page, match())

        // The top line is the clock and the date only. The two buttons stay, small, in the corner,
        // so the cards below get the room (owner, 2026-12-30). The app's name is not shown here.
        val settings = textButton(getString(R.string.settings), small = true) { openSettings(0) }.apply { tag = TAG_SETTINGS }
        val adhkar = textButton(getString(R.string.adhkar), small = true) { openAdhkar() }
        val header = row().apply { gravity = Gravity.CENTER_VERTICAL }
        clockView = label("--:--", 46f, Look.GOLD, true)
        header.addView(clockView)
        dateView = label("", 15f, Look.IVORY, false)
        hijriView = label("", 15f, Look.GOLD, false)
        val dates = column()
        dates.addView(dateView)
        dates.addView(hijriView, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(2) })
        header.addView(dates, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(18) })
        // The weather sits beside the date, behind a thin gold line, and only once there is a reading.
        val weather = row().apply {
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
        }
        weather.addView(View(this).apply { setBackgroundColor(Look.alpha(Look.GOLD, 0x66)) }, LinearLayout.LayoutParams(dp(1), dp(34)))
        val degrees = label("", 30f, Look.IVORY, true)
        weather.addView(degrees, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(18) })
        val sky = label("", 15f, Look.IVORY, false)
        val place = label("", 12f, Look.MUTED, false)
        val words = column()
        words.addView(sky)
        words.addView(place, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(2) })
        weather.addView(words, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(10) })
        weatherBoard = WeatherBoard(weather, degrees, sky, place)
        header.addView(weather, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(18) })
        header.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        header.addView(adhkar)
        header.addView(space(8))
        header.addView(settings)
        page.addView(header, LinearLayout.LayoutParams(MATCH, dp(56)))

        // Right half: the text of the day. Left half: the prayer times. Either can be hidden, and keeps its half.
        val right: View? = when {
            !state.showDaily -> null
            Look.palette.ramadan -> DhikrArch(this, Look.palette, look).also { dhikr = it }
            else -> dayCard()
        }
        val left: View? = if (state.showPrayer) prayerCard(state) else null
        if (right != null || left != null) {
            val cards = row()
            cards.addView(right ?: View(this), LinearLayout.LayoutParams(0, MATCH, 1f))
            cards.addView(left ?: View(this), LinearLayout.LayoutParams(0, MATCH, 1f).apply { marginStart = dp(14) })
            page.addView(gap(12))
            page.addView(cards, LinearLayout.LayoutParams(MATCH, dp(212)))
        }

        page.addView(gap(14))
        page.addView(heading(getString(R.string.apps), 17f))
        page.addView(gap(4))
        // The row runs to both screen edges, past the page padding, so tiles slide under the edge.
        page.addView(appRow(state), LinearLayout.LayoutParams(MATCH, WRAP).apply {
            marginStart = -dp(40)
            marginEnd = -dp(40)
        })

        val cardButtons = ArrayList<View>()
        collectTagged(page, TAG_CARD_BUTTON, cardButtons)
        val appButtons = ArrayList<View>()
        collectTagged(page, TAG_APP, appButtons)
        val below = cardButtons.firstOrNull()?.id ?: appButtons.firstOrNull()?.id ?: settings.id
        cardButtons.forEachIndexed { index, button ->
            button.nextFocusDownId = appButtons.firstOrNull()?.id ?: settings.id
            // The left card sits under the settings button, the right one under adhkar.
            button.nextFocusUpId = if (button === left) settings.id else adhkar.id
            if (index > 0) button.nextFocusRightId = cardButtons[index - 1].id
            if (index + 1 < cardButtons.size) button.nextFocusLeftId = cardButtons[index + 1].id
        }
        appButtons.forEach { it.nextFocusUpId = cardButtons.firstOrNull()?.id ?: adhkar.id }
        settings.nextFocusDownId = cardButtons.lastOrNull()?.id ?: below
        adhkar.nextFocusDownId = below
        if (overlay == null) {
            // The screen opens on Mashhad, the first tile. Wait for layout: the row can only place
            // itself on a tile once its width is known, and asking earlier leaves the tile off screen.
            val start = appTiles[focusedApp] ?: appButtons.firstOrNull()
            if (start == null) settings.requestFocus() else start.post { if (overlay == null) start.requestFocus() }
        }
        startClock()
    }

    /** The ayah and the hadith of today, turning between the two. OK opens them in full. */
    private fun dayCard(): View {
        val card = card(column()).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            tag = TAG_CARD_BUTTON
            setOnFocusChangeListener { view, focused -> view.background = look.card(focused) }
            setOnClickListener { openToday(::backHome) }
        }
        val top = row().apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(View(this).apply { background = look.bar() }, LinearLayout.LayoutParams(dp(4), dp(19)))
        val title = label("", 20f, Look.IVORY, true)
        top.addView(title, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(8) })
        card.addView(top)
        val text = scripture(21f, 3)
        card.addView(text, LinearLayout.LayoutParams(MATCH, 0, 1f).apply { topMargin = dp(4) })
        val source = label("", 12f, Look.GOLD, false)
        card.addView(source)
        val today = LocalDate.now()
        val board = DailyCard(title, text, source, Daily.ayahOf(today), Daily.hadithOf(today))
        fill(board)
        dailyCard = board
        return card
    }

    private fun fill(board: DailyCard) {
        val entry = if (board.onAyah) board.ayah else board.hadith
        board.title.text = getString(if (board.onAyah) R.string.ayah_today else R.string.hadith_today)
        board.text.text = entry.text
        board.source.text = entry.source
    }

    private fun flip(board: DailyCard) {
        board.onAyah = !board.onAyah
        board.text.animate().alpha(0f).setDuration(350L).withEndAction {
            fill(board)
            board.text.animate().alpha(1f).setDuration(350L).start()
        }.start()
    }

    /**
     * The prayer card. On top: which prayer time it is now, and how long is left until the next one.
     * Below: all the times, with the current one marked. OK on the card changes the place.
     */
    private fun prayerCard(state: HomeState): View {
        val city = Cities.byId(state.cityId)
        val country = Cities.countryById(state.countryId) ?: city?.let { Cities.countryById(it.countryId) }
        val card = card(column()).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            tag = TAG_CARD_BUTTON
            setOnFocusChangeListener { view, focused -> view.background = look.card(focused) }
            setOnClickListener {
                if (country != null && city == null) openCities(country.id, ::backHome) { backHome() } else openCountries(::backHome) { backHome() }
            }
        }
        val top = row().apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(heading(getString(R.string.prayer), 18f), LinearLayout.LayoutParams(0, WRAP, 1f))
        card.addView(top)
        if (city == null) {
            val hint = if (country == null) getString(R.string.pick_country) else "${country.name} · ${getString(R.string.pick_city)}"
            card.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
            card.addView(label(hint, 20f, Look.GOLD, true))
            card.addView(label(getString(R.string.ok_to_choose), 13f, Look.MUTED, false))
            card.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
            return card
        }
        top.addView(label(listOfNotNull(country?.name, city.name).joinToString(" · "), 13f, Look.GOLD, false))

        // Now, on the right: the prayer time we are in. On the left: the time left until the next one.
        val now = row().apply { gravity = Gravity.CENTER_VERTICAL }
        val nowCol = column()
        nowCol.addView(label(getString(R.string.now), 13f, Look.MUTED, false))
        val current = label("", 25f, Look.IVORY, true)
        nowCol.addView(current)
        now.addView(nowCol, LinearLayout.LayoutParams(0, WRAP, 1f))
        val leftCol = column().apply { gravity = Gravity.END }
        val leftFor = label("", 13f, Look.MUTED, false)
        val left = label("", 29f, Look.GOLD, true)
        leftCol.addView(leftFor)
        leftCol.addView(left)
        now.addView(leftCol)
        card.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        card.addView(now)
        card.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))

        val names = listOf(R.string.fajr, R.string.sunrise, R.string.dhuhr, R.string.asr, R.string.maghrib, R.string.isha)
        val cells = ArrayList<LinearLayout>()
        val nameViews = ArrayList<TextView>()
        val timeViews = ArrayList<TextView>()
        val table = row()
        names.forEach { name ->
            val cell = column().apply { gravity = Gravity.CENTER }
            val nameView = label(getString(name), 12f, Look.MUTED, false)
            val timeView = label("--:--", 17f, Look.IVORY, true)
            cell.addView(nameView)
            cell.addView(timeView)
            cells += cell
            nameViews += nameView
            timeViews += timeView
            table.addView(cell, LinearLayout.LayoutParams(0, MATCH, 1f).apply { if (cells.size > 1) marginStart = dp(4) })
        }
        card.addView(table, LinearLayout.LayoutParams(MATCH, dp(54)))

        val board = PrayerBoard(city, state.prayerMethod(city), state.hanafiAsr(city), names.map { getString(it) }, cells, nameViews, timeViews, current, leftFor, left)
        prayerBoard = board
        showPrayerTimes(board)
        return card
    }

    /**
     * Shows the last reading for the chosen city, and asks for a new one when it is an hour old.
     * With the weather hidden in settings, or no city chosen, the box asks nobody.
     */
    private fun showWeather() {
        val board = weatherBoard ?: return
        val state = store.load()
        val city = Cities.byId(state.cityId)
        if (!state.showWeather || city == null) {
            board.box.visibility = View.GONE
            return
        }
        val now = System.currentTimeMillis()
        val reading = store.weather()?.takeIf { it.cityId == city.id && now - it.atMillis in 0..Weather.SHOWN_FOR }
        if (reading == null) {
            board.box.visibility = View.GONE
        } else {
            board.degrees.text = String.format(Locale.ROOT, "%d°", reading.degrees)
            board.sky.text = Weather.describe(reading.code)
            board.place.text = city.name
            board.box.visibility = View.VISIBLE
        }
        val fresh = reading != null && now - reading.atMillis < Weather.FRESH_FOR
        if (fresh || now - weatherAsked < Weather.RETRY_AFTER) return
        weatherAsked = now
        Thread {
            val got = try {
                val conn = java.net.URL(Weather.url(city)).openConnection() as java.net.HttpURLConnection
                try {
                    conn.connectTimeout = 8000
                    conn.readTimeout = 8000
                    Weather.parse(conn.inputStream.bufferedReader().use { it.readText() }, city.id, System.currentTimeMillis())
                } finally {
                    conn.disconnect()
                }
            } catch (_: Exception) {
                null
            }
            if (got != null) runOnUiThread {
                store.saveWeather(got)
                showWeather()
            }
        }.start()
    }

    /** Fills the times, the current prayer and the time left. Runs every minute with the clock. */
    private fun showPrayerTimes(board: PrayerBoard) {
        val now = ZonedDateTime.now(board.city.zoneId())
        val t = Prayer.times(board.city, now.toLocalDate(), board.method, board.hanafiAsr)
        // A launcher stays on screen for days, so the times follow the date without a rebuild.
        val all = listOf(t.fajr, t.sunrise, t.dhuhr, t.asr, t.maghrib, t.isha)
        all.forEachIndexed { index, value -> board.times[index].text = value }
        val minute = now.hour * 60 + now.minute
        val current = Prayer.current(all, minute)
        val next = Prayer.upcoming(all.filterIndexed { index, _ -> index != SUNRISE }, minute)
        val nextCell = if (next.index >= SUNRISE) next.index + 1 else next.index
        board.cells.forEachIndexed { index, cell ->
            val isNow = index == current
            cell.background = if (isNow) look.nowPrayer() else null
            board.names[index].setTextColor(if (isNow) Look.NIGHT else Look.MUTED)
            board.names[index].typeface = if (isNow) look.bold else look.regular
            board.times[index].setTextColor(if (isNow) Look.NIGHT else Look.IVORY)
        }
        // Fajr ends at sunrise, so between sunrise and dhuhr no prayer time is running.
        board.current.text = if (current == SUNRISE) getString(R.string.after_sunrise) else getString(R.string.time_of, board.titles[current])
        board.leftFor.text = getString(R.string.left_for, board.titles[nextCell])
        board.left.text = if (next.minutes < 60) getString(R.string.minutes, next.minutes)
        else String.format(Locale.ROOT, "%d:%02d", next.minutes / 60, next.minutes % 60)
    }

    /** Mashhad first, then every other app by name. */
    private fun appRow(state: HomeState): View {
        val installed = installedMax().map { it.packageName }
        val mashhad = MaxCatalog.forRow(installed, state.chosenPackage)
        val all = AppList.load(this)
        val ours = all.firstOrNull { it.packageName == mashhad }
        val others = all.filterNot { app ->
            // An older app with the very same name is left out too, so the row never says «مشهد» twice.
            app.packageName in OWN_PACKAGES || app.packageName in MaxCatalog.packages ||
                (ours != null && app.label.trim() == getString(R.string.mashhad_app))
        }
        val strip = row().apply { setPadding(dp(40), dp(10), dp(40), dp(10)) }
        val first = if (ours != null) {
            appTile(ours.label.let { getString(R.string.mashhad_app) }, ours.banner, ours.icon, true) { launchApp(ours) }
        } else {
            // Not installed: the approved logo, from its file and untouched, opens the official download.
            appTile(getString(R.string.get_mashhad), getDrawable(R.drawable.mashhad_logo), null, true) { downloadOfficial() }
        }
        appTiles[mashhad ?: "mashhad-download"] = first
        strip.addView(first, LinearLayout.LayoutParams(dp(150), dp(118)))
        others.forEach { app ->
            val tile = appTile(app.label, app.banner, app.icon, false) { launchApp(app) }
            appTiles[app.packageName] = tile
            strip.addView(tile, LinearLayout.LayoutParams(dp(150), dp(118)).apply { marginStart = dp(12) })
        }
        return HorizontalScrollView(this).apply {
            isFocusable = false
            isHorizontalScrollBarEnabled = false
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            clipChildren = false
            addView(strip)
        }
    }

    private fun appTile(name: String, wide: Drawable?, icon: Drawable?, ours: Boolean, onOk: () -> Unit): View {
        fun shape(focused: Boolean) = if (ours) look.ours(focused) else look.tile(focused)
        val tile = column().apply {
            id = View.generateViewId()
            gravity = Gravity.CENTER
            isFocusable = true
            // Also when the box was last touched by a mouse or air-remote pointer: the first screen still opens on Mashhad.
            isFocusableInTouchMode = true
            tag = TAG_APP
            setPadding(dp(8), dp(8), dp(8), dp(6))
            background = shape(false)
            setOnFocusChangeListener { view, focused ->
                view.background = shape(focused)
                grow(view, focused, 1.06f)
            }
            setOnClickListener { onOk() }
        }
        if (wide != null) {
            // A TV app brings a wide picture made for launchers. It fills the tile like a poster.
            tile.addView(ImageView(this).apply {
                setImageDrawable(wide)
                scaleType = if (icon == null) ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP
                clipToOutline = true
                outlineProvider = rounded(8)
            }, LinearLayout.LayoutParams(MATCH, 0, 1f))
        } else {
            tile.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
            tile.addView(ImageView(this).apply {
                setImageDrawable(icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }, LinearLayout.LayoutParams(dp(54), dp(54)))
            tile.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        }
        tile.addView(label(name, 13f, if (ours) Look.GOLD else Look.IVORY, ours).apply { gravity = Gravity.CENTER })
        return tile
    }

    // ---- Lists that open over the home screen ----

    private fun openCountries(back: () -> Unit, done: () -> Unit) {
        // The device clock already says roughly where the user is, so that country comes first.
        val here = Cities.countryOfZone(java.util.TimeZone.getDefault().id)
        val countries = listOfNotNull(here) + Cities.countries.filter { it.id != here?.id }
        val rows = countries.map { country ->
            val title = if (country == here) "${country.name} · ${getString(R.string.by_device_clock)}" else country.name
            title to {
                val only = Cities.inCountry(country.id).singleOrNull()
                val state = store.load()
                // A method picked for one country is rarely right in another, so go back to automatic.
                val moved = if (state.countryId == country.id) state else state.copy(methodId = "", asr = "")
                store.save(moved.copy(countryId = country.id, cityId = only?.id.orEmpty()))
                if (only == null) openCities(country.id, { openCountries(back, done) }, done) else done()
            }
        }
        showList(getString(R.string.pick_country), rows, back = back)
    }

    private fun openCities(countryId: String, back: () -> Unit, done: () -> Unit) {
        val rows = Cities.inCountry(countryId).map { city ->
            city.name to {
                store.save(store.load().copy(countryId = countryId, cityId = city.id))
                done()
            }
        }
        showList(getString(R.string.pick_city), rows, back = back)
    }

    /** Which app the box starts on. Apps that look like a receiver's live TV come first. */
    private fun openStartApps(back: () -> Unit, done: () -> Unit) {
        val apps = AppList.load(this).filterNot { it.packageName in OWN_PACKAGES }
        val sorted = apps.filter { AppList.looksLikeLiveTv(it.packageName, it.label) } + apps.filterNot { AppList.looksLikeLiveTv(it.packageName, it.label) }
        val rows = listOf<Pair<String, () -> Unit>>(
            getString(R.string.start_home) to {
                store.save(store.load().copy(startPackage = ""))
                done()
            },
        ) + sorted.map { app ->
            app.label to {
                store.save(store.load().copy(startPackage = app.packageName))
                done()
            }
        }
        val current = store.load().startPackage
        showList(getString(R.string.set_start), rows, startAt = sorted.indexOfFirst { it.packageName == current } + 1, back = back)
    }

    private fun openMethods(city: City, back: () -> Unit, done: () -> Unit) {
        val automatic = "${getString(R.string.method_auto)} · ${PrayerMethod.ofCountry(city.countryId).title}"
        val choices = listOf(automatic to "") + PrayerMethod.entries.map { it.title to it.id }
        val rows = choices.map { (title, id) ->
            title to {
                store.save(store.load().copy(methodId = id))
                done()
            }
        }
        showList(getString(R.string.method), rows, back = back)
    }

    private fun openAdhkar() {
        val rows = listOf<Pair<String, () -> Unit>>(getString(R.string.today) to { openToday(::openAdhkar) }) +
            Adhkar.groups.map { group ->
                group.title to { openReader(group.title, group.items.map { ReaderItem(it.text, times(it.count)) }, ::openAdhkar) }
            }
        showList(getString(R.string.adhkar), rows, back = ::backHome)
    }

    private fun openToday(back: () -> Unit) {
        val today = LocalDate.now()
        val ayah = Daily.ayahOf(today)
        val hadith = Daily.hadithOf(today)
        openReader(
            getString(R.string.today),
            listOf(
                ReaderItem(ayah.text, "${getString(R.string.ayah_today)} · ${ayah.source}"),
                ReaderItem(hadith.text, "${getString(R.string.hadith_today)} · ${hadith.source}"),
            ),
            back,
        )
    }

    private fun times(count: Int): String = when {
        count <= 1 -> getString(R.string.once)
        count == 2 -> getString(R.string.twice)
        count <= 10 -> getString(R.string.times_few, count)
        else -> getString(R.string.times_many, count)
    }

    private fun showList(title: String, rows: List<Pair<String, () -> Unit>>, startAt: Int = 0, back: () -> Unit) {
        val scrim = FrameLayout(this).apply {
            setBackgroundColor(Look.SCRIM)
            isClickable = true
        }
        val panel = sheet()
        panel.addView(heading(title, 22f))
        panel.addView(gap(2))
        panel.addView(label(getString(R.string.back_hint), 13f, Look.MUTED, false))
        panel.addView(gap(12))
        val list = column()
        var first: View? = null
        rows.forEachIndexed { index, (titleText, action) ->
            val item = listRow(titleText, action)
            if (index == startAt) first = item
            list.addView(item, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(8) })
        }
        panel.addView(scroller(list), LinearLayout.LayoutParams(MATCH, 0, 1f))
        // A short list is a small panel in the middle; a long one fills the height and scrolls.
        scrim.addView(panel, FrameLayout.LayoutParams(dp(600), WRAP, Gravity.CENTER).apply {
            topMargin = dp(28)
            bottomMargin = dp(28)
        })
        setOverlay(scrim, back)
        first?.requestFocus()
    }

    // ---- Reading a text in full ----

    /** One text at a time, large. The remote turns the pages itself, so nothing here needs focus. */
    private fun openReader(title: String, items: List<ReaderItem>, back: () -> Unit) {
        if (items.isEmpty()) return
        val scrim = FrameLayout(this).apply {
            setBackgroundColor(Look.SCRIM)
            isClickable = true
        }
        val panel = sheet()
        val top = row().apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(heading(title, 22f), LinearLayout.LayoutParams(0, WRAP, 1f))
        val counter = label("", 14f, Look.MUTED, false)
        top.addView(counter)
        panel.addView(top)
        panel.addView(gap(12))
        val text = scripture(25f, Int.MAX_VALUE)
        val scroll = scroller(text)
        panel.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        panel.addView(gap(10))
        val note = label("", 15f, Look.GOLD, true)
        panel.addView(note)
        panel.addView(gap(6))
        panel.addView(label(getString(R.string.reader_hint), 12f, Look.MUTED, false))
        scrim.addView(panel, FrameLayout.LayoutParams(dp(780), MATCH, Gravity.CENTER).apply {
            topMargin = dp(30)
            bottomMargin = dp(30)
        })
        setOverlay(scrim, back)
        reader = Reader(items, text, scroll, counter, note).also { showPage(it) }
    }

    private fun showPage(r: Reader) {
        val item = r.items[r.index]
        r.text.text = item.text
        r.note.text = item.note
        r.counter.text = String.format(Locale.ROOT, "%d / %d", r.index + 1, r.items.size)
        r.scroll.scrollTo(0, 0)
    }

    private fun readerKey(r: Reader, event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        when (event.keyCode) {
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> if (event.action == KeyEvent.ACTION_UP) overlayBack?.invoke()
            // Arabic reads to the left, so left is forward.
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (down && r.index + 1 < r.items.size) {
                r.index++
                showPage(r)
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (down && r.index > 0) {
                r.index--
                showPage(r)
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> if (down) r.scroll.smoothScrollBy(0, dp(120))
            KeyEvent.KEYCODE_DPAD_UP -> if (down) r.scroll.smoothScrollBy(0, -dp(120))
            else -> return super.dispatchKeyEvent(event)
        }
        return true
    }

    // ---- Settings, with the home screen itself as a live preview ----

    private class Setting(val name: String, val value: String, val run: () -> Unit)

    private fun settingRows(at: Int): List<Setting> {
        val state = store.load()
        val city = Cities.byId(state.cityId)
        val country = Cities.countryById(state.countryId)
        val again = { openSettings(at) }
        /** A choice that changes on the spot: save it, redraw the preview, and stay on the same line. */
        fun change(next: HomeState) {
            store.save(next)
            applyChange()
            openSettings(at)
        }
        val rows = ArrayList<Setting>()
        val looks = Palette.entries
        rows += Setting(getString(R.string.set_look), lookName(state.palette)) {
            change(state.copy(paletteId = looks[(looks.indexOf(state.palette) + 1) % looks.size].id))
        }
        if (state.palette.ramadan) {
            rows += Setting(getString(R.string.lanterns), getString(if (state.lanternsMove) R.string.lanterns_move else R.string.lanterns_still)) {
                change(state.copy(lanternsMove = !state.lanternsMove))
            }
        }
        // A test box can hold several editions of Mashhad. The row shows one tile, and this picks which.
        val editions = installedMax()
        if (editions.size > 1) {
            val shown = MaxCatalog.forRow(editions.map { it.packageName }, state.chosenPackage)
            val at = editions.indexOfFirst { it.packageName == shown }.coerceAtLeast(0)
            rows += Setting(getString(R.string.set_edition), "${editions[at].title} · ${editions[at].version}") {
                change(state.copy(chosenPackage = editions[(at + 1) % editions.size].packageName))
            }
        }
        rows += Setting(getString(R.string.set_clock), getString(if (state.clock12) R.string.clock_12 else R.string.clock_24)) {
            change(state.copy(clock12 = !state.clock12))
        }
        val hijri = when (state.hijriShift) {
            1 -> R.string.hijri_plus
            -1 -> R.string.hijri_minus
            else -> R.string.hijri_same
        }
        rows += Setting(getString(R.string.set_hijri), getString(hijri)) {
            change(state.copy(hijriShift = when (state.hijriShift) { 0 -> 1; 1 -> -1; else -> 0 }))
        }
        rows += Setting(getString(R.string.weather), getString(if (state.showWeather) R.string.shown_m else R.string.hidden_m)) {
            change(state.copy(showWeather = !state.showWeather))
        }
        rows += Setting(getString(R.string.set_daily), getString(if (state.showDaily) R.string.shown else R.string.hidden)) {
            change(state.copy(showDaily = !state.showDaily))
        }
        rows += Setting(getString(R.string.prayer), getString(if (state.showPrayer) R.string.shown else R.string.hidden)) {
            change(state.copy(showPrayer = !state.showPrayer))
        }
        val place = listOfNotNull(country?.name, city?.name).joinToString(" · ").ifEmpty { getString(R.string.not_chosen) }
        val chosen = {
            applyChange()
            openSettings(at)
        }
        rows += Setting(getString(R.string.set_place), place) { openCountries(again, chosen) }
        if (city != null) {
            rows += Setting(getString(R.string.method), state.prayerMethod(city).title) { openMethods(city, again, chosen) }
            rows += Setting(getString(R.string.asr), getString(if (state.hanafiAsr(city)) R.string.asr_hanafi else R.string.asr_standard)) {
                change(state.copy(asr = if (state.hanafiAsr(city)) HomeState.STANDARD else HomeState.HANAFI))
            }
        }
        rows += Setting(getString(R.string.set_home), getString(R.string.set_home_do)) {
            // The system's own screen is see-through on some boxes, so ours goes back to the plain home first.
            backHome()
            offerAsHome()
        }
        val startApp = AppList.load(this).firstOrNull { it.packageName == state.startPackage }
        rows += Setting(getString(R.string.set_start), startApp?.label ?: getString(R.string.start_home)) { openStartApps(again, chosen) }
        // Before Android 6 an app may always open itself, and there is nothing to allow.
        val atBoot = android.os.Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(this)
        rows += Setting(getString(R.string.set_boot), getString(if (atBoot) R.string.enabled else R.string.set_home_do)) {
            backHome()
            offerOpenAtBoot()
        }
        return rows
    }

    private fun lookName(palette: Palette): String = when (palette) {
        Palette.MASHHAD -> getString(R.string.look_mashhad)
        Palette.PURPLE -> getString(R.string.look_ramadan, getString(R.string.colour_purple))
        Palette.GREEN -> getString(R.string.look_ramadan, getString(R.string.colour_green))
        Palette.NAVY -> getString(R.string.look_ramadan, getString(R.string.colour_navy))
        Palette.WINE -> getString(R.string.look_ramadan, getString(R.string.colour_wine))
    }

    /** Redraws the home screen behind settings after a choice. A new look needs a new backdrop too. */
    private fun applyChange() {
        if (store.load().palette != Look.palette) buildStage() else refreshHome()
        moveLanterns()
        startClock()
    }

    private fun openSettings(at: Int) {
        val rows = settingRows(at)
        val w = root.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val h = root.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        val left = dp(24)
        val pw = (w * PREVIEW).toInt()
        val ph = (h * PREVIEW).toInt()
        val top = (h - ph) / 2
        setPreview(true, left, top)

        val layer = FrameLayout(this)
        layer.addView(label(getString(R.string.preview), 15f, Look.GOLD, true), FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.LEFT).apply {
            leftMargin = left
            topMargin = top - dp(34)
        })
        layer.addView(View(this).apply { background = look.frame() }, FrameLayout.LayoutParams(pw + dp(4), ph + dp(4), Gravity.TOP or Gravity.LEFT).apply {
            leftMargin = left - dp(2)
            topMargin = top - dp(2)
        })
        val panel = sheet()
        panel.addView(heading(getString(R.string.settings), 22f))
        panel.addView(gap(2))
        panel.addView(label(getString(R.string.settings_hint), 13f, Look.MUTED, false))
        panel.addView(gap(12))
        val list = column()
        var target: View? = null
        rows.forEachIndexed { index, setting ->
            val item = settingRow(setting.name, setting.value) { settingRows(index)[index].run() }
            if (index == at.coerceIn(0, rows.lastIndex)) target = item
            list.addView(item, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(8) })
        }
        panel.addView(scroller(list), LinearLayout.LayoutParams(MATCH, 0, 1f))
        panel.addView(gap(6))
        panel.addView(label("${getString(R.string.app_name)} · ${getString(R.string.version_label, versionName())}", 12f, Look.MUTED, false))
        layer.addView(panel, FrameLayout.LayoutParams(w - left - pw - dp(52), MATCH, Gravity.RIGHT).apply {
            rightMargin = dp(24)
            topMargin = dp(28)
            bottomMargin = dp(28)
        })
        setOverlay(layer, ::backHome)
        target?.requestFocus()
    }

    /** Shrinks the real home screen into the corner, so every choice shows on it at once. */
    private fun setPreview(on: Boolean, left: Int = 0, top: Int = 0) {
        previewing = on
        stage.pivotX = 0f
        stage.pivotY = 0f
        stage.scaleX = if (on) PREVIEW else 1f
        stage.scaleY = if (on) PREVIEW else 1f
        stage.translationX = if (on) left.toFloat() else 0f
        stage.translationY = if (on) top.toFloat() else 0f
    }

    private fun setOverlay(view: View, back: () -> Unit) {
        if (overlay == null) focusBeforeOverlay = home.findFocus()
        overlay?.let { root.removeView(it) }
        reader = null
        home.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        overlay = view
        overlayBack = back
        root.addView(view, match())
    }

    /** Closes whatever is open and puts the remote back where it was. */
    private fun backHome() {
        val returnTo = focusBeforeOverlay
        val fromSettings = previewing
        overlay?.let { root.removeView(it) }
        overlay = null
        overlayBack = null
        reader = null
        focusBeforeOverlay = null
        setPreview(false)
        home.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        refreshHome()
        if (returnTo != null && returnTo.isAttachedToWindow) {
            returnTo.requestFocus()
            return
        }
        // The screen was rebuilt, so the old view is gone: settings returns to its own button.
        val wanted = ArrayList<View>()
        collectTagged(home, if (fromSettings) TAG_SETTINGS else TAG_CARD_BUTTON, wanted)
        if (wanted.isEmpty()) collectTagged(home, TAG_SETTINGS, wanted)
        wanted.firstOrNull()?.requestFocus()
    }

    /**
     * Opens the system's own screen for choosing the home app. Some boxes refuse the choice and go back
     * to their own home screen; for those there is [offerOpenAtBoot].
     */
    private fun offerAsHome() {
        val settings = Intent(android.provider.Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(settings)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, getString(R.string.make_home_hint), Toast.LENGTH_LONG).show()
            return
        }
        showGuide(R.string.guide_title, listOf(R.string.guide_1, R.string.guide_2, R.string.guide_3), R.string.guide_limit)
    }

    /**
     * A box that will not let another app be its home screen still lets an app open itself after it starts,
     * once the user allows it to appear over other apps. Android asks for that permission by name and gives
     * nothing else with it here: the launcher draws nothing over other apps.
     */
    private fun offerOpenAtBoot() {
        if (android.os.Build.VERSION.SDK_INT < 23) return
        val uri = Uri.parse("package:$packageName")
        val screens = listOf(
            Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, uri),
            Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
            Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri),
        )
        val opened = screens.any { screen ->
            try {
                startActivity(screen.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } catch (_: ActivityNotFoundException) {
                false
            }
        }
        if (!opened) {
            Toast.makeText(this, getString(R.string.boot_hint), Toast.LENGTH_LONG).show()
            return
        }
        showGuide(R.string.boot_title, listOf(R.string.boot_1, R.string.boot_2, R.string.boot_3), R.string.boot_limit)
    }

    /**
     * System screens are in English and see-through on some boxes, so ours goes dark behind them and says
     * in Arabic what to press. System lists stand on the left, so the steps stand on the right, above the
     * long line the system writes across the middle, and the last note below it.
     */
    private fun showGuide(title: Int, lines: List<Int>, limit: Int) {
        homeGuide?.let { root.removeView(it) }
        val guide = FrameLayout(this).apply {
            setBackgroundColor(Look.NIGHT)
            isClickable = true
        }
        val steps = column().apply { layoutDirection = View.LAYOUT_DIRECTION_RTL }
        steps.addView(heading(getString(title), 22f))
        steps.addView(gap(14))
        lines.forEach {
            steps.addView(label(getString(it), 18f, Look.IVORY, false).apply { maxLines = 2 })
            steps.addView(gap(10))
        }
        steps.addView(gap(8))
        steps.addView(label(getString(R.string.guide_note), 14f, Look.GOLD, false).apply { maxLines = 2 })
        guide.addView(steps, FrameLayout.LayoutParams(dp(480), WRAP, Gravity.RIGHT or Gravity.TOP).apply {
            rightMargin = dp(48)
            topMargin = dp(56)
        })
        val note = label(getString(limit), 13f, Look.MUTED, false).apply { layoutDirection = View.LAYOUT_DIRECTION_RTL }
        guide.addView(note, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.RIGHT or Gravity.BOTTOM).apply {
            rightMargin = dp(48)
            bottomMargin = dp(60)
        })
        homeGuide = guide
        root.addView(guide, match())
    }

    private fun collectTagged(view: View, tag: String, into: MutableList<View>) {
        if (view.tag == tag) into.add(view)
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) collectTagged(view.getChildAt(i), tag, into)
        }
    }

    private fun downloadOfficial() {
        Toast.makeText(this, getString(R.string.download_starting), Toast.LENGTH_SHORT).show()
        Thread {
            val url = try {
                val conn = java.net.URL(MaxCatalog.OFFICIAL_INDEX).openConnection() as java.net.HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                conn.setRequestProperty("Accept", "application/json")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                MaxCatalog.officialApkUrl(body)
            } catch (_: Exception) {
                null
            }
            runOnUiThread {
                if (url == null) {
                    Toast.makeText(this, getString(R.string.download_failed), Toast.LENGTH_LONG).show()
                } else {
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(this, getString(R.string.download_failed), Toast.LENGTH_LONG).show()
                    }
                }
            }
        }.start()
    }

    /** The app may have been removed or disabled since the row was built. */
    private fun launchApp(app: Launchable) {
        try {
            startActivity(app.intent)
        } catch (_: ActivityNotFoundException) {
            openFailed()
        } catch (_: SecurityException) {
            openFailed()
        }
    }

    private fun openFailed() {
        Toast.makeText(this, getString(R.string.open_failed), Toast.LENGTH_SHORT).show()
        refreshHome()
    }

    private fun installedMax(): List<InstalledMax> {
        val pm = packageManager
        return MaxCatalog.editions.mapNotNull { edition ->
            try {
                @Suppress("DEPRECATION")
                val info = pm.getPackageInfo(edition.packageName, 0)
                InstalledMax(edition.packageName, edition.title, info.versionName ?: "")
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        }
    }

    private fun versionName(): String = try {
        @Suppress("DEPRECATION")
        packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
    } catch (_: PackageManager.NameNotFoundException) {
        ""
    }

    /** A glass panel like the ones in the Mashhad app. */
    private fun <T : LinearLayout> card(layout: T): T = layout.apply {
        id = View.generateViewId()
        setPadding(dp(18), dp(14), dp(18), dp(14))
        background = look.panel()
        isFocusable = false
        clipChildren = false
        clipToPadding = false
    }

    /** A title with the short gold bar the Mashhad app puts beside its section names. */
    private fun heading(value: String, sizeSp: Float): LinearLayout = row().apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(View(context).apply { background = look.bar() }, LinearLayout.LayoutParams(dp(4), dp((sizeSp * 0.95f).toInt())))
        addView(label(value, sizeSp, Look.IVORY, true), LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(8) })
    }

    private fun textButton(value: String, small: Boolean = false, onOk: () -> Unit): TextView {
        return TextView(this).apply {
            id = View.generateViewId()
            text = value
            typeface = look.bold
            setTextColor(Look.IVORY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (small) 12f else 16f)
            includeFontPadding = false
            maxLines = 1
            gravity = Gravity.CENTER
            isFocusable = true
            isFocusableInTouchMode = true
            if (small) setPadding(dp(13), dp(2), dp(13), dp(2)) else setPadding(dp(20), dp(3), dp(20), dp(3))
            minWidth = dp(if (small) 0 else 104)
            background = look.button(false)
            setOnFocusChangeListener { view, focused ->
                view.background = look.button(focused)
                (view as TextView).setTextColor(if (focused) Look.NIGHT else Look.IVORY)
                grow(view, focused, 1.05f)
            }
            setOnClickListener { onOk() }
        }
    }

    /** One line of a list. It fills the panel and does not grow, so the list never cuts it. */
    private fun listRow(value: String, onOk: () -> Unit): TextView {
        return TextView(this).apply {
            id = View.generateViewId()
            text = value
            typeface = look.regular
            setTextColor(Look.IVORY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            includeFontPadding = false
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            textDirection = View.TEXT_DIRECTION_RTL
            isFocusable = true
            isFocusableInTouchMode = true
            setPadding(dp(18), dp(4), dp(18), dp(4))
            background = look.row(false)
            setOnFocusChangeListener { view, focused ->
                view.background = look.row(focused)
                (view as TextView).apply {
                    setTextColor(if (focused) Look.NIGHT else Look.IVORY)
                    typeface = if (focused) look.bold else look.regular
                }
            }
            setOnClickListener { onOk() }
        }
    }

    private fun grow(view: View, focused: Boolean, scale: Float) {
        view.scaleX = if (focused) scale else 1f
        view.scaleY = if (focused) scale else 1f
        // Ask for a little extra so the enlarged item is not flush with the screen edge.
        val extra = dp(28)
        if (focused) view.requestRectangleOnScreen(android.graphics.Rect(-extra, 0, view.width + extra, view.height), false)
    }

    /**
     * Cairo leaves a lot of air above and below a line. The label gives part of it back,
     * so rows of text sit as close as they do in the Mashhad app.
     */
    private fun label(value: String, sizeSp: Float, color: Int, bold: Boolean): TextView {
        return TextView(this).apply {
            text = value
            typeface = if (bold) look.bold else look.regular
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            includeFontPadding = false
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            isFocusable = false
            val px = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, resources.displayMetrics)
            layoutParams = LinearLayout.LayoutParams(WRAP, WRAP).apply {
                topMargin = -(px * 0.26f).toInt()
                bottomMargin = -(px * 0.10f).toInt()
            }
        }
    }

    private fun rounded(radius: Int) = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, dp(radius).toFloat())
        }
    }

    /** Neither cuts a child that grows when the remote lands on it. */
    private fun column() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        clipChildren = false
        clipToPadding = false
    }
    private fun row() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        clipChildren = false
        clipToPadding = false
    }
    private fun gap(size: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(size)) }
    private fun space(size: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(size), 1) }

    private fun match() = FrameLayout.LayoutParams(MATCH, MATCH)
    private fun dp(value: Int) = look.dp(value)

    /** A panel that opens over the screen. Nearly solid, so what is behind does not show through the rows. */
    private fun sheet() = column().apply {
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        background = look.sheet()
        setPadding(dp(26), dp(20), dp(26), dp(16))
        // What scrolls inside goes under the title, never over it.
        clipChildren = true
    }

    /** A short text sits in the middle of the space; a long one starts at the top and scrolls. */
    private fun scroller(child: View) = ScrollView(this).apply {
        isFocusable = false
        isVerticalScrollBarEnabled = false
        isFillViewport = true
        addView(child)
    }

    /** Ayat, hadith and adhkar: the naskh face, with room for its marks above and below the line. */
    private fun scripture(sizeSp: Float, lines: Int) = TextView(this).apply {
        typeface = look.naskh
        setTextColor(Look.IVORY)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setLineSpacing(0f, 1.12f)
        maxLines = lines
        ellipsize = TextUtils.TruncateAt.END
        textDirection = View.TEXT_DIRECTION_RTL
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        isFocusable = false
    }

    /** A setting: its name, and the current choice in a small pill. OK moves to the next choice. */
    private fun settingRow(name: String, value: String, onOk: () -> Unit): View {
        val title = label(name, 16f, Look.IVORY, false)
        val pill = TextView(this).apply {
            text = value
            typeface = look.bold
            setTextColor(Look.GOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            includeFontPadding = false
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(230)
            setPadding(dp(14), dp(1), dp(14), dp(1))
            background = look.pill(false)
        }
        return row().apply {
            id = View.generateViewId()
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            isFocusableInTouchMode = true
            setPadding(dp(18), dp(6), dp(10), dp(6))
            background = look.row(false)
            addView(title, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(pill)
            setOnFocusChangeListener { view, focused ->
                view.background = look.row(focused)
                title.setTextColor(if (focused) Look.NIGHT else Look.IVORY)
                title.typeface = if (focused) look.bold else look.regular
                pill.setTextColor(if (focused) Look.NIGHT else Look.GOLD)
                pill.background = look.pill(focused)
            }
            setOnClickListener { onOk() }
        }
    }

    data class InstalledMax(val packageName: String, val title: String, val version: String)

    /** The views of the prayer card that change with the clock. */
    private class PrayerBoard(
        val city: City,
        val method: PrayerMethod,
        val hanafiAsr: Boolean,
        val titles: List<String>,
        val cells: List<LinearLayout>,
        val names: List<TextView>,
        val times: List<TextView>,
        val current: TextView,
        val leftFor: TextView,
        val left: TextView,
    )

    private class WeatherBoard(val box: View, val degrees: TextView, val sky: TextView, val place: TextView)

    /** The day card, and which of its two texts is showing. */
    private class DailyCard(
        val title: TextView,
        val text: TextView,
        val source: TextView,
        val ayah: Daily.Entry,
        val hadith: Daily.Entry,
        var onAyah: Boolean = true,
    )

    private class ReaderItem(val text: String, val note: String)

    private class Reader(
        val items: List<ReaderItem>,
        val text: TextView,
        val scroll: ScrollView,
        val counter: TextView,
        val note: TextView,
        var index: Int = 0,
    )

    companion object {
        /** The release id and the trial id: the launcher never lists itself or its other build. */
        private val OWN_PACKAGES = setOf("shop.mashhad.home", "shop.mashhad.home.test")
        const val TAG_CARD_BUTTON = "card-button"
        const val TAG_APP = "app-tile"
        const val TAG_SETTINGS = "settings"
        private const val SUNRISE = 1
        private const val TURN_EVERY = 20_000L

        /** The start app opens only in the first minutes after the box starts. */
        private const val START_WINDOW = 5 * 60_000L
        private const val PREVIEW = 0.40f
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
