# Paste Tool

<img src="screenshots/icon.svg" width="128" alt="Paste Tool app icon">

English | [简体中文](README_CN.md)

A chat-style, two-way clipboard bridge for text, images and videos between your phone and a computer on the same Wi-Fi network — no account, no cloud.

- **Computer → phone**: send text, an image or a video from the computer webpage; it appears as an incoming bubble in the phone conversation, where you tap **Copy** or **Save** (and tap images/videos to open them).
- **Phone → computer**: type a message in the phone composer, or tap the **+** button next to **Send** and choose **Pick image** / **Pick video** to send media from the phone; it appears automatically in the webpage conversation, where you click **Copy** or **Save**.

> **Caution**: All messages and media are stored only in the app's storage space on the phone. Uninstalling or deleting the app deletes all messages and media files too — save anything you want to keep first.

## UI Sketches

Hand-drawn vector wireframes of the two sides (not screenshots):

<table>
<tr>
<td align="center" valign="top"><img src="screenshots/phone-ui.svg" width="280" alt="Phone UI sketch"><br><sub>Phone app: chat bubbles, video thumbnail, + media menu, composer</sub></td>
<td align="center" valign="top"><img src="screenshots/webpage-ui.svg" width="700" alt="Webpage UI sketch"><br><sub>Webpage: language switch, conversation, inline video/image bubbles, composer</sub></td>
</tr>
</table>

## Features

