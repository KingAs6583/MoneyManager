plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.androidx.baselineprofile)
}

android {
    namespace = "com.fidluc.moneymanager.baselineprofile"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 28
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    targetProjectPath = ":app"
}

baselineProfile {
    useConnectedDevices = true
}

// Safety guard: AGP's baselineprofile plugin generates `benchmarkRelease` derived from `release`,
// which resolves to `com.fidluc.moneymanager` (ignoring `app`'s `.benchmark` applicationIdSuffix).
// Prevent accidental installs/clears against a device holding real user data, and fail fast
// before compiling `benchmarkRelease`.
val allowProductionPackageId = providers.gradleProperty("allowProductionPackageId")
    .map { it.equals("true", ignoreCase = true) }
    .orElse(false)
    .get()

if (!allowProductionPackageId) {
    gradle.taskGraph.whenReady {
        val blockedTask = allTasks.firstOrNull { task ->
            task.project == project &&
                    (task.name.contains("connectedBenchmark", ignoreCase = true) ||
                            task.name.contains("collectBenchmark", ignoreCase = true))
        }
        if (blockedTask != null) {
            throw GradleException(
                "BLOCKED: '${blockedTask.path}' targets production packageId 'com.fidluc.moneymanager' " +
                        "(AGP benchmarkRelease ignores `.benchmark` suffix). " +
                        "Run only on a dedicated emulator/test device with -PallowProductionPackageId=true."
            )
        }
    }
}

dependencies {
    implementation(libs.androidx.junit)
    implementation(libs.androidx.espresso.core)
    implementation(libs.androidx.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}
