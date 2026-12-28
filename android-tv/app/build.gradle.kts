import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val tmdbKey: String = localProps.getProperty("TMDB_API_KEY") ?: ""

android {
    namespace = "com.koreplay.tv"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.koreplay.tv"
        minSdk = 21
        targetSdk = 34
        versionCode = 1
        versionName = "0.0.1"
        buildConfigField("String", "TMDB_API_KEY", "\"$tmdbKey\"")
        // 纯 Kotlin/Java 实现，无 64 位独占 native 库，兼容 32 位 armeabi-v7a Android TV
        ndk {
            abiFilters += listOf("armeabi-v7a")
        }
    }

    // 发布签名信息只从 gitignored 的 local.properties 读取，不进仓库
    signingConfigs {
        if (localProps.getProperty("SIGNING_STORE_FILE") != null) {
            create("releaseSigning") {
                storeFile = rootProject.file(localProps.getProperty("SIGNING_STORE_FILE"))
                storePassword = localProps.getProperty("SIGNING_STORE_PASSWORD")
                keyAlias = localProps.getProperty("SIGNING_KEY_ALIAS")
                keyPassword = localProps.getProperty("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            if (localProps.getProperty("SIGNING_STORE_FILE") != null) {
                signingConfig = signingConfigs.getByName("releaseSigning")
            }
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        buildConfig = true
    }
    lint {
        abortOnError = false
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("io.coil-kt:coil:2.6.0")
}