- **Conversation on the phone**:
  - Chat bubbles show the sender name (**Phone** or **Computer**): messages sent from this phone are on the right (accent color); messages sent from the computer are on the left. Text bubbles have a **Copy** action; received image/video bubbles have **Copy** (puts the file on the phone clipboard through a `FileProvider` URI) and **Save** (writes it to the phone gallery under `Pictures/PasteTool` for images or `Movies/PasteTool` for videos). On Android 10+ saving uses `MediaStore` with no permission; on Android 7–9 it asks for storage permission. Saved files are named `paste_YYYYMMDD_HHmmss.<ext>`.
  - **Composer at the bottom**: type a message and tap **Send**; tap the **+** button to the right of **Send** to open a menu with **Pick image** and **Pick video** (system picker). Images and videos chosen there are sent to the computer immediately.
  - **Delete on the phone**: long-press any message bubble (text, image or video) to show a **Delete message** menu; tapping **Delete message** removes the message from SQLite and deletes its stored media/thumbnail file.
  - **Images**: stored privately in the app, shown as scaled previews in the chat, and removed from storage when the message is deleted. Maximum image size is 10 MB.
  - **Videos**: stored privately in the app, shown as a thumbnail preview in the chat (first key frame extracted with `MediaMetadataRetriever`, cached as a JPEG next to the video, centered play badge, duration and file size pill), and removed from storage (along with its cached thumbnail) when the message is deleted. Maximum video size is 100 MB; videos are validated with `MediaMetadataRetriever` (playable MP4/MOV/WebM/MKV/3GP/AVI depending on the phone's codecs) when sent or received.
  - **Full-screen image viewer**: tap any image bubble to open it full screen (dark background, sender shown in the top bar). Pinch to zoom, double-tap to toggle between fit and 2.5× zoom, drag to pan, Back or the arrow to close. The screen stays on while viewing.
  - **Inline video playback**: tap a video preview in a bubble to play it right there — the inline player replaces the thumbnail/play badge/meta in place (same size and position) with **no playback bar/controls overlay**; tap the playing video to pause or resume. To avoid a black flash, the thumbnail stays on top while the player prepares and is only swapped away when the first video frame is rendered (`MEDIA_INFO_VIDEO_RENDERING_START`, with a short fallback timer). Only one inline video plays at a time, it pauses when the app goes to the background, and playback errors restore the preview and show a message. Use **Full screen** for the full player with controls.
  - **Full-screen video player**: tap **Full screen** in a video bubble's footer to open `VideoPlayerActivity` with playback controls; playback position is kept across rotation/pause, and the screen stays on while playing.
  - Auto-scrolls to the newest message; timestamps shown as `HH:mm` today, `MM-dd HH:mm` for older messages; line breaks and indentation are preserved.
  - Keyboard-aware layout (composer stays above the soft keyboard).
- **Web Admin over Wi-Fi** (computer browser):
  - Tap the **WiFi icon** in the phone's header (right of the gear) to open **Web Admin**, then start the embedded HTTP server (NanoHTTPD) and show a URL with an access token.
  - **Language switch (English / 中文简体)**: buttons at the top right of the webpage switch the page language and save the choice in the browser's `localStorage` (`pasteToolWebLang`); all headings, buttons, placeholders, sender names, status messages, confirmations and server errors are translated.
  - **Conversation view**: live chat thread (auto-refreshes every 1.5 s) showing text, image and video messages with sender names (**Phone** / **Computer**); messages from the phone appear on the left, messages sent from the computer on the right.
  - Every text bubble has **Copy** (uses an `execCommand('copy')` fallback so it works over the local `http://` address) and **Delete**. Image bubbles have **Copy** (best effort, see below), **Save** (downloads the image) and **Delete** — except images sent from this computer, which only have **Copy** and **Delete** because they already exist on the computer. Clicking an image opens it full size. Video bubbles have an inline HTML5 `<video>` player with controls and **Delete**; videos sent from the phone also have **Save** (download), while videos sent from this computer only have **Delete**. **Clear all** empties the conversation.
  - **Composer** at the bottom: type or paste text and click **Send to phone** (or Ctrl+Enter); send an image or video by pasting it anywhere on the page, dragging and dropping it, or clicking **Send image** / **Send video**. Images are limited to 10 MB and videos to 100 MB.
  - Every request requires the token from the URL; requests without a valid token receive `401`.
  - Runs in a foreground service with a notification, so it keeps working when the app is in the background. Stop it from the Web Admin screen or the notification.
  - Changes made on either side appear immediately: the webpage polls the phone and the phone refreshes from a local broadcast.
  - **Copying images on the webpage**: browsers only allow writing images to the clipboard from secure contexts; over the local `http://` address the fallback selects the image and copies it (works in Chromium-based browsers), and **Save** always works.
- **Support the author (👍 icon in the header)**: opens a themed dialog with the author's WeChat support QR code (`screenshots/zanshangma.png`, bundled in the app as `res/drawable-nodpi/zanshangma.png`) and a short note; users can scan or screenshot it to buy the author a coffee.
- **Settings (gear icon, top right)**: the Settings dialog and its Theme / Font size / Language / Help dialogs use the selected theme's colors and surface (`MaterialAlertDialogBuilder`).
  - **Themes**: Light (default), Dark, Mori Soft, and Mori Forest; bubble colors adapt to each theme; the choice is saved across launches.
  - **Font size**: choose Small, Default, Large, or Extra large; saved across launches.
  - **Language**: choose **English** or **简体中文**; the whole app UI (screens, dialogs, notifications, help) switches immediately and the choice is saved across launches (`language_prefs`). App strings live in `res/values/strings.xml` (English) and `res/values-zh-rCN/strings.xml` (Simplified Chinese); `BaseActivity` wraps the context with the saved locale.
  - **Help & instructions**: the home guide explaining the two-way workflow.

## Screens

| Screen | Purpose |
| --- | --- |
| `MainActivity` | Paste Tool chat: text/image/video bubbles, Copy/Save on received messages, composer with Send and + (Pick image / Pick video); header WiFi icon opens Web Admin, gear opens Settings |
| `ImageViewerActivity` / `ZoomImageView` | Full-screen image viewer with pinch/double-tap zoom and drag-to-pan |
| `VideoPlayerActivity` | Full-screen video player with playback controls |
| `WebAdminActivity` | Start/stop the local web admin server and show/copy its URL |

## Project Structure

```text
app/src/main/
├── java/com/example/codereader/
│   ├── BaseActivity.kt              # Applies the saved font size to all activities
│   ├── MainActivity.kt              # Paste Tool chat UI: bubbles, composer, clipboard actions
│   ├── ImageViewerActivity.kt       # Full-screen image viewer
│   ├── ZoomImageView.kt             # Pinch/double-tap zoom and pan image view
│   ├── VideoPlayerActivity.kt       # Full-screen video player
│   ├── Clip.kt                      # Clip model (text/image/video), clipboard text validation
│   ├── ClipDbHelper.kt              # SQLite schema and queries for clips
│   ├── ClipMedia.kt                 # Stores/validates/decodes shared images and videos in filesDir/media
│   ├── WebAdminServer.kt            # NanoHTTPD server: web page + clip/media API (range requests)
│   ├── WebAdminServerManager.kt     # Server lifecycle, Wi-Fi IP, token, URL
│   ├── WebAdminService.kt           # Foreground service keeping server alive
│   ├── WebAdminActivity.kt          # Start/stop screen with URL and copy button
│   ├── LanguageManager.kt           # Language options (English / 简体中文), persistence, locale wrapping
│   ├── FontSizeManager.kt           # Font size options, persistence, context wrapping
│   ├── ThemeManager.kt              # Four selectable themes
│   └── EdgeToEdgeUtils.kt           # Edge-to-edge inset handling
├── assets/
│   └── web_admin.html               # Embedded web admin page (HTML/CSS/JS)
└── res/
    ├── drawable/                    # Icons (incl. ic_thumb_up), bubble/input backgrounds, adaptive icon layers
    ├── drawable-nodpi/              # zanshangma.png (WeChat support QR code shown in the Support dialog)
    ├── layout/                      # Screen, message bubble and donate dialog layouts
    ├── mipmap-*/                    # Launcher icons (legacy PNGs + adaptive icons)
    ├── values/                      # Strings (English UI), colors, themes
    ├── values-zh-rCN/               # Simplified Chinese strings
    └── xml/                         # Backup rules and FileProvider paths (file_paths.xml)
```

Unit tests live in `app/src/test/java/com/example/codereader/` (`ClipValidatorTest`).

## Web Admin API

The embedded server binds to the phone's Wi-Fi IPv4 address on the first free port from `8080` to `8089`. The full URL (including `?token=<token>`) is shown in the app after starting the service; the token is generated once with `SecureRandom` and stored in the app's private `SharedPreferences`.

Every request must include `?token=<token>`.

| Method | Path | Description |
| --- | --- | --- |
| `GET` | `/` | Web admin page (HTML/CSS/JS) |
| `GET` | `/api/clips` | All stored clips, newest first (up to 200); each has `id`, `content`, `source`, `createdAt`, `type` (`text`, `image` or `video`); images also have `mimeType`, `width`, `height`, `imageUrl`; videos also have `mimeType`, `width`, `height`, `durationMs`, `sizeBytes`, `mediaUrl` |
| `POST` | `/api/clips` | Send text from the computer to the phone: `{ "content": "..." }`; stored with `source: "computer"` |
| `POST` | `/api/clips/image` | Send an image from the computer to the phone: raw image bytes as the request body with `Content-Type: image/*` (max 10 MB); stored with `source: "computer"` |
| `POST` | `/api/clips/video` | Send a video from the computer to the phone: raw video bytes as the request body with `Content-Type: video/*` (max 100 MB, streamed to disk); stored with `source: "computer"` |
| `GET` | `/api/media/{fileName}` | Download/stream a stored image or video (requires token). Supports HTTP `Range` (`206 Partial Content`, `416` for invalid ranges, `Accept-Ranges: bytes`) so webpage videos can seek |
| `DELETE` | `/api/clips?source=phone\|computer` | Clear clips from one side (and their media files); omit `source` to clear all |
| `DELETE` | `/api/clips/{id}` | Delete one clip (and its media file) |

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
  },
  {
    "id": 5,
    "content": "",
    "source": "computer",
    "createdAt": 1798631123456,
    "type": "video",
    "mimeType": "video/mp4",
    "width": 1280,
    "height": 720,
    "durationMs": 15234,
    "sizeBytes": 5242880,
    "mediaUrl": "/api/media/vid_1798631123456_ef56gh78.mp4"
  }
]
```

Behavior and errors:

- Text `content` is required for `POST /api/clips` and may be multiline; line endings are normalized to `\n`, and indentation/blank lines are kept exactly. Maximum length is 500,000 characters.
- `source` is `"phone"` for clips sent from the phone app and `"computer"` for clips sent from the webpage.
- Image uploads are validated by decoding their dimensions with Android's `BitmapFactory`; empty, corrupt or oversized files return `400` (for example `Not a valid image`, `Image is too large (max 10 MB)`). Images are stored in the app's private `filesDir/media` directory.
- Video uploads are streamed to disk and validated with Android's `MediaMetadataRetriever` (width, height, duration); empty, corrupt or oversized files return `400` (for example `Not a valid video`, `Video is too large (max 100 MB)`). Videos are stored in the same private `filesDir/media` directory.
- Image `imageUrl` and video `mediaUrl` values are relative paths; append `?token=<token>` (the webpage does this automatically) to load them.
- `createdAt` is epoch milliseconds; the webpage formats it for display.
- JSON request bodies are limited to 1 MB; image uploads to 10 MB; video uploads to 100 MB.
- Invalid input returns `400` with `{ "success": false, "error": "..." }` (for example `Text is required`).
- Missing IDs/media files return `404`; missing or wrong token returns `401`; unknown routes return `404`.

## Tech Stack

- Kotlin
- Android SDK `compileSdk` / `targetSdk` 37, `minSdk` 24
- SQLite via `SQLiteOpenHelper`
- AppCompat + Material Components
- ConstraintLayout
- AndroidX `FileProvider` (shares stored images/videos with the phone clipboard)
- `VideoView` + `MediaController` for video playback; `MediaMetadataRetriever` for video metadata
- NanoHTTPD (embedded local web server, with HTTP Range support for media)
- JUnit for unit tests

## Permissions

| Permission | Purpose |
| --- | --- |
| `INTERNET` | Serve the local web admin page and API |
| `ACCESS_NETWORK_STATE` | Network state access for the local server |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | Keep the web admin server running in the background with a notification |
| `POST_NOTIFICATIONS` | Show the foreground service notification (Android 13+) |
| `WRITE_EXTERNAL_STORAGE` (max SDK 28) | Save received images/videos to `Pictures/PasteTool` / `Movies/PasteTool` on Android 7–9; not requested on Android 10+ |

`WebAdminActivity`, `WebAdminService`, `ImageViewerActivity` and `VideoPlayerActivity` are not exported; they are only started from within the app.

A non-exported `FileProvider` (`<applicationId>.fileprovider`) exposes only the app's `filesDir/media` directory so image and video clips can be placed on the phone clipboard as `content://` URIs. No extra storage permission is needed because media stays in app-private storage.

