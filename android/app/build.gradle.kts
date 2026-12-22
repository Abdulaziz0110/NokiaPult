plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

fun env(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }

android {
    namespace = "uz.pult.koprik"
    compileSdk = 35

    defaultConfig {
        applicationId = "uz.pult.koprik"
        minSdk = 26
        targetSdk = 35
        versionCode = 5
        versionName = "2.0.0"
    }

    signingConfigs {
        create("release") {
            val ks = rootProject.file("../signing/pultkoprik.jks")
            if (ks.exists()) {
                storeFile = ks
                storePassword = env("SIGNING_STORE_PASSWORD") ?: "pultkoprik"
                keyAlias = env("SIGNING_KEY_ALIAS") ?: "pultkoprik"
                keyPassword = env("SIGNING_KEY_PASSWORD") ?: "pultkoprik"
            }
        }
    }

    // bt   - faqat Bluetooth (SMS ruxsatisiz, Play Protect bloklamaydi)
    // full - Bluetooth + SMS + ekran boshqaruvi (Accessibility) - Play Protect ni vaqtincha o'chirib o'rnatiladi
    flavorDimensions += "mode"
    productFlavors {
        create("bt") {
            dimension = "mode"
            buildConfigField("boolean", "SMS_ENABLED", "false")
            buildConfigField("boolean", "CONTROL_ENABLED", "false")
        }
        create("full") {
            dimension = "mode"
            versionNameSuffix = "-full"
            buildConfigField("boolean", "SMS_ENABLED", "true")
            buildConfigField("boolean", "CONTROL_ENABLED", "true")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            val rel = signingConfigs.getByName("release")
            if (rel.storeFile != null) {
                signingConfig = rel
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

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkReleaseBuilds = true
        xmlReport = true
        htmlReport = true
    }
}

dependencies {
    implementation(project(":core:engine"))

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("androidx.work:work-runtime-ktx:2.10.0")

    testImplementation("junit:junit:4.13.2")
}
