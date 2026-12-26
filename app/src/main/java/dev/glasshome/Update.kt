package dev.glasshome

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.Uri
import android.provider.Settings
import java.io.File
import java.io.IOException
import org.json.JSONException
import org.json.JSONObject

/**
 * New versions from this project's GitHub releases. Android itself refuses an update
 * that is not signed with the same key as the installed copy, and asks before installing.
 */
object Update {
    private const val LATEST = "https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest"
    private const val DOWNLOADS = "https://github.com/${BuildConfig.UPDATE_REPO}/releases/download/"
    private const val DONE = "dev.glasshome.INSTALL_STATUS"
    private const val PAUSE = 6 * 3600_000L
    private var checked = 0L
    /** Downloaded and checked, waiting to be installed. */
    @Volatile var ready: Ready? = null
        private set

    class Ready(val version: String, val file: File)

    /** True on every fresh start, then a few times a day, as a home screen can stay open for weeks. */
    fun due() = checked == 0L || android.os.SystemClock.elapsedRealtime() - checked > PAUSE

    /** Slow. Downloads the newest version if it is newer than this one. Throws IOException when GitHub cannot be reached. */
    @Synchronized fun check(c: Context): Ready? {
        checked = android.os.SystemClock.elapsedRealtime()
        return try { look(c) } catch (e: IOException) { checked = 0; throw e } // Due again as soon as the network returns.
    }

    private fun look(c: Context): Ready? {
        val dir = File(c.cacheDir, "update")
        val (version, url) = try {
            val o = JSONObject(String(Suggestions.fetch(LATEST, 1024 * 1024)))
            val files = o.getJSONArray("assets")
            val apk = (0 until files.length()).map { files.getJSONObject(it).getString("browser_download_url") }.firstOrNull { it.endsWith(".apk") && it.startsWith(DOWNLOADS) }
            o.getString("tag_name").removePrefix("v") to apk
        } catch (e: JSONException) { throw IOException(e) }
        if (url == null || !newer(version, BuildConfig.VERSION_NAME)) { dir.deleteRecursively(); ready = null; return null }
        ready?.let { if (it.version == version && it.file.exists()) return it }
        dir.deleteRecursively(); dir.mkdirs()
        val file = File(dir, "new.apk").apply { writeBytes(Suggestions.fetch(url, 40 * 1024 * 1024)) }
        val info = c.packageManager.getPackageArchiveInfo(file.path, 0)
        if (info?.packageName != c.packageName || info.longVersionCode <= BuildConfig.VERSION_CODE) { file.delete(); throw IOException("Not a newer copy of this app") }
        return Ready(version, file).also { ready = it }
    }

    fun newer(a: String, b: String): Boolean {
        fun parts(s: String) = s.split('.').map { p -> p.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val x = parts(a); val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) { val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }; if (d != 0) return d > 0 }
        return false
    }

    /** Hands the file to Android, which shows its own question. */
    fun install(a: GlassActivity, r: Ready) {
        if (!a.packageManager.canRequestPackageInstalls()) {
            if (a.open("The install permission screen", Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${a.packageName}")), Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)))
                a.say("Allow Glass Home here, go back, and choose Update again")
            return
        }
        a.say("Preparing version ${r.version}")
        val app = a.applicationContext
        app.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
                if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                    @Suppress("DEPRECATION") val ask = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                    a.startActivity(ask); return
                }
                app.unregisterReceiver(this)
                if (status != PackageInstaller.STATUS_SUCCESS && status != PackageInstaller.STATUS_FAILURE_ABORTED && !a.isDestroyed) a.say("The update could not be installed")
            }
        }, IntentFilter(DONE), "dev.glasshome.INTERNAL", null) // The answer arrives in this app's own name; other apps may not send one.
        Apps.worker.execute {
            try {
                val installer = app.packageManager.packageInstaller
                installer.mySessions.forEach { installer.abandonSession(it.sessionId) }
                val id = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(app.packageName) })
                installer.openSession(id).use { s ->
                    s.openWrite("app", 0, r.file.length()).use { out -> r.file.inputStream().use { it.copyTo(out) }; s.fsync(out) }
                    val mutable = if (android.os.Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                    s.commit(PendingIntent.getBroadcast(app, id, Intent(DONE).setPackage(app.packageName), PendingIntent.FLAG_UPDATE_CURRENT or mutable).intentSender)
                }
            } catch (_: IOException) { a.runOnUiThread { a.say("The update could not be prepared. Try again.") } }
        }
    }
}
