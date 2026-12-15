// Listen & write, the maths part: finds the music in a recording, its key and steady chords (SongAnalyzer),
// and turns chords + recognised words into a song sheet (SongTranscriber). Ported from the Android app.
const SHARPS = ["C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"];
export const N = 8192, HOP = 2048;
const M_LO = 31, M_HI = 96;
const QUAL = ["", "m", "7"];
const IV = [[0, 4, 7], [0, 3, 7], [0, 4, 7, 10]];
const QPRIOR = [0, 0, Math.fround(-0.035)];
const NCH = 12 * QUAL.length;
const MAJ = [6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88];
const MIN = [6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17];
const f32 = Math.fround;

function fft(re, im) {
  const n = re.length;
  for (let i = 1, j = 0; i < n; i++) {
    let bit = n >> 1;
    for (; (j & bit) !== 0; bit >>= 1) j ^= bit;
    j ^= bit;
    if (i < j) { let t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t; }
  }
  for (let len = 2; len <= n; len <<= 1) {
    const ang = (-2 * Math.PI) / len, wr = f32(Math.cos(ang)), wi = f32(Math.sin(ang));
    for (let i = 0; i < n; i += len) {
      let cr = 1, ci = 0;
      for (let k = 0; k < len / 2; k++) {
        const a = i + k, b = a + len / 2;
        const xr = f32(re[b] * cr - im[b] * ci), xi = f32(re[b] * ci + im[b] * cr);
        re[b] = re[a] - xr; im[b] = im[a] - xi;
        re[a] += xr; im[a] += xi;
        const t = f32(cr * wr - ci * wi);
        ci = f32(cr * wi + ci * wr);
        cr = t;
      }
    }
  }
}

const midiHz = (m) => 440 * Math.pow(2, (m - 69) / 12);

