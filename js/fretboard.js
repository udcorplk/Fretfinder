// The fretboard screen (upright neck: tap a fret, light up every place a note lives, or play a note into the mic),
// and the sideways board used in Practice for scales, arpeggios and the note quiz.
import * as D from "./data.js";
import { STANDARD_TUNING, SHARPS, FLATS, pitchClass, pretty } from "./music.js";
import { h, t, icon, toast } from "./ui.js";
import { playMidi, audio, Listener, PitchTracker } from "./audio.js";
import { setNav } from "./app.js";

/** One colour per note letter: C red, D orange, E yellow, F green, G teal, A blue, B violet. */
const LETTER = { C: "#D9574F", D: "#E0893A", E: "#D8B43A", F: "#4FA36B", G: "#3B9DB0", A: "#5470D8", B: "#9670D4" };
export const noteLabel = (p, flats) => pretty((flats ? FLATS : SHARPS)[p]);
export function noteColor(p, flats) {
  const n = (flats ? FLATS : SHARPS)[p];
  const c = LETTER[n[0]];
  return n.length === 1 ? c : mix(c, "#1A1D2A", 0.28);
}
function mix(a, b, f) {
  const pa = [1, 3, 5].map((i) => parseInt(a.slice(i, i + 2), 16)), pb = [1, 3, 5].map((i) => parseInt(b.slice(i, i + 2), 16));
  return "#" + pa.map((v, i) => Math.round(v + (pb[i] - v) * f).toString(16).padStart(2, "0")).join("");
}
const lum = (c) => (0.299 * parseInt(c.slice(1, 3), 16) + 0.587 * parseInt(c.slice(3, 5), 16) + 0.114 * parseInt(c.slice(5, 7), 16)) / 255;

function fitCanvas(cv, cssH) {
  const dpr = Math.min(3, devicePixelRatio || 1), W = cv.clientWidth || cv.parentElement.clientWidth;
  if (cssH) cv.style.height = cssH + "px";
  const H = cssH || cv.clientHeight;
  if (cv.width !== Math.round(W * dpr) || cv.height !== Math.round(H * dpr)) { cv.width = Math.round(W * dpr); cv.height = Math.round(H * dpr); }
  const g = cv.getContext("2d");
  g.setTransform(dpr, 0, 0, dpr, 0, 0);
  return { g, W, H };
}

// ════════════════════════ sideways board (Practice) ════════════════════════

/**
 * notes: [{string, fret, pc}], options: {current, rootPc, flats, pulse}. High E on top, like tab.
 * Returns geometry so taps can be matched to notes.
 */
