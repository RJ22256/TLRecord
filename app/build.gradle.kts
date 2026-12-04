plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.tlrecord.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.tlrecord.app"
        minSdk = 29
        targetSdk = 36
        // Every CI run gets a higher version code, which app stores require for each update.
        versionCode = 100 + (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0)
        versionName = "1.0.0"
        buildConfigField("String", "STORE_URL", "\"https://galaxystore.samsung.com/detail/com.tlrecord.app\"")
    }

    flavorDimensions += "store"
    productFlavors {
        // Samsung Galaxy Store: Pro is bought with Samsung In-App Purchase.
        create("galaxy") {
            dimension = "store"
        }
        // APKs published on GitHub: same free limit, Pro is only sold on Galaxy Store.
        create("github") {
            dimension = "store"
            applicationIdSuffix = ".github"
        }
    }

    signingConfigs {
        // CI signs releases with your own key when these are set as repository secrets
        // (see README). Without them the release APK is signed with the debug key.
        val storePath = System.getenv("TLRECORD_KEYSTORE_PATH")
        if (!storePath.isNullOrBlank()) {
            create("release") {
                storeFile = file(storePath)
                storePassword = System.getenv("TLRECORD_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("TLRECORD_KEY_ALIAS")
                keyPassword = System.getenv("TLRECORD_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.transformer)

    implementation(libs.okhttp)
    implementation(libs.haze)
    "galaxyImplementation"(libs.samsung.iap)
    implementation(libs.coil.compose)
    implementation(libs.coil.video)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
}
