# Pick Us All · приложение (front)

Клиент Picasso на Kotlin Multiplatform и Compose Multiplatform для Android, iOS и desktop (JVM). Сервер Picasso обслуживает вход через Steam, контакты, чат и сигналинг звонков. Библиотека игр и данные профиля загружаются через Steam API.

## Запуск

Используйте JDK 21 и Gradle Wrapper. Для Android понадобится Android SDK 37, для iOS — macOS с Xcode.

| Платформа | Команда или точка входа |
|---|---|
| Android | `./gradlew :androidApp:assembleDebug`, затем запуск на устройстве или эмуляторе из Android Studio |
| Desktop | `./gradlew :desktopApp:run` |
| iOS | Выполнить `cd iosApp && pod install`, открыть `iosApp.xcworkspace` в Xcode и запустить на устройстве или в симуляторе Apple Silicon |

Для функций Steam API задайте `STEAM_API_KEY` в `local.properties` или одноимённой переменной окружения. В настройках сервера добавьте и выберите адрес Picasso. Если сохранённый сервер недоступен в списке, приложение выбирает последний добавленный сервер с непустым адресом. Вход через Steam открывает браузер, приложение опрашивает сервер до завершения входа.

## Код и состояние функций

- `core:application` содержит HTTP-клиенты, репозитории, синхронизацию, управление серверами, жизненный цикл сообщений и регистрацию сервисов в Koin. Работает на JVM, Android и iOS без Compose. Платформенные зависимости пока ограничивают сборку этого модуля для нативного desktop.
- `core:profile` разбирает Steam ID, ссылки и имена профилей. Этот код общий для приложения и нативного моста.
- `core:database` хранит кэш Room v6 и очередь исходящих сообщений, `core:datastore` — сессии и настройки, `core:model` — модели.
- `presentation:shared` содержит Compose-экраны, навигацию, ViewModel и адаптеры ресурсов и клавиш. Рядом находятся `presentation:designsystem`, `presentation:webview` и заготовка `presentation:colorpicker`. Android, iOS и прежний desktop используют эту часть проекта.
- Библиотека Steam поддерживает поиск и сортировку. Color Picker и личная очередь игр находятся в `presentation/shared/src/commonMain/kotlin/com/raaveinm/picasso/ui/canvas`. Экран магазина показывает сведения Steam и рейтинг ProtonDB.
- Отправка сообщений использует локальную очередь. При смене сервера неподтверждённые сообщения сохраняются для исходного сервера и аккаунта. После подключения клиент догоняет историю и повторяет отправку с исходным идентификатором. В клиенте есть репозиторий контактов и приглашений, часть действий ещё требует UI. Звонки один на один используют `features:impl-webrtc`.
- `features:notification` показывает локальные уведомления из новых сообщений WebSocket. По умолчанию видны имя отправителя и число новых сообщений. Текст включается в настройках приложения. Фоновая доставка зависит от ОС. [Подробности об уведомлениях](features/notification/README.md)
- Подтверждение удаления личного чата и очистка кэша на успешный ответ реализованы. Для работы нужен сервер с `DELETE /conversations/{conversationId}`. Текущая версия соседнего сервера этот маршрут не предоставляет.

## Нативный desktop

`apps/desktopApp` — экран библиотеки Steam для профиля `76561198966516520`. Общий клиент `core:steam` выполняет GetOwnedGames через Ktor и разбирает ответ. Приложение передаёт ему `STEAM_API_KEY` из окружения или из `local.properties` в корне исходного проекта. Qt получает готовые строки модели через C ABI. Поиск и сортировка работают локально. CMake вызывает Gradle Wrapper для `bridge:native`, подключает сгенерированные библиотеку и заголовок и собирает `bridge/qt` и приложение. Нужны CMake 3.22+, Ninja, Qt 6.5+ с Quick и Concurrent, компилятор C++17 и окружение сборки Gradle. При необходимости укажите каталог Qt через `CMAKE_PREFIX_PATH`.

```sh
cmake --preset desktop-debug
cmake --build --preset desktop-debug
ctest --preset desktop-debug
./build/desktop-debug/picassoDesktop
```

Для Release замените `desktop-debug` на `desktop-release`. Проверено на macOS ARM64. Цели Linux x64 и Windows MinGW x64 требуют проверки на этих ОС. При изменении только QML повторная сборка пропускает Gradle.

Прототип ABI v1 принимает заимствованную строку UTF-8 до первого нулевого байта на время вызова. `picasso_profile_id` возвращает числовой Steam ID или 0, если запрос требует сетевого разрешения имени или некорректен. В QML результат передаётся десятичной строкой. `picasso_load_library` вызывается в рабочем потоке и передаёт игры через синхронный callback. Строки действительны до возврата из callback. Код 0 означает успех, 1 — неверные параметры, 2 — отказ Steam, 3 — закрытую библиотеку, 4 — ошибку загрузки или разбора. Полное ядро, сессии и хранилища к Qt пока не подключены. Прежний клиент `desktopApp` с JCEF остаётся доступен.

## Проверка

```sh
./gradlew jvmTest
./gradlew :androidApp:compileDebugKotlin :desktopApp:compileKotlin
./gradlew :presentation:shared:compileKotlinIosSimulatorArm64 :core:profile:macosArm64Test
```

Сценарии `ChatIntegrationTest` и `ChatEndToEndTest` запускаются при заданном `PICASSO_TEST_SERVER=host:port` и требуют отдельный сервер с тестовыми сессиями из `TestServer.kt`. Подробности структуры и сборки есть в [технических заметках](CLAUDE.md).
