# Zval — 无畏契约个人私房点位库（Android + PC 本地切片协同）

* **Author:** zxt
* **Date:** 2026-12-18

## Reviewer Status

以下 7 位独立上下文 Goldfish 评审员均已以 `Mode: BRAINSTORM` 完成并行审查并汇总去重：

| Reviewer | Lens / Role | Status |
| :--- | :--- | :--- |
| `egm-design` | Hostile Design Critic | completed |
| `egm-codebase-details` | Codebase Details & API/Env Auditor | completed |
| `egm-zoom-out` | Skeptical Architect / YAGNI | completed |
| `egm-comprehension` | Naive Reader & UX Ergonomics | completed |
| `egm-implementation-readiness` | Pragmatic Tech Lead | completed |
| `egm-structural` | Structural & Scope Validator | completed |
| `egm-inventive-catalyst` | TRIZ Contradiction Catalyst | completed |

---

## Overview

Zval 是面向 PC 端《无畏契约》新手玩家（作者及使用真我手机的弟弟）的纯本地、零服务器 Android 个人私房点位查阅工具，用于替代广告多、加载慢、非自选点位杂乱的第三方点位软件，以及省去反复打开 B 站 5–15 分钟合集视频拖进度条的痛点。

* **目标使用场景**：打电脑游戏时将手机（主用 vivo、弟弟用真我 realme）放在桌面支架上，兼顾 **买枪阶段 30 秒从容查阅** 与 **回合残局 2–3 秒单手快速确认准星参照物**。
* **数据规模与交付形态**：约 100 个精选点位（按实测 720p 样本视频码率估算总计约 150MB）。采用纯原生 Android APK（Kotlin + Jetpack Compose + Material 3 Dark + Room + Media3 + Coil + DataStore，`minSdk = 26`），纯本地零服务器、无登录/社区/推荐流；搭配同一 Wi-Fi 下的 PC 端本地切片工具（调用本机 `ffmpeg` 批切长合集），手机端零视频转码（直接导入相册短片或 1–3 张静态截图），并通过自包含 `.zip` 点位包完成两台手机间去重互传与防丢备份。
* **设计与开发协作流**：作者无从 0 到 1 开发 Android App 经验，计划在正式编码前先用 Figma 输出 4 个核心页面（对局主页、详情页、录入页、设置页）锁定视觉与交互布局，后续前端 Compose UI 由 Opus 5.5 编写。

---

## Analysis

