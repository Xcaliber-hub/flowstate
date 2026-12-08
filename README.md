# Flowstate

A native Android focus app built with Kotlin, Jetpack Compose, Material 3, Hilt, Room and DataStore. This is the **Flowstate** project (`com.flowstate.focus`), not Stride.

## Screenshots

<table>
  <tr>
    <td align="center"><img src="screenshots/focus.jpg" width="260" alt="Focus timer"><br>Focus</td>
    <td align="center"><img src="screenshots/home.jpg" width="260" alt="Home dashboard"><br>Home</td>
    <td align="center"><img src="screenshots/tasks.jpg" width="260" alt="Tasks"><br>Tasks</td>
  </tr>
  <tr>
    <td align="center"><img src="screenshots/syllabus.jpg" width="260" alt="Syllabus tracker"><br>Syllabus</td>
    <td align="center"><img src="screenshots/statistics.jpg" width="260" alt="Statistics"><br>Statistics</td>
    <td align="center"><img src="screenshots/productivity.jpg" width="260" alt="Productivity score and heatmap"><br>Productivity</td>
  </tr>
</table>

## 1.9.7: The actual GIF-send fix — threading

- The media uploader does blocking file/network I/O but was called from the view model's main-thread scope, so Android killed the socket work with a messageless `NetworkOnMainThreadException` — which the chat then showed as a generic "Something went wrong". (Push sends never hit this because they run on the repository's own scope.) The upload now runs on the IO dispatcher. This was the real blocker in 1.9.4–1.9.6; the 1.9.6 keyboard-URL handling stays and is still needed for KLIPY keyboards.

## 1.9.6: Keyboard compatibility fix for chat GIFs

- KLIPY-based keyboards (Clink and friends) do not hand over a local file when you pick a GIF — they commit an https URL, as the content URI or the link URI. 1.9.5 only knew how to read local files, so those sends failed with a generic error. The uploader now tries every shape (local stream, content URL, link URL) and downloads what it is given, still under the same 10 MB cap.
- Read/upload failures now show their actual reason on the chat error line instead of "Something went wrong".

## 1.9.5: Chat media moves to Cloudflare (still free)

- **Why:** 1.9.4 sent GIF/sticker files to Firebase Storage — which turns out to need the Blaze plan (the project is on Spark, so no bucket exists at all). Nothing else about the feature changes.
- **Now:** uploads go to the push Worker's new `POST /media/upload`, stored in a Workers KV namespace (`flowstate-media` — part of the free Workers plan; Cloudflare R2 wanted a card on file) and served back from the Worker at `/media/<uid>/<uuid>.<ext>`; deleting a message deletes its file through the same route. The Worker checks the sender's Firebase ID token exactly like it does for pushes; files are capped at 10 MB, images only, readable by anyone with the unguessable link. Setup is step 5 of `push-worker/README.md` (create the namespace, bind it as `MEDIA`, re-deploy the Worker) — until that is done, GIF sends answer "GIFs aren't set up on the server yet" and text chat is unaffected.
- The `firebase-storage` dependency and `firebase/storage.rules` from 1.9.4 are gone again; the Firestore rules change from 1.9.4 still stands (media fields on messages) and still needs publishing.

## 1.9.4: GIFs and stickers in group chat

- **Send from the keyboard.** The chat field now accepts rich content from Gboard, SwiftKey, Fleksy and friends: pick a GIF or sticker in the keyboard and it is sent as a message. (The field is a small native text view hosted in the Compose bar — that is what keyboards commit GIFs to; drafts, the typing note and edit mode work as before.)
- **Stored in Firebase Storage.** The file uploads to `chat_media/<your uid>/` and the message carries its download URL, type (`gif`/`sticker`) and size. 10 MB cap, enforced in the app and in the Storage rules. Deleting a media message deletes its file too.
- **Animated in the chat.** Coil renders the media (220dp, rounded, spinner while it loads), with the animated decoders registered app-wide — ImageDecoder on Android 9+, Coil's GIF decoder below. Tap a GIF or sticker for the full-screen viewer.
- **Everything else treats media as a message.** Replies to and with GIFs work (quotes show "GIF"/"Sticker"), the group list preview shows the same labels, and the long-press sheet keeps Reply / Seen by / Delete for everyone — Copy and Edit hide on media-only messages, which have no text.
- **Rules, in the repo.** `firestore.rules` accepts the new fields and empty-text media messages; the new `firebase/storage.rules` covers the uploads. Both still need publishing in the Firebase Console (Firestore and Storage rules) before media messages are accepted — until then they fail like any message the live rules reject.

## 1.9.3: Fluent 3D emoji in group chat

Every emoji in group chat is now drawn as Microsoft's 3D **Fluent Emoji**, so it looks the same on every phone instead of depending on the phone's emoji font.

