# Zval — 无畏契约个人私房点位库设计文档

*   **Author:** zxt
*   **Status:** Draft
*   **Date:** 2026-12-18

--------------------------------------------------------------------------------

## Overview

Zval 是一套面向 PC 端《无畏契约》新手玩家（作者本人及开黑的弟弟）的纯本地、零服务器个人点位查阅工具，由 **Android 原生查阅应用** 与 **PC 端本地批量切片工具** 组成。对局期间手机立在电脑旁的桌面支架上，用于快速调出玩家自己精选并练习过的技能点位（烟雾弹、闪光弹、墙体、拖包道具等），并支持通过自包含 `.zip` 点位包在两台国产安卓手机（vivo 与真我 realme）之间离线去重互传与全量备份。

设计交付分为两阶段：正式编写代码前，先按本文档产出 Figma 4 个核心页面及交互状态清单定稿视觉与支架单手布局，随后交由前端（Opus 5.5）实现 Jetpack Compose 界面并与本地数据层集成。

## The Problem

1. **现有第三方点位工具体验割裂**：市面上的点位 App 和网页广告多、加载慢、分类逻辑复杂，且充斥大量未经筛选的陌生点位，玩家在几十秒备战期内找不到自己练熟的固定招数；部分工具仅提供静态图文，缺少跳投/跑投节奏的动态参考。
2. **直接看教学视频的检索成本过高**：玩家平时从 B 站下载的 5–15 分钟多点位教学合集（实测样本为 `1280×720` 30fps 横屏带字幕视频，单条约 54MB）无法按地图、英雄与技能直达，每次实战都需要切出视频软件并反复拖拽进度条，极易错过买枪期或残局窗口。
3. **跨端录入与残局查阅存在效率倒挂**：若仅靠手机端手工裁切 5–15 分钟长视频，不仅小屏双滑块操作困难，在国产安卓机型（vivo OriginOS / 真我 realme UI）上执行长视频重编码耗时久且容易因后台策略被强杀；同时，16:9 横屏视频在竖屏手机上仅占约四分之一屏高，若控制条遮挡底部自带字幕或必须等待视频从头播完、双手捏合放大，无法满足残局 2–3 秒内单手看清准星参照物的需求。

Zval 通过将重度批切收口到 PC 端本地工具、将手机端聚焦为纯离线零转码极速查阅器，并在导出切片时同步固化高清瞄点定格图与小地图结构化坐标，解决“批量录入慢”与“残局查阅慢”的双重瓶颈。

## Goals

*   **3 秒 / 3 次点击内定位点位**：对局锁定当前地图与英雄后，在买枪期 30 秒内可通过小地图标点或大卡片视图按阵营、技能与区域筛选出目标点位。
*   **残局 2–3 秒单手看清准星参照物**：点开点位后提供一键“定格瞄点并 2x 聚焦放大”能力，零延迟展示高清静态瞄点帧（支持聚焦非中心参照物），无需等待视频重头播放、无需双手捏合缩放；竖屏播放控制条外置，不遮挡视频自带字幕。
*   **离线零服务器稳定运行**：APK 内置简体中文英雄、技能与 13 张标准爆破地图快照（含可开关的中文区域地名），在无网络环境下冷启动即可完整使用；同时保留设置页手动联网刷新游戏数据且不破坏已有私房点位。
*   **覆盖全部核心道具形态**：同时支持单点落点道具（烟/闪/火/箭，可选连线站位点）与线段类墙体道具（站位点 + 墙起点 + 墙终点）；媒体形态以静音循环短 MP4（附静态瞄点封面）为主，兼容 1–3 张静态截图。
*   **低摩擦双端导入与双机互传**：PC 端一次可对 5–15 分钟合集连续切片并输出局域网下载二维码，手机用系统自带相机/浏览器下载后点击“用 Zval 打开”即可增量合并入库；同一 `.zip` 格式也用于微信/QQ 或系统互传给真我手机的弟弟及全量防丢备份（~100 条点位约 150MB）。
*   **无损覆盖升级与安全交接**：使用固定项目签名密钥打包，保障 vivo 与真我手机后续版本升级不丢私有数据；正式编码前提供明确的 Figma 4 屏布局与状态清单，减少前端返工。

## Non-Goals

*   **不做云端服务与社区功能**：不包含账号登录、云端同步、评论区、推荐流或在线解析/下载 B 站与抖音原视频链接。
*   **不做手机端长视频重编码裁切**：V1.0 不在 Android 端集成 `Media3 Transformer` 非线性裁切器，长视频批切统一在 PC 端完成；手机端仅支持直接导入相册已剪好的短片或 1–3 张静态截图。
*   **不做 App 内置相机扫码与局域网 HTTP 拉取客户端**：App 不申请相机权限、不集成离线扫码库、不手写手机端嵌入式 HTTP 服务端。
*   **不支持独立 GIF 格式**：不引入 `coil-gif` 解码链路，动态演示统一由体积更小、可暂停/慢放/定格的静音 MP4 覆盖。
*   **不做 iOS 版与 Flutter 跨端**：交付形态锁定为纯原生 Android APK（`minSdk = 26`），不引入多端桥接。

## Open Questions

当前无未决开放问题（原两项 PC 端架构边界已由作者在起草技术方案前拍板锁定：采用 Python 本地服务 + 单页 HTML 浏览器界面，且 PC 端一步到位完成切片、元数据与大屏小地图标点）。

## Critical User Journeys (CUJs)

### CUJ 1: 买枪阶段快速查阅本局私房点位

*   **Given**: 玩家已在电脑开启一局《无畏契约》（例如亚海悬城、进攻方、使用蝰蛇），vivo 手机立在桌面支架上并打开 Zval（处于离线状态，库内已存约 100 个点位）。
*   **When**: 玩家在首页顶部对局锁定栏选择地图“亚海悬城”与英雄“蝰蛇”，点击筛选“进攻方”与对应技能（带 `C/Q/E/X` 默认键位提示），在小地图视图（可双指缩放，支持开关中文区域地名）点击 A 点落点或墙体连线，或切换至大卡片视图直接浏览带瞄点封面的列表。
*   **Then**: 3 秒 / 3 次点击内锁定目标点位并进入详情页；页面保持屏幕常亮，自动静音循环播放短片段，外部下方控制条可切换 `0.5x` 慢放或一键横屏全屏查看完整画面与原视频字幕。

### CUJ 2: 回合残局单手 2–3 秒定格确认准星

*   **Given**: 回合进入残局，玩家只有单手空隙与 2–3 秒时间确认站位后的准星瞄点；当前点位已通过 PC 工具或编辑器固化了 `aim.jpg` 瞄点定格图及聚焦坐标。
*   **When**: 玩家在支架上单指点击目标点位进入详情页，随即点击视频外部下方的“定格瞄点”大按钮。
*   **Then**: 画面零延迟切换至高清 `aim.jpg` 并以预设参照物聚焦点为中心放大 2 倍，隐藏干扰控件且不依赖视频重新解码寻帧；玩家再次点击即可恢复 `1x` 继续循环播放，或直接双击画面任意位置单手放大查看细节。

### CUJ 3: PC 端批量切分长合集并同步进手机

*   **Given**: 玩家在 Windows 电脑上下载了一条 5–15 分钟的 B 站教学合集视频（如 `30106520206-1-192.mp4`），电脑与 vivo 手机连接在同一家庭 Wi-Fi 下，且本机已配置可用 `ffmpeg` 路径。
*   **When**: 玩家启动 PC 本地切片工具加载该视频，连续标记多个点位的 `[起点, 瞄点帧, 终点]` 与基础信息并点击一键打包；工具重编码生成静音 MP4、抽出 `aim.jpg`、打包 `zval_pack.zip` 并在页面展示局域网物理网卡下载二维码；玩家用 vivo 系统自带相机/浏览器扫码下载该压缩包，点击系统弹窗中的“用 Zval 打开”。
*   **Then**: Zval 直接接管该文件流（通过 ZIP 文件头魔数校验，不依赖扩展名），校验路径安全性后按 UUID 增量合并入库，弹出清晰导入统计（新增/更新/跳过/失败条数），新点位立即出现在首页且删除下载目录原包不影响播放。

### CUJ 4: 手机端脱离电脑临时录入单条点位

*   **Given**: 玩家在手机相册中已用系统自带裁剪功能截好一段 8 秒短片，或保存了 1–3 张攻略截图（站位/瞄点/落点）。
*   **When**: 玩家在首页点击 `+ 录入点位`（自动预填当前对局锁定的地图与英雄），选择该短片或 1–3 张截图，点选技能与阵营（零打字），可选在小地图上标出单点落点（或墙类起点+终点）与站位点，并填写一句简短口诀后保存。
*   **Then**: 应用零转码直接将媒体拷贝至应用私有目录并生成封面缩略图，写入 Room 数据库；玩家事后删除手机相册原文件后，Zval 内仍可离线正常查阅该点位。

### CUJ 5: 微信/互传分享点位包给真我手机并防止数据丢失

*   **Given**: 作者已整理好一批点位，通过设置页或详情页导出了自包含 `.zip` 点位包，经微信/QQ 或 vivo-真我互传联盟发给使用真我（realme）手机的弟弟（弟弟手机中已有部分自己的私房点位，且可能尚未联网刷新最新游戏数据）。
*   **When**: 弟弟在微信中打开该 `.zip`（即使文件名被改为 `.zip.1` 或通用二进制类型）选择“用 Zval 打开”，或保存到手机后通过 Zval 设置页导入并保持默认的“已存在 UUID 保留本地（跳过）”策略。
*   **Then**: Zval 仅增量新增弟弟库中缺失的点位，不覆盖其原有私房点位；即使包内包含弟弟本地尚未同步的新英雄 UUID，也不会触发数据库外键崩溃，而是安全入库并提示在设置页刷新游戏数据；后续开发机使用同一固定签名密钥更新 APK 时，两台手机均可无损覆盖安装，不清空任何点位。

## Technical Plan (Architecture)

### 1. 系统总体拓扑与数据流

仓库 `Zval/` 统一托管三部分：**共享单一事实源（`shared/`）**、**PC 端本地批量切片工具（`tools/pc_clipper/`）**、**原生 Android 应用（`app/`）**。PC 端与 Android 端无直接长连接 RPC，全部通过标准自包含 `.zip` 点位包（`schemaVersion = 2`）与预构建的 `valorant_snapshot` 资产解耦交互。

```text
                valorant-api.com (zh-CN + en-US)
                              │ (开发期脚本离线抓取 / 设置页手动刷新)
                              ▼
             ┌─────────────────────────────────┐
             │       shared/ (单一事实源)        │
             │  - valorant_snapshot/ (WebP+JSON)│
             │  - presets.json (区域/动作预设)    │
             │  - schema_v2 契约定义             │
             └───────────┬────────────┬────────┘
                         │ 直接读取     │ 打包进 assets/
                         ▼            ▼
┌─────────────────────────────────┐  ┌─────────────────────────────────────┐
│ tools/pc_clipper/ (PC 本地工坊)  │  │ app/ (Android 原生 APK, minSdk=26)  │
│ - Python 标准库 HTTP Server      │  │ - Jetpack Compose + Material 3 Dark │
│ - 单页 HTML/JS (时间轴/小地图标点)│  │ - Room (逻辑外键 + @Upsert) + DataStore│
│ - 本机 ffmpeg 重编码 + 抽 aim.jpg│  │ - 单实例共享 ExoPlayer + Coil        │
│ - 物理网卡 IP 下载二维码          │  │ - ACTION_VIEW / SAF 魔数校验导入     │
└────────────────┬────────────────┘  └──────────────────▲──────────────────┘
                 │ 生成 zval_pack.zip                   │ 系统下载“用 Zval 打开”
                 │ (局域网二维码 / 微信 / 互传联盟)       │ 或设置页 SAF 选择
                 └──────────────────────────────────────┘
```

---

### 2. 单一事实源与数据契约（`shared/`）

#### 2.1 游戏基础数据快照构建（`scripts/fetch_valorant_assets.py`）
开发期运行一次 Python 脚本，生成 `shared/valorant_snapshot/` 并同步复制到 `app/src/main/assets/valorant_snapshot/`（PC 工具与 Android App 共享完全一致的 UUID、技能 ID 与坐标基准）：

1. **英雄与技能双语合并**：
   - 同时请求 `/v1/agents?isPlayableCharacter=true&language=zh-CN` 与 `language=en-US`（不带 `isPlayableCharacter=true` 会混入重复非可玩条目），按 `uuid` 合并出 `displayName`（中文）与 `englishName`（英文，允许可空兜底）。
   - `abilities` 表主键固定为 `<agentUuid>_<slot>`。接口实测存在第 5 种槽位 `Passive`（部分英雄 `displayIcon = null`），数据模型必须显式容忍 `Passive` 及空图标，UI 筛选默认展示主动槽位（`Grenade` / `Ability1` / `Ability2` / `Ultimate`，附默认键位提示 `C / Q / E / X`）+ 每个英雄自带的虚拟槽位 `<agentUuid>_GENERIC`（“通用 / 非技能”）。
2. **标准爆破地图过滤与 `callouts` 预投影**：
   - 同时请求 `/v1/maps?language=zh-CN` 与 `language=en-US`，按 `tacticalDescription.isNotBlank() && displayIcon != null && xMultiplier != 0.0` 过滤（排除 7 张无小地图的训练/乱斗图与 5 张坐标参数全 0 的死斗图，保留 13 张标准爆破地图）。
   - 脚本期直接完成 `callouts` 的 Unreal 世界坐标到小地图 `[0f, 1f]` 归一化投影（**必须交换 X/Y 轴**）：
     - `normX = location.y * xMultiplier + xScalarToAdd`
     - `normY = location.x * yMultiplier + yScalarToAdd`
   - 支持读取仓库内人工维护的 `shared/callout_overrides.json` 覆盖生硬翻译（补齐国服常用黑话），并将最终 2D 归一化地名数组写入 `maps.json` 的 `callouts` 字段。Android 端与 PC 端仅消费预计算好的 `[0f, 1f]` 坐标，不在运行期重复执行投影公式。
3. **静态资源体积控制与零启动拷贝**：
   - 英雄头像与技能图标统一压缩为 `256×256` WebP，小地图底图压缩为 `1536×1536` WebP，整体快照包体积控制在 `10MB` 以内。
   - Android 端首次冷启动仅将轻量的 JSON 元数据写入 Room，图片路径直接指向 `file:///android_asset/valorant_snapshot/...`（零首次启动拷贝）；仅当设置页手动联网刷新成功并校验完新图片后，才写入 `filesDir/game_assets/` 并原子切换 Room 路径。

#### 2.2 统一 `.zip` 点位包与 `manifest.json`（`schemaVersion = 2`）
PC 导出、Android 导出、微信转发与全量备份全部复用同一格式：

```text
zval_pack_20261218_1200.zip
├── manifest.json
└── media/
    └── <lineupUuid>/
        ├── clip.mp4          # VIDEO 模式：静音短循环 H.264 MP4
        ├── aim.jpg           # VIDEO 模式必选：高清瞄点定格静帧（兼大卡片封面）
        └── img_1.png|jpg     # IMAGES 模式：1–3 张高分静态图
```

`manifest.json` 关键字段契约（双端反序列化必须开启 `ignoreUnknownKeys = true` 与合理默认值实现前向兼容）：

```json
{
  "schemaVersion": 2,
  "snapshotRevision": "2026-12-18",
  "exportedAt": 1765972800000,
  "appVersion": "1.0.0",
  "scope": "MAP_ASCENT",
  "lineups": [
    {
      "uuid": "550e8400-e29b-41d4-a716-446655440000",
      "title": "A大 → 中路+A点双封毒幕",
      "mapUuid": "7eaecc1b-4337-bbf6-6ab9-04b8f06b3319",
      "agentUuid": "707eab51-4836-f488-046a-cda6bf494859",
      "abilityId": "707eab51-4836-f488-046a-cda6bf494859_Ability2",
      "side": "ATTACK",
      "areaTag": "A点",
      "actionTags": ["站投", "左键"],
      "note": "准星贴屋檐左上角裂缝",
      "sourceUrl": "https://www.bilibili.com/video/BV...",
      "mediaType": "VIDEO",
      "mediaFiles": [
        { "file": "clip.mp4", "role": "CLIP" },
        { "file": "aim.jpg", "role": "AIM_FRAME" }
      ],
      "durationMs": 8200,
      "aimTimestampMs": 3600,
      "aimFocusX": 0.52,
      "aimFocusY": 0.44,
      "targetType": "WALL",
      "standX": 0.412,
      "standY": 0.785,
      "landX": 0.365,
      "landY": 0.520,
      "wallEndX": 0.540,
      "wallEndY": 0.310,
      "createdAt": 1765972000000,
      "updatedAt": 1765972000000
    }
  ]
}
```

