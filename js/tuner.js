// Tuner: strobe or tape meter (tap the meter to switch), string buttons, tunings and reference pitch.
import * as D from "./data.js";
import { SHARPS, pretty } from "./music.js";
import { h, t, icon, sheet, action, toast } from "./ui.js";
import { Listener, PitchTracker, playHz, audio, keepAwake } from "./audio.js";
import { setNav } from "./app.js";

const NAMES = ["Standard", "Drop D", "Half step down", "Full step down", "DADGAD", "Open G", "Open D"];
const TUNINGS = [[40, 45, 50, 55, 59, 64], [38, 45, 50, 55, 59, 64], [39, 44, 49, 54, 58, 63], [38, 43, 48, 53, 57, 62], [38, 45, 50, 55, 57, 62], [38, 43, 50, 55, 59, 62], [38, 45, 50, 54, 57, 62]];
const IN_TUNE = 3;

let teardown = null;
export function leaveTuner() { if (teardown) { teardown(); teardown = null; } }

export function renderTuner(app) {
  setNav("tuner");
  let tuning = Math.min(TUNINGS.length - 1, D.pref("tuning", 0));
  let ref = D.pref("ref_a", 440);
  let tape = D.pref("tuner_tape", false);
  let locked = -1, current = -1, cents = 0, hz = -1, noteName = "", lastGood = 0;
  const done = new Set();
  const tracker = new PitchTracker();
  let listener = null, raf = 0, phase = 0, lastTs = 0, inTuneSince = 0;

  const freq = (m) => ref * Math.pow(2, (m - 69) / 12);
  const canvas = h("canvas.tuner-canvas", { "aria-label": t("Tuner meter. Tap to switch between strobe and tape."), role: "img" });
  canvas.addEventListener("click", () => { tape = !tape; D.setPref("tuner_tape", tape); });
  const tuningChip = h("button.chip", { onclick: tuningSheet });
  const strings = h("div.strings");
  const refLab = h("span", { style: { fontWeight: 700, minWidth: "86px", textAlign: "center" } });
  const startBtn = h("button.pill.teal.block", { style: { marginTop: "26px" }, onclick: startListening }, icon("mic"), t("Start the tuner"));
  const hint = h("p.small.muted", { style: { textAlign: "center", margin: "6px 0 0" } }, t("Tap the meter to switch between strobe and tape. Tap a string to hear it and tune just that one."));

  app.append(
    h("div.top", h("h1", t("Tuner")), tuningChip),
    h("div.tuner-stage", canvas, strings),
    startBtn,
    h("div.card.row", { style: { marginTop: "26px", justifyContent: "space-between" } },
      h("span.small.muted", t("Reference pitch")),
      h("span.row", h("button.icon-btn", { "aria-label": t("Lower"), onclick: () => setRef(ref - 1) }, "−"), refLab, h("button.icon-btn", { "aria-label": t("Higher"), onclick: () => setRef(ref + 1) }, "+"))),
    hint);

  function setRef(v) { ref = Math.max(415, Math.min(466, v)); D.setPref("ref_a", ref); refLab.textContent = "A = " + ref + " Hz"; }
  setRef(ref);

  function drawStrings() {
    tuningChip.textContent = t(NAMES[tuning]) + " ▾";
    strings.replaceChildren(...TUNINGS[tuning].map((m, s) => {
      const cls = s === locked ? ".lock" : s === current ? ".now" : done.has(s) ? ".done" : "";
      return h("button" + cls, { "aria-label": t("String") + " " + (6 - s) + " " + SHARPS[m % 12], onclick: () => {
        audio();
        locked = locked === s ? -1 : s;
        playHz(freq(m));
        tracker.reset();
        drawStrings();
      } }, pretty(SHARPS[m % 12]), h("small", 6 - s));
    }));
  }
  drawStrings();

  function tuningSheet() {
    sheet(t("Tuning"), (b, close) => NAMES.forEach((n, i) => b.append(action(i === tuning ? "check" : "tuner", t(n), () => {
      tuning = i; D.setPref("tuning", i); locked = -1; current = -1; done.clear(); close(); drawStrings();
    }, TUNINGS[i].map((m) => SHARPS[m % 12]).join(" ")))));
  }

  async function startListening() {
    try {
      audio();
      listener = new Listener(onPitch);
      await listener.start();
      startBtn.style.display = "none";
      keepAwake.wanted = true; keepAwake(true);
    } catch (e) {
      toast(t("Allow the microphone to use the tuner (Settings › Safari › Microphone)."), 4200);
    }
  }

  function nearestString(f) {
    let best = 0, bd = Infinity;
    TUNINGS[tuning].forEach((m, s) => { const d = Math.abs(1200 * Math.log2(f / freq(m))); if (d < bd) { bd = d; best = s; } });
    return best;
  }

  function onPitch(raw, conf) {
    const target = locked >= 0 ? freq(TUNINGS[tuning][locked]) : current >= 0 ? freq(TUNINGS[tuning][current]) : -1;
    const f = tracker.feed(raw, conf, target);
    if (f <= 0) { hz = -1; return; }
    hz = f;
    const s = locked >= 0 ? locked : nearestString(f);
    if (s !== current) { current = s; drawStrings(); }
    cents = 1200 * Math.log2(f / freq(TUNINGS[tuning][s]));
    const midi = Math.round(69 + 12 * Math.log2(f / ref));
    noteName = pretty(SHARPS[((midi % 12) + 12) % 12]);
    lastGood = performance.now();
    if (Math.abs(cents) <= IN_TUNE) {
      if (!inTuneSince) inTuneSince = performance.now();
      if (performance.now() - inTuneSince > 900 && !done.has(s)) { done.add(s); drawStrings(); }
    } else inTuneSince = 0;
  }

  // ── drawing ──
  function frame(ts) {
    const dpr = Math.min(3, devicePixelRatio || 1);
    const W = canvas.clientWidth, H = canvas.clientHeight;
    if (canvas.width !== Math.round(W * dpr)) { canvas.width = Math.round(W * dpr); canvas.height = Math.round(H * dpr); }
    const g = canvas.getContext("2d");
    g.setTransform(dpr, 0, 0, dpr, 0, 0);
    g.clearRect(0, 0, W, H);
    const dt = lastTs ? Math.min(0.05, (ts - lastTs) / 1000) : 0;
    lastTs = ts;
    const live = hz > 0 && performance.now() - lastGood < 600;
    const c = live ? Math.max(-50, Math.min(50, cents)) : 0;
    const ok = live && Math.abs(cents) <= IN_TUNE;
    if (tape) drawTape(g, W, H, live, c, ok); else drawStrobe(g, W, H, live, c, ok, dt);
    raf = requestAnimationFrame(frame);
  }

  function drawStrobe(g, W, H, live, c, ok, dt) {
    const cx = W / 2, cy = W / 2, R = W * 0.44;
    phase += (live ? c : 0) * dt * 0.06;
    g.fillStyle = "#10162A";
    g.beginPath(); g.arc(cx, cy, R + 8, 0, Math.PI * 2); g.fill();
    if (ok) { g.fillStyle = "rgba(76,196,178,0.12)"; g.beginPath(); g.arc(cx, cy, R + 8, 0, Math.PI * 2); g.fill(); }
    const ring = (r, w, n, rot, color, alpha) => {
      g.strokeStyle = color; g.globalAlpha = alpha; g.lineWidth = w;
      for (let i = 0; i < n; i++) {
        const a0 = rot + (i / n) * Math.PI * 2, a1 = a0 + (Math.PI * 2 / n) * 0.55;
        g.beginPath(); g.arc(cx, cy, r, a0, a1); g.stroke();
      }
      g.globalAlpha = 1;
    };
    const col = !live ? "#3A4260" : ok ? "#4CC4B2" : Math.abs(c) < 15 ? "#E8A84C" : "#EA86AD";
    ring(R - 10, 16, 36, phase, col, 1);
    ring(R - 36, 10, 28, -phase * 1.6, col, 0.5);
    g.fillStyle = "#0E1B3D";
    g.beginPath(); g.arc(cx, cy, R - 52, 0, Math.PI * 2); g.fill();
    g.textAlign = "center";
    g.fillStyle = live ? col : "#5A6380";
    g.font = `800 ${Math.round(W * 0.2)}px Bricolage, sans-serif`;
    g.fillText(live ? noteName : "–", cx, cy + W * 0.06);
    g.font = `700 ${Math.round(W * 0.05)}px Atkinson, sans-serif`;
    g.fillStyle = live ? "#ECEDF3" : "#6F7690";
    g.fillText(live ? (c > 0 ? "+" : "") + c.toFixed(1) + " ¢" : t("Play a string"), cx, cy + W * 0.16);
    statusLine(g, W, H, live, c, ok);
  }

  function drawTape(g, W, H, live, c, ok) {
    const cx = W / 2, top = W * 0.18, h0 = W * 0.42;
    g.fillStyle = "#10162A";
    roundRect(g, 8, top - 18, W - 16, h0 + 36, 20); g.fill();
    const pxPerCent = (W - 40) / 60;
    // green window ±5
    g.fillStyle = ok ? "rgba(76,196,178,0.28)" : "rgba(76,196,178,0.12)";
    g.fillRect(cx - (c + 5) * pxPerCent, top, 10 * pxPerCent, h0);   // the ±5 cent window around the ruler's 0
    g.save(); g.beginPath(); g.rect(14, top - 10, W - 28, h0 + 20); g.clip();
    for (let k = -80; k <= 80; k++) {
      const x = cx + (k - c) * pxPerCent;
      if (x < 0 || x > W) continue;
      const major = k % 5 === 0;
      g.strokeStyle = major ? "#A1A7BB" : "#4A5270"; g.lineWidth = major ? 2 : 1;
      g.beginPath(); g.moveTo(x, top + h0 * (major ? 0.25 : 0.5)); g.lineTo(x, top + h0); g.stroke();
      if (k % 10 === 0) { g.fillStyle = "#959BB0"; g.font = "700 11px Atkinson, sans-serif"; g.textAlign = "center"; g.fillText((k > 0 ? "+" : "") + k, x, top + h0 * 0.18); }
    }
    g.restore();
    g.strokeStyle = live ? (ok ? "#4CC4B2" : "#E8A84C") : "#5A6380"; g.lineWidth = 3;
    g.beginPath(); g.moveTo(cx, top - 12); g.lineTo(cx, top + h0 + 12); g.stroke();
    g.textAlign = "center";
    g.font = `800 ${Math.round(W * 0.17)}px Bricolage, sans-serif`;
    g.fillStyle = live ? (ok ? "#4CC4B2" : "#ECEDF3") : "#5A6380";
    g.fillText(live ? noteName : "–", cx, top + h0 + W * 0.22);
    g.font = `700 ${Math.round(W * 0.05)}px Atkinson, sans-serif`;
    g.fillStyle = "#C9CEDA";
    g.fillText(live ? (c > 0 ? "+" : "") + c.toFixed(1) + " ¢" : t("Play a string"), cx, top + h0 + W * 0.3);
    // LED row
    for (let i = -5; i <= 5; i++) {
      const on = live && Math.round(c / 5) === i;
      g.fillStyle = on ? (i === 0 ? "#4CC4B2" : Math.abs(i) <= 2 ? "#E8A84C" : "#EA86AD") : "#232A40";
      g.beginPath(); g.arc(cx + i * W * 0.07, top - W * 0.08, W * 0.018, 0, Math.PI * 2); g.fill();
    }
    statusLine(g, W, H, live, c, ok);
  }

  function statusLine(g, W, H, live, c, ok) {
    const txt = !live ? (locked >= 0 ? t("Tuning string") + " " + (6 - locked) : t("Listening…")) : ok ? "✓ " + t("In tune") : c < 0 ? t("Too low: tighten") + " ↑" : t("Too high: loosen") + " ↓";
    g.font = `700 ${Math.round(W * 0.045)}px Atkinson, sans-serif`;
    g.fillStyle = ok ? "#4CC4B2" : live ? "#E9B96A" : "#6F7690";
    g.textAlign = "center";
    g.fillText(listener ? txt : t("Tap Start to listen"), W / 2, H - 10);
    g.font = `700 ${Math.round(W * 0.03)}px Atkinson, sans-serif`;
    g.fillStyle = "#6F7690";
    g.fillText(tape ? t("TAPE") + " · " + t("tap for strobe") : t("STROBE") + " · " + t("tap for tape"), W / 2, 14);
  }

  raf = requestAnimationFrame(frame);
  teardown = () => { cancelAnimationFrame(raf); if (listener) listener.stop(); keepAwake.wanted = false; keepAwake(false); };
}

function roundRect(g, x, y, w, h, r) {
  g.beginPath(); g.moveTo(x + r, y); g.arcTo(x + w, y, x + w, y + h, r); g.arcTo(x + w, y + h, x, y + h, r); g.arcTo(x, y + h, x, y, r); g.arcTo(x, y, x + w, y, r); g.closePath();
}
