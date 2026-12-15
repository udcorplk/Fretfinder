// Songs, setlists and settings kept on this device (localStorage), plus Singlish search,
// Word file reading, chord-book splitting and backups that match the Android app's format.
import { isChordLine, hasInlineChords } from "./music.js";
import { setLearned } from "./sinhala.js";

const LS = window.localStorage;
const get = (k, d) => { try { const v = LS.getItem("ff." + k); return v == null ? d : JSON.parse(v); } catch { return d; } };
const put = (k, v) => { try { LS.setItem("ff." + k, JSON.stringify(v)); } catch (e) { alert("This phone's storage for FretFinder is full. Make a backup, then delete some songs."); throw e; } };

export const BUILTIN = [
  { id: "builtin-0", title: "Amazing Grace", artist: "John Newton (1779), traditional melody", builtin: true, body: "[Verse 1]\nA[D]mazing grace, how [D7]sweet the [G]sound\nThat [D]saved a wretch like [A]me\nI [D]once was lost, but [D7]now am [G]found\nWas [D]blind, but [A]now I [D]see\n\n[Verse 2]\n'Twas [D]grace that taught my [D7]heart to [G]fear\nAnd [D]grace my fears re[A]lieved\nHow [D]precious did that [D7]grace ap[G]pear\nThe [D]hour I [A]first be[D]lieved" },
  { id: "builtin-1", title: "Greensleeves", artist: "Traditional English (16th century)", builtin: true, body: "[Verse]\nA[Am]las, my [G]love, you [Am]do me [E]wrong\nTo [Am]cast me [G]off dis[E]courteous[Am]ly\nFor [Am]I have [G]loved you [Am]well and [E]long\nDe[Am]lighting [G]in your [E]compa[Am]ny\n\n[Chorus]\n[C]Greensleeves was [G]all my [Am]joy\nAnd [E]Greensleeves was my de[Am]light\n[C]Greensleeves was my [G]heart of [Am]gold\nAnd [G]who but my [E]lady Green[Am]sleeves" },
  { id: "builtin-3", title: "Twinkle Twinkle Little Star", artist: "Traditional, words by Jane Taylor (1806)", builtin: true, body: "[Verse]\n[C]Twinkle, twinkle, [F]little [C]star\n[F]How I [C]wonder [G]what you [C]are\n[C]Up a[F]bove the [C]world so [G]high\n[C]Like a [F]diamond [C]in the [G]sky\n[C]Twinkle, twinkle, [F]little [C]star\n[F]How I [C]wonder [G]what you [C]are" },
  { id: "builtin-4", title: "Happy Birthday", artist: "Mildred and Patty Hill (1893)", builtin: true, body: "[Song]\nHappy [C]birthday to [G]you\nHappy birthday to [C]you\nHappy birthday dear [F]friend\n[C]Happy [G]birthday to [C]you" },
];

// ── songs ───────────────────────────────────────────────────────────────

export const saved = () => get("songs", []);
export const allSongs = () => saved().concat(BUILTIN);
export const findSong = (id) => allSongs().find((s) => s.id === id) || null;
let idCounter = 0;
export const newId = () => "s" + Date.now() + "_" + (++idCounter) + Math.random().toString(36).slice(2, 6);

export function saveSong(id, title, artist, body) {
  const list = saved();
  const i = id ? list.findIndex((s) => s.id === id) : -1;
  const song = { id: i >= 0 ? id : (id && !id.startsWith("builtin-") ? id : newId()), title: title.trim() || "Untitled", artist: (artist || "").trim(), body };
  if (i >= 0) list[i] = song; else list.unshift(song);
  put("songs", list);
  touch();
  return song.id;
}

export function deleteSong(id) {
  put("songs", saved().filter((s) => s.id !== id));
  put("setlists", setlists().map((s) => ({ ...s, songs: s.songs.filter((x) => x !== id) })));
  const st = get("settings", {}); delete st[id]; put("settings", st);
  put("recent", recent().filter((x) => x !== id));
  touch();
}

export function addSongs(songs) {
  const list = saved();
  for (const s of songs) list.unshift({ id: s.id && !list.some((x) => x.id === s.id) ? s.id : newId(), title: s.title || "Untitled", artist: s.artist || "", body: s.body || "" });
  put("songs", list);
  touch();
}

// ── per-song settings: key change, capo, scroll speed, length (s), bpm ──

