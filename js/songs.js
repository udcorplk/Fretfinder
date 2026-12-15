// Songs: the library, reading a song (key, capo, auto-scroll, play-along, Sinhala letters), editing and importing.
import * as D from "./data.js";
import { parse, transpose, pretty, repeatCount, stripRepeat, songChords, capoOptions, easiest, rootPitchClass, isChordLine, shape, STANDARD_TUNING, SHARPS, FLATS } from "./music.js";
import { convertSheet, hasLatin, corrections } from "./sinhala.js";
import { h, t, icon, iconBtn, sheet, action, switchEl, toast, confirmSheet, promptSheet, chordDiagram, saveFile, pickFile } from "./ui.js";
import { strum, Metronome, keepAwake, audio } from "./audio.js";
import { go, setNav } from "./app.js";
import { withKey, readImage, readPdf, explain } from "./cloud.js";
import { rebuild, visionWords } from "./scan-core.js";

// ════════════════════════ library ════════════════════════

export function renderSongs(app, q = "") {
  setNav("songs");
  const list = h("div");
  const input = h("input.input", { type: "search", placeholder: t("Search songs, artists or words"), value: q, "aria-label": t("Search"), autocapitalize: "off", autocomplete: "off" });
  const draw = () => {
    const songs = D.searchSongs(input.value);
    list.replaceChildren();
    const mine = songs.filter((s) => !s.builtin), samples = songs.filter((s) => s.builtin);
    if (!songs.length) { list.append(h("div.empty", t("No songs match."))); return; }
    if (mine.length) list.append(h("div.list", mine.sort((a, b) => a.title.localeCompare(b.title)).map(songRow)));
    else if (!input.value) list.append(h("div.card", h("b", t("Add your first song")), h("p.muted.small", t("Paste a song with chords, or open a text, Word or FretFinder file."))));
    if (samples.length) list.append(h("div.section-title", t("Samples")), h("div.list", samples.map(songRow)));
  };
  input.addEventListener("input", draw);
  app.append(
    h("div.top", h("h1", t("Songs")), iconBtn("plus", t("Add a song"), addSongSheet)),
    h("div.search", icon("search"), input),
    h("div.small.muted", { style: { margin: "8px 4px 10px" } }, D.saved().length + " " + t("songs") + " · " + t("type Sinhala titles in English letters too")),
    list);
  draw();
}

