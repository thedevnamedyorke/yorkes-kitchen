# Switching on sync (about 5 minutes, free)

Sync uses Google Firebase on the free **Spark** plan. Spark needs no card, so it
can't charge you. If the daily allowance were ever used up (20,000 changes and
50,000 reads a day; a family uses a few hundred), sync pauses until the next day
and the app carries on working on each phone.

1. Go to <https://console.firebase.google.com>, **Create a project**, call it
   `yorkes-kitchen`. You can switch Google Analytics off.
2. **Build → Authentication → Get started → Sign-in method → Anonymous → Enable.**
3. **Build → Firestore Database → Create database.** Choose location
   `europe-west2 (London)` and **production mode**.
4. In Firestore, open the **Rules** tab, paste in [`firestore.rules`](../firestore.rules)
   and **Publish**.
5. **Project settings (cog) → Your apps → Android icon.** Package name
   `com.yorkeskitchen`, nickname `Yorke's Kitchen`. **Register app**, then
   **Download google-services.json**. Skip the remaining steps.
6. Put `google-services.json` in the `app/` folder of the repo (on GitHub:
   open `app/`, **Add file → Upload files**) and commit to `main`.

The next build has sync switched on.

## Linking phones

- First phone: Settings → Sync with the family → Link this phone →
  **This is our first phone**. It makes a code like `YK-7KQ4-M9TD`, once, and
  keeps it.
- Every other phone: **Join with a code**, then type it or scan the QR code the
  first phone shows (Settings → Household code).

Recipes already on a joining phone are added to the household, not lost.

## How it works

Each recipe, history entry, kitchen item and ready meal is its own document under
`households/{code}/...`; the plan, settings and shopping ticks share one `state`
document. Only changed pieces are sent, so two people editing different things at
once don't overwrite each other. If both edit the same recipe, the last save wins.
Photos of dishes and scanned pages sync too: each is shrunk to a few hundred KB and stored in
`photos` (a small index) and `photodata` (the picture), so it stays within the free plan.
