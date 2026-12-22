plugins {
    id("com.android.application")
}

val gecko = "162.0.20261218144139"

android {
    namespace = "com.vishy.formfill"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "com.vishy.formfill"
        minSdk = 28
        targetSdk = 36
        versionCode = 2
        versionName = "0.2"
    }
    // The browser engine is large, so each build carries only one processor type.
    flavorDimensions += "device"
    productFlavors {
        create("phone") { dimension = "device" }
        create("emulator") { dimension = "device" }
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    "phoneImplementation"("org.mozilla.geckoview:geckoview-arm64-v8a:$gecko")
    "emulatorImplementation"("org.mozilla.geckoview:geckoview-x86_64:$gecko")
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
