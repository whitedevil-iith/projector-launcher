package dev.glasshome

import java.time.LocalDate
import java.time.Month
import java.time.temporal.ChronoUnit

/** A birthday, without the year. */
data class Birthday(val name: String, val month: Int, val day: Int) {
    /** 29 February is kept on the 28th in other years. */
    fun on(d: LocalDate) = d.monthValue == month && (d.dayOfMonth == day || (month == 2 && day == 29 && d.dayOfMonth == 28 && !d.isLeapYear))
}

/**
 * When each theme shows. Plain Kotlin, so it can be tested without a device.
 * [before] and [after] are days around the day itself; they also cover places that keep a festival a day apart.
 */
enum class Festival(val title: String, val greeting: String, private val before: Int, private val after: Int, private val days: (Int) -> LocalDate?) {
    BIRTHDAY("Birthdays", "Happy birthday", 0, 0, { null }),
    NEW_YEAR("New Year", "Happy New Year", 1, 1, { LocalDate.of(it, 1, 1) }),
    SANKRANTI("Sankranti, Pongal", "Happy Sankranti and Pongal", 1, 1, { LocalDate.of(it, 1, 14) }),
    SHIVARATRI("Maha Shivaratri", "Happy Maha Shivaratri", 1, 1, moon("2027-03-06 2028-02-23 2029-02-11 2030-03-02 2031-02-20")),
    HOLI("Holi", "Happy Holi", 1, 1, moon("2027-03-22 2028-03-11 2029-03-01 2030-03-20 2031-03-09")),
    UGADI("Ugadi, Gudi Padwa", "Happy Ugadi and Gudi Padwa", 1, 1, moon("2027-04-07 2028-03-27 2029-04-14 2030-04-03 2031-03-24")),
    RAM_NAVAMI("Ram Navami", "Happy Ram Navami", 1, 1, moon("2027-04-15 2028-04-03 2029-04-23 2030-04-12 2031-04-01")),
    RAKSHA_BANDHAN("Raksha Bandhan", "Happy Raksha Bandhan", 1, 0, moon("2027-08-17 2028-08-05 2029-08-23 2030-08-13 2031-08-02")),
    JANMASHTAMI("Janmashtami", "Happy Janmashtami", 1, 1, moon("2027-08-25 2028-08-13 2029-09-01 2030-08-21 2031-08-09")),
    GANESH("Ganesh Chaturthi", "Happy Ganesh Chaturthi", 1, 3, moon("2027-09-04 2028-08-23 2029-09-11 2030-09-01 2031-09-20")),
    NAVRATRI("Navratri", "Happy Navratri", 0, 8, moon("2027-09-30 2028-09-19 2029-10-08 2030-09-28 2031-10-17")),
    DUSSEHRA("Dussehra", "Happy Dussehra", 0, 1, moon("2027-10-09 2028-09-27 2029-10-16 2030-10-06 2031-10-25")),
    DIWALI("Diwali", "Happy Diwali", 3, 1, moon("2027-10-29 2028-10-17 2029-11-05 2030-10-26 2031-11-14")),
    HALLOWEEN("Halloween", "Happy Halloween", 2, 0, { LocalDate.of(it, 10, 31) }),
    CHRISTMAS("Christmas", "Merry Christmas", 7, 1, { LocalDate.of(it, 12, 25) });

    /** The festival day this date belongs to, or null. */
    fun dayFor(d: LocalDate): LocalDate? = (d.year..d.year + 1).mapNotNull(days).find { !d.isBefore(it.minusDays(before.toLong())) && !d.isAfter(it.plusDays(after.toLong())) }

    /** Null once the list of moon dates has run out. */
    fun next(d: LocalDate): LocalDate? = (d.year..d.year + 1).mapNotNull(days).find { !it.isBefore(d) }

    companion object {
        /** The theme for a day: a birthday first, otherwise the festival whose own day is nearest. */
        fun of(d: LocalDate, on: Set<Festival>, birthdays: List<Birthday>): Festival? =
            if (BIRTHDAY in on && birthdays.any { it.on(d) }) BIRTHDAY
            else on.mapNotNull { f -> f.dayFor(d)?.let { f to Math.abs(ChronoUnit.DAYS.between(it, d)) } }.minByOrNull { it.second }?.first

        fun names(l: List<String>) = if (l.size < 2) l.joinToString("") else l.dropLast(1).joinToString(", ") + " and " + l.last()

        fun longest(month: Int) = Month.of(month).maxLength()
    }
}

/** These follow the moon, so they are listed. Indian dates; add years before the list ends. */
private fun moon(list: String): (Int) -> LocalDate? = { y -> list.split(' ').find { it.startsWith("$y-") }?.let(LocalDate::parse) }

/** What the household chose. Kept only on the projector. */
object Personal {
    private fun prefs(c: android.content.Context) = c.getSharedPreferences("personal", android.content.Context.MODE_PRIVATE)
    fun isOn(c: android.content.Context, key: String) = prefs(c).getBoolean(key, true)
    fun set(c: android.content.Context, key: String, on: Boolean) = prefs(c).edit().putBoolean(key, on).apply()
    const val GREETING = "greeting"
    const val NIGHT = "night"
    const val MAX = 30

    fun festivals(c: android.content.Context) = Festival.values().filter { isOn(c, it.name) }.toSet()

    fun birthdays(c: android.content.Context): List<Birthday> = org.json.JSONArray(prefs(c).getString("birthdays", "[]")).let { a ->
        (0 until a.length()).map { a.getJSONObject(it).run { Birthday(getString("name"), getInt("month"), getInt("day")) } }
    }
    fun setBirthdays(c: android.content.Context, l: List<Birthday>) = prefs(c).edit().putString("birthdays",
        org.json.JSONArray(l.sortedWith(compareBy({ it.month }, { it.day })).map { org.json.JSONObject().put("name", it.name).put("month", it.month).put("day", it.day) }).toString()).apply()

    /** Evening and night. There is no location to work out the real sunset from. */
    fun dim(c: android.content.Context) = isOn(c, NIGHT) && java.time.LocalTime.now().hour.let { it >= 20 || it < 6 }
}
