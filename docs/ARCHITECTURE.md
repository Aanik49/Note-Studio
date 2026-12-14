# Note Studio: Architecture (Phase 1, awaiting review)

## Stack and versions

Latest stable releases on Google Maven / Maven Central, checked 2026-12-13. Compatibility between them is proven by the first build in Phase 2, not yet.

| Item | Version |
|---|---|
| Android Gradle Plugin | 9.5.3 |
| Kotlin | 2.5.0 |
| KSP | 2.3.15 |
| Compose BOM | 2026.12.00 |
| Navigation Compose | 2.10.2 |
| Room | 2.8.5 |
| DataStore | 1.3.0 |
| WorkManager | 2.12.0 |
| Glance | 1.2.0 |
| Hilt | 2.61 |
| Biometric | 1.4.0 |
| Play Billing | 9.2.1 |
| Google Mobile Ads | 25.5.0 |

- `minSdk 26`, `targetSdk` / `compileSdk` 36 or 37 (both installed; pick what Play requires at Phase 2).
- JDK: the one bundled with Android Studio (25).
- `applicationId`: `com.notestudio.app` (proposed; cannot change after the first Play release).

## Layers

One Gradle module (`app`), separated by package. Split into modules only if build time or ownership calls for it.

```
com.notestudio.app
  ui/          theme, components, one package per screen (screen + ViewModel)
  navigation/
  domain/      models, repository interfaces, use cases
  data/        db (entities, DAOs, migrations), repositories, files, prefs
  reminders/   scheduler, receivers, notifications
  security/    PIN, biometric, encryption, lock state
  backup/
  billing/     Play Billing, entitlement
  ads/
  widgets/
  di/
```

- Dependencies point one way: `ui -> domain <- data`. `domain` imports no Android UI or Room.
- ViewModels expose one `StateFlow` of screen state. Composables hold no business logic.
- Use cases exist only where there is logic: checklist ordering, autosave, delete/restore, backup, reminder scheduling.
- Room is the single source of truth for notes. DataStore owns preferences.

## Database

IDs are UUID strings (so restore can detect duplicates). Times are UTC epoch milliseconds. Colors are palette keys, not ARGB, so each theme can map them.

| Table | Columns | Indexes |
|---|---|---|
| `notes` | id, title, content, contentSpans, type, folderId?, colorKey, isPinned, isFavorite, isArchived, isLocked, noteDate (epoch day), createdAt, updatedAt, deletedAt? | folderId, updatedAt, noteDate, deletedAt |
| `checklist_items` | id, noteId, text, isSection, isChecked, checkedAt?, position | noteId+position |
| `folders` | id, name, colorKey, iconKey, isPrivate, createdAt | name |
| `tags` | id, name | unique name |
| `note_tags` | noteId, tagId | primary key both, tagId |
| `attachments` | id, noteId, kind (IMAGE, AUDIO, DRAWING), fileName, displayName, position, createdAt | noteId+position |
| `recording_data` | attachmentId, durationMs | primary key |
| `drawing_data` | attachmentId, strokesFile, width, height | primary key |
| `reminders` | id, noteId, triggerAt, snoozedUntil?, isExact, isDone | noteId, triggerAt |

- Child rows cascade on note delete. `notes.folderId` is set null on folder delete, so notes are never lost with a folder.
- Deviations from the brief: `deletedAt` replaces a separate "is deleted" flag; the reminder time lives only in `reminders`. One owner per fact.
- Schema export on, explicit migrations, a migration test per version, no destructive fallback.

## Key behaviour

- **Autosave:** save 500 ms after the last keystroke and immediately on `ON_STOP` / back. Writes run in an application-scoped coroutine so closing the screen cannot cancel them. A hard process kill can lose at most the last 500 ms.
- **Rich text:** plain text plus a JSON list of spans. Biggest technical risk: styled editing in Compose text fields. Phase 4 starts with a spike; fallback is an `EditText` with `Spannable` inside `AndroidView`. No rich-text library.
- **Checklist order:** checking never changes `position`; sort modes only change what is shown, so unchecking returns the item to its place. Sorting applies within each section.
  - Manual: by `position`.
  - Completed to bottom: checked items at the end, most recently checked first.
  - Unchecked on top: checked items at the end, in manual order.
- **Search:** SQL `LIKE` with escaped input over title, content, checklist text, tag and folder names. Locked notes are excluded. FTS only if this proves slow.
- **Files:** picked photos are copied into app-private storage, so no lasting URI permission is needed.
- **Reminders:** exact alarms when allowed, otherwise inexact with a visible notice. Rescheduled on boot, app update and time-zone change.
- **Security:** PIN stored as salted PBKDF2 hash. Locked note title, content, checklist text and attachments encrypted with AES-GCM using an Android Keystore key. Biometric is an alternative to the PIN. Auto-lock after a chosen idle time.
- **Backup:** ZIP with `manifest.json` (format version, checksums), `data.json`, `files/`. Restore validates first, then merges: same ID and same content is skipped, same ID with different content is imported as a copy. Keystore keys cannot leave the device, so locked notes are exported only re-encrypted with a backup password.
- **Monetization:** one banner, only on the Folders and Calendar tabs, never in editor or private screens. Consent (UMP) before the ad SDK starts. Test ad IDs in debug builds. Premium removes ads. Entitlement comes from Play Billing and is cached for offline use.
- **Google Drive:** optional, after local backup works.

## Roadmap

| Phase | Delivers | Done when |
|---|---|---|
| 2 | Project, theme, navigation, onboarding and home matching mocks, app icon | builds, runs, screenshots compared with mocks |
| 3 | Database, repositories, note CRUD, pin, sort, trash | DAO and repository tests |
| 4 | Editor, autosave, formatting, checklist, drag reorder | autosave and ordering tests |
| 5 | Folders, tags, search, calendar, reminders | tests plus reboot check on emulator |
| 6 | Photos, voice, drawing | permission-denial paths checked |
| 7 | Lock, encryption, backup, restore | round-trip and wrong-password tests |
| 8 | Widgets, themes, fonts | widgets checked on emulator |
| 9 | Ads, billing | Play test purchase (needs your Play Console) |
| 10 | QA, screen sizes, release build | signed bundle (needs your signing key) |

`README.md` with setup and build steps comes with Phase 2, when there is something to build.

## Environment (checked)

- Android Studio and SDK present; platforms up to 37.1; emulator profiles from small phone to 10" tablet.
- Only one system image: Android 30 x86. Phase 5 onward also needs an Android 13+ image (notification permission, photo picker, exact alarms).
- No `JAVA_HOME` / `ANDROID_HOME`; Phase 2 sets the SDK path in `local.properties`.
- Folder was empty and is not a git repository.
