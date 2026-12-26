package dev.glasshome

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.tv.TvContract
import android.net.Uri
import android.net.http.HttpResponseCache
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URISyntaxException
import java.net.URL
import java.nio.ByteBuffer
import java.util.concurrent.Executors

class Suggestion(val title: String, val about: String, val picture: String, val intent: Intent?, val progress: Float = 0f)
class SuggestionRow(val pkg: String, val name: String, val items: List<Suggestion>)

/** Rows below the home screen. Nothing is fetched until someone scrolls down to them. */
object Suggestions {
    class Source(val pkg: String, val name: String, val about: String)

    private const val NETFLIX = "com.netflix.mediaclient"
    private const val PER_ROW = 12
    private const val ROWS_PER_APP = 3
    /** Not an app: what several of them report as half watched. */
    const val CONTINUE = "continue"
    val SOURCES = listOf(
        Source(CONTINUE, "Continue watching", "Carry on where you stopped, in apps that report this to Android TV. Netflix does not."),
        Source("com.google.android.youtube.tv", "YouTube", "Suggestions from the YouTube app, based on the account signed in there."),
        Source("com.amazon.amazonvideo.livingroom", "Prime Video", "Suggestions from the Prime Video app, based on the account signed in there."),
        Source(NETFLIX, "Netflix", "This week's most watched in your country, from Netflix's public list. The country comes from the projector's time zone. Netflix does not share personal suggestions."),
    )
    val pictures = Executors.newFixedThreadPool(3)!!

    private fun prefs(c: Context) = c.getSharedPreferences("home", Context.MODE_PRIVATE)
    fun isOn(c: Context, s: Source) = prefs(c).getBoolean("suggest ${s.pkg}", true)
    fun set(c: Context, s: Source, on: Boolean) = prefs(c).edit().putBoolean("suggest ${s.pkg}", on).apply()
    fun installed(c: Context) = SOURCES.filter { Apps.intent(c, it.pkg) != null }.let { if (it.isEmpty()) it else SOURCES.take(1) + it }
    fun active(c: Context) = installed(c).filter { isOn(c, it) }

    /** Android asks the person once; after that only turning a source on in Settings asks again. */
    fun needsPermission(c: Context) = active(c).any { it.pkg != NETFLIX } && !allowed(c)
    fun allowed(c: Context) = c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED
    const val PERMISSION = "android.permission.READ_TV_LISTINGS"
    fun asked(c: Context) = prefs(c).getBoolean("asked", false)
    fun setAsked(c: Context) = prefs(c).edit().putBoolean("asked", true).apply()

    /** Slow. Call from a worker thread. */
    fun load(c: Context): List<SuggestionRow> {
        if (HttpResponseCache.getInstalled() == null) try { HttpResponseCache.install(File(c.cacheDir, "pictures"), 24L * 1024 * 1024) } catch (_: IOException) { }
        val on = active(c)
        val published = if (allowed(c)) (if (on.any { it.pkg == CONTINUE }) unfinished(c) else emptyList()) + published(c, on.filter { it.pkg != NETFLIX && it.pkg != CONTINUE }) else emptyList()
        return published + if (on.any { it.pkg == NETFLIX }) netflix(c) else emptyList()
    }

    // --- What apps say was left half watched ---

    private fun unfinished(c: Context): List<SuggestionRow> = try {
        val t = TvContract.WatchNextPrograms.CONTENT_URI
        read(c, t, TvContract.WatchNextPrograms.COLUMN_PACKAGE_NAME, TvContract.WatchNextPrograms.COLUMN_TITLE, TvContract.WatchNextPrograms.COLUMN_EPISODE_TITLE, TvContract.WatchNextPrograms.COLUMN_SHORT_DESCRIPTION,
            TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI, TvContract.WatchNextPrograms.COLUMN_THUMBNAIL_URI, TvContract.WatchNextPrograms.COLUMN_INTENT_URI, TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS,
            TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS, TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS, TvContract.WatchNextPrograms.COLUMN_BROWSABLE) { q ->
            val pkg = q.getString(0).orEmpty(); val art = q.getString(4) ?: q.getString(5); val go = link(q.getString(6), pkg)
            // Not browsable: the person removed it.
            if (art == null || go == null || (!q.isNull(10) && q.getInt(10) == 0) || Apps.intent(c, pkg) == null) null
            else q.getLong(7) to Suggestion(q.getString(1).orEmpty(), listOf(appName(c, pkg), q.getString(2) ?: q.getString(3)).filter { !it.isNullOrBlank() }.joinToString(". "), art, go,
                if (q.getLong(9) > 0) (q.getLong(8).toFloat() / q.getLong(9)).coerceIn(0f, 1f) else 0f)
        }.sortedByDescending { it.first }.take(PER_ROW).map { it.second }.let { if (it.isEmpty()) emptyList() else listOf(SuggestionRow(CONTINUE, "Continue watching", it)) }
    } catch (_: SecurityException) { emptyList() } catch (_: IllegalArgumentException) { emptyList() }

