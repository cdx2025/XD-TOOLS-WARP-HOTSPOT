# TEST_REPORT — XD-TOOLS WARP HOTSPOT

## Build verification (actually executed)

The GitHub Actions workflow `.github/workflows/build-xdtools.yml` was executed on a GitHub-hosted `ubuntu-latest` runner (not Termux). The successful run completed every step: checkout, Java 17, Android SDK packages, PowerShell, pinned Flutter 3.44.7, Rust Android targets, `cargo-ndk`, `flutter pub get`, temporary release keystore, `flutter build apk --release`, packaging, and artifact upload.

Artifacts were downloaded from the successful run and verified locally:

- `dist/build.apk`
  - `unzip -tqq`: passed
  - `file`: Android package (APK)
  - APK Signing Block: present, Android v2 signature scheme (`0x7109871a`)
  - Signer certificate subject: `CN=XD-TOOLS WARP HOTSPOT, O=XD-TOOLS, C=ID`
  - Binary manifest: package `io.github.georgexie2333.usque`, `versionName=0.4.0`, `versionCode=33000`, `compileSdkVersion=36`
  - Native engine libraries present: `libusque_android.so` for `arm64-v8a`, `armeabi-v7a`, and `x86_64`
  - Exactly one `UsqueVpnService` is declared in `AndroidManifest.xml`; no second VPN service was added
- `dist/source.zip`
  - `unzip -tqq`: passed
  - Contains the workflow, build/integration/test docs, hotspot Kotlin module, Flutter hotspot UI/bridge files, and the built `dist/build.apk`

Exact file sizes and SHA-256 values for the delivered artifacts are reported alongside the artifact links; they are intentionally not hardcoded in the source tree because each CI run generates a new temporary signing key.

## On-device/runtime status (honest)

No on-device build/install/runtime test was completed in the local authoring environment.

### Environment blocker (actual)
- `flutter`: not installed locally
- Android SDK incomplete locally (missing build-tools/platform-tools/cmdline-tools)
- `adb`: not available locally
- No Android devices/emulators connected locally

Because of this, **no APK install/runtime test was faked**. The CI build verifies compilation and packaging only; it does not prove hotspot routing or leak prevention on a real device.

## Static/sanity checks performed

- Source audit completed for both upstream repos (Usque and VPN Hotspot) by inspecting real source files.
- Source integration implemented in code (not APK merge):
  - Usque remains the base app/engine/UI.
  - Added Android hotspot control module (`RootHotspotManager`) with ROOT/NON-ROOT modes.
  - Added Flutter MethodChannel/UI hotspot panel.
  - Added GitHub Actions build workflow.
- Kotlin compilation succeeded in CI with `allWarningsAsErrors=true`; no checks were disabled to hide errors.

## Not executed (requires real device/build environment)

The following tests were **NOT executed**:

1. Install APK on device.
2. WARP FREE registration.
3. Connect/Disconnect WARP.
4. Internet test on primary device.
5. Enable Wi-Fi hotspot and connect a second device.
6. ROOT-mode client routing through the Usque tunnel.
7. Verify client public IP matches the WARP exit / primary VPN path.
8. DNS/IPv4/IPv6 leak tests on the client.
9. Reconnect and routing cleanup tests.
10. Android compatibility matrix tests.

## Required manual test plan (to run on real devices)

### A. Functional (primary device)
- Install the APK.
- Register WARP FREE.
- Connect WARP; verify internet works.
- Disconnect/reconnect WARP multiple times.

### B. ROOT hotspot mode (primary rooted + secondary client)
- Connect WARP on the primary device.
- Enable the system Wi-Fi hotspot.
- In the app select **ROOT** mode, then press Start Hotspot Share.
- Connect a secondary device to the hotspot.
- Compare primary and secondary public IPs.
- Run DNS leak and IPv4/IPv6 leak checks on the secondary device.
- Stop hotspot share; confirm `XD_USQUE_*` rules/chains are removed.
- Disconnect WARP; confirm no stale rules remain.

### C. NON-ROOT mode
- Select NON-ROOT mode.
- Confirm the UI shows the best-effort/limitation warning.
- Confirm the app does not claim full protection.

### D. Stability
- Toggle hotspot/VPN repeatedly.
- Test airplane mode/network changes where possible.
- Confirm no crash and that original Usque features still work.

## Result summary

- **CI build/package result:** PASSED (GitHub Actions, artifacts uploaded and locally integrity-checked).
- **On-device build/test result:** NOT RUN locally (blocked by missing toolchain/devices).
- **Code integration result:** Implemented in source and compiled successfully in CI; runtime behavior still requires real-device validation.
- **Fake results:** None.
