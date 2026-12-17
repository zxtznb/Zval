# Zval Cross-Platform Data Schema Contract (`schemaVersion = 2`)

本文件是 PC 端本地批量切片工具（`tools/pc_clipper/`）与 Android 端（`app/`）共享的唯一数据契约。

## 1. `.zip` 点位包结构与 `manifest.json` (`schemaVersion = 2`)

```text
zval_pack_<timestamp>.zip
├── manifest.json
└── media/
    └── <lineupUuid>/
        ├── clip.mp4          # VIDEO 模式：静音 H.264 短循环视频（-g 15, yuv420p, +faststart）
        ├── aim.jpg           # VIDEO 模式必选：高清瞄点定格静帧（兼列表大卡片封面）
        └── img_1.png|jpg     # IMAGES 模式：1–3 张高分静态图
```

### 枚举定义
- `Side`: `ATTACK` | `DEFENSE` | `ANY`
- `MediaType`: `VIDEO` | `IMAGES`（旧版 `GIF` 条目导入时单条跳过，不中止整包）
- `TargetType`: `POINT` | `WALL`
- `MediaRole`: `CLIP` | `AIM_FRAME` | `STAND` | `AIM` | `LAND`

### 兼容规则
- 导入器支持 `schemaVersion in 1..2`；遇到 `schemaVersion > 2` 时拒绝导入并提示升级 App。
- `schemaVersion == 1` 导入时：`targetType` 默认 `POINT`，`aimFocusX/Y` 默认 `0.5f`，`VIDEO` 缺少 `aim.jpg` 时自动抽取首帧补齐。
- JSON 反序列化启用 `ignoreUnknownKeys = true` 与 `coerceInputValues = true`，所有可选/枚举属性必须带默认值。
- `aimTimestampMs` 严格相对最终导出的 `clip.mp4` 起始帧（`0 <= aimTimestampMs <= durationMs`）。
- 所有小地图与聚焦坐标归一化到 `[0.0, 1.0]`。

## 2. `valorant_snapshot/` 目录与 JSON 契约

目录树（`shared/valorant_snapshot/` 与 `app/src/main/assets/valorant_snapshot/` 完全同源）：
- `meta.json`: `{ "snapshotRevision": "YYYY-MM-DD", "generatedAt": <epochMs>, "agentCount": <int>, "mapCount": <int> }`
- `agents.json`: `[{ "uuid", "displayName", "englishName", "iconRelPath", "abilities": [{ "id", "slot", "sortOrder", "keyHint", "displayName", "iconRelPath" }] }]`
  - `sortOrder`: `Grenade=0 (C)`, `Ability1=1 (Q)`, `Ability2=2 (E)`, `Ultimate=3 (X)`, `GENERIC=4 (null)`, `Passive=5 (null)`
- `maps.json`: `[{ "uuid", "displayName", "englishName", "minimapRelPath", "callouts": [{ "regionName", "superRegion", "superRegionName", "displayLabel", "normX", "normY", "isSiteAnchor" }] }]`
  - 坐标投影公式（Unreal 世界轴交换）：`normX = location.y * xMultiplier + xScalarToAdd`，`normY = location.x * yMultiplier + yScalarToAdd`
- `presets.json`: 与 `shared/presets.json` 同构
- `images/agents/<agentUuid>.webp` (`256×256`)
- `images/abilities/<agentUuid>_<slot>.webp` (`256×256`)
- `images/maps/<mapUuid>.webp` (`1536×1536`)
