pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // (26 December 2026) On GitHub's machines first Google's public mirror of Maven Central, which the tests already take their
        // Android jars from: with many runs at once Maven Central itself answered "too many requests", and a run failed for it.
        if (System.getenv("GITHUB_ACTIONS") == "true") maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}

rootProject.name = "NoorIslamicSmartwatch"
include(":app")
include(":wear")
include(":core:prayer")
include(":alerts")
include(":shared")
include(":face")
// Testing only: a widget host app that shows the phone app's widgets as a launcher does (tools/devicetest/widgets.sh).
include(":widgethost")
project(":widgethost").projectDir = file("tools/widgethost")
