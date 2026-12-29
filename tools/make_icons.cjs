// Generates the Cadence logo and every alternate launcher icon.
// Usage: node tools/make_icons.cjs   (run from the project root)
const fs = require('fs');
const path = require('path');
const res = path.join(__dirname, '..', 'app', 'src', 'main', 'res');
const kt = path.join(__dirname, '..', 'app', 'src', 'main', 'kotlin', 'com', 'cadentelite', 'cadence', 'ui');

const f = (n) => Math.round(n * 100) / 100;
const pt = (r, deg) => [f(54 + r * Math.cos((deg * Math.PI) / 180)), f(54 + r * Math.sin((deg * Math.PI) / 180))];
const arc = (r, a0, a1) => {
  const [x0, y0] = pt(r, a0), [x1, y1] = pt(r, a1);
  return `M${x0},${y0}A${r},${r} 0 ${a1 - a0 > 180 ? 1 : 0} 1 ${x1},${y1}`;
};
const play = (x, h) => `M${x},${54 - h / 2}L${f(x + h * 0.86)},54L${x},${54 + h / 2}Z`;

// The Cadence logo: a bold C holding a play head. Every style is the same logo, drawn differently.
// Each shape is { d, w (stroke width), fill }.
const marks = {
  solid: [{ d: arc(22, 48, 312), w: 11 }, { d: play(50.5, 17), w: 4.5, fill: true }],
  echo: [{ d: arc(25, 48, 312), w: 6.5 }, { d: arc(14, 55, 305), w: 4.5 }, { d: play(51.5, 9), w: 3, fill: true }],
  line: [{ d: arc(23, 46, 314), w: 4.5 }, { d: play(49, 19), w: 4.5 }],
};

const colorways = {
  classic: { bg: '#5B6CFF', bg2: '#3B46C4', fg: '#FFFFFF', label: 'Classic' },
  noir: { bg: '#000000', bg2: '#000000', fg: '#FFFFFF', label: 'Noir' },
  paper: { bg: '#FFFFFF', bg2: '#EDEDF2', fg: '#15161C', label: 'Paper' },
  crimson: { bg: '#E5383B', bg2: '#A4161A', fg: '#FFFFFF', label: 'Crimson' },
  ocean: { bg: '#1CB5E0', bg2: '#0B5C8E', fg: '#FFFFFF', label: 'Ocean' },
  forest: { bg: '#2D6A4F', bg2: '#123524', fg: '#D8F3DC', label: 'Forest' },
  sunset: { bg: '#FF9F5A', bg2: '#E0457B', fg: '#FFFFFF', label: 'Sunset' },
  gold: { bg: '#1C1A17', bg2: '#0C0B0A', fg: '#F2C14E', label: 'Gold' },
};

const vector = (mark, color, size = 108, scale = 1) => {
  const paths = marks[mark].map((s) =>
    `    <path android:pathData="${s.d}" android:strokeColor="${color}" android:strokeWidth="${s.w}" android:strokeLineCap="round" android:strokeLineJoin="round" android:fillColor="${s.fill ? color : '#00000000'}"/>`,
  ).join('\n');
  const body = scale === 1 ? paths
    : `  <group android:pivotX="54" android:pivotY="54" android:scaleX="${scale}" android:scaleY="${scale}">\n${paths}\n  </group>`;
  return `<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="${size}dp" android:height="${size}dp" android:viewportWidth="108" android:viewportHeight="108">\n${body}\n</vector>\n`;
};
const gradient = (c) =>
  `<shape xmlns:android="http://schemas.android.com/apk/res/android"><gradient android:angle="315" android:startColor="${c.bg}" android:endColor="${c.bg2}"/></shape>\n`;
const write = (rel, text) => {
  const file = path.join(res, rel);
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, text);
};

// Remove everything an earlier run produced.
for (const dir of ['drawable', 'mipmap-anydpi-v26']) {
  for (const name of fs.readdirSync(path.join(res, dir))) {
    if (/^(ic_mark_|ic_app_|ic_bg_)/.test(name)) fs.unlinkSync(path.join(res, dir, name));
  }
}
fs.rmSync(path.join(res, 'values', 'icon_colors.xml'), { force: true });

