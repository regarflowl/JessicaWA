<p align="center">
<img src="app/src/main/res/drawable-nodpi/jessicawa_logo.png" alt="JessicaWA Logo" width="128" />
</p>

<h1 align="center">JessicaWA</h1>

<p align="center">
Modul Xposed/LSPosed untuk meningkatkan privasi, media, dan tampilan WhatsApp serta WhatsApp Business, berbasis WaEnhancer v1.6.7 (GPL-3.0) dengan antarmuka <strong>Soft Sculptural Minimalism</strong>.
</p>

## Ringkasan

**JessicaWA** mempertahankan seluruh mekanisme inti WaEnhancer (YukiHookAPI + LibXposed API 101, DexKit unobfuscator, `CorePatch`, `BridgeService` AIDL, `RemotePrefs`, dan konverter audio Opus native) sambil hadir dengan identitas independen, antarmuka bersih berstandar kontras WCAG AA, serta navigasi ringan untuk layar 60/120Hz.

## Varian & Identitas Paket

| Varian | Nama Aplikasi | Package ID (`applicationId`) | Target Aplikasi |
| :--- | :--- | :--- | :--- |
| **Standard** | JessicaWA | `org.jessicawa` | WhatsApp (`com.whatsapp`) |
| **Business** | JessicaWA Business | `org.jessicawa.w4b` | WhatsApp Business (`com.whatsapp.w4b`) |

## Fitur Utama

- **Privasi Lanjutan**: Sembunyikan status online, centang biru, status mengetik/merekam, anti hapus pesan & status, mode *View Once* tanpa batas, dan kontrol privasi per kontak.
- **Media & Perekaman Panggilan**: Unduh status dan media *View Once*, kirim media beresolusi penuh, serta perekaman panggilan otomatis ke format Opus (`Music/JessicaWA/Recordings`) lengkap dengan pemutar audio bawaan.
- **Kustomisasi & Tema**: Dukungan tema kustom CSS (`Download/JessicaWA/themes`), pengaturan warna aksen/Monet, serta antarmuka **Soft Sculptural Minimalism** (Mode Terang default dan Mode Gelap penuh).
- **Diagnostik Sistem**: Pemeriksaan otomatis Hide My Applist (HMA) dan Magisk/KernelSU DenyList langsung dari halaman Home.
- **Cadangan Konfigurasi**: Ekspor, impor, dan reset seluruh preferensi dengan cepat.

## Persyaratan

- Android 9.0 (API 28) atau lebih baru
- Perangkat ter-root (Magisk, KernelSU / KernelSU-Next, atau APatch)
- **LSPosed** dengan dukungan LibXposed API 101+
- WhatsApp atau WhatsApp Business versi yang didukung (daftar versi dapat dilihat di halaman Home aplikasi)

## Cara Instalasi

1. Unduh APK terbaru dari halaman [Releases](https://www.google.com/search?q=https://github.com/regarflowl/JessicaWA/releases):
   - `JessicaWA-1.6.7-release.apk` untuk WhatsApp
   - `JessicaWA-Business-1.6.7-release.apk` untuk WhatsApp Business
2. Pasang APK di perangkat Anda.
3. Buka **LSPosed Manager**, aktifkan modul **JessicaWA**, lalu centang scope:
   - **WhatsApp** (`com.whatsapp`) atau **WhatsApp Business** (`com.whatsapp.w4b`)
   - **System Framework** (`android`)
4. Paksa berhenti (*Force Stop*) lalu buka ulang WhatsApp.
5. Buka aplikasi **JessicaWA** untuk memastikan status modul aktif dan mulai mengatur fitur yang diinginkan.

## Direktori Penyimpanan

| Fungsi | Path di Penyimpanan Internal |
| :--- | :--- |
| Folder Utama & Ekspor | `Download/JessicaWA` |
| Tema Kustom | `Download/JessicaWA/themes` |
| Rekaman Panggilan | `Music/JessicaWA/Recordings` |

## Build dari Source Code

Persyaratan build: **JDK 21**, **Android SDK (API 37)**, **NDK 28.2.13676358**, dan **CMake 3.22.1**.

```bash
git clone https://github.com/regarflowl/JessicaWA.git
cd JessicaWA

# Build Debug
./gradlew assembleWhatsappDebug assembleBusinessDebug

# Build Release
./gradlew assembleWhatsappRelease assembleBusinessRelease
```

APK hasil kompilasi akan tersedia di:
- `app/build/outputs/apk/whatsapp/release/`
- `app/build/outputs/apk/business/release/`

## Kredit & Atribusi

**JessicaWA** merupakan fork dan redesain UI/UX dari proyek open-source [WaEnhancer](https://github.com/Waenhancer-Dev/WaEnhancer) oleh **Dev4Mod** dan seluruh kontributornya. Pemeliharaan fork JessicaWA dikelola oleh [regarflowl](https://www.google.com/search?q=https://github.com/regarflowl).

## Lisensi

Proyek ini didistribusikan di bawah lisensi **GNU General Public License v3.0 (GPL-3.0)**. Lihat file [LICENSE](https://www.google.com/search?q=LICENSE) untuk detail lengkap.

> **Catatan**: Gunakan JessicaWA secara bijak dan sesuai dengan ketentuan layanan aplikasi yang Anda gunakan.
