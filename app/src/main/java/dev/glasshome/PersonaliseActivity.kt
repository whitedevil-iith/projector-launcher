package dev.glasshome

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DAY = DateTimeFormatter.ofPattern("d MMMM", java.util.Locale.UK)
private val DAY_YEAR = DateTimeFormatter.ofPattern("d MMMM yyyy", java.util.Locale.UK)
private fun Birthday.date(): String = LocalDate.of(2024, month, day).format(DAY)

/** Settings, Personalise: festival themes, birthdays, greeting and night dimming. */
class PersonaliseActivity : PaneActivity() {
    private var at = 0

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        when (intent.getStringExtra("page")) {
            "festivals" -> festivals()
            "birthdays" -> birthdays()
            "birthday" -> birthday(intent.getIntExtra("index", -1))
            else -> top()
        }
        at = state?.getInt("at") ?: intent.getIntExtra("at", 0)
        (rows.getChildAt(at.coerceIn(0, maxOf(0, rows.childCount - 1))))?.requestFocus()
    }

    // Names and dates may have changed on the screen that was just closed.
    override fun onRestart() { super.onRestart(); recreate() }
    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putInt("at", rows.indexOfChild(rows.focusedChild).coerceAtLeast(0)) }

    private fun page(name: String, index: Int = -1) = Intent(this, PersonaliseActivity::class.java).putExtra("page", name).putExtra("index", index)
    private fun link(name: String, about: String, side: String = "", action: () -> Unit) = row(name, select = { explain(about) }, action = action).apply {
        addView(label(name, 30), LinearLayout.LayoutParams(0, WRAP, 1f))
        if (side.isNotEmpty()) addView(label(side, 24, SOFT, DIM_INK, 400))
    }

    private fun toggle(name: String, key: String, about: () -> String, extra: () -> Unit = {}) {
        fun state() = if (Personal.isOn(this, key)) "On" else "Off"
        fun hint() { explain("${about()}\n\nPress OK to turn ${if (Personal.isOn(this, key)) "off" else "on"}."); extra() }
        lateinit var mark: android.widget.TextView
        row(name, select = ::hint) { Personal.set(this, key, !Personal.isOn(this, key)); mark.text = state(); hint() }.apply {
            addView(label(name, 30), LinearLayout.LayoutParams(0, WRAP, 1f)); mark = label(state(), 26, SOFT, DIM_INK, 400); addView(mark)
        }
    }

    private fun top() {
        panes("Personalise")
        link("Birthdays", "Add names and dates. On the day, home shows a cake, balloons and the person's name.") { startActivity(page("birthdays")) }
        link("Festival themes", "Characters and a short animation on home around each festival. Choose which ones you want.") { startActivity(page("festivals")) }
        toggle("Greeting", Personal.GREETING, { "Shows \"Good evening\" or a festival greeting under the clock." })
        toggle("Night dimming", Personal.NIGHT, { "Makes the wallpaper darker from 8 in the evening until 6 in the morning." })
    }

    private var preview: Festival? = null

    private fun festivals() {
        panes("Festival themes")
        val today = LocalDate.now()
        for (f in Festival.values()) toggle(f.title, f.name, {
            val day = f.next(today)
            (if (f == Festival.BIRTHDAY) "On the birthdays you added." else if (day == null) "No date known yet. A later update adds it." else "Next: ${day.format(DAY_YEAR)}.") + "\n\nPress Right to see it on home."
        }) {
            preview = f
            val a = CharacterView(this, f, true); val b = CharacterView(this, f, false)
            detail.put(a, 60, 372, 210, 210); detail.put(b, 330, 402, 180, 180); a.greet(); b.greet()
        }
    }

    private fun birthdays() {
        panes("Birthdays")
        val all = Personal.birthdays(this)
        link("Add birthday", if (all.isEmpty()) "Type a name, then choose the date.\n\nNames stay on this projector." else "Type a name, then choose the date.") {
            if (all.size >= Personal.MAX) say("The list is full. Remove a birthday first.") else startActivity(BirthdayActivity.of(this, -1, ""))
        }
        all.forEachIndexed { i, b -> link(b.name, "${b.name}'s birthday is on ${b.date()}.\n\nPress OK to change or remove it.", b.date()) { startActivity(page("birthday", i)) } }
    }

    private fun birthday(i: Int) {
        val b = Personal.birthdays(this).getOrNull(i)
        if (b == null) { panes("Birthdays"); finish(); return }
        panes(b.name)
        link("Name", "Now: ${b.name}") { startActivity(BirthdayActivity.of(this, i, "name")) }
        link("Date", "Now: ${b.date()}") { startActivity(BirthdayActivity.of(this, i, "date")) }
        link("Show on home", "See how home looks on ${b.name}'s birthday.") { show(Festival.BIRTHDAY, b.name) }
        var sure = false
        row("Remove", select = { sure = false; explain("Remove ${b.name}'s birthday.") }) {
            if (!sure) { sure = true; explain("Press OK again to remove ${b.name}'s birthday.") }
            else { 
                Personal.setBirthdays(this, Personal.birthdays(this) - b)
                // After a preview the list is no longer underneath.
                if (intent.getBooleanExtra("alone", false)) startActivity(page("birthdays"))
                finish()
            }
        }.apply { addView(label("Remove", 30)) }
    }

    private fun show(f: Festival, name: String) {
        HomeActivity.preview = f to name
        HomeActivity.previewFrom = Intent(intent).putExtra("at", rows.indexOfChild(rows.focusedChild)).putExtra("alone", true)
        startActivity(Intent(this, HomeActivity::class.java))
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val f = preview
        if (f == null || e.keyCode != KeyEvent.KEYCODE_DPAD_RIGHT) return super.dispatchKeyEvent(e)
        if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) show(f, Personal.birthdays(this).firstOrNull()?.name ?: "")
        return true
    }
}

