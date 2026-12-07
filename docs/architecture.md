# Architecture

Two modules:

- `core/`: plain Java 17, no Android, no libraries. All the logic lives here so it
  can be tested with `tools/test.sh` in seconds.
  - `RecipeTextParser`: text from a photo → draft `Recipe`. Looks for headings
    ("Ingredients", "Method", "Directions"...), prep/cook/total times, servings and
    joins lines that the photo split, and numbers the steps.
  - `IngredientParser`: "2 x 400g tins chopped tomatoes" → 800, g, "chopped tomatoes".
  - `Guesser`: suggests cuisine and protein from keywords, picked from your own lists.
  - `Names`: makes names comparable ("Chopped Tomatoes" ≈ "tomato") for adding up
    the shopping list and matching the kitchen.
  - `Planner`: the wizard's filters and the weighted pick (favourites and high
    ratings come up more often; meals from the last N days are skipped).
  - `ShoppingList`, `Kitchen`: shopping list and "what can I make".
  - `Codec` + `Json`: the save file and export format (one JSON document).
  - `Transfer`: compresses settings into a QR code (`YK1:` + base64url(deflate)).
- `app/`: the Android app in Java with XML layouts and Material 3.
  - `Store` keeps everything in `files/kitchen.json` and a `.bak` of the last save.
  - ML Kit text recognition (bundled model, works offline) reads the photos.
    `RecipeEditActivity.inReadingOrder` reads two-column pages left column first.
  - ZXing makes and scans the QR codes.
  - `Sync` mirrors the data to Firestore piece by piece (`core/SyncParts`). See
    [sync-setup.md](sync-setup.md).
  - One `RowAdapter` draws every list.
  - Themes: `tools/make_themes.py` generates each theme's colours and launcher icon;
    `Themes.java` switches the colours and enables that theme's `activity-alias`
    (Android's way of changing a home-screen icon). The theme is per phone.
  - Recipe pictures: your photo of the dish, or `RecipeArt` (an illustration of the dish from
    above, drawn by `core/DishArt` from its name and ingredients). Every scanned page is kept so you can check
    the original. Photos sync through Firestore (app/PhotoSync.java); recipe documents never carry file paths.

## Why not NFC?

Android Beam, which sent files between phones by tapping them, was removed in
Android 10. A tap can still pass a short code but not the whole file, so settings
move by QR code and everything else by an exported file (Quick Share, WhatsApp,
email).

## Signing

See [signing.md](signing.md).
