/**
 * DNS Salary Tracker — Google Apps Script мост (тестовая версия).
 *
 * Что умеет:
 *  1) action=ping   — проверка связи, список листов книги и размер облачной истории.
 *  2) action=sheet  — точные строки листа по gid (как они отображаются в таблице, без склейки gviz и потери УСМ/СВМ).
 *  3) action=history (GET) — все облачные снимки истории (с любого телефона, в том числе за прошлые месяцы).
 *  4) action=saveSnapshots (POST) — сохранение снимков без дублей (upsert по дате + сотрудник + магазин).
 *
 * Настройка:
 *  - Создавать лучше из нужной таблицы: Расширения → Apps Script (тогда источник определяется сам).
 *    Для отдельного скрипта укажите SOURCE_SPREADSHEET_ID в Script Properties.
 *  - В Project Settings → Script Properties задайте API_TOKEN (придуманный вами секретный код).
 *  - История хранится в ОТДЕЛЬНОЙ закрытой таблице «DNS Salary History» — она создаётся автоматически
 *    и её ID записывается в Script Properties (HISTORY_SPREADSHEET_ID).
 *  - Publish / Deploy → Web app → Execute as: Me → Who has access: Anyone.
 */

var SCRIPT_VERSION = 1;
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

function readHistoryItems_() {
  var sheet = getHistorySheet_(true);
  var lastRow = sheet.getLastRow();
  if (lastRow < 2) return [];
  var values = sheet.getRange(2, 1, lastRow - 1, HISTORY_HEADERS.length).getValues();
  var items = [];
  for (var i = 0; i < values.length; i++) {
    var r = values[i];
    if (!String(r[1] || '').trim()) continue;
    items.push({
      key: String(r[0]),
      date: formatDate_(r[1]),
      employeeName: String(r[2] || ''),
      position: String(r[3] || ''),
      storeName: String(r[4] || ''),
      oklad: toNumber_(r[5]),
      fixedBonus: toNumber_(r[6]),
      totalBonus: toNumber_(r[7]),
      currentSalary: toNumber_(r[8]),
      forecastSalary: toNumber_(r[9]),
      bonusDetails: String(r[10] || ''),
      statsDetails: String(r[11] || ''),
      updatedAt: toNumber_(r[12]),
    });
  }
  return items;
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
  return { ok: false, error: 'Неизвестный action=' + action };
}

function handleSaveSnapshots_(items) {
  if (!items || !Array.isArray(items)) {
    return { ok: false, error: 'Поле items должно быть массивом снимков.' };
  }
  var lock = LockService.getScriptLock();
  lock.waitLock(25000);
  try {
    var sheet = getHistorySheet_(true);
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
      var updatedAt = toNumber_(it.updatedAt) || new Date().getTime();
      var prev = existing[key];
      if (prev && toNumber_(prev[12]) > updatedAt) continue; // не затираем более свежую запись с другого телефона
      existing[key] = [
        key, date, emp, String(it.position || ''), store,
        toNumber_(it.oklad), toNumber_(it.fixedBonus), toNumber_(it.totalBonus),
        toNumber_(it.currentSalary), toNumber_(it.forecastSalary),
        typeof it.bonusDetails === 'string' ? it.bonusDetails : '',
        typeof it.statsDetails === 'string' ? it.statsDetails : '',
        updatedAt,
      ];
      accepted++;
    }

    var out = Object.keys(existing).map(function (k) { return existing[k]; });
    out.sort(function (a, b) {
      var d = String(a[1]).localeCompare(String(b[1]));
      return d !== 0 ? d : String(a[2]).localeCompare(String(b[2]));
    });

    var clearRows = Math.max(lastRow - 1, 1);
    sheet.getRange(2, 1, clearRows, HISTORY_HEADERS.length).clearContent();
    if (out.length > 0) {
      sheet.getRange(2, 1, out.length, HISTORY_HEADERS.length).setValues(out);
    }
    return { ok: true, saved: accepted, total: out.length };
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
    return jsonOut({ ok: false, error: 'Неизвестный action=' + action });
  } catch (err) {
    return jsonOut({ ok: false, error: String(err && err.message ? err.message : err) });
  }
}
