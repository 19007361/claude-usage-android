import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release signing: from keystore.properties (git-ignored) or SIGNING_* environment variables.
// Without either, release builds use the debug key. Phone and watch APKs must be signed with
// the same key, or the watch won't receive data.
val signing = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
    System.getenv("SIGNING_STORE_FILE")?.let { setProperty("storeFile", it) }
    System.getenv("SIGNING_STORE_PASSWORD")?.let { setProperty("storePassword", it) }
    System.getenv("SIGNING_KEY_ALIAS")?.let { setProperty("keyAlias", it) }
    System.getenv("SIGNING_KEY_PASSWORD")?.let { setProperty("keyPassword", it) }
}
val hasReleaseKey = signing.getProperty("storeFile")?.isNotBlank() == true

android {
    namespace = "app.usagemeter.wear"
    compileSdk = 35

    defaultConfig {
        // Must match the phone app so the Wear Data Layer pairs them.
        applicationId = "app.usagemeter"
        minSdk = 30
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = rootProject.file(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName(if (hasReleaseKey) "release" else "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.wear.tiles:tiles:1.4.1")
    implementation("androidx.wear.protolayout:protolayout:1.2.1")
    implementation("androidx.concurrent:concurrent-futures:1.2.0")
    implementation("com.google.android.gms:play-services-wearable:18.2.0")
    implementation("androidx.core:core-ktx:1.15.0")


    // Complication data sources: feed the usage numbers to the Watch Face Format face.
    implementation("androidx.wear.watchface:watchface-complications-data-source-ktx:1.2.1")
}
