> **⚠️ 已弃用（Superseded）**：本文档已冻结为历史存档，不再作为开发依据。请以唯一事实源 [docs/designs/zval.md](docs/designs/zval.md) 为准。

# Zval — 无畏契约个人私房点位库（Android V1.0 架构设计总纲）

> **定位**：打电脑无畏契约时支在旁边的手机极速点位查阅器。纯本地、零服务器、开黑小圈子自用（主用 + 弟弟/朋友互传 `.zip` 包）。
> **核心指标**：对局锁定地图与英雄后，**3 秒 / 3 次点击内**调出点位并看清准星参照像素。

---

## 1. 产品决策锁定与硬性边界

### 已拍板决策
| 维度 | 最终决定 |
| --- | --- |
| 产品定位 | 对局备战期极速查阅的个人私房点位库（无社区、无评论、无推荐流、无登录） |
| 使用范围 | 个人自用，最多把 APK 发给弟弟/开黑朋友 |
| 交付形态 | 纯原生 Android APK（`Kotlin + Jetpack Compose + Jetpack Media3 + Room`） |
| 兼容系统 | 最低 Android 8.0（`minSdk = 26`） |
| 后端策略 | **V1.0 纯本地**，不接 Supabase 或任何自建服务器 |
| 媒体形态 | 本地优先：**静音循环 MP4**（裁切默认导出）为主，同时兼容 **GIF** 与 **1–3 张静态图（三联图）**；可选填原视频 URL 溯源 |
| 共享/备份/PC导入 | 统一自包含 **`.zip` 点位包**（单项 / 按英雄 / 按地图 / 全量导出；按 UUID 自动去重增量合并） |
| 游戏基础数据 | `valorant-api.com`（简体中文 `zh-CN`）：**APK 内置离线快照 + 设置页手动一键联网刷新** |
| 交互形态 | 暗黑高对比度战术主题 + 竖屏单手流（看媒体可一键横屏全屏）+ 对局查阅页默认常亮防息屏 |
| 开发环境 | 本机装一次 **Android Studio**（当作 SDK 管理器与可选模拟器），日常写代码与 `./gradlew assembleDebug` 打包全程在 **反重力（Antigravity）** 中完成 |
| 项目目录 | `C:\Users\ZxtPc\Desktop\Zval` |
| 建议包名 | `com.zval.lineups` |

### V1.0 明确不做（留给 V1.1 / V2）
- 暂不做：账号系统 / Supabase 云同步、B站/抖音直链在线解析下载、社区广场。
- 延后到 V1.1：电脑端一键打包 `.zip` 脚本、系统“分享到 Zval”快捷入口、常用点位星标置顶、小地图自身双指缩放平移。

---

## 2. 技术栈与推荐工程结构

### 核心依赖选型（具体版本号请反重力先检查本机 JDK / Android SDK 后按兼容矩阵选定最新稳定版，勿盲目硬编码过期版本）
- **UI & 导航**：Kotlin + Jetpack Compose + Material 3（Dark Theme）+ Navigation Compose
- **本地数据库**：Room + Kotlin Coroutines / Flow
- **视频播放与裁切**：Jetpack Media3（`media3-exoplayer`、`media3-ui`、`media3-transformer`、`media3-common`）
- **图片与 GIF**：Coil（`coil-compose` + `coil-gif`）
- **网络与序列化**：OkHttp + `kotlinx.serialization`（仅用于手动同步 `valorant-api.com` 与读写 `manifest.json`）
- **文件选择**：Android System Photo Picker（`PickVisualMedia`）+ Storage Access Framework（`OpenDocument` / `CreateDocument`）
- **压缩包处理**：JDK 原生 `java.util.zip`（流式读写 + 严格 Zip Slip 路径校验）
- **偏好设置**：Jetpack DataStore（保存上次对局锁定的地图/英雄、防息屏开关、游戏数据上次同步时间）

