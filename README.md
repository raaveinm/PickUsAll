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

- `shared` содержит экраны, навигацию, репозитории и синхронизацию. `core:database` хранит кэш Room v6 и очередь исходящих сообщений, `core:datastore` — сессии и настройки, `core:model` и `core:designsystem` — модели и UI-компоненты.
- Библиотека Steam поддерживает поиск и сортировку. Color Picker и личная очередь игр находятся в `shared/ui/canvas`. Экран магазина показывает сведения Steam и рейтинг ProtonDB.
- Отправка сообщений использует локальную очередь. При смене сервера неподтверждённые сообщения сохраняются для исходного сервера и аккаунта. После подключения клиент догоняет историю и повторяет отправку с исходным идентификатором. В клиенте есть репозиторий контактов и приглашений, часть действий ещё требует UI. Звонки один на один используют `features:impl-webrtc`.
- `features:notification` показывает локальные уведомления из новых сообщений WebSocket. По умолчанию видны имя отправителя и число новых сообщений. Текст включается в настройках приложения. Фоновая доставка зависит от ОС. [Подробности об уведомлениях](features/notification/README.md)
- Подтверждение удаления личного чата и очистка кэша на успешный ответ реализованы. Для работы нужен сервер с `DELETE /conversations/{conversationId}`. Текущая версия соседнего сервера этот маршрут не предоставляет.

## Проверка

```sh
./gradlew :shared:jvmTest :core:database:jvmTest :core:datastore:jvmTest
./gradlew :features:notification:jvmTest :features:impl-webrtc:jvmTest
```

Сценарии `ChatIntegrationTest` и `ChatEndToEndTest` запускаются при заданном `PICASSO_TEST_SERVER=host:port` и требуют отдельный сервер с тестовыми сессиями из `TestServer.kt`. Подробности структуры и сборки есть в [технических заметках](CLAUDE.md).
