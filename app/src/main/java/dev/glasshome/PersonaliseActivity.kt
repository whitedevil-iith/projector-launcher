package dev.glasshome

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.widget.LinearLayout
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DAY = DateTimeFormatter.ofPattern("d MMMM", java.util.Locale.UK)
private val DAY_YEAR = DateTimeFormatter.ofPattern("d MMMM yyyy", java.util.Locale.UK)
private fun Birthday.date(): String = LocalDate.of(2024, month, day).format(DAY)

/** Settings pages: Personalise, special days, weather, sleep timer, kids mode, connected phones and browsing data. */
class PersonaliseActivity : PaneActivity() {
    private var at = 0

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        when (intent.getStringExtra("page")) {
            "festivals" -> festivals()
            "birthdays" -> birthdays()
            "sleep" -> sleep()
            "kids" -> kids()
            "weather" -> weather()
            "phones" -> phones()
            "browsing" -> browsing()
            "kidsApps" -> kidsApps()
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
    private fun link(name: String, about: String, side: String = "", action: () -> Unit) = row(name, select = { leavePhoto(); explain(about) }, action = action).apply {
        addView(label(name, 30), LinearLayout.LayoutParams(0, WRAP, 1f))
        if (side.isNotEmpty()) addView(label(side, 24, SOFT, DIM_INK, 400))
    }

    /** The page for sending a photo runs only while its row is selected. */
    private fun leavePhoto() = stopServer()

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
        link("Special days", "Add birthdays, anniversaries and other days. On the day, home shows a cake or flowers and the name.") { startActivity(page("birthdays")) }
        link("Festival themes", "Characters and a short animation on home around each festival. Choose which ones you want.") { startActivity(page("festivals")) }
        toggle("Greeting", Personal.GREETING, { "Shows \"Good evening\", what is coming up, or a festival greeting under the clock." })
        link("Weather", "Temperature and sky beside the clock, for a town you choose.", Weather.town(this) ?: "Off") { startActivity(page("weather")) }
        toggle("Clock screensaver", Personal.SAVER, { "Shows a dim clock after three minutes without a key press on home." })
        toggle("Night dimming", Personal.NIGHT, { "Makes the wallpaper darker from 8 in the evening until 6 in the morning." })
    }

    private fun weather() {
        panes("Weather")
        val town = Weather.town(this)
        for (t in Weather.found) link(t.name, "${t.name}\n${t.area}\n\nPress OK to choose it.", t.area.substringAfterLast(", ")) { Weather.choose(this, t); say("Weather for ${t.name} is on"); recreate() }
        link(if (town == null) "Choose a town" else "Change town", (if (town == null) "Off." else "Now: $town.") +
            "\n\nThe weather comes from Open-Meteo.com. It receives the town's rough position every half hour while home is open, and this home's internet address. No account.") { startActivity(Intent(this, TownActivity::class.java)) }
        if (town == null) return
        val f = Weather.fahrenheit(this)
        link("Temperature", "Press OK for ${if (f) "Celsius" else "Fahrenheit"}.", if (f) "Fahrenheit" else "Celsius") { Weather.setFahrenheit(this, !f); recreate() }
        link("Turn off", "Removes the town and stops asking for the weather.") { Weather.choose(this, null); recreate() }
    }

    private fun phones() {
        panes("Connected phones")
        val all = Remote.phones(this)
        if (all.isEmpty()) { link("No phones", "Choose Remote on home to connect one. Phones are forgotten twelve hours after the last use.") { }; return }
        fun remove(name: String, about: String, side: String, action: () -> Unit) {
            var sure = false
            row(name, select = { sure = false; explain("$about\n\nPress OK to disconnect.") }) { if (sure) { action(); say("Disconnected"); recreate() } else { sure = true; explain("Press OK again to disconnect.") } }.apply {
                addView(label(name, 30), LinearLayout.LayoutParams(0, WRAP, 1f)); addView(label(side, 24, SOFT, DIM_INK, 400))
            }
        }
        for (p in all.reversed()) {
            val time = if (p.joined == 0L) "" else android.text.format.DateFormat.getTimeFormat(this).format(java.util.Date(p.joined))
            remove(p.name, if (time.isEmpty()) p.name else "${p.name}, connected at $time.", time) { Remote.forget(this, p) }
        }
        if (all.size > 1) remove("All phones", "All ${all.size} phones.", "") { Remote.forget(this) }
    }

