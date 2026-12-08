/* «Шырақ» — сайт для читателя. Все данные берутся с сервера на Java через /api. */
const app = $("app");
const DAILY_GOAL_MIN = 15;
let ME = null;          // кто вошёл
let BOOKS = [];         // каталог (без текста)
let STATS = null;       // цифры для главной
let WORDS = [];         // словарь
const TEXT = new Map(); // кэш текстов книг: id -> книга с главами
const byId = id => BOOKS.find(b => b.id === id);

/* Свои значки вместо эмодзи */
const ICON = {
 home: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 11l9-7 9 7"/><path d="M5 10v10h14V10"/><path d="M10 20v-6h4v6"/></svg>`,
 books: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M4 4h4v16H4zM10 4h4v16h-4z"/><path d="M16.5 5.2l3.8-1 3.2 15.5-3.8 1z" transform="translate(-2 0)"/></svg>`,
 cards: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="6" y="3" width="14" height="16" rx="2"/><path d="M4 7v12a2 2 0 0 0 2 2h10"/><path d="M10 9h6M10 13h4"/></svg>`,
 spark: `<svg viewBox="0 0 24 24" fill="currentColor"><path d="M12 2l2.2 7.8L22 12l-7.8 2.2L12 22l-2.2-7.8L2 12l7.8-2.2z"/></svg>`,
};
/* Огонёк серии: горит, если читали дни подряд; серый, если день пропущен */
function flame(lit, size = 30) {
 const id = "fl" + Math.random().toString(36).slice(2, 7);
 return `<svg class="flm ${lit ? "lit" : ""}" width="${size}" height="${size}" viewBox="0 0 32 32" aria-hidden="true">
  <defs><linearGradient id="${id}" x1="0" y1="1" x2="0" y2="0"><stop offset="0" stop-color="${lit ? "#e0522f" : "#b9b4aa"}"/><stop offset="1" stop-color="${lit ? "#f6b13c" : "#d6d1c7"}"/></linearGradient></defs>
  <path d="M16 2c1.5 5.5 8 8.5 8 16a8 8 0 0 1-16 0c0-4 2-6.5 4-8.5 0 3 1.5 4.5 3 5-1-4 0-8.5 1-12.5z" fill="url(#${id})"/>
  <path d="M16 17c1.6 2 3 3.4 3 5.3a3 3 0 0 1-6 0c0-1.9 1.4-3.3 3-5.3z" fill="${lit ? "#fff1c9" : "#ece8df"}"/></svg>`;
}
function pct(b) { const p = b.progress; if (!p || !b.chapterCount) return 0; return Math.min(100, Math.round((p.ch + (p.pos || 0)) / b.chapterCount * 100)); }

/* ---------- вход и регистрация ---------- */
let authTab = "login";
function authPage() {
 app.innerHTML = `<div class="auth">
  <section class="auth-l">
   <a class="logo light"><span class="flame">${FLAME}</span><span>${t("brand")}</span><small>${t("tagline")}</small></a>
   <h1>${t("auth_title")}</h1><p>${t("auth_sub")}</p>
   <ul><li>${ICON.books}${t("auth_p1")}</li><li>${ICON.spark}${t("auth_p2")}</li><li>${ICON.cards}${t("auth_p3")}</li></ul>
   <div class="lamp"><div class="light"></div><div class="shade"></div><div class="stem"></div><div class="base"></div><div class="book"></div></div>
  </section>
  <section class="auth-r"><div class="auth-box">
   <div class="tools" style="justify-content:flex-end;margin-bottom:18px"><button class="pill" id="tLang">${t("lang_btn")}</button></div>
   <div class="seg tabs"><button id="tabL" class="${authTab === "login" ? "on" : ""}">${t("login")}</button><button id="tabR" class="${authTab === "register" ? "on" : ""}">${t("register")}</button></div>
   <form id="af" autocomplete="on">
    ${authTab === "register" ? `<label class="fld"><span>${t("your_name")}</span><input id="aName" required minlength="2" maxlength="80" autocomplete="name"></label>` : ""}
    <label class="fld"><span>${t("login_field")}</span><input id="aLogin" required placeholder="${t("login_ph")}" autocomplete="username"></label>
    <label class="fld"><span>${t("password")}</span><input id="aPass" type="password" required minlength="${authTab === "register" ? 6 : 1}" autocomplete="${authTab === "register" ? "new-password" : "current-password"}"></label>
    <p class="err" id="aErr" hidden></p>
    <button class="btn wide" type="submit">${t(authTab === "login" ? "do_login" : "do_register")}</button>
   </form>
  </div></section></div>`;
 $("tLang").onclick = () => { S.ui = S.ui === "ru" ? "kz" : "ru"; save(); applyTheme(); authPage(); };
 $("tabL").onclick = () => { authTab = "login"; authPage(); };
 $("tabR").onclick = () => { authTab = "register"; authPage(); };
 $("af").onsubmit = async e => {
  e.preventDefault();
  const err = $("aErr"); err.hidden = true;
  const body = { login: $("aLogin").value, password: $("aPass").value };
  if (authTab === "register") body.name = $("aName").value;
  try { ME = await api("/auth/" + authTab, { method: "POST", body }); await boot(); }
  catch (x) { err.textContent = x.message; err.hidden = false; }
 };
}

