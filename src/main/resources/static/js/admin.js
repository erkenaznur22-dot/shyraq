/* Админка «Шырақ»: обзор, проверка книг, все книги, пользователи, добавление книги. */
const app = $("app");
let ME = null, VIEW = "overview", PENDING = 0;
let bookFilter = "", bookQuery = "";

const NAV = [
 ["overview", "📊", "Обзор"],
 ["review", "🕮", "На проверке"],
 ["books", "📚", "Все книги"],
 ["users", "👥", "Пользователи"],
 ["add", "＋", "Добавить книгу"],
];
const STATUS = { APPROVED: "Опубликована", PENDING: "На проверке", REJECTED: "Отклонена" };
const LANG = { ru: "рус", kz: "қаз", en: "англ" };
const contact = u => [u.email, fmtPhone(u.phone)].filter(Boolean).join(" · ");

function shell(inner) {
 app.innerHTML = `<div class="adm-wrap">
  <aside class="side">
   <a class="logo" href="/"><span class="flame">${FLAME}</span><span>Шырақ</span><small>админка</small></a>
   ${NAV.map(([k, i, n]) => `<a data-v="${k}" class="${VIEW === k ? "on" : ""}"><span>${i}</span>${n}${k === "review" && PENDING ? `<span class="badge">${PENDING}</span>` : ""}</a>`).join("")}
   <div class="sp"></div>
   <a href="/">← На сайт</a>
   <a id="lo">Выйти</a>
   <div class="who">${esc(ME.name)}<br>${esc(contact(ME))}</div>
  </aside>
  <main class="main" id="main">${inner}</main></div>`;
 app.querySelectorAll(".side a[data-v]").forEach(a => a.onclick = () => go(a.dataset.v));
 $("lo").onclick = async () => { await api("/auth/logout", { method: "POST" }).catch(() => {}); location.href = "/"; };
}
function go(v) { VIEW = v; location.hash = v; render(); }

function modal(inner, cls = "one") {
 const m = document.createElement("div"); m.className = "modal";
 m.innerHTML = `<div class="mbox ${cls}"><button class="pill x" aria-label="Закрыть">✕</button>${inner}</div>`;
 document.body.append(m);
 m.onclick = e => { if (e.target === m || e.target.closest(".x")) m.remove(); };
 return m;
}

/* Кнопка удаления в два нажатия, чтобы не удалить случайно */
function twoStep(btn, fn) {
 btn.onclick = async () => {
  if (!btn.dataset.sure) { btn.dataset.sure = "1"; btn.classList.add("sure"); btn.textContent = "Точно?"; setTimeout(() => { if (btn.isConnected) { delete btn.dataset.sure; btn.classList.remove("sure"); btn.textContent = "Удалить"; } }, 4000); return; }
  try { await fn(); } catch (x) { toast(x.message); }
 };
}

/* ---------- обзор ---------- */
async function overview() {
 const o = await api("/admin/overview");
 PENDING = o.pending;
 const pend = o.pending ? await api("/admin/books?status=PENDING") : [];
 shell(`<h1>Обзор</h1><p class="sub">Что происходит в библиотеке сегодня.</p>
  <div class="kpis">
   <div class="kpi ${o.pending ? "hot" : ""}" id="kPend"><b>${o.pending}</b><small>книг ждут проверки</small></div>
   <div class="kpi"><b>${o.users}</b><small>пользователей (админов: ${o.admins})</small></div>
   <div class="kpi"><b>${o.books}</b><small>книг опубликовано</small></div>
   <div class="kpi"><b>${o.minutesToday}</b><small>минут чтения сегодня</small></div>
   <div class="kpi"><b>${o.minutesTotal}</b><small>минут чтения всего</small></div>
   <div class="kpi"><b>${o.words}</b><small>слов в словарях</small></div>
  </div>
  <div class="cols">
   <div class="panel"><h2>Ждут проверки</h2>${pend.length ? pend.slice(0, 6).map(b => `<div class="mini"><div class="av">📖</div><div><b>${esc(b.title)}</b><br><span class="m" style="color:var(--muted);font-size:13px">${esc(b.ownerName || "—")}</span></div><small>${fmtDate(b.createdAt)}</small></div>`).join("") + `<button class="b2 go" style="margin-top:12px" id="toRev">Проверить</button>` : `<p class="m" style="color:var(--muted)">Новых книг нет.</p>`}</div>
   <div class="panel"><h2>Новые пользователи</h2>${o.recentUsers.map(u => `<div class="mini"><div class="av">${esc(u.name[0].toUpperCase())}</div><div><b>${esc(u.name)}</b>${u.role === "ADMIN" ? ` <span class="chip ADMIN">админ</span>` : ""}<br><span style="color:var(--muted);font-size:13px">${esc(contact(u))}</span></div><small>${fmtDate(u.createdAt)}</small></div>`).join("")}</div>
  </div>
  <div class="panel"><h2>Переводчик</h2><p style="margin:0">${o.ai ? "Подключён ИИ (Claude): перевод и объяснение слов." : "Работает бесплатный перевод MyMemory. Чтобы включить ИИ-объяснения, задайте ключ ANTHROPIC_API_KEY (см. README)."}</p></div>`);
 $("kPend").onclick = () => o.pending && go("review");
 if ($("toRev")) $("toRev").onclick = () => go("review");
}

