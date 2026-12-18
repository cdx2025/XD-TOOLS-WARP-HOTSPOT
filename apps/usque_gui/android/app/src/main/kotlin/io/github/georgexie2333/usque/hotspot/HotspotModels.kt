package io.github.georgexie2333.usque.hotspot

internal enum class HotspotMode(val wire: String) {
    ROOT("root"),
    NON_ROOT("non_root");

    companion object {
        fun parse(value: String?): HotspotMode = entries.firstOrNull { it.wire == value } ?: ROOT
    }
}

internal data class HotspotState(
    val mode: HotspotMode = HotspotMode.ROOT,
    val running: Boolean = false,
    val rootAvailable: Boolean = false,
    val vpnInterface: String? = null,
    val upstreamInterface: String? = null,
    val hotspotInterfaces: List<String> = emptyList(),
    val connectedClients: Int = 0,
    val trafficViaVpn: Boolean = false,
    val warning: String? = null,
    val error: String? = null,
    val lastAction: String? = null,
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "mode" to mode.wire,
        "running" to running,
        "root_available" to rootAvailable,
        "vpn_interface" to vpnInterface,
        "upstream_interface" to upstreamInterface,
        "hotspot_interfaces" to hotspotInterfaces,
        "connected_clients" to connectedClients,
        "traffic_via_vpn" to trafficViaVpn,
        "warning" to warning,
        "error" to error,
        "last_action" to lastAction,
    )
}
