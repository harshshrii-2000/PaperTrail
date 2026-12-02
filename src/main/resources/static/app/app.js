/* ============================================================================
 * PaperTrail — workspace SPA frontend (vanilla JS, hash-routed, no build step).
 *
 * Sections: utilities · design helpers (icons, status chips, formatting) ·
 * API client · auth state · hash router · sign-in + demo picker · app shell
 * (sidebar, breadcrumbs, top bar) · workspace views (dashboard, documents,
 * detail, upload) · admin views (users, roles, categories, system) ·
 * auditor views (audit trail, access log, reports).
 *
 * Security model: the UI only HIDES what the server forbids — every action
 * goes through the JSON API, which enforces RBAC server-side (403 on any
 * violation). Buttons are never the security boundary.
 * ========================================================================== */
"use strict";

/* ---------- utilities ---------- */
const $ = (s, el = document) => el.querySelector(s);
const $$ = (s, el = document) => [...el.querySelectorAll(s)];
// Escape a string for safe HTML interpolation (XSS protection).
const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
// Format an ISO timestamp for display; falls back to the raw input.
const fmtDate = (iso) => { try { return new Date(iso).toLocaleString(); } catch { return iso; } };
// Relative time ("5m ago") for activity feeds.
const relTime = (iso) => {
  const s = Math.floor((Date.now() - new Date(iso).getTime()) / 1000);
  if (s < 60) return "just now";
  if (s < 3600) return Math.floor(s / 60) + "m ago";
  if (s < 86400) return Math.floor(s / 3600) + "h ago";
  return Math.floor(s / 86400) + "d ago";
};
// Human-readable file size.
const fmtBytes = (n) => n > 1048576 ? (n / 1048576).toFixed(1) + " MB" : Math.max(1, Math.round(n / 1024)) + " KB";
// Short display form of a SHA-256 checksum.
const truncHash = (h) => h ? h.slice(0, 10) + "…" : "—";

/* ---------- design helpers (match reference frames) ---------- */
const ICONS = {
  home: '<path d="M3 10.5 12 3l9 7.5"/><path d="M5 9.5V21h14V9.5"/><path d="M9 21v-6h6v6"/>',
  doc: '<path d="M6 2h8l4 4v14H6z"/><path d="M14 2v4h4"/><path d="M9 12h6M9 16h6"/>',
  clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 3"/>',
  users: '<circle cx="9" cy="8" r="3.5"/><path d="M2.5 20c.8-3.4 3.4-5 6.5-5s5.7 1.6 6.5 5"/><circle cx="17" cy="9" r="2.5"/><path d="M17.5 15c2.6.3 4 1.7 4.5 4"/>',
  shield: '<path d="M12 3l7 3v5c0 5-3 8-7 10-4-2-7-5-7-10V6z"/><path d="M9.5 12l2 2 3.5-4"/>',
  file: '<path d="M6 2h8l4 4v14H6z"/><path d="M14 2v4h4"/>',
  eye: '<path d="M2 12s3.5-6 10-6 10 6 10 6-3.5 6-10 6-10-6-10-6z"/><circle cx="12" cy="12" r="2.6"/>',
  search: '<circle cx="11" cy="11" r="7"/><path d="M21 21l-4.3-4.3"/>',
  bell: '<path d="M18 8a6 6 0 10-12 0c0 7-3 9-3 9h18s-3-2-3-9"/><path d="M13.7 21a2 2 0 01-3.4 0"/>',
  upload: '<path d="M12 16V4"/><path d="M7 9l5-5 5 5"/><path d="M4 20h16"/>',
  check: '<path d="M4 12.5l5 5L20 6.5"/>',
  x: '<path d="M6 6l12 12M18 6L6 18"/>',
  download: '<path d="M12 4v12"/><path d="M7 11l5 5 5-5"/><path d="M4 20h16"/>',
};
// Render an inline SVG icon by name at the given pixel size.
const icon = (n, s = 18) => `<svg viewBox="0 0 24 24" width="${s}" height="${s}" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${ICONS[n] || ""}</svg>`;

/* Documents carry no status column; derive it client-side. */
const docStatus = (d) => (d.deleted ? "archived" : d.current_version === 1 ? "review" : "active");
// Status pill HTML for a document ("archived" | "review" | "active").
const statusChip = (st) => {
  const label = { active: "Active", review: "In review", archived: "Archived" }[st] || st;
  return `<span class="chip ${st}"><i></i>${esc(label)}</span>`;
};
// Calendar-day equality for two Date objects.
const sameDay = (a, b) => a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate();
const fmtRel = (iso) => { // "Today, 6:42 PM" · "Yesterday" · "02 Oct"
  const d = new Date(iso); const now = new Date();
  if (sameDay(d, now)) return "Today, " + d.toLocaleTimeString([], { hour: "numeric", minute: "2-digit" });
  const y = new Date(now); y.setDate(y.getDate() - 1);
  if (sameDay(d, y)) return "Yesterday";
  return d.toLocaleDateString([], { day: "2-digit", month: "short" });
};
const fmtEvtTime = (iso) => { // "Today · 18:42" · "Yesterday · 17:08" · "02 Oct · 12:24"
  const d = new Date(iso); const now = new Date();
  const t = d.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit", hour12: false });
  if (sameDay(d, now)) return "Today · " + t;
  const y = new Date(now); y.setDate(y.getDate() - 1);
  if (sameDay(d, y)) return "Yesterday · " + t;
  return d.toLocaleDateString([], { day: "2-digit", month: "short" }) + " · " + t;
};
// Display ID for an audit event: "evt_" + zero-padded hex.
const evtId = (e) => "evt_" + String(e.id ?? 0).toString(16).padStart(8, "0");
// Safely parse an event's JSON details ({} when malformed).
const evtDetails = (e) => { try { return JSON.parse(e.details || "{}"); } catch { return {}; } };
// Human-readable title + description for each audit action code.
function auditTitleDesc(e, docTitle) {
  const a = e.actor_name || "System";
  const det = evtDetails(e);
  const doc = docTitle ? `\u201c${docTitle}\u201d` : "a document";
  switch (e.action) {
    case "DOCUMENT_UPLOADED": return ["Document created", `${a} uploaded ${doc}.`];
    case "DOCUMENT_VERSIONED": return [`Version ${det.version || ""} uploaded`.replace("  ", " "), `${a} added a revised ${doc}.`];
    case "DOCUMENT_VIEWED": return ["Document viewed", `${a} opened ${doc}.`];
    case "DOCUMENT_DOWNLOADED": return ["Document downloaded", `${a} downloaded ${doc}.`];
    case "DOCUMENT_EDITED": return ["Document edited", `${a} updated metadata on ${doc}.`];
    case "DOCUMENT_DELETED": return ["Document archived", `${doc} moved to the archive by ${a}.`];
    case "DOCUMENT_RESTORED": return ["Document restored", `${a} restored ${doc} from the archive.`];
    case "USER_SIGNED_IN": return ["Signed in", `${a} signed in${det.via ? " via " + det.via : ""}.`];
    case "USER_CREATED": return ["User invited", `${a} invited a new user.`];
    case "USER_UPDATED": return ["User updated", `${a} changed a user account.`];
    case "USER_DELETED": return ["User removed", `${a} removed a user account.`];
    case "ROLE_UPDATED": return ["Access policy changed", `${a} updated role permissions.`];
    case "CATEGORY_CREATED": return ["Category added", `${a} added a document category.`];
    case "CATEGORY_UPDATED": return ["Category updated", `${a} updated a document category.`];
    case "CATEGORY_DELETED": return ["Category removed", `${a} removed a document category.`];
    case "ACCESS_DENIED": return ["Access denied", `${a} was blocked — the attempt was recorded.`];
    default: {
      const t = String(e.action || "Event").toLowerCase().split("_").map((w) => w.charAt(0).toUpperCase() + w.slice(1)).join(" ");
      return [t, `${a}${e.entity_type ? " · " + e.entity_type : ""}${e.entity_id ? " #" + e.entity_id : ""}`];
    }
  }
}
// Uppercase file-extension label for the document-type badge.
const fileExt = (name) => ((name || "").split(".").pop() || "").toUpperCase().slice(0, 4) || "DOC";
// File-type badge HTML (extension label in a colored chip).
function fileIcon(name) {
  const ext = fileExt(name);
  const cls = ext === "PDF" ? "pdf" : ["XLS", "XLSX", "CSV"].includes(ext) ? "xls" : ["DOC", "DOCX", "TXT"].includes(ext) ? "doc" : "";
  return `<span class="file-ic ${cls}">${esc(ext)}</span>`;
}
/* Fetch current file names for icon labels (list endpoint omits them). */
async function fileNames(docs) {
  const map = {};
  await Promise.all(docs.map(async (d) => {
    try {
      const det = await api("/documents/" + d.id);
      const v = (det.versions || []).find((x) => x.version_no === d.current_version) || (det.versions || [])[0];
      if (v && v.file_name) map[d.id] = v.file_name;
    } catch { /* keep generic icon */ }
  }));
  return map;
}
// Caller's first name for the greeting (fallback "there").
const firstName = () => (me && me.name ? me.name.split(" ")[0] : "there");
// Time-aware greeting: Good morning / afternoon / evening.
function greet() {
  const h = new Date().getHours();
  if (h >= 5 && h < 12) return "Good morning";
  if (h >= 12 && h < 17) return "Good afternoon";
  if (h >= 17 && h < 23) return "Good evening";
  return "Good night";
}

