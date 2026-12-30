# Paste Tool

A chat-style, two-way clipboard bridge for text and images between your phone and a computer on the same Wi-Fi network — no account, no cloud.

- **Computer → phone**: send text or an image from the computer webpage; it appears as an incoming bubble in the phone conversation, where you tap **Copy** (or **Save** on the webpage).
- **Phone → computer**: copy text or an image (such as a screenshot) on the phone and tap **Send phone clipboard**, or type a message in the phone composer; it appears automatically in the webpage conversation, where you click **Copy** or **Save**.

## Features

- **Conversation on the phone**:
  - Chat bubbles show the sender name (**Phone** or **Computer**): messages sent from this phone are on the right (accent color); messages sent from the computer are on the left. Text bubbles have a **Copy** action; received image bubbles have **Copy** (puts the image on the phone clipboard through a `FileProvider` URI) and **Save** (writes the image to the phone gallery under `Pictures/PasteTool`). On Android 10+ saving uses `MediaStore` with no permission; on Android 7–9 it asks for storage permission. Images are named `paste_YYYYMMDD_HHmmss.<ext>`.
  - **Composer at the bottom**: type a message and tap **Send**, tap **Send phone clipboard** to send whatever is currently on the phone clipboard (text or an image/screenshot), or tap **Pick image** to choose a photo/screenshot with the system picker. Duplicate guard when text equals the latest message.
  - **Images**: images are stored privately in the app, shown as scaled previews in the chat, and removed from storage when the message is deleted. Maximum image size is 10 MB. Clipboard image detection checks every clip item (URI, Intent stream, clip MIME types, the content resolver's MIME type and common image file signatures), so it also handles clipboards that report generic MIME types; if a phone's clipboard image cannot be read by third-party apps, **Pick image** is the fallback.
  - **Full-screen image viewer**: tap any image bubble to open it full screen (dark background, sender shown in the top bar). Pinch to zoom, double-tap to toggle between fit and 2.5× zoom, drag to pan, Back or the arrow to close. The screen stays on while viewing.
  - Auto-scrolls to the newest message; timestamps shown as `HH:mm` today, `MM-dd HH:mm` for older messages; line breaks and indentation are preserved.
  - Keyboard-aware layout (composer stays above the soft keyboard).
- **Web Admin over Wi-Fi** (computer browser):
  - Tap **Web Admin** on the phone to start the embedded HTTP server (NanoHTTPD) and show a URL with an access token.
  - **Conversation view**: live chat thread (auto-refreshes every 1.5 s) showing both text and image messages with sender names (**Phone** / **Computer**); messages from the phone appear on the left, messages sent from the computer on the right.
  - Every text bubble has **Copy** (uses an `execCommand('copy')` fallback so it works over the local `http://` address) and **Delete**. Image bubbles have **Copy** (best effort, see below), **Save** (downloads the image) and **Delete** — except images sent from this computer, which only have **Copy** and **Delete** because they already exist on the computer. Clicking an image opens it full size. **Clear all** empties the conversation.
  - **Composer** at the bottom: type or paste text and click **Send to phone** (or Ctrl+Enter); send an image by pasting it anywhere on the page, dragging and dropping it, or clicking **Send image**. Images are limited to 10 MB.
  - Every request requires the token from the URL; requests without a valid token receive `401`.
  - Runs in a foreground service with a notification, so it keeps working when the app is in the background. Stop it from the Web Admin screen or the notification.
  - Changes made on either side appear immediately: the webpage polls the phone and the phone refreshes from a local broadcast.
  - **Copying images on the webpage**: browsers only allow writing images to the clipboard from secure contexts; over the local `http://` address the fallback selects the image and copies it (works in Chromium-based browsers), and **Save** always works.
- **Themes**: Light (default), Dark, Mori Soft, and Mori Forest; bubble colors adapt to each theme; the choice is saved across launches.
- **Font size**: tap **Font** in the header to choose Small, Default, Large, or Extra large; saved across launches.
- **Help**: the home guide and header **Help** explain the two-way workflow.

## Screens

| Screen | Purpose |
| --- | --- |
| `MainActivity` | Paste Tool chat: text/image bubbles, Copy/Save on received messages, composer, Send phone clipboard, Pick image |
| `ImageViewerActivity` | Full-screen image viewer with pinch/double-tap zoom and drag-to-pan |
| `WebAdminActivity` | Start/stop the local web admin server and show/copy its URL |

## Project Structure

```text
app/src/main/
├── java/com/example/codereader/
│   ├── BaseActivity.kt              # Applies the saved font size to all activities
│   ├── MainActivity.kt              # Paste Tool chat UI: bubbles, composer, clipboard actions
│   ├── Clip.kt                      # Clip model (text/image), clipboard text validation
│   ├── ClipDbHelper.kt              # SQLite schema and queries for clips
│   ├── ClipMedia.kt                 # Stores/decodes shared images in filesDir/media
│   ├── WebAdminServer.kt            # NanoHTTPD server: web page + clip/image API
│   ├── WebAdminServerManager.kt     # Server lifecycle, Wi-Fi IP, token, URL
│   ├── WebAdminService.kt           # Foreground service keeping server alive
│   ├── WebAdminActivity.kt          # Start/stop screen with URL and copy button
│   ├── FontSizeManager.kt           # Font size options, persistence, context wrapping
│   ├── ThemeManager.kt              # Four selectable themes
│   └── EdgeToEdgeUtils.kt           # Edge-to-edge inset handling
├── assets/
│   └── web_admin.html               # Embedded web admin page (HTML/CSS/JS)
└── res/
    ├── drawable/                    # Icons, bubble/input backgrounds, adaptive icon layers
    ├── layout/                      # Screen and message bubble layouts
    ├── mipmap-*/                    # Launcher icons (legacy PNGs + adaptive icons)
    ├── values/                      # Strings (English UI), colors, themes
    └── xml/                         # Backup rules and FileProvider paths (file_paths.xml)
```

Unit tests live in `app/src/test/java/com/example/codereader/` (`ClipValidatorTest`).

## Web Admin API

The embedded server binds to the phone's Wi-Fi IPv4 address on the first free port from `8080` to `8089`. The full URL (including `?token=<token>`) is shown in the app after starting the service; the token is generated once with `SecureRandom` and stored in the app's private `SharedPreferences`.

Every request must include `?token=<token>`.

| Method | Path | Description |
| --- | --- | --- |
| `GET` | `/` | Web admin page (HTML/CSS/JS) |
| `GET` | `/api/clips` | All stored clips, newest first (up to 200); each has `id`, `content`, `source`, `createdAt`, `type` (`text` or `image`) and, for images, `mimeType`, `width`, `height`, `imageUrl` |
| `POST` | `/api/clips` | Send text from the computer to the phone: `{ "content": "..." }`; stored with `source: "computer"` |
| `POST` | `/api/clips/image` | Send an image from the computer to the phone: raw image bytes as the request body with `Content-Type: image/*` (max 10 MB); stored with `source: "computer"` |
| `GET` | `/api/media/{fileName}` | Download/picture a stored image (requires token) |
| `DELETE` | `/api/clips?source=phone\|computer` | Clear clips from one side (and their image files); omit `source` to clear all |
| `DELETE` | `/api/clips/{id}` | Delete one clip (and its image file) |

Example clips returned by `GET /api/clips`:

```json
[
  {
    "id": 3,
    "content": "hello from the phone\nsecond line",
    "source": "phone",
    "createdAt": 1798631070203,
    "type": "text"
  },
  {
    "id": 4,
    "content": "",
    "source": "phone",
    "createdAt": 1798631099999,
    "type": "image",
    "mimeType": "image/png",
    "width": 1080,
    "height": 2400,
    "imageUrl": "/api/media/img_1798631099999_ab12cd34.png"
  }
]
```

Behavior and errors:

- Text `content` is required for `POST /api/clips` and may be multiline; line endings are normalized to `\n`, and indentation/blank lines are kept exactly. Maximum length is 500,000 characters.
- `source` is `"phone"` for clips sent from the phone app and `"computer"` for clips sent from the webpage.
- Image uploads are validated by decoding their dimensions with Android's `BitmapFactory`; empty, corrupt or oversized files return `400` (for example `Not a valid image`, `Image is too large (max 10 MB)`). Images are stored in the app's private `filesDir/media` directory.
- Image `imageUrl` values are relative paths; append `?token=<token>` (the webpage does this automatically) to load them.
- `createdAt` is epoch milliseconds; the webpage formats it for display.
- JSON request bodies are limited to 1 MB; image uploads to 10 MB.
- Invalid input returns `400` with `{ "success": false, "error": "..." }` (for example `Text is required`).
- Missing IDs/image files return `404`; missing or wrong token returns `401`; unknown routes return `404`.

## Tech Stack

- Kotlin
- Android SDK `compileSdk` / `targetSdk` 37, `minSdk` 24
- SQLite via `SQLiteOpenHelper`
- AppCompat + Material Components
- ConstraintLayout
- AndroidX `FileProvider` (shares stored images with the phone clipboard)
- NanoHTTPD (embedded local web server)
- JUnit for unit tests

## Permissions

| Permission | Purpose |
| --- | --- |
| `INTERNET` | Serve the local web admin page and API |
| `ACCESS_NETWORK_STATE` | Network state access for the local server |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | Keep the web admin server running in the background with a notification |
| `POST_NOTIFICATIONS` | Show the foreground service notification (Android 13+) |
| `WRITE_EXTERNAL_STORAGE` (max SDK 28) | Save received images to `Pictures/PasteTool` on Android 7–9; not requested on Android 10+ |

`WebAdminActivity` and `WebAdminService` are not exported; they are only started from within the app.

A non-exported `FileProvider` (`<applicationId>.fileprovider`) exposes only the app's `filesDir/media` directory so image clips can be placed on the phone clipboard as `content://` URIs. No extra storage permission is needed because images stay in app-private storage.

## Database

Database name: `paste_tool.db` (version 2)

Table `clips`:

| Column | Type | Notes |
| --- | --- | --- |
| `id` | INTEGER PRIMARY KEY | Continuous `1..N` numbering |
| `content` | TEXT NOT NULL | Text for text clips; empty string for image clips |
| `source` | TEXT NOT NULL | `phone` or `computer` |
| `created_at` | INTEGER NOT NULL | Epoch milliseconds; indexed |
| `type` | TEXT NOT NULL | `text` (default) or `image` |
| `file_name` | TEXT | Image file name inside `filesDir/media` (NULL for text) |
| `mime_type` | TEXT | Image mime type (NULL for text) |
| `width` | INTEGER NOT NULL | Image width in pixels (0 for text) |
| `height` | INTEGER NOT NULL | Image height in pixels (0 for text) |

Migration: version 2 adds `type`, `file_name`, `mime_type`, `width` and `height`; existing text clips become `type = 'text'`.

Clipboard access notes:

- Reading the phone clipboard happens only when you tap **Send phone clipboard** while the app is in the foreground (required on Android 10+). Text clips are sent as before; if the clipboard holds an image (for example a screenshot), the image is read, validated and sent.
- Copying text to the phone clipboard uses `ClipData.newPlainText`. Copying a received image puts a `FileProvider` `content://` URI on the clipboard with `ClipData.newUri`, so other apps can paste the image; if a particular app does not accept clipboard images, save the image from the webpage instead.
- On Android 13+ the system shows its own copy confirmation; on Android 12+ the system may also show a toast when the app reads the clipboard, which is expected.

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
4. **Computer → phone (text)**: type or paste text into the composer on the webpage and click **Send to phone**. The message appears on the right side of the webpage conversation; on the phone it appears as an incoming bubble on the left — tap **Copy** on it, then paste anywhere on the phone.
5. **Computer → phone (image)**: paste an image (Ctrl+V) anywhere on the webpage, drag and drop it, or click **Send image**. On the phone it appears as an image bubble; tap the image to view it full screen (pinch or double-tap to zoom, drag to pan), **Copy** to put the image on the phone clipboard, or **Save** to save it to the gallery (`Pictures/PasteTool`).
6. **Phone → computer (text)**: copy text on the phone in any app, open Paste Tool, and tap **Send phone clipboard** (or type a message in the composer and tap **Send**). The webpage conversation updates automatically; click **Copy** on the message (or **Delete** / **Clear all**) and paste anywhere on the computer.
7. **Phone → computer (image)**: copy an image or screenshot on the phone, open Paste Tool, and tap **Send phone clipboard** — or tap **Pick image** to choose a photo/screenshot. The image appears in the webpage conversation; click **Copy** or **Save** (or click the image to open it full size).
8. Use **Delete** / **Clear all** on the webpage to remove old messages and their image files. Stop the service from **Web Admin** or the notification when done.

## Troubleshooting

- **Page does not open**: make sure the phone and computer are on the same Wi-Fi/hotspot and the router does not enable client isolation (AP isolation).
- **`401` response**: the URL is missing the token or has an outdated token; copy the URL again from the phone screen.
- **Start fails**: the phone may not be connected to Wi-Fi/hotspot, or ports `8080`–`8089` may all be occupied.
- **Copy on the webpage fails**: some browsers restrict clipboard scripts; the fallback usually works on a button click — if not, select the text and press Ctrl+C. For images, use **Save** if **Copy** is blocked.
- **Image paste on the webpage does nothing**: make sure the clipboard contains an image file (not a file path or link) and that the image is under 10 MB; you can also use **Send image** or drag-and-drop.
- **Phone clipboard appears empty or image cannot be sent**: make sure you copied an image/screenshot (not just an image link/file path); some phones keep clipboard images private to system apps, so if the status line reports a read error, use **Pick image** instead. On some phones, sensitive content (passwords) is hidden from other apps.
- **Pasted image on the phone is rejected**: only real image formats recognized by Android are accepted (PNG, JPEG, WebP, GIF, BMP, HEIC); very large files over 10 MB are refused.
- **Saved image not visible in the gallery**: look in `Pictures/PasteTool`; on Android 7–9 the media scanner runs after saving, so the gallery may take a few seconds to show it. If saving fails, the app shows a message instead of failing silently.
- **A new message did not jump into view on the webpage**: the page only auto-scrolls when you are near the bottom; it always scrolls after sending or deleting.
- **Service stops in the background**: some phone manufacturers aggressively kill background apps; allow background activity/battery for this app if needed.
- **Changes not visible**: leave and return to the app screen; it reloads messages from SQLite on resume (and immediately on web changes while visible). The webpage refreshes automatically every 1.5 s.

## Support

If this app helps you, you can buy the author a coffee via WeChat:

<img src="screenshots/zanshangma.png" width="240" alt="WeChat 赞赏码">

## License

MIT — see [LICENSE](LICENSE).
