import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// URL del backend propio que hace de puente con el proveedor de IA (nunca una API key).
// Vacía = la app usa el análisis de demostración (MOCK), claramente indicado en la interfaz.
val aiBackendUrl: String = (project.findProperty("nutriai.aiBackendUrl") as String?)
    ?: System.getenv("NUTRIAI_AI_BACKEND_URL")
    ?: ""

// Firma de release para Google Play. La clave NUNCA se guarda en el repositorio. Se lee de:
//  1. variables de entorno NUTRIAI_KEYSTORE_PATH, NUTRIAI_KEYSTORE_PASSWORD, NUTRIAI_KEY_ALIAS,
//     NUTRIAI_KEY_PASSWORD (las usa GitHub Actions con los secretos del repositorio), o
//  2. el archivo nutriai/keystore.properties (ignorado por git), para compilar en tu ordenador.
// Ver PUBLICAR_GOOGLE_PLAY.md.
data class ReleaseKey(
    val storePath: String,
    val storePassword: String,
    val keyAlias: String,
    val keyPassword: String,
)

val releaseKey: ReleaseKey? = run {
    val props = Properties()
    val propsFile = rootProject.file("keystore.properties")
    if (propsFile.isFile) propsFile.inputStream().use { props.load(it) }
    fun value(env: String, prop: String): String? =
        System.getenv(env)?.takeIf { it.isNotBlank() } ?: props.getProperty(prop)?.takeIf { it.isNotBlank() }
    val path = value("NUTRIAI_KEYSTORE_PATH", "storeFile") ?: return@run null
    ReleaseKey(
        storePath = rootProject.file(path).absolutePath,
        storePassword = value("NUTRIAI_KEYSTORE_PASSWORD", "storePassword")
            ?: error("Falta la contraseña del keystore (NUTRIAI_KEYSTORE_PASSWORD / storePassword)"),
        keyAlias = value("NUTRIAI_KEY_ALIAS", "keyAlias")
            ?: error("Falta el alias de la clave (NUTRIAI_KEY_ALIAS / keyAlias)"),
        keyPassword = value("NUTRIAI_KEY_PASSWORD", "keyPassword")
            ?: error("Falta la contraseña de la clave (NUTRIAI_KEY_PASSWORD / keyPassword)"),
    )
}

// Google Play exige un versionCode mayor en cada subida. Se puede pasar con
// -Pnutriai.versionCode=2 -Pnutriai.versionName=1.0.1 (lo hace el workflow de Google Play).
val releaseVersionCode: Int = (project.findProperty("nutriai.versionCode") as String?)?.toInt() ?: 1
val releaseVersionName: String = (project.findProperty("nutriai.versionName") as String?) ?: "1.0.0"

android {
    namespace = "com.nutriai"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nutriai"
        minSdk = 26
        targetSdk = 35
        versionCode = releaseVersionCode
        versionName = releaseVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "AI_BACKEND_URL", "\"$aiBackendUrl\"")
    }

    signingConfigs {
        create("release") {
            if (releaseKey != null) {
                storeFile = file(releaseKey.storePath)
                storePassword = releaseKey.storePassword
                keyAlias = releaseKey.keyAlias
                keyPassword = releaseKey.keyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Sin clave propia se firma con la clave de depuración: sirve para probar, no para publicar.
            // El paquete para Google Play (bundleRelease) exige la clave propia: ver más abajo.
            signingConfig = if (releaseKey != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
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
        unitTests.isIncludeAndroidResources = true
    }

    sourceSets {
        // Esquemas de Room exportados, usados por las pruebas de migración (Robolectric lee los
        // assets de la variante debug). No se incluyen en el APK de release.
        getByName("debug").assets.srcDir("$projectDir/schemas")
    }
}

// Nunca generar un paquete para Google Play firmado con la clave de depuración.
gradle.taskGraph.whenReady {
    val wantsPlayBundle = allTasks.any { it.project == project && it.name == "bundleRelease" }
    if (wantsPlayBundle && releaseKey == null) {
        throw GradleException(
            "bundleRelease necesita la clave de subida de Google Play. Configura keystore.properties " +
                "o las variables NUTRIAI_KEYSTORE_*. Ver PUBLICAR_GOOGLE_PLAY.md.",
        )
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":domain"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.haze)
    implementation(libs.androidx.work.runtime)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)

    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)

    implementation(libs.androidx.exifinterface)
    implementation(libs.okhttp)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
}

// El esquema de Room se genera al compilar (KSP) y las pruebas de migración lo leen como asset:
// los assets de prueba deben prepararse después de generarlo.
tasks.configureEach {
    if (name == "mergeDebugAssets" || (name.contains("DebugUnitTest") && (name.contains("Assets") || name.contains("Config")))) {
        dependsOn("kspDebugKotlin")
    }
}
