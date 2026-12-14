plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.coffeedar.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.coffeedar.app"
        minSdk = 24
        targetSdk = 34
        versionCode = 10
        versionName = "2.0.1"
    }

    // Chave propria, guardada como segredo no GitHub (COFFEEDAR_KEYSTORE).
    // Com ela, toda versao nova instala por cima da anterior sem apagar nada.
    // Sem ela, cai na chave de debug — que muda a cada build, e ai o Android
    // recusa instalar por cima.
    val arquivoDaChave = file("keystore.jks")
    val temChavePropria = arquivoDaChave.exists() &&
        !System.getenv("COFFEEDAR_KEYSTORE_PASSWORD").isNullOrBlank()

    signingConfigs {
        if (temChavePropria) {
            create("coffeedar") {
                storeFile = arquivoDaChave
                storePassword = System.getenv("COFFEEDAR_KEYSTORE_PASSWORD")
                keyAlias = "coffeedar"
                keyPassword = System.getenv("COFFEEDAR_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (temChavePropria) {
                signingConfigs.getByName("coffeedar")
            } else {
                signingConfigs.getByName("debug")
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
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.2")
    implementation("androidx.navigation:navigation-compose:2.7.7")

    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