function normalize(v) {
  let n = 0;
  for (const x of v) n += x * x;
  n = Math.sqrt(n);
  if (n > 0) for (let i = 0; i < v.length; i++) v[i] = v[i] / n;
}
function dot(a, b) { let s = 0; for (let i = 0; i < 12; i++) s = f32(s + f32(a[i] * b[i])); return s; }
function templates() {
  const t = [];
  for (let root = 0; root < 12; root++) for (let q = 0; q < QUAL.length; q++) {
    const v = new Float32Array(12);
    for (const iv of IV[q]) v[(root + iv) % 12] = iv === 0 ? 1.2 : iv === 10 ? 0.8 : 1;
    normalize(v);
    t.push(v);
  }
  return t;
}
const TEMPLATES = templates();
function bestTemplate(c) { let b = 0; for (const t of TEMPLATES) b = Math.max(b, dot(c, t)); return b; }
function maxOff(bass, root, iv) {
  let m = 0;
  for (let i = 0; i < 12; i++) { if (!iv.some((k) => (root + k) % 12 === i)) m = Math.max(m, bass[i]); }
  return m;
}
function corr(x, prof, root) {
  let mx = 0, mp = 0;
  for (let i = 0; i < 12; i++) { mx += x[i]; mp += prof[i]; }
  mx /= 12; mp /= 12;
  let sxy = 0, sxx = 0, syy = 0;
  for (let i = 0; i < 12; i++) { const a = x[i] - mx, b = prof[(((i - root) % 12) + 12) % 12] - mp; sxy += a * b; sxx += a * a; syy += b * b; }
  return sxx <= 0 ? -1 : sxy / Math.sqrt(sxx * syy);
}
function percentile(v, q) {
  if (!v.length) return 0;
  const c = Float32Array.from(v).sort();
  return c[Math.min(c.length - 1, Math.floor(f32(f32(q) * c.length)))];
}
function bestKey(c) {
  let sum = 0;
  for (const v of c) sum += v;
  if (sum <= 0) return [-1, 0];
  let root = -1, minor = 0, best = 0.5;
  for (let r = 0; r < 12; r++) {
    const a = corr(c, MAJ, r), b = corr(c, MIN, r);
    if (a > best) { best = a; root = r; minor = 0; }
    if (b > best) { best = b; root = r; minor = 1; }
  }
  return [root, minor];
}
function keyBonus(keyRoot, keyMinor) {
  const bonus = new Float32Array(NCH).fill(-0.02);
  const dia = keyMinor ? [[0, 1], [3, 0], [5, 1], [7, 1], [7, 0], [7, 2], [8, 0], [10, 0], [2, 0]] : [[0, 0], [2, 1], [4, 1], [5, 0], [7, 0], [7, 2], [9, 1], [10, 0], [2, 0]];
  const amount = keyMinor ? [0.06, 0.05, 0.05, 0.03, 0.04, 0.04, 0.05, 0.05, 0.0] : [0.06, 0.05, 0.03, 0.05, 0.06, 0.05, 0.05, 0.02, 0.02];
  for (let i = 0; i < dia.length; i++) bonus[((keyRoot + dia[i][0]) % 12) * QUAL.length + dia[i][1]] = amount[i];
  return bonus;
}
function viterbi(score, from, to, scale, change, label) {
  const len = to - from;
  let prev = new Float32Array(NCH), cur = new Float32Array(NCH);
  const back = [];
  for (let c = 0; c < NCH; c++) prev[c] = score[from][c] * scale;
  back.push(new Int8Array(NCH));
  for (let t = 1; t < len; t++) {
    const bk = new Int8Array(NCH);
    let best = 0;
    for (let c = 1; c < NCH; c++) if (prev[c] > prev[best]) best = c;
    for (let c = 0; c < NCH; c++) {
      const stay = prev[c], jump = f32(prev[best] - change);
      if (stay >= jump) { cur[c] = stay; bk[c] = c; } else { cur[c] = jump; bk[c] = best; }
      cur[c] = cur[c] + f32(score[from + t][c] * scale);
    }
    back.push(bk);
    const sw = prev; prev = cur; cur = sw;
  }
  let c = 0;
  for (let i = 1; i < NCH; i++) if (prev[i] > prev[c]) c = i;
  for (let t = len - 1; t >= 0; t--) { label[from + t] = c; c = back[t][c]; }
}
function detectMusic(db, tonal, spread, chordness, floorDb, minTonal) {
  const n = db.length;
  let m = new Array(n);
  for (let f = 0; f < n; f++) m[f] = db[f] > Math.max(floorDb + 10, -60) && tonal[f] > minTonal && spread[f] >= 2 && chordness[f] > 0.7;
  const out = new Array(n), h = 7;
  for (let i = 0; i < n; i++) {
    let on = 0, all = 0;
    for (let j = Math.max(0, i - h); j <= Math.min(n - 1, i + h); j++) { all++; if (m[j]) on++; }
    out[i] = on * 2 > all;
  }
  m = out;
  for (let i = 0; i < n; i++) { if (m[i]) continue; const s = i; while (i < n && !m[i]) i++; if (s > 0 && i < n && i - s < 12) for (let j = s; j < i; j++) m[j] = true; }
  for (let i = 0; i < n; i++) { if (!m[i]) continue; const s = i; while (i < n && m[i]) i++; if (i - s < 24) for (let j = s; j < i; j++) m[j] = false; }
  return m;
}

/**
 * audio: Int16Array (mono). Returns {frames:[{ms, chord|null}], music:[[startMs,endMs]], key:"D minor"|null}.
 * onProgress(fraction) is called now and then.
 */
