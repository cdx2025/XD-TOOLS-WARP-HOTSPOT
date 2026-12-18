package io.github.georgexie2333.usque.hotspot

import java.util.concurrent.atomic.AtomicReference

internal object HotspotBridge {
    data class VpnSnapshot(
        val active: Boolean,
        val tunnelInterfaceHint: String? = null,
        val dnsIpv4: String? = null,
        val dnsIpv6: String? = null,
    )

    private val vpn = AtomicReference(VpnSnapshot(active = false))

    fun publishVpn(snapshot: VpnSnapshot) {
        vpn.set(snapshot)
    }

    fun vpn(): VpnSnapshot = vpn.get()
}
