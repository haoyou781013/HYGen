# HYGen

米游社账号 + 原神战绩 Android 应用，Kotlin + Jetpack Compose（聊天室同款 UI）。

- 包名：`com.hy.hygen`（minSdk 28 / targetSdk 36）
- 当前版本：0.1.0（versionCode 1）
- 默认分支：`ui`
- 仓库：GitHub [`haoyou781013/HYGen`](https://github.com/haoyou781013/HYGen)

## 功能

- **米游社登录**：账号密码登录（PassportApi）、极验 GT 验证（WebView，`assets/gt.js` + `hygen_gt.html`）
- **账号管理**：多账号保存/切换、游戏角色列表
- **原神战绩**：角色列表、深境螺旋等（米游社战绩接口，带 DS 签名 `Ds` / `DsV2`、设备指纹 `DeviceFp`）
- **抽卡记录**：抽卡链接解析（`GachaUrl`）
- **界面**：总览 / 米游社 / 设置 三页 + 登录页，Compose 聊天室风格（玻璃胶囊底栏）

> 已知问题：战绩接口目前返回 `retcode 1034`（风控），待解。

## 构建

需要 JDK 17、Android SDK 36。

```bash
./gradlew :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

## 目录

- `app/src/main/java/com/hy/hygen/` —— `MainActivity`、`HgApp`、`UiState`
- `app/src/main/java/com/hy/hygen/hoyo/` —— 米游社接口层（`net/`：PassportApi、GenshinRecordApi、TakumiApi、Ds/DsV2、DeviceFp、GachaUrl；`core/`：模型与偏好；`data/`：`AccountRepository`）
- `app/src/main/java/com/hy/hygen/ui/` —— `AppShell`、`LoginScreen`、`GtVerifyDialog`、`pages/`（总览/米游社/设置）、主题
- `app/src/main/assets/` —— 极验 GT 验证用 `gt.js`、`hygen_gt.html`
