// Copyright © 2026 Moustafa Mohamed Galal · Disha Labs
// This project By Gogo & Disha ®
plugins {
    id("com.android.application") version "8.9.2"
    id("org.jetbrains.kotlin.android") version "2.1.20"
}
// Robolectric 4.14.1 uses these instrumented SDKs for API 33 tests and API 35 resources.
// Resolve separately so Gradle does not select just the newer version.
val sdk33 = configurations.create("robolectricSdk33")
val sdk35 = configurations.create("robolectricSdk35")
val robolectricJarDir = layout.buildDirectory.dir("robolectric-sdks")
val prepareTestSdks by tasks.registering(Sync::class) {
    from(sdk33, sdk35)
    into(robolectricJarDir)
}
android {
    namespace = "com.disha.screentranslator"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.disha.screentranslator"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        ndk { abiFilters += "arm64-v8a" }
        resourceConfigurations += listOf("en", "ar")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions.unitTests.isIncludeAndroidResources = true
    testOptions.unitTests.all {
        it.dependsOn(prepareTestSdks)
        it.systemProperty("robolectric.dependency.dir", robolectricJarDir.get().asFile.absolutePath)
    }
    packaging { jniLibs.useLegacyPackaging = true }
    lint { htmlReport = true; xmlReport = true }
}
dependencies {
    add(sdk33.name, "org.robolectric:android-all-instrumented:13-robolectric-9030017-i7@jar")
    add(sdk35.name, "org.robolectric:android-all-instrumented:15-robolectric-12650502-i7@jar")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.mlkit:language-id:17.0.6")
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("org.json:json:20240303")
}
