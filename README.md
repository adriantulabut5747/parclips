# parclips

Every copy, on every screen. parclips is an Android keyboard that saves what you copy on your phone,
and a website where you can see, search and copy those clips on your computer.

| Folder | What it is |
| --- | --- |
| `web/` | The website: download page (`index.html`), try-it demo (`try.html`), web app (`app.html`), privacy draft, 404. Plain HTML, CSS and JS, no build step. |
| `android/` | The keyboard app (Kotlin). `core/` holds the logic that has unit tests. |
| `supabase/schema.sql` | The database table and its security rules. |
| `.github/workflows/android.yml` | Builds the APK on GitHub. |
| `docs/SETUP.md` | Step-by-step setup: Supabase, Vercel, keys, the APK. |

## How it works

- Android only lets the keyboard you're using read the clipboard, so parclips is a keyboard.
  Each copy is saved on the phone first, so it works offline, then sent to your account when you're signed in.
- Copies marked private by the app they came from (password managers, banking apps) are never saved.
  Typing is never stored.
- Accounts are optional, in the keyboard and on the web. Without one, clips stay on that device.
- The website and the keyboard both talk straight to Supabase. Row level security means each person can
  only ever read their own clips.

## Run the website locally

```
cd web
python3 -m http.server 8000
```

Then open http://localhost:8000. Until `web/assets/js/config.js` has your Supabase details,
the web app keeps clips in the browser only.

## Build the keyboard

The easiest way is GitHub: push the repo and the **Android APK** workflow builds it
(Actions tab, then the latest run, then **parclips-apk**). To build on your own computer you need
Android Studio or the Android SDK:

```
cd android
./gradlew :core:test :app:assembleRelease
```

The APK lands in `android/app/build/outputs/apk/release/`.
