# Catatan Rilis Valkryne 3D v1.0 (31 Desember 2026)

## Ringkasan
Valkryne dirombak dari RPG 2D Canvas (v2, untuk Sketchware) menjadi **RPG 3D blocky mandiri**:
proyek Gradle Android Studio, Kotlin murni, OpenGL ES 2.0 untuk dunia dan `Canvas` untuk HUD.
Package `com.yourapp.webtv`, nama app **Valkryne**, lanskap, minSdk 26 / targetSdk 33.

## Yang dikerjakan
- **Dunia 3D blocky**: tile dunia dan 5 lantai dungeon diubah jadi mesh kubus (chunk 16×16, VBO + IBO,
  vertex 12 float: posisi, normal, warna + flag ombak, emit, sway). 48 chunk dunia ± 75 ribu segitiga
  di HIGH (terlihat sebagian sesuai jarak pandang; culling jarak + arah kamera).
- **Renderer GL** (`GlRenderer`): langit gradasi + matahari, kabut per area, shadow map ortho mengikuti
  pemain (512/1024 + PCF 3×3), scene FBO (skala 0,72 di MED), bright pass + blur separable (bloom),
  god rays 12 langkah (HIGH), ACES + gamma + vignette. LOW langsung ke layar tanpa FBO.
- **Model kubus prosedural** (`GlModels`): pemain per role & tier, 21 monster dengan 9 bentuk dasar,
  4 NPC, peti berkilau (terbuka/tertutup + partikel), proyektil, partikel. Animasi jalan, bob, ayunan
  kaki, kepakan sayap, antena laba-laba, ekor naga.
- **Dunia hidup**: rumput/bunga liar (kerapatan per grafik), pohon & rumput bergoyang (sway di vertex
  shader), air berombak, awan bergerak melintasi dunia.
- **UI**: `GameView` tetap satu view untuk seluruh layar/menu/HUD (judul, pilih role, main, pause, tas,
  toko, pengaturan, kelas/tier, dungeon, mati) — sekarang latarnya transparan saat bermain sehingga
  dunia 3D tampil di belakang HUD. Kamera orbit bisa diputar dengan seret layar (yaw + pitch).
- **Konten baru**: tier Newbie/Student/Teacher/Master per role (auto-equip, tampilan 3D berubah),
  Peti Berkilau (4 dunia + 1 per lantai dungeon), Kunci Peti dari Raja Iblis Abadi, Pusaka 0,01%
  (ATK +45%, HP +20%, DEF +25%), 3 monster tambahan (Orc Bruta, Minotaur Bertanduk, Kalajengking Padang).
- **Konten lama dipertahankan**: 3 role, mancing (4 pancing, 16 ikan, mini-game zona hijau), danau,
  dungeon 5 lantai, toko, save/load SharedPreferences, grafik LOW/MED/HIGH, FPS 30/60.

## Verifikasi yang sudah dilakukan
- Kompilasi Kotlin: 17 file `.kt` → 54 class (Kotlin 2.1.21) **sukses tanpa error**.
- Dex: 55 class terdeklarasi di `classes.dex` (d8 rilis, min-api 26).
- Shader: seluruh 14 variasi GLSL ES 1.00 (termasuk `SHADOW_ON`, `SHADOW_PCF`, `FANCY`, `RAYS_ON`)
  lolos `glslangValidator` tanpa error.
- APK: `apksigner verify` lolos (v1+v2), `aapt2 dump badging` → label `Valkryne`, package
  `com.yourapp.webtv`, versionCode 1 / 1.0, sdk 26–33.
- Ukuran chunk: vertex maksimum per chunk 8.116 (batas indeks short 65.535) → aman.
- Simulasi JVM: `GlWorld.emitTile` untuk dunia HIGH/LOW & 5 lantai dungeon dihitung lewat refleksi.

## Yang BELUM (jujur)
- **Belum pernah dijalankan di HP/emulator**. Tidak ada adb/emulator di lingkungan build, jadi
  tampilan akhir, bayangan, bloom, sentuhan, dan performa nyata di Galaxy A02s (Adreno 506) belum teruji.
- **Build Gradle (Android Studio) belum dijalankan** — file Gradle (AGP 8.5.2, Kotlin 2.0.21, Gradle 8.7)
  disusun standar tetapi APK rilis dibuat manual via kotlinc + d8 + aapt2. Bila ada perbedaan versi SDK
  di Android Studio, sesuaikan `compileSdk`.
- Grafik sepenuhnya prosedural (kotak/balok warna) — bukan tekstur atau model artistik.
- Performa HIGH di A02s kemungkinan berat; MEDIUM/LOW disarankan. FPS belum diukur di perangkat.
- Suara/musik belum ada. Kontrol kamera hanya seret layar (tanpa pinch zoom).
- Ekonomi & keseimbangan (harga, drop, boss) baru hitungan awal, belum diuji main.

## Ide lanjutan
- Tekstur prosedural kecil (noise) untuk batu/rumput, per-pixel lighting.
- Skybox matahari terbit/terbenam + siklus siang–malam.
- Sound effect mancing, serangan, level up (SoundPool dengan file raw).
- Pet lebih banyak (quest Kepala Desa), resep crafting potion Alchemy.
- Pinch zoom kamera & tombol ganti kamera (dekat/jauh).
- Profil grafis otomatis dari `GL_RENDERER` (deteksi Adreno 506 → sarankan LOW/MEDIUM).
- Publish ke GitHub Releases / Play Store dengan keystore rilis.
