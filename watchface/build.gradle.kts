import java.util.Properties

plugins {
    id("com.android.application")
}

// Same signing setup as the app and wear modules (see app/build.gradle.kts).
val signing = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
    System.getenv("SIGNING_STORE_FILE")?.let { setProperty("storeFile", it) }
    System.getenv("SIGNING_STORE_PASSWORD")?.let { setProperty("storePassword", it) }
    System.getenv("SIGNING_KEY_ALIAS")?.let { setProperty("keyAlias", it) }
    System.getenv("SIGNING_KEY_PASSWORD")?.let { setProperty("keyPassword", it) }
}
val hasReleaseKey = signing.getProperty("storeFile")?.isNotBlank() == true

/**
 * Watch Face Format face: resources only, no code (Wear OS 6 blocks code-based watch faces
 * from other apps). Its usage rings come from complications in the wear module.
 */
android {
    namespace = "app.usagemeter.watchface"
    compileSdk = 35

    defaultConfig {
        // Must differ from the watch app's id; the wear module lists it in SAFE_WATCH_FACES.
        applicationId = "app.usagemeter.watchface"
        minSdk = 34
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
}
