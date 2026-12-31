package shop.mashhad.home

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Keeps the launcher on its newest version without the user typing a link again.
 * It reads a small text file that names the newest version, and when that is newer than this one it
 * downloads the file, checks its fingerprint, and hands it to Android to install.
 *
 * Android itself refuses a file signed by anyone else, so only our own builds can ever replace this app.
 * Android 12 and later install it quietly; older ones show their own "update?" question first.
 * A Google Play edition must not carry this: Play does not allow an app to update itself from elsewhere.
 */
object Updater {
    /** Trial address on the shared hosting. To be moved to the official site before any public release. */
    const val FEED = "https://mashhad.shop/download/home.txt"
    private val HOSTS = setOf("mashhad.shop", "mashhadmax.com")
    private const val LARGEST = 60L * 1024 * 1024
    private const val AGAIN_AFTER = 30L * 60 * 1000

    data class Offer(val code: Int, val name: String, val url: String, val sha256: String)

    private val busy = AtomicBoolean(false)
    @Volatile private var lastCode = 0
    @Volatile private var lastAt = 0L

    /** Lines of `key=value`: code, name, url, sha256. Anything missing or odd means no offer. */
    fun parse(text: String): Offer? {
        val map = text.lines().mapNotNull { line ->
            val at = line.indexOf('=')
            if (at <= 0) null else line.substring(0, at).trim() to line.substring(at + 1).trim()
        }.toMap()
        val code = map["code"]?.toIntOrNull() ?: return null
        val url = map["url"].orEmpty()
        val sha = map["sha256"].orEmpty().lowercase()
        if (!trusted(url) || !Regex("[0-9a-f]{64}").matches(sha)) return null
        return Offer(code, map["name"].orEmpty(), url, sha)
    }

    /** Only https, and only our own hosts. */
    fun trusted(url: String): Boolean {
        val parsed = try { URL(url) } catch (_: Exception) { return false }
        return parsed.protocol == "https" && parsed.host.lowercase() in HOSTS
    }

    fun newer(offer: Offer, current: Int): Boolean = offer.code > current

    /** Asks in the background. [force] skips the wait after an earlier try at the same version. */
    fun check(context: Context, force: Boolean = false) {
        val app = context.applicationContext
        if (!busy.compareAndSet(false, true)) return
        Thread {
            try {
                val offer = parse(read(FEED)) ?: return@Thread
                if (!newer(offer, currentCode(app))) return@Thread
                val now = System.currentTimeMillis()
                if (!force && offer.code == lastCode && now - lastAt < AGAIN_AFTER) return@Thread
                lastCode = offer.code
                lastAt = now
                say(app, app.getString(R.string.update_found, offer.name))
                val file = File(app.cacheDir, "update.apk")
                download(offer.url, file)
                if (sha256(file) != offer.sha256) {
                    file.delete()
                    return@Thread
                }
                install(app, file)
                file.delete()
            } catch (_: Exception) {
                // No network, a full disk, a box that refuses: the next opening tries again.
            } finally {
                busy.set(false)
            }
        }.start()
    }

    private fun currentCode(context: Context): Int {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        @Suppress("DEPRECATION")
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else info.versionCode
    }

    private fun open(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 8_000
        connection.readTimeout = 20_000
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        return connection
    }

    private fun read(url: String): String {
        val connection = open(url)
        try {
            if (connection.responseCode != 200) return ""
            return connection.inputStream.use { it.readBytes().take(4096).toByteArray().toString(Charsets.UTF_8) }
        } finally {
            connection.disconnect()
        }
    }

    private fun download(url: String, into: File) {
        val connection = open(url)
        try {
            if (connection.responseCode != 200) throw IllegalStateException("no file")
            var total = 0L
            connection.inputStream.use { input ->
                into.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > LARGEST) throw IllegalStateException("too large")
                        output.write(buffer, 0, read)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun install(context: Context, file: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("home", 0, file.length()).use { output ->
                file.inputStream().use { it.copyTo(output) }
                session.fsync(output)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val result = PendingIntent.getBroadcast(context, id, Intent(context, UpdateReceiver::class.java), flags)
            session.commit(result.intentSender)
        }
    }

    private fun say(context: Context, text: String) {
        Handler(Looper.getMainLooper()).post { Toast.makeText(context, text, Toast.LENGTH_LONG).show() }
    }
}

/** Android answers the install here. When it wants the user's yes, its own question is opened. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val status = intent?.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE) ?: return
        if (status != PackageInstaller.STATUS_PENDING_USER_ACTION) return
        @Suppress("DEPRECATION")
        val ask = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
        try {
            context.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: RuntimeException) {
            // The box would not show its question now. The next opening asks again.
        }
    }
}
