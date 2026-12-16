plugins {
    id("com.android.application") version "9.1.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.10"
    id("com.google.gms.google-services") version "4.4.4"
}

android {
    buildFeatures { buildConfig = true }
    namespace = "in.saarthi.driver"
    compileSdk = 36
    defaultConfig {
        applicationId = "in.saarthi.driver"
        minSdk = 26
        targetSdk = 36
        versionCode = 15
        versionName = "0.8.7"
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
    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("org.maplibre.gl:android-sdk-vulkan-opengl:13.5.5")
    implementation("com.google.firebase:firebase-auth:24.0.1")
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.2.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    implementation("androidx.activity:activity-compose:1.12.3")
    implementation("androidx.compose.material3:material3:1.4.0")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    testImplementation("junit:junit:4.13.2")
}
