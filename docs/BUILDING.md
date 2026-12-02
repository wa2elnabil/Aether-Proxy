# Building

## Standard host (x86_64 Linux, Windows, macOS)

1. Install JDK 17.
2. Install Android SDK platform 35 and build-tools 34.0.0.
3. Copy `sdk.properties.example` to `local.properties` and set `sdk.dir`.
4. Fetch the pinned native artifacts (required; they are not committed):

```bash
./scripts/fetch-native-libs.sh
```

5. Build and test:

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

Android Studio can import the root `build.gradle.kts` directly. Run the fetch script once before the
first Gradle sync, otherwise `app/libs/libXray.aar` will be missing.

The release APK is written to `app/build/outputs/apk/release/`. Sign it with your own keystore; do not
commit signing material.

## Native dependencies

The source repository intentionally excludes:

- `app/libs/libXray.aar` — 51 MB, MIT libXray wrapper + MPL-2.0 Xray-core
- `app/src/main/jniLibs/<abi>/libhev-socks5-tunnel.so` — MIT

`./scripts/fetch-native-libs.sh` downloads the exact upstream releases and verifies SHA-256:

- libXray `v26.11.9` → `app/libs/libXray.aar`
- hev-socks5-tunnel `2.20.0` → four ABI directories

To rebuild from source instead:

```bash
./scripts/fetch-native-libs.sh --from-source
```

Requirements for source builds:

- Go 1.27.x and gomobile (`go install golang.org/x/mobile/cmd/gomobile@latest && gomobile init`)
- Python 3, git
- Android NDK 27+ (`ANDROID_NDK_HOME`, or an NDK installed under `ANDROID_HOME/ndk`)

The script builds hev with `APP_PLATFORM=android-21`. The default prebuilt hev artifact is compiled
against API 29; use `--from-source` if you need verified Android 5.0 runtime support.

### Why no libHysteria2?

Hysteria2 is handled by Xray-core's native `hysteria` outbound through libXray. A second Go-based
library in the same `:vpn` process would embed a second Go runtime, which is unsupported and can crash
at load time. There is also no sing-box dependency in this project. See `NOTICE`.

## arm64 Linux hosts

Google ships the Android SDK build tools (`aapt2`, `aidl`, `zipalign`) as **x86_64 ELF binaries**. On an
arm64 host they fail with `Exec format error` unless an x86_64 user-mode emulator is available. This is
an SDK/toolchain limitation, not a project issue.

The original build used:

- `qemu-user-static` + amd64 `libc6`/`libstdc++6`/`zlib1g`
- wrapper scripts for `aidl`, `aapt2`, `aapt`, `zipalign` that exec
  `qemu-x86_64-static -L /usr/x86_64-linux-gnu <tool>.real "$@"`
- `android.aapt2FromMavenOverride=/opt/android-sdk/build-tools/34.0.0/aapt2` in
  `~/.gradle/gradle.properties`, because AGP otherwise downloads its own x86_64 AAPT2 artifact.

Use a real x86_64 CI runner for reproducible release builds.

## ABI size

The APK is universal and includes all four ABIs because libXray carries a Go runtime per ABI. For
smaller distribution artifacts, enable ABI splits:

```kotlin
android {
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            isUniversalApk = false
        }
    }
}
```

The arm64-only APK is roughly 42 MB.
