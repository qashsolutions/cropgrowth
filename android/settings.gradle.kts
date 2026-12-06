pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "cropgrowth"
include(":app", ":templates", ":core:rules", ":core:data", ":core:ui")
include(":feature:growers", ":feature:lots", ":feature:visits", ":feature:harvest", ":feature:lab", ":feature:search")
