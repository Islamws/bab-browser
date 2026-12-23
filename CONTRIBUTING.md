# Contributing to Bab

Thanks for looking. Bab is a Kotlin Android browser (System WebView, no
Compose, few dependencies) with a deliberately plain structure: one package,
small focused files, and a unit test beside most behaviours.

## Getting set up

You need JDK 21 and the Android SDK.

```sh
./gradlew test            # unit tests (Robolectric + JUnit)
./gradlew assembleDebug   # debug APK
```

CI runs the same tests on every push and pull request, then builds the
release APK. A release build is signed only when `app/keystore.properties`
points at a keystore; never commit a keystore or that file (both are
git-ignored).

## How the code is organised

- `app/src/main/java/com/islamws/bab/` — everything, one file per idea
  (`Ads.kt` the shield, `DownloadService.kt` the downloader, `Spaces.kt`
  workspaces, `Passwords.kt` the vault, `Backup.kt` + `BookmarkImport.kt`
  moving bookmarks in and out).
- Pure decisions live in small objects with no Android in them
  (`DownloadAsk`, `DownloadSafety`, `Urls`, `Tabs`) so they can be tested
  without a phone. Prefer that shape for new logic.
- `MainActivity.kt` is large and known to be; new behaviour should land in
  its own file with a thin call from the activity, not as more activity.
- Comments explain *why*, in plain words, the way the existing ones do.
  Match that voice.

## Making a change

1. **Add or update a test** for anything behavioural. Tests live in
   `app/src/test/java/com/islamws/bab/` and are named after the behaviour,
   in sentences. A change without a test needs a reason in the pull
   request.
2. **Strings go in resources.** Settings and Downloads labels live in
   `res/values/strings.xml` with Arabic in `res/values-ar/strings.xml`;
   the two files must keep the same keys (`LocalizationTest` checks, and
   that format placeholders match). New user-facing text on those screens
   needs both languages. Other screens are being migrated screen by screen.
3. **Do not weaken the privacy defaults**: no analytics or tracking SDKs,
   no cloud backup of app data, passwords stay encrypted, private tabs
   stay isolated and script-free, and downloads that can run code keep
   their warning.
4. **Keep dependencies few** and check their licences — Bab ships no GPL
   code, and filter lists keep their own licence lines.
5. Run `./gradlew test` before opening the pull request, and say in the
   description what you tested on a real phone, if anything.

## Reporting bugs

Open an issue with the build number (Settings shows it), what you did, what
happened, and what you expected. The crash card in Settings → Last crash
can be copied into the issue; it contains no browsing history. Security
problems go through [SECURITY.md](SECURITY.md), not public issues.
