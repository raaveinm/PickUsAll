# Pick Us All (Picasso)

Picasso is a Kotlin Multiplatform client for Steam libraries, profiles, messaging, and voice calls. Android, iOS, and the original JVM desktop client use Compose Multiplatform. The [native desktop client](#native-desktop-client) uses Qt 6 and QML.

The Picasso server handles Steam sign-in, contacts, chat, and call signaling. The clients fetch games and profiles from the Steam Web API.

## Run the Compose clients

Use JDK 21 and the Gradle Wrapper. Android requires Android SDK 37. iOS requires macOS, Xcode, and CocoaPods.

| Platform | Build and run |
|---|---|
| Android | Run `./gradlew :androidApp:assembleDebug`, then launch the app on a device or emulator from Android Studio. |
| Desktop (JVM) | Run `./gradlew :desktopApp:run`. |
| iOS | Run `cd iosApp && pod install`, open `iosApp.xcworkspace` in Xcode, and run the app on a device or an Apple silicon simulator. |

Set `STEAM_API_KEY` in the root `local.properties` file or as an environment variable to enable Steam Web API requests.

Add and select a Picasso server in the server settings. If the saved server is missing, the client selects the most recently added server with a nonempty address. Steam sign-in opens a browser while the app polls the server for confirmation.

## Project structure

| Module | Responsibility |
|---|---|
| `core:application` | HTTP clients, repositories, synchronization, server settings, messaging lifecycle, and Koin service registration. Runs without Compose on JVM, Android, and iOS. Some dependencies still lack native desktop support. |
| `core:steam` | Shared Ktor clients for Picasso authentication, the Steam Web API, Steam Store, and ProtonDB. |
| `core:messaging` | Conversations, contacts, invitations, profile hydration, wire formats, and synchronization shared by the Compose and Qt clients. |
| `core:profile` | Parsing Steam IDs, profile URLs, and vanity names for both Compose and Qt. |
| `core:model` | Shared data models. |
| `core:database` | Room cache (schema version 6) and outgoing message queue. |
| `core:datastore` | Sessions and preferences for the Compose clients. |
| `presentation:shared` | Compose screens, navigation, view models, and adapters for resources and keyboard input. |
| `presentation:designsystem`, `presentation:webview` | Shared UI components and platform web views. |

## Compose client features

- **Games.** Search and sort the Steam library. The [Canvas package](presentation/shared/src/commonMain/kotlin/com/raaveinm/picasso/ui/canvas) contains the Color Picker and personal game queue. The `presentation:colorpicker` module is a placeholder. The store screen shows game details and ProtonDB ratings.
- **Messaging.** Unacknowledged messages stay with the original server and account when you switch servers. After reconnecting, the client syncs history and retries each message with its original ID. The contacts and invitations repository supports some actions that still need UI controls.
- **Chat deletion.** The client asks for confirmation and clears the local cache after the server accepts `DELETE /conversations/{conversationId}`. This requires a server version that supports the endpoint.
- **Calls.** The `features:impl-webrtc` module supports one-on-one voice calls.
- **Notifications.** New WebSocket messages trigger local notifications. By default, notifications show the sender's name and the number of new messages. You can enable message previews in the application settings. See [Notifications](features/notification/README.md) for background delivery limits.

## Native desktop client

### Build and run

Install CMake 3.22 or later, Ninja, Qt 6.5 or later with Quick and Concurrent, a C++17 compiler, and JDK 21. Set `CMAKE_PREFIX_PATH` to the Qt installation directory if CMake cannot find Qt.

CMake invokes the Gradle Wrapper to build `bridge:native`, links the generated Kotlin/Native library using its C header, and builds `bridge/qt` and `apps/desktopApp`. QML-only changes skip the Gradle step.

```sh
cmake --preset desktop-debug
cmake --build --preset desktop-debug
ctest --preset desktop-debug
./build/desktop-debug/picassoDesktop
```

For a release build, replace `desktop-debug` with `desktop-release` in all four commands. The build has been verified on macOS ARM64. Linux x64 and Windows MinGW x64 still need verification on their respective platforms.

### Navigation

Use the top bar to open the library, game queue, chats, friends, or settings. Select an avatar to view a profile or a cover to view a game. Use the back arrow or **Alt + Left Arrow** to go back.

The game queue lasts for the current session. Calls and settings outside the server section remain demos. The original `desktopApp` client with JCEF remains available.

### Chats, contacts, and groups

Sign in to Picasso to use messaging. Guest mode only supports public Steam data. Under **Friends**, search for a Steam profile, open it, and send a contact request. The **Requests** tab lists incoming and outgoing requests and group invitations. **Contacts** lets you open a direct chat, change a contact's level, block or unblock someone, or remove a contact.

Create a group from **Chats** or **Friends → Groups**. Select contacts to invite, then use **Members** to see who has joined or invite additional contacts. Invitations require acceptance. Use the chat menu to delete a direct conversation for both participants. Right-click or press and hold a message to start selecting. Click additional messages to select up to 100. The chat toolbar lets you copy the selection or delete your own messages from it. Press Escape or deselect the last message to return to the conversation.

The Qt client opens one authenticated WebSocket per active session. Room stores a separate database for each server and account under the application's local data directory. When the connection returns, the shared coordinator syncs history and resends pending messages using their original client IDs. Signing out clears the displayed data and leaves the account's disk cache available for the next sign-in.

Native messaging has been verified on macOS ARM64 with a local test server. Linux x64 still needs runtime verification. The current Room and bundled SQLite versions do not provide MinGW x64 artifacts, so Windows builds exclude the messaging bridge.

### Steam sign-in and server selection

The first launch opens public profile `76561198966516520` in guest mode. Select **Sign in through Steam** and complete sign-in in your default browser. The client polls `/auth/steam/poll` for up to four minutes. You can cancel at any time.

The default server is `https://pickusall.raaveinm.space`. Set `PICASSO_SERVER` to override it before selecting a server. The address saved under **Settings → Servers** takes precedence. Local development servers can use HTTP on the loopback interface.

On macOS, the client stores a separate session for each server in Keychain. On other platforms, sessions last until you close the app. Signing out clears the local session and requests revocation from the server. Qt and Compose Desktop use separate session storage.

### Steam Web API and store

Steam Web API access requires a separate `STEAM_API_KEY` even after sign-in. Set it in the environment or in the root `local.properties` file. Steam privacy settings and API key permissions determine which profiles, friends, and libraries you can access.

Under **Friends → Search Steam**, enter a Steam ID, vanity name, or profile URL. Open the profile to browse its library. You can search and sort the loaded games locally.

The game page loads Steam Store details, prices, and screenshots for the selected country and language. It fetches the ProtonDB rating independently. QML loads the images. The store link opens in the default browser.

### Native bridge (ABI v1)

The bridge borrows null-terminated UTF-8 input strings for the duration of each call. Copy callback strings before the callback returns.

- `picasso_profile_id` returns a numeric Steam ID or zero for invalid input or a name that requires a network lookup. QML receives Steam IDs as decimal strings to preserve precision.
- `picasso_load_library` runs on a worker thread and passes each game to a synchronous callback.
- `picasso_steam_request` passes serialized KMP responses to a Qt worker thread. C++ handles authentication tokens and keeps them out of QML.

| Library status code | Meaning |
|---|---|
| 0 | Success |
| 1 | Invalid arguments |
| 2 | Steam denied the request |
| 3 | Private library |
| 4 | Network or parsing error |

## Verification

```sh
./gradlew jvmTest
./gradlew :androidApp:compileDebugKotlin :desktopApp:compileKotlin
./gradlew :presentation:shared:compileKotlinIosSimulatorArm64 :core:profile:macosArm64Test
```

`ChatIntegrationTest` and `ChatEndToEndTest` require `PICASSO_TEST_SERVER=host:port` and a dedicated server with the test sessions described in [TestServer.kt](core/application/src/jvmTest/kotlin/com/raaveinm/picasso/TestServer.kt). See the [technical notes](CLAUDE.md) for more on the project structure and build.
