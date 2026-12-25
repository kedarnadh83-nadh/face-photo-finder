plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val gistId: String = (project.findProperty("GIST_ID") as String?) ?: ""
val gistToken: String = (project.findProperty("GIST_TOKEN") as String?) ?: ""

android {
    namespace = "com.example.facefinder"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.facefinder"
        minSdk = 24
        targetSdk = 34
        versionCode = (project.findProperty("versionCode") as String?)?.toIntOrNull() ?: 1
        versionName = "1.0"

        buildConfigField("String", "GIST_ID", "\"$gistId\"")
        buildConfigField("String", "GIST_TOKEN", "\"$gistToken\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    androidResources {
        noCompress += "tflite"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("com.google.mlkit:face-detection:16.1.7")
    implementation("org.tensorflow:tensorflow-lite:2.16.1")
}
