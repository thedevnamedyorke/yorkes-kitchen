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
- Network use: household sync through Firestore (Sync, PhotoSync), update checks (Updates),
  importing a recipe from a web link the user gives (WebImport), barcode lookups (Barcodes), and,
  only if the user has added a Claude API key in Settings, reading recipe photos with Claude
  (ClaudeReader). The key is kept on the phone only: never in code, the save file, exports or sync.
  Without a key, scanning stays on the phone. The app must keep working offline and with no
  google-services.json.

## Commands

- `tools/test.sh`: compile the core with javac and run its tests (no downloads)
- `./gradlew assembleRelease`: build the APK (needs the Android SDK)
- Pushing to `main` builds the APK. A GitHub release (which phones offer as an update)
  is only made when `version.txt` has a new number: 1.0.1 for fixes, 1.1.0 for features.
  Optional hand-written notes go in `notes/<version>.md`.
