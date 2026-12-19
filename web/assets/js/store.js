/* parclips data layer.
   One API, two backends:
   - LocalBackend: clips live in this browser (localStorage). Used when config.js has no Supabase URL,
     and for people who use the web app without an account.
   - CloudBackend: Supabase (auth by email code or Google, Postgres with row level security, realtime).
   The web app only talks to window.ParclipsStore, so switching backends needs no UI changes. */
(function () {
  "use strict";
  const CFG = window.PARCLIPS_CONFIG || {};
  const LKEY = "parclips:local:v1";
  const URL_RE = /^(https?:\/\/|www\.)[^\s]+$/i;

  const kindOf = (s) => (URL_RE.test(String(s).trim()) ? "link" : "text");
  const uid = () => (crypto.randomUUID ? crypto.randomUUID() : "c" + Date.now().toString(36) + Math.random().toString(36).slice(2));
  const norm = (c) => ({
    id: String(c.id),
    content: String(c.content ?? ""),
    kind: c.kind || kindOf(c.content),
    pinned: !!c.pinned,
    device: c.device || "This computer",
    created_at: c.created_at || new Date().toISOString(),
  });
  const sortClips = (a) => a.sort((x, y) => (y.created_at > x.created_at ? 1 : y.created_at < x.created_at ? -1 : 0));

  /* ---------- local ---------- */
  function LocalBackend() {
    const subs = new Set();
    const read = () => {
      try { const d = JSON.parse(localStorage.getItem(LKEY) || "{}"); return Array.isArray(d.clips) ? d.clips.map(norm) : []; }
      catch { return []; }
    };
    const write = (clips) => {
      try { localStorage.setItem(LKEY, JSON.stringify({ clips })); }
      catch (e) { throw new Error("This browser is out of storage space for clips."); }
      emit();
    };
    const emit = () => { const l = sortClips(read()); subs.forEach((f) => f(l)); };
    window.addEventListener("storage", (e) => { if (e.key === LKEY) emit(); });
    return {
      mode: "local",
      async list() { return sortClips(read()); },
      async add(content, device = "This computer") {
        const c = norm({ id: uid(), content, device, created_at: new Date().toISOString() });
        write([c, ...read()]); return c;
      },
      async addMany(items) { write([...items.map(norm), ...read()]); },
      async update(id, patch) { write(read().map((c) => (c.id === id ? { ...c, ...patch } : c))); },
      async remove(id) { const all = read(); const gone = all.find((c) => c.id === id); write(all.filter((c) => c.id !== id)); return gone; },
      async restore(c) { write([norm(c), ...read().filter((x) => x.id !== c.id)]); },
      async removeAll() { write([]); },
      subscribe(f) { subs.add(f); return () => subs.delete(f); },
      count() { return read().length; },
    };
  }

  /* ---------- cloud ---------- */
  function loadScript(src) {
    return new Promise((res, rej) => {
      const s = document.createElement("script");
      s.src = src; s.async = true; s.onload = res; s.onerror = () => rej(new Error("Could not load the sign-in library."));
      document.head.appendChild(s);
    });
  }

  async function CloudBackend() {
    if (!window.supabase) await loadScript(document.currentScript?.dataset.vendor || "assets/vendor/supabase-2.120.1.js");
    const sb = window.supabase.createClient(CFG.supabaseUrl, CFG.supabaseAnonKey, {
      auth: { persistSession: true, autoRefreshToken: true, detectSessionInUrl: true, flowType: "pkce" },
    });
    let session = (await sb.auth.getSession()).data.session;
    const authSubs = new Set();
    sb.auth.onAuthStateChange((_e, s) => { session = s; authSubs.forEach((f) => f(user())); });
    const user = () => (session ? { id: session.user.id, email: session.user.email } : null);
    const here = () => location.href.split("#")[0].split("?")[0];
    const fail = (error, fallback) => { if (error) throw new Error(friendly(error.message || fallback)); };
    const friendly = (m) => {
      if (/rate limit|too many/i.test(m)) return "Too many tries. Wait a minute and try again.";
      if (/expired|invalid/i.test(m) && /token|otp|code/i.test(m)) return "That code didn't work. Check it, or ask for a new one.";
      if (/fetch|network/i.test(m)) return "Can't reach parclips right now. Check your connection.";
      return m;
    };

    let channel = null;
    const subs = new Set();
    const api = {
      mode: "cloud",
      user,
      onAuth(f) { authSubs.add(f); return () => authSubs.delete(f); },
      async signInEmail(email) {
        const { error } = await sb.auth.signInWithOtp({ email, options: { emailRedirectTo: here(), shouldCreateUser: true } });
        fail(error);
      },
      async verifyCode(email, token) {
        const { error } = await sb.auth.verifyOtp({ email, token: token.replace(/\D/g, ""), type: "email" });
        fail(error);
      },
      async signInGoogle() {
        const { error } = await sb.auth.signInWithOAuth({ provider: "google", options: { redirectTo: here() } });
        fail(error);
      },
      async signOut() { if (channel) { sb.removeChannel(channel); channel = null; } await sb.auth.signOut(); },
      async list() {
        const { data, error } = await sb.from("clips").select("id,content,kind,pinned,device,created_at").order("created_at", { ascending: false }).limit(1000);
        fail(error); return (data || []).map(norm);
      },
      async add(content, device = "Web") {
        const { data, error } = await sb.from("clips").insert({ content, kind: kindOf(content), device }).select().single();
        fail(error); return norm(data);
      },
      async addMany(items) {
        const rows = items.map((c) => ({ content: c.content, kind: c.kind || kindOf(c.content), device: c.device, pinned: !!c.pinned, created_at: c.created_at }));
        for (let i = 0; i < rows.length; i += 200) { const { error } = await sb.from("clips").insert(rows.slice(i, i + 200)); fail(error); }
      },
      async update(id, patch) { const { error } = await sb.from("clips").update(patch).eq("id", id); fail(error); },
      async remove(id) {
        const { data, error } = await sb.from("clips").delete().eq("id", id).select().maybeSingle();
        fail(error); return data ? norm(data) : null;
      },
      async restore(c) {
        const { error } = await sb.from("clips").insert({ content: c.content, kind: c.kind, device: c.device, pinned: c.pinned, created_at: c.created_at });
        fail(error);
      },
      async removeAll() { const u = user(); if (!u) return; const { error } = await sb.from("clips").delete().eq("user_id", u.id); fail(error); },
      subscribe(f) {
        subs.add(f);
        const u = user();
        if (u && !channel) {
          let t = 0;
          const refresh = () => { clearTimeout(t); t = setTimeout(async () => { try { const l = await api.list(); subs.forEach((g) => g(l)); } catch {} }, 120); };
          channel = sb.channel("clips-" + u.id)
            .on("postgres_changes", { event: "*", schema: "public", table: "clips", filter: "user_id=eq." + u.id }, refresh)
            .subscribe();
        }
        return () => subs.delete(f);
      },
    };
    return api;
  }

  /* ---------- public facade ---------- */
  const cloudReady = !!(CFG.supabaseUrl && CFG.supabaseAnonKey);
  const local = LocalBackend();
  let cloud = null;

  const Store = {
    cloudReady,
    local,
    async init() {
      if (!cloudReady) return { mode: "local", user: null };
      try { cloud = await CloudBackend(); }
      catch (e) { console.warn(e); return { mode: "local", user: null, error: e.message }; }
      return { mode: "cloud", user: cloud.user() };
    },
    /** The backend in use right now: cloud when signed in, otherwise this browser. */
    get active() { return cloud && cloud.user() ? cloud : local; },
    get cloud() { return cloud; },
    kindOf,
    samples() {
      const now = Date.now(), h = 3600e3;
      const s = [
        ["https://maps.app.goo.gl/rH8xg2pXv", "Phone", 0.2, true],
        ["Order 4821 arrives Friday between 10 and 2", "Phone", 0.6],
        ["Grocery list: eggs, rice, calamansi, coffee, dish soap", "Phone", 2.5],
        ["https://www.youtube.com/watch?v=dQw4w9WgXcQ", "Phone", 5],
        ["Meet at the north gate, 7:30. Bring the extension cord.", "Phone", 26],
        ["Unit 12B, Tower 2, Mabini St.", "Phone", 30, true],
        ["Thank you so much! I'll send the files tonight.", "Phone", 51],
      ];
      return s.map(([content, device, hrs, pinned]) => norm({ id: uid(), content, device, pinned, created_at: new Date(now - hrs * h).toISOString() }));
    },
  };
  window.ParclipsStore = Store;
})();
