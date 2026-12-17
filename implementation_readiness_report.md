# Goldfish Review Report — Stage 9: Implementation Readiness Test

**Target:** `docs/designs/zval.md` (`Lines 347-536`, cross-checked against `Lines 1-346` & `GoldfishContext`)
**Standard Applied:** `implementation-readiness-standard.md`
**Overall Verdict:** **FAIL**（发现 **10 项 🔴 Blocker**、**6 项 🟡 Major**、**4 项 🟢 Nit**，须先修补阻塞级契约与编译级漏洞再开工）

## Reviewer Status

| Reviewer | Status |
| :--- | :--- |
| `egm-implementation-readiness` | completed |
| `egm-codebase-details` | completed |
| `egm-style` | completed |

**GoldfishContext 实际核验清单**：
- `SPEC.md`
- `concepts_brief.md`
- `30106520206-1-192.mp4`
- 本地保存的 `valorant-api.com/v1/agents?language=zh-CN` 实时响应
- 本地保存的 `valorant-api.com/v1/maps?language=zh-CN` 实时响应

---

## Prioritized Findings (Blockers -> Majors -> Nits)

### 🔴 Blocker 1: 缺少增量 Phase 划分与可编译/可测 Checkpoint
* **Reviewer Lens:** `egm-implementation-readiness`
* **Affected Scope:** `Lines 347-512`
* **Discrepancy Description:** 实施计划仅列出 Phase 0 与按目录静态平铺的 30 项文件（测试文件全部堆在末尾 Items 28–30），未划分为增量实施阶段，也未定义每阶段完成后的编译与测试门禁，违反 `Phasing & Checkpoints` 标准。
* **Rationale & Recommendation:** 重排为 4 个可独立编译验收的增量阶段：
  1. **Phase 1（共享契约与离线快照）**：`shared/*` + `scripts/fetch_valorant_assets.py` + 快照测试 → 门禁：生成 `< 10MB` 快照且快照单测通过；
  2. **Phase 2（PC 批量切片工具）**：`tools/pc_clipper/*` + `test_clipper.py` → 门禁：`pytest` 全绿并实测切出样本 `.zip`；
  3. **Phase 3（Android 工程骨架、数据、传输与媒体层）**：Gradle/Wrapper + Manifest/资源 + `model/` + `data/` + JVM/Room 测试 → 门禁：`./gradlew assembleDebug testDebugUnitTest` 全绿；
  4. **Phase 4（Compose UI 与导航联调，前置 Figma 定稿）**：`ui/` + `MainActivity` 导航装配 → 门禁：`./gradlew assembleRelease lintDebug testDebugUnitTest connectedDebugAndroidTest` 全绿。

### 🔴 Blocker 2: Target Files 遗漏编译/运行必需文件，且多文件合并/省略根前缀
* **Reviewer Lens:** `egm-implementation-readiness`, `egm-codebase-details`, `egm-style`
* **Affected Scope:** `Lines 349, 358-511`
* **Discrepancy Description:**
  1. 漏列 Gradle Wrapper（`gradlew`、`gradlew.bat`、`gradle.properties`、`gradle/wrapper/gradle-wrapper.properties`、`gradle/wrapper/gradle-wrapper.jar`），Verification Plan 无法执行 `./gradlew`；
  2. 漏列 `app/src/main/res/xml/file_paths.xml`（已声明 `FileProvider`，缺此 XML 运行即崩溃）、`app/src/main/res/values/strings.xml`、`app/src/main/res/values/themes.xml`、`app/src/main/res/mipmap-*/*`、`app/src/main/res/drawable/*.xml`；
  3. 漏列架构胶水文件：`AppContainer.kt`、`ZvalViewModelFactory.kt`、`ui/navigation/ZvalNavGraph.kt`、`LineupRepository.kt`；
  4. 漏列 `scripts/requirements-dev.txt` 与生成物白名单 glob（`shared/valorant_snapshot/**`、`app/src/main/assets/valorant_snapshot/**`、`app/schemas/**`）；
  5. 12+ 条目用 `&` 合并多文件，Items 21–26 省略 `app/src/main/java/com/zval/lineups/` 前缀，Item 29 仅列目录，违反 L349 的统一相对路径规则。
