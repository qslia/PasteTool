# 粘贴工具（Paste Tool）

<img src="screenshots/icon.svg" width="128" alt="粘贴工具应用图标">

[English](README.md) | 简体中文

一款聊天式的双向剪贴板桥接工具，通过同一 Wi-Fi 在手机和电脑之间共享文字、图片、视频和通用文件——无需账号，无需云服务。

- **电脑 → 手机**：在电脑网页上发送文字、图片、视频或通用文件（例如 `.apk`、`.pdf`、`.zip`、`.docx`）；它会以右侧气泡出现在手机对话中，点击 **复制** 或 **保存**（点击图片或双击视频可全屏打开）。
- **手机 → 电脑**：在手机输入框中输入消息，或点击 **发送** 旁的 **+** 按钮选择 **选择图片** / **选择视频** / **选择文件** 从手机发送媒体或文件；它会自动出现在网页对话中，在网页上点击 **复制** 或 **保存**。

> **注意**：所有消息和媒体文件仅保存在手机的应用存储空间中。卸载或删除应用后，全部消息和媒体文件也会一并删除——请先保存需要保留的内容。

## 支持的格式与限制

| 类型 | 格式 | 大小上限 | 说明 |
| --- | --- | --- | --- |
| 文字 | 任意 UTF-8 文本，包括多行和带缩进的文本 | 500,000 个字符 | 换行符规范化为 `\n`；缩进和空行原样保留 |
| 图片 | PNG、JPEG、WebP、GIF、BMP、HEIC/HEIF（Android `BitmapFactory` 支持的格式） | 4 GB | 以流式方式写入磁盘并通过解码尺寸校验；在对话中显示为缩放预览 |
| 视频 | MP4/M4V、MOV、WebM、MKV、3GP、AVI（能否播放取决于手机解码器；最广泛支持的是 MP4/H.264/AAC 和 WebM/VP9） | 4 GB | 使用 `MediaMetadataRetriever` 校验；提取首个关键帧作为缩略图 |
| 通用文件 | 任意文件类型/扩展名，例如 APK、PDF、ZIP、RAR、7Z、TAR/GZ、DOC/DOCX、XLS/XLSX、PPT/PPTX、TXT/MD/CSV/JSON/XML/HTML、EPUB 以及其他二进制或文本文件 | 4 GB | 保留原始文件名用于显示和保存；内容以流式方式写入应用私有存储 |

所有类型都支持双向发送（电脑 → 手机和手机 → 电脑）。通用文件不限制 MIME 类型；浏览器未提供 MIME 类型时，服务器会根据文件名扩展名推断（无法推断时使用 `application/octet-stream`）。

## 界面草图

手工绘制的手机端与网页端矢量线框图（非截图）：

<table>
<tr>
<td align="center" valign="top"><img src="screenshots/phone-ui.svg" width="280" alt="手机界面草图"><br><sub>手机应用：聊天气泡、视频缩略图、+ 媒体菜单、输入框</sub></td>
<td align="center" valign="top"><img src="screenshots/webpage-ui.svg" width="700" alt="网页界面草图"><br><sub>网页端：语言切换、对话列表、内嵌视频/图片气泡、输入框</sub></td>
</tr>
</table>

## 功能

