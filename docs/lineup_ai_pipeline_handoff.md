# Zval 点位自动化生产交接文档（路线 A：AI 拆解合集视频）

> 本文件用于新开会话无缝接棒：汇总 Zval 现有点位数据契约、PC 批量切片工具接口、游戏快照字典、本地参考视频与下一步 AI 自动拆点方案。

---

## 1. 当前项目状态（已完成部分）

- **Android App（`Zval`）已完工并真机验收通过**（GitHub `main` 最新提交 `b82ce86`）：
  - 正式签名包：`app/build/outputs/apk/release/app-release.apk`（`11.55 MB`，固定证书 `CN=Zval`）
  - 已在用户 **vivo `V2230EA`（Android 13 / API 33）** 真机覆盖安装并冷启动通过（0 崩溃），新瓦洛兰特风桌面图标已生效；后续也支持同步给弟弟的 **realme（真我）** 手机。
  - JVM 单测 22/22 通过，PC 切片工具 `pytest` 8/8 通过，`lintDebug` 0 Error。
- **当前阶段目标**：不再手工逐条扒视频，改为**路线 A — 在 `tools/pc_clipper/` 上增加「AI 自动拆解教学合集视频」能力**，先拿仓库根目录现成的参考视频 `30106520206-1-192.mp4` 跑通端到端原型，产出标准 `.zip` 点位包并导入手机验收。

---

## 2. 用户核心使用场景与点位品味

- **目标库规模**：约 100 条个人常用精选点位（宁缺毋滥，只收自己练过的，拒绝臃肿广告库）。
- **单条点位形态**：
  - **推荐默认**：5–15 秒静音高清 H.264 短片（`clip.mp4`，密集关键帧 `-g 15` 便于秒拖与慢放）+ 1 张高清瞄点定格图（`aim.jpg`，详情页点击「瞄点定格」时零延迟 2x 放大，以 `aimFocusX/Y` 为中心）+ **一句话实战口诀**（`note`，适合放手机支架 40cm 远一眼读懂）。
  - **也支持静态图模式**：1–3 张截图（`STAND` / `AIM` / `LAND`，最高 2560px），但 PC 视频切片管线默认产出 `VIDEO` 模式。
- **同步方式**：PC 局域网网页二维码扫码下载 `.zip`（或微信/QQ 转发 `.zip` / `.zip.1`），手机点击「用 Zval 打开」增量合并。

---

## 3. 现成素材、字典与本机工具环境（均已实测核验）

| 项 | 精确路径 / 实测值 |
| --- | --- |
| **本地参考视频（gitignored）** | `30106520206-1-192.mp4`（54.0 MB，时长 `05:07.92`，`1280×720` H.264 30fps + AAC 44.1kHz 立体声） |
| **游戏离线快照（UUID 唯一真相源）** | `shared/valorant_snapshot/`（`meta.json` `rev=2026-12-18`、`agents.json` 30 名可玩英雄、`maps.json` 13 张标准爆破图 + 中文地名 callouts、`images/` 166 张 WebP） |
| **预设区域与动作标签** | `shared/presets.json`（与 `app/src/main/assets/valorant_snapshot/presets.json` 同步） |
| **本机 `ffmpeg`** | `C:\Program Files\Softdeluxe\Free Download Manager\ffmpeg.exe`（LGPL 构建，无 `libx264`；`ffmpeg_locator.py` 自动按 `libx264 → h264_nvenc → h264_mf → h264_qsv → h264_amf` 选编码器） |
| **Python 运行环境** | Windows Python 3.15（已装 `pillow`、`pytest`、`tkinter`） |
| **ADB 工具** | `C:\Users\ZxtPc\AppData\Local\Android\Sdk\platform-tools\adb.exe` |

---

## 4. Zval 点位数据契约与 `.zip` 打包协议（`schemaVersion = 2`）

### 4.1 `clipper_core.validate_lineup_item(item)` 输入契约
AI 拆点脚本产出的每条候选点位 JSON 只要符合以下字段，就能直接喂给 `tools/pc_clipper/clipper_core.py` 切视频、抽 `aim.jpg` 并打包 `.zip`：

