// The "YouTube Music" source plugin for ykwim, shipped outside the app as youtube_music.yk.src.
// It is built as an APK only to get a dex file: ykwim loads it with its own class loader
// (runtime "dex"), so NewPipe Extractor and everything it needs live here, not in the app.
plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.ykwim.yt"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.ykwim.yt"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures { buildConfig = false; resValues = false }

    packaging {
        resources {
            excludes += listOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/*.version", "/META-INF/*.kotlin_module", "kotlin-tooling-metadata.json", "/META-INF/versions/**")
        }
    }
    dependenciesInfo { includeInApk = false; includeInBundle = false }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(libs.newpipe.extractor)
    coreLibraryDesugaring(libs.desugar)
}
