package dev.glasshome

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.os.SystemClock
import android.view.Choreographer
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject

/** One tab, a pointer moved by the remote, and its own keyboard. */
class BrowserActivity : GlassActivity() {
    private enum class Mode { START, PAGE }
    private var mode = Mode.START
    private lateinit var web: PageView
    private lateinit var tiles: FrameLayout
    private lateinit var bar: GlassView
    private lateinit var field: Pill
    private lateinit var address: TextView
    private lateinit var save: Pill
    private lateinit var saveLabel: TextView
    private lateinit var progress: View
    private lateinit var keyboard: KeyboardView
    private lateinit var pointer: ImageView
    private lateinit var trouble: GlassView
    private lateinit var troubleText: TextView
    /** Read when the first page asks for something, off the main thread. */
    private val blocked by lazy { assets.open("blocked_hosts.txt").bufferedReader().readLines().filter { it.isNotBlank() }.toHashSet() }
    /** False while a site is open for which the person allowed ads. */
    @Volatile private var blocking = true
    private lateinit var zoom: Pill
    private lateinit var zoomLabel: TextView
    private lateinit var ads: Pill
    private lateinit var adsLabel: TextView
    private lateinit var last: Pill
    private lateinit var lastLabel: TextView
    private var typed: String? = null // The address being typed, or null.
    private var failed = false
    private var fullscreen: View? = null
    private var leaveFullscreen: WebChromeClient.CustomViewCallback? = null

    private var px = 0f
    private var py = 0f
    private val held = LinkedHashSet<Int>()
    private var heldSince = 0L
    private var lastFrame = 0L
    private var lastHover = 0L
    private var pressedOk = false
    private var inField = false
    /** Only after a click, because many pages focus a field by themselves when they open. */
    private val offerKeyboard = Runnable { if (mode == Mode.PAGE && inField && fullscreen == null && typed == null) showKeyboard() }

    /** WebView without the system keyboard, which cannot be used with a remote. */
    private class PageView(context: Context) : WebView(context) {
        var onField: (Boolean) -> Unit = {}
        override fun onCreateInputConnection(info: EditorInfo): InputConnection? {
            val editing = super.onCreateInputConnection(info) != null
            post { onField(editing) }
            return null
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        web = PageView(this).apply { visibility = View.INVISIBLE }
        stage.addView(web, FrameLayout.LayoutParams(FILL, FILL))
        setUpWeb()

        trouble = GlassView(this).apply { visibility = View.GONE }
        troubleText = text(this, "", 34).apply { setLineSpacing(0f, 1.25f); gravity = Gravity.CENTER_VERTICAL }
        trouble.put(troubleText, 56, 0, 788, FILL)
        stage.put(trouble, 190, 220, 900, 280)

        tiles = FrameLayout(this).apply { clipChildren = false }
        stage.addView(tiles, FrameLayout.LayoutParams(FILL, FILL))
        pointer = icon(this, R.drawable.pointer).apply { visibility = View.GONE }
        stage.put(pointer, 0, 0, 44, 44)
        pointer.elevation = Ui.pxf(20f)
        buildBar()
        keyboard = KeyboardView(this).apply {
            visibility = View.GONE
            onText = ::typeText; onDelete = ::deleteText; onEnter = ::enter
        }
        stage.put(keyboard, 190, 340, 900, 350)
        px = Ui.width / 2f; py = Ui.height / 2f
        showStart()
        Browsing.opened(this, id)
        intent.getStringExtra("open")?.let { intent.removeExtra("open"); openAddress(it) }
    }