```json
{
  "uuid": "可选，不传则自动生成 UUIDv4",
  "mapUuid": "必填，必须命中 shared/valorant_snapshot/maps.json 中的 uuid",
  "agentUuid": "必填，必须命中 shared/valorant_snapshot/agents.json 中的 uuid",
  "abilityId": "必填，必须命中该英雄 abilities[].id（如 <agentUuid>_Grenade / Ability1 / Ability2 / Ultimate / GENERIC）",
  "side": "ATTACK | DEFENSE | ANY（默认 ANY；选进攻/防守筛选时 ANY 始终会被包含）",
  "title": "简短标题，如：A大反清高闪 / B点双封毒幕",
  "areaTag": "可选单值区域标签，如：A点 / B点 / C点 / 中路 / 回防 / 残局",
  "actionTags": ["可选动作标签数组，如：站投 / 跳投 / 跑投 / 蹲投 / 左键 / 右键 / 1格蓄力 / 2格蓄力 / 满蓄力 / 反弹"],
  "note": "一句话实战口诀（40cm 桌面远看用，尽量 15–35 字，写清站位参照物 + 准星参照物 + 投掷方式）",
  "sourceUrl": "可选原视频链接（支持 B 站分享文案，App 端也会自动清洗）",
  "startSec": 12.5,
  "endSec": 21.0,
  "aimAbsSec": 16.2,
  "aimFocusX": 0.5,
  "aimFocusY": 0.5,
  "targetType": "POINT | WALL（默认 POINT）",
  "standX": null,
  "standY": null,
  "landX": null,
  "landY": null,
  "wallEndX": null,
  "wallEndY": null
}
```

**强校验规则（来自 `tools/pc_clipper/clipper_core.py`）**：
- `startSec >= 0` 且 `endSec > startSec`；单条建议 `<= 30s`、`<= 10MB`（超限出 warning 不阻断）。
- 瞄点时间可传 `aimAbsSec`（原视频绝对秒数）或 `aimOffsetSec`（相对 `startSec` 的偏移秒数），缺省回退到中点。
- 所有坐标（`aimFocusX/Y`、`standX/Y`、`landX/Y`、`wallEndX/Y`）必须归一化在 `[0.0, 1.0]`，且 `(X, Y)` 必须成对出现或同时为 `null`。
- `targetType == "WALL"` 时必须同时提供墙起点 `(landX, landY)` 和墙终点 `(wallEndX, wallEndY)`（`standX/Y` 可选）；若未标坐标请保持 `targetType = "POINT"` 且坐标全为 `null`。
- **允许完全不标小地图坐标**：Zval App 原生支持未标点点位（在大卡片视图直接可见，小地图视图左下角会显示「N 条未标点 · 切大卡片 ›」引导）。

### 4.2 `.zip` 归档格式（`build_zip_pack` 产出，Android `ZipPackTransfer` 消费）
- 根目录：`manifest.json`（UTF-8，`schemaVersion: 2`，含 `snapshotRevision`、`exportedAt`、`appVersion`、`scope`、`lineups[]`）
- 媒体目录：`media/<uuid>/clip.mp4` + `media/<uuid>/aim.jpg`
- 冲突策略（手机端导入时用户可选）：`KEEP_LOCAL_SKIP` / `OVERWRITE_IF_NEWER` / `FORCE_OVERWRITE`

---

## 5. 现有 PC 批量切片工具结构与接口（`tools/pc_clipper/`）

