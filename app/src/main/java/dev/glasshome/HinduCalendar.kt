package dev.glasshome

import java.time.LocalDate
import kotlin.math.floor
import kotlin.math.sin

/**
 * Dates of Hindu festivals, worked out from where the sun and moon are, for India. Good to a few minutes, so when the
 * moon changes close to the deciding hour the date can be a day off; themes show for more than one day for that reason.
 */
object HinduCalendar {
    // Lunar months, counted from Chaitra. They run from new moon to new moon.
    const val CHAITRA = 0; const val SHRAVANA = 4; const val BHADRAPADA = 5; const val ASHWIN = 6; const val MAGHA = 10; const val PHALGUNA = 11

    /** [t] is in days, Indian time, counted like LocalDate.toEpochDay. */
    private fun century(t: Double) = (t - 5.5 / 24 + 70.0 / 86400 - 10957.5) / 36525
    private fun s(degrees: Double) = sin(Math.toRadians(degrees))
    private fun wrap(x: Double) = ((x % 360) + 360) % 360
    /** Nearest signed distance from [b] to [a], in degrees. */
    private fun gap(a: Double, b: Double) = wrap(a - b + 180) - 180

    private fun sun(t: Double): Double {
        val c = century(t); val m = 357.5291092 + 35999.0502909 * c
        return 280.46646 + 36000.76983 * c + (1.914602 - .004817 * c) * s(m) + .019993 * s(2 * m)
    }

    private fun moon(t: Double): Double {
        val c = century(t)
        val d = 297.8501921 + 445267.1114034 * c; val m = 357.5291092 + 35999.0502909 * c
        val p = 134.9633964 + 477198.8675055 * c; val f = 93.272095 + 483202.0175233 * c
        return 218.3164477 + 481267.88123421 * c + 6.288774 * s(p) + 1.274027 * s(2 * d - p) + .658314 * s(2 * d) + .213618 * s(2 * p) -
            .185116 * s(m) - .114332 * s(2 * f) + .058793 * s(2 * d - 2 * p) + .057066 * s(2 * d - m - p) + .053322 * s(2 * d + p) +
            .045758 * s(2 * d - m) - .040923 * s(m - p) - .03472 * s(d) - .030383 * s(m + p) + .015327 * s(2 * d - 2 * f) -
            .012528 * s(p + 2 * f) + .01098 * s(p - 2 * f) + .010675 * s(4 * d - p) + .010034 * s(3 * p) + .008548 * s(4 * d - 2 * p)
    }

    /** Indian astronomy counts from the stars, which the seasons slowly drift away from (Lahiri). */
    private fun drift(t: Double) = 23.853 + (t - 10957) / 365.25 * .013969
    private fun starSun(t: Double) = wrap(sun(t) - drift(t))
    private fun starMoon(t: Double) = wrap(moon(t) - drift(t))
    private fun between(t: Double) = wrap(moon(t) - sun(t))

    /** When [angle] reaches [target], near [from]. [speed] is its usual change in degrees a day. */
    private fun reach(from: Double, target: Double, speed: Double, angle: (Double) -> Double): Double {
        var t = from
        repeat(12) { t -= gap(angle(t), target) / speed }
        return t
    }
    private const val MOON = 12.1907; private const val MOON_STARS = 13.1764; private const val SUN = .98565

    /** The day on which [hour] falls between [start] and [end]; if none does, the day it starts. */
    private fun day(start: Double, end: Double, hour: Double): LocalDate {
        var d = floor(start)
        while (d + hour / 24 < end) { if (d + hour / 24 >= start) return LocalDate.ofEpochDay(d.toLong()); d++ }
        return LocalDate.ofEpochDay(floor(start).toLong())
    }

    /** Lunar day [number], 1 to 30 from the new moon, of a month. [hour] is the time of day that decides. */
    fun lunar(year: Int, month: Int, number: Int, hour: Double): LocalDate? {
        var new = reach(LocalDate.of(year - 1, 11, 20).toEpochDay().toDouble(), 0.0, MOON, ::between)
        repeat(16) {
            val next = reach(new + 29.5, 0.0, MOON, ::between)
            val sign = (starSun(new) / 30).toInt()
            // A month in which the sun stays in one sign is an extra one, without festivals.
            if ((sign + 1) % 12 == month && sign != (starSun(next) / 30).toInt()) {
                val start = reach(new + (number - 1) * .9843, (number - 1) * 12.0, MOON, ::between)
                val end = reach(start + .98, number * 12.0 % 360, MOON, ::between)
                val d = day(start, end, hour)
                if (d.year == year) return d
            }
            new = next
        }
        return null
    }

    /** The day the sun enters a sign, 0 to 11; the next day if that is after sunset. */
    fun solar(year: Int, sign: Int, near: LocalDate): LocalDate = reach(near.withYear(year).toEpochDay().toDouble(), sign * 30.0, SUN, ::starSun).let {
        LocalDate.ofEpochDay(floor(it + (24 - 17.8) / 24).toLong())
    }

    /** Thiruvonam: the moon passes the star Shravana while the sun is in Leo. The last such day, if there are two. */
    fun onam(year: Int): LocalDate {
        val leo = reach(LocalDate.of(year, 8, 17).toEpochDay().toDouble(), 120.0, SUN, ::starSun)
        val virgo = reach(leo + 31, 150.0, SUN, ::starSun)
        var start = reach(leo + wrap(280 - starMoon(leo)) / MOON_STARS, 280.0, MOON_STARS, ::starMoon)
        val again = reach(start + 27.32, 280.0, MOON_STARS, ::starMoon)
        if (again + 1 < virgo) start = again
        return day(start, reach(start + 1, 280 + 40 / 3.0, MOON_STARS, ::starMoon), 6.2)
    }
}
