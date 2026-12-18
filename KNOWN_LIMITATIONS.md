# KNOWN_LIMITATIONS — XD-TOOLS WARP HOTSPOT

## Non-root tethering limitation (important)
- **NON-ROOT mode is best-effort only and NOT guaranteed.**
- Android generally restricts apps from routing system tether/hotspot client traffic through another app's VPN without privileged/system-level control.
- Therefore NON-ROOT mode does **not** claim full hotspot VPN protection, and may leak DNS/IP or fail to route client traffic on many devices/OEM ROMs.
- Use **ROOT mode** for actual VPN sharing.

## Root mode limitations
- Requires working root (`su`) and compatible iptables/ip6tables/netfilter support.
- Hotspot interface names vary by device/OEM/Android version (`wlan1`, `ap0`, `swlan0`, `rndis0`, etc.). Detection is heuristic.
- IPv6 NAT/DNS handling is best-effort; some ROMs/kernels lack full ip6tables NAT support.
- If the user changes hotspot type/interface after rules are applied, rules may need to be re-applied (Stop/Start).
- Root commands can fail on locked-down SELinux/Magisk policy setups.

## VPN/hotspot behavior
- Android allows only one active VPN per user/profile. This integration keeps Usque as the only VPN service.
- If WARP disconnects, hotspot sharing is stopped/cleaned best-effort to reduce leak risk.
- DNS forcing for hotspot clients is implemented in ROOT mode via DNAT to Usque tunnel DNS; effectiveness depends on device firewall/NAT behavior.

## Build/test environment limitations
- The local authoring environment lacked a full Flutter/Android/adb/device toolchain, so the release APK was built and packaged on GitHub Actions instead.
- CI verifies compilation, packaging, signing, and artifact integrity. It does **not** verify real-device hotspot routing or leak prevention.
- On-device WARP/hotspot tests remain required; no fake test results are included.