/* ---------- шапка ---------- */
function header(active) {
 const L = [["#/", "nav_home", ICON.home], ["#/lib", "nav_lib", ICON.books], ["#/words", "nav_words", ICON.cards]];
 const themeIc = {
  paper: `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M2 12h2M20 12h2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/></svg>`,
  sepia: `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M4 5a2 2 0 0 1 2-2h12v16H6a2 2 0 0 0-2 2z"/><path d="M4 21V5"/></svg>`,
  night: `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round"><path d="M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z"/></svg>` }[S.theme];
 return `<header class="top"><div class="wrap">
  <a class="logo" href="#/"><span class="flame">${FLAME}</span><span>${t("brand")}</span><small>${t("tagline")}</small></a>
  <nav class="nav">${L.map(([h, k]) => `<a href="${h}" class="${active === h ? "on" : ""}">${t(k)}</a>`).join("")}</nav>
  <div class="tools">${ME.role === "ADMIN" ? `<a class="pill admin-link" href="/admin.html">⚙ ${t("admin")}</a>` : ""}
   <button class="pill" id="tTheme" title="${t("bg")}">${themeIc}</button><button class="pill" id="tLang">${t("lang_btn")}</button>
   <button class="pill me" id="tMe" title="${t("logout")}"><span class="av">${esc((ME.name || "?")[0].toUpperCase())}</span><span class="nm">${esc(ME.name)}</span></button></div>
 </div></header>
 <nav class="mnav">${L.map(([h, k, i]) => `<a href="${h}" class="${active === h ? "on" : ""}"><span>${i}</span>${t(k)}</a>`).join("")}</nav>`;
}
function bindHeader() {
 $("tTheme").onclick = () => { S.theme = { paper: "sepia", sepia: "night", night: "paper" }[S.theme]; save(); applyTheme(); route(); };
 $("tLang").onclick = () => { S.ui = S.ui === "ru" ? "kz" : "ru"; save(); applyTheme(); route(); };
 $("tMe").onclick = () => {
  const m = modal(`<h3>${esc(ME.name)}</h3><p class="a">${esc(ME.email || fmtPhone(ME.phone))}</p>
   <div class="row" style="margin-top:18px">${ME.role === "ADMIN" ? `<a class="btn dark sm" href="/admin.html">⚙ ${t("admin")}</a>` : ""}<button class="btn ghost sm" id="lo">${t("logout")}</button></div>`, true);
  m.querySelector("#lo").onclick = async () => { await api("/auth/logout", { method: "POST" }).catch(() => {}); location.hash = "#/"; location.reload(); };
 };
}
const footer = () => `<footer><div class="wrap">${FLAME.replace("<svg", '<svg width="16" height="16" style="vertical-align:-3px"')} ${t("brand")} · Java · Spring Boot</div></footer>`;

function modal(inner, narrow) {
 const m = document.createElement("div"); m.className = "modal";
 m.innerHTML = `<div class="mbox ${narrow ? "one" : ""}"><button class="pill x" aria-label="${t("close")}">✕</button>${inner}</div>`;
 document.body.append(m);
 m.onclick = e => { if (e.target === m || e.target.closest(".x")) m.remove(); };
 return m;
}

/* ---------- главная ---------- */
function greet() { const h = new Date().getHours(); return t(h < 5 ? "night" : h < 12 ? "morning" : h < 18 ? "day" : h < 23 ? "evening" : "night"); }
function ring(v, max) {
 const r = 22, c = 2 * Math.PI * r, p = Math.min(1, v / max);
 return `<svg class="ring" viewBox="0 0 52 52"><circle cx="26" cy="26" r="${r}" fill="none" stroke="var(--line)" stroke-width="6"/><circle cx="26" cy="26" r="${r}" fill="none" stroke="var(--amber)" stroke-width="6" stroke-linecap="round" stroke-dasharray="${c}" stroke-dashoffset="${c * (1 - p)}" transform="rotate(-90 26 26)"/></svg>`;
}
function shelf(list) {
 return `<div class="shelf">${list.map(b => `<button class="bk" data-id="${b.id}">${cover(b)}
  ${b.status !== "APPROVED" ? `<span class="tag st-${b.status}">${t("st_" + b.status)}</span>` : ""}
  <span class="t">${esc(b.title)}</span><span class="a">${esc(b.author || "")}</span>
  ${pct(b) ? `<span class="bar"><i style="width:${pct(b)}%"></i></span>` : ""}</button>`).join("")}</div>`;
}
const dropZone = () => `<div class="drop" id="drop"><div class="ic">＋</div><div><b>${t("drop_title")}</b><small>${t("drop_sub")}</small></div></div>`;