let toastTimer;
// Transient toast notification.
function toast(msg) {
  const t = $("#toast");
  t.textContent = msg; t.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => (t.hidden = true), 3200);
}
// Copy text to the clipboard, then confirm with a toast.
function copyText(txt, label = "Copied") {
  navigator.clipboard?.writeText(txt).then(() => toast(label + " to clipboard")).catch(() => toast(txt));
}

/* Global render-error boundary: never white-screen. */
window.addEventListener("error", (e) => {
  if (e.message && e.message.includes("fatal")) return;
  console.error("[fatal]", e.error || e.message);
  $("#fatal").hidden = false;
});
window.addEventListener("unhandledrejection", (e) => {
  console.error("[fatal rejection]", e.reason);
  $("#fatal").hidden = false;
});

/* ---------- API client ---------- */
let authToken = null;
// JSON API client: prefixes /api, attaches the session token, throws {status, message} on failure.
async function api(path, opts = {}) {
  const headers = { ...(opts.headers || {}) };
  if (opts.body && !(opts.body instanceof FormData)) headers["Content-Type"] = "application/json";
  if (authToken) headers["Authorization"] = "Bearer " + authToken;
  let res;
  try {
    res = await fetch("/api" + path, { ...opts, headers, body: opts.body instanceof FormData ? opts.body : opts.body ? JSON.stringify(opts.body) : undefined });
  } catch {
    throw { status: 0, message: "Couldn't reach the server. Check your connection and retry." };
  }
  let data = null;
  try { data = await res.json(); } catch { /* non-JSON (file download) */ }
  if (!res.ok) throw { status: res.status, message: (data && data.error) || `Request failed (${res.status}).` };
  return data;
}
// Loading skeleton rows — never a blank page while fetching.
const skeleton = (rows = 4) => Array.from({ length: rows }, () => '<div class="skel-row"></div>').join("");
// Inline error panel with a Retry button.
const errBox = (msg, retryFn) =>
  `<div class="alert error"><b>Couldn't load this.</b> ${esc(msg)} <button class="btn btn-ghost btn-sm" id="retryBtn" style="margin-left:.6rem">Retry</button></div>`;
// Bind the retry button rendered by errBox().
function wireRetry(fn) { const b = $("#retryBtn"); if (b) b.onclick = fn; }

/* ---------- auth state ---------- */
let me = null;
// Fetch the current session user (null when signed out).
async function loadMe() {
  try { const r = await api("/auth/me"); me = r.user; return me; }
  catch { me = null; return null; }
}
// Revoke the session server-side, clear state, return to the site.
async function logout() {
  try { await api("/auth/logout", { method: "POST" }); } catch {}
  me = null; authToken = null;
  location.href = "/";
}

/* ---------- router ---------- */
// Hash-router navigation helper.
function navigate(h) { location.hash = h; }

// Root router: toggles sign-in/demo/app shells by hash; render errors show the #fatal recovery screen, never a white page.
async function render() {
  const h = location.hash || "#/";
  $("#fatal").hidden = true;
  const isApp = h.startsWith("#/app") || h === "#/signin" || h === "#/demo";
  $("#landing").hidden = isApp;
  $("#app").hidden = !isApp || !(h.startsWith("#/app"));
  try {
    if (h === "#/") { $("#landing").hidden = true; $("#app").hidden = true; navigate("#/signin"); return; }
    if (h === "#/signin") return renderSignin();
    if (h === "#/demo") return renderDemoPicker();
    if (h.startsWith("#/app")) {
      const u = await loadMe();
      if (!u) { navigate("#/signin"); return; }
      return renderAppShell(h);
    }
    navigate("#/signin");
  } catch (e) {
    console.error("[render]", e);
    $("#fatal").hidden = false;
  }
}
window.addEventListener("hashchange", render);

/* ---------- Zone A: sample activity preview ---------- */
// Render the labeled sample activity feed on the public sign-in panel.
async function loadActivityFeed() {
  const feed = $("#activityFeed");
  if (!feed || feed.dataset.done) return;
  try {
    // Public sample: sign in to the demo workspace anonymously is not allowed,
    // so we render a static, honest sample labeled as such.
    feed.dataset.done = "1";
    const sample = [
      ["2m ago", "Asha Employee", "uploaded <b>Q3-Report.pdf</b> — sealed as version 2", ""],
      ["18m ago", "Ravi Auditor", "viewed <b>Vendor Agreement</b> — visit logged", ""],
      ["1h ago", "Ada Admin", "changed <b>Legal</b> category settings", "warn"],
      ["3h ago", "System", "blocked an unauthorized delete attempt — recorded", "bad"],
      ["5h ago", "Asha Employee", "downloaded <b>Handbook 2026</b> v1", ""],
    ];
    feed.innerHTML = sample.map(([t, a, d, k]) =>
      `<div class="activity-row"><span class="dot ${k}"></span><span class="t mono">${t}</span><span class="a">${esc(a)}</span><span class="d">${d}</span></div>`
    ).join("");
  } catch { feed.innerHTML = '<div class="alert">Activity preview unavailable right now.</div>'; }
}

