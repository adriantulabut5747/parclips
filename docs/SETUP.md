# Setting up parclips

Everything works on one device without any of this. These steps switch on accounts and syncing.
None of them put a secret key in the code: the Supabase "anon" key is meant to be public, and the
database rules in `supabase/schema.sql` are what keep each person's clips private.

## 1. Supabase (accounts and the database)

1. Create a free project at supabase.com.
2. Open **SQL Editor**, paste all of `supabase/schema.sql`, and run it.
3. **Authentication > Sign In / Providers > Email**: keep Email on.
4. **Authentication > Email Templates**: add the 6-digit code to both the **Magic Link** and the
   **Confirm signup** templates (a person's very first sign-in uses the second one). The keyboard needs the code,
   because a link opens in the browser, not the keyboard. For example, add this line to each:
   `Your parclips code is {{ .Token }}`
5. **Authentication > URL Configuration**:
   - Site URL: your website address, for example `https://parclips.vercel.app`
   - Redirect URLs: add `https://parclips.vercel.app/app` and `https://parclips.vercel.app/app.html`
6. Optional, for "Continue with Google" on the website: **Authentication > Sign In / Providers > Google**.
   It needs a Google Cloud OAuth client. Supabase's page walks you through it.
7. **Project Settings > API**: copy the **Project URL** and the **anon public** key. You need them below.

## 2. The website

1. Open `web/assets/js/config.js` and fill in:
   ```js
   window.PARCLIPS_CONFIG = {
     supabaseUrl: "https://YOUR-PROJECT.supabase.co",
     supabaseAnonKey: "YOUR-ANON-KEY",
     androidApkUrl: "" // a link to the APK once you host it, e.g. a GitHub release
   };
   ```
2. Deploy on Vercel: **Add New > Project**, import the repo, set **Root Directory** to `web`,
   Framework preset **Other**, no build command. `web/vercel.json` sets clean URLs and security headers.
3. Read `web/privacy.html` and replace the contact line and anything that doesn't match how you run it.
   It's a draft, not legal advice.

## 3. The keyboard

The keyboard reads the same two values at build time.

- **On GitHub (recommended)**: repo **Settings > Secrets and variables > Actions**:
  - Secrets: `PARCLIPS_SUPABASE_URL`, `PARCLIPS_SUPABASE_ANON_KEY`
  - Variable: `PARCLIPS_WEB_APP_URL` (for example `https://parclips.vercel.app/app`)
- **On your computer**: create `android/local.properties` (it's ignored by git):
  ```
  parclips.supabaseUrl=https://YOUR-PROJECT.supabase.co
  parclips.supabaseAnonKey=YOUR-ANON-KEY
  parclips.webAppUrl=https://parclips.vercel.app/app
  ```

### A fixed signing key (so updates install)

Without one, every GitHub build is signed with a throwaway key and Android refuses to install a new
build over the old one. Make a key once on your computer:

```
keytool -genkeypair -v -keystore parclips.jks -alias parclips -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 parclips.jks > parclips.jks.b64
```

Then add these repo secrets: `PARCLIPS_KEYSTORE_BASE64` (the contents of `parclips.jks.b64`),
`PARCLIPS_KEYSTORE_PASSWORD`, `PARCLIPS_KEY_ALIAS` (`parclips`) and `PARCLIPS_KEY_PASSWORD`.
Keep `parclips.jks` somewhere safe and never commit it.

### Install it on your phone

1. Download **parclips-apk** from the latest **Android APK** run in the Actions tab and unzip it.
2. Open the APK on the phone and allow installing from that app when Android asks.
3. Open parclips and follow the two steps: turn on the keyboard, then switch to it.
4. Optional: sign in with your email in the app. You'll get a 6-digit code.

## 4. Checking it works

- Copy something on the phone. Open the clipboard button on the keyboard: it's there.
- Signed in on both: open the web app. The clip appears within a second or two ("Live").
- Add a clip on the web with **New clip**. It shows on the keyboard's suggestion bar the next time the
  keyboard opens.