/** Types a name and picks a date, both with the remote. */
class BirthdayActivity : GlassActivity() {
    private var index = -1
    private var only = ""
    private var name = ""
    private var month = 1
    private var day = 1
    private var picking = false
    private var column = 0
    private var fresh = false // A press that began on the previous step must not act on this one.
    private lateinit var panel: GlassView
    private var keyboard: KeyboardView? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        index = intent.getIntExtra("index", -1); only = intent.getStringExtra("only").orEmpty()
        val old = Personal.birthdays(this).getOrNull(index)
        val today = LocalDate.now()
        name = old?.name ?: ""; month = old?.month ?: today.monthValue; day = old?.day ?: today.dayOfMonth
        picking = only == "date"
        state?.let { name = it.getString("name", name); month = it.getInt("month"); day = it.getInt("day"); picking = it.getBoolean("picking") }
        stage.isFocusableInTouchMode = true; stage.requestFocus()
        draw()
    }
    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putString("name", name); out.putInt("month", month); out.putInt("day", day); out.putBoolean("picking", picking) }

    private lateinit var field: android.widget.TextView

    private fun draw() {
        stage.removeAllViews()
        panel = GlassView(this)
        if (!picking) {
            stage.put(panel, 190, 40, 900, 270)
            panel.put(text(this, "Whose birthday is it?", 44, 650), 48, 40, WRAP, WRAP)
            field = text(this, "", 40, 500).apply { maxLines = 1; gravity = Gravity.CENTER_VERTICAL; background = rounded(CHIP, 24); setPadding(Ui.px(28), 0, Ui.px(28), 0); ellipsize = android.text.TextUtils.TruncateAt.START }
            panel.put(field, 48, 118, 804, 84)
            panel.put(text(this, "Choose Next when the name is done.", 24, 400, SOFT), 48, 218, WRAP, WRAP)
            keyboard = KeyboardView(this).apply { names = true; reset(name.isEmpty()); onText = { type(it) }; onDelete = { name = name.dropLast(1); drawName() }; onEnter = { next() } }
            stage.put(keyboard!!, 190, 336, 900, 350)
            drawName()
        } else {
            keyboard = null
            stage.put(panel, 190, 90, 900, 540)
            panel.put(text(this, "When is $name's birthday?", 44, 650).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, 48, 40, 804, WRAP)
            val shown = LocalDate.of(2024, month, day)
            wheel(110, 240, "$day", column == 0); wheel(390, 400, shown.format(DateTimeFormatter.ofPattern("MMMM", java.util.Locale.UK)), column == 1)
            panel.put(text(this, "Up and Down change it, Left and Right switch between day and month.\nPress OK to save.", 26, 400, SOFT).apply { setLineSpacing(0f, 1.3f); gravity = Gravity.CENTER }, 0, 436, FILL, WRAP)
        }
    }

    private fun wheel(x: Int, w: Int, value: String, on: Boolean) {
        val tone = if (on) WHITE else 0x66FFFFFF
        fun arrow(y: Int, turn: Float) = panel.put(icon(this, R.drawable.ic_down).apply { rotation = turn; alpha = if (on) 1f else .3f }, x + w / 2 - 20, y, 40, 40)
        arrow(134, 180f)
        panel.put(text(this, value, 64, 650, if (on) INK else tone).apply { gravity = Gravity.CENTER; background = rounded(if (on) WHITE else CHIP, 28); fontFeatureSettings = "tnum" }, x, 188, w, 130)
        arrow(332, 0f)
    }

    private fun type(s: String) {
        if (s == " " && (name.isEmpty() || name.endsWith(" "))) return
        if (name.length + s.length > 24) return say("The name is too long.")
        name += s; drawName()
    }
    private fun drawName() { field.text = "$name|" }

    private fun next() {
        name = name.trim()
        if (name.isEmpty()) { drawName(); return say("Type a name first.") }
        if (only == "name") save() else { picking = true; fresh = true; draw() }
    }

    private fun save() {
        val all = Personal.birthdays(this).toMutableList(); val b = Birthday(name, month, day)
        if (index in all.indices) all[index] = b else all.add(b)
        Personal.setBirthdays(this, all)
        finish()
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val down = e.action == KeyEvent.ACTION_DOWN; val code = e.keyCode
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) {
            if (!down && !e.isCanceled) { if (picking && only.isEmpty()) { picking = false; draw() } else finish() }
            return true
        }
        val ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER
        val k = keyboard
        if (k != null) {
            if (e.device?.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC && (e.unicodeChar > 31 || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_DEL)) {
                if (down) when (code) { KeyEvent.KEYCODE_ENTER -> if (e.repeatCount == 0) next(); KeyEvent.KEYCODE_DEL -> { name = name.dropLast(1); drawName() }; else -> type(String(Character.toChars(e.unicodeChar))) }
                return true
            }
            return if (down && !(ok && e.repeatCount > 0) && k.press(code)) true else super.dispatchKeyEvent(e)
        }
        if (ok) { if (down && e.repeatCount == 0) fresh = false; if (!down && !fresh) save(); return true }
        val step = when (code) { KeyEvent.KEYCODE_DPAD_UP -> -1; KeyEvent.KEYCODE_DPAD_DOWN -> 1; else -> 0 }
        if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) { if (down) { column = if (code == KeyEvent.KEYCODE_DPAD_LEFT) 0 else 1; draw() }; return true }
        if (step == 0) return super.dispatchKeyEvent(e)
        if (down) {
            if (column == 0) day = (day - 1 + step).mod(Festival.longest(month)) + 1
            else { month = (month - 1 + step).mod(12) + 1; day = minOf(day, Festival.longest(month)) }
            draw()
        }
        return true
    }

    companion object { fun of(c: Context, index: Int, only: String) = Intent(c, BirthdayActivity::class.java).putExtra("index", index).putExtra("only", only) }
}
