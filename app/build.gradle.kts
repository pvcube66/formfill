plugins {
    id("com.android.application")
}

android {
    namespace = "com.vishy.formfill"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.vishy.formfill"
        minSdk = 28
        targetSdk = 36
        versionCode = 3
        versionName = "0.3"
    }
    buildTypes {
        // Signed with this computer's own key: for installing directly, not for the Play Store.
        release {
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
