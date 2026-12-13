# Design spec (from the mocks)

The mocks in `design/` override the palette and home-screen list in the brief.

Source files: `app_icon.webp`, `mock_onboarding.webp`, `mock_home.webp`. `ref_checklist.png` is the UX reference for the checklist page.

Frame: mocks are about 842 x 1869 px, read as 411 x 914 dp (divide pixels by 2.05).

## Colors (sampled, ±a few shades from image compression)

| Use | Hex |
|---|---|
| Home background | #F6F4FE |
| Card surface | #FCFBFE |
| Heading text | #120A3A |
| Secondary text | #635C85 |
| Accent / links | #6A3BE1 |
| FAB | #9351FB |
| Primary button | #864FFC |
| Pinned card / bar | #EEE3FD / #AA7CFD |
| Quick tiles: note, checklist, photo, voice, drawing | #EFE4FC #DAFAEB #DCEDFE #FFE3D8 #FBDCF0 |
| Tag chips: list, travel, personal | #CFF8E8 #D3EBFF #FFD8E9 |
| Premium chip | #FFF0B8 |
| Bottom nav selected pill | #F3EDFF |

Dark theme has no mock; derived from these.

## Onboarding, top to bottom

Corner blobs; large icon; "Note Studio" ("Studio" purple with underline); "Capture Your Thoughts, / Organize Your Life"; five feature tiles (Rich Notes, Checklists, Photos, Voice, Drawing); three page dots; "Get Started >" pill; "Privacy Policy" link.

## Home, top to bottom

1. Icon, divider, "Note Studio" / "Capture • Organize • Achieve", Premium chip, gear.
2. "Good Morning! 👋" (changes with time of day) / "Let's make today productive.", purple wave at right.
3. Search field with filter icon.
4. Quick actions: New Note, Checklist, Photo, Voice, Drawing.
5. "Pinned Notes" + "See all": card with left bar, bulb art, overflow menu.
6. "Recent Notes" + "See all": cards with 64 dp thumbnail, title, preview, tag chip, time, overflow menu.
7. FAB (+); bottom nav: Notes, Folders, Calendar, Settings.

Features in the brief but not in the mock (category chips, grid/list, sorting) go behind the filter icon and on the "See all" screen, so Home stays as drawn.

## Checklist page (Phase 4)

UX from `ref_checklist.png`, drawn in Note Studio colors and fonts (the reference is another product, so its artwork and palette are not copied):

- Small "Checklist" label, then emoji and large title, pencil button to rename, short accent underline; settings gear top right.
- Flat rows with dividers: square checkbox, text, a dot at the right on some rows (meaning not shown; proposed: item has a reminder).
- Always-open empty input row below the last item.
- "Delete checked items" outlined button under the list.
- FAB bottom right.
- The reference has coloured vertical tabs on the left (Todo, Routine, Event, Checklist, More). Not adopted: the app uses the bottom navigation from the home mock.

## What "match" means here

- Layout, spacing, sizes, colors and copy: compared by overlaying emulator screenshots on the mocks.
- Status bar and emoji are drawn by the device and will differ.
- Font is unidentified. Proposal: Inter for the UI, Nunito ExtraBold for the onboarding wordmark.
- Art not supplied separately (blobs, wave, feature icons, bulb, mountain photo) has to be redrawn as vectors or cropped from the mocks. It will be close, not identical, unless you export the source assets.
