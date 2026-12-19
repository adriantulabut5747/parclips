/* try-it page: a working copy of the parclips keyboard, all in the page */
(function () {
  "use strict";
  const $ = (s, r = document) => r.querySelector(s);
  const $$ = (s, r = document) => [...r.querySelectorAll(s)];
  const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const reduce = matchMedia("(prefers-reduced-motion: reduce)").matches;
  const isLink = (s) => /^(https?:\/\/|www\.)\S+$/i.test(s.trim());
  const dom = (s) => { try { return new URL(/^www\./i.test(s) ? "https://" + s : s).hostname.replace(/^www\./, ""); } catch { return s; } };

  const ICON = {
    pin: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linejoin="round"><path d="M12 3.5l2.5 5.2 5.7.8-4.1 4 1 5.7-5.1-2.7-5.1 2.7 1-5.7-4.1-4 5.7-.8z"/></svg>',
    del: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M5 7h14M10 7V5h4v2M7 7l1 12a2 2 0 0 0 2 2h4a2 2 0 0 0 2-2l1-12"/></svg>',
    text: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.3" stroke-linecap="round"><path d="M5 6h14M5 11h14M5 16h9"/></svg>',
    shift: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linejoin="round"><path d="M12 4 4 12h4.5v7h7v-7H20z"/></svg>',
    back: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M9 6h10a1.5 1.5 0 0 1 1.5 1.5v9A1.5 1.5 0 0 1 19 18H9l-5.5-6z"/><path d="m11.5 9.5 5 5m0-5-5 5"/></svg>',
    enter: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><path d="M19 6v5a3 3 0 0 1-3 3H5m4-4-4 4 4 4"/></svg>',
  };

  const fresh = () => ({ clips: [], signed: false, save: true, panel: "keys", shift: false, nums: false, did: {}, unseen: 0, id: 0 });
  let S = fresh();

  /* ---------- toasts ---------- */
  let tT = 0;
  function ptoast(m) { const t = $("#ptoast"); t.textContent = m; t.classList.add("on"); clearTimeout(tT); tT = setTimeout(() => t.classList.remove("on"), 1800); }

  /* ---------- steps ---------- */
  function renderSteps() {
    let now = false;
    $$("#steps li").forEach((li) => {
      const d = !!S.did[li.dataset.s];
      li.classList.toggle("done", d);
      li.classList.toggle("now", !d && !now);
      if (!d && !now) now = true;
    });
  }
  const did = (k) => { if (!S.did[k]) { S.did[k] = true; renderSteps(); } };

  /* ---------- keyboard ---------- */
  const LET = [["q","w","e","r","t","y","u","i","o","p"],["a","s","d","f","g","h","j","k","l"],["shift","z","x","c","v","b","n","m","back"],["123",",","space",".","enter"]];
  const NUM = [["1","2","3","4","5","6","7","8","9","0"],["@","#","$","_","&","-","+","(",")"],["=","*","\"","'",":",";","!","?","back"],["ABC",",","space",".","enter"]];
  const NAMES = { shift: "Shift", back: "Delete", enter: "Enter", space: "Space, parclips", "123": "123, numbers and symbols", ABC: "ABC, letters" };
  function drawKeys() {
    $("#keys").innerHTML = (S.nums ? NUM : LET).map((r) => '<div class="krow">' + r.map((k) => {
      const wide = ["shift", "back", "123", "ABC", "enter"].includes(k);
      let lbl = k === "space" ? "parclips" : k === "shift" ? ICON.shift : k === "back" ? ICON.back : k === "enter" ? ICON.enter : esc(S.shift && /^[a-z]$/.test(k) ? k.toUpperCase() : k);
      return '<button class="k' + (wide ? " w" : "") + (k === "space" ? " sp" : "") + (k === "enter" ? " en" : "") + '" data-k="' + esc(k) + '"' +
        (NAMES[k] ? ' aria-label="' + NAMES[k] + '"' : "") + (k === "shift" ? ' aria-pressed="' + S.shift + '"' : "") + ">" + lbl + "</button>";
    }).join("") + "</div>").join("");
  }
  const field = $("#field");
  if (matchMedia("(pointer: coarse)").matches) field.setAttribute("inputmode", "none");
  function press(k) {
    if (k === "shift") { S.shift = !S.shift; drawKeys(); return; }
    if (k === "123" || k === "ABC") { S.nums = k === "123"; drawKeys(); return; }
    if (k === "back") { field.value = field.value.slice(0, -1); return; }
    if (k === "enter") { sendMsg(); return; }
    let ch = k === "space" ? " " : k;
    if (S.shift && /^[a-z]$/.test(ch)) { ch = ch.toUpperCase(); S.shift = false; drawKeys(); }
    field.value += ch;
  }
  let rep = 0, repT = 0;
  const stopRep = () => { clearTimeout(repT); clearInterval(rep); };
  $("#keys").addEventListener("pointerdown", (e) => {
    const b = e.target.closest("[data-k]"); if (!b) return;
    e.preventDefault();
    b.classList.add("hit"); setTimeout(() => b.classList.remove("hit"), 120);
    const k = b.dataset.k;
    press(k);
    if (k === "back") { stopRep(); repT = setTimeout(() => (rep = setInterval(() => press("back"), 60)), 420); }
  });
  ["pointerup", "pointerleave", "pointercancel"].forEach((ev) => $("#keys").addEventListener(ev, stopRep));
  $("#keys").addEventListener("keydown", (e) => { if ((e.key === "Enter" || e.key === " ") && e.target.dataset.k) { e.preventDefault(); press(e.target.dataset.k); } });
  field.addEventListener("keydown", (e) => { if (e.key === "Enter") { e.preventDefault(); sendMsg(); } });

  function sendMsg() {
    const v = field.value.trim(); if (!v) return;
    const d = document.createElement("div");
    d.className = "bub me" + (reduce ? "" : " in");
    const p = document.createElement("p"); p.textContent = v; d.appendChild(p);
    $("#sent").appendChild(d); field.value = "";
    $("#chat").scrollTop = 1e6;
  }
  $("#send").onclick = sendMsg;

  /* ---------- copying ---------- */
  function doCopy(text, priv, btn) {
    if (btn) { const t = btn.textContent; btn.classList.add("ok"); btn.textContent = "Copied"; setTimeout(() => { btn.classList.remove("ok"); btn.textContent = t; }, 1200); }
    if (priv) { ptoast("Private copy, so it wasn't saved"); return; }
    if (!S.save) { ptoast("Copied. Saving is off in settings"); return; }
    const dupe = S.clips.find((c) => c.text === text);
    if (dupe) S.clips = S.clips.filter((c) => c !== dupe);
    const c = { id: ++S.id, text, pin: dupe ? dupe.pin : false, t: Date.now(), syn: S.signed, isNew: true };
    S.clips.unshift(c);
    did("copy");
    if (S.panel !== "clip") S.unseen++;
    ptoast(S.signed ? "Saved and synced" : "Saved on this phone");
    renderPhone();
    if (S.signed) beam(() => { c.webNew = true; renderWeb(); });
  }
  $("#copyField").onclick = (e) => { if (!field.value.trim()) { ptoast("Type something first"); return; } doCopy(field.value.trim(), false, e.currentTarget); };
  $("#chat").addEventListener("click", (e) => { const b = e.target.closest("[data-copy]"); if (b) doCopy(b.dataset.copy, b.hasAttribute("data-private"), b); });

  function beam(done) {
    const f = $("#fly"), line = $(".link-line");
    if (reduce) { done(); return; }
    line.classList.add("on");
    f.classList.remove("go"); void f.offsetWidth; f.classList.add("go");
    setTimeout(() => { done(); }, 620);
    clearTimeout(beam.t); beam.t = setTimeout(() => line.classList.remove("on"), 1400);
  }

  /* ---------- panels ---------- */
  $("#kClip").onclick = () => { S.panel = S.panel === "clip" ? "keys" : "clip"; if (S.panel === "clip") { did("clip"); S.unseen = 0; } renderPhone(); };
  $("#kSet").onclick = () => { S.panel = S.panel === "set" ? "keys" : "set"; renderPhone(); };

  const sheet = $("#sheet");
  function openSheet() { sheet.hidden = false; $("#demoIn").focus(); }
  const closeSheet = () => { sheet.hidden = true; $("#kClip").focus({ preventScroll: true }); };
  $("#sheetClose").onclick = closeSheet;
  sheet.addEventListener("click", (e) => { if (e.target === sheet) closeSheet(); });
  sheet.addEventListener("keydown", (e) => { if (e.key === "Escape") closeSheet(); });
  $("#demoIn").onclick = () => {
    S.signed = true; sheet.hidden = true; did("sign");
    ptoast("Signed in. Sending your clips");
    renderPhone(); renderWeb();
    const pending = S.clips.filter((c) => !c.syn).reverse();
    pending.forEach((c, i) => setTimeout(() => beam(() => { c.syn = true; c.webNew = true; renderWeb(); }), i * (reduce ? 0 : 380)));
    $("#kClip").focus({ preventScroll: true });
  };

  $("#screen").addEventListener("click", (e) => {
    const b = e.target.closest("button"); if (!b) return;
    const d = b.dataset;
    if (b.id === "openSheet") { openSheet(); return; }
    if (b.id === "phOut") { S.signed = false; ptoast("Signed out. Clips stay on this phone"); renderPhone(); renderWeb(); return; }
    if (d.paste) {
      const c = S.clips.find((x) => x.id === +d.paste); if (!c) return;
      field.value += (field.value && !/\s$/.test(field.value) ? " " : "") + c.text;
      did("paste"); ptoast("Pasted"); return;
    }
    if (d.ppin) { const c = S.clips.find((x) => x.id === +d.ppin); if (c) { c.pin = !c.pin; renderPhone(); renderWeb(); } return; }
    if (d.pdel) { S.clips = S.clips.filter((x) => x.id !== +d.pdel); ptoast("Deleted here and on the computer"); renderPhone(); renderWeb(); return; }
    if (d.tg === "save") { S.save = !S.save; renderPhone(); return; }
  });

  function ordered(list) { return [...list.filter((c) => c.pin), ...list.filter((c) => !c.pin)]; }
  function renderPhone() {
    const pan = $("#pan"), keys = $("#keys");
    $("#kClip").setAttribute("aria-pressed", S.panel === "clip");
    $("#kSet").setAttribute("aria-pressed", S.panel === "set");
    const badge = $("#badge"); badge.hidden = !S.unseen; badge.textContent = S.unseen;
    $("#kHint").textContent = S.panel === "clip" ? "Tap a clip to paste it" : S.panel === "set" ? "Keyboard settings" : S.signed ? "parclips · synced" : "parclips";
    if (S.panel === "keys") { pan.hidden = true; keys.hidden = false; drawKeys(); renderSteps(); return; }
    keys.hidden = true; pan.hidden = false;
    if (S.panel === "clip") {
      const list = ordered(S.clips);
      pan.innerHTML = (S.signed ? '<div class="pnote g">Synced to your account</div>' : '<div class="pnote">Saved on this phone only<button class="btn or" id="openSheet">Sign in</button></div>') +
        (list.length ? list.map((c) => '<div class="pclip' + (c.isNew ? " fresh" : "") + '"><button class="pt" data-paste="' + c.id + '" aria-label="Paste ' + esc(c.text) + '">' + esc(c.text) + "</button>" +
          '<button class="kb-ib" data-ppin="' + c.id + '" aria-pressed="' + c.pin + '" aria-label="' + (c.pin ? "Unpin" : "Pin") + '">' + ICON.pin + "</button>" +
          '<button class="kb-ib" data-pdel="' + c.id + '" aria-label="Delete">' + ICON.del + "</button></div>").join("")
          : '<p class="pempty">Nothing copied yet. Tap Copy on a message.</p>');
      S.clips.forEach((c) => (c.isNew = false));
    } else {
      pan.innerHTML =
        '<div class="srow"><span class="sav' + (S.signed ? "" : " off") + '">' + (S.signed ? "D" : "?") + "</span><div><b>" + (S.signed ? "Demo account" : "Not signed in") + "</b><span>" + (S.signed ? "Copies go to your account" : "The keyboard works without one") + "</span></div>" +
        (S.signed ? '<button class="btn line" id="phOut">Sign out</button>' : '<button class="btn or" id="openSheet">Sign in</button>') + "</div>" +
        '<div class="srow"><div><b>Save copies</b><span>Keep what you copy in the clipboard</span></div><button class="sw" role="switch" aria-checked="' + S.save + '" data-tg="save" aria-label="Save copies"></button></div>' +
        '<div class="srow"><div><b>Skip private copies</b><span>Passwords and codes are never saved</span></div><button class="sw" role="switch" aria-checked="true" disabled aria-label="Skip private copies, always on"></button></div>';
    }
    renderSteps();
  }

  function renderWeb() {
    const list = ordered(S.clips.filter((c) => c.syn));
    $("#wLive").hidden = !S.signed;
    const w = $("#wList");
    if (!S.signed) {
      w.innerHTML = '<div class="wempty"><img src="assets/img/pip-sleep.svg" alt="" width="120" height="120"><b>Nothing here yet</b><p>Sign in from the keyboard on the phone, and your clips show up here.</p></div>';
      return;
    }
    if (!list.length) { w.innerHTML = '<div class="wempty"><img src="assets/img/pip-wave.svg" alt="" width="120" height="120"><b>Signed in</b><p>Copy something on the phone and watch it land here.</p></div>'; return; }
    w.innerHTML = list.map((c) => {
      const lk = isLink(c.text);
      return '<div class="wclip' + (c.webNew ? " fresh" : "") + '"><span class="tl' + (lk ? " lk" : "") + '" aria-hidden="true">' + (lk ? esc(dom(c.text).charAt(0).toUpperCase()) : ICON.text) + "</span>" +
        '<span class="t">' + esc(lk ? dom(c.text) : c.text) + "</span><small>Phone · " + new Date(c.t).toLocaleTimeString([], { hour: "numeric", minute: "2-digit" }) + "</small>" +
        (c.pin ? '<span class="pinb" aria-label="Pinned">' + ICON.pin + "</span>" : "") + "</div>";
    }).join("");
    S.clips.forEach((c) => (c.webNew = false));
  }

  $("#reset").onclick = () => { S = fresh(); $("#sent").innerHTML = ""; field.value = ""; sheet.hidden = true; renderPhone(); renderWeb(); ptoast("Fresh start"); };

  renderPhone(); renderWeb(); renderSteps();
})();
