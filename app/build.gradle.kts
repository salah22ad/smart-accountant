plugins {
    alias(libs.plugins.android.application)
    id("com.google.gms.google-services")
    id("com.google.firebase.crashlytics")
}

android {
    signingConfigs {
        getByName("debug") {
            storeFile = file("F:\\Android\\key3.jks")
            storePassword = "123456"
            keyAlias = "key0"
            keyPassword = "123456"
        }
        create("release") {
            storeFile = file("F:\\Android\\key3.jks")
            storePassword = "123456"
            keyAlias = "key0"
            keyPassword = "123456"
        }
    }

    namespace = "com.hpp.accountantpro"
    compileSdk = 36 // يدعم أحدث أندرويد (14/15)

    defaultConfig {
        applicationId = "com.hpp.safi.accounting"
        minSdk = 26 
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        javaCompileOptions {
            annotationProcessorOptions {
                arguments += mapOf("room.schemaLocation" to "$projectDir/schemas")
            }
        }
    }

    // P2-7: إتاحة مخططات Room كأصول لاختبارات الترقية
    sourceSets.getByName("androidTest") {
        assets.srcDir("$projectDir/schemas")
    }

  buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            isJniDebuggable = false
            isProfileable = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // P2-3: تجاهل قواعد AAR الاستهلاكية من firebase-auth (مثل تطبيق الدفتر)
            @Suppress("UnstableApiUsage")
            optimization {
                keepRules {
                    ignoreFrom("com.google.firebase:firebase-auth")
                }
            }
            // ✅ سطر واحد فقط للتوقيع — سيتم استبداله بواسطة sed في GitHub Actions
            signingConfig = signingConfigs.getByName("release")
            ndk {
                debugSymbolLevel = "FULL"
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        viewBinding = true
    }
 
}

dependencies {
    // الأساسيات
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("com.google.android.material:material:1.14.0")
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
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    implementation("com.google.firebase:firebase-crashlytics")
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.android.gms:play-services-auth:21.3.0")
    implementation("com.google.android.gms:play-services-location:21.3.0")


    // Charts & UI
    implementation("com.github.PhilJay:MPAndroidChart:v3.1.0")

    // Utilities
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("com.google.zxing:core:3.5.3")
    implementation("androidx.work:work-runtime:2.11.0")
    // Batch 6-v7: ListenableFuture for WorkManager (كانت متعدية عبر firebase-database المحذوف)
    implementation("androidx.concurrent:concurrent-futures:1.2.0")
    // Fix: guava-android provides ListenableFuture on compileClasspath (avoids empty 9999.0 stub conflict)
    implementation("com.google.guava:guava:33.3.1-android")

    // Testing
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation("androidx.room:room-testing:2.8.4")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test:rules:1.7.0")

    // Glide
}