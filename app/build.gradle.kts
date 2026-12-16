plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.zon.drive"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.zon.drive"
        minSdk = 24
        targetSdk = 35
        versionCode = 3
        versionName = "0.2.1"
    }

    // مفتاح توقيع ثابت لكل النسخ، وإلا الأندرويد يرفض التحديث ("التطبيق ليس مثبتًا").
    // المفتاح نفسه مو في المستودع: GitHub يحطه وقت البناء من الإعدادات السرية (Secrets).
    val keyFile = System.getenv("ZON_KEYSTORE_FILE")
    val keyPass = System.getenv("ZON_KEY_PASS")
    val hasKey = !keyFile.isNullOrBlank() && !keyPass.isNullOrBlank() && file(keyFile).exists()
    signingConfigs {
        if (hasKey) create("zon") {
            storeFile = file(keyFile!!)
            storePassword = keyPass
            keyAlias = "zondrive"
            keyPassword = keyPass
        }
    }

    buildTypes {
        debug {
            if (hasKey) signingConfig = signingConfigs.getByName("zon")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName(if (hasKey) "zon" else "debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.osmdroid:osmdroid-android:6.1.20")
}
