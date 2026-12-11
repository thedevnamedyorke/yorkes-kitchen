plugins {
    id("com.android.application")
}

// Sync uses Firebase. It's switched on when app/google-services.json is present
// (see docs/sync-setup.md); without it the app builds and works on one phone.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

// The version is in version.txt (e.g. 1.2.3). Bump it to release: 1.0.1 for fixes,
// 1.1.0 for new features. The version code (which Android uses to allow an update)
// is worked out from it: 1.2.3 -> 10203, always higher than the old 0.1.x builds.
val appVersion = rootProject.file("version.txt").readText().trim()
val versionParts = appVersion.split(".").map { it.toInt() }
val appVersionCode = versionParts[0] * 10000 + versionParts[1] * 100 + versionParts[2]

android {
    namespace = "com.yorkeskitchen"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.yorkeskitchen"
        minSdk = 26
        targetSdk = 34
        versionCode = appVersionCode
        // preview builds (from a branch, for trying out) say so: "1.1.0-preview"
        versionName = if (System.getenv("YK_PREVIEW") == "true") "$appVersion-preview" else appVersion
    }

    // One shared key so every build (yours, CI's) can update the installed app.
    // See docs/signing.md before sharing the APK more widely.
    signingConfigs {
        create("shared") {
            storeFile = rootProject.file("signing/yorkes-kitchen.keystore")
            storePassword = "yorkeskitchen"
            keyAlias = "yorkeskitchen"
            keyPassword = "yorkeskitchen"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("shared")
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("shared")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
        xmlReport = true
        htmlReport = true
        // the leak and speed checks, as warnings even where they're off by default
        warning += setOf("StaticFieldLeak", "HandlerLeak", "Recycle", "DrawAllocation", "Wakelock", "NotifyDataSetChanged")
    }
}

dependencies {
    implementation(project(":core"))
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    // Shows and scans QR codes for moving settings between phones
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    // Keeps the household's phones in sync (free Spark plan)
    implementation(platform("com.google.firebase:firebase-bom:33.1.2"))
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-auth")
    // Update alerts for the family (Firebase App Distribution), see docs/updates-setup.md
    implementation("com.google.firebase:firebase-appdistribution:16.0.0-beta12")
}
