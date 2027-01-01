plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.cadentelite.cadence"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.cadentelite.cadence"
        minSdk = 26
        targetSdk = 35
        versionCode = System.getenv("CADENCE_VERSION_CODE")?.toIntOrNull() ?: 1000
        versionName = System.getenv("CADENCE_VERSION_NAME")?.removePrefix("v")?.takeIf { it.isNotBlank() } ?: "1.00"
        // Set the repository variable CADENCE_SERVER_URL so the app ships already connected to your server.
        val published = rootProject.file("server.json").takeIf { it.exists() }
            ?.let { Regex("\"url\"\\s*:\\s*\"(https://[^\"\\\\]+)\"").find(it.readText())?.groupValues?.get(1) }
        val serverUrl = System.getenv("CADENCE_SERVER_URL")?.takeIf { it.isNotBlank() } ?: published.orEmpty()
        buildConfigField("String", "RESONANCE_URL", "\"${serverUrl.filter { it != '"' && it != '\\' }.trimEnd('/')}\"")
        buildConfigField("String", "SIGNER_SHA256", "\"${System.getenv("CADENCE_SIGNER_SHA256").orEmpty()}\"")
    }

    // Signing keys are read from the environment only. They are never stored in the repository.
    val keystore = System.getenv("CADENCE_KEYSTORE")?.takeIf { it.isNotBlank() && file(it).exists() }
    signingConfigs {
        if (keystore != null) create("production") {
            storeFile = file(keystore)
            storePassword = System.getenv("CADENCE_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("CADENCE_KEY_ALIAS")
            keyPassword = System.getenv("CADENCE_KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Phones are ARM; leaving out emulator libraries keeps the voice engine from doubling the download.
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
            signingConfig = signingConfigs.findByName("production") ?: signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-Xskip-metadata-version-check",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi",
        )
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES")
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar)
    implementation(libs.core.ktx)
    implementation(libs.splash)
    implementation(libs.activity.compose)
    implementation(libs.fragment)
    implementation(libs.biometric)
    implementation(libs.appcompat)
    implementation(libs.lifecycle.runtime)
    implementation(libs.navigation)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.hls)
    implementation(libs.media3.session)
    implementation(libs.media3.okhttp)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore)
    implementation(libs.work)
    implementation(libs.palette)
    implementation(libs.coil)
    implementation(libs.coil.gif)
    implementation(libs.okhttp)
    implementation(libs.serialization)
    implementation(libs.coroutines.guava)
    implementation(libs.reorderable)
    implementation(libs.haze)
    implementation(libs.newpipe)
    implementation(libs.livekit)
    implementation(libs.credentials)
    implementation(libs.credentials.play)
    testImplementation(libs.junit)
}