* **Rationale & Recommendation:** 按“一文件一条目”拆分并补齐全部相对于 `Zval/` 的精确路径与生成物目录 glob。

### 🔴 Blocker 3: 依赖版本号全空且 `PlayerSurface` 调用签名直接编译报错
* **Reviewer Lens:** `egm-codebase-details`, `egm-implementation-readiness`
* **Affected Scope:** `Lines 235, 366-373, 453, 479`
* **Discrepancy Description:**
  1. `gradle/libs.versions.toml`（Item 2）未锁定任何版本号（AGP、Kotlin、KSP、Compose BOM、Room、Media3、Coil、OkHttp、Serialization、DataStore、测试库）；未明确 Coil `2.x`（`io.coil-kt:coil-compose`）还是 Coil `3.x`（`io.coil-kt.coil3:coil-compose`）；
  2. `androidx.media3:media3-ui-compose` 从 Media3 `1.6.0` 才存在，且 L479 位置传参 `PlayerSurface(SURFACE_TYPE_TEXTURE_VIEW)` **无法编译**（真实签名首参为 `player: Player?`，`surfaceType` 为第三参）；`PlayerSurface` 与 `ExoPlayer.setSeekParameters` 均要求 `@OptIn(UnstableApi::class)`，且 `PlayerSurface` 需外层 16:9 `aspectRatio` 约束；
  3. `app/build.gradle.kts` 漏锁 `compileSdk = 35`、`jvmTarget = "17"`、`isMinifyEnabled = false`、`ksp { arg("room.schemaLocation", ...) }` 必须位于文件顶层、`keystore.properties` 键名（`storeFile`/`storePassword`/`keyAlias`/`keyPassword`）、以及 `androidTest` 所需依赖与 `sourceSets["androidTest"].assets.srcDir("$projectDir/schemas")`。
* **Rationale & Recommendation:** 在 Item 2/3 锁定具体兼容版本清单（Media3 `>= 1.6.1`，明确选定 Coil 2 或 Coil 3 坐标），修正 `PlayerSurface(player = player, surfaceType = SURFACE_TYPE_TEXTURE_VIEW, modifier = ...)` 与 `@OptIn(UnstableApi::class)`，补全顶层 KSP 与签名键名规范。

### 🔴 Blocker 4: `AndroidManifest.xml` `ACTION_SEND` 配置失效及 `MainActivity` 生命周期缺陷
* **Reviewer Lens:** `egm-codebase-details`, `egm-implementation-readiness`
* **Affected Scope:** `Lines 420-426, 479, 529`
* **Discrepancy Description:**
  1. L422 将 `ACTION_VIEW` 与 `ACTION_SEND` 混写声明 `content://`/`file://` scheme。`ACTION_SEND` 通过 `Intent.EXTRA_STREAM` 传 URI，若在 `<intent-filter>` 加 `scheme` 会导致系统分享列表完全匹配不到 Zval；
  2. 漏配 `android:launchMode="singleTop"`，导致 L426 依赖的 `onNewIntent` 不生效；
  3. 漏配 `android:configChanges="orientation|screenSize|screenLayout|smallestScreenSize|keyboardHidden"`，导致 L479 横屏切换时重建 `MainActivity`、`DisposableEffect` 触发 `stopAndClear()` 打断播放与重置全屏态。
* **Rationale & Recommendation:** 将 `ACTION_VIEW`（配 `content`/`file` scheme 与 zip MIME / `pathPattern`）与 `ACTION_SEND`（**禁配 scheme**，仅配 `mimeType`：`application/zip`、`application/x-zip-compressed`、`application/octet-stream`）拆分为独立 `<intent-filter>`；给 `MainActivity` 明确加上 `launchMode="singleTop"` 与 `configChanges`，并约定外部 Intent 消费后置空防重复弹窗。

