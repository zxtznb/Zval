# Zval — 无畏契约个人私房点位库设计文档

*   **Author:** zxt
*   **Status:** Approved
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
│ tools/pc_clipper/ (PC 本地切片工具)│  │ app/ (Android 原生 APK, minSdk=26)  │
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
   - 同时请求 `/v1/maps?language=zh-CN` 与 `language=en-US`，按 `tacticalDescription.isNotBlank() && displayIcon != null && xMultiplier != 0.0` 过滤（排除 9 张无小地图的训练/乱斗图与 5 张坐标参数全 0 的死斗图，保留 13 张标准爆破地图，共 27 张全量接口条目）。
   - 脚本期直接完成 `callouts` 的 Unreal 世界坐标到小地图 `[0f, 1f]` 归一化投影（**必须交换 X/Y 轴**）：
     - `normX = location.y * xMultiplier + xScalarToAdd`
     - `normY = location.x * yMultiplier + yScalarToAdd`
   - 支持读取仓库内人工维护的 `shared/callout_overrides.json`（键为 `mapUuid -> "<superRegion>::<regionName>"`，规避同图跨区同名冲突）覆盖生硬翻译，并将最终 2D 归一化地名数组写入 `maps.json` 的 `callouts` 字段。Android 端与 PC 端在渲染查阅期仅消费已落盘的 `[0f, 1f]` 归一化坐标，不在绘制链路中执行投影公式（仅 Android 设置页手动联网刷新地图入库时执行一次与构建脚本一致的预投影）。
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
- 导入器兼容 `schemaVersion in 1..2`（收到 `schemaVersion == 1` 时默认 `targetType = POINT`、`aimFocusX/Y = 0.5f`，若 `VIDEO` 缺少 `aim.jpg` 则自动用 `MediaMetadataRetriever` 抽取首帧补齐；遇到 `schemaVersion > 2` 时拒绝导入并提示升级 App）；若遇到旧版包含已废弃 `GIF` 类型的条目，单条跳过并在结果报告中提示不支持，不导致整包崩溃。

---

### 3. PC 端本地批量切片与局域网分发工具（`tools/pc_clipper/`）

1. **运行架构（零外部语言与零 npm 依赖）**：
   - 使用 Python 标准库 `http.server`（`ThreadingHTTPServer` 绑定 `0.0.0.0:<port>`）提供本地单页 HTML/JS 界面与动态打包下载接口；内嵌纯 JS 二维码生成模块（单文件内联），**`tools/pc_clipper/` 运行期零第三方依赖，无需 `pip install` 或外网 CDN**（仅开发期运行快照构建脚本 `scripts/fetch_valorant_assets.py` 与自动化测试需安装 `scripts/requirements-dev.txt` 中的 `pillow` 与 `pytest`）。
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
- **迁移与标签唯一性**：`ZvalDatabase` 强制 `exportSchema = true` 并严禁 `fallbackToDestructiveMigration()`；`custom_tags` 在 `(category, label)` 建唯一索引，导入未知自定义标签时自动去重合并。

#### 4.2 `.zip` 接收通道与两遍流式增量导入
- **双入口打通**：
  1. `AndroidManifest.xml` 注册 `ACTION_VIEW` 与 `ACTION_SEND` Intent Filter（声明 `application/zip`、`application/x-zip-compressed`、`application/octet-stream`），支持手机浏览器下载完局域网 `.zip` 或微信收到弟弟发来的 `.zip`/`.zip.1` 后直接点击“用 Zval 打开”。
  2. 设置页保留 SAF `OpenDocument(arrayOf("*/*"))` 手动选文件，并在按钮旁附简短指引。
- **安全流式合并流水线**：
  1. 收到 `content://` URI 后，在后台 IO 协程中**立即拷贝至 `cacheDir/import_stage.zip`**（规避国产 ROM 迅速回收临时 URI 权限）。
  2. 读取文件前 4 字节校验 ZIP 魔数 `0x50 0x4B 0x03 0x04`（不依赖文件名后缀）。
  3. 使用 `java.util.zip.ZipFile(stageFile, StandardCharsets.UTF_8)` 直接读取 Central Directory（避免对已落盘的 150MB 压缩包重复流式解压两遍及 `ZipInputStream` 下 `entry.size == -1` 的缺陷）：
     - 先精准读取 `manifest.json`，反序列化校验 `schemaVersion`（支持 `1..2`，高于 `2` 则拒绝并提示升级），结合用户选择的冲突策略（默认`保留本地跳过` / `更新时间较新覆盖` / `强制覆盖`）筛出需写入的 UUID 白名单。
     - 再逐项执行 Zip Slip 路径校验（`canonicalPath.startsWith(stageDir.canonicalPath + File.separator)`）与单文件解压字节上限校验，仅解压命中白名单的媒体文件至临时 staging 目录；单条媒体完整落盘后，在 Room 事务中更新记录，并通过三步备份替换协议更新 `filesDir/media/<uuid>/`（`target -> target.bak`、`staging -> target`、删除 `target.bak`；第二步失败则立即将 `target.bak` 还原为 `target`，绝不直接对非空目录调 `renameTo` 或提前删除旧媒体）。
  4. 结束后删除 `cacheDir` 临时文件，弹出统计摘要（新增 / 更新 / 跳过 / 失败），并将失败条目的 UUID 与异常写入环形诊断日志。

#### 4.3 播放引擎、残局定格 2x 与手势隔离
- **单实例共享 `ExoPlayer` Holder**：由应用级或单 Activity 级生命周期托管唯一 `ExoPlayer` 实例，详情页切换点位时复用实例调用 `setMediaItem` / `prepare`，离页立即 `stop()` + `clearMediaItems()`，规避国产中端机 `MediaCodec` 硬件解码器实例耗尽黑屏。
- **渲染容器与不遮字幕布局**：统一使用 Media3 `1.6.1+` 的 `PlayerSurface(player = player, surfaceType = SURFACE_TYPE_TEXTURE_VIEW, modifier = ...)`（配合 `@OptIn(UnstableApi::class)`、外层 16:9 `aspectRatio(16f / 9f)` 与 `Modifier.clipToBounds()`）支持平滑缩放平移；**竖屏状态下所有播放控制条（进度条、暂停、`0.5x/1.0x`、定格瞄点按钮、横屏按钮）严格布局于 16:9 视频画面外部下方**，确保不覆盖视频自带字幕。
- **零延迟“定格瞄点 2x”状态机**：
  - 点击底部“定格瞄点”大按钮 → 前景立刻切换叠加显示 `media/<uuid>/aim.jpg`（目标耗时 `< 50ms`，通过 `DiagLogger` 打点验证）并以 `TransformOrigin(aimFocusX, aimFocusY)` 缩放到 `2.0f`（隐藏干扰控件，支持单指拖拽微调）；同时后台对 `ExoPlayer` 切换 `SeekParameters.EXACT`、`seekTo(aimTimestampMs)` 并 `pause()`。
  - 再次点击“恢复播放”或双击重置 → 收起 `aim.jpg` 覆盖层、缩放归 `1.0f`、切回 `SeekParameters.DEFAULT` 继续循环播放。
  - 视频态与 `IMAGES` 态均支持**单手双击以点击点为中心切换 `2.0f / 1.0f`**；`IMAGES`（1–3 图）通过 Coil `ImageRequest.Builder(context).size(2560, 2560)` 显式指定高解码上限避免默认容器下采样导致 5x 放大发虚，并使用自定义 `pointerInput(awaitEachGesture)` 在 `scale <= 1.05f` 时将单指横向滑动透传给 `HorizontalPager`，`scale > 1.05f` 时消费手势执行平移。
- **横屏全屏与屏幕常亮**：横屏按钮切至 `SCREEN_ORIENTATION_SENSOR_LANDSCAPE` 并挂 `BackHandler(enabled = isFullscreen)`，系统返回手势/返回键优先退出全屏回竖屏；`LookupScreen` 与 `DetailScreen` 通过 `DisposableEffect` 进页加 `FLAG_KEEP_SCREEN_ON`、离页清除。

