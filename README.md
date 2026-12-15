# Bab

A small Android browser with a download manager. One pill at the bottom holds
everything; the page is the screen.

- Kotlin over the Android System WebView. No browser engine of our own.
- Tabs, bookmarks, history, downloads, night mode, reader mode, desktop mode per
  site, find in page, picture in picture for video.
- Downloads go through Android's own download manager, so they keep going in the
  background and show a notification.

## Builds

Every push to `main` builds the APK, runs the unit tests and publishes:

- `https://github.com/Islamws/bab-browser/releases/download/apk/bab.apk`
- `https://github.com/Islamws/bab-browser/releases/download/apk/bab-apk.zip`

The app shows its build number in Settings.

## Scope

No YouTube stream extraction, no ad stripping, no DRM circumvention. Direct
links, files and open HLS/DASH streams only.
