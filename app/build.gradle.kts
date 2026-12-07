plugins {
    id("com.android.application")
}

// Sync uses Firebase. It's switched on when app/google-services.json is present
// (see docs/sync-setup.md); without it the app builds and works on one phone.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

// Each GitHub Actions build gets a higher version code, so a new APK installs over the old one.
val buildNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "com.yorkeskitchen"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.yorkeskitchen"
        minSdk = 26
        targetSdk = 34
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"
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
    }
}

dependencies {
    implementation(project(":core"))
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    // Reads text from recipe photos on the phone, no internet needed
    implementation("com.google.mlkit:text-recognition:16.0.1")
    // Shows and scans QR codes for moving settings between phones
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    // Keeps the household's phones in sync (free Spark plan)
    implementation(platform("com.google.firebase:firebase-bom:33.1.2"))
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-auth")
    // Update alerts for the family (Firebase App Distribution), see docs/updates-setup.md
    implementation("com.google.firebase:firebase-appdistribution:16.0.0-beta12")
}
