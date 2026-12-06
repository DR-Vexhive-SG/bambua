import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Clave de arranque del Worker (solo debug). No se versiona: se pasa con -Pbambua.bootstrapKey o
// BAMBUA_BOOTSTRAP_KEY. En release queda vacía para no meter un secreto en un APK distribuido.
val salditoBootstrapKey = ((project.findProperty("bambua.bootstrapKey") as String?)
    ?: System.getenv("BAMBUA_BOOTSTRAP_KEY") ?: "")
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")

val keystoreProps = Properties().apply {
    // B3 (v0.4): el keystore vive FUERA del repo (../keystore/ del operador) — nunca en el git.
    val f = rootProject.projectDir.parentFile.resolve("keystore/keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.bambua.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.bambua.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 8
        versionName = "0.3.0"
        buildConfigField("String", "SALDITO_BOOTSTRAP_KEY", "\"\"")
    }

    signingConfigs {
        create("release") {
            if (keystoreProps.isNotEmpty()) {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystoreProps.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
            // Compilação reproduzível: não grava no APK o commit/estado do git de quem compilou.
            vcsInfo.include = false
        }
        debug {
            applicationIdSuffix = ".debug"
            buildConfigField("String", "SALDITO_BOOTSTRAP_KEY", "\"$salditoBootstrapKey\"")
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

    // Android 13+: o Bambua aparece na tela "Idioma do app" do sistema com as 10 línguas (RF-LNG-02).
    androidResources {
        generateLocaleConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("roborazzi.test.record", "true")
            it.systemProperty("roborazzi.output.dir", rootProject.file("screenshots").absolutePath)
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            // Imagens da página do F-Droid: ./gradlew testDebugUnitTest --tests '*StoreAssetsTest' -PstoreAssets=true
            it.systemProperty("bambua.storeAssets", (project.findProperty("storeAssets") ?: "false").toString())
            // Quadros das animações do passeio, para montar GIFs: ./gradlew testDebugUnitTest --tests '*TourTest' -PtourGif=true
            it.systemProperty("bambua.tourGif", (project.findProperty("tourGif") ?: "false").toString())
            it.maxHeapSize = "1536m"
        }
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    // O Android Gradle Plugin embute no APK um bloco de metadados criptografado com a chave do Google.
    // Ninguém além do Google consegue ler, então o F-Droid pede para desligar.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

// Compilação reproduzível (F-Droid): o perfil de inicialização (assets/dexopt/baseline.prof e .profm)
// pode sair diferente de uma máquina para outra. Sem ele, o APK compilado pelo F-Droid fica idêntico ao do GitHub.
tasks.configureEach {
    if (name.contains("ArtProfile")) enabled = false
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        optIn.add("androidx.compose.material3.ExperimentalMaterial3Api")
        optIn.add("androidx.compose.foundation.layout.ExperimentalLayoutApi")
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.fragment.ktx)
    // D8/D9: suscripción mensual y anual con Google Play Billing; la app corre en Play Store.
    // Play Billing Library 9.1.0: Play no acepta apps nuevas con la 7.x desde el 2026-11-01.
    implementation(libs.android.billing.ktx) {
        // Privacidad (carta §6: sin analítica). Desde su versión 6, la librería de Google registra cada
        // llamada a su API (resultado, hora, modelo y fabricante del teléfono, huella de compilación,
        // versión de Android, país, nombre del paquete) y la sube a Google con este artefacto
        // (MEDIDO en el emulador el 2026-12-04: dos eventos encolados tras un "Restaurar compra").
        // Sin él, el logger de la librería falla en silencio —lleva un "atrapa todo" en su
        // inicialización— y la compra no depende de él. Si alguna vez hay que devolverlo, es esta línea.
        exclude(group = "com.google.android.datatransport", module = "transport-backend-cct")
        // billing la declara pero ninguna de sus clases la usa (revisado en el bytecode de 7.1.1 y 9.1.0).
        exclude(group = "com.google.android.gms", module = "play-services-location")
    }
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
