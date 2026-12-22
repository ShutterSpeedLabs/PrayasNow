import java.util.Properties

plugins {
    id("com.android.application")
    id("com.google.gms.google-services")
    id("kotlin-android")
    id("kotlin-kapt")
    id("dagger.hilt.android.plugin")
}

val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    namespace = "app.shutterspeedlabs.prayasnow"
    compileSdk = 36

    defaultConfig {
        // Keep the existing id while the Firebase app for the final package is being set
        // up; README documents the one change needed before the first Play upload.
        applicationId = "app.shutterspeedlabs.prayasnow"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "app.shutterspeedlabs.prayasnow.HiltTestRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
        buildConfigField("String", "API_BASE_URL", "\"https://prayasnow.shutterspeedlabs.com\"")
    }

    signingConfigs {
        create("release") {
            if (keystoreProperties.isNotEmpty()) {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // R8 is deliberately off. Hilt, Room and Firebase all rely on reflection, and a
            // minified build can break them in ways a JVM test cannot see — it would only
            // show up after release. Turning it on is a separate, device-verified change.
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    bundle {
        language {
            // The app switches locale at runtime (Profile → Language), and an App Bundle
            // installs only the locales matching the device by default. Without this, a
            // student on an English device who picks Hindi gets English strings, because
            // values-hi/ never shipped in their split.
            enableSplit = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kapt {
    arguments {
        arg("room.schemaLocation", "$projectDir/schemas")
    }
}

// MigrationTestHelper reads the exported schemas from the androidTest assets, not from the
// build directory. Without this the migration test fails with "missing 8.json".
android.sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")

// StringResourceParityTest reads values/ and values-hi/ from disk, so Gradle must treat them
// as inputs. Without this the test is cached as up-to-date after a string is added, and the
// parity check silently stops checking.
tasks.withType<Test>().configureEach {
    inputs.dir("src/main/res").withPropertyName("stringResources")
}

dependencies {
    // Core Android
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)

    // Firebase
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    
    // Google Sign-In
    implementation(libs.google.play.services.auth)
    
    // Room
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    // @Fts4 lives here; Room needs it on the compile classpath for the offline search index.
    implementation(libs.room.common)
    kapt(libs.room.compiler)
    
    // Navigation
    implementation(libs.androidx.navigation.compose)

    // Background sync of offline quiz data
    implementation(libs.androidx.work.runtime.ktx)

    // @HiltWorker: injects the Room database and reminder settings into the worker
    implementation("androidx.hilt:hilt-work:1.2.0")
    kapt("androidx.hilt:hilt-compiler:1.2.0")

    // DataStore — persisted "last synced" timestamp gating catalogue sync
    implementation(libs.androidx.datastore.preferences)
    
    // ViewModel
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
    
    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.7.3")
    
    // Image Loading (Coil)
    implementation("io.coil-kt:coil-compose:2.4.0")

    // Hilt
    implementation(libs.hilt.android)
    kapt(libs.hilt.android.compiler)
    implementation(libs.hilt.navigation.compose)
    kapt(libs.hilt.compiler)
    
    // JSON
    implementation(libs.gson)
    
    // Testing
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
    
    // Hilt testing
    androidTestImplementation(libs.hilt.android.testing)
    kaptAndroidTest(libs.hilt.android.compiler)
    // Room migration tests (4→13). Needs the exported schemas, which live in app/schemas.
    androidTestImplementation(libs.room.testing)
}