/**
 * DNS Salary Tracker — Google Apps Script мост (тестовая версия).
 *
 * Что умеет:
 *  1) action=ping   — проверка связи, список листов книги и размер облачной истории.
 *  2) action=sheet  — точные строки листа по gid (как они отображаются в таблице, без склейки gviz и потери УСМ/СВМ).
 *  3) action=history (GET) — все облачные снимки истории (с любого телефона, в том числе за прошлые месяцы).
 *  4) action=saveSnapshots (POST) — дописывание новых дат без перезаписи уже зафиксированной истории (ключ дата + сотрудник + магазин).
 *
 * Настройка:
 *  - Создавать лучше из нужной таблицы: Расширения → Apps Script (тогда источник определяется сам).
 *    Для отдельного скрипта укажите SOURCE_SPREADSHEET_ID в Script Properties.
 *  - В Project Settings → Script Properties задайте API_TOKEN (придуманный вами секретный код).
 *  - История хранится в ОТДЕЛЬНОЙ закрытой таблице «DNS Salary History» — она создаётся автоматически
 *    и её ID записывается в Script Properties (HISTORY_SPREADSHEET_ID).
 *  - Publish / Deploy → Web app → Execute as: Me → Who has access: Anyone.
 */

var SCRIPT_VERSION = 5;
var HISTORY_SHEET_NAME = 'snapshots';
var HISTORY_HEADERS = [
  'key', 'date', 'employeeName', 'position', 'storeName',
  'oklad', 'fixedBonus', 'totalBonus', 'currentSalary', 'forecastSalary',
  'bonusDetails', 'statsDetails', 'updatedAt',
];

function jsonOut(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}

function getExpectedToken_() {
  return String(PropertiesService.getScriptProperties().getProperty('API_TOKEN') || '').trim();
}

function checkToken_(token) {
  var expected = getExpectedToken_();
  if (!expected) {
    return 'В Script Properties не задан API_TOKEN. Добавьте свой секретный код в настройках проекта Apps Script.';
  }
  if (String(token || '').trim() !== expected) {
    return 'Неверный токен доступа (параметр token).';
  }
  return null;
}

function getSourceSpreadsheet_() {
  var active = SpreadsheetApp.getActiveSpreadsheet();
  if (active) return active;
  var id = PropertiesService.getScriptProperties().getProperty('SOURCE_SPREADSHEET_ID');
  if (id) return SpreadsheetApp.openById(id);
  throw new Error('Не найдена таблица-источник. Создайте скрипт через Расширения → Apps Script в вашей таблице или задайте SOURCE_SPREADSHEET_ID в Script Properties.');
}

function getHistorySheet_(createIfMissing) {
  var props = PropertiesService.getScriptProperties();
  var id = props.getProperty('HISTORY_SPREADSHEET_ID');
  var ss = id ? SpreadsheetApp.openById(id) : null;
  if (!ss) {
    ss = SpreadsheetApp.create('DNS Salary History');
    props.setProperty('HISTORY_SPREADSHEET_ID', ss.getId());
  }
  var sheet = ss.getSheetByName(HISTORY_SHEET_NAME);
  if (!sheet) {
    var first = ss.getSheets()[0];
    if (first && first.getLastRow() <= 1) {
      sheet = first;
      sheet.setName(HISTORY_SHEET_NAME);
    } else {
      sheet = ss.insertSheet(HISTORY_SHEET_NAME);
    }
  }
  var lastRow = sheet.getLastRow();
  if (lastRow === 0) {
    sheet.getRange(1, 1, 1, HISTORY_HEADERS.length).setValues([HISTORY_HEADERS]);
  }
  return sheet;
}

function formatDate_(value) {
  if (value instanceof Date) {
    return Utilities.formatDate(value, Session.getScriptTimeZone(), 'yyyy-MM-dd');
  }
  return String(value || '').trim();
}

function toNumber_(value) {
  if (typeof value === 'number') return Math.round(value);
  var s = String(value == null ? '' : value).replace(/[\s  ₽]/g, '').replace(',', '.');
  var n = parseFloat(s);
  return isNaN(n) ? 0 : Math.round(n);
}

function normKeyPart_(value) {
  return String(value || '').trim().toLowerCase().replace(/\s+/g, ' ');
}

function makeSnapshotKey_(date, employeeName, storeName) {
  return date + '|' + normKeyPart_(employeeName) + '|' + normKeyPart_(storeName);
}

