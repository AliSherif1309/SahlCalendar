plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release signing comes from environment variables / GitHub Actions secrets (never stored in this repository).
val keystorePath: String? = System.getenv("KEYSTORE_FILE")

android {
    namespace = "com.sahl.calendar"
    buildFeatures { buildConfig = true }
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sahl.calendar"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "0.1.2"
    }

    signingConfigs {
        if (keystorePath != null) {
            create("sahl") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASS")
                keyAlias = "sahl"
                keyPassword = System.getenv("KEYSTORE_PASS")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (keystorePath != null) {
                signingConfig = signingConfigs.getByName("sahl")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests.all {
            it.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }

    lint {
        // Pure-platform app: no AndroidX / Material dependencies.
        disable += setOf("GradleDependency", "OldTargetApi", "NewerVersionAvailable", "AndroidGradlePluginVersion")
        abortOnError = true
    }
}

dependencies {
    // ZERO third-party runtime dependencies (100% pure platform Kotlin + Java 17 + Android Views/JDK).
    testImplementation("junit:junit:4.13.2")
}

// Pinned SahlTV packaged fonts are staged at build time; installed apps stay 100% offline.
val thmanyahAssets = layout.buildDirectory.dir("generated/thmanyah/assets")
val prepareThmanyah = tasks.register<Exec>("prepareThmanyah") {
    workingDir(rootProject.projectDir)
    commandLine(
        if (System.getProperty("os.name").lowercase().contains("windows")) "python" else "python3",
        "tools/prepare_thmanyah.py",
        "--output",
        thmanyahAssets.get().asFile.absolutePath,
    )
    inputs.file(rootProject.file("tools/prepare_thmanyah.py"))
    outputs.files(listOf("r", "m", "b").map { thmanyahAssets.get().file("thmanyah/$it.bin") })
}
android.sourceSets.getByName("main").assets.srcDir(thmanyahAssets)
tasks.matching { it.name == "preBuild" || it.name.matches(Regex("merge.*Assets")) }.configureEach {
    dependsOn(prepareThmanyah)
}