- **应用锁**：应用启动时以及从后台返回时，会先要求通过手机的生物识别或锁屏凭据（指纹、面容、PIN、图案或密码）验证，之后才会显示消息和文件。手机需要先设置锁屏；应用不会另外保存密码。可以在 **设置（齿轮）→ 应用锁** 中开启/关闭，修改会在下次启动时生效。
- **手机端对话**（最多显示最新 1000 条消息；启动时只渲染最新 20 条，滚动到顶部附近时会自动每次加载 20 条更早的消息；图片预览在后台线程解码）：
  - 聊天气泡显示发送方名称（**手机** 或 **电脑**）：电脑发来的消息在右侧；本机发送的消息在左侧（强调色）。每个消息气泡底部都有 **删除** 操作；收到的文字气泡还有 **复制**，收到的图片/视频/文件气泡还有 **保存**（图片写入 `Pictures/PasteTool`，视频写入 `Movies/PasteTool`，通用文件写入 `Downloads/PasteTool`）。Android 10 及以上使用 `MediaStore` 保存，无需权限；Android 7–9 会请求存储权限。保存的图片/视频文件名为 `paste_YYYYMMDD_HHmmss.<ext>`；通用文件保留原始文件名（旧版存储重名时追加时间戳后缀）。
  - **底部输入框**：输入消息并点击 **发送**；点击 **发送** 右侧的 **+** 按钮打开菜单，包含 **选择图片**、**选择视频** 和 **选择文件**（系统选择器）。选中的图片、视频和文件会立即发送到电脑。
  - **通用文件**：任意文件类型（APK、PDF、ZIP、办公文档、文本等，最大 4 GB）都可以双向发送。通用文件私密保存，在对话中显示为文件卡片（类型徽标、原始文件名和大小），删除消息时从存储中移除。
  - **在手机上删除**：点击任意消息气泡（文字、图片、视频或文件）底部的 **删除**；会从 SQLite 中删除该消息，并删除其保存的媒体/缩略图文件。
  - **图片**：私密保存在应用内，在对话中显示为缩放预览，删除消息时从存储中移除。支持 PNG、JPEG、WebP、GIF、BMP 和 HEIC/HEIF；最大图片大小 4 GB。
  - **视频**：私密保存在应用内，在对话中显示缩略图预览（使用 `MediaMetadataRetriever` 提取首个关键帧，作为 JPEG 缓存在视频旁，居中播放徽标、时长和文件大小标签），删除消息时连同缓存缩略图一起移除。最大视频大小 4 GB；发送或接收时使用 `MediaMetadataRetriever` 校验视频（能否播放取决于手机解码器，常见支持 MP4/MOV/WebM/MKV/3GP/AVI）。
  - **全屏图片查看器**：点击任意图片气泡全屏打开（黑色背景，顶栏显示发送方）。双指捏合缩放，查看器中单击在适应屏幕和 2.5 倍缩放之间切换，拖动平移，返回键或箭头关闭。查看时屏幕保持常亮。
  - **气泡内嵌视频播放**：点击气泡中的视频预览即可原地播放——内嵌播放器在原位置、原尺寸替换缩略图/播放徽标/信息，**不显示播放进度条或控制条**；视频会持续循环播放，直到再次点击暂停或继续。为避免黑屏闪烁，播放器准备期间缩略图保持在最上层，直到首帧渲染完成才替换（`MEDIA_INFO_VIDEO_RENDERING_START`，并带一个短暂的后备定时器）。同一时间只播放一个内嵌视频，应用退到后台时会暂停，播放出错时恢复预览并显示提示。
  - **全屏视频播放器**：双击视频气泡打开带播放控制的 `VideoPlayerActivity`；播放过程中可双指捏合缩放、拖动平移且不会中断播放，视频会持续循环播放，旋转/暂停后会保留播放位置，播放时屏幕保持常亮。
  - 自动滚动到最新消息；今天的消息时间显示为 `HH:mm`，更早的显示为 `MM-dd HH:mm`；保留换行和缩进。
  - 键盘适配布局（输入框保持在软键盘上方）。
