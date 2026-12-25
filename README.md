# 🌙 Deenly

![Android SDK 37](https://img.shields.io/badge/Android-SDK%2037-0F4C45?style=for-the-badge&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-1.9-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-gold?style=for-the-badge)
![Version](https://img.shields.io/badge/Version-0.6.0-0F4C45?style=for-the-badge)
![Status](https://img.shields.io/badge/Status-Active-brightgreen?style=for-the-badge)

**Deenly** adalah aplikasi asisten ibadah harian Muslim untuk Android yang dirancang dengan antarmuka modern, elegan, dan ringan menggunakan **Material Design 3**. Deenly membantu umat Muslim dalam menjalankan ibadah harian secara konsisten, mulai dari pengingat waktu sholat, pembacaan Al-Qur'an, dzikir & doa harian, kalender Hijriah interaktif, hingga pelacakan progres ibadah (Prayer Tracker).

---

## 🌟 Fitur Utama

### 🕌 1. Waktu Sholat Presisi & Pengingat
- **Perhitungan Akurat**: Mendukung berbagai metode perhitungan waktu sholat dunia (Kemenag RI, MWL, ISNA, Umm al-Qura, Singapura, dll.).
- **Visualisasi SunArc**: Grafis lengkungan matahari interaktif (`SunArcView`) yang menampilkan posisi matahari dan hitung mundur menuju waktu sholat berikutnya.
- **Pengingat Notifikasi**: Notifikasi & alarm pengingat waktu sholat wajib dan terbit.
- **Alarm yang Bisa Diatur**: Pilih overlay layar penuh, getar, dan audio secara terpisah. Gunakan nada alarm HP, rekaman adzan bawaan (terpisah untuk Subuh), atau file audio sendiri.
- **Lokasi Otomatis & Manual**: Deteksi lokasi GPS atau pencarian daftar kota di Indonesia.

### 📅 2. Kalender Hijriah Interaktif
- **Gestur Swipe 1:1**: Pengalaman navigasi bulan dengan gestur geser (*swipe*) halus berbasis `ViewPager2`.
- **Hari Besar & Puasa Sunnah**: Penanda otomatis hari penting Islam, Hari Raya, serta Puasa Ayyamul Bidh (tanggal 13, 14, 15 Hijriah).
- **Agenda Tanggal Terpilih**: Klik pada tanggal mana pun untuk melihat daftar acara, puasa sunnah/wajib, atau keutamaan hari tersebut.
- **Tombol Pintas "Hari Ini"**: Kemudahan kembali ke tanggal dan bulan sekarang secara cepat.

### 📖 3. Al-Qur'an Digital Lengkap
- **114 Surat & 30 Juz**: Teks Arab standar Tanzil.net dengan terjemahan Bahasa Indonesia.
- **Transliterasi Latin Khas Indonesia**: Pilihan gaya bacaan Latin yang fleksibel di menu Pengaturan:
  - **Sederhana (Tanpa Simbol)**: Ejaan Latin bersih (`Bismillahir-rahmanir-rahim`).
  - **Tajwid Indonesia (aa/ii/uu)**: Penyesuaian diftong vokal ganda (`Bismillaahir-rahmaanir-rahiim`).
  - **Standard (Diakritik)**: Transliterasi internasional dengan simbol garis/titik diakritik.
- **Fitur Bacaan**: Penanda ayat (Bookmark), perekaman bacaan terakhir (Last Read), serta kustomisasi ukuran teks Arab.

### 🤲 4. Doa & Wirid Harian + Tasbih Digital
- **Koleksi Doa Lengkap**: Dzikir Pagi & Petang, Doa Sholat, Doa Sebelum/Sesudah Tidur, Bepergian, dan Doa Sehari-hari berikut sumber sahih dan terjemahan Bahasa Indonesia.
- **Tasbih Digital**: Fitur penghitung tasbih interaktif yang dilengkapi respon getar (haptik) dan pemilihan target hitungan (33, 99, 100).

### 📊 5. Pelacak Sholat (Prayer Tracker)
- **Pelacakan Sholat Wajib & Sunnah**: Catat pelaksanaan sholat 5 waktu serta ibadah sunnah (Tahajud, Witir, Duha, Qabliyah, Ba'diyah, Jumat).
- **Statistik & Rangkaian (Streak)**: Perhitungan persentase progres harian, mingguan, bulanan, serta catatan rangkaian hari beruntun (*streak*).
- **Cadangan Data**: Ekspor dan pulihkan preferensi serta catatan ibadah.

### 🔔 Pengaturan Alarm Sholat
Di halaman Pengaturan, overlay, getar, dan audio dapat diaktifkan sendiri-sendiri untuk waktu sholat wajib. Audio dapat memakai alarm bawaan perangkat, rekaman adzan aplikasi, atau file audio pilihan. Rekaman Subuh memiliki pilihan tersendiri. Jika overlay dimatikan, pengingat tampil sebagai notifikasi biasa.

---

## 🛠️ Teknologi & Arsitektur (Tech Stack)

Deenly dibangun menggunakan standar pengembangan Android modern:

- **Bahasa Pemrograman**: [Kotlin](https://kotlinlang.org/) (Idiomatic Kotlin Code)
- **UI & Layout**: Android XML Views, Material Design 3 Components, Custom Canvas Drawing (`SunArcView`, `StarPatternView`, `RingProgressView`, `QiblaCompassView`)
- **Navigasi & Paging**: `ViewPager2`, `RecyclerView`, `FragmentContainerView`, `BottomSheetDialog`
- **Penyimpanan Lokal**: `SharedPreferences` (`Prefs`), JSON File Caching (`FileCache`)
- **Concurrency & Background Jobs**: Kotlin Coroutines, ThreadPool (`Bg.io`), `ReminderScheduler` / `AlarmManager`
- **Algoritma Hijriah**: Offline Umm al-Qura math via ICU `IslamicCalendar` & Sync data online via UmmahAPI

---

## 📱 Tangkapan Layar (Screenshots)

| Beranda | Kalender Hijriah | Al-Qur'an | Doa & Wirid |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/Beranda.png" alt="Beranda" width="160"> | <img src="docs/screenshots/Kalender.png" alt="Kalender Hijriah" width="160"> | <img src="docs/screenshots/Al-Qur'an.png" alt="Al-Qur'an" width="160"> | <img src="docs/screenshots/Doa.png" alt="Doa & Wirid" width="160"> |

| Kompas Arah Kiblat | Pelacak Sholat | Pengaturan |
| :---: | :---: | :---: |
| <img src="docs/screenshots/Kompas-Arah-Kiblat.png" alt="Kompas Arah Kiblat" width="160"> | <img src="docs/screenshots/Pelacal-Sholat.png" alt="Pelacak Sholat" width="160"> | <img src="docs/screenshots/Pengaturan.png" alt="Pengaturan" width="160"> |

---

## 🚀 Cara Menjalankan Proyek (Setup & Build)

### Prasyarat:
- **Android Studio**: Android Studio Ladybug / Meerkat (2024.2.1+)
- **JDK**: Java 11 atau lebih baru
- **Android SDK**: SDK 37 (Min SDK 24 / Android 7.0)

### Langkah-Langkah:
1. Clone repository ini:
   ```bash
   git clone https://github.com/mulyasaputra/deenly-muslim-assistant.git
   ```
2. Buka proyek di **Android Studio**.
3. Tunggu proses **Gradle Sync** selesai.
4. Jalankan aplikasi pada Emulator atau Perangkat Fisik (Run `app`).

---

## 📜 Sumber Data API & Atribusi

- **Jadwal Sholat, Kalender, & Doa**: [UmmahAPI](https://ummahapi.com)
- **Cadangan Jadwal Sholat**: Aladhan API & Metode Kemenag RI
- **Teks Al-Qur'an**: [Tanzil.net](https://tanzil.net) (Lisensi CC BY 3.0)
- **Rekaman Adzan**: Rekaman Masjidil Haram oleh Seyfula Islam dan rekaman adzan Subuh Masjid Malmö oleh Islamic Center Malmö, dari Wikimedia Commons (CC BY 3.0).

---

## 📄 Lisensi

Proyek ini dilindungi di bawah lisensi [MIT License](LICENSE).



**Made with [vibe coding] by ~~Mulya Saputra~~ & AI**
