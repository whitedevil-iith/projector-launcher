package dev.glasshome

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView

/** A list on the left and, on the right, what the selected row does. */
abstract class PaneActivity : GlassActivity() {
    protected lateinit var rows: LinearLayout
    protected lateinit var detail: FrameLayout

    protected fun panes(title: String) {
        val pane = GlassView(this)
        pane.put(text(this, title, 44, 650), 40, 36, WRAP, WRAP)
        rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false; isFocusable = false; isVerticalFadingEdgeEnabled = true; setFadingEdgeLength(Ui.px(40)); addView(rows) }
        // The glass lets its children draw outside themselves, so the list needs a frame that does not.
        pane.put(FrameLayout(this).apply { addView(scroll) }, 16, 108, 432, 500)
        stage.put(pane, 48, 48, 464, 624)
        detail = GlassView(this)
        stage.put(detail, 536, 48, 696, 624)
    }

    protected fun row(name: String, height: Int = 70, select: () -> Unit, action: () -> Unit) = Pill(this, 24).apply {
        setPadding(Ui.px(24), 0, Ui.px(24), 0); onSelect = select; setOnClickListener { action() }; contentDescription = name
        rows.addView(this, LinearLayout.LayoutParams(FILL, Ui.px(height)))
    }

    protected fun explain(s: String) {
        detail.removeAllViews()
        detail.put(text(this, s, 34).apply { setLineSpacing(0f, 1.25f) }, 48, 48, 580, WRAP)
    }

    protected class SendPage(val title: String, val button: String, val w: Int, val h: Int, val crop: Boolean, val many: Boolean = false)

    /** Shows how to send photos from a phone and starts the page for it. The caller closes it. */
    protected fun phoneUpload(p: SendPage, note: String, onPhoto: (ByteArray) -> Reply): java.io.Closeable? {
        val ip = NetworkWatch.address(this)
        if (ip == null) { explain("Connect the projector to Wi-Fi in Settings first."); return null }
        val page = assets.open("send.html").bufferedReader().readText().replace("{{TITLE}}", p.title).replace("{{BUTTON}}", p.button)
            .replace("{{W}}", "${p.w}").replace("{{H}}", "${p.h}").replace("{{CROP}}", "${p.crop}").replace("{{MANY}}", if (p.many) "multiple" else "")
        return Upload(ip, Reply(200, page, LocalServer.HTML), onPhoto) { u ->
            if (u == null) return@Upload explain("Could not start. Check the Wi-Fi and open this screen again.")
            detail.removeAllViews()
            detail.put(text(this, "On a phone using the same Wi-Fi, open:", 28, 400, SOFT), 48, 48, 600, WRAP)
            detail.put(text(this, "${ip.hostAddress}:${u.port}", 48, 650), 48, 88, 620, WRAP)
            detail.put(text(this, "The phone warns once that the connection is not private. That is expected here: choose Advanced or Show Details, then continue.", 26, 400, SOFT).apply { setLineSpacing(0f, 1.2f) }, 48, 170, 600, WRAP)
            detail.put(text(this, "Then type this code:", 28, 400, SOFT), 48, 318, 600, WRAP)
            detail.put(text(this, u.code, 84, 650).apply { fontFeatureSettings = "tnum"; letterSpacing = .06f }, 48, 356, 620, WRAP)
            detail.put(text(this, note, 26, 400, SOFT).apply { setLineSpacing(0f, 1.25f); gravity = Gravity.BOTTOM }, 48, 506, 600, 74)
        }
    }

    /** The encrypted page for photos, and one that sends browsers on to it. Starts in the background. */
    protected inner class Upload(ip: java.net.InetAddress, page: Reply, onPhoto: (ByteArray) -> Reply, started: (Upload?) -> Unit) : java.io.Closeable {
        private var secure: LocalServer? = null
        private var plain: LocalServer? = null
        private var closed = false
        val port get() = plain!!.port
        val code get() = secure!!.code
        init {
            Apps.worker.execute {
                var s: LocalServer? = null; var p: LocalServer? = null
                try {
                    s = LocalServer(ip, 47444, page, Certificate.sockets()) { data, _ -> onPhoto(data) }
                    p = LocalServer(ip, 8080, Reply(302, "", location = "https://${ip.hostAddress}:${s.port}/"))
                } catch (_: java.io.IOException) { } catch (_: java.security.GeneralSecurityException) { }
                runOnUiThread {
                    if (closed || isDestroyed || p == null) { s?.close(); p?.close(); if (!closed && !isDestroyed) started(null) }
                    else { secure = s; plain = p; started(this) }
                }
            }
        }
        override fun close() { closed = true; secure?.close(); plain?.close() }
    }
}

