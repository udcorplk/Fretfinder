// Google Cloud: Vision (read text from photos and PDFs) and Speech-to-Text (words of a recorded song).
// The key is the person's own, typed in once and kept on this device only.
import * as D from "./data.js";
import { h, t, sheet, toast } from "./ui.js";

export const getKey = () => (D.pref("vision_key", "") || "").trim();

async function post(url, body) {
  const r = await fetch(url + "?key=" + encodeURIComponent(getKey()), { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body) });
  const j = await r.json().catch(() => ({}));
  if (!r.ok || j.error) {
    const msg = (j.error && j.error.message) || "Google Cloud answered " + r.status;
    const e = new Error(msg);
    e.status = r.status;
    throw e;
  }
  return j;
}

/** Plain-language reason for a Google error. */
export function explain(e) {
  const m = String(e && e.message || e);
  if (/referer|referrer|blocked/i.test(m)) return t("This key doesn't allow this website. In Google Cloud, add this site under the key's Website restrictions.");
  if (/billing/i.test(m)) return t("Google Cloud needs billing turned on for this project.");
  if (/has not been used|disabled|not enabled/i.test(m)) return t("Turn on the API in Google Cloud (Cloud Vision API for scanning, Cloud Speech-to-Text API for words).");
  if (/API key not valid|invalid/i.test(m)) return t("The key isn't right. Copy it again from Google Cloud.");
  if (/Failed to fetch|NetworkError|Load failed/i.test(m)) return t("No internet connection.");
  return m;
}

/** jpeg: base64 → words with boxes (Vision DOCUMENT_TEXT_DETECTION, Sinhala and English). */
export async function readImage(b64) {
  const j = await post("https://vision.googleapis.com/v1/images:annotate", { requests: [{
    image: { content: b64 }, features: [{ type: "DOCUMENT_TEXT_DETECTION" }], imageContext: { languageHints: ["si", "en"] } }] });
  const r0 = j.responses && j.responses[0];
  if (r0 && r0.error) throw new Error(r0.error.message);
  return (r0 && r0.fullTextAnnotation) || null;
}

/** PDF: base64 → one fullTextAnnotation per page (Vision reads 5 pages a request; the first request finds the page count). */
export async function readPdf(b64, onPage) {
  const out = [];
  let total = 5;
  for (let start = 1; start <= Math.min(total, 30); start += 5) {
    const req = { inputConfig: { content: b64, mimeType: "application/pdf" }, features: [{ type: "DOCUMENT_TEXT_DETECTION" }], imageContext: { languageHints: ["si", "en"] } };
    if (start > 1) req.pages = [0, 1, 2, 3, 4].map((k) => start + k).filter((p) => p <= total);
    const j = await post("https://vision.googleapis.com/v1/files:annotate", { requests: [req] });
    const r0 = (j.responses && j.responses[0]) || {};
    if (r0.error) throw new Error(r0.error.message);
    if (r0.totalPages) total = r0.totalPages;
    for (const p of r0.responses || []) { out.push(p.error ? null : p.fullTextAnnotation || null); onPage && onPage(out.length, Math.min(total, 30)); }
  }
  return out;
}

/** 16-bit mono PCM (Int16Array) piece → [{text, start, end}] in ms. */
export async function recognize(pcm, from, len, sr, language, offsetMs) {
  const bytes = new Uint8Array(pcm.buffer, pcm.byteOffset + from * 2, len * 2);
  let bin = "";
  for (let i = 0; i < bytes.length; i += 0x8000) bin += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
  const j = await post("https://speech.googleapis.com/v1/speech:recognize", {
    config: { encoding: "LINEAR16", sampleRateHertz: sr, languageCode: language, enableWordTimeOffsets: true, enableWordConfidence: true, enableAutomaticPunctuation: true, maxAlternatives: 1 },
    audio: { content: btoa(bin) } });
  const out = [];
  const ms = (s) => Math.round(parseFloat(String(s || "0").replace("s", "")) * 1000) || 0;
  for (const r of j.results || []) {
    const alt = r.alternatives && r.alternatives[0];
    for (const w of (alt && alt.words) || []) {
      const conf = w.confidence || 0;
      if (conf > 0 && conf < 0.45) continue;
      out.push({ text: w.word, start: offsetMs + ms(w.startTime), end: offsetMs + ms(w.endTime) });
    }
  }
  return out;
}

/** Asks for the key; calls done() once one is saved. */
export function keySheet(done) {
  sheet(t("Google Cloud key"), (b, close) => {
    const inp = h("input.input", { value: getKey(), placeholder: "AIza…", autocapitalize: "off", autocomplete: "off", spellcheck: "false", "aria-label": t("API key") });
    const site = location.origin + location.pathname.replace(/[^/]*$/, "") + "*";
    b.append(
      h("p.small.muted", t("Scanning and the words in Listen & write use Google Cloud, with your own key. It stays on this phone.")),
      h("ol.small.muted", { style: { paddingLeft: "18px", margin: "8px 0" } },
        h("li", t("In Google Cloud › APIs & Services › Credentials, create an API key.")),
        h("li", t("Application restrictions: Websites. Add:"), " ", h("code", { style: { color: "var(--amber)", wordBreak: "break-all" } }, site)),
        h("li", t("API restrictions: Cloud Vision API and Cloud Speech-to-Text API.")),
        h("li", t("Copy the key and paste it here."))),
      h("label.field", h("span", t("API key")), inp),
      h("div.row", { style: { marginTop: "14px" } },
        getKey() ? h("button.pill.danger.grow", { onclick: () => { D.setPref("vision_key", ""); close(); toast(t("Key removed")); } }, t("Remove")) : null,
        h("button.pill.primary.grow", { onclick: () => {
          const v = inp.value.trim();
          if (!/^AIza[0-9A-Za-z_\-]{20,}$/.test(v)) { toast(t("That doesn't look like a Google API key (it starts with AIza).")); return; }
          D.setPref("vision_key", v); close(); toast(t("Key saved")); done && done();
        } }, t("Save"))));
  });
}

/** Runs fn when there's a key, asking for one first if needed. */
export function withKey(fn) { if (getKey()) fn(); else keySheet(fn); }
