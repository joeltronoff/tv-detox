// Plugins are put on one shared classpath here so the Kotlin and Android plugins can see each other.
// The Android plugin is only needed (and only resolvable) where an Android SDK exists, i.e. CI.
buildscript {
    repositories {
        maven(url = "https://repo1.maven.org/maven2")
        google()
    }
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.0.21")
        classpath("org.jetbrains.kotlin:compose-compiler-gradle-plugin:2.0.21")
        if (System.getenv("ANDROID_HOME") != null || System.getenv("ANDROID_SDK_ROOT") != null || file("local.properties").exists()) {
            classpath("com.android.tools.build:gradle:8.7.3")
        }
    }
}
