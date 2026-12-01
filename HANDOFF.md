# 交接文档（HANDOFF）—— 每个 AI 必读

## 2026-10-14 遗留问题核验（M4）

- 8 项遗留逐项核验完成（只读，未改生产代码、未评论/关闭/合并任何 PR），完整证据与逐项建议见 [遗留核验报告](docs/reviews/legacy-verification-2026-10-14.md)。
- 结论分布：**已被 main 覆盖 4 项**（PR #6、PR #20、Room 3→4、EndpointTestService F04/F06）；**仍存在真实缺陷 2 项**（PR #16 脱敏未完成、PR #10 的 2 条视觉计时缺陷）；**待补测试 1 项**（T0002 选轨测试迁移）；**待真机/真服 1 项**（SLOW-FINAL）。
- CI 证据基线：run `38496435020`（main @ `1246313`）三 job SUCCESS，其中 API32 job 实执数据库 connected 测试、build job 实执 `:core:network:testDebugUnitTest` 与 `:core:database:testDebugUnitTest`。
- 安全边界：PR #16 的未脱敏内容**未**复制进任何新提交、日志或文档；本报告与台账一律使用 `<redacted>` 占位。
- 待授权动作：关闭 PR #6 / PR #20、对 PR #16 提交脱敏补丁、为 PR #10 的两条缺陷开补丁 PR —— 本轮**均未执行**。

## 2026-10-14 A4 收敛：候选并入 main（真机/真服验收由用户暂缓）

- 主线 `369b5a77` = PR #24 合并（父：`e06ad3b`←PR #18 备份、`75b3d42`←PR #26 文档、`23ddd5b`←A4 线 + B 收敛候选 `22e424d`）。PR #23/#25 记为已合并；PR #22 以"被主线实现取代"关闭并附源码证据；PR #6/#16/#20 仍开启待处置。
- 集成方式：隔离 worktree `D:\deepseek_test\mh-converge-20261014` 上以 `89d5d78` 为第一父、`22e424d` 为第二父 merge；唯一冲突为 CI 夹具文件，按 B 超集版解决（脚本本体双方逐字节相同）。
- 证据：本地门禁 1275 tests / 0 失败 / 0 错误 / 0 跳过（157 XML，21m08s）+ lint + assembleDebug + androidTest APK 构建；CI 38491200869 @ `23ddd5b` 三 job SUCCESS；合并后 main push run 38493343170。
- 未验证边界（如实登记，不得简写为"通过"）：真机端到端、真实服务器（WebDAV/Emby/Jellyfin 慢终报与认证）、真实旧库升级 = NOT_RUN；mpv 暂停帧 OFF 暗字面 = readability NOT_ACCEPTED；备份 C 独立签字与 `DEVICE UNVERIFIED` 不变（**合并 ≠ 设备验收通过**）。
- 下一步第一件事：核对 main push CI run 38493343170 结论；随后按 TASKS「2026-10-14 收敛队列」的遗留项推进，优先 T0002 回归移植与 PR #16 脱敏处置。

## 2026-09-09 Agent A 接回：本地备份集成，C REVIEW PENDING

- B 的三提交链 `7e314c6 → 337c626 → 307b8f2` 按原 SHA fast-forward 接回。A 在独立 worktree 核验完整 57 文件差异，新增 `68d502f` 归档 CI 验证身份及产物，`9a8c309` 修复线路数组顺序与 Room 持久化排序不一致导致的来源/凭据裁决错误。
- 本轮完整强制重跑：92 份 XML、772 tests、零失败/错误/跳过；22 个实际执行测试 task，mpv/WebDAV/metadata 三个 NO-SOURCE 单列；assembleDebug、lintDebug、androidTest APK 构建及 diff 检查通过。lint 为 0 error/fatal、61 条 warning 记录，差异说明见 [Agent A 集成记录](docs/reviews/pr18-agent-a-integration-2026-09-09.md)。
- 生产修复与新增四条回归属于 Agent C 必审范围。最终 PR head、实际 CI checkout、原始产物及模拟器验证绑定见 PR #18 正文与 A 交接包；不得使用下方 B 历史状态替代本轮验证。
- A 独立 API 36 模拟器完整验收为正式 SAF 1/1、八个新进程恢复 8/8、损坏日志阻断 1/1；九次 seed 死亡不计通过。首次 UI 被系统 Messages ANR 对话框遮挡的失败单独保留，验证首页前提后相同代码复跑通过。
- PR 保持 OPEN / Draft，**C REVIEW PENDING / DEVICE UNVERIFIED**。未合并、未封板；损坏日志人工处置、失效设备密钥、不可逆凭据清理和 orphan snapshot GC 仍保留边界，不扩展云备份。