## Database

Database name: `paste_tool.db` (version 3)

Table `clips`:

| Column | Type | Notes |
| --- | --- | --- |
| `id` | INTEGER PRIMARY KEY | Continuous `1..N` numbering |
| `content` | TEXT NOT NULL | Text for text clips; empty string for media clips |
| `source` | TEXT NOT NULL | `phone` or `computer` |
| `created_at` | INTEGER NOT NULL | Epoch milliseconds; indexed |
| `type` | TEXT NOT NULL | `text` (default), `image` or `video` |
| `file_name` | TEXT | Media file name inside `filesDir/media` (NULL for text) |
| `mime_type` | TEXT | Media mime type (NULL for text) |
| `width` | INTEGER NOT NULL | Media width in pixels (0 for text) |
| `height` | INTEGER NOT NULL | Media height in pixels (0 for text) |
| `duration_ms` | INTEGER NOT NULL | Video duration in milliseconds (0 for text/images) |
| `size_bytes` | INTEGER NOT NULL | Stored media size in bytes (0 for text) |

Migrations: version 2 adds `type`, `file_name`, `mime_type`, `width` and `height` (existing text clips become `type = 'text'`); version 3 adds `duration_ms` and `size_bytes`.

Clipboard and media notes:

- Sending images/videos from the phone uses the system photo picker (**+ → Pick image** / **Pick video**), which needs no storage permission; picked media is read, validated and stored privately.
- Copying text to the phone clipboard uses `ClipData.newPlainText`. Copying a received image/video puts a `FileProvider` `content://` URI on the clipboard with `ClipData.newUri`, so other apps can paste it; if a particular app does not accept clipboard media, save it from the gallery/webpage instead.
- On Android 13+ the system shows its own copy confirmation when something is copied to the clipboard.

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
2. Tap the **WiFi icon** in the header (right of the gear) → **Start service**. The screen shows a URL such as `http://192.168.1.20:8080/?token=...`.
3. On a computer connected to the same Wi-Fi or hotspot, open that URL in a browser.
4. **Computer → phone (text)**: type or paste text into the composer on the webpage and click **Send to phone**. The message appears on the right side of the webpage conversation; on the phone it appears as an incoming bubble on the left — tap **Copy** on it, then paste anywhere on the phone.
5. **Computer → phone (image)**: paste an image (Ctrl+V) anywhere on the webpage, drag and drop it, or click **Send image**. On the phone it appears as an image bubble; tap the image to view it full screen (pinch or double-tap to zoom, drag to pan), **Copy** to put the image on the phone clipboard, or **Save** to save it to the gallery (`Pictures/PasteTool`).
6. **Computer → phone (video)**: drag and drop a video onto the webpage, paste it, or click **Send video** (max 100 MB). The webpage shows a video bubble with controls once sent. On the phone it appears as a video card showing duration and size; tap it to play inline in the bubble, tap **Full screen** to open the full-screen player, **Copy** to put it on the phone clipboard, or **Save** to save it to `Movies/PasteTool`.
7. **Phone → computer (text)**: type a message in the composer and tap **Send**. The webpage conversation updates automatically; click **Copy** on the message (or **Delete** / **Clear all**) and paste anywhere on the computer.
8. **Phone → computer (image/video)**: tap **+** next to **Send** and choose **Pick image** or **Pick video**, then select the file with the system picker. The media appears in the webpage conversation (images: **Copy** / **Save**; videos: inline player, **Save** for downloads).
9. Use **Delete** / **Clear all** on the webpage to remove old messages and their media files. Stop the service from **Web Admin** or the notification when done.

