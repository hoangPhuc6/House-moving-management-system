#!/usr/bin/env node
// Chuyển file schema của leader (SE100_DB_Final.sql) thành migration V1__schema.sql.
//
// Quy ước đã chốt: enum định nghĩa trong Java, DB lưu varchar. Vì vậy script chỉ làm 2 việc:
//   1. Bỏ các khối CREATE TYPE ... AS ENUM.
//   2. Cột có kiểu là một enum ở trên đổi thành varchar(50), giữ nguyên DEFAULT / NOT NULL.
// Mọi dòng khác giữ nguyên từng ký tự.
//
// Chạy (từ thư mục backend):
//   node scripts/convert-leader-schema.js "../docs/thay doi/SE100_DB_Final.sql"
//
// Kết quả:
//   src/main/resources/db/migration/V1__schema.sql
//   scripts/convert-leader-schema.report.md   (bảng so sánh + danh sách giá trị enum để đối chiếu với Java)
// Script tự kiểm tra và dừng với mã lỗi nếu kết quả lệch khỏi file gốc ngoài 2 thay đổi trên.

const fs = require('fs');
const path = require('path');

const VARCHAR = 'varchar(50)';
const BACKEND = path.resolve(__dirname, '..');
const OUT_SQL = path.join(BACKEND, 'src/main/resources/db/migration/V1__schema.sql');
const OUT_REPORT = path.join(__dirname, 'convert-leader-schema.report.md');

const srcPath = process.argv[2];
if (!srcPath) {
  console.error('Thiếu đường dẫn file SQL của leader. Ví dụ: node scripts/convert-leader-schema.js "../docs/thay doi/SE100_DB_Final.sql"');
  process.exit(1);
}

const source = fs.readFileSync(srcPath, 'utf8').replace(/\r\n/g, '\n');
const srcLines = source.split('\n');

// ---------------------------------------------------------------------------
// 1. Đọc các khối CREATE TYPE
// ---------------------------------------------------------------------------
const enums = new Map(); // tên enum -> [giá trị]
const typeLineIdx = new Set(); // chỉ số dòng thuộc khối CREATE TYPE (kể cả 1 dòng trống ngay sau)

for (let i = 0; i < srcLines.length; i++) {
  const m = srcLines[i].match(/^CREATE TYPE "(\w+)" AS ENUM \($/);
  if (!m) continue;
  const values = [];
  let j = i + 1;
  while (srcLines[j] !== ');') {
    const v = srcLines[j].match(/^\s+'([^']+)',?$/);
    if (!v) throw new Error(`Dòng ${j + 1} trong khối CREATE TYPE "${m[1]}" không đúng dạng: ${srcLines[j]}`);
    values.push(v[1]);
    j++;
  }
  for (let k = i; k <= j; k++) typeLineIdx.add(k);
  if (srcLines[j + 1] === '') typeLineIdx.add(j + 1);
  enums.set(m[1], values);
  i = j;
}

// ---------------------------------------------------------------------------
// 2. Đổi kiểu cột enum trong các khối CREATE TABLE
// ---------------------------------------------------------------------------
const converted = []; // { table, column, enumType, line }
const outLines = [];
let currentTable = null;

