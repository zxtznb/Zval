# Phase 4 前端交接文档（供 Opus 5.5 直接接手实现 Compose UI）

本文件汇总已验收通过的 Phase 0–3 成果与 Phase 4（Android Compose UI）的全部接入契约。明早切换到 Opus 5.5 后，直接让它读取 `docs/designs/zval.md`（Phase 4 节）与本文件即可无缝开始写界面。

---

## 1. 已定稿 Figma 设计稿（视觉唯一基准）

- **Figma 在线链接**：https://www.figma.com/design/hNw0hSt6rGob7OKWYnWHhO
  - `01 · Tokens & Components`：暗黑战术色板 Variables、字体规范（`Noto Sans SC` + `JetBrains Mono`）、8 个矢量 SVG 图标组件、核心交互组件
  - `02 · Core Screens (4)`：严格 `390×844` dp 的 4 个主屏（`LookupScreen`、`DetailScreen`、`EditorScreen`、`SettingsScreen`）
  - `03 · Key Interactive States (8)`：全部 8 个关键交互态（含 `844×390` dp 横屏全屏态与墙线 3 锚点标点弹窗）

### 不可妥协的视觉与交互硬约束
1. **40cm 桌面支架盲操**：主按钮触控热区 `>= 48.dp`，暗黑高对比度色板（`#0F1216` / `#1A1F26` / `#232A34` / `#2C3542` / `#FF4655` / `#38BDF8` / `#F5A623` / `#2ECC71` / `#F1F5F9` / `#94A3B8`）。
2. **`DetailScreen` 控制条严格外置**：16:9 `PlayerSurface` 下方独立放置进度条与播放/`0.5x`/`定格瞄点 2x`/横屏按钮，**严禁浮在视频画面上遮盖原视频底部自带字幕**。
3. **Media3 `PlayerSurface` 精确签名**：
   ```kotlin
   @OptIn(UnstableApi::class)
   PlayerSurface(
       player = player,
       surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
       modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clipToBounds(),
   )
   ```
4. **残局定格瞄点 `< 50ms`**：点“定格瞄点 2x”立即在前景覆盖显示 `media/<uuid>/aim.jpg` 并以 `TransformOrigin(aimFocusX, aimFocusY)` 缩放到 `2.0f`（同步用 `container.diagLogger.log("AIM_FREEZE", "elapsedMs=...")` 打点），同时后台调用 `container.playerHolder.seekExactAndPause(aimTimestampMs)`；再次点击恢复 `1.0f` 并调用 `resumeLoop()`。
5. **`IMAGES` 模式 5x 高清与手势隔离**：使用 Coil 2（`io.coil-kt:coil-compose:2.7.0`）`ImageRequest.Builder(context).data(file).size(2560, 2560).build()`；自定义 `pointerInput(awaitEachGesture)`，当 `scale <= 1.05f` 时将单指横向滑动透传给 `HorizontalPager`。
6. **横屏全屏与常亮**：切横屏（`ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE`）时挂 `BackHandler(enabled = isFullscreen)` 优先退全屏；`LookupScreen` 和 `DetailScreen` 用 `DisposableEffect` 管理 `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON`（离页清除）。

---

## 2. 已就绪且通过单测的底层服务（`AppContainer`）

通过 `(LocalContext.current.applicationContext as ZvalApp).container` 获取全部单例，**禁止重复实例化或另建数据库/播放器**：

