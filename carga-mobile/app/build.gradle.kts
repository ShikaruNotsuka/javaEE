import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Configuración personal de cada integrante (no se sube a Git). Ver carga-mobile/README.md
val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun localProp(name: String, default: String): String =
    localProps.getProperty(name)?.trim()?.takeIf { it.isNotEmpty() } ?: default

android {
    namespace = "uy.cargauy.mobile"
    compileSdk = 35

    defaultConfig {
        applicationId = "uy.cargauy.mobile"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        debug {
            // Por defecto apunta al contenedor carga-app en Docker Compose
            // (localhost:8080 en el host = 10.0.2.2:8080 en el emulador).
            // Cada uno puede cambiarlo con carga.apiBaseUrl en local.properties.
            val apiBaseUrl = localProp("carga.apiBaseUrl", "http://10.0.2.2:8080/carga-uy/api/")
            buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
            buildConfigField("boolean", "USE_FAKE_API", localProp("carga.useFakeApi", "true"))
            buildConfigField("String", "FAKE_API_BEHAVIOR", "\"${localProp("carga.fakeApiBehavior", "OK")}\"")
        }
        release {
            isMinifyEnabled = false
            buildConfigField("String", "API_BASE_URL", "\"https://carga.uy/carga-uy/api/\"")
            buildConfigField("boolean", "USE_FAKE_API", "false")
            buildConfigField("String", "FAKE_API_BEHAVIOR", "\"OK\"")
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

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.navigation.compose)

    // Persistencia local con Room (M4)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Sincronización en segundo plano con WorkManager (M6)
    implementation(libs.androidx.work.runtime.ktx)

    // Cliente REST con Retrofit y OkHttp (M1, M2, M5 y M6)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp)

    debugImplementation(libs.androidx.ui.tooling)

    testImplementation(libs.junit)
}