export function drawSideBoard(cv, notes, { current = -1, rootPc = -1, flats = false, pulse = 0, pop = 1, height = 232, span = null } = {}) {
  const { g, W, H } = fitCanvas(cv, height);
  let lo = 99, hi = 0;
  for (const q of notes) { lo = Math.min(lo, q.fret); hi = Math.max(hi, q.fret); }
  if (lo === 99) { lo = 0; hi = 5; }
  let first = lo <= 1 ? 0 : lo, last = first === 0 ? Math.max(hi, 5) : Math.max(hi, first + 4);
  if (span) { first = span[0]; last = span[1]; }
  const cols = last - Math.max(first, 1) + 1;
  const left = 8, right = W - 8, top = 30, bottom = H - 26;
  const openW = first === 0 ? 30 : 0, cellW = (right - left - openW) / cols, rowH = (bottom - top) / 6;
  const colX = (f) => (f === 0 ? left + openW / 2 : left + openW + cellW * (f - Math.max(first, 1) + 0.5));
  const rowY = (s) => top + rowH * (5 - s + 0.5);
  const boardL = left + openW, boardT = top + rowH * 0.5, boardB = bottom - rowH * 0.5;
  g.clearRect(0, 0, W, H);
  g.fillStyle = "#141823"; rr(g, left - 4, top - 6, right - left + 8, bottom - top + 12, 16); g.fill();
  g.fillStyle = "#6F7690"; g.font = "700 12px Atkinson, sans-serif"; g.textAlign = "center";
  for (let f = Math.max(first, 1); f <= last; f++) g.fillText(String(f), colX(f), 18);
  if (first === 0) g.fillText("0", colX(0), 18);
  g.strokeStyle = "#3A404E"; g.lineWidth = 2;
  for (let i = 0; i <= cols; i++) { const x = boardL + cellW * i; g.beginPath(); g.moveTo(x, boardT); g.lineTo(x, boardB); g.stroke(); }
  if (first === 0) { g.fillStyle = "#E9E1CF"; rr(g, boardL - 4, boardT - 2, 6, boardB - boardT + 4, 2); g.fill(); }
  for (let s = 0; s < 6; s++) { g.strokeStyle = "#8F95A3"; g.lineWidth = 0.9 + (5 - s) * 0.3; g.beginPath(); g.moveTo(first === 0 ? left + 4 : boardL, rowY(s)); g.lineTo(right, rowY(s)); g.stroke(); }
  g.fillStyle = "#3A404E";
  for (let f = Math.max(first, 1); f <= last; f++) {
    const y = bottom + 14, m = f % 12;
    if (m === 0) { dot(g, colX(f) - 5, y, 3); dot(g, colX(f) + 5, y, 3); } else if ([3, 5, 7, 9].includes(m)) dot(g, colX(f), y, 3);
  }
  const rad = Math.min(cellW * 0.36, rowH * 0.46);
  const drawNote = (q, lit) => {
    const x = colX(q.fret), y = rowY(q.string), col = noteColor(q.pc, flats);
    if (lit) {
      g.fillStyle = col + "55"; dot(g, x, y, rad * (1.55 + 0.1 * pulse));
      g.strokeStyle = col + Math.round(200 * (1 - pulse)).toString(16).padStart(2, "0"); g.lineWidth = 2;
      g.beginPath(); g.arc(x, y, rad * (1.2 + 0.9 * pulse), 0, Math.PI * 2); g.stroke();
    }
    const r = lit ? rad * (1.12 + 0.12 * (1 - pop)) : rad;
    g.fillStyle = lit || current < 0 ? col : mix(col, "#141823", 0.18); dot(g, x, y, r);
    if (q.pc === rootPc) { g.strokeStyle = "#F3F5FB"; g.lineWidth = 2.2; g.beginPath(); g.arc(x, y, r - 1.1, 0, Math.PI * 2); g.stroke(); }
    const l = q.label != null ? q.label : noteLabel(q.pc, flats);
    g.fillStyle = lum(col) < 0.42 ? "#F8F9FC" : "#10121A";
    g.font = `800 ${Math.round((l.length > 1 ? 0.78 : 0.95) * r)}px Bricolage, sans-serif`;
    g.textBaseline = "middle"; g.fillText(l, x, y + 1); g.textBaseline = "alphabetic";
  };
  notes.forEach((q, i) => { if (i !== current) drawNote(q, false); });
  if (current >= 0 && notes[current]) drawNote(notes[current], true);
  return { hit: (px, py) => {
    let best = -1, bd = Infinity;
    notes.forEach((q, i) => { const d = (colX(q.fret) - px) ** 2 + (rowY(q.string) - py) ** 2; if (d < bd) { bd = d; best = i; } });
    return bd < (Math.max(cellW, rowH) * 0.75) ** 2 ? best : -1;
  }, colX, rowY, first, last };
}
const dot = (g, x, y, r) => { g.beginPath(); g.arc(x, y, r, 0, Math.PI * 2); g.fill(); };
function rr(g, x, y, w, h, r) { g.beginPath(); g.moveTo(x + r, y); g.arcTo(x + w, y, x + w, y + h, r); g.arcTo(x + w, y + h, x, y + h, r); g.arcTo(x, y + h, x, y, r); g.arcTo(x, y, x + w, y, r); g.closePath(); }

