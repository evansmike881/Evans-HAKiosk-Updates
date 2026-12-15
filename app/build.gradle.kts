import java.util.Properties

plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

// Persistent monotonic counter, also advances for repeated builds of the same checkout.
val counterFile = rootProject.file("version-counter.properties")
val counter = Properties().apply { if (counterFile.exists()) counterFile.inputStream().use { load(it) } }
val nextCode = maxOf((counter.getProperty("versionCode") ?: "0").toInt() + 1,
    ((System.currentTimeMillis() / 1000 - 1735689600L) / 60).toInt())
counter.setProperty("versionCode", nextCode.toString())
counterFile.outputStream().use { counter.store(it, "Do not delete on release build machines") }
val keys = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
android {
    namespace = "com.evans.hakiosk"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.evans.hakiosk"
        minSdk = 28
        targetSdk = 34
        versionCode = nextCode
        versionName = "1.0.$nextCode"
    }
    signingConfigs {
        create("release") {
            if (keys.isNotEmpty()) {
                storeFile = rootProject.file(keys.getProperty("storeFile"))
                storePassword = keys.getProperty("storePassword")
                keyAlias = keys.getProperty("keyAlias")
                keyPassword = keys.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        release { signingConfig = signingConfigs.getByName("release"); isMinifyEnabled = false }
    }
    buildFeatures { buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    lint {
        abortOnError = true
        disable += listOf("PrivateApi", "SoonBlockedPrivateApi", "BlockedPrivateApi", "DiscouragedPrivateApi", "RestrictedApi")
    }
}
tasks.matching { it.name.startsWith("validateSigningRelease") }.configureEach {
    doFirst { require(keys.isNotEmpty()) { "Release requires keystore.properties; see README.md" } }
}
dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.security:security-crypto:1.0.0")
    implementation("androidx.lifecycle:lifecycle-service:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("org.eclipse.paho:org.eclipse.paho.client.mqttv3:1.2.5")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
