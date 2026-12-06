# Signing

Android only installs an update over an app signed with the same key. So every
build, on any computer or on GitHub Actions, uses `signing/yorkes-kitchen.keystore`.

The keystore and its password are in the repo. That's fine for a private repo
shared with family. If the repo stays public, anyone could build an APK that
installs as an update over yours, so either make the repo private or move the key
into GitHub secrets:

1. `base64 -w0 signing/yorkes-kitchen.keystore` and save it as the secret
   `KEYSTORE_BASE64`, with the password as `KEYSTORE_PASSWORD`.
2. In the workflow, decode it to `signing/yorkes-kitchen.keystore` before building,
   and read the password from the environment in `app/build.gradle.kts`.
3. Delete the keystore from the repo (and its history).

Keep the same key: a new key means uninstalling the app first, which deletes its
data. Export everything before doing that.