> 2026-09-09 Agent B 补充：下列旧阶段段落保留为历史记录，当前入口与队列以本段及 [PR #18 独立复审记录](docs/reviews/pr18-agent-b-2026-09-09.md) 为准。不得按尾部历史 TODO 重做 1C—1F 或 Jellyfin 1G A/B/C。

## Phase 1I-A 本地备份还原：Agent B 历史交接记录（已由上方 A 接回状态补充）

- 本轮获取的 main：`8e516e40568e7d2eb309a1853f14a9c6c4ddc0b1`；PR #18 原审查 head：`8798b1381f033533ed2b50b144468b7049789c4e`，OPEN、未合并。
- Agent B 在独立 `codex/pr18-backup-review-fixes` 分支修复实际仍存在的校验、SAF、恢复身份/凭据、默认源、冻结计划、日志和完整回滚缺陷。不是接管 `feature/backup-restore`，不得自审自合并。
- 详细逐条评论处置、红灯复现、实际 XML、最终 SHA、模拟器和进程终止证据见复审记录；代码完成、独立审查、CI、设备与阶段封板分别报告。真机保持 `DEVICE UNVERIFIED`。
- 备份范围和恢复契约见 [本地备份说明](docs/backup/README.md) 与追加 ADR-041；不扩展 WebDAV 云备份。
- 后续顺序：Media3 选轨独立修复 → 1H SLOW-FINAL → EndpointTestService 取消边界 → PR #10 集成验收 → Jellyfin 真实实例/协议验收 → 全量文档历史核对。PR #16 继续作为证据归档，SLOW-FINAL 仍 OPEN；新核出的日志索引错误留独立文档修复。
## 2026-09-20 T0001 阻断项修复复核（完整验证 BLOCKED；不可标记验收完成）

- 本次受审提交：`bcc3d21547ace5e0819d743de2140c67b0058b15`，独立 repair worktree、detached HEAD。
- F01/F02：先对未改动生产代码运行两条确定性回归，分别在“响应未关闭”及“期望 200、实际 206”处失败，
  再改为回调内 `response.use` 消费并关闭后恢复无资源结果，Media 状态码仅在读体成功后提交。
- F03/F05：Media 等头与读体分别锁定具体 Call；读体有进入/退出/取消释放屏障，断言关闭及取消异常。
  watchdog 在执行被测代码前启动；失败路径统一取消、释放、等待终止并关闭执行器，保留清理错误。
- F04/F05：保留八条 fake 回归；真实服务测试覆盖改地址、取消后重试、HTTPS 切换与 `ViewModelStore.clear()`。
  当前 ViewModel 和新增测试源码已编译通过，**Robolectric 测试未运行**：所需 Android runtime JAR 读取被拒绝。
- 实际行为验证：直接 Kotlin 2.2.10 + JUnit 4.13.2 对当前网络源码运行 **17 tests / 0 failures**；
  移除 `Call.cancel()` 的负对照使 Media 等头、停滞读体测试失败且有限退出。直接 JUnit 不等于 Gradle 模块门禁。
- F06 **未完成**：两个模块单测、两个 lint 和 `:app:assembleDebug` 已以 `--no-daemon` 尝试，
  但在 Gradle 配置阶段因 `AccessDeniedException` 失败，目标任务未执行；无本次测试 XML、lint 报告或 APK。
- 本次证据见 [repair evidence](.repair-evidence/README.md)：包含源码 SHA-256、完整命令、退出码、红绿及负对照日志。
  控制目录历史记录不作为本次通过证据；控制状态库不在可写范围，未更新。
- 普通提交受阻：`git add` 无法创建 worktree 的 `index.lock`（Permission denied，exit 128）；
  当前仍为原受审 HEAD，修改保留在工作区，尚无修复提交。
- 设备、凭据、真实服务器均未操作；`probeUrl` 占位及原字段单位保持原有边界。

## T0001 初次实现记录（以下为历史记录，验证状态以上述修复复核为准）

- 基线：`8e516e40568e7d2eb309a1853f14a9c6c4ddc0b1`（`origin/main`）。分支 `loop/t0001-endpoint-cancellation`。
- 起因：`EndpointTestService` 在 `suspend` 函数里用阻塞 `Call.execute()`、未切换调度器、
  未与协程取消联动、`catch (Exception)` 吞取消、`body.bytes()` 无上限。
  编辑页「线路质量测试」是该路径的正式用户入口（地址变化 / HTTPS 切换会取消在途任务）。
- 修复：IO 调度器执行 + `Call.enqueue` 可取消桥接（响应头与响应体两个取消窗口分别绑定）
  + 统一响应释放 + 1 MiB 有界采样 + 取消经 `ensureActive()` 透传。
  未改 `ServerEditorViewModel`、`ServerEditorScreen`、`HttpClientFactory` 策略与数据库。
- 回归：`EndpointTestServiceCancellationTest`（7）、`EndpointTestServiceTest`（+4）、
  `ServerEditorViewModelTest`（+2，真实服务 + 本机 MockWebServer，断言取消穿透到底层 Call）。
- 边界：`probeUrl` 仍为占位，真实媒体测速未实现；**未做设备验证**；
  本任务不触碰 2A / 2B / PR #10 / PR #18。
- 历史材料位置：闭环控制目录 `D:/deepseek_test/mh-loop` 的状态库与 `evidence/T0001/`；不能据此推定本次最终源码已通过门禁。


> 最后更新：2026-08-30（Phase 1H Emby PROGRESS closeout code+tests complete，feature/1h-emby-progress PR/CI 待走；Phase 1G 已 merge 入 main @ `1d105a1`）

## Phase 1H Emby PROGRESS closeout（进行中——code+tests complete，PR/CI 待 + DEVICE VERIFICATION PENDING）
- **缺口**：消费侧（PlayerViewModel → ProgressSyncCoordinator → MediaProgressProvider）
  自 1G-C 起已 live，但 Emby `PROGRESS` capability 缺失 = Emby 播放进度只落本地快照，
  服务端"正在播放/续播位置"闭环断裂。定性 **P1-high / Emby parity release-blocker**
  （无 crash/凭据泄漏/本地数据破坏证据）。
- **协议证据（ADR-040 落盘）**：三端点 `POST /Sessions/Playing[/Progress|/Stopped]`
  同源确认（Jellyfin openapi `required: []` + fork 血统 `Emby.Server.Implementations/
  Session/SessionManager.cs`；官方 Kodi Emby 插件对现役 Emby 4.x 同 body 投递；
  ms×10_000 ticks）。关键裁定：**PositionTicks 恒发（含 0）**——Stopped 缺省 →
  服务端按"播放完成"处理（误标已看 = 服务端 userdata 损坏），有意偏离 Jellyfin
  `takeIf{>0}` 约定。
- **实现**：EmbyProgressProvider 独立实现（不 import Jellyfin provider），会话状态机
  镜像 1G-C 封板纪律（首报 Playing+Progress / 切换补发上一条目 Stopped /
  reportFinalProgress → Stopped 恰一次并关会话），Mutex 原子串行；
  共享层（PlayerViewModel/ProgressSyncCoordinator/CapabilityProviders）**零改动**；
  错误语义走 EmbyProviderSupport.mapError（401→AuthExpired 不清会话；
  final Stopped best-effort；cancellation 穿透）。字段纪律：只发
  ItemId/PositionTicks/IsPaused/PlayMethod，禁伪造 PlaySessionId/CanSeek 等。
- **测试**：EmbyProgressProviderTest 26（wire 全量断言 / 位置语义含显式 0 / 负值 /
  溢出钳制 / 生命周期 / **CompletableDeferred barrier 真并发**——在途 Progress
  卡住后 final 仍最后、反向亦然 / 失败不毒化 / 401 不清会话 / final 失败不阻塞退出 /
  跨服 token 隔离 / 日志零凭据）+ factory composition audit；stability 3/3；
  全仓库 378 debug unit tests + assembleDebug + :provider:emby:lintDebug + diff --check 全绿。
- **旧 WIP 处置**：1B-3.3 `feature/emby-progress-reporting` @ e0aa267 仅作设计参考，
  未复用（早于 1G finality contract，DTO 含固定 CanSeek/IsMuted 假值）。
- **待办**：PR（feature/1h-emby-progress → main，base=`1d105a1`）+ exact-head CI
  （本地 PASS 不替代）→ Agent B 独立 review → 真实 Emby server device smoke
  （userdata 续播闭环 + "无前导 Playing 的 Stopped"接受性）——
  **DEVICE VERIFICATION PENDING ≠ SEALED**。

## Phase 1H repair（进行中——P1 wire 缺陷修复：PlaybackSessionId End-to-End Propagation + Emby Wire Fix）
- **真机 smoke 发现 P1 缺陷（main @ `9be3d28` 实测）**：真实 Emby 4.x 对三进度端点
  body 缺 `PlaySessionId` 一律 400 `Value cannot be null. (Parameter 'key')`
  （.NET 会话字典 null key；两台独立服务器复现）→ 客户端 Playing 每 10s 重发全 400、
  Progress/Stopped 从未发出、服务端零写入（本地快照正常）。状态机行为与封板实现
  一致——缺陷在 wire 契约不在状态机。证据链与 curl 对照矩阵（含 C9 干净单会话
  `UserData.PlaybackPositionTicks` 精确回写）见 **ADR-040 correction（append-only）**。
- **修复裁定（用户）**：共享层打通 session-ID 传递链 + Emby production wire 修复；
  **Jellyfin production 零改动**（1G freeze 不破）。数据链：
  `PlaybackInfo.PlaySessionId → PlaybackSource.sessionId（新增，provider-neutral，
  仅内存/不落库/非凭据）→ PlaybackSession.source.sessionId → Media3/mpv 全部
  PlaybackProgress 构造点 → PlaybackProgress.sessionId（既有字段）→
  EmbyProgressProvider → 三 DTO PlaySessionId`。不新增第二 session 字段到
  PlaybackProgress；ProgressSyncCoordinator / PlayerViewModel finality 状态机
  **不动**（非根因）。
- **EmbyProgressProvider 会话语义升级**：active 身份 = `(itemId, sessionId)` 二元组；
  关旧会话只用旧会话自己的 PlaySessionId（同条目换 PSID 亦按会话替换处理）；
  `progress.sessionId` 缺失/空白 → fail-closed（ProviderException.Parse，0 HTTP，
  无随机/ItemId/DeviceId fallback）。生产只用 PlaybackInfo 真值（C5"任意非空值
  204"不作为生产方案）。
- **Jellyfin boundary（本 slice 登记，不改代码）**：
  `PlaySessionId propagation: PROTOCOL RISK CONFIRMED / DEVICE FAILURE NOT YET
  PROVEN / NO PRODUCTION CHANGE IN THIS SLICE`——JellyfinPlaybackProvider 当前
  丢弃 PlaybackInfoResponse.PlaySessionId、三 progress DTO 不带它（同源 schema
  高风险）；等 Jellyfin server 恢复后由 device smoke 决定是否开
  `fix/1g-jellyfin-play-session-id`。
- **回归**：EmbyProgressProviderTest 26→32（原 29 含 round-1/2 全语义保留 +
  同条目换 PSID 会话替换 + missing/blank sessionId fail-closed 0 HTTP +
  PSID 全链断言）；EmbyPlaybackProviderTest 补 `PlaybackSource.sessionId ==
  PlaybackInfo 真值`；新增 Media3 引擎传播测试（Robolectric：周期/currentProgress/
  stop 三路径携带 source.sessionId；null 原样传播零行为变化）。mpv 同款四构造点
  逐一注入（JVM 不可实例化 native 引擎——真机 device smoke 以 mpv 为主引擎实弹覆盖）。
- **日志 follow-up（登记不并入）**：LogcatLogger 把整条消息再过一次 Redactor
  （双重脱敏）会截断 header map 打印——诊断时的临时 base64 绕过已随诊断构建废弃，
  独立 issue 处理。

## Phase 1G Jellyfin Provider Foundation & Parity（A/B/C 全 ACCEPTED，已随 PR #11/#12 merge @ `1d105a1`；device smoke 待做）
- **ADR-039 已冻结**（DECISIONS.md）：现代 Authorization contract / generic image auth
  （auth-scope 归属 fail-closed）/ provider-specific session store / IDENTITY_LOOKUP
  协议缺口 DEFER（capability 保持 null）/ one-way Detail source guard / 旧 Emby
  progress WIP out-of-scope / encodeDefaults 教训。core parity ≠ Emby 字段 1:1。
- **slice 链（全 ACCEPTED，线性 @ baseline 45a467b）**：
  A auth+shared foundation @ `37f01a3`（review round2 后）→
  B catalog+search @ `dd2288d`（review round2 后）→
  C playback+progress+identity gate @ `9329bf3`（review round2 后）。
- **runtime capability（audit 测试锁定）**：AUTH+LIBRARY+DETAIL+SEARCH+PLAYBACK+PROGRESS；
  QUERY/IDENTITY_LOOKUP 缺席（null）。
- **集成注意（device smoke 新增验证点）**：Jellyfin 10.9.x 服务端自述 direct-stream
  http streaming 有缺陷且非 force 时关内部 EnableDirectStream——真机必须验证真实
  PlaybackInfo 响应，不能只信手写 SupportsDirectStream fixture。
- **Integration 状态**：PR #11 OPEN（integration/1g-jellyfin → main，base=`45a467b`，
  GitHub ahead_by=10 commits 线性）；exact-head CI = 待本轮 docs/KDoc patch 后的新 run
  （前一 run `33295225612` @ `6511bd0` success，但该 head 缺 KDoc 修正，不给新 SHA 背书）。
- **待办**：新 exact-head CI 绿 → PR #11 merge → device smoke（16 场景链，
  需真实 Jellyfin server；无 server = device verification BLOCKED ≠ SEALED）。
  非阻塞遗留：in-flight cancellation robustness test（barrier/deferred 构造）；
  PlayerViewModel onCleared 兜底无 flushFinal（既有生命周期设计，非 1G 引入）。

## Phase 1F Canonical Detail / Source Selection（2026-08-29）✅ SEALED / PASS
- **ADR-038 已冻结**（DECISIONS.md）：方案 A = detail-time canonical source resolution；
  supersede ADR-037 的"聚合只发生在搜索层"阶段性 scope 限制（identity 规则全部不变）。
- **核心语义**：CanonicalIdentityGraph（core/model）= connected-component 唯一实现
  （SearchAggregator 与 CanonicalSourceResolver 共享，禁止第二套 union-find）；
  resolver = 有界传递闭包（frontier 扩张，查询含当前服务器自身），
  硬边界 concurrency≤4 / per-server timeout 8s / maxRounds 4 / maxKeys 32 / maxOccurrences 64 → truncated；
  sourceState 独立于 DetailUiState（主内容绝不等待解析）；
  来源语义单位 = occurrence（同服副本"·副本N"，禁用 MediaVersion 语义）；
  切换 = route replacement（Back 不回 Detail A）；occurrences 不进 nav args。
- **Provider**：MediaIdentityLookupProvider.findByCanonicalKeys + ProviderCapability.IDENTITY_LOOKUP
  （ADR-022 nullable 组合）；Emby `AnyProviderIdEquals=tmdb.123,imdb.tt…`（非 SearchTerm），
  IncludeItemTypes 锁 MediaType，SEARCH_FIELDS 共用（LIBRARY_FIELDS 不动）。
- **Slice 链**：dev feature/1f-canonical-detail a11222f(A1) → 8d4f052(B1) → a360eb2(C1) →
  770de17(C2) → c76f38e(docs)；integration/1f-canonical-detail cherry-pick 911b835 → d572044 →
  71d4a98 → 9281dab → 592182b（**PR #8**，base=d128d09），exact-head CI run 33262600151 @
  592182b success。
- **独立 review 裁定（PATCH REQUIRED → 本 commit 修复）**：
  P2-1 lookup `PagedResult.hasMore` 被丢弃→任一 server hasMore=true 即标 truncated
  （v1 仍不续拉分页，但绝不把 partial 当 complete；后续页可能含 alias bridge）；
  P2-2 truncation 提示与 selector gate（distinct serverId ≥ 2）解耦——未发现第二 server
  时（最可能漏源的场景）也必须提示（`truncationMessage` 纯函数）；
  hardening：Emby lookup 对无 IncludeItemTypes wire 值的类型（SEASON/VIDEO 等）
  requireNotNull 拒绝，不隐式放宽为全类型 AnyProviderIdEquals 查询。
  对应回归：CanonicalSourceResolverTest 13（hasMore→truncated）/
  SourceSelectorModelTest（单 server truncated 也提示）/ EmbyIdentityLookupProviderTest（SEASON 拒绝 0 请求）。
- **真机 smoke（2026-08-30 PASS）**：Xiaomi 14U @123e243f，APK @ 267c122
  SHA256 9774684c…dc38b3（device pull == local build 三向一致）。
  8 场景：1-6 全 PASS（含 route replacement Back 核心验收、播放 header 显示目标 server）；
  7 单源无 selector = NOT_AVAILABLE（三样本 shogun/severance/zootopia 全真实跨源；
  Episode Idle 路径真机确认 + 单测覆盖）；8 = NOT_AVAILABLE/automated PASS。
  隐私：SearchTerm=**** 脱敏 ×36，原始词仅 adbd 命令日志，AnyProviderIdEquals 零命中。
  附加观察：予初同 canonical 双副本（occurrence 语义真实验证）；入口相关可达性
  （墨云阁入口仅见予初单条目）；幕府将军搜索 Single 但 resolver 补全跨源（增量价值实证）。
- **封板（2026-08-29 裁定 APPROVED TO MERGE）**：PR #8 merged，普通 merge 生成 merge
  commit **`a7df978`** = 1F 的 authoritative baseline（main 前移到 merge commit 本身，
  非 PR branch 上的 267c122/68ac981——SHA 表述已校正）。下一阶段 =
  **Phase 1G Jellyfin Provider Foundation & Parity**（从本 closeout PR #9 合并后的
  authoritative main baseline 切分支；contract 待冻结：
  A connection/auth → B library/detail → C search+identity lookup（1G-E 为架构验收点：
  Emby↔Jellyfin 跨 Provider canonical source 零特殊分支）→ D playback/progress/smoke）。

## Phase CI-H1（前次）：CI/Test Hardening
- **测试治理规则（对所有后续 Agent 生效）**：
  - **coroutine-test**：被测对象拥有周期性 coroutine（polling/heartbeat/periodic delay）时，
    测试禁止无界 `advanceUntilIdle()`（会永久自旋拖死测试）——改用 `runCurrent()`、
    `advanceTimeBy(x)` 与显式 job shutdown/cancel。一次性异步到稳定态的 VM 测试
    仍可 `advanceUntilIdle()`。已体现在 LibraryFilterViewModelTest（1D）。
  - **race/stale fake 必须 non-cooperative**：吞 CancellationException 后照常返回旧数据，
    才能真实走完 generation guard 丢弃路径（delay 版取消即消失，是假覆盖）。
    已体现在 LibraryFilterViewModelTest（1D）。
- **CI workflow（android-ci.yml）**：actions 升级 checkout@v5 / setup-java@v5 /
  setup-gradle@v5 / setup-android@v4（全部 Node-24 运行时，消除 deprecation 警告）；
  **Unit tests 与 Lint step 各自 timeout-minutes: 15**（测试挂死不再吃满 40 分钟 job
  timeout）；Lint 条件用 !cancelled()（即 ${{ !cancelled() }}）——测试 FAIL/TIMEOUT 仍执行、
  workflow 被 concurrency 取消时不执行（不用 always()，它与 cancel-in-progress
  语义冲突：被 supersede 的旧 run 会照样进 Lint）；job 名保持 `build`——main
  branch protection 按 context "build" 校验，拆分 jobs 前必须先同步修改 protection rule。
- **setup-gradle 刻意停在 v5（评审裁定）**：v6 默认 cache-provider 切换为
  proprietary 的 enhanced caching（非纯 OSS）——Node-24 迁移只需 v5；
  未来显式接受 enhanced caching/Terms 再单独升级，不夹带在 runtime hardening 里。
- **CI 状态口径（Agent 报告纪律）**：commit created / local gate PASS /
  remote CI cancelled / exact-head CI PASS 四态严格区分；被 concurrency 自动取消的
  SHA 不算 CI 验证过，禁止倒推。
## Phase 1E Canonical Media Identity（本次）：跨源身份 + 搜索聚合卡
- **身份模型（ADR-037）**：ExternalIds（tmdb/imdb/tvdb，multi-alias 无优先级）→
  CanonicalKey(type, provider, value) 候选集合 → 集合交集判定聚合；
  MediaType 内嵌键内；title/year 永不参与；无 ID = 单例不聚合。
- **Episode**：v1 只用自身 ProviderIds；series+S/E 复合键 DEFER（数据链不支持）。
- **聚合层**：SearchAggregator（feature/search 纯投影，union-find 分桶）；
  GlobalSearchEngine/State 零改动；MultiSource 卡 = canonical 匹配 + distinct serverId ≥ 2。
- **Emby**：EmbyItemFields/双 DTO 增 ProviderIds；mapper 归一化（key 小写、冲突丢弃）；
  SEARCH_FIELDS += ProviderIds（LIBRARY_FIELDS 不动——聚合只在搜索层）。
- **UI**：搜索结果 = Single（现有行）/ MultiSource（聚合卡：首 occurrence 元数据 +
  'N 个来源'，点击展开成员行，成员行走现有 Detail 导航）。
- **状态**：code complete / tests complete / **device verification PASS / SEALED**。
- **真机验收（2026-08-29）**：
  ```
  Device smoke code SHA: 9fccb91b8a4f1c12d14fa6ac73bf0dfcdf41cd70
  APK SHA256: 0d0971ad4697278a8611e17bc1bcf6b3a1e1f98e68f0b695fb4672e06558a26e
  Device: Xiaomi 14 Ultra / Android 16
  Result: PASS
  ```
  Series cross-source aggregation: PASS — Fargo 2014 Series → 2 个来源聚合卡，
  展开予初/墨云阁成员行 serverName 正确，点成员 → Series Detail → 返回搜索页完整。
  Movie cross-source aggregation: NOT_AVAILABLE — tested server items did not share
  canonical ProviderIds; correctly remained separate。
  Episode cross-source: NOT_AVAILABLE — 予初/墨云阁均未在 Episode 响应中返回 ProviderIds。
  title/year 不参与（负向实证）：同名/同年 Movie 条目在 canonical IDs 不匹配时仍保持独立。
- **待真机验证（冻结）**：予初/墨云阁搜索同一部有 TMDb+IMDb 的作品 → 聚合卡
  '2 个来源' → 展开 → 点成员走 Series Detail；电影 TMDb=123 vs 剧集 TMDb=123 不聚合；
  Episode 自身 ProviderIds 聚合；同 server 重复条目不算多来源。
- **下一步**：Integration PR 独立审查 → 真机 smoke → 封板。

## Phase 1D Library Filtering（前次）：筛选器 + Query Pipeline 扩展
- **域模型**：MediaFilter（tri-state aggregate：mediaType/year/played/favorite，全 null=默认）+
  MediaFilterField；MediaListQuery 增加 filter——筛选与排序同一查询管道下沉服务器，分页前执行。
- **capability**：MediaSortCapabilities 演进为 MediaQueryCapabilities(sortFields, filterFields)
  （方案 a，一次性迁移，无 typealias 双术语）；MediaQueryLibraryProvider.sortCapabilities → capabilities。
- **Emby wire**：IncludeItemTypes（Movie/Series/Episode 单值）/ Years（单年等值）/
  IsPlayed=true|false（Boolean 1:1，不用 Filters=IsPlayed|IsUnplayed）/ IsFavorite=true|false（完整三态）；
  默认 filter = 四参数全不传；**不加 Recursive**（筛选只作用于当前容器直接子级，不改浏览导航契约）。
- **核心语义（冻结规格 B 修订）**：Filter 是 container-scoped 状态，不跨容器继承（与 Sort 刻意不同）——
  NavigationFrame(folder, filter) 导航栈：openFolder push+重置子级、goToParent pop+恢复父级。
  VM 层 filter 快照与 race guard 同 1C 模式。
- **UI**：TopAppBar 筛选入口（active=primary tint+『筛选（已启用）』）；筛选 Sheet 四分区即时生效；
  年份数字输入带草稿语义（空串=清除、恰好四位=提交、中间态不发请求）；『清除全部』。
- **评审 hardening**：yearDraftToFilter no-crash（"0000" 等 year<=0 草稿 no-op，domain invariant 不放宽）+ race 测试升级 non-cooperative（吞取消仍返回旧数据，guard 丢弃路径真实锁定）。
- **状态**：code complete / tests complete / **device verification PASS / SEALED**。
- **真机验收（2026-08-29）**：
  ```
  Device smoke code SHA: b9b6f72a991379524f7bbe6ea8297534ac7152f1
  APK SHA256: 4d784d9c15dab7d02564bd57ed0c711732b021fb16270f6ee805385939e5b6ee
  Device: Xiaomi 14 Ultra / Android 16
  Result: PASS
  ```
  冻结链：类型=剧集→Fargo→季列表正常→返回筛选保持（container-scoped 实证）；
  Year=2014→冰血暴+血族；Played 双向互补（已看=英版同志亦凡人 1 部）；
  Favorite=true→空目录优雅占位/false→全量；Year+公众评分降序（冰血暴前）；
  Year+随机快照滚动终止；active indicator；清除全部。
  年份草稿 "0000"：field 接受草稿文本 / 应用存活 / 零 Years=0000 请求 / 未提交任何有效年份筛选。
- **UX backlog（不阻塞）**：选排序/筛选后 Sheet 在 Loading 期消失、Content 回来后重现（闪烁）；
  筛选状态为 per-Route VM，离开 library 重进重置（导航栈内往返保留）。
- **已真机验证（冻结规格 smoke 全 PASS）**：TV library 类型=剧集 → Fargo → 季列表正常 → 返回后类型=剧集保持；
  Year=2014 / Played/Unplayed / Favorite 双向 / Year+Rating sort / Filter+Random 快照 /
  Filter 后 loadMore 同 query / active indicator / 清除全部。
- **下一步**：Phase 1D 已封板。下一阶段从新 main（89171cf）单独开分支：
  先 feature/ci-test-hardening（CI/Test Hygiene backlog），再同片多源聚合卡（externalIds，独立阶段）。

## Phase 1C Unified Discovery（本次）：1C-1 聚合搜索 + 1C-2 服务端排序
- **Query Pipeline（ADR-036）**：MediaListQuery/MediaSort/MediaQueryCapabilities 独立于 PageRequest；
  MediaQueryLibraryProvider.getItems(libraryId, query) 把排序下沉服务器（分页前执行）；
  Provider 用 capabilities（1D 起 sortFields+filterFields）自述能力，UI 能力过滤渲染，
  无能力回退旧接口并隐藏入口。（MediaSortCapabilities 已于 Phase 1D 迁移移除，勿再引用）
- **Emby 搜索/排序**：EmbySearchProvider（SearchTerm+Recursive，Token 只走 Header）；
  EmbyLibraryProvider 同实例承载 LIBRARY+QUERY，SortBy/SortOrder 全字段映射，
  RANDOM 单页快照（totalCount 再大也终止）；Fields 扩 6 个发现字段并映射进 MediaItem。
- **聚合搜索**：GlobalSearchEngine（并发 4/单服 8s/partial success/hits 稳定序/取消传播）+
  GlobalSearchViewModel（debounce 350ms+flatMapLatest）+ SearchScreen + 首页入口；
  命中统一进 DetailRoute —— **Series Detail（季 chips+EpisodeRow）首次获得 UI 入口**，
  Library 的 SERIES 下钻保持原行为（两条 UX 并存，见 ADR-036）。
- **展示语义**：用户主动排序后 Provider 顺序权威（UI 不再目录优先重排）；SERVER_DEFAULT 保留旧策略。
- **评审加固**：LocalProvider nextOffset 累计推进（修死循环）；Redactor 脱敏 SearchTerm
  （含 percent-encoded）；TokenStoreTest 夹具合成化（secret-lint）。
- **状态**：code complete / tests complete / **device verification PASS / SEALED**。
- **真机验收（2026-08-29）**：
  ```
  Device smoke code SHA: aaca301bf30378c0d47c846c728f0a43f9421f93
  Device: Xiaomi 14 Ultra / Android 16
  Result: PASS
  ```
  1C-1 聚合搜索 / 1C-2 服务端排序 / 1B-3.1 Series Detail（借 Search 入口）全部 PASS；
  排序菜单精确 9 项（OfficialRating/Bitrate/Size capability hidden pending per-server
  protocol evidence）；RANDOM 快照终止；logcat 14371 行搜索词零泄露（SearchTerm=****）。
- **NOT_AVAILABLE（不阻塞，自动化覆盖）**：>200 项容器「排序+续页」（墙 67 项单页；
  JVM loadMore 回归覆盖）；Local 源设备未配置（LocalProviderPaginationTest 600/401/边界回归覆盖）。
- **待真机验证**：排序菜单应只见九个已证实字段（OfficialRating/Bitrate/Size 已隐藏，
  恢复需 per-server probe）；DateAdded/Title/CommunityRating/CriticRating/Year/Premiere/Runtime/Random
  实测排序正确（RANDOM 快照）；搜索冰血暴双源 → Series Detail；单服超时保留他源结果；
  日志无搜索词；Local 600 项分页走完。
- **下一步**：merge PR #2（integration/1c-unified-discovery → main）→ Phase 1C 结束，下一阶段单独开 feature branch。
## Universal Playback U1-U3（本次）：双内核 + AUTO 引擎选择 + 播放器手势
- **双内核**：PlaybackEnginePort 契约下 Media3（1.11.0）与 mpv（pinned prebuilt libmpv）并存；
  mpv HTTP 流走 MpvHttpBridge（core:network，IPv4 loopback），ADR-030 凭据红线覆盖。
  架构与决策链见 ADR-034；手势层与 SeekMode 语义见 ADR-035。
- **AUTO 选择**：UserPreferences.playbackEngineMode 默认 AUTO；PlaybackEngineSelector 按
  container|videoCodec|audioCodec 签名决策（显式 > EnginePreferenceHistory 失败指纹 >
  DTS/TrueHD > Media3）；SwitchablePlaybackEngine 在 decoder/source 错误或静音时
  保存位置切 mpv 同位置重播，网络错误不降级。
- **手势层**：PlayerGestureLayer（Compose 自定义识别器）+ PlayerGestureController（纯状态机）；
  scrub（灵敏度 clamp(时长×10%, 60s, 10min)，松手 COMMIT）、双击矩阵（快退/快进默认关，
  未启用侧回退播放/暂停）、双击左侧按住连续快退（333ms tick PREVIEW seek）、长按倍速
  （入口 2.0×，0.1-5.0× 阶梯，松开恢复永久倍速）。SeekMode.PREVIEW 不发 Seeked，
  不触发远端进度 flush。
- **测试经验（重要）**：kotlinx-coroutines-test 中 backgroundScope 协程不被
  advanceUntilIdle() 驱动，需 runCurrent() / advanceTimeBy()+runCurrent()——
  SwitchablePlaybackEngineTest 错误路径用例已据此修正。
- **提交**：cf9b9d2（U3-A）、6eb01ac（U3-B）、bbfcfaf（docs），均已推送；U3 已封板 @12447fb（含 U3-C 竖向手势 + U3-C.1 实时apply）；下一阶段 U4-A 起播埋点
  testDebugUnitTest / assembleDebug / lintDebug 本地全绿。
- **已知缺口（留在矩阵，非回归）**：Blu-ray .iso resolve skip；MPEG-TS 原始流。
- **下一步**：双内核真机 smoke（Media3 fast-path + DTS-HD 片源各测手势一致性）→
  用户推送 → exact-head CI。
## Phase 1B-2.1（前次）：Direct Stream 协议边界 FINAL HARDENING
- PlaybackInfo 改官方 POST contract：POST /Items/{itemId}/PlaybackInfo；协商参数进 JSON body
  （EmbyPlaybackInfoRequestDto + EmbyDeviceProfileDto），UserId 同时走 query 与 typed body；
  Token 不进 URL 不进 body（只走 X-Emby-Token 请求头）；requestJson encodeDefaults=true/explicitNulls=false。
- DeviceProfile 保持最小官方形状：SupportedMediaTypes=Video + DirectPlayProfiles[{Type=Video}]；
  EnableDirectPlay/EnableDirectStream/EnableTranscoding 只存在于 PlaybackInfoRequest 顶层。
- 严格校验（响应损坏 ≠ 需要转码）：MediaSources 空 / MediaSourceId 缺 / PlaySessionId 缺 → Parse；
  仅"源非空但全不支持 DirectStream"才 NotYetImplemented("需要转码")。
- directStreamUrl 参数非 nullable 必填，始终输出 MediaSourceId/PlaySessionId/static=true；禁止残缺 URL。
- RequiredHttpHeaders 并入播放请求头；先按 Header 名大小写不敏感语义剔除冲突源级键，
  再写入权威 X-Emby-Token/X-Emby-Authorization，避免重复鉴权头。
- 只视频型门禁：MOVIE/EPISODE/VIDEO 才进播放协议（DIRECT_STREAM_TYPES）；AUDIO（0 HTTP）、
  LIVE_TV/OTHER 明确拒绝，绝不构造 /Videos/... 音频地址。
- mapHdrType 3 参（videoRange/extendedVideoType/extendedVideoSubType）识别 Dolby Vision，
  覆盖 ExtendedVideoSubType=DoviProfile81 等枚举值。
- 可测性改造：新增 PlaybackEnginePort / PlaybackEngineCreator（fun interface）；
  PlayerViewModel 依赖 ServerStore/ProgressStore/PlaybackEngineCreator；
  ProgressStore 补 getResume/save（ProgressRepository 实现补 override）；
  AppModule @Provides 返回 PlaybackEngineCreator；feature:player 补测试依赖。
- 测试：EmbyPlaybackProviderTest 19 用例 + PlayerViewModelTest 3 用例（A/B/C）；
  HomeViewModelTest FakeProgressStore 补 2 方法；当前树共 133 个 `@Test`。
- **验证状态**：随本提交 push 后等 GitHub Actions（本机 aarch64 无 Android SDK/qemu，无法本地构建）；
  结果 run id 以交付报告记录，**不做 docs-only 二次提交**（避免 code→CI→docs→CI 循环）。
- 下一刀：Phase 1B-3（候选：搜索 / 播放进度上报 / 真机 smoke Direct Stream）。
## Phase 1B-2（前次）：Emby Item Detail + 无转码 Direct Stream
- 详情竖切已实现：getItemDetail（GET /Users/{userId}/Items/{itemId}）→ MediaDetail
  （versions/streams/audioTracks/subtitles/chapters/hdr 类型映射）。
- 播放竖切已实现：resolvePlayback → getPlaybackInfo → MediaSourceSelector → directStreamUrl。
- **无转码红线**：PlaybackInfo 固定 EnableDirectPlay=false/EnableDirectStream=true/EnableTranscoding=false；
  Selector 只接受 SupportsDirectStream==true 的源；否则 NotYetImplemented("需要转码")。
- **Token 红线**：Token 永不进 URL——directStreamUrl 参数只有 static/MediaSourceId/PlaySessionId，
  Token 走 source.headers（X-Emby-Token + X-Emby-Authorization 含 UserId）。
- EmbyProviderFactory 现暴露 AUTH+LIBRARY+DETAIL+PLAYBACK（runtimeCapabilities，ADR-022/026）。
- 新增测试 18 条（Mapper 2/Selector 2/DetailProvider 6/PlaybackProvider 8）+ FactoryTest 断言更新，
  全项目预计 114 用例。
- 新增文件：EmbyDetailDtos / EmbyDetailMapper / EmbyDetailProvider / EmbyPlaybackProvider / MediaSourceSelector；
  改造：EmbyApiClient / EmbyLibraryDtos（EmbyItemFields 统一映射）/ EmbyMediaItemMapper / EmbyLibraryProvider。
- **尚未实现**（Phase 1B-3+）：转码（禁入红线，短期不做）、搜索、字幕、进度上报、
  播放器 URL 过期自动重解析、外挂字幕。
- **验证状态**：CI 已通过（run#31630416127，2026-08-13：assembleDebug/testDebugUnitTest/lintDebug 全绿）。
  本机 aarch64 无 Android SDK/qemu，无法本地构建，构建验证由 GitHub Actions 完成。
- 下一刀：Phase 1B-3（候选：搜索 / 播放进度上报 / 真机 smoke Direct Stream）。
## 排头 Phase 1B-1（2026-08-12）
- 真实浏览竖切已实现：Views → Items(ParentId) → Series → Season → Folder。
- EmbyLibraryProvider + Mapper + DTO；MediaType.isContainer=FOLDER/SERIES/SEASON；
  LibraryViewModel root→getLibraries；LibraryScreen 顶层 Views + MediaLibrary 导航。
- EmbyProviderFactory 现暴露 AUTH + LIBRARY（runtimeCapabilities）。
- **尚未实现**（Phase 1B-2+）：PlaybackInfo、DirectPlay、Transcode、详情、搜索、字幕、进度上报。
- 真机 smoke：登录→点 Emby→见 Views→点电影库→见电影→点剧集库→见 Series→Series→Season。
  点 Movie/Episode 暂提示"播放能力尚未接入"（LibraryScreen onOpenItem 会导航 player，但 player 会解析失败）。
- 下一刀：Phase 1B-2 Item Detail + Direct Play PlaybackSource。

## 排头 FINAL PATCH 4.1（2026-08-12）

- 纯测试修正：HomeViewModelTest B/C/D 改为真实制造前置状态（SessionExpired/SignedOut/已有 auth state），
  不再"测试名比覆盖范围更强"。生产代码未改动。
- **Phase 1A 生产实现封板**；PR #1 关闭（superseded by main），不再 merge。
- logout 仍用 servers.first()（P2，留 Phase 1B 顺手统一，非 blocker）。
- 待办：确认 latest main（下个提交）CI success 后进入 Phase 1B。

## 排头 FINAL PATCH 4 摘要（2026-08-12）

- P1 修复：forceRestore 改 `serverRepository.getServer(serverId)`（读 DB 最新，非 servers.first() 缓存），
  复用 restore(server)（消除重复恢复 + 非认证不写 Restoring）。
- 可测性：ServerStore/ProgressStore 接口 + AppModule @Binds；HomeViewModelTest 4 例。
- 全项目 87 用例；assembleDebug/test/lint 通过。
- **待办**：确认 latest main（下个提交）GitHub Actions success 后 Phase 1A 封板；进入 Phase 1B。

## 排头 FINAL PATCH 3 摘要（2026-08-12）

- P1 修复：re-login 成功后 Home 登录状态立即刷新（HomeViewModel.forceRestore + Navigation result
  `auth_changed_server_id`，AddServer onDone 设置 result，Home 观察并 forceRestore）。
- P2 修复：非认证 Provider（Local/WebDAV 无 auth）不再进入 authStates，不显示 未登录/Restoring/Logout。
- needsRelogin 单一源：AuthNavigationPolicy（feature:home，HomeViewModel 实际调用）+ AuthNavigationPolicyTest；
  清理 ExistingServerEditPolicy 的重复 needsRelogin/isProviderLocked/unused MediaItem import。
- 全项目 83 用例；assembleDebug/test/lint 通过。
- **待办**：确认 latest main（下个提交）GitHub Actions 真正 success 后 Phase 1A 封板，进入 Phase 1B。

## 排头 FINAL PATCH 2 摘要（2026-08-12）

- 修复 existing-server re-login 最后一组确定 bug：
  - descriptor 按 serverType 匹配（`ExistingServerEditPolicy.descriptorFor`，不再 "EMBY"≠"emby"）
  - re-login Provider 锁定（existingServer 时 selectProvider 拒绝切换）
  - needsRelogin 精确（仅 SignedOut/SESSION_EXPIRED/SERVER_MISMATCH；FORBIDDEN/网络/5xx 保留）
  - buildDraft 完整保留元数据（id/type/isDefault/sortOrder/createdAt/lastConnectedAt/lastError）
  - EmbyAuthProvider 注释 /Users/Me → /Users/{userId}
- 新增 `feature/server` 测试：`ExistingServerEditPolicyTest` 8 例；全项目 82 用例。
- **待办**：等在 GitHub 确认 latest main（下一提交）Actions 真正 success；不进入 Phase 1B。

## 0. 最终架构主线（main 为唯一主线）

- **以 main 为唯一架构主线**（ADR-029，用户确认）。PR #1 不 merge（superseded by ADR-029/main）。
- 认证架构：main 版本（TokenStore + EmbySessionStore + restoreSession: AuthSessionState）。
- **Phase 1A FINAL PATCH（本提交）**：
  1. Emby 会话验证改用 `GET /emby/Users/{userId}`（去未文档化 /Users/Me）；
     getCurrentUser(token,userId) / logout(token,userId)；X-Emby-Authorization 带 UserId。
  2. Existing Server Re-login：卡片点击 失效/未登录/身份变更（认证 Provider）→
     `server/add?reauthorizeId={serverId}`，复用 same localServerId + updateServer（不重复）。
  3. isPaused → `!player.playWhenReady`（buffering 不误报 paused）。
- 防串服 + 失效策略：remoteServerId 校验不发错 Token；仅 401 清会话；403/malformed/网络保留。
- **后续新功能一律 base 在 main**；SAF 完整落地留待 Phase 0.6（当前 LocalProvider 为 File 型）。

## 0. Phase 1A finalization（最新）

- 会话恢复已接入 App：Home 启动自动 restoreSession（通用 MediaAuthProvider 契约），
  ServerCard 显示登录态 + 退出入口；密码框遮罩。
- 防串服：恢复/登出前无 Token 校验 remoteServerId（SERVER_MISMATCH 不发 Token）。
- 失效策略：仅 401 清会话；403/malformed/5xx/网络保留。
- 官方协议：/emby API root（EmbyEndpointResolver）+ X-Emby-Authorization `Emby UserId=...` schema。
- **待真机验收**：杀 App → 恢复 → 撤销 Token → 失效 → 重新登录 → Logout（步骤见交付报告）。

## 1. 当前项目状态

- **Phase 0（骨架）+ 0.5（加固）+ 0.5.1（边界）+ 1A（Emby 认证）已完成**：`assembleDebug`、
  `testDebugUnitTest`（66 用例）、`lintDebug` 全部通过；CI（GitHub Actions）已就绪。
- 能力语义（ADR-022/026）：Handle 只暴露已实现能力——**Emby 当前仅 AUTH**（runtimeCapabilities={AUTH}）；
  Local 有 BROWSE/DETAIL/PLAYBACK；Jellyfin/WebDAV 为空。
- **Emby 认证闭环已实现**（ADR-026）：登录/恢复/验证/登出；Token 入 TokenStore（localServerId 键）、
  会话元数据入 EmbySessionStore；localServerId ≠ remoteServerId；X-Emby-Token 集中注入；
  401=token 失效清会话，网络问题保留；密码绝不持久化。
- 退出流程（ADR-023）：返回按钮走 `stopAndFlush()` 显式状态机；
  **Stopped 事件仅状态通知、不触发自动 flush**——退出上报唯一权威路径是
  `engine.stop() → flush(finalProgress) → coordinator.stop() → engine.release()`，
  禁止让 Coordinator 再对 Stopped 自动 flush（会造成两次本地写入 + 两次远端上报）。
- APK：`app/build/outputs/apk/debug/app-debug.apk`。
- 端到端可用路径：添加媒体库（本地存储）→ 文件树浏览 → 播放（本地文件）→ 继续观看。
- Emby / Jellyfin / WebDAV 的 API 业务**未实现**（Phase 1 目标，见 TASKS.md），
  能力组合已就绪，方法以 `ProviderException.NotYetImplemented` 占位；
  连接测试已是协议级（System Info / OPTIONS 嗅探）。

## 2. 本次完成了什么

- Phase 0：23 模块工程、领域模型、Provider 抽象、网络层、存储、Media3 引擎、
  兼容性评估器、Server 管理 UI、首页/媒体库/播放器/设置页面、文档体系、git 初始提交。
- Phase 0.5：MediaProvider 能力组合 + ProviderHandle；ProviderDescriptor 动态注册；
  CredentialVault；进度三档节流（ProgressSyncCoordinator）；播放请求头 per-engine；
  协议级连接测试；CI workflow；测试扩至 40 用例。

## 3. 修改了哪些文件（关键）

```
根：settings.gradle.kts / build.gradle.kts / gradle.properties / gradle/libs.versions.toml
core/model/*（领域模型） core/network/*（网络） core/database/*（Room/DataStore）
core/security/*（Keystore） core/logging/*（日志脱敏）
player/engine/*（Media3 封装） player/compatibility/*（评估器）
provider/api/* provider/base/* provider/local/* provider/{emby,jellyfin,webdav}/*
feature/{home,server,library,detail,search,settings,player}/*
app/*（DI/导航/主题/资源）
docs/* 与 7 份根文档
```

## 4. 为什么这样设计（要点）

- 所有数据源实现 `MediaProvider`（provider:api），UI 不感知来源（ADR-002）。
- 播放 URL 永不落库，播放时 resolve（ADR-003）。
- Provider 自注册用 Hilt `@IntoSet`（@IntoMap 在该工具链有 KSP bug，ADR-005）。
- 播放决策纯函数化（ADR-004），评估器已就绪但**尚未接入 resolve 流程**（下一步做）。
- 缓存四类分离（ADR-009）；网络 API/媒体分离（ADR-012）。

## 5. 遗留问题 / 下一步建议

1. **V0.1 下一里程碑 Phase 1B：Emby 媒体库**（LibraryProvider）：/Users/{userId}/Views、
   /Users/{userId}/Items（分页）、详情 /Items/{itemId}；实现后在 EmbyProviderFactory 填
   library + detail 字段（ADR-022/027）。endpoint 必须查官方文档。
2. 待接 UI：首页服务器卡片显示 Emby 登录态（EmbyAuthState 驱动），提供"登录/退出"入口。
3. Jellyfin 复用 ClientIdentity/会话模式（独立 Connector）。
2. 播放前把 `PlaybackCompatibilityEvaluator` 接入 `resolvePlayback` 决策流程。
3. `usesCleartextTraffic=true` 是临时的，接入 provider 后换 networkSecurityConfig。
4. AddServer 认证流接入 CredentialVault（密码按 Provider 策略加密保存/销毁，ADR-016）。
5. SAF 目录选择器（Phase 0.6：ACTION_OPEN_DOCUMENT_TREE + DocumentFile 树导航）。
6. 详情页/全局搜索/诊断页为占位（TASKS.md 有清单）；图片管线（Coil）待媒体库数据接入后引入。

## 6. 已知 Bug / 注意事项

- `LibraryViewModel.goToParent()` 与 `openFolder()` 的文件夹栈：当前实现正确；
  若 Provider 支持非树形浏览（如 Emby 无 folder 概念），此逻辑需按 ProviderCapability 分支。
- `PlaybackEngine` 进度循环 1s 间隔；服务端上报为尽力而为，失败只记日志（不打断播放）。
- 播放器轨道：`TrackMapper` 已逐轨展开同组多轨（不再只取组内第一轨，ADR-032 勘误）；
  默认选中哪一条按 ADR-048 的音轨阶梯（系统语言 → 容器 DEFAULT → 设备支持 → 码率/声道 → 首轨），
  字幕默认不自动开启。用户级语言偏好设置仍待产品裁决；mpv 路径沿用自身轨道属性。
- 设置页"默认倍速"当前仅持久化，播放器起播未读取（V0.1 接入）。
- Room schema 导出在 `core/database/schemas`（迁移用，勿删）。

## 7. 禁止随意修改

- `core:model` 领域模型：变更需先更新 ADR 并同步全部 Provider（禁止未经说明改 Schema/模型）。
- `PlaybackCompatibilityEvaluator` 的决策语义（DIRECT_STREAM=视频不转码）。
- `Redactor` 脱敏规则：只能加强，不能放松。
- 网络分层（ApiClient/MediaHttpClient 分离）与缓存分离原则。
- 播放引擎封装（player:engine）对外 API（PlaybackEngine/PlaybackSession/PlaybackUiState）。
- Provider 能力组合：**禁止把新能力塞回 MediaProvider Fat Interface**；
  新增能力 = 独立能力接口 + ProviderHandle 字段 + Factory 装配。
- 播放请求头：禁止恢复全局 Singleton holder（ADR-018）。
- 进度上报：禁止回到"每秒写库+上报"（ADR-017）。
- ProviderHandle：禁止把未实现/占位能力塞进 Handle（ADR-022）——feature 层不得用异常发现"未实现"。
- Emby 认证：禁止密码持久化/日志；禁止 AccessToken 放 URL query；禁止各端点手拼 X-Emby-Token
  （统一 EmbyApiClient）；禁止把 localServerId 与 remoteServerId 混用（ADR-026）。
- 退出流程：禁止"先 stop 协调器再 emit Stopped"（ADR-023）；必须走 stopAndFlush。
- 连接测试：禁止仅凭 HTTP <500 或 200+可解析JSON 判定协议有效（ADR-024）。

## 8. 沙箱专用说明（仅本环境）

- 本沙箱为 Linux **aarch64**：AGP 无 arm64 版 aapt2，验证 APK 需启用 qemu 包装器：
  `gradle.properties` 中 `android.aapt2FromMavenOverride=/opt/aapt2-bin/aapt2`（默认已注释）。
  `/opt/aapt2-bin/aapt2` 是 aarch64 原生 ELF 包装器，内部 exec `qemu-x86_64-static -L /usr/x86_64-linux-gnu` 运行 x86_64 aapt2。
  **正常开发机（x86_64）不需要也不应启用该配置。**
- 构建命令（本沙箱）：`JAVA_HOME=/usr/lib/jvm/java-17-openjdk-arm64 ./gradlew assembleDebug`
- 单测命令：`./gradlew testDebugUnitTest`（Redactor/PlaybackErrorMapper/PlaybackCompatibilityEvaluator）。

## 9. 环境信息

- JDK 17（OpenJDK arm64）/ Gradle 8.9 / Android SDK 35（platform 35 + build-tools 35.0.0 + platform-tools）
- SDK 路径：`/opt/android-sdk`（local.properties 已配置 sdk.dir，该文件不入库）