export function songSettings(id) {
  const st = get("settings", {})[id] || {};
  return { key: st.key || 0, capo: st.capo || 0, speed: st.speed || get("speed_last", 30), length: st.length || 0, bpm: st.bpm || 0 };
}
export function setSongSetting(id, k, v) {
  const all = get("settings", {});
  all[id] = { ...(all[id] || {}), [k]: v };
  put("settings", all);
  if (k === "speed") put("speed_last", v);
  touch();
}

// ── setlists ────────────────────────────────────────────────────────────

export const setlists = () => get("setlists", []);
export function saveSetlist(set) {
  const list = setlists();
  const i = list.findIndex((s) => s.id === set.id);
  if (i >= 0) list[i] = set; else list.unshift(set);
  put("setlists", list);
  touch();
}
export function deleteSetlist(id) { put("setlists", setlists().filter((s) => s.id !== id)); touch(); }

// ── recent, scroll positions, preferences ───────────────────────────────

export const recent = () => get("recent", []);
export function markRecent(id) { put("recent", [id, ...recent().filter((x) => x !== id)].slice(0, 10)); }
export const scrollPos = (id) => get("pos", {})[id] || 0;
export function setScrollPos(id, f) { const p = get("pos", {}); p[id] = f; put("pos", p); }
export const pref = (k, d) => get("pref." + k, d);
export const setPref = (k, v) => put("pref." + k, v);

// ── Sinhala words the person corrected ─────────────────────────────────

export const learnedWords = () => get("sinhala_fixes", {});
export function learnWords(pairs) {
  const m = learnedWords();
  for (const [a, b] of pairs) m[a] = b;
  put("sinhala_fixes", m);
  setLearned(m);
  touch();
}
setLearned(learnedWords());

// change tracking for the "you haven't backed up" reminder
function touch() { put("changed", Date.now()); }
export const lastChange = () => get("changed", 0);
export const lastBackup = () => get("backed_up", 0);
export const markBackedUp = () => put("backed_up", Date.now());

// ── Singlish search (Sinhala titles typed in English letters) ───────────

const CONS = { "ක": "k", "ඛ": "kh", "ග": "g", "ඝ": "gh", "ඞ": "ng", "ඟ": "ng", "ච": "ch", "ඡ": "chh", "ජ": "j", "ඣ": "jh", "ඤ": "ny", "ඥ": "gn", "ඦ": "nj",
  "ට": "t", "ඨ": "th", "ඩ": "d", "ඪ": "dh", "ණ": "n", "ඬ": "nd", "ත": "th", "ථ": "th", "ද": "d", "ධ": "dh", "න": "n", "ඳ": "nd",
  "ප": "p", "ඵ": "ph", "බ": "b", "භ": "bh", "ම": "m", "ඹ": "mb", "ය": "y", "ර": "r", "ල": "l", "ව": "w", "ශ": "sh", "ෂ": "sh", "ස": "s", "හ": "h", "ළ": "l", "ෆ": "f" };
const VOW = { "අ": "a", "ආ": "aa", "ඇ": "ae", "ඈ": "aae", "ඉ": "i", "ඊ": "ii", "උ": "u", "ඌ": "uu", "ඍ": "ru", "ඎ": "ruu", "එ": "e", "ඒ": "ee", "ඓ": "ai", "ඔ": "o", "ඕ": "oo", "ඖ": "au" };
const SIGN = { "ා": "aa", "ැ": "ae", "ෑ": "aae", "ි": "i", "ී": "ii", "ු": "u", "ූ": "uu", "ෘ": "ru", "ෲ": "ruu", "ෙ": "e", "ේ": "ee", "ෛ": "ai", "ො": "o", "ෝ": "oo", "ෞ": "au", "ෟ": "lu", "්": "" };

export function romanize(s) {
  let out = "";
  for (let i = 0; i < s.length; i++) {
    const ch = s[i];
    if (CONS[ch] != null) {
      out += CONS[ch];
      let j = i + 1;
      while (j < s.length && (s[j] === "‍" || s[j] === "‌")) j++;
      if (j < s.length && SIGN[s[j]] != null) { out += SIGN[s[j]]; i = j; } else out += "a";
    } else if (VOW[ch] != null) out += VOW[ch];
    else if (ch === "ං") out += "n";
    else if (ch === "ඃ") out += "h";
    else if (SIGN[ch] != null || ch === "‍" || ch === "‌") { /* stray sign */ }
    else out += ch;
  }
  return out;
}

