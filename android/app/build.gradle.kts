import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.askai.mam"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.askai.mam"
        minSdk = 28          // Android 9+ (App Hive yêu cầu). Chế độ chính xác (Trợ năng) cần Android 11+
        targetSdk = 36
        // Thư viện AI tách nền chỉ cần cho các loại chip điện thoại phổ biến (x86_64 để chạy máy ảo).
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        versionCode = 44
        versionName = "2.3.1"
        // Public support email for Feedback / Report (leave empty to use the Play Store page instead)
        buildConfigField("String", "FEEDBACK_EMAIL", "\"\"")
    }

    // Khoá ký app (upload key) cho Google Play: đọc từ keystore.properties (KHÔNG chia sẻ file này).
    val ksProps = Properties().apply {
        val f = rootProject.file("keystore.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    signingConfigs {
        if (ksProps.getProperty("storeFile") != null) create("upload") {
            storeFile = rootProject.file(ksProps.getProperty("storeFile"))
            storePassword = ksProps.getProperty("storePassword")
            keyAlias = ksProps.getProperty("keyAlias")
            keyPassword = ksProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            // R8: rút gọn + làm rối mã (Google Play yêu cầu, app nhẹ hơn). Luật giữ lớp ở proguard-rules.pro.
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Ký theo từng bản (xem productFlavors).
        }
    }

    // play: bản đưa lên Google Play (không khai báo Trợ năng – Google duyệt rất gắt).
    // full: bản tự cài (APK), có thêm "Chế độ chính xác" dùng Trợ năng.
    flavorDimensions += "store"
    productFlavors {
        create("play") {
            dimension = "store"; buildConfigField("boolean", "HAS_EXACT", "false")
            // Bản CH Play: không có ô nhập Claude API key (chỉ bản tự cài để anh test mới có).
            buildConfigField("boolean", "HAS_API", "false")
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
        }
        create("full") {
            dimension = "store"; buildConfigField("boolean", "HAS_EXACT", "true")
            buildConfigField("boolean", "HAS_API", "true")
            // Giữ khoá cũ để máy đã cài bản trước cập nhật thẳng được.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging {
        resources.excludes += setOf(
            "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*",
            "META-INF/*.kotlin_module", "META-INF/versions/**", "META-INF/native-image/**"
        )
        // Nén code (dex) trong APK để file tải về nhẹ hơn nhiều.
        dex { useLegacyPackaging = true }
        jniLibs { useLegacyPackaging = true }
    }
    // Mô hình AI đọc thẳng từ APK, không được nén.
    androidResources { noCompress += "tflite" }
}

dependencies {
    // Claude API: chỉ bản tự cài (full) dùng.
    "fullImplementation"("com.anthropic:anthropic-java:3.17.0")
    implementation("androidx.core:core:1.17.0")
    // Thư viện cũ kéo theo fragment 1.1.0 (Google báo lỗi thời): ép lên bản mới.
    implementation("androidx.fragment:fragment:1.8.9")
    // Google Play Billing: bán gói nhân vật.
    implementation("com.android.billingclient:billing-ktx:8.0.0")
    // Đọc chữ trong ảnh ngay trên máy (chế độ "Chỉ gửi chữ"). Cùng một API:
    // bản CH Play dùng mô hình của Google Play Services (app nhẹ, máy tự tải mô hình),
    // bản APK tự cài gói sẵn mô hình (chạy cả máy không có Play Services).
    "playImplementation"("com.google.android.gms:play-services-mlkit-text-recognition:19.0.2")
    "fullImplementation"("com.google.mlkit:text-recognition:16.0.1")
    // Mô hình DeepLab v3 (tách mèo/chó/người khỏi nền), chạy ngay trên máy, không cần mạng.
    implementation("org.tensorflow:tensorflow-lite:2.16.1")
    // Bản CH Play: báo và tải bản mới ngay trong app (In-app updates).
    "playImplementation"("com.google.android.play:app-update:2.1.0")
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}
