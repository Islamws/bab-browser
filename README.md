# Bab

A small Android browser with a download manager. One pill at the bottom holds
everything; the page is the screen.

Bab is built for people who download now and watch later: a real browser, a
downloader that survives bad networks, an ad shield that knows Arabic sites,
and a handoff to [Mediora](#bab-and-mediora) so a finished file lands in a
library instead of a folder.

## Features

- **Browsing** — Kotlin over the Android System WebView, no browser engine of
  our own. Tabs, bookmarks, history, night mode, reader mode, desktop mode
  per site, find in page, picture in picture and background audio for video,
  QR scanning, voice search, page translation, and web apps pinned to the
  Home screen.
- **Spaces** — separate workspaces for tabs, optionally with isolated WebView
  profiles, so two accounts on the same site can be signed in at once.
- **Downloads** — Bab's own downloader: several connections per file, resume
  after a restart, a fresh address when a link expires, scheduled downloads,
  speed and concurrency limits, and HLS/DASH streams joined into one file.
  Downloads keep going in the background and show a notification. A file that
  can run code (an APK, a program, a script) always asks first, with a
  warning in English and Arabic, even when the usual download question is
  turned off.
- **Shield** — EasyList, EasyPrivacy, Peter Lowe's list and Liste AR, fetched
  by the app and refreshed weekly. Ad and tracker requests are stopped, the
  boxes they leave are hidden, cookie-consent boxes can be hidden, and popups
  or jumps to ad sites are stopped; the popup guard also stops "tap anywhere"
  popups that do not come from a tap on a link. The shield can be turned off
  per site.
- **Private tabs** — a separate process with its own WebView data directory,
  wiped at the start and end of the session. User scripts never run there.
- **Passwords** — saved logins encrypted with AES-GCM under an Android
  KeyStore key, filled only on the HTTPS top frame of the site they belong
  to, optionally behind fingerprint, face or PIN.
- **Extensions** — user scripts in the usual `// ==UserScript==` format
  (`@match`, `@include`, `@exclude`, `@run-at`, `@require` and the common
  `GM_` helpers). Install from a link, a file, by pasting, or by tapping a
  `.user.js` link on a page. They run only in the top page of the sites they
  name, never in a private tab.
- **Reading files** — a built-in PDF reader, ZIP/RAR archive browser and
  Markdown viewer, so a downloaded file can be looked at before it is kept.
- **Moving in** — bookmarks and history export to one readable JSON file, and
  import takes that file back or a bookmarks file exported from Chrome or
  Firefox. Only `http`/`https` addresses are imported.
- **Languages** — the Settings and Downloads screens speak English and Arabic
  (with right-to-left layout); the rest of the interface is being moved to
  string resources screen by screen.

## Bab and Mediora

Bab and Mediora are two halves of one loop: **Bab finds and fetches, Mediora
keeps and plays.** When a media, PDF or archive download finishes and
Mediora is installed, Bab offers **Open in Mediora** instead of leaving the
file in a downloads folder. Neither app needs the other, and neither talks
to a server of ours: the handoff is a plain Android intent on the phone.

## Privacy and security model

- No account, no analytics, no tracking SDKs. Bab talks to the sites you
  visit, the filter lists it fetches, and GitHub for updates — nothing else.
- Bab's own data is **not** backed up to the cloud or transferred to another
  phone by Android (`allowBackup` is off, with data-extraction rules saying
  the same). Moving phones is the manual export in Settings, which you start
  yourself.
- Saved passwords are encrypted at rest (AES-GCM, Android KeyStore). Private
  tabs live in their own process and data directory.
- Downloads that can run code always warn before they start. Bab is not a
  virus scanner and has no phishing database: the warning makes sure you
  know a file is a program, and the decision to install it stays yours.
- The self-updater checks GitHub releases at most twice a day and verifies
  the package name, a strictly newer version code, the exact build offered,
  and a matching signing certificate before launching Android's installer.
  An update signed by anyone else is refused.

See [SECURITY.md](SECURITY.md) for how to report a problem.

## Download

Every push to `main` runs the unit tests, builds the APK and publishes:

- `https://github.com/Islamws/bab-browser/releases/download/apk/bab.apk`
- `https://github.com/Islamws/bab-browser/releases/download/apk/bab-apk.zip`

Versioned names (`bab-1.0.<build>.apk`) are published beside them, and the
app shows its build number in Settings. Bab is sideloaded: Android will ask
you to allow installs from your browser the first time.

## Building from source

You need JDK 21 and the Android SDK (the app compiles against API 37.2,
targets API 34, and runs on Android 8 / API 26 and newer).

```sh
./gradlew test            # unit tests
./gradlew assembleDebug   # a debug APK you can install
```

A release build is signed only when `app/keystore.properties` exists and
points at a keystore; without it the release APK is unsigned. Keystores and
`keystore.properties` are git-ignored and must never be committed. The
version code comes from `-PbuildNumber=<n>` (CI passes its run number).

## Scope and limits

- Built for direct links, files, and open HLS/DASH streams, without DRM
  circumvention.
- Includes optional YouTube ad hiding (`YouTubeAds.kt`) and in-page audio
  handling (`YouTube.kt`), controlled by the per-site shield settings.
- The engine is the phone's WebView: its security updates come with the
  WebView provider, and things like passkeys and real browser extensions are
  limited by what WebView offers. User scripts are the extension story.
- There is no sync yet. Export/import is the way bookmarks move.

## Roadmap

1. Finish Arabic localization for the remaining screens.
2. Split `MainActivity` into focused controllers as features are touched.
3. Encrypted sync for bookmarks and tabs, with bring-your-own storage.
4. A richer Bab → Mediora handoff (title, source page, subtitles, resume
   position) so downloads arrive in the library already described.
5. Choose and add a project licence.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Bug reports with the crash card from
Settings → Last crash are the most useful kind.

---

## بالعربي

**باب** متصفح أندرويد صغير مع مدير تنزيلات قوي: شريط واحد تحت فيه كل حاجة،
والصفحة هي الشاشة. بيحظر الإعلانات والمتتبعات (ومنها قائمة Liste AR للمواقع
العربية)، وبيكمّل التنزيلات بعد ما النت يقطع أو الموبايل يرستر، وبيجمع
بث HLS/DASH في ملف واحد، وبيحذّرك قبل ما تنزّل أي ملف ممكن يشغّل كود زي
APK أو برنامج. التبويبات الخاصة معزولة تماماً، وكلمات السر مشفرة، وبياناتك
مش بتطلع لنسخ احتياطي سحابي. ولو عندك **Mediora**، أي ملف يخلص تنزيله
تقدر تفتحه فيه على طول: باب يجيب، وMediora يحتفظ ويشغّل. شاشة الإعدادات
والتنزيلات بالعربي والإنجليزي، وباقي الواجهة بتتعرّب شاشة شاشة.