export function analyze(audio, samples, sr, onProgress) {
  const frames = samples < N ? 0 : 1 + Math.floor((samples - N) / HOP);
  const nm = M_HI - M_LO + 1;
  const amp = [], white = [], db = new Float32Array(frames);
  const kMax = Math.min(N / 2 - 1, Math.floor((midiHz(M_HI + 0.5) * N) / sr) + 1);
  const kMin = Math.max(1, Math.floor((midiHz(M_LO - 0.5) * N) / sr));
  const binM = new Int32Array(kMax + 1), binW = new Float32Array(kMax + 1);
  for (let k = kMin; k <= kMax; k++) {
    const midi = 69 + (12 * Math.log((k * sr) / N / 440)) / Math.log(2);
    const m = Math.round(midi);
    binM[k] = m - M_LO;
    binW[k] = Math.max(0, 1 - 2 * Math.abs(midi - m) * 0.8);
  }
  const win = new Float32Array(N);
  for (let i = 0; i < N; i++) win[i] = 0.5 - 0.5 * Math.cos((2 * Math.PI * i) / (N - 1));
  const re = new Float32Array(N), im = new Float32Array(N), tmp13 = new Float32Array(13);
  for (let f = 0; f < frames; f++) {
    const off = f * HOP;
    let e = 0;
    for (let i = 0; i < N; i++) { const v = f32(audio[off + i] / 32768); e += v * v; re[i] = v * win[i]; im[i] = 0; }
    db[f] = 10 * Math.log10(e / N + 1e-12);
    fft(re, im);
    const p = new Float32Array(nm);
    for (let k = kMin; k <= kMax; k++) {
      const m = binM[k];
      if (m < 0 || m >= nm || binW[k] <= 0) continue;
      p[m] = p[m] + f32(binW[k] * f32(f32(re[k] * re[k]) + f32(im[k] * im[k])));
    }
    const a = new Float32Array(nm);
    for (let m = 0; m < nm; m++) a[m] = Math.sqrt(p[m]);
    amp.push(a);
    const w = new Float32Array(nm);
    for (let m = 0; m < nm; m++) {
      let c = 0;
      for (let j = Math.max(0, m - 6); j <= Math.min(nm - 1, m + 6); j++) tmp13[c++] = a[j];
      const sorted = tmp13.subarray(0, c).sort();
      const floor = sorted[c >> 1];
      w[m] = Math.max(0, f32(a[m] - f32(1.15 * floor)));
    }
    white.push(w);
    if (onProgress && (f & 63) === 0) onProgress((0.7 * f) / Math.max(1, frames));
  }
  const held = Array.from({ length: frames }, () => new Float32Array(nm));
  const tmp9 = new Float32Array(9);
  for (let m = 0; m < nm; m++) for (let f = 0; f < frames; f++) {
    let c = 0;
    for (let j = Math.max(0, f - 4); j <= Math.min(frames - 1, f + 4); j++) tmp9[c++] = white[j][m];
    held[f][m] = tmp9.subarray(0, c).sort()[c >> 1];
  }
  const heldSum = new Float32Array(frames);
  for (let f = 0; f < frames; f++) for (let m = 0; m < nm; m++) heldSum[f] = heldSum[f] + held[f][m];
  const ref = Math.max(1e-6, f32(percentile(heldSum, 0.9) / 12));
  const chroma = [], bass = [], tonal = new Float32Array(frames), spread = new Float32Array(frames);
  for (let f = 0; f < frames; f++) {
    const ch = new Float32Array(12), bs = new Float32Array(12);
    let tot = 0, heldTot = 0;
    for (let m = 0; m < nm; m++) {
      const midi = m + M_LO, pc = midi % 12, h = held[f][m];
      tot = f32(tot + amp[f][m]); heldTot = f32(heldTot + h);
      if (midi >= 45 && midi <= 88) ch[pc] = ch[pc] + f32(h * (midi > 79 ? f32(0.6) : 1));
      if (midi >= 33 && midi <= 55) bs[pc] = bs[pc] + h;
    }
    tonal[f] = heldTot / Math.max(1e-9, tot);
    let strong = 0, cmax = 0;
    for (let i = 0; i < 12; i++) { ch[i] = Math.log1p(ch[i] / ref); cmax = Math.max(cmax, ch[i]); }
    for (let i = 0; i < 12; i++) if (ch[i] > f32(0.35 * cmax) && cmax > 0) strong++;
    spread[f] = strong;
    normalize(ch);
    let bmax = 0;
    for (const v of bs) bmax = Math.max(bmax, v);
    if (bmax > 0) for (let i = 0; i < 12; i++) bs[i] = bs[i] / bmax;
    chroma.push(ch); bass.push(bs);
  }
  const floorDb = f32(percentile(db, 0.5) - 24);
  const chordness = new Float32Array(frames);
  for (let f = 0; f < frames; f++) chordness[f] = bestTemplate(chroma[f]);
  let music = detectMusic(db, tonal, spread, chordness, floorDb, f32(0.24));
  let on = music.filter(Boolean).length;
  if (on < Math.floor(frames / 10)) {
    const loose = detectMusic(db, tonal, spread, chordness, floorDb, f32(0.17));
    if (loose.filter(Boolean).length >= Math.floor(frames / 4)) music = loose;
  }
  const pre = [new Float64Array(12)];
  for (let f = 0; f < frames; f++) { const r = new Float64Array(12); for (let i = 0; i < 12; i++) r[i] = pre[f][i] + (music[f] ? chroma[f][i] : 0); pre.push(r); }
  const overall = bestKey(pre[frames]);
  const keyAt = new Int32Array(frames), half = 117;
  let cache = null;
  for (let f = 0; f < frames; f++) {
    if (!music[f]) { keyAt[f] = -1; continue; }
    if ((f & 7) === 0 || cache == null) {
      const w = new Float64Array(12), lo = Math.max(0, f - half), hi = Math.min(frames, f + half);
      for (let i = 0; i < 12; i++) w[i] = pre[hi][i] - pre[lo][i];
      cache = bestKey(w);
    }
    keyAt[f] = cache[0] < 0 ? -1 : cache[0] * 2 + cache[1];
  }
  const kb = []; for (let k = 0; k < 24; k++) kb.push(keyBonus(k >> 1, k % 2 === 1));
  const score = Array.from({ length: frames }, () => new Float32Array(NCH));
  for (let f = 0; f < frames; f++) {
    if (!music[f]) continue;
    for (let c = 0; c < NCH; c++) {
      const root = Math.floor(c / QUAL.length), q = c % QUAL.length;
      let s = f32(f32(dot(chroma[f], TEMPLATES[c]) + QPRIOR[q]) + (keyAt[f] < 0 ? 0 : kb[keyAt[f]][c]));
      s = f32(s + f32(f32(0.12) * bass[f][root]));
      s = f32(s - f32(f32(0.04) * maxOff(bass[f], root, IV[q])));
      score[f][c] = s;
    }
    if (onProgress && (f & 255) === 0) onProgress(0.7 + (0.2 * f) / Math.max(1, frames));
  }
  const label = new Int32Array(frames).fill(-1);
  for (let f = 0; f < frames;) {
    if (!music[f]) { f++; continue; }
    const s0 = f;
    while (f < frames && music[f]) f++;
    viterbi(score, s0, f, 50, 13, label);
  }
  const out = [];
  for (let i = 0; i < frames; i++) out.push({ ms: Math.floor(((i * HOP + N / 2) * 1000) / sr), chord: label[i] < 0 ? null : SHARPS[Math.floor(label[i] / QUAL.length)] + QUAL[label[i] % QUAL.length] });
  const segs = [];
  for (let i = 0; i < frames; i++) {
    if (!music[i]) continue;
    const s = i;
    while (i < frames && music[i]) i++;
    segs.push([Math.max(0, Math.floor((s * HOP * 1000) / sr) - 300), Math.min(Math.floor((samples * 1000) / sr), Math.floor((((i - 1) * HOP + N) * 1000) / sr) + 300)]);
  }
  if (onProgress) onProgress(1);
  return { frames: out, music: segs, key: overall[0] < 0 ? null : SHARPS[overall[0]] + (overall[1] === 1 ? " minor" : " major") };
}