### 🔴 Blocker 5: Room 5 张表完整 Schema、技能键位排序与 DAO 过滤语义缺失
* **Reviewer Lens:** `egm-implementation-readiness`, `egm-codebase-details`
* **Affected Scope:** `Lines 215-219, 432-438, 475, 495`
* **Discrepancy Description:**
  1. Item 16 仅列出相对旧 `SPEC.md` 的增量字段，但 Item 27 即将废弃 `SPEC.md`，导致新实施者无法得知 5 张表的完整列名、数据类型、可空性、默认值与 JSON 存储约定；
  2. 实测 `valorant_agents_zh.json` 证实 API 返回的 `abilities` 并非按 `C/Q/E/X` 顺序排列（如钛狐、尚勃勒均乱序），缺少 `sortOrder: Int` 会导致技能筛选栏顺序混乱；
  3. 未明确 `Daos.kt` 筛选 `ATTACK`/`DEFENSE` 时是否包含 `Side.ANY`，也未明确标题留空时的拼接模板及选图 BottomSheet 复用的图片字段。
* **Rationale & Recommendation:** 在文档中完整写出 5 张 `@Entity` 的全部字段与索引（明确 JSON 列直接存 `String`，无隐式 `TypeConverters`）；为 `AbilityEntity` 增加 `sortOrder`（`Grenade=0, Ability1=1, Ability2=2, Ultimate=3, GENERIC=4, Passive=5`）；锁定 `Side` 筛选语义（选进攻/防守时同时返回 `ANY`）与选图网格复用 `minimapLocalPath`。

### 🔴 Blocker 6: `callout_overrides.json` 实测重名冲突 Bug + `valorant_snapshot/` 跨端目录结构缺失
* **Reviewer Lens:** `egm-implementation-readiness`, `egm-codebase-details`
* **Affected Scope:** `Lines 116-124, 244, 378-389, 471`
* **Discrepancy Description:**
  1. 实测 `valorant_maps_zh.json` 证实单图内 `regionName` 大量重复（亚海悬城含 2 个 `大厅`、2 个 `大道`、2 个 `部署区`、2 个 `重生点`，莲华古城含 3 个 `部署区` 与 3 个 `大道`），仅靠 `superRegion`/`superRegionName` 区分。按 `mapUuid -> regionName -> displayLabel` 建表必然互相覆盖；
  2. 未冻结 `valorant_snapshot/` 目录结构与 `meta.json` / `agents.json` / `maps.json` 的精确字段名；
  3. L244 与 L471 对地名开关存在“或”字二选一，且 `MapCallout` 未定义 `isSiteAnchor` 判定规则区分“主区标”与“细分地名”。
* **Rationale & Recommendation:** 将 `callout_overrides.json` 键改为 `mapUuid -> "<superRegion>::<regionName>"`（保留 `superRegionName`）；冻结 `valorant_snapshot/` 精确目录树与 JSON Schema；为 `MapCallout` 增加 `isSiteAnchor: Boolean`（`regionName == "部署区"` 或指定主区锚点），明确开关默认关、开启后 `< 1.6x` 仅显主区标、`>= 1.6x` 渐显全部细分地名。

### 🔴 Blocker 7: PC 工具 HTTP API 契约、本地视频路径获取、异步导出与局域网隔离缺失
* **Reviewer Lens:** `egm-implementation-readiness`, `egm-codebase-details`
* **Affected Scope:** `Lines 193-208, 319, 404-414`
* **Discrepancy Description:**
  1. L406 仅列 6 个路径，缺少 HTTP Method、Request/Response JSON 与错误码契约；
  2. 浏览器安全沙箱禁止 `<input type="file">` 暴露本地绝对路径，无法传给后端 `ffmpeg`；
  3. 同步 `/api/export` 无法满足 L199/L410 要求的“面板实时展示每条切片退出码与 `stderr`”；
  4. 监听 `0.0.0.0:<port>` 时未限定非 `/download/<packId>.zip` 路由仅允许 `127.0.0.1` / `::1`，违反 L319 安全边界；
  5. `start_clipper.bat` 同步启动阻塞且无法获知自动顺延后的实际端口。
