# 味元重组 · Android

原生 Java Android 工程，包名 `xh.food.wycz`。首页、分类、健康和「我的」通过系统 WebView 访问原在线页面。收藏、浏览历史、购物车及协议入口位于「我的」。首次启动先显示开屏和隐私协议，用户同意后才初始化 WebView。首次拒绝会显示二次确认，再次拒绝会退出应用。

Android 显示版本为 `1.00.10`，内部版本号为 `10010`。

## 在 Android Studio 打包

根目录的 `keystore.properties` 保存本机签名信息，并已被 Git 忽略。首次配置可复制 `keystore.properties.example`，填入密钥库密码和私钥密码，再进行 Gradle 同步。

`app/build.gradle` 使用 `appPackage` 同时设置包名和选择对应的签名配置。当前 `xh.food.wycz` 的 Release 使用 `sign/wycz.keystore`，别名为 `__uni__233cd7a`，Debug 保持默认调试签名。通过 Gradle 的 `:app:assembleRelease` 任务可生成签名正式包；签名配置缺失会直接提示错误。其他应用分支需要同步这套配置、修改 `appPackage`，并确保对应的证书文件可访问。本地配置可以同时保存多个包名的签名信息，密码不要填写到 Gradle 或示例文件中。

1. 解压项目，在 Android Studio 选择 **Open**，打开含有 `settings.gradle` 的目录。
2. 使用 Android Studio 自带的 Gradle JDK（JDK 17–25 均可），在 SDK Manager 安装 Android 17（API 37）平台和 Android SDK Build-Tools 36.0.0。
3. 等待 Gradle 同步后，选中 `app` 运行配置即可在模拟器或设备上运行。也可在终端执行 `./gradlew :app:assembleDebug`，APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。

最低支持 Android 9。WebView 的网页、图片和菜谱数据由原服务器提供，需要联网。应用使用自己的 JavaScript 导航适配脚本，覆盖原网页调用的搜索、详情、收藏、历史、购物车及协议页面跳转。项目不依赖 DCloud SDK，也不需要 AppKey。网页自带的浏览数据由 WebView 在当前应用内存储。

如果设备已安装包名同为 `xh.food.wycz`、签名不同的旧测试 APK，Android 要求先卸载旧测试包才能安装本版。卸载会清除旧测试包的本地数据。

## 原 APK 提取记录

本分支 `master-wycz` 基于 `master`（`26bb982`），品牌资源和应用标识提取自 `wycz-V1.00.09.apk`。原包版本为 `1.00.09 / 10009`，本工程沿用 master 的 `1.00.10 / 10010`。

| 项目 | 提取值或配置 |
| --- | --- |
| 应用名称 | 味元重组 |
| Android 包名 | `xh.food.wycz` |
| 原 uni-app 标识 | `__UNI__233CD7A`（仅作来源记录） |
| 业务参数 | `appName=味元重组`、`appId=5002` |
| 用户协议 | `https://static.yuyongcompany.com/app/public/html/srxh/UserAgreement.html?appName=味元重组&appId=5002` |
| 隐私协议 | `https://static.yuyongcompany.com/app/public/html/srxh/PrivacyAgreement.html?appName=味元重组&appId=5002` |
| 图标 | APK `res/drawable-hdpi/icon.png` → `app/src/main/res/drawable-nodpi/ic_app.png` |
| 启动页 | APK `res/drawable-hdpi/splash.png` → `app/src/main/res/drawable-nodpi/launch_wycz.png`（1080 × 2412，完整原图，等比居中显示） |
| Release 签名 | `sign/wycz.keystore`，别名 `__uni__233cd7a` |
| 证书 SHA-256 | `7bafcf9f15dafeec0b1145b15746ba48c88f730d33de2937bd760898076904c4` |

APK 的三个密度目录下启动图内容相同，图标和启动图均直接复制原始文件，未重新绘制。启动图本身包含品牌文字和静态加载图案。协议地址及业务参数由 APK 的 `androidPrivacy.json` 和 `app-service.js` 提取；首次弹窗与页面内的协议跳转均使用对应参数。业务网页仍使用 `/app/recipe/app-common-v10001/`。

已核验所用密钥库证书与原 APK 的签名证书一致。密钥库密码与私钥密码保存在被 Git 忽略的本机 `keystore.properties` 的 `xh.food.wycz.*` 配置中；示例仅记录路径和别名。
