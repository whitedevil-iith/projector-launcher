package dev.glasshome

import android.content.Context
import java.io.File
import java.time.LocalDate
import java.time.Month
import java.time.temporal.ChronoUnit

/** A yearly day the household added: a birthday, an anniversary or anything else. */
data class Birthday(val name: String, val month: Int, val day: Int, val kind: Festival = Festival.BIRTHDAY, val photo: String? = null) {
    /** 29 February is kept on the 28th in other years. */
    fun on(d: LocalDate) = d.monthValue == month && (d.dayOfMonth == day || (month == 2 && day == 29 && d.dayOfMonth == 28 && !d.isLeapYear))
    val what get() = when (kind) { Festival.BIRTHDAY -> "$name's birthday"; Festival.ANNIVERSARY -> "$name's anniversary"; else -> name }
}

/**
 * When each theme shows. Plain Kotlin, so it can be tested without a device.
 * [before] and [after] are days around the day itself; they also cover places that keep a festival a day apart.
 */
enum class Festival(val title: String, val greeting: String, private val before: Int, private val after: Int, days: (Int) -> LocalDate?) {
    BIRTHDAY("Birthdays", "Happy birthday", 0, 0, { null }),
    ANNIVERSARY("Anniversaries", "Happy anniversary", 0, 0, { null }),
    SPECIAL("Other special days", "Today", 0, 0, { null }),
    NEW_YEAR("New Year", "Happy New Year", 1, 1, { LocalDate.of(it, 1, 1) }),
    SANKRANTI("Sankranti, Pongal", "Happy Sankranti and Pongal", 1, 1, { HinduCalendar.solar(it, 9, LocalDate.of(it, 1, 14)) }),
    SHIVARATRI("Maha Shivaratri", "Happy Maha Shivaratri", 1, 1, hindu(HinduCalendar.MAGHA, 29, 24.0)),
    HOLI("Holi", "Happy Holi", 1, 1, { HinduCalendar.lunar(it, HinduCalendar.PHALGUNA, 15, 18.5)?.plusDays(1) }),
    EASTER("Easter", "Happy Easter", 2, 1, ::easter),
    UGADI("Ugadi, Gudi Padwa", "Happy Ugadi and Gudi Padwa", 1, 1, hindu(HinduCalendar.CHAITRA, 1, 6.2)),
    BAISAKHI("Baisakhi", "Happy Baisakhi", 1, 0, { HinduCalendar.solar(it, 0, LocalDate.of(it, 4, 14)) }),
    RAM_NAVAMI("Ram Navami", "Happy Ram Navami", 1, 1, hindu(HinduCalendar.CHAITRA, 9, 12.4)),
    EID_FITR("Eid al-Fitr", "Eid Mubarak", 0, 2, { islamic(it, 10, 1) }),
    EID_ADHA("Eid al-Adha", "Eid Mubarak", 0, 2, { islamic(it, 12, 10) }),
    RAKSHA_BANDHAN("Raksha Bandhan", "Happy Raksha Bandhan", 1, 0, hindu(HinduCalendar.SHRAVANA, 15, 8.5)),
    JANMASHTAMI("Janmashtami", "Happy Janmashtami", 1, 1, hindu(HinduCalendar.SHRAVANA, 23, 6.2)),
    ONAM("Onam", "Happy Onam", 1, 1, HinduCalendar::onam),
    GANESH("Ganesh Chaturthi", "Happy Ganesh Chaturthi", 1, 3, hindu(HinduCalendar.BHADRAPADA, 4, 12.4)),
    NAVRATRI("Navratri", "Happy Navratri", 0, 8, hindu(HinduCalendar.ASHWIN, 1, 6.2)),
    DUSSEHRA("Dussehra", "Happy Dussehra", 0, 1, hindu(HinduCalendar.ASHWIN, 10, 14.3)),
    DIWALI("Diwali", "Happy Diwali", 3, 1, hindu(HinduCalendar.ASHWIN, 30, 18.2)),
    HALLOWEEN("Halloween", "Happy Halloween", 2, 0, { LocalDate.of(it, 10, 31) }),
    CHRISTMAS("Christmas", "Merry Christmas", 7, 1, { LocalDate.of(it, 12, 25) });

    private val known = java.util.concurrent.ConcurrentHashMap<Int, java.util.Optional<LocalDate>>()
    private val days = { y: Int -> known.getOrPut(y) { java.util.Optional.ofNullable(days(y)) }.orElse(null) }

    /** Shown on days the household added, not on fixed dates. */
    val personal get() = ordinal <= 2

    private fun near(d: LocalDate) = (d.year..d.year + 1).mapNotNull(days)
    /** The festival day this date belongs to, or null. */
    fun dayFor(d: LocalDate): LocalDate? = near(d).find { !d.isBefore(it.minusDays(before.toLong())) && !d.isAfter(it.plusDays(after.toLong())) }

