'use strict';
const { app, BrowserWindow, Tray, Menu, nativeImage, globalShortcut, screen } = require('electron');
const fs = require('node:fs');
const path = require('node:path');
const { Poller } = require('./poller');

const BASE_W = 380, BASE_H = 580;
const DEFAULTS = { x: null, y: null, scale: 1, locked: false, ink: 'white', visible: true, startWithWindows: false, onTop: true };
let settings = { ...DEFAULTS };
let win, tray, poller, lastState = null, bottomTimer = null, setPos = null;
const file = () => path.join(app.getPath('userData'), 'settings.json');

function load() { try { settings = { ...DEFAULTS, ...JSON.parse(fs.readFileSync(file(), 'utf8')) }; } catch { /* first run */ } }
function save() { try { fs.writeFileSync(file(), JSON.stringify(settings)); } catch { /* ignore */ } }

// "Desktop only" mode: Electron cannot embed a window in the wallpaper layer, so the window is kept at the very
// bottom of the normal window stack (above the wallpaper, below every app) with a native SetWindowPos call.
function sendToBottom() {
  if (process.platform !== 'win32' || !win || win.isDestroyed()) return;
  try {
    if (!setPos) {
      const koffi = require('koffi');
      setPos = koffi.load('user32.dll').func('bool __stdcall SetWindowPos(intptr_t hWnd, intptr_t after, int x, int y, int cx, int cy, uint flags)');
    }
    const hwnd = win.getNativeWindowHandle().readBigInt64LE();
    // HWND_BOTTOM = 1; SWP_NOSIZE|SWP_NOMOVE|SWP_NOACTIVATE = 0x13
    setPos(hwnd, 1, 0, 0, 0, 0, 0x13);
  } catch (e) { /* fall back to a plain non-topmost window */ }
}

function applyLayer() {
  if (!win) return;
  clearInterval(bottomTimer);
  if (settings.onTop) {
    win.setAlwaysOnTop(true, 'screen-saver');
  } else {
    win.setAlwaysOnTop(false);
    sendToBottom();
    bottomTimer = setInterval(sendToBottom, 1500);
  }
  buildMenu();
}

function applyLock() {
  if (!win) return;
  // Locked = click-through, so the widget never gets in the way. Unlocked = grabbable and draggable.
  win.setIgnoreMouseEvents(settings.locked, { forward: false });
  win.webContents.send('settings', settings);
  buildMenu();
}

function applyScale() {
  if (!win) return;
  win.webContents.setZoomFactor(settings.scale);
  const b = win.getBounds();
  win.setBounds({ x: b.x, y: b.y, width: Math.round(BASE_W * settings.scale), height: Math.round(BASE_H * settings.scale) });
}

function createWindow() {
  const wa = screen.getPrimaryDisplay().workArea;
  const w = Math.round(BASE_W * settings.scale), h = Math.round(BASE_H * settings.scale);
  const onScreen = settings.x !== null && screen.getAllDisplays().some((d) => settings.x >= d.bounds.x - 50 && settings.x < d.bounds.x + d.bounds.width - 50 && settings.y >= d.bounds.y - 50 && settings.y < d.bounds.y + d.bounds.height - 50);
  win = new BrowserWindow({
    width: w, height: h,
    x: onScreen ? settings.x : wa.x + wa.width - w - 24, y: onScreen ? settings.y : wa.y + 40,
    transparent: true, frame: false, hasShadow: false, resizable: false, skipTaskbar: true,
    alwaysOnTop: true, show: false, backgroundColor: '#00000000',
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false, sandbox: true },
  });
  win.setVisibleOnAllWorkspaces(true);
  win.loadFile(path.join(__dirname, 'renderer', 'index.html'));
  win.webContents.on('did-finish-load', () => { applyScale(); applyLock(); applyLayer(); if (settings.visible) win.showInactive(); });
  win.on('moved', () => { const [x, y] = win.getPosition(); settings.x = x; settings.y = y; save(); });
}

function buildMenu() {
  if (!tray) return;
  const scale = (label, v) => ({ label, type: 'radio', checked: settings.scale === v, click: () => { settings.scale = v; save(); applyScale(); } });
  tray.setContextMenu(Menu.buildFromTemplate([
    { label: settings.locked ? 'Locked (click-through)' : 'Unlocked (drag to move)', enabled: false },
    { label: 'Lock in place   Ctrl+Alt+L', type: 'checkbox', checked: settings.locked, click: toggleLock },
    { label: 'Show widget   Ctrl+Alt+H', type: 'checkbox', checked: settings.visible, click: toggleVisible },
    { label: 'Show', submenu: [
      { label: 'On top of other apps', type: 'radio', checked: settings.onTop, click: () => { settings.onTop = true; save(); applyLayer(); } },
      { label: 'On the desktop only (behind apps)', type: 'radio', checked: !settings.onTop, click: () => { settings.onTop = false; save(); applyLayer(); } },
    ] },
    { type: 'separator' },
    { label: 'Size', submenu: [scale('Small', 0.8), scale('Medium', 1), scale('Large', 1.25), scale('Extra large', 1.5)] },
    { label: 'Line colour', submenu: [
      { label: 'White (dark backgrounds)', type: 'radio', checked: settings.ink === 'white', click: () => { settings.ink = 'white'; save(); applyLock(); } },
      { label: 'Black (light backgrounds)', type: 'radio', checked: settings.ink === 'black', click: () => { settings.ink = 'black'; save(); applyLock(); } },
    ] },
    { label: 'Start with Windows', type: 'checkbox', checked: settings.startWithWindows, click: (i) => { settings.startWithWindows = i.checked; save(); app.setLoginItemSettings({ openAtLogin: i.checked }); } },
    { label: 'Reset position', click: () => { settings.x = settings.y = null; save(); const wa = screen.getPrimaryDisplay().workArea; win.setPosition(wa.x + wa.width - win.getBounds().width - 24, wa.y + 40); } },
    { type: 'separator' },
    { label: 'Quit', click: () => app.quit() },
  ]));
}

function toggleLock() { settings.locked = !settings.locked; save(); applyLock(); }
function toggleVisible() { settings.visible = !settings.visible; save(); settings.visible ? win.showInactive() : win.hide(); buildMenu(); }

if (!app.requestSingleInstanceLock()) app.quit();
app.whenReady().then(() => {
  load();
  createWindow();
  tray = new Tray(nativeImage.createFromPath(path.join(__dirname, '..', 'assets', 'icon.png')).resize({ width: 16, height: 16 }));
  tray.setToolTip('Cricket Field Widget');
  tray.on('click', toggleLock);
  buildMenu();
  globalShortcut.register('Control+Alt+L', toggleLock);
  globalShortcut.register('Control+Alt+H', toggleVisible);
  poller = new Poller();
  poller.on('state', (s) => { lastState = s; if (win && !win.isDestroyed()) win.webContents.send('state', s); });
  require('electron').ipcMain.on('ready', () => { win.webContents.send('settings', settings); if (lastState) win.webContents.send('state', lastState); });
  poller.start();
});
app.on('window-all-closed', () => {});
app.on('will-quit', () => { globalShortcut.unregisterAll(); if (poller) poller.stop(); });