关键字段不变量：
- `aimTimestampMs` 严格定义为**相对于最终导出 `clip.mp4` 起始帧的毫秒偏移**（`0 <= aimTimestampMs <= durationMs`），不记录原长视频时间轴位置。
- `aimFocusX / aimFocusY` 归一化到 `[0f, 1f]`，缺省为 `(0.5f, 0.5f)`，用于“定格瞄点 2x 放大”时锁定边缘参照物而不切出画外。
- `targetType` 为 `POINT`（单落点：`landX/Y`，可选站位 `standX/Y`）或 `WALL`（墙体线段：可选站位 `standX/Y` + 墙起点 `landX/Y` + 墙终点 `wallEndX/Y`），避免污染站位语义。
- 若遇到旧版包含已废弃 `GIF` 类型的包，导入器单条跳过并在结果报告中提示不支持，不导致整包崩溃。

---

### 3. PC 端本地批量切片与局域网分发工具（`tools/pc_clipper/`）

1. **运行架构（零外部语言与零 npm 依赖）**：
   - 使用 Python 标准库 `http.server`（`ThreadingHTTPServer` 绑定 `0.0.0.0:<port>`）提供本地单页 HTML/JS 界面与动态打包下载接口；内嵌轻量纯 JS 二维码绘制库（单文件内联），无需 `pip install` 或外网 CDN。
   - **本机 `ffmpeg` 探测与自检**：启动时依次扫描 `PATH`、本地配置文件 `clipper_config.json` 及常见 Windows 安装目录（如 FDM、Topaz、ACLOS 等）；界面顶部显示当前生效的 `ffmpeg.exe` 路径、版本与 `libx264` 编码器自检结果，并允许用户手动指定路径。
2. **一步到位批量录入界面**：
   - 左侧视频工作区：加载本地 5–15 分钟 MP4 合集，通过 HTML5 `<video>` 播放与键盘快捷键微调并标记 `[起点]`、`[瞄点帧]`、`[终点]`；停在瞄点帧时可直接在视频画面上点击锁定 `aimFocusX/Y`（显示十字聚焦预览框）。
   - 右侧元数据与大屏小地图工作区：直接读取 `shared/valorant_snapshot/` 与 `shared/presets.json`，提供地图/英雄/技能/阵营/动作胶囊点选，以及与 Android 端同坐标系的小地图画布（支持滚轮缩放、中文地名开关、鼠标点选站位 + 单点落点或墙起止点）。
   - 支持对同一条长视频连续添加多条待切队列，一键批量执行导出，并在面板中实时展示每条切片的 `ffmpeg` 退出码与 `stderr` 摘要。
3. **强制重编码与静态瞄点图基线**：
   - 针对实测 B 站样本 5 秒 GOP 与 `has_b_frames = 4` 特性，严禁使用 `-c copy`。每段切片固定使用：
     - `ffmpeg -y -ss <startSec> -i "<input>" -t <durationSec> -c:v libx264 -profile:v high -level 4.1 -pix_fmt yuv420p -g 15 -keyint_min 15 -sc_threshold 0 -crf 18 -movflags +faststart -an "<clip.mp4>"`
     - `ffmpeg -y -ss <aimOffsetSec> -i "<clip.mp4>" -frames:v 1 -q:v 2 "<aim.jpg>"`
   - 若单条片段输出大于 `10MB` 或超过 `30s`，工具给出体积提醒但不强行阻断。
4. **局域网下载二维码与多网卡过滤**：
   - 打包产出 `zval_pack_<timestamp>.zip`（写入本机 `exports/` 目录同时兼作备份）并计算 `SHA-256`。
   - 自动枚举本机所有活跃 IPv4 地址，默认优先选择常规物理局域网段（如 `192.168.x.x`），自动将网游加速器 TUN（`198.18.x.x`）、WSL/Hyper-V（`172.x.x.x`）、VirtualBox（`192.168.56.x`）与链路本地地址（`169.254.x.x`）降权放至下拉备选，并提示用户检查 Windows 防火墙“专用网络”放行状态。
   - 生成标准下载链接 `http://<selected-lan-ip>:<port>/download/<packId>.zip` 的二维码，手机使用系统自带相机或浏览器扫码下载即可。

---

### 4. Android 端架构设计与关键防踩坑机制（`app/`）

#### 4.1 Room 本地数据库与防毁库策略
保留 5 张表（`agents`、`abilities`、`maps`、`lineups`、`custom_tags`），相对原设计做 4 项硬加固：
- **`maps` 表**：新增 `calloutsJson: String` 存储预投影的 2D 中文地名数组；`englishName: String?` 设为可空。
- **`lineups` 表**：新增 `aimTimestampMs: Long?`、`aimFocusX: Float`（默认 `0.5f`）、`aimFocusY: Float`（默认 `0.5f`）、`targetType: String`（`POINT` / `WALL`）、`wallEndX: Float?`、`wallEndY: Float?`。
- **逻辑外键 + `@Upsert` 防级联清空**：`lineups` 对 `mapUuid / agentUuid / abilityId` 仅建普通索引（`@Index`），**严禁建立带 `onDelete = CASCADE` 的 SQLite 物理外键**；游戏数据初始化与设置页联网更新全部走 Room `@Upsert`（严禁 `@Insert(REPLACE)`，防止底层 `DELETE + INSERT` 触发破坏）。UI 层遇到本地暂缺的新英雄/新地图 UUID 时渲染占位提示（“未知英雄 · 请前往设置页更新游戏数据”），绝不崩溃。
- **迁移与标签唯一性**：`AppDatabase` 强制 `exportSchema = true` 并严禁 `fallbackToDestructiveMigration()`；`custom_tags` 在 `(category, label)` 建唯一索引，导入未知自定义标签时自动去重合并。

#### 4.2 `.zip` 接收通道与两遍流式增量导入
- **双入口打通**：
  1. `AndroidManifest.xml` 注册 `ACTION_VIEW` 与 `ACTION_SEND` Intent Filter（声明 `application/zip`、`application/x-zip-compressed`、`application/octet-stream`），支持手机浏览器下载完局域网 `.zip` 或微信收到弟弟发来的 `.zip`/`.zip.1` 后直接点击“用 Zval 打开”。
  2. 设置页保留 SAF `OpenDocument(arrayOf("*/*"))` 手动选文件，并在按钮旁附简短指引。
- **安全流式合并流水线**：
  1. 收到 `content://` URI 后，在后台 IO 协程中**立即拷贝至 `cacheDir/import_stage.zip`**（规避国产 ROM 迅速回收临时 URI 权限）。
  2. 读取文件前 4 字节校验 ZIP 魔数 `0x50 0x4B 0x03 04`（不依赖文件名后缀）。
  3. 使用 `ZipInputStream(stream, StandardCharsets.UTF_8)` 执行**两遍流式扫描**（避免 150MB 压缩包全量解压造成 3 倍瞬时磁盘放大）：
     - 第一遍仅读取 `manifest.json`，反序列化校验 `schemaVersion`（若高于当前支持版本则给出清晰提示），结合用户选择的冲突策略（默认`保留本地跳过` / `更新时间较新覆盖` / `强制覆盖`）筛出需写入的 UUID 白名单。
     - 第二遍逐项校验 Zip Slip（`canonicalPath.startsWith(stageDir.canonicalPath + File.separator)`），仅解压命中白名单的媒体文件至临时 staging 目录；单条媒体完整落盘后，在 Room 事务中更新记录并原子替换 `filesDir/media/<uuid>/`（失败时回滚旧目录，绝不先删旧媒体）。
  4. 结束后删除 `cacheDir` 临时文件，弹出统计摘要（新增 / 更新 / 跳过 / 失败），并将失败条目的 UUID 与异常写入环形诊断日志。

#### 4.3 播放引擎、残局定格 2x 与手势隔离
- **单实例共享 `ExoPlayer` Holder**：由应用级或单 Activity 级生命周期托管唯一 `ExoPlayer` 实例，详情页切换点位时复用实例调用 `setMediaItem` / `prepare`，离页立即 `stop()` + `clearMediaItems()`，规避国产中端机 `MediaCodec` 硬件解码器实例耗尽黑屏。
- **渲染容器与不遮字幕布局**：使用 `PlayerSurface(surfaceType = SURFACE_TYPE_TEXTURE_VIEW)`（或 XML 膨胀 `app:surface_type="texture_view"`）外包 `Modifier.clipToBounds()` 以支持平滑缩放平移；**竖屏状态下所有播放控制条（进度条、暂停、`0.5x/1.0x`、定格瞄点按钮、横屏按钮）严格布局于 16:9 视频画面外部下方**，确保不覆盖视频自带字幕。
- **零延迟“定格瞄点 2x”状态机**：
  - 点击底部“定格瞄点”大按钮 → 前景立刻零延迟叠加显示 `media/<uuid>/aim.jpg` 并以 `TransformOrigin(aimFocusX, aimFocusY)` 缩放到 `2.0f`（隐藏干扰控件，支持单指拖拽微调）；同时后台对 `ExoPlayer` 切换 `SeekParameters.EXACT`、`seekTo(aimTimestampMs)` 并 `pause()`。
  - 再次点击“恢复播放”或双击重置 → 收起 `aim.jpg` 覆盖层、缩放归 `1.0f`、切回 `SeekParameters.DEFAULT` 继续循环播放。
  - 视频态与 `IMAGES` 态均支持**单手双击以点击点为中心切换 `2.0f / 1.0f`**；`IMAGES`（1–3 图）以高上限尺寸（`2560px`）加载，使用自定义 `pointerInput(awaitEachGesture)` 在 `scale <= 1.05f` 时将单指横向滑动透传给 `HorizontalPager`，`scale > 1.05f` 时消费手势执行平移。
