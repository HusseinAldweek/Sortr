# Testing Sortr on your Galaxy A35

A checklist that goes through every part of Sortr on your own phone, with your real photos. Each
line says what to do (→) and what you should see. Tick the box when it works. When something
doesn't, write the check's number (like **C4**) and what happened. A screenshot helps a lot.

You don't have to do it all at once. Each section stands on its own.

**Before you start**

- [ ] **0.1** Tell me your Android and One UI versions: Settings → About phone → Software
  information.
- [ ] **0.2** Install the new Sortr over the old one. Don't uninstall first → it installs as an
  update, and your vault, people and progress are still there.
- [ ] **0.3** Settings → About in Sortr → the version matches the one I gave you, e.g.
  "Version 1.0.0 (3)".
- [ ] **0.4** Settings → About → Problem reports → says "None". If it doesn't, tap it and
  **Share** the reports with me first.

---

## A. First open and permissions

- [ ] **A0** *(Only on the emulator or a phone that never had Sortr; never clear Sortr's data on
  your own phone, it deletes the vault.)* The first page explains the four swipes, the private
  vault, the Trash, Quick clean and that nothing leaves the phone, in English and in Arabic.
- [ ] **A1** If Android asks for photo and video access, choose **Allow all** → Home shows how many
  photos are left to sort, close to the number in Samsung Gallery.
- [ ] **A2** If you ever chose "Select photos" instead → Home shows a row asking for full
  access. Tapping it opens Android's choice again.
- [ ] **A3** Notifications: allow them when asked → while faces are found, a "Finding people…"
  notification shows.

## B. Sorting (the swipe screen)

