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
import java.util.Calendar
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
    private var dailyCard: DailyCard? = null
    private var clockView: TextView? = null
    private var dateView: TextView? = null
    private var hijriView: TextView? = null
    /** The picture of the chosen look. It carries the prayer times and the time left. */
    private var scene: Scene? = null
    private var builtOn = ""
    private var weatherBoard: WeatherBoard? = null
    private var weatherAsked = 0L
    private var weatherFails = 0
    private var overlay: View? = null
    private var homeGuide: View? = null
    private var afterHomeChoice = false
    private var accessibilityAskedAt = 0L
    private var rowOrder: List<String> = emptyList()
    /** The app being carried along the row with the arrows, after «انقل» in its menu. */
    private var movingApp: String? = null
    /** The day being played quickly, for whoever wants to see its light now. */
    private var dayPlay: android.animation.ValueAnimator? = null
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
            // The clock, the date and the prayers all keep the time of the chosen city. Many boxes come set to
            // American time and nobody corrects them, so the box's own zone is used only while no city is chosen.
            // A formatter also keeps the time zone it was made with, and this screen stays open for days.
            val here = zoneOf(state)
            val zone = java.util.TimeZone.getTimeZone(here.id)
            clock24.timeZone = zone
            clock12.timeZone = zone
            dateFormat.timeZone = zone
            clockView?.text = (if (state.clock12) clock12 else clock24).format(now)
            dateView?.text = dateFormat.format(now)
            hijriView?.text = Hijri.format(LocalDate.now(here), state.hijriShift)
            scene?.let { showScene(it, state) }
            showWeather()
            val delay = 60_000L - (now.time % 60_000L)
            handler.postDelayed(this, delay.coerceIn(1_000L, 60_000L))
        }
    }

    /** A box with no clock battery gets its time from the network after it starts: show it at once, not a minute later. */
    private val clockChanged = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent?) = startClock()
    }

    /** Every 20 seconds the text of the day turns: ayah, hadith, and in Ramadan a short dhikr between them. */
    private val turn = object : Runnable {
        override fun run() {
            dailyCard?.let { flip(it) }
            handler.postDelayed(this, TURN_EVERY)
        }
    }

    /**
     * Every size here is drawn for a TV canvas 960dp wide. Full HD and most 4K boxes report exactly that, but some
     * report another density, and everything comes out too small or too large. So the width is fixed at 960dp:
     * the screen looks the same on 720p, Full HD and 4K.
     */
    override fun attachBaseContext(base: android.content.Context) {
        val metrics = base.resources.displayMetrics
        val longSide = maxOf(metrics.widthPixels, metrics.heightPixels)
        if (longSide <= 0) return super.attachBaseContext(base)
        val config = android.content.res.Configuration(base.resources.configuration)
        config.densityDpi = Math.round(longSide * 160f / 960f)
        super.attachBaseContext(base.createConfigurationContext(config))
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
        val state = store.load()
        Look.palette = state.palette
        builtOn = builtFor(state)
        stage.removeAllViews()
        root.setBackgroundColor(Look.NIGHT)
        val picture = when {
            Look.palette.horizon -> HorizonSky(this, Look.palette, look)
            Look.palette.mosque -> ArcadeScene(this, Look.palette, look)
            Look.palette.photos -> PhotoScene(this, Look.palette, look, Photo.byId(state.photoId))
            Look.palette.ramadan -> LanternScene(this, Look.palette, look)
            else -> FilmScene(this, Look.palette, look, state.cinema)
        }
        scene = picture
        stage.addView(picture, match())
        home = FrameLayout(this)
        stage.addView(home, match())
        shownKey = null
        showHome()
        moveLanterns()
    }

    /** The choices that need a new picture, and not only new words on it. */
    private fun builtFor(state: HomeState) = "${state.palette.id} ${state.cinema} ${state.photoId}"

    override fun onResume() {
        super.onResume()
        inFront = true
        shown = true
        val changes = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(clockChanged, changes, RECEIVER_NOT_EXPORTED) else registerReceiver(clockChanged, changes)
        // Back from the system's home-app screen: the guide behind it has done its work.
        homeGuide?.let { root.removeView(it) }
        homeGuide = null
        if (overlay == null) refreshHome()
        openStartApp()
        // The box may forget the home choice after a restart, so the permission that survives is offered right after it.
        if (afterHomeChoice) {
            afterHomeChoice = false
            if (!bootAllowed() && overlay == null) offerOpenAtBoot()
        }
        askOpenAtBoot()
        afterAccessibilityPage()
        if (store.load().autoUpdate) Updater.check(this)
        startClock()
        moveLanterns()
        handler.removeCallbacks(turn)
        handler.postDelayed(turn, TURN_EVERY)
    }

    override fun onPause() {
        inFront = false
        endDay()
        try {
            unregisterReceiver(clockChanged)
        } catch (_: IllegalArgumentException) {
        }
        handler.removeCallbacks(tick)
        handler.removeCallbacks(turn)
        super.onPause()
    }

    /**
     * A satellite receiver's owner expects the box to start on the channels. If an app was chosen for that,
     * it opens the first time the home screen shows after the box starts, and only shortly after the start.
     * From then on, Home brings this screen.
     */
    private fun openStartApp() {
        val boot = bootId(this)
        if (boot == store.lastBoot()) return
        store.saveBoot(boot)
        val wanted = store.load().startPackage
        if (wanted.isEmpty() || android.os.SystemClock.elapsedRealtime() > START_WINDOW) return
        handedOver = true
        openChosen(wanted)
    }

    /** Opens what «ابدأ على» holds: an app, or one of the device's TV inputs. */
    private fun openChosen(wanted: String) {
        if (wanted.startsWith(TvInputs.PREFIX)) {
            TvInputs.list(this).firstOrNull { TvInputs.PREFIX + it.id == wanted }?.let { openInput(it) }
        } else {
            AppList.load(this).firstOrNull { it.packageName == wanted }?.let { launchApp(it) }
        }
    }

    private fun openInput(input: TvInputs.Input) {
        try {
            startActivity(TvInputs.intent(input))
        } catch (_: RuntimeException) {
            Toast.makeText(this, getString(R.string.open_failed), Toast.LENGTH_SHORT).show()
        }
    }

    /** HDMI, AV and tuner, where the device has them. */
    private fun openInputs() {
        val rows = TvInputs.list(this).map { input -> input.label to { openInput(input) } }
        showList(getString(R.string.inputs), rows, back = ::backHome)
    }

    /**
     * Asked once, the first time the app opens: a user should not have to find this in settings.
     * Not asked where it is not needed: before Android 6, already allowed, or already the home screen.
     */
    private fun askOpenAtBoot() {
        if (store.asked() || overlay != null) return
        store.saveAsked()
        // Asked even where we are the home screen: boxes forget that choice after a restart.
        if (bootAllowed()) return
        showList(
            getString(R.string.ask_boot),
            listOf(
                getString(R.string.ask_boot_yes) to {
                    backHome()
                    offerOpenAtBoot()
                },
                getString(R.string.ask_boot_later) to { backHome() },
            ),
            back = ::backHome,
        )
    }

    /**
     * Whether the launcher may open itself after the box starts. Up to Android 9 any app may.
     * From Android 10 it needs the user's "appear over other apps" permission.
     */
    private fun bootAllowed(): Boolean = android.os.Build.VERSION.SDK_INT < 29 || android.provider.Settings.canDrawOverlays(this)

    /** Whether the box has accepted this app as its home screen. */
    private fun isHomeScreen(): Boolean = try {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        @Suppress("DEPRECATION")
        packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == packageName
    } catch (_: RuntimeException) {
        false
    }

    private fun moveLanterns() {
        scene?.swing(store.load().lanternsMove)
    }

    /** One timer only: rebuilding the screen must not leave a second one running. */
    private fun startClock() {
        if (dayPlay != null) return
        handler.removeCallbacks(tick)
        tick.run()
    }

    /** The Home button while this is the home screen: close whatever is open and stand on Mashhad again. */
    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent?.hasCategory(Intent.CATEGORY_HOME) != true) return
        endDay()
        homeGuide?.let { root.removeView(it) }
        homeGuide = null
        if (overlay != null) backHome()
        appTiles.values.firstOrNull()?.let { tile -> tile.post { tile.requestFocus() } }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        userActed = true
        if (dayPlay != null) {
            if (event.action == KeyEvent.ACTION_DOWN) endDay()
            return true
        }
        reader?.let { return readerKey(it, event) }
        movingApp?.let { return moveKey(it, event) }
        val back = event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_ESCAPE
        if (back) {
            // Back goes one step: from a list inside settings to settings, and from there to the home screen.
            if (event.action == KeyEvent.ACTION_UP) overlayBack?.invoke()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    /** While an app is being carried: the two arrows move it one place, and OK or back puts it down. */
    private fun moveKey(app: String, event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return true
        when (event.keyCode) {
            // The row runs right to left: left is toward its end.
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                val by = if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) 1 else -1
                store.saveAppOrder(AppList.moved(rowOrder, app, by))
                showHome()
                appTiles[app]?.let { tile -> tile.post { tile.requestFocus() } }
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                movingApp = null
                showHome()
                appTiles[app]?.let { tile -> tile.post { tile.requestFocus() } }
            }
        }
        return true
    }

    private fun openAppMenu(app: Launchable) {
        showList(
            app.label,
            listOf(
                getString(R.string.app_move) to {
                    backHome()
                    movingApp = app.packageName
                    showHome()
                    appTiles[app.packageName]?.let { tile -> tile.post { tile.requestFocus() } }
                    Toast.makeText(this, getString(R.string.app_move_hint), Toast.LENGTH_LONG).show()
                },
                getString(R.string.app_first) to {
                    store.saveAppOrder(listOf(app.packageName) + rowOrder.filter { it != app.packageName })
                    backHome()
                },
                getString(R.string.app_remove) to {
                    backHome()
                    // Android asks its own "uninstall?" question. Nothing is removed without that yes.
                    try {
                        startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: RuntimeException) {
                        openFailed()
                    }
                },
            ),
            back = ::backHome,
        )
    }

    /** Rebuilds only when something changed, so returning from an app keeps the remote where it was. */
    private fun refreshHome() {
        val key = homeKey()
        if (key != shownKey) showHome(key)
    }

    /** The time this screen keeps: the chosen city's, or the box's own until a city is chosen. */
    private fun zoneOf(state: HomeState): java.time.ZoneId = Cities.byId(state.cityId)?.zoneId() ?: java.time.ZoneId.systemDefault()

    /** Everything the home screen is built from: choices, the day, and installed apps. */
    private fun homeKey(): String {
        val state = store.load()
        return listOf(state.encode(), LocalDate.now(zoneOf(state)), installedMax(), AppList.fingerprint(this), store.appOrder()).joinToString("\n")
    }

    private fun showHome(key: String = homeKey()) {
        shownKey = key
        val focused = home.findFocus()
        val focusedApp = appTiles.entries.firstOrNull { it.value === focused }?.key
        appTiles.clear()
        weatherBoard = null
        dailyCard = null
        home.removeAllViews()
        // While a list or settings is open, the screen behind stays visible but out of the remote's reach.
        home.descendantFocusability = if (overlay == null) ViewGroup.FOCUS_AFTER_DESCENDANTS else ViewGroup.FOCUS_BLOCK_DESCENDANTS
        val state = store.load()
        val places = scene?.places ?: return
        val page = FrameLayout(this).apply { layoutDirection = View.LAYOUT_DIRECTION_RTL }
        home.addView(page, match())

        // The clock with the two dates on the right, or alone in the middle with the dates at the right edge.
        // About 5% of the picture is lost at each edge on some sets, so nothing stands closer than 40.
        clockView = label("--:--", if (places.clockInMiddle) 58f else 50f, Look.IVORY, true).apply { lift(this) }
        dateView = label("", 15f, Look.IVORY, false).apply { lift(this) }
        hijriView = label("", 15f, Look.GOLD, false).apply { lift(this) }
        val dates = column()
        dates.addView(dateView)
        dates.addView(hijriView, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(2) })
        val corner = row().apply { gravity = Gravity.CENTER_VERTICAL }
        if (places.clockInMiddle) {
            page.addView(row().apply { gravity = Gravity.CENTER; addView(clockView) }, FrameLayout.LayoutParams(WRAP, dp(66), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(places.head) })
            corner.addView(dates)
        } else {
            corner.addView(clockView)
            corner.addView(dates, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(16) })
        }
        page.addView(corner, FrameLayout.LayoutParams(WRAP, dp(60), Gravity.TOP or Gravity.RIGHT).apply { topMargin = dp(places.head); rightMargin = dp(40) })

        val weather = row().apply {
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
        }
        val words = column()
        val air = label("", 15f, Look.IVORY, false).apply { lift(this) }
        val place = label("", 13f, Look.IVORY, false).apply { lift(this) }
        words.addView(air)
        words.addView(place, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(2) })
        val degrees = label("", 34f, Look.IVORY, true).apply { lift(this) }
        weather.addView(words)
        weather.addView(degrees, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(12) })
        weatherBoard = WeatherBoard(weather, degrees, air, place)
        page.addView(weather, FrameLayout.LayoutParams(WRAP, dp(60), Gravity.TOP or Gravity.LEFT).apply { topMargin = dp(places.head); leftMargin = dp(40) })

        if (state.showDaily) page.addView(dayBand(places), FrameLayout.LayoutParams(dp(places.bandWidth), dp(places.bandHeight), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(places.band) })
        page.addView(appRow(state), FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM).apply { bottomMargin = dp(14) })

        scene?.let { showScene(it, state) }
        if (overlay == null) {
            // The screen opens on Mashhad, the first of the row. The remote stops on nothing above the row.
            // Wait for layout: the row can only place itself on an app once its width is known.
            val start = appTiles[focusedApp] ?: appTiles.values.firstOrNull()
            start?.post { if (overlay == null) start.requestFocus() }
        }
        startClock()
    }

    /** A soft shadow, so words read on a bright sky as well as on a dark one. */
    private fun lift(view: TextView) = view.setShadowLayer(dp(3).toFloat(), 0f, dp(1).toFloat(), 0x8C000000.toInt())

    /** The text of the day under the picture. Shown only: the full text is under «القائمة». */
    private fun dayBand(places: Scene.Places): View {
        val band = column().apply { gravity = Gravity.CENTER }
        val text = scripture(22f, 3).apply {
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1f)
            lift(this)
        }
        band.addView(text, LinearLayout.LayoutParams(MATCH, WRAP))
        val foot = row().apply { gravity = Gravity.CENTER_VERTICAL }
        val title = label("", 12f, Look.GOLD, true)
        val star = StarMark(this, Look.GOLD)
        val source = label("", 12f, Look.MUTED, false)
        foot.addView(title)
        foot.addView(star, LinearLayout.LayoutParams(dp(7), dp(7)).apply { marginStart = dp(8); marginEnd = dp(8) })
        foot.addView(source)
        band.addView(foot, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(4) })

        val today = LocalDate.now(zoneOf(store.load()))
        val ayah = Daily.ayahOf(today).let { DayText(getString(R.string.ayah_today), it.text, it.source) }
        val hadith = Daily.hadithOf(today).let { DayText(getString(R.string.hadith_today), it.text, it.source) }
        val texts = if (!Look.palette.ramadan) listOf(ayah, hadith)
        // In Ramadan a short dhikr comes after each of them, as the owner chose for that look.
        else ShortAdhkar.ALL.flatMapIndexed { i, dhikr -> listOf(if (i % 2 == 0) ayah else hadith, DayText(getString(R.string.dhikr), dhikr, "")) }
        dailyCard = DailyCard(title, text, source, star, texts, places).also { fill(it) }
        return band
    }

    /** Gives the picture this minute: the prayers, the time left, and the weather that lights it. */
    private fun showScene(view: Scene, state: HomeState) {
        val city = Cities.byId(state.cityId)
        if (city == null) {
            val now = Calendar.getInstance()
            val hint = if (state.showPrayer) getString(R.string.choose_in_settings) else ""
            view.show(Scene.Moment(Scene.PLAIN_DAY, emptyList(), emptyList(), now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE), -1, "", "", named = false, hint = hint))
            return
        }
        val now = ZonedDateTime.now(city.zoneId())
        val reading = if (state.showWeather) store.weather()?.takeIf { it.cityId == city.id && System.currentTimeMillis() - it.atMillis in 0..Weather.SHOWN_FOR } else null
        view.show(momentOf(city, state, now.toLocalDate(), now.hour * 60 + now.minute, reading?.let { Air.of(it.code, it.degrees) } ?: Air.CLEAR))
    }

    private fun momentOf(city: City, state: HomeState, day: LocalDate, minute: Int, air: Air): Scene.Moment {
        val t = Prayer.times(city, day, state.prayerMethod(city), state.hanafiAsr(city))
        val all = listOf(t.fajr, t.sunrise, t.dhuhr, t.asr, t.maghrib, t.isha)
        val names = listOf(R.string.fajr, R.string.sunrise, R.string.dhuhr, R.string.asr, R.string.maghrib, R.string.isha).map { getString(it) }
        val next = Prayer.upcoming(all.filterIndexed { index, _ -> index != SUNRISE }, minute)
        val nextName = names[if (next.index >= SUNRISE) next.index + 1 else next.index]
        val leftFor = getString(R.string.left_for, nextName)
        val left = if (next.minutes < 60) getString(R.string.minutes, next.minutes) else getString(R.string.hours_minutes, next.minutes / 60, next.minutes % 60)
        return Scene.Moment(all.map { Prayer.minutesOf(it) }, names, all, minute, Prayer.current(all, minute), leftFor, left, named = state.showPrayer, air = air)
    }

    /**
     * The whole day in three quarters of a minute, from now until now again, so its light can be seen at any hour.
     * The sky is clear for it. Any button ends it, and the screen returns to the present.
     */
    private fun playDay() {
        backHome()
        val view = scene ?: return
        val state = store.load().copy(showPrayer = true)
        val city = Cities.byId(state.cityId) ?: return
        val now = ZonedDateTime.now(city.zoneId())
        val start = now.hour * 60 + now.minute
        handler.removeCallbacks(tick)
        var shownMinute = -1
        var moment: Scene.Moment? = null
        dayPlay = android.animation.ValueAnimator.ofFloat(0f, SunPath.DAY.toFloat()).apply {
            duration = DAY_PLAYS_FOR
            interpolator = android.view.animation.LinearInterpolator()
            addUpdateListener {
                val at = (start + it.animatedValue as Float).mod(SunPath.DAY.toFloat())
                val minute = at.toInt().coerceIn(0, SunPath.DAY - 1)
                if (minute != shownMinute) {
                    shownMinute = minute
                    moment = momentOf(city, state, now.toLocalDate(), minute, Air.CLEAR)
                    clockView?.text = java.time.LocalTime.of(minute / 60, minute % 60).let { t -> if (state.clock12) clock12.format(Date(now.with(t).toInstant().toEpochMilli())) else "%02d:%02d".format(Locale.ROOT, t.hour, t.minute) }
                }
                moment?.let { m -> view.play(m, at) }
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (dayPlay === animation) endDay()
                }
            })
            start()
        }
    }

    private fun endDay() {
        val playing = dayPlay ?: return
        dayPlay = null
        playing.cancel()
        if (inFront) startClock()
    }

    /** Behind the one tile that is ours: the adhkar, the settings, and the way into the box's own settings. */
    private fun openMenu() {
        showList(
            getString(R.string.menu),
            listOf(
                getString(R.string.menu_adhkar) to { openAdhkar(0, ::openMenu) },
                getString(R.string.settings) to { openSettings(0) },
                getString(R.string.play_day) to { playDay() },
                getString(R.string.box_settings) to { openBoxSettings() },
            ).filter { it.first != getString(R.string.play_day) || store.load().cityId.isNotEmpty() },
            back = ::backHome,
        )
    }

    private fun openBoxSettings() {
        try {
            startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: RuntimeException) {
            openFailed()
        }
    }

    private fun fill(board: DailyCard) {
        val entry = board.texts[board.at % board.texts.size]
        board.title.text = entry.title
        board.text.setTextSize(TypedValue.COMPLEX_UNIT_SP, fittingSize(entry.text, board.places))
        board.text.text = entry.text
        board.source.text = entry.source
        val named = entry.source.isNotEmpty()
        board.star.visibility = if (named) View.VISIBLE else View.GONE
        board.source.visibility = if (named) View.VISIBLE else View.GONE
    }

    /** The largest size at which the whole text stands in the band of this look. */
    private fun fittingSize(value: String, places: Scene.Places): Float {
        val ink = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { typeface = look.naskh }
        return listOf(26f, 24f, 22f, 20f, 18.5f, 17f).firstOrNull { size ->
            ink.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, resources.displayMetrics)
            @Suppress("DEPRECATION")
            val laid = android.text.StaticLayout(value, ink, dp(places.bandWidth), android.text.Layout.Alignment.ALIGN_CENTER, 1f, 0f, true)
            laid.lineCount <= 3 && laid.height <= dp(places.bandHeight - 20)
        } ?: 15f
    }

    private fun flip(board: DailyCard) {
        board.at++
        board.text.animate().alpha(0f).setDuration(350L).withEndAction {
            fill(board)
            board.text.animate().alpha(1f).setDuration(350L).start()
        }.start()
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
        if (fresh || now - weatherAsked < Weather.retryAfter(weatherFails)) return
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
            runOnUiThread {
                if (got == null) {
                    weatherFails++
                } else {
                    weatherFails = 0
                    store.saveWeather(got)
                    showWeather()
                }
            }
        }.start()
    }

    /** Mashhad first, then every other app by name. */
    private fun appRow(state: HomeState): View {
        val installed = installedMax().map { it.packageName }
        val mashhad = MaxCatalog.forRow(installed, state.chosenPackage)
        val all = AppList.load(this)
        val ours = all.firstOrNull { it.packageName == mashhad }
        val others = AppList.ordered(all.filterNot { app ->
            // An older app with the very same name is left out too, so the row never says «مشهد» twice.
            app.packageName in OWN_PACKAGES || app.packageName in MaxCatalog.packages ||
                (ours != null && app.label.trim() == getString(R.string.mashhad_app))
        }, store.appOrder()) { it.packageName }
        rowOrder = others.map { it.packageName }
        val strip = row().apply { setPadding(dp(40), dp(10), dp(40), dp(10)) }
        val first = if (ours != null) {
            appTile(getString(R.string.mashhad_app), ours.icon, true) { launchApp(ours) }
        } else {
            // Not installed: the approved logo, from its file and untouched, opens the official download.
            appTile(getString(R.string.get_mashhad), getDrawable(R.drawable.mashhad_logo)!!, true) { downloadOfficial() }
        }
        appTiles[mashhad ?: "mashhad-download"] = first
        strip.addView(first, tileParams())
        // One tile stands here for the two that are ours: the adhkar and the settings (owner, 2026-12-31).
        val menu = appTile(getString(R.string.menu), MenuSign(Look.GOLD, intArrayOf(Look.SIGN_TOP, Look.SIGN_LOW)), false) { openMenu() }.apply { tag = TAG_SETTINGS }
        appTiles["own-menu"] = menu
        strip.addView(menu, tileParams().apply { marginStart = tileGap() })
        // A TV set or a receiver that tells Android about its sockets and tuner gets one tile for them.
        if (TvInputs.list(this).isNotEmpty()) {
            val tile = appTile(getString(R.string.inputs), getDrawable(android.R.drawable.ic_menu_slideshow)!!, false) { openInputs() }
            appTiles["tv-inputs"] = tile
            strip.addView(tile, tileParams().apply { marginStart = tileGap() })
        }
        others.forEach { app ->
            val tile = appTile(app.label, app.icon, false) { if (movingApp == null) launchApp(app) }
            // A long press on OK: move the app along the row, or remove it from the box.
            tile.setOnLongClickListener {
                openAppMenu(app)
                true
            }
            if (app.packageName == movingApp) tile.background = look.tile(true)
            appTiles[app.packageName] = tile
            strip.addView(tile, tileParams().apply { marginStart = tileGap() })
        }
        return HorizontalScrollView(this).apply {
            isFocusable = false
            isHorizontalScrollBarEnabled = false
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            clipChildren = false
            addView(strip)
        }
    }

    private fun tileParams() = LinearLayout.LayoutParams(dp(92), dp(108))

    private fun tileGap() = dp(6)

    /** Every app is the same rounded square with its name under it, whatever shape it came in. */
    private fun appTile(name: String, icon: Drawable, ours: Boolean, onOk: () -> Unit): View {
        val picture = ImageView(this).apply {
            setImageBitmap(AppIcon.of(icon, dp(72)))
            scaleType = ImageView.ScaleType.FIT_XY
            setPadding(dp(5), dp(5), dp(5), dp(5))
            background = look.ring(false, ours)
        }
        val title = label(name, 13f, if (ours) Look.GOLD else Look.IVORY, ours).apply { gravity = Gravity.CENTER }
        return column().apply {
            id = View.generateViewId()
            gravity = Gravity.CENTER_HORIZONTAL
            isFocusable = true
            isFocusableInTouchMode = true
            tag = TAG_APP
            addView(picture, LinearLayout.LayoutParams(dp(82), dp(82)))
            addView(title, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(3) })
            setOnFocusChangeListener { view, focused ->
                picture.background = look.ring(focused, ours)
                title.setTextColor(if (focused || ours) Look.GOLD else Look.IVORY)
                title.typeface = if (focused || ours) look.bold else look.regular
                grow(view, focused, 1.10f)
            }
            setOnClickListener { onOk() }
        }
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
        // The device's own TV inputs come first, then apps that look like live TV, then the rest.
        val inputs = TvInputs.list(this)
        val rows = listOf<Pair<String, () -> Unit>>(
            getString(R.string.start_home) to {
                store.save(store.load().copy(startPackage = ""))
                done()
            },
        ) + inputs.map { input ->
            input.label to {
                store.save(store.load().copy(startPackage = TvInputs.PREFIX + input.id))
                done()
            }
        } + sorted.map { app ->
            app.label to {
                store.save(store.load().copy(startPackage = app.packageName))
                done()
            }
        }
        val current = store.load().startPackage
        val at = (inputs.map { TvInputs.PREFIX + it.id } + sorted.map { it.packageName }).indexOf(current) + 1
        showList(getString(R.string.set_start), rows, startAt = at, back = back)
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

    private fun openAdhkar(at: Int = 0, back: () -> Unit) {
        val rows = listOf<Pair<String, () -> Unit>>(getString(R.string.today) to { openToday { openAdhkar(0, back) } }) +
            Adhkar.groups.mapIndexed { index, group ->
                // Back from a group lands on that group's line, not on the first one.
                group.title to { openReader(group.title, group.items.map { ReaderItem(it.text, times(it.count)) }) { openAdhkar(index + 1, back) } }
            }
        showList(getString(R.string.adhkar), rows, startAt = at, back = back)
    }

    private fun openToday(back: () -> Unit) {
        val today = LocalDate.now(zoneOf(store.load()))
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
        val scroll = scroller(list)
        panel.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        panel.addView(more(scroll))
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
        // Ramadan is one look in four colours, so its colours are a line of their own.
        val looks = Palette.LOOKS
        val chosenLook = looks.indexOfFirst { it == state.palette || it.ramadan && state.palette.ramadan }
        rows += Setting(getString(R.string.set_look), lookName(state.palette)) {
            change(state.copy(paletteId = looks[(chosenLook + 1) % looks.size].id))
        }
        if (state.palette == Palette.MASHHAD) {
            rows += Setting(getString(R.string.set_backdrop), getString(if (state.cinema) R.string.backdrop_cinema else R.string.backdrop_islamic)) {
                change(state.copy(cinema = !state.cinema))
            }
        }
        if (state.palette.photos) {
            rows += Setting(getString(R.string.set_photo), Photo.byId(state.photoId)?.title ?: getString(R.string.photo_of_prayer)) {
                openPhotos(again) { id ->
                    store.save(store.load().copy(photoId = id))
                    applyChange()
                    openSettings(at)
                }
            }
        }
        if (state.palette.ramadan) {
            val colours = Palette.RAMADAN
            rows += Setting(getString(R.string.ramadan_colour), colourName(state.palette)) {
                change(state.copy(paletteId = colours[(colours.indexOf(state.palette) + 1) % colours.size].id))
            }
            rows += Setting(getString(R.string.lanterns), getString(if (state.lanternsMove) R.string.lanterns_move else R.string.lanterns_still)) {
                change(state.copy(lanternsMove = !state.lanternsMove))
            }
        }
        // A test box can hold several editions of Mashhad. The row shows one tile, and this picks which.
        val editions = installedMax()
        if (editions.size > 1) {
            val shown = MaxCatalog.forRow(editions.map { it.packageName }, state.chosenPackage)
            val at = editions.indexOfFirst { it.packageName == shown }.coerceAtLeast(0)
            rows += Setting(getString(R.string.set_edition), "${editions[at].title} · ${ltr(editions[at].version)}") {
                change(state.copy(chosenPackage = editions[(at + 1) % editions.size].packageName))
            }
        }
        val chosen = {
            applyChange()
            openSettings(at)
        }
        // The lines about how the box starts come early: they were missed at the bottom of the list.
        // The strongest way, and the only one that answers the Home button on boxes like the owner's.
        rows += Setting(getString(R.string.set_home_key), getString(if (HomeKeyService.enabled(this)) R.string.enabled else R.string.set_home_do)) {
            backHome()
            offerHomeKey()
        }
        // First of the start-up lines: on the owner's box this is the only way that survives a restart.
        rows += Setting(getString(R.string.set_boot), getString(if (bootAllowed()) R.string.enabled else R.string.set_home_do)) {
            if (bootAllowed()) Toast.makeText(this, getString(R.string.boot_ready), Toast.LENGTH_LONG).show()
            else {
                backHome()
                offerOpenAtBoot()
            }
        }
        val startLabel = if (state.startPackage.startsWith(TvInputs.PREFIX)) {
            TvInputs.list(this).firstOrNull { TvInputs.PREFIX + it.id == state.startPackage }?.label
        } else {
            AppList.load(this).firstOrNull { it.packageName == state.startPackage }?.label
        }
        rows += Setting(getString(R.string.set_start), startLabel ?: getString(R.string.start_home)) { openStartApps(again, chosen) }
        rows += Setting(getString(R.string.set_update), getString(if (state.autoUpdate) R.string.enabled else R.string.off)) {
            change(state.copy(autoUpdate = !state.autoUpdate))
            if (!state.autoUpdate) Updater.check(this, force = true)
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
        rows += Setting(getString(R.string.set_place), place) { openCountries(again, chosen) }
        if (city != null) {
            rows += Setting(getString(R.string.method), state.prayerMethod(city).title) { openMethods(city, again, chosen) }
            rows += Setting(getString(R.string.asr), getString(if (state.hanafiAsr(city)) R.string.asr_hanafi else R.string.asr_standard)) {
                change(state.copy(asr = if (state.hanafiAsr(city)) HomeState.STANDARD else HomeState.HANAFI))
            }
        }
        // With the Home button answered by us, the box's own home screen and its gear are out of reach,
        // so the way into the box's settings is kept here.
        rows += Setting(getString(R.string.box_settings), getString(R.string.open)) { openBoxSettings() }
        // Last: many boxes forget this choice after a restart (the owner's does), and its screen is the system's own.
        rows += Setting(getString(R.string.set_home), getString(if (isHomeScreen()) R.string.enabled_f else R.string.set_home_do)) {
            // The system's own screen is see-through on some boxes, so ours goes back to the plain home first.
            backHome()
            offerAsHome()
        }
        return rows
    }

    private fun lookName(palette: Palette): String = getString(
        when {
            palette.horizon -> R.string.look_horizon
            palette.mosque -> R.string.look_mosque
            palette.photos -> R.string.look_photos
            palette.ramadan -> R.string.look_ramadan
            else -> R.string.look_mashhad
        },
    )

    private fun colourName(palette: Palette): String = getString(
        when (palette) {
            Palette.GREEN -> R.string.colour_green
            Palette.NAVY -> R.string.colour_navy
            Palette.WINE -> R.string.colour_wine
            else -> R.string.colour_purple
        },
    )

    /** All the photographs at once, small, with the one in use under the remote. The first tile changes with the prayers. */
    private fun openPhotos(back: () -> Unit, choose: (String) -> Unit) {
        setPreview(false)
        val page = column().apply {
            setPadding(dp(40), dp(24), dp(40), dp(20))
            setBackgroundColor(Look.NIGHT)
            isClickable = true
        }
        val head = row().apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(heading(getString(R.string.set_photo), 22f))
        head.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        val credit = label("", 13f, Look.MUTED, false)
        head.addView(credit)
        page.addView(head, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(10) })
        val now = Photo.byId(store.load().photoId)
        var target: View? = null
        (listOf<Photo?>(null) + Photo.entries).chunked(5).forEach { line ->
            val shelf = row()
            line.forEach { photo ->
                val title = photo?.title ?: getString(R.string.photo_of_prayer)
                val small = PhotoTile(this, if (photo == null) Photo.OF_PRAYER else listOf(photo))
                val name = label(title, 13f, Look.IVORY, false).apply {
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                }
                val tile = column().apply {
                    setPadding(dp(3), dp(3), dp(3), dp(3))
                    isFocusable = true
                    isClickable = true
                    contentDescription = title
                    addView(small, LinearLayout.LayoutParams(MATCH, dp(90)))
                    addView(name, LinearLayout.LayoutParams(MATCH, dp(24)).apply { topMargin = dp(3) })
                    setOnFocusChangeListener { view, focused ->
                        view.background = if (focused) look.row(true) else null
                        name.setTextColor(if (focused) Look.NIGHT else if (photo == now) Look.GOLD else Look.IVORY)
                        if (focused) credit.text = if (photo == null) getString(R.string.photo_of_prayer_hint) else getString(R.string.photo_by, ltr(photo.by))
                    }
                    setOnClickListener { choose(photo?.id.orEmpty()) }
                }
                if (photo == now) { target = tile; name.setTextColor(Look.GOLD) }
                shelf.addView(tile, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = dp(5); marginEnd = dp(5) })
            }
            page.addView(shelf, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(8) })
        }
        setOverlay(page, back)
        target?.requestFocus()
    }

    /** Redraws the home screen behind settings after a choice. A new look needs a new backdrop too. */
    private fun applyChange() {
        if (builtFor(store.load()) != builtOn) buildStage() else refreshHome()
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
        val scroll = scroller(list)
        panel.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))
        panel.addView(more(scroll))
        panel.addView(gap(6))
        panel.addView(label("${getString(R.string.app_name)} · ${getString(R.string.version_label, ltr(versionName()))}", 12f, Look.MUTED, false))
        // What happened at the last start of the box, so a tester can read it out without a computer.
        panel.addView(label(bootReport(), 11f, Look.MUTED, false))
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
        showGuide(R.string.guide_title, listOf(R.string.guide_1, R.string.guide_2, R.string.guide_3), R.string.guide_limit) {
            try {
                startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                afterHomeChoice = true
                true
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, getString(R.string.make_home_hint), Toast.LENGTH_LONG).show()
                false
            }
        }
    }

    /**
     * The Home button. The user reads in Arabic what the service does and what it does not, before the box
     * shows its own warning, and then turns it on by hand in the box's accessibility settings.
     */
    private fun offerHomeKey() {
        showGuide(R.string.home_key_title, listOf(R.string.home_key_1, R.string.home_key_2, R.string.home_key_3), R.string.home_key_limit) {
            // On the owner's box the standard accessibility screen opened nothing (2026-12-31). A TV box keeps
            // that page inside its own settings app, so its known pages are tried by name first, and only the
            // ones the box really has. The last one is the box's settings, where the page is found by hand.
            fun page(pkg: String, cls: String) = Intent().setClassName(pkg, cls)
            val screens = listOf(
                page("com.android.tv.settings", "com.android.tv.settings.accessibility.AccessibilityActivity"),
                page("com.android.tv.settings", "com.android.tv.settings.system.AccessibilityActivity"),
                page("com.android.settings", "com.android.settings.Settings\$AccessibilitySettingsActivity"),
                Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS),
                Intent(android.provider.Settings.ACTION_SETTINGS),
            )
            val opened = screens.any { screen ->
                try {
                    if (screen.component != null && packageManager.resolveActivity(screen, 0) == null) return@any false
                    startActivity(screen.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    true
                } catch (_: RuntimeException) {
                    false
                }
            }
            if (opened) accessibilityAskedAt = android.os.SystemClock.elapsedRealtime()
            else Toast.makeText(this, getString(R.string.home_key_hint), Toast.LENGTH_LONG).show()
            opened
        }
    }

    /**
     * On the owner's box the accessibility page takes the request and closes at once, which looks like nothing
     * happened (2026-12-31). Back here that quickly, the box's settings open instead: from there he found it.
     */
    private fun afterAccessibilityPage() {
        val asked = accessibilityAskedAt
        accessibilityAskedAt = 0L
        if (asked == 0L || HomeKeyService.enabled(this)) return
        if (android.os.SystemClock.elapsedRealtime() - asked > BOUNCED) return
        Toast.makeText(this, getString(R.string.home_key_hint), Toast.LENGTH_LONG).show()
        try {
            startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: RuntimeException) {
            openFailed()
        }
    }

    /**
     * A box that will not let another app be its home screen still lets an app open itself after it starts,
     * once the user allows it to appear over other apps. Android asks for that permission by name and gives
     * nothing else with it here: the launcher draws nothing over other apps.
     */
    private fun offerOpenAtBoot() {
        if (bootAllowed()) return
        showGuide(R.string.boot_title, listOf(R.string.boot_1, R.string.boot_2, R.string.boot_3), R.string.boot_limit) {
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
            if (!opened) Toast.makeText(this, getString(R.string.boot_hint), Toast.LENGTH_LONG).show()
            opened
        }
    }

    /**
     * System screens are in English, so the steps are read here first, in Arabic, on a screen of our own.
     * Only then does the system screen open, over a plain dark cover: on the owner's box the system screen is
     * see-through, and the steps written behind it ran into its own text (2026-12-31).
     */
    private fun showGuide(title: Int, lines: List<Int>, limit: Int, open: () -> Boolean) {
        val panel = column().apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            background = look.sheet()
            setPadding(dp(30), dp(24), dp(30), dp(24))
        }
        panel.addView(heading(getString(title), 22f))
        panel.addView(gap(14))
        lines.forEach {
            panel.addView(label(getString(it), 18f, Look.IVORY, false).apply { maxLines = 2 })
            panel.addView(gap(10))
        }
        panel.addView(label(getString(if (title == R.string.home_key_title) R.string.home_key_note else R.string.guide_note), 14f, Look.GOLD, false).apply { maxLines = 2 })
        panel.addView(gap(6))
        panel.addView(label(getString(limit), 13f, Look.MUTED, false).apply { maxLines = 3 })
        panel.addView(gap(16))
        val go = listRow(getString(R.string.guide_go)) {
            backHome()
            val cover = View(this).apply {
                setBackgroundColor(Look.NIGHT)
                isClickable = true
            }
            homeGuide = cover
            root.addView(cover, match())
            if (!open()) {
                root.removeView(cover)
                homeGuide = null
            }
        }
        panel.addView(go)
        val frame = FrameLayout(this).apply { setBackgroundColor(0xE6000000.toInt()) }
        frame.addView(panel, FrameLayout.LayoutParams(dp(600), WRAP, Gravity.CENTER))
        setOverlay(frame, ::backHome)
        go.requestFocus()
    }

    private fun collectTagged(view: View, tag: String, into: MutableList<View>) {
        if (view.tag == tag) into.add(view)
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) collectTagged(view.getChildAt(i), tag, into)
        }
    }

    /**
     * Opens the official Mashhad file from the site. Most boxes have no browser to open it with, and some have
     * no network at that moment, so the other way in is then shown: the Downloader app and its code.
     */
    private fun downloadOfficial() {
        Toast.makeText(this, getString(R.string.download_starting), Toast.LENGTH_SHORT).show()
        Thread {
            val url = try {
                val conn = java.net.URL(MaxCatalog.OFFICIAL_INDEX).openConnection() as java.net.HttpURLConnection
                try {
                    conn.connectTimeout = 8000
                    conn.readTimeout = 8000
                    conn.setRequestProperty("Accept", "application/json")
                    MaxCatalog.officialApkUrl(conn.inputStream.bufferedReader().use { it.readText() })
                } finally {
                    conn.disconnect()
                }
            } catch (_: Exception) {
                null
            }
            runOnUiThread {
                val opened = url != null && try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    true
                } catch (_: RuntimeException) {
                    false
                }
                if (!opened) showDownloadHelp()
            }
        }.start()
    }

    private fun showDownloadHelp() {
        val downloader = AppList.load(this).firstOrNull { it.packageName == MaxCatalog.DOWNLOADER_APP }
        val rows = ArrayList<Pair<String, () -> Unit>>()
        if (downloader != null) rows += getString(R.string.get_open_downloader) to { launchApp(downloader) }
        rows += getString(R.string.get_code, ltr(MaxCatalog.DOWNLOADER_CODE)) to { downloader?.let { launchApp(it) } ?: Unit }
        rows += getString(R.string.get_site, ltr(MaxCatalog.SITE)) to { backHome() }
        showList(getString(R.string.get_mashhad), rows, back = ::backHome)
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

    /** A version such as 1.3.19-play keeps its own left-to-right order inside an Arabic line. */
    private fun ltr(text: String) = "\u2066$text\u2069"

    private fun bootReport(): String {
        val android = getString(R.string.report_android, ltr("${android.os.Build.VERSION.RELEASE} (${android.os.Build.VERSION.SDK_INT})"))
        val signal = getString(when (store.bootResult()) {
            HomeStore.BOOT_OPENED -> R.string.report_opened
            HomeStore.BOOT_BLOCKED -> R.string.report_blocked
            HomeStore.BOOT_SEEN -> R.string.report_seen
            HomeStore.BOOT_BY_SERVICE -> R.string.report_by_service
            HomeStore.BOOT_SERVICE_BLOCKED -> R.string.report_service_blocked
            else -> R.string.report_none
        })
        return "$android · $signal"
    }

    private fun versionName(): String = try {
        @Suppress("DEPRECATION")
        packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
    } catch (_: PackageManager.NameNotFoundException) {
        ""
    }

    /** A title with the short gold bar the Mashhad app puts beside its section names. */
    private fun heading(value: String, sizeSp: Float): LinearLayout = row().apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(View(context).apply { background = look.bar() }, LinearLayout.LayoutParams(dp(4), dp((sizeSp * 0.95f).toInt())))
        addView(label(value, sizeSp, Look.IVORY, true), LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(8) })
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

    /** «المزيد ↓» under a list, shown only while there are lines below the last one in view. */
    private fun more(scroll: ScrollView): TextView {
        val hint = label(getString(R.string.more), 12f, Look.GOLD, true).apply { visibility = View.INVISIBLE }
        val update = { hint.visibility = if (scroll.canScrollVertically(1)) View.VISIBLE else View.INVISIBLE }
        // Before Android 6 a list cannot say when it scrolls, so there the hint follows the layout only.
        if (android.os.Build.VERSION.SDK_INT >= 23) scroll.setOnScrollChangeListener { _, _, _, _, _ -> update() }
        scroll.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> update() }
        return hint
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

    private class WeatherBoard(val box: View, val degrees: TextView, val sky: TextView, val place: TextView)

    /** The day card, and which of its two texts is showing. */
    private class DayText(val title: String, val text: String, val source: String)

    private class DailyCard(
        val title: TextView,
        val text: TextView,
        val source: TextView,
        val star: View,
        val texts: List<DayText>,
        val places: Scene.Places,
        var at: Int = 0,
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
        /** True while this screen is the one the user sees. The boot receiver reads it. */
        @Volatile var inFront = false

        /** Whether this screen has been in front at all since the app's process started. */
        @Volatile var shown = false

        /** Whether the app chosen in «ابدأ على» has just been opened: the start of the box ends there, not here. */
        @Volatile var handedOver = false

        /** A number that changes each time the box starts. Before Android 7 it is the start time, to the minute. */
        fun bootId(context: android.content.Context): Long {
            if (android.os.Build.VERSION.SDK_INT >= 24) {
                val count = android.provider.Settings.Global.getInt(context.contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1)
                if (count >= 0) return count.toLong()
            }
            return (System.currentTimeMillis() - android.os.SystemClock.elapsedRealtime()) / 120_000L
        }

        /** True once any button was pressed since the box started. From then on nothing reopens by itself. */
        @Volatile var userActed = false
        /** Back from a page sooner than this, nobody read it: it closed by itself. */
        const val BOUNCED = 2_500L
        const val TAG_CARD_BUTTON = "card-button"
        const val TAG_APP = "app-tile"
        const val TAG_SETTINGS = "settings"
        private const val SUNRISE = 1
        private const val TURN_EVERY = 20_000L
        private const val DAY_PLAYS_FOR = 45_000L

        /** The start app opens only in the first minutes after the box starts. */
        private const val START_WINDOW = 5 * 60_000L
        private const val PREVIEW = 0.40f
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
