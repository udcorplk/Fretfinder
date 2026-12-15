// Listen & write: record a song (or open an audio file), find the music, key and chords on the phone,
// then (optionally) the words with Google Speech-to-Text, and open the sheet in the editor.
import * as D from "./data.js";
import { analyze as analyzeHere, changes, chordChart, sheet as buildSheet } from "./listen-core.js";
import { h, t, icon, seg, toast, pickFile, sheet } from "./ui.js";
import { audio, keepAwake } from "./audio.js";
import { getKey, withKey, recognize, explain, keySheet } from "./cloud.js";
import { openEditor } from "./songs.js";
import { setNav } from "./app.js";

const SR = 16000, MAX_SEC = 600;
const LANGS = ["si-LK", "en-US", ""];

let teardown = null;
export function leaveListen() { if (teardown) { teardown(); teardown = null; } }

export function renderListen(app) {
  setNav("home");
  let lang = D.pref("listen_lang", 0);
  let rec = null;
  const timeEl = h("div.big-note", { style: { fontSize: "56px", textAlign: "center", color: "var(--text)", textShadow: "none" } }, "0:00");
  const meter = h("div.progress", { style: { height: "10px", background: "#22293F" } }, h("div", { style: { width: "0%", background: "var(--teal)", transition: "width 0.08s" } }));
  const status = h("div.small.muted", { style: { textAlign: "center", marginTop: "8px", minHeight: "20px" } }, t("Play the song near your phone, from another phone, a speaker or a guitar."));
  const recBtn = h("button.pill.primary.block", { style: { minHeight: "64px", fontSize: "18px", marginTop: "16px" }, onclick: toggle });
  const fileBtn = h("button.pill.block", { style: { marginTop: "10px" }, onclick: openFile }, icon("file"), t("Open an audio file"));
  app.append(
    h("div.top", h("button.icon-btn", { "aria-label": t("Back"), onclick: () => history.back() }, icon("back")), h("h1", t("Listen & write"))),
    h("p.small.muted", t("FretFinder hears the chords and the key on your phone. Talking and noise before and after the song are left out.")),
    h("div.overline", { style: { margin: "12px 0 6px" } }, t("Words")),
    seg(["සිංහල", "English", t("Chords only")], lang, (i) => { lang = i; D.setPref("listen_lang", i); }),
    h("div.card", { style: { marginTop: "14px" } }, timeEl, meter, status),
    recBtn, fileBtn,
    h("p.small.muted", { style: { marginTop: "12px" } }, t("Words need internet and your Google Cloud key. Chords work offline. Up to 10 minutes.")));
  paintBtn();

  function paintBtn() {
    recBtn.replaceChildren(icon(rec ? "pause" : "mic"), rec ? t("Stop and write the song") : t("Start listening"));
    recBtn.className = "pill block " + (rec ? "teal" : "primary");
    fileBtn.disabled = !!rec;
  }

  async function toggle() {
    if (rec) { const pcm = await rec.stop(); rec = null; paintBtn(); process(pcm); return; }
    try {
      rec = new Recorder((sec, level) => {
        timeEl.textContent = Math.floor(sec / 60) + ":" + String(Math.floor(sec % 60)).padStart(2, "0");
        meter.firstChild.style.width = Math.min(100, level * 300) + "%";
        if (sec >= MAX_SEC) toggle();
      });
      await rec.start();
      status.textContent = t("Listening… press Stop when the song ends.");
      keepAwake.wanted = true; keepAwake(true);
      paintBtn();
    } catch (e) {
      rec = null;
      toast(t("Allow the microphone to use Listen & write (Settings › Safari › Microphone)."), 4200);
    }
  }

  async function openFile() {
    const f = await pickFile("audio/*,video/*,.m4a,.mp3,.wav,.aac");
    if (!f) return;
    status.textContent = t("Opening the file…");
    try {
      const ac = audio();
      const buf = await ac.decodeAudioData(await f.arrayBuffer());
      if (buf.duration > MAX_SEC + 30) toast(t("Only the first 10 minutes are used."));
      process(await to16k(buf, Math.min(buf.duration, MAX_SEC)));
    } catch {
      status.textContent = "";
      toast(t("This file can't be opened. Try an MP3, M4A or WAV."));
    }
  }

  function process(pcm) {
    keepAwake.wanted = false; keepAwake(false);
    if (pcm.length < SR * 6) { status.textContent = t("That was too short. Record at least a verse."); return; }
    const prog = progressSheet(t("Finding the chords…"));
    runAnalysis(pcm, (f) => prog.set(f)).then((r) => {
      prog.close();
      if (!r.music.length) {
        sheet(t("No music heard"), (b, close) => b.append(h("p.muted", t("FretFinder couldn't find a song in that recording. Play it a little louder or closer, and keep talking away from the phone.")), h("button.pill.primary.block", { onclick: close }, t("OK"))));
        status.textContent = "";
        return;
      }
      const ch = changes(r.frames, 600);
      const finish = (body) => {
        if (r.key) { const k = r.key.split(" "); body = "Key: " + k[0] + (k[1] === "minor" ? "m" : "") + "\n\n" + body; }
        status.textContent = "";
        openEditor(t("New song") + " · " + new Date().toLocaleString(undefined, { day: "numeric", month: "short", hour: "2-digit", minute: "2-digit" }), "", body);
      };
      if (!LANGS[lang]) { finish(chordChart(ch)); return; }
      const words = () => writeWords(pcm, r.music, LANGS[lang]).then((ws) => {
        if (!ws.length) toast(t("No words were recognised, so this is a chord chart."), 3500);
        finish(buildSheet(ch, ws));
      }).catch((e) => {
        sheet(t("Couldn't write the words"), (b, close) => b.append(h("p.muted", explain(e)),
          h("div.row", h("button.pill.grow", { onclick: () => { close(); keySheet(); } }, t("Check key")),
            h("button.pill.primary.grow", { onclick: () => { close(); finish(chordChart(ch)); } }, t("Chords only")))));
      });
      if (getKey()) words(); else {
        sheet(t("Words need a Google Cloud key"), (b, close) => b.append(h("p.muted", t("The chords are ready. To write the words too, add your Google Cloud key.")),
          h("div.row", h("button.pill.grow", { onclick: () => { close(); finish(chordChart(ch)); } }, t("Chords only")),
            h("button.pill.primary.grow", { onclick: () => { close(); withKey(words); } }, t("Add key")))));
      }
    });
  }

  teardown = () => { if (rec) rec.stop(); keepAwake.wanted = false; keepAwake(false); };
}