- **通过 Wi-Fi 的网页管理（电脑浏览器）**：
  - 点击手机顶栏中的 **WiFi 图标**（齿轮右侧）打开 **Web Admin**，在手机上设置**简易入口登录**（账号和密码），然后启动内嵌 HTTP 服务（NanoHTTPD）。页面会显示一个**简易入口**（不含令牌的短地址）以及带访问令牌的完整 URL。在电脑浏览器中只输入简易入口（例如 `http://192.168.1.20:8080/`）会打开登录页，输入手机上设置的账号和密码后跳转到带令牌的 `/?token=...` 私密链接，无需手动输入令牌。必须同时设置账号和密码才会启用简易入口。所有 `/api/*` 和媒体请求仍然需要令牌。
  - **语言切换（English / 中文简体）**：左侧栏中的按钮可切换页面语言，并将选择保存在浏览器的 `localStorage`（`pasteToolWebLang`）中；所有标题、按钮、占位文字、发送方名称、状态提示、确认框和服务器错误都会翻译。
  - **网页主题**：通过左侧栏中语言切换按钮旁的按钮选择 **浅色**、**深色**、**Mori Soft** 或 **Mori Forest**；选择保存在浏览器的 `localStorage`（`pasteToolWebTheme`）中，与手机主题无关。
  - **对话视图**：实时聊天记录（每 1.5 秒自动刷新），显示文字、图片、视频和文件消息及发送方名称（**手机** / **电脑**）；电脑发送的消息在左侧，手机发来的消息在右侧。与手机端相同，先渲染最新 20 条消息，滚动到顶部附近时每次再加载 20 条更早的消息，并保持当前滚动位置不变。
  - 每个文字气泡都有 **复制**（使用 `execCommand('copy')` 后备方案，因此在本地 `http://` 地址下也可用）和 **删除**。图片气泡有 **复制**（尽力而为，见下文）、**保存**（下载图片）和 **删除**——但从本电脑发出的图片只有 **复制** 和 **删除**，因为它们已经在电脑上。点击图片可全屏打开。视频气泡使用循环播放的带控制条内嵌 HTML5 `<video>` 播放器（内嵌模式和浏览器全屏模式下都会循环播放），并仅在滚动到可见区域附近时才懒加载（因此打开页面时不会请求所有视频），并带有 **删除**；手机发来的视频还有 **保存**（下载），本电脑发出的视频只有 **删除**。文件气泡显示原始文件名、扩展名徽标和大小以及 **删除**，手机发来的文件还有 **保存**（使用原始文件名下载）。输入框底部的 **清空** 按钮只会清空文字输入框。
  - **底部输入框**：输入或粘贴文字并点击 **发送到手机**（或 Ctrl+Enter）；通过页面任意位置粘贴、拖放，或点击 **发送图片** / **发送视频** / **发送文件** 发送图片、视频或通用文件（文件选择器和拖放/粘贴均支持一次选择多个文件）。图片、视频和通用文件上限均为 4 GB。
  - 所有 API/媒体请求都需要 URL 中的令牌；缺少或错误的令牌会返回 `401`。浏览器访问 `/` 或 `/index.html` 且没有有效令牌时会显示账号/密码登录页；`POST /login` 成功后以 `302` 跳转到 `/?token=<token>`。
  - 服务在前台服务中运行并显示通知，因此应用退到后台后仍可工作。可在 Web Admin 页面或通知栏中停止服务。
  - 两侧的更改会立即显示：网页轮询手机，手机通过本地广播刷新。
  - **在网页上复制图片**：浏览器仅允许在安全上下文中将图片写入剪贴板；在本地 `http://` 地址下，后备方案会选中图片并复制（适用于 Chromium 内核浏览器），而 **保存** 始终可用。
- **赞赏作者（顶栏 👍 图标）**：打开一个跟随当前主题的对话框，显示作者的微信赞赏码（`screenshots/zanshangma.png`，随应用打包在 `res/drawable-nodpi/zanshangma.png`）和简短说明；用户可以扫码或截图后请作者喝杯咖啡。
- **设置（右上角齿轮图标）**：设置对话框及其主题 / 字体大小 / 语言 / 帮助对话框会使用当前所选主题的颜色和表面（`MaterialAlertDialogBuilder`）。
  - **应用锁**：开启或关闭启动时的生物识别/锁屏凭据锁；设置会被保存，并在下次启动时生效。
  - **主题**：浅色（默认）、深色、Mori Soft 和 Mori Forest；气泡颜色会随主题调整；选择会在重启后保留。
  - **字体大小**：可选 小 / 默认 / 大 / 特大；重启后保留。
  - **语言**：可选 **English** 或 **简体中文**；整个应用界面（页面、对话框、通知、帮助）会立即切换，选择保存在 `language_prefs` 中。应用文案位于 `res/values/strings.xml`（英文）和 `res/values-zh-rCN/strings.xml`（简体中文）；`BaseActivity` 使用保存的语言环境包装 Context。
  - **帮助与说明**：说明双向使用流程的首页指南。

## 页面

| 页面 | 用途 |
| --- | --- |
| `MainActivity` | 粘贴工具对话：文字/图片/视频/文件气泡，收到消息的复制/保存，带发送和 +（选择图片/选择视频/选择文件）的输入框；顶栏 WiFi 图标打开 Web Admin，齿轮打开设置 |
| `ImageViewerActivity` / `ZoomImageView` | 全屏图片查看器，支持双指/单击缩放和拖动平移 |
| `VideoPlayerActivity` / `ZoomTextureView` | 带播放控制、双指缩放和拖动平移的全屏视频播放器 |
| `WebAdminActivity` | 启动/停止本地网页管理服务并显示/复制其 URL |

## 项目结构