/* ---------- проверка книг ---------- */
async function review() {
 const list = await api("/admin/books?status=PENDING");
 PENDING = list.length;
 shell(`<h1>На проверке</h1><p class="sub">Книги, которые загрузили читатели. Прочитайте и решите: опубликовать или отклонить.</p>
  <div id="rvList">${list.length ? "" : `<div class="panel empty-box"><b>Всё проверено</b>Новых книг пока нет.</div>`}</div>`);
 const box = $("rvList");
 for (const b of list) {
  const el = document.createElement("div"); el.className = "rv";
  el.innerHTML = `${cover(b)}<div style="min-width:0">
   <h3>${esc(b.title)}</h3>
   <div class="m">${esc(b.author || "Автор не указан")} · ${LANG[b.lang] || b.lang} · ${b.chapterCount} глав · ${b.wordCount.toLocaleString("ru")} слов<br>Загрузил(а): <b>${esc(b.ownerName || "—")}</b>, ${fmtDate(b.createdAt)}</div>
   ${b.desc ? `<p style="margin:0 0 8px">${esc(b.desc)}</p>` : ""}
   <div class="ex">Загружаю отрывок…</div>
   <div class="acts"><button class="b2 go" data-a="ok">✓ Опубликовать</button><button class="b2" data-a="read">Читать целиком</button><button class="b2" data-a="edit">Изменить данные</button><button class="b2 no" data-a="no">✕ Отклонить</button></div>
   <div class="rej" hidden><input placeholder="Причина отказа, её увидит читатель" maxlength="500"><button class="b2 no" data-a="send">Отклонить</button></div>
  </div>`;
  box.append(el);
  api("/admin/books/" + b.id).then(full => {
   el.querySelector(".ex").textContent = full.chapters.slice(0, 2).flatMap(c => c.p).slice(0, 3).join(" ");
   el._full = full;
  }).catch(() => el.querySelector(".ex").textContent = "—");
  const done = msg => { el.remove(); PENDING--; toast(msg); if (!box.children.length) review(); else shellBadge(); };
  el.querySelector('[data-a="ok"]').onclick = async () => { await api(`/admin/books/${b.id}/approve`, { method: "POST" }); done("Опубликовано: " + b.title); };
  el.querySelector('[data-a="read"]').onclick = async () => preview(el._full || await api("/admin/books/" + b.id));
  el.querySelector('[data-a="edit"]').onclick = () => editBook(b, () => review());
  el.querySelector('[data-a="no"]').onclick = () => { el.querySelector(".rej").hidden = false; el.querySelector(".rej input").focus(); };
  el.querySelector('[data-a="send"]').onclick = async () => {
   await api(`/admin/books/${b.id}/reject`, { method: "POST", body: { reason: el.querySelector(".rej input").value } });
   done("Отклонено: " + b.title);
  };
 }
}
function shellBadge() {
 const a = app.querySelector('.side a[data-v="review"]'); if (!a) return;
 a.querySelector(".badge")?.remove();
 if (PENDING > 0) a.insertAdjacentHTML("beforeend", `<span class="badge">${PENDING}</span>`);
}