- [ ] **B1** Home → **Start sorting** → a photo card appears straight away.
- [ ] **B2** Swipe right → the card flies away as **Keep**, and the next photo appears.
- [ ] **B3** Swipe left → **Delete** (goes to Sortr's Trash, not deleted yet).
- [ ] **B4** Swipe up on a photo → **Private** (vault). The first time, it asks you to set up the
  vault.
- [ ] **B5** Swipe down → **Skip**.
- [ ] **B6** Tap **Undo** a few times → the photos come back in reverse order.
- [ ] **B7** Use the round buttons at the bottom instead of swiping → same results.
- [ ] **B8** Tap a card → the photo opens full screen. Pinch to zoom, then drag down to close.
- [ ] **B9** A video card → shows a play symbol and its length. Tapping it plays the video.
- [ ] **B10** **Rapid mode**: tap the lightning button at the top → snackbar says it's on. Now
  short flicks sort instantly with no card animation, and a coloured badge flashes the choice.
  Do 20 fast flicks, then check Recent: 20 decisions, none missed and none doubled.
- [ ] **B11** Tap the lightning button again → back to normal cards. Settings → Sorting →
  Rapid mode shows the same on/off state.
- [ ] **B13** Home → **Quick clean** → each card has a small chip (Exact copy, Blurry, Old
  screenshot, Big video, Similar shot, Old WhatsApp). Swipe 20 cards, then check the Trash.
- [ ] **B14** Settings → Sorting → **Swipe setups** → **New setup**. Name "Test A", right →
  Move to album → New album "Test A", up → Favorite. Save.
- [ ] **B15** Start sorting → the title shows "Test A" in its colour and the right button is
  labelled "Test A". Swipe 5 photos right → "5 waiting to move" → **Move now** → one Android
  dialog → the 5 photos are in album Test A.
- [ ] **B16** Swipe one photo up (Favorite) → it's a favorite on Home. **Undo** → not a favorite
  any more. The sliders button → **Normal** → back to Keep/Delete/Private/Skip.
- [ ] **B12** A **motion photo** (Samsung's "Motion photo" setting) → shows as a normal photo,
  and keeping or deleting it works.

## C. Trash

- [ ] **C1** Library → Trash → the photos you swiped left are there.
- [ ] **C2** Select one → **Restore** → it's back in its album, counts as kept, and doesn't show
  up in sessions again. It's listed in **Recent**, where Undo puts it back in the Trash.
- [ ] **C3** **Empty Trash** → Android asks "Allow Sortr to move … to trash?" → tap **Allow** →
  the photos are gone from Samsung Gallery's albums, and Sortr says how much space will be freed.
- [ ] **C4** Empty the Trash again but tap **Deny** → nothing is deleted.
- [ ] **C5** Trash → **Recently deleted on this phone** → the photos from C3 are there, each with
  the days left. Select one → **Restore** → Android asks → it's back in its album.
- [ ] **C6** Open Samsung Gallery → Recycle bin → tell me whether the photos from C3 show there
  too.
- [ ] **C7** Put 1 photo in the Trash → **Delete permanently instead** → Sortr warns, then Android
  asks → the photo is gone for good (not in Recently deleted).

## D. Private vault

- [ ] **D1** Library → Private vault → asks for your fingerprint (or PIN) → the vault opens.
- [ ] **D2** After a swipe up, Sortr offers to remove the original from the gallery → Android
  asks → **Allow** → the photo is no longer in Samsung Gallery, but it is in the vault.
- [ ] **D3** Try to take a screenshot in the vault → Android refuses (or it's black).
- [ ] **D4** Open the recent apps view while the vault is open → Sortr's preview is blank.
- [ ] **D5** Leave Sortr and come back → the vault is locked again.
- [ ] **D6** Open a vault photo → **Restore** → it's back in its original album in Samsung
  Gallery.
- [ ] **D7** Wrong PIN 5 times → a wait starts (30 seconds).
- [ ] **D8** Settings → **Export vault backup** → choose a password and a place → a `.sortrvault`
  file appears there. **Keep this file safe**: it's the only way to get the vault back after an
  uninstall.
- [ ] **D9** In Samsung Gallery (or Files), share a photo → choose **Sortr vault** → it's added
  to the vault.
- [ ] **D10** Samsung's **Secure Folder**: if you use it, tell me whether Sortr inside or
  outside Secure Folder sees its photos. (It shouldn't see the other side's.)

## E. Browsing

- [ ] **E1** Home → Browse → **By date** → years, then months. Each opens its photos with a
  **Sort these photos** button.
- [ ] **E2** **Albums** → every album you have, including Camera, Screenshots and WhatsApp.
  Check that "Camera" and "DCIM" photos aren't split up or missing.
- [ ] **E3** **Duplicates** → groups of identical files. **Keep one, trash N** → the extra copies
  go to the Trash.
- [ ] **E4** **Similar** → near-identical photos grouped, the best shot starred. In a group of
  selfies taken in a row, the starred one has open eyes and is sharp. Tap the circle on another
  to keep it instead: the star stays put.
- [ ] **E4a** Take 3 photos of the same thing a few seconds apart, moving the phone a little
  between them, and photograph something unrelated → after the scan, the 3 are one group in
  **Similar** and the unrelated photo isn't in it. Then look through 10 groups: tell me any
  that don't make sense.
- [ ] **E4b** Get a second copy of a video, e.g. send it to yourself on WhatsApp, or Shrink it and
  keep the original → after the next scan, both are grouped in **Similar**.
- [ ] **E5** **Blurry** → out-of-focus and shaken photos. Plain skies and walls aren't there, and a
  portrait with a sharp face on a soft background isn't either. Look through 30: how many are wrong?
- [ ] **E5b** **Plain** → photos with almost nothing in them (sky, wall, dark night, pocket shots).
- [ ] **E6** **Videos**, **Large files** → open quickly, largest first for Large files.
- [ ] **E7** **Categories** → Documents, Receipts, Memes, Food, Pets look mostly right.
- [ ] **E7b** Open a category with a wrong photo in it → **Select** it → **Remove from
  <category>** → it leaves the page. If you have a near copy of it in the same category, that
  leaves too, and a note says so. Come back the next day: it hasn't returned.
- [ ] **E7c** Open a receipt (or any photo) → tap **More like this** at the top → a page with that
  photo first, then the photos most like it. For a receipt, most of them should be receipts or
  other papers. Try 3 different photos and tell me if the results make sense.
- [ ] **E7d** On the More like this page → **Sort these photos** → the session shows the same
  photos, in the same order.
- [ ] **E8** **Search** → type a word you know is written in a photo (a shop name, a sign) →
  that photo is found.
- [ ] **E9** **On this day** (on Home, when there are any) → photos from today's date in other
  years.
- [ ] **E10** **Screenshots** page → **Put them all in "Screenshots"** → one Android
  confirmation, then they're all in one album.
- [ ] **E11** Open a photo → tap the **heart** → Home shows **Favorites** → it's there. Open
  Samsung Gallery and tell me if it shows as a favorite there too.
- [ ] **E12** Open a long video → tap it → the controls show. Drag the bar, pause, mute. Press
  Home and come back → it's paused.
- [ ] **E13** **Videos** → **Select** one big video → **Shrink** → **1080p** → a notification shows
  progress, then "Done". The copy (name ending in `_small`) sits next to the original with the same
  date, and wasn't added to "left to sort".
- [ ] **E14** Home → **smaller video copies are ready** → play the copy → **Move originals to
  Trash** → allow Android's dialog → the page empties and the original is in Recently deleted.
- [ ] **E15** Try Shrink on an HDR video (newer phones film HDR by default) → it's skipped with a
  message, and nothing is made.
- [ ] **E16** Home → **Places** → **Allow** → "Reading locations…" counts down, then the countries
  you've been to appear, each with its cities. Check a few you know: right city, right country.
- [ ] **E17** Tap a city → its photos, with **Sort these photos**. Open one → the place shows under
  it. A photo from a village shows the nearest bigger town.
- [ ] **E18** **Search** for a city you've been to, in English and in Arabic → its photos appear.
- [ ] **E19** Open a photo with a place → **Share** → **Leave out location** → send it to yourself
  on WhatsApp as a document, save it, and check its details on the PC: no location. The original
  in your gallery still has it.

## F. Albums and moving

- [ ] **F1** Open an album → **Select** → pick 3 photos → **Move to…** → a new album → Android asks
  → **Allow** → they're in the new album in Samsung Gallery.
- [ ] **F2** Hold a photo and drag across others → they're all selected; near the bottom edge the
  grid scrolls by itself.
- [ ] **F3** Album **⋯ → Rename** → the folder has the new name in Samsung Gallery.
- [ ] **F4** Albums → Select → two albums → **Merge** → all photos end up in one album.
- [ ] **F5** Album **⋯ → Organize by year** → "Album 2023", "Album 2024"… appear.
- [ ] **F6** **Share** from a selection → Android's share sheet opens with those photos.
- [ ] **F7** After F4 (merge), Albums shows **"1 empty folder left behind"** → tap it → allow
  access to the folder (first time only: tap **Use this folder**, then **Allow**) → **Remove**
  → in My Files, the old folder is gone.

## G. People (faces)

- [ ] **G1** Leave Sortr scanning overnight on the charger → next morning, People shows groups of
  the same person.
- [ ] **G2** Name a person → the name shows on their tile.
- [ ] **G3** Merge two groups of the same person → one person with all photos.
- [ ] **G4** On a person's page, select a wrong face → **Not them** → it disappears and doesn't
  come back.
- [ ] **G5** **Unsorted faces** → group a few into a person.
- [ ] **G6** A person's **⋯ → Move all photos to an album** → works like F1.
- [ ] **G7** Scroll People and a person's page quickly → face pictures appear without long
  blank spots.
- [ ] **G8** Film a short video of someone who's already in People (face to the camera for a few
  seconds) → after the next scan, it's on their page with a play symbol, once.
- [ ] **G9** People → **Quick questions** (if it shows) → answer 10. Yes puts the face on that
  person's page; No means it isn't suggested for them again. Afterwards People looks cleaner.
- [ ] **G10** Settings → **Include small faces** on → wait for the scan to finish → open a big
  group photo's people: people at the back are now on People too (some may be in Unsorted
  faces).

## H. WhatsApp

- [ ] **H1** Home → "Sort all your WhatsApp media" → **Choose folder** → Android's picker opens
  on WhatsApp's Media folder → **Use this folder** → **Allow**.
- [ ] **H2** From apps → WhatsApp → Photos, Videos, **Sent** and **Private** all have photos.
- [ ] **H3** Delete a Sent photo via the Trash → Android asks, then Sortr asks "Delete N hidden
  WhatsApp items?" → after both, it's gone from WhatsApp's folder.

## I. Daily goal, reminder and widget

- [ ] **I1** Settings → Daily goal → 25 → Home shows "x of 25 sorted today".
- [ ] **I2** Reminder on, time set a few minutes ahead, goal not reached → the notification
  arrives (One UI's battery saving can make it late; tell me by how much).
- [ ] **I3** Add the **Left to sort** widget to your home screen → it shows the count. Its
  **Start** button opens a session.
- [ ] **I4** Settings → Battery → Sortr: try both "Optimised" and "Unrestricted" and tell me if
  the reminder or widget behaves differently.

## J. Recent and stats

- [ ] **J1** Library → Recent → today's decisions with badges. Select a few → **Undo** → they're
  back as unsorted.
- [ ] **J2** Library → Stats → numbers look right (sorted, freed space, per year).

## K. Backups of your progress

- [ ] **K1** Settings → Sorting progress → **Automatic backup** → pick a folder (Documents is
  fine) → **Use this folder** → **Allow** → the row says "Weekly to Documents · last just now".
- [ ] **K2** In the My Files app, that folder has `sortr-progress-auto-<today>.json`.
- [ ] **K3** **Back up now** → "Saved N decisions".
- [ ] **K4** Home shows **Back up your vault** if your last vault backup is over a month old.
  The × hides it.
- [ ] **K5** *(Only if you're brave, or moving phones.)* Export the vault (D8), then uninstall
  Sortr, reinstall, import the vault backup, and **Restore sorting progress** from the auto
  file → your decisions come back, and people get their names back as the face scan reaches
  them.

## L. Hidden extras

- [ ] **L1** Settings → About → tap the version 7 times → the **GF mode** section appears. Turn it
  on → a heart button shows in sessions.
- [ ] **L2** In GF mode: right → **My GF** album, left → kept, up → Trash, down → pick an album.
  At the end of the session, one Android confirmation moves them all.

- [ ] **L3** Settings → About → **What's new** → a list of what changed in this version.
  **Done** closes it. The **City names** row credits GeoNames.

## M. Language and look

- [ ] **M1** Settings → General management → Language, or Sortr's own language under
  Settings → Apps → Sortr → Language → **Arabic** → everything in Sortr is in Arabic and
  mirrored right-to-left. Switch back afterwards.
- [ ] **M2** Dark mode on → Sortr is dark, all text readable.

## N. Speed and battery

- [ ] **N1** Close Sortr completely and open it → Home appears within about a second.
- [ ] **N1b** Straight after installing the update, open Sortr and scroll Home and Albums → no
  slower than the version before.
- [ ] **N2** Scroll Albums, Blurry and a big album fast → no stutter.
- [ ] **N3** After a night of scanning → Settings → Battery → Sortr's battery use is reasonable
  (tell me the %).
- [ ] **N4** Unplugged, open Sortr while it's still scanning (Home shows a progress line), then
  leave it → about a minute later the scan notification goes away. Plug in the charger →
  within a minute or so the scan carries on.

## O. Safety checks

- [ ] **O1** Settings → Apps → Sortr → Permissions → there's **no** Internet or network permission
  listed (only photos/videos, notifications and similar).
- [ ] **O2** At no point did a photo disappear without Android's (or, for hidden WhatsApp
  files, Sortr's) confirmation.
- [ ] **O3** Settings → About → Problem reports → still "None". If not, **Share** them with me.

## P. Sortr for Windows (on your PC)

Build the installer first: `gradle :desktop:packageMsi` (see the README's **Building**).

- [ ] **P1** Run `Sortr-<version>.msi` → it installs without asking for an administrator, and
  Sortr is in the Start menu.
- [ ] **P2** Home → **Add a folder** → pick your phone-backup folder → the count of photos goes
  up while it reads them, and the number looks right.
- [ ] **P3** **Start sorting** → sort 50 photos with the arrow keys and by dragging with the
  mouse → each one goes the way you sent it.
- [ ] **P4** Press **Ctrl+Z** a few times → those photos come back, and the counts on Home go
  back too.
- [ ] **P5** **Trash** → **Empty Trash** → **Move to Recycle Bin** → open the Windows Recycle Bin
  → the photos are there, and they're gone from their folder.
- [ ] **P6** Try **Empty Trash** again with something in it, and press **Escape** → nothing is
  deleted.
- [ ] **P7** Choose a few photos → **Move to album** → type a new name → **Albums** shows them
  waiting → **Move now** → confirm → a new folder with that name has the photos.
- [ ] **P8** Similar photos, Exact duplicates, Blurry photos and Big videos open and show what
  you'd expect from your folder.
- [ ] **P9** On the phone, Settings → Sorting progress → save a progress file, copy it to the PC,
  then Sortr for Windows → Settings → **Load progress from a file** → photos you sorted on the
  phone count as sorted on the PC.
- [ ] **P10** Windows' display language set to Arabic → Sortr is in Arabic, right to left, and
  file paths still read correctly. Switch back afterwards.
- [ ] **P11** With the Wi-Fi off, Sortr works the same. (It never uses the network.)
- [ ] **P12** **Start sorting** → press the lightning button → sort 30 photos quickly with the
  arrow keys → no card animation, a small badge shows each decision, and every photo goes the
  way you sent it. Close and reopen Sortr → Rapid mode is still on.
- [ ] **P13** Settings → click the version row 7 times → a **GF mode** section appears → switch
  it on → **Start sorting** → tap the **GF** capsule → the buttons read General, Where to…,
  Delete, GF → send a few photos right → the bar says how many are waiting → at the end Sortr
  asks to move them → **Move** → they're in a **My GF** folder. 7 more clicks on the version
  hide the section again.
- [ ] **P14** **Albums** → try each order (Most items … By year) → **Select** two albums →
  **Merge** → pick one → the confirmation says how many photos move → **Merge** → one album is
  left with all of them, and the other folder is gone in File Explorer. Open an album → **⋯ →
  Rename** → type a new name → Enter → the folder has the new name in File Explorer. **⋯ →
  Organize by year** → **Organize** → one folder per year next to it.
- [ ] **P15** Wait for the scan to finish, then **People** → people you know appear, each with
  their own face. Open one → **Add a name** → type it → Enter. Answer a **Quick question** or
  two. Choose a photo that isn't them → **Not them** → it leaves. **Select** two people →
  **Merge** → one person with both sets of photos. **Unsorted faces** → click two faces of the
  same person → **New person**. Settings → **People** → move the strictness slider → "People
  regrouped", and the people you named are unchanged.
- [ ] **P16** Swipe two photos up to Private while sorting → **Private** → **Set up the vault** →
  a password typed twice → **Move into the vault** → **Encrypt and move** → they're gone from
  their folders in File Explorer and shown in the vault. Click one → it opens. **Lock** → type a
  wrong password → "That password isn't right" → the right one → they're back. **Select** one →
  **Take out of Private** → it's back in its folder. **⋯ → Export vault backup** → save it →
  give it a password. Copy the file to the phone → Settings → **Import vault backup** → the
  photos appear in the phone's vault.
- [ ] **P17** Add a folder that holds a copy of the phone (DCIM, Pictures, Android\media\…) →
  **From apps** → Camera, Screenshots and WhatsApp show with their counts → **WhatsApp** →
  Photos, Sent and Private are there, each opening its photos → **Sort these** starts a session
  with just those.
- [ ] **P18** **From apps → Screenshots** → put one screenshot in Downloads first → **Put them
  all in "Screenshots"** → the confirmation names the folder → **Put them there** → **Albums**
  → "1 photo is waiting to move" → **Move now** → **Move** → it's in the Screenshots folder in
  File Explorer.
- [ ] **P19** **By date** → years with counts → open one → its months → **Sort this year**
  starts a session with only that year. Photos copied from the phone show the year they were
  taken, not the day they were copied.
- [ ] **P20** Sort a few photos → **Recent** → they're under "Today" with a badge each → the
  filters show only that kind → **Select** two → **Undo** → they leave the list and are waiting
  to be sorted again. **Stats** → the numbers match what you did, and after **Empty Trash**
  "Deleted from this PC" and "Space freed" go up.
- [ ] **P21** On a date when you have photos from earlier years, **Home** shows **On this day**
  → it opens those photos grouped by year.

---

**When you're done:** send me the numbers that failed, with a note or screenshot each. I'll fix
them all in one go.
