import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "app.uncomplace"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "app.uncomplace"
        minSdk = 26
        targetSdk = 36
        // The tag and these two must agree; the release job refuses to publish otherwise.
        versionCode = 280
        versionName = "0.9.253"
    }

    signingConfigs {
        // The committed test key, for local debug builds only. It is public on purpose: it is in
        // this repository with its password in this file, so anything it signs can be replaced by
        // anyone. Nothing that goes to Play may carry it.
        create("test") {
            storeFile = rootProject.file("keystore/uncomplace-test.jks")
            storePassword = "uncomplace"
            keyAlias = "uncomplace"
            keyPassword = "uncomplace"
        }
        // The private upload key, used only when the environment names it: the Play bundle has to
        // be signed by Gradle itself, because a bundle re-signed after the fact - strip the old
        // signature, zip it again, sign the zip - is rejected by the console as "an invalid
        // signature", which is what happened to the first two uploads of 0.9.252. Nothing in CI
        // sets these, so the release APK on the release page stays on the test key.
        create("upload") {
            val store = System.getenv("UPLOAD_KEYSTORE")
            if (store != null) {
                storeFile = file(store)
                storePassword = System.getenv("UPLOAD_STORE_PASSWORD")
                keyAlias = System.getenv("UPLOAD_KEY_ALIAS") ?: "uncomplace-upload"
                keyPassword = System.getenv("UPLOAD_KEY_PASSWORD")
                    ?: System.getenv("UPLOAD_STORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // Same key as release, so switching between the two never needs an uninstall.
            signingConfig = signingConfigs.getByName("test")
        }
        release {
            // Diagnostic build: R8 off, so a release-only start-up crash can be pinned on the
            // code rather than on the shrinker in one install.
            isMinifyEnabled = false
            isShrinkResources = false
            // The test key, always, so the APK on the release page installs over the last one
            // without an uninstall. It is public, so it never signs anything for Play: the Play
            // bundle is the CI-built AAB re-signed with the private upload key by
            // scripts/play-aab.sh, at the moment of the upload.
            signingConfig = if (System.getenv("UPLOAD_KEYSTORE") != null) {
                signingConfigs.getByName("upload")
            } else {
                signingConfigs.getByName("test")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    buildFeatures {
        compose = true
        // The version comes from the build, not from a constant somebody has to remember to
        // bump. It is how a screenshot from a phone says which build it is.
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests {
            // Robolectric needs the merged resources to render real Compose content.
            isIncludeAndroidResources = true
            all { test ->
                test.maxHeapSize = "420m"
                // Roborazzi writes the PNGs only when this reaches the test JVM. CI passes
                // -Proborazzi.test.record=true while a local run passes -PrecordRoborazzi, and
                // honouring only one of them meant CI never recorded: every screenshot in the
                // artifact was the committed file, so a green build proved nothing visual.
                val record = project.hasProperty("recordRoborazzi") ||
                    project.findProperty("roborazzi.test.record")?.toString()?.toBoolean() == true
                if (record) {
                    test.systemProperty("roborazzi.test.record", "true")
                }
            }
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.profileinstaller)

    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
