plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Schemas are committed so every later version can migrate without losing notes.
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

// Google's public test IDs. Real ones reach only release builds, from -PadmobAppId and -PadmobBannerId
// or the same keys in ~/.gradle/gradle.properties. A release without them shows no ads.
val testAdmobAppId = "ca-app-pub-3940256099942544~3347511713"
val testBannerId = "ca-app-pub-3940256099942544/9214589741"

android {
    namespace = "com.notestudio.app"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "com.notestudio.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    // The migration test reads the committed schemas.
    sourceSets["androidTest"].assets.directories.add("schemas")
    // The upload key stays outside the project: set releaseStoreFile, releaseStorePassword,
    // releaseKeyAlias and releaseKeyPassword in ~/.gradle/gradle.properties. Without them the
    // release build comes out unsigned.
    val storePath = providers.gradleProperty("releaseStoreFile").orNull
    val uploadKey = storePath?.let { path ->
        signingConfigs.create("release") {
            storeFile = file(path)
            storePassword = providers.gradleProperty("releaseStorePassword").get()
            keyAlias = providers.gradleProperty("releaseKeyAlias").get()
            keyPassword = providers.gradleProperty("releaseKeyPassword").get()
        }
    }
    buildTypes {
        debug {
            manifestPlaceholders["admobAppId"] = testAdmobAppId
            buildConfigField("String", "ADMOB_BANNER_ID", "\"$testBannerId\"")
        }
        release {
            signingConfig = uploadKey
            val appId = providers.gradleProperty("admobAppId").orNull
            val bannerId = providers.gradleProperty("admobBannerId").orNull.takeIf { appId != null }
            // The SDK crashes at start without an app ID, even when it never loads an ad.
            manifestPlaceholders["admobAppId"] = appId ?: testAdmobAppId
            buildConfigField("String", "ADMOB_BANNER_ID", "\"${bannerId.orEmpty()}\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    // room-testing needs this; without it the app's older copy wins and the migration test crashes.
    constraints { implementation(libs.serialization.core) }
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.compose)
    implementation(libs.navigation.compose)
    implementation(libs.datastore)
    implementation(libs.glance.appwidget)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.billing)
    implementation(libs.play.ads)
    implementation(libs.ump)
    ksp(libs.room.compiler)
    testImplementation(libs.junit)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.junit)
    androidTestImplementation(libs.room.testing)
}