### 推荐单模块目录结构
```text
Zval/
├── SPEC.md
├── scripts/
│   └── fetch_valorant_assets.py     # 开发期一键拉取并压缩 valorant-api.com 中文离线快照
└── app/src/main/
    ├── assets/valorant_snapshot/    # APK 内置离线中文英雄、技能、地图与小地图底图
    └── java/com/zval/lineups/
        ├── ZvalApp.kt               # Application 入口与依赖装配
        ├── MainActivity.kt          # 单 Activity Compose 容器
        ├── data/
        │   ├── db/                  # Room Database、Entities、DAOs
        │   ├── prefs/               # DataStore（对局锁定状态、设置项）
        │   ├── remote/              # valorant-api.com 客户端与同步服务
        │   ├── media/               # 私有媒体存储管理、Media3 Transformer 裁切器、图片压缩
        │   └── transfer/            # .zip 点位包导出 / 校验 / 增量合并导入器
        ├── model/                   # 领域模型与枚举（Side, MediaType, ZipManifest）
        └── ui/
            ├── theme/               # 暗黑高对比度战术色板与字体规范
            ├── lookup/              # 首页：对局锁定栏 + 筛选 + 小地图打点/列表双视图
            ├── detail/              # 点位详情页：静音循环/0.5x慢放/双指缩放/横屏全屏/口诀
            ├── editor/              # 录入/编辑页：视频双滑块裁切/GIF/三联图/4必填+4可选/标点弹窗
            └── settings/            # 数据导入导出、联网同步游戏数据、防息屏、孤立文件清理
```

---

## 3. 游戏基础数据与离线兜底策略（`valorant-api.com`）

1. **数据源**：调用 `valorant-api.com` 的 `/v1/agents` 与 `/v1/maps`（传入简体中文 `zh-CN` 语言参数）。
   - **施工前要求**：反重力在编写解析器与离线抓取脚本前，先真实拉取一次两个接口的 JSON 响应样本，核对实际字段名（如可玩英雄过滤字段、技能列表槽位、小地图图片资源 URL 及地图坐标换算参数），禁止凭记忆盲写字段名。
2. **APK 内置离线快照（`assets/valorant_snapshot/`）**：
   - 通过 `scripts/fetch_valorant_assets.py` 在开发机上抓取并生成精简后的 `agents.json`、`maps.json` 与对应小地图/头像/技能图标（小地图与图标适度控制体积，保证 APK 轻盈且高清）。
   - 首次启动 App 时，将快照数据直接写入 Room 数据库并将图片资源路径指向内置或 `filesDir/game_assets/`。确保**断网 / 无代理环境下首次打开即可正常使用**。
3. **手动联网刷新**：
   - 设置页提供“联网更新游戏数据”按钮；请求带合理超时（如 15s）与失败回滚保护，失败时保留现有本地缓存并明确提示原因，绝不清空数据。
   - 每个英雄在数据库中额外保证有一个虚拟技能槽位：`GENERIC`（显示名：“通用 / 非技能”），用于存放不绑定具体技能的通用点位（如枪法/身法/架点）。
4. **地图别称与检索兼容**：
   - 地图实体保留中文名与英文原名（如 `Bind / 源工重镇`、`Haven / 隐世修所`、`Split / 霓虹町`、`Ascent / 亚海悬城`、`Icebox / 森寒冬港`、`Breeze / 微风岛屿`、`Fracture / 裂变峡谷`、`Pearl / 深海明珠`、`Lotus / 莲华古城` 等，以接口实际返回为准）。

---

## 4. 数据模型设计（Room）

### 核心表结构
1. **`agents`**
   - `uuid: String` (PK)
   - `displayName: String`
   - `englishName: String`
   - `iconLocalPath: String`
   - `updatedAt: Long`

2. **`abilities`**
   - `id: String` (PK，格式 `<agentUuid>_<slot>`)
   - `agentUuid: String` (FK -> agents.uuid)
   - `slot: String` (`Ability1` / `Ability2` / `Grenade` / `Ultimate` / `GENERIC`)
   - `displayName: String`
   - `iconLocalPath: String?`

3. **`maps`**
   - `uuid: String` (PK)
   - `displayName: String`
   - `englishName: String`
   - `minimapLocalPath: String`
   - `updatedAt: Long`

4. **`lineups`**（核心点位表）
   - `uuid: String` (PK，随机 UUID v4，跨设备去重与合并依据)
   - `title: String`（可选；留空时 UI 自动拼接如 `A大 → A包点默认包 · 跳投`）
   - `mapUuid: String`（必填）
   - `agentUuid: String`（必填）
   - `abilityId: String`（必填，含 `GENERIC`）
   - `side: String`（必填枚举：`ATTACK` / `DEFENSE` / `ANY`）
   - `areaTag: String?`（可选，如 `A点` / `B点` / `C点` / `中路` / `回防` / `残局`）
   - `actionTagsJson: String`（可选，JSON 字符串数组，预设胶囊：`站投` `跳投` `跑投` `蹲投` `左键` `右键` `1格蓄力` `2格蓄力` `满蓄力` `反弹`，支持用户新增自定义）
   - `note: String`（可选，一句话口诀/参照物说明）
   - `sourceUrl: String?`（可选，原视频链接，用于详情页外链回看）
   - `mediaType: String`（枚举：`VIDEO` / `GIF` / `IMAGES`）
   - `mediaFilesJson: String`（JSON 数组，存储相对于 `filesDir/media/<uuid>/` 的文件名与可选槽位说明，例如 `[{"file":"img_1.jpg","role":"STAND"},{"file":"img_2.jpg","role":"AIM"},{"file":"img_3.jpg","role":"LAND"}]`）
   - `durationMs: Long?`（视频时长，仅 `VIDEO` 使用）
   - `standX: Float?`, `standY: Float?`（站位点，**按小地图底图宽高归一化到 `0.0..1.0`**，可空）
   - `landX: Float?`, `landY: Float?`（落点，**归一化到 `0.0..1.0`**，可空）
   - `createdAt: Long`
   - `updatedAt: Long`

5. **`custom_tags`**
   - `id: Long` (PK autoGenerate)
   - `category: String` (`ACTION` / `AREA`)
   - `label: String`

> **关键不变量**：小地图坐标必须以**底图实际渲染矩形内的归一化比例 `[0f, 1f]`**存储和绘制（使用 `ContentScale.Fit` 计算图片实际显示区域 offset 与 size），禁止相对外层容器全宽全高存像素，否则不同手机屏幕比例下点位会偏移。

---

## 5. 媒体存储与本地裁切管线

私有目录结构：`context.filesDir/media/<lineupUuid>/`

1. **视频点位 (`VIDEO`)**
   - 用户选择视频（`PickVisualMedia` 或 `OpenDocument("video/*")`）。
   - 双滑块预览：用 `ExoPlayer` 循环预览 `[startMs, endMs]` 区间，显示总时长与裁切后时长（提示“推荐 3–20 秒”，允许用户按需微调）。
   - 导出：使用 **`Jetpack Media3 Transformer`**：
     - 配置 `MediaItem.ClippingConfiguration`（精确到毫秒的 `startPositionMs` / `endPositionMs`）；
     - 配置 `EditedMediaItem.Builder(item).setRemoveAudio(true)`，统一输出**静音 MP4**；
     - 优先使用 `mp4` 写入临时文件 `temp_<uuid>.mp4`，导出成功且文件大小 > 0 后再原子移动到 `filesDir/media/<uuid>/clip.mp4` 并写入 Room；
     - 提供进度回调与“取消裁切”按钮，异常时删除临时文件并给出可读报错（不污染数据库）。
   - **独立性**：裁切导出完成后，用户删除手机相册原视频不影响 App 播放。

2. **GIF 点位 (`GIF`)**
   - 直接将选中 `.gif` 复制至 `filesDir/media/<uuid>/anim.gif`，由 Coil 解码循环播放。

3. **图文点位 (`IMAGES`)**
   - 支持选 1–3 张截图，可选标记为 `站位图` / `瞄点图` / `落点图`。
   - 拷贝至私有目录；若单图过高分辨率/过大，保留足够高分辨率（如长边限制 ~2048px、JPEG 质量 90）以兼顾体积与准星清晰度；PNG 截图也可按需保留。

4. **删除与清理**
   - 删除点位时同步删除 `filesDir/media/<uuid>/` 目录。
   - 设置页提供“扫描并清理孤立媒体文件”按钮（清除数据库中已无对应记录的残留目录）。

---

## 6. 统一 `.zip` 点位包规范

用于：**个人备份 / 微信或QQ发给弟弟互传 / 电脑批量切好片段导入手机**。

### 压缩包目录结构
```text
zval_pack_20261217_1200.zip
├── manifest.json
└── media/
    └── <lineupUuid>/
        ├── clip.mp4         # VIDEO
        ├── anim.gif         # GIF
        └── img_1.jpg        # IMAGES (1~3 张)
```

### `manifest.json` 示例（`schemaVersion = 1`）
```json
{
  "schemaVersion": 1,
  "exportedAt": 1765972800000,
  "appVersion": "1.0.0",
  "scope": "MAP_ASCENT",
  "lineups": [
    {
      "uuid": "550e8400-e29b-41d4-a716-446655440000",
      "title": "A大 → 包点默认烟",
      "mapUuid": "7eaecc1b-4337-bbf6-6ab9-04b8f06b3319",
      "agentUuid": "8e253930-4c05-31dd-1b6c-968525494517",
      "abilityId": "8e253930-4c05-31dd-1b6c-968525494517_Ability1",
      "side": "ATTACK",
      "areaTag": "A点",
      "actionTags": ["站投", "左键"],
      "note": "准星贴屋檐左上角砖缝",
      "sourceUrl": "https://www.bilibili.com/video/BV...",
      "mediaType": "VIDEO",
      "mediaFiles": [
        { "file": "clip.mp4", "role": "CLIP" }
      ],
      "durationMs": 8200,
      "standX": 0.412,
      "standY": 0.785,
      "landX": 0.365,
      "landY": 0.420,
      "createdAt": 1765972000000,
      "updatedAt": 1765972000000
    }
  ]
}
```

