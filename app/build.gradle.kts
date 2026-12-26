plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}
android {
    namespace = "com.dns.salarytracker"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.dns.salarytracker"
        minSdk = 26
        targetSdk = 35
    buildToolsVersion = "35.0.0"
        versionCode = 24
        versionName = "1.23"
        buildConfigField("String", "GITHUB_OWNER", "\"mex3314\"")
        buildConfigField("String", "GITHUB_REPO", "\"DnsSalaryTracker\"")
    }
    val ciKeystorePath = System.getenv("CI_KEYSTORE_FILE")
    if (!ciKeystorePath.isNullOrBlank()) {
        signingConfigs.create("ciRelease") {
            storeFile = file(ciKeystorePath)
            storePassword = System.getenv("CI_KEYSTORE_PASSWORD") ?: "android"
            keyAlias = System.getenv("CI_KEY_ALIAS") ?: "androiddebugkey"
            keyPassword = System.getenv("CI_KEY_PASSWORD") ?: "android"
        }
    }
    buildTypes {
        release {
            // Локально и в CI используется один и тот же ключ: обновление ставится поверх без удаления данных.
            signingConfig = if (!ciKeystorePath.isNullOrBlank()) {
                signingConfigs.getByName("ciRelease")
            } else {
                signingConfigs.getByName("debug")
            }
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}
dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("dev.chrisbanes.haze:haze:1.2.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}























