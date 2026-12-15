// Practice: scales and arpeggios that play note by note (auto-play, live tempo), a fretboard note quiz,
// a chord finder, and one-minute chord changes.
import * as D from "./data.js";
import * as M from "./music.js";
import { h, t, icon, seg, chordDiagram, toast } from "./ui.js";
import { playMidi, strum, audio, keepAwake } from "./audio.js";
import { drawSideBoard, handSvg, noteLabel, noteColor } from "./fretboard.js";
import { setNav } from "./app.js";

const ROOT_ASCII = ["C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B"];
const ROOT_SHOWN = ["C", "C♯", "D", "E♭", "E", "F", "F♯", "G", "A♭", "A", "B♭", "B"];
const BPM_MIN = 40, BPM_MAX = 200;

let teardown = null;
export function leavePractice() { if (teardown) { teardown(); teardown = null; } }

export function renderPractice(app) {
  setNav("home");
  let tab = D.pref("practice_tab", 0);
  const bodyEl = h("div");
  const tabs = seg([t("Scales"), t("Notes"), t("Chords"), t("Changes")], tab, (i) => { tab = i; D.setPref("practice_tab", i); show(); });
  app.append(h("div.top", h("button.icon-btn", { "aria-label": t("Back"), onclick: () => history.back() }, icon("back")), h("h1", t("Practice"))), tabs, bodyEl);
  function show() {
    leaveInner();
    bodyEl.replaceChildren();
    inner = [scales, quiz, finder, changes][tab](bodyEl) || null;
  }
  let inner = null;
  const leaveInner = () => { if (inner) inner(); inner = null; };
  show();
  teardown = leaveInner;
}

const chip = (label, on, onclick) => h("button.chip" + (on ? ".on" : ""), { onclick }, label);
const chipRow = (items) => { const r = h("div.chip-row", items); requestAnimationFrame(() => { const on = r.querySelector(".on"); if (on) r.scrollLeft = Math.max(0, on.offsetLeft - 40); }); return r; };

// ════════════════════════ scales & arpeggios ════════════════════════

