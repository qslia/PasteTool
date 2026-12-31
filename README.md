# Paste Tool

<img src="screenshots/icon.svg" width="128" alt="Paste Tool app icon">

English | [简体中文](README_CN.md)

A chat-style, two-way clipboard bridge for text, images, videos and generic files between your phone and a computer on the same Wi-Fi network — no account, no cloud.

- **Computer → phone**: send text, an image, a video or a generic file (for example `.apk`, `.pdf`, `.zip`, `.docx`) from the computer webpage; it appears as an incoming bubble in the phone conversation, where you tap **Copy** or **Save** (and tap images/videos to open them).
- **Phone → computer**: type a message in the phone composer, or tap the **+** button next to **Send** and choose **Pick image** / **Pick video** / **Pick file** to send media or files from the phone; it appears automatically in the webpage conversation, where you click **Copy** or **Save**.

> **Caution**: All messages and media are stored only in the app's storage space on the phone. Uninstalling or deleting the app deletes all messages and media files too — save anything you want to keep first.

## Supported Formats and Limits

| Kind | Formats | Max size | Notes |
| --- | --- | --- | --- |
| Text | Any UTF-8 text, including multiline and indented text | 500,000 characters | Line endings are normalized to `\n`; indentation and blank lines are preserved |
| Images | PNG, JPEG, WebP, GIF, BMP, HEIC/HEIF (formats supported by Android's `BitmapFactory`) | 4 GB | Streamed to disk and validated by decoding its dimensions; shown as scaled previews |
| Videos | MP4/M4V, MOV, WebM, MKV, 3GP, AVI (playback depends on the phone's codecs; MP4/H.264/AAC and WebM/VP9 are the most widely supported) | 4 GB | Validated with `MediaMetadataRetriever`; first key frame extracted as thumbnail |
| Generic files | Any file type/extension, for example APK, PDF, ZIP, RAR, 7Z, TAR/GZ, DOC/DOCX, XLS/XLSX, PPT/PPTX, TXT/MD/CSV/JSON/XML/HTML, EPUB, and other binary or text files | 4 GB | Original filename preserved for display and saving; bytes are streamed to private storage |

All kinds can be sent in both directions (computer → phone and phone → computer). Generic files are accepted regardless of MIME type; when the browser does not report one, the server infers it from the filename extension (falling back to `application/octet-stream`).

## UI Sketches

Hand-drawn vector wireframes of the two sides (not screenshots):

<table>
<tr>
<td align="center" valign="top"><img src="screenshots/phone-ui.svg" width="280" alt="Phone UI sketch"><br><sub>Phone app: chat bubbles, video thumbnail, + media menu, composer</sub></td>
<td align="center" valign="top"><img src="screenshots/webpage-ui.svg" width="700" alt="Webpage UI sketch"><br><sub>Webpage: language switch, conversation, inline video/image bubbles, composer</sub></td>
</tr>
</table>

## Features

- **App lock**: on launch and after returning from the background, Paste Tool asks for the phone's biometric or device credential (fingerprint, face, PIN, pattern or password) before showing any messages or files. The phone must have a screen lock set; no separate app password is stored. It can be turned on/off under **Settings (gear) → App lock**; the change takes effect on the next launch.
- **Conversation on the phone** (up to the newest 1000 clips; startup renders only the newest 20 messages, and scrolling near the top automatically loads older messages in batches of 20, and decodes image previews off the main thread):
  - Chat bubbles show the sender name (**Phone** or **Computer**): messages sent from the computer are on the right; messages sent from this phone are on the left (accent color). Every message bubble has a **Delete** action at the bottom; received text bubbles also have **Copy**, and received image/video/file bubbles also have **Save** (writes images to `Pictures/PasteTool`, videos to `Movies/PasteTool` and generic files to `Downloads/PasteTool`). On Android 10+ saving uses `MediaStore` with no permission; on Android 7–9 it asks for storage permission. Saved image/video files are named `paste_YYYYMMDD_HHmmss.<ext>`; generic files keep their original name (with a timestamp suffix if a duplicate exists on legacy storage).
  - **Composer at the bottom**: type a message and tap **Send**; tap the **+** button to the right of **Send** to open a menu with **Pick image**, **Pick video** and **Pick file** (system picker). Images, videos and files chosen there are sent to the computer immediately.
  - **Generic files**: any file type (APK, PDF, ZIP, office documents, text, etc., max 4 GB) can be sent in either direction. Generic files are stored privately, shown as a file card (type badge, original name and size) and removed from storage when the message is deleted.
  - **Delete on the phone**: tap **Delete** at the bottom of any message bubble (text, image, video or file); it removes the message from SQLite and deletes its stored media/thumbnail file.
  - **Images**: stored privately in the app, shown as scaled previews in the chat, and removed from storage when the message is deleted. Supports PNG, JPEG, WebP, GIF, BMP and HEIC/HEIF; maximum image size is 4 GB.
  - **Videos**: stored privately in the app, shown as a thumbnail preview in the chat (first key frame extracted with `MediaMetadataRetriever`, cached as a JPEG next to the video, centered play badge, duration and file size pill), and removed from storage (along with its cached thumbnail) when the message is deleted. Maximum video size is 4 GB; videos are validated with `MediaMetadataRetriever` (playable MP4/MOV/WebM/MKV/3GP/AVI depending on the phone's codecs) when sent or received.
  - **Full-screen image viewer**: tap any image bubble to open it full screen (dark background, sender shown in the top bar). Pinch to zoom, single-tap inside the viewer to toggle between fit and 2.5× zoom, drag to pan, Back or the arrow to close. The screen stays on while viewing.
  - **Inline video playback**: tap a video preview in a bubble to play it right there — the inline player replaces the thumbnail/play badge/meta in place (same size and position) with **no playback bar/controls overlay**; the video loops continuously until you tap it again to pause or resume. To avoid a black flash, the thumbnail stays on top while the player prepares and is only swapped away when the first video frame is rendered (`MEDIA_INFO_VIDEO_RENDERING_START`, with a short fallback timer). Only one inline video plays at a time, it pauses when the app goes to the background, and playback errors restore the preview and show a message.
  - **Full-screen video player**: double-tap a video bubble to open `VideoPlayerActivity` with playback controls; pinch to zoom and drag to pan while playback keeps running, the video loops continuously, playback position is kept across rotation/pause, and the screen stays on while playing.
  - Auto-scrolls to the newest message; timestamps shown as `HH:mm` today, `MM-dd HH:mm` for older messages; line breaks and indentation are preserved.
  - Keyboard-aware layout (composer stays above the soft keyboard).
- **Web Admin over Wi-Fi** (computer browser):
  - Tap the **WiFi icon** in the phone's header (right of the gear) to open **Web Admin**, set an **easy link login** (account and password) on the phone, then start the embedded HTTP server (NanoHTTPD). The screen shows an **easy link** (short URL without a token) plus the full URL with an access token. Typing only the easy link (for example `http://192.168.1.20:8080/`) in the computer browser opens a login page; entering the account and password set on the phone redirects to the full `/?token=...` private link, so the token does not have to be typed manually. The easy link stays disabled until both account and password are set. All `/api/*` and media requests still require the token.
  - **Language switch (English / 中文简体)**: buttons in the left sidebar switch the page language and save the choice in the browser's `localStorage` (`pasteToolWebLang`); all headings, buttons, placeholders, sender names, status messages, confirmations and server errors are translated.
  - **Webpage theme**: choose **Light**, **Dark**, **Mori Soft** or **Mori Forest** with the buttons next to the language switch in the left sidebar; the choice is saved in the browser's `localStorage` (`pasteToolWebTheme`) and is independent of the phone's theme.
  - **Conversation view**: live chat thread (auto-refreshes every 1.5 s) showing text, image, video and file messages with sender names (**Phone** / **Computer**); messages from the computer appear on the left, messages sent from the phone on the right. Like the phone, it renders the newest 20 messages first and loads older ones in batches of 20 when scrolling near the top, keeping the scroll position steady.
  - Every text bubble has **Copy** (uses an `execCommand('copy')` fallback so it works over the local `http://` address) and **Delete**. Image bubbles have **Copy** (best effort, see below), **Save** (downloads the image) and **Delete** — except images sent from this computer, which only have **Copy** and **Delete** because they already exist on the computer. Clicking an image opens it full size. Video bubbles use a looping inline HTML5 `<video>` player with controls (loops in both inline and browser full-screen modes) that is lazy-loaded only when it scrolls near the visible area (so opening the page does not fetch every video), plus **Delete**; videos sent from the phone also have **Save** (download), while videos sent from this computer only have **Delete**. File bubbles show the original file name, extension badge and size with **Delete**, plus **Save** (download with the original name) for files sent from the phone. The composer's **Clear** button clears the text input box only.
  - **Composer** at the bottom: type or paste text and click **Send to phone** (or Ctrl+Enter); send images, videos or generic files by pasting or dragging and dropping them anywhere on the page, or by clicking **Send image** / **Send video** / **Send file** (the file pickers and drop/paste support selecting multiple files at once). Image, video and generic file uploads are limited to 4 GB each.
  - Every API/media request requires the token from the URL; requests without a valid token receive `401`. Browser requests to `/` or `/index.html` without a valid token show the account/password login page; a successful `POST /login` redirects (`302`) to `/?token=<token>`.
  - Runs in a foreground service with a notification, so it keeps working when the app is in the background. Stop it from the Web Admin screen or the notification.
  - Changes made on either side appear immediately: the webpage polls the phone and the phone refreshes from a local broadcast.
  - **Copying images on the webpage**: browsers only allow writing images to the clipboard from secure contexts; over the local `http://` address the fallback selects the image and copies it (works in Chromium-based browsers), and **Save** always works.
- **Support the author (👍 icon in the header)**: opens a themed dialog with the author's WeChat support QR code (`screenshots/zanshangma.png`, bundled in the app as `res/drawable-nodpi/zanshangma.png`) and a short note; users can scan or screenshot it to buy the author a coffee.
- **Settings (gear icon, top right)**: the Settings dialog and its Theme / Font size / Language / Help dialogs use the selected theme's colors and surface (`MaterialAlertDialogBuilder`).
  - **App lock**: turn the biometric/device-credential launch lock On or Off; the setting is saved and takes effect on the next launch.
  - **Themes**: Light (default), Dark, Mori Soft, and Mori Forest; bubble colors adapt to each theme; the choice is saved across launches.
  - **Font size**: choose Small, Default, Large, or Extra large; saved across launches.
  - **Language**: choose **English** or **简体中文**; the whole app UI (screens, dialogs, notifications, help) switches immediately and the choice is saved across launches (`language_prefs`). App strings live in `res/values/strings.xml` (English) and `res/values-zh-rCN/strings.xml` (Simplified Chinese); `BaseActivity` wraps the context with the saved locale.
  - **Help & instructions**: the home guide explaining the two-way workflow.

## Screens

| Screen | Purpose |
| --- | --- |
| `MainActivity` | Paste Tool chat: text/image/video/file bubbles, Copy/Save on received messages, composer with Send and + (Pick image / Pick video / Pick file); header WiFi icon opens Web Admin, gear opens Settings |
| `ImageViewerActivity` / `ZoomImageView` | Full-screen image viewer with pinch/single-tap zoom and drag-to-pan |
| `VideoPlayerActivity` / `ZoomTextureView` | Full-screen video player with playback controls, pinch-zoom and drag-to-pan |
| `WebAdminActivity` | Start/stop the local web admin server and show/copy its URL |

## Project Structure

```text
app/src/main/
├── java/com/example/codereader/
│   ├── BaseActivity.kt              # Applies language/font settings and the biometric/device-credential app lock
│   ├── MainActivity.kt              # Paste Tool chat UI: bubbles, composer, clipboard actions
│   ├── ImageViewerActivity.kt       # Full-screen image viewer
│   ├── ZoomImageView.kt             # Pinch/single-tap zoom and pan image view
│   ├── VideoPlayerActivity.kt       # Full-screen video player
│   ├── ZoomTextureView.kt           # Pinch-zoom and pan texture view for full-screen video
│   ├── Clip.kt                      # Clip model (text/image/video/file), clipboard text validation
│   ├── ClipDbHelper.kt              # SQLite schema and queries for clips
│   ├── ClipMedia.kt                 # Stores/validates/decodes shared images, videos and files in filesDir/media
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

Every API/media request must include `?token=<token>`. The web page entry `GET /` (or `/index.html`) is the exception: without a valid token it serves a login page; `POST /login` with form fields `username` and `password` matching the credentials saved on the phone responds with `302 Found` and `Location: /?token=<token>`. If no account/password has been saved on the phone, the easy entry shows a message instead of a login form. The account and password are stored in the app's private `SharedPreferences` (`web_admin_prefs`).

| Method | Path | Description |
| --- | --- | --- |
| `GET` | `/` | Web admin page (HTML/CSS/JS); without a valid token, serves the easy-link login page |
| `POST` | `/login` | Easy-link login form (`username`, `password`); on success redirects to `/?token=<token>` |
| `GET` | `/api/clips` | All stored clips, newest first (up to 1000); each has `id`, `content`, `source`, `createdAt`, `type` (`text`, `image`, `video` or `file`); images also have `mimeType`, `width`, `height`, `imageUrl`; videos also have `mimeType`, `width`, `height`, `durationMs`, `sizeBytes`, `mediaUrl`; files also have `name`, `mimeType`, `sizeBytes`, `fileUrl` |
| `POST` | `/api/clips` | Send text from the computer to the phone: `{ "content": "..." }`; stored with `source: "computer"` |
| `POST` | `/api/clips/image` | Send an image from the computer to the phone: raw image bytes as the request body with `Content-Type: image/*` (max 4 GB, streamed to disk); stored with `source: "computer"` |
| `POST` | `/api/clips/video` | Send a video from the computer to the phone: raw video bytes as the request body with `Content-Type: video/*` (max 4 GB, streamed to disk); stored with `source: "computer"` |
| `POST` | `/api/clips/file?name={fileName}` | Send a generic file from the computer to the phone: raw file bytes as the request body with any `Content-Type` (max 4 GB, streamed to disk); `name` is the original display name; stored with `source: "computer"` |
| `GET` | `/api/media/{fileName}` | Download/stream a stored image, video or file (requires token). Supports HTTP `Range` (`206 Partial Content`, `416` for invalid ranges, `Accept-Ranges: bytes`) so webpage videos can seek |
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
  },
  {
    "id": 6,
    "content": "",
    "source": "phone",
    "createdAt": 1798631150000,
    "type": "file",
    "name": "manual.pdf",
    "mimeType": "application/pdf",
    "sizeBytes": 1048576,
    "fileUrl": "/api/media/file_1798631150000_ij90kl12.pdf"
  }
]
```

Behavior and errors:

- Text `content` is required for `POST /api/clips` and may be multiline; line endings are normalized to `\n`, and indentation/blank lines are kept exactly. Maximum length is 500,000 characters.
- `source` is `"phone"` for clips sent from the phone app and `"computer"` for clips sent from the webpage.
- Image uploads are streamed to disk and validated by decoding their dimensions with Android's `BitmapFactory`; empty, corrupt or oversized files return `400` (for example `Not a valid image`, `Image is too large (max 4 GB)`). Images are stored in the app's private `filesDir/media` directory.
- Video uploads are streamed to disk and validated with Android's `MediaMetadataRetriever` (width, height, duration); empty, corrupt or oversized files return `400` (for example `Not a valid video`, `Video is too large (max 4 GB)`). Videos are stored in the same private `filesDir/media` directory.
- Generic file uploads (`POST /api/clips/file`) are streamed to disk under a generated safe name while keeping the original `name` for display and downloads; empty or oversized files return `400` (for example `File is empty`, `File is too large (max 4 GB)`). Files are stored in `filesDir/media` too.
- Image `imageUrl`, video `mediaUrl` and file `fileUrl` values are relative paths; append `?token=<token>` (the webpage does this automatically) to load them.
- `createdAt` is epoch milliseconds; the webpage formats it for display.
- JSON request bodies are limited to 1 MB; image, video and file uploads to 4 GB each.
- Invalid input returns `400` with `{ "success": false, "error": "..." }` (for example `Text is required`).
- Missing IDs/media files return `404`; missing or wrong token returns `401`; unknown routes return `404`.

## Tech Stack

- Kotlin
- Android SDK `compileSdk` / `targetSdk` 37, `minSdk` 24
- SQLite via `SQLiteOpenHelper`
- AppCompat + Material Components
- ConstraintLayout
- AndroidX `BiometricPrompt` (`androidx.biometric`) for the app lock using biometric or device credential
- AndroidX `FileProvider` (shares stored images/videos/files with the phone clipboard)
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
| `WRITE_EXTERNAL_STORAGE` (max SDK 28) | Save received images/videos/files to `Pictures/PasteTool` / `Movies/PasteTool` / `Downloads/PasteTool` on Android 7–9; not requested on Android 10+ |

`WebAdminActivity`, `WebAdminService`, `ImageViewerActivity` and `VideoPlayerActivity` are not exported; they are only started from within the app.

A non-exported `FileProvider` (`<applicationId>.fileprovider`) exposes only the app's `filesDir/media` directory so image, video and file clips can be placed on the phone clipboard as `content://` URIs. No extra storage permission is needed because media/file data stays in app-private storage.

## Database

Database name: `paste_tool.db` (version 4)

Table `clips`:

| Column | Type | Notes |
| --- | --- | --- |
| `id` | INTEGER PRIMARY KEY | Continuous `1..N` numbering |
| `content` | TEXT NOT NULL | Text for text clips; empty string for media/file clips |
| `source` | TEXT NOT NULL | `phone` or `computer` |
| `created_at` | INTEGER NOT NULL | Epoch milliseconds; indexed |
| `type` | TEXT NOT NULL | `text` (default), `image`, `video` or `file` |
| `file_name` | TEXT | Stored file name inside `filesDir/media` (NULL for text) |
| `mime_type` | TEXT | Media/file mime type (NULL for text) |
| `width` | INTEGER NOT NULL | Media width in pixels (0 for text/files) |
| `height` | INTEGER NOT NULL | Media height in pixels (0 for text/files) |
| `duration_ms` | INTEGER NOT NULL | Video duration in milliseconds (0 for text/images/files) |
| `size_bytes` | INTEGER NOT NULL | Stored media/file size in bytes (0 for text) |
| `display_name` | TEXT | Original file name for generic files (NULL for text/images/videos) |

Migrations: version 2 adds `type`, `file_name`, `mime_type`, `width` and `height` (existing text clips become `type = 'text'`); version 3 adds `duration_ms` and `size_bytes`; version 4 adds `display_name` for generic files.

Clipboard and media notes:

- Sending images/videos from the phone uses the system photo picker (**+ → Pick image** / **Pick video**), which needs no storage permission; picked media is read, validated and stored privately. Sending generic files uses the system document picker (**+ → Pick file**), reads the stream, enforces the 4 GB limit and stores it privately while keeping the original display name.
- Copying text to the phone clipboard uses `ClipData.newPlainText`. Copying a received image/video/file puts a `FileProvider` `content://` URI on the clipboard with `ClipData.newUri`, so other apps can paste it; if a particular app does not accept clipboard media/files, save it from the gallery/Downloads/webpage instead.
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
2. Set an account and password under **Easy link login** on the Web Admin screen (tap **Save account & password**), then tap **Start service**. The screen shows an easy link such as `http://192.168.1.20:8080/` and the full private URL `http://192.168.1.20:8080/?token=...`.
3. On a computer connected to the same Wi-Fi or hotspot, type the short easy link in a browser, sign in with that account/password, and the browser redirects to the private token URL (or open the full URL directly if you copied it).
4. **Computer → phone (text)**: type or paste text into the composer on the webpage and click **Send to phone**. The message appears on the left side of the webpage conversation; on the phone it appears as an incoming bubble on the right — tap **Copy** on it, then paste anywhere on the phone.
5. **Computer → phone (image)**: paste an image (Ctrl+V) anywhere on the webpage, drag and drop it, or click **Send image**. On the phone it appears as an image bubble; tap the image to view it full screen (pinch or single-tap to zoom, drag to pan), **Copy** to put the image on the phone clipboard, or **Save** to save it to the gallery (`Pictures/PasteTool`).
6. **Computer → phone (video)**: drag and drop a video onto the webpage, paste it, or click **Send video** (max 4 GB). The webpage shows a video bubble with controls once sent. On the phone it appears as a video card showing duration and size; tap it to play inline in the bubble, double-tap it to open the full-screen player, **Copy** to put it on the phone clipboard, or **Save** to save it to `Movies/PasteTool`.
6b. **Computer → phone (file)**: click **Send file**, drag and drop any file, or paste a file (max 4 GB). The webpage shows a file card with the extension badge, name and size. On the phone it appears as a file card with the original name and size; tap **Copy** to put it on the phone clipboard, or **Save** to save it to `Downloads/PasteTool`.
7. **Phone → computer (text)**: type a message in the composer and tap **Send**. The webpage conversation updates automatically; click **Copy** on the message (or **Delete**) and paste anywhere on the computer.
8. **Phone → computer (image/video/file)**: tap **+** next to **Send** and choose **Pick image**, **Pick video** or **Pick file**, then select the file with the system picker. The item appears in the webpage conversation (images: **Copy** / **Save**; videos: inline player, **Save** for downloads; files: file card, **Save** downloads with the original name).
9. Use **Delete** on each message on the webpage to remove old messages and their media files. Stop the service from **Web Admin** or the notification when done.

## Troubleshooting

- **Page does not open**: make sure the phone and computer are on the same Wi-Fi/hotspot and the router does not enable client isolation (AP isolation).
- **`401` response**: the URL is missing the token or has an outdated token; copy the URL again from the phone screen.
- **Start fails**: the phone may not be connected to Wi-Fi/hotspot, or ports `8080`–`8089` may all be occupied.
- **Copy on the webpage fails**: some browsers restrict clipboard scripts; the fallback usually works on a button click — if not, select the text and press Ctrl+C. For images, use **Save** if **Copy** is blocked.
- **Image paste on the webpage does nothing**: make sure the clipboard contains an image file (not a file path or link) and that the image is under 4 GB; you can also use **Send image** or drag-and-drop.
- **Pick image / Pick video fails on the phone**: make sure the file is an image under 4 GB or a video under 4 GB in a format Android supports; the status line above the composer shows the reason if reading or validating the file fails.
- **Pasted image on the phone is rejected**: only real image formats recognized by Android are accepted (PNG, JPEG, WebP, GIF, BMP, HEIC); very large files over 4 GB are refused.
- **Saved image or video not visible in the gallery**: look in `Pictures/PasteTool` (images) or `Movies/PasteTool` (videos); on Android 7–9 the media scanner runs after saving, so the gallery may take a few seconds to show it. If saving fails, the app shows a message instead of failing silently.
- **Video sending fails on the webpage**: videos must be under 4 GB and in a format Android can read (commonly MP4/H.264 or WebM). The browser sends the raw file with its `video/*` MIME type; if it fails, the message area shows the server error.
- **Video does not play on the phone or webpage**: playback support depends on the phone's codecs (MP4/H.264 and WebM/VP9 are the most widely supported). Try `Pick video` to send a video from the phone, and check that the file plays in the phone gallery/browser first.
- **A new message did not jump into view on the webpage**: the page only auto-scrolls when you are near the bottom; it always scrolls after sending or deleting.
- **Service stops in the background**: some phone manufacturers aggressively kill background apps; allow background activity/battery for this app if needed.
- **Changes not visible**: leave and return to the app screen; it reloads messages from SQLite on resume (and immediately on web changes while visible). The webpage refreshes automatically every 1.5 s.

## Support

If this app helps you, you can buy the author a coffee via WeChat:

<img src="screenshots/zanshangma.png" width="240" alt="WeChat 赞赏码">

## License

MIT — see [LICENSE](LICENSE).
