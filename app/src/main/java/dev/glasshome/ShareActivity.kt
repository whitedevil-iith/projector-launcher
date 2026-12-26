package dev.glasshome

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Bundle
import android.view.Gravity
import java.net.InetAddress

/**
 * Explains how to share from each device. The projector's own receiver app does the
 * receiving; OK opens it.
 */
class ShareActivity : PaneActivity() {
    private class Device(val name: String, val browser: Boolean = false, val airplay: Boolean = false, val steps: List<String>)
    private val devices = listOf(
        Device("iPhone or iPad", airplay = true, steps = listOf("Open **Control Centre**", "Tap **Screen Mirroring**", "Choose")),
        Device("Android phone", steps = listOf("Swipe down to **quick settings**", "Tap **Smart View**, **Cast** or **Screen share**", "Choose")),
        Device("Windows laptop", steps = listOf("Press **Windows + K**", "Choose")),
        Device("Mac", airplay = true, steps = listOf("Open **Control Centre**", "Click **Screen Mirroring**", "Choose")),
        Device("Any laptop", browser = true, steps = listOf("Press **OK** on the remote", "Open the address shown in the laptop's **browser**", "Type the code and choose what to share")),
    )
    private var current = devices[0]
    private var airplay: String? = null
    private var nsd: NsdManager? = null
    private var search: NsdManager.DiscoveryListener? = null

    /** The name the receiver app gives itself for Miracast. Empty on other projectors. */
    private var miracast = ""

    private fun readName() = Apps.worker.execute {
        val name = try { Runtime.getRuntime().exec(arrayOf("getprop", "persist.miracast.devName")).inputStream.bufferedReader().readText().trim() } catch (_: java.io.IOException) { "" }
        runOnUiThread { if (!isDestroyed && name != miracast) { miracast = name; show() } }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        panes("Share screen")
        devices.forEach { d -> row(d.name, 80, { guest = false; current = d; show() }) { if (d.browser) startActivity(Intent(this, LaptopActivity::class.java)) else receiver() }.apply { addView(label(d.name, 30)) } }
        row("Guest Wi-Fi", 80, { guest = true; show() }) { startActivity(Intent(this, WifiActivity::class.java)) }.apply { addView(label("Guest Wi-Fi", 30)) }
        rows.getChildAt(0).requestFocus()
    }

    private fun receiver() = open("Screen sharing", component("com.android.toofifi", ".ui.activity.MainActivity"),
        component("com.toofifi.miracast", ".ui.MainActivity"), component("com.softwinner.miracastReceiver", ".Miracast"))

    private var guest = false
    private fun showGuest() {
        val p = Personal.prefs(this); val name = p.getString("wifi", "")!!
        if (name.isEmpty()) return explain("Make a card that lets guests join your Wi-Fi with their phone's camera, so they can share their screen.\n\nPress OK to type the Wi-Fi name and password. They stay on this projector.")
        detail.put(QrView(this, Qr.wifi(name, p.getString("wifiPassword", "")!!), "QR code to join $name"), 48, 44, 360, 360)
        detail.put(text(this, "Join", 28, 400, SOFT), 440, 60, 220, WRAP)
        detail.put(text(this, name, 40, 650).apply { maxLines = 4 }, 440, 98, 220, WRAP)
        detail.put(text(this, "Scan with a phone's camera, then share your screen.\nAnyone who can see this code can join. OK changes it.", 26, 400, SOFT).apply { setLineSpacing(0f, 1.25f) }, 48, 440, 600, WRAP)
    }

    private fun show() {
        detail.removeAllViews()
        if (guest) return showGuest()
        var y = 44
        val name = (if (current.airplay) airplay else null) ?: miracast
        current.steps.map { if (it == "Choose" && name.isEmpty()) "Choose the projector" else it }.forEachIndexed { i, s ->
            detail.put(text(this, "${i + 1}", 28, 600).apply { gravity = Gravity.CENTER; background = rounded(CHIP, 26) }, 48, y, 52, 52)
            val t = text(this, rich(s), 34).apply { gravity = Gravity.CENTER_VERTICAL; setLineSpacing(0f, 1.15f); minHeight = Ui.px(52) }
            detail.put(t, 124, y, 524, WRAP)
            t.measure(android.view.View.MeasureSpec.makeMeasureSpec(Ui.px(524), android.view.View.MeasureSpec.EXACTLY), 0)
            y += (t.measuredHeight * 52f / Ui.px(52)).toInt() + 30
        }
        // Large, so guests can match it with the list on their own device.
        if (!current.browser && name.isNotEmpty()) detail.put(text(this, name, 52, 650).apply { maxLines = 2 }, 124, y - 14, 540, WRAP)
        val hint = if (!onWifi()) "**The projector is not on Wi-Fi.** Connect it in Settings first."
            else if (current.browser) "Also for Linux and Chromebook.\nNothing to install."
            else "Use the same Wi-Fi on both.\nProjector not in the list? Press OK."
        detail.put(text(this, rich(hint), 26, 400, SOFT).apply { setLineSpacing(0f, 1.25f) }, 48, 510, 600, WRAP)
    }

    private fun onWifi(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    override fun onStart() {
        super.onStart()
        readName()
        network.start()
    }

    private val network = NetworkWatch(this) { show(); if (search == null && onWifi()) findName() }

    private fun findName() {
        // The receiver picks its own name, so ask the network which AirPlay device is this projector.
        val manager = getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
        nsd = manager
        search = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(s: NsdServiceInfo) { resolve(manager, s, 3) }
            override fun onServiceLost(s: NsdServiceInfo) {}
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onStartDiscoveryFailed(t: String, e: Int) { search = null }
            override fun onStopDiscoveryFailed(t: String, e: Int) {}
        }.also { manager.discoverServices("_airplay._tcp", NsdManager.PROTOCOL_DNS_SD, it) }
    }

    private fun resolve(m: NsdManager, s: NsdServiceInfo, tries: Int) {
        m.resolveService(s, object : NsdManager.ResolveListener {
            override fun onServiceResolved(r: NsdServiceInfo) {
                if (isMine(r.host)) runOnUiThread { if (!isDestroyed) { airplay = s.serviceName; show() } }
            }
            // Android resolves one service at a time.
            override fun onResolveFailed(r: NsdServiceInfo, e: Int) {
                if (e == NsdManager.FAILURE_ALREADY_ACTIVE && tries > 0) stage.postDelayed({ if (!isDestroyed) resolve(m, s, tries - 1) }, 700)
            }
        })
    }

    private fun isMine(host: InetAddress?) = host != null && try { java.net.NetworkInterface.getByInetAddress(host) != null } catch (_: java.net.SocketException) { false }

    override fun onStop() {
        network.stop()
        search?.let { try { nsd?.stopServiceDiscovery(it) } catch (_: IllegalArgumentException) { } }
        search = null
        super.onStop()
    }
}
