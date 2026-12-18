package shop.mashhad.home

import android.app.Activity
import android.content.ActivityNotFoundException
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HomeActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val arabic = Locale("ar")
    private val clockFormat = SimpleDateFormat("HH:mm", arabic)
    private val dateFormat = SimpleDateFormat("EEEE d MMMM", arabic)
    private lateinit var clockView: TextView
    private lateinit var dateView: TextView
    private var mashhadCard: View? = null

    private val tick = object : Runnable {
        override fun run() {
            if (::clockView.isInitialized) {
                val now = Date()
                clockView.text = clockFormat.format(now)
                dateView.text = dateFormat.format(now)
            }
            handler.postDelayed(this, 30_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildScreen())
        tick.run()
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(tick)
        tick.run()
        mashhadCard?.requestFocus()
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
    }

    private fun buildScreen(): View {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(48), dp(36), dp(48), dp(28))
            setBackgroundColor(NAVY)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(label(getString(R.string.app_name), 34f, IVORY, true))
        titles.addView(label(getString(R.string.trial), 14f, MUTED, false))
        header.addView(titles, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val clockCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }
        clockView = label("--:--", 56f, GOLD, true).apply { gravity = Gravity.END }
        dateView = label("", 16f, IVORY, false).apply { gravity = Gravity.END }
        clockCol.addView(clockView)
        clockCol.addView(dateView)
        header.addView(clockCol)
        page.addView(header)

        val apps = AppList.load(this).filter { it.packageName != packageName }
        val mashhad = MASHHAD_MAX_PACKAGES.firstNotNullOfOrNull { packageId ->
            apps.firstOrNull { it.packageName == packageId }
        }
        val others = apps.filter { it.packageName != mashhad?.packageName }

        page.addView(gap(28))
        val card = mashhadCard(mashhad)
        mashhadCard = card
        page.addView(card, LinearLayout.LayoutParams(dp(480), dp(156)))

        page.addView(gap(28))
        page.addView(label(getString(R.string.apps), 16f, GOLD, false))
        page.addView(gap(12))
        page.addView(
            appRow(others, card),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(140)),
        )
        return page
    }

    private fun mashhadCard(app: Launchable?): View {
        val card = LinearLayout(this).apply {
            id = View.generateViewId()
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            isFocusableInTouchMode = true
            setPadding(dp(24), dp(18), dp(24), dp(18))
            background = cardBackground(false)
            setOnFocusChangeListener { view, focused ->
                view.background = cardBackground(focused)
                view.scaleX = if (focused) 1.03f else 1f
                view.scaleY = if (focused) 1.03f else 1f
            }
        }
        card.addView(label("مشهد ماكس", 28f, IVORY, true))
        val subtitle = if (app == null) getString(R.string.mashhad_missing) else getString(R.string.open_mashhad)
        card.addView(label(subtitle, 16f, MUTED, false))
        card.setOnClickListener {
            if (app == null) {
                Toast.makeText(this, getString(R.string.install_first), Toast.LENGTH_SHORT).show()
            } else {
                try {
                    startActivity(app.intent)
                } catch (_: ActivityNotFoundException) {
                    // The app may have been removed or disabled since the list was built.
                    Toast.makeText(this, R.string.mashhad_missing, Toast.LENGTH_SHORT).show()
                }
            }
        }
        return card
    }

    private fun appRow(apps: List<Launchable>, card: View): View {
        if (apps.isEmpty()) return label(getString(R.string.no_apps), 16f, MUTED, false)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            gravity = Gravity.CENTER_VERTICAL
        }
        var firstId = View.NO_ID
        for (app in apps) {
            val tile = appTile(app, card)
            if (firstId == View.NO_ID) firstId = tile.id
            row.addView(tile, LinearLayout.LayoutParams(dp(148), dp(124)).apply {
                marginEnd = dp(12)
            })
        }
        card.nextFocusDownId = firstId
        val scroller = HorizontalScrollView(this).apply {
            isFocusable = false
            isHorizontalScrollBarEnabled = false
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            addView(row)
        }
        return scroller
    }

    private fun appTile(app: Launchable, card: View): View {
        val tile = LinearLayout(this).apply {
            id = View.generateViewId()
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isFocusable = true
            nextFocusUpId = card.id
            setPadding(dp(8), dp(10), dp(8), dp(8))
            background = cardBackground(false)
        }
        val icon = ImageView(this).apply {
            setImageDrawable(app.icon)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        tile.addView(icon, LinearLayout.LayoutParams(dp(52), dp(52)))
        tile.addView(gap(8))
        val name = label(app.label, 13f, IVORY, false).apply {
            gravity = Gravity.CENTER
            maxLines = 1
        }
        tile.addView(name, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        tile.setOnFocusChangeListener { view, focused ->
            view.background = cardBackground(focused)
            view.scaleX = if (focused) 1.06f else 1f
            view.scaleY = if (focused) 1.06f else 1f
            if (focused) view.requestRectangleOnScreen(android.graphics.Rect(0, 0, view.width, view.height), false)
        }
        tile.setOnClickListener { startActivity(app.intent) }
        return tile
    }

    private fun cardBackground(focused: Boolean): GradientDrawable {
        return GradientDrawable().apply {
            cornerRadius = dp(18).toFloat()
            setColor(if (focused) 0xFF163044.toInt() else CARD)
            setStroke(dp(if (focused) 3 else 1), if (focused) GOLD else 0x33E6BC6A)
        }
    }

    private fun label(value: String, sizeSp: Float, color: Int, bold: Boolean): TextView {
        return TextView(this).apply {
            text = value
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            isFocusable = false
        }
    }

    private fun gap(dpSize: Int): View {
        return View(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(dpSize))
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private val MASHHAD_MAX_PACKAGES = listOf(
            "com.mashhadmax.tv",
            "com.mashhadmax.tv.play",
            "com.mashhadmax.tv.lab",
        )
        const val NAVY = 0xFF020816.toInt()
        const val IVORY = 0xFFF5F6FA.toInt()
        const val GOLD = 0xFFE6BC6A.toInt()
        const val CARD = 0xFF0C1824.toInt()
        const val MUTED = 0xFF9AA3B2.toInt()
    }
}