- `tools/pc_clipper/clipper_core.py`：`validate_lineup_item`、`export_clip`（静音 H.264 `-g 15` + 抽 `aim.jpg`）、`build_zip_pack`
- `tools/pc_clipper/ffmpeg_locator.py`：`locate_ffmpeg`、`probe_capabilities`、`save_ffmpeg_path`
- `tools/pc_clipper/lan_server.py`：零依赖 Python stdlib HTTP 服务（仅 `/download/<packId>.zip` 对局域网开放，其余 `/api/*` 严格 `localhost` 限制）：
  - `GET /` → `tools/pc_clipper/static/index.html`（单页本地工作台）
  - `GET /api/snapshot` → 返回 `meta / agents / maps / presets / ffmpeg / lanIps / port`
  - `GET /api/snapshot/images/<rel>` → 地图/英雄本地 WebP 预览图
  - `POST /api/video/register` → 注册本地视频（支持 `mode: "dialog"` 或 `path`）
  - `GET /api/video?id=<videoId>` → 支持 HTTP Range 的视频流预览
  - `POST /api/export` → 接收 `{videoId, scope, items[]}` 启动后台切片打包任务，返回 `jobId`
  - `GET /api/export/<jobId>` → 查询切片进度、`logs`、`downloadPath`、`sha256`
  - `GET /download/<packId>.zip` → 供手机扫码下载 `.zip`
- `tools/pc_clipper/start_clipper.bat`：纯 ASCII 启动脚本
- 回归测试命令：`python -m pytest tools/pc_clipper/tests/ -q`（当前 8 passed）

---

## 6. 新会话建议推进方案（路线 A：AI 自动拆解合集视频）

### 推荐人机分工（最稳、避免 AI 幻觉）
1. **AI 负责最耗时且准确率高（90%+）的 90% 工作**：
   - 输入：本地视频文件（如 `30106520206-1-192.mp4`）+ 可选 B 站链接（若提供链接可先抓简介时间轴/分 P/字幕作为强线索）。
   - 理解方式：优先走 **Gemini 原生多模态视频理解**（同时看画面 + 听 UP 主解说；可用 `gemini-api-dev` / `gemini-api-cli` 或用户配置的 API Key；若需先降码率压小上传体积，直接复用本机 `ffmpeg` 转 480p/2fps 或提取音轨 + 关键帧）。
   - 结构化输出：严格按第 4.1 节 JSON 契约输出整条合集的全部点位候选（自动映射 `shared/valorant_snapshot` 中精确的 `mapUuid`、`agentUuid`、`abilityId`，切出 `startSec` / `endSec` / `aimAbsSec`，生成精炼中文口诀 `note` 与 `areaTag` / `actionTags`）。
2. **人工负责最轻量的 10% 复核**：
   - 在 `tools/pc_clipper/static/index.html` 增加「导入 AI 拆点 JSON / ✨ AI 自动拆解」入口，把 AI 产出的候选队列直接灌进网页工作台。
   - 用户只需快速扫一眼每条的口诀和瞄点预览，删掉不想要的点位，想在小地图上标点的顺手点两下（不标也能直接导出），一键打包 `.zip` 扫码导入手机。

### 首期里程碑（建议新会话直接从这里开工）
1. 先分析 `30106520206-1-192.mp4` 的实际内容（哪张图、哪个英雄、多少个点位、有没有语音解说/字幕），确认 AI 模型接入方式（用户是否已有 `GEMINI_API_KEY` 或改用本地/其他多模态模型）。
2. 实现独立可复用的 `tools/pc_clipper/ai_extractor.py`（含 `ffmpeg` 预处理压缩 + 结构化 JSON Schema 校验 + 英雄/地图名称模糊匹配到快照 UUID + 单元测试）。
3. 在 `lan_server.py` 与 `static/index.html` 接入「一键 AI 拆点 / 粘贴导入 JSON 队列」与预览微调体验（如顺手优化工作台 UI，可结合已安装的 Subframe 插件）。
4. 用 `30106520206-1-192.mp4` 实跑出一份真实 `.zip` 点位包，推送/导入 vivo 手机完成端到端实测！

### 工程注意事项
- Windows PowerShell 5.1 环境：禁止 `&&` / `||`，改用 `;` 与 `$LASTEXITCODE`。
- `.bat` 脚本必须纯英文 ASCII（中文逻辑放 PowerShell/Python，避免 GBK 字节截断）。
- 切勿把 `*.mp4`、API Key、`keystore/` 提交到 Git 仓库。
