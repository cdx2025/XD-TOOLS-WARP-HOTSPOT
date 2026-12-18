package io.github.georgexie2333.usque.hotspot

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.net.ConnectivityManager
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

internal class RootHotspotManager(private val context: Context) {
    companion object {
        fun cleanupStaleRulesBestEffort() {
            runCatching {
                RootShell.runScript("""
set +e
iptables -D FORWARD -j XD_USQUE_FWD 2>/dev/null
iptables -F XD_USQUE_FWD 2>/dev/null
iptables -X XD_USQUE_FWD 2>/dev/null
iptables -t nat -D POSTROUTING -j XD_USQUE_NAT 2>/dev/null
iptables -t nat -F XD_USQUE_NAT 2>/dev/null
iptables -t nat -X XD_USQUE_NAT 2>/dev/null
iptables -t nat -D PREROUTING -j XD_USQUE_DNS 2>/dev/null
iptables -t nat -F XD_USQUE_DNS 2>/dev/null
iptables -t nat -X XD_USQUE_DNS 2>/dev/null
ip6tables -D FORWARD -j XD_USQUE_FWD6 2>/dev/null
ip6tables -F XD_USQUE_FWD6 2>/dev/null
ip6tables -X XD_USQUE_FWD6 2>/dev/null
ip6tables -t nat -D POSTROUTING -j XD_USQUE_NAT6 2>/dev/null
ip6tables -t nat -F XD_USQUE_NAT6 2>/dev/null
ip6tables -t nat -X XD_USQUE_NAT6 2>/dev/null
""".trimIndent(), 8000)
            }
        }
    }
    private val executor = Executors.newSingleThreadExecutor { Thread(it, "xdtools-hotspot").apply { isDaemon = true } }
    private val state = AtomicReference(HotspotState())
    @Volatile private var lastRules: Rules? = null

    private data class Rules(
        val vpnIf: String,
        val downstreams: List<String>,
        val dnsIpv4: String?,
        val dnsIpv6: String?,
    )

    fun getState(refresh: Boolean = false): HotspotState {
        if (refresh) {
            val current = state.get()
            val root = RootShell.isAvailable()
            val vpnIf = detectVpnInterface()
            val running = lastRules != null && vpnIf != null
            val clients = if (running) countClients(lastRules?.downstreams.orEmpty()) else 0
            if (lastRules != null && vpnIf == null) {
                // VPN dropped; clean stale rules best-effort.
                stopInternal()
            }
            val next = current.copy(
                rootAvailable = root,
                running = running && lastRules != null,
                connectedClients = if (running && lastRules != null) clients else 0,
                vpnInterface = vpnIf,
                upstreamInterface = detectUpstreamInterface(),
                trafficViaVpn = running && lastRules != null,
                warning = warningFor(current.mode, root),
                error = when {
                    !root && current.mode == HotspotMode.ROOT -> "Root access is required for ROOT mode."
                    lastRules == null -> current.error
                    else -> current.error
                },
            )
            state.set(next)
        }
        return state.get()
    }

