# SoundClit

Android SoundCloud client project. The first CI build uses the open-source
[SoundCloud-Android](https://github.com/okeydw/SoundCloud-Android) project as its
application base, with SoundClit branding and a separate Android application ID.

## Build APK

Open the **Actions** tab and run **Build SoundClit APK**, or push a change to
this workflow or README. The workflow builds the Lite debug APK and publishes it
as the `SoundClit-Android-APK` artifact.

The build is currently pinned to upstream commit
`4b6ce5dd002dab317560070671af8d43dd3f6729`. The upstream MIT license and
source README are included with the artifact.

## Current baseline

The upstream client documents SoundCloud sign-in, playback, listening history
and statistics, downloads, and offline playback. SoundClit-specific work will
be tracked here as the project is adapted and verified.


CI uses the Android SDK preinstalled on GitHub-hosted runners and Gradle's setup action.
