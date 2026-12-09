# 第三方内容及许可范围

本仓库自有源码、自绘图形与自创图标采用 MIT 许可。第三方文件保留原始版权与许可，不改为 MIT。

- Gradle Wrapper：Gradle 及贡献者，Apache-2.0；参见 Wrapper 脚本版权头和 [Gradle 源码](https://github.com/gradle/gradle)。
- Kotlin 品牌图标：遵循 [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) 与 [品牌指引](https://kotlinfoundation.org/guidelines/)，出处详见应用内第三方说明。
- AndroidX、Miuix、libxposed、Kotlin 标准库与 kotlinx 等运行时依赖：分别遵循上游许可，文本与说明位于 `app/src/main/assets/licenses/`；依赖由构建仓库解析，不把 LSPosed API 打进 APK。
- 解锁图案中的扫描、成功、失败三套动画不随本仓库分发，运行期从设备自带的安全中心读取；读取失败时使用本仓库自绘图案。
- `compile-stubs/` 仅提供编译期隐藏 API 签名，不打入 APK。

如需重新分发打包产物，请同时保留上游依赖的许可与 NOTICE 文本。