function scales(root) {
  const P = (k, d) => D.pref("s_" + k, d), S = (k, v) => D.setPref("s_" + k, v);
  let st = { mode: P("mode", 0), root: P("root", 0), scale: P("scale", 0), shape: P("shape", 0), croot: P("croot", 9), ctype: P("ctype", 1), cview: P("cview", 1),
    bpm: P("bpm", 84), dir: P("dir", 2), loop: P("loop", true), perBeat: P("per_beat", 1), auto: P("auto", true) };
  let asc = [], seq = [], step = -1, playing = false, timer = 0, flats = false, rootPc = 0, stripPcs = [];
  let raf = 0, pulseT = 0, popT = 0, current = -1, geo = null;
  const save = (k) => S(k, st[k]);

  const box = h("div");
  root.append(box);
  build();

  function build() {
    stop();
    box.replaceChildren();
    const isScale = st.mode === 0;
    box.append(h("p.small.muted", { style: { margin: "10px 2px 0" } }, t("Watch and hear every note of a scale or chord, one at a time, with the finger to use.")));
    box.append(h("div", { style: { marginTop: "10px" } }, seg([t("Scales"), t("Chords")], st.mode, (i) => { st.mode = i; save("mode"); build(); })));
    const rsel = isScale ? st.root : st.croot;
    box.append(chipRow(ROOT_SHOWN.map((n, i) => chip(n, i === rsel, () => { if (isScale) { st.root = i; save("root"); } else { st.croot = i; save("croot"); } build(); }))));
    if (isScale) box.append(chipRow(M.SCALES.map((sc, i) => chip(t(sc.name), i === st.scale, () => { st.scale = i; st.shape = 0; save("scale"); save("shape"); build(); }))));
    else box.append(chipRow(M.CHORD_TYPE_NAMES.map((n, i) => chip(i === 0 ? t("Major") : i === 1 ? t("Minor") : n, i === st.ctype, () => { st.ctype = i; save("ctype"); build(); }))));

    let title, sub;
    if (isScale) {
      const sc = M.SCALES[st.scale], shapes = M.shapeCount(sc);
      if (st.shape >= shapes) st.shape = 0;
      box.append(h("div.row", { style: { marginTop: "8px" } },
        h("button.icon-btn", { "aria-label": t("Previous shape"), onclick: () => { st.shape = (st.shape + shapes - 1) % shapes; save("shape"); build(); } }, "‹"),
        h("div.grow", { style: { textAlign: "center", fontWeight: 700 } }, t("Shape") + " " + (st.shape + 1) + " / " + shapes),
        h("button.icon-btn", { "aria-label": t("Next shape"), onclick: () => { st.shape = (st.shape + 1) % shapes; save("shape"); build(); } }, "›")));
      flats = M.useFlats(st.root, sc);
      asc = M.scaleShape(st.root, sc, st.shape);
      rootPc = st.root;
      title = noteLabel(st.root, flats) + " " + t(sc.name) + (sc.name.includes("pentatonic") ? "" : " " + t("scale"));
      sub = (M.notesPerString(sc) === 3 ? t("3 notes per string") : t("Box shape")) + "  ·  " + t("Shape") + " " + (st.shape + 1);
      stripPcs = sc.steps.map((s) => (st.root + s) % 12);
    } else {
      box.append(h("div", { style: { marginTop: "10px" } }, seg([t("Chord shape"), t("Arpeggio")], st.cview, (i) => { st.cview = i; save("cview"); build(); })));
      const name = ROOT_ASCII[st.croot] + M.CHORD_TYPES[st.ctype];
      const ty = M.CHORD_TYPES[st.ctype];
      flats = M.useFlats(st.croot, ty.startsWith("m") && !ty.startsWith("maj") ? M.SCALES[1] : M.SCALES[0]);
      asc = st.cview === 0 ? M.chordShapeNotes(name) : M.arpeggio(name);
      rootPc = st.croot;
      const tn = M.tones(name);
      stripPcs = tn ? tn.pcs : [st.croot];
      title = ROOT_SHOWN[st.croot] + ty.replace("b5", "♭5") + " " + (st.cview === 0 ? t("chord") : t("arpeggio"));
      sub = st.cview === 0 ? t("String by string, as you hold it") : t("Every chord note in this position");
    }
    seq = M.order(asc, st.dir);

    const canvas = h("canvas.board", { "aria-label": t("Fretboard showing the notes. Tap a note to hear it.") });
    const dirEl = h("div.overline", { style: { letterSpacing: "0.3em" } });
    const noteEl = h("div.big-note", { style: { fontSize: "72px" } });
    const ivEl = h("div", { style: { color: "#E9B96A", fontWeight: 700, letterSpacing: "0.12em", fontSize: "14px" } });
    const handBox = h("div");
    const fingerEl = h("div", { style: { color: "#E9B96A", fontWeight: 700, letterSpacing: "0.12em", fontSize: "12px", textAlign: "center" } });
    const strip = h("div.notes-strip");
    box.append(h("div.scale-card", { style: { marginTop: "14px" } },
      h("div.ttl", title), h("div.subt", sub), h("div.rule"),
      h("div", { style: { marginTop: "12px" } }, canvas),
      h("div.row", { style: { padding: "8px 6px 0" } },
        h("div.grow", { style: { textAlign: "center" } }, dirEl, noteEl, ivEl),
        h("div", handBox, fingerEl)),
      h("div.overline", { style: { marginTop: "14px", letterSpacing: "0.3em" } }, t("NOTES")), strip));

    const playBtn = h("button.pill.primary.block", { style: { marginTop: "14px", minHeight: "52px", fontSize: "17px" }, onclick: () => (playing ? stop() : start()) });
    const bpmEl = h("div.bpm"), nameEl = h("div.small.muted");
    const range = h("input", { type: "range", min: BPM_MIN, max: BPM_MAX, value: st.bpm, "aria-label": t("Tempo") });
    range.addEventListener("input", () => { st.bpm = +range.value; save("bpm"); refreshTempo(); });
    const setBpm = (v) => { st.bpm = Math.max(BPM_MIN, Math.min(BPM_MAX, v)); range.value = st.bpm; save("bpm"); refreshTempo(); };
    box.append(playBtn, h("div.card", { style: { marginTop: "10px" } },
      h("div.row", h("div.grow", h("div.overline", t("TEMPO")), h("div.row", { style: { alignItems: "baseline", gap: "6px" } }, bpmEl, h("span.muted", { style: { fontWeight: 700 } }, t("BPM"))), nameEl),
        h("button.icon-btn", { "aria-label": t("Slower"), onclick: () => setBpm(st.bpm - (st.bpm > 120 ? 5 : 2)) }, "−"),
        h("button.icon-btn", { "aria-label": t("Faster"), onclick: () => setBpm(st.bpm + (st.bpm >= 120 ? 5 : 2)) }, "+")),
      range));
    const dirBtn = h("button.chip"), perBtn = h("button.chip"), loopBtn = h("button.chip"), autoBtn = h("button.chip");
    dirBtn.onclick = () => { const was = playing; stop(); st.dir = (st.dir + 1) % 3; save("dir"); seq = M.order(asc, st.dir); step = -1; refresh(); if (was) start(); };
    perBtn.onclick = () => { st.perBeat = (st.perBeat % 4) + 1; S("per_beat", st.perBeat); refresh(); };
    loopBtn.onclick = () => { st.loop = !st.loop; save("loop"); refresh(); };
    autoBtn.onclick = () => { st.auto = !st.auto; save("auto"); refresh(); };
    box.append(h("div.chip-row", { style: { marginTop: "6px" } }, dirBtn, perBtn, loopBtn, autoBtn),
      h("p.small.muted", t("Tap any note on the neck to hear it. White rings mark the root.")));

    function refreshTempo() {
      bpmEl.textContent = st.bpm;
      const name = st.bpm < 60 ? "Very slow" : st.bpm < 80 ? "Slow" : st.bpm < 110 ? "Medium" : st.bpm < 140 ? "Fast" : "Very fast";
      nameEl.textContent = t(name) + "  ·  " + ((st.bpm * st.perBeat) / 60).toFixed(1) + " " + t("notes a second");
      range.style.setProperty("--p", ((st.bpm - BPM_MIN) / (BPM_MAX - BPM_MIN)) * 100 + "%");
    }
    function refresh() {
      playBtn.replaceChildren(icon(playing ? "pause" : "play"), playing ? t("Stop") : t("Play"));
      playBtn.className = "pill block " + (playing ? "" : "primary");
      dirBtn.textContent = ["↑  " + t("Up"), "↓  " + t("Down"), "↕  " + t("Up and down")][st.dir];
      perBtn.textContent = ["♩  " + t("1 note a beat"), "♫  " + t("2 notes a beat"), "3  " + t("notes a beat"), "4  " + t("notes a beat")][st.perBeat - 1];
      loopBtn.textContent = st.loop ? "⟳  " + t("Loop on") : t("Play once");
      loopBtn.style.color = st.loop ? "var(--teal)" : "";
      autoBtn.textContent = st.auto ? "▶  " + t("Auto-play on") : t("Auto-play off");
      autoBtn.style.color = st.auto ? "var(--amber)" : "";
      refreshTempo();
    }
    function showPos(q, ascIndex, dir) {
      current = ascIndex; popT = performance.now();
      dirEl.textContent = dir || t("NOTE");
      noteEl.textContent = noteLabel(q.pc, flats);
      ivEl.textContent = t(q.interval).toUpperCase();
      handBox.replaceChildren(handSvg(q.finger));
      fingerEl.textContent = q.finger === 0 ? t("OPEN STRING") : t("FINGER") + " " + q.finger;
      strip.replaceChildren(...stripPcs.map((p) => h("span" + (p === q.pc ? ".on" : ""), { style: { color: noteColor(p, flats) } }, noteLabel(p, flats))));
    }
    function idle() {
      current = -1;
      if (!seq.length) return;
      showPos(seq[0], -1, t("READY"));
      current = -1;
    }
    paintLoop.show = showPos;
    paintLoop.refresh = refresh;
    paintLoop.canvas = canvas;
    canvas.addEventListener("click", (e) => {
      if (!geo) return;
      const r = canvas.getBoundingClientRect(), i = geo.hit(e.clientX - r.left, e.clientY - r.top);
      if (i < 0) return;
      stop();
      audio();
      step = seq.indexOf(asc[i]);
      showPos(asc[i], i, null);
      playMidi(asc[i].midi);
    });
    idle();
    refresh();
    raf = requestAnimationFrame(paintLoop);
    if (st.auto) timer = setTimeout(start, 700);
  }

  function paintLoop(ts) {
    pulseT = (ts % 1100) / 1100;
    const pop = Math.min(1, 0.6 + (ts - popT) / 550);
    geo = drawSideBoard(paintLoop.canvas, asc, { current, rootPc, flats, pulse: pulseT, pop });
    raf = requestAnimationFrame(paintLoop);
  }

  function tick() {
    if (!playing) return;
    step++;
    if (step >= seq.length) {
      if (!st.loop) { step = seq.length - 1; stop(); return; }
      step = 0;
    }
    const q = seq[step];
    const dir = st.dir === 0 ? t("ASCENDING") : st.dir === 1 ? t("DESCENDING") : step < asc.length ? t("ASCENDING") : t("DESCENDING");
    paintLoop.show(q, asc.indexOf(q), dir);
    playMidi(q.midi);
    timer = setTimeout(tick, 60000 / (Math.max(BPM_MIN, st.bpm) * st.perBeat));
  }
  function start() {
    if (!seq.length) return;
    audio();
    playing = true;
    if (step >= seq.length - 1) step = -1;
    clearTimeout(timer);
    keepAwake.wanted = true; keepAwake(true);
    tick();
    paintLoop.refresh && paintLoop.refresh();
  }
  function stop() {
    playing = false;
    clearTimeout(timer);
    keepAwake.wanted = false; keepAwake(false);
    paintLoop.refresh && paintLoop.refresh();
  }
  return () => { stop(); cancelAnimationFrame(raf); };
}

