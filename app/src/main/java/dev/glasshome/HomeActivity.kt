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
    private lateinit var weather: TextView
    private lateinit var greeting: TextView
    private lateinit var share: GlassView
    private lateinit var browser: GlassView
    private lateinit var shelf: GlassView
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val speakers = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(d: Array<AudioDeviceInfo>) = showStatus()
        override fun onAudioDevicesRemoved(d: Array<AudioDeviceInfo>) = showStatus()
    }
    private var below = false
    private var shown: List<String>? = null
    private val tick = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { if (!below && checkLook()) return; showTime(); showStatus(); checkCountry(); decorate(); saver?.move() } }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        front = FrameLayout(this).apply { clipChildren = false }
        stage.addView(front, FrameLayout.LayoutParams(FILL, FILL))
        clock = text(this, "", 60, 600).apply { fontFeatureSettings = "tnum" }
        front.put(clock, 56, 30, WRAP, WRAP)
        status = text(this, "", 24, 500, SOFT).apply { maxLines = 1; maxWidth = Ui.px(200); ellipsize = android.text.TextUtils.TruncateAt.END }
        weather = text(this, "", 24, 500, SOFT).apply { maxLines = 1; maxWidth = Ui.px(230); ellipsize = android.text.TextUtils.TruncateAt.END }
        front.put(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; addView(status); addView(weather) }, 236, 30, WRAP, 74)
        greeting = text(this, "", 26, 500, SOFT).apply { maxLines = 1; maxWidth = Ui.px(560); ellipsize = android.text.TextUtils.TruncateAt.END }
        front.put(greeting, 58, 98, WRAP, WRAP)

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

        share = big(R.drawable.ic_share, "Share screen", "From a phone, tablet or laptop") { startActivity(Intent(this, ShareActivity::class.java)) }
        front.put(share, 48, 142, 692, 308)
        browser = big(R.drawable.ic_web, "Browser", "Search or open a site") { startActivity(Intent(this, BrowserActivity::class.java)) }
        front.put(browser, 764, 142, 468, 308)

        dock = LinearLayout(this).apply { val p = Ui.px(14); setPadding(p, p, p, p); clipChildren = false }
        shelf = GlassView(this).apply { addView(dock) }
        front.put(shelf, 48, 478, 1184, 204)
        more = icon(this, R.drawable.ic_down).apply { alpha = .8f; contentDescription = "Suggestions below" }
        front.put(more, 0, 687, 32, 32, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        feed = FeedView(this) { s -> open(s.title, s.intent) }
        feed.visibility = View.GONE
        stage.addView(feed, FrameLayout.LayoutParams(FILL, FILL))
        // After power-on Android expects touch, where ordinary views cannot be highlighted until a key is pressed.
        share.isFocusableInTouchMode = true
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
            if (Suggestions.active(this).all { it.pkg in feed.sources || (it.pkg == Suggestions.CONTINUE && !feed.isEmpty) }) return@execute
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

    // A dim clock when nobody has pressed a key for a while. It moves every minute, so nothing burns in.
    private var saver: SaverView? = null
    private var waking = false
    private val saverDue = Runnable {
        if (saver == null && !counting && preview == null && Personal.isOn(this, Personal.SAVER)) {
            endShow(); saver = SaverView(this, theme).also { it.elevation = Ui.pxf(50f); stage.addView(it, FrameLayout.LayoutParams(FILL, FILL)) }
        }
    }
    private fun awake() { stage.removeCallbacks(saverDue); stage.postDelayed(saverDue, 180_000) }
    private fun endSaver() { saver?.let { stage.removeView(it) }; saver = null }
    override fun onResume() { super.onResume(); awake() }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        awake()
        // The key that wakes home does nothing else.
        if (saver != null && e.action == KeyEvent.ACTION_DOWN) { endSaver(); waking = true }
        if (waking) { if (e.action == KeyEvent.ACTION_UP) waking = false; return true }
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
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); goUp(); decorate() }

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
        base[this] = onSelect
        setOnClickListener { action() }
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(tick, IntentFilter().apply { addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED) })
        showTime()
        checkCountry()
        decorate()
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

    override fun onStop() { audio.unregisterAudioDeviceCallback(speakers); network.stop(); unregisterReceiver(tick)
        greeting.removeCallbacks(second); counting = false; endSaver(); stage.removeCallbacks(saverDue); big?.visibility = View.GONE; endShow(); preview = null; previewFrom = null
        super.onStop()
    }

    // Festivals

    private var theme: Festival? = null
    private var face: String? = null
    private val decor = ArrayList<View>()
    private var show: ShowView? = null

    /** Puts today's theme on home. Does nothing when it is there already. */
    private fun decorate() {
        val today = java.time.LocalDate.now()
        val birthdays = Personal.birthdays(this)
        val now = preview?.first ?: Festival.of(today, Personal.festivals(this), birthdays)
        val mine = preview?.second ?: birthdays.filter { it.kind == now && it.on(today) }.let { l -> l.find { it.photo != null } ?: l.firstOrNull() }
        // The last minute of the year writes its own line.
        if (!counting) greeting.text = preview?.let { (f, day) -> Festival.greet(f, listOfNotNull(day?.name)) }
            ?: if (Personal.isOn(this, Personal.GREETING)) Festival.line(today, java.time.LocalTime.now().hour, Personal.festivals(this), birthdays) else ""
        if (preview != null) say("This is a preview. Press Back to return.")
        if (now == theme && mine?.photo == face) { if (preview != null && now != null) play(now); return }
        theme = now; face = mine?.photo
        decor.forEach { (it.parent as? android.view.ViewGroup)?.removeView(it) }; decor.clear(); endShow()
        share.onSelect = shareSelect; browser.onSelect = browserSelect
        if (now == null) return
        fun add(to: FrameLayout, v: View, x: Int, y: Int, w: Int, h: Int) { to.put(v, x, y, w, h); decor.add(v) }
        val a = CharacterView(this, now, true); val b = CharacterView(this, now, false)
        add(share, a, 452, 92, 214, 214); add(browser, b, 296, 142, 160, 160)
        share.onSelect = { shareSelect?.invoke(it); if (it) a.greet() }
        browser.onSelect = { browserSelect?.invoke(it); if (it) b.greet() }
        face?.let { android.graphics.BitmapFactory.decodeFile(Personal.photo(this, it).path) }?.let { add(share, PhotoView(this, it, Ui.px(150)), 296, 22, 150, 150) }
        val edge = TrimView(this, now, false)
        add(shelf, edge, 0, -30, 1184, 48); edge.appear()
        add(front, TrimView(this, now, true), 26, -8, 70, 70)
        if (preview != null || now != lastShow || android.os.SystemClock.elapsedRealtime() - lastShowAt > 3 * 3600_000L) play(now)
    }

    /** The short animation: once when a theme first appears, then at most every three hours. */
    private fun play(f: Festival) {
        if (below || show != null || !android.animation.ValueAnimator.areAnimatorsEnabled()) return
        lastShow = f; lastShowAt = android.os.SystemClock.elapsedRealtime()
        show = ShowView(this, f) { endShow() }.also { it.elevation = Ui.pxf(30f); stage.addView(it, FrameLayout.LayoutParams(FILL, FILL)) }
    }
    private fun endShow() { show?.let { stage.removeView(it) }; show = null }

    // The last minute of the year.
    private var big: TextView? = null
    private var counting = false
    private val second = Runnable { countDown() }
    private fun countDown() {
        greeting.removeCallbacks(second)
        val t = java.time.LocalDateTime.now()
        if (t.monthValue == 12 && t.dayOfMonth == 31 && t.hour == 23 && t.minute == 59 && Personal.isOn(this, Festival.NEW_YEAR.name)) {
            counting = true
            val left = 60 - t.second
            greeting.text = "New Year in $left"
            if (left <= 10 && !below) {
                val n = big ?: text(this, "", 340, 700).apply { gravity = Gravity.CENTER; elevation = Ui.pxf(32f); setBackgroundColor(0xB3000000.toInt()); stage.addView(this, FrameLayout.LayoutParams(FILL, FILL)); big = this }
                n.text = "$left"; n.visibility = View.VISIBLE
            }
            greeting.postDelayed(second, 1000L - t.nano / 1_000_000 + 5)
        } else if (counting) { counting = false; big?.visibility = View.GONE; showTime(); decorate(); play(Festival.NEW_YEAR) }
    }

    /** Trouble first, then the connected speaker, otherwise nothing. */
    private fun showStatus() {
        val sleep = SleepTimer.left(this)
        status.text = if (NetworkWatch.address(this) == null) "No Wi-Fi" else if (sleep > 0) "Dark in $sleep min"
            else audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }?.productName ?: ""
        status.visibility = if (status.text.isEmpty()) View.GONE else View.VISIBLE
        weather.text = Weather.line(this)
        weather.visibility = if (weather.text.isEmpty()) View.GONE else View.VISIBLE
        if (NetworkWatch.address(this) != null) Weather.refresh(applicationContext) { runOnUiThread { if (!isDestroyed) showStatus() } }
    }

    private fun showUpdate() { update.visibility = if (Update.ready != null) View.VISIBLE else View.GONE }

    private fun showTime() { countDown(); clock.text = DateFormat.format(if (DateFormat.is24HourFormat(this)) "H:mm" else "h:mm", Date()) }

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

    private val shareSelect by lazy { base[share] }
    private val browserSelect by lazy { base[browser] }
    private val base = HashMap<View, ((Boolean) -> Unit)?>()

    companion object {
        /** A theme to try out, with the person for special days. Ends when home is left. */
        var preview: Pair<Festival, Birthday?>? = null
        /** The screen the try-out was started from; Back returns there. */
        var previewFrom: Intent? = null
        private var lastShow: Festival? = null
        private var lastShowAt = 0L
    }

    // Home is the bottom of the stack: Back only leaves the suggestions.
    @Deprecated("Deprecated in Java") override fun onBackPressed() {
        val back = previewFrom
        if (preview != null && back != null && !below) startActivity(back) else goUp()
    }
}

