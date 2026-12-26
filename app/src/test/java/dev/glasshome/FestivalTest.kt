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

    /** Dates as celebrated or published, 2015 to 2031. */
    private val published = mapOf(
        Festival.DIWALI to "2015-11-11 2016-10-30 2017-10-19 2018-11-07 2019-10-27 2020-11-14 2021-11-04 2022-10-24 2023-11-12 2024-10-31 2025-10-20 2027-10-29 2028-10-17 2029-11-05 2030-10-26 2031-11-14",
        Festival.HOLI to "2015-03-06 2016-03-24 2017-03-13 2018-03-02 2019-03-21 2020-03-10 2021-03-29 2022-03-18 2023-03-08 2024-03-25 2025-03-14 2026-03-04 2027-03-22 2028-03-11 2029-03-01 2030-03-20 2031-03-09",
        Festival.RAKSHA_BANDHAN to "2019-08-15 2020-08-03 2021-08-22 2022-08-11 2023-08-30 2024-08-19 2025-08-09 2026-08-28 2027-08-17 2028-08-05 2029-08-23 2030-08-13 2031-08-02",
        Festival.GANESH to "2019-09-02 2020-08-22 2021-09-10 2022-08-31 2023-09-19 2024-09-07 2025-08-27 2026-09-14 2027-09-04 2028-08-23 2029-09-11 2030-09-01 2031-09-20",
        Festival.SHIVARATRI to "2019-03-04 2020-02-21 2021-03-11 2022-03-01 2023-02-18 2024-03-08 2025-02-26 2026-02-15 2027-03-06 2028-02-23 2029-02-11 2030-03-02 2031-02-20",
        Festival.UGADI to "2019-04-06 2020-03-25 2021-04-13 2022-04-02 2023-03-22 2024-04-09 2025-03-30 2026-03-19 2027-04-07 2028-03-27 2029-04-14 2030-04-03 2031-03-24",
        Festival.RAM_NAVAMI to "2019-04-13 2020-04-02 2021-04-21 2022-04-10 2023-03-30 2024-04-17 2025-04-06 2026-03-26 2027-04-15 2028-04-03 2029-04-23 2030-04-12 2031-04-01",
        Festival.JANMASHTAMI to "2019-08-24 2020-08-12 2021-08-30 2022-08-19 2023-09-07 2024-08-26 2025-08-16 2026-09-04 2027-08-25 2028-08-13 2029-09-01 2030-08-21 2031-08-09",
        Festival.DUSSEHRA to "2019-10-08 2020-10-25 2021-10-15 2022-10-05 2023-10-24 2024-10-12 2025-10-02 2026-10-20 2027-10-09 2028-09-27 2029-10-16 2030-10-06 2031-10-25",
        Festival.NAVRATRI to "2019-09-29 2020-10-17 2021-10-07 2022-09-26 2023-10-15 2024-10-03 2025-09-22 2026-10-11 2027-09-30 2028-09-19 2029-10-08 2030-09-28 2031-10-17",
        Festival.ONAM to "2019-09-11 2020-08-31 2021-08-21 2022-09-08 2023-08-29 2024-09-15 2025-09-05 2026-08-26 2027-09-12 2028-09-01 2029-08-22 2030-09-09 2031-08-30"
    )

    @Test fun calculatedDatesMatchPublishedOnes() {
        val off = ArrayList<String>(); var n = 0
        for ((f, list) in published) for (d in list.split(' ').map(LocalDate::parse)) {
            val got = f.next(LocalDate.of(d.year, 1, 1)); n++
            if (got != d) off.add("$f $d got $got")
            assertEquals("$f $d got $got", true, got != null && Math.abs(got.toEpochDay() - d.toEpochDay()) <= 1)
        }
        println("$n dates, ${off.size} a day off: $off")
        assertEquals("$off", true, off.size <= n / 12)
    }

    /** Far beyond any list. */
    @Test fun datesFitTogetherForDecades() {
        for (y in 2026..2075) {
            fun day(f: Festival) = f.next(LocalDate.of(y, 1, 1)).also { assertEquals("$f $y", y, it?.year) }!!.toEpochDay()
            fun gap(a: Festival, b: Festival, r: IntRange) = assertEquals("$y $a $b ${day(b) - day(a)}", true, day(b) - day(a) in r)
            gap(Festival.NAVRATRI, Festival.DUSSEHRA, 8..10); gap(Festival.DUSSEHRA, Festival.DIWALI, 18..21); gap(Festival.UGADI, Festival.RAM_NAVAMI, 7..9)
            gap(Festival.RAKSHA_BANDHAN, Festival.JANMASHTAMI, 6..9); gap(Festival.SHIVARATRI, Festival.HOLI, 15..18); gap(Festival.GANESH, Festival.NAVRATRI, 25..56)
            for (f in Festival.values()) if (!f.personal) day(f)
        }
    }

    @Test fun otherMovingDays() {
        fun next(f: Festival, y: Int) = f.next(LocalDate.of(y, 1, 1)).toString()
        assertEquals(listOf("2024-03-31", "2025-04-20", "2026-04-05", "2027-03-28", "2038-04-25"), listOf(2024, 2025, 2026, 2027, 2038).map { next(Festival.EASTER, it) })
        assertEquals(listOf("2024-04-10", "2025-03-30", "2026-03-20", "2027-03-09"), (2024..2027).map { next(Festival.EID_FITR, it) })
        assertEquals(listOf("2024-06-16", "2025-06-06", "2026-05-27", "2027-05-16"), (2024..2027).map { next(Festival.EID_ADHA, it) })
    }

    @Test fun lineUnderTheClock() {
        fun line(d: String, vararg b: Birthday) = Festival.line(LocalDate.parse(d), 19, all, b.toList())
        assertEquals("Good evening. Christmas in 3 days", line("2026-12-22")); assertEquals("Merry Christmas!", line("2026-12-25"))
        assertEquals("Good evening", line("2026-12-20")); assertEquals("Happy New Year!", line("2027-01-01"))
        val a = Birthday("Asha", 6, 20)
        assertEquals("Good evening. Asha's birthday in 6 days", line("2027-06-14", a)); assertEquals("Good evening. Asha's birthday tomorrow", line("2027-06-19", a))
        assertEquals("Happy birthday, Asha!", line("2027-06-20", a)); assertEquals("Today: Picnic", line("2027-06-20", Birthday("Picnic", 6, 20, Festival.SPECIAL)))
    }
}
