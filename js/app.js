// App shell: routing, bottom bar, Home, settings and backups.
import * as D from "./data.js";
import { songChords, pretty } from "./music.js";
import { h, t, icon, iconBtn, sheet, action, switchEl, toast, saveFile, pickFile, seg } from "./ui.js";
import { renderSongs, renderSong, renderEdit, leaveSong, importFile, addSongSheet } from "./songs.js";
import { renderSetlists, renderSetlist } from "./setlists.js";
import { renderTuner, leaveTuner } from "./tuner.js";
import { renderFretboard, leaveFretboard } from "./fretboard.js";
import { renderPractice, leavePractice } from "./practice.js";
import { audio } from "./audio.js";
import { renderListen, leaveListen } from "./listen.js";
import { keySheet, getKey } from "./cloud.js";

const app = document.getElementById("app");
const nav = document.getElementById("nav");

export function go(hash, replace) {
  if (replace) history.replaceState(null, "", hash); else history.pushState(null, "", hash);
  route(true);
}

export function setNav(which) {
  nav.replaceChildren(...[["home", "#/", "home", "Home"], ["songs", "#/songs", "songs", "Songs"], ["setlists", "#/setlists", "list", "Setlists"], ["tuner", "#/tuner", "tuner", "Tuner"]]
    .map(([k, href, ic, label]) => h("a" + (k === which ? ".on" : ""), { href, "aria-current": k === which ? "page" : null }, icon(ic), t(label))));
}

let routed = "";
function route(force) {
  if (force !== true && location.href === routed) return;   // browsers can fire both popstate and hashchange
  routed = location.href;
  leaveSong(); leaveTuner(); leaveFretboard(); leavePractice(); leaveListen();
  document.getElementById("sheet-root").replaceChildren();
  document.body.classList.remove("no-nav", "stage");
  app.replaceChildren();
  const [path, query] = (location.hash.slice(1) || "/").split("?");
  const q = new URLSearchParams(query || "");
  const parts = path.split("/").filter(Boolean).map(decodeURIComponent);
  scrollTo(0, 0);
  switch (parts[0]) {
    case "songs": renderSongs(app); break;
    case "song": renderSong(app, parts[1], { setlist: q.get("set"), stage: q.get("stage") === "1", fromStart: q.get("top") === "1" }); break;
    case "edit": renderEdit(app, parts[1], { si: q.get("si") === "1" }); break;
    case "setlists": renderSetlists(app); break;
    case "setlist": renderSetlist(app, parts[1]); break;
    case "tuner": renderTuner(app); break;
    case "fretboard": renderFretboard(app); break;
    case "practice": renderPractice(app); break;
    case "listen": renderListen(app); break;
    default: renderHome(app);
  }
}
addEventListener("popstate", () => route());
addEventListener("hashchange", () => route());

// ════════════════════════ Home ════════════════════════

function greeting() {
  const hr = new Date().getHours();
  return hr < 12 ? t("GOOD MORNING") : hr < 17 ? t("GOOD AFTERNOON") : t("GOOD EVENING");
}

function tileIcon(name, color, bg) {
  const i = icon(name);
  i.style.stroke = color;
  return h("span.ico", { style: { background: bg } }, i);
}

function renderHome(root) {
  setNav("home");
  const last = D.findSong(D.pref("last_song", "")) || D.allSongs()[0];
  const n = D.saved().length;
  root.append(h("div.top",
    h("div.grow", h("div.overline", "UDCORP · " + greeting()), h("div.wordmark", "Fret", h("b", "Finder"))),
    iconBtn("search", t("Search"), () => go("#/songs")),
    iconBtn("gear", t("Settings"), settingsSheet)));

  if (last) {
    const chords = songChords(last.body).slice(0, 6);
    const pct = Math.round(D.scrollPos(last.id) * 100);
    root.append(h("div.hero", { role: "button", tabindex: "0", onclick: () => go("#/song/" + encodeURIComponent(last.id)) },
      h("div.overline", { style: { color: "#9FB3E8" } }, D.pref("last_song", "") ? t("CONTINUE") : t("TRY A SONG")),
      h("div.title", { style: { marginTop: "4px", paddingRight: "64px" } }, last.title),
      h("div.meta", [last.artist, pct > 2 ? pct + "% " + t("through") : ""].filter(Boolean).join(" · ")),
      h("div.chords", chords.map((c) => h("span", pretty(c)))),
      h("div.progress", h("div", { style: { width: Math.max(2, pct) + "%" } })),
      h("span.play-fab", { "aria-hidden": "true" }, icon("play"))));
  }

  root.append(h("div.bento",
    h("button.tile.big", { onclick: () => go("#/songs") }, h("div.count", n), h("div", h("div.name", t("Songs")), h("div.hint", D.setlists().length + " " + t("setlists") + " · " + t("add, search, play")))),
    h("button.tile", { onclick: () => go("#/tuner"), style: { background: "#13302F", borderColor: "#24524C" } }, tileIcon("tuner", "#4CC4B2", "#0F4A44"), h("div", h("div.name", t("Tuner")), h("div.hint", t("Tune up")))),
    h("button.tile", { onclick: () => go("#/practice"), style: { background: "#2A1C26", borderColor: "#4A2B3B" } }, tileIcon("target", "#EA86AD", "#4A2238"), h("div", h("div.name", t("Practice")), h("div.hint", t("Scales, notes, chords")))),
    h("button.tile", { onclick: () => go("#/fretboard"), style: { background: "#1E2040", borderColor: "#33386A" } }, tileIcon("grid", "#8E97F2", "#2C3170"), h("div", h("div.name", t("Fretboard")), h("div.hint", t("Find notes")))),
    h("button.tile", { onclick: () => go("#/listen"), style: { background: "#152842", borderColor: "#24446E" } }, tileIcon("mic", "#78ADE3", "#1E3D66"), h("div", h("div.name", t("Listen")), h("div.hint", t("Song → chords")))),
    h("button.tile", { onclick: () => go("#/setlists"), style: { background: "#1C2236", borderColor: "#2E3754" } }, tileIcon("list", "#C9CEDA", "#2A3150"), h("div", h("div.name", t("Setlists")), h("div.hint", t("Stage mode"))))));

  const rec = D.recent().map(D.findSong).filter(Boolean).slice(0, 5);
  if (rec.length) {
    root.append(h("div.section-title", t("Recent")), h("div.list", rec.map((s) => h("button.item", { onclick: () => go("#/song/" + encodeURIComponent(s.id)) },
      h("span.grow", h("div.t", s.title), h("div.s", s.artist || "")), h("span.small.muted", songChords(s.body)[0] || "")))));
  } else {
    root.append(h("div.card", { style: { marginTop: "14px" } }, h("b", t("Add your first song")), h("p.small.muted", t("Paste a song with chords, or open a text, Word or FretFinder file. Your songs stay on this phone.")),
      h("button.pill.primary", { onclick: addSongSheet }, icon("plus"), t("Add a song"))));
  }

  // iPhone: how to put it on the Home Screen
  const ios = /iphone|ipad|ipod/i.test(navigator.userAgent) || (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1);
  const standalone = navigator.standalone || matchMedia("(display-mode: standalone)").matches;
  if (!standalone && !D.pref("hide_install", false)) {
    root.append(h("div.install", icon("download"),
      h("div.grow", h("b", t("Install FretFinder")), h("div", ios ? t("In Safari, tap Share, then Add to Home Screen. It then opens like an app and works offline.") : t("Use your browser's menu: Install app or Add to Home screen."))),
      h("button.icon-btn", { "aria-label": t("Hide"), style: { width: "34px", height: "34px" }, onclick: (e) => { D.setPref("hide_install", true); e.currentTarget.parentElement.remove(); } }, "×")));
  }
  backupReminder(root);
}

