# Sortr: the final plan

Written 24 November 2026, after commit `7d6637dd` ("Browse before sorting, tap to open everywhere,
hidden GF mode"). This file lists **everything** left to do on Sortr, in the order I suggest doing it.

---

## The short version

Sortr already does its main job: swipe to sort, Trash, private vault, faces and people, similar
and blurry photos, duplicates, screenshots, WhatsApp, categories, text search, albums, Arabic,
widget, daily goal, browse-first pages and hidden GF mode.

What's left falls into five groups:

1. **Protect what you already have.** The app's signing key exists only on this PC's C: drive. If
   it's lost, the next update won't install and you'd lose the vault. Fixing that comes first,
   together with crash safety, automatic backups and a full test on your real phone.
2. **New features.** Phone's Trash (30-day undo), favorites, Quick clean, your own swipe setups,
   shrinking big videos, videos in the vault, Places, and an app lock.
3. **Smarter detection.** A blur check that isn't fooled by plain photos, similar photos found
   by what's in them, best-shot picking, better face grouping, and checking videos too.
4. **Fixing the README's known limitations.** Every one of them is mapped to a fix below, or
   marked as impossible with the reason.
5. **Quality and release.** Automated tests, accessibility, an Arabic review, upgrades for
   Android 16, then version 1.0.

That's **11 phases (6 to 16)** and about 55 items. Every phase works the same way as before: I
build it, test it on the emulator, update the README, commit and push. Then I **stop**, tell you
how to test it on your phone, and wait for your go-ahead.

---

## Decisions I need from you

You don't need to answer these now. Each one says which phase it's needed by. If you don't
answer, I'll go with my recommendation.

| # | Question | Choices | My recommendation | Needed by |
|---|---|---|---|---|
| 1 | **Signing key.** Keep the app's current key, or switch to a brand-new one? | **Keep it and back it up:** nothing changes on your phone. **New key:** you'd export your vault and progress, uninstall, reinstall and import, once. | **Keep it and back it up**, unless you plan to put Sortr on the Play Store (Google refuses this kind of key). | Phase 6 |
| 2 | **Play Store?** Will Sortr ever be published for other people? | Yes / No / Maybe later | Decide by Phase 16. It changes answer 1 and adds the work in 16.3. | Phase 16 |
| 3 | **Emptying Sortr's Trash.** What should "Empty Trash" do? | **Phone's Trash:** photos can be recovered for 30 days, but space is only freed after 30 days. **Permanent:** space freed now, no way back. **Ask each time.** | **Phone's Trash by default**, plus a separate "Delete permanently" button when you need the space now. | Phase 7 |
| 4 | **Restoring from Trash.** Should a restored photo count as Kept or come back to be sorted again? | Kept / Unsorted | **Kept.** You rescued it, so you clearly want it. | Phase 7 |
| 5 | **Strong vault.** Should the PIN become part of the vault's encryption key? | Yes / No | **Yes**, with a one-time recovery code you write down. If you forget both the PIN and the code, the vault can't be opened (your backups still can). | Phase 10 |
| 6 | **Encrypt the whole app database** (sorting history, text read from photos)? | Yes / No | **No.** Android already encrypts app storage while the phone is locked. Encrypting again adds about 4 MB and slows searching, for little gain. | Phase 10 |
| 7 | **Places.** OK for Sortr to ask Android's "photo location" permission? | Yes / No | **Yes.** Locations stay on the phone and are never sent anywhere (Sortr has no internet access). | Phase 11 |
| 8 | **App lock.** Offer a fingerprint/PIN lock for the whole app? | Yes / No | **Yes, off by default**, switched on in Settings. | Phase 12 |
| 9 | **Arabic text search.** Add a second, slower text reader that understands Arabic? | Yes / No | **No**, unless you often search for Arabic text in screenshots. It makes the app about 15 MB bigger and reading takes seconds per photo. | Phase 13 |
| 10 | **GF mode.** When I build "your own swipe setups", should GF mode stay hidden and behave exactly as now? | Yes / Make it a normal setup | **Yes, keep it hidden and identical.** | Phase 8 |

---

## Rules every phase follows

These are your original rules, and they stay in force for everything below:

- Everything runs 100% offline on the phone. No cloud, no outside AI services, no analytics, no
  network calls. **No INTERNET permission**; the existing offline check fails the build if a
  library tries to add it.
- No user photo is deleted or changed without Android's own confirmation dialog. The one
  approved exception stays: hidden WhatsApp files, which Android's dialog can't handle, get
  Sortr's own confirmation.
- Vault files are only ever decrypted into memory, never onto storage.
- Every piece of text goes in `strings.xml`, in **English and Arabic**, and works right-to-left.
- No made-up download links. When something has to be downloaded (a model or a data file), I
  name its official source and check it at that time.
- At the end of each phase I stop, tell you how to test it on your phone, and wait for your go.

Each item is done when it is built, unit-tested where it can be, checked on the emulator,
lint-clean and described in the README. It is then committed and pushed to GitHub (`origin`,
branch `main`).

**Size:** **S** = small (one sitting) · **M** = medium (a full session) · **L** = large (several
sessions). These describe how much work an item is, not a promise of dates.

---

## Overview

| Phase | Name | What it's about | Size |
|---|---|---|---|
| 6 | Protect what you have | Back up the signing key, version numbers, crash safety, automatic backups, real-phone test, speed with big libraries | M–L |
| 7 | Safer deleting and small fixes | Phone's Trash, favorites, restore fixes, partial access, empty folders, vault lock fix | M–L |
| 8 | Faster sorting | Quick clean, your own swipe setups (GF mode rebuilt on top) | L |
| 9 | Videos | A better video player, shrinking big videos, similar videos, faces in videos | L |
| 10 | Vault 2.0 | New vault file format, videos in the vault, strong vault, encrypted vault details, safer backups | L |
| 11 | Places | Where photos were taken, offline place names, Places page, share without location | L |
| 12 | App lock | Lock the whole app, hide it from recent apps | M |
| 13 | Smarter detection | Better blur check, similar by content, best shot, better faces, "more like this" | L |
| 14 | Quality | Database upgrade tests, screen tests, accessibility, Arabic review, app size, battery | L |
| 15 | Upgrades | Build tools, libraries, Android 16, speed profile | M–L |
| 16 | Version 1.0 | Final docs, 1.0 release, optional publishing, plus a Windows version | M (+ L–XL for Windows) |

Why this order: protecting your data comes first, because a lost key or a crash can cost you the
vault. Phase 7 makes deleting reversible before the bigger features add more ways to delete.
Videos (9) come before Vault 2.0 (10) because the vault's video playback reuses the new player.
Detection (13) comes late because it needs a model file and lots of tuning on real photos. Tests
and upgrades (14, 15) come last so they cover the finished app.

---

## Phase 6: Protect what you have

### 6.0 Rapid mode: S · ✅ done

- **What:** Settings → Sorting → **Rapid mode**, also switched with the ⚡ button at the top of
  every sorting session. The card doesn't move or fly away; a short flick sorts it and the next
  photo appears instantly, with a small coloured badge ("Keep", "Delete"…) flashing what you did.
- **How:** a `rapidMode` setting; the swipe card skips its fly-out animation and cross-fade,
  commits on release after a 40 dp flick in the main direction, preloads 5 photos ahead.
  Buttons, Undo, the vault and GF mode (including "Where to…") all work the same.
- **Test on your phone:** open any session, tap ⚡, flick fast in all four directions. Undo a
  few. Turn it off again from Settings.

### 6.1 Back up the app's signing key: S · ⏭ skipped for now (you're the only user)

A copy of the key already sits at `E:\android-toolchain\keys\sortr-release.keystore` (checked: same
certificate as the build on your phone). Builds still sign with the original on C:.

- **What:** Make a safe copy of the key that signs Sortr, and build releases from that copy.
- **Why:** Android only installs an update if it's signed with the same key as the app already
  on your phone. Right now that key is a single file on this PC
  (`C:\Users\LOQ\.android\debug.keystore`). If this PC breaks or Windows is reinstalled, the key
  is gone. Then the next Sortr can't install over the old one; you'd have to uninstall, and
  **uninstalling deletes the vault and all sorting history**.
- **How (technical):**
  - Copy the keystore to `E:\android-toolchain\keys\sortr-release.keystore`, and ask you to keep
    a second copy off this PC (USB stick, or your own cloud drive by hand).
  - Add a `release` signing config that reads the path and passwords from `local.properties`,
    which never goes to GitHub.
  - If you chose a **new key** (decision 1): generate one with `keytool` (RSA 4096, 30-year
    validity) and give you the move-over steps in the phone test below.
  - Never commit the key itself.
- **Watch out:** this kind of key ("Android Debug") is refused by the Play Store. That only
  matters if decision 2 is yes.
- **Done when:** `apksigner verify --print-certs` on the new APK shows the same certificate
  fingerprint as the build on your phone, and the backup copies exist.
- **Test on your phone:**
  1. Install the new `app-arm64-v8a-release.apk` over the current Sortr. Don't uninstall first.
  2. It should install as an update. Open Sortr: your vault, people and progress are all still there.
  3. *Only if you chose a new key:* first use Settings → Export vault backup, and Settings →
     Sorting progress → Save. Then uninstall Sortr, install the new APK, and import both files.
     People names come back once 6.4 is done, so with a new key we do 6.4 before 6.1.

### 6.2 Proper version numbers: S · ✅ done

- **What:** Every build I send you gets a higher version number, shown in Settings → About.
- **Why:** So you (and I) always know which build is on your phone. Android also refuses to
  install an older build over a newer one, which prevents accidents.
- **How:** `versionCode` goes up by one on every build sent to the phone. `versionName` follows
  `0.9.x` until the 1.0 release. A Gradle property sets it, so I can't forget.
- **Done when:** Settings → About shows e.g. "0.9.1 (12)".
- **Test on your phone:** Open Settings → About and check the number matches the one I give you.

### 6.3 Crash safety and a local problem report: M · ✅ done

- **What:** When something goes wrong, Sortr shows a clear message instead of closing. If it
  does crash, it writes a short report **on the phone**. Settings → About → **Problem report**
  lets you share that report with me yourself. Nothing is ever sent automatically.
- **Why:** You're the only user, so I can't see problems unless you tell me. A report shows
  exactly where it failed.
- **How (technical):**
  - A default uncaught-exception handler writes the stack trace, app version, Android version
    and phone model to `filesDir/crash/` (5 most recent kept). No file names or photo
    contents are included.
  - Every background worker (sync, analysis, faces, text, moves, widget) gets error handling
    with retry and backoff, so one bad photo can't stop a whole scan.
  - ViewModels expose error states, shown as snackbars with a "Try again" action.
  - Debug builds get StrictMode, to catch slow disk access on the main thread.
- **Done when:** a forced test crash produces a report that can be shared from About, and a
  corrupt test image no longer stops the analysis.
- **Test on your phone:** Settings → About → Problem report should say "No problems recorded".
  If Sortr ever closes by itself, open that screen and share the report with me.

### 6.4 Automatic backup of your progress: M · ✅ done

- **What:** Sortr saves your sorting progress **and your people's names** to a folder you pick
  (for example Documents, or a USB-OTG stick) once a week. It also reminds you monthly to
  export a vault backup.
- **Why:** Uninstalling Sortr or changing phones deletes the app's data; Android does that and
  Sortr can't stop it. With a weekly copy, you'd lose at most a week.
- **How (technical):**
  - The user picks a folder (`ACTION_OPEN_DOCUMENT_TREE`) and the permission is persisted.
  - A weekly WorkManager job (requires charging) keeps the 4 most recent files.
  - The progress file format goes to v2 and adds people: name, member photos (matched by
    album, file name and size, like now), "Not them" lists, and settings like the daily goal.
  - After restoring, the face scan re-links names to the new groups. v1 files still import.
- **Watch out:** the vault itself isn't in this file. It stays in its own encrypted backup,
  which needs your backup password, so it can't be automatic. That's why there's a reminder.
- **Done when:** a fresh install plus restore brings back decisions and people names on the
  emulator.
- **Test on your phone:**
  1. Settings → Backups → Automatic backup → pick a folder.
  2. Tap **Back up now**. In the Files app, the folder now has a `sortr-progress-….json` file.

### 6.5 Full test on your real phone (Galaxy A35): M (mostly your time) · 📝 `TESTING.md` written; your run comes with the final build

- **What:** A checklist that walks through every feature on your phone, with your real photos.
- **Why:** I can only test on the emulator. Your phone has Samsung's changes, many more photos,
  real WhatsApp folders, and battery saving that the emulator doesn't have.
- **How:**
  - I write `TESTING.md`: about 60 short checks grouped by screen, each "do this → you should
    see that". You go through it and tell me what's wrong (screenshots help a lot).
  - I fix everything in one batch.
  - Samsung-specific points to check: Samsung Gallery's own Recycle bin, Secure Folder, One UI
    battery saving delaying the reminder and widget, motion photos, and "Camera" vs "DCIM"
    folders.
- **Done when:** every check on the list passes on your phone.
- **Test on your phone:** follow `TESTING.md`. Also tell me your Android version (Settings → About
  phone → Software information).

### 6.6 Speed with a big library: M–L · ✅ done

- **What:** Make sure Sortr stays fast with 20,000 to 50,000+ photos.
- **Why:** The emulator has a few hundred photos; real phones often have tens of thousands.
  Slow screens are a bug too.
- **How (technical):**
  - A script in `build/devtools` generates thousands of JPEGs and videos with varied dates,
    sizes, EXIF and folders, and pushes them to the emulator.
  - Measure: first sync time, analysis rate, face scan time, Home open time, browse-grid
    smoothness (`gfxinfo` / JankStats), memory (`dumpsys meminfo`), and slow queries
    (`EXPLAIN QUERY PLAN` on the browse/filter queries, adding indexes where needed).
  - Fix the slow spots. This includes the hidden WhatsApp sync and the first decode of face
    pictures: pre-build the face cache in the background while charging.
- **Targets:** Home opens in under 1 second once synced; browse grids scroll without stutter;
  a full scan of 30,000 photos finishes overnight on charge.
- **Done when:** the targets are met on the emulator with 30,000 photos.
- **Test on your phone:** leave Sortr's scan running overnight on charge, then scroll Albums,
  Blurry and People quickly. Tell me anything that feels slow.

> **Stop after Phase 6.** You test, then say go.

---

## Phase 7: Safer deleting and small fixes

### 7.1 Use the phone's Trash: M

- **What:** Emptying Sortr's Trash moves photos to **Android's own Trash**, where they can be
  recovered for 30 days, instead of deleting them on the spot (per decision 3). A separate
  **Delete permanently** button frees the space right away. A new **Recently deleted** page
  in Sortr lists what's in the phone's Trash and lets you restore it.
- **Why:** Right now, emptying Sortr's Trash is final. A 30-day safety net makes mistakes cheap.
- **How (technical):**
  - Use `MediaStore.createTrashRequest(resolver, uris, true)`; Android sets a 30-day expiry
    itself.
  - List trashed items with the query argument `QUERY_ARG_MATCH_TRASHED`, and restore them
    with `createTrashRequest(…, false)`.
  - "Delete permanently" keeps the current `createDeleteRequest`. Both go through Android's
    confirmation dialog.
  - Hidden WhatsApp files can't use Android's Trash, so they keep the current flow and its
    clear warning.
  - The "Freed" dialog says "Will be freed in 30 days" for the phone's Trash.
- **Watch out:** Samsung Gallery has its own Recycle bin and may or may not show these photos.
  We check that on your phone. Either way, Sortr's Recently deleted page works.
- **Done when:** both buttons work on the emulator, and restore puts photos back in their albums.
- **Test on your phone:**
  1. Put 3 photos in Sortr's Trash and tap **Empty Trash**. Android asks; allow it.
  2. Open **Recently deleted** in Sortr: the 3 photos are there. Restore one; it's back in
     its album.
  3. Open Samsung Gallery → Recycle bin and tell me if the photos show there too.

### 7.2 Favorites: S–M

- **What:** A heart button in the photo viewer and the selection toolbar, a **Favorites** browse
  page, and a "Favorites" filter. Favorites are saved in Android itself, so other gallery apps
  can see them too.
- **Why:** You can mark the best photos while you sort, and find them in one place later.
- **How (technical):**
  - `MediaStore.createFavoriteRequest(resolver, uris, true/false)` shows Android's
    confirmation.
  - Read the `IS_FAVORITE` column during sync, then add a favorites filter, a browse page
    and a Home tile.
  - Swipe setups (8.2) can use "Favorite" as an action.
- **Done when:** favoriting in Sortr shows up after a resync, and also in Google Photos/Files.
- **Test on your phone:** heart 2 photos in Sortr, then open Favorites. Check whether Samsung
  Gallery shows them as favorites too, and tell me.

### 7.3 Restored photos count as kept: S

- **What:** Restoring a photo from the Trash marks it **Kept** (per decision 4), instead of
  sending it back to be sorted again.
- **Why:** The README lists this as a limitation; it makes you sort the same photo twice.
- **How:** On restore, write a KEEP decision and add it to the action log so it shows in Recent
  and can be undone there.
- **Done when:** restored photos don't come back in the next session.
- **Test on your phone:** trash a photo, restore it, start a session: it doesn't appear again.

### 7.4 Partial photo access keeps your reviews: S–M

- **What:** With "Allow limited access" (Android 14+), Sortr no longer forgets decisions on
  photos you later deselect.
- **Why:** Right now, deselecting a photo in Android's access list makes Sortr forget you had
  reviewed it. Selecting it again means sorting it again.
- **How (technical):**
  - When a photo disappears **and** access is partial, mark it "not visible" instead of
    deleting its row. Re-link it when it comes back (same MediaStore id, or the same
    album + name + size).
  - Rows not seen for 90 days are cleaned up.
- **Done when:** on the emulator with limited access, deselect and reselect a sorted photo; its
  decision is still there.
- **Test on your phone:** only needed if you use limited access. Otherwise skip.

### 7.5 Tidy empty folders: M

- **What:** After merging or renaming albums, or moving everything out of a folder, Sortr offers
  **"Remove N empty folders"**.
- **Why:** Android doesn't delete folders when they're emptied, so they pile up (gallery apps
  hide them, but file managers show them).
- **How (technical):**
  - You grant folder access to `Pictures` and `DCIM` once (`ACTION_OPEN_DOCUMENT_TREE`).
  - Sortr tracks which folders it emptied, and deletes only those, with `DocumentFile`, and
    only if they're truly empty.
  - A folder containing only a `.nomedia` file or anything else is left alone.
  - Sortr asks you before removing anything.
- **Watch out:** Android doesn't allow access to the top level of storage or to `Download`'s
  root, so folders there stay.
- **Done when:** merging two albums on the emulator leaves no empty folder behind after confirming.
- **Test on your phone:** merge two small albums, accept "Remove empty folders", then check in
  My Files that the old folder is gone.

### 7.6 Vault stays unlocked while picking a backup file: S

- **What:** Opening the file picker for a vault backup no longer locks the vault and asks for the
  PIN again.
- **Why:** Small annoyance listed in the README.
- **How:** Set a short "expected leave" flag when Sortr itself starts the picker; the lock skips
  that one trip if you're back within 2 minutes. Leaving for anything else still locks at once.
- **Done when:** export → pick folder → back in the vault without a PIN prompt.
- **Test on your phone:** export a vault backup; you shouldn't be asked for the PIN a second time.

> **Stop after Phase 7.**

---

## Phase 8: Faster sorting

### 8.1 Quick clean: M–L · ✅ done

- **What:** One tap on Home → **Quick clean** starts a session with the photos most worth
  deleting, from every source at once, best first:
  - extra copies of exact duplicates
  - the worst blurry photos
  - screenshots older than 30 days
  - the biggest videos
  - the weaker shots in similar groups
  - WhatsApp media you've already seen

  Each card shows a small reason chip ("Blurry", "Copy of …", "Old screenshot", "1.2 GB
  video"). The Home tile says roughly how much space you'd free.
- **Why:** The fastest way to free lots of space without going page by page.
- **How (technical):**
  - A new `SessionFilter.QuickClean` merges candidate queries with a score: bytes saved ×
    confidence.
  - Each candidate carries a `reason`, shown on the SwipeCard.
  - Limit the session to 200 cards, and skip anything already decided.
  - It works with any swipe setup, including GF mode.
- **Done when:** the session mixes all sources with correct reasons, and Home shows the estimate.
- **Test on your phone:** Home → Quick clean. Swipe 20 cards, then check the Trash and that the
  reasons make sense.

### 8.2 Your own swipe setups: L · ✅ done (setups are stored in the app's settings file rather than Room: they're tiny, and no database upgrade was needed)

- **What:** In Settings → **Swipe setups** you can make your own sets of swipes. For each of the
  four directions, pick an action:
  - Keep, Trash, Vault, Skip
  - Favorite
  - Move to a chosen album
  - Ask where (the album picker)

  Give the setup a name and a colour. In any session, the top-bar button switches between your
  setups. Example: "Work: right → Receipts, left → Trash, up → Documents, down → Skip".
- **Why:** GF mode proved the idea. This makes it general, so any sorting job can have its own
  swipes.
- **How (technical):**
  - Generalize `SwipeMode` into a `SwipeSetup` data model with four `SwipeChoice`s, each with
    an action, an optional target album, a label and a colour.
  - Store setups in Room (DB v10, auto-migration).
  - Reuse the pending-moves machinery from GF mode: moves wait, then go in one batch with one
    Android confirmation.
  - The editor screen uses the design components. Built-in Normal setup can't be deleted.
  - Up to 8 setups.
- **GF mode (decision 10):** becomes a built-in hidden setup with exactly today's behaviour.
  It's still unlocked by 7 taps on the version row, and still shows the heart button.
- **Watch out:** existing pending GF moves must survive the DB upgrade. The migration test in
  14.1 covers it.
- **Done when:** a custom setup moves photos into its albums in one batch, Undo works, and GF
  mode behaves exactly as before.
- **Test on your phone:**
  1. Settings → Swipe setups → New. Set right → "Test A", left → Trash, up → Favorite, down → Skip.
  2. In any session, switch to it with the top-bar button and swipe 5 photos right.
  3. Tap **Move now** and allow Android's dialog: the 5 photos are in album "Test A".
  4. Check GF mode still works exactly as before.

> **Stop after Phase 8.**

---

## Phase 9: Videos

### 9.1 A better video player: M · ✅ done

- **What:** Videos play with a proper player: a seek bar you can drag, play/pause, mute, and a
  smoother start.
- **Why:** The current player is Android's basic one, with limited controls. The vault's video
  playback (10.2) also needs the new player.
- **How (technical):**
  - Replace `VideoView` in `FullScreenViewer` with Media3 ExoPlayer and its UI. Only the
    local-playback modules are added; no network data sources.
  - Confirm the offline check still passes (no INTERNET permission in the merged manifest).
- **Done when:** seeking, pausing and swiping between videos in the viewer work smoothly.
- **Test on your phone:** open a long video from Videos, drag the seek bar, pause, swipe to the
  next one.

### 9.2 Shrink big videos: L · ✅ done (location isn't copied: Android only lets apps write it inside the file itself)

- **What:** On the Videos and Large files pages, select videos → **Shrink**. Pick a quality
  (e.g. "1080p, good" or "720p, smaller"). Sortr shows the estimated saving, makes a smaller
  copy in the same album, lets you check it plays, then asks Android to move the originals to
  the phone's Trash.
- **Why:** Phone videos are usually the biggest space users. Shrinking a 4K video to 1080p
  often saves 60–80% with little visible difference.
- **How (technical):**
  - Encode with Media3 Transformer, on the phone's hardware encoder: HEVC when available,
    otherwise H.264, with the target resolution and bitrate.
  - Output goes to a temp file in the app's cache, then into a pending MediaStore entry in the
    original's folder, then the temp file is removed.
  - Copy the date taken and location where Android allows.
  - Long jobs run in a foreground service with a progress notification: type `mediaProcessing`
    on Android 15+, `dataSync` on older versions. Each job can be cancelled.
  - Originals go to the phone's Trash (7.1) through Android's dialog, so you have 30 days to
    change your mind.
- **Watch out:**
  - Hardware encoders differ between phones.
  - HDR videos need tone-mapping or should be skipped (first version: skip them, with a
    message).
  - Encoding is heavy, so on battery Sortr warns you first.
  - Android may give the copy today's "date added", so some gallery apps could list it as new.
- **Done when:** a 4K test video shrinks, plays correctly, keeps its date in Sortr, and the
  original goes to the phone's Trash.
- **Test on your phone:**
  1. Videos → pick one big video → Shrink → 1080p.
  2. Wait for the notification to finish. Play the new copy; it should look fine.
  3. Allow the dialog to trash the original. Check the space saved in the message.

### 9.3 Similar videos and faces in videos: M · ✅ done

- **What:** Videos join **Similar** (near-identical clips, like the same moment filmed twice) and
  **People** (faces found in videos).
- **Why:** The README lists "videos aren't checked for similarity or faces".
- **How (technical):**
  - Take 3 frames per video (at 10%, 50% and 90%) with `MediaMetadataRetriever`.
  - Similarity: the dHash of each frame, plus duration within 10%. Two videos are similar
    when their frames match.
  - Faces: run the existing face pipeline on the frames, at most one face per person per video.
  - Runs in the existing background analysis, on charge.
- **Done when:** two copies of the same clip group together, and a person's page shows their
  videos.
- **Test on your phone:** after an overnight scan, open Similar and a person's page; videos
  appear with a play icon.

> **Stop after Phase 9.**

---

## Phase 10: Vault 2.0

All of these change how the vault stores things, so they're built and tested together, with one
careful migration of your existing vault.

### 10.1 New vault file format (works in pieces): L

- **What:** The vault stores each file in small encrypted pieces instead of one block. You won't
  see a difference, except that big files open faster and use less memory.
- **Why:** Needed for videos (10.2). A video can't be decrypted into memory all at once, but it
  can be decrypted piece by piece while playing, still only in memory.
- **How (technical):**
  - Format v2:
    - The header holds the magic `SORTRV2`, the version, the chunk size (64 KB), the wrapped
      per-file key and a nonce prefix.
    - Each chunk is AES-GCM with nonce = prefix ‖ index, and AAD = header hash ‖ index ‖
      is-last flag, so reordering or truncation is detected. This is the same idea as the
      backup format.
  - Random-access reads decrypt only the needed chunks.
  - A background migration converts v1 files one by one: decrypt into memory, write v2,
    verify SHA-256, replace atomically (write, fsync, rename). Never more than one file at a
    time.
  - v1 stays readable as a fallback.
- **Watch out:** this is the riskiest step in the plan, because it touches existing vault files.
  It gets the most tests:
  - round trips with random sizes, including 0 bytes, 1 byte and exact chunk multiples
  - tampering, truncation and reordering
  - a migration interrupted halfway (power cut) that resumes correctly
- **Done when:** all tests pass and a migrated vault on the emulator opens every photo with the
  same hash as before.
- **Test on your phone:** **export a vault backup first** (Settings → Export vault backup).
  Then install, open the vault and open several photos. They all look right.

### 10.2 Videos in the vault: L

- **What:** Swiping up on a video puts it in the vault, and it plays from there. Sharing videos
  into the vault from other apps works too.
- **Why:** The most-asked gap: right now the vault refuses videos.
- **How (technical):**
  - Encrypt in chunks (10.1) as a stream, so a 2 GB video never sits in memory.
  - The thumbnail is a frame from the video, encrypted.
  - Playback goes through a custom Media3 `DataSource` that decrypts the requested chunks
    into memory buffers, and nothing else.
  - Verification before removing the original hashes chunk by chunk.
  - Backups stream videos in and out.
  - The vault screen shows the video length and supports the player from 9.1.
- **Watch out:** encrypting a big video takes time, so a progress indicator appears. Restoring
  writes it back to its album like photos.
- **Done when:** a 1 GB test video goes in, plays with seeking, restores, and is byte-identical.
- **Test on your phone:**
  1. Swipe up on a video and allow Android's removal dialog.
  2. Open it in the vault: it plays, and seeking works.
  3. Restore it: it's back in its album and plays.

### 10.3 Strong vault (the PIN is part of the key): L

- **What:** With this on (decision 5), the vault can only be opened with your PIN, fingerprint or
  recovery code. A copy of the phone's storage alone isn't enough. Swiping up still works
  **without** asking for the PIN.
- **Why:** The README says the PIN guards the vault screens but isn't part of the encryption.
  This closes that gap.
- **How (technical):**
  - A public/private key pair (hybrid encryption, like email encryption):
    - new per-file keys are wrapped with the **public** key, so encrypting needs no PIN;
    - the **private** key is needed to open anything.
  - The private key is stored three ways:
    - wrapped by a key derived from the PIN (PBKDF2, 600k iterations) **combined with** a
      Keystore-bound key, so a short PIN can't be brute-forced off the phone;
    - wrapped by a biometric-bound Keystore key, for the fingerprint;
    - wrapped by a 24-character **recovery code** shown once.
  - Changing the PIN re-wraps the private key only.
  - Turning it on re-wraps every existing per-file key (fast, no re-encryption of photos).
- **Watch out:** if you forget the PIN **and** lose the recovery code, the vault is gone. That's
  the price of real protection. Exported backups still open with their own password.
- **Done when:** with strong vault on, files can't be decrypted using the Keystore key alone
  (unit-tested), and the PIN, fingerprint and recovery code each unlock it.
- **Test on your phone:**
  1. Settings → Vault → Strong vault → On. Write down the recovery code shown.
  2. Swipe up on a photo: no PIN asked. Open the vault: PIN or fingerprint asked, and the photo
     opens.
  3. Change the PIN: the vault still opens with the new PIN.

### 10.4 Vault names and dates encrypted: M

- **What:** File names, dates, album names and sizes of vault items are stored encrypted too.
- **Why:** The README says only the photos themselves and thumbnails are encrypted; the details
  aren't.
- **How (technical):**
  - Vault rows keep only an id, an opaque file name and an encrypted metadata blob (AES-GCM
    under the vault key).
  - Sorting and showing details happen in memory after unlock.
  - A migration encrypts existing rows.
- **Done when:** the vault table in the database contains no readable names or dates.
- **Test on your phone:** the vault looks and sorts exactly as before.

### 10.5 Lock the progress file with a password: S

- **What:** When saving your sorting progress (or the automatic backup from 6.4), you can choose
  **"Lock with a password"**.
- **Why:** The README warns the progress file is plain text with file names.
- **How:** Reuse the backup format: a `SORTRPRG` header, PBKDF2 and AES-GCM chunks. Plain v1/v2
  files still import.
- **Done when:** a locked file opens only with its password, and a wrong password gets a clear
  message.
- **Test on your phone:** Save progress with a password, then restore it and enter the password.

### 10.6 Backups remember albums: S–M

- **What:** Importing a vault backup puts each photo back in its **original album** when you
  restore it, instead of `Pictures/Sortr`.
- **Why:** A README limitation.
- **How:** Backup format v2 stores each item's original folder (encrypted, inside the backup).
  The importer saves it with the vault item. Old backups still import to `Pictures/Sortr`.
- **Done when:** export → wipe vault → import → restore puts photos in their original albums.
- **Test on your phone:** export a backup, import it into a test vault on the emulator first. On
  the phone, just check a new backup imports fine.

### 10.7 (Optional) Encrypt the whole app database: M

- **What:** Encrypt Sortr's entire database: history, the text read from photos, face data.
- **Recommendation:** **don't** (decision 6). Android already encrypts each app's storage while
  the phone is locked. This would add about 4 MB and slow down search.
- **How, if chosen:** SQLCipher with a Keystore-wrapped key, and a one-time migration of the
  existing database.

> **Stop after Phase 10.** Before installing this phase on your phone, **export a vault backup**.

---

## Phase 11: Places

### 11.1 Read where photos were taken: M

- **What:** Sortr reads the location saved in your photos and videos (when the camera saved one).
- **How (technical):**
  - Ask for the `ACCESS_MEDIA_LOCATION` permission (decision 7). Without it, Android hides
    locations.
  - Read with `MediaStore.setRequireOriginal(uri)` and `ExifInterface.latLong`; for videos,
    `MediaMetadataRetriever` location.
  - Store latitude and longitude in the database (new version, auto-migration) and scan in
    the background.
- **Done when:** photos with GPS show their coordinates in the info sheet.

### 11.2 Offline place names: M

- **What:** Turn coordinates into a city and country name, with no internet: "Amman, Jordan".
- **How (technical):**
  - Bundle the free GeoNames "cities with over 15,000 people" list (CC BY 4.0 licence;
    credited in About). I download it once from GeoNames' official site on this PC, check it,
    and convert it into a compact file in the app, about 1–2 MB.
  - Look up the nearest city with a grid index. Beyond 50 km, show just the country.
  - Country names come from Android's own translations, so they appear in Arabic in the
    Arabic UI.
  - City names are their common international names. GeoNames' Arabic city names are added
    where available.
- **Watch out:** small villages show the nearest bigger town.
- **Done when:** test coordinates resolve to the right city in English and Arabic.

### 11.3 Places page and search by place: M

- **What:**
  - A **Places** page: countries (with photo counts) → cities → that city's photos.
  - It uses the same browse page as everything else, including **Sort these photos**.
  - A Places tile on Home, and text search finds place names too ("Paris").
- **How:** a place filter in `SessionFilter`, a `FilterRoute` for each place, the place name
  added to the search index, and a Home tile.
- **No map:** an offline map would need hundreds of MB of map data, so Places is a list.
- **Done when:** browsing Places → a city opens its photos, and sorting from there works.
- **Test on your phone:**
  1. Allow the location permission when asked.
  2. After a scan, Home → Places → pick a country → a city: those photos appear.
  3. Search for a city name.

### 11.4 Share without location: S

- **What:** A **"Share without location"** choice when sharing, so friends don't get where the
  photo was taken.
- **How:** Copy to the app's cache, remove the GPS tags with `ExifInterface`, share via
  FileProvider, and clean the copies on the next launch. The original isn't touched.
- **Done when:** a shared copy has no GPS tags, and the original still has them.
- **Test on your phone:** share a photo "without location" to yourself on WhatsApp, save it, and
  check its details: no location.

> **Stop after Phase 11.**

---

## Phase 12: App lock

### 12.1 Lock the whole app: M

- **What:** Settings → **App lock** (off by default). When on, opening Sortr asks for your
  fingerprint or PIN. You choose when it locks again: immediately, after 1 minute, or after 5
  minutes away.
- **Why:** Sortr shows every photo on the phone, including trashed and GF-sorted ones. Someone
  borrowing your unlocked phone shouldn't be able to browse them.
- **How (technical):**
  - Reuse the vault's PIN and biometric code. If the vault isn't set up yet, the PIN is set
    up here.
  - A lock screen covers the whole app, including the share-into-vault entry and widget taps.
  - Locks use the process lifecycle with the grace time chosen.
  - The vault keeps its own separate lock.
- **Done when:** with app lock on, Sortr can't be opened or seen without the PIN or fingerprint,
  from any entry point.
- **Test on your phone:** turn it on (immediately), leave Sortr, come back: asked to unlock.
  Try the widget too.

### 12.2 Hide Sortr in recent apps: S

- **What:** With app lock on, Sortr's preview in the recent-apps list is blank. An optional
  switch also blocks screenshots everywhere in Sortr.
- **How:** `setRecentsScreenshotEnabled(false)`, and `FLAG_SECURE` app-wide when the switch is
  on. The vault already does this for its own screens.
- **Watch out:** the widget shows numbers only while app lock is on.
- **Done when:** the recents preview is blank with app lock on.
- **Test on your phone:** open recent apps; Sortr's card is blank.

> **Stop after Phase 12.**

---

## Phase 13: Smarter detection

### 13.1 Better blur check: M

- **What:** Blurry stops listing clear-but-plain photos (sky, white wall, dark night) as blurry.
  Those go to a separate **Plain** group, so you can still clean them up if you want.
- **Why:** README limitation: the current check can't tell blurry from plain.
- **How (technical):**
  - Split each photo into a 4×4 grid and measure sharpness per tile (Laplacian variance), then
    use the sharpest tiles. A photo with one sharp subject on a soft background stops
    counting as blurry.
  - Measure "edge density" (how much detail there is at all). Little detail anywhere means
    "Plain", not "Blurry".
  - Add a direction check for motion blur.
  - New columns; the analysis re-runs in the background on charge. Calibrated on a labelled
    test set, with `BlurMeterTest` extended.
- **Done when:** on the test set, plain photos no longer show as blurry and true blurry photos
  still do.
- **Test on your phone:** after the re-scan, open Blurry and look through 30 photos. Tell me how
  many are wrongly there.

### 13.2 Similar photos by what's in them: L

- **What:** Similar groups are found by **content**, not just overall shape. Two shots of the
  same scene a second apart group together even if slightly different, while unrelated
  pictures with a similar layout (the same drawing in different colours) don't.
- **Why:** README limitation: similarity by structure is too loose in some cases and too strict
  in others.
- **How (technical):**
  - A small image-embedding model (MobileNet-class, a few MB, freely licensed) runs on the
    phone with LiteRT, which Sortr already uses for faces. When we get here, I'll name the
    exact model and its official download page for you to check, like the face model. No
    guessed links.
  - Store a compact vector per photo (256 numbers, about 256 bytes; about 13 MB for 50,000
    photos).
  - "Similar" means close vectors **and** taken within a few minutes of each other; dHash
    stays for near-identical copies.
- **Watch out:** adds a few MB to the app and a background scan.
- **Done when:** on the test set, bursts group together and same-layout-but-different pictures
  don't.
- **Test on your phone:** open Similar after the scan and check 10 groups make sense.

### 13.3 Best-shot picking: M

- **What:** In each similar group, Sortr pre-selects the **best shot** (sharpest, eyes open,
  smiling, well exposed) with a star, so "keep the best, trash the rest" is one tap.
- **How:** Score = sharpness (13.1) + face quality (ML Kit's eyes-open and smiling
  probabilities, from the face detector already bundled) + exposure. You can tap a
  different photo to change the pick.
- **Done when:** on test bursts, the starred photo is the one a person would pick.
- **Test on your phone:** open a group of selfies taken in a row: the starred one is the best.

### 13.4 Better face grouping: L

- **What:**
  - Fewer people split into two groups, fewer mix-ups.
  - Sortr suggests **"Is this Sara?"** (yes/no) and **"Same person?"** for two people who
    look alike.
- **Why:** README limitations: grouping is only as good as the model, and the scan order slightly
  changes results.
- **How (technical):**
  - Each person keeps several "looks" (up to 5 centres), not one, which helps with ages and
    angles.
  - A full regroup runs now and then while charging, which removes the scan-order effect.
    People you've edited stay untouched.
  - A quality gate (blur, head angle, size) keeps poor faces out of each person's centres.
  - Yes/no suggestions feed back in: "no" adds to "Not them", "yes" adds a face.
- **Done when:** on the test set, split people drop and wrong merges drop. Measured before and
  after with the existing `FaceClustererTest` data, plus new cases.
- **Test on your phone:** answer 10 "Is this…?" suggestions, then check that people pages look
  cleaner.

### 13.5 Smaller faces in group photos: S–M

- **What:** A setting, **"Include small faces"**, so people in the back of group photos are
  grouped too.
- **Why:** README limitation: faces under 80 px in the scan copy are ignored.
- **How:** For photos where the first pass finds several faces, run a second pass on a 1920 px
  copy, with a 48 px minimum. Slower, so it's off by default.
- **Done when:** a test group photo finds back-row faces with the setting on.
- **Test on your phone:** turn it on, wait for the scan, and open a big group photo's people.

### 13.6 "More like this" and better categories: M

- **What:** In the photo viewer, **More like this** shows photos with similar content (all your
  receipts, all your cat photos). Correcting a category ("not a meme") teaches Sortr, so
  similar photos are re-categorized.
- **Why:** README limitation: categories are best guesses.
- **How:** Nearest neighbours on the embeddings from 13.2. Corrections are stored as examples,
  and a small nearest-neighbour vote adjusts categories. Nothing is trained online.
- **Done when:** "More like this" on a receipt returns mostly receipts.
- **Test on your phone:** open a photo → More like this; tell me if the results make sense.

### 13.7 (Optional, decision 9) Arabic text search: M

- **What:** Search also finds Arabic text in photos.
- **How:** Tesseract (works fully offline) with its Arabic data, run only on photos where ML Kit
  already found text. Adds about 15 MB, and takes seconds per photo.
- **Recommendation:** skip unless you need it.

> **Stop after Phase 13.**

---

## Phase 14: Quality

### 14.1 Database upgrade tests: M

- **What:** Automatic tests prove that every database upgrade (version 1 → 2 → … → latest) keeps
  your data.
- **Why:** A broken upgrade could lose sorting history or pending moves. Right now upgrades are
  checked by hand.
- **How:** Room's `MigrationTestHelper` in a new `androidTest` folder in `:data`, using the
  exported schemas (1–9 exist, later ones get added). Each step and 1 → latest is tested with
  sample rows, run on the emulator.
- **Done when:** all upgrade tests pass on the emulator.

### 14.2 Automated screen tests: L

- **What:** Tests that tap through the app like a person would.
- **How:** Compose UI tests with a Hilt test runner, on the emulator with seeded photos. They cover:
  - each swipe direction, and Undo
  - Trash restore and empty (up to Android's dialog)
  - vault setup, add and open
  - album move
  - GF mode and custom setups
  - browse → Sort these photos
  - Arabic RTL screenshots of every screen
- **Done when:** the suite passes and runs with one command.

### 14.3 Accessibility: M

- **What:** Sortr works with TalkBack (the screen reader), large text, and for people who can't
  swipe.
- **How (technical):**
  - Review the 41 images that currently have no description: decorative ones stay silent,
    buttons get labels.
  - The swipe card gets TalkBack actions ("Keep", "Delete", "Private", "Skip", or the current
    setup's names), so sorting works without swiping.
  - Test at the largest font size and fix cut-off text.
  - Every tap target at least 48 dp.
  - Colour contrast checked for the swipe colours.
  - Respect "Remove animations".
- **Done when:** a TalkBack pass on the emulator can sort, open the vault and empty the Trash.
- **Test on your phone (optional):** Settings → Display → Font size → biggest, then use Sortr;
  tell me anything cut off.

### 14.4 Arabic review: M (needs a person who reads Arabic)

- **What:** Someone fluent in Arabic reads every Arabic text in Sortr and fixes anything
  unnatural.
- **How:** I generate a side-by-side review file (English | Arabic | screen), plus Arabic
  screenshots of every screen from 14.2. You (or someone you trust) mark changes, and I apply
  them. Plurals, numbers (Arabic-Indic or Western digits, chosen once and used everywhere) and
  right-to-left layout are checked too.
- **Done when:** the review file is fully approved.

### 14.5 App size: S–M

- **What:** Make the app as small as possible without losing features.
- **Facts:** about 52 MB for the phone build. Most of that is ML Kit's offline models and native
  code, needed for faces, labels and text. Those can't shrink without going online, which the
  rules forbid.
- **How:** analyse the APK (`apkanalyzer`), remove unused resources and code paths, check that
  models are stored efficiently, and drop any leftover debug-only libraries. Expect a few MB at
  most.
- **Done when:** the size report is in the README with what was trimmed.

### 14.6 Battery check: S

- **What:** Make sure background scans don't drain the battery.
- **How:** Check that every heavy job requires charging or idle, measure on the emulator, and
  check on your phone (Settings → Battery → app usage after a normal day).
- **Done when:** Sortr isn't in your phone's top battery users on a normal day.

### 14.7 Code clean-up: S

- **What:** Fix leftover warnings, remove unused code and dev leftovers, and tidy the README.
- **Done when:** lint and build have no warnings that matter.

> **Stop after Phase 14.**

---

## Phase 15: Upgrades

### 15.1 Build tools and libraries: M–L

- **What:** Update Gradle (pinned at 8.10.2 for the local toolchain), the Android build plugin
  (8.8.2), Kotlin (2.1.21), Compose, Room, Hilt, Coil, WorkManager, ML Kit, LiteRT and the
  rest to their current stable versions.
- **Why:** Newer Android versions need newer tools, and old libraries stop getting fixes.
- **How:** One group at a time (Gradle + plugin, then Kotlin + KSP, then AndroidX, then ML
  Kit/LiteRT), with a full build, all tests and an emulator check after each. Downloads happen
  on this PC only. A big plugin jump that needs code changes gets its own step.
- **Done when:** everything is on current stable versions and all tests pass.

### 15.2 Android 16 (targetSdk 36): M

- **What:** Tell Android that Sortr is built for Android 16, and handle what that changes.
- **How (technical):**
  - Edge-to-edge can't be turned off any more; check every screen's insets.
  - Predictive back gestures: enable them and check `BackHandler`s.
  - Large screens ignore fixed orientation; check that tablets and foldables don't break.
  - WorkManager and job quota changes.
  - **16 KB memory pages:** newer phones need native libraries built for them. Check with
    `zipalign -c -P 16` and update ML Kit/LiteRT if needed (the Play Store also requires it).
- **Done when:** builds target 36, and an Android 16 emulator passes the full test suite.
- **Test on your phone:** the usual quick check: sort, vault, Trash, albums.

### 15.3 Refresh the speed profile: S

- **What:** Re-generate the baseline profile (the hints that make the app start and scroll faster).
- **Done when:** the new profile is in the release build, and start-up is no slower than before.

> **Stop after Phase 15.**

---

## Phase 16: Version 1.0

### 16.1 Final docs and in-app help: S–M

- **What:** A final README, a refreshed first-run guide (swipes, vault, Trash, Quick clean),
  "What's new" in About, and the GeoNames credit.
- **Done when:** a new user can understand Sortr from the first-run guide alone.

### 16.2 Release 1.0.0: S

- **What:** Version 1.0.0, signed with the backed-up key.
- **How:** Bump versions, then do a final check:
  - no INTERNET permission (`aapt dump permissions`)
  - signature matches
  - clean install and update install both work
  - all tests pass

  Then tag `v1.0.0` on GitHub with release notes.
- **Test on your phone:** install over your current Sortr; everything is still there.

### 16.3 (Optional, decision 2) Publish on the Play Store: M

Only if you want other people to get Sortr. What it takes:

- A Google Play developer account (one-time fee, paid by you).
- A **new upload key** (Google refuses the current kind of key). Your own phone keeps the
  sideloaded version; the Play version would be a separate install.
- An app bundle (AAB) instead of APKs, plus 16 KB page support (15.2).
- A store listing: name, icon, screenshots and description.
- A privacy policy page on a website. Sortr itself never opens it; Google just needs the link
  on the listing.
- The Data safety form: "no data collected or shared".
- A photo-permission declaration explaining that managing photos is Sortr's main purpose.
- A test period: new personal developer accounts must run a closed test with at least 12 testers
  for 14 days before going public (Google's rule).
- The package name `com.sortr.app` may already be taken on Play; if so, we pick another.

Not possible: F-Droid (the open-source store) doesn't accept apps that use Google's ML Kit.

### 16.4 (Additional, added on request) Sortr for Windows: L–XL

- **What:** A Windows version of Sortr for sorting photos that live on the PC: a phone backup,
  a camera's SD card, or old folders. Pick folders, then swipe (or use the arrow keys) through
  them with the same Keep / Delete / Private / Skip, swipe setups and Undo. It also gets:
  - a Trash that sends files to the **Windows Recycle Bin** only after you confirm
  - albums as folders, with moves that wait for one confirmation, like on the phone
  - exact duplicates, similar and blurry photos, and big videos
  - a progress file you can move between the phone and the PC
  - an installer (`.msi`) plus a portable `.zip`, both built from this repository
- **Why:** Many photos never reach the phone's gallery: years of backups sit on the PC. Same
  app, same habits, bigger screen.
- **How (technical):**
  - A new `:desktop` module built with Compose Multiplatform for desktop (JVM). It reuses the
    pure-Kotlin `:domain` module as-is: sessions, decisions, Quick clean ranking, swipe setups,
    duplicate and similarity maths.
  - The UI is rebuilt with the same Apple-like design components, adapted for mouse and
    keyboard: arrow keys for the four directions, Ctrl+Z to undo, and a grid with
    click/shift-click selection.
  - Storage: a local SQLite database in the user's app-data folder, through Room's desktop
    support or SQLDelight (whichever fits the shared code better at the time).
  - Images through Coil 3 (it supports desktop), and videos through the system's codecs.
  - Deleting uses Java's `Desktop.moveToTrash` (Recycle Bin). Nothing is deleted outright
    without a confirmation dialog, the same rule as the phone.
  - Offline like the phone: the app makes no network calls, and a build check fails if a
    network library sneaks in.
  - Packaging: Compose's native distributions (`jpackage`) make the `.msi` and a portable
    folder with its own Java runtime, so nothing else needs installing.
- **Left out of the first Windows version:**
  - faces and People (ML Kit is Android-only; a desktop face model can come later)
  - the vault (it needs Windows Hello or a password design of its own)
  - WhatsApp's hidden folders (a phone-only idea)
- **Watch out:**
  - Windows paths and file names (long paths, reserved names like `CON`, read-only files).
  - Big folders: scanning 100,000 files must stay fast and resumable.
  - The Recycle Bin isn't available on some network drives; there Sortr asks before deleting
    for good.
- **Done when:** the `.msi` installs on Windows 11, sorts a folder of 1,000 photos with
  swipes and keys, the Trash goes to the Recycle Bin, Undo works, and it never touches the
  network.
- **Test on your PC:** install the `.msi`, open your phone-backup folder, sort 50 photos,
  empty Sortr's Trash, and check the Recycle Bin has them.

> **Done.** 🎉

---

## Every README known limitation, and where it's fixed

| README limitation | Fixed by |
|---|---|
| Videos can't go in the vault | 10.1 + 10.2 |
| Videos aren't checked for similarity or faces | 9.3 |
| Blur check can't tell blurry from plain | 13.1 |
| Similar photos found by overall structure | 13.2 |
| Swipe Undo covers only the current session (older undo is in Recent) | Stays: that's by design, and Recent covers 30 days |
| PIN and fingerprint aren't part of the encryption key | 10.3 |
| Vault names and dates unencrypted | 10.4 |
| Backup-imported photos restore to `Pictures/Sortr` | 10.6 (new backups) |
| File picker for a backup locks the vault | 7.6 |
| Photos restored from Trash come back unreviewed | 7.3 |
| Limited ("Select photos") access forgets reviews | 7.4 |
| Uninstalling deletes history and the vault | Can't stop Android doing it; 6.4 (weekly automatic backup) + vault backup reminder make it recoverable |
| Face grouping only as good as the model | 13.4 |
| Scan order slightly affects grouping | 13.4 (full regroup on charge) |
| First visit to a face-heavy page decodes faces | 6.6 (pre-built face cache) |
| Faces under 80 px ignored | 13.5 |
| App is large (52 MB / 111 MB) | 14.5 (small wins only; see the reason there) |
| Categories are best guesses | 13.6 |
| Text search doesn't read Arabic | 13.7 (optional) |
| Text read from photos stored unencrypted | 10.7 (optional; not recommended) |
| Progress file is plain JSON | 10.5 |
| Widget up to 30 min behind; reminder can be late | Stays: Android's battery rules. 6.5 checks Samsung's settings so it isn't worse than that |
| Progress bar counts Trash and vault items as sorted | Stays: that's intended (you did sort them) |
| Merging or renaming albums leaves empty folders | 7.5 |
| Hidden WhatsApp sync is slower | 6.6 |
| Moved copies may show as "recently added" in other apps | Can't fix: Android sets the "date added" itself and doesn't let apps change it |

---

## Things that can't be done (and what we do instead)

| Wish | Why not | Instead |
|---|---|---|
| Cloud backup inside Sortr | Breaks the no-internet rule | Export a backup and pick Google Drive (or any cloud app) in Android's file picker. That app uploads it; Sortr never goes online. |
| A map of where photos were taken | Offline maps need hundreds of MB of map data | Places as a list of countries and cities (11.3) |
| Arabic text search with the current reader | ML Kit's offline reader has no Arabic | Optional Tesseract (13.7) |
| Freeing space instantly with the phone's Trash | Android keeps trashed files for 30 days | "Delete permanently" button (7.1) |
| Changing a moved copy's "date added" | Android controls it | Date taken is kept, which is what Sortr and most galleries sort by |
| Keeping the vault after uninstall | Android deletes all app data on uninstall | Vault backup + reminders (6.4) |
| Full protection on a hacked (rooted) phone | Malware running as the phone itself can capture the PIN as you type it | Strong vault (10.3) protects stored files; nothing can protect against a compromised phone |
| Smaller app without losing features | The offline AI models are the size | Small trims only (14.5) |

## Ideas left out on purpose

These came up but don't fit Sortr's job of **sorting and cleaning**:

- **Photo editing** (crop, filters): your gallery app already does it well.
- **AI captions or "search by description"** ("dog on a beach"): needs models of 100+ MB.
- **Shared albums or syncing between phones:** needs the internet.
- **iPhone version:** a completely separate app.

If you want any of these anyway, tell me and I'll plan it.

---

## Checklist

Tick these off as we go.

**Phase 6: Protect what you have**
- [x] 6.0 Rapid mode (added on request)
- [ ] 6.1 Back up the signing key (skipped for now)
- [x] 6.2 Version numbers
- [x] 6.3 Crash safety and problem report
- [x] 6.4 Automatic progress backup
- [ ] 6.5 Full test on the A35 (checklist written: TESTING.md)
- [x] 6.6 Speed with a big library

**Phase 7: Safer deleting and small fixes**
- [x] 7.1 Phone's Trash
- [x] 7.2 Favorites
- [x] 7.3 Restored photos count as kept
- [x] 7.4 Limited access keeps reviews
- [x] 7.5 Tidy empty folders
- [x] 7.6 Vault stays unlocked during backup picking

**Phase 8: Faster sorting**
- [x] 8.1 Quick clean
- [x] 8.2 Your own swipe setups (GF mode rebuilt on top)

**Phase 9: Videos**
- [x] 9.1 Better video player
- [x] 9.2 Shrink big videos
- [x] 9.3 Similar videos and faces in videos

**Phase 10: Vault 2.0**
- [ ] 10.1 New vault file format
- [ ] 10.2 Videos in the vault
- [ ] 10.3 Strong vault
- [ ] 10.4 Vault details encrypted
- [ ] 10.5 Password-locked progress file
- [ ] 10.6 Backups remember albums
- [ ] 10.7 (Optional) Encrypted database

**Phase 11: Places**
- [ ] 11.1 Read locations
- [ ] 11.2 Offline place names
- [ ] 11.3 Places page and search
- [ ] 11.4 Share without location

**Phase 12: App lock**
- [ ] 12.1 App lock
- [ ] 12.2 Hide in recent apps

**Phase 13: Smarter detection**
- [ ] 13.1 Better blur check
- [ ] 13.2 Similar by content
- [ ] 13.3 Best-shot picking
- [ ] 13.4 Better face grouping
- [ ] 13.5 Smaller faces
- [ ] 13.6 More like this and better categories
- [ ] 13.7 (Optional) Arabic text search

**Phase 14: Quality**
- [ ] 14.1 Database upgrade tests
- [ ] 14.2 Screen tests
- [ ] 14.3 Accessibility
- [ ] 14.4 Arabic review
- [ ] 14.5 App size
- [ ] 14.6 Battery check
- [ ] 14.7 Code clean-up

**Phase 15: Upgrades**
- [ ] 15.1 Build tools and libraries
- [ ] 15.2 Android 16
- [ ] 15.3 Speed profile

**Phase 16: Version 1.0**
- [ ] 16.1 Final docs and help
- [ ] 16.2 Release 1.0.0
- [ ] 16.3 (Optional) Play Store
- [ ] 16.4 (Additional) Sortr for Windows
