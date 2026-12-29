# Bab features

The living list of what Bab does today. Every change that adds, changes or
removes something he can see updates this file in the same commit, so the
list never describes a browser that no longer exists.

## Browsing

- Kotlin over the Android System WebView; no browser engine of our own.
- Bottom pill with gestures, tab deck with previews, pinned tabs, sleeping
  tabs that keep their address and history.
- Spaces: separate tab workspaces, optionally with isolated WebView
  profiles, so two accounts on one site can be signed in at once.
- Link Peek preview card, Read Later shelf, find in page, reader mode,
  night mode, per-site desktop mode and text size, page translation.
- Address bar with history/bookmark/open-tab suggestions and search-engine
  suggestions; `>` commands (`>settings`, `>downloads`, `>history`,
  `>bookmarks`, `>private`, `>reader`, `>desktop`, `>newtab`, `>spaces`,
  `>find`, `>later`, `>reload`), named in English or Arabic.
- Back-bounce protection: a redirect page that throws him forward again is
  skipped on the next Back instead of trapping him in a circle.
- Renderer-crash recovery: if the engine process behind a tab, a private
  tab, a web app or a link preview dies, Bab rebuilds the view and reloads
  the page instead of being killed with it.
- Web apps pinned to the Home screen, QR scanning, voice search, picture
  in picture and background audio for video.

## Downloads

- Bab's own downloader: several connections per file with dynamic
  work-stealing (an idle connection takes half of the largest piece left),
  resume after a restart, a fresh address when a link expires, scheduled
  downloads, speed and concurrency limits, HLS/DASH streams joined into
  one file. A host that throttles a crowd of connections is remembered and
  started gentler next time.
- The download card offers rename, category folder, Wi-Fi-only for that
  file, and start later; a file he already has is called out as a
  duplicate before a second copy is saved. Queued files can be told
  "download this first", each row shows a piece map of its connections,
  and a finished file's details carry its SHA-256 fingerprint.
- Background downloads with a notification; finished media, PDF and
  archive downloads offer **Open in Mediora** when Mediora is installed.
- A file that can run code (APK, program, script) always asks first, with
  a warning in English and Arabic, even when the usual download question
  is off.

## Shield, privacy, passwords

- Shield: EasyList, EasyPrivacy, Peter Lowe's list and Liste AR, refreshed
  weekly; ad/tracker requests stopped, leftover boxes and cookie-consent
  boxes hidden, popups and ad jumps stopped, per-site off switch.
- HTTPS-first with a remembered list of http-only sites; tracking
  parameters stripped from copied and shared links.
- Private tabs in a separate process with their own WebView data
  directory, wiped at the start and end of the session; user scripts never
  run there.
- Saved logins encrypted with AES-GCM under an Android KeyStore key,
  filled only on the HTTPS top frame of their own site, optionally behind
  fingerprint, face or PIN.
- Passkeys: where the engine supports WebAuthn, sites can sign him in
  with a passkey through Android's credential manager, for the site's own
  origin.

## Extensions and files

- User scripts in the usual `// ==UserScript==` format, installed from a
  link, a file, by pasting, or by tapping a `.user.js` link; top page of
  the sites they name only, never in a private tab.
- Built-in PDF reader, ZIP/RAR archive browser and Markdown viewer.
- Bookmarks/history export to one readable JSON file; import takes that
  file or a Chrome/Firefox bookmarks file, `http`/`https` only.

## Languages

- English and Arabic across the interface, with a language choice in
  Settings (phone's language, Arabic or English); Settings and Downloads
  use string resources with right-to-left layout, the rest of the screens
  are translated through `assets/lang/ar.tsv` where they reach the screen.
