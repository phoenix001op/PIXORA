import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Optional release signing: create keystore.properties in the project root with
// storeFile, storePassword, keyAlias, keyPassword. Without it, the release build is unsigned.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// One fixed signing key lets a new APK install over the old one. CI provides it from repository secrets;
// without it the debug build falls back to the machine's own temporary debug key.
val updateKeystore = System.getenv("PIXORA_KEYSTORE")?.takeIf { it.isNotBlank() }?.let(::file)?.takeIf { it.exists() }

android {
    namespace = "com.framed.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.framed.app"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.currentTimeMillis() / 60_000L).toInt()
        versionName = "0.1.0"
    }

    signingConfigs {
        if (updateKeystore != null) {
            getByName("debug") {
                storeFile = updateKeystore
                storePassword = System.getenv("PIXORA_KEYSTORE_PASSWORD")
                keyAlias = "pixora"
                keyPassword = System.getenv("PIXORA_KEYSTORE_PASSWORD")
            }
        }
        if (keystoreProps.containsKey("storeFile")) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfigs.findByName("release")?.let { signingConfig = it }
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
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.datastore.preferences)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Stage 2: lifecycle-aware camera preview and still capture.
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)

    // Stage 3: reads ISO / shutter back from saved JPEGs to verify manual exposure.
    implementation(libs.androidx.exifinterface)

    // Stage 4: on-device face and object detection (models are bundled, no network needed).
    implementation(libs.mlkit.face.detection)
    implementation(libs.mlkit.objectdetection)

    // Unit tests for the pure composition / tracking logic in ai/.
    testImplementation(libs.junit)
}
