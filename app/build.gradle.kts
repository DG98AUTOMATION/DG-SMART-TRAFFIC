plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val vietmapServiceKey = providers.gradleProperty("VIETMAP_SERVICE_API_KEY")
    .orElse(providers.environmentVariable("VIETMAP_SERVICE_API_KEY"))
    .getOrElse("YOUR_VIETMAP_SERVICE_API_KEY")

val vietmapTileKey = providers.gradleProperty("VIETMAP_TILE_API_KEY")
    .orElse(providers.environmentVariable("VIETMAP_TILE_API_KEY"))
    .getOrElse("YOUR_VIETMAP_TILE_API_KEY")

android {
    namespace = "com.dgautomation.smarttraffic"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dgautomation.smarttraffic"
        minSdk = 24
        targetSdk = 35
        versionCode = 20
        versionName = "0.20.0"
        buildConfigField("String", "VIETMAP_TILE_API_KEY", "\"$vietmapTileKey\"")
        buildConfigField("String", "VIETMAP_SERVICE_API_KEY", "\"$vietmapServiceKey\"")
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.gms:play-services-location:21.3.0")

    // Official VIETMAP Android Maps SDK
    implementation("com.github.vietmap-company:maps-sdk-android:2.1.0")
    implementation("com.github.vietmap-company:maps-sdk-plugin-localization-android:2.0.0")
    implementation("com.github.vietmap-company:vietmap-services-geojson-android:1.0.0")
    implementation("com.github.vietmap-company:vietmap-services-turf-android:1.0.2")
    implementation("com.squareup.okhttp3:okhttp:4.9.3")
    implementation("com.google.code.gson:gson:2.10.1")
}