function listSourceSheets_() {
  var ss = getSourceSpreadsheet_();
  return ss.getSheets().map(function (sh) {
    return { name: sh.getName(), gid: String(sh.getSheetId()) };
  });
}

function getMonthSheet_(monthKey, createIfMissing) {
  var ss = getHistorySpreadsheet_();
  var name = /^\d{4}-\d{2}$/.test(String(monthKey)) ? String(monthKey) : '2026-01';
  var sheet = ss.getSheetByName(name);
  if (!sheet && createIfMissing) {
    sheet = ss.insertSheet(name);
    sheet.getRange(1, 1, 1, HISTORY_HEADERS.length).setValues([HISTORY_HEADERS]);
  }
  return sheet;
}

function getHistorySpreadsheet_() {
  var props = PropertiesService.getScriptProperties();
  var id = props.getProperty('HISTORY_SPREADSHEET_ID');
  var ss = id ? SpreadsheetApp.openById(id) : SpreadsheetApp.create('DNS Salary History');
  if (!props.getProperty('HISTORY_SPREADSHEET_ID')) props.setProperty('HISTORY_SPREADSHEET_ID', ss.getId());
  return ss;
}

function rowToHistoryItem_(r) {
  return {
    key: String(r[0]),
    date: formatDate_(r[1]),
    employeeName: String(r[2] || ''),
    position: String(r[3] || ''),
    storeName: String(r[4] || ''),
    oklad: exactNum_(r[5]),
    fixedBonus: exactNum_(r[6]),
    totalBonus: exactNum_(r[7]),
    currentSalary: exactNum_(r[8]),
    forecastSalary: exactNum_(r[9]),
    bonusDetails: String(r[10] || ''),
    statsDetails: String(r[11] || ''),
    updatedAt: toNumber_(r[12]),
  };
}

function readSheetItems_(sheet) {
  if (!sheet) return [];
  var lastRow = sheet.getLastRow();
  if (lastRow < 2) return [];
  var values = sheet.getRange(2, 1, lastRow - 1, HISTORY_HEADERS.length).getValues();
  var out = [];
  for (var i = 0; i < values.length; i++) {
    if (!String(values[i][1] || '').trim()) continue;
    out.push(rowToHistoryItem_(values[i]));
  }
  return out;
}

function totalHistoryCount_() {
  var ss = getHistorySpreadsheet_();
  var sheets = ss.getSheets();
  var n = 0;
  for (var i = 0; i < sheets.length; i++) {
    var nm = sheets[i].getName();
    if (/^\d{4}-\d{2}$/.test(nm) || nm === HISTORY_SHEET_NAME) {
      var lr = sheets[i].getLastRow();
      if (lr > 1) n += lr - 1;
    }
  }
  return n;
}

// Перенос старых записей из общего листа snapshots на вкладки YYYY-MM (один раз, под замком).
function migrateLegacyIfNeeded_() {
  var props = PropertiesService.getScriptProperties();
  if (props.getProperty('LEGACY_MIGRATED') === '1') return;
  var ss = getHistorySpreadsheet_();
  var legacy = ss.getSheetByName(HISTORY_SHEET_NAME);
  if (legacy && legacy.getLastRow() >= 2) {
    var oldRows = readSheetItems_(legacy);
    var byMonth = {};
    for (var i = 0; i < oldRows.length; i++) {
      var mk = oldRows[i].date.slice(0, 7);
      if (!/^\d{4}-\d{2}$/.test(mk)) continue;
      if (!byMonth[mk]) byMonth[mk] = [];
      byMonth[mk].push(oldRows[i]);
    }
    for (var m in byMonth) {
      mergeRowsIntoMonthSheet_(getMonthSheet_(m, true), byMonth[m]);
    }
    legacy.getRange(2, 1, legacy.getLastRow() - 1, HISTORY_HEADERS.length).clearContent();
  }
  props.setProperty('LEGACY_MIGRATED', '1');
}

function readHistoryItems_() {
  var ss = getHistorySpreadsheet_();
  var sheets = ss.getSheets();
  var out = [];
  for (var i = 0; i < sheets.length; i++) {
    var nm = sheets[i].getName();
    if (/^\d{4}-\d{2}$/.test(nm) || nm === HISTORY_SHEET_NAME) {
      out = out.concat(readSheetItems_(sheets[i]));
    }
  }
  return out;
}

