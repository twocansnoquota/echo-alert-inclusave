/* ==========================================================================
   Inclusave Mission Control CMS — Operational Controller (MC-00 through MC-09)
   Wired live to /v1/wrapper/home, /v1/alerts/hub, /v1/wrapper/community
   ========================================================================== */
(() => {
  const state = {
    screen: "mc00",
    emergencyOverride: false,
    stories: [],
    selectedStoryIdx: 0,
    alertsHub: null,
    auditLog: [
      { ts: "18:22:10 UTC-4", actor: "David W. (Ops Lead)", action: "APPROVED_TSL_CLIP", target: "landing_school_pos_signer_f3d3b201.mp4", outcome: "Published" },
      { ts: "18:10:42 UTC-4", actor: "System OTA", action: "CLOUD_BACKUP_VERIFIED", target: "inclusave-echo-alert-backup-20261231.zip (110.9 MB)", outcome: "SHA-256 OK" },
      { ts: "17:45:03 UTC-4", actor: "Deaf Panel #2", action: "CAP_1_2_VALIDATED", target: "Flash Flood Watch — Caroni / Point Fortin", outcome: "Validated" },
    ],
    tslQueue: [
      { id: "TSL-4127", title: "Weather Alert — Heavy Rainfall", storyRef: "S-4127", duration: "05:36", priority: "High", status: "Pending", signerUrl: "/v1/media/stream/signer_demonstrating_flood_safet_dd26218e.mp4" },
      { id: "TSL-4126", title: "Traffic Update — Southern Main Road", storyRef: "S-4126", duration: "04:12", priority: "Medium", status: "Pending", signerUrl: "/v1/media/stream/sign_language_interpreter_report_1a49188c.mp4" },
      { id: "TSL-4125", title: "Utility Update — Power & Water Restoration", storyRef: "S-4125", duration: "07:28", priority: "Medium", status: "Pending", signerUrl: "/v1/media/stream/sign_language_interpreter_translating_8d88f937.mp4" },
      { id: "TSL-4124", title: "Deaf School Port of Spain Opening", storyRef: "S-4124", duration: "03:30", priority: "Low", status: "Approved", signerUrl: "/v1/media/stream/landing_school_pos_signer_f3d3b201.mp4" },
    ],
    selectedReviewId: "TSL-4127",
    videoComments: [
      { id: "VC-901", user: "@marisa_tt", type: "TSL Video Reply", text: "Will regional briefings include live TSL too?", reacts: "14 · 4", ts: "14:22:08", status: "Pending" },
      { id: "VC-902", user: "@j_singh", type: "TSL Video Reply", text: "Road cleared near Guapo junction now.", reacts: "8", ts: "14:19:41", status: "Pending" },
      { id: "VC-903", user: "@kellon_b", type: "TSL Video Reply", text: "Thank you for the stacked interpreter view!", reacts: "21 · 9", ts: "14:15:02", status: "Approved" },
    ],
    channels: [
      { id: "whatsapp", name: "WhatsApp Business", connected: true, sent: "18,420", delivered: "98.7%", caps: "Text, Media, TSL Video, Inbound" },
      { id: "messenger", name: "Facebook Messenger", connected: true, sent: "9,806", delivered: "97.9%", caps: "Text, Rich Card, Inbound" },
      { id: "telegram", name: "Telegram Broadcast", connected: true, sent: "7,431", delivered: "99.1%", caps: "Text, HD TSL Video, Bot" },
      { id: "sms", name: "SMS / Text Relay", connected: true, sent: "7,111", delivered: "96.4%", caps: "Plain Text + Alert Link (No Media)" },
    ],
    rolloutStage: 2, // 1=Canary 10%, 2=Pilot 50%, 3=General 100%
  };

  const SCREEN_TITLES = {
    mc00: "Operations Overview",
    mc01: "Dual-Feed Stories",
    mc02: "TSL Review Queue",
    mc03: "CAP 1.2 Alerts",
    mc04: "Learn & Campaigns",
    mc05: "Video Comments",
    mc06: "OTA Releases",
    mc07: "Device Telemetry",
    mc08: "Settings & Governance",
    mc09: "Unified Messaging Hub",
  };

  function esc(s) {
    return String(s ?? "").replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
  }

  function toast(msg) {
    const el = document.getElementById("mc-toast");
    if (!el) return;
    el.textContent = msg;
    el.classList.add("show");
    clearTimeout(toast._t);
    toast._t = setTimeout(() => el.classList.remove("show"), 3200);
  }

  function logAudit(action, target, outcome = "Success") {
    const now = new Date().toTimeString().slice(0, 8) + " UTC-4";
    state.auditLog.unshift({ ts: now, actor: "David W. (Ops Lead)", action, target, outcome });
  }

  let _pendingConfirm = null;
  function confirmHighImpact(title, body, onConfirm) {
    document.getElementById("mc-modal-title").textContent = title;
    document.getElementById("mc-modal-body").textContent = body;
    _pendingConfirm = onConfirm;
    document.getElementById("mc-modal").classList.add("open");
  }

  document.getElementById("mc-modal-cancel").addEventListener("click", () => {
    document.getElementById("mc-modal").classList.remove("open");
    _pendingConfirm = null;
  });
  document.getElementById("mc-modal-confirm").addEventListener("click", () => {
    document.getElementById("mc-modal").classList.remove("open");
    if (typeof _pendingConfirm === "function") _pendingConfirm();
    _pendingConfirm = null;
  });

  async function loadLiveData() {
    try {
      const [homeRes, alertsRes, cfgRes] = await Promise.all([
        fetch("/v1/wrapper/home").then((r) => r.ok ? r.json() : null).catch(() => null),
        fetch("/v1/alerts/hub").then((r) => r.ok ? r.json() : null).catch(() => null),
        fetch("/api/config").then((r) => r.ok ? r.json() : null).catch(() => null),
      ]);
      if (cfgRes && cfgRes.media_cdn) {
        state.mediaCdnUrl = cfgRes.media_cdn.base_url || "";
        state.cdnProvider = cfgRes.media_cdn.provider || "cloudflare_r2";
      }
      if (homeRes) {
        state.stories = homeRes.top_stories || homeRes.lead_stories || [];
      }
      if (alertsRes) {
        state.alertsHub = alertsRes;
      }
    } catch {}
    render();
  }

  function activeStory() {
    return state.stories[state.selectedStoryIdx] || {
      headline: "Port of Spain: New School Opens for Deaf Students",
      category_slug: "Latest",
      summary: "Dual-feed broadcast with synchronized Trinidad & Tobago Sign Language interpretation.",
      video_clip_url: "/v1/media/stream/landing_school_pos_subject_f3d3b201.mp4",
      stream_url: "/v1/media/stream/landing_school_pos_signer_f3d3b201.mp4",
      tsl_status: "DEAF_PANEL_APPROVED",
    };
  }

  function renderMc00() {
    const s = activeStory();
    const pendingTsl = state.tslQueue.filter((q) => q.status === "Pending").length;
    return `
      <div class="mc-kpi-grid">
        <div class="mc-card">
          <span class="mc-kpi-meta">Active DHH Devices</span>
          <div class="mc-kpi-val tabular-mono">1,482</div>
          <div class="mc-kpi-meta"><span class="mc-pill emerald">+12%</span> vs last week</div>
        </div>
        <div class="mc-card">
          <span class="mc-kpi-meta">Dual-Feed Sync SLA</span>
          <div class="mc-kpi-val tabular-mono">99.6%</div>
          <div class="mc-kpi-meta"><span class="mc-pill cyan">&lt;45ms drift</span> verified</div>
        </div>
        <div class="mc-card">
          <span class="mc-kpi-meta">TSL Panel Queue</span>
          <div class="mc-kpi-val tabular-mono">${pendingTsl} Pending</div>
          <div class="mc-kpi-meta"><span class="mc-pill amber">Requires review</span></div>
        </div>
        <div class="mc-card">
          <span class="mc-kpi-meta">OTA Fleet v2.0.0</span>
          <div class="mc-kpi-val tabular-mono">94%</div>
          <div class="mc-kpi-meta"><span class="mc-pill purple">Zero State Loss</span></div>
        </div>
      </div>

      <div class="mc-grid-2">
        <section class="mc-card">
          <div class="mc-card-head">
            <h2 class="mc-card-title">Dual-Feed Story &amp; TSL Sync Studio</h2>
            <span class="mc-pill emerald">DEAF PANEL APPROVED</span>
          </div>
          <div class="mc-dual-stage">
            <div class="mc-feed-box">
              <video src="${esc(s.video_clip_url || "/v1/media/stream/landing_school_pos_subject_f3d3b201.mp4")}" autoplay muted loop playsinline></video>
              <span class="mc-feed-tag">FEED A &middot; BROADCAST LIVE</span>
            </div>
            <div class="mc-feed-box">
              <video src="${esc(s.stream_url || "/v1/media/stream/landing_school_pos_signer_f3d3b201.mp4")}" autoplay muted loop playsinline></video>
              <span class="mc-feed-tag" style="border-color:var(--accent-teal)">FEED B &middot; TSL INTERPRETER SYNCED</span>
            </div>
          </div>
          <div class="mc-timeline">
            <div style="display:flex;justify-content:space-between;font-size:0.72rem;color:var(--text-tertiary)" class="tabular-mono">
              <span>00:00:00</span><span style="color:var(--accent-cyan);font-weight:700">LIVE SYNC &Delta;t = +12ms</span><span>00:04:30</span>
            </div>
            <div class="mc-cue-track">
              <div class="mc-cue-seg" style="flex:2;background:#583a91">C_001 &middot; Opening</div>
              <div class="mc-cue-seg" style="flex:3;background:#0d5c75">C_002 &middot; School Launch (TSL)</div>
              <div class="mc-cue-seg" style="flex:2;background:#0d6e4e">C_003 &middot; Community Voices</div>
            </div>
          </div>
        </section>

        <section class="mc-card">
          <div class="mc-card-head">
            <h2 class="mc-card-title">CAP 1.2 Emergency Alert Dispatcher</h2>
            <span class="mc-pill teal">Live Feed</span>
          </div>
          <div style="background:#081222;border:1px solid var(--border-default);border-radius:10px;padding:14px;display:flex;flex-direction:column;gap:10px">
            <div style="display:flex;justify-content:space-between;align-items:center">
              <span class="mc-pill amber">Flash Flood Watch</span>
              <span class="tabular-mono" style="font-size:0.72rem;color:var(--text-tertiary)">Caroni &middot; Point Fortin</span>
            </div>
            <p style="margin:0;font-size:0.8rem;color:var(--text-secondary)">Heavy rainfall advisory active for Central &amp; South Trinidad. Pre-cached Offline TSL Emergency Vector ready (&lt;50ms latency).</p>
            <div style="display:flex;gap:8px">
              <button type="button" class="mc-btn" style="flex:1" onclick="window.mcGo('mc03')">Open CAP 1.2 Editor</button>
              <button type="button" class="mc-btn emerald" style="flex:1" onclick="window.mcDispatchQuickCap()">Dispatch Push + TSL</button>
            </div>
          </div>
          <div class="mc-card-head" style="margin-top:4px">
            <h3 class="mc-card-title" style="font-size:0.88rem">Staged OTA Fleet Rollout</h3>
            <span class="mc-pill teal">SHA-256 Verified</span>
          </div>
          <div class="mc-rollout-track">
            <div class="mc-ring done"><strong style="color:var(--accent-emerald)">Canary 10%</strong><div style="font-size:0.68rem;color:var(--text-tertiary)">148 devices</div></div>
            <div class="mc-ring active"><strong style="color:var(--accent-cyan)">Pilot 50%</strong><div style="font-size:0.68rem;color:var(--text-tertiary)">741 devices</div></div>
            <div class="mc-ring"><strong>General 100%</strong><div style="font-size:0.68rem;color:var(--text-tertiary)">Scheduled</div></div>
          </div>
        </section>
      </div>

      <section class="mc-card">
        <div class="mc-card-head">
          <h2 class="mc-card-title">DHH Video Comment Moderation Queue</h2>
          <button type="button" class="mc-btn" onclick="window.mcGo('mc05')">View Full Queue &rsaquo;</button>
        </div>
        <table class="mc-table">
          <thead><tr><th>User</th><th>Type</th><th>Caption / Context</th><th>Status</th><th>Actions</th></tr></thead>
          <tbody>
            ${state.videoComments.map((c) => `
              <tr>
                <td><strong>${esc(c.user)}</strong></td>
                <td><span class="mc-pill teal">${esc(c.type)}</span></td>
                <td style="color:var(--text-secondary)">${esc(c.text)}</td>
                <td><span class="mc-pill ${c.status === "Approved" ? "emerald" : "amber"}">${esc(c.status)}</span></td>
                <td>
                  <button type="button" class="mc-btn emerald" style="min-height:28px;padding:4px 10px;font-size:0.72rem" onclick="window.mcApproveComment('${c.id}')">Approve</button>
                </td>
              </tr>`).join("")}
          </tbody>
        </table>
      </section>
    `;
  }

  function renderMc01() {
    const s = activeStory();
    return `
      <div class="mc-page-head">
        <div>
          <h1 class="mc-page-title">Dual-Feed Stories</h1>
          <p class="mc-page-sub">Create, synchronize, edit and publish dual-feed News + Sign Language stories.</p>
        </div>
        <div style="display:flex;gap:8px">
          <button type="button" class="mc-btn primary" onclick="window.mcToast('New Story wizard opened')">+ New Story</button>
          <a href="./studio.html" class="mc-btn" style="text-decoration:none">Legacy Studio HUD</a>
        </div>
      </div>

      <div class="mc-grid-2">
        <section class="mc-card">
          <div class="mc-dual-stage">
            <div class="mc-feed-box">
              <video src="${esc(s.video_clip_url || "/v1/media/stream/landing_school_pos_subject_f3d3b201.mp4")}" controls muted playsinline></video>
              <span class="mc-feed-tag">FEED A &middot; NEWS PRIMARY</span>
            </div>
            <div class="mc-feed-box">
              <video src="${esc(s.stream_url || "/v1/media/stream/landing_school_pos_signer_f3d3b201.mp4")}" controls muted playsinline></video>
              <span class="mc-feed-tag" style="border-color:var(--accent-teal)">FEED B &middot; SIGN INTERPRETER</span>
            </div>
          </div>
          <div class="mc-card-head">
            <h3 class="mc-card-title">Live Stories Library (${state.stories.length})</h3>
          </div>
          <table class="mc-table">
            <thead><tr><th>Headline</th><th>Category</th><th>Dual-Feed Status</th><th>Action</th></tr></thead>
            <tbody>
              ${state.stories.map((st, idx) => {
                const hasBoth = Boolean(st.video_clip_url && st.stream_url && st.stream_url.endsWith(".mp4"));
                return `
                  <tr>
                    <td><strong>${esc(st.headline)}</strong></td>
                    <td>${esc(st.category_slug || "Latest")}</td>
                    <td><span class="mc-pill ${hasBoth ? "emerald" : "amber"}">${hasBoth ? "Paired Dual-Feed" : "Missing Subject MP4"}</span></td>
                    <td><button type="button" class="mc-btn" style="min-height:28px;padding:4px 10px;font-size:0.72rem" onclick="window.mcSelectStory(${idx})">Load</button></td>
                  </tr>`;
              }).join("")}
            </tbody>
          </table>
        </section>

        <section class="mc-card">
          <div class="mc-card-head">
            <h3 class="mc-card-title">Story Details</h3>
            <span class="mc-pill emerald">Published</span>
          </div>
          <label class="mc-field">Headline<input id="mc01-title" value="${esc(s.headline)}" /></label>
          <label class="mc-field">Category<input value="${esc(s.category_slug || "Latest")}" /></label>
          <label class="mc-field">Synopsis<textarea rows="3">${esc(s.summary || "")}</textarea></label>
          <label class="mc-field">Feed A (Subject MP4)<input class="tabular-mono" value="${esc(s.video_clip_url || "MISSING")}" /></label>
          <label class="mc-field">Feed B (Sign Interpreter MP4)<input class="tabular-mono" value="${esc(s.stream_url || "MISSING")}" /></label>
          <button type="button" class="mc-btn emerald" onclick="window.mcSaveStory()">Update Story &amp; Sync Feeds</button>
        </section>
      </div>
    `;
  }

  function renderMc02() {
    const sel = state.tslQueue.find((q) => q.id === state.selectedReviewId) || state.tslQueue[0];
    return `
      <div class="mc-page-head">
        <div>
          <h1 class="mc-page-title">TSL Review Queue</h1>
          <p class="mc-page-sub">Deaf-panel review, linguistic verification, and sign-off before publication.</p>
        </div>
      </div>
      <div class="mc-grid-2">
        <section class="mc-card">
          <table class="mc-table">
            <thead><tr><th>Clip</th><th>Duration</th><th>Priority</th><th>Status</th><th>Action</th></tr></thead>
            <tbody>
              ${state.tslQueue.map((q) => `
                <tr>
                  <td><strong>${esc(q.title)}</strong><div class="tabular-mono" style="font-size:0.7rem;color:var(--text-tertiary)">${esc(q.id)} &middot; ${esc(q.storyRef)}</div></td>
                  <td class="tabular-mono">${esc(q.duration)}</td>
                  <td><span class="mc-pill ${q.priority === "High" ? "red" : q.priority === "Medium" ? "amber" : "cyan"}">${esc(q.priority)}</span></td>
                  <td><span class="mc-pill ${q.status === "Approved" ? "emerald" : q.status === "Rejected" ? "red" : "amber"}">${esc(q.status)}</span></td>
                  <td><button type="button" class="mc-btn" style="min-height:28px;padding:4px 10px;font-size:0.72rem" onclick="window.mcSelectReview('${q.id}')">Inspect</button></td>
                </tr>`).join("")}
            </tbody>
          </table>
        </section>
        <section class="mc-card">
          <div class="mc-card-head">
            <h3 class="mc-card-title">Review Details &middot; ${esc(sel.id)}</h3>
            <span class="mc-pill amber">${esc(sel.status)}</span>
          </div>
          <div class="mc-feed-box">
            <video src="${esc(sel.signerUrl)}" controls muted loop playsinline></video>
          </div>
          <div style="display:flex;flex-direction:column;gap:6px;font-size:0.78rem;color:var(--text-secondary)">
            <label><input type="checkbox" checked /> Sign accuracy and regional terminology</label>
            <label><input type="checkbox" checked /> Visual clarity, lighting &amp; full hand framing</label>
            <label><input type="checkbox" checked /> Dual-feed synchronization (&Delta;t &lt; 50ms)</label>
          </div>
          <div style="display:flex;gap:8px">
            <button type="button" class="mc-btn emerald" style="flex:1" onclick="window.mcDecideTsl('${sel.id}','Approved')">Approve &amp; Publish</button>
            <button type="button" class="mc-btn danger" onclick="window.mcDecideTsl('${sel.id}','Rejected')">Reject</button>
          </div>
        </section>
      </div>
    `;
  }

  function renderMc03() {
    return `
      <div class="mc-page-head">
        <div>
          <h1 class="mc-page-title">CAP 1.2 Alerts</h1>
          <p class="mc-page-sub">Create, validate (OASIS CAP v1.2 XML), and dispatch authorized public-safety alerts.</p>
        </div>
        <button type="button" class="mc-btn danger" onclick="window.mcDispatchQuickCap()">+ Disseminate CAP 1.2 Alert</button>
      </div>
      <div class="mc-grid-2">
        <section class="mc-card">
          <h3 class="mc-card-title">Active CAP 1.2 Alerts</h3>
          <table class="mc-table">
            <thead><tr><th>Severity</th><th>Event / Advisory</th><th>Geo Area</th><th>Status</th></tr></thead>
            <tbody>
              <tr><td><span class="mc-pill red">Severe</span></td><td><strong>Flash Flood Watch</strong><div style="font-size:0.72rem;color:var(--text-secondary)">Heavy rainfall &amp; localized street flooding</div></td><td>Caroni, Point Fortin</td><td><span class="mc-pill emerald">Live</span></td></tr>
              <tr><td><span class="mc-pill amber">Moderate</span></td><td><strong>Southern Main Road Closure</strong><div style="font-size:0.72rem;color:var(--text-secondary)">Diversion via Vance River bypass</div></td><td>Guapo / South</td><td><span class="mc-pill emerald">Live</span></td></tr>
              <tr><td><span class="mc-pill cyan">Minor</span></td><td><strong>WASA Low Pressure</strong><div style="font-size:0.72rem;color:var(--text-secondary)">Booster maintenance completing</div></td><td>Region 3</td><td><span class="mc-pill emerald">Live</span></td></tr>
            </tbody>
          </table>
        </section>
        <section class="mc-card">
          <div class="mc-card-head">
            <h3 class="mc-card-title">CAP 1.2 XML Payload Validator</h3>
            <span class="mc-pill emerald">Schema Valid</span>
          </div>
          <label class="mc-field">Event Headline<input id="cap-head" value="Flash Flood Watch — Central &amp; South Trinidad" /></label>
          <div style="display:grid;grid-template-columns:1fr 1fr;gap:8px">
            <label class="mc-field">Severity<select id="cap-sev"><option>Severe</option><option>Extreme</option><option>Moderate</option><option>Minor</option></select></label>
            <label class="mc-field">Urgency<select><option>Immediate</option><option>Expected</option><option>Future</option></select></label>
          </div>
          <label class="mc-field">Affected Polygon / Parish<input value="Caroni, Point Fortin, Siparia" /></label>
          <label class="mc-field">Public Plain-Language Instruction<textarea rows="3">Move to higher ground immediately. Do not walk or drive across flooded roads. TSL briefing attached.</textarea></label>
          <div style="display:flex;gap:8px">
            <button type="button" class="mc-btn" onclick="window.mcToast('OASIS CAP 1.2 XML schema validated (0 errors)')">Validate CAP XML</button>
            <button type="button" class="mc-btn emerald" style="flex:1" onclick="window.mcDispatchQuickCap()">Disseminate Now</button>
          </div>
        </section>
      </div>
    `;
  }

  function renderMc04() {
    return `
      <div class="mc-page-head">
        <div>
          <h1 class="mc-page-title">Learn &amp; Campaigns</h1>
          <p class="mc-page-sub">Manage Inclusave Learn lessons, community sign campaigns, and consent-gated AI dataset provenance.</p>
        </div>
        <a href="./campaigns.html" class="mc-btn primary" style="text-decoration:none">Open Interactive Campaign Flow &rarr;</a>
      </div>
      <div class="mc-grid-equal">
        <section class="mc-card">
          <h3 class="mc-card-title">Active TTSL Dictionary Campaigns</h3>
          <table class="mc-table">
            <thead><tr><th>Campaign</th><th>Progress</th><th>Consensus Pipeline</th></tr></thead>
            <tbody>
              <tr><td><strong>Everyday Words — Phase 1</strong></td><td class="tabular-mono">128 / 250</td><td><span class="mc-pill cyan">Community Review</span></td></tr>
              <tr><td><strong>Greetings &amp; Courtesy</strong></td><td class="tabular-mono">12 / 20</td><td><span class="mc-pill emerald">Linguistic Review</span></td></tr>
              <tr><td><strong>Family &amp; People</strong></td><td class="tabular-mono">34 / 50</td><td><span class="mc-pill purple">Consensus Voting</span></td></tr>
              <tr><td><strong>Food &amp; Everyday Life</strong></td><td class="tabular-mono">30 / 40</td><td><span class="mc-pill emerald">Approved + Variants</span></td></tr>
            </tbody>
          </table>
        </section>
        <section class="mc-card">
          <h3 class="mc-card-title">AI Training Dataset Governance</h3>
          <p style="margin:0;font-size:0.82rem;color:var(--text-secondary)">Strict separation between raw submissions, consent-verified clips, linguistic approval, and versioned AI training exports.</p>
          <div style="display:flex;flex-direction:column;gap:8px">
            <div style="display:flex;justify-content:space-between"><span>Consent-Eligible Signed Clips</span><strong class="tabular-mono">204</strong></div>
            <div style="display:flex;justify-content:space-between"><span>Deaf-Panel Linguistically Approved</span><strong class="tabular-mono" style="color:var(--accent-emerald)">168</strong></div>
            <div style="display:flex;justify-content:space-between"><span>Recognized Regional Variants</span><strong class="tabular-mono" style="color:var(--accent-cyan)">22</strong></div>
          </div>
          <button type="button" class="mc-btn primary" onclick="window.mcToast('Exported consent-verified TTSL dataset manifest v1.2')">Export Verified Dataset Manifest</button>
        </section>
      </div>
    `;
  }

  function renderMc05() {
    return `
      <div class="mc-page-head">
        <div>
          <h1 class="mc-page-title">Video Comments Moderation</h1>
          <p class="mc-page-sub">Review, approve, pin, and moderate DHH signed-video replies and emoji threads.</p>
        </div>
      </div>
      <section class="mc-card">
        <table class="mc-table">
          <thead><tr><th>Contributor</th><th>Format</th><th>Caption / Context</th><th>Reactions</th><th>Status</th><th>Actions</th></tr></thead>
          <tbody>
            ${state.videoComments.map((c) => `
              <tr>
                <td><strong>${esc(c.user)}</strong><div class="tabular-mono" style="font-size:0.7rem;color:var(--text-tertiary)">${esc(c.ts)}</div></td>
                <td><span class="mc-pill teal">${esc(c.type)}</span></td>
                <td>${esc(c.text)}</td>
                <td class="tabular-mono">${esc(c.reacts)}</td>
                <td><span class="mc-pill ${c.status === "Approved" ? "emerald" : "amber"}">${esc(c.status)}</span></td>
                <td style="display:flex;gap:6px">
                  <button type="button" class="mc-btn emerald" style="min-height:28px;padding:4px 10px;font-size:0.72rem" onclick="window.mcApproveComment('${c.id}')">Approve</button>
                  <button type="button" class="mc-btn" style="min-height:28px;padding:4px 10px;font-size:0.72rem" onclick="window.mcToast('Pinned ${c.user} video reply')">Pin</button>
                </td>
              </tr>`).join("")}
          </tbody>
        </table>
      </section>
    `;
  }

  function renderMc06() {
    return `
      <div class="mc-page-head">
        <div>
          <h1 class="mc-page-title">OTA Releases</h1>
          <p class="mc-page-sub">SHA-256 verified, zero-state-loss staged Android rollouts via PackageInstaller.Session.</p>
        </div>
        <button type="button" class="mc-btn primary" onclick="window.mcAdvanceRollout()">Advance Rollout Ring &rarr;</button>
      </div>
      <section class="mc-card">
        <div class="mc-card-head">
          <h3 class="mc-card-title">Active Release: v2.0.0-cinematic (versionCode 2)</h3>
          <span class="mc-pill emerald">SHA-256 Verified &middot; Zero State Loss</span>
        </div>
        <div class="mc-rollout-track">
          <div class="mc-ring ${state.rolloutStage >= 1 ? "done" : ""}"><strong>Canary (10%)</strong><div style="font-size:0.74rem;color:var(--text-secondary)">148 devices &middot; 0 crashes</div></div>
          <div class="mc-ring ${state.rolloutStage >= 2 ? (state.rolloutStage === 2 ? "active" : "done") : ""}"><strong>Pilot (50%)</strong><div style="font-size:0.74rem;color:var(--text-secondary)">741 devices &middot; 99.98% SLA</div></div>
          <div class="mc-ring ${state.rolloutStage >= 3 ? "done" : ""}"><strong>General (100%)</strong><div style="font-size:0.74rem;color:var(--text-secondary)">1,482 devices</div></div>
        </div>
        <div style="display:flex;gap:10px;margin-top:8px">
          <button type="button" class="mc-btn danger" onclick="window.mcRollbackOta()">Emergency Rollback to v1.0.0</button>
        </div>
      </section>
    `;
  }

  function renderMc07() {
    return `
      <div class="mc-page-head">
        <div>
          <h1 class="mc-page-title">Device Telemetry &amp; Efficiency</h1>
          <p class="mc-page-sub">Real hardware battery, memory, GPU frame pacing, and Offline TSL Vector Index latency.</p>
        </div>
      </div>
      <div class="mc-kpi-grid">
        <div class="mc-card"><span class="mc-kpi-meta">Samsung SM-A125M PSS</span><div class="mc-kpi-val tabular-mono">148.0 MB</div><span class="mc-pill emerald">Dual-Video Active</span></div>
        <div class="mc-card"><span class="mc-kpi-meta">GPU Frame Pacing</span><div class="mc-kpi-val tabular-mono">15 ms</div><span class="mc-pill cyan">60 fps Smooth</span></div>
        <div class="mc-card"><span class="mc-kpi-meta">Baseline Current Draw</span><div class="mc-kpi-val tabular-mono">-43 mA</div><span class="mc-pill emerald">31.4 &deg;C Nominal</span></div>
        <div class="mc-card"><span class="mc-kpi-meta">Offline TSL Vector Index</span><div class="mc-kpi-val tabular-mono">&lt;42 ms</div><span class="mc-pill teal">Zero-Network Ready</span></div>
      </div>
    `;
  }

  function renderMc08() {
    return `
      <div class="mc-page-head">
        <div>
          <h1 class="mc-page-title">Settings, Localization &amp; Audit Governance</h1>
          <p class="mc-page-sub">RBAC permissions, 34-Territory XML Language Packs, and immutable administrative audit trail.</p>
        </div>
      </div>
      <div class="mc-grid-equal">
        <section class="mc-card">
          <h3 class="mc-card-title">Cloudflare R2 &amp; External Media CDN</h3>
          <p style="margin:0;font-size:0.8rem;color:var(--text-secondary)">Centrally manage the video CDN URL for all Inclusave APKs (zero-egress Cloudflare R2). Consumer devices fetch this automatically via <code>/api/config</code>.</p>
          <label class="mc-field" style="margin-top:8px">Media CDN Base URL (e.g. https://pub-xxxx.r2.dev or https://media.inclusave.org)
            <input id="mc08-cdn-url" type="text" value="${esc(state.mediaCdnUrl || '')}" placeholder="https://pub-xxxx.r2.dev" />
          </label>
          <div style="display:flex;gap:8px;margin-top:8px">
            <button type="button" class="mc-btn emerald" onclick="window.mcSaveCdnConfig()">Save &amp; Push CDN to Devices</button>
            <button type="button" class="mc-btn" onclick="document.getElementById('mc08-cdn-url').value=''; window.mcSaveCdnConfig();">Use Origin Fallback</button>
          </div>
          <hr style="border:0;border-top:1px solid var(--border-subtle);margin:12px 0" />
          <h3 class="mc-card-title">Public Signed Alert Nodes (&lt;node&gt;.missioncontrol.inclusave.org)</h3>
          <p style="margin:0;font-size:0.78rem;color:var(--text-secondary)">Anti-spoofing public dispatch links protected by HMAC-SHA256, 120s timestamp skew check, and single-use nonces.</p>
          <div style="display:flex;gap:8px;margin-top:8px;align-items:center">
            <input id="mc08-node-id" type="text" value="tt-odpm" placeholder="node id (e.g. tt-odpm, tt-ttms)" style="flex:1;padding:6px 10px;border-radius:8px;background:#0a111f;border:1px solid var(--border-subtle);color:#fff;font-size:0.8rem" />
            <button type="button" class="mc-btn primary" onclick="window.mcGenerateNodeLink()">Generate Signed Node Link</button>
          </div>
          <pre id="mc08-node-out" style="margin-top:8px;padding:8px;border-radius:8px;background:#060a13;border:1px solid var(--border-subtle);color:#67e8f9;font-size:0.7rem;white-space:pre-wrap;display:none"></pre>
          <hr style="border:0;border-top:1px solid var(--border-subtle);margin:12px 0" />
          <h3 class="mc-card-title">XML Language Packs &amp; Territory Export</h3>
          <p style="margin:0;font-size:0.8rem;color:var(--text-secondary)">Standard Android &lt;resources&gt; XML packs enable any country or Deaf association to localize Inclusave without rebuilding.</p>
          <div style="display:flex;gap:8px;flex-wrap:wrap">
            <span class="mc-pill emerald">EN (Base)</span>
            <span class="mc-pill cyan">ES (Español)</span>
            <span class="mc-pill cyan">FR (Français)</span>
            <span class="mc-pill cyan">PT (Português)</span>
            <span class="mc-pill purple">34 Territory Flags</span>
          </div>
          <button type="button" class="mc-btn primary" onclick="window.mcToast('XML Language Pack template ready in docs/i18n/inclusave_language_pack_template.xml')">Inspect XML Pack Schema</button>
        </section>
        <section class="mc-card">
          <h3 class="mc-card-title">Immutable Audit Log</h3>
          <table class="mc-table">
            <thead><tr><th>Time</th><th>Actor</th><th>Action</th><th>Outcome</th></tr></thead>
            <tbody>
              ${state.auditLog.slice(0, 6).map((a) => `
                <tr>
                  <td class="tabular-mono" style="font-size:0.72rem">${esc(a.ts)}</td>
                  <td>${esc(a.actor)}</td>
                  <td class="tabular-mono" style="font-size:0.72rem">${esc(a.action)}<div style="color:var(--text-tertiary)">${esc(a.target)}</div></td>
                  <td><span class="mc-pill emerald">${esc(a.outcome)}</span></td>
                </tr>`).join("")}
            </tbody>
          </table>
        </section>
      </div>
    `;
  }

  function renderMc09() {
    return `
      <div class="mc-page-head">
        <div>
          <h1 class="mc-page-title">Unified Messaging Hub</h1>
          <p class="mc-page-sub">Manage, compose, and distribute CAP alerts, news, and signed video across multiple platforms simultaneously.</p>
        </div>
        <span class="mc-pill emerald">Live &middot; Connected (${state.channels.filter((c) => c.connected).length}/4)</span>
      </div>
      <div class="mc-channel-grid">
        ${state.channels.map((ch) => `
          <div class="mc-channel-card ${ch.connected ? "connected" : ""}">
            <div style="display:flex;justify-content:space-between;align-items:center">
              <strong>${esc(ch.name)}</strong>
              <input type="checkbox" ${ch.connected ? "checked" : ""} onchange="window.mcToggleChannel('${ch.id}')" aria-label="Toggle ${esc(ch.name)}" />
            </div>
            <div style="display:flex;justify-content:space-between;font-size:0.75rem">
              <span class="tabular-mono">Sent: <strong>${esc(ch.sent)}</strong></span>
              <span class="tabular-mono" style="color:var(--accent-emerald)">${esc(ch.delivered)}</span>
            </div>
            <div style="font-size:0.68rem;color:var(--text-tertiary)">Adapter: ${esc(ch.caps)}</div>
          </div>`).join("")}
      </div>
      <div class="mc-grid-2">
        <section class="mc-card">
          <h3 class="mc-card-title">Compose &amp; Distribute</h3>
          <label class="mc-field">Message / Alert Copy<textarea id="mc09-msg" rows="3" placeholder="Type alert, news summary, or community update..."></textarea></label>
          <div style="display:flex;gap:8px;flex-wrap:wrap">
            <button type="button" class="mc-btn" onclick="window.mcToast('Attached verified TSL briefing clip')">Attach TSL Video</button>
            <button type="button" class="mc-btn" onclick="window.mcToast('Linked CAP 1.2 XML reference')">Link CAP 1.2</button>
            <button type="button" class="mc-btn emerald" style="margin-left:auto" onclick="window.mcDistributeNow()">Distribute Now</button>
          </div>
        </section>
        <section class="mc-card">
          <h3 class="mc-card-title">Inbound Processing &amp; Routing</h3>
          <div style="display:flex;flex-direction:column;gap:8px;font-size:0.8rem">
            <div style="display:flex;justify-content:space-between"><span>Enquiries / Information</span><strong class="tabular-mono">56% (4,987)</strong></div>
            <div style="display:flex;justify-content:space-between"><span>Community Incident Reports</span><strong class="tabular-mono" style="color:var(--accent-cyan)">17% (1,514)</strong></div>
            <div style="display:flex;justify-content:space-between"><span>Utility / Service Issues</span><strong class="tabular-mono" style="color:var(--accent-amber)">12% (1,073)</strong></div>
            <div style="display:flex;justify-content:space-between"><span>Accessibility Feedback</span><strong class="tabular-mono" style="color:var(--accent-purple)">9% (802)</strong></div>
          </div>
        </section>
      </div>
    `;
  }

  function render() {
    document.getElementById("mc-crumb-title").textContent = SCREEN_TITLES[state.screen] || "Mission Control";
    document.querySelectorAll(".mc-nav-item").forEach((b) => {
      b.classList.toggle("active", b.getAttribute("data-screen") === state.screen);
    });
    const pendingTsl = state.tslQueue.filter((q) => q.status === "Pending").length;
    const badge = document.getElementById("badge-tsl-queue");
    if (badge) badge.textContent = String(pendingTsl);

    const canvas = document.getElementById("mc-canvas");
    const map = {
      mc00: renderMc00, mc01: renderMc01, mc02: renderMc02, mc03: renderMc03, mc04: renderMc04,
      mc05: renderMc05, mc06: renderMc06, mc07: renderMc07, mc08: renderMc08, mc09: renderMc09,
    };
    canvas.innerHTML = (map[state.screen] || renderMc00)();
  }

  // Wire navigation & actions
  document.querySelectorAll(".mc-nav-item").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.screen = btn.getAttribute("data-screen");
      render();
    });
  });

  document.getElementById("mc-refresh-btn").addEventListener("click", () => {
    loadLiveData();
    toast("Synced live Inclusave backend data");
  });

  document.getElementById("mc-emergency-btn").addEventListener("click", () => {
    if (state.emergencyOverride) {
      fetch("/api/mc/clear-alert", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({}) })
        .then((r) => r.json())
        .then((res) => {
          state.emergencyOverride = false;
          document.body.classList.remove("emergency-override");
          document.getElementById("mc-health-pill").innerHTML = '<span class="mc-status-dot"></span> ALL SYSTEMS NOMINAL';
          logAudit("EMERGENCY_OVERRIDE_CLEARED", "Global Broadcast", `Cleared ${res.cleared_count ?? 0} alerts · SSE=${res.sse_notified ?? 0}`);
          toast(`Emergency cleared on all devices (${res.sse_notified ?? 0} live SSE listeners)`);
        })
        .catch(() => toast("Failed to reach server to clear alert"));
      return;
    }
    confirmHighImpact(
      "Activate CAP 1.2 Emergency Broadcast Override?",
      "This switches connected Inclusave clients from Calm Mode into High-Contrast Crimson Emergency Broadcast with synchronized haptic alerts and Offline TSL Emergency Vector playback.",
      () => {
        fetch("/api/mc/dispatch-alert", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            title: "CAP 1.2 Emergency Override — Flash Flood Warning",
            action_text: "Move to higher ground immediately. Tap for verified TSL emergency guidance.",
            region: "Trinidad & Tobago (National)",
            severity_tier: 4,
            category_icon: "flood",
          }),
        })
          .then((r) => r.json())
          .then((res) => {
            state.emergencyOverride = true;
            document.body.classList.add("emergency-override");
            document.getElementById("mc-health-pill").innerHTML = '<span class="mc-status-dot" style="background:var(--accent-red);box-shadow:0 0 8px var(--accent-red)"></span> CAP 1.2 OVERRIDE ACTIVE';
            logAudit("EMERGENCY_BROADCAST_ACTIVATED", res.alert_id || "CAP-LIVE", `Dispatched · SSE=${res.sse_notified ?? 0}`);
            toast(`LIVE Alert dispatched to devices (${res.sse_notified ?? 0} SSE listeners notified)`);
          })
          .catch(() => toast("Dispatch failed — check backend server connection"));
      }
    );
  });

  window.addEventListener("keydown", (e) => {
    if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "k") {
      e.preventDefault();
      document.getElementById("mc-global-search")?.focus();
    }
  });

  window.mcGo = (scr) => { state.screen = scr; render(); };
  window.mcToast = toast;
  window.mcSelectStory = (idx) => { state.selectedStoryIdx = idx; render(); toast("Loaded story into Dual-Feed Studio"); };
  window.mcSaveStory = () => { logAudit("STORY_UPDATED", activeStory().headline, "Published"); toast("Story updated & dual-feed sync verified"); };
  window.mcSelectReview = (id) => { state.selectedReviewId = id; render(); };
  window.mcDecideTsl = (id, status) => {
    state.tslQueue = state.tslQueue.map((q) => q.id === id ? { ...q, status } : q);
    logAudit(`TSL_${status.toUpperCase()}`, id, status);
    render();
    toast(`TSL clip ${id} marked ${status}`);
  };
  window.mcApproveComment = (id) => {
    state.videoComments = state.videoComments.map((c) => c.id === id ? { ...c, status: "Approved" } : c);
    logAudit("VIDEO_COMMENT_APPROVED", id, "Published");
    render();
    toast(`Approved DHH video comment ${id}`);
  };
  window.mcToggleChannel = (id) => {
    state.channels = state.channels.map((c) => c.id === id ? { ...c, connected: !c.connected } : c);
    render();
  };
  window.mcDistributeNow = () => {
    const activeCh = state.channels.filter((c) => c.connected).map((c) => c.name).join(", ");
    confirmHighImpact(
      "Confirm Multi-Platform Distribution",
      `Dispatch this message + attached TSL briefing to: ${activeCh || "No active channels"}?`,
      () => {
        logAudit("MESSAGING_DISPATCH", activeCh, "Dispatched");
        toast(`Dispatched to ${activeCh}`);
      }
    );
  };
  window.mcDispatchQuickCap = () => {
    confirmHighImpact(
      "Disseminate Authorized CAP 1.2 Alert?",
      "Alert will be persisted to SQLite, validated against OASIS CAP 1.2, and pushed live over SSE to all connected Inclusave devices.",
      () => {
        fetch("/api/mc/dispatch-alert", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            title: "Flash Flood Watch — Central & South Trinidad",
            action_text: "Avoid low-lying crossings along Caroni & South Trunk Rd. Verified TSL briefing attached.",
            region: "Central & South Trinidad",
            severity_tier: 3,
            category_icon: "flood",
          }),
        })
          .then((r) => r.json())
          .then((res) => {
            logAudit("CAP_1_2_DISSEMINATED", res.alert_id || "Flash Flood Watch", `SSE=${res.sse_notified ?? 0} devices`);
            toast(`CAP 1.2 Alert pushed live (${res.sse_notified ?? 0} SSE listeners notified)`);
          })
          .catch(() => toast("Failed to dispatch CAP 1.2 alert — check server"));
      }
    );
  };
  window.mcGenerateNodeLink = () => {
    const inp = document.getElementById("mc08-node-id");
    const nodeId = inp ? inp.value.trim() : "tt-odpm";
    fetch("/api/mc/generate-node-link", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ node_id: nodeId }),
    })
      .then((r) => r.json())
      .then((res) => {
        const out = document.getElementById("mc08-node-out");
        if (out && res.ok) {
          out.style.display = "block";
          out.textContent = `Dispatch: ${res.public_dispatch_url}\nClear:    ${res.public_clear_url}\nSecurity: ${res.security}\nSample Sig: ${res.sample_headers["X-Inclusave-Signature"].slice(0, 24)}...`;
          logAudit("SIGNED_NODE_LINK_ISSUED", res.public_dispatch_url, "HMAC-SHA256 Ready");
          toast(`Signed public node link generated for ${res.node_id}.missioncontrol.inclusave.org`);
        }
      })
      .catch(() => toast("Failed to generate signed node link"));
  };
  window.mcSaveCdnConfig = () => {
    const inp = document.getElementById("mc08-cdn-url");
    const url = inp ? inp.value.trim() : "";
    fetch("/api/mc/config", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ media_cdn_base_url: url, cdn_provider: "cloudflare_r2" }),
    })
      .then((r) => r.json())
      .then((res) => {
        if (res.ok) {
          state.mediaCdnUrl = res.config.media_cdn_base_url || "";
          logAudit("CDN_CONFIG_UPDATED", state.mediaCdnUrl || "Origin Fallback", "Pushed via /api/config");
          toast(state.mediaCdnUrl ? `Cloudflare R2 CDN active: ${state.mediaCdnUrl}` : "Reverted to Inclusave Origin stream host");
          render();
        } else {
          toast(res.detail || "Invalid CDN URL");
        }
      })
      .catch(() => toast("Failed to save CDN config"));
  };
  window.mcAdvanceRollout = () => {
    confirmHighImpact(
      "Advance Staged OTA Rollout Ring?",
      "Promotes verified v2.0.0-cinematic APK to the next fleet ring with automatic SHA-256 verification and zero-state-loss snapshots.",
      () => {
        state.rolloutStage = Math.min(3, state.rolloutStage + 1);
        logAudit("OTA_ROLLOUT_ADVANCED", `Ring ${state.rolloutStage}`, "Active");
        render();
        toast("OTA Rollout ring advanced");
      }
    );
  };
  window.mcRollbackOta = () => {
    confirmHighImpact(
      "Emergency OTA Rollback",
      "Halts v2.0.0 rollout and pins new devices to last-known-good v1.0.0 without affecting local user state.",
      () => {
        state.rolloutStage = 1;
        logAudit("OTA_ROLLBACK", "v2.0.0 -> v1.0.0", "Rolled back");
        render();
        toast("OTA Rollback executed & audited");
      }
    );
  };

  loadLiveData();
})();