function songRow(s) {
  const chords = songChords(s.body);
  const first = chords[0] || "";
  return h("button.item", { onclick: () => go("#/song/" + encodeURIComponent(s.id)) },
    h("span.badge", { style: { background: "#2A2414", color: "var(--amber)" } }, pretty(first.replace(/[^A-G#b].*$/, "")) || "♪"),
    h("span.grow", h("div.t", s.title), h("div.s", (s.artist || t("Unknown artist")) + (chords.length ? " · " + chords.length + " " + t("chords") : ""))));
}

export function addSongSheet() {
  sheet(t("Add a song"), (b, close) => {
    b.append(
      action("paste", t("Paste or type"), () => { close(); go("#/edit/new"); }),
      action("camera", t("Take a photo of a song sheet"), async () => { close(); const f = await pickFile("image/*;capture=camera", true); if (f) scanFiles(f); }, t("scan")),
      action("upload", t("Choose photos or a PDF"), async () => { close(); const f = await pickFile("image/*,application/pdf,.pdf", false, true); if (f) scanFiles(f); }, t("scan")),
      action("mic", t("Listen & write"), () => { close(); go("#/listen"); }, t("song → chords")),
      action("file", t("Open a file"), async () => { close(); const f = await pickFile(".txt,.pro,.cho,.chopro,.crd,.docx,.json,text/plain,application/json"); if (f) importFile(f); }, t("text, Word, FretFinder")),
      h("p.small.muted", { style: { marginTop: "12px" } }, t("A Word chord book with a heading for each song comes in as separate songs. Scanning needs internet and your Google Cloud key.")));
  });
}

// ════════════════════════ importing files ════════════════════════

export async function importFile(file) {
  const name = file.name.toLowerCase();
  try {
    if (name.endsWith(".json")) return importJson(await file.text());
    if (name.endsWith(".docx")) {
      const paras = await D.docxParagraphs(await file.arrayBuffer());
      const book = D.splitChordBook(paras);
      if (book.songs.length >= 2) return importBook(book);
      const text = paras.map((p) => p.text).join("\n").replace(/\n{3,}/g, "\n\n").trim();
      return openEditorWith(file.name.replace(/\.[^.]+$/, ""), "", text);
    }
    if (/\.(pdf|png|jpe?g|heic|heif|webp|gif)$/.test(name) || /^image\//.test(file.type)) { scanFiles([file]); return; }
    const text = await file.text();
    if (text.trim().startsWith("{")) return importJson(text);
    const shared = parseShareText(text);
    if (shared) return openEditorWith(shared.title, shared.artist, shared.body);
    const pro = chordPro(text);
    openEditorWith(pro.title || file.name.replace(/\.[^.]+$/, ""), pro.artist, pro.body);
  } catch (e) {
    toast(e.message || t("Couldn't read that file."));
  }
}

let pending = null;
function openEditorWith(title, artist, body) { pending = { title, artist, body }; go("#/edit/new"); }
export const openEditor = openEditorWith;

// ════════════════════════ scanning photos and PDFs ════════════════════════

/** Photos or PDFs → Google Vision → song sheet in the editor. Pages are read in the order chosen. */
export function scanFiles(files) {
  files = Array.from(files.length != null ? files : [files]);
  withKey(async () => {
    const bar = h("div.progress", { style: { height: "8px" } }, h("div", { style: { width: "3%" } }));
    const note = h("div.small.muted", { style: { marginTop: "8px" } }, t("Reading the page…"));
    const prog = sheet(t("Scanning"), (b) => b.append(bar, note));
    const texts = [];
    try {
      for (let i = 0; i < files.length; i++) {
        const f = files[i];
        note.textContent = t("Reading page") + " " + (i + 1) + " / " + files.length;
        bar.firstChild.style.width = Math.round(((i + 0.3) / files.length) * 100) + "%";
        if (f.type === "application/pdf" || /\.pdf$/i.test(f.name)) {
          if (f.size > 18e6) throw new Error(t("This PDF is too big to scan (over 18 MB)."));
          const pages = await readPdf(await toBase64(f), (n, of) => { note.textContent = t("Reading page") + " " + n + " / " + of; });
          for (const p of pages) texts.push(rebuild(visionWords(p, 1000)));
        } else {
          texts.push(rebuild(visionWords(await readImage(await jpegBase64(f)))));
        }
      }
      prog.close();
      const body = texts.map((x) => x.trim()).filter(Boolean).join("\n\n");
      if (!body) { toast(t("No text was found. Try a sharper photo in good light."), 3500); return; }
      openEditorWith(t("Scanned song") + " · " + new Date().toLocaleDateString(undefined, { day: "numeric", month: "short" }), "", body + "\n");
    } catch (e) {
      prog.close();
      sheet(t("Couldn't scan"), (b, close) => b.append(h("p.muted", explain(e)), h("button.pill.primary.block", { onclick: close }, t("OK"))));
    }
  });
}

const toBase64 = (blob) => new Promise((res, rej) => { const r = new FileReader(); r.onload = () => res(String(r.result).split(",")[1]); r.onerror = rej; r.readAsDataURL(blob); });

/** Any photo (including iPhone HEIC) → upright JPEG, longest side at most 2400 px, as base64. */
async function jpegBase64(file) {
  let img;
  try { img = await createImageBitmap(file); }
  catch {
    img = await new Promise((res, rej) => { const im = new Image(); im.onload = () => res(im); im.onerror = () => rej(new Error(t("This photo can't be opened."))); im.src = URL.createObjectURL(file); });
  }
  const w = img.width, hgt = img.height, k = Math.min(1, 2400 / Math.max(w, hgt));
  const cv = document.createElement("canvas");
  cv.width = Math.round(w * k); cv.height = Math.round(hgt * k);
  cv.getContext("2d").drawImage(img, 0, 0, cv.width, cv.height);
  const blob = await new Promise((res) => cv.toBlob(res, "image/jpeg", 0.88));
  return toBase64(blob);
}

/** "♪ Title — Artist" text shared from the app. */
export function parseShareText(tx) {
  if (!tx || !tx.startsWith("♪ ")) return null;
  const nl = tx.indexOf("\n");
  const head = (nl < 0 ? tx : tx.slice(0, nl)).slice(2).trim();
  let body = nl < 0 ? "" : tx.slice(nl + 1);
  const f = body.lastIndexOf("— Shared from UDCORP FretFinder");
  if (f >= 0) body = body.slice(0, f);
  body = body.replace(/^\s*\n/, "").replace(/\s+$/, "");
  const dash = head.lastIndexOf(" — ");
  return dash < 0 ? { title: head, artist: "", body } : { title: head.slice(0, dash), artist: head.slice(dash + 3), body };
}

function chordPro(text) {
  let title = "", artist = "";
  const body = text.replace(/\r/g, "").split("\n").filter((l) => {
    const m = /^\s*\{\s*(title|t|artist|subtitle|st|a)\s*:\s*(.*?)\s*\}\s*$/i.exec(l);
    if (!m) return true;
    if (/^t/i.test(m[1]) && !/^st/i.test(m[1])) title = m[2]; else artist = m[2];
    return false;
  }).map((l) => {
    const c = /^\s*\{\s*(c|comment|soc|start_of_chorus|eoc|end_of_chorus|sov|start_of_verse|eov|end_of_verse)\s*:?\s*(.*?)\s*\}\s*$/i.exec(l);
    if (!c) return l;
    if (/^(soc|start_of_chorus)$/i.test(c[1])) return "[Chorus]";
    if (/^(sov|start_of_verse)$/i.test(c[1])) return "[Verse]";
    if (/^(eoc|end_of_chorus|eov|end_of_verse)$/i.test(c[1])) return "";
    return "[" + c[2] + "]";
  }).join("\n").trim();
  return { title, artist, body };
}

function importJson(text) {
  const d = D.parseImport(text);
  if (d.kind === "song" || d.kind === "setlist") {
    sheet(d.kind === "song" ? t("Add this song?") : t("Add this setlist?"), (b, close) => {
      b.append(h("div.list", d.songs.map((s) => h("div.item", h("span.grow", h("div.t", s.title), h("div.s", s.artist || ""))))),
        h("button.pill.primary.block", { style: { marginTop: "14px" }, onclick: () => {
          const before = new Set(D.saved().map((s) => s.id));
          D.addSongs(d.songs);
          const added = D.saved().filter((s) => !before.has(s.id));
          d.songs.forEach((s, i) => { if (s.settings && added[added.length - 1 - i]) for (const [k, v] of Object.entries(s.settings)) D.setSongSetting(added[added.length - 1 - i].id, k, v); });
          if (d.kind === "setlist") D.saveSetlist({ id: "set" + Date.now(), name: d.name || t("Shared setlist"), songs: added.map((s) => s.id).reverse() });
          close();
          toast(t("Added") + " " + d.songs.length + " " + t("songs"));
          go(d.kind === "setlist" ? "#/setlists" : "#/song/" + encodeURIComponent(added[0].id));
        } }, t("Add to my songs")));
    });
    return;
  }
  sheet(t("Restore a backup"), (b, close) => {
    b.append(h("p.muted", d.songs.length + " " + t("songs") + ", " + d.setlists.length + " " + t("setlists") + (d.exported ? " · " + d.exported.slice(0, 10) : "")),
      h("p.small.muted", t("Songs you already have are kept. Choose Replace to use the backup's copy of those songs instead.")),
      h("div.row", { style: { marginTop: "14px" } },
        h("button.pill.grow", { onclick: () => { close(); done(D.applyBackup(d, true)); } }, t("Replace")),
        h("button.pill.primary.grow", { onclick: () => { close(); done(D.applyBackup(d, false)); } }, t("Add"))));
  });
  const done = (r) => { toast(r.added + " " + t("songs added") + (r.updated ? ", " + r.updated + " " + t("updated") : "")); go("#/songs"); };
}

function importBook(book) {
  const ticks = book.songs.map(() => true);
  let perArtist = true;
  sheet(t("Import chord book"), (b, close) => {
    const count = h("b");
    const upd = () => { count.textContent = ticks.filter(Boolean).length + " / " + book.songs.length; };
    const sw = switchEl(true);
    b.append(h("p.muted.small", book.songs.length + " " + t("songs with chords found") + (book.withoutChords ? " · " + book.withoutChords + " " + t("without chords left out") : "")),
      h("button.act", { onclick: () => { perArtist = !perArtist; sw.classList.toggle("on", perArtist); } }, icon("list"), h("span", t("Make a setlist for each artist")), sw),
      h("div.list", { style: { maxHeight: "42dvh", overflowY: "auto", marginTop: "8px" } }, book.songs.map((s, i) => {
        const box = h("span.switch.on");
        return h("button.item", { onclick: () => { ticks[i] = !ticks[i]; box.classList.toggle("on", ticks[i]); upd(); } }, h("span.grow", h("div.t", s.title), h("div.s", s.artist)), box);
      })),
      h("button.pill.primary.block", { style: { marginTop: "14px" }, onclick: () => {
        const chosen = book.songs.filter((_, i) => ticks[i]).map((s) => ({ ...s, id: D.newId() + Math.random().toString(36).slice(2, 5) }));
        D.addSongs(chosen);
        if (perArtist) {
          const groups = {};
          for (const s of chosen) if (s.artist) (groups[s.artist] = groups[s.artist] || []).push(s.id);
          for (const [name, ids] of Object.entries(groups)) D.saveSetlist({ id: "set" + Date.now() + name.length + Math.random().toString(36).slice(2, 5), name, songs: ids });
        }
        close();
        toast(chosen.length + " " + t("songs added"));
        go("#/songs");
      } }, t("Import"), " ", count));
    upd();
  });
}

// ════════════════════════ reading a song ════════════════════════

let teardown = null;
export function leaveSong() { if (teardown) { teardown(); teardown = null; } }

const accidentalsFlat = (ch) => { const p = D.pref("accidentals", "auto"); return p === "flats" || (p === "auto" && ch.length > 1 && ch[1] === "b"); };

export function renderSong(app, id, ctx = {}) {
  const song = D.findSong(id);
  if (!song) { app.append(h("div.empty", t("This song isn't on this device."))); return; }
  const stage = !!ctx.stage;
  document.body.classList.add("no-nav");
  document.body.classList.toggle("stage", stage);
  D.markRecent(song.id);
  D.setPref("last_song", song.id);
  const st = D.songSettings(song.id);
  let key = st.key, capo = st.capo, speed = st.speed, length = st.length;
  let playing = false, raf = 0, lastT = 0, carry = 0;
  let si = D.pref("lyrics_si", false) && hasLatin(song.body);
  let typed = D.pref("as_typed", false);
  let along = D.pref("play_along", true);
  let size = D.pref("lyric_size", 18);
  const metro = new Metronome();
  metro.bpm = st.bpm || 90;

  const setlist = ctx.setlist ? D.setlists().find((s) => s.id === ctx.setlist) : null;
  const pos = setlist ? setlist.songs.indexOf(song.id) : -1;

  const chords = songChords(song.body);
  const shift = () => key - capo;
  const disp = (ch) => pretty(transpose(ch, shift(), accidentalsFlat(ch)));

  // header
  const keyVal = h("span.val");
  const capoBtn = h("button.tool.amber", { onclick: capoSheet, style: { padding: "0 14px" } });
  const metroBtn = h("button.tool", { onclick: metroSheet, style: { padding: "0 14px" } });
  const sectionsRow = h("div.chip-row.sections");
  const body = h("div.sheet-body");
  const head = h("div.top.song-head",
    iconBtn("back", t("Back"), () => history.length > 1 ? history.back() : go(setlist ? "#/setlist/" + setlist.id : "#/songs")),
    h("div.grow", h("h1", song.title), h("div.sub", [song.artist, setlist ? setlist.name + " · " + (pos + 1) + "/" + setlist.songs.length : ""].filter(Boolean).join(" · "))),
    iconBtn("more", t("More"), moreSheet));
  const tools = h("div.tools",
    h("div.tool", h("button", { "aria-label": t("Key down"), onclick: () => setKey(key - 1) }, "−"), keyVal, h("button", { "aria-label": t("Key up"), onclick: () => setKey(key + 1) }, "+")),
    capoBtn, metroBtn);

  // player bar
  const playBtn = h("button.round-play", { "aria-label": t("Play"), onclick: () => (playing ? stop() : start()) }, icon("play"));
  const speedIn = h("input", { type: "range", min: 1, max: 100, value: speed, "aria-label": t("Auto-scroll speed") });
  const speedLab = h("span.small", { style: { minWidth: "64px", textAlign: "right", fontWeight: 700 } });
  const lenBtn = h("button.chip", { onclick: lengthSheet, "aria-label": t("Song length") });
  const alongBox = h("div.along", { style: { display: "none" } });
  const player = h("div.player", h("div.inner", alongBox, h("div.bar", playBtn, h("div.grow", speedIn), speedLab, lenBtn)));
  speedIn.addEventListener("input", () => { speed = +speedIn.value; length = 0; D.setSongSetting(song.id, "length", 0); D.setSongSetting(song.id, "speed", speed); refreshPlayer(); });

  const stageNav = setlist ? h("div.stage-nav",
    h("button.pill.grow", { disabled: pos <= 0, onclick: () => openAt(pos - 1) }, "‹ " + t("Previous")),
    h("button.pill.primary.grow", { disabled: pos >= setlist.songs.length - 1, onclick: () => openAt(pos + 1) }, t("Next song") + " ›")) : null;

  app.append(head, tools, sectionsRow, body, stageNav, h("div", { style: { height: "120px" } }));
  document.body.append(player);

  function openAt(i) { if (setlist && i >= 0 && i < setlist.songs.length) go("#/song/" + encodeURIComponent(setlist.songs[i]) + "?set=" + setlist.id + (stage ? "&stage=1" : ""), true); }

  function setKey(k) { key = Math.max(-11, Math.min(11, k)); D.setSongSetting(song.id, "key", key); render(); }

  function keyName() {
    const first = chords[0];
    if (!first) return (key > 0 ? "+" : "") + key;
    const rt = rootPitchClass(transpose(first, key, accidentalsFlat(first)));
    const n = (accidentalsFlat(first) ? FLATS : SHARPS)[rt];
    return pretty(n) + (/^[A-G][#b]?m(?!aj)/.test(first) ? "m" : "") + (key ? " (" + (key > 0 ? "+" : "") + key + ")" : "");
  }

  function render() {
    keyVal.textContent = t("Key") + " " + keyName();
    capoBtn.textContent = capo ? t("Capo") + " " + capo : t("Capo");
    metroBtn.textContent = "♩ " + (st.bpm || metro.bpm);
    document.documentElement.style.setProperty("--lyric-size", (stage ? size + 8 : size) + "px");
    const text = si ? convertSheet(song.body) : song.body;
    body.replaceChildren();
    sectionsRow.replaceChildren();
    if (typed) { renderTyped(text); return; }
    let secN = 0;
    for (const b of parse(text)) {
      if (b.kind === "blank") body.append(h("div.blank"));
      else if (b.kind === "header") {
        const sid = "sec" + secN++;
        body.append(h("div.sec", { id: sid }, b.text));
        sectionsRow.append(h("button.chip", { onclick: () => document.getElementById(sid).scrollIntoView({ behavior: "smooth", block: "start" }) }, b.text));
      } else if (b.kind === "tab") body.append(h("pre.tab", b.lines.join("\n")));
      else body.append(lineEl(b));
    }
    if (!sectionsRow.children.length) sectionsRow.style.display = "none";
    collectAlong();
  }

  function lineEl(b) {
    const chordOnly = b.chordLine != null && b.lyricLine == null;
    const hasChord = b.segments.some((s) => s.chord);
    const raw = b.lyricLine != null ? b.lyricLine : b.segments.map((s) => s.text).join("");
    const rep = repeatCount(chordOnly ? b.chordLine : raw);
    const segs = b.segments.map((s) => ({ ...s }));
    if (rep && segs.length) { const last = segs[segs.length - 1]; last.text = stripRepeat(last.text); }
    const ln = h("div.ln" + (chordOnly ? ".chords-only" : "") + (!hasChord ? ".plain" : ""));
    for (const s of segs) {
      if (chordOnly) { if (s.chord) ln.append(sg(s.chord, "")); continue; }
      const m = /^(\S*\s*)([\s\S]*)$/.exec(s.text) || ["", s.text, ""];
      ln.append(sg(s.chord, m[1]));
      for (const w of (m[2].match(/\S+\s*|\s+/g) || [])) ln.append(sg(null, w));
    }
    if (rep) ln.append(h("span.rep", "×" + rep));
    return ln;
  }

  function sg(chord, text) {
    const c = h("span.c", chord ? disp(chord) : "");
    if (chord) { c.dataset.chord = chord; c.addEventListener("click", () => chordSheet(chord)); c.setAttribute("role", "button"); c.setAttribute("tabindex", "0"); }
    return h("span.sg", c, h("span.w", text || (chord ? " " : "")));
  }

  function renderTyped(text) {
    const pre = h("div.typed");
    for (const l of text.replace(/\r/g, "").split("\n")) {
      if (isChordLine(l)) pre.append(h("span.cl", shift() ? transposeTyped(l) : l), "\n");
      else pre.append(l + "\n");
    }
    body.append(pre);
  }
  const transposeTyped = (l) => l.replace(/[A-G][^\s|\[\]\/]*(?:\/[A-G][#b]?)?/g, (m) => pretty(transpose(m, shift(), accidentalsFlat(m))));

  // ── tapping a chord ──
  function chordSheet(chord) {
    const shown = transpose(chord, shift(), accidentalsFlat(chord));
    sheet(null, (b) => {
      const sh = shape(shown);
      b.append(h("div.dia-card", h("div.name", pretty(shown)), chordDiagram(shown, { w: 170 }),
        sh && sh.simplified ? h("div.small.muted", t("Shown as") + " " + pretty(shown.replace(/^([A-G][#b]?).*/, "$1") + sh.quality)) : null,
        capo ? h("div.small.muted", t("With capo") + " " + capo + " · " + t("sounds as") + " " + pretty(transpose(chord, key, accidentalsFlat(chord)))) : null,
        h("button.pill.primary", { style: { marginTop: "10px" }, onclick: () => playShape(shown) }, icon("play"), t("Hear it"))));
    });
  }
  function playShape(name) {
    audio();
    const sh = shape(name);
    if (!sh) return;
    strum(sh.frets.map((f, s) => (f < 0 ? null : STANDARD_TUNING[s] + f + capo)).filter((x) => x != null));
  }

  // ── capo ──
  function capoSheet() {
    const sounding = chords.map((c) => transpose(c, key, accidentalsFlat(c)));
    const opts = capoOptions(sounding, 7);
    const best = easiest(opts);
    sheet(t("Capo"), (b, close) => {
      b.append(h("p.small.muted", t("Same sound, different shapes. The easiest is marked.")));
      const list = h("div.list");
      for (const o of opts) {
        list.append(h("button.item", { onclick: () => { capo = o.capo; D.setSongSetting(song.id, "capo", capo); close(); render(); } },
          h("span.badge", { style: { background: o.capo === capo ? "var(--amber)" : "#2A2414", color: o.capo === capo ? "var(--on-accent)" : "var(--amber)" } }, o.capo),
          h("span.grow", h("div.t", (o.capo ? t("Capo") + " " + o.capo : t("No capo")) + (o === best ? "  ★ " + t("easiest") : "")),
            h("div.s", o.shapes.slice(0, 8).map(pretty).join("  ") + " · " + (o.barres ? o.barres + " " + t("barre") : t("no barre chords"))))));
      }
      b.append(list);
    });
  }

  // ── metronome ──
  function metroSheet() {
    sheet(t("Metronome"), (b) => {
      const bpmEl = h("div.big-note", { style: { fontSize: "64px", textAlign: "center" } }, metro.bpm);
      const dots = h("div.row", { style: { justifyContent: "center", gap: "10px", margin: "8px 0" } }, [0, 1, 2, 3].map(() => h("span", { style: { width: "16px", height: "16px", borderRadius: "8px", background: "#2B3350" } })));
      metro.onBeat = (i) => [...dots.children].forEach((d, k) => { d.style.background = k === i ? (i === 0 ? "var(--amber)" : "var(--teal)") : "#2B3350"; });
      const set = (v) => { metro.bpm = Math.max(30, Math.min(260, v)); bpmEl.textContent = metro.bpm; D.setSongSetting(song.id, "bpm", metro.bpm); st.bpm = metro.bpm; metroBtn.textContent = "♩ " + metro.bpm; };
      const startBtn = h("button.pill.primary.grow", { onclick: () => { audio(); if (metro.running) { metro.stop(); startBtn.textContent = t("Start"); } else { metro.start(); startBtn.textContent = t("Stop"); } } }, metro.running ? t("Stop") : t("Start"));
      let taps = [];
      b.append(bpmEl, h("div.small.muted", { style: { textAlign: "center" } }, t("beats per minute")), dots,
        h("div.row", h("button.pill", { onclick: () => set(metro.bpm - 5) }, "−5"), h("button.pill", { onclick: () => set(metro.bpm - 1) }, "−1"),
          h("button.pill", { onclick: () => set(metro.bpm + 1) }, "+1"), h("button.pill", { onclick: () => set(metro.bpm + 5) }, "+5")),
        h("div.row", { style: { marginTop: "12px" } }, h("button.pill.grow", { onclick: () => {
          const now = performance.now(); taps = taps.filter((x) => now - x < 2500); taps.push(now);
          if (taps.length >= 2) set(Math.round(60000 / ((taps[taps.length - 1] - taps[0]) / (taps.length - 1))));
        } }, t("Tap tempo")), startBtn));
    });
  }

  // ── song length (auto-scroll finishes on time) ──
  function lengthSheet() {
    sheet(t("Song length"), (b, close) => {
      const mi = h("input.input", { type: "number", inputmode: "numeric", min: 0, max: 30, value: Math.floor(length / 60) || 3, "aria-label": t("Minutes") });
      const se = h("input.input", { type: "number", inputmode: "numeric", min: 0, max: 59, value: length % 60 || 30, "aria-label": t("Seconds") });
      b.append(h("p.small.muted", t("How long is the song? Auto-scroll will move at the right speed to reach the end in that time.")),
        h("div.row", h("label.field.grow", h("span", t("Minutes")), mi), h("label.field.grow", h("span", t("Seconds")), se)),
        h("div.row", { style: { marginTop: "14px" } },
          h("button.pill.grow", { onclick: () => { length = 0; D.setSongSetting(song.id, "length", 0); close(); refreshPlayer(); } }, t("Use speed slider")),
          h("button.pill.primary.grow", { onclick: () => { length = Math.max(10, (+mi.value || 0) * 60 + (+se.value || 0)); D.setSongSetting(song.id, "length", length); close(); refreshPlayer(); } }, t("Save"))));
    });
  }

  // ── auto-scroll ──
  const range = () => Math.max(1, document.documentElement.scrollHeight - innerHeight);
  const pxPerSec = () => (length > 0 ? range() / length : 6 + 184 * Math.pow((speed - 1) / 99, 1.7));
  const fmt = (s) => Math.floor(s / 60) + ":" + String(Math.floor(s % 60)).padStart(2, "0");
  function refreshPlayer() {
    speedIn.value = speed;
    speedIn.style.setProperty("--p", speed + "%");
    speedIn.disabled = false;
    speedIn.style.opacity = length > 0 ? 0.4 : 1;
    const left = (range() - scrollY) / pxPerSec();
    speedLab.textContent = length > 0 ? (playing ? fmt(left) + " " + t("left") : fmt(length)) : t("Speed") + " " + speed;
    lenBtn.textContent = length > 0 ? "⏱" : "⏱ " + t("Length");
    playBtn.replaceChildren(icon(playing ? "pause" : "play"));
    playBtn.setAttribute("aria-label", playing ? t("Pause") : t("Play"));
  }
  function start() {
    audio();
    playing = true; lastT = 0; carry = 0;
    keepAwake.wanted = true; keepAwake(true);
    raf = requestAnimationFrame(step);
    refreshPlayer();
  }
  function stop() {
    playing = false; cancelAnimationFrame(raf);
    keepAwake.wanted = stage; if (!stage) keepAwake(false);
    refreshPlayer();
  }
  function step(ts) {
    if (!playing) return;
    if (lastT) {
      carry += pxPerSec() * Math.min(0.1, (ts - lastT) / 1000);
      const whole = Math.floor(carry);
      if (whole >= 1) { scrollBy(0, whole); carry -= whole; }
      if (scrollY >= range() - 1) { stop(); return; }
    }
    if (length > 0 && Math.floor(ts / 500) !== Math.floor((lastT || ts) / 500)) refreshPlayer();
    lastT = ts;
    raf = requestAnimationFrame(step);
  }

  // ── play-along ──
  let alongChords = [];
  function collectAlong() {
    alongChords = [...body.querySelectorAll(".c[data-chord]")].map((el) => ({ el, line: el.closest(".ln") }));
    updateAlong();
  }
  let lastNow = -2;
  function updateAlong() {
    const show = along && !typed && alongChords.length > 0;
    alongBox.style.display = show ? "flex" : "none";
    if (!show) return;
    const y = innerHeight * 0.33;
    let idx = 0;
    for (let i = 0; i < alongChords.length; i++) { if (alongChords[i].line.getBoundingClientRect().top <= y) idx = i; else break; }
    if (scrollY < 4) idx = 0;
    if (idx === lastNow) return;
    lastNow = idx;
    body.querySelectorAll(".ln.now").forEach((e) => e.classList.remove("now"));
    alongChords[idx].line.classList.add("now");
    const now = alongChords[idx].el.dataset.chord, nxt = alongChords[idx + 1] ? alongChords[idx + 1].el.dataset.chord : null;
    const shownNow = transpose(now, shift(), accidentalsFlat(now));
    alongBox.replaceChildren(
      h("div", h("div.lab", { style: { color: "var(--teal)" } }, t("NOW")), h("div.now", pretty(shownNow))),
      chordDiagram(shownNow, { w: 54 }),
      h("div", { style: { width: "1px", alignSelf: "stretch", background: "var(--line)" } }),
      h("div.grow", h("div.lab", { style: { color: "var(--dim)" } }, t("NEXT")), h("div.nxt", nxt ? disp(nxt) : "—")));
  }
  const onScroll = () => { updateAlong(); if (length > 0 && !playing) refreshPlayer(); };
  addEventListener("scroll", onScroll, { passive: true });

  // ── stage: pedals and keyboards turn the page ──
  const onKey = (e) => {
    if (e.target.closest && e.target.closest("input,textarea")) return;
    const fwd = ["ArrowRight", "ArrowDown", "PageDown", " ", "Enter"].includes(e.key), back = ["ArrowLeft", "ArrowUp", "PageUp"].includes(e.key);
    if (!fwd && !back) return;
    e.preventDefault();
    if (fwd) { if (scrollY >= range() - 2 && setlist) openAt(pos + 1); else scrollBy({ top: innerHeight * 0.8, behavior: "smooth" }); }
    else { if (scrollY <= 2 && setlist) openAt(pos - 1); else scrollBy({ top: -innerHeight * 0.8, behavior: "smooth" }); }
  };
  addEventListener("keydown", onKey);
  if (stage) { keepAwake.wanted = true; keepAwake(true); }

  // ── more ──
  function moreSheet() {
    sheet(song.title, (b, close) => {
      const sw = (on) => switchEl(on);
      b.append(
        !song.builtin ? action("edit", t("Edit song"), () => { close(); go("#/edit/" + encodeURIComponent(song.id)); }) : null,
        h("button.act", { onclick: (e) => { along = !along; D.setPref("play_along", along); e.currentTarget.querySelector(".switch").classList.toggle("on", along); lastNow = -2; updateAlong(); } }, icon("wave"), h("span", t("Play-along")), sw(along)),
        hasLatin(song.body) ? h("button.act", { onclick: (e) => { si = !si; e.currentTarget.querySelector(".switch").classList.toggle("on", si); render(); } }, icon("lang"), h("span", t("Words in Sinhala letters")), sw(si)) : null,
        hasLatin(song.body) && !song.builtin ? action("edit", t("Edit in Sinhala letters"), () => { close(); go("#/edit/" + encodeURIComponent(song.id) + "?si=1"); }) : null,
        h("button.act", { onclick: (e) => { typed = !typed; D.setPref("as_typed", typed); e.currentTarget.querySelector(".switch").classList.toggle("on", typed); render(); } }, icon("paste"), h("span", t("As typed")), sw(typed)),
        h("div.act", icon("info"), h("span", t("Text size")), h("span.row", { style: { marginLeft: "auto" } },
          h("button.chip", { onclick: () => { size = Math.max(13, size - 1); D.setPref("lyric_size", size); render(); } }, "A−"),
          h("button.chip", { onclick: () => { size = Math.min(34, size + 1); D.setPref("lyric_size", size); render(); } }, "A+"))),
        action("list", t("Add to a setlist"), () => { close(); addToSetlist(song.id); }),
        action("share", t("Share song"), () => { close(); shareSongSheet(song); }),
        !song.builtin ? action("trash", t("Delete song"), () => { close(); confirmSheet(t("Delete song?"), song.title, t("Delete"), () => { D.deleteSong(song.id); toast(t("Deleted")); go("#/songs"); }, true); }) : null);
    });
  }

  render();
  refreshPlayer();
  requestAnimationFrame(() => {
    const f = D.scrollPos(song.id);
    if (f > 0.02 && f < 0.98 && !ctx.fromStart) scrollTo(0, f * range());
    updateAlong();
  });

  teardown = () => {
    stop();
    metro.stop();
    removeEventListener("scroll", onScroll);
    removeEventListener("keydown", onKey);
    player.remove();
    D.setScrollPos(song.id, scrollY / range());
    document.body.classList.remove("stage");
    keepAwake.wanted = false; keepAwake(false);
  };
}

export function shareSongSheet(song) {
  sheet(t("Share song"), (b, close) => {
    b.append(
      action("file", t("Send as a FretFinder file"), async () => { close(); await saveFile(song.title.replace(/[^\p{L}\p{N} ._-]/gu, "") + ".fretfinder.json", D.shareFile("song", song.title, [song])); }, t("opens in either app")),
      action("paste", t("Copy as text"), async () => {
        close();
        const text = "♪ " + song.title + (song.artist ? " — " + song.artist : "") + "\n\n" + song.body.trim() + "\n\n— Shared from UDCORP FretFinder";
        try { if (navigator.share) await navigator.share({ text }); else { await navigator.clipboard.writeText(text); toast(t("Copied")); } } catch { /* cancelled */ }
      }));
  });
}

export function addToSetlist(songId) {
  sheet(t("Add to a setlist"), (b, close) => {
    const sets = D.setlists();
    b.append(action("plus", t("New setlist"), () => { close(); promptSheet(t("New setlist"), t("Name"), "", t("Create"), (name) => { D.saveSetlist({ id: "set" + Date.now(), name, songs: [songId] }); toast(t("Added to") + " " + name); }); }));
    for (const s of sets) b.append(action("list", s.name, () => {
      if (!s.songs.includes(songId)) s.songs.push(songId);
      D.saveSetlist(s); close(); toast(t("Added to") + " " + s.name);
    }, s.songs.includes(songId) ? "✓" : s.songs.length + ""));
  });
}

// ════════════════════════ editing ════════════════════════

export function renderEdit(app, id, opts = {}) {
  document.body.classList.add("no-nav");
  const song = id === "new" ? null : D.findSong(id);
  const pre = id === "new" ? pending : null;
  pending = null;
  const title = h("input.input", { value: song ? song.title : pre ? pre.title : "", placeholder: t("Song title"), autocapitalize: "words", "aria-label": t("Title") });
  const artist = h("input.input", { value: song ? song.artist : pre ? pre.artist : "", placeholder: t("Artist (optional)"), autocapitalize: "words", "aria-label": t("Artist") });
  const text = h("textarea.input", { spellcheck: "false", autocapitalize: "off", autocomplete: "off", "aria-label": t("Chords and words"),
    placeholder: "[Verse 1]\nG          D\nsanda eliye mal pipila\nEm            C\nhitha nidi naha oba nisa //" }, song ? song.body : pre ? pre.body : "");
  let beforeSi = null, afterSi = null;
  const siText = h("span.small.grow");
  const siBtn = h("button.pill");
  const siBar = h("div.card.row", { style: { marginTop: "12px", padding: "10px 12px", background: "#1C1522", borderColor: "#5A2F46" } }, siText, siBtn);
  const refreshSi = () => {
    const can = hasLatin(text.value);
    if (afterSi != null) { siText.textContent = t("Words in Sinhala letters. Fix any word: FretFinder learns it."); siBtn.textContent = t("Undo"); siBar.style.display = "flex"; }
    else { siText.textContent = t("Singlish words? Show them in Sinhala letters."); siBtn.textContent = t("Convert"); siBar.style.display = can ? "flex" : "none"; }
  };
  const convertNow = () => { beforeSi = text.value; afterSi = convertSheet(text.value); text.value = afterSi; refreshSi(); };
  siBtn.addEventListener("click", () => {
    if (afterSi != null) {
      const undo = () => { text.value = beforeSi; beforeSi = afterSi = null; refreshSi(); };
      if (text.value !== afterSi) confirmSheet(t("Undo the change?"), t("Your edits since converting will be lost."), t("Undo"), undo); else undo();
    } else convertNow();
  });
  text.addEventListener("input", refreshSi);
  const save = () => {
    if (!text.value.trim()) { toast(t("Add the chords and words first.")); return; }
    if (afterSi != null && text.value !== afterSi) {
      const fixes = corrections(beforeSi, afterSi, text.value);
      if (fixes.length) D.learnWords(fixes);
    }
    const sid = D.saveSong(song && !song.builtin ? song.id : null, title.value || t("Untitled"), artist.value, text.value);
    toast(t("Saved"));
    go("#/song/" + encodeURIComponent(sid), true);
  };
  app.append(
    h("div.top", iconBtn("back", t("Cancel"), () => history.back()), h("h1", song ? t("Edit song") : t("New song")), h("button.pill.primary", { onclick: save }, t("Save"))),
    h("label.field", h("span", t("Title")), title), h("label.field", h("span", t("Artist")), artist),
    siBar,
    h("label.field", h("span", t("Chords and words")), text),
    h("div.card", { style: { marginTop: "12px" } }, h("b", t("How to type it")),
      h("ul.small.muted", { style: { margin: "6px 0 0", paddingLeft: "18px" } },
        h("li", t("Put chords on their own line, right above the word. Spaces are kept exactly.")),
        h("li", t("Labels in brackets, like [Chorus], become jump buttons.")),
        h("li", t("// at the end of a line means play it twice.")),
        h("li", t("Or put chords inside the words: [Am]Hello [C]there.")))),
    song && !song.builtin ? h("button.pill.danger.block", { style: { marginTop: "14px" }, onclick: () => confirmSheet(t("Delete song?"), song.title, t("Delete"), () => { D.deleteSong(song.id); go("#/songs", true); }, true) }, icon("trash"), t("Delete song")) : null);
  refreshSi();
  if (opts.si && hasLatin(text.value)) convertNow();
  if (!song && !pre) setTimeout(() => title.focus(), 60);
}
