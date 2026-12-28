import java.util.Properties

plugins {
    id("com.android.application")
    id("com.chaquo.python")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val tmdbKey: String = localProps.getProperty("TMDB_API_KEY") ?: ""
// Chaquopy 15 的 pip 需要 Python 3.12 或更早版本；构建机可用 BUILD_PYTHON / TVBOX_BUILD_PYTHON 指定。
val buildPythonCommand: String =
    localProps.getProperty("BUILD_PYTHON")
        ?: System.getenv("TVBOX_BUILD_PYTHON")
        ?: "python3"

android {
    namespace = "com.timetv"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.timetv"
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
        compose = true
    }
    lint {
        abortOnError = false
    }
}

// 三套脚本引擎随 APK 一起打包：Dex/JAR（猫源）、QuickJS（JS 源）与 CPython（py 源）。
// 不依赖设备上预装运行时，也不需要在设置页额外下载模块。
chaquopy {
    defaultConfig {
        // 3.8 是 Chaquopy 15 在 API 21 / armeabi-v7a 上仍可配套 lxml 的最高版本；
        // 这样既能保留 Android 5/6 兼容，也能运行大量依赖 self.html(...).xpath 的旧 TVBox py 源。
        version = "3.8"
        // 关闭本地源码的 .pyc 预编译，构建机使用 Python 3.8~3.12 即可；运行时固定为 3.8。
        buildPython(buildPythonCommand)
        pyc {
            src = false
        }
        pip {
            // 纯 Python 依赖与提供 armeabi-v7a/API 21 wheel 的常用加解密库。
            install("requests==2.32.3")
            // 固定兼容 Python 3.8~3.10 的依赖版本，避免构建机 pip 解析到更高版本要求。
            install("urllib3==2.2.3")
            install("idna==3.10")
            install("charset-normalizer==3.4.1")
            install("certifi==2024.8.30")
            install("beautifulsoup4==4.12.3")
            install("soupsieve==2.6")
            install("lxml==4.6.3")
            install("jsonpath-ng==1.6.1")
            install("pycryptodome==3.9.4")
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.tv:tv-material:1.0.1")
    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("io.coil-kt:coil-svg:2.6.0")
    // CatVod / 猫影视 spider 宿主常用依赖：部分 JAR 不在包内自带 Gson / OkHttp / JSoup / NanoHTTPD，
    // 而是直接从宿主 ClassLoader 取用；这些库必须随 APK 一起提供。
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jsoup:jsoup:1.17.2")
    implementation("org.nanohttpd:nanohttpd:2.3.1")
    // Media3 播放器：支持 HLS / RTSP 与源返回的 Referer / Cookie / User-Agent 请求头。
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
    implementation("androidx.media3:media3-exoplayer-rtsp:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
    // QuickJS 使用纯 Java 绑定与 NDK 预编译 32 位 so，不引入 Kotlin 版本冲突。
    implementation("io.github.taoweiji.quickjs:quickjs-android:1.4.6")

    testImplementation("junit:junit:4.13.2")
    // JVM 单测中用真实 org.json 验证 playerContent 解析，而不是 Android 的空桩实现。
    testImplementation("org.json:json:20240303")
}
