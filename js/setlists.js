// Setlists: make, order and share them, and play them in stage mode.
import * as D from "./data.js";
import { h, t, icon, iconBtn, sheet, action, toast, confirmSheet, promptSheet, saveFile } from "./ui.js";
import { go, setNav } from "./app.js";

export function renderSetlists(app) {
  setNav("setlists");
  const sets = D.setlists();
  app.append(h("div.top", h("h1", t("Setlists")), iconBtn("plus", t("New setlist"), newSetlist)));
  if (!sets.length) {
    app.append(h("div.card", h("b", t("Plan a gig or a practice session")), h("p.muted.small", t("A setlist keeps songs in order. Stage mode shows them big, one after another, and a Bluetooth page-turner pedal or keyboard turns the page.")),
      h("button.pill.primary", { onclick: newSetlist }, icon("plus"), t("New setlist"))));
    return;
  }
  app.append(h("div.list", sets.map((s) => h("button.item", { onclick: () => go("#/setlist/" + s.id) },
    h("span.badge", { style: { background: "#1E2040", color: "var(--indigo)" } }, s.songs.length),
    h("span.grow", h("div.t", s.name), h("div.s", s.songs.map((id) => (D.findSong(id) || {}).title).filter(Boolean).slice(0, 3).join(" · ") || t("No songs yet")))))));
}

function newSetlist() {
  promptSheet(t("New setlist"), t("Name"), "", t("Create"), (name) => {
    const set = { id: "set" + Date.now(), name, songs: [] };
    D.saveSetlist(set);
    go("#/setlist/" + set.id);
    setTimeout(() => chooseSongs(set, () => go("#/setlist/" + set.id, true)), 150);
  });
}

export function renderSetlist(app, id) {
  setNav("setlists");
  const set = D.setlists().find((s) => s.id === id);
  if (!set) { app.append(h("div.empty", t("This setlist isn't here any more."))); return; }
  const songs = set.songs.map((sid) => D.findSong(sid)).filter(Boolean);
  const redraw = () => go("#/setlist/" + id, true);
  app.append(
    h("div.top", iconBtn("back", t("Back"), () => go("#/setlists")), h("div.grow", h("h1", set.name), h("div.sub", songs.length + " " + t("songs"))), iconBtn("more", t("More"), menu)),
    h("div.row", { style: { margin: "4px 0 14px" } },
      h("button.pill.primary.grow", { disabled: !songs.length, onclick: () => go("#/song/" + encodeURIComponent(songs[0].id) + "?set=" + id + "&stage=1&top=1") }, icon("stage"), t("Stage mode")),
      h("button.pill.grow", { onclick: () => chooseSongs(set, redraw) }, icon("plus"), t("Choose songs"))));
  if (!songs.length) { app.append(h("div.empty", t("No songs yet. Choose some to start."))); return; }
  app.append(h("div.list", songs.map((s, i) => h("div.item",
    h("span.badge", { style: { background: "#1E2040", color: "var(--indigo)" } }, i + 1),
    h("button.grow", { style: { textAlign: "left", minHeight: "44px" }, onclick: () => go("#/song/" + encodeURIComponent(s.id) + "?set=" + id) }, h("div.t", s.title), h("div.s", s.artist || "")),
    h("button.icon-btn", { "aria-label": t("Move up"), disabled: i === 0, style: { opacity: i === 0 ? 0.3 : 1 }, onclick: () => move(i, -1) }, icon("up")),
    h("button.icon-btn", { "aria-label": t("Move down"), disabled: i === songs.length - 1, style: { opacity: i === songs.length - 1 ? 0.3 : 1 }, onclick: () => move(i, 1) }, icon("down"))))));

  function move(i, d) {
    const ids = songs.map((s) => s.id);
    [ids[i], ids[i + d]] = [ids[i + d], ids[i]];
    set.songs = ids; D.saveSetlist(set); redraw();
  }
  function menu() {
    sheet(set.name, (b, close) => b.append(
      action("edit", t("Rename"), () => { close(); promptSheet(t("Rename"), t("Name"), set.name, t("Save"), (n) => { set.name = n; D.saveSetlist(set); redraw(); }); }),
      action("plus", t("Choose songs"), () => { close(); chooseSongs(set, redraw); }),
      action("share", t("Share setlist"), async () => { close(); await saveFile(set.name.replace(/[^\p{L}\p{N} ._-]/gu, "") + ".fretfinder.json", D.shareFile("setlist", set.name, songs)); }, t("as a file")),
      action("trash", t("Delete setlist"), () => { close(); confirmSheet(t("Delete setlist?"), t("The songs stay in your library."), t("Delete"), () => { D.deleteSetlist(set.id); go("#/setlists", true); }, true); })));
  }
}

/** Search, tick and done: keeps the order songs were ticked in. */
export function chooseSongs(set, done) {
  let picked = set.songs.slice();
  let onlyPicked = false;
  sheet(t("Choose songs"), (b, close) => {
    const input = h("input.input", { type: "search", placeholder: t("Search"), "aria-label": t("Search") });
    const list = h("div.list", { style: { maxHeight: "50dvh", overflowY: "auto", marginTop: "10px" } });
    const doneBtn = h("button.pill.primary.block", { style: { marginTop: "12px" }, onclick: () => { set.songs = picked; D.saveSetlist(set); close(); done && done(); } });
    const filt = h("div.seg", { style: { marginTop: "10px" } });
    const draw = () => {
      let songs = D.searchSongs(input.value);
      if (onlyPicked) songs = picked.map((id) => D.findSong(id)).filter(Boolean);
      list.replaceChildren(...songs.map((s) => {
        const on = picked.includes(s.id);
        const tick = h("span.badge", { style: { width: "30px", height: "30px", borderRadius: "15px", background: on ? "var(--teal)" : "transparent", border: on ? "0" : "2px solid var(--line2)", color: "#052420" } }, on ? icon("check") : "");
        return h("button.item", { onclick: () => { picked = on ? picked.filter((x) => x !== s.id) : picked.concat(s.id); draw(); } }, tick, h("span.grow", h("div.t", s.title), h("div.s", s.artist || "")));
      }));
      if (!songs.length) list.append(h("div.empty", t("No songs match.")));
      doneBtn.textContent = t("Done") + " · " + picked.length;
      filt.replaceChildren(...[t("All"), t("Picked")].map((l, i) => h("button" + ((i === 1) === onlyPicked ? ".on" : ""), { onclick: () => { onlyPicked = i === 1; draw(); } }, l)));
    };
    input.addEventListener("input", draw);
    b.append(input, filt, list, doneBtn);
    draw();
  });
}
