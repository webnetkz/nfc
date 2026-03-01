# NFC

Простое Android-приложение для локальной работы с NFC/RFID-метками на телефоне.

Приложение хранит данные только на устройстве, умеет считывать NFC-метки, сохранять их по имени, выбирать активную метку и использовать ее как текущую для NFC HCE-эмуляции.

## Что умеет приложение

- Один основной экран без нижнего меню.
- Автоматическое считывание метки при поднесении к телефону.
- Автоматическое открытие модального окна с полем `Название` и кнопкой `Сохранить`.
- Локальное хранение списка сохраненных меток на телефоне.
- Выбор активной метки по нажатию на карточку.
- Удаление сохраненных меток.
- HCE-сервис для отдачи активной NFC-метки через телефон.
- Определение типа NFC-ключа:
  - `Mifare Classic UID`
  - `Mifare Ultralight UID`
  - `NFC UID (другой тип)`

## Ограничения

- Встроенный NFC телефона работает на `13.56 МГц`.
- `EM-Marine 125 кГц` и другие LF-метки встроенным NFC телефона не считываются.
- Для `125 кГц` нужен внешний ридер `USB` или `Bluetooth`.
- Возможность записи или эмуляции через внешний ридер зависит от конкретной модели ридера и его протокола.

## Как работает приложение

1. Пользователь открывает приложение.
2. Телефон включает `NfcAdapter.enableReaderMode`.
3. При поднесении NFC-метки приложение получает UID и пытается определить тип.
4. Сразу появляется модальное окно сохранения.
5. Пользователь вводит название и сохраняет метку.
6. Сохраненная метка попадает в локальный список.
7. При нажатии на метку она становится активной.
8. Кнопка `Исползовать` подтверждает выбор активной метки.

## Технологии

- Kotlin
- Android SDK
- Jetpack Compose
- Material 3
- `SharedPreferences` для локального хранения
- `HostApduService` для HCE
- Gradle Kotlin DSL

## Структура проекта

```text
Domofon/
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/
│       ├── androidTest/
│       ├── test/
│       └── main/
│           ├── AndroidManifest.xml
│           ├── ic_launcher-playstore.png
│           ├── java/com/appswebnetkz/domofon/
│           │   ├── MainActivity.kt
│           │   ├── data/
│           │   │   ├── SavedTag.kt
│           │   │   └── TagRepository.kt
│           │   ├── nfc/
│           │   │   └── NfcCardEmulationService.kt
│           │   └── ui/theme/
│           │       ├── Color.kt
│           │       ├── Theme.kt
│           │       └── Type.kt
│           └── res/
│               ├── drawable*/
│               ├── mipmap*/
│               ├── values/
│               │   ├── colors.xml
│               │   ├── strings.xml
│               │   └── themes.xml
│               └── xml/
│                   ├── apduservice.xml
│                   ├── backup_rules.xml
│                   └── data_extraction_rules.xml
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/
├── build.gradle.kts
├── gradle.properties
├── settings.gradle.kts
├── gradlew
├── gradlew.bat
└── .gitignore
```

## Ключевые файлы

### `/Users/mac/AndroidStudioProjects/Domofon/app/src/main/java/com/appswebnetkz/domofon/MainActivity.kt`

Основной экран приложения:

- читает NFC-метки
- открывает модальное окно сохранения
- показывает список сохраненных меток
- назначает активную метку
- запускает логику использования активной метки

### `/Users/mac/AndroidStudioProjects/Domofon/app/src/main/java/com/appswebnetkz/domofon/data/TagRepository.kt`

Локальное хранилище меток через `SharedPreferences`.

Хранит:

- `id`
- `name`
- `uidHex`
- `keyType`
- `scannedAt`
- `activeTagId`

### `/Users/mac/AndroidStudioProjects/Domofon/app/src/main/java/com/appswebnetkz/domofon/nfc/NfcCardEmulationService.kt`

HCE-сервис, который отвечает на APDU-запросы и отдает данные активной метки.

### `/Users/mac/AndroidStudioProjects/Domofon/app/src/main/res/xml/apduservice.xml`

Описание HCE-сервиса и AID, с которым работает эмуляция.

### `/Users/mac/AndroidStudioProjects/Domofon/app/src/main/AndroidManifest.xml`

Содержит:

- `android.permission.NFC`
- `uses-feature` для NFC
- регистрацию `MainActivity`
- регистрацию `NfcCardEmulationService`

## Иконки и изображения

В проекте используются:

- launcher icons в `mipmap-*`
- adaptive icons в `mipmap-anydpi-v26`
- notification icon `ic_stat_name.png` в `drawable-*`
- `ic_launcher-playstore.png` для публикации

Если после замены иконок Android показывает старую иконку:

1. удалите старую версию приложения с телефона
2. установите APK заново
3. при необходимости очистите кэш лаунчера

## Сборка

### Debug APK

```bash
./gradlew :app:assembleDebug
```

Результат:

```text
app/build/outputs/apk/debug/app-debug.apk
```

### Release AAB

```bash
./gradlew :app:bundleRelease
```

Результат:

```text
app/build/outputs/bundle/release/app-release.aab
```

## Подпись для публикации

`bundleRelease` в текущем проекте сам по себе не настраивает upload signing key в Gradle.

Поэтому есть два варианта:

1. Настроить `signingConfig` в `app/build.gradle.kts`
2. Подписывать готовый `.aab` внешне через `jarsigner`

Для Google Play все загружаемые `.aab` должны быть подписаны.

Важно:

- upload key нужно сохранить
- все следующие обновления приложения должны быть подписаны тем же ключом
- `keystore/` не должен попадать в git

## Локальные и служебные файлы

В репозиторий не должны попадать:

- `local.properties`
- `keystore/`
- `app/build/`
- `.gradle/`
- `.kotlin/`

Это уже учтено в `.gitignore`.

## Текущее состояние проекта

Сейчас приложение реализует минимальный рабочий поток для NFC:

- считывание
- сохранение
- выбор активной метки
- локальная HCE-эмуляция

Проект не содержит:

- удаленного API
- облачной синхронизации
- базы данных Room
- внешнего USB/Bluetooth SDK для `125 кГц`

## Что можно добавить дальше

- поддержку внешнего `125 кГц` ридера по `USB OTG`
- поддержку `Bluetooth` ридера
- отдельный экран настроек
- экспорт и импорт сохраненных меток
- шифрование локального хранилища
- журнал операций
- фильтрацию и поиск по списку меток

## Репозиторий

GitHub:

[https://github.com/webnetkz/nfc](https://github.com/webnetkz/nfc)
