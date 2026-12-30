# Paste Tool

A chat-style, two-way clipboard bridge between your phone and a computer on the same Wi-Fi network — no account, no cloud.

- **Computer → phone**: send text from the computer webpage; it appears as an incoming bubble in the phone conversation, where you tap **Copy**.
- **Phone → computer**: copy text on the phone and tap **Send phone clipboard** (or type a message in the composer); it appears automatically in the webpage conversation, where you click **Copy**.

## Features

- **Conversation on the phone**:
  - Chat bubbles: messages sent from this phone are on the right (accent color); messages sent from the computer are on the left with a **Copy** action that puts them on the phone clipboard.
  - **Composer at the bottom**: type a message and tap **Send**, or tap **Send phone clipboard** to send whatever is currently on the phone clipboard. Duplicate guard when the clipboard equals the latest message.
  - Auto-scrolls to the newest message; timestamps shown as `HH:mm` today, `MM-dd HH:mm` for older messages; line breaks and indentation are preserved.
  - Keyboard-aware layout (composer stays above the soft keyboard).
- **Web Admin over Wi-Fi** (computer browser):
  - Tap **Web Admin** on the phone to start the embedded HTTP server (NanoHTTPD) and show a URL with an access token.
  - **Conversation view**: live chat thread (auto-refreshes every 1.5 s); messages from the phone appear on the left, messages sent from the computer on the right.
  - Every message bubble has **Copy** (copies to the computer clipboard, using an `execCommand('copy')` fallback so it works over the local `http://` address) and **Delete**, plus a **Clear all** button for the conversation.
  - **Composer** at the bottom: type or paste text, click **Send to phone** (or Ctrl+Enter). Text is saved exactly as pasted, including line breaks and indentation.
  - Every request requires the token from the URL; requests without a valid token receive `401`.
  - Runs in a foreground service with a notification, so it keeps working when the app is in the background. Stop it from the Web Admin screen or the notification.
  - Changes made on either side appear immediately: the webpage polls the phone and the phone refreshes from a local broadcast.
- **Themes**: Light (default), Dark, Mori Soft, and Mori Forest; bubble colors adapt to each theme; the choice is saved across launches.
- **Font size**: tap **Font** in the header to choose Small, Default, Large, or Extra large; saved across launches.
- **Help**: the home guide and header **Help** explain the two-way workflow.

## Screens

| Screen | Purpose |
| --- | --- |
| `MainActivity` | Paste Tool chat: bubbles, Copy on received messages, composer, Send phone clipboard |
| `WebAdminActivity` | Start/stop the local web admin server and show/copy its URL |

## Project Structure

```text
app/src/main/
├── java/com/example/codereader/
│   ├── BaseActivity.kt              # Applies the saved font size to all activities
│   ├── MainActivity.kt              # Paste Tool chat UI: bubbles, composer, clipboard actions
│   ├── Clip.kt                      # Clip model and clipboard text validation
│   ├── ClipDbHelper.kt              # SQLite schema and queries for clips
│   ├── WebAdminServer.kt            # NanoHTTPD server: web page + clip JSON API
│   ├── WebAdminServerManager.kt     # Server lifecycle, Wi-Fi IP, token, URL
│   ├── WebAdminService.kt           # Foreground service keeping server alive
│   ├── WebAdminActivity.kt          # Start/stop screen with URL and copy button
│   ├── FontSizeManager.kt           # Font size options, persistence, context wrapping
│   ├── ThemeManager.kt              # Four selectable themes
│   └── EdgeToEdgeUtils.kt           # Edge-to-edge inset handling
├── assets/
│   └── web_admin.html               # Embedded web admin page (HTML/CSS/JS)
└── res/
    ├── drawable/                    # Icons, clip card background, adaptive icon layers
    ├── layout/                      # Screen and clip item layouts
    ├── mipmap-*/                    # Launcher icons (legacy PNGs + adaptive icons)
    └── values/                      # Strings (English UI), colors, themes
```

Unit tests live in `app/src/test/java/com/example/codereader/` (`ClipValidatorTest`).

## Web Admin API

The embedded server binds to the phone's Wi-Fi IPv4 address on the first free port from `8080` to `8089`. The full URL (including `?token=<token>`) is shown in the app after starting the service; the token is generated once with `SecureRandom` and stored in the app's private `SharedPreferences`.

Every request must include `?token=<token>`.

| Method | Path | Description |
| --- | --- | --- |
| `GET` | `/` | Web admin page (HTML/CSS/JS) |
| `GET` | `/api/clips` | All stored clips, newest first (up to 200): `[{ "id", "content", "source", "createdAt" }]` |
| `POST` | `/api/clips` | Send text from the computer to the phone: `{ "content": "..." }`; stored with `source: "computer"` |
| `DELETE` | `/api/clips?source=phone\|computer` | Clear clips from one side; omit `source` to clear all |
| `DELETE` | `/api/clips/{id}` | Delete one clip |

Example clip returned by `GET /api/clips`:

