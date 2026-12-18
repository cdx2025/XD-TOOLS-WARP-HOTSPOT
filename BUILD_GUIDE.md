# BUILD_GUIDE — XD-TOOLS WARP HOTSPOT

## What this is
This repository is based on the original Usque app (Flutter + Rust WARP/MASQUE engine) with an integrated Android VPN Hotspot control module.

- Base VPN engine/UI: Usque (`apps/usque_gui` + Rust crates)
- Hotspot integration: Android Kotlin module under `apps/usque_gui/android/app/src/main/kotlin/io/github/georgexie2333/usque/hotspot/`
- Modes:
  - **ROOT mode (main)**: applies iptables forwarding/NAT/DNS DNAT rules for detected hotspot/tether downstream interfaces to the active Usque VPN tunnel (`tun*`).
  - **NON-ROOT mode (best-effort)**: does **not** claim to route system tether traffic through VPN. Shows limitation warnings.

## Prerequisites (local build)
- Linux/macOS/Windows (PowerShell for Usque Rust Android build script)
- JDK 17+
- Flutter SDK 3.44.7 (commit `84fc5cbb223bc12f83d65b647ff8a56caf779ffd`, pinned by the CI workflow to match Gradle lock metadata)
- Android SDK:
  - platform-tools
  - build-tools 36.0.0
  - platforms;android-36 (or matching installed SDK)
  - Android NDK 29.0.14206865
  - CMake 3.22.1
- Rust stable + Android targets:
  - `aarch64-linux-android`
  - `armv7-linux-androideabi`
  - `x86_64-linux-android`
  - `i686-linux-android`
- `cargo-ndk` (`cargo install cargo-ndk --locked`)
- For ROOT hotspot testing: rooted Android device + `su` + iptables support.

## Local build (Android APK)
```bash
# from repo root
export ANDROID_HOME=/path/to/android-sdk
export ANDROID_NDK_HOME=$ANDROID_HOME/ndk/29.0.14206865

rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android
cargo install cargo-ndk --locked

cd apps/usque_gui
flutter pub get
flutter build apk --release
```

Output APK:
- `apps/usque_gui/build/app/outputs/flutter-apk/app-release.apk`

Copy as deliverable name:
```bash
cp build/app/outputs/flutter-apk/app-release.apk ../../build.apk
```

## GitHub Actions build (recommended when local toolchain is missing)
Workflow: `.github/workflows/build-xdtools.yml`

It installs Java/Android SDK/Flutter/Rust/cargo-ndk, builds release APK, and uploads artifacts:
- `build.apk`
- `source.zip`

Trigger via **Actions > Build XD-TOOLS WARP HOTSPOT > Run workflow**.

## Notes
- This project keeps Usque's original Rust/JNI VPN engine; Android Gradle invokes `tool/build_android_rust.ps1`.
- VPN Hotspot ROOT mode uses shell `su` + `iptables/ip6tables` commands. It is device-dependent and must be validated on real rooted devices.
- No fake/simulated VPN engine is included.
