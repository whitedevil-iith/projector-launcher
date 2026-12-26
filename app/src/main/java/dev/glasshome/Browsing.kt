package dev.glasshome

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.io.File

/**
 * Forgetting what the browser stored: sign-ins, cookies, site data, copies of pages, the last page and choices for sites. Bookmarks stay.
 * The browser is a process of its own, so it is stopped first and its folder removed; nothing can be missed.
 */
object Browsing {
    const val SITES = "sites"
    // Files, because a changed setting is not seen in a process that is already running.
    private fun flag(c: Context) = File(c.filesDir, "forget")
    fun forgets(c: Context) = flag(c).exists()
    fun setForgets(c: Context, on: Boolean) { if (on) flag(c).createNewFile() else flag(c).delete() }

    private fun marker(c: Context) = File(c.filesDir, "browsing")
    fun opened(c: Context, id: String) { marker(c).writeText(id) }
    fun closed(c: Context, id: String) {
        if (marker(c).let { it.exists() && it.readText() == id }) marker(c).delete()
        if (forgets(c)) c.sendBroadcast(Intent(c, ForgetReceiver::class.java))
    }
    /** Another browser window may have been opened right after one closed. */
    fun isOpen(c: Context) = marker(c).exists()

    /** Slow. Not from the browser's own process. False if something could not be removed. */
    @Synchronized fun clear(c: Context): Boolean {
        fun browser() = c.getSystemService(ActivityManager::class.java).runningAppProcesses.orEmpty().find { it.processName == c.packageName + ":browser" }
        browser()?.let { android.os.Process.killProcess(it.pid) }
        for (i in 0 until 20) { if (browser() == null) break; Thread.sleep(100) }
        return delete(c)
    }

    /** Only while no web page is loaded. */
    fun delete(c: Context) = c.deleteSharedPreferences(SITES) and listOf(File(c.dataDir, "app_webview"), File(c.cacheDir, "WebView"), File(c.cacheDir, "org.chromium.android_webview")).map { !it.exists() || it.deleteRecursively() }.all { it }
}

class ForgetReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext; val wait = goAsync()
        Apps.worker.execute { try { if (!Browsing.isOpen(app)) Browsing.clear(app) } finally { wait.finish() } }
    }
}