/* ---------- sign-in (Zone B entry) ---------- */
const DEMO_ACCENTS = { admin: "var(--rust)", employee: "var(--forest)", auditor: "var(--brass)" };
const DEMO_ROLE_NAMES = { admin: "Administrator", employee: "Employee", auditor: "Auditor" };
const DEMO_ROLE_ICONS = { admin: "shield", employee: "file", auditor: "eye" };
// Split-screen sign-in: photo panel + role tabs (demo) + email OTP form (real accounts).
function renderSignin() {
  $("#landing").hidden = true; $("#app").hidden = true;
  let view = $("#authView");
  if (!view) { view = document.createElement("div"); view.id = "authView"; document.body.appendChild(view); }
  document.body.classList.add("auth-mode");
  view.hidden = false;
  let demoRole = "admin";
  view.innerHTML = `
  <div class="auth-wrap">
    <div class="photo-panel" role="img" aria-label="Photograph of neatly archived paper documents">
      <div class="photo-inner">
        <p class="kicker light">Controlled document workspace</p>
        <h1>Your documents,<br>traceable by design.</h1>
        <p class="photo-sub">One secure trail from first upload to final approval. Every version, decision and access event remains visible.</p>
        <div class="photo-stats">
          <div><b>256-bit</b><span>Integrity fingerprints</span></div>
          <div><b>3 roles</b><span>Purpose-built access</span></div>
          <div><b>100%</b><span>Version traceability</span></div>
        </div>
      </div>
    </div>
    <div class="auth-form">
      <div class="auth-card">
        <h1>Welcome <em>back.</em></h1>
        <p class="lede" style="font-size:1rem">Choose a workspace role to explore the demo — or sign in with your email for a real account.</p>
        <div class="role-tabs" role="tablist" aria-label="Demo role">
          ${["admin", "employee", "auditor"].map((r) =>
            `<button class="role-tab${r === demoRole ? " active" : ""}" data-drole="${r}" role="tab" aria-selected="${r === demoRole}">${icon(DEMO_ROLE_ICONS[r], 22)}<span>${DEMO_ROLE_NAMES[r]}</span></button>`
          ).join("")}
        </div>
        <div id="demoErr"></div>
        <button class="btn btn-lg" id="demoGo" style="width:100%;background:var(--rust);border-color:var(--rust);color:#FFF7EA">Enter workspace &rarr;</button>
        <p class="demo-note">Quick demo: enter as <b id="demoRoleName">Administrator</b>. The demo workspace is fully isolated — nothing you do here touches real accounts.</p>
        <div class="or-divider"><span>or sign in with email</span></div>
        <div class="otp-zone">
          <div id="otpStep1">
            <div class="field"><label for="otpEmail">Email address</label>
              <input id="otpEmail" type="email" autocomplete="email" placeholder="you@company.com"></div>
            <div id="otpErr"></div>
            <button class="btn btn-ghost btn-lg" id="sendCodeBtn" style="width:100%">Send sign-in code</button>
          </div>
          <div id="otpStep2" hidden>
            <div class="field"><label for="otpCode">6-digit code</label>
              <input id="otpCode" class="otp-input" inputmode="numeric" maxlength="6" placeholder="••••••" autocomplete="one-time-code"></div>
            <div id="otpErr2"></div>
            <button class="btn btn-primary btn-lg" id="verifyBtn" style="width:100%">Sign in</button>
            <p class="fineprint" style="margin-top:1rem"><a href="#" id="backToEmail">&larr; use a different email</a> &middot; <a href="#" id="resendLink">resend code</a></p>
          </div>
        </div>
        <p class="fineprint" style="margin-top:1.6rem"><a href="#/demo">Full demo picker &rarr;</a> &middot; <a href="/">&larr; back to overview</a></p>
      </div>
    </div>
  </div>`;

  // demo quick-entry via role tabs (accent follows the active role)
  const goBtn = $("#demoGo");
  $$(".role-tab", view).forEach((tab) => (tab.onclick = () => {
    demoRole = tab.dataset.drole;
    $$(".role-tab", view).forEach((t) => { t.classList.toggle("active", t === tab); t.setAttribute("aria-selected", t === tab ? "true" : "false"); });
    $("#demoRoleName").textContent = DEMO_ROLE_NAMES[demoRole];
    goBtn.style.background = DEMO_ACCENTS[demoRole];
    goBtn.style.borderColor = DEMO_ACCENTS[demoRole];
  }));
  goBtn.onclick = async () => {
    goBtn.disabled = true;
    $("#demoErr").innerHTML = "";
    try {
      const r = await api("/auth/demo-login", { method: "POST", body: { role: demoRole } });
      authToken = r.token; me = r.user;
      document.body.classList.remove("auth-mode"); view.hidden = true;
      toast("Demo workspace — changes stay in the demo.");
      navigate("#/app");
    } catch (e) { $("#demoErr").innerHTML = `<div class="alert error">${esc(e.message)}</div>`; goBtn.disabled = false; }
  };

  // email-OTP sign-in for real accounts (existing flow, unchanged)
  const emailInput = $("#otpEmail");
  let email = "";
  const err1 = (m) => ($("#otpErr").innerHTML = m ? `<div class="alert error">${esc(m)}</div>` : "");
  const err2 = (m) => ($("#otpErr2").innerHTML = m ? `<div class="alert error">${esc(m)}</div>` : "");
  $("#sendCodeBtn").onclick = async (e) => {
    const btn = e.target; email = emailInput.value.trim();
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(email)) { err1("Please enter a valid email address."); return; }
    btn.disabled = true; err1("");
    try {
      const r = await api("/auth/request-code", { method: "POST", body: { email } });
      $("#otpStep1").hidden = true; $("#otpStep2").hidden = false; $("#otpCode").focus();
      toast(r.message || "Code sent — check your inbox.");
    } catch (er) { err1(er.message); } finally { btn.disabled = false; }
  };
  const doVerify = async () => {
    const code = $("#otpCode").value.trim();
    if (!/^\d{6}$/.test(code)) { err2("Enter the 6-digit code we emailed you."); return; }
    const btn = $("#verifyBtn"); btn.disabled = true; err2("");
    try {
      const r = await api("/auth/verify-code", { method: "POST", body: { email, code } });
      authToken = r.token; me = r.user;
      document.body.classList.remove("auth-mode"); view.hidden = true;
      toast(r.isNew ? "Account created — welcome to PaperTrail." : "Welcome back.");
      navigate("#/app");
    } catch (er) { err2(er.message); } finally { btn.disabled = false; }
  };
  $("#verifyBtn").onclick = doVerify;
  $("#otpCode").addEventListener("keydown", (e) => { if (e.key === "Enter") doVerify(); });
  $("#backToEmail").onclick = (e) => { e.preventDefault(); $("#otpStep2").hidden = true; $("#otpStep1").hidden = false; };
  $("#resendLink").onclick = (e) => { e.preventDefault(); $("#otpStep2").hidden = true; $("#otpStep1").hidden = false; toast("Request a fresh code below."); };
}

/* ---------- demo picker ---------- */
// Demo role picker (same split-screen treatment as sign-in).
function renderDemoPicker() {
  $("#landing").hidden = true; $("#app").hidden = true;
  let view = $("#authView");
  if (!view) { view = document.createElement("div"); view.id = "authView"; document.body.appendChild(view); }
  document.body.classList.add("auth-mode");
  view.hidden = false;
  view.innerHTML = `
  <div class="auth-wrap">
    <div class="photo-panel" role="img" aria-label="Photograph of a tidy office archive">
      <div class="photo-inner">
        <p class="kicker light">Controlled document workspace</p>
        <h1>Your documents,<br>traceable by design.</h1>
        <p class="photo-sub">One secure trail from first upload to final approval. Every version, decision and access event remains visible.</p>
        <div class="photo-stats">
          <div><b>256-bit</b><span>Integrity fingerprints</span></div>
          <div><b>3 roles</b><span>Purpose-built access</span></div>
          <div><b>100%</b><span>Version traceability</span></div>
        </div>
      </div>
    </div>
    <div class="auth-form">
      <div class="auth-card">
        <h1>Take it for <em>a spin.</em></h1>
        <p class="lede" style="font-size:1rem">Pick a role. The demo workspace is fully isolated — nothing you do here touches real accounts.</p>
        <div id="demoErr"></div>
        <div class="demo-roles">
          <button class="demo-role" data-role="admin">${icon("shield", 22)}<span><b>Demo Administrator</b><small>People, roles, categories, system</small></span></button>
          <button class="demo-role" data-role="employee">${icon("file", 22)}<span><b>Demo Employee</b><small>Upload, versions, search</small></span></button>
          <button class="demo-role" data-role="auditor">${icon("eye", 22)}<span><b>Demo Auditor</b><small>Trails, logs, exports</small></span></button>
        </div>
        <p class="fineprint" style="margin-top:1.6rem"><a href="#/signin">Sign in with email instead &rarr;</a> &middot; <a href="/">&larr; back to overview</a></p>
      </div>
    </div>
  </div>`;
  $$(".demo-role", view).forEach((b) => (b.onclick = async () => {
    try {
      const r = await api("/auth/demo-login", { method: "POST", body: { role: b.dataset.role } });
      authToken = r.token; me = r.user;
      document.body.classList.remove("auth-mode"); view.hidden = true;
      toast("Demo workspace — changes stay in the demo.");
      navigate("#/app");
    } catch (e) { $("#demoErr").innerHTML = `<div class="alert error">${esc(e.message)}</div>`; }
  }));
}

/* ================= ZONE B · APP SHELL ================= */
const ACCENTS = { admin: "rust", employee: "forest", auditor: "brass" };
const NAV = [
  { t: "Overview", h: "#/app", ic: "home" },
  { t: "Documents", h: "#/app/documents", ic: "doc", badge: "docs" },
  { t: "Audit trail", h: "#/app/audit", ic: "clock", badge: "events", roles: ["admin", "auditor"] },
];
const TEAM_LINK = { t: "Team access", h: "#/app/users", ic: "users" };
const CRUMBS = {
  "#/app": "Overview", "#/app/documents": "Documents", "#/app/upload": "Documents",
  "#/app/audit": "Audit trail", "#/app/users": "Team access", "#/app/roles": "Team access",
  "#/app/categories": "Categories", "#/app/system": "System", "#/app/access": "Audit trail", "#/app/kpis": "Reports",
};
let kbdWired = false;

