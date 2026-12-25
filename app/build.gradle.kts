import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.slamj.stadig"
    compileSdk = 35
    buildToolsVersion = "35.0.0"
    defaultConfig {
        applicationId = "com.slamj.stadig"
        minSdk = 33
        targetSdk = 35
        // Every commit gets a higher version, so new APKs install over old ones.
        versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
        versionName = "1.0.$versionCode"
        // Tests point the updates at a pretend GitHub. Only then is a connection without encryption allowed.
        val api = System.getenv("UPDATE_API") ?: "https://api.github.com"
        buildConfigField("String", "UPDATE_API", "\"$api\"")
        manifestPlaceholders["cleartext"] = api.startsWith("http://").toString()
    }
    // The key stays out of git. tools/build-apk.sh creates it.
    val key = rootProject.file("stadig.keystore")
    if (key.exists()) signingConfigs.create("release") {
        val pass = Properties().apply { rootProject.file("keystore.properties").inputStream().use { load(it) } }.getProperty("password")
        storeFile = key; storePassword = pass; keyAlias = "stadig"; keyPassword = pass
    }
    buildTypes.getByName("release") {
        signingConfig = signingConfigs.findByName("release")
        isMinifyEnabled = true; isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}
