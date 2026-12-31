# Valkryne 3D — RPG Fantasi Blok (Kotlin + OpenGL ES 2.0)

RPG fantasi 2D top-down yang dirombak jadi **3D blocky ala Minecraft/Roblox**: dunia kubus, langit cerah,
bayangan, bloom, sinar matahari (god rays), rumput & awan bergerak. Ditulis **100% Kotlin**, **tanpa library
eksternal** — 3D pakai OpenGL ES 2.0 bawaan Android (`GLSurfaceView`), HUD & menu pakai `Canvas`.

- **Nama app**: Valkryne · **package**: `com.yourapp.webtv` · **versi**: 1.0 (versionCode 1)
- **Lanskap** (`sensorLandscape`), **minSdk 26**, **targetSdk 33**
- **APK siap install**: [`apk/valkryne-3d.apk`](apk/valkryne-3d.apk) (debug-signed, tanpa iklan, tanpa izin internet)

> Proyek ini mandiri — bukan lagi modul Sketchware. Bisa dibuka langsung di Android Studio, atau
> APK-nya langsung dipasang di HP. Kode v2 (Canvas 2D untuk Sketchware) tetap ada di riwayat terpisah,
> bukan di repo ini.

---

## Fitur

### Dunia & Grafik 3D
- Peta dunia **120 × 90 tile** (1 tile = 32 px dunia): desa + 4 NPC, sawah, hutan, jalan, jembatan,
  danau besar + pulau kecil, dermaga, kolam, dan portal menuju dungeon.
- Semua bentuk 3D **prosedural dari kode** (kubus, balok, prisma) — tidak ada file gambar/model.
- Langit gradasi + matahari, kabut per area (terang di luar, ungu gelap di dungeon), air berombak,
  rumput/bunga bergoyang, awan bergerak.
- **Bayangan** (shadow map 512/1024, PCF 3×3 di High), **bloom**, **god rays** (High), tonemap ACES + gamma + vignette.
- Animasi karakter: langkah kaki pemain, lompatan/ayunan monster, kepakan sayap, antena laba-laba, ekor naga, dan aura peti.

### 3 Role
| Role | Gaya | Serangan | Skill | Catatan |
|---|---|---|---|---|
| **Paladin / Swordman** | Melee tank | Tebasan Pedang | Tebasan Suci — putaran 360°, musuh terlempar & tertegun | HP 150, tahan pukulan |
| **Archer** | Jarak jauh | Panah (jangkauan 270 px) | Hujan Panah — 5 panah kipas | Cepat, HP tipis |
| **Alchemy** | Area / penyembuh | Lempar Bom (ledakan area) | Hujan Ledakan — bom besar 2× damage | Potion 1,5× lebih kuat, MP paling banyak |

### Tier kelas (per role)
Dibeli dengan gold di layar **Kelas** (tekan tombol tier di menu utama), otomatis dipakai (auto-equip):

| Tier | Harga | Bonus stat | Tampilan |
|---|---|---|---|
| **Newbie** | Gratis | 1,00× | Pakaian dasar |
| **Student** | 350 G | +12–15% | Pelindung bahu, selempang |
| **Teacher** | 1.400 G | +25–32% | Jubah, cape, aura tipis |
| **Master** | 4.200 G | +42–55% | Armor emas, mahkota, aura penuh |

### Peti Berkilau, Kunci & Pusaka 0,01%
- **Peti Berkilau** (peti emas berkilau dengan partikel berputar): **4 di dunia** (hutan, pulau danau,
  kolam timur, plaza dungeon) + **1 per lantai dungeon** (5 lantai). Bisa dibuka ulang setelah Game Baru.
- Butuh **Kunci Peti** — drop dari boss OP (**Raja Iblis Abadi**, boss lantai 5; peluang drop kecil).
- Isi peti: gold + potion. Peluang **0,01%** mendapat **Pusaka** khusus role (Pedang Fajar Pusaka /
  Busur Angin Pusaka / Inti Alkimia Pusaka): **ATK +45%, HP +20%, DEF +25%**. Kalau pusaka sudah dimiliki,
  peti berikutnya melebur jadi +2.000 G + potion.

### Monster (21 jenis)
Slime Hijau, Tikus Sawah, Kelelawar Gua, Goblin Kecil, Serigala Abu, Goblin Pejuang, Laba-laba Raksasa,
Siluman Air, Buaya Rawa, Kerangka Prajurit, Hantu Gua, Golem Batu, Iblis Api, Lich Bayangan,
Raja Goblin (boss), Naga Danau (boss), Ksatria Kegelapan (boss), Raja Iblis Abadi (boss akhir),
Orc Bruta, Minotaur Bertanduk, Kalajengking Padang. Bentuk 3D berbeda per jenis
(`BLOB`, `HUMAN`, `BEAST`, `BAT`, `GOLEM`, `GHOST`, `SPIDER`, `DEMON`, `DRAGON`), ada AI kejar/serang,
penyerang jarak jauh, knockback, stun, dan HP bar.

