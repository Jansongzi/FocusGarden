# 松时

Android 本地专注工具，支持 Android 8.1（API 27）及更高版本。产品定位聚焦**自律模式（正计时/倒计时）+ 正向行为克制兑换 + 主动奖励消耗**。构建版本以 `version.properties` 为准。

前端交接从 [界面入口与联调说明](AGENTS.md) 开始。[界面参照](design/README.md) 提供 Android 15 模拟器界面截图。

## 核心机制

1. **六档时间获取模式与卡片进阶体制**：
   - **六种模式**：提供**松弛模式（1:1）**、**简单模式（2:1）**、**适中模式（3:1，默认）**、**学霸模式（4:1）**，以及卡片解锁的**放纵模式（1:2）**和**躺平模式（全天免限）**；「时间获取模式与上限」保持精简模式列表与每日上限设置，若持有放纵/躺平卡可直接开启，未持有则引导前往**时间商店**获取。
   - **卡片兑换、躺平冻结果实与回退机制**：四档正常模式之间**每天限切换 1 次**且常规消耗 **30 分钟**自由时间；**放纵卡**支持在时间商店内双轨获取——常规模式下累计达成 **3 个达标日**可解锁 **1 个放纵卡宝箱**。每个逻辑日（04:00 换日）须在无障碍服务运行、使用量统计、防冲动卸载及「自律中防关闭设置」开启且系统设置在全局白名单外时，累计新获得 **60 分钟可用时长**。也可通过 **20 小时（1200 分钟）分期投入**累计兑换（最多囤积 **5 张**）；商店内可视化 2→1 合成台消耗 **2 张放纵卡**可合成 **1 张躺平卡**（最多囤积 **2 张**，支持跳过动效与系统减少动态效果）。使用放纵卡（1:2）后于次日凌晨 04:00 自动恢复正常模式；开启**躺平模式**后**当日无法再兑换或领取任何时间**、首页时间储蓄罐保持原时长冻结（不可存取）且卡片变为**紫色渐变卡**、可用时长实时显示**距离明日凌晨 04:00 重置倒计时（HH:MM:SS）**，在商店/背包主动消费仅消耗储蓄时间，次日 04:00 跨过放纵自动恢复上一正常模式。
   - **时间商店「时光杂货铺」与背包仓库**（[TimeShopUi](app/src/main/java/com/focusgarden/app/TimeShopUi.java)、[ShopCatalog](app/src/main/java/com/focusgarden/app/ShopCatalog.java)）：奶油白（`#FAF7F1`/`#FFFCF6`）与深色双主题开放式木质隔板货架，包含**道具**（`储蓄扩容卡` 60m 将储蓄罐上限从初始 `15 分钟` 逐级永久扩充至最高 `120 分钟`）、**放纵卡 20h 分期 / 3 天宝箱 / 2→1 躺平合成**、**个性化外观**（6 款小猪皮肤、4 款水波色彩、3 款兑换粒子动效，购买后在首页与兑换页即时生效）及**壁挂心愿单与心愿兑换券**（自定义纸质风格与可否重复兑换，兑换后生成心愿券并在**背包仓库**统一使用、装备或核销）。
   - **独立「兑换」标签页、时间兑换券与游戏式立体交互**（[RedeemUi](app/src/main/java/com/focusgarden/app/RedeemUi.java)）：采用冷灰底 `#F3F5F9`、顶部浅蓝时间兑换券（`#E6EEFC`、居中虚线与两侧半圆票券缺口、金色时间币插画与金色 `#F3D184`/`#C99D4C` 一键兑换立体按钮，汇总当前所有待领行为）；6 项卡片（应用、自律模式、早睡挑战、待办、戒断挑战、步数）采用紧凑 Accordion 折叠布局（持久化折叠状态并支持「全部展开 / 全部收起」与 250ms 高度+箭头旋转动画），右侧为蓝色 `#3278F6`/`#194FB9` `4dp` 按压立体兑换按钮（无奖励时切换灰色扁平态）；兑换过程保证原子幂等，兑换成功后触发数字滚动与金色粒子贝塞尔曲线收集动画（支持系统减少动态效果）；保留自律双模式（正计时可随时停、倒计时结束前不可停）及学习应用独占锁定。
   - **受限应用共用余额**：所有受限应用使用同一份今日可用时长，新加入的应用也立即纳入管控。支持搜索与多选添加。
   - **品牌蓝治愈戒断系统与防通胀约束**：独立「戒断」标签页统一采用留白品牌蓝渐变 Hero 与 5 阶植物生长萌芽画布 `SproutStageView`、「预计节省」条件展示、冲动救急条（60 秒呼吸引导 + 初心提醒 + 一键开启 5 分钟自律锁机）与「我的戒断」列表；全屏详情页（`总览 / 趋势 / 成就与奖励`）去除了重复里程碑，提供渐进阶段推进（`24h → 72h → 168h → 360h…` 领奖后不中断连胜）、角标式月度「复发日记」红叉日历（支持诱因标签、日记与同日误触撤回恢复）、多轮坚持趋势柱状图与诱因归因分布，并支持绑定受限应用在全屏拦截页展示连胜与初心。防通胀机制严格约束单次默认奖励（`+5/+10/+15/+20`，自定上限 `30 分钟`）、统一受每日戒断 `habitDailyCapMinutes`（默认 `25 分钟`）封顶、回溯起始或缩减目标触发 `min(目标, 24h)` 防刷护盾并保留 `15 分钟` 改配成本（首次修改仍免费）；每日待办/戒断/步数兑换均受各自每日上限约束。
   - **步数兑换限制**：通过系统计步传感器获取步数，默认 `2000 步` 兑换 `5 分钟`，每日步数兑换上限为 `30 分钟`。
   - **全屏早睡锁机与次日手动领奖**：开启「睡眠时段强制锁定」后到点进入极光夜空全屏锁机界面（[SleepLockUi](app/src/main/java/com/focusgarden/app/SleepLockUi.java)），锁定期间跳转桌面或其他应用会持续触发 `FocusService` 全屏拦截（「返回早睡锁机」）；在锁机界面可通过「主动退出 (35分)」或「修改延后 (35分)」付费解锁或改期，操作将判本轮早睡挑战失败且次日不可领奖；完整经历整夜锁机醒来后，早睡奖励（默认 `10 分钟`）改为**次日手动点击领取**（不再自动发放）。
   - **三套常规配色 + 两套模式自动热切换主题、躺平流光动效与夜间模式**：「设置 → 通用设置 → 外观与主题」支持在「晴空蓝」、「青苔留白」（`#7FA47B / #4E754D / #DFEBCB / #F2F6ED / #F9F6ED`）与「春日柔粉」（`#D67B96 / #A64D69 / #F8DCE6 / #FAF1F4 / #FFFBF8`，均可在时间商店「应用主题」货架解锁）间切换常规配色，同时提供**「放纵橙」**（`#DE7A22 / #AD530B / #FCE9D4 / #FBF4EC / #FFFDF8`）与**「躺平紫」**（`#8368EE / #5A3FD1 / #EAE4FF / #F5F3FC / #FDFCFF`）两套不可购买的模式限定主题——开启放纵或躺平模式时自动热切换生效，切回常规模式或次日 04:00 到期恢复时自动切回所选常规主题；开启躺平模式后还会通过全屏不截获触控的双侧紫色星尘流光层（`LayFlatAuraView`）随模式自动开启、退出自动关闭，并可在「通用设置 → 交互与视觉 → 躺平流光动效」手动开关；并支持「夜间模式」（**跟随系统 / 浅色 / 深色**），动态重绘全部页面、弹窗、时间商店、自定义视图及系统状态栏/导航栏并配置 `values-night` 冷启动深色背景；首页右上角的设置按钮随顶部遮罩悬浮，兑换、戒断与洞察的设置按钮随各自页头滚动，设置从右侧滑入；`KeepAliveService` 悬浮球保持 `24dp` / `0.16` 透明度与可拖拽边缘吸附；每日 **04:00** 重置可用时长与限额，储蓄罐初始容量 **15 分钟**，可在时间商店扩充至最高 **2 小时（120 分钟）** 不清零。
   - **目的模式（原清醒模式）**：更换靶心矢量标识并去除状态黑点前缀，支持多选目的应用（不显示包名）；过滤系统/OEM 小尺寸悬浮窗（含本应用可拖动悬浮球）与权限弹窗，修复受限应用与悬浮窗并存时进入目的应用被误拦的冲突，离开目的应用（含返回桌面或打开其他应用）持续触发全屏拦截，支持半透明灰色悬浮计时药丸与暂停退回未用时长。
   - **永久保留自律统计**：「洞察 → 数据统计」顶部新增「自律统计 · 本机永久保留」看板，长期记录累计自律总时长、累计完成次数、本月自律时长与连续/历史最高达标天数，不随每日重置或 90 天时间线明细清理而删除。
