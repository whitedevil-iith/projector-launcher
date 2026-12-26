package dev.glasshome

import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout

/** Pauses what is playing and shows a black screen after a while. */
object SleepTimer {
    val CHOICES = listOf(30, 60, 90)
    private fun pending(c: Context) = PendingIntent.getBroadcast(c, 0, Intent(c, SleepReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun set(c: Context, minutes: Int) {
        val alarms = c.getSystemService(AlarmManager::class.java); val p = Personal.prefs(c).edit()
        if (minutes == 0) { alarms.cancel(pending(c)); p.remove("sleep").apply(); return }
        val at = SystemClock.elapsedRealtime() + minutes * 60_000L
        alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pending(c))
        p.putLong("sleep", at).apply()
    }

    /** Whole minutes left, rounded up; 0 when off. The clock restarts at power-on, so old values are ignored. */
    fun left(c: Context): Int {
        val ms = Personal.prefs(c).getLong("sleep", 0) - SystemClock.elapsedRealtime()
        return if (ms <= 0 || ms > 90 * 60_000L) 0 else ((ms + 59_999) / 60_000).toInt()
    }
}

class SleepReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Personal.prefs(c).edit().remove("sleep").apply()
        val audio = c.getSystemService(AudioManager::class.java)
        for (a in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) audio.dispatchMediaKeyEvent(KeyEvent(a, KeyEvent.KEYCODE_MEDIA_PAUSE))
        // Players that ignore the key stop when another app takes over the sound.
        audio.requestAudioFocus(AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()).setOnAudioFocusChangeListener { }.build())
        c.startActivity(Intent(c, SleepActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
    }
}

/** Black, and not kept awake, so the projector's own sleep setting still applies. Any key ends it. */
class SleepActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val stage = FrameLayout(this).apply { setBackgroundColor(0xFF000000.toInt()) }
        val note = text(this, "Good night", 44, 500, 0xFF6F7482.toInt())
        stage.addView(note, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))
        setContentView(stage)
        note.animate().alpha(0f).setStartDelay(4000).setDuration(3000).withEndAction { note.visibility = View.GONE }
    }
    override fun onWindowFocusChanged(on: Boolean) { super.onWindowFocusChanged(on); if (on) window.insetsController?.hide(android.view.WindowInsets.Type.systemBars()) }
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode == KeyEvent.KEYCODE_VOLUME_UP || e.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) return super.dispatchKeyEvent(e)
        if (e.action == KeyEvent.ACTION_UP) finish()
        return true
    }
}