#### 4.4 小地图 `MinimapCanvas` 与零转码手机端录入
- **归一化坐标双向逆变换**：`LookupScreen` 查阅与 `EditorScreen` 标点共用唯一 `MinimapCanvas` 组件，基于底图 `ContentScale.Fit` 实际渲染矩形 + 当前缩放和平移矩阵进行正向绘制与点击坐标逆变换，保证不同屏幕比例下零偏移。
- **缩放视觉与热区解耦**：支持 `1x–5x` 双指缩放平移；点位圆点半径、虚线/墙线线宽随缩放倍率反向约束（`baseSize / scale.coerceAtMost(2.5f)`）；同处多点位聚簇判定半径按屏幕物理 `24dp` 动态逆算为当前画布归一化距离（放大后自动拆散）；`callouts` 中文地名开关默认关闭，开启后在 `scale < 1.6f` 时仅显示主区标（`isSiteAnchor == true`），`scale >= 1.6f` 时渐显全部细分地名。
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
- **必含 4 个主屏 + 8 个关键交互态**：
  1. `LookupScreen`：正常态（小地图视图 + 大卡片视图切换、技能带 `C/Q/E/X` 提示）、空列表引导态、底部地图/英雄选择 BottomSheet、同坐标多点位聚簇切换态（3 个非默认态）。
  2. `DetailScreen`：竖屏视频态（**控制条位于视频外部下方**）、残局定格瞄点 2x 放大态、横屏全屏控制条态、1–3 张静态图分页态（3 个非默认态）。
  3. `EditorScreen`：表单主视图（4 必填 + 4 可选）、小地图标点弹窗（含单点落点与墙线 3 锚点两套指引态，1 个非默认态）。
  4. `SettingsScreen`：导入导出/联网更新/全量备份/诊断日志主视图 + `.zip` 导入冲突选择与统计结果弹窗（1 个非默认态）。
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
    *   **存储与磁盘空间**：APK 内置离线快照总大小 `< 10MB`（WebP 压缩，直接读 `assets` 零首次拷贝）；100 条点位总占用约 `150MB`；`.zip` 导入落盘后通过 `ZipFile` 按白名单精准解压，避免整包解压造成 3 倍瞬时磁盘空间放大。
*   **Rollout, Compatibility & Rollback**:
    *   **无损覆盖升级**：Phase 0 生成固定项目签名 Keystore，保证 vivo（OriginOS）与真我（realme UI）后续版本覆盖安装时不触发签名冲突、不清空 `filesDir` 私有数据。
    *   **数据库与协议前向兼容**：Room 启用 `exportSchema = true`，禁止 `fallbackToDestructiveMigration()`；`lineups` 采用逻辑外键 + `@Upsert`；`kotlinx.serialization` 开启 `ignoreUnknownKeys = true`，收到高于当前支持的 `schemaVersion` 时安全提示升级而非崩溃。
    *   **原子替换与可观测排障**：覆盖更新已有 UUID 点位时，新媒体必须先在临时目录解压校验完整并写入 Room 事务后，再原子切换正式媒体目录，失败时完整保留旧媒体；应用内维护 `1MB` 环形诊断日志（`zval_diag.log`），支持设置页导出用于双机远程排障。

--------------------------------------------------------------------------------

### Additional Resources

*   原始初步方案：[SPEC.md](../../SPEC.md)
*   多视角头脑风暴综合简报：[concepts_brief.md](../../concepts_brief.md)
*   实测 B 站参考视频样本：[30106520206-1-192.mp4](../../30106520206-1-192.mp4)
*   游戏基础数据源：`https://valorant-api.com/v1/agents` 与 `https://valorant-api.com/v1/maps`

### Future Improvements

*   **常用/残局点位星标置顶**：对局高频必用点位支持一键置顶到列表最上方或小地图高亮标记。
*   **小地图进防 180° 旋转切换**：根据当前所选阵营（进攻/防守）自动或手动旋转小地图朝向，贴合游戏内小地图习惯。
*   **增量备份提醒与按地图分包导出优化**：记录距上次导出备份的新增点位条数，超过阈值在设置页柔和提示备份；支持按单张地图/单个英雄快捷分包，避免全量包超过聊天软件单文件限制。

--------------------------------------------------------------------------------

## Detailed Implementation Plan

本实施计划按自底向上的依赖顺序划分为 **Phase 0（前置环境）+ Phase 1–Phase 4（四个可独立构建与验收的增量阶段）**。所有路径均相对于项目根目录 `Zval/`；每一条目仅对应单个精确文件（或明确标注的生成产物目录 glob），可直接作为实施期写入白名单。

---

### 执行前硬性前置依赖（Phase 0，先于代码编写）

1. **安装本机 Android 工具链**：本机当前仅有 `JDK 21`（无 `ANDROID_HOME`、`adb` 与 Android Studio）。先安装 Android Studio / Android SDK（`Platform 35`、`Build-Tools 35.0.0`、`platform-tools`），配置环境变量 `ANDROID_HOME` 并核验 Gradle `8.11.1` + AGP `8.7.3` + JDK 17/21 构建兼容。
2. **生成固定发布签名密钥库**：生成固定发布签名密钥库 `keystore/zval-release.jks`（存放于项目目录外或被 `.gitignore` 排除），在仓库根目录创建未入库的 `keystore.properties`（键名固定为 `storeFile`、`storePassword`、`keyAlias`、`keyPassword`）；严禁使用默认临时 `debug.keystore` 打包安装至 vivo 或真我真机。
3. **准备开发期 Python 环境**：确认本机 Python `3.10+` 可用，安装开发期依赖 `pip install -r scripts/requirements-dev.txt`（仅含 `pillow` 与 `pytest`）；`tools/pc_clipper/` 运行期严格仅依赖 Python 标准库，不要求终端用户执行 `pip install`。
4. **完成 Figma 4 屏前置设计定稿（Phase 4 准入条件）**：按 Technical Plan 第 5 节规范在 Figma 输出 `390×844` dp 的 **4 个主屏 + 8 个关键交互态**、暗黑 Design Tokens 与功能图标 SVG，经作者确认 40cm 桌面支架盲操热区后再启动 Phase 4（Android Compose UI 编写）。

---

### Phase 1：共享契约、离线快照构建与快照单测

#### 跨端 `valorant_snapshot/` 目录与 JSON 契约（锁定）
`shared/valorant_snapshot/`（同步复制到 `app/src/main/assets/valorant_snapshot/`）目录树固定如下：
```text
valorant_snapshot/
├── meta.json                     # {"snapshotRevision":"YYYY-MM-DD","generatedAt":1765...,"agentCount":30,"mapCount":13}
├── agents.json                   # [{"uuid","displayName","englishName","iconRelPath","abilities":[{"id","slot","sortOrder","keyHint","displayName","iconRelPath"}]}]
├── maps.json                     # [{"uuid","displayName","englishName","minimapRelPath","callouts":[{"regionName","superRegion","superRegionName","displayLabel","normX","normY","isSiteAnchor"}]}]
├── presets.json                  # 从 shared/presets.json 同步复制
└── images/
    ├── agents/<agentUuid>.webp
    ├── abilities/<agentUuid>_<slot>.webp
    └── maps/<mapUuid>.webp
```

#### Target Files（Phase 1）

##### 1. `.gitignore`（Create）
*   **Type / Scope**: Git 忽略规则
*   **Proposed Changes**: 忽略 Android 构建产物（`.gradle/`、`build/`、`local.properties`）、签名隐私文件（`keystore/`、`keystore.properties`）、PC 工具运行时缓存与导出品（`tools/pc_clipper/exports/`、`tools/pc_clipper/clipper_config.json`、`*.mp4` 临时测试素材）、以及 Python `__pycache__/`、`.pytest_cache/`。

##### 2. `scripts/requirements-dev.txt`（Create）
*   **Type / Scope**: 开发期 Python 依赖清单
*   **Proposed Changes**: 锁定开发期资源抓取与测试依赖：`pillow>=10.0.0`、`pytest>=8.0.0`。

