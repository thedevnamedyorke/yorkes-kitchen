# The PC reader: reading recipe photos with Claude

When you add a recipe photo, the app asks how to read it:

- **Read on this phone**: instant, free, works anywhere. It can misread things, so check it.
- **Read with Claude on the laptop**: much more accurate. The recipe is saved straight away
  with the phone's quick reading and marked "⏳ Claude". Its photo goes up with the household
  sync. Next time the laptop is on, the PC reader has Claude read it and the recipe fills
  itself in on every phone, with a notification: "Pad Thai is ready to check".

Nothing on the phones talks to an AI service and there are no API keys in the app. The
reading is done by Claude Code on the laptop, signed in with your Claude plan, so each photo
uses a little of that plan's usage.

## Setting up the laptop (once)

You need, on the Windows laptop:

1. **Java 17 or newer** (https://adoptium.net).
2. **Claude Code**, signed in with your Claude plan (run `claude` once in a terminal to check).

Then:

1. From the latest release (or a preview) on the repo's Releases page, download
   `pc-reader.jar` and `install-pc-reader.cmd` into the same folder.
2. Double-click `install-pc-reader.cmd`. Type the household code (in the app: Settings →
   Household code) and how many people you cook for.
3. It checks it can reach the household, then starts. From now on it starts by itself when
   Windows does and checks for photos every two minutes.

The log is in `%LOCALAPPDATA%\YorkesKitchen\pc-reader.log`. To stop it for good, delete
"Yorkes Kitchen PC reader" from the Startup folder (`shell:startup` in the Run box).

## How it works

- A waiting recipe has `"aiStatus": "waiting"` in its synced document.
- The PC reader (`pc-reader/src/.../PcReader.java`, plain Java using the app's core) signs in
  to Firebase like a phone does, lists the household's recipes, downloads the waiting ones'
  page photos (`photodata/<recipe>-page0`…), and runs
  `claude -p --output-format json --allowedTools Read` in a temporary folder with the photos,
  with the instructions in `core/.../ClaudeCard.java`.
- `ClaudeCard.merge` puts the result into the recipe (only if nobody has marked it checked
  meanwhile) and sets `aiStatus` to `done` (or `failed: why`). Saving it syncs to the phones,
  which notify.
- Build it with `tools/build-pc-reader.sh` (CI attaches it to every release and preview).
