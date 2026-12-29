// Generates the Cadence mark and every launcher colourway.
// Usage: node tools/make_icons.cjs   (run from the project root)
const fs = require('fs');
const path = require('path');
const res = path.join(__dirname, '..', 'app', 'src', 'main', 'res');
const kt = path.join(__dirname, '..', 'app', 'src', 'main', 'kotlin', 'com', 'cadentelite', 'cadence', 'ui');

// The mark, traced on the 512 x 512 artwork: a hexagonal C.
const MARK = 'M256,47L439,153L345,208L256,157L170,207V304L256,353L345,303L439,355L256,464L73,359V153Z';
const RAINBOW = ['#FF4D6D', '#FF9F43', '#FFD93D', '#3DDC84', '#2DCBFF', '#7C5CFF', '#FF5CD6'];

const colorways = [
  ['classic', 'Cadence', ['#000000', '#565656'], ['#FFFFFF']],
  ['white', 'Black on white', ['#FFFFFF', '#E9E9EC'], ['#000000']],
  ['black', 'Pure black', ['#000000', '#000000'], ['#FFFFFF']],
  ['rainbow', 'Rainbow', RAINBOW, ['#FFFFFF']],
  ['prism', 'Rainbow mark', ['#000000', '#26262B'], RAINBOW],
  ['prismwhite', 'Rainbow on white', ['#FFFFFF', '#F1F1F4'], RAINBOW],
  ['azure', 'Azure', ['#39B8FF', '#0057D9'], ['#FFFFFF']],
  ['azurenight', 'Azure night', ['#02101F', '#0A2A4A'], ['#5CC8FF', '#2F7BFF']],
  ['cozy', 'Cozy', ['#C98B6B', '#7A4A38'], ['#FFF1DE']],
  ['cream', 'Cozy cream', ['#FFF4E2', '#F3DEC0'], ['#6B3F2E']],
  ['sunset', 'Sunset', ['#FFB25B', '#F0517B', '#7A3FA8'], ['#FFFFFF']],
  ['ocean', 'Ocean', ['#19C6C1', '#0B4F8A'], ['#EFFFFF']],
  ['forest', 'Forest', ['#3A7D5B', '#10291D'], ['#DDF6E2']],
  ['lavender', 'Lavender', ['#C6B5FF', '#7D65D9'], ['#FFFFFF']],
  ['sakura', 'Sakura', ['#FFD9E6', '#FF9DBB'], ['#7A1F42']],
  ['ember', 'Ember', ['#200705', '#4A0E08'], ['#FFD166', '#FF4D2E']],
  ['mint', 'Mint', ['#D8FFF0', '#8FE8C6'], ['#0E4A37']],
  ['midnight', 'Midnight', ['#0B0D2A', '#232A66'], ['#C9D2FF']],
  ['gold', 'Gold', ['#1D1A14', '#0A0907'], ['#FFE6A0', '#C8922C']],
  ['crimson', 'Crimson', ['#F04347', '#8E0E14'], ['#FFFFFF']],
  ['aurora', 'Aurora', ['#031B22', '#14213D'], ['#52FFB8', '#4CC9F0', '#B47CFF']],
  ['grape', 'Grape', ['#8E2DE2', '#3A0CA3'], ['#FFFFFF']],
  ['slate', 'Slate', ['#59636F', '#232A33'], ['#F4F7FA']],
  ['peach', 'Peach', ['#FFD3B6', '#FF9A8B'], ['#4E1D17']],
];

const NS = 'xmlns:android="http://schemas.android.com/apk/res/android"';
const AAPT = 'xmlns:aapt="http://schemas.android.com/aapt"';
const items = (colors) => colors
  .map((c, i) => `            <item android:offset="${(i / (colors.length - 1)).toFixed(3)}" android:color="${c}"/>`).join('\n');

/** A path filled with one colour or a diagonal gradient across the given box. */
const shape = (d, colors, box) => colors.length === 1
  ? `    <path android:pathData="${d}" android:fillColor="${colors[0]}"/>`
  : `    <path android:pathData="${d}">
        <aapt:attr name="android:fillColor">
          <gradient android:type="linear" android:startX="${box[0]}" android:startY="${box[0]}" android:endX="${box[1]}" android:endY="${box[1]}">
${items(colors)}
          </gradient>
        </aapt:attr>
    </path>`;

