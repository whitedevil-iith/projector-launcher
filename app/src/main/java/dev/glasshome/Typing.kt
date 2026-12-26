package dev.glasshome

import android.os.Bundle
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.widget.TextView

/** A screen that asks for a line of text: with the remote, a real keyboard, or a paired phone. */
abstract class TypingActivity : GlassActivity() {
    private var keyboard: KeyboardView? = null
    private lateinit var field: TextView
    private var text = ""
    private var limit = 24
    private var hidden = false
    private var names = false
    private var done: (String) -> Unit = {}
    override val typing get() = keyboard != null

    override fun onCreate(state: Bundle?) { super.onCreate(state); stage.isFocusableInTouchMode = true; stage.requestFocus() }

    protected fun ask(title: String, hint: String, start: String = "", limit: Int = 24, names: Boolean = false, digits: Boolean = false, hidden: Boolean = false, done: (String) -> Unit) {
        stage.removeAllViews()
        text = start; this.limit = limit; this.hidden = hidden; this.names = names; this.done = done
        val panel = GlassView(this)
        stage.put(panel, 190, 40, 900, 270)
        panel.put(text(this, title, 44, 650).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, 48, 40, 804, WRAP)
        field = text(this, "", 40, 500).apply { maxLines = 1; gravity = Gravity.CENTER_VERTICAL; background = rounded(CHIP, 24); setPadding(Ui.px(28), 0, Ui.px(28), 0); ellipsize = android.text.TextUtils.TruncateAt.START }
        panel.put(field, 48, 118, 804, 84)
        panel.put(text(this, hint, 24, 400, SOFT).apply { maxLines = 1 }, 48, 218, WRAP, WRAP)
        val k = KeyboardView(this)
        if (hidden) k.onReveal = { this.hidden = !it; drawText() }
        k.plain = true; k.names = names; k.reset(names && start.isEmpty(), if (digits) 0 else 1)
        k.onText = ::type; k.onDelete = ::delete; k.onEnter = ::enter
        stage.put(k, 190, 336, 900, 350)
        keyboard = k
        drawText()
    }

    protected fun stopAsking() { keyboard = null; stage.removeAllViews() }

    private fun drawText() { field.text = (if (hidden) "•".repeat(text.length) else text) + "|" }
    private fun type(s: String) {
        if (names && s == " " && (text.isEmpty() || text.endsWith(" "))) return
        if (text.length + s.length > limit) return say("That is too long.")
        text += s; drawText()
    }
    private fun delete() { text = text.dropLast(1); drawText() }
    private fun enter() { if (names) text = text.trim(); drawText(); done(text) }

    override fun fromPhone(what: String, rest: String) {
        if (keyboard != null) when (what) { "type" -> type(rest); "del" -> delete(); "enter" -> enter() }
    }

    /** Back on the text step. */
    protected open fun back() = finish()

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val down = e.action == KeyEvent.ACTION_DOWN; val code = e.keyCode
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) { if (!down && !e.isCanceled) back(); return true }
        val k = keyboard ?: return super.dispatchKeyEvent(e)
        if (e.device?.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC && (e.unicodeChar > 31 || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_DEL)) {
            if (down) when (code) { KeyEvent.KEYCODE_ENTER -> if (e.repeatCount == 0) enter(); KeyEvent.KEYCODE_DEL -> delete(); else -> type(String(Character.toChars(e.unicodeChar))) }
            return true
        }
        val ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER
        return if (down && !(ok && e.repeatCount > 0) && k.press(code)) true else super.dispatchKeyEvent(e)
    }
}

/** Name and password for the guest card on the sharing screen. */
class WifiActivity : TypingActivity() {
    override fun onCreate(state: Bundle?) { super.onCreate(state); askName() }

    private fun askName() {
        second = false
        ask("Name of your Wi-Fi", "Exactly as phones show it, then choose Next.", Personal.prefs(this).getString("wifi", "")!!, 32) { name ->
            if (name.isBlank()) say("Type the name first.") else askPassword(name)
        }
    }
    private var second = false
    private fun askPassword(name: String) {
        second = true
        ask("Password for $name", "Choose Show to see it on the wall. Leave empty if there is none.", "", 63, hidden = true) { password ->
            when {
                password.isNotEmpty() && password.length < 8 -> say("Wi-Fi passwords have at least 8 characters.")
                Qr.wifi(name, password).toByteArray().size > Qr.MAX -> say("This name and password are too long for a code.")
                else -> { Personal.prefs(this).edit().putString("wifi", name).putString("wifiPassword", password).apply(); finish() }
            }
        }
    }
    override fun back() { if (second) askName() else finish() }
}

/** Sets or checks the four digits that end kids mode. */
class PinActivity : TypingActivity() {
    override val allowedForKids = true

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (Kids.on(this)) check()
        else ask("Choose a PIN", "Four digits. You need them to leave kids mode.", limit = 4, digits = true, hidden = true) { pin ->
            if (!pin.matches(Regex("[0-9]{4}"))) say("Type four digits.") else { Personal.prefs(this).edit().putString("pin", pin).apply(); finish() }
        }
    }

    private fun check(): Unit = ask("PIN", "Type the four digits, then choose Next.", limit = 4, digits = true, hidden = true) { pin ->
        val now = android.os.SystemClock.elapsedRealtime()
        when {
            now < until -> say("Wait ${(until - now) / 1000 + 1} seconds, then try again.")
            Kids.leave(this, pin) -> { wrong = 0; startActivity(android.content.Intent(this, HomeActivity::class.java)); finish() }
            else -> { if (++wrong % 5 == 0) until = now + 60_000; check(); say("Wrong PIN.") }
        }
    }

    private companion object { var wrong = 0; var until = 0L }
}