- **横屏全屏与屏幕常亮**：横屏按钮切至 `SCREEN_ORIENTATION_SENSOR_LANDSCAPE` 并挂 `BackHandler(enabled = isFullscreen)`，系统返回手势/返回键优先退出全屏回竖屏；`LookupScreen` 与 `DetailScreen` 通过 `DisposableEffect` 进页加 `FLAG_KEEP_SCREEN_ON`、离页清除。

#### 4.4 小地图 `MinimapCanvas` 与零转码手机端录入
- **归一化坐标双向逆变换**：`LookupScreen` 查阅与 `EditorScreen` 标点共用唯一 `MinimapCanvas` 组件，基于底图 `ContentScale.Fit` 实际渲染矩形 + 当前缩放和平移矩阵进行正向绘制与点击坐标逆变换，保证不同屏幕比例下零偏移。
- **缩放视觉与热区解耦**：支持 `1x–5x` 双指缩放平移；点位圆点半径、虚线/墙线线宽随缩放倍率反向约束（`baseSize / scale.coerceAtMost(2.5f)`）；同处多点位聚簇判定半径按屏幕物理 `24dp` 动态逆算为当前画布归一化距离（放大后自动拆散）；`callouts` 中文地名开关默认关闭（或仅显主区标），开启且 `scale >= 1.6f` 时渐显细分地名。
- **手机端零转码录入（`EditorScreen`）**：
  - 选视频通过 `PickVisualMedia`（无 GMS 国行机自动回退 `ACTION_OPEN_DOCUMENT`），直接拷贝已剪短片至 `filesDir/media/<uuid>/clip.mp4`，若时长超过 `30s` 或体积超过 `15MB` 给出温和提示；通过 `MediaMetadataRetriever` 一次性截取目标时间点静态帧生成 `aim.jpg` 落盘后立即释放。
  - 选 1–3 张截图（槽位提示：`站位图：拍脚下墙角` / `瞄点图：准星细节` / `落点图：技能生效点`），保留 PNG 或以 `JPEG quality >= 92`、长边上限 `2560px` 落盘，防止压缩伪影糊掉 1px 准星。
  - `sourceUrl` 失焦或点击打开前用正则提取 `https?://\S+`，兼容 B 站/抖音复制链接时自带的中文标题前缀。

#### 4.5 可观测性与固定签名保障
- **环形本地诊断日志**：写入 `filesDir/logs/zval_diag.log`（上限 `1MB` 轮转），记录设备型号/Android 版本、视频解码错误、`.zip` 导入逐条失败原因与游戏数据联网刷新状态码；设置页提供“导出/分享诊断日志”供跨机排障。
- **项目固定签名 Keystore**：Phase 0 生成独立发布签名 `zval-release.jks`（密钥配置放本地未入库的 `keystore.properties`），`app/build.gradle.kts` 统一使用该签名与递增 `versionCode`，确保 vivo 与真我手机后续版本均能无损覆盖安装。

---

### 5. Figma 4 屏前置设计规范（Opus 5.5 交接契约）

正式编码前先在 Figma 输出设计稿供作者确认视觉与桌面支架操作手感，交接需满足以下硬约束：
- **画布与人体工学**：逻辑画布 `390×844` dp（1dp = 1px），预留顶部状态栏与底部手势导航栏 Edge-to-Edge 安全区；按“40cm 桌面支架单指盲操”标准，主操作热区 `>= 48dp`，沿用暗黑高对比度战术色板（底色 `#0F1216`、卡片 `#1A1F26`、进攻红 `#FF4655`、防守青蓝 `#38BDF8`、落点/墙线金橙 `#F5A623`、站位翠绿 `#2ECC71`）。
- **必含 4 个主屏 + 7 个关键交互态**：
  1. `LookupScreen`：正常态（小地图视图 + 大卡片视图切换、技能带 `C/Q/E/X` 提示）、空列表引导态、底部地图/英雄选择 BottomSheet、同坐标多点位聚簇切换态。
  2. `DetailScreen`：竖屏视频态（**控制条位于视频外部下方**）、残局定格瞄点 2x 放大态、横屏全屏控制条态、1–3 张静态图分页态。
  3. `EditorScreen`：表单主视图（4 必填 + 4 可选）、小地图标点弹窗（含单点落点与墙线 3 锚点两套指引态）。
  4. `SettingsScreen`：导入导出/联网更新/备份提醒/诊断日志主视图 + `.zip` 导入冲突选择与统计结果弹窗。
- **资产边界**：功能图标须导出 SVG（供转 Android VectorDrawable）；英雄头像、技能图标与地图底图在 Figma 中仅作占位符，编码时动态读取 `assets/valorant_snapshot/`，严禁静态切图写死。

## Alternatives Considered

以下记录构思与架构阶段评估并排除的全部备选方案及明确拒绝理由：

### Alternative A: Flutter + 原生 Kotlin 桥接

*   **Pros**: 单套 Dart 代码具备跨 iOS / 桌面端潜力，UI 热重载快，且可直接使用已安装的 Flutter 开发插件。
*   **Cons**: 需要额外维护 Flutter SDK 与国内镜像环境；Flutter 生态在 Android 本地视频处理方面插件脆弱或停维，仍需编写原生 Kotlin 通道桥接 Media3，形成双语言与双构建链路维护成本。
*   **Reason for Rejection**: Rejected by author: 本项目仅面向两台安卓手机（vivo 与真我）自用，无 iOS 交付计划，不值得为跨平台框架承担双语言与桥接维护成本。

### Alternative B: 纯手机端 Web / PWA 应用

*   **Pros**: 无需安装 Android SDK 与打包 APK，发链接即可在手机浏览器打开，规避国产手机侧载安装拦截。
*   **Cons**: 国产安卓定制系统（OriginOS / realme UI）的清理机制容易回收浏览器大容量 IndexedDB/CacheStorage 离线视频缓存（~150MB）；浏览器全屏常亮、外置字幕防遮挡与多手势缩放控制不如原生组件稳定，也无法接收微信 `.zip` 的系统级“用 Zval 打开”事件。
*   **Reason for Rejection**: Rejected by author: 无法满足 100 条本地高清视频永久离线保存、稳定常亮与微信直接打开 `.zip` 互传的硬需求。

### Alternative C: 手机端内置 `Media3 Transformer` 长视频本地裁切

*   **Pros**: 脱离电脑时可以直接在手机 App 内对下载的 5–15 分钟长视频做双滑块截取并导出静音片段。
*   **Cons**: 实测样本视频含 `has_b_frames = 4` 与 5 秒固定关键帧间隔（GOP）；在 vivo 与真我手机上执行全量硬编重编码耗时久且切后台易被系统强杀（强保活需额外维护 Android 14+ 前台服务），开启快速裁剪优化又会保留 5 秒 GOP 导致详情页瞄点定格卡顿错位；手机小屏拉动双滑块从十几分钟合集中精确框选 8 秒片段操作体验极差。
*   **Reason for Rejection**: Rejected by author: 风险与工程复杂度过高，长合集批切统一收口到 PC 端 `ffmpeg` 工具，手机端改为零转码直接导入相册已剪短片或 1–3 张静态截图。

### Alternative D: Zval App 内置相机扫码 + OkHttp 局域网明文 HTTP 拉取

*   **Pros**: 手机打开 Zval 扫 PC 二维码后一步完成下载并导入，省去中间点击“用 Zval 打开”的一次交互。
*   **Cons**: 国行 vivo/真我无 GMS 无法使用 `GmsBarcodeScanner`，需引入 CameraX + 离线扫码库并申请相机权限；Android 9+ 默认阻断明文 HTTP 且 `network_security_config.xml` 不支持 `192.168.*.*` 通配符；未能顺带解决微信收到弟弟 `.zip` 文件后在沙盒中找不到文件的痛点。
*   **Reason for Rejection**: Rejected by author: 改用 PC 生成局域网下载链接二维码 + 手机系统自带相机/浏览器下载 + 点击“用 Zval 打开”（`ACTION_VIEW`）导入，实现零相机权限、零扫码库，并一并打通微信/QQ 转发 `.zip` 一键导入。

