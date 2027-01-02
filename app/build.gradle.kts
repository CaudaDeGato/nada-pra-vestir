plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// Cada build do GitHub ganha um número maior, assim o celular aceita como atualização.
// O +29 continua a contagem de antes deste repositório (a última versão era a 30).
val numeroBuild = 29 + (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    // Nome interno do código. O identificador que o Android enxerga é o applicationId, logo abaixo.
    namespace = "com.caudadegato.nadapravestir"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.caudadegato.nadapravestir"
        minSdk = 26
        targetSdk = 35
        versionCode = numeroBuild
        versionName = "0.1.$numeroBuild"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // A chave fixa do app NÃO fica no repositório: o GitHub Actions a recebe dos Secrets e passa o caminho
        // em CHAVE_APP e a senha em KEYSTORE_SENHA. É ela que deixa a versão nova instalar por cima da antiga, sem apagar os dados.
        // Sem CHAVE_APP, usa a chave de testes da própria máquina (o APK não atualiza o app já instalado).
        getByName("debug") {
            System.getenv("CHAVE_APP")?.takeIf { it.isNotEmpty() }?.let {
                val senha = System.getenv("KEYSTORE_SENHA")
                storeFile = file(it)
                storePassword = senha
                keyPassword = senha
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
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
    // Deixa os testes da máquina abrirem as telas do app.
    testOptions { unitTests.isIncludeAndroidResources = true }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")

    // Celular virtual (prints automáticos no GitHub)
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
}
