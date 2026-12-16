plugins {
    id("com.android.application") version "9.5.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
    id("com.google.gms.google-services") version "4.6.0"
}

android {
    buildFeatures { buildConfig = true }
    namespace = "in.saarthi.driver"
    compileSdk = 37
    defaultConfig {
        applicationId = "in.saarthi.driver"
        minSdk = 26
        targetSdk = 37
        versionCode = 16
        versionName = "0.8.8"
        buildConfigField("boolean", "TEST_PHONE", "false")
    }
    buildTypes {
        val optimized = getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
        create("internal") {
            initWith(optimized)
            matchingFallbacks += "release"
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("boolean", "TEST_PHONE", "true")
            providers.gradleProperty("internalAbi").orNull?.let { abi ->
                require(abi in setOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64"))
                ndk.abiFilters.add(abi)
            }
        }
    }
}
androidComponents {
    onVariants(selector().withBuildType("internal")) { variant ->
        variant.packaging.jniLibs.useLegacyPackaging.set(true)
    }
}

dependencies {
    implementation("com.google.android.gms:play-services-location:21.4.0")
    implementation("org.maplibre.gl:android-sdk-vulkan-opengl:13.8.0")
    implementation("com.google.firebase:firebase-auth:25.0.0")
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.2.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.11.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    testImplementation("junit:junit:4.13.2")
}
