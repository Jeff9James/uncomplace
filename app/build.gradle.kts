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
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        applicationId = "app.uncomplace"
        minSdk = 26
        targetSdk = 36
        versionCode = 38
        versionName = "0.9.8"
    }

    signingConfigs {
        // A committed test key, used for BOTH debug and release, so an upgrade installs over the
        // previous build without an uninstall and without a Play account. It is public on
        // purpose and is not an upload key: replace it before anything goes to Play.
        create("test") {
            storeFile = rootProject.file("keystore/uncomplace-test.jks")
            storePassword = "uncomplace"
            keyAlias = "uncomplace"
            keyPassword = "uncomplace"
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
            signingConfig = signingConfigs.getByName("test")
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

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
