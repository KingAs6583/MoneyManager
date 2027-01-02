plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.androidx.baselineprofile)
}

android {
    namespace = "com.fidluc.moneymanager"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.fidluc.moneymanager"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        testInstrumentationRunnerArguments["notAnnotation"] =
            "com.fidluc.moneymanager.uitest.PerfBenchmark"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    testBuildType = "uitest"

    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("KEYSTORE_PATH")
            if (!keystorePath.isNullOrEmpty() && file(keystorePath).exists()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            val releaseSigning = signingConfigs.getByName("release")
            val allowUnsignedRelease = providers.gradleProperty("allowUnsignedRelease")
                .map { it.equals("true", ignoreCase = true) }
                .orElse(false)
                .get()
            val isPackagedReleaseRequested = gradle.startParameter.taskNames.any {
                it.contains("assembleRelease", ignoreCase = true) ||
                        it.contains("bundleRelease", ignoreCase = true)
            }
            if (releaseSigning.storeFile != null) {
                signingConfig = releaseSigning
            } else if (isPackagedReleaseRequested && !allowUnsignedRelease) {
                throw GradleException(
                    "Release packaging requires KEYSTORE_PATH, KEYSTORE_PASSWORD, KEY_ALIAS, and KEY_PASSWORD environment variables (or pass -PallowUnsignedRelease=true for unsigned CI/dev builds)."
                )
            } else if (!allowUnsignedRelease) {
                signingConfig = signingConfigs.getByName("debug")
            }
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
            /*Added Extra*/
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // Package native symbol table into .aab for Play Console debug symbol support
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
            }
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        create("benchmark") {
            initWith(buildTypes.getByName("release"))
            applicationIdSuffix = ".benchmark"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            isDebuggable = false
            isProfileable = true
        }
        create("uitest") {
            initWith(buildTypes.getByName("debug"))
            applicationIdSuffix = ".uitest"
            versionNameSuffix = "-uitest"
            matchingFallbacks += listOf("debug")
            isDebuggable = true
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = false
        shaders = false
        viewBinding = false
        aidl = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/DEPENDENCIES"
            excludes += "META-INF/LICENSE"
            excludes += "META-INF/LICENSE.txt"
            excludes += "META-INF/license.txt"
            excludes += "META-INF/NOTICE"
            excludes += "META-INF/NOTICE.txt"
            excludes += "META-INF/notice.txt"
            excludes += "META-INF/ASL2.0"
        }
        jniLibs {
            keepDebugSymbols += setOf(
                "**/libandroidx.graphics.path.so",
                "**/libdatastore_shared_counter.so"
            )
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "2048m"
                it.forkEvery = 40
                val includeStressTests =
                    providers.gradleProperty("includeStressTests").orNull == "true"
                if (!includeStressTests) {
                    it.exclude("**/stresstest/**")
                }
            }
        }
    }

    lint {
        lintConfig = file("lint.xml")
        abortOnError = true
        checkDependencies = false
        checkReleaseBuilds = true
        ignoreTestSources = true
        checkTestSources = false
        disable += setOf("TrustAllX509TrustManager")
    }

    sourceSets {
        getByName("uitest") {
            kotlin.directories.add("src/debug/java")
        }
        getByName("benchmark") {
            kotlin.directories.add("src/release/java")
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Serialize KSP Room schema exports across variants to prevent concurrent writes to app/schemas/.
tasks.matching { it.name == "kspUitestKotlin" }.configureEach {
    mustRunAfter(tasks.matching { it.name == "kspDebugKotlin" })
}
tasks.matching { it.name == "kspReleaseKotlin" }.configureEach {
    mustRunAfter(tasks.matching { it.name == "kspDebugKotlin" || it.name == "kspUitestKotlin" })
}
tasks.matching { it.name == "kspBenchmarkKotlin" }.configureEach {
    mustRunAfter(tasks.matching { it.name == "kspDebugKotlin" || it.name == "kspUitestKotlin" || it.name == "kspReleaseKotlin" })
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    // viewmodel and navigation
    implementation(libs.androidx.navigation.compose)
    // Settings Storage
    implementation(libs.androidx.datastore.preferences)
    // File Access
    implementation(libs.androidx.documentfile)
    // Excel & Digital PDF Streaming Parsers
    implementation(libs.sheetstream)
    implementation(libs.pdftablestream)
    // icons 1MB size
    implementation(libs.androidx.compose.material.icons.core)

    // Security & Biometrics
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.lifecycle.process)

    // Room DB
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Navigation & Serialization
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.collections.immutable)

    // Vico Chart
    implementation(libs.vico.compose)
    implementation(libs.vico.compose.m3)
    implementation(libs.vico.core)

    // Google Play Services & Drive API
    implementation(libs.play.services.auth)
    implementation(libs.google.api.client.android)
    implementation(libs.google.api.services.drive)
    implementation(libs.google.http.client.gson)

    // Background Scheduling (Daily Auto-Backup)
    implementation(libs.androidx.work.runtime.ktx)

    // Baseline Profile Installer
    implementation(libs.androidx.profileinstaller)
    baselineProfile(project(":baselineprofile"))

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.uiautomator)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
    add("uitestImplementation", libs.androidx.compose.ui.test.manifest)
}

kotlin {
    jvmToolchain(21)
}