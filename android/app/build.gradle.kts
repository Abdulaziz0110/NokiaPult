plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

fun env(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

android {
    namespace = "uz.pult.koprik"
    compileSdk = 35

    defaultConfig {
        applicationId = "uz.pult.koprik"
        minSdk = 26
        targetSdk = 35
        // GitHub dagi yig'ish raqami: har yangisi oldingisining ustiga o'rnatiladi (v2 da 5 edi).
        versionCode = (env("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0) + 100
        versionName = "3.0.$versionCode"
        // Ilova yangilanishni shu yerdan qaraydi.
        buildConfigField("String", "REPO", "\"Abdulaziz0110/NokiaPult\"")
        buildConfigField("String", "TAG", "\"nokiapult-latest\"")
    }

    // bt   - faqat Bluetooth va telefonning oddiy buyruqlari (Play Protect to'smaydi)
    // full - ekran boshqaruvi, xabarlar, kamera, SMS va taksi ham bor
    flavorDimensions += "mode"
    productFlavors {
        create("bt") {
            dimension = "mode"
            buildConfigField("boolean", "FULL", "false")
            buildConfigField("String", "APK", "\"PultKoprik\"")
        }
        create("full") {
            dimension = "mode"
            buildConfigField("boolean", "FULL", "true")
            buildConfigField("String", "APK", "\"PultKoprik-Full\"")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Haqiqiy imzo GitHub da qo'yiladi (signing/imzola.sh); bu yerdagisi faqat sinov uchun.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { it.maxHeapSize = "3g" }
        }
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkReleaseBuilds = false
        xmlReport = true
        htmlReport = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// Buyruqlar ro'yxati bitta joyda: server/pult-termux.json. Ilova ichiga shu fayl nusxalanadi.
abstract class CommandList : DefaultTask() {
    @get:InputFile
    abstract val source: RegularFileProperty

    @get:OutputDirectory
    abstract val folder: DirectoryProperty

    @TaskAction
    fun copy() {
        source.get().asFile.copyTo(folder.get().file("buyruqlar.json").asFile, overwrite = true)
    }
}

val commandList = tasks.register<CommandList>("commandList") {
    source.set(rootProject.file("../server/pult-termux.json"))
}
androidComponents.onVariants { it.sources.assets?.addGeneratedSourceDirectory(commandList, CommandList::folder) }

dependencies {
    implementation(project(":core:engine"))

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")

    implementation("androidx.work:work-runtime-ktx:2.10.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("androidx.work:work-testing:2.10.0")
    testImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
