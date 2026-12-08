# The desktop manager

`Yorkes-Kitchen-Manager.ps1` (attached to every release and preview) is everything in a
household on a Windows computer.

Install once, from the folder it was downloaded to (run it again to update):

    powershell -ExecutionPolicy Bypass -File .\Yorkes-Kitchen-Manager.ps1 -Install

That puts a "Yorke's Kitchen" icon on the desktop. It opens in its own window (Edge or
Chrome in app mode). If the laptop's PC reader is set up, it starts on that household.

## Tabs

- **Overview**: counts, everything that needs attention (laptop off with photos waiting,
  photos that couldn't be read or haven't been uploaded, phones behind on updates or with
  notifications off, errors in the last day), the laptop and the phones at a glance.
- **Ideas**: feature suggestions sent from the phones (menu → Suggest a feature). Approve,
  mark as being built, done (with the version) or reject, with an optional reply. The phone
  that sent it shows a big message with a chime straight away if the app is open (or a
  notification with the chime if it's in the background), otherwise when it next opens.
- **Processing**: the laptop reader live (state, what it's reading, last seen, next check,
  usage-limit pause, versions), Check now and Pause, its settings (how often, model, most
  per check, how long to wait after the usage limit, extra reading instructions), the queue
  with each photo's upload state and errors, the full log (every error with Claude Code's
  own output and stderr, searchable, downloadable) and recent reads.
- **Devices**: each phone's report: model, Android, app version, last opened, sync status,
  recipes on it, notifications, camera, storage, its own settings and its errors in full
  (stack traces). Settings… sends it a new name, theme, hands-free or reminders; they apply
  the next time the app opens on it. Clear errors, Forget.
- **Metrics**: photos read per day and why reads failed, read times and tokens, meals
  cooked per week, recipes added per month, most cooked, cuisines, main ingredients, where
  recipes came from, photo storage per phone.
- **Recipes**, **This week**, **Kitchen**, **History**: see and change everything.
- **Settings**: the household's settings (shared by every phone), and the manager's own:
  dark, light or Windows' mode, accent colour (or your own), text size, spacing, refresh
  rate, start page, times, which tabs show, a household backup, export/import, reset.
- **Households**: the codes this computer looks after.

## How it works

- `manager/manager.html` is the whole manager. It signs in to Firebase the way the phones
  do (anonymously, then the household code) and reads and writes the same pieces through
  Firestore's web API, in the phones' own format (see core/Codec and core/SyncParts).
- Reports live in the household's `photodata` collection, which phones never list (they
  only fetch photos by name), so older app versions leave them alone and the Firestore
  rules don't change: `device-<id>` and `devicewant-<id>` (core/Devices, app/DeviceReport),
  `reader-status`, `reader-log`, `reader-runs` and `reader-config` (pc-reader.ps1), and
  `suggestion-<id>` (core/Suggestion, app/Ideas), and Who said it?: `quiz`, `quiz-<player>`,
  `quiz-history` (core/QuizGame, app/QuizLive).
- The manager's own settings are kept in the browser's storage on this computer.
- `manager/manager.ps1` is the launcher and installer; `tools/build-manager.sh` packs the
  page and icon into it as `out/Yorkes-Kitchen-Manager.ps1`, with the Firebase web key.
