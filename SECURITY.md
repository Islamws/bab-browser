# Security policy

Bab is a browser and a download manager, so its security surface is the
pages it opens, the files it saves, and the data it keeps on the phone:
history, bookmarks, cookies, saved passwords and download jobs.

## What Bab promises

- **No account, no analytics, no tracking.** Bab talks to the sites you
  visit, the filter lists it fetches, and GitHub for updates.
- **Your data stays on your phone.** Android cloud backup and
  device-to-device transfer of Bab's data are disabled. The only way
  bookmarks and history leave is the export file you create yourself in
  Settings.
- **Passwords are encrypted at rest** with AES-GCM under an Android KeyStore
  key, and are filled only on the HTTPS top frame of the site they belong
  to.
- **Private tabs are isolated** in their own process and WebView data
  directory, wiped when the session starts and ends. User scripts never run
  in them.
- **Downloads that can run code warn first.** An APK, program, installer or
  script always asks before it is saved, in English and Arabic.
- **Updates are verified.** The self-updater checks the package name, a
  strictly newer version, the exact build offered and a matching signing
  certificate before Android's installer is launched.

## What Bab does not promise

- Bab is not a virus scanner and keeps no phishing database. The download
  warning tells you a file is a program; it cannot tell a good program from
  a bad one.
- The engine is the phone's Android System WebView. Its vulnerabilities are
  fixed by the WebView provider's updates, so keeping WebView (or Chrome,
  where it provides WebView) up to date matters.
- A user script you install runs in the pages it names with the access the
  `GM_` helpers give it. Only install scripts you trust, the same as
  browser extensions anywhere else.

## Reporting a problem

Please do not open a public issue for a security problem that could be used
against other people's phones before it is fixed. Instead, contact the
maintainer privately through the GitHub profile that owns this repository
(https://github.com/Islamws) and include:

- what you found and which build (Settings shows the build number),
- the steps or the page/file that shows it,
- what an attacker gains from it.

You should get an acknowledgement within a few days. Fixes ship as a new
build through the normal release; the changelog records security fixes
without exploit detail until users have had a chance to update.

## Supported versions

Only the latest published build is supported. Bab updates itself from
GitHub releases, so staying current is one tap in Settings → Check for
updates.
