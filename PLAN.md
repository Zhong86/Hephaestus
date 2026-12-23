# Askos — Plan

A personal Android app that scans the whole device storage, summarises what's using space, and compresses media to free it up. Fully offline, single user, sideloaded (not on the Play Store).

Status: **M1 and M2 built** (scan, dashboard, saved scan, largest files, biggest folders, old downloads, direct delete). In-app light/dark theme switch added. Tested on an Android 7 emulator (light and dark); not yet tested on Android 11+. Duplicates (M3) and compression (M4+) are next.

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
| Persistence | Scan cache: a compact binary file (`ScanStore`), no database needed. Room comes in with compression jobs (M4) |
| Navigation | A small back stack in `MainViewModel` (no navigation library) |
| Video | AndroidX Media3 **Transformer** (uses the phone's hardware encoders, no FFmpeg) |
| Images | `BitmapFactory` / `Bitmap.compress` + AndroidX `ExifInterface` |
| Zip | `java.util.zip` |
| Long jobs | Foreground service with progress notification |
| Hashing | `MessageDigest` (SHA-256) |

No network permission in the manifest.

### Colour theme

Built from four base colours: **cream/ivory `#EFE3C6`**, **pearl white `#E9E6E1`**, **antique gold `#A8894A`**, **charcoal brown `#3A322D`**. A few shades are derived from them where the originals don't meet contrast on their own. Light and dark schemes. A theme button in the dashboard's top bar picks **Follow system / Light / Dark** (saved; default Follow system), and the status/navigation bar icons switch with it. Material You dynamic colour is **off** so the theme always applies. All colours live in a Material 3 `ColorScheme` (no raw hex in components).

Contrast rule: text ≥ 4.5:1, icons/chart segments/UI outlines ≥ 3:1 (WCAG AA). Ratios below were measured.

**Key constraint:** antique gold `#A8894A` is only **2.6:1** on cream/pearl, so in light mode it can't be used for text or thin icons. Light mode uses a deepened gold `#7A6230` for anything readable; the original gold is used as a fill (with dark text on it) and as the dark-mode accent.

**Light scheme**

| Role | Colour | Used for | Contrast |
|---|---|---|---|
| background | pearl `#E9E6E1` | screen background | — |
| surface / surfaceContainer | cream `#EFE3C6` | cards, sheets, storage bar track | — |
| onBackground / onSurface | charcoal `#3A322D` | main text, icons | 10.1:1 on pearl, 9.8:1 on cream |
| onSurfaceVariant | `#6B6058` (derived) | secondary text (sizes, dates) | 4.9:1 |
| primary | deep gold `#7A6230` (derived) | buttons, selected state, links | 4.7:1 on pearl |
| onPrimary | `#FFFFFF` | text on buttons | 5.8:1 |
| primaryContainer | antique gold `#A8894A` | highlighted chips, "space saved" badge, progress fill | — |
| onPrimaryContainer | `#1E1916` (derived) | text on gold fills | 5.3:1 |
| error | `#B3261E` | delete buttons, warnings | 5.3:1 |

**Dark scheme**

| Role | Colour | Used for | Contrast |
|---|---|---|---|
| background | `#231E1B` (deepened charcoal) | screen background | — |
| surface / surfaceContainer | charcoal `#3A322D` | cards, sheets | — |
| onBackground / onSurface | cream `#EFE3C6` | main text | 12.9:1 on bg, 9.8:1 on cards |
| onSurfaceVariant | `#B5ABA0` (derived) | secondary text | 7.3:1 |
| primary | light gold `#C9A96A` (derived) | buttons, selected state | 7.4:1 on bg, 5.6:1 on cards |
| onPrimary | `#2B2420` | text on buttons | 6.8:1 |
| primaryContainer | antique gold `#A8894A` | chips, badges, progress fill | 5.0:1 on bg |
| onPrimaryContainer | `#1E1916` | text on gold fills | 5.3:1 |
| error | `#FFB4AB` | delete, warnings | 9.7:1 |

**Category colours** (storage breakdown bar, file-type icons). A warm, earthy family drawn from the base palette. Each mode has its own variant so every colour stays ≥ 3:1 against that mode's background.

| Category | Light | Dark |
|---|---|---|
| Videos | `#8C7038` gold | `#C9A96A` |
| Images | `#B5603A` terracotta | `#D98A66` |
| Audio | `#7D7A3A` olive | `#B3AF6A` |
| Documents | `#6B6058` taupe | `#A8998C` |
| Archives | `#8A5A44` clay | `#C4977E` |
| APKs | `#7A4E5A` mulberry | `#C08A9A` |
| Other | `#857F77` stone | `#8E8880` |
| Free space | cream track (light) / charcoal track (dark) | |

Because the category colours are all warm and fairly close, **colour is never the only cue**: every segment has a label and size in the legend, each category has its own icon, and segments are separated by a 2 dp gap in the background colour.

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
5. **Save** results to `last_scan.bin` in app storage; folder sizes are rebuilt from the file list on load. (M3: files whose `path + size + modified time` are unchanged will reuse their stored hash, so rescans are faster.)

### Duplicates
Cheap-to-expensive filtering so most files are never fully read:
1. Group by exact size (ignore files < ~100 KB to cut noise — configurable).
2. Within each group, hash the first + last 64 KB.
3. Full SHA-256 only for files that still match.

Duplicate screen shows groups; "keep newest / keep oldest / pick manually" then delete the rest.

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
| Balanced | 1080p | ~50% of original | AAC 128 kbps |
| Max | 720p | ~30% of original | AAC 96 kbps |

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

### Flow
1. **Select** files (from any list, or a category browser) → choose preset → see estimate → **Start**.
2. **Compress** in a foreground service, one file at a time (video encoding is heavy). Copies are written to a staging folder (`Askos/.pending/`). Progress notification + in-app progress, cancellable.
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