```text
app/src/main/
├── java/com/example/codereader/
│   ├── BaseActivity.kt              # 应用语言/字体设置，并负责生物识别/锁屏凭据应用锁
│   ├── MainActivity.kt              # 粘贴工具聊天界面：气泡、输入框、剪贴板操作
│   ├── ImageViewerActivity.kt       # 全屏图片查看器
│   ├── ZoomImageView.kt             # 支持双指/单击缩放和平移的图片视图
│   ├── VideoPlayerActivity.kt       # 全屏视频播放器
│   ├── ZoomTextureView.kt           # 支持双指缩放和平移的全屏视频纹理视图
│   ├── Clip.kt                      # 消息模型（文字/图片/视频/文件）及文字校验
│   ├── ClipDbHelper.kt              # 消息的 SQLite 表结构与查询
│   ├── ClipMedia.kt                 # 在 filesDir/media 中保存/校验/解码共享的图片、视频和文件
│   ├── WebAdminServer.kt            # NanoHTTPD 服务：网页 + 消息/媒体 API（支持 Range 请求）
│   ├── WebAdminServerManager.kt     # 服务生命周期、Wi-Fi IP、令牌、URL
│   ├── WebAdminService.kt           # 保持服务运行的前台服务
│   ├── WebAdminActivity.kt          # 启动/停止页面，含 URL 和复制按钮
│   ├── LanguageManager.kt           # 语言选项（English / 简体中文）、持久化、语言环境包装
│   ├── FontSizeManager.kt           # 字体大小选项、持久化、Context 包装
│   ├── ThemeManager.kt              # 四种可选主题
│   └── EdgeToEdgeUtils.kt           # Edge-to-edge 系统栏间距处理
├── assets/
│   └── web_admin.html               # 内嵌网页管理页面（HTML/CSS/JS）
└── res/
    ├── drawable/                    # 图标（含 ic_thumb_up）、气泡/输入框背景、自适应图标图层
    ├── drawable-nodpi/              # zanshangma.png（赞赏对话框中显示的微信赞赏码）
    ├── layout/                      # 页面、消息气泡和赞赏对话框布局
    ├── mipmap-*/                    # 启动器图标（旧版 PNG + 自适应图标）
    ├── values/                      # 英文字符串、颜色、主题
    ├── values-zh-rCN/               # 简体中文字符串
    └── xml/                         # 备份规则和 FileProvider 路径（file_paths.xml）
```

单元测试位于 `app/src/test/java/com/example/codereader/`（`ClipValidatorTest`）。

## Web Admin API

内嵌服务绑定到手机的 Wi-Fi IPv4 地址，从第一个空闲端口 `8080` 到 `8089`。启动服务后，应用会显示完整 URL（含 `?token=<token>`）；令牌使用 `SecureRandom` 生成一次并保存在应用的私有 `SharedPreferences` 中。

所有 API/媒体请求都必须包含 `?token=<token>`。网页入口 `GET /`（或 `/index.html`）例外：没有有效令牌时会显示登录页；使用表单字段 `username` 和 `password` 向 `POST /login` 提交手机上保存的账号密码，成功后返回 `302 Found` 和 `Location: /?token=<token>`。如果手机上尚未保存账号和密码，简易入口只显示提示信息，不显示登录表单。账号和密码保存在应用的私有 `SharedPreferences`（`web_admin_prefs`）中。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| `GET` | `/` | 网页管理页面（HTML/CSS/JS）；没有有效令牌时显示简易入口登录页 |
| `POST` | `/login` | 简易入口登录表单（`username`、`password`）；成功后跳转到 `/?token=<token>` |
| `GET` | `/api/clips` | 所有已保存消息，最新在前（最多 1000 条）；每条包含 `id`、`content`、`source`、`createdAt`、`type`（`text`、`image`、`video` 或 `file`）；图片还包含 `mimeType`、`width`、`height`、`imageUrl`；视频还包含 `mimeType`、`width`、`height`、`durationMs`、`sizeBytes`、`mediaUrl`；文件还包含 `name`、`mimeType`、`sizeBytes`、`fileUrl` |
| `POST` | `/api/clips` | 从电脑向手机发送文字：`{ "content": "..." }`；以 `source: "computer"` 保存 |
| `POST` | `/api/clips/image` | 从电脑向手机发送图片：请求体为原始图片字节，`Content-Type: image/*`（最大 4 GB，流式写入磁盘）；以 `source: "computer"` 保存 |
| `POST` | `/api/clips/video` | 从电脑向手机发送视频：请求体为原始视频字节，`Content-Type: video/*`（最大 4 GB，流式写入磁盘）；以 `source: "computer"` 保存 |
| `POST` | `/api/clips/file?name={fileName}` | 从电脑向手机发送通用文件：请求体为原始文件字节，`Content-Type` 任意（最大 4 GB，流式写入磁盘）；`name` 为原始显示文件名；以 `source: "computer"` 保存 |
| `GET` | `/api/media/{fileName}` | 下载/串流已保存的图片、视频或文件（需要令牌）。支持 HTTP `Range`（`206 Partial Content`，无效范围返回 `416`，`Accept-Ranges: bytes`），因此网页视频可以拖动进度 |
| `DELETE` | `/api/clips?source=phone\|computer` | 清空某一方向的消息（及其媒体文件）；省略 `source` 则清空全部 |
| `DELETE` | `/api/clips/{id}` | 删除一条消息（及其媒体文件） |

