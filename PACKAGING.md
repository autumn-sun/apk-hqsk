# 多应用、按业务类型批量打包

应用身份与业务类型分开管理。`apps/<应用标识>/app.json` 定义包名、名称、协议、业务/广告 AppId、Scheme、默认版本和签名标识；`businesses/<类型>/` 存放该类型共用的入口、页面、资源和测试。新增应用不增加 Flavor，仍只有 `devDebug`、`prodDebug`、`prodRelease` 三个变体。

当前业务类型为 `recipe`，已接入四个实际应用：

| 标识 | 名称 | applicationId / Scheme | businessAppId | 协议目录 |
| --- | --- | --- | --- | --- |
| jsj | 简食记 | gc.cp.jsj | 6007 | hngc |
| hqsk | 环球食客 | com.yy.hqsk | 2009 | shyuyong |
| wycz | 味元重组 | xh.food.wycz | 5002 | srxh |
| zjcsp | 指尖厨神谱 | android.quickapp.Fingertip | 1000 | shyaoyu |

协议位于 `https://static.yuyongcompany.com/apk/agreement/<目录>/`。隐私页为 `PrivacyAgreement.html?appName=<应用名称>`，配置存储基础地址并由 `privacyAppNameQuery=true` 追加且只追加一次 appName；用户协议为同目录 `UserAgreement.html`，不追加 appName 或 appId。特别注意指尖厨神谱使用 **shyaoyu**，不是旧分支的 shyy。

新增三款应用的默认版本沿用来源分支的 `1.00.10 / 10010`，简食记保持 `1.00.12 / 10012`；批量命令仍可统一覆盖版本。所有应用共用当前 `minSdk=26 / targetSdk=30` 和现有 SDK 依赖。

环球食客、味元重组、指尖厨神谱的 `gromoreAppId` 显式设为 `""`。空值表示广告 SDK **DISABLED**：不调用 GroMore init/start、不启用官方预览 Provider、不加载或展示广告，也不额外等待 SDK 的 5 秒；仍然等待原生内容与当前入口的风控结果。不会把禁用状态当成 SDK READY。简食记保留 `5944950` 和原初始化流程。以后填写对应的数字字符串即可启用，缺少字段或非法值仍报错。