function handleGet_(params) {
  var action = String(params.action || 'ping');
  if (action === 'ping') {
    var hist = readHistoryItems_();
    return {
      ok: true,
      version: SCRIPT_VERSION,
      sheets: listSourceSheets_(),
      historyCount: hist.length,
    };
  }
  if (action === 'sheet') {
    var gid = params.gid != null ? String(params.gid) : null;
    var name = params.name != null ? String(params.name) : null;
    var sheets = getSourceSpreadsheet_().getSheets();
    var target = null;
    for (var i = 0; i < sheets.length; i++) {
      if ((gid && String(sheets[i].getSheetId()) === gid) || (name && sheets[i].getName() === name)) {
        target = sheets[i];
        break;
      }
    }
    if (!target) return { ok: false, error: 'Лист не найден по gid=' + gid + ' name=' + name };
    var lastRow = target.getLastRow();
    var lastCol = Math.min(Math.max(target.getLastColumn(), 1), 250);
    if (lastRow < 1) return { ok: true, name: target.getName(), gid: String(target.getSheetId()), rows: [] };
    var display = target.getRange(1, 1, lastRow, lastCol).getDisplayValues();
    var raw = target.getRange(1, 1, lastRow, lastCol).getValues();
    // Для ячеек с типом Date гарантируем год из 4 цифр в первой колонке, чтобы парсер даты видел dd.MM.yyyy.
    for (var r = 0; r < display.length; r++) {
      if (raw[r][0] instanceof Date) {
        var cell = String(display[r][0] || '');
        if (!/\d{4}/.test(cell)) {
          display[r][0] = Utilities.formatDate(raw[r][0], Session.getScriptTimeZone(), 'dd.MM.yyyy');
        }
      }
    }
    return {
      ok: true,
      name: target.getName(),
      gid: String(target.getSheetId()),
      rows: display,
    };
  }
  if (action === 'history') {
    var all = readHistoryItems_();
    var from = params.from ? String(params.from) : null;
    var to = params.to ? String(params.to) : null;
    var filtered = all.filter(function (it) {
      if (from && it.date < from) return false;
      if (to && it.date > to) return false;
      return true;
    });
    return { ok: true, count: filtered.length, items: filtered };
  }
  if (action === 'sheetRaw') {
    var gidR = params.gid != null ? String(params.gid) : null;
    var nameR = params.name ? String(params.name) : null;
    var shR = null;
    var allSh = getSourceSpreadsheet_().getSheets();
    for (var k = 0; k < allSh.length; k++) {
      if ((gidR && String(allSh[k].getSheetId()) === gidR) || (nameR && allSh[k].getName() === nameR)) { shR = allSh[k]; break; }
    }
    if (!shR) return { ok: false, error: 'Лист для sheetRaw не найден' };
    var mat = readMirrorMatrix_(shR);
    var cleanVals = mat.values.map(function (r) {
      return r.map(function (v) { return v instanceof Date ? Utilities.formatDate(v, Session.getScriptTimeZone(), 'yyyy-MM-dd HH:mm:ss') : v; });
    });
    return { ok: true, name: shR.getName(), values: cleanVals, display: mat.display };
  }
  return { ok: false, error: 'Неизвестный action=' + action };
}


/* ---------- Режим «Зеркало таблицы» и автопилот архива (тест) ---------- */

var MIRROR_MAX_ROWS = 150; // верхняя таблица сотрудников; боковая статистика начинается с колонки 40 (AM)
var MIRROR_MAX_COLS = 40;  // колонки 0..39: от «Сотрудник» до «Премия для переноса в 1С»

function exactNum_(v) {
  if (typeof v === 'number' && isFinite(v)) return v;
  var s = String(v == null ? '' : v).replace(/[\s\u00A0\u202F₽]/g, '').replace(',', '.');
  var n = parseFloat(s);
  return isNaN(n) ? 0 : n;
}

function cleanHeaderLabel_(raw) {
  var text = String(raw || '').trim().replace(/\s+/g, ' ');
  text = text.replace(/^[▼\s]+/, '').trim();
  if (text.toLowerCase().indexOf('статистика ') === 0) {
    var rest = text.substring(text.indexOf(' ') + 1).trim();
    if (rest.toLowerCase().indexOf('кол-во') === 0 || rest.toLowerCase().indexOf('объ') === 0) text = rest;
  }
  return text;
}

function isStatNorm_(h) {
  return h.indexOf('кол-во') === 0 || h.indexOf('объем') === 0 || h.indexOf('объём') === 0;
}

