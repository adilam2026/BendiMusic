plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val ksFile = System.getenv("BM_KEYSTORE")?.let { file(it) }
val hasKey = ksFile != null && ksFile.exists()
// Version définitive non signée, signée ensuite à part : -PbendiUnsigned
val unsignedRelease = project.hasProperty("bendiUnsigned")
val definitive = hasKey || unsignedRelease
val number = (System.getenv("BM_VERSION_CODE") ?: System.getenv("GITHUB_RUN_NUMBER"))?.toIntOrNull()

android {
    namespace = "ma.bendi.music"
    compileSdk = 35

    defaultConfig {
        applicationId = "ma.bendi.music"
        minSdk = 29
        targetSdk = 35
        versionCode = number ?: 1
        versionName = "1.0." + (number ?: 0)
        manifestPlaceholders["appLabel"] = "BendiMusic"
        // Sans clé durable : version de test, qui n'occupe jamais la place de la version définitive.
        if (!definitive) {
            applicationIdSuffix = ".test"
            versionNameSuffix = "-test"
            manifestPlaceholders["appLabel"] = "BendiMusic Test"
        }
    }

    signingConfigs {
        create("bendi") {
            if (hasKey) {
                storeFile = ksFile
                storePassword = System.getenv("BM_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("BM_KEY_ALIAS")
                keyPassword = System.getenv("BM_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (unsignedRelease) null else signingConfigs.getByName(if (hasKey) "bendi" else "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-session:1.5.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.google.guava:guava:33.3.1-android")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
