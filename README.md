# 简食记 · Android

原生 Java Android 工程，默认应用为简食记，包名 `gc.cp.jsj`。现已接入环球食客、味元重组和指尖厨神谱，应用选择、协议对应关系与广告禁用说明见 [PACKAGING.md](PACKAGING.md)。首页、分类、健康和「我的」均为原生页面，搜索、详情、收藏、浏览历史及购物清单也在本地运行；仅协议页面使用 WebView。普通入口在用户同意隐私协议后，才开始获取荣耀 OAID，随后请求 getconfig、初始化事件埋点、执行风控并上报；原生内容并行初始化；已保存同意记录时直接继续。Scheme 入口参数包含 `channel` 时，跳过隐私弹窗并直接执行上述流程。首次拒绝会显示二次确认，再次拒绝会退出应用。

Android 默认显示版本为 `1.00.12`，内部版本号为 `10012`，从 `apps/jsj/app.json` 读取，打包命令可统一覆盖。多应用配置、按业务分类批量打包及版本文件名见 [PACKAGING.md](PACKAGING.md)。

## 原生页面布局

页面逻辑继续按功能集中在 `feature/recipe/{home,category,health,profile,search,detail,collection,history,shopping,agreement}`，菜谱源码位于 `businesses/recipe/src/main/java/`，固定结构位于 `businesses/recipe/src/main/res/layout/`：

- `recipe_screen_*.xml`：四个 Tab 及搜索、详情、收藏、历史、购物清单页面。
- `recipe_header_*.xml`、`recipe_toolbar.xml`、`recipe_search_bar.xml`：公共页头、列表头、标题栏和搜索组件。
- `recipe_item_*.xml`、`recipe_grid_row.xml`：标签、菜单、菜谱卡片、购物项、食材及制作步骤等重复项目。
- `recipe_health_*.xml`：按需加载并缓存的饮食、BMI、饮水面板。
- `activity_main.xml`、`launch_screen.xml`、`recipe_agreement.xml`：入口容器、自定义启动页和协议 WebView 外壳。

布局、间距、字体和背景在 XML / `values/recipe_styles.xml` / `drawable/recipe_*` 中配置；Screen 类绑定数据、注册交互及保存状态，`RecipeUi` 仅负责公共组件的数据和状态绑定。首次首页在后台读取菜谱期间先创建固定结构，数据完成后填充列表。列表适配器在添加列表头之后安装，确保空态能正确切换。首页及购物筛选标签使用横向 RecyclerView 复用可见项；分类保留分组、预览及手动展开全部标签。四个根页面仍缓存，二级页面仍隐藏底部 Tab，协议继续通过 WebView 加载。

## GroMore 广告初始化

Debug 首页的广告 Demo 悬浮按钮默认位于右下角、Tab 上方并可拖动。选择菜单直接遍历 `config.adConfig.placements`，按位置显示名称、类型标签、代码位与状态，并额外提供 GroMore 官方工具；不存在的配置不生成固定按钮，关闭或无效配置显示原因且不发起广告请求。同类型多个位置分别使用各自的 scene/codeId 并据此埋点。弹窗、配置行和悬浮按钮使用 src/debug/res 下的独立 XML 布局。

