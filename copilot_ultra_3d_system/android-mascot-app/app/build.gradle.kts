import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.seuprojeto.copilot"
    compileSdk = 35

    // Segredos de acesso ao Hub: lidos de local.properties (nao versionado) ou
    // de variaveis de ambiente. NUNCA ficam no codigo-fonte nem no APK.
    val localProps = Properties().apply {
        val f = rootProject.file("local.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    fun secret(key: String, env: String): String {
        val raw = (localProps.getProperty(key) ?: System.getenv(env) ?: "").trim()
        return raw.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "")
    }
    val hubUrlDefault = "https://copilot-ultra-3d-hub.onrender.com"
    val hubUrl = secret("copilot.hub.url", "HC_CLOUD_HUB_URL").ifBlank { hubUrlDefault }
    val hubToken = secret("copilot.hub.token", "HC_CLOUD_HUB_TOKEN")

    // Assinatura Release: lida de variaveis de ambiente no processo de build.
    // NUNCA comitar henrique_release.jks nem a senha.
    // Para build local: HC_KEYSTORE_PATH, HC_KEYSTORE_PASSWORD, HC_KEY_ALIAS
    signingConfigs {
        create("release") {
            val ksPath = System.getenv("HC_KEYSTORE_PATH") ?: ""
            val ksPass = System.getenv("HC_KEYSTORE_PASSWORD") ?: ""
            val alias = System.getenv("HC_KEY_ALIAS") ?: "copilot_hc"
            if (ksPath.isNotBlank() && ksPass.isNotBlank()) {
                storeFile = file(ksPath)
                storePassword = ksPass
                keyAlias = alias
                keyPassword = ksPass
            }
        }
    }

    defaultConfig {
        applicationId = "com.seuprojeto.copilot" // app real do usuário (o antigo .dev era teste local)
        minSdk = 26
        targetSdk = 35
        versionCode = 17
        versionName = "13.0.0"
        resValue("string", "developer_name", "Henrique De Carvalho")
        resValue("string", "developer_contact", "+55 (21) 98315-8911 | rickjax123@gmail.com")
        buildConfigField("String", "CLOUD_HUB_URL", "\"$hubUrl\"")
        buildConfigField("String", "CLOUD_HUB_TOKEN", "\"$hubToken\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes {
        getByName("release") {
            // Sem as variaveis de ambiente, o Release usa o keystore debug padrao do AGP
            // (nunca falha o build). Com as variaveis, assina com o keystore oficial.
            if (System.getenv("HC_KEYSTORE_PATH")?.isNotBlank() == true) {
                signingConfig = signingConfigs.getByName("release")
            } else {
                signingConfig = signingConfigs.getByName("debug")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
configurations.all {
    resolutionStrategy {
        force("org.jetbrains.kotlin:kotlin-stdlib:2.0.21")
        force("org.jetbrains.kotlin:kotlin-stdlib-jdk8:2.0.21")
    }
}

dependencies {
    // AndroidX generated per-package R classes: required by AndroidX Startup/Work at debug runtime.
    // Scope limited to debug so Release/CI JetifyTransform never receives generated R.jar.
    debugRuntimeOnly(files(layout.buildDirectory.file("intermediates/compile_and_runtime_not_namespaced_r_class_jar/debug/processDebugResources/R.jar").get().asFile))

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("io.github.sceneview:sceneview:2.2.1")
    implementation("androidx.dynamicanimation:dynamicanimation:1.0.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    // Agendamento em segundo plano / auto-regeneracao (WorkManager)
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // --- MOTORES V3.0 ---

    // Motor 3D PBR Nativo do Google (Corpo completo .glb com transparência)
    implementation("com.google.android.filament:filament-android:1.52.0")
    implementation("com.google.android.filament:filament-utils-android:1.52.0")
    implementation("com.google.android.filament:gltfio-android:1.52.0")

    // Motor IA Real 100% Offline no Dispositivo (Gemma / Llama / Qwen)
    implementation("com.google.mediapipe:tasks-genai:0.10.22")

    // --- Testes JVM (Plano v11.0.0-master - Fase 2, Agente A) ---
    testImplementation("junit:junit:4.13.2")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.robolectric:robolectric:4.15.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("org.json:json:20231013")

    // --- Teste instrumentado de smoke (regressao do crash da Arena) ---
    androidTestImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:core:1.6.1")
}
