buildscript {
    // The browser engine is built with this Kotlin, so the app must be too.
    dependencies { classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21") }
}
plugins {
    id("com.android.application") version "9.5.3" apply false
}
