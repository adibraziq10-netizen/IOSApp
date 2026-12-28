# iOSify for Android

iOSify is an Android keyboard with an iOS-inspired interface. The Android UI and
InputMethodService are written in Kotlin; text-processing primitives are being
moved into a small Rust native library.

## Architecture

- **Kotlin / Jetpack Compose:** app screens, keyboard UI, Android input APIs,
  clipboard, emoji picker, preferences and accessibility integration.
- **Rust:** local autocorrection and prefix-based word suggestions, exposed to
  Kotlin through JNI.
- **JNI bridge:** the app falls back to Kotlin if the native library cannot load.
- **No network dependency:** the Rust text engine runs locally on-device.

## Build on GitHub (phone-friendly)

1. Open the repository's **Actions** tab.
2. Select the latest **Build iOSify APK** run.
3. Wait for the green success check.
4. Open the run and download the `iOSify-debug-apk` artifact.
5. Extract the ZIP and install `app-debug.apk`.

GitHub Actions builds Rust libraries for Android ARM64, ARMv7 and x86_64, then
packages them into the debug APK.

## Local development requirements

- JDK 17 and Gradle 8.9
- Android SDK 35 and Android NDK 27.2.12479018
- Rust stable and cargo-ndk
- Rust Android targets: `aarch64-linux-android`,
  `armv7-linux-androideabi`, and `x86_64-linux-android`

Build the native library from the repository root:

```bash
cd rust
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o ../app/src/main/jniLibs build --release
cd ..
gradle --no-daemon :app:assembleDebug
```

Run Rust unit tests on a host machine with:

```bash
cargo test --manifest-path rust/Cargo.toml
```

## Notes

- Rust is used for the text engine, not for Android's platform keyboard APIs.
  Android still requires the Kotlin/Java bridge for InputMethodService.
- This is a debug build workflow, not a Play Store release pipeline.
- No Apple proprietary fonts or emoji artwork are bundled.
