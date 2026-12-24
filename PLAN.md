# Hephaestus — Plan

A personal Android app that scans the whole device storage, summarises what's using space, and compresses media to free it up. Fully offline, single user, sideloaded (not on the Play Store).

Status: **M1–M5 built** (scan, dashboard, saved scan, largest files, biggest folders, old downloads, duplicates, direct delete, image and video compression with review). Knight-art palette with an in-app light/dark switch. Tested on an Android 7 emulator; hardware H.265 encoding, GPS on videos and Android 11+ still need a check on a real phone. Zip (M6) is next.

---

## 1. Requirements

### Scan & summary
- Scan runs **only when the user opens the app and taps Scan**. No background scanning.
- The last scan is **saved** so the app opens instantly with the previous results (with a "scanned X ago" label).
- Scope: **all files** on internal storage (and SD card / USB if mounted).
- Summary shows:
  - Used vs free space
  - Breakdown by type: videos, images, audio, documents, archives, APKs, other
  - Largest files
  - Biggest folders (drill-down)
  - Duplicates
  - Old downloads (files in `Download/` older than **90 days**)
- Files can be **deleted directly** from any list (permanent, with a confirmation dialog).

### Viewing
- Tap a photo or video in any file list to view it full screen (pinch or double-tap to zoom, playback controls for video); the checkbox selects. Files are read in place, never copied.
- "Open in another app" passes a read-only link to the original (`FileProvider`).

### Search
- Images and Videos have a search by name or date (`FileSearch`): every word must match the name or the file's modified date. Dates can be typed (`june 2024`, `15/06/2024`, `2024-06`) or picked as a range.
- While searching, selecting, compressing and deleting only touch the files on screen.

### Apps
- Storage Insights has an Apps row; its screen lists installed apps with size, last use and an uninstall button (Android confirms each one). System apps are hidden by default and can't be uninstalled.
- Needs "Usage access", switched on once in Settings, for last use and full sizes. Android 7 can only report installer sizes.

### Compression
- Select **one or many** files (videos, images), choose a **preset** (Light / Balanced / Max).
- Show **estimated savings** before starting.
- Compress into a **copy**; the original is untouched until approved.
- **Review screen**: original vs copy (size, preview). Approve **all** or **per file**.
  - Approved → original deleted **permanently**, copy takes its place.
  - Rejected → copy deleted automatically.
- Copies keep the original's **metadata** (EXIF date/location/orientation for photos, creation time/rotation for videos, file modified date).

### Zip archive (extra)
- Select files/folders → create a `.zip`. Optionally delete originals after (same approval flow).

### Non-goals (for now)
- No cloud, accounts, ads, or network access at all.
- No iOS.
- No background/scheduled scans.

---

## 2. Tech stack