/* Просмотр текста книги перед публикацией */
function preview(b) {
 let ch = 0;
 const m = modal(`<div id="pv"></div>`, "prev");
 const draw = () => {
  const c = b.chapters[ch];
  m.querySelector("#pv").innerHTML = `<p class="m" style="color:var(--muted);margin:0 0 4px">${esc(b.title)} · ${ch + 1} / ${b.chapters.length}</p>
   <h2 style="font:600 26px var(--serif);margin:0 0 18px;padding-right:40px">${esc(c.t)}</h2>
   <div class="txt" style="--fs:17px">${c.p.map(p => `<p>${esc(p)}</p>`).join("")}</div>
   <div class="rnav">${ch > 0 ? `<button class="b2" id="pp">← Назад</button>` : "<span></span>"}${ch < b.chapters.length - 1 ? `<button class="b2" id="pn">Дальше →</button>` : ""}</div>`;
  m.querySelector("#pp")?.addEventListener("click", () => { ch--; draw(); m.querySelector(".mbox").scrollTo(0, 0); });
  m.querySelector("#pn")?.addEventListener("click", () => { ch++; draw(); m.querySelector(".mbox").scrollTo(0, 0); });
 };
 draw();
}

function editBook(b, after) {
 const m = modal(`<h3>Данные книги</h3><form id="ef" class="form">
  <label class="fld"><span>Название</span><input id="eT" required maxlength="250" value="${esc(b.title)}"></label>
  <label class="fld"><span>Автор</span><input id="eA" maxlength="250" value="${esc(b.author || "")}"></label>
  <label class="fld"><span>Жанр</span><input id="eG" maxlength="100" value="${esc(b.genre || "")}"></label>
  <label class="fld"><span>Язык текста</span><select id="eL">${Object.entries(LANG).map(([k, v]) => `<option value="${k}" ${b.lang === k ? "selected" : ""}>${v}</option>`).join("")}</select></label>
  <label class="fld"><span>Описание</span><textarea id="eD" rows="3" maxlength="2000">${esc(b.desc || "")}</textarea></label>
  <div class="fld"><span>Обложка</span><div style="display:flex;gap:12px;align-items:center"><div id="eCv" style="width:60px">${cover(b)}</div>
   <div><input type="file" id="eC" accept="image/jpeg,image/png,image/webp">${b.cover ? `<br><button type="button" class="b2" id="eCx" style="margin-top:6px">Убрать картинку</button>` : ""}</div></div></div>
  <button class="btn wide">Сохранить</button></form>`);
 m.querySelector("#eC").onchange = async e => {
  const f = e.target.files[0]; if (!f) return;
  const fd = new FormData(); fd.append("cover", f);
  try { const nb = await api("/books/" + b.id + "/cover", { method: "POST", body: fd }); b.cover = nb.cover; m.querySelector("#eCv").innerHTML = cover(b); toast("Обложка сохранена"); }
  catch (x) { toast(x.message); }
 };
 const cx = m.querySelector("#eCx");
 if (cx) cx.onclick = async () => { try { await api("/books/" + b.id + "/cover", { method: "DELETE" }); b.cover = null; m.querySelector("#eCv").innerHTML = cover(b); cx.remove(); toast("Картинка убрана"); } catch (x) { toast(x.message); } };
 m.querySelector("#ef").onsubmit = async e => {
  e.preventDefault();
  try {
   await api("/admin/books/" + b.id, { method: "PATCH", body: { title: m.querySelector("#eT").value, author: m.querySelector("#eA").value, genre: m.querySelector("#eG").value, lang: m.querySelector("#eL").value, desc: m.querySelector("#eD").value } });
   m.remove(); toast("Сохранено"); after();
  } catch (x) { toast(x.message); }
 };
}

