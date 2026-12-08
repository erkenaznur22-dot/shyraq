/* Общие функции для сайта и админки «Шырақ». */
const $ = id => document.getElementById(id);
const esc = s => String(s ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));

/* Настройки внешнего вида — только в этом браузере */
const LS_KEY = "shyraq.ui.v1";
const S = (() => {
 const dark = matchMedia("(prefers-color-scheme: dark)").matches;
 const def = { ui: "ru", theme: dark ? "night" : "paper", size: 20, font: "serif", target: "", hintOff: false };
 try { return Object.assign(def, JSON.parse(localStorage.getItem(LS_KEY) || "{}")); } catch { return def; }
})();
function save() { try { localStorage.setItem(LS_KEY, JSON.stringify(S)); } catch {} }
function applyTheme() { document.documentElement.dataset.theme = S.theme; document.documentElement.lang = S.ui === "kz" ? "kk" : "ru"; }
const t = k => (I18N[S.ui] || I18N.ru)[k] ?? I18N.ru[k] ?? k;

function toast(msg) { const el = $("toast"); el.textContent = msg; el.hidden = false; clearTimeout(toast.t); toast.t = setTimeout(() => el.hidden = true, 3000); }

/* Запрос к серверу на Java. Ошибки приходят как {error, message}. */
async function api(path, opts = {}) {
 const o = { credentials: "same-origin", headers: {}, ...opts };
 if (o.body && !(o.body instanceof FormData)) { o.headers["Content-Type"] = "application/json"; o.body = JSON.stringify(o.body); }
 const r = await fetch("/api" + path, o);
 let data = null;
 try { data = await r.json(); } catch {}
 if (!r.ok) { const e = new Error(data?.message || "Ошибка " + r.status); e.status = r.status; e.code = data?.error; throw e; }
 return data;
}

/* Обложки рисуются сами по названию книги */
const PAL = [["#1d2433", "#2f3d5c"], ["#2e6b66", "#1f4b47"], ["#b9473a", "#8e3027"], ["#c07a2c", "#93561a"], ["#4b3f72", "#2f2750"], ["#3d5a3a", "#283d26"], ["#7a3b5c", "#552740"], ["#2b5b84", "#1b3d5c"]];
const hash = s => [...String(s)].reduce((h, c) => (h * 31 + c.charCodeAt(0)) >>> 0, 7);
function ornament(n) {
 const f = "rgba(255,255,255,.22)", a = "#f0a842";
 return [
  `<svg viewBox="0 0 100 100"><path d="M50 95V55c0-18 14-30 28-24 10 5 9 20-1 22-8 2-12-6-7-10M50 55c0-18-14-30-28-24-10 5-9 20 1 22 8 2 12-6 7-10" fill="none" stroke="${f}" stroke-width="5" stroke-linecap="round"/><circle cx="50" cy="40" r="6" fill="${a}"/></svg>`,
  `<svg viewBox="0 0 100 100"><circle cx="60" cy="60" r="34" fill="none" stroke="${f}" stroke-width="5"/><circle cx="60" cy="60" r="20" fill="none" stroke="${f}" stroke-width="5"/><circle cx="60" cy="60" r="7" fill="${a}"/></svg>`,
  `<svg viewBox="0 0 100 100"><path d="M5 70q15-16 30 0t30 0 30 0M5 86q15-16 30 0t30 0 30 0" fill="none" stroke="${f}" stroke-width="5"/><path d="M62 18c8 10 11 16 11 22a11 11 0 0 1-22 0c0-6 3-12 11-22z" fill="${a}"/></svg>`,
  `<svg viewBox="0 0 100 100"><path d="M50 10l12 28 28 12-28 12-12 28-12-28-28-12 28-12z" fill="none" stroke="${f}" stroke-width="5" stroke-linejoin="round"/><circle cx="50" cy="50" r="7" fill="${a}"/></svg>`
 ][n % 4];
}
function cover(b) {
 if (b.cover) return `<div class="cover pic"><img src="${esc(b.cover)}" alt="${esc(b.title)}" loading="lazy" onerror="this.parentNode.outerHTML=drawnCover(${esc(JSON.stringify({ id: b.id, title: b.title, author: b.author || "" }))})"></div>`;
 return drawnCover(b);
}
function drawnCover(b) {
 const h = hash(b.id + b.title), [c1, c2] = PAL[h % PAL.length];
 return `<div class="cover" style="background:linear-gradient(155deg,${c1},${c2})">${ornament(h >>> 3)}<div class="ct">${esc(b.title)}</div><div class="ca">${esc(b.author || "")}</div></div>`;
}
const FLAME = `<svg viewBox="0 0 24 24"><path d="M12 2c4 5 6 8.5 6 12a6 6 0 0 1-12 0c0-3.5 2-7 6-12z" fill="#f0a842"/><path d="M12 10c1.8 2.3 2.6 3.8 2.6 5.2a2.6 2.6 0 0 1-5.2 0c0-1.4.8-2.9 2.6-5.2z" fill="#fff3d6"/></svg>`;
const fmtDate = d => d ? new Date(d).toLocaleString(S.ui === "kz" ? "kk-KZ" : "ru-RU", { day: "numeric", month: "short", year: "numeric", hour: "2-digit", minute: "2-digit" }) : "—";
const fmtPhone = p => p ? "+" + p.replace(/^(\d)(\d{3})(\d{3})(\d{2})(\d{2})$/, "$1 $2 $3 $4 $5") : "";
applyTheme();
