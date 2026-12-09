# SuperIsland（超级岛）

面向 HyperOS 4 的 LSPosed 模块，为系统界面增加超级岛解锁动画、应用锁动画和锁屏外观设置。

[下载与版本记录](https://github.com/Tiamo-wow/SuperIsland/releases) · [反馈问题](https://github.com/Tiamo-wow/SuperIsland/issues)

本仓库公开模块源码，当前版本 **0.7.0**，内部版本号 **12**。源码采用 MIT 许可，随包第三方内容保留各自许可。

## 功能

- 人脸、指纹和凭据解锁动画，成功图案可选笑脸、对勾和动态光环三种。
- 锁屏与应用锁支持仅超级岛、中岛与超级岛、仅中岛三种呈现方式。
- 超级岛宽度、图标位置和解锁后保留时长调节，中岛大小 80%～140% 与经典/圆角锁头样式可调。
- 锁屏 PIN 柔光玻璃键盘、滑动输入、数字密码界面布局（4 个可调参数与等比预览）及壁纸模糊设置。
- 日志筛选与导出、主题切换和桌面图标开关。

具体功能、已知问题和设备验证范围以对应版本的 Release 说明为准。

## 使用条件

- HyperOS 4，以及支持本模块的 Root／LSPosed 环境。
- 不同 ROM 构建的内部结构可能不同；其他系统版本和设备组合仍需单独验证。
- 模块通过运行时挂接工作，不替换原始系统 APK。

## 安装和启用

1. 在 [Releases](https://github.com/Tiamo-wow/SuperIsland/releases) 下载需要的版本，选择 `.apk` 附件安装。
2. 在 LSPosed 中启用 SuperIsland，并选择以下作用域：

   | 功能范围 | 包名 |
   | --- | --- |
   | 系统界面 | `com.android.systemui` |
   | 系统界面插件 | `miui.systemui.plugin` |
   | 应用锁所需的安全中心 | `com.miui.securitycenter` |

3. 打开模块，阅读首次使用说明，再开启模块及需要的功能。
4. 按页面提示重启系统界面或安全中心，使相应设置生效。

更新前先阅读版本说明。若安装时提示签名不一致，通常需要记录设置后卸载旧包再安装；卸载会清除应用设置。

## 从源码构建

需要 JDK 21、Android SDK Platform 37、Build Tools 36 或更高版本，并能访问构建依赖仓库。

```bash
export JAVA_HOME=/path/to/jdk-21
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleDebug
```

Windows 下使用 `gradlew.bat`。Debug APK 输出到 `app/build/outputs/apk/debug/app-debug.apk`。

自行编译的 Debug APK 使用本机 Debug 签名，与官方 Release 附件签名不同，不能相互覆盖安装。

## 关于解锁图案素材

- 循环图案（`loop_face_ring`、`loop_fingerprint`）为项目自制矢量动画，随源码分发。
- 扫描、成功、失败三套图案在运行时从设备自带的安全中心读取，不随源码或安装包分发；读取不可用时自动改用模块内置绘制图案，功能不受影响。

## 异常恢复

出现异常时，先在 LSPosed 中禁用本模块，再重启相关进程或设备。不要同时启用处理相同行为的旧 DEX 补丁，以免重复修改系统界面行为。

## 许可

本仓库源码采用 [MIT 许可证](LICENSE)，Copyright (c) 2026 Tiamo-wow。

第三方内容保留各自许可：Gradle Wrapper 为 Apache-2.0，Kotlin 品牌图标为 CC BY 4.0，其余依赖遵循上游许可。详见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

## 反馈

使用 [Issues](https://github.com/Tiamo-wow/SuperIsland/issues) 反馈问题，附模块版本、ROM 版本、复现步骤和必要的脱敏日志。系统界面挂接、设备安装和真实功能验收分别记录在版本说明中。