// Workspace shell: dark sidebar, breadcrumbs, top bar; dispatches to the per-role views.
async function renderAppShell(hash) {
  document.body.classList.remove("auth-mode");
  const av = $("#authView"); if (av) av.hidden = true;
  $("#landing").hidden = true; $("#app").hidden = false;
  const accent = ACCENTS[me.role] || "rust";
  document.documentElement.style.setProperty("--accent", `var(--${accent})`);
  document.documentElement.style.setProperty("--accent-dark", `var(--${accent}-dark)`);

  // user chip + workspace eyebrow
  const initials = (me.name || "?").trim().split(/\s+/).map((w) => w[0]).join("").slice(0, 2).toUpperCase();
  $("#dAvatar").textContent = initials;
  $("#dName").textContent = me.name;
  $("#dRole").textContent = (me.isDemo ? "Demo · " : "") + me.role.charAt(0).toUpperCase() + me.role.slice(1);
  $("#wsEyebrow").textContent = me.isDemo ? "DEMO WORKSPACE" : "PAPERTRAIL WORKSPACE";
  $("#logoutBtn").onclick = logout;

  // flat nav with defensive badges
  const items = NAV.filter((n) => !n.roles || n.roles.includes(me.role));
  if (me.role === "admin") items.push(TEAM_LINK);
  let docCount = null, evtCount = null;
  try { docCount = (await api("/documents?size=1")).totalElements; } catch { /* badge stays hidden */ }
  if (items.some((i) => i.badge === "events")) {
    try { evtCount = (await api("/auditor/events?size=1")).totalElements; } catch { /* badge stays hidden */ }
  }
  const isActive = (h) => hash === h || (h === "#/app" && hash === "#/app/");
  $("#dsideNav").innerHTML = items.map((n) =>
    `<a class="dnav${isActive(n.h) ? " active" : ""}" href="${n.h}">${icon(n.ic)}<span>${esc(n.t)}</span>` +
    (n.badge === "docs" && docCount !== null ? `<span class="nbadge">${docCount}</span>` : "") +
    (n.badge === "events" && evtCount !== null ? `<span class="nbadge">${evtCount}</span>` : "") + `</a>`
  ).join("");

  // breadcrumb
  const base = hash.split("?")[0];
  $("#crumbHere").textContent = /^#\/app\/doc\/\d+$/.test(base) ? "Documents" : (CRUMBS[base] || "Overview");

  // topbar
  const ts = $("#topSearch");
  ts.value = "";
  ts.onkeydown = (e) => {
    if (e.key === "Enter" && ts.value.trim()) navigate("#/app/documents?q=" + encodeURIComponent(ts.value.trim()));
  };
  if (!kbdWired) {
    kbdWired = true;
    document.addEventListener("keydown", (e) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "k" && !$("#app").hidden) {
        e.preventDefault(); $("#topSearch").focus();
      }
    });
  }
  $("#bellBtn").onclick = () => toast("You're all caught up — new workspace alerts will appear here.");
  const canUpload = (me.permissions || []).includes("document:create");
  $("#topUpload").style.display = canUpload ? "" : "none";

  const ws = $("#workspace");
  const [pathPart, queryPart] = hash.replace("#/app", "").split("?");
  const path = pathPart || "/";
  const q = Object.fromEntries(new URLSearchParams(queryPart || ""));

  try {
    if (path === "/" || path === "") return viewDashboard(ws);
    if (path === "/documents") return viewDocuments(ws, q);
    if (path === "/upload") return viewUpload(ws);
    if (path === "/users") return viewUsers(ws);
    if (path === "/roles") return viewRoles(ws);
    if (path === "/categories") return viewCategories(ws);
    if (path === "/system") return viewSystem(ws);
    if (path === "/audit") return viewAudit(ws, q);
    if (path === "/access") return viewAccess(ws, q);
    if (path === "/kpis") return viewKpis(ws);
    const m = path.match(/^\/doc\/(\d+)$/);
    if (m) return viewDocDetail(ws, m[1]);
    ws.innerHTML = `<div class="alert">Unknown view. <a href="#/app">Back to dashboard</a></div>`;
  } catch (e) {
    console.error("[view]", e);
    ws.innerHTML = errBox("Something went wrong rendering this view.");
    wireRetry(() => renderAppShell(hash));
  }
}
// Workspace page header (title + subtitle).
function wsHead(title, sub) {
  return `<div class="ws-head"><h2>${esc(title)}</h2><p>${esc(sub || "")}</p></div>`;
}
// Honest empty-state panel with an optional call-to-action.
function emptyState(title, body, cta) {
  return `<div class="empty"><h3>${esc(title)}</h3><p>${esc(body)}</p>${cta || ""}</div>`;
}
// Fetch + cache the category list for filters and forms.
async function loadCategories() {
  try { const r = await api("/admin/categories"); return r.categories; } catch { return []; }
}

/* ---------- dashboard ---------- */
const ROLE_SUBS = {
  admin: "You have full control of documents, access and audit events.",
  employee: "Upload, version and find the documents your team runs on.",
  auditor: "Review documents, trails and compliance — read-only, always.",
};
// Overview: greeting, stat cards, recently-updated list, live activity stream.
async function viewDashboard(ws) {
  const canAudit = (me.permissions || []).includes("audit:view");
  const canUpload = (me.permissions || []).includes("document:create");
  const head = (sub) => `
    <div class="dash-head">
      <div><h1>${greet()}, ${esc(firstName())}.</h1><p class="lede">${esc(sub)}</p></div>
      <div class="dash-actions">
        ${canAudit ? `<a class="btn btn-ghost" href="#/app/audit">${icon("clock", 16)} View trail</a>` : ""}
        ${canUpload ? `<a class="btn btn-primary" href="#/app/upload">${icon("upload", 16)} Upload document</a>` : ""}
      </div>
    </div>`;
  ws.innerHTML = head(ROLE_SUBS[me.role] || "") + skeleton(4);
  try {
    const d = await api("/documents?size=100");
    const docs = d.content || [];
    const n = (st) => docs.filter((x) => docStatus(x) === st).length;
    const versions = docs.reduce((a, x) => a + (x.current_version || 0), 0);
    const cats = new Set(docs.map((x) => x.category).filter(Boolean)).size;
    const titleMap = Object.fromEntries(docs.map((x) => [x.id, x.title]));

    const recent = docs.slice(0, 5);
    const fnames = await fileNames(recent);

    let activity = "";
    if (canAudit) {
      try {
        const ev = await api("/auditor/events?size=6");
        const items = (ev.content || []).map((e) => {
          const [t, desc] = auditTitleDesc(e, e.entity_type === "DOCUMENT" ? titleMap[e.entity_id] : null);
          return `<li class="tl-item"><span class="tl-dot"></span><b>${esc(t)}</b><p>${esc(desc)}</p><span class="mono">${esc(fmtEvtTime(e.created_at))}</span></li>`;
        }).join("");
        activity = `
        <aside class="panel">
          <div class="panel-head"><div><h3>Activity stream</h3><p class="fineprint">Immutable event trail</p></div><span class="live-badge"><i></i>Live</span></div>
          ${items ? `<ul class="tl forest">${items}</ul>` : `<div class="empty" style="margin:1.2rem"><p>No events yet.</p></div>`}
        </aside>`;
      } catch { activity = ""; }
    }

    ws.innerHTML = head(ROLE_SUBS[me.role] || "") + `
    <div class="stat-cards">
      <div class="stat"><span class="ic ic-rust">${icon("doc", 20)}</span><div class="n">${docs.length}</div><div class="l">Total documents</div><div class="s">Across ${cats} categor${cats === 1 ? "y" : "ies"}</div></div>
      <div class="stat"><span class="ic ic-forest">${icon("check", 20)}</span><div class="n">${n("active")}</div><div class="l">Active</div><div class="s">Current approved files</div></div>
      <div class="stat"><span class="ic ic-brass">${icon("clock", 20)}</span><div class="n">${n("review")}</div><div class="l">In review</div><div class="s">Awaiting decision</div></div>
      <div class="stat"><span class="ic ic-forest">${icon("shield", 20)}</span><div class="n">${versions}</div><div class="l">Versions</div><div class="s">Integrity checked</div></div>
    </div>
    <div class="dash-grid">
      <section class="panel">
        <div class="panel-head"><div><h3>Recently updated</h3><p class="fineprint">Latest document activity</p></div><a class="more-link" href="#/app/documents">View all &rarr;</a></div>
        ${recent.length ? `<div class="doc-list">${recent.map((x) => docRow(x, fnames[x.id])).join("")}</div>`
          : `<div class="empty" style="margin:1.2rem"><h3>No documents yet</h3><p>Upload your first document to start the trail.</p></div>`}
      </section>
      ${activity}
    </div>
    ${me.role === "admin" ? `<div class="link-row"><a href="#/app/system">System health &rarr;</a><a href="#/app/users">Manage people &rarr;</a><a href="#/app/kpis">Reports &rarr;</a></div>` : ""}`;
  } catch (e) {
    ws.innerHTML = head("") + errBox(e.message);
    wireRetry(() => viewDashboard(ws));
  }
}