##### 3. `pytest.ini`（Create）
*   **Type / Scope**: Python 测试路径配置
*   **Proposed Changes**: 配置 `pythonpath = . tools/pc_clipper` 与 `testpaths = tools/pc_clipper/tests`，确保跨目录导入 `scripts/fetch_valorant_assets.py` 与 `tools/pc_clipper/*.py` 零 `ModuleNotFoundError`。

##### 4. `shared/presets.json`（Create）
*   **Type / Scope**: 双端共享标签预设单源
*   **Proposed Changes**: 定义标准区域预设（`["A点", "B点", "C点", "中路", "回防", "残局"]`）与投掷动作胶囊预设（`["站投", "跳投", "跑投", "蹲投", "左键", "右键", "1格蓄力", "2格蓄力", "满蓄力", "反弹"]`），供 `tools/pc_clipper/` 直接读取，并由 `scripts/fetch_valorant_assets.py` 同步复制至 `app/src/main/assets/valorant_snapshot/presets.json` 供 Android 端读取，防止双端词条拼写不一致。

##### 5. `shared/callout_overrides.json`（Create）
*   **Type / Scope**: 国服小地图中文地名校正词典
*   **Proposed Changes**: 采用复合主键 `mapUuid -> "<superRegion>::<regionName>" -> displayLabel`（例如 `"ECalloutSuperRegion::A::大道": "A大"`），彻底避免同图跨区同名（如 A/B 区 `大厅`、`大道`、`部署区` 与攻守 `重生点`）互相覆盖；初始内置亚海悬城示例映射，支持按需增量补全。

##### 6. `shared/schema_v2.md`（Create）
*   **Type / Scope**: 跨端数据契约规范（同时覆盖 `manifest.json` 与 `valorant_snapshot/`）
*   **Proposed Changes**: 精确定义 `schemaVersion = 2` 的 `manifest.json` 全部字段、默认值与枚举取值（`Side=ATTACK|DEFENSE|ANY`、`MediaType=VIDEO|IMAGES`、`TargetType=POINT|WALL`、`MediaRole=CLIP|AIM_FRAME|STAND|AIM|LAND`）、`schemaVersion in 1..2` 兼容规则，以及 `meta.json`、`agents.json`、`maps.json` 的精确 JSON 字段规范。

##### 7. `scripts/fetch_valorant_assets.py`（Create）
*   **Type / Scope**: Python 离线快照构建脚本
*   **Proposed Changes**: 双请求 `valorant-api.com` 的 `zh-CN` 与 `en-US`（`/v1/agents?isPlayableCharacter=true` 与 `/v1/maps`），按 `uuid` 合并中英文名（`en-US` 失败时允许降级 `englishName = None`）；过滤 `bool(agent.get("isPlayableCharacter")) and agent.get("abilities") is not None`；兼容 `Passive` 槽位与 `displayIcon is None`，按固定 `sortOrder` 排序（`Grenade=0/C`、`Ability1=1/Q`、`Ability2=2/E`、`Ultimate=3/X`、`GENERIC=4/None`、`Passive=5/None`），并为每名英雄附加虚拟槽位 `<agentUuid>_GENERIC`；地图按 `bool(tacticalDescription) and displayIcon is not None and xMultiplier != 0.0` 过滤标准爆破图；按交换轴公式 `normX = location["y"] * xMultiplier + xScalarToAdd`、`normY = location["x"] * yMultiplier + yScalarToAdd` 预计算 `callouts`，设置 `isSiteAnchor = (regionName == "部署区")` 并应用 `shared/callout_overrides.json`（键 `<superRegion>::<regionName>`）；使用 Pillow 压缩头像/技能为 `256×256` WebP、小地图为 `1536×1536` WebP（总包 `< 10MB`），写入 `shared/valorant_snapshot/` 并同步复制到 `app/src/main/assets/valorant_snapshot/`（含 `presets.json`）。

##### 8. `shared/valorant_snapshot/**`（Create - Generated）
*   **Type / Scope**: 生成目录白名单（PC 端直接消费）
*   **Proposed Changes**: 由 `scripts/fetch_valorant_assets.py` 生成的离线中文 JSON 与 WebP 图像资产。

##### 9. `app/src/main/assets/valorant_snapshot/**`（Create - Generated）
*   **Type / Scope**: 生成目录白名单（打包进 Android APK）
*   **Proposed Changes**: 与 `shared/valorant_snapshot/**` 完全同源的 APK 内置离线快照。

##### 10. `tools/pc_clipper/tests/test_snapshot.py`（Create）
*   **Type / Scope**: 快照解析与投影纯单元测试
*   **Proposed Changes**: 使用 Mock/样本 JSON 测试 `scripts/fetch_valorant_assets.py`：① 过滤 `isPlayableCharacter=false`（`abilities=None` 的 K/O）与非爆破图（无小地图及 `xMultiplier=0`）；② 容忍 `Passive` 空图标并验证 `sortOrder` 严格按 `C/Q/E/X/GENERIC/Passive` 排列；③ 断言亚海悬城“树木”交换轴投影结果与 `(0.398, 0.295)` 误差 `< 1e-3`，且全部 `callouts` 落在 `[0, 1]`；④ 验证 `callout_overrides.json` 对亚海悬城 A/B 区同名 `大道` 分别覆盖无冲突。

*   **Phase 1 Exit Gate**: `python -m pytest tools/pc_clipper/tests/test_snapshot.py` 全绿；执行 `python scripts/fetch_valorant_assets.py` 后校验 `shared/valorant_snapshot/` 与 `app/src/main/assets/valorant_snapshot/` 均包含 `>= 13` 张爆破图、`>= 30` 名英雄且总目录体积 `< 10MB`。

---

### Phase 2：PC 端本地批量切片工具与 PC 测试

#### PC 工具 HTTP API 契约与安全边界（锁定）
所有非 `/download/<packId>.zip` 路由必须校验 `client_address[0] in ("127.0.0.1", "::1")`，非本机回环请求一律返回 `403 Forbidden`：

| Method & Path | 访问范围 | Request | Response / 错误码 |
| :--- | :--- | :--- | :--- |
| `GET /` | 仅本机 | 无 | 返回 `static/index.html` |
| `GET /api/snapshot` | 仅本机 | 无 | 返回 `meta`、`agents`、`maps`、`presets`、本机 `ffmpeg` 状态与物理网卡候选列表 |
| `GET /api/snapshot/images/<relPath>` | 仅本机 | 路径白名单校验 | 返回 `shared/valorant_snapshot/images/` 下 WebP，越界返回 `403` |
| `POST /api/config/ffmpeg` | 仅本机 | `{"path":"..."}` | 探测并返回 `{"ok":bool,"version":"...","hasLibx264":bool}`，无效路径返回 `400` |
| `POST /api/video/register` | 仅本机 | `{"mode":"dialog"}`（调 `tkinter.filedialog`）或 `{"mode":"path","path":"..."}` | 注册会话 `videoId`，返回 `{"videoId","fileName","sizeBytes"}`，文件不存在返回 `400` |
| `GET /api/video?id=<videoId>` | 仅本机 | 支持 `Range: bytes=start-end` | 手写 `206 Partial Content` + `Content-Range` + `Accept-Ranges: bytes`；越界返回 `416`；静默捕获 `ConnectionAbortedError`/`BrokenPipeError` |
| `POST /api/export` | 仅本机 | `{"videoId","scope","items":[...]}` | 校验坐标与字段合法性，启动后台线程执行批切，立即返回 `202 {"jobId"}`；参数非法返回 `400` |
| `GET /api/export/<jobId>` | 仅本机 | 无 | 轮询返回 `{"status":"running|done|failed","logs":[{"uuid","exitCode","stderrTail","warnings"}],"packId","sha256","zipSizeBytes","downloadPath"}` |
| `GET /download/<packId>.zip` | 局域网放行 | 仅允许已注册 `packId` 白名单 | 流式返回 `exports/<packId>.zip` + `Content-Disposition`，未知 `packId` 返回 `404` |

#### Target Files（Phase 2）