### Alternative E: 独立 `GIF` 媒体格式（`coil-gif`）

*   **Pros**: 兼容网上零散保存的 `.gif` 动图点位。
*   **Cons**: 实测 720p H.264 10 秒静音短视频仅约 `1.5MB`，远小于同清晰度 GIF；且 GIF 无法暂停、不支持 `0.5x` 慢放与精确瞄点定格，引入 `coil-gif` 还需按 Android 8/9+ 区分 `GifDecoder` 与 `AnimatedImageDecoder`。
*   **Reason for Rejection**: Rejected by author: 动态点位统一使用静音短 MP4 覆盖，减少多余媒体分支与解码依赖。

### Alternative F: 单文件 `lineups.json` 替代 Room + 取消 App 内联网刷新游戏数据

*   **Pros**: 约 100 条点位 JSON 仅几十 KB，可砍掉 5 张 Room 表、DAO、OkHttp 网络客户端与刷新状态机，导入导出数据结构完全同构。
*   **Cons**: 每次游戏更新新英雄或新地图都必须重新编译打包并给两台手机覆盖安装新 APK；后续若点位增长或需要复杂筛选索引、自定义标签去重与事务原子性，纯 JSON 文件并发写保护不如 Room 稳健。
*   **Reason for Rejection**: Rejected by author: 选择保留 Room（改用逻辑外键 + `@Upsert` 防刷新清库）与设置页手动联网更新游戏数据，换取新赛季无需重新打包 APK 的便利与更稳的本地事务保护。

### Alternative G: PC 端工具采用 Node.js 服务或纯命令行脚本，或拆分小地图标点回手机端补标

*   **Pros**: Node.js 前后端语言统一；纯命令行脚本代码量极少；若 PC 端不做小地图标点，小地图画布只需在 Android 端实现一份。
*   **Cons**: 引入 Node.js 会让仓库出现 Kotlin + Python + Node 三套运行环境；纯命令行无法停帧鼠标点击标定 `aimFocusX/Y`；PC 端不标小地图会导致一批 10 条点位传进手机后还需逐条在手机小屏二次打开编辑补标，削弱批量录入效率。
*   **Reason for Rejection**: Rejected by author: 确定采用 Python 标准库本地 HTTP 服务 + 单页 HTML 浏览器界面，且 PC 端复用 `shared/valorant_snapshot` 一步到位完成切片、瞄点聚焦与大屏小地图标点。

--------------------------------------------------------------------------------

## Non-Functional Requirements

*   **Security & Privacy**:
    *   **路径穿越与文件校验**：`.zip` 导入必须对每个条目执行 `Zip Slip` 规范路径校验（`canonicalPath` 强约束在临时解压根目录内）；文件格式校验只认文件流前 4 字节 ZIP 魔数 `0x50 0x4B 0x03 0x04`，不信任扩展名或 MIME。
    *   **局域网服务边界**：PC 端本地 HTTP 下载接口仅响应显式生成的 `packId` 白名单对应 `.zip` 文件，严禁暴露任意本地文件系统路径读取；服务随脚本关闭即停，不后台常驻。
    *   **密钥与隐私**：所有点位数据纯本地留存，不上传任何第三方服务器；发布签名 `zval-release.jks` 与 `keystore.properties` 加入 `.gitignore` 严禁提交到仓库。
*   **Performance & Latency**:
    *   **查阅与定格响应**：对局锁定后 3 秒 / 3 次点击内定位点位；残局点击“定格瞄点”直接切换已落盘的 `aim.jpg` 静帧，视觉响应控制在单帧级别（`< 50ms`），避免 `ExoPlayer` 解码寻帧黑屏。
    *   **内存与解码器资源**：全 App 严格复用单一共享 `ExoPlayer` 实例，杜绝列表快速切换导致国产中端机 `MediaCodec` 硬件解码器耗尽；列表封面统一读静态 `aim.jpg`，滚动期零视频解码开销。
    *   **存储与磁盘空间**：APK 内置离线快照总大小 `< 10MB`（WebP 压缩，直接读 `assets` 零首次拷贝）；100 条点位总占用约 `150MB`；`.zip` 导入采用两遍流式扫描，避免整包解压造成 3 倍瞬时磁盘空间放大。
*   **Rollout, Compatibility & Rollback**:
    *   **无损覆盖升级**：Phase 0 生成固定项目签名 Keystore，保证 vivo（OriginOS）与真我（realme UI）后续版本覆盖安装时不触发签名冲突、不清空 `filesDir` 私有数据。
    *   **数据库与协议前向兼容**：Room 启用 `exportSchema = true`，禁止 `fallbackToDestructiveMigration()`；`lineups` 采用逻辑外键 + `@Upsert`；`kotlinx.serialization` 开启 `ignoreUnknownKeys = true`，收到高于当前支持的 `schemaVersion` 时安全提示升级而非崩溃。
    *   **原子替换与可观测排障**：覆盖更新已有 UUID 点位时，新媒体必须先在临时目录解压校验完整并写入 Room 事务后，再原子切换正式媒体目录，失败时完整保留旧媒体；应用内维护 `1MB` 环形诊断日志（`zval_diag.log`），支持设置页导出用于双机远程排障。

--------------------------------------------------------------------------------

### Additional Resources

