# Aparat PlayList Downloader (Universal Android Edition)

Universal Android application (`minSdk 24` / Android 7.0+ through `targetSdk 35` / Android 15) built with **Kotlin + Jetpack Compose + Material 3**, styled in the **SOFTWARE-ME Academic Identity** (Ivory Light & Midnight Navy Dark palettes, bundled `Gohar` and `IranNastaliq` typography).

## Key Features
- **Video & Playlist URL Auto-Detection**: Supports `/v/{hash}`, `/v/{hash}?playlist={id}`, `/playlist/{id}`, and `/video/video/embed/videohash/{hash}/vt/frame`.
- **Public Stream Analysis**: Inspects publicly accessible Aparat JSON metadata and probes real file sizes in parallel.
- **Resumable Download Engine**: HTTP `Range: bytes={offset}-` resume with `ETag`, `Last-Modified`, and `Content-Range` validation, `.part` + `.part.state.json` persistence, exponential backoff retries, configurable speed limits (KB/s), and MP4 header verification.
- **Sequential 1-by-1 Playlist Queue**: Downloads selected items in order with a one-time playlist quality fallback prompt (`Apply to Entire Playlist`), per-item Pause/Resume/Cancel, and Retry Failed.
- **Storage Access Framework (SAF) & Subfolders**: Saves to `Downloads/AparatDownloader` by default or any user-selected folder with automatic playlist subfolders and collision policies (`AutoRename`, `Overwrite`, `Skip`).
- **Live Bilingual UI**: Instant **FA / EN** switching, **Ivory Light / Midnight Navy Dark** themes, and **Settings** controls for Font (`Gohar`, `IranNastaliq`, `Classic Serif`) and Text Size (`12–20 sp`).

## Build & Release via GitHub Codespaces / Actions
1. Unzip `AparatPlayListDownloader-Android.zip` in your GitHub repository root.
2. Commit and push to `main`, then create and push a tag (e.g., `v1.0.0`):
   ```bash
   git add .
   git commit -m "Add Universal Android version"
   git push origin main
   git tag v1.0.0
   git push origin v1.0.0
   ```
3. GitHub Actions (`.github/workflows/android-release.yml`) automatically runs `gradle testDebugUnitTest`, builds and signs `AparatPlayListDownloader-Universal.apk`, and publishes it to **Releases**.