    private fun browsing() {
        panes("Browsing data")
        var sure = false
        row("Clear now", select = { sure = false; explain("Signs out of all sites in the browser and removes cookies, stored pages, the last page, and zoom and ad choices. Bookmarks stay.\n\nApps such as YouTube are not affected.") }) {
            if (!sure) { sure = true; explain("Press OK again to clear everything the browser stored."); return@row }
            explain("Clearing")
            Apps.worker.execute { val ok = Browsing.clear(applicationContext); runOnUiThread { if (!isDestroyed) explain(if (ok) "Cleared." else "Something could not be removed. Try again.") } }
        }.apply { addView(label("Clear now", 30)) }
        fun state() = if (Browsing.forgets(this)) "On" else "Off"
        fun hint() = explain("Clears the same things every time the browser is closed, so nobody stays signed in.\n\nPress OK to turn ${if (Browsing.forgets(this)) "off" else "on"}.")
        lateinit var mark: android.widget.TextView
        row("Clear on closing", select = ::hint) { Browsing.setForgets(this, !Browsing.forgets(this)); mark.text = state(); hint() }.apply {
            addView(label("Clear on closing", 30), LinearLayout.LayoutParams(0, WRAP, 1f)); mark = label(state(), 26, SOFT, DIM_INK, 400); addView(mark)
        }
    }

    private fun sleep() {
        panes("Sleep timer")
        fun choose(m: Int) { SleepTimer.set(this, m); say(if (m == 0) "Sleep timer is off" else "Going dark in $m minutes"); recreate() }
        val left = SleepTimer.left(this)
        val blocked = if (android.provider.Settings.canDrawOverlays(this)) "" else "\n\nGlass Home is not allowed to show over other apps yet, so it may only pause them."
        for (m in SleepTimer.CHOICES) link("$m minutes", "After $m minutes, pauses what is playing and shows a black screen.\n\nThe lamp stays on until the projector's own sleep setting turns it off.$blocked") { choose(m) }
        link("Off", if (left > 0) "Going dark in $left minutes.\n\nPress OK to stop the timer." else "The timer is off.") { choose(0) }
    }

    private fun kids() {
        panes("Kids mode")
        val apps = Kids.apps(this).filter { Apps.intent(this, it) != null }
        val home = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == packageName
        link("Start", "Shows only the apps you chose. No browser, sharing or settings. Leaving needs the PIN.\n\nA simple barrier, not a lock." +
            if (home) "" else "\n\nThe Home button still opens the old home screen. Change that first in Settings, Home button.") {
            when {
                apps.isEmpty() -> say("Choose the apps first.")
                Kids.pin(this) == null -> say("Set a PIN first.")
                else -> { Kids.start(this); startActivity(Intent(this, KidsActivity::class.java)); finish() }
            }
        }
        link("Apps", "Choose up to ${Kids.MAX} apps.", if (apps.isEmpty()) "None" else "${apps.size}") { startActivity(page("kidsApps")) }
        link("PIN", if (Kids.pin(this) == null) "Four digits, needed to leave kids mode." else "A PIN is set. Press OK to choose a new one.", if (Kids.pin(this) == null) "Not set" else "Set") { startActivity(Intent(this, PinActivity::class.java)) }
    }

