# photoSync

一个基于 Android + Jetpack Compose 的 FTP 媒体同步应用，用于将手机中的照片和视频上传到 FTP 服务器。

## 功能特性

- 配置 FTP 连接参数：服务器地址、端口、用户名、密码、远程目录、被动模式（PASV）。
- 手动选择照片/视频后同步（支持多选并累加选择）。
- 选择单个参考媒体后，支持两种范围：
  - 仅同步该媒体。
  - 同步该媒体及其拍摄时间之后的全部媒体（包含当前媒体）。
- 一键同步全部图片与视频。
- 同步进度展示：当前文件、总进度、成功/失败统计。
- 本地保存 FTP 配置（密码使用加密存储）。

## 技术栈

- Kotlin
- Jetpack Compose + Material3
- AndroidX ViewModel / Lifecycle
- Kotlin Coroutines
- DataStore Preferences
- EncryptedSharedPreferences（AndroidX Security）
- Apache Commons Net（FTPClient）

## 运行环境

- `compileSdk = 35`
- `targetSdk = 35`
- `minSdk = 26`
- Java 11

建议使用 Android Studio 最新稳定版，并安装 Android 35 SDK Platform。

## 权限说明

Manifest 中声明了以下权限：

- `INTERNET`：进行 FTP 网络传输。
- `READ_MEDIA_IMAGES`、`READ_MEDIA_VIDEO`（Android 13+）：读取媒体库。
- `READ_EXTERNAL_STORAGE`（Android 12 及以下）：读取媒体库兼容权限。

应用内会在需要时动态请求读取媒体权限。

## 使用步骤

1. 启动应用，填写 FTP 配置并点击“保存设置”（可选）。
2. 按需选择同步范围：
   - 点击“选择照片或视频”手动挑选；
   - 点击“点选一项并设定范围”，在弹窗里选择“仅同步此项”或“同步此项及之后拍摄的全部”；
   - 点击“同步全部图片与视频”执行全量同步。
3. 点击“同步”开始上传当前选择。
4. 查看页面中的进度条和结果统计。

## 构建与打包

在项目根目录执行（Windows PowerShell）：

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat assembleRelease
```

APK 输出路径：

- Debug: `app/build/outputs/apk/debug/app-debug.apk`
- Release: `app/build/outputs/apk/release/app-release.apk`

## 注意事项

- 当前使用的是明文 FTP（非 SFTP/FTPS），仅建议在可信网络环境中使用。
- 若服务器不支持被动模式，可在界面中关闭 PASV 后重试。
- 大文件上传耗时较长，建议保持应用前台运行，避免系统回收进程导致中断。

## 后续可扩展方向

- 支持 FTPS / SFTP。
- 后台前台服务（Foreground Service）+ 通知栏进度。
- 失败重试、断点续传、上传队列持久化。