fun component(pkg: String, cls: String) = Intent(Intent.ACTION_MAIN).setComponent(ComponentName(pkg, if (cls.startsWith(".")) pkg + cls else cls))

private class SaverView(c: Context, theme: Festival?) : FrameLayout(c) {
    private val group = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
    private val time = text(c, "", 150, 500, 0xFF8B90A0.toInt()).apply { fontFeatureSettings = "tnum" }
    private val date = text(c, "", 34, 400, 0xFF6F7482.toInt())
    init {
        setBackgroundColor(0xFF000000.toInt())
        if (theme != null) group.addView(CharacterView(c, theme, true).apply { alpha = .45f }, LinearLayout.LayoutParams(Ui.px(130), Ui.px(130)))
        group.addView(time, LinearLayout.LayoutParams(WRAP, WRAP)); group.addView(date, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = Ui.px(6) })
        addView(group, LayoutParams(WRAP, WRAP, Gravity.CENTER))
        alpha = 0f; animate().alpha(1f).duration = 1200
        move()
    }
    fun move() {
        time.text = DateFormat.format(if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm", Date()); date.text = DateFormat.format("EEEE d MMMM", Date())
        group.translationX = Ui.pxf(kotlin.random.Random.nextInt(-330, 331).toFloat()); group.translationY = Ui.pxf(kotlin.random.Random.nextInt(-140, 141).toFloat())
    }
}
