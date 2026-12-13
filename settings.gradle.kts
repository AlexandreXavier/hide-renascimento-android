pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        // Google's mirror of Maven Central, tried first: Maven Central answers the shared CI
        // runners with 429 Too Many Requests, and Gradle stops at an error instead of moving
        // on. A module the mirror lacks (404) still comes from Maven Central.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}

rootProject.name = "hide"

// The app (uk.hideapp.hide) and the facade of the engine, with the engine's native library.
include(":app", ":hidecore")
