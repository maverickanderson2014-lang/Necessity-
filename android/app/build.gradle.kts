plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
val runNo = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
android {
    namespace = "app.necessity"
    compileSdk = 34
    defaultConfig {
        applicationId = "app.necessity"
        minSdk = 26
        targetSdk = 34
        versionCode = runNo
        versionName = "3.$runNo"
    }
    signingConfigs {
        create("rel") {
            storeFile = file("../necessity.jks")
            storePassword = "necessity"
            keyAlias = "necessity"
            keyPassword = "necessity"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("rel")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint { abortOnError = false; checkReleaseBuilds = false }
}
dependencies {
    implementation("androidx.webkit:webkit:1.11.0")
    implementation("androidx.core:core-ktx:1.13.1")
}