function isStoreSheetName_(name) {
  var t = String(name || '').trim();
  if (!t || t.indexOf('.') === 0) return false;
  if (/^\d+$/.test(t)) return false;
  return true;
}

function formatDateFromCell_(v) {
  if (v instanceof Date) return Utilities.formatDate(v, Session.getScriptTimeZone(), 'yyyy-MM-dd');
  var m = String(v || '').match(/(\d{2})\.(\d{2})\.(\d{4})/);
  if (m) return m[3] + '-' + m[2] + '-' + m[1];
  var mIso = String(v || '').match(/(\d{4})-(\d{2})-(\d{2})/);
  if (mIso) return mIso[1] + '-' + mIso[2] + '-' + mIso[3];
  return '';
}

function readMirrorMatrix_(sh) {
  var lr = Math.min(Math.max(sh.getLastRow(), 1), MIRROR_MAX_ROWS);
  var lc = Math.min(Math.max(sh.getLastColumn(), 1), MIRROR_MAX_COLS);
  var rng = sh.getRange(1, 1, lr, lc);
  return { values: rng.getValues(), display: rng.getDisplayValues() };
}

function parseStoreMirror_(raw, display) {
  var headerRow = -1;
  for (var r = 0; r < raw.length; r++) {
    for (var c = 0; c < raw[r].length; c++) {
      if (String(display[r][c] || '').trim().toLowerCase() === 'текущая зп') { headerRow = r; break; }
    }
    if (headerRow >= 0) break;
  }
  if (headerRow < 0) return { ok: false, reason: 'Не найдена шапка «Текущая ЗП»' };

  var headers = display[headerRow].map(cleanHeaderLabel_);
  var norms = headers.map(function (h) { return h.toLowerCase(); });
  function idx(pred) {
    for (var i = 0; i < norms.length; i++) if (pred(norms[i])) return i;
    return -1;
  }
  var roleIdx = idx(function (h) { return h === 'роль' || h.slice(-5) === ' роль'; });
  var okladIdx = idx(function (h) { return h === 'оклад'; });
  var fixIdx = idx(function (h) { return h === 'фикс премия за уровень'; });
  var totalIdx = idx(function (h) { return h === 'премия общая' || h.slice(-12) === ' премия общая'; });
  var curIdx = idx(function (h) { return h === 'текущая зп'; });
  var fcIdx = idx(function (h) { return h === 'прогноз зп'; });

  var date = '';
  for (var dr = headerRow; dr >= Math.max(0, headerRow - 4) && !date; dr--) {
    date = formatDateFromCell_(raw[dr][0]) || formatDateFromCell_(display[dr][0]);
  }
  if (!date) return { ok: false, reason: 'Не найдена дата среза в шапке' };

  var bonusCols = [];
  var bStart = (fcIdx >= 0 ? fcIdx : curIdx) + 1;
  for (var b = bStart; b < norms.length; b++) {
    var h = norms[b];
    if (h.indexOf('доля') === 0 || isStatNorm_(h) || h.indexOf('премия для') === 0) break;
    if (h.indexOf('премия за ') === 0) bonusCols.push(b);
  }

  var statCols = [];
  var statStart = idx(isStatNorm_);
  var trIdx = idx(function (h) { return h.indexOf('премия для переноса') === 0; });
  if (statStart >= 0) {
    var end = trIdx >= 0 ? trIdx : norms.length;
    for (var s = statStart; s < end; s++) if (isStatNorm_(norms[s])) statCols.push(s);
  }

  var items = [];
  var excluded = ['тсо/ксо', 'нет роли', '▼'];
  for (var row = headerRow + 1; row < raw.length; row++) {
    var name = String(raw[row][0] != null ? raw[row][0] : '').trim();
    if (!name) continue;
    var nameLower = name.toLowerCase();
    if (name.indexOf('▼') !== -1 || nameLower.indexOf('рублей за') === 0 || nameLower === 'категория') break;
    var role = roleIdx >= 0 ? String(raw[row][roleIdx] != null ? raw[row][roleIdx] : '').trim() : '';
    var roleNorm = role.toLowerCase();
    var oklad = exactNum_(raw[row][okladIdx]);
    var cur = exactNum_(raw[row][curIdx]);
    var isStaff = roleNorm.indexOf('усм') === 0 || roleNorm.indexOf('свм') === 0;
    var hasSalary = cur > 0 || oklad > 0;
    if (roleIdx >= 0 && (excluded.indexOf(roleNorm) !== -1 || !role)) continue;
    if (roleIdx >= 0 && !isStaff && !hasSalary) continue;
    if (name.split(/\s+/).length < 2) continue;

    var bonuses = {};
    for (var bi = 0; bi < bonusCols.length; bi++) {
      var col = bonusCols[bi];
      bonuses[headers[col]] = exactNum_(raw[row][col]);
    }
    var stats = [];
    for (var si = 0; si < statCols.length; si++) {
      var scol = statCols[si];
      var dv = String(display[row][scol] != null ? display[row][scol] : '').trim();
      if (dv !== '') stats.push({ label: headers[scol], value: dv });
    }
    items.push({
      date: date,
      employeeName: name,
      position: role,
      oklad: oklad,
      fixedBonus: exactNum_(raw[row][fixIdx]),
      totalBonus: exactNum_(raw[row][totalIdx]),
      currentSalary: cur,
      forecastSalary: exactNum_(raw[row][fcIdx]),
      bonusDetails: JSON.stringify(bonuses),
      statsDetails: JSON.stringify(stats),
      updatedAt: new Date().getTime(),
    });
  }
  return { ok: true, date: date, items: items };
}

