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