##### 11. `tools/pc_clipper/ffmpeg_locator.py`（Create）
*   **Type / Scope**: Python 本机 `ffmpeg` 探测与能力自检模块
*   **Proposed Changes**: 实现 `locate_ffmpeg(config_path)`（依次检查 `clipper_config.json`、`PATH` 与常见 Windows 目录如 FDM/Topaz/ACLOS）与 `probe_capabilities(ffmpeg_path)`（执行 `-version` 与 `-encoders` 验证 `libx264` 存在）。

##### 12. `tools/pc_clipper/clipper_core.py`（Create）
*   **Type / Scope**: Python 批切与打包核心模块
*   **Proposed Changes**:
    *   `validate_lineup_item(item)`：校验坐标 `[0, 1]`、`WALL` 模式必须同时提供 `landX/Y` 与 `wallEndX/Y`、`0 <= aimOffsetSec <= durationSec`、`durationSec > 0`。
    *   `export_clip(...)`：禁用 `-c copy`，固定执行 `-y -ss <startSec> -i <input> -t <durationSec> -c:v libx264 -profile:v high -level 4.1 -pix_fmt yuv420p -g 15 -keyint_min 15 -sc_threshold 0 -crf 18 -movflags +faststart -an <clip.mp4>`，随后以 `-y -ss <aimOffsetSec> -i <clip.mp4> -frames:v 1 -q:v 2 <aim.jpg>` 精确抽取 `aim.jpg`；超过 `10MB` 或 `30s` 附加告警标记。
    *   `build_zip_pack(...)`：生成 UTF-8 `manifest.json`（`schemaVersion = 2`）与 `media/<uuid>/{clip.mp4, aim.jpg}` 压缩包，计算 `SHA-256` 并返回已登记下载白名单的 `packId`。

##### 13. `tools/pc_clipper/lan_server.py`（Create）
*   **Type / Scope**: Python 标准库本地 HTTP 服务与网卡发现模块
*   **Proposed Changes**: 基于 `ThreadingHTTPServer` 绑定 `0.0.0.0:<port>`（默认 `8765`，冲突顺延至 `8799`）；实现上表全部 9 条路由、本机回环守卫、Range 206 流式服务与后台异步批切任务池；通过解析 Windows `ipconfig` / `powershell Get-NetIPAddress` 实现 `list_lan_ipv4()` 并自动将 `198.18.*`、`172.*`、`192.168.56.*`、`169.254.*` 降权置底；在 `HTTPServer` 成功绑定真实端口后由 Python 自身调用 `webbrowser.open(f"http://127.0.0.1:{actual_port}/")`。

##### 14. `tools/pc_clipper/static/index.html`（Create）
*   **Type / Scope**: 零外部依赖单页切片与大屏小地图标点前端
*   **Proposed Changes**: 单文件暗黑战术风界面，内联纯 JS 二维码生成模块（零外部 CDN/npm 依赖）：包含本地视频选择（“选择视频文件”调 `POST /api/video/register` 弹窗或粘贴本地路径）与 `<video>` 播放器（快捷键打 `[起点 / 瞄点帧 / 终点]`、点击画面定 `aimFocusX/Y` 十字预览）、右侧地图/英雄/技能（按 `sortOrder` 与 `C/Q/E/X` 提示）/阵营/动作标签/口诀点选表单、支持滚轮缩放与 `callouts` 开关的大屏小地图标点画布（点单落点或墙三锚点）、待切队列管理、轮询 `/api/export/<jobId>` 的实时切片日志面板，以及物理网卡 IP 下拉切换 + 局域网 `.zip` 下载二维码区（附 Windows 专用网络防火墙放行提示）。

##### 15. `tools/pc_clipper/start_clipper.bat`（Create）
*   **Type / Scope**: Windows 一键启动入口
*   **Proposed Changes**: 纯 ASCII 英文 `.bat`（防 CP936 乱码截断），仅执行 `python "%~dp0lan_server.py"`（由 Python 绑好实际端口后自动拉起浏览器，避免阻塞与端口漂移）。

##### 16. `tools/pc_clipper/tests/test_clipper.py`（Create）
*   **Type / Scope**: PC 工具单元测试与样本集成测试
*   **Proposed Changes**:
    *   **纯单元测试**：① `ffmpeg_locator` 配置覆盖、`PATH` 命中与缺失 `libx264` 报错；② `clipper_core` 参数校验（坐标越界、`WALL` 缺终点、`aimOffsetSec` 越界、`>10MB/>30s` 告警）；③ `lan_server` 虚拟网卡降权排序、非本机 IP 访问控制路由返回 `403`、未知 `packId` 返回 `404`、下载路径穿越拦截、`Range 206` 合法切片与 `416` 越界。
    *   **样本集成测试（带 `@pytest.mark.skipif` 守卫，检测本机 `ffmpeg` 与样本存在时执行）**：使用样本视频 [30106520206-1-192.mp4](../../30106520206-1-192.mp4) 实测短 GOP 切片、`aim.jpg` 生成与 `schemaVersion = 2` `.zip` 结构校验。

*   **Phase 2 Exit Gate**: `python -m pytest tools/pc_clipper/tests/` 全部通过；运行 `tools/pc_clipper/start_clipper.bat` 加载样本视频可成功批切 3 条点位（含 1 条墙类三锚点）并在局域网下载链接下返回 `200 OK` 有效 `.zip`。

---

### Phase 3：Android 工程骨架、数据/媒体/传输层与 JVM/仪器测试

#### 锁定依赖与构建版本矩阵（`gradle/libs.versions.toml`）
*   Gradle Wrapper：`8.11.1` ｜ AGP：`8.7.3` ｜ Kotlin：`2.1.0` ｜ KSP：`2.1.0-1.0.29` ｜ `compileSdk = 35` ｜ `targetSdk = 35` ｜ `minSdk = 26` ｜ `jvmTarget = "17"`
*   Compose BOM：`2025.02.00` ｜ Navigation Compose：`2.8.7` ｜ Lifecycle Runtime/ViewModel Compose：`2.8.7`
*   Room（`room-runtime` / `room-ktx` / `room-compiler` / `room-testing`）：`2.6.1`
*   Media3（仅 `media3-exoplayer` / `media3-ui-compose` / `media3-common`，**不含 `media3-transformer`**）：`1.6.1`
*   Coil（锁定 Coil 2 坐标 `io.coil-kt:coil-compose`，**不含 `coil-gif`**）：`2.7.0`
*   OkHttp：`4.12.0` ｜ `kotlinx-serialization-json`：`1.7.3` ｜ DataStore Preferences：`1.1.2`
*   测试库：JUnit4 `4.13.2` ｜ `kotlinx-coroutines-test` `1.9.0` ｜ `androidx.test.ext:junit` `1.2.1` ｜ `androidx.test:runner` `1.6.2`

#### 完整 Room 5 表 Schema（`Entities.kt` 唯一基准，JSON 列均直接存 `String`，无隐式 `TypeConverters`）
1. **`agents`**: `uuid: String (PK)`, `displayName: String`, `englishName: String?`, `iconLocalPath: String`, `updatedAt: Long`
2. **`abilities`**: `id: String (PK, "<agentUuid>_<slot>")`, `agentUuid: String (@Index)`, `slot: String`, `sortOrder: Int (0..5)`, `keyHint: String? ("C"|"Q"|"E"|"X"|null)`, `displayName: String`, `iconLocalPath: String?`
3. **`maps`**: `uuid: String (PK)`, `displayName: String`, `englishName: String?`, `minimapLocalPath: String`, `calloutsJson: String (default "[]")`, `updatedAt: Long`
4. **`lineups`**（仅建普通 `@Index`：`mapUuid`, `agentUuid`, `abilityId`, `side`；**严禁 `CASCADE` 物理外键**）: `uuid: String (PK)`, `title: String (default "")`, `mapUuid: String`, `agentUuid: String`, `abilityId: String`, `side: String ("ATTACK"|"DEFENSE"|"ANY")`, `areaTag: String?`, `actionTagsJson: String (default "[]")`, `note: String (default "")`, `sourceUrl: String?`, `mediaType: String ("VIDEO"|"IMAGES")`, `mediaFilesJson: String (default "[]")`, `durationMs: Long?`, `aimTimestampMs: Long?`, `aimFocusX: Float (default 0.5f)`, `aimFocusY: Float (default 0.5f)`, `targetType: String (default "POINT")`, `standX: Float?`, `standY: Float?`, `landX: Float?`, `landY: Float?`, `wallEndX: Float?`, `wallEndY: Float?`, `createdAt: Long`, `updatedAt: Long`
5. **`custom_tags`**: `id: Long (PK autoGenerate)`, `category: String ("ACTION"|"AREA")`, `label: String`；唯一索引 `@Index(value = ["category", "label"], unique = true)`。