function hashString_(str) {
  var h = 2166136261;
  for (var i = 0; i < str.length; i++) {
    h ^= str.charCodeAt(i);
    h = (h * 16777619) >>> 0;
  }
  return h.toString(16) + ':' + str.length;
}

function getAutoHashes_() {
  var raw = PropertiesService.getScriptProperties().getProperty('AUTO_ARCHIVE_HASHES');
  if (!raw) return {};
  try { return JSON.parse(raw) || {}; } catch (e) { return {}; }
}

function mergeRowsIntoMonthSheet_(sheet, items, onlyNew) {
  var lastRow = sheet.getLastRow();
  var existing = {};
  if (lastRow >= 2) {
    var rows = sheet.getRange(2, 1, lastRow - 1, HISTORY_HEADERS.length).getValues();
    for (var i = 0; i < rows.length; i++) {
      var k = String(rows[i][0] || '');
      if (k) existing[k] = rows[i];
    }
  }
  var accepted = 0;
  for (var j = 0; j < items.length; j++) {
    var it = items[j] || {};
    var date = formatDate_(it.date);
    var emp = String(it.employeeName || '').trim();
    var store = String(it.storeName || '').trim();
    if (!/^\d{4}-\d{2}-\d{2}$/.test(date) || !emp) continue;
    var key = makeSnapshotKey_(date, emp, store);
    var updatedAt = exactNum_(it.updatedAt) || new Date().getTime();
    var prev = existing[key];
    // История по дате неизменяема: уже сохранённый день никогда не перезаписываем срезом с тем же A2.
    if (prev && onlyNew) continue;
    if (prev && toNumber_(prev[12]) > updatedAt) continue;
    existing[key] = [
      key, date, emp, String(it.position || ''), store,
      exactNum_(it.oklad), exactNum_(it.fixedBonus), exactNum_(it.totalBonus),
      exactNum_(it.currentSalary), exactNum_(it.forecastSalary),
      typeof it.bonusDetails === 'string' ? it.bonusDetails : '',
      typeof it.statsDetails === 'string' ? it.statsDetails : '',
      updatedAt,
    ];
    accepted++;
  }
  if (accepted === 0) return { saved: 0, total: lastRow - 1 };
  var out = Object.keys(existing).map(function (k) { return existing[k]; });
  out.sort(function (a, b) {
    var d = String(a[1]).localeCompare(String(b[1]));
    return d !== 0 ? d : String(a[2]).localeCompare(String(b[2]));
  });
  var clearRows = Math.max(lastRow - 1, 1);
  sheet.getRange(2, 1, clearRows, HISTORY_HEADERS.length).clearContent();
  sheet.getRange(2, 1, out.length, HISTORY_HEADERS.length).setValues(out);
  return { saved: accepted, total: out.length };
}

function saveItemsCore_(items, onlyNew) {
  // Перед сохранением убеждаемся, что старые записи перенесены в месячные вкладки.
  migrateLegacyIfNeeded_();
  var byMonth = {};
  for (var i = 0; i < (items || []).length; i++) {
    var d = formatDate_(items[i] && items[i].date);
    if (!/^\d{4}-\d{2}-\d{2}$/.test(d)) continue;
    var mk = d.slice(0, 7);
    if (!byMonth[mk]) byMonth[mk] = [];
    byMonth[mk].push(items[i]);
  }
  var saved = 0;
  for (var mk in byMonth) {
    var res = mergeRowsIntoMonthSheet_(getMonthSheet_(mk, true), byMonth[mk], onlyNew === true);
    saved += res.saved;
  }
  return { saved: saved, total: totalHistoryCount_() };
}

