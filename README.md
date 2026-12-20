# Lumen

Personal Android TV media app built with **Kotlin**, **Jetpack Compose for TV**, and **AndroidX Media3 (ExoPlayer)**, backed by a Modal file/streaming server and TMDB metadata.

## Structure
- `app/` — Native Android TV application (Kotlin + Compose TV + Media3)
- `web/` — React + Vite 1:1 UI prototype used for fast layout & interaction iteration
- `.github/workflows/android-build.yml` — GitHub Actions CI that builds `Lumen.apk`

## Features
- **Home:** Auto-rotating TMDB Hero with crossfade + 4 horizontal poster rails (*Trending This Week*, *Popular Movies*, *Top Rated*, *Coming Soon*) and unpinned frosted-pill top navbar.
- **Details:** Full-bleed backdrop, metadata, and frosted action pills.
- **Library:** Live Modal directory browser (`/list?path=`) with folder navigation, real `ffprobe` video durations, aligned size/duration columns, and saved watch-progress bars.
- **Player:** Native Media3 ExoPlayer streaming from the Modal fast tunnel (`/stream?path=`), auto-resume, TV-native remote controls (silent seek when hidden, hold-only accelerated seeking, OK to play/pause), bare buffering spinner, and live Subtitles & Audio track selection.

## Building
Push to `main` or trigger **Build Lumen Android TV APK** in the GitHub Actions tab to download `Lumen.apk` from the workflow artifacts.

To run the web UI prototype locally:
```bash
cd web
npm install
npm run dev
```