2. **凌晨 04:00 重置点与可扩容时间储蓄罐**：
   - 每日 **04:00** 作为逻辑日重置边界：清零上一周期剩余可用时长、每日限额、刷新每日模式切换次数，并自动将到期的「放纵模式 / 躺平模式」恢复为上一正常模式；存入**时间储蓄罐**的时长保留不清零，初始容量为 **15 分钟**（老版本存量升级后自动保留兼容），可通过时间商店购买「储蓄扩容卡」最高扩容至 **2 小时（120 分钟）**。
3. **首次修改免费提醒与配置修改消耗**：
   - **首次免费提醒**：除夜间锁机期间退出/延后外，首次修改各类设置（如切换模式、调整每日上限、调节早睡配置/奖励、修改步数或应用规则）均为 **0 分钟（首次免费，仅提醒）**，后续再次修改时按规则扣除可支配时间；**每日获取上限修改成本提升至 `30 分钟`**（首改免费后每次 `30 分钟`），优先扣除今日可用，不足从储蓄罐扣除。
   - 「时间商店」打开即呈现「时光杂货铺」开放式货架、3 天宝箱与 2→1 合成区、壁挂心愿卡片及左下/右上背包入口，可在商店内新增/编辑心愿与自由搭配外观。
4. **设置聚合、统一弹窗与克制触感**：
   - 原后台保活卡与通用体验卡均收口至页面右上角「设置」：**强力守护与系统**（聚合后台保活权限、24h 心跳条、无障碍监测、通知权限、可拖动悬浮球、隐藏最近任务、自启动、设备管理器防卸载、自律防关闭、桌面小组件与快捷设置磁贴）、**通用设置**（震动反馈开关、时间感知条、拦截素材库、储蓄罐步长、管理兑换卡片）、**时间获取模式与上限**、**时间商店**与**检查更新**。
   - 全应用弹窗与作息时间选择器均采用统一圆角卡片弹窗与底部表单设计；切页手势与交互控件采用统一防抖震动反馈通道。
   - 底部弹层约占屏幕高度的 80%。可向下拖动顶部把手、点按遮罩或用系统返回关闭。
   - 「设置 → 通用设置 → 拦截素材库」内置系统全屏（4 张，均支持 30sp 提示语、晚睡主题文案改编及作为自律模式/目的模式/早睡锁机背景）与正方形（5 张，含 2 张动态 GIF，默认方图宽度 55%、30sp 提示字号）两组不可编辑/不可删素材，支持按全部、全屏、方图、自定义或已启用筛选，可切换双列预览与列表，支持新增自定义界面轮换。

