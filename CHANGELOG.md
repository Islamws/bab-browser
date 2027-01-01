# Changelog

All notable changes to Bab are recorded here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/); Bab's version is
`1.0.<build>`, where the build number is the CI run that published the APK
(Settings shows it on the phone).

## [Unreleased]

### Changed

- **New menus.** Every menu is a floating sheet with its rows in rounded
  cards and a round tick on the choice in use. The link menu and a
  download's menu start with what they are about and four large shortcuts;
  cancel, delete and remove stand apart in red. Saving a login, installing
  an extension and downloading a copied link are asked with two buttons.

### Fixed

- Google sign-in could end up inside Bab and be refused ("Couldn't sign you
  in"): the browser tab for a sign-in no longer carries the ⬇ button, a
  sign-in handed back to Bab goes out to the browser again, and the fallback
  never picks Bab itself as the browser. A tab left on Google's sign-in
  comes back as a new tab, not as Google's refusal kept from last time.

### Fixed

- The small player never showed and the video paused when he opened another
  tab: it waited for a sound signal that does not come in that case, and it
  took the page out of the window, which is what makes a site pause. Now the
  page stays in place, cut down to the video and shrunk into the corner, so
  it plays on; a paused video or a page with no video is left as before.

### Added
- Downloads: a download on one connection says why on its card when the
  server or the setting decided it - the server won't send the file in
  pieces, it refused more, it refused more before, or one is what Settings
  asks for.
- Ad blocking: a faster engine to choose in Settings, adblock-rust (Brave's
  engine, MPL-2.0), built into Bab. About twelve times quicker per request,
  and it reads the rules Bab's own engine leaves out, so it stops more ads
  (Google's ad servers among them). Off at first; Bab's own engine stays as
  it was and takes over whenever the new one is not available.
- YouTube: Arabic audio by itself. A video that has an Arabic audio track,
  the owner's or YouTube's automatic dubbing, plays in Arabic when it starts.
  Off at first, in Settings.
- YouTube: the four-across grid of videos comes back on the one-column
  watch page (the one YouTube serves when the window is a little narrow),
  where the videos sit under the video instead of in the side column and
  were left as YouTube's own list.
- YouTube: in Theater mode the player now stays at the top while you
  scroll too; before, it scrolled away and the title under it was moved
  instead.
- YouTube: the player now stays at the top while you scroll the page on
  the one-column watch page too (the one YouTube serves when the window is
  not wide enough for two columns), with the videos passing under it.

- **Downloads in Prism's look (ideas from Prism's phone app, MIT):**
  - While something downloads, the top of the list shows the whole speed as a
    big number, "3 downloads · Wi-Fi" under it, and a prism whose light leaves
    as one coloured beam for each download, ending as its progress bar. A tap
    on a beam opens that download.
  - Each download keeps its own colour in its row, beside the prism and in
    the notification (Android 12 and later).
  - On Xiaomi, Oppo, Realme, OnePlus, Huawei, Honor and Vivo, a card says
    once, after the phone stopped the downloads, where to let Bab run.
  - A copied link shows a card in the downloads list; the clipboard is read
    only when "Add it" is tapped.

- **Three download fixes from Prism 1.4.6 (MIT), written anew:**
  - A server's message sent in place of part of the file ("too many
    connections") never ends up in the finished file: the start of each
    answer is held until more of it has come.
  - A connection that was working and is told to slow down right after is
    asked again a few times before Bab lowers that server's connections.
  - Files are asked for as Chrome asks for media
    (`identity;q=1, *;q=0`), so servers that refuse a bare "identity" serve
    them.

- **Ideas from AB Download Manager (Apache-2.0), written anew:**
  - Keep the phone awake while downloading (Settings, off by default).
  - A full or missing storage stops the download at once with a clear
    reason, and keeps what it had, instead of retrying as if the line dropped.
  - Slower while you browse: a ceiling for downloads while Bab is open
    (Settings, off by default).
  - When each download was added, started and finished, and how long it
    took, in its menu; the chosen downloads' total size beside the count.

- **A new download notification:** a ring with the percent, the file's name,
  the size, speed and time left as three small cards, and a bar for each
  connection, with Pause, Cancel and Stop all under it.

- **Small player:** leave a tab whose video is playing and the video goes on
  in a small window in a corner, picture and sound, while he uses other tabs.
  Tap it to go back, drag it anywhere, pause or close it. The page itself is
  not changed: it is only moved and scaled so the video fills the window.
  Settings › Browsing › Small player when you leave a video (on).

- **A new What's new sheet:** a summary card with the version, the new things
  in one rounded group with coloured icons, the earlier list folded away,
  and one wide "Let's go" button. It rises like the tabs screen.

- **Ideas from Osiris 1.2.1:**
  - Text can be chosen in a PDF (Android 15 and later): hold a word and drag;
    then Copy, Select the whole page or Share.
  - Settings › Links from a computer page stay as on a computer (off): a
    link, new tab, preview or pop-up from a desktop page opens as desktop on
    any site, without saving that for the site. An address he types uses the
    site's own setting.
  - A saved file keeps its ending when the server names another type, so
    README.md no longer lands as README.md.txt (or an .apk as .apk.zip).

- **Download with Bab** in the share menu: a small window over the app he is
  in, with the file's name and size and one tap to download, without opening
  Bab. A web page is offered to open in Bab instead.
- A ⬇ button at the top of the phone's browser tab (the one Bab hands
  sign-ins to) sends the page back to Bab the same way.
