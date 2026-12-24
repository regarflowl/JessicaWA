# JessicaWA

[English](README.md) | Bahasa Indonesia

Modul Xposed/LSPosed untuk WhatsApp dan WhatsApp Business. JessicaWA adalah fork terkontrol dari [WaEnhancer](https://github.com/Waenhancer-Dev/WaEnhancer) yang menambahkan diagnostik hook, profil privasi, otomasi lokal, mesin plugin JavaScript terisolasi (sandbox), serta pendamping AI BYOK opsional tanpa merusak kompatibilitas hook upstream.

[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Pre-release](https://img.shields.io/github/v/release/regarflowl/JessicaWA?include_prereleases&label=Release)](https://github.com/regarflowl/JessicaWA/releases)
[![Android API](https://img.shields.io/badge/Android-API%2028%2B-3DDC84.svg)](app/build.gradle.kts)

---

## Perbedaan dari Upstream

Seluruh penambahan JessicaWA diisolasi di bawah paket `com.wmods.wppenhacer.jessicawa.*` dengan sentuhan minimal pada file hook upstream:

- **Hook Health Monitor & Crash Guard**: Mencatat status muat tiap grup hook (`ACTIVE`, `FALLBACK`, `FAILED`) saat WhatsApp diperbarui, lengkap dengan ekspor laporan diagnostik. Masuk ke Safe Mode secara otomatis (melewati hook non-esensial) apabila terjadi 3 crash beruntun dalam 60 detik.
- **Profil Privasi 1-Tap & Quick Settings Tile**: Preset bawaan (`Normal`, `Ghost Mode`, `Work Mode`, `Focus Mode`) yang dipetakan langsung ke preference key privasi eksisting dengan live reload, jadwal otomatis berbasis rentang waktu, serta Android Quick Settings Tile.
- **Otomasi Lokal & Smart Media Organizer**: Penjadwal pesan lokal berbasis Room DB, auto-reply berbasis aturan (`EXACT`, `CONTAINS`, `REGEX` dengan cakupan kontak/grup, jam aktif, dan cooldown anti-spam per kontak), serta penyimpanan media Status dan View Once ke subfolder per nama kontak (`Download/JessicaWA/<ContactName>/`).
- **Mesin Plugin JavaScript Terisolasi (Sandbox)**: Ekstensi `.jwaplugin` dengan event hook sinkron/asinkron `jwa.*`, izin manifest granular, allowlist domain wajib `allowed_domains` untuk akses HTTP, batas waktu eksekusi 500 ms, batas memori 16 MB, dan circuit breaker 3 kali gagal. Lihat [docs/PLUGINS.md](docs/PLUGINS.md).
- **AI Companion (BYOK)**: Integrasi opsional menggunakan API key milik sendiri (Gemini, OpenAI-compatible, atau Ollama lokal) yang disimpan di `EncryptedSharedPreferences`. Seluruh permintaan HTTP berjalan di proses Manager Bridge; mendukung perintah `/sum` dan `/rewrite <tone>` langsung di obrolan.
- **UX Pengaturan, Label Risiko & Berbagi Preset**: Filter pencarian berbasis skenario (`Privacy`, `Appearance`, `Productivity`, `Diagnostics`), penanda tingkat risiko ban per pengaturan (`SAFE`, `MODERATE`, `HIGH RISK`), serta ekspor/impor preset tema dan privasi dalam format JSON atau kode QR (tanpa menyertakan key sensitif).

---

## Persyaratan

- Perangkat Android yang sudah root (Android 9 / API 28 atau lebih baru).
- Framework [LSPosed](https://github.com/LSPosed/LSPosed) atau Vector (libxposed API 101+).
- Versi WhatsApp (`com.whatsapp`) atau WhatsApp Business (`com.whatsapp.w4b`) yang didukung.

---

## Instalasi

1. Unduh APK sesuai paket target (`JessicaWA` untuk WhatsApp, `JessicaWA-Business` untuk WhatsApp Business) dari halaman [Releases](https://github.com/regarflowl/JessicaWA/releases) atau GitHub Actions.
2. Pasang APK lalu buka LSPosed / Vector Manager.
3. Aktifkan modul **JessicaWA** dan centang WhatsApp (atau WhatsApp Business) pada cakupan (scope) modul.
4. Paksa berhenti (force-stop) lalu buka kembali WhatsApp.

---

## Membangun dari Source

Membutuhkan **JDK 21** dan **Android SDK** (`platforms;android-37.0`, `build-tools;37.0.0`, `ndk;28.2.13676358`, `cmake;3.22.1`).

```bash
git clone https://github.com/regarflowl/JessicaWA.git
cd JessicaWA

# Build APK debug untuk WhatsApp
./gradlew assembleWhatsappDebug

# Build APK debug untuk WhatsApp Business
./gradlew assembleBusinessDebug

# Jalankan unit test JVM
./gradlew testWhatsappDebugUnitTest
```

Hasil build APK tersimpan di `app/build/outputs/apk/<flavor>/debug/`.

---

## Penyangkalan & Lisensi

Memodifikasi klien WhatsApp dapat melanggar Ketentuan Layanan WhatsApp dan membawa risiko pembatasan akun, terutama pada fitur bertanda `HIGH RISK`. Proyek ini disediakan apa adanya untuk keperluan edukasi dan riset pribadi; gunakan dengan tanggung jawab sendiri.

JessicaWA merupakan karya turunan dari [Waenhancer-Dev/WaEnhancer](https://github.com/Waenhancer-Dev/WaEnhancer). Seluruh pemberitahuan hak cipta dan lisensi upstream tetap dipertahankan. Dilisensikan di bawah [GNU General Public License v3.0](LICENSE).
