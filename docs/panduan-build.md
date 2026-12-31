# Panduan Build

## 1. Android Studio
1. Clone repo: `git clone https://github.com/zallxdpe/valkryne-3d.git`
2. `File → Open` folder `valkryne-3d`.
3. Tunggu Gradle Sync (Gradle 8.7, AGP 8.5.2, Kotlin 2.0.21 diunduh otomatis; butuh JDK 17).
4. Pastikan SDK Platform 34 terpasang (`Tools → SDK Manager`). Kalau mau versi lain, ubah `compileSdk` di
   `app/build.gradle` (mis. 33 atau 35) lalu sync ulang.
5. `Build → Build APK(s)`. Output: `app/build/outputs/apk/debug/app-debug.apk`.

## 2. Command line
```bash
gradle assembleDebug          # Gradle 8.7+, JAVA_HOME menunjuk JDK 17
```
Tanpa dependency eksternal — hanya butuh plugin Android & Kotlin (diunduh Gradle).

## 3. Build manual (cara APK di folder apk/ dibuat)
1. Kompilasi Kotlin → `.class`
   ```bash
   kotlinc -no-stdlib -classpath "$ANDROID_JAR:kotlin-stdlib.jar" -d out app/src/main/java/com/yourapp/webtv/*.kt
   ```
   (`kotlinc` versi 2.1.21, `ANDROID_JAR` = `platforms/android-33/android.jar`)
2. `jar cf app-classes.jar -C out .`
3. `d8 --release --min-api 26 --lib android.jar --output dexout app-classes.jar`
4. `aapt2 compile --dir res -o res.zip` lalu
   `aapt2 link -o base.apk -I android.jar --manifest AndroidManifest.xml -R res.zip --version-code 1 --version-name 1.0`
   — manifest manual memuat `package="com.yourapp.webtv"` (manifest repo tidak, karena AGP 8 memakai `namespace`).
5. Tambahkan `classes.dex` ke `base.apk` (zip), lalu
   `zipalign -f 4 base.apk aligned.apk` dan
   `apksigner sign --ks valkryne.keystore --ks-pass pass:valkryne123 --key-pass pass:valkryne123 --ks-key-alias valkryne --out valkryne-3d.apk aligned.apk`.

## 4. Mengganti package / nama app
- `namespace` + `applicationId` di `app/build.gradle` → mis. `com.namamu.game`
- Baris `package com.yourapp.webtv` di 17 file `.kt`
- `android:label` di `AndroidManifest.xml`

## 5. Keystore rilis (disarankan untuk distribusi)
```bash
keytool -genkeypair -v -keystore rilis.keystore -alias valkryne -keyalg RSA -keysize 2048 -validity 10000
```
Lalu di Android Studio: `Build → Generate Signed Bundle / APK`.
