# Zval — 无畏契约个人私房点位库（Android + PC 本地批量切片）

面向 PC 端《无畏契约》玩家的纯本地、零服务器个人点位查阅工具，由 **PC 端本地批量切片工具** 与 **Android 原生查阅应用（Kotlin + Jetpack Compose + Room + Media3）** 组成。

## 当前进度

- **Phase 0（环境与签名）**：已完成（Android SDK 35、Build-Tools 35.0.0、Gradle 8.11.1 Wrapper、固定发布签名密钥库本地生成并已排除在 Git 外）。
- **Phase 1（共享契约与离线快照）**：已完成（`scripts/fetch_valorant_assets.py` 已实测抓取并压缩 13 张标准爆破地图 + 30 名英雄 + 166 张 WebP 离线快照，总计 1.32MB）。
- **Phase 2（PC 端本地批量切片工具）**：已完成（双击 `tools/pc_clipper/start_clipper.bat` 启动本地服务与大屏小地图标点页面，支持批量短 GOP H.264 切片、抽 `aim.jpg`、生成 `schemaVersion = 2` `.zip` 与局域网下载二维码；8 项 `pytest` 测试含真实样本切片全绿）。
- **Phase 3（Android 核心数据/媒体/传输层）**：已完成（Room 5 表逻辑外键/`@Upsert` + 导出 Schema、DataStore、离线快照与联网刷新、零转码媒体存储、单实例 `SharedPlayerHolder`、纯 `File` 解耦 `.zip` 安全导入导出、双向 `MinimapCoordTransform` 与 `1MB` 环形诊断日志；14 项 JVM 单测、`compileDebugAndroidTestKotlin`、`assembleRelease` 与 `lintDebug` 全绿）。
- **Phase 4（Android Compose UI 4 屏 + 8 交互态）**：待接入（Figma 设计稿已定稿，详见 [PHASE4_HANDOFF.md](PHASE4_HANDOFF.md) 与 [docs/designs/zval.md](docs/designs/zval.md)）。

## 快速使用

### 1. 启动 PC 端批量切片工具
双击运行：
```text
tools\pc_clipper\start_clipper.bat
```
自动启动本地服务并在浏览器打开大屏切片与小地图标点界面。

### 2. 运行自动化测试
```powershell
# PC 端单元测试与样本集成测试
python -m pytest tools/pc_clipper/tests/ -v

# Android JVM 单测、构建与静态检查
.\gradlew.bat testDebugUnitTest compileDebugAndroidTestKotlin assembleDebug assembleRelease lintDebug
```