for (let i = 0; i < srcLines.length; i++) {
  if (typeLineIdx.has(i)) continue;
  let line = srcLines[i];

  const t = line.match(/^CREATE TABLE "(\w+)" \($/);
  if (t) currentTable = t[1];
  else if (line === ');') currentTable = null;
  else if (currentTable) {
    const c = line.match(/^(\s+"(\w+)" )(\w+)(.*)$/);
    if (c && enums.has(c[3])) {
      converted.push({ table: currentTable, column: c[2], enumType: c[3], line: i + 1 });
      line = `${c[1]}${VARCHAR}${c[4]}`;
    }
  }
  outLines.push(line);
}

// Bỏ dòng trống thừa ở đầu (sau khi xóa các khối CREATE TYPE)
while (outLines.length && outLines[0] === '') outLines.shift();
const body = outLines.join('\n');

// ---------------------------------------------------------------------------
// 3. Tự kiểm tra
// ---------------------------------------------------------------------------
const problems = [];

// 3a. Không còn tham chiếu kiểu enum nào trong phần tạo bảng
for (const name of enums.keys()) {
  const re = new RegExp(`^\\s+"\\w+" ${name}\\b`, 'm');
  if (re.test(body)) problems.push(`Còn cột dùng kiểu enum "${name}"`);
}
if (/^CREATE TYPE/m.test(body)) problems.push('Còn khối CREATE TYPE');

// 3b. So từng dòng: bỏ các dòng CREATE TYPE ở file gốc, các dòng còn lại phải giống hệt,
//     trừ dòng cột enum chỉ khác ở kiểu dữ liệu.
const expected = srcLines.filter((_, i) => !typeLineIdx.has(i));
while (expected.length && expected[0] === '') expected.shift();
if (expected.length !== outLines.length) {
  problems.push(`Số dòng lệch: gốc (bỏ CREATE TYPE) ${expected.length}, kết quả ${outLines.length}`);
} else {
  let typeChanges = 0;
  for (let i = 0; i < expected.length; i++) {
    if (expected[i] === outLines[i]) continue;
    const a = expected[i].match(/^(\s+"\w+" )(\w+)(.*)$/);
    const b = outLines[i].match(/^(\s+"\w+" )varchar\(50\)(.*)$/);
    if (a && b && a[1] === b[1] && a[3] === b[2] && enums.has(a[2])) typeChanges++;
    else problems.push(`Dòng khác ngoài dự kiến:\n  gốc: ${expected[i]}\n  mới: ${outLines[i]}`);
  }
  if (typeChanges !== converted.length) problems.push(`Số cột đổi kiểu (${typeChanges}) khác số đã ghi nhận (${converted.length})`);
}

// 3c. Đếm từng loại câu lệnh
const count = (text, re) => (text.match(re) || []).length;
const kinds = [
  ['CREATE TYPE (enum)', /^CREATE TYPE /gm],
  ['CREATE TABLE', /^CREATE TABLE /gm],
  ['Khóa chính nhiều cột', /^\s+PRIMARY KEY \(/gm],
  ['CREATE UNIQUE INDEX', /^CREATE UNIQUE INDEX /gm],
  ['CREATE INDEX', /^CREATE INDEX /gm],
  ['ADD FOREIGN KEY', /ADD FOREIGN KEY/gm],
  ['COMMENT ON', /^COMMENT ON /gm],
];
const countRows = kinds.map(([label, re]) => [label, count(source, re), count(body, re)]);
for (const [label, a, b] of countRows) {
  if (label.startsWith('CREATE TYPE')) {
    if (b !== 0) problems.push('Kết quả vẫn còn CREATE TYPE');
  } else if (a !== b) problems.push(`Số "${label}" lệch: gốc ${a}, kết quả ${b}`);
}

// 3d. Mỗi bảng giữ nguyên số cột
const columnsPerTable = (text) => {
  const map = new Map();
  let table = null;
  for (const l of text.split('\n')) {
    const t = l.match(/^CREATE TABLE "(\w+)" \($/);
    if (t) { table = t[1]; map.set(table, 0); continue; }
    if (l === ');') { table = null; continue; }
    if (table && /^\s+"\w+" /.test(l)) map.set(table, map.get(table) + 1);
  }
  return map;
};
const colsBefore = columnsPerTable(source);
const colsAfter = columnsPerTable(body);
for (const [table, n] of colsBefore) {
  if (colsAfter.get(table) !== n) problems.push(`Bảng ${table}: số cột gốc ${n}, kết quả ${colsAfter.get(table)}`);
}

// 3e. Enum không dùng ở cột nào
const usedEnums = new Set(converted.map((c) => c.enumType));
const unusedEnums = [...enums.keys()].filter((e) => !usedEnums.has(e));

if (problems.length) {
  console.error('KIỂM TRA THẤT BẠI, không ghi file:\n- ' + problems.join('\n- '));
  process.exit(2);
}

// ---------------------------------------------------------------------------
// 4. Ghi kết quả
// ---------------------------------------------------------------------------
const header = [
  '-- =============================================================================',
  '-- V1: Schema đầy đủ của hệ thống (DB v3)',
  '-- Sinh từ file của leader SE100_DB_Final.sql bằng backend/scripts/convert-leader-schema.js',
  '-- Khác file gốc đúng 2 điểm (theo quy ước enum định nghĩa trong Java, DB lưu varchar):',
  '--   1. Bỏ các khối CREATE TYPE ... AS ENUM.',
  `--   2. ${converted.length} cột kiểu enum đổi thành ${VARCHAR}, giữ nguyên DEFAULT / NOT NULL.`,
  '-- Danh sách giá trị hợp lệ của từng enum: xem backend/scripts/convert-leader-schema.report.md',
  '-- Không sửa file này sau khi đã chạy. Thay đổi schema thì tạo migration mới (V3__...).',
  '-- =============================================================================',
  '',
  '',
].join('\n');

fs.writeFileSync(OUT_SQL, header + body.replace(/\n*$/, '\n'));

const md = [];
md.push('# Báo cáo chuyển schema của leader thành V1__schema.sql');
md.push('');
md.push('Sinh tự động bởi `backend/scripts/convert-leader-schema.js`. Đừng sửa tay.');
md.push('');
md.push('## Kết quả tự kiểm tra');
md.push('');
md.push('Mọi dòng của file gốc (trừ các khối `CREATE TYPE`) đều có trong V1, đúng thứ tự, giống hệt từng ký tự. Chỉ khác ở các dòng cột enum, và ở các dòng đó chỉ khác kiểu dữ liệu.');
md.push('');
md.push('| Loại câu lệnh | File gốc | V1 |');
md.push('|---|---:|---:|');
for (const [label, a, b] of countRows) md.push(`| ${label} | ${a} | ${b} |`);
md.push(`| Cột đổi kiểu enum → ${VARCHAR} | | ${converted.length} |`);
md.push('');
md.push('Số cột của từng bảng giữ nguyên:');
md.push('');
md.push('| Bảng | Số cột |');
md.push('|---|---:|');
for (const [table, n] of colsBefore) md.push(`| ${table} | ${n} |`);
md.push('');
md.push(`## ${converted.length} cột đổi kiểu`);
md.push('');
md.push('| Bảng | Cột | Kiểu enum trong file gốc |');
md.push('|---|---|---|');
for (const c of converted) md.push(`| ${c.table} | ${c.column} | ${c.enumType} |`);
md.push('');
md.push('## Giá trị hợp lệ của từng enum');
md.push('');
md.push('Enum Java phải có đúng các giá trị này (DB không có CHECK constraint, chỉ code kiểm soát).');
md.push('');
md.push('| Enum | Giá trị | Dùng ở cột |');
md.push('|---|---|---|');
for (const [name, values] of enums) {
  const cols = converted.filter((c) => c.enumType === name).map((c) => `${c.table}.${c.column}`).join(', ') || '_(không cột nào dùng)_';
  md.push(`| ${name} | ${values.join(', ')} | ${cols} |`);
}
if (unusedEnums.length) {
  md.push('');
  md.push(`Enum khai báo nhưng không cột nào dùng: ${unusedEnums.join(', ')}.`);
}
md.push('');
fs.writeFileSync(OUT_REPORT, md.join('\n'));

console.log(`OK: ${enums.size} enum, ${colsBefore.size} bảng, ${converted.length} cột đổi sang ${VARCHAR}`);
console.log(`Đã ghi ${path.relative(BACKEND, OUT_SQL)} và ${path.relative(BACKEND, OUT_REPORT)}`);