* **Rationale & Recommendation:** 补齐全部路由契约；本地选视频改为 `POST /api/video/register`（支持后端 `tkinter.filedialog` 或手填路径返回 `videoId`，`/api/video?id=<videoId>` 仅认已注册 ID 并手写 `HTTP 206 Range` 与断连静默处理）；导出改为 `POST /api/export`（返回 `jobId`）+ `GET /api/export/<jobId>` 轮询；所有控制/预览路由强制校验 `client_address[0] in ("127.0.0.1", "::1")`；由 `lan_server.py` 绑定真实端口后自行 `webbrowser.open`，并通过解析 `ipconfig`/PowerShell 枚举 Windows 网卡。

### 🔴 Blocker 8: `minSdk = 26` 两处 API 29+ 运行时崩溃与权限矛盾
* **Reviewer Lens:** `egm-codebase-details`, `egm-implementation-readiness`
* **Affected Scope:** `Lines 422, 452, 487`
* **Discrepancy Description:**
  1. `MediaMetadataRetriever` 直到 API 29 才实现 `AutoCloseable`，在 Android 8/9 上使用 Kotlin `.use {}` 会抛出 `ClassCastException`；
  2. L487“一键备份至下载目录”与 L422 禁旧版存储权限冲突：`MediaStore.Downloads` 仅 API 29+ 可用，API 26–28 无 `WRITE_EXTERNAL_STORAGE` 直接写 `Downloads` 会抛 `SecurityException`。
* **Rationale & Recommendation:** 强制 `MediaMetadataRetriever` 使用 `try { ... } finally { retriever.release() }` 并显式传入 `OPTION_CLOSEST`；全版本导出/一键备份统一使用 SAF `ActivityResultContracts.CreateDocument("application/zip")`（默认文件名 `zval_backup_<yyyyMMdd_HHmm>.zip`），API 26–35 零存储权限通吃。

### 🔴 Blocker 9: Python 运行期“零依赖”与开发期 `Pillow`/`pytest` 矛盾及跨目录导入缺失
* **Reviewer Lens:** `egm-codebase-details`, `egm-style`
* **Affected Scope:** `Lines 194, 351-355, 388, 497-499, 517`
* **Discrepancy Description:** 前文声称无需 `pip install`，但 `#7 fetch_valorant_assets.py` 依赖 `Pillow`、`Verification Plan` 依赖 `pytest`，Phase 0 却未列出安装步骤与 `requirements-dev.txt`；且 `tools/pc_clipper/tests/test_clipper.py` 跨目录测试 `scripts/fetch_valorant_assets.py` 缺少 `pytest.ini` / `pythonpath` 配置会导致 `ModuleNotFoundError`。
* **Rationale & Recommendation:** 明确区分“运行期 `tools/pc_clipper/` 仅用 Python 标准库零 `pip install`”与“开发期快照构建与测试需安装 `scripts/requirements-dev.txt`（`pillow`、`pytest`）”，在 Phase 0 增加第 4 条并新增 `pytest.ini` 配置 `pythonpath = . tools/pc_clipper`。

### 🔴 Blocker 10: 文档内部两处直接矛盾（运行期 `callouts` 投影声明冲突 + 数据库/引导类命名冲突）
* **Reviewer Lens:** `egm-style`
* **Affected Scope:** `Lines 121, 219, 426, 432, 437, 446-447`
* **Discrepancy Description:**
  1. L121 称 Android 端“不在运行期重复执行投影公式”，L447 却要求 `ValorantApiService` 联网刷新时执行 X/Y 轴交换解析；
  2. 数据库类名在 L219 叫 `AppDatabase`、在 L432/L437 叫 `ZvalDatabase`；L426 引用了未在 Target Files 定义的悬空类 `SnapshotBootstrapper`，其职责与 L446 的 `SnapshotRepository` 重叠。
* **Rationale & Recommendation:** 将 L121 校准为“渲染查阅期不执行投影，仅设置页联网刷新入库时执行一次与构建脚本一致的预投影”；全文统一使用 `ZvalDatabase`；将 L426 改为直接调用 `SnapshotRepository.bootstrapIfNeeded()`，删除悬空名 `SnapshotBootstrapper`。