/** Fretting hand with the finger to use lit (0 = open string). */
export function handSvg(finger) {
  const tips = [26, 8, 13, 30];
  let s = '<svg class="hand" viewBox="0 0 104 112" role="img" aria-label="' + (finger ? "Finger " + finger : "Open string") + '">';
  s += '<rect x="24" y="58" width="74" height="50" rx="18" fill="#1C2130"/>';
  s += '<rect x="6" y="66" width="18" height="40" rx="9" fill="#1C2130" transform="rotate(-42 24 84)"/>';
  for (let i = 0; i < 4; i++) {
    const x = 27 + i * 17.5, on = finger === i + 1;
    if (on) s += `<rect x="${x - 4}" y="${tips[i] - 4}" width="22" height="${72 - tips[i]}" rx="11" fill="rgba(232,168,76,0.33)"/>`;
    s += `<rect x="${x}" y="${tips[i]}" width="14" height="${68 - tips[i]}" rx="7" fill="${on ? "#E8A84C" : "#232838"}" stroke="${on ? "none" : "#353C52"}"/>`;
    s += `<text x="${x + 7}" y="${tips[i] + 15}" text-anchor="middle" font-size="11" font-weight="700" font-family="Atkinson, sans-serif" fill="${on ? "#1A1206" : "#959BB0"}">${i + 1}</text>`;
  }
  s += "</svg>";
  const tpl = document.createElement("template");
  tpl.innerHTML = s;
  return tpl.content.firstChild;
}

// ════════════════════════ fretboard screen (upright neck) ════════════════════════

let teardown = null;
export function leaveFretboard() { if (teardown) { teardown(); teardown = null; } }

