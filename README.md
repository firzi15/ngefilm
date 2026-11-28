# Ngefilm (Android TV)

Aplikasi nonton film untuk Android TV — hasil port dari `ngefilm.py`.
Sumber data: `new39.ngefilm.site`. Player bawaan: **Media3 ExoPlayer**.

**Unduh APK:** https://github.com/firzi15/ngefilm/releases/latest

- Target utama Android TV; di HP tetap bisa dibuka (layout TV, landscape).
- Tanpa Play Store: APK di-sideload, ditandatangani self-signed.
- Murni nonton film (tanpa LiveTV/VDR).

## Fitur

1. **Rekomendasi** film di layar utama + kolom pencarian.
2. Pilih film → semua server **dites otomatis**, ditandai `[ONLINE]` / `[OFFLINE]`.
3. Pilih kualitas (480p/720p/1080p) → diputar di player bawaan aplikasi.

## Update tanpa reinstall

Ada dua lapis, jadi perubahan tidak perlu mencabut & memasang APK manual:

**1. Remote config (tanpa APK baru sama sekali)**

`config/ngefilm.json` di repo dibaca setiap aplikasi dibuka:

| Kunci | Guna |
|---|---|
| `baseUrl` | alamat situs (kalau domain `new39` mati, ganti di sini) |
| `userAgent`, `connectTimeout`, `readTimeout` | header & timeout scraper |
| `searchUrl` | pola URL pencarian (`{base}`, `{query}`) |
| `selectors.*` | selector CSS tiap bagian halaman (`item`, `tabs`, `iframe`, dll) |
| `recommendationLimit` | jumlah kartu di beranda |
| `player.userAgent`, `player.headers` | header saat memutar stream |
| `notice` | teks pengumuman di beranda |
| `update.enabled`, `update.manifestUrl` | kontrol auto-update |

Alur: edit `config/ngefilm.json` di GitHub → buka aplikasi (atau tekan lama label kanan / tombol MENU) → berubah. Hasil unduhan di-cache, jadi kalau internet mati aplikasi tetap pakai config terakhir.

**2. Auto-update APK (kalau kode/UI yang berubah)**

Setiap push ke `main`:
1. GitHub Actions membangun APK dengan keystore tetap (secret `KEYSTORE_B64`).
2. APK diunggah ke rilis `latest`.
3. `version.json` diperbarui (versionCode + url APK).

Aplikasi memeriksa `version.json` saat dibuka; kalau ada versi lebih baru muncul dialog **Pasang / Nanti / Lewati versi ini**. Pilih Pasang → APK diunduh → dialog pemasangan Android muncul. Tanpa adb, tanpa flashdisk.

> Keystore harus sama antar build. Kalau berubah, Android menolak update (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`). Keystore tersimpan di `app/ngefilm.keystore` (gitignored) dan sebagai secret repo.

## Struktur

```
app/src/main/java/id/my/firzi/ngefilm/
  NgefilmClient.kt   scraper (Jsoup + OkHttp), probe server
  Packer.kt          unpacker JS packer -> .m3u8 (server vidhide/morencius)
  Abyss.kt           dekripsi AES-CTR -> .mp4 (server abyssplayer)
  MainActivity.kt    grid rekomendasi + pencarian
  DetailActivity.kt  detail film, daftar server + status, daftar kualitas
  PlayerActivity.kt  ExoPlayer (HLS + progressive) dengan header Referer
```

## Build (GitHub Actions — tanpa membebani laptop)

Workflow `.github/workflows/build.yml` membangun APK release otomatis.

1. Buat repo baru di GitHub (mis. `ngefilm`), **jangan** centang README.
2. Dari folder ini:

```powershell
git init -b main
git add .
git commit -m "Ngefilm Android TV"
git remote add origin https://github.com/<USER>/ngefilm.git
git push -u origin main
```

3. Buka tab **Actions** → workflow **Build APK** → tunggu selesai.
4. Unduh artifact `ngefilm-apk`, ekstrak, dapat `app-release.apk`.
5. Install ke TV: `adb connect <ip-tv>:5555` lalu `adb install -r app-release.apk`,
   atau salin APK lewat USB/flashdisk dan pasang via file manager.

Keystore dibuat otomatis di CI (self-signed, password `ngefilm`), jadi APK
tidak ditandai sebagai aplikasi berbahaya selama sumbernya dikenal.

<!-- deploy test -->