    private fun kidsApps() {
        panes("Apps for kids")
        explain("")
        Apps.worker.execute {
            val all = Apps.all(this)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                for (a in all) {
                    fun on() = a.pkg in Kids.apps(this)
                    fun hint() = explain("Press OK to ${if (on()) "remove ${a.name} from" else "add ${a.name} to"} kids mode.")
                    lateinit var mark: android.widget.TextView
                    row(a.name, select = ::hint) {
                        val now = Kids.apps(this).filter { Apps.intent(this, it) != null }
                        if (!on() && now.size >= Kids.MAX) say("That is the most kids mode can show.") else Kids.setApps(this, if (on()) now - a.pkg else now + a.pkg)
                        mark.text = if (on()) "On" else ""; hint()
                    }.apply {
                        addView(IconView(context, a.icon, a.name.take(1), 48), LinearLayout.LayoutParams(Ui.px(48), Ui.px(48)).apply { marginEnd = Ui.px(20) })
                        addView(label(a.name, 28), LinearLayout.LayoutParams(0, WRAP, 1f)); mark = label(if (on()) "On" else "", 26, SOFT, DIM_INK, 400); addView(mark)
                    }
                }
                rows.getChildAt(0)?.requestFocus()
            }
        }
    }

    private var preview: Festival? = null

    private fun festivals() {
        panes("Festival themes")
        val today = LocalDate.now()
        for (f in Festival.values()) toggle(f.title, f.name, {
            val day = f.next(today)
            (if (f.personal) "On the days you added." else if (day == null) "No date found." else "Next: ${day.format(DAY_YEAR)}.") + "\n\nPress Right to see it on home."
        }) {
            preview = f
            val a = CharacterView(this, f, true); val b = CharacterView(this, f, false)
            detail.put(a, 60, 372, 210, 210); detail.put(b, 330, 402, 180, 180); a.greet(); b.greet()
        }
    }

    private fun birthdays() {
        panes("Special days")
        val all = Personal.birthdays(this)
        for ((kind, name, about) in listOf(Triple(Festival.BIRTHDAY, "Add birthday", "Type a name, then choose the date."), Triple(Festival.ANNIVERSARY, "Add anniversary", "Type the names, then choose the date."),
            Triple(Festival.SPECIAL, "Add other day", "Anything you want to be reminded of every year, such as \"Diwali party\".")))
            link(name, if (all.isEmpty()) "$about\n\nNames stay on this projector. A paired phone can type them." else about) {
                if (all.size >= Personal.MAX) say("The list is full. Remove a day first.") else startActivity(BirthdayActivity.of(this, -1, "", kind))
            }
        all.forEachIndexed { i, b -> link(b.name, "${b.what} is on ${b.date()}.\n\nPress OK to change or remove it.", b.date()) { startActivity(page("birthday", i)) } }
    }

    private var server: java.io.Closeable? = null
    private fun stopServer() { server?.close(); server = null }
    override fun onStop() { stopServer(); super.onStop() }

    private fun birthday(i: Int) {
        val b = Personal.birthdays(this).getOrNull(i)
        if (b == null) { panes("Special days"); finish(); return }
        panes(b.name)
        link("Name", "Now: ${b.name}") { startActivity(BirthdayActivity.of(this, i, "name", b.kind)) }
        link("Date", "Now: ${b.date()}") { startActivity(BirthdayActivity.of(this, i, "date", b.kind)) }
        fun set(photo: String?) = Personal.setBirthdays(this, Personal.birthdays(this).map { if (it == b) b.copy(photo = photo) else it })
        row("Photo", select = {
            stopServer()
            server = phoneUpload(SendPage("Send a photo of ${b.name}".replace(Regex("[<>&{}]"), ""), "Use this photo", 600, 600, crop = true), if (b.photo == null) "It shows on home on the day." else "There is a photo already. Press OK to remove it, or send a new one.") { data ->
                val name = "${System.currentTimeMillis()}.jpg"
                if (Photos.save(data, Personal.photo(this, name), 400, 400, true)) { set(name); runOnUiThread { if (!isDestroyed) { say("Photo saved"); recreate() } }; Reply(200, "Done. The photo is on the projector.") }
                else Reply(415, "This file could not be used. Try another photo.")
            }
        }) { if (b.photo != null) { set(null); recreate() } else say("Open the address on your phone") }.apply {
            addView(label("Photo", 30), LinearLayout.LayoutParams(0, WRAP, 1f)); addView(label(if (b.photo == null) "None" else "Added", 24, SOFT, DIM_INK, 400))
        }
        link("Show on home", "See how home looks on the day.") { show(b.kind, b) }
        var sure = false
        row("Remove", select = { stopServer(); sure = false; explain("Remove ${b.what}.") }) {
            if (!sure) { sure = true; explain("Press OK again to remove ${b.what}.") }
            else {
                Personal.setBirthdays(this, Personal.birthdays(this) - b)
                // After a preview the list is no longer underneath.
                if (intent.getBooleanExtra("alone", false)) startActivity(page("birthdays"))
                finish()
            }
        }.apply { addView(label("Remove", 30)) }
    }

    private fun show(f: Festival, day: Birthday?) {
        HomeActivity.preview = f to day
        HomeActivity.previewFrom = Intent(intent).putExtra("at", rows.indexOfChild(rows.focusedChild)).putExtra("alone", true)
        startActivity(Intent(this, HomeActivity::class.java))
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val f = preview
        if (f == null || e.keyCode != KeyEvent.KEYCODE_DPAD_RIGHT) return super.dispatchKeyEvent(e)
        if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) show(f, Personal.birthdays(this).find { it.kind == f })
        return true
    }
}