### Dungeon
- **5 lantai**, grid ruang 4×4 + koridor, generator per lantai, tangga naik/turun, portal keluar.
- Makin dalam makin kuat musuh; boss di lantai tertentu, lantai 5 = Raja Iblis Abadi (syarat masuk).
- Peti berkilau tiap lantai di titik terjauh dari pintu masuk.

### Mancing
- **4 pancing**: Bambu 50 G (zona sempit, ikan kecil), Karbon 220 G, Mithril 650 G, Naga 1.800 G
  (zona lebar, penanda lambat, bonus ikan langka). Pancing murah + ikan murah, pancing mahal + ikan mahal.
- **16 ikan** 5 rarity: Umum (7–14 G), Tak Umum (28–62 G), Langka (130–280 G), Epik (520–950 G),
  Legendaris (Ikan Roh Danau, 1.600 G).
- Mini-game batang: penanda bolak-balik, tap saat masuk **zona hijau**; tap di tengah zona = **Sempurna**
  (bonus ikan langka). Meleset = ikan kabur.
- Spot: kolam kecil, danau besar, dermaga (bonus langka). Jual ikan ke **Pembeli Ikan**.

### Ekonomi & Progresi
- HP/MP, EXP, level, gold, inventory (potion, ikan, pancing), equipment sederhana (pancing aktif, tier role, pusaka).
- Toko: Pancing (jual pancing), Pembeli Ikan, Pandai Besi (potion & upgrade), Kepala Desa (info/quest).
- **Save/Load otomatis** ke `SharedPreferences` (`rpg_fantasi_save`): posisi, stat, role, tier, pusaka,
  kunci, peti yang sudah dibuka, ikan, pancing. Pengaturan di `rpg_fantasi_settings`.

---

## Kontrol
- **Joystick virtual kiri bawah** — 8 arah, bebas (gerak sesuai arah dorong; pemain menghadap arah gerak).
- **Tombol kanan bawah**: **Serang** (tap = serangan utama), **Skill** (butuh MP), **Interaksi**
  (pancing saat di tepi air/dermaga, buka peti, ngobrol dengan NPC, masuk portal/tangga).
- **Seret bagian tengah/kosong layar** = putar kamera 3D (orbit yaw) dan atur tinggi kamera (pitch).
- Tombol pause (kiri atas) → Simpan, Pengaturan, Menu Utama.

## Pengaturan Grafik & FPS
Di menu **Pengaturan** (dari judul atau pause). Tersimpan otomatis.

| | **LOW** (paling ringan) | **MEDIUM** (default) | **HIGH** |
|---|---|---|---|
| Resolusi render | 1,0× langsung ke layar | internal 0,72× lalu di-upscale | 1,0× |
| Bayangan | – | shadow map 512 | shadow map 1024 + PCF 3×3 |
| Bloom | – | ya | ya (lebih halus, blur 2×) |
| God rays | – | – | ya |
| Jarak pandang | 22 tile | 34 tile | 48 tile |
| Rumput/bunga liar | 10% | 45% | 85% |
| Partikel & efek HUD | minim | sedang | penuh (glow, vignette, minimap) |

- **FPS 30 / 60** (default **30** biar aman di Galaxy A02s). Loop memakai delta time + throttle; fisika/logika
  tidak bergantung FPS.
- Saran buat A02s (Snapdragon 450, Adreno 506): mulai dari **LOW/MEDIUM + 30 FPS**; HIGH untuk HP kencang.

---

## Struktur repo
```
valkryne-3d/
├── settings.gradle / build.gradle / gradle.properties   # proyek Gradle (AGP 8.5.2, Kotlin 2.0.21)
├── gradle/wrapper/gradle-wrapper.properties              # Gradle 8.7
├── app/
│   ├── build.gradle
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── res/mipmap-*/ic_launcher.png                  # ikon app
│       └── java/com/yourapp/webtv/                       # 17 file Kotlin (inti game)
├── apk/valkryne-3d.apk                                   # APK siap install
├── docs/                                                 # catatan rilis, daftar isi, panduan
└── README.md
```

