// Sound: plucked notes, metronome clicks, and the microphone pitch detector (YIN + steady tracker),
// ported from the Android app (TonePlayer, Metronome, Yin, PitchTracker).
import { frequency } from "./music.js";

let ctx = null;
/** iPhone only starts audio after a tap: call this from a tap handler. */
export function audio() {
  if (!ctx) ctx = new (window.AudioContext || window.webkitAudioContext)();
  if (ctx.state === "suspended") ctx.resume();
  return ctx;
}

// ── plucked string (Karplus-Strong), cached per note so fast playing never stutters ──

const cache = new Map();
function pluckBuffer(hz) {
  const ac = audio();
  const key = Math.round(hz * 100);
  if (cache.has(key)) return cache.get(key);
  const SR = ac.sampleRate, n = Math.floor(SR * 1.4);
  const period = Math.max(2, Math.round(SR / hz));
  const ring = new Float32Array(period);
  let seed = 7;
  for (let i = 0; i < period; i++) { seed = (seed * 16807) % 2147483647; ring[i] = (seed / 2147483647) * 2 - 1; }
  const buf = ac.createBuffer(1, n, SR), out = buf.getChannelData(0);
  let idx = 0;
  const decay = 0.996;
  for (let i = 0; i < n; i++) {
    const next = (idx + 1) % period, v = ring[idx];
    ring[idx] = decay * 0.5 * (ring[idx] + ring[next]);
    idx = next;
    const env = i > n - 2000 ? (n - i) / 2000 : 1;
    out[i] = v * env * 0.6;
  }
  cache.set(key, buf);
  return buf;
}

let lastVoice = null;
/** Plays a note. With let_ring false the previous note is damped, like lifting a finger. */
export function playHz(hz, { when = 0, letRing = false, gain = 1 } = {}) {
  const ac = audio();
  const src = ac.createBufferSource();
  src.buffer = pluckBuffer(hz);
  const g = ac.createGain();
  g.gain.value = gain;
  src.connect(g).connect(ac.destination);
  const t = when || ac.currentTime;
  if (lastVoice && !letRing) {
    try { lastVoice.g.gain.setTargetAtTime(0, t, 0.015); lastVoice.src.stop(t + 0.1); } catch { /* already stopped */ }
  }
  src.start(t);
  lastVoice = { src, g };
  return src;
}
export const playMidi = (midi, opts) => playHz(frequency(midi), opts);

/** A chord strummed low to high. */
export function strum(midis, gap = 0.035) {
  const ac = audio();
  midis.forEach((m, i) => playHz(frequency(m), { when: ac.currentTime + i * gap, letRing: true, gain: 0.7 }));
}

export function stopSound() {
  if (lastVoice) { try { lastVoice.src.stop(); } catch { /* fine */ } lastVoice = null; }
}

// ── metronome click ──

export function click(accent, when) {
  const ac = audio();
  const o = ac.createOscillator(), g = ac.createGain();
  o.frequency.value = accent ? 1760 : 1100;
  const t = when || ac.currentTime;
  g.gain.setValueAtTime(accent ? 0.9 : 0.6, t);
  g.gain.exponentialRampToValueAtTime(0.001, t + (accent ? 0.04 : 0.035));
  o.connect(g).connect(ac.destination);
  o.start(t);
  o.stop(t + 0.05);
}

/** Steady metronome scheduled on the audio clock (never drifts). */
export class Metronome {
  constructor(onBeat) { this.onBeat = onBeat; this.bpm = 90; this.beats = 4; this.timer = null; }
  start() {
    const ac = audio();
    this.next = ac.currentTime + 0.08;
    this.beat = 0;
    const tick = () => {
      while (this.next < ac.currentTime + 0.12) {
        click(this.beat % this.beats === 0, this.next);
        const b = this.beat % this.beats, delay = (this.next - ac.currentTime) * 1000;
        setTimeout(() => this.onBeat && this.onBeat(b), Math.max(0, delay));
        this.next += 60 / this.bpm;
        this.beat++;
      }
    };
    tick();
    this.timer = setInterval(tick, 25);
  }
  stop() { clearInterval(this.timer); this.timer = null; }
  get running() { return this.timer != null; }
}

// ── pitch detection ──

