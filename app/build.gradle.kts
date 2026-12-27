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
        versionCode = 26
        versionName = "0.7.3"
    }

    // Every build is signed with one fixed key, so each version installs over the last one and keeps its settings.
    // The key is NOT in the repository: the build server supplies it through these environment variables
    // (stored as GitHub secrets). Without them the build uses Android's own throwaway debug key.
    signingConfigs {
        val keystorePath = System.getenv("GLASSMAIL_KEYSTORE")
        if (keystorePath != null && file(keystorePath).exists()) {
            getByName("debug") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("GLASSMAIL_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("GLASSMAIL_KEY_ALIAS")
                keyPassword = System.getenv("GLASSMAIL_KEY_PASSWORD")
            }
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
