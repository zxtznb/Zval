# Goldfish Annotated Review Report

**Status:** resolved
**Target:** `docs/designs/zval.md` (`Lines 347-536`, plus cross-referenced anchors in `Lines 117-264`)
**Source Findings:** `implementation_readiness_report.md`

## Prioritized Findings & AI Suggestions

### Issue 1 [`egm-implementation-readiness`] - Severity: Blocker
*   **Affected Scope:** [Lines 347-512](docs/designs/zval.md#L347-L512) (`## Detailed Implementation Plan`)
*   **Discrepancy Description:** 实施计划仅列出 Phase 0 与按目录静态平铺的 30 项文件，未划分为可独立编译与测试的增量实施阶段（测试文件全堆在末尾 Items 28–30）。
*   **Rationale:** 违反 `Phasing & Checkpoints` 标准；且本项目有“先共享契约/PC 工具/Android 数据层，Figma 定稿后再交 Opus 5.5 写 UI”的明确交接边界，必须定义每阶段结束的编译与测试门禁。
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** 有效阻塞项。把 Target Files 重排为 Phase 1（共享契约与快照）→ Phase 2（PC 批量切片工具）→ Phase 3（Android 工程骨架、数据/媒体/传输层）→ Phase 4（Figma 定稿后的 Compose UI 与导航联调），每个 Phase 紧跟对应的测试文件与可编译退出门禁。
*   ***Proposed Edit:***
    *   Location: `docs/designs/zval.md` Lines 347–512
    *   Change: 将五大静态分组重排为 Phase 1–Phase 4 增量阶段，每阶段末尾附带明确 `Exit Gate` 构建与测试命令。

---

### Issue 2 [`egm-implementation-readiness`, `egm-codebase-details`, `egm-style`] - Severity: Blocker
*   **Affected Scope:** [Lines 349, 358-511](docs/designs/zval.md#L349-L511) (`### Target Files to Create/Modify`)
*   **Discrepancy Description:** 漏列 Gradle Wrapper、Android 必需资源（`file_paths.xml`、`strings.xml`、`themes.xml`、`mipmap-*`、`drawable/*.xml`）、架构胶水文件（`AppContainer.kt`、`ZvalViewModelFactory.kt`、`ZvalNavGraph.kt`、`LineupRepository.kt`）、Python 开发依赖清单 `scripts/requirements-dev.txt`、`pytest.ini` 及生成物目录 glob；且多文件用 `&` 合并、Items 21–26 省略根前缀、Item 29 只写目录。
*   **Rationale:** 缺 `file_paths.xml` 与 Gradle Wrapper 直接无法运行/构建，模糊路径无法用于 Phase 5 严格写白名单。
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** 全部为真实缺漏，直接补齐所有缺失文件与生成物目录 glob（`shared/valorant_snapshot/**`、`app/src/main/assets/valorant_snapshot/**`、`app/schemas/**`），并按“一文件一条目 + 完整相对 `Zval/` 路径”展开。
*   ***Proposed Edit:***
    *   Location: `docs/designs/zval.md` Target Files 清单
    *   Change: 拆分合并条目，补齐 Gradle Wrapper、`res/xml/file_paths.xml`、`res/values/strings.xml`、`res/values/themes.xml`、`res/mipmap-*/*`、`res/drawable/*.xml`、`AppContainer.kt`、`ZvalViewModelFactory.kt`、`LineupRepository.kt`、`ui/navigation/ZvalNavGraph.kt`、`scripts/requirements-dev.txt`、`pytest.ini` 与生成物目录 glob。

---

### Issue 3 [`egm-codebase-details`, `egm-implementation-readiness`] - Severity: Blocker
*   **Affected Scope:** [Lines 235, 366-373, 453, 479](docs/designs/zval.md#L366-L373) (`gradle/libs.versions.toml` / `app/build.gradle.kts` / `DetailScreen.kt`)
*   **Discrepancy Description:** 未锁定任何依赖版本号（含 Coil 2 vs Coil 3 包名与 Media3 `>= 1.6.0`）；`PlayerSurface(SURFACE_TYPE_TEXTURE_VIEW)` 位置参数签名错误必编译失败且缺 `@OptIn(UnstableApi::class)` 与 16:9 `aspectRatio`；`app/build.gradle.kts` 缺 `compileSdk = 35`、`jvmTarget = "17"`、`isMinifyEnabled = false`、顶层 `ksp { arg(...) }`、`keystore.properties` 键名及 `androidTest` 依赖与 schema assets 源集。
*   **Rationale:** 违反 Zero-Decision Rule，且 `PlayerSurface` 写法直接编不过。
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** 锁定成熟稳定的兼容矩阵（AGP `8.7.3`、Gradle `8.11.1`、Kotlin `2.1.0`、KSP `2.1.0-1.0.29`、Compose BOM `2025.02.00`、Navigation Compose `2.8.7`、Room `2.6.1`、Media3 `1.6.1`、Coil `2.7.0` (`io.coil-kt:coil-compose`)、OkHttp `4.12.0`、`kotlinx-serialization-json` `1.7.3`、DataStore `1.1.2`、JUnit `4.13.2`、Coroutines Test `1.9.0`、AndroidX Test `ext:junit 1.2.1` / `runner 1.6.2`、`room-testing 2.6.1`），修正 `PlayerSurface` 具名调用与 `@OptIn(UnstableApi::class)`，补全顶层 `ksp` 与 `keystore.properties` 键名规范（`storeFile` / `storePassword` / `keyAlias` / `keyPassword`）。
*   ***Proposed Edit:***
    *   Location: `docs/designs/zval.md` L235、Phase 3 Gradle 配置项、`SharedPlayerHolder.kt` 与 `DetailScreen.kt`
    *   Change: 嵌入锁定依赖版本清单、顶层 `ksp` 与签名/混淆配置规范，修正为 `PlayerSurface(player = player, surfaceType = SURFACE_TYPE_TEXTURE_VIEW, modifier = ...)` + `@OptIn(UnstableApi::class)` + `aspectRatio(16f / 9f)`，并删除 L235 的“或 XML 膨胀”二选一。

---

### Issue 4 [`egm-codebase-details`, `egm-implementation-readiness`] - Severity: Blocker
*   **Affected Scope:** [Lines 420-426, 479](docs/designs/zval.md#L420-L426) (`AndroidManifest.xml` / `MainActivity.kt`)
*   **Discrepancy Description:** `ACTION_SEND` 若加 `content://`/`file://` scheme 会导致系统分享面板完全匹配不到 Zval；缺少 `launchMode="singleTop"` 导致 `onNewIntent` 失效；缺少 `configChanges` 导致横屏旋转重建 Activity 打断播放并重置全屏态。
*   **Rationale:** 直接导致核心收包与横屏全屏功能失效。
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** 实测 Android Intent 解析规则无误。必须拆分为独立的 `ACTION_VIEW` 与 `ACTION_SEND` 过滤器并补全 Activity 启动模式与配置变更属性。
*   ***Proposed Edit:***
    *   Location: `docs/designs/zval.md` `AndroidManifest.xml` 与 `MainActivity.kt` 条目
    *   Change: 明确 `ACTION_VIEW`（配 `content`/`file` scheme + `application/zip` / `application/x-zip-compressed` 及 `.*\\.zip` / `.*\\.zip\\.[0-9]+`）与 `ACTION_SEND`（**严禁声明 scheme**，仅配 `mimeType`：`application/zip`、`application/x-zip-compressed`、`application/octet-stream`）拆分为两个 `<intent-filter>`；给 `MainActivity` 增加 `android:launchMode="singleTop"` 与 `android:configChanges="orientation|screenSize|screenLayout|smallestScreenSize|keyboardHidden"`，并约定 `ACTION_SEND` 读 `Intent.EXTRA_STREAM`、`ACTION_VIEW` 读 `intent.data`，消费后置空防重放。

---

### Issue 5 [`egm-implementation-readiness`, `egm-codebase-details`] - Severity: Blocker
*   **Affected Scope:** [Lines 215-219, 432-438, 475](docs/designs/zval.md#L432-L438) (`Entities.kt` / `Daos.kt`)
*   **Discrepancy Description:** 未写出 Room 5 张表完整字段清单（即将废弃 `SPEC.md`）；实测 API 技能数组乱序缺 `sortOrder`；未明确 `Daos.kt` 按 `ATTACK`/`DEFENSE` 筛选时是否含 `Side.ANY`、标题留空拼接规则及选图 BottomSheet 复用图片字段。
*   **Rationale:** 违反 Zero-Decision Rule，且实测技能栏会乱序。
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** 在 `Entities.kt` 与 `Daos.kt` 条目中直接内联 5 张表的完整字段/类型/默认值/索引表，明确所有 JSON 列均直接存 `String`（无需隐式 `TypeConverters`），增加 `AbilityEntity.sortOrder: Int`（`Grenade=0, Ability1=1, Ability2=2, Ultimate=3, GENERIC=4, Passive=5`），锁定 `Side` 筛选规则（选 `ATTACK` 或 `DEFENSE` 时 SQL 条件为 `side IN (:side, 'ANY')`）、标题留空自动拼接规则及选图 BottomSheet 复用 `minimapLocalPath`。
*   ***Proposed Edit:***
    *   Location: `docs/designs/zval.md` `Entities.kt`、`Daos.kt` 与 `LookupScreen.kt`
    *   Change: 补充 5 张 Room 表的完整字段清单、`sortOrder` 映射、DAO 关键方法签名与筛选语义。

---

### Issue 6 [`egm-implementation-readiness`, `egm-codebase-details`] - Severity: Blocker
*   **Affected Scope:** [Lines 116-124, 244, 378-389, 471](docs/designs/zval.md#L378-L389) (`callout_overrides.json` / `valorant_snapshot/`)
*   **Discrepancy Description:** 实测单图内 `regionName` 跨区大量重复，按 `regionName` 单独做键必互相覆盖；未冻结 `valorant_snapshot/` 完整目录树与 JSON 结构；地名开关存在“或”字二选一且缺少主区标判定字段 `isSiteAnchor`。
*   **Rationale:** 实测复现的真实数据覆盖 Bug，且跨端目录结构留白会造成 PC 与 Android 读写路径不一致。
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** 将覆盖键改为 `mapUuid -> "<superRegion>::<regionName>"`，冻结 `valorant_snapshot/` 目录树（`meta.json`、`agents.json`、`maps.json`、`presets.json`、`images/agents/<uuid>.webp`、`images/abilities/<agentUuid>_<slot>.webp`、`images/maps/<uuid>.webp`），为 `MapCallout` 增加 `superRegion`、`superRegionName`、`displayLabel` 与 `isSiteAnchor: Boolean`（`regionName == "部署区"` 视为站点主区标），并拍板开关默认关闭，开启后 `< 1.6x` 仅显主区标、`>= 1.6x` 渐显全部细分地名。
*   ***Proposed Edit:***
    *   Location: `docs/designs/zval.md` L121、L244、`callout_overrides.json`、`schema_v2.md`、`fetch_valorant_assets.py`、`MinimapCanvas.kt`
    *   Change: 修正覆盖键格式、补全快照目录与 JSON 结构定义、锁定地名渐显分级规则。

---

### Issue 7 [`egm-implementation-readiness`, `egm-codebase-details`] - Severity: Blocker
*   **Affected Scope:** [Lines 193-208, 319, 404-414](docs/designs/zval.md#L404-L414) (`lan_server.py` / `index.html` / `start_clipper.bat`)
*   **Discrepancy Description:** PC 工具 6 个 HTTP 路由缺少 Method/JSON 载荷/错误码；浏览器 `<input type="file">` 拿不到真实路径；同步 `/api/export` 无法实时显示切片日志；`0.0.0.0` 监听未限制控制路由仅放行本机回环；`.bat` 无法获知顺延后的实际端口且易阻塞；缺 `Range 206` 与 Windows 网卡枚举实现约定。
*   **Rationale:** 浏览器安全限制和 0.0.0.0 暴露面会直接阻断实现或违背安全边界。
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** 逐条补齐 8 个精确 HTTP API 契约（含 `POST /api/video/register` 支持手输路径或后端 `tkinter.filedialog` 注册 `videoId`、`GET /api/video?id=<videoId>` 手写 `HTTP 206 Range` 并静默忽略客户端断连、异步 `POST /api/export -> jobId` + `GET /api/export/<jobId>` 轮询状态），强制所有非 `/download/<packId>.zip` 路由检查 `client_address[0] in ("127.0.0.1", "::1")`（否则返回 `403`），由 `lan_server.py` 绑好端口后调用 `webbrowser.open`，并通过解析 `ipconfig`/PowerShell 枚举网卡。
*   ***Proposed Edit:***
    *   Location: `docs/designs/zval.md` `lan_server.py`、`index.html`、`start_clipper.bat`
    *   Change: 列出完整 HTTP API 契约表、本机回环守卫、异步导出状态模型、Range 206 规则与 `webbrowser.open` 启动机制。

---

### Issue 8 [`egm-codebase-details`, `egm-implementation-readiness`] - Severity: Blocker
*   **Affected Scope:** [Lines 422, 452, 487](docs/designs/zval.md#L452-L487) (`MediaStorageManager.kt` / `SettingsScreen.kt`)
*   **Discrepancy Description:** `MediaMetadataRetriever` 在 API 26–28 未实现 `AutoCloseable`，用 `.use {}` 会崩；“一键备份至下载目录”在 API 26–28 无 `MediaStore.Downloads` 且禁旧版存储权限，直写必抛异常。
*   **Rationale:** 实打实的 `minSdk = 26` 运行时崩溃风险。
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** 在 `MediaStorageManager.kt` 强制规定 `try { ... } finally { retriever.release() }` 并传 `OPTION_CLOSEST`；将全版本备份/导出统一锁定为 SAF `ActivityResultContracts.CreateDocument("application/zip")`（默认建议文件名 `zval_backup_<yyyyMMdd_HHmm>.zip`）。
*   ***Proposed Edit:***
    *   Location: `docs/designs/zval.md` `MediaStorageManager.kt` 与 `SettingsScreen.kt`
    *   Change: 明确 `try/finally release()`、`OPTION_CLOSEST` 与全版本 SAF `CreateDocument` 备份机制。

---

### Issue 9 [`egm-codebase-details`, `egm-style`] - Severity: Blocker
*   **Affected Scope:** [Lines 194, 351-355, 388, 497-499, 517](docs/designs/zval.md#L351-L355) (Phase 0 & Python 测试)
*   **Discrepancy Description:** 前文称无需 `pip install`，但开发期 `fetch_valorant_assets.py` 依赖 `Pillow`、`Verification Plan` 依赖 `pytest`，Phase 0 缺失安装说明与 `requirements-dev.txt`，且跨目录测试缺 `pytest.ini`。
*   **Rationale:** 首次运行脚本/测试会直接报 `ModuleNotFoundError`。
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** 明确区分“运行期 `tools/pc_clipper/` 零第三方依赖”与“开发期资源构建与单测依赖 `scripts/requirements-dev.txt`（`pillow`、`pytest`）”，并在 Phase 0 新增第 4 项及在根目录新增 `pytest.ini`（`pythonpath = . tools/pc_clipper`）。
*   ***Proposed Edit:***
    *   Location: `docs/designs/zval.md` L194、Phase 0、Target Files 新增 `scripts/requirements-dev.txt` 与 `pytest.ini`
    *   Change: 澄清运行期与开发期依赖边界并补齐配置文件与安装命令。

---

### Issue 10 [`egm-style`] - Severity: Blocker
*   **Affected Scope:** [Lines 121, 219, 426, 432, 437, 446-447](docs/designs/zval.md#L121-L447) (全文档一致性)
*   **Discrepancy Description:** L121 称 Android 端不在运行期执行投影与 L447 联网刷新执行投影直接矛盾；数据库类名混用 `AppDatabase` 与 `ZvalDatabase`；L426 出现未定义悬空类 `SnapshotBootstrapper`。
*   **Rationale:** 内部自相矛盾会导致实施者创建重复类或误删刷新投影逻辑。
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** 全部为明确文档不一致，直接统一校准即可。
*   ***Proposed Edit:***
    *   Location: `docs/designs/zval.md` L121、L219、L426、L447
    *   Change: 校准 L121 为“渲染查阅期不执行投影，仅设置页联网刷新入库时执行一次预投影”；L219 `AppDatabase` 改为 `ZvalDatabase`；L426 改为调用 `SnapshotRepository.bootstrapIfNeeded()` 并移除 `SnapshotBootstrapper`。

---

### Issue 11 [`egm-codebase-details`] - Severity: Major
*   **Affected Scope:** [Lines 117, 447](docs/designs/zval.md#L117-L447) (`ValorantApiService.kt` & 地图计数)
*   **Discrepancy Description:** `ValorantApiService.kt` 漏写 `isPlayableCharacter=true` 与 `abilities != null` 过滤（实测第 1 条非可玩 K/O `abilities` 为 `null` 会直接崩）；L117 排除无小地图数误写为 7 张（实测为 9 张，`9+5+13=27`）。
*   **Rationale:** 实测 JSON 铁证，漏过滤即崩溃。
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** 补齐 `?isPlayableCharacter=true` 与 DTO `abilities != null` 防御过滤，修正数量统计。
*   ***Proposed Edit:***
    *   Location: `docs/designs/zval.md` L117、`ValorantApiService.kt`
    *   Change: L117 “7 张”改为“9 张”；`ValorantApiService.kt` 显式补齐 `?isPlayableCharacter=true` 与 `filter { it.isPlayableCharacter && it.abilities != null }`。

---

### Issue 12 [`egm-implementation-readiness`, `egm-codebase-details`] - Severity: Major
*   **Affected Scope:** [Lines 187, 226-230, 430, 447, 458](docs/designs/zval.md#L226-L458) (`ZipPackTransfer.kt` & `ValorantApiService.kt`)
*   **Discrepancy Description:** Android `File.renameTo()` 无法覆盖已有非空目录；落盘后仍用 `ZipInputStream` 扫两遍效率低且有 `entry.size == -1` 问题；`coerceInputValues` 需属性带默认值；未锁定 `schemaVersion 1..2` 兼容与缺 `aim.jpg` 补抽策略；联网刷新图片 WebP 压缩缺 API 26–29 兼容分支与 `en-US` 失败降级规则。
*   **Rationale:** 全部为真机高频踩坑点。
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** 统一锁定：游戏资产用版本目录（`game_assets_<ts>/`）、点位覆写用三步备份替换协议（`old -> old.bak` → `staging -> target` → 删 `old.bak`，失败还原）；导入落盘后改用 `java.util.zip.ZipFile(stageFile, UTF_8)` 按 Central Directory 精准解压并校验单文件字节上限；`ZipManifest` 所有枚举与可选字段提供默认值，支持 `schemaVersion in 1..2`（v1 缺 `aim.jpg` 时补抽首帧、`> 2` 拒绝提示升级）；联网刷新按 `256/1536` 压 WebP（API 30+ 用 `WEBP_LOSSY`、API 26–29 用 `WEBP`），`en-US` 失败降级 `englishName = null`。
*   ***Proposed Edit:***
    *   Location: `docs/designs/zval.md` L187、L228–230、L324、`ZipManifest.kt`、`ValorantApiService.kt`、`ZipPackTransfer.kt`
    *   Change: 替换为上述确定性协议与兼容分支。

---

### Issue 13 [`egm-implementation-readiness`, `egm-style`] - Severity: Major
*   **Affected Scope:** [Lines 471, 475, 483](docs/designs/zval.md#L471-L483) (导航、`MinimapCanvas`、`LookupScreen`、`EditorScreen`)
*   **Discrepancy Description:** 缺失 4 屏 Compose Navigation 路由契约；`EditorScreen` 预览取帧方式未定；L471 漏写 `POINT` 模式站位“可选”；L475 大卡片封面漏写 `IMAGES` 兜底规则。
*   **Rationale:** 减少前端 Opus 5.5 编码时的猜测与分支遗漏。
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** 补充 `ZvalNavGraph.kt` 的 4 条精确路由签名（`lookup`、`detail/{uuid}`、`editor?uuid={uuid}&mapUuid={mapUuid}&agentUuid={agentUuid}`、`settings`），锁定 `EditorScreen` 使用 `Dispatchers.IO` 防抖 `MediaMetadataRetriever` 抽帧预览，并补齐 `POINT` 可选站位与 `IMAGES` 封面取 `AIM` 图或首图规则。
*   ***Proposed Edit:***
    *   Location: `docs/designs/zval.md` `ZvalNavGraph.kt`、`MinimapCanvas.kt`、`LookupScreen.kt`、`EditorScreen.kt`
    *   Change: 补全路由签名、预览取帧机制与缺失的两处兜底表述。

---

### Issue 14 [`egm-style`] - Severity: Major
*   **Affected Scope:** [Lines 260-264, 343, 354, 441, 487](docs/designs/zval.md#L260-L487) (Figma 状态计数与备份提醒归属)
*   **Discrepancy Description:** Figma 交互态实际列举 8 个却写为 7 个；“增量备份提醒”既在 Future Improvements 又写在 V1.0 Figma 清单与 DataStore 字段中，但 `SettingsScreen` 无对应 UI。
*   **Rationale:** 消除范围冲突与计数误差。
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** 计数修正为 `4 个主屏 + 8 个关键交互态`；将“增量备份提醒”统一留在 Future Improvements（同步从 L264 与 L441 移除，保持 V1.0 范围干净无死字段）。
*   ***Proposed Edit:***
    *   Location: `docs/designs/zval.md` L260、L264、L354、L441
    *   Change: 修正交互态计数为 8，并移除 L264 的“备份提醒”与 L441 的“距上次全量备份后的点位变更计数”。

---

### Issue 15 [`egm-implementation-readiness`, `egm-style`, `egm-codebase-details`] - Severity: Major
*   **Affected Scope:** [Lines 497-531](docs/designs/zval.md#L497-L531) (测试文件清单与 Verification Plan)
*   **Discrepancy Description:** Item 30 命名 `ZvalDatabaseMigrationTest.kt` 名实不符且 Verification Plan 漏列 `./gradlew connectedDebugAndroidTest`；PC/Android 测试缺少核心模块与边界用例（`ffmpeg_locator`、Range 206/416、403/404、跨区覆盖、ZIP 往返与截断流、点击黑边、`MediaStorageManager`、`DiagLogger`、ViewModel 状态机）；未声明 `ZipPackTransfer` 纯 `File` 接口解耦以跑纯 JVM 单测，未区分强依赖 54MB 样本的集成测试。
*   **Rationale:** 补齐测试覆盖缺口并确保单测在 JVM 上零报错运行。
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** 全部纳入对应 Phase 的测试项中并补齐 `./gradlew connectedDebugAndroidTest`。
*   ***Proposed Edit:***
    *   Location: `docs/designs/zval.md` 各 Phase 测试条目与 `### Verification Plan`
    *   Change: 重命名为 `ZvalDatabaseIntegrityTest.kt`，补齐上述边界测试用例、纯 `File` 接口解耦约束、`@pytest.mark.skipif` 集成测试隔离，并在 Verification Plan 增加 `./gradlew connectedDebugAndroidTest`。

---

### Issue 16 [`egm-style`, `egm-implementation-readiness`] - Severity: Major
*   **Affected Scope:** [Lines 479, 499, 518, 523, 527, 530](docs/designs/zval.md#L479-L530) (验证口径与性能表述)
*   **Discrepancy Description:** “零延迟”未对齐 `< 50ms`、手工验收无法肉眼测 `< 50ms`、单测“附近”缺容差、动态线上接口硬编码精确 `13`/`30`、Lint 等级与 100 条压测数据来源表述不准确。
*   **Rationale:** 确保验收标准客观、可度量且不因游戏新赛季发布而过期。
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** 直接按精准可验证标准校准上述 6 处表述。
*   ***Proposed Edit:***
    *   Location: `docs/designs/zval.md` L479、L499、L518、L523、L527、L530
    *   Change: 统一 `< 50ms`（通过 `DiagLogger` 耗时打点核验）、容差 `< 1e-3`、爆破图 `>= 13` / 英雄 `>= 30`、Lint `Fatal/Error` 零报错且权限/泄漏/安全零未豁免 Warning、明确用脚本生成 100 条测试包或实测点位包验证覆盖升级。

---

### Issue 17 [`egm-codebase-details`] - Severity: Nit
*   **Affected Scope:** [Lines 239, 479](docs/designs/zval.md#L239-L479) (`DetailScreen.kt` Coil 解码尺寸)
*   **Discrepancy Description:** Coil 默认按屏幕容器尺寸下采样，未显式指明 `IMAGES` 5x 放大时需在 `ImageRequest.Builder` 配置 `.size(2560, 2560)` 或 `Size.ORIGINAL`。
*   **Rationale:** 防止 5x 放大时准星像素发虚。
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** 改动极小且能直接避免静态图放大模糊。
*   ***Proposed Edit:***
    *   Location: `docs/designs/zval.md` L239 与 `DetailScreen.kt`
    *   Change: 明确在 `ImageRequest.Builder(context)` 中调用 `.size(2560, 2560)`（或 `Size.ORIGINAL`）。

---

### Issue 18 [`egm-implementation-readiness`, `egm-style`] - Severity: Nit
*   **Affected Scope:** [Line 495](docs/designs/zval.md#L495) (`SPEC.md` 处理方式)
*   **Discrepancy Description:** Item 27 留有“标记替代（或同步刷新）”二选一分支。
*   **Rationale:** 实施计划不应残留二选一。
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** 锁定唯一动作：在 `SPEC.md` 顶部添加弃用提示链接至 `docs/designs/zval.md`，冻结为历史存档。
*   ***Proposed Edit:***
    *   Location: `docs/designs/zval.md` `SPEC.md` 条目
    *   Change: 移除“或同步刷新”分支，锁定顶部 Superseded 提示。

---

### Issue 19 [`egm-codebase-details`] - Severity: Nit
*   **Affected Scope:** [Lines 382-384](docs/designs/zval.md#L382-L384) (`shared/schema_v2.md`)
*   **Discrepancy Description:** `shared/schema_v2.md` 仅覆盖 `manifest.json`，未同步写清 `agents.json` / `maps.json` / `meta.json` 快照字段结构。
*   **Rationale:** 统一双端快照消费契约，消除解析漂移。
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** 与 Issue 6 一并补齐即可。
*   ***Proposed Edit:***
    *   Location: `docs/designs/zval.md` `shared/schema_v2.md` 条目
    *   Change: 注明同步定义 `meta.json`、`agents.json`、`maps.json` 与 `manifest.json` 完整 JSON 结构。

---

### Issue 20 [`egm-style`] - Severity: Nit
*   **Affected Scope:** [Lines 227, 351, 353, 376, 384, 388, 399, 401-402, 410, 456, 458, 467, 506](docs/designs/zval.md#L351-L506) (笔误、语法与措辞清理)
*   **Discrepancy Description:** 存在 `0x50 0x4B 0x03 04` 漏 `0x`、“硬置依赖”漏字、L353 漏写 vivo、L376 主客体倒置、L384 漏 `Side` 取值、L388 在 Python 条目写 Kotlin 语法、L506 括号作用域错位及少量口语/浮夸词。
*   **Rationale:** 消除低级笔误与术语不统一。
*   ***AI Suggestion:*** PROPOSE FIX
*   ***Justification:*** 顺手一次性清理完毕，提升文档精准度。
*   ***Proposed Edit:***
    *   Location: `docs/designs/zval.md` 上述对应行
    *   Change: 逐处按 `egm-style` 建议修正笔误、语法、括号作用域并统一术语“PC 端本地批量切片工具”。
