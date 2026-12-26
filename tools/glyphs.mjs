// Turns tools/glyphs.txt + tools/iconmap.txt + dotfont.txt into runtime assets and icon pack resources.
import fs from 'fs';
const root = new URL('..', import.meta.url);
const read = p => fs.readFileSync(new URL(p, root), 'utf8').replace(/\r/g, '');
const write = (p, s) => { const u = new URL(p, root); fs.mkdirSync(new URL('.', u), { recursive: true }); fs.writeFileSync(u, s); };
const n = v => +(+v).toFixed(2);
const circle = (x, y, r) => `M${n(x - r)},${n(y)}a${n(r)},${n(r)} 0 1,0 ${n(2 * r)},0a${n(r)},${n(r)} 0 1,0 ${n(-2 * r)},0z`;
const poly = v => { let s = ''; for (let i = 0; i < v.length; i += 2) s += (i ? 'L' : 'M') + n(v[i]) + ',' + n(v[i + 1]); return s; };
const rect = (x, y, w, h, r = 0) => r
  ? `M${n(x + r)},${n(y)}h${n(w - 2 * r)}a${r},${r} 0 0,1 ${r},${r}v${n(h - 2 * r)}a${r},${r} 0 0,1 ${-r},${r}h${n(2 * r - w)}a${r},${r} 0 0,1 ${-r},${-r}v${n(2 * r - h)}a${r},${r} 0 0,1 ${r},${-r}z`
  : `M${x},${y}h${w}v${h}h${-w}z`;
function arc(cx, cy, r, a0, sw) {
  const at = d => [cx + r * Math.cos(d * Math.PI / 180), cy + r * Math.sin(d * Math.PI / 180)];
  const [x0, y0] = at(a0), [x1, y1] = at(a0 + sw);
  return `M${n(x0)},${n(y0)}A${r},${r} 0 ${Math.abs(sw) > 180 ? 1 : 0},${sw > 0 ? 1 : 0} ${n(x1)},${n(y1)}`;
}
const glyphs = {};
for (const line of read('tools/glyphs.txt').split('\n')) {
  if (!line.trim() || line.startsWith('#')) continue;
  const [name, body] = line.split(' = ');
  let stroke = '', fill = '';
  for (const cmd of body.split(';')) {
    const [op, ...rest] = cmd.trim().split(/\s+/); const v = rest.map(Number);
    if (v.some(Number.isNaN)) throw Error(`${name}: ${cmd}`);
    const d = { c: () => circle(...v), r: () => rect(...v), l: () => poly(v), p: () => poly(v) + 'z', a: () => arc(...v) }[op.toLowerCase()]();
    if (op === op.toUpperCase()) fill += d; else stroke += d;
  }
  glyphs[name] = { stroke, fill };
}
const font = {};
for (const line of read('design/src/main/assets/dotfont.txt').split('\n')) if (line) font[line[0]] = line.slice(2).split('/');
function letters(text) { // "@in" -> filled dots, centred on the 24 grid
  const g = [...text].map(c => font[c]); const w = g.reduce((s, r) => s + r[0].length + 1, -1);
  const p = Math.min(2.1, 18 / w), x0 = 12 - (w - 1) * p / 2, y0 = 12 - 3 * p; let x = 0, fill = '';
  for (const rows of g) { rows.forEach((r, j) => [...r].forEach((c, i) => { if (c === '#') fill += circle(x0 + (x + i) * p, y0 + j * p, p * 0.42); })); x += rows[0].length + 1; }
  return { stroke: '', fill };
}
const map = [];
for (const line of read('tools/iconmap.txt').split('\n')) {
  if (!line.trim() || line.startsWith('#')) continue;
  const [g, pk] = line.split(' = ');
  if (g[0] === '@' && !glyphs[g]) glyphs[g] = letters(g.slice(1));
  if (!glyphs[g]) throw Error('unknown glyph ' + g);
  for (const p of pk.trim().split(/\s+/)) if (!map.some(m => m[0] === p)) map.push([p, g]);
}
write('design/src/main/assets/glyphs.tsv', Object.entries(glyphs).map(([k, v]) => `${k}\t${v.stroke}\t${v.fill}`).join('\n') + '\n');
write('icons/src/main/assets/iconmap.tsv', map.map(m => m.join('\t')).join('\n') + '\n');
const glyphOf = Object.fromEntries(map);
const components = [...new Set(read('tools/components.txt').split('\n').filter(l => l.includes('/') && !l.startsWith('#')).map(l => { const [p, a] = l.trim().split('/'); return `${p}/${a.startsWith('.') ? p + a : a}`; }))].filter(c => glyphOf[c.split('/')[0]]);
// Icon pack resources read by third-party launchers.
const res = 'icons/src/main/res/', used = [...new Set(map.map(m => m[1]))];
const id = g => 'pack_' + (g[0] === '@' ? 'letter_' + [...g.slice(1)].map(c => c.charCodeAt(0)).join('_') : g);
const vector = g => `<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="96dp" android:height="96dp" android:viewportWidth="24" android:viewportHeight="24">
    <path android:fillColor="#FF0C0C0C" android:pathData="${circle(12, 12, 12)}"/>
    <group android:pivotX="12" android:pivotY="12" android:scaleX="0.56" android:scaleY="0.56">
${g.stroke ? `        <path android:strokeColor="#FFF4F4F4" android:strokeWidth="1.8" android:strokeLineCap="round" android:strokeLineJoin="round" android:pathData="${g.stroke}"/>\n` : ''}${g.fill ? `        <path android:fillColor="#FFF4F4F4" android:pathData="${g.fill}"/>\n` : ''}    </group>
</vector>
`;
for (const g of used) write(`${res}drawable/${id(g)}.xml`, vector(glyphs[g]));
write(`${res}xml/appfilter.xml`, `<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <scale factor="0.9"/>\n${components.map(c => `    <item component="ComponentInfo{${c}}" drawable="${id(glyphOf[c.split('/')[0]])}"/>`).join('\n')}\n</resources>\n`);
write(`${res}xml/drawable.xml`, `<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <version>1</version>\n    <category title="DotLook"/>\n${used.map(g => `    <item drawable="${id(g)}"/>`).join('\n')}\n</resources>\n`);
write(`${res}raw/pack_keep.xml`, `<?xml version="1.0" encoding="utf-8"?>\n<resources xmlns:tools="http://schemas.android.com/tools" tools:keep="@drawable/pack_*,@xml/appfilter,@xml/drawable"/>\n`);
console.log(`${Object.keys(glyphs).length} glyphs, ${map.length} apps, ${used.length} pack icons, ${components.length} components`);
