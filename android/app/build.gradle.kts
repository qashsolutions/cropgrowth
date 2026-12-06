import java.util.Properties

plugins { alias(libs.plugins.android.application); alias(libs.plugins.kotlin.android); alias(libs.plugins.kotlin.compose) }

// The server address and publishable key come from local.properties, which is never committed.
val local = Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }
fun secret(name: String): String = (local.getProperty(name) ?: System.getenv(name) ?: "").trim()

android {
    namespace = "app.cropgrowth"
    compileSdk = 36
    defaultConfig {
        applicationId = "app.cropgrowth"      // fixed name: can never change once published
        minSdk = 33                           // Android 13 and newer
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("String", "SUPABASE_URL", "\"${secret("SUPABASE_URL")}\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"${secret("SUPABASE_PUBLISHABLE_KEY")}\"")
    }
    buildFeatures { compose = true; buildConfig = true }
    buildTypes { release { isMinifyEnabled = false } }
    // Screen tests run on the plain Java machine with Robolectric: no phone or emulator needed.
    testOptions { unitTests { isIncludeAndroidResources = true } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":core:ui"))
    implementation(project(":feature:growers"))
    implementation(project(":feature:lots"))
    implementation(project(":feature:visits"))
    implementation(project(":feature:harvest"))
    implementation(project(":feature:lab"))
    implementation(project(":feature:search"))
    implementation(libs.navigation.compose)
    implementation(libs.biometric)
    implementation(libs.core.ktx)
    implementation(libs.work.runtime)

    testImplementation(libs.work.testing)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.mockwebserver)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test)
    debugImplementation(platform(libs.compose.bom))
    debugImplementation(libs.compose.ui.test.manifest)
}
