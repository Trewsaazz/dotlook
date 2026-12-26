// Updates statuses in ROADMAP.md. Usage: node tools/roadmap.mjs "built (emulator)" E1 E2 ...
import fs from 'fs';
const [status, ...ids] = process.argv.slice(2);
const out = fs.readFileSync('ROADMAP.md', 'utf8').split('\n').map(line => {
  const c = line.split('|');
  if (c.length < 9 || !ids.includes(c[2].trim())) return line;
  c[1] = /^(built|verified)/.test(status) ? ' [x] ' : ' [ ] ';
  c[8] = ` ${status} `;
  return c.join('|');
});
fs.writeFileSync('ROADMAP.md', out.join('\n'));
