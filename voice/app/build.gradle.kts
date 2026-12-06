import java.security.SecureRandom

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val ksFile: String? = System.getenv("KEYSTORE_FILE")

// مفتاح التفعيل: يأتي فقط من سرّ GitHub (ACTIVATION_KEY = 64 حرف hex) ولا يُحفظ في المستودع.
// يُخزَّن داخل التطبيق مقسوماً إلى جزأين (XOR) حتى لا يظهر كنص صريح.
val actKey: String = (System.getenv("ACTIVATION_KEY") ?: "").trim().lowercase()
require(actKey.isEmpty() || Regex("^[0-9a-f]{64}$").matches(actKey)) { "ACTIVATION_KEY must be 64 hex chars" }
val actMaskBytes = ByteArray(actKey.length / 2)
SecureRandom().nextBytes(actMaskBytes)
val actMask: String = actMaskBytes.joinToString("") { b -> "%02x".format(b) }
val actXor: String = actKey.chunked(2).zip(actMask.chunked(2))
    .joinToString("") { (a, b) -> "%02x".format(a.toInt(16) xor b.toInt(16)) }

android {
    namespace = "com.zinou.voice"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.zinou.voice"
        minSdk = 28
        // 32 مثل التطبيق الأصلي: يسمح بتشغيل الميكروفون عند إقلاع السيارة
        targetSdk = 32
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1.0.${System.getenv("GITHUB_RUN_NUMBER") ?: "0"}"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        buildConfigField("String", "ACT_A", "\"$actMask\"")
        buildConfigField("String", "ACT_B", "\"$actXor\"")
    }
    buildFeatures { buildConfig = true }

    signingConfigs {
        if (ksFile != null) {
            create("release") {
                storeFile = file(ksFile)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = "zinou"
                keyPassword = System.getenv("KEYSTORE_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (ksFile != null) signingConfigs.getByName("release")
                            else signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint { abortOnError = false; checkReleaseBuilds = false }
    androidResources { noCompress += listOf("mdl", "fst", "int", "ie", "mat", "dubm", "stats", "conf") }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.alphacephei:vosk-android:0.3.47@aar")
    implementation("net.java.dev.jna:jna:5.13.0@aar")
}