function runAutoArchiveInternal_(force, onlySheetName) {
  var ss = getSourceSpreadsheet_();
  var sheets = ss.getSheets();
  var hashes = getAutoHashes_();
  var changedItems = [];
  var report = { readSheets: 0, changedSheets: 0, skippedUnchanged: 0, skippedInvalid: [], stores: [] };

  for (var i = 0; i < sheets.length; i++) {
    var sh = sheets[i];
    var name = sh.getName();
    if (!isStoreSheetName_(name)) continue;
    if (onlySheetName && name !== onlySheetName) continue;
    report.readSheets++;
    var matrix = readMirrorMatrix_(sh);
    var parsed = parseStoreMirror_(matrix.values, matrix.display);
    if (!parsed.ok || parsed.items.length === 0) {
      report.skippedInvalid.push(name + ': ' + (parsed.reason || '0 сотрудников УСМ/СВМ'));
      continue;
    }
    var signature = hashString_(JSON.stringify(matrix.values));
    if (!force && hashes[name] === signature) {
      report.skippedUnchanged++;
      continue;
    }
    for (var k = 0; k < parsed.items.length; k++) {
      var item = parsed.items[k];
      item.storeName = name;
      changedItems.push(item);
    }
    hashes[name] = signature;
    report.changedSheets++;
    report.stores.push(name + ' (' + parsed.items.length + ' чел., дата ' + parsed.date + ')');
  }

  var writeRes = { saved: 0, total: totalHistoryCount_() };
  if (changedItems.length > 0) {
    var lock = LockService.getScriptLock();
    lock.waitLock(25000);
    try {
      writeRes = saveItemsCore_(changedItems, true);
    } finally {
      lock.releaseLock();
    }
    PropertiesService.getScriptProperties().setProperty('AUTO_ARCHIVE_HASHES', JSON.stringify(hashes));
  }
  return {
    ok: true,
    readSheets: report.readSheets,
    changedSheets: report.changedSheets,
    skippedUnchanged: report.skippedUnchanged,
    skippedInvalid: report.skippedInvalid,
    itemsSentToArchive: changedItems.length,
    saved: writeRes.saved,
    historyTotal: writeRes.total,
    stores: report.stores,
  };
}

// Для триггера — строго без параметров (GAS передаёт event-объект первым аргументом).
function runAutoArchive() {
  return runAutoArchiveInternal_(false, null);
}

function handleSaveSnapshots_(items) {
  if (!items || !Array.isArray(items)) {
    return { ok: false, error: 'Поле items должно быть массивом снимков.' };
  }
  var lock = LockService.getScriptLock();
  lock.waitLock(25000);
  try {
    var res = saveItemsCore_(items, true);
    return { ok: true, saved: res.saved, total: res.total };
  } finally {
    lock.releaseLock();
  }
}

function doGet(e) {
  var params = (e && e.parameter) || {};
  var tokenError = checkToken_(params.token);
  if (tokenError) return jsonOut({ ok: false, error: tokenError });
  try {
    return jsonOut(handleGet_(params));
  } catch (err) {
    return jsonOut({ ok: false, error: String(err && err.message ? err.message : err) });
  }
}

function doPost(e) {
  try {
    var body = {};
    if (e && e.postData && e.postData.contents) {
      body = JSON.parse(e.postData.contents);
    }
    var queryToken = e && e.parameter ? e.parameter.token : null;
    var tokenError = checkToken_(body.token || queryToken);
    if (tokenError) return jsonOut({ ok: false, error: tokenError });
    var action = String(body.action || 'saveSnapshots');
    if (action === 'saveSnapshots') {
      return jsonOut(handleSaveSnapshots_(body.items));
    }
    if (action === 'runAutoArchive') {
      return jsonOut(runAutoArchiveInternal_(!!body.force, body.sheetName ? String(body.sheetName) : null));
    }

    return jsonOut({ ok: false, error: 'Неизвестный action=' + action });
  } catch (err) {
    return jsonOut({ ok: false, error: String(err && err.message ? err.message : err) });
  }
}