    fun start(mode: HotspotMode, callback: (HotspotState) -> Unit) {
        executor.execute {
            val rootAvailable = RootShell.isAvailable()
            val base = state.get().copy(mode = mode, rootAvailable = rootAvailable, lastAction = "start", error = null)
            val vpnIfNow = detectVpnInterface()
            if (vpnIfNow == null) {
                val next = base.copy(running = false, trafficViaVpn = false, vpnInterface = null, upstreamInterface = detectUpstreamInterface(), warning = warningFor(mode, rootAvailable), error = "Connect Usque WARP VPN first (no VPN tunnel interface detected).")
                state.set(next); callback(next); return@execute
            }
            if (mode == HotspotMode.NON_ROOT) {
                val next = base.copy(
                    running = false,
                    trafficViaVpn = false,
                    vpnInterface = vpnIfNow,
                    upstreamInterface = detectUpstreamInterface(),
                    warning = "NON-ROOT mode is best-effort only. Android may block system tether routing through VPN; DNS/IP leak protection is NOT guaranteed. Use ROOT mode for reliable sharing.",
                    error = "Non-root system tether routing cannot be guaranteed on Android without root. Enable hotspot manually only for best-effort use; for real VPN sharing use ROOT mode."
                )
                state.set(next); callback(next); return@execute
            }
            if (!rootAvailable) {
                val next = base.copy(running = false, trafficViaVpn = false, warning = warningFor(mode, false), error = "Root access denied/unavailable. Grant root permission or use NON-ROOT mode (limited).")
                state.set(next); callback(next); return@execute
            }
            val vpnIf = vpnIfNow
            if (vpnIf == null) {
                val next = base.copy(running = false, warning = warningFor(mode, true), error = "Could not detect Usque VPN interface (tun). Ensure WARP is connected.")
                state.set(next); callback(next); return@execute
            }
            val downstreams = detectHotspotInterfaces().filter { it != vpnIf }
            if (downstreams.isEmpty()) {
                val next = base.copy(running = false, vpnInterface = vpnIf, upstreamInterface = detectUpstreamInterface(), warning = warningFor(mode, true), error = "No active hotspot/tether interface found. Turn on Wi-Fi Hotspot first, then press Start.")
                state.set(next); callback(next); return@execute
            }
            val rules = Rules(vpnIf, downstreams, "198.18.0.1", "fd00::1")
            stopInternal() // cleanup stale
            val result = applyRules(rules)
            val running = result.ok
            val next = base.copy(
                running = running,
                rootAvailable = true,
                vpnInterface = vpnIf,
                upstreamInterface = detectUpstreamInterface(),
                hotspotInterfaces = downstreams,
                connectedClients = countClients(downstreams),
                trafficViaVpn = running,
                warning = warningFor(mode, true),
                error = if (running) null else "Failed to apply root routing rules: ${result.output.take(300)}",
            )
            if (running) lastRules = rules else lastRules = null
            state.set(next); callback(next)
        }
    }

    fun stop(callback: (HotspotState) -> Unit) {
        executor.execute {
            val err = stopInternal()
            val next = state.get().copy(
                running = false,
                trafficViaVpn = false,
                connectedClients = 0,
                hotspotInterfaces = emptyList(),
                vpnInterface = detectVpnInterface(),
                upstreamInterface = detectUpstreamInterface(),
                rootAvailable = RootShell.isAvailable(),
                warning = warningFor(state.get().mode, RootShell.isAvailable()),
                error = err,
                lastAction = "stop",
            )
            state.set(next); callback(next)
        }
    }

    fun status(callback: (HotspotState) -> Unit) {
        executor.execute { callback(getState(refresh = true)) }
    }

