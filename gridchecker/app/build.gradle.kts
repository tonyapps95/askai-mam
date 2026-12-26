plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.askai.gridchecker"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.askai.gridchecker"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "1.2"
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            // Bản tự cài, ký khoá debug của máy build. Lên CH Play thì cần khoá riêng.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all { it.maxHeapSize = "2g" }
    }
}

dependencies {
    implementation("androidx.core:core:1.15.0")
    // ARCore: đo khoảng cách thật bằng camera + cảm biến chuyển động.
    implementation("com.google.ar:core:1.58.0")
    // Đo không cần ARCore: camera xem trước + cảm biến xoay.
    val camerax = "1.4.2"
    implementation("androidx.activity:activity:1.10.1")
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    // Chạy giao diện thật trên JVM, không cần máy ảo.
    testImplementation("org.robolectric:robolectric:4.16")
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}
