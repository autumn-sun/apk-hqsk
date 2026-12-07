# 简食记 · Android

原生 Java Android 工程，包名 `gc.cp.jsj`。首页、分类、健康和「我的」通过系统 WebView 访问原在线页面。收藏、浏览历史、购物车及协议入口位于「我的」。当前分支启动时在后台读取荣耀 OAID，完成后自动调用一次 getconfig；页面进入原有隐私协议流程，用户同意后才初始化 WebView。OAID 与 getconfig 不需要用户点击弹窗，也不会阻塞页面启动。首次拒绝会显示二次确认，再次拒绝会退出应用。

Android 显示版本为 `1.00.07`，与「我的」网页一致。内部版本号为 `10010`。

## 荣耀 OAID 与启动配置

接入 [Android_CN_OAID 4.2.17](https://github.com/gzu-liyujiang/Android_CN_OAID/tree/4.2.17)，包含其荣耀及华为广告标识 SDK 依赖。每个应用进程在 `JsjApplication.onCreate()` 中立即发起一次检测，不等待隐私协议同意；切换前后台或旋转屏幕共享同一个检测结果。进程重新启动时重新获取。

- `oaid/HonorOaidClient.java`：限制为荣耀设备，调用厂商接口（兼容使用华为服务的老荣耀），10 秒超时，保证结果只交付一次；不调用 `register()` 或通用 `clientId`，不回退读取 IMEI、AndroidID、GUID 或谷歌广告标识。
- `oaid/OaidResult.java`：区分成功和失败，拒绝空值及全零值，保留 SDK 异常原因。
- `startup/StartupConfigLoader.java`：等待 OAID 结果后，每个进程自动调用一次 getconfig，固定传入 `appId=6007`，`oaId` 使用 OAID 原始值，失败时为空字符串。多次 start 或重建 Activity 不会重复发起请求。
- `MainActivity.java`：负责页面和原有隐私协议流程，不包含 OAID 弹窗或配置网络请求。

非荣耀设备或 OAID 获取失败时使用空字符串。OAID 由 `DeviceSession` 在内存中共享给启动 getconfig 和显式 API 调用，不持久化设备标识；已移除库中用于其他设备标识的电话、存储、系统设置等权限。真机验证时在 Logcat 检查 getconfig 地址、参数、原始响应及解码结果。

## 在 Android Studio 打包

1. 解压项目，在 Android Studio 选择 **Open**，打开含有 `settings.gradle` 的目录。
2. 使用 Android Studio 自带的 Gradle JDK（JDK 17–25 均可），在 SDK Manager 安装 Android 17（API 37）平台和 Android SDK Build-Tools 36.0.0。
3. 等待 Gradle 同步后，选中 `app` 运行配置即可在模拟器或设备上运行。在“构建变体 / Build Variants”选择 `devDebug`（测试后台）或 `prodDebug`（正式后台），再点击运行。命令和产物路径见下表。

最低支持 Android 9。WebView 的网页、图片和菜谱数据由原服务器提供，需要联网。应用使用自己的 JavaScript 导航适配脚本，覆盖原网页调用的搜索、详情、收藏、历史、购物车及协议页面跳转。项目不依赖 DCloud SDK，也不需要 AppKey。网页自带的浏览数据由 WebView 在当前应用内存储。

如果设备已安装包名同为 `gc.cp.jsj`、签名不同的旧测试 APK，Android 要求先卸载旧测试包才能安装本版。卸载会清除旧测试包的本地数据。


## API 模块与环境配置

业务 appid 统一为 `BuildConfig.BUSINESS_APP_ID = 6007`，Android 包名仍是 `gc.cp.jsj`。网页“我的”入口附加的 appId 也使用该常量。

| 构建变体 | 环境 | 命令 | APK 路径 |
| --- | --- | --- | --- |
| devDebug | 测试，业务体明文 | `./gradlew :app:assembleDevDebug` | `app/build/outputs/apk/dev/debug/app-dev-debug.apk` |
| prodDebug | 正式，使用正式编解码协议 | `./gradlew :app:assembleProdDebug` | `app/build/outputs/apk/prod/debug/app-prod-debug.apk` |
| prodRelease | 正式，Release | `./gradlew :app:assembleProdRelease` | `app/build/outputs/apk/prod/release/app-prod-release-unsigned.apk` |

当前未配置发布签名，Release 产物需要签名后才能安装或分发。Android Gradle 保留了以 test 开头的 flavor 名称，因此测试 flavor 命名为 dev；devRelease 已禁用。两个 Debug 变体沿用相同包名和调试签名，安装时互相覆盖；环境缓存通过独立 key 隔离。

环境在编译期固定，不从 storage 或运行时开关单独替换域名。`ApiEnvironment` 与 `ApiEndpoint` 一起决定域名、方法、路径、请求处理和响应处理；`prodDebug` 与 `prodRelease` 的协议相同，不能依据 `BuildConfig.DEBUG` 选择是否加密。

| 方法 | 测试环境路径 / 方法 | 正式环境路径 / 方法 | 正式请求 / 响应 |
| --- | --- | --- | --- |
| getAdnConfig | GET agg/apiApp/adnConfig | POST agg/apiCompress/adnConfig | GZIP 自定义编码 / 同样解码 |
| getconfig | GET agg/apiAppTest/config | POST agg/api/commonConfig | AES / AES |
| getadInfoList | POST agg/adPosTest/adInfoList | POST agg/adPos/adList | AES / AES |
| reqAdTracking | POST api/log/adTracking | POST api/log/adCompressTracking | GZIP 自定义编码 / 普通业务响应 |

前三个接口使用 aggHost：测试 `http://agg.test.yuyongcompany.com/`，正式 `http://agg.yuyongcompany.com/`。埋点使用 trackingHost：测试 `http://hap-api.test.yuyongcompany.com/`，正式 `http://hap-api.yuyongcompany.com/`。每个 flavor 的网络安全配置仅放行本环境的这两个 HTTP 域名，其他明文流量默认禁止。

### 按功能组织代码

- `JsjApplication`：应用启动并发起一次 OAID 获取。
- `AppServices`：创建、组合进程级服务，通过 `AppServices.from(context)` 获取。
- `config/ApiEnvironment`：环境与域名。
- `device/DeviceSession`：OAID 结果、真实小写品牌与型号；请求异步等待 OAID 完成后发出，失败使用空值。
- `oaid/`：荣耀 SDK 读取与结果模型。
- `startup/StartupConfigLoader`：OAID 完成后的启动配置加载，保留请求 future 供后续业务使用。
- `api/ApiEndpoint`：四个接口各自的路由及编解码契约。
- `api/AggApi`：接收三个聚合接口的 JSONObject 参数。
- `api/EventTrackingApi`：接收广告埋点 JSONArray，不自动生成或上传事件。
- `network/`：HTTP 传输、请求头、JSON/业务响应解析、异步请求、错误分类。
- `crypto/`：AES、GZIP 自定义编码及沿用的协议常量。
- `cache/AdnConfigRepository`：可选的 ADN 配置缓存，24 小时有效，命中立即返回并后台刷新，相同 key 的在途请求复用。

缓存 key 包含环境、appid、真实品牌和完整请求参数的 SHA-256；仅缓存成功响应，不缓存错误或空数据。`aggApi.getAdnConfig` 始终请求网络，需要参考项目缓存行为时使用 `adnConfigRepository.getAdnConfig`。其余三个接口不缓存；埋点不自动重试，避免重复上报。

### 业务侧调用

`MainActivity` 不承担请求体构造，广告位、渠道、媒体、归因和埋点字段由功能模块传入。调用前自行为聚合请求填入业务 `appId`，需要 OAID 的正文参数可通过 `services.device.deviceId()` 异步取得，字段名按后台契约填写（例如 `oaId` 和 `oaid` 大小写不同）。

```java
AppServices services = AppServices.from(context);
JSONObject params = new JSONObject();
params.put("appId", BuildConfig.BUSINESS_APP_ID);

// 直连网络，不读缓存。
services.aggApi.getAdnConfig(params).whenComplete((data, error) -> {
    // data 可能为 JSONObject、JSONArray 或其他 JSON 值。
    // 回调不保证在主线程，更新 UI 时使用 Activity.runOnUiThread()。
});

// 可选缓存入口：services.adnConfigRepository.getAdnConfig(params)
// 配置：services.aggApi.getconfig(configParams)
// 广告位：services.aggApi.getadInfoList(adRequestParams)
// 广告埋点：services.eventTrackingApi.reqAdTracking(events)  // events 是 JSONArray
```

应用启动时仅自动调用 getconfig，参数为 `{ "appId": 6007, "oaId": "获取到的 OAID 或空字符串" }`。getAdnConfig、getadInfoList 和 reqAdTracking 仍由业务侧显式调用。接口层会快照调用时的 JSONObject / JSONArray，调用方随后修改原对象不会改变在途请求。网络回调在后台处理，UI 更新需要切回主线程。异常通过 CompletableFuture 返回，可沿 cause 链找到 `ApiException`，按 `HTTP`、`TRANSPORT`、`BUSINESS`、`PROTOCOL` 分类处理。

### 请求头和编解码

所有接口统一携带 `Content-Type: application/json`、`device-id`、`authorization`、`appid`、`appversion`、`model`、`brand`。device-id 使用原始 OAID 或空字符串，brand 是真实品牌的小写值。authorization 沿用 `MD5(appid + "-" + 固定鉴权串 + deviceId)`，空设备 ID 仍计算 MD5；没有 Bearer 前缀。协议常量集中在 `crypto/ProtocolSecrets`，不写入日志。

AES 沿用 128 位原始 UTF-8 密钥、CBC、PKCS7（Java 对 AES 使用 PKCS5Padding 等价）、随机 16 位英文字母 IV。发送 `Base64(密文) + IV`，再包装成 `{ "data": "..." }`。GZIP 协议使用 UTF-8、GZIP、自定义 64 字符字典及逐位置偏移，同样包装在 data 字段中；不是标准 Base64，也不是 AES。

响应先校验 HTTP 状态，再解析 code/status 外层，随后按接口解码 data/content。支持 boolean status 或数值 0/1，以及 code=0；编码接口兼容直接返回密文字符串。业务错误、坏密文、坏压缩数据等通过异常返回，不返回 null 冒充成功。网络连接和读取超时各为 15 秒。Debug 包使用下面的 getconfig 调试日志；Release 包不输出这些诊断数据，所有包都不记录鉴权头或协议密钥。

### 验证

```bash
./gradlew :app:testDevDebugUnitTest :app:testProdDebugUnitTest
./gradlew :app:lintDevDebug :app:lintProdDebug
```

协议测试使用合成设备数据和假的 HTTP 传输，覆盖 8 组环境/接口组合、请求头、空 OAID、异步等待、请求快照、GET 编码和错误分类。`app/src/test/resources/crypto-reference.json` 是参考项目原始 JavaScript 编解码函数生成的独立密文样本，用于检查 Java 实现跨语言兼容性。测试不会请求真实后台，也不会向正式环境写入埋点。


### 启动 getconfig 的调试日志

在 Android Studio 的 Logcat 中选择当前应用，输入过滤条件 `tag:JsjApi`，或在终端运行 `adb logcat -s JsjApi`。

每次进程启动，OAID 获取结束后自动发起 getconfig，日志按以下标签输出：

- `startup.oaid.status`、`startup.oaid.reason`：OAID 获取状态，失败时打印 SDK 具体原因。
- `getconfig request.method`：当前环境实际的 GET / POST 方法。
- `getconfig request.url`：真实请求地址；测试环境 GET 会包含已经 URL 编码的查询参数。
- `getconfig request.params`：加密前的 JSON，只有 appId 和 oaId 两个字段。
- `getconfig request.body`：POST 的实际请求体；prodDebug 中为包装后的 AES 密文。
- `getconfig response.httpStatus`：HTTP 状态码。
- `getconfig response.raw`：服务器原始响应。
- `getconfig response.result`：已解析外层且完成解密的业务返回结果。
- `getconfig error`：失败分类、状态码/业务码和底层异常原因。

长内容分段打印并标注序号，避免 Logcat 截断中文或响应结果。以上日志仅在 devDebug / prodDebug 开启，且仅针对 getconfig；prodRelease 不启用请求诊断。网络失败不会自动重试，也不会弹出结果窗口，页面继续原有启动流程。
