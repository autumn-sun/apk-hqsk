# 临时广告展示 Demo

菜单额外提供“官方预览工具”。先将项目根目录 `gradle.properties` 的 `gromorePreview` 改为 true，同步 Gradle 并重新运行 Debug 包；再点击“官方预览工具”，选择“广告预览与接入检查”或“GroMore 逐代码位测试”。后台仍需申请“SDK预览工具加白”权限，并在官方工具中开启全局广告预览模式。开关默认 false；SDK 未 READY 时入口只显示状态，不自行初始化 SDK。

官方工具来自配套 `tools-release.aar`，仅以 debugImplementation 引入；入口放在同级 `ads/preview/`，Release 不含工具代码或组件。预览开关关闭时，工具 Provider 也禁用。启用预览的调试构建中，本项目广告埋点 extra 标记 `{"adPreview":true}`；本 Demo 同时保留 `adDemo=true`。标记覆盖该测试构建的所有业务广告，即使工具内部的全局预览开关尚未开启。官方工具内部的测试请求不经过本项目 AdTracker。

只属于 `devDebug` / `prodDebug`。`src/release` 只有同名空入口，正式版本不包含此目录、测试 Activity 或风控绕过。正式启动开屏位于 `src/main` 的 `ads/splash/`。

进入原生首页后，右下角、底部 Tab 上方出现橙色“广告 Demo”按钮；按实际 Tab 高度和系统 Insets 避让，可拖动调整位置。点击打开 Debug XML 布局的圆角底部卡片，菜单一行对应 `config.adConfig.placements` 中的一个位置，显示位置名称、广告类型标签、代码位和可用状态，并额外保留 GroMore 官方工具入口。每次打开重新读取当前配置，不再按固定广告类型生成多个按钮。切换其他 Tab 或进入二级页面时隐藏入口。使用应用内 View，不申请系统悬浮窗权限。

支持的 type 与 SDK API：

| type | 显示类型 | SDK API |
| --- | --- | --- |
| splash | 开屏 | loadSplashAd，等渲染成功再挂载 SDK 视图 |
| interstitial | 插屏 | loadFullScreenVideoAd |
| reward | 激励视频 | loadRewardVideoAd |
| feed | 信息流 | loadFeedAd，支持模板和原生素材 |

菜单来自配置而非上表的固定行数。例如当前 `launchSplash` 和 `tabSwitch` 配成开屏和激励时，只出现这两个广告位和官方工具；后台增加其他受支持类型的位置会自动显示，包括多个同类型的位置。关闭、代码位无效或类型不支持的位置仍列出原因，点击不请求 SDK。总开关关闭时所有位置都不可请求；没有配置时显示空态，官方工具入口仍保留。只有标准 launchSplash 兼容省略 type。当前正式业务依旧只消费 launchSplash/tabSwitch，动态 Demo 菜单不会增加正式业务展示位置。

选择位置后通过 EXTRA_SCENE 传入展示页，从当前配置确定实际类型，并将同一 scene 贯穿代码位读取、SDK 请求和 adPosName 埋点；不使用广告类型的默认场景替代。同类型多位置可以分别测试；页面内重试若类型已改变则提示返回重选，避免使用不匹配的代码位。SDK AppId 沿用 5944950。

## 结构

- `AdDemoEntry`：首页悬浮按钮、拖动和类型选择。
- `config/`：广告类型及动态位置行模型，代码位来自正式广告配置存储。
- `core/`：单次加载/展示的状态、前后台处理、重复回调保护、超时和释放。
- `gromore/`：开屏/信息流测试封装；插屏、激励委托 `src/main` 中的正式 SDK 实现。
- `ui/`：AdDemoPicker 卡片菜单、独立展示 Activity、错误详情、信息流原生视图及临时图片加载；菜单、行和悬浮按钮布局位于 src/debug/res/layout/ad_demo_*.xml。

## 行为

按用户明确选择，**仅这个 Demo 允许绕过风控**。正常业务的风控状态、归因、埋点和启动条件保持原有流程，不写入假的通过结果。Demo 仍要求 SDK 真实就绪，不自行调用 init/start，也不提前到隐私入口之前请求广告。

点击后才请求，不自动预加载。加载后等待缓存/渲染就绪；插屏和激励视频只发出一次展示调用。应用在后台时延后展示，返回前台后继续；已展示的广告不因恢复而重复弹出。Activity 恢复不自动再请求一次真实广告，由用户点击“重新加载”开始新尝试。

开屏使用独立的全屏布局 `ui/SplashDemoLayout`：容器铺满窗口，隐藏状态栏和导航栏，允许延伸到刘海区域，不给广告容器加系统栏内边距。请求在布局完成后读取容器的实际像素尺寸，并将同一尺寸换算为 dp 提供给模板参数。调试说明、按钮和日志作为独立浮层，在请求展示前隐藏；关闭或失败后恢复，不占用广告高度，也不遮挡 SDK 的跳过、关闭和点击区域。`[广告/Demo]` 日志会记录开屏容器宽高。

页面显示加载、就绪、展示、点击、关闭及激励回调；激励只显示 SDK 回调，不发放业务奖励。SDK 自身的广告曝光与点击仍由 SDK 处理，原生信息流按官方示例注册交互视图。Demo 同时接入公共 `ads/tracking/` 的业务广告埋点 1～5，单轮返回/曝光/点击/异常去重，重复点击只报一次。请求失败只报 2，进入渲染/展示/播放阶段后发生的失败才报 5，二者不会因一次加载失败同时上报。extra 仅标识 `{"adDemo":true}`，不包含万能配置或归因副本；adnCode 使用本次加载的聚合代码位。请求/返回受 event_switch 控制，曝光/点击/异常不受该开关限制。保留 `[广告/Demo]` 界面日志，业务上报通过 `tag:yuyong` 的 `[接口/广告埋点] adTracking` 查看。

失败弹窗显示类型、代码位、阶段、错误码和 SDK 原始原因，可以复制详情；请求开启 `show_adn_load_error_detail`，SDK 返回时保留各广告源错误信息。错误未给出详情时明确说明，不推断为某个广告源配置错误。加载/缓存/渲染超过 30 秒无结果，或调用展示后 10 秒无展示回调，会使用 Demo 自己的负数错误码提示；SDK 自身的超时可能更早返回。开屏传入 SDK 的超时为 5 秒，与业务启动等待 SDK 的 5 秒是两件独立的事。

退出、重试、失败和关闭均清理资源，迟到的广告对象会销毁，旧回调不能覆盖新尝试。原生信息流展示 SDK 媒体视图、图标/图片、广告标识和 SDK 返回的应用合规信息；图片用无业务请求头的临时下载器，不写磁盘，单张最多 4 MiB，并限制超时和解码尺寸。网络安全与权限策略沿用应用现有配置。

## 后续移除

删除本目录、`src/testDebug/java/gc/cp/jsj/ads/demo/`、`src/release/java/gc/cp/jsj/ads/demo/` 和 `src/debug/AndroidManifest.xml` 中的 Demo Activity，再移除 `MainActivity` 的 `AdDemoEntry` 引入、字段、挂载/页面可见性/Insets/释放调用，以及 `ADS_DEMO` 日志分类即可。正式 SDK 的 `ads/config、core、gromore、privacy` 保持独立。

自动化验证使用 SDK 回调替身，不请求真实广告或点击真实广告。实际填充、后台配置以及各广告源的展示效果仍需在真机手动验证。
