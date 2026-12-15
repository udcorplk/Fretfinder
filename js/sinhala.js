// Singlish (Sinhala in English letters) → Sinhala letters. Ported from the Android app's SinhalaScript,
// with the same word list and rules, so a song converts the same way on both apps.
import { isChord, isChordLine, parse } from "./music.js";

const ZWJ = "\u200D", HAL = "\u0DCA";
const CONS = [["chh", "ඡ"], ["ndh", "ඳ"], ["ksh", "ක්ෂ"], ["th", "ත"], ["dh", "ද"], ["kh", "ඛ"], ["gh", "ඝ"], ["ch", "ච"], ["sh", "ශ"], ["bh", "භ"], ["ph", "ඵ"], ["nd", "ඳ"], ["ng", "ඟ"], ["mb", "ඹ"], ["ny", "ඤ"], ["gn", "ඥ"], ["k", "ක"], ["g", "ග"], ["c", "ක"], ["j", "ජ"], ["t", "ට"], ["d", "ද"], ["n", "න"], ["p", "ප"], ["b", "බ"], ["m", "ම"], ["y", "ය"], ["r", "ර"], ["l", "ල"], ["w", "ව"], ["v", "ව"], ["s", "ස"], ["h", "හ"], ["f", "ෆ"], ["z", "ස"], ["q", "ක"], ["x", "ක්ස"]];
const VOW = [["aae", "ඈ", "ෑ"], ["aa", "ආ", "ා"], ["ae", "ඇ", "ැ"], ["ai", "ඓ", "ෛ"], ["au", "ඖ", "ෞ"], ["ii", "ඊ", "ී"], ["ee", "ඊ", "ී"], ["ea", "ඇ", "ැ"], ["uu", "ඌ", "ූ"], ["oo", "ඌ", "ූ"], ["a", "අ", ""], ["i", "ඉ", "ි"], ["u", "උ", "ු"], ["e", "එ", "ෙ"], ["o", "ඔ", "ො"]];
const R_CLUSTER = new Set(["k", "g", "t", "d", "th", "dh", "p", "b", "bh", "ph", "kh", "gh", "s", "sh", "ch", "j", "f", "c", "v"]);
const Y_CLUSTER = new Set(["k", "g", "t", "d", "th", "dh", "p", "b", "bh", "m", "l", "s", "sh", "v", "w", "h", "j", "ch", "kh"]);
const KEEP = new Set(["version", "key", "time", "capo", "tempo", "bpm", "intro", "outro", "chorus", "verse", "bridge", "solo", "interlude", "inter", "repeat", "music", "lyrics", "melody", "tuning", "standard", "original", "feat", "ft", "remake", "live", "cover", "medley", "nonstop", "strum", "strumming", "chords", "chord", "guitar", "instrumental", "coda", "riff", "fade", "pre", "by", "hook", "ending", "end", "nc", "pattern", "various", "artist", "artists", "band", "karaoke", "acoustic", "unplugged", "calypso", "official", "video", "audio", "lyric", "song", "songs", "hindi", "english", "sinhala", "tamil", "wikipedia", "rap", "baila", "you", "your", "what", "door", "nurse", "love", "baby", "yeah", "the", "and", "darling", "honey", "girl", "boy", "taxi", "dance", "ok", "okay", "hello", "bye", "happy", "birthday", "oh", "hey", "my", "i", "sweet", "heart", "fret", "pizza", "fashion", "last", "hmm", "mmm", "mmmm", "ooh", "aah", "ahh", "ohh", "uh", "la", "lala", "lalala"]);
const HINDI = new Set(["tum", "hai", "hain", "mera", "meri", "mere", "tera", "teri", "tere", "dil", "zindagi", "kyun", "kyunki", "mujhe", "tujhe", "tujhse", "pyaar", "pyar", "sanam", "nahi", "nahin", "kya", "kaisa", "hum", "saath", "saans", "waqt", "dard", "aashiqui", "toh", "sabhi", "jeete", "ghamon", "roz", "naam", "karta", "karti", "hoon", "bin", "ishq", "jaana", "jaan", "yaar", "bas", "tumhi", "chain", "aankhon", "raat", "baat", "kabhi", "phir", "abhi"]);
const PREFIX = new Set(["pili", "kalu"]);
const SHORT_ALA = new Set(["vishala", "visala", "mangala", "sithala", "komala", "kamala", "kulamala", "thumpala", "kiwala", "kokila"]);
const DICT_LIST = ["asoka", "අශෝක", "soka", "ශෝක", "shoka", "ශෝක", "sokaya", "ශෝකය", "shokaya", "ශෝකය", "sokayen", "ශෝකයෙන්", "loke", "ලෝකේ", "lokaya", "ලෝකය", "lokaye", "ලෝකයේ", "lokayata", "ලෝකයට", "adara", "ආදර", "adaraya", "ආදරය", "adarayak", "ආදරයක්", "adarayata", "ආදරයට", "adaren", "ආදරෙන්", "adarei", "ආදරෙයි", "adarey", "ආදරේ", "adare", "ආදරේ", "adaraye", "ආදරයේ", "prema", "ප්‍රේම", "premaya", "ප්‍රේමය", "premayak", "ප්‍රේමයක්", "premaye", "ප්‍රේමයේ", "numba", "නුඹ", "nuba", "නුඹ", "numbe", "නුඹේ", "nube", "නුඹේ", "numbata", "නුඹට", "nubata", "නුඹට", "langa", "ළඟ", "langata", "ළඟට", "lagata", "ළඟට", "langin", "ළඟින්", "rala", "රළ", "ralu", "රළ", "sansare", "සංසාරේ", "sansaraya", "සංසාරය", "samsare", "සංසාරේ", "mawa", "මාව", "mawath", "මාවත්", "mata", "මට", "matath", "මටත්", "sinawa", "සිනාව", "sinawe", "සිනාවේ", "sinaha", "සිනහ", "kumariye", "කුමාරියේ", "kumariya", "කුමාරිය", "ahasa", "අහස", "ahase", "අහසේ", "tharu", "තරු", "hada", "හද", "hade", "හදේ", "muhuda", "මුහුද", "muhude", "මුහුදේ", "wassa", "වැස්ස", "wahi", "වැහි", "diya", "දිය", "himi", "හිමි", "dura", "දුර", "hari", "හරි", "tharam", "තරම්", "yanna", "යන්න", "kohe", "කොහේ", "mokada", "මොකද", "hoda", "හොඳ", "honda", "හොඳ", "bohoma", "බොහොම", "bohomayak", "බොහොමයක්", "dakala", "දැකලා", "dakka", "දැක්කා", "dakinna", "දකින්න", "kiyala", "කියලා", "wela", "වෙලා", "inne", "ඉන්නේ", "enne", "එන්නේ", "yanne", "යන්නේ", "denne", "දෙන්නේ", "kiyanne", "කියන්නේ", "nae", "නෑ", "na", "නෑ", "neha", "නැහැ", "nehe", "නැහැ", "ne", "නේ", "me", "මේ", "e", "ඒ", "oyage", "ඔයාගේ", "oya", "ඔයා", "oyata", "ඔයාට", "oyath", "ඔයාත්", "magen", "මගෙන්", "mage", "මගේ", "ape", "අපේ", "obe", "ඔබේ", "obata", "ඔබට", "obage", "ඔබගේ", "sanda", "සඳ", "sandai", "සඳයි", "sande", "සඳේ", "gee", "ගී", "geeya", "ගීය", "geetha", "ගීත", "geethaya", "ගීතය", "geethe", "ගීතේ", "jeewithe", "ජීවිතේ", "jeewithaya", "ජීවිතය", "jeewithayata", "ජීවිතයට", "jiwithe", "ජීවිතේ", "sihina", "සිහින", "sihine", "සිහිනේ", "sihinayak", "සිහිනයක්", "sihinen", "සිහිනෙන්", "mal", "මල්", "male", "මලේ", "malak", "මලක්", "pem", "පෙම්", "pema", "පෙම", "sri", "ශ්‍රී", "shri", "ශ්‍රී", "lanka", "ලංකා", "lankawe", "ලංකාවේ", "kolaba", "කොළඹ", "kolabata", "කොළඹට", "kolamba", "කොළඹ", "yali", "යළි", "mulu", "මුළු", "kalu", "කළු", "walalu", "වළලු", "yalu", "යාළු", "yaluwa", "යාළුවා", "yaluwo", "යාළුවෝ", "sulaga", "සුළඟ", "sulanga", "සුළඟ", "thanakola", "තණකොළ", "kola", "කොළ", "lande", "ළඳේ", "landa", "ළඳ", "landune", "ළඳුනේ", "pela", "පෙළ", "muhuna", "මුහුණ", "muhune", "මුහුණේ", "muhunata", "මුහුණට", "pana", "පණ", "pane", "පණේ", "pamanai", "පමණයි", "pamanak", "පමණක්", "pamana", "පමණ", "guna", "ගුණ", "gunawath", "ගුණවත්", "iranama", "ඉරණම", "iranam", "ඉරණම්", "udarata", "උඩරට", "udin", "උඩින්", "uda", "උඩ", "egoda", "එගොඩ", "ida", "ඉඩ", "dandu", "දඬු", "nathi", "නැති", "nethi", "නැති", "nathe", "නැතේ", "natha", "නැත", "nathuwa", "නැතුව", "nathiwa", "නැතිව", "weli", "වැලි", "age", "ඇගේ", "as", "ඇස්", "meda", "මැද", "kele", "කැලේ", "heti", "හැටි", "hati", "හැටි", "beri", "බැරි", "bandi", "බැඳි", "benda", "බැඳ", "watuna", "වැටුණා", "wahipoda", "වැහිපොද", "awidina", "ඇවිදින", "awidinne", "ඇවිදින්නේ", "dekala", "දැකලා", "dan", "දැන්", "den", "දැන්", "kumari", "කුමාරි", "kumariye", "කුමාරියේ", "wedana", "වේදනා", "wedanawa", "වේදනාව", "nona", "නෝනා", "epa", "එපා", "eda", "එදා", "awe", "ආවේ", "aye", "ආයේ", "ai", "ඇයි", "sina", "සිනා", "soya", "සොයා", "naa", "නෑ", "baa", "බෑ", "ra", "රෑ", "raa", "රෑ", "ko", "කෝ", "ho", "හෝ", "man", "මං", "nisa", "නිසා", "neda", "නේද", "naha", "නැහැ", "kohedo", "කොහේදෝ", "mei", "මී", "rosa", "රෝස", "sheela", "ශීලා", "asa", "ආසා", "aasha", "ආශා", "dala", "දාලා", "keewa", "කීවා", "kiwwa", "කිව්වා", "karaya", "කාරයා", "manike", "මැණිකේ", "menike", "මැණිකේ", "menikela", "මැණිකේලා", "manikela", "මැණිකේලා", "manika", "මැණික", "welawa", "වෙලාව", "welawe", "වෙලාවේ", "lalana", "ලලනා", "lalanawak", "ලලනාවක්", "manaliye", "මනාලියේ", "mithraya", "මිත්‍රයා", "sagaraya", "සාගරය", "sagare", "සාගරේ", "vishala", "විශාල", "visala", "විශාල", "thushara", "තුෂාර", "pushpitha", "පුෂ්පිත", "prarthana", "ප්‍රාර්ථනා", "rejina", "රැජින", "rejini", "රැජිනි", "rejiniye", "රැජිනියේ", "aadaraey", "ආදරේ", "ea", "ඒ", "tibena", "තිබෙන", "sansara", "සංසාර", "sansaara", "සංසාර", "sinhala", "සිංහල", "hansa", "හංස", "maga", "මඟ", "mage", "මගේ", "sundari", "සුන්දරී", "sundara", "සුන්දර", "sundaraya", "සුන්දරය", "mandire", "මන්දිරේ", "mandiraya", "මන්දිරය", "chandra", "චන්ද්‍ර", "nandana", "නන්දන", "ananda", "ආනන්ද", "indra", "ඉන්ද්‍ර", "kopa", "කෝප", "sithala", "සීතල", "winoda", "විනෝද", "andakara", "අඳකාර", "bhayanaka", "භයානක", "kakiri", "කැකිරි", "kirana", "කිරණ", "tharuna", "තරුණ", "sagara", "සාගර", "aadara", "ආදර", "gihilla", "ගිහිල්ලා", "sinha", "සිංහ", "wetuna", "වැටුණා", "wetune", "වැටුණේ", "watune", "වැටුණේ", "awilla", "ඇවිල්ලා", "wetila", "වැටිලා", "aruna", "අරුණ", "pili", "පිළි"];
const DICT = new Map();
for (let i = 0; i + 1 < DICT_LIST.length; i += 2) DICT.set(DICT_LIST[i], DICT_LIST[i + 1]);

