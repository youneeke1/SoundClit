# SoundClit

Неофициальный Android-клиент SoundCloud в стиле Liquid Glass / Frutiger Aero.
База — открытый проект [SoundCloud-Android](https://github.com/okeydw/SoundCloud-Android)
(MIT, коммит `4b6ce5dd002dab317560070671af8d43dd3f6729`). Исходники лежат в этом
репозитории целиком, отдельно ничего не скачивается. Брендинг, свой
`applicationId` и доработки — SoundClit.

## Версия и артефакт

Текущая ветка — `0.5.1` (versionCode 17). Имя собранного APK:
`SoundClit-0.5.1-full-debug.apk`.

## Сборка

CI: **Actions → Build SoundClit APK** (или любой push). Workflow прогоняет
`testFullDebugUnitTest`, собирает `assembleFullDebug` и выкладывает APK
артефактом `SoundClit-Android-APK` (скачивание артефакта требует входа в GitHub).

Локально нужен Android SDK (compileSdk 35) и JDK 17:

```bash
echo "sdk.dir=/path/to/Android/Sdk" > local.properties
./gradlew testFullDebugUnitTest assembleFullDebug
```

Готовый APK: `app/build/outputs/apk/full/debug/`.

## Flavors

| flavor | applicationId | что это |
| --- | --- | --- |
| `lite` | `app.soundclit.android` | компактный интерфейс |
| `full` | `app.soundclit.android.full` | glass-UI, расширенный плеер, библиотека, статистика |

Обе версии могут обмениваться скачанными треками и локальными плейлистами,
если установлены обе и подписаны одним ключом.

## Зависимость от бэкенда

Клиент работает только через закрытый API `*.scnative.dev`: вход в SoundCloud,
стриминг, обложки, рекомендации, тексты песен, подписка Star. Исходников
бэкенда в репозитории нет, без него приложение не работает.

## Лицензия

Код базы распространяется по MIT — текст в `UPSTREAM-LICENSE-MIT.txt`,
происхождение в `UPSTREAM-SOURCE.txt`, README базы в `UPSTREAM-README.md`.