async function home() {
 STATS = await api("/me/stats");
 const last = STATS.lastBookId && byId(STATS.lastBookId);
 const min = STATS.minutesToday;
 const mine = BOOKS.filter(b => b.ownerId === ME.id && b.status !== "APPROVED");
 const lib = BOOKS.filter(b => b.status === "APPROVED");
 app.innerHTML = header("#/") + `<main class="wrap">
 <section class="hero"><div class="hero-l">
  <h1>${greet()}, ${esc(ME.name.split(" ")[0])}<br><em>${S.ui === "kz" ? "шамды жағайық" : "зажжём лампу"}</em></h1>
  <p>${t("hero_sub")}</p>
  ${last ? `<div class="cont" id="cont">${cover(last)}<div style="flex:1;min-width:0"><small>${t("reading_now")}</small><b>${esc(last.title)}</b><small>${pct(last)}% ${t("progress")}</small><div class="bar"><i style="width:${pct(last)}%"></i></div></div><span class="btn sm">${t("continue")}</span></div>`
   : `<div class="cont" style="cursor:default"><div><b>${t("nothing_yet")}</b><small>${t("pick_demo")}</small></div></div>`}
 </div><div class="hero-r"><div class="lamp"><div class="light"></div><div class="shade"></div><div class="stem"></div><div class="base"></div><div class="book"></div></div></div></section>
 <section class="stats">
  <div class="stat">${ring(min, DAILY_GOAL_MIN)}<div><b>${min} ${t("min")}</b><small>${t("today")} · ${t("goal")} ${DAILY_GOAL_MIN} ${t("min")}</small></div></div>
  <div class="stat streak ${STATS.streak ? "on" : ""}"><div class="ic fire">${flame(STATS.streak > 0, 30)}</div><div><b>${STATS.streak}</b><small>${t("streak")}</small>
   <div class="week">${STATS.week.map((m, i) => `<span title="${m} ${t("min")}">${flame(m > 0, 16)}</span>`).join("")}</div></div></div>
  <div class="stat"><div class="ic">${ICON.cards}</div><div><b>${STATS.words}</b><small>${t("words_saved")}</small></div></div>
 </section>
 ${mine.length ? `<section class="sec"><div class="sec-h"><h2>${t("my_uploads")}</h2><span class="cnt">${mine.length}</span></div>${shelf(mine)}</section>` : ""}
 <section class="sec"><div class="sec-h"><h2>${t("library")}</h2><span class="cnt">${lib.length}</span><button class="btn sm sp" id="addB">＋ ${t("add_book")}</button></div>
  ${lib.length ? shelf(lib) : `<p class="empty">${t("empty_lib")}</p>`}</section>
 </main>`;
 bindHeader(); bindShelf();
 if (last) $("cont").onclick = () => location.hash = "#/read/" + last.id;
 $("addB").onclick = () => uploadDialog();
}

async function library() {
 app.innerHTML = header("#/lib") + `<main class="wrap">
 <section class="sec"><div class="sec-h"><h2>${t("nav_lib")}</h2><span class="cnt">${BOOKS.length}</span><input class="search sp" id="q" placeholder="${t("search")}" type="search"><button class="btn sm" id="addB">＋ ${t("add_book")}</button></div>
 ${dropZone()}<div id="res" style="margin-top:28px"></div></section></main>`;
 bindHeader();
 const draw = () => {
  const q = $("q").value.trim().toLowerCase();
  const list = BOOKS.filter(b => !q || (b.title + " " + (b.author || "")).toLowerCase().includes(q));
  $("res").innerHTML = list.length ? shelf(list) : `<p class="empty">—</p>`;
  bindShelf();
 };
 $("q").oninput = draw; draw();
 $("addB").onclick = () => uploadDialog();
}

function bindShelf() {
 app.querySelectorAll(".bk").forEach(el => el.onclick = () => openBook(+el.dataset.id));
 const d = $("drop"); if (d) d.onclick = () => uploadDialog();
}

/* ---------- карточка книги ---------- */
function openBook(id) {
 const b = byId(id); if (!b) return;
 const p = pct(b), mineB = b.ownerId === ME.id;
 const m = modal(`${cover(b)}<div>
  <h3>${esc(b.title)}</h3><div class="a">${esc(b.author || "")}</div>
  <div class="meta"><span>${t("langs")[b.lang] || b.lang}</span><span>${b.chapterCount} ${t("chapters")}</span><span>~${Math.max(1, Math.round(b.wordCount / 200))} ${t("min")}</span>${p ? `<span>${p}% ${t("progress")}</span>` : ""}
   ${b.status !== "APPROVED" ? `<span class="st-${b.status}">${t("st_" + b.status)}</span>` : ""}</div>
  ${b.status === "REJECTED" && b.rejectReason ? `<p class="note-bad"><b>${t("reason")}:</b> ${esc(b.rejectReason)}</p>` : ""}
  ${b.status === "PENDING" ? `<p class="note-wait">${t("up_note")}</p>` : ""}
  ${b.desc ? `<p>${esc(b.desc)}</p>` : ""}
  <div class="row"><button class="btn" id="go">${p ? t("continue") : t("start")}</button>${mineB || ME.role === "ADMIN" ? `<button class="btn ghost sm" id="cv">${t("cover_change")}</button><button class="btn ghost sm" id="del">${t("del")}</button>` : ""}</div>
 </div>`);
 m.querySelector("#go").onclick = () => { m.remove(); location.hash = "#/read/" + b.id; };
 const cvb = m.querySelector("#cv");
 if (cvb) cvb.onclick = () => pickCover(b, () => { m.querySelector(".cover").outerHTML = cover(b); route(); });
 const del = m.querySelector("#del");
 if (del) del.onclick = async () => {
  if (!del.dataset.sure) { del.dataset.sure = "1"; del.textContent = t("confirm_del"); return; }
  try { await api("/books/" + b.id, { method: "DELETE" }); BOOKS = BOOKS.filter(x => x.id !== b.id); m.remove(); toast(t("deleted")); route(); }
  catch (x) { toast(x.message); }
 };
}