- **Download a part only** of an HLS stream (Downloads › the stream's menu):
  type the start and end, and only the pieces that play then are fetched.

- **Downloads, ideas from Prism (MIT):**
  - A download carried on later checks that the file on the server is still
    the same one (its ETag / Last-Modified, compared once on resuming); if it
    changed, Bab starts it again from the top instead of joining two files.
  - Progress is saved only after the bytes are flushed to the disk, so a
    phone that dies mid-download never resumes with a hole in the file.
  - Free space is checked before a download starts.
  - "Change the download link" on a stopped download: the same size carries
    on, another size asks before starting over.
  - Settings › Downloads: offer copied file links (off), take finished
    downloads off the list (off), and "Grab files from a site".
  - Numbered links take letters too: `[a-z]`, `[A-Z]`.
  - Site logins work with servers that ask for Digest as well as Basic.
  - A speed chip by the Downloads title while a limit is on.
- **Grab files from a site** (Settings › Downloads, or Add link › From a
  site): walks a site's pages as far as he says, with the browser's cookies,
  and lists its pictures, videos, sound, documents and archives (or only the
  endings he types) to tick and download.

- **Smoother tabs screen**: the cards now rise with the screen in one motion
  instead of vanishing for a moment once it lands, and closing eases out from
  the first frame instead of starting slowly; the screen no longer fades over
  the page on the way down.

- **Customize bar** (Settings › Bar & gestures): one page with a small bar
  at the top that changes the moment a choice does, and every choice under
  it: presets, the buttons with their order, swipes, pull for a new tab, page
  title, tabs-screen shortcuts, reduce motion and restore defaults.

- **Rubber bar**: pull the bar up and it bends under the finger like jelly,
  the page dims and a + rises above it; let go on the + for a new tab, or
  anywhere else and the bar springs back with a wobble (Settings › Bar &
  gestures › Pull the bar up for a new tab).
- **Springier tabs screen**: it rises on a spring, and the cards come up from
  below one after another and land softly.

- **Bar & gestures (Settings), ideas from Osiris 1.2.** Up to three buttons
  of his choice on the bar (presets: as it was, Classic, Reading, Power user,
  or his own), a swipe up and a swipe down on the bar that do what he picks,
  the page title instead of the site's name, up to three shortcuts on the tabs
  screen, and Reduce motion (Bab's animations end at once, no buzz). All of
  it starts off, so the bar is as it was.
- **Search settings**: a box over the settings narrows the list to the rows
  that say every word he typed, in English or Arabic.

- **Grab media sees what the page fetched**, not only what is written in it:
  the browser's own list of loaded files (resource timing) joins the links,
  so a song or video a script loaded shows up too. Stream pieces and tiny
  pictures stay out.
- **Captures wait for the page to settle.** The whole-page screenshot, Save
  offline and Save as PDF walk the page so what loads on sight loads, then
  wait until it is loaded, no picture is still coming and nothing new has
  been fetched for half a second (six seconds at most), the way headless
  browsers wait for "network idle".

- **Download manager, IDM-inspired phase 2.** Add link reads a numbered
  pattern (`pic[01-20].jpg` is twenty links, brackets multiply) and takes a
  text file of links. The queue can be told to stop at a time, as well as to
  start. A finished file's fingerprint can be compared with the one the site
  publishes (MD5, SHA-1 or SHA-256, read from its length). A download can have
  a speed ceiling of its own. Site logins (Settings › Downloads) send a saved
  user name and password to that one server, over https only, sealed with the
  keystore key. Settings › Downloads exports every download's link as a text
  file, one a line.

- **Download manager, IDM-inspired phase 1.** Dynamic work-stealing: an
  idle connection steals half of the largest piece still being fetched, so
  no worker sits finished while another crawls (`Pieces.steal`). A host
  that answers 429/503 to a crowd is remembered and started with fewer
  connections next time (`ServerMemory.kt`). The download card now offers
  rename, category folder, Wi-Fi-only for that file, and start later, and
  calls out a file he already has before saving a second copy. Queued
  downloads can be told "download this first", each row shows a piece map
  of its connections, and a finished file's details show its SHA-256
  fingerprint, copyable (`Fingerprint.kt`).

- **Passkeys.** Where the engine supports WebAuthn, a site can sign him in
  with a passkey through Android's credential manager, answered for the
  site's own origin (`WebEngine.kt`, `CREDENTIAL_MANAGER_SET_ORIGIN`).
- **Renderer-crash recovery.** If the engine process behind a tab, a
  private tab, a web app or a link preview dies, Bab rebuilds the view and
  reloads the page instead of being killed with it (`onRenderProcessGone`).
- **Back-bounce protection.** A redirect page that throws him forward to
  the page he just left is skipped on the next Back (`BackBounce.kt`).
- **Address-bar commands.** Typing `>` in the address bar offers commands
  for Bab's own places — settings, downloads, history, bookmarks, private
  tab, reader, desktop site, new tab, Spaces, find, read later, reload —
  named in English or Arabic (`Commands.kt`).
- `docs/FEATURES.md`: the living feature list, updated with every
  user-visible change.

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
