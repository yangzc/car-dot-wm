# Car Dot · 车机小圆点

在 Android Studio 中打开本目录，选择 `app` 模块即可编译和调试。工程使用 Gradle Wrapper 8.13 和 Android Gradle Plugin 8.7.3。构建需要 JDK 17 或 21、Android SDK Platform 35 以及 Build Tools 35.0.0。

## 构建

```sh
./gradlew :app:assembleDebug
./gradlew :app:build
```

调试包在 `app/build/outputs/apk/debug/`，发布包在 `app/build/outputs/apk/release/`。原有的 `bash build.sh` 入口会调用 Gradle，并将已签名的发布包及其增量安装签名导出到根目录的 `build/`。

## 工程结构

- `app/src/main/java/dev/local/cardot/` 放置设置页面、悬浮服务、开机接收器，以及应用列表和偏好存储。
- `app/src/main/java/dev/local/cardot/adb/` 管理远程调试的启动流程与认证检查。
- `app/src/main/res/` 存放图标、主题和字符串。`app/src/main/AndroidManifest.xml` 声明应用组件和权限。
- 历史实验源码单独保存在开发机的 `legacy/adb/` 目录。
- `docs/screenshots/` 保存车机界面截图。

## 车机覆盖安装

车机现有安装使用包名 `dev.local.cardot`。本机签名配置在 `keystore.properties`，密钥位于 `signing/`。两者都在构建目录以外，并已列入 `.gitignore`。换开发机时，需单独迁移原密钥和本地配置才能生成可覆盖原安装的 APK。

没有本地签名配置时，Android Studio 仍可用默认开发证书构建调试包。SDK 路径由 Android Studio 写入本机的 `local.properties`。