/* ---------- загрузка книги (на проверку) ---------- */
/* Показывает выбранную картинку как обложку ещё до загрузки */
function coverPreview(input, box, info) {
 let url = null;
 const draw = () => { const f = input.files[0]; if (url) URL.revokeObjectURL(url); url = f ? URL.createObjectURL(f) : null; box.innerHTML = cover({ ...info(), cover: url }); };
 input.onchange = draw; draw();
}
/* Сменить обложку у своей книги (или у любой — администратору) */
function pickCover(b, done) {
 const inp = document.createElement("input"); inp.type = "file"; inp.accept = "image/jpeg,image/png,image/webp";
 inp.onchange = async () => {
  const f = inp.files[0]; if (!f) return;
  const fd = new FormData(); fd.append("cover", f);
  try { const nb = await api("/books/" + b.id + "/cover", { method: "POST", body: fd }); b.cover = nb.cover; toast(t("cover_saved")); done && done(nb); }
  catch (x) { toast(x.message); }
 };
 inp.click();
}
function uploadDialog(file) {
 const m = modal(`<h3>${t("up_title")}</h3><p class="a">${t("up_note")}</p>
  <form id="uf" class="form">
   <label class="fld"><span>${t("up_file")}</span><input type="file" id="uFile" accept=".txt,.fb2,.epub,.html,.htm" required></label>
   <label class="fld"><span>${t("up_opt_title")}</span><input id="uTitle" maxlength="250"></label>
   <label class="fld"><span>${t("up_opt_author")}</span><input id="uAuthor" maxlength="250"></label>
   <label class="fld"><span>${t("up_opt_desc")}</span><textarea id="uDesc" maxlength="2000" rows="3"></textarea></label>
   <div class="fld"><span>${t("up_cover")}</span><div class="cvpick"><div id="uCvPrev"></div><div><input type="file" id="uCover" accept="image/jpeg,image/png,image/webp"><small>${t("up_cover_hint")}</small></div></div></div>
   <p class="err" id="uErr" hidden></p>
   <button class="btn wide" type="submit" id="uGo">${ME.role === "ADMIN" ? t("add_book") : t("up_send")}</button>
  </form>`, true);
 if (file) { const dt = new DataTransfer(); dt.items.add(file); m.querySelector("#uFile").files = dt.files; }
 coverPreview(m.querySelector("#uCover"), m.querySelector("#uCvPrev"), () => ({ id: 0, title: m.querySelector("#uTitle").value || "…", author: m.querySelector("#uAuthor").value }));
 m.querySelector("#uf").onsubmit = async e => {
  e.preventDefault();
  const fd = new FormData();
  fd.append("file", m.querySelector("#uFile").files[0]);
  fd.append("title", m.querySelector("#uTitle").value);
  fd.append("author", m.querySelector("#uAuthor").value);
  fd.append("desc", m.querySelector("#uDesc").value);
  const cf = m.querySelector("#uCover").files[0]; if (cf) fd.append("cover", cf);
  const go = m.querySelector("#uGo"), err = m.querySelector("#uErr");
  go.disabled = true; go.textContent = t("up_wait"); err.hidden = true;
  try {
   const b = await api("/books/upload", { method: "POST", body: fd });
   BOOKS.unshift(b); m.remove();
   toast(b.status === "PENDING" ? t("sent_review") + ": " + b.title : t("added") + ": " + b.title);
   route();
  } catch (x) { err.textContent = x.message; err.hidden = false; go.disabled = false; go.textContent = t("up_send"); }
 };
}
let dragN = 0;
document.addEventListener("dragenter", e => { e.preventDefault(); dragN++; $("drop")?.classList.add("over"); });
document.addEventListener("dragleave", () => { if (--dragN <= 0) { dragN = 0; $("drop")?.classList.remove("over"); } });
document.addEventListener("dragover", e => e.preventDefault());
document.addEventListener("drop", e => { e.preventDefault(); dragN = 0; $("drop")?.classList.remove("over"); if (ME && e.dataTransfer.files.length) uploadDialog(e.dataTransfer.files[0]); });