---

### 🟡 Major 1: `ValorantApiService.kt` 漏写 `isPlayableCharacter=true` 过滤，L117 数量统计口误
* **Reviewer Lens:** `egm-codebase-details`
* **Affected Scope:** `Lines 117, 447`
* **Discrepancy Description:** 实测 `valorant_agents_zh.json` 含 31 条数据，第 1 条非可玩 `K/O`（`isPlayableCharacter: false`）的 `abilities` 为 `null`，L447 漏写该过滤会导致刷新解析直接崩溃；另实测 `valorant_maps_zh.json` 共 27 张图，无小地图图为 **9 张**（`9 + 5 + 13 = 27`），L117 误写为 7 张。
* **Rationale & Recommendation:** 在 `#18 ValorantApiService.kt` 明确传 `?isPlayableCharacter=true` 并在 DTO 过滤 `it.isPlayableCharacter && it.abilities != null`；修正 L117 的“7 张”为“9 张”。

### 🟡 Major 2: 非空目录 `renameTo` 陷阱、`ZipFile` 优化、`schemaVersion 1..2` 兼容与 `minSdk = 26` WebP 兼容
* **Reviewer Lens:** `egm-implementation-readiness`, `egm-codebase-details`
* **Affected Scope:** `Lines 187, 226-230, 430, 447, 458`
* **Discrepancy Description:**
  1. Android/Linux 的 `File.renameTo()` 无法直接覆盖已存在的非空目录（静默返回 `false`）；
  2. 既已把导入流落盘至 `cacheDir/import_stage.zip`，再以 `ZipInputStream` 扫描两遍会重复流式解码 150MB 数据且遇到 Data Descriptor 时 `entry.size == -1`；
  3. `coerceInputValues = true` 仅对带默认值的属性生效；未明确支持 `schemaVersion in 1..2` 及旧包缺 `aim.jpg` 时的自动补抽策略；
  4. `ValorantApiService` 下载的新图未定义是否压 WebP（以及 API 26–29 `WEBP` vs API 30+ `WEBP_LOSSY` 分支）与 `en-US` 失败降级规则。
* **Rationale & Recommendation:** 改用版本目录（`game_assets_<ts>/`）与三步备份替换协议（`old -> old.bak` → `staging -> target` → 删 `old.bak`，失败回滚）；落盘后改用 `java.util.zip.ZipFile(stageFile, UTF_8)` 查目录并按白名单精准解压；为 `ZipManifest` 所有枚举/可选字段加默认值，明确支持 `schemaVersion in 1..2`（缺 `aim.jpg` 时抽首帧补齐、`> 2` 拒绝提示升级）；联网刷新按 `256/1536` 压 WebP（含 API 26–29 兼容分支），`en-US` 失败降级 `englishName = null`。

### 🟡 Major 3: Compose Navigation 路由、`EditorScreen` 预览机制与 `IMAGES` 封面/`POINT` 可选站位缺失
* **Reviewer Lens:** `egm-implementation-readiness`, `egm-style`
* **Affected Scope:** `Lines 471, 475, 483`
* **Discrepancy Description:** 缺失 4 个页面的 Navigation 路由签名与参数契约；`EditorScreen` 未明确瞄点时间点预览是防抖 `MediaMetadataRetriever` 还是复用 `SharedPlayerHolder`；L471 漏写 `POINT` 模式站位“可选”；L475 大卡片封面未写 `IMAGES` 模式的回退图规则。
* **Rationale & Recommendation:** 冻结 4 屏 Route 签名；明确 `EditorScreen` 在 `Dispatchers.IO` 使用防抖 `MediaMetadataRetriever`（`try/finally release()`）抽帧预览；L471 补“可选站位→落点”；L475 补“`IMAGES` 模式取 `AIM` 角色图或首图”。

