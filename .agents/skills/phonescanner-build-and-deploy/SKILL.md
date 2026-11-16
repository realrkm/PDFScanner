---
name: phonescanner-build-and-deploy
description: >-
  Build, unit-test, package, and install the PhoneScanner Android app on a
  connected device. Use whenever modifying code, verifying changes, or
  deploying the APK to an Android phone via adb.
---

# PhoneScanner Build, Test, and Deploy

## Environment & Toolchain

- **JDK**: Gradle 8.13 + AGP 8.9.1 requires **JDK 17** (`org.gradle.java.home=C:\\Program Files\\Java\\jdk-17` is set in `gradle.properties`). Do not run Gradle with JDK 27+.
- **SDK**: `compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`.
- **Android SDK Path**: Configured in `local.properties` (`sdk.dir=C\:\\Users\\ADMIN\\AppData\\Local\\Android\\Sdk`).

## Standard Verification Commands (PowerShell)

Run unit tests and build the debug APK:

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
.\gradlew.bat testDebugUnitTest assembleDebug
```

- Output APK: `app\build\outputs\apk\debug\app-debug.apk`
- Unit tests live in `app\src\test\java\com\phonescanner\app\`.

## Installing & Launching on an Attached Phone

1. Check connected devices:
   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" devices -l
   ```
2. Install the debug APK (replace `<serial>` if multiple devices are attached):
   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" -s <serial> install -r "app\build\outputs\apk\debug\app-debug.apk"
   ```
3. Launch the app:
   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" -s <serial> shell am start -n com.phonescanner.app/.MainActivity
   ```

## Troubleshooting

- **`adb devices` is empty**: Verify USB debugging is enabled on the phone, a data-capable USB cable is used, and the "Allow USB debugging" prompt is accepted.
- **Gradle JVM error**: Ensure `JAVA_HOME` points to `C:\Program Files\Java\jdk-17`.
