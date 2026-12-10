import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// ---------------------------------------------------------------------------------------------
// Ausführung (variant.properties im Projektordner): App-Kennung, Name, Standardsprache,
// Sprachwahl beim ersten Start. Das ist der einzige Unterschied zwischen den Ausführungen.
// ---------------------------------------------------------------------------------------------
val variant = Properties().apply {
    rootProject.file("variant.properties").inputStream().use { load(it) }
}
fun v(key: String): String = variant.getProperty(key)?.trim()
    ?: throw GradleException("variant.properties: Eintrag „$key“ fehlt")

// ---------------------------------------------------------------------------------------------
// Signatur: Schlüssel und Passwörter sind NICHT Teil des Quellcodes.
// Bauen mit  ./gradlew assembleRelease -PsigningDir=/pfad/zum/Schluesselordner
// (oder Umgebungsvariable SIGNING_DIR). Der Ordner enthält signing.properties mit
// storeFile (relativ zum Ordner), storePassword, keyAlias, keyPassword.
// Ohne Angabe entsteht eine unsignierte Release-APK.
// ---------------------------------------------------------------------------------------------
val signingDir: File? = ((findProperty("signingDir") as String?) ?: System.getenv("SIGNING_DIR"))
    ?.let { file(it) }?.takeIf { File(it, "signing.properties").isFile }
val signingProps = Properties().apply {
    signingDir?.let { d -> File(d, "signing.properties").inputStream().use { load(it) } }
}

android {
    namespace = "io.github.outlinesplitter"
    compileSdk = 35

    defaultConfig {
        applicationId = v("applicationId")
        minSdk = 26
        targetSdk = 35
        versionCode = v("versionCode").toInt()
        versionName = v("versionName")

        resValue("string", "app_name", v("appName"))
        resValue("string", "app_title", v("appTitle"))
        buildConfigField("String", "VERSION_LABEL", "\"${v("versionLabel")}\"")
        buildConfigField("String", "DEFAULT_LANGUAGE", "\"${v("defaultLanguage")}\"")
        buildConfigField("boolean", "LANGUAGE_PICKER_ON_FIRST_START", v("languagePickerOnFirstStart"))
        // Name des Startsymbols: bleibt bei Updates gleich, damit Verknüpfungen auf dem Startbildschirm erhalten bleiben
        manifestPlaceholders["launcherName"] = v("launcherName")
    }

    signingConfigs {
        if (signingDir != null) {
            create("release") {
                storeFile = File(signingDir, signingProps.getProperty("storeFile"))
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    kotlinOptions {
        jvmTarget = "11"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Alle Sprachen in jeder Installation (die Sprache wird in der App gewählt, nicht vom System)
    bundle {
        language { enableSplit = false }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            // Optional: anderer Maven-Spiegel für Robolectric-Laufzeitdateien
            System.getenv("ROBOLECTRIC_REPO")?.let { test.systemProperty("robolectric.dependency.repo.url", it) }
            // Optional: großes eigenes PDF für zusätzliche Engine-Tests
            System.getenv("BIG_PDF")?.let { test.environment("BIG_PDF", it) }
            test.maxHeapSize = "3g"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.documentfile)
    implementation(libs.pdfbox.android)
    implementation(libs.kotlinx.coroutines.android)
    debugImplementation(libs.androidx.ui.tooling)

    testImplementation(libs.junit)
    // Oberflächen-Screenshots auf der JVM (Robolectric)
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
