# Yorke's Kitchen

An Android app for planning the week's meals from our own recipes, built while
losing weight the Slimming World way.

- **Scan recipes**: photograph a recipe card or book page and the app reads the
  name, ingredients, method, prep and cook time, and servings. Works on the
  phone, offline, for free. Check the form, fix anything, save.
- **Plan the week**: a wizard asks how many meals (1 to 5), what cuisine, how long
  it should take, meat/fish/veggie, and whether you want something new or an old
  favourite. Swap any suggestion you don't fancy.
- **Shopping list**: everything the week's meals need, added up (400g + 1kg of
  tomatoes = 1.4kg), grouped by aisle, minus what's already in the kitchen. Share or
  copy it into your supermarket app.
- **Speed, Free and Healthy Extra**: each ingredient gets a type (guessed, and you can
  change it), and each recipe shows how much of it is Speed food.
- **Reminders**: give meals a day and get a reminder the night before or that
  morning, at a time you choose, including what to take out of the freezer.
- **Stats**: meals cooked, week streaks, most-cooked meals and favourite cuisines.
- **What a meal costs**: with Trolley Trends on the phone (optional), recipes show
  roughly what they cost from the prices you've paid. No Trolley Trends, no prices shown.
- **Updates**: the app tells you when there's a new version and installs it; the
  download is deleted afterwards.
- **Plan it for me**: dinners for the next few days with days set, mixing cuisines and
  using up the fridge first. People per meal, portion scaling and "make double".
- **Browse** Slimming World-friendly recipe sites in the app; on any recipe page, see how
  SW-friendly it is (with swaps) and add it in one tap. Or add from a web link, or
  Share → Yorke's Kitchen from the browser. Recipes are only added one at a time, by you.
- **Recipe cards**: print an A4 card, share it as a PDF or picture, or send the recipe
  to someone else's Yorke's Kitchen.
- **Notes for next time**, **collections**, **barcode scanning** for the kitchen.
- **Step by step** cooking in big text; optional hands-free: steps read aloud, say
  "next", "back", "repeat" or "timer".
- **Home-screen widget**: tonight's meal and what to take out of the freezer.
- **Timers**: "simmer for 20 mins" in a step becomes a button that starts a timer.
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
- Every push to `main` builds an APK on GitHub Actions. To release it, bump `version.txt`
  (1.0.1 for fixes, 1.1.0 for new features); phones then offer the update.

## How it's put together

See [docs/architecture.md](docs/architecture.md).