const WORD_SRC = "[A-Za-z]+", TOKEN_SRC = "[^\\s|]+";
const INFO = /\b(key|time|capo|tempo|bpm|tuning)\s*:/i;
const REPEAT = /^\(?(?:[xX×]\d+|\d+[xX×])\)?[.,:;!]*$/;

let learned = new Map();
/** Words the person corrected (Singlish → their Sinhala). */
export function setLearned(obj) { learned = new Map(Object.entries(obj || {})); }

export function looksHindi(text) {
  let all = 0, hi = 0;
  for (const m of text.matchAll(new RegExp(WORD_SRC, "g"))) { all++; if (HINDI.has(m[0].toLowerCase())) hi++; }
  return hi >= 6 && hi * 100 >= all * 8;
}

export const hasLatin = (text) => /[A-Za-z]/.test(text);
export const fromSinglish = (text) => convert(text, null);

// Java float rounding, so syllable mapping matches the Android app exactly
const jround = (x) => Math.floor(Math.fround(Math.fround(x) + 0.5));
const spread = (k, len, n) => jround(Math.fround(Math.fround(k * len) / n));

function match(table, s, at) {
  for (const e of table) if (s.startsWith(e[0], at)) return e;
  return null;
}

function syllableStart(s, i) {
  i = Math.max(0, Math.min(i, s.length));
  while (i > 0 && i < s.length) {
    const c = s.charCodeAt(i);
    if ((c >= 0x0dca && c <= 0x0ddf) || c === 0x0df2 || c === 0x0df3 || c === 0x200d || c === 0x0d82 || c === 0x0d83) i--;
    else if (i > 0 && s.charCodeAt(i - 1) === 0x200d) i--;
    else break;
  }
  return i;
}

