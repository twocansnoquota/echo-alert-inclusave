const ECHO_BASE = window.location.pathname.startsWith("/echo-alert") ? "/echo-alert" : "";
function echoUrl(u) {
  if (!u || /^https?:\/\//i.test(u)) return u;
  return (u.startsWith("/") && ECHO_BASE && !u.startsWith(ECHO_BASE + "/")) ? `${ECHO_BASE}${u}` : u;
}
function escSvg(s) {
  return String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
}

const emu = {
  data: null,
  leadIdx: 0,
  alertNewsIdx: 0,
  selectedCategory: "Latest",
  currentView: "Home",
  offline: false,
  tslFail: false,
  emergencyActive: true,
  amberOverride: "auto", // "auto" | "advisory" | "hidden"
  signZoomMode: 0, // 0 = 1x Normal PiP, 1 = 1.5x Zoomed PiP, 2 = Docked Below Video
  autoplayMainVideo: true, // User-configurable in Settings
  storiesHorizontal: true,
  avatarOpen: false,
  playingStreams: {}, // story_id -> boolean (tap-to-play live streaming)
  pausedStreams: {},  // story_id -> boolean (tap anywhere to freeze/resume)
  alertDrawerExpanded: false,
  alertPanelPaused: false,
  bottomNavRevealed: false,
  previewActionId: null, // button id whose dressing disappears to play preview clip
  previewActionPaused: false,
  panelActionId: null,   // button id double-tapped to play in the main alert video panel
  locallyMinimizedAlertId: null, // device-local 2-step primary-user minimize ONLY (never clears server)
  ackStep1Checked: false,
  safeNotifiedMsg: null,
  sosResult: null,
  selectedCommunityTopic: "All",
  interestedCommunityIds: {},
  // Landscape UX Modes (mirroring Android Compose Settings)
  compactHeaderMode: true,   // true = merged inline header + search icon; false = auto-hide header drawer + primary search bar
  fullLandscapeNav: true,    // true = Full Landscape Navbar (6 items); false = Original 3 Tabs + Hamburger Menu
  defaultRightSection: "top_stories", // "top_stories" | "community"
  expandedRightSection: "top_stories", // "top_stories" | "community" | "none"
  pipInlayMode: "off",       // "off" (accessible default — no small corner PiP) | "blur" (blurred inlay cue) | "classic" (user opt-in PiP)
  signerCaptionMode: "dual_gloss", // "dual_gloss" (coinciding caption + signer gloss) | "mirror" | "gloss_only"
  sideBySideStoryId: null,   // story_id currently playing inline Side-by-Side inside its story card
  heroSideBySide: false,     // whether hero video is expanded into wide Split-Screen (82% width in landscape)
  heroSplitStoryId: null,    // optional story_id promoted into wide Hero Split-Screen
  lastFeedSig: "",           // prevents 3s auto-poll from resetting playing <video> DOM when feed is unchanged
  userManualOrient: false,
  headerDrawerVisible: true,
  landscapeNavVisible: true,
  alertsTrayOpen: false,     // Default CLOSED in both portrait & landscape; single-tap Alerts slides open/closed
  systemLiveTriggered: false, // Watch "Live" label hidden until System Live Trigger is initiated
  alertsPlaylistCard: "all", // Active card in double-tap Alerts playlist screen
  alertsTimePeriod: "24h",   // Time period filter: "1h" | "6h" | "24h" | "7d" | "all"
  alertsSearchQuery: "",
  quickOverflowOpen: false,
  searchQuery: "",
  searchExpanded: false,
};

let _headerAutoHideTimer = null;
let _landNavAutoHideTimer = null;

function isLandscapeMode() {
  const pf = document.getElementById("phone-frame");
  return Boolean(pf && pf.classList.contains("landscape-mode"));
}

function scheduleHeaderAutoHide() {
  clearTimeout(_headerAutoHideTimer);
  if (isLandscapeMode() && !emu.compactHeaderMode && emu.headerDrawerVisible && !emu.searchExpanded && !emu.searchQuery.trim()) {
    _headerAutoHideTimer = setTimeout(() => {
      emu.headerDrawerVisible = false;
      renderCurrentView();
    }, 4500);
  }
}

function scheduleLandscapeNavAutoHide() {
  clearTimeout(_landNavAutoHideTimer);
  if (isLandscapeMode() && emu.currentView === "Home" && !emu.alertDrawerExpanded && emu.landscapeNavVisible && !emu.alertsTrayOpen) {
    _landNavAutoHideTimer = setTimeout(() => {
      emu.landscapeNavVisible = false;
      syncLandscapeChrome();
    }, 4000);
  }
}

function syncLandscapeChrome() {
  const bNav = document.getElementById("bottom-nav");
  const edgePill = document.getElementById("land-nav-edge-pill");
  const isLand = isLandscapeMode();
  const isHomeOverlay = isLand && emu.currentView === "Home" && !(hasVerifiedEmergency() && !isAlertLocallyMinimized() && emu.alertDrawerExpanded);
  if (bNav) {
    bNav.classList.toggle("landscape-full-nav", isLand && emu.fullLandscapeNav);
    bNav.classList.toggle("landscape-overlay-nav", isHomeOverlay);
    const hiddenByAutoDismiss = isHomeOverlay && !emu.landscapeNavVisible && !emu.alertsTrayOpen;
    bNav.classList.toggle("landscape-auto-hidden", hiddenByAutoDismiss);
    const alertsBtn = bNav.querySelector('.bnav-item[data-tab="Alerts"]');
    const homeBtn = bNav.querySelector('.bnav-item[data-tab="Home"]');
    if (emu.currentView === "Home" && alertsBtn && homeBtn && !(hasVerifiedEmergency() && !isAlertLocallyMinimized() && emu.alertDrawerExpanded)) {
      alertsBtn.classList.toggle("active", emu.alertsTrayOpen);
      homeBtn.classList.toggle("active", !emu.alertsTrayOpen);
      alertsBtn.disabled = false;
    }
  }
  if (edgePill) {
    edgePill.classList.toggle("hidden", !(isHomeOverlay && !emu.landscapeNavVisible && !emu.alertsTrayOpen));
  }
}

function hasVerifiedEmergency() {
  const d = emu.data;
  return Boolean(emu.emergencyActive && d && d.active_notice && d.active_notice.verified);
}

function isAlertLocallyMinimized() {
  return hasVerifiedEmergency() && emu.locallyMinimizedAlertId === emu.data.active_notice.id;
}

async function fetchHome(cat = emu.selectedCategory, opts = {}) {
  const forceRender = Boolean(opts.forceRender);
  if (emu.offline && emu.data) return renderCurrentView();
  const res = await fetch(echoUrl(`/v1/wrapper/home?category=${encodeURIComponent(cat)}`), {
    headers: { "X-Echo-Mode": "SIMULATED" },
  });
  const payload = await res.json();
  const sigObj = Object.assign({}, payload, { server_now_utc: "" });
  const nextSig = JSON.stringify(sigObj);
  const changed = !emu.data || nextSig !== emu.lastFeedSig;
  emu.data = payload;
  emu.lastFeedSig = nextSig;
  document.getElementById("saved-cnt").textContent = (emu.data.saved_ids || []).length;
  const savedDot = document.getElementById("saved-nav-dot");
  if (savedDot) {
    const cnt = (emu.data.saved_ids || []).length;
    savedDot.textContent = String(cnt);
    savedDot.style.display = cnt > 0 ? "inline-block" : "none";
  }
  const active = hasVerifiedEmergency();
  if (!active) {
    // Agency signed cancel or TTL expiry when online -> clear local minimize state automatically
    emu.alertDrawerExpanded = false;
    emu.locallyMinimizedAlertId = null;
    emu.bottomNavRevealed = false;
  }
  document.getElementById("alert-nav-dot").style.display = active ? "inline-block" : "none";
  const alertsBtn = document.querySelector('#bottom-nav .bnav-item[data-tab="Alerts"]');
  if (alertsBtn) alertsBtn.classList.toggle("alert-bell-active", Boolean(active));
  if (active && !emu._lastVibratedNotice && navigator.vibrate) {
    emu._lastVibratedNotice = true;
    navigator.vibrate([300, 120, 300, 120, 500]);
  } else if (!active) {
    emu._lastVibratedNotice = false;
  }
  const watchDot = document.getElementById("watch-live-dot");
  if (watchDot) {
    watchDot.style.display = emu.systemLiveTriggered ? "inline-block" : "none";
  }
  if (changed || forceRender) {
    renderCurrentView();
  }
}

function isFocusDimmed() {
  const d = emu.data;
  return Boolean(emu.currentView === "Home" && hasVerifiedEmergency() && !isAlertLocallyMinimized() && (d.active_notice.tier || 0) >= 3);
}

const COND_TINT = { rain: "#7DD3FC", wind: "#CBD5E1", lightning: "#FACC15", heat: "#FBBF24", dust: "#E9C46A", traffic: "#FB923C", utilities: "#38BDF8" };
const COND_CLOUD = "M7 13a3.6 3.6 0 0 1 .5-7.1A4.6 4.6 0 0 1 16.4 6 3.3 3.3 0 0 1 16 13z";
function condSvg(key) {
  const open = '<svg viewBox="0 0 24 24" aria-hidden="true" focusable="false">';
  if (key === "rain") return open + '<path d="' + COND_CLOUD + '" fill="#BAE6FD"/><g stroke="#38BDF8" stroke-width="1.8" stroke-linecap="round"><line class="c-drop d1" x1="8" y1="15" x2="7.4" y2="17.6"/><line class="c-drop d2" x1="12" y1="15" x2="11.4" y2="17.6"/><line class="c-drop d3" x1="16" y1="15" x2="15.4" y2="17.6"/></g></svg>';
  if (key === "wind") return open + '<g fill="none" stroke="#E2E8F0" stroke-width="1.8" stroke-linecap="round"><path class="c-wind w1" d="M3 8h10a2.5 2.5 0 1 0-2.5-2.5"/><path class="c-wind w2" d="M3 12h15a2.5 2.5 0 1 1-2.5 2.5"/><path class="c-wind w3" d="M3 16h8a2 2 0 1 1-2 2"/></g></svg>';
  if (key === "lightning") return open + '<path d="' + COND_CLOUD + '" fill="#94A3B8"/><path class="c-bolt" d="M13 10l-4 6h3l-1 5 5-7h-3z" fill="#FACC15"/></svg>';
  if (key === "heat") return open + '<circle cx="12" cy="12" r="4.2" fill="#FBBF24"/><g class="c-rays" stroke="#FBBF24" stroke-width="2" stroke-linecap="round"><line x1="12" y1="2.5" x2="12" y2="5"/><line x1="12" y1="19" x2="12" y2="21.5"/><line x1="2.5" y1="12" x2="5" y2="12"/><line x1="19" y1="12" x2="21.5" y2="12"/><line x1="5.3" y1="5.3" x2="7" y2="7"/><line x1="17" y1="17" x2="18.7" y2="18.7"/><line x1="18.7" y1="5.3" x2="17" y2="7"/><line x1="7" y1="17" x2="5.3" y2="18.7"/></g></svg>';
  if (key === "dust") return open + '<g class="c-dust" fill="#E9C46A"><circle cx="5" cy="7" r="1.3"/><circle cx="10" cy="5" r="1"/><circle cx="15" cy="8" r="1.5"/><circle cx="19" cy="6" r="1"/><circle cx="7" cy="12" r="1.1"/><circle cx="13" cy="12" r="1.4"/><circle cx="18" cy="13" r="1"/><circle cx="9" cy="16" r="1.2"/></g><path d="M3 19h18" stroke="#E9C46A" stroke-width="2" stroke-linecap="round" opacity="0.55"/></svg>';
  if (key === "traffic") return open + '<g class="c-pulse"><path d="M12 3l6 17H6z" fill="#FB923C"/><path d="M9.2 12h5.6M8 16h8" stroke="#fff" stroke-width="1.8"/><rect x="4" y="20" width="16" height="2" rx="1" fill="#FB923C"/></g></svg>';
  return open + '<g class="c-pulse" stroke="#38BDF8" stroke-width="2.4" stroke-linecap="round"><path d="M8 2v5M16 2v5" fill="none"/><path d="M5 7h14v4a7 7 0 0 1-14 0z" fill="#38BDF8"/><path d="M12 18v4" fill="none"/></g></svg>';
}
function renderConditionIcons() {
  const list = (emu.data && emu.data.conditions) || [];
  if (!list.length) return "";
  const dim = isFocusDimmed();
  return `<div class="cond-row ${dim ? 'dimmed-chrome' : ''}" role="group" aria-label="Active conditions">${list.slice(0, 3).map((c) => `<button type="button" class="cond-btn" style="border-color:${COND_TINT[c.key] || '#38BDF8'}" onclick="event.stopPropagation();openCondition('${escSvg(c.key)}')" aria-label="${escSvg((c.label || c.key) + ' alert. Tap for details')}" title="${escSvg(c.label || c.key)}">${condSvg(c.key)}</button>`).join("")}${list.length > 3 ? `<span class="cond-more">+${list.length - 3}</span>` : ''}</div>`;
}
window.openCondition = (key) => {
  const list = (emu.data && emu.data.conditions) || [];
  const c = list.find((x) => x.key === key);
  if (!c) return;
  const sheet = document.getElementById("utility-sheet");
  const body = document.getElementById("utility-sheet-body");
  sheet.classList.remove("hidden");
  body.innerHTML = `<div class="sheet-head"><strong>${escSvg(c.label || key)}</strong><button class="icon-close" onclick="closeUtil()" aria-label="Close">&times;</button></div>
    <p style="font-size:0.9rem;margin:0.4rem 0">${escSvg(c.detail || 'Check official sources for updates.')}</p>
    <p class="dev-muted" style="font-size:0.74rem">Set by the newsroom${c.updated_utc ? ' · ' + escSvg(c.updated_utc) : ''}</p>`;
};
function renderNetworkClearStrip() {
  if (!hasVerifiedEmergency()) return "";
  const n = (emu.data && emu.data.active_notice) || {};
  const sev = ({ 4: "Extreme", 3: "Severe", 2: "Moderate", 1: "Minor" })[n.tier] || "Active";
  const open = Boolean(emu.ncOpen);
  return `<div class="nc-wrap" id="nc-wrap">
    <button type="button" class="nc-strip" aria-expanded="${open}" onclick="event.stopPropagation();toggleNetworkClear()"><span class="nc-pill" aria-hidden="true"></span>${sev} alert active &middot; Network clear ${open ? '&#9652;' : '&#9662;'}</button>
    ${open ? `<div class="nc-panel" role="status"><strong>${escSvg(n.title || 'Emergency alert')}</strong><span>${escSvg(n.region || '')}</span><span>${escSvg(n.action_text || '')}</span><button type="button" class="nc-open" onclick="event.stopPropagation();toggleAlertDrawer(true)">Open full alert</button></div>` : ''}
  </div>`;
}
window.toggleNetworkClear = () => { emu.ncOpen = !emu.ncOpen; renderCurrentView(); };

function renderMasthead() {
  const dim = isFocusDimmed();
  const active = hasVerifiedEmergency();
  const minimized = isAlertLocallyMinimized();
  const collapsed = emu.alertDrawerExpanded && dim;
  const tierNum = (emu.data && emu.data.active_notice && emu.data.active_notice.tier) || 3;
  const isLand = isLandscapeMode();
  const showInlineSearchBar = emu.searchExpanded && (!isLand || !emu.compactHeaderMode);
  return `
    <header class="hdr-row ${collapsed ? 'compact-hdr' : ''}">
      <div class="brand-box ${dim ? 'dimmed-chrome' : ''}" ${dim ? 'aria-hidden="true"' : ''} style="display:flex;align-items:center;gap:6px;">
        <img src="${echoUrl('/assets/brand/logo_inclusave_mark.png')}" alt="Inclusave" style="height:28px;width:28px;object-fit:contain;" />
        <img src="${echoUrl('/assets/brand/wordmark_inclusave_byline.png')}" alt="Inclusave — News, Safety, Learn" style="height:26px;width:auto;max-width:112px;object-fit:contain;" />
      </div>
      ${renderConditionIcons()}
      ${minimized ? `
        <button type="button" class="hdr-alert-chip" onclick="restoreMinimizedAlert()" title="Tap to restore full Emergency Alert Banner">
          &#9888; T${tierNum} ACTIVE
        </button>
      ` : ''}
      ${showInlineSearchBar ? `
        <div class="hdr-search-inline" onclick="event.stopPropagation()">
          <span class="land-search-ico" aria-hidden="true">&#128269;</span>
          <input id="land-search-input" type="search" value="${escSvg(emu.searchQuery)}" placeholder="Search news &amp; alerts..."
            oninput="onLandscapeSearchInput(this.value)" aria-label="Search news and alerts" />
          <button type="button" class="land-search-clr" onclick="clearLandscapeSearch()" aria-label="Close Search">&times;</button>
        </div>
      ` : ''}
      <button type="button" class="hdr-search-btn ${emu.searchExpanded ? 'active' : ''}" onclick="event.stopPropagation();toggleLandscapeSearch()"
        aria-label="Search" title="Search">&#128269;</button>
      <div class="avatar-wrap">
        <button type="button" class="avatar-btn ${collapsed ? 'collapsed-arrow' : ''}" onclick="toggleAvatarMenu(event)"
          aria-label="${collapsed ? 'Expand Profile & Settings Menu' : 'User Profile and Settings Menu'}" title="Profile &amp; Settings">
          ${collapsed ? '&#9660;' : `<svg viewBox="0 0 24 24" width="20" height="20" fill="none" aria-hidden="true"><circle cx="12" cy="8.2" r="3.6" fill="#E2E8F0"/><path d="M5.2 19.4c0-3.3 3-5.6 6.8-5.6s6.8 2.3 6.8 5.6" fill="#E2E8F0"/></svg>`}
        </button>
        ${emu.avatarOpen ? `
          <div class="avatar-dropdown" role="menu">
            ${collapsed ? `<button type="button" class="avatar-drop-item" onclick="emu.avatarOpen=false;toggleAlertDrawer(false)">&#9650; Collapse Alert Drawer</button>` : ''}
            ${(active && !minimized) ? `<button type="button" class="avatar-drop-item" style="color:#fca5a5;font-weight:900" onclick="emu.avatarOpen=false;openAckMinimizeStep1()">&#128274; Acknowledge &amp; Minimize (Local)</button>` : ''}
            <button type="button" class="avatar-drop-item" onclick="emu.avatarOpen=false;openRoute('you')">&#9855; Profile &amp; Preferences</button>
            <button type="button" class="avatar-drop-item" onclick="emu.avatarOpen=false;openRoute('settings')">&#9881; Settings (Sign Zoom &amp; CC)</button>
          </div>
        ` : ''}
      </div>
    </header>
    ${renderNetworkClearStrip()}
  `;
}

function findStoryById(storyId) {
  if (!emu.data || !storyId) return null;
  return [...(emu.data.lead_stories || []), ...(emu.data.top_stories || [])].find((x) => x.story_id === storyId) || null;
}

function getSyncCueForTime(story, sec = 0) {
  const m = story && story.sync_manifest;
  const cues = (m && Array.isArray(m.cues) && m.cues.length) ? m.cues : null;
  if (!cues) return null;
  const maxEnd = Math.max(...cues.map((c) => Number(c.subject_end) || 0), 0.1);
  const t = ((Number(sec) || 0) % maxEnd + maxEnd) % maxEnd;
  return cues.find((c) => t >= (Number(c.subject_start) || 0) && t < (Number(c.subject_end) || 0)) || cues[cues.length - 1];
}

function renderSplitCaptionHtml(story, side, cue) {
  const ccOn = !(emu.data && emu.data.preferences && emu.data.preferences.captions_enabled === false);
  if (!ccOn || !story || !cue) return "";
  const signLang = (story.sync_manifest && story.sync_manifest.sign_language) || "TSL";
  const isUnsigned = cue.signed_verified === false;
  const statusCls = isUnsigned ? "sbs-cap-unsigned" : "sbs-cap-verified";
  const subjTxt = escSvg(cue.subject_caption || "");
  const signTxt = escSvg(cue.signer_caption || cue.subject_caption || "");
  const glossTxt = escSvg(cue.signer_gloss || "");
  const provTxt = escSvg(cue.provenance || (isUnsigned ? "ASR_ONLY_UNSIGNED · Flagged for Deaf Panel" : `${signLang} Verified`));

  if (side === "subject") {
    return `
      <div class="sbs-cap-box ${statusCls}" data-cue-id="${escSvg(cue.cue_id)}" role="region" aria-label="Subject Closed Caption">
        <div class="sbs-cap-head">
          <span class="sbs-cap-prov-badge">${isUnsigned ? "&#9888; UNSIGNED &middot; PANEL REVIEW" : `&#10003; CC &middot; ${escSvg(signLang)} SYNCED`}</span>
        </div>
        <div class="sbs-cap-main">${subjTxt}</div>
        ${isUnsigned ? `<div class="sbs-cap-prov-line">${provTxt}</div>` : ""}
      </div>
    `;
  }

  // Right Signer half: shows coinciding caption + signer's own auto-caption / sign gloss alongside/underneath
  const mode = emu.signerCaptionMode || "dual_gloss";
  let bodyHtml = "";
  if (mode === "mirror") {
    bodyHtml = `<div class="sbs-cap-main">${subjTxt}</div>`;
  } else if (mode === "gloss_only") {
    bodyHtml = `
      <div class="sbs-cap-main">${signTxt}</div>
      ${glossTxt ? `<div class="sbs-cap-gloss"><strong>${escSvg(signLang)} GLOSS:</strong> ${glossTxt}</div>` : ""}
    `;
  } else {
    bodyHtml = `
      <div class="sbs-cap-main">${signTxt}</div>
      ${glossTxt ? `<div class="sbs-cap-gloss"><strong>${escSvg(signLang)} GLOSS:</strong> ${glossTxt}</div>` : ""}
    `;
  }
  return `
    <div class="sbs-cap-box ${statusCls}" data-cue-id="${escSvg(cue.cue_id)}" role="region" aria-label="Signer Auto-Caption and Gloss">
      <div class="sbs-cap-head">
        <span class="sbs-cap-prov-badge">${isUnsigned ? "&#9888; UNSIGNED &middot; FLAGGED FOR PANEL" : `&#10003; ${escSvg(signLang)} AUTO-CC &amp; GLOSS`}</span>
      </div>
      ${bodyHtml}
      ${isUnsigned ? `<div class="sbs-cap-prov-line">${provTxt}</div>` : ""}
    </div>
  `;
}

function renderLayerCMedia(story, allowTapPlay = false, opts = {}) {
  const isPlaying = allowTapPlay && (emu.playingStreams[story.story_id] || (Boolean(opts.forceAutoplay) && !emu.autoplayHold));
  const isPaused = Boolean(emu.pausedStreams[story.story_id]);
  const mutedAttr = opts.mutedAutoplay ? "muted" : "";
  const loopAttr = opts.loopVideo ? "loop" : "";
  if (story.video_clip_url && isPlaying) {
    const sid = story.story_id;
    const isMuted = Boolean(opts.mutedAutoplay);
    const ccOn = emu.data?.preferences?.captions_enabled !== false;
    setTimeout(() => window.bindEchoVideoControls && window.bindEchoVideoControls(sid), 40);
    return `
      <video id="vid-${sid}" class="stream-video-el" src="${echoUrl(story.video_clip_url)}" ${isPaused ? '' : 'autoplay'} ${loopAttr} ${mutedAttr} playsinline
        controlsList="nodownload noremoteplayback" disablePictureInPicture
        oncontextmenu="return false;" aria-label="${escSvg(story.image_alt_text)}"></video>
      <div class="video-shield" style="bottom:${opts.hideInlineControls ? '0' : '56px'}" oncontextmenu="return false;" onclick="event.stopPropagation();togglePlayStream('${sid}')" title="${isPaused ? 'Tap anywhere to Resume' : 'Tap anywhere to Pause'}">
        ${isPaused ? '<div class="yt-play-btn">&#9654;</div>' : ''}
      </div>
      ${opts.hideInlineControls ? '' : `<div class="echo-vid-ctrl-bar" onclick="event.stopPropagation()">
        <div class="echo-vc-row-timeline">
          <input type="range" class="echo-vc-scrub" id="vc-scrub-${sid}" min="0" max="100" value="0" aria-label="Seek video" oninput="event.stopPropagation();window.vcScrubTo('${sid}',this.value)" />
          <span class="echo-vc-time" id="vc-time-${sid}">0:00 / 0:00</span>
        </div>
        <div class="echo-vc-row-actions">
          <div class="echo-vc-grp">
            <button type="button" class="echo-vc-btn" id="vc-play-${sid}" onclick="event.stopPropagation();window.vcTogglePlay('${sid}')" title="Play / Pause" aria-label="Play or Pause">${isPaused ? '&#9654;' : '&#10074;&#10074;'}</button>
            <button type="button" class="echo-vc-btn" onclick="event.stopPropagation();window.vcSeekBy('${sid}',-5)" title="Rewind 5 seconds" aria-label="Rewind 5 seconds">-5s</button>
            <button type="button" class="echo-vc-btn" onclick="event.stopPropagation();window.vcSeekBy('${sid}',5)" title="Forward 5 seconds" aria-label="Forward 5 seconds">+5s</button>
          </div>
          <div class="echo-vc-grp">
            <button type="button" class="echo-vc-btn ${ccOn ? 'active' : ''}" id="vc-cc-${sid}" onclick="event.stopPropagation();setPref('captions_enabled', ${ccOn ? 'false' : 'true'})" title="Toggle Captions" aria-label="Toggle Captions">CC</button>
            <button type="button" class="echo-vc-btn" id="vc-mute-${sid}" onclick="event.stopPropagation();window.vcToggleMute('${sid}')" title="Mute / Unmute Audio" aria-label="Mute or Unmute">${isMuted ? '&#128263;' : '&#128266;'}</button>
            <button type="button" class="echo-vc-btn" onclick="event.stopPropagation();window.vcFullscreen('${sid}')" title="Fullscreen (Auto-Landscape)" aria-label="Fullscreen">&#x26F6;</button>
          </div>
        </div>
      </div>`}
    `;
  }
  const playOverlay = story.video_clip_url && allowTapPlay ? `
    <div class="video-shield" oncontextmenu="return false;" onclick="event.stopPropagation();startPlayStream('${story.story_id}')" aria-label="Tap to Stream Video">
      <div class="yt-play-btn">&#9654;</div>
    </div>
  ` : "";
  return `<img src="${echoUrl(story.image_url)}" alt="${escSvg(story.image_alt_text)}" oncontextmenu="return false;" style="-webkit-touch-callout:none;user-select:none" />${playOverlay}`;
}

function renderTslPipContent(story, tslUnavailable, autoplayVideo = false) {
  if (tslUnavailable) {
    return `<span class="tsl-chip">TSL</span><span class="tsl-fallback-txt">Unavail &mdash; Captions On</span>`;
  }
  const src = echoUrl(story.stream_url || "/assets/pip_tsl_indo_trini.jpg");
  const isMp4 = /\.mp4(\?|$)|\/v1\/media\/stream\//i.test(src);
  const shouldPlay = (autoplayVideo && !emu.autoplayHold) || (story && emu.playingStreams[story.story_id]);
  if (isMp4 && shouldPlay) {
    return `<video class="stream-video-el" src="${src}" autoplay loop muted playsinline controlsList="nodownload" disablePictureInPicture oncontextmenu="return false;" aria-label="TSL Signer Stream"></video><span class="tsl-chip">TSL</span>`;
  }
  const poster = echoUrl("/assets/pip_tsl_indo_trini.jpg");
  return `<img src="${isMp4 ? poster : src}" alt="TSL Signer" oncontextmenu="return false;" /><span class="tsl-chip">TSL</span>`;
}

function alertCategoryIconSvg(catIcon = "flood") {
  if (catIcon === "cyclone") {
    return `<svg viewBox="0 0 64 64" width="44" height="44" fill="none" xmlns="http://www.w3.org/2000/svg"><circle cx="32" cy="32" r="11" stroke="#FFFFFF" stroke-width="3.2"/><path d="M16 20 C24 10, 44 10, 50 24 M48 44 C40 54, 20 54, 14 40" stroke="#FFFFFF" stroke-width="3.2" stroke-linecap="round"/><text x="32" y="37" text-anchor="middle" fill="#FFFFFF" font-size="14" font-weight="900">!</text></svg>`;
  }
  if (catIcon === "fire") {
    return `<svg viewBox="0 0 64 64" width="44" height="44" fill="none" xmlns="http://www.w3.org/2000/svg"><path d="M32 8 C38 18, 48 24, 48 37 C48 47, 41 55, 32 55 C23 55, 16 47, 16 37 C16 27, 23 21, 27 17 C27 22, 30 25, 32 25 C31 19, 32 13, 32 8 Z" stroke="#FFFFFF" stroke-width="3" fill="rgba(255,255,255,0.16)"/><rect x="30.2" y="29" width="3.6" height="12" rx="1.8" fill="#FFFFFF"/><circle cx="32" cy="46" r="2.2" fill="#FFFFFF"/></svg>`;
  }
  if (catIcon === "utility") {
    return `<svg viewBox="0 0 64 64" width="44" height="44" fill="none" xmlns="http://www.w3.org/2000/svg"><path d="M35 8 L17 34 H31 L27 56 L47 28 H33 Z" stroke="#FFFFFF" stroke-width="3" stroke-linejoin="round" fill="rgba(255,255,255,0.18)"/></svg>`;
  }
  if (catIcon === "landslide" || catIcon === "tsunami" || catIcon === "general") {
    return `<svg viewBox="0 0 64 64" width="44" height="44" fill="none" xmlns="http://www.w3.org/2000/svg"><path d="M32 11 L52 47 H12 Z" stroke="#FFFFFF" stroke-width="3.2" stroke-linejoin="round" fill="rgba(255,255,255,0.16)"/><rect x="30.2" y="23" width="3.6" height="12" rx="1.8" fill="#FFFFFF"/><circle cx="32" cy="40.5" r="2.2" fill="#FFFFFF"/></svg>`;
  }
  // Default 'flood': White warning triangle + signal waves + flood water lines matching reference UI
  return `<svg viewBox="0 0 64 64" width="44" height="44" fill="none" xmlns="http://www.w3.org/2000/svg">
    <path d="M29 12 L47 41 H11 Z" stroke="#FFFFFF" stroke-width="3.2" stroke-linejoin="round" fill="rgba(255,255,255,0.16)"/>
    <rect x="27.3" y="21" width="3.4" height="10" rx="1.7" fill="#FFFFFF"/>
    <circle cx="29" cy="35.5" r="2.1" fill="#FFFFFF"/>
    <path d="M41 11 C46 14, 49 19, 49 25 M47 6 C54 10, 58 17, 58 26" stroke="#FFFFFF" stroke-width="2.6" stroke-linecap="round"/>
    <path d="M9 48 Q16 44 23 48 T37 48 T51 48" stroke="#FFFFFF" stroke-width="2.8" stroke-linecap="round"/>
    <path d="M12 55 Q18 51 24 55 T36 55 T48 55" stroke="#FFFFFF" stroke-width="2.6" stroke-linecap="round"/>
  </svg>`;
}

function sosBroadcastIconSvg() {
  return `<svg viewBox="0 0 32 32" width="22" height="22" fill="none" xmlns="http://www.w3.org/2000/svg">
    <circle cx="16" cy="16" r="3.4" fill="#FFFFFF"/>
    <path d="M11.2 11.2 A6.8 6.8 0 0 0 11.2 20.8 M20.8 11.2 A6.8 6.8 0 0 1 20.8 20.8" stroke="#FFFFFF" stroke-width="2.4" stroke-linecap="round"/>
    <path d="M7.4 7.4 A12.2 12.2 0 0 0 7.4 24.6 M24.6 7.4 A12.2 12.2 0 0 1 24.6 24.6" stroke="#FFFFFF" stroke-width="2.4" stroke-linecap="round"/>
  </svg>`;
}

function renderEchoAlertScreenActivity(d, opts = { showClose: true }) {
  const notice = d.active_notice || {};
  const panelSpec = d.alert_panel || {
    default_video_url: "/v1/media/stream/signer_demonstrating_flood_safet_dd26218e.mp4",
    sos_button_label: "Two-Way SOS (Screen B)",
    close_button_label: "Close",
    linked_story: null,
    linked_stories: [],
    actions: [
      { id: "safety_actions", label: "Safety Actions", subtitle: "", variant: "light", icon_url: "/assets/icons/safety_actions.svg", video_url: "/v1/media/stream/signing_severe_flooding_safety_a_e1d5408d.mp4" },
      { id: "i_am_safe", label: "I Am Safe", subtitle: "Notify Contacts", variant: "safe_green", icon_url: "/assets/icons/i_am_safe.svg", video_url: "/v1/media/stream/woman_signing_uplifting_news_story_028cf223.mp4" },
      { id: "emergency_kit", label: "Emergency Kit", subtitle: "", variant: "light", icon_url: "/assets/icons/emergency_kit.svg", video_url: "/v1/media/stream/person_signing_emergency_kit_ins_631f8013.mp4" },
      { id: "preparedness_guides", label: "Preparedness Guides", subtitle: "", variant: "light", icon_url: "/assets/icons/preparedness_guides.svg", video_url: "/v1/media/stream/person_signing_preparedness_guides_56ac4744.mp4" },
    ],
  };
  const actions = panelSpec.actions || [];
  const activeObj = actions.find((a) => a.id === emu.panelActionId);
  const linkedList = panelSpec.linked_stories || (panelSpec.linked_story ? [panelSpec.linked_story] : []);
  const newsStory = linkedList[emu.alertNewsIdx % Math.max(1, linkedList.length)] || panelSpec.linked_story || null;
  const hasNews = Boolean(newsStory);

  let topMediaHtml = "";
  if (activeObj || !hasNews) {
    const panelVideoUrl = activeObj ? activeObj.video_url : panelSpec.default_video_url;
    const panelCaption = activeObj ? `${escSvg(activeObj.label)} (TSL Alert Guide)` : `${escSvg(notice.title || 'Emergency')} — TSL Guide`;
    topMediaHtml = `
      <div class="alert-tsl-panel" oncontextmenu="return false;">
        ${(hasNews && activeObj) ? `<button type="button" class="alert-guide-back-chip" onclick="emu.panelActionId=null;renderCurrentView();">&larr; Back to News Item</button>` : ''}
        ${emu.tslFail
          ? `<div style="padding:1rem;color:#fff;font-weight:900">Sign Video Unavailable — Captions Active:<br/><br/>${escSvg(notice.action_text || '')}</div>`
          : `<video id="alert-panel-vid" src="${echoUrl(panelVideoUrl)}" ${emu.alertPanelPaused ? '' : 'autoplay'} loop playsinline controlsList="nodownload noremoteplayback" disablePictureInPicture oncontextmenu="return false;"></video>
             <div class="video-shield" oncontextmenu="return false;" onclick="toggleAlertPanelPause(event)" ondblclick="toggleAlertPanelPause(event)">
               ${emu.alertPanelPaused ? '<div class="yt-play-btn">&#9654;</div>' : ''}
             </div>`
        }
        <span class="alert-tsl-pill">TSL</span>
        <span class="alert-tsl-caption">${panelCaption}</span>
      </div>
    `;
  } else {
    const nsTslUnavail = emu.tslFail || newsStory.tsl_status !== "DEAF_PANEL_APPROVED";
    const nsLiveAllowed = Boolean(newsStory.is_breaking || newsStory.is_live_stream);
    topMediaHtml = `
      <article class="alert-news-card">
        <div class="hero-media">
          ${renderLayerCMedia(newsStory, true)}
          ${nsLiveAllowed ? '<span class="live-badge">&#9679; LIVE</span>' : ''}
          <div class="tsl-pip" style="z-index:4">${renderTslPipContent(newsStory, nsTslUnavail, true)}</div>
          <div class="hero-scrim" style="z-index:4" onclick="openStory('${newsStory.story_id}')">
            <h2 class="hero-title">${escSvg(newsStory.headline)}</h2>
            <p class="hero-sum">${escSvg(newsStory.summary)}</p>
            ${linkedList.length > 1 ? `
              <div class="hero-progress-track" onclick="event.stopPropagation()">
                <div class="dots-row">
                  ${linkedList.map((_, i) => `<button type="button" class="dot-btn ${i === (emu.alertNewsIdx % linkedList.length) ? 'active' : ''}" onclick="emu.alertNewsIdx=${i};renderCurrentView();" aria-label="Emergency story ${i + 1}"></button>`).join("")}
                </div>
              </div>
            ` : ''}
          </div>
        </div>
      </article>
    `;
  }

  const tilesHtml = actions.map((a) => {
    const isPreview = emu.previewActionId === a.id;
    const isPlayingInPanel = emu.panelActionId === a.id;
    const cls = [
      "alert-action-tile",
      a.variant === "safe_green" ? "safe-green" : "",
      isPlayingInPanel ? "panel-active" : "",
      isPreview ? "previewing" : "",
    ].join(" ");
    if (isPreview) {
      return `
        <button type="button" class="${cls}"
          onmousedown="startTilePress('${a.id}')" onmouseup="endTilePress('${a.id}')" onmouseleave="cancelTilePress()"
          ontouchstart="startTilePress('${a.id}')" ontouchend="endTilePress('${a.id}')"
          onclick="handleAlertTileClick(event, '${a.id}')" ondblclick="handleAlertTileDblClick(event, '${a.id}')"
          oncontextmenu="return false;" aria-label="${escSvg(a.label)} — TSL video preview playing, double-tap to play in main alert panel">
          <video class="tile-preview-vid" src="${echoUrl(a.video_url)}" autoplay loop muted playsinline controlsList="nodownload" disablePictureInPicture></video>
          <span class="tile-preview-tsl-pill">TSL</span>
          <span class="tile-preview-tag">Signing &bull; 2x Tap Full</span>
        </button>
      `;
    }
    return `
      <button type="button" class="${cls}"
        onmousedown="startTilePress('${a.id}')" onmouseup="endTilePress('${a.id}')" onmouseleave="cancelTilePress()"
        ontouchstart="startTilePress('${a.id}')" ontouchend="endTilePress('${a.id}')"
        onclick="handleAlertTileClick(event, '${a.id}')" ondblclick="handleAlertTileDblClick(event, '${a.id}')"
        oncontextmenu="return false;" aria-label="${escSvg(a.label)} — Tap or long-press for TSL preview, double-tap to load in panel">
        ${isPlayingInPanel ? '<span class="tile-active-badge">IN PLAYER</span>' : ''}
        <img src="${echoUrl(a.icon_url)}?v=20261221c" alt="" />
        <strong>${escSvg(a.label)}</strong>
        ${a.subtitle ? `<small>${a.subtitle}</small>` : ''}
      </button>
    `;
  }).join("");

  const bannerTitle = String(notice.title || "Flood Emergency - T3");
  const bannerDetail = String(notice.region || "Heavy Rainfall - Regions 3, 4, 5");
  const sosLbl = panelSpec.sos_button_label || "Two-Way SOS (Screen B)";
  const closeLbl = panelSpec.close_button_label || "Close";

  const actionCaption = String(notice.action_text || "MOVE TO HIGHER GROUND NOW. FOLLOW OFFICIAL ODPM GUIDANCE.").toUpperCase();
  const flashOn = emu.data?.preferences?.flash_enabled !== false;
  const vibeOn = emu.data?.preferences?.vibrate_enabled !== false;

  return `
    <section class="echo-alert-frame dhh-takeover" aria-label="Echo Alert Activity">
      <button type="button" class="alert-activity-banner dhh-takeover-banner" onclick="${opts.showClose ? 'toggleAlertDrawer(false)' : `openRoute('Home')`}" aria-label="${bannerTitle} — ${bannerDetail}">
        <span class="alert-cat-ico">${alertCategoryIconSvg(notice.category_icon || 'flood')}</span>
        <span class="alert-cat-div" aria-hidden="true"></span>
        <span class="alert-activity-banner-txt">
          <strong>${bannerTitle}</strong>
          <span>${bannerDetail}</span>
        </span>
        <span class="alert-activity-chevron" aria-hidden="true">&rsaquo;</span>
      </button>

      <div class="dhh-sensory-pills" role="status">
        <span class="dhh-sensory-pill">&#9889; ${flashOn ? 'STROBE FLASH ON' : 'FLASH OFF'}</span>
        <span class="dhh-sensory-pill">&#128243; ${vibeOn ? 'STRONG HAPTIC PULSE' : 'HAPTIC OFF'}</span>
      </div>

      <div class="echo-alert-body">
        ${topMediaHtml}
        <div class="alert-giant-caption" role="region" aria-label="Live Emergency Captions">
          ${escSvg(actionCaption)}
        </div>
        ${emu.safeNotifiedMsg ? `<div class="green-box">${emu.safeNotifiedMsg}</div>` : ''}
        <div class="alert-3tap-bar">
          <button type="button" class="a3-btn" onclick="handleAlertTileDblClick(event, 'safety_actions')">
            <span class="a3-ico">&#128205;</span>
            <span>Safe Shelters</span>
          </button>
          <button type="button" class="a3-btn safe" onclick="handleAlertTileClick(event, 'i_am_safe')">
            <span class="a3-ico">&#10003;</span>
            <span>I Am Safe</span>
          </button>
          <button type="button" class="a3-btn" onclick="openRoute('sos')">
            <span class="a3-ico">&#128172;</span>
            <span>Text 999 Relay</span>
          </button>
        </div>
        <div class="alert-actions-grid">${tilesHtml}</div>
        <div class="sos-pill-row">
          <button type="button" class="sos-pill-btn" onclick="openRoute('sos')">
            ${sosBroadcastIconSvg()}
            <span>${sosLbl}</span>
          </button>
          <button type="button" class="close-pill-btn" onclick="${opts.showClose ? 'toggleAlertDrawer(false)' : `openRoute('Home')`}">
            ${closeLbl} &#9650;
          </button>
        </div>
      </div>
    </section>
    <button type="button" class="ack-min-btn" style="margin:0.1rem 0.5rem 0.4rem;width:calc(100% - 1rem)" onclick="openAckMinimizeStep1()">
      &#128274; Acknowledge &amp; Minimize Banner (This Device Only)
    </button>
  `;
}

function renderHome() {
  const d = emu.data;
  const leads = d.lead_stories || [];
  const hero = leads[emu.leadIdx] || d.top_stories[0];
  const tslUnavailable = emu.tslFail || !hero || hero.tsl_status !== "DEAF_PANEL_APPROVED";
  const isEmergency = hasVerifiedEmergency();
  const isMinimized = isAlertLocallyMinimized();
  if (!isEmergency) emu.alertDrawerExpanded = false;
  const dim = isFocusDimmed();
  const drawerOpen = isEmergency && !isMinimized && emu.alertDrawerExpanded;

  const bNav = document.getElementById("bottom-nav");
  const pullH = document.getElementById("nav-pull-handle");
  const navDim = dim && !emu.bottomNavRevealed;
  if (bNav) {
    bNav.classList.toggle("dimmed-chrome", navDim);
    bNav.classList.toggle("collapsed-nav", drawerOpen && !emu.bottomNavRevealed);
    bNav.querySelectorAll("button").forEach((b) => { b.disabled = navDim; });
  }
  if (pullH) {
    pullH.classList.toggle("hidden", !drawerOpen);
  }

  const cats = d.categories || [];
  const catsHtml = cats.map((c, idx) => `
    ${idx > 0 ? '<span class="cat-div" aria-hidden="true"></span>' : ''}
    <button type="button" ${dim ? 'disabled tabindex="-1"' : ''} class="cat-tab ${c === emu.selectedCategory ? 'active' : ''}" onclick="selectCat('${c}')">
      ${c === 'Latest' ? '&#9673; ' : ''}${c}
    </button>
  `).join("");

  const activeHero = (emu.heroSideBySide && emu.heroSplitStoryId)
    ? ([...(leads || []), ...(d.top_stories || [])].find((x) => x.story_id === emu.heroSplitStoryId) || hero)
    : hero;
  const activeHeroTslUnavail = !activeHero || emu.tslFail || activeHero.tsl_status !== "DEAF_PANEL_APPROVED";
  const useClassicCornerPip = emu.pipInlayMode === "classic" && emu.signZoomMode !== 2 && !drawerOpen && !emu.heroSideBySide;
  const normalBlurSigner = emu.pipInlayMode === "blur";
  const heroPipHtml = useClassicCornerPip ? `
    <div class="tsl-pip ${emu.signZoomMode === 1 ? 'zoomed' : ''}" style="z-index:4"
      onclick="event.stopPropagation();enterHeroSideBySide('${hero ? hero.story_id : ''}')" title="Tap to expand wide Split-Screen playback">
      ${renderTslPipContent(hero, tslUnavailable, true)}
    </div>
  ` : "";

  const dockedSignerHtml = (hero && emu.signZoomMode === 2 && !drawerOpen && !emu.heroSideBySide) ? `
    <div class="tsl-docked-panel" aria-label="Docked TSL Signing Video">
      <div class="tsl-docked-media">
        ${renderTslPipContent(hero, tslUnavailable, true)}
      </div>
      <div class="tsl-docked-meta">
        <strong>TSL Interpreter Docked Below Video</strong>
        <span>${escSvg(tslUnavailable ? 'Sign feed unavailable — live captions active.' : hero.headline)}</span>
        <button type="button" class="tsl-docked-btn" onclick="openRoute('settings')">Adjust in Settings</button>
      </div>
    </div>
  ` : "";

  const heroLiveAllowed = activeHero && (activeHero.is_breaking || activeHero.is_live_stream);
  // BOTH Normal mode (default accessible) and Expanded Split-Screen have ONLY Subject Video on Left and ONLY Signer on Right.
  // Classic Corner PiP remains opt-in via Settings (emu.pipInlayMode === "classic").
  const useNormalSubjectLeftSignerRight = Boolean(hero && !drawerOpen && !emu.heroSideBySide && !useClassicCornerPip && emu.signZoomMode !== 2);
  const activeHeroCue = getSyncCueForTime(activeHero, 0);
  const heroInitCue = getSyncCueForTime(hero, 0);
  const heroHtml = activeHero ? (emu.heroSideBySide && !drawerOpen ? `
    <div class="hero-slide-wrap">
      <section class="hero-card hero-sbs-active" style="position:relative;z-index:20" aria-label="Wide Split-Screen Accessible Broadcast Playback">
        <div class="sbs-stage-wrap" data-story-id="${escSvg(activeHero.story_id)}">
          <div class="sbs-subject-pane">
            ${renderLayerCMedia(activeHero, true, { forceAutoplay: emu.autoplayMainVideo, mutedAutoplay: true, loopVideo: true })}
            ${heroLiveAllowed ? '<span class="live-badge">&#9679; LIVE</span>' : ''}
            <span class="sbs-pane-tag">Subject Video</span>
            <div class="sbs-cap-slot sbs-cap-wide" data-cap-side="subject">${renderSplitCaptionHtml(activeHero, "subject", activeHeroCue)}</div>
          </div>
          <div class="sbs-signer-pane">
            ${renderTslPipContent(activeHero, activeHeroTslUnavail, true)}
            <span class="sbs-pane-tag signer">${escSvg((activeHero.sync_manifest && activeHero.sync_manifest.sign_language) || 'TSL')} Interpreter</span>
            <div class="sbs-cap-slot sbs-cap-wide" data-cap-side="signer">${renderSplitCaptionHtml(activeHero, "signer", activeHeroCue)}</div>
          </div>
          <button type="button" class="sbs-exit-btn" onclick="event.stopPropagation();exitHeroSideBySide()" aria-label="Exit Wide Split-Screen Mode">&times; Exit Split-Screen</button>
          <div class="sbs-bottom-bar" onclick="openStory('${activeHero.story_id}')">
            <strong class="sbs-bar-title">${escSvg(activeHero.headline)}</strong>
            <span class="sbs-bar-cc">${emu.data.preferences && emu.data.preferences.captions_enabled ? 'CC ON' : 'CC OFF'}</span>
          </div>
        </div>
      </section>
    </div>
  ` : useNormalSubjectLeftSignerRight ? (() => {
    const hSid = hero.story_id;
    const hPaused = Boolean(emu.pausedStreams[hSid]);
    const hCcOn = emu.data?.preferences?.captions_enabled !== false;
    return `
    <div class="hero-slide-wrap">
      <section class="hero-card hero-normal-split hero-calm-v2" style="position:relative;z-index:20" aria-label="Subject Video Left and TSL Signer Right">
        <div class="sbs-stage-wrap normal-split-stage calm-unobstructed-stage" data-story-id="${escSvg(hSid)}">
          <div class="sbs-subject-pane">
            ${renderLayerCMedia(hero, true, { forceAutoplay: emu.autoplayMainVideo, mutedAutoplay: true, loopVideo: true, hideInlineControls: true })}
          </div>
          <div class="sbs-signer-pane ${normalBlurSigner ? 'pip-blurred' : ''}" onclick="event.stopPropagation();enterHeroSideBySide('${hSid}')" title="Tap to expand wide Split-Screen">
            ${renderTslPipContent(hero, tslUnavailable, true)}
          </div>
          <button type="button" class="sbs-launch-pill calm-split-pill" style="display:none" onclick="event.stopPropagation();enterHeroSideBySide('${hSid}')" aria-label="Expand Wide Split-Screen Playback">
            &#8690; Split
          </button>
        </div>
        <div class="hero-calm-deck" onclick="openStory('${hSid}')">
          <div class="hero-calm-meta-row">
            ${heroLiveAllowed ? '<span class="calm-live-tsl-pill">&#9679; LIVE &bull; TSL</span>' : '<span class="calm-live-tsl-pill">TSL SIGNED</span>'}
            <div class="dots-row calm-dots-row" onclick="event.stopPropagation()">
              ${leads.map((_, i) => `<button type="button" class="dot-btn ${i === emu.leadIdx ? 'active' : ''}" onclick="setLead(${i})" aria-label="Lead story ${i + 1}"></button>`).join("")}
            </div>
          </div>
          <h2 class="hero-calm-title">${escSvg(hero.headline)}</h2>
          <p class="hero-calm-sum">${escSvg(hero.summary)}</p>
          <div class="calm-deck-controls" onclick="event.stopPropagation()">
            <button type="button" class="calm-vc-btn calm-vc-play" id="vc-play-${hSid}" onclick="window.vcTogglePlay('${hSid}')" title="Play / Pause" aria-label="Play or Pause">${hPaused ? '<svg viewBox="0 0 24 24" width="18" height="18" fill="currentColor"><path d="M8 5.5v13l10-6.5-10-6.5Z"/></svg>' : '<svg viewBox="0 0 24 24" width="18" height="18" fill="currentColor"><rect x="6.5" y="5.5" width="3.8" height="13" rx="1"/><rect x="13.7" y="5.5" width="3.8" height="13" rx="1"/></svg>'}</button>
            <button type="button" class="calm-vc-btn calm-vc-circ" onclick="window.vcSeekBy('${hSid}',-5)" title="Rewind 5 seconds" aria-label="Rewind 5 seconds">
              <svg viewBox="0 0 24 24" width="21" height="21" fill="none" aria-hidden="true"><path d="M12 4.5a7.5 7.5 0 1 1-5.8 2.8" stroke="currentColor" stroke-width="1.65" stroke-linecap="round"/><path d="M12.5 2.4L9.8 4.6l2.7 2.2" stroke="currentColor" stroke-width="1.65" stroke-linecap="round" stroke-linejoin="round"/><text x="12" y="15.2" text-anchor="middle" fill="currentColor" font-size="6.8" font-weight="700" font-family="Inter,sans-serif">-5</text></svg>
            </button>
            <button type="button" class="calm-vc-btn calm-vc-circ" onclick="window.vcSeekBy('${hSid}',5)" title="Forward 5 seconds" aria-label="Forward 5 seconds">
              <svg viewBox="0 0 24 24" width="21" height="21" fill="none" aria-hidden="true"><path d="M12 4.5a7.5 7.5 0 1 0 5.8 2.8" stroke="currentColor" stroke-width="1.65" stroke-linecap="round"/><path d="M11.5 2.4l2.7 2.2-2.7 2.2" stroke="currentColor" stroke-width="1.65" stroke-linecap="round" stroke-linejoin="round"/><text x="12" y="15.2" text-anchor="middle" fill="currentColor" font-size="6.8" font-weight="700" font-family="Inter,sans-serif">+5</text></svg>
            </button>
            <input type="range" class="calm-vc-scrub" id="vc-scrub-${hSid}" min="0" max="100" value="36" aria-label="Seek video" oninput="window.vcScrubTo('${hSid}',this.value)" />
            <span class="calm-vc-time" id="vc-time-${hSid}" style="display:none">0:00</span>
            <button type="button" class="calm-vc-btn" id="vc-mute-${hSid}" onclick="window.vcToggleMute('${hSid}')" title="Mute / Unmute Audio" aria-label="Mute or Unmute">
              <svg viewBox="0 0 24 24" width="17" height="17" fill="none" aria-hidden="true"><path d="M11 5.5L6.5 9H3.5v6h3l4.5 3.5v-13Z" stroke="currentColor" stroke-width="1.75" stroke-linejoin="round"/><path d="M15.5 8.8a4.5 4.5 0 0 1 0 6.4M18.2 6.2a8.2 8.2 0 0 1 0 11.6" stroke="currentColor" stroke-width="1.75" stroke-linecap="round"/></svg>
            </button>
            <button type="button" class="calm-vc-btn calm-vc-cc ${hCcOn ? 'active' : ''}" id="vc-cc-${hSid}" onclick="setPref('captions_enabled', ${hCcOn ? 'false' : 'true'})" title="Toggle Captions" aria-label="Toggle Captions">CC</button>
            <button type="button" class="calm-vc-btn" onclick="window.vcFullscreen('${hSid}')" title="Fullscreen (Auto-Landscape)" aria-label="Fullscreen">
              <svg viewBox="0 0 24 24" width="17" height="17" fill="none" aria-hidden="true"><path d="M4.5 9V5.5a1 1 0 0 1 1-1H9M15 4.5h3.5a1 1 0 0 1 1 1V9M19.5 15v3.5a1 1 0 0 1-1 1H15M9 19.5H5.5a1 1 0 0 1-1-1V15" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round"/></svg>
            </button>
          </div>
        </div>
      </section>
    </div>
  `;
  })() : `
    <div class="hero-slide-wrap">
      <section class="hero-card ${drawerOpen ? 'slid-up' : ''}" style="position:relative;z-index:20">
        <div class="hero-media">
          ${renderLayerCMedia(hero, !drawerOpen)}
          ${heroLiveAllowed && !drawerOpen ? '<span class="live-badge">&#9679; LIVE</span>' : ''}
          ${heroPipHtml}
          <div class="hero-scrim" style="z-index:4" onclick="${drawerOpen ? 'toggleAlertDrawer(false)' : `openStory('${hero.story_id}')`}">
            ${hero.is_breaking && !drawerOpen ? '<span class="breaking-pill">BREAKING</span>' : ''}
            <h2 class="hero-title" style="${drawerOpen ? 'font-size:0.78rem' : ''}">${escSvg(hero.headline)}</h2>
            <p class="hero-sum">${escSvg(hero.summary)}</p>
            <div class="hero-progress-track" onclick="event.stopPropagation()">
              <div class="dots-row">
                ${leads.map((_, i) => `<button type="button" class="dot-btn ${i === emu.leadIdx ? 'active' : ''}" onclick="setLead(${i})" aria-label="Lead story ${i + 1}"></button>`).join("")}
              </div>
            </div>
          </div>
        </div>
        ${dockedSignerHtml}
      </section>
    </div>
  `) : "";

  let alertHtml = "";
  if (!isEmergency) {
    alertHtml = `
      <div class="calm-standby-bar" role="status" aria-label="No active emergency alerts">
        <span class="calm-dot" aria-hidden="true"></span>
        <span><strong>Network Clear</strong> — No active T&amp;T emergency warnings</span>
      </div>
    `;
  } else if (isMinimized) {
    alertHtml = `
      <div class="minimized-status-strip" role="status" onclick="restoreMinimizedAlert()">
        <span><strong>MINIMIZED LOCAL ONLY</strong> &bull; TIER ${d.active_notice.tier} STILL ACTIVE</span>
        <strong style="color:#facc15">Restore Banner &rsaquo;</strong>
      </div>
    `;
  } else {
    const showAmber = emu.amberOverride !== "hidden";
    const amberSeverity = emu.amberOverride === "advisory" ? "ADVISORY" : "EMERGENCY";
    const amberHtml = showAmber ? `
      <button type="button" class="alert-seg-amber" onclick="openAmberStatus('${amberSeverity}')" aria-label="Caution Status (${amberSeverity})">
        <img class="alert-tri-img" src="${echoUrl('/assets/ic_alert_triangle.png')}" alt="Alert" />
        <span class="alert-amber-lbl">ALERT</span>
      </button>
    ` : "";
    const bannerTitle = String(d.active_notice.title || "Flood Emergency - T3");
    const bannerDetail = String(d.active_notice.region || "Heavy Rainfall - Regions 3, 4, 5");
    const titleSvgSz = bannerTitle.length > 26 ? Math.max(24, Math.floor(40 * 26 / bannerTitle.length)) : 40;
    const detailSvgSz = bannerDetail.length > 36 ? Math.max(18, Math.floor(26 * 36 / bannerDetail.length)) : 26;
    const redHtml = `
      <button type="button" class="alert-seg-red ${showAmber ? '' : 'full-left'}" onclick="toggleAlertDrawer()" aria-expanded="${drawerOpen}" aria-label="Toggle Inclusafe Echo Alert Video Panel">
        <svg class="alert-banner-svg" xmlns="http://www.w3.org/2000/svg" viewBox="0 0 740 100" preserveAspectRatio="xMinYMid meet" role="img" aria-label="${escSvg(bannerTitle)} — ${escSvg(bannerDetail)}">
          <g fill="#FFFFFF" font-family="Arial, Roboto, Helvetica, sans-serif" text-anchor="start">
            <text id="alert-title" x="8" y="43" font-size="${titleSvgSz}" font-weight="800" letter-spacing="-0.55">${escSvg(bannerTitle)}</text>
            <text id="alert-detail" x="8" y="82" font-size="${detailSvgSz}" font-weight="500" letter-spacing="0">${escSvg(bannerDetail)}</text>
          </g>
        </svg>
        <span style="font-size:1.05rem;font-weight:900;flex-shrink:0">${drawerOpen ? '&#9650;' : '&#9660;'}</span>
      </button>
    `;
    alertHtml = `
      <div class="split-alert-wrap" style="position:relative;z-index:20" role="region" aria-label="Active Emergency Alert Banner">
        ${amberHtml}
        ${redHtml}
      </div>
    `;
  }

  const isLand = isLandscapeMode();
  const q = emu.searchQuery.trim().toLowerCase();
  const baseStories = d.top_stories || [];
  const filteredStories = q
    ? baseStories.filter((s) => `${escSvg(s.headline)} ${escSvg(s.summary)} ${s.category_slug}`.toLowerCase().includes(q))
    : baseStories;
  const visibleStories = emu.signZoomMode === 2 ? filteredStories.slice(0, 1) : (emu.signZoomMode === 1 ? filteredStories.slice(0, 2) : filteredStories);
  const collapseTag = emu.signZoomMode === 2 ? "1 Card (Sign Docked)" : (emu.signZoomMode === 1 ? "2 Cards (Zoom)" : "");

  const storiesHtml = visibleStories.map((s) => {
    const stTslUnavail = emu.tslFail || s.tsl_status !== "DEAF_PANEL_APPROVED";
    const isSbs = emu.sideBySideStoryId === s.story_id;
    const pipBlurCls = (!isSbs && emu.pipInlayMode === "blur") ? "pip-blurred" : "";
    if (isSbs) {
      return `
      <article class="story-card ${isLand ? 'land-story-card' : ''} sbs-playing" onclick="event.stopPropagation()" aria-label="Side-by-Side Video Playback: ${escSvg(s.headline)}">
        <div class="sbs-card-toolbar">
          <span class="sbs-card-title">${escSvg(s.headline)}</span>
          <div class="sbs-card-btns">
            ${isLand ? `<button type="button" class="sbs-mini-btn expand" onclick="event.stopPropagation();promoteStoryToHeroSplit('${s.story_id}')" title="Expand to 82% Wide Split-Screen">&#8690; Full Split</button>` : ''}
            <button type="button" class="sbs-mini-btn" onclick="event.stopPropagation();openStory('${s.story_id}')" title="Open full story">Article</button>
            <button type="button" class="sbs-mini-btn close" onclick="event.stopPropagation();toggleStorySideBySide('${s.story_id}')" aria-label="Collapse Side-by-Side playback">&times;</button>
          </div>
        </div>
        <div class="sbs-card-split" data-story-id="${escSvg(s.story_id)}">
          <div class="st-thumb sbs-expanded-subject">
            ${renderLayerCMedia(s, true, { forceAutoplay: true, mutedAutoplay: true, loopVideo: true })}
            <div class="sbs-cap-slot sbs-cap-card" data-cap-side="subject">${renderSplitCaptionHtml(s, "subject", getSyncCueForTime(s, 0))}</div>
          </div>
          <div class="st-pip sbs-expanded-signer">
            ${renderTslPipContent(s, stTslUnavail, true)}
            <div class="sbs-cap-slot sbs-cap-card" data-cap-side="signer">${renderSplitCaptionHtml(s, "signer", getSyncCueForTime(s, 0))}</div>
          </div>
        </div>
      </article>`;
    }
    if (isLand) {
      return `
      <article class="story-card land-story-card" onclick="${dim ? '' : `toggleStorySideBySide('${s.story_id}')`}" title="Tap to expand Side-by-Side Subject + TSL Interpreter Play Mode">
        <div class="st-thumb">
          ${renderLayerCMedia(s, false)}
          ${s.duration_sec ? `<img class="st-play-ico" src="${echoUrl('/assets/ic_video_play.png')}" alt="" /><span class="st-dur">${Math.floor(s.duration_sec / 60)}:${String(s.duration_sec % 60).padStart(2, '0')}</span>` : ''}
          <div class="st-thumb-title-overlay"><h4>${escSvg(s.headline)}</h4></div>
        </div>
        <div class="st-mid">
          <p>${escSvg(s.summary)}</p>
        </div>
        <div class="st-pip ${pipBlurCls}">${renderTslPipContent(s, stTslUnavail, false)}</div>
      </article>`;
    }
    return `
    <article class="story-card story-card-calm" onclick="${dim ? '' : `toggleStorySideBySide('${s.story_id}')`}" title="Tap to expand Side-by-Side Subject + TSL Interpreter Play Mode">
      <div class="sc-media-split">
        <div class="sc-thumb">
          ${renderLayerCMedia(s, false)}
          <span class="sc-tsl-pill">TSL</span>
          ${s.duration_sec ? `<span class="sc-dur-pill">${Math.floor(s.duration_sec / 60)}:${String(s.duration_sec % 60).padStart(2, '0')}</span>` : ''}
        </div>
        <div class="sc-signer ${pipBlurCls}">${renderTslPipContent(s, stTslUnavail, false)}</div>
      </div>
      <div class="sc-body">
        <h4 class="sc-title">${escSvg(s.headline)}</h4>
        <p class="sc-sum">${escSvg(s.summary || '')}</p>
      </div>
    </article>`;
  }).join("");

  const shortcuts = (d.shortcuts || []).filter((s) => s.key !== "echo_alert" || isEmergency);
  const shortLabelMap = {
    echo_alert: "Echo Alert",
    weather: "Weather",
    traffic: "Traffic",
    services: "Utilities",
    community: "Community",
  };
  const renderShortcutBtn = (s) => {
    const isServices = s.key === "services" || s.show_label;
    const iconUrl = echoUrl(s.icon_url || `/assets/icons/${s.key}.svg`);
    const landLabel = shortLabelMap[s.key] || s.label;
    return `
      <button type="button" ${dim ? 'disabled tabindex="-1"' : ''} class="quick-card ${s.highlight === 'ALERT_RED' ? 'red' : ''} ${isServices ? 'has-label' : ''}" onclick="tapShortcut('${s.key}')" aria-label="${escSvg(s.label)}" title="${escSvg(s.label)}">
        ${s.badge_count > 0 && s.key !== 'echo_alert' ? `<span class="quick-badge">${s.badge_count}</span>` : ''}
        <img class="quick-ico" src="${iconUrl}" alt="${escSvg(s.label)}" />
        ${isServices ? `<span class="quick-port-lbl">Utilities</span>` : `<span class="quick-land-lbl">${escSvg(landLabel)}</span>`}
      </button>
    `;
  };
  let shortcutsHtml = "";
  if (isLand) {
    const visibleSc = shortcuts.slice(0, 3);
    const overflowSc = shortcuts.slice(3);
    shortcutsHtml = visibleSc.map(renderShortcutBtn).join("") + (overflowSc.length ? `
      <div class="quick-overflow-wrap">
        <button type="button" ${dim ? 'disabled tabindex="-1"' : ''} class="quick-more-btn" onclick="event.stopPropagation();emu.quickOverflowOpen=!emu.quickOverflowOpen;renderCurrentView();" aria-label="More shortcuts" title="More shortcuts">&#8942;</button>
        ${emu.quickOverflowOpen ? `
          <div class="quick-overflow-menu" onclick="event.stopPropagation()">
            ${overflowSc.map((s) => `
              <button type="button" class="quick-overflow-item" onclick="emu.quickOverflowOpen=false;tapShortcut('${s.key}')">
                <img src="${echoUrl(s.icon_url || `/assets/icons/${s.key}.svg`)}" alt="" />
                <span>${escSvg(shortLabelMap[s.key] || s.label)}</span>
              </button>
            `).join("")}
          </div>
        ` : ''}
      </div>
    ` : "");
  } else {
    shortcutsHtml = shortcuts.map(renderShortcutBtn).join("");
  }

  const allCommunity = d.community_news || [];
  const commTopics = ["All", ...Array.from(new Set(allCommunity.map((c) => c.topic_tag).filter(Boolean)))];
  const filteredCommunity = emu.selectedCommunityTopic === "All"
    ? allCommunity
    : allCommunity.filter((c) => c.topic_tag === emu.selectedCommunityTopic);

  const communityCardsHtml = filteredCommunity.length
    ? filteredCommunity.map((c) => {
        const liked = Boolean(emu.interestedCommunityIds[c.post_id]);
        const mainImg = echoUrl(c.image_url || "/assets/story_trini_nature.jpg");
        const signerImg = echoUrl("/assets/pip_tsl_indo_trini.jpg");
        return `
          <article class="comm-card comm-card-calm" onclick="${dim ? '' : `openCommunityPost('${c.post_id}')`}">
            <div class="comm-split-thumb comm-calm-media">
              <div class="comm-split-main">
                <img src="${mainImg}" alt="${escSvg(c.image_alt_text || c.title)}" />
                <span class="sc-tsl-pill">${escSvg(c.topic_tag)}</span>
              </div>
              <div class="comm-split-signer">
                <img src="${signerImg}" alt="TSL Signer" />
                <span class="tsl-chip">TSL</span>
              </div>
            </div>
            <div class="comm-calm-body">
              <div class="comm-meta-row">
                <span class="comm-parish-pill">&#128205; ${escSvg(c.parish)}</span>
                ${c.event_when ? `<span class="comm-when">${escSvg(c.event_when)}</span>` : ''}
              </div>
              <h4 class="comm-calm-title">${escSvg(c.title)}</h4>
              <p class="comm-summary-line">${escSvg(c.summary)}</p>
              <div class="comm-foot">
                <div style="min-width:0;flex:1">
                  <div class="comm-contributor">${escSvg(c.contributor_name)} &middot; ${escSvg(c.contributor_role || 'Community')}</div>
                  ${c.accessibility_note ? `<span class="comm-a11y-badge">&#9855; ${escSvg(c.accessibility_note)}</span>` : ''}
                </div>
                <button type="button" ${dim ? 'disabled tabindex="-1"' : ''} class="comm-interest-btn ${liked ? 'liked' : ''}"
                  onclick="event.stopPropagation();toggleCommunityInterest('${c.post_id}')"
                  aria-label="Mark interested in ${escSvg(c.title)}">
                  ${liked ? '&#9733;' : '&#9734;'} ${c.interested_count || 0}
                </button>
              </div>
            </div>
          </article>
        `;
      }).join("")
    : `<p class="dev-muted" style="font-size:0.74rem;margin:0.35rem 0">No community notes in this topic yet.</p>`;

  const communitySectionHtml = `
    <section class="community-section" id="community-news-section" aria-label="Community News — Local Interest">
      <div class="comm-sec-head">
        <div class="comm-sec-title-wrap">
          <h3 class="comm-sec-title">Community News</h3>
        </div>
        <button type="button" ${dim ? 'disabled tabindex="-1"' : ''} class="comm-share-btn" aria-label="Share a community note" title="Share a community note" onclick="openCommunityComposer()"><svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true" focusable="false" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="18" cy="5" r="3"/><circle cx="6" cy="12" r="3"/><circle cx="18" cy="19" r="3"/><line x1="8.6" y1="13.5" x2="15.4" y2="17.5"/><line x1="15.4" y1="6.5" x2="8.6" y2="10.5"/></svg></button>
      </div>
      <div class="comm-filter-row" role="tablist" aria-label="Community topics">
        ${commTopics.map((t) => `
          <button type="button" ${dim ? 'disabled tabindex="-1"' : ''} class="comm-filter-pill ${emu.selectedCommunityTopic === t ? 'active' : ''}"
            onclick="selectCommunityTopic('${escSvg(t)}')">${escSvg(t)}</button>
        `).join("")}
      </div>
      <div class="comm-list">${communityCardsHtml}</div>
    </section>
  `;

  if (drawerOpen) {
    return `
      ${renderMasthead()}
      ${emu.offline ? `<div class="amber-box" style="margin:0.4rem">CACHED AS OF ${d.server_now_utc} — OFFLINE: CANNOT VERIFY IF CANCELED</div>` : ''}
      ${renderEchoAlertScreenActivity(d, { showClose: true })}
    `;
  }

  const showHeader = !isLand || emu.compactHeaderMode || emu.headerDrawerVisible;
  const searchInputHtml = `
    <div class="land-search-box" onclick="event.stopPropagation()">
      <span class="land-search-ico" aria-hidden="true">&#128269;</span>
      <input id="land-search-input" type="search" value="${escSvg(emu.searchQuery)}" placeholder="Search T&amp;T news &amp; alerts..."
        oninput="onLandscapeSearchInput(this.value)" aria-label="Search news and alerts" />
      ${(emu.searchQuery || (isLand && emu.compactHeaderMode && emu.searchExpanded)) ? `<button type="button" class="land-search-clr" onclick="clearLandscapeSearch()">&times;</button>` : ''}
    </div>
  `;
  const compactSearchToggleBtn = (isLand && emu.compactHeaderMode) ? `
    <button type="button" class="land-search-toggle-btn ${emu.searchExpanded ? 'active' : ''}" onclick="event.stopPropagation();toggleLandscapeSearch()" aria-label="Toggle Search Bar" title="Search">&#128269;</button>
  ` : "";

  const topChromeHtml = showHeader ? `
    <div class="home-top-chrome ${isLand && !emu.compactHeaderMode ? 'drawer-header-mode' : ''}">
      ${renderMasthead()}
      ${(isLand && emu.compactHeaderMode && emu.searchExpanded)
        ? searchInputHtml
        : (isLand && !emu.compactHeaderMode)
          ? `${searchInputHtml}<div class="nav-carousel ${dim ? 'dimmed-chrome' : ''}" ${dim ? 'aria-hidden="true"' : ''} aria-label="Editorial Categories">${catsHtml}</div>`
          : `<div class="nav-carousel ${dim ? 'dimmed-chrome' : ''}" ${dim ? 'aria-hidden="true"' : ''} aria-label="Editorial Categories">${catsHtml}</div>`}
    </div>
  ` : `
    <button type="button" class="land-header-reveal-strip" onclick="revealLandscapeHeader()" aria-label="Show Header and Search">
      <span class="land-header-reveal-pill"></span>
      <span>Show Header &amp; Search &#9662;</span>
    </button>
  `;

  const topExp = emu.expandedRightSection === "top_stories";
  const commExp = emu.expandedRightSection === "community";
  const collapsedTopDockHtml = isLand ? `
    <div class="rp-collapsed-dock" aria-label="Collapsed Sections">
      ${!topExp ? `
        <button type="button" ${dim ? 'disabled tabindex="-1"' : ''} class="rp-sec-bar sombre" onclick="toggleRightPanelSection('top_stories')" aria-expanded="false">
          <span class="rp-sec-left"><span class="rp-chev">&#9656;</span><span class="rp-sec-name">Top Stories</span></span>
          <span class="rp-sec-meta">${visibleStories.length} stories &middot; Expand</span>
        </button>
      ` : ''}
      ${!commExp ? `
        <button type="button" ${dim ? 'disabled tabindex="-1"' : ''} class="rp-sec-bar sombre comm-sombre" onclick="toggleRightPanelSection('community')" aria-expanded="false">
          <span class="rp-sec-left"><span class="rp-chev">&#9656;</span><span class="rp-sec-name">Community News</span></span>
          <span class="rp-sec-meta">${allCommunity.length} local notes &middot; Expand</span>
        </button>
      ` : ''}
    </div>
  ` : "";

  const landscapeRightPanelHtml = `
    ${collapsedTopDockHtml}
    ${topExp ? `
      <div class="rp-expanded-panel top-active">
        <div class="rp-sec-bar highlighted top-hl">
          <button type="button" class="rp-sec-toggle-btn" onclick="toggleRightPanelSection('top_stories')" aria-expanded="true">
            <span class="rp-hl-dot"></span>
            <h2 class="top-stories-title">Top Stories</h2>
            <span class="rp-chev-open">&#9662;</span>
          </button>
          <button type="button" class="rp-see-all-btn" onclick="event.stopPropagation();window.toggleAllStories()">${emu.showAllStories ? 'Compact &lsaquo;' : 'See All &rsaquo;'}</button>
        </div>
        <div class="rp-scroll-body" id="home-stage-feed">
          <div class="stories-list-wrap" aria-label="Top Stories List">
            ${storiesHtml}
          </div>
        </div>
      </div>
    ` : ''}
    ${commExp ? `
      <div class="rp-expanded-panel comm-active">
        <div class="rp-sec-bar highlighted comm-hl">
          <button type="button" class="rp-sec-toggle-btn" onclick="toggleRightPanelSection('community')" aria-expanded="true">
            <span class="rp-hl-dot comm"></span>
            <h2 class="top-stories-title comm-hl-title">Community News</h2>
            <span class="rp-chev-open">&#9662;</span>
          </button>
          <button type="button" ${dim ? 'disabled tabindex="-1"' : ''} class="comm-share-btn" aria-label="Share a community note" title="Share a community note" onclick="openCommunityComposer()"><svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true" focusable="false" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="18" cy="5" r="3"/><circle cx="6" cy="12" r="3"/><circle cx="18" cy="19" r="3"/><line x1="8.6" y1="13.5" x2="15.4" y2="17.5"/><line x1="15.4" y1="6.5" x2="8.6" y2="10.5"/></svg></button>
        </div>
        <div class="rp-scroll-body" id="home-stage-feed">
          <div class="comm-filter-row" role="tablist" aria-label="Community topics" style="padding:0.2rem 0.1rem 0.28rem">
            ${commTopics.map((t) => `
              <button type="button" ${dim ? 'disabled tabindex="-1"' : ''} class="comm-filter-pill ${emu.selectedCommunityTopic === t ? 'active' : ''}"
                onclick="selectCommunityTopic('${escSvg(t)}')">${escSvg(t)}</button>
            `).join("")}
          </div>
          <div class="comm-list">${communityCardsHtml}</div>
        </div>
      </div>
    ` : ''}
  `;

  const heroSplitExpanded = isLand && emu.heroSideBySide && !drawerOpen;
  const storySplitExpanded = isLand && Boolean(emu.sideBySideStoryId) && !emu.heroSideBySide && !drawerOpen;
  const stageSplitCls = heroSplitExpanded ? "hero-split-expanded" : (storySplitExpanded ? "story-split-expanded" : "");

  const compactRailHtml = heroSplitExpanded ? `
    <div class="rp-compact-rail" aria-label="Compact Stories Rail">
      <button type="button" class="rp-rail-restore-btn" onclick="exitHeroSideBySide()" title="Restore normal 2-panel layout">&#9666; Stories</button>
      <button type="button" class="rp-rail-comm-btn" onclick="emu.heroSideBySide=false;emu.heroSplitStoryId=null;emu.expandedRightSection='community';renderCurrentView();" title="Open Community News">Community (${allCommunity.length})</button>
      <div class="rp-rail-list">
        ${visibleStories.map((s) => {
          const isCur = activeHero && activeHero.story_id === s.story_id;
          return `
            <button type="button" class="rp-rail-item ${isCur ? 'active' : ''}" onclick="enterHeroSideBySide('${s.story_id}')" title="${escSvg(s.headline)}">
              <img class="rp-rail-thumb" src="${echoUrl(s.image_url)}" alt="${escSvg(s.headline)}" />
              <div class="rp-rail-title-ov"><span>${escSvg(s.headline)}</span></div>
            </button>
          `;
        }).join("")}
      </div>
    </div>
  ` : "";

  return `
    <div class="home-screen-shell">
      ${topChromeHtml}
      <div class="home-scroll-body" id="home-scroll-body" onmousedown="onStagePointerInteract()">
        ${emu.offline ? `<div class="amber-box" style="margin:0.4rem">CACHED AS OF ${d.server_now_utc} — OFFLINE: CANNOT VERIFY IF CANCELED</div>` : ''}
        <div class="home-stage-grid ${stageSplitCls}">
          <div class="home-stage-hero">
            ${heroHtml}
          </div>
          <div class="home-stage-feed ${isLand ? 'rp-accordion-shell' : ''} ${heroSplitExpanded ? 'compact-rail-mode' : ''} ${dim ? 'dimmed-chrome' : ''}" ${isLand ? '' : 'id="home-stage-feed"'} ${dim ? 'aria-hidden="true"' : ''}>
            ${heroSplitExpanded ? compactRailHtml : isLand ? landscapeRightPanelHtml : `
              <button type="button" class="calm-listener-pill ${ambientState.activeAlert ? 'alert-active' : ''}" onclick="emu.currentView='listener'; renderCurrentView();" aria-label="Open Ambient Sound Listener">
                <span class="calm-wave-ico" aria-hidden="true">
                  <svg viewBox="0 0 24 24" width="16" height="16" fill="none"><path d="M4 12v0M8 8v8M12 5v14M16 9v6M20 12v0" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"/></svg>
                </span>
                <span class="calm-listener-txt"><strong>Ambient Sound Listener</strong> &bull; ${ambientState.activeAlert ? escSvg(ambientState.activeAlert.label) : (ambientState.listening ? 'Listening Live' : 'Quiet')}</span>
                <span class="calm-listener-chev" aria-hidden="true">&rsaquo;</span>
              </button>
              <div class="sec-head top-stories-head">
                <h2 class="top-stories-title">Top Stories ${collapseTag ? `<small style="color:var(--cyan);font-size:0.65rem;font-weight:700">• ${collapseTag}</small>` : ''}</h2>
                <div class="sec-head-actions">
                  <button type="button" class="rp-see-all-btn" onclick="event.stopPropagation();window.toggleAllStories()">${emu.showAllStories ? 'Compact &lsaquo;' : 'See All &rsaquo;'}</button>
                </div>
              </div>
              <div class="${emu.storiesHorizontal ? `stories-swipe-track ${emu.signZoomMode > 0 ? 'collapsed-single' : ''}` : 'stories-list-wrap'}" aria-label="Top Stories List">
                ${storiesHtml}
              </div>
              ${communitySectionHtml}
            `}
          </div>
        </div>
      </div>
      ${emu.alertsTrayOpen ? `<div class="land-tray-scrim" onclick="dismissLandscapeAlertsTray()" aria-hidden="true"></div>` : ''}
      <div class="home-bottom-dock land-tray-closed" hidden aria-hidden="true"></div>
    </div>
  `;
}

// Alerts tab = the former 5-screen hub overview, grouped by category.
// Weather icon follows weather type; yellow "!" marks entries that need attention.
const AX_ENTRIES = [
  { category: "weather", title: "Weather Briefing (TSL)", subtitle: "Heavy Rainfall • Regions 3, 4, 5", badge: "TSL BRIEF", badgeColor: "#0284C7", scene: "/assets/alerts/ah_situation_bg.jpg", signer: "/assets/alerts/ah_weather_tsl_presenter.jpg", icon: "rain", warn: true, hoursAgo: 0.7, learn: "alerts-learn-weather" },
  { category: "weather", title: "Strong Winds Advisory (TSL)", subtitle: "East winds 18 km/h • Gulf of Paria", badge: "ADVISORY", badgeColor: "#D97706", scene: "/assets/alerts/ah_situation_bg.jpg", signer: "/assets/tsl_signer_sim.jpg", icon: "wind", warn: true, hoursAgo: 3, learn: "alerts-learn-weather" },
  { category: "traffic", title: "Road Closures & Detours (TSL)", subtitle: "Southern Main Rd • La Brea By-Pass", badge: "CONFIRMED", badgeColor: "#DC2626", scene: "/assets/alerts/ah_comm_tree.jpg", signer: "/assets/tsl_signer_sim.jpg", icon: "traffic", warn: true, hoursAgo: 2, learn: "alerts-learn-traffic" },
  { category: "utilities", title: "Utilities Status (TSL)", subtitle: "Electricity Restored • Water Low Pressure", badge: "VERIFIED", badgeColor: "#059669", scene: "/assets/story_studio_anchor.jpg", signer: "/assets/pip_tsl_indo_trini.jpg", icon: "utilities", warn: false, hoursAgo: 5, learn: "alerts-learn-utilities" },
  { category: "community", title: "Community Local Reports (TSL)", subtitle: "Belle Vue Rd • Recreation Ground", badge: "COMMUNITY", badgeColor: "#2563EB", scene: "/assets/alerts/ah_comm_flood.jpg", signer: "/assets/tsl_signer_sim.jpg", icon: "community", warn: false, hoursAgo: 0.25, learn: null },
];
const ALERTS_CALM_CARDS = [
  { id: "c1", category: "Weather", sev: "ADVISORY", time: "18m ago", title: "San Fernando: Coastal High Tide Advisory", sub: "Point Fortin & Siparia · Watch TSL Briefing ›", tone: "amber", learn: "alerts-learn-weather" },
  { id: "c2", category: "Roads", sev: "WATCH", time: "42m ago", title: "Southern Main Road: Scheduled Utility Works", sub: "Diversion via Vance River bypass · TSL ›", tone: "sky", learn: "alerts-learn-traffic" },
  { id: "c3", category: "Utilities", sev: "INFO", time: "2h ago", title: "Siparia District: Afternoon Heavy Showers", sub: "WASA & T&TEC crews standing by · TSL ›", tone: "teal", learn: "alerts-learn-utilities" }
];
function renderAlertsScreenA() {
  const d = emu.data || {};
  const n = d.active_notice;
  const showNotice = Boolean(n && emu.emergencyActive);
  const cat = emu.alertsCatFilter || "All";
  const advId = emu.selectedAdvisoryId || null;

  if (advId) {
    const adv = ALERTS_CALM_CARDS.find((x) => x.id === advId) || ALERTS_CALM_CARDS[0];
    return `
      <div class="alerts-pwa-wrap">
        <header class="adv-detail-hdr">
          <button type="button" class="adv-back-btn" onclick="emu.selectedAdvisoryId=null;renderCurrentView();" aria-label="Back to Alerts">
            <svg viewBox="0 0 24 24" width="20" height="20" fill="none"><path d="M15 18l-6-6 6-6" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"/></svg>
          </button>
          <span class="adv-hdr-title">${escSvg(adv.category)} Advisory</span>
          <span class="adv-sev-pill">${escSvg(adv.sev)}</span>
        </header>
        <div class="adv-split-video">
          <div class="adv-vid-half"><img src="${echoUrl('/assets/hero_flood.jpg')}" alt="Advisory scene" /></div>
          <div class="adv-vid-half"><img src="${echoUrl('/assets/pip_tsl_indo_trini.jpg')}" alt="TSL interpreter" /></div>
        </div>
        <div class="adv-prep-card">
          <h3>Preparedness Actions (TSL)</h3>
          <label class="adv-chk"><input type="checkbox" checked /><span>Move vehicles from low-lying drains</span></label>
          <label class="adv-chk"><input type="checkbox" checked /><span>Keep power bank &amp; flashlight charged</span></label>
          <label class="adv-chk"><input type="checkbox" /><span>Share 'I Am Ready' status with Family Circle</span></label>
        </div>
        <div class="adv-tools-title">Quick Safety Tools</div>
        <div class="adv-tools-grid">
          <button type="button" class="adv-tool-tile amber" onclick="emu.currentTab='sos';emu.selectedAdvisoryId=null;renderCurrentView();">
            <svg viewBox="0 0 24 24" width="20" height="20" fill="none"><path d="M4 6.5A2.5 2.5 0 0 1 6.5 4h11A2.5 2.5 0 0 1 20 6.5v8A2.5 2.5 0 0 1 17.5 17H9l-4.5 3v-3.2A2.5 2.5 0 0 1 4 14.5v-8Z" stroke="#FBBF24" stroke-width="1.75" stroke-linejoin="round"/></svg>
            <strong>Text 999 Relay</strong><small>Silent two-way SOS ready</small>
          </button>
          <button type="button" class="adv-tool-tile teal" onclick="if(navigator.vibrate)navigator.vibrate([180,80,180]);alert('10s Haptic Alert Pattern Active');">
            <svg viewBox="0 0 24 24" width="20" height="20" fill="none"><circle cx="12" cy="12" r="2.2" fill="#2DD4BF"/><path d="M7.8 7.8a6 6 0 0 0 0 8.4M16.2 7.8a6 6 0 0 1 0 8.4M4.8 4.8a10 10 0 0 0 0 14.4M19.2 4.8a10 10 0 0 1 0 14.4" stroke="#2DD4BF" stroke-width="1.75" stroke-linecap="round"/></svg>
            <strong>Run 10s Haptic Drill</strong><small>Feel alert vibration pattern</small>
          </button>
        </div>
      </div>`;
  }

  const cards = ALERTS_CALM_CARDS.filter((c) => cat === "All" || c.category === cat);
  return `
    <div class="alerts-pwa-wrap">
      <header class="alerts-pwa-hdr">
        <span class="alerts-pwa-title">Alerts</span>
        <div class="alerts-pwa-right">
          <span class="alerts-loc-pill"><span class="calm-dot"></span>South Trinidad &#9662;</span>
          <button type="button" class="alerts-avatar-btn" onclick="emu.currentView='settings';renderCurrentView();" aria-label="Profile">
            <svg viewBox="0 0 24 24" width="16" height="16" fill="none"><circle cx="12" cy="8.5" r="3.2" stroke="currentColor" stroke-width="1.75"/><path d="M5.5 19.5c1.2-2.8 3.6-4.2 6.5-4.2s5.3 1.4 6.5 4.2" stroke="currentColor" stroke-width="1.75" stroke-linecap="round"/></svg>
          </button>
        </div>
      </header>
      <section class="ready-hero-card">
        <div class="ready-pill-row">
          <span class="ready-net-pill"><span class="calm-dot"></span>NETWORK CLEAR &middot; MONITORING</span>
          <span class="ready-agency">TTMS &middot; ODPM</span>
        </div>
        <h2>You Are Ready</h2>
        <p>All safety relays and acoustic monitors are active.</p>
        <div class="ready-chips">
          <button type="button" class="ready-chip teal" onclick="emu.currentTab='sos';renderCurrentView();">999 Text Relay &middot; <strong>Online</strong></button>
          <button type="button" class="ready-chip sky" onclick="emu.currentView='settings';renderCurrentView();">Family Circle &middot; <strong>3 Ready</strong></button>
          <button type="button" class="ready-chip amber" onclick="if(navigator.vibrate)navigator.vibrate(140);">Haptics &middot; <strong>Armed</strong></button>
        </div>
      </section>
      <div class="echo-sentinel-bar" onclick="emu.currentView='listener';renderCurrentView();">
        <svg viewBox="0 0 24 24" width="19" height="19" fill="none"><path d="M4 12v0M8 8v8M12 5v14M16 9v6M20 12v0" stroke="#5EEAD4" stroke-width="2" stroke-linecap="round"/></svg>
        <span class="echo-sentinel-txt">Echo Sound Listener <span>&middot; Quiet</span></span>
        <span class="echo-test-pill">Test</span>
      </div>
      <div class="alerts-cat-row">
        ${["All", "Weather", "Roads", "Utilities"].map((c) => `
          <button type="button" class="alerts-cat-pill ${cat === c ? 'active' : ''}" onclick="emu.alertsCatFilter='${c}';renderCurrentView();">${c}</button>
        `).join("")}
      </div>
      ${showNotice ? `
        <button type="button" class="ax-alert" onclick="emu.axPanelOpen=!emu.axPanelOpen;renderCurrentView();">
          <img src="${echoUrl('/assets/alerts/ah_ico_warning_tri.png')}" alt="Alert" />
          <span class="ax-alert-txt"><strong>${escSvg(n.title)}</strong><em>${escSvg(n.region)}</em></span>
        </button>
        ${emu.axPanelOpen ? renderEchoAlertScreenActivity(d, { showClose: false }) : ''}` : ''}
      <div class="alerts-cards-stack">
        ${cards.map((c) => `
          <article class="salted-adv-card tone-${c.tone}" onclick="emu.selectedAdvisoryId='${c.id}';renderCurrentView();">
            <div class="salted-adv-bar"></div>
            <div class="salted-adv-body">
              <div class="salted-adv-meta">
                <span>${escSvg(c.category.toUpperCase())} &middot; ${escSvg(c.sev)} &middot; ${escSvg(c.time)}</span>
                <span class="salted-tsl-tag">TSL</span>
              </div>
              <h4>${escSvg(c.title)}</h4>
              <p>${escSvg(c.sub)}</p>
            </div>
          </article>
        `).join("")}
      </div>
    </div>
  `;
}

function renderSosScreenB() {
  return `
    ${renderMasthead()}
    <div class="sub-pad">
      <div class="amber-box">DEMO SOS CHECK-IN (Not connected to live 999 dispatch)</div>
      <div id="emu-sos-banner" class="${emu.sosResult ? 'amber-box' : 'story-card'}" style="display:block">
        ${emu.sosResult ? `${emu.sosResult.disclaimer}` : 'DRAFT — NOT YET SENT (Call/SMS 999 directly in a real emergency)'}
      </div>
      <label>Landmark / Parish <input id="sos-landmark" value="Arima Main Rd, Upper Floor" style="width:100%;padding:0.45rem;margin-top:4px;background:#0f172a;color:#fff;border:1px solid #475569;border-radius:6px"/></label>
      <label class="chk"><input type="checkbox" id="sos-fam" checked/> Notify Trusted Family Circle</label>
      <button type="button" class="btn-full" onclick="sendSimSos()">Tap to Send SOS Check-In</button>
    </div>
  `;
}

function renderWatch() {
  const bNav = document.getElementById("bottom-nav");
  if (bNav) bNav.classList.remove("dimmed-chrome");
  const vids = (emu.data.top_stories || []).filter((s) => s.duration_sec > 0 || s.video_clip_url || s.is_live);
  return `
    ${renderMasthead()}
    <div class="sub-pad">
      <h2 style="margin:0;font-size:1rem">Watch — Signed TSL Video Feed</h2>
      ${vids.map((s) => `
        <div class="hero-card" style="margin:0">
          <div class="hero-media">
            ${renderLayerCMedia(s, true)}
            ${(s.is_breaking || s.is_live_stream) ? '<span class="live-badge">&#9679; LIVE</span>' : ''}
            <div class="tsl-pip">${renderTslPipContent(s, emu.tslFail || s.tsl_status !== "DEAF_PANEL_APPROVED", false)}</div>
            <div class="hero-scrim" style="z-index:4" onclick="openStory('${s.story_id}')"><h3 class="hero-title">${escSvg(s.headline)}</h3></div>
          </div>
        </div>
      `).join("")}
    </div>
  `;
}

window.openStory = async (storyId) => {
  emu.autoplayHold = false;
  const res = await fetch(echoUrl(`/v1/wrapper/stories/${storyId}`));
  const s = await res.json();
  // Respect user autoplay preference in Settings, keeping non-breaking stories free of LIVE badge
  if (s.video_clip_url) {
    emu.playingStreams[storyId] = Boolean(emu.autoplayMainVideo);
    emu.pausedStreams[storyId] = false;
  }
  emu.currentView = "story_detail";
  const vp = document.getElementById("app-viewport");
  if (vp) vp.classList.remove("home-docked-mode");
  const bNav = document.getElementById("bottom-nav");
  if (bNav) bNav.classList.remove("dimmed-chrome");
  if (typeof window.renderDualFeedStoryView === "function") {
    await window.renderDualFeedStoryView(s);
    return;
  }
  const isSaved = (emu.data.saved_ids || []).includes(storyId);
  const tslUnavail = emu.tslFail || s.tsl_status !== "DEAF_PANEL_APPROVED";
  const showLive = Boolean(s.is_live_stream);
  vp.innerHTML = `
    ${renderMasthead()}
    <div class="sub-pad">
      <div style="display:flex;justify-content:space-between;gap:0.35rem;flex-wrap:wrap">
        <button type="button" class="cat-tab active" style="background:#1e3a56" onclick="openRoute('Home')">&larr; Back</button>
        <a class="cat-tab active" style="background:linear-gradient(90deg,#0284c7,#7c3aed);text-decoration:none;color:#fff" href="${echoUrl(`/p2.html?story=${encodeURIComponent(storyId)}`)}">&#127891; Study this story</a>
        <button type="button" class="cat-tab active" style="background:#0284c7" onclick="toggleSave('${storyId}', ${isSaved})">${isSaved ? 'Saved &#10003;' : 'Save Story'}</button>
      </div>
      <div class="hero-media" style="border-radius:10px;overflow:hidden">
        ${renderLayerCMedia(s, true)}
        ${showLive ? '<span class="live-badge">&#9679; LIVE</span>' : ''}
        ${emu.signZoomMode === 2 ? '' : `<div class="tsl-pip ${emu.signZoomMode === 1 ? 'zoomed' : ''}" style="z-index:4">${renderTslPipContent(s, tslUnavail, true)}</div>`}
      </div>
      ${emu.signZoomMode === 2 ? `
        <div class="tsl-docked-panel" style="border-radius:10px">
          <div class="tsl-docked-media">${renderTslPipContent(s, tslUnavail, true)}</div>
          <div class="tsl-docked-meta">
            <strong>TSL Interpreter Docked Below Video</strong>
            <span>Protected inline stream — context-menu download disabled</span>
          </div>
        </div>` : ''}
      <h2 style="margin:0.35rem 0">${escSvg(s.headline)}</h2>
      <div class="amber-box" style="background:#0b2239;border-color:var(--cyan)">${emu.data.preferences && emu.data.preferences.captions_enabled ? 'Synced WebVTT Captions ON (High Contrast)' : 'Captions OFF — Tap Settings to enable'}</div>
      <p style="white-space:pre-line;font-size:0.86rem">${escSvg(s.body_markdown)}</p>
    </div>
  `;
};

window.toggleAvatarMenu = (e) => {
  e.stopPropagation();
  emu.avatarOpen = !emu.avatarOpen;
  renderCurrentView();
};
window.toggleAlertDrawer = (forceVal = null) => {
  emu.alertsTrayOpen = false;
  emu.quickOverflowOpen = false;
  emu.alertDrawerExpanded = forceVal !== null ? Boolean(forceVal) : !emu.alertDrawerExpanded;
  if (emu.alertDrawerExpanded) {
    emu.bottomNavRevealed = false;
    emu.alertPanelPaused = false;
  } else {
    emu.previewActionId = null;
    emu.bottomNavRevealed = false;
  }
  renderCurrentView();
};

window.toggleLandscapeSearch = () => {
  emu.searchExpanded = !emu.searchExpanded;
  renderCurrentView();
  if (emu.searchExpanded) {
    setTimeout(() => { document.getElementById("land-search-input")?.focus(); }, 20);
  }
};
window.onLandscapeSearchInput = (val) => {
  emu.searchQuery = val;
  scheduleHeaderAutoHide();
  renderCurrentView();
  const inp = document.getElementById("land-search-input");
  if (inp) {
    inp.focus();
    inp.setSelectionRange(val.length, val.length);
  }
};
window.clearLandscapeSearch = () => {
  emu.searchQuery = "";
  emu.searchExpanded = false;
  renderCurrentView();
};
window.revealLandscapeHeader = () => {
  emu.headerDrawerVisible = true;
  scheduleHeaderAutoHide();
  renderCurrentView();
};
window.dismissLandscapeAlertsTray = () => {
  emu.alertsTrayOpen = false;
  emu.quickOverflowOpen = false;
  emu.landscapeNavVisible = false;
  renderCurrentView();
};
window.onStagePointerInteract = () => {
  if (!isLandscapeMode()) return;
  let changed = false;
  if (emu.searchExpanded && emu.compactHeaderMode) {
    emu.searchExpanded = false;
    changed = true;
  }
  if (emu.quickOverflowOpen) {
    emu.quickOverflowOpen = false;
    changed = true;
  }
  if (emu.landscapeNavVisible && !emu.alertsTrayOpen) {
    emu.landscapeNavVisible = false;
    syncLandscapeChrome();
  }
  if (changed) renderCurrentView();
};
window.setCompactHeaderMode = (v) => {
  emu.compactHeaderMode = Boolean(v);
  emu.headerDrawerVisible = true;
  scheduleHeaderAutoHide();
  renderCurrentView();
};
window.setFullLandscapeNav = (v) => {
  emu.fullLandscapeNav = Boolean(v);
  syncLandscapeChrome();
  renderCurrentView();
};
window.toggleRightPanelSection = (sec) => {
  if (isFocusDimmed()) return;
  emu.expandedRightSection = (emu.expandedRightSection === sec) ? "none" : sec;
  renderCurrentView();
};
window.setDefaultRightSection = (sec) => {
  emu.defaultRightSection = sec;
  emu.expandedRightSection = sec;
  renderCurrentView();
};
window.setPipInlayMode = (mode) => {
  emu.pipInlayMode = mode;
  renderCurrentView();
};
window.setSignerCaptionMode = (mode) => {
  emu.signerCaptionMode = mode;
  renderCurrentView();
};
window.toggleStorySideBySide = (sid) => {
  if (isFocusDimmed()) return;
  if (emu.sideBySideStoryId === sid) {
    emu.sideBySideStoryId = null;
    emu.playingStreams[sid] = false;
  } else {
    emu.heroSideBySide = false;
    emu.heroSplitStoryId = null;
    emu.sideBySideStoryId = sid;
    emu.playingStreams[sid] = true;
    emu.pausedStreams[sid] = false;
  }
  renderCurrentView();
};
window.enterHeroSideBySide = (sid) => {
  emu.sideBySideStoryId = null;
  emu.heroSideBySide = true;
  if (sid) {
    emu.heroSplitStoryId = sid;
    emu.playingStreams[sid] = true;
    emu.pausedStreams[sid] = false;
  }
  renderCurrentView();
};
window.promoteStoryToHeroSplit = (sid) => {
  window.enterHeroSideBySide(sid);
};
window.exitHeroSideBySide = () => {
  emu.heroSideBySide = false;
  emu.heroSplitStoryId = null;
  renderCurrentView();
};

let _tilePressTimer = null;
let _tileLongFired = false;
let _tileClickTimer = null;
window.startTilePress = (id) => {
  _tileLongFired = false;
  clearTimeout(_tilePressTimer);
  _tilePressTimer = setTimeout(() => {
    _tileLongFired = true;
    emu.previewActionId = (emu.previewActionId === id ? null : id);
    renderCurrentView();
  }, 450);
};
window.endTilePress = () => clearTimeout(_tilePressTimer);
window.cancelTilePress = () => clearTimeout(_tilePressTimer);
window.handleAlertTileClick = (e, id) => {
  e.stopPropagation();
  if (_tileLongFired) return;
  clearTimeout(_tileClickTimer);
  _tileClickTimer = setTimeout(() => {
    // Single tap: toggle preview clip inside button (stops preview if already playing)
    emu.previewActionId = (emu.previewActionId === id ? null : id);
    renderCurrentView();
  }, 240);
};
window.handleAlertTileDblClick = (e, id) => {
  e.stopPropagation();
  clearTimeout(_tileClickTimer);
  clearTimeout(_tilePressTimer);
  // Double tap (whether dressing visible or preview playing): promote video into main Inclusafe Echo Alert panel
  emu.previewActionId = null;
  emu.panelActionId = id;
  emu.alertPanelPaused = false;
  emu.safeNotifiedMsg = (id === "i_am_safe") ? "SIMULATED CHECK-IN: Trusted Family Circle marked I AM SAFE (consent verified)." : null;
  renderCurrentView();
};

window.toggleAlertPanelPause = (e) => {
  if (e) e.stopPropagation();
  const v = document.getElementById("alert-panel-vid");
  if (!v) return;
  if (v.paused) {
    v.play().catch(() => {});
    emu.alertPanelPaused = false;
  } else {
    v.pause();
    emu.alertPanelPaused = true;
  }
  renderCurrentView();
};

window.startPlayStream = (sid) => {
  emu.playingStreams[sid] = true;
  emu.pausedStreams[sid] = false;
  const leads = (emu.data && emu.data.lead_stories) || [];
  const hero = leads[emu.leadIdx] || (emu.data && emu.data.top_stories && emu.data.top_stories[0]);
  if (emu.currentView === "Home" && hero && hero.story_id === sid && emu.pipInlayMode !== "classic") {
    emu.heroSideBySide = true;
  }
  renderCurrentView();
};
window.togglePlayStream = (sid) => {
  const v = document.getElementById(`vid-${sid}`);
  if (!emu.playingStreams[sid]) {
    emu.playingStreams[sid] = true;
    emu.pausedStreams[sid] = false;
    renderCurrentView();
    return;
  }
  if (v) {
    if (v.paused) {
      v.play().catch(() => {});
      emu.pausedStreams[sid] = false;
    } else {
      v.pause();
      emu.pausedStreams[sid] = true;
    }
  } else {
    emu.pausedStreams[sid] = !emu.pausedStreams[sid];
  }
  renderCurrentView();
};

window.toggleAutoplayMainVideo = () => {
  emu.autoplayMainVideo = !emu.autoplayMainVideo;
  renderCurrentView();
};

window.toggleSave = async (sid, wasSaved) => {
  await fetch(echoUrl(`/v1/wrapper/saved/${sid}`), { method: wasSaved ? "DELETE" : "POST" });
  await fetchHome();
  window.openStory(sid);
};

window.sendSimSos = async () => {
  const lm = document.getElementById("sos-landmark")?.value || "";
  const fam = Boolean(document.getElementById("sos-fam")?.checked);
  const needEl = document.getElementById("sos-need-type");
  const needType = needEl ? needEl.value : "TRAPPED_FLOOD";
  const res = await fetch(echoUrl("/v1/sos"), {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "X-Echo-Mode": "SIMULATED",
      ...(window._echoDeviceToken ? { Authorization: `Bearer ${window._echoDeviceToken}` } : {}),
    },
    body: JSON.stringify({ landmark_text: lm, need_type: needType, notify_family: fam, device_id: window._echoDeviceId || "" }),
  });
  emu.sosResult = await res.json();
  if (navigator.vibrate) navigator.vibrate([120, 80, 220]);
  renderCurrentView();
};

window.setSignZoomMode = (m) => {
  emu.signZoomMode = m;
  renderCurrentView();
};
window.cycleSignZoom = () => {
  emu.signZoomMode = (emu.signZoomMode + 1) % 3;
  renderCurrentView();
};
window.toggleStoriesLayout = () => {
  if (isFocusDimmed()) return;
  emu.storiesHorizontal = !emu.storiesHorizontal;
  renderCurrentView();
};
window.openAmberStatus = (severity) => {
  const sheet = document.getElementById("utility-sheet");
  const body = document.getElementById("utility-sheet-body");
  sheet.classList.remove("hidden");
  body.innerHTML = `<div class="sheet-head"><strong>Amber Caution Segment (${severity})</strong><button class="icon-close" onclick="closeUtil()">&times;</button></div>
    <p class="dev-muted">Programmatically decoupled from the Red Emergency Plate: monitors TTMS watches, hazard advisories, and telemetry sync independently of evacuation alerts.</p>
    <div class="amber-box">Current Caution State: ${severity} — ODPM Telemetry Synced</div>
    <button class="sheet-row" onclick="emu.amberOverride='advisory';closeUtil();renderCurrentView();">Set Advisory-Only Caution</button>
    <button class="sheet-row" onclick="emu.amberOverride='auto';closeUtil();renderCurrentView();">Restore Auto Newsroom Caution Sync</button>
    <button class="sheet-row" onclick="emu.amberOverride='hidden';closeUtil();renderCurrentView();">Hide Amber Caution Cap</button>`;
};
window.selectCat = (c) => { if (isFocusDimmed()) return; emu.selectedCategory = c; fetchHome(c); };
window.setLead = (i) => {
  emu.leadIdx = i;
  const leads = (emu.data && emu.data.lead_stories) || [];
  const nextLead = leads[i];
  if (nextLead && emu.autoplayMainVideo) {
    emu.playingStreams[nextLead.story_id] = true;
    emu.pausedStreams[nextLead.story_id] = false;
  }
  renderCurrentView();
};
window.tapShortcut = (k) => {
  if (isFocusDimmed()) return;
  emu.alertsTrayOpen = false;
  emu.quickOverflowOpen = false;
  if (k === "echo_alert") {
    emu.currentView = "Alerts";
    renderCurrentView();
    return;
  }
  if (k === "community") {
    if (isLandscapeMode()) {
      emu.expandedRightSection = "community";
      renderCurrentView();
      return;
    }
    renderCurrentView();
    setTimeout(() => {
      const el = document.getElementById("community-news-section");
      if (el) el.scrollIntoView({ behavior: "smooth", block: "start" });
    }, 30);
    return;
  }
  emu.currentView = "Home";
  renderCurrentView();
};
window.selectCommunityTopic = (t) => {
  if (isFocusDimmed()) return;
  emu.selectedCommunityTopic = t;
  renderCurrentView();
};
window.toggleCommunityInterest = async (postId) => {
  if (isFocusDimmed()) return;
  const wasLiked = Boolean(emu.interestedCommunityIds[postId]);
  emu.interestedCommunityIds[postId] = !wasLiked;
  try {
    const res = await fetch(echoUrl(`/v1/wrapper/community/${encodeURIComponent(postId)}/interest`), {
      method: "POST",
      headers: { "Content-Type": "application/json", "X-Echo-Mode": "SIMULATED" },
      body: JSON.stringify({ action: wasLiked ? "remove" : "add" }),
    });
    if (res.ok) {
      const updated = await res.json();
      const target = (emu.data.community_news || []).find((c) => c.post_id === postId);
      if (target) target.interested_count = updated.interested_count;
    }
  } catch (_) {}
  renderCurrentView();
};
window.openCommunityPost = async (postId) => {
  if (isFocusDimmed()) return;
  let c = (emu.data.community_news || []).find((x) => x.post_id === postId);
  try {
    const res = await fetch(echoUrl(`/v1/wrapper/community/${encodeURIComponent(postId)}`));
    if (res.ok) c = await res.json();
  } catch (_) {}
  if (!c) return;
  emu.currentView = "community_detail";
  const vp = document.getElementById("app-viewport");
  if (vp) vp.classList.remove("home-docked-mode");
  const bNav = document.getElementById("bottom-nav");
  if (bNav) bNav.classList.remove("dimmed-chrome");
  const liked = Boolean(emu.interestedCommunityIds[c.post_id]);
  vp.innerHTML = `
    ${renderMasthead()}
    <div class="sub-pad">
      <div style="display:flex;justify-content:space-between;align-items:center">
        <button type="button" class="cat-tab active" style="background:#1e3a56;flex:0 0 auto;padding:0.28rem 0.7rem" onclick="openRoute('Home')">&larr; Back</button>
        <span class="comm-parish-pill">&#128205; ${escSvg(c.parish)}</span>
      </div>
      <div class="community-section" style="margin:0">
        <div class="comm-meta-row" style="margin-bottom:0.35rem">
          <span class="comm-topic-pill">${escSvg(c.topic_tag)}</span>
          ${c.event_when ? `<span class="comm-when">${escSvg(c.event_when)}</span>` : ''}
        </div>
        <h2 style="margin:0 0 0.45rem;font-size:1.06rem;line-height:1.22;color:#f0fdfa">${escSvg(c.title)}</h2>
        ${c.image_url ? `<img src="${echoUrl(c.image_url)}" alt="${escSvg(c.image_alt_text || c.title)}" style="width:100%;height:164px;object-fit:cover;border-radius:10px;border:1px solid rgba(94,234,212,0.22);margin-bottom:0.45rem" />` : ''}
        <p style="margin:0 0 0.5rem;font-size:0.84rem;line-height:1.45;color:#dbeafe;white-space:pre-line">${escSvg(c.body_markdown || c.summary)}</p>
        ${c.accessibility_note ? `<div class="green-box" style="margin-bottom:0.45rem;font-size:0.74rem">&#9855; Community Access Note: ${escSvg(c.accessibility_note)}</div>` : ''}
        <div class="comm-foot">
          <span class="comm-contributor">Shared by ${escSvg(c.contributor_name)} (${escSvg(c.contributor_role || 'Community')})</span>
          <button type="button" class="comm-interest-btn ${liked ? 'liked' : ''}" onclick="toggleCommunityInterest('${c.post_id}').then(() => openCommunityPost('${c.post_id}'))">
            ${liked ? '&#9733; Interested' : '&#9734; Interested'} (${c.interested_count || 0})
          </button>
        </div>
      </div>
    </div>
  `;
};
window.openCommunityComposer = () => {
  if (isFocusDimmed()) return;
  const sheet = document.getElementById("utility-sheet");
  const body = document.getElementById("utility-sheet-body");
  sheet.classList.remove("hidden");
  body.innerHTML = `
    <div class="sheet-head"><strong>Share a Community Note</strong><button class="icon-close" onclick="closeUtil()">&times;</button></div>
    <p class="dev-muted" style="font-size:0.74rem">Post neighbourhood events, volunteer drives, or local-interest notices (not formal broadcast news).</p>
    <input id="comm-in-title" placeholder="Headline (e.g. Saturday Book Swap at Diego Martin Library)" style="width:100%;padding:0.48rem;background:#0f172a;color:#fff;border:1px solid #335575;border-radius:8px;font-size:0.8rem" />
    <div style="display:flex;gap:0.4rem">
      <input id="comm-in-parish" placeholder="Area / Parish" value="Port of Spain" style="flex:1;padding:0.45rem;background:#0f172a;color:#fff;border:1px solid #335575;border-radius:8px;font-size:0.78rem" />
      <select id="comm-in-topic" style="flex:1;padding:0.45rem;background:#0f172a;color:#fff;border:1px solid #335575;border-radius:8px;font-size:0.78rem">
        <option value="Neighbourhood">Neighbourhood</option>
        <option value="Volunteer">Volunteer</option>
        <option value="Local Access">Local Access</option>
        <option value="Culture">Culture</option>
        <option value="Local Notice">Local Notice</option>
      </select>
    </div>
    <input id="comm-in-by" placeholder="Community Group or Neighbour Name" value="Local Residents Circle" style="width:100%;padding:0.45rem;background:#0f172a;color:#fff;border:1px solid #335575;border-radius:8px;font-size:0.78rem" />
    <textarea id="comm-in-summary" rows="3" placeholder="What should neighbours know? (when, where, accessibility info...)" style="width:100%;padding:0.45rem;background:#0f172a;color:#fff;border:1px solid #335575;border-radius:8px;font-size:0.78rem;resize:vertical"></textarea>
    <button type="button" class="btn-full sec" onclick="submitCommunityPost()">Publish Community Note</button>
  `;
};
window.submitCommunityPost = async () => {
  const title = (document.getElementById("comm-in-title")?.value || "").trim();
  const summary = (document.getElementById("comm-in-summary")?.value || "").trim();
  if (!title || !summary) return;
  const parish = (document.getElementById("comm-in-parish")?.value || "Local Area").trim();
  const topic_tag = document.getElementById("comm-in-topic")?.value || "Neighbourhood";
  const contributor_name = (document.getElementById("comm-in-by")?.value || "Local Neighbour").trim();
  await fetch(echoUrl("/v1/wrapper/community"), {
    method: "POST",
    headers: { "Content-Type": "application/json", "X-Echo-Mode": "SIMULATED" },
    body: JSON.stringify({ title, summary, body_markdown: summary, parish, topic_tag, contributor_name, event_when: "Just shared" }),
  });
  window.closeUtil();
  await fetchHome();
};
let _alertsTapTimer = null;
let _alertsLastTapMs = 0;
window.openRoute = (r) => {
  emu.autoplayHold = false;
  const isLand = isLandscapeMode();
  if (r === "Alerts") {
    // Single tap opens the Alerts screen directly (no pop-out tray)
    emu.alertsTrayOpen = false;
    emu.quickOverflowOpen = false;
    document.getElementById("hamburger-sheet").classList.add("hidden");
    emu.avatarOpen = false;
    emu.currentView = "Alerts";
    if (isLand) {
      emu.landscapeNavVisible = true;
      scheduleLandscapeNavAutoHide();
    }
    renderCurrentView();
    return;
  }
  if (r === "Learn") {
    const activeStoryId = (emu.data && emu.data.lead_stories && emu.data.lead_stories[emu.leadIdx] && emu.data.lead_stories[emu.leadIdx].story_id)
      || (emu.data && emu.data.top_stories && emu.data.top_stories[0] && emu.data.top_stories[0].story_id)
      || "";
    window.location.href = echoUrl(activeStoryId ? `/p2.html?story=${encodeURIComponent(activeStoryId)}` : "/p2.html");
    return;
  }
  if (isFocusDimmed() && !["Home", "Alerts", "sos", "you", "settings"].includes(r)) return;
  document.getElementById("hamburger-sheet").classList.add("hidden");
  emu.avatarOpen = false;
  emu.alertsTrayOpen = false;
  emu.quickOverflowOpen = false;
  emu.currentView = r;
  if (r === "Home" && isLand) {
    emu.landscapeNavVisible = true;
    scheduleLandscapeNavAutoHide();
  }
  renderCurrentView();
};

window.openUtility = (kind) => {
  const sheet = document.getElementById("utility-sheet");
  const body = document.getElementById("utility-sheet-body");
  sheet.classList.remove("hidden");
  if (kind === "sign") {
    body.innerHTML = `<div class="sheet-head"><strong>Sign Language Dialect</strong><button class="icon-close" onclick="closeUtil()">&times;</button></div>
      <button class="sheet-row" onclick="setPref('sign_language_code','TSL')">TSL (Trinidad &amp; Tobago Sign Language)</button>
      <button class="sheet-row" onclick="setPref('sign_language_code','TTSL')">TTSL (Tobago Variant)</button>
      <button class="sheet-row" onclick="setPref('sign_language_code','NONE')">Off (Captions Only)</button>`;
  } else if (kind === "cc") {
    body.innerHTML = `<div class="sheet-head"><strong>Captions</strong><button class="icon-close" onclick="closeUtil()">&times;</button></div>
      <button class="sheet-row" onclick="setPref('captions_enabled',true)">Captions ON (High Contrast)</button>
      <button class="sheet-row" onclick="setPref('captions_enabled',false)">Captions OFF</button>`;
  } else {
    body.innerHTML = `<div class="sheet-head"><strong>Haptics &amp; DHH Notifications</strong><button class="icon-close" onclick="closeUtil()">&times;</button></div>
      <p class="dev-muted">Photosensitivity Safe Mode active: rapid strobing is disabled. Vibration &amp; high-contrast visual alerts stay active.</p>
      <button class="sheet-row" onclick="setPref('haptics_enabled',true)">Haptic Pulses ON</button>
      <button class="sheet-row" onclick="setPref('haptics_enabled',false)">Haptic Pulses OFF</button>
      <button class="sheet-row" onclick="window.requestDhhNotifications()">Enable Browser Alert Notifications</button>
      <button class="sheet-row" onclick="closeUtil(); emu.currentView='listener'; renderCurrentView();">Open Ambient Sound Listener</button>`;
  }
};
window.openAckMinimizeStep1 = () => {
  if (!hasVerifiedEmergency()) return;
  emu.ackStep1Checked = false;
  const n = emu.data.active_notice;
  const sheet = document.getElementById("utility-sheet");
  const body = document.getElementById("utility-sheet-body");
  sheet.classList.remove("hidden");
  body.innerHTML = `
    <div class="sheet-head"><strong>Step 1 of 2: Acknowledge &amp; Minimize (Local)</strong><button class="icon-close" onclick="closeUtil()">&times;</button></div>
    <p class="dev-muted" style="font-size:0.76rem"><strong>LOCAL DEVICE ONLY:</strong> Minimizes the emergency overlay only on THIS unlocked device. Does NOT cancel or affect any other citizen or agency broadcast.</p>
    <p class="dev-muted" style="font-size:0.74rem">A compact persistent Status Chip remains in the header &amp; Alerts screen until the agency issues a signed All-Clear or expiry.</p>
    <label class="chk" style="color:#fff;font-weight:800;font-size:0.76rem">
      <input type="checkbox" id="ack-step1-chk" onchange="emu.ackStep1Checked=this.checked;document.getElementById('ack-step1-next').disabled=!this.checked;"/>
      I acknowledge this Tier ${n.tier} emergency warning for ${escSvg(n.region)}
    </label>
    <button type="button" id="ack-step1-next" disabled class="btn-full" onclick="openAckMinimizeStep2()">Continue to Primary-User Check (Step 2)</button>
    <button type="button" class="sheet-row" onclick="closeUtil()">Cancel</button>
  `;
};
window.openAckMinimizeStep2 = () => {
  if (!emu.ackStep1Checked) return;
  const body = document.getElementById("utility-sheet-body");
  body.innerHTML = `
    <div class="sheet-head"><strong>Step 2 of 2: Primary-User Session Check</strong><button class="icon-close" onclick="closeUtil()">&times;</button></div>
    <div class="amber-box">WEB EMULATOR SIMULATED DEVICE LOCK: On Android devices with a lockscreen enrolled, this invokes OS PIN/Pattern/Biometric authentication (KeyguardManager).</div>
    <p class="dev-muted" style="font-size:0.76rem">Confirm intentionally that the primary user on this unlocked session is authorizing local-only banner minimization:</p>
    <button type="button" class="btn-full" onclick="confirmLocalAckMinimize()">Confirm Primary User — Local Minimize Only</button>
    <button type="button" class="sheet-row" onclick="closeUtil()">Cancel</button>
  `;
};
window.confirmLocalAckMinimize = () => {
  if (!hasVerifiedEmergency()) return;
  emu.locallyMinimizedAlertId = emu.data.active_notice.id;
  emu.alertDrawerExpanded = false;
  emu.previewActionId = null;
  emu.bottomNavRevealed = false;
  window.closeUtil();
  renderCurrentView();
};
window.restoreMinimizedAlert = () => {
  emu.locallyMinimizedAlertId = null;
  emu.currentView = "Home";
  renderCurrentView();
};

window.closeUtil = () => document.getElementById("utility-sheet").classList.add("hidden");
window.setPref = async (key, val) => {
  const p = { ...emu.data.preferences, [key]: val };
  await fetch(echoUrl("/v1/wrapper/preferences"), { method: "PUT", headers: { "Content-Type": "application/json" }, body: JSON.stringify(p) });
  window.closeUtil();
  fetchHome();
};

function renderSettingsView() {
  const prefs = emu.data.preferences || {};
  const z = emu.signZoomMode;
  return `
    ${renderMasthead()}
    <div class="sub-pad">
      <div style="display:flex;justify-content:space-between;align-items:center">
        <h2 style="margin:0;font-size:1.05rem">Settings &amp; Accessibility</h2>
        <button type="button" class="cat-tab active" style="background:#1e3a56;flex:0 0 auto;padding:0.25rem 0.65rem" onclick="openRoute('Home')">&larr; Done</button>
      </div>
      <div class="amber-box">Mode: Preview / Demo Environment</div>

      <div class="dev-group" style="background:#10263A;border-color:#2b4c6b">
        <h3>TSL Sign Interpreter Display (Accessibility)</h3>
        <button type="button" class="sheet-row" style="${emu.pipInlayMode === 'off' ? 'border:2px solid #29BFFF;background:#004A87' : ''}" onclick="setPipInlayMode('off')">
          ${emu.pipInlayMode === 'off' ? '&#10003; ' : ''}Side-by-Side Playback (Recommended — Corner PiP Removed)
        </button>
        <button type="button" class="sheet-row" style="${emu.pipInlayMode === 'blur' ? 'border:2px solid #29BFFF;background:#004A87' : ''}" onclick="setPipInlayMode('blur')">
          ${emu.pipInlayMode === 'blur' ? '&#10003; ' : ''}Blurred Corner Cue + Side-by-Side on Tap
        </button>
        <button type="button" class="sheet-row" style="${emu.pipInlayMode === 'classic' ? 'border:2px solid #29BFFF;background:#004A87' : ''}" onclick="setPipInlayMode('classic')">
          ${emu.pipInlayMode === 'classic' ? '&#10003; ' : ''}Classic Corner PiP Inlay (Optional)
        </button>
      </div>

      <div class="dev-group" style="background:#10263A;border-color:#2b4c6b">
        <h3>Split-Screen Right-Half Signer Captions</h3>
        <button type="button" class="sheet-row" style="${emu.signerCaptionMode === 'dual_gloss' ? 'border:2px solid #29BFFF;background:#004A87' : ''}" onclick="setSignerCaptionMode('dual_gloss')">
          ${emu.signerCaptionMode === 'dual_gloss' ? '&#10003; ' : ''}Coinciding Auto-Caption + Sign Gloss (Default)
        </button>
        <button type="button" class="sheet-row" style="${emu.signerCaptionMode === 'mirror' ? 'border:2px solid #29BFFF;background:#004A87' : ''}" onclick="setSignerCaptionMode('mirror')">
          ${emu.signerCaptionMode === 'mirror' ? '&#10003; ' : ''}Mirror Subject Closed Caption Only
        </button>
        <button type="button" class="sheet-row" style="${emu.signerCaptionMode === 'gloss_only' ? 'border:2px solid #29BFFF;background:#004A87' : ''}" onclick="setSignerCaptionMode('gloss_only')">
          ${emu.signerCaptionMode === 'gloss_only' ? '&#10003; ' : ''}Signer Auto-Caption &amp; Gloss Compact
        </button>
      </div>

      <div class="dev-group" style="background:#10263A;border-color:#2b4c6b">
        <h3>Video Playback Control Surface</h3>
        <button type="button" class="sheet-row" style="${!window.isWideVideoControls?.() ? 'border:2px solid #29BFFF;background:#004A87' : ''}" onclick="window.setWideVideoControls(false)">
          ${!window.isWideVideoControls?.() ? '&#10003; ' : ''}Compact Floating Controls (Standard)
        </button>
        <button type="button" class="sheet-row" style="${window.isWideVideoControls?.() ? 'border:2px solid #29BFFF;background:#004A87' : ''}" onclick="window.setWideVideoControls(true)">
          ${window.isWideVideoControls?.() ? '&#10003; ' : ''}Wider Control Surface (Larger Buttons &amp; Thicker Timeline)
        </button>
      </div>

      <div class="dev-group" style="background:#10263A;border-color:#2b4c6b">
        <h3>Landscape Right Panel Default Section</h3>
        <button type="button" class="sheet-row" style="${emu.defaultRightSection === 'top_stories' ? 'border:2px solid #29BFFF;background:#004A87' : ''}" onclick="setDefaultRightSection('top_stories')">
          ${emu.defaultRightSection === 'top_stories' ? '&#10003; ' : ''}Top Stories Expanded by Default
        </button>
        <button type="button" class="sheet-row" style="${emu.defaultRightSection === 'community' ? 'border:2px solid #29BFFF;background:#004A87' : ''}" onclick="setDefaultRightSection('community')">
          ${emu.defaultRightSection === 'community' ? '&#10003; ' : ''}Community News Expanded by Default
        </button>
      </div>

      <div class="dev-group" style="background:#10263A;border-color:#2b4c6b">
        <h3>Sign Zoom (Classic PiP Frame Size)</h3>
        <button type="button" class="sheet-row" style="${z === 0 ? 'border:2px solid #29BFFF;background:#004A87' : ''}" onclick="setSignZoomMode(0)">1x Corner PiP (Standard)</button>
        <button type="button" class="sheet-row" style="${z === 1 ? 'border:2px solid #29BFFF;background:#004A87' : ''}" onclick="setSignZoomMode(1)">1.5x Enlarged PiP (Collapses Top Stories to 2)</button>
        <button type="button" class="sheet-row" style="${z === 2 ? 'border:2px solid #29BFFF;background:#004A87' : ''}" onclick="setSignZoomMode(2)">Pop-Out Below Video (Collapses Top Stories to 1)</button>
      </div>

      <div class="dev-group" style="background:#10263A;border-color:#2b4c6b">
        <h3>Landscape Header &amp; Bottom Navbar Modes</h3>
        <button type="button" class="sheet-row" style="${emu.compactHeaderMode ? 'border:2px solid #29BFFF;background:#004A87' : ''}" onclick="setCompactHeaderMode(true)">
          ${emu.compactHeaderMode ? '&#10003; ' : ''}Compact Merged Header (Inline Categories + Search Icon)
        </button>
        <button type="button" class="sheet-row" style="${!emu.compactHeaderMode ? 'border:2px solid #29BFFF;background:#004A87' : ''}" onclick="setCompactHeaderMode(false)">
          ${!emu.compactHeaderMode ? '&#10003; ' : ''}Auto-Hide Collapsible Header Drawer (Search Bar + 4.5s Hide)
        </button>
        <button type="button" class="sheet-row" style="${emu.fullLandscapeNav ? 'border:2px solid #29BFFF;background:#004A87' : ''}" onclick="setFullLandscapeNav(true)">
          ${emu.fullLandscapeNav ? '&#10003; ' : ''}Full Landscape Navbar (Home &middot; Alerts &middot; Learn &middot; SOS &middot; Saved &middot; Settings)
        </button>
        <button type="button" class="sheet-row" style="${!emu.fullLandscapeNav ? 'border:2px solid #29BFFF;background:#004A87' : ''}" onclick="setFullLandscapeNav(false)">
          ${!emu.fullLandscapeNav ? '&#10003; ' : ''}Original Compact Mode (Home &middot; Alerts &middot; Learn &middot; Menu &#9776;)
        </button>
      </div>

      <div class="dev-group" style="background:#10263A;border-color:#2b4c6b">
        <h3>Bottom Navigation Bar</h3>
        <button type="button" class="sheet-row" role="switch" aria-checked="${Boolean(emu.navLabels)}" style="${emu.navLabels ? 'border:2px solid #29BFFF;background:#004A87' : ''}" onclick="setNavLabels(!emu.navLabels)">
          Show names under icons: ${emu.navLabels ? 'ON' : 'OFF (icons only)'}
        </button>
        <p class="dev-muted" style="margin:0.6rem 0 0.2rem">Bottom bar highlight colour</p>
        ${echoLookRows("navScheme", "nav", Object.entries(ECHO_NAV_SCHEMES).map(([k, x]) => [k, x.label]))}
        <p class="dev-muted" style="margin:0.6rem 0 0.2rem">Bottom bar icons</p>
        ${echoLookRows("navIconSet", "set", Object.entries(ECHO_ICON_SETS))}
        <p class="dev-muted" style="margin:0.6rem 0 0.2rem">Icon size</p>
        ${echoLookRows("navIconSize", "size", Object.entries(ECHO_ICON_SIZES).map(([k, x]) => [k, x[0]]))}
        <p class="dev-muted" style="margin:0.6rem 0 0.2rem">Icon colour (buttons you are not on)</p>
        ${echoLookRows("navIconColor", "color", Object.entries(ECHO_ICON_COLORS).map(([k, x]) => [k, x[0]]))}
        <p class="dev-muted" style="margin:0.6rem 0 0.2rem">LIVE and BREAKING colour</p>
        ${echoLookRows("liveScheme", "live", Object.entries(ECHO_LIVE_SCHEMES).map(([k, x]) => [k, x.label]))}
      </div>

      <div class="dev-group" style="background:#10263A;border-color:#2b4c6b">
        <h3>CC Captions, Autoplay, Live Trigger &amp; Dialect</h3>
        <button type="button" class="sheet-row" style="${emu.systemLiveTriggered ? 'border:2px solid #ef4444;background:#7f1d1d' : ''}" onclick="toggleSystemLiveTrigger()">
          System Live Broadcast Trigger (Watch Badge): ${emu.systemLiveTriggered ? 'LIVE ACTIVE' : 'OFF (Hidden)'}
        </button>
        <button type="button" class="sheet-row" style="${prefs.captions_enabled ? 'border:2px solid #29BFFF;background:#004A87' : ''}" onclick="setPref('captions_enabled', ${!prefs.captions_enabled})">
          CC Captions: ${prefs.captions_enabled ? 'ON (Tap to Turn Off)' : 'OFF (Tap to Turn On)'}
        </button>
        <button type="button" class="sheet-row" style="${emu.autoplayMainVideo ? 'border:2px solid #29BFFF;background:#004A87' : ''}" onclick="toggleAutoplayMainVideo()">
          Autoplay Main Video on Tap/Open: ${emu.autoplayMainVideo ? 'ON (Tap to Turn Off)' : 'OFF (Tap to Turn On)'}
        </button>
        <button type="button" class="sheet-row" onclick="openUtility('sign')">Sign Language Dialect: ${prefs.sign_language_code || 'TSL'}</button>
        <button type="button" class="sheet-row" onclick="openUtility('vibrate')">Haptics &amp; Safe Visuals</button>
      </div>
    </div>
  `;
}

function renderCurrentView() {
  const vp = document.getElementById("app-viewport");
  const prevHomeScroll = document.getElementById("home-scroll-body")?.scrollTop || 0;
  const prevFeedScroll = document.getElementById("home-stage-feed")?.scrollTop || 0;
  const bNav = document.getElementById("bottom-nav");
  const pullH = document.getElementById("nav-pull-handle");
  const homeDocked = emu.currentView === "Home" && !(hasVerifiedEmergency() && !isAlertLocallyMinimized() && emu.alertDrawerExpanded);
  if (vp) vp.classList.toggle("home-docked-mode", homeDocked);
  if (bNav && emu.currentView !== "Home") {
    bNav.classList.remove("dimmed-chrome");
    bNav.classList.remove("collapsed-nav");
    bNav.querySelectorAll("button").forEach((b) => { b.disabled = false; });
    if (pullH) pullH.classList.add("hidden");
  }
  document.body.classList.toggle("emergency-active", Boolean(typeof hasVerifiedEmergency === "function" && hasVerifiedEmergency()));
  const navTabNow = emu.currentView === "you" ? "settings" : emu.currentView;
  document.querySelectorAll(".bnav-item").forEach((b) => b.classList.toggle("active", b.dataset.tab === navTabNow));
  const hamBtn = document.getElementById("btn-hamburger");
  if (hamBtn) hamBtn.classList.toggle("active", ["Watch", "sos", "saved", "settings", "categories", "listener"].includes(navTabNow));
  if (emu.currentView === "Alerts") vp.innerHTML = renderAlertsScreenA();
  else if (emu.currentView === "Watch") vp.innerHTML = renderWatch();
  else if (emu.currentView === "sos") vp.innerHTML = renderSosScreenB();
  else if (emu.currentView === "categories") {
    const cats = (emu.data && emu.data.categories) || ["Latest", "Alerts", "Weather", "Community", "Education"];
    vp.innerHTML = `${renderMasthead()}<div class="sub-pad"><h2>News Categories</h2><p class="dev-muted">Select a category to filter your signed news feed.</p>${cats.map((c) => `<button class="sheet-row" onclick="emu.selectedCategory='${String(c).replace(/'/g, "")}'; emu.currentView='Home'; fetchHome('${String(c).replace(/'/g, "")}', { forceRender: true });">${c}</button>`).join("")}</div>`;
  } else if (emu.currentView === "listener") {
    vp.innerHTML = window.renderAmbientListenerView ? window.renderAmbientListenerView() : renderHome();
  } else if (emu.currentView === "saved") {
    const saved = (emu.data.top_stories || []).filter((s) => (emu.data.saved_ids || []).includes(s.story_id));
    vp.innerHTML = `${renderMasthead()}<div class="sub-pad"><h2>Saved Stories</h2>${saved.length ? saved.map((s) => `<div class="sheet-row" onclick="openStory('${s.story_id}')">${escSvg(s.headline)}</div>`).join("") : '<p class="dev-muted">No saved stories yet.</p>'}</div>`;
  } else if (emu.currentView === "you" || emu.currentView === "settings") {
    vp.innerHTML = renderSettingsView();
  } else {
    vp.innerHTML = renderHome();
    vp.scrollTop = 0;
    const sc = document.getElementById("home-scroll-body");
    if (sc && prevHomeScroll > 0) sc.scrollTop = prevHomeScroll;
    const fd = document.getElementById("home-stage-feed");
    if (fd && prevFeedScroll > 0) fd.scrollTop = prevFeedScroll;
  }
  syncLandscapeChrome();
  syncSplitVideos();
}

function syncSplitVideos() {
  // Cross-language Piecewise Time-Warp Cue Engine (works for TSL, ASL, BSL, any SL)
  // Keeps Left Subject video, Right Signer video, and BOTH halves' coinciding captions locked to each Cue ID
  document.querySelectorAll(".sbs-stage-wrap, .sbs-card-split").forEach((pair) => {
    const subj = pair.querySelector(".sbs-subject-pane video, .sbs-expanded-subject video");
    const sign = pair.querySelector(".sbs-signer-pane video, .sbs-expanded-signer video");
    const sid = pair.getAttribute("data-story-id");
    const story = findStoryById(sid);
    const leftSlot = pair.querySelector('.sbs-cap-slot[data-cap-side="subject"]');
    const rightSlot = pair.querySelector('.sbs-cap-slot[data-cap-side="signer"]');
    let lastCueId = null;

    const updateCueAndSync = () => {
      const curT = subj ? (subj.currentTime || 0) : 0;
      const cue = getSyncCueForTime(story, curT);
      if (cue && cue.cue_id !== lastCueId) {
        lastCueId = cue.cue_id;
        if (leftSlot) leftSlot.innerHTML = renderSplitCaptionHtml(story, "subject", cue);
        if (rightSlot) rightSlot.innerHTML = renderSplitCaptionHtml(story, "signer", cue);
      }
      if (!subj || !sign) return;
      try {
        if (cue) {
          const s0 = Number(cue.subject_start) || 0;
          const s1 = Math.max(s0 + 0.1, Number(cue.subject_end) || (s0 + 2));
          const g0 = Number(cue.signer_start) || s0;
          const g1 = Math.max(g0 + 0.1, Number(cue.signer_end) || s1);
          const rate = Math.min(1.20, Math.max(0.85, (g1 - g0) / (s1 - s0)));
          if (Math.abs((sign.playbackRate || 1) - rate) > 0.02) sign.playbackRate = rate;
          const frac = Math.min(1, Math.max(0, (curT - s0) / (s1 - s0)));
          const targetG = g0 + frac * (g1 - g0);
          if (Math.abs((sign.currentTime || 0) - targetG) > 0.18) {
            sign.currentTime = targetG;
          }
        } else if (Math.abs((subj.currentTime || 0) - (sign.currentTime || 0)) > 0.18) {
          sign.currentTime = subj.currentTime || 0;
        }
        if (!subj.paused && sign.paused) sign.play().catch(() => {});
      } catch (_) {}
    };

    if (subj) {
      subj.addEventListener("loadeddata", updateCueAndSync, { once: true });
      subj.addEventListener("timeupdate", updateCueAndSync);
      subj.addEventListener("seeked", updateCueAndSync);
      subj.addEventListener("play", () => {
        updateCueAndSync();
        if (sign) sign.play().catch(() => {});
      });
      subj.addEventListener("pause", () => { if (sign) sign.pause(); });
    }
    if (sign) {
      sign.addEventListener("loadeddata", updateCueAndSync, { once: true });
    }
    updateCueAndSync();
  });
}

(function ensureEmulatorChromeUpToDate() {
  // Ensures Aneesa's live link and any previously cached shell immediately receive the latest CSS,
  // Portrait <-> Landscape toggle bar, landscape bottom-nav reveal pill, and full landscape navbar items.
  const latestCss = "./styles.css?v=20261223e";
  const cssLink = document.querySelector('link[rel="stylesheet"][href*="styles.css"]');
  if (cssLink && !cssLink.getAttribute("href").includes("20261223e")) {
    cssLink.setAttribute("href", latestCss);
  }
  const stage = document.querySelector(".emu-stage");
  const pf = document.getElementById("phone-frame");
  if (stage && pf && !document.querySelector(".stage-orient-bar")) {
    const bar = document.createElement("div");
    bar.className = "stage-orient-bar";
    bar.setAttribute("role", "group");
    bar.setAttribute("aria-label", "Portrait and Landscape Orientation Toggle");
    bar.innerHTML = `
      <button type="button" class="stage-orient-btn active" data-orient-btn="portrait" onclick="setEmulatorOrientation('portrait')">&#128241; Portrait</button>
      <button type="button" class="stage-orient-btn" data-orient-btn="landscape" onclick="setEmulatorOrientation('landscape')">&#128250; Landscape (A12m)</button>
      <button type="button" class="stage-rotate-btn" id="btn-stage-rotate" onclick="toggleEmulatorOrientation()" title="Switch between Portrait and Landscape">&#8635; Rotate</button>
    `;
    stage.insertBefore(bar, pf);
  }
  const bNav = document.getElementById("bottom-nav");
  if (pf && bNav && !document.getElementById("land-nav-edge-pill")) {
    const pill = document.createElement("button");
    pill.type = "button";
    pill.id = "land-nav-edge-pill";
    pill.className = "land-nav-edge-pill hidden";
    pill.setAttribute("aria-label", "Show navigation bar");
    pill.title = "Tap or swipe up for navigation bar";
    pill.innerHTML = "<span></span>";
    pf.insertBefore(pill, bNav);
  }
  if (bNav) {
    // Ensure Alerts & Watch badges sit inside .bnav-ico so they stay icon-anchored in landscape
    const alertDot = document.getElementById("alert-nav-dot");
    const alertsIco = bNav.querySelector('.bnav-item[data-tab="Alerts"] .bnav-ico');
    if (alertDot && alertsIco && alertDot.parentElement !== alertsIco) {
      alertsIco.appendChild(alertDot);
    }
    // Switch legacy Watch button in bottom-nav to Learn (Contextual Learning)
    const oldWatchBtn = bNav.querySelector('.bnav-item[data-tab="Watch"]');
    if (oldWatchBtn) {
      oldWatchBtn.dataset.tab = "Learn";
      oldWatchBtn.classList.add("bnav-learn-item");
      oldWatchBtn.setAttribute("aria-label", "Learn — Contextual Learning");
      oldWatchBtn.innerHTML = `
        <span class="bnav-ico" aria-hidden="true">
          <svg viewBox="0 0 28 28" width="29" height="29" fill="none">
            <defs>
              <linearGradient id="learn-rect-grad" x1="2.5" y1="4" x2="25.5" y2="24" gradientUnits="userSpaceOnUse">
                <stop offset="0%" stop-color="#38BDF8"/>
                <stop offset="55%" stop-color="#818CF8"/>
                <stop offset="100%" stop-color="#C084FC"/>
              </linearGradient>
            </defs>
            <rect x="2.6" y="4.2" width="22.8" height="19.6" rx="5" fill="none" stroke="url(#learn-rect-grad)" stroke-width="2"/>
            <path d="M14 9.2v9.6M14 9.2c-1.8-1-3.8-1.2-5.5-.5v8.8c1.7-.7 3.7-.5 5.5.5M14 9.2c1.8-1 3.8-1.2 5.5-.5v8.8c-1.7-.7-3.7-.5-5.5.5" stroke="#E6F1FF" stroke-width="1.65" stroke-linecap="round" stroke-linejoin="round"/>
          </svg>
        </span>
        <span class="bnav-learn-lbl">Learn</span>
      `;
    }
    const hamSheet = document.querySelector("#hamburger-sheet .sheet-card");
    if (hamSheet && !hamSheet.querySelector('[data-route="Watch"]')) {
      hamSheet.innerHTML = `
        <div class="sheet-head">
          <strong>Menu</strong>
          <button type="button" id="btn-close-sheet" class="icon-close" aria-label="Close menu">&times;</button>
        </div>
        <button type="button" class="sheet-row sheet-row-sos" data-route="sos">
          <span class="sheet-ico" aria-hidden="true"><svg viewBox="0 0 24 24" width="20" height="20" fill="none"><path d="M12 3.8L21 19.8H3L12 3.8Z" stroke="#FCA5A5" stroke-width="1.9" stroke-linejoin="round"/><path d="M12 9.6v4.6" stroke="#FCA5A5" stroke-width="2" stroke-linecap="round"/><circle cx="12" cy="16.9" r="1.15" fill="#FCA5A5"/></svg></span>
          <span class="sheet-lbl">SOS</span>
        </button>
        <button type="button" class="sheet-row" data-route="Watch">
          <span class="sheet-ico" aria-hidden="true"><svg viewBox="0 0 24 24" width="20" height="20" fill="none"><rect x="3" y="5" width="18" height="14" rx="3.8" stroke="#E6F1FF" stroke-width="1.85"/><path d="M10.2 9l5.2 3-5.2 3V9z" fill="#E6F1FF"/></svg></span>
          <span class="sheet-lbl">Watch</span>
        </button>
        <button type="button" class="sheet-row" data-route="categories">
          <span class="sheet-ico" aria-hidden="true"><svg viewBox="0 0 24 24" width="20" height="20" fill="none"><rect x="3.5" y="3.5" width="7" height="7" rx="1.6" stroke="#E6F1FF" stroke-width="1.8"/><rect x="13.5" y="3.5" width="7" height="7" rx="1.6" stroke="#E6F1FF" stroke-width="1.8"/><rect x="3.5" y="13.5" width="7" height="7" rx="1.6" stroke="#E6F1FF" stroke-width="1.8"/><rect x="13.5" y="13.5" width="7" height="7" rx="1.6" stroke="#E6F1FF" stroke-width="1.8"/></svg></span>
          <span class="sheet-lbl">Categories</span>
        </button>
        <button type="button" class="sheet-row" data-route="saved">
          <span class="sheet-ico" aria-hidden="true"><svg viewBox="0 0 24 24" width="20" height="20" fill="none"><path d="M6.5 4h11v16l-5.5-3.8L6.5 20V4z" stroke="#E6F1FF" stroke-width="1.85" stroke-linejoin="round"/></svg></span>
          <span class="sheet-lbl">Saved</span>
          <span id="saved-cnt" class="sheet-count">0</span>
        </button>
        <button type="button" class="sheet-row" data-route="you">
          <span class="sheet-ico" aria-hidden="true"><svg viewBox="0 0 24 24" width="20" height="20" fill="none"><circle cx="12" cy="5.5" r="2" stroke="#E6F1FF" stroke-width="1.8"/><path d="M5.5 9.5h13M12 9.5v5.2m0 0-3 5.3m3-5.3 3 5.3" stroke="#E6F1FF" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round"/></svg></span>
          <span class="sheet-lbl">Accessibility</span>
        </button>
        <button type="button" class="sheet-row" data-route="settings">
          <span class="sheet-ico" aria-hidden="true"><svg viewBox="0 0 24 24" width="20" height="20" fill="none"><circle cx="12" cy="12" r="3" stroke="#E6F1FF" stroke-width="1.8"/><path d="M12 4.2v2.1M12 17.7v2.1M4.2 12h2.1M17.7 12h2.1M6.5 6.5l1.5 1.5M16 16l1.5 1.5M17.5 6.5 16 8M8 16l-1.5 1.5" stroke="#E6F1FF" stroke-width="1.8" stroke-linecap="round"/></svg></span>
          <span class="sheet-lbl">Settings</span>
        </button>
      `;
    }
    const ham = document.getElementById("btn-hamburger");
    if (ham) ham.classList.add("bnav-compact-only");
    if (!bNav.querySelector(".bnav-full-only") && ham) {
      const tpl = document.createElement("template");
      tpl.innerHTML = `
        <button type="button" class="bnav-item bnav-full-only bnav-sos-accent" data-tab="sos">
          <span class="bnav-ico" aria-hidden="true">
            <svg viewBox="0 0 28 28" width="26" height="26" fill="none">
              <path d="M14 4.5L24 22.5H4L14 4.5Z" stroke="#FCA5A5" stroke-width="2.1" stroke-linejoin="round"/>
              <path d="M14 11v5.5" stroke="#FCA5A5" stroke-width="2.2" stroke-linecap="round"/>
              <circle cx="14" cy="19.3" r="1.4" fill="#FCA5A5"/>
            </svg>
          </span>
          <span>SOS</span>
        </button>
        <button type="button" class="bnav-item bnav-full-only" data-tab="saved">
          <span class="bnav-ico" aria-hidden="true">
            <svg viewBox="0 0 28 28" width="26" height="26" fill="none">
              <path d="M7.5 4.8h13v18.6L14 18.8l-6.5 4.6V4.8z" stroke="#E6F1FF" stroke-width="2.1" stroke-linejoin="round"/>
            </svg>
            <span id="saved-nav-dot" class="nav-badge" style="display:none">0</span>
          </span>
          <span>Saved</span>
        </button>
        <button type="button" class="bnav-item bnav-full-only" data-tab="settings">
          <span class="bnav-ico" aria-hidden="true">
            <svg viewBox="0 0 28 28" width="26" height="26" fill="none">
              <circle cx="14" cy="14" r="3.6" stroke="#E6F1FF" stroke-width="2"/>
              <circle cx="14" cy="14" r="8.2" stroke="#E6F1FF" stroke-width="1.8" stroke-dasharray="3.2 2.4"/>
            </svg>
          </span>
          <span>Settings</span>
        </button>
      `;
      bNav.insertBefore(tpl.content, ham);
    }
  }
})();



// ---- Look and feel the user can change in Settings (shared by the app and the Learn page) ----
const ECHO_NAV_SCHEMES = {
  midnight: { label: "Dark slate (Calm)", bg: "linear-gradient(180deg,#163354 0%,#0e223b 62%,#09172a 100%)", border: "rgba(125,211,252,0.52)", fg: "#e0f2fe" },
  chrome: { label: "Chrome", bg: "linear-gradient(180deg,#f8fafc 0%,#c3cbd5 30%,#8d98a5 52%,#d5dbe2 74%,#eff2f6 100%)", border: "#f1f5f9", fg: "#0b1b2e" },
  ocean: { label: "Ocean blue", bg: "linear-gradient(180deg,#0ea5e9 0%,#0c7cd6 58%,#05478e 100%)", border: "#67e8f9", fg: "#ffffff" },
  emerald: { label: "Emerald", bg: "linear-gradient(180deg,#16a34a 0%,#15803d 58%,#14532d 100%)", border: "#bbf7d0", fg: "#ffffff" },
  sunset: { label: "Sunset", bg: "linear-gradient(180deg,#ea580c 0%,#c2410c 58%,#9a3412 100%)", border: "#fed7aa", fg: "#ffffff" },
  violet: { label: "Violet", bg: "linear-gradient(180deg,#8b5cf6 0%,#6d28d9 58%,#4c1d95 100%)", border: "#ddd6fe", fg: "#ffffff" },
  gold: { label: "Gold", bg: "linear-gradient(180deg,#fde68a 0%,#fbbf24 58%,#d97706 100%)", border: "#fef3c7", fg: "#1f1300" },
};
const ECHO_LIVE_SCHEMES = {
  green: { label: "Lively green", top: "#2bd96b", bottom: "#12a150", fg: "#05260f" },
  blue: { label: "Ocean blue", top: "#0a6fc2", bottom: "#055fa8", fg: "#ffffff" },
  teal: { label: "Teal", top: "#2dd4bf", bottom: "#0f9e8e", fg: "#03211d" },
  amber: { label: "Amber", top: "#fbbf24", bottom: "#d97706", fg: "#2a1500" },
  violet: { label: "Violet", top: "#8b5cf6", bottom: "#6d28d9", fg: "#ffffff" },
};
const ECHO_ICON_SETS = { classic: "Classic line icons", emoji: "Colour emoji", symbols: "Simple symbols" };
const ECHO_ICON_SIZES = { s: ["Small", 0.85], m: ["Normal", 1], l: ["Large", 1.2], xl: ["Extra large", 1.4] };
const ECHO_ICON_COLORS = { auto: ["Automatic", ""], white: ["White", "#ffffff"], cyan: ["Cyan", "#67e8f9"], gold: ["Gold", "#fbbf24"], mint: ["Mint", "#6ee7b7"], pink: ["Pink", "#f9a8d4"] };
const ECHO_NAV_GLYPHS = { Home: ["🏠", "⌂"], Alerts: ["🔔", "⚠"], Learn: ["🎓", "✎"], sos: ["🆘", "✚"], saved: ["🔖", "☆"], settings: ["⚙️", "⚙"], menu: ["☰", "☰"] };
function echoLoadLook() {
  const g = (k, d) => { try { return localStorage.getItem("echo." + k) || d; } catch (e) { return d; } };
  const rawNav = g("navScheme", "midnight");
  return { nav: rawNav === "chrome" ? "midnight" : rawNav, live: g("liveScheme", "green"), set: g("navIconSet", "classic"), size: g("navIconSize", "m"), color: g("navIconColor", "auto"), labels: g("navLabels", "0") === "1" };
}
function echoApplyLook() {
  const L = echoLoadLook();
  const root = document.documentElement;
  const n = ECHO_NAV_SCHEMES[L.nav] || ECHO_NAV_SCHEMES.midnight;
  const lv = ECHO_LIVE_SCHEMES[L.live] || ECHO_LIVE_SCHEMES.green;
  const size = ECHO_ICON_SIZES[L.size] || ECHO_ICON_SIZES.m;
  const col = ECHO_ICON_COLORS[L.color] || ECHO_ICON_COLORS.auto;
  root.style.setProperty("--nav-hi-bg", n.bg);
  root.style.setProperty("--nav-hi-border", n.border);
  root.style.setProperty("--nav-hi-fg", n.fg);
  root.style.setProperty("--live-top", lv.top);
  root.style.setProperty("--live-bottom", lv.bottom);
  root.style.setProperty("--live-fg", lv.fg);
  root.style.setProperty("--nav-scale", String(size[1]));
  if (col[1]) root.style.setProperty("--nav-ico-color", col[1]); else root.style.removeProperty("--nav-ico-color");
  document.querySelectorAll(".bottom-nav").forEach((nav) => {
    nav.dataset.icoSet = L.set;
    nav.classList.toggle("show-labels", L.labels);
    nav.classList.toggle("custom-ico-color", Boolean(col[1]));
    nav.querySelectorAll(".bnav-ico").forEach((ico) => {
      const it = ico.closest(".bnav-item");
      const key = (it && it.dataset.tab) || (it && it.id === "btn-hamburger" ? "menu" : "");
      const g = ECHO_NAV_GLYPHS[key];
      if (g) { ico.dataset.emoji = g[0]; ico.dataset.sym = g[1]; }
    });
  });
}
window.setEchoLook = (key, val) => {
  try { localStorage.setItem("echo." + key, val); } catch (e) {}
  if (typeof emu !== "undefined" && key === "navLabels") emu.navLabels = val === "1";
  echoApplyLook();
  if (typeof renderCurrentView === "function") renderCurrentView();
};
function echoLookRows(storeKey, field, items) {
  const cur = echoLoadLook()[field];
  return items.map(([val, label]) => `<button type="button" class="sheet-row" role="radio" aria-checked="${cur === val}" style="${cur === val ? 'border:2px solid #29BFFF;background:#004A87' : ''}" onclick="setEchoLook('${storeKey}','${val}')">${cur === val ? '&#10003; ' : ''}${label}</button>`).join("");
}

// Bottom navbar names: hidden by default, shown when the user turns them on in Settings.
function applyNavLabels() {
  const bNav = document.getElementById("bottom-nav");
  if (!bNav) return;
  bNav.classList.toggle("show-labels", Boolean(emu.navLabels));
  bNav.querySelectorAll(".bnav-item").forEach((b) => {
    if (!b.dataset.navName) {
      const t = b.querySelector(":scope > span:not(.bnav-ico)");
      b.dataset.navName = (t ? t.textContent : (b.getAttribute("aria-label") || b.dataset.tab || "")).trim();
    }
    if (b.dataset.navName && !b.hasAttribute("aria-label")) b.setAttribute("aria-label", b.dataset.navName);
    if (b.dataset.navName) b.title = b.dataset.navName;
  });
}
window.setNavLabels = (on) => {
  emu.navLabels = Boolean(on);
  try { localStorage.setItem("echo.navLabels", emu.navLabels ? "1" : "0"); } catch (e) {}
  applyNavLabels();
  echoApplyLook();
  renderCurrentView();
};
try { emu.navLabels = localStorage.getItem("echo.navLabels") === "1"; } catch (e) { emu.navLabels = false; }
applyNavLabels();
echoApplyLook();

document.querySelectorAll(".bnav-item[data-tab]").forEach((b) => b.addEventListener("click", () => window.openRoute(b.dataset.tab)));
document.getElementById("btn-hamburger").addEventListener("click", () => document.getElementById("hamburger-sheet").classList.remove("hidden"));
document.getElementById("btn-close-sheet").addEventListener("click", () => document.getElementById("hamburger-sheet").classList.add("hidden"));
document.querySelectorAll("#hamburger-sheet [data-route]").forEach((r) => r.addEventListener("click", () => window.openRoute(r.dataset.route)));

const _bindOpt = (id, ev, fn) => {
  const el = document.getElementById(id);
  if (el) el.addEventListener(ev, fn);
};
_bindOpt("emu-width", "change", (e) => {
  const pf = document.getElementById("phone-frame");
  pf.classList.remove("w320", "w360", "w412");
  pf.classList.add("w" + e.target.value);
});
window.setEmulatorOrientation = (mode, isManual = true) => {
  const pf = document.getElementById("phone-frame");
  if (!pf) return;
  const toLand = mode === "landscape";
  if (isManual) emu.userManualOrient = true;
  pf.classList.toggle("landscape-mode", toLand);
  const sel = document.getElementById("emu-orient");
  if (sel) sel.value = toLand ? "landscape" : "portrait";
  document.querySelectorAll("[data-orient-btn]").forEach((btn) => {
    btn.classList.toggle("active", btn.dataset.orientBtn === (toLand ? "landscape" : "portrait"));
  });
  emu.alertsTrayOpen = false;
  emu.quickOverflowOpen = false;
  emu.landscapeNavVisible = true;
  emu.headerDrawerVisible = true;
  if (emu.data) {
    emu.autoplayHold = true; // turning the screen must never start a video
    if (document.getElementById("df-player-card") && typeof window.dfRefreshOrientationInPlace === "function") {
      window.dfRefreshOrientationInPlace();
    } else {
      renderCurrentView();
    }
  }
  if (toLand) {
    scheduleLandscapeNavAutoHide();
    scheduleHeaderAutoHide();
  }
};
window.toggleEmulatorOrientation = () => {
  window.setEmulatorOrientation(isLandscapeMode() ? "portrait" : "landscape", true);
};
_bindOpt("emu-orient", "change", (e) => {
  window.setEmulatorOrientation(e.target.value, true);
});
(function bindMobileLandscapeMedia() {
  const mq = window.matchMedia("(orientation: landscape) and (max-height: 540px)");
  const sync = () => {
    const devPanel = document.querySelector(".dev-panel");
    const panelVisible = devPanel && getComputedStyle(devPanel).display !== "none";
    if (panelVisible || emu.userManualOrient) return; // Desktop preview / manual toggle controls orientation
    window.setEmulatorOrientation(mq.matches ? "landscape" : "portrait", false);
  };
  sync();
  if (mq.addEventListener) mq.addEventListener("change", sync);
  window.addEventListener("resize", sync);
})();
(function bindLandscapeNavReveal() {
  const pill = document.getElementById("land-nav-edge-pill");
  if (pill) {
    pill.addEventListener("click", (e) => {
      e.stopPropagation();
      emu.landscapeNavVisible = true;
      syncLandscapeChrome();
      scheduleLandscapeNavAutoHide();
    });
  }
})();
_bindOpt("emu-font-200", "change", (e) => document.getElementById("phone-frame").classList.toggle("font-200", e.target.checked));
_bindOpt("emu-offline", "change", (e) => { emu.offline = e.target.checked; renderCurrentView(); });
_bindOpt("emu-tsl-fail", "change", (e) => { emu.tslFail = e.target.checked; renderCurrentView(); });
_bindOpt("emu-emergency-active", "change", (e) => {
  emu.emergencyActive = e.target.checked;
  const hasVerifiedEmergency = emu.emergencyActive && emu.data && emu.data.active_notice && emu.data.active_notice.verified;
  document.getElementById("alert-nav-dot").style.display = hasVerifiedEmergency ? "inline-block" : "none";
  renderCurrentView();
});
window.toggleSystemLiveTrigger = () => {
  emu.systemLiveTriggered = !emu.systemLiveTriggered;
  const chk = document.getElementById("emu-system-live-trigger");
  if (chk) chk.checked = emu.systemLiveTriggered;
  const watchDot = document.getElementById("watch-live-dot");
  if (watchDot) watchDot.style.display = emu.systemLiveTriggered ? "inline-block" : "none";
  renderCurrentView();
};
_bindOpt("emu-system-live-trigger", "change", (e) => {
  emu.systemLiveTriggered = Boolean(e.target.checked);
  const watchDot = document.getElementById("watch-live-dot");
  if (watchDot) watchDot.style.display = emu.systemLiveTriggered ? "inline-block" : "none";
  renderCurrentView();
});
_bindOpt("emu-amber-state", "change", (e) => { emu.amberOverride = e.target.value; renderCurrentView(); });
_bindOpt("btn-emu-refresh", "click", () => fetchHome(emu.selectedCategory, { forceRender: true }));

let autoPollTimer = setInterval(() => {
  if (!emu.offline) fetchHome();
}, 6000);

_bindOpt("emu-autopoll", "change", (e) => {
  if (autoPollTimer) clearInterval(autoPollTimer);
  autoPollTimer = e.target.checked
    ? setInterval(() => { if (!emu.offline) fetchHome(); }, 6000)
    : null;
});

// Gentle swipe-up from bottom edge reveals collapsed Bottom Nav Bar during Inclusafe Alert mode
(function bindPageSwipe() {
  const vp = document.getElementById("app-viewport");
  if (!vp) return;
  vp.style.touchAction = "pan-y";
  // Order follows the bottom bar, then the menu: Home, Alerts, Learn, Watch, Saved, Settings
  const pages = ["Home", "Alerts", "Learn", "Watch", "saved", "settings"];
  let sx = null;
  let sy = null;
  let blocked = false;
  vp.addEventListener("pointerdown", (e) => {
    sx = e.clientX;
    sy = e.clientY;
    blocked = Boolean(e.target.closest(".stories-swipe-track, .comm-filter-row, .nav-carousel, .quick-carousel, input, textarea, select, video"));
  });
  vp.addEventListener("pointerup", (e) => {
    if (sx === null) return;
    const dx = e.clientX - sx;
    const dy = e.clientY - sy;
    sx = null;
    if (blocked || isLandscapeMode() || Math.abs(dx) < 70 || Math.abs(dx) < Math.abs(dy) * 1.6) return;
    if (hasVerifiedEmergency() && !isAlertLocallyMinimized() && emu.alertDrawerExpanded) return;
    const cur = emu.currentView === "you" ? "settings" : emu.currentView;
    const i = pages.indexOf(cur);
    if (i < 0) return;
    const next = dx < 0 ? pages[i + 1] : pages[i - 1];
    if (next) window.openRoute(next);
  });
  vp.addEventListener("pointercancel", () => { sx = null; });
})();
(function bindBottomEdgeSwipe() {
  const pullHandle = document.getElementById("nav-pull-handle");
  const viewport = document.getElementById("app-viewport");
  const bNav = document.getElementById("bottom-nav");
  let startY = null;

  const beginSwipe = (y) => { startY = y; };
  const trackSwipe = (y) => {
    if (startY === null) return;
    if (emu.alertDrawerExpanded && startY - y > 18) {
      emu.bottomNavRevealed = true;
      startY = null;
      renderCurrentView();
    }
  };
  const endSwipe = () => { startY = null; };

  if (pullHandle) {
    pullHandle.addEventListener("click", () => {
      emu.bottomNavRevealed = true;
      renderCurrentView();
    });
    pullHandle.addEventListener("touchstart", (e) => beginSwipe(e.touches[0].clientY), { passive: true });
    pullHandle.addEventListener("touchmove", (e) => trackSwipe(e.touches[0].clientY), { passive: true });
    pullHandle.addEventListener("touchend", endSwipe);
    pullHandle.addEventListener("mousedown", (e) => beginSwipe(e.clientY));
    window.addEventListener("mousemove", (e) => trackSwipe(e.clientY));
    window.addEventListener("mouseup", endSwipe);
  }
  if (viewport) {
    viewport.addEventListener("touchstart", (e) => {
      const rect = viewport.getBoundingClientRect();
      if (e.touches[0].clientY >= rect.bottom - 56) beginSwipe(e.touches[0].clientY);
    }, { passive: true });
    viewport.addEventListener("touchmove", (e) => trackSwipe(e.touches[0].clientY), { passive: true });
  }
  if (bNav) {
    let navStartY = null;
    bNav.addEventListener("touchstart", (e) => { navStartY = e.touches[0].clientY; }, { passive: true });
    bNav.addEventListener("touchmove", (e) => {
      if (navStartY !== null && emu.alertDrawerExpanded && e.touches[0].clientY - navStartY > 20) {
        emu.bottomNavRevealed = false;
        navStartY = null;
        renderCurrentView();
      }
    }, { passive: true });
  }
})();

const _initTab = new URLSearchParams(window.location.search).get("tab");
if (_initTab && ["Home", "Alerts", "Watch", "sos", "saved", "settings", "you", "categories", "listener"].includes(_initTab)) {
  emu.currentView = _initTab;
}

// =========================================================================
// DHH MULTI-MODAL NOTIFICATIONS, WEB AMBIENT SOUND LISTENER & SSE SYNC
// =========================================================================
window._echoDeviceId = localStorage.getItem("echo_web_device_id") || ("web-" + Math.random().toString(36).slice(2, 10));
localStorage.setItem("echo_web_device_id", window._echoDeviceId);
window._echoDeviceToken = localStorage.getItem("echo_web_device_token") || "";

window.requestDhhNotifications = async () => {
  if ("Notification" in window) {
    const perm = await Notification.requestPermission();
    if (perm === "granted") {
      new Notification("Echo Alert DHH Notifications Active", {
        body: "Emergency, Weather, Traffic, Utilities & Ambient Sound alerts are enabled."
      });
    }
  }
};

window.fireDhhVisualNotification = (title, body, urgent = false) => {
  if (navigator.vibrate) {
    navigator.vibrate(urgent ? [500, 180, 500, 180, 700] : [200, 120, 200]);
  }
  if ("Notification" in window && Notification.permission === "granted") {
    try { new Notification(title, { body }); } catch {}
  }
  const phone = document.querySelector(".phone-frame") || document.body;
  phone.style.boxShadow = urgent
    ? "0 0 0 4px #ef4444, 0 0 28px rgba(239,68,68,0.65)"
    : "0 0 0 3px #38bdf8, 0 0 20px rgba(56,189,248,0.45)";
  setTimeout(() => { phone.style.boxShadow = ""; }, urgent ? 3200 : 1800);
};

// Web Audio API Ambient Sound Listener
const ambientState = {
  listening: false,
  db: 0,
  hz: 0,
  threshold: 58,
  activeAlert: null,
  history: [],
  audioCtx: null,
  stream: null,
  rafId: null,
  lastTrigger: 0,
};

window.toggleWebAmbientListener = async () => {
  if (ambientState.listening) {
    ambientState.listening = false;
    if (ambientState.rafId) cancelAnimationFrame(ambientState.rafId);
    if (ambientState.stream) ambientState.stream.getTracks().forEach((t) => t.stop());
    if (ambientState.audioCtx) try { await ambientState.audioCtx.close(); } catch {}
    ambientState.db = 0;
    renderCurrentView();
    return;
  }
  try {
    const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    const ctx = new AudioCtx();
    const src = ctx.createMediaStreamSource(stream);
    const analyser = ctx.createAnalyser();
    analyser.fftSize = 2048;
    src.connect(analyser);
    ambientState.stream = stream;
    ambientState.audioCtx = ctx;
    ambientState.listening = true;
    const timeData = new Float32Array(analyser.fftSize);
    const freqData = new Uint8Array(analyser.frequencyBinCount);
    const step = () => {
      if (!ambientState.listening) return;
      analyser.getFloatTimeDomainData(timeData);
      analyser.getByteFrequencyData(freqData);
      let sum = 0;
      for (let i = 0; i < timeData.length; i++) sum += timeData[i] * timeData[i];
      const rms = Math.sqrt(sum / timeData.length);
      const db = rms > 0.0001 ? Math.max(0, Math.min(100, Math.round(20 * Math.log10(rms) + 96))) : 0;
      let maxBin = 0, maxVal = 0;
      for (let i = 2; i < freqData.length; i++) {
        if (freqData[i] > maxVal) { maxVal = freqData[i]; maxBin = i; }
      }
      const hz = Math.round((maxBin * ctx.sampleRate) / analyser.fftSize);
      ambientState.db = db;
      ambientState.hz = hz;
      const bar = document.getElementById("web-amb-bar");
      const lbl = document.getElementById("web-amb-readout");
      if (bar) bar.style.width = `${db}%`;
      if (lbl) lbl.textContent = `${db} dB • ${hz} Hz`;
      const now = Date.now();
      if (db >= ambientState.threshold && now - ambientState.lastTrigger > 4500) {
        ambientState.lastTrigger = now;
        let label = "Loud Environmental Sound", urgent = false, guidance = "Loud ambient sound detected nearby.";
        if (hz >= 2600 && hz <= 4000) { label = "Smoke / Fire Alarm"; urgent = true; guidance = "High-pitched alarm tone detected. Check for smoke or fire immediately."; }
        else if (hz >= 650 && hz <= 1850 && db >= ambientState.threshold + 6) { label = "Emergency Siren"; urgent = true; guidance = "Emergency siren frequency detected nearby."; }
        else if (hz >= 340 && hz <= 640) { label = "Vehicle Horn / Hazard"; urgent = false; guidance = "Sustained horn or low-frequency hazard sound detected."; }
        else { label = "Doorbell / Knock / Call"; urgent = false; guidance = "Sharp knock, chime, or voice call detected nearby."; }
        const ev = { label, urgent, guidance, db, hz, time: new Date().toLocaleTimeString() };
        ambientState.activeAlert = ev;
        ambientState.history = [ev, ...ambientState.history].slice(0, 15);
        window.fireDhhVisualNotification(`Sound Alert: ${label}`, `${guidance} (${db} dB)`, urgent);
        if (emu.currentView === "listener") renderCurrentView();
      }
      ambientState.rafId = requestAnimationFrame(step);
    };
    renderCurrentView();
    ambientState.rafId = requestAnimationFrame(step);
  } catch (err) {
    alert("Microphone permission is required for Ambient Sound Listener: " + (err?.message || "denied"));
  }
};

window.simulateWebAmbient = (kind) => {
  const map = {
    smoke: { label: "Smoke / Fire Alarm", urgent: true, guidance: "High-pitched alarm tone detected. Check for smoke or fire immediately.", db: 86, hz: 3180 },
    siren: { label: "Emergency Siren", urgent: true, guidance: "Emergency vehicle or civic siren detected nearby.", db: 82, hz: 1180 },
    doorbell: { label: "Doorbell / Knock", urgent: false, guidance: "Sharp knock or doorbell chime detected.", db: 68, hz: 880 },
  };
  const m = map[kind] || map.doorbell;
  const ev = { ...m, time: new Date().toLocaleTimeString() };
  ambientState.activeAlert = ev;
  ambientState.history = [ev, ...ambientState.history].slice(0, 15);
  window.fireDhhVisualNotification(`Sound Alert: ${ev.label}`, ev.guidance, ev.urgent);
  renderCurrentView();
};

window.renderAmbientListenerView = () => {
  const a = ambientState.activeAlert;
  const isUrgent = Boolean(a && a.urgent);
  const flashOn = emu.data?.preferences?.flash_enabled !== false;
  const vibeOn = emu.data?.preferences?.vibrate_enabled !== false;
  const recentRows = ambientState.history.length ? ambientState.history : [
    { label: "Doorbell Ring", db: 62, time: "2m ago", urgent: false, guidance: "Front entrance chime" },
    { label: "Knock at Door", db: 58, time: "18m ago", urgent: false, guidance: "Rhythmic knock detected" },
    { label: "Fire Alarm Test", db: 79, time: "Yesterday", urgent: false, guidance: "Routine building check" }
  ];
  return `${renderMasthead()}<div class="echo-listener-shell">
    <div class="el-head-row">
      <h2 class="el-title">Echo Listener</h2>
      <span class="el-live-pill ${ambientState.listening || a ? 'on' : ''}">&#9679; ${ambientState.listening ? 'LIVE' : (a ? 'ALERT' : 'READY')}</span>
    </div>

    <div class="el-radar-card ${isUrgent ? 'urgent' : (ambientState.listening ? 'active' : '')}">
      <div class="el-radar-rings">
        <div class="el-radar-core">${isUrgent ? '&#128680;' : '&#127908;'}</div>
      </div>
      <div class="el-radar-title">${a ? escSvg(a.label).toUpperCase() : (ambientState.listening ? 'LISTENING QUIETLY' : 'AMBIENT LISTENER STANDBY')}</div>
      <div class="el-radar-sub" id="web-amb-readout">${a ? `${a.db} dB &bull; High Confidence &bull; ${isUrgent ? '3&times; Long Vibration' : 'Gentle Pulse'}` : `${ambientState.db} dB &bull; ${ambientState.hz} Hz &bull; Tap below to start mic`}</div>
      <div class="el-meter-track"><div id="web-amb-bar" class="el-meter-fill" style="width:${Math.min(100, Math.max(8, ambientState.db))}%"></div></div>
      ${a ? `<button type="button" class="el-ack-btn" onclick="ambientState.activeAlert=null; renderCurrentView();">&#10003; Acknowledge Alert</button>` : ''}
      <div class="el-btn-row">
        <button type="button" class="el-primary-btn" onclick="window.toggleWebAmbientListener()">${ambientState.listening ? 'Stop Mic' : 'Start Mic Listener'}</button>
        <button type="button" class="el-sim-btn" onclick="window.simulateWebAmbient('siren')">Test Siren</button>
        <button type="button" class="el-sim-btn" onclick="window.simulateWebAmbient('doorbell')">Doorbell</button>
      </div>
    </div>

    <div class="el-toggle-grid">
      <button type="button" class="el-toggle-tile ${flashOn ? 'on' : ''}" onclick="setPref('flash_enabled', ${flashOn ? 'false' : 'true'})">
        <span class="el-t-ico">&#9728;</span>
        <span class="el-t-lbl">LED Flash</span>
        <strong class="el-t-st">${flashOn ? 'ON' : 'OFF'}</strong>
      </button>
      <button type="button" class="el-toggle-tile ${vibeOn ? 'on' : ''}" onclick="setPref('vibrate_enabled', ${vibeOn ? 'false' : 'true'})">
        <span class="el-t-ico">&#128243;</span>
        <span class="el-t-lbl">Strong Vibe</span>
        <strong class="el-t-st">${vibeOn ? 'ON' : 'OFF'}</strong>
      </button>
      <button type="button" class="el-toggle-tile on" onclick="showToast && showToast('Smartwatch haptic mirror synced','info')">
        <span class="el-t-ico">&#8986;</span>
        <span class="el-t-lbl">Watch Sync</span>
        <strong class="el-t-st">ON</strong>
      </button>
    </div>

    <div class="el-history-card">
      <div class="el-hist-head">Recent Environmental Sounds</div>
      ${recentRows.map((h) => `
        <div class="el-hist-row">
          <span class="el-hist-ico ${h.urgent ? 'urgent' : ''}">${h.urgent ? '&#9888;' : '&#128276;'}</span>
          <div class="el-hist-body">
            <strong>${escSvg(h.label)}</strong> <span>&mdash; ${escSvg(h.time)}</span>
            <div class="el-hist-sub">${escSvg(h.guidance || `${h.db} dB`)}</div>
          </div>
        </div>
      `).join("")}
    </div>
  </div>`;
};

// Secure Remote Device Registration + Real-Time SSE Push
(async function initSecureRemoteSync() {
  try {
    const tokenNow = await window.EchoAuth.deviceToken();
    if (tokenNow) {
      window._echoDeviceToken = tokenNow;
      if (window.EventSource) {
        const es = window.EchoAuth.openEventSource();
        ["alert_published", "alert_cancelled", "config_updated", "conditions_updated", "story_published"].forEach((evt) => {
          es.addEventListener(evt, (e) => {
            if (evt === "alert_published") {
              try {
                const p = JSON.parse(e.data);
                window.fireDhhVisualNotification(`EMERGENCY: ${p.title || "Verified Alert"}`, p.region || "Follow official guidance.", true);
              } catch {}
            }
            fetchHome(emu.selectedCategory, { forceRender: true });
          });
        });
      }
    }
  } catch {}
})();

fetchHome();


// ---- Clickable See All & Sleek Video Controls ----
window.toggleAllStories = () => {
  emu.showAllStories = !emu.showAllStories;
  emu.storiesHorizontal = !emu.showAllStories;
  if (emu.showAllStories) emu.expandedRightSection = "top_stories";
  renderCurrentView();
  const feed = document.getElementById("home-stage-feed");
  if (feed) feed.scrollIntoView({ behavior: "smooth", block: "start" });
};

function _fmtVcTime(sec) {
  if (!Number.isFinite(sec) || sec < 0) return "0:00";
  const m = Math.floor(sec / 60);
  const s = Math.floor(sec % 60);
  return `${m}:${String(s).padStart(2, "0")}`;
}

window.bindEchoVideoControls = (sid) => {
  const v = document.getElementById(`vid-${sid}`);
  if (!v || v.dataset.vcBound === "1") return;
  v.dataset.vcBound = "1";
  const syncUi = () => {
    const sc = document.getElementById(`vc-scrub-${sid}`);
    const tm = document.getElementById(`vc-time-${sid}`);
    const pb = document.getElementById(`vc-play-${sid}`);
    const mb = document.getElementById(`vc-mute-${sid}`);
    const dur = Number.isFinite(v.duration) && v.duration > 0 ? v.duration : 0;
    const cur = v.currentTime || 0;
    if (sc && dur > 0) sc.value = String(Math.round((cur / dur) * 100));
    if (tm) tm.textContent = `${_fmtVcTime(cur)} / ${_fmtVcTime(dur)}`;
    if (pb) pb.innerHTML = v.paused ? "&#9654;" : "&#10074;&#10074;";
    if (mb) mb.innerHTML = v.muted ? "&#128263;" : "&#128266;";
  };
  v.addEventListener("timeupdate", syncUi);
  v.addEventListener("loadedmetadata", syncUi);
  v.addEventListener("play", syncUi);
  v.addEventListener("pause", syncUi);
  v.addEventListener("volumechange", syncUi);
  syncUi();
};

window.vcTogglePlay = (sid) => {
  const v = document.getElementById(`vid-${sid}`);
  if (!v) { togglePlayStream(sid); return; }
  if (v.paused) {
    v.muted = false;
    v.volume = 1.0;
    v.play().catch(() => {});
    emu.pausedStreams[sid] = false;
  } else {
    v.pause();
    emu.pausedStreams[sid] = true;
  }
  const mb = document.getElementById(`vc-mute-${sid}`);
  if (mb) mb.innerHTML = v.muted
    ? '<svg viewBox="0 0 24 24" width="17" height="17" fill="none"><path d="M11 5.5L6.5 9H3.5v6h3l4.5 3.5v-13Z" stroke="currentColor" stroke-width="1.75" stroke-linejoin="round"/><path d="M16 9.5l5 5M21 9.5l-5 5" stroke="currentColor" stroke-width="1.75" stroke-linecap="round"/></svg>'
    : '<svg viewBox="0 0 24 24" width="17" height="17" fill="none"><path d="M11 5.5L6.5 9H3.5v6h3l4.5 3.5v-13Z" stroke="currentColor" stroke-width="1.75" stroke-linejoin="round"/><path d="M15.5 8.8a4.5 4.5 0 0 1 0 6.4M18.2 6.2a8.2 8.2 0 0 1 0 11.6" stroke="currentColor" stroke-width="1.75" stroke-linecap="round"/></svg>';
};

window.vcSeekBy = (sid, delta) => {
  const v = document.getElementById(`vid-${sid}`);
  if (!v) return;
  const dur = Number.isFinite(v.duration) ? v.duration : 9999;
  v.currentTime = Math.max(0, Math.min(dur, (v.currentTime || 0) + delta));
};

window.vcScrubTo = (sid, pct) => {
  const v = document.getElementById(`vid-${sid}`);
  if (!v || !Number.isFinite(v.duration) || v.duration <= 0) return;
  v.currentTime = (Number(pct) / 100) * v.duration;
};

window.vcToggleMute = (sid) => {
  const v = document.getElementById(`vid-${sid}`);
  if (!v) return;
  v.muted = !v.muted;
  if (!v.muted) v.volume = 1.0;
  const mb = document.getElementById(`vc-mute-${sid}`);
  if (mb) mb.innerHTML = v.muted
    ? '<svg viewBox="0 0 24 24" width="17" height="17" fill="none"><path d="M11 5.5L6.5 9H3.5v6h3l4.5 3.5v-13Z" stroke="currentColor" stroke-width="1.75" stroke-linejoin="round"/><path d="M16 9.5l5 5M21 9.5l-5 5" stroke="currentColor" stroke-width="1.75" stroke-linecap="round"/></svg>'
    : '<svg viewBox="0 0 24 24" width="17" height="17" fill="none"><path d="M11 5.5L6.5 9H3.5v6h3l4.5 3.5v-13Z" stroke="currentColor" stroke-width="1.75" stroke-linejoin="round"/><path d="M15.5 8.8a4.5 4.5 0 0 1 0 6.4M18.2 6.2a8.2 8.2 0 0 1 0 11.6" stroke="currentColor" stroke-width="1.75" stroke-linecap="round"/></svg>';
};

window.isWideVideoControls = () => {
  try { return localStorage.getItem("echo.wideVideoControls") === "1"; } catch { return false; }
};
window.setWideVideoControls = (on) => {
  try { localStorage.setItem("echo.wideVideoControls", on ? "1" : "0"); } catch {}
  document.body.classList.toggle("wide-video-controls", Boolean(on));
  renderCurrentView();
};
document.body.classList.toggle("wide-video-controls", window.isWideVideoControls());

window._echoFsState = null;
window.vcFullscreen = async (sid) => {
  const v = document.getElementById(`vid-${sid}`);
  if (!v) return;
  const bezel = document.querySelector(".phone-bezel");
  const target = v.parentElement || v;
  if (document.fullscreenElement) {
    await document.exitFullscreen?.().catch(() => {});
    return;
  }
  const wasPortrait = bezel ? !bezel.classList.contains("landscape-mode") : (window.innerHeight > window.innerWidth);
  window._echoFsState = {
    sid,
    wasPortrait,
    currentTime: v.currentTime || 0,
    paused: v.paused,
    muted: v.muted,
    playbackRate: v.playbackRate || 1.0,
  };
  // Auto-reorient portrait -> landscape with state persistence
  if (wasPortrait && bezel) {
    bezel.classList.add("landscape-mode");
    const oriBtn = document.getElementById("emu-orientation");
    if (oriBtn) oriBtn.textContent = "Landscape";
    if (typeof syncLandscapeChrome === "function") syncLandscapeChrome();
  }
  try {
    await (target.requestFullscreen || target.webkitRequestFullscreen || v.requestFullscreen)?.call(target);
  } catch {}
  try {
    if (screen.orientation && screen.orientation.lock) {
      await screen.orientation.lock("landscape");
    }
  } catch {}
  // Restore exact playback state after orientation/fullscreen shift
  setTimeout(() => {
    const vNow = document.getElementById(`vid-${sid}`) || v;
    if (vNow && window._echoFsState) {
      try { vNow.currentTime = window._echoFsState.currentTime; } catch {}
      vNow.muted = window._echoFsState.muted;
      vNow.playbackRate = window._echoFsState.playbackRate;
      if (!window._echoFsState.paused && vNow.paused) vNow.play().catch(() => {});
    }
  }, 120);
};

document.addEventListener("fullscreenchange", () => {
  if (!document.fullscreenElement && window._echoFsState) {
    const st = window._echoFsState;
    window._echoFsState = null;
    try { screen.orientation?.unlock?.(); } catch {}
    const bezel = document.querySelector(".phone-bezel");
    if (st.wasPortrait && bezel) {
      bezel.classList.remove("landscape-mode");
      const oriBtn = document.getElementById("emu-orientation");
      if (oriBtn) oriBtn.textContent = "Portrait";
      if (typeof syncLandscapeChrome === "function") syncLandscapeChrome();
    }
    setTimeout(() => {
      const vNow = document.getElementById(`vid-${st.sid}`);
      if (vNow) {
        try { vNow.currentTime = st.currentTime; } catch {}
        vNow.muted = st.muted;
        vNow.playbackRate = st.playbackRate;
        if (!st.paused && vNow.paused) vNow.play().catch(() => {});
      }
    }, 100);
  }
});
