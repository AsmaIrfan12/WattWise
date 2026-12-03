# Lessons

Rules written after corrections from the user. Review at session start.

## 2026-11-16 — Do not use `Asma_PAPER3_06_JUNE_V1/` as a source of truth
- **What happened:** when answering how the system works, I compared the code against
  claims in the paper folder (Faker/SDV, Z-score alerts) and reported the mismatches as
  findings.
- **Correction (Suhas):** "do not consider anything from the asma paper folder" — that
  folder is a paper *based on* WattWise, not a specification for it.
- **Rule:** the system's intent comes from Suhas's own description and the code/docs
  outside that folder. Never read, cite, or reconcile against `Asma_PAPER3_06_JUNE_V1/`
  (or `docs/` paper drafts) unless he explicitly asks. Exclude it from searches and from
  subagent briefs.

## System intent (stated by Suhas, 2026-11-16) — design against this
Community-level energy monitoring: an RPi running a smart-home OS in each home, many
devices per RPi sending data to this server → automated alerts (and manual admin
alerts) go to user accounts → the user opens the alert, takes an action and reports
it → the decision is recorded and visible in the admin portal → the system analyses
usage based on those interactions.

## 2026-11-16 — Verify through the PUBLIC entry point after every deploy
- **What happened:** I redeployed single services (`docker compose up -d --build user-dashboard`)
  and checked them on their own ports. The public proxy on port 80 still held the old
  container address and served 502 for the dashboard for about 20 minutes before I noticed.
- **Rule:** after any deploy, check the routes users actually hit — `http://<server>/`,
  `/health`, `/admin/`, and `:3000/api/...` — not just the container's own port or
  `docker compose ps`. (The nginx configs now re-resolve upstreams, but the check stays.)
- **Rule:** files copied into a container with `docker cp` vanish when it is recreated;
  re-copy before re-running a check, and never read "no output" as "passed".

## 2026-11-16 — Rows shared by concurrent writers must not be updated inside each writer's transaction
- **What happened:** I added "last seen" tracking by updating the `homes` row inside every
  reading's insert transaction. A home's six devices report in the same instant, so six
  transactions fought over one row and MySQL deadlocked; the losing reading was dropped.
  A single-message test could not show it — it appeared only under the real traffic shape.
- **Rule:** when many concurrent units of work touch one shared row (a parent, a counter,
  a "last seen"), update it outside their transactions, throttled and claimed by one
  writer. And test ingestion changes with a realistic burst (all of a home's devices at
  once), not one message.

## Android: "it builds" must mean the release build, and "it works" means run it (2026-11-19)

- I had declared the Android work done after `assembleDebug` + unit tests. The **release**
  build (what Android Studio exports) was broken twice over: launcher icons were JPEGs
  named `.png` (debug does not crunch PNGs, release does), and a lint-vital error on the
  WorkManager manifest entry. Rule: for Android always run `assembleRelease` as well.
- That manifest entry also meant the background alert worker could never be created, so
  "background polling fixed" in Phase 1 was untrue on a device. Unit tests cannot see
  this. Rule: anything involving WorkManager, the WebView, notifications or sign-in is
  verified on the emulator (AVD `Pixel_7`, driver script pattern: adb + uiautomator dump),
  not inferred from a compile.
- Emulator gotchas: `adb shell input text` drops everything after a hyphen (send
  KEYCODE_MINUS); WorkManager jobs live in the `androidx.work.systemjobscheduler`
  namespace and cannot be forced before their period; set `MSYS_NO_PATHCONV=1` in Git Bash.
- A web page without `Cache-Control` is cached heuristically for hours by browsers and the
  WebView, so a dashboard deploy looked like it "did not work" in the app. The dashboard
  now sends `no-cache`. After any frontend deploy, check the header, not only HTTP 200.

## 2026-11-25 — One community: real and synthetic accounts are treated the same
- **Correction from Suhas:** "consider all real or synthetic users equally in the system". In
  Phase 1 I had separated them (rankings per cohort, admin default "Real"), so the one home
  with a Raspberry Pi was ranked "1 of 1" and never appeared with the 50 generated homes.
- **Rule:** every ranking, analytic, alert rule and default view covers ALL accounts.
  `users.is_synthetic` / `user_decisions.is_simulated` stay as labels and optional filters
  only. Never add a code path that branches on them. The only places that still look at the
  flag are the two data generators (readings, decision simulator), which write to synthetic
  accounts only, and the guard that refuses to attach a Raspberry Pi to a synthetic account.
  `tests/test_health_tips_and_community.py::TestOneCommunity` enforces this.
- This supersedes the earlier "keep but flag and separate" decision: keep the flag, drop the
  separation.

