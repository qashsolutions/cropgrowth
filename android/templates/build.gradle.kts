plugins { alias(libs.plugins.kotlin.jvm) }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
dependencies {
    implementation(libs.serialization.json)
    testImplementation(libs.kotlin.test)
}
// One source of truth: the field list and crop templates come from /spec.
tasks.processResources {
    from(rootProject.file("../spec")) { include("fields.csv", "help.csv", "crop_templates.json"); into("spec") }
}
