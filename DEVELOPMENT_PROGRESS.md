# Development progress

## Phase 1: analysis and architecture (done, approved)

## Phase 2: project, theme, navigation, onboarding, home (done)

Done:
- Gradle project (`com.notestudio.app`, compileSdk 37.1, minSdk 26, targetSdk 36), launcher icon.
- Light and dark color sets, bottom navigation, splash (1.2 s each cold start), onboarding (shown once), home matching the mock.
- Art cut from the mocks by `design/cut_assets.py`.

Verified: `assembleDebug`, `testDebugUnitTest`, `lintDebug` pass. Installed on a Samsung SM-A066B (Android 16, 720x1600); onboarding and home compared with the mocks by screenshot.

Not verified: dark theme, tablets, Android 8 to 15, release (minified) build.

Pending inside Phase 2 screens:
- Home shows fixed sample notes (`ui/home/SampleNotes.kt`) until Phase 3.
- Search, filter, quick actions, create menu, note menus, See all, Premium only say which phase brings them. Gear opens the Settings tab.
- Folders, Calendar, Settings are empty placeholders.
- Onboarding pages 2 and 3 do not exist; Privacy Policy has no URL yet.
- Font is the device default (mock font not identified).

## Phase 3: database and core notes (done)

Done:
- Room database (notes, tags), schema exported to `app/schemas/`; no destructive migration.
- Home reads real notes; pin, share, delete; empty state.
- Plain-text editor with autosave (500 ms after typing, and on leaving), pin, share, delete, save.
- All / pinned lists with four sort orders.
- Recently deleted: restore, delete forever, empty, 30-day auto removal.
- Debug builds seed the mock's four notes; release builds start empty.

Verified: unit tests, lint, 3 repository tests on the phone (in-memory database). By hand on the phone: a typed note survived leaving and killing the app; delete moved it to Recently deleted.
Not verified by hand: restore, delete forever, share, sort, pin.

Pending: grid/list toggle, category chips, configurable retention, duplicate, favorite, colors, rich text (Phase 4 onward). Dependency injection is one container in `NoteStudioApp`; Hilt was not needed.

Device tests without removing the app (PowerShell):
`.\gradlew.bat installDebug installDebugAndroidTest`, then `adb shell am instrument -w com.notestudio.app.test/androidx.test.runner.AndroidJUnitRunner`.

## Phase 4: editor and checklist (done)

Done:
- Rich text: bold, italic, underline, strikethrough, bullet and numbered lists, text color, text size. A platform `EditText` in Compose (Compose text fields lose spans while editing).
- Note color, favorite, duplicate.
- Checklist page following `design/ref_checklist.png`: rows, always-open input, delete checked, add button; pencil shows delete and drag handles; gear holds sections, three sort modes and note actions.
- Database version 2 with automatic migration from version 1.

Verified: unit tests, lint, 6 device tests (including the migration). By hand: add and check items, drag reorder, bold and bullet surviving an app restart.
Not verified by hand: italic, underline, strikethrough, numbered list, text color and size, sections, sort modes, color, duplicate, favorite, dark theme.

Limits: formatting applies to the selection or the word at the cursor; numbered lists are not renumbered after a middle insert; dragging does not auto-scroll; favorite has no list filter yet.
Not adopted from the reference: coloured side tabs, the dot on rows (meaning unknown).

## Phase 5: folders, tags, search, calendar, reminders (done)

Done:
- Folders with color and icon: create, edit, delete (notes move to another folder or become uncategorized), folder note list.
- Tags: add, remove, delete everywhere. "Move to folder", "Tags" and "Reminder" are in both editors' menus.
- Search over titles, text, checklist items, tags and folder names, with type, folder and tag filters. Opened from the home search field.
- Calendar: month view, dots on days with notes or reminders, day list, new note or checklist for a day.
- Reminders: set, change, remove, 10 minute snooze, restored after reboot, update and time changes. Exact when Android allows, otherwise may be late. Tapping the notification opens the note.
- Database version 3 with automatic migration.

Verified: `assembleDebug`, unit tests, lint, 9 device tests (repository and migration to version 3).
By hand on the phone: create folder, move a note into it, delete the folder (note kept), add and delete a tag, tag search, calendar day list and new note, a real reminder notification (up to 2 minutes late without exact-alarm access), opening its note through the notification's intent.
Not verified by hand: snooze, tapping the notification itself, reboot, folder edit, search filter chips, month navigation, checklist menu entries, the last two text fixes (delete-folder dialog, reminder time format).

Limits: search filters loaded notes in memory; a force-stopped app loses its alarms until the next reboot or update; calendar cards show time of last edit, not the day.

## Phase 6: photos, voice, drawing (built; photo and voice not yet checked by hand)

Done:
- Attachments on text and checklist notes, stored in app-private files; only names are in the database.
- Photos: system photo picker (no permission), several at once, full screen, reorder, delete.
- Voice: record, pause, resume, save, discard, play, rename, delete. Microphone asked only on Record; denial shows a link to app settings. Leaving the app saves the recording.
- Drawing: six colors, four sizes, eraser, undo, redo, clear, save, edit later.
- Photo, Voice and Drawing on home create a note with that tool. Cards show attachment counts.
- Duplicate copies attachment files; deleting a note forever removes them.
- Database version 4 with automatic migration.

Verified: `assembleDebug`, unit tests, lint, 12 device tests (attachments and migration to version 4). By hand: draw, erase, undo, redo, save, full screen, edit a saved drawing, card count, recorder panel before recording.
Not verified by hand: photo picking and viewing, reorder, recording, playback, microphone denial, checklist attachments, rotation.

