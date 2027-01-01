/* Inclusave: The Dual-Feed Experience
 * Shared Slider Interaction + DualFeedPlayer + MediaCompareSlider + DHH Commentary
 */
(() => {
  const dfState = {
    story: null,
    splitPct: 50,         // Subject % (0..100). Drag left -> lower % (more Signer); Drag right -> higher % (more Subject)
    minSignerPx: 140,     // Configurable minimum interpreter width
    layoutMode: "auto",   // "auto" | "horizontal" | "vertical"
    compareMode: false,   // Deprecated duplicate-video split; main stage always splits Subject + Signer
    clarityEnhanced: false,
    lockAspect: (() => { try { return localStorage.getItem("inclusave.df.lockAspect") !== "0"; } catch { return true; } })(),
    ytMenuOpen: false,
    ytSubMenu: "root",    // "root" | "speed" | "layout" | "captions" | "sync" | "territory"
    territoryCode: "TT",
    langCode: "en",
    emojiDrawerOpen: false,
    comparePct: 50,
    topPane: "subject",   // "subject" | "signer" (who is on top in portrait / left in landscape)
    compareTop: "original",
    subjectPaused: false,
    signerPaused: false,
    subjectMuted: false,
    captionsVisible: true,
    captionSize: "md",    // "sm" | "md" | "lg"
    captionTheme: "classic", // "classic" | "amber"
    captionTrack: "signer",  // "signer" | "subject" | "both"
    captionShowGloss: false,
    captionMenuOpen: false,
    cinemaMode: false,
    cinemaDrawerOpen: false,
    activeTab: "comments", // "comments" | "details" | "transcript" | "related"
    cmtFilter: "all",     // "all" | "signed_video" | "timestamped"
    comments: [],
    replyToId: null,
    attachTimestamp: true,
    playbackRate: 1.0,
    syncOffsetMs: 0,
    syncTimer: null,
    recStream: null,
    recRecorder: null,
    recChunks: [],
    recDataUrl: "",
    recActive: false,
    recOpen: false,
  };

  const DF_EMOJIS = ["🤟","👏","🙌","👋","🙏","👀","✍️","🤝","❤️","🔥","😊","😂","😮","🤔","🎉","💡","🚨","💯"];
  const DF_TERRITORIES = [
    { code: "TT", flag: "🇹🇹", name: "Trinidad & Tobago", sign: "TTSL", lang: "en", relay: "999" },
    { code: "JM", flag: "🇯🇲", name: "Jamaica", sign: "JSL", lang: "en", relay: "119" },
    { code: "BB", flag: "🇧🇧", name: "Barbados", sign: "BSL/ASL", lang: "en", relay: "211" },
    { code: "GY", flag: "🇬🇾", name: "Guyana", sign: "ASL", lang: "en", relay: "911" },
    { code: "LC", flag: "🇱🇨", name: "Saint Lucia", sign: "SLSL", lang: "en", relay: "999" },
    { code: "HT", flag: "🇭🇹", name: "Haiti", sign: "LSH", lang: "fr", relay: "114" },
    { code: "DO", flag: "🇩🇴", name: "Dominican Rep.", sign: "LSRD", lang: "es", relay: "911" },
    { code: "US", flag: "🇺🇸", name: "United States", sign: "ASL", lang: "en", relay: "911" },
    { code: "CA", flag: "🇨🇦", name: "Canada", sign: "ASL/LSQ", lang: "en", relay: "911" },
    { code: "MX", flag: "🇲🇽", name: "Mexico", sign: "LSM", lang: "es", relay: "911" },
    { code: "BR", flag: "🇧🇷", name: "Brazil", sign: "LIBRAS", lang: "pt", relay: "190" },
    { code: "GB", flag: "🇬🇧", name: "United Kingdom", sign: "BSL", lang: "en", relay: "999" },
    { code: "FR", flag: "🇫🇷", name: "France", sign: "LSF", lang: "fr", relay: "114" },
    { code: "ES", flag: "🇪🇸", name: "Spain", sign: "LSE", lang: "es", relay: "112" },
    { code: "ZA", flag: "🇿🇦", name: "South Africa", sign: "SASL", lang: "en", relay: "112" },
    { code: "IN", flag: "🇮🇳", name: "India", sign: "ISL", lang: "en", relay: "112" },
  ];
  function getActiveTerritory() {
    return DF_TERRITORIES.find((t) => t.code === dfState.territoryCode) || DF_TERRITORIES[0];
  }

  function fmtSec(sec) {
    const s = Math.max(0, Math.floor(Number(sec) || 0));
    const m = Math.floor(s / 60);
    const r = s % 60;
    return `${m}:${String(r).padStart(2, "0")}`;
  }

  function esc(str) {
    return String(str ?? "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;");
  }

  function urlOf(path) {
    return typeof window.echoUrl === "function" ? window.echoUrl(path) : path;
  }

  function isPortraitViewport(el) {
    const pf = document.getElementById("phone-frame");
    const devPanel = document.querySelector(".dev-panel");
    const isDesktopWorkbench = devPanel && getComputedStyle(devPanel).display !== "none";
    if (isDesktopWorkbench && pf) {
      if (pf.classList.contains("landscape")) return false;
      return true;
    }
    if (el) {
      const r = el.getBoundingClientRect();
      if (r.width > 0) return r.width < 460;
    }
    return window.innerHeight > window.innerWidth;
  }

  window.togglePreviewSidebar = (forceCollapse) => {
    const collapsed = typeof forceCollapse === "boolean"
      ? forceCollapse
      : !document.body.classList.contains("sidebar-collapsed");
    document.body.classList.toggle("sidebar-collapsed", collapsed);
    try { localStorage.setItem("inclusave.preview.sidebarCollapsed", collapsed ? "1" : "0"); } catch {}
    const btn = document.getElementById("btn-toggle-sidebar");
    if (btn) btn.innerHTML = collapsed ? "&#9776; Show Panel" : "&#9776; Hide Panel";
    if (dfState.story && document.getElementById("df-player-card")) {
      setTimeout(() => window.dfRefreshOrientationInPlace(), 60);
    }
  };
  try {
    if (localStorage.getItem("inclusave.preview.sidebarCollapsed") === "1") {
      document.body.classList.add("sidebar-collapsed");
      const btn = document.getElementById("btn-toggle-sidebar");
      if (btn) btn.innerHTML = "&#9776; Show Panel";
    }
  } catch {}

  let _sliderAbort = null;

  // Shared pointer + touch + keyboard slider interaction helper used by BOTH DualFeedPlayer and MediaCompareSlider
  function attachSharedSliderDrag(handleEl, containerEl, { onChange, dragAnywhere = false }) {
    if (!handleEl || !containerEl) return;
    if (_sliderAbort) _sliderAbort.abort();
    _sliderAbort = new AbortController();
    const { signal } = _sliderAbort;

    let dragging = false;
    let activePointerId = null;

    const isVert = () => containerEl.classList.contains("df-vertical") || containerEl.classList.contains("df-compare-vertical");

    const updateFromClient = (clientX, clientY) => {
      const rect = containerEl.getBoundingClientRect();
      if (!rect.width || !rect.height) return;
      let pct = isVert()
        ? ((clientY - rect.top) / rect.height) * 100
        : ((clientX - rect.left) / rect.width) * 100;
      pct = Math.max(0, Math.min(100, Math.round(pct)));
      onChange(pct);
    };

    const startDrag = (e, clientX, clientY, targetEl) => {
      if (e.target && e.target.closest && e.target.closest(".df-pane-ctrls, .df-pane-badge")) return;
      if (e.cancelable) e.preventDefault();
      e.stopPropagation();
      dragging = true;
      if (e.pointerId !== undefined && targetEl && targetEl.setPointerCapture) {
        activePointerId = e.pointerId;
        try { targetEl.setPointerCapture(e.pointerId); } catch {}
      }
      updateFromClient(clientX, clientY);
    };

    const onMove = (e) => {
      if (!dragging) return;
      if (e.cancelable) e.preventDefault();
      const pt = e.touches && e.touches.length ? e.touches[0] : e;
      if (pt) updateFromClient(pt.clientX, pt.clientY);
    };

    const onUp = (e) => {
      if (!dragging) return;
      dragging = false;
      if (activePointerId !== null && e?.target?.releasePointerCapture) {
        try { e.target.releasePointerCapture(activePointerId); } catch {}
      }
      activePointerId = null;
    };

    const target = dragAnywhere ? containerEl : handleEl;
    if (window.PointerEvent) {
      target.addEventListener("pointerdown", (e) => {
        if (e.button !== undefined && e.button !== 0 && e.pointerType === "mouse") return;
        startDrag(e, e.clientX, e.clientY, target);
      }, { signal });
      target.addEventListener("pointermove", onMove, { signal, passive: false });
      target.addEventListener("pointerup", onUp, { signal });
      target.addEventListener("pointercancel", onUp, { signal });
      window.addEventListener("pointermove", onMove, { signal, passive: false });
      window.addEventListener("pointerup", onUp, { signal });
      window.addEventListener("pointercancel", onUp, { signal });
    } else {
      target.addEventListener("touchstart", (e) => {
        if (e.touches[0]) startDrag(e, e.touches[0].clientX, e.touches[0].clientY, target);
      }, { signal, passive: false });
      window.addEventListener("touchmove", onMove, { signal, passive: false });
      window.addEventListener("touchend", onUp, { signal });
      window.addEventListener("touchcancel", onUp, { signal });
      target.addEventListener("mousedown", (e) => startDrag(e, e.clientX, e.clientY, target), { signal });
      window.addEventListener("mousemove", onMove, { signal });
      window.addEventListener("mouseup", onUp, { signal });
    }

    handleEl.addEventListener("keydown", (e) => {
      if (e.key === "ArrowLeft" || e.key === "ArrowUp") {
        e.preventDefault();
        onChange(Math.max(0, (dfState.compareMode ? dfState.comparePct : dfState.splitPct) - 5));
      } else if (e.key === "ArrowRight" || e.key === "ArrowDown") {
        e.preventDefault();
        onChange(Math.min(100, (dfState.compareMode ? dfState.comparePct : dfState.splitPct) + 5));
      }
    }, { signal });
  }

  function clampSubjectPctForMinSigner(pct, stageWidth) {
    if (pct >= 100 || pct <= 0) return pct; // Allow explicit Subject Only (100) / Signer Only (0)
    if (!stageWidth || stageWidth <= 0) return pct;
    const minSignerPct = Math.min(70, (dfState.minSignerPx / stageWidth) * 100);
    const maxSubjectPct = 100 - minSignerPct;
    return Math.max(15, Math.min(maxSubjectPct, pct));
  }

  function applyDualSplitLayout() {
    const stage = document.getElementById("df-stage");
    const subjPane = document.getElementById("df-subject-pane");
    const signPane = document.getElementById("df-signer-pane");
    const divider = document.getElementById("df-divider");
    const knob = divider?.querySelector(".df-divider-knob");
    if (!stage || !subjPane || !signPane) return;

    const rect = stage.getBoundingClientRect();
    const isNarrow = rect.width > 0 && rect.width < 460;
    const useVertical = dfState.layoutMode === "vertical" || (dfState.layoutMode === "auto" && (isPortraitViewport(stage) || isNarrow));
    stage.classList.toggle("df-vertical", useVertical);
    if (knob && !knob.querySelector(".df-knob-logo")) knob.innerHTML = '<img class="df-knob-logo" src="./assets/brand/logo_inclusave_mark.png" alt="" />';

    let pct = dfState.splitPct;
    if (!useVertical && rect.width > 0 && pct > 0 && pct < 100) {
      pct = clampSubjectPctForMinSigner(pct, rect.width);
    }

    const firstPane = dfState.topPane === "signer" ? signPane : subjPane;
    const secondPane = dfState.topPane === "signer" ? subjPane : signPane;
    const firstPct = dfState.topPane === "signer" ? 100 - pct : pct;
    firstPane.style.order = "0";
    if (divider) divider.style.order = "1";
    secondPane.style.order = "2";

    const stackBtn = document.getElementById("df-stack-btn");
    const swapBtn = document.getElementById("df-swap-btn");
    if (stackBtn) {
      stackBtn.classList.toggle("active", useVertical);
      stackBtn.innerHTML = useVertical ? "&#8597; Stacked" : "&#8596; Side-by-Side";
    }
    if (swapBtn) {
      swapBtn.innerHTML = useVertical ? "&#8645; Swap Top/Bottom" : "&#8645; Swap Sides";
    }

    if (firstPct >= 99) {
      firstPane.style.display = "block";
      firstPane.style.flex = "1 1 100%";
      secondPane.style.flex = "0 0 0px";
      secondPane.style.display = "none";
      if (divider) divider.style.display = "none";
    } else if (firstPct <= 1) {
      firstPane.style.flex = "0 0 0px";
      firstPane.style.display = "none";
      secondPane.style.flex = "1 1 100%";
      secondPane.style.display = "block";
      if (divider) divider.style.display = "none";
    } else {
      firstPane.style.display = "block";
      secondPane.style.display = "block";
      firstPane.style.flex = `0 0 ${firstPct}%`;
      secondPane.style.flex = "1 1 0%";
      if (divider) divider.style.display = "flex";
    }

    document.querySelectorAll(".df-preset-chip[data-preset]").forEach((btn) => {
      const p = Number(btn.getAttribute("data-preset"));
      btn.classList.toggle("active", Math.abs(p - dfState.splitPct) <= 2);
    });
  }

  function applyCompareLayout() {
    const wrap = document.getElementById("df-compare-wrap");
    const upresLayer = document.getElementById("df-compare-upres");
    const line = document.getElementById("df-compare-line");
    const knob = line?.querySelector(".df-divider-knob");
    if (!wrap || !upresLayer || !line) return;

    const useVertical = isPortraitViewport(wrap);
    wrap.classList.toggle("df-compare-vertical", useVertical);
    if (knob && !knob.querySelector(".df-knob-logo")) knob.innerHTML = '<img class="df-knob-logo" src="./assets/brand/logo_inclusave_mark.png" alt="" />';

    const pct = dfState.comparePct;
    if (useVertical) {
      upresLayer.style.clipPath = `inset(${pct}% 0 0 0)`;
      line.style.top = `calc(${pct}% - 1.5px)`;
      line.style.left = "0";
    } else {
      upresLayer.style.clipPath = `inset(0 0 0 ${pct}%)`;
      line.style.left = `calc(${pct}% - 1.5px)`;
      line.style.top = "0";
    }
    line.setAttribute("aria-valuenow", String(pct));
  }

  function getCueForTime(story, t) {
    const cues = story?.sync_manifest?.cues || [];
    return cues.find((c) => t >= c.start_sec && t <= c.end_sec) || cues[0] || null;
  }

  function startSyncLoop() {
    if (dfState.syncTimer) clearInterval(dfState.syncTimer);
    dfState.syncTimer = setInterval(() => {
      const subj = document.getElementById("df-subject-vid");
      const sign = document.getElementById("df-signer-vid");
      if (!subj) return;

      const cur = !dfState.subjectPaused
        ? (subj.currentTime || 0)
        : (sign && !dfState.signerPaused ? Math.max(0, (sign.currentTime || 0) - dfState.syncOffsetMs / 1000) : (subj.currentTime || 0));
      const dur = Number.isFinite(subj.duration) && subj.duration > 0 ? subj.duration : 156;
      const scrub = document.getElementById("df-scrub");
      const timeTxt = document.getElementById("df-time-txt");
      const playBtn = document.getElementById("df-play-btn");
      if (scrub && dur > 0) scrub.value = Math.round((cur / dur) * 100);
      if (timeTxt) timeTxt.textContent = `${fmtSec(cur)} / ${fmtSec(dur)}`;
      if (playBtn) playBtn.innerHTML = (dfState.subjectPaused && dfState.signerPaused) ? "&#9654;" : "&#10074;&#10074;";

      // Enforce independent play/pause states + zero-lag sync when BOTH are playing
      if (dfState.subjectPaused && !subj.paused) subj.pause();
      if (!dfState.subjectPaused && subj.paused) subj.play().catch(() => {});

      if (sign) {
        if (sign.playbackRate !== dfState.playbackRate) sign.playbackRate = dfState.playbackRate;
        if (subj.playbackRate !== dfState.playbackRate) subj.playbackRate = dfState.playbackRate;
        if (dfState.signerPaused && !sign.paused) sign.pause();
        if (!dfState.signerPaused && sign.paused) sign.play().catch(() => {});

        if (!dfState.subjectPaused && !dfState.signerPaused && Number.isFinite(sign.duration) && sign.duration > 0) {
          const targetSign = Math.max(0, Math.min(sign.duration - 0.1, ((subj.currentTime || 0) + dfState.syncOffsetMs / 1000) % sign.duration));
          if (Math.abs((sign.currentTime || 0) - targetSign) > 0.12) {
            try { sign.currentTime = targetSign; } catch {}
          }
        }
      }

      // Update live synced literal below-video captions & transcript highlight
      const cue = getCueForTime(dfState.story, cur);
      const capBar = document.getElementById("df-cap-bar");
      const capText = document.getElementById("df-cap-text");
      const capGloss = document.getElementById("df-cap-gloss");
      if (capBar && capText) {
        capBar.style.display = dfState.captionsVisible ? "flex" : "none";
        if (cue) {
          const signTxt = cue.signer_caption || "";
          const subjTxt = cue.subject_caption || "";
          let line = signTxt || subjTxt || "";
          if (dfState.captionTrack === "subject") {
            line = subjTxt || signTxt || "";
          } else if (dfState.captionTrack === "both" && signTxt && subjTxt && signTxt !== subjTxt) {
            line = `Audio: ${subjTxt}  |  TSL: ${signTxt}`;
          }
          capText.textContent = line;
          if (capGloss) {
            const showG = Boolean(dfState.captionShowGloss && cue.signer_gloss);
            capGloss.style.display = showG ? "block" : "none";
            capGloss.textContent = showG ? `TSL GLOSS: ${cue.signer_gloss}` : "";
          }
        }
      }
      if (cue) {
        document.querySelectorAll(".df-tr-row[data-cue-id]").forEach((row) => {
          row.classList.toggle("active", row.getAttribute("data-cue-id") === cue.cue_id);
        });
      }
    }, 180);
  }

  function renderCommentsHtml() {
    const all = dfState.comments || [];
    const filtered = all.filter((c) => {
      if (c.parent_id) return true; // Keep replies attached to matching parents
      if (dfState.cmtFilter === "signed_video") return c.comment_type === "signed_video";
      if (dfState.cmtFilter === "timestamped") return c.timestamp_sec !== null && c.timestamp_sec !== undefined;
      return true;
    });
    const topLevel = filtered.filter((c) => !c.parent_id);
    const repliesByParent = {};
    filtered.filter((c) => c.parent_id).forEach((r) => {
      repliesByParent[r.parent_id] = repliesByParent[r.parent_id] || [];
      repliesByParent[r.parent_id].push(r);
    });

    const subj = document.getElementById("df-subject-vid");
    const curSec = subj ? Math.floor(subj.currentTime || 0) : 0;

    const renderCard = (c, isReply = false) => `
      <div class="df-cmt-card ${isReply ? "df-cmt-reply" : ""}">
        <div class="df-cmt-head">
          <span class="df-avatar">${esc(c.author_initials || "DW")}</span>
          <strong>${esc(c.author_name)}</strong>
          ${c.comment_type === "signed_video" ? '<span class="df-live-tsl-pill" style="padding:1px 6px;font-size:0.64rem">Signed Reply</span>' : ""}
          ${c.timestamp_sec !== null && c.timestamp_sec !== undefined ? `<button type="button" class="df-ts-jump" onclick="window.dfSeekTo(${Number(c.timestamp_sec)})">@ ${fmtSec(c.timestamp_sec)}</button>` : ""}
        </div>
        ${c.signed_video_url ? `
          <div class="df-signed-reply-box">
            <video src="${esc(urlOf(c.signed_video_url))}" controls playsinline muted loop aria-label="Signed video comment by ${esc(c.author_name)}"></video>
          </div>` : ""}
        ${c.body_text ? `<div style="font-size:0.79rem;color:#e2e8f0;line-height:1.38">${esc(c.body_text)}</div>` : ""}
        <div style="display:flex;gap:0.55rem;align-items:center;font-size:0.72rem;color:#94a3b8">
          <button type="button" class="df-ctrl-btn" onclick="window.dfReactComment('${esc(c.comment_id)}','like')">&#128077; ${Number(c.likes_count || 0)}</button>
          ${!isReply ? `<button type="button" class="df-ctrl-btn" onclick="window.dfStartReply('${esc(c.comment_id)}','${esc(c.author_name)}')">Reply</button>` : ""}
        </div>
      </div>
      ${(repliesByParent[c.comment_id] || []).map((r) => renderCard(r, true)).join("")}
    `;

    const terr = getActiveTerritory();
    const visibleEmojis = dfState.emojiDrawerOpen ? DF_EMOJIS : DF_EMOJIS.slice(0, 8);
    return `
      <div class="df-btn-row">
        <div class="df-btn-grp">
          <button type="button" class="df-preset-chip ${dfState.cmtFilter === "all" ? "active" : ""}" onclick="window.dfSetCmtFilter('all')">All (${all.length})</button>
          <button type="button" class="df-preset-chip ${dfState.cmtFilter === "signed_video" ? "active" : ""}" onclick="window.dfSetCmtFilter('signed_video')">${esc(terr.sign)} Video</button>
          <button type="button" class="df-preset-chip ${dfState.cmtFilter === "timestamped" ? "active" : ""}" onclick="window.dfSetCmtFilter('timestamped')">Timestamped</button>
        </div>
      </div>

      <div class="df-composer df-composer-obsidian">
        ${dfState.replyToId ? `<div style="display:flex;justify-content:space-between;font-size:0.72rem;color:#c4b5fd"><span>Replying to comment</span><button type="button" class="df-ctrl-btn" onclick="window.dfCancelReply()">Cancel</button></div>` : ""}
        <button type="button" class="df-video-cta-btn ${dfState.recOpen || dfState.recActive ? "active" : ""}" onclick="window.dfToggleRecorder()">
          <span class="df-video-cta-dot">${dfState.recActive ? "&#9632;" : "&#127909;"}</span>
          <span style="text-align:left;flex:1">
            <strong style="display:block;font-size:0.78rem;color:#fff">${dfState.recActive ? `Recording ${esc(terr.sign)} Video Reply...` : dfState.recDataUrl ? `${esc(terr.sign)} Video Reply Ready` : `Record ${esc(terr.sign)} Video Comment`}</strong>
            <span style="font-size:0.68rem;color:#a1a1aa">Sign directly with front camera &middot; Primary DHH reply (@ ${fmtSec(curSec)})</span>
          </span>
        </button>
        ${dfState.recOpen ? `
          <div class="df-rec-box">
            <video id="df-rec-preview" autoplay muted playsinline></video>
            <div class="df-btn-row">
              <button type="button" class="df-ctrl-btn ${dfState.recActive ? "active" : ""}" onclick="window.dfStartStopRec()">${dfState.recActive ? "Stop Recording" : "Start Camera & Record"}</button>
              <button type="button" class="df-ctrl-btn" onclick="window.dfAttachSampleSign()">Use Sample ${esc(terr.sign)} Clip</button>
              ${dfState.recDataUrl ? '<span style="font-size:0.72rem;color:#6ee7b7">&#10003; Signed clip ready</span>' : ""}
            </div>
          </div>` : ""}
        <div class="df-emoji-bar">
          ${visibleEmojis.map((em) => `<button type="button" class="df-emoji-btn" onclick="window.dfInsertEmoji('${em}')">${em}</button>`).join("")}
          <button type="button" class="df-emoji-more" onclick="window.dfToggleEmojiDrawer()">${dfState.emojiDrawerOpen ? "Less" : "+ More"}</button>
        </div>
        <div class="df-composer-row">
          <input id="df-cmt-input" class="df-composer-input" type="text" placeholder="${dfState.recDataUrl ? 'Optional caption or emoji for your video...' : 'Add caption, text, or emoji...'}" />
          <button type="button" class="df-ctrl-btn active" style="background:#10b981;color:#042f2e;border-color:#34d399" onclick="window.dfSubmitComment()">Post</button>
        </div>
      </div>

      <div class="df-cmt-list">
        ${topLevel.length ? topLevel.map((c) => renderCard(c, false)).join("") : '<div style="font-size:0.78rem;color:#94a3b8;padding:0.5rem">No matching comments yet.</div>'}
      </div>
    `;
  }

  function renderTabBodyHtml() {
    const s = dfState.story;
    if (!s) return "";
    if (dfState.activeTab === "comments") return renderCommentsHtml();
    if (dfState.activeTab === "transcript") {
      const cues = s.sync_manifest?.cues || [];
      if (!cues.length) {
        return `<p style="font-size:0.8rem;color:#94a3b8">No synced transcript segments available for this broadcast yet.</p>`;
      }
      return `
        <div style="display:flex;flex-direction:column;gap:0.42rem">
          ${cues.map((c) => `
            <button type="button" class="df-tr-row" data-cue-id="${esc(c.cue_id)}" onclick="window.dfSeekTo(${Number(c.start_sec || 0)})">
              <span class="df-ts-jump">${fmtSec(c.start_sec)}</span>
              <span>
                <strong style="display:block;font-size:0.77rem">${esc(c.signer_caption || c.subject_caption)}</strong>
                ${c.signer_gloss ? `<span style="font-size:0.7rem;color:#c4b5fd">TSL GLOSS: ${esc(c.signer_gloss)}</span>` : ""}
              </span>
            </button>
          `).join("")}
        </div>`;
    }
    if (dfState.activeTab === "details") {
      return `
        <div class="df-composer">
          <strong style="font-size:0.84rem">Synchronization &amp; Readability Settings</strong>
          <div class="df-btn-row">
            <span style="font-size:0.76rem;color:#cbd5e1">Interpreter Sync Offset: <strong>${dfState.syncOffsetMs} ms</strong></span>
            <div class="df-btn-grp">
              <button type="button" class="df-ctrl-btn" onclick="window.dfAdjustOffset(-250)">-250ms</button>
              <button type="button" class="df-ctrl-btn" onclick="window.dfAdjustOffset(0, true)">0ms</button>
              <button type="button" class="df-ctrl-btn" onclick="window.dfAdjustOffset(250)">+250ms</button>
            </div>
          </div>
          <div class="df-btn-row">
            <span style="font-size:0.76rem;color:#cbd5e1">Min Signer Width: <strong>${dfState.minSignerPx}px</strong></span>
            <div class="df-btn-grp">
              <button type="button" class="df-ctrl-btn ${dfState.minSignerPx === 110 ? "active" : ""}" onclick="window.dfSetMinSigner(110)">110px</button>
              <button type="button" class="df-ctrl-btn ${dfState.minSignerPx === 140 ? "active" : ""}" onclick="window.dfSetMinSigner(140)">140px</button>
              <button type="button" class="df-ctrl-btn ${dfState.minSignerPx === 180 ? "active" : ""}" onclick="window.dfSetMinSigner(180)">180px</button>
            </div>
          </div>
          <div class="df-btn-row">
            <span style="font-size:0.76rem;color:#cbd5e1">Arrangement:</span>
            <div class="df-btn-grp">
              <button type="button" class="df-ctrl-btn ${dfState.layoutMode === "auto" ? "active" : ""}" onclick="window.dfSetLayout('auto')">Auto</button>
              <button type="button" class="df-ctrl-btn ${dfState.layoutMode === "horizontal" ? "active" : ""}" onclick="window.dfSetLayout('horizontal')">Side-by-Side</button>
              <button type="button" class="df-ctrl-btn ${dfState.layoutMode === "vertical" ? "active" : ""}" onclick="window.dfSetLayout('vertical')">Vertical Stack</button>
            </div>
          </div>
          <div class="df-btn-row">
            <span style="font-size:0.76rem;color:#cbd5e1">Below-Video Captions:</span>
            <div class="df-btn-grp">
              <button type="button" class="df-ctrl-btn ${dfState.captionsVisible ? "active" : ""}" onclick="window.dfToggleCaptions()">${dfState.captionsVisible ? "Visible" : "Hidden"}</button>
              <button type="button" class="df-ctrl-btn ${dfState.captionSize === "sm" ? "active" : ""}" onclick="window.dfSetCaptionPref('captionSize','sm')">S</button>
              <button type="button" class="df-ctrl-btn ${dfState.captionSize === "md" ? "active" : ""}" onclick="window.dfSetCaptionPref('captionSize','md')">M</button>
              <button type="button" class="df-ctrl-btn ${dfState.captionSize === "lg" ? "active" : ""}" onclick="window.dfSetCaptionPref('captionSize','lg')">L</button>
            </div>
          </div>
          <div class="df-btn-row">
            <span style="font-size:0.76rem;color:#cbd5e1">Caption Track &amp; Style:</span>
            <div class="df-btn-grp">
              <button type="button" class="df-ctrl-btn ${dfState.captionTrack === "signer" ? "active" : ""}" onclick="window.dfSetCaptionPref('captionTrack','signer')">TSL</button>
              <button type="button" class="df-ctrl-btn ${dfState.captionTrack === "subject" ? "active" : ""}" onclick="window.dfSetCaptionPref('captionTrack','subject')">Audio</button>
              <button type="button" class="df-ctrl-btn ${dfState.captionTrack === "both" ? "active" : ""}" onclick="window.dfSetCaptionPref('captionTrack','both')">Both</button>
              <button type="button" class="df-ctrl-btn ${dfState.captionTheme === "amber" ? "active" : ""}" onclick="window.dfSetCaptionPref('captionTheme','${dfState.captionTheme === "amber" ? "classic" : "amber"}')">Amber</button>
              <button type="button" class="df-ctrl-btn ${dfState.captionShowGloss ? "active" : ""}" onclick="window.dfSetCaptionPref('captionShowGloss',${dfState.captionShowGloss ? "false" : "true"})">Gloss</button>
            </div>
          </div>
          <p style="margin:0.25rem 0 0;font-size:0.78rem;line-height:1.45;color:#cbd5e1;white-space:pre-line">${esc(s.body_markdown || s.summary)}</p>
        </div>`;
    }
    const related = [...(window.emu?.data?.lead_stories || []), ...(window.emu?.data?.top_stories || [])]
      .filter((x) => x.story_id !== s.story_id)
      .slice(0, 4);
    return `
      <div style="display:flex;flex-direction:column;gap:0.45rem">
        ${related.map((r) => `
          <button type="button" class="df-tr-row" onclick="window.openStory('${esc(r.story_id)}')">
            <img src="${esc(urlOf(r.image_url))}" alt="" style="width:64px;height:44px;border-radius:7px;object-fit:cover;flex-shrink:0" />
            <span>
              <strong style="display:block;font-size:0.78rem">${esc(r.headline)}</strong>
              <span style="font-size:0.7rem;color:#94a3b8">${esc(r.category || "News")}</span>
            </span>
          </button>
        `).join("")}
      </div>`;
  }

  function renderPlayerHtml(s) {
    const subjSrc = urlOf(s.video_clip_url || "");
    const signSrc = urlOf(s.stream_url || "/assets/pip_tsl_indo_trini.jpg");
    const hasSubjVid = Boolean(subjSrc);
    const hasSignVid = /\.mp4(\?|$)|\/v1\/media\/stream\//i.test(signSrc);
    const ccOn = dfState.captionsVisible;
    const firstCue = getCueForTime(s, 0);
    const initCap = firstCue ? (dfState.captionTrack === "subject" ? (firstCue.subject_caption || firstCue.signer_caption || "") : (firstCue.signer_caption || firstCue.subject_caption || "")) : "";

    const portrait = isPortraitViewport(document.getElementById("df-player-card"));
    const stacked = dfState.layoutMode === "vertical" || (dfState.layoutMode === "auto" && portrait);
    const subjPaneHtml = `
        <div class="df-pane df-subject-pane" id="df-subject-pane" draggable="true">
          ${hasSubjVid
            ? `<video id="df-subject-vid" src="${esc(subjSrc)}" autoplay loop ${dfState.subjectMuted ? "muted" : ""} playsinline controlsList="nodownload" onclick="window.dfToggleSubjectPlay()"></video>`
            : `<img src="${esc(urlOf(s.image_url))}" alt="${esc(s.image_alt_text)}" onclick="window.dfToggleSubjectPlay()" />`}
          <button type="button" class="df-pane-badge" data-pane-badge="subject" title="Tap or drag to swap position">Subject Feed &#8645;</button>
          <span class="df-pane-paused-pill" id="df-subj-paused" style="display:${dfState.subjectPaused ? "inline-block" : "none"}">PAUSED &middot; TAP TO RESYNC</span>
          <div class="df-pane-ctrls" onclick="event.stopPropagation()">
            <button type="button" class="df-pane-ctrl-btn ${!dfState.subjectPaused ? "active" : ""}" id="df-subj-play-btn" onclick="window.dfToggleSubjectPlay()" title="Play/Pause Subject">${dfState.subjectPaused ? "&#9654;" : "&#10074;&#10074;"}</button>
            <button type="button" class="df-pane-ctrl-btn" onclick="window.dfSeekBy(-5)">-5s</button>
            <button type="button" class="df-pane-ctrl-btn" onclick="window.dfSeekBy(5)">+5s</button>
            <button type="button" class="df-pane-ctrl-btn ${dfState.subjectMuted ? "" : "active"}" id="df-subj-mute-btn" onclick="window.dfToggleSubjectMute()" title="Mute/Unmute Subject">${dfState.subjectMuted ? "&#128263;" : "&#128266;"}</button>
          </div>
        </div>`;
    const signPaneHtml = `
        <div class="df-pane df-signer-pane" id="df-signer-pane" draggable="true">
          ${hasSignVid
            ? `<video id="df-signer-vid" src="${esc(signSrc)}" autoplay loop muted playsinline controlsList="nodownload" onclick="window.dfToggleSignerPlay()"></video>`
            : `<img src="${esc(signSrc)}" alt="TSL Interpreter" onclick="window.dfToggleSignerPlay()" />`}
          <button type="button" class="df-pane-badge signer" data-pane-badge="signer" title="Tap or drag to swap position">TSL Interpreter &#8645;</button>
          <span class="df-pane-paused-pill" id="df-sign-paused" style="display:${dfState.signerPaused ? "inline-block" : "none"}">PAUSED &middot; TAP TO RESYNC</span>
          <div class="df-pane-ctrls" onclick="event.stopPropagation()">
            <button type="button" class="df-pane-ctrl-btn ${!dfState.signerPaused ? "active" : ""}" id="df-sign-play-btn" onclick="window.dfToggleSignerPlay()" title="Play/Pause Interpreter">${dfState.signerPaused ? "&#9654;" : "&#10074;&#10074;"}</button>
            <button type="button" class="df-pane-ctrl-btn df-speed-btn" onclick="window.dfCycleSpeed()" title="Playback speed">${dfState.playbackRate}x</button>
            <button type="button" class="df-pane-ctrl-btn" onclick="window.dfResyncNow()" title="Snap Interpreter in sync">&#10227; Sync</button>
          </div>
        </div>`;
    const dividerHtml = `
        <div class="df-divider" id="df-divider" tabindex="0" role="slider" aria-label="Split-screen ratio slider" aria-valuemin="0" aria-valuemax="100" aria-valuenow="${dfState.splitPct}">
          <span class="df-divider-knob"><img class="df-knob-logo" src="./assets/brand/logo_inclusave_mark.png" alt="" /></span>
        </div>`;

    const terr = getActiveTerritory();
    const isAnyPlaying = !dfState.subjectPaused || !dfState.signerPaused;
    const stageInner = `
      <div class="df-stage ${dfState.clarityEnhanced ? "df-clarity-on" : ""} ${dfState.lockAspect ? "" : "df-aspect-fill"} ${isAnyPlaying ? "df-playing" : ""}" id="df-stage">
        ${dfState.topPane === "signer" ? signPaneHtml + dividerHtml + subjPaneHtml : subjPaneHtml + dividerHtml + signPaneHtml}
        <div class="df-drag-hint">${portrait ? "&#8597; Drag divider &middot; Tap badge to swap" : "&larr; Drag divider &middot; Tap badge to swap &rarr;"}</div>
      </div>
    `;

    const ytMenuHtml = !dfState.ytMenuOpen ? "" : `
      <div class="df-yt-menu" id="df-yt-menu" onclick="event.stopPropagation()">
        ${dfState.ytSubMenu === "root" ? `
          <button type="button" class="df-yt-row" onclick="window.dfYtSub('speed')"><span>Playback speed</span><em>${dfState.playbackRate}x &rsaquo;</em></button>
          <button type="button" class="df-yt-row" onclick="window.dfYtSub('layout')"><span>Split layout</span><em>${stacked ? "Stacked" : "Side-by-Side"} &rsaquo;</em></button>
          <button type="button" class="df-yt-row" onclick="window.dfYtSub('captions')"><span>Captions (CC)</span><em>${ccOn ? `${dfState.captionTrack.toUpperCase()} &middot; ${dfState.captionSize.toUpperCase()}` : "Off"} &rsaquo;</em></button>
          <button type="button" class="df-yt-row" onclick="window.dfYtSub('sync')"><span>Sign sync offset</span><em>${dfState.syncOffsetMs}ms &rsaquo;</em></button>
          <button type="button" class="df-yt-row" onclick="window.dfYtSub('territory')"><span>Territory &amp; XML</span><em>${terr.flag} ${terr.sign} &rsaquo;</em></button>
          <button type="button" class="df-yt-row" onclick="window.dfToggleAspectLock()"><span>Aspect lock (HD)</span><em>${dfState.lockAspect ? "Locked (No Stretch)" : "Fill / Stretch"}</em></button>
          <button type="button" class="df-yt-row" onclick="window.dfToggleClarity()"><span>Clarity (Upres)</span><em>${dfState.clarityEnhanced ? "HD+ On" : "Standard"}</em></button>
          <button type="button" class="df-yt-row" onclick="window.dfToggleCinema()"><span>Cinema mode</span><em>${dfState.cinemaMode ? "On" : "Off"}</em></button>
        ` : dfState.ytSubMenu === "speed" ? `
          <button type="button" class="df-yt-head" onclick="window.dfYtSub('root')">&lsaquo; Playback speed</button>
          ${[0.75, 1, 1.25, 1.5].map((sp) => `<button type="button" class="df-yt-row" onclick="window.dfSetSpeed(${sp})"><span>${sp}x</span><em>${dfState.playbackRate === sp ? "&#10003;" : ""}</em></button>`).join("")}
        ` : dfState.ytSubMenu === "layout" ? `
          <button type="button" class="df-yt-head" onclick="window.dfYtSub('root')">&lsaquo; Split layout</button>
          <button type="button" class="df-yt-row" onclick="window.dfSetLayout('auto');window.dfYtSub('root')"><span>Auto</span><em>${dfState.layoutMode === "auto" ? "&#10003;" : ""}</em></button>
          <button type="button" class="df-yt-row" onclick="window.dfSetLayout('vertical');window.dfYtSub('root')"><span>Top / Bottom</span><em>${dfState.layoutMode === "vertical" ? "&#10003;" : ""}</em></button>
          <button type="button" class="df-yt-row" onclick="window.dfSetLayout('horizontal');window.dfYtSub('root')"><span>Side-by-Side</span><em>${dfState.layoutMode === "horizontal" ? "&#10003;" : ""}</em></button>
          <button type="button" class="df-yt-row" onclick="window.dfSwapPanes()"><span>Swap panes (&#8645;)</span><em>${dfState.topPane === "signer" ? "Signer 1st" : "Subj 1st"}</em></button>
          <button type="button" class="df-yt-row" onclick="window.dfSetSplit(50)"><span>50 / 50</span><em>${Math.abs(dfState.splitPct - 50) <= 2 ? "&#10003;" : ""}</em></button>
          <button type="button" class="df-yt-row" onclick="window.dfSetSplit(70)"><span>70 / 30</span><em>${Math.abs(dfState.splitPct - 70) <= 2 ? "&#10003;" : ""}</em></button>
          <button type="button" class="df-yt-row" onclick="window.dfSetSplit(100)"><span>Subject only</span><em>${dfState.splitPct >= 99 ? "&#10003;" : ""}</em></button>
          <button type="button" class="df-yt-row" onclick="window.dfSetSplit(0)"><span>Signer only</span><em>${dfState.splitPct <= 1 ? "&#10003;" : ""}</em></button>
        ` : dfState.ytSubMenu === "captions" ? `
          <button type="button" class="df-yt-head" onclick="window.dfYtSub('root')">&lsaquo; Captions (CC)</button>
          <button type="button" class="df-yt-row" onclick="window.dfToggleCaptions()"><span>Show captions</span><em>${ccOn ? "On" : "Off"}</em></button>
          <button type="button" class="df-yt-row" onclick="window.dfSetCaptionPref('captionSize','${dfState.captionSize === "sm" ? "md" : dfState.captionSize === "md" ? "lg" : "sm"}')"><span>Text size</span><em>${dfState.captionSize.toUpperCase()}</em></button>
          <button type="button" class="df-yt-row" onclick="window.dfSetCaptionPref('captionTrack','${dfState.captionTrack === "signer" ? "subject" : dfState.captionTrack === "subject" ? "both" : "signer"}')"><span>Track</span><em>${dfState.captionTrack.toUpperCase()}</em></button>
          <button type="button" class="df-yt-row" onclick="window.dfSetCaptionPref('captionTheme','toggle')"><span>High-contrast amber</span><em>${dfState.captionTheme === "amber" ? "On" : "Off"}</em></button>
          <button type="button" class="df-yt-row" onclick="window.dfSetCaptionPref('captionShowGloss','toggle')"><span>Show sign gloss</span><em>${dfState.captionShowGloss ? "On" : "Off"}</em></button>
        ` : dfState.ytSubMenu === "sync" ? `
          <button type="button" class="df-yt-head" onclick="window.dfYtSub('root')">&lsaquo; Sign sync offset</button>
          <button type="button" class="df-yt-row" onclick="window.dfAdjustOffset(-250)"><span>-250 ms</span><em></em></button>
          <button type="button" class="df-yt-row" onclick="window.dfAdjustOffset(0, true)"><span>Reset (0 ms)</span><em>${dfState.syncOffsetMs === 0 ? "&#10003;" : ""}</em></button>
          <button type="button" class="df-yt-row" onclick="window.dfAdjustOffset(250)"><span>+250 ms</span><em></em></button>
          <div class="df-yt-row"><span>Current</span><em>${dfState.syncOffsetMs} ms</em></div>
        ` : `
          <button type="button" class="df-yt-head" onclick="window.dfYtSub('root')">&lsaquo; Territory &amp; XML Pack</button>
          ${DF_TERRITORIES.slice(0, 10).map((t) => `<button type="button" class="df-yt-row" onclick="window.dfSetTerritory('${t.code}')"><span>${t.flag} ${esc(t.name)}</span><em>${t.sign}${t.code === terr.code ? " &#10003;" : ""}</em></button>`).join("")}
        `}
      </div>
    `;

    return `
      <div class="df-player-card df-player-obsidian ${dfState.cinemaMode ? "df-cinema" : ""}" id="df-player-card">
        ${stageInner}
        ${ytMenuHtml}
        <div class="df-cap-bar size-${dfState.captionSize} theme-${dfState.captionTheme}" id="df-cap-bar" style="display:${ccOn ? "flex" : "none"}" role="region" aria-label="Live Captions" aria-live="polite">
          <div class="df-cap-content">
            <div class="df-cap-text" id="df-cap-text">${esc(initCap)}</div>
            <div class="df-cap-gloss" id="df-cap-gloss" style="display:${dfState.captionShowGloss && firstCue?.signer_gloss ? "block" : "none"}">${dfState.captionShowGloss && firstCue?.signer_gloss ? `GLOSS: ${esc(firstCue.signer_gloss)}` : ""}</div>
          </div>
          <div class="df-cap-actions">
            <button type="button" class="df-cap-mini-btn" onclick="window.dfToggleCaptions(false)" title="Hide captions" aria-label="Hide captions">&times;</button>
          </div>
        </div>
        <div class="df-controls-bar df-controls-obsidian">
          <div class="df-scrub-row">
            <input type="range" id="df-scrub" class="df-yt-scrub" min="0" max="100" value="0" aria-label="Seek synchronized feeds" oninput="window.dfScrubPct(this.value)" />
            <span class="df-time-txt" id="df-time-txt">0:00 / 0:00</span>
          </div>
          <div class="df-btn-row">
            <div class="df-btn-grp">
              <button type="button" class="df-yt-icon" id="df-play-btn" onclick="window.dfTogglePlay()" aria-label="Play or Pause">&#10074;&#10074;</button>
              <button type="button" class="df-yt-icon" onclick="window.dfSeekBy(-10)">-10s</button>
              <button type="button" class="df-yt-icon" onclick="window.dfSeekBy(10)">+10s</button>
              <button type="button" class="df-yt-icon" id="df-stack-btn" onclick="window.dfToggleStackMode()" title="Stack or Side-by-Side">${stacked ? "&#8597;" : "&#8596;"}</button>
              <button type="button" class="df-yt-icon" id="df-swap-btn" onclick="window.dfSwapPanes()" title="Swap panes">&#8645;</button>
            </div>
            <div class="df-btn-grp">
              <button type="button" class="df-yt-icon ${ccOn ? "active" : ""}" id="df-cc-btn" onclick="window.dfToggleCaptions()" title="Toggle Captions">CC</button>
              <button type="button" class="df-yt-icon ${dfState.cinemaMode ? "active" : ""}" onclick="window.dfToggleCinema()" title="Cinema Mode">${dfState.cinemaMode ? "&#8690;" : "&#9974;"}</button>
              <button type="button" class="df-yt-icon ${dfState.ytMenuOpen ? "active" : ""}" id="df-yt-gear-btn" onclick="window.dfToggleYtMenu()" title="Player settings">&#9881;</button>
            </div>
          </div>
        </div>
      </div>
      ${dfState.cinemaMode && dfState.cinemaDrawerOpen ? `
        <aside class="df-cinema-drawer" aria-label="Cinema Comments Drawer">
          <div class="df-top-actions">
            <strong>Comments (${dfState.comments.length})</strong>
            <button type="button" class="df-pill-btn" onclick="window.dfToggleCinemaDrawer()">Close &times;</button>
          </div>
          ${renderCommentsHtml()}
        </aside>` : ""}
    `;
  }

  function wirePaneSwapDrag() {
    const subj = document.getElementById("df-subject-pane");
    const sign = document.getElementById("df-signer-pane");
    if (!subj || !sign) return;
    let dragSrc = null;
    [subj, sign].forEach((pane) => {
      pane.addEventListener("dragstart", () => { dragSrc = pane.id; });
      pane.addEventListener("dragover", (e) => { e.preventDefault(); });
      pane.addEventListener("drop", (e) => {
        e.preventDefault();
        if (dragSrc && dragSrc !== pane.id) window.dfSwapPanes();
        dragSrc = null;
      });
    });

    // Touch & pointer drag-to-swap (or tap-to-swap) on pane badges
    document.querySelectorAll(".df-pane-badge[data-pane-badge]").forEach((badge) => {
      let startX = 0, startY = 0, moved = false;
      badge.addEventListener("pointerdown", (e) => {
        e.stopPropagation();
        startX = e.clientX;
        startY = e.clientY;
        moved = false;
      });
      badge.addEventListener("pointerup", (e) => {
        e.stopPropagation();
        const dist = Math.hypot(e.clientX - startX, e.clientY - startY);
        if (dist > 36 || !moved) window.dfSwapPanes();
      });
    });
  }

  function syncUiInPlace() {
    const subjPausedPill = document.getElementById("df-subj-paused");
    const signPausedPill = document.getElementById("df-sign-paused");
    const subjPlayBtn = document.getElementById("df-subj-play-btn");
    const signPlayBtn = document.getElementById("df-sign-play-btn");
    const subjMuteBtn = document.getElementById("df-subj-mute-btn");
    const masterPlayBtn = document.getElementById("df-play-btn");
    if (subjPausedPill) subjPausedPill.style.display = dfState.subjectPaused ? "inline-block" : "none";
    if (signPausedPill) signPausedPill.style.display = dfState.signerPaused ? "inline-block" : "none";
    if (subjPlayBtn) {
      subjPlayBtn.innerHTML = dfState.subjectPaused ? "&#9654;" : "&#10074;&#10074;";
      subjPlayBtn.classList.toggle("active", !dfState.subjectPaused);
    }
    if (signPlayBtn) {
      signPlayBtn.innerHTML = dfState.signerPaused ? "&#9654;" : "&#10074;&#10074;";
      signPlayBtn.classList.toggle("active", !dfState.signerPaused);
    }
    if (subjMuteBtn) {
      subjMuteBtn.innerHTML = dfState.subjectMuted ? "&#128263;" : "&#128266;";
      subjMuteBtn.classList.toggle("active", !dfState.subjectMuted);
    }
    if (masterPlayBtn) {
      masterPlayBtn.innerHTML = (dfState.subjectPaused && dfState.signerPaused) ? "&#9654;" : "&#10074;&#10074;";
    }
    document.querySelectorAll(".df-speed-btn").forEach((b) => { b.textContent = `${dfState.playbackRate}x`; });

    const capBar = document.getElementById("df-cap-bar");
    const capOpts = document.getElementById("df-cap-options-bar");
    const ccBtn = document.getElementById("df-cc-btn");
    const ccMenuBtn = document.getElementById("df-cc-menu-btn");
    if (capBar) {
      capBar.style.display = dfState.captionsVisible ? "flex" : "none";
      capBar.className = `df-cap-bar size-${dfState.captionSize} theme-${dfState.captionTheme}`;
    }
    if (capOpts) capOpts.style.display = dfState.captionMenuOpen ? "flex" : "none";
    if (ccBtn) ccBtn.classList.toggle("active", dfState.captionsVisible);
    if (ccMenuBtn) ccMenuBtn.classList.toggle("active", dfState.captionMenuOpen);
    document.querySelectorAll("[data-cap-size]").forEach((b) => b.classList.toggle("active", b.getAttribute("data-cap-size") === dfState.captionSize));
    document.querySelectorAll("[data-cap-track]").forEach((b) => b.classList.toggle("active", b.getAttribute("data-cap-track") === dfState.captionTrack));
    const amberBtn = document.getElementById("df-cap-amber-btn");
    const glossBtn = document.getElementById("df-cap-gloss-btn");
    if (amberBtn) amberBtn.classList.toggle("active", dfState.captionTheme === "amber");
    if (glossBtn) glossBtn.classList.toggle("active", dfState.captionShowGloss);
  }

  function refreshTabBodyInPlace() {
    const body = document.getElementById("df-tab-body");
    if (body) body.innerHTML = renderTabBodyHtml();
    document.querySelectorAll(".df-tab-btn").forEach((b) => {
      const txt = b.textContent.toLowerCase();
      const match = (dfState.activeTab === "comments" && txt.startsWith("comments"))
        || (dfState.activeTab === "details" && txt.startsWith("details"))
        || (dfState.activeTab === "transcript" && txt.startsWith("transcript"))
        || (dfState.activeTab === "related" && txt.startsWith("related"));
      b.classList.toggle("active", match);
    });
  }

  window.dfRefreshOrientationInPlace = () => {
    if (!dfState.story || !document.getElementById("df-player-card")) return;
    if (dfState.compareMode) {
      applyCompareLayout();
    } else {
      applyDualSplitLayout();
    }
    syncUiInPlace();
  };

  function wireSliders() {
    if (dfState.compareMode) {
      applyCompareLayout();
      attachSharedSliderDrag(document.getElementById("df-compare-line"), document.getElementById("df-compare-wrap"), {
        dragAnywhere: true,
        onChange: (pct) => { dfState.comparePct = pct; applyCompareLayout(); },
      });
    } else {
      applyDualSplitLayout();
      const stage = document.getElementById("df-stage");
      attachSharedSliderDrag(document.getElementById("df-divider"), stage, {
        onChange: (pct) => { dfState.splitPct = pct; applyDualSplitLayout(); },
      });
      wirePaneSwapDrag();
    }
    syncUiInPlace();
    startSyncLoop();
  }

  let _resizeTimer = null;
  function handleOrientationResize() {
    if (!dfState.story || !document.getElementById("df-player-card")) return;
    if (_resizeTimer) clearTimeout(_resizeTimer);
    _resizeTimer = setTimeout(() => {
      window.dfRefreshOrientationInPlace();
    }, 100);
  }
  window.addEventListener("resize", handleOrientationResize);
  window.addEventListener("orientationchange", handleOrientationResize);

  function paintDualFeedView() {
    const vp = document.getElementById("app-viewport");
    const s = dfState.story;
    if (!vp || !s) return;
    const isSaved = (window.emu?.data?.saved_ids || []).includes(s.story_id);
    const mast = typeof window.renderMasthead === "function" ? window.renderMasthead() : "";

    vp.innerHTML = `
      ${mast}
      <div class="df-story-shell">
        <div class="df-top-actions">
          <button type="button" class="df-pill-btn" onclick="window.dfExitToHome()" aria-label="Back" title="Back" style="font-size:1rem;padding:0.32rem 0.72rem;">&larr;</button>
          <img src="./assets/brand/logo_inclusave_mark.png" alt="Inclusave" style="height:26px;width:26px;object-fit:contain;" />
        </div>

        ${renderPlayerHtml(s)}

        <div class="df-story-meta">
          <span class="df-live-tsl-pill">${s.is_breaking || s.is_live_stream ? "&#9679; LIVE &bull; TSL" : "TSL DUAL-FEED"}</span>
          <h2 class="df-headline">${esc(s.headline)}</h2>
          <p class="df-summary">${esc(s.summary)}</p>
          <div class="df-engage-row">
            <span class="df-pill-btn">&#128077; ${Number(s.likes_count ?? 128)}</span>
            <span class="df-pill-btn">&#128078; ${Number(s.dislikes_count ?? 6)}</span>
            <button type="button" class="df-pill-btn" onclick="window.dfSetTab('comments')">&#128172; ${dfState.comments.length} Comments</button>
          </div>
        </div>

        <div class="df-tabs-bar" role="tablist">
          <button type="button" class="df-tab-btn ${dfState.activeTab === "comments" ? "active" : ""}" onclick="window.dfSetTab('comments')">Comments (${dfState.comments.length})</button>
          <button type="button" class="df-tab-btn ${dfState.activeTab === "details" ? "active" : ""}" onclick="window.dfSetTab('details')">Details</button>
          <button type="button" class="df-tab-btn ${dfState.activeTab === "transcript" ? "active" : ""}" onclick="window.dfSetTab('transcript')">Transcript</button>
          <button type="button" class="df-tab-btn ${dfState.activeTab === "related" ? "active" : ""}" onclick="window.dfSetTab('related')">Related</button>
        </div>

        <div id="df-tab-body">${renderTabBodyHtml()}</div>
      </div>
    `;
    wireSliders();
  }

  const SEED_FALLBACK_COMMENTS = [
    { comment_id: "cmt-seed-1", story_id: "3f9a1102-1122-4455-8899-abcdef010000", parent_id: null, author_name: "Karen D.", author_initials: "KD", comment_type: "text", body_text: "Great to see more inclusive updates across Trinidad and Tobago! Having the interpreter side-by-side makes every detail clear.", signed_video_url: "", timestamp_sec: 14, likes_count: 24, dislikes_count: 0 },
    { comment_id: "cmt-seed-2", story_id: "3f9a1102-1122-4455-8899-abcdef010000", parent_id: null, author_name: "Marcus J.", author_initials: "MJ", comment_type: "signed_video", body_text: "Signed TTSL reply: Will there be more live-interpreted broadcasts for regional briefings too?", signed_video_url: "/v1/media/stream/signer_demonstrating_flood_safet_dd26218e.mp4", timestamp_sec: 42, likes_count: 12, dislikes_count: 0 },
    { comment_id: "cmt-seed-3", story_id: "3f9a1102-1122-4455-8899-abcdef010000", parent_id: "cmt-seed-2", author_name: "Shanna B.", author_initials: "SB", comment_type: "text", body_text: "The interpreter was clear and easy to follow. Well done!", signed_video_url: "", timestamp_sec: null, likes_count: 18, dislikes_count: 0 },
  ];

  function localCmtKey(sid) { return `inclusave.df.comments.${sid}`; }
  function loadLocalComments(sid) {
    try {
      const raw = localStorage.getItem(localCmtKey(sid));
      if (raw) return JSON.parse(raw);
    } catch {}
    return SEED_FALLBACK_COMMENTS.filter((c) => c.story_id === sid);
  }
  function saveLocalComments(sid, items) {
    try { localStorage.setItem(localCmtKey(sid), JSON.stringify(items)); } catch {}
  }

  async function refreshComments(sid) {
    try {
      const r = await fetch(urlOf(`/v1/wrapper/stories/${sid}/comments`));
      if (r.ok) {
        const j = await r.json();
        dfState.comments = j.comments || [];
        return;
      }
    } catch {}
    dfState.comments = loadLocalComments(sid);
  }

  function loadCaptionPrefs() {
    try {
      const raw = localStorage.getItem("inclusave.df.captionPrefs");
      if (raw) {
        const p = JSON.parse(raw);
        if (typeof p.captionsVisible === "boolean") dfState.captionsVisible = p.captionsVisible;
        if (["sm", "md", "lg"].includes(p.captionSize)) dfState.captionSize = p.captionSize;
        if (["classic", "amber"].includes(p.captionTheme)) dfState.captionTheme = p.captionTheme;
        if (["signer", "subject", "both"].includes(p.captionTrack)) dfState.captionTrack = p.captionTrack;
        if (typeof p.captionShowGloss === "boolean") dfState.captionShowGloss = p.captionShowGloss;
        return;
      }
    } catch {}
    if (window.emu?.data?.preferences?.captions_enabled === false) {
      dfState.captionsVisible = false;
    }
  }

  function saveCaptionPrefs() {
    try {
      localStorage.setItem("inclusave.df.captionPrefs", JSON.stringify({
        captionsVisible: dfState.captionsVisible,
        captionSize: dfState.captionSize,
        captionTheme: dfState.captionTheme,
        captionTrack: dfState.captionTrack,
        captionShowGloss: dfState.captionShowGloss,
      }));
    } catch {}
  }

  window.renderDualFeedStoryView = async (story) => {
    dfState.story = story;
    dfState.syncOffsetMs = Number(story.sync_offset_ms || 0);
    dfState.cinemaMode = false;
    dfState.cinemaDrawerOpen = false;
    loadCaptionPrefs();
    await refreshComments(story.story_id);
    paintDualFeedView();
  };

  window.dfToggleCaptions = (forceVal) => {
    const next = typeof forceVal === "boolean" ? forceVal : !dfState.captionsVisible;
    dfState.captionsVisible = next;
    if (!next) dfState.captionMenuOpen = false;
    saveCaptionPrefs();
    if (window.emu?.data?.preferences) {
      window.emu.data.preferences.captions_enabled = next;
      fetch(urlOf("/v1/wrapper/preferences"), {
        method: "PUT",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(window.emu.data.preferences),
      }).catch(() => {});
    }
    syncUiInPlace();
    if (dfState.activeTab === "details") refreshTabBodyInPlace();
  };

  window.dfToggleYtMenu = () => {
    dfState.ytMenuOpen = !dfState.ytMenuOpen;
    if (dfState.ytMenuOpen) dfState.ytSubMenu = "root";
    paintDualFeedView();
  };
  window.dfYtSub = (sub) => {
    dfState.ytSubMenu = sub || "root";
    dfState.ytMenuOpen = true;
    paintDualFeedView();
  };
  window.dfSetSpeed = (sp) => {
    dfState.playbackRate = Number(sp) || 1.0;
    dfState.ytSubMenu = "root";
    paintDualFeedView();
  };
  window.dfToggleAspectLock = () => {
    dfState.lockAspect = !dfState.lockAspect;
    try { localStorage.setItem("inclusave.df.lockAspect", dfState.lockAspect ? "1" : "0"); } catch {}
    const stg = document.getElementById("df-stage");
    if (stg) stg.classList.toggle("df-aspect-fill", !dfState.lockAspect);
    rerenderPlayerPreserveTime();
  };
  window.dfToggleClarity = () => {
    dfState.clarityEnhanced = !dfState.clarityEnhanced;
    paintDualFeedView();
  };
  window.dfSetTerritory = (code) => {
    dfState.territoryCode = code;
    const t = getActiveTerritory();
    dfState.langCode = t.lang;
    dfState.ytSubMenu = "root";
    paintDualFeedView();
  };
  window.dfInsertEmoji = (em) => {
    const inp = document.getElementById("df-cmt-input");
    if (inp) {
      inp.value = (inp.value || "") + em;
      inp.focus();
    }
  };
  window.dfToggleEmojiDrawer = () => {
    dfState.emojiDrawerOpen = !dfState.emojiDrawerOpen;
    refreshTabBodyInPlace();
  };

  window.dfToggleCaptionMenu = () => {
    dfState.captionMenuOpen = !dfState.captionMenuOpen;
    if (dfState.captionMenuOpen && !dfState.captionsVisible) dfState.captionsVisible = true;
    syncUiInPlace();
  };

  window.dfSetCaptionPref = (key, val) => {
    if (key === "captionTheme" && val === "toggle") {
      dfState.captionTheme = dfState.captionTheme === "amber" ? "classic" : "amber";
    } else if (key === "captionShowGloss" && val === "toggle") {
      dfState.captionShowGloss = !dfState.captionShowGloss;
    } else {
      dfState[key] = val;
    }
    if (!dfState.captionsVisible) dfState.captionsVisible = true;
    saveCaptionPrefs();
    syncUiInPlace();
    if (dfState.activeTab === "details") refreshTabBodyInPlace();
  };

  window.dfExitToHome = () => {
    if (dfState.syncTimer) clearInterval(dfState.syncTimer);
    dfState.cinemaMode = false;
    if (typeof window.openRoute === "function") window.openRoute("Home");
  };

  window.dfSetSplit = (pct) => { dfState.splitPct = pct; applyDualSplitLayout(); };
  window.dfSwapPanes = () => {
    dfState.topPane = dfState.topPane === "subject" ? "signer" : "subject";
    applyDualSplitLayout();
  };
  window.dfSwapCompareOrder = () => {
    dfState.compareTop = dfState.compareTop === "original" ? "upres" : "original";
    paintDualFeedView();
  };
  window.dfSetComparePct = (pct) => {
    dfState.comparePct = pct;
    applyCompareLayout();
  };
  window.dfToggleCompare = () => { dfState.compareMode = !dfState.compareMode; paintDualFeedView(); };
  window.dfToggleCinema = () => { dfState.cinemaMode = !dfState.cinemaMode; paintDualFeedView(); };
  window.dfToggleCinemaDrawer = () => { dfState.cinemaDrawerOpen = !dfState.cinemaDrawerOpen; paintDualFeedView(); };
  window.dfSetTab = (tab) => { dfState.activeTab = tab; refreshTabBodyInPlace(); };
  window.dfSetCmtFilter = (f) => { dfState.cmtFilter = f; refreshTabBodyInPlace(); };
  window.dfToggleAttachTs = (on) => { dfState.attachTimestamp = Boolean(on); };

  window.dfToggleStackMode = () => {
    const currentlyStacked = dfState.layoutMode === "vertical" || (dfState.layoutMode === "auto" && isPortraitViewport(document.getElementById("df-player-card")));
    dfState.layoutMode = currentlyStacked ? "horizontal" : "vertical";
    applyDualSplitLayout();
    if (dfState.activeTab === "details") refreshTabBodyInPlace();
  };

  window.dfTogglePlay = () => {
    const subj = document.getElementById("df-subject-vid");
    const sign = document.getElementById("df-signer-vid");
    if (!subj) return;
    const bothPaused = dfState.subjectPaused && dfState.signerPaused;
    if (bothPaused || dfState.subjectPaused || dfState.signerPaused) {
      if (dfState.subjectPaused && !dfState.signerPaused && sign && Number.isFinite(subj.duration) && subj.duration > 0) {
        try { subj.currentTime = Math.max(0, Math.min(subj.duration - 0.1, (sign.currentTime || 0) - dfState.syncOffsetMs / 1000)); } catch {}
      } else if (dfState.signerPaused && !dfState.subjectPaused && sign && Number.isFinite(sign.duration) && sign.duration > 0) {
        try { sign.currentTime = Math.max(0, Math.min(sign.duration - 0.1, ((subj.currentTime || 0) + dfState.syncOffsetMs / 1000) % sign.duration)); } catch {}
      }
      dfState.subjectPaused = false;
      dfState.signerPaused = false;
      subj.muted = dfState.subjectMuted;
      subj.play().catch(() => {});
      if (sign) sign.play().catch(() => {});
    } else {
      dfState.subjectPaused = true;
      dfState.signerPaused = true;
      subj.pause();
      if (sign) sign.pause();
    }
    syncUiInPlace();
  };

  window.dfToggleSubjectPlay = () => {
    const subj = document.getElementById("df-subject-vid");
    const sign = document.getElementById("df-signer-vid");
    if (!subj) return;
    if (dfState.subjectPaused) {
      if (!dfState.signerPaused && sign && Number.isFinite(subj.duration) && subj.duration > 0) {
        try { subj.currentTime = Math.max(0, Math.min(subj.duration - 0.1, (sign.currentTime || 0) - dfState.syncOffsetMs / 1000)); } catch {}
      }
      dfState.subjectPaused = false;
      subj.muted = dfState.subjectMuted;
      subj.play().catch(() => {});
    } else {
      dfState.subjectPaused = true;
      subj.pause();
    }
    syncUiInPlace();
  };

  window.dfToggleSignerPlay = () => {
    const subj = document.getElementById("df-subject-vid");
    const sign = document.getElementById("df-signer-vid");
    if (!sign) return;
    if (dfState.signerPaused) {
      if (!dfState.subjectPaused && subj && Number.isFinite(sign.duration) && sign.duration > 0) {
        try { sign.currentTime = Math.max(0, Math.min(sign.duration - 0.1, ((subj.currentTime || 0) + dfState.syncOffsetMs / 1000) % sign.duration)); } catch {}
      }
      dfState.signerPaused = false;
      sign.play().catch(() => {});
    } else {
      dfState.signerPaused = true;
      sign.pause();
    }
    syncUiInPlace();
  };

  window.dfToggleSubjectMute = () => {
    dfState.subjectMuted = !dfState.subjectMuted;
    const subj = document.getElementById("df-subject-vid");
    if (subj) subj.muted = dfState.subjectMuted;
    syncUiInPlace();
  };

  window.dfResyncNow = () => {
    const subj = document.getElementById("df-subject-vid");
    const sign = document.getElementById("df-signer-vid");
    if (subj && sign && Number.isFinite(sign.duration) && sign.duration > 0) {
      try { sign.currentTime = Math.max(0, Math.min(sign.duration - 0.1, ((subj.currentTime || 0) + dfState.syncOffsetMs / 1000) % sign.duration)); } catch {}
    }
  };

  window.dfSeekBy = (delta) => {
    const subj = document.getElementById("df-subject-vid");
    const sign = document.getElementById("df-signer-vid");
    if (!subj) return;
    const dur = Number.isFinite(subj.duration) ? subj.duration : 9999;
    const next = Math.max(0, Math.min(dur, (subj.currentTime || 0) + delta));
    subj.currentTime = next;
    if (sign && Number.isFinite(sign.duration) && sign.duration > 0) {
      try { sign.currentTime = Math.max(0, Math.min(sign.duration - 0.1, (next + dfState.syncOffsetMs / 1000) % sign.duration)); } catch {}
    }
  };

  window.dfSeekTo = (sec) => {
    const subj = document.getElementById("df-subject-vid");
    const sign = document.getElementById("df-signer-vid");
    if (!subj) return;
    const next = Math.max(0, Number(sec) || 0);
    subj.currentTime = next;
    if (sign && Number.isFinite(sign.duration) && sign.duration > 0) {
      try { sign.currentTime = Math.max(0, Math.min(sign.duration - 0.1, (next + dfState.syncOffsetMs / 1000) % sign.duration)); } catch {}
    }
    if (dfState.subjectPaused) { dfState.subjectPaused = false; subj.play().catch(() => {}); }
    if (sign && dfState.signerPaused) { dfState.signerPaused = false; sign.play().catch(() => {}); }
    syncUiInPlace();
  };

  window.dfScrubPct = (pct) => {
    const subj = document.getElementById("df-subject-vid");
    const sign = document.getElementById("df-signer-vid");
    if (!subj || !Number.isFinite(subj.duration) || subj.duration <= 0) return;
    const next = (Number(pct) / 100) * subj.duration;
    subj.currentTime = next;
    if (sign && Number.isFinite(sign.duration) && sign.duration > 0) {
      try { sign.currentTime = Math.max(0, Math.min(sign.duration - 0.1, (next + dfState.syncOffsetMs / 1000) % sign.duration)); } catch {}
    }
  };

  window.dfCycleSpeed = () => {
    const speeds = [0.75, 1.0, 1.25, 1.5];
    const next = speeds[(speeds.indexOf(dfState.playbackRate) + 1) % speeds.length];
    dfState.playbackRate = next;
    const subj = document.getElementById("df-subject-vid");
    const sign = document.getElementById("df-signer-vid");
    if (subj) subj.playbackRate = next;
    if (sign) sign.playbackRate = next;
    syncUiInPlace();
  };

  window.dfAdjustOffset = async (delta, reset = false) => {
    dfState.syncOffsetMs = reset ? 0 : Math.max(-5000, Math.min(5000, dfState.syncOffsetMs + delta));
    if (dfState.story) {
      await fetch(urlOf(`/v1/wrapper/stories/${dfState.story.story_id}/sync-offset`), {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ sync_offset_ms: dfState.syncOffsetMs }),
      }).catch(() => {});
    }
    paintDualFeedView();
  };

  window.dfSetMinSigner = (px) => { dfState.minSignerPx = px; paintDualFeedView(); };
  window.dfSetLayout = (mode) => { dfState.layoutMode = mode; paintDualFeedView(); };

  window.dfStartReply = (cid) => { dfState.replyToId = cid; paintDualFeedView(); };
  window.dfCancelReply = () => { dfState.replyToId = null; paintDualFeedView(); };

  window.dfToggleRecorder = () => {
    dfState.recOpen = !dfState.recOpen;
    if (!dfState.recOpen && dfState.recStream) {
      dfState.recStream.getTracks().forEach((t) => t.stop());
      dfState.recStream = null;
      dfState.recActive = false;
    }
    paintDualFeedView();
  };

  window.dfAttachSampleSign = () => {
    dfState.recDataUrl = "/v1/media/stream/signer_demonstrating_flood_safet_dd26218e.mp4";
    paintDualFeedView();
  };

  window.dfStartStopRec = async () => {
    if (dfState.recActive && dfState.recRecorder) {
      dfState.recRecorder.stop();
      dfState.recActive = false;
      return;
    }
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ video: true, audio: false });
      dfState.recStream = stream;
      dfState.recChunks = [];
      const prev = document.getElementById("df-rec-preview");
      if (prev) prev.srcObject = stream;
      const mr = new MediaRecorder(stream);
      dfState.recRecorder = mr;
      mr.ondataavailable = (ev) => { if (ev.data.size > 0) dfState.recChunks.push(ev.data); };
      mr.onstop = () => {
        const blob = new Blob(dfState.recChunks, { type: "video/webm" });
        const reader = new FileReader();
        reader.onloadend = () => {
          dfState.recDataUrl = String(reader.result || "");
          stream.getTracks().forEach((t) => t.stop());
          dfState.recStream = null;
          paintDualFeedView();
        };
        reader.readAsDataURL(blob);
      };
      mr.start();
      dfState.recActive = true;
      paintDualFeedView();
      setTimeout(() => {
        const p2 = document.getElementById("df-rec-preview");
        if (p2 && dfState.recStream) p2.srcObject = dfState.recStream;
      }, 30);
    } catch {
      dfState.recDataUrl = "/v1/media/stream/signer_demonstrating_flood_safet_dd26218e.mp4";
      paintDualFeedView();
    }
  };

  window.dfSubmitComment = async () => {
    if (!dfState.story) return;
    const inp = document.getElementById("df-cmt-input");
    const txt = (inp?.value || "").trim();
    const subj = document.getElementById("df-subject-vid");
    const ts = dfState.attachTimestamp && subj ? Math.floor(subj.currentTime || 0) : null;
    const isData = dfState.recDataUrl.startsWith("data:video/");
    const payload = {
      body_text: txt,
      parent_id: dfState.replyToId,
      timestamp_sec: ts,
      comment_type: dfState.recDataUrl ? "signed_video" : "text",
      signed_video_data_url: isData ? dfState.recDataUrl : "",
      signed_video_url: !isData ? dfState.recDataUrl : "",
    };
    let ok = false;
    try {
      const res = await fetch(urlOf(`/v1/wrapper/stories/${dfState.story.story_id}/comments`), {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payload),
      });
      ok = res.ok;
    } catch {}
    if (!ok) {
      if (payload.comment_type === "text" && !payload.body_text) return;
      const item = {
        comment_id: `cmt-local-${Date.now()}`,
        story_id: dfState.story.story_id,
        parent_id: payload.parent_id,
        author_name: "David W.",
        author_initials: "DW",
        comment_type: payload.comment_type,
        body_text: payload.body_text,
        signed_video_url: payload.signed_video_data_url || payload.signed_video_url || "",
        timestamp_sec: payload.timestamp_sec,
        likes_count: 0,
        dislikes_count: 0,
      };
      const cur = loadLocalComments(dfState.story.story_id);
      cur.unshift(item);
      saveLocalComments(dfState.story.story_id, cur);
    }
    dfState.recDataUrl = "";
    dfState.recOpen = false;
    dfState.replyToId = null;
    await refreshComments(dfState.story.story_id);
    paintDualFeedView();
  };

  window.dfReactComment = async (cid, kind) => {
    let ok = false;
    try {
      const r = await fetch(urlOf(`/v1/wrapper/comments/${cid}/react`), {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ kind }),
      });
      ok = r.ok;
    } catch {}
    if (!ok && dfState.story) {
      const cur = loadLocalComments(dfState.story.story_id).map((c) => (
        c.comment_id === cid ? { ...c, likes_count: (c.likes_count || 0) + 1 } : c
      ));
      saveLocalComments(dfState.story.story_id, cur);
    }
    if (dfState.story) await refreshComments(dfState.story.story_id);
    refreshTabBodyInPlace();
  };

  // Universal enhancer: adds tap-to-pause/resync on Interpreter video + draggable split slider
  // to ALL other Web dual-video screens (Home LeadStoryCard, Learn, AlertsHub) regardless of size/orientation.
  function enhanceExternalDualContainers() {
    document.querySelectorAll(".sbs-grid, .calm-sbs-grid, .p2-stage-grid").forEach((grid) => {
      if (grid.dataset.dfEnhanced === "1") return;
      const videos = grid.querySelectorAll("video");
      if (videos.length < 2) return;
      grid.dataset.dfEnhanced = "1";
      const subjVid = videos[0];
      const signVid = videos[1];
      const signPane = signVid.parentElement;
      if (signPane && getComputedStyle(signPane).position === "static") signPane.style.position = "relative";

      // Tap Interpreter video to pause/replay in sync with Subject
      signVid.style.cursor = "pointer";
      signVid.addEventListener("click", (e) => {
        e.stopPropagation();
        let pill = signPane?.querySelector(".df-pane-paused-pill");
        if (signVid.paused) {
          if (!subjVid.paused && Number.isFinite(signVid.duration) && signVid.duration > 0) {
            try { signVid.currentTime = (subjVid.currentTime || 0) % signVid.duration; } catch {}
          }
          signVid.play().catch(() => {});
          if (pill) pill.style.display = "none";
        } else {
          signVid.pause();
          if (signPane && !pill) {
            pill = document.createElement("span");
            pill.className = "df-pane-paused-pill";
            pill.textContent = "PAUSED · TAP TO RESYNC";
            signPane.appendChild(pill);
          }
          if (pill) pill.style.display = "inline-block";
        }
      });

      // Inject universal draggable split slider between the two panes
      if (!grid.querySelector(".df-ext-divider") && grid.children.length >= 2) {
        const leftEl = grid.children[0];
        const rightEl = grid.children[1];
        grid.style.display = "flex";
        leftEl.style.flex = "0 0 50%";
        rightEl.style.flex = "1 1 0%";
        const div = document.createElement("div");
        div.className = "df-divider df-ext-divider";
        div.innerHTML = '<span class="df-divider-knob"><img class="df-knob-logo" src="./assets/brand/logo_inclusave_mark.png" alt="" /></span>';
        grid.insertBefore(div, rightEl);
        attachSharedSliderDrag(div, grid, {
          onChange: (pct) => {
            const clamped = Math.max(15, Math.min(85, pct));
            leftEl.style.flex = `0 0 ${clamped}%`;
            rightEl.style.flex = "1 1 0%";
          },
        });
      }
    });
  }

  const _extObs = new MutationObserver(() => enhanceExternalDualContainers());
  if (document.body) _extObs.observe(document.body, { childList: true, subtree: true });
  setTimeout(enhanceExternalDualContainers, 400);
})();
