import Papa from 'papaparse';

/** Same rule as the server: a cell starting with = + - @ gets a leading quote so spreadsheets do not run it. */
export function safeCell(value) {
  const v = value == null ? '' : String(value);
  return /^[=+\-@]/.test(v) ? `'${v}` : v;
}

/** Builds CSV text with a UTF-8 BOM (Excel). Used when an export is too big for the server URL. */
export function toCsv(columns, rows) {
  const data = rows.map((r) => columns.map((c) => safeCell(r[c])));
  return `\uFEFF${Papa.unparse({ fields: columns.map(safeCell), data })}`;
}

export function downloadBlob(blob, filename) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
