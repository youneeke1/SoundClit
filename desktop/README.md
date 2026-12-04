# SoundClit Desktop

The Windows client is being developed as a separate Kotlin/Compose Desktop application so the Android app remains stable.

## Build locally

Requirements: JDK 17 and Gradle 8.10.2.

```powershell
gradle --no-daemon createDistributable
```

The native Windows application image, including the `SoundClit.exe` launcher and runtime, is generated under `build/compose/binaries/main/app`.

## Port status

- [x] Native desktop project and Windows EXE packaging pipeline
- [x] Initial desktop shell, navigation, search field, and player dock
- [ ] SoundCloud session/authentication and API integration
- [ ] Real search, library, likes, and playlist loading
- [ ] Audio playback, queue, downloads, Wave, and Audio Visualizer
- [ ] Settings and final Windows UX validation

The initial shell is a development milestone, not yet a feature-complete SoundCloud client.
