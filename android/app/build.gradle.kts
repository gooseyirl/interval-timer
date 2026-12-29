plugins {
    id("com.android.application")
}

android {
    namespace = "com.gooseco.intervaltimer"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.gooseco.intervaltimer"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        manifestPlaceholders["appLabel"] = "Interval Timer"

        // -PtestBuild=true (the Test APK workflow): a separate app, "Interval
        // Timer Test", so it can sit next to a future store version.
        if (providers.gradleProperty("testBuild").orNull == "true") {
            applicationIdSuffix = ".test"
            manifestPlaceholders["appLabel"] = "Interval Timer Test"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    testOptions {
        unitTests.all {
            it.testLogging {
                exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
            }
        }
    }
}

base {
    archivesName.set("interval-timer-${android.defaultConfig.versionName}")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.activity:activity-ktx:1.13.0")
    implementation("com.google.android.material:material:1.13.0")

    testImplementation("junit:junit:4.13.2")
}