- `container.database`: `ZvalDatabase`（5 表：`agentDao()`, `abilityDao()`, `mapDao()`, `lineupDao()`, `customTagDao()`；Room Schema 已导出至 `app/schemas/`；`AbilityDao` 已按 `sortOrder` 排序并含 `keyHint`；`LineupDao.observeFiltered` 选进攻/防守自动含 `ANY`）
- `container.preferences`: `ZvalPreferences`（`prefsFlow`、`setSelectedMap`、`setSelectedAgent`、`setKeepScreenOn`、`setShowMinimapCallouts`）
- `container.snapshotRepository`: `SnapshotRepository`（`bootstrapIfNeeded()` 已在 `ZvalApp` 自动启动；`loadPresets()`；`refreshFromNetwork()`）
- `container.lineupRepository`: `LineupRepository`（`observeFiltered`、`saveLineup`、`deleteLineup`、`observeCustomTags`、`addCustomTag`）
- `container.mediaStorage`: `MediaStorageManager`（`mediaFile(uuid, name)`、`importVideoClip`、`importStaticImage`、`inspectStorage`、`cleanOrphanMedia`、`extractAimFrame`）
- `container.playerHolder`: `SharedPlayerHolder`（全 App 唯一 `ExoPlayer`：`loadClip`、`seekExactAndPause`、`resumeLoop`、`setPlaybackSpeed`、`stopAndClear`）
- `container.zipPackTransfer`: `ZipPackTransfer`（`stageExternalUri`、`inspectStagedZip`、`importStagedZip`、`exportToUri`）
- `container.diagLogger`: `DiagLogger`（`logFile` 位于 `filesDir/logs/zval_diag.log`，可通过 `FileProvider` authority `${BuildConfig.APPLICATION_ID}.fileprovider` 导出分享）
- `MinimapCoordTransform`（`com.zval.lineups.ui.components.MinimapCoordTransform`）：已实现并单测通过的 `computeFitRect`、`normalizedToScreen`、`screenToNormalized`、`clusterRadiusNormalized`、`markerVisualScale`，`MinimapCanvas.kt` 直接复用。
- `MainActivity.pendingImportUri`：`ACTION_VIEW` / `ACTION_SEND` 外部 `.zip`/`.zip.1` 已在 `MainActivity.kt` 接管并防重放，只需在 `ZvalNavGraph` 监听 `pendingImportUri` 弹出冲突策略对话框并调用 `clearPendingImportUri()`。

---

## 3. Phase 4 精确待写文件清单（对照 `docs/designs/zval.md` #49–#66）

1. `app/src/main/res/drawable/*.xml`（从 Figma SVG 导出的功能 VectorDrawable 图标）
2. `app/src/main/java/com/zval/lineups/ui/theme/{Color.kt, Typography.kt, Theme.kt}`
3. `app/src/main/java/com/zval/lineups/ui/ZvalViewModelFactory.kt`
4. `app/src/main/java/com/zval/lineups/ui/navigation/ZvalNavGraph.kt`（路由：`lookup`、`detail/{uuid}`、`editor?uuid={uuid}&mapUuid={mapUuid}&agentUuid={agentUuid}`、`settings`）
5. `app/src/main/java/com/zval/lineups/MainActivity.kt`（将占位 UI 替换为 `ZvalTheme { ZvalNavGraph(...) }`）
6. `app/src/main/java/com/zval/lineups/ui/components/MinimapCanvas.kt`
7. `app/src/main/java/com/zval/lineups/ui/lookup/{LookupViewModel.kt, LookupScreen.kt}`
8. `app/src/main/java/com/zval/lineups/ui/detail/{DetailViewModel.kt, DetailScreen.kt}`
9. `app/src/main/java/com/zval/lineups/ui/editor/{EditorViewModel.kt, EditorScreen.kt}`
10. `app/src/main/java/com/zval/lineups/ui/settings/{SettingsViewModel.kt, SettingsScreen.kt}`
11. `app/src/test/java/com/zval/lineups/ViewModelsTest.kt`
12. `SPEC.md`（顶部添加 Superseded 提示指向 `docs/designs/zval.md`）

---

## 4. 构建与验收命令（本机环境变量已配置）

```powershell
$env:JAVA_HOME = "C:\Users\ZxtPc\.rea-tools\jdk-21"
$env:ANDROID_HOME = "C:\Users\ZxtPc\AppData\Local\Android\Sdk"
.\gradlew.bat testDebugUnitTest compileDebugAndroidTestKotlin assembleRelease lintDebug
```
- 正式签名 APK 输出路径：`app/build/outputs/apk/release/app-release.apk`（已绑定 `keystore/zval-release.jks`，vivo 与真我真机可直接无损覆盖安装）。