const isUpper = (ch) => ch !== ch.toLowerCase() && ch === ch.toUpperCase();

export function convert(text, map) {
  let out = "";
  let last = 0;
  const copy = (from, to) => { for (let i = from; i < to; i++) { if (map) map[i] = out.length; out += text[i]; } };
  for (const t of text.matchAll(new RegExp(TOKEN_SRC, "g"))) {
    const start = t.index, end = start + t[0].length, tok = t[0];
    copy(last, start);
    const core = tok.replace(/^[(\["'“‘]+|[)\]"'”’.,:;!?]+$/g, "");
    const keep = !core || (isUpper(core[0]) && isChord(core)) || REPEAT.test(tok) || isChordLine(tok) || KEEP.has(core.toLowerCase());
    if (keep) copy(start, end);
    else {
      let l2 = 0;
      for (const w of tok.matchAll(new RegExp(WORD_SRC, "g"))) {
        copy(start + l2, start + w.index);
        const sub = new Array(w[0].length + 1).fill(0);
        const base = out.length;
        out += word(w[0], sub);
        if (map) for (let k = 0; k < w[0].length; k++) map[start + w.index + k] = base + sub[k];
        l2 = w.index + w[0].length;
      }
      copy(start + l2, end);
    }
    last = end;
  }
  copy(last, text.length);
  if (map) map[text.length] = out.length;
  return out;
}

export function word(w, m = null) {
  const lw = w.toLowerCase();
  let known = learned.get(lw);
  if (known == null) known = DICT.get(lw);
  if (known != null) {
    if (m) {
      for (let k = 0; k < w.length; k++) m[k] = syllableStart(known, spread(k, known.length, w.length));
      m[w.length] = known.length;
    }
    return known;
  }
  for (let len = Math.min(lw.length - 1, 12); len >= 4; len--) {
    const key = lw.slice(0, len), rest = lw.slice(len);
    let stem = learned.get(key);
    if (stem == null) stem = DICT.get(key);
    if (stem == null || (len < 5 && !PREFIX.has(key)) || rest.length > 8 || rest.length < 2
      || "aeiou".includes(rest[0]) || !"aiu".includes(key[len - 1])) continue;
    const sub = m ? new Array(rest.length + 1).fill(0) : null;
    let tail = word(w.slice(len), sub);
    if (rest.endsWith("o") && tail.endsWith("ො")) tail = tail.slice(0, -1) + "ෝ";
    if (m) {
      for (let k = 0; k < len; k++) m[k] = syllableStart(stem, spread(k, stem.length, len));
      for (let k = 0; k <= rest.length; k++) m[len + k] = stem.length + sub[k];
    }
    return stem + tail;
  }
  if (lw === "sri" || lw === "shri") {
    const r = "ශ්" + ZWJ + "රී";
    if (m) { m.fill(0); m[w.length] = r.length; }
    return r;
  }
  let out = "";
  let i = 0;
  const n = lw.length;
  let longA = -1, pastN = -1;
  if (/^.+nawa$/.test(lw)) longA = n - 1;
  else if (/^.+nawa(ne|da|lu|ta)$/.test(lw)) longA = n - 3;
  else {
    const syl = lw.replace(/[^aeiou]+/g, " ").trim().split(" ").length;
    if (syl >= 3 && /^.*([^aeiou](ala|ila)|aala)$/.test(lw) && !SHORT_ALA.has(lw)) longA = n - 1;
    if (syl >= 3 && /^.*[^aeiou]una$/.test(lw)) { longA = n - 1; pastN = n - 2; }
    if (syl >= 3 && /^.*[^aeiou]une$/.test(lw)) pastN = n - 2;
  }
  while (i < n) {
    const unitStart = out.length, from = i;
    const c = match(CONS, lw, i);
    if (c) {
      let letter = c[1];
      if (i > 0 && w[i] === "L" && c[0] === "l") letter = "ළ";
      if (i > 0 && w[i] === "N" && c[0] === "n") letter = "ණ";
      if (c[0] === "n" && (i === pastN || (i > 0 && lw[i - 1] === "r"))) letter = "ණ";
      let j = i + c[0].length;
      const rOk = j < n - 1 && lw[j] === "r" && R_CLUSTER.has(c[0]);
      const yOk = j < n - 1 && lw[j] === "y" && Y_CLUSTER.has(c[0]);
      if ((rOk || yOk) && match(VOW, lw, j + 1)) {
        letter = letter + HAL + ZWJ + (lw[j] === "r" ? "ර" : "ය");
        j++;
      }
      const v = match(VOW, lw, j);
      if (v) {
        let sign = v[2];
        let end = j + v[0].length;
        while (end < n && v[0].length === 2 && v[0][0] === v[0][1] && lw[end] === v[0][1]) end++;
        if (v[0] === "e" && end === n && n >= 2) sign = "ේ";
        if (v[0] === "a" && j === longA) sign = "ා";
        if (v[0] === "o" && end === n && n >= 3) sign = "ෝ";
        if (v[0] === "ai" && end === n) sign = "යි";
        if (v[0] === "au") sign = "වු";
        out += letter + sign;
        i = end;
      } else if (c[0] === "y" && j < n && lw[j] === "y" && i > 0) {
        out += letter + "ි";
        i = j;
      } else {
        out += letter + HAL;
        i = j;
      }
    } else {
      const v = match(VOW, lw, i);
      if (v) {
        let ind = v[1];
        if (v[0] === "e" && i + 1 === n && n > 1) ind = "ඒ";
        const afterVowel = i > 0 && "aeiou".includes(lw[i - 1]);
        if (afterVowel) {
          if (v[0] === "i") ind = "යි";
          else if (v[0] === "ii" || v[0] === "ee") ind = "යී";
          else if (v[0] === "u") ind = "වු";
          else if (v[0] === "uu" || v[0] === "oo") ind = "වූ";
        }
        out += ind;
        i += v[0].length;
        while (i < n && v[0].length === 2 && v[0][0] === v[0][1] && lw[i] === v[0][1]) i++;
      } else {
        out += w[i];
        i++;
      }
    }
    if (m) for (let k = from; k < i; k++) m[k] = unitStart;
  }
  if (m) m[n] = out.length;
  return out;
}

export function wordPairs(text) {
  const out = [];
  for (const t of text.matchAll(new RegExp(TOKEN_SRC, "g")))
    for (const w of t[0].matchAll(new RegExp(WORD_SRC, "g"))) {
      const g = word(w[0]);
      if (g !== w[0]) out.push([w[0].toLowerCase(), g]);
    }
  return out;
}

/** Words the person corrected after converting: [[singlish, theirSinhala], ...]. */
export function corrections(original, converted, saved) {
  const source = new Map();
  for (const [s, g] of wordPairs(original)) if (!source.has(g)) source.set(g, s);
  const out = [];
  const a = converted.split("\n"), b = saved.split("\n");
  if (a.length !== b.length) return out;
  const si = /[඀-෿‍]+/g;
  for (let i = 0; i < a.length; i++) {
    if (a[i] === b[i]) continue;
    const wa = a[i].match(si) || [], wb = b[i].match(si) || [];
    if (wa.length !== wb.length) continue;
    for (let k = 0; k < wa.length; k++) {
      if (wa[k] === wb[k]) continue;
      const src = source.get(wa[k]);
      if (src) out.push([src, wb[k]]);
    }
  }
  return out;
}

const colWidth = (s) => { let n = 0; for (let i = 0; i < s.length; i++) if (!/[\p{Mn}\p{Me}\p{Cf}]/u.test(s[i])) n++; return n; };

/** The words of a song sheet in Sinhala letters; chords stay over the same syllable. */
export function convertSheet(body) {
  if (looksHindi(body)) return body;
  let out = "";
  for (const b of parse(body)) {
    if (b.kind === "blank") { out += "\n"; continue; }
    if (b.kind === "header") { out += "[" + b.text + "]\n"; continue; }
    if (b.kind === "tab") { for (const l of b.lines) out += l + "\n"; continue; }
    if (b.chordLine != null && b.lyricLine == null) { out += b.chordLine + "\n"; continue; }
    let lyric = "";
    const chords = [], at = [];
    for (const g of b.segments) {
      if (g.chord != null) { chords.push(g.chord); at.push(lyric.length); }
      lyric += g.text;
    }
    if (!chords.length && INFO.test(lyric)) { out += lyric + "\n"; continue; }
    const map = new Array(lyric.length + 1).fill(0);
    const conv = convert(lyric, map);
    if (b.chordLine != null) {
      let cl = "";
      for (let k = 0; k < chords.length; k++) {
        const off = map[Math.min(at[k], lyric.length)];
        let col = colWidth(conv.slice(0, off));
        col = Math.max(col, cl.length === 0 ? 0 : cl.length + 1);
        cl = cl.padEnd(col, " ") + chords[k];
      }
      out += cl + "\n" + conv.replace(/\s+$/, "") + "\n";
    } else if (chords.length) {
      let line = conv;
      for (let k = chords.length - 1; k >= 0; k--) {
        const p = map[Math.min(at[k], lyric.length)];
        line = line.slice(0, p) + "[" + chords[k] + "]" + line.slice(p);
      }
      out += line + "\n";
    } else out += conv + "\n";
  }
  return out;
}
