plugins {
    alias(libs.plugins.android.application)
    id("com.google.gms.google-services")
//    id("com.google.firebase.crashlytics")
    alias(libs.plugins.jetbrains.kotlin.android)
}

android {
    namespace = "com.hpp.accountantpro"
    compileSdk = 36 // يدعم أحدث أندرويد (14/15)

    defaultConfig {
        applicationId = "com.hpp.accountantpro"
        minSdk = 24 // Android 7.0 (Nougat) كما طلبت
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // إعدادات Room
        javaCompileOptions {
            annotationProcessorOptions {
                arguments += mapOf("room.schemaLocation" to "$projectDir/schemas")
            }
        }
    }

    signingConfigs {
        create("release") {
            // استخدام المسار الكامل للمفتاح كما هو موجود في جهازك
            storeFile = file("D:\\Android\\key3.jks")
            storePassword = "123456"
            keyAlias = "key0"
            keyPassword = "123456"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // 2. ربط التوقيع بنسخة الـ Release
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        viewBinding = true
    }
    kotlinOptions {
        jvmTarget = "11"
    }
}

dependencies {
    // الأساسيات
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.13.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.1")

    // Architecture Components (ViewModel, LiveData)
    implementation("androidx.lifecycle:lifecycle-viewmodel:2.7.0")
    implementation("androidx.lifecycle:lifecycle-livedata:2.7.0")
    implementation(libs.activity)

    // Room Database
    val roomVersion = "2.8.4"
    implementation("androidx.room:room-runtime:$roomVersion")
    annotationProcessor("androidx.room:room-compiler:$roomVersion")

    // Google Services & Firebase
    implementation(platform("com.google.firebase:firebase-bom:33.14.0"))
    implementation("com.google.firebase:firebase-database")
    implementation("com.google.firebase:firebase-messaging") // للإشعارات
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0") // الباركود

    // Charts & UI
    implementation("com.github.PhilJay:MPAndroidChart:v3.1.0")

    // Utilities
    implementation("com.google.code.gson:gson:2.10.1") // JSON
    implementation("androidx.work:work-runtime:2.11.0") // للمزامنة في الخلفية

    // Testing
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    // Glide (لتحميل وعرض الصور)
    implementation("com.github.bumptech.glide:glide:4.16.0")
    annotationProcessor("com.github.bumptech.glide:compiler:4.16.0")

}