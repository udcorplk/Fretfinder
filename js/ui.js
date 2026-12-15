// Small UI kit: element builder, icons, bottom sheets, toasts, translations, chord diagrams.
import SI from "./lang-si.js";
import { pref } from "./data.js";
import { shape, pretty } from "./music.js";

export const t = (s) => (pref("lang", "en") === "si" && SI[s]) || s;

// Optional parts are written as `cond ? el : null`: skip those instead of printing "null"
for (const m of ["append", "replaceChildren"]) {
  const orig = Element.prototype[m];
  Element.prototype[m] = function (...a) { return orig.apply(this, a.filter((x) => x != null && x !== false)); };
}

/** h("div.card", {onclick}, child, ...) */
export function h(tag, props, ...kids) {
  const [name, ...cls] = tag.split(".");
  const el = document.createElement(name || "div");
  if (cls.length) el.className = cls.join(" ");
  if (props != null && (typeof props !== "object" || props instanceof Node || Array.isArray(props))) { kids.unshift(props); props = null; }
  for (const [k, v] of Object.entries(props || {})) {
    if (v == null || v === false) continue;
    if (k.startsWith("on")) el.addEventListener(k.slice(2), v);
    else if (k === "style" && typeof v === "object") Object.assign(el.style, v);
    else if (k === "html") el.innerHTML = v;
    else if (k === "class") el.className += " " + v;
    else el.setAttribute(k, v === true ? "" : v);
  }
  for (const kid of kids.flat(Infinity)) if (kid != null && kid !== false) el.append(kid instanceof Node ? kid : document.createTextNode(String(kid)));
  return el;
}

const P = {
  search: '<circle cx="10.5" cy="10.5" r="6.5"/><path d="M15.5 15.5 21 21"/>',
  gear: '<circle cx="12" cy="12" r="3.2"/><path d="M12 2.5v3M12 18.5v3M2.5 12h3M18.5 12h3M5.3 5.3l2.1 2.1M16.6 16.6l2.1 2.1M5.3 18.7l2.1-2.1M16.6 7.4l2.1-2.1"/>',
  back: '<path d="M15 5 8 12l7 7"/>',
  more: '<circle cx="5" cy="12" r="1.3"/><circle cx="12" cy="12" r="1.3"/><circle cx="19" cy="12" r="1.3"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  home: '<path d="M4 11 12 4l8 7v8.5a1 1 0 0 1-1 1h-4.5v-6h-5v6H5a1 1 0 0 1-1-1z"/>',
  songs: '<path d="M9 18V6l11-2v12"/><circle cx="6.5" cy="18" r="2.5"/><circle cx="17.5" cy="16" r="2.5"/>',
  list: '<path d="M8 6h12M8 12h12M8 18h12"/><circle cx="4" cy="6" r="1"/><circle cx="4" cy="12" r="1"/><circle cx="4" cy="18" r="1"/>',
  tuner: '<path d="M4.5 16a8 8 0 1 1 15 0"/><path d="M12 16 15.5 9"/><circle cx="12" cy="16" r="1.4"/>',
  grid: '<rect x="3.5" y="3.5" width="17" height="17" rx="2.5"/><path d="M3.5 9.2h17M3.5 14.8h17M9.2 3.5v17M14.8 3.5v17"/>',
  target: '<circle cx="12" cy="12" r="8.5"/><circle cx="12" cy="12" r="4.5"/><circle cx="12" cy="12" r="1"/>',
  edit: '<path d="M4 20h4L19 9l-4-4L4 16z"/><path d="M13.5 6.5l4 4"/>',
  share: '<circle cx="6" cy="12" r="2.6"/><circle cx="18" cy="5.5" r="2.6"/><circle cx="18" cy="18.5" r="2.6"/><path d="M8.3 10.8l7.4-4M8.3 13.2l7.4 4"/>',
  trash: '<path d="M4 7h16M9 7V4.5h6V7M6.5 7l1 13h9l1-13"/>',
  file: '<path d="M14 3H7a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8z"/><path d="M14 3v5h5"/>',
  paste: '<rect x="5" y="4" width="14" height="17" rx="2"/><path d="M9 4V2.5h6V4M9 10h6M9 14h6M9 18h3"/>',
  download: '<path d="M12 4v11M7 10.5l5 5 5-5M5 20h14"/>',
  upload: '<path d="M12 20V9M7 13.5l5-5 5 5M5 4h14"/>',
  play: '<path d="M7 4.5v15l12.5-7.5z" stroke="none"/>',
  pause: '<rect x="6" y="4" width="4.2" height="16" rx="1" stroke="none"/><rect x="13.8" y="4" width="4.2" height="16" rx="1" stroke="none"/>',
  mic: '<rect x="9" y="3" width="6" height="11" rx="3"/><path d="M5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21"/>',
  lang: '<path d="M4 5h9M8.5 3v2M6 5c.5 4 3 7 6.5 8.5M11 5c-.5 4-3 7-6.5 8.5"/><path d="M13 21l4.5-10L22 21M14.5 17.5h6"/>',
  up: '<path d="M6 15l6-6 6 6"/>', down: '<path d="M6 9l6 6 6-6"/>',
  stage: '<rect x="3" y="5" width="18" height="12" rx="2"/><path d="M8 21h8M12 17v4"/>',
  check: '<path d="M5 12.5l4.5 4.5L19 7.5"/>',
  info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v6M12 7.5v.5"/>',
  qr: '<rect x="4" y="4" width="6" height="6"/><rect x="14" y="4" width="6" height="6"/><rect x="4" y="14" width="6" height="6"/><path d="M14 14h2v2h-2zM18 18h2v2h-2zM14 18h2M18 14h2"/>',
  camera: '<path d="M4 8h3l2-3h6l2 3h3v11H4z"/><circle cx="12" cy="13" r="3.5"/>',
  wave: '<path d="M3 12h2M7 8v8M11 5v14M15 9v6M19 7v10M21 12h0"/>',
};
export function icon(name) {
  const s = document.createElementNS("http://www.w3.org/2000/svg", "svg");
  s.setAttribute("viewBox", "0 0 24 24");
  s.setAttribute("aria-hidden", "true");
  s.setAttribute("class", "i");
  s.innerHTML = P[name] || "";
  return s;
}
export const iconBtn = (name, label, onclick) => h("button.icon-btn", { "aria-label": label, title: label, onclick }, icon(name));

export function toast(msg, ms = 2200) {
  const el = document.getElementById("toast");
  el.textContent = msg;
  el.classList.add("show");
  clearTimeout(toast.timer);
  toast.timer = setTimeout(() => el.classList.remove("show"), ms);
}

/** Bottom sheet. Returns {close, body}. */
export function sheet(title, build, { onClose } = {}) {
  const root = document.getElementById("sheet-root");
  const body = h("div.sheet", { role: "dialog", "aria-modal": "true", "aria-label": title || "Options" }, h("div.grab"), title ? h("h2", title) : null);
  const scrim = h("div.scrim", { onclick: (e) => { if (e.target === scrim) close(); } }, body);
  let closed = false;
  function close() { if (closed) return; closed = true; scrim.remove(); onClose && onClose(); }
  const esc = (e) => { if (e.key === "Escape") { close(); document.removeEventListener("keydown", esc); } };
  document.addEventListener("keydown", esc);
  root.append(scrim);
  build(body, close);
  return { close, body };
}

export function action(iconName, label, onclick, note) {
  return h("button.act", { onclick }, icon(iconName), h("span", label), note != null ? (note instanceof Node ? note : h("span.note", note)) : null);
}
export const switchEl = (on) => h("span.switch" + (on ? ".on" : ""), { role: "switch", "aria-checked": on ? "true" : "false" });

export function confirmSheet(title, message, okLabel, ok, danger) {
  sheet(title, (b, close) => {
    b.append(h("p.muted", message), h("div.row", { style: { marginTop: "14px" } },
      h("button.pill.grow", { onclick: close }, t("Cancel")),
      h("button.pill.grow" + (danger ? ".danger" : ".primary"), { onclick: () => { close(); ok(); } }, okLabel)));
  });
}

export function promptSheet(title, label, value, okLabel, ok) {
  sheet(title, (b, close) => {
    const inp = h("input.input", { value: value || "", "aria-label": label, autocapitalize: "words" });
    b.append(h("label.field", h("span", label), inp), h("div.row", { style: { marginTop: "16px" } },
      h("button.pill.grow", { onclick: close }, t("Cancel")),
      h("button.pill.primary.grow", { onclick: () => { if (inp.value.trim()) { close(); ok(inp.value.trim()); } } }, okLabel)));
    setTimeout(() => inp.focus(), 50);
  });
}

/** Segmented control. */
export function seg(options, selected, onPick) {
  const el = h("div.seg", { role: "tablist" });
  options.forEach((o, i) => el.append(h("button" + (i === selected ? ".on" : ""), { role: "tab", "aria-selected": i === selected ? "true" : "false", onclick: () => {
    [...el.children].forEach((c, k) => { c.classList.toggle("on", k === i); c.setAttribute("aria-selected", k === i ? "true" : "false"); });
    onPick(i);
  } }, o)));
  return el;
}

/** SVG chord diagram for a chord name (or explicit frets). */
export function chordDiagram(name, { frets = null, w = 120, color = "#E8A84C", ink = "#ECEDF3" } = {}) {
  const sh = frets ? { frets } : shape(name);
  const f = sh ? sh.frets : [-1, -1, -1, -1, -1, -1];
  const played = f.filter((x) => x > 0);
  const lo = played.length ? Math.min(...played) : 1, hi = played.length ? Math.max(...played) : 1;
  const base = hi <= 4 ? 1 : lo;
  const H = w * 1.18, L = w * 0.16, R = w * 0.9, T = w * 0.24, B = H - w * 0.06;
  const sx = (s) => L + (R - L) * (s / 5), fy = (k) => T + (B - T) * (k / 4);
  let svg = `<svg class="dia" viewBox="0 0 ${w} ${H}" width="${w}" height="${H}" role="img" aria-label="${name} chord diagram">`;
  if (base === 1) svg += `<rect x="${L - 1}" y="${T - 5}" width="${R - L + 2}" height="5" rx="1.5" fill="${ink}"/>`;
  else svg += `<text x="${L - 6}" y="${fy(0.6)}" text-anchor="end" font-size="${w * 0.11}" font-weight="700" fill="${ink}" font-family="Atkinson, sans-serif">${base}</text>`;
  for (let k = 0; k <= 4; k++) svg += `<line x1="${L}" y1="${fy(k)}" x2="${R}" y2="${fy(k)}" stroke="#8A90A6" stroke-width="1.3"/>`;
  for (let s = 0; s < 6; s++) svg += `<line x1="${sx(s)}" y1="${T}" x2="${sx(s)}" y2="${B}" stroke="${ink}" stroke-width="${1 + (5 - s) * 0.18}"/>`;
  const r = w * 0.058;
  for (let s = 0; s < 6; s++) {
    const x = sx(s);
    if (f[s] < 0) svg += `<text x="${x}" y="${T - 9}" text-anchor="middle" font-size="${w * 0.12}" fill="#959BB0" font-family="Atkinson, sans-serif">×</text>`;
    else if (f[s] === 0) svg += `<circle cx="${x}" cy="${T - 13}" r="${r * 0.75}" fill="none" stroke="${ink}" stroke-width="1.6"/>`;
    else svg += `<circle cx="${x}" cy="${fy(f[s] - base + 0.5)}" r="${r}" fill="${color}"/>`;
  }
  svg += "</svg>";
  const tpl = document.createElement("template");
  tpl.innerHTML = svg;
  return tpl.content.firstChild;
}

export const prettyChord = (c) => pretty(c);

/** Downloads text as a file; on iPhone opens the share sheet when possible. */
export async function saveFile(name, text, mime = "application/json") {
  const file = new File([text], name, { type: mime });
  if (navigator.canShare && navigator.canShare({ files: [file] })) {
    try { await navigator.share({ files: [file], title: name }); return true; } catch (e) { if (e.name === "AbortError") return false; }
  }
  const a = h("a", { href: URL.createObjectURL(file), download: name });
  document.body.append(a); a.click(); a.remove();
  return true;
}

/** Opens the file picker. camera: opens the camera (photos); multiple: returns a list. */
export function pickFile(accept, camera = false, multiple = false) {
  return new Promise((res) => {
    const inp = h("input", { type: "file", accept: accept.replace(";capture=camera", ""), capture: camera ? "environment" : null, multiple: multiple || null, style: { display: "none" } });
    inp.addEventListener("change", () => { res(multiple ? (inp.files.length ? [...inp.files] : null) : inp.files[0] || null); inp.remove(); });
    document.body.append(inp);
    inp.click();
  });
}