### 导入安全与去重规则
- **文件选择兼容**：使用 `OpenDocument` 接收 `application/zip`、`application/x-zip-compressed` 与 `*/*` 兜底（防止微信/QQ保存的文件被识别为通用二进制类型导致灰掉选不了）。
- **Zip Slip 防护**：逐项解压前验证 `destFile.canonicalPath.startsWith(tempRoot.canonicalPath + File.separator)`，非法路径直接拒绝并中止。
- **增量合并策略**（默认不覆盖对方已有私房数据）：
  - `uuid` 本地不存在 → 新增记录并搬运对应媒体文件。
  - `uuid` 本地已存在 → 默认提供单选选项：`保留本地（跳过）`（默认）/ `导入包更新时间较新时覆盖` / `强制覆盖`。
  - 单条媒体缺失或损坏 → 跳过该条，最终弹出结果摘要：`新增 X 条 · 更新 Y 条 · 跳过 Z 条 · 失败 N 条`。
- **导出粒度**：全量备份 / 当前锁定地图 / 当前锁定英雄 / 详情页单个点位。

---

## 7. 页面交互流与暗黑战术视觉规范

### 配色建议（高对比暗黑战术风，桌面支架夜间不刺眼）
- 背景底色：`#0F1216`
- 卡片/面板底色：`#1A1F26`
- 落点高亮（金橙）：`#F5A623`
- 站位高亮（翠绿）：`#2ECC71`
- 防守/辅色（战术青蓝）：`#38BDF8`
- 进攻/主按钮强调（无畏红）：`#FF4655`
- 文字主色：`#F1F5F9`；次要文字：`#94A3B8`

### 页面 1：对局查阅主页（`LookupScreen`）
- 进入本页默认开启屏幕常亮（`FLAG_KEEP_SCREEN_ON`，可通过设置关闭）。
- **顶部对局锁定栏**：左选地图、右选英雄（点击弹出底部大图网格面板，一局只选一次），右上角设置入口。
- **筛选行**：阵营切换（全部 / 进攻 / 防守 / 通用）+ 英雄技能图标横排（含“通用”）+ 区域下拉/胶囊。
- **双视图切换**：`小地图` / `列表`。
  - **小地图视图**：仅显示已有落点坐标的点位。**默认仅画金色落点圆点**（保持地图清爽）；点击某落点后，虚线连线高亮对应的绿色站位点（如有 `standX/Y`），底部弹出精简预览卡（若该点周围一定归一化半径内有多个落点，卡片支持左右滑动切换）；点卡片 1 秒进详情页。
  - **列表视图**：展示所有符合筛选条件的点位（包含未标坐标的点位），显示媒体缩略图/图标、标题或自动摘要、阵营色条、动作标签胶囊。
- **右下角 FAB**：`+ 录入点位`（默认预填当前对局锁定的地图与英雄）。

### 页面 2：点位详情页（`DetailScreen`）
- 同样保持屏幕常亮。
- **主媒体视区**：
  - `VIDEO`：Media3 `ExoPlayer`，**默认静音（`volume = 0f`）+ 自动循环（`REPEAT_MODE_ONE`）**；点击画面暂停/播放；支持**双指捏合缩放（1x–5x）与拖拽平移**看清准星像素；双击重置 `1x`。控制条包含：进度条、播放/暂停、`0.5x / 1.0x` 慢放切换、横屏全屏按钮。
  - `GIF`：Coil 自动循环播放 + 同样的双指缩放与平移。
  - `IMAGES`：横向 `HorizontalPager` 浏览 1–3 张（显示当前角标如 `1/3 站位图` / `2/3 瞄点图` / `3/3 落点图`），每张图支持双指缩放；**当当前图片缩放比例 `> 1.05f` 时，拖拽手势优先平移图片而非翻页**。
- **底部常驻信息区**：醒目投掷动作胶囊（如 `跳投` `左键`）+ 一句话口诀 + 阵营/区域/技能徽章 + 可选“打开原视频”按钮（调用系统浏览器 Intent）。
- **右上角菜单**：编辑 / 导出本条 `.zip` / 删除（二次确认）。

