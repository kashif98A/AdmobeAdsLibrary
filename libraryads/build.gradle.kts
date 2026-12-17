plugins {
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.jetbrainsKotlinAndroid)
    id("maven-publish")
}

android {
    namespace = "com.lib.admoblib"
    compileSdk = 36

    defaultConfig {
        // play-services-ads 24.x requires minSdk 23.
        minSdk = 23

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    viewBinding {
        enable = true
    }
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.review.ktx)
    implementation(libs.androidx.navigation.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    // `api`: GMA types (AdError, AdView, MobileAds, ...) are part of this library's public API
    // (e.g. AdsCallBack.onFailedToLoad), so apps must see them without adding GMA themselves.
    api(libs.play.services.ads)
    implementation (libs.shimmer)
    implementation (libs.androidx.multidex)
    implementation ("com.github.ybq:Android-SpinKit:1.4.0")
    implementation(libs.user.messaging.platform)
    implementation(libs.app.update)
}

// JitPack coordinate: com.github.kashif98A.AdmobeAdsLibrary:libraryads:<tag>
publishing {
    publications {
        register<MavenPublication>("release") {
            groupId = "com.github.kashif98A.AdmobeAdsLibrary"
            artifactId = "libraryads"
            // JitPack builds a git tag and passes it in VERSION; local builds use
            // libVersion from gradle.properties (e.g. ./gradlew publishToMavenLocal).
            version = System.getenv("VERSION")
                ?: project.findProperty("libVersion") as String?
                ?: "local-SNAPSHOT"

            afterEvaluate {
                from(components["release"])
            }
        }
    }
}