    private fun appName(c: Context, pkg: String) = try { c.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() } } catch (_: PackageManager.NameNotFoundException) { null }

    // --- Rows that apps publish through Android TV ---

    private fun published(c: Context, from: List<Source>): List<SuggestionRow> = try {
        class Channel(val id: Long, val source: Source, val name: String)
        // Android does not let ordinary apps filter these queries, so filter here.
        val channels = read(c, TvContract.Channels.CONTENT_URI, TvContract.Channels._ID, TvContract.Channels.COLUMN_PACKAGE_NAME, TvContract.Channels.COLUMN_TYPE, TvContract.Channels.COLUMN_DISPLAY_NAME) { q ->
            val s = from.find { it.pkg == q.getString(1) }
            if (s == null || q.getString(2) != TvContract.Channels.TYPE_PREVIEW) null else Channel(q.getLong(0), s, q.getString(3).orEmpty())
        }
        // Apps publish nothing until a home screen asks them to. The rows arrive some seconds later.
        from.filter { s -> channels.none { it.source === s } }.forEach {
            c.sendBroadcast(Intent(TvContract.ACTION_INITIALIZE_PROGRAMS).setPackage(it.pkg).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES))
        }
        val items = read(c, TvContract.PreviewPrograms.CONTENT_URI, TvContract.PreviewPrograms.COLUMN_CHANNEL_ID, TvContract.PreviewPrograms.COLUMN_PACKAGE_NAME,
            TvContract.PreviewPrograms.COLUMN_TITLE, TvContract.PreviewPrograms.COLUMN_SHORT_DESCRIPTION, TvContract.PreviewPrograms.COLUMN_POSTER_ART_URI,
            TvContract.PreviewPrograms.COLUMN_INTENT_URI, TvContract.PreviewPrograms.COLUMN_WEIGHT, TvContract.PreviewPrograms.COLUMN_THUMBNAIL_URI) { q ->
            val ch = channels.find { it.id == q.getLong(0) && it.source.pkg == q.getString(1) }
            val art = q.getString(4) ?: q.getString(7)
            if (ch == null || art == null) null
            else Triple(ch.id, q.getInt(6), Suggestion(q.getString(2).orEmpty(), q.getString(3).orEmpty(), art, link(q.getString(5), ch.source.pkg)))
        }.groupBy { it.first }
        from.flatMap { s ->
            channels.filter { it.source === s && it.id in items }.take(ROWS_PER_APP).map { ch ->
                SuggestionRow(s.pkg, if (ch.name.contains(s.name, true) || ch.name.isBlank()) ch.name.ifBlank { s.name } else "${s.name}: ${ch.name}",
                    items.getValue(ch.id).sortedByDescending { it.second }.take(PER_ROW).map { it.third })
            }
        }
    } catch (_: SecurityException) { emptyList() } catch (_: IllegalArgumentException) { emptyList() }

    private fun <T : Any> read(c: Context, uri: Uri, vararg columns: String, make: (Cursor) -> T?): List<T> =
        c.contentResolver.query(uri, columns, null, null, null)?.use { q -> generateSequence { if (q.moveToNext()) q else null }.take(2000).mapNotNull(make).toList() }.orEmpty()

    /** The link comes from another app, so it may only open that same app and is given no extra rights. */
    private fun link(uri: String?, pkg: String): Intent? = try {
        Intent.parseUri(uri.orEmpty(), Intent.URI_INTENT_SCHEME).run {
            selector = null
            if (component != null && component!!.packageName != pkg) null else setPackage(pkg).setFlags(0)
        }
    } catch (_: URISyntaxException) { null }

    // --- Netflix's public weekly Top 10 ---

    /** Where the projector's time zone is; null for places without a list of their own. */
    fun country(): Country? = try { Country.ALL[android.icu.util.TimeZone.getRegion(java.util.TimeZone.getDefault().id)] } catch (_: IllegalArgumentException) { null }

    private fun netflix(c: Context): List<SuggestionRow> {
        val country = country()
        val key = "netflix-${country?.code ?: "world"}-"
        val page = "https://www.netflix.com/tudum/top10" + (country?.let { "/${it.page}" } ?: "")
        // Worldwide, Netflix ranks English titles apart from the rest.
        val group = if (country == null) "ENGLISH_" else ""
        c.filesDir.listFiles { f -> f.name.startsWith("netflix-") && !f.name.startsWith(key) }?.forEach { it.delete() }
        return listOf(Triple("", "MOVIES", "films"), Triple("/tv", "SERIES", "series")).mapNotNull { (path, category, kind) ->
            val saved = File(c.filesDir, key + kind)
            val list = Top10.decode(if (saved.exists()) saved.readText() else "")
            val fresh = if (list.isNotEmpty() && System.currentTimeMillis() - saved.lastModified() in 0..12 * 3600_000L) list else try {
                Top10.parse(String(fetch(page + path, 6 * 1024 * 1024)), group + category)
                    .also { if (it.isNotEmpty()) saved.writeText(Top10.encode(it)) }.ifEmpty { list }
            } catch (_: IOException) { list } // Offline or changed: last week's list is better than none.
            if (fresh.isEmpty()) null else SuggestionRow(NETFLIX, "Netflix: top $kind in ${country?.name ?: "English, worldwide"}", fresh.map {
                Suggestion(it.title, it.about, it.picture, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.netflix.com/title/${it.id}")).setPackage(NETFLIX))
            })
        }
    }

    fun fetch(url: String, max: Int): ByteArray {
        val u = URL(url)
        if (u.protocol != "https") throw IOException("Not encrypted")
        val h = u.openConnection() as HttpURLConnection
        // The default would name the projector's model.
        h.setRequestProperty("User-Agent", "Mozilla/5.0"); h.connectTimeout = 10_000; h.readTimeout = 15_000
        return h.inputStream.use { read(it, max) }
    }

    private fun read(i: java.io.InputStream, max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(); val b = ByteArray(16384)
        while (true) { val n = i.read(b); if (n < 0) return out.toByteArray(); out.write(b, 0, n); if (out.size() > max) throw IOException("Too large") }
    }

    /** Slow. Fills [w]x[h] without distorting; two bytes per pixel to save memory. */
    fun picture(c: Context, address: String, w: Int, h: Int): Bitmap? = try {
        val max = 6 * 1024 * 1024
        val bytes = when (Uri.parse(address).scheme) {
            "https" -> fetch(address, max)
            "content", "android.resource" -> c.contentResolver.openInputStream(Uri.parse(address))?.use { read(it, max) }
            else -> null
        }
        bytes?.let {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(it))) { d, info, _ ->
                d.memorySizePolicy = ImageDecoder.MEMORY_POLICY_LOW_RAM
                val k = maxOf(w.toFloat() / info.size.width, h.toFloat() / info.size.height)
                if (k < 1) d.setTargetSize(maxOf(1, (info.size.width * k).toInt()), maxOf(1, (info.size.height * k).toInt()))
            }
        }
    } catch (_: IOException) { null } catch (_: SecurityException) { null } catch (_: IllegalArgumentException) { null }
}

