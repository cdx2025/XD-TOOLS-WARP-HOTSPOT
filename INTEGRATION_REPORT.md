# INTEGRATION_REPORT — XD-TOOLS WARP HOTSPOT

## Scope
This integration uses **Usque** as the base application and ports/integrates VPN hotspot control capability inspired by **VPN Hotspot** (root routing model) into the Usque Android host. No APK-to-APK merge was performed.

## Repositories audited
- Usque: `https://github.com/GeorgeXie2333/usque-app` (cloned to `/tmp/opencode/xdtools/usque-app` for audit)
- VPN Hotspot: `https://github.com/mygod/vpnhotspot` (cloned to `/tmp/opencode/xdtools/vpnhotspot` for audit)

## Architecture decision (selected)
### Base (kept)
- Usque Flutter UI (`apps/usque_gui`)
- Usque Rust engine/crates (`crates/*`) and Android JNI bridge
- Existing Usque VPN service: `io.github.georgexie2333.usque.UsqueVpnService`
- Existing WARP registration/connect/reconnect/config/endpoint/SNI/QUIC/HTTP3 logic

### Added
- Android hotspot module:
  - `apps/usque_gui/android/app/src/main/kotlin/io/github/georgexie2333/usque/hotspot/HotspotModels.kt`
  - `HotspotBridge.kt`
  - `RootShell.kt`
  - `RootHotspotManager.kt`
- Flutter bridge + UI:
  - `apps/usque_gui/lib/services/engine_client.dart` (`HotspotClient`, MethodChannel methods)
  - `apps/usque_gui/lib/widgets/hotspot_card.dart`
  - `apps/usque_gui/lib/screens/proxy_screen.dart` (hotspot panel)
  - `apps/usque_gui/lib/state/app_controller.dart` (engine getter)

## Integration points
### Android
- `MainActivity.kt`
  - Creates `RootHotspotManager`
  - Exposes hotspot methods to engine handler
  - Cleans hotspot rules best-effort on destroy
- `AndroidEngineMethodHandler.kt`
  - New MethodChannel commands: `hotspotStatus`, `hotspotStart`, `hotspotStop`, `hotspotOpenSettings`
- `UsqueVpnService.kt`
  - Publishes VPN active/inactive state to hotspot bridge
  - Triggers stale hotspot rule cleanup on disconnect

### Flutter/UI
- Proxy screen now includes a **VPN Hotspot** card:
  - Mode selector: ROOT / NON-ROOT
  - Start/Stop share
  - Root permission status
  - Hotspot running status
  - Connected clients count (best-effort from `ip neigh`/ARP)
  - VPN interface / upstream / downstream interface display
  - Warning/error messages
  - Open hotspot settings button

## Root mode design (main)
When ROOT mode is started:
1. Verifies root (`su`).
2. Detects active Usque VPN tunnel interface (`tun*`).
3. Detects hotspot/tether downstream interfaces (`ap*`, `wlan*ap`, `rndis*`, `bt-pan`, etc.).
4. Applies iptables rules in dedicated chains (`XD_USQUE_FWD`, `XD_USQUE_NAT`, `XD_USQUE_DNS` and IPv6 best-effort chains):
   - Forward downstream -> VPN tunnel
   - Allow established return VPN tunnel -> downstream
   - Drop downstream -> non-VPN forwarding (best-effort leak guard)
   - MASQUERADE via VPN tunnel
   - DNS DNAT (53 tcp/udp) to Usque split DNS (`198.18.0.1`) for hotspot clients
5. On stop/disconnect/cleanup, removes chains/rules.

## Non-root mode design (best-effort)
- Does not claim system tether routing through VPN.
- UI shows explicit limitation warning (DNS/IP leak / routing not guaranteed).
- No fake success state.

## Why not merge two VPN services
Android allows one active VPN per user/profile. Usque's `UsqueVpnService` remains the only `VpnService`. Hotspot sharing is implemented as routing control around the existing Usque VPN tunnel.

## Files changed/added (main)
- Modified: `UsqueVpnService.kt`, `MainActivity.kt`, `AndroidEngineMethodHandler.kt`, `AndroidManifest.xml`, `strings.xml`, `app.dart`, `proxy_screen.dart`, `engine_client.dart`, `app_controller.dart`, l10n files.
- Added: hotspot Kotlin module, `hotspot_card.dart`, workflow, docs.

## Build
- Local build was not possible in the authoring environment (missing Flutter/complete Android SDK/adb), so the build was executed on GitHub Actions.
- `.github/workflows/build-xdtools.yml` ran successfully on `ubuntu-latest`, compiled the Rust JNI engine and Flutter release APK, and uploaded `build.apk` and `source.zip`.
- The downloaded APK passed ZIP integrity checks, contains the Usque native engine libraries, and is signed with the Android v2 signature scheme using the workflow's temporary CI key.
- Runtime hotspot behavior remains unverified on real devices; see `TEST_REPORT.md` and `KNOWN_LIMITATIONS.md`.

## Security/stability notes
- No second VPN engine/service added.
- Root commands are scoped to dedicated chain names and cleaned up on stop/disconnect.
- Root mode is device-dependent; failures are surfaced in UI.
- Non-root mode explicitly marked limited.