// ── chords + words → sheet (SongTranscriber) ──

export function changes(frames, minMs) {
  const steady = [];
  for (let i = 0; i < frames.length; i++) {
    const count = new Map();
    let best = frames[i].chord, bestN = 0;
    for (let k = Math.max(0, i - 2); k <= Math.min(frames.length - 1, i + 2); k++) {
      const c = frames[k].chord;
      if (c == null) continue;
      const n = (count.get(c) || 0) + 1;
      count.set(c, n);
      if (n > bestN) { bestN = n; best = c; }
    }
    steady.push(bestN >= 2 ? best : frames[i].chord);
  }
  const runs = [], names = [];
  for (let i = 0; i < frames.length; i++) {
    const c = steady[i], t = frames[i].ms;
    if (c == null) continue;
    if (names.length && names[names.length - 1] === c && t - runs[runs.length - 1][1] < 1500) runs[runs.length - 1][1] = t;
    else { names.push(c); runs.push([t, t]); }
  }
  const out = [];
  for (let i = 0; i < names.length; i++) {
    const len = runs[i][1] - runs[i][0];
    if (len < minMs && names.length > 1) continue;
    if (out.length && out[out.length - 1].chord === names[i]) continue;
    out.push({ ms: runs[i][0], chord: names[i] });
  }
  return out;
}