Limits: Share sends text only; an unsaved drawing or recording is lost if Android kills the app; the eraser paints white; playback does not survive rotation.

## Phase 7: lock, encryption, backup, restore (done)

Done:
- PIN (4 to 8 digits, salted hash, wait after 5 wrong tries), optional app lock, fingerprint or face, auto-lock timer.
- Private notes and private folders: title, text, formatting, checklist items and attachment files are AES-GCM encrypted with a key in the Android Keystore. Lists show "Locked note"; search skips them; reminders do not show their text; screenshots are blocked while one is open.
- Backup to a ZIP chosen by the user, with optional password (required when there are private notes); restore checks the whole file first and only adds. Format: `docs/BACKUP_FORMAT.md`.
- Settings screen. Database version 5 with automatic migration.

Verified: `assembleDebug`, unit tests, lint, 17 device tests (encryption, private folder, backup round trip, wrong password, damaged file, migration). By hand: set PIN, lock a note, wrong and right PIN, masked card without Share, app lock after leaving, export with password, restore of the same file (nothing duplicated), unlock the note, remove PIN.
Not verified by hand: fingerprint or face, private folder screens, locked checklist, locked attachments, restore on a second phone, rotation on the lock screen.

Limits: not encrypted: recording names, tags, folder names, note color and dates. The PIN guards the screens; the encryption key belongs to the phone, not to the PIN. One unlock opens all private notes until the app locks again. A forgotten PIN cannot be reset without losing private notes. Android's own cloud backup stays off.

## Phase 8: widgets and customization (built; widgets not yet checked on a home screen)

Done:
- Settings: theme (system, light, dark), text size, font, how long deleted notes are kept (7, 30, 90 days).
- Note lists can be a list or a grid.
- Widgets (Glance 1.2.0): Quick note (new note or checklist), Sticky note, Checklist. The last two ask which note when added and can be changed later; they follow the note's color and the app's theme. Tapping opens the note.
- Widgets show no content while app lock is on, or for a private note.

Verified: `assembleDebug`, unit tests, lint, 17 device tests; Android lists all three widgets. By hand: dark theme, serif, large text, grid, then back to defaults.
Not verified: placing a widget on the home screen, choosing its note, updates, resizing, the locked states on a home screen. Also the retention choices and the editor with another font or size.

Limits: a checklist cannot be ticked from its widget; pictures with a light background are left out in dark theme; home quick tiles look slightly cut at the edges in dark theme.

## After Phase 8 (from user feedback)

- Settings page restyled: cards, icon rows, switches, segmented choices.
- Checklist page has the reference's coloured side tabs, one per checklist, with "More" for full titles. Note lists filter by All, Notes, Checklists.
- Checked on the phone: switching tabs, the More dialog, Back leaving checklists. Not checked: many tabs scrolling, a private checklist in the tabs, dark theme on the tabs.
- Checklist, note editor and note lists share one soft gradient background (`ui/components/Page.kt`), with round top buttons, item cards, a progress bar, and the note body on a white sheet.
- Checked on the phone in light and dark: checklist, editor; light only: note list. Not checked: coloured notes, edit/drag mode, checked items, Recently deleted screen, keyboard open.

## Phase 9: ads and billing (built; no purchase tested yet)

- Premium is a Play subscription (`premium`) that removes ads. Premium page from the home pill or Settings: prices from Play, restore, manage, status, errors. The plan is kept for offline use.
- One banner on the Folders and Calendar tabs only. Consent (UMP) runs before the ad SDK; Settings shows "Ad privacy choices" where required.
- The app now uses the network (ads, billing). Release builds show no ads until real AdMob IDs are set.
- Verified: build, unit tests, lint, release build. On the phone: Premium page ("not on sale yet"), restore ("No subscription found"), test banners on both tabs, Home unchanged.
- Not verified: a real purchase, pending, cancel and acknowledge (needs Play Console); the consent form (no AdMob account); no ads for a subscriber.
- Pending from the spec's premium list: premium themes and fonts, advanced customization, templates, extra widgets, cloud sync. Purchases are not checked on a server.

## Phase 10: testing and release (release prepared; not publishable yet)

- Version 1.0.0. Release signing reads the upload key from `~/.gradle/gradle.properties`. `docs/RELEASE.md` has the steps; `docs/PRIVACY_POLICY.md` is a draft.
- Fixed: system phone-to-phone transfer could copy notes, and locked notes would not open on the new phone. Now excluded.
- Verified: build, unit tests, lint (0 errors), release bundle, 17 device tests. Minified release on the phone: note survives a force-stop, checklist, folders, calendar, settings, Premium, search, drawing; no crashes.
- Not verified: other screen sizes and tablets (the PC has no emulator hypervisor driver), airplane mode, widgets on the home screen, photo, voice, reminder after reboot, backup in the release build, a purchase, the consent form.
- Blocking a Play release: upload key, AdMob IDs, published privacy policy and its in-app link, subscription in Play Console.

## Widgets checked on the phone

- All three added to the home screen: draw, note picker, "+ Note", "+ List", open on tap, live update after ticking an item, dark theme.
- Fixed: the sticky note widget ignored taps below its text.
- Not checked: resizing, app lock and private notes on a widget (unit-tested only), after a reboot.

## Next

Check photo, voice and screen sizes. Then the Play Console steps in `docs/RELEASE.md`.

## Open questions
1. Checklist reference: what does the row dot mean?
2. Privacy Policy URL (needed before release).
3. Onboarding pages 2 and 3 art.
4. targetSdk: lint reports 36 is not the latest; decide before release.
