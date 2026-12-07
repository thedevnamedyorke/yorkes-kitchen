# Update alerts (Firebase App Distribution, free)

Every push to `main` builds a new APK. With this set up, it's also sent to the
family through Firebase App Distribution, and the app says "New version available"
and installs it. It keeps working when the GitHub repo is private.

## One-time setup (about 10 minutes, easier on a computer)

1. **Turn on App Distribution.** Firebase console → yorkes-kitchen → Release & Monitor →
   **App Distribution** → Get started.
2. **Add the family.** App Distribution → **Testers & Groups** → Add group, name it
   `family` → add your email and Emily's (the Google accounts you use on your phones).
3. **Allow update checks from the app.** Open
   <https://console.cloud.google.com/apis/library/firebaseapptesters.googleapis.com?project=yorkes-kitchen>
   and click **Enable**.
4. **Make a key for GitHub.** Open
   <https://console.cloud.google.com/iam-admin/serviceaccounts?project=yorkes-kitchen> →
   **Create service account**, name `github-releases` → role **Firebase App Distribution Admin**
   → Done. Open it → **Keys** → Add key → Create new key → **JSON**. A file downloads.
5. **Give the key to GitHub.** Repo → Settings → Secrets and variables → Actions →
   **New repository secret**. Name `FIREBASE_SERVICE_ACCOUNT`, value: the whole contents
   of that file. Then delete the file from your computer.

The key is a password for uploading builds: keep it only in GitHub secrets, never in
the repo or a chat.

## On each phone (once)

Settings → **Update alerts** → sign in with the Google account you added in step 2.
After that the app checks on every start.

Before this is set up, or before you sign in, the app checks the public GitHub release
page instead, which stops working once the repo is private.

Downloaded updates are deleted the next time the app starts.