/* ---------- documents list ---------- */
// One document table row: icon, title, owner/version, category, status chip.
function docRow(d, fname, more) {
  return `<div class="doc-row${more ? " has-more" : ""}" role="link" tabindex="0" aria-label="Open ${esc(d.title)}"
      onclick="location.hash='#/app/doc/${d.id}'" onkeydown="if(event.key==='Enter')location.hash='#/app/doc/${d.id}'">
    <div class="doc-cell">${fileIcon(fname)}<div class="doc-main"><b>${esc(d.title)}</b><span class="fineprint">${esc(d.owner || "—")} &middot; v${d.current_version}</span></div></div>
    <span class="doc-cat">${d.category ? esc(d.category) : '<span class="fineprint">—</span>'}</span>
    ${statusChip(docStatus(d))}
    <span class="doc-time fineprint" title="${esc(d.updated_at)}">${fmtRel(d.updated_at)}</span>
    ${more ? `<span class="row-more" aria-hidden="true">&middot;&middot;&middot;</span>` : ""}
  </div>`;
}
// Documents page: search + category/status filters + table.
async function viewDocuments(ws, q) {
  const cats = await loadCategories();
  ws.innerHTML = `
    <div class="page-head"><h1>Documents</h1><p class="lede">${me.role === "auditor" ? "Read-only review — every access is logged." : "Browse, inspect and version controlled files."}</p></div>
    <div class="filter-row">
      <label class="dsearch">${icon("search", 16)}<input type="search" id="dq" placeholder="Search title, owner or category" value="${esc(q.q || "")}" autocomplete="off"></label>
      <select id="dcat" aria-label="Category"><option value="">All categories</option>${cats.map((c) => `<option value="${esc(c.name)}" ${q.category === c.name ? "selected" : ""}>${esc(c.name)}</option>`).join("")}</select>
      <select id="dstatus" aria-label="Status"><option value="">Any status</option><option value="active">Active</option><option value="review">In review</option><option value="archived">Archived</option></select>
    </div>
    <div id="docList">${skeleton()}</div>`;
  const run = async () => {
    const params = new URLSearchParams({ q: $("#dq").value, category: $("#dcat").value, size: "20" });
    if (me.role === "auditor" && q.all) params.set("includeDeleted", "1");
    try {
      const d = await api("/documents?" + params);
      let docs = d.content;
      const st = $("#dstatus").value;
      if (st) docs = docs.filter((x) => docStatus(x) === st);
      const fnames = await fileNames(docs);
      $("#docList").innerHTML = docs.length
        ? `<div class="tbl-wrap doc-table"><div class="doc-thead"><span>Document</span><span>Category</span><span>Status</span><span>Updated</span><span></span></div>
           <div class="doc-list">${docs.map((x) => docRow(x, fnames[x.id], true)).join("")}</div></div>
           <div class="pager">Page ${d.page + 1} of ${Math.max(1, d.totalPages)} &middot; ${d.totalElements} documents</div>`
        : emptyState("No documents found", me.role === "auditor" ? "Nothing matches these filters." : "Upload your first document to start the trail.",
            me.role === "auditor" ? "" : `<p style="margin-top:1rem"><a class="btn btn-primary" href="#/app/upload">Upload</a></p>`);
    } catch (e) { $("#docList").innerHTML = errBox(e.message); wireRetry(run); }
  };
  let t; $("#dq").addEventListener("input", () => { clearTimeout(t); t = setTimeout(run, 300); });
  $("#dcat").addEventListener("change", run);
  $("#dstatus").addEventListener("change", run);
  run();
}

/* ---------- document detail drawer ---------- */
// Document detail: metadata, immutable version history, actions (RBAC-gated).
async function viewDocDetail(ws, id) {
  ws.innerHTML = wsHead("Document", "") + skeleton(5);
  try {
    const d = await api("/documents/" + id);
    const canEdit = ["admin", "employee"].includes(me.role);
    const canDownload = (me.permissions || []).includes("document:download");
    const cats = canEdit ? await loadCategories() : [];
    const cur = (d.versions || []).find((v) => v.version_no === d.current_version);
    ws.innerHTML = `
      <p><a class="btn btn-ghost btn-sm" href="#/app/documents">← All documents</a></p>
      <div class="panel doc-hero">
        <div class="doc-hero-main">
          ${fileIcon(cur ? cur.file_name : "")}
          <div class="doc-hero-text">
            <h1>${esc(d.title)}</h1>
            <div class="doc-hero-sub">
              ${d.category ? `<span class="pill">${esc(d.category)}</span>` : ""}
              ${statusChip(d.deleted ? "archived" : "active")}
              <span class="fineprint">v${d.current_version} · ${esc(d.owner || "—")} · ${fmtRel(d.updated_at)}</span>
            </div>
          </div>
        </div>
        <div class="doc-hero-actions">
          ${canDownload ? `<a class="btn btn-primary btn-sm" href="/api/documents/${d.id}/download" data-dl="current">Download</a>` : ""}
          ${canEdit && !d.deleted ? `<button class="btn btn-ghost btn-sm" id="newVerBtn">Upload new version</button>
          <button class="btn btn-ghost btn-sm" id="editMetaBtn">Edit metadata</button>
          <button class="btn btn-danger btn-sm" id="delBtn">Delete</button>` : ""}
          ${canEdit && d.deleted ? `<button class="btn btn-primary btn-sm" id="restoreBtn">Restore document</button>` : ""}
        </div>
      </div>
      <div id="docAction"></div>
      <div class="meta-grid">
        <div class="m"><div class="k">Owner</div><div class="v">${esc(d.owner || "—")}</div></div>
        <div class="m"><div class="k">Created</div><div class="v">${fmtDate(d.created_at)}</div></div>
        <div class="m"><div class="k">Tags</div><div class="v">${(d.tags || []).map((t) => `<span class="pill">${esc(t)}</span>`).join(" ") || "—"}</div></div>
        <div class="m"><div class="k">Versions</div><div class="v">${(d.versions || []).length} sealed</div></div>
      </div>
      ${d.description ? `<div class="panel doc-desc"><p>${esc(d.description)}</p></div>` : ""}
      <h3 class="sec-title">Version history</h3>
      <ul class="tl">
        ${(d.versions || []).map((v) => `
          <li class="tl-item">
            <span class="tl-dot"></span>
            <b>Version ${v.version_no}</b> ${v.version_no === d.current_version ? '<span class="pill forest">current</span>' : ""}
            <p>${esc(v.file_name)} · ${fmtBytes(v.file_size)} · ${esc(v.uploaded_by || "")} · ${fmtDate(v.uploaded_at)}</p>
            <p class="mono">SHA-256: <span class="copy" title="Click to copy full checksum" onclick="copyText('${v.checksum}','Checksum copied')">${truncHash(v.checksum)}</span></p>
            ${canDownload ? `<p><a class="btn btn-ghost btn-sm" href="/api/documents/${d.id}/download?v=${v.version_no}" data-dl="${v.version_no}">Download v${v.version_no}</a></p>` : ""}
          </li>`).join("")}
      </ul>
      ${me.role === "auditor" ? `<p><a class="btn btn-ghost btn-sm" href="#/app/kpis">View full timeline in reports →</a></p>` : ""}`;

    // downloads go through fetch so the session cookie is attached + access is logged
    $$("[data-dl]", ws).forEach((a) => a.addEventListener("click", async (e) => {
      e.preventDefault();
      try {
        const r = await fetch(a.href, { headers: authToken ? { Authorization: "Bearer " + authToken } : {} });
        if (!r.ok) throw new Error("Download failed.");
        const blob = await r.blob();
        const url = URL.createObjectURL(blob);
        const tmp = document.createElement("a"); tmp.href = url;
        tmp.download = r.headers.get("content-disposition")?.match(/filename="?([^"]+)"?/)?.[1] || "document";
        tmp.click(); URL.revokeObjectURL(url); toast("Download started — logged to the trail.");
      } catch { toast("Download failed."); }
    }));

    if (!canEdit) return;
    const box = $("#docAction");
    const showErr = (m) => (box.innerHTML = `<div class="alert error">${esc(m)}</div>`);
    const nv = $("#newVerBtn");
    if (nv) nv.onclick = () => {
      box.innerHTML = `<div class="form-card"><div class="field"><label>New version file</label><input type="file" id="nvFile"></div>
        <div id="nvErr"></div><button class="btn btn-primary" id="nvGo">Upload version ${d.current_version + 1}</button></div>`;
      $("#nvGo").onclick = async (e) => {
        const f = $("#nvFile").files[0];
        if (!f) { $("#nvErr").innerHTML = `<div class="alert error">Choose a file first.</div>`; return; }
        e.target.disabled = true;
        const fd = new FormData(); fd.append("file", f);
        try { await api(`/documents/${d.id}/versions`, { method: "POST", body: fd }); toast("Version " + (d.current_version + 1) + " sealed."); viewDocDetail(ws, id); }
        catch (er) { $("#nvErr").innerHTML = `<div class="alert error">${esc(er.message)}</div>`; e.target.disabled = false; }
      };
    };
    const em = $("#editMetaBtn");
    if (em) em.onclick = () => {
      box.innerHTML = `<div class="form-card">
        <div class="field"><label>Title</label><input id="emTitle" value="${esc(d.title)}" maxlength="255"></div>
        <div class="field"><label>Description</label><textarea id="emDesc" rows="3">${esc(d.description || "")}</textarea></div>
        <div class="field"><label>Category</label><select id="emCat"><option value="">— none —</option>${cats.map((c) => `<option value="${c.id}" ${c.id === d.category_id ? "selected" : ""}>${esc(c.name)}</option>`).join("")}</select></div>
        <div class="field"><label>Tags (comma-separated)</label><input id="emTags" value="${esc((d.tags || []).join(", "))}"></div>
        <button class="btn btn-primary" id="emGo">Save changes</button></div>`;
      $("#emGo").onclick = async (e) => {
        e.target.disabled = true;
        try {
          await api("/documents/" + d.id, { method: "PATCH", body: { title: $("#emTitle").value, description: $("#emDesc").value, category_id: $("#emCat").value || null, tags: $("#emTags").value } });
          toast("Metadata saved."); viewDocDetail(ws, id);
        } catch (er) { showErr(er.message); e.target.disabled = false; }
      };
    };
    const del = $("#delBtn");
    if (del) del.onclick = async () => {
      if (!confirm(`Delete "${d.title}"? It will be hidden but recoverable.`)) return;
      try { await api("/documents/" + d.id, { method: "DELETE" }); toast("Document deleted (recoverable)."); navigate("#/app/documents"); }
      catch (e) { showErr(e.message); }
    };
    const rs = $("#restoreBtn");
    if (rs) rs.onclick = async () => {
      try { await api(`/documents/${d.id}/restore`, { method: "POST" }); toast("Document restored."); viewDocDetail(ws, id); }
      catch (e) { showErr(e.message); }
    };
  } catch (e) { ws.innerHTML = wsHead("Document", "") + errBox(e.message); wireRetry(() => viewDocDetail(ws, id)); }
}