export function soundKey(s) {
  let t = romanize(s).toLowerCase().replace(/[^a-z0-9]/g, "");
  for (const [a, b] of [["chh", "ch"], ["th", "t"], ["dh", "d"], ["kh", "k"], ["gh", "g"], ["bh", "b"], ["ph", "p"], ["jh", "j"], ["sh", "s"], ["w", "v"],
    ["aae", "a"], ["ae", "a"], ["aa", "a"], ["ii", "i"], ["oo", "o"], ["uu", "u"], ["ru", "ri"], ["y", "i"], ["z", "s"], ["e", "i"]]) t = t.split(a).join(b);
  let b = "";
  for (let i = 0; i < t.length; i++) if (i === 0 || t[i] !== t[i - 1]) b += t[i];
  return b;
}

export function matches(text, query) {
  const q = query.trim().toLowerCase();
  if (!q) return true;
  if (text.toLowerCase().includes(q)) return true;
  const kq = soundKey(q);
  return kq.length >= 2 && soundKey(text).includes(kq);
}

export function searchSongs(q, list = allSongs()) {
  if (!q.trim()) return list;
  const byTitle = list.filter((s) => matches(s.title + " " + s.artist, q));
  const byWords = list.filter((s) => !byTitle.includes(s) && matches(s.body, q));
  return byTitle.concat(byWords);
}

// ── reading files ───────────────────────────────────────────────────────

/** Minimal ZIP reader (Word files are ZIPs): returns the named entry as text. Uses the browser's own inflater. */
export async function zipEntry(buf, name) {
  const v = new DataView(buf);
  let eocd = -1;
  for (let i = buf.byteLength - 22; i >= Math.max(0, buf.byteLength - 70000); i--) if (v.getUint32(i, true) === 0x06054b50) { eocd = i; break; }
  if (eocd < 0) throw new Error("This file isn't a Word document.");
  const count = v.getUint16(eocd + 10, true);
  let p = v.getUint32(eocd + 16, true);
  for (let n = 0; n < count; n++) {
    const method = v.getUint16(p + 10, true), csize = v.getUint32(p + 20, true);
    const nlen = v.getUint16(p + 28, true), xlen = v.getUint16(p + 30, true), clen = v.getUint16(p + 32, true);
    const off = v.getUint32(p + 42, true);
    const fname = new TextDecoder().decode(new Uint8Array(buf, p + 46, nlen));
    if (fname === name) {
      const lnlen = v.getUint16(off + 26, true), lxlen = v.getUint16(off + 28, true);
      const data = new Uint8Array(buf, off + 30 + lnlen + lxlen, csize);
      if (method === 0) return new TextDecoder().decode(data);
      const stream = new Blob([data]).stream().pipeThrough(new DecompressionStream("deflate-raw"));
      return await new Response(stream).text();
    }
    p += 46 + nlen + xlen + clen;
  }
  throw new Error("This Word file has no text in it.");
}

const unescape = (s) => s.replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&quot;/g, '"').replace(/&apos;/g, "'").replace(/&amp;/g, "&");

/** Paragraphs of a Word file: [{style, text}]. Tabs become four spaces, line breaks split lines. */
export async function docxParagraphs(buf) {
  const xml = await zipEntry(buf, "word/document.xml");
  const out = [];
  for (const m of xml.matchAll(/<w:p[ >][\s\S]*?<\/w:p>/g)) {
    const p = m[0];
    const st = /<w:pStyle w:val="([^"]+)"/.exec(p);
    let text = "";
    for (const t of p.matchAll(/<w:t(?: [^>]*)?>([\s\S]*?)<\/w:t>|<w:tab\/>|<w:br\/>/g)) {
      if (t[0] === "<w:tab/>") text += "    ";
      else if (t[0] === "<w:br/>") text += "\n";
      else text += unescape(t[1]);
    }
    out.push({ style: st ? st[1] : "", text });
  }
  return out;
}

// ── Word chord books: headings split the songs ─────────────────────────

function level(style) {
  const s = style.toLowerCase().replace(/ /g, "");
  if (s === "title") return 1;
  if (s.startsWith("heading") && s.length > 7 && /\d/.test(s[7])) return +s[7];
  return 0;
}
const cleanTitle = (t) => t.trim().replace(/^\d{1,4}\s*[.)\-:]\s*/, "").trim();
const isIndexHeading = (t) => /^(song )?(index|contents|table of contents|songs)$/.test(t.trim().toLowerCase());
const hasChords = (b) => b.split("\n").some((l) => isChordLine(l) || hasInlineChords(l));

