package shop.mashhad.home

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

class HomeActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val arabic = Locale("ar")
    private val clockFormat = SimpleDateFormat("HH:mm", arabic)
    private val dateFormat = SimpleDateFormat("EEEE d MMMM", arabic)
    private lateinit var store: HomeStore
    private lateinit var root: FrameLayout
    private var clockView: TextView? = null
    private var dateView: TextView? = null
    private var overlay: View? = null
    private var shownKey: String? = null
    private val appTiles = LinkedHashMap<String, View>()

    private val tick = object : Runnable {
        override fun run() {
            val now = Date()
            clockView?.text = clockFormat.format(now)
            dateView?.text = dateFormat.format(now)
            val delay = 60_000L - (now.time % 60_000L)
            handler.postDelayed(this, delay.coerceIn(1_000L, 60_000L))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = HomeStore(this)
        root = FrameLayout(this).apply { setBackgroundColor(NAVY) }
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        if (overlay == null) refreshHome()
        startClock()
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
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
                closeOverlay()
                refreshHome()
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
        shownKey = homeKey()
        val focused = root.findFocus()
        val focusedApp = appTiles.entries.firstOrNull { it.value === focused }?.key
        appTiles.clear()
        root.removeAllViews()
        val state = store.load()
        val page = column().apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            // Let the gold focus frame grow past its own box instead of being cut.
            clipChildren = false
            clipToPadding = false
            setPadding(dp(36), dp(18), dp(36), dp(8))
        }
        root.addView(page, match())

        val settings = textButton(getString(R.string.settings)) { openSettings() }.apply { tag = TAG_SETTINGS }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titles = column()
        titles.addView(label(getString(R.string.app_name), 32f, IVORY, true))
        titles.addView(label(getString(R.string.trial), 14f, MUTED, false))
        header.addView(titles, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val clockCol = column().apply { gravity = Gravity.END }
        clockView = label("--:--", 64f, GOLD, true).apply { gravity = Gravity.END }
        dateView = label("", 22f, IVORY, false).apply { gravity = Gravity.END }
        clockCol.addView(clockView)
        clockCol.addView(dateView)
        header.addView(clockCol)
        header.addView(space(16, horizontal = true))
        header.addView(settings)
        page.addView(header)

        val installed = installedMax()
        val cards = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val cardViews = ArrayList<View>()
        if (state.showMax) cardViews += maxCard(state, installed)
        if (state.showPrayer) cardViews += prayerCard(state)
        if (cardViews.isNotEmpty()) {
            page.addView(gap(10))
            cardViews.forEach { cards.addView(it, LinearLayout.LayoutParams(dp(400), dp(176)).apply { marginEnd = dp(12) }) }
            page.addView(cards)
        }

        val apps = AppList.load(this).filter { it.packageName != packageName && it.packageName !in MaxCatalog.packages }
        page.addView(gap(6))
        page.addView(label(getString(R.string.apps), 16f, GOLD, false))
        page.addView(gap(4))
        val firstCard = cardViews.firstOrNull()
        val upTarget = firstCard?.id ?: settings.id
        page.addView(appRow(apps, upTarget), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(124)))
        page.addView(View(this), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        val cardButtons = ArrayList<View>()
        collectTagged(page, TAG_CARD_BUTTON, cardButtons)
        val appButtons = ArrayList<View>()
        collectTagged(page, TAG_APP, appButtons)
        val downTarget = appButtons.firstOrNull()?.id ?: settings.id
        cardButtons.forEachIndexed { index, button ->
            button.nextFocusDownId = downTarget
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

    private fun maxCard(state: HomeState, installed: List<InstalledMax>): View {
        val ids = installed.map { it.packageName }
        val action = MaxCatalog.decide(ids, state.chosenPackage)
        val chosen = (action as? MaxCatalog.Action.Open)?.packageName?.let { id -> installed.first { it.packageName == id } }
        val subtitle = when (action) {
            is MaxCatalog.Action.Download -> getString(R.string.mashhad_missing)
            is MaxCatalog.Action.Choose -> getString(R.string.pick_edition)
            is MaxCatalog.Action.Open -> "${MaxCatalog.titleOf(action.packageName)} · ${chosen?.version ?: ""}"
        }
        val card = cardColumn()
        card.addView(label("مشهد ماكس", 22f, IVORY, true))
        card.addView(label(subtitle, 15f, MUTED, false))
        card.addView(gap(8))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        when (action) {
            is MaxCatalog.Action.Download -> row.addView(textButton(getString(R.string.download_official)) { downloadOfficial() }.apply { tag = TAG_CARD_BUTTON })
            is MaxCatalog.Action.Choose -> row.addView(textButton(getString(R.string.choose_edition)) { openEditionPicker(installed, launchAfter = true) }.apply { tag = TAG_CARD_BUTTON })
            is MaxCatalog.Action.Open -> {
                row.addView(textButton(getString(R.string.open_mashhad)) { launchMax(action.packageName) }.apply { tag = TAG_CARD_BUTTON })
                if (installed.size > 1) {
                    row.addView(space(8, horizontal = true))
                    row.addView(textButton(getString(R.string.change_edition)) { openEditionPicker(installed, launchAfter = true) }.apply { tag = TAG_CARD_BUTTON })
                }
            }
        }
        card.addView(row)
        return card
    }

    private fun prayerCard(state: HomeState): View {
        val city = Cities.byId(state.cityId)
        val country = Cities.countryById(state.countryId) ?: city?.let { Cities.countryById(it.countryId) }
        val card = cardColumn()
        card.addView(label(getString(R.string.prayer), 22f, IVORY, true))
        if (city == null) {
            val hint = if (country == null) getString(R.string.pick_country) else "${country.name} · ${getString(R.string.pick_city)}"
            card.addView(label(hint, 15f, MUTED, false))
            card.addView(gap(8))
            val label = if (country == null) getString(R.string.pick_country) else getString(R.string.pick_city)
            val open = if (country == null) ({ openCountries() }) else ({ openCities(country.id) })
            card.addView(textButton(label) { open() }.apply { tag = TAG_CARD_BUTTON })
        } else {
            val place = listOfNotNull(country?.name, city.name).joinToString(" · ")
            val times = Prayer.times(city, LocalDate.now(city.zoneId()), state.prayerMethod(city), state.hanafiAsr(city))
            card.addView(label(place, 15f, GOLD, false))
            card.addView(label(prayerLine(getString(R.string.fajr), times.fajr, getString(R.string.dhuhr), times.dhuhr), 15f, IVORY, false))
            card.addView(label(prayerLine(getString(R.string.asr), times.asr, getString(R.string.maghrib), times.maghrib), 15f, IVORY, false))
            card.addView(label("${getString(R.string.isha)} ${times.isha}   ${getString(R.string.sunrise)} ${times.sunrise}", 15f, IVORY, false))
            card.addView(gap(6))
            card.addView(textButton(getString(R.string.change_place)) { openCountries() }.apply { tag = TAG_CARD_BUTTON })
        }
        return card
    }

    private fun prayerLine(a: String, at: String, b: String, bt: String) = "$a $at    $b $bt"

    private fun appRow(apps: List<Launchable>, upId: Int): View {
        if (apps.isEmpty()) return label(getString(R.string.no_apps), 16f, MUTED, false)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        apps.forEach { app ->
            val tile = appTile(app, upId)
            appTiles[app.packageName] = tile
            row.addView(tile, LinearLayout.LayoutParams(dp(156), dp(116)).apply { marginEnd = dp(12) })
        }
        return HorizontalScrollView(this).apply {
            isFocusable = false
            isHorizontalScrollBarEnabled = false
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            clipChildren = false
            addView(row)
        }
    }

    private fun appTile(app: Launchable, upId: Int): View {
        val tile = column().apply {
            id = View.generateViewId()
            gravity = Gravity.CENTER
            isFocusable = true
            nextFocusUpId = upId
            tag = TAG_APP
            setPadding(dp(10), dp(10), dp(10), dp(8))
            background = plate(false)
            clipToOutline = true
            outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
            setOnFocusChangeListener { view, focused -> paint(view, focused) }
            setOnClickListener { launchApp(app) }
        }
        tile.addView(ImageView(this).apply {
            setImageDrawable(app.icon)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, LinearLayout.LayoutParams(dp(56), dp(56)))
        tile.addView(gap(6))
        tile.addView(label(app.label, 14f, IVORY, false).apply { gravity = Gravity.CENTER })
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
                closeOverlay()
                showHome()
            },
        )
        val rows = listOf<Pair<String, () -> Unit>>(
            (if (state.showMax) getString(R.string.hide_max) else getString(R.string.show_max)) to {
                store.save(store.load().copy(showMax = !store.load().showMax))
                closeOverlay()
                showHome()
            },
            (if (state.showPrayer) getString(R.string.hide_prayer) else getString(R.string.show_prayer)) to {
                store.save(store.load().copy(showPrayer = !store.load().showPrayer))
                closeOverlay()
                showHome()
            },
            getString(R.string.make_home) to {
                closeOverlay()
                offerAsHome()
            },
        ) + prayer
        showList(getString(R.string.settings), rows)
    }

    private fun openMethods(city: City) {
        val automatic = "${getString(R.string.method_auto)} · ${PrayerMethod.ofCountry(city.countryId).title}"
        val choices = listOf(automatic to "") + PrayerMethod.entries.map { it.title to it.id }
        val rows = choices.map { (title, id) ->
            title to {
                store.save(store.load().copy(methodId = id))
                closeOverlay()
                showHome()
            }
        }
        showList(getString(R.string.method), rows)
    }

    private fun showList(title: String, rows: List<Pair<String, () -> Unit>>) {
        closeOverlay()
        val panel = column().apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(NAVY)
            setPadding(dp(60), dp(28), dp(60), dp(24))
        }
        val heading = column().apply { setPadding(dp(20), 0, dp(20), 0) }
        heading.addView(label(title, 28f, GOLD, true))
        heading.addView(label(getString(R.string.back_hint), 14f, MUTED, false))
        panel.addView(heading)
        panel.addView(gap(12))
        // Room for the focus frame: a wide button grows about 16dp on each side.
        val list = column().apply {
            clipToPadding = false
            setPadding(dp(20), dp(6), dp(20), dp(6))
        }
        var first: View? = null
        rows.forEach { (titleText, action) ->
            val button = textButton(titleText, action)
            if (first == null) first = button
            list.addView(button, LinearLayout.LayoutParams(dp(520), LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) })
        }
        val scroll = ScrollView(this).apply {
            isFocusable = false
            isVerticalScrollBarEnabled = false
            addView(list)
        }
        panel.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        overlay = panel
        root.addView(panel, match())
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
        if (root.childCount == 0) {
            showHome()
            return
        }
        val buttons = ArrayList<View>()
        collectTagged(root, TAG_CARD_BUTTON, buttons)
        val settings = ArrayList<View>()
        collectTagged(root, TAG_SETTINGS, settings)
        (buttons.firstOrNull() ?: settings.firstOrNull())?.requestFocus()
    }

    private fun collectTagged(view: View, tag: String, into: MutableList<View>) {
        if (view.tag == tag) into.add(view)
        if (view is android.view.ViewGroup) {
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

    private fun cardColumn(): LinearLayout = column().apply {
        id = View.generateViewId()
        setPadding(dp(14), dp(10), dp(14), dp(10))
        background = plate(false)
        isFocusable = false
        clipChildren = false
        clipToPadding = false
        clipToOutline = true
        outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
    }

    private fun textButton(value: String, onOk: () -> Unit): TextView {
        return TextView(this).apply {
            id = View.generateViewId()
            text = value
            setTextColor(IVORY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            isFocusable = true
            isFocusableInTouchMode = true
            setPadding(dp(14), dp(8), dp(14), dp(8))
            minWidth = dp(112)
            background = plate(false)
            setOnFocusChangeListener { view, focused -> paint(view, focused) }
            setOnClickListener { onOk() }
        }
    }

    private fun paint(view: View, focused: Boolean) {
        view.background = plate(focused)
        view.scaleX = if (focused) 1.06f else 1f
        view.scaleY = if (focused) 1.06f else 1f
        // Ask for a little extra so the enlarged frame is not flush with the screen edge.
        val extra = dp(6)
        if (focused) view.requestRectangleOnScreen(android.graphics.Rect(-extra, -extra, view.width + extra, view.height + extra), false)
    }

    private fun plate(focused: Boolean): GradientDrawable {
        return GradientDrawable().apply {
            cornerRadius = dp(18).toFloat()
            setColor(if (focused) 0xFF163044.toInt() else CARD)
            setStroke(dp(if (focused) 4 else 1), if (focused) GOLD else 0x66E6BC6A)
        }
    }

    private fun label(value: String, sizeSp: Float, color: Int, bold: Boolean): TextView {
        return TextView(this).apply {
            text = value
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            includeFontPadding = false
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            isFocusable = false
        }
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun gap(size: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(size)) }
    private fun space(size: Int, horizontal: Boolean) = View(this).apply {
        layoutParams = if (horizontal) LinearLayout.LayoutParams(dp(size), 1) else LinearLayout.LayoutParams(1, dp(size))
    }

    private fun match() = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    data class InstalledMax(val packageName: String, val title: String, val version: String)

    companion object {
        const val NAVY = 0xFF020816.toInt()
        const val IVORY = 0xFFF5F6FA.toInt()
        const val GOLD = 0xFFE6BC6A.toInt()
        const val CARD = 0xFF0C1824.toInt()
        const val MUTED = 0xFF9AA3B2.toInt()
        const val TAG_CARD_BUTTON = "card-button"
        const val TAG_APP = "app-tile"
        const val TAG_SETTINGS = "settings"
    }
}