#### Target Files（Phase 3）

##### 17. `gradlew` & `gradlew.bat` & `gradle/wrapper/gradle-wrapper.properties` & `gradle/wrapper/gradle-wrapper.jar`（Create）
*   **Type / Scope**: Gradle Wrapper 脚本与配置（锁定 `gradle-8.11.1-bin.zip`）
*   **Proposed Changes**: 初始化标准 Gradle Wrapper，保证命令行 `./gradlew` 在 Windows 与 CI 环境下可执行。

##### 18. `gradle.properties`（Create）
*   **Type / Scope**: Gradle 构建属性
*   **Proposed Changes**: 启用 `android.useAndroidX=true`、`kotlin.code.style=official`、合理 JVM 堆内存 `org.gradle.jvmargs=-Xmx2048m`。

##### 19. `settings.gradle.kts`（Create）
*   **Type / Scope**: 工程与仓库源配置
*   **Proposed Changes**: 在 `pluginManagement` 与 `dependencyResolutionManagement` 中同时配置 `google()`、`mavenCentral()` 与国内镜像兜底（阿里云 Maven 置于官方源之后或按需启用，防止新版本 `media3-ui-compose:1.6.1` 因镜像同步延迟拉取失败），包含 `:app` 模块。

##### 20. `build.gradle.kts`（Create）
*   **Type / Scope**: 根构建脚本
*   **Proposed Changes**: 通过 `alias(libs.plugins.*)` 声明 AGP、Kotlin Android、Kotlin Compose、Kotlin Serialization 与 KSP 插件（`apply false`）。

##### 21. `gradle/libs.versions.toml`（Create）
*   **Type / Scope**: 锁定版本目录
*   **Proposed Changes**: 按上方“锁定依赖与构建版本矩阵”精确定义全部插件、库坐标与版本号。

##### 22. `app/build.gradle.kts`（Create）
*   **Type / Scope**: Android 应用模块构建脚本
*   **Proposed Changes**: 配置 `namespace = "com.zval.lineups"`、`compileSdk = 35`、`minSdk = 26`、`targetSdk = 35`、`versionCode = 1`、`versionName = "1.0.0"`、`jvmTarget = "17"`、`release { isMinifyEnabled = false }`；加载本地 `keystore.properties`（键名 `storeFile` / `storePassword` / `keyAlias` / `keyPassword`，缺失时仅允许 `assembleDebug` 回退，执行 `assembleRelease` 显式报错提醒配置密钥库）；在**文件顶层**声明 `ksp { arg("room.schemaLocation", "$projectDir/schemas") }`；为仪器测试添加 `sourceSets["androidTest"].assets.srcDir("$projectDir/schemas")`。

##### 23. `app/src/main/AndroidManifest.xml`（Create）
*   **Type / Scope**: Android 清单与系统收包入口
*   **Proposed Changes**: 仅声明 `INTERNET` 与 `ACCESS_NETWORK_STATE`（零相机权限、零旧版存储权限）；`MainActivity` 声明 `android:launchMode="singleTop"` 与 `android:configChanges="orientation|screenSize|screenLayout|smallestScreenSize|keyboardHidden"`；拆分两个独立 `<intent-filter>`：① `ACTION_VIEW`（声明 `content`/`file` scheme + `application/zip`、`application/x-zip-compressed` 及 `host="*"` 匹配 `.*\\.zip` / `.*\\.zip\\.[0-9]+`）；② `ACTION_SEND`（**严禁声明 scheme**，仅配 `mimeType`：`application/zip`、`application/x-zip-compressed`、`application/octet-stream`）；配置 `androidx.core.content.FileProvider` 指向 `@xml/file_paths`。

##### 24. `app/src/main/res/xml/file_paths.xml`（Create）
*   **Type / Scope**: FileProvider 共享目录白名单
*   **Proposed Changes**: 仅声明 `<files-path name="logs" path="logs/" />` 与 `<cache-path name="exports" path="exports/" />`，供设置页分享诊断日志或单条导出 `.zip`。

##### 25. `app/src/main/res/values/strings.xml`（Create）
*   **Type / Scope**: 应用基础文案资源
*   **Proposed Changes**: 定义 `app_name = Zval` 与基础静态系统标签。

##### 26. `app/src/main/res/values/themes.xml`（Create）
*   **Type / Scope**: 暗黑启动窗口主题
*   **Proposed Changes**: 配置 `android:windowBackground = #0F1216` 与深色状态栏/导航栏基色，防止冷启动白屏闪眼。

##### 27. `app/src/main/res/mipmap-*/*`（Create）
*   **Type / Scope**: 应用桌面自适应图标资源
*   **Proposed Changes**: 提供暗黑战术风 Adaptive Icon（前景/背景向量与各密度回退图标）。

##### 28. `app/src/main/java/com/zval/lineups/ZvalApp.kt`（Create）
*   **Type / Scope**: Application 入口
*   **Proposed Changes**: 初始化 `AppContainer` 单例并在应用级 `CoroutineScope(SupervisorJob() + Dispatchers.IO)` 触发 `container.snapshotRepository.bootstrapIfNeeded()` 完成首次冷启动离线快照导入。

##### 29. `app/src/main/java/com/zval/lineups/AppContainer.kt`（Create）
*   **Type / Scope**: 手工依赖装配容器（无 Hilt/Koin 额外复杂度）
*   **Proposed Changes**: 统一持有 `ZvalDatabase`、`ZvalPreferences`、`DiagLogger`、`SharedPlayerHolder`、`MediaStorageManager`、`ValorantApiService`、`SnapshotRepository`、`LineupRepository` 与 `ZipPackTransfer`。

##### 30. `app/src/main/java/com/zval/lineups/model/DomainModels.kt`（Create）
*   **Type / Scope**: 领域模型与枚举
*   **Proposed Changes**: 定义 `Side`、`MediaType`、`TargetType`、`MediaRole`、`MapCallout`（含 `regionName`, `superRegion`, `superRegionName`, `displayLabel`, `normX`, `normY`, `isSiteAnchor`）、`ImportConflictPolicy`、`ImportSummary`、`MediaWarning` 与 `LineupDisplayTitleFormatter`（标题为空时自动拼接 `<areaTag或地图名> · <技能名> · <首个动作标签>`）。

##### 31. `app/src/main/java/com/zval/lineups/model/ZipManifest.kt`（Create）
*   **Type / Scope**: `schemaVersion = 2` 跨端序列化契约
*   **Proposed Changes**: 定义 `@Serializable` 数据类（**所有枚举与可选集合字段均赋予显式默认值**，确保 `coerceInputValues = true` 对未知/空值安全回退）与全局 `ZvalJson`（`ignoreUnknownKeys = true`、`coerceInputValues = true`、`encodeDefaults = true`）。

##### 32. `app/src/main/java/com/zval/lineups/data/db/Entities.kt`（Create）
*   **Type / Scope**: Room 5 张实体定义
*   **Proposed Changes**: 严格按上方“完整 Room 5 表 Schema”定义 5 个 `@Entity` 类，全部采用逻辑外键普通索引，零 `CASCADE` 删除约束。

##### 33. `app/src/main/java/com/zval/lineups/data/db/Daos.kt`（Create）
*   **Type / Scope**: Room DAO 查询与写入接口
*   **Proposed Changes**: 对 `agents / abilities / maps` 全部使用 `@Upsert`；`AbilityDao` 按 `ORDER BY sortOrder ASC` 返回技能；`LineupDao.observeFiltered(mapUuid, agentUuid, side, abilityId, areaTag)` 锁定阵营筛选语义——当 `side` 为 `ATTACK` 或 `DEFENSE` 时 SQL 条件为 `side IN (:side, 'ANY')`，确保通用点位在攻防筛选下始终可见。