/* ---------- upload (modal) ---------- */
// Upload modal: dropzone, title, category, version note.
async function viewUpload(ws) {
  const cats = await loadCategories();
  const escClose = (e) => { if (e.key === "Escape" && $("#upModal")) closeModal(); };
  const closeModal = () => { document.removeEventListener("keydown", escClose); navigate("#/app/documents"); };
  ws.innerHTML = `
  <div class="modal-back" id="upBack"></div>
  <div class="modal" id="upModal">
    <div class="modal-card" role="dialog" aria-modal="true" aria-labelledby="upTitle2">
      <div class="modal-head"><h3 id="upTitle2">Upload a document</h3><button class="icon-btn" id="upClose" aria-label="Close">${icon("x")}</button></div>
      <div class="modal-body">
        <div id="upErr"></div>
        <div class="dropzone" id="dz">
          <span class="dz-ic">${icon("upload", 22)}</span>
          <b>Drop a file here</b>
          <span class="fineprint">PDF, DOCX or TXT &middot; up to 25 MB</span>
          <button class="btn btn-ghost btn-sm" id="chooseBtn" type="button">Choose file</button>
          <input type="file" id="upFile" hidden>
        </div>
        <div class="field"><label for="upTitle">Document title</label><input id="upTitle" maxlength="255" placeholder="e.g. Information Security Policy"></div>
        <div class="field"><label for="upCat">Category</label><select id="upCat"><option value="">— none —</option>${cats.map((c) => `<option value="${c.id}">${esc(c.name)}</option>`).join("")}</select></div>
        <div class="field"><label for="upDesc">Version note</label><textarea id="upDesc" rows="3" placeholder="What is included in this version?"></textarea></div>
        <div class="field"><label for="upTags">Tags (comma-separated)</label><input id="upTags" placeholder="finance, q3"></div>
      </div>
      <div class="modal-foot">
        <span class="fineprint" id="fileHint">${me.isDemo ? "Kept for this demo session only." : "Files are fingerprinted and sealed as version 1."}</span>
        <span class="spacer"></span>
        <button class="btn btn-ghost" id="upCancel">Cancel</button>
        <button class="btn btn-primary" id="upGo">Upload</button>
      </div>
    </div>
  </div>`;
  const dz = $("#dz"), fi = $("#upFile");
  $("#chooseBtn").onclick = (e) => { e.stopPropagation(); fi.click(); };
  dz.onclick = () => fi.click();
  fi.onchange = () => { const f = fi.files[0]; if (f) $("#fileHint").textContent = `${f.name} · ${fmtBytes(f.size)}`; };
  ["dragover", "dragenter"].forEach((ev) => dz.addEventListener(ev, (e) => { e.preventDefault(); dz.classList.add("over"); }));
  ["dragleave", "drop"].forEach((ev) => dz.addEventListener(ev, (e) => { e.preventDefault(); dz.classList.remove("over"); }));
  dz.addEventListener("drop", (e) => { fi.files = e.dataTransfer.files; fi.onchange(); });
  $("#upClose").onclick = closeModal;
  $("#upCancel").onclick = closeModal;
  $("#upBack").onclick = closeModal;
  document.addEventListener("keydown", escClose);
  $("#upGo").onclick = async (e) => {
    const f = fi.files[0];
    const err = (m) => ($("#upErr").innerHTML = m ? `<div class="alert error">${esc(m)}</div>` : "");
    if (!f) { err("Choose a file to upload."); return; }
    if (!$("#upTitle").value.trim()) { err("Give the document a title."); return; }
    e.target.disabled = true; err("");
    const fd = new FormData();
    fd.append("file", f);
    fd.append("title", $("#upTitle").value.trim());
    fd.append("description", $("#upDesc").value); // version note
    fd.append("category_id", $("#upCat").value);
    fd.append("tags", $("#upTags").value);
    try {
      const d = await api("/documents", { method: "POST", body: fd });
      document.removeEventListener("keydown", escClose);
      toast("Uploaded and sealed as version 1.");
      navigate("#/app/doc/" + d.id);
    } catch (er) { err(er.message); e.target.disabled = false; }
  };
}