// ════════════════════════ note quiz ════════════════════════

function quiz(root) {
  let score = 0, streak = 0, best = D.pref("q_best", 0), target = null, locked = false, raf = 0;
  const canvas = h("canvas.board", { "aria-label": t("Which note is lit?") });
  const stats = h("div.stats");
  const keys = h("div.quiz-keys");
  const prompt = h("div", { style: { textAlign: "center", fontWeight: 700, margin: "12px 0 8px" } }, t("Which note is this?"));
  root.append(h("p.small.muted", { style: { margin: "10px 2px" } }, t("A fret lights up: name the note. Keep your streak going.")), stats, h("div.scale-card", { style: { marginTop: "12px" } }, canvas), prompt, keys);
  const names = ["C", "C♯\nD♭", "D", "D♯\nE♭", "E", "F", "F♯\nG♭", "G", "G♯\nA♭", "A", "A♯\nB♭", "B"];
  const btns = names.map((n, p) => h("button" + (n.includes("\n") ? ".sharp" : ""), { style: { whiteSpace: "pre-line" }, onclick: () => answer(p, btns[p]) }, n));
  keys.replaceChildren(...btns);
  function drawStats() {
    stats.replaceChildren(h("div.stat", h("b", score), h("span", t("SCORE"))), h("div.stat", h("b", { style: { color: "var(--teal)" } }, streak), h("span", t("STREAK"))), h("div.stat", h("b", { style: { color: "var(--amber)" } }, best), h("span", t("BEST"))));
  }
  function next() {
    locked = false;
    btns.forEach((b) => b.classList.remove("right", "wrong"));
    const s = Math.floor(Math.random() * 6), f = Math.floor(Math.random() * 13);
    const midi = M.STANDARD_TUNING[s] + f;
    target = { string: s, fret: f, midi, pc: M.pitchClass(midi), label: "?" };
    paint();
  }
  function paint() {
    drawSideBoard(canvas, [target], { current: 0, pulse: (performance.now() % 1100) / 1100, height: 210, flats: false, span: [0, 12] });
    raf = requestAnimationFrame(paint);
  }
  function answer(p, btn) {
    if (locked) return;
    audio();
    locked = true;
    playMidi(target.midi);
    if (p === target.pc) { score++; streak++; if (streak > best) { best = streak; D.setPref("q_best", best); } btn.classList.add("right"); }
    else { streak = 0; btn.classList.add("wrong"); btns[target.pc].classList.add("right"); }
    drawStats();
    setTimeout(next, p === target.pc ? 650 : 1400);
  }
  drawStats();
  next();
  return () => cancelAnimationFrame(raf);
}