##### 34. `app/src/main/java/com/zval/lineups/data/db/ZvalDatabase.kt`（Create）
*   **Type / Scope**: Room 数据库实例
*   **Proposed Changes**: `@Database(entities = [...], version = 1, exportSchema = true)`，严禁配置 `fallbackToDestructiveMigration()`。

##### 35. `app/schemas/**`（Create - Generated）
*   **Type / Scope**: Room 导出 Schema 目录白名单
*   **Proposed Changes**: KSP 编译期自动生成的 `com.zval.lineups.data.db.ZvalDatabase/1.json`。

##### 36. `app/src/main/java/com/zval/lineups/data/prefs/ZvalPreferences.kt`（Create）
*   **Type / Scope**: Jetpack DataStore 偏好设置
*   **Proposed Changes**: 持久化 `selectedMapUuid`、`selectedAgentUuid`、`keepScreenOn`（默认 `true`）、`showMinimapCallouts`（默认 `false`）、`lastSyncTimestamp` 与 `snapshotRevision`。

##### 37. `app/src/main/java/com/zval/lineups/data/LineupRepository.kt`（Create）
*   **Type / Scope**: 点位领域仓库
*   **Proposed Changes**: 封装点位增删改查、删除点位同步清理 `filesDir/media/<uuid>/`、自定义标签去重写入，以及对 `sourceUrl` 的正则提取清洗（匹配 `https?://\S+`）。

##### 38. `app/src/main/java/com/zval/lineups/data/remote/ValorantApiService.kt`（Create）
*   **Type / Scope**: `valorant-api.com` 手动联网刷新客户端
*   **Proposed Changes**: OkHttp（15s 超时）双语请求 `/v1/agents?isPlayableCharacter=true&language=zh-CN`（及 `en-US`，`en-US` 失败时降级 `englishName = null` 不阻断刷新）与 `/v1/maps?language=zh-CN`（及 `en-US`）；DTO 强制过滤 `it.isPlayableCharacter && it.abilities != null`，按与 `scripts/fetch_valorant_assets.py` 一致的爆破图过滤与 X/Y 轴交换公式完成一次性预投影；下载新图缩放压为 WebP（`256×256` / `1536×1536`，API 30+ 用 `Bitmap.CompressFormat.WEBP_LOSSY`、API 26–29 回退 `WEBP`）写入带时间戳的版本目录 `filesDir/game_assets_<ts>/`，全部校验成功后再 `@Upsert` 更新 DB 路径并清理旧目录，失败时完整回滚并记入 `DiagLogger`。

##### 39. `app/src/main/java/com/zval/lineups/data/remote/SnapshotRepository.kt`（Create）
*   **Type / Scope**: 离线快照引导与刷新协调器
*   **Proposed Changes**: 实现 `bootstrapIfNeeded()`（仅当 Room 为空或内置 `snapshotRevision` 更新时读取 `assets/valorant_snapshot/*.json` 并 `@Upsert` 写入，图片路径直指 `file:///android_asset/valorant_snapshot/...` 零启动拷贝）与 `refreshFromNetwork()`（委托 `ValorantApiService` 执行）。

##### 40. `app/src/main/java/com/zval/lineups/data/media/MediaStorageManager.kt`（Create）
*   **Type / Scope**: 零转码私有媒体存储管理
*   **Proposed Changes**: 拷贝相册短片为 `clip.mp4`（超过 `30s` 或 `15MB` 返回 `MediaWarning`）；使用 `MediaMetadataRetriever` 按 **`try { getFrameAtTime(us, OPTION_CLOSEST) } finally { release() }`**（严禁 `.use {}`，兼容 API 26–28）一次性抽取 `aim.jpg`；拷贝 1–3 张截图保留 PNG 或以 `JPEG quality >= 92`、长边上限 `2560px` 落盘；提供三步目录替换工具 `replaceDirSafely(target, staging)`（`target -> target.bak`、`staging -> target`、删 `target.bak`，第二步失败立即还原 `target.bak`）、孤立目录扫描清理与存储统计。

##### 41. `app/src/main/java/com/zval/lineups/data/media/SharedPlayerHolder.kt`（Create）
*   **Type / Scope**: 单实例共享 `ExoPlayer` 托管器
*   **Proposed Changes**: 类级标注 `@OptIn(UnstableApi::class)`，全局维护单一 `ExoPlayer` 实例（`volume = 0f`、`REPEAT_MODE_ONE`），封装 `loadClip(file)`、`seekExactAndPause(ms)`（切 `SeekParameters.EXACT`）、`resumeLoop()`（恢复 `SeekParameters.DEFAULT`）、`setPlaybackSpeed(0.5f|1.0f)` 与 `stopAndClear()`。

##### 42. `app/src/main/java/com/zval/lineups/data/transfer/DiagLogger.kt`（Create）
*   **Type / Scope**: `1MB` 环形本地诊断日志
*   **Proposed Changes**: 线程安全写入 `filesDir/logs/zval_diag.log`（超过 `1MB` 保留末尾 `512KB` 轮转），记录设备型号、Android API 级别、定格瞄点切换耗时（ms）、解码错误、导入跳过 UUID 与联网刷新状态。

##### 43. `app/src/main/java/com/zval/lineups/data/transfer/ZipPackTransfer.kt`（Create）
*   **Type / Scope**: `.zip` 导入导出模块（纯 `File` 核心接口解耦，支持纯 JVM 单测）
*   **Proposed Changes**: 将核心打包/校验/解压逻辑抽为纯 `File` 方法（不依赖 `android.net.Uri`/`Context`），上层薄封装负责把外部 `content://` URI 即时拷贝至 `cacheDir/import_stage.zip`；校验文件头 4 字节魔数 `0x50 0x4B 0x03 0x04`；使用 `java.util.zip.ZipFile(stageFile, StandardCharsets.UTF_8)` 读取 `manifest.json`（兼容 `schemaVersion in 1..2`，`> 2` 拒绝提示升级；跳过旧版 `GIF` 条目；`v1` 缺 `aim.jpg` 时自动补抽首帧）；逐项执行 Zip Slip `canonicalPath` 与单文件字节上限校验，解压命中项至临时 staging 目录，Room 事务入库并同步去重合并未知 `custom_tags`，调用 `replaceDirSafely` 更新媒体目录；导出支持全量 / 地图 / 英雄 / 单条（超 `100MB` 返回分包提示）。

##### 44. `app/src/test/java/com/zval/lineups/ZipPackTransferTest.kt`（Create）
*   **Type / Scope**: Android JVM 单元测试 — `.zip` 传输安全与兼容
*   **Proposed Changes**: 覆盖导出→导入往返一致性、魔数校验（含 `.zip.1` 改名包与非 ZIP 伪造文件）、截断/损坏流、缺 `manifest.json`、Zip Slip 恶意路径拒绝、`schemaVersion = 1` 兼容与 `> 2` 安全拒绝、旧版 `GIF` 与单条缺失媒体跳过不中止整包、3 种 UUID 冲突策略，以及覆盖失败回滚保留旧媒体目录。

##### 45. `app/src/test/java/com/zval/lineups/MinimapCoordTransformTest.kt`（Create）
*   **Type / Scope**: Android JVM 单元测试 — 小地图坐标双向逆变换
*   **Proposed Changes**: 验证多屏幕宽高比与 `1x–5x` 缩放平移下正向绘制与逆变换点击坐标误差 `< 1e-4`、点击底图外黑边（letterbox）返回 `null`、`24dp` 聚簇点击热区随缩放缩小自动拆散。

##### 46. `app/src/test/java/com/zval/lineups/SnapshotAndUrlParserTest.kt`（Create）
*   **Type / Scope**: Android JVM 单元测试 — 接口解析与 URL 清洗
*   **Proposed Changes**: 验证 `valorant-api.com` 模拟 JSON 解析（`isPlayableCharacter=false` 与 `abilities=null` 过滤、`Passive` 空图标、全零死斗图过滤、X/Y 轴交换投影）、`ZipManifest` 未知枚举/字段容错与 `schemaVersion > 2` 拒绝、以及 B 站/抖音含中文前缀分享文案的 URL 正则抽取。

