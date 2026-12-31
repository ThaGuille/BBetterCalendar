// PostToolUse guardrail - WARN ONLY (non-blocking), every OS. Run in-process by run-hook.js: it fires on every
// edit, and starting PowerShell for it cost about 1 s each time (Python would add a second runtime too).
// Flags design-token violations ADDED by a .java/.kt/.xml edit (CLAUDE.md rule #2). The edit is kept; exit 2 only
// surfaces the warning to Claude. Same categories as .claude/scripts/token_audit.py (keep the patterns in sync), minus
// the two that need the whole project or are cheaper to see there: token_missing_in_a_mode and accent_as_text.
const fs = require('fs');

// Legacy colour names deleted in u24 (keep in sync with FALLBACK_LEGACY in token_audit.py). Longest first.
const LEGACY = [
  'eventalkAzulSecundario', 'eventalkNaranja', 'eventalkAzul',
  'c_azul_claro', 'c_verde_claro', 'c_azul_oscuro', 'c_verde_oscuro',
  'marron_claro', 'azul_marino', 'gris_oscuro', 'gris_claro',
  'purple_200', 'purple_500', 'purple_700', 'teal_200', 'teal_700',
  'transparent', 'amarillo', 'naranja', 'magenta', 'purpura',
  'blanco', 'black', 'white', 'beige', 'plata', 'verde', 'azul', 'gris', 'rojo', 'teal',
].join('|');

/** The warning for one tool call, or '' when there is nothing to say. */
function check(raw) {
  let data;
  try { data = JSON.parse(raw.replace(/^\uFEFF/, '')); } catch { return ''; }
  const ti = (data && data.tool_input) || {};
  const path = ti.file_path || '';
  if (!/\.(java|kt|xml)$/i.test(path)) return '';
  // Only the text this edit ADDED (warn on introductions, not pre-existing refs).
  const text = [ti.new_string, ti.content, ...(ti.edits || []).map((e) => e && e.new_string)].filter(Boolean).join('\n');
  if (!text.trim()) return '';

  const norm = path.replace(/\\/g, '/');
  const file = norm.split('/').pop();
  const isCode = /\.(java|kt)$/i.test(path);
  const checks = [
    ['legacy colour (@color/ or R.color.)', new RegExp(`(@color/|R\\.color\\.)(${LEGACY})(?!\\w)`, 'g')],
    ['@android:color/white|black', /@android:color\/(white|black)\b|\bandroid\.R\.color\.(white|black)\b/g],
    ['fraunces (font is being removed)', /fraunces/gi],
  ];
  // Palette primitives (values/palette.xml) are only allowed in palette.xml and colors.xml.
  if (file !== 'palette.xml' && file !== 'colors.xml') {
    checks.push(['palette primitive (use a bb_* token)',
      /(@color\/|R\.color\.)(amber|brick|clay|ink|lagoon|olive|paper|plum|rose|sky|slate|steel|umber)_\d+(_a\d+)?(?!\w)/g]);
  }
  if (isCode) {
    checks.push(
      ['Color.WHITE/BLACK/LTGRAY/parseColor', /\bColor\s*\.\s*(WHITE|BLACK|LTGRAY|parseColor)\b/g],
      ['setTextSize(<literal>)', /\bsetTextSize\s*\(\s*(TypedValue\s*\.\s*COMPLEX_UNIT_SP\s*,\s*)?-?\d/g],
      ['R.font. (use TextAppearance)', /\bR\.font\./g],
      ['setTheme( (theme is static)', /\bsetTheme\s*\(/g]);
  } else {
    if (/\/res\/(layout|drawable)[^/]*\//.test(norm) && !file.startsWith('ic_launcher')) {
      checks.push(['hex literal in layout/drawable',
        /(?<![\w&])#([0-9a-fA-F]{8}|[0-9a-fA-F]{6}|[0-9a-fA-F]{4}|[0-9a-fA-F]{3})(?![0-9a-zA-Z_])/g]);
    }
    checks.push(['textSize as literal sp (use @dimen/text_* or a TextAppearance)',
      /textSize\s*=\s*"\s*-?\d+(\.\d+)?\s*sp\s*"|<item\s+name\s*=\s*"(android:)?textSize"\s*>\s*-?\d+(\.\d+)?\s*sp\s*</g]);
    if (!(/\/res\/font[^/]*\//.test(norm) || file === 'styles_typography.xml' || file === 'themes.xml')) {
      checks.push(['@font/ outside styles_typography/themes', /@font\//g]);
    }
  }

  const lines = [];
  for (const [label, pattern] of checks) {
    const found = [...new Set((text.match(pattern) || []).map((s) => s.trim()))];
    if (found.length) lines.push(`  - ${label}: ${found.slice(0, 6).join(', ')}`);
  }
  if (!lines.length) return '';
  return [
    `[bb-tokens] Design-token violation(s) added to ${file}:`,
    ...lines,
    'CLAUDE.md rule #2: new UI must use bb_* colours + TextAppearance.BBetter.* (no hex, primitives, white/black, @font/, setTheme).',
    'If you are editing a pre-existing legacy screen this is fine - leave it. If this is NEW UI, switch to the token. '
      + 'Ratchet: python .claude/scripts/token_audit.py --baseline .claude/scripts/token_audit_baseline.json (warning only; the edit was kept)',
  ].join('\n');
}

exports.run = () => {
  const warning = check(fs.readFileSync(0, 'utf8'));
  if (!warning) return 0;
  fs.writeSync(2, `${warning}\n`);
  return 2;
};
