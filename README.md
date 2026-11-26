# YourTube

**A 100% offline, private local video studio and player suite** — a late-2026 YouTube-style Android app
(`com.yourtube.local`) and a matching standalone Windows desktop application (`YourTube.exe`).

YourTube is a LibreTube-based project that has been rebuilt around the idea that a video studio should
never need a network. There is no Piped instance picker, no SponsorBlock, no NewPipeExtractor and no
external API of any kind: every channel, video, thumbnail, banner, avatar, comment and view count lives
on your device.

---

## What's inside

| | Android | Windows PC |
|---|---|---|
| Local channels, videos, thumbnails, banners, avatars | Room (SQLite) + `filesDir/yourtube_media/` | IndexedDB (blobs) |
| YouTube-style home grid, watch page, channel page, search | ✅ | ✅ |
| YouTube Sans-style display font + Roboto | bundled TTFs in `res/font` | bundled TTFs in `assets/fonts` |
| Ambient mode gradients from the active thumbnail | AndroidX Palette | canvas colour extraction |
| Custom threaded comments with likes | ✅ | ✅ |
| Custom view / date / like counts | ✅ | ✅ |
| Backup / transfer | local media library | JSON export + import in Settings |

### Android app

- Boots straight into **YourTube Home**, fully offline. The manifest declares **no `INTERNET`
  permission at all**, so the app physically cannot make a request.
- **Floating liquid-glass bottom navigation**: a rounded, translucent frosted capsule with Home,
  Search, a prominent center **+ Create** button, and You.
- **Swipeable top filter bar**: translucent bar with the YourTube wordmark, search icon and horizontally
  scrollable chips — `All / Home`, `Subs` (all local channels) and `Recently Added`.
- **Create sheet**: dark glass bottom sheet with *Create Channel* and *Upload Video*.
- **Ambient mode**: the dominant colour of the active thumbnail is extracted with AndroidX Palette and
  cast as a soft radial glow behind the player, the watch metadata, the translucent pills and the glass
  navigation bar.
- **Channel editor**: name, `@handle`, custom subscriber count, bio, avatar and banner from the gallery.
- **Video editor**: pick a local MP4/WebM/… file, assign a channel, custom thumbnail, title,
  description, view count, upload date and like count (with an interactive like toggle).
- **Threaded comments**: add, reply, edit or delete comments with commenter name, `@handle`, optional
  avatar, text, timestamp and like/heart toggle.
- **Home / Search / You**: Home shuffles the local library on launch and on pull-to-refresh; Search
  filters titles, descriptions, channel names and handles; You shows Channels, All videos, Watch history
  and Liked videos.
- Playback uses Media3/ExoPlayer on the imported file inside internal storage.

### Windows PC app (`pc-desktop/`)

A separate Electron application that recreates the standard YouTube PC website offline:

- Top header with hamburger menu, wordmark, centered pill search bar and a **+ Create** menu
  (Create Channel / Upload Video).
- Collapsible left guide: Home, Subscriptions (every local channel with its avatar) and You, plus Settings.
- Responsive multi-column Home grid with 16:9 **hover-preview thumbnails**, duration pills, channel
  avatars, titles, channel names, views and upload dates.
- Full watch page: 16:9 player with **Theater Mode** and **Ambient Mode** glow, channel bar with
  Subscribe / Edit Channel, pill action buttons (Like counter, Edit Video), expandable description,
  threaded comments on the left and an **Up Next** column of local recommendations.
- Channel page with wide banner, avatar, name, `@handle`, subscriber count, Edit Channel modal and a
  Videos tab, plus offline search results.
- **Settings → Backup & transfer** exports or imports a JSON backup of channels, video metadata,
  comments and watch history.
- The Electron session **blocks every http/https request**; media is played from IndexedDB blobs with
  native HTML5 video.

---

## Typography

Both apps ship the same fonts so the typography is identical offline:

- **Display / headings / wordmark / video titles / counters:** Poppins SemiBold, Bold and ExtraBold —
  a clean open-source geometric sans used as the YouTube Sans stand-in (tight negative tracking,
  bold weights).
- **Body / metadata / search / chips / comments:** Roboto Regular 400, Medium 500 and Bold 700.

Android: `app/src/main/res/font/` · Windows: `pc-desktop/assets/fonts/`.
Poppins is licensed under the SIL Open Font License; Roboto is licensed under Apache 2.0.

---

## Building

Nothing in this repository is built inside the coding container — the GitHub Actions workflow does it.

### Android APK

```bash
./gradlew :app:assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk
```

Requires JDK 17 and the Android SDK (compileSdk 36). The app id is `com.yourtube.local`.

### Windows desktop app

```bash
cd pc-desktop
npm install
npm run package:win
# → dist/YourTube-win32-x64/YourTube.exe (+ resources and assets)
```

`npm start` runs the app from source during development.

### CI

`.github/workflows/build-apps.yml` runs two parallel jobs on every push to `master` / `main`:

1. **android-apk** (ubuntu-latest, JDK 17) — builds only `:app:assembleDebug` and uploads
   `app/build/outputs/apk/debug/*.apk` as **app-debug**.
2. **windows-exe** (windows-latest) — installs `pc-desktop/` dependencies, packages the standalone
   folder with `electron-packager --platform=win32 --arch=x64` and uploads
   `pc-desktop/dist/YourTube-win32-x64` as **yourtube-pc-windows-exe**.

---

## Where your data lives

**Android** — `filesDir/yourtube_media/` holds imported media:

```
videos/      imported video files
thumbnails/  custom thumbnails
avatars/     channel and commenter pictures
banners/     channel banners
```

Metadata (channels, videos, comments, history) is stored in Room at `databases/yourtube.db`.

**Windows** — everything is in the app's IndexedDB database (`yourtube-pc`) on the local machine.
Use Settings → Export JSON backup to move channels and metadata between PCs; video files stay on the
machine they were imported on.

---

## Project layout

```
app/                       Android app (Kotlin, Room, Media3, Material 3)
  src/main/java/com/yourtube/local/
    data/                  entities, DAOs, database, repository
    ui/                    MainActivity, home/search/library/channel/watch screens
    ui/dialogs/            glass create + channel/video/comment editors
    ui/widgets/            ambient + 16:9 layout helpers
  src/main/res/font/       Roboto + Poppins TTFs
pc-desktop/                Windows Electron app
  main.js                  offline window + request blocking
  src/                     YouTube-PC layout (index.html, styles.css, app.js, db.js)
  assets/fonts/            Roboto + Poppins TTFs
.github/workflows/         parallel APK + Windows build
```

## License

YourTube is based on LibreTube and remains free software under the
[GNU General Public License v3 or later](LICENSE).
