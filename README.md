# SoundClit

Android SoundCloud client project. The first CI build uses the open-source
[SoundCloud-Android](https://github.com/okeydw/SoundCloud-Android) project as its
application base, with SoundClit branding and a separate Android application ID.

## Build APK

Open the **Actions** tab and run **Build SoundClit APK**, or push a change to
this workflow or README. The workflow builds the Full debug APK (glass UI, expanded player, library, settings, and analytics) and publishes it
as the `SoundClit-Android-APK` artifact.

The build is currently pinned to upstream commit
`4b6ce5dd002dab317560070671af8d43dd3f6729`. The upstream MIT license and
source README are included with the artifact.

## Current baseline

The Full flavor is the primary SoundClit build. It includes the expanded Compose interface, SoundCloud sign-in, playback, library, listening history and statistics, settings, queue and player tools, and offline library/download management. The visual system is customized toward Liquid Glass / Frutiger Aero with sky-blue, aqua, and soft green surfaces.


CI uses the Android SDK preinstalled on GitHub-hosted runners and Gradle's setup action.


## 0.8.0 interface rebuild

This branch now includes a broader redesign of home, profile, search, collection detail layouts, track rows, navigation, and shared settings surfaces.

## 0.7.0 redesign

This branch contains the SoundClit liquid-glass refresh, turquoise adaptive launcher branding, and drag-to-preview / release-to-seek waveform behavior.
