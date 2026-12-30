/* 校验 web/ 与 Android 包内 assets/web 逐字节一致（UI 设计与算法不变的硬证据） */
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');

const root = path.join(__dirname, '..');
const list = fs.readFileSync(path.join(root, 'ASSETS_SHA256.txt'), 'utf8').trim().split('\n').filter(Boolean);
let bad = 0;
for (const line of list) {
  const [sha, rel] = line.split(/\s+/);
  const f = path.join(root, 'web', rel);
  if (!fs.existsSync(f)) { console.error('缺失: ' + rel); bad++; continue; }
  const got = crypto.createHash('sha256').update(fs.readFileSync(f)).digest('hex');
  if (got !== sha) { console.error('不一致: ' + rel); bad++; }
}
console.log('校验 ' + list.length + ' 个前端文件，' + (bad ? bad + ' 项不一致' : '全部与 APK 内逐字节一致'));
process.exit(bad ? 1 : 0);
