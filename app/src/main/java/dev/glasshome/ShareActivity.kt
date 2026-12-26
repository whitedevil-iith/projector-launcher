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
    private class Device(val name: String, val browser: Boolean = false, val steps: (String?) -> List<String>)
    private val devices = listOf(
        Device("iPhone or iPad") { listOf("Open **Control Centre**", "Tap **Screen Mirroring**", choose(it)) },
        Device("Android phone") { listOf("Swipe down to **quick settings**", "Tap **Smart View**, **Cast** or **Screen share**", choose(null)) },
        Device("Windows laptop") { listOf("Press **Windows + K**", choose(null)) },
        Device("Mac") { listOf("Open **Control Centre**", "Click **Screen Mirroring**", choose(it)) },
        Device("Any laptop", true) { listOf("Press **OK** on the remote", "Open the address shown in the laptop's **browser**", "Type the code and choose what to share") },
    )
    private var current = devices[0]
    private var airplay: String? = null
    private var nsd: NsdManager? = null
    private var search: NsdManager.DiscoveryListener? = null

    private fun choose(name: String?) = if (name == null) "Choose the projector" else "Choose **$name**"

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        panes("Share screen")
        devices.forEach { d -> row(d.name, 80, { current = d; show() }) { if (d.browser) startActivity(Intent(this, LaptopActivity::class.java)) else receiver() }.apply { addView(label(d.name, 30)) } }
        rows.getChildAt(0).requestFocus()
    }

    private fun receiver() = open("Screen sharing", component("com.android.toofifi", ".ui.activity.MainActivity"),
        component("com.toofifi.miracast", ".ui.MainActivity"), component("com.softwinner.miracastReceiver", ".Miracast"))

    private fun show() {
        detail.removeAllViews()
        var y = 44
        current.steps(airplay).forEachIndexed { i, s ->
            detail.put(text(this, "${i + 1}", 28, 600).apply { gravity = Gravity.CENTER; background = rounded(CHIP, 26) }, 48, y, 52, 52)
            val t = text(this, rich(s), 34).apply { gravity = Gravity.CENTER_VERTICAL; setLineSpacing(0f, 1.15f); minHeight = Ui.px(52) }
            detail.put(t, 124, y, 524, WRAP)
            t.measure(android.view.View.MeasureSpec.makeMeasureSpec(Ui.px(524), android.view.View.MeasureSpec.EXACTLY), 0)
            y += (t.measuredHeight * 52f / Ui.px(52)).toInt() + 30
        }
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
