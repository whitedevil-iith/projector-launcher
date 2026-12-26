package dev.glasshome

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Bundle
import android.text.format.DateFormat
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Date

class HomeActivity : GlassActivity() {
    private lateinit var clock: TextView
    private lateinit var dock: LinearLayout
    private lateinit var front: FrameLayout
    private lateinit var feed: FeedView
    private lateinit var more: View
    private lateinit var update: View
    private lateinit var status: TextView
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val speakers = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(d: Array<AudioDeviceInfo>) = showStatus()
        override fun onAudioDevicesRemoved(d: Array<AudioDeviceInfo>) = showStatus()
    }
    private var below = false
    private var shown: List<String>? = null
    private val tick = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { showTime(); checkCountry() } }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        front = FrameLayout(this).apply { clipChildren = false }
        stage.addView(front, FrameLayout.LayoutParams(FILL, FILL))
        clock = text(this, "", 60, 600).apply { fontFeatureSettings = "tnum" }
        front.put(clock, 56, 40, WRAP, WRAP)
        status = text(this, "", 24, 500, SOFT).apply { maxLines = 1; maxWidth = Ui.px(200); ellipsize = android.text.TextUtils.TruncateAt.END }
        front.put(status, 236, 62, WRAP, WRAP)

        val top = GlassView(this, 36)
        val row = LinearLayout(this).apply { val p = Ui.px(8); setPadding(p, p, p, p) }
        fun button(name: String, action: () -> Unit) = Pill(this, 28).apply {
            setPadding(Ui.px(28), 0, Ui.px(28), 0); addView(label(name, 26)); contentDescription = name; setOnClickListener { action() }
            row.addView(this, LinearLayout.LayoutParams(WRAP, Ui.px(56)))
        }
        update = button("Update") { Update.ready?.let { Update.install(this, it) } }.apply { visibility = View.GONE }
        button("HDMI") { open("HDMI", component("com.softwinner.awsource", ".MainActivity"), component("com.softwinner.awlivetv", ".MainActivity")) }
        button("Remote") { startActivity(Intent(this, RemoteActivity::class.java)) }
        button("All apps") { startActivity(ListActivity.of(this, "apps")) }
        button("Settings") { startActivity(ListActivity.of(this, "settings")) }
        top.addView(row)
        front.put(top, 48, 38, WRAP, 72, Gravity.TOP or Gravity.END)

        val share = big(R.drawable.ic_share, "Share screen", "From a phone, tablet or laptop") { startActivity(Intent(this, ShareActivity::class.java)) }
        front.put(share, 48, 142, 692, 308)
        front.put(big(R.drawable.ic_web, "Browser", "Search or open a site") { startActivity(Intent(this, BrowserActivity::class.java)) }, 764, 142, 468, 308)

        dock = LinearLayout(this).apply { val p = Ui.px(14); setPadding(p, p, p, p); clipChildren = false }
        front.put(GlassView(this).apply { addView(dock) }, 48, 478, 1184, 204)
        more = icon(this, R.drawable.ic_down).apply { alpha = .8f; contentDescription = "Suggestions below" }
        front.put(more, 0, 687, 32, 32, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        feed = FeedView(this) { s -> open(s.title, s.intent) }
        feed.visibility = View.GONE
        stage.addView(feed, FrameLayout.LayoutParams(FILL, FILL))
        share.requestFocus()
    }

    private fun goDown() {
        if (below) return
        below = true
        feed.visibility = View.VISIBLE
        feed.translationY = Ui.height.toFloat()
        slide()
        if (Suggestions.needsPermission(this) && !Suggestions.asked(this)) {
            Suggestions.setAsked(this)
            requestPermissions(arrayOf(Suggestions.PERMISSION), 1)
        } else fillFeed()
    }

    private fun goUp() {
        if (!below) return
        below = false
        slide()
        dock.getChildAt(0)?.requestFocus()
    }

    private fun slide() {
        front.visibility = View.VISIBLE
        front.animate().translationY(if (below) -Ui.height.toFloat() else 0f).withLayer().setDuration(320).setInterpolator(Ui.ease)
            .withEndAction { if (below) front.visibility = View.INVISIBLE }
        feed.animate().translationY(if (below) 0f else Ui.height.toFloat()).withLayer().setDuration(320).setInterpolator(Ui.ease)
            .withEndAction { if (!below) feed.visibility = View.GONE }
    }

    private fun fillFeed() {
        if (feed.isEmpty) feed.note("Loading suggestions") else feed.start()
        refresh()
        // YouTube and Prime Video need a moment the first time they are asked.
        feed.removeCallbacks(later); feed.postDelayed(later, 12_000)
    }
    /** Rows for another country are dropped when the time zone changes. */
    private fun checkCountry() {
        val now = Suggestions.country()
        if (now == country) return
        country = now; feed.clear()
        if (below) fillFeed()
    }
    private var country = Suggestions.country()

    private val later = Runnable { if (below) refresh() }

    /** Looks for rows that are still missing; leaves the page alone if nothing changed. */
    private fun refresh() {
        Suggestions.pictures.execute {
            if (Suggestions.active(this).all { it.pkg in feed.sources }) return@execute
            val from = Suggestions.country()
            val rows = Suggestions.load(this)
            runOnUiThread {
                when {
                    isDestroyed || !below || from != Suggestions.country() -> {}
                    rows.isEmpty() -> if (feed.isEmpty) feed.note("No suggestions yet. Open YouTube or Prime Video once, or check the Wi-Fi.")
                    rows.any { it.pkg !in feed.sources } -> { feed.fill(rows); feed.start() }
                }
            }
        }
    }

    override fun onRequestPermissionsResult(request: Int, names: Array<String>, results: IntArray) { feed.clear(); if (below) fillFeed() }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val vertical = e.keyCode == KeyEvent.KEYCODE_DPAD_DOWN || e.keyCode == KeyEvent.KEYCODE_DPAD_UP
        if (below) {
            if (vertical) {
                if (e.action == KeyEvent.ACTION_DOWN && !feed.move(e.keyCode) && e.repeatCount == 0) goUp()
                return true
            }
        } else if (e.keyCode == KeyEvent.KEYCODE_DPAD_DOWN && dock.hasFocus() && more.visibility == View.VISIBLE) {
            if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) goDown()
            return true
        }
        return super.dispatchKeyEvent(e)
    }

    // Pressing Home while already here goes back to the top.
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); goUp() }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) freed = true.also { feed.clear() }
    }
    private var freed = false

    private fun big(image: Int, title: String, hint: String, action: () -> Unit) = GlassView(this).apply {
        isFocusable = true; isClickable = true; contentDescription = "$title. $hint"
        put(icon(context, image), 40, 36, 84, 84)
        put(text(context, title, 56, 650), 40, 174, WRAP, WRAP)
        val sub = text(context, hint, 26, 400, SOFT)
        put(sub, 40, 242, WRAP, WRAP)
        onSelect = { sub.setTextColor(if (it) WHITE else SOFT) }
        setOnClickListener { action() }
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(tick, IntentFilter().apply { addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED) })
        showTime()
        checkCountry()
        showUpdate()
        audio.registerAudioDeviceCallback(speakers, null)
        network.start()
        Apps.worker.execute {
            val apps = Apps.favourites(this).mapNotNull { Apps.load(this, it) }
            val rows = Suggestions.active(this).isNotEmpty()
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                fillDock(apps)
                more.visibility = if (rows) View.VISIBLE else View.INVISIBLE
                if (freed) { freed = false; if (below) { if (rows) fillFeed() else goUp() } }
            }
        }
    }

    // After power-on, home is up before the Wi-Fi is.
    private val network = NetworkWatch(this) {
        showStatus()
        Remote.attach(this, false)
        if (below) { feed.retry(); refresh() }
        if (Update.due() && NetworkWatch.address(this) != null) Suggestions.pictures.execute {
            val new = try { if (Update.due()) Update.check(this) else null } catch (_: java.io.IOException) { null }
            runOnUiThread { if (!isDestroyed) { showUpdate(); if (new != null) say("Version ${new.version} is ready. Choose Update at the top.") } }
        }
    }

    override fun onStop() { audio.unregisterAudioDeviceCallback(speakers); network.stop(); unregisterReceiver(tick); super.onStop() }

    /** Trouble first, then the connected speaker, otherwise nothing. */
    private fun showStatus() {
        status.text = if (NetworkWatch.address(this) == null) "No Wi-Fi"
            else audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }?.productName ?: ""
    }

    private fun showUpdate() { update.visibility = if (Update.ready != null) View.VISIBLE else View.GONE }

    private fun showTime() { clock.text = DateFormat.format(if (DateFormat.is24HourFormat(this)) "H:mm" else "h:mm", Date()) }

    private fun fillDock(apps: List<InstalledApp>) {
        val now = apps.map { it.pkg }
        if (now == shown) return
        val hadFocus = dock.hasFocus()
        shown = now
        dock.removeAllViews()
        apps.forEach { a -> tile(IconView(this, a.icon, a.name.take(1), 108), a.name) { open(a.name, Apps.intent(this, a.pkg)) } }
        val edit = tile(IconView(this, null, "", 108), "Edit apps", R.drawable.ic_edit) { startActivity(ListActivity.of(this, "edit")) }
        if (hadFocus) edit.requestFocus()
    }

    private fun tile(image: IconView, name: String, glyph: Int = 0, action: () -> Unit): View {
        val label = text(this, name, 24, 500).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; gravity = Gravity.CENTER; setPadding(Ui.px(8), 0, Ui.px(8), 0) }
        val art = android.widget.FrameLayout(this).apply {
            clipChildren = false; put(image, 0, 0, 108, 108)
            if (glyph != 0) put(icon(context, glyph), 28, 28, 52, 52)
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; clipChildren = false
            isFocusable = true; isClickable = true; contentDescription = name
            addView(art, LinearLayout.LayoutParams(Ui.px(108), Ui.px(108)))
            addView(label, LinearLayout.LayoutParams(FILL, WRAP).apply { topMargin = Ui.px(14) })
            setOnFocusChangeListener { _, on -> image.ringed = on; art.animateGrow(if (on) 1.07f else 1f); label.typeface = Ui.face(if (on) 650 else 500) }
            setOnClickListener { action() }
            dock.addView(this, LinearLayout.LayoutParams(0, FILL, 1f))
        }
    }

    // Home is the bottom of the stack: Back only leaves the suggestions.
    @Deprecated("Deprecated in Java") override fun onBackPressed() { goUp() }
}

fun component(pkg: String, cls: String) = Intent(Intent.ACTION_MAIN).setComponent(ComponentName(pkg, if (cls.startsWith(".")) pkg + cls else cls))