    fun openHotspotSettings() {
        val intents = listOf(
            Intent("android.settings.TETHER_SETTINGS"),
            Intent(Settings.ACTION_WIRELESS_SETTINGS),
        )
        for (intent in intents) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try { context.startActivity(intent); return } catch (_: Exception) {}
        }
    }

    private fun warningFor(mode: HotspotMode, rootAvailable: Boolean): String = when (mode) {
        HotspotMode.ROOT -> if (rootAvailable)
            "ROOT mode: applies iptables forwarding/NAT for hotspot clients through Usque VPN. Rules are removed on Stop."
        else "ROOT mode selected but root is unavailable."
        HotspotMode.NON_ROOT -> "NON-ROOT mode is best-effort only and may leak DNS/IP or fail to route tether traffic on many devices. No full protection claim."
    }

    private fun stopInternal(): String? {
        val rules = lastRules
        val script = buildString {
            appendLine("set +e")
            if (rules != null) append(removeRulesScript(rules))
            // generic cleanup for our chain markers
            appendLine("iptables -D FORWARD -j XD_USQUE_FWD 2>/dev/null")
            appendLine("iptables -F XD_USQUE_FWD 2>/dev/null")
            appendLine("iptables -X XD_USQUE_FWD 2>/dev/null")
            appendLine("iptables -t nat -D POSTROUTING -j XD_USQUE_NAT 2>/dev/null")
            appendLine("iptables -t nat -F XD_USQUE_NAT 2>/dev/null")
            appendLine("iptables -t nat -X XD_USQUE_NAT 2>/dev/null")
            appendLine("iptables -t nat -D PREROUTING -j XD_USQUE_DNS 2>/dev/null")
            appendLine("iptables -t nat -F XD_USQUE_DNS 2>/dev/null")
            appendLine("iptables -t nat -X XD_USQUE_DNS 2>/dev/null")
            appendLine("ip6tables -D FORWARD -j XD_USQUE_FWD6 2>/dev/null")
            appendLine("ip6tables -F XD_USQUE_FWD6 2>/dev/null")
            appendLine("ip6tables -X XD_USQUE_FWD6 2>/dev/null")
            appendLine("ip6tables -t nat -D POSTROUTING -j XD_USQUE_NAT6 2>/dev/null")
            appendLine("ip6tables -t nat -F XD_USQUE_NAT6 2>/dev/null")
            appendLine("ip6tables -t nat -X XD_USQUE_NAT6 2>/dev/null")
        }
        val result = RootShell.runScript(script, 12000)
        lastRules = null
        return if (result.ok || result.output.isBlank()) null else result.output.take(300)
    }

    private fun applyRules(rules: Rules): RootShell.Result {
        val s = StringBuilder()
        s.appendLine("set -e")
        s.appendLine("echo 1 > /proc/sys/net/ipv4/ip_forward 2>/dev/null || true")
        s.appendLine("echo 1 > /proc/sys/net/ipv6/conf/all/forwarding 2>/dev/null || true")
        s.appendLine("iptables -N XD_USQUE_FWD 2>/dev/null || iptables -F XD_USQUE_FWD")
        s.appendLine("iptables -t nat -N XD_USQUE_NAT 2>/dev/null || iptables -t nat -F XD_USQUE_NAT")
        s.appendLine("iptables -t nat -N XD_USQUE_DNS 2>/dev/null || iptables -t nat -F XD_USQUE_DNS")
        s.appendLine("iptables -C FORWARD -j XD_USQUE_FWD 2>/dev/null || iptables -I FORWARD 1 -j XD_USQUE_FWD")
        s.appendLine("iptables -t nat -C POSTROUTING -j XD_USQUE_NAT 2>/dev/null || iptables -t nat -I POSTROUTING 1 -j XD_USQUE_NAT")
        s.appendLine("iptables -t nat -C PREROUTING -j XD_USQUE_DNS 2>/dev/null || iptables -t nat -I PREROUTING 1 -j XD_USQUE_DNS")
        for (down in rules.downstreams.distinct()) {
            val d = shQuote(down)
            val v = shQuote(rules.vpnIf)
            s.appendLine("iptables -A XD_USQUE_FWD -i $d -o $v -j ACCEPT")
            s.appendLine("iptables -A XD_USQUE_FWD -i $v -o $d -m state --state RELATED,ESTABLISHED -j ACCEPT")
            // Prevent hotspot clients from bypassing VPN when share is active (best-effort; does not alter global policy).
            s.appendLine("iptables -A XD_USQUE_FWD -i $d ! -o $v -j DROP")
            s.appendLine("iptables -t nat -A XD_USQUE_NAT -o $v -j MASQUERADE")
            val dns = rules.dnsIpv4 ?: "198.18.0.1"
            s.appendLine("iptables -t nat -A XD_USQUE_DNS -i $d -p udp --dport 53 -j DNAT --to-destination ${shQuote(dns)}:53")
            s.appendLine("iptables -t nat -A XD_USQUE_DNS -i $d -p tcp --dport 53 -j DNAT --to-destination ${shQuote(dns)}:53")
        }
        // IPv6 best-effort (NAT may be unavailable; try nat then skip)
        s.appendLine("if command -v ip6tables >/dev/null 2>&1; then")
        s.appendLine("  ip6tables -N XD_USQUE_FWD6 2>/dev/null || ip6tables -F XD_USQUE_FWD6")
        s.appendLine("  ip6tables -C FORWARD -j XD_USQUE_FWD6 2>/dev/null || ip6tables -I FORWARD 1 -j XD_USQUE_FWD6")
        for (down in rules.downstreams.distinct()) {
            val d = shQuote(down); val v = shQuote(rules.vpnIf)
            s.appendLine("  ip6tables -A XD_USQUE_FWD6 -i $d -o $v -j ACCEPT")
            s.appendLine("  ip6tables -A XD_USQUE_FWD6 -i $v -o $d -m state --state RELATED,ESTABLISHED -j ACCEPT")
        }
        s.appendLine("  ip6tables -t nat -N XD_USQUE_NAT6 2>/dev/null || ip6tables -t nat -F XD_USQUE_NAT6 || true")
        s.appendLine("  ip6tables -t nat -C POSTROUTING -j XD_USQUE_NAT6 2>/dev/null || ip6tables -t nat -I POSTROUTING 1 -j XD_USQUE_NAT6 2>/dev/null || true")
        for (down in rules.downstreams.distinct()) {
            val d = shQuote(down); val v = shQuote(rules.vpnIf)
            s.appendLine("  ip6tables -t nat -A XD_USQUE_NAT6 -o $v -j MASQUERADE 2>/dev/null || true")
        }
        s.appendLine("fi")
        s.appendLine("echo OK")
        return RootShell.runScript(s.toString(), 15000)
    }

    private fun removeRulesScript(rules: Rules): String = buildString {
        appendLine("iptables -D FORWARD -j XD_USQUE_FWD 2>/dev/null || true")
        appendLine("iptables -t nat -D POSTROUTING -j XD_USQUE_NAT 2>/dev/null || true")
        appendLine("iptables -t nat -D PREROUTING -j XD_USQUE_DNS 2>/dev/null || true")
        appendLine("iptables -F XD_USQUE_FWD 2>/dev/null || true")
        appendLine("iptables -F XD_USQUE_NAT 2>/dev/null || true")
        appendLine("iptables -F XD_USQUE_DNS 2>/dev/null || true")
        appendLine("ip6tables -D FORWARD -j XD_USQUE_FWD6 2>/dev/null || true")
        appendLine("ip6tables -t nat -D POSTROUTING -j XD_USQUE_NAT6 2>/dev/null || true")
        appendLine("ip6tables -F XD_USQUE_FWD6 2>/dev/null || true")
        appendLine("ip6tables -t nat -F XD_USQUE_NAT6 2>/dev/null || true")
    }

    private fun detectVpnInterface(): String? {
        // Prefer active tun interface with inet address. Usque uses VPN TUN.
        val out = RootShell.run("ip -o link show 2>/dev/null || true").output
        val tun = out.lineSequence().mapNotNull {
            val m = Regex("^\\d+:\\s+([^:]+):").find(it.trim())?.groupValues?.get(1)
            m
        }.firstOrNull { it.startsWith("tun") || it.startsWith("utun") }
        if (tun != null) return tun
        // fallback: non-root best effort from /sys
        val sysTun = File("/sys/class/net").listFiles()?.map { it.name }?.firstOrNull { it.startsWith("tun") }
        return sysTun
    }

    private fun detectUpstreamInterface(): String? {
        val routes = RootShell.run("ip route get 1.1.1.1 2>/dev/null || ip route show default 2>/dev/null || true").output
        val m = Regex("\\bdev\\s+([A-Za-z0-9_.-]+)").find(routes)
        return m?.groupValues?.get(1)
    }

    private fun detectHotspotInterfaces(): List<String> {
        val names = mutableSetOf<String>()
        val link = RootShell.run("ip -o link show 2>/dev/null || true").output
        link.lineSequence().forEach { line ->
            val name = Regex("^\\d+:\\s+([^:]+):").find(line.trim())?.groupValues?.get(1) ?: return@forEach
            val lower = name.lowercase()
            if (lower.startsWith("wlan") && lower.contains("ap")) names += name
            if (lower.startsWith("ap")) names += name
            if (lower.startsWith("swlan")) names += name
            if (lower.startsWith("softap")) names += name
            if (lower.startsWith("rndis")) names += name
            if (lower.startsWith("usb")) names += name
            if (lower.startsWith("ncm")) names += name
            if (lower.startsWith("bt-pan") || lower.startsWith("bnep")) names += name
            if (lower.startsWith("eth") && lower != "eth0") names += name
        }
        // Also include wifi p2p interface if present and UP with IPv4
        File("/sys/class/net").listFiles()?.forEach { f ->
            val n = f.name.lowercase()
            if (n.startsWith("p2p")) names += f.name
        }
        // Keep only interfaces that exist
        return names.filter { File("/sys/class/net/$it").exists() }.sorted()
    }

    private fun countClients(downs: List<String>): Int {
        if (downs.isEmpty()) return 0
        val neigh = RootShell.run("ip neigh show 2>/dev/null || true").output
        var count = 0
        neigh.lineSequence().forEach { line ->
            val parts = line.trim().split(Regex("\\s+"))
            val devIdx = parts.indexOf("dev")
            if (devIdx >= 0 && devIdx + 1 < parts.size) {
                val dev = parts[devIdx + 1]
                if (dev in downs && (line.contains("REACHABLE") || line.contains("DELAY") || line.contains("STALE") || line.contains("PROBE"))) {
                    count++
                }
            }
        }
        if (count > 0) return count
        // Fallback: arp
        val arp = runCatching { File("/proc/net/arp").readText() }.getOrDefault("")
        arp.lineSequence().drop(1).forEach { line ->
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size >= 6) {
                val dev = parts.last()
                val flags = parts[2]
                if (dev in downs && flags != "0x0") count++
            }
        }
        return count
    }

    private fun shQuote(v: String): String = "'" + v.replace("'", "'\\''") + "'"
}