export function renderFretboard(app) {
  setNav("home");
  const FRETS = 15;
  let flats = D.pref("accidentals", "auto") === "flats";
  let showAll = D.pref("fb_all", false);
  let picked = D.pref("fb_note", 4);
  let heard = -1, listener = null;
  const tracker = new PitchTracker();
  const canvas = h("canvas.board", { "aria-label": t("Fretboard. Tap a fret to hear it and see its note.") });
  const big = h("div.big-note", { style: { fontSize: "54px" } });
  const info = h("div.small.muted");
  const chips = h("div.chip-row");
  const allBtn = h("button.chip");
  const listenBtn = h("button.chip", { onclick: toggleListen }, icon("mic"), t("Listen"));
  app.append(
    h("div.top", h("button.icon-btn", { "aria-label": t("Back"), onclick: () => history.back() }, icon("back")), h("h1", t("Fretboard"))),
    h("div.card.row", big, h("div.grow", h("div", { style: { fontWeight: 700 } }, t("Every place this note lives")), info)),
    chips,
    h("div.row.wrap", { style: { margin: "4px 0 10px" } }, allBtn, listenBtn,
      h("button.chip", { onclick: () => { flats = !flats; draw(); } }, "♯ / ♭")),
    canvas);

  function draw() {
    chips.replaceChildren(...Array.from({ length: 12 }, (_, p) => h("button.chip" + (p === picked ? ".on" : ""), { onclick: () => { picked = p; heard = -1; D.setPref("fb_note", p); draw(); } }, noteLabel(p, flats))));
    allBtn.textContent = showAll ? t("Hide other notes") : t("Show all note names");
    allBtn.onclick = () => { showAll = !showAll; D.setPref("fb_all", showAll); draw(); };
    big.textContent = noteLabel(picked, flats);
    big.style.color = noteColor(picked, flats);
    let count = 0;
    for (let s = 0; s < 6; s++) for (let f = 0; f <= FRETS; f++) if (pitchClass(STANDARD_TUNING[s] + f) === picked) count++;
    info.textContent = count + " " + t("places from the open strings to fret") + " " + FRETS + (heard >= 0 ? " · " + t("heard") : "");
    paint();
  }

  let geo = null;
  function paint() {
    const rowH = 46, W = canvas.clientWidth || canvas.parentElement.clientWidth - 32;
    const { g } = fitCanvas(canvas, rowH * (FRETS + 1) + 30);
    const left = 34, right = W - 10, colW = (right - left) / 6;
    const x = (s) => left + colW * (s + 0.5), y = (f) => 20 + rowH * (f + 0.5);
    g.clearRect(0, 0, W, rowH * (FRETS + 1) + 30);
    g.fillStyle = "#1A1410"; rr(g, left, 20 + rowH, right - left, rowH * FRETS, 10); g.fill();
    g.fillStyle = "#3A2E24";
    for (const f of [3, 5, 7, 9, 15]) dot(g, (left + right) / 2, y(f), 6);
    dot(g, left + colW * 2, y(12), 6); dot(g, left + colW * 4, y(12), 6);
    for (let f = 1; f <= FRETS + 1; f++) { g.fillStyle = f === 1 ? "#E9E1CF" : "#8D939D"; g.fillRect(left, 20 + rowH * f - (f === 1 ? 3 : 1), right - left, f === 1 ? 6 : 2.4); }
    for (let s = 0; s < 6; s++) { g.fillStyle = "#C9B99A"; g.fillRect(x(s) - (1.6 - s * 0.18), 20 + rowH * 0.5, 2 * (1.6 - s * 0.18), rowH * (FRETS + 0.5)); }
    g.fillStyle = "#6F7690"; g.font = "700 12px Atkinson, sans-serif"; g.textAlign = "right";
    for (let f = 1; f <= FRETS; f++) g.fillText(String(f), left - 8, y(f) + 4);
    g.textAlign = "center";
    for (let s = 0; s < 6; s++) {
      for (let f = 0; f <= FRETS; f++) {
        const m = STANDARD_TUNING[s] + f, p = pitchClass(m), on = p === picked;
        if (!on && !showAll) continue;
        const col = noteColor(p, flats), r = on ? 15 : 11;
        g.fillStyle = on ? col : "#232838"; dot(g, x(s), y(f), r);
        if (on && heard === m) { g.strokeStyle = "#fff"; g.lineWidth = 3; g.beginPath(); g.arc(x(s), y(f), r + 4, 0, Math.PI * 2); g.stroke(); }
        g.fillStyle = on ? (lum(col) < 0.42 ? "#fff" : "#10121A") : "#959BB0";
        g.font = `800 ${on ? 13 : 11}px Bricolage, sans-serif`;
        g.fillText(noteLabel(p, flats), x(s), y(f) + 4.5);
      }
    }
    geo = { x, y, colW, rowH, left };
  }

  canvas.addEventListener("click", (e) => {
    if (!geo) return;
    const r = canvas.getBoundingClientRect(), px = e.clientX - r.left, py = e.clientY - r.top;
    const s = Math.floor((px - geo.left) / geo.colW), f = Math.round((py - 20) / geo.rowH - 0.5);
    if (s < 0 || s > 5 || f < 0 || f > FRETS) return;
    audio();
    const m = STANDARD_TUNING[s] + f;
    playMidi(m);
    picked = pitchClass(m); heard = -1;
    draw();
  });

  async function toggleListen() {
    if (listener) { listener.stop(); listener = null; listenBtn.classList.remove("on"); return; }
    try {
      audio();
      listener = new Listener((hz, conf) => {
        const f = tracker.feed(hz, conf, -1);
        if (f <= 0) return;
        const m = Math.round(69 + 12 * Math.log2(f / 440));
        if (m !== heard) { heard = m; picked = pitchClass(m); draw(); }
      });
      await listener.start();
      listenBtn.classList.add("on");
      toast(t("Play a note on your guitar"));
    } catch { toast(t("Allow the microphone to listen.")); listener = null; }
  }

  const onResize = () => paint();
  addEventListener("resize", onResize);
  draw();
  teardown = () => { removeEventListener("resize", onResize); if (listener) listener.stop(); };
}
