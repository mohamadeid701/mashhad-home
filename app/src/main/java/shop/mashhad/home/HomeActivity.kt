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
    private val clockFormat = SimpleDateFormat("HH:mm", arabic)
    private val dateFormat = SimpleDateFormat("EEEE d MMMM", arabic)
    private lateinit var store: HomeStore
    private lateinit var look: Look
    private lateinit var root: FrameLayout
    private lateinit var home: FrameLayout
    private lateinit var lanterns: List<Lantern>
    private var dhikr: DhikrArch? = null
    private var clockView: TextView? = null
    private var dateView: TextView? = null
    private var prayerBoard: PrayerBoard? = null
    private var overlay: View? = null
    private var focusBeforeOverlay: View? = null
    private var shownKey: String? = null
    private val appTiles = LinkedHashMap<String, View>()

    private val tick = object : Runnable {
        override fun run() {
            val now = Date()
            // The clock and the prayer times always speak of the same city.
            val zone = prayerBoard?.let { java.util.TimeZone.getTimeZone(it.city.zoneId()) } ?: java.util.TimeZone.getDefault()
            clockFormat.timeZone = zone
            dateFormat.timeZone = zone
            clockView?.text = clockFormat.format(now)
            dateView?.text = dateFormat.format(now)
            prayerBoard?.let { showPrayerTimes(it) }
            val delay = 60_000L - (now.time % 60_000L)
            handler.postDelayed(this, delay.coerceIn(1_000L, 60_000L))
        }
    }

    private val turnDhikr = object : Runnable {
        override fun run() {
            dhikr?.next()
            handler.postDelayed(this, DHIKR_EVERY)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = HomeStore(this)
        look = Look(this)
        buildScreen()
    }

    /** The background and the empty layer above it, in the colours the user picked. */
    private fun buildScreen() {
        Look.palette = store.load().palette
        overlay = null
        focusBeforeOverlay = null
        shownKey = null
        root = FrameLayout(this).apply { setBackgroundColor(Look.NIGHT) }
        root.clipChildren = false
        root.addView(NightSky(this, Look.palette), match())
        // The two hang in the empty stretch between the clock and the name.
        lanterns = listOf(Lantern(this, Look.palette, 4_600L) to 392, Lantern(this, Look.palette, 5_700L) to 650).map { (lantern, x) ->
            root.addView(lantern, FrameLayout.LayoutParams(dp(Lantern.WIDTH.toInt()), dp(Lantern.HEIGHT.toInt()), Gravity.TOP or Gravity.LEFT).apply {
                leftMargin = dp(x - Lantern.WIDTH.toInt() / 2)
            })
            lantern
        }
        home = FrameLayout(this)
        root.addView(home, match())
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        if (overlay == null) refreshHome()
        startClock()
        moveLanterns()
        handler.removeCallbacks(turnDhikr)
        handler.postDelayed(turnDhikr, DHIKR_EVERY)
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        handler.removeCallbacks(turnDhikr)
        lanterns.forEach { it.stop() }
        super.onPause()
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
        val back = event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_ESCAPE
        if (back) {
            if (event.action == KeyEvent.ACTION_UP && overlay != null) {
                val returnTo = focusBeforeOverlay
                closeOverlay()
                refreshHome()
                // Back from a list lands where the remote was, unless the screen had to be rebuilt.
                if (returnTo != null && returnTo.isAttachedToWindow) returnTo.requestFocus()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    /** Rebuilds only when something changed, so returning from an app keeps the remote where it was. */
    private fun refreshHome() {
        if (homeKey() != shownKey) showHome()
    }

    /** Everything the home screen is built from: choices, prayer day, and installed apps. */
    private fun homeKey(): String {
        val state = store.load()
        val day = Cities.byId(state.cityId)?.let { LocalDate.now(it.zoneId()) }
        return listOf(state.encode(), day, installedMax(), AppList.fingerprint(this)).joinToString("\n")
    }

    private fun showHome() {
        overlay = null
        focusBeforeOverlay = null
        shownKey = homeKey()
        val focused = home.findFocus()
        val focusedApp = appTiles.entries.firstOrNull { it.value === focused }?.key
        appTiles.clear()
        prayerBoard = null
        dhikr = null
        home.removeAllViews()
        home.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        val state = store.load()
        val page = column().apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            // Let a focused item grow past its own box instead of being cut.
            clipChildren = false
            clipToPadding = false
            // Inside the part of the picture every TV shows (about 5% is lost at each edge on some sets).
            setPadding(dp(40), dp(27), dp(40), dp(17))
        }
        home.addView(page, match())

        val settings = textButton(getString(R.string.settings)) { openSettings() }.apply { tag = TAG_SETTINGS }
        val header = row().apply { gravity = Gravity.CENTER_VERTICAL }
        val titles = column()
        titles.addView(label(getString(R.string.app_name), 28f, Look.IVORY, true))
        titles.addView(label(getString(R.string.version_label, versionName()), 12f, Look.MUTED, false))
        header.addView(titles, LinearLayout.LayoutParams(0, WRAP, 1f))
        val clockCol = column().apply { gravity = Gravity.END }
        clockView = label("--:--", 52f, Look.GOLD, true)
        dateView = label("", 15f, Look.IVORY, false)
        clockCol.addView(clockView)
        clockCol.addView(dateView, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = -dp(14) })
        header.addView(clockCol)
        header.addView(space(20))
        header.addView(settings)
        page.addView(header)

        val installed = installedMax()
        val cardViews = ArrayList<View>()
        if (MAX_CARD && state.showMax) cardViews += maxCard(state, installed)
        // Alone on the screen, the prayer card keeps to the left half, and the dhikr arch fills the right half.
        val prayerAlone = state.showPrayer && cardViews.isEmpty()
        if (state.showPrayer) cardViews += prayerCard(state)
        if (cardViews.isNotEmpty()) {
            val cards = row().apply {
                clipChildren = false
                clipToPadding = false
            }
            // The row runs from the right, so the arch takes the right half and the card the left.
            if (prayerAlone) {
                val arch = DhikrArch(this, Look.palette, look)
                dhikr = arch
                cards.addView(arch, LinearLayout.LayoutParams(0, MATCH, 1f).apply { marginEnd = dp(14) })
            }
            cardViews.forEachIndexed { index, card ->
                cards.addView(card, LinearLayout.LayoutParams(0, MATCH, 1f).apply { if (index > 0 || prayerAlone) marginStart = dp(14) })
            }
            // A single card keeps its size instead of stretching across the whole screen.
            if (cardViews.size == 1 && !prayerAlone) cards.addView(View(this), LinearLayout.LayoutParams(0, MATCH, 1f).apply { marginStart = dp(14) })
            page.addView(gap(14))
            page.addView(cards, LinearLayout.LayoutParams(MATCH, dp(190)))
        }

        val apps = appsForRow(state, installed)
        page.addView(gap(14))
        page.addView(heading(getString(R.string.apps), 17f))
        page.addView(gap(4))
        val firstCard = cardViews.firstOrNull()
        val upTarget = firstCard?.id ?: settings.id
        // The row runs to both screen edges, past the page padding, so tiles slide under the edge.
        page.addView(appRow(apps, upTarget), LinearLayout.LayoutParams(MATCH, WRAP).apply {
            marginStart = -dp(40)
            marginEnd = -dp(40)
        })

        val cardButtons = ArrayList<View>()
        collectTagged(page, TAG_CARD_BUTTON, cardButtons)
        val appButtons = ArrayList<View>()
        collectTagged(page, TAG_APP, appButtons)
        val downTarget = appButtons.firstOrNull()?.id ?: settings.id
        cardButtons.forEachIndexed { index, button ->
            button.nextFocusDownId = downTarget
            button.nextFocusUpId = settings.id
            if (index > 0) button.nextFocusRightId = cardButtons[index - 1].id
            if (index + 1 < cardButtons.size) button.nextFocusLeftId = cardButtons[index + 1].id
        }
        val upFromApps = cardButtons.firstOrNull()?.id ?: settings.id
        appButtons.forEach { it.nextFocusUpId = upFromApps }
        settings.nextFocusDownId = cardButtons.firstOrNull()?.id ?: appButtons.firstOrNull()?.id ?: settings.id
        (cardButtons.firstOrNull() ?: settings).requestFocus()
        // Wait for layout: the row can only scroll to the tile once its width is known.
        appTiles[focusedApp]?.let { tile -> tile.post { tile.requestFocus() } }
        startClock()
    }

    /**
     * Every other app, with Mashhad among them as one ordinary app called «مشهد».
     * Several editions can be installed on a test box, and only one of them is shown.
     * An older app with the very same name is left out too, so the row never says «مشهد» twice.
     */
    private fun appsForRow(state: HomeState, installed: List<InstalledMax>): List<Launchable> {
        val mashhad = if (MAX_CARD && state.showMax) null else MaxCatalog.forRow(installed.map { it.packageName }, state.chosenPackage)
        return AppList.load(this).mapNotNull { app ->
            when (app.packageName) {
                in OWN_PACKAGES -> null
                mashhad -> app.copy(label = getString(R.string.mashhad_app))
                in MaxCatalog.packages -> null
                else -> app
            }
        }.filterNot { mashhad != null && it.packageName != mashhad && it.label.trim() == getString(R.string.mashhad_app) }
    }

    private fun maxCard(state: HomeState, installed: List<InstalledMax>): View {
        val ids = installed.map { it.packageName }
        val action = MaxCatalog.decide(ids, state.chosenPackage)
        val chosen = (action as? MaxCatalog.Action.Open)?.packageName?.let { id -> installed.first { it.packageName == id } }
        val subtitle = when (action) {
            is MaxCatalog.Action.Download -> getString(R.string.mashhad_missing)
            is MaxCatalog.Action.Choose -> getString(R.string.pick_edition)
            is MaxCatalog.Action.Open -> "${MaxCatalog.titleOf(action.packageName)} · ${chosen?.version ?: ""}"
        }
        val card = card(row())
        val info = column()
        info.addView(heading(getString(R.string.max_title), 20f))
        info.addView(gap(4))
        info.addView(label(subtitle, 14f, Look.MUTED, false))
        info.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        val buttons = row()
        when (action) {
            is MaxCatalog.Action.Download -> buttons.addView(textButton(getString(R.string.download_official)) { downloadOfficial() }.apply { tag = TAG_CARD_BUTTON })
            is MaxCatalog.Action.Choose -> buttons.addView(textButton(getString(R.string.choose_edition)) { openEditionPicker(installed, launchAfter = true) }.apply { tag = TAG_CARD_BUTTON })
            is MaxCatalog.Action.Open -> {
                buttons.addView(textButton(getString(R.string.open_mashhad)) { launchMax(action.packageName) }.apply { tag = TAG_CARD_BUTTON })
                if (installed.size > 1) {
                    buttons.addView(space(10))
                    buttons.addView(textButton(getString(R.string.change_edition)) { openEditionPicker(installed, launchAfter = true) }.apply { tag = TAG_CARD_BUTTON })
                }
            }
        }
        info.addView(buttons)
        card.addView(info, LinearLayout.LayoutParams(0, MATCH, 1f))
        // The approved Mashhad logo, as its own file and untouched: this card is the Mashhad app.
        card.addView(ImageView(this).apply {
            setImageResource(R.drawable.mashhad_logo)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, LinearLayout.LayoutParams(dp(150), MATCH).apply { marginStart = dp(12) })
        return card
    }

    private fun prayerCard(state: HomeState): View {
        val city = Cities.byId(state.cityId)
        val country = Cities.countryById(state.countryId) ?: city?.let { Cities.countryById(it.countryId) }
        val card = card(column())
        val top = row().apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(heading(getString(R.string.prayer), 20f), LinearLayout.LayoutParams(0, WRAP, 1f))
        card.addView(top)
        if (city == null) {
            val hint = if (country == null) getString(R.string.pick_country) else "${country.name} · ${getString(R.string.pick_city)}"
            card.addView(gap(4))
            card.addView(label(hint, 14f, Look.MUTED, false))
            card.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
            val title = if (country == null) getString(R.string.pick_country) else getString(R.string.pick_city)
            val open = if (country == null) ({ openCountries() }) else ({ openCities(country.id) })
            val line = row()
            line.addView(textButton(title) { open() }.apply { tag = TAG_CARD_BUTTON })
            card.addView(line)
            return card
        }
        top.addView(label(listOfNotNull(country?.name, city.name).joinToString(" · "), 14f, Look.GOLD, false))

        val names = listOf(R.string.fajr, R.string.sunrise, R.string.dhuhr, R.string.asr, R.string.maghrib, R.string.isha)
        val cells = ArrayList<LinearLayout>()
        val nameViews = ArrayList<TextView>()
        val timeViews = ArrayList<TextView>()
        val table = row()
        names.forEach { name ->
            val cell = column().apply { gravity = Gravity.CENTER }
            val nameView = label(getString(name), 13f, Look.MUTED, false)
            val timeView = label("--:--", 19f, Look.IVORY, true)
            cell.addView(nameView)
            cell.addView(timeView)
            cells += cell
            nameViews += nameView
            timeViews += timeView
            table.addView(cell, LinearLayout.LayoutParams(0, MATCH, 1f).apply { if (cells.size > 1) marginStart = dp(4) })
        }
        card.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        card.addView(table, LinearLayout.LayoutParams(MATCH, dp(62)))
        card.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))

        val bottom = row().apply { gravity = Gravity.CENTER_VERTICAL }
        bottom.addView(textButton(getString(R.string.change_place)) { openCountries() }.apply { tag = TAG_CARD_BUTTON })
        val next = label("", 14f, Look.GOLD, true).apply { gravity = Gravity.END }
        bottom.addView(next, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = dp(10) })
        card.addView(bottom)

        val board = PrayerBoard(city, state.prayerMethod(city), state.hanafiAsr(city), names.map { getString(it) }, cells, nameViews, timeViews, next)
        prayerBoard = board
        showPrayerTimes(board)
        return card
    }

    /** Fills the times, and marks the prayer that comes next. Runs every minute with the clock. */
    private fun showPrayerTimes(board: PrayerBoard) {
        val now = ZonedDateTime.now(board.city.zoneId())
        val t = Prayer.times(board.city, now.toLocalDate(), board.method, board.hanafiAsr)
        // A launcher stays on screen for days, so the times follow the date without a rebuild.
        val all = listOf(t.fajr, t.sunrise, t.dhuhr, t.asr, t.maghrib, t.isha)
        all.forEachIndexed { index, value -> board.times[index].text = value }
        val next = Prayer.next(all.filterIndexed { index, _ -> index != SUNRISE }, now.hour * 60 + now.minute)
        val nextCell = if (next.index >= SUNRISE) next.index + 1 else next.index
        board.cells.forEachIndexed { index, cell ->
            val isNext = index == nextCell
            cell.background = if (isNext) look.nextPrayer() else null
            board.names[index].setTextColor(if (isNext) Look.GOLD else Look.MUTED)
            board.times[index].setTextColor(if (isNext) Look.GOLD else Look.IVORY)
        }
        val name = board.titles[nextCell]
        board.next.text = when {
            next.minutes == 0 -> getString(R.string.next_now, name)
            next.minutes < 60 -> getString(R.string.next_in_minutes, name, next.minutes)
            else -> getString(R.string.next_in_hours, name, String.format(Locale.ROOT, "%d:%02d", next.minutes / 60, next.minutes % 60))
        }
    }

    private fun appRow(apps: List<Launchable>, upId: Int): View {
        if (apps.isEmpty()) return label(getString(R.string.no_apps), 15f, Look.MUTED, false).apply { setPadding(dp(40), dp(10), dp(40), 0) }
        val strip = row().apply {
            clipChildren = false
            clipToPadding = false
            setPadding(dp(40), dp(10), dp(40), dp(10))
        }
        apps.forEachIndexed { index, app ->
            val tile = appTile(app, upId)
            appTiles[app.packageName] = tile
            strip.addView(tile, LinearLayout.LayoutParams(dp(150), dp(118)).apply { if (index > 0) marginStart = dp(12) })
        }
        return HorizontalScrollView(this).apply {
            isFocusable = false
            isHorizontalScrollBarEnabled = false
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            clipChildren = false
            addView(strip)
        }
    }

    private fun appTile(app: Launchable, upId: Int): View {
        val tile = column().apply {
            id = View.generateViewId()
            gravity = Gravity.CENTER
            isFocusable = true
            nextFocusUpId = upId
            tag = TAG_APP
            setPadding(dp(8), dp(8), dp(8), dp(6))
            background = look.tile(false)
            setOnFocusChangeListener { view, focused ->
                view.background = look.tile(focused)
                grow(view, focused, 1.06f)
            }
            setOnClickListener { launchApp(app) }
        }
        val banner = app.banner
        if (banner != null) {
            // A TV app brings a wide picture made for launchers. It fills the tile like a poster.
            tile.addView(ImageView(this).apply {
                setImageDrawable(banner)
                scaleType = ImageView.ScaleType.CENTER_CROP
                clipToOutline = true
                outlineProvider = rounded(8)
            }, LinearLayout.LayoutParams(MATCH, 0, 1f))
        } else {
            tile.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
            tile.addView(ImageView(this).apply {
                setImageDrawable(app.icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }, LinearLayout.LayoutParams(dp(54), dp(54)))
            tile.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        }
        tile.addView(label(app.label, 13f, Look.IVORY, false).apply { gravity = Gravity.CENTER })
        return tile
    }

    private fun openEditionPicker(installed: List<InstalledMax>, launchAfter: Boolean) {
        val rows = installed.map { item ->
            "${item.title} · ${item.version}" to {
                val state = store.load()
                store.save(state.copy(chosenPackage = item.packageName))
                closeOverlay()
                if (launchAfter) launchMax(item.packageName) else showHome()
            }
        }
        showList(getString(R.string.choose_edition), rows)
    }

    private fun openCountries() {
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
                closeOverlay()
                if (only == null) openCities(country.id) else showHome()
            }
        }
        showList(getString(R.string.pick_country), rows)
    }

    private fun openCities(countryId: String) {
        val rows = Cities.inCountry(countryId).map { city ->
            city.name to {
                store.save(store.load().copy(countryId = countryId, cityId = city.id))
                closeOverlay()
                showHome()
            }
        }
        showList(getString(R.string.pick_city), rows)
    }

    private fun openSettings() {
        val state = store.load()
        val city = Cities.byId(state.cityId)
        val prayer = if (city == null) emptyList() else listOf<Pair<String, () -> Unit>>(
            "${getString(R.string.method)}: ${state.prayerMethod(city).title}" to { openMethods(city) },
            "${getString(R.string.asr)}: ${getString(if (state.hanafiAsr(city)) R.string.asr_hanafi else R.string.asr_standard)}" to {
                val next = if (state.hanafiAsr(city)) HomeState.STANDARD else HomeState.HANAFI
                store.save(store.load().copy(asr = next))
                backFromSettings()
            },
        )
        val maxRow = if (!MAX_CARD) emptyList() else listOf<Pair<String, () -> Unit>>(
            (if (state.showMax) getString(R.string.hide_max) else getString(R.string.show_max)) to {
                store.save(store.load().copy(showMax = !store.load().showMax))
                closeOverlay()
                showHome()
            },
        )
        val lookRows = listOf<Pair<String, () -> Unit>>(
            "${getString(R.string.colour)}: ${getString(state.palette.title)}" to { openColours() },
            "${getString(R.string.lanterns)}: ${getString(if (state.lanternsMove) R.string.lanterns_move else R.string.lanterns_still)}" to {
                store.save(store.load().copy(lanternsMove = !store.load().lanternsMove))
                moveLanterns()
                backFromSettings()
            },
        )
        val rows = lookRows + maxRow + listOf<Pair<String, () -> Unit>>(
            (if (state.showPrayer) getString(R.string.hide_prayer) else getString(R.string.show_prayer)) to {
                store.save(store.load().copy(showPrayer = !store.load().showPrayer))
                backFromSettings()
            },
            getString(R.string.make_home) to {
                closeOverlay()
                offerAsHome()
            },
        ) + prayer
        showList(getString(R.string.settings), rows)
    }

    /** A new colour shows at once, with the remote on «إعداد», so the next colour is two presses away. */
    private fun openColours() {
        val current = store.load().palette
        val rows = Palette.entries.map { palette ->
            getString(palette.title) to {
                store.save(store.load().copy(paletteId = palette.id))
                buildScreen()
                moveLanterns()
                backFromSettings()
            }
        }
        showList(getString(R.string.colour), rows, Palette.entries.map { look.sample(it) }, Palette.entries.indexOf(current))
    }

    /** A choice made in settings leaves the remote on «إعداد», where it was opened from. */
    private fun backFromSettings() {
        closeOverlay()
        refreshHome()
        val settings = ArrayList<View>()
        collectTagged(home, TAG_SETTINGS, settings)
        settings.firstOrNull()?.requestFocus()
    }

    private val Palette.title: Int
        get() = when (this) {
            Palette.PURPLE -> R.string.colour_purple
            Palette.GREEN -> R.string.colour_green
            Palette.NAVY -> R.string.colour_navy
            Palette.WINE -> R.string.colour_wine
        }

    private fun openMethods(city: City) {
        val automatic = "${getString(R.string.method_auto)} · ${PrayerMethod.ofCountry(city.countryId).title}"
        val choices = listOf(automatic to "") + PrayerMethod.entries.map { it.title to it.id }
        val rows = choices.map { (title, id) ->
            title to {
                store.save(store.load().copy(methodId = id))
                backFromSettings()
            }
        }
        showList(getString(R.string.method), rows)
    }

    private fun showList(title: String, rows: List<Pair<String, () -> Unit>>, marks: List<Drawable> = emptyList(), startAt: Int = 0) {
        if (overlay == null) focusBeforeOverlay = home.findFocus()
        overlay?.let { root.removeView(it) }
        // The screen behind stays visible but out of the remote's reach.
        home.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        val scrim = FrameLayout(this).apply {
            setBackgroundColor(Look.SCRIM)
            isClickable = true
        }
        val panel = column().apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = look.sheet()
            setPadding(dp(26), dp(20), dp(26), dp(16))
            // The list scrolls under the title, never over it.
            clipChildren = true
        }
        panel.addView(heading(title, 22f))
        panel.addView(gap(2))
        panel.addView(label(getString(R.string.back_hint), 13f, Look.MUTED, false))
        panel.addView(gap(12))
        val list = column()
        var first: View? = null
        rows.forEachIndexed { index, (titleText, action) ->
            val item = listRow(titleText, action)
            marks.getOrNull(index)?.let {
                item.setCompoundDrawablesRelativeWithIntrinsicBounds(it, null, null, null)
                item.compoundDrawablePadding = dp(12)
            }
            if (index == startAt) first = item
            list.addView(item, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(8) })
        }
        val scroll = ScrollView(this).apply {
            isFocusable = false
            isVerticalScrollBarEnabled = false
            addView(list)
        }
        panel.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        // A short list is a small panel in the middle; a long one fills the height and scrolls.
        scrim.addView(panel, FrameLayout.LayoutParams(dp(600), WRAP, Gravity.CENTER).apply {
            topMargin = dp(28)
            bottomMargin = dp(28)
        })
        overlay = scrim
        root.addView(scrim, match())
        first?.requestFocus()
    }

    private fun offerAsHome() {
        val settings = Intent(android.provider.Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(settings)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, getString(R.string.make_home_hint), Toast.LENGTH_LONG).show()
        }
    }

    private fun closeOverlay() {
        overlay?.let { root.removeView(it) }
        overlay = null
        home.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        if (home.childCount == 0) {
            showHome()
            return
        }
        val buttons = ArrayList<View>()
        collectTagged(home, TAG_CARD_BUTTON, buttons)
        val settings = ArrayList<View>()
        collectTagged(home, TAG_SETTINGS, settings)
        (buttons.firstOrNull() ?: settings.firstOrNull())?.requestFocus()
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

    private fun launchMax(packageName: String) {
        val explicit = Intent().setClassName(packageName, MaxCatalog.ACTIVITY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(explicit)
        } catch (_: ActivityNotFoundException) {
            val fallback = packageManager.getLaunchIntentForPackage(packageName)
            if (fallback == null) {
                Toast.makeText(this, getString(R.string.open_failed), Toast.LENGTH_SHORT).show()
            } else {
                startActivity(fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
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

    private fun textButton(value: String, onOk: () -> Unit): TextView {
        return TextView(this).apply {
            id = View.generateViewId()
            text = value
            typeface = look.bold
            setTextColor(Look.IVORY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            includeFontPadding = false
            maxLines = 1
            gravity = Gravity.CENTER
            isFocusable = true
            isFocusableInTouchMode = true
            setPadding(dp(20), dp(3), dp(20), dp(3))
            minWidth = dp(104)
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
        val next: TextView,
    )

    companion object {
        /** The release id and the trial id: the launcher never lists itself or its other build. */
        private val OWN_PACKAGES = setOf("shop.mashhad.home", "shop.mashhad.home.test")

        /** The Mashhad card is hidden for now, not removed (owner, 2026-12-27). True brings it back, with its settings row. */
        private const val MAX_CARD = false
        const val TAG_CARD_BUTTON = "card-button"
        const val TAG_APP = "app-tile"
        const val TAG_SETTINGS = "settings"
        private const val SUNRISE = 1
        private const val DHIKR_EVERY = 20_000L
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