| Area | Choice |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose + Material 3 |
| Min / target SDK | minSdk **24** (Android 7.0), target latest; primary test device Android 13 |
| Architecture | Single module, MVVM (ViewModel + StateFlow), Coroutines |
| Persistence | Scan cache: a compact binary file (`ScanStore`). Compression batch: a small JSON file (`CompressionStore`). No database needed |
| Navigation | A small back stack in `MainViewModel` (no navigation library) |
| Video | AndroidX Media3 **Transformer** (uses the phone's hardware encoders, no FFmpeg) |
| Images | `BitmapFactory` / `Bitmap.compress` + AndroidX `ExifInterface` |
| Zip | `java.util.zip` |
| Long jobs | Foreground service with progress notification |
| Hashing | `MessageDigest` (SHA-256) |

No network permission in the manifest.

### Colour theme

Sampled from a reference illustration (white-and-gold armoured knight): **porcelain `#F3EEE8`**, **armour white `#FFFDF9`**, **radiant gold `#F7E39B`**, **champagne `#D5B87F`**, **brass `#8A6D33`**, **dark bronze `#4C3F35`**, **silver `#ADA2A2`**, and the near-black of the gauntlets **`#161312`**. (Replaces the earlier cream/antique-gold/charcoal palette.)

Light and dark schemes. A theme button in the dashboard's top bar picks **Follow system / Light / Dark** (saved; default Follow system), and the status/navigation bar icons switch with it. Material You dynamic colour is **off** so the theme always applies. All colours live in a Material 3 `ColorScheme` (no raw hex in components).

Contrast rule: text ≥ 4.5:1, icons/chart segments/UI outlines ≥ 3:1 (WCAG AA). Ratios below were measured.

Character: light mode is bright porcelain with white cards (thin ivory border), **dark bronze buttons with radiant-gold text** like the spear, and brass for icons and highlights. Dark mode is gauntlet black with gold buttons and porcelain text.

**Light scheme**

| Role | Colour | Used for | Contrast |
|---|---|---|---|
| background / surface | porcelain `#F3EEE8` | screen background, top bars | — |
| surfaceContainer | armour white `#FFFDF9` | cards | — |
| outlineVariant | `#E5DCC7` | card border | — |
| surfaceVariant | ivory `#ECE4D6` | storage bar track, "Free" | — |
| onSurface | ink `#2B2420` | main text | 13.2:1 on bg, 15.0:1 on cards |
| onSurfaceVariant | umber `#6E6056` | secondary text | 5.3:1 on bg, 6.0:1 on cards |
| primary | dark bronze `#4C3F35` | buttons, checkboxes | 8.8:1 on bg |
| onPrimary | radiant gold `#F7E39B` | text on buttons | 7.9:1 |
| tertiary | brass `#8A6D33` | icons, "X GB free", accents | 4.8:1 on cards |
| primaryContainer | champagne `#D5B87F` | progress fills | text on it 8.0:1 |
| error | `#B3261E` | delete | 6.4:1 |

**Dark scheme**

| Role | Colour | Used for | Contrast |
|---|---|---|---|
| background / surface | gauntlet `#161312` | screen background | — |
| surfaceContainer | `#221D1A` | cards | — |
| surfaceVariant | `#110E0D` | storage bar track, "Free" | — |
| onSurface | porcelain `#F3EEE8` | main text | 16.0:1 on bg, 14.5:1 on cards |
| onSurfaceVariant | silver `#ADA2A2` | secondary text | 6.7:1 |
| primary | gold `#E9CB86` | buttons, checkboxes | 11.8:1 on bg |
| onPrimary | `#221810` | text on buttons | 11.1:1 |
| tertiary | champagne `#D5B87F` | icons, accents | 8.7:1 |
| error | `#FFB4AB` | delete | 9.8:1 |

**Category colours** (storage bar, file-type icons): gold, rose-bronze, olive, silver, bronze, mauve and pewter. Each mode has its own variant so every colour stays ≥ 3:1 against the cards.

| Category | Light | Dark |
|---|---|---|
| Videos | `#8A6D33` brass | `#E9CB86` |
| Images | `#A0604E` rose bronze | `#E0A08C` |
| Audio | `#6F7340` olive | `#C5C98A` |
| Documents | `#7A7177` silver | `#B9B0B6` |
| Archives | `#8C5E3C` bronze | `#D2A37E` |
| APKs | `#7E5F78` mauve | `#C9A3C0` |
| Other | `#8E8782` pewter | `#8E8782` |

Because the category colours are fairly close, **colour is never the only cue**: every segment has a label and size in the legend, each category has its own icon, and segments are separated by a 2 dp gap.

The launcher icon is gold, champagne and silver bars on an ink background.

---

## 3. Permissions

| Android version | Permission |
|---|---|
| 11+ (API 30+) | `MANAGE_EXTERNAL_STORAGE` ("All files access") — user enables it in system settings |
| 10 (API 29) | `READ/WRITE_EXTERNAL_STORAGE` + `requestLegacyExternalStorage="true"` |
| 7–9 (API 24–28) | `READ/WRITE_EXTERNAL_STORAGE` (runtime prompt) |
| 13+ | `POST_NOTIFICATIONS` for the compression progress notification |
| All | `FOREGROUND_SERVICE` (+ `FOREGROUND_SERVICE_DATA_SYNC` on 14+) |

First launch shows a short onboarding screen explaining why, then sends the user to the right prompt/settings page.

Known limit: `Android/data` and `Android/obb` are unreadable on Android 11+ even with All files access. They'll be counted in "used" space but shown as "System / app data (not browsable)".

---

## 4. Scanning

1. **Space totals:** `StatFs` on each storage volume → total / free / used.
2. **Walk** the file tree with `java.io.File` (fast, works with All files access and legacy permissions). Runs on `Dispatchers.IO` with live progress (files counted, current folder) and a Cancel button.
3. **Categorise** each file by extension → MIME type → category.
4. **Folder sizes** computed bottom-up during the walk.
5. **Save** results to `last_scan.bin` in app storage; folder sizes are rebuilt from the file list on load. Duplicate hashes are saved too; files whose `path + size + modified time` are unchanged reuse their stored hash, so rescans are faster.

### Duplicates
Cheap-to-expensive filtering so most files are never fully read:
1. Group by exact size (ignore files < ~100 KB to cut noise — configurable).
2. Within each group, hash the first + last 64 KB.
3. Full SHA-256 only for files that still match.

Duplicate screen shows groups (most space freed first) with each copy's folder. The ⋮ menu selects "all but the newest" or "all but the oldest" copy in every group; "Select all" does the same as keep-newest. Deleting is refused if any group has every copy selected. Hashing runs as a second scan phase ("Checking for duplicates…") with real progress, and hashes are saved with the scan so rescans only re-read new or changed files. Minimum size 100 KB (setting comes in M7).

### Old downloads
Files under `Download/` (recursively) with **modified date older than 90 days**.
Note: Android doesn't reliably record "last opened" (most filesystems disable access-time updates), so modified date is the practical signal.

---

## 5. Compression

### Presets

**Video** (H.265/HEVC when the device has a hardware encoder for it, otherwise H.264 — checked at runtime; older Android 7 devices will usually fall back to H.264)

| Preset | Max resolution | Video bitrate | Audio |
|---|---|---|---|
| Light | keep original | ~70% of original | keep |
| Balanced | 1080p | ~50% of original | keep |
| Max | 720p | ~30% of original | keep |

Files already below the target bitrate are skipped and marked "already small".

**Images**

| Preset | Max long edge | Format / quality |
|---|---|---|
| Light | keep original | JPEG q85 |
| Balanced | 3000 px | JPEG q80 |
| Max | 2000 px | JPEG q70 (WebP as an option) |

PNGs with transparency stay PNG / lossless WebP. GIFs are skipped.

Exact numbers are a starting point and will be tuned on real files.

### Estimated savings
- **Video:** `(target video bitrate + audio bitrate) × duration` from `MediaMetadataRetriever` → estimated size vs current size.
- **Images:** bits-per-pixel heuristic for the chosen quality × output pixel count. Refined after the first few images in a batch actually finish.
- Shown per file and as a batch total before you hit Start.

### As built (M5, videos)
- Input: MP4, M4V, MOV, 3GP, MKV, WebM. Output: MP4 with the sound copied untouched.
- H.265 only with a hardware encoder that supports the size; otherwise H.264.
- Bitrate = the preset's share of the original, capped by output resolution (8 Mbps at 1080p for H.264, 40% less for H.265, 50% more above 40 fps), never below 300 kbps.
- Skipped with a reason: unreadable, several audio tracks or subtitles (they would be lost), or already small (under 10% saving; under 20% at the minimum bitrate).
- Every copy is checked before review: readable, same length, same sound. Replacing is refused if the original changed in the meantime.
- Rotation, recording date and GPS are kept. The date is written into the MP4 header by `Mp4Dates`, since Android stamps new files with "now".
- Compare: middle frame (Fit / Zoom) or Play, switching between original and copy at the same moment.

### As built (M4, images)
- Supported input: JPG, PNG, WebP, BMP. HEIC/HEIF and GIF are skipped (HEIC is already compact).
- Opaque images → JPEG (WebP stays WebP). Transparent PNGs stay PNG and are only shrunk by resizing, so they're skipped under Light.
- A file is skipped as "Already small" unless the estimate is at least 10% smaller.
- Start from any file list: select files → **Compress** icon in the selection bar.
- Copies go to a hidden `<volume>/.hephaestus/pending/` folder (with `.nomedia`, excluded from scans), on the same storage as the originals so replacing is a fast rename.
- Review: per-file keep toggle, Keep all / Keep none, tap a file to compare (Fit, or Zoom = same centre crop of both at full resolution). Copies that came out larger start un-kept. **Replace N** asks for confirmation; **Discard all** leaves every original untouched.
- Replacing moves the copy in under a temporary name first, then deletes the original, then renames — the original is only removed once its replacement is in place.
- Stop keeps finished copies for review and drops the rest. A batch waiting for review survives the app being closed (dashboard banner). Only one batch at a time.
- Known limit: Android 7 storage refuses to change a file's modified time, so replaced files show today's date there; EXIF dates (what galleries use) are kept. To check on Android 11+.

### Flow
1. **Select** files (from any list, or a category browser) → choose preset → see estimate → **Start**.
2. **Compress** in a foreground service, one file at a time (video encoding is heavy). Copies are written to a staging folder (`Hephaestus/.pending/`). Progress notification + in-app progress, cancellable.
3. **Metadata:**
   - Images: copy EXIF tags from the original with `ExifInterface` (date, GPS, camera, orientation).
   - Videos: Transformer keeps rotation; creation time and location are re-applied where the container allows.
   - Both: set the copy's file modified time to the original's so galleries keep sort order.
4. **Review:** list of original vs copy with sizes, % saved, and previews (side-by-side image / video player). **Approve all**, or approve/reject per file.
5. **Apply:**
   - Approved → delete original permanently, move copy to the original's folder **with the original's filename** (extension may change, e.g. `.png` → `.jpg`), then tell the media scanner so the gallery updates.
   - Rejected → copy deleted.
   - If the copy turned out **larger** than the original, it's flagged and defaults to reject.
6. Pending reviews are persisted in Room, so if the app is closed mid-review nothing is lost.

---

## 6. Zip archive

- Select files/folders → name the archive → choose location (default: same folder as the first item).
- Already-compressed formats (jpg, mp4, zip, apk…) are stored without re-compression (fast, no wasted CPU); others are deflated.
- Shows resulting size and saving; optional "delete originals" goes through the same approve-then-delete review.

---

## 7. Screens

1. **Onboarding / permission**
2. **Dashboard** — used/free bar, category breakdown, quick cards (largest files, biggest folders, duplicates, old downloads) with sizes, last scan time, **Scan** button
3. **Scan progress** — live counter, cancel
4. **Largest files** — sorted list, filter by type, multi-select → delete / compress / zip
5. **Biggest folders** — sizes, tap to drill in
6. **Duplicates** — grouped, keep-rule helpers, delete
7. **Old downloads** — list, multi-select → delete / zip
8. **Category browser** — e.g. all videos, sortable, multi-select
9. **Compress setup** — selected files, preset picker, estimate
10. **Compression progress**
11. **Review** — original vs copy, approve all / per file
12. **Zip setup**
13. **Settings** — old-download threshold (default 90 days), duplicate minimum size, default preset

All deletes show a confirmation dialog stating "permanent, cannot be undone" and the total size.

---

## 8. Data model (Room)

- `ScanSession` — id, started/finished time, totals per volume
- `FileEntry` — path, name, size, modifiedAt, mimeType, category, parentPath, partialHash?, fullHash?
- `FolderEntry` — path, totalSize, fileCount
- `CompressionJob` — id, preset, createdAt, status
- `CompressionItem` — jobId, originalPath, copyPath, originalSize, copySize, estimatedSize, status (queued / done / failed / approved / rejected / skipped), error?

---

## 9. Milestones

| # | Milestone | Done when |
|---|---|---|
| M1 | Project setup, permissions on API 24–36, full scan, dashboard with used/free + categories, scan saved | Dashboard shows correct totals on the Android 13 phone and an API 24 emulator |
| M2 | Largest files, biggest folders, old downloads, direct delete | Lists match a manual check; delete works and the gallery updates |
| M3 | Duplicate detection | Known duplicate test set is found; rescans reuse hashes |
| M4 | Image compression + estimate + review/approve flow + EXIF preserved | Batch of photos compressed, reviewed, applied; dates/GPS intact in gallery |
| M5 | Video compression (HEVC/H.264 fallback) in foreground service | Batch of videos compressed with progress; metadata and rotation correct |
| M6 | Zip archive | Zip opens on PC; optional delete-after flow works |
| M7 | Polish — settings, empty/error states, performance on large storage (100k+ files) | Full scan of the phone in reasonable time without UI jank |

---

## 10. Risks & open points

- **Video on old devices:** Android 7 hardware encoders vary in quality and HEVC support; H.264 fallback covers it, but results will differ per device.
- **Video metadata:** some containers/encoders drop GPS or creation time; we re-apply what we can and verify in M5.
- **Battery/heat:** long video batches are heavy — one file at a time in a foreground service, with cancel.
- **Permanent delete:** no undo by design. Mitigated by the copy-first review flow and confirmation dialogs.
- **Estimates** are approximations, especially for images; the review screen shows real numbers.
- **Audio / documents compression** is out of scope for now (documents barely shrink; zip covers them). Audio re-encoding could be added later as another preset type.