/** Reads the list out of Netflix's page, which carries it as JSON inside a script. */
object Top10 {
    class Entry(val id: String, val title: String, val about: String, val picture: String)

    private const val TEXT = "\"((?:[^\"\\\\]|\\\\+[^\\\\])*?)\""
    private val art = Regex("\"sdpArt\":\\{.*?\"url\":$TEXT")
    private val video = Regex("\"top10Video\":\\{[^{}]*?\"title\":$TEXT,\"videoId\":(\\d+)(?:,\"shortSynopsis\":$TEXT)?")
    private val rank = Regex("\"category\":\"(\\w+)\",\"weeklyRank\":(\\d+)")

    fun parse(page: String, category: String): List<Entry> = page.split("\"PulseTop10ItemEntity:").drop(1).mapNotNull { part ->
        val s = part.take(12_000)
        val r = rank.find(s); val v = video.find(s); val a = art.find(s)
        if (r == null || v == null || a == null || r.groupValues[1] != category) null
        else r.groupValues[2].toInt() to Entry(v.groupValues[2], plain(v.groupValues[1]), plain(v.groupValues[3]), plain(a.groupValues[1]))
    }.sortedBy { it.first }.map { it.second }.distinctBy { it.id }.take(10)

    /** The text is escaped twice: as JSON, then as a script string. */
    private fun plain(s: String) = unescape(unescape(s))
    private val escape = Regex("\\\\(?:u([0-9a-fA-F]{4})|x([0-9a-fA-F]{2})|(.))")
    private fun unescape(s: String) = escape.replace(s) { m ->
        val hex = m.groupValues[1] + m.groupValues[2]
        if (hex.isNotEmpty()) hex.toInt(16).toChar().toString() else when (val ch = m.groupValues[3]) { "n", "r", "t" -> " "; else -> ch }
    }

    fun encode(l: List<Entry>) = l.joinToString("\n") { e -> listOf(e.id, e.title, e.about, e.picture).joinToString("\t") { it.replace(Regex("\\s+"), " ") } }
    fun decode(s: String) = s.lines().map { it.split('\t') }.filter { it.size == 4 }.map { Entry(it[0], it[1], it[2], it[3]) }
}
