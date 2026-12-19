# parclips /rate log

Method: each axis 1 to 10. The overall score can't be more than half a point above the lowest axis, and anything broken caps it at 7. Under 9 means fix and rate again.

How it was checked: the web pages were rendered in headless Chromium at 390, 820, 1024, 1280 and 1440 px wide, clicked through with scripts (try-it demo, web app on this device, web app signed in against a mock account), and scanned with axe-core. The Android keyboard was type-checked against the Android 15 library and its pure logic has unit tests, but it could not be rendered or run here, so its scores come from reading the code.

## Round 1, front end: 8.1

Flaws found:
- Safety section was a plain three-card grid, the most common look on the page.
- "Works the other way too" art was a near-empty phone outline.
- Try page: the keyboard sat below the fold on a 1440 x 900 laptop.
- Hover styles stuck after a tap on phones.
- Web app on phones: the toast covered the + button, and the + button covered the empty-state button.
- Account card was cramped and said "Synced with your phone" even on a computer.
- Try page teaser bubbles were underlined like links.
- axe: key labels on the try keyboard didn't match their visible text.

## Round 2, front end: 9.0

All round 1 flaws fixed: the safety section is now a clipboard with a sheet of three stamped promises, the other-way art is a live keyboard bar with the clip arriving, the try page is a two-column layout that fits a laptop screen, hover only applies on devices that hover, the phone toast sits left of the + button and the + hides while the list is empty, the account card shows the email and a green Synced dot, and axe is clean on every page checked.

| Axis | Score |
|---|---|
| UI | 9 |
| UX | 9 |
| Animation | 8.5 |
| Textures | 8.5 |
| Smoothness | 9 (not measured, animations are transform and opacity only) |
| Responsiveness | 9 |
| Fun | 9 |
| Uniqueness | 8.5 |
| Creativity | 9 |
| Not AI slop | 9 |

What still holds it at 9 and not higher: the mascots are flat placeholder drawings until the Blender renders go in.

## Round 3, whole app and site: 9.0

Web: as round 2. Cloud mode now re-reads the list after every action, so pins and deletes show at once even if realtime is slow.

Android (from code):
- Fixed: automatic capitals turned on in password, email and web address fields.
- Fixed: a sync that should pull new clips could be dropped when two sync requests landed together.
- Keyboard: key preview bubble, long-press digits on the top row, double-tap caps lock, repeating backspace, smart Enter label, double-space full stop, emoji-safe backspace, clipboard panel with paste, pin and delete, suggestion chip for a fresh copy.
- Setup app: two steps with check marks, a test field, sign in by emailed code, settings, delete all.

| Axis | Score |
|---|---|
| UI | 9 (web seen, keyboard from code) |
| UX | 9 |
| Animation | 8.5 |
| Textures | 8.5 |
| Smoothness | 9 |
| Responsiveness | 9 |
| Fun | 9 |
| Uniqueness | 8.5 |
| Creativity | 9 |
| Not AI slop | 9 |

Open caveats, not flaws I could fix here:
- The keyboard needs a look on a real phone before its 9 is proven.
- Mascot renders, the real APK link and a domain for the share image are still to come.
- The privacy page is a draft.
