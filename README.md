# SoundClit

Неофициальный Android-клиент SoundCloud в стиле Liquid Glass / Frutiger Aero.
Свой брендинг, свой `applicationId` и свои доработки.

## Версия и артефакт

Текущая версия — 0.5.9 (versionCode 25). Имя собранного APK:
`SoundClit-0.5.9-full-debug.apk`.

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
стриминг, обложки, рекомендации и тексты песен. Исходников бэкенда в
репозитории нет, без него приложение не работает.

## Релизы

Релиз собирает workflow `.github/workflows/release.yml` по тегу:

```bash
git tag v0.5.9 && git push origin v0.5.9
```

Он проверяет, что тег совпадает с `appVersionName`, прогоняет тесты, собирает
оба флейвора и прикладывает к релизу `SoundClit-<версия>-full.apk`,
`SoundClit-<версия>-lite.apk` и `SHA256SUMS.txt`. Релиз создаётся черновиком —
публикуется вручную.

Апдейтер в приложении смотрит только опубликованные релизы и только ассеты без
`-debug` в имени, поэтому debug-сборки не будут предлагаться как обновление.

### Ключ подписи

Без ключа релиз содержит debug-сборки (`…-debug.apk`) — только для теста. Для
настоящих релизов добавь в **Settings → Secrets and variables → Actions**:

| секрет | значение |
| --- | --- |
| `KEYSTORE_BASE64` | результат `base64 -w0 release.keystore` |
| `KEYSTORE_PASSWORD` | пароль хранилища |
| `KEY_ALIAS` | алиас ключа |
| `KEY_PASSWORD` | пароль ключа |

Ключ создаётся один раз и хранится отдельно от репозитория:

```bash
keytool -genkeypair -keystore release.keystore -alias soundclit \
  -keyalg RSA -keysize 4096 -validity 10000
```

Подпись должна быть неизменной между версиями: с другим ключом обновление
поверх старой установки не встанет, а обмен между Lite и Full перестанет
работать — Android сверяет подписи.