class ListActivity : PaneActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        when (intent.getStringExtra("list")) {
            "settings" -> settings()
            "suggestions" -> suggestions()
            "edit" -> apps("Edit apps", ::editRow)
            "remove" -> remove()
            else -> apps("All apps", ::appRow)
        }
    }

    private fun settings() {
        panes("Settings")
        val pm = packageManager
        listOf(
            Triple("Picture size and shape", "Make the picture bigger or smaller, or straighten slanted edges.", component("ashd.rockchip.keystone", ".MainActivity")),
            Triple("Personalise", "Special days, festival themes, greeting, weather, clock screensaver and night dimming.", Intent(this, PersonaliseActivity::class.java)),
            Triple("Sleep timer", "Pause what is playing and go dark after a while.", Intent(this, PersonaliseActivity::class.java).putExtra("page", "sleep")),
            Triple("Kids mode", "Show only the apps you choose until a PIN is typed.", Intent(this, PersonaliseActivity::class.java).putExtra("page", "kids")),
            Triple("Photo slideshow", "Send photos from your phone and play them on the wall.", Intent(this, PhotosActivity::class.java)),
            Triple("Wallpaper", "Use your own photo behind the glass.", Intent(this, WallpaperActivity::class.java)),
            Triple("Connected phones", "See which phones can use the remote and disconnect them.", Intent(this, PersonaliseActivity::class.java).putExtra("page", "phones")),
            Triple("Browsing data", "Remove sign-ins and everything else the browser stored.", Intent(this, PersonaliseActivity::class.java).putExtra("page", "browsing")),
            Triple("Suggestions", "Choose which apps show suggestions below the home screen.", of(this, "suggestions")),
            Triple("Uninstall apps", "Remove apps you no longer use.", of(this, "remove")),
            Triple("Wi-Fi", "Choose a network.", Intent(Settings.ACTION_WIFI_SETTINGS)),
            Triple("Bluetooth", "Connect speakers, headphones or a remote.", Intent(Settings.ACTION_BLUETOOTH_SETTINGS)),
            Triple("All settings", "Everything else on the projector: sound, focus, language, storage and updates.", Intent(Settings.ACTION_SETTINGS)),
            Triple("Old home screen", "Open the home screen the projector came with, just this once. The Home button still opens your chosen one.", component("com.ashd.launcher10", "com.ashd.activity.HomeActivity")),
            Triple("Home button", "Choose which home screen the Home button opens: this one or the old one.", Intent(Settings.ACTION_HOME_SETTINGS)),
        ).filter { pm.resolveActivity(it.third, 0) != null }.forEach { (name, about, i) ->
            row(name, select = { explain(about) }) { open(name, i) }.apply { addView(label(name, 30)) }
        }
        row("Update", select = { explain("Glass Home ${BuildConfig.VERSION_NAME}.\n\nPress OK to look for a new version.") }) {
            explain("Looking for a new version")
            Suggestions.pictures.execute {
                val found = try { Result.success(Update.check(this)) } catch (e: java.io.IOException) { Result.failure(e) }
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    val new = found.getOrNull()
                    explain(when {
                        found.isFailure -> "Could not reach GitHub. Check the Wi-Fi and try again."
                        new == null -> "Glass Home ${BuildConfig.VERSION_NAME} is the newest version."
                        else -> "Version ${new.version} is ready. Android asks you to confirm."
                    })
                    if (new != null) Update.install(this, new)
                }
            }
        }.apply { addView(label("Update", 30)) }
        rows.getChildAt(0)?.requestFocus()
    }

    private fun suggestions() {
        panes("Suggestions")
        explain("Install YouTube, Prime Video or Netflix to see suggestions.")
        Suggestions.installed(this).forEach { s ->
            fun state() = if (Suggestions.isOn(this, s)) "On" else "Off"
            fun hint() = explain("${s.about}\n\nPress OK to turn ${if (Suggestions.isOn(this, s)) "off" else "on"}.")
            lateinit var mark: android.widget.TextView
            row(s.name, select = { hint() }) {
                Suggestions.set(this, s, !Suggestions.isOn(this, s))
                mark.text = state(); hint()
                if (Suggestions.isOn(this, s) && Suggestions.needsPermission(this)) requestPermissions(arrayOf(Suggestions.PERMISSION), 1)
            }.apply {
                addView(label(s.name, 30), LinearLayout.LayoutParams(0, WRAP, 1f))
                mark = label(state(), 26, SOFT, DIM_INK, 400); addView(mark)
            }
        }
        rows.getChildAt(0)?.requestFocus()
    }

    private fun apps(title: String, add: (InstalledApp) -> Unit) {
        panes(title)
        explain("")
        Apps.worker.execute {
            val apps = Apps.all(this)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                apps.forEach(add)
                rows.getChildAt(0)?.requestFocus()
            }
        }
    }

    private fun remove() = apps("Uninstall apps") { a ->
        // Android shows its own confirmation before anything is removed.
        if (Apps.removable(this, a)) row(a.name, select = { explain("Press OK to uninstall ${a.name}. You will be asked to confirm.") }) {
            open(a.name, Intent(Intent.ACTION_DELETE, android.net.Uri.fromParts("package", a.pkg, null))); removing = true
        }.app(a)
    }
    private var removing = false
    override fun onResume() { super.onResume(); if (removing) { removing = false; recreate() } }

    private fun Pill.app(a: InstalledApp) {
        addView(IconView(context, a.icon, a.name.take(1), 48), LinearLayout.LayoutParams(Ui.px(48), Ui.px(48)).apply { marginEnd = Ui.px(20) })
        addView(label(a.name, 28), LinearLayout.LayoutParams(0, WRAP, 1f))
    }

    private fun appRow(a: InstalledApp) { row(a.name, select = { explain("Press OK to open ${a.name}.") }) { open(a.name, Apps.intent(this, a.pkg)) }.app(a) }

    // Edit apps: OK adds or removes, Left and Right change the place on home.

    private val marks = LinkedHashMap<String, android.widget.TextView>()
    private var editing: InstalledApp? = null
    /** Apps that were uninstalled must not keep using up places. */
    private fun chosen() = Apps.favourites(this).filter { Apps.intent(this, it) != null }

    private fun editRow(a: InstalledApp) {
        row(a.name, select = { editing = a; editHint() }) {
            val now = chosen()
            when {
                a.pkg in now -> Apps.setFavourites(this, now - a.pkg)
                now.size >= Apps.MAX -> { say("Home is full. Remove an app first."); return@row }
                else -> Apps.setFavourites(this, now + a.pkg)
            }
            showPlaces()
        }.apply { app(a); val m = label("", 24, SOFT, DIM_INK, 400); m.setPadding(Ui.px(16), 0, 0, 0); addView(m); marks[a.pkg] = m }
        showPlaces()
    }

    private fun showPlaces() {
        val now = chosen()
        marks.forEach { (pkg, m) -> m.text = (now.indexOf(pkg) + 1).let { if (it > 0) "Place $it" else "" } }
        editHint()
    }

    private fun editHint() {
        val a = editing ?: return
        explain(if (a.pkg in chosen()) "Press Left or Right to move ${a.name} on home.\n\nPress OK to remove it." else "Press OK to add ${a.name} to home.")
    }

    override fun dispatchKeyEvent(e: android.view.KeyEvent): Boolean {
        val step = when (e.keyCode) { android.view.KeyEvent.KEYCODE_DPAD_LEFT -> -1; android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> 1; else -> 0 }
        val a = editing
        if (step == 0 || a == null) return super.dispatchKeyEvent(e)
        if (e.action == android.view.KeyEvent.ACTION_DOWN) {
            val now = chosen().toMutableList(); val from = now.indexOf(a.pkg); val to = from + step
            if (from >= 0 && to in now.indices) { now.add(to, now.removeAt(from)); Apps.setFavourites(this, now); showPlaces() }
        }
        return true
    }

    companion object { fun of(c: Context, list: String) = Intent(c, ListActivity::class.java).putExtra("list", list) }
}
