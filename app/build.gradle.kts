import java.util.Properties
import java.net.URI

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Owner credentials stay in an ignored local file (or an external file selected
// with RUMMYSCORE_KEYSTORE_PROPERTIES). Never fall back to the debug key.
val ownerSigningFile = System.getenv("RUMMYSCORE_KEYSTORE_PROPERTIES")
    ?.takeIf { it.isNotBlank() }?.let { rootProject.file(it) }
    ?: rootProject.file("keystore.properties")
val ownerSigning = Properties().apply {
    if (ownerSigningFile.isFile) ownerSigningFile.inputStream().use { load(it) }
}
val hasOwnerSigning = ownerSigningFile.isFile
fun signingValue(name: String): String = ownerSigning.getProperty(name)
    ?.takeIf { it.isNotBlank() }
    ?: error("Missing $name in the local signing properties file.")
if (providers.gradleProperty("requireReleaseSigning").orNull == "true") {
    check(hasOwnerSigning) { "Owner signing is required. Configure keystore.properties or RUMMYSCORE_KEYSTORE_PROPERTIES first." }
}
android {
    namespace = "com.rummyscore.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.rummyscore.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 13
        versionName = "1.3.0-preview.6"
        val onlineServer = providers.gradleProperty("rummyServerUrl").orElse("").get()
        require(onlineServer.isEmpty() || URI(onlineServer).let { it.scheme == "https" && it.host != null && it.userInfo == null && it.query == null && it.fragment == null && it.path in listOf("", "/") }) { "rummyServerUrl must be a trusted HTTPS server origin" }
        buildConfigField("String", "ONLINE_SERVER_URL", "\"${onlineServer.replace("\\", "\\\\").replace("\"", "\\\"")}\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    if (hasOwnerSigning) {
        signingConfigs.create("ownerRelease") {
            storeFile = rootProject.file(signingValue("storeFile"))
            check(storeFile!!.isFile) { "The configured owner keystore does not exist." }
            storePassword = signingValue("storePassword")
            keyAlias = signingValue("keyAlias")
            keyPassword = signingValue("keyPassword")
        }
    }
    buildTypes {
        getByName("release") {
            if (hasOwnerSigning) signingConfig = signingConfigs.getByName("ownerRelease")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
        create("benchmark") {
            initWith(getByName("release"))
            applicationIdSuffix = ".benchmark"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
            isDebuggable = false
            // Functional tests share runtime classes with the target APK.
            // Keep their names intact across the instrumentation boundary.
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }
    testBuildType = "benchmark"
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(project(":domain"))
    implementation(project(":data"))
    implementation(libs.room.runtime)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.preview)
    implementation(libs.compose.material)
    implementation(libs.compose.icons)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.navigation.compose)
    debugImplementation(libs.compose.tooling)
    add("benchmarkImplementation", "androidx.tracing:tracing:1.1.0")
    testImplementation(libs.junit)
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    // AndroidX Test references these annotations when R8 shrinks the test APK.
    androidTestImplementation("com.google.errorprone:error_prone_annotations:2.18.0")
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}