const foreground = (colors, size = 108, fill = 0.56) => {
  const scale = (108 * fill) / 417;
  return `<vector ${NS} ${AAPT} android:width="${size}dp" android:height="${size}dp" android:viewportWidth="108" android:viewportHeight="108">
  <group android:scaleX="${scale.toFixed(5)}" android:scaleY="${scale.toFixed(5)}" android:translateX="${(54 - 256 * scale).toFixed(3)}" android:translateY="${(54 - 255.5 * scale).toFixed(3)}">
${shape(MARK, colors, [70, 440])}
  </group>
</vector>
`;
};
const background = (colors) => `<vector ${NS} ${AAPT} android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
${shape('M0,0H108V108H0Z', colors, [16, 92])}
</vector>
`;
const adaptive = (bg, fg) => `<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon ${NS}>
    <background android:drawable="@drawable/${bg}"/>
    <foreground android:drawable="@drawable/${fg}"/>
    <monochrome android:drawable="@drawable/ic_launcher_monochrome"/>
</adaptive-icon>
`;
const write = (rel, text) => {
  const file = path.join(res, rel);
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, text);
};

// Remove everything generated earlier.
for (const dir of ['drawable', 'mipmap-anydpi-v26']) {
  for (const name of fs.readdirSync(path.join(res, dir))) {
    if (/^ic_(bg_|mark_|app_)/.test(name)) fs.rmSync(path.join(res, dir, name));
  }
}
for (const [id, , bg, fg] of colorways) {
  write(`drawable/ic_bg_${id}.xml`, background(bg));
  write(`drawable/ic_mark_${id}.xml`, foreground(fg));
  write(`mipmap-anydpi-v26/ic_app_v6_${id}.xml`, adaptive(`ic_bg_${id}`, `ic_mark_${id}`));
}
write('drawable/ic_launcher_background.xml', background(colorways[0][2]));
write('drawable/ic_launcher_foreground.xml', foreground(colorways[0][3]));
write('drawable/ic_launcher_monochrome.xml', foreground(['#FFFFFF']));
write('mipmap-anydpi-v26/ic_launcher.xml', adaptive('ic_launcher_background', 'ic_launcher_foreground'));
write('mipmap-anydpi-v26/ic_launcher_round.xml', adaptive('ic_launcher_background', 'ic_launcher_foreground'));
// Status bar icon: the mark alone, edge to edge.
write('drawable/ic_stat.xml', `<vector ${NS} android:width="24dp" android:height="24dp" android:viewportWidth="512" android:viewportHeight="512">
    <path android:pathData="${MARK}" android:fillColor="#FFFFFF"/>
</vector>
`);
// The in-app badge: the artwork exactly as supplied, rounded square included.
write('drawable/ic_brand.xml', `<vector ${NS} ${AAPT} android:width="128dp" android:height="128dp" android:viewportWidth="512" android:viewportHeight="512">
${shape('M123,0H389C457,0 512,55 512,123V389C512,457 457,512 389,512H123C55,512 0,457 0,389V123C0,55 55,0 123,0Z', ['#000000', '#565656'], [0, 512])}
    <path android:pathData="${MARK}" android:fillColor="#FFFFFF" android:strokeColor="#FFFFFF" android:strokeWidth="6" android:strokeLineJoin="round"/>
</vector>
`);

const argb = (hex) => `0xFF${hex.slice(1)}`;
fs.writeFileSync(path.join(kt, 'AppIconList.kt'), `package com.cadentelite.cadence.ui

import com.cadentelite.cadence.R

/** Generated by tools/make_icons.cjs. */
class AppIcon(val id: String, val label: String, val foreground: Int, val background: Int, val preview: Long)

val appIcons: List<AppIcon> = listOf(
${colorways.map(([id, label, bg]) => `    AppIcon("v6_${id}", "${label}", R.drawable.ic_mark_${id}, R.drawable.ic_bg_${id}, ${argb(bg[0])}),`).join('\n')}
)
`);

const manifest = path.join(res, '..', 'AndroidManifest.xml');
const aliases = colorways.map(([id], i) => `        <activity-alias android:name=".icon.v6_${id}" android:targetActivity=".MainActivity" android:exported="true"
            android:enabled="${i === 0}" android:icon="@mipmap/ic_app_v6_${id}" android:roundIcon="@mipmap/ic_app_v6_${id}">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
            <meta-data android:name="android.app.shortcuts" android:resource="@xml/shortcuts" />
        </activity-alias>`).join('\n');
let text = fs.readFileSync(manifest, 'utf8');
text = text.replace(/(<!-- icons:start[^\n]*-->\n)[\s\S]*?(\n\s*<!-- icons:end -->)/, (_, a, b) => a + aliases + b);
fs.writeFileSync(manifest, text);
