pluginManagement {
    repositories {
        maven(url = "https://repo1.maven.org/maven2")
        gradlePluginPortal()
        google()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven(url = "https://repo1.maven.org/maven2")
        google()
    }
}
rootProject.name = "cricket-widget"
include(":core")
// The Android app needs the Android SDK. Locally without one, only :core (pure Kotlin) is built and tested.
if (System.getenv("ANDROID_HOME") != null || System.getenv("ANDROID_SDK_ROOT") != null || file("local.properties").exists()) {
    include(":app")
}
