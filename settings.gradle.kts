pluginManagement {
    repositories {
        google()
        // A mirror of Maven Central that is not the rate-limited origin. CI lost two runs to
        // "HTTP 429 Too Many Requests" from repo.maven.apache.org itself (slf4j-api, jdom2,
        // javawriter, jsr305), which is an upstream outage rather than a defect here: a mirror
        // turns that into a real result instead of a red build. mavenCentral() stays as the
        // fallback for anything the mirror has not picked up.
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
    }
}

rootProject.name = "SKPlayer"
include(":app")
// 4.2 playback prototype: a separate module so app/ stays untouched.
include(":playerdemo")