// ════════════════════════ chord finder ════════════════════════

function finder(root) {
  let r = D.pref("f_root", 0), ty = D.pref("f_type", 0);
  const box = h("div");
  root.append(box);
  draw();
  function draw() {
    const name = ROOT_ASCII[r] + M.CHORD_TYPES[ty];
    const tn = M.tones(name), sh = M.shape(name);
    box.replaceChildren(
      h("p.small.muted", { style: { margin: "10px 2px 0" } }, t("Look up any chord's shape before you need it in a song.")),
      chipRow(ROOT_SHOWN.map((n, i) => chip(n, i === r, () => { r = i; D.setPref("f_root", i); draw(); }))),
      chipRow(M.CHORD_TYPE_NAMES.map((n, i) => chip(i === 0 ? t("Major") : i === 1 ? t("Minor") : n, i === ty, () => { ty = i; D.setPref("f_type", i); draw(); }))),
      h("div.card", { style: { marginTop: "12px" } }, h("div.dia-card",
        h("div.name", M.pretty(name)), chordDiagram(name, { w: 180 }),
        sh && sh.simplified ? h("div.small.muted", t("Shown as") + " " + M.pretty(ROOT_ASCII[r] + sh.quality)) : null,
        tn ? h("div.notes-strip", { style: { marginTop: "8px" } }, tn.pcs.map((p, i) => h("span", { style: { color: noteColor(p, false), display: "inline-flex", flexDirection: "column", alignItems: "center" } }, noteLabel(p, M.useFlats(r, M.SCALES[0])), h("small", { style: { fontSize: "11px", color: "var(--dim)", fontFamily: "var(--body)" } }, tn.intervals[i])))) : null,
        h("button.pill.primary", { style: { marginTop: "12px" }, onclick: () => { audio(); strum(sh.frets.map((f, s) => (f < 0 ? null : M.STANDARD_TUNING[s] + f)).filter((x) => x != null)); } }, icon("play"), t("Hear it")))));
  }
}

