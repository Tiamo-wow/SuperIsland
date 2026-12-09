import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.jvm.tasks.Jar

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val compileFaceApiStubs = tasks.register<JavaCompile>("compileFaceApiStubs") {
    source = project.fileTree(rootProject.file("compile-stubs")) {
        include("android/hardware/face/FaceManager.java")
    }
    classpath = project.files()
    destinationDirectory.set(layout.buildDirectory.dir("generated/face-api-stubs/classes"))
    options.release.set(17)
}

val faceApiStubsJar = tasks.register<Jar>("faceApiStubsJar") {
    dependsOn(compileFaceApiStubs)
    archiveFileName.set("face-api-stubs.jar")
    destinationDirectory.set(layout.buildDirectory.dir("generated/face-api-stubs"))
    from(compileFaceApiStubs.map { it.destinationDirectory })
}

android {
    namespace = "com.leon.superisland"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.leon.superisland"
        // 现代 LSPosed 服务库要求 Android 8.0（API 26），HyperOS 4 高于此版本。
        minSdk = 26
        targetSdk = 35
        versionCode = 12
        versionName = "0.7.0"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.4")
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:0.9.4")
    implementation("top.yukonga.miuix.kmp:miuix-icons-android:0.9.4")

    // LSPosed 只在运行时提供 API，模块 APK 不应把 API 打进自身。
    compileOnly("io.github.libxposed:api:102.0.0")
    // 提供现代 LSPosed 的 XposedService，使目标进程可以读取远程开关。
    implementation("io.github.libxposed:service:102.0.0")
    // FaceManager 是系统隐藏框架类，只用编译桩，不打进模块 APK。
    compileOnly(files(faceApiStubsJar))
}