### 🟡 Major 4: Figma 交互态计数错误（8 个非 7 个）与“备份提醒”V1.0/Future 归属冲突
* **Reviewer Lens:** `egm-style`
* **Affected Scope:** `Lines 260-264, 343, 354, 441, 487`
* **Discrepancy Description:** L261–L264 实际列举了 **8** 个非默认交互态，L260/L354 写为 7 个；“备份提醒”同时出现在 Future Improvements（L343）、Figma 清单（L264）与 `ZvalPreferences`（L441），却在 `SettingsScreen`（L487）缺 UI 展示。
* **Rationale & Recommendation:** 将两处计数统一修正为 `4 个主屏 + 8 个关键交互态`；统一将“增量备份提醒”留在 Future Improvements（同步从 L264 与 L441 移除，保持 V1.0 范围干净）。

### 🟡 Major 5: 测试计划漏测核心模块/边界条件，且遗漏仪器测试执行命令与 JVM 解耦约束
* **Reviewer Lens:** `egm-implementation-readiness`, `egm-style`, `egm-codebase-details`
* **Affected Scope:** `Lines 497-531`
* **Discrepancy Description:**
  1. Item 30 命名 `ZvalDatabaseMigrationTest.kt` 名实不符（v1 仅测完整性未测迁移），且 Verification Plan 漏列 `./gradlew connectedDebugAndroidTest`；
  2. PC 端缺 `ffmpeg_locator`、`Range 206/416`、非本机 IP `403`、未知 `packId 404`、坐标越界与跨区同名 `callout_overrides` 测试，且未与强依赖本地 54MB 样本的集成测试解耦（`@pytest.mark.skipif`）；
  3. Android 端缺 ZIP 导出-导入往返测试、截断流、`schemaVersion > 2` 拒绝、点击黑边返回 `null`、`MediaStorageManager`/`DiagLogger`/ViewModel 单测，且未声明 `ZipPackTransfer` 核心需与 `Uri/Context` 解耦以跑在纯 JVM。
* **Rationale & Recommendation:** 将 Item 30 改名为 `ZvalDatabaseIntegrityTest.kt` 并在 Verification Plan 加入 `./gradlew connectedDebugAndroidTest`；补齐上述关键单测用例并明示纯 `File` 核心接口供 JVM 测试。

### 🟡 Major 6: 验证口径与绝对化表述未校准（`CALIBRATE`）
* **Reviewer Lens:** `egm-style`, `egm-implementation-readiness`
* **Affected Scope:** `Lines 479, 499, 518, 523, 527, 530`
* **Discrepancy Description:** L479 出现“零延迟”未对齐 `< 50ms`；L527 肉眼无法测 `< 50ms` 缺打点方式；L499“附近”无数值容差；L518 硬编码精确 `13`/`30` 易随版本更新失效；L523“严重警告”非 Lint 正式级别；L530“100 条级别点位”来源不明。
* **Rationale & Recommendation:** 统一口径为 `< 50ms`（通过 `DiagLogger` 耗时打点核验）、容差 `< 1e-3`、动态接口基线 `>= 13` / `>= 30`、Lint `Fatal/Error` 零报错且权限/泄漏/安全零未豁免 Warning、明确压测点位包来源。

---

### 🟢 Nits
1. **Coil `IMAGES` 5x 放大解码尺寸（L239, L479）**：明确在 `ImageRequest.Builder` 指定 `.size(2560, 2560)` 或 `Size.ORIGINAL`，防默认容器下采样导致放大发虚。
2. **消除 Item 27（L495）二选一**：固定为在 `SPEC.md` 顶部添加弃用提示并链接至 `docs/designs/zval.md`，冻结为历史存档。
3. **跨端快照 Schema 纳入 `shared/schema_v2.md`（L382–384）**：一并写清 `meta.json` / `agents.json` / `maps.json` 字段，避免 PC 与 Android 漂移。
4. **笔误、语法与措辞清理（L227, L351, L353, L376, L384, L388, L399, L401–402, L410, L456, L458, L467, L506）**：修正 `0x50 0x4B 0x03 04` → `0x04`、“硬置依赖” → “硬性前置依赖”、L353 补 vivo、L376 主客体倒置、L384 补 `Side=ATTACK|DEFENSE|ANY`、L388 改 Python 语法、L506 修正括号作用域并统一术语“PC 端本地批量切片工具”。