官方预览工具仅随 devDebug/prodDebug 引入：配套 `tools-release.aar` 使用 debugImplementation，`ads/preview/GromorePreviewEntry` 只存在于 src/debug。首页“广告 Demo”菜单新增“官方预览工具”，可选择广告预览/接入检查或 GroMore 逐代码位测试。先把根目录 gradle.properties 中的 `gromorePreview=false` 改为 true，同步 Gradle 并重新运行 Debug 包（命令行也可用 `-PgromorePreview=true`）。默认关闭预览，工具 Provider 随开关启用，关闭时不运行其后台初始化；SDK 未 READY 时禁止打开工具。后台需申请“SDK预览工具加白”，并在工具内部开启“全局广告预览模式”，详见 [官方预览文档](https://www.csjplatform.com/supportcenter/28563)。该开关不改变业务接口环境；prodDebug 仍使用生产业务接口。

预览开关开启的调试构建，其业务广告埋点 extra 增加 `adPreview=true`，Demo 同时保留 adDemo 标识；官方工具内部发起的测试不经过业务 AdTracker。prodRelease 固定关闭预览，即使命令行开启属性也不引入工具 AAR、入口、Activity 或 Provider。没有将工具作为启动 SDK 成功的附加条件，不改变风控、首页或开屏放行规则。

简食记的 GroMore AppId 为 `5944950`，与业务 AppId `6007` 分开配置；另三款应用的 GroMore AppId 暂为空，跳过 SDK 初始化和额外广告等待，业务 AppId 分别为 `2009 / 5002 / 1000`。使用官方压缩包的本地 AAR：融合 SDK `7.9.2.3`，优量汇 `4.701.1571` / Adapter `4.701.1571.1`，快手 `5.7.20.1` / Adapter `5.7.20.1.1`，百度 `9.4603` / Adapter `9.4603.1`。SDK 文件、校验清单和依赖说明集中于 `app/libs/ads/`；初始化代码集中于 `ads/config`、`ads/core`、`ads/gromore`、`ads/privacy`。

普通入口在同意协议后启动；有 `channel` 的入口沿用已有放行逻辑。SDK 与 OAID → getconfig → 埋点初始化 → 风控流程并行启动，不等 OAID，也不根据风控通过/失败来决定是否初始化。`JsjApplication` 创建服务时不调用 SDK 的 init/start。SDK 每进程启动一次，Activity 重建或新的链接参数不会重复启动。

SDK 入口存在同步执行部分，实测曾占用主线程约 2.4–2.6 秒。`startup/LaunchFirstFrame` 先让轻量自定义启动页提交首帧，再调度已获隐私放行的启动任务；SDK 入口不再直接阻塞 `MainActivity.onCreate()`。Android 10 以上使用硬件帧提交回调，Android 9 / 软件绘制在 draw 回调结束后投递执行；不添加固定延时。首帧前的新链接替换待处理入口，取消隐私放行时清除待执行任务，Activity 销毁时取消回调。SDK 仍在主线程调用；先提交 OAID/业务任务和本地内容读取，再进入 SDK 同步调用（Android 9 为兼容荣耀 OAID 保留 SDK 先行），初始化不等待 OAID 或风控结果。SDK 的线程要求见 [官方初始化说明](https://www.csjplatform.com/supportcenter/27616)。OAID 日志包括 `startup.oaid.fetch.start`（发起）、`startup.oaid.worker.queue`（后台排队）、`startup.oaid.provider.return`（数据源返回）及 `startup.oaid.fetch.finish`（业务结果发布，包含线程名）。现代荣耀通过 `oaid-request` 线程直接读取官方 SDK，完成结果直接驱动配置请求，不再经过开源库的主线程回调适配。`startup.oaid.status` 是完成结果，不是开始获取；旧版 `library.callback / main.queue` 日志不再使用。

启动画面为：系统 icon 启动屏 → 自定义启动页 → 原生首页。日志 `application.create.services.ready`、`activity.create.begin`、`launch.first.draw`、`launch.first.frame.committed`（硬件提交）或 `launch.first.draw.dispatched`（旧版/软件路径），可区分应用初始化与启动页首帧。Android 12 以上记录 `system.splash.policy=system-managed`，系统启动屏采用默认退出行为。已移除之前为了计时注册的 `setOnExitAnimationListener` 及 `system.splash.exit.callback / system.splash.removed` 日志：该接口会接管退出、触发启动屏视图向应用窗口交接，SDK 同步工作可能推迟交接回调，存在二次闪现的嫌疑。应用不再手动接收和移除系统启动屏副本，也不设置额外退出动画。帧提交不等于屏幕已经呈现；这些日志不能作为系统 icon 的准确退出时间，不能包含用户点击到进程开始前的全部系统时间。机制见 [Android 启动屏说明](https://developer.android.com/develop/ui/views/launch/splash-screen) 和 [帧提交回调说明](https://developer.android.com/reference/android/view/ViewTreeObserver#registerFrameCommitCallback(java.lang.Runnable))。

荣耀 `ads-identifier:1.0.2.301` 内部绑定服务后只等 2 秒，普通 `bindService` 的连接回调需要主线程。如果先读取 OAID、马上在主线程启动广告 SDK，2 秒内部期限可能被 SDK 的同步入口占满，返回 `Advertising identifier info is null`；加长本项目外层超时不能修复厂商内部的 2 秒超时。`oaid/OaidServiceContext` 在 Android 10 以上通过公开的 Executor 版 `bindService`，把服务连接回调交给专用后台执行器；执行器与等待结果的请求线程独立，并保持进程生命周期，不拦截 Binder 协议，也不修改厂商 SDK。Android 9 没有此公开 API，保留 SDK 入口先返回再发起 OAID 的旧顺序。之前只调整服务连接仍不够：Android_CN_OAID 的 `HonorImpl` 会将厂商结果强制 post 到主线程，本项目旧 OAID 客户端也要求主线程完成；SDK 的同步调用仍会让配置和风控排到后面。现在 `oaid/HonorOaidSource` 使用该开源库原本依赖的荣耀官方 `AdvertisingIdClient` 公共 API，同样校验空值、全零值和限制跟踪状态，在后台同步获得厂商结果；旧荣耀的华为服务保留原厂商路由。`HonorOaidClient` 负责后台发布、独立后台 10 秒超时、取消和去重；不会等待主线程交付结果。失败仍以空 OAID 驱动业务请求，不增加权限、不使用替代 ID。荣耀 SDK 版本显式固定为原有的 `1.0.2.301`。

回归测试保留原开源适配器作为反例：即使服务连接已转到后台，旧适配器仍须主线程交付结果。新的完整链路测试使用真实荣耀 SDK、模拟远端 Binder 服务和内存 HTTP 服务，故意让 SDK 的同步入口占住主线程、不运行主 Looper，验证 OAID → getconfig（appId=6007、真实返回 OAID）→ 风控 → 事件上报仍可在后台完成，SDK 此时尚未成功；限制广告跟踪时则验证空 OAID 参数及后续流程。Android 9 没有公开的 Executor 版 bindService，继续采用前述 SDK 入口先返回的兼容顺序；当前荣耀 Android 14 链路可独立并行。最终首页显示仍需要主线程及原有放行条件，后台风控提前完成不代表可以在 SDK 同步占用主线程时绘制首页。

启动页须同时满足：原生内容准备完成、当前入口的风控有结果、SDK 已就绪或额外等待超时。**5 秒从风控结束开始计时**；如果 SDK 早已成功则无需再等，SDK 提前成功也须等风控结果。风控失败同样算有结果，事件上报的网络响应不阻塞此处。SDK 未返回或失败会在风控结束后最多等待 5 秒；超时只放行启动页，不将 SDK 状态改成成功。页面重建保留等待截止时间，旧入口的晚返回不放行新入口。

`AdSdkStartup.completion()` 只提供结果观察，不触发初始化。Android 10 以上在进入 SDK 同步 API 前注册门禁监听，让风控即使先在后台完成也能即时记录完成时间；SDK 调用返回后再处理 UI 通知时，仍使用原截止时间。测试额外模拟风控在 SDK 同步调用中完成、主线程随后继续占用 3 秒，验证剩余等待是 2 秒，避免重新开始 5 秒。

主线程检查放行条件时，也会用 `CompletableFuture.getNow` 核对当前任务已完成的结果，不阻塞等待、不使用旧入口结果；因此首页构造完成时无需再等待已完成任务的主线程通知。兜底截止时间根据风控 Future 完成时记录的时间计算，通知排队不会重新开始 5 秒。主线程繁忙仍可能延后实际执行超时回调和绘制，这不是整个应用启动总耗时的 5 秒上限。

业务启动开屏接在 `MainActivity.continueAfterStartup()` 中、隐藏启动页之前，根据 `AppServices.risk.result`、`AppServices.adSdk.isReady()` 和万能配置决定加载/展示，Debug 的手动展示 Demo 见下文。四家依赖已就位，下游广告源的 AppId、代码位及流量配置由 GroMore 后台配置，客户端使用万能配置下发的 GroMore 聚合代码位。

广告代码位统一读取万能配置业务对象的 `config.adConfig`，`config` 同时兼容 JSON 对象和 JSON 字符串。后台可配置的 `config` JSON 示例（保留已有业务字段）：

```json
{
  "1": "10000",
  "event_switch": 1,
  "adConfig": {
    "enabled": true,
    "placements": {
      "launchSplash": { "enabled": true, "type": "splash", "codeId": "105007996" },
      "tabSwitch": { "enabled": true, "type": "interstitial", "codeId": "105011512" }
    }
  }
}
```

`ads/config/RemoteAdConfig` 解析为不可变快照，`AdConfigStore` 保存当前进程配置。`StartupConfigLoader` 在风控消费者取得响应前发布快照，并按入口轮次拒绝旧响应覆盖。缺失、错误或关闭的配置不会沿用旧广告位；开启字段省略时默认开启，但必须有有效的数字代码位。SDK AppId 仍由客户端配置。

正式业务只使用 `launchSplash` 和 `tabSwitch`，原 `homeInterstitial/rewardVideo/homeFeed` 不再作为业务配置读取。`tabSwitch.type` 必须明确填写 `interstitial` 或 `reward`，并使用相应类型的 GroMore 聚合代码位；例如切换为激励时填写 `"type":"reward","codeId":"105010461"`。`ads/tabs/TabSwitchAdController` 管理首页首次加载和后续实际 Tab 切换：启动门禁放行、首页内容准备好时先请求一次，可与开屏加载并行，但等开屏退出、应用在前台且四个根页面可见、窗口获得焦点后才展示。后续每次实际 Tab 切换请求一次，重复点击当前 Tab、进出二级页面不触发新请求。加载、缓存等待、等待开屏退出、调用展示和实际展示期间均视为忙碌，期间的切换直接忽略，不排队、不补播。关闭、失败、取消、超时后才允许下一次切换新建请求；加载/缓存最多 30 秒，调用展示后最多等曝光回调 10 秒，真正曝光后不使用该超时截断视频。Activity 重建不重复首页首次请求，销毁或新的 Scheme 入口取消旧请求并忽略迟到回调。

Tab 广告同样要求隐私放行、风控通过和 SDK READY；不阻塞 Tab 页面切换，前后台恢复不额外新建广告请求。SDK 接口在 `ads/gromore/GromoreFullScreenRequest`、`GromoreInterstitialRequest`、`GromoreRewardRequest`，分别使用 `loadFullScreenVideoAd` 和 `loadRewardVideoAd`，与 Debug Demo 共用。沿用广告埋点 1～5、点击去重、advId/price；正式业务不加 adDemo 标记（启用官方预览的 Debug 构建仍带 adPreview）。失败写入 `tag:yuyong` 的 `[广告/Tab切换]` 日志；Debug 另给出 Toast 原因，Release 不弹提示。激励回调只记录，目前没有奖励发放或业务奖励条件。

正式启动开屏在 `ads/splash/LaunchSplashController`。首页内容、风控和 SDK 门禁就绪后，仅风控通过、SDK 实际 READY 且 `launchSplash` 可用时加载广告。使用无内边距全屏 XML 容器，SDK 渲染成功后展示，关闭后进入已准备好的首页。开屏加载/渲染最多等待 8 秒，展示调用超过 10 秒未收到展示回调也会放行首页；这两个计时与风控后等待 SDK 的原 5 秒规则独立。Debug 失败时在首页上弹出原始错误原因，Release 直接进入首页。配置缺失、风控失败或 SDK 未就绪时跳过开屏。Activity 重建不会重复请求已经尝试的启动开屏，销毁、迟到回调、后台完成后回前台均由控制器处理。临时 Demo 共用下发代码位，仍仅在 Debug 中允许手动绕过风控。

`privacy/GromorePrivacyController` 不阻塞等待 OAID，读取时若本项目 OAID 尚未完成则提供空值，完成后提供已有结果；允许 SDK 使用 OAID。电话、应用列表、定位、Wi-Fi 信息、AndroidID、录音、消息及外部存储访问由隐私控制器关闭。沿用不申请电话、存储等危险权限的做法，未开启查询全部应用和粗略定位权限。广告下载开启通知，声明通知及请求安装 APK 权限，授权和安装确认由 SDK 与系统流程处理；详细文件和网络配置见 `app/libs/ads/README.md`。

Debug 日志统一用 `tag:yuyong`：`[广告/初始化] sdk.init / sdk.start / sdk.state` 显示初始化与回调（含失败码和原因），`[启动/页面] launch.gate` 显示风控完成、等待、超时和放行。`adSdk.state()` 保留真实的 `NOT_STARTED / STARTING / READY / FAILED`，可供后续广告模块查询。READY 表示 `TTAdSdk` 已就绪，不代表四家广告源都已初始化或有广告填充；各广告源由 GroMore 按后台配置与广告加载流程调度，无需应用分别重复初始化。生产 Release 关闭本项目调试日志；第三方 SDK 自身的日志 Tag 由其控制。

本地编译和单元测试验证配置适配、一次启动、回调失败与启动等待时序；不请求真实广告服务。SDK 真正启动成功及四家广告填充仍需后续运行真机，通过回调和广告代码位验证。

启动耗时诊断同样用 `tag:yuyong`：`startup.dispatch` 分别记录 SDK 启动调用、业务启动调用及首页开始准备前的同步耗时；`content.create` 记录首页 View 构造和挂载；`content.storage.queue` 记录存储队列等待，`content.storage` 分别记录本地文件读取、菜谱解析、数据库读取、用户状态解析；`content.ui.queue` 记录数据加载完成后等待主线程执行的时间，`content.bind` 记录首页创建及就绪通知。阶段日志包含实际耗时 `stageMs` 和本线程 CPU 时间 `stageCpuMs`，队列日志包含 `queueMs`。`launch.gate` 的 `startup-waiting` 明确列出 `contentReady / riskReady / sdkReady / sdkWaitExpired`；只有 `wait-sdk-after-risk` 表示开启了 SDK 等待计时，内容未就绪不会单独开启这个计时。日志仅用于定位，不改变启动放行规则。

`launch.gate` 的 `sdk-callback / risk-callback queueMs` 区分任务完成和主线程处理通知的间隔；`sdk-ready-from-completed-result` 表示放行检查直接读到已完成结果。`home.first.predraw` 测量放行到下一次准备绘制的间隔，不代表 GPU 已渲染或屏幕已显示。

2026-12-10 两次最新冷启动日志：OAID 均成功，菜谱解析分别约 657 / 651 毫秒；SDK 同步入口约 2572 / 2501 毫秒；内容结果等待主线程约 2774 / 2887 毫秒；首页构造约 1371 / 1447 毫秒；SDK READY 到门禁处理通知约 3948 / 3273 毫秒。流程开始到放行约 7.83 / 7.36 秒，均未触发兜底；阶段并行或互相包含，不能累加。对同进程重建首页进行主线程 CPU 采样，热点包括 `HomeScreen.createFilters` 一次创建 52 个标签，以及首次测量、布局、绘制；这是重建时的采样，不能视为完整冷启动各调用耗时的精确分解。此次修正完成结果被排队通知拖延的问题，SDK 同步开销和页面布局绘制成本仍然存在。

2026-12-10 解析性能排查：数据文件为 276,614 字节、99 道菜谱、616 个步骤，其中 595 个步骤图片有效。原构造过程反复进行 99 次 ID 正则校验及 694 次图片路径正则校验。现在用等价的 ASCII 字符校验代替重复正则编译，已校验 ID 拼出的封面路径、以及与本地预期值完全一致的步骤路径直接拼接原图片域名；所有原路径限制保留。增加 `catalog.parse.json.decode` 和 `catalog.parse.models.build` 两个子阶段，避免把 JSON 解码、对象构建和运行环境开销统称为解析。

同一荣耀手机上的独立 Android DEX 基准（无 APK 安装、无 SDK 初始化）中，原代码 JSON 解码约 3 毫秒、对象构建约 18–20 毫秒、再次完整解析约 21–23 毫秒；优化后对象构建约 2.6 毫秒、完整解析约 5.2 毫秒。这是独立进程对照，不能当作真实应用冷启动已经达到此耗时。原应用进程内重建首页曾测得约 1.2 秒，菜谱线程 CPU 采样显示明显的 ART 解释执行/方法信息处理成本，正则调用链约占四分之一；调用链占比有重叠，不能相加。后续同 APK 的代理对照见下文；不能只归因于文件大小或声称已消除全部延迟。

2026-12-10 SDK 冷启动排查：用户两次最新启动从 Activity 创建到首页绘制前约 5.31 / 5.44 秒，首帧提交约 298 / 299 毫秒，SDK 同步调用约 3356 / 3282 毫秒，首页数据绑定约 113 / 118 毫秒，均未触发 SDK 兜底。`simpleperf` 对已安装 Debug APK 的冷启动主线程采样，热点落在 `TTAdSdk.start` 的厂商内部初始化链，进程同时加载了 `code_cache/startup_agents/*-agent.so` 及 `.studio/instruments-*.jar`。

在同一手机、同一已安装 APK、相同的系统默认启动屏退出策略下，对调试代理做 A/B/A 对照：先正常启动（A），再临时移开代理缓存启动（B），恢复缓存后再次启动（A）。SDK 同步调用分别约 3206 / 1981 / 3083 毫秒；从 Activity 创建到首页绘制前分别约 5.20 / 3.29 / 5.05 秒。确认 Android Studio 启动代理是这轮耗时的重要影响因素；这些单机样本不能当作 Release 包耗时，也不能证明代理之外没有开销。对照后已恢复代理文件，未清除业务数据、未重新打包安装、未改变 SDK 主线程调用约定。官方也说明 [Debug 包有性能成本](https://developer.android.com/studio/profile/index.html)。评估启动性能需记录是否为 IDE 调试/热更新环境，不能把 IDE 环境的时间全部算作业务逻辑回归。

`sdk.invoke.config.built / sdk.invoke.init.return / sdk.invoke.start.return` 分别记录配置构建、`TTAdSdk.init` 和 `TTAdSdk.start` 同步调用的墙钟与本线程 CPU 时间。`sdk.start.callback` 记录从 start 调用到回调的总耗时和回调线程，该时间包含同步调用阶段及异步工作，不能与 `start.return` 相加。计时不改变 SDK 初始化、隐私或启动页放行规则。

## 临时广告展示 Demo（Debug）

`devDebug` / `prodDebug` 进入原生首页后显示可拖动的“广告 Demo”悬浮按钮，选择开屏 `105007996`、插屏 `105011512`、激励视频 `105010461` 或信息流 `105009592`，手动加载后自动展示。失败弹窗显示阶段、错误码、原始原因并支持复制；日志为 `tag:yuyong` 的 `[广告/Demo]`。

按用户确认，仅这个 Demo 绕过风控，仍要求 SDK 真实就绪；不改变全局风控结果和业务启动逻辑。代码集中在 `src/debug/java/gc/cp/jsj/ads/demo/`，按配置、会话、SDK 类型、展示 UI 分包。Release 不包含测试 Activity、四个代码位或风险绕过逻辑，也不申请系统悬浮窗权限。详细行为、超时和后续移除步骤见该目录的 README。

## Scheme 链接入口

各应用使用配置中的包名作为 Scheme。默认简食记为 `gc.cp.jsj://open`，例如：

```text
gc.cp.jsj://open?channel=honor_test&media=jrtt&attributionId=abc123
```

`launch/SchemeLaunchHandler` 独立处理参数解析，支持 URL 编码、空值和同名多值参数。`MainActivity` 在首次创建及 `onNewIntent()` 中接收链接，使用 `singleTop` 复用位于栈顶的页面。应用已在前台时再次打开链接，也会更新本次参数。Debug 包可在 Logcat 使用 `tag:yuyong` 查看 `scheme.uri` 和解析后的 `scheme.params`；Release 不输出这些日志。

入口参数快照传入 getconfig，同名多值参数取第一个值；appId=所选应用的 BUSINESS_APP_ID、oaId=实际 OAID 或空值始终由本地覆盖。外部参数不直接控制业务页面跳转。当前入口只要包含区分大小写的 `channel` 参数就跳过隐私弹窗（`channel=` 或仅 `channel` 也算携带），不写入“已同意协议”记录；不带该参数且没有同意记录时展示原有协议流程。弹窗显示期间再次收到带 `channel` 的链接，会关闭弹窗并继续启动。外部参数属于调用方输入，不能直接作为可信归因结果。同一进程内当前入口参数不变时复用配置、风控及上报任务；参数变化时复用 OAID，重新获取配置、初始化埋点并跑风控。新入口缺失的参数不会继承上一次链接；旧请求晚返回不会覆盖最新全局结果或混用归因。

可通过 ADB 测试（先安装新包）：

```bash
adb shell 'am start -W -a android.intent.action.VIEW -c android.intent.category.BROWSABLE -d "gc.cp.jsj://open?channel=honor_test&media=jrtt&attributionId=abc123" gc.cp.jsj'
```

## 荣耀 OAID 与启动配置

接入 [Android_CN_OAID 4.2.17](https://github.com/gzu-liyujiang/Android_CN_OAID/tree/4.2.17)，包含其荣耀及华为广告标识 SDK 依赖。`JsjApplication.onCreate()` 只创建服务，不获取 OAID 或发送启动请求。入口通过协议同意检查或携带 `channel` 后，由 `StartupCoordinator` 发起一次检测；切换前后台或旋转屏幕共享同一个检测结果。进程重新启动后重新检查入口条件，再获取 OAID。

- `oaid/HonorOaidClient.java`：限制为荣耀设备，调用厂商接口（兼容使用华为服务的老荣耀），10 秒超时，保证结果只交付一次；不调用 `register()` 或通用 `clientId`，不回退读取 IMEI、AndroidID、GUID 或谷歌广告标识。
- `oaid/OaidResult.java`：区分成功和失败，拒绝空值及全零值，保留 SDK 异常原因。
- `startup/StartupConfigLoader.java`：等待 OAID 后调用 getconfig，固定传入所选应用的 BUSINESS_APP_ID、oaId=原始 OAID 或空值，并传递本轮入口参数；当前入口不变时复用请求，参数变化重新获取配置。
- `startup/StartupCoordinator.java`：入口通过协议检查或携带 channel 后，启动 OAID → getconfig → 埋点初始化 → 风控 → 事件上报。OAID 每个进程只读取一次；SDK 客户端也在入口条件满足后才创建。
- `MainActivity.java`：负责页面和原有隐私协议流程，不包含 OAID 弹窗或配置网络请求。

非荣耀设备或 OAID 获取失败时使用空字符串。OAID 由 `DeviceSession` 在内存中共享给启动 getconfig 和显式 API 调用，不持久化设备标识；已移除库中用于其他设备标识的电话、存储、系统设置等权限。真机验证时在 Logcat 检查 getconfig 地址、参数、原始响应及解码结果。

## 原生内容模块

业务集中于 `feature/recipe/`，再按 `home`、`category`、`search`、`detail`、`health`、`profile`、`collection`、`history`、`shopping` 和 `agreement` 分包。`RecipeMainView` 管理四个 Tab、返回栈和页面状态；Tab 只在一级页面显示，二级页面隐藏 Tab 并使用独立返回栏，`MainActivity` 负责启动与隐私流程。`navigation/` 提供页面路由，`common/widget/` 提供通用控件与资源图片加载。

- `data/model/`：不可变菜谱、食材、步骤及本地用户状态。
- `data/repository/`：本地菜谱搜索、四类标签筛选及存储协调；菜谱文字保留本地快照。
- `data/local/`：应用私有 SQLite 数据库保存收藏、足迹、搜索历史和购物清单；SharedPreferences 保存 BMI 输入及当日饮水记录。无需存储权限。
- `assets/recipe/data.json`：99 道菜谱的本地文字快照，保留原有搜索、筛选、食材和步骤。图片相对路径通过 `data/remote/RecipeImageUrls` 映射到原网页的 `https://static.yuyongcompany.com/app/recipe/app-common-v10001/images/`，99 张封面和 595 张步骤图片均通过 HTTPS 按需加载，不再随包携带图片文件。
- `data/remote/RecipeImageStore`：负责图片下载和应用私有缓存目录中的 64 MiB 磁盘缓存，限制超时、图片大小和跳转目标，按最近访问清理；无需存储权限。与业务 API 客户端分离，不附加 OAID、鉴权串等业务请求头。
- `res/layout/recipe_*.xml` 与 `res/values/recipe.xml`：原生布局、文案和配色。参照原网页的橙色渐变头部、双列菜谱图片卡片及「我的」菜单；分类按标签／功效／营养／人群切换，每次只显示一组，默认预览 8 个标签，可展开／收起，各组展开状态分别保存；`RecipeSearchBar` 提供搜索图标、输入框与提交操作，`FlowLayout` 管理标签换行及间距。

所有数据库读写在同一后台队列按顺序执行，保存时只在主线程复制状态，JSON 编码与写库在后台完成，避免页面重建时读到前一页面尚未保存的旧值。图片由 `common/widget/RecipeImageLoader` 在两个后台线程中按需下载、按尺寸解码，并使用 8 MiB 内存缓存；同一图片的在途请求合并，复用行中失效的排队请求跳过，步骤图片只在滚入可视区域后加载。四个一级 Tab 首次访问时创建，随后复用同一页面，退出时统一释放；健康工具面板和详情步骤按需创建。列表复用行视图；导航保存筛选、分组展开状态、搜索草稿、滚动位置及详情中的食材勾选状态。饮水记录按完整年月日归零，不申请通知权限，也不安排后台提醒。

协议链接统一由 `agreement/AgreementLinks` 生成，隐私弹窗内也通过非导出的 `AgreementActivity` 阅读。浏览协议本身不会启动 OAID 或业务请求。原生页面路径以 `/recipe/` 开头传给现有 Tracker，通用埋点入口和风险上报协议保持不变。

本地验证（不会生成 APK，也不会请求真实业务后台）：

```bash
./gradlew :app:testDevDebugUnitTest :app:testProdDebugUnitTest :app:lintDevDebug :app:compileProdReleaseJavaWithJavac
```

纯 Java 测试覆盖离线资源完整性、搜索筛选、收藏/历史/清单状态和健康工具。Robolectric 测试覆盖 Android 9/14 上的原生导航、页面状态恢复、SQLite 持久化以及协议 WebView；首次运行需要下载测试框架和 Android 测试运行时。

## 在 Android Studio 打包

新增多应用、按类型批量构建、统一覆盖版本及版本文件名导出，完整命令见 [打包说明](PACKAGING.md)。默认选择 `jsj`；Android Studio 可运行 `./scripts/switch-app.sh`，输入序号选择应用后执行 Gradle Sync，再点击 Run。

根目录的 `keystore.properties` 保存本机签名信息，并已被 Git 忽略。首次配置可复制 `keystore.properties.example`，填入密钥库密码和私钥密码，再进行 Gradle 同步。

`app/build.gradle` 按 `appKey` 读取 `apps/<appKey>/app.json`，设置包名并按 signingKey 选择对应签名配置。当前 `gc.cp.jsj` 的 Release 使用 `sign/jsj.keystore`，别名为 `__uni__8af033f`；Debug 同样使用该应用配置指定的签名。通过 Gradle 的 `:app:assembleProdRelease` 任务可生成签名正式包；签名配置缺失会直接提示错误。本地配置可以同时保存多个包名的签名信息，密码不要填写到 Gradle 或示例文件中。

`prodDebug` 使用生产接口和所选应用签名，保留 Debug 日志；`prodRelease` 使用生产接口和上述正式签名。`devRelease` 继续禁用。

1. 解压项目，在 Android Studio 选择 **Open**，打开含有 `settings.gradle` 的目录。
2. 使用 Android Studio 自带的 Gradle JDK（JDK 17–25 均可），在 SDK Manager 安装 Android 17（API 37）平台和 Android SDK Build-Tools 36.0.0。
3. 等待 Gradle 同步后，选中 `app` 运行配置即可在模拟器或设备上运行。在“构建变体 / Build Variants”选择 `devDebug`（测试后台）或 `prodDebug`（正式后台），再点击运行。命令和产物路径见下表。

最低支持 Android 9。菜谱文字、搜索、收藏、足迹及购物清单仍在本地运行；图片需要联网，已缓存图片可复用，未缓存或加载失败时保留占位图。移除的 694 张包内 WebP 共约 58.19 MiB。协议文档仍需要联网；OAID、启动配置、风控与埋点仍按原有启动流程运行。项目不依赖 DCloud SDK，也不需要 AppKey。旧网页的 localStorage 数据不会自动迁移到新的原生数据库。

如果设备已安装包名同为 `gc.cp.jsj`、签名不同的旧测试 APK，Android 要求先卸载旧测试包才能安装本版。卸载会清除旧测试包的本地数据。


## API 模块与环境配置

业务 appid 统一从 `BuildConfig.BUSINESS_APP_ID` 读取，包名从所选应用的配置读取；默认简食记为 `6007 / gc.cp.jsj`，其他应用见 PACKAGING.md 对照表。原生内容模块不发起菜谱文字接口请求，仅通过 HTTPS 获取静态图片。

| 构建变体 | 环境 | 命令 | APK 路径 |
| --- | --- | --- | --- |
| devDebug | 测试，业务体明文 | `./gradlew :app:assembleDevDebug` | `app/build/apps/jsj/outputs/apk/dev/debug/app-dev-debug.apk` |
| prodDebug | 正式，使用正式编解码协议 | `./gradlew :app:assembleProdDebug` | `app/build/apps/jsj/outputs/apk/prod/debug/app-prod-debug.apk` |
| prodRelease | 正式，Release | `./gradlew :app:assembleProdRelease` | `app/build/apps/jsj/outputs/apk/prod/release/app-prod-release.apk` |

prodRelease 已通过本地配置绑定正式签名，生成的 APK 无需再次手动签名。Android Gradle 保留了以 test 开头的 flavor 名称，因此测试 flavor 命名为 dev；devRelease 已禁用。两个 Debug 变体沿用相同包名和所选应用签名，安装时互相覆盖；环境缓存通过独立 key 隔离。

prodRelease 开启 R8 代码裁剪、混淆和资源裁剪（`minifyEnabled` / `shrinkResources`）；Debug 不启用。广告 SDK 的 consumer rules 与 `app/ads-proguard-rules.pro` 共同保留动态加载入口，`app/src/release/res/raw/jsj_ads_keep.xml` 补充官方 GroMore 资源白名单和优量汇、百度插件使用的资源；升级 SDK 时需要一起核对。每次发布请连同 APK 保存 `app/build/apps/jsj/outputs/mapping/prodRelease/mapping.txt`，用于还原崩溃堆栈。真机回归需覆盖 OAID、启动风控、开屏及其他广告的加载、展示和下载流程。

环境在编译期固定，不从 storage 或运行时开关单独替换域名。`ApiEnvironment` 与 `ApiEndpoint` 一起决定域名、方法、路径、请求处理和响应处理；`prodDebug` 与 `prodRelease` 的协议相同，不能依据 `BuildConfig.DEBUG` 选择是否加密。

| 方法 | 测试环境路径 / 方法 | 正式环境路径 / 方法 | 正式请求 / 响应 |
| --- | --- | --- | --- |
| getAdnConfig | GET agg/apiApp/adnConfig | POST agg/apiCompress/adnConfig | GZIP 自定义编码 / 同样解码 |
| getconfig | GET agg/apiAppTest/config | POST agg/api/commonConfig | AES / AES |
| getadInfoList | POST agg/adPosTest/adInfoList | POST agg/adPos/adList | AES / AES |
| reqAdTracking | POST api/log/adTracking | POST api/log/adCompressTracking | GZIP 自定义编码 / 普通业务响应 |
| reqEventTracking | POST api/log/eventTracking | POST api/log/eventCompressTracking | GZIP 自定义编码 / 普通业务响应 |

前三个接口使用 aggHost：测试 `http://agg.test.yuyongcompany.com/`，正式 `http://agg.yuyongcompany.com/`。埋点使用 trackingHost：测试 `http://hap-api.test.yuyongcompany.com/`，正式 `http://hap-api.yuyongcompany.com/`。每个 flavor 的网络安全配置仅放行本环境的这两个 HTTP 域名，其他明文流量默认禁止。

### 按功能组织代码

- `JsjApplication`：创建进程级服务，入口条件满足后才由页面启动 OAID 流程。
- `AppServices`：创建、组合进程级服务，通过 `AppServices.from(context)` 获取。
- `config/ApiEnvironment`：环境与域名。
- `device/DeviceSession`：OAID 结果、真实小写品牌与型号；请求异步等待 OAID 完成后发出，失败使用空值。
- `oaid/`：荣耀 SDK 读取与结果模型。
- `startup/StartupConfigLoader`：OAID 完成后的启动配置加载，保留请求 future 供后续业务使用。
- `startup/StartupCoordinator`：通过入口检查后启动 OAID 和配置/风控流程，OAID 在进程内复用。
- `tracking/`：基础参数、归因快照、通用事件及广告批次传输入口；`ads/tracking/` 负责广告 1～5 的生命周期、开关和去重。
- `attribution/`：独立的归因 ID 持久化、服务端覆盖和本地回退，按环境及 appId 隔离。
- `risk/`：全局状态、顺序规则、SIM/固定包名检测、结果上报与调试日志。
- `api/ApiEndpoint`：五个接口各自的路由及编解码契约。
- `api/AggApi`：接收三个聚合接口的 JSONObject 参数。
- `api/EventTrackingApi`：广告及普通事件各自独立的 JSONArray 传输入口；风控使用普通事件接口。
- `network/`：HTTP 传输、请求头、JSON/业务响应解析、异步请求、错误分类。
- `crypto/`：AES、GZIP 自定义编码及沿用的协议常量。
- `cache/AdnConfigRepository`：可选的 ADN 配置缓存，24 小时有效，命中立即返回并后台刷新，相同 key 的在途请求复用。

缓存 key 包含环境、appid、真实品牌和完整请求参数的 SHA-256；仅缓存成功响应，不缓存错误或空数据。`aggApi.getAdnConfig` 始终请求网络，需要参考项目缓存行为时使用 `adnConfigRepository.getAdnConfig`。其余接口的完整响应不做磁盘缓存；getconfig 中的 attributionId 字段独立持久化，当前入口配置请求仅在进程内去重。埋点不自动重试，避免重复上报。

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

入口通过协议同意检查或携带 channel 后自动调用 getconfig，参数为本轮入口参数加 `{ "appId": BuildConfig.BUSINESS_APP_ID, "oaId": "获取到的 OAID 或空字符串" }`，随后初始化埋点、执行风控并上报结果事件。getAdnConfig、getadInfoList 和 reqAdTracking 仍由业务侧显式调用。接口层会快照调用时的 JSONObject / JSONArray，调用方随后修改原对象不会改变在途请求。网络回调在后台处理，UI 更新需要切回主线程。异常通过 CompletableFuture 返回，可沿 cause 链找到 `ApiException`，按 `HTTP`、`TRANSPORT`、`BUSINESS`、`PROTOCOL` 分类处理。

### 请求头和编解码

所有接口统一携带 `Content-Type: application/json`、`device-id`、`authorization`、`appid`、`appversion`、`model`、`brand`。device-id 使用原始 OAID 或空字符串，brand 是真实品牌的小写值。authorization 沿用 `MD5(appid + "-" + 固定鉴权串 + deviceId)`，空设备 ID 仍计算 MD5；没有 Bearer 前缀。协议常量集中在 `crypto/ProtocolSecrets`，不写入日志。

AES 沿用 128 位原始 UTF-8 密钥、CBC、PKCS7（Java 对 AES 使用 PKCS5Padding 等价）、随机 16 位英文字母 IV。发送 `Base64(密文) + IV`，再包装成 `{ "data": "..." }`。GZIP 协议使用 UTF-8、GZIP、自定义 64 字符字典及逐位置偏移，同样包装在 data 字段中；不是标准 Base64，也不是 AES。

响应先校验 HTTP 状态，再解析 code/status 外层，随后按接口解码 data/content。支持 boolean status 或数值 0/1，以及 code=0；编码接口兼容直接返回密文字符串。事件及广告埋点接口兼容 HTTP 成功状态下返回纯文本 `ok`（忽略首尾空白），表示该批上报已接收；配置接口仍严格解析。业务错误、坏密文、坏压缩数据等通过异常返回，不返回 null 冒充成功。网络连接和读取超时各为 15 秒。Debug 包使用下面的 getconfig 调试日志；Release 包不输出这些诊断数据，所有包都不记录鉴权头或协议密钥。

### 验证

```bash
./gradlew :app:testDevDebugUnitTest :app:testProdDebugUnitTest
./gradlew :app:lintDevDebug :app:lintProdDebug
```

协议测试使用合成设备数据和假的 HTTP 传输，覆盖 10 组环境/接口组合、请求头、空 OAID、异步等待、请求快照、GET 编码和错误分类。`app/src/test/resources/crypto-reference.json` 是参考项目原始 JavaScript 编解码函数生成的独立密文样本，用于检查 Java 实现跨语言兼容性。测试不会请求真实后台，也不会向正式环境写入埋点。


### 统一日志与接口诊断

在 Android Studio 的 Logcat 中选择当前应用，输入过滤条件 `tag:yuyong`，或在终端运行 `adb logcat -s yuyong`。

每轮入口通过检查后，复用或获取 OAID，再发起 getconfig；当前入口不变时复用任务。日志按以下标签输出：

- `startup.oaid.status`、`startup.oaid.reason`：OAID 获取状态，失败时打印 SDK 具体原因。
- `getconfig request.method`：当前环境实际的 GET / POST 方法。
- `getconfig request.url`：真实请求地址；测试环境 GET 会包含已经 URL 编码的查询参数。
- `getconfig request.params`：加密前的 JSON，包含 appId、oaId 和本轮入口参数。
- `getconfig request.body`：POST 的实际请求体；prodDebug 中为包装后的 AES 密文。
- `getconfig response.httpStatus`：HTTP 状态码。
- `getconfig response.raw`：服务器原始响应。
- `getconfig response.result`：已解析外层且完成解密的业务返回结果。
- `getconfig error`：失败分类、状态码/业务码和底层异常原因。

长内容分段打印并标注序号，避免 Logcat 截断中文或响应结果。以上日志仅在 devDebug / prodDebug 开启；新增 eventTracking 使用相同标签记录事件请求、响应和异常。prodRelease 不启用请求诊断。网络失败不会自动重试，也不会弹出结果窗口，页面继续原有启动流程。

## 事件埋点与风控

入口条件满足 → 获取/复用 OAID → getconfig → 保存/选择服务端或本地归因 → 初始化本轮埋点基础参数 → 黑白名单 → 归因 → IP → SIM → 15 个风险包 → 上报一次结果事件。风控在后台执行，不阻塞业务页面；当前通过全局结果供后续广告模块使用，不主动退出或重定向页面。

默认规则集中在 `risk/RiskPolicy.java` 和 `risk/RiskEngine.java`：

- 接口或本地 attributionId 为 `test-fail` 时直接判黑名单失败，黑名单优先；接口返回黑名单值也会覆盖缓存，后续缺少归因时仍不放行，直到接口返回新的有效归因覆盖它；接口 isDebugWhite 为 true/1/字符串 true 或 1 时直接通过。两种情况均不查询 SIM 或应用安装情况，但会初始化埋点并上报结果。
- 普通用户优先使用接口返回的有效 attributionId，并覆盖本地缓存；接口未提供有效值时使用本地 attributionId，两者都没有才判定没有归因。null、空白和未替换的宏占位符均视为缺失，不覆盖有效缓存。链接中的同名参数只传给接口，不直接作为可信归因。
- 接口 ip 为数字 1 或字符串 1 才通过。按归因、IP、SIM、固定包名的顺序执行，遇到失败即停止。
- 双卡任一明确有卡即通过；PIN/PUK 锁定也属于有卡。只有所有逻辑卡槽均明确 ABSENT 才判为机器人；UNKNOWN、NOT_READY、无电话服务或查询异常单独记为检测失败，不冒充无卡。
- 风险包命中任意一个即失败并记录包名。包名查询异常默认判失败；未安装通过。仅检查指定包名，没有申请 QUERY_ALL_PACKAGES 或电话权限。
- 配置请求失败或配置类型错误时，全局状态为失败，使用已知基础参数上报失败原因，不执行四项检测。
- 上报使用普通事件 `riskControl-ad`，eventResult 为字符串 1/0，eventReason 为中文原因数组的 JSON 字符串（例如 `["没有归因：attributionId 无有效值"]`），错误码单独保留在全局 decision.code 和调试日志中，附带毫秒耗时 ut；包名命中时增加 appPackage。上报失败独立记录，不改变已经作出的风控决定，不自动重试。

归因缓存在应用私有 SharedPreferences `attribution_cache` 中，key 包含测试/正式环境及业务 appId，不申请存储权限。只保存 ID，不缓存整个配置响应，不设置过期时间；重启应用后仍保留，清除应用数据或卸载后删除。服务端有效新 ID 即使后续 IP、SIM 或包检测失败，也会覆盖旧 ID。存储写入在风控工作线程完成；写入失败会记录异常，并在当前进程保留新值，避免重新使用旧成功归因掩盖本轮已返回的黑名单。

本地归因只补足归因步骤，后续 IP、SIM 和风险包检查照常执行。配置请求失败时，即使有本地归因仍按 CONFIG_ERROR 失败；此时仅使用本地 ID 补充失败事件的已知基础信息。过期轮次的晚到响应可以上报自己的结果，但不会覆盖当前缓存。

最终风控通过且使用了本地归因时，eventReason 明确附加 `本次使用本地 attributionId=实际ID`，adverClickId 和 attributionId 使用该本地值。公共参数不再生成 extra，也不透传入口中的 extra；归因仍使用独立字段。内部全局 decision 同时记录 attributionId 与 usedLocalAttribution；新接口归因覆盖后，来源切换回 SERVER，不再标记使用本地归因。

黑名单优先、检测异常不通过以及新入口变化后刷新，是本次落地的默认边界策略；后续业务确认变化时在集中策略处调整。当前不会迁移参考项目的时间戳放行、来源黑名单、微信/支付宝检测或广告心跳。

全局读取（先取一次快照，避免跨线程读取到不同轮次）：

```java
RiskState state = AppServices.from(context).risk.result;
// state.status: NOT_STARTED / CHECKING / PASSED / FAILED
// state.passed: null=尚未完成，true=通过，false=不通过
boolean passed = Boolean.TRUE.equals(state.passed);
// state.decision: code、reason、matchedPackage（完成后才非空）
// state.decision.attributionId: 本轮实际使用的归因 ID
// state.decision.usedLocalAttribution: 是否使用本地归因
// state.reporting: NOT_STARTED / PENDING / SUCCEEDED / FAILED
// state.reportingError: 上报失败原因，与风控失败原因分开
```

通用事件入口在埋点初始化后可调用，支持 JSONObject 单事件或 JSONArray 批量事件；返回 CompletableFuture，调用方处理成功或异常。Tracker 的 eventSwitch 保留接口配置值，但与参考 tracker.js 的通用 eventTrack 一致，不使用该开关屏蔽风控上报。

```java
AppServices services = AppServices.from(context);
JSONObject event = new JSONObject()
        .put("event", "custom-action")
        .put("eventResult", "1")
        .put("eventReason", "业务描述");
services.tracker.eventTrack(event).whenComplete((response, error) -> {
    // 网络回调不保证在主线程。
});
JSONObject base = services.tracker.initBaseParam();
```

基础字段沿用参考项目：appId、brand、model、originalBrand、make、appVer、oaid、singleStart、channel、media、adverClickId、campaignName/campaignId、planName/planId/planKey、creativeId、unionSite、pos、startTs/endTs/clientTime 等；不再自动生成包含配置/归因的 extra。Android 中 originalBrand 使用真实小写品牌，packageName 为本轮启动的来源包名（未知为空字符串），versionCode 为带 Android 前缀的系统版本字符串（例如 "Android 14"，版本部分来自 Build.VERSION.RELEASE），platform 为 android，快应用专有 city 留空。单进程 singleStart 复用；通用事件 pos 随页面路径更新，风控结果固定本轮入口标识。本轮选中的服务端/本地归因覆盖链接归因；jrtt 缺少归因时仅使用原链接推广字段补充计划信息，不伪造归因 ID。

广告业务埋点由 `ads/tracking/AdTracker` 创建单轮 `AdTrackingContext`：1 请求、2 返回、3 实际曝光、4 实际点击、5 异常。1/2 沿用 tracker.js 的 event_switch 真值判断（建议配置数值 0/1），3/4/5 不受该开关限制。每次加载生成独立 exposureId/sessionId，冻结来源、页面和归因；请求、返回、曝光、点击、异常各最多上报一次。重复点击不重复上报；正常关闭和销毁不上报异常，迟到回调被忽略。请求/加载失败（含尚未加载成功时的超时）只上报返回失败（2），不报 5；明确进入渲染、尝试展示或播放后发生的失败/超时才上报异常（5）。仅等待缓存不算尝试曝光，渲染失败回调即使先于加载成功回调到达也只报 5，不补造返回失败。2/5 失败 eventResult=0，eventReason 为包含阶段、code 和原始报错信息的普通文本，不再封装旧的 errCode/errMsg JSON。2 的 adResponseTime 为请求耗时，4 为曝光到点击间隔，均为单调时钟毫秒。

广告事件沿用 reqAdTracking 的测试明文/正式压缩编码协议，异步提交，不等待 HTTP 完成，也不因埋点失败改变广告展示。adnCode 始终是本次加载使用的聚合代码位，SDK eCPM 可用时原值上报 price，单位为分/千次曝光，不做除以 100 或 1000 的换算；例如 price=2500 表示 eCPM=25 元/千次曝光。广告源名称映射后，以 JSON 数字上报 advId；加载阶段读取 getBestEcpm，曝光阶段改用 getShowEcpm，点击与后续异常沿用实际曝光来源。请求阶段尚无广告源、SDK 未返回或名称未知时不传 advId；不使用手机品牌或链接参数代替。映射保存在 `ads/tracking/AdSourceCode`：huawei=1、honor=2、xiaomi=3、oppo=4、vivo=5（厂商预留），ylh/gdt=6、baidu=7、pangle/csj=9、ks/kuaishou=10；8 暂不分配。正式启动开屏及四类 Demo 共用此规则。暂不发送 sourceId/adnId/adPos/flowId/adType/scene/appPackage。正式启动开屏不带 extra；临时 Demo 四种广告均带字符串 extra=`{"adDemo":true}`。SDK 内部自动上报保持 SDK 自身行为。Debug 使用 `tag:yuyong` 的 `[接口/广告埋点] adTracking` 检查地址、明文参数、编码请求体、返回结果及异常。

来源包名由 `launch/LaunchSourceResolver` 尝试获取：Android 15+ 优先使用 ComponentCaller；首次启动在 Android 14+ 再尝试 getLaunchedFromPackage，然后尝试 getCallingPackage，最后从 android-app 格式的 getReferrer 取包名。getLaunchedFromPackage 也需要满足调用方身份共享等系统条件，并不保证返回值。再次拉起时在 setIntent 后同步读取本次 caller/referrer，不沿用初次启动的 getLaunchedFromPackage/getCallingPackage。来源随本轮埋点快照固定，旋转屏幕保留本次来源；无法获取时传空字符串，不用当前应用包名替代，也不信任链接里的 packageName 参数。来源变化而链接参数不变时，新建风控/埋点上下文，但复用当前配置请求。Referrer 可能被调用方伪造，仅用于来源统计，不能当作安全认证。无需新增权限。应用版本仍通过 appVer 上报。

所有项目自有日志统一使用固定 tag `yuyong`，与应用包名无关。统一入口为 `logging/AppLog`，新日志也通过该类输出。Android Studio 使用 `tag:yuyong`，命令行使用 `adb logcat -s yuyong`。消息前缀按类别区分：`[入口/Scheme]` 链接与参数、`[入口/来源]` 每条来源 API 的原始值/异常和最终包名、`[启动/隐私]` 入口判断、`[设备/OAID]` OAID 结果、`[接口/万能配置]` getconfig、`[接口/事件埋点]` eventTracking、`[埋点/初始化]` tracker.init、`[归因/缓存]` 实际归因、来源（SERVER/LOCAL/NONE）、缓存是否更新及存储异常、`[风控/流程]` 全局状态与上报结果、`[网页/加载]` 网页加载异常；`[菜谱/图片]` 图片下载或解码失败的 URL 和原因。每条日志还包含具体操作名称和分段序号，多行异常和长内容的每一段都会保留类别，避免 Logcat 截断。统一保留 Debug 输出、Release 关闭的规则。

输出示例（tag 均为 yuyong）：

```text
[启动/隐私] startup.gate [1] = hasChannel=true savedConsent=false ...
[设备/OAID] startup.oaid.status [1] = success
[接口/万能配置] getconfig request.url [1] = ...
[接口/事件埋点] eventTracking response.raw [1] = ok
[风控/流程] risk.state [1] = round=1 status=PASSED passed=true ...
```


离线测试覆盖顺序短路、黑白名单、双卡及未知状态、15 个包与 Manifest 对齐、配置失败、上报失败、入口去重、外部参数覆盖保护，以及旧请求晚到时全局结果与事件归因隔离。测试不发送真实事件，也不生成或安装 APK。

## 风控包名清单

2026-12-07 用户指定以下 15 个包名，用于后续本机应用安装情况的风控检测。清单已接入固定包名检测，并在 Manifest 的 queries 中声明可见性；与启动来源包名黑名单分别处理。

```text
com.heytap.ocsp.client
com.teamtalk.im
kim.kuaishou.com
com.ss.android.lark.kami
com.huawei.welink
com.bytedance.ad.deliver
com.baidu.fengchao.ui
com.bytedance.ad.videotool
com.ss.android.lark
com.baidu.hi
com.hihonor.adreview
com.yiqixie.kem
com.iknow.client
com.vivojsft.vmail
cn.jb321.android.jbzs
```

用户消息中的 `com.iknow\.client` 按字面包名记录为 `com.iknow.client`，不包含反斜杠。

Debug 下 `[菜谱/本地] page.show` 日志包含 `page`、`reused` 和 `createAndAttachMs`，用于区分页面首次创建和复用开销；该耗时不包含随后测量、布局、绘制，也不等同于帧率。
