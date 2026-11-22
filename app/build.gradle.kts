plugins {
    id("com.android.application")
}

android {
    namespace = "com.glassmail"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.glassmail"
        minSdk = 24
        targetSdk = 34
        versionCode = 23
        versionName = "0.7.0"
    }

    // A fixed signing key kept in the repository, so every build is signed the same way and a new
    // build installs over the old one (keeping its settings). Personal build key: keep the repo private.
    signingConfigs {
        getByName("debug") {
            storeFile = file("glassmail.keystore")
            storePassword = "glassmail"
            keyAlias = "glassmail"
            keyPassword = "glassmail"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// No third-party dependencies: the app talks to Gmail with its own small IMAP client.