    fun next(d: LocalDate): LocalDate? = near(d).find { !it.isBefore(d) }

    companion object {
        /** The theme for a day: the household's own days first, otherwise the festival whose own day is nearest. */
        fun of(d: LocalDate, on: Set<Festival>, own: List<Birthday>): Festival? =
            values().find { k -> k.personal && k in on && own.any { it.kind == k && it.on(d) } }
                ?: on.mapNotNull { f -> f.dayFor(d)?.let { f to Math.abs(ChronoUnit.DAYS.between(it, d)) } }.minByOrNull { it.second }?.first

        /** The line under the clock. */
        fun line(d: LocalDate, hour: Int, on: Set<Festival>, own: List<Birthday>): String {
            val theme = of(d, on, own)
            if (theme != null && theme.personal) return greet(theme, own.filter { it.kind == theme && it.on(d) }.map { it.name })
            if (theme != null && !d.isBefore(theme.dayFor(d))) return "${theme.greeting}!"
            val hello = if (hour in 5..11) "Good morning" else if (hour in 12..16) "Good afternoon" else "Good evening"
            val soon = (1..7).firstNotNullOfOrNull { n ->
                val day = d.plusDays(n.toLong())
                (own.find { it.kind in on && it.on(day) }?.what ?: on.find { n <= 3 && !it.personal && it.next(d) == day }?.title)?.let { it to n }
            } ?: return hello
            return "$hello. ${soon.first} ${if (soon.second == 1) "tomorrow" else "in ${soon.second} days"}"
        }

        fun greet(f: Festival, names: List<String>) = when {
            names.isEmpty() -> "${f.greeting}!"
            f == SPECIAL -> "Today: ${names(names)}"
            else -> "${f.greeting}, ${names(names)}!"
        }

        fun names(l: List<String>) = if (l.size < 2) l.joinToString("") else l.dropLast(1).joinToString(", ") + " and " + l.last()

        fun longest(month: Int) = Month.of(month).maxLength()
    }
}

private fun hindu(month: Int, number: Int, hour: Double): (Int) -> LocalDate? = { HinduCalendar.lunar(it, month, number, hour) }

/** Saudi calendar. Other countries may be a day later, which the theme covers. If a year has two, the later one. */
private fun islamic(year: Int, month: Int, day: Int): LocalDate? = try {
    val h = java.time.chrono.HijrahDate.from(LocalDate.of(year, 12, 31)).get(java.time.temporal.ChronoField.YEAR)
    (h downTo h - 2).map { LocalDate.from(java.time.chrono.HijrahDate.of(it, month, day)) }.find { it.year == year }
} catch (_: java.time.DateTimeException) { null }

/** Western Easter Sunday (Meeus). */
private fun easter(y: Int): LocalDate {
    val a = y % 19; val b = y / 100; val c = y % 100
    val h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
    val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7
    val m = (a + 11 * h + 22 * l) / 451; val n = h + l - 7 * m + 114
    return LocalDate.of(y, n / 31, n % 31 + 1)
}

/** What the household chose. Kept only on the projector. */
object Personal {
    fun prefs(c: Context) = c.getSharedPreferences("personal", Context.MODE_PRIVATE)!!
    fun isOn(c: Context, key: String) = prefs(c).getBoolean(key, true)
    fun set(c: Context, key: String, on: Boolean) = prefs(c).edit().putBoolean(key, on).apply()
    const val GREETING = "greeting"
    const val NIGHT = "night"
    const val SAVER = "saver"
    const val MAX = 40

    fun festivals(c: Context) = Festival.values().filter { isOn(c, it.name) }.toSet()

    fun birthdays(c: Context): List<Birthday> = org.json.JSONArray(prefs(c).getString("birthdays", "[]")).let { a ->
        (0 until a.length()).map { a.getJSONObject(it).run {
            Birthday(getString("name"), getInt("month"), getInt("day"), Festival.values().find { f -> f.personal && f.name == optString("kind") } ?: Festival.BIRTHDAY, optString("photo").ifEmpty { null })
        } }
    }
    fun setBirthdays(c: Context, l: List<Birthday>) {
        prefs(c).edit().putString("birthdays", org.json.JSONArray(l.sortedWith(compareBy({ it.month }, { it.day })).map {
            org.json.JSONObject().put("name", it.name).put("month", it.month).put("day", it.day).put("kind", it.kind.name).put("photo", it.photo ?: "")
        }).toString()).apply()
        val used = l.mapNotNull { it.photo }
        people(c).listFiles { f -> f.name !in used }?.forEach { it.delete() }
    }
    private fun people(c: Context) = File(c.filesDir, "people").apply { mkdirs() }
    fun photo(c: Context, name: String) = File(people(c), name)

    /** Evening and night. There is no location to work out the real sunset from. */
    fun dim(c: Context) = isOn(c, NIGHT) && java.time.LocalTime.now().hour.let { it >= 20 || it < 6 }
}