/* ---------- все книги ---------- */
async function books() {
 const list = await api("/admin/books");
 PENDING = list.filter(b => b.status === "PENDING").length;
 shell(`<h1>Все книги</h1><p class="sub">${list.length} книг в базе.</p>
  <div class="filters">${[["", "Все"], ["APPROVED", "Опубликованы"], ["PENDING", "На проверке"], ["REJECTED", "Отклонены"]].map(([k, n]) => `<button class="b2 ${bookFilter === k ? "on" : ""}" data-f="${k}">${n} (${k ? list.filter(b => b.status === k).length : list.length})</button>`).join("")}
   <input id="bq" type="search" placeholder="Поиск по названию, автору" value="${esc(bookQuery)}"></div>
  <div class="panel tbl-wrap"><table class="tbl"><thead><tr><th>Книга</th><th>Язык</th><th>Объём</th><th>Загрузил(а)</th><th>Читают</th><th>Статус</th><th>Добавлена</th><th></th></tr></thead><tbody id="tb"></tbody></table></div>`);
 app.querySelectorAll("[data-f]").forEach(b => b.onclick = () => { bookFilter = b.dataset.f; books(); });
 const draw = () => {
  const q = bookQuery.toLowerCase();
  const rows = list.filter(b => (!bookFilter || b.status === bookFilter) && (!q || (b.title + " " + (b.author || "")).toLowerCase().includes(q)));
  $("tb").innerHTML = rows.length ? rows.map(b => `<tr data-id="${b.id}">
   <td><div class="t">${esc(b.title)}</div><div class="m">${esc(b.author || "")}</div></td>
   <td>${LANG[b.lang] || b.lang}</td><td class="m">${b.chapterCount} гл.<br>${b.wordCount.toLocaleString("ru")} сл.</td>
   <td>${esc(b.ownerName || "библиотека")}</td><td>${b.readers}</td>
   <td><span class="chip ${b.status}">${STATUS[b.status]}</span>${b.rejectReason ? `<div class="m">${esc(b.rejectReason)}</div>` : ""}</td>
   <td class="m">${fmtDate(b.createdAt)}</td>
   <td><div class="acts">${b.status !== "APPROVED" ? `<button class="b2 go" data-a="ok">Опубликовать</button>` : `<button class="b2" data-a="hide">Снять</button>`}<button class="b2" data-a="read">Читать</button><button class="b2" data-a="edit">Изменить</button><button class="b2 no" data-a="del">Удалить</button></div></td></tr>`).join("")
   : `<tr><td colspan="8" class="empty-box">Ничего не найдено</td></tr>`;
  $("tb").querySelectorAll("tr[data-id]").forEach(tr => {
   const b = list.find(x => x.id === +tr.dataset.id);
   tr.querySelector('[data-a="ok"]')?.addEventListener("click", async () => { await api(`/admin/books/${b.id}/approve`, { method: "POST" }); toast("Опубликовано"); books(); });
   tr.querySelector('[data-a="hide"]')?.addEventListener("click", async () => { await api(`/admin/books/${b.id}/reject`, { method: "POST", body: { reason: "Снята администратором" } }); toast("Книга снята с публикации"); books(); });
   tr.querySelector('[data-a="read"]').onclick = async () => preview(await api("/admin/books/" + b.id));
   tr.querySelector('[data-a="edit"]').onclick = () => editBook(b, books);
   twoStep(tr.querySelector('[data-a="del"]'), async () => { await api("/books/" + b.id, { method: "DELETE" }); toast("Удалено"); books(); });
  });
 };
 $("bq").oninput = e => { bookQuery = e.target.value; draw(); };
 draw();
}

/* ---------- пользователи ---------- */
async function users() {
 const list = await api("/admin/users");
 shell(`<h1>Пользователи</h1><p class="sub">${list.length} зарегистрировано. Вход по телефону или email.</p>
  <div class="panel tbl-wrap"><table class="tbl"><thead><tr><th>Имя</th><th>Телефон / email</th><th>Роль</th><th>Статус</th><th>Книг</th><th>Слов</th><th>Регистрация</th><th>Был(а)</th><th></th></tr></thead>
  <tbody>${list.map(u => `<tr data-id="${u.id}">
   <td class="t">${esc(u.name)}${u.id === ME.id ? ` <span class="m">(вы)</span>` : ""}</td>
   <td>${u.phone ? `<div>${esc(fmtPhone(u.phone))}</div>` : ""}${u.email ? `<div class="m">${esc(u.email)}</div>` : ""}</td>
   <td>${u.id === ME.id ? `<span class="chip ADMIN">админ</span>` : `<select data-a="role"><option value="USER" ${u.role === "USER" ? "selected" : ""}>читатель</option><option value="ADMIN" ${u.role === "ADMIN" ? "selected" : ""}>админ</option></select>`}</td>
   <td>${u.id === ME.id ? `<span class="chip ok">активен</span>` : `<button class="b2 ${u.blocked ? "no" : ""}" data-a="block">${u.blocked ? "Заблокирован" : "Активен"}</button>`}</td>
   <td>${u.books}</td><td>${u.words}</td><td class="m">${fmtDate(u.createdAt)}</td><td class="m">${fmtDate(u.lastSeenAt)}</td>
   <td>${u.id === ME.id ? "" : `<button class="b2 no" data-a="del">Удалить</button>`}</td></tr>`).join("")}</tbody></table></div>
  <div class="panel"><h2>Мой пароль</h2><form id="pw" class="row" style="align-items:end">
   <label class="fld" style="margin:0;flex:1;min-width:180px"><span>Старый пароль</span><input type="password" id="pO" required autocomplete="current-password"></label>
   <label class="fld" style="margin:0;flex:1;min-width:180px"><span>Новый пароль</span><input type="password" id="pN" required minlength="6" autocomplete="new-password"></label>
   <button class="btn sm">Сменить</button></form></div>`);
 app.querySelectorAll("tr[data-id]").forEach(tr => {
  const id = +tr.dataset.id, u = list.find(x => x.id === id);
  tr.querySelector('[data-a="role"]')?.addEventListener("change", async e => { try { await api("/admin/users/" + id, { method: "PATCH", body: { role: e.target.value } }); toast("Роль изменена"); } catch (x) { toast(x.message); users(); } });
  tr.querySelector('[data-a="block"]')?.addEventListener("click", async () => { await api("/admin/users/" + id, { method: "PATCH", body: { blocked: !u.blocked } }); toast(u.blocked ? "Разблокирован" : "Заблокирован"); users(); });
  const del = tr.querySelector('[data-a="del"]');
  if (del) twoStep(del, async () => { await api("/admin/users/" + id, { method: "DELETE" }); toast("Пользователь удалён"); users(); });
 });
 $("pw").onsubmit = async e => {
  e.preventDefault();
  try { await api("/auth/password", { method: "POST", body: { oldPassword: $("pO").value, newPassword: $("pN").value } }); toast("Пароль изменён"); e.target.reset(); }
  catch (x) { toast(x.message); }
 };
}