    private fun buildBar() {
        bar = GlassView(this)
        val line = LinearLayout(this).apply { val p = Ui.px(8); setPadding(p, p, p, p) }
        field = Pill(this, 32).apply {
            setPadding(Ui.px(32), 0, Ui.px(24), 0)
            address = label("", 30, WHITE, INK, 400); addView(address, LinearLayout.LayoutParams(0, WRAP, 1f))
            setOnClickListener { startTyping() }
        }
        fun button(name: String, action: () -> Unit): Pair<Pill, TextView> { val l: TextView; return Pill(this, 32).apply { setPadding(Ui.px(26), 0, Ui.px(26), 0); l = label(name, 26); addView(l); setOnClickListener { action() } } to l }
        button("Save", ::toggleSaved).let { save = it.first; saveLabel = it.second }
        button("Zoom 100%", ::changeZoom).let { zoom = it.first; zoomLabel = it.second }
        button("Ads blocked", ::toggleAds).let { ads = it.first; adsLabel = it.second }
        button("", { sites().getString("last", null)?.let(::go) }).let { last = it.first; lastLabel = it.second }
        lastLabel.apply { maxLines = 1; maxWidth = Ui.px(480); ellipsize = android.text.TextUtils.TruncateAt.END }
        line.addView(field, LinearLayout.LayoutParams(0, FILL, 1f))
        for (v in listOf(zoom, ads, save, last)) line.addView(v, LinearLayout.LayoutParams(WRAP, FILL))
        bar.addView(line, FrameLayout.LayoutParams(FILL, FILL))
        progress = View(this).apply { background = rounded(WHITE, 2); pivotX = 0f; scaleX = 0f }
        bar.put(progress, 40, 74, FILL, 3)
        stage.put(bar, 48, 36, FILL, 80)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setUpWeb() {
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            setGeolocationEnabled(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            useWideViewPort = true
            loadWithOverviewMode = true
            textZoom = 125 // Read from a sofa.
            // Ask for the full site: phone layouts look wrong across a wall.
            val version = Regex("Chrome/([\\d.]+)").find(userAgentString)?.groupValues?.get(1) ?: "130.0.0.0"
            userAgentString = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$version Safari/537.36"
            @Suppress("DEPRECATION")
            forceDark = WebSettings.FORCE_DARK_ON
        }
        web.setBackgroundColor(0xFF121317.toInt())
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, false)
        web.onField = { editing -> inField = editing; if (mode == Mode.PAGE && typed == null && !editing) hideKeyboard() }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                // Pages may not open other apps on their own.
                return r.url.scheme?.lowercase() !in setOf("http", "https")
            }
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? =
                if (r.isForMainFrame) { blocking = blocks(r.url.toString()); null }
                else if (blocking && Web.blocked(r.url.host, blocked)) WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), "".byteInputStream()) else null
            override fun onPageStarted(v: WebView, url: String, icon: Bitmap?) {
                if (mode != Mode.PAGE) return
                blocking = blocks(url)
                failed = false; trouble.visibility = View.GONE; hideKeyboard()
                if (typed == null) { address.text = pretty(url); bar.visibility = View.VISIBLE }
            }
            override fun onPageCommitVisible(v: WebView, url: String) { if (mode == Mode.PAGE) applyZoom(url) }
            override fun onPageFinished(v: WebView, url: String) {
                if (mode != Mode.PAGE || failed) return
                applyZoom(url); remember()
                web.alpha = 1f
                progress.scaleX = 0f
                if (typed == null && !bar.hasFocus()) bar.visibility = View.GONE
                // Page history must not lead back into a site opened before going to bookmarks.
                if (clearHistory) { clearHistory = false; web.clearHistory() }
            }
            override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) {
                if (!r.isForMainFrame || mode != Mode.PAGE) return
                failed = true; web.alpha = 0f; progress.scaleX = 0f
                val site = r.url.host ?: "This page"
                troubleText.text = when (e.errorCode) {
                    ERROR_HOST_LOOKUP -> "$site was not found. Check the address and the projector's Wi-Fi."
                    ERROR_FAILED_SSL_HANDSHAKE -> "$site does not have a safe connection, so it was not opened."
                    ERROR_TIMEOUT -> "$site took too long to answer. Press Back and try again."
                    else -> "$site could not be opened. Check the projector's Wi-Fi and try again."
                }
                trouble.visibility = View.VISIBLE
            }
            override fun onRenderProcessGone(v: WebView, d: android.webkit.RenderProcessGoneDetail): Boolean {
                // Low memory. Start again instead of crashing.
                (v.parent as? ViewGroup)?.removeView(v); v.destroy(); recreate(); return true
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(v: WebView, p: Int) { if (mode == Mode.PAGE) { progress.scaleX = if (p == 100) 0f else p / 100f; if (p > 40 && !failed) web.alpha = 1f } }
            override fun onShowCustomView(v: View, c: CustomViewCallback) {
                fullscreen = v; leaveFullscreen = c
                stage.addView(v, FrameLayout.LayoutParams(FILL, FILL)); v.setBackgroundColor(0xFF000000.toInt()); v.elevation = Ui.pxf(16f)
                bar.visibility = View.GONE; pointer.visibility = View.GONE
                window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            override fun onHideCustomView() {
                fullscreen?.let { stage.removeView(it) }; fullscreen = null; leaveFullscreen = null
                pointer.visibility = View.VISIBLE
                window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    // Start screen

    private fun showStart() {
        remember()
        mode = Mode.START; pointing = false
        typed = null; hideKeyboard(); held.clear()
        web.stopLoading(); web.visibility = View.INVISIBLE; web.onPause()
        web.loadUrl("about:blank")
        trouble.visibility = View.GONE; pointer.visibility = View.GONE; for (v in listOf(save, zoom, ads)) v.visibility = View.GONE
        lastLabel.text = "Reopen ${sites().getString("lastName", "")}"
        last.visibility = if (sites().contains("last")) View.VISIBLE else View.GONE
        bar.visibility = View.VISIBLE; tiles.visibility = View.VISIBLE; progress.scaleX = 0f
        address.text = HINT
        tiles.removeAllViews()
        bookmarks().forEachIndexed { i, (name, url) ->
            val g = GlassView(this, 34, 1.05f).apply {
                isFocusable = true; isClickable = true; contentDescription = name
                put(IconView(context, null, name.take(1).uppercase(), 76).apply { alpha = 1f }, 28, 28, 76, 76)
                put(text(context, name, 28, 600).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, 28, 180, 222, WRAP)
                setOnClickListener { go(url) }
            }
            tiles.put(g, 48 + (i % 4) * 302, 144 + (i / 4) * 268, 278, 244)
        }
        (tiles.getChildAt(0) ?: field).requestFocus()
    }

    private var clearHistory = false

    private fun go(url: String) {
        mode = Mode.PAGE; pointing = true; typed = null; failed = false; clearHistory = true
        hideKeyboard()
        trouble.visibility = View.GONE; for (v in listOf(save, zoom, ads)) v.visibility = View.VISIBLE
        last.visibility = View.GONE; showChoices(url); pointer.visibility = View.VISIBLE
        bar.visibility = View.VISIBLE; address.text = pretty(url)
        // Transparent, not INVISIBLE, until the page appears: an INVISIBLE view cannot take focus.
        web.alpha = 0f; web.visibility = View.VISIBLE
        web.onResume(); web.requestFocus(); web.loadUrl(url)
        tiles.visibility = View.GONE
        place()
    }

    private fun pretty(url: String) = url.removePrefix("https://").removePrefix("www.").removeSuffix("/")

    private fun prefs() = getSharedPreferences("browser", Context.MODE_PRIVATE)
    private fun bookmarks(): List<Pair<String, String>> = prefs().getString("bookmarks", null)?.let { s ->
        JSONArray(s).let { a -> (0 until a.length()).map { a.getJSONObject(it).run { getString("name") to getString("url") } } }
    } ?: listOf("YouTube" to "https://www.youtube.com/", "DuckDuckGo" to "https://duckduckgo.com/", "Wikipedia" to "https://www.wikipedia.org/",
        "JioHotstar" to "https://www.hotstar.com/", "GitHub" to "https://github.com/", "Maps" to "https://www.google.com/maps", "News" to "https://news.google.com/")

    private fun saved(url: String) = bookmarks().any { it.second == url }

    private fun toggleSaved() {
        val url = web.url ?: return
        val now = bookmarks()
        val next = when {
            saved(url) -> now.filter { it.second != url }
            now.size >= 8 -> return say("Bookmarks are full. Open one and remove it first.")
            else -> now + ((web.title?.takeIf { it.isNotBlank() } ?: pretty(url)) to url)
        }
        prefs().edit().putString("bookmarks", JSONArray(next.map { JSONObject().put("name", it.first).put("url", it.second) }).toString()).apply()
        saveLabel.text = if (saved(url)) "Remove" else "Save"
        say(if (saved(url)) "Saved to bookmarks" else "Removed from bookmarks")
    }

    private fun showBar() {
        web.url?.let { showChoices(it); saveLabel.text = if (saved(it)) "Remove" else "Save"; address.text = pretty(it) }
        bar.visibility = View.VISIBLE; held.clear(); field.requestFocus()
    }

    // What is kept about sites. All of it goes when browsing data is cleared.

    private fun sites() = getSharedPreferences(Browsing.SITES, Context.MODE_PRIVATE)
    private fun zoomOf(url: String?) = sites().getInt("zoom ${Web.site(url)}", 100)
    private fun blocks(url: String?) = !sites().getBoolean("ads ${Web.site(url)}", false)

    private fun showChoices(url: String) { zoomLabel.text = "Zoom ${zoomOf(url)}%"; adsLabel.text = if (blocks(url)) "Ads blocked" else "Ads allowed" }

    private fun changeZoom() {
        val url = web.url ?: return; val key = "zoom ${Web.site(url) ?: return}"
        val next = Web.nextZoom(zoomOf(url))
        sites().edit().apply { if (next == 100) remove(key) else putInt(key, next) }.apply()
        showChoices(url); applyZoom(url, true)
    }
    /** Text wraps again at the new size, but sites laid out for wide screens can still be cut off on the right. */
    private fun applyZoom(url: String, changed: Boolean = false) {
        val z = zoomOf(url)
        if (changed || z != 100) web.evaluateJavascript("document.documentElement.style.zoom='${if (z == 100) "" else "$z%"}'", null)
    }

    private fun toggleAds() {
        val url = web.url ?: return; val site = Web.site(url) ?: return
        val allow = blocks(url)
        sites().edit().apply { if (allow) putBoolean("ads $site", true) else remove("ads $site") }.apply()
        blocking = !allow; showChoices(url); web.reload()
        say(if (allow) "Ads are allowed on $site" else "Ads are blocked on $site")
    }

    /** Home closes the browser, so the page is kept for the start screen. */
    private fun remember() {
        val url = web.url ?: return
        if (mode != Mode.PAGE || failed || Web.site(url) == null || Browsing.forgets(this)) return
        sites().edit().putString("last", url).putString("lastName", web.title?.takeIf { it.isNotBlank() } ?: pretty(url)).apply()
    }

    // Typing

    private fun startTyping() { typed = ""; drawTyped(); showKeyboard() }
    private fun drawTyped() { address.text = "${typed}|" }
    private fun showKeyboard() { if (keyboard.visibility != View.VISIBLE) { keyboard.reset()
            // Keep the field being typed into in view.
            (keyboard.layoutParams as FrameLayout.LayoutParams).topMargin = Ui.px(if (typed == null && py > Ui.height * .45f) 20 else 340)
            keyboard.requestLayout(); keyboard.visibility = View.VISIBLE; held.clear() } }
    private fun hideKeyboard() { if (::keyboard.isInitialized) keyboard.visibility = View.GONE }

    private fun typeText(s: String) {
        val t = typed
        if (t != null) { typed = t + s; drawTyped(); return }
        val events = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(s.toCharArray())
        // Accents and other scripts have no key.
        if (events == null) web.evaluateJavascript("document.execCommand('insertText',false,${JSONObject.quote(s)})", null)
        else events.forEach { web.dispatchKeyEvent(it) }
    }

    private fun send(code: Int) { web.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code)); web.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code)) }
    private fun deleteText() { val t = typed; if (t != null) { typed = t.dropLast(1); drawTyped() } else send(KeyEvent.KEYCODE_DEL) }

    private fun enter() {
        val t = typed
        if (t == null) { send(KeyEvent.KEYCODE_ENTER); hideKeyboard(); return }
        val url = Web.address(t)
        if (url == null) stopTyping() else go(url)
    }

    private fun stopTyping() {
        typed = null; hideKeyboard()
        address.text = if (mode == Mode.PAGE) pretty(web.url ?: "") else HINT
        field.requestFocus()
    }

    // Phone

    override val typing get() = typed != null || (mode == Mode.PAGE && inField && fullscreen == null)

    override fun openAddress(text: String) { Web.address(text)?.let(::go) }

    override fun fromPhone(what: String, rest: String) {
        fun number(i: Int) = rest.split(' ').getOrNull(i)?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(-2000f, 2000f) ?: 0f
        if (mode != Mode.PAGE && typed == null) return
        when (what) {
            "type" -> typeText(rest)
            "enter" -> enter()
            "del" -> deleteText()
            "bar" -> if (fullscreen == null && typed == null) showBar()
        }
        if (typed != null || mode != Mode.PAGE) return
        when (what) {
            "move" -> { px = (px + Ui.pxf(number(0))).coerceIn(0f, Ui.width - Ui.pxf(24f)); py = (py + Ui.pxf(number(1))).coerceIn(0f, Ui.height - Ui.pxf(30f)); place(); mouse(MotionEvent.ACTION_HOVER_MOVE, 0f) }
            "scroll" -> mouse(MotionEvent.ACTION_SCROLL, number(0) / 24f)
            // The phone has its own keyboard, so the one on the wall is not offered.
            "click" -> { if (bar.hasFocus()) leaveBar(); hideKeyboard(); touch(MotionEvent.ACTION_DOWN); touch(MotionEvent.ACTION_UP) }
        }
    }

    // Remote

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val down = e.action == KeyEvent.ACTION_DOWN
        val code = e.keyCode
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) { if (!down && !e.isCanceled) back(); return true }
        if (keyboard.visibility == View.VISIBLE) {
            // A real keyboard types letters directly; its Enter submits.
            if (e.device?.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC && (e.unicodeChar > 31 || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_DEL)) {
                if (down) when (code) { KeyEvent.KEYCODE_ENTER -> enter(); KeyEvent.KEYCODE_DEL -> deleteText(); else -> typeText(String(Character.toChars(e.unicodeChar))) }
                return true
            }
            if (isRemote(code)) { if (down) keyboard.press(code); return true }
            return super.dispatchKeyEvent(e)
        }
        if (mode == Mode.PAGE && !bar.hasFocus() && (isRemote(code) || code == KeyEvent.KEYCODE_MENU)) { point(code, down, e.repeatCount); return true }
        if (mode == Mode.PAGE && bar.hasFocus() && code == KeyEvent.KEYCODE_DPAD_DOWN) { if (down) leaveBar(); return true }
        return super.dispatchKeyEvent(e)
    }

    private fun leaveBar() { web.requestFocus(); if (!failed) bar.visibility = View.GONE }

    private fun isRemote(c: Int) = c in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_CENTER || c == KeyEvent.KEYCODE_ENTER || c == KeyEvent.KEYCODE_NUMPAD_ENTER

    private fun back() {
        when {
            keyboard.visibility == View.VISIBLE -> if (typed != null) stopTyping() else hideKeyboard()
            fullscreen != null -> leaveFullscreen?.onCustomViewHidden()
            mode == Mode.START -> finish()
            bar.hasFocus() -> leaveBar()
            !failed && web.canGoBack() -> web.goBack()
            else -> showStart()
        }
    }

    private fun target(): View = fullscreen ?: web

    private fun point(code: Int, down: Boolean, repeat: Int) {
        when (code) {
            KeyEvent.KEYCODE_MENU -> if (!down && fullscreen == null) showBar()
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                if (down && repeat == 0) { pressedOk = true; touch(MotionEvent.ACTION_DOWN) }
                if (!down && pressedOk) { pressedOk = false; touch(MotionEvent.ACTION_UP); stage.removeCallbacks(offerKeyboard); stage.postDelayed(offerKeyboard, 300) }
            }
            else -> {
                if (down && repeat == 0) {
                    // A fresh press against the top of a page that cannot scroll further brings the address bar.
                    if (code == KeyEvent.KEYCODE_DPAD_UP && py <= 0f && fullscreen == null && !web.canScrollVertically(-1)) return showBar()
                    if (held.isEmpty()) { heldSince = SystemClock.uptimeMillis(); lastFrame = 0; Choreographer.getInstance().postFrameCallback(::frame) }
                    held.add(code)
                    nudge(code, Ui.pxf(14f)) // A quick tap may end before the first frame.
                } else if (!down) held.remove(code)
            }
        }
    }

    private var touchDownAt = 0L
    private fun touch(action: Int) {
        val now = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) touchDownAt = now
        val e = MotionEvent.obtain(touchDownAt, now, action, px, py, 0)
        e.source = InputDevice.SOURCE_TOUCHSCREEN
        target().dispatchTouchEvent(e); e.recycle()
    }

    /** Moves smoothly while a direction is held, faster the longer it is held. */
    private fun frame(nanos: Long) {
        if (held.isEmpty() || isDestroyed || mode != Mode.PAGE) return
        val dt = if (lastFrame == 0L) .016f else ((nanos - lastFrame) / 1e9f).coerceAtMost(.05f)
        lastFrame = nanos
        val age = SystemClock.uptimeMillis() - heldSince
        val step = Ui.pxf((260f + age * .9f).coerceAtMost(1100f)) * dt
        for (k in held.toList()) nudge(k, step)
        val now = SystemClock.uptimeMillis()
        if (now - lastHover > 120) { lastHover = now; mouse(MotionEvent.ACTION_HOVER_MOVE, 0f) }
        Choreographer.getInstance().postFrameCallback(::frame)
    }

    private fun nudge(code: Int, step: Float) {
        val dx = when (code) { KeyEvent.KEYCODE_DPAD_LEFT -> -step; KeyEvent.KEYCODE_DPAD_RIGHT -> step; else -> 0f }
        val dy = when (code) { KeyEvent.KEYCODE_DPAD_UP -> -step; KeyEvent.KEYCODE_DPAD_DOWN -> step; else -> 0f }
        val bottom = Ui.height - Ui.pxf(30f)
        if (py + dy < 0 || py + dy > bottom) mouse(MotionEvent.ACTION_SCROLL, -dy / Ui.pxf(64f))
        px = (px + dx).coerceIn(0f, Ui.width - Ui.pxf(24f)); py = (py + dy).coerceIn(0f, bottom)
        place()
    }

    private fun place() { pointer.translationX = px - Ui.pxf(7f); pointer.translationY = py - Ui.pxf(3.6f) }

    private fun mouse(action: Int, scroll: Float) {
        val now = SystemClock.uptimeMillis()
        val p = arrayOf(MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_MOUSE })
        val c = arrayOf(MotionEvent.PointerCoords().apply { x = px; y = py; setAxisValue(MotionEvent.AXIS_VSCROLL, scroll) })
        val e = MotionEvent.obtain(now, now, action, 1, p, c, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0)
        target().dispatchGenericMotionEvent(e); e.recycle()
    }

    override fun onPause() { held.clear(); super.onPause() }
    override fun onStop() { remember(); web.onPause(); CookieManager.getInstance().flush(); super.onStop() }
    override fun onStart() { super.onStart(); if (mode == Mode.PAGE) web.onResume() }
    override fun onDestroy() { (web.parent as? ViewGroup)?.removeView(web); web.destroy(); super.onDestroy(); if (isFinishing) Browsing.closed(this, id) }
    private val id = "${android.os.Process.myPid()} ${System.identityHashCode(this)}"

    private companion object { const val HINT = "Search or type an address" }
}
