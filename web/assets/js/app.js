/* parclips web app */
(function () {
  "use strict";
  const S = window.ParclipsStore;
  const $ = (s, r = document) => r.querySelector(s);
  const $$ = (s, r = document) => [...r.querySelectorAll(s)];
  const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const reduce = matchMedia("(prefers-reduced-motion: reduce)").matches;

  const I = {
    copy: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.3" stroke-linecap="round" stroke-linejoin="round"><rect x="8" y="8" width="12" height="12" rx="3"/><path d="M16 8V6.5A2.5 2.5 0 0 0 13.5 4h-7A2.5 2.5 0 0 0 4 6.5v7A2.5 2.5 0 0 0 6.5 16H8"/></svg>',
    check: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.8" stroke-linecap="round" stroke-linejoin="round"><path d="m5 12.5 4.5 4.5L19 7.5"/></svg>',
    pin: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linejoin="round"><path d="M12 3.5l2.5 5.2 5.7.8-4.1 4 1 5.7-5.1-2.7-5.1 2.7 1-5.7-4.1-4 5.7-.8z"/></svg>',
    del: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M5 7h14M10 7V5h4v2M7 7l1 12a2 2 0 0 0 2 2h4a2 2 0 0 0 2-2l1-12"/></svg>',
    text: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.3" stroke-linecap="round"><path d="M5 6h14M5 11h14M5 16h9"/></svg>',
    phone: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"><rect x="7" y="3" width="10" height="18" rx="2.5"/><path d="M11 17.5h2"/></svg>',
    laptop: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><rect x="5" y="5" width="14" height="10" rx="1.5"/><path d="M3 19h18"/></svg>',
    pc: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"><rect x="4" y="4" width="16" height="12" rx="2"/><path d="M12 16v4M8 20h8"/></svg>',
    gear: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.6 1.6 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.6 1.6 0 0 0-1.8-.3 1.6 1.6 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.6 1.6 0 0 0-1-1.5 1.6 1.6 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.6 1.6 0 0 0 .3-1.8 1.6 1.6 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.6 1.6 0 0 0 1.5-1 1.6 1.6 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.6 1.6 0 0 0 1.8.3H9a1.6 1.6 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.6 1.6 0 0 0 1 1.5 1.6 1.6 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.6 1.6 0 0 0-.3 1.8V9a1.6 1.6 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.6 1.6 0 0 0-1.5 1z"/></svg>',
  };

  const st = { clips: [], f: "all", q: "", fresh: new Set(), ready: false, mode: "local", user: null, open: new Set() };
  const FILTERS = [["all", "All"], ["pinned", "Pinned"], ["link", "Links"], ["text", "Text"]];
  const TITLES = { all: "All clips", pinned: "Pinned", link: "Links", text: "Text" };

  /* ---------- time ---------- */
  const fmtTime = (d) => d.toLocaleTimeString([], { hour: "numeric", minute: "2-digit" });
  const dayKey = (d) => d.getFullYear() + "-" + d.getMonth() + "-" + d.getDate();
  function dayLabel(d) {
    const now = new Date(), t0 = new Date(now.getFullYear(), now.getMonth(), now.getDate());
    const diff = Math.round((t0 - new Date(d.getFullYear(), d.getMonth(), d.getDate())) / 864e5);
    if (diff <= 0) return "Today";
    if (diff === 1) return "Yesterday";
    if (diff < 7) return d.toLocaleDateString([], { weekday: "long" });
    return d.toLocaleDateString([], { weekday: "short", month: "short", day: "numeric", year: d.getFullYear() === now.getFullYear() ? undefined : "numeric" });
  }
  function when(iso) {
    const d = new Date(iso), l = dayLabel(d);
    return l === "Today" ? fmtTime(d) : l + ", " + fmtTime(d);
  }
  function ago(iso) {
    const s = (Date.now() - new Date(iso)) / 1e3;
    if (s < 60) return "just now";
    if (s < 3600) return Math.floor(s / 60) + " min ago";
    if (s < 86400) return Math.floor(s / 3600) + " h ago";
    return dayLabel(new Date(iso));
  }

  /* ---------- helpers ---------- */
  const href = (u) => (/^www\./i.test(u) ? "https://" + u : u);
  const domain = (u) => { try { return new URL(href(u)).hostname.replace(/^www\./, ""); } catch { return u; } };
  function hi(text) {
    const t = esc(text);
    if (!st.q) return t;
    const q = esc(st.q).replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
    return t.replace(new RegExp("(" + q + ")", "gi"), "<mark>$1</mark>");
  }
  const devIcon = (name) => (/web|computer|laptop|mac|windows|pc/i.test(name) ? I.laptop : I.phone);

  let toastT = 0;
  function toast(msg, action) {
    $$(".toast").forEach((t) => t.remove());
    clearTimeout(toastT);
    const t = document.createElement("div");
    t.className = "toast" + (action ? "" : " plain");
    t.setAttribute("role", "status");
    t.innerHTML = "<span>" + esc(msg) + "</span>";
    if (action) {
      const b = document.createElement("button");
      b.textContent = action.label;
      b.onclick = () => { t.remove(); action.run(); };
      t.appendChild(b);
    }
    document.body.appendChild(t);
    toastT = setTimeout(() => t.remove(), action ? 6000 : 2600);
  }

  async function copyText(s) {
    try { await navigator.clipboard.writeText(s); return true; }
    catch {
      const ta = document.createElement("textarea");
      ta.value = s; ta.setAttribute("readonly", ""); ta.style.cssText = "position:fixed;opacity:0";
      document.body.appendChild(ta); ta.select();
      const ok = document.execCommand("copy"); ta.remove(); return ok;
    }
  }

  /* ---------- dialogs ---------- */
  let lastFocus = null;
  function openDlg(d, focusSel) {
    lastFocus = document.activeElement;
    d.hidden = false;
    const f = (focusSel && $(focusSel, d)) || $("input,textarea,button.btn", d);
    requestAnimationFrame(() => f && f.focus());
  }
  function closeDlg(d) {
    if (!d || d.hidden) return;
    d.hidden = true;
    if (lastFocus && document.contains(lastFocus)) lastFocus.focus();
  }
  $$(".dlg").forEach((d) => {
    d.addEventListener("click", (e) => { if (e.target === d || e.target.closest("[data-close]")) closeDlg(d); });
    d.addEventListener("keydown", (e) => {
      if (e.key !== "Tab") return;
      const els = $$("button:not([disabled]),input,textarea,a[href]", d).filter((x) => x.offsetParent !== null);
      if (!els.length) return;
      const a = els[0], z = els[els.length - 1];
      if (e.shiftKey && document.activeElement === a) { e.preventDefault(); z.focus(); }
      else if (!e.shiftKey && document.activeElement === z) { e.preventDefault(); a.focus(); }
    });
  });
  const openOne = () => $$(".dlg").find((d) => !d.hidden);

  /* ---------- drawer ---------- */
  const side = $("#side"), scrim = $("#scrim"), sideB = $("#sideB");
  const drawer = (on) => {
    side.classList.toggle("on", on); scrim.hidden = !on; sideB.setAttribute("aria-expanded", on);
    if (on) side.focus(); else if (matchMedia("(max-width:900px)").matches) sideB.focus();
  };
  sideB.onclick = () => drawer(true);
  $("#sideX").onclick = () => drawer(false);
  scrim.onclick = () => drawer(false);

  /* ---------- rendering ---------- */
  function counts() {
    const c = { all: st.clips.length, pinned: 0, link: 0, text: 0 };
    st.clips.forEach((x) => { if (x.pinned) c.pinned++; c[x.kind === "link" ? "link" : "text"]++; });
    return c;
  }
  function visible() {
    const q = st.q.toLowerCase();
    return st.clips.filter((c) =>
      (st.f === "all" || (st.f === "pinned" ? c.pinned : c.kind === st.f)) &&
      (!q || c.content.toLowerCase().includes(q) || (c.device || "").toLowerCase().includes(q)));
  }

  let byDate = true;
  function clipHTML(c) {
    const isLink = c.kind === "link";
    const long = !isLink && (c.content.length > 280 || c.content.split("\n").length > 4);
    const open = st.open.has(c.id);
    const tile = isLink
      ? '<span class="tile lk" aria-hidden="true">' + esc(domain(c.content).charAt(0).toUpperCase()) + "</span>"
      : '<span class="tile" aria-hidden="true">' + I.text + "</span>";
    const body = isLink
      ? '<a class="t" href="' + esc(href(c.content)) + '" target="_blank" rel="noopener noreferrer"><b>' + hi(domain(c.content)) + "</b><span>" + hi(c.content) + "</span></a>"
      : '<div class="t">' + hi(c.content) + "</div>";
    return '<article class="clip' + (st.fresh.has(c.id) ? " fresh" : "") + (open ? " open" : "") + '" data-id="' + esc(c.id) + '">' +
      tile + '<div class="body">' + body + "</div>" +
      '<div class="meta"><span>' + esc(c.device || "") + '</span><span class="sep"></span><time datetime="' + esc(c.created_at) + '">' + (byDate ? fmtTime(new Date(c.created_at)) : when(c.created_at)) + "</time>" +
      (c.pinned ? '<span class="sep"></span><span>Pinned</span>' : "") +
      (long ? '<span class="sep"></span><button class="more" data-a="more">' + (open ? "Show less" : "Show all") + "</button>" : "") + "</div>" +
      '<div class="acts">' +
      '<button class="ib pin" data-a="pin" aria-pressed="' + c.pinned + '" aria-label="' + (c.pinned ? "Unpin" : "Pin") + '" title="' + (c.pinned ? "Unpin" : "Pin") + '">' + I.pin + "</button>" +
      '<button class="ib del" data-a="del" aria-label="Delete" title="Delete">' + I.del + "</button>" +
      '<button class="btn sm copyb" data-a="copy">' + I.copy + "Copy</button>" +
      "</div></article>";
  }

  function renderList() {
    const list = $("#list");
    if (!st.ready) { list.innerHTML = '<div class="skel"></div><div class="skel"></div><div class="skel"></div>'; return; }
    // The empty screen has its own New clip button, so the floating one would only cover it.
    document.body.classList.toggle("is-empty", !st.clips.length);
    if (!st.clips.length) {
      const signedOut = st.mode === "cloud" && !st.user;
      list.innerHTML =
        '<div class="empty"><img src="assets/img/pip-sleep.svg" alt="" width="220" height="220">' +
        '<h2 class="h">Nothing copied yet</h2>' +
        (signedOut
          ? "<p>Copies from your phone show up here once you sign in with the account you use in the parclips keyboard.</p><div class=\"row\"><button class=\"btn ink\" data-go=\"signin\">Sign in</button><button class=\"btn line\" data-go=\"new\">New clip</button></div>"
          : st.user
            ? "<p>Copy something on your phone with the parclips keyboard and it lands here a second later. You can also add a clip from this computer.</p><div class=\"row\"><button class=\"btn ink\" data-go=\"new\">New clip</button></div>"
            : "<p>Clips you add here stay in this browser. Want to see how it feels? Add a few examples, then delete them whenever you like.</p><div class=\"row\"><button class=\"btn ink\" data-go=\"samples\">Add examples</button><button class=\"btn line\" data-go=\"new\">New clip</button></div>") +
        "</div>";
      return;
    }
    const v = visible();
    if (!v.length) {
      list.innerHTML = '<p class="nomatch">' + (st.q ? "Nothing matches <b>" + esc(st.q) + "</b>." : "No " + TITLES[st.f].toLowerCase() + " clips yet.") + "</p>";
      return;
    }
    let html = "";
    let groups = [];
    if (st.f === "all" && !st.q) {
      const pins = v.filter((c) => c.pinned);
      if (pins.length) groups.push(["Pinned", pins, true]);
      byDay(v.filter((c) => !c.pinned)).forEach((g) => groups.push(g));
    } else groups = byDay(v);
    groups.forEach(([label, items, pin]) => {
      byDate = !pin;
      html += '<h2 class="day">' + (pin ? I.pin : "") + esc(label) + "</h2>" + items.map(clipHTML).join("");
    });
    list.innerHTML = html;
    st.fresh.clear();
  }
  function byDay(items) {
    const m = new Map();
    items.forEach((c) => { const d = new Date(c.created_at), k = dayKey(d); if (!m.has(k)) m.set(k, [dayLabel(d), []]); m.get(k)[1].push(c); });
    return [...m.values()];
  }

  function renderSide() {
    const c = counts();
    $$("[data-n]").forEach((n) => (n.textContent = c[n.dataset.n]));
    $$(".tab").forEach((t) => t.setAttribute("aria-pressed", t.dataset.f === st.f));
    $("#chips").innerHTML = FILTERS.map(([k, l]) => '<button class="chip" data-f="' + k + '" aria-pressed="' + (st.f === k) + '">' + l + "<span>" + c[k] + "</span></button>").join("");
    $("#title").textContent = TITLES[st.f];
    document.title = TITLES[st.f] + " · parclips";

    const devs = new Map();
    st.clips.forEach((x) => { const d = x.device || "Unknown"; if (!devs.has(d)) devs.set(d, x.created_at); });
    $("#devs").innerHTML = devs.size
      ? [...devs].map(([n, t]) => '<li><span class="ic">' + devIcon(n) + "</span><div>" + esc(n) + "<small>Last clip " + ago(t) + "</small></div></li>").join("")
      : '<li class="none">Phones show up here after their first copy.</li>';

    const a = $("#acct");
    if (st.user) {
      a.innerHTML = '<div class="acard"><div class="who"><span class="av">' + esc(st.user.email.charAt(0)) + "</span><div><b title=\"" + esc(st.user.email) + "\">" + esc(st.user.email) + "</b><span class=\"ok\">Synced</span></div>" +
        '<button class="ib" data-go="settings" aria-label="Settings" title="Settings">' + I.gear + "</button></div></div>";
    } else {
      a.innerHTML = '<div class="acard"><div class="who"><span class="av loc">' + I.pc + '</span><div><b>This browser</b><span>Clips stay on this computer</span></div>' +
        '<button class="ib" data-go="settings" aria-label="Settings" title="Settings">' + I.gear + "</button></div>" +
        '<div class="row"><button class="btn ink sm" data-go="signin">Sign in to sync</button></div></div>';
    }
    $("#kicker").textContent = st.user ? "Signed in" : "On this computer";
    $("#live").hidden = !st.user;
    const md = $("#modeDot");
    md.className = "mode-dot" + (st.user ? " cloud" : "");
    md.textContent = st.user ? "Synced" : "This browser";
  }

  const render = () => { renderSide(); renderList(); };

  /* ---------- data ---------- */
  let unsub = null;
  async function load() {
    const be = S.active;
    try { setClips(await be.list(), false); }
    catch (e) { toast(e.message); setClips([], false); }
    if (unsub) unsub();
    unsub = be.subscribe((l) => setClips(l, true));
  }
  function setClips(list, live) {
    if (live && st.ready) { const old = new Set(st.clips.map((c) => c.id)); list.forEach((c) => { if (!old.has(c.id)) st.fresh.add(c.id); }); }
    st.clips = list; st.ready = true; render();
  }
  // Every change re-reads the list, so the page is right even when live updates are slow or switched off.
  async function act(fn, okMsg) {
    try { await fn(); if (okMsg) toast(okMsg); }
    catch (e) { toast(e.message || "Something went wrong. Try again."); }
    try { setClips(await S.active.list(), true); } catch (e) { render(); }
  }

  /* ---------- events ---------- */
  document.addEventListener("click", async (e) => {
    const f = e.target.closest("[data-f]");
    if (f) { st.f = f.dataset.f; render(); if (f.classList.contains("tab")) drawer(false); return; }
    const go = e.target.closest("[data-go]");
    if (go) {
      const g = go.dataset.go;
      if (g === "new") newClip();
      if (g === "signin") signIn();
      if (g === "settings") settings();
      if (g === "samples") act(() => S.active.addMany(S.samples()));
      drawer(false);
      return;
    }
    const b = e.target.closest("[data-a]");
    if (!b) return;
    const card = b.closest(".clip"), id = card.dataset.id, c = st.clips.find((x) => x.id === id);
    if (!c) return;
    const a = b.dataset.a;
    if (a === "copy") {
      if (await copyText(c.content)) {
        b.classList.add("done"); b.innerHTML = I.check + "Copied";
        setTimeout(() => { b.classList.remove("done"); b.innerHTML = I.copy + "Copy"; }, 1600);
      } else toast("Your browser blocked copying. Select the text and copy it instead.");
    }
    if (a === "pin") act(() => S.active.update(id, { pinned: !c.pinned }), c.pinned ? "Unpinned" : "Pinned to the top");
    if (a === "more") { st.open.has(id) ? st.open.delete(id) : st.open.add(id); renderList(); }
    if (a === "del") {
      const gone = { ...c };
      const run = () => act(async () => {
        await S.active.remove(id);
        toast("Clip deleted", { label: "Undo", run: () => act(() => S.active.restore(gone)) });
      });
      if (reduce) run(); else { card.classList.add("out"); setTimeout(run, 200); }
    }
  });

  const q = $("#q");
  let qt = 0;
  q.addEventListener("input", () => { clearTimeout(qt); qt = setTimeout(() => { st.q = q.value.trim(); renderList(); }, 80); });
  q.addEventListener("keydown", (e) => { if (e.key === "Escape" && q.value) { q.value = ""; st.q = ""; renderList(); e.stopPropagation(); } });

  document.addEventListener("keydown", (e) => {
    const d = openOne();
    if (e.key === "Escape") { if (d) closeDlg(d); else if (side.classList.contains("on")) drawer(false); return; }
    if (d || e.metaKey || e.ctrlKey || e.altKey) return;
    const typing = /INPUT|TEXTAREA|SELECT/.test(document.activeElement?.tagName) || document.activeElement?.isContentEditable;
    if (typing) return;
    if (e.key === "/") { e.preventDefault(); q.focus(); q.select(); }
    if (e.key === "n" || e.key === "N") { e.preventDefault(); newClip(); }
  });

  /* ---------- new clip ---------- */
  const newDlg = $("#newDlg"), newTxt = $("#newTxt");
  $("#newB").onclick = newClip;
  $("#fab").onclick = newClip;
  function newClip() {
    newTxt.value = "";
    $("#newHint").textContent = st.user
      ? "Save it here and it shows up in your phone's parclips clipboard too."
      : "Type or paste something to keep it in this browser.";
    openDlg(newDlg, "#newTxt");
  }
  newTxt.addEventListener("keydown", (e) => { if (e.key === "Enter" && (e.ctrlKey || e.metaKey)) { e.preventDefault(); $("#newForm").requestSubmit(); } });
  $("#newForm").addEventListener("submit", (e) => {
    e.preventDefault();
    const v = newTxt.value.trim();
    if (!v) return newTxt.focus();
    closeDlg(newDlg);
    act(() => S.active.add(v, st.user ? "Web" : "This computer"), st.user ? "Saved. It's on your phone too." : "Saved");
  });

  /* ---------- sign in ---------- */
  const inDlg = $("#inDlg"), inErr = $("#inErr");
  let inEmail = "";
  function step(n) {
    $("#inStep1").hidden = n !== 1; $("#inStep2").hidden = n !== 2; $("#inLocal").hidden = n !== 0; inErr.hidden = true;
  }
  function signIn() {
    if (!S.cloud) { step(0); openDlg(inDlg, "#inLocal .btn"); return; }
    step(1); openDlg(inDlg, "#inEmail");
  }
  const showErr = (m) => { inErr.textContent = m; inErr.hidden = false; };
  async function busy(btn, fn) {
    const t = btn.textContent; btn.disabled = true; btn.textContent = "One moment...";
    try { await fn(); } catch (e) { showErr(e.message); } finally { btn.disabled = false; btn.textContent = t; }
  }
  $("#emailForm").addEventListener("submit", (e) => {
    e.preventDefault();
    inEmail = $("#inEmail").value.trim();
    busy(e.submitter || $("#emailForm .btn"), async () => {
      await S.cloud.signInEmail(inEmail);
      $("#inTo").textContent = inEmail; step(2); $("#inCode").value = ""; $("#inCode").focus();
    });
  });
  $("#codeForm").addEventListener("submit", (e) => {
    e.preventDefault();
    busy(e.submitter || $("#codeForm .btn"), async () => { await S.cloud.verifyCode(inEmail, $("#inCode").value); closeDlg(inDlg); });
  });
  $("#inCode").addEventListener("input", (e) => {
    const v = e.target.value.replace(/\D/g, "").slice(0, 6);
    e.target.value = v;
    if (v.length === 6) $("#codeForm").requestSubmit();
  });
  $("#inBack").onclick = () => { step(1); $("#inEmail").focus(); };
  $("#gBtn").onclick = (e) => busy(e.currentTarget, () => S.cloud.signInGoogle());

  async function onAuth(user) {
    const was = st.user && st.user.id;
    st.user = user;
    if ((user && user.id) === was) return;
    st.ready = false; render();
    await load();
    banner();
    if (user) toast("Signed in as " + user.email);
  }

  function banner() {
    const b = $("#banner");
    const n = S.local.count();
    if (!st.user || !n) { b.hidden = true; return; }
    b.hidden = false;
    b.innerHTML = "<p>" + n + " clip" + (n > 1 ? "s were" : " was") + " saved in this browser before you signed in. Add " + (n > 1 ? "them" : "it") + " to your account?</p>" +
      '<div class="row"><button class="btn line sm" id="bnNo">Leave here</button><button class="btn ink sm" id="bnYes">Add to account</button></div>';
    $("#bnNo").onclick = () => (b.hidden = true);
    $("#bnYes").onclick = () => act(async () => {
      const items = await S.local.list();
      await S.active.addMany(items);
      await S.local.removeAll();
      b.hidden = true;
    }, "Added to your account");
  }

  /* ---------- settings ---------- */
  const setDlg = $("#setDlg"), cfDlg = $("#cfDlg");
  function settings() {
    $("#setWhere").textContent = st.user ? "In your account (" + st.user.email + "), synced with your phone." : "In this browser only. Clearing your browser data removes them.";
    $("#delAllTxt").textContent = st.user ? "Removes every clip from your account and your phones. This can't be undone." : "Removes every clip in this browser. This can't be undone.";
    $("#outRow").hidden = !st.user;
    openDlg(setDlg, ".x");
  }
  $("#expB").onclick = async () => {
    const data = JSON.stringify({ exported_at: new Date().toISOString(), clips: st.clips }, null, 2);
    const a = document.createElement("a");
    a.href = URL.createObjectURL(new Blob([data], { type: "application/json" }));
    a.download = "parclips-" + new Date().toISOString().slice(0, 10) + ".json";
    document.body.appendChild(a); a.click(); a.remove();
    setTimeout(() => URL.revokeObjectURL(a.href), 1000);
    toast("Downloaded " + st.clips.length + " clips");
  };
  $("#delAllB").onclick = () => {
    if (!st.clips.length) return toast("There's nothing to delete");
    closeDlg(setDlg);
    $("#cfP").textContent = "All " + st.clips.length + " clips will be gone" + (st.user ? " from your account and your phones." : " from this browser.") + " You can't undo this.";
    openDlg(cfDlg, "[data-close]");
  };
  $("#cfGo").onclick = () => { closeDlg(cfDlg); act(() => S.active.removeAll(), "All clips deleted"); };
  $("#outB").onclick = () => { closeDlg(setDlg); act(() => S.cloud.signOut(), "Signed out"); };

  /* ---------- start ---------- */
  render();
  (async () => {
    const r = await S.init();
    st.mode = r.mode;
    st.user = r.user;
    if (r.error) toast(r.error);
    if (S.cloud) S.cloud.onAuth((u) => onAuth(u));
    await load();
    banner();
    if (location.hash === "#new") newClip();
    if (location.hash === "#signin") signIn();
  })();
  setInterval(() => { if (st.ready && !openOne()) renderSide(); }, 60e3);
})();
