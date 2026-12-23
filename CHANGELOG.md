# Changelog

All notable changes to Bab are recorded here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/); Bab's version is
`1.0.<build>`, where the build number is the CI run that published the APK
(Settings shows it on the phone).

## [Unreleased]

### Added

- **Download safety warning.** A file that can run code — an APK or other
  Android package, a program, an installer or a script — now always asks
  before it is saved, with a warning in English and Arabic on the download
  card, even when "Ask before downloading" is off or the link was picked
  from a menu. The check reads the file name, the address and the server's
  claimed type (`DownloadSafety.kt`).
- **Chrome/Firefox bookmarks import.** Settings → Import now also takes the
  bookmarks file Chrome and Firefox export (Netscape format, folders and
  dates read, `BookmarkImport.kt`), beside Bab's own JSON backup.
- **Arabic Settings and Downloads.** The Settings screen's labels and the
  Downloads header now come from string resources with a full Arabic
  translation (`values-ar`), and Arabic is included in the APK's resource
  configurations. This is the foundation for localizing the remaining
  screens.
- Project documentation: expanded README (features, privacy/security model,
  build instructions, Bab + Mediora, roadmap, Arabic summary),
  `SECURITY.md`, `CONTRIBUTING.md`, this changelog, and Dependabot
  configuration for Gradle and GitHub Actions.

### Changed

- Import only accepts `http`/`https` addresses, in both the JSON backup and
  the bookmarks file. A `javascript:` or `file:` entry in a handed-over file
  is skipped instead of saved as a bookmark.
- CI: a concurrency group cancels superseded pull-request runs (never a
  `main` run, which publishes), and the build job has a timeout.

### Security

- Android cloud backup and device-to-device transfer of Bab's data are now
  off (`allowBackup="false"` plus data-extraction and full-backup rules
  excluding everything). History, cookies held by download jobs and site
  data stay on the phone; moving phones is the manual export in Settings.
- Removed a duplicated `FOREGROUND_SERVICE` permission from the manifest.
- `.gitignore` now covers keystores and signing files anywhere in the tree
  (`*.jks`, `*.keystore`, `keystore.properties`, `key.properties`,
  `local.properties`).