### 页面 3：录入与编辑页（`EditorScreen`）
- 媒体区：三大快捷按钮 `选视频并裁切` / `选 GIF 动图` / `选 1–3 张截图`。视频选定后展示双滑块裁切器与实时选区预览。
- **4 项必填（全点选，零打字）**：地图、英雄、技能（含 `通用/非技能`）、阵营（进攻/防守/通用）。
- **4 项可选**：
  1. 区域标签（预设胶囊 + 自定义）
  2. 投掷动作胶囊（多选预设 + `+ 自定义`）
  3. 小地图标点弹窗（两步点选：可选点站位[绿] → 可选点落点[金]，支持清除/跳过）
  4. 一句话口诀 & 原视频链接 URL
- 底部保存按钮：有视频裁切任务时弹出进度条 + 取消按钮。

### 页面 4：数据与设置页（`SettingsScreen`）
- 导入 `.zip` 点位包（可选冲突策略，弹出统计报告）
- 导出 `.zip` 点位包（全量 / 按地图 / 按英雄）
- 游戏基础数据：显示本地版本/上次更新时间 + `联网更新游戏数据` 按钮
- 显示设置：对局页保持屏幕常亮开关
- 存储管理：显示点位库占用空间 + `清理孤立媒体文件`

---

## 8. 安卓新手避坑要点（反重力施工必读）

1. **视频缩放渲染黑屏/错位坑**：`Media3 PlayerView` 默认底层用 `SurfaceView`，在 Compose 中施加 `graphicsLayer` 缩放与平移容易出现画面不随容器裁剪或层级撕裂。请使用 **`TextureView`**（`surface_type = "texture_view"`）以保证双指捏合缩放和拖拽平移平滑无黑边。
2. **Scoped Storage**：禁止使用已废弃的 `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` 搞全盘访问；统一走 Photo Picker 与 SAF。
3. **生命周期与内存**：详情页与裁切页必须用 `DisposableEffect` 在页面离开时 `release()` `ExoPlayer` 实例；避免列表滚动时创建多个播放器实例。
4. **横屏切换**：详情页支持手动点击按钮横屏全屏查看媒体，切回竖屏时注意保留播放位置、倍速与静音状态（建议使用 `ViewModel` 托管状态或 `configChanges` 妥善处理）。
5. **Gradle / JDK 匹配**：先检查本机 `JAVA_HOME`、`ANDROID_HOME`、Android Studio 自带 JBR 与已安装 SDK Platform，再生成 Gradle Wrapper 与版本目录 `gradle/libs.versions.toml`。
6. **国内网络构建提示**：如遇 Gradle / Maven 依赖拉取超时，可提示用户在 `settings.gradle.kts` 配置镜像源。

---

## 9. 分阶段施工计划（Antigravity 执行路线）

- **Phase 0（环境与空工程骨架）**：检查本机 Android Studio / JDK / SDK；初始化 Gradle + Kotlin + Compose + Material 3 暗黑主题空工程，跑通 `./gradlew assembleDebug` 生成首个可安装 APK。
- **Phase 1（游戏数据与数据库层）**：编写 `scripts/fetch_valorant_assets.py` 实测并抓取 `valorant-api.com` 中文快照到 `assets/valorant_snapshot/`；搭建 Room 数据库、首次启动导入逻辑、DataStore 与手动联网刷新服务。
- **Phase 2（对局查阅主页与双视图）**：实现 `LookupScreen`（对局锁定栏、攻防/技能/区域筛选、小地图落点渲染与点击连线站位点、同处多点位滑动卡片、列表视图）与模拟测试数据验证交互。
- **Phase 3（点位详情页）**：实现 `DetailScreen`（Media3 静音循环 + 0.5x 慢放 + `TextureView` 双指缩放平移 + 横屏全屏 + GIF/三联图手势隔离 + 防息屏 + 原链接跳转）。
- **Phase 4（录入/编辑页与本地裁切）**：实现 `EditorScreen`（Photo Picker 选视频/GIF/多图、双滑块裁切、`Media3 Transformer` 静音 MP4 导出与进度取消、4 必填 + 4 可选、小地图归一化标点弹窗）。
- **Phase 5（`.zip` 互传与设置页）**：实现 `transfer/` 包的导出/Zip Slip 防护/增量合并导入 + `SettingsScreen`（同步、防息屏开关、空间统计与孤立文件清理）。
- **Phase 6（真机联调与交付）**：逐项回归测试（断网冷启动、删相册原视频后播点位、大视频裁切取消、微信/QQ 转发 `.zip` 后导入、横竖屏切换），最终输出可装到两台手机的 APK。
