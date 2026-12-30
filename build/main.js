"use strict";
var __createBinding = (this && this.__createBinding) || (Object.create ? (function(o, m, k, k2) {
    if (k2 === undefined) k2 = k;
    var desc = Object.getOwnPropertyDescriptor(m, k);
    if (!desc || ("get" in desc ? !m.__esModule : desc.writable || desc.configurable)) {
      desc = { enumerable: true, get: function() { return m[k]; } };
    }
    Object.defineProperty(o, k2, desc);
}) : (function(o, m, k, k2) {
    if (k2 === undefined) k2 = k;
    o[k2] = m[k];
}));
var __setModuleDefault = (this && this.__setModuleDefault) || (Object.create ? (function(o, v) {
    Object.defineProperty(o, "default", { enumerable: true, value: v });
}) : function(o, v) {
    o["default"] = v;
});
var __importStar = (this && this.__importStar) || (function () {
    var ownKeys = function(o) {
        ownKeys = Object.getOwnPropertyNames || function (o) {
            var ar = [];
            for (var k in o) if (Object.prototype.hasOwnProperty.call(o, k)) ar[ar.length] = k;
            return ar;
        };
        return ownKeys(o);
    };
    return function (mod) {
        if (mod && mod.__esModule) return mod;
        var result = {};
        if (mod != null) for (var k = ownKeys(mod), i = 0; i < k.length; i++) if (k[i] !== "default") __createBinding(result, mod, k[i]);
        __setModuleDefault(result, mod);
        return result;
    };
})();
Object.defineProperty(exports, "__esModule", { value: true });
/* githup desktop shell — main process (TypeScript)
 *
 * 只负责「开一个窗口 + 把 Android 侧的 NativeBridge 用桌面等价能力补上」。
 * web/ 目录是从 githup-v1.2.22.apk 的 assets/web 原样取出的，
 * index.html / CSS / 前端 JS 一个字节都不改 —— UI 设计与整体算法都在那里面。
 */
const electron_1 = require("electron");
const path = __importStar(require("node:path"));
const fs = __importStar(require("node:fs"));
const WEB = path.join(__dirname, '..', 'web');
const VERSION = '1.2.22';
let win = null;
function createWindow() {
    win = new electron_1.BrowserWindow({
        width: 440,
        height: 920,
        minWidth: 360,
        minHeight: 640,
        title: 'githup',
        backgroundColor: '#000000',
        autoHideMenuBar: true,
        webPreferences: {
            preload: path.join(__dirname, 'preload.js'),
            contextIsolation: true,
            nodeIntegration: false,
            sandbox: false,
            webSecurity: true,
            spellcheck: false
        }
    });
    electron_1.Menu.setApplicationMenu(null);
    win.loadFile(path.join(WEB, 'index.html'));
    // 外链交给系统浏览器，不让渲染进程自己开窗口
    win.webContents.setWindowOpenHandler(({ url }) => {
        if (/^https?:/i.test(url))
            electron_1.shell.openExternal(url);
        return { action: 'deny' };
    });
    win.webContents.on('will-navigate', (e, url) => {
        if (!url.startsWith('file://')) {
            e.preventDefault();
            if (/^https?:/i.test(url))
                electron_1.shell.openExternal(url);
        }
    });
    win.on('closed', () => { win = null; });
}
electron_1.app.whenReady().then(createWindow);
electron_1.app.on('window-all-closed', () => electron_1.app.quit());
/* ---------- 网络：等价于 Android 的 JsBridge.http ---------- */
async function request(a, asBase64) {
    try {
        const r = await fetch(String(a.url), {
            method: String(a.method || 'GET').toUpperCase(),
            headers: a.headers || {},
            body: a.body || undefined,
            redirect: 'follow',
            signal: AbortSignal.timeout(asBase64 ? 60000 : 30000)
        });
        const headers = {};
        r.headers.forEach((v, k) => { headers[k] = v; });
        const body = asBase64
            ? Buffer.from(await r.arrayBuffer()).toString('base64')
            : await r.text();
        return { code: r.status, body, headers: JSON.stringify(headers) };
    }
    catch (err) {
        return { code: 0, body: '', headers: JSON.stringify({ error: String(err && err.message || err) }) };
    }
}
electron_1.ipcMain.handle('native:http', (_e, a) => request(a, false));
electron_1.ipcMain.handle('native:httpB64', (_e, a) => request(a, true));
/* ---------- 偏好：等价于 Android 的 SharedPreferences ---------- */
const PREF_FILE = () => path.join(electron_1.app.getPath('userData'), 'prefs.json');
function readPrefs() {
    try {
        return JSON.parse(fs.readFileSync(PREF_FILE(), 'utf8'));
    }
    catch {
        return {};
    }
}
electron_1.ipcMain.handle('native:getPref', (_e, k, d) => {
    const p = readPrefs();
    return k in p ? p[k] : (d === undefined ? '' : d);
});
electron_1.ipcMain.handle('native:setPref', (_e, k, v) => {
    const p = readPrefs();
    p[k] = v;
    fs.mkdirSync(path.dirname(PREF_FILE()), { recursive: true });
    fs.writeFileSync(PREF_FILE(), JSON.stringify(p));
    return true;
});
/* ---------- 桌面等价的少量系统能力 ---------- */
electron_1.ipcMain.handle('native:info', () => ({
    appVersion: VERSION,
    deviceInfo: 'githup Desktop / Electron ' + process.versions.electron + ' / ' + process.platform,
    platform: 'desktop',
    // 桌面没有已安装 APK，返回空串让更新检测退化为只比版本号（不误报内容更新）
    apkSha256: '',
    certSha256: '',
    systemDark: false,
    safeInsets: '0,0,0,0'
}));
electron_1.ipcMain.handle('native:system', (_e, op, arg) => {
    try {
        if (op === 'copy') {
            electron_1.clipboard.writeText(String(arg || ''));
            return true;
        }
        if (op === 'getClipboard')
            return electron_1.clipboard.readText();
        if (op === 'openExternal') {
            if (/^https?:/i.test(String(arg)))
                electron_1.shell.openExternal(String(arg));
            return true;
        }
        if (op === 'openInApp') {
            if (String(arg))
                electron_1.shell.openPath(String(arg));
            return true;
        }
        if (op === 'clearCache') {
            if (win)
                win.webContents.session.clearCache();
            return true;
        }
        if (op === 'toast')
            return true;
    }
    catch { }
    return false;
});
electron_1.ipcMain.handle('native:dialog', async (_e, op, arg) => {
    if (!win)
        return null;
    if (op === 'pickFile') {
        const r = await electron_1.dialog.showOpenDialog(win, { properties: ['openFile'] });
        return r.canceled ? null : r.filePaths[0];
    }
    if (op === 'pickFolder' || op === 'pickDownloadDir') {
        const r = await electron_1.dialog.showOpenDialog(win, { properties: ['openDirectory'] });
        return r.canceled ? null : r.filePaths[0];
    }
    if (op === 'save' || op === 'exportLog' || op === 'saveLog' || op === 'saveImage') {
        const r = await electron_1.dialog.showSaveDialog(win, { defaultPath: String(arg || 'githup-export') });
        return r.canceled ? null : r.filePath;
    }
    return null;
});