## Troubleshooting

- **Page does not open**: make sure the phone and computer are on the same Wi-Fi/hotspot and the router does not enable client isolation (AP isolation).
- **`401` response**: the URL is missing the token or has an outdated token; copy the URL again from the phone screen.
- **Start fails**: the phone may not be connected to Wi-Fi/hotspot, or ports `8080`–`8089` may all be occupied.
- **Copy on the webpage fails**: some browsers restrict clipboard scripts; the fallback usually works on a button click — if not, select the text and press Ctrl+C. For images, use **Save** if **Copy** is blocked.
- **Image paste on the webpage does nothing**: make sure the clipboard contains an image file (not a file path or link) and that the image is under 10 MB; you can also use **Send image** or drag-and-drop.
- **Pick image / Pick video fails on the phone**: make sure the file is an image under 10 MB or a video under 100 MB in a format Android supports; the status line above the composer shows the reason if reading or validating the file fails.
- **Pasted image on the phone is rejected**: only real image formats recognized by Android are accepted (PNG, JPEG, WebP, GIF, BMP, HEIC); very large files over 10 MB are refused.
- **Saved image or video not visible in the gallery**: look in `Pictures/PasteTool` (images) or `Movies/PasteTool` (videos); on Android 7–9 the media scanner runs after saving, so the gallery may take a few seconds to show it. If saving fails, the app shows a message instead of failing silently.
- **Video sending fails on the webpage**: videos must be under 100 MB and in a format Android can read (commonly MP4/H.264 or WebM). The browser sends the raw file with its `video/*` MIME type; if it fails, the message area shows the server error.
- **Video does not play on the phone or webpage**: playback support depends on the phone's codecs (MP4/H.264 and WebM/VP9 are the most widely supported). Try `Pick video` to send a video from the phone, and check that the file plays in the phone gallery/browser first.
- **A new message did not jump into view on the webpage**: the page only auto-scrolls when you are near the bottom; it always scrolls after sending or deleting.
- **Service stops in the background**: some phone manufacturers aggressively kill background apps; allow background activity/battery for this app if needed.
- **Changes not visible**: leave and return to the app screen; it reloads messages from SQLite on resume (and immediately on web changes while visible). The webpage refreshes automatically every 1.5 s.

## Support

If this app helps you, you can buy the author a coffee via WeChat:

<img src="screenshots/zanshangma.png" width="240" alt="WeChat 赞赏码">

## License

MIT — see [LICENSE](LICENSE).