for (const mark of Object.keys(marks)) {
  for (const [way, c] of Object.entries(colorways)) write(`drawable/ic_mark_${mark}_${way}.xml`, vector(mark, c.fg.replace('#', '#FF')));
}
for (const [way, c] of Object.entries(colorways)) write(`drawable/ic_bg_${way}.xml`, gradient(c));

const ids = [];
let manifest = '';
for (const mark of Object.keys(marks)) {
  for (const [way, c] of Object.entries(colorways)) {
    // The v5_ prefix gives every alias a fresh name, so an old icon choice can't hide the app.
    const id = `v5_${mark}_${way}`;
    ids.push({ id, mark, way, label: `${c.label}${mark === 'solid' ? '' : mark === 'echo' ? ' Echo' : ' Line'}` });
    write(`mipmap-anydpi-v26/ic_app_${id}.xml`,
      `<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n    <background android:drawable="@drawable/ic_bg_${way}"/>\n    <foreground android:drawable="@drawable/ic_mark_${mark}_${way}"/>\n    <monochrome android:drawable="@drawable/ic_mark_${mark}_noir"/>\n</adaptive-icon>\n`);
    manifest += `        <activity-alias android:name=".icon.${id}" android:targetActivity=".MainActivity" android:exported="true"\n            android:enabled="${id === 'v5_solid_classic'}" android:icon="@mipmap/ic_app_${id}" android:roundIcon="@mipmap/ic_app_${id}">\n            <intent-filter>\n                <action android:name="android.intent.action.MAIN" />\n                <category android:name="android.intent.category.LAUNCHER" />\n            </intent-filter>\n            <meta-data android:name="android.app.shortcuts" android:resource="@xml/shortcuts" />\n        </activity-alias>\n`;
  }
}
write('drawable/ic_launcher_foreground.xml', vector('solid', '#FFFFFFFF'));
write('drawable/ic_launcher_monochrome.xml', vector('solid', '#FFFFFFFF'));
write('drawable/ic_launcher_background.xml', gradient(colorways.classic));
write('drawable/ic_stat.xml', vector('solid', '#FFFFFFFF', 24, 1.75));

const manifestFile = path.join(__dirname, '..', 'app', 'src', 'main', 'AndroidManifest.xml');
let xml = fs.readFileSync(manifestFile, 'utf8');
const block = `<!-- icons:start (generated by tools/make_icons.cjs) -->\n${manifest}        <!-- icons:end -->`;
if (xml.includes('icons:start')) {
  xml = xml.replace(/<!-- icons:start[\s\S]*icons:end -->/, block);
  fs.writeFileSync(manifestFile, xml);
}

fs.writeFileSync(path.join(kt, 'AppIconList.kt'), `package com.cadentelite.cadence.ui

import com.cadentelite.cadence.R

/** Generated by tools/make_icons.cjs. */
class AppIcon(val id: String, val label: String, val foreground: Int, val background: Long, val background2: Long)

val appIcons: List<AppIcon> = listOf(
${ids.map((i) => `    AppIcon("${i.id}", "${i.label}", R.drawable.ic_mark_${i.mark}_${i.way}, 0xFF${colorways[i.way].bg.slice(1)}, 0xFF${colorways[i.way].bg2.slice(1)}),`).join('\n')}
)
`);

const cell = (i, n) => {
  const c = colorways[i.way];
  const x = (n % 8) * 120 + 6, y = Math.floor(n / 8) * 120 + 6;
  return `<defs><linearGradient id="g${n}" x1="0" y1="0" x2="1" y2="1"><stop stop-color="${c.bg}"/><stop offset="1" stop-color="${c.bg2}"/></linearGradient></defs><g transform="translate(${x},${y})"><rect width="108" height="108" rx="26" fill="url(#g${n})"/><g transform="translate(54,54) scale(1.25) translate(-54,-54)">${marks[i.mark].map((s) => `<path d="${s.d}" stroke="${c.fg}" stroke-width="${s.w}" fill="${s.fill ? c.fg : 'none'}" stroke-linecap="round" stroke-linejoin="round"/>`).join('')}</g></g>`;
};
if (process.env.PREVIEW) {
  fs.writeFileSync(process.env.PREVIEW, `<svg xmlns="http://www.w3.org/2000/svg" width="960" height="360"><rect width="960" height="360" fill="#808080"/>${ids.map(cell).join('')}</svg>`);
}
console.log(`Generated ${ids.length} icons`);
