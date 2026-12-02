plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

// Build rule 5: a feature module depends on core and templates only.
// Any feature -> feature (or feature -> app) dependency fails the build.
gradle.projectsEvaluated {
    allprojects.filter { it.path.startsWith(":feature:") }.forEach { feature ->
        feature.configurations.forEach { config ->
            config.dependencies.withType<ProjectDependency>().forEach { dep ->
                val ok = dep.path.startsWith(":core:") || dep.path == ":templates" || dep.path == feature.path   // its own tests
                if (!ok) throw GradleException(
                    "${feature.path} must not depend on ${dep.path}. Features use core and templates only."
                )
            }
        }
    }
}