##### 47. `app/src/test/java/com/zval/lineups/MediaAndDiagTest.kt`（Create）
*   **Type / Scope**: Android JVM 单元测试 — 媒体存储与环形日志
*   **Proposed Changes**: 验证 `replaceDirSafely` 正常替换与第二步失败回滚、孤立媒体目录扫描清理、`>30s / >15MB` 警告触发、`DiagLogger` 超 `1MB` 轮转截断。

##### 48. `app/src/androidTest/java/com/zval/lineups/ZvalDatabaseIntegrityTest.kt`（Create）
*   **Type / Scope**: Android 仪器测试 — Room 完整性与防毁库验证
*   **Proposed Changes**: 验证 `@Upsert` 刷新 `agents / maps / abilities` 绝不级联删除已有 `lineups`；验证导入含本地未同步 `agentUuid` 的点位不抛外键异常；验证 `custom_tags` 唯一索引去重及 `LineupDao` 在选进攻/防守时同时返回 `Side.ANY`。

*   **Phase 3 Exit Gate**: `./gradlew assembleDebug testDebugUnitTest` 零报错全绿；连接 vivo/真我真机或模拟器执行 `./gradlew connectedDebugAndroidTest` 全绿。

---

### Phase 4：Figma 定稿后的 Android Compose UI、导航联调与旧规格收口

> **前置准入**：须先完成 Phase 0 第 4 条 Figma 4 主屏 + 8 关键交互态定稿。本阶段 `ui/` 目录由 Opus 5.5 严格按 Figma 设计稿与下列契约实现。

#### Compose Navigation 路由契约（`ZvalNavGraph.kt` 锁定）
*   `lookup`（起始页，对局查阅主页）
*   `detail/{uuid}`（`uuid: String`，点位详情页）
*   `editor?uuid={uuid}&mapUuid={mapUuid}&agentUuid={agentUuid}`（全部可选 String；传 `uuid` 为编辑模式，否则为预填当前对局地图/英雄的新建模式）
*   `settings`（数据互传、联网刷新与诊断页）

#### Target Files（Phase 4）

##### 49. `app/src/main/res/drawable/*.xml`（Create - Vector Assets）
*   **Type / Scope**: Figma 导出的功能性 VectorDrawable SVG 图标
*   **Proposed Changes**: 存放筛选、缩放、定格瞄点、横屏、导入/导出等功能图标（英雄头像与小地图不放此处，动态读取 `assets/valorant_snapshot/`）。

##### 50. `app/src/main/java/com/zval/lineups/ui/theme/Color.kt`（Create）
*   **Type / Scope**: 暗黑战术色板定义
*   **Proposed Changes**: 定义与 Figma Design Tokens 一致的色板常量（`#0F1216`、`#1A1F26`、`#FF4655`、`#38BDF8`、`#F5A623`、`#2ECC71`、`#F1F5F9`、`#94A3B8`）。

##### 51. `app/src/main/java/com/zval/lineups/ui/theme/Typography.kt`（Create）
*   **Type / Scope**: 40cm 桌面支架可读字号体系
*   **Proposed Changes**: 定义与 Figma 一致的标题、口诀、动作胶囊与地名标注字号，最小主按钮触控热区常量 `48.dp`。

##### 52. `app/src/main/java/com/zval/lineups/ui/theme/Theme.kt`（Create）
*   **Type / Scope**: Material 3 Dark 主题包装
*   **Proposed Changes**: 装配 `darkColorScheme` 与 `Typography`。

##### 53. `app/src/main/java/com/zval/lineups/ui/ZvalViewModelFactory.kt`（Create）
*   **Type / Scope**: ViewModel 工厂
*   **Proposed Changes**: 基于 `AppContainer` 创建 `LookupViewModel`、`DetailViewModel`、`EditorViewModel` 与 `SettingsViewModel`。

##### 54. `app/src/main/java/com/zval/lineups/ui/navigation/ZvalNavGraph.kt`（Create）
*   **Type / Scope**: Compose 导航图与路由常量
*   **Proposed Changes**: 按上方 4 条路由契约编排页面跳转、返回栈与全局外部 `.zip` 导入确认弹窗叠加层。

##### 55. `app/src/main/java/com/zval/lineups/MainActivity.kt`（Create）
*   **Type / Scope**: 单 Activity Compose 宿主与外部 Intent 入口
*   **Proposed Changes**: 启用 Edge-to-Edge 暗黑系统栏；捕获 `onCreate` 与 `onNewIntent` 中的外部 `.zip` URI（`ACTION_SEND` 读取 `Intent.EXTRA_STREAM`，`ACTION_VIEW` 读取 `intent.data`，消费后立即清空 `intent` 防止重复弹窗）并推送至共享状态流触发导入弹窗；挂载 `ZvalNavGraph`。

##### 56. `app/src/main/java/com/zval/lineups/ui/components/MinimapCanvas.kt`（Create）
*   **Type / Scope**: 查阅页与录入页唯一共用的小地图缩放/标点组件
*   **Proposed Changes**: 复用 `MinimapCoordTransform` 纯坐标变换逻辑；支持 `1x–5x` 双指缩放平移；绘制普通单点（金橙圆点 + 点击展开翠绿站位虚线）与墙体线段（金橙实线连接 `land -> wallEnd` + 可选站位虚线）；Marker 半径/线宽与 `24dp` 聚簇点击热区随缩放解耦；`callouts` 开关开启后 `< 1.6f` 仅显 `isSiteAnchor == true` 主区标、`>= 1.6f` 渐显全部细分地名；编辑模式支持两类标点指引（点位模式：可选站位→落点；墙线模式：可选站位→墙起点→墙终点）。

##### 57. `app/src/main/java/com/zval/lineups/ui/lookup/LookupViewModel.kt`（Create）
*   **Type / Scope**: 对局查阅主页状态机
*   **Proposed Changes**: 托管对局锁定（地图/英雄写入 DataStore）、攻防/技能/区域筛选、小地图/大卡片切换、聚簇点位展开状态与未知英雄 UUID 降级占位。

##### 58. `app/src/main/java/com/zval/lineups/ui/lookup/LookupScreen.kt`（Create）
*   **Type / Scope**: 页面 1 — 对局查阅主页 UI
*   **Proposed Changes**: `DisposableEffect` 管理 `FLAG_KEEP_SCREEN_ON`（离页清除）；顶部对局锁定栏（地图 BottomSheet 复用 `minimapLocalPath`，英雄 BottomSheet 用头像网格）+ 阵营/技能（按 `sortOrder` 排列并附 `C/Q/E/X` 提示）/区域筛选 + 小地图/大卡片双视图；小地图点击聚簇弹出底部可滑预览卡；大卡片展示静态 `aim.jpg` 封面（`IMAGES` 模式取标注为 `AIM` 的图片或首图）与动作胶囊；右下角 FAB 预填当前锁定地图与英雄进录入页。

##### 59. `app/src/main/java/com/zval/lineups/ui/detail/DetailViewModel.kt`（Create）
*   **Type / Scope**: 点位详情页状态机
*   **Proposed Changes**: 托管 `SharedPlayerHolder` 播放状态、倍速（`0.5x/1.0x`）、定格瞄点 2x 放大态（记录切换耗时至 `DiagLogger`）、`isFullscreen` 状态、单条导出与删除逻辑。

##### 60. `app/src/main/java/com/zval/lineups/ui/detail/DetailScreen.kt`（Create）
*   **Type / Scope**: 页面 2 — 点位详情与残局定格页 UI
*   **Proposed Changes**: `@OptIn(UnstableApi::class)`；`DisposableEffect` 管理常亮与离页 `stopAndClear()`；使用 `PlayerSurface(player = player, surfaceType = SURFACE_TYPE_TEXTURE_VIEW, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clipToBounds())`；**竖屏下播放控制条（进度条、暂停、`0.5x/1.0x`、定格瞄点 2x 按钮、横屏按钮）严格布局在视频外部下方不遮字幕**；点击“定格瞄点”即时切换已落盘高清 `aim.jpg`（目标耗时 `< 50ms`）并以 `TransformOrigin(aimFocusX, aimFocusY)` 放大 `2x` + 支持单手双击定点放大；`IMAGES` 模式通过 Coil `ImageRequest.Builder(context).size(2560, 2560)` 加载并用自定义 `awaitEachGesture` 在 `scale <= 1.05f` 时透传滑动给 `HorizontalPager`；横屏全屏切 `SCREEN_ORIENTATION_SENSOR_LANDSCAPE` 并挂 `BackHandler(enabled = isFullscreen)` 优先退全屏；底部展示口诀、动作胶囊与经清洗 URL 跳转的“打开原视频”按钮；右上角菜单支持编辑、导出单条 `.zip` 与删除二次确认。