`GET /api/clips` 返回的消息示例：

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

行为与错误：

- `POST /api/clips` 要求提供文字 `content`，可包含多行；换行符会规范化为 `\n`，缩进和空行会原样保留。最大长度 500,000 个字符。
- `source` 为 `"phone"`（手机应用发送）或 `"computer"`（网页发送）。
- 图片上传会流式写入磁盘，并通过 Android `BitmapFactory` 解码尺寸来校验；空文件、损坏或过大文件返回 `400`（例如 `Not a valid image`、`Image is too large (max 4 GB)`）。图片保存在应用私有的 `filesDir/media` 目录。
- 视频上传会流式写入磁盘，并用 Android `MediaMetadataRetriever` 校验（宽、高、时长）；空文件、损坏或过大文件返回 `400`（例如 `Not a valid video`、`Video is too large (max 4 GB)`）。视频保存在同一个私有 `filesDir/media` 目录。
- 通用文件上传（`POST /api/clips/file`）会以生成的内部安全文件名流式写入磁盘，同时保留原始 `name` 用于显示和下载；空文件或过大文件返回 `400`（例如 `File is empty`、`File is too large (max 4 GB)`）。文件同样保存在 `filesDir/media` 目录。
- 图片 `imageUrl`、视频 `mediaUrl` 和文件 `fileUrl` 是相对路径；追加 `?token=<token>`（网页会自动处理）即可加载。
- `createdAt` 是 Unix 毫秒时间戳；网页负责格式化显示。
- JSON 请求体上限 1 MB；图片、视频和文件上传上限均为 4 GB。
- 无效输入返回 `400` 和 `{ "success": false, "error": "..." }`（例如 `Text is required`）。
- 不存在的 ID/媒体文件返回 `404`；缺少或错误的令牌返回 `401`；未知路由返回 `404`。

## 技术栈

- Kotlin
- Android SDK `compileSdk` / `targetSdk` 37，`minSdk` 24
- SQLite（`SQLiteOpenHelper`）
- AppCompat + Material Components
- ConstraintLayout
- AndroidX `BiometricPrompt`（`androidx.biometric`），使用生物识别或设备锁屏凭据实现应用锁
- AndroidX `FileProvider`（将保存的图片/视频/文件共享到手机剪贴板）
- `VideoView` + `MediaController` 播放视频；`MediaMetadataRetriever` 读取视频信息
- NanoHTTPD（内嵌本地 Web 服务，支持媒体 HTTP Range 请求）
- JUnit 单元测试

## 权限

| 权限 | 用途 |
| --- | --- |
| `INTERNET` | 提供本地网页管理页面和 API |
| `ACCESS_NETWORK_STATE` | 本地服务访问网络状态 |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | 通过前台服务和通知保持网页管理服务在后台运行 |
| `POST_NOTIFICATIONS` | 显示前台服务通知（Android 13+） |
| `WRITE_EXTERNAL_STORAGE`（max SDK 28） | 在 Android 7–9 上将收到的图片/视频/文件保存到 `Pictures/PasteTool` / `Movies/PasteTool` / `Downloads/PasteTool`；Android 10+ 不请求 |

`WebAdminActivity`、`WebAdminService`、`ImageViewerActivity` 和 `VideoPlayerActivity` 均不导出，只能从应用内部启动。