/** Types a name and picks a date. */
class BirthdayActivity : TypingActivity() {
    private var index = -1
    private var only = ""
    private var kind = Festival.BIRTHDAY
    private var name = ""
    private var month = 1
    private var day = 1
    private var picking = false
    private var column = 0
    private var fresh = false // A press that began on the previous step must not act on this one.
    private lateinit var panel: GlassView

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        index = intent.getIntExtra("index", -1); only = intent.getStringExtra("only").orEmpty(); kind = Festival.valueOf(intent.getStringExtra("kind") ?: "BIRTHDAY")
        val old = Personal.birthdays(this).getOrNull(index)
        val today = LocalDate.now()
        name = old?.name ?: ""; month = old?.month ?: today.monthValue; day = old?.day ?: today.dayOfMonth
        picking = only == "date"
        state?.let { name = it.getString("name", name); month = it.getInt("month"); day = it.getInt("day"); picking = it.getBoolean("picking") }
        if (picking) draw() else askName()
    }
    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putString("name", name); out.putInt("month", month); out.putInt("day", day); out.putBoolean("picking", picking) }

    private fun askName() {
        picking = false
        ask(when (kind) { Festival.BIRTHDAY -> "Whose birthday is it?"; Festival.ANNIVERSARY -> "Whose anniversary is it?"; else -> "What day is it?" },
            "Choose Next when the name is done. A paired phone can type here too.", name, 30, names = true) { typed ->
            if (typed.isEmpty()) say("Type a name first.")
            else { name = typed; if (only == "name") save() else { picking = true; fresh = true; draw() } }
        }
    }

    private fun draw() {
        stopAsking()
        panel = GlassView(this)
        stage.put(panel, 190, 90, 900, 540)
        panel.put(text(this, "When is ${Birthday(name, month, day, kind).what}?", 44, 650).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, 48, 40, 804, WRAP)
        val shown = LocalDate.of(2024, month, day)
        wheel(110, 240, "$day", column == 0); wheel(390, 400, shown.format(DateTimeFormatter.ofPattern("MMMM", java.util.Locale.UK)), column == 1)
        panel.put(text(this, "Up and Down change it, Left and Right switch between day and month.\nPress OK to save.", 26, 400, SOFT).apply { setLineSpacing(0f, 1.3f); gravity = Gravity.CENTER }, 0, 436, FILL, WRAP)
    }

    private fun wheel(x: Int, w: Int, value: String, on: Boolean) {
        val tone = if (on) WHITE else 0x66FFFFFF
        fun arrow(y: Int, turn: Float) = panel.put(icon(this, R.drawable.ic_down).apply { rotation = turn; alpha = if (on) 1f else .3f }, x + w / 2 - 20, y, 40, 40)
        arrow(134, 180f)
        panel.put(text(this, value, 64, 650, if (on) INK else tone).apply { gravity = Gravity.CENTER; background = rounded(if (on) WHITE else CHIP, 28); fontFeatureSettings = "tnum" }, x, 188, w, 130)
        arrow(332, 0f)
    }

    private fun save() {
        val all = Personal.birthdays(this).toMutableList()
        if (index in all.indices) all[index] = all[index].copy(name = name, month = month, day = day) else all.add(Birthday(name, month, day, kind))
        Personal.setBirthdays(this, all)
        finish()
    }

    override fun back() { if (picking && only.isEmpty()) askName() else finish() }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val down = e.action == KeyEvent.ACTION_DOWN; val code = e.keyCode
        if (!picking || code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) return super.dispatchKeyEvent(e)
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER) { if (down && e.repeatCount == 0) fresh = false; if (!down && !fresh) save(); return true }
        if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) { if (down) { column = if (code == KeyEvent.KEYCODE_DPAD_LEFT) 0 else 1; draw() }; return true }
        val step = when (code) { KeyEvent.KEYCODE_DPAD_UP -> -1; KeyEvent.KEYCODE_DPAD_DOWN -> 1; else -> return super.dispatchKeyEvent(e) }
        if (down) {
            if (column == 0) day = (day - 1 + step).mod(Festival.longest(month)) + 1
            else { month = (month - 1 + step).mod(12) + 1; day = minOf(day, Festival.longest(month)) }
            draw()
        }
        return true
    }

    companion object { fun of(c: Context, index: Int, only: String, kind: Festival) = Intent(c, BirthdayActivity::class.java).putExtra("index", index).putExtra("only", only).putExtra("kind", kind.name) }
}
