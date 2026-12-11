# The PC reader: turning recipe photos into recipes with Claude

When you add a recipe from a photo (camera or gallery, one recipe or lots), the app saves
it straight away, greyed out and marked **Awaiting processing**, and its photo goes up with
the household sync. Next time the laptop is on, the PC reader has Claude read it and the
recipe fills itself in on every phone, marked **Ready to check**, with a notification. If it
can't be read, it says **Couldn't be read** and why, with Try again or Type it in. The
phones don't read photos themselves, and their screens never mention Claude.

Nothing on the phones talks to an AI service and there are no API keys in the app. The
reading is done by Claude Code on the laptop, signed in with your Claude plan, so each photo
uses a little of that plan's usage.

## Setting up the laptop (once)

You need **Claude Code** on the Windows laptop, signed in with your Claude plan (run
`claude` once in a terminal to check). Nothing else: the reader is a PowerShell script.

1. From the latest release (or a preview) on the repo's Releases page, download
   `pc-reader.ps1`.
2. In PowerShell, in the folder it downloaded to, run
   `powershell -ExecutionPolicy Bypass -File .\pc-reader.ps1 -Install`
   and type the household code (in the app: Settings → Household code).
   (Or double-click `install-pc-reader.cmd` next to it, which does the same.)
3. It checks it can reach the household, then starts. From now on it starts by itself when
   Windows does and checks for photos every two minutes (change that in the desktop
   manager). To update it, download the new `pc-reader.ps1` and run step 2 again.

The desktop manager's **Processing** tab shows what it's doing, live, with every error in
full, and has its settings: how often it checks, pause, which model, how many photos per
check, how long to wait after Claude's usage limit, and extra instructions for reading.

The log is in `%LOCALAPPDATA%\YorkesKitchen\pc-reader.log`. To stop it for good, delete
"Yorkes Kitchen PC reader" from the Startup folder (`shell:startup` in the Run box).

## How it works

- A waiting recipe has `"aiStatus": "waiting"` in its synced document.
- The PC reader (`pc-reader/pc-reader.ps1`) signs in to Firebase like a phone does (its web
  API), lists the household's recipes, downloads the waiting ones' page photos
  (`photodata/<recipe>-page0`…), and runs `claude -p --output-format json --allowedTools Read`
  in a temporary folder with the photos. The instructions are in the script.
- It puts Claude's answer on the recipe as `aiResult`, with `aiStatus` `read` (or
  `failed: why`), by editing the saved text in place, so nothing else on the recipe changes.
- The next phone to sync turns the answer into the recipe with `ClaudeCard.apply` (tested in
  the core; only if nobody has marked it checked meanwhile), sets `done` and saves, which
  syncs to the other phone. Both notify.
- It reports to the household for the desktop manager: `photodata/reader-status` (what it's
  doing, about every minute), `reader-log` (the last 200 events; each read's command, exit
  code, Claude Code's output and stderr), `reader-runs` (the last 500 reads, with time and
  tokens) and reads its settings from `reader-config`.
- Firestore's free plan allows 50,000 reads a day. The reader reads every recipe once at
  the start and every six hours; in between it asks only for recipes changed since its last
  check (one read when nothing has), and its settings once a minute.
- Claude's usage limit: the photo stays waiting and the reader pauses (30 minutes by
  default). Any other failure is tried 3 times, then the recipe is marked "couldn't be read".
- CI checks the script parses and attaches it and the installer to every release and preview.
