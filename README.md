# Bab

A small Android browser with a download manager. One pill at the bottom holds
everything; the page is the screen.

- Kotlin over the Android System WebView. No browser engine of our own.
- Tabs, bookmarks, history, downloads, night mode, reader mode, desktop mode per
  site, find in page, picture in picture for video.
- Bab's own downloader: several connections per file, resume, a fresh address
  when a link expires, HLS/DASH streams joined into one file. Downloads keep
  going in the background and show a notification.
- Shield: EasyList, EasyPrivacy, Peter Lowe's list and Liste AR, fetched by
  the app and refreshed weekly. Ad requests are stopped, the boxes they leave
  are hidden (plain element-hiding rules), and popups or jumps to ad sites are
  stopped; the popup guard also stops "tap anywhere" popups that do not come
  from a tap on a link.
- Extensions: user scripts in the usual `// ==UserScript==` format (@match,
  @include, @exclude, @run-at, @require and the common GM_ helpers). Install
  from a link, a file, by pasting, or by tapping a `.user.js` link on a page.
  They run only in the top page of the sites they name, never in Incognito.

- Mediora handoff: finished media, PDF, and archive downloads offer **Open in Mediora**
  when Mediora is installed on the phone.
- Self-updater: checks GitHub releases at most twice a day and verifies package
  name, newer version code, and matching signing certificate before launching
  Android's installer.

## Builds

Every push to `main` builds the APK, runs the unit tests and publishes:

- `https://github.com/Islamws/bab-browser/releases/download/apk/bab.apk`
- `https://github.com/Islamws/bab-browser/releases/download/apk/bab-apk.zip`

The app shows its build number in Settings.

## Scope

- Built for direct links, files, and open HLS/DASH streams, without DRM circumvention.
- Includes optional YouTube ad hiding (`YouTubeAds.kt`) and in-page audio handling (`YouTube.kt`),
  controlled by the per-site shield settings.