function backupReminder(root) {
  const changed = D.lastChange(), backed = D.lastBackup();
  if (D.saved().length >= 3 && changed > backed && Date.now() - backed > 14 * 864e5) {
    root.append(h("div.card.row", { style: { marginTop: "12px", borderColor: "#5E4720" } },
      h("div.grow", h("b", t("Back up your songs")), h("div.small.muted", t("They live only on this phone. Save a backup file to Files or iCloud Drive."))),
      h("button.pill.primary", { onclick: backupNow }, t("Back up"))));
  }
}

// ════════════════════════ settings ════════════════════════

async function backupNow() {
  const ok = await saveFile(D.backupName(), D.backupJson());
  if (ok) { D.markBackedUp(); toast(t("Backup saved")); }
}

function settingsSheet() {
  sheet(t("Settings"), (b, close) => {
    const lang = D.pref("lang", "en"), acc = D.pref("accidentals", "auto"), si = D.pref("lyrics_si", false);
    b.append(
      h("div.overline", { style: { margin: "6px 0 6px" } }, t("App language")),
      seg(["English", "සිංහල"], lang === "si" ? 1 : 0, (i) => { D.setPref("lang", i ? "si" : "en"); close(); route(true); }),
      h("div.overline", { style: { margin: "14px 0 6px" } }, t("Sharps or flats")),
      seg([t("As written"), "♯", "♭"], acc === "sharps" ? 1 : acc === "flats" ? 2 : 0, (i) => D.setPref("accidentals", ["auto", "sharps", "flats"][i])),
      h("div.overline", { style: { margin: "14px 0 6px" } }, t("Song words")),
      seg([t("English letters"), t("Sinhala letters")], si ? 1 : 0, (i) => D.setPref("lyrics_si", i === 1)),
      h("div.overline", { style: { margin: "18px 0 2px" } }, t("Your songs")),
      action("download", t("Back up now"), () => { close(); backupNow(); }, t("save a file")),
      action("upload", t("Restore or open a file"), async () => { close(); const f = await pickFile(".json,.txt,.docx,application/json,text/plain"); if (f) importFile(f); }, t("backup, song or chord book")),
      h("p.small.muted", t("Backups work in both directions: a backup from the Android app opens here, and this one opens there.")),
      h("div.overline", { style: { margin: "14px 0 2px" } }, t("Scanning and words")),
      action("qr", t("Google Cloud key"), () => { close(); keySheet(); }, getKey() ? t("set") + " ✓" : t("not set")),
      h("div.overline", { style: { margin: "14px 0 2px" } }, t("About")),
      h("p.small.muted", "UDCORP FretFinder · " + t("web version") + " 3.2 · " + t("Questions?") + " ", h("a", { href: "mailto:udcorplk@gmail.com" }, "udcorplk@gmail.com")));
  });
}

// ════════════════════════ start ════════════════════════

// iPhone starts audio only after a tap: unlock on the first one anywhere
addEventListener("pointerdown", () => audio(), { once: true, capture: true });
if (navigator.storage && navigator.storage.persist) navigator.storage.persist().catch(() => {});
if ("serviceWorker" in navigator && location.protocol !== "file:") navigator.serviceWorker.register("sw.js").catch(() => {});
document.documentElement.lang = D.pref("lang", "en") === "si" ? "si" : "en";
route(true);