指尖厨神谱的包名及 Scheme 都保留大写 **Fingertip**。URI Scheme 可以包含大写字母，但 [Android 的匹配区分大小写](https://developer.android.com/guide/topics/manifest/data-element)，因此请使用 `android.quickapp.Fingertip://open`，全小写的 `android.quickapp.fingertip://open` 不会匹配。本工程已允许合法大写 Scheme，且 Manifest 注册与运行时校验保持一致。

三款品牌图标均从对应原分支提取；环球食客复用公共厨房启动背景，味元重组和指尖厨神谱分别保留原完整启动图，并通过各自 `res/layout/launch_screen.xml` 使用 FIT_CENTER 显示。布局仍保留 LinearLayout 根节点和 `launch_progress`，兼容公共启动流程。

## 常用命令

需要 Python 3 和原工程的 Android / Gradle 构建环境。在任意工作目录都可调用脚本。

```bash
# 查看应用列表
./scripts/package.sh --list

# 单个或多个应用
./scripts/package.sh jsj
./scripts/package.sh jsj daily

# 全部应用，或只打某种业务类型
./scripts/package.sh --all
./scripts/package.sh --type recipe

# 为本批次统一指定版本，不修改任何 app.json
./scripts/package.sh --type recipe --version-name 1.00.13 --version-code 10013
./scripts/package.sh --all --version-name 2.0.0 --version-code 20000

# 查看计划（不执行 Gradle，也不检查签名密码）
./scripts/package.sh --all --version-name 2.0.0 --version-code 20000 --dry-run

# 测试环境调试包、离线构建、失败后继续其他应用
./scripts/package.sh jsj --variant devDebug --offline
./scripts/package.sh --all --keep-going
```

应用标识使用小写字母开头，只允许小写字母、数字、下划线和短横线；示例中的 `daily` 需先按下文创建配置。默认构建正式发布包。`--variant` 可选 `devDebug`、`prodDebug`、`prodRelease`。

批量构建先对全部目标执行 Gradle 配置和签名文件存在性检查，再逐个构建。错误密码或别名会在实际签名时报告。默认遇到失败即停止；`--keep-going` 会继续其他应用，但最终仍返回非零退出码。日志位于 `release/logs/`，不会输出签名密码。

版本名称和内部版本号必须一起覆盖，也可以都不传而使用各应用默认值。名称支持 1–64 位字母、数字、点、下划线、加号和短横线，首位必须为字母或数字；内部版本号为 1–2100000000 的整数。两者不自动换算。发布升级前，要确保统一指定的内部版本号大于每个目标应用之前发布的版本号。

也可直接使用 Gradle：

```bash
./gradlew :app:assembleProdRelease -PappKey=jsj -PappVersionName=1.00.13 -PappVersionCode=10013
```

## 文件名与产物

```text
release/jsj/
  jsj-gc.cp.jsj-prod-release-v1.00.13-10013.apk
  jsj-gc.cp.jsj-prod-release-v1.00.13-10013-mapping.txt
```

文件名包含应用标识、包名、环境、构建类型、显示版本和内部版本号，不依赖版本文件夹识别版本。不同版本导出文件保留，同一应用同一变体同一版本再次打包会覆盖同名文件。Release 同时导出 R8 mapping，方便还原崩溃堆栈。

批量脚本还会在每个 APK 成功生成后，额外复制到 `release/<显示版本号>/<公司主体>/`。例如：

```bash
./scripts/package.sh --all --version-name 1.00.13 --version-code 10013
```

```text
release/
  hqsk/                       # 原按应用保存方式继续保留，包含 APK 和 mapping
  jsj/
  wycz/
  zjcsp/
  1.00.13/                    # 本版本的批量汇总，只复制 APK
    上海誉拥网络科技有限公司/
      hqsk-com.yy.hqsk-prod-release-v1.00.13-10013.apk
    海南冠朝网络科技有限公司/
      jsj-gc.cp.jsj-prod-release-v1.00.13-10013.apk
    上饶市先汇网络科技有限公司/
      wycz-xh.food.wycz-prod-release-v1.00.13-10013.apk
    上海曜誉网络科技有限公司/
      zjcsp-android.quickapp.Fingertip-prod-release-v1.00.13-10013.apk
```

批量调用包括 `--all`、`--type`，以及一次指定多个不同应用标识。单独指定一个应用时继续只保留原按应用产物，不清理先前的批量汇总。直接执行 Gradle assemble 也继续只按应用导出。

全部目标预检通过后，先删除本批次各版本已有的汇总目录，再逐个打包复制。同版本目录只清理一次，其他版本以及原按应用目录不会被删除；同显示版本即使内部版本号或构建环境不同，也会替换旧汇总。未统一指定版本时按每个包的实际显示版本分组，例如当前默认会分为 `1.00.10` 和 `1.00.12`。需要本批次只有一个目录时，使用 `--version-name` 和 `--version-code` 统一版本。

只有成功打包且复制成功的 APK 才会进入汇总，只有实际有包的主体才会创建目录；失败包不会从旧的按应用产物中补入。`--keep-going` 允许其他应用继续打包，但构建或复制有失败仍返回非零退出码。预检失败、`--list` 和 `--dry-run` 都不会清理现有汇总。复制使用临时文件完成后再更名，避免将未复制完整的文件作为 APK 交付。

主体对应关系维护在 [packaging/companies.json](packaging/companies.json)，按照 **businessAppId** 分配。包含用户提供的六个主体及精确 ID 列表，其中 `1000–1009` 对应上海曜誉网络科技有限公司，`6007` 对应海南冠朝网络科技有限公司。未映射的 AppId 会在批量构建前报错，需要先补充对应关系。没有参与打包的主体不会预先创建目录。

版本名不能与任何应用标识或 `logs` 相同（不区分大小写），汇总目录也不能是符号链接，以免误删按应用产物、日志或其他路径。

每个应用的原始 APK、AGP 安装元数据、中间文件和测试报告放在 `app/build/apps/<应用标识>/`，例如 `app/build/apps/jsj/outputs/apk/prod/release/app-prod-release.apk`。这些目录和 `release/` 都已加入 Git 忽略。构建脚本本身不修改 app.json；版本信息会实际写入 APK、BuildConfig 和使用 BuildConfig 的页面/请求。

## Android Studio 切换

在 Android Studio 终端执行：

```bash
# 自动扫描 apps/，显示名称、标识、业务类型和当前选择，输入序号切换
./scripts/switch-app.sh

# 直接指定应用（对应配置需已存在）
./scripts/switch-app.sh jsj

# 只查看列表，不修改本地选择
./scripts/switch-app.sh --list
```

脚本会自动创建或更新 `packaging.local.properties`，保留其他本地属性和注释，无需手动复制或编辑文件。新应用添加到 `apps/` 后自动出现在菜单中。回车、输入 q 或按 Ctrl+C 可取消切换。

切换完成后，在 Android Studio 执行 **Sync Project with Gradle Files**，然后点击 Run。环境仍在 Build Variants 面板切换；脚本不会自动构建或更改环境。优先级为命令行 `-PappKey` > 本地选择文件 > 默认 `jsj`，本地选择文件不提交。菜单显示的是本地选择；外部 Gradle 项目属性（例如 gradle.properties 中的 appKey）也会优先于本地选择，应避免重复设置。

也可以继续手动将 `packaging.local.properties.example` 复制为 `packaging.local.properties`，设置 `appKey=jsj` 后 Sync。

## 新增同类型应用

1. 复制 `apps/jsj/` 为 `apps/daily/`。
2. 编辑 `app.json`：填写独立包名、名称、AppId、协议、Scheme、默认版本及签名标识，`type` 保持 `recipe`。
3. 替换 `res/drawable-nodpi/ic_app.png`。可在 `res/` 放入同名资源覆盖业务默认文案、图片、颜色、布局；不在资源文件中重复声明 `app_name`，它由配置生成。可在 `assets/` 覆盖业务的同路径数据文件。
4. 在本机 `keystore.properties` 配置 `<signingKey>.storeFile/storePassword/keyAlias/keyPassword` 四项；签名可以独立，也可通过相同 signingKey 显式复用。当前工程 Debug 和 Release 都沿用所选应用的签名。
5. 执行 `./scripts/package.sh daily --dry-run` 查看计划，再实际打包。

资源优先级：所选应用的 `res/assets` > 所选业务的默认资源。`app/src/main` 只存共用资源，不要和业务目录在同一 source set 中重复声明相同资源。Java namespace 保持 `gc.cp.jsj`，安装包名按 applicationId 改变，无需复制/替换全部 Java package。

协议支持每个应用独立的 HTTPS 文档 URL。`privacyAppNameQuery=true` 时，隐私 URL 自动追加 `appName` 参数，兼容现有协议页；其他协议可设为 false。内置 WebView 的允许访问范围由所选配置中的协议域名、端口和文档路径决定。Scheme 的 Manifest 注册和运行时校验使用同一配置。

## 新增业务类型

```text
businesses/wallpaper/
  business.json
  src/main/java/...          # 壁纸入口和功能
  src/main/res/...           # 该业务的 AppTheme、页面、启动资源
  src/main/assets/...        # 可选
  src/main/AndroidManifest.xml  # 可选，业务权限/组件，合并公共 Manifest
  src/test/java/...          # 可选，业务自己的测试
```

`business.json` 指定完整类名：

```json
{
  "entryActivity": "gc.cp.jsj.wallpaper.MainActivity",
  "agreementActivity": "gc.cp.jsj.wallpaper.AgreementActivity"
}
```

公共 Manifest 使用配置选择入口 Activity 和协议 Activity，Application 继续复用 `gc.cp.jsj.JsjApplication`；公共广告、网络、OAID、风控、埋点代码仍在 `app/src/main/java/`。业务入口负责接入现有隐私同意、启动门禁和广告生命周期，可以参考 recipe 的 MainActivity。

Debug 广告 Demo 通过 `android:tag="ad_demo_bottom_bar"` 查找业务底部导航区域，用于避让悬浮按钮；没有这个标记时使用默认间距，不依赖菜谱的资源 ID。

这次采用按需选择的业务源码目录，仍在一个 app 模块中编译，避免立即拆出大量 Gradle 模块。构建只包含选定业务的 Java、资源、assets 和测试，其他业务不加入 source sets。新增类型需要实现自己的业务功能和协议查看器；只改 type 不会把菜谱变成壁纸。业务增多后，可以在这些边界上继续提取独立 Android Library 模块。

## 验证

```bash
python3 -m unittest discover -s scripts -p 'test_*.py'
./gradlew :app:validatePackaging :app:testProdDebugUnitTest :app:lintProdDebug --offline
```

脚本测试覆盖十应用分类筛选、版本统一覆盖、错误参数、预检失败阻止构建、失败后继续与非零退出码、版本汇总清理、主体映射、复制完整性及目录保护。现有菜谱测试随业务目录一起加载。

当前 `lintProdDebug` 仍报告 10 个既有的 NewApi 错误，涉及开屏广告的 API 28 调用和 AppTheme 中的 API 27 属性，而工程 minSdk 为 26；本次保留原有兼容范围与实现，没有屏蔽这些检查。单元测试与实际 Debug / Release 打包分别验证。
