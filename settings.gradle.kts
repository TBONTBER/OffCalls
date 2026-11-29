// Gradle settings: where to resolve plugins and dependencies from, and which modules exist.
pluginManagement {
    repositories {
        // Google's Maven, but only for the AGP / AndroidX / Google groups — the content
        // filter keeps Gradle from probing it for unrelated artifacts (faster resolution).
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // FAIL_ON_PROJECT_REPOS: forbid per-module repository blocks; every dependency must
    // resolve through the two repos declared here, so the source of any artifact is unambiguous.
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "OffCalls"
include(":app") // single-module project: the Android app. No library modules in V1.