## 2026-11-25 — Features of "the previous app" live in `old/`; an unanswered question is still open
- **Correction from Suhas:** the health suggestions on alerts were "one of the distinctive
  features" and I had not carried them over. He had mentioned "health feedback" on 16 Nov; I
  asked what it meant, got no answer, and let it drop for nine days.
- **Rule:** when Suhas refers to something the previous/old/single-user app did, search
  `old/` first (`old/services/energy-calculator.js` holds the notification texts and the
  scenario structure) before asking or guessing. `old/` is NOT the paper folder: it is a
  valid source of intent.
- **Rule:** a clarifying question that gets no answer is not closed. Look for the answer in
  the repo, and if it still matters, raise it again in the next report instead of dropping it.
- When an old file spells out one example and says the rest "follow the same structure"
  (the dryer's four notifications), use the example word for word, build the rest in that
  exact structure, and say plainly which texts are original and which are new.

## 2026-11-25 — A phone WebView is not a narrow desktop browser
- The dashboard's seven tabs were unreachable on a phone (squeezed into a hidden-scrollbar
  strip one tab wide). I had tested the dashboard only at desktop width. **Rule:** every
  dashboard change is checked at 412px wide AND inside the app's WebView.
- Chrome's device emulation passed a layout that broke in the real WebView: a `<canvas>`
  (300px intrinsic width) in a flex item widened the page, and the WebView then stretched the
  fixed tab bar off-screen. **How to see what the WebView really does:** debug builds call
  `WebView.setWebContentsDebuggingEnabled(true)`; then
  `adb forward tcp:9333 localabstract:webview_devtools_remote_<pid>` and Playwright
  `connect_over_cdp("http://127.0.0.1:9333")`. Port 9222 is taken on this machine.
- `position: fixed` is anchored to any ancestor that has `backdrop-filter` (or transform /
  filter). A fixed bar inside the blurred header was pinned to the header, not the screen.
- A periodic "refresh the open section" timer must never redraw under the user: it closed an
  open device panel every 30 s.
- Selectors in UI tests must be scoped to the visible section (`#s-notifications …`,
  `#device-list …`): the same classes exist in hidden sections once real data is present.

## 2026-11-25 — "Fixed" means I watched the exact flow work
- On 19 Nov I reported "changing the server address kept loading the old server" as fixed
  after changing one code path, without doing it on the emulator. It was still broken (the
  WebView was created with a stale address). **Rule:** a user-visible fix is reported as done
  only after performing that exact flow on the emulator and seeing the result.
- Local stand-ins have their own bugs: Python's `http.server` speaks HTTP/1.0 and the
  emulator's NAT truncated its replies ("unexpected end of stream"). Rule out the test
  harness before blaming the app, and say in the report which of the two it was.
- Replacing a container still causes about 20 s of 502 on its public route while the proxy
  re-resolves it. After every deploy, poll the public URL until it returns 200.

## 2026-11-25 — An app problem report: first find out which build is on the device
- Suhas reported "Webpage not available … http://159.65.213.183/" after entering the current
  address. The code was right; the emulator Android Studio opened still had version 4.0.0
  from June installed, whose saved address was the destroyed droplet and which ignores a
  changed address until restart.
- **Rule:** before reasoning about app behaviour from a screenshot, check the installed
  build: `adb shell dumpsys package com.wattwise.userapp.debug | grep versionName` (release:
  `com.wattwise.userapp`). Visual tell-tales: 4.2.0 shows "WattWise" in the green bar and a
  bottom tab bar; a raw "Webpage not available" page means a build older than 4.1.0.
- An address in an error page that appears nowhere in the code is saved state on the device,
  not configuration: read it with `run-as … cat files/datastore/*.preferences_pb | strings`.
- When telling the user which address to use, also tell them which app version it applies
  to and how to recognise that version.

## 2026-11-25 — "The button does nothing": find out whether a request was ever sent
- Suhas reported that Add Device did not work on desktop or in the app. The server logs
  showed no add-device request at all, which placed the fault in the page before any code
  ran on the server: the form was inserted BELOW the device list (off-screen with a full
  list) and could not be saved without a technical "Entity ID".
- **Rule:** for "button X does nothing", first check the proxy logs for the request. No
  request means the problem is in what the user sees; a request with an error means the
  server. Do not start by reading the handler.
- **Rule:** anything a user must fill in opens IN FRONT of them (a dialog or sheet), with
  focus, inline errors, a busy state, and a visible result (the new item scrolled into view).
  Never reveal a form by toggling `display` on an element elsewhere on the page.
- **Rule:** a participant is never asked for an internal identifier. Generate it on the
  server and make it unique where the database demands uniqueness; answer a clash with 409
  and a sentence, never with the database's 500.
