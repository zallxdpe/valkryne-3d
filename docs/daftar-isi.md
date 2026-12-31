# Daftar Isi Repo Valkryne 3D

## Akar repo
| File | Keterangan |
|---|---|
| `README.md` | Fitur, kontrol, pengaturan grafik, cara build & install |
| `LICENSE` | MIT |
| `settings.gradle` | Nama proyek + repo plugin |
| `build.gradle` | Plugin AGP 8.5.2 & Kotlin 2.0.21 |
| `gradle.properties`, `gradle/wrapper/gradle-wrapper.properties` | Konfigurasi Gradle 8.7 |
| `.gitignore` | Mengabaikan build/, .gradle/, local.properties; APK di `apk/` tetap masuk |

## `app/`
| File | Keterangan |
|---|---|
| `app/build.gradle` | namespace/applicationId `com.yourapp.webtv`, minSdk 26, targetSdk 33, compileSdk 34, tanpa dependency eksternal |
| `app/proguard-rules.pro` | Kosong (minify nonaktif) |
| `app/src/main/AndroidManifest.xml` | Valkryne, lanskap, theme fullscreen, tanpa izin |
| `app/src/main/res/mipmap-*/ic_launcher.png` | Ikon launcher (mdpi–xxxhdpi) |

### `app/src/main/java/com/yourapp/webtv/` (17 file)
| File | Baris | Isi |
|---|---|---|
| `MainActivity.kt` | ±75 | Activity: FrameLayout → GlView + GameView overlay, immersive fullscreen, simpan saat pause |
| `GlView.kt` | ±30 | GLSurfaceView EGL 2.0 |
| `GlRenderer.kt` | ±890 | Renderer 3D: shader, shadow, bloom, god rays, langit, chunk, FPS throttle |
| `GlWorld.kt` | ±325 | MeshBuilder, Vtx, GlChunk, GlWorld (mesh dunia + awan) |
| `GlModels.kt` | ±367 | Model kubus pemain/monster/NPC/peti/proyektil/partikel |
| `Mat4.kt` | ±149 | Matriks 4×4 + `Cam3D` |
| `GameView.kt` | ±1960 | Custom View: layar, HUD, joystick, tombol, sentuhan, kamera, menu |
| `GameState.kt` | ±720 | State dunia, NPC, peti, save/load, interaksi, efek |
| `WorldMap.kt` | ±185 | Peta 120×90, tile, NPC |
| `Player.kt` | ±230 | Data pemain: stat, inventory, equipment, pusaka, kunci |
| `Roles.kt` | ±103 | Role, Tier, Specials |
| `Enemy.kt` | ±149 | 21 monster + AI |
| `Battle.kt` | ±465 | Serangan, proyektil, damage, EXP/level, drop |
| `Fishing.kt` | ±83 | Mini-game mancing |
| `Fish.kt` | ±100 | 16 ikan, 4 pancing |
| `Dungeon.kt` | ±125 | Generator dungeon 5 lantai |
| `Settings.kt` | ±104 | GameSettings (grafik, FPS) |

## `apk/`
| File | Keterangan |
|---|---|
| `valkryne-3d.apk` | APK siap install (debug-signed, ±140 KB) |

## `docs/`
| File | Keterangan |
|---|---|
| `catatan-rilis.md` | Ringkasan fitur, verifikasi, yang belum, ide lanjutan |
| `daftar-isi.md` | File ini |
| `panduan-build.md` | Langkah build di Android Studio / command line / manual, ganti package |