##### 61. `app/src/main/java/com/zval/lineups/ui/editor/EditorViewModel.kt`（Create）
*   **Type / Scope**: 零转码录入与编辑页状态机
*   **Proposed Changes**: 托管 4 必填 + 4 可选字段校验（含 `WALL` 模式必须标起止两点）、`Dispatchers.IO` 防抖 `MediaMetadataRetriever`（`try/finally release()`）抽帧预览选瞄点时间点与 `aimFocusX/Y`，以及保存入库流程。

##### 62. `app/src/main/java/com/zval/lineups/ui/editor/EditorScreen.kt`（Create）
*   **Type / Scope**: 页面 3 — 零转码点位录入与编辑页 UI
*   **Proposed Changes**: 提供 `选相册短片`（`PickVisualMedia`，无 GMS 自动回退）与 `选 1–3 张截图`（带 `站位图：拍脚下墙角` / `瞄点图：准星细节` / `落点图：技能生效点` 槽位指引）双入口；视频支持滑块选瞄点帧并点击预览画面定 `aimFocusX/Y`；4 必填全点选 + 4 可选（调用 `MinimapCanvas` 标点弹窗、自定义动作/区域标签、口诀与 URL 输入）。

##### 63. `app/src/main/java/com/zval/lineups/ui/settings/SettingsViewModel.kt`（Create）
*   **Type / Scope**: 数据互传、联网刷新与诊断状态机
*   **Proposed Changes**: 驱动 `.zip` 导入（SAF `*/*` 与冲突策略）、导出（全量 / 地图 / 英雄，统一经 SAF `ActivityResultContracts.CreateDocument("application/zip")` 零旧版存储权限兼容 API 26–35）、联网刷新游戏数据、孤立媒体清理与诊断日志分享。

##### 64. `app/src/main/java/com/zval/lineups/ui/settings/SettingsScreen.kt`（Create）
*   **Type / Scope**: 页面 4 — 数据与设置页 UI
*   **Proposed Changes**: 提供 `.zip` 导入（附微信收包两步指引 + 冲突策略弹窗 + 导入统计报告）、“一键全量备份”（默认文件名 `zval_backup_<yyyyMMdd_HHmm>.zip`）与按地图/英雄导出、游戏基础数据版本与“联网更新游戏数据”按钮、屏幕常亮开关、小地图地名默认开关、存储占用与孤立文件清理，以及“导出/分享诊断日志”。

##### 65. `app/src/test/java/com/zval/lineups/ViewModelsTest.kt`（Create）
*   **Type / Scope**: Android JVM 单元测试 — ViewModel 状态机
*   **Proposed Changes**: 覆盖 `DetailViewModel` 定格瞄点 2x 状态切换与耗时记录、`LookupViewModel` `Side.ANY` 联合筛选与未知英雄兜底、`EditorViewModel` `WALL` 三锚点校验与 `aimFocusX/Y` 边界钳制。

##### 66. `SPEC.md`（Modify）
*   **Type / Scope**: 旧文档归档收口
*   **Proposed Changes**: 仅在 `SPEC.md` 顶部添加弃用提示并链接至 `docs/designs/zval.md`，将其冻结为历史存档，明确以 `docs/designs/zval.md` 作为唯一事实源。

*   **Phase 4 Exit Gate**: `./gradlew assembleRelease lintDebug testDebugUnitTest connectedDebugAndroidTest` 全部通过。

---

### Verification Plan

*   **PC 端自动化测试与实测**:
    *   运行 `python -m pytest tools/pc_clipper/tests/` 全部通过（覆盖快照投影容差 `< 1e-3`、跨区同名覆盖、`ffmpeg_locator`、`lan_server` `403/404/Range 206/416` 与样本视频切片集成测试）。
    *   运行 `python scripts/fetch_valorant_assets.py` 校验 `shared/valorant_snapshot/` 与 `app/src/main/assets/valorant_snapshot/` 均生成标准爆破图（`>= 13` 张，2026-12 实测基线 13 张）与可玩英雄（`>= 30` 名，基线 30 名），且总目录体积 `< 10MB`。
    *   实测运行 `tools/pc_clipper/start_clipper.bat` 加载工作区样本 [30106520206-1-192.mp4](../../30106520206-1-192.mp4)，批切 3 条点位（含 1 条蝰蛇毒幕墙三锚点 + 瞄点聚焦点），导出 `.zip` 并验证局域网二维码在手机端可下载。
*   **Android 编译、静态检查与自动化测试**:
    *   编译签名包：`./gradlew assembleRelease`（使用固定 `zval-release.jks`）与 `./gradlew assembleDebug` 零报错。
    *   JVM 单元测试：`./gradlew testDebugUnitTest` 全部通过（覆盖 `ZipPackTransferTest`、`MinimapCoordTransformTest`、`SnapshotAndUrlParserTest`、`MediaAndDiagTest`、`ViewModelsTest`）。
    *   仪器测试（连接真机或模拟器）：`./gradlew connectedDebugAndroidTest` 全部通过（覆盖 `ZvalDatabaseIntegrityTest` 中的 `@Upsert` 防清库、逻辑外键抗新英雄包与 `custom_tags` 唯一索引）。
    *   静态检查：`./gradlew lintDebug` 无 `Fatal` / `Error` 级报错，且权限、内存泄漏与安全类别无未豁免 `Warning`。
*   **双真机（vivo OriginOS + 真我 realme UI）手工回归验收**:
    1. **断网冷启动**：关闭 Wi-Fi 与流量首次打开 APK，确认全部中文英雄、技能（按 `C/Q/E/X` 顺序）、标准爆破图与内置中文地名立即可用。
    2. **PC 批切 → 手机系统扫码 → 用 Zval 打开**：同 Wi-Fi 下用 vivo 系统相机扫描 PC 二维码下载 `.zip`，点击“用 Zval 打开”自动增量导入，确认无相机权限弹窗且删除下载目录原包后点位播放正常。
    3. **残局定格 2x 与字幕防遮挡**：点开切出的样本视频，核验竖屏控制条位于画面外部下方不遮字幕；点击“定格瞄点”目视无黑屏/寻帧停顿即切换高清 `aim.jpg` 并以设定聚焦点 2x 放大（通过 `DiagLogger` 核验切换耗时 `< 50ms`）；测试横屏全屏返回键优先退出全屏且旋转不打断播放。
    4. **小地图缩放、墙线与聚簇**：双指缩放 `1x–5x` 验证地名开关开启后 `< 1.6x` 仅显主区标、`>= 1.6x` 渐显细分地名；验证墙类三锚点准确绘制与同包点多点位放大后独立点中。
    5. **微信跨机互传（vivo → 真我）**：经微信将 `.zip`（含测试重命名为 `.zip.1`）发给真我手机，验证真我端通过系统分享或“用 Zval 打开”按默认跳过策略增量合并，不覆盖弟弟原有私房点位。
    6. **无损覆盖升级与防毁库**：使用本地压测脚本生成的 100 条模拟点位包导入两台真机后，递增 `versionCode` 用同一 `zval-release.jks` 重打 APK 直接覆盖安装，确认已导入点位、设置页手动联网刷新后的游戏数据与私有媒体零丢失；验证通过 SAF `CreateDocument` 一键备份及设置页导出诊断日志可读。

--------------------------------------------------------------------------------

<!-- Provenance: Indicates initial structural drafting via EGM. -->

*Drafted with EGM*