// ════════════════════════ one-minute chord changes ════════════════════════

function changes(root) {
  let a = D.pref("c_a", "C"), b = D.pref("c_b", "G"), count = 0, left = 60, timer = 0, running = false;
  const COMMON = ["C", "D", "E", "G", "A", "Am", "Em", "Dm", "F", "Bm", "E7", "A7", "D7", "G7", "B7"];
  const box = h("div");
  root.append(box);
  draw();
  function draw() {
    const pairKey = "c_best_" + a + "_" + b;
    const best = D.pref(pairKey, 0);
    const ringEl = h("div");
    const tap = h("button.pill.primary.block", { style: { minHeight: "88px", fontSize: "22px", marginTop: "12px" }, onclick: () => {
      audio();
      if (!running) { running = true; count = 0; left = 60; tick(); }
      else count++;
      paintRing();
    } });
    function paintRing() {
      const f = left / 60, R = 76, C = 2 * Math.PI * R;
      ringEl.innerHTML = `<svg class="ring" viewBox="0 0 170 170" role="img" aria-label="${left} seconds left"><circle cx="85" cy="85" r="${R}" fill="none" stroke="#232838" stroke-width="12"/><circle cx="85" cy="85" r="${R}" fill="none" stroke="#EA86AD" stroke-width="12" stroke-linecap="round" stroke-dasharray="${C * f} ${C}" transform="rotate(-90 85 85)"/><text x="85" y="84" text-anchor="middle" font-family="Bricolage, sans-serif" font-weight="800" font-size="46" fill="#ECEDF3">${count}</text><text x="85" y="112" text-anchor="middle" font-family="Atkinson, sans-serif" font-weight="700" font-size="13" fill="#959BB0">${running ? left + " s" : t("CHANGES")}</text></svg>`;
      tap.textContent = running ? t("Tap on every change") : count ? t("Again") : t("Start · then tap on every change");
    }
    function tick() {
      clearTimeout(timer);
      if (!running) return;
      if (left <= 0) {
        running = false;
        if (count > best) { D.setPref(pairKey, count); toast(t("New best!") + " " + count); }
        draw();
        return;
      }
      timer = setTimeout(() => { left--; paintRing(); tick(); }, 1000);
    }
    box.replaceChildren(
      h("p.small.muted", { style: { margin: "10px 2px 0" } }, t("Pick two chords and switch between them against a one-minute timer.")),
      h("div.overline", { style: { marginTop: "10px" } }, t("First chord")), chipRow(COMMON.map((c) => chip(c, c === a, () => { a = c; D.setPref("c_a", c); stop(); draw(); }))),
      h("div.overline", { style: { marginTop: "6px" } }, t("Second chord")), chipRow(COMMON.map((c) => chip(c, c === b, () => { b = c; D.setPref("c_b", c); stop(); draw(); }))),
      h("div.row", { style: { justifyContent: "center", gap: "18px", marginTop: "12px" } },
        h("div.dia-card", h("div.name", { style: { fontSize: "24px" } }, a), chordDiagram(a, { w: 96 })),
        h("div.dia-card", h("div.name", { style: { fontSize: "24px" } }, b), chordDiagram(b, { w: 96 }))),
      h("div.card", { style: { marginTop: "12px" } }, ringEl, h("div.small.muted", { style: { textAlign: "center" } }, t("Best for this pair") + ": " + best)),
      tap);
    paintRing();
  }
  function stop() { running = false; clearTimeout(timer); }
  return stop;
}