```json
{
  "id": 3,
  "content": "hello from the phone\nsecond line",
  "source": "phone",
  "createdAt": 1798631070203
}
```

Behavior and errors:

- `content` is required and may be multiline; line endings are normalized to `\n`, and indentation/blank lines are kept exactly. Maximum length is 500,000 characters.
- `source` is `"phone"` for clips sent from the phone app and `"computer"` for clips sent from the webpage.
- `createdAt` is epoch milliseconds; the webpage formats it for display.
- Request bodies are limited to 1 MB.
- Invalid input returns `400` with `{ "success": false, "error": "..." }` (for example `Text is required`).
- Missing IDs return `404`; missing or wrong token returns `401`; unknown routes return `404`.

## Tech Stack

- Kotlin
- Android SDK `compileSdk` / `targetSdk` 37, `minSdk` 24
- SQLite via `SQLiteOpenHelper`
- AppCompat + Material Components (`TabLayout`)
- ConstraintLayout
- NanoHTTPD (embedded local web server)
- JUnit for unit tests

## Permissions

| Permission | Purpose |
| --- | --- |
| `INTERNET` | Serve the local web admin page and API |
| `ACCESS_NETWORK_STATE` | Network state access for the local server |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | Keep the web admin server running in the background with a notification |
| `POST_NOTIFICATIONS` | Show the foreground service notification (Android 13+) |

`WebAdminActivity` and `WebAdminService` are not exported; they are only started from within the app.

## Database

Database name: `paste_tool.db` (version 1)

Table `clips`:

| Column | Type | Notes |
| --- | --- | --- |
| `id` | INTEGER PRIMARY KEY | Continuous `1..N` numbering |
| `content` | TEXT NOT NULL | Clipboard text (may contain newlines) |
| `source` | TEXT NOT NULL | `phone` or `computer` |
| `created_at` | INTEGER NOT NULL | Epoch milliseconds; indexed |

Clipboard access notes:

- Reading the phone clipboard happens only when you tap **Send phone clipboard** while the app is in the foreground (required on Android 10+).
- Copying to the phone clipboard uses `ClipboardManager`; on Android 13+ the system shows its own copy confirmation.
- On Android 12+, the system may also show a toast when the app reads the clipboard, which is expected.

## Build and Run

Requirements: Android Studio (or Android SDK + JDK 11) and a connected device/emulator.

```powershell
# Windows
.\gradlew.bat testDebugUnitTest assembleDebug

# macOS / Linux
./gradlew testDebugUnitTest assembleDebug
```

Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`

Release build:

```powershell
.\gradlew.bat assembleRelease
```

Release APK output: `app/build/outputs/apk/release/app-release.apk`. It is currently signed with the local debug key so it can be installed directly and can update existing debug installs; replace the signing config with your own release keystore before publishing on an app store.

Install on a connected device:

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

## Usage

1. Open Paste Tool on the phone.
2. Tap **Web Admin** → **Start service**. The screen shows a URL such as `http://192.168.1.20:8080/?token=...`.
3. On a computer connected to the same Wi-Fi or hotspot, open that URL in a browser.
4. **Computer → phone**: type or paste text into the composer on the webpage and click **Send to phone**. The message appears on the right side of the webpage conversation; on the phone it appears as an incoming bubble on the left — tap **Copy** on it, then paste anywhere on the phone.
5. **Phone → computer**: copy text on the phone in any app, open Paste Tool, and tap **Send phone clipboard** (or type a message in the composer and tap **Send**). The webpage conversation updates automatically; click **Copy** on the message (or **Delete** / **Clear all**) and paste anywhere on the computer.
6. Use **Delete** / **Clear** on the webpage to remove old clips. Stop the service from **Web Admin** or the notification when done.

## Troubleshooting

- **Page does not open**: make sure the phone and computer are on the same Wi-Fi/hotspot and the router does not enable client isolation (AP isolation).
- **`401` response**: the URL is missing the token or has an outdated token; copy the URL again from the phone screen.
- **Start fails**: the phone may not be connected to Wi-Fi/hotspot, or ports `8080`–`8089` may all be occupied.
- **Copy on the webpage fails**: some browsers restrict clipboard scripts; the fallback usually works on a button click — if not, select the text and press Ctrl+C.
- **Phone clipboard appears empty**: make sure you copied plain text, not an image or file; on some phones, sensitive content (passwords) is hidden from other apps.
- **A new message did not jump into view on the webpage**: the page only auto-scrolls when you are near the bottom; it always scrolls after sending or deleting.
- **Service stops in the background**: some phone manufacturers aggressively kill background apps; allow background activity/battery for this app if needed.
- **Changes not visible**: leave and return to the app screen; it reloads messages from SQLite on resume (and immediately on web changes while visible). The webpage refreshes automatically every 1.5 s.

## Support

If this app helps you, you can buy the author a coffee via WeChat:

<img src="screenshots/zanshangma.png" width="240" alt="WeChat 赞赏码">

## License

MIT — see [LICENSE](LICENSE).
