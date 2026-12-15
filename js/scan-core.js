// Scanning, the layout part: words read from a photo (text + box) back into a song sheet, with each chord over
// the letter it sits above in the photo. Ported from the Android app's OcrLayout.
import { isChordLine, header } from "./music.js";

const f32 = Math.fround;
const median = (a) => { const c = Float32Array.from(a).sort(); return c.length ? c[c.length >> 1] : 0; };
const width = (s) => { let n = 0; for (let i = 0; i < s.length; i++) if (!/[\p{Mn}\p{Me}\p{Cf}]/u.test(s[i])) n++; return n; };

let seg = null;
function graphemeStarts(s) {
  const out = [];
  seg = seg || (typeof Intl !== "undefined" && Intl.Segmenter ? new Intl.Segmenter(undefined, { granularity: "grapheme" }) : null);
  const bounds = seg ? [...seg.segment(s)].map((g) => g.index) : Array.from({ length: s.length }, (_, i) => i);
  for (const b of bounds) if (b < s.length && safeBoundary(s, b)) out.push(b);
  return out.length ? out : [0];
}
function safeBoundary(s, b) {
  if (b <= 0 || b >= s.length) return true;
  const prev = s[b - 1], next = s[b];
  if (prev === "්" || prev === "‍" || next === "‍" || next === "්") return false;
  return !/[\p{Mn}\p{Mc}\p{Me}]/u.test(next);
}

/** words: [{text, x0, y0, x1, y1}] → song sheet text. */
export function rebuild(input) {
  const words = input.filter((w) => w.text.trim() && w.x1 > w.x0 && w.y1 > w.y0).map((w) => ({ ...w, cy: f32((w.y0 + w.y1) / 2), h: f32(w.y1 - w.y0) }));
  if (!words.length) return "";
  const medH = median(words.map((w) => w.h));
  words.sort((a, b) => a.cy - b.cy);
  const lines = [];
  const lcy = (l) => f32(l.cySum / l.words.length);
  const overlapsX = (l, w) => l.words.some((o) => w.x0 < o.x1 - 2 && w.x1 > o.x0 + 2);
  for (const w of words) {
    let best = null;
    for (let i = Math.max(0, lines.length - 3); i < lines.length; i++) {
      const l = lines[i];
      if (Math.abs(lcy(l) - w.cy) <= f32(medH * f32(0.55)) && !overlapsX(l, w)) best = l;
    }
    if (!best) { best = { words: [], cySum: 0 }; lines.push(best); }
    best.words.push(w);
    best.cySum = f32(best.cySum + w.cy);
  }
  lines.sort((a, b) => lcy(a) - lcy(b));
  for (const l of lines) {
    l.words.sort((a, b) => a.x0 - b.x0);
    let sb = "";
    l.starts = [];
    l.words.forEach((w, i) => { if (i > 0) sb += " "; l.starts.push(sb.length); sb += w.text; });
    l.text = sb;
  }
  const cw = [];
  let minX = Infinity;
  for (const w of words) {
    minX = Math.min(minX, w.x0);
    if (w.text.length >= 2 && /^[A-Za-z0-9#]+$/.test(w.text)) cw.push(f32((w.x1 - w.x0) / w.text.length));
  }
  const charW = cw.length ? median(cw) : f32(medH * f32(0.55));
  const gaps = [];
  for (let i = 1; i < lines.length; i++) gaps.push(f32(lcy(lines[i]) - lcy(lines[i - 1])));
  const medGap = lines.length > 1 ? median(gaps) : f32(medH * 1.5);
  let out = "";
  for (let i = 0; i < lines.length; i++) {
    const l = lines[i];
    if (i > 0 && lcy(lines[i]) - lcy(lines[i - 1]) > f32(medGap * f32(1.7))) out += "\n";
    const chordLine = isChordLine(l.text);
    const below = i + 1 < lines.length ? lines[i + 1] : null;
    const lyricBelow = below && !isChordLine(below.text) && header(below.text) == null && lcy(below) - lcy(l) < f32(medGap * f32(1.7));
    if (chordLine && lyricBelow) out += chordsOver(l, below, charW);
    else if (chordLine) out += chordsByColumn(l, minX, charW);
    else out += l.text;
    out += "\n";
  }
  return out.replace(/\n+$/, "\n");
}

const jround = (x) => Math.floor(f32(f32(x) + 0.5));
function place(sb, col, tok) { col = Math.max(col, sb.length === 0 ? 0 : sb.length + 1); return sb.padEnd(col, " ") + tok; }

function chordsOver(chords, lyric, charW) {
  let sb = "";
  for (const c of chords.words) {
    const x = c.x0;
    let col;
    const idx = lyricIndexForX(lyric, x);
    if (idx >= 0) col = width(lyric.text.slice(0, idx));
    else {
      const last = lyric.words[lyric.words.length - 1];
      const extra = Math.max(1, jround(f32((x - last.x1) / charW)));
      col = width(lyric.text) + extra;
    }
    sb = place(sb, col, c.text);
  }
  return sb;
}
function chordsByColumn(chords, minX, charW) {
  let sb = "";
  for (const c of chords.words) sb = place(sb, Math.max(0, jround(f32((c.x0 - minX) / charW))), c.text);
  return sb;
}
function lyricIndexForX(lyric, x) {
  const ws = lyric.words;
  for (let i = 0; i < ws.length; i++) {
    const w = ws[i];
    if (x < w.x0) {
      if (i === 0) return 0;
      const prev = ws[i - 1];
      return f32(x - prev.x1) < f32(f32(w.x0 - x) * f32(0.5)) ? lyric.starts[i - 1] + prev.text.length : lyric.starts[i];
    }
    if (x <= w.x1) {
      const b = graphemeStarts(w.text);
      const frac = f32(f32(x - w.x0) / Math.max(f32(1e-3), f32(w.x1 - w.x0)));
      const g = Math.min(b.length - 1, jround(f32(f32(frac * b.length) - f32(0.15))));
      return lyric.starts[i] + b[Math.max(0, g)];
    }
  }
  return -1;
}

/** Words from a Vision response (images:annotate or files:annotate page). Boxes may be in pixels or 0..1. */
export function visionWords(full, pageScale = 1) {
  const out = [];
  for (const page of (full && full.pages) || []) {
    const sx = page.width || pageScale, sy = page.height || pageScale;
    for (const block of page.blocks || []) for (const para of block.paragraphs || []) for (const word of para.words || []) {
      const t = (word.symbols || []).map((s) => s.text || "").join("");
      const box = word.boundingBox || {};
      let v = box.vertices, norm = false;
      if ((!v || !v.length || v.every((p) => p.x == null && p.y == null)) && box.normalizedVertices) { v = box.normalizedVertices; norm = true; }
      if (!v || !t) continue;
      let x0 = Infinity, y0 = Infinity, x1 = -1, y1 = -1;
      for (const p of v) {
        const x = (p.x || 0) * (norm ? sx : 1), y = (p.y || 0) * (norm ? sy : 1);
        x0 = Math.min(x0, x); y0 = Math.min(y0, y); x1 = Math.max(x1, x); y1 = Math.max(y1, y);
      }
      out.push({ text: t, x0: f32(x0), y0: f32(y0), x1: f32(x1), y1: f32(y1) });
    }
  }
  return out;
}