非导出的 `FileProvider`（`<applicationId>.fileprovider`）仅暴露应用的 `filesDir/media` 目录，以便将图片、视频和文件以 `content://` URI 放入手机剪贴板。由于媒体/文件数据保存在应用私有存储中，不需要额外的存储权限。

## 数据库

数据库名：`paste_tool.db`（版本 4）

表 `clips`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | INTEGER PRIMARY KEY | 连续的 `1..N` 编号 |
| `content` | TEXT NOT NULL | 文字消息的文本；媒体/文件消息为空字符串 |
| `source` | TEXT NOT NULL | `phone` 或 `computer` |
| `created_at` | INTEGER NOT NULL | Unix 毫秒时间戳；已建索引 |
| `type` | TEXT NOT NULL | `text`（默认）、`image`、`video` 或 `file` |
| `file_name` | TEXT | `filesDir/media` 中保存的文件名（文字消息为 NULL） |
| `mime_type` | TEXT | 媒体/文件 MIME 类型（文字消息为 NULL） |
| `width` | INTEGER NOT NULL | 媒体宽度（像素，文字/文件消息为 0） |
| `height` | INTEGER NOT NULL | 媒体高度（像素，文字/文件消息为 0） |
| `duration_ms` | INTEGER NOT NULL | 视频时长（毫秒，文字/图片/文件为 0） |
| `size_bytes` | INTEGER NOT NULL | 保存的媒体/文件大小（字节，文字消息为 0） |
| `display_name` | TEXT | 通用文件的原始文件名（文字/图片/视频为 NULL） |

迁移：版本 2 增加 `type`、`file_name`、`mime_type`、`width` 和 `height`（已有文字消息变为 `type = 'text'`）；版本 3 增加 `duration_ms` 和 `size_bytes`；版本 4 为通用文件增加 `display_name`。

剪贴板与媒体说明：

- 手机发送图片/视频使用系统照片选择器（**+ → 选择图片** / **选择视频**），无需存储权限；选中的媒体会被读取、校验并私密保存。发送通用文件使用系统文档选择器（**+ → 选择文件**），读取输入流、执行 4 GB 上限校验，并私密保存同时保留原始显示文件名。
- 复制文字到手机剪贴板使用 `ClipData.newPlainText`。复制收到的图片/视频/文件会使用 `ClipData.newUri` 将 `FileProvider` `content://` URI 放入剪贴板，其他应用可粘贴；如果某个应用不接受剪贴板媒体/文件，可从网页/相册/下载目录保存。
- Android 13 及以上系统在复制到剪贴板时会显示自己的复制确认提示。

## 构建与运行

要求：Android Studio（或 Android SDK + JDK 11）以及已连接的设备/模拟器。

```powershell
# Windows
.\gradlew.bat testDebugUnitTest assembleDebug

# macOS / Linux
./gradlew testDebugUnitTest assembleDebug
```

Debug APK 输出：`app/build/outputs/apk/debug/app-debug.apk`

发布构建：

```powershell
.\gradlew.bat assembleRelease
```

发布 APK 输出：`app/build/outputs/apk/release/app-release.apk`。当前使用本地调试密钥签名，可直接安装并覆盖已有调试版本；上架应用商店前请替换为你自己的发布密钥。

在已连接设备上安装：

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

## 使用