/* ---------- читалка ---------- */
let RD = null; // {b, ch}
async function reader(id, chArg) {
 let b = TEXT.get(id);
 if (!b) {
  app.innerHTML = `<p class="empty wrap">${t("loading")}</p>`;
  try { b = await api("/books/" + id); TEXT.set(id, b); } catch { location.hash = "#/"; return; }
 }
 const meta = byId(id); if (meta) b.progress = meta.progress;
 const saved = b.progress || { ch: 0, pos: 0 };
 const ch = Math.max(0, Math.min(b.chapters.length - 1, chArg ?? saved.ch));
 RD = { b, ch };
 const c = b.chapters[ch], last = ch === b.chapters.length - 1;
 app.innerHTML = `<div class="rtop"><div class="in">
  <a class="pill" href="#/" title="${t("back")}">←</a>
  <div class="ttl">${esc(b.title)}<small>${ch + 1} / ${b.chapters.length}</small></div>
  <button class="pill" id="bToc" title="${t("contents")}">☰</button><button class="pill" id="bSet" title="${t("settings")}">Aa</button>
 </div><div class="rprog"><i id="prog"></i></div></div>
 <main class="page" id="page">
  ${b.status !== "APPROVED" ? `<div class="hint st-${b.status}">${t("st_" + b.status)}${b.rejectReason ? " · " + esc(b.rejectReason) : ""}</div>` : ""}
  ${S.hintOff ? "" : `<div class="hint">✦ <span>${t("tap_hint")}</span><button id="hintX">✕</button></div>`}
  <p class="ch">${b.chapters.length > 1 && !/(глава|chapter|тарау|бөлім|^[IVXLC]+\.|^§)/i.test(c.t) ? (S.ui === "kz" ? "Тарау " : "Глава ") + (ch + 1) : ""}</p>
  <h2>${esc(c.t)}</h2>
  <div class="txt ${S.font === "sans" ? "sans" : ""}" id="rb" lang="${b.lang === "kz" ? "kk" : b.lang}">${c.p.map(p => `<p>${esc(p)}</p>`).join("")}</div>
  ${last ? `<div class="endmark">✦ ${t("end")} ✦</div>` : ""}
  <div class="rnav">${ch > 0 ? `<a class="btn ghost sm" href="#/read/${b.id}/${ch - 1}">← ${t("prev")}</a>` : "<span></span>"}
   ${!last ? `<a class="btn sm" href="#/read/${b.id}/${ch + 1}">${t("next")} →</a>` : `<a class="btn dark sm" href="#/">${t("back")}</a>`}</div>
 </main>`;
 document.documentElement.style.setProperty("--fs", S.size + "px");
 if ($("hintX")) $("hintX").onclick = () => { S.hintOff = true; save(); $("hintX").parentElement.remove(); };
 $("bToc").onclick = () => drawer("toc");
 $("bSet").onclick = () => drawer("set");
 const restore = chArg == null && saved.ch === ch && saved.pos > 0.01;
 requestAnimationFrame(() => { scrollTo(0, restore ? saved.pos * (document.documentElement.scrollHeight - innerHeight) : 0); onScroll(); });
}
let progT = null;
function onScroll() {
 if (!RD) return;
 const h = document.documentElement.scrollHeight - innerHeight;
 const pos = h > 0 ? Math.min(1, scrollY / h) : 1;
 const p = { ch: RD.ch, pos };
 RD.b.progress = p; const meta = byId(RD.b.id); if (meta) meta.progress = p;
 const pr = $("prog"); if (pr) pr.style.width = ((RD.ch + pos) / RD.b.chapters.length * 100) + "%";
 const id = RD.b.id;
 clearTimeout(progT); progT = setTimeout(() => api("/progress/" + id, { method: "PUT", body: p }).catch(() => {}), 800);
}
addEventListener("scroll", onScroll, { passive: true });

function drawer(kind) {
 document.querySelector(".drawer")?.remove();
 const d = document.createElement("aside"); d.className = "drawer";
 const b = RD.b;
 if (kind === "toc") {
  d.innerHTML = `<h3>${t("contents")}<button class="pill">✕</button></h3><div class="toc">${b.chapters.map((c, i) => `<a data-i="${i}" class="${i === RD.ch ? "on" : ""}"><span>${i + 1}</span>${esc(c.t)}</a>`).join("")}</div>`;
  d.querySelectorAll(".toc a").forEach(a => a.onclick = () => { d.remove(); location.hash = "#/read/" + b.id + "/" + a.dataset.i; });
 } else {
  const sw = { paper: "#f7f1e6", sepia: "#efe3cc", night: "#141924" };
  d.innerHTML = `<h3>${t("settings")}<button class="pill">✕</button></h3>
  <div class="opt"><label>${t("size")}</label><div class="seg"><button data-s="-2">A−</button><button disabled style="opacity:.7">${S.size}</button><button data-s="2">A+</button></div></div>
  <div class="opt"><label>${t("font")}</label><div class="seg"><button data-f="serif" class="${S.font !== "sans" ? "on" : ""}" style="font-family:var(--serif)">${t("serif")}</button><button data-f="sans" class="${S.font === "sans" ? "on" : ""}">${t("sans")}</button></div></div>
  <div class="opt"><label>${t("bg")}</label><div class="seg">${["paper", "sepia", "night"].map(k => `<button data-t="${k}" class="sw ${S.theme === k ? "on" : ""}" style="background:${sw[k]};color:${k === "night" ? "#e6e1d6" : "#23252b"}">${t(k === "night" ? "nightbg" : k)}</button>`).join("")}</div></div>`;
  d.querySelectorAll("[data-s]").forEach(x => x.onclick = () => { S.size = Math.max(14, Math.min(32, S.size + +x.dataset.s)); save(); document.documentElement.style.setProperty("--fs", S.size + "px"); drawer("set"); });
  d.querySelectorAll("[data-f]").forEach(x => x.onclick = () => { S.font = x.dataset.f; save(); $("rb").classList.toggle("sans", S.font === "sans"); drawer("set"); });
  d.querySelectorAll("[data-t]").forEach(x => x.onclick = () => { S.theme = x.dataset.t; save(); applyTheme(); drawer("set"); });
 }
 d.querySelector("h3 .pill").onclick = () => d.remove();
 document.body.append(d);
}
document.addEventListener("pointerdown", e => { const d = document.querySelector(".drawer"); if (d && !d.contains(e.target) && !e.target.closest("#bToc,#bSet")) d.remove(); });