拦截服务通过 Android 无障碍接口确认获得焦点的应用窗口，只读取窗口或事件所属应用的包名。拦截图片与设置保存在本机。

部分 Android 版本会限制侧载应用启用无障碍服务。如果系统显示「受限设置」，请从松时的系统应用详情按提示确认，再返回无障碍页面开启。[Android 受限设置说明](https://support.google.com/android/answer/12623953)

## 软件更新

1. 打开应用时会在后台检查 [Gitee 正式版本](https://gitee.com/jiansz/focusgarden/releases)和 [GitHub](https://github.com/Jansongzi/FocusGarden/releases/latest)。「设置 → 检查更新」可手动检查。「设置 → 反馈与开源交流 → Gitee 国内下载」可打开 Gitee 发布页。
2. 两端都可用时取较新版本。仅在标签、文件名和 SHA-256 一致时优先从 Gitee 下载，失败后改用 GitHub。单源可用时仅在手动检查中显示结果，不确认已是最新。应用校验安装包大小、可用的 SHA-256 摘要、包名、签名证书与版本号。首次安装需在系统设置允许松时请求安装后即可覆盖升级并保留数据。

发布新版时，在 `version.properties` 同时提升 `versionName` 和 `versionCode`，使用同一签名密钥构建一次，将同一份 `FocusGarden-vX.Y.Z.apk` 先上传到 Gitee，再上传到 GitHub 的同名正式 Release。在两端发布说明开头单独一行写入 `Version-Code: 55`（数字替换为实际 APK 的 versionCode，下一行留空），旧版缺失时按版本名称检查。两端说明末尾另起一行写入 `SHA-256: <64 位十六进制摘要>`，应用用它验证 APK。发布后检查两个源的版本和 APK 摘要一致。

## 构建

用 JDK 17 或 21、Android SDK Platform 35 和 Build Tools 35.0.0，在项目目录执行：

```sh
./gradlew :app:assembleDebug
```

构建结果位于 `app/build/outputs/apk/debug/app-debug.apk`。也可直接用 Android Studio 打开本目录。常规调试构建中，长按「设置 → 反馈与交流」5 秒后输入调试密码即可进入调试模式。

只安装了 SDK 时，可设好 `ANDROID_SDK_ROOT` 和 `JAVA_HOME` 后运行
`sh ./build-local-apk.sh`。它直接调用 SDK 工具，输出
`app/build/outputs/apk/local/focus-garden.apk`，用于正式发布。使用 `sh ./build-local-apk.sh --debug` 会生成带调试入口的 `app/build/outputs/apk/local/focus-garden-debug.apk`。两者沿用同一签名密钥，可直接覆盖同签名旧版并保留数据。

本地 Android 模拟器测试可运行 `sh ./build-local-apk.sh --emulator-debug`，安装生成的 `app/build/outputs/apk/local/focus-garden-emulator-debug.apk` 后，可在「设置 → 调试模式」直接进入，无需密码。

## 存档与多语言回归

旧版完整 JSON 在首次迁移前写入独立副本。本地最多保留 3 份快照，完整保存时更新最新副本，每隔至少 30 分钟轮换。计时和计步单独写入与完整存档编号绑定的当日数据，连续活动时每 5 分钟完整保存一次。跨日、兑换、配置变更和手动恢复会写完整存档。导出备份时合并最新计数，保持原有备份格式。卸载会删除本机副本，跨设备恢复仍需外部备份。旧版程序无法读取新版的独立计数，降级前请先导出备份。

本地构建在签名后逐个比对三份翻译词典。下列测试只操作独立包 `com.focusgarden.storagecheck`，第一阶段会重置该测试包的模拟存档。两阶段均应输出 `PASS`。

```sh
sh ./build-local-apk.sh --storage-check
adb install -r app/build/outputs/apk/local/storage-check.apk
adb shell am instrument -w com.focusgarden.storagecheck/com.focusgarden.app.StorageCheck
adb shell am instrument -w -e phase verify com.focusgarden.storagecheck/com.focusgarden.app.StorageCheck
```

## 验证规则

```sh
classes="$(mktemp -d)"
javac --release 17 -cp "$ANDROID_SDK_ROOT/platforms/android-35/android.jar" -d "$classes" \
  app/src/main/java/com/focusgarden/app/ShopCatalog.java \
  app/src/main/java/com/focusgarden/app/GuardHistory.java \
  app/src/main/java/com/focusgarden/app/FocusState.java \
  app/src/main/java/com/focusgarden/app/RuleLock.java \
  app/src/main/java/com/focusgarden/app/EarlyWakeChallenge.java \
  app/src/main/java/com/focusgarden/app/AreaCheckIn.java \
  app/src/main/java/com/focusgarden/app/UpdateRules.java \
  app/src/main/java/com/focusgarden/app/GitHubUpdates.java \
  checks/FocusStateCheck.java checks/EarlyWakeCheck.java checks/AreaCheckInCheck.java checks/UpdateRulesCheck.java \
  checks/RuleLockCheck.java
java -cp "$classes:$ANDROID_SDK_ROOT/platforms/android-35/android.jar" com.focusgarden.app.FocusStateCheck
java -cp "$classes:$ANDROID_SDK_ROOT/platforms/android-35/android.jar" com.focusgarden.app.EarlyWakeCheck
java -cp "$classes:$ANDROID_SDK_ROOT/platforms/android-35/android.jar" com.focusgarden.app.AreaCheckInCheck
java -cp "$classes:$ANDROID_SDK_ROOT/platforms/android-35/android.jar" com.focusgarden.app.UpdateRulesCheck
java -cp "$classes" com.focusgarden.app.RuleLockCheck
```

规则检查覆盖兑换与每日重置、时间兑换券多源汇总与幂等一键领取、放纵卡/躺平卡与躺平模式冻结及重置倒计时、时间商店（`15m→120m` 储蓄扩容、20h 分期、永久外观购买/装备及心愿兑换券核销）、早睡锁机次日手动领奖与 35 分钟解锁、首次免费修改与 30 分钟上限调整、戒断防通胀上限/防回溯护盾/渐进阶段/复发诱因归因/同日误触撤回与里程碑、永久自律统计、系统计步兑换、目的模式的目标应用限制与退时、其他时间收支、UsageStats 校准、心跳记录，以及 Release 网页资产与摘要解析。

## 插画与素材来源

全屏与正方形拦截素材及自律/目的/早睡可选全屏背景（`res/drawable-nodpi/block_*.jpg`、`res/raw/block_square_*.gif`）为内置系统素材，状态/导航图标为本项目的 Android 矢量资源。

> 早期遗留的 `pond_at_dusk.png`、`timer_default_background.jpg`、`pond_overcast.xml`、`artwork.xml` 与旧版小芽拦截插画已于素材库升级后移除。


### 严格守护模式

在「设置 → 强力守护 → 防绕过保护」开启。默认仅记录，旧存档没有守护历史时从首次观测开始。开关关闭并连续确认 60 秒后，超出部分不产生正计时或倒计时收益。若与早睡锁机重叠，本轮不发早睡奖励。当日宝箱不再新增达标进度，04:00 换日，已经取得的时间和奖励保留。断开服务但仍有授权、长时间未观测、进程重启和读不到开关状态均不推定违规。系统不提供开关变更者身份。洞察中的完整率只计算有连续观测的时段。
