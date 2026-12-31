# Video Preloading and Thumbnail Rendering

## Problem

When older messages were loaded during scrolling (on the phone or on the webpage), video messages were rendered immediately. Their preview images had not been decoded or downloaded yet, so they appeared as black rectangles:

- Phone: every video in a loaded batch queued a thumbnail request immediately, while the placeholder background was solid black.
- Webpage: every `<video>` had a black background and no poster; lazy loading only started when the element entered a small 120 px margin.

## Design Goals

- Never show a black video placeholder while a preview is loading.
- Separate message preloading from media preloading: loading older messages should only create lightweight placeholders.
- Load video previews only for items near the visible viewport, prioritizing what is actually on screen.
- Reuse cached first-frame thumbnails instead of repeatedly decoding videos.
- Keep existing scrolling, message batching, and video playback behavior unchanged.

## Shared Thumbnail Support (`ClipMedia.kt`)

- `ClipMedia.videoThumbnail(context, fileName)` is synchronized to avoid duplicate work when the phone UI and the web server request the same video thumbnail concurrently.
- First-frame thumbnails are extracted with `MediaMetadataRetriever` and cached as JPEG files next to the stored media as `thumb_<fileName>.jpg` (scaled to at most 720 px wide, JPEG quality 85).
- `ClipMedia.videoThumbnailFile(context, fileName)` ensures the cached thumbnail exists and returns the JPEG `File` for the web server.

## Phone Conversation (`MainActivity.kt`, `item_message.xml`)

### Placeholder

- The video thumbnail `ImageView` background is now `?attr/colorCodeBackground` instead of `#FF000000`.
- Until the bitmap arrives, the video bubble shows the theme-neutral placeholder, play badge, duration, and size meta pill.

### Viewport-Aware Loading

- Creating a video message no longer calls `loadVideoThumbnail` directly. Instead, the row root stores the video file name in `itemView.tag`, and the thumbnail `ImageView` starts with `tag = null`.
- `scheduleVisibleVideoThumbnails()` debounces scans by 80 ms using `thumbnailHandler`, so fast scrolling does not queue thumbnails for every intermediate position.
- Scans are scheduled after:
  - scroll changes (`OnScrollChangeListener`),
  - rendering messages and restoring/full-scrolling position,
  - loading earlier messages and restoring the scroll offset.
- `loadVisibleVideoThumbnails()`:
  - Uses `messageScrollView.scrollY` plus view height as the viewport.
  - Uses one full viewport height above and below the visible area as the preload margin.
  - Iterates rows in `messageList`, skips rows without a video file-name tag, and skips thumbnails already requested/loaded (`imageView.tag == fileName`).
  - Computes each video row's distance from the viewport (0 when visible, otherwise distance to the nearest viewport edge).
  - Sorts candidates by distance so visible videos load first, then preloads up to one screen away.
- `loadVideoThumbnail` sets the view tag immediately to mark the request in flight, decodes on the single-thread `thumbnailExecutor`, and posts the bitmap back on the main thread only if the tag still matches, the view is attached, and the bitmap is non-null.
- Pending debounce callbacks are removed in `onDestroy()`.

## Webpage Conversation (`web_admin.html`)

### Poster and Placeholder

- `.bubble-video` uses a neutral `rgba(128, 128, 128, 0.15)` background instead of black.
- Video elements receive `poster` from the clip's `thumbnailUrl` (with the access token appended by `appendToken()`).
- If `clip.width` and `clip.height` are available, the video element reserves its aspect ratio with CSS `aspect-ratio`, preventing layout jumps while media loads.

### Lazy Video Loading

- `observeVideo()` keeps `preload="none"` and stores the media URL in `data-src`.
- An `IntersectionObserver` uses `chatScroll` as its root with a preload margin of `max(320px, chatScroll.clientHeight)` above and below the viewport.
- When a video enters that margin, it is unobserved, `data-src` is consumed, `preload` becomes `"metadata"`, and `src` is assigned.
- The poster remains visible while metadata/first frame loads, so no black frame is shown.
- If `IntersectionObserver` is unavailable, the fallback still sets `preload="metadata"` and loads `src` immediately; the poster and neutral background still prevent the black-block appearance.

## Web Server Thumbnail Endpoint (`WebAdminServer.kt`)

- New token-protected route: `GET /api/thumb/<fileName>`.
- The handler validates the file name, calls `ClipMedia.videoThumbnailFile(context, fileName)`, and serves the cached JPEG with `Cache-Control: private, max-age=3600`.
- Video entries in `GET /api/clips` now include:
  - `thumbnailUrl`: `/api/thumb/<fileName>`
- Existing `/api/media/<fileName>` byte-range streaming remains unchanged for actual video playback.

## Behavior Summary

| Situation | Phone | Webpage |
| --- | --- | --- |
| Older messages loaded on scroll | Rows created with neutral placeholder and filename tag | `<video>` created with poster, `preload="none"`, and `data-src` |
| Video visible or near viewport | Thumbnail queued, visible items first | IntersectionObserver starts metadata load with poster visible |
| Video far from viewport | No thumbnail work queued | No video download started |
| Thumbnail already cached | JPEG decoded/cached thumbnail reused | Cached JPEG poster served by `/api/thumb` |
| First frame not ready | Theme-neutral placeholder + play badge/meta | Neutral background + poster (or placeholder if unavailable) |

## Files Involved

- `app/src/main/java/com/example/codereader/ClipMedia.kt`
- `app/src/main/java/com/example/codereader/MainActivity.kt`
- `app/src/main/java/com/example/codereader/WebAdminServer.kt`
- `app/src/main/res/layout/item_message.xml`
- `app/src/main/assets/web_admin.html`
