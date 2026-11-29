pluginManagement {
    repositories {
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
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "FolioPdfStudio"

include(":app")
include(":core:designsystem")
include(":core:data")
include(":core:pdf-engine")
include(":feature:reader")
include(":feature:editor")
include(":feature:organizer")
include(":feature:scanner")
include(":feature:ai")