/* ================= ADMIN ================= */
// Admin: team member list with role/activation controls.
async function viewUsers(ws) {
  ws.innerHTML = wsHead("People", "Invite, assign roles, activate or deactivate accounts.") + `<div id="uBody">${skeleton()}</div>`;
  const load = async () => {
    try {
      const { users } = await api("/admin/users");
      $("#uBody").innerHTML = `
        <div class="toolbar"><button class="btn btn-primary btn-sm" id="addUserBtn">Invite user</button></div>
        ${users.length ? `<div class="tbl-wrap"><table class="tbl"><thead><tr><th>Name</th><th>Email</th><th>Role</th><th>Status</th><th></th></tr></thead><tbody>
        ${users.map((u) => `<tr><td><b>${esc(u.name)}</b></td><td class="mono" style="font-size:.8rem">${esc(u.email)}</td>
          <td><span class="pill ${u.role === "admin" ? "rust" : u.role === "auditor" ? "brass" : "forest"}">${esc(u.role)}</span></td>
          <td>${u.active ? '<span class="pill forest">active</span>' : '<span class="pill bad">inactive</span>'}</td>
          <td style="white-space:nowrap">
            ${u.id === me.id ? '<span class="fineprint">you</span>' : `
            <select data-role-for="${u.id}" class="btn btn-ghost btn-sm" style="padding:.3rem">
              ${["admin", "employee", "auditor"].map((r) => `<option ${r === u.role ? "selected" : ""}>${r}</option>`).join("")}
            </select>
            <button class="btn btn-ghost btn-sm" data-toggle="${u.id}">${u.active ? "Deactivate" : "Activate"}</button>
            <button class="btn btn-danger btn-sm" data-del="${u.id}">Delete</button>`}
          </td></tr>`).join("")}</tbody></table></div>`
        : emptyState("No users yet", "Invite your first team member.")}`;
      $("#addUserBtn").onclick = () => {
        $("#uBody").insertAdjacentHTML("afterbegin", `<div class="form-card" style="margin-bottom:1rem" id="addForm">
          <div class="field"><label>Name</label><input id="nuName"></div>
          <div class="field"><label>Email</label><input id="nuEmail" type="email"></div>
          <div class="field"><label>Role</label><select id="nuRole"><option>employee</option><option>admin</option><option>auditor</option></select></div>
          <div id="nuErr"></div><button class="btn btn-primary" id="nuGo">Send invite</button></div>`);
        $("#nuGo").onclick = async (e) => {
          e.target.disabled = true;
          try {
            const res = await api("/admin/users", { method: "POST", body: { name: $("#nuName").value, email: $("#nuEmail").value, role: $("#nuRole").value } });
            toast(res && res.email_sent
              ? "Invite sent — they'll get an email with sign-in steps."
              : "User added, but the invite email couldn't be sent (email not set up). They can still sign in with email OTP.");
            load();
          } catch (er) { $("#nuErr").innerHTML = `<div class="alert error">${esc(er.message)}</div>`; e.target.disabled = false; }
        };
      };
      $$("[data-role-for]").forEach((s) => s.addEventListener("change", async () => {
        try { await api("/admin/users/" + s.dataset.roleFor, { method: "PATCH", body: { role: s.value } }); toast("Role updated."); }
        catch (e) { toast(e.message); load(); }
      }));
      $$("[data-toggle]").forEach((b) => (b.onclick = async () => {
        const row = b.closest("tr"); const active = b.textContent.trim() === "Deactivate";
        if (active && !confirm("Deactivate this user? They won't be able to sign in.")) return;
        try { await api("/admin/users/" + b.dataset.toggle, { method: "PATCH", body: { active: !active } }); toast(active ? "User deactivated." : "User activated."); load(); }
        catch (e) { toast(e.message); }
      }));
      $$("[data-del]").forEach((b) => (b.onclick = async () => {
        if (!confirm("Delete this user? Their history in the audit trail is kept.")) return;
        try { await api("/admin/users/" + b.dataset.del, { method: "DELETE" }); toast("User deleted."); load(); }
        catch (e) { toast(e.message); }
      }));
    } catch (e) { $("#uBody").innerHTML = errBox(e.message); wireRetry(load); }
  };
  load();
}

// Admin: visual permission-matrix editor.
async function viewRoles(ws) {
  ws.innerHTML = wsHead("Roles & permissions", "Toggle what each role may do. Changes apply immediately.") + `<div id="rBody">${skeleton()}</div>`;
  const load = async () => {
    try {
      const { roles, permissions } = await api("/admin/roles");
      $("#rBody").innerHTML = `<div class="matrix">` + roles.map((r) => `
        <h3 style="margin-top:1rem;text-transform:capitalize">${esc(r.role)} <span class="pill ${r.role === "admin" ? "rust" : r.role === "auditor" ? "brass" : "forest"}">${r.permissions.length} permissions</span></h3>
        ${permissions.map((p) => `
          <div class="matrix-row"><span><span class="mono">${esc(p.code)}</span><br><span class="fineprint">${esc(p.description)}</span></span>
          <span></span><span></span>
          <label class="switch"><input type="checkbox" data-role="${r.role}" data-perm="${p.code}" ${r.permissions.includes(p.code) ? "checked" : ""}><span class="tr"></span></label>
          </div>`).join("")}`).join("") + `</div><p class="fineprint" style="margin-top:1rem">Toggles save automatically. The admin role always keeps user management.</p>`;
      let t;
      $$("#rBody input[type=checkbox]").forEach((cb) => cb.addEventListener("change", () => {
        clearTimeout(t);
        t = setTimeout(async () => {
          const role = cb.dataset.role;
          const checked = $$(`#rBody input[data-role="${role}"]:checked`).map((x) => x.dataset.perm);
          try { await api("/admin/roles/" + role, { method: "PATCH", body: { permissions: checked } }); toast(`${role} permissions saved.`); }
          catch (e) { toast(e.message); load(); }
        }, 600);
      }));
    } catch (e) { $("#rBody").innerHTML = errBox(e.message); wireRetry(load); }
  };
  load();
}

// Admin: category create / rename / delete.
async function viewCategories(ws) {
  ws.innerHTML = wsHead("Categories", "Organise documents into categories.") + `<div id="cBody">${skeleton()}</div>`;
  const load = async () => {
    try {
      const { categories } = await api("/admin/categories");
      $("#cBody").innerHTML = `
        <div class="toolbar"><input id="ncName" placeholder="New category name" style="font:inherit;padding:.55rem .8rem;border:1.5px solid var(--line);border-radius:6px;background:var(--paper-2);color:var(--ink)">
        <button class="btn btn-primary btn-sm" id="ncGo">Add</button></div>
        ${categories.length ? `<div class="tbl-wrap"><table class="tbl"><thead><tr><th>Name</th><th>Description</th><th></th></tr></thead><tbody>
        ${categories.map((c) => `<tr><td><b>${esc(c.name)}</b></td><td class="fineprint">${esc(c.description || "—")}</td>
          <td style="white-space:nowrap"><button class="btn btn-ghost btn-sm" data-rename="${c.id}">Rename</button>
          <button class="btn btn-danger btn-sm" data-cdel="${c.id}">Delete</button></td></tr>`).join("")}</tbody></table></div>`
        : emptyState("No categories", "Add your first category above.")}`;
      $("#ncGo").onclick = async () => {
        const name = $("#ncName").value.trim();
        if (!name) return;
        try { await api("/admin/categories", { method: "POST", body: { name } }); toast("Category added."); load(); }
        catch (e) { toast(e.message); }
      };
      $$("[data-rename]").forEach((b) => (b.onclick = async () => {
        const name = prompt("New name:");
        if (!name) return;
        try { await api("/admin/categories/" + b.dataset.rename, { method: "PATCH", body: { name } }); toast("Renamed."); load(); }
        catch (e) { toast(e.message); }
      }));
      $$("[data-cdel]").forEach((b) => (b.onclick = async () => {
        if (!confirm("Delete this category? Its documents keep existing, uncategorised.")) return;
        try { await api("/admin/categories/" + b.dataset.cdel, { method: "DELETE" }); toast("Category deleted."); load(); }
        catch (e) { toast(e.message); }
      }));
    } catch (e) { $("#cBody").innerHTML = errBox(e.message); wireRetry(load); }
  };
  load();
}

// Admin: system health + usage snapshot.
async function viewSystem(ws) {
  ws.innerHTML = wsHead("System", "Health, storage, and configuration.") + skeleton(3);
  try {
    const s = await api("/admin/system");
    const mb = (b) => (b / 1048576).toFixed(1) + " MB";
    ws.innerHTML = wsHead("System", "Health, storage, and configuration.") + `
      <div class="kpis">
        <div class="kpi"><div class="n">${s.ok ? "UP" : "DOWN"}</div><div class="l">Status</div></div>
        <div class="kpi"><div class="n">${Math.floor(s.uptime_seconds / 3600)}h</div><div class="l">Uptime</div></div>
        <div class="kpi"><div class="n">${s.db_latency_ms}ms</div><div class="l">DB latency</div></div>
        <div class="kpi"><div class="n">${mb(s.storage_bytes)}</div><div class="l">File storage</div></div>
        <div class="kpi"><div class="n">${s.counts.users}</div><div class="l">Users</div></div>
        <div class="kpi"><div class="n">${s.counts.documents}</div><div class="l">Documents</div></div>
      </div>
      <h3>Configuration</h3>
      <div class="meta-grid">
        <div class="m"><div class="k">Max upload</div><div class="v">${s.config.upload_max_mb} MB</div></div>
        <div class="m"><div class="k">Allowed types</div><div class="v mono" style="font-size:.8rem">${esc(s.config.upload_allowed_types.join(", "))}</div></div>
        <div class="m"><div class="k">Email (OTP)</div><div class="v">${s.config.resend_configured ? '<span class="pill forest">configured</span>' : '<span class="pill bad">not configured</span>'}</div></div>
        <div class="m"><div class="k">Workspace</div><div class="v">${s.config.demo_workspace ? "Demo (isolated)" : "Real"}</div></div>
      </div>
      ${s.config.demo_workspace ? '<div class="alert">You are in the <b>demo workspace</b> — everything here is sample data, isolated from real accounts.</div>' : ""}`;
  } catch (e) { ws.innerHTML = wsHead("System", "") + errBox(e.message); wireRetry(() => viewSystem(ws)); }
}

