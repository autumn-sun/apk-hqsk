# 广告 SDK 文件

此目录只保存官方 SDK/Adapter 文件，不放初始化或广告业务代码。
来源：GroMore 后台下载的 `79853a51c7a9e9117ef005a6d2ac2aeb.zip`，融合 SDK `7.9.2.3` 双架构版本。
各文件大小和 SHA-256 见 `sdk-manifest.json`；保留原始 AAR，构建时由 Jetifier 适配 AndroidX。

| 目录 | 文件及版本 |
| --- | --- |
| `gromore/` | `open_ad_sdk_7.9.2.3.aar`，包含穿山甲和聚合能力；`whiteList.txt` 为官方资源名单备份 |
| `adapters/` | GDT `4.701.1571.1`、百度 `9.4603.1`、快手 `5.7.20.1.1` |
| `adn/gdt/` | `GDTSDK.unionNormal.4.701.1571.aar` |
| `adn/baidu/` | `Baidu_MobAds_SDK_v9.4603.aar` |
| `adn/ks/` | `kssdk-ad-5.7.20.1.aar` |
| `tools/` | 同一官方压缩包中的 `tools-release.aar`，仅 `debugImplementation` 引入 |

`app/build.gradle` 显式引入这七个 AAR。不要再添加同版本的 Maven SDK/Adapter，否则会重复类。
未引入压缩包中的官方 Demo 或 Sigmob。七个运行时 AAR 合计约 20.8 MiB，不代表最终 APK 增量；另有约 791 KiB 的官方预览工具 AAR，仅进入 devDebug/prodDebug，prodRelease 的依赖与 Manifest 均排除该工具。

官方预览入口位于 `src/debug/java/gc/cp/jsj/ads/preview/GromorePreviewEntry`。根目录 `gradle.properties` 的 `gromorePreview=false` 为默认值；改为 true 后同步 Gradle 并重新运行 Debug 包，或构建时传 `-PgromorePreview=true`。Release 的 GROMORE_PREVIEW_ENABLED 始终为 false，即使传入该属性也不会开启。工具 Provider 随 Debug 预览开关启用，关闭时不启动其后台线程。工具只在 SDK READY 后手动打开；后台加白和工具内全局预览开关仍需按 [官方文档](https://www.csjplatform.com/supportcenter/28563) 设置。

当前支持 `arm64-v8a`、`armeabi-v7a`。SDK 的旧 Support 引用通过根目录 `gradle.properties` 中的 AndroidX/Jetifier 配置转换，依赖 AppCompat、legacy-support-v4、RecyclerView 和既有 OkHttp。Jetifier 在 AGP 9 中有弃用提示，后续升级 AGP 10 前应更换为原生兼容 AndroidX 的官方 SDK 或使用官方支持的迁移方式。

本版本官方融合 AAR 的部分混淆类缺少/包含无效的 JVM StackMapTable，D8 转换有相关警告但已通过；保留原始文件，没有关闭字节码校验或修改供应商文件。本地 Robolectric 测试只在测试环境中隔离 SDK 广播接收器，并为配置 API 做字节码适配，不调用真实 SDK 网络入口。运行 Android 真机时不使用这些测试替身。AndroidX 迁移机制见 [Android 官方说明](https://developer.android.com/jetpack/androidx/migrate)。

初始化代码位于 `app/src/main/java/gc/cp/jsj/ads/`：

- `config/`：GroMore AppId 和启动等待时间。
- `core/`：厂商接口边界、进程共享的启动状态及一次性结果。
- `gromore/`：官方融合 SDK 初始化与回调。
- `privacy/`：可读取的数据范围、已有 OAID 的非阻塞提供。

启动页等待逻辑独立放在 `startup/LaunchReadinessGate`。具体流程、日志和测试方式见项目根目录 README。

SDK 自带的 Activity、Service、Provider 由 Manifest 合并；应用补充穿山甲和优量汇的 FileProvider，穿山甲路径包含公共 `Download` 目录及应用自身下载目录。保留原有电话/存储等权限移除规则，并移除库声明的粗略定位和查询全部应用权限。广告下载声明 `POST_NOTIFICATIONS` 和 `REQUEST_INSTALL_PACKAGES`，通知授权及下载后安装交互沿用 SDK 和系统流程。合并后仍有网络、Wi-Fi 状态、振动、唤醒及 SDK 自定义权限，发布前应在应用隐私披露中列出四家 SDK。

穿山甲下载通知设置为 `allowShowNotify=true`。Android 13 以上需要用户允许通知权限，7.9.2.3 SDK 内置下载通知授权页面。安装 APK 需要用户允许此应用安装未知来源应用，并在系统安装界面确认。通知或安装授权被拒绝时，应通过系统设置恢复授权。`app/lint.xml` 不再忽略 SDK 的通知权限检查。

应用沿用现有网络安全配置，仅放行本环境的业务 HTTP 域名；融合 SDK 配置 HTTPS。后续接广告素材时如遇某广告源的 HTTP 资源，应依据实测域名和官方要求单独配置。
