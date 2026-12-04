# SoundClit Desktop

The Windows client is being developed as a separate Kotlin/Compose Desktop application so the Android app remains stable.

## Build locally

Requirements: JDK 17 and Gradle 8.10.2.

```powershell
gradle --no-daemon createDistributable
```

The native Windows application image, including the `SoundClit.exe` launcher and runtime, is generated under `build/compose/binaries/main/app`.

## Implemented in the current development branch

- [x] Native Windows EXE packaging and GitHub Actions ZIP artifact
- [x] Dark desktop shell and navigation
- [x] Browser-based SoundCloud login with persisted session and account name
- [x] Search tracks and load Wave recommendations
- [x] Owned playlists with cursor pagination
- [x] Liked tracks and playlist track pagination
- [x] Open playlists, create private/public playlists, and change playlist visibility
- [x] Progressive SoundCloud stream resolution with API/stream relay fallback
- [x] JavaFX Media audio engine, play/pause, seek, volume, next/previous
- [x] Playback queue, shuffle, repeat, and local listening history

## Not yet ported / not yet validated

- [ ] Complete parity with Android player behavior and all track formats
- [ ] Download manager and offline playback
- [ ] Wave track visualizer and separate Audio Visualizer
- [ ] Artist/album pages, reposts, comments, and full collection management
- [ ] Advanced settings, crossfade, speed/pitch, and final Windows UX validation
- [ ] End-to-end testing against a real SoundCloud account on Windows

This remains an active port, not a claim of feature parity. A successful CI build verifies packaging and compilation; live SoundCloud playback still needs real-account testing on Windows.
