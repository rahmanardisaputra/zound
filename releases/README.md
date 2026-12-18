# Zound Releases Archive

Folder ini menyimpan seluruh arsip APK **Zound** berdasarkan nomor versi.  
Setiap kali versi baru dirilis (`v1.0.1`, `v1.1.0`, `v2.0.0`, dst.), versi lama **tidak dihapus** agar pengguna tetap dapat mengunduh atau melakukan downgrade kapan saja.

## Struktur Versi

```text
releases/
└── v1.0.0/
    ├── Zound-v1.0.0.apk
    └── SHA256SUMS.txt
```

## Daftar Versi

| Versi | Tanggal Rilis | Ukuran | File APK | SHA-256 | Catatan Perubahan |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **v1.0.0** *(Latest)* | 2026-12-18 | 60 MB | [Download `Zound-v1.0.0.apk`](v1.0.0/Zound-v1.0.0.apk) | [`SHA256SUMS.txt`](v1.0.0/SHA256SUMS.txt) | [Lihat Changelog](../CHANGELOG.md#100---2026-12-18) |

## Panduan Menambah Rilis Baru

1. Naikkan `versionCode` dan `versionName` di `app/build.gradle.kts`.
2. Jalankan `./gradlew clean assembleRelease`.
3. Buat folder baru `releases/vX.Y.Z/` dan salin hasil build ke `releases/vX.Y.Z/Zound-vX.Y.Z.apk` beserta `SHA256SUMS.txt` tanpa menghapus folder versi sebelumnya.
4. Tambahkan entri baru di `CHANGELOG.md`, `releases/README.md`, dan perbarui tombol Download terbaru di `README.md`.
