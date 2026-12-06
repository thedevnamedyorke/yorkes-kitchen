# Yorke's Kitchen

An Android app for planning the week's meals from our own recipes, built while
losing weight the Slimming World way.

- **Scan recipes**: photograph a recipe card or book page and the app reads the
  name, ingredients, method, prep and cook time, servings and syns. Works on the
  phone, offline, for free. Check the form, fix anything, save.
- **Plan the week**: a wizard asks how many meals (1 to 5), what cuisine, how long
  it should take, meat/fish/veggie, and whether you want something new or an old
  favourite. Swap any suggestion you don't fancy.
- **Shopping list**: everything the week's meals need, added up (400g + 1kg of
  tomatoes = 1.4kg), minus what's already in the kitchen. Share or copy it into
  your supermarket app.
- **Cook**: pick a meal from this week and get just what you need and the method,
  in big text, with the screen kept on.
- **Kitchen**: what's in the fridge, freezer and cupboard, plus ready meals and
  leftovers. "What can I make?" ranks recipes by how little you'd need to buy.
- **Ratings, favourites and history**: star meals, heart them, and see what you
  had when.
- **Your own lists**: cuisines, proteins, time choices, kitchen places and
  "always in the cupboard" staples are all editable.
- **Sync with the family**: link phones with a household code and changes show up
  on every phone. Free; see [docs/sync-setup.md](docs/sync-setup.md) to switch it on.
- **Move phones without syncing**: show your settings as a QR code and scan it on the other phone,
  or export and import a file (settings only, or everything).

## Install

1. Open the latest release on the repo's **Releases** page.
2. Download `YorkesKitchen-x.y.z.apk` on your phone and open it.
3. Allow your browser or Files app to install apps if Android asks.

New versions install over the old one and keep your recipes.

## Build it yourself

- `tools/test.sh` runs the core tests with plain `javac` (JDK 17+).
- Open the folder in Android Studio, or run `./gradlew assembleRelease`.
- Every push to `main` builds an APK on GitHub Actions and publishes a release.

## How it's put together

See [docs/architecture.md](docs/architecture.md).
