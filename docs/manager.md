# The desktop manager

`Yorkes-Kitchen-Manager.ps1` (attached to every release) is everything in a household on a
Windows computer: recipes (search, edit, delete lots at once, mark checked, send to the
laptop's Claude queue), this week's plan (change days, remove, clear), the kitchen and ready
meals, history, the Swipe to match game, and the households this computer looks after
(add a code, name it, make a new one).

Install once, from the folder it was downloaded to:

    powershell -ExecutionPolicy Bypass -File .\Yorkes-Kitchen-Manager.ps1 -Install

That puts a "Yorke's Kitchen" icon on the desktop. It opens in its own window (Edge or
Chrome in app mode). If the laptop's PC reader is set up, it starts on that household.

## How it works

- `manager/manager.html` is the whole manager. It signs in to Firebase the way the phones
  do (anonymously, then the household code) and reads and writes the same pieces through
  Firestore's web API, in the phones' own format (see core/Codec and core/SyncParts).
- Edited ingredients are written with amount, name and prep like the phone's boxes.
- `manager/manager.ps1` is the launcher and installer; `tools/build-manager.sh` packs the
  page and icon into it as `out/Yorkes-Kitchen-Manager.ps1`, with the Firebase web key.
