package com.leon.superisland.ui.licenses

import com.leon.superisland.R

/** 按实际依赖来源分组的开源组件信息。 */
data class OpenSourceComponent(
    val name: String,
    val version: String,
    val description: String,
    val githubUrl: String,
    val groups: List<String>,
    val logo: Int? = null,
    val monogram: String = name.take(1),
    val licenseName: String = "Apache License 2.0",
    val licenseId: String = "Apache-2.0",
    val licenseAsset: String = "licenses/Apache-2.0.txt",
    val copyrightNotice: String = "$name 的版权归原作者及项目贡献者。",
) {
    companion object {
        val bundled = listOf(
            OpenSourceComponent(
                name = "Miuix",
                version = "0.9.4",
                description = "界面、偏好设置与图标",
                githubUrl = "https://github.com/compose-miuix-ui/miuix",
                groups = listOf("top.yukonga.miuix.kmp"),
            ),
            OpenSourceComponent(
                name = "AndroidX",
                version = "Activity 1.13.0 · Compose 1.12.0",
                description = "页面、生命周期与 Compose 支持",
                githubUrl = "https://github.com/androidx/androidx",
                groups = listOf("androidx."),
                monogram = "AX",
                copyrightNotice = "Copyright Android Open Source Project 及项目贡献者。",
            ),
            OpenSourceComponent(
                name = "Compose Multiplatform",
                version = "1.12.0",
                description = "Miuix 使用的多平台界面支持",
                githubUrl = "https://github.com/JetBrains/compose-multiplatform",
                groups = listOf("org.jetbrains.compose."),
                monogram = "C",
                copyrightNotice = "Copyright JetBrains 及项目贡献者。",
            ),
            OpenSourceComponent(
                name = "libxposed Service",
                version = "102.0.0",
                description = "LSPosed 服务连接",
                githubUrl = "https://github.com/libxposed/service",
                groups = listOf("io.github.libxposed"),
            ),
            OpenSourceComponent(
                name = "Kotlin",
                version = "2.4.21",
                description = "Kotlin 标准库",
                githubUrl = "https://github.com/JetBrains/kotlin",
                groups = listOf("org.jetbrains.kotlin:"),
                logo = R.drawable.opensource_kotlin,
                copyrightNotice = "Copyright JetBrains 及项目贡献者。",
            ),
            OpenSourceComponent(
                name = "kotlinx.coroutines",
                version = "1.9.0",
                description = "协程与后台任务",
                githubUrl = "https://github.com/Kotlin/kotlinx.coroutines",
                groups = listOf("org.jetbrains.kotlinx:kotlinx-coroutines"),
                monogram = "KC",
                copyrightNotice = "Copyright 2000-2020 JetBrains s.r.o. and Kotlin Programming Language contributors.",
            ),
            OpenSourceComponent(
                name = "kotlinx.serialization",
                version = "1.7.3",
                description = "序列化支持",
                githubUrl = "https://github.com/Kotlin/kotlinx.serialization",
                groups = listOf("org.jetbrains.kotlinx:kotlinx-serialization"),
                monogram = "KS",
            ),
            OpenSourceComponent(
                name = "JetBrains Annotations",
                version = "23.0.0",
                description = "代码注解",
                githubUrl = "https://github.com/JetBrains/java-annotations",
                groups = listOf("org.jetbrains:annotations"),
                monogram = "JB",
                copyrightNotice = "Copyright JetBrains 及项目贡献者。",
            ),
            OpenSourceComponent(
                name = "JSpecify",
                version = "1.0.0",
                description = "空值类型注解",
                githubUrl = "https://github.com/jspecify/jspecify",
                groups = listOf("org.jspecify"),
                monogram = "JS",
            ),
            OpenSourceComponent(
                name = "Poko",
                version = "0.23.1",
                description = "Miuix 数据类型注解",
                githubUrl = "https://github.com/drewhamilton/Poko",
                groups = listOf("dev.drewhamilton.poko"),
                monogram = "P",
            ),
            OpenSourceComponent(
                name = "Guava ListenableFuture",
                version = "1.0",
                description = "异步结果接口",
                githubUrl = "https://github.com/google/guava",
                groups = listOf("com.google.guava:listenablefuture"),
                monogram = "G",
            ),
        )
    }
}