/** Only the parts with music go to Google, in 30-second pieces. */
async function writeWords(pcm, music, language) {
  const pieces = [];
  for (const [a0, b0] of music) {
    const a = Math.min(pcm.length, Math.floor((a0 * SR) / 1000)), b = Math.min(pcm.length, Math.floor((b0 * SR) / 1000));
    for (let from = a; from < b; from += SR * 30) { const len = Math.min(SR * 30, b - from); if (len >= SR) pieces.push([from, len]); }
  }
  const prog = progressSheet(t("Writing the words…"));
  const words = [];
  try {
    for (let i = 0; i < pieces.length; i++) {
      prog.set(i / pieces.length, (i + 1) + " / " + pieces.length);
      words.push(...await recognize(pcm, pieces[i][0], pieces[i][1], SR, language, Math.floor((pieces[i][0] * 1000) / SR)));
    }
  } finally { prog.close(); }
  return words;
}

function runAnalysis(pcm, onProgress) {
  return new Promise((resolve) => {
    let w;
    try { w = new Worker(new URL("./analyze-worker.js", import.meta.url), { type: "module" }); } catch { w = null; }
    if (!w) { setTimeout(() => resolve(analyzeHere(pcm, pcm.length, SR, onProgress)), 30); return; }
    let done = false;
    w.onmessage = (e) => { if (e.data.progress != null) onProgress(e.data.progress); if (e.data.result) { done = true; w.terminate(); resolve(e.data.result); } };
    w.onerror = () => { if (done) return; w.terminate(); resolve(analyzeHere(pcm, pcm.length, SR, onProgress)); };
    w.postMessage({ pcm, sr: SR });
  });
}

function progressSheet(title) {
  const bar = h("div.progress", { style: { height: "8px" } }, h("div", { style: { width: "2%" } }));
  const note = h("div.small.muted", { style: { marginTop: "8px" } });
  const s = sheet(title, (b) => b.append(bar, note));
  return { set: (f, txt) => { bar.firstChild.style.width = Math.max(2, Math.round(f * 100)) + "%"; if (txt) note.textContent = txt; }, close: s.close };
}

/** Resamples decoded audio to 16 kHz mono 16-bit. */
async function to16k(buf, seconds) {
  const len = Math.floor(seconds * SR);
  const off = new OfflineAudioContext(1, len, SR);
  const src = off.createBufferSource();
  src.buffer = buf;
  src.connect(off.destination);
  src.start();
  const out = (await off.startRendering()).getChannelData(0);
  const pcm = new Int16Array(out.length);
  for (let i = 0; i < out.length; i++) pcm[i] = Math.max(-1, Math.min(1, out[i])) * 32767;
  return pcm;
}

/**
 * Microphone recorder: raw sound (no echo cancelling or noise removal, which would hide the music),
 * brought down to 16 kHz as it records, so ten minutes take about 19 MB.
 */
class Recorder {
  constructor(onTick) { this.onTick = onTick; this.chunks = []; this.samples = 0; this.inCount = 0; }
  async start() {
    const ac = audio();
    this.stream = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: false, noiseSuppression: false, autoGainControl: false } });
    this.src = ac.createMediaStreamSource(this.stream);
    this.node = ac.createScriptProcessor(4096, 1, 1);
    const step = ac.sampleRate / SR;
    let acc = 0, n = 0, next = step;
    this.node.onaudioprocess = (e) => {
      const x = e.inputBuffer.getChannelData(0);
      const out = new Int16Array(Math.ceil(x.length / step) + 2);
      let o = 0, s2 = 0;
      for (let i = 0; i < x.length; i++) {
        acc += x[i]; n++; this.inCount++;
        if (this.inCount >= next) {           // average of the input samples in this output step (a simple low-pass)
          const v = acc / n;
          out[o++] = Math.max(-1, Math.min(1, v)) * 32767;
          s2 += v * v;
          acc = 0; n = 0; next += step;
        }
      }
      this.chunks.push(out.subarray(0, o));
      this.samples += o;
      this.onTick(this.samples / SR, Math.sqrt(s2 / Math.max(1, o)));
    };
    const mute = ac.createGain();
    mute.gain.value = 0;
    this.src.connect(this.node);
    this.node.connect(mute).connect(ac.destination);
  }
  async stop() {
    try { this.node.disconnect(); this.src.disconnect(); } catch { /* fine */ }
    if (this.stream) this.stream.getTracks().forEach((tr) => tr.stop());
    const all = new Int16Array(this.samples);
    let o = 0;
    for (const c of this.chunks) { all.set(c, o); o += c.length; }
    this.chunks = [];
    return all;
  }
}