### Isi `app/src/main/java/com/yourapp/webtv/`
| File | Tugas |
|---|---|
| `MainActivity.kt` | Activity lanskap: `FrameLayout` → `GlView` (3D) di belakang + `GameView` (HUD transparan) di depan |
| `GlView.kt` | `GLSurfaceView` (EGL 2.0) pembungkus `GlRenderer` |
| `GlRenderer.kt` | Renderer: shader inline, shadow map, scene FBO, bloom, god rays, ACES, langit, chunk culling, FPS 30/60 |
| `GlWorld.kt` | Generator mesh dunia blok dari array tile (rumput, pohon, air, jalan, rumah, awan) |
| `GlModels.kt` | Model kubus: pemain (per role & tier), 21 monster, NPC, peti, proyektil, partikel |
| `Mat4.kt` | Matriks 4×4 + `Cam3D` (kamera orbit) dipakai renderer & HUD |
| `GameView.kt` | Layar & HUD Canvas, sentuhan joystick/tombol, kamera, seluruh alur menu, shop, tier, pause |
| `GameState.kt` | State dunia: tile, NPC, peti, spawn, save/load, interaksi, pesan |
| `WorldMap.kt` | Peta dunia 120×90, tile, NPC, konstanta area |
| `Player.kt` | Data pemain, stat, inventory, equipment, buff/pusaka |
| `Roles.kt` | 3 role, 4 tier, `Specials` (pusaka 0,01%) |
| `Enemy.kt` | 21 jenis monster + AI & serangan |
| `Battle.kt` | Serangan, proyektil, damage, partikel, EXP/level, drop |
| `Fishing.kt` | Mini-game mancing (zona hijau), hitung peluang ikan |
| `Fish.kt` | Katalog 16 ikan & 4 pancing |
| `Dungeon.kt` | Generator 5 lantai dungeon, tangga, portal |
| `Settings.kt` | `GameSettings`: grafik LOW/MED/HIGH, FPS 30/60, helper 3D & 2D |

---

## Cara install APK (tanpa PC)
1. Unduh [`apk/valkryne-3d.apk`](apk/valkryne-3d.apk) ke HP (atau ambil dari tab **Releases → v1.0**).
2. Buka file → izinkan **"Instal dari sumber tak dikenal"** untuk aplikasi File Manager kalau diminta.
3. Pasang → buka **Valkryne** → pilih **Game Baru** → pilih role → main.
4. APK ini memakai **debug keystore** (alias `valkryne`). Untuk update manual tidak masalah; untuk Play Store
   buat keystore rilis sendiri.

## Cara build
### A. Android Studio (paling gampang)
1. Android Studio **Ladybug 2024.2 atau lebih baru**, JDK 17 (bawaan Studio), SDK Platform **34**.
2. `File → Open` → pilih folder hasil clone repo ini → tunggu *Gradle Sync* (unduh Gradle 8.7, AGP 8.5.2, Kotlin 2.0.21).
3. Kalau SDK 34 belum ada: `Tools → SDK Manager → Android 14 (API 34)` dan `Build-Tools 34.x`.
   Kalau mau pakai SDK terpasang lain, ubah `compileSdk` di `app/build.gradle` lalu sync.
4. `Build → Build Bundle(s) / APK(s) → Build APK(s)`. Hasil: `app/build/outputs/apk/debug/app-debug.apk`.
5. `adb install -r app/build/outputs/apk/debug/app-debug.apk` atau kirim filenya ke HP.

### B. Command line
```bash
gradle assembleDebug        # butuh Gradle 8.7+ dan JAVA_HOME = JDK 17
# atau jika wrapper sudah dibuat: ./gradlew assembleDebug
```
(Gradle wrapper jar tidak di-commit; buat dengan `gradle wrapper` atau langsung buka di Android Studio.)

### C. Seperti rilis ini (build manual tanpa Gradle)
APK di `apk/` dibangun di lingkungan tanpa Android Studio, memakai:
`kotlinc 2.1.21` (Kotlin/JVM) → `d8` (build-tools 34) → `aapt2` (platform android-33) → `zipalign` → `apksigner`.
Manifest yang dipakai untuk build manual menambahkan atribut `package="com.yourapp.webtv"`;
manifest di repo sengaja **tanpa** atribut `package` karena Android Gradle Plugin 8 menolaknya
(package diatur lewat `namespace` di `app/build.gradle`).

### Ganti nama package / app
- Package: ganti `com.yourapp.webtv` di `namespace` & `applicationId` (`app/build.gradle`) dan di baris
  `package com.yourapp.webtv` pada 17 file Kotlin (find & replace).
- Nama app: `android:label="Valkryne"` di `AndroidManifest.xml`.

---

## Lisensi
Kode ditulis sendiri untuk proyek ini (lihat `LICENSE`, MIT). Tanpa library pihak ketiga — hanya API
bawaan Android + Kotlin stdlib. Ikon launcher dibuat sederhana untuk proyek ini.

## Catatan jujur
- Kode **berhasil dikompilasi** (Kotlin → class → dex) dan shader GLSL divalidasi dengan
  `glslangValidator`, tetapi **belum dijalankan di HP/emulator** — perilaku runtime (performa di A02s,
  tampilan bayangan/bloom, keseimbangan ekonomi) belum teruji nyata. Lihat `docs/catatan-rilis.md`.
- Proyek Gradle (Android Studio) disiapkan rapi tetapi build Gradle-nya belum dijalankan di sini
  (tidak ada Gradle/Android Studio di lingkungan build).
