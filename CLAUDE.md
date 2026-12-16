# Yorke's Kitchen: notes for Claude

Android meal-planning app for Lewis and family. Java (Lewis works in Java and is
learning by doing, so keep code plain and readable, and explain changes). See
README.md and docs/architecture.md.

## Ground rules

- Logic goes in `core/` (plain Java 17, no dependencies) with a test in
  `core/src/test/.../CoreTests.java`. `app/` is only screens.
- Never commit real recipes from books or magazines: test text must be invented.
- The save format is `Codec`. Add fields with defaults so older files still load;
  bump `KitchenData.FORMAT_VERSION` only for changes old versions can't read.
- Keep the signing key (see docs/signing.md); a new key forces a reinstall.
- Network use: household sync through Firestore (Sync, PhotoSync, and DeviceReport's check-in
  for the desktop manager), update checks (Updates), importing a recipe from a web link the
  user gives (WebImport) and barcode lookups (Barcodes). The phone doesn't read recipe photos
  or call any AI: a photo is saved as a recipe "Awaiting processing", and the PC reader
  (`pc-reader/pc-reader.ps1`, run on the household's laptop with Claude Code signed in to their
  Claude plan) reads the synced photo. The family's screens say "processing", not "Claude".
  No API keys in the app. The app must keep working offline and with no google-services.json.
- Reports for the desktop manager (`manager/`) live in the household's `photodata` collection
  (`device-*`, `devicewant-*`, `reader-*`, `suggestion-*`), Who said it? (`quiz*`) and New ideas
  (`asks`, `ask-*`: recipe requests the PC reader answers with Claude, core/RecipeAsk), which
  phones never list (they only fetch these by name); see docs/manager.md.

## Commands

- `tools/test.sh`: compile the core with javac and run its tests (no downloads)
- `./gradlew assembleRelease`: build the APK (needs the Android SDK)
- Pushing to `main` builds the APK. A GitHub release (which phones offer as an update)
  is only made when `version.txt` has a new number: 1.0.1 for fixes, 1.1.0 for features.
  Optional hand-written notes go in `notes/<version>.md`.