export function splitChordBook(paras) {
  let h1 = 0, h2 = 0;
  for (const p of paras) { const l = level(p.style); if (l === 1) h1++; else if (l === 2) h2++; }
  const songLevel = h2 >= 2 ? 2 : h1 >= 2 ? 1 : 0;
  const r = { songs: [], withoutChords: 0 };
  if (!songLevel) return r;
  let group = "", title = null, body = "";
  const flush = () => {
    if (!title) return;
    const b = body.replace(/^(\s*\n)+/, "").replace(/(\n\s*)+$/, "\n").replace(/\n{3,}/g, "\n\n");
    if (!hasChords(b)) { r.withoutChords++; return; }
    r.songs.push({ title, artist: group, body: b });
  };
  for (const p of paras) {
    const l = level(p.style);
    if (l > 0 && l < songLevel) { flush(); title = null; body = ""; group = isIndexHeading(p.text) ? "" : p.text.trim(); }
    else if (l === songLevel) { flush(); title = cleanTitle(p.text); body = ""; }
    else if (title != null) {
      if (l > songLevel) body += "[" + p.text.trim() + "]\n";
      else body += p.text.replace(/\t/g, "    ").replace(/\s+$/, "") + "\n";
    }
  }
  flush();
  return r;
}

// ── backups (same file as the Android app) ──────────────────────────────

export function backupJson() {
  const settings = get("settings", {});
  return JSON.stringify({
    app: "UDCORP FretFinder", format: 1, exported: new Date().toISOString().replace(/\.\d+Z$/, "+0000"),
    songs: saved().map(({ id, title, artist, body }) => ({ id, title, artist, body })),
    setlists: setlists().map(({ id, name, songs }) => ({ id, name, songs })),
    settings, sinhala_fixes: learnedWords(),
  }, null, 2);
}

export const backupName = () => "FretFinder backup " + new Date().toISOString().slice(0, 10) + ".json";

/** Reads a backup or a shared song/setlist file. Returns what will be added. */
export function parseImport(text) {
  const root = JSON.parse(text.trim());
  if (root.kind === "song" || root.kind === "setlist") {
    return { kind: root.kind, name: root.name || "", songs: (root.songs || []).map((s) => ({ title: s.title || "Untitled", artist: s.artist || "", body: s.body || "", settings: s.settings })) };
  }
  if (!root.songs && !root.setlists) throw new Error("This isn't a FretFinder backup file.");
  return { kind: "backup", exported: root.exported || "", songs: root.songs || [], setlists: root.setlists || [], settings: root.settings || {}, fixes: root.sinhala_fixes || {} };
}

/** Adds a backup to what's here: new songs are added, songs already here (same id, or same title and artist) are kept. */
export function applyBackup(d, replaceExisting) {
  const list = saved();
  const before = list.length;   // only songs that were here before can be "the same song"
  const idMap = {};
  let added = 0, updated = 0;
  for (const s of d.songs) {
    if (!s.id || String(s.id).startsWith("builtin-")) { idMap[s.id] = s.id; continue; }
    let i = list.findIndex((x) => x.id === s.id);
    if (i < 0) i = list.findIndex((x, k) => k < before && x.title === s.title && (x.artist || "") === (s.artist || "") && x.body === s.body);
    if (i >= 0) {
      idMap[s.id] = list[i].id;
      if (replaceExisting) { list[i] = { ...list[i], title: s.title, artist: s.artist || "", body: s.body }; updated++; }
    } else {
      list.push({ id: s.id, title: s.title || "Untitled", artist: s.artist || "", body: s.body || "" });
      idMap[s.id] = s.id; added++;
    }
  }
  put("songs", list);
  const sets = setlists();
  for (const st of d.setlists) {
    const songs = (st.songs || []).map((x) => idMap[x] || x);
    const i = sets.findIndex((x) => x.id === st.id || x.name === st.name);
    if (i >= 0) { if (replaceExisting) sets[i] = { ...sets[i], name: st.name, songs }; }
    else sets.push({ id: st.id || "set" + Date.now(), name: st.name || "Setlist", songs });
  }
  put("setlists", sets);
  const all = get("settings", {});
  for (const [id, v] of Object.entries(d.settings)) { const k = idMap[id] || id; if (replaceExisting || !all[k]) all[k] = v; }
  put("settings", all);
  const have = learnedWords();
  for (const [a, b] of Object.entries(d.fixes)) if (replaceExisting || !have[a]) have[a] = b;
  put("sinhala_fixes", have);
  setLearned(have);
  touch();
  return { added, updated };
}

/** A song or setlist as a file to send (same format as the Android app). */
export function shareFile(kind, name, songs) {
  return JSON.stringify({
    app: "UDCORP FretFinder", kind, format: 1, name,
    songs: songs.map((s) => ({ title: s.title, artist: s.artist || "", body: s.body, settings: songSettings(s.id) })),
  }, null, 1);
}