- My own earlier tests called `showAddDevice()` directly and measured layout, so they passed
  while the feature was unusable. A UI test must do what the user does (click, type, save)
  and assert the outcome the user wants (the device exists and is visible).
- Looking at the emulator screenshot for one thing showed another (a false "No internet
  connection" banner). Read the whole screenshot, not only the part under test.

## 2026-11-26 — A filter must work on every screen it is shown on
- **Correction from Suhas:** the All / Real / Synthetic drop-down sits in the portal header
  on every tab, but it only worked on four cards. I had known this since 16 Nov and listed
  it as "not yet" instead of finishing it.
- **Rule:** a control placed in a global position (header, sidebar) must act on every view
  under it, or it must not be there. Wire such a choice in ONE place on the client (`api()`
  adds `cohort` to every admin read) and ONE helper on the server (`CohortScope`), never
  view by view. `tests/test_account_filter.py` lists every admin view and fails when one
  lacks the parameter or leaves a query unscoped.
- When a choice can change while requests are in flight, drop replies that belong to the
  previous choice, or a slow one repaints old numbers over new ones.
- "One community" still holds: the default is all accounts; Real / Synthetic are filters.

## 2026-11-26 — My own test traffic changed a research result
- Running `e2e_loop.py` on the server left real-looking decisions on a synthetic account.
  Decisions make up 3 of the 8 persona features, so that account became the only
  "Eco Champion" for ten days. I found it only when Suhas asked what feeds the persona.
- **Rule:** anything an automated check writes into production must be labelled as
  generated at the time it is written. The script now calls
  `POST /api/admin/campaigns/{id}/mark-test`; decisions flagged `is_simulated` are excluded
  from rankings and persona features for every account.
- **Rule:** after any automated run against production, query what it left behind
  (decisions, alerts, devices) and state it in the report. "The test passed" is not the
  whole outcome.
- When asked to "confirm" a statement for a paper, check it against the database and the
  code first and say plainly if it is not true as written. Here the statement was wrong in
  both halves: no simulator decisions exist at all, and decisions do feed the persona.

## 2026-11-29 — Describing a system means measuring what it produced, not only reading its rules
- Writing the data-generation report, the code alone suggested a tidy model. The database
  showed what the model actually does: synthetic "on" readings average 2 to 5 kW and reach
  32 kW (the household scale multiplies wattage), and about 65 minutes of all synthetic data
  is missing every day (the generator signs in again every 25 h; tokens last 24 h).
- **Rule:** for any "how does X work" document, pair each rule with an observed figure from
  the live system, and state the snapshot time. A gap between the two is a finding.
- **Rule:** a verification that reports EVERYTHING missing or failing is a broken
  verification (here: CRLF line endings in a path list). Check the checker against one
  item known to exist before reporting its result.
- Both generator defects are documented in `docs/DATA_GENERATION.md` and NOT fixed: fixing
  them changes the dataset, which is the owner's decision.

## 2026-12-03 — A theme, a label and a chart title each looked finished and were not
- The admin portal had a bright theme, but I had only ever looked at it dark. In the bright
  theme 858 pieces of text were too pale to read ("Pipeline health" was the one reported).
  The user dashboard and the Android app had no bright screen at all, so their screenshots
  could not be printed in a paper.
- **Rule:** a theme is checked on every screen, in every theme, by measuring contrast
  (the scratch `contrast.js` pattern: each text colour against what is painted behind it,
  4.5:1), not by glancing at one tab. Colours set from script need a class, not a fixed hex.
- "Top 96%" for rank 49 of 51 and "Top 0%" for rank 1: the label was `100 - percentile`.
  **Rule:** a label for people is written from the plain facts (rank and how many homes),
  and read aloud for the best, the worst and the middle case before it ships.
- The magnifying glass on the Users tab showed a title, "hourly profile (14 days)", over an
  empty chart. The request had always been refused for an administrator (the check asked
  whether the administrator owned the device). **Rule:** an empty chart under a title is a
  failure to investigate, and a title must say what the picture shows in plain words.
- Three of the eight reports ("Real still shows all", Asma under Synthetic) could not be
  reproduced on the live server: the filter had worked since 26 Nov. The useful response
  was to measure every tab anyway, which found the real leftovers (Analytics pick-lists,
  the benchmark, one unguarded late reply), and to say plainly which parts were already right.
- The emulator and Playwright checks sign in as synthetic account 2 on the live server.
  On 3 Dec they left 48+ view-log rows and marked its alerts read; no decisions. Neither
  feeds rankings or persona, but it is stated in the report (rule of 26 Nov).
