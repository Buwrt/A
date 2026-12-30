"use strict";
Object.defineProperty(exports, "__esModule", { value: true });
/* githup desktop shell — preload (TypeScript)
 *
 * 在 contextIsolation 下把 window.NativeBridge 暴露给渲染进程，
 * 方法名与 Android 的 JsBridge.java 一一对应（62 个）。
 * 结果通过主世界的 window.Native._cb(id, status, body, headers) 回传，
 * 所以前端 api.js 完全不需要改 —— 这正是「整体算法不改变」的落点。
 */
const electron_1 = require("electron");
/** 在主世界执行回调：webFrame.executeJavaScript 走的是渲染进程主世界 */
function deliver(id, code, body, headers) {
    const js = 'window.Native && window.Native._cb(' +
        JSON.stringify(String(id)) + ',' + (Number(code) || 0) + ',' +
        JSON.stringify(body || '') + ',' + JSON.stringify(headers || '{}') + ')';
    try {
        electron_1.webFrame.executeJavaScript(js).catch(() => { });
    }
    catch { }
}
/** Android 侧 62 个 @JavascriptInterface 方法名，逐个对齐 */
const METHODS = [
    'addAccount', 'apkSha256', 'appVersion', 'biometricCapability', 'cancelHttp', 'certSha256',
    'checkNotificationsNow', 'clearCache', 'confirmDeviceCredential', 'confirmSystemLock', 'copy',
    'deviceInfo', 'download', 'downloadStatus', 'exportLog', 'getClipboard', 'getDownloadDir', 'getPref',
    'getSavedToken', 'getToken', 'haptic', 'hmacSha1', 'http', 'httpB64', 'imageProxyReady',
    'installApkChecked', 'libAdd', 'libList', 'listAccounts', 'listFolder', 'logError', 'logNote',
    'makeKeystore', 'openExternal', 'openInApp', 'pickDownloadDir', 'pickFile', 'pickFolder',
    'prefetchImages', 'readFileBase64', 'removeAccount', 'requestCamera', 'safeInsets', 'saveImage',
    'saveLog', 'setDeviceLock', 'setDownloadDir', 'setPref', 'setSavedToken', 'setStatusBar', 'setToken',
    'share', 'shareLog', 'switchAccount', 'switchAccountByToken', 'systemDark',
    'totpBackgroundEnabled', 'totpSync', 'uploadBinary', 'uploadMultipart', 'uploadMultipartB64', 'uploadRaw'
];
const api = {};
// 默认：桌面无对应的能力给安全返回值，绝不抛异常打断 UI
for (const m of METHODS)
    api[m] = () => (m === 'apkSha256' || m === 'certSha256' ? '' : false);
/* ---- 真转发的几个 ---- */
api.http = (id, method, url, body, headersJson) => {
    let headers = {};
    try {
        headers = JSON.parse(headersJson || '{}');
    }
    catch { }
    electron_1.ipcRenderer.invoke('native:http', { id, method, url, body, headers })
        .then((r) => deliver(id, r.code, r.body, r.headers))
        .catch((e) => deliver(id, 0, '', JSON.stringify({ error: String(e) })));
};
api.httpB64 = (id, url, headersJson) => {
    let headers = {};
    try {
        headers = JSON.parse(headersJson || '{}');
    }
    catch { }
    electron_1.ipcRenderer.invoke('native:httpB64', { id, method: 'GET', url, headers })
        .then((r) => deliver(id, r.code, r.body, r.headers))
        .catch((e) => deliver(id, 0, '', JSON.stringify({ error: String(e) })));
};
api.appVersion = () => '1.2.22';
api.deviceInfo = () => 'githup Desktop / Electron / win32';
api.systemDark = () => false;
api.safeInsets = () => '0,0,0,0';
api.apkSha256 = () => '';
api.certSha256 = () => '';
api.getPref = (k, d) => electron_1.ipcRenderer.invoke('native:getPref', k, d);
api.setPref = (k, v) => electron_1.ipcRenderer.invoke('native:setPref', k, v);
api.copy = (s) => electron_1.ipcRenderer.invoke('native:system', 'copy', s);
api.getClipboard = () => electron_1.ipcRenderer.invoke('native:system', 'getClipboard');
api.openExternal = (u) => electron_1.ipcRenderer.invoke('native:system', 'openExternal', u);
api.openInApp = (p) => electron_1.ipcRenderer.invoke('native:system', 'openInApp', p);
api.clearCache = () => electron_1.ipcRenderer.invoke('native:system', 'clearCache');
api.pickFile = () => electron_1.ipcRenderer.invoke('native:dialog', 'pickFile');
api.pickFolder = () => electron_1.ipcRenderer.invoke('native:dialog', 'pickFolder');
api.pickDownloadDir = () => electron_1.ipcRenderer.invoke('native:dialog', 'pickDownloadDir');
api.exportLog = (n) => electron_1.ipcRenderer.invoke('native:dialog', 'exportLog', n);
api.saveLog = (n) => electron_1.ipcRenderer.invoke('native:dialog', 'saveLog', n);
api.saveImage = (n) => electron_1.ipcRenderer.invoke('native:dialog', 'saveImage', n);
// 桌面没有 APK 安装器 / 生物识别：明确返回不可用，让前端走既有的降级分支
api.installApkChecked = () => false;
api.confirmDeviceCredential = () => false;
api.confirmSystemLock = () => false;
api.biometricCapability = () => 'none';
api.cancelHttp = () => 0;
api.prefetchImages = () => false;
api.checkNotificationsNow = () => false;
api.downloadStatus = () => '';
api.libList = () => '[]';
api.listAccounts = () => '[]';
api.listFolder = () => '[]';
api.getDownloadDir = () => '';
api.getToken = () => '';
api.getSavedToken = () => '';
electron_1.contextBridge.exposeInMainWorld('NativeBridge', api);