*   原始初步方案：[SPEC.md](file:///c:/Users/ZxtPc/Desktop/Zval/SPEC.md)
*   多视角头脑风暴综合简报：[concepts_brief.md](file:///c:/Users/ZxtPc/Desktop/Zval/concepts_brief.md)
*   实测 B 站参考视频样本：[30106520206-1-192.mp4](file:///c:/Users/ZxtPc/Desktop/Zval/30106520206-1-192.mp4)
*   游戏基础数据源：`https://valorant-api.com/v1/agents` 与 `https://valorant-api.com/v1/maps`

### Future Improvements

*   **常用/残局点位星标置顶**：对局高频必用点位支持一键置顶到列表最上方或小地图高亮标记。
*   **小地图进防 180° 旋转切换**：根据当前所选阵营（进攻/防守）自动或手动旋转小地图朝向，贴合游戏内小地图习惯。
*   **增量备份提醒与按地图分包导出优化**：记录距上次导出备份的新增点位条数，超过阈值在设置页柔和提示备份；支持按单张地图/单个英雄快捷分包，避免全量包超过聊天软件单文件限制。

--------------------------------------------------------------------------------

## Detailed Implementation Plan

本实施计划按单一依赖顺序覆盖全部前置准备、Figma 设计交接、共享契约、PC 端本地切片工坊、Android 原生应用与双端测试文件。所有路径均相对于项目根目录 `Zval/`。

### 执行前硬置依赖（Phase 0 准备，先于代码编写）
1. **安装本机 Android 工具链**：本机当前仅有 `JDK 21`（无 `ANDROID_HOME`、`adb` 与 Android Studio）。需先安装 Android Studio / Android SDK（`Platform 35`、`Build-Tools 35.x`、`platform-tools`）并验证 JDK 17/21 与 AGP 8.x 兼容矩阵。
2. **生成并本地备份固定签名 Keystore**：在项目目录外或被 `.gitignore` 排除的 `keystore/zval-release.jks` 中生成唯一签名，配套创建未入库的 `keystore.properties`；严禁使用默认临时 `debug.keystore` 分发给真我手机。
3. **完成 Figma 4 屏前置设计定稿**：按 Technical Plan 第 5 节规范在 Figma 输出 `390×844` dp 的 4 个主屏 + 7 个关键态与暗黑 Design Tokens，作者确认视觉与 40cm 桌面支架盲操热区后再启动 Android UI（`ui/`）编写。

---

### Target Files to Create/Modify

#### 一、工程骨架、构建配置与共享契约（`shared/` & 根目录）

##### 1. `.gitignore`（Create）
*   **Type / Scope**: Git 忽略规则
*   **Proposed Changes**: 忽略 Android 构建产物（`.gradle/`、`build/`、`local.properties`）、签名隐私文件（`keystore/`、`keystore.properties`）、PC 切片运行缓存与导出品（`tools/pc_clipper/exports/`、`tools/pc_clipper/clipper_config.json`、`*.mp4` 临时测试素材）、以及 Python `__pycache__/`。确保签名密钥与大视频不误入仓库。

##### 2. `settings.gradle.kts` & `build.gradle.kts` & `gradle/libs.versions.toml`（Create）
*   **Type / Scope**: Gradle 构建与版本目录
*   **Proposed Changes**: 在 `settings.gradle.kts` 配置国内可用镜像源（阿里云 Maven / 腾讯云镜像优先 + 官方源兜底）解决国内依赖拉取超时；在 `gradle/libs.versions.toml` 集中锁定 Kotlin、AGP、Compose BOM、Material 3、Navigation Compose、Room（含 KSP）、Media3（仅 `media3-exoplayer`、`media3-ui-compose`、`media3-common`，**不引入 `media3-transformer`**）、Coil（不含 `coil-gif`）、OkHttp、`kotlinx-serialization-json`、DataStore 与 JUnit/Coroutines Test 版本。

##### 3. `app/build.gradle.kts`（Create）
*   **Type / Scope**: Android 应用模块构建配置
*   **Proposed Changes**: 设置 `namespace = "com.zval.lineups"`、`minSdk = 26`、`targetSdk = 35`、`versionCode = 1`、`versionName = "1.0.0"`；接入 `signingConfigs` 读取本地 `keystore.properties`（供 `release` 及统一签名测试包使用）；在 `ksp` 中配置 `room.schemaLocation = "$projectDir/schemas"` 强制开启 Room Schema 导出；开启 `kotlinx.serialization` 插件与 Compose 编译器。

##### 4. `shared/presets.json`（Create）
*   **Type / Scope**: 双端共享标签预设单源
*   **Proposed Changes**: 定义标准区域预设（`["A点", "B点", "C点", "中路", "回防", "残局"]`）与投掷动作胶囊预设（`["站投", "跳投", "跑投", "蹲投", "左键", "右键", "1格蓄力", "2格蓄力", "满蓄力", "反弹"]`），同时供 PC 端 `pc_clipper` 与 Android `assets/valorant_snapshot/presets.json` 读取，防止双端词条拼写不一致。

##### 5. `shared/callout_overrides.json`（Create）
*   **Type / Scope**: 国服小地图中文地名校正词典
*   **Proposed Changes**: 以 `mapUuid -> regionName(原译) -> displayLabel(国服俗称)` 映射修正 `valorant-api.com` 生硬翻译，允许为空对象并随需增量补全。

##### 6. `shared/schema_v2.md`（Create）
*   **Type / Scope**: 跨端 `manifest.json` 契约文档
*   **Proposed Changes**: 精确定义 `schemaVersion = 2` 所有必填/可选字段类型、枚举值（`Side`、`MediaType=VIDEO|IMAGES`、`TargetType=POINT|WALL`、`MediaRole=CLIP|AIM_FRAME|STAND|AIM|LAND`）、归一化坐标 `[0f, 1f]` 规则与旧包兼容约定，作为 PC Python 打包器与 Android Kotlin 序列化类的唯一契约基准。

##### 7. `scripts/fetch_valorant_assets.py`（Create）
*   **Type / Scope**: Python 离线快照构建脚本
*   **Proposed Changes**: 双请求 `valorant-api.com` 的 `zh-CN` 与 `en-US`（`/v1/agents?isPlayableCharacter=true` 与 `/v1/maps`），按 `uuid` 合并中英文名；兼容 `Passive` 槽位与空图标，并为每个英雄附加虚拟槽位 `<agentUuid>_GENERIC` 及默认键位映射（`Grenade->C`、`Ability1->Q`、`Ability2->E`、`Ultimate->X`）；按 `tacticalDescription.isNotBlank() && displayIcon != null && xMultiplier != 0.0` 过滤出标准爆破地图；按交换轴公式 `normX = location.y * xMultiplier + xScalarToAdd`、`normY = location.x * yMultiplier + yScalarToAdd` 预计算 `callouts` 并应用 `callout_overrides.json`；使用 Pillow 将图标压为 `256×256` WebP、小地图压为 `1536×1536` WebP（总包 `< 10MB`），输出到 `shared/valorant_snapshot/` 并同步复制到 `app/src/main/assets/valorant_snapshot/`（含 `presets.json`）。

---

#### 二、PC 端本地批量切片与局域网分发工具（`tools/pc_clipper/`）

##### 8. `tools/pc_clipper/ffmpeg_locator.py`（Create）
*   **Type / Scope**: Python 本机 `ffmpeg` 探测与自检模块
*   **Proposed Changes**: 实现 `locate_ffmpeg(config_path)`，依次检索 `clipper_config.json`、系统 `PATH` 以及常见 Windows 第三方目录（如 FDM、Topaz、ACLOS）；提供 `probe_capabilities(ffmpeg_path)` 验证 `libx264` 编码器可用性与版本号，避免裸调 `"ffmpeg"` 报 `ENOENT`。

##### 9. `tools/pc_clipper/clipper_core.py`（Create）
*   **Type / Scope**: Python 批切重编码与 `.zip` 打包核心引擎
*   **Proposed Changes**:
    *   `export_clip(ffmpeg_path, input_path, start_sec, duration_sec, aim_offset_sec, out_dir)`：强制重编码（`-c:v libx264 -profile:v high -level 4.1 -pix_fmt yuv420p -g 15 -keyint_min 15 -sc_threshold 0 -crf 18 -movflags +faststart -an`）并从导出切片中精抽 `aim.jpg`（`-frames:v 1 -q:v 2`），记录退出码与 `stderr` 摘要；超 `10MB` 或 `30s` 返回告警标记。
    *   `build_zip_pack(items, snapshot_revision, exports_dir)`：校验所有坐标与字段合法性，生成符合 `schemaVersion = 2` 的 UTF-8 `manifest.json` 与 `media/<uuid>/{clip.mp4, aim.jpg}` 压缩包，计算 `SHA-256` 并返回受控 `packId`。

##### 10. `tools/pc_clipper/lan_server.py`（Create）
*   **Type / Scope**: Python 标准库本地 HTTP 服务与网卡发现模块
*   **Proposed Changes**: 基于 `ThreadingHTTPServer` 监听 `0.0.0.0:<port>`（默认 `8765`，冲突自动顺延）；实现 `list_lan_ipv4()` 枚举物理网卡并自动将 `198.18.*`（加速器 TUN）、`172.*`（WSL/Docker）、`192.168.56.*`（VirtualBox）、`169.254.*` 降权置底；暴露以下路由：`/`（单页 HTML）、`/api/snapshot`（读取 `shared/valorant_snapshot` 与 `presets.json`）、`/api/video`（支持 `Range` 头供浏览器拖动本地长视频）、`/api/config/ffmpeg`、`/api/export`、`/download/<packId>.zip`（严格白名单映射 `exports/` 内已生成包，禁止路径穿越）。

##### 11. `tools/pc_clipper/static/index.html`（Create）
*   **Type / Scope**: 零外部依赖单页切片与大屏小地图标点前端
*   **Proposed Changes**: 单文件暗黑战术风界面（内联极简 JS 二维码绘制算法，零 CDN/npm 依赖）：包含本地视频路径选择与 `<video>` 播放器（快捷键打 `[起点 / 瞄点帧 / 终点]`、点击画面定 `aimFocusX/Y` 十字预览）、右侧地图/英雄/技能/阵营/口诀点选表单、支持滚轮缩放与 `callouts` 开关的大屏小地图标点画布（点单落点或墙起止点 + 可选站位）、待切队列管理、批量执行日志面板，以及物理网卡 IP 下拉切换 + 局域网 `.zip` 下载二维码展示区（附 Windows 专用网络防火墙放行提示）。

##### 12. `tools/pc_clipper/start_clipper.bat`（Create）
*   **Type / Scope**: Windows 一键启动入口
*   **Proposed Changes**: 严格遵守纯 ASCII 英文 `.bat` 规范（防 CP936 乱码截断），启动 `python lan_server.py` 并自动调用默认浏览器打开 `http://127.0.0.1:<port>/`。

---

#### 三、Android 端清单、数据层、媒体与传输层（`app/src/main/`）

##### 13. `app/src/main/AndroidManifest.xml`（Create）
*   **Type / Scope**: Android 应用清单与系统收包入口
*   **Proposed Changes**: 仅声明最小权限 `INTERNET` 与 `ACCESS_NETWORK_STATE`（**零相机权限、零旧版全盘存储权限**）；在 `MainActivity` 上注册 `ACTION_VIEW` 与 `ACTION_SEND` Intent Filter（支持 `content://` 与 `file://` 的 `application/zip`、`application/x-zip-compressed`、`application/octet-stream`），使手机浏览器下载完局域网 `.zip` 或微信收到 `.zip`/`.zip.1` 时可直接点击“用 Zval 打开”；声明 `FileProvider` 用于设置页分享诊断日志或导出 `.zip`。

##### 14. `app/src/main/java/com/zval/lineups/ZvalApp.kt` & `MainActivity.kt`（Create）
*   **Type / Scope**: 应用入口、依赖装配与 Intent 路由
*   **Proposed Changes**: `ZvalApp` 初始化 Room Database、DataStore、共享单实例 `SharedPlayerHolder`、环形日志器 `DiagLogger` 与各 Repository，触发异步首次冷启动离线快照导入（`SnapshotBootstrapper`）；`MainActivity` 启用 Edge-to-Edge 暗黑系统栏，捕获 `onCreate` 与 `onNewIntent` 中的外部 `.zip` URI 并通过状态流路由至导入确认弹窗，提供统一 Compose 导航宿主。

##### 15. `app/src/main/java/com/zval/lineups/model/DomainModels.kt` & `ZipManifest.kt`（Create）
*   **Type / Scope**: 领域枚举与 `schemaVersion = 2` 序列化契约
*   **Proposed Changes**: 定义 `Side`（`ATTACK/DEFENSE/ANY`）、`MediaType`（`VIDEO/IMAGES`）、`TargetType`（`POINT/WALL`）、`MediaRole`、`MapCallout`、`ImportConflictPolicy`、`ImportSummary`；在 `ZipManifest.kt` 定义 `@Serializable` 数据类与全局 `ZvalJson`（配置 `ignoreUnknownKeys = true`、`coerceInputValues = true`、`encodeDefaults = true`）。

##### 16. `app/src/main/java/com/zval/lineups/data/db/Entities.kt` & `Daos.kt` & `ZvalDatabase.kt`（Create）
*   **Type / Scope**: Room 持久化层（防毁库设计）
*   **Proposed Changes**:
    *   `Entities.kt`：定义 `AgentEntity`（`englishName: String?`）、`AbilityEntity`（`iconLocalPath: String?`、`keyHint: String?`）、`MapEntity`（新增 `calloutsJson: String`、`englishName: String?`）、`LineupEntity`（新增 `aimTimestampMs: Long?`、`aimFocusX: Float`、`aimFocusY: Float`、`targetType: String`、`wallEndX: Float?`、`wallEndY: Float?`，**对 `mapUuid/agentUuid/abilityId` 仅加 `@Index` 逻辑外键，严禁 `CASCADE` 物理外键**）、`CustomTagEntity`（`(category, label)` 建唯一索引）。
    *   `Daos.kt`：对 `agents / abilities / maps` 全部使用 **`@Upsert`**（禁止 `@Insert(REPLACE)`），对 `lineups` 提供按地图/英雄/阵营/技能/区域的 Flow 查询与事务更新。
    *   `ZvalDatabase.kt`：`@Database(version = 1, exportSchema = true)`，严禁配置 `fallbackToDestructiveMigration()`。

##### 17. `app/src/main/java/com/zval/lineups/data/prefs/ZvalPreferences.kt`（Create）
*   **Type / Scope**: Jetpack DataStore 偏好设置
*   **Proposed Changes**: 持久化上次锁定的 `selectedMapUuid` / `selectedAgentUuid`、屏幕常亮开关（默认 `true`）、小地图中文地名默认开关（默认 `false`）、游戏数据上次同步时间戳及 `snapshotRevision`、以及距上次全量备份后的点位变更计数。

##### 18. `app/src/main/java/com/zval/lineups/data/remote/ValorantApiService.kt` & `SnapshotRepository.kt`（Create）
*   **Type / Scope**: 离线快照加载与手动联网刷新服务
*   **Proposed Changes**:
    *   `SnapshotRepository` 首次启动读取 `assets/valorant_snapshot/` JSON 并 `@Upsert` 写入 Room，资源路径直接指向 `file:///android_asset/valorant_snapshot/...`（零首次拷贝）。
    *   `ValorantApiService`（OkHttp，15s 超时）支持设置页手动双语刷新 `zh-CN + en-US`，按与 Python 脚本完全一致的爆破图过滤与 X/Y 轴交换 `callouts` 规则解析；新图标先完整下载校验到临时目录再原子搬入 `filesDir/game_assets/` 并 `@Upsert` 更新 DB，任意失败完整回滚保留旧数据并记入诊断日志。

##### 19. `app/src/main/java/com/zval/lineups/data/media/MediaStorageManager.kt` & `SharedPlayerHolder.kt`（Create）
*   **Type / Scope**: 私有媒体存储（零转码）与单实例播放器管理
*   **Proposed Changes**:
    *   `MediaStorageManager`：管理 `filesDir/media/<uuid>/`；导入相册短片直接流式拷贝为 `clip.mp4`（超 `30s` 或 `15MB` 返回提示警告）并用 `MediaMetadataRetriever` 一次性抽取关键帧保存为 `aim.jpg` 后立即释放；导入 1–3 张截图保留 PNG 或以 `JPEG quality >= 92`、长边上限 `2560px` 落盘；删除点位同步递归删除目录；提供孤立目录扫描与总占用统计。
    *   `SharedPlayerHolder`：全 App 单例托管唯一 `ExoPlayer` 实例（`volume = 0f`、`REPEAT_MODE_ONE`），封装 `loadClip(file)`、`seekExactAndPause(ms)`（切 `SeekParameters.EXACT`）、`resumeLoop()`（恢复 `SeekParameters.DEFAULT`）、`setPlaybackSpeed(0.5f|1.0f)` 与 `stopAndClear()`，杜绝 `MediaCodec` 泄漏。

##### 20. `app/src/main/java/com/zval/lineups/data/transfer/ZipPackTransfer.kt` & `DiagLogger.kt`（Create）
*   **Type / Scope**: `.zip` 导入导出引擎与 1MB 环形诊断日志
*   **Proposed Changes**:
    *   `ZipPackTransfer`：导出支持全量 / 当前地图 / 当前英雄 / 单条点位（UTF-8 `ZipOutputStream`，超 `100MB` 返回分包提示）；导入实现 URI 即时拷贝至 `cacheDir` → 前 4 字节魔数 `50 4B 03 04` 校验 → `ZipInputStream(UTF-8)` 两遍流式扫描 → Zip Slip 路径规范校验 → 兼容忽略旧版 `GIF` 条目 → 命中项解压到临时 staging → 事务写入 Room（顺手合并未知 `custom_tags`）并原子替换媒体目录，输出 `ImportSummary`。
    *   `DiagLogger`：写入 `filesDir/logs/zval_diag.log`（超过 `1MB` 截断轮转），附带机型、Android 版本、导入跳过 UUID 与错误栈，供设置页一键导出分享。

---

#### 四、Android UI 层（由 Opus 5.5 严格对照定稿 Figma 4 屏实现，`app/src/main/java/com/zval/lineups/ui/`）

##### 21. `ui/theme/Theme.kt` & `Color.kt` & `Typography.kt`（Create）
*   **Type / Scope**: 暗黑高对比度战术主题与 Figma Design Tokens 映射
*   **Proposed Changes**: 精确落地 Figma 导出的暗黑战术色板（`#0F1216` / `#1A1F26` / `#FF4655` / `#38BDF8` / `#F5A623` / `#2ECC71`）、40cm 支架可读字号层级与 `>= 48dp` 触控热区常量。

##### 22. `ui/components/MinimapCanvas.kt`（Create）
*   **Type / Scope**: 查阅页与录入页唯一共用的小地图缩放/标点组件
*   **Proposed Changes**: 基于 `ContentScale.Fit` 实际渲染矩形与缩放平移变换矩阵实现 `[0f, 1f]` 双向坐标换算；支持 `1x–5x` 双指缩放平移；渲染普通单点（金圆点 + 点击展开翠绿站位虚线）与墙体线段（金橙实线连接 `land -> wallEnd` + 可选站位虚线）；Marker 半径/线宽与 `24dp` 聚簇点击热区随缩放解耦；`callouts` 中文地名在开关打开且 `scale >= 1.6f` 时渐显细粒度地名；支持编辑模式下的两类标点交互（点位模式：站位→落点；墙线模式：可选站位→墙起点→墙终点）。

##### 23. `ui/lookup/LookupScreen.kt` & `LookupViewModel.kt`（Create）
*   **Type / Scope**: 页面 1 — 对局查阅主页
*   **Proposed Changes**: `DisposableEffect` 管理 `FLAG_KEEP_SCREEN_ON`（离页清除）；顶部对局锁定栏（地图/英雄 BottomSheet 大图网格选择器）+ 阵营/技能（带 `C/Q/E/X` 提示）/区域筛选 + 小地图/大卡片双视图切换；小地图点击聚簇区域弹出底部多点位可滑预览卡；大卡片直接展示静态 `aim.jpg` 封面与动作标签胶囊；右下角 FAB 预填当前锁定地图/英雄进录入页。

##### 24. `ui/detail/DetailScreen.kt` & `DetailViewModel.kt`（Create）
*   **Type / Scope**: 页面 2 — 点位详情与残局定格页
*   **Proposed Changes**: 托管 `FLAG_KEEP_SCREEN_ON` 与 `SharedPlayerHolder` 播放状态；使用 `PlayerSurface(SURFACE_TYPE_TEXTURE_VIEW)` + `clipToBounds()`；**竖屏下播放控制条（进度条、暂停、`0.5x/1.0x`、定格瞄点 2x 按钮、横屏按钮）严格外置于视频下方不遮字幕**；实现“定格瞄点”零延迟切换高清 `aim.jpg` 并以 `TransformOrigin(aimFocusX, aimFocusY)` 放大 `2x` + 单手双击定点放大；`IMAGES` 模式以 `2560px` 上限加载并用自定义 `awaitEachGesture` 解决与 `HorizontalPager` 的滑动冲突；横屏全屏强制 `SCREEN_ORIENTATION_SENSOR_LANDSCAPE` 并挂 `BackHandler` 拦截返回优先退全屏；底部展示口诀、动作胶囊与经过正则 URL 清洗的“打开原视频”按钮；右上角菜单支持编辑、导出单条 `.zip`、删除二次确认。

##### 25. `ui/editor/EditorScreen.kt` & `EditorViewModel.kt`（Create）
*   **Type / Scope**: 页面 3 — 零转码点位录入与编辑页
*   **Proposed Changes**: 提供 `选相册短片`（`PickVisualMedia`，无 GMS 自动回退）与 `选 1–3 张截图`（带站位/瞄点/落点槽位引导文案）双入口；支持视频选择封面/瞄点时间点与点击预览图设 `aimFocusX/Y`；4 项必填全点选（地图、英雄、技能含通用、阵营）+ 4 项可选（区域、动作多选含自定义、调用 `MinimapCanvas` 标点弹窗、口诀与自动清洗 URL 的原视频链接）。

##### 26. `ui/settings/SettingsScreen.kt` & `SettingsViewModel.kt`（Create）
*   **Type / Scope**: 页面 4 — 数据互传、联网刷新与诊断设置页
*   **Proposed Changes**: `.zip` 导入（含微信收包两步操作提示 + SAF `*/*` 选择 + 冲突策略弹窗 + 导入统计报告）与导出（全量 / 地图 / 英雄）；游戏基础数据版本展示与“联网更新游戏数据”按钮；屏幕常亮开关与小地图地名默认开关；存储占用统计 + 清理孤立媒体文件；“一键备份至下载目录”与“导出诊断日志”按钮。

---

#### 五、文档更新与测试文件

##### 27. `SPEC.md`（Modify）
*   **Type / Scope**: 项目旧规格清理
*   **Proposed Changes**: 在正式设计文档批准后，将 `SPEC.md` 顶部标记为已由正式设计文档替代（或同步刷新为最新单源基线），消除与 `design_draft.md` 的历史漂移。

##### 28. `tools/pc_clipper/tests/test_clipper.py`（Create）
*   **Type / Scope**: PC 端 Python 自动化单元测试
*   **Proposed Changes**: 测试 `fetch_valorant_assets.py` 的爆破图过滤、`Passive` 空图标容忍与 X/Y 轴交换 `callouts` 投影数值（断言亚海悬城“树木”落在 `(0.398, 0.295)` 附近）；测试 `lan_server.py` 虚拟网卡降权排序与下载路由路径穿越拦截；测试 `clipper_core.py` 对样本视频 [30106520206-1-192.mp4](file:///c:/Users/ZxtPc/Desktop/Zval/30106520206-1-192.mp4) 的短 GOP 切片、`aim.jpg` 生成与 `schemaVersion = 2` ZIP 打包校验。

##### 29. `app/src/test/java/com/zval/lineups/`（Create）
*   **Type / Scope**: Android JVM 单元测试集
*   **Proposed Changes**:
    *   `ZipPackTransferTest.kt`：覆盖魔数校验（含 `.zip.1` 改名包）、Zip Slip 恶意路径拒绝、3 种 UUID 冲突合并策略、旧版 `GIF` 条目安全跳过、以及覆盖失败回滚保留旧媒体目录。
    *   `MinimapCoordTransformTest.kt`：验证不同屏幕宽高比及 `1x–5x` 缩放平移下，`[0f, 1f]` 正向绘制与逆变换点击坐标误差 `< 1e-4`，以及 `24dp` 聚簇半径随缩放缩小拆散逻辑。
    *   `SnapshotAndUrlParserTest.kt`：验证 `valorant-api.com` 模拟 JSON 解析（`Passive` 空图标、全零死斗图过滤、未知 `schemaVersion` 提示、B 站/抖音含中文前缀分享链接 URL 正则抽取）。

##### 30. `app/src/androidTest/java/com/zval/lineups/ZvalDatabaseMigrationTest.kt`（Create）
*   **Type / Scope**: Android 仪器测试（Room 数据库安全）
*   **Proposed Changes**: 验证 `@Upsert` 刷新 `agents / maps / abilities` 时**绝不级联删除已有 `lineups`**；验证导入包含本地尚未同步的未知 `agentUuid` 点位时入库不抛外键异常；验证 `custom_tags` 唯一索引去重。

---

### Verification Plan

*   **PC 端测试与构建验证**:
    *   运行 `python -m pytest tools/pc_clipper/tests/test_clipper.py` 全部通过。
    *   运行 `python scripts/fetch_valorant_assets.py` 校验 `assets/valorant_snapshot/` 生成 13 张标准爆破图与 30 名英雄，且总目录体积 `< 10MB`。
    *   实测用 `start_clipper.bat` 加载工作区样本 [30106520206-1-192.mp4](file:///c:/Users/ZxtPc/Desktop/Zval/30106520206-1-192.mp4)，批切 3 条点位（含 1 条蝰蛇毒幕墙三锚点 + 瞄点聚焦点），导出 `.zip` 并验证局域网二维码在手机端可下载。
*   **Android 编译、静态检查与单测**:
    *   编译签名包：`./gradlew assembleRelease`（使用固定 `zval-release.jks`）与 `./gradlew assembleDebug` 零报错。
    *   JVM 单元测试：`./gradlew testDebugUnitTest` 全部通过（重点覆盖 ZIP 安全与冲突策略、小地图逆变换、JSON 宽容解析与 URL 清洗）。
    *   静态检查：`./gradlew lintDebug` 无严重权限/内存泄漏/安全警告。
*   **双真机（vivo OriginOS + 真我 realme UI）手工回归验收**:
    1. **断网冷启动**：关闭 Wi-Fi 与流量首次打开 APK，确认全部中文英雄、技能（含 `C/Q/E/X`）、13 张小地图与内置中文地名立即可用。
    2. **PC 批切 → 手机系统扫码 → 用 Zval 打开**：在同 Wi-Fi 下用 vivo 系统相机扫描 PC 二维码下载 `.zip`，点击“用 Zval 打开”自动增量导入，确认无相机权限弹窗且删除下载目录原包后点位播放正常。
    3. **残局定格 2x 与字幕防遮挡**：点开切出的样本视频，核验竖屏控制条位于画面外部下方不遮字幕；点击“定格瞄点”在 `< 50ms` 内切换高清 `aim.jpg` 并以设定聚焦点 2x 放大；测试横屏全屏返回键优先退出全屏。
    4. **小地图缩放、墙线与聚簇**：双指缩放 `1x–5x` 验证地名在 `>= 1.6x` 渐显、墙类三锚点准确绘制、同包点多点位放大后可独立点中。
    5. **微信跨机互传（vivo → 真我）**：将全量/单图 `.zip` 经微信发给真我手机（含测试重命名为 `.zip.1`），验证真我端“用 Zval 打开”按默认跳过策略增量合并，不覆盖弟弟原有私房点位。
    6. **无损覆盖升级与防毁库**：递增 `versionCode` 用同一 `zval-release.jks` 重打 APK 直接覆盖安装到两台真机，确认已有 100 条级别点位、设置页手动联网刷新后的数据与私有媒体零丢失；测试设置页导出诊断日志可读。

--------------------------------------------------------------------------------

<!-- Provenance: Indicates initial structural drafting via EGM. -->

*Drafted with EGM*
