// Resolve through the AET Reposilite mirror first so builds and CI avoid HTTP 429 rate limits from Maven Central
// and the Gradle Plugin Portal. The upstream repositories stay as a fallback for artifacts the mirror lacks.
pluginManagement {
    repositories {
        maven("https://reposilite.aet.cit.tum.de/releases") { name = "aetReposilite" }
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        maven("https://reposilite.aet.cit.tum.de/releases") { name = "aetReposilite" }
        mavenCentral()
    }
}

rootProject.name = "lanyard-server"
