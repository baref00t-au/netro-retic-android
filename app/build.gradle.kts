import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

val localPropsText = providers
  .fileContents(rootProject.layout.projectDirectory.file("local.properties"))
  .asText
  .orNull
val localProps = Properties().apply {
  if (!localPropsText.isNullOrBlank()) {
    load(localPropsText.reader())
  }
}

fun secretProp(envName: String, propName: String, default: String = ""): String =
  (System.getenv(envName) ?: localProps.getProperty(propName) ?: default).trim()

val defaultNetroKey = secretProp("NETRO_DEFAULT_KEY", "netro.defaultKey").replace("\"", "\\\"")
val defaultNetroApiVersion = secretProp("NETRO_DEFAULT_API_VERSION", "netro.defaultApiVersion", "V1").replace("\"", "\\\"")

val signingStoreFilePath = secretProp("SIGNING_STORE_FILE", "signing.storeFile")
val signingStorePassword = secretProp("SIGNING_STORE_PASSWORD", "signing.storePassword")
val signingKeyAlias = secretProp("SIGNING_KEY_ALIAS", "signing.keyAlias")
val signingKeyPassword = secretProp("SIGNING_KEY_PASSWORD", "signing.keyPassword")
val hasReleaseSigning = signingStoreFilePath.isNotEmpty() &&
  signingStorePassword.isNotEmpty() &&
  signingKeyAlias.isNotEmpty() &&
  signingKeyPassword.isNotEmpty()

android {
  namespace = "com.netroretic.app"
  compileSdk = 36
  defaultConfig {
    applicationId = "com.netroretic.app"
    minSdk = 26
    targetSdk = 36
    versionCode = 6
    versionName = "1.2.2"

    buildConfigField("String", "DEFAULT_NETRO_KEY", "\"$defaultNetroKey\"")
    buildConfigField("String", "DEFAULT_NETRO_API_VERSION", "\"$defaultNetroApiVersion\"")
    buildConfigField("String", "GITHUB_REPO", "\"baref00t-au/netro-retic-android\"")
  }

  signingConfigs {
    if (hasReleaseSigning) {
      create("release") {
        storeFile = file(signingStoreFilePath)
        storePassword = signingStorePassword
        keyAlias = signingKeyAlias
        keyPassword = signingKeyPassword
        enableV2Signing = true
        enableV3Signing = true
      }
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      if (hasReleaseSigning) {
        signingConfig = signingConfigs.getByName("release")
      }
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    aidl = false
    buildConfig = true
    shaders = false
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  compilerOptions {
    jvmTarget.set(JvmTarget.JVM_17)
  }
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.datastore.preferences)

  // Networking & Serialization
  implementation(libs.okhttp)
  implementation(libs.kotlinx.serialization.json)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material.icons.extended)
  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)
  // Instrumented tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  // Local tests: jUnit, coroutines, MockWebServer
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.okhttp.mockwebserver)

  // Instrumented tests: jUnit rules and runners
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)
}
