import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Android only updates an app when both versions are signed with the same key, so releases need one that lasts.
// The key and its password stay out of Git. This PC keeps them in local.properties, and GitHub in its secrets.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.reader().use(::load)
}
val signingStoreFile: String? =
    localProperties.getProperty("signing.storeFile") ?: System.getenv("SIGNING_STORE_FILE")
val signingStorePassword: String? =
    localProperties.getProperty("signing.storePassword") ?: System.getenv("SIGNING_STORE_PASSWORD")

android {
    namespace = "app.cribbagecoach"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "app.cribbagecoach"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "1.1.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (signingStoreFile != null) {
            create("release") {
                storeFile = file(signingStoreFile)
                storePassword = signingStorePassword
                keyAlias = "cribbage-coach"
                keyPassword = signingStorePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test.junit)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
}

if (signingStoreFile == null) {
    tasks.matching { it.name == "assembleRelease" }.configureEach {
        doLast {
            logger.warn(
                "This release is signed with the debug key of this computer, because no other key is set up. " +
                    "It will not install over a release from anywhere else. See \"Signing\" in README.md.",
            )
        }
    }
}