export function chordChart(ch) {
  let sb = "[Chords]\n", n = 0;
  for (let i = 0; i < ch.length; i++) {
    if (i > 0 && ch[i].ms - ch[i - 1].ms > 12000 && n > 0) { sb += "\n\n"; n = 0; }
    if (n === 4) { sb += "\n"; n = 0; }
    if (n > 0) sb += "    ";
    sb += ch[i].chord;
    n++;
  }
  return sb + "\n";
}

const width = (s) => { let n = 0; for (let i = 0; i < s.length; i++) if (!/[\p{Mn}\p{Me}\p{Cf}]/u.test(s[i])) n++; return n; };
const place = (sb, col, tok) => { col = Math.max(col, sb.length === 0 ? 0 : sb.length + 1); return sb.padEnd(col, " ") + tok; };

/** words: [{text, start, end}] in ms. */
export function sheet(ch, words) {
  if (!words.length) return chordChart(ch);
  const gaps = [];
  for (let i = 1; i < words.length; i++) gaps.push(Math.max(0, words[i].start - words[i - 1].end));
  if (!gaps.length) gaps.push(0);
  const median = gaps.slice().sort((a, b) => a - b)[gaps.length >> 1];
  const pauseMs = Math.max(350, Math.min(900, Math.floor(median * 2.5)));
  const lines = [];
  let cur = [], chars = 0;
  for (const w of words) {
    if (cur.length) {
      const prev = cur[cur.length - 1], gap = w.start - prev.end;
      let pause = gap > pauseMs;
      const chordHere = ch.some((c) => Math.abs(c.ms - w.start) < 220);
      if (chordHere && cur.length >= 4 && gap > median * 1.6 + 60) pause = true;
      const full = cur.length >= 9 || chars + w.text.length > 40;
      const phrase = /[.!?,;]$/.test(prev.text) && cur.length >= 3;
      if (pause || full || phrase) { lines.push(cur); cur = []; chars = 0; }
    }
    cur.push(w);
    chars += w.text.length + 1;
  }
  if (cur.length) lines.push(cur);
  let out = "", ci = 0, intro = "";
  const firstWord = lines[0][0].start;
  while (ci < ch.length && ch[ci].ms < firstWord - 400) { if (intro) intro += "    "; intro += ch[ci].chord; ci++; }
  if (intro) out += "[Intro]\n" + intro + "\n\n[Verse 1]\n";
  let active = ci > 0 ? ch[ci - 1].chord : null;
  for (let li = 0; li < lines.length; li++) {
    const line = lines[li], lineStart = line[0].start;
    const nextStart = li + 1 < lines.length ? lines[li + 1][0].start : Infinity;
    if (li > 0 && lineStart - lines[li - 1][lines[li - 1].length - 1].end > 3500) out += "\n";
    let text = "";
    const at = [];
    line.forEach((w, k) => { if (k > 0) text += " "; at.push(text.length); text += w.text; });
    let chords = "", any = false;
    const changeAtStart = ci < ch.length && ch[ci].ms <= lineStart + 250;
    if (!changeAtStart && active != null) { chords = place(chords, 0, active); any = true; }
    while (ci < ch.length && ch[ci].ms < nextStart - 250) {
      const c = ch[ci];
      let col, wi = -1;
      for (let k = 0; k < line.length; k++) if (line[k].end > c.ms - 150) { wi = k; break; }
      if (wi < 0) col = width(text) + 2;
      else {
        const w = line[wi];
        if (c.ms > w.start + f32((w.end - w.start) * f32(0.6)) && wi + 1 < line.length) wi++;
        col = width(text.slice(0, at[wi]));
      }
      chords = place(chords, col, c.chord);
      active = c.chord; any = true; ci++;
    }
    if (any) out += chords + "\n";
    out += text + "\n";
  }
  let outro = "";
  while (ci < ch.length) { if (outro) outro += "    "; outro += ch[ci++].chord; }
  if (outro) out += "\n[Outro]\n" + outro + "\n";
  return out;
}
