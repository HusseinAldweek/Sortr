# Sortr

An Android app for cleaning up your photo and video gallery by swiping, with photos grouped by
the people in them, similar and blurry photos found for you, albums you can merge, rename and
split by year, WhatsApp's hidden photos and videos included, exact duplicates, smart categories,
text search, places, a daily goal and a home screen widget. Everything runs on the phone. The
app has no internet permission, no analytics and no cloud services.

A Windows version sorts photos that live on a PC (phone backups, SD cards, old folders) with the
same swipes and checks; see [Sortr for Windows](#sortr-for-windows).

| Swipe | Meaning |
|---|---|
| Right | **Keep.** Won't show up again unless you reset reviewed photos. |
| Left | **Delete.** Goes to Sortr's Trash. Nothing leaves the phone until you empty the Trash and confirm. |
| Up | **Private.** Moves the photo into the encrypted vault. Photos only, not videos. |
| Down | **Skip.** No decision. It comes back in the next session. |

You can make your own sets of swipes (like "right → Receipts album, up → Favorite"); see
[Swipe setups](#swipe-setups). A hidden **GF mode** swaps these for a second set; see
[GF mode](#gf-mode).

**Rapid mode** (the lightning button while sorting, or Settings → Sorting) drops the card
animation: the card stays still, a short flick of about a fingertip's width sorts it, the next
photo appears at once, and a small coloured badge flashes what you chose. The buttons and Undo
work the same, and the next five photos are loaded ahead so nothing waits.

## Status

| Phase | Contents | State |
|---|---|---|
| 1 | Setup, permissions, gallery loading, swipe (Keep/Delete/Skip), Trash, undo | Done |
| 2 | Private vault: encryption, fingerprint, PIN, restore, backup | Done |
| 3 | Offline face grouping, People grid, person sessions | Done |
| 4 | Videos, similar and blurry photos, sessions by year/month/album/app/size, albums (merge, rename, move), custom sessions, stats, new look | Done |
| 5 | Apple-style look everywhere, faster face pictures, big-gallery tuning, swipe-down viewer, restore to original album, Arabic-ready layout | Done |
| Extras | WhatsApp's hidden media and a WhatsApp page, cleaner Home, hold and drag to select, Share everywhere, organize by year, moves that copy when Android refuses, View/Delete/Share/Move for faces and people, "Try again" for unsorted faces, photo checks on several cores, purple icon again | Done |
| Extras 2 | Screenshots page and tidy-up, On this day, daily goal with streak and reminder, home screen widget, Arabic translation, exact duplicates (photos and videos), Recently sorted with Undo, save/restore sorting progress, share into the vault, smart categories, text search | Done |
| Extras 3 | Browse before sorting (every category opens its photos first), tap a photo to open it everywhere, hidden GF mode | Done |
| Plan 6 | Rapid mode (no card animation, flick to sort), version numbers, problem reports kept on the phone, weekly automatic progress backup with people's names, vault backup reminder, checklist for testing on the phone (`TESTING.md`), speed with 30,000+ photos | Done |
| Plan 7 | Phone's Trash with a Recently deleted page, Favorites, restored photos count as kept, limited access keeps decisions, tidy empty folders, vault stays open while picking a backup file | Done |
| Plan 8 | Quick clean (the photos most worth deleting, from everywhere, best first), your own swipe setups | Done |
| Plan 9 | Better video player, shrink big videos to smaller copies, similar videos, faces in videos | Done |
| Plan 10 | Where photos were taken, offline place names, Places page and search by place, share without location | Done |
| Plan 11 | Better blur check, similar photos by what's in them, best-shot picking (open eyes, smiles), better face grouping, smaller faces in group photos, More like this and category corrections | Done |
| Plan 12 | Database upgrade tests, automated screen tests, smaller app, battery check, code clean-up | Done |
| Plan 13 | Build tools and libraries up to date, speed profile for start-up and scrolling | Done |
| Plan 14 | Sortr for Windows, final README, refreshed first-run guide, What's new in About, version 1.0.0 | Done. 1.0.0 is built and signed with your key; the files are in `release\1.0.0` on the PC |
| Windows 2 | Rapid mode, hidden GF mode, faces and People, album merge, rename and by year, encrypted vault with phone-compatible backups, By date, From apps with WhatsApp and Screenshots, On this day, Recent with Undo, Stats | Done |
| Windows 3 (1.0.2) | Light text in dark mode; Keep the best / Keep everything / Sort one by one for duplicates and similar photos; Delete all / Keep all for blurry and plain photos; Plain photos and Large files pages; counts on Home's clean-up tiles; Custom session; daily goal; Reset reviewed photos; Keep, Delete and Favorite in the viewer; Undo after every bulk choice | Done |
| Windows 4 (1.0.3) | Sort photos only, videos only or both; Organize page (screenshots, not from a camera, no people, arrange by date taken, fix file dates, move folders); screenshots left out of face finding; click chooses and double-click opens; right-click menus, drag-box selection, Ctrl+C, photo size; zoom in the viewer; search; HEIC photos and video previews through Windows; new photos noticed while open; theme choice; window size remembered; smoother People questions; clearer counts | Done |

## Building

The build uses the toolchain in `E:\android-toolchain` (JDK 17, Android SDK, Gradle 9.9.3).
Nothing is installed to `C:`. Gradle's download cache lives in `E:\android-toolchain\gradle-home`.

In PowerShell, from the project folder:

```powershell
. .\scripts\env.ps1                     # sets JAVA_HOME, ANDROID_HOME, GRADLE_USER_HOME, PATH
gradle :app:assembleRelease             # builds app\build\outputs\apk\release\app-*-release.apk
gradle :domain:test :app:testDebugUnitTest   # unit tests
gradle connectedDebugAndroidTest        # database upgrade tests and screen tests, on the emulator
gradle :app:generateBaselineProfile     # records the speed profile, on the emulator
gradle :baselineprofile:connectedBenchmarkReleaseAndroidTest   # start-up time with and without it
```

Sortr for Windows, from the same PowerShell window:

```powershell
gradle :desktop:run                     # opens Sortr for Windows straight from the code
gradle :desktop:test                    # its unit tests
gradle :desktop:packageMsi              # installer: desktop\build\compose\binaries\main\msi\Sortr-*.msi
gradle :desktop:packagePortableZip      # no-install copy: desktop\build\compose\binaries\main\zip\
```

The `.msi` and the `.zip` can only be built on Windows, because they bundle a Windows Java runtime.
GitHub builds both after every change to the Windows app, on its own Windows machines: open the
repository's **Actions** tab → **Sortr for Windows** → the latest run → **Artifacts** →
**Sortr-for-Windows**. The workflow is `.github/workflows/windows.yml`; **Run workflow** there
starts one by hand.

The whole release (plan 14.2) is one script, run with E: plugged in and the phone connected:

```powershell
. .\scripts\env.ps1
.\scripts\release.ps1     # tests, signed APKs, .msi and .zip, signature check, files in release\<version>\
```

It stops at the first problem. At the end it asks whether to publish a GitHub release; answering
**n** keeps everything on the PC.

**Run the on-device tests on the emulator only, never on your own phone.** The screen tests
clear Sortr's data before each test (settings, progress, people and the vault), and add and
remove a few test photos in `Pictures/SortrTestA` and `Pictures/SortrTestB`.

The screen tests drive the real app the way a person would:

- every swipe direction, the buttons, and Undo
- the Trash: restore, and Empty Trash up to Android's confirmation (answered "Deny")
- setting up the vault, locking a photo in it, and opening it with the PIN
- moving a photo to another album
- GF mode (revealed with 7 taps on the version) and a swipe setup of your own
- browsing an album → Sort this album

They also take screenshots of every main screen in English and Arabic (right to left), saved in
`app/build/outputs/connected_android_test_additional_output/`, and a screenshot of the screen
whenever a test fails. The vault isn't in the screenshots: Android blanks it on purpose.

### Speed profile

The release build carries a **speed profile** (a baseline profile): the list of code that
start-up, sorting and scrolling use, so Android prepares it ahead of time instead of while you
wait. It's stored in `app/src/release/generated/baselineProfiles/baseline-prof.txt`, and the
`profileinstaller` library installs it on the phone the first time Sortr runs.

The `:baselineprofile` module records it. With the emulator running and Sortr's test photos on
it, `gradle :app:generateBaselineProfile` opens Sortr, sorts one photo and undoes it, and
scrolls Home, Albums and People. Record it again after big changes to those screens.

`gradle :baselineprofile:connectedBenchmarkReleaseAndroidTest` measures a cold start five times
without the profile and five times with it. The times are in the test output
(`timeToInitialDisplayMs`). Like the other on-device tests, run it on the emulator only.

`local.properties` (not committed) points at the SDK, and at the backed-up signing key:

```properties
sdk.dir=E\:\\android-toolchain\\sdk
sortr.signing.storeFile=E\:\\android-toolchain\\keys\\sortr-release.keystore
sortr.signing.storePassword=android
sortr.signing.keyAlias=androiddebugkey
sortr.signing.keyPassword=android
```

Release builds are signed with that copy of the key. It's the same key as the Sortr on your
phone, so a new build installs as an update. Without the four `sortr.signing` lines they fall
back to the PC's own debug key (`C:\Users\<you>\.android\debug.keystore`), which is where the copy
came from. Keep a second copy of the keystore off the PC (a USB stick, say): without that key,
no new Sortr can update the one on your phone, and uninstalling deletes the vault.

With the phone connected, `.\scripts\check-signature.ps1` compares the new release APK's key with
the installed Sortr's and says whether it will install as an update.

`gradlew.bat` also works, but it downloads its own copy of Gradle 9.9.3 the first time.

### Versions

Gradle 9.9.3 and the Android Gradle Plugin 9.5.3, which compiles the Kotlin code itself (there's
no separate Kotlin Android plugin any more). Kotlin 2.4.21, KSP 2.3.15, Hilt 2.61, and the
current AndroidX, Compose, Coil, ML Kit and LiteRT libraries.

- **Kotlin stays on 2.4** for now: 2.5.0 came out on 2 December 2026 and Hilt's code generator
  can't read it yet. Move up once a Hilt release supports it.
- **Built against Android 17.2** (`compileSdk 37.2`), which the newest AndroidX libraries require.
  That only affects building: Sortr runs on Android 11 and later (`minSdk 30`) and targets
  Android 15 (`targetSdk 35`).

### Offline guarantee

`app/src/main/AndroidManifest.xml` strips `INTERNET`, `ACCESS_NETWORK_STATE` and
`ACCESS_WIFI_STATE`, even if a library tries to add them. The build task
`verify<Variant>NoNetworkPermissions` fails the build if any network permission reaches the
final manifest. The list of permissions that remain is written to
`app/build/reports/permissions/<variant>.txt`.

ML Kit bundles Google's usage-logging library (`datatransport`). Without `INTERNET` it can't send
anything. On top of that, the manifest removes its upload backend (`cct`), so it drops events
at once instead of storing them and scheduling upload jobs; the log shows "Transport backend
'cct' is not registered". The same build task fails if an upload backend comes back.

Image labelling and text recognition (for categories and search) use ML Kit's *bundled* models,
which ship inside the app; nothing is downloaded at runtime.

App data is also excluded from Android's cloud backup and device-to-device transfer.

The permissions that remain are photo and video access, photo location (for Places),
fingerprint, notifications and
foreground service (both for the background scan), plus WorkManager's wake lock and restart
after reboot.

## Installing on your phone

1. On the phone, open **Settings → About phone** and tap **Build number** seven times to turn on
   developer options.
2. Open **Settings → System → Developer options** and turn on **USB debugging**.
3. Connect the phone by USB and accept the "Allow USB debugging?" prompt.
4. In PowerShell:

   ```powershell
   . .\scripts\env.ps1
   gradle :app:assembleRelease
   adb devices                          # your phone should be listed as "device"
   adb install -r app\build\outputs\apk\release\app-arm64-v8a-release.apk
   ```

The build makes one APK per processor type, because ML Kit's native code is large. Almost every
phone from the last several years takes `arm64-v8a` (about 50 MB). If Android says the app isn't
compatible, use `app-universal-release.apk`, which works everywhere but is about twice the size.
Release builds are signed with the same key as the Sortr already on your phone (see
[Building](#building)), so they install over it and keep your data. Run
`.\scripts\check-signature.ps1` first to make sure.

Without a cable: copy the APK to the phone, open it in the Files app, and allow "Install unknown
apps" for the Files app when asked.

## First run and help

The first time Sortr opens, one page explains the four swipes, the private vault, the Trash,
Quick clean, and that nothing leaves the phone. **Get started** then leads to Android's photo
access question.

Settings → **About** has **What's new** (the main changes in this version), the version number,
the GeoNames credit for place names, and problem reports.

## Sortr for Windows

A second app, built from the `:desktop` module, for photos that live on the PC: a phone backup,
a camera's SD card, or old folders. It uses the phone app's own code from `:domain` for swipe
sessions, swipe setups, Quick clean, exact copies, similar photos and picking the best one, so
the two behave the same way.

### Installing it

Build it on the PC (see [Building](#building)), then either:

- run `Sortr-<version>.msi` from `desktop\build\compose\binaries\main\msi\`. It installs for your
  Windows account only, lets you choose the folder, and adds Sortr to the Start menu and the
  desktop. A newer `.msi` installs over an older one and keeps your progress.
- or unzip `Sortr-<version>-portable.zip` from `desktop\build\compose\binaries\main\zip\` anywhere
  (a USB stick works) and open `Sortr.exe` inside it.

Both carry their own Java runtime, so nothing else needs installing.

### Using it

- **Folders.** Home → **Add a folder**. Sortr reads every photo and video in it and its
  subfolders, skipping hidden folders and Windows' own (`$RECYCLE.BIN`, `System Volume
  Information`). **Look for new photos** reads them again. Removing a folder only removes it
  from Sortr; the files stay where they are.
- **New photos.** While Sortr is open it notices photos and videos added to your folders and
  reads them a few seconds later (Settings → **Notice new photos** turns this off).
- **HEIC photos and videos.** Sortr asks Windows for the same pictures File Explorer shows, so
  iPhone and Samsung HEIC photos (with Microsoft's free HEIF extension, which most Windows 11 PCs
  have) and a frame of every video show in the grids and the viewer. HEIC photos are checked for
  copies, similarity, blur and faces like any other photo.
- **Sorting.** **Start sorting** on Home, or **Sort these** on any page. Drag the photo with the
  mouse or press an arrow key: right **Keep**, left **Delete** (into Sortr's Trash), up
  **Private**, down **Skip**. The capsules above the photo switch between Normal and your own
  swipe setups (Settings → **Swipe setups**). Ctrl+Z undoes the last decision. Home says how
  many photos and how many videos are left, and **Everything / Photos / Videos** above the start
  button (and on the sorting screen) sorts just one kind. Settings → **Sorting** keeps the choice
  and the order: newest first, oldest first, biggest first or shuffled.
- **Rapid mode.** The lightning button next to Undo, or Settings → **Rapid mode**. The card stops
  flying off and tilting, a short drag is enough, and the next photos load ahead so the keys can
  go as fast as you press them. A small badge in the top middle says what each photo got. Sortr
  remembers the choice.
- **GF mode.** Hidden, like on the phone. Settings → click the version row 7 times and a **GF
  mode** section appears (7 more clicks hide it again and turn it off). Switch it on and a **GF**
  capsule shows above the photo. In it, right is **GF** (into the **My GF** album, a `My GF`
  folder inside the folder you added), left is **General** (kept where it is), up is
  **Delete** and down is **Where to…**. The moves wait: a bar under the buttons says "N waiting
  to move · Move now", and when the session ends Sortr asks once to move them all. Undo takes a
  photo's move back too.
- **Trash.** **Empty Trash** asks once, then sends the files to the **Windows Recycle Bin**, where
  you can still get them back. Some drives have no Recycle Bin (some network and memory-card
  drives); for those, Sortr asks a second time before deleting for good, and **Cancel** keeps
  them. **Put back** returns photos to be sorted again.
- **Albums are folders.** Sorting a photo into an album (a swipe setup, **Where to…**, or **Move
  to album** on chosen photos) doesn't move it yet. The photos wait at the top of **Albums**
  until you press **Move now** and confirm the list of folders. A new album is a new folder
  inside the folder you added. If a file of the same name is already there, the moved one
  becomes `name (2).jpg`.
- **Album tools.** The Albums page sorts by most items, largest, name, most recent or **by
  year**. **Select** (or Ctrl+click) two or more albums, then **Merge**, and pick one of them or
  type a new name; Sortr says how many photos move and where before anything happens. In an
  album, photos are grouped by year, each year with its own **Select**. **⋯ → Rename** renames
  the album's folder, and **⋯ → Organize by year** moves everything into one folder per year
  ("Trip 2023", "Trip 2024", …) next to it, after showing the list. A folder left completely
  empty is removed. The folder you added itself can't be renamed. **Select** one or more albums,
  then **Move to…** (or **⋯ → Move folder to…** in an album) to move whole folders, with
  everything in them, somewhere else, even to another drive; decisions go with them.
- **Organize.** In the sidebar, for putting files into folders you choose. Each card remembers its
  folder, shows where things go, and moves only after a confirmation:
  - **Screenshots**: every screenshot into one folder (also on the Screenshots page).
  - **Not from a camera**: photos with no camera named in them (downloads, saved from apps,
    received) and videos without a camera-style name. Screenshots aren't included.
  - **No people**: photos where the face scan found no face at all. Screenshots aren't included.
  - **Arrange by date taken**: camera photos and videos into `2024` or `2024\03 March` folders,
    by the date read from the photo itself (EXIF). Files already in the right folder, and the
    folders chosen above, stay put. Folders left empty are removed.
  - **Fix file dates**: sets each file's date on disk to when it was taken, so File Explorer and
    phones list it in the right place. The photo itself doesn't change.
- **People.** After each scan Sortr looks for faces in the background, newest photos first,
  and groups them into people with the phone's own grouping rules. The sidebar's **People**
  page shows everyone with a name or at least two faces, how far the face scan has got, and
  **Quick questions** ("Is this Sara?", "Same person?") when Sortr isn't sure. Open a person to
  see their photos: **Add a name**, **Sort these photos**, and under **⋯** **Merge with…**,
  **Move all to an album** and **Hide**. To fix a mistake, choose the wrong photos and click
  **Not them**; Sortr won't put that face with that person again. **Select** (or Ctrl+click)
  people to merge or hide several at once. **Unsorted faces** holds the faces Sortr wasn't sure
  about: click the faces of one person, then **New person** or **Add to person**. Settings →
  **People** has the grouping strictness (changing it regroups everyone you haven't named or
  fixed), **Include small faces** for people at the back of group photos, and **Rescan all
  faces**. Faces in the Trash or Private are never shown or counted. Screenshots aren't looked at
  for faces (Settings → People → **Leave out screenshots**). Quick questions answer with the Y, N
  and S keys too.
- **By date.** Every year with how many photos it has and how many are left to sort; a year
  opens into its months, and **Sort this year** or a month's **Sort these** starts a session
  with just those. A photo's date comes from its camera data, or else from a phone-style file
  name (`IMG_20230106_101500.jpg`, `IMG-20230105-WA0001.jpg`, `Screenshot_20230108.png`), and
  only then from the file's date on the PC, which a copy usually resets.
- **From apps.** Camera, Screenshots, WhatsApp, Telegram, Downloads and the phone's other apps,
  found by their folder names as on the phone, wherever a copy of the phone's folders sits on
  the PC. **WhatsApp** opens Photos, Videos, Sent and Private (WhatsApp's folders that the
  phone's gallery hides are ordinary folders on a PC), plus **Everything from WhatsApp**.
  **Screenshots** has all screenshots, the ones older than 30 days, and **Put them all in
  "Screenshots"**, which gathers screenshots saved elsewhere (Downloads, say) into the
  screenshots folder; the move waits on the Albums page until you confirm it, like any album
  move. **Move every screenshot to a folder** moves them all to a folder you choose instead.
- **On this day.** When photos were taken on today's date in earlier years, Home shows a row
  that opens them, grouped by year.
- **Clean up.** Quick clean (the photos most worth deleting, best first: copies, blur, screenshots
  and WhatsApp media older than 30 days, and big videos), Similar photos, Exact
  duplicates, Blurry photos, Plain photos (a wall, the sky, a black frame), Big videos and Large
  files (5 MB or more), with their counts on Home's tiles. The checks run in the background
  after a scan and carry on where they stopped if Sortr is closed.
  - **Similar photos and Exact duplicates** come in groups with the one Sortr would keep in a
    blue frame (in similar groups a star marks the best shot). Click the circle on another photo
    to keep that one instead. Each group has **Keep the best** (or **Keep one**), **Keep all**
    and **Sort these**; the card at the top does it for every group at once: **Keep the best of
    each** (after a confirmation), **Sort one by one** and **Keep everything**.
  - **Blurry photos and Plain photos** have **Delete all** (after a confirmation), **Keep all**
    and **Sort**.
  - Every one of these choices goes through Sortr's Trash, shows in **Recent** and comes with an
    **Undo** button.
- **Photo pages.** A click chooses a photo and a double-click opens it (the button in a photo's
  corner opens it too); Settings → **Clicking a photo** can make a click open instead. Drag a box
  around photos to choose many, and right-click for **Open**, **Copy**, **Show in folder**, Keep,
  Favorite, Move to album, Private and **Move to Trash**. Ctrl+C copies the chosen photos, to
  paste in File Explorer or a chat. Ctrl + mouse wheel (or Settings → **Photo size**) makes the
  photos bigger or smaller. Every page of photos has **Select all**, and pages of photos still
  to sort have a **Sort** button for just those. Keep, Delete and Private on chosen photos can be
  undone. **All photos** has a search box: a name, folder, year or month.
- **Viewer.** Double-click a photo to see it full size, with **Keep**, **Delete** and the heart for
  Favorites (keys K, Delete and F), **Open** in Windows' own app and **Show in folder**. Zoom
  with the mouse wheel, double-click or + and −, drag to look around, and 0 fits it back.
- **Customize.** Settings → **Customize**: light, dark or like Windows, what a click does, photo
  size and noticing new photos. Sortr reopens at the size and place it was closed.
- **Custom session.** On Home: photos, videos or both, one year or month, some albums and a
  minimum size, then **Sort**.
- **Daily goal.** Settings → **Daily goal** (25, 50, 100 or 200 a day). Home shows today's count
  and the streak of days in a row. Keep, Delete and Private count, from sorting and from the
  clean-up pages; skips don't. Settings → **Reset reviewed photos** brings kept and skipped photos
  back to be sorted again, without touching the Trash or Private.
- **Private vault.** Photos swiped to Private wait on the **Private** page until you set up the
  vault with a password (at least 6 characters). **Move into the vault** encrypts each photo,
  reads the encrypted copy back to check it, and only then deletes the original from its folder
  for good, after a confirmation. Vault photos open only while the vault is unlocked, and
  leaving the page or clicking **Lock** locks it again. **Take out of Private** puts a photo back
  in its folder; **Delete** removes it from the vault for good. Under **⋯**: **Change password**,
  **Export vault backup** and **Import vault backup**. The backup is the phone's `.sortrvault`
  file with its own password, so a backup made on the PC opens on the phone and the other way
  round. Videos stay on the Private page unencrypted, as the vault holds photos only.
- **Recent.** Every keep, delete, private and skip decision from the last 30 days that still
  holds, newest first and grouped by day, with filters for each kind. Choose photos and click
  **Undo** to put them back as they were, to be sorted again. A photo you've changed since (put
  back from the Trash, say) drops off the list.
- **Stats.** How much is sorted, the space freed by deleting, each kind of decision, the
  library's photos, videos and albums, and photos per year. Files deleted from the PC are
  counted from this version on.
- **Progress file.** Settings → **Save progress to a file** writes the same file as the phone's
  (Settings → Sorting progress on the phone), and **Load progress from a file** reads one. Photos are
  matched by folder, name and size, so decisions made on the phone carry over to its backup on
  the PC, and back. People and phone settings in the file are ignored on the PC.
- **Language.** Sortr follows the Windows display language: Arabic shows right to left, with
  file names and paths kept left to right.

| Key | What it does |
|---|---|
| Arrow keys | While sorting: the four swipes. In the viewer: next or previous photo. |
| Ctrl+Z | Undo the last decision while sorting |
| Click, Ctrl+click, Shift+click | Choose one photo, add one, or choose a range |
| Ctrl+A | Choose every photo on the page |
| Drag a box | Choose many photos at once |
| Ctrl+C | Copy the chosen photos |
| Ctrl + mouse wheel, Ctrl+= and Ctrl+− | Make the photos bigger or smaller |
| Delete | Put the chosen photos in Sortr's Trash |
| Enter | Open the photo, or play the video in Windows' own player |
| K, F, Delete | In the viewer: keep, favorite or delete the photo shown |
| Mouse wheel, + − 0 | In the viewer: zoom in, zoom out, fit |
| Y, N, S | People's questions: yes, no, skip |
| Escape | Close, clear the choice, or leave sorting |

Enter never confirms a dialog that deletes something; that always takes a click.

Sortr keeps its database and settings in `%LOCALAPPDATA%\Sortr`. Deleting that folder starts
Sortr fresh; your photos aren't touched.

### Offline

Sortr for Windows has no network code. Images are read with Coil 3 without its network module,
and the build task `:desktop:verifyNoNetworkLibraries` fails the build if an HTTP client, a cloud
SDK or Coil's network module ever reaches the app. The libraries it does ship are listed in
`desktop/build/reports/libraries.txt`.

### The vault on Windows

The phone's vault key lives in Android's Keystore, which a PC doesn't have, so the PC vault is
opened with a password instead. The password goes through PBKDF2-HMAC-SHA256 (600,000 rounds)
to unlock a random 32-byte vault key, kept in `%LOCALAPPDATA%\Sortr\vault\key.bin`. Every
photo gets its own random key, stored in the database locked with the vault key, and the photo
and its thumbnail are written with AES-256-GCM in the phone's vault-file layout (`.svf` and
`.svt`). Pictures are only ever decrypted into memory. The password itself is never stored,
and there's no way back in without it. File names and dates stay readable in the database, as
on the phone. Deleting a file on an SSD doesn't overwrite it, so an original that was deleted
after going into the vault may still be recoverable with special tools until Windows reuses
that space.

### Faces on Windows

ML Kit only runs on Android, so the PC uses OpenCV (the `org.openpnp:opencv` 4.9.0 build from
Maven Central) with two models from OpenCV's own model zoo on Hugging Face, both pinned to a
commit and checked against a SHA-256 when the build downloads them:

- **Finding faces:** YuNet (`face_detection_yunet_2023mar.onnx`, MIT licence), with the five
  landmarks used for the head-angle checks.
- **Describing faces:** SFace (`face_recognition_sface_2021dec.onnx`, Apache 2.0), which turns
  each aligned face into 128 numbers.

The models and OpenCV's library for the PC's system go into the app folder at build time, so
nothing is fetched while Sortr runs. The grouping itself (quality checks, looks, Unsorted,
questions, the weekly regroup) is the phone's code from `:domain`. On 4,275 faces of 1,664
people from the public LFW set, the default strictness (0.52 on SFace's scale) put 99.7% of
grouped faces with the right person; the slider goes from 0.40 to 0.65. Face pictures on the
People pages are cut from the photo and kept in memory only. If OpenCV or a model can't be
loaded, People says so and everything else works as before.

### Not in the Windows version

- The image model, so similar photos are found by their outline only.

## Private vault

Swiping up moves a photo into an encrypted vault inside the app.

- **First use.** The first swipe up asks you to set up the vault. Setup warns that uninstalling
  Sortr deletes the vault, then asks for a 4 to 12 digit PIN.
- **Encryption.** Each photo gets its own random AES-256 key and is encrypted with AES-GCM
  into the app's private storage (`no_backup/vault/`). The per-photo key is itself encrypted
  by a master key held in the Android Keystore, which can't be copied off the phone. A small
  encrypted thumbnail is stored too, so the grid opens quickly.
- **Verification before removal.** After encrypting, Sortr decrypts the copy and compares
  SHA-256 hashes. Only verified photos are offered for removal from the gallery, in one batch
  behind Android's confirmation dialog. If you tap Deny, the originals stay where they are and a
  reminder appears on Home.
- **Unlocking.** Fingerprint (strong biometrics only), with the PIN as a fallback. The PIN
  is stored only as an HMAC made with another Keystore key. After 5 wrong PINs there is a wait,
  starting at 30 seconds and doubling up to 15 minutes.
- **Privacy on screen.** Vault screens block screenshots and screen recording, and Sortr's
  preview in the recent apps list goes blank. The vault locks whenever Sortr leaves the screen,
  except for a trip to the file picker for a vault backup when you're back within 2 minutes.
- **Memory only.** Photos are decrypted into memory for viewing, through a separate image
  loader with no disk cache, which is cleared when the vault locks. Nothing decrypted is
  written to disk.
- **Restore** puts the photo back in the album it came from (or `Pictures/Sortr` when Android
  doesn't allow that folder, or for photos imported from a backup) and removes it from the
  vault. If the original never left the gallery, it simply stops being private; no second copy
  is made. **Delete** removes it permanently, after a confirmation.
- **Undo** works on a swipe up until the original has been removed from the gallery.
- **Sharing in.** In any app's share sheet, **Sortr vault** encrypts the shared photos straight
  into the vault (once the vault is set up). Only content addresses from other apps are
  accepted, photos already in the vault are skipped, and the original stays in the app it came
  from, since Sortr can't delete other apps' files.

### Backups

Settings has **Export vault backup** and **Import vault backup**. Both ask for the vault PIN
or fingerprint first.

- Because the Keystore key can't leave the phone, a backup is encrypted with a separate backup
  password you choose (at least 8 characters). The key is derived with PBKDF2-HMAC-SHA256 at
  600,000 iterations.
- File format: a `SORTRBAK` header, then AES-GCM chunks. Each chunk is authenticated together
  with the header and its position, so tampering, reordering or truncation is detected.
- Import skips photos already in the vault, matched by SHA-256. A wrong password, a damaged
  file and a file that isn't a backup each get their own message.
- **There is no way to recover a backup if the password is forgotten.**

## Face model

Face grouping needs a MobileFaceNet model that you supply. It is not committed to git.

- **File:** `app/src/main/assets/models/mobilefacenet.tflite` (exactly this name).
- **Input:** float32 tensor `[N, S, S, 3]`, RGB, values scaled as `(value − 127.5) / 128`
  (about −1 to 1). A uint8 `[N, S, S, 3]` input also works. S is read from the file and is
  usually 112. With N > 1, only the first slot is used.
- **Output:** float32 `[N, D]`, D between 64 and 2048 (usually 128 or 192). Sortr
  L2-normalises it.
- **Tested with:** the 5,233,552-byte `mobilefacenet.tflite` from
  [MCarlomagno/FaceRecognitionAuth](https://github.com/MCarlomagno/FaceRecognitionAuth)
  (input `[1, 112, 112, 3]`, output `[1, 192]`). The log line
  `Face model loaded: input 112×112, embedding 192` confirms it was read.

If the file is missing, or its shapes don't fit the rules above, the app still works with face
grouping turned off. Home and Settings explain why.

## Face grouping

- **Scanning** runs as a WorkManager job, after the similar/blurry check, in batches of 16
  photos, newest first. It shows a progress notification and also appears on Home as "Finding
  people… x of y". Progress is
  saved after every batch, so the job carries on where it stopped after being interrupted, and
  later runs only scan new or edited photos. There's an optional "Scan only while charging"
  setting, and the job always waits if the battery is low.
- **On battery** the scan runs while you use Sortr, and for a minute after you leave it, so a
  few new photos are always finished. Then it pauses, and carries on by itself the next time
  the phone is charging, or when you open Sortr again. A first scan of a big library is hours of
  hard work, which belongs on the charger. Everything else heavy (the weekly regroup, face
  pictures, the weekly backup) only ever runs while charging.
- **Face pictures** on the People screens are cut straight from the photo file: only the square
  around the face is decoded, then kept as a small JPEG (320 px) in the app's private cache, so
  later visits are instant. The cache is capped at 100 MB. Pictures of a photo are deleted as
  soon as it goes into the vault, and the background job removes pictures of faces that can no
  longer be shown (Trash, vault, deleted or edited photos).
- **Per photo:** decode a copy at most 1280 px on its longest side (EXIF rotation applied),
  detect faces with ML Kit's bundled model (landmarks on), drop duplicate detections of the
  same face, and skip faces under 80 px or with the head turned too far (yaw over 40°, pitch
  over 30°, roll over 45°). Each face is rotated and scaled so the eyes land on the standard
  112×112 ArcFace positions, then embedded with MobileFaceNet.
- **Include small faces** (Settings → People, off by default): photos where the first look found
  two or more faces are looked at again in a 1920 px copy, down to 48 px faces, so people at
  the back of group photos are grouped too. Faces that overlap one already found are skipped.
  It's slower, so it runs after the normal scan; turning it off stops it, and turning it on
  again carries on where it left off.
- **Quality gate:** a face is "weak" when it's small (under 112 px), turned (yaw or pitch over
  20°), or blurry: the variance of the Laplacian on the 112 px face picture, divided by the
  variance of its brightness (so a dark face isn't mistaken for a blurry one), below 0.08.
  Weak faces can join a person but never start one or shape their looks.
- **Looks:** besides the average of all their faces, each person keeps up to 5 "looks" built
  from their clear faces only (faces at least 0.75 alike share a look): an angle, an age,
  glasses or not. A face is compared with the average and with every look that has at least
  two faces, and the best match counts. A single odd face can't pull strangers in.
- **Grouping:** at or above the threshold (0.60 by default, set by "Grouping strictness" in
  Settings) a face joins the closest person, whose average and looks are updated. Within 0.08
  below the threshold it goes to Unsorted faces instead of being guessed. Clearly below, a
  clear face starts a new person.
- **Weekly regroup:** about once a week, after the scan and while charging, every face is
  grouped again from scratch in two passes: the first groups them, oldest first; the second
  moves each face to the person it matches best once everyone is complete. That removes the
  small effect the scanning order had. People you named, merged, hid, corrected or answered
  questions about stay as they are.
- **Quick questions** (on People, when there are any): "Is this Sara?" about unsorted faces
  that came within 0.16 of matching someone, and "Same person?" about two people within 0.08
  of looking like one, closest calls first, at most 5 about the same person at a time. Yes adds
  the face (or merges the two, keeping the named one); No stops that face being matched to
  them (or never asks about those two again). Skip passes for now.
- **People** show up once they have a name or at least two faces. One-off faces of unnamed
  people are listed under Unsorted faces.
- **Editing:** rename, merge (from the person page, or long-press several people in the grid),
  hide, "Not them" for wrong faces (they're never matched to that person again), and
  grouping faces from Unsorted into a new or existing person. People you've edited are kept as
  they are when the strictness changes; everyone else is regrouped from the stored embeddings,
  without scanning photos again. **Rescan all faces** starts over from scratch.
- **Videos:** the same steps on the three stills used for similar videos. Someone seen in more
  than one still counts once, with their clearest face, so a person's page lists each video
  once. Their face picture is cut from the same still again when it's needed.
- **Privacy:** faces in photos that are in the vault or the Trash are never shown or counted,
  and those photos aren't scanned.

## Browsing and cleaning up

Home starts with a card showing how much is left to sort, how much is done, and a **Start
sorting** button. A short to-do list appears under it only when something needs you: allowing
full photo or video access, removing vault originals from the gallery, or including WhatsApp's
hidden media (this one can be dismissed). Then, when there's something to show, today's
**daily goal** with your streak, and **On this day**: photos taken on today's date in earlier
years, as their own session. Below that:

Tiles and rows that stand for a group of photos (Blurry, Plain, Videos, Large files, Categories, a year
or month, an app, On this day, Screenshots, WhatsApp's parts) open that group's photos first:
everything in it, sorted or not, with a **Sort these photos** button. Tapping a photo there opens
it full screen; **Select** (or holding one and dragging) picks photos to share, move or delete.

- **Browse.** Tiles with a count each:
  - **By date:** years, each opening into months. Every year and month can be sorted on its own.
  - **Albums:** every folder with photos or videos.
  - **Duplicates:** exact copies of the same photo or video.
  - **Similar:** groups of near-identical photos.
  - **Blurry:** photos that look out of focus or shaken.
  - **Plain:** photos with almost nothing in them: a clear sky, a white wall, a dark night.
  - **Videos.**
  - **Large files:** 5 MB and over, largest first.
  - **Categories:** documents, receipts, memes, food and pets.
  - **Search:** find photos by the words in them.
- **Custom session.** Mix a type (photos or videos), a year and month, any albums and a
  minimum size. The button shows how many items match before you start.
- **People.** The people with the most photos, and a shortcut to Unsorted faces.
- **From apps.** Camera, Screenshots, Screen recordings, WhatsApp, Snapchat, Telegram,
  Instagram, Messenger/Facebook, TikTok and Downloads, recognised by their folder names. Only
  the ones you have show up. Tapping one starts a session; WhatsApp and Screenshots open their
  own pages.
- **Library.** Trash, the private vault, **Recent** (decisions you can undo) and **Stats**: how
  much you've sorted, space freed, every kind of decision, and photos per year.

### Exact duplicates

A photo or video saved twice (from WhatsApp, say) is byte-for-byte the same file. To find those
without reading the whole library, Sortr first looks for files with exactly the same size, and
only fingerprints those: SHA-256 of the whole file up to 32 MB, or of the size and three 1 MB
samples (start, middle, end) for bigger files. Files with the same size and fingerprint form a
group. The copy to keep is the one you already kept, else one the gallery can see, else one in
the camera folder, else the oldest; each copy is labelled with its album, and you can tap another
to keep it instead. **Keep one, trash N**, **Clean up all groups** and **Review one by one**
work like the Similar screen, with Undo.

### Screenshots

Screenshots are found by folder ("Screenshots" anywhere in the path) or by file name
("Screenshot…", "Screen shot…"), so ones saved in Downloads or elsewhere count too. The
Screenshots page has sessions for all of them and for those **older than 30 days**, and **Put
them all in "Screenshots"**: every screenshot outside the main screenshot album (the biggest one
Android lets apps move into, or `Pictures/Screenshots`) is moved there, after one confirmation.

### Categories and search

After the other checks, a background step reads each photo once with ML Kit's on-device image
labelling and text recognition (newest first, on a copy at most 1600 px wide):

- **Food** and **Pets** come from confident image labels.
- **Receipts** have receipt words (total, tax, cash…) and several prices; **Documents** have a
  lot of text; **Memes** are pictures with a few lines of text that came from a chat or social
  app. Screenshots are never put in these three.
- The text is kept in a full-text index, so **Search** finds photos by any word in them, as you
  type ("addr" finds "address"). Search results can be sorted as a session.
- Text read from a photo is deleted when the photo goes into the vault, and with the photo.
- **Correcting a category.** On a category page, select the photos that don't belong and tap
  **Remove from <category>**. They leave it, and Sortr remembers the correction. Other photos in
  that category that look very much like a corrected one (content 0.90 or more, so mostly copies
  and bursts of it) leave with them, and a note says how many. New photos that look like a
  corrected one are kept out of the category when they're read. Nothing is trained: it's a
  check against the corrected photos, stored in the `category_corrections` table.
- **More like this.** Open a photo from Home's pages, a category or an album and tap the
  **More like this** button (a picture with a magnifier) at the top. A page opens with that
  photo first and up to 120 others whose content is closest to it, most alike first, so a
  receipt brings up your other receipts and a cat photo your other cat photos. Photos scoring
  under 0.5 are left out. **Sort these photos** starts a session with exactly that list. A photo
  that hasn't been read by the image model yet shows an empty page with a note.

### Recently sorted

**Recent** in the Library lists every keep, delete, private and skip decision from the last 30
days, grouped by day, with a badge for what was decided and a filter. Select photos (tap, or
hold and drag) and tap **Undo** to put them back as they were, in any order and long after the
session. A photo only shows its latest decision, and only while that decision still holds.
Vault photos can be taken back only while their original is still in the gallery.

### Daily goal and reminder

**Settings → Daily goal** sets a goal of 25, 50, 100 or 200 a day. Keep, Delete and Private
count; skips don't. Home shows today's progress and how many days in a row you reached the goal
(the streak survives until the end of the day). An optional **Reminder** at a time you choose
sends one gentle notification, only if the goal isn't reached yet and there's something left to
sort; tapping it opens a session.

### GF mode

A hidden second way to sort. **Settings → About**: tap the version row 7 times and a **GF mode**
section appears (7 more taps hide it again and turn it off). Switch it on, and the swipe-setup
button (sliders) in every sorting session's top bar offers **GF**, which swaps the swipes:

| Swipe | GF mode |
|---|---|
| Right | **GF.** Kept, and sorted into the **My GF** album (`Pictures/My GF`). |
| Left | **General.** Kept where it is. |
| Up | **Delete.** Goes to Sortr's Trash, like a normal left swipe. |
| Down | **Where to…** Pick an album (or make a new one); the photo is sorted into it. |

Android asks before each move, so moves wait instead of interrupting every swipe: a bar shows
"N waiting to move · Move now", and when the session ends they all move with one confirmation
(photos in other apps' folders, like WhatsApp's, are copied and their originals removed after a
second confirmation, as with any move). Anything still waiting shows on Home. Undo takes a
photo's move back too. The mode you used last is remembered.

### Quick clean

**Home → Quick clean** starts a session with up to 200 photos most worth deleting, from every
source at once: extra copies of exact duplicates, the blurriest photos, screenshots older than
30 days, videos of 20 MB or more, the weaker shots of similar groups, and WhatsApp media older
than 30 days. They're ordered by space saved times how sure Sortr is (an exact copy is surest),
and each card shows a small chip saying why it's there. The Home row shows roughly how much
space they take. Anything you already decided on is left out.

### Swipe setups

**Settings → Swipe setups** lets you make up to 8 of your own sets of swipes. Give each a name
and a colour, then pick what right, left, up and down do: Keep, Delete, Private, Skip,
**Favorite** (keep and mark as a favorite in Android), **Move to album** (one album you choose,
or a new one) or **Where to…** (pick an album each time). A new setup is used straight away. In
a session, the sliders button in the top bar switches between Normal, your setups and GF mode
(if it's on); the setup's name shows under the title in its colour, and the buttons under the
card are labelled with the album names. Moves wait in the "N waiting to move" bar and go
together with one Android confirmation, like GF mode's. Undo takes back a move or a favorite.
Setups are kept in the app's settings; deleting one doesn't touch any photo or album.

### Home screen widget

The **Left to sort** widget (2×2, resizable) shows how much is left, today's goal, and a
**Start** button that opens a session straight away. It updates while Sortr runs, and Android
refreshes it every 30 minutes otherwise.

### Saving your sorting progress

**Settings → Sorting progress → Save** writes a small JSON file with which photos you kept,
skipped or put in the Trash, matched by album, file name and size (gallery ids don't survive a
reinstall). **Restore** applies it to photos that are still waiting to be sorted; decisions you
already made on this phone win. The vault isn't part of this file; it has its own encrypted
backup.

The file also holds **named people** and a few settings (daily goal, reminder time, rapid mode).
Each face is saved as its photo plus the centre of the face box, since face ids don't survive a
reinstall. After a restore, every face the scan has already found is given its name again at
once. People whose photos aren't scanned yet wait in a small file, and are named as the face
scan reaches them. Settings that are already set on this phone aren't overwritten. Files saved
by older versions still restore.

**Automatic backup** (the switch under Sorting progress) asks for a folder, writes the first
copy straight away, then writes a new one once a week while charging. Only the 4 newest
`sortr-progress-auto-<date>.json` files are kept; files you saved by hand are never touched.
**Back up now** writes today's copy at once. If the folder is deleted or the permission is lost,
the row says so; tap it to choose the folder again.

Home shows **Back up your vault** when the vault has photos and its last backup is more than a
month old (or there's none). Tapping it opens the vault backup; the × hides it for a month.

### Problem reports

If Sortr closes by itself, or something fails in the background, a short report is written to
the app's private storage: app and Android version, phone model and where it failed. File paths
and names are blanked out and nothing from a photo is included. The newest 10 are kept.
**Settings → About → Problem reports** shows the count and the newest one, and lets you
**Share** them (through any app you pick) or **Delete** them. Nothing is sent on its own.

The version in Settings → About comes from `sortr.versionName` and `sortr.versionCode` in
`gradle.properties`; the code goes up by one for every build sent to the phone.

### Similar, blurry and plain photos

A background job checks every photo once, newest first, in batches of 48, working on 2 to 4
photos at a time (half the phone's cores). It shares the
notification and the charging setting with the face scan, and runs even without the face model.

- **Similar** uses two signals:
  - A 64-bit difference hash (dHash) of a 9×8 greyscale thumbnail, for copies. Photos whose
    hashes differ in 6 bits or fewer are candidates. Splitting each hash into 7 parts finds the
    matches without comparing every pair (see [Performance](#performance)).
  - **What's in the photo**, from a small image model that runs on the phone (Google's
    MobileNet-V3 image embedder, see [Image model](#image-model)). It turns each photo into 256
    numbers; photos of the same scene or the same kind of thing get numbers that point the same
    way, and Sortr measures how close two photos are from 0 (unrelated) to 1 (the same).
  - A hash match counts as a copy only if the content is also close (0.75 or more). Resized,
    recompressed, lightly edited and blurred copies stay together, while pictures that only share
    a layout, like the same drawing in different colours, are often kept apart.
  - Photos taken **within 5 minutes** of each other whose content is very close (0.85 or more)
    are grouped too, even when their hashes differ: a burst where the subject moved, or the same
    view shot twice.
  - Photos the model hasn't read yet are grouped by hash alone, as before.
- **Reading what's in each photo** is a background step after the similar/blurry check. It works
  on a 224×224 copy of the whole photo, 32 photos per batch, newest first, and stores 256 bytes per
  photo (about 13 MB for 50,000 photos). After the update that brought it, every photo is read
  once; Similar improves as it goes.
- In each group Sortr stars the **best shot**. A smaller copy (more than 10% fewer pixels)
  never wins. Among the full-size ones, each gets a score: sharpness (45%, on a log scale
  against the sharpest in the group), faces (35%: eyes open counts more than a smile, and one
  person blinking pulls a group photo down) and exposure (20%: not too dark, not blown out).
  Without faces in the group it's 75% sharpness and 25% exposure. Ties go to the most pixels,
  the largest file, then the oldest. Tap the circle on another photo to keep that one instead;
  the star stays on Sortr's pick.
- Faces are read with ML Kit's bundled face detector (eyes-open and smiling chances), only for
  photos that are in a group of similar photos, after the similar check. It works without the
  face-grouping model. **Keep best, trash
  N** sends the others to the Trash, with Undo. **Keep all** marks the group as not duplicates.
  **Clean up all groups** does every group at once, after a confirmation.
- **Blurry** works on a greyscale copy at most 512 px wide, cut into a 4×4 grid. Each tile gets
  the variance of the Laplacian (an edge filter), and the photo's score is the average of its
  two sharpest tiles, so a sharp subject on a soft background isn't called blurry. Below 100
  counts as blurry.
- **Shake** smears a photo in one direction. Sortr compares the edge strength left–right with
  up–down (and the two diagonals). When one direction has far less than the other, and the
  photo's broad shapes aren't that one-sided themselves (blinds and stripes are), the score is
  lowered, so shaken photos show up under Blurry even when the edges across the shake are sharp.
- **Plain** is measured separately: the share of the photo with visible edges, on the 512 px
  copy and on a copy 8 times smaller. A blurry photo still has shapes on the small copy; a clear
  sky, a white wall or a dark night has almost nothing at either size. Under 1% is plain, and
  plain photos are never listed as blurry.
- The thresholds were tuned with the model itself on test pictures (public-domain photos from
  scikit-image and matplotlib, plus made-up receipts and phone screenshots):

  | Pictures compared | Content score |
  |---|---|
  | A photo against a shifted, turned or relit copy of itself | 0.82 to 0.99 |
  | A photo against a heavily recompressed or 15% zoomed copy | 0.75 to 0.99 |
  | A photo against a 30% zoomed or heavily blurred copy | 0.43 to 0.99, mostly above 0.7 |
  | Two unrelated photos | −0.2 to 0.26 (two grey ground textures: 0.83) |
  | The same drawing in different colours | 0.46 to 0.91 |
  | Two different receipts, or two different screenshots | 0.25 to 0.97, half above 0.5 |

  The model's numbers are spread around zero, so unrelated photos already score near 0 and no
  extra correction is needed.
- After the update that brought the Plain group, every photo is checked again in the
  background. Similar groups stay as they were while that runs.
- While checking, Sortr also reads the date stored in the photo itself. MediaStore leaves the
  date empty for photos whose camera didn't record a time zone, and those photos would
  otherwise be filed under the day they were added to the phone.
- **Videos** are checked after the photos, 8 at a time: Android's own decoder gives three stills
  (at 10%, 50% and 90% of the way through), and each gets the same dHash. Two videos are
  similar when their lengths are within 10% of each other and all three stills match (10
  differing bits or fewer). They appear in Similar like photos, with the biggest or sharpest
  copy marked best.

### Albums

- Sort the album list by most items, largest, name, most recent, or **by year** (albums grouped
  under the year of their newest item).
- **Merge:** tap Select (or hold an album and drag across others), choose two or more albums,
  tap Merge, and pick one of them or create a new album.
- In an album, photos are grouped by year. **Sort this album** starts a session. **Select** (or
  hold a photo and drag across others) opens a toolbar with **Share**, **Move to…** and
  **Delete** (to Sortr's Trash, with Undo). While selecting, each year has its own Select
  button. **⋯ → Rename** renames the album; **⋯ → Organize by year** moves everything into one
  album per year ("Trip 2023", "Trip 2024", …) in `Pictures/`.
- Android shows one "Allow Sortr to modify N photos?" dialog per move, covering up to 1,000
  items. Nothing moves if you tap Deny.
- A move normally only changes the folder. The photo, its review status, its faces and its
  similar/blurry results stay the same.
- Android refuses to move some files, most often ones that belong to another app's folder
  under `Android/media` (WhatsApp's). Sortr then copies them into the new album, keeping their
  date and review status, and asks once to remove the originals: Android's dialog for gallery
  items, Sortr's own for hidden WhatsApp files. If you say no, the copies are removed again, so
  nothing ends up twice. Copies get their faces and similar/blurry check redone in the
  background.
- Android only allows moving into folders under `DCIM/` or `Pictures/`. Other albums, like
  Downloads or WhatsApp's, can be moved *from* but not *into*, and the picker shows them greyed
  out. New albums go in `Pictures/`.

### Selecting and sharing

- Tapping a photo always opens it. To pick photos, tap **Select** first, or hold one and drag.
  While picking, taps add or remove photos; **Cancel** ends it. This works the same in albums,
  browse pages, the Trash, Recent, a person's page and Unsorted faces (where tapping a face opens
  its photo). On the Duplicates screens, tap the circle in a photo's corner to keep that copy.
- Wherever you can select photos (albums, the album list, the Trash, a person's page, Unsorted
  faces), you can hold one and drag across others to select the whole run. Near the top or
  bottom edge the grid scrolls by itself. Starting on a selected photo unselects instead.
- **Share** is in every selection toolbar and in the full-screen viewer. It opens Android's
  share sheet and gives the chosen app temporary read access to just those items. Vault photos
  can't be shared, because that would mean writing a decrypted copy to disk.
- The full-screen viewer shows "3 / 12" at the top; swipe sideways for the next photo.
- **Favorites.** The heart in the viewer, or **Favorite** in a browse selection, marks photos as
  favorites in Android itself, so gallery apps see them too (Android may ask first). Favorites
  get a small heart in grids and their own page, opened from Home. **Unfavorite** appears when
  everything selected is already a favorite.
- **Tidy empty folders.** Android keeps a folder after everything is moved out of it. When
  Sortr has emptied folders (moving, merging or renaming albums), Albums shows **"N empty
  folders left behind"**. Tapping it asks once for access to `Pictures` or `DCIM` through
  Android's folder picker, lists the folders and asks before removing them. Only folders Sortr
  emptied itself, and only ones with nothing at all left in them (not even a hidden file), are
  removed; Camera and Screenshots folders always stay.
- On a person's page or in Unsorted faces, selected faces can be grouped (**Not them**, **Add
  to person**, **New person**), their photos moved with **Move to…** (an existing album or a new
  one), opened with **View**, shared, or sent to the Trash with **Delete** (with Undo).
- To move everything of a person: **⋯ → Move all photos to an album** on their page, or select
  one or more people in the People grid and tap **Move to…**. Moves work as in albums, including
  the copy fallback; photos in the Trash or the vault stay where they are.
- When a toolbar has more than five actions, the last ones are under **More**.
- **Try again** in Unsorted faces regroups them with the current strictness. Faces you've
  marked "Not them" stay away from that person.

### WhatsApp media

WhatsApp keeps its photos and videos in `Android/media/com.whatsapp/WhatsApp/Media`. Received
ones are in the gallery, but the `Sent` and `Private` folders contain a `.nomedia` file, so
Android hides them from every gallery app.

- **Including them.** Tap **Choose folder** on Home's "Sort all your WhatsApp media" row, or
  **Include hidden WhatsApp media** in Settings → WhatsApp. Android's folder picker opens straight on WhatsApp's Media folder; tap **Use this
  folder**, then **Allow**. WhatsApp Business works the same way. Sortr only gets access to that
  one folder, and you can remove it in Settings at any time.
- **What's added.** Images and videos in "WhatsApp Images" and "WhatsApp Video", including
  their Sent and Private folders. Voice notes, documents, stickers and backups are ignored. The
  folder is re-read with every gallery sync.
- **WhatsApp page.** WhatsApp under From apps opens a page with Photos, Videos, Sent and Private
  chats, each starting a session, plus the included folders.
- **Deleting hidden items.** Android's delete confirmation only accepts gallery items and
  refuses these files. So when the Trash holds hidden WhatsApp items, Sortr asks with its own
  dialog ("Delete N hidden WhatsApp items?") after Android's. Nothing is deleted without one of
  the two.
- Otherwise hidden items work like any others: sessions, Trash, vault, albums, faces, Share.

### Videos

Videos appear in sessions, albums and the date and app groupings, with a play symbol and their
length. Tapping a video plays it full screen with Sortr's own player: tap to show the controls,
then play or pause, drag the bar to jump around, or mute. You can keep, skip or trash them; the
vault is photos only for now. Near-identical videos show up in **Similar**, and people found in
videos show up in **People** (see below).

**Shrink.** Select videos on the Videos or Large files page and tap **Shrink**. Pick "1080p,
good" or "720p, smaller"; each shows roughly how much space it saves. Sortr makes a smaller copy
next to each video, in the same album and with the same date, on the phone's own video chip
(HEVC when the phone has it). A notification shows progress and has a Cancel button; on battery
Sortr warns you first. HDR videos and videos that are already small are left alone.
The originals stay until you've checked the copies: Home shows "smaller video copies are ready",
and the **Smaller copies** page lets you play each copy, then **Move originals to Trash** (through
Android's dialog, so they can come back for 30 days) or **Keep the originals too**. Everything
happens on the phone; the video library Sortr uses only reads and writes local files.

### Places

Home → **Places** lists the countries your photos and videos were taken in, each with its
cities and photo counts; tap one to browse those photos, with **Sort these photos** as
everywhere else. The first visit asks for Android's "photo location" permission (Android hides
locations from apps without it), then Sortr reads the location saved in each file in the
background, alongside the rest of the scan.

Place names come from a list of about 32,000 towns and cities bundled in the app (GeoNames'
"cities with over 15,000 people", CC BY 4.0, credited in Settings → About), so no map service or
internet is used. A photo gets the city it was taken in, or the nearest one within 50 km (big
cities count as reaching further from their centre, so the Eiffel Tower is in Paris, not the
suburb next door); further out it's filed under just the country ("Elsewhere in Jordan"), and
over open sea it gets no place. Country names come from Android's own translations; city names
are in Arabic in the Arabic UI where GeoNames has one. The place shows under a photo in the
full-screen viewer, and **Search** finds photos by city or country name in English or Arabic
("Paris", "عمان").

**Share without location.** When a photo or video you're sharing has a location, Sortr asks
whether to **Leave out location**. Sortr then shares a copy without it, made in its private cache
and deleted the next time the app starts: photos lose their GPS tags (HEIC photos are shared as a
JPEG, since their tags can't be edited), and videos have their location blanked, the same way
Android hides it from apps. Each copy is checked, and one that still has a location isn't sent.
The original keeps its location.

## Look and feel

The design follows iOS: a light grey page with white rounded cards (black and dark grey in dark
mode), large titles that shrink into the bar as you scroll, one blue accent, grouped lists with
coloured icon badges, and round buttons on the swipe screen. Screens slide in from the side, and
Android's back swipe previews the screen underneath. In the full-screen viewer, drag a photo
down to close it. The app icon is a white check on purple. The building blocks live in
`app/src/main/kotlin/com/sortr/app/ui/design`.

## Arabic and right-to-left

Sortr is translated into Arabic (`app/src/main/res/values-ar/strings.xml`), with all six Arabic
plural forms. It follows the phone's language; on Android 13+ you can also pick Arabic for
Sortr alone in **Settings → Apps → Sortr → Language**. Layouts mirror: lists, arrows, tiles and
the vault screens flip, numbers and dates use Arabic-Indic digits, and the swipe buttons stay in
their physical left/right positions on purpose. Hashes and other values that must stay the same
in every language are always written with ASCII digits. (Large text uses no custom letter
spacing, because Android doesn't apply it to Arabic script.) New English text goes in
`values/strings.xml`, with its Arabic next to it in `values-ar`.

## Performance

Measured on the x86_64 emulator (debug build, so slower than the phone) with **30,700 real
files**: 27,851 generated photos (dates from 2014 to 2026, 43 albums, Camera, Downloads,
screenshots, exact and near copies) plus 3,000 hidden WhatsApp ones. The generator is
`build/devtools/big_library.py`.

| What | Result |
|---|---|
| First gallery sync, 27,851 new photos | 17.8 s, once |
| Later syncs (nothing changed) | 0.6 s at app start, about 0.1 s after a change while open |
| Hidden WhatsApp folder, 3,000 new files | 2.5 s |
| Similar/blurry check | about 90 photos per second |
| Face scan | about 11 photos per second, so 30,000 in under an hour |
| Reading photos for categories and search | about 7 photos per second |
| Grouping similar photos, 30,700 photos | 0.2–0.6 s (was 95 s) |
| Home, album and date queries at 30,700 photos | 4–33 ms each |
| Starting a session of 30,681 photos | first card after about 1 s (was 3.3 s) |
| Opening a 12,000-photo album | about 0.9 s |
| People list at 60,000 faces / 400 people (inflated database) | 0.12 s |

How it stays fast:

- **Gallery sync reads only changes.** Android numbers every gallery change, so a sync reads the
  items changed since last time plus a cheap list of ids (to notice deletions). The whole gallery
  is read on the first sync, after a permission or storage change, with "Select photos" access,
  if the database has items missing, and at least once a day.
- **Similar photos** are grouped by splitting each 64-bit fingerprint into 7 parts: two photos
  within 6 bits of each other always match exactly in one part, so only photos sharing a part
  are compared.
- **Sessions** load just the ids first, show the first 60 photos, and fill in the rest behind
  the first card.
- **Grids** (albums, browse pages, Trash) re-read the database at most twice a second while the
  background scan writes to it, and skip redrawing when nothing they show changed. Scrolling a
  12,000-photo album during a scan went from 12% to 7% slow frames (2% with the scan paused;
  the emulator draws in software, so its frames are slow anyway).
- **Similar counts and pages** are redone at most every 3 seconds during a scan, instead of
  waiting for a quiet moment that never came.
- **Face pictures** for the People screens are cut ahead of time after a scan, while charging
  (up to 3,000, about 40 MB), so People opens without blank squares.

## App size

Where the arm64 app's space goes. Everything except the code is the same in debug and release
builds; release builds shrink the code to a few MB.

| Part | Size |
|---|---|
| ML Kit and TensorFlow Lite native code (text reading 11.1 MB, shared ML Kit engine 11.0 MB, face detection 8.5 MB, TensorFlow Lite 4.5 MB) | 35.1 MB |
| Face recognition model (MobileFaceNet) | 5.2 MB |
| ML Kit face detection models | 2.9 MB |
| Image model for similar photos and More like this (MobileNet-V3 small) | 4.1 MB |
| Image labelling model (categories) | 2.1 MB (3.0 MB unpacked) |
| Text reading models (search) | 1.3 MB |
| Town and city list (Places) | 0.8 MB (1.5 MB unpacked) |
| Texts, layouts and icons | about 0.6 MB |

### Image model

Similar photos and **More like this** use Google's **MobileNet-V3 (small) image embedder**
(`app/src/main/assets/models/mobilenet_v3_small.tflite`, 4.1 MB), from the MediaPipe Image
Embedder page: <https://ai.google.dev/edge/mediapipe/solutions/vision/image_embedder>. It's
released by Google under the **Apache License 2.0**, ships inside the app, and runs with LiteRT
like the face model. It takes a 224×224 RGB picture with values from 0 to 1 and gives 1,024
numbers; a fixed random ±1 projection brings them down to 256, one signed byte each.

The native code and the models are what keep everything offline, so they stay. They're stored
uncompressed on purpose: Android then uses them straight from the app file instead of unpacking
a second copy on the phone, which saves more space than compressing would.

Trimmed:

- **ML Kit's face outline model** (1.0 MB): Sortr never asks for face outlines, only for the
  eyes, nose and mouth, so it's left out.
- **Library texts in other languages** (1.2 MB): the libraries Sortr uses ship their own texts in
  about 80 languages. Only English and Arabic are kept, the languages Sortr itself is in.

Leftover debug-only libraries: none. The preview and test helpers are only in debug builds.

## Project layout

```
domain/   Plain Kotlin: models, repository interfaces, swipe sessions, face maths, alignment
          and grouping, perceptual hash, blur score, duplicate grouping, session filters, album
          rules, PIN rules. No Android code; unit-tested on the PC.
data/     Room database, MediaStore access (photos and videos), gallery sync, album moves,
          settings (DataStore), vault crypto and storage, photo analysis, face detection (ML Kit)
          and embedding (LiteRT).
app/      Compose UI (design system in ui/design), ViewModels, navigation, dependency injection
          (Hilt), background scan worker.
desktop/  Sortr for Windows: Compose Multiplatform UI, folder scanning, Room database (SQLite),
          Recycle Bin, progress file, Windows installer settings. Uses domain/ as it is.
scripts/  env.ps1 for the local toolchain.
```

The database schemas are exported to `data/schemas/` and `desktop/schemas/` so future changes can be migrated without
losing data. `data/src/androidTest` tests every upgrade; `app/src/androidTest` holds the screen
tests.

## How it works

- **Gallery sync.** On launch, on resume, and whenever the gallery changes, Sortr compares
  MediaStore's photos and videos with its database. It adds new items, updates edited ones,
  follows items moved to another album, and removes rows for items deleted outside the app. It
  never touches rows of a type (photos or videos) it currently has no access to, so revoking
  permission can't wipe your progress. Included WhatsApp folders are read right after; if one
  can't be read, its items are left alone rather than removed.
- **Sessions.** A session is a snapshot: unreviewed items first, then previously skipped ones,
  newest first (blurriest first for Blurry, largest first for Large files). Each decision is
  saved immediately, so leaving halfway loses nothing.
- **Undo.** The last 50 decisions of the current session can be undone, one at a time, and
  any decision from the last 30 days from **Recent**.
- **Database upgrades.** Every new version of the database is reached by an automatic upgrade
  from the one before, so updating Sortr keeps your progress, people, vault and history. Tests
  upgrade each version to the next, and a database from the very first version, full of sample
  data, to the latest, and check nothing is lost.
- **Background checks.** One job, in this order: similar/blurry/plain check, exact-copy fingerprints,
  photo locations, what's in each photo (image model), eyes and smiles in similar photos (for the
  best shot), faces, then categories and text. It saves after every batch and carries on where it stopped.
- **Deleting.** Empty Trash asks Android for one confirmation covering every photo, then moves
  them into the **phone's own Trash**, where Android keeps them for 30 days before removing them
  for good. **Delete permanently instead** (or **Delete permanently** on selected photos) skips
  that and frees the space at once. If you tap Deny, nothing is deleted and the photos stay in
  Sortr's Trash. Sortr can't delete a gallery photo without that system confirmation. Hidden
  WhatsApp files are the one exception, since Android's dialog refuses them and its Trash can't
  hold them: they get Sortr's own confirmation and are deleted for good.
- **Restoring from Sortr's Trash** counts as keeping the photo: it won't come back in a session,
  and the decision shows in **Recent**, where Undo puts it back in the Trash.
- **Recently deleted.** Trash → **Recently deleted on this phone** lists everything in the
  phone's Trash (from any app), with the days left for each. **Restore** puts photos back in
  their albums and counts them as kept; **Delete permanently** removes them now. Both go through
  Android's dialog.

## Credits

- Place names: [GeoNames](https://www.geonames.org), licensed CC BY 4.0. Sortr carries a
  shortened copy of the list of towns of over 15,000 people, with their Arabic names. Credited in
  Settings → About.
- Image model: Google's MobileNet-V3 (small) image embedder from MediaPipe, Apache License 2.0.
  See [Image model](#image-model).
- Face detection, image labels and text reading: Google's ML Kit, with its models bundled in
  the app.
- Face model: a MobileFaceNet file you supply; it isn't part of this repository. See
  [Face model](#face-model).

## Known limitations

- Videos can't go in the vault yet.
- Places finds the nearest town with over 15,000 people, so a photo from a village shows the
  nearest bigger town, and a photo near a border can show the town across it. There's no map.
- Videos are checked from three stills each, so a clip that only shares a few seconds with
  another one (a trimmed copy, say) isn't found as similar, and a person seen only between those
  stills isn't found.
- Very dark photos have weak edges even when they're in focus, so a sharp but badly
  underexposed photo can show up under Blurry. Slightly soft or lightly shaken photos aren't
  flagged. Look before trashing.
- Similar photos need close content as well as a close outline, but the image model sees some
  recoloured drawings (a gift box in four colours, say) as the same thing, so those can still be
  grouped. Two photos of the same view taken within 5 minutes are grouped even when they're not
  copies, which is usually what you want for bursts. Check the group before cleaning up.
- A photo that hasn't been read by the image model yet (right after it's taken, or during the
  first scan after updating) is grouped by its outline alone until it has.
- The swipe screen's Undo covers the current session; older decisions are undone from Recent,
  which keeps 30 days.
- The fingerprint and PIN guard the vault screens, but they aren't part of the encryption key.
  This is so photos can be encrypted while you swipe, without a prompt each time. The vault
  protects against someone who picks up your unlocked phone. It doesn't protect against an
  attacker who can run their own code on a rooted phone.
- Vault photo names and dates are stored unencrypted in the app's private database. The photos
  and thumbnails themselves are encrypted.
- Vault photos imported from a backup are restored to `Pictures/Sortr`, since the backup doesn't
  record their album.
- With "Select photos" access (Android 14+), Sortr only knows about the photos you selected.
  If you deselect a photo, Sortr remembers your decision on it for 90 days, and puts it back if
  you select the photo again.
- Uninstalling Sortr deletes its review history and the vault. Export a vault backup first.
- Face grouping is only as good as the model. Very similar-looking people, babies, and photos
  years apart can be grouped wrongly or split. Use merge and "Not them" to correct it.
- Between weekly regroups, grouping is incremental, so the order photos are scanned in has a
  small effect. Changing the strictness regroups everyone except people you've edited.
- The first visit to a page with many faces still decodes each face once; after that they come
  from the cache.
- Faces smaller than 80 px in the 1280 px scan copy (about 6% of the photo's width) are ignored,
  so people in the far background of group photos aren't grouped, unless **Include small faces**
  is on. Even then, faces under 48 px in the 1920 px copy (about 2.5% of the width) and faces
  in photos where the first look found fewer than two people are skipped.
- ML Kit's native code makes the app large: about 50 MB for the arm64 release APK, about 110 MB
  for the universal one, and debug builds bigger still. See **App size**.
- Categories are best guesses from a general image model and the text in a photo. Memes in
  particular are guessed from short text in pictures from chat apps. Taking a wrong photo out
  of a category also takes out its close look-alikes, but not every photo of the same kind.
- More like this finds photos that look alike, not ones that mean the same: a receipt photo can
  bring up other paper documents, and a drawing other drawings.
- Text search finds text in Latin letters (English, French, Spanish…); ML Kit's bundled reader
  doesn't read Arabic script.
- Text read from photos is stored unencrypted in the app's private database, like the rest of
  the index. It's removed when a photo goes into the vault.
- The progress file is plain JSON with file names and decisions. Keep it somewhere private.
- When the app isn't running, the widget can be up to 30 minutes behind, and Android may send the
  reminder a little late to save battery.
- The progress bar counts photos in the Trash and the vault as sorted, until they're deleted or
  their originals removed; after that they're no longer part of the count.
- Android doesn't delete folders, so merging or renaming albums leaves empty folders behind
  (gallery apps don't show them).
- Hidden WhatsApp items are read through the folder permission, which is slower than the
  gallery, so a phone with many thousands of sent WhatsApp photos takes a little longer to sync.
- Photos copied by a move are new files, so other gallery apps may list them as recently added.

On Windows:

- HEIC photos need Microsoft's HEIF extension (most Windows 11 PCs have it). Without it, and for
  any other photo neither Java nor Windows can read, they show without a thumbnail and aren't
  checked for copies, similarity or blur. They can still be sorted, opened and deleted.
- Whether a photo came from a camera is read from the camera name in it; a photo edited by an
  app that removes it counts as not from a camera.
- Videos aren't checked for similarity, and play in Windows' own player.
- Similar photos are found by their outline alone, since the image model isn't on the PC.
- The swipe screen's Undo covers the current session; older decisions are undone from Recent,
  for 30 days.
- A path longer than Windows allows (about 260 characters, unless long paths are turned on in
  Windows) can fail to move or delete; Sortr says how many failed and leaves them in place.
