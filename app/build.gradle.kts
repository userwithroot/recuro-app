import java.time.LocalDate

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val vc = (project.findProperty("vc") as String?)?.toIntOrNull() ?: 1

android {
    namespace = "app.recuro"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.recuro"
        minSdk = 26
        targetSdk = 34
        versionCode = vc
        versionName = "1.$vc"
        // месяц сборки для экрана «Опции» (обновляется при каждой сборке)
        resValue("string", "build_month", LocalDate.now().toString().substring(0, 7))
    }

    // Фиксированный ключ: все сборки подписаны одинаково, поэтому обновляются поверх друг друга.
    signingConfigs {
        create("release") {
            storeFile = file("recuro.jks")
            storePassword = "recuro123"
            keyAlias = "recuro"
            keyPassword = "recuro123"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        resValues = true
    }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
}
