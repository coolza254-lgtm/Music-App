# Hello Music

An offline local music player for Android built with **Kotlin**, **Jetpack Compose (Material 3)**, **AndroidX Media3**, and **Room**.

## Features
- **Modern Minimal UI + Dynamic Color:** Automatically extracts colors from the current song's album art using the Palette API for smooth full-screen and Mini Player gradients.
- **Local Music Library & Folder Browser:** Scans MP3, FLAC, WAV, M4A, and OGG files via MediaStore with Songs, Folders, Albums, Artists, and Search views.
- **In-App Tag Editor & File Manager:** Edit Title, Artist, Album, Album Artist, Genre, Year, Track #, pick or remove album cover art (embedded via JAudioTagger), rename files, and delete files with Android Scoped Storage support.
- **Background Playback (Media3):** Full ExoPlayer + `MediaSessionService` support for lockscreen, notification, and Bluetooth media controls, plus Queue, Shuffle, and Repeat.
- **Sleep Timer:** Countdown presets, custom duration with smooth volume fade-out, and stop-after-current-track mode.
- **Playlists, Favorites & Listening Stats:** Stored locally with Room — track total listening time, play counts, top songs, and top artists.

## Build
```bash
./gradlew assembleDebug
```
The debug APK will be generated at `app/build/outputs/apk/debug/app-debug.apk`.