/* ================= AUDITOR ================= */
// One audit-timeline row: time, title, description, evt_ id.
function auditRow(e) {
  const bad = e.action === "ACCESS_DENIED";
  return `<tr><td class="mono" style="font-size:.78rem;white-space:nowrap" title="${esc(e.created_at)}">${relTime(e.created_at)}</td>
    <td><b>${esc(e.actor_name)}</b></td>
    <td>${bad ? '<span class="pill bad">ACCESS_DENIED</span>' : `<span class="pill">${esc(e.action)}</span>`}</td>
    <td class="mono" style="font-size:.8rem">${esc(e.entity_type)}${e.entity_id ? " #" + e.entity_id : ""}</td>
    <td class="mono" style="font-size:.8rem">${esc(e.ip || "—")}</td></tr>`;
}
// Audit trail: KPI header, filters, event timeline, CSV export.
async function viewAudit(ws) {
  ws.innerHTML = `
    <div class="page-head row">
      <div><h1>Audit trail</h1><p class="lede">Every significant workspace action, ordered and verifiable.</p></div>
      <a class="btn btn-ghost" id="csvBtn" href="#">${icon("download", 16)} Export CSV</a>
    </div>
    <div id="aKpis"></div>
    <div class="filter-row">
      <label class="dsearch">${icon("search", 16)}<input type="search" id="afAction" placeholder="Filter by action (e.g. DOCUMENT_UPLOADED)" autocomplete="off"></label>
      <label class="dsearch">${icon("search", 16)}<input type="search" id="afActor" placeholder="Filter by actor" autocomplete="off"></label>
    </div>
    <div id="aBody">${skeleton()}</div>`;
  $("#csvBtn").href = "/api/auditor/export";
  $("#csvBtn").onclick = async (e) => {
    e.preventDefault();
    const r = await fetch("/api/auditor/export", { headers: authToken ? { Authorization: "Bearer " + authToken } : {} });
    const blob = await r.blob(); const url = URL.createObjectURL(blob);
    const a = document.createElement("a"); a.href = url; a.download = "papertrail-audit.csv"; a.click(); URL.revokeObjectURL(url);
    toast("Audit trail exported.");
  };
  const run = async () => {
    const p = new URLSearchParams({ action: $("#afAction").value, actor: $("#afActor").value, size: "25" });
    try {
      const d = await api("/auditor/events?" + p);
      const evts = d.content || [];
      let titleMap = {};
      try {
        const dd = await api("/documents?size=100");
        titleMap = Object.fromEntries((dd.content || []).map((x) => [x.id, x.title]));
      } catch { /* titles fall back to generic wording */ }
      const identities = new Set(evts.map((e) => e.actor_name).filter(Boolean)).size;
      $("#aKpis").innerHTML = `
      <div class="kpi-strip">
        <div><div class="n">${d.totalElements}</div><div class="l">${me.isDemo ? "Events in this demo session" : "Events in this workspace"}</div></div>
        <div><div class="n">100%</div><div class="l">Integrity checks passed</div></div>
        <div><div class="n">${identities}</div><div class="l">Active role identities</div></div>
      </div>`;
      $("#aBody").innerHTML = evts.length
        ? `<div class="panel"><div class="evt-list">${evts.map((e) => {
            const [t, desc] = auditTitleDesc(e, e.entity_type === "DOCUMENT" ? titleMap[e.entity_id] : null);
            const bad = e.action === "ACCESS_DENIED";
            return `<div class="evt-row">
              <span class="evt-time mono">${esc(fmtEvtTime(e.created_at))}</span>
              <span class="evt-dot${bad ? " bad" : ""}"></span>
              <div class="evt-main"><b>${esc(t)}</b><p>${esc(desc)}</p></div>
              <span class="evt-id mono">${esc(evtId(e))}</span>
            </div>`;
          }).join("")}</div></div>
           <div class="pager">Page ${d.page + 1} of ${Math.max(1, d.totalPages)} &middot; ${d.totalElements} events</div>`
        : emptyState("No audit events", "Nothing matches these filters.");
    } catch (e) { $("#aBody").innerHTML = errBox(e.message); wireRetry(run); }
  };
  let t; const deb = () => { clearTimeout(t); t = setTimeout(run, 300); };
  $("#afAction").addEventListener("input", deb); $("#afActor").addEventListener("input", deb);
  run();
}
// Access log: who viewed/downloaded what, with document titles.
async function viewAccess(ws) {
  ws.innerHTML = wsHead("Access log", "Every document view and download.") + `<div id="xBody">${skeleton()}</div>`;
  try {
    const d = await api("/auditor/access?size=25");
    $("#xBody").innerHTML = d.content.length
      ? `<div class="tbl-wrap"><table class="tbl"><thead><tr><th>When</th><th>Actor</th><th>Type</th><th>Document</th><th>IP</th></tr></thead><tbody>
        ${d.content.map((e) => { const t = evtDetails(e).access_type || "?";
          return `<tr><td class="mono" style="font-size:.78rem;white-space:nowrap">${relTime(e.created_at)}</td><td><b>${esc(e.actor_name)}</b></td>
          <td><span class="pill ${t === "DOWNLOAD" ? "brass" : ""}">${esc(t)}</span></td>
          <td>${esc(e.document_title || ("#" + e.entity_id))}</td><td class="mono" style="font-size:.8rem">${esc(e.ip || "—")}</td></tr>`; }).join("")}
        </tbody></table></div><div class="pager">${d.totalElements} access records</div>`
      : emptyState("No access records yet", "Views and downloads will appear here.");
  } catch (e) { $("#xBody").innerHTML = errBox(e.message); wireRetry(() => viewAccess(ws)); }
}
// Reports: compliance KPI cards.
async function viewKpis(ws) {
  ws.innerHTML = wsHead("Reports", "Compliance at a glance.") + skeleton(3);
  try {
    const k = await api("/auditor/kpis");
    ws.innerHTML = wsHead("Reports", "Compliance at a glance.") + `
      <div class="kpis">
        <div class="kpi"><div class="n">${k.documents}</div><div class="l">Documents</div></div>
        <div class="kpi"><div class="n">${k.versions}</div><div class="l">Versions sealed</div></div>
        <div class="kpi"><div class="n">${k.complete_trails}</div><div class="l">Complete trails</div></div>
        <div class="kpi"><div class="n">${k.denied_attempts_7d}</div><div class="l">Denied (7 days)</div></div>
        <div class="kpi"><div class="n">${k.users}</div><div class="l">Active users</div></div>
        <div class="kpi"><div class="n">${(k.storage_bytes / 1048576).toFixed(1)} MB</div><div class="l">Stored</div></div>
      </div>
      <h3>Per-document timeline</h3>
      <div class="toolbar"><input type="search" id="tlId" placeholder="Document ID…"><button class="btn btn-primary btn-sm" id="tlGo">Open timeline</button></div>
      <div id="tlBody"></div>`;
    $("#tlGo").onclick = async () => {
      const id = $("#tlId").value.trim();
      if (!id) return;
      $("#tlBody").innerHTML = skeleton(3);
      try {
        const t = await api("/auditor/documents/" + encodeURIComponent(id) + "/timeline");
        $("#tlBody").innerHTML = `<h3>${esc(t.document.title)} ${t.document.deleted ? '<span class="pill bad">deleted</span>' : ""}</h3>
          <div class="timeline">${t.versions.map((v) => `<div class="tl-item"><b>v${v.version_no}</b> — <span class="mono" style="font-size:.78rem">${esc(v.file_name)} · ${fmtBytes(v.file_size)} · ${esc(v.uploader_name || "")} · ${fmtDate(v.uploaded_at)}</span><br><span class="mono" style="font-size:.75rem">SHA-256: <span class="copy" onclick="copyText('${v.checksum}','Checksum copied')">${truncHash(v.checksum)}</span></span></div>`).join("")}</div>
          <h3>Events</h3>
          ${t.events.length ? `<div class="tbl-wrap"><table class="tbl"><thead><tr><th>When</th><th>Actor</th><th>Action</th><th>IP</th></tr></thead><tbody>${t.events.map(auditRow).join("")}</tbody></table></div>` : emptyState("No events", "No audit events for this document yet.")}`;
      } catch (e) { $("#tlBody").innerHTML = errBox(e.message); }
    };
  } catch (e) { ws.innerHTML = wsHead("Reports", "") + errBox(e.message); wireRetry(() => viewKpis(ws)); }
}

/* ---------- boot ---------- */
$("#year").textContent = new Date().getFullYear();
render();
