import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    lint {
        // local.properties 是本机未入库的 SDK 路径配置，Windows 盘符属合法内容。
        baseline = file("lint-baseline.xml")
        abortOnError = false
    }
    namespace = "com.zsz.zkit.demo"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "com.zsz.zkit.demo"
        minSdk = 33
        targetSdk = 37
        versionCode = 4
        versionName = "0.4.0"
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            // Demo 发行版沿用 debug 签名，确保已安装 Demo 的用户能直接覆盖升级。
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    // Android 15+ 16 KB 页面设备：APK 中 .so 解压存储并按 16 KB 对齐。
    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

// 由 Rust 核心生成 JNI 动态库，业务规则不复制到 Kotlin。
val cargoRoot = file("../../Core")
val rustTargetDir = file("${cargoRoot}/target")

fun androidTargetFor(abi: String) = when (abi) {
    "arm64-v8a" -> "aarch64-linux-android"
    "x86_64" -> "x86_64-linux-android"
    else -> error("不支持的 ABI: $abi")
}

tasks.register("cargoBuildAndroid", Exec::class) {
    workingDir = cargoRoot
    commandLine("pwsh", "-NoProfile", "-File", file("${cargoRoot}/build-android.ps1").absolutePath)
}
tasks.register("copyJniLibs") {
    dependsOn("cargoBuildAndroid")
    doLast {
        val pairs = mapOf(
            "arm64-v8a" to "aarch64-linux-android",
            "x86_64" to "x86_64-linux-android"
        )
        pairs.forEach { (abi, target) ->
            val src = file("${rustTargetDir}/${target}/release/libzkit_android.so")
            check(src.exists()) { "缺少 Rust 产物：$src，请先执行 cargo build --target $target" }
            val dest = file("src/main/jniLibs/$abi")
            dest.mkdirs()
            src.copyTo(file("$dest/libzkit_android.so"), overwrite = true)
        }
    }
}
tasks.named("preBuild") {
    dependsOn("copyJniLibs")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.core)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.coil.compose)
    // Glasmio：iOS 27 液态玻璃（scaffold 传递 core/glass/ui/icons）。
    implementation(libs.glasmio.scaffold)
    implementation(libs.glasmio.preference)
}


