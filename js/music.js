// Notes, chords, chord shapes, song sheets and scales. Ported from the Android app (Notes, ChordUtils,
// SongParser, ScaleTheory) so both apps read songs the same way.

export const SHARPS = ["C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"];
export const FLATS = ["C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B"];
/** Standard tuning, low E first: E2 A2 D3 G3 B3 E4. */
export const STANDARD_TUNING = [40, 45, 50, 55, 59, 64];

export const pitchClass = (midi) => ((midi % 12) + 12) % 12;
export const noteName = (midi, flats) => (flats ? FLATS : SHARPS)[pitchClass(midi)];
export const octave = (midi) => Math.floor(midi / 12) - 1;
export const frequency = (midi) => 440 * Math.pow(2, (midi - 69) / 12);
export const midiFromFrequency = (hz) => 69 + 12 * Math.log2(hz / 440);
/** Pretty name: C♯, B♭. */
export const pretty = (s) => s.replace(/#/g, "♯").replace(/(?<=[A-G])b/g, "♭");

// ── chord names ─────────────────────────────────────────────────────────

const CHORD = /^([A-G])([#b]?)((?:maj|min|m|M|dim|aug|sus|add|[0-9]|\+|°|ø|\(|\)|[#b](?=[0-9]))*)(?:\/([A-G][#b]?))?$/;
const FILLER = /^(\||\|\||-+|\/|%|x\d+|\(x\d+\)|\d+x|N\.?C\.?|\(|\)|\.+|:)$/i;
/** One chord-sized token, keeping slash chords whole but treating other slashes as bar lines. */
export const CHORD_TOKEN_SRC = "[A-G][^\\s|\\[\\]/]*(?:/[A-G][#b]?(?![^\\s|\\[\\]/]))?|[^\\s|\\[\\]/]+";
const tokenRe = () => new RegExp(CHORD_TOKEN_SRC, "g");

export const isChord = (t) => CHORD.test(t);

export function isChordLine(line) {
  const t = line.trim();
  if (!t) return false;
  let chords = 0;
  for (const m of t.matchAll(tokenRe())) {
    const tok = m[0];
    if (isChord(tok)) chords++;
    else if (!FILLER.test(tok)) return false;
  }
  return chords > 0;
}

function pc(note) {
  const base = { C: 0, D: 2, E: 4, F: 5, G: 7, A: 9, B: 11 }[note[0]];
  let b = base;
  if (note.length > 1) b += note[1] === "#" ? 1 : -1;
  return ((b % 12) + 12) % 12;
}

export function rootPitchClass(chord) {
  const m = CHORD.exec(chord);
  return m ? pc(m[1] + m[2]) : -1;
}

export function transpose(chord, semis, flats) {
  if (!semis) return chord;
  const m = CHORD.exec(chord);
  if (!m) return chord;
  const names = flats ? FLATS : SHARPS;
  let out = names[(pc(m[1] + m[2]) + semis + 1200) % 12] + (m[3] || "");
  if (m[4]) out += "/" + names[(pc(m[4]) + semis + 1200) % 12];
  return out;
}

/** The notes in a chord: pitch classes (root first) and interval names. */
export function tones(chord) {
  const m = CHORD.exec(chord);
  if (!m) return null;
  const root = pc(m[1] + m[2]);
  const q = (m[3] || "").replace(/[()]/g, "");
  let iv = new Map([[0, "root"]]);
  const minor = (q.startsWith("m") && !q.startsWith("maj")) || q.startsWith("min");
  const dim = q.includes("dim") || q.includes("°"), half = q.includes("ø") || q.includes("m7b5");
  const aug = q.includes("aug") || q.includes("+") || q.includes("#5");
  if (q.includes("sus2")) iv.set(2, "2nd");
  else if (q.includes("sus")) iv.set(5, "4th");
  else iv.set(minor || dim || half ? 3 : 4, minor || dim || half ? "minor 3rd" : "major 3rd");
  if (dim || half || q.includes("b5")) iv.set(6, "flat 5th");
  else if (aug) iv.set(8, "sharp 5th");
  else iv.set(7, "5th");
  if (q === "5") iv = new Map([[0, "root"], [7, "5th"]]);
  const ext = /(7|9|11|13)/.test(q) && !q.includes("add");
  if (q.includes("6") && !q.includes("13")) iv.set(9, "6th");
  if (dim && q.includes("7")) iv.set(9, "dim 7th");
  else if (q.includes("maj7") || q.includes("maj9") || q.includes("M7") || q.includes("maj13")) iv.set(11, "major 7th");
  else if (ext) iv.set(10, "7th");
  if (q.includes("9")) iv.set(q.includes("b9") ? 1 : q.includes("#9") ? 3 : 2, q.includes("b9") ? "flat 9th" : q.includes("#9") ? "sharp 9th" : "9th");
  if (q.includes("11")) iv.set(5, "11th");
  if (q.includes("13")) iv.set(9, "13th");
  const pcs = [], intervals = [];
  for (const [k, v] of iv) { pcs.push((root + k) % 12); intervals.push(v); }
  return { root, bass: m[4] ? pc(m[4]) : -1, pcs, intervals };
}

// ── shapes ──────────────────────────────────────────────────────────────

const X = -1;
const OPEN = {
  C: [X, 3, 2, 0, 1, 0], C7: [X, 3, 2, 3, 1, 0], Cmaj7: [X, 3, 2, 0, 0, 0],
  D: [X, X, 0, 2, 3, 2], Dm: [X, X, 0, 2, 3, 1], D7: [X, X, 0, 2, 1, 2],
  Dmaj7: [X, X, 0, 2, 2, 2], Dm7: [X, X, 0, 2, 1, 1], Dsus2: [X, X, 0, 2, 3, 0], Dsus4: [X, X, 0, 2, 3, 3],
  E: [0, 2, 2, 1, 0, 0], Em: [0, 2, 2, 0, 0, 0], E7: [0, 2, 0, 1, 0, 0],
  Em7: [0, 2, 2, 0, 3, 0], Esus4: [0, 2, 2, 2, 0, 0], Emaj7: [0, 2, 1, 1, 0, 0],
  F: [1, 3, 3, 2, 1, 1], Fmaj7: [X, X, 3, 2, 1, 0],
  G: [3, 2, 0, 0, 0, 3], G7: [3, 2, 0, 0, 0, 1], Gmaj7: [3, 2, 0, 0, 0, 2], Gsus4: [3, 3, 0, 0, 1, 3],
  A: [X, 0, 2, 2, 2, 0], Am: [X, 0, 2, 2, 1, 0], A7: [X, 0, 2, 0, 2, 0],
  Am7: [X, 0, 2, 0, 1, 0], Amaj7: [X, 0, 2, 1, 2, 0], Asus2: [X, 0, 2, 2, 0, 0], Asus4: [X, 0, 2, 2, 3, 0],
  B7: [X, 2, 1, 2, 0, 2],
};
const E_SHAPE = { "": [0, 2, 2, 1, 0, 0], m: [0, 2, 2, 0, 0, 0], 7: [0, 2, 0, 1, 0, 0], m7: [0, 2, 0, 0, 0, 0], sus4: [0, 2, 2, 2, 0, 0] };
const A_SHAPE = {
  "": [X, 0, 2, 2, 2, 0], m: [X, 0, 2, 2, 1, 0], 7: [X, 0, 2, 0, 2, 0], m7: [X, 0, 2, 0, 1, 0],
  maj7: [X, 0, 2, 1, 2, 0], sus2: [X, 0, 2, 2, 0, 0], sus4: [X, 0, 2, 2, 3, 0], dim: [X, 0, 1, 2, 1, X],
};

export function simplify(suffix) {
  const s = suffix.replace(/[()]/g, "");
  if (!s || s === "M" || s === "5" || s === "add9" || s === "6") return "";
  if (s === "m" || s === "min" || s === "madd9" || s === "m6") return "m";
  if (s.includes("maj7") || s === "M7" || s.includes("maj9")) return "maj7";
  if (s.includes("dim") || s.includes("°") || s.includes("ø")) return "dim";
  if (s.includes("sus2")) return "sus2";
  if (s.includes("sus")) return "sus4";
  const minor = (s.startsWith("m") && !s.startsWith("maj")) || s.startsWith("min");
  const seventhish = /(7|9|11|13)/.test(s);
  if (minor) return seventhish ? "m7" : "m";
  if (seventhish) return "7";
  return "";
}

/** Frets low E → high E (-1 muted), the quality shown, and whether it was simplified. */
export function shape(chord) {
  const m = CHORD.exec(chord);
  if (!m) return null;
  const root = pc(m[1] + m[2]);
  const suffix = m[3] || "";
  let q = simplify(suffix);
  let simplified = q !== suffix.replace("min", "m");
  const key = SHARPS[root] + q;
  if (OPEN[key]) return { frets: OPEN[key].slice(), quality: q, simplified };
  const eFret = (((root - 4) % 12) + 12) % 12, aFret = (((root - 9) % 12) + 12) % 12;
  let eOff = E_SHAPE[q], aOff = A_SHAPE[q];
  const useE = eOff && eFret >= 1 && (!aOff || eFret <= aFret || aFret === 0);
  let off = useE ? eOff : aOff, base = useE ? eFret : aFret;
  if (!off) { off = A_SHAPE[""]; base = aFret; simplified = true; q = ""; }
  return { frets: off.map((o) => (o < 0 ? -1 : o + base)), quality: q, simplified };
}

/** 0 = open chord, 2 = F (small barre), 3 = full barre. */
export function difficulty(chord) {
  const s = shape(chord);
  if (!s) return 0;
  const key = SHARPS[rootPitchClass(chord)] + s.quality;
  if (OPEN[key]) return key === "F" ? 2 : 0;
  return 3;
}

/** Capo 0..max ranked: fewer barres wins, a lower capo breaks ties. */
export function capoOptions(soundingChords, maxCapo = 7) {
  const out = [];
  for (let c = 0; c <= maxCapo; c++) {
    const shapes = [...new Set(soundingChords.map((ch) => transpose(ch, -c, ch.length > 1 && ch[1] === "b")))];
    let barres = 0, score = 0;
    for (const sh of shapes) { const d = difficulty(sh); score += d; if (d >= 2) barres++; }
    out.push({ capo: c, shapes, barres, score: score + c * 0.15 });
  }
  return out;
}
export const easiest = (opts) => opts.reduce((a, b) => (a && a.score <= b.score ? a : b), null);

// ── song sheets ─────────────────────────────────────────────────────────

const TAB_LINE = /^\s*[eEBGDAbgda][#b]?\s*[|:]?[-0-9hpbrsx/\\~|*().^v ]{4,}$/;
const BRACKET_HEADER = /^\s*\[([^\]]+)\]\s*:?\s*$/;
const WORD_HEADER = /^\s*(intro|verse|chorus|pre-?chorus|bridge|outro|solo|interlude|ending|coda|hook|refrain|instrumental)\b[^a-z]{0,12}(x\s?\d+[^a-z]{0,4})?:?\s*$/i;
const INLINE_SRC = "\\[([^\\]\\s]+)\\]";

export function isTabLine(l) {
  if (!TAB_LINE.test(l)) return false;
  return (l.match(/-/g) || []).length >= 3;
}

export function header(l) {
  const m = BRACKET_HEADER.exec(l);
  if (m && !isChord(m[1].trim())) return m[1].trim();
  if (WORD_HEADER.test(l)) return l.trim().replace(/:$/, "");
  return null;
}

export function hasInlineChords(l) {
  for (const m of l.matchAll(new RegExp(INLINE_SRC, "g"))) if (isChord(m[1])) return true;
  return false;
}

const rtrim = (s) => s.replace(/\s+$/, "");
const ZERO_WIDTH = /[\p{Mn}\p{Me}\p{Cf}]/u;
/** One column per character; marks and joiners take no space. */
export const columns = (s) => { let n = 0; for (const ch of s) if (!ZERO_WIDTH.test(ch)) n += ch.length > 1 ? 1 : 1; return n; };
const width = (s) => { let n = 0; for (let i = 0; i < s.length; i++) if (!ZERO_WIDTH.test(s[i])) n++; return n; };

/**
 * Blocks: {kind:"header", text} | {kind:"line", segments:[{chord,text}], chordLine?, lyricLine?} |
 * {kind:"tab", lines} | {kind:"blank"}
 */
export function parse(body) {
  const out = [];
  const lines = body.replace(/\r/g, "").replace(/\t/g, "    ").split("\n");
  let i = 0;
  while (i < lines.length) {
    const l = rtrim(lines[i]);
    if (!l.trim()) {
      if (!out.length || out[out.length - 1].kind !== "blank") out.push({ kind: "blank" });
      i++; continue;
    }
    if (isTabLine(l)) {
      const tab = [];
      while (i < lines.length && isTabLine(rtrim(lines[i]))) tab.push(rtrim(lines[i++]));
      out.push({ kind: "tab", lines: tab });
      continue;
    }
    const h = header(l);
    if (h != null) { out.push({ kind: "header", text: h }); i++; continue; }
    if (hasInlineChords(l)) { out.push({ kind: "line", segments: inline(l) }); i++; continue; }
    if (isChordLine(l)) {
      const next = i + 1 < lines.length ? rtrim(lines[i + 1]) : "";
      const lt = l.trim();
      const barLine = l.includes("|") || lt.startsWith("/") || lt.startsWith("[");
      const lyricBelow = !barLine && next.trim() && !isChordLine(next) && !isTabLine(next) && header(next) == null && !hasInlineChords(next);
      out.push({ kind: "line", segments: merge(l, lyricBelow ? next : ""), chordLine: l, lyricLine: lyricBelow ? next : null });
      i += lyricBelow ? 2 : 1;
      continue;
    }
    out.push({ kind: "line", segments: [{ chord: null, text: l.trim() }] });
    i++;
  }
  while (out.length && out[out.length - 1].kind === "blank") out.pop();
  while (out.length && out[0].kind === "blank") out.shift();
  return out;
}

export function merge(chordLine, lyric) {
  const pos = [], names = [];
  for (const m of chordLine.matchAll(tokenRe())) {
    if (isChord(m[0])) { pos.push(lyricIndexAt(lyric, width(chordLine.slice(0, m.index)))); names.push(m[0]); }
  }
  const segs = [];
  const len = lyric.length;
  let first = pos[0];
  if (first > 0) {
    const pre = lyric.slice(0, first);
    if (pre.trim()) segs.push({ chord: null, text: pre });
    else first = 0;
  }
  for (let k = 0; k < pos.length; k++) {
    let a = k === 0 ? first : pos[k];
    const b = k + 1 < pos.length ? pos[k + 1] : len;
    if (k === 0 && !segs.length) a = 0;
    segs.push({ chord: names[k], text: lyric.slice(Math.min(a, len), Math.min(Math.max(a, b), len)) });
  }
  return segs;
}

let segmenter = null;
function boundaries(s) {
  if (typeof Intl !== "undefined" && Intl.Segmenter) {
    segmenter = segmenter || new Intl.Segmenter(undefined, { granularity: "grapheme" });
    const out = [];
    for (const seg of segmenter.segment(s)) out.push(seg.index);
    out.push(s.length);
    return out;
  }
  return Array.from({ length: s.length + 1 }, (_, i) => i);
}

function safeBoundary(s, b) {
  if (b <= 0 || b >= s.length) return true;
  const prev = s[b - 1], next = s[b];
  if (prev === "්" || prev === "‍" || next === "‍" || next === "්") return false;
  return !/[\p{Mn}\p{Mc}\p{Me}]/u.test(next);
}

/** Lyric index whose column is closest to x, never splitting a Sinhala letter from its signs. */
export function lyricIndexAt(lyric, x) {
  if (x <= 0 || !lyric) return 0;
  let best = 0, bestDist = Infinity;
  for (const b of boundaries(lyric)) {
    if (!safeBoundary(lyric, b)) continue;
    const d = Math.abs(width(lyric.slice(0, b)) - x);
    if (d < bestDist - 0.01) { bestDist = d; best = b; }
  }
  return best;
}

/** Rebuilds a chord line after transposing, keeping each chord at the column it was typed. */
export function transposeLine(chordLine, semis) {
  if (!semis) return chordLine;
  let out = "";
  for (const m of chordLine.matchAll(new RegExp(CHORD_TOKEN_SRC + "|[|/\\[\\]]+", "g"))) {
    let tok = m[0];
    if (isChord(tok)) tok = transpose(tok, semis, tok.length > 1 && tok[1] === "b");
    const bar = "|/[]".includes(tok[0]) || (out.length > 0 && "|/[]".includes(out[out.length - 1]));
    const col = out.length > m.index && !bar ? out.length + 1 : Math.max(m.index, out.length);
    out = out.padEnd(col, " ") + tok;
  }
  return out;
}

export function inline(l) {
  const segs = [];
  let last = 0, chord = null;
  for (const m of l.matchAll(new RegExp(INLINE_SRC, "g"))) {
    if (!isChord(m[1])) continue;
    const text = l.slice(last, m.index);
    if (chord != null || text) segs.push({ chord, text });
    chord = m[1];
    last = m.index + m[0].length;
  }
  segs.push({ chord, text: l.slice(last) });
  return segs;
}

const REPEAT_END = /(?<![/\-])\s*(?:(\/{2,4})|\(?[xX×]\s?([2-9])\)?)\s*$/;
/** How many times a line is played, from "//" or "x2" at its end; 0 if none. */
export function repeatCount(line) {
  if (line == null) return 0;
  const m = REPEAT_END.exec(line);
  if (!m || m.index === 0) return 0;
  return m[1] != null ? m[1].length : parseInt(m[2], 10);
}
export function stripRepeat(line) {
  const m = REPEAT_END.exec(line);
  return m && m.index > 0 ? line.slice(0, m.index) : line;
}

/** Every chord in a song body, in order of first appearance. */
export function songChords(body) {
  const seen = new Set();
  for (const b of parse(body)) if (b.kind === "line") for (const s of b.segments) if (s.chord) seen.add(s.chord);
  return [...seen];
}

// ── scales and arpeggios (ScaleTheory) ──────────────────────────────────

export const SCALES = [
  { name: "Major", steps: [0, 2, 4, 5, 7, 9, 11] },
  { name: "Natural minor", steps: [0, 2, 3, 5, 7, 8, 10] },
  { name: "Major pentatonic", steps: [0, 2, 4, 7, 9] },
  { name: "Minor pentatonic", steps: [0, 3, 5, 7, 10] },
  { name: "Blues", steps: [0, 3, 5, 6, 7, 10] },
  { name: "Harmonic minor", steps: [0, 2, 3, 5, 7, 8, 11] },
  { name: "Dorian", steps: [0, 2, 3, 5, 7, 9, 10] },
  { name: "Mixolydian", steps: [0, 2, 4, 5, 7, 9, 10] },
];
export const INTERVALS = ["Root", "Minor 2nd", "Major 2nd", "Minor 3rd", "Major 3rd", "Perfect 4th",
  "Flat 5th", "Perfect 5th", "Minor 6th", "Major 6th", "Minor 7th", "Major 7th"];
const minorFeel = (sc) => sc.steps.includes(3);
export function useFlats(root, sc) {
  const major = minorFeel(sc) ? (root + 3) % 12 : root;
  return [5, 10, 3, 8, 1, 6].includes(major);
}
const isBlues = (sc) => sc.steps.length === 6;
export const notesPerString = (sc) => (sc.steps.length <= 6 ? 2 : 3);
export const shapeCount = (sc) => (isBlues(sc) ? 5 : sc.steps.length);
const MINOR_PENT = { name: "Minor pentatonic", steps: [0, 3, 5, 7, 10] };

const pos = (string, fret, finger, interval) => {
  const midi = STANDARD_TUNING[string] + fret;
  return { string, fret, midi, pc: pitchClass(midi), finger, interval };
};

function fingers3(f) {
  const r = [0, 0, 0], base = f[0];
  if (base === 0) {
    r[1] = Math.max(1, Math.min(4, f[1]));
    r[2] = Math.min(4, Math.max(r[1] + 1, Math.min(4, f[2])));
    return r;
  }
  const span = f[2] - base;
  r[0] = 1;
  if (span >= 3) { r[1] = f[1] - base === 1 ? 2 : 3; r[2] = 4; }
  else { r[1] = 1 + (f[1] - base); r[2] = 1 + span; }
  return r;
}

function withBoxFingers(list) {
  let base = 99;
  for (const p of list) if (p.fret > 0) base = Math.min(base, p.fret);
  const finger = list.map((p) => (p.fret === 0 ? 0 : Math.max(1, Math.min(4, p.fret - base + 1))));
  for (let i = list.length - 1; i > 0; i--) {
    const p = list[i], q = list[i - 1];
    if (q.string === p.string && q.fret > 0 && q.fret < p.fret && finger[i - 1] >= finger[i]) finger[i - 1] = Math.max(1, finger[i] - 1);
  }
  return list.map((p, i) => pos(p.string, p.fret, finger[i], p.interval));
}

/** A playable shape, low E to high E, ascending. Shape k starts on the k-th note of the scale. */
export function scaleShape(root, sc, shapeIndex) {
  if (isBlues(sc)) return bluesBox(root, shapeIndex);
  const n = sc.steps.length, nps = notesPerString(sc);
  const startPc = (root + sc.steps[shapeIndex % n]) % 12;
  const startFret = (((startPc - pitchClass(STANDARD_TUNING[0])) % 12) + 12) % 12;
  let midi = STANDARD_TUNING[0] + startFret, degree = shapeIndex % n;
  const frets = [], mids = [];
  for (let s = 0; s < 6; s++) {
    frets.push([]); mids.push([]);
    for (let i = 0; i < nps; i++) {
      mids[s].push(midi);
      frets[s].push(midi - STANDARD_TUNING[s]);
      const next = (degree + 1) % n;
      midi += (sc.steps[next] - sc.steps[degree] + 12) % 12;
      degree = next;
    }
  }
  const all = frets.flat();
  const max = Math.max(...all), min = Math.min(...all);
  const shift = min < 0 ? 12 : max > 15 && min >= 12 ? -12 : 0;
  let out = [];
  for (let s = 0; s < 6; s++) {
    const f = frets[s].map((x) => x + shift);
    const fing = nps === 3 ? fingers3(f) : null;
    for (let i = 0; i < nps; i++) {
      const iv = (((mids[s][i] - root) % 12) + 12) % 12;
      out.push(pos(s, f[i], fing ? fing[i] : 0, INTERVALS[iv]));
    }
  }
  if (nps === 2) out = withBoxFingers(out);
  return out;
}

function bluesBox(root, shapeIndex) {
  const box = scaleShape(root, MINOR_PENT, shapeIndex % 5);
  let lo = 99, hi = 0;
  for (const p of box) { if (p.fret > 0) lo = Math.min(lo, p.fret); hi = Math.max(hi, p.fret); }
  if (lo === 99) lo = 0;
  const blue = (root + 6) % 12;
  const out = box.slice();
  for (let i = 0; i + 1 < box.length; i++) {
    const a = box[i], b = box[i + 1];
    if (a.pc !== (root + 5) % 12) continue;
    const midi = a.midi + 1;
    let add = null;
    const fa = midi - STANDARD_TUNING[a.string];
    if (fa <= Math.max(hi, lo + 3)) add = pos(a.string, fa, 0, INTERVALS[6]);
    else { const fb = midi - STANDARD_TUNING[b.string]; if (fb >= 0) add = pos(b.string, fb, 0, INTERVALS[6]); }
    if (add && add.pc === blue) out.push(add);
  }
  out.sort((x, y) => x.midi - y.midi);
  return withBoxFingers(out);
}

export const CHORD_TYPES = ["", "m", "7", "maj7", "m7", "sus2", "sus4", "6", "m6", "9", "add9", "dim", "dim7", "m7b5", "aug"];
export const CHORD_TYPE_NAMES = ["Major", "Minor", "7", "Maj7", "m7", "sus2", "sus4", "6", "m6", "9", "add9", "dim", "dim7", "m7♭5", "aug"];

const cap = (s) => (s === "root" ? "Root" : s ? s[0].toUpperCase() + s.slice(1) : s);
function chordInterval(t, p) {
  if (t) { const i = t.pcs.indexOf(p); if (i >= 0) return cap(t.intervals[i]); }
  return t ? INTERVALS[(((p - t.root) % 12) + 12) % 12] : "";
}

export function chordFingers(frets) {
  const f = [0, 0, 0, 0, 0, 0];
  let min = 99, fretted = 0;
  for (const x of frets) if (x > 0) { min = Math.min(min, x); fretted++; }
  const atMin = frets.filter((x) => x === min).length;
  const barre = fretted >= 5 && atMin >= 2;
  const order = [];
  for (let s = 0; s < 6; s++) if (frets[s] > 0 && !(barre && frets[s] === min)) order.push(s);
  order.sort((a, b) => (frets[a] !== frets[b] ? frets[a] - frets[b] : a - b));
  let next = barre ? 2 : 1;
  for (let s = 0; s < 6; s++) f[s] = frets[s] <= 0 ? 0 : barre && frets[s] === min ? 1 : 0;
  for (const s of order) f[s] = Math.min(4, next++);
  return f;
}

/** The chord as you hold it, low string to high, with fingering. */
export function chordShapeNotes(chord) {
  const t = tones(chord), frets = shape(chord).frets, fing = chordFingers(frets), out = [];
  for (let s = 0; s < 6; s++) {
    if (frets[s] < 0) continue;
    out.push(pos(s, frets[s], fing[s], chordInterval(t, pitchClass(STANDARD_TUNING[s] + frets[s]))));
  }
  return out;
}

/** Every chord note in the grip's position, low to high, one of each pitch. */
export function arpeggio(chord) {
  const t = tones(chord);
  if (!t) return chordShapeNotes(chord);
  const frets = shape(chord).frets;
  let min = 99;
  for (const x of frets) if (x > 0) min = Math.min(min, x);
  const open = frets.includes(0);
  const lo = open || min === 99 ? 0 : min, hi = lo === 0 ? 4 : lo + 3;
  const out = [];
  let lastMidi = -1;
  for (let s = 0; s < 6; s++) {
    for (let fr = lo; fr <= hi; fr++) {
      const midi = STANDARD_TUNING[s] + fr;
      if (!t.pcs.includes(pitchClass(midi)) || midi <= lastMidi) continue;
      const finger = fr === 0 ? 0 : Math.max(1, Math.min(4, fr - (lo === 0 ? 1 : lo) + 1));
      out.push(pos(s, fr, finger, chordInterval(t, pitchClass(midi))));
      lastMidi = midi;
    }
  }
  return out;
}

export function order(asc, direction) {
  if (direction === 0) return asc.slice();
  if (direction === 1) return asc.slice().reverse();
  return asc.concat(asc.slice(0, -1).reverse());
}