综合 7 位独立评审员的审查以及对工作区 [SPEC.md](file:///c:/Users/ZxtPc/Desktop/Zval/SPEC.md)、样本视频 [30106520206-1-192.mp4](file:///c:/Users/ZxtPc/Desktop/Zval/30106520206-1-192.mp4)、`valorant-api.com` 实时接口与本机开发环境的直接实测，识别出以下核心阻塞项、架构风险与 TRIZ 矛盾消解路径。

### 1. 阻塞级实测漏洞与契约冲突（Blockers）

#### 1.1 `SPEC.md` 与当前拟定方案严重脱节（缺少单一事实源）
原 [SPEC.md](file:///c:/Users/ZxtPc/Desktop/Zval/SPEC.md) 仍保留已决定放弃的 `GIF / coil-gif`，并将“电脑端打包脚本”“小地图双指缩放”“系统分享到 Zval”全部列为 V1.0 明确不做；而新拟定方案引入了 PC 端批量切片、同 Wi-Fi 二维码直传、瞄点定格帧 2x 放大、墙类两点连线、小地图双指缩放与中文地名开关。在画 Figma 前不先冻结统一的新版契约（建议 `manifest.json` 升为 `schemaVersion = 2`），Figma 稿、PC 工具与 Android 代码必然字段打架。

#### 1.2 双端视频裁切范围超载 + 样本视频 GOP/B 帧实测风险
实测样本 [30106520206-1-192.mp4](file:///c:/Users/ZxtPc/Desktop/Zval/30106520206-1-192.mp4) 为 `1280×720` `30fps` H.264 `yuv420p`，时长 `307.92s`（54MB），**`has_b_frames = 4`，关键帧（IDR）严格每 5.000 秒才出现一次**。由此引发三处直接技术陷阱：
1. **PC 端 `ffmpeg` 禁止 `-c copy`**：5 秒 GOP + 4 个 B 帧下流复制会导致切点最多偏移 5 秒、首帧花屏以及 `aimTimestampMs` 错位。必须轻量重编码并密插关键帧：`-c:v libx264 -profile:v high -level 4.1 -pix_fmt yuv420p -g 15 -keyint_min 15 -sc_threshold 0 -crf 18 -movflags +faststart -an`（且注意 `-ss` 在 `-i` 前时需配合持续时长 `-t` 而非 `-to`）。
2. **手机端保留 `Media3 Transformer` 长视频裁切性价比极低且极易翻车**：`egm-zoom-out`、`egm-design`、`egm-inventive-catalyst` 与 `egm-codebase-details` 四位评审员一致警告：在 vivo（OriginOS）与真我（realme UI）上对 5–15 分钟长视频做全量重编码耗时久，切回微信即被激进后台策略杀进程（强保活还需引入 Android 14+ `ForegroundService` 与 `WakeLock`）；若开启 `experimentalSetTrimOptimizationEnabled(true)` 则保留原 5 秒 GOP，导致详情页 Seek 定格卡顿偏移。更务实的替代方案是：**PC 端负责全部长视频批切，手机端零转码，仅直接导入手机自带相册剪好的短片或 1–3 张截图**。
3. **本机工具链尚未就绪（实测）**：本机仅检测到 `JAVA_HOME=C:\Users\ZxtPc\.rea-tools\jdk-21`；`ANDROID_HOME`、`ANDROID_SDK_ROOT`、`adb` 与 Android Studio 均未安装；系统 `PATH` 中无 `ffmpeg`（仅第三方软件私有目录如 FDM/Topaz/ACLOS 存在）。PC 工具不能硬编码裸命令 `"ffmpeg"`，必须支持启动探测与路径配置。

#### 1.3 `valorant-api.com` 实时接口与原表结构多处直接冲突（实测）
直连实测 `valorant-api.com`（当前网络 `HTTP 200` 可达）暴露出 4 个如按原 `SPEC.md` 编码必炸的坑：
1. **`Passive` 技能槽位与空图标**：`/v1/agents?isPlayableCharacter=true&language=zh-CN` 返回 30 名英雄（不加 `isPlayableCharacter=true` 会返回 31 条含重复项），其中 10 名英雄包含 `slot = "Passive"`，且 7 名的 `displayIcon` 为 `null`。必须兼容或过滤 `Passive` 并允许图标可空。
2. **`zh-CN` 接口不含 `englishName`**：离线脚本与刷新服务必须同时拉取 `zh-CN` 和 `en-US` 按 `uuid` 合并（或使 `englishName` 可空）。
3. **非爆破地图污染与全零坐标矩阵**：`/v1/maps?language=zh-CN` 返回 27 张图，其中 7 张训练/乱斗图 `displayIcon = null`，5 张死斗图（`HURM_*`）坐标换算参数全为 `0`。必须按 `tacticalDescription.isNotBlank() && displayIcon != null && xMultiplier != 0.0` 过滤出 13 张标准爆破地图。
4. **`callouts` 坐标轴反转**：以亚海悬城“树木”（`location.x = 3980.9062, location.y = -5938.758`）实测，直接套常规 `x * xMultiplier + xScalarToAdd` 得 `1.0926`（越出画布），必须交换 Unreal 轴：
   * `normX = location.y * xMultiplier + xScalarToAdd`（得 `0.398`）
   * `normY = location.x * yMultiplier + yScalarToAdd`（得 `0.295`）
   * 应在构建脚本期预计算好归一化坐标并落盘 `maps.json`（支持本地国服俗称补丁词典），App 端不跑投影公式。且标准图单图有 17–28 个地名，默认全显必遮挡标点，需默认隐藏或仅在双指放大 `>= 1.6x` 后渐显。

#### 1.4 数据模型缺口与 Room 外键级联毁库风险
* **墙类道具需要 3 个锚点**：原 `standX/Y` + `landX/Y` 无法表达“站在 A 点，拉出从 B 到 C 的墙”。模型必须明确区分 `targetType`（`POINT` / `WALL`），保留可空站位 `standX/Y`、主落点/墙起点 `landX/Y`、墙终点 `wallEndX/Y`（仅 `WALL` 使用）。
* **瞄点定格帧不能只靠实时 Seek**：列表页若用 `MediaMetadataRetriever` 实时抽帧必掉帧，残局 `ExoPlayer.seekTo(aimTimestampMs)` 存在 300ms–1.2s 黑屏延迟且受默认 `SeekParameters.DEFAULT` 关键帧吸附影响。必须补充 `aimTimestampMs: Long?`、`aimFocusX/Y: Float?`（默认 `0.5f`，应对参照物不在屏幕正中心的情况）并**在导出时同步落盘静态图 `aim.jpg`**——列表封面直接加载 `aim.jpg`，残局点击“定格瞄点”零延迟切换展示 `aim.jpg` 并以 `(aimFocusX, aimFocusY)` 为锚点 2x 放大，后台再以 `SeekParameters.EXACT` 静默对齐视频暂停。
* **Room 外键毁库陷阱**：若 `lineups` 对 `agents`/`maps`/`abilities` 建了 `onDelete = CASCADE` 物理外键，刷新游戏数据时若使用 `@Insert(onConflict = REPLACE)`（SQLite 等价 `DELETE + INSERT`），会直接级联清空全部私房点位；且当朋友提前联网更新新英雄后发来 `.zip`，未更新设备的物理外键也会导致导入报错。应采用**逻辑外键（普通索引，无级联删除）+ `@Upsert` 更新 + 开启 `exportSchema = true` 严禁 `fallbackToDestructiveMigration()`**。

#### 1.5 同 Wi-Fi 二维码直传的系统与网络死穴
多位评审员指出，若在 Android App 内手写“相机扫码 + OkHttp 局域网 HTTP 拉取”，会同时撞上 5 个现实障碍：
1. **Android 9+ 默认禁明文 HTTP**：且 `network_security_config.xml` 的 `<domain>` 不支持 `192.168.*.*` 通配符；
2. **国行无 GMS**：不可使用 `GmsBarcodeScanner`，内置扫码需额外集成 CameraX + ZXing 并申请相机权限；
3. **网游加速器/VPN/WSL 多网卡 IP 污染**：打游戏开加速器（UU/奇游/雷神 TUN `198.18.x.x`）或 WSL（`172.x.x.x`）时，PC 自动取首个 IP 极易不可达；
4. **Windows 公用网络防火墙拦截与路由器 AP 隔离**；
5. **微信/QQ 转发 `.zip` 痛点未打通**：原 SPEC 把系统“分享到 Zval / 用 Zval 打开”延后到 V1.1，导致弟弟在微信收到 `.zip`（常被改成 `.zip.1` 或 `application/octet-stream`）后在 `OpenDocument` 里找不到微信沙盒文件。

**推荐化解路径**：PC 工具启动局域网 HTTP 下载并列出所有物理网卡 IP 供切换，直接生成一个标准 `http://<lan-ip>:<port>/zval_pack.zip` 链接二维码——用户用**手机系统自带相机或浏览器扫一下下载，再点“用 Zval 打开”**（在 Android 端将 `ACTION_VIEW` / `ACTION_SEND` 提进 V1.0，并通过文件流前 4 字节魔数 `50 4B 03 04` 校验 ZIP 而非看后缀名）。这样 **0 相机权限、0 扫码库、0 App 内明文 HTTP 代码**，还一并打通了微信/QQ 与 vivo-真我互传联盟的导入体验。

---

### 2. UX、真机适配与工程经济性风险（Majors）

1. **“桌面支架 40cm 远看盲操”与“16:9 带字幕视频”的布局硬约束**
   * 实测样本底部自带大号字幕，竖屏播放 16:9 视频时画面仅占约 1/4 屏高。**详情页播放控制条（进度条、暂停、0.5x、定格瞄点、横屏）必须放在视频画面外部下方，严禁浮在视频上遮盖字幕**。
   * 手机支在桌面上时并非单手握持，而是伸出一根手指点击，热区需 `>= 48dp`、高对比度，且技能筛选应同时给出默认键盘槽位提示（C/Q/E/X）而非抽象 API 槽位名。
   * 详情页横屏态必须挂 `BackHandler(enabled = isFullscreen)`，按返回键先退全屏回竖屏再退出页面；`PlayerView` 必须通过 XML 或 `PlayerSurface(SURFACE_TYPE_TEXTURE_VIEW)` 创建 `TextureView` 并加 `clipToBounds()`；静态图 5x 缩放需用原图/高分辨率上限（如 `2560px`）加载并自定义 `awaitEachGesture` 解决与 `HorizontalPager` 的单指滑动冲突。
2. **固定发布签名 Keystore 与防丢备份**
   * Phase 0 即必须生成项目专属固定签名 Keystore（不入 git，本地妥善备份），严禁用临时 `debug.keystore` 发给弟弟，否则换环境或升级时签名冲突导致必须卸载重装，直接清空 `filesDir` 内全部私房点位。
   * APK 内置离线快照资源应由脚本压为 WebP（控制 `< 10MB`），Coil 直接读 `file:///android_asset/valorant_snapshot/...` 零启动拷贝；全 App 仅维护单实例共享 `ExoPlayer` 防国产中端机 `MediaCodec` 泄漏；`.zip` 导入走两遍流式扫描（先读 `manifest.json` 筛选目标 UUID，再仅解压命中文件，覆盖时先落临时校验再原子替换），避免 3 倍磁盘空间放大。
3. **Figma 4 屏交接与可观测性缺口**
   * 若 Figma 只画 4 张“有数据静态图”，Opus 5.5 写 Compose 时遇到空状态、横屏详情态、地图/英雄选择弹窗、同点多卡聚簇、裁切/导入进度与错误弹窗只能自由发挥。Figma 交付前需按 `390×844` dp 逻辑画布补齐状态清单，英雄头像/地图仅作占位不切图写死。
   * App 需内置 ~1MB 环形本地诊断日志（记录编解码报错、导入逐条跳过原因与机型信息），方便弟弟真我手机出问题时直接微信转发日志排错。
4. **轻量替代视角（来自 `egm-zoom-out` 的激进减法参考）**
   * 针对仅 ~100 条点位规模，`egm-zoom-out` 提出更彻底的精简选项：若进一步减重，甚至可用单一 `lineups.json`（与 `manifest.json` 同构）替代 5 表 Room、砍掉 App 内联网刷新（仅随新 APK 更新静态快照）与 `custom_tags` CRUD、将 PC 工具降为单文件脚本。该选项作为激进减法记入权衡，视作者对“手机独立录入编辑与地图交互丰富度”的保留意愿决定采纳程度。

---

### 3. TRIZ 矛盾消解与理想最终解（Ideal Final Result）

| 核心矛盾 | 原方案默认妥协 | TRIZ 创新变换 | 理想最终解（IFR） | 次级权衡 |
| :--- | :--- | :--- | :--- | :--- |
| **手机长视频裁切自由度 vs 零经验与国产机编码碎片化** | 手机端硬写 `Media3 Transformer` 非线性剪辑器 | **抽取分离（Extraction）+ 预先作用（Preliminary Action）** | 长视频精准切片、重编码、抽 `aim.jpg` 全由 PC 端 `ffmpeg` 一次固化；Android 端退化为零转码纯消费 + 轻量导入相册短片/截图 | 脱离电脑时无法在手机 App 内精剪 15 分钟原片（需用手机自带相册裁剪或记书签回 PC 批切） |
| **16:9 带字幕全景视频 vs 竖屏 2 秒单手看准星** | 竖屏缩成 1/4 屏硬看，或残局双手横屏捏合放大 | **空间分割（Segmentation）+ 动态双态（Dynamics）** | 单点位同时固化 `aim.jpg`（含可选聚焦点 `aimFocusX/Y`）与短循环 `clip.mp4`：残局一键零延迟弹出 2x 聚焦瞄点图，买枪期顺畅看循环视频与口诀 | PC 切片时多一次点击标瞄点帧（快捷键可压至 ~3 秒） |
| **同 Wi-Fi 直传顺手 vs 扫码权限/明文 HTTP/防火墙摩擦** | App 内置相机扫码 + 明文 HTTP 客户端 | **控制流反转（Inversion）+ 中介复用（Intermediary）** | PC 端出下载链接二维码由系统相机/浏览器下载，或直接微信/vivo-真我互传 `.zip`，Android 注册 `ACTION_VIEW` 魔数校验静默导入 | 比全自动无感推送多一次系统“用 Zval 打开”点击确认 |
| **PC 工具与 Android 共享地图/英雄/标点 Schema vs 双端漂移** | 双端各自维护枚举、坐标公式与标签预设 | **单源抽取（Extraction）+ 数据驱动（Inversion）** | 仓库根维护唯一 `shared/`（`schema_v2`、`presets.json`、`valorant_snapshot` 预计算归一化 `callouts`），随包携带版本并配置 `ignoreUnknownKeys = true` | Android 列表与地名改由动态数据驱动，需做好缺失占位兜底 |
| **先画 Figma 4 屏静态稿 vs 真机手势/拇指热区脱节** | 先精修 4 屏像素再编码，真机上手不顺再返工 | **流程倒置（Inversion）或 Tokens 抽取** | 先定 4 屏低保真信息架构与暗黑 Design Tokens（或极速真机灰度骨架验手势），再定高保真视觉并交给 Opus 5.5 还原 | 初期灰度/线框视觉观感偏素，但彻底避免手势返工 |

---

## Goals vs. Non-Goals

### In-Scope Goals（建议锁定为 V1.0 基线）
* **纯本地离线 Android APK**：Kotlin + Jetpack Compose + Material 3 Dark，`minSdk = 26`，零服务器、无登录、无广告，固定项目签名 Keystore 支持无损覆盖升级至 vivo 与真我手机。
* **极速对局查阅主页**：顶部对局锁定栏（地图/英雄）、攻防/技能（带 C/Q/E/X 提示）/区域筛选、屏幕常亮（离页自动释放）；支持 **小地图视图**（双指缩放平移、点/墙线两种几何标点、默认隐藏/放大渐显的预计算中文 `callouts` 地名开关）与 **大卡片视图**（直接显示 `aim.jpg` 封面）切换。
* **残局与买枪双适配详情页**：单实例共享 `ExoPlayer` 静音循环 MP4 + `0.5x/1.0x` 慢放 + 外置不遮字幕控制条 + 单手一键“定格瞄点 2x 放大”（零延迟切 `aim.jpg` 并支持 `aimFocusX/Y`）+ 单手双击/双指缩放 + 一键横屏全屏（带 `BackHandler` 拦截）；兼容 1–3 张高分静态图。
* **PC 端本地批量切片工具（优先）**：调用可配置本机 `ffmpeg`（强制 H.264 `yuv420p` 短 GOP 重编码 + 自动抽 `aim.jpg`），共用 `shared/` 地图/英雄/预设数据，支持连续标记多片段并导出 `schemaVersion = 2` 自包含 `.zip` 与局域网 HTTP 下载二维码。
* **统一 `.zip` 互传与系统级导入**：支持 `ACTION_VIEW` / `ACTION_SEND`“用 Zval 打开”与 SAF `*/*` 魔数校验导入，两遍流式解压 + Zip Slip 防护 + UUID 去重增量合并；设置页含本地离线快照手动联网刷新（`@Upsert` 逻辑外键防毁库）、一键全量备份与环形诊断日志分享。
* **前置 Figma 视觉定稿**：按 `390×844` dp 产出 4 个核心页面 + 关键交互状态清单与暗黑 Design Tokens，再交由 Opus 5.5 落地 Compose UI。

### Out-of-Scope Non-Goals（明确排除或延后）
* 云同步、账号体系、社区广场、B 站/抖音在线直链解析下载。
* 独立 `GIF` 媒体格式与 `coil-gif` 依赖（已由静音短视频替代）。
* Android 端 `Media3 Transformer` 长视频本地重编码裁切（作者已拍板砍掉：长合集全部走 PC `ffmpeg` 批切，手机端仅直接导入手机相册已剪好的短片或 1–3 张静态图）。
* App 内置相机扫码模块与 App 内局域网 HTTP 拉取客户端（作者已拍板排除：统一改由 PC 端出局域网下载链接二维码，用手机系统自带相机/浏览器下载后点击“用 Zval 打开”导入）。
* iOS 版本与 Flutter 跨端桥接。
* 手机端嵌入式 HTTP 服务端（手机间互传交由微信/QQ 或 vivo-真我互传联盟 + `.zip` 完成）。

---

## Alternatives Weighed

1. **Flutter + 原生 Kotlin 桥接**：作者已排除。无需 iOS 版，且 Flutter 安卓视频处理插件生态脆弱，最终仍需维护 Dart + Kotlin 双语言与双 SDK 环境。
2. **纯手机端 Web / PWA**：已排除。国产系统（vivo/realme）后台与垃圾清理易清除浏览器大容量离线视频缓存，且全屏常亮与视频缩放控制不如原生 APK 稳定。
3. **仅手机端手工裁切长合集（原 `SPEC.md` V1.0 路径）**：已排除作为唯一主路径。5–15 分钟合集在手机小屏拉双滑块体验极差且真机编码风险高，改为 PC 端批切为主。
4. **独立 GIF 媒体模式**：已排除。实测 720p H.264 短视频 10 秒仅约 1.5MB，比 GIF 更小更清晰且支持暂停、慢放与定格瞄点。
5. **Android 端内置 `Media3 Transformer` 长视频本地裁切**：作者已拍板排除。样本视频实测含 4 个 B 帧与 5 秒 GOP，在 vivo/真我上端侧重编码耗时高且易被后台强杀；改为 PC 端 `ffmpeg` 批切，手机端仅直接导入相册已剪短片或 1–3 张静态图。
6. **单文件 `lineups.json` 替代 Room + 取消 App 内联网更新**：作者已排除，决定保留 Room（采用逻辑外键 + `@Upsert` 防刷新清库）与设置页手动联网更新游戏数据。
7. **App 内置相机扫码 + OkHttp 明文 HTTP 拉取**：作者已拍板排除。改为 PC 端提供物理网卡下载链接二维码（由手机系统自带相机/浏览器下载）+ Android 注册 `.zip` `ACTION_VIEW` / `ACTION_SEND` 魔数校验导入，省去相机权限、无 GMS 扫码库与明文 HTTP 拦截坑，同时打通微信收包一键打开。

---

## Key Decisions & Staging for Next Steps

### 已由作者全部拍板的关键决策（Finalized）
1. **砍掉手机端 `Media3 Transformer` 长视频裁切（已锁定）**：长视频合集统一在 PC 端 `ffmpeg` 批量切片；手机端零转码，仅支持直接导入手机相册已剪好的短片或 1–3 张静态截图。
2. **局域网传输与收包方式（已锁定）**：PC 切片工具列出本机物理网卡 IP 并生成 `.zip` 下载链接二维码；手机端直接用**系统自带相机/浏览器扫码下载，再点击“用 Zval 打开”**（V1.0 实现 Android `ACTION_VIEW` / `ACTION_SEND` + SAF `*/*` 文件流魔数 `50 4B 03 04` 校验导入），零相机权限、零扫码库，同时打通微信/QQ 转发 `.zip` 一键导入。
3. **保留 Room + 设置页联网刷新（已锁定）**：Room `lineups` 改用**逻辑外键（普通索引、无 `CASCADE` 级联删除）+ `@Upsert` 更新 + `exportSchema = true`**，彻底杜绝联网更新或跨设备导入新英雄点位时炸库/清库。
4. **交付技术栈与前置设计流（已锁定）**：保持纯原生 Android（Kotlin + Jetpack Compose + Media3 + Room + Coil + DataStore，`minSdk = 26`）；编码前先用 Figma 按 `390×844` dp 输出 4 个核心页面 + 关键交互状态清单与暗黑 Design Tokens，确认后再由 Opus 5.5 编写 Compose UI。

### 已确定的工程硬约束（直接带入 `/egm-draft`）
* **Schema v2 共享契约**：仓库根建 `shared/`，统一 `valorant_snapshot`（过滤 13 张爆破图、兼容 `Passive` 槽位与空图标、双语言合并英文名、预计算交换 X/Y 轴后的 `callouts` 归一化坐标）、`presets.json` 与 `manifest.json`（含 `aimTimestampMs`、`aimFocusX/Y`、`aim.jpg`、`targetType=POINT|WALL`、`wallEndX/Y`）。
* **PC `ffmpeg` 转码基线**：禁止 `-c copy`，固定 `libx264 + yuv420p + -g 15 + -movflags +faststart + -an` 并同步导出 `aim.jpg`，启动自动探测/允许配置 `ffmpeg.exe` 路径。
* **Phase 0 前置**：安装 Android SDK / `platform-tools`、配置国内 Gradle 镜像、生成并备份项目固定签名 Keystore。
* **Figma 交付清单**：`390×844` dp 逻辑画布，4 个核心页面 + 状态清单（空态、横屏详情态、选图/选英雄弹窗、同点聚簇态、导入/报错态），详情页控制条强制外置不遮底部字幕。
