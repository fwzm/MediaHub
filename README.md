# MediaHub —— 多源统一媒体播放器

> 一个播放器，统一管理 Emby / Jellyfin / Plex / NAS / WebDAV / 云盘 / 本地媒体。

当前为联合整合候选，包含播放器与媒体源修复、SAF 目录、跨设备来源同步、Windows 备份和影院界面。各模块与候选版本的验证范围记录在 [任务台账](TASKS.md) 和 [最新整合交接](handoff/handoff-2026-11-11-all-sources-integration.md)。合并门禁为 G7 `DO_NOT_MERGE`，最终联合代码的完整验证仍在推进。

[![GitHub release](https://img.shields.io/github/v/release/fwzm/MediaHub?include_prereleases)](https://github.com/fwzm/MediaHub/releases)

## 界面预览

<table>
  <tr>
    <td><img src="docs/screenshots/home.png" width="400" alt="MediaHub 首页：媒体源与继续观看"></td>
    <td><img src="docs/screenshots/library.png" width="400" alt="MediaHub 媒体库：海报墙与筛选"></td>
  </tr>
  <tr>
    <td align="center"><sub>首页 · 媒体源与继续观看</sub></td>
    <td align="center"><sub>媒体库 · 海报、排序与筛选</sub></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/search.png" width="400" alt="MediaHub 聚合搜索：跨来源结果"></td>
    <td><img src="docs/screenshots/detail.png" width="400" alt="MediaHub 详情页：背景图与作品信息"></td>
  </tr>
  <tr>
    <td align="center"><sub>搜索 · 跨来源发现内容</sub></td>
    <td align="center"><sub>详情 · 作品信息与播放入口</sub></td>
  </tr>
</table>

<sub>截图由 Android 生产 Compose 组件实际渲染，使用虚构片名与本地艺术图。</sub>

<!-- MEDIAHUB:RECENT:START -->

## 最近更新

<sub>本区块由 scripts/github-nightly-sync.ps1 自动维护：每次同步时刷新近 7 天提交（最多 10 条）。</sub>

- 2026-10-14 feat(network): M0-A 闭环 — 加载/删除/并发边界 + 自定义 UA 设置界面（ADR-045）
- 2026-10-14 feat(network): 按服务器自定义 UA 持久化与身份代际清理（M0-A 闭环，ADR-045）
- 2026-10-14 docs(adr): ADR-045 服务器请求治理阶段一（UA 作用域与重定向边界）
- 2026-10-14 feat(network): 统一 UA 策略与逐跳 UA 注入（M0-A，ADR-045）
- 2026-10-14 Merge pull request #27 from fwzm/docs/a4-convergence-closeout-2026-10-14
- 2026-10-14 docs: A4 收敛闭环记录 — 合并证据、门禁计数与遗留项（2026-10-14）
- 2026-10-14 Merge pull request #24 from fwzm/a/joint-candidate-a4
- 2026-10-14 merge: integrate Agent B A4 convergence candidate 22e424d (33 commits)
- 2026-10-14 Merge pull request #26 from fwzm/codex/pr18-review-docs-20260930
<!-- MEDIAHUB:RECENT:END -->

## 界面批次（2026-11-14）落地范围与缺口

本批次按「首页与媒体库布局 → 文件浏览器 → 详情与弹窗 → 导航与动效」四段落地，分支
`feature/ui-batch-20261114`（基线 `origin/main` @ `77ef1f2f`）。

仓库原先没有对应模型的页面按**最小可用版本**新建，不是占位骨架：

| 条目 | 落地形态 | 已知缺口 |
|---|---|---|
| 3 首页组件卡片样式 | `HomeSectionStyle`（大卡片 / 紧凑 / 列表），按组件 id 独立持久化到 DataStore | 仅「继续观看」「媒体源」两段接入 |
| 4 资源标签文件夹拖动排序 | 媒体库列表长按拖动，顺序写入 `libraryOrder` | 拖动排序不是独立文件夹管理页 |
| 108/110 文件浏览器 | 独立路由 `filebrowser/{serverId}/{libraryId}`，大图 / 标准 / 列表三档 + 文件名换行；顶栏文件夹按钮切到**独立 SAF 目录栈**（`SafPath` + `SafBrowserViewModel`），可进出子目录、面包屑回退、换目录，栈写入 `SavedStateHandle`，旋转/重建后仍在原目录 | 只读浏览；点击文件只弹信息卡，不直接进入播放 |
| 118 徽章包 | 内置包（Emby / Jellyfin / 本地）+ 重命名 + **自定义新增 / 删除**（自定义包存 `customBadgePacks`，内置包不可删） | 自定义包目前只有名称，不含图标 / 配色配置 |
| 129/133 手动匹配 | 独立页面 `match/{serverId}/{itemId}`，复用数据源搜索能力；选中后写入 `UserPreferences.manualMatches`，**重启仍生效**，详情页顶部「已手动匹配」条可打开或取消 | 持久化复用既有 DataStore 偏好键，未新建数据库表；与另一路的入口取舍见下 |
| 119 搜索历史两行 | 只给布局常量（`SEARCH_HISTORY_ROWS = 2`） | 存储与读写未改动（避免与搜索体验分支冲突） |
| 29 液态玻璃导航栏 | `LiquidGlassNavBar`：**API 31+ 真背板模糊**（`GlassBackdropRecorder` 用 `RenderNode` 录首页内容层，导航栏按坐标差取身后区域 + `Modifier.blur`），API < 31 保留半透明 + 顶部高光 + 细描边的仿制方案 | 模糊半径与 scrim 为固定常量，未做按设备性能自适应降级 |

**手动匹配与另一路的关系**：本分支是**独立页面**版；`origin/feature/detail-manual-match-20261114`
（`e51c4e2b`）是**详情页弹窗 + 持久化回写**版。两者都未合并，接入时二选一，避免双入口。

**2026-11-15 收尾**：上表四处「已知缺口」已补完 —— 手动匹配持久化（`ManualMatch` 编解码 +
`manualMatches` 偏好键，写成功后才跳转）、文件浏览器独立 SAF 目录栈（`SafPath` / `SafBrowser`）、
自定义徽章包增删（`custom-` 前缀 id 防碰撞，内置包删除保护）、API 31+ 真模糊背板（`GlassBackdrop`）。
四项均先写失败测试再实现，真实执行结果见
[收尾交接](handoff/handoff-2026-11-15-ui-batch-closure.md)。

## 下载测试版

前往 [GitHub Releases](https://github.com/fwzm/MediaHub/releases) 下载最新 APK。

> 当前为 Alpha 阶段，仅提供 arm64-v8a 架构 APK。安装前请在系统设置中允许「安装未知应用」。
> 每次更新使用相同签名，可直接覆盖安装，数据不丢失。

**反馈问题：** [提交 Issue](https://github.com/fwzm/MediaHub/issues)

## 项目简介

不同媒体服务器与云存储通过统一 `MediaProvider` 抽象接入，UI 只消费统一领域模型
（`core:model`），不感知任何数据源协议。播放核心基于 AndroidX Media3 / ExoPlayer。

详细设计见 [ARCHITECTURE.md](ARCHITECTURE.md)，进度见 [ROADMAP.md](ROADMAP.md) / [TASKS.md](TASKS.md)，
重要决策见 [DECISIONS.md](DECISIONS.md)，交接信息见 [HANDOFF.md](HANDOFF.md)。

> **另有 Windows 原生桌面客户端**：代码位于 `windows/`，已于 2026-11-11 随 [PR #33](https://github.com/fwzm/MediaHub/pull/33) 合并进 `main`（merge commit `c22f85a9`），
> 但**尚未发布任何安装包**。
> 状态与限制见 [Windows 桌面客户端（开发中，未发布）](#windows-桌面客户端开发中未发布)。

## 模块结构

```
app/                 应用壳（Application / MainActivity / 导航 / DI）
core/                核心层（无业务）
  common/            通用工具（id、时间、调度器、Nav 编解码）
  model/             统一领域模型（纯 Kotlin，无 Android 依赖）
  network/           ApiClient（API）+ MediaHttpClient（媒体流）+ 结构化错误
  database/          Room（服务器/账号/进度）+ DataStore（偏好）+ Repository
  download/          离线下载内核（状态机 / 断点续传 / 索引清理 / 本地播放关联；纯 Kotlin）
  security/          Android Keystore 加密存储（SecretStorage / TokenStore）
  logging/           统一日志（分类、脱敏、内存缓冲）
player/
  engine/            Media3/ExoPlayer 封装（PlaybackEngine、缓存、请求头注入）
  compatibility/     设备能力 + 播放兼容性评估器（纯逻辑，可单测）
provider/
  api/               MediaProvider 统一接口 + 能力声明 + 异常（纯 Kotlin）
  base/              BaseMediaServerProvider + Provider 注册表
  emby/ jellyfin/ webdav/ local/   具体数据源；真实能力以各 Provider 的声明与验证记录为准
  smb/ aliyun/ baidu/ quark/ china-mobile/ tianyi/   规划占位（README）
metadata/            媒体元数据（刮削）：TMDB 客户端（搜索/详情/季集），API Key 由调用方注入
feature/
  home/ server/ library/ detail/ search/ settings/ player/    UI 模块
docs/                providers / player / api 设计文档
```

## 环境要求

- JDK 21（仓库当前 Android / Kotlin 构建以此版本验证）
- Android SDK（compileSdk 36，minSdk 26，build-tools 36.0.0）
- Gradle Wrapper（仓库已带 wrapper；当前 wrapper 版本以 `gradle/wrapper/gradle-wrapper.properties` 为准）

## 构建

```powershell
# Windows：先为当前进程指定 JDK 21；需要 local.properties 或 ANDROID_HOME 指向 SDK
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
.\gradlew.bat assembleDebug --no-daemon --console=plain --no-parallel --max-workers=1
.\gradlew.bat testDebugUnitTest :core:model:test :provider:api:test :metadata:test `
  --no-daemon --console=plain --no-parallel --max-workers=1
.\gradlew.bat lintDebug --no-daemon --console=plain --no-parallel --max-workers=1
```

产物：`app/build/outputs/apk/debug/app-debug.apk`

## 当前可用的端到端路径

### Emby（Phase 1A–1B-2.4）
1. 首页 → 添加媒体库 → Emby → 填服务器地址 / 用户名 / 密码 → 登录并添加。
2. 点 Emby 服务器卡片 → 浏览 Views → 电影库 / 剧集库 → 海报墙（电影/剧集 2:3 海报，单集 16:9 剧照）。
   地址只填主机、不确定协议或端口时，可点地址框旁「自动识别」：依次尝试 https/http ×
   8096/8920/443/80（最多 6 个候选），成功后回填完整地址并显示识别结果；全部失败会列出
   实际尝试过的地址，不会静默改用猜测值。显式写了协议/端口时只探测该组合。
3. 点 Movie / Episode → 详情页（backdrop + 海报 + 元信息 + 简介）→ 播放。
4. 播放（无转码 Direct Stream）：Token 只走请求头不进 URL（ADR-026）；
   跨 origin 重定向剥离凭据（ADR-030）；图片加载同源注入鉴权、跨 origin 剥离（ADR-031）。
5. 播放器：音轨/字幕 Bottom Sheet（codec / 声道 / 采样率 / 解码器诊断），
   字幕默认白字透明背景（黑底关闭），字号/颜色/描边/位置可调并持久化；
   画面比例可循环切换（自适应 / 填满 / 16:9 / 4:3），**按内容记忆**，再次播放同一内容时自动恢复；
   视频按真实宽高比布局（含首帧），Media3 与 mpv 字幕字号统一按 720p 基准换算；
   全部音轨不被设备支持时显式提示而非静默无声。
   未手动选轨时按"用户首选音频语言 → 系统语言 → 容器 DEFAULT → 设备支持 → 码率/声道 → 首轨兜底"选默认音轨
   （ADR-048）。详情页右上角「音轨与字幕偏好」可选首选音频语言和首选字幕语言（中文/英语/日语/韩语，或跟随系统/不自动开启），
   选择持久化到 DataStore；设置首选字幕语言后，只有匹配到该语言的字幕轨才默认开启，匹配不到不自动开启；
   未设置首选语言时保持既有默认策略（字幕不自动开启）。
6. 手动选中的音轨/字幕轨只在本播放会话内记录：自动连播下一集时按语言/标题继承同一条轨；
   用户显式关闭字幕后，下一集保持关闭，不会被首选字幕语言重新打开。
7. 播放进度自动写入本地快照 → 首页"继续观看"（缩略图 + 进度条）；服务端支持时
   同时读取 `/Users/{id}/Items/Resume` 与 `UserData.PlaybackPositionTicks` 做跨设备续播，
   退出时先补发最终 Progress 再发 Stopped（兼容只认 Progress 落库位置的服务器）。
   外挂字幕兼容 `S_TEXT/UTF8` 等 MediaBrowser codec 别名，以及只给 `DeliveryUrl`、
   不置 `IsExternal` 的服务；请求仍走官方字幕端点并只在请求头带 Token（ADR-026）。
8. 播放期保屏与续播精度：播放中持有 `FLAG_KEEP_SCREEN_ON`，暂停、解析失败或退出播放页立即恢复系统锁屏；
   换源/换集时进度、缓冲、时长与播放意图先清零，等新源解析后再重算。
   设置 → 播放 →「精确续播」默认关闭：EXO 用 `SeekParameters.CLOSEST_SYNC`、mpv 用 `hr-seek=no`，
   从邻近关键帧快速起播；开启后 EXO 用 `SeekParameters.EXACT`、mpv 用 `hr-seek=yes` 按精确时间定位，首帧更慢。

### 播放画面与手势
1. **双击分区**：默认保持 `左 40% 快退 / 中 20% 播放暂停 / 右 40% 快进`；
   在设置里开启「双击两侧显隐控制栏」后，最外侧各 10% 改为显隐控制栏，10%–40% 快退、40%–60% 播放暂停、
   60%–90% 快进（`PlayerGestureZonePolicy`，有坐标单测钉住，快进快退不被覆盖）。
2. **双指缩放**：1×–3× 手动缩放画面，`player_zoom_reset`「还原画面」一键回到 1×。
3. **安全边距**：控制栏顶部取状态栏与 `displayCutout` 较大者，底部取导航栏与 `systemGestures` 较大者，
   左右加 cutout 内边距（`PlayerInsetPolicy`，有 insets 单测）。
4. **底部系统手势区**：落在导航/系统手势保留区的上滑不再被播放器当作亮度/音量调节，直接交给系统返回桌面。
5. **音频偏小**：多声道编码（AC3/EAC3/DTS/TrueHD/FLAC 等）启用 mpv `audio-normalize-downmix`，修正下混增益而不是抬高音量上限。
6. **杜比视界**：设备明确不支持 `HdrType.DOLBY_VISION` 时路由到 mpv，并置 `hwdec=no` + 色调映射兜底，避免黑屏。
7. **共享纹理失败**：`SURFACE_ERROR` 先摘除并重挂 Surface 在原位置续播（每 session 一次），仍失败才降级 mpv，并给出可读提示。
8. **本地数据访问失败**：SAF 在 `SecurityException` 之外的厂商异常（`IllegalStateException` / `UnsupportedOperationException` 等）
   统一归类为「目录授权失效」，引导重新授权而不是崩溃或显示空目录。

以上手势 / 缩放 / insets / 错误归类均以 JVM 单测覆盖；杜比硬解失败、真实共享纹理失败、刘海屏与底部手势区、
厂商 SAF 异常仍需真机验证，当前 `NOT_RUN`。

### WebDAV（只读）
1. 首页 → 添加媒体库 → WebDAV → 填服务器地址（目录 URL，保存时统一补结尾 `/`）/ 用户名 / 密码 → 登录并添加。
2. 认证探测 = 对配置根发一次 `Depth: 0` 的 `PROPFIND`：只有响应能代表该根目录（同 origin、非空、状态成功）才落盘密码；
   密码进 `CredentialVault` 并与「用户名 + 规范化地址」绑定，地址或用户名变了旧凭据不会被发往新地址。
3. 点媒体源卡片 → 浏览目录 → 视频详情 → 播放；实现为只读，不提供上传/删除。
4. **Basic 字符集策略（RFC 7617 / RFC 2617）**：首个受保护请求一律用 UTF-8（ASCII 与历史编码逐字节一致）；
   仅当服务器返回 401、challenge 是 `Basic` 且**未**声明 `charset="UTF-8"`，并且凭据可由 ISO-8859-1 无损表示时，
   才追加一次 ISO-8859-1 重试（兼容按旧默认比较字节的老 NAS）；含中文等 ISO-8859-1 无法表示的字符时不重试。
5. **错误文案在「添加/登录」与「会话恢复」两条路径上一致**：401 →「用户名或密码错误」并按世代条件清理已落盘凭据；
   403 →「没有访问权限」；404/410 →「地址不是有效的 WebDAV 目录」；5xx →「服务器错误（HTTP 5xx）」；
   非 DAV 响应 →「服务器响应不是有效的 WebDAV 内容」；网络失败保留可重试语义。不会把裸 HTTP 状态码或含服务器地址的
   原始文案抛给用户，也不冒充「密码错误」。

### 本地存储
1. 首页 → 添加媒体库 → 本地存储 → 选择本地目录，在系统选择器中允许读取，再保存目录。
2. 点媒体源卡片 → 浏览目录或嵌套目录 → 视频详情 → 播放；Media3 和 mpv 都支持授权目录中的媒体，
   字幕面板可选择同目录的外挂字幕。
3. 目录授权失效时，从错误页或该媒体源编辑页进入“重新授权目录”，更新原媒体源的目录授权。
   新建媒体源必须选择目录；旧的应用私有目录来源仍保留。
4. 目录绑定和系统授权不能通过可迁移备份带到另一台设备；导入后需要在新设备重新选择目录。

本轮验证和仍待完成的系统撤权 UI 验收见 [SAF 接入记录](docs/reviews/saf-directory-content-2026-10-26.md)。

### 首页聚合与详情页来源选择
1. 首页「继续观看」按当前首页来源展示；数据源选择器显示**线路名称**（如「主线路」），不再显示服务器地址或内部 ID。
2. 媒体源卡片可点「设为首页」**临时**切换首页；该选择只存在内存，进程重启后回到 `isDefault` 的默认首页，
   也可用「恢复默认」立即还原（不新增持久首页字段）。
3. 单资源「继续观看」标题栏提供「查看全部」，进入该来源的完整继续观看列表。
4. 所选来源没有可播放记录时，该分区明确显示「暂无可播放资源」，不再复用通用空态文案。
5. 首页「媒体源」与「继续观看」两个分区独立加载：任一分区失败只影响自身并显示分区错误，
   不会连带整页空白或闪退。
6. 详情页的多来源选择器同样以线路名称标注来源；不同服务器线路同名时追加服务器名消歧，不使用地址或内部 ID。

### Jellyfin 静态播放

本分支仍只交付无需转码的静态媒体流，ISO 不支持。字幕策略阻止播放时的协商、显式字幕偏好保护和
验证范围见 [Jellyfin 协商记录](docs/reviews/jellyfin-static-negotiation-2026-10-27.md)。

设置页可改默认倍速、字幕大小等（DataStore 持久化）。mpv 同样接收字幕大小与字幕面板中的颜色、
描边、背景、位置偏好，并在播放中更新、退出重进及内核降级时保留；默认尊重内嵌 ASS 样式。
跨内核字号一致性：Media3 的 SubtitleView 与视频画面同尺寸，字号用 `38/720` 视高比例；
mpv 的 `sub-font-size` 使用同一常量，因此两种内核在同一视频高度下字号一致。
验证范围见 [字幕外观接线记录](docs/reviews/subtitle-presentation-and-local-audit-2026-10-27.md)。

### 元数据（TMDB，第 1 段）

`metadata` 模块已提供 TMDB v3 客户端与 Provider（`TmdbMetadataProvider`）：
搜索（`/search/multi`）、详情（`/movie|tv/{id}`，含 credits / external_ids）、
季集（`/tv/{id}/season/{n}`，含未入库与未播出季集）。

- 配置（可注入配置点）：`app/build.gradle.kts` 依次读取未跟踪的 `local.properties`、
  `secrets.properties`，取 `tmdb.apiKey` / `mdblist.apiKey` 写入 `BuildConfig`，运行时装配为
  `MetadataRemoteConfig`。仓库不保存任何真实密钥。两者都缺失时 `MetadataEngine.available=false`：
  UI 隐藏刮削入口、不发起任何外部请求，应用照常启动（降级而不是崩溃）。
  `baseUrl` / `language` 可覆盖，测试全部使用 MockWebServer / 假实现，不访问真实 TMDB。
- ID 约定：`movie/550`、`tv/1396`；裸数字 ID 会被拒绝（TMDB 电影与剧集 ID 空间重叠）。
- 手动匹配：`ManualMatchService` 跨源搜索 + `MetadataMatcher` 归一化打分（标题/原名/年份/语言）；
  只有分数 ≥ 80 才标记为可自动采用，其余需人工确认；单源失败记录在 `MatchFailure`，不影响其它源。
- 季集展示：`SeasonCatalog` / `EpisodeCatalog` 合并"外部源声明"与"本地库"，`inLibrary=false` 即尚未入库的季集，仍会列出。
- 多平台评分：`RatingsService` 聚合 IMDb / TMDB / 烂番茄 / Letterboxd / Trakt / Metacritic，
  统一换算 10 分制求平均并按平台量纲展示；`MdbListRatingsSource` 需注入 API Key（`create` 时传入，仓库不保存）。
- 片头片尾：`IntroMarkerService` 合并多来源绝对时间戳，重叠段去重并以 `contributors` 显示全部来源；
  本地章节来源（`ChapterMarkerSource`）离线可用；缺媒体时长时绝对标记保持原值，不做百分比推算。
- 列表排序：`TitleSorter` 按拼音 / 忽略英文冠词 / 自然数字 / 空标题置底排序，`1917` 这类年份片名不会被清空。
- 匹配歧义：`ManualMatchService` 在前两名分差小于 10 分时标记 `ambiguous`，即使最高分达阈值也必须人工确认。
- 限制：尚未接入 UI 与持久化。

> 真机、真实 Emby/Jellyfin 服务器和旧版本数据库升级不属于上述 JVM 路径的自动保证范围；
> 当前验证边界、尚未完成项和每个 Provider 的能力以 [TASKS.md](TASKS.md)、[ROADMAP.md](ROADMAP.md)
> 与 [Provider 文档](docs/providers/README.md) 为准。

## 当前分支已验证的 M0-A 能力

- 默认 User-Agent 为可识别的 `MediaHub/... (Android)`，不会冒充其它播放器。
- 自定义 User-Agent 按 `serverId` 隔离并持久化；删除服务器或确认的孤儿清理不会误删其它服务器配置。
- 没有图片鉴权 contributor 的 Provider（例如 WebDAV）仍按基础 URL 解析 `serverId`，因此可以应用 UA 策略，但不会伪造图片认证头。
- 重定向按每一跳重新解析服务器归属；跨 origin 时回落默认 User-Agent，凭据剥离仍由独立拦截器负责。
- 自定义值拒绝控制字符、非 ASCII 和超长输入；非法值不会被静默改写成另一条配置。
- 本轮对 `DataStoreServerUserAgentRepository` 的加载等待做了无忙等优化，并通过
  `:core:database:testDebugUnitTest`（14 tests / 0 failures）复跑持久化、并发和首次加载回归。
- 受控真机证据：WebDAV 编辑页保存的 `MediaHubTest99` 在进程重启后仍恢复；测试连接返回成功，
  MockWebServer 实际收到 `OPTIONS` 的 `User-Agent: MediaHubTest99`。应用冷启动最早的后台请求可能发生在
  server scope 快照建立前并使用默认 UA，该时序边界已登记，尚未宣称所有冷启动请求均覆盖。

## Windows 桌面客户端（开发中，未发布）

MediaHub 的 **Windows 原生桌面客户端**：与 Android 版本共享同一产品语义（领域契约、能力声明、
安全红线），但不共享源码，也不互相依赖运行时。

- 技术栈：C# / .NET 10 + WinUI 3（Windows App SDK 1.8）+ libmpv（`--wid` 嵌入，D3D11 硬解），自包含部署
- 代码位置：`windows/`；客户端自身说明见 [windows/README.md](windows/README.md)
- 现状：本章状态取自 `main`（Windows 代码于 2026-11-11 随 PR #33 合并，merge commit `c22f85a9`），**未提供任何安装包**；
  `feature/windows-client` 分支仍在（stacked 工作的历史落点；W6 的 [PR #39](https://github.com/fwzm/MediaHub/pull/39) 已于 2026-11-14 关闭、未合并），其上的 Windows 工作不在本章范围内

> **读法**：本章只写有执行证据的结论。完整逐项状态（含 `UNVERIFIED` / `NOT_RUN` 标记）见
> [windows/docs/CAPABILITY-MAP.md](windows/docs/CAPABILITY-MAP.md) 与 `windows/docs/W*-EVIDENCE.md`；
> 这些表格与路线图可能滞后于最新提交，冲突时以代码与证据文档为准。
> 尚未实现的能力（音频独占 / HDMI 直通 / 多声道 / 音画同步偏移、系统媒体按键 / 任务栏状态 / 多窗口、
> Plex / SMB / 云盘媒体源）是路线图项而不是缺陷或未验证项，见
> [windows/docs/ROADMAP-WINDOWS.md](windows/docs/ROADMAP-WINDOWS.md)。

### 已验证的能力（真实执行并观察通过）

| 能力 | 证据 |
| --- | --- |
| libmpv 嵌入（`--wid`）+ D3D11 硬解播放真实视频 | `windows/docs/W1-EVIDENCE.md`（`hwdec=d3d11va`） |
| 媒体源管理：添加（探测 → 登录 → 保存）/ 测试 / 重新登录 / 删除 | `windows/docs/W2-EVIDENCE.md`；DPAPI 凭据库 79 条测试 |
| 库浏览（列表 / 海报墙 / 详情）、搜索、继续观看 | 同上 |
| 引擎网络边界：改为经本地回环转发取流，**引擎不持有服务器凭据** | ADR-W006、`CAPABILITY-MAP` 网络边界表 |
| 桌面集成：文件菜单、拖放、窗口状态恢复、文件类型关联（HKCU 登记，设置页可开关） | 提交 `5c232d6`（单测覆盖；GUI 逐项点击未单独验收） |
| **官方 Emby 4.10.x 端到端（W8 S2，43/43）**：库浏览（库根为「每片一个文件夹」）→ 详情 → 600 s 真实播放 → 中断回写 304.33 s → 完全重启后从 306 s 恢复 → 自然结束才 `played=True` → 离线与令牌吊销（401，日志无令牌） | `windows/docs/W8-EVIDENCE.md`（验收途中官方实例自动升级到 4.10.2.0，如实记录） |
| **Jellyfin 12.2 中断续播（W8 S1，29/29）**：中断 → 完全重启 → 引擎从 304 s 继续 → 自然结束才算看完；并更正 W4 的「中断恢复 FAILED」不是客户端缺陷 | 同上（S1.1 源码级确认：判据是片长是否达到 `MinResumeDurationSeconds`=300 s，180 s 夹具被服务端按「已看完且清零」处理） |
| **无窗口真服续播闭环（W8-H，17 + 16×2 断言）**：零窗口即可复跑 —— 探针全程走产品 provider 栈（`IMediaProviderFactory` → `IProviderAuth` → `IProviderPlayback` → `IProviderProgress` 上报/回读），两服各 16 条断言：40% 往返（ticks 完全相等、新客户端实例在续播列表可见、详情同值、`played=false`）、1% 低于下限清零、2% 按服务器取值（Emby 保留 / Jellyfin 清零）、看完置 `Played` 且退出续播列表。**注**：这是该 harness 加版本断言之前的口径（17 条驱动断言），当前口径见下一行 19 条 —— 两行描述同一套 harness 的两个时点，不是两项能力 | `windows/docs/W8-HEADLESS-RESUME.md` §10（`windows/tools/acceptance/w8/headless-resume.ps1`：`RESULT: 17 passed, 0 failed`，两服探针各 `16 passed, 0 failed`，收尾 `no-test-server-processes-left running=0`；实质发现 Emby 4.10.2 续播下限是片长 **2%**，Jellyfin 12.2 仍是 5% + 300 s） |
| **版本可钉住的续播闭环（W8-H，19 断言）**：同一套 harness 可指向任意安装根/数据根，并把版本做成断言 —— 官方 Emby **4.10.1.0**（8098，仓库外隔离根）+ Jellyfin 12.2.0 的钉住运行 19/0；默认路径（既有 Emby 4.10.2.0）19/0；两条负向对照（期望版本故意写错 → 恰好 1 条 FAIL；安装根不存在 → 具名 `FATAL` + 退出码 1）；工具侧同时修掉「缓存归档只查存在不查可用」（截断的 `.7z` 会被永久复用）与「Emby 端口不随 `-Port`」（改 `config\system.xml` 钉端口 + `-DisableAutoUpdate` 关自动更新） | `windows/docs/W8-HEADLESS-RESUME.md` §10、`windows/tools/get-test-servers.ps1`、`windows/tools/setup-test-server.ps1`、`windows/tools/acceptance/w8/headless-resume.ps1` |
| **WebDAV（Browse-only 来源）Gate A 全部项**：入口 → PROPFIND → 目录 → Range GET → 真实播放（R3）、播放中 Seek 与退出时回环释放（R4）、目录递进 / 返回上级 / 空目录 / 中文空格文件名（206 + `bytes=`）/ **关闭整个应用**释放回环（A3 第一部分 24/24）、子根挂载 / 404 / 403 / 500 / 401 / 慢服务器导航竞态 / 离线 → 重试（故障注入 54/54） | `windows/docs/W5-1-R3-GATE-A.md`、`W5-1-R4-GATE-A-SEEK-RELEASE.md`、`W7-EVIDENCE.md`（真实 WsgiDAV 4.3.3 + UI Automation） |
| **多文件临时播放队列（B2）**：原生多选 → 队列 → 上一项 / 下一项 / 移除 / 清空、EOF 自动跳项、失败跳项与连续失败上限、`AutoPlayNext=false` 负向对照 | `windows/docs/W7-EVIDENCE.md`（`r7-b2-queue.ps1` 63/63、`r7-b2-failure.ps1` 18/18） |
| **跨来源「继续观看」（U1）**：真实进度 → 跨来源列表 → 卡片续播 → 已看完消失 | `windows/docs/W9-EVIDENCE.md`（Emby 41/41、Jellyfin 41/41） |
| **剧集自动连播，含跨季（U2）**：同季跨集、跨季、关闭开关的负向对照 | 同上（35/35 × 2 服；`queue:auto-advance` trace + 服务器回读） |
| **收藏端到端（U3）**：详情页收藏 → 服务器回读 `UserData.IsFavorite` → 重启保持 → 取消 → 「我的收藏」页 | 同上（24/24 × 2 服；写端点是 `FavoriteItems`，`/Favorites/` 在真服不存在） |
| **永久播放列表（U4）**：加入 / 命名 / 落盘 `%LOCALAPPDATA%\MediaHub\playlists.json` / 列表页播放不改写列表 / 移除与删除 | 同上（40/40 × 2 服；与临时队列解耦，共 280 条 GUI 断言全绿） |
| 音频文件（`.aac`）真实播放，以及三条真实文件对话框路径：打开视频 / 打开文件夹 / 加载外挂字幕 | `windows/docs/W5-1-R6-AUDIO-PICKERS.md`（12/12、18/18；`PEAK=0.088583` 对齐 W3 基线，不是「静音也算通过」） |
| GUI 验收：播放控制 / 全屏 / 生命周期（可观测断言 + 证据文件） | `windows/docs/W5-GUI-ACCEPTANCE.md` |
| 便携版构建（331.6 MB，可启动） | `CAPABILITY-MAP` 测试与交付表；MSIX / 代码签名 / 干净机安装仍未做 |
| LGPL libmpv 引擎候选已实际构建（**尚未切换到产品**） | `windows/engine/lgpl/dist/` |
| **诊断日志滚动落盘（W14）**：内存环之外，每条日志同时追加到 `%LOCALAPPDATA%\MediaHub\logs` 的 `mediahub-0.log`（最新）…`mediahub-4.log`；每文件 1 MiB、最多 5 个，轮转只发生在条目之间（一条日志永不跨文件），磁盘写失败只记 `LastError` 而不让应用崩；写入前统一经 `LogService.Redact`，`Export()` 头部多一行滚动目录 | `windows/docs/W14-DIAGNOSTIC-LOG-FILES.md`（9 例 + 四条负向对照 3/1/1/1 红、逐字节还原；本机 478/0；App 构建 0 警告 0 错误） |
| **跨平台备份容器（W15）**：Windows 能写出 Android 能解的 `.mhbackup`（反向亦然）—— `MHBK` v2、PBKDF2-HMAC-SHA256 60 万次、AES-256-GCM（AAD 绑头参数）、`ciphertext‖tag` 与 Java `doFinal` 逐字节一致；来源/进度/收藏/偏好白名单，不含凭据；跨语言向量两份副本同哈希（8 条分类用例 + 双向密文复算）；**还原预览层（W16）**为纯函数零写入计划器（new / identical / conflict / orphan 四类裁决 + 中文逐行预览，冲突来源在 id 映射里给 null 防止越权写入） | `windows/docs/W15-CROSS-PLATFORM-BACKUP.md` |
| **备份导出采集层（W17）**：电脑 → 手机 —— 把本机来源与有明确等价的偏好映射成对端能解的载荷；类型只认已知表（未知类型跳过并给原因，不猜），`backupId` 优先 `SyncSourceId`、缺失时按「类型|规范化地址|账号」派生稳定 `win-<16 hex>`；地址带 userinfo 或 `token`/`api_key` 等一律**拒绝而不是脱敏**；`LOCAL` 不带端点；偏好只导出三个等价字段（字幕字号因两端单位不同不导出）；本机观看进度按路径记录、无法映射到条目，**只计数不猜测**；超 1000 个来源拒绝而不截断 | `windows/docs/W15-CROSS-PLATFORM-BACKUP.md` §7（17 例 + 四条负向对照 2/1/1/2 红、逐字节还原；本机 1793/0） |
| **备份命令行（W18）**：`MediaHub.BackupCli export` 把本机来源真正写成对端能解的 `.mhbackup`（目录/SHA-256/跳过原因/说明逐条打印），`import` 只输出还原预览、**默认不写盘**；口令只从环境变量读（缺省 `MH_BACKUP_PASSWORD`），`--apply` 在 W19 起才接受（见下一行）；退出码分 8 级（0/2/3/4/5/6/7/8）；两个新工程已进 `MediaHub.Windows.sln`（不进 sln 的工程 CI 不会编译）。本轮修掉的真实缺陷：预览侧原用 `SyncSourceId ?? ServerId` 当本机 id ⇒ 本机导出再预览会把自己判成「新增」并重复写入，现改为导出/预览共用 `DeriveBackupId` | `windows/docs/W15-CROSS-PLATFORM-BACKUP.md` §8（13 例 + 四条负向对照各 1 红、逐字节还原；本机 1806/0） |
| **备份命令行落库（W19）**：`import --apply` 把「本机能表达的来源」与「有明确等价的偏好」写进 `settings.json` —— 写前留 `settings.json.bak-<时间戳>`、原子写（tmp → `File.Move`）、同一份备份第二次执行输出「没有需要写入的变更」且逐字节不动；合并模式同源保本机、冲突跳过，替换模式原地更新并保留 `ServerId`；`PLEX`/`SMB`/`FN_NAS`/`LOCAL` 逐条跳过给原因；播放进度与收藏**不落库**（路径键 vs 条目键、收藏是服务端能力），理由随回执打印；`--apply` 缺 `--settings` ⇒ 退出码 2，坏 JSON ⇒ 8 | `windows/docs/W15-CROSS-PLATFORM-BACKUP.md` §9（applier 12 例 + CLI 17 例 + 四条负向对照各 1 红、逐字节还原；本机 1822/0） |
| **WebDAV 备份上传（W20）**：`MediaHub.BackupCli upload --file <备份> --url <WebDAV 地址> [--user <账号>] [--mkdir]` 把容器 `PUT` 上远端（`application/octet-stream`、有账号发 `Basic`、60 s 超时）；失败折成稳定原因（认证/目录缺失/不接受/空间不足/服务端/超时/连不上），远端失败独立退出码 **9**（本地读文件失败仍是 8）；`--mkdir` 只在 409 时创建**最后一级**父集合再重试一次，多级不做猜测；远端口令只从环境变量读（缺省 `MH_WEBDAV_PASSWORD`，与备份口令分开） | `windows/docs/W15-CROSS-PLATFORM-BACKUP.md` §10（上传器 11 例 + CLI 3 例 + 四条负向对照 2/3/1/1 红、逐字节还原；本机 1836/0） |
| **WebDAV 备份下载（W21）**：`download --url <WebDAV 地址> --out <备份文件> [--user <账号>] [--password-env <变量名>] [--max-bytes <字节>]` 一次 `GET` 把容器取回本机（先判地址零请求拒绝、`Content-Length` 预检、读中计数上限、`*.tmp-*` → `File.Move` 原子落盘；失败折成稳定原因，远端失败同样退出码 **9**）；取回后仍要 `import` 才落地；删除仍 NOT_IMPLEMENTED（列目录见下一行） | windows/docs/W15-CROSS-PLATFORM-BACKUP.md §11（下载器 12 例 + CLI 3 例 + 四条负向对照 2/1/1/1 红、逐字节还原；本机 1851/0） |
| **WebDAV 备份列目录（W22）**：`list --url <WebDAV 目录地址> [--user <账号>] [--password-env <变量名>] [--all] [--json]` 一次 `PROPFIND`（`Depth: 1`，只读、不递归、不删除）把远端目录列出来；正文根元素必须是 `multistatus`（否则报 `Corrupted`，避免把 HTML 错误页当空目录）、名称优先 `displayname` 否则 `href` 末段百分号解码、`getlastmodified` 星期写错时丢星期重试；默认只列 `.mhbackup` 并提示 `--all`，远端失败同样退出码 **9** | windows/docs/W15-CROSS-PLATFORM-BACKUP.md §12（14 例 + 四条负向对照各恰好 1 红、逐字节还原；本机 1872/0） |
| **WebDAV 备份删除（W23）**：`delete --url <WebDAV 文件地址> [--confirm] [--any] [--user <账号>] [--password-env <变量名>] [--json]`默认只预览、**零请求**（JSON `mode:"preview"`、退出码 0），`--confirm` 才先 `HEAD`（服务端不支持 HEAD 时退回 `PROPFIND` + `Depth: 0`）确认文件存在、再发 `DELETE`；只删 `.mhbackup`（其它文件要显式 `--any`）、不删集合、不递归；远端失败仍退出码 **9**，本地用法错误 2 | windows/docs/W15-CROSS-PLATFORM-BACKUP.md §13（18 例 + 四条负向对照各恰好 1 红、逐字节还原；本机 1890/0） |
| **WebDAV 上传覆盖保护（W24）**：`upload … [--no-overwrite]` 给同名文件加刹车 —— 带 `If-None-Match: *` 的条件写，远端已有同名文件回 **412** 且不改远端（「远端已有同名文件，这次上传被拒绝」）；未开保护时的 412 单独映射为「前置条件失败」，两种口径不混；`--mkdir` 建目录后的重试 PUT 同样带条件头；默认行为仍是同名覆盖，远端失败仍退出码 **9** | windows/docs/W15-CROSS-PLATFORM-BACKUP.md §14（`BackupUploadTests` 21 例 = 原 14 + 7、四条负向对照各恰好 1 红、逐字节还原；本机 1897/0） |
| **跨语言实文件证据（W25）**：电脑 `export` 真写出的 `.mhbackup`（2743 B，sha256 `0225ab7c…62666`）同一份字节落到两棵树，Android 与 Windows 各读一遍 —— 四行来源（含空白账号、无 `SyncSourceId` 的 `win-` 派生 id、`LOCAL` 无端点）、九段偏好里只带三对有等价物的字段、播放记录与收藏都为空；顺带修掉命令行 stdout 被重定向时按系统代码页 936 输出的缺陷（`Program.cs` 设 `Console.OutputEncoding` 为无 BOM UTF-8，负向对照删掉该行恰好 1 红） | windows/docs/W15-CROSS-PLATFORM-BACKUP.md §15（Android 6 例 + Windows 7 例 + 1 条负向对照；core:common 672/0/11、MediaHub.Tests 1904/0） |
| **播放进度与收藏的写回去向（W26）**：`import` 不再只给一句「没有落库」——预览与 `--apply` 回执逐条说明每条记录的去向（`orphan` / `not-selected` / `local-path-key` / `server-api` / `unsupported-type`，稳定码 + 中文原因），并按类别汇总两行；`--json` 增 `writeOutlook` 与 `writeOutlookLines`。口径：Windows 观看记录按本机文件路径记账、备份按（来源, 条目）记账 ⇒ `LOCAL` 进度无法映射；Emby / Jellyfin 的进度与收藏归服务端、需登录后写回（本命令不执行网络写回）；末句改为「本命令不写」 | windows/docs/W15-CROSS-PLATFORM-BACKUP.md §16（9 例 + CLI 1 例 + 三条负向对照 2/3/2 红、逐字节还原；本机 1914/0） |
| **服务端播放位置写回接口（W27）**：provider 层新增 `IProviderProgressWrite`（`ProviderHandle.ProgressWrite` 为 null 即不宣称可写），路由 `POST /Users/{uid}/Items/{id}/UserData`，请求体只有 `PlaybackPositionTicks`；返回**服务端随后报告的位置**而非请求值——回执带字段直接用、缺字段回读条目、仍无则 0（HTTP 200 只证明请求被接受，回声会虚报已保存）。mock 的保存口刻意不套 `MockResumeFloor`，并用「写被忽略」与「回执省略字段」两种模式钉住语义。口径：本层只是写口，还原层尚未接线、真服 SERVER_UNVERIFIED | windows/docs/W15-CROSS-PLATFORM-BACKUP.md §17（`ProviderPlaybackWriteTests` 6 例 + 三条负向对照 1/1/4 红、逐字节还原；本机 1920/0，sln 构建 0 错误） |
| **手机导出 → 跨端读取的真文件证据（W28）**：Android 生产 `exportBackup` 真写出的 `.mhbackup`（3271 B，sha256 `d6612bc2…c68b7`）同一份字节落三处，Android 与 Windows 各读一遍；并在真 Room 上做「导出 → 清库 → 生产恢复 → 读回」往返（4 个来源 / 2 条播放进度 / 偏好逐项还原，白名单外两段保留本机）。收藏两侧都不导出，故 `FavoriteTotal=0`；Android 进度在 Windows 计划里全为 `server-api`（`local-path-key` 为 0），说明不会把服务端进度假写成路径键 | windows/docs/W15-CROSS-PLATFORM-BACKUP.md §18（Android 6 例 + 真 Room 2 例 + Windows 7 例；core:common 678/0/11、feature:settings 427/0、MediaHub.Tests 1927/0；零生产改动 ⇒ 无负向对照） |
| **写回执行层（W29）**：W26 说明去向、W27 给出 provider 写口，中间缺「谁按逐条决定发请求、谁按服务端答案记账」的一层。抽象落在 `MediaHub.Backup`（`IMhBackupServerWriter` / `IMhBackupServerWriters` / `MhBackupWriteAnswer`），零 waste：执行层不引用 provider，将来 GUI 用 `ProviderHandle.ProgressWrite` / `IProviderFavorites` 适配。五种结果：`written`（服务端回报与请求一致）/ `server-did-not-store`（回报不同或没回报）/ `needs-login`（无会话，**请求没发**）/ `failed`（服务端拒绝、异常折成一句、空 id、负位置）/ `not-applicable`（非 server-api，原样保留分类原因）。CLI 预览与 `--apply` 各加一行汇总与 `writeback` JSON（attempts 逐条）。口径：本轮没有一条真写（CLI 只有 null 会话），App 侧适配器与入口未做 | windows/docs/W15-CROSS-PLATFORM-BACKUP.md §19（9 例 + CLI 1 例 + 三条负向对照 1/3/1 红、逐字节还原；本机 1937/0，sln 0 错误） |
| **写回适配器：把抽象接到 provider 句柄（W30）**：W29 的 `IMhBackupServerWriters` 只认抽象；本轮新增独立工程 `windows/src/MediaHub.Backup.Providers/`（net10.0，只引用 `MediaHub.Backup` + `MediaHub.Providers`，`MediaHub.Backup` 保持 BCL-only），`MhBackupProviderWriters(Func<string, ProviderHandle?> resolve)` 按备份来源 id 找已登录句柄：解析不到 ⇒ 返回 null（执行层如实记 `needs-login`、请求不发），解析到 ⇒ 把 `ProviderHandle.ProgressWrite` / `IProviderFavorites` 适配成通道，服务端答案原样上交不回声。刻意边界：有句柄但没写口**不算**需登录（那会把「没有接口」说成「没登录」），而是 `failed` 并给出「这个来源没有保存播放位置的接口（provider 没有声明 ProgressWrite）」/「…没有收藏接口」。工程已并入 `MediaHub.Windows.sln`（映射 Any CPU）。口径：适配器可单测，但 App 侧未接线、无设置页入口 ⇒ 生产路径仍不写，真服 SERVER_UNVERIFIED | windows/docs/W15-CROSS-PLATFORM-BACKUP.md §20（6 例真 HTTP + 三条负向对照 1/1/1 红、逐字节还原；本机 1943/0，sln 0 错误） |
| **句柄配对：备份来源对上本机已登录来源（W31）**：W30 的适配器要调用方自己给出「备份来源 id → ProviderHandle」；本轮把这一步做成可测的配对层 `windows/src/MediaHub.Backup.Providers/MhBackupHandleLocator.cs`。备份 id 与新机 `ServerId`（`emby:<remoteId>`）必然不同名 ⇒ 判据是**类型相同 + 端点地址相同**（scheme/host 小写、默认端口省略、末尾斜杠去掉）。四个出口：`matched`（唯一命中，交给真实写通道）/ `no-handle`（本机没这个来源 ⇒ 执行层 `needs-login`，请求不发）/ `address-mismatch`（有同类型来源但地址不一致 ⇒ 拒绝并说「地址不一致时不猜」）/ `ambiguous`（多个同地址或多个无地址候选 ⇒ 拒绝）。刻意不把后两者冒充成「没登录」——让用户去重登一个已登录的来源只会掩盖问题。备份无地址时回退「唯一的同类型来源」，两个以上则拒绝 | windows/docs/W15-CROSS-PLATFORM-BACKUP.md §21（9 例含一条 MockMediaServer 端到端，三条负向对照 1/1/1 红、逐字节还原；本机 1952/0，sln 0 错误） |

### 已知缺陷与未验证项

- **保屏（条目 104）只有 JVM 策略测试**：`KeepScreenOnPolicy` 的判定矩阵已单测覆盖，但真实熄屏行为取决于
  系统屏幕超时与窗口标志，本地无法自动化；状态 `NOT_RUN`。验证条件：Xiaomi 14 Ultra（serial `123e243f`）
  将「屏幕超时」设为 15 s，播放 ≥1 分钟不熄屏；暂停后 15 s 内正常熄屏；退出播放页后恢复系统行为。
- **精确续播（条目 124）的实际起播位置未上真机**：EXO `SeekParameters` 与 mpv `hr-seek` 的映射有单测，
  但「关闭时落在邻近关键帧、开启时精确到记录位置」及首帧耗时差异，需用关键帧间隔 ≥2 s 的夹具在真机逐项记录；
  当前 `NOT_RUN`。验证条件：同一夹具分别在两种模式下从同一记录位置起播，记录 `positionMs` 与首帧耗时。

- **进度回写的服务端语义**：中断位置写入与「完全重启后恢复」已在 Jellyfin 12.2 与 Emby 4.10.x 实测
  （W8 S2 43/43：中断回写 304.33 s，完全重启后从 306 s 恢复）；W4 记录的「中断恢复 FAILED」已更正为
  **夹具片长低于服务端阈值**（`MinResumeDurationSeconds`=300 s），不是客户端缺陷。
  续播下限有两层证据：真服侧 W8-H 在 Jellyfin 12.2 丢弃 5% 以下，Emby 4.10.1.0 与 4.10.2.0 丢弃 **2% 以下**，
  且都是**清零并移出续播列表**而不是忽略，阈值按片长百分比而非绝对秒数（600 s 夹具上 1.99% 丢弃、2.00% 保留）；
  本地侧 `ResumeFloorContractTests`（31 例，`windows/docs/W8-RESUME-FLOOR-CONTRACT.md`）把同一套判定写进模拟服务，
  在无真服的 CI 里钉住，含「低于下限的上报会覆盖并清零既有位置」。「快进后未达阈值」在服务端侧与这条等价
  （服务端只按上报位置判定），已由 W8-H `phase2-below-the-floor`（40% 之后报 1%）与上述 mock 契约覆盖；
  播放器在 seek 后是否上报该位置没有专项断言，属 GUI 播放验收。
  仍未验证（`NOT_RUN`，本地无法自动化）：**多客户端并发**（同一 item 两个会话同时上报时的「最后写入者赢」顺序）、
  多用户可见性、HTTPS / 自定义端口、AudioBook / Book 跳过百分比判定的例外、片长恰为 300 s 的边界 —— 这些由服务端而非客户端决定，
  mock 只能复刻已实测的规则，不能证明真服在并发下的行为。验证条件：真实 Emby 4.10.x 与 Jellyfin 12.2 各一隔离实例、
  两个已登录会话、同一条 ≥300 s 夹具，入口 `pwsh -NoProfile -File windows/tools/acceptance/w8/headless-resume.ps1`
  （该脚本当前只覆盖单客户端顺序，并发阶段尚未加入，所以状态仍是 `NOT_RUN`）。
- **真服覆盖面是单机单实例，多版本矩阵只做了 Emby 两个补丁版**：Emby 与 Jellyfin 各只在隔离实例上验证，
  单用户、单客户端顺序、明文回环；W8 §10 已把版本写进断言并复跑 —— Emby 4.10.1.0（隔离根 `D:\mh-servers410`）
  与 4.10.2.0 各 `RESULT: 19 passed, 0 failed`，Jellyfin 12.2.0 同批全绿；负向 N1/N2 证明版本不符与安装根缺失会具名失败。
  早期验收途中 Emby 曾自行从 4.10.1.0 升级到 4.10.2.0，因此 harness 现在用 `-DisableAutoUpdate` 关掉自动更新，
  并把 `GET /System/Info/Public` 的版本字符串做成断言（只比字符串，不校验二进制哈希）。
  仍未覆盖：Jellyfin 除 12.2.0 外的版本、Emby 的其它大版本、多实例与自定义端口（脚本默认 8096/8097，端口被占用时复用已应答实例）。
  验证条件：官方归档经 `windows/tools/get-test-servers.ps1` 下载并记录 SHA-256，用隔离安装根逐版本跑
  `pwsh -NoProfile -File windows/tools/acceptance/w8/headless-resume.ps1 -ExpectJellyfinVersion <v> -ExpectEmbyVersion <v>`；
  当前状态：只跑过上述三个版本组合，其余组合 `NOT_RUN`。
- **WebDAV 字符集只覆盖 Basic + 两条路径**：UTF-8 与「无 UTF-8 声明时的 ISO-8859-1 无损重试」已有 MockWebServer 用例，
  但未在真实老 NAS 上验证；Digest / NTLM 等非 Basic 认证不在支持范围（会按认证失败处理）。
  含 ISO-8859-1 无法表示字符的凭据遇到只认旧编码的服务器时不会降级重试——这是有意的 fail-closed，不是遗漏。
- **搜索**：多源搜索已有模拟服务器与单测（`Search_sends_the_term_and_returns_only_matching_items` 断言 `SearchTerm=Star%20Wars` 与服务端过滤结果）；Emby / Jellyfin 共用的 `/Users/{id}/Items?SearchTerm=` 服务端搜索已接入。真服路径未测，验证条件是真实 Emby / Jellyfin 服务器；WebDAV / 本地源没有服务端搜索能力，按「不支持搜索」处理。
  搜索历史已本地持久化（Room `search_history` 表：主键去重、重复搜索置顶、上限 20 条）；历史列表固定显示两行高度、超出滚动，长按单条删除；进入搜索页或再次选中搜索入口时聚焦输入框并弹出键盘。
  上述历史与交互有 `core:database` / `feature:search` 的 JVM / Robolectric 用例覆盖（`--rerun-tasks --no-build-cache` 实测）；输入法是否真正弹出未在真机断言，属 `NOT_RUN`。
- **体验缺口与覆盖缺口**：「继续观看」卡片海报懒加载已修（W10；页面调用 `MediaCardViewModel.RequestPoster`，U1 P2.6 两服 PASS）；永久播放列表拖拽排序已接线（`ListView.CanReorderItems` → `PlaylistStore.ReorderItems`，存储层与置换校验有单测），WinUI 拖拽手势本身仍需 GUI 验收（`NOT_RUN`；条件：Windows 客户端 + 至少 3 条目的播放列表）。
- **NOT_RUN / IMPLEMENTED_UNVERIFIED（缺的是可判定的执行条件，其中 HDR 是产品边界而非缺陷）**：
  - **HDR 与色彩管理**：产品边界 —— 不声称任何 HDR 能力，杜比视界 `NOT_SUPPORTED`；若将来要宣称，需 HDR 显示器 + HDR
    素材的真机验收，当前 `NOT_RUN`。
  - **硬件解码故障回退**：引擎使用 `hwdec=auto-safe`（`MpvPlayerOptions.HwDec`），`CurrentHwDec` 只是诊断读数，
    没有可注入的故障钩子；要证明「硬解失败自动回软解」需在 Intel / AMD / NVIDIA 真机上制造解码失败，当前 `NOT_RUN`。
  - **全屏切换的截图确认**：需 Windows 客户端窗口 + 真实显示器做 GUI 验收，当前 `NOT_RUN`。
  - **TUN / VPN / PAC 出口一致性与 SOCKS 代理**：本地只覆盖 `NetworkPolicy` 的解析与句柄装配、回环桥接，
    出口一致性（TUN 网卡、PAC 脚本、SOCKS 代理下的实际路由）需真实网络环境，当前 `NOT_RUN`。
  - **真实第二 Windows 账户下的凭据库行为**：DPAPI 按用户隔离，需在同一台机器上建第二个 Windows 账户并登录，
    当前 `NOT_RUN`（不改系统账户无法自动化）。
  - **Intel / AMD / NVIDIA 硬件兼容矩阵**：需三类 GPU 真机，当前 `NOT_RUN`。
- **已解决（2026-11-14，JVM 验证）**：清空播放记录与已缓存 / 本地内容的进度回显。
  设置页新增「播放记录 → 清除播放记录」入口（单飞、幂等；空表返回 0，失败只提示不抛错），
  `PlaybackProgressDao.deleteAll()` + `ProgressStore.clearAll()` 返回真实删除条数；
  详情页通过新增的 `ProgressStore.get(serverId, itemId)` 回读本地快照，在服务器无 `UserData`
  进度时（已缓存 / 本地内容）把主按钮显示为「继续播放 · mm:ss」并给出进度条，
  页面 `ON_RESUME` 时刷新。`ProgressRepositoryClearTest`、`SettingsViewModelTest`、
  `DetailViewModelTest`、`PlayerViewModelTest` 覆盖清空幂等、失败降级、详情回读、
  以及无远端 `PROGRESS` 能力时本地快照仍回写。真机清空与详情回显为 `NOT_RUN`。
- **已解决（2026-11-14，JVM 验证）**：缓存区间 seek 误报网络加载态、无扩展名 HLS 识别与 EXO 解析错误重试上限。
  `PlaybackSpeedMonitor` 同时监听 `CacheDataSource`（`onCachedBytesRead`），`BufferingIndicatorPolicy`
  在缓存读取期间抑制网络加载态（400 ms 宽限；网络速度 0 且缓存读取中显示「本地缓存」）；
  `HlsContentDetector` 按 `Content-Type` 或 `#EXTM3U` 前缀识别，WebDAV 在容器未知时做一次
  短超时 `Range` 探测（失败只退回 null，不阻断起播）；`Media3RateLimitBackoffPolicy` 给
  `ParserException` / `UnrecognizedInputFormatException` 单独的次数预算，用尽返回 `C.TIME_UNSET`。
  `BufferingIndicatorPolicyTest`、`PlaybackSpeedMonitorTest`、`HlsContentDetectorTest`、
  `WebDavHlsProbeTest`、`Media3RateLimitBackoffPolicyTest` 覆盖（先红后绿：临时移除解析上限时
  2 例失败，恢复后过滤套件 13/13 通过）。真机「缓存 seek 转圈」与无扩展名 HLS 起播为 `NOT_RUN`。
- **已解决（2026-11-14，JVM 验证）**：画面比例记忆与首帧拉伸 / 跨内核字幕字号。新增
  `VideoAspectMode`（自适应 / 填满 / 16:9 / 4:3）与 `VideoAspectMemory`（按 `serverId/itemId`
  记忆、上限 200 条），播放器按视频真实宽高比布局（未知尺寸回退 16:9，不再铺满拉伸）；
  Media3 字幕层与画面同尺寸，字号常量与 mpv 的 720p 基准共用 `SubtitleStyle.BASE_FONT_SIZE_AT_720P`。
  `VideoAspectModeTest`、`VideoContentSizingTest`、`UserPreferencesStoreTest`、`PlayerViewModelTest`
  覆盖模式循环、记忆序列化、尺寸计算与偏好恢复。真机首帧/字幕目视效果为 `NOT_RUN`。
- **已解决（2026-11-12）**：季 / 集导航已从 `NOT_RUN` 移出。U2 的 P1.1 在真实 Emby / Jellyfin 上执行
  「媒体库 → 库 → 剧 → 第 1 季 → S01E01 详情页与播放入口」，Jellyfin 侧 35/35；Emby 侧 W9 曾 35/35，
  W12 复核产物中的 12 条失败均为窗口未到前台导致的非产品失败，详见
  `windows/docs/W12-DOC-AUDIT.md`。
- **已解决（2026-11-12）**：字幕样式（字体 / 字号 / 颜色 / 描边 / 位置 / 延迟 / ASS 覆盖）已从
  `NOT_RUN` 移出。`MpvSubtitleStyleTests` 在无窗口的 libmpv 实例上逐项回读 `sub-font`、
  `sub-font-size`、`sub-color`、`sub-border-size`、`sub-pos`、`sub-delay`、`sub-ass-override`，
  并断言越界值在进入引擎前被钳制。
- **已解决（2026-11-12）**：图片缓存的磁盘上限与磁盘 TTL 已从 `NOT_RUN` 移出。磁盘缓存抽成
  `ArtworkDiskCache`，256 MiB 上限、30 天 TTL、覆盖写与清空后的计量、以及孤儿 `.tmp` 清理
  由 `ArtworkDiskCacheTests` 覆盖；内存条目上限与在途去重仍无独立自动化证据。
- **W6 跨设备来源同步**（[PR #39](https://github.com/fwzm/MediaHub/pull/39) 已于 2026-11-14 关闭、未合并；但 Windows 侧代码已在 `main` 上 —— PR #33 的合并 `c22f85a9`（第一父 `8826d9a1`）带入了 `windows/src/MediaHub.Sync`（93 个文件）、`windows/src/MediaHub.SyncCli` 与 `windows/tests` 的同步/配对/归档用例，随 windows-ci 一起执行；`windows/docs` 内没有 W6 证据文档，同步页 GUI 仍 `GUI_UNVERIFIED`）：
  契约层、配对载荷/状态机/传输层（回环）、双向增量与设备注册表、凭据迁移（DPAPI 重封）、加密离线归档、同步 CLI、
  同步页「预览 → 逐条审批 → 应用 → 推进基线」、基线落盘与重启幂等、已配对设备登记与指纹钉扎、
  已配对设备清单与「忘记」、同步 CLI 的 `baseline` / `pair` 命令组（离线查询与预览，
  不监听端口、写操作默认 dry-run）、回环传输与双向回环编排（导出 → 帧分块传输 → 对端导入轮，
  往返幂等、墓碑需显式确认）、同步页/配对页的可判定逻辑（抽成无 WinUI 依赖的 presenter）、回环传输的可选对端认证
  （W6-24：`transfer … --authenticate --secret-env NAME`，口令只从环境变量进、不进命令行与 JSON；
  开启时在最后一个数据块之后追加一个 `0x03` tag 帧（33 字节 = 1 字节帧类型 + 32 字节 HMAC-SHA256），
  关闭时线上字节与 W6-16 全等，重放按进程内 64 条 nonce 窗口拒绝）、来源同步传输的 TLS 1.3 与公钥指纹钉扎（W6-26：`transfer serve --tls` 在 stderr 打 `certificate fingerprint:`，`transfer send --tls --expect-fingerprint` 只信任钉住的那一枚，四个 `tls-*` 稳定码；默认关闭时线上字节与 W6-16 全等）、可选投递确认（W6-30：`--confirm-delivery` 要等到对端关闭连接才认定送达，否则 `delivery-unconfirmed` 而不是静默成功）、传输层恶意与畸形帧回归（W6-31：36 例、十类攻击面，接收端永不把异常抛给调用方）、同步页的传输卡片（W6-33：本机回环收/发、收到的信封只进预览绝不自动应用、20 个稳定码逐条文案，抽成无 WinUI 依赖的 `SyncTransferPresenter`）、同步页 presenter 与真实 `SyncCli` 子进程的 headless 端到端（W6-35：独立测试工程、不入 sln、9 例全部真起子进程，主套件例数不变）、反向回执帧（W6-37：`transfer serve --send-receipt` 只在信封解码成功后回一个裸 `0x04` 字节，`transfer send --await-receipt` 没等到就报 `receipt-missing`/`receipt-timeout`/`receipt-invalid`/`receipt-not-enabled`，不再把「对端关连接」当送达证据；默认关闭时线上字节仍与 W6-16 全等，同批修掉 W6-26 握手「超时 vs 调用方取消」的分类竞态）、回执帧接进同步页与双向编排（W6-39：接收侧解码成功才回 `0x04`、发送侧可等回执、roundtrip 内部默认交换回执，回执失败只作 advisory、不改轮结果）、同步页上的两个回执控件（W6-43：接收后写回执 / 等待对端回执各一个勾选框与一行回执结论，`receipt-*` 四码原样呈现，`receipt-missing` 不软化成「已发送」；GUI_UNVERIFIED）、TLS × 认证 × 回执的组合矩阵验收（W6-45：验收脚本 14 → 18 例、presenter-e2e 12 → 14 例，全开 / 口令不一致 / 错 pin + 认证 / 明文对 TLS 四种组合各自断言稳定码与接收端零信封写入；口令不一致时发送端只能观察到 `receipt-missing`（信封单向，不能凭缺失猜原因），serve 侧则必须不出现任何 `receipt-*`）、发送端投递确认（W6-46：Android 侧对齐 Windows W6-30，写完最后一帧后读对端直到 FIN 才算送达，`delivery-unconfirmed` 是独立单码封闭集，预算 2000 ms、最多排水 64 KiB、回执优先；默认关闭时不读一个字节、线上字节与 W6-22 向量逐字节相等；界面开关见 W6-48）、跨机（非回环）传输的契约 ADR（W6-47：现状硬边界、信任模型、十条实现约束、错误码归并结论与 DoD 证据表全 NOT_RUN，只在 W6 分支上的文档、不改代码）、同步页补上两个协议开关（W6-48：发送卡片可勾「等对端关闭连接（投递确认）」、监听卡片可勾「收下后回 0x04 回执」，回执优先所以勾着等回执时投递确认勾选框直接禁用；两者接进既有表单字段，8 例 androidTest 全部先滚动到页尾再断言、主流程仍在首屏）、
  发送卡可以在途取消（W6-49：`SourceSyncSendLauncher` 只做 `Job` 记账、不持信封与口令，`sync.send.cancel` 按钮只在发送中可用，取消后状态回 Idle 且不产生失败码、释放单飞后可立刻重发、没在发时是 no-op；JVM 8 例 + androidTest 6 例）、`transfer serve` 的接收预算可调（W6-50：`--budget-ms` 默认仍是 15000 ms、取值 100..600000、只对 serve 生效，非法值报 `invalid-budget-ms:<值>`，`--json` 多一个 `budgetMs` 字段、文本模式多一行 `budget: N ms`；19 例单测 + 验收脚本 S1/S2 分别断言「预算到点报 `transfer-timeout`」与「命令值被原样回显」）、跨机（非回环）的第一个入口——显式单播主机（W6-51：`transfer serve --bind ADDR` 与 `transfer send|serve --allow-non-loopback`，同意后只接受一个单播字面量，通配 / 广播 / 组播 / 保留段 / 主机名仍在建 socket 之前就拒掉、因此不触发防火墙弹窗；复用冻结的 `not-loopback` 码、把诊断写进拒绝句子的取舍，已作为对 W6-47 ADR §4.5 第 2 条的显式偏差记进 `docs/cross-device/W6-51-EXPLICIT-HOST.md`；40 例单测；跨机证据 E1–E6 仍 NOT_RUN）、Android 监听端也可以绑一个显式单播地址（W6-52：监听卡的 `sync.listen.host` 输入框 + `sync.listen.allow-host` 复选框，与 Windows W6-51 同名同义——留空仍是 127.0.0.1，同意后只接受一个单播字面量，通配 / 广播 / 组播 / 保留段与主机名在建 socket 之前就拒，码仍是 `not-loopback` 并由四条 detail 句子承载诊断（与 W6-52 之前的拒绝句逐字相同的那条保留给「没开开关」）；地址判定收在一处 `SourceSyncHostAddress`，界面层只原样转交不 trim 不判；JVM 14 + 5 例、androidTest 3 例；发送端与拨号接收卡的同类开关见 W6-52b）、Android 监听端可以要求对端口令（W6-53：监听卡的 `sync.listen.auth` 开关 + `sync.listen.secret` 口令框（密码遮罩、只进内存、`toString` 打 `secret=<redacted>`），与 Windows `transfer serve` 的 `--authenticate --secret-env` 同名同义——四个线上码 `auth-required` / `auth-mismatch` / `auth-replayed` / `auth-secret-unavailable` 原样透传、界面不新增码；开了认证却没填口令时在**建 socket 之前**用本地码 `listen-secret-missing` 拒掉，工厂的 `open` 一次都不调；JVM 5 例 + androidTest 3 例）、Android 监听端的等待预算可调（W6-54：监听卡的 `sync.listen.budget` 输入框，一个框管两段等待——等第一条连接与连上之后每次读，范围 100..600000 毫秒、留空仍是 15000，与 Windows W6-50 的 `transfer serve --budget-ms` 同值同义；非法值在**建 socket 之前**用本地码 `listen-budget-invalid` 拒掉，工厂的 `open` 一次都不调；预算只决定本地等多久，不进信封、不进 tag 帧、不进回执；JVM 5 例 + androidTest 4 例）、门禁补钉三套件（W6-55：`SourceSyncReceiptTest` 33 例、`SourceSyncHostAddressTest` 14 例、`SourceSyncListenerControllerTest` 43 例进 `--required-suite`，33 → 36 个套件；改完同步跑了 `.github/scripts/tests` 的 54 个 unittest 全绿）、Android 拨号侧也有显式单播地址入口（W6-52b：发送卡的 `sync.send.allow-host` 与「接收」卡的 `sync.receive.allow-host` 两个复选框，把 W6-52 在监听端做过的同一件事补到拨号方向——判定仍只有一处 `SourceSyncHostAddress`，只是加了个 `verb` 参数（监听端说「绑定」、拨号端说「连」），所以「开关关着」时那句拒绝文案与 W6-23 起的原文逐字相同；同意后只接受单播字面量，通配 / 广播 / 组播 / 保留段与主机名在拨号之前就拒，码仍是 `not-loopback`、诊断由四条 detail 句子承载；控制器自己不判地址也不 trim，只把开关原样转交；JVM 3 + 3 例、androidTest 4 例；真实两机仍 NOT_RUN）、门禁补钉第四件（W6-56：`com.mediahub.core.common.sync.SourceSyncTransferClientHostTest` 11 例进 `--required-suite`，36 → 37 个套件；钉的是拨号侧那条地址判定——开关关着时拒绝句必须与 W6-23 起的原文逐字相同、通配 / 广播 / 组播 / 主机名在拨号之前就拒、本机一次都不真拨非回环地址；改完同步跑了 `.github/scripts/tests` 的 54 个 unittest 全绿）、Android 回环四维组合矩阵（W6-57：`SourceSyncTransferMatrixTest` 共 20 格，把 TLS / 认证 / 回执 / 投递四个开关放在同一条真实回环 socket 上逐格跑——每格起一枚真监听端与一枚真客户端，断言外部可观察结果与稳定码；回执开了就压掉投递（`delivery = null`）、口令错的真相只落在监听端（发送端不读回话，只能报成功）、TLS 之后四码与明文逐字相同；每个开认证的格子都必须同时宣布挑战（tag 的 MAC 输入是「挑战 ‖ 信封」，没有挑战就没有 nonce，发送端本地 `auth-required` 且一个字节都不写），JVM 20 例、进 `--required-suite`（37 → 38 个套件）、真实两机仍 NOT_RUN）、接收端也能中途取消（W6-58：接收卡的 `sync.receive.cancel` 按钮只在接收中可用，取消了不是「等超时」——先置位再关掉本地连接，被阻塞的读立刻返回，界面回 Idle 且不留任何失败码；本地码 `transfer-cancelled` 只活在进程内，不进跨机五套码集合（`SourceSyncTransferReasons.ALL` 仍是 10 个）；取消后可立刻再收一次，没在收时是 no-op；JVM 6 + 5 + 8 例、androidTest 4 例；真实两机仍 NOT_RUN）、Android 有了第一个配对入口（W6-59：设置页的「配对设备」按钮进入页内托管的配对页（tag `pairing.entry` / `pairing.screen`），贴 `mediahub://pair?...` 链接后按 `PairingLink.parse` 核对——合法链接只显示设备标识、公钥指纹（16 组 4 字符大写）与剩余秒数，**只核对链接、不连接对端**（第二段已在 W6-59b 实现）；七类失败（`pairing-link-empty` / `not-a-pairing-link` / `pairing-link-too-long` / `not-base64url` / `payload-invalid` / `expired`）全部原样透出 core:common 的契约码，本层不自造 Android 专用码，核对成功也不把挑战或链接原文写进状态与结果行；JVM 13 例、androidTest 7 例、进 `--required-suite`（40 → 41 个套件）、真机仍 DEVICE_UNVERIFIED）、配对入口的第二段「真正拉一次邀请」（W6-59b：`PairingFetchPort` 只有四个参数、没有第五个信任根 —— 链接里那一枚指纹同时用于 TLS 1.3 SPKI 钉扎与载荷指纹校验；`PairingLinkController.verify()` 仍然一个字节都不发，`fetchInvitation()` 才做一次 TLS 连接，且先过三道闸门（没核对过 → `pairing-not-verified` 不拨号；链接里没有端口 → `pairing-fetch-unavailable` 不拨号；上一次还在途 → 返回 false 且只拨一次），两个前置条件码只属于本层、不进 core 的五个码集合；拉回来的邀请按核心码原样透出（`fingerprint-mismatch` / `challenge-mismatch` / `lifetime-exceeded` / `payload-invalid`），状态行与结果行都不写挑战、指纹原文与链接原文；配对页新增「拉取邀请」按钮（`pairing.fetch`，未核对或在途时禁用），并在页尾写明「不写任何凭据、不建立同步」；JVM 由 13 例加到 22 例（W6-59b 增 9 例）、androidTest 由 7 例加到 12 例（W6-59b 增 5 例）、core 侧 `PairingTls` + `PairingTransportTlsTest` 13 例一起进 `--required-suite`（41 → 42 个套件）、真机与真实跨端拉取仍分别是 DEVICE_UNVERIFIED 与 NOT_RUN）、
   配对入口的第三段「本机可被连的地址」（W6-60：把 `PairingAddressCandidates` 接上 Android 网卡枚举 —— 新增 `PairingAddressEnumerator`（`fun interface PairingNetworkInterfaceSource` + `JvmNetworkInterfaceSource` 真读 `java.net.NetworkInterface`）与纯展示的 `PairingAddressSummary`，页面页尾多一块只读的「本机可被连的地址」，**没有任何「开始监听」按钮**、不 bind 不 dial，与 Windows 权威实现 `PairingAddressCandidates.cs` 的 display-only 立场同义；接口分类顺序回环 > 隧道（`virtual` / `pointToPoint` / `tun|tap|ppp|ipsec|pptp|l2tp|wg` 前缀）> 无线（`wlan|wl|wifi|swlan` 前缀）> 有线，地址只收 IPv4 与 Windows 一致；枚举异常一律落既有码 `address-enumeration-failed`、空表落 `no-usable-address`（两者刻意分开），适配层从不抛出、不自造 Android 专用码；地址流与链接状态是两条独立 `StateFlow`，候选层的 9 例单测与跨端黄金向量一字未动；JVM 8 + 5 + 6 例、androidTest 7 例、进 `--required-suite`（42 → 43 个套件），真机网卡组合仍 DEVICE_UNVERIFIED）、
   监听卡的「取消这一次接收」（W6-61：缺口表 #8 的后半条补齐 —— 监听卡原先只有「停止监听」，按下「等一次发送」后没有退路；**取消不能借用 `close()`**，因为那会永久废掉监听端口、并把用户的动作翻译成 `listener-failed`。做法是给 `SourceSyncTransferListener.receiveOnce` 加第五尾参 `cancel: SourceSyncCancellation? = null`，把 `accept()` 切成 `ACCEPT_SLICE_MS = 50` 的短切片轮询（总 deadline 仍是 `acceptTimeoutMs`、到点仍报 `transfer-timeout`），accept 成功即 `attach(socket)`、`finally` 首行 `detach`；协议层自己把「连接被本地关掉」折成 `io-failed` 的那条路径也在 `receive(...)` 的 Failed 分支统一改判（只改写失败结果，已收全的信封不被晚到的取消抹掉）。取消沿用 W6-58 的本地码 `transfer-cancelled`，五集跨机码表一字未动；界面层取消把状态置回 `Listening`（不是 `Idle`）且 `codeOf == null`，监听仍开着、可立刻再等一次；`listener-failed` 从此只剩「真的 close 过」一种来源；新增 `SourceSyncListenLauncher`（与 `SourceSyncReceiveLauncher` 同形，取消不关监听）+ `sync.listen.cancel` 常驻禁用按钮；JVM 7 + 3 + 7 例、androidTest 6 例、进 `--required-suite`（43 → 44 个套件），真实两机取消行为仍 NOT_RUN）；
   离线加密归档的读与写（W6-62：把 Windows ADR-S005 的 `.mharchive` 契约移植到 Android `core/common` —— 缺口表里「离线加密导入导出」在 Android 侧此前是零（`sync` 包三十个生产文件无任何 `Archive*` 对等物），本轮新增 `archive` 包六个纯内存文件：`ArchiveError`（十二个稳定码，与 Windows 同名同序）、`ArchiveKdf`（PBKDF2-HMAC-SHA256、salt 16 B、密钥 32 B、迭代下限 600 000）、`ArchivePassphrase`（最短 12 字符 + 二十四条弱口令表 + 单字符/全数字拒绝）、`ArchiveHeader`（`MHSYNCA1` + 大端 int32 长度 + 明文 header，固定字段序）、`ArchiveReader`（十步判定序，框架错误先于口令错误）、`ArchiveWriter`（口令 → 凭据 → 迭代数 → 载荷上限五步判定序，写侧拒绝而不是静默剥掉凭据）。AAD 是 `magic + BE int32 + headerJson` 原字节，与既有 `.mhbackup`（magic `MHBK`、salt 32 B、AAD 是字符串）是两套不可互换的格式；零新依赖（`javax.crypto` 的 `PBKDF2WithHmacSHA256` + `AES/GCM/NoPadding`）。用临时 net10.0 生成器（`D:/mh-verify/archive-vectors`，ProjectReference 指向权威 `MediaHub.Sync.csproj`）冻结黄金向量落 `core/common/src/test/resources/archive/windows-archive-vectors.json`（49950 B）：header 161 B 逐字节相同、archive 1282 B / sha256 `17514e08…ee21` 由 Kotlin 复算逐字节相同、19 条错误向量与 9 条 writerCases 逐条同码、口令策略二十四条逐字同序；另补纯 Kotlin 回环 23 例（篡改三处、双侧凭据拒绝、口令 11 拒 12 收、中文口令、归档字节不含明文）。顺带修掉一个跨端契约真缺陷：`"secrets": null` 在 Kotlin 里是非 null 的 `JsonNull`，第一版会把 Windows 允许写的信封判成 `secrets-not-allowed`，已改为同时排除 `JsonNull`。JVM 15 + 23 例、进 `--required-suite`（44 → 46 个套件）；未接 CLI/界面/数据库、未上真机、真实两机搬运仍 NOT_RUN）、加密归档接进 Android 导入入口（W6-63：把 W6-62 的读端接到既有那条导入链上——选文件 → 预览 → 逐条允许 → 应用，不新造第二条流程。分流落在 `core/database` 的 `SourceSyncDocumentInput`：前 8 字节不是 `MHSYNCA1` 就当明文原样走老路径（宽松 UTF-8 → codec → 网关，`bytes.toString(Charsets.UTF_8)` 逐字节不变），是归档且没口令就报 `passphrase-required` 且网关零调用，有口令则 `ArchiveReader.tryRead`，失败码（结构 7 个、口令策略 2 个、`wrong-passphrase-or-tampered`、`malformed-payload`、`secrets-not-allowed`）原样透出，错口令与篡改同码、不造 oracle。接在 `SourceSyncTransferImportService.importEnvelopeBytes` 前面一处，拨号路与监听路同时受益；传输路没有口令通道，所以线上真收到归档只报 `passphrase-required` 而不是解开它——「口令不过网」是有意的。界面侧选文件改成读字节（原 `readEnvelope` 只读文本会把二进制读坏，已删），`SourceSyncArchiveController` 只在私有字段暂存密文、对外只暴露 `pendingByteCount`，口令只活在口令卡的局部 `remember` 里、用完即弃；`SourceSyncImportCopy` 加两条中文文案且 `blockedText` 返回自身，ArchiveError 原码只出现在错误行。与 Windows `SyncCliRunner.TryResolveEnvelope` 有两处有意差异并写进文档：没有退出码分类（Android 没有退出码，码本身就是分类）、没有 `archive-not-supported-by-plan`（Android 的预览发生在解密之后，这条分支没有调用方）。JVM 12 + 8 例、androidTest 5 例、进 `--required-suite`（46 → 47 个套件）；导出侧零实现、真实两机搬运与设备侧 Conscrypt 耗时仍分别是 NOT_RUN 与 DEVICE_UNVERIFIED）、导出侧的「另存为文件」（W6-64：把 W6-62 的写端接到导出卡上，补的正是 W6-63 留下的「导出侧零实现」——不新造导出管线，复用的还是发送卡那条 `AndroidSourceSyncService.export()`，只是多接一个出口。口令留空 = 明文信封，交出的是发送卡那份 JSON、`plaintextExportKeepsTheExportedJsonWithoutReEncoding` 断言逐字节相等（不重新编码）；填口令 = `ArchiveWriter.write` 包成 `.mharchive`，迭代数 600 000、归档头时间戳取信封自己的 `createdAtEpochMs`（对齐 Windows `SourceSyncSession.Export` 的 now 语义）；口令策略 / 凭据拒绝 / 载荷上限一条都不复制，全由写端判，`ArchiveException` 的码原样透出（`passphrase-too-weak` / `passphrase-empty` / `secrets-not-allowed`）。空白口令在核心层仍报 `passphrase-empty`，绝不悄悄退化成明文导出——界面层的「留空」是显式传 null，两件事分开。状态机 `SourceSyncArchiveExportController`: Idle → AwaitingPassphrase → Ready → Saving → Saved | Failed`，生成物只活在 `Ready` 里、对外只暴露 `pendingByteCount`，写盘复用既有 SAF 设施 `BackupFileStore.write`，失败折成本层两个本地码 `archive-export-stream-unavailable` / `archive-export-write-failed`（五集跨机码表仍是 10 个）。与 Windows 有一处历史遗留：CLI 加密导出默认名是 `.mhsync`、Android 统一 `.mharchive`，同一字节格式、只是默认名不同，已在 §37.8 如实记。JVM 8 + 11 例、androidTest 7 例、进 `--required-suite`（47 → 48 个套件）；真实两机搬运与设备侧耗时仍 NOT_RUN / DEVICE_UNVERIFIED）；
   反向互操作：Android 写出的 `.mharchive` 由 Windows 读（W6-65：§35–§37 三节都是「Windows 权威实现 → Android 逐字节对照」的单向证据，
   本节补反方向——把真实 Kotlin `ArchiveWriter` 产出的 1164 B 归档（sha256 `72365f67…4a15`，头部固定 161 B，信封含中文名「家庭 NAS（客厅）」与全角括号、
   未知 sourceType `acme-nas`、缺省 `accountScope` 与 `secrets`、多端点含非主用、一条墓碑）挂进 Windows 测试工程，新增 `ArchiveAndroidInteropTests` 8 例读它：
   逐字段、未知类型原样、字节钉扎、错口令与篡改同码、框架错误优先于口令、归档不含明文；顺带补上 Android 写端 8 MiB 拒绝的行为证据（此前只有常量断言）。
   生成器跑完即删、资产是唯一事实来源；本机 C# 1585 通过（W6 分支）/ Android core/common 596 例。唯一新发现写在 `docs/cross-device/W6-65-ANDROID-ARCHIVE-INTEROP.md` §5：
   `System.Text.Json` 把 `+` 转义成 `\u002B` 而 kotlinx 原样写，头部「同值但不同字节」，GCM 认证的是磁盘原字节所以无害——
   教训是不要用「重序列化后字节相等」当跨语言契约判据；真实两机搬运与设备侧耗时仍 NOT_RUN / DEVICE_UNVERIFIED）；
   归档扩展名统一（W6-66：W6-64 的导出卡把 Android 的加密归档默认名定成 `sync-envelope.mharchive`，而 Windows CLI 从 ADR-S005 起一直写 `.mhsync` —— 两端是**同一套字节格式**（magic `MHSYNCA1`、PBKDF2 600 000 轮、AES-GCM、AAD = magic + BE int32 + headerJson），差别只在默认名一个字。
   本轮只做命名归一：CLI 默认名改为 `sync-envelope.mharchive`，旧名降级为 `SyncCliRunner.LegacyArchiveFileName` 只读兼容；**不加 CLI 参数、不加读端扩展名白名单**——两端读端本来就按前 8 字节 magic 嗅探、从不按扩展名分支，加白名单反而会破坏「明文信封改名成 `.mharchive` 仍按明文读」这条行为。
   界面侧同步页选择器改为 `PickFileAsync([".json", ".mharchive", ".mhsync"])`、两处说明文案跟着改；Android 侧只改提示文案（`SourceSyncImportCopy.PICK_HINT` 说清「扩展名只是提示，真正的依据是文件内容」），不改任何行为。
   三个新 C# 用例分别钉「规范名落盘且旧名不再写」「旧后缀归档仍能读」「明文信封改名成归档后缀仍按明文读」，后两条是反向对照（只钉默认名变了的话，把读端改成按扩展名分支也能绿）；验收脚本 14 → 16 项、`SyncCliTests` 36 → 39 例。
   本机 C# 1588 通过 / 0 失败（1585 → 1588）、验收 16/16 PASS、Android 三模块 596 + 192 + 354 = 1142 例全绿；§37.8 第 4 条与 §37.9 第 3 条已回标关闭。真实两机搬运与设备侧耗时仍 NOT_RUN / DEVICE_UNVERIFIED）；
   跨语言文本边界契约（W6-67：W6-62/63/64/65 的归档契约此前只建立在「两边都收到 ASCII 与合法 UTF-16」这条默许假设上，本轮把假设写成契约——
   空白统一为 Unicode White_Space 属性的 25 个 BMP 码点（JVM 的 `Character.isWhitespace || isSpaceChar` 多收 U+001C–U+001F 而少收 U+0085，Java 的 `String.trim()` 又只剥 ≤U+0020；两端各多一个 `WireText` 显式码点表，五个消费点全部改用它），
   大小写只折 ASCII（JVM `equalsIgnoreCase` 会把长 s U+017F 折成 s、把开尔文 U+212A 折成 k，.NET `OrdinalIgnoreCase` 两个都不折，所以弱口令表与 kdf 名判定都不再用语言自带的折叠），
   孤立代理项在口令策略、信封读写与归档头解析上面全部拒（此前 Windows 派生 PBKDF2 直接抛未捕获的 `EncoderFallbackException`、Android 用 `PBEKeySpec` 静默换成 `?`，写出一份对端永远读不开的归档；C# 读端 `JsonDocument.Parse` 收下的转义孤立代理项会在 `GetString()` 抛 `InvalidOperationException` 穿透调用方，写端 `Utf8JsonWriter` 会把它静默改写成 U+FFFD）；黄金向量新增 `edges` 段 10 组（25 个空白码点 / 13 条空白候选 / 9 个 kdf 名 / 6 组大小写 / 7 个代理项 / 11 条口令 / 10 个头部变体 / 11 个信封变体 / 4 条写侧拒绝 / 5 条归档口令），老 12 段逐字节不变；
   两端各 11 例新用例逐条消费 `edges`，本机 C# 1599 通过 / 0 失败（1588 → 1599）、Android 三模块 607 + 192 + 354 = 1153 例全绿；`--required-suite` 48 → 49；真实两机搬运与设备侧耗时仍 NOT_RUN / DEVICE_UNVERIFIED）；
   8 MiB 上限附近的真数据穿越 AES-256-GCM（W6-68：归档层从 W6-62 起就有 8 MiB 载荷上限，但两端此前只有「超限就拒」的用例（Kotlin 用 9 000 000 字节、C# 用 `MaxPayloadBytes + 1`），
   从没验证过**恰好落在上限**的载荷能不能走完加密、写盘、读回、GCM 校验这条链路——写端判据是 `payload.size > MAX`、读端是 `cipherLength > MAX`，任何一处写成 `>=` 都会让合法的 8388608 B 载荷被拒，
   而既有用例全是 9 MB 级、永远碰不到这个边界。做法是只存**配方与哈希**、不把 8 MB 归档入库：一个 source 的 ASCII `displayName` 重复到精确长度（`displayNameLength = 8388242`）令载荷恰好 8388608 B，
   用固定 salt（0..15）/nonce（16..27）让两端手工加密出**同一份**归档（两端 `write()` 都自取随机 salt/nonce，所以真实写端只能断言「写→读回语义相等」），向量 `nearLimit` 段只记长度与 sha256；
   Kotlin 与 C# 各 5 例同义用例（载荷 sha256 `f6bc78f3…ba11ae`、归档 8388797 B / sha256 `b47b3cc3…2edc287`、头部 161 B / prefix 173 B、恰好上限可写可读、MAX+1 写端拒、读端在解密前就拒超长密文）；
   本机 C# 1604 通过 / 0 失败（1599 → 1604）、Android 三模块 612 + 192 + 354 = 1158 例全绿；`--required-suite` 49 → 50；真实两机搬运与设备侧耗时仍 NOT_RUN / DEVICE_UNVERIFIED）；
   配对侧文本边界统一到共享 `WireText`（W6-69：W6-67 把归档侧的口令/头部/信封文本边界写成了跨语言契约，但**配对侧**是另一套代码——Kotlin `core/common/src/main/kotlin/com/mediahub/core/common/pairing/` 与 C# `windows/src/MediaHub.Sync/Pairing*.cs` 各自在用语言自带的 `isBlank()` / `trim()` / `ignoreCase` / `uppercase()` / `CASE_INSENSITIVE_ORDER`，而这些语义两端并不一致：同一份 `deviceId` 会一端判空一端不判空、同一份 `ephemeralUrl` 会一端 `ok` 一端 `bad-url`。本轮把配对侧全部对外契约调用点换到共享 `WireText`（两端各扩 4 个助手），判据不是代码风格统一，而是「同一份输入两端必须给出同一个 reason」）；
   修掉的两个真实缺陷：①C# 读端对转义孤立代理项抛**非契约**的 `InvalidOperationException`（`JsonDocument.Parse` 接受、`GetString()` 才炸，穿透 `catch (JsonException)`），而 Kotlin 侧会一路静默接受 ⇒ 两端 `decode` 各加一次**文档级** `containsLoneSurrogate` 检查，命中即 `malformed-json`（未知字段里的孤立代理项也拒，因为重序列化会被静默改写成 U+FFFD）；②Kotlin 的 `validateEphemeralUrl` 先 `trim()` 再 `URI()`、C# 把未 trim 的原串直接交给 `Uri.TryCreate`，实测 .NET 容忍 U+0020/U+0009 前后缀但不容忍 U+0085/U+00A0 ⇒ 同一份 URL 两端结论分叉，现两端都先 `WireText.Trim`、主机判空改用 `WireText.IsBlank`；
   另修掉一处**向量自身的缺陷**：`expired` 那条链接按 `Now + LifetimeMilliseconds` 构造、却用冻结的 `frozenNowEpochMs` 去解析，等于从未真的过期（C# 孪生用例首跑 9/10 就红在这里），修法是让每条 link 向量自带 `nowEpochMs`——凡依赖外部时钟的向量，时钟本身也必须进向量；
   黄金向量新增 `textEdges` 段 10 组（25 个空白码点 / 14 条空白候选 / 8 组大小写折叠 / 9 条大小写变换 / 8 组前缀 / 8 组比较 / 7 个代理项 / 16 条链接 / 18 条载荷 / 7 个含代理项的载荷文档），老 11 段逐字节不变；两端各 10 例新用例逐条消费 `textEdges`，本机 C# **1614** 通过 / 0 失败（1604 → 1614）、Android 三模块 **622 + 192 + 354 = 1168** 例全绿；`--required-suite` 50 → 51；真实两机配对与设备侧行为仍 NOT_RUN / DEVICE_UNVERIFIED）；
   配对设备登记与解绑（W6-70：W6-59 / W6-59b / W6-60 把「核对链接 → 拉邀请 → 列出本机地址」做完了，但**配对结果没有落点**——Android 的 `core/` 与 `feature/` 生产代码里 `PairedDevice` / `pairingStore` 零命中，配对一次、App 重启就什么都不记得；而 Windows 从 ADR-S005 起就有完整实现（`PairedDevice` / `PairedDeviceRegistry` / `FilePairedDeviceStore` / `PairedDeviceListView`，12 条原因码 + 5 条存储码）。本轮把这一层搬到 Android 并对齐到「同一份磁盘格式、同一批文案、同一套码」：`core/common` 新增 `pairing` 包七个文件——`PairedDevice`（六字段 + `fingerprintDisplay` / `displayNameOrId` / `formatEpoch`）、`PairedDeviceStore`（4 成员接口 + 5 条存储码 + `PairedDeviceStoreException`）、`InMemoryPairedDeviceStore`、`PairedDeviceDocument`（**手工复刻 `Utf8JsonWriter{Indented=true}` 的字节**：CRLF、2 空格缩进、无尾随换行、ASCII 只转义 8 个字符、控制字符短转义、其余 ≥0x7F 走大写 `\uXXXX`）、`FilePairedDeviceStore`（原子写 `.tmp` → 复制 `.bak` → `Files.move`，坏档隔离成 `paired-devices.corrupt-<时间戳>.json`，**读永不抛**）、`PairedDeviceRegistry`（12 条原因码、`verify` 只核对不写盘、`register` 对已存在设备的指纹不符**绝不覆盖已钉指纹**、`forget` 写失败只返回 false）、`PairedDeviceListPresenter`（纯展示，行文案与 Windows 逐字同形）。feature/settings 新增 `paired/PairedDeviceController`（状态机 + 「忘记」两段式 + 存储出口）+ `PairedDeviceScreen`，设置页「同步与备份」区第 4 个按钮 `paired.entry`（「已配对设备」，页内托管、返回即回设置列表）。「忘记」逐字对齐 Windows `SyncPairingPresenter`：`askForget` 只组提示一个字节都不删、`confirmForget` 先清 pending 再删、**`cancelForget` 本身也是回执**（「取消」/「没有删除任何登记。」）；删失败/不存在落 `paired-device-unknown`。控制器把「读不到存储」折成本层唯一前置码 `paired-device-storage-unavailable`（不进 core 十二码、也不进跨机五集）。跨端证据是黄金向量 `paired-device-vectors.json`（36592 B / 17 根键，由临时 net10.0 生成器 `D:/mh-verify/paired-device-vectors/` 指向权威 `MediaHub.Sync.csproj` 产出，两树逐字节同一份；时间字段用 `{pairedAt}`/`{lastSeen}` 占位符，由用例按本进程时区展开——首版把生成机的 Asia/Shanghai 渲染串写死，windows-ci 与 Android 门禁在 UTC runner 上各红 2 例，改成占位符后两端 + UTC 复验全绿）与**两端各 14 例孪生用例**（Kotlin `PairedDeviceContractTest` 14 `@Test`、C# `PairedDeviceContractTests` 14 `[Fact]`，同名同义）：12 条原因码与 5 条存储码同名同序、12 条中文文案逐字、`create` 的归一化、`verify`/`register`/`capacity`/`forget` 的判定与写盘次数、`documentCases` 的字节长度/sha256/base64 三项全等、`loadCases` 的畸形/版本/容量/只读降级、`writeRejects` 的写入拒绝。三条被用例逼出来的修正：①**Windows 真缺陷**——`FilePairedDeviceStore.LoadLocked()` 直接对 `version` 调 `JsonElement.TryGetInt32`，遇到 `"version": "1"` 这类非 Number 会抛 `InvalidOperationException`（不是返回 false），违反该文件「读永不抛」的契约，一个手改档案就能让同步页崩掉，已加 `ValueKind != JsonValueKind.Number` 前置判断走 `Quarantine(MalformedJson)`；②Kotlin `PairedDeviceListPresenter.buildRow` 把 `displayName` 原样透传，而 Windows 是**解析后**名字（无名字退回 `deviceId` 前 8 字符），红在 `expected:<[abc]> but was:<[]>`；③用例自身两处：`describeCases` 里 `describe` 与 `describeSuffix` 不同时存在、suffix 必须用 `Contains` 而非 `EndsWith`（时钟偏移提示在「 · 来源 N 个」之前），以及 `documentCases.devices` 是**写入顺序**而 `getAll()` 返回**规范序**，重开比较前必须先排序。本机三模块 **636 + 192 + 367 = 1195** 例全绿（622/192/354 → +14 契约、+13 控制器）、`assembleDebugAndroidTest` BUILD SUCCESSFUL（+9 例 Compose 断言）、C# **1628 通过 / 0 失败**（1614 → 1628）、Kotlin 契约在 `-Duser.timezone=UTC` 下 `--rerun-tasks` 复验 14/14；`--required-suite` 51 → 53（`PairedDeviceContractTest` + `PairedDeviceControllerTest`），`.github/scripts/tests` 54 例 OK；真实两机配对与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED）；
  配对页第四段「对端身份卡片 + 显式登记」（W6-71：W6-59 / W6-59b 只做到「拉一次邀请」，W6-70 只做到「读 / 列 / 忘记」——两段之间缺的是「拉完之后对端是谁、要不要记下来」，所以拉邀请成功后配对结果永远进不了登记簿，W6-70 的已配对页在真机上是空的。本轮把 Windows ADR-S005 的 `PairingPeerCard` + `PairingSelfIdentity` 搬到 Kotlin：
  `core/common` 新增 `pairing/PairingPeerCard.kt`（5 字段卡片 record + 6 条 `card-*` 稳定码 + codec，`MAXIMUM_LENGTH = 2048`，`serialize` 复用 `PairedDeviceDocument.quote` 以与 `Utf8JsonWriter` 逐字节相同）与 `pairing/PairingSelfIdentity.kt`（`deriveFingerprint = SHA-256(UTF8("mediahub-device:" + trim(deviceId)))`，稳定派生、每次一样）；
  `PairingTransportClient` 新增 `fetchInvitationWithCard(...)`（**先读邀请并逐项校验通过后才自报身份，再尽力读对端卡片**；卡片写失败 / 读超时 / 老构建无卡片都只让 `peerCard = null`，绝不把已校验的邀请变成失败），既有 `exchange` / `fetchInvitation` / `validate` 逐字未动；
  `feature/settings` 的 `PairingFetchPort` 新增**带默认实现**的 `fetchWithCard(...)`（`fun interface` 仍只有一个抽象方法，老替身零改动），`PairingLinkController` 加可选 `registry` / `selfCard` 两参数 + `PairingPeerState` 五态（`NotChecked` / `NoCard` / `Unavailable` / `Reviewed` / `Recorded`）+ `registerPeer()`，`PairingLinkScreen` 在「清空」之后加「对端身份」区块（`pairing.peer` / `.state` / `.hint` / `.register` 四个 tag），生产路径在 `PairingLinkRoute` 内用 `ClientIdentityProvider` 取本机 deviceId 组装登记簿与本机卡片。
  **三条业务边界与 Windows 逐条对齐**：①登记的必须是**卡片里的稳定指纹**，不是邀请里那枚一次性证书指纹（否则下次配对必然误判 mismatch；Windows 注释原文「the invitation's fingerprint is the ephemeral certificate's」）；②指纹不一致时按钮恒不可点、`registerPeer()` 直接拒绝且**绝不覆盖已钉指纹**；③**不做自动登记**，用户点一次才写盘（首次配对 / 记录已更新 / 拒绝三种回执）。
  跨端证据：黄金向量 `windows-pairing-vectors.json` 从 128430 → **152051 B**（sha256 `b30d1f18`…`c6360cea`，老 12 段逐字节不变，尾部新增 `peerCard` 段：6 条序列化 + 27 条解码（接受 9 / 拒绝 18，覆盖全部 6 码）+ 5 条自身身份派生 + 1 条观察落点），两端各 7 例孪生用例逐条消费。**顺带修掉两个 Windows 真缺陷**（都由 Kotlin 逐字段写用例逼出，症状都是非契约异常）：`PairingPeerCardCodec.TryDeserialize` 缺孤立代理项前置检查（`JsonElement.GetString()` 抛 `InvalidOperationException` 而非 `JsonException`）已在根类型判定后加 `WireText.ContainsLoneSurrogate` → `card-malformed-json`；`schemaVersion` 写成字符串时 `TryGetInt32` 抛异常（`The requested operation requires an element of type Number`）已加 `ValueKind != JsonValueKind.Number` 前置判断。
  本机三模块 **643 + 192 + 381 = 1216** 例全绿（636 / 192 / 367 → +7 契约、+14 控制器）、`assembleDebugAndroidTest` BUILD SUCCESSFUL（+7 例 Compose 断言）、C# **1635 通过 / 0 失败**（1628 → 1635）、`--required-suite` 53 → 54（新增 `PairingLinkPeerTest`），`.github/scripts/tests` 54 例 OK；真实两机卡片交换与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED）；
   同步基线的持久化与多端点策略（W6-72：W6-71 为止 Android 的同步链只有「导入」一条，`AndroidSourceSyncService.apply()` 每次都现算 `store.listLocalSources()`，
   **没有「上一轮对端是什么样」的记忆**——`baseline` / `syncRound` / `BaselineStore` 在 `core/` `feature/` 的生产代码里零命中，而 Windows 从 W6-9 起就有六个文件 1948 行的完整一层。
   后果有两条：每轮退化成全量快照（`no-change` 只能靠本地修订号偶然命中），且 `normalizedEndpoints()` 把次要线路静默留在库里却从不告诉用户「这些线路没参与同步」。
   本轮把这一层搬到 Android 并对齐到「同一份磁盘格式、同一批码、同一套合并语义」：`core/common` 新增八个文件——`WireJson`（**手工复刻 `Utf8JsonWriter` 的字节**：8 个 ASCII 特殊字符走 `\uXXXX`、控制字符短转义、其余 ≥0x7F 写大写 `\uXXXX`、CRLF+两空格缩进、无尾随换行，另有括号深度扫描 `exceedsDepth`）、
   `SourceSyncContentHash`（规范 JSON 字段序 `accountScope`/`displayName`/`endpoints`/`sourceType`，端点按 `(sortOrder,url,isPrimary,enabled)` 排序、每项键序 `enabled`/`isPrimary`/`sortOrder`/`url`，SHA-256 取 64 位小写 hex）、
   `SourceSyncBaseline` + `SourceSyncBaselineCodec`（`CURRENT_SCHEMA_VERSION=1`、`MAX_ENTRIES=50000`、`MAX_FIELD_HASHES=64`、`MAX_DEPTH=16`、`MAX_DOCUMENT_CHARS=8 MiB`，读判定序逐条照抄 C#）、
   `ISourceSyncBaselineStore` + `SourceSyncBaselineMerge`（4 条存储码；合并而非替换、**拒绝倒退**、**拒绝同号不同内容**，被拒条目绝不改动已有内容）、`InMemorySourceSyncBaselineStore`、`FileSourceSyncBaselineStore`（`sync-baseline.json`、`{version:1,peers:[{deviceId,baseline}]}`、坏档隔离成 `sync-baseline.corrupt-<yyyyMMddHHmmss>[-N].json`、原子写 `.tmp`→`.bak`→move）、
   `SourceSyncEndpointPolicy`（`secondary-endpoint-not-imported`；`selectPrimary` 取「标记 primary 且 sortOrder 最小」否则 sortOrder 最小；只跳过**引用相同**的那一个主端点，重复行仍报）。
   **接线只改唯一写库入口与它外面那一圈**：`AndroidSourceSyncService` 加第 5 参 `baselineStore`，`apply()` 把**真正写入**的记录收进 `writtenRecords`（`createLocalSource` / `updateLocalSource` 返回成功之后才追加），返回前 `recordBaseline()` 写基线；
   三条语义边界都用测试钉住——①只有真正写入本机的条目才进对端基线（否则下一轮会错误地告诉对端「这条我已经有了」）、②零写入的一轮不碰存储（不产生无意义的 Unchanged 重写）、③坏存储绝不让导入失败（任何异常折成 `baseline-write-failed` 只作提示，`CancellationException` 仍重抛）。
   结果页多两行事实（tags `sync.apply.endpoints` / `sync.apply.baseline`）：未参与同步的次要线路条数与涉及来源数、基线已记或被拒的计数与原因，都从服务结果如实透到摘要；DI 在 `AppModule` 用 `FileSourceSyncBaselineStore(File(context.filesDir, "sync-baseline"))`。
   **两处跨语言统一**：①`SourceSyncContentHash.NormalizedScope` 从 `Trim().ToLowerInvariant()` 改成 `WireText.Trim` + `WireText.LowercaseAscii`——实测**全 Unicode 小写在 .NET 与 JVM 上无法一致**（U+0130 在 .NET 不变、JVM 给 `i`+U+0307；希腊 `Σ-A-Σ` 词尾 sigma 两端不同），基线是落盘格式只能统一到 ASCII-only（`SyncSourceLocalBridge` 的派生 id 种子串**刻意不改**，否则已入库 `syncSourceId` 全部漂移）；
   ②`baseline-too-deep` 的分类从「解析器异常消息里有没有 depth」改成**先扫括号深度再解析**——实测 .NET 对平凡截断的 `{` 报 `Expected depth to be zero at the end of the JSON payload.`（消息含 depth），于是 `{` 被误判成超深，而 JVM 没有 MaxDepth 选项只能预扫描，同一份坏输入两端不同码；改完 `{` 恢复 `malformed-json`、真正 17 层嵌套仍是 `baseline-too-deep`。
   跨端证据是黄金向量 `baseline-vectors.json`（**143420 B** / sha256 `e7354c83`…`22d4e0c`，由临时 net10.0 生成器 `D:/mh-verify/baseline-vectors/` 指向权威 `MediaHub.Sync.csproj` 产出，两树逐字节同一份）：16 根键、**连输入一起存**（record / baseline / digest / 待写入内容都在向量里），所以两端用例是从输入复算再比期望而不是抄答案。
   两端契约用例同名同义（Kotlin `SourceSyncBaselineContractTest` 12 `@Test`、C# `BaselineContractTests` 13 `[Fact]`，C# 多一条 `advance` 系列——依赖 `SourceSyncDigest`，Android 侧没有对等物），另加接线用例 `SourceSyncBaselineWiringTest` 7 例与 `SourceSyncImportSessionEndpointTest` 3 例。
   本机三模块 **655 + 199 + 384 = 1238** 例全绿（643/192/381 → +12 契约、+7 接线、+3 摘要）、C# **1648 通过 / 0 失败**（1635 → 1648）、`--required-suite` 54 → **57**，`.github/scripts/tests` 54 例 OK；真实两机基线搬运与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED）；
  同步摘要与两轮合并的 Android 对等物 + 导入路径的凭据闸门（W6-73 / W6-74：W6-72 之后 Android 有了基线存储，但 Windows 那套 `SourceSyncDigest` / `SyncRound` / `SyncRoundMerger` 在 Android 侧仍然零命中——「这一轮该推什么、该拉什么」算不出来；同时 `AndroidSourceSyncService.apply()` 从不看 `record.secrets`，对端信封里带着封好的凭据块时会被**静默写成一条没有凭据的来源**，而 Windows 的 `SourceSyncImportRound.Preview()` 是**无条件**把这些条目改判成 `secrets-require-approval` 留待审批；基线也只有写没有读。
  W6-73 补三个类型（`SourceSyncDigest.kt` 260 行 / `SyncRound.kt` 121 行 / `SyncRoundMerger.kt` 469 行），行为以 Windows 权威实现产出的黄金向量为准：`baseline-vectors.json` **143420 → 243491 B**（sha256 `b4dbd947`…`bea7eac6e5`，两树逐字节同一份），新增 `digestCases` 12 组 / `mergerCases` 22 组，Kotlin 与 C# 同名同义逐条消费（C# 不跳过 `windows-does-not-support-cloud-types`，只有 Windows 该报「这个云类型 Windows 不支持」）。
  过程中修掉两个真缺陷：①合并键按各自原始拼写建集合，本地 `A` 与远端 `a` 会产出两条决策，`SyncRoundResult.create()` 直接抛 `Sync round entry for a is in more than one bucket.`——改成按 ASCII 小写身份去重、**保留本地拼写**（向量钉住的就是这条）；②两端测试辅助都把 `secrets` 块丢了，`secrets-require-approval` 因此永远退化。
  W6-74 把闸门落在唯一写库入口上：新增共享判据 `SourceSyncSecrets.carriesBlock`（**`JsonNull` 不算凭据**，`ArchiveWriter` 的私有判据改成调它，两端同一条规则）、`apply()` 先算 `withheldIndexes` 再把 `gated` 候选喂给写循环与四桶分桶——被扣下的条目**既进不了写入也进不了 `ignored`**，结果里如实报 `secretsWithheldSyncSourceIds`；同时真的**读一次对端基线**并报 `baselineKnown` / `baselineEntryCount`（读失败只记「未知」，绝不让导入失败，`CancellationException` 仍重抛）。
  两条负向对照实测：删掉 `withheldIndexes` 分支 → 1 红；把 `gated` 换回 `plan.items` → 3 红（含 `expected:<[secrets-require-approval]> but was:<[up-to-date]>`）。
  本机三模块 **657 + 206 + 384 = 1247** 例全绿（655/199/384 → +2 契约、+7 闸门与读数）、C# **1650 通过 / 0 失败**（1648 → 1650）、`--required-suite` 57 → **58**（新增 `SourceSyncSecretsGateTest`）；导入路径**仍未**做到「读上一轮基线 → 只请求变化」（本轮只把读数报出来），真实两机与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED）；
  规划器自身的跨端黄金向量（W6-75：`SourceSyncPlanner` 是唯一决定「这次导入能不能落库」的地方，却一直是两端**唯一没有向量对照**的判定层——C# 与 Kotlin 各写各的手写用例，把规则顺序换个位置，绝大多数输入仍给出同样答案，只有边界输入才分叉，而边界输入正是没人手写到的那些）；
  做法是把权威的 28 条判定做成向量 `plannerCases`：生成器每加一条就先跑 Windows 的 `Plan()` 再逐条比对 `Action/Reason`，不符直接抛异常，向量不可能悄悄失去它要证明的规则；`baseline-vectors.json` **243491 → 288781 B**（sha256 `5544a58f`…`ed0b12d2`，两树逐字节同一份）；
  覆盖：新建与无可归一化地址、未知与空 wire 类型、修订号三种走向、同号同内容与同号不同内容、身份 trim 与大小写、本地重复身份、账号作用域 null 与空白、显示名大小写敏感、端点 primary 与 sortOrder 两条择一规则、URL 归一化、认领（adopt）四条边界、墓碑四条、混合记录与删除的固定顺序、两条 Windows 不支持的云类型；
  两端各一条新用例逐条消费，断言分两层——先比 `expect` 意图（这条用例要证明的规则），再比整条候选的 11 个字段（身份 / 动作 / 原因 / serverId / sourceType / 是否认识的类型 / 归一化地址 / 本地与远端修订号 / 是否需要确认 / 候选 serverId 列表），只比动作会比出「两个都错得一样」的假绿；windowsOnly 的两条在 Kotlin 侧不整段跳过，而是断言「Android 认识且支持这些类型」；
  两条负向对照实测（两端各把自己产品代码里的内容比对取反）：Kotlin `up-to-date|intent expected:<[intent 0|NoChange/up-to-date]> but was:<[intent 0|Conflict/same-revision-different-content]>`，C# 同一条用例同一段期望/实际，改回后两端恢复全绿；
  本机三模块 **658 + 206 + 384 = 1248** 例全绿（657/206/384 → +1 规划器契约）、C# **1651 通过 / 0 失败**（1650 → 1651）；`--required-suite` 仍 **58**（新用例落在已钉住的 `SourceSyncBaselineContractTest` 里）；规划器**仍未**吃上一轮基线（「读基线 → 只请求变化」依然是下一轮的事），真实两机与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED）；
  一轮双向合并的只读预演（W6-76：判定层 `SyncRoundMerger.merge` / `SourceSyncDigest.fromEnvelope` 在 Android 上是**死代码**——W6-73 把三个类型补齐后，生产源码里仍然零调用（`git grep` 只命中测试），而 Windows 从 ADR-S005 起就有 `SourceSyncSession.PlanRound`（`SourceSyncSession.cs:305`），会话层与 CLI 都在用；也就是说判定层已经有了，却没有「先看再决定」的入口，Android 只能 `importEnvelope` 直接落库）；
  做法：把导出循环抽成 `buildLocalEnvelope()`（导出与预演共用同一条构造路径，否则两边的「本端摘要」会分叉），新增 `planRound(envelopeJson): SourceSyncRoundPreview`——解析失败返回带拒绝码的空预演且不抛；成功时先 `loadPeerBaseline` 取旧基线（为 null 用 `SourceSyncBaseline.EMPTY`，因为把 null 传下去会绕过 merger 的 `known == null` 判据），两端摘要都带基线进 `SyncRoundMerger.merge`；
  结果形状：`peerDeviceId` / `baselineKnown` / `baselineEntryCount`（这一轮**读到**的旧基线，不是保存后的条数）/ 补号与被跳过的来源 / `round` 三桶 + `pushCount` / `pullCount` / `hasWork` / `isEmpty`；四条边界写进 KDoc（不写来源、会补身份、基线只读不写、解析失败不抛）；
  10 例新用例（`SourceSyncRoundPreviewTest`），其中第 7、8 条成对——同一枚墓碑，基线认不认识决定它落 `ignored` 还是 `approval`，这是唯一能钉住「基线真的参与裁决」的用例；三条负向对照：`merge(..., baseline = null)` → 1 红、两端摘要都丢基线 → 3 红、预演里插一句写库 → 1 红（只读契约）；
  本机三模块 **658 + 216 + 384 = 1258** 例全绿（657/206/384 → +10 预演用例）、C# **1651 通过 / 0 失败**（本轮未改动）；`--required-suite` 58 → **59**（新增 `SourceSyncRoundPreviewTest`）；预演**仍不落库**（没有逐条批准 → 应用的那半条链）、基线**仍不进规划器**，真实两机与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED）；
  批准闸门（W6-77：W6-76 的预演能算出「哪几条要人裁决」，但 Android 侧**没有闸门**——Windows 的 `SourceSyncApprovalGate.Decide`（410 行）跑在 `SourceSyncImportRound.Preview` 与 `ApplyAsync` 之间，负责「永不许可的三类扣住、要确认的默认跳过、其余放行」，Android 连类型都没有，预演只能吐三桶计数，回答不了「我什么都不点会执行哪几条」）；
  做法是把闸门逐条移植到 `core/common`（`SourceSyncApprovalGate.kt` **297 行**：决策/条目/结果三个类型 + `fromCandidate` / `fromRoundEntry` 两个适配器 + 三个 `decide` 重载），判据顺序与 C# 一字不差——**先判永不许可（凭据 / 未知类型 / 本机不支持，显式允许也不放行）→ 再判动作不可执行 → 再看显式决策 → 没有决策时 `allow = !requiresApproval`**；`decide(round)` 只吃 `apply + requiresApproval` 两桶，`ignored` 根本不进闸门；行里 URL 取首选端点**原样**不归一化；
  跨语言证据新增三段：`approvalCodes`（三张清单写成字面值，两端先断言字面值再跑，避免复用各自常量自证）、`approvalCases` **23 条**（默认跳过 / 显式跳过压过默认执行 / 跳过压过允许 / 后写覆盖 / trim+大小写不敏感 / 三类永不许可 / 四条风险标记 / blocking 去重 / 三桶分区 / 两条空身份抛异常）、`approvalRoundCases` **7 条**（专钉 `fromRoundEntry`：kind→action 映射、首选端点原样、墓碑行不带 record 字段、ignored 不出现）；`baseline-vectors.json` **288781 → 328400 B**（sha256 `7ea77cc5`…`bbcb694`，两树逐字节同一份）；
  两端各一条新用例消费（Kotlin `approval_cases_match_the_windows_contract`、C# `ApprovalCasesMatchTheWindowsContract`，23+7 全跑不跳过），并把默认裁决接进 W6-76 的预演（`SourceSyncRoundPreview.gate` + `gateAppliedCount / withheldCount / blockingReasons / canApply`，四条新用例）；
  五条负向对照实测：默认放行改恒真 → 红、永不许可判定挪位 → 红、`primaryUrl` 不认 primary → 红、预演不跑闸门 → 4 红、C# 默认放行改恒真 → 红（`Expected: [] Actual: ["m-2"]`）；
  本机三模块 **659 + 220 + 384 = 1263** 例全绿（658/216/384 → +1 契约、+4 默认裁决）、C# **1652 通过 / 0 失败**（1651 → 1652）；`--required-suite` 仍 **59**（新用例落在已钉住的套件里）；闸门**仍不落库**（没有 `ApplyAsync` 的对等物）、基线**仍不进规划器**，真实两机与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED）；
  一轮落库（W6-78：W6-77 的闸门能回答「点确认会执行哪几条」，但 Android 侧**没有落库层**——Windows 的 `SourceSyncImportRound.ApplyAsync`（432 行）跑在预览与写入之间，负责把批准结果逐条写进库、并且**只在这一轮真的写进去之后**推进对端基线；Android 此前只有「导入整封信封」（`importEnvelope`，按规划器默认结论写）和「预演」（`planRound`，一笔不写），中间那段是空的）；
  做法是在 `AndroidSourceSyncService` 上补 `applyRound(envelopeJson, allowedSyncSourceIds, skippedSyncSourceIds)` + 回执 `SourceSyncApplyReport`（applied / skipped / withheld / refused 四桶 + `notApplied` / `summary` / `isRefused`），五条边界逐字对齐 Windows：名单**先允许后跳过**（同一身份两处都出现时跳过胜出）、永不许可三类即使显式放行也不写、删除类条目一律拒绝并记进 `refusedSyncSourceIds`（存储层没有删除方法，新增本地码 `local-delete-not-supported`）、基线只在本轮**真的写进库**之后推进且只收写入的记录、解析失败返回带 `rejectedReason` 的空回执而不抛；同一轮的「读基线 → 构本端信封 → 合并」抽成 `mergeRound` 供预演与落库共用，写库按**身份**（trim + ASCII 小写）查已有行，避免大小写不同的同一条来源在库里变两条；
  10 例新用例（`SourceSyncApplyRoundTest`）：默认写入并推进基线、要确认的默认跳过而放行后更新成功（`acknowledgedRisk` 为真）、带凭据与未知类型显式放行仍被扣住、删除类被拒绝且库里那行原封不动、跳过压过允许、基线只带真的写进去的那一条、存储层失败降级成 refused 而不抛、大小写不同也命中同一行、坏 JSON 三个计数全零且存储与基线零调用；
  三条负向对照：基线改从整封信封推进（而不是只从写入记录）→ 2 红、`decisionsOf` 里跳过与允许的追加顺序对调 → 1 红、写库改用原始拼写查行 → 1 红；
  本机三模块 **659 + 230 + 384 = 1273** 例全绿（658/220/384 → +10 落库用例）、C# **1652 通过 / 0 失败**（本轮未改动）、`--required-suite` 59 → **60**（新增 `SourceSyncApplyRoundTest`，`.github/scripts/tests` 54 例 OK）；仍未做「真两机跑一轮落库」、基线**仍不进规划器**、被扣条目与冲突条目的逐条裁决**仍没有界面出口**，真实两机与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED）；
  审批门禁的「跳过即不写入」（同一身份 allow 与 skip 并存时 skip 胜）、同步 CLI 的 `--root` 误指已存在文件改为稳定拒绝
  （`root-not-a-directory`，每份 JSON 带 `rootExisted` 区分「新建根」与「路径写错」）与导出路径规范化
  （`../` 解析后再回显，`--out` 指向目录给 `output-is-directory`）均已实现，
  `MediaHub.Tests` **1952 通过 / 0 失败**（其中 W6 新增 1474，= 1952 − 主线 478）；
  W12b 对抗性安全回归 66 例（畸形配对载荷、设备登记表在损坏/容量满/独占/只读时必须拒绝而不是静默清空、
  传输层声明长度不触发分配、`--json` 单文档、异常与 stderr 不含口令）；
  **尚未做**：二维码与扫码、跨机（非回环）配对与真实局域网传输（Windows 端已有显式非回环入口 W6-51，但一次真实跨机传输都没跑过；Android 的监听端（W6-52）与拨号侧两张卡（W6-52b）也都有同形状的地址闸门开关）、设备持久化、同步页/配对页/已配对清单的 GUI 证据
  （三者均为 `IMPLEMENTED_UNVERIFIED`，本机没人观看窗口时无法跑）、Android 端接收页的 GUI 证据与真实跨机（非回环）传输
  （Android 侧的契约/规划/导入导出/配对契约/分块传输协议/「回环传输 → 导入闭环」已就位，
  协议与 Windows 逐字节对齐，见 `docs/android-source-sync-transfer.md`；Windows 端已有可选的传输对端认证
  （Windows W6-24 / Android W6-25，五个稳定码与帧格式两端同名同序）；TLS 1.3 与公钥指纹钉扎两端也都就位（Windows W6-26 / Android W6-29，四个 `tls-*` 码同名同序，Android 用 SPKI 而非整证书算指纹），并有与 Windows 真子进程的双向联调（W6-32，JSSE ↔ SslStream）；仍缺：跨机（非回环）的真实证据——Windows 的地址闸门已由 W6-51 显式放开（`--bind` 加 `--allow-non-loopback`，只接受单播字面量），但一台机器证明不了它，E1–E6 全 NOT_RUN，Android 的监听端也已有同形状的地址入口（W6-52：`sync.listen.host` + `sync.listen.allow-host`，只收单播字面量）；拨号侧（发送卡与「接收」卡）的同形状开关也在 W6-52b 里补齐（`sync.send.allow-host` / `sync.receive.allow-host`）（Android 发送端的投递确认已由 W6-46 补上、界面开关见 W6-48，但默认仍关闭）；Android 侧已有回环监听端（W6-34：`SourceSyncTransferListener` 只绑回环、可连续 accept，`SourceSyncListenerImportService` 把它接进导入闭环，Windows 的 `transfer send` 可以直接推到 Android 的监听端口，界面入口也已就位（W6-36：同步页的「接收（监听）」区块可以开一个回环监听、等一次发送，收到的信封只进预览、写入仍要逐条允许后再应用；今天 App 里没有证书下发通道，所以 TLS 开关如实禁用、只能明文）；Android 端也已对齐回执帧（W6-40：`receipt-*` 四码与 Windows 同名同序，监听端只在信封解码成功后回一个裸 `0x04` 字节、gate 在端点层，拨号端可等回执，默认关时线上字节与 W6-22 的冻结向量逐字节相等；界面还没有开关）；导入页的两张接收卡片按 W6-41 移到页面末尾，首屏保留「选择文件 → 预览 → 应用」主流程（此前它们被插在按钮行之前，把主流程挤出首屏，CI 的 visual-instrumentation 上两次 Android run 就红在这 6 例首屏可见性断言上）；Android 也已是发送端（W6-42：同步页末尾的「发送（Android → Windows）」区块把本机导出的信封推给 Windows 的 `transfer serve`，可选 TLS 指纹钉扎 / HMAC 认证 / 等回执，默认全关时线上字节与 W6-22 冻结向量逐字节相等；本层只补 5 个「还没拨号就拒」的码，其余码原样透传；在途发送可以取消（W6-49：新增 `SourceSyncSendLauncher` 只做 Job 记账、不持信封与口令，`sync.send.cancel` 按钮发送中才可用，取消后状态回到 Idle 且不产生任何失败码，释放单飞后可以立刻重发；真实 Socket 中途取消与真机按钮仍是 `NOT_RUN` / `DEVICE_UNVERIFIED`），Android → Windows 的发送方向也还没和真 CLI 对跑）；三张卡（接收 / 监听 / 发送）另有 47 例 instrumentation 证据（W6-44 的 19 例、W6-48 的 8 例、W6-49 的 6 例、W6-52 的 3 例、W6-53 的 3 例、W6-54 的 4 例与 W6-52b 的 4 例：W6-52 那 3 例钉住地址框与开关在树里可交互、表单逐字回传、监听中两者禁用且端口行写实际地址；这 3 例本机没有设备/模拟器可跑，设备结论待下一次 CI；W6-49 那 6 例钉住「发送中才启用取消按钮、点完回到 Idle、失败行不出现」；端口闸门与「TLS 无证书就禁用」、口令框的 Password 语义、失败行与成功行文案，以及「不滚动也看得见选择文件 / 预览」的首屏不变式；本机无设备，设备结论只来自 CI 的 API 32 / 36 模拟器；W6-48 的两个协议开关同样先 performScrollTo 再断言，关掉时不影响主流程首屏））。
  **当前状态与解除条件**（残余项，均不是已知代码缺陷）：
  - **二维码与扫码**：未实现；条件为「生成配对链接 → 扫码 → 与 `PairingLink.parse` 的结果一致」，可在 JVM 侧自动化，尚未排期。
  - **设备登记跨重启持久化**：未实现（W6-70 已有读 / 列 / 忘记）；条件为「登记设备 → 重启 → 清单与指纹仍在」，属 Android 侧存储工作。
  - **跨机（非回环）配对与真实局域网传输**：`NOT_RUN`；条件为两台设备在同一网段，Windows `transfer serve --bind <单播> --allow-non-loopback`
    与 Android 监听端（W6-52）或反向拨号，把 E1–E6 全部跑一遍；单机无法证明，必须第二台设备或真机。
  - **同步页 / 配对页 / 已配对清单 / Android 接收页的 GUI 证据**：`GUI_UNVERIFIED` / `DEVICE_UNVERIFIED`；
    条件为人工在 Windows 客户端观察，以及 Android 真机或 CI 的 API 32 / 36 模拟器跑 instrumentation。
  - **Android → Windows 真 CLI 对跑**：`NOT_RUN`；同机 Windows `SyncCli` 子进程对跑已由 W6-35 覆盖，跨机命令行对跑与上面的局域网条件相同。
- **发布阻断**：许可证（见下节）未解决前不得正式分发；打包链路当前只有**未签名的便携 zip**，
  MSIX / 安装器 / 代码签名 / 干净机安装全部 `NOT_RUN`，逐项条件如下：
  - **代码签名**：`SIGNING_BLOCKED`，需受信任证书，且证书 Subject 必须与清单 `Publisher` 一致；
    自签名只能做测试、用户需自行信任，不解除本项。
  - **MSIX**：未实现（仓库内没有 `Package.appxmanifest`）；条件为先补清单与四段版本号，再在本机构建未签名包。
  - **干净机安装**：`NOT_RUN`，条件为一台没有 .NET 与 Windows App Runtime 的干净 Windows 机器或快照。
  - **便携 zip**：本机可从复制出来的目录启动；安装器 / MSIX 在缺少 Windows App Runtime 时的具体行为见
    [windows/docs/licensing/PACKAGING.md](windows/docs/licensing/PACKAGING.md)。

#### 服务器兼容与登录（2026-11-15 批次，Draft PR，未合并）

- 已在本地门禁验证（`EXECUTED_PASS`，`--rerun-tasks --no-build-cache`）：服务器地址协议/端口自动识别；
  Provider 错误码 → 中文文案（403 明确标注不是密码错误）；播放期 HTTP 403/404/429/5xx 结构化映射；
  Emby/fnOS 续播读取（Resume 端点 404/405 按能力缺失处理）与退出前最终 Progress；
  `RunTimeTicks` 标准/毫秒/秒三尺度归一（不可信值不显示）；反代子路径图片鉴权 scope；
  外挂字幕 `S_TEXT/*` codec 别名与仅给 `DeliveryUrl` 的判定；首页/媒体库重复或缺失 id 的响应去重并转错误态；
  SAF 访问异常统一转「重新授权目录」。
- `NOT_RUN`（需外部条件，不得视为通过）：
  - 真实 fnOS / Emby / Jellyfin 服务器的继续观看回写、Resume 读取与 403/404 行为：条件为可用测试服务器；
    本批次只用 MockWebServer 与本地夹具，未访问任何真实服务器。
  - 真实反代子路径（如 `https://host/custom`）图片加载：条件为部署一台带子路径的反代并观察是否仍 401。
  - fnOS 真机跨设备续播、外挂字幕实际加载、授权失效设备上的 SAF 重新授权：条件为真机与真实目录授权。
  - 缺 `PlaySessionId` 的兼容服：按 ADR-040 补充走 `mh-<uuid>` 末级兜底，服务端接受性待真实样本复核。
- 已知残留：未处理真实服务器的转码/直连策略差异；媒体库「闪退」目前只收敛了重复/缺失 id 路径，
  其它服务端畸形字段若仍触发 Compose 约束，需按新样本追加回归。

### 构建与测试

```powershell
pwsh -File windows/tools/fetch-libmpv.ps1    # 首次：拉取 libmpv（约 115 MB，不入库）
cd windows
dotnet build MediaHub.Windows.sln -c Debug -p:Platform=x64
dotnet test  MediaHub.Windows.sln -c Debug
```

CI 见 [`.github/workflows/windows-ci.yml`](.github/workflows/windows-ci.yml)：仅在 `windows/**` 变更时运行，
与 Android 流水线互相独立（Windows 改动不会拖慢 Android 验证，Android 改动也不消耗 Windows runner）。
（实测补充：workflow 申报的 `paths` 只含 `windows/**`，但在 PR #33 上（该 PR 已于 2026-11-11 合并）「只改 README 的提交」是否触发 CI 并不稳定 —— 11-06 的 `d65bcda`/`1d1456d2` 没有产生任何 run，11-08 的 `09c088a6` 与 11-09 的 `e02d0877` 则各触发 windows-ci + Android CI、`check-runs=4`；因此 PR 的必需检查以最近一次确实产生 run 的 head 为准。）
截至 `7740c01f`（2026-11-12；其 `windows/` 子树与 `main` 当前 head `fecabdd5` 逐字节相同 —— `git diff --stat 7740c01f origin/main -- windows/` 为空，因此这是 `main` 上那棵树的真实测量；`windows-ci` 的 `push` 只接 `feature/windows-*`，`main` 上的合并不会触发它，`main` 分支的 run 列表里只有 Android CI）：`MediaHub.Tests` **1973** + `MediaHub.WebDav.Tests` **104** = **2077 通过 / 0 失败 / 0 跳过**（windows-ci run **43249334935** 日志实测：`MediaHub.Tests: total=1973 baseline=1959 failed=0 notExecuted=0`、`MediaHub.WebDav.Tests: total=104 baseline=104`、`combined tests=2077`；比 W6 分支合入前的 1952 多 21 例 —— 12 例来自 `1ebd9ee2` 的 `ArtworkDiskCacheTests`（磁盘缓存上限与 TTL）与 `699a1f34` 的 `MpvSubtitleStyleTests`，另 9 例的归属未逐条核对）
（合并前的历史锚点：`e02d0877` 上 `478 + 104 = 582`，windows-ci run **42650762907**；`478 = 469 + 9`，9 例由 W14 诊断日志落盘带来，W35–W65 都是文档/脚本门禁、未再加 C# 用例）
（469 = 438 既有 + 31 例续播下限契约；历史口径 542 = 438 + 104 曾在 PR #33 里写过）。
这不是本地口径而是 CI 实测：`windows-ci` 现在把两个套件**分两步**跑并各自产出 trx，再按套件名断言下限
（`MediaHub.Tests` ≥400、`MediaHub.WebDav.Tests` ≥100，`failed=0` 且 `notExecuted=0`）—— 此前 WebDav 套件虽然被构建、
却从未被 `dotnet test` 指向，104 个用例在 CI 里长期空转（run 40019093231 起已修正，日志可见
`MediaHub.Tests: total=438` / `MediaHub.WebDav.Tests: total=104` / `combined tests=542`；此后 `4238edc` 又给 `MediaHub.Tests`
加了 31 例，CI 的 floor（≥400 / ≥100）因此仍有余量）。
W6 分支（合并前）上 `MediaHub.Tests` 为 **1952 通过 / 0 失败**（当时主线 478 = 438 基线 + 31 例续播下限契约 + 9 例 W14 诊断日志，加 W6 新增 1474：
W6-1…W6-14 合计 583（其中 W6-10 的接线 14、W6-13 的清单 UI 17），再加 W6-15 的 CLI 命令组 32、
W6-16 的回环传输 34、W6-17 的双向编排 22，另加 W12b 的对抗性回归 66、W6-18 的 transfer 命令组 19、
W6-19 的 presenter 35、W6-21 的 skip 语义 9、W6-20 的 `--root`/导出路径 18、W6-24 的传输对端认证 45、W6-26 的 TLS 与指纹钉扎 37、W6-30 的投递确认 19、W6-31 的恶意帧回归 36、W6-33 的传输卡片 presenter 29、W6-37 的回执帧与握手超时分类修正 35、W6-39 的同步页回执接线 27、W6-43 的回执控件与结果行 3、W6-50 的 `transfer serve` 预算 19、W6-51 的显式主机入口 40、W6-66 的归档默认名 3、W6-67 的跨语言文本边界 11、W6-68 的 8 MiB 上限 5、W6-69 的配对文本边界 10、W6-70 的配对设备登记 14、W6-71 的配对卡片与登记 21、W6-72 的同步基线契约与接线 22
—— 上列明细是历史累计口径，逐项相加与总数有出入，勿据此反推；总数以 CI 实测为准（W6 分支 `b937e39c` 的 windows-ci run 41873260398：`MediaHub.Tests: total=1952` + WebDav `104` = **2056**；主线 `e02d0877` 的 windows-ci run **42650762907**：`MediaHub.Tests: total=478 failed=0 notExecuted=0` + `MediaHub.WebDav.Tests: total=104` = **582**；`main` 血统 `7740c01f` 的 run 43249334935：`total=1973` + `104` = **2077**（更早的 `3d95c1d8`/run 43201950250 为 `total=1961` + `104` = `2065`））。
> **CI 现状（截至 `7740c01f`，其 `windows/` 与 `main` head `fecabdd5` 相同）**：`7740c01f` 上的 `windows-ci` 全部 job success（`main` 自身没有 windows-ci run，这是按树相同性借用的测量）；`main` head `fecabdd5` 的 Android CI run **45881609723** 的 attempt 2 三个 job 全部 success（attempt 1 因模拟器未起来、`Enforce visual instrumentation gate` 下游失败，重跑后通过）；主干 Android CI 在 `95fff582` 上首跑失败（visual-instrumentation API 32 的 `Run production visual paths on emulator` 报 `Error on ZipFile unknown archive`——装 Android Emulator 时下载包损坏，模拟器未起来 → `Require executed visual assertions` 退出码 1；同 run 的 API 36 为 success）——**已用重跑（attempt 2）证实为 CI 基础设施偶发失败：三个 job 全部 success，不是产品回归**。
`MediaHub.WebDav.Tests` 的 104 例同样适用于该分支（见 [PR #39](https://github.com/fwzm/MediaHub/pull/39) 正文的验证表）。

Android 侧（[`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml)）的单元门禁按模块、套件和方法核对。
`verify-unit-tests.py` 要求所有有测试源码的模块产出实际报告；必需套件以工作流中的
`--required-suite` 名单为准，`--require-complete-suites` 进一步核对各套件的全部测试方法。
删掉套件、只执行一个方法或把必需用例跳过，均不能视为通过。

2026-10-25 配对 TLS / 监听取消联合增量的本地强制回归：`core/common` **557**、
`core/database` **186**、`feature/settings` **336**，合计 **1079 项通过、0 失败、0 跳过**。
这是上述三个模块的范围，不能代替整个 Android 项目或真机验收。
其中 23 项实际启动 Windows `SyncCli` 的互操作测试已运行；配对 TLS 的 13 项测试则使用
本机受控 TLS 对端，不能替代完整的跨设备配对验收。
详见 [本轮证据与边界](docs/reviews/pairing-tls-listener-integration-2026-10-25.md)。

CI 在没有 Windows DLL 时，仅允许点名的 `SourceSyncTlsInteropTest`（11 项）和
`SourceSyncListenerInteropTest`（12 项）按环境条件跳过，且必须出现在报告中；其他单元测试
的跳过仍是失败。API 32 / 36 的仪器测试单独核对实际 checkout、报告哈希和必需方法，
包括配对拉取、地址展示与监听取消的全部 25 项界面断言。当前提交的 CI 状态以对应运行
及其原始证据为准，不能沿用其他提交或分支的绿灯。

Android 侧（[`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml)）的单元门禁同样按**名字**断言，
不是「打印了 PASSED 就算过」：`verify-unit-tests.py` 除要求每个有测试源码的模块都真跑过之外，还用
`--required-suite` 钉住 **60** 个套件（含跨端契约的 `PairingVectorsTest` / `PairingFrameTest` /
`WindowsGoldenInteropTest` / `SourceSyncPlannerTest`、`AndroidSourceSyncServiceTest`、`Migration4to5Test`、
`UpNextResolverTest` / `PlayerAutoplayTest`，W6-G 的 `PairingTransportClientTest` / `PairingTransportEndToEndTest`，
W6-F/W6-H 的 `SourceSyncImportLogicTest` / `SourceSyncImportSessionTest` / `SourceVerificationCoordinatorTest`，
以及 W6-J 的 `PairingMaliciousInputTest` / `PairingTransportSecurityTest` / `PairingCredentialLeakTest` /
`AndroidSourceSyncSecurityTest`，和 W6-22 的 `SourceSyncTransferVectorsTest` / `SourceSyncTransferRoundTripTest` /
`SourceSyncTransferLoopbackTest`，W6-25 的 `SourceSyncTransferAuthTest`、W6-29 的 `SourceSyncTlsTest`，W6-34 的 `SourceSyncTransferListenerTest`，W6-46 的 `SourceSyncDeliveryTest`，W6-49 的 `SourceSyncSendLauncherTest`，和 W6-55 补钉的 `SourceSyncReceiptTest` / `SourceSyncHostAddressTest` / `SourceSyncListenerControllerTest`，W6-58 的 `SourceSyncTransferCancelTest` / `SourceSyncReceiveLauncherTest`，以及 W6-59 的 `PairingLinkControllerTest`，和 W6-59b 补钉的 `PairingTransportTlsTest`，和 W6-60 补钉的 `PairingAddressEnumeratorTest`，以及 W6-61 的 `SourceSyncListenerCancelTest`，和 W6-62 的 `ArchiveVectorsTest` / `ArchiveRoundTripTest`，以及 W6-63 的 `SourceSyncArchiveImportTest`，和 W6-64 的 `SourceSyncArchiveExportTest`，以及 W6-67 的 `ArchiveEdgeContractTest`，和 W6-68 的 `ArchiveNearLimitTest`，以及 W6-69 的 `PairingEdgeContractTest`，和 W6-70 的 `PairedDeviceContractTest` / `PairedDeviceControllerTest`，以及 W6-71 的 `PairingLinkPeerTest`，和 W6-72 的 `SourceSyncBaselineContractTest` / `SourceSyncBaselineWiringTest` / `SourceSyncImportSessionEndpointTest`，以及 W6-74 的 `SourceSyncSecretsGateTest`，和 W6-76 的 `SourceSyncRoundPreviewTest`，以及 W6-78 的 `SourceSyncApplyRoundTest`），并用 `--require-complete-suites` 从源码里解析每个 `@Test`
方法、要求逐个都真的执行过 —— 套件被删、改名，或只跑单个方法（`--tests Suite.oneMethod`）都会失败。
W6-23 新增的 `core/database` 套件 `SourceSyncTransferImportTest`（19 例）不在 60 个钉住名单里，
但由 `--require-complete-suites` 与其他套件一起逐个方法核对（`core/database` 该模块 **261** 例、`core/common` **660** 例（含 W6-40 的 `SourceSyncReceiptTest` 33 例、W6-46 的 `SourceSyncDeliveryTest` 20 例、W6-52 的 `SourceSyncHostAddressTest` 14 例、W6-52b 的 `SourceSyncTransferClientHostTest` 11 例、W6-57 的 `SourceSyncTransferMatrixTest` 20 例与 W6-58 的 `SourceSyncTransferCancelTest` 6 例、W6-61 的 `SourceSyncListenerCancelTest` 7 例、W6-62 的 `ArchiveVectorsTest` 15 例与 `ArchiveRoundTripTest` 24 例、W6-67 的 `ArchiveEdgeContractTest` 11 例、W6-68 的 `ArchiveNearLimitTest` 5 例、W6-69 的 `PairingEdgeContractTest` 10 例、W6-70 的 `PairedDeviceContractTest` 14 例、W6-71 的 `PairingPeerCardContractTest` 7 例）、`feature/settings` **425** 例（W6-36 的 `SourceSyncListenerControllerTest` 43 例（W6-52 增 5 例、W6-53 增 5 例、W6-54 增 5 例）、W6-42 的 `SourceSyncSendControllerTest` 35 例（W6-52b 增 3 例）、W6-49 的 `SourceSyncSendLauncherTest` 8 例、W6-58 的 `SourceSyncReceiveLauncherTest` 8 例、W6-61 的 `SourceSyncListenLauncherTest` 7 例、W6-59 的 `PairingLinkControllerTest` 22 例（W6-59b 增 9 例），另有 W6-52b 增 3 例与 W6-58 增 5 例的 `SourceSyncReceiveControllerTest` 33 例、W6-70 的 `PairedDeviceControllerTest` 17 例（W6-80 增 4 例）、W6-71 的 `PairingLinkPeerTest` 14 例），门禁脚本本地口径合计 **2495** 个唯一用例（= 上一 CI 基线 2341 + W6-72 的 12 例契约用例 + 7 例接线用例 + 3 例摘要用例 + W6-73 的 2 例（摘要/合并契约）+ W6-74 的 7 例（凭据闸门与基线读数）+ W6-75 的 1 例（规划器判定契约）+ W6-76 的 10 例（一轮双向合并预演）+ W6-77 的 5 例（批准闸门契约 1 例 + 预演默认裁决 4 例）+ W6-78 的 10 例（一轮落库）+ W6-79 的 11 例（跨端删除 6 例 + 生产删除链 5 例）+ W6-80 的 6 例（基线忘记契约 1 例 + 忘记后重新判首轮 1 例 + 配对页忘记 4 例）+ W6-81 的 4 例净增（回执身份配对 1 例；写入口两张名单、回执四类计数、回执三段文案共 6 例，同时退休 3 例 `filterEnvelope` 用例）+ W6-82 的 4 例净增（core 拒绝清单 1 例；feature 逐条拒绝 2 例 + 计划/结果行文案 4 例替换 3 例）+ W6-83 的 3 例净增（core 逐条扣住 1 例；feature 扣住映射 1 例 + 区头/逐条行文案 1 例、改写 2 例）+ W6-84 的 2 例（下一步文案 1 例 + 复制身份载荷 1 例，另 1 例 instrumentation 不计入 JVM 口径）+ W6-85 的 2 例（预览页借同一张下一步表 1 例 + 预览页复制载荷拒绝位置键 1 例，另 1 例 instrumentation 不计入 JVM 口径）+ W6-86 的 4 例（取消记账 1 例、两次取消累加且取对端原因 1 例、取消无失败回退本地码 1 例、关监听清零 1 例，另 2 例 instrumentation 不计入 JVM 口径）+ W6-87 的 2 例（feature/server 真 Room 级联：默认源全链清理与默认重选 1 例 + 墓碑经同步层落库 1 例）+ W6-88 的 8 例（core 删除步骤码原样带出 1 例 + Missing 与 Failed 分开 1 例；feature 步骤码翻人话 1 例 + 八步中文名覆盖 1 例；feature/server 的 remover 七例重写净 +2 与真库步骤用例 2 例）；W6-89 的 2 例（四桶词汇表 1 例 + 写入区逐条 1 例）+ W6-96 的 3 例（接收口结构断言 1 例 + 金信封可写对照 1 例 + acceptOnly 零写入 1 例）+ W6-97 的 1 例（接收回执结构性禁令：回执类型不得有任何写入计数访问器）+ W6-98 的 8 例（删除链原因句：净化 4 例 + 回执同源 1 例 + 服务抄原因 1 例 + 服务层两例重写补消息与无消息返 null + 文案行尾 1 例 + 会话两条路径 1 例）+ W6-99 的 3 例（写入失败带异常消息 1 例 + 异常没消息时保持 null 1 例 + 结果行写入失败挂原因 1 例）+ W6-100 的 3 例（删除链日志：失败一行 warn 1 例 + 成功一行 info 1 例 + 凭据脱敏不变式 1 例）+ W6-101 的 3 例（一轮汇总日志：成功计数 1 例 + 坏信封原因码 1 例 + 汇总行不含名字/地址/凭据 1 例）+ W6-52 的 19 例、W6-53 的 5 例、W6-54 的 5 例、W6-52b 的 17 例、W6-57 的 20 例、W6-58 的 19 例、W6-59 的 13 例、W6-59b 的 9 例 + 补钉的 13 例与 W6-60 的 19 例与 W6-61 的 17 例与 W6-62 的 38 例与 W6-63 的 20 例与 W6-64 的 19 例与 W6-65 的 1 例与 W6-66 的 1 例与 W6-67 的 11 例与 W6-68 的 5 例与 W6-69 的 10 例已计入；上述数字已由 CI `uniqueTests` 实测确认（主线 head `b5cb1e9d` 的 Android CI run 40810929693：`uniqueTests` **2495**、`--required-suite` **60**、core/common 660 / core/database 261 / feature/settings 425 / core/logging 32、VI 每 job 148 例））；以上只是 JVM 单测，同步页三张卡的 Compose 断言另有 104 例 `androidTest`（W6-44 的 19 例、W6-48 的 8 例、W6-49 的 6 例、W6-52 的 3 例、W6-53 的 3 例、W6-54 的 4 例、W6-52b 的 4 例、W6-58 的 4 例、W6-59 的 7 例、W6-59b 的 5 例与 W6-60 的 7 例与 W6-61 的 6 例与 W6-63 的 5 例与 W6-64 的 7 例与 W6-70 的 9 例与 W6-71 的 7 例），走 CI 的 visual-instrumentation（API 32 / 36）而不计入这些数字）。
  跨端删除（W6-79：W6-78 的落库层遇到对端声明的删除只会拒绝并上报 `local-delete-not-supported` —— Windows 从 W6-10 起就会真删，`SourceSyncImportRound.ApplyAsync` 里判据是「记录为 null 就交给 `RemoveRemoteSourceAsync`」，而那个方法走的是**完整删除链**：删 servers 行只是第一步，凭据柜的 token、账号行、进度、字幕记忆、图标、会话都要清（原话是「a 『deleted』 source whose token is still on disk is not deleted」）。Android 的 `SourceSyncStore` 刻意没有删除方法（ADR-S001），所以本轮新增的是**能力接口**而不是往存储接口里塞方法：`SourceSyncSourceRemover`（`suspend fun removeSource(serverId): Boolean`，1156 B），`AndroidSourceSyncService` 多一个默认为 null 的第 6 个构造参数，判据四条逐条对齐 Windows —— 身份为空/本机没有 → `local-source-missing`、本地媒体源（`ServerType.LOCAL`）→ `local-media-source`、没有 remover → 仍按旧口径 `local-delete-not-supported`、remover 返回 false 或抛异常 → `local-source-remove-failed`，成功才 `applied++` 并记进 `removedServerIds` / `removedSyncSourceIds`，基线照旧**不因删除推进**；
  生产实现放 `feature/server` 的 `ServerSourceSyncRemover`（1924 B：`getServer` → `ServerRemoveHandler.remove(server)`，取消继续向上抛、其余异常折成 false），由 app 的 `RegistryModule` 用 `@Binds` 绑到接口上，`SourceSyncImportSession.production` 与 `SourceSyncImportViewModel` 各加一个透传参数（缺省 null ⇒ 既有测试与既有行为零改动）；
  验证是本轮的重点：`SourceSyncApplyRoundTest` 15 → 16 例（新增 6 例：允许的删除真的经 remover 删掉且基线不推进、本地媒体源一律拒绝、本机已经没有这条来源时拒绝、remover 失败折成拒绝而不抛、一轮里同时写一条删一条、对端墓碑与本机行拼写不同仍要能删掉），`ServerSourceSyncRemoverTest` 5 例（真的走完整删除链、身份 trim、未知身份不碰删除链、空白身份、删除链抛异常时返回 false）；四条负向对照里三条变红（去掉 `LOCAL` 判据 → `a_local_media_source_never_removed` 红；把 remover 的 false 当成功 → `a_failing_remover_is_reported_as_refused` 红；把「没有 remover」当成已删除 → `a_deletion_is_refused_because_the_store_cannot_delete` 红），第四条（把身份查找改成拼写严格相等）**保持绿**，因为跨端合并本身已在上游按 trim + 小写归并、发出的就是本机拼写 —— 这条守卫是防御性的，本轮把这个事实写进文档而不是假装它被用例钉住；
  本机 `core/common` **659** / `core/database` **236**（+6）/ `feature/settings` **384** = **1279** 例全绿，`feature/server` 34 例（+5）全绿，C# **1652 通过 / 0 失败**（本轮未改 Windows 侧）；`--required-suite` 仍 **60**（新用例落在已钉住的 `SourceSyncApplyRoundTest` 里，`feature/server` 不在门禁名单内）；仍未做：`applyRound` **尚未接进生产导入路径**（`SourceSyncImportSession` 的写入口仍是 `importEnvelope`，换成落库层要先让结果页能按身份映射到 serverId）、删除的界面出口、真实两机与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED）；
  跨端解绑（W6-80：目标③要求的「设备解绑」两端此前都只做了一半 —— 「忘记这台设备」删的是配对登记，那个对端的同步基线仍留在盘上。基线是「对端已经有什么」的本机记账，接口 `ISourceSyncBaselineStore` 过去只有 `Load` / `Save`；C# 的 `FileSourceSyncBaselineStore.ForgetPeer` 是具体类方法、只有 `SyncCliRunner` 的 `baseline forget` 命令在用，Kotlin 侧同名方法**零生产调用**（死代码）。后果不是报错而是**静默**：同一个 `deviceId` 重新配对后 `planRound` 读到过期基线，判 `baselineKnown=true`，对端的真实改动被当成 `already-applied` 跳过 —— 本轮用一条用例把这个现场钉住：旧基线（rev 9）+ 空本地 + 对端 rev 2 ⇒ 整轮 `round.isEmpty`，三个桶全空，界面一句话都不会说；
  本轮把 forget 提升成接口方法（C# `bool Forget(string)` / Kotlin `fun forget(String): Boolean`：空白身份抛 `ArgumentException`、文档写不动必须抛而不是返回 false、真删掉才 `WriteCount++`，File 与 InMemory 两个实现两端口径一致；旧的 `ForgetPeer` / `forgetPeer` 留成一行别名，`SyncCliRunner` 仍在用）；生成器新增 `baselineForgetCases` 9 例（忘记已知对端、未知对端、大小写与空格不敏感、忘掉最后一个对端后文档留空、连忘两次、空白身份抛错、重开进程后仍记得、文件不存在时不新建、文档损坏时一个都不忘），生成期先跑 Windows 权威实现再逐条比结果、文档字节与 quarantine，产物 353035 B / sha256 `61d4331a…161688`，与原向量前 328396 字节逐字节相同、只在末尾追加，因此整文件覆盖即可（**三处副本**：两树 `core/common/src/test/resources/sync/baseline-vectors.json` 与 `windows/tests/assets/baseline-vectors.json`，漏拷第三份的症状是 `KeyNotFound: baselineForgetCases`）；
  接线顺序是「先删登记、再清基线」（反过来会在中途留下「登记还在、基线没了」的假首轮）：Android `PairedDeviceController` 多一个 `baselineStore` 构造参数、`confirmForget` 成功后清基线并回报 `PairedDeviceForgetOutcome.baselineForgotten`，没有存储时改用 `FORGET_DONE_MESSAGE_WITHOUT_BASELINE` 明说「对端基线可能还留在盘上」，存储实例从 Hilt 的 `AppModule.provideSyncBaselineStore` 经 `SettingsViewModel` 传进 `PairedDeviceRoute`；Windows `SyncPairingPresenter` 多一个 `ISourceSyncBaselineStore?` 第三参、`SyncForgetOutcome.BaselineForgotten`，本轮给 `SourceSyncService` 加了 `Baselines` 出口（必须与 session 同一个实例，第二个 store 会和内存里的基线打架），`SyncPage.xaml.cs` 传入；两端文案逐字一致；
  用例：`PairedDeviceControllerTest` 13 → 17 例、`SyncPagePresenterTests` 37 → 40 例、契约测试 `SourceSyncBaselineContractTest` 17 → 18 例（9 个 forget 场景重放）、`SourceSyncRoundPreviewTest` 加一条「忘记之后同一信封重新判为首轮」（`baselineKnown=false`、`applyCount=1`、方向 `apply-remote-change`，预演仍不写存储）；负向对照三条全红（Kotlin 把基线结果硬编码成 false → 2 红、失败分支也清基线 → `anUnknownDeviceNeverTouchesItsBaseline` 红、C# 把清理挪到「登记是否真删掉」之前 → `AskForget_UnknownDeviceLeavesItsBaselineAlone` 红）；
  本机 `core/common` **660** / `core/database` **237** / `feature/settings` **388** = **1285** 例全绿，C# **1656 通过 / 0 失败**（1652 → +4）；`--required-suite` 仍 **60**（四条用例都落在已钉住的套件里）；仍未做：`applyRound` 仍未接进生产导入路径、被扣凭据/冲突/删除的逐条界面出口、基线仍未喂进 `SourceSyncPlanner`、「重新配对」不会提示基线被忘过、真实两机与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED）；
  跨端写入（W6-81：导入页此前是「预演在 `planRound`、写入在 `importEnvelope`」两条腿 —— `importEnvelope` 自己重新合并一遍信封、完全看不到用户在界面上点过什么，于是逐条裁决（放行 / 跳过）只影响过滤后的信封文本，`applyRound` 里那套「闸门裁决 + 扣住凭据 + 删除分支」统统没参与；而且回执形状对不上：老入口靠 `AppliedSourceChange.candidate` 携带身份，落库层只有扁平的 `wroteServerIds`，结果页的「补录并验证」只能按顺序猜 serverId。本轮把写入口整条换成 `applyRound`：服务层回执新增 `SourceSyncWrittenSource(syncSourceId, serverId)` 让写入器自己记住配对（`wroteServerIds` 改成派生属性，旧调用方零改动），`SourceSyncApplyPort` 的签名从 `(envelopeJson)` 改成 `(envelopeJson, allowedKeys, skippedKeys)`、整份信封透传而不再过滤（剔除式过滤会让被扣住的凭据在回执里彻底消失，用户看不到「有几条没进来、为什么」）；
  摘要改成「规划桶来自预览、回执桶来自回执」的分工：`appliedCount = report.applied - report.removedServerIds.size`（删除不算写入）、`requiresApproval / ignored / unsupported` 取预览的三桶（回执里根本没有 ignored 桶）、`failedCount = report.refused`，另加 `skippedCount / withheldCount / removedCount / blockingReasons`；结果页多三段可观测文案（`APPLY_VERDICT` / `APPLY_BLOCKING` / `APPLY_REMOVED`）：「已写入 N 条 · 跳过 N 条 · 保留未应用 N 条（扣住 N · 拒写 N）」、「永久扣住的原因：…。光点允许没用，需去来源页逐条处理。」、「已删除 N 条本地来源（对端声明删除，凭据一并移除）。」，后两段为空时返回 null 不占行；`SourceSyncImportLogic.filterEnvelope` 就地退休（生产零调用），三条 `filterEnvelope*` 单测换成三条回执文案用例；
  用例：`SourceSyncApplyRoundTest` 加一条「两条 record 的身份与 serverId 逐条配对、`wroteServerIds` 同序」；`SourceSyncImportSessionTest` 改「整份信封 + 两张名单」并新增未决定不写入、删除不算写入、预览里没有的身份仍进验证列表三条（另修掉一条旧夹具：它自称回执带一条「需确认」，而三份候选里根本没有需要确认的条目，属假数据把断言养绿）；负向对照三条全红（跳过名单换成空集 → 2 红、`appliedCount` 不扣删除 → 1 红、只记第一条配对 → 1 红），三处均逐字节还原；
  本机 `core/common` **660** / `core/database` **238** / `feature/settings` **391** = **1289** 例全绿（W6-80 的 1285 + 4 净增），C# 与 Windows 侧本轮未动（**1656 通过 / 0 失败**）；`--required-suite` 仍 **60**；仍未做：被扣凭据 / 冲突 / 删除失败条目的逐条处理出口（回执能看见原因码与计数，但不能就地重试或改判）、基线仍未喂进 `SourceSyncPlanner`、结果页「已导入」与「已写入」两个口径仍分两行显示、真实两机与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED）；
  跨端结果（W6-82：W6-81 之后结果页能显示「已写入 / 跳过 / 保留未应用（扣住 + 拒写）」了，但计数是哑的 —— `writeRecord` 把**四种完全不同的处境**（类型不认识 / 没有可拨号地址 / 身份空白 / 更新时行已消失 / 存储异常）统统压成 `null`，回执只剩一个 `refused` 数字；删除那侧 `removalFailures` 早有「身份 + 稳定码」却生产零消费，用户看到「失败 2」既不知道是哪两条也不知道为什么；结果卡还留着两行重复口径（第一行「已导入 N」把删除也算成导入，第二行「已写入 N 条 …… 拒写 N 条」讲同一批数字）。本轮把「被拒」从计数升级成清单：服务层 `writeRecord` 返回值从 `String?` 换成密封的 `WriteAttempt`（`Written(serverId)` / `Refused(reason)`），五个分支各自成码（`unknown-source-type` / `no-usable-endpoint` / `missing-sync-source-id` / `local-source-vanished` / `local-source-write-failed:<异常类名>`），回执新增 `refusals: List<SourceSyncRefusal(syncSourceId, action, reason)>` 与按身份查询的 `refusalOf(...)`；
  一个真缺陷：删除分支第一版写 `action = item.action`，测试立刻红 `expected:<[CREATE, DELETE]> but was:<[CREATE, CREATE]>` —— 墓碑条目（信封只有 `deletions`、没有 `sources` 记录）经合并器给出的动作是 `CREATE`，真正判据是 `record == null`（与 Windows `ApplyAsync` 同口径），已固定成 `SourceSyncAction.DELETE`；feature 侧新增 `SourceSyncRefusedAction { WRITE, DELETE }` 与 `SourceSyncRefusedEntry(syncSourceId, title, action, reason)`，Session 把回执的 `refusals` 与既有 `removalFailures` 合并（以「规范化身份 + 原因码」去重，只读一处会漏、两处都读不去重会重复）；结果卡第一行换成计划行（本次计划：放行 / 需确认 / 忽略 / 暂不支持 / 共几条）、第二行换成结果行（本次结果：写入 / 删除 / 跳过 / 扣住 / 拒写），再列「未写入 N 条（逐条原因）」每条一行「- 标题（身份）· 写入/删除 · 原因句」，未知原因码原样显示 `原因码：<code>` 不吃掉；`applyVerdict` 与 `removedLine` 退役（删除数已进结果行）；
  用例：core 加一条「同一份信封里写失败与删失败各成一条、动作 `[CREATE, DELETE]`、码各自保留」，并给既有存储异常用例补 `refusalOf(" SYNC-A ")` 大小写/空格不敏感断言；feature 新增「两条拒绝逐条带身份/标题/动作/原因」「只有 `removalFailures` 时也要出现」「未知码原样、`WRITE_FAILED:IOException` →（IOException）、裸 `WRITE_FAILED` →（未给异常类型）」「空回执仍有两行、无失败区块」，三条旧文案用例整段换成四条计划/结果行用例；负向对照三条全红（core 原因泛化成 `WRITE_FAILED` → 2 红、feature 丢掉 `removalFailures` 补漏 → 1 红、未知码 fallback 改成空串 → 1 红），三处均逐字节还原；
  本机 `core/common` **660** / `core/database` **239** / `feature/settings` **394** = **1293** 例全绿（W6-81 的 1289 + 4 净增），C# 与 Windows 侧本轮未动（**1656 通过 / 0 失败**）；`--required-suite` 仍 **60**；仍未做：拒绝清单只有文本没有「重试」按钮、被永久扣住的条目仍只能整轮重来、两端回执形状仍不对等（Windows 只有计数，Android 是超集）、真实两机与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED）；
  跨端扣住（W6-83：W6-82 之后「被拒」能逐条点名了，但「被扣住」——闸门判定永不许可的那几条（对端带凭据 / 未知来源类型 / 本机不支持）——只剩一个计数加一行去重码：「保留未应用 4 条」+「永久扣住的原因：secrets-require-approval、not-supported-on-windows」。用户既不知道是哪几条中招，也不知道每一条各自卡在哪一步，更不知道点多少次「允许」都不会过。本轮把这一区从「计数 + 去重串」升级成清单：`applyRound` 把闸门的 `withheld` 逐条抄进回执（`SourceSyncWithheldSource(syncSourceId, reason)`，空原因退化成稳定码 `withheld-without-reason`，绝不吞行），`SourceSyncApplyReport` 增 `withheldEntries` 与按身份查的 `withheldReasonOf(...)`（trim + ASCII 大小写不敏感，与 `isRefused` 同口径）；feature 侧 `SourceSyncApplySummary` 的 `blockingReasons` 整字段退役、原位换成 `withheldEntries`（去重码与逐条清单讲同一件事，两处都留必然出现「码里有、列表里没有」的假象），Session 的 `withheldEntriesOf` 按 `normalizeKey` 回预览查标题、查不到退化成身份；结果卡把单行去重码换成「保留未应用 N 条（扣住，点允许也不会写）」+ 每行「- 标题（身份）· 原因句」，区头由**名单**驱动而不是计数驱动（旧回执计数非 0 但名单为空时整块不出现，避免「扣住 4 条」下面一条都列不出的残局）；两个码有了人话：`secrets-require-approval` →「对端带了凭据，本机不收对端凭据（能力声明 canSendSecrets=false）；要用这条来源，请在来源页手动补凭据。」、`not-supported-on-windows` →「本机没有能接住这条来源的类型（原因码沿用合同里的 not-supported-on-windows），只能等版本支持。」；
  一个语义发现：扣住条目的顺序**不是信封顺序**，而是合并器排定的身份升序（`sync-odd` 在 `sync-secret` 之前）——第一版用例按信封顺序断言直接红在 `expected:<[sync-secret, sync-odd]> but was:<[sync-odd, sync-secret]>`，闸门本身只按传入顺序追加，稳定排序来自 `SyncRoundMerger`，用户看到的列表因此两轮之间一致；负向对照三条全红（core 逐条原因压成常量 → 2 红、feature 抄错原因 → 1 红、`withheldHeader` 恒 null → 2 红），三处均逐字节还原；
  本机 `core/common` **660** / `core/database` **240** / `feature/settings` **396** = **1296** 例全绿（W6-82 的 1293 + 3 净增），C# 与 Windows 侧本轮未动（**1656 通过 / 0 失败**）；`--required-suite` 仍 **60**；androidTest 只做编译校验（`compileDebugAndroidTestKotlin` BUILD SUCCESSFUL，instrumentation 用例 130 → 131），执行证据仍由 CI 的 visual-instrumentation 提供；仍未做：扣住的条目只有文字没有出口按钮（`secrets-require-approval` 仍要用户自己回来源页补凭据、`not-supported-on-windows` 无处理路径）、core 回执仍保留 `blockingReasons` 去重串与 `withheld` 计数（旧调用方还在读）、结果卡被长清单撑爆的版面未实测、真实两机与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED）；
  跨端出路（W6-84：W6-83 之后卡住的条目能逐条点名了，但每条只有一句「它为什么没进来」——结果页是纯文本，选不中、抄不走，想拿着身份去对端机器上找这条来源只能靠肉眼翻。本轮给每条卡住的行补两样：`SourceSyncImportCopy.nextStepOf(entry)` 按原因码给一句**下一步**（原因句说「发生了什么」，下一步说「还能做什么」，两件事分开写），以及一个 `复制身份` 按钮把 `syncSourceId` 原文写进剪贴板（不是标题 —— 标题本机可重名，身份才是能拿去对端检索的钥匙）。两个纯函数承担全部判定（`nextStepOf` / `copyPayloadOf` 的 withheld 与 refused 两个重载），界面只渲染不拼串，`COPY_IDENTITY` 文案与三条已知出路的句子逐字钉在 JVM 单测里：`secrets-require-approval` →「在对端把这条来源的凭据清空后重新导出信封，或在本机手动新建一条同样的来源。」、`not-supported-on-windows` →「等本机版本支持这种来源类型；再点几次允许也不会进来。」、`unknown-source-type` →「把两端升到同一版本后重新导出信封。」；`withheld-without-reason` 与任何未知码返回 null（空话比不说话更害人，不编建议）。界面侧扣住块与拒写块每条由单个 Text 变成 Column（原因行 → 下一步行 → 复制按钮），新增私有组件 `IdentityCopyButton(identity, tag, onCopyIdentity)` 与逐条 testTag `sync.apply.copy:<身份>`，无状态页面新增 `onCopyIdentity: (String) -> Unit = {}` 默认空实现（既有调用点零改动），路由层用 `LocalClipboardManager` 写剪贴板；测试助手的 `onDecide` 必须留在参数表最后一位（既有 8 条用例的尾随 lambda 都指向它，插到末尾会集体 `Argument type mismatch`，本轮就这么红过一次）；负向对照三条全红（`nextStepOf` 恒 null → 1 红、复制载荷改成标题 → 1 红、两句建议合成一句 → 1 红），逐字节还原后 sha256 与原文一致；
  本机 `core/common` **660** / `core/database` **240** / `feature/settings` **398** = **1298** 例全绿（W6-83 的 1296 + 2 净增），C# 与 Windows 侧本轮未动（**1656 通过 / 0 失败**）；`--required-suite` 仍 **60**；androidTest 只做编译校验（`compileDebugAndroidTestKotlin` BUILD SUCCESSFUL，instrumentation 用例 131 → 132），执行证据仍由 CI 的 visual-instrumentation 提供；仍未做：预览页 `EntryCard` 还没有「复制身份」（那里身份同样可抄）、剪贴板写入本身只到回调那一层没有自动化证据（route 接线属 GUI_UNVERIFIED，要真机点一次）、`local-*` 那些拒写原因没有下一步文案、复制出去的身份在对端怎么用本机没有任何引导、真实两机与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED）；
  跨端指引（W6-85：W6-84 只让**结果页**会说话，真正的决策现场——预览页——还是哑的：`allowable = false` 的条目按钮置灰、只剩一句中文说明，既没说清「点多少次允许都没用」，也没法把身份抄出来去对端对照。本轮把 W6-84 的判定拆成唯一出口 `SourceSyncImportCopy.nextStepOfCode(code)`，结果页的 `nextStepOf(withheld)` 与新增的 `nextStepOf(entry: SourceSyncEntry)` 都退化成一行委托，于是同一个原因码在两边**必然**同一句话；表内补齐两条最常在预览页出现的码：`same-revision-different-content` →「这条两端内容不一致（版本号相同），本页一律不放行；请在来源页手工对齐后再导出。」、`ambiguous-legacy-identity` →「本机有多条来源指向同一身份，先在来源页删掉多余的再重新导出。」，未知码仍返回 null（不编建议）。载荷函数 `copyPayloadOf(entry)` 只认 `candidate.syncSourceId`：身份缺失时键会退化成位置键（`entry-0`），那种键抄出去对端无从对照 ⇒ 干脆不给按钮。界面侧 `EntryCard` 在 `if (!entry.allowable)` 块里渲染下一步行（tag `sync.entry.nextStep`）与复用的 `IdentityCopyButton`（tag `sync.entry.copy:<键>`），回调走 W6-84 已加的 `onCopyIdentity` 默认空实现，`BucketSection` 只做透传。验证：`core/common` 660、`core/database` 240、`feature/settings` 396 → **400**（三模块合计 1298 → **1300**），androidTest 只做编译校验（132 → 133 例），C# 未动（1656 / 全仓 1760）；三条负向对照全红后逐字节还原（把码表改成永不命中 ⇒ 预览与结果页两条文案用例双红；`copyPayloadOf` 改返回 `entry.key` ⇒ 位置键用例红；`nextStepOf(entry)` 改用 `blockReason` 中文说明 ⇒ 预览用例红），并留一条教训：负向对照写成 `when { true -> null }` 会编译失败，`status 1` 但没有 `N tests completed` 行，不能只看退出码判红。仍未做：预览页的下一步仍是纯文本、没有跳来源页的出口；身份缺失的条目没有按钮也没解释；剪贴板写入仍只到回调那一层（route 接线属 GUI_UNVERIFIED）；真实两机与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED）；
  跨端取消（W6-86：点「取消这一次接收」之后，界面上唯一的变化是状态跳回「正在监听」——而「正在监听」既是点击前的状态、也是取消后的状态，用户分不清「我取消了」与「点了没反应」；控制器甚至在取消分支里把对端给的原因码整个丢掉，注释写着「本地取消不是失败：不留码」。本轮走的是「失败码口径不动、另立一本账」：`Listening` 末尾增 `cancelledReceives: Int = 0` 与 `lastCancelledReason: String? = null`（都有默认值 ⇒ 既有构造点零改动），取消分支 `cancelledReceives++` 并按「对端先说话」取码（`TransferFailed.reason` 非空就用对端的，否则落到 `SourceSyncLocalReasons.CANCELLED` 即 `transfer-cancelled`），`stop()` 在把 `session` 置空后一起清零（端口变了、对端也变了，旧账挂新端口比没账更误导），`SourceSyncListenCopy.cancelledLineOf(state)` 生成「已取消 N 次等待（最近一次原因：<码>）；取消不是失败，监听仍然开着，可以接着等一次发送。」，监听卡在端口行之后渲染一行（tag `sync.listen.cancelled`），没有账时这行根本不存在；「取消不是失败」这条既有约束仍被钉住：`SourceSyncListenCopy.codeOf(Listening)` 恒 `null`。
  用例：controller 46 → 50 例（新增「取消留账不留码且文案逐字」「两次取消累加、最近原因取对端的 `IO_FAILED` 而不是一律本地码」「会话返回 `Imported` 但把手已置位仍算取消并回退本地码」「关监听再开一场账清零」，并把两条既有取消用例的期望状态补上 `cancelledReceives = 1`）；instrumentation 增两条（有账时行可见且文本等于 `cancelledLineOf`、无账时该节点不存在）；三条负向对照全红后逐字节还原（删 `cancelledReceives++` ⇒ 6 红、原因恒本地码 ⇒ 1 红、文案判据恒不返回 `null` ⇒ 2 红），并留两条教训：判据那行 `if (state !is Listening) return null` 在 `portLineOf` 与 `cancelledLineOf` 各有一份，当锚点必须连同紧随的计数判据一起写；破坏智能转换的写法是编译失败（退出码 1、日志只有 `compileDebugKotlin FAILED`、没有 FAILED 用例名），判红不能只看退出码；
  本机 `core/common` **660** / `core/database` **240** / `feature/settings` **404** = **1304** 例全绿（W6-85 的 1300 + 4 净增），C# 与 Windows 侧本轮未动（**1656 通过 / 0 失败**）；`--required-suite` 仍 **60**；androidTest 只做编译校验（`compileDebugAndroidTestKotlin` BUILD SUCCESSFUL，instrumentation 用例 133 → 135），执行证据仍由 CI 的 visual-instrumentation 提供；仍未做：这本账只在内存里（不进导出、不进日志、进程重启就没了）、取消过的等待与导入页没有交叉引用、对端是否已写完回执本机无从判断、计数没有上限与历史、真实两机与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED）；
跨端级联（W6-87：前几轮把「对端声明删除」接进了写入口（W6-79）与逐条裁决（W6-82），但那条删除链只在 fake 层被证明过 —— `ServerSourceSyncRemoverTest` 用 fake handler 只验「调没调」，`RemoveServerUseCase` 从引入起没有测试文件，真 Room 的 `AndroidSourceSyncServiceRoomTest` 只跑导入/幂等/导出、从没跑过删除，于是「删除链被换成只删 servers 一行」三处测试都不拦。本轮补真库 + 真用例：新增 `SourceSyncRemovalCascadeRoomTest`（262 行 / 11621 B），Robolectric + `Room.inMemoryDatabaseBuilder` + 真 `RemoveServerUseCase`，先把一台来源铺满状态（账号行、播放进度、字幕记忆、图标文件、token、凭据、provider 会话），删掉后逐处验收全清、默认重选到剩下那台、另一台的同步身份三列（`syncSourceId` / `syncRecordRevision` / `syncSourceTypeRaw`）与全部状态零改动；第二例让 `AndroidSourceSyncService.applyRound` 吃只有 `deletions` 的信封、`sourceRemover` 传真 remover，断言 `removedServerIds` 命中、`wrote` 为空、库里那行真的没了。判据分层写进测试 KDoc：`accounts` 带 FK CASCADE（删 servers 行就跟着没）⇒ 那条断言没有鉴别力，真正能漏的是 playback_progress / subtitle_memory / 图标文件 / token / 凭据 / 会话六处；两条负向对照（handler 换成只删一行、构造服务时去掉 `sourceRemover`）分别红两例与红一例，后者失败在 `assertEquals(1, report.applied)` 实得 `0`，正好证明第二例钉的是接线而不是 Room 层；
  用例：`feature/server` 34 → 36 例；本机四模块 `core/common` 660 / `core/database` 240 / `feature/settings` 404 / `feature/server` 36 = **1340** 例全绿，C# 未动（**1656 通过 / 0 失败**）；`--required-suite` 仍 **60**（`feature/server` 不在门禁名单内，新例计入 `uniqueTests` 2434 → 2436）；仍未做：Robolectric 用的是内存库而不是设备上迁移后的 v5 库、Windows 侧未加真库证据、库里只有五张表没有 playlist 表（§55.8 那条候选措辞就此更正）、图标只清 `server_icons/{serverId}.webp` 一种后缀、真实两机与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED）；
 跨端删除步骤（W6-88：W6-87 让删除链第一次有了真库证据，但 `SourceSyncSourceRemover.removeSource` 返回的是 Boolean，`ServerSourceSyncRemover` 把链上任何异常折成 `false`，回执里只剩一句 `local-source-remove-failed` —— 八步清理里哪一步断掉、凭据清没清、该重试还是去来源页手动删，用户一条都拿不到。本轮把「本址没有这条来源」与「链中途失败」先分开（`sealed interface SourceSyncRemoveOutcome { Removed / Missing / Failed(reason) }`，Missing 不算故障不报警），再给失败加步骤：`RemoveServerUseCase` 八步各包一层 `runStep`，失败抛 `RemoveServerFailedException(step, cause)`，remover 翻成 `local-source-remove-failed:<step>`，结果页再用 `removalStepLabel` 翻成「卡在『清播放会话』这一步，凭据可能还在」。八步码表 `SourceSyncRemovalStep` / `SourceSyncRemovalCodes` 放在 `core:database`：写码方在 `feature:server`、翻译码方在 `feature:settings`，两个模块各存一份码表早晚会漂；`AndroidSourceSyncService` 里四个既有常量名改成引用这张表，名字不动、既有测试零改动。
  用例：`core/database` 240 → 242（步骤码原样带出、Missing 与 Failed 不混）、`feature/settings` 404 → 406（步骤码翻人话、八步中文名全覆盖且互不相同）、`feature/server` 36 → 40（`ServerSourceSyncRemoverTest` 七例重写 + 新文件 `RemoveServerUseCaseStepsTest`：第八步抛错时前七步真的做完了、第四步抛错时后四步一个没动）。本机四模块 `core/common` 660 / `core/database` 242 / `feature/settings` 406 / `feature/server` 40 = **1348** 例全绿，C# 未动（**1656 通过 / 0 失败**）；`--required-suite` 仍 **60**（`feature/server` 不在门禁名单内，新例计入 `uniqueTests` 2436 → 2444）；三条负向对照全红并逐字节还原（remover 把步骤码换成固定码 ⇒ 2 红；core 的 Failed 分支改回固定码 ⇒ 1 红；`removalStepLabel` 不查表 ⇒ 2 红）。仍未做：Robolectric 仍是内存库、Windows 侧删除链无步骤粒度、删除链若加第九步码表不会编译报错（只能靠文档口径）、真实两机与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED。
同一块版面还差一步：W6-89 结果页「已写入」区只列标题，而同页「保留未应用」区与「被拒」区都是「- 标题（身份）· 原因」，用户核对不了究竟写进了对端哪条来源；且同一个桶在结果卡 `planLine` 里叫「放行 / 忽略」、在桶标题与预览页 `summaryLine` 里叫「可导入 / 已忽略」。W6-89 把两处一起收：①`SourceSyncImportCopy.bucketWord`（可导入 / 需确认 / 已忽略 / 暂不支持）成为唯一词表，`titleOf` 与 `planLine` 都走它（「放行 / 忽略」在界面词汇里退役）；②「已写入」区改用 W6-81 就有的 `appliedSources`（远端身份 → serverId）逐条渲染 `writtenLine`＝「- 标题（身份）」、身份 trim 后为空只给标题（不编造），`writtenHeader` 在 0 条时返回 null 让整块消失（不写「已写入 0 条」）。用例：`feature/settings` 406 → 408（三处同词且不含旧词 1 例；写入区逐条身份、空名单整块消失 1 例），`androidTest` 改断言（`sync.apply.written` tag + 逐条文案），`SourceSyncApplySummary.appliedTitles` 整字段退役。本机四模块 `core/common` 660 / `core/database` 242 / `feature/settings` 408 / `feature/server` 40 = **1350** 例全绿，C# 未动（**1656 通过 / 0 失败**）；`--required-suite` 仍 **60**（新例计入 `uniqueTests` 2444 → 2446）。三条负向对照全红并逐字节还原（`writtenHeader` 恒 null ⇒ 1 红；`writtenLine` 丢身份 ⇒ 1 红；`planLine` 改回旧词 ⇒ 3 红）。首次 exact-SHA CI 时两条 visual-instrumentation 红在同一新用例的 `assertDoesNotExist` 上：它拿「无身份条目本来就只给标题」当反例；已改成断言有身份的那一条不带旧样式、无身份的那一条按行为声明，红→修见 §58.6。第二次 exact-SHA CI 仍红在同一处：新用例在同一个 `@Test` 里 `render` 两次，模拟器抛 `IllegalStateException: Cannot call setContent twice per test!`（本机只编译、看不出这类运行期约束）；已拆成两例（写入区逐条身份 / 空名单整块消失），instrumentation 每 job 136 → **137**，红→修见 §58.7。仍未做：Windows 侧结果页仍只有计数、没有逐条身份区，跨设备真实核对与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED。
W6-90 把 W6-89 留下的那半补上：Windows 结果页也逐条列出「已写入」并按对端身份标注。缺口是写入路径只带回四个计数（`SourceSyncApplyReport`），而计划层 `SourceSyncImportEntry` 一直带着 SyncSourceId / ServerId / DisplayName——写入器把记录写进本地来源时，对端身份在回执里断了。本轮新增 `SourceSyncWrittenSource(syncSourceId, serverId, displayName, action)`：`SourceSyncImportRound.ApplyAsync` 在每次成功写入后按写入顺序追加一条（被拒写入不进清单），`SourceSyncWriteOutcome.Written` 增 serverId 参数，`ServerManager.RemoteSourceOutcome` 增第四字段把创建/接管产生的本机 id 交回来；`SourceSyncWrittenText.Header/Line` 是唯一文案来源（0 条返回 null 让整块消失、标题或身份缺失不编造、删除行带「 · 已从本机移除」后缀——Windows 真会删除，Android 明确拒绝 `local-delete-not-supported`）；结果页新增 `sync.apply.written.header` / `sync.apply.written.list`，由 presenter 的 `WrittenHeader` / `WrittenRows` 驱动。用例：`MediaHub.Tests` 1656 → **1663**（写入顺序+身份+标题+行文案 1 例、0 条 header null 1 例、缺一半不编造+删除后缀 1 例、被拒写入不进清单 1 例、本机 id 覆盖 1 例、presenter 逐条身份 1 例、空回执 1 例），App 工程 **0 警告 0 错误**；四条负向对照全红并逐字节还原（header 恒 null ⇒ 2 红、回执不回传 Written ⇒ 3 红、标题丢 ⇒ 1 红、Line 丢身份 ⇒ 4 红）。Android 侧零改动（`uniqueTests` 2446 不变）。仍未做：Windows 结果页的真实 GUI 呈现仍 **GUI_UNVERIFIED**（需要用户授予空闲窗口），跨设备真实核对与真机 instrumentation 仍 **NOT_RUN / DEVICE_UNVERIFIED**。
W6-91 把 Windows 答案的另一半补齐：结果页给「未写入」逐条原因。缺口是回执里被拒写入只并进 `Withheld` 计数（`SourceSyncApplyReport` 只有四个数）——用户读得到「保留未应用 1 条」，读不到是哪条、为什么。本轮新增 `SourceSyncRefusedSource(syncSourceId, displayName, action, reason)`：`ApplyAsync` 的 else 分支（写入器返回 `Refused`，或抛 `IOException` / `UnauthorizedAccessException` / `InvalidOperationException` 被折成 Refused）按写入顺序收集，`SourceSyncApplyReport.Refused` 与 `Written` 按构造互斥；原因不是码而是写入器自己的句子（`ServerManager.RemoteSourceOutcome` 的「Windows 暂不支持该来源类型：smb」「本机没有这条来源，已跳过」等），所以这一侧不建码表，但保留 Android 那条硬规则：绝不返回空串——空原因回退成「写入器没有说明原因」，避免「- 标题（身份） · 写入 · 」这种半句话。`SourceSyncRefusedText.Header/Line` 是唯一文案来源（0 条返回 null 让整块消失、标题或身份缺失不编造、写入/删除/接管/更新四种动作词、两者都缺给「（未知身份）」）；结果页新增 `sync.apply.refused.header` / `sync.apply.refused.list`，由 presenter 的 `RefusedHeader` / `RefusedRows` 驱动。用例：`MediaHub.Tests` 1663 → **1669**（逐条原因含动作词 1 例、0 条 header null + 缺一半不编造 + 空原因整句 1 例、写入器抛异常也进同一名单 1 例、写入/未写入两名单互斥 1 例、presenter 逐条 1 例、空回执 1 例），App 工程 **0 警告 0 错误**；四条负向对照全红并逐字节还原（`Header` 的「未写入」改「已写入」 ⇒ 2 红、回执 `Refused = []` ⇒ 4 红、`Line` 丢原因 ⇒ 3 红、空原因不回退整句 ⇒ 1 红）。Android 侧零改动（`uniqueTests` 2446 对照不变）。仍未做：被 gate 永久扣住的条目在 Windows 仍只在计数里（Android `withheldEntries` 的对等物未移植）；结果页真实呈现仍 **GUI_UNVERIFIED**（需用户授予空闲窗口），跨设备真实核对与真机 instrumentation 仍 **NOT_RUN / DEVICE_UNVERIFIED**。
W6-92 把「保留未应用」的另一半也摊开：Windows 结果页此前只让**写入器拒写**逐条可见（W6-91），被审批闸门**永久扣住**的条目（带凭据、未知来源类型、Windows 不支持——点多少次「允许」都不会写）仍只出现在计数里。本轮新增 `windows/src/MediaHub.Sync/SourceSyncWithheldSource.cs`：`SourceSyncWithheldSource(syncSourceId, displayName, reason)` + `SourceSyncWithheldText.Header/Line/Reason`，区头沿用 Android W6-83 的原句「保留未应用 N 条（扣住，点允许也不会写）」且 0 条返回 null；行是「- 标题（身份） · 原因句」，标题或身份缺一只给一半、两者都缺给「（未知身份）」。原因句不另造一套词——`Reason` 直接调 `SyncApplyPresenter.DescribeGateReason`，与结果行「不可应用：…」是同一句（空码回「对端没有说明原因」，未知码原样带出）。`SourceSyncApplyReport` 增 `WithheldEntries`：**只收闸门扣住的那一半，与 `Refused` 按构造互斥**，两清单相加正好等于 `Withheld`（闸门扣住 + 写入器拒写，口径不变）；结果页新增 `sync.apply.withheld.header` / `sync.apply.withheld.list`，位置在「已写入」区之上（与 Android 结果页顺序一致）。用例：`MediaHub.Tests` 1669 → **1674**（闸门扣住逐条含原因 1 例、0 条 header null + 缺一半不编造 + 空码/未知码 1 例、两清单互斥且相加等于计数 1 例、presenter 逐条 1 例、空回执 1 例），App 工程 **0 警告 0 错误**；四条负向对照全红并逐字节还原（区头词改「已写入」 ⇒ 3 红、回执 `WithheldEntries = []` ⇒ 3 红、`Line` 丢身份规则 ⇒ 3 红、原因不回退整句 ⇒ 3 红）。Android 侧零改动（`uniqueTests` 2446 对照不变）。仍未做：Android 的「下一步」出口（W6-84 复制身份 / W6-85 预览页出口）在 Windows 侧没有对等物；结果页真实呈现仍 **GUI_UNVERIFIED**（需用户授予空闲窗口），跨设备真实核对与真机 instrumentation 仍 **NOT_RUN / DEVICE_UNVERIFIED**。
W6-93 把扣住条目的另一半补齐——**出路**：W6-92 已经让「被闸门扣住」的条目标逐条可见，但只给原因，用户知道为什么写不进去，却不知道下一步干什么、也没法把对端身份拿走。本轮新增 `windows/src/MediaHub.Sync/SourceSyncWithheldSource.cs` 里的 `SourceSyncWithheldText.NextStep(code)`（唯一出口，与 Android `nextStepOfCode` 同一张码表、逐句同文：`secrets-require-approval` → 在对端把凭据清空后重新导出信封或在本机手动新建同样的来源；`not-supported-on-windows` → 等本机版本支持这种来源类型，再点几次允许也不会进来；`unknown-source-type` → 两端升到同一版本后重新导出信封；`same-revision-different-content` → 两端版本号相同内容不一致，本页一律不放行，先手工对齐；`ambiguous-` 前缀 → 本机有多条来源指向同一身份，先删掉多余的再导出；**未知码返回 null，不编建议**），以及 `Rows(entries)`：`SyncApplyResult.WithheldRows` 从纯字符串清单升级为 `SourceSyncWithheldRow`（`Text` / `NextStep` / `CopyText` / `CanCopy` / `CopyLabel`）（W6-95 起提升为两条清单共享的 `SourceSyncCopyRow`，见下方 W6-95 段），行仍是「- 标题（身份） · 原因」，出路带 `SystemFillColorCautionBrush` 提色、空串自然不渲染。结果页 `sync.apply.withheld.list` 加 `ItemTemplate`：右列 `Button Content="{Binding CopyLabel}" IsEnabled="{Binding CanCopy}" Tag="{Binding}"` + `AutomationId sync.apply.withheld.copy`，点击与既有 `OnCopyCodeClick` 同一套（`DataPackage.SetText` + `Clipboard.SetContent`，成功提示「来源身份已复制」，`COMException`/`InvalidOperationException` 折成警告条）；`CopyText` 只可能是 trim 后的对端身份，**不会拿标题充数**，没有身份时按钮显示「无身份可复制」并禁用（App 工程没有 Converter，禁用态用 `IsEnabled` 绑布尔——这是既有范式）。用例：`MediaHub.Tests` 1674 → **1678**（码表覆盖全部扣住码且未知码不外推 1 例、每行同时带出路与可复制身份含两侧 trim 1 例、无身份的行说「无身份可复制」而不是编 1 例、presenter 侧逐条与空回执 2 例），App 工程 **0 警告 0 错误**；四条负向对照全红并逐字节还原（未知码编「稍后再试」 ⇒ 3 红、复制内容改标题 ⇒ 4 红、行丢出路 ⇒ 3 红、按钮永不禁用 ⇒ 2 红）。Android 侧零改动（`uniqueTests` 2446 对照不变）。仍未做：预览页条目仍只有 `BlockReason`、没有出路（Android W6-85 的对等物）；结果页真实呈现仍 **GUI_UNVERIFIED**（需用户授予空闲窗口，真窗口里没点过那个按钮），跨设备真实核对与真机 instrumentation 仍 **NOT_RUN / DEVICE_UNVERIFIED**。
W6-94 把预览页最后一条对等物也补齐——**预览条目自己的出路**：W6-93 已经让被扣住的条目在结果页有出路与复制身份，但用户是在预览页逐条做决定的，那一页每行只有 `BlockReason`（且只对「永不允许」的行给原因句），看完原因仍不知道下一步干什么（Android W6-85 早已在预览条目上给出路）。做法不是再抄一份码表，而是把 W6-93 的码表搬到两处共用的位置：`SyncApplyPresenter.NextStep`（与 `DescribeGateReason` / `DescribeBlockReason` 同处，presenter 是措辞的唯一出口），`SourceSyncWithheldText.NextStep` 退化为一层委托（方法体只剩 `=> SyncApplyPresenter.NextStep(code);`），预览行 `SyncApplyRow` 新增 `NextStep`、`BuildRow` 用 `item.Reason` 查同一张表；视图层 `ApplyRow` 记录加一个 `string NextStep`，`ReloadApplyRows()` 映射后在预览卡片里多一个 `TextBlock`（`AutomationId sync.entry.next.step`、取证色 `SystemFillColorCautionBrush`，空串自然不渲染）。判据仍是「编建议比不说更害人」：未知码返回 `null` → 空串 → 不渲染，且**没有任何一处为一个码写出两句话**——一条用例专门钉「表只有一处」（八个输入逐条断言两个入口返回值相等，并单独断言未知码与 `null` 都返回 `null`）。用例：`MediaHub.Tests` 1678 → **1680**（预览行按码给出路且其余行不外推 1 例、表只有一处不漂移 1 例），App 工程 **0 警告 0 错误**（XAML 编译通过）；四条负向对照全红并逐字节还原（预览行不查出路 ⇒ 1 红、未知码编「稍后再试」 ⇒ 5 红、委托恒 `null` ⇒ 5 红、预览行查错码 ⇒ 1 红）。Android 侧零改动（`uniqueTests` 2446 对照不变），主树与 PR #33 未动。仍未做：两个次构造器 `SourceSyncTransferImportService(service)` / `SourceSyncListenerImportService(service, listener)` 仍绑旧 `importEnvelope`（仅测试可达）；设备解绑后的界面确认态；Windows 删除链补真 SQLite 证据；预览与结果页真实呈现仍 **GUI_UNVERIFIED**（需用户授予空闲窗口），跨设备真实核对与真机 instrumentation 仍 **NOT_RUN / DEVICE_UNVERIFIED**。
W6-95 把拒写清单缺的那一半补齐，并把两条保留清单合成一种行形状：结果页「未写入」区（W6-91 只有「- 标题（身份）· 动作 · 原因」这些**字**）现在每行右侧有一个「复制身份」按钮（`sync.apply.refused.copy`），载荷是 trim 后的对端身份，**绝不用标题充数**；没有身份的行显示「无身份可复制」并禁用（App 无 Converter，禁用态沿用 `IsEnabled` 绑布尔）。做法不是再抄一份行模型：新文件 `windows/src/MediaHub.Sync/SourceSyncCopyRow.cs` 定义唯一的行形状 `SourceSyncCopyRow`（`Text` / `NextStep` / `CopyText` / `CanCopy` / `CopyLabel`）与两个标签常量 `SourceSyncCopyText.CopyIdentity` / `NoCopyableIdentity`，扣住清单（W6-93）的 `SourceSyncWithheldRow` 整段搬进来、其 `CopyIdentity` / `NoCopyableIdentity` 退化为指向共享常量的委托（旧用例零改动），拒写清单的 `Lines(...)` 换成 `Rows(...)`；两条清单在 XAML 里绑定同一套 `ItemTemplate`、共用一个 code-behind 处理器 `OnCopyRowIdentityClick`（Tag 型别 `SourceSyncCopyRow`）。拒写行**故意不给「下一步」**——原因是写入器自己那句整话，用户能行动的是对端身份；Android 的拒写清单同样只有复制身份（W6-82/W6-85 的分工），本页多给一句建议就是编。用例：`MediaHub.Tests` 1680 → **1683**（拒写侧 2 例：逐条载荷 = trim 后身份、无身份行不进清单；两条清单同形状不可漂移 1 例；presenter 侧 1 例），App 工程 **0 警告 0 错误**；四条负向对照全红并逐字节还原（载荷改标题 ⇒ 4 红、无身份也可复制 ⇒ 2 红、拒写行编出路 ⇒ 3 红、扣住侧常量脱离共享标签 ⇒ 2 红；日志 `D:/mh-verify/w695-neg-*.log`）。Android 侧零改动（`uniqueTests` 2446 对照不变），主树与 PR #33 未动。仍未做：两个次构造器 `SourceSyncTransferImportService(service)` / `SourceSyncListenerImportService(service, listener)` 仍绑旧 `importEnvelope`（仅测试可达）；设备解绑后的界面确认态；Windows 删除链补真 SQLite 证据；结果页真实呈现仍 **GUI_UNVERIFIED**（需用户授予空闲窗口），跨设备真实核对与真机 instrumentation 仍 **NOT_RUN / DEVICE_UNVERIFIED**。
跨端接收口（W6-96：缺口不在生产接线而在 API 形状 —— `SourceSyncTransferImportService` 与 `SourceSyncListenerImportService` 各留了一个以 `AndroidSourceSyncService` 为参数的次构造器，接口上等于写着「传一个服务进来就写库」。生产从未用过它（接收侧一直走 `SourceSyncImportGateways.acceptOnly()` + 预览页逐条允许后的 `applyRound`），但那个参数本身就是一条「一个参数绕过逐条审批」的路：只要有人这么接，收到的每条可写来源都会在用户看到预览之前落库，逐条审批变成装饰 —— 这条纪律从 W6-27 起在文档里写过六遍，本轮把它变成编译期约束。两个次构造器已删除，接收口现在只认 `SourceSyncImportGateway`；两处旧测试接线改成手写的 `writeThrough` / `writeThroughServiceOver` 网关并注明这是「被删掉的对照」。
  用例：新文件 `SourceSyncReceiveWiringTest` 3 例 —— 对照组（同一封黄金信封经手写写库网关确实落两条，证明零写入断言不是空信封也绿）、生产网关（acceptOnly 收同一封信封零写入且 `deviceId` / `snapshotId` / 内容指纹与信封原文都回传）、结构断言（两个接收类的 `declaredConstructors` 里没有任何参数能吃 `AndroidSourceSyncService`，把「不要再接回来」从纪律变成红灯）。新套件不在 60 个钉住名录里，由 `--require-complete-suites` 逐个方法核对。
  本机四模块 `core/common` 660 / `core/database` **245**（242 → +3）/ `feature/settings` 408 / `feature/server` 40 = **1353** 例全绿，C# 与 Windows 侧本轮零改动（**1683 通过 / 0 失败**，W6-95 的 `087ca919`）；新例计入 `uniqueTests` 2446 → **2449**；四条负向对照各自变红后逐字节还原（A 给传输服务加回写库次构造器 ⇒ 1 红、B 给监听服务加回同样的构造器 ⇒ 1 红、C `acceptOnly` 不回显 `deviceId` ⇒ 3 红、D 接收口不回传信封原文 ⇒ 3 红）。仍未做：写入侧网关仍可由调用方手写（本轮只从生产 API 上拆掉载具，没窄化 `SourceSyncImportResult` —— 它被 5 个测试文件 40+ 处计数断言消费）；真实两机联调与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED。
W6-97：把「接收 = 只读」也变成类型。上一轮删掉了能写库的次构造器，但回执类型仍是写库用的 `SourceSyncImportResult` —— 一个只收信、一个字节都不写的通道，返回值里却摆着 `appliedCount` / `hasWrites` 这类字段，等于把「收信」和「写了几条」放在同一个返回值里。本轮新增 `SourceSyncReceiveEcho`（deviceId / snapshotId / envelopeContentHash / rejectedReason / rejectedMessage + `isRejected`），`SourceSyncImportGateway.importEnvelope`、`Imported.result` 与 `acceptOnly()` 全部改用它；写入计数只留在 `applyRound` 的 `SourceSyncApplyReport` 里。
  用例：`core/database` 新增 1 例结构断言 —— 反射 `SourceSyncReceiveEcho` 的 `declaredMethods`，任何无参访问器只要名字里带 applied / requiresApproval / ignored / unsupported / failed / total / hasWrites 就红。测试侧新增 `SourceSyncWriteThroughGateway`（`toEcho()` + 记录写库回执的 `WriteThroughGateway`）承接原先「手写写库网关」的对照：9 个测试文件改为从网关侧读计数。
  本机四模块 `core/common` 660 / `core/database` **246**（245 → +1）/ `feature/settings` 408 / `feature/server` 40 = **1354** 例全绿，C# 与 Windows 侧本轮零改动（**1683 通过 / 0 失败**，W6-95 的 `087ca919`）；新例计入 `uniqueTests` 2449 → **2450**；四条负向对照各自变红后逐字节还原（A `acceptOnly` 不回显 `deviceId` ⇒ 3 红、B 回执类型加一个 `appliedCount` 访问器 ⇒ 1 红、C `toEcho()` 丢掉 `deviceId` ⇒ 3 红、D 把写库次构造器加回传输服务 ⇒ 1 红）。仍未做：`SourceSyncImportResult` 的形状没动（它仍是写库回执）；真实两机联调与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED。
W6-98：删除失败的行尾多一句「为什么」。W6-88 让删除失败会说「卡在哪一步」（`local-source-remove-failed:<step>`），但那一步为什么失败在 Android 侧被丢掉 —— `ServerSourceSyncRemover` 的两个 catch 只交出步骤码，异常消息（「keystore 拒绝访问」这种唯一能行动的线索）没有出口；Windows 权威从不丢这句话（`ServerManager.RemoveRemoteSourceAsync` 的 `DeleteAsync` 不 try/catch，异常一路冒到 `SourceSyncImportRound.ApplyAsync` 的 catch 折成 `Refused(message)`，结果页逐条带着它）。本轮把净化（trim → 折叠 `\s+` → 空白返 null → 160 字符截断加省略号、不留半个代理对）放进 core:database 的 `SourceSyncFailureCauses.describe`（W6-99 起更名：同一条净化现在也服务写入失败）：删除类拒绝的 `causeMessage` 一路透到 `SourceSyncRefusedEntry`，`refusalLine` 行尾追加 `refusalCauseSuffix`；没有消息就是 null，界面不出现「（原因：）」半句；判定层不看它。
  用例：`core/database` 246 → **251**（新 `SourceSyncFailureCausesTest`（W6-98 时叫 SourceSyncRemovalCausesTest）4 例 + 回执同源 1 例）、`feature/settings` 408 → **409**（整行精确串含「（原因：…）」、无原因时逐字节与改前一致）、`feature/server` 40 → **42**（原有三处期望值补消息 + 步骤码与消息一起交出去 / 那一步什么都没说时是 null 两例）。本机四模块 `core/common` 660 / `core/database` **251**（246 → +5）/ `feature/settings` **409**（408 → +1）/ `feature/server` **42**（40 → +2）= **1362** 例全绿，C# 与 Windows 侧本轮零改动（**1683 通过 / 0 失败**，W6-95 的 `087ca919`）；新例计入 `uniqueTests` 2450 → **2458**；四条负向对照各自变红后逐字节还原（A 「没有消息」变成空串 ⇒ 2 红、B 文案层不再挂原因句 ⇒ 1 红、C 服务层不抄 `outcome.causeMessage` ⇒ 1 红、D 删除器两处 catch 不再交出异常消息 ⇒ 4 红）。仍未做：写入类拒绝仍只有原因码（message 未搬过去）；真实两机联调与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED。
W6-99：写入失败的行尾也带「为什么」。上一轮把删除失败那一步的异常消息接进了回执与结果行，写入失败仍只有 `local-source-write-failed:<异常类名>` —— 知道拒绝者是谁、不知道原因；Windows 权威从不丢这句话（`ServerManager.ApplyRemoteSource` 的真写入没有 try/catch，异常冒到 `SourceSyncImportRound.ApplyAsync` 的 catch 折成 `Refused(ex.Message)` 进结果页）。本轮让 `WriteAttempt.Refused` 带 `causeMessage`、`SourceSyncRefusal.causeMessage` 不再只服务删除类，文案层 `refusalCauseSuffix` 自动把「（原因：…）」挂在写入行尾；顺带把 `SourceSyncRemovalCauses` 更名为 `SourceSyncFailureCauses`（同一条净化现在同时服务删除与写入）。不是异常的拒绝（类型不认识 / 没有可拨号地址 / 记录刚被删 / 本机没有 remover）仍是 null，不出现半句「（原因：）」；旧 `apply()` 路径（只被测试驱动）没有原因句槽，异常消息在那里丢掉，已在代码里写明。
  用例：`core/database` 251 → **253**（写入失败带存储层消息 1 例 + 异常没消息时保持 null 1 例）、`feature/settings` 409 → **410**（写入行整行精确串含「（原因：磁盘已满）」、无原因时逐字节与改前一致）、`feature/server` 42 不变。本机四模块 `core/common` 660 / `core/database` **253**（251 → +2）/ `feature/settings` **410**（409 → +1）/ `feature/server` **42** = **1365** 例全绿，C# 与 Windows 侧本轮零改动（**1683 通过 / 0 失败**，W6-95 的 `087ca919`）；新例计入 `uniqueTests` 2458 → **2461**；四条负向对照各自变红后逐字节还原（A 服务 catch 不再交出异常消息 ⇒ 2 红、B `applyRound` 不传 `causeMessage` ⇒ 2 红、C 净化器把「没有消息」变成空串 ⇒ 3 红、D 文案层只给删除行挂原因 ⇒ 1 红）。仍未做：真实两机联调、删除链内部日志（step + cause）与真机 instrumentation 仍 NOT_RUN / DEVICE_UNVERIFIED。
W6-100：删除链失败也进日志。W6-88 的步骤码与 W6-98 的原因句都只在**跨设备同步的结果页**上可见；用户直接点「删除媒体源」（Server Editor 危险区）走的是同一个 `RemoveServerUseCase`，那条路径上只有 ViewModel 的一句「删除媒体源失败」，既没有步骤码，也没有「诊断报告导出」里能翻到的一行。本轮给用例构造注入统一的 `Logger`（app 的 `AppModule` 早已绑定 `CompositeLogger(LogcatLogger(), MemoryLogger(LogBuffer()))`），`runStep` 的 catch 先打 `logger.w(LogTag.DATABASE, "remove-server-failed:" + step.code, failure)` 再抛、八步全过打 `logger.i(LogTag.DATABASE, "remove-server-completed:" + id)`；调用方只交 Throwable、不拼字符串，脱敏统一由 Logger 实现（logcat 的脱敏堆栈 / 内存缓冲的 `Redactor.redact`）完成，Token 与密码不会因为这条诊断进日志。取消仍直接上抛且不记 warn（取消不是失败）。
  用例：`feature/server` 42 → **45**（第 4 步失败恰好一行 `[W][DATABASE] remove-server-failed:credentials | IOException: keyring unavailable`、八步全过恰好一行 `[I][DATABASE] remove-server-completed:<id>` 且无 W 行、异常消息里带 `token=Sup3rS3cret` 时该行含 `token=****` 不含明文）。本机四模块 `core/common` 660 / `core/database` 253 / `feature/settings` 410 / `feature/server` **45** = **1368** 例全绿，C# 与 Windows 侧本轮零改动（**1683 通过 / 0 失败**，W6-95 的 `087ca919`）；新例计入 `uniqueTests` 2461 → **2464**；四条负向对照各自变红后逐字节还原（A 删掉 warn 行 ⇒ 2 红、B 只交步骤码不交 throwable ⇒ 2 红、C `w` 降成 `d` ⇒ 2 红、D 删掉成功的 info 行 ⇒ 1 红）。仍未做：真实两机联调与真机 instrumentation 仍 **NOT_RUN / DEVICE_UNVERIFIED**。
 W6-101：同步一轮的汇总进日志。W6-98/W6-99 让「哪一条为什么失败」进了结果页，但「这一轮同步到底发生了什么」只活在界面内存里 —— 用户隔天说「昨天同步过，那边没变化」时，现场能拿到的只有当时那一屏。本轮把一轮的台账写进日志：`applyRound` 的两个出口各一行 —— 解码失败 `logger.w(LogTag.DATABASE, "sync-round-rejected:" + decoded.reason)`（只带稳定原因码，信封内容不转载）、一轮走完 `logger.i(LogTag.DATABASE, "sync-round-applied:device=… snapshot=… applied=… skipped=… withheld=… refused=… removed=…")`（六个计数与两个内部标识，与回执同源）；来源名、端点 URL、凭据片段一律不进，脱敏由 Logger 实现统一完成。`AndroidSourceSyncService` 构造加 `logger: Logger = StdoutLogger()`，`feature/settings` 补 `implementation(project(":core:logging"))` 并把 Hilt 注入的 `Logger` 经 `SourceSyncImportSession.production` 透传到服务，于是 logcat 与「诊断报告导出」的 LogBuffer 同时看得到这一行。
   用例：`core/database` 253 → **256**（成功一轮恰好一行且计数与回执一致 1 例 + 坏信封只有一行 warn 且无假消息 1 例 + 汇总行不含名字/地址/凭据 1 例）、`feature/settings` 410 不变。本机四模块 `core/common` 660 / `core/database` **256** / `feature/settings` 410 / `feature/server` 45 = **1371** 例全绿，C# 与 Windows 侧本轮零改动（**1683 通过 / 0 失败**，W6-95 的 `087ca919`）；新例计入 `uniqueTests` 2464 → **2467**（顺带把本节上方「门禁脚本本地口径合计」那处滞后的一行从 **2461** 修正到 **2467**：W6-100 的 3 例 + 本轮 3 例）；四条负向对照各自变红后逐字节还原（A 删掉 info 行 ⇒ 2 红、B 删掉 warn 行 ⇒ 1 红、C 汇总行拼来源名 ⇒ 2 红、D `applied` 写死 0 ⇒ 1 红）。仍未做：生产接线（Hilt → ViewModel → production → 服务）目前只有编译期保证与 core 层用例、App 内端到端证据未取（IMPLEMENTED_UNVERIFIED）；真实两机联调与真机 instrumentation 仍 **NOT_RUN / DEVICE_UNVERIFIED**。
 W6-102：Windows 的一轮汇总日志也说出是对端哪一轮。Windows 侧早就有一行汇总（`_log.Info("sync", "已应用对端信封：写入 N 条，跳过 N 条，保留未应用 N 条；本机基线已更新/未变化（不含任何凭据）")`），但既没有对端与快照身份，也分不出「扣住」与「写入被拒」，还没有移除条数 —— 而这几行的措辞写在 App 层，`MediaHub.Tests` 不引用 `MediaHub.App`，等于零测试覆盖。本轮把措辞抽到 `windows/src/MediaHub.Sync/SourceSyncRoundSummary.cs` 的 `SourceSyncRoundSummaryText`（`Identity` / `InfoLine` / `WarnLine`；移除数由 `Written` 里 `Action == Delete` 数出，扣住与被拒分别读 `Withheld` 与 `Refused.Count`，不做减法），App 侧 `SourceSyncService.ApplyApprovedAsync` 只决定何时写、零条时不写 warn 行。汇总行固定为「已应用对端信封：对端 device-a · 快照 snap-1 · 写入 3 条 · 移除 1 条 · 跳过 1 条 · 保留未应用 3 条（扣住 2 · 写入被拒 1） · 本机基线已更新（不含任何凭据）」；身份缺一半只给另一半，两边都缺说「对端与快照未知」；来源名、端点 URL、凭据片段一律不进日志（安全不变式用例逐字钉住）。
  用例：`MediaHub.Tests` 1683 → **1687**（逐字整句 1 例 + 安全不变式 1 例 + 缺身份不编造 1 例 + warn 只在扣住时出现 1 例），App 工程 **0 警告 0 错误**；四条负向对照全红并逐字节还原（身份被吞 ⇒ 3 红、扣住/被拒两计数写死 0 ⇒ 1 红、warn 永不触发 ⇒ 1 红、汇总行拼来源名 ⇒ 1 红）。仍未做：App 接线只有编译期保证与纯文本单测，端到端日志证据未取（IMPLEMENTED_UNVERIFIED）；Android 侧本轮零改动（`uniqueTests` 2467 未改动对照）；真实两机联调与真机 instrumentation 仍 **NOT_RUN / DEVICE_UNVERIFIED**。
 W6-103：Windows 侧每条被拒写入也进日志（哪一条、为什么）。`SourceSyncImportRound.ApplyAsync` 把写入器异常折成 `Refused(error.Message)` 之后，路径上没有任何日志，只剩结果页与 W6-102 的计数；本轮给 `ApplyAsync` 加可选参数 `refusedSink`（`skippedIds` 之后、`cancellationToken` 之前），`else` 分支构造出那条 `SourceSyncRefusedSource` 后同步回调，异常路与 Refused 路汇入同一处（`Assert.Same` 钉住回调拿到的就是报告里那条）。措辞仍在 `SourceSyncRefusedText.LogLine`（`同步写入被拒：<身份> · <动作> · <原因>`，身份空→「（未知身份）」，原因空→「写入器没有说明原因」，**不拼标题/URL/凭据**），App 侧 `ApplyApprovedAsync` 只决定何时写 `_log.Warn`。`SourceSyncPeerRound` 转发改命名实参。
  用例：`MediaHub.Tests` 1687 → **1691**（4 例），App 工程 **0 警告 0 错误**；四条负向对照全红并逐字节还原（Refused 不报 ⇒ 2 红、成功条目也报 ⇒ 2 红、`LogLine` 丢原因 ⇒ 1 红、`LogLine` 拼标题 ⇒ 1 红）。仍未做：App 接线只有编译期保证与 Sync 层单测，端到端日志证据未取（IMPLEMENTED_UNVERIFIED）；Android 侧本轮零改动（`uniqueTests` 2467 未改动对照）；真实两机联调与真机 instrumentation 仍 **NOT_RUN / DEVICE_UNVERIFIED**。
 W6-104：每条被拒写入与被扣住的条目都各留一行日志。W6-103 让 Windows 侧的「被拒」逐条进日志，Android 侧当时只有一轮汇总（`sync-round-applied:…withheld=…`）—— 一轮里是哪一条被拒、哪一条被扣住、各自为什么，事后都翻不到（界面会关、内存会回收）。本轮把两类逐条行都写进日志：`applyRound` 在汇总行之前先跑两个循环，`SourceSyncRefusal.logLine()` 出 `sync-entry-refused:<身份>:<动作>:<原因>`、`SourceSyncWithheldSource.logLine()` 出 `sync-entry-withheld:<身份>:<原因>`；身份为空写占位符 `no-identity`（不写空串），`causeMessage` 有意不进日志（外部异常措辞可能带路径）。固定语义：被拒在前、扣住在后、汇总行永远最后；两类都空时一行都不多写。坏信封出口仍只有原来那一行 warn，不逐条。
   用例：`core/database` 256 → **261**（被拒逐条且动作/原因齐 1 例 + 扣住逐条且原因各异 1 例 + 身份空写占位符 1 例 + 干净一轮只有汇总行 1 例 + 逐条行与汇总行一起过 D6 禁词 1 例；W6-101 的两条老用例按新契约收口：汇总仍恰好一行、D6 检查改跑每一行）、`feature/settings` 410 不变。四条负向对照 2 / 3 / 1 / 2 红。本机四模块 `core/common` 660 / `core/database` **261** / `feature/settings` 410 / `feature/server` 45 = **1376** 例全绿，Windows 侧本轮零改动（**1691 通过 / 0 失败**，W6-103 的 `0b23830e`）；新例计入 `uniqueTests`。
 W6-105：Windows 侧每条被扣住的条目也各留一行日志。W6-103 补了「被拒」，但闸门扣住（`Withheld`：带凭据、未知来源类型、Windows 不支持的类型）仍只有结果页与汇总计数 —— `SourceSyncImportRound.ApplyAsync` 的 `gate.Withheld` 循环只构造行、没有日志出口。本轮给 `ApplyAsync` 加可选参数 `withheldSink`（`refusedSink` 之后、`cancellationToken` 之前），循环里 `withheldSink?.Invoke(withheld)`；措辞写在 Sync 层新 `SourceSyncWithheldText.LogLine(entry)`（固定句 `同步保留未应用：<身份> · <原因>`，身份空「（未知身份）」、原因空白「对端没有说明原因」、原因码走页面同一张翻译表，不含标题/URL/凭据），App 只在 `ApplyApprovedAsync` 接 `_log.Warn`。Android 侧 W6-104 的 `sync-entry-withheld:` 行与此对等（那边写码、这边写整句）。
  用例：`MediaHub.Tests` 1691 → **1694**（3 例），App 工程 **0 警告 0 错误**；四条负向对照各 1 红并逐字节还原（去掉回调 ⇒ 1 红、已放行也上报 ⇒ 1 红、`LogLine` 丢原因 ⇒ 1 红、`LogLine` 用标题 ⇒ 1 红）。仍未做：端到端日志证据未取（IMPLEMENTED_UNVERIFIED）；Android 侧本轮零改动，`uniqueTests` 2472 为未改动对照；真实两机联调与真机 instrumentation 仍 **NOT_RUN / DEVICE_UNVERIFIED**。
 W6-106：监听（接收）路径的每一步都各留一行日志。`SourceSyncListenerController` 此前零 logger：开监听、收到谁的信封、为什么被拒、等一次连接是否被取消，全只活在 `SourceSyncListenState` 那一格 UI 状态里（卡片被覆盖、进程被回收即无从追问）。本轮新增 `SourceSyncListenLog` 集中固定句（`sync-listen-started:port=<n>:tls=<bool>` / `sync-listen-received:device=<身份|unknown-device>:receipt=<bool>` / `sync-listen-rejected:reason=<码>` / `sync-listen-failed:code=<码>` / `sync-listen-cancelled:count=<n>:reason=<码|transfer-cancelled>` / `sync-listen-stopped:port=<n>`），控制器加 `logger` 构造参数（缺省 stdout）与 `setFailed` / `setRejected` 两个助手，8 处 `Failed` 与 2 处 `Rejected` 赋值点全部改为经助手（状态与日志同一步）；口令、证书指纹、任务预算、信封正文、`message`、`detail` 与异常措辞一律不进日志，身份空写占位符 `unknown-device`。
   用例：`feature/settings` 410 → **418**（开监听一行 + TLS 变体 + 收信带 receipt=true + 身份空占位 + 拒收/失败各一码且细节不进日志 + 取消两次累计且幂等 stop 一行 + 拒绝启动只记码 + D6 口令/指纹/预算）。四条负向对照 7 / 1 / 2 / 1 红。本机 `feature/settings` **418 / 0**，Windows 侧本轮零改动（C# 1691 / 0 对照）；新例计入 `uniqueTests`。
 W6-107：传输（接收/发送）路径的每一步都各留一行日志。`SyncTransferPresenter` 此前零 logger：监听开了没有、收到谁的信封、等一次连接是否被取消、发出去多少字节，全只活在状态槽与 outcome 里（界面一刷新、进程一退出即无从追问）。本轮新增 `SyncTransferLog` 集中固定句（`传输监听已开启：端口 <n> · TLS 1.3`／` · 明文`、`传输监听已关闭：端口 <n>`、`传输收到信封：<字节> 字节 · <帧> 帧`、`传输已发出信封：<字节> 字节 · <帧> 帧`、`传输接收失败：<原因码>`、`传输发送失败：<原因码>`、`传输等待被取消：没有收到信封。`、`传输发送被取消：对端是否收到无法确定。`），presenter 构造器加可选 `infoLine` / `warnLine` 两个 sink 与 `Receive` / `Send` 两个助手，把「写结局」与「写日志」合成一步（`PrepareReceive` 启动失败与成功、`ReceiveOnceAsync` 三结局、`SendAsync` 三结局、`StopReceiveAsync` 关闭行全部经此）；口令、指纹、host、URL、信封正文与 detail 一律不进日志；`AlreadyListening` / `AlreadyReceiving` / `NotListening` 三个无操作守卫与表单问题有意不记。页面 `SyncPage.xaml.cs` 把两个 sink 接到 `App.Services.Log.Info/Warn("sync", …)`。
   用例：`MediaHub.Tests` 1694 → **1700**（开监听 + 关闭各一行且第二次 stop 安静 1 例、收到信封一行且字节/帧一致 1 例、取消只写取消行 1 例、真 `SilentPeer` 造 `delivery-unconfirmed` 只落 warn 1 例、两 presenter 真收发各一行且行内无 host/URL 1 例、带密钥传输两行不含口令与指纹 1 例）。四条负向对照 2 / 4 / 2 / 1 红。App 构建 **0 警告 0 错误**；主树本轮零改动（Android 侧 W6-106 已对照 `uniqueTests` 2480）。
` W6-108：命令行 apply 也把「哪一条被拒、哪一条被扣住」报到 stderr。`transfer serve --apply` 与 `transfer roundtrip --apply` 的 `--json` 只给计数（`report` 段没有逐条被拒，写入器的异常消息没有出口），而 `SourceSyncPeerRound.ApplyAsync` 转发层在 W6-103/105 只补了 `cancellationToken`、两个 sink 被吞掉；本轮把转发补齐，CLI 新增 `Warn(string)` 把 `SourceSyncRefusedText.LogLine` / `SourceSyncWithheldText.LogLine` 写到 stderr（`warning: ` 前缀，与 `export` 警告同形），stdout 在 `--json` 下仍恰好一个文档。
  用例：`MediaHub.Tests` 1700 → **1704**（真存储异常造被拒 1 例 + 未知类型被扣住 1 例 + 真 roundtrip 对端被扣 1 例 + 干净一轮无逐条行 1 例），App 工程 0 警告 0 错误；四条负向对照 1 / 1 / 3 / 4 红（D 让逐条行走 stdout，连既有 `Serve_KeepsAnUnknownSourceTypeWithheldEvenWithApply` 一起红）。仍未做：`import` 路径不在本轮范围；真实两机命令行对跑仍 **NOT_RUN**。
 W6-109：`--json` 的 `report` 段也说出「哪一条被拒、哪一条被扣住」。W6-108 把逐条行放到 stderr 之后，脚本读的 JSON 仍只有计数；本轮给 `report` 加 `refused[]`（`syncSourceId` / `action` / `reason`）与 `withheldEntries[]`（`syncSourceId` / `reason`）两个恒在的数组（干净一轮为空数组），数据源就是结果页与 stderr 已用的 `SourceSyncApplyReport.Refused` / `WithheldEntries`，只带身份、不带显示名；`docs/cross-device/W6-18-TRANSFER-CLI.md` 的 `report` 字段表同步补齐。
  用例：`MediaHub.Tests` 1704 → **1708**（被拒一行 1 例 + 被扣一行 1 例 + 干净一轮空数组 1 例 + 真 roundtrip 第一轮带对端被扣 1 例），一条负向对照 A 删 `refused[]` 2 红、B 删 `withheldEntries[]` 3 红、C 加 `displayName` 1 红、D 原因写成身份 1 红，快照逐字节还原；App 工程 0 警告 0 错误。仍未做：干跑仍无 `report` 对象（既有契约）、真实两机命令行对跑 **NOT_RUN**。
W6-110：Android「导出诊断日志」出口。新增 `core/logging` 的 `DiagnosticsReport`（把内存日志环形缓冲渲染成一份报告：标题/生成时间/应用版本/设备/条目数 + `---- 日志 ----` + `---- 说明 ----`；**每行导出时再过一次 Redactor**，防有人绕过 `MemoryLogger` 直接塞原文）与 `feature/settings` 的 `DiagnosticsExportPort` / `FileDiagnosticsExportPort`（写 `cacheDir/diagnostics/mediahub-diagnostics-yyyyMMdd-HHmmss.txt`）、`DiagnosticsExportText`（按钮/进度/结果句）；设置页「已配对设备」下加「导出诊断日志」按钮（`diagnostics.export`）与结果行（`diagnostics.result`），Hilt 在 `AppModule` 提供出口，ViewModel 单飞（上一次还在跑时再点不叠加）。导出日志只记条目数与字节数，不记目录路径。
   用例：`core/logging` 24 → **32**、`feature/settings` 418 → **425**（4 条出口用例 + 3 条 ViewModel 用例）；四条负向对照 1 / 1 / 1 / 1 红（日志行不再二次脱敏 / 文件名忽略 zone / 日志行拼上路径 / describe 不脱敏）。本机两模块 **32 / 0** 与 **425 / 0**；`assembleDebugAndroidTest` 与 `:app:compileDebugKotlin` 均 BUILD SUCCESSFUL（本轮发现并修好：androidTest 也直接构造 `SettingsViewModel`，加构造参数要给它一个不点按钮的出口）。
 W6-111：导出诊断日志的写盘路径搬进可测工程。Windows 侧按钮早有（`SettingsPage.xaml:93`），但渲染、命名与失败措辞全在 code-behind 里，而 `MediaHub.Tests` 不引用 `MediaHub.App`（WinUI 工程）⇒ 这条路 0 覆盖：报告没有应用版本/设备/条目数，失败还把异常原文贴到界面上；本轮新增 `windows/src/MediaHub.Net/DiagnosticsReport.cs`（`Render` / `Write` / `FileName` / `Describe` / `SuccessLine` / `FailureLine` + `WriteResult`），`LogService.Export()` 改为同一渲染器的薄壳并加 `Snapshot()`（锁内取副本），`OnExportLogClick` 只选目录与显示结果句；每条日志行与头部字段再过一遍 `LogService.Redact`，`bytes` 按 UTF-8 字节数记。
  用例：`MediaHub.Tests` 1708 → **1717**（行序/二次脱敏/头部脱敏/文件名/写盘自洽/占位失败净化/空日志/Describe/导出同源 共 9 例），App 工程 0 警告 0 错误；四条负向对照 1 / 2 / 1 / 1 红。仍未做：界面人工确认与真实两机对跑仍 **NOT_RUN**。
 W15：跨平台备份容器（Windows ↔ Android `.mhbackup` 互通）。用户口径变更：两机联调暂不做，同步改为本地/WebDAV 备份还原，且电脑与手机导出的文件必须互通。本轮先做容器层：新增零依赖工程 `windows/src/MediaHub.Backup`（crypto/envelope/DTO/URL 守卫/serializer 五文件），把 Android 的 `MHBK` v2 容器逐字节复刻 —— 关键是 Java `Cipher.doFinal` 的 `ciphertext‖tag` 布局与 .NET `AesGcm` 分开输出必须缝合，AAD 是 `magic|版本|算法|迭代数` 的稳定编码（头参数被改即解密失败）。跨语言向量由仓库外生成器产出（两份副本同 sha256，31 617 B），Windows 5 例 + Android 6 例互相解对方写的容器；三条负向对照 5 / 5 / 2 红，还原后逐字节相同。
   用例：`MediaHub.Tests` 1726 → **1754**（备份容器 23 例 + 跨语言向量 5 例）、`core/common` 660 → **666**（对照 6 例）；仍未做：备份 CLI、设置页入口、还原计划器接线、WebDAV 上传（当前只读）。
 W16：还原预览层（恢复计划器）。容器解出载荷之后，「里面的来源/进度/收藏落到本机时会发生什么」必须有可审阅的答案，而不是一按还原就写盘。新增 `windows/src/MediaHub.Backup/MhBackupRestorePlanner.cs`（387 行）：纯静态 `Plan(payload, localSources, strategy, localProgress)`，不读磁盘、不写字典、不改输入；身份判据对齐 Android `BackupRepository.compareIdentity` —— 类型只归大小写与首尾空白（不做别名猜测）、地址走 `NormalizeForIdentity`（保留显式默认端口、保留 query、丢 fragment）、`username` 序数比较（null ≠ ""）；合并模式下同身份 ⇒ `Identical` 且本机不旧于备份的进度/收藏走 newer-wins，身份不全等 ⇒ `Conflict` 且其下记录一律跳过，引用不存在来源的进度 ⇒ `Orphan` 并披露；替换模式覆盖已有且不做 newer-wins。与 Android 的唯一显式差异：冲突来源在 `IdRemapping` 里映射为 `null`（Android 恒等映射自身 id），防止调用方绕过裁决去写该来源。
   用例：`MediaHub.Tests` 1754 → 预期 **1776**（计划器 22 例：19 Fact + 1 Theory 2 行）；四条负向对照 A 账号比较写死 2 红 / B 冲突映射回自身 id 4 红 / C 关掉 newer-wins 2 红 / D 可覆盖集合只取 Identical 1 红，快照 sha256 逐字节还原。仍未做：真正落库（settings.json / history.json / 服务端收藏）、备份 CLI、设置页入口、WebDAV 上传。
  W17：Windows 导出采集层。手机 → 电脑此前只能「解密 + 预览」，电脑自己导不出对端可用的文件。新增 `windows/src/MediaHub.Backup/MhBackupExportCollector.cs`（267 行，零 NuGet）：`Collect(servers, preferences, skippedHistoryEntries, nowEpochMs, appVersion)` 纯函数，不读文件、不碰凭据、不加密；输入与 `settings.json` 的 `PersistedServer` 一一对应，输出 `Payload` 可直接交给 `MhBackupSerializer.Export`，并带 `SkippedServers`（名称 + 中文原因）与 `Notes`。设计取舍：未知类型跳过而不猜；`backupId` 用 `SyncSourceId`，缺失时按「类型|规范化地址|账号」SHA-256 派生 `win-<16 hex>`（同一来源跨次导出一致）；地址带 userinfo / `token` / `api_key` 一律拒绝（脱敏会让人以为备份里存了凭据）；偏好只导出默认倍速、自动下一集、播放信息浮层，字幕字号因两端单位不同不导出；本机观看进度只计数不映射（history.json 按路径、备份按条目，猜映射会把进度写错条目）；超过 1000 个来源抛异常而不静默截断。   用例：`MediaHub.Tests` 1776 → **1793**（采集层 17 例）；四条负向对照 A 跳过 URL 守卫 2 红 / B 不查重复 id 1 红 / C 不限倍速 1 红 / D 声明未知分区 2 红，逐字节还原。本轮踩到的工具陷阱：`fs.copyFileSync` 在 Windows 会保留快照旧 mtime，MSBuild 认为 DLL 仍最新而跳过重编译，导致还原后仍打旧二进制（2 条假红）⇒ 还原后必须 `utimesSync` 触碰或清理 `obj/bin`。仍未做：CLI 的 `--apply` 落库分支、设置页入口、WebDAV 上传。
  W18：备份命令行。容器、采集层、预览层都在，但用户没有可执行的出口 —— 设置页入口属 GUI 层（需空闲窗口），命令行是没窗口时唯一能跑的一条。新增 `windows/src/MediaHub.BackupCli`（一行 `Run`）与 `MediaHub.Backup/MhBackupCliCommand.cs`（423 行）：`export` 读 `settings.json` / 可选 `history.json`，经采集层与容器写出文件，打印来源数、被跳过来源与原因、说明、字节数、SHA-256、包含段，并提示「备份不含密码或令牌，还原后需要重新登录」；`import` 解密后只调计划器打印预览，**不碰任何文件**。三条硬约束：口令只从环境变量读（`--password-env` 可换名，命令行参数会进 shell 历史）、`import` 默认只预览、`--apply` 报用法错误而不是接受后什么都不做。本轮抓到的真缺陷：预览侧本机 id 原用 `SyncSourceId ?? ServerId`，与导出侧的 `win-<16 hex>` 派生不一致 ⇒ 同一台机器导出再预览把来源判成「新增」，真还原会重复写入；修法是把派生提升为 `MhBackupExportCollector.DeriveBackupId` 单一入口，两侧共用并对 Url / UserName 做同样的 trim。   用例：`MediaHub.Tests` 1793 → **1806**（CLI 13 例）；四条负向对照 A 接受 `--apply` / B 去掉非备份文件退出码 / C 预览退回 `SyncSourceId ?? ServerId` / D 口令错映射成 Corrupted，各恰好 1 红，恢复后 13/0、逐字节相同。环境事实：本会话 `dotnet restore` 对任何工程都报 `Value cannot be null. (Parameter path1)`，故本机用 `--no-restore` + 已存在的 `obj/project.assets.json` 构建（sln 级 `-p:Platform=x64 --no-restore` 成功、0 错误；新工程 assets 由兄弟工程引导），CI 上的真 restore 会覆盖这一点。仍未做（W19 已补 `--apply` 落库）：设置页入口、播放进度/收藏落库、WebDAV 上传。
  W19：备份命令行落库。W18 的 `import` 只会打印预览，用户看到「新增 3 个来源」却没有任何命令把它们写进本机。本轮新增 `windows/src/MediaHub.Backup/MhBackupRestoreApplier.cs`（296 行，零 NuGet）与 CLI 的 `--apply` 分支：计划器给出裁决，applier 只按裁决写「本机能表达的来源」与「有明确等价的偏好」——`New` 追加、合并模式 `Identical` 保本机、`Conflict` 跳过，替换模式原地更新并保留 `ServerId`；`PLEX`/`SMB`/`FN_NAS`/`LOCAL` 与无地址来源逐条跳过给原因。写入安全三条：写前留 `settings.json.bak-<yyyyMMdd-HHmmss>`（保留写入前原字节）、同目录 tmp + `File.Move(overwrite:true)` 原子写、同一份备份第二次执行输出「没有需要写入的变更：settings.json 逐字节未动」且不再生成 `.bak`；未知键原样保留，`settings.json` 不是对象/`Servers` 不是数组/JSON 坏了 ⇒ 退出码 8 且原文件不动。**明确不写**：播放进度（Windows 按文件路径记账、备份按「来源+条目」记账，缺映射）与收藏（服务端能力，需登录后写回），两条原因随回执打印，不假装恢复。   用例：`MediaHub.Tests` 1806 → **1822**（applier 12 例；CLI 13 → 17 例，旧的「`--apply` 一律拒绝」由新的落库用例替代）；四条负向对照 A applier 跳过 `New` / B `--apply` 不留底 / C 同源重复追加 / D 用法去掉 `--apply` 说明，各恰好 1 红，恢复后 `sha256` 与快照相等、全量复跑 1822/0。仍未做：设置页「备份与还原」入口、进度/收藏落库、WebDAV 上传、Android 反向对照。
  W20：WebDAV 备份上传。S3 阶段 A 剩下的事项里，「把备份放到远端」是唯一既不需要 GUI 窗口、也不需要用户临时给凭据的一项；而仓库里的 WebDAV 客户端（`windows/src/MediaHub.Providers.WebDav/WebDavApi.cs`）是只读的（只有 PROPFIND / OPTIONS / range GET，零 PUT / MKCOL / DELETE），备份此前只能落在本地盘。本轮在 `MediaHub.Backup` 内新增窄上传器 `windows/src/MediaHub.Backup/MhBackupWebDavUploader.cs`（190 行，零 NuGet）：一个动作 `PUT`，有账号发 `Basic`、没账号不发认证头，60 s 超时，失败折成稳定中文原因而不是把异常原文抛给调用方；`createCollection` 只在远端回 409 时对**最后一级**父集合做一次 `MKCOL`（201/200/204/405 视为已存在）再重试一次，多级路径不逐级猜。CLI 新增 `upload` 命令与退出码 **9（远端失败）**：本地读文件失败仍走 8，不会被误当成远端问题；远端口令用独立环境变量 `MH_WEBDAV_PASSWORD`（缺省名），与备份口令 `MH_BACKUP_PASSWORD` 分开——一个变量传两种凭据会让「谁的口令」含糊，命令行参数则会进 shell 历史。成功时打印已上传/远端地址/HTTP 状态/文件大小/SHA-256，并提醒备份不含密码或令牌、从远端取回后仍需本机口令。   用例：`MediaHub.Tests` 1822 → **1836**（上传器 11 例 + CLI 3 例，桩 `HttpMessageHandler` 顺序回放状态码、记录方法/URL/认证头/正文类型/字节，不连网）；四条负向对照 A `PUT` 不发认证头 2 红 / B 把 409 也算成功 3 红 / C 上传路径的本地 IO 失败改报远端 1 红 / D 去掉 `--url` 必填校验 1 红，逐字节还原、全量复跑 1836/0。本轮踩到的坑：该 IO 失败行在 `export` 与 `upload` 各有一处，JS `String.replace` 只换第一次出现，首版补丁改到了 `export`（对照回绿=改错位置），必须按方法段切片；`char` 版 `EndsWith`/`LastIndexOf` 带 `StringComparison` 会 CS1503。仍未做：WebDAV 下载/列目录/删除、用真实 WebDAV 服务器跑「上传→取回→本机还原」端到端（NOT_RUN）、设置页里的「传到 WebDAV」按钮、进度与收藏落库、Android 反向对照。
  W21：WebDAV 备份下载。W20 只解决了「放上去」，取回来仍要靠用户把文件从 WebDAV 客户端拖回本机；而播放器侧的 WebDAV 客户端是只读播放实现（PROPFIND / OPTIONS / range GET），不该把它的凭据库与认证弹窗拖进命令行。本轮新增 `windows/src/MediaHub.Backup/MhBackupWebDavDownloader.cs`（一次 GET + `ResponseHeadersRead`）：非 http/空路径/目录地址三种在**联网前**就拒（测试断言桩 handler 零调用）；`Content-Length > maxBytes` 直接 `TooLarge` 不读正文，无声明长度的流式响应按 81920 分块累计截断；0 字节 ⇒ `Empty`、实收与声明不等 ⇒ `Truncated`（不静默接受半截文件）；401/403 说「账号或口令不对」、404 `NotFound`、≥500 `ServerError`。CLI 加 `download`（`--url`/`--out` 必填、`--max-bytes` 正整数、口令只走 `MH_WEBDAV_PASSWORD`），成功后原子落盘并打印大小与 SHA-256，远端失败退出码 9，本地 IO 8，用法 2。验证：`BackupDownloadTests` 15 例（下载器 12 + CLI 3），全量 MediaHub.Tests 1836 → **1851 / 0**；四条负向对照 A 去预检 **2 红**、B 放宽截断判定 1 红、C 去目录预检 1 红、D CLI 忽略 `--max-bytes` 1 红，逐字节还原后复跑 1851/0。仍未做：列目录/删除/覆盖策略、真实 WebDAV 端到端（NOT_RUN）、设置页里「从远端取回」按钮（GUI 层）。
  W22：WebDAV 备份列目录。W20/W21 都要求调用方已知远端文件的完整地址，而备份文件名带时间戳，靠人记路径不现实。新增 `windows/src/MediaHub.Backup/MhBackupWebDavLister.cs`（一次 `PROPFIND`，`Depth: 1`，只读、只列一层、超时 60 秒）：正文根元素必须是 `multistatus` —— 桩测试里用「207 + HTML 错误页」钉住这条，没有它就会把服务端错误伪装成「远端没有备份」；名称优先 `displayname`，缺失则取 `href` 末段并百分号解码（中文文件名）；`getlastmodified` 的星期写错时严格 RFC 1123 会整条拒绝，这里丢星期重试一次；目录自身不返回，返回项的 `IsCollection`/`Size`/`LastModifiedUtc` 缺失就是 null，不猜。CLI 加 `list`（`--url` 必填、口令仍只走 `MH_WEBDAV_PASSWORD`、远端失败 exit 9）：默认只列 `.mhbackup` 并提示 `--all`，`--all` 连同目录与其它文件；文本逐项给「名称 · 大小 · 修改时间」，`--json` 给 `directories`/`files`/`backupFiles` 与 `entries`。验证：`BackupListTests` 14 例，全量 MediaHub.Tests **1872 / 0**（基线 1858 已含并行写者的 W6-113 +7，本轮 +14）；四条负向对照 A 去 `Depth` 头 / B 去 multistatus 守卫 / C 去星期回退 / D 去默认列目录提示，各**恰好 1 红**，逐字节还原后 sha256 相等并复跑 1872/0。仍未做：删除（不可逆）、递归/排序/分页、真实 WebDAV 联调（SERVER_UNVERIFIED）、设置页串起「列表 → 下载 → 还原」（GUI_UNVERIFIED）。
  W23：WebDAV 备份删除。远端备份会越攒越多，但删除不可逆，所以本轮只做「指名一个文件、默认先预览」：`MhBackupWebDavDeleter.cs` 在 `confirm=false` 时直接回 `ConfirmRequired` 且**一个请求都不发**（桩断言零调用）；命名守卫只允许 `.mhbackup`，集合地址/空路径/非 http(s) 在联网前拒；允许后先 `HEAD`（405/501 退回 `PROPFIND` + `Depth: 0`）确认存在再 `DELETE`，404 一律报缺失而不是成功；状态映射 401/403、404、405/501、≥500 各有原因，超时 60 秒。命令行 `delete` 默认预览并明说「加 `--confirm` 才会…」，本地预检把用法错误留在退出码 2、远端失败 9，口令仍只走 `MH_WEBDAV_PASSWORD`。`BackupDeleteTests` 18 例；四条负向对照 A 去扩展名守卫 / B 确认阶段 404 当存在 / C DELETE 405 不再映射 / D 去预览提示，各**恰好 1 红**，逐字节还原后 sha256 相等并复跑 1890/0。仍未做：真实 WebDAV 删除联调（SERVER_UNVERIFIED）、批量/递归删除与保留策略（不做）、设置页删除入口（GUI_UNVERIFIED）。
  W24：WebDAV 上传覆盖保护。上传成功即写远端，同名文件默认被覆盖 —— 传错口令或错载荷就会把上一份好备份盖掉，覆盖几乎和删除一样不可逆。本轮只加显式刹车、不改默认：`MhBackupWebDavUploader.UploadAsync` 增 `noOverwrite`，请求带 `If-None-Match: *`（RFC 7232 条件写，避免「先 PROPFIND 再 PUT」的 TOCTOU），远端已有同名文件回 412 ⇒ `Reasons.AlreadyExists`，不改远端；未开保护时收到 412 ⇒ `Reasons.PreconditionFailed`，两种口径分开；其余状态映射与 60 秒超时不变，`--mkdir` 建目录后的重试 PUT 同样带条件头。命令行 `upload … [--no-overwrite]`，成功文本加「覆盖保护：已开启（…）」，`--json` 两种回执都带 `noOverwrite`，口令仍只走 `MH_WEBDAV_PASSWORD`，远端失败仍是 9。验证：`BackupUploadTests` 21 例（原 14 + 7），全量 MediaHub.Tests **1897 / 0**（1890 + 7）；四条负向对照 A 用法文本与说明行同时去掉 `--no-overwrite`（首版只删用法行无效，说明行里还有同一 token）/ B 成功文案改字 / C 命令行把 `noOverwrite` 写成常量 false / D 无条件发条件头，各**恰好 1 红**，逐字节还原后 sha256 相等。仍未做：真实 WebDAV 服务端是否支持条件写与 412 回包（SERVER_UNVERIFIED）、改名另存与保留 N 份策略（不做）、上传前预览确认（GUI_UNVERIFIED）。
  W25：跨语言实文件。「电脑导出 → 手机能用」不能只靠生成器拼的向量，所以本轮用 CLI 真导出一份文件（输入见 docs §15.2：Emby 带 `sync-abc`、Jellyfin 空账号、WebDAV、本地文件夹四行，history 一条有进度一条 0），把同一份 2743 B 字节放到 `core/common/src/test/resources/backup/windows-cli-export.mhbackup` 与 `windows/tests/assets/windows-cli-export.mhbackup`。Android 侧 6 例：能解开、manifest 与 `recordCounts` 正确、空白账号是 null（Android 身份比较里 null ≠ 空串）、无 `SyncSourceId` 的来源是 `win-` + 16 位十六进制、`LOCAL` 不带端点、偏好只带三对等价值字段、进度与收藏为空、换口令是 `AuthenticationFailed`。Windows 侧同一套断言 + 一条进程级断言：`dotnet MediaHub.BackupCli.dll --help` 重定向后按 UTF-8 解码不得有替换字符。这条进程级断言逼出一个真缺陷：被重定向时 stdout 走系统代码页 936，`--json` 与中文全是乱码；修法是 `Program.cs` 里设 `Console.OutputEncoding`（无 BOM UTF-8），删掉该行作负向对照恰好 1 红，逐字节还原后复跑 7/7。仍未做：Android 的 `prepareRestore/restore` 落库层未走（本层之外 NOT_RUN）、设置页入口、进度/收藏落库、真实 WebDAV 服务端（SERVER_UNVERIFIED）。
  W26：播放进度与收藏的写回去向。上一轮把「电脑导出 → 手机能用」钉成了字节证据，但 `import` 对播放进度与收藏只回一句「没有落库」，用户看不出每条到底是没人能写、要登录、还是根本没被选中。recon 先把这句话拆开：Windows 的观看记录是 `PlaybackHistoryStore`，**按本机文件路径**记账，而备份里的进度是**（来源, 条目）**键，两者没有可靠映射；`MhBackupExportCollector` 因此从不导出进度。本轮交付纯函数分类层 `windows/src/MediaHub.Backup/MhBackupWriteOutlook.cs`（零 IO、零网络）：`orphan` / `not-selected` / `local-path-key` / `server-api` / `unsupported-type` 五类稳定码，`not-selected` 沿用计划器原话，Emby / Jellyfin 的进度与收藏归 `server-api`（原因写明「需登录后调用服务端接口，本命令不执行写回」），`LOCAL` 进度归 `local-path-key`（路径键与条目键不可互推）。预览正文、`--apply` 正文（含无变更早退分支）与两条 `--json` 回执都带上两行汇总与 `writeOutlook` 明细，末句改成「播放进度与收藏本命令不写（上面的方式说明写清了各自去向）」。验证：`MhBackupWriteOutlookTests` 9 例 + `BackupCliTests` 1 例（手工构造带 manifest 的载荷导出真实容器，跑 JSON 与文本两条路径），全量 MediaHub.Tests **1914 / 0**（1904 + 10），sln 级 `-p:Platform=x64 --no-restore` **0 错误**；三条负向对照 A `LOCAL` 改判 `server-api` / B `WEBDAV` 也当 `server-api` / C 去掉孤立分支 = **2/3/2 红**（每次都同时打到逐条与汇总），实现态快照逐字节还原后 sha256 相等。仍未做：真正的写回（`POST /Users/{uid}/Items/{id}/UserData`、`SetFavoriteAsync` 的登录后调用）NOT_IMPLEMENTED，所以 `server-api` 只表示「知道该走哪条路」；设置页入口 GUI_UNVERIFIED。
  W27：服务端播放位置写回接口。§16 让每条记录的去向可见，但「知道路由」不等于「能写」。本轮在 provider 层补上写口：新接口 `IProviderProgressWrite` 而不是往 `IProviderProgress` 加方法——读续播的 provider 不一定能保存外部来的位置，`ProviderHandle.ProgressWrite` 为 null 即不宣称可写；`MediaBrowserApi.UpdateUserDataAsync` 走 `POST /Users/{userId}/Items/{itemId}/UserData`，体里只有 `PlaybackPositionTicks`。方法返回**服务端随后报告的位置**：回执带字段原样返回，缺字段回读条目，仍无则 0；HTTP 200 只证明请求被接受，把请求值当结果会让还原层虚报已保存——同收藏口径。`MockMediaServer` 新增该 POST 分支，并刻意**不套 `MockResumeFloor`**（保存口存什么就是什么，套客户端规则会比真服更严），另给「写被忽略」与「回执省略字段」两个开关钉住这两种语义。验证：`ProviderPlaybackWriteTests` 6 例（路由/体、解包、丢弃、回读、404、401、Jellyfin 同路由），全量 MediaHub.Tests **1920 / 0**（1914 + 6），sln 级 0 错误；三条负向对照 A 纯回声 / B 回读恒 0 / C 去掉 `/UserData` = **1/1/4 红**（C 是四条用例的共同前提），实现态快照逐字节还原后 sha256 相等。仍未做：还原层没有调用 `ProgressWrite` / `SetFavoriteAsync`，`--apply` 依旧不写；真服 SERVER_UNVERIFIED。  W28：手机导出 → 电脑与手机都读得懂。§15 只钉了「电脑导出 → 手机导入」，反方向没有真文件证据；而 Android 的 `prepareRestore` / `restore` 虽有落库实现，此前只用内存假数据源测过。本轮把三件事一起钉住：①真 Robolectric 环境（in-memory `AppDatabase` + 真 `ProductionBackupDataSource` + 真 `BackupRepository`）里跑「生产导出 → `clearAllTables` + 偏好回默认 → 生产恢复 → 读回库」往返，断言 4 个来源的身份与端点、2 条播放进度、偏好逐项还原，以及白名单外 `playerVisualEffects` / `professionalInfo` 保留本机默认；②同一份导出字节（3271 B，sha256 `d6612bc2…c68b7`）落三处（模块产物目录、`core/common` 测试资源、`windows/tests/assets`，csproj 用 `Content` + `PreserveNewest` 拷贝），Android 6 例与 Windows 7 例各读一遍；③Windows 侧再喂给 `MhBackupRestorePlanner` 与 `MhBackupWriteOutlooks`：4 个来源全 New、2 条进度全 Apply 且全归 `server-api`（`local-path-key` 为 0），收藏两侧都不导出所以为 0。验证：`feature:settings` 427/0、`core:common` 678/0/11 skipped、`MediaHub.Tests` 1927/0。本轮零生产代码改动（只有测试、样本与 csproj 资产行），所以没有「恰好 1 红」的负向对照可做——如实记，不编。首跑唯一的红是夹具没种偏好（断言 MEDIA3 而默认是 AUTO），修在种子而不是断言。仍未做：on-device 磁盘库与真 GUI（DEVICE_UNVERIFIED / GUI_UNVERIFIED），收藏跨端仍不可携。
  W29：写回执行层。`MhBackupWriteback.cs`（272 行，零 IO）把写回去向变成请求再按服务端答案记账：进度回报位置与请求一致才算 `written`，收藏只在服务端回报已收藏时算 `written`；没有会话就报 `needs-login` 并在原因里写明「请求没有发出」（CLI 无凭据时全走这条，是真话不是占位）；空 id 与负位置在发请求前就拒；`not-applicable` 原样保留 W26 的分类原因，不把「本机路径键无法映射」改写成「已写」。CLI 两处回执新增 `writeback`（written/serverDidNotStore/needsLogin/failed/notApplicable/attempts/lines）与固定两行文案。验证：`MediaHub.Tests` 1927 → 1937/0；负向对照 A 任何回报都算 written 1 红、B 无会话算 not-applicable 3 红（逐条/汇总/命令行三处都断言同一件事）、C 去掉负位置守卫 1 红，快照 sha256 `c792c51a…17775` 逐字节还原后复验全绿。仍未做：App 侧适配器与设置页入口（生产路径暂无调用方）、真实登录态写回未跑（SERVER_UNVERIFIED）。
  W30：写回适配器。新增 `windows/src/MediaHub.Backup.Providers/MhBackupProviderWriters.cs`（3451 B）：`MhBackupProviderWriters(Func<string, ProviderHandle?> resolve)` 把「备份来源 id」解析成已登录 `ProviderHandle`，解析不到返回 null 让执行层如实报 `needs-login`（请求不发）；解析到则把 `ProviderHandle.ProgressWrite` / `IProviderFavorites` 适配成 `IMhBackupServerWriter`，服务端答案原样上交、不回声。合成句柄（有 handle 无写口）不算需登录，而是 `failed` 并说明缺哪个接口——否则用户会去重登一个根本没有该能力的来源。验证：`MediaHub.Tests` 1937 → 1943/0，6 例全部用 loopback `MockMediaServer` + 真 Emby/Jellyfin provider 走完 HTTP（写入后服务端存住、写被忽略回 `server-did-not-store`、收藏同形、无会话零请求、无写口两类 `failed`）；负向对照 A 进度回声 1 红、B 无写口当成功 1 红、C 收藏恒 true 1 红，快照 sha256 `bf673eb2…ef5e` 逐字节还原后复验全绿。仍未做：App 侧接线与设置页入口（GUI_UNVERIFIED / IMPLEMENTED_UNVERIFIED）、真实登录态写回未跑（SERVER_UNVERIFIED）。
  W31：句柄配对。新增 `windows/src/MediaHub.Backup.Providers/MhBackupHandleLocator.cs`：`MhBackupHandleLocator.Create(payload, handles)` 按「类型 + 端点地址」把备份来源配到本机已登录 `ProviderHandle`；`ForServer(id)` 命中则返回真实写通道，本机没有该来源则返回 null（执行层如实报 `needs-login`、请求不发），地址不一致或有多个候选则返回固定拒绝通道（`failed` + 明确原因，绝不冒充登录问题）。地址归一：scheme/host 小写、默认端口省略、末尾斜杠去掉，因此 `https://Media.Example:443/emby/` 与 `https://media.example/emby` 是同一端点；备份没地址时只在「本机恰好一个同类型来源」时才配对。验证：`MediaHub.Tests` 1943 → 1952/0，9 例（其中一例用 loopback mock + 真 Emby provider 走完 locator→执行层→HTTP，断言服务端真的存住 1200000000 ticks）；负向对照 A 地址不一致取第一个 1 红、B 多候选取第一 1 红、C 无句柄冒充拒绝 1 红，快照 sha256 `4f7d0442…e6ca` 逐字节还原后复验全绿。仍未做：App 未引用该工程、未把 `SourceRegistry.Handles` 交给 locator、无设置页入口（IMPLEMENTED_UNVERIFIED / GUI_UNVERIFIED）；真服 SERVER_UNVERIFIED。
唯一允许跳过的是两个环境门控套件：`SourceSyncTlsInteropTest`（core/common，W6-32 的客户端方向）与 `SourceSyncListenerInteropTest`（core/database，W6-38 的反向方向），两者都要真实 Windows `SyncCli` 的 DLL 才能跑，CI runner 上按 JUnit5 assumption 跳过：门禁脚本用 `ENVIRONMENT_GATED_SUITES` 逐个类点名放行，同时还要求这类套件必须出现在报告里（凭空消失同样报错），其他任何被跳过的用例仍然是硬失败。
本地负向验证过这两条：把整套 XML 移走 → 22 条问题（1 条套件 + 21 条方法）；只删一个 `<testcase` →
恰好 1 条 `PairingVectorsTest#rejected_addresses_match_windows`。

> 历史记录：head `2757285` 时记录的 477（373 + 104）与当时 Android CI 的一处不稳定用例失败
> （`core/network` 的 `MpvHttpBridgeLifecycleTest.stop cancels target upstream while response body cannot finish`）
> 均已过时；`f5e4eb7` 的 Android CI 为 success，该用例是否彻底稳定未做专项反复复现。

真服 GUI 验收脚本入库在 `windows/tools/acceptance/`（`r7-*`、`u1/`–`u4/`），可用 `pwsh` 7 重放；
证据目录被 `.gitignore` 排除，可在本机重跑复现。

### 引擎许可证（影响可发行性）

- 生产基线 `windows/native/libmpv/libmpv-2.dll` 为 **GPL-3.0-or-later**（构建未传 `-Dgpl=false`）。
- LGPL 候选已构建于 `windows/engine/lgpl/dist/libmpv-2.dll`（3,327,274 B，sha256 `20035902…3C0A`），
  但**尚未切换到产品**。
- 因此**在完成引擎切换与合规判定前，Windows 客户端不具备分发条件**。
  详见 [windows/THIRD-PARTY-NOTICES.md](windows/THIRD-PARTY-NOTICES.md) 与 `windows/docs/licensing/`。
- Vulkan 必要性评估见 [windows/docs/licensing/VULKAN-NECESSITY.md](windows/docs/licensing/VULKAN-NECESSITY.md)（W37）：产品把 `gpu-api` 钉成 `d3d11`、默认 `gpu-context=d3d11`，候选缺 Vulkan 不影响现有发货路径；但候选相对 GPL 基线少这一项能力，是否在替换基线前补齐由维护者在 §5 的 A/B/C 里决定，默认 flavour 不变。
- 许可证面核对器 `windows/tools/check-licence-surface.ps1` 现为 **57 项**：W32 起新增 `sbom-inventory`（比对本仓库 SBOM 与「当场重新解析出的依赖图」）、`sbom-inventory-licences`（比对许可表达式）、`sbom-source-revision`（SBOM 记录的本机提交须在当前分支历史上）、`sdk-pin-matches-report`（W33+W34：报告须由仓库根 `global.json` 钉住的 SDK 10.0.113 生成；`windows-ci.yml` 已同步钉住该 SDK 与 `fetch-depth: 0`，浅克隆下来源提交判定降为 WARN；`windows/Directory.Build.props` 关闭 NuGet 包修剪（`RestoreEnablePackagePruning=false`）让还原图在任何机器上一致）、`notices-inventory`（W35：notices 每一行须仍对应当场解析的依赖图——漏包、版本或许可漂移即红）、`notices-declarations`（W35：csproj 每个直接声明的包都必须在 notices 里出现）、`lgpl-candidate-hashes`（W36：入库 LGPL 候选件须仍与 `windows/engine/lgpl/dist/dist-hashes.txt` 记录一致）、`lgpl-candidate-claims`（W36：十一个引用候选身份的文档/常量须与磁盘字节一致，字节数与 sha256 都要对）、`vulkan-claims`（W37：候选特性表须仍含 `d3d11`/`d3d-hwaccel`/`libplacebo` 且不含 `vulkan`、`MpvPlayer.cs` 须仍把 `gpu-api` 钉成 `d3d11`、`windows/src` 下不得出现 vulkan 字样，且 `VULKAN-NECESSITY.md` 的两行结论仍在，否则许可证面的「Vulkan 非必需」不再成立）、`lgpl-licence-table`（W38：LGPL flavour 的 33 个 DLL 必须与 `component-licences.txt` 的逐行声明一一对应——缺行、表被改写、证据行号指到别处或清单行数不符即红；该表此前少 5 个包是收集脚本的缺陷，已补齐 33 行且缺一行即报错）、`packaging-claims`（W39：`windows/docs/licensing/PACKAGING.md` §0 的六行发布/签名状态须与仓库一致——App csproj 仍是 unpackaged self-contained portable、`.github/workflows` 无签名令牌、仓库无 `.appxmanifest`/WiX/Inno/NSIS 工程（`obj/`、`bin/`、`artifacts/` 构建输出除外）、`windows-ci.yml` 仍含 portable publish 与 artifact 上传；签名 SIGNING_BLOCKED、发布 RELEASE_BLOCKED、干净机 NOT_RUN 由此钉住、`package-licence-staging`（W40：发布树必须真的带 `licences/` 的六个文档 + `MANIFEST.txt`——`windows/tools/stage-licence-files.ps1` 由 `windows-ci.yml` 在 publish 之后调用、smoke check 断言七个路径；门禁会把该脚本重跑到临时树并比对摘要与清单，脚本缺失/清单缩水/摘要不符/CI 不再调用即红））、`check-inventory`（W42：脚本第 13 段声明的 53 个检查 id 必须与本次运行发出的 id、`LICENSE-SURFACE-CHECK.md` 点名的 id、以及该文档与 README 声明的数量四者一致——新增检查忘了登记，或数量没跟着改即红）、`engine-flavour-default`（W43：默认引擎 flavour 必须仍是 GPL 基线——`MediaHub.Player.Mpv.csproj` 仍把 `LibMpvFlavour` 缺省成 `gpl`、两个 flavour 仍映射到 `native\libmpv` 与 `engine\lgpl\dist`、其它工程与 workflow 不得构建候选、`LGPL-ENGINE-SWITCH.md` 的 `engine-flavour-status` 三行块仍在；默认被切走或文档不再声明即红）、`lgpl-compliance-block`（W41：`windows/docs/LGPL-COMPLIANCE.md` §5.1 的机器可读组件表须与当场解析的依赖图一一对应，26 个随包组件里漏一个、多一个或许可串不同即红）、`lgpl-compliance-baseline`（W41：该文档 §1 引的 GPL 基线——文件、千分位字节数、sha256、版本串——须仍等于报告解析出的值）、`licence-decision-claims`（W44：`windows/docs/licensing/LICENCE-DECISION.md` 的 `licence-decision-status` 三行状态块须仍在（发布阻堵、引擎标签 GPL-3.0-or-later、标签错配已于 2026-10-31 解决），正文不得写回 2026-10-14 版「仓库标错」的陈旧声明，两份 notices 里 `libmpv (mpv)` 一行都须仍写 GPL-3.0-or-later）、`adr-packaging-claims`（W45：`windows/docs/adr/ADR-W004-packaging-and-distribution.md` 的 `adr-packaging-status` 五行状态块须仍在（默认 portable + 自包含、MSIX 未实现、签名无证书、包内许可自 W40 起由 CI 暂存、native libmpv 仍被 ignore 并由 `fetch-libmpv.ps1` 拉取），ADR 不得再写「包内零许可文件」的陈旧说法，且 ADR 引的四个包属性必须与 App csproj 当场取到的值逐字相同、`engine-pins-claims`（W46：`windows/tools/fetch-libmpv.ps1` 里钉的归档摘要、解包后 `libmpv-2.dll` 摘要与归档文件名，必须在三份引用它们的文档——`windows/THIRD-PARTY-NOTICES.md`、`ADR-W004`、`REPRODUCIBLE-BUILD.md`——里仍然逐字出现；换 pin 而不同步改文档即红）、`capability-map-claims`（W47：`windows/docs/CAPABILITY-MAP.md` §0 的九行状态块须逐字保留、测试行不得再写死用例计数、且它声称的发布状态要与 `PACKAGING.md` §0 交叉一致）、`capability-map-pointers`（W53：同一张表的**指针与词汇**——每个 markdown 链接的本地目标必须仍存在，内联代码里的仓库路径必须能在六个声明根（仓库根、`windows`、`windows/src`、`windows/docs`、`windows/tools`、`.github`）之一命中，全表的状态词必须落在图例的封闭词汇表内（图例本身仍须定义六态），且测试行不得贴着 `MediaHub.Tests` / `MediaHub.WebDav.Tests` 写死「N 条」计数、表须仍带 `test-count-authority: ci-print`——文档改了名/挪了目录/新造状态词/把计数写回表里即红）、`quiet-run-claims`（W48：`windows/docs/ACCEPTANCE-QUIET-RUNBOOK.md` §0 的九行门禁事实须仍成立——空闲阈值 180 s、`-WaitForIdleMinutes` 默认 0、空闲来源 `GetLastInputInfo`、QUNS 只允许 5/6、看门狗 700 ms 轮询、abort 标记 `watch-*.abort`、套件内重启用 `MH_ALLOW_ACTIVE`、abort 文件用 `MH_QUIET_ABORT_FILE`、守卫优先级 abort 标记 > `MH_ALLOW_ACTIVE` > idle/QUNS；同时 `run-quiet.ps1` 的默认值、`MhQuiet.psm1` 的 QUNS 白名单与轮询、`MhUia.psm1` 的 `Start-MhApp` abort 守卫都必须仍与它一致；把门禁放宽或把承诺改小即红）、`resume-floor-claims`（W49：续播下限契约 —— `windows/docs/W8-RESUME-FLOOR-CONTRACT.md` §0 的八行阈值/用例数须与 `MockMediaServer.cs` 的常量、以及契约测试实际展开出的用例数三者一致——放宽下限、删判定分支、加减用例没同步文档即红）、`log-file-claims`（W50：`windows/docs/W14-DIAGNOSTIC-LOG-FILES.md` §0 的十五行滚动日志契约——每文件 1 MiB、最多 5 个、轮转只在两条 Append 之间、`Append` 永不抛出、五类可恢复磁盘错误只记 `LastError`、内存环 2000 条、导出多一行目录指针——须与 `LogFileSink.cs` 的默认常量与轮转触发式、`LogService.cs` 的注入点与「内存环 → 文件 → EntryAdded」写入顺序、`AppServices.cs` 建在 `%LOCALAPPDATA%\MediaHub\logs` 的组合根、以及 sink 测试实际展开出的 9 例六方一致；放宽轮转、让 `Append` 抛出、把脱敏搬进 sink 或用例数不跟文档同步即红）、`cross-doc-pointer-claims`（W58：跨文档**行号**引用契约——`windows/docs/licensing/W5-LGPL-BUILD.md` §9 声明的 14 条指针逐条重解：引用方文档必须仍原样写着它声明的 `文件:行`，被引区间必须落在目标当前行数内，且区间文本必须仍含声明的锚点短语；契约块还须自指本项并声明 `entry-count`。目标文档在前面插一行、引用方换了行号、块被删或条目数不符即红；刻意不做全仓引用普查，因为大量「文件:行」出现在 basename 引用与负向对照散文里）；CI 随 `windows-ci.yml` 的 Licence report 步骤自动跑，细则见 `windows/docs/licensing/LICENSE-SURFACE-CHECK.md` §3.1/§3.3/§3.4/§3.5/§3.6/§3.7/§3.8/§3.9/§3.10/§3.11/§3.12/§3.13/§3.14/§3.15/§3.16/§3.17/§3.18/§3.19/§3.20/§3.21/§3.22/§3.23/§3.24/§3.25/§3.26/§3.27。

- 日期快照审计（W51）：`doc-audit-snapshot-claims` 要求 [windows/docs/W12-DOC-AUDIT.md](windows/docs/W12-DOC-AUDIT.md) §0 的 `doc-audit-status` 块与正文一致（`baseline-head` 必须是本分支上真实存在的祖先提交），并且该文档继续自称 as-of 快照、第 4 节不可判定清单仍在——2026-10-24 的 477 tests 等数字此后不得被当作当前权威。
- 文档残留与围栏（W52）：`doc-residue-claims` 扫描仓库内的文本文件（默认扫描根是仓库根，可用 `-DocsScanRoot` 指到副本），钉住三件「把文档/脚本写坏」的事：① 生成期占位符残留——正文里出现未替换的记号，确要讨论该记号的行必须带 `residue-allow` 标记；② 每份 markdown 的代码围栏行数为奇数（有围栏没闭合，后面的段落会被吞进代码块，状态块会被渲染成正文）；③ 一行里粘了两条表格行（`||` 出现在行首为 `|` 的行上，且先剥掉行内代码跨距再判）。它同时要求 CAPABILITY-MAP §0 的状态块仍被真围栏包住，并带「扫到的文本文件少于 20 个即红」的哨兵。

- 能力对照表指针与词汇（W53）：`capability-map-pointers` 只看 §0 之外的三件事——表格里每个 markdown 链接的本地目标必须仍存在（改名/挪目录后不能留死链）、内联代码写出的仓库路径必须能在六个声明根（仓库根、`windows`、`windows/src`、`windows/docs`、`windows/tools`、`.github`）之一命中、全表的状态词必须落在图例定义的封闭词汇表内（新造的状态词与真状态在渲染上无法区分）；它同时把用例计数纪律补全：测试行不得贴着 `MediaHub.Tests` / `MediaHub.WebDav.Tests` 写死「N 条」（中文计数正是从 W47 的英文禁令下溜走的），状态块必须逐行含 `test-count-authority: ci-print`。表不存在 ⇒ `SKIP`（退出码 0）。

- W13 探针记录（W54）：`engine-probe-claims` 把 [windows/docs/W13-LGPL-ENGINE-PROBE.md](windows/docs/W13-LGPL-ENGINE-PROBE.md) 钉在实物上——§0 `engine-probe-status` 块的 13 个键、两个 dll 的摘要与字节数必须与探针脚本钉死的 `ExpectedGplSha256 / ExpectedGplBytes / ExpectedLgplSha256 / ExpectedLgplBytes` 一致，并与 `windows/tools/fetch-libmpv.ps1` 的基线摘要、`windows/engine/lgpl/dist/dist-hashes.txt` 的候选记录一致；第 2 节交付物表必须与 `windows/src/MediaHub.EngineProbe` 目录一一对应且行数相符；断言条数按脚本结构当场算出（不在 `foreach` 里的 + 每个 flavor 的 × flavor 数）再与文档比较；「只解码、不显示、不出声」「不能外推到 GUI」两条限制必须仍在，且文档不得出现 `GUI_PASS` 一类把解码读成 GUI 验收的说法；根 `.gitignore` 必须仍忽略探针证据目录。文档缺失 ⇒ SKIP。
- LGPL 构建记录（W55）：`lgpl-build-record-claims` 把 [windows/docs/licensing/W5-LGPL-BUILD.md](windows/docs/licensing/W5-LGPL-BUILD.md) 钉在 `windows/engine/lgpl/` 的实物上——§8 `lgpl-build-status` 块的 17 个键须齐全，候选 dll 的摘要与字节数须同时等于磁盘实测、`dist/dist-hashes.txt` 记录与 `probe-lgpl-info.txt`；`gpl-baseline-sha256` 须仍等于 `fetch-libmpv.ps1` 的 `$DllSha256`；MSYS2 包数须在状态块、§1.2 正文与 `msys2-package-hashes.txt` 的摘要行数里三方一致（本轮就抓到一处真实漂移：文档写 31、证据 32 行、缓存里也是 32 个 tarball）；引擎 feature 数须仍是 28 且列表不含 `gpl`；FFmpeg 版本 8.1.1、`d3d11va`+`d3d12va` 与三个 `--disable-gpl/version3/nonfree` 须一致且不得回退成 `--enable-*`；运行时闭包须仍是 33 项（读 `dist/runtime-dependencies-collected.txt` 的逐行身份记录——33 个 DLL 本身按设计不入库，工作树里若真存在则个数也要相符）；文档引用的 6 个构建脚本与 4 个探针文件须存在；探针日志须仍出现 d3d11va、WASAPI 与 `MPV_PROBE PASS`；文档不得改口自称 `is fully compliant` / `is release-ready` 一类结论。文档缺失 ⇒ SKIP。

- SBOM 两 flavour 账目（W56）：`sbom-flavour-claims` 把 [windows/docs/licensing/SBOM.md](windows/docs/licensing/SBOM.md) §9 的 `sbom-flavour-status` 块（17 键）与 §7.1/§7.2 的两张表、`windows/engine/lgpl/dist/runtime-dependencies-collected.txt`、`dist/flavour-builds.txt` 与 `fetch-libmpv.ps1` 的钉子对上——`gpl-files + sibling-dlls == lgpl-files`、`gpl-bytes - (gpl-engine-bytes - lgpl-engine-bytes) + sibling-bytes == lgpl-bytes`、依赖清单行数与字节和、§7.2 家族表的 Files/Bytes 合计、两个引擎身份，任一处被单独改动都会红；它刻意**不**重建两个 `dotnet publish` 树（CI 里没有构建产物，形状只在本机量过一次），并要求状态块保留 `measurement-shape` / `ci-reproduces` 两个诚实标签、§7 不得改口说许可义务已了结。文档缺失 ⇒ SKIP。

- 可复现性记录（W57）：`reproducible-build-claims` 把 [windows/docs/licensing/REPRODUCIBLE-BUILD.md](windows/docs/licensing/REPRODUCIBLE-BUILD.md) 钉在仓库上——§0 `reproducible-build-status` 的十六行状态块须齐全；`dotnet-sdk` / `roll-forward` 须等于仓库根 `global.json`；解包后 `libmpv-2.dll` 的摘要与字节数（120,989,696 B）、归档名与归档摘要（31,562,418 B）须逐字等于 `windows/tools/fetch-libmpv.ps1` 钉的常量；`windows-ci.yml` 须仍含 restore / build / test / publish / `-o ./artifacts/portable` / smoke / upload 的步骤 token，而记录本身**不得**再出现 `lines <数字>` 形式的工作流行号（行号会漂——2026-10-14 写下的三处本轮已修）；`licence-files-in-package` 须与 `PACKAGING.md` §0 一致（包内许可自 W40 起由 CI 暂存），§5 不得再写「包内没有许可文件」；`current-shape` 须引用 `SBOM.md` §9 的 526 文件 / 348,275,148 B，`publish-shape` 须保留 2026-10-14 / 522 文件 / 347,972,263 B 的日期标注（两份测量相差 4 个文件，**不做算术声称**）；两个 verdict（.NET 半边可从干净检出复现、引擎半边此处不可复现）与 `not yet claimable`、`re-measure` 两条诚实边界须仍在，且不得把历史计数写回配方当今天的期望值。文档缺失 ⇒ SKIP。


- 跨文档行号指针契约（W58）：`cross-doc-pointer-claims` 把「谁按行号引用了哪份记录」变成可核对的契约——[windows/docs/licensing/W5-LGPL-BUILD.md](windows/docs/licensing/W5-LGPL-BUILD.md) §9 的 `line-pointer-contract` 块声明 14 条指针（引用方文档 / 被引区间 / 区间里必须仍有的锚点短语 / 目标文档），覆盖 `LGPL-COMPLIANCE.md`、`THIRD-PARTY-NOTICES.md`、`SBOM.md`、`LGPL-ENGINE-SWITCH.md`、`VULKAN-NECESSITY.md`、`W12-DOC-AUDIT.md` 对 W5 记录与 `W13-LGPL-ENGINE-PROBE.md` 的引用。任一条失效即红：引用方不再写着那个 `文件:行`、区间超出目标当前行数、或**目标文档在前面插了行**导致锚点短语移出区间（这正是它要防的静默漂移）。契约块放在目标文件末尾，因此它自己不会移动被保护的行。

- 日期快照的历史数字（W59）：`doc-audit-history-claims` 把 [windows/docs/W12-DOC-AUDIT.md](windows/docs/W12-DOC-AUDIT.md) 的快照数字变回「在它自己的基线提交上可复核」——§6 `doc-audit-history` 块声明 `history-baseline-head` 与 5 条日期化断言（[windows/docs/licensing/W5-LGPL-BUILD.md](windows/docs/licensing/W5-LGPL-BUILD.md) 在 `282dcc20` 上是 252 行；`windows-ci.yml` 当时 140 行，`:114-119` 是 `dotnet publish`、`:121-129` 是 smoke check、`:131-140` 是 artifact 上传）。判据用 `git show <基线>:<记录>` 现算行数与区间，而不是比对工作树现值——所以「就地改成现值」与「当年就写错」都会被抓住；正文仍须把这些数字作为当时的快照呈现（现值另有对照数字 342 / 246）。文档缺失 ⇒ SKIP。
- 诊断日志导出目录行的两种合法形态（W60）：`log-file-claims`（第 43 项）原先只认 inline 形态（`LogService.cs` 里直接 `sb.AppendLine("# 滚动文件目录：" + FileSink.DirectoryPath)`）。W6 分支的 S0 合并把导出渲染拆到 [windows/src/MediaHub.Net/DiagnosticsReport.cs](windows/src/MediaHub.Net/DiagnosticsReport.cs)（`RollingDirectoryPrefix` 常量 + `lines.Add(RollingDirectoryPrefix + rollingDirectory);` + `string? rollingDirectory = null`），`LogService.Export()` 只留 `DiagnosticsReport.Render(..., rollingDirectory: FileSink?.DirectoryPath)` —— 同一份承诺、只是渲染位置不同，而 PR #39 的 windows-ci 因此在 `log-file-claims` 上连续红了五个提交（`19e8561d` / `e897c629` / `25bd599f` / `6295b420` / `164de3b9`）。现在任一形态成立即 PASS，PASS 文案写明命中的是 `(inline shape)` 还是 `(delegated shape)`，两种都不成立时失败文案同时点名；delegated 形态另需共享渲染器仍含那三处字面量，写入顺序判据不变。新增路径参数 `-LogReportPath`，**检查总数仍 53 项**（参数是入口，不是判据；`check-inventory` 因此不受影响）。
- 标题行粘连与标题行重复（W61）：`doc-residue-claims`（第 46 项）原先只查占位符残留、围栏奇偶、表格行粘连（一行两条竖线）与能力表状态块围栏，**从不看标题** —— 因此 `## 5. 这个工具**不**覆盖什么` 被写成「自己接自己」（`## 5. …## 5. …`）时守卫仍然全绿。现在补两条判据：同一行里把同一个 1–6 级标题写两遍 ⇒ `is two heading lines glued together`；同一标题行紧跟上一条逐字相同的标题行 ⇒ `repeats the previous heading line verbatim`。围栏内跳过、`residue-allow` 豁免、非标题行不参与（正文重复不在本项管）。首跑立刻抓出**三处真实损坏**：`TASKS.md` 第 446 行（CRLF 文件）、本文件第 384 行、以及被 W60 提交带进来的第 1162 行。**检查总数仍 53 项**。
- W8 续播记录的源码指针（W62）：`resume-source-pointer-claims`（第 54 项）把 [windows/docs/W8-HEADLESS-RESUME.md](windows/docs/W8-HEADLESS-RESUME.md) 里「谁引用哪一行源码」钉成 §11 的契约块（`resume-pointer-count: 20` + 20 条 `cite=路径:起-止 ; anchor=区间内必须仍有的字面量`，另加 `resume-pointer-owner` 与行数口径）。守卫逐条重解：文件在、区间落在 `[System.IO.File]::ReadAllLines` 数出的行数内、区间原文仍含锚点；再加一条覆盖判据——把块从正文剔除后用正则扫 `*.cs|*.csproj|*.ps1` 的 `文件:行号`，正文里出现块没声明的引用即红（漏声明同样是「没人能跟的引用」）。起因是两处真实漂移：`headless-resume.ps1` 的 `function New-IdentityHeaders` 在 `57ea2798` 后从 138 行移到 **146**、`setup-test-server.ps1` 的强杀进程块从 125-127 移到 **158-159**，文档两处指针静默失效了 10 天——印证「行号只靠人眼维护必然过期」。本机首跑如实 1 红（`check-inventory` 数量与 id），修完 `checks=54 failed=0`；六条负向对照（改锚点/改行号/删块/正文新增未声明引用/改 `resume-pointer-count`/路径不存在⇒SKIP）各恰好 1 红。W62 起核对器为 **54 项**，新增参数 `-ResumeSourceDocPath`。
- W8 续播记录的断言条数（W63）：`resume-record-count-claims`（第 55 项）把 [windows/docs/W8-HEADLESS-RESUME.md](windows/docs/W8-HEADLESS-RESUME.md) 里的**计数**钉成 §12 的契约块（`resume-probe-assertions: 16` / `resume-driver-fixed-assertions: 15` / `resume-driver-per-server-assertions: 2` / `resume-driver-servers: 2` / `resume-driver-assertions-total: 19`）。守卫当场重算四件事：§4 断言表的 id 集合与 [windows/src/MediaHub.ResumeProbe/Program.cs](windows/src/MediaHub.ResumeProbe/Program.cs) 里的 `Check("<id>")` **双向相等**；驱动的固定条（首参是字面量名）、每服条（首参是 `($pair.Label + …)`）与 `foreach ($pair in @(…))` 里的服务器数，`fixed + per-server × servers` 必须等于块里的总数；§7 退出码表里「驱动 `0`」那一行必须写着当前总数。起因是一次真实陈旧：§10（2026-10-29）给驱动补了两条版本断言，驱动从 17 条涨到 19 条，而退出码表仍写「17 条驱动断言全过」整整六天且门禁全绿——不是重算出来的计数就是没人能信的数字。本机首跑如实 1 红（`check-inventory` 数量与 id，本项自身 PASS），修完 `checks=55 failed=0`；负向对照六条（改块内探针数/删断言表一行/改固定条数/退出码表退回 17/删整块/记录文件不存在⇒SKIP）各恰好 1 红。W63 起核对器为 **55 项**；本轮还修掉两处自己的缺陷：驱动三键名错配（`fixed-assertions` vs `driver-fixed-assertions`，导致判据 C 一度空转）与「块被删时不发射检查」的空洞。
- W8 续播记录的常量（W64）：`resume-record-constant-claims`（第 56 项）把 [windows/docs/W8-HEADLESS-RESUME.md](windows/docs/W8-HEADLESS-RESUME.md) 里**非行号、非计数**的常量钉成 §13 的契约块（`resume-probe-min-runtime-seconds: 300` / `resume-probe-settle-milliseconds: 750` / `resume-probe-max-depth: 3` / `resume-probe-ticks-per-second: 10000000` / `resume-fixture-seconds: 600`，另有四个 `resume-derived-ticks-*`）。守卫当场解析 `Program.cs` 的 `MinimumRuntimeTicks = <n> * TicksPerSecond`、`SettleMilliseconds { get; init; } = <n>`、`const int MaximumDepth = <n>` 与块比对（B），用 600 s × ticks/s 重算 40% / 1% / 2% 四个 tick 数并核对正文里的「N 000 000 000 ticks」分组写法（C），再要求正文仍写着「固定等待 750 ms」「深度上限 3」「≥300 s」（D）；块被删或键缺失 ⇒ 红，文件缺失 ⇒ SKIP。服务端策略（Jellyfin `MinResumePct=5` / `MinResumeDurationSeconds=300`、Emby 行为实测的 2%）来自运行中的服务器，不在本项范围。检查总数 **55 → 56**。
- W12「判不了」登记表（W65）：`doc-audit-untested-claims`（第 57 项）把 [windows/docs/W12-DOC-AUDIT.md](windows/docs/W12-DOC-AUDIT.md) §4 的**边界登记表**钉成 §7 契约块 —— 6 条 `id=` 各带 `row=` / `reason=` / `status=`，判据四条：A 块自指与条数 ≥ 6；B `reason` / `status` 必须落在块里声明的**闭词表**内；C `row=` 去反引号后必须是 §4 某行第一格的前缀、该行正文须含声明的 `status`，且**出现 `EXECUTED_PASS` / `DEVICE_VERIFIED` 的行其 status 必须是 `DOC_CLAIM_ONLY`**（只允许引用被审计的主张，不允许就地升格）；D 带 `cite=` 的条目区间须仍含锚点。本轮真修一处漂移：§4 引的 `windows-ci.yml:63-69` 早已不是测试步骤（现为 Restore + Build，测试在 `:71-77`）。检查 56 → **57 项**。

## 安全约定（强制）

- 禁止源码硬编码 Token / Cookie / 密码。
- Token 走 `core:security`（Android Keystore AES/GCM 加密存储）。
- 临时播放 URL 绝不落库（ADR-003），播放时由 Provider 动态解析。
- 日志统一经 `Redactor` 脱敏（Authorization / Cookie / Token / 密码）。

## 多 AI 协作

开始任务前先读：README / ARCHITECTURE / ROADMAP / TASKS / DECISIONS / HANDOFF。
完成任务后更新：TASKS / CHANGELOG / HANDOFF（重要决策同步 DECISIONS）。