- **Where:** message bubbles, quoted replies (in bubbles and above the message box while replying or editing), the long-press sheet's preview, sender names, "Seen by" names, the typing line, conversation starters, the newest-message preview on the Group chat pill, emoji pings (the pop-up in `EmojiInbox`, "sent you 🔥", the emoji tray and the send button on a member's profile, and the "Sent 🔥" line).
- **Big emoji:** a message of just 1 to 3 emoji is shown at about 40 sp per emoji, without a bubble (a reply keeps its bubble so the quote stays attached). This applies with either setting.
- **Every emoji, every skin tone:** ZWJ sequences (🧑‍💻, 🏳️‍🌈, 🤦🏻‍♂️), keycaps (1️⃣) and all five skin tones. An emoji with a skin tone Fluent lacks falls back to its default yellow; one Fluent does not draw at all is shown as normal text. Fluent has **no country flags** (🇮🇳) and no multi-person family/couple emoji (👨‍👩‍👧), so those stay in the phone's font.
- **Setting:** Settings › Appearance › **Chat emoji**: *Fluent 3D* (default, also for people updating) or *System* (the old look).
- **The message box keeps the keyboard's emoji.** A text field cannot show inline images, so what you type looks like your phone's emoji until it is sent.
- **Nothing changes in what is sent:** messages and pings stay plain Unicode in Firestore; copying a message copies the real emoji, and TalkBack reads them as before. No Firestore, rules or database change.
- **Assets:** 3,145 WebP images (96 px, with alpha) in `app/src/main/assets/fluent3d/` named by codepoints (`1f44d_1f3fd.webp`), about **9.0 MB**, plus 256 px copies of the eight emoji pings (39 KB) in `fluent3d_large/`. The APK grows by roughly that much. Regenerate with `python3 tools/fluent_emoji/build_assets.py` (needs Pillow; downloads the repo's 3D PNGs and metadata).
- **Performance:** images are decoded off the main thread into one shared in-memory cache (about 1/32 of the heap, 4 to 16 MB), so an emoji seen once draws instantly afterwards and nothing flickers while scrolling.
- **Licence:** Fluent Emoji is © Microsoft Corporation, MIT licence; see `NOTICE.md` (also shipped in the app as `assets/licenses/fluent-emoji-LICENSE.txt`).
- Code: `ui/components/FluentEmojiParser.kt` (pure Kotlin: emoji clusters and asset names, with JVM tests in `FluentEmojiParserTest`), `ui/components/FluentEmoji.kt` (`EmojiText`, `EmojiGlyph`, cache, `LocalChatEmojiStyle`).
- Android version code is **47** (version **1.9.3**), same signing key.

## 1.8.8: Ten glass home-screen widgets, and Liquid glass UI

Long-press the home screen › Widgets › Flowstate. The two 1.8.5 widgets are redesigned in place (same class names, so ones already on the home screen carry over) and eight are new:

| Widget | Size | What it shows |
| --- | --- | --- |
| Focus ring | 2×2 | Ring for the phase, subject, live time, "Round 2 of 4", stop / pause-resume / skip. Idle: "Ready" and a start button. |
| Now focusing | 4×1 | Round ring ("2/4"), status dot with FOCUSING / PAUSED / BREAK, subject, "Break at 5:41 pm", big time, play/pause. Idle prompt. |
| Quick start | 4×1 | 25 min Pomodoro (filled with your accent), 50 min Deep work, Stopwatch, 5 min Break. Starts through the timer service and follows *Strict by default*; while a session runs here or on your PC it opens the app instead. |
| Exam countdown | 2×2 | Next exam (pinned, else nearest), days to go, date, syllabus bar and "41 of 72 chapters done" when a bundled syllabus matches the exam's name. |
| Daily progress | 4×2 | Today's time, % of goal with a bar, sessions, streak and this week's bars (today in the accent). |
| Streak heatmap | 2×2 | Current and best streak, last 28 days shaded by focus vs. your daily goal. |
| Today's tasks | 2×2 | Up to four tasks due today (plus open undated/overdue ones), tick boxes that work from the home screen, "2 of 4", "+ Add task" opens Tasks with the add sheet. |
| Group focus | 4×2 | Group, "3 of 8 live", up to three live members with avatar, subject, a bar and minutes. Status messages unchanged. |
| Syllabus rings | 2×2 | One ring per subject (four for IAT) for the exam picked on the Syllabus tab, and "Up next". |
| Break mode | 2×2 | Teal glass, break label, live countdown, a tip, Skip break and pause. Outside a break: the time to your next Pomodoro break, or a "Start a 5 min break" button. |

- **Theme sync.** Widgets use the app's palette: the chosen accent preset (all seven, Slate included) as a brighter variant on dark glass and the app's own accent on light glass; with dynamic colour on Android 12+, the wallpaper accent (`system_accent1_200` dark, `system_accent1_600` light). Light / dark / system mode is followed, and a system dark-mode or wallpaper-colour change redraws them. Text on the accent is #17131F or white, whichever reads better. Syllabus rings: accent, then teal and blue, skipping one too close in hue to the accent.
- **Glass:** 28 dp corners, translucent gradient, top sheen and a 1 dp white rim (`widget_glass_dark/light`, teal `widget_glass_break_*`). One layout per widget; dark and light are switched at runtime, so the `_light` layouts are gone.
- **Battery:** the time is a Chronometer that ticks on the launcher's side; nothing in the app runs every second. Widgets refresh when what they show changes (timer state, theme, tasks, exams, syllabus progress, group presence, sessions), at midnight (a self-re-arming, non-waking alarm), and on Android's 30-minute update. While a phase runs, rings step about once a minute (non-waking alarm, only while a timer widget is placed).
- **Timer actions** go to `TimerService` (`QUICK_START`, `START_BREAK`, `SKIP`, `PAUSE`, `RESUME`, `STOP`). New `TimerEngine.skipPhase()`: skips a break, or ends a Pomodoro focus block early (time so far recorded as not completed) and starts its break. Strict focus hides pause, stop and skip on the widgets, as in the notification.
- Refresh requests are now coalesced per widget instead of dropped, so the last change of a burst is never lost. The 1.8.7 Hilt fix is kept: `FlowstateWidgetProvider` calls `super.onReceive` first.
- Android version code is **42** (version **1.8.8**). No database, Firestore or rules change (one new read query on `tasks`).

### Liquid glass UI
### New
- **Liquid glass UI** (Settings › Appearance › Glass UI). Under the Glass UI switch, a new choice:
  **Liquid glass UI** or **Frosted glass UI**. Frosted is the look from before, unchanged.
  Liquid, after iOS 26: the bottom navigation bar (and its collapsed circle), the floating timer bar
  and the top bar (back button, title pill and options button) become clear glass. What scrolls
  behind stays visible and only lightly blurred, bends and magnifies toward the curved rim like a
  thick lens, fringes faintly into a rainbow at the edge, and a bright rim catches the light on the
  top-left and bottom-right.
- **Drag-to-switch lens.** With liquid glass, the selected tab sits in a small glass droplet. Press
  the nav bar and drag: the droplet swells into a clear bubble that magnifies the bar under it, with
  a rainbow edge, then springs back into a droplet on the tab you let go on.
- Fresh installs start on liquid glass; people updating keep frosted glass until they switch.
- Both themes and the accent colour are respected; a light scrim inside the glass keeps labels
  readable over busy content.

#### Devices
- Android 13 and newer: full liquid glass (AGSL shader: refraction, chromatic edge, specular rim, lens bubble).
- Android 12 / 12L: a "clear glass" version: light blur, lighter tint, stronger rim and highlights; no refraction.
- Older Android: the frosted fallback, as before.

#### Removed
- **Liquid UI** setting and its effects (breathing cards, the wobbling progress ring glow). The nav's
  springy motion now comes with liquid glass instead.
- **Side navigation** (experimental): the left-edge rail, the daily-goal water bar and the
  "Goal bar on top" switch. The floating bottom bar is always used. Saved values for these old
  settings are ignored.

## 1.8.7: Stability, and group chat drafts that stay put

No device crash logs were available; these fixes come from a static review of the 1.8.6 source and release APK. See `stability_report.md` (shipped alongside this archive) for each issue, its confidence and the reasoning.

### Group chat: the typed message no longer disappears

- **The unsent message is kept per group on the phone** (`ChatDraftStore`), written as you type and read back when the chat opens. Until 1.8.6 it lived only in the chat screen's saved UI state, which Android throws away whenever the chat screen is closed.
- **The chat no longer closes itself after Android killed the app in the background.** Coming back restores the chat before your account and groups have reloaded; the chat saw "no group" and left at once, taking the draft with it. It now waits up to 10 seconds for them, and the group you last opened is remembered, so the same chat comes back.
- **Tapping a chat notification while a chat is open** switches the group instead of closing the chat and opening a new one.
- **Edit keeps what you were writing.** Edit used to replace the message you were typing with the edited message's text, and Cancel then emptied the box. Your text is set aside and put back after the edit is saved or cancelled. Edit mode also survives rotation (before, the edited text stayed in the box and could go out as a new message).
- **Sending works offline and on slow connections.** 1.8.5 kept the text in the box, with Send disabled, until the server confirmed it, which never happens offline. Firestore keeps a sent message on the phone, shows it at once as pending and delivers it when online, so the box now clears right away. If the server rejects the message, its text comes back in the box (or as the group's draft if you have left the chat). The failure handling now runs even if you leave the chat first; before, leaving the chat while a send was pending skipped it. Conversation starters never touch the box.
- An empty cached group list (opening offline) no longer clears the selected group, and the chat reconnects by itself if the account session is refreshed while it is open.

### Crash fixes

- Background work (cloud session sync, the timer lock, chat topic subscriptions, session recording, widget refreshes, ambient audio) ran in coroutine scopes without an error handler. On Android, any unexpected exception there crashes the whole app. These scopes now log the error and keep the app running (`util/AppScopes.kt`), and the known failure points are caught where they happen.
- Groups: listener bookkeeping was changed from the main thread and from background threads at the same time. Signing up runs the account setup twice at once, which could crash with ConcurrentModificationException. That bookkeeping is now synchronized.
- The timer service no longer cancels a start request that is already on its way when it shuts down (Android 9+ crashes the app with "startForegroundService() did not then call startForeground()" in that case). A refused foreground-service start from the Focus screen is logged instead of crashing.
- Layout crashes on narrow windows (split screen, largest display size): the collapsing nav bar and the ambient sound sliders could throw "Cannot coerce value to an empty range".
- In-app updates: a disabled Download Manager, missing storage or a missing installer screen no longer crashes the app. The update card shows "failed" instead.
- Corrupted settings, ambient or device files (for example after power loss mid-write) are reset to defaults instead of making every write fail.

### Widgets

- **Widgets now refresh when asked.** Hilt injects the widget's data source inside `onReceive`, and the refresh branch skipped that call. Every refresh (opening the app, a new session, a change in group presence) failed quietly on an uninitialized property, so widgets only updated on Android's 30-minute timer. A refresh request can no longer throw on devices without widget support.

### Other

- Avatars are decoded once at half size and shared. Before, every avatar on screen decoded its own full-size 464 px copy on the main thread.
- Android version code is **41** (version **1.8.7**), so a build signed with the existing release key can install over 1.8.6. No Firestore rules or cloud-data changes.

## 1.8.6: Fix Android widget loading

- The Daily progress and Group focus widgets used generic `View` elements for decorative bars. Android's `RemoteViews` does not support that class, which can make the launcher show its widget error placeholder. Replaced those decorative elements with supported `ImageView`s in all light and dark layouts, and added a regression test that checks every widget layout for unsupported classes.
- Android version code is **40** (version **1.8.6**), so a build signed with the existing release key can install over version 1.8.5. No Firebase, Firestore or cloud-data changes were made.

## 1.8.5: Daily progress and Group focus widgets

- **Daily progress widget:** shows today's focused time, goal progress, session count and streak. It reads the same Room history, daily goal and local-time date/streak calculations as the Focus and Statistics screens.
- **Group focus widget:** shows the currently selected group's active focus count, up to three preset avatars and the first two members' elapsed focus time. Presence older than two minutes is treated as stale and is not counted as live.
- Both widgets use rounded translucent glass surfaces with fully opaque text for contrast. They refresh on app foregrounding, session inserts/deletes and group presence changes; Android's periodic widget refresh is also enabled. Tapping the Daily progress widget opens Flowstate; tapping Group focus opens that group.
- **Chat send/edit drafts are preserved:** the composer now clears only after Firestore accepts the write. Failed sends/edits leave the submitted text available for correction or retry, and newer text typed while a request is pending is not cleared.
- Android version code is **39** (version **1.8.5**), so a build signed with the existing release key can install over version 1.8.4. No Firestore rules change is required.

## 1.8.4: subject picker on Focus

- **Pick a subject instead of typing one.** The "Subject (optional)" field on Focus is now a row of pills: Physics, Chemistry, Maths, Biology and **+ Custom**. Tap one to select it, tap it again to clear it (a session can still have no subject). The row scrolls sideways; the selected pill is filled, the rest are outlined, on glass when Glass UI is on.
- **+ Custom** opens a small dialog to type any subject. It shows as a selected pill, and the last three custom subjects come back as pills next time (kept in settings on this phone). A syllabus "Focus on this" chapter, such as "Physics – Rotational motion", shows as a selected custom pill; long names end with an ellipsis.
- **Statistics:** the subject filter bar added in 1.8.3 is gone again, on Android and Windows. The Subjects breakdown is unchanged.

## 1.8.2: collapsing nav bar and a floating timer bar

- **The bottom nav never hides any more.** Scrolling down shrinks the pill, with a spring, into a circle on the left that shows only the current tab's icon; scrolling up, tapping the circle or switching tabs brings the full bar back. Every tab now shows its icon and label, with one highlight that slides between them.
- **Drag to switch.** Press the bar and slide sideways: the highlight follows your finger and lands on the tab under it when you let go. Taps work as before.
- **Floating timer bar.** While a session is running or paused, a glass bar shows the subject (or Focus / Break), the round for Pomodoro, the live time left (time spent for the stopwatch) and a play/pause button. Tapping it opens Focus. It sits above the nav; when the nav collapses it slides into the same row, beside the circle, like a music app's mini player. It is hidden on Focus and Exams, which already show the timer, and strict focus keeps its pause button disabled. Lists get extra bottom padding while it shows.
- Glass UI off gives both bars the solid look. The side dock is unchanged.

## 1.8.1: Windows performance, and the missing sessions fix

### Missing sessions (Android and Windows)

Users reported that "some sessions have somehow disappeared". Several separate causes were found and fixed. None of the fixes ever deletes a local session because it is missing from the cloud; only an explicit "deleted" mark removes one.

- **Windows: the session pull got stuck on big batches.** It paged with "updatedAt greater than the newest seen", 300 at a time. A batch upload (the phone's first sync sends up to 400 sessions in one commit) gives every session the same server time, so the rest of the batch was skipped for good, or, with sub-millisecond times, the same 300 came back on every poll and nothing newer was ever pulled (and each poll re-read 300 documents). The pull now pages with a cursor on (updatedAt, document name) and remembers it (`sync.json` → `pullCursor`).
- **Windows: a second copy of the app erased sessions.** With close-to-tray on, opening Flowstate again from the Start menu started a second copy; each copy rewrote the whole `sessions.json` from its own memory, so one copy's new sessions vanished at the other's next save. Flowstate now runs once per user (`SingleInstance`, `instance.lock` in `%APPDATA%\Flowstate`); a second launch brings the running window forward and exits.
- **Windows: an unreadable `sessions.json` loaded as an empty history**, which the next save then wrote over the file. Now the damaged file is kept as `sessions.json.corrupt-<time>`, and the last good copy (`sessions.json.bak`, kept before every replace) is used, or else every session that still decodes. Writes are flushed to disk (fsync) before the rename and retried if the file is briefly locked. This applies to every store file.
- **Both: own sessions were never restored from the cloud.** Every device skipped cloud sessions carrying its own device id, assuming it still had them. A local history lost to an app-data restore from an older backup, a reinstall, or the Windows causes above could never come back. Own sessions missing locally are now restored, and each account pulls its whole history once after updating to 1.8.1, which brings back every session still in the cloud.
- **Both: one rejected session blocked the rest.** Uploads went in batches of up to 400, and a batch is all-or-nothing, so one session the rules refused kept the whole batch off the cloud for good. Android now writes each session on its own; Windows retries a rejected batch one session at a time. Two sessions with the same start time no longer share one cloud document (the second gets `<device>_<startedAt>_<rowId>`); on Android that collision made marking the second one throw and stopped every later upload.
- **Android: Today's sessions showed only the first 8 of the day.** The card is oldest first and drew 8 rows, so from the 9th session of a day on, each new one looked as if it had vanished. It now shows them all.
- **Android: a hiccup in the sign-in state wiped the PC's sessions.** Any moment the account read as signed out (an auth restore race at launch) ran the sign-out cleanup. Pulled sessions are now forgotten only on a real sign-out, and only rows that came from the cloud, so signing in again brings them back. Rows pulled for a different account are dropped when another account signs in.
- **Both: a different block was dropped on a handoff.** When another device claimed the timer, this device stopped its session without recording it, assuming it was the same block continuing there. If it was a different block (another subject or plan, an earlier start, or a pause left overnight that no device could have taken over), its focus time is now recorded first (`HandoffPolicy`).
- **Both: sessions recorded while signed out after the first sign-in were never uploaded.** The claim of signed-out sessions ran once per account; it now runs on every sign-in (still only when no other account has used the device).
- **Windows: the delete confirmation could land on the wrong row.** Its open state was tied to the row's position, so a pull or a finished block shifting the list moved it onto another session. Rows are keyed by id, the id is fixed when the dialog opens, and the dialog names the session. A delete made offline or while signed out is remembered and its "deleted" mark is sent later on both platforms, so the re-pull does not resurrect it.
- Checked and not a cause: Room migrations 2→3 and 3→4 only add tables and there is no destructive fallback; the Firestore rules accept 60-character subjects (they allow 80 characters, counted in characters, so Hindi subjects fit too; new emulator test); days are grouped by start time in local time (a session that starts at 23:30 is listed under that day).
- **No Firestore rules change.** Nothing to republish.

### Windows performance

Measured headless with `gradle :desktop:perfProbe` (real `App` composable, 1440×900):

| Scenario | Recomposed scopes/s, 1.8.0 → 1.8.1 | UI CPU ms/s, 1.8.0 → 1.8.1 |
| --- | --- | --- |
| Focus, idle | 4.2 → 0 | 71.3 → 0 |
| Focus, timer running | 4.3 → 4.0 | 81.3 → 9.9 |
| Focus, locked (phone runs the timer) | 4.5 → 5.0 | 128.1 → 13.7 |
| Groups (8 members, 1 live, 50 messages) | 77.8 → 5.0 | 179.1 → 11.4 |
| Stats (1,500 sessions) | 4.3 → 0.5 | 70.2 → 1.6 |

- **The clock no longer recomposes the whole window.** `now` was read at the top of `App` every 250 ms, so the whole window redrew four times a second even when idle. The clock (`ui/Clock.kt`) is now read only by the few places that show time, ticks once per second on the second, and only while something is counting; idle the window does not redraw at all (4 redraws/s → 0).
- **Background gradients are cached:** the two full-window radial gradients are painted once per window size into a bitmap and then just copied.
- **The locked card's blur is replaced by a translucent wash.** The blur re-filtered the Focus screen behind it on every frame.
- **Fake shadows:** the leaderboard pills' soft shadow is three stacked translucent copies of the shape instead of a real (blurred) shadow.
- **The daily-goal water bar is still when idle;** its surface drifts only while a timer runs.
- **Saves happen off the UI thread and are batched.** JSON files are written by one background writer; quick successive saves collapse into one write of the latest value, and pending writes are flushed on exit.
- **Sync marking is batched:** uploaded sessions are marked synced with one update and one write per batch instead of one per session.
- **Avatars are pre-scaled** to their display size once instead of being scaled on every draw.
- **JVM flags:** bounded heap (`-Xms64m -Xmx768m`), G1 with a 20 ms pause target.
- **Settings › Graphics:** pick the renderer (Automatic, Direct3D, OpenGL, Software); applied at the next launch, and the active one is shown. Software rendering is the usual cause of lag on PCs whose GPU driver is blocklisted. The `SKIKO_RENDER_API` environment variable still works.
- **Groups no longer throws an uncaught exception when offline.**

## 1.8.0: syllabus tracker (JEE, NEET, IAT)

- **Tasks | Syllabus.** A segmented toggle at the top of Tasks switches between your tasks and the syllabus tracker, and remembers the last tab. The top bar reads "Syllabus · JEE Main" with the exam's overall progress; its menu picks the exam (JEE Main, NEET, IAT), as do the chips under the toggle.
- **Bundled chapter lists.** `app/src/main/assets/syllabus.json` holds the official syllabi (JEE Main 2027: Physics 29, Chemistry 21, Mathematics 22; NEET UG 2027; IAT 2027) under NCERT chapter names. Parsed once by `SyllabusParser`.
- **Seven steps per chapter:** Chapter done, Rev 1–4, PYQs and Mocks. The overview shows an overall card (D-day from a matching exam on the Exams screen, revisions logged, source) and one card per subject with a ring, "Up next" and bars for how many chapters reached each step. A subject opens a screen with All / In progress / Not started filters and a tick row per chapter; tapping a chapter opens a sheet with the dated checklist, a PYQ sets counter (ticks itself at the target, 6 by default, tap the count to change it), a mocks counter, a note and **Focus on this**, which opens Focus with the chapter as the session's subject.
- **Revision suggestions:** Rev 1 three days after the chapter, Rev 2 seven days after Rev 1, Rev 3 fourteen after Rev 2, Rev 4 thirty after Rev 3 but no later than the day before the exam.
- **Shared chapters are ticked once across exams.** Progress is keyed by subject plus the normalised chapter name, not by exam, so a chapter that JEE, NEET and IAT all list (say Physics › System of Particles and Rotational Motion) is one record: tick it under JEE and it shows as done under NEET and IAT too. The chapter sheet says "Also in NEET · IAT".
- **Local only.** Progress lives in Room (database version 4, new table `syllabus_progress`, `MIGRATION_3_4`; sessions, tasks and exams are untouched). Nothing is uploaded: no Firestore or rules change. `MigrationSchemaTest` now checks 1→2→3→4 and 3→4 against the exported v4 schema.
- Session subjects can now be 60 characters (was 40) so the longest chapter names fit; the cloud already allows 80.
- **Windows app: Groups no longer empty themselves.** A Firestore `runQuery` answered with HTTP 200 can still carry an `{"error": …}` entry or be cut off; it used to be read as "no groups" and the list showed "No groups yet". Now an error entry, a truncated body or a nameless document fails the poll and the last good list stays; a non-empty list only empties after two empty polls in a row or a confirmed leave/delete. The groups poll survives any error and retries with backoff (5 s doubling to 5 min), requests retry once with a refreshed ID token on 401/403, and only a definitively revoked refresh token signs the PC out (other 4xx from the token endpoint no longer do).

## 1.7.2: bug fixes and this week's sessions

- **One notification, sounds that start in the background.** The ambient sounds no longer have their own foreground service. `TimerService` now hosts both the timer and the mix (`foregroundServiceType="specialUse|mediaPlayback"`), stays up while either is active and shows a single notification (timer line, sound status and a "Stop sounds" action). Before, Android 12+ refused to start the separate sound service when a Pomodoro focus block started by itself with the screen off, and a session showed two notifications.
- **Phases end on time with the screen off.** A phase-end alarm (`PhaseAlarm`, `setExactAndAllowWhileIdle`; `USE_EXACT_ALARM` on Android 13+, `SCHEDULE_EXACT_ALARM` up to 12) wakes the phone when a focus block or break ends. The coroutine timer alone runs on the monotonic clock, which stops in deep sleep, so alerts and the next phase could arrive minutes late. A phase is never finished early (a stale alarm just re-arms).
- **Dates roll over at midnight.** D-Day countdowns, the Focus subtitle, "Today", streaks, the daily-goal bar and Statistics follow the date (`data/time/Today.kt`) instead of the day the screen was opened.
- **Ambient audio hardening.** `RawSampleLoader` reads channels, rate and encoding from the decoder's output format, converts float PCM, cannot spin on a decoder that never signals end of stream, and returns null instead of throwing; a failed decode is retried. Recordings are prefetched when a sound is switched on, and asking for one allocates nothing on the audio thread. The audio thread rebuilds its `AudioTrack` if the audio server dies instead of spinning at full CPU.
- **Chat pushes retry.** The push request to the Worker retries twice (backoff, a fresh ID token on 401) and always closes its connection. The Worker answers a malformed token with 401 instead of 500 (redeploy `push-worker/worker.js` to pick that up; optional).
- **Room schemas are exported** to `app/schemas`, and `MigrationSchemaTest` checks migrations 1→2→3 against the exported v3 schema on the JVM.
- Lint: the Remote-timer card's ticking clock, per-call date formatters; internal Settings links show a chevron instead of the "opens in browser" icon.
- **New: Settings › Data › This week's sessions.** Monday to Sunday of the current week (local time), grouped by day with each day's total, newest first. Hold a session to delete it: same row, same confirmation and same delete path as the Focus screen's "Today's sessions" (`SessionDeleter`), so stats, streaks and the synced cloud copy update the same way.
- No Firestore rules change.

## 1.7.1: recorded rain, waves and café, plus crickets

- **Rain, Waves and Café are now real recordings**, and there is a new **Crickets** sound (night field), so the player has seven chips: Rain, Library, Brown noise, Café, Fireplace, Waves, Crickets. Library, Brown noise and Fireplace stay synthesised.
- The recordings are seamless loops in `app/src/main/res/raw/ambient_{rain,waves,cafe,crickets}.ogg` (48 kHz Ogg Vorbis, about 1.5 MB together): Waves 51.5 s stereo, Café 12.0 s stereo (cut on a whole number of beats of the music), Rain 12.5 s stereo, Crickets 50.7 s mono. Each loop's end is crossfaded into its start (equal-power, 2 to 3 s) and all are matched in loudness to the synthesised sounds.
- `SampleVoice` (in `service/ambient/AmbientSynth.kt`) plays them inside the same mixer as the synthesised voices, with the same per-block volume glide. A recording is decoded once (MediaExtractor + MediaCodec, `RawSampleLoader`) on a background thread the first time its sound is turned up, then kept in memory; it is silent for that moment and fades in.
- The saved mix is stored by sound name, so existing mixes keep working; Crickets starts off.
- Credits and licences for the recordings are in `NOTICE.md` (Pixabay Content License and Mixkit Sound Effects Free License). No Firestore rules change.

## 1.7.0: exam countdowns and ambient sounds

- **Exam countdowns.** A D-Day card on Focus (under the ambient player, above the Today/Streak tiles) shows "D-76 · Name" and the date. Swipe or tap it to step through the exams you chose; the pinned exam comes first, otherwise the nearest. Past exams drop off the card and show as **Done** on the Exams screen. The chevron opens a picker: tick which exams show on Focus, set each date with the Material date picker, pin one as main, rename or delete, add one, or open **All exams** (hero countdown with wavy progress, upcoming list, done list). The app starts with no exams. Stored in Room (database version 3, `MIGRATION_2_3` adds an `exams` table; earlier migrations unchanged). Local only, so there is **no Firestore rules change**.
- **Ambient sounds.** A player bar right under the timer card: play/pause, the mix name, sound chips (Rain, Library, Brown noise, Café, Fireplace, Waves) and a mixer sheet with per-sound and master volume, **Auto-pause on breaks** and **Follow the timer** (Off / With focus / 30 min). The mix is saved (DataStore `ambient`). Sound keeps playing with the screen off through the app's foreground service (since 1.7.2 the timer's `TimerService` hosts the sound too, with a "Stop sounds" action).
- **No audio files** (until 1.7.1, which replaced Rain, Waves and Café with recordings). Every sound was synthesised on the phone in real time (`service/ambient/AmbientSynth.kt`): filtered and modulated noise plus randomly timed events (fire crackles and pops, page turns, pencil strokes, distant footsteps). See `NOTICE.md`.

## 1.6.0: Flowstate for Windows, one-device timer, synced stats

- **Windows app** (`desktop/`, Compose Multiplatform for the JVM): Focus (Pomodoro, Countdown, Stopwatch, breaks, strict mode, "Still focusing?" check-ins), Stats, Tasks, Groups (leaderboard, live focus, group chat with replies and "Seen by") and Settings, in the same Slate glass look with a floating nav capsule and the daily-goal water bar. Sign in with the same email and password as on the phone. Phase ends show a Windows notification from the tray icon with a short chime; closing the window keeps Flowstate in the tray. App blocking stays phone-only: Windows has no equivalent of the Android focus guard.
- **The timer runs on one device at a time.** `users/{uid}/state/activeTimer` names the device running it. Open the PC while the phone is mid-session and the PC shows "Focus is running on your phone" with **Take over here** / **Keep on phone**; the phone shows the same card in reverse ("Running on your PC"). Taking over moves the session (phase, time left, subject, Pomodoro round) and the other device stops without double-counting it.
- **Stats sync** between phone and PC (`users/{uid}/sessions`). A session done on either device counts in both devices' history, daily goal, streak and group weekly/today totals. Existing local history is uploaded once on first sign-in. Deleting a session removes it everywhere. Signed out, everything stays local as before.
- The Android updater still takes the `.apk` from a release that also carries `Flowstate-<version>.msi`; the Windows app checks the same releases for a newer `.msi`.
- **Publish `firebase/firestore.rules` (1.6.0) to flowstate-241f0** before using the timer lock and sync; until then the Windows app shows a "publish the rules" message and the phone keeps working as in 1.5.0.

Build the Windows installer on Windows with `gradle :desktop:packageMsi` (JDK 17), or let the "Build Windows app" workflow attach it to the release. Run it locally with `gradle :desktop:run`.

## New in 1.1

- A Groups navigation tab, with email/password account creation, sign-in, password reset and sign-out.
- Private groups: create a room, join using a 12-character code, share an invite, switch groups and leave.
- A weekly leaderboard with bundled preset avatars or circular initials, rank, focus totals and a highlighted current-user row. Group weeks run Monday–Sunday in India Standard Time (IST, Asia/Kolkata), resetting at Monday 00:00 IST for every member.
- A Live tab inspired by the supplied references: focusing members in an avatar grid with elapsed timers, an invite tile, a separate “Not focusing” section and a shortcut to the existing focus timer. Stale presence is not presented as an ongoing live session.
- Editable profile names and a preset-avatar picker with Sprout, Sunbeam, Moon, Fox, Orbit, Summit, Cloud, Ember, Turtle, Jelly, Comet and Bloom. Avatar IDs are persisted in Firestore; artwork is bundled and initials remain available. No photo uploads or Firebase Storage.
- The supplied owl replaces the launcher and splash artwork. The pale outer border and corner decoration are removed. Adaptive icons use a separate full-bleed gray background and transparent owl artwork; legacy-density icons are also included.

## 1.4.4: emoji pings always arrive

Fixed: if the app was opened before the 1.4.3 rules were published, or the connection dropped, the emoji listener stopped for good and that person never saw incoming emojis. It now retries every 15 seconds and re-listens each time the app comes to the front.

## Emoji pings (1.4.3)

Open a friend's profile in a group by tapping them on the leaderboard or in the live room. Tap the round emoji button to the left of their avatar and pick one: 🔥 💪 👏 📚 🎯 ☕ 👀 😴. The next time they open Flowstate, it pops up over the app with a jelly bounce, showing who sent it and from which group. They can tap Nice to clear it, or Send one back. If you send again before they've seen it, the new emoji replaces the old one, so nobody gets spammed.

Settings › About now links to the source code on GitHub.

**Publish `firebase/firestore.rules` to flowstate-241f0 before using this.** The new `groups/{gid}/pings` rules only let members of the same group send pings, only allow the eight emojis, and only let the receiver read or clear one. Until you publish them, sending an emoji shows an error. No Cloud Functions are needed, so this works on the free Spark plan.

## Frosted top bar (1.4.2)

The big page titles are gone. Every tab now has a floating frosted top bar: a round back button, a pill with the screen's title and a one-line summary, and on Focus, Statistics and Tasks a round three-line button.

- **Focus**: the pill shows a ring for today's progress toward your daily goal. The menu holds Pomodoro, Countdown and Stopwatch, which replace the old mode chips. It's locked while a timer runs.
- **Statistics**: the menu holds Day, Week, Month and Year, which replace the segmented buttons.
- **Tasks**: the ring shows how much is done. The menu holds All and each category, plus Clear done.
- **Settings and Groups** get the back button and the pill only.

The menu is bouncy in the style of ColorOS. Slide a finger up and down it and a bubble springs after you, stretching like jelly as it moves and wobbling when it lands. The row under your finger swells and ticks, and pulling past the ends rubber-bands. Lift to choose, or just tap. Back goes to the previous tab, or leaves the app from the first one. The progressive blur now runs along the bottom edge too, under the nav bar.

## Frosted-glass navigation (1.4.1)

The floating bottom bar and the side rail are now frosted glass: content blurs behind them as it scrolls, with a soft tint, a top sheen and a thin bright rim. The selected tab is a translucent bubble with a light edge. Real blur needs Android 12+; older phones get a solid tint. The 1.4.0 avatar builder was removed, so avatars are back to the 24 presets. Any built avatar someone saved shows as their initial until they pick a preset. If you published the 1.4.0 Firestore rules, you can republish `firebase/firestore.rules`, but you don't have to.

## Open and build

Open this folder in Android Studio with JDK 17 or newer and an Android 35 SDK. Gradle 8.9 wrapper scripts and the wrapper JAR are included.

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

On Windows, use `gradlew.bat`. Run on Android 8.0 / API 26 or newer. The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk` after a successful local build. For signed releases and in-place updates, follow [Update installation](UPDATE_INSTALLATION.md).

## Enable real groups

The supplied Flowstate Firebase client values are preserved unchanged. No Firebase project, account or backend deployment is created by this source update. The personal timer, tasks, statistics and settings remain local and work without cloud setup. The Groups page clearly explains when cloud configuration is missing; it does not show fake accounts or fake members.

Follow [Groups setup](firebase/GROUPS_SETUP.md): register `com.flowstate.focus` in your Flowstate Firebase project, enable Email/Password Authentication, create Firestore, fill `app/src/main/res/values/flowstate_firebase.xml`, and deploy the supplied Firestore rules. The app uses Firebase Authentication and Firestore only; no Storage bucket or Google Services Gradle plugin is needed. Cross-device sign-in and invites need internet access and the configured backend. Firebase service availability and quotas are managed in your own Firebase project.

See the setup guide for weekly-total accounting and device limitations. This is a focus-accountability app, not a tamper-proof competition; client-reported focus time is not independently verified by a server.

## Existing features preserved

Pomodoro, custom countdown and stopwatch timers; standalone breaks with a break-over notification; foreground-service chronometer notification; strict focus mode; Focus Guard; app blocking through the Accessibility Service; tasks with categories, priorities and deadlines; day/week/month/year statistics and charts; calendar heatmap, streaks and daily goals; theme, dynamic color, accent, Glass UI (liquid or frosted) and CSV export; floating navigation and tablet-friendly content width.

Enable app blocking in **Settings → Focus mode → App blocking service**, then grant the Accessibility permission. Notification permission is required on recent Android versions. Test background timers on real devices, especially manufacturers with aggressive battery restrictions.

## Before publishing

Configure release signing. Review the Accessibility Service disclosure and Play Console declaration, and the foreground-service `specialUse` justification. Test multi-user group operations against your own staging Firebase project before distributing a production build.

## Weekly leaderboard reset

Version **1.1.4** (Android version code **6**) adds hold-to-delete for past sessions, standalone breaks (5/10/15 min or custom) with a break-over notification, a group member profile sheet (weekly focus, league and rank, sessions, average), today's focus time in the Live tab, twelve more preset avatars (24 total), a 16-hour daily goal limit and a shared card depth effect. It hides Start focus while a focus block is running or paused and retires the Flow timer (old Flow sessions still show; a running Flow block resumes as a stopwatch). **Publish the 1.1.4 `firebase/firestore.rules`** so the new avatars and member stats are accepted; until then the app falls back to the 1.1.3 member payload and new-stat fields show "—".

Version **1.1.3** (Android version code **5**) moves the shared group leaderboard week to Monday–Sunday in India Standard Time (IST, Asia/Kolkata). The week and its countdown reset together at Monday 00:00 IST.

## Earlier avatar and visibility update

Version **1.1.2** (Android version code **4**) fixes avatar-save feedback, serializes avatar changes with background group publishing, and replaces old member snapshots to remove rule-incompatible legacy fields. The source already contained all twelve artwork mappings; this was not a missing-image issue. See [Update installation](UPDATE_INSTALLATION.md) to keep the existing signing key and local app data.

The included rules and Firebase CLI target are for project **`flowstate-241f0`**, database **`(default)`**. No live deployment was made. A new source build cannot make a six-avatar ruleset accept the new IDs; publish the twelve-avatar rules to the project actually used by the installed app. The fix reports that project's name and the denied write path.

## Accent-color picker restored

The six original accent presets remain Purple, Teal, Pink, Green, Blue and Orange. Settings now uses explicit 48dp color swatches in a wrapping layout, restoring the missing controls and keeping them reachable on narrow screens. Turn Dynamic color off to choose a preset on Android 12+; with Dynamic color on, wallpaper colors still take priority. Saved accent selection and light/dark contrast palettes are unchanged.

## In-app updates

Flowstate checks the latest GitHub Release on launch and shows an "Update available" pop-up when a newer version exists. Users tap **Update now**, the APK downloads inside the app, and Android's installer opens (the first time, Android asks them to allow installs from Flowstate).

To ship an update: bump `versionCode` and `versionName` in `app/build.gradle.kts` and push to `main`. The workflow builds the signed release APK and publishes a release tagged `v<versionName>` with the APK attached. Every release must be signed with the same keystore, or Android refuses to install it over the old one.

## Check-in

During a focus block, Flowstate asks "Still focusing?" after every 30 min, 1 hr, 1.5 hr, 2 hr or 3 hr of running focus time (1 hr by default), both in the app and as a notification with an **I'm here** button. If nobody answers within 2 minutes, the timer pauses itself, backdated to when the prompt appeared, so those minutes are never counted. Breaks get no check-ins, and a countdown shorter than the interval never sees one. It also pauses strict blocks, since being away isn't quitting. Turn it off in Settings under **Check-in**, where you also pick the interval.

## Text that fits

Labels, buttons, tabs, stat tiles and leaderboard rows stay on one line and shrink to fit (or end in "…" for names) instead of breaking mid-word in narrow layouts or with a large system font. The focus timer ring is always a circle, and its clock scales with it.

## Top blur

Content that scrolls up under the status bar softens into a progressive blur, like the Hark app, so it never collides with the clock and icons. Real blur on Android 12 and newer; older phones get a tinted fade. The nav dock and bar stay sharp above it.

## Checking for updates

Settings → About → **Check for updates** asks GitHub for the latest release. If one is newer, the usual update card opens; otherwise it says you're on the latest version.

## Stacked leaderboard

The weekly leaderboard in Groups shows each member as an overlapping capsule. Its six shades are built from your accent colour, muted toward grey so they sit in the black-and-white UI: dark to pale on the light theme, pale fading into black on the dark theme, so rank 1 always has the most contrast. Text flips between light and dark per shade, your row gets an ink-coloured ring, and tapping a capsule opens that member's profile.

## Slate accent

The last swatch under Settings → Appearance → Accent color is **Slate**, built from #06141B, #11212D, #253745, #4A5C6A, #9BA8AB and #CCD0CF. It themes the whole app: buttons, the progress ring, chips, toggles and the nav bar use slate, cards get a faint cool tint, and the canvas stays near-white or true black. With Slate, the leaderboard uses those exact six shades.