1. 在手机上打开 **粘贴工具**。
2. 在 Web Admin 页面 **简易入口登录** 处设置账号和密码（点击 **保存账号和密码**），然后点击 **启动服务**。屏幕会显示简易入口（如 `http://192.168.1.20:8080/`）和带令牌的完整私密 URL（如 `http://192.168.1.20:8080/?token=...`）。
3. 在连接同一 Wi-Fi 或热点的电脑浏览器中输入简易入口地址，用设置的账号和密码登录后会跳转到带令牌的私密链接（也可以直接打开复制好的完整 URL）。
4. **电脑 → 手机（文字）**：在网页输入框中输入或粘贴文字并点击 **发送到手机**。消息会显示在网页对话左侧；在手机上以右侧气泡出现——点击 **复制** 后可在手机任意位置粘贴。
5. **电脑 → 手机（图片）**：在网页任意位置粘贴（Ctrl+V）、拖放图片，或点击 **发送图片**。手机上会出现图片气泡；点击图片可全屏查看（双指或单击缩放、拖动平移），点击 **复制** 放入手机剪贴板，或点击 **保存** 保存到相册（`Pictures/PasteTool`）。
6. **电脑 → 手机（视频）**：将视频拖放到网页、粘贴，或点击 **发送视频**（最大 4 GB）。发送后网页显示带控制条的视频气泡。手机上显示带时长和大小的视频缩略图；点击可在气泡内循环播放，双击打开全屏播放器，点击 **复制** 放入手机剪贴板，或点击 **保存** 保存到 `Movies/PasteTool`。
6b. **电脑 → 手机（文件）**：点击 **发送文件**、拖放任意文件或粘贴文件（最大 4 GB）。网页显示带扩展名徽标、文件名和大小的文件卡片。手机上显示带原始文件名和大小的文件卡片；点击 **复制** 放入手机剪贴板，或点击 **保存** 保存到 `Downloads/PasteTool`。
7. **手机 → 电脑（文字）**：在输入框输入消息并点击 **发送**。网页对话会自动更新；点击消息上的 **复制**（或 **删除**），然后在电脑任意位置粘贴。
8. **手机 → 电脑（图片/视频/文件）**：点击 **发送** 旁的 **+**，选择 **选择图片**、**选择视频** 或 **选择文件**，然后用系统选择器选择文件。内容会出现在网页对话中（图片：**复制** / **保存**；视频：内嵌播放器，**保存** 用于下载；文件：文件卡片，**保存** 使用原始文件名下载）。
9. 在网页上使用每条消息的 **删除** 移除旧消息及其媒体文件。完成后在 **Web Admin** 页面或通知栏中停止服务。

## 故障排查

- **页面打不开**：确保手机和电脑连接同一 Wi-Fi/热点，且路由器未开启客户端隔离（AP 隔离）。
- **`401` 响应**：URL 缺少令牌或令牌已过期；请从手机屏幕重新复制 URL。
- **启动失败**：手机可能未连接 Wi-Fi/热点，或端口 `8080`–`8089` 均被占用。
- **网页复制失败**：部分浏览器限制剪贴板脚本；后备方案通常在点击按钮时有效——如果仍失败，请选中文字后按 Ctrl+C。图片的 **复制** 被阻止时可使用 **保存**。
- **网页图片粘贴无反应**：确保剪贴板中是图片文件（而不是文件路径或链接），且图片小于 4 GB；也可以使用 **发送图片** 或拖放。
- **手机上 选择图片 / 选择视频 失败**：确保文件是小于 4 GB 的图片或小于 4 GB 的视频，且格式受 Android 支持；如果读取或校验失败，输入框上方的状态行会显示原因。
- **手机上粘贴的图片被拒绝**：仅接受 Android 能识别的真实图片格式（PNG、JPEG、WebP、GIF、BMP、HEIC）；超过 4 GB 的文件会被拒绝。
- **保存的图片或视频在相册中看不到**：请查看 `Pictures/PasteTool`（图片）或 `Movies/PasteTool`（视频）；通用文件请查看 `Downloads/PasteTool`。Android 7–9 保存后会运行媒体扫描，相册可能需要几秒钟才会显示。保存失败时应用会显示提示，不会静默失败。
- **网页发送视频失败**：视频必须小于 4 GB 且为 Android 能读取的格式（常见为 MP4/H.264 或 WebM）。浏览器会以原始文件及其 `video/*` MIME 类型发送；如果失败，消息区域会显示服务器错误。
- **视频在手机或网页上无法播放**：播放支持取决于手机解码器（最广泛支持的是 MP4/H.264 和 WebM/VP9）。可以尝试在手机上用 **选择视频** 发送视频，并先确认该文件能在手机相册/浏览器中播放。
- **网页上新消息没有滚动到视野中**：页面仅在你接近底部时自动滚动；发送或删除后一定会滚动。
- **后台服务被停止**：部分手机厂商会激进地清理后台应用；如有需要，请为该应用允许后台活动/电池白名单。
- **更改不可见**：离开并返回应用页面；它会在恢复时重新加载 SQLite 中的消息（可见时也会在网页更改后立即刷新）。网页每 1.5 秒自动刷新。

## 支持

如果这个应用对你有帮助，欢迎通过微信请作者喝杯咖啡：

<img src="screenshots/zanshangma.png" width="240" alt="微信赞赏码">

## 许可证

MIT — 参见 [LICENSE](LICENSE)。
