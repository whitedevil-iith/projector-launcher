package dev.glasshome

import android.content.Context
import android.os.Bundle
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt
import org.json.JSONException
import org.json.JSONObject

/**
 * The weather beside the clock, from Open-Meteo, which needs no account. Off until someone types a town.
 * Only that town's position is sent, rounded to about ten kilometres; the projector does not know its own.
 */
object Weather {
    class Town(val name: String, val area: String, val lat: Double, val lon: Double)
    private const val KEEP = 3 * 3600_000L
    /** Found for the last search, waiting for a choice. */
    @Volatile var found = emptyList<Town>()
    @Volatile private var tried = 0L

    fun town(c: Context): String? = Personal.prefs(c).getString("town", null)
    fun fahrenheit(c: Context) = Personal.prefs(c).getBoolean("fahrenheit", false)
    fun setFahrenheit(c: Context, on: Boolean) { Personal.prefs(c).edit().putBoolean("fahrenheit", on).apply() }
    fun choose(c: Context, t: Town?) {
        found = emptyList(); tried = 0
        Personal.prefs(c).edit().remove("weatherAt").apply { if (t == null) remove("town").remove("place") else putString("town", t.name).putString("place", place(t.lat, t.lon)) }.apply()
    }
    fun place(lat: Double, lon: Double) = String.format(Locale.ROOT, "latitude=%.1f&longitude=%.1f", lat, lon)

    /** Slow. */
    fun search(text: String): List<Town> = try {
        val o = JSONObject(String(Suggestions.fetch("https://geocoding-api.open-meteo.com/v1/search?count=6&language=en&format=json&name=" + URLEncoder.encode(text, "UTF-8"), 200_000)))
        val a = o.optJSONArray("results")
        (0 until (a?.length() ?: 0)).map { a!!.getJSONObject(it) }.map { t ->
            Town(t.getString("name"), listOf(t.optString("admin1"), t.optString("country")).filter { it.isNotEmpty() }.distinct().joinToString(", "), t.getDouble("latitude"), t.getDouble("longitude"))
        }
    } catch (e: JSONException) { throw IOException(e) }

    /** Empty when off or too old to be true. */
    fun line(c: Context): String {
        val p = Personal.prefs(c)
        if (town(c) == null || System.currentTimeMillis() - p.getLong("weatherAt", 0) !in 0..KEEP) return ""
        val t = p.getFloat("degrees", 0f)
        return "${(if (fahrenheit(c)) t * 9 / 5 + 32 else t).roundToInt()}\u00B0 ${word(p.getInt("sky", 0), p.getBoolean("day", true))}"
    }

    /** At most every half hour, or every five minutes while it fails. */
    fun refresh(c: Context, done: () -> Unit) {
        val place = Personal.prefs(c).getString("place", null) ?: return
        val now = System.currentTimeMillis()
        if (now - Personal.prefs(c).getLong("weatherAt", 0) in 0..30 * 60_000L || now - tried in 0..5 * 60_000L) return
        tried = now
        Suggestions.pictures.execute {
            try {
                val o = JSONObject(String(Suggestions.fetch("https://api.open-meteo.com/v1/forecast?$place&current=temperature_2m,weather_code,is_day", 100_000))).getJSONObject("current")
                // The town may have been changed meanwhile.
                if (Personal.prefs(c).getString("place", null) == place) Personal.prefs(c).edit().putFloat("degrees", o.getDouble("temperature_2m").toFloat()).putInt("sky", o.getInt("weather_code"))
                    .putBoolean("day", o.getInt("is_day") == 1).putLong("weatherAt", System.currentTimeMillis()).apply()
                done()
            } catch (_: IOException) { } catch (_: JSONException) { }
        }
    }

    /** The weather service's codes (WMO) in words. */
    fun word(code: Int, day: Boolean) = when (code) {
        0, 1 -> if (day) "Sunny" else "Clear"
        2 -> "Partly cloudy"
        3 -> "Cloudy"
        45, 48 -> "Fog"
        in 51..57 -> "Drizzle"
        in 61..67, in 80..82 -> "Rain"
        in 71..77, 85, 86 -> "Snow"
        in 95..99 -> "Thunderstorm"
        else -> ""
    }
}

/** Types a town; the weather page then lists the places with that name. */
class TownActivity : TypingActivity() {
    override fun onCreate(state: Bundle?) { super.onCreate(state); question("") }
    private fun question(start: String) = ask("Which town?", "The town is sent to Open-Meteo to find it.", start, 40, names = true) { name ->
        if (name.length < 2) return@ask say("Type the name of a town.")
        say("Looking for $name")
        Suggestions.pictures.execute {
            val l = try { Weather.search(name) } catch (_: IOException) { null }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                when { l == null -> say("Could not reach the weather service. Check the Wi-Fi."); l.isEmpty() -> say("No town called $name was found."); else -> { Weather.found = l; finish() } }
            }
        }
    }
}