/* время чтения: раз в 30 секунд сообщаем серверу, если читатель был активен */
let lastAct = Date.now(), readSec = 0;
["scroll", "pointerdown", "keydown"].forEach(ev => addEventListener(ev, () => lastAct = Date.now(), { passive: true }));
setInterval(() => {
 if (RD && location.hash.startsWith("#/read") && !document.hidden && Date.now() - lastAct < 120000) readSec += 10;
 if (readSec >= 30) { const s = readSec; readSec = 0; api("/me/tick", { method: "POST", body: { seconds: s } }).catch(() => {}); }
}, 10000);

/* ---------- переводчик: нажатие на слово и выделение фразы ---------- */
const WCH = /[\p{L}\p{M}'’\-]/u;
function wordAt(x, y) {
 let node, off;
 if (document.caretPositionFromPoint) { const p = document.caretPositionFromPoint(x, y); if (!p) return null; node = p.offsetNode; off = p.offset; }
 else if (document.caretRangeFromPoint) { const r = document.caretRangeFromPoint(x, y); if (!r) return null; node = r.startContainer; off = r.startOffset; }
 if (!node || node.nodeType !== 3) return null;
 const s = node.textContent; let a = off, z = off;
 while (a > 0 && WCH.test(s[a - 1])) a--; while (z < s.length && WCH.test(s[z])) z++;
 while (a < z && /['’\-]/.test(s[a])) a++; while (z > a && /['’\-]/.test(s[z - 1])) z--;
 if (z - a < 1) return null;
 const r = document.createRange(); r.setStart(node, a); r.setEnd(node, z);
 const q = r.getBoundingClientRect(); if (x < q.left - 4 || x > q.right + 4 || y < q.top - 4 || y > q.bottom + 4) return null;
 return r;
}
function ctxOf(r) {
 const p = r.startContainer.parentElement?.closest("p");
 const full = (p ? p.textContent : r.toString()).replace(/\s+/g, " ").trim(), w = r.toString(), i = full.indexOf(w);
 if (full.length <= 320 || i < 0) return full.slice(0, 320);
 const a = Math.max(0, i - 150); return (a > 0 ? "…" : "") + full.slice(a, a + 300) + "…";
}
const inText = n => { const rb = $("rb"); return RD && rb && n && rb.contains(n); };
let down = null, pend = null, selT, quiet = 0;
document.addEventListener("pointerdown", e => { down = { x: e.clientX, y: e.clientY, t: Date.now() }; });
document.addEventListener("pointerup", e => {
 if (!inText(e.target)) return;
 const moved = down && Math.hypot(e.clientX - down.x, e.clientY - down.y) > 8;
 setTimeout(() => {
  const sel = getSelection();
  if (sel && !sel.isCollapsed && inText(sel.anchorNode)) { showFab(sel.getRangeAt(0).cloneRange()); return; }
  if (!moved && down && Date.now() - down.t < 500) {
   const r = wordAt(e.clientX, e.clientY);
   if (r) { quiet = Date.now() + 900; sel.removeAllRanges(); sel.addRange(r); hideFab(); ask(r.toString(), ctxOf(r)); }
  }
 }, 30);
});
document.addEventListener("selectionchange", () => {
 const sel = getSelection(); if (!sel || sel.isCollapsed || !inText(sel.anchorNode) || Date.now() < quiet) return;
 clearTimeout(selT); selT = setTimeout(() => { if (Date.now() >= quiet && !sel.isCollapsed && sel.rangeCount && inText(sel.anchorNode)) showFab(sel.getRangeAt(0).cloneRange()); }, 450);
});
function showFab(r) {
 const s = r.toString().trim(); if (!s || s.length > 300) { hideFab(); return; }
 pend = r; const q = r.getBoundingClientRect(), f = $("fab");
 f.textContent = "✦ " + t("tr"); f.hidden = false;
 const w = f.offsetWidth;
 f.style.left = Math.max(12, Math.min(innerWidth - w - 12, q.left + q.width / 2 - w / 2)) + "px";
 f.style.top = Math.min(innerHeight - 110, q.bottom + 10) + "px";
}
function hideFab() { $("fab").hidden = true; }
$("fab").addEventListener("pointerdown", e => e.preventDefault());
$("fab").onclick = () => { if (pend) ask(pend.toString().replace(/\s+/g, " ").trim(), ctxOf(pend)); hideFab(); };
addEventListener("scroll", hideFab, { passive: true });

let ctl = null, lastQ = null;
function defTarget() { const l = RD?.b.lang; if (S.target && S.target !== l) return S.target; return l === "kz" ? "ru" : l === "en" ? (S.ui === "kz" ? "kz" : "ru") : (S.ui === "kz" ? "kz" : "en"); }
/* Запасной перевод прямо из браузера читателя, если сервер не смог */
const LC = { ru: "ru", kz: "kk", en: "en" };
async function trOne(q, from, to, signal) {
 q = q.slice(0, 450);
 try {
  const r = await fetch(`https://translate.googleapis.com/translate_a/single?client=gtx&dt=t&sl=${LC[from]}&tl=${LC[to]}&q=${encodeURIComponent(q)}`, { signal });
  const j = await r.json(), tx = (j[0] || []).map(p => p[0]).join("").trim();
  if (tx) return tx;
 } catch (e) { if (e?.name === "AbortError") throw e; }
 const r = await fetch(`https://api.mymemory.translated.net/get?q=${encodeURIComponent(q)}&langpair=${LC[from]}%7C${LC[to]}`, { signal });
 const j = await r.json(), tx = j?.responseData?.translatedText || "";
 if (!tx || /MYMEMORY WARNING/.test(tx)) throw new Error("rate");
 return tx;
}
async function browserTr(word, ctx, from, to, signal) {
 if (!LC[from]) from = "ru";
 if (from === to) to = from === "ru" ? "kz" : "ru";
 try {
  const phrase = /\s/.test(word.trim());
  const [tr, mean] = await Promise.all([trOne(word, from, to, signal), phrase ? "" : trOne(ctx.replace(/^…|…$/g, ""), from, to, signal).catch(() => "")]);
  return { translation: tr, meaning: mean, lemma: "", pos: "", note: "", ai: false };
 } catch (e) { if (e?.name === "AbortError") throw e; return null; }
}
function closeDict() { ctl?.abort(); $("dict").hidden = true; }
async function ask(word, ctx) {
 if (!word || !RD) return;
 const b = RD.b; lastQ = { word, ctx };
 ctl?.abort(); ctl = new AbortController();
 const tg = defTarget(), d = $("dict");
 d.hidden = false;
 d.innerHTML = `<div class="grip"></div><div class="hd"><span>${t("to")}</span><select id="tgt">${["ru", "kz", "en"].map(k => `<option value="${k}" ${k === tg ? "selected" : ""}>${t("langs")[k]}</option>`).join("")}</select><button class="x" id="dx" aria-label="${t("close")}">✕</button></div>
  <div class="w" id="dw"></div><div id="dbody"><div class="think"><span class="dot"></span>${t("think")}</div></div>`;
 $("dw").textContent = word;
 $("dx").onclick = closeDict;
 $("tgt").onchange = e => { S.target = e.target.value; save(); ask(lastQ.word, lastQ.ctx); };
 const body = $("dbody");
 try {
  const r = await api("/translate", { method: "POST", body: { word, ctx, from: b.lang, to: tg, book: b.title + (b.author ? ", " + b.author : "") }, signal: ctl.signal })
   .catch(async e => { if (e?.name === "AbortError") throw e; const x = await browserTr(word, ctx, b.lang, tg, ctl.signal); if (!x) throw e; return x; });
  body.innerHTML = "";
  const add = (cls, txt, tag = "div") => { if (!txt) return; const n = document.createElement(tag); n.className = cls; n.textContent = txt; body.append(n); };
  if (r.lemma && r.lemma.toLowerCase() !== word.toLowerCase()) $("dw").textContent = word + " → " + r.lemma;
  add("pos", r.pos); add("tr", r.translation); add("mean", r.meaning, "p"); add("note", r.note); add("ctx", ctx);
  const has = WORDS.some(x => x.word === word && x.bookId === b.id && x.tg === tg);
  const btn = document.createElement("button");
  btn.className = "btn sm"; btn.textContent = has ? t("saved_w") : "＋ " + t("save_w"); btn.disabled = has;
  btn.onclick = async () => {
   btn.disabled = true;
   try { const w = await api("/words", { method: "POST", body: { bookId: b.id, word, lemma: r.lemma || word, translation: r.translation || "", meaning: r.meaning || "", ctx, tg } }); w.bookTitle = b.title; WORDS.unshift(w); btn.textContent = t("saved_w"); }
   catch (x) { btn.disabled = false; toast(x.message); }
  };
  body.append(btn);
  if (!r.ai) add("fn", t("free_note"));
 } catch (e) {
  if (e?.name === "AbortError") return;
  body.innerHTML = `<p class="mean">${t(e?.code === "rate" ? "rate" : "err")}</p>`;
 }
}
document.addEventListener("keydown", e => { if (e.key === "Escape") { closeDict(); document.querySelector(".drawer,.modal")?.remove(); } });

/* ---------- словарь ---------- */
let wMode = "list", wBook = "", deck = null;
async function words() {
 WORDS = await api("/words");
 drawWords();
}
function drawWords() {
 const books = [...new Map(WORDS.map(w => [String(w.bookId), w.bookTitle || ""])).entries()];
 const list = WORDS.filter(w => !wBook || String(w.bookId) === wBook);
 app.innerHTML = header("#/words") + `<main class="wrap">
 <div class="whead"><div><h1>${t("words_title")}</h1><p>${t("words_sub")}</p></div>
  ${WORDS.length ? `<div class="row"><select class="pill" id="wb"><option value="">${t("all_books")}</option>${books.map(([id, ti]) => `<option value="${esc(id)}" ${id === wBook ? "selected" : ""}>${esc(ti)}</option>`).join("")}</select>
  <button class="pill" id="mList" style="${wMode === "list" ? "border-color:var(--amber)" : ""}">${t("list")}</button><button class="pill" id="mCards" style="${wMode === "cards" ? "border-color:var(--amber)" : ""}">🃏 ${t("cards")}</button></div>` : ""}
 </div><div id="wv"></div></main>`;
 bindHeader();
 const wv = $("wv");
 if (!WORDS.length) { wv.innerHTML = `<div class="drop" style="cursor:default"><div class="ic">${ICON.spark}</div><div><b>${t("words_empty")}</b></div></div>`; return; }
 $("wb").onchange = e => { wBook = e.target.value; deck = null; drawWords(); };
 $("mList").onclick = () => { wMode = "list"; drawWords(); };
 $("mCards").onclick = () => { wMode = "cards"; deck = null; drawWords(); };
 if (wMode === "list") {
  wv.innerHTML = `<div class="wlist">${list.map(w => `<div class="wc"><button class="x" data-id="${w.id}">✕</button><b>${esc(w.word)}</b>${w.lemma && w.lemma !== w.word ? ` <small style="color:var(--muted)">→ ${esc(w.lemma)}</small>` : ""}<div class="tr">${esc(w.translation)}</div><p>${esc(w.meaning)}</p><div class="src">${t("from_book")} «${esc(w.bookTitle || "")}»</div></div>`).join("")}</div>`;
  wv.querySelectorAll(".x").forEach(x => x.onclick = async () => { await api("/words/" + x.dataset.id, { method: "DELETE" }).catch(() => {}); WORDS = WORDS.filter(w => String(w.id) !== x.dataset.id); drawWords(); });
 } else {
  if (!deck) deck = list.slice().sort(() => Math.random() - .5);
  const total = list.length, w = deck[0];
  if (!w) { wv.innerHTML = `<div class="fc-wrap"><div class="fc"><div class="in"><div class="f"><b>🎉</b><small>${t("done_cards")}</small></div></div></div><button class="btn" id="rs">${t("restart")}</button></div>`; $("rs").onclick = () => { deck = null; drawWords(); }; return; }
  wv.innerHTML = `<div class="fc-wrap"><div class="fc-count">${total - deck.length + 1} / ${total}</div>
   <div class="fc" id="fc"><div class="in"><div class="f"><b>${esc(w.word)}</b><small>${t("flip")}</small></div><div class="b"><div class="tr">${esc(w.translation)}</div><p>${esc(w.meaning)}</p></div></div></div>
   <div class="row"><button class="btn ghost" id="again">↺ ${t("again")}</button><button class="btn" id="know">✓ ${t("know")}</button></div></div>`;
  $("fc").onclick = () => $("fc").classList.toggle("flip");
  $("know").onclick = () => { api("/words/" + w.id + "/known", { method: "POST" }).catch(() => {}); deck.shift(); drawWords(); };
  $("again").onclick = () => { deck.push(deck.shift()); drawWords(); };
 }
}

/* ---------- маршруты ---------- */
async function route() {
 closeDict(); hideFab(); document.querySelector(".drawer")?.remove(); document.querySelector(".modal")?.remove();
 if (!ME) { authPage(); return; }
 const h = location.hash || "#/";
 const m = h.match(/^#\/read\/(\d+)(?:\/(\d+))?/);
 try {
  if (m) { await reader(+m[1], m[2] != null ? +m[2] : undefined); return; }
  RD = null;
  if (h.startsWith("#/lib")) await library();
  else if (h.startsWith("#/words")) await words();
  else await home();
  scrollTo(0, 0);
 } catch (x) {
  if (x.status === 401) { ME = null; authPage(); } else toast(x.message || t("net_err"));
 }
}
addEventListener("hashchange", route);

async function boot() {
 try { ME = await api("/auth/me"); } catch { ME = null; }
 if (ME) { BOOKS = await api("/books"); }
 route();
}
boot();
