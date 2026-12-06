// Puts the AET Reposilite mirror in front of Maven Central and the Gradle Plugin Portal for builds whose own
// repositories Lanyard does not control, such as the pinned TUM OpenAPI generator in CI. This avoids HTTP 429
// rate limits. Lanyard's server declares the mirror in server/settings.gradle.kts and does not need this script.
val mirror = "https://reposilite.aet.cit.tum.de/releases"

beforeSettings {
    pluginManagement.repositories {
        maven {
            name = "aetReposilite"
            url = uri(mirror)
        }
        gradlePluginPortal()
    }
}

allprojects {
    repositories {
        maven {
            name = "aetReposilite"
            url = uri(mirror)
        }
    }
}
