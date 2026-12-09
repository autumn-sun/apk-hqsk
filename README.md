# 环球食客 · Android

原生 Java Android 工程，包名 `com.yy.hqsk`。首页、分类、健康和「我的」通过系统 WebView 访问原在线页面。收藏、浏览历史、购物车及协议入口位于「我的」。首次启动先显示开屏和隐私协议，用户同意后才初始化 WebView。首次拒绝会显示二次确认，再次拒绝会退出应用。

Android 显示版本为 `1.00.10`，内部版本号为 `10010`。

## 在 Android Studio 打包

根目录的 `keystore.properties` 保存本机签名信息，并已被 Git 忽略。首次配置可复制 `keystore.properties.example`，填入密钥库密码和私钥密码，再进行 Gradle 同步。

`app/build.gradle` 使用 `appPackage` 同时设置包名和选择对应的签名配置。当前 `com.yy.hqsk` 的 Release 使用 `sign/hqsk.jks`，Debug 保持默认调试签名。通过 Gradle 的 `:app:assembleRelease` 任务可生成签名正式包；签名配置缺失会直接提示错误。其他应用分支需要同步这套配置、修改 `appPackage`，并确保对应的证书文件可访问。本地配置可以同时保存多个包名的签名信息，密码不要填写到 Gradle 或示例文件中。

1. 解压项目，在 Android Studio 选择 **Open**，打开含有 `settings.gradle` 的目录。
2. 使用 Android Studio 自带的 Gradle JDK（JDK 17–25 均可），在 SDK Manager 安装 Android 17（API 37）平台和 Android SDK Build-Tools 36.0.0。
3. 等待 Gradle 同步后，选中 `app` 运行配置即可在模拟器或设备上运行。也可在终端执行 `./gradlew :app:assembleDebug`，APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。

最低支持 Android 9。WebView 的网页、图片和菜谱数据由原服务器提供，需要联网。应用使用自己的 JavaScript 导航适配脚本，覆盖原网页调用的搜索、详情、收藏、历史、购物车及协议页面跳转。项目不依赖 DCloud SDK，也不需要 AppKey。网页自带的浏览数据由 WebView 在当前应用内存储。

如果设备已安装包名同为 `com.yy.hqsk`、签名不同的旧测试 APK，Android 要求先卸载旧测试包才能安装本版。卸载会清除旧测试包的本地数据。