/* ---------- добавить книгу (сразу публикуется) ---------- */
function add() {
 shell(`<h1>Добавить книгу</h1><p class="sub">Книги администратора публикуются сразу, без проверки. Java прочитает файл TXT, FB2 или EPUB и разделит его на главы.</p>
  <div class="panel" style="max-width:620px"><form id="af">
   <label class="fld"><span>Файл книги</span><input type="file" id="aF" accept=".txt,.fb2,.epub,.html,.htm" required></label>
   <label class="fld"><span>Название (если не указано в файле)</span><input id="aT" maxlength="250"></label>
   <label class="fld"><span>Автор</span><input id="aA" maxlength="250"></label>
   <label class="fld"><span>Описание</span><textarea id="aD" rows="3" maxlength="2000"></textarea></label>
   <label class="fld"><span>Обложка (картинка, необязательно)</span><input type="file" id="aC" accept="image/jpeg,image/png,image/webp"></label>
   <p class="err" id="aE" hidden></p>
   <button class="btn" id="aGo">Опубликовать</button></form></div>`);
 $("af").onsubmit = async e => {
  e.preventDefault();
  const fd = new FormData();
  fd.append("file", $("aF").files[0]); fd.append("title", $("aT").value); fd.append("author", $("aA").value); fd.append("desc", $("aD").value);
  if ($("aC").files[0]) fd.append("cover", $("aC").files[0]);
  $("aGo").disabled = true; $("aGo").textContent = "Загружаю…"; $("aE").hidden = true;
  try { const b = await api("/books/upload", { method: "POST", body: fd }); toast("Опубликовано: " + b.title); go("books"); }
  catch (x) { $("aE").textContent = x.message; $("aE").hidden = false; $("aGo").disabled = false; $("aGo").textContent = "Опубликовать"; }
 };
}

/* ---------- вход в админку ---------- */
function denied(msg) {
 app.innerHTML = `<div class="auth-r" style="min-height:100vh"><div class="auth-box panel" style="text-align:center">
  <span class="flame" style="margin:0 auto 14px;display:grid">${FLAME}</span><h1 style="font:600 26px var(--serif);margin:0 0 8px">Админка</h1>
  <p style="color:var(--muted)">${msg}</p><a class="btn" href="/">На сайт</a></div></div>`;
}

async function render() {
 try {
  if (VIEW === "review") await review();
  else if (VIEW === "books") await books();
  else if (VIEW === "users") await users();
  else if (VIEW === "add") add();
  else await overview();
 } catch (x) {
  if (x.status === 401) denied("Сначала войдите на сайте под аккаунтом администратора.");
  else if (x.status === 403) denied("У этого аккаунта нет прав администратора.");
  else toast(x.message);
 }
}

(async () => {
 try { ME = await api("/auth/me"); } catch { return denied("Сначала войдите на сайте под аккаунтом администратора."); }
 if (ME.role !== "ADMIN") return denied("У этого аккаунта нет прав администратора.");
 const h = location.hash.slice(1);
 if (NAV.some(([k]) => k === h)) VIEW = h;
 render();
})();
addEventListener("hashchange", () => { const h = location.hash.slice(1); if (ME && NAV.some(([k]) => k === h) && h !== VIEW) { VIEW = h; render(); } });
