package dev.glasshome

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class FestivalTest {
    private val all = Festival.values().toSet()
    private fun on(d: String, set: Set<Festival> = all, vararg b: Birthday) = Festival.of(LocalDate.parse(d), set, b.toList())

    @Test fun themesShowAroundTheirDay() {
        assertEquals(Festival.CHRISTMAS, on("2026-12-26")); assertEquals(null, on("2026-12-27")); assertEquals(null, on("2026-12-30"))
        assertEquals(Festival.NEW_YEAR, on("2026-12-31")); assertEquals(Festival.NEW_YEAR, on("2027-01-02")); assertEquals(null, on("2027-01-03"))
        assertEquals(Festival.HOLI, on("2027-03-22")); assertEquals(Festival.HOLI, on("2027-03-23")); assertEquals(Festival.GANESH, on("2027-09-04"))
        assertEquals(Festival.RAKSHA_BANDHAN, on("2027-08-17"))
        assertEquals(Festival.SANKRANTI, on("2027-01-14")); assertEquals(Festival.SHIVARATRI, on("2027-03-06")); assertEquals(Festival.UGADI, on("2027-04-07"))
        assertEquals(Festival.RAM_NAVAMI, on("2027-04-15")); assertEquals(Festival.JANMASHTAMI, on("2027-08-25"))
        assertEquals(Festival.NAVRATRI, on("2027-09-30")); assertEquals(Festival.NAVRATRI, on("2027-10-08")); assertEquals(Festival.DUSSEHRA, on("2027-10-09"))
        // Diwali and Halloween meet in 2027: the nearer day wins.
        assertEquals(Festival.DIWALI, on("2027-10-29")); assertEquals(Festival.HALLOWEEN, on("2027-10-31"))
        assertEquals(null, on("2026-12-25", all - Festival.CHRISTMAS))
    }

    @Test fun birthdaysComeFirst() {
        assertEquals(Festival.BIRTHDAY, on("2026-12-25", all, Birthday("A", 12, 25)))
        assertEquals(Festival.CHRISTMAS, on("2026-12-25", all - Festival.BIRTHDAY, Birthday("A", 12, 25)))
        val leap = Birthday("B", 2, 29)
        assertEquals(listOf(true, false, false, true), listOf("2027-02-28", "2027-03-01", "2028-02-28", "2028-02-29").map { leap.on(LocalDate.parse(it)) })
        assertEquals("A, B and C", Festival.names(listOf("A", "B", "C"))); assertEquals("A", Festival.names(listOf("A")))
    }

    @Test fun moonDatesAreCompleteAndNeverCrash() {
        for (f in Festival.values()) for (y in 2027..2031) if (f != Festival.BIRTHDAY) assertEquals("$f $y", y, f.next(LocalDate.of(y, 1, 1))?.year)
        assertEquals(null, Festival.DIWALI.next(LocalDate.of(2040, 1, 1)))
    }

    /** Dussehra closes the nine nights, and Diwali follows about twenty days later, whatever the year. */
    @Test fun moonDatesFitTogether() {
        fun day(f: Festival, y: Int) = f.next(LocalDate.of(y, 1, 1))!!.toEpochDay()
        for (y in 2027..2031) {
            assertEquals("$y", true, day(Festival.DUSSEHRA, y) - day(Festival.NAVRATRI, y) in 8..9)
            assertEquals("$y", true, day(Festival.DIWALI, y) - day(Festival.DUSSEHRA, y) in 19..21)
            assertEquals("$y", true, day(Festival.RAM_NAVAMI, y) - day(Festival.UGADI, y) in 7..9)
            assertEquals("$y", true, day(Festival.JANMASHTAMI, y) - day(Festival.RAKSHA_BANDHAN, y) in 7..9)
            assertEquals("$y", true, day(Festival.HOLI, y) - day(Festival.SHIVARATRI, y) in 15..18)
        }
    }
}
