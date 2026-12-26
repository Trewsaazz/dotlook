// Writes an HTML contact sheet of every glyph, for a quick visual check. Usage: node tools/preview.mjs out.html
import fs from 'fs';
const rows = fs.readFileSync(new URL('../design/src/main/assets/glyphs.tsv', import.meta.url), 'utf8').trim().split('\n').map(l => l.split('\t'));
fs.writeFileSync(process.argv[2], `<body style="background:#000;color:#999;font:10px sans-serif;display:grid;grid-template-columns:repeat(18,66px);gap:4px;margin:8px">${rows.map(([k, s, f]) => `<div style="text-align:center"><svg width=54 height=54 viewBox="0 0 24 24"><path d="${s}" fill=none stroke=#fff stroke-width=1.6 stroke-linecap=round stroke-linejoin=round /><path d="${f || ''}" fill=#fff /></svg><br>${k}</div>`).join('')}`);