export class Yin {
  constructor(sampleRate, minHz = 60, maxHz = 1400, threshold = 0.15) {
    this.sr = sampleRate;
    this.maxTau = Math.ceil(sampleRate / minHz);
    this.minTau = Math.max(2, Math.floor(sampleRate / maxHz));
    this.diff = new Float32Array(this.maxTau + 2);
    this.raw = new Float32Array(this.maxTau + 2);
    this.threshold = threshold;
    this.confidence = 0;
  }
  /** About 90 ms of sound per reading, plus the longest period. */
  requiredWindow() { return this.maxTau + Math.max(this.maxTau, Math.floor((this.sr * 90) / 1000)) + 1; }
  detect(x, len = x.length) {
    const { maxTau, minTau, diff, raw } = this;
    const w = len - maxTau - 1;
    if (w <= 0) return -1;
    for (let tau = 0; tau <= maxTau; tau++) {
      let sum = 0, energy = 0;
      for (let i = 0; i < w; i++) { const a = x[i], b = x[i + tau], d = a - b; sum += d * d; energy += a * a + b * b; }
      diff[tau] = sum;
      raw[tau] = energy > 0 ? sum / energy : 1;
    }
    diff[0] = 1;
    let running = 0;
    for (let tau = 1; tau <= maxTau; tau++) { running += diff[tau]; diff[tau] = running === 0 ? 1 : (diff[tau] * tau) / running; }
    let tauEst = -1;
    for (let tau = minTau; tau < maxTau; tau++) {
      if (diff[tau] < this.threshold) {
        while (tau + 1 < maxTau && diff[tau + 1] < diff[tau]) tau++;
        tauEst = tau;
        break;
      }
    }
    if (tauEst === -1) { this.confidence = 0; return -1; }
    this.confidence = 1 - diff[tauEst];
    let better = tauEst;
    if (tauEst > 0 && tauEst < maxTau) {
      const s0 = raw[tauEst - 1], s1 = raw[tauEst], s2 = raw[tauEst + 1];
      const denom = 2 * (2 * s1 - s2 - s0);
      if (denom < 0) { const shift = (s2 - s0) / denom; if (Math.abs(shift) <= 1) better = tauEst + shift; }
    }
    return this.sr / better;
  }
}

/** Steady reading: confidence gate, octave folding, median of 5, adaptive smoothing, short hold. */
export class PitchTracker {
  constructor() { this.reset(); }
  reset() { this.recent = []; this.misses = 0; this.settled = 0; this.smooth = NaN; }
  feed(hz, confidence, target) {
    if (hz <= 0 || confidence < 0.72) {
      if (++this.misses >= 7) { this.reset(); return -1; }
      return isNaN(this.smooth) ? -1 : Math.pow(2, this.smooth);
    }
    this.misses = 0;
    let l = Math.log2(hz);
    if (target > 0) {
      const lt = Math.log2(target);
      for (const k of [-2, -1, 1, 2]) if (Math.abs(l - k - lt) < 40 / 1200) { l -= k; break; }
    }
    this.recent.push(l);
    if (this.recent.length > 5) this.recent.shift();
    const w = this.recent.slice().sort((a, b) => a - b);
    const med = w[Math.floor(w.length / 2)];
    if (isNaN(this.smooth) || Math.abs(med - this.smooth) * 1200 > 35) { this.smooth = med; this.settled = 0; }
    else {
      const dc = Math.abs(med - this.smooth) * 1200;
      let alpha = dc < 2 ? 0.12 : dc < 8 ? 0.22 : 0.4;
      alpha = Math.max(alpha, 1 / (++this.settled + 1));
      this.smooth += alpha * (med - this.smooth);
    }
    return Math.pow(2, this.smooth);
  }
}

/** Listens to the microphone and calls onPitch(hz or -1, confidence) about 20 times a second. */
export class Listener {
  constructor(onPitch) { this.onPitch = onPitch; this.stream = null; }
  async start() {
    const ac = audio();
    this.stream = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: false, noiseSuppression: false, autoGainControl: false } });
    const srcNode = ac.createMediaStreamSource(this.stream);
    this.yin = new Yin(ac.sampleRate);
    const need = this.yin.requiredWindow();
    let size = 2048;
    while (size < need) size *= 2;
    this.analyser = ac.createAnalyser();
    this.analyser.fftSize = Math.min(32768, size);
    srcNode.connect(this.analyser);
    this.buf = new Float32Array(this.analyser.fftSize);
    this.need = need;
    this.timer = setInterval(() => {
      this.analyser.getFloatTimeDomainData(this.buf);
      const x = this.buf.subarray(this.buf.length - this.need);
      let peak = 0;
      for (let i = 0; i < x.length; i += 4) peak = Math.max(peak, Math.abs(x[i]));
      if (peak < 0.004) { this.onPitch(-1, 0); return; }   // silence
      const hz = this.yin.detect(x, x.length);
      this.onPitch(hz, this.yin.confidence);
    }, 50);
  }
  stop() {
    clearInterval(this.timer);
    if (this.stream) this.stream.getTracks().forEach((t) => t.stop());
    this.stream = null;
  }
}

// ── keep the screen on while playing ──

let lock = null;
export async function keepAwake(on) {
  try {
    if (on && "wakeLock" in navigator && !lock) { lock = await navigator.wakeLock.request("screen"); lock.addEventListener("release", () => { lock = null; }); }
    if (!on && lock) { await lock.release(); lock = null; }
  } catch { /* not allowed right now */ }
}
document.addEventListener("visibilitychange", () => { if (document.visibilityState === "visible" && lock === null && keepAwake.wanted) keepAwake(true); });
