# githup Desktop（Windows 壳）

**这一版只做一件事：把 Android 包里那套 UI 和算法原封不动装进 Windows 窗口。**

- `web/` = 从 `githup-v1.2.22.apk` 的 `assets/web/` **逐字节提取**（47 个文件 / 3,101,063 字节）
  - `index.html`、8 份 CSS、36 个脚本、字体、图标、guard 清单全部未改
  - `ASSETS_SHA256.txt` 是逐文件指纹，`npm run verify:web` 一条命令复核
  - 所以：HyperOS 风格 UI、下载换道、SHA/guard 校验、静默更新比对、版本号裁决、日志清理、搜索页（已回退 1.2.20）、首页兜底加固……**全部沿用，没有重写**
- `src/main.ts` + `src/preload.ts` 是唯一新增的 TypeScript：开窗口 + 桌面等价的 `NativeBridge`（62 个方法名与 Android `JsBridge.java` 对齐）
- Android 端**一行没动**，APK 仍是 `Buwrt/githup-release` 出的那枚官方签名包

## 为什么不能「直接用现在的壳」

现在的壳是 Java + **Android 系统 WebView** + `@JavascriptInterface` 桥，里面调的是 `PackageManager`、签名证书校验、`BiometricPrompt`、通知/下载/安装 APK 等 Android 专有 API。Windows 没有这些，WebView 本身也是 Android 系统组件，壳搬不过去。

**但壳里装的东西能 100% 搬**：`assets/web` 是纯 HTML/CSS/JS，Electron 的 Chromium 直接加载即可。这就是「双壳一核」——Android 壳与 Windows 壳各自实现同名原生桥，共用同一份前端。

## 为什么 Electron 不能出 APK

Electron 官方目标平台是 **Windows / macOS / Linux**，把 Chromium + Node.js 打进桌面二进制，没有 Android target，也不生成 APK。所以：
- Windows 安装包 → 本仓库 Electron 出
- Android APK → 仍是原来那枚 Android 壳出的包（本仓库 Release 里一并附上，方便对照）

想要「一套 TypeScript 同时出两端」，可行的是 **Capacitor（Android）+ Electron/Capacitor-Electron（桌面）共用同一份 web 产物**，但那样 Android 侧会换成 Capacitor 壳、原生桥要重写，就不再是「现在的壳」。

## komi-store 为什么能发 Windows 版

它是 **Kotlin Multiplatform + Compose Multiplatform**（仓库 99.3% Kotlin，模块 `androidApp` / `composeApp` / `core`），从第一行起就按多平台架构写：Android 用 Jetpack Compose，桌面用 Compose Desktop（JVM），共享业务逻辑与部分 UI。**不是把 Android 的 WebView 壳搬到 Windows**，也没有用 Electron。代价是 UI 层要用 Compose 重写 —— 这与「UI 设计不能变」冲突，所以本项目不走这条路。

## 构建

```bash
npm ci
npm run build          # tsc -> build/main.js + build/preload.js
npm start              # 本机预览
npm run pack:win       # 产出 dist-win/githup-win32-x64/githup.exe
```

GitHub Actions `Build Windows portable` 在 `windows-latest` 上跑同一套命令，产出 `githup-v1.2.22-win-x64-portable.zip`，解压双击 `githup.exe` 即用（免安装）。

## 桌面桥的边界（如实列出）

真实现：`http` / `httpB64`（Node fetch，回传 `window.Native._cb`）、`getPref` / `setPref`、`appVersion` / `deviceInfo`、`copy` / `getClipboard` / `openExternal` / `openInApp`、文件与目录选择、缓存清理。

桌面无对应、按既有降级分支返回不可用：`installApkChecked`、`confirmDeviceCredential` / `confirmSystemLock` / `biometricCapability`（生物识别）、`apkSha256` / `certSha256`、`download` 系列、相机、TOTP 后台同步、应用库扫描、附件上传的部分通道。这些前端本来就有「拿不到就走别的路」的处理，不会白屏；但**桌面版不等于 Android 版全功能**，需要哪一块再按同名桥补桌面实现即可，前端仍不用改。

> Electron 便携包会自带一份 Chromium，体积约 80–150 MB；这是桌面壳的固有成本，与 Android 包 1.45 MB 不是一回事。
