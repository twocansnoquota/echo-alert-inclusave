const ECHO_BASE = window.location.pathname.startsWith("/echo-alert") ? "/echo-alert" : "";
function echoUrl(u) {
  if (!u || /^https?:\/\//i.test(u)) return u;
  return (u.startsWith("/") && ECHO_BASE && !u.startsWith(ECHO_BASE + "/")) ? `${ECHO_BASE}${u}` : u;
}
function esc(s) {
  return String(s ?? "").replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]));
}
function fmtTime(sec) {
  const s = Math.max(0, Math.floor(Number(sec) || 0));
  const m = Math.floor(s / 60);
  const r = s % 60;
  return `${String(m).padStart(2, "0")}:${String(r).padStart(2, "0")}`;
}

const DEFAULT_STORY_ID = "3f9a1102-1122-4455-8899-abcdef010000";

const p2State = {
  homeData: null,
  stories: [],
  story: null,
  learningPack: null,
  savedLearning: [],
  mode: "study_sign",     // "play_together" | "study_sign" | "study_video"
  tab: "meaning",         // "meaning" | "english" | "tsl" | "more"
  focusPane: "split",     // "split" | "news" | "sign"
  segIdx: 0,
  activeKeywordIdx: null, // null = full segment, 0..3 = focused keyword
  studySpeed: 1.0,
  ccEnabled: true,
  loopSegment: false,
  loopVideo: false,
  isPlaying: false,
  previewPlaying: false,
  quizAnswered: {},
};

let _toastTimer = null;
function showToast(msg) {
  const el = document.getElementById("p2-toast");
  if (!el) return;
  el.textContent = msg;
  el.classList.remove("hidden");
  clearTimeout(_toastTimer);
  _toastTimer = setTimeout(() => el.classList.add("hidden"), 2600);
}

function getActiveSegment() {
  const segs = (p2State.learningPack && p2State.learningPack.segments) || [];
  if (!segs.length) return null;
  const idx = Math.max(0, Math.min(segs.length - 1, p2State.segIdx));
  p2State.segIdx = idx;
  return segs[idx];
}

function isCurrentSegmentSaved() {
  const seg = getActiveSegment();
  if (!p2State.story || !seg) return false;
  return p2State.savedLearning.some(
    (x) => x.story_id === p2State.story.story_id && x.cue_id === seg.cue_id
  );
}

function getSavedItemForCurrent() {
  const seg = getActiveSegment();
  if (!p2State.story || !seg) return null;
  return p2State.savedLearning.find(
    (x) => x.story_id === p2State.story.story_id && x.cue_id === seg.cue_id
  ) || null;
}

async function loadSavedLearning() {
  try {
    const res = await fetch(echoUrl("/v1/wrapper/learning"));
    if (res.ok) {
      const data = await res.json();
      p2State.savedLearning = data.items || [];
    }
  } catch (_) {}
  renderSavedIndicators();
}

function renderSavedIndicators() {
  const cnt = p2State.savedLearning.length;
  const badge = document.getElementById("p2-nav-saved-badge");
  if (badge) {
    badge.textContent = String(cnt);
    badge.classList.toggle("hidden", cnt === 0);
  }
  const sideCnt = document.getElementById("p2-side-saved-cnt");
  if (sideCnt) sideCnt.textContent = String(cnt);

  const sideList = document.getElementById("p2-side-saved-list");
  if (sideList) {
    sideList.innerHTML = cnt
      ? p2State.savedLearning
          .map(
            (it) => `
          <div class="p2-side-saved-item">
            <div style="min-width:0;cursor:pointer" onclick="openSavedLearningItem('${esc(it.story_id)}','${esc(it.cue_id)}')">
              <strong>${esc(it.headline)}</strong>
              <span>${esc(it.sign_language)} &middot; ${esc(it.segment_label)}${it.keyword_focus ? ` &middot; ${esc(it.keyword_focus)}` : ""}</span>
            </div>
            <button type="button" class="p2-mini-del" title="Remove" onclick="removeLearningItem('${esc(it.item_id)}')">&times;</button>
          </div>`
          )
          .join("")
      : '<span style="font-size:0.72rem;color:#94a3b8">No segments saved yet. Tap "Add to My Learning".</span>';
  }

  const saveBtn = document.getElementById("p2-btn-add-learning");
  const saveLbl = document.getElementById("p2-save-label");
  const saved = isCurrentSegmentSaved();
  if (saveBtn) saveBtn.classList.toggle("saved", saved);
  if (saveLbl) saveLbl.textContent = saved ? "In My Learning \u2713" : "Add to My Learning";
}

window.removeLearningItem = async (itemId) => {
  await fetch(echoUrl(`/v1/wrapper/learning/${encodeURIComponent(itemId)}`), { method: "DELETE" });
  await loadSavedLearning();
  showToast("Removed from My Learning");
};

window.openSavedLearningItem = async (storyId, cueId) => {
  closeSheet();
  await loadStory(storyId);
  const segs = (p2State.learningPack && p2State.learningPack.segments) || [];
  const idx = segs.findIndex((s) => s.cue_id === cueId);
  if (idx >= 0) {
    p2State.segIdx = idx;
    p2State.activeKeywordIdx = null;
    renderLearningPanels();
    replayActiveSegment(true);
  }
};

async function loadInitialFeed() {
  const res = await fetch(echoUrl("/v1/wrapper/home?category=Latest"), {
    headers: { "X-Echo-Mode": "SIMULATED" },
  });
  const home = await res.json();
  p2State.homeData = home;
  const menuAlertBadge = document.getElementById("alert-nav-dot");
  if (menuAlertBadge) {
    const hasAlert = Boolean(home.active_notice && home.active_notice.verified);
    menuAlertBadge.classList.toggle("hidden", !hasAlert);
  }

  const byId = new Map();
  [...(home.lead_stories || []), ...(home.top_stories || [])].forEach((s) => {
    if (!byId.has(s.story_id)) byId.set(s.story_id, s);
  });
  p2State.stories = Array.from(byId.values());

  const sel = document.getElementById("p2-story-select");
  if (sel) {
    sel.innerHTML = p2State.stories
      .map((s) => `<option value="${esc(s.story_id)}">${esc(s.headline)}</option>`)
      .join("");
  }

  const params = new URLSearchParams(window.location.search);
  const reqStory = params.get("story") || DEFAULT_STORY_ID;

  await loadSavedLearning();
  await loadStory(reqStory);
  if (!p2State.story || p2State.story.story_id !== reqStory) {
    const fallback = p2State.stories[0] ? p2State.stories[0].story_id : DEFAULT_STORY_ID;
    await loadStory(fallback);
  }
}

const ALERTS_LEARN_FALLBACK = {
  "alerts-learn-weather": {
    story_id: "alerts-learn-weather",
    mode: "SIMULATED",
    category_slug: "Weather",
    headline: "Weather Briefing (TSL): Understanding Rainfall & Flood Warnings",
    summary: "What does a heavy rainfall warning mean? Learn TSL signs for rain, floodwater, wind, and moving to higher ground.",
    body_markdown: "Heavy rainfall alerts warn residents about rising water in low-lying parishes. Use this lesson to study the TSL signs and plain-English meanings.",
    image_url: "/assets/alerts/ah_situation_bg.jpg",
    image_alt_text: "South Trinidad weather briefing view",
    duration_sec: 8,
    tsl_track_id: "tsl-alerts-weather",
    tsl_status: "DEAF_PANEL_APPROVED",
    stream_url: "/assets/alerts/ah_weather_tsl_presenter.jpg",
    video_clip_url: "",
    is_breaking: false,
    is_live: false,
    is_live_stream: false,
    show_live_badge: false,
    learning_pack: {
      story_id: "alerts-learn-weather",
      sign_language: "TSL",
      gate_status: "VERIFIED_STREAMABLE",
      segment_count: 2,
      segments: [
        {
          cue_id: "C_001", index: 0, subject_start: 0.0, subject_end: 4.0, signer_start: 0.0, signer_end: 4.0,
          signed_verified: true, provenance: "DEAF_PANEL_VERIFIED", sign_activity_score: 0.96,
          meaning_title: "What does this mean?",
          meaning_text: "The signer is explaining: Heavy rain coming today. Watch for rising flood water.",
          english_caption: "Heavy rainfall warning: 90% chance of rain with 18 km/h east winds.",
          english_plain: "Heavy rain coming today. Watch for rising flood water.",
          tsl_gloss: "HEAVY RAIN WARNING TODAY FLOOD WATER RISE",
          tsl_grammar_note: "TSL Topic-Comment structure establishes the weather warning before the action.",
          cultural_note: "Used in Trinidad & Tobago Met Service accessible briefings.",
          preview_poster: "/assets/alerts/ah_weather_tsl_presenter.jpg",
          keywords: [
            { word: "heavy", gloss: "HEAVY", meaning: "Strong, intense rainfall" },
            { word: "rainfall", gloss: "RAIN", meaning: "Water falling from storm clouds" },
            { word: "warning", gloss: "WARNING", meaning: "Alert to take safety precautions" },
            { word: "chance", gloss: "MAYBE / %", meaning: "Likelihood of rain occurring" }
          ]
        },
        {
          cue_id: "C_002", index: 1, subject_start: 4.0, subject_end: 8.0, signer_start: 4.0, signer_end: 8.0,
          signed_verified: true, provenance: "DEAF_PANEL_VERIFIED", sign_activity_score: 0.95,
          meaning_title: "What should I do?",
          meaning_text: "Move to high ground now. Do not walk or drive through flooded roads.",
          english_caption: "Move to higher ground and avoid crossing flooded roads or drains.",
          english_plain: "Move to high ground now. Do not walk or drive in water.",
          tsl_gloss: "MOVE HIGH-GROUND NOW DO-NOT CROSS FLOOD ROAD",
          tsl_grammar_note: "Action verb follows the topic clearly with non-manual warning cues.",
          cultural_note: "Core ODPM flood-safety directive for Regions 3, 4, and 5.",
          preview_poster: "/assets/alerts/ah_weather_tsl_presenter.jpg",
          keywords: [
            { word: "higher", gloss: "HIGH-GROUND", meaning: "Elevated safe area above floodwater" },
            { word: "avoid", gloss: "DO-NOT", meaning: "Stay away from danger" },
            { word: "flooded", gloss: "FLOOD", meaning: "Covered with rising water" },
            { word: "roads", gloss: "ROAD", meaning: "Streets and main highways" }
          ]
        }
      ]
    }
  },
  "alerts-learn-traffic": {
    story_id: "alerts-learn-traffic",
    mode: "SIMULATED",
    category_slug: "Traffic",
    headline: "Learn & Know: Reading Road & Traffic Signs (English & TSL)",
    summary: "Understand Road Closure, Heavy Traffic, and Flooded Road alerts alongside TSL roadway signs.",
    body_markdown: "Learn the Trinidad & Tobago Sign Language vocabulary for road closures, detours, and flooded bypasses.",
    image_url: "/assets/story_caroni_gauge.jpg",
    image_alt_text: "Roadway and traffic conditions",
    duration_sec: 8,
    tsl_track_id: "tsl-alerts-traffic",
    tsl_status: "DEAF_PANEL_APPROVED",
    stream_url: "/assets/tsl_signer_sim.jpg",
    video_clip_url: "",
    is_breaking: false,
    is_live: false,
    is_live_stream: false,
    show_live_badge: false,
    learning_pack: {
      story_id: "alerts-learn-traffic",
      sign_language: "TSL",
      gate_status: "VERIFIED_STREAMABLE",
      segment_count: 1,
      segments: [
        {
          cue_id: "C_001", index: 0, subject_start: 0.0, subject_end: 4.0, signer_start: 0.0, signer_end: 4.0,
          signed_verified: true, provenance: "DEAF_PANEL_VERIFIED", sign_activity_score: 0.94,
          meaning_title: "What does Confirmed Road Closure mean?",
          meaning_text: "Road closed ahead near Guapo. Use another route.",
          english_caption: "Confirmed road closure on Southern Main Road near Guapo. Use alternate detour routes.",
          english_plain: "Road closed ahead near Guapo. Use another route.",
          tsl_gloss: "ROAD CLOSED CONFIRMED GUAPO DETOUR OTHER ROUTE",
          tsl_grammar_note: "Status sign (CONFIRMED) emphasizes official verification over unverified reports.",
          cultural_note: "Helps commuters distinguish Confirmed vs. Reported disruptions.",
          preview_poster: "/assets/tsl_signer_sim.jpg",
          keywords: [
            { word: "confirmed", gloss: "CONFIRMED", meaning: "Verified by officials" },
            { word: "road", gloss: "ROAD", meaning: "Street or highway" },
            { word: "closure", gloss: "CLOSED", meaning: "Blocked to vehicles" },
            { word: "detour", gloss: "OTHER-ROUTE", meaning: "Alternate safe roadway" }
          ]
        }
      ]
    }
  },
  "alerts-learn-utilities": {
    story_id: "alerts-learn-utilities",
    mode: "SIMULATED",
    category_slug: "Utilities",
    headline: "Understand Utility Terms: Outage, Low Pressure & Service Restoration",
    summary: "Learn TSL signs and plain-English meanings for electricity restoration, water pressure advisories, and telecom disruptions.",
    body_markdown: "Plain-language & TSL guide to common WASA, T&TEC, and telecom alert terms.",
    image_url: "/assets/story_studio_anchor.jpg",
    image_alt_text: "Utilities briefing",
    duration_sec: 8,
    tsl_track_id: "tsl-alerts-utilities",
    tsl_status: "DEAF_PANEL_APPROVED",
    stream_url: "/assets/pip_tsl_indo_trini.jpg",
    video_clip_url: "",
    is_breaking: false,
    is_live: false,
    is_live_stream: false,
    show_live_badge: false,
    learning_pack: {
      story_id: "alerts-learn-utilities",
      sign_language: "TSL",
      gate_status: "VERIFIED_STREAMABLE",
      segment_count: 1,
      segments: [
        {
          cue_id: "C_001", index: 0, subject_start: 0.0, subject_end: 4.0, signer_start: 0.0, signer_end: 4.0,
          signed_verified: true, provenance: "DEAF_PANEL_VERIFIED", sign_activity_score: 0.94,
          meaning_title: "What do Service Restored & Low Pressure mean?",
          meaning_text: "Power is back on. Water pressure is low in Region 3.",
          english_caption: "Electricity service restored. Water supply remains at low pressure in parts of Region 3.",
          english_plain: "Power is back on. Water pressure is low in Region 3.",
          tsl_gloss: "ELECTRICITY POWER BACK ON WATER PRESSURE LOW REGION-3",
          tsl_grammar_note: "Contrast between restored service (positive) and low pressure (caution).",
          cultural_note: "Commonly used in WASA & T&TEC service updates.",
          preview_poster: "/assets/pip_tsl_indo_trini.jpg",
          keywords: [
            { word: "electricity", gloss: "POWER", meaning: "Electrical grid supply" },
            { word: "restored", gloss: "BACK-ON", meaning: "Service working again" },
            { word: "water", gloss: "WATER", meaning: "Pipe-borne water supply" },
            { word: "low", gloss: "LOW", meaning: "Weak flow / reduced supply" }
          ]
        }
      ]
    }
  }
};

async function loadStory(storyId) {
  let story = null;
  const res = await fetch(echoUrl(`/v1/wrapper/stories/${encodeURIComponent(storyId)}`));
  if (res.ok) {
    story = await res.json();
  } else if (ALERTS_LEARN_FALLBACK[storyId]) {
    story = ALERTS_LEARN_FALLBACK[storyId];
  } else {
    return false;
  }
  p2State.story = story;
  p2State.learningPack = story.learning_pack || null;
  p2State.segIdx = 0;
  p2State.activeKeywordIdx = null;
  p2State.focusPane = "split";
  p2State.isPlaying = false;
  p2State.previewPlaying = false;

  const sel = document.getElementById("p2-story-select");
  if (sel) {
    if (!Array.from(sel.options).some((o) => o.value === story.story_id)) {
      const opt = document.createElement("option");
      opt.value = story.story_id;
      opt.textContent = story.headline;
      sel.appendChild(opt);
    }
    sel.value = story.story_id;
  }

  applyStoryToDom();
  renderLearningPanels();
  renderSavedIndicators();
  return true;
}

function hideScrubOverlays() {
  document.getElementById("p2-news-scrub-img")?.classList.add("hidden");
  document.getElementById("p2-sign-scrub-img")?.classList.add("hidden");
}

function applyStoryToDom() {
  const s = p2State.story;
  const lp = p2State.learningPack;
  if (!s) return;

  const isPosSchool = s.story_id === DEFAULT_STORY_ID;
  const brk = document.getElementById("p2-breaking-badge");
  if (brk) brk.classList.toggle("hidden", !s.is_breaking);

  const live = document.getElementById("p2-live-badge");
  if (live) live.classList.toggle("hidden", !(s.is_breaking || s.is_live_stream));

  const gate = document.getElementById("p2-gate-pill");
  const signLang = (lp && lp.sign_language) || "TSL";
  if (gate) {
    const flagged = lp && lp.gate_status === "FLAGGED_PANEL_REVIEW";
    gate.textContent = flagged ? `${signLang} PANEL REVIEW` : `${signLang} SYNCED`;
    gate.classList.toggle("flagged", Boolean(flagged));
  }

  const langBadge = document.getElementById("p2-sign-lang-badge");
  if (langBadge) langBadge.textContent = signLang;

  const hl = document.getElementById("p2-headline");
  if (hl) hl.textContent = s.headline;

  const newsVid = document.getElementById("p2-news-video");
  const signVid = document.getElementById("p2-sign-video");
  const prevVid = document.getElementById("p2-preview-video");

  const newsPoster = isPosSchool ? "./assets/p2/p2_news_poster.png" : echoUrl(s.image_url || "./assets/p2/p2_news_poster.png");
  const signPoster = isPosSchool ? "./assets/p2/p2_sign_poster.png" : echoUrl("./assets/p2/p2_sign_poster.png");

  hideScrubOverlays();
  if (newsVid) {
    newsVid.pause();
    newsVid.poster = newsPoster;
    newsVid.src = s.video_clip_url ? echoUrl(s.video_clip_url) : "";
    newsVid.load();
  }
  if (signVid) {
    signVid.pause();
    signVid.poster = signPoster;
    signVid.src = s.stream_url ? echoUrl(s.stream_url) : "";
    signVid.load();
  }
  if (prevVid) {
    prevVid.pause();
    prevVid.poster = "./assets/p2/meaning_signer_poster.png";
    prevVid.src = s.stream_url ? echoUrl(s.stream_url) : "";
    prevVid.load();
  }

  updatePlayerModeClasses();
  renderSeekMarkers();
  updateTimelineDisplay(0);
}

function updatePlayerModeClasses() {
  const frame = document.getElementById("p2-player-container");
  if (!frame) return;
  frame.classList.toggle("playing", p2State.isPlaying);
  frame.classList.toggle("mode-study-sign", p2State.mode === "study_sign");
  frame.classList.toggle("mode-study-video", p2State.mode === "study_video");
  frame.classList.toggle("focus-news", p2State.focusPane === "news");
  frame.classList.toggle("focus-sign", p2State.focusPane === "sign");

  document.querySelectorAll(".p2-mode-pill").forEach((b) => {
    const act = b.dataset.mode === p2State.mode;
    b.classList.toggle("active", act);
    b.setAttribute("aria-selected", act ? "true" : "false");
  });

  const sp = document.getElementById("p2-speed-pill");
  if (sp) sp.textContent = `${p2State.studySpeed}\u00d7 STUDY`;

  applyPlaybackRates();
}

function applyPlaybackRates() {
  const newsVid = document.getElementById("p2-news-video");
  const signVid = document.getElementById("p2-sign-video");
  const prevVid = document.getElementById("p2-preview-video");
  const rate = Number(p2State.studySpeed) || 1.0;
  if (newsVid) newsVid.playbackRate = rate;
  if (signVid) signVid.playbackRate = rate;
  if (prevVid) prevVid.playbackRate = rate;
}

function getEffectiveDuration() {
  const newsVid = document.getElementById("p2-news-video");
  if (newsVid && Number.isFinite(newsVid.duration) && newsVid.duration > 0.2) {
    return newsVid.duration;
  }
  const segs = (p2State.learningPack && p2State.learningPack.segments) || [];
  if (segs.length) {
    return Math.max(...segs.map((x) => Number(x.subject_end) || 0), 4.2);
  }
  return Number(p2State.story && p2State.story.duration_sec) || 332;
}

function renderSeekMarkers() {
  const box = document.getElementById("p2-seek-markers");
  if (!box) return;
  const segs = (p2State.learningPack && p2State.learningPack.segments) || [];
  const dur = getEffectiveDuration();
  box.innerHTML = segs
    .slice(1)
    .map((seg) => {
      const pct = Math.min(98, Math.max(2, (seg.subject_start / dur) * 100));
      return `<span class="p2-seek-tick" style="left:${pct.toFixed(1)}%"></span>`;
    })
    .join("");
}

function updateTimelineDisplay(curSec) {
  const dur = getEffectiveDuration();
  const displayCur = Math.max(0, curSec || 0);
  const showTotal = dur > 0 ? dur : 4;
  const pct = showTotal > 0 ? Math.min(100, Math.max(0, (displayCur / showTotal) * 100)) : 0;

  const td = document.getElementById("p2-time-display");
  if (td) td.textContent = `${fmtTime(displayCur)} / ${fmtTime(showTotal)}`;
  const fill = document.getElementById("p2-seek-fill");
  const thumb = document.getElementById("p2-seek-thumb");
  const track = document.getElementById("p2-seek-track");
  if (fill) fill.style.width = `${pct.toFixed(1)}%`;
  if (thumb) thumb.style.left = `${pct.toFixed(1)}%`;
  if (track) track.setAttribute("aria-valuenow", String(Math.round(pct)));
}

function syncOverlayCaptions(seg) {
  const newsCap = document.getElementById("p2-news-cap");
  const signCap = document.getElementById("p2-sign-cap");
  const show = p2State.ccEnabled && Boolean(seg) && p2State.isPlaying;
  if (newsCap) {
    newsCap.classList.toggle("visible", show);
    newsCap.classList.toggle("unsigned", Boolean(seg && !seg.signed_verified));
    newsCap.textContent = seg ? seg.english_caption : "";
  }
  if (signCap) {
    signCap.classList.toggle("visible", show);
    signCap.classList.toggle("unsigned", Boolean(seg && !seg.signed_verified));
    if (seg) {
      const signLang = (p2State.learningPack && p2State.learningPack.sign_language) || "TSL";
      signCap.innerHTML = `${esc(seg.english_plain)}<span class="p2-cap-gloss">${esc(signLang)}: ${esc(seg.tsl_gloss)}</span>`;
    }
  }
}

function renderLearningPanels() {
  const segs = (p2State.learningPack && p2State.learningPack.segments) || [];
  const seg = getActiveSegment();
  const segLbl = document.getElementById("p2-seg-label");
  if (segLbl) segLbl.textContent = segs.length ? `${p2State.segIdx + 1} / ${segs.length}` : "1 / 1";

  document.querySelectorAll(".p2-tab").forEach((b) => {
    const act = b.dataset.tab === p2State.tab;
    b.classList.toggle("active", act);
    b.setAttribute("aria-selected", act ? "true" : "false");
  });

  renderKeywords(seg);
  renderActiveTabPanel(seg);
  renderSavedIndicators();
  syncOverlayCaptions(seg);
}

function renderKeywords(seg) {
  const grid = document.getElementById("p2-keywords-grid");
  if (!grid || !seg) return;
  const auditMap = ["P2.keywords.new", "P2.keywords.school", "P2.keywords.deaf", "P2.keywords.open"];
  grid.innerHTML = (seg.keywords || [])
    .slice(0, 4)
    .map((kw, i) => {
      const act = p2State.activeKeywordIdx === i;
      return `
        <button type="button" class="p2-kw-card ${act ? "active" : ""}" data-kw-idx="${i}" data-audit-id="${auditMap[i] || ""}" onclick="selectKeyword(${i})">
          <img src="${echoUrl(kw.poster)}" alt="Sign for ${esc(kw.word)}" />
          <span class="p2-kw-label">${esc(kw.word)}</span>
        </button>`;
    })
    .join("");
}

function renderActiveTabPanel(seg) {
  if (!seg) return;
  const titleEl = document.getElementById("p2-meaning-title");
  const resetBtn = document.getElementById("p2-kw-reset");
  const bodyEl = document.getElementById("p2-tab-panel-body");
  const kw = p2State.activeKeywordIdx !== null ? (seg.keywords || [])[p2State.activeKeywordIdx] : null;
  const signLang = (p2State.learningPack && p2State.learningPack.sign_language) || "TSL";

  if (resetBtn) resetBtn.classList.toggle("hidden", !kw);

  if (p2State.tab === "meaning") {
    if (titleEl) {
      titleEl.textContent = kw ? `Sign Focus: "${kw.word}" (${kw.gloss})` : seg.meaning_title;
    }
    const expl = kw ? `${kw.meaning} (${kw.handshape})` : seg.meaning_text;
    const poster = kw ? echoUrl(kw.poster) : echoUrl(seg.preview_poster || "./assets/p2/meaning_signer_poster.png");
    const streamSrc = p2State.story && p2State.story.stream_url ? echoUrl(p2State.story.stream_url) : "";
    bodyEl.innerHTML = `
      <div class="p2-meaning-grid">
        <div class="p2-meaning-preview ${p2State.previewPlaying ? "playing" : ""}" id="p2-meaning-preview" data-audit-id="P2.meaning.preview" onclick="togglePreviewSignerClip()">
          <video id="p2-preview-video" class="p2-preview-vid" poster="${poster}" src="${streamSrc}" playsinline muted preload="metadata"
            controlsList="nodownload" disablePictureInPicture oncontextmenu="return false;"></video>
          <button type="button" class="p2-preview-play" id="p2-meaning-preview-play" data-audit-id="P2.meaning.previewPlay" aria-label="Play explanation signer clip">
            <span class="p2-play-circle">
              <img src="./assets/p2/p2_nav_watch.png?v=2" alt="" />
            </span>
          </button>
        </div>
        <p class="p2-meaning-text" id="p2-meaning-explanation" data-audit-id="P2.meaning.explanation">${esc(expl)}</p>
      </div>
    `;
    bindPreviewVideoEvents();
  } else if (p2State.tab === "english") {
    if (titleEl) titleEl.textContent = kw ? `English Usage: "${kw.word}"` : "English Translation & Breakdown";
    bodyEl.innerHTML = `
      <div class="p2-alt-panel">
        <div class="p2-eng-quote"><strong>Broadcast Caption:</strong> &ldquo;${esc(seg.english_caption)}&rdquo;</div>
        <div class="p2-eng-sub"><strong>Plain Meaning:</strong> ${esc(kw ? kw.english_note : seg.english_plain)}</div>
        <div class="p2-eng-sub"><strong>Segment Span:</strong> ${seg.subject_start.toFixed(1)}s &rarr; ${seg.subject_end.toFixed(1)}s &middot; Cue <code>${esc(seg.cue_id)}</code></div>
      </div>
    `;
  } else if (p2State.tab === "tsl") {
    if (titleEl) titleEl.textContent = `${signLang} Gloss & Grammar`;
    const tokens = (seg.tsl_gloss || "").split(/\s+/).filter(Boolean);
    const flagged = !seg.signed_verified;
    bodyEl.innerHTML = `
      <div class="p2-alt-panel">
        <div class="p2-gloss-chips">
          ${tokens
            .map(
              (tok) => `<button type="button" class="p2-gloss-chip ${flagged ? "unsigned" : ""}" onclick="replayActiveSegment(true)">${esc(tok)}</button>`
            )
            .join("")}
        </div>
        <div class="p2-eng-sub">${esc(kw ? `${kw.gloss}: ${kw.handshape}` : seg.tsl_grammar_note)}</div>
        <div class="p2-prov-line ${flagged ? "flagged" : ""}">
          ${flagged ? "\u26a0 " : "\u2713 "}${esc(seg.provenance)} (Activity ${(seg.sign_activity_score * 100).toFixed(0)}%)
        </div>
      </div>
    `;
  } else {
    if (titleEl) titleEl.textContent = "Practice, Speed & Cultural Notes";
    const quizKey = `${p2State.story ? p2State.story.story_id : ""}:${seg.cue_id}`;
    const qAns = p2State.quizAnswered[quizKey];
    bodyEl.innerHTML = `
      <div class="p2-alt-panel">
        <div class="p2-eng-sub">${esc(seg.cultural_note)}</div>
        <div class="p2-more-actions">
          <button type="button" class="p2-mini-pill ${p2State.studySpeed === 0.5 ? "active" : ""}" onclick="setStudySpeed(0.5)">0.5&times; Slow</button>
          <button type="button" class="p2-mini-pill ${p2State.studySpeed === 0.7 ? "active" : ""}" onclick="setStudySpeed(0.7)">0.7&times; Study</button>
          <button type="button" class="p2-mini-pill ${p2State.studySpeed === 1.0 ? "active" : ""}" onclick="setStudySpeed(1.0)">1.0&times; Normal</button>
          <button type="button" class="p2-mini-pill ${qAns ? "active" : ""}" onclick="markSegmentPracticed('${esc(quizKey)}')">${qAns ? "\u2713 Practiced" : "Mark Practiced"}</button>
        </div>
      </div>
    `;
  }
}

window.setStudySpeed = (spd) => {
  p2State.studySpeed = spd;
  const sel = document.getElementById("p2-speed-select");
  if (sel) sel.value = String(spd);
  updatePlayerModeClasses();
  renderLearningPanels();
  showToast(`Study Sign speed set to ${spd}\u00d7`);
};

window.markSegmentPracticed = (key) => {
  p2State.quizAnswered[key] = !p2State.quizAnswered[key];
  renderLearningPanels();
  if (p2State.quizAnswered[key]) showToast("Segment marked practiced!");
};

window.selectKeyword = (idx) => {
  const seg = getActiveSegment();
  if (!seg) return;
  p2State.activeKeywordIdx = p2State.activeKeywordIdx === idx ? null : idx;
  renderLearningPanels();
  const kw = p2State.activeKeywordIdx !== null ? seg.keywords[idx] : null;
  if (kw) {
    playKeywordRange(kw.start, kw.end);
    showToast(`Studying sign: "${kw.word}" (${kw.gloss})`);
  }
};

function playKeywordRange(startSec, endSec) {
  hideScrubOverlays();
  const signVid = document.getElementById("p2-sign-video");
  const newsVid = document.getElementById("p2-news-video");
  if (signVid && signVid.src) {
    try {
      signVid.currentTime = Math.max(0, startSec);
      signVid.playbackRate = p2State.studySpeed;
      signVid.play().catch(() => {});
    } catch (_) {}
  }
  if (newsVid && newsVid.src) {
    try {
      newsVid.currentTime = Math.max(0, startSec);
      newsVid.playbackRate = p2State.studySpeed;
      newsVid.play().catch(() => {});
    } catch (_) {}
  }
  p2State.isPlaying = true;
  updatePlayerModeClasses();
  syncOverlayCaptions(getActiveSegment());
  // Also play preview inline when on Meaning tab
  if (p2State.tab === "meaning") {
    const pv = document.getElementById("p2-preview-video");
    if (pv && pv.src) {
      try {
        pv.currentTime = Math.max(0, startSec);
        pv.playbackRate = p2State.studySpeed;
        pv.play().catch(() => {});
        p2State.previewPlaying = true;
        const box = document.getElementById("p2-meaning-preview");
        if (box) box.classList.add("playing");
      } catch (_) {}
    }
  }
}

function bindPreviewVideoEvents() {
  const pv = document.getElementById("p2-preview-video");
  if (!pv) return;
  pv.addEventListener("timeupdate", () => {
    const seg = getActiveSegment();
    if (!seg) return;
    const kw = p2State.activeKeywordIdx !== null ? (seg.keywords || [])[p2State.activeKeywordIdx] : null;
    const s0 = kw ? kw.start : seg.signer_start;
    const s1 = kw ? kw.end : seg.signer_end;
    if (pv.currentTime >= s1) {
      pv.currentTime = s0;
      if (!p2State.loopSegment) {
        pv.pause();
        p2State.previewPlaying = false;
        const box = document.getElementById("p2-meaning-preview");
        if (box) box.classList.remove("playing");
      }
    }
  });
}

window.togglePreviewSignerClip = () => {
  const pv = document.getElementById("p2-preview-video");
  const box = document.getElementById("p2-meaning-preview");
  const seg = getActiveSegment();
  if (!pv || !seg) return;
  if (!pv.paused) {
    pv.pause();
    p2State.previewPlaying = false;
    if (box) box.classList.remove("playing");
    return;
  }
  const kw = p2State.activeKeywordIdx !== null ? (seg.keywords || [])[p2State.activeKeywordIdx] : null;
  const s0 = kw ? kw.start : seg.signer_start;
  try {
    pv.currentTime = Math.max(0, s0);
    pv.playbackRate = p2State.studySpeed;
    pv.play().catch(() => {});
    p2State.previewPlaying = true;
    if (box) box.classList.add("playing");
  } catch (_) {}
};

window.replayActiveSegment = (forcePlay = true) => {
  hideScrubOverlays();
  const seg = getActiveSegment();
  const newsVid = document.getElementById("p2-news-video");
  const signVid = document.getElementById("p2-sign-video");
  if (!seg) return;
  const kw = p2State.activeKeywordIdx !== null ? (seg.keywords || [])[p2State.activeKeywordIdx] : null;
  const subjStart = kw ? kw.start : seg.subject_start;
  const signStart = kw ? kw.start : seg.signer_start;

  if (newsVid && newsVid.src) {
    try { newsVid.currentTime = Math.max(0, subjStart); } catch (_) {}
  }
  if (signVid && signVid.src) {
    try { signVid.currentTime = Math.max(0, signStart); } catch (_) {}
  }
  if (forcePlay) {
    p2State.isPlaying = true;
    applyPlaybackRates();
    if (newsVid && newsVid.src) newsVid.play().catch(() => {});
    if (signVid && signVid.src) signVid.play().catch(() => {});
    updatePlayerModeClasses();
    syncOverlayCaptions(seg);
  }
  showToast(kw ? `Replaying "${kw.word}" (${p2State.mode === "study_sign" ? `${p2State.studySpeed}\u00d7` : "1.0\u00d7"})` : `Replaying Segment ${p2State.segIdx + 1}`);
};

function togglePlayPause() {
  const newsVid = document.getElementById("p2-news-video");
  const signVid = document.getElementById("p2-sign-video");
  if (p2State.isPlaying) {
    if (newsVid) newsVid.pause();
    if (signVid) signVid.pause();
    p2State.isPlaying = false;
  } else {
    hideScrubOverlays();
    p2State.isPlaying = true;
    applyPlaybackRates();
    if (newsVid && newsVid.src) newsVid.play().catch(() => {});
    if (signVid && signVid.src) signVid.play().catch(() => {});
  }
  updatePlayerModeClasses();
  syncOverlayCaptions(getActiveSegment());
}

function bindMainVideoSync() {
  const newsVid = document.getElementById("p2-news-video");
  const signVid = document.getElementById("p2-sign-video");
  if (!newsVid || !signVid) return;

  newsVid.addEventListener("loadedmetadata", () => {
    renderSeekMarkers();
    updateTimelineDisplay(newsVid.currentTime || 0);
  });

  newsVid.addEventListener("timeupdate", () => {
    const curT = newsVid.currentTime || 0;
    updateTimelineDisplay(curT);

    const segs = (p2State.learningPack && p2State.learningPack.segments) || [];
    if (p2State.isPlaying) {
      // Auto-advance active learning segment card smoothly as playback progresses (no forced marker loop)
      if (segs.length > 1) {
        const hitIdx = segs.findIndex((x) => curT >= x.subject_start && curT < x.subject_end);
        if (hitIdx >= 0 && hitIdx !== p2State.segIdx) {
          p2State.segIdx = hitIdx;
          p2State.activeKeywordIdx = null;
          renderLearningPanels();
          syncOverlayCaptions(getActiveSegment());
        }
      }

      // Keep right Signer video smoothly synced to main video position across full duration
      if (signVid.src && Math.abs((signVid.currentTime || 0) - curT) > 0.25) {
        try {
          const maxSign = Number.isFinite(signVid.duration) ? Math.max(0, signVid.duration - 0.05) : curT;
          signVid.currentTime = Math.min(curT, maxSign);
        } catch (_) {}
      }
      if (!newsVid.paused && signVid.paused && signVid.src) {
        signVid.play().catch(() => {});
      }
    }
  });

  newsVid.addEventListener("ended", () => {
    if (p2State.loopVideo) {
      newsVid.currentTime = 0;
      if (signVid.src) signVid.currentTime = 0;
      newsVid.play().catch(() => {});
      if (signVid.src) signVid.play().catch(() => {});
    } else {
      if (signVid) signVid.pause();
      p2State.isPlaying = false;
      updatePlayerModeClasses();
      syncOverlayCaptions(getActiveSegment());
    }
  });
}

async function toggleAddToLearning() {
  const seg = getActiveSegment();
  if (!p2State.story || !seg) return;
  const existing = getSavedItemForCurrent();
  if (existing) {
    await fetch(echoUrl(`/v1/wrapper/learning/${encodeURIComponent(existing.item_id)}`), { method: "DELETE" });
    await loadSavedLearning();
    showToast("Removed from My Learning");
    return;
  }
  const kw = p2State.activeKeywordIdx !== null ? (seg.keywords || [])[p2State.activeKeywordIdx] : null;
  const payload = {
    story_id: p2State.story.story_id,
    cue_id: seg.cue_id,
    sign_language: (p2State.learningPack && p2State.learningPack.sign_language) || "TSL",
    headline: p2State.story.headline,
    segment_label: `Segment ${p2State.segIdx + 1} (${seg.subject_start.toFixed(1)}s–${seg.subject_end.toFixed(1)}s)`,
    meaning_text: kw ? `${kw.word}: ${kw.meaning}` : seg.meaning_text,
    gloss_text: seg.tsl_gloss || "",
    keyword_focus: kw ? kw.word : "",
  };
  const res = await fetch(echoUrl("/v1/wrapper/learning"), {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  });
  if (res.ok) {
    await loadSavedLearning();
    showToast("Saved segment to My Learning!");
  }
}

/* Modal Sheets (Search, Notifications, Saved Learning Collection, Create Note, Profile, Menu) */
function openSheet(html) {
  const bd = document.getElementById("p2-sheet-backdrop");
  const card = document.getElementById("p2-sheet-card");
  if (!bd || !card) return;
  card.innerHTML = html;
  bd.classList.remove("hidden");
}
window.closeSheet = () => {
  const bd = document.getElementById("p2-sheet-backdrop");
  if (bd) bd.classList.add("hidden");
};

function openSearchSheet() {
  openSheet(`
    <div class="p2-sheet-head">
      <strong>Search Stories &amp; Signs</strong>
      <button type="button" class="p2-sheet-close" onclick="closeSheet()">&times;</button>
    </div>
    <input id="p2-search-input" class="p2-sheet-input" placeholder="Search headlines, TSL, school, flood..." oninput="filterSearchStories(this.value)" />
    <div id="p2-search-results" style="display:flex;flex-direction:column;gap:6px"></div>
  `);
  window.filterSearchStories("");
  setTimeout(() => document.getElementById("p2-search-input")?.focus(), 20);
}
window.filterSearchStories = (q) => {
  const box = document.getElementById("p2-search-results");
  if (!box) return;
  const term = String(q || "").trim().toLowerCase();
  const hits = p2State.stories.filter(
    (s) => !term || `${esc(s.headline)} ${s.category_slug} ${esc(s.summary)}`.toLowerCase().includes(term)
  );
  box.innerHTML = hits.length
    ? hits
        .map(
          (s) => `
        <button type="button" class="p2-sheet-row" onclick="closeSheet();loadStory('${esc(s.story_id)}')">
          <span>${esc(s.headline)}</span>
          <span style="color:#7dd3fc;font-size:0.68rem">${esc(s.category_slug)}</span>
        </button>`
        )
        .join("")
    : '<p style="margin:4px 0;font-size:0.75rem;color:#94a3b8">No matching stories found.</p>';
};

function openNotificationsSheet() {
  const notice = p2State.homeData && p2State.homeData.active_notice;
  const pending = (p2State.homeData && p2State.homeData.panel_review_pending_count) || 0;
  openSheet(`
    <div class="p2-sheet-head">
      <strong>Alerts &amp; Learning Notifications</strong>
      <button type="button" class="p2-sheet-close" onclick="closeSheet()">&times;</button>
    </div>
    ${
      notice
        ? `<div class="p2-sheet-row" style="border-color:#ef4444;background:rgba(127,29,29,0.4)" onclick="window.location.href='./'">
             <div><div style="color:#fca5a5;font-size:0.68rem">TIER ${notice.tier} ACTIVE ALERT</div><div>${esc(notice.title)}</div></div>
             <span>&rsaquo;</span>
           </div>`
        : '<div class="p2-sheet-row">Network Clear &mdash; No active emergency alerts</div>'
    }
    <div class="p2-sheet-row" onclick="closeSheet()">
      <span>Deaf Panel Review Queue: ${pending} cue(s) pending</span>
      <span style="color:#fbbf24">${pending}</span>
    </div>
  `);
}

function openSavedSheet() {
  openSheet(`
    <div class="p2-sheet-head">
      <strong>My Learning Collection (${p2State.savedLearning.length})</strong>
      <button type="button" class="p2-sheet-close" onclick="closeSheet()">&times;</button>
    </div>
    ${
      p2State.savedLearning.length
        ? p2State.savedLearning
            .map(
              (it) => `
          <div class="p2-sheet-row" style="align-items:flex-start">
            <div style="flex:1;cursor:pointer" onclick="openSavedLearningItem('${esc(it.story_id)}','${esc(it.cue_id)}')">
              <div style="color:#fff">${esc(it.headline)}</div>
              <div style="color:#7dd3fc;font-size:0.68rem;margin-top:2px">${esc(it.sign_language)} &middot; ${esc(it.segment_label)}${it.keyword_focus ? ` &middot; Word: ${esc(it.keyword_focus)}` : ""}</div>
              <div style="color:#cbd5e1;font-size:0.68rem;font-weight:500;margin-top:2px">${esc(it.meaning_text)}</div>
            </div>
            <button type="button" class="p2-mini-del" onclick="removeLearningItem('${esc(it.item_id)}').then(openSavedSheet)">&times;</button>
          </div>`
            )
            .join("")
        : '<p style="margin:4px 0;font-size:0.76rem;color:#94a3b8">Your learning collection is empty. Tap "Add to My Learning" on any segment to save it here.</p>'
    }
  `);
}
window.openSavedSheet = openSavedSheet;

function openCreateSheet() {
  openSheet(`
    <div class="p2-sheet-head">
      <strong>Create Study Note / Sign Request</strong>
      <button type="button" class="p2-sheet-close" onclick="closeSheet()">&times;</button>
    </div>
    <p style="margin:0;font-size:0.74rem;color:#cbd5e1">Share a TSL vocabulary question or community learning note with the Inclusave community.</p>
    <input id="p2-note-title" class="p2-sheet-input" placeholder="Topic (e.g. Regional TSL sign for 'classroom')" />
    <textarea id="p2-note-body" class="p2-sheet-input" rows="3" placeholder="Add context or sign question..."></textarea>
    <button type="button" class="p2-cta-replay" style="width:100%" onclick="submitP2CommunityNote()">Publish Learning Note</button>
  `);
}
window.submitP2CommunityNote = async () => {
  const title = (document.getElementById("p2-note-title")?.value || "").trim();
  const summary = (document.getElementById("p2-note-body")?.value || "").trim();
  if (!title || !summary) return showToast("Enter a topic and note first");
  await fetch(echoUrl("/v1/wrapper/community"), {
    method: "POST",
    headers: { "Content-Type": "application/json", "X-Echo-Mode": "SIMULATED" },
    body: JSON.stringify({
      title,
      summary,
      parish: "Port of Spain",
      topic_tag: "Local Access",
      contributor_name: "Inclusave Learner",
      event_when: "Study Note",
    }),
  });
  closeSheet();
  showToast("Learning note shared to Community!");
};

function openMenuSheet() {
  const notice = p2State.homeData && p2State.homeData.active_notice;
  const hasAlert = Boolean(notice && notice.verified);
  openSheet(`
    <div class="p2-sheet-head">
      <strong>Inclusave Menu</strong>
      <button type="button" class="p2-sheet-close" onclick="closeSheet()">&times;</button>
    </div>
    <div style="font-size:0.65rem;font-weight:800;letter-spacing:0.06em;color:#7dd3fc;text-transform:uppercase;margin-top:2px">Supplanted Original Navbar Items</div>
    <button type="button" class="p2-sheet-row" style="${hasAlert ? "border-color:#ef4444;background:rgba(153,27,27,0.45)" : ""}" onclick="window.location.href='./?tab=Alerts'">
      <span>&#128680; Alerts ${hasAlert ? `&mdash; Tier ${notice.tier} Active` : "(All-Clear)"}</span>
      ${hasAlert ? '<span style="background:#ef4444;color:#fff;font-size:0.65rem;padding:1px 6px;border-radius:999px">1</span>' : "<span>&rsaquo;</span>"}
    </button>
    <button type="button" class="p2-sheet-row" style="border-color:rgba(248,113,113,0.45)" onclick="window.location.href='./?tab=sos'">
      <span>&#9888; Emergency SOS (Screen B)</span><span>&rsaquo;</span>
    </button>
    <button type="button" class="p2-sheet-row" onclick="window.location.href='./?tab=settings'">
      <span>&#9881; Settings &amp; Accessibility</span><span>&rsaquo;</span>
    </button>
    <div style="font-size:0.65rem;font-weight:800;letter-spacing:0.06em;color:#94a3b8;text-transform:uppercase;margin-top:4px">Learning &amp; Navigation</div>
    <button type="button" class="p2-sheet-row" onclick="window.location.href='./'">&larr; Standard Echo Alert News Home <span>&rsaquo;</span></button>
    <button type="button" class="p2-sheet-row" onclick="closeSheet();openSearchSheet()">Switch Story to Study (${p2State.stories.length} stories) <span>&rsaquo;</span></button>
    <button type="button" class="p2-sheet-row" onclick="closeSheet();openSavedSheet()">My Learning Collection (${p2State.savedLearning.length}) <span>&rsaquo;</span></button>
    <button type="button" class="p2-sheet-row" onclick="window.open('./studio','_blank')">Editorial &amp; Sync CMS HUD <span>&rsaquo;</span></button>
  `);
}

function openProfileSheet() {
  openSheet(`
    <div class="p2-sheet-head">
      <strong>Learner Profile &amp; Preferences</strong>
      <button type="button" class="p2-sheet-close" onclick="closeSheet()">&times;</button>
    </div>
    <div class="p2-sheet-row" onclick="setStudySpeed(p2State.studySpeed===0.7?0.5:0.7);openProfileSheet()">
      <span>Study Sign Speed</span><strong style="color:#7dd3fc">${p2State.studySpeed}&times;</strong>
    </div>
    <div class="p2-sheet-row" onclick="p2State.ccEnabled=!p2State.ccEnabled;syncOverlayCaptions(getActiveSegment());openProfileSheet()">
      <span>Overlay Dual Captions</span><strong style="color:#7dd3fc">${p2State.ccEnabled ? "ON" : "OFF"}</strong>
    </div>
    <div class="p2-sheet-row" onclick="p2State.loopSegment=!p2State.loopSegment;openProfileSheet()">
      <span>Auto-Loop Segment</span><strong style="color:#7dd3fc">${p2State.loopSegment ? "ON" : "OFF"}</strong>
    </div>
  `);
}
window.openProfileSheet = openProfileSheet;

function wireEvents() {
  document.getElementById("p2-btn-back")?.addEventListener("click", () => {
    window.location.href = "./";
  });
  document.getElementById("p2-btn-search")?.addEventListener("click", openSearchSheet);
  document.getElementById("p2-btn-notif")?.addEventListener("click", openNotificationsSheet);
  document.getElementById("p2-btn-avatar")?.addEventListener("click", openProfileSheet);

  document.getElementById("p2-news-pane")?.addEventListener("click", togglePlayPause);
  document.getElementById("p2-sign-pane")?.addEventListener("click", togglePlayPause);
  document.getElementById("p2-time-display")?.addEventListener("click", togglePlayPause);

  document.getElementById("p2-fs-news")?.addEventListener("click", (e) => {
    e.stopPropagation();
    p2State.focusPane = p2State.focusPane === "news" ? "split" : "news";
    updatePlayerModeClasses();
  });
  document.getElementById("p2-fs-sign")?.addEventListener("click", (e) => {
    e.stopPropagation();
    p2State.focusPane = p2State.focusPane === "sign" ? "split" : "sign";
    updatePlayerModeClasses();
  });

  // Zoom-style coalesced server-assisted + local <video> scrub interaction
  const seekTrack = document.getElementById("p2-seek-track");
  if (seekTrack) {
    let _isScrubbing = false;
    let _wasPlayingBeforeScrub = false;
    let _scrubAbort = null;
    let _lastScrubBucket = -1;
    let _scrubNewsBlobUrl = null;
    let _scrubSignBlobUrl = null;

    const getSlug = (u) => {
      if (!u) return "";
      const parts = String(u).split("?")[0].split("/");
      return parts[parts.length - 1] || "";
    };

    const computeSignerTime = (subjT) => {
      const segs = (p2State.learningPack && p2State.learningPack.segments) || [];
      const hit = segs.find((x) => subjT >= x.subject_start && subjT <= x.subject_end) || segs[p2State.segIdx];
      if (!hit) return subjT;
      const s0 = Number(hit.subject_start) || 0;
      const s1 = Math.max(s0 + 0.1, Number(hit.subject_end) || (s0 + 2));
      const g0 = Number(hit.signer_start) || s0;
      const g1 = Math.max(g0 + 0.1, Number(hit.signer_end) || s1);
      const f = Math.min(1, Math.max(0, (subjT - s0) / (s1 - s0)));
      return g0 + f * (g1 - g0);
    };

    const fetchScrubFrames = (subjT, signT) => {
      const subjSlug = getSlug(p2State.story && p2State.story.video_clip_url);
      const signSlug = getSlug(p2State.story && p2State.story.stream_url);
      if (!subjSlug && !signSlug) return;
      const bucket = Math.round(subjT * 20);
      if (bucket === _lastScrubBucket) return;
      _lastScrubBucket = bucket;
      if (_scrubAbort) _scrubAbort.abort();
      _scrubAbort = new AbortController();
      const sig = _scrubAbort.signal;

      const newsImg = document.getElementById("p2-news-scrub-img");
      const signImg = document.getElementById("p2-sign-scrub-img");

      if (subjSlug && newsImg) {
        fetch(echoUrl(`/v1/media/scrub-frame/${encodeURIComponent(subjSlug)}?t=${subjT.toFixed(2)}&w=320`), { signal: sig })
          .then((r) => (r.ok ? r.blob() : null))
          .then((blob) => {
            if (!blob || sig.aborted) return;
            if (_scrubNewsBlobUrl) URL.revokeObjectURL(_scrubNewsBlobUrl);
            _scrubNewsBlobUrl = URL.createObjectURL(blob);
            newsImg.src = _scrubNewsBlobUrl;
            newsImg.classList.remove("hidden");
          })
          .catch(() => {});
      }
      if (signSlug && signImg) {
        fetch(echoUrl(`/v1/media/scrub-frame/${encodeURIComponent(signSlug)}?t=${signT.toFixed(2)}&w=320`), { signal: sig })
          .then((r) => (r.ok ? r.blob() : null))
          .then((blob) => {
            if (!blob || sig.aborted) return;
            if (_scrubSignBlobUrl) URL.revokeObjectURL(_scrubSignBlobUrl);
            _scrubSignBlobUrl = URL.createObjectURL(blob);
            signImg.src = _scrubSignBlobUrl;
            signImg.classList.remove("hidden");
          })
          .catch(() => {});
      }
    };

    const seekVideoEl = (vid, t) => {
      if (!vid || !vid.src) return;
      if (vid.readyState >= 1) {
        try {
          if (typeof vid.fastSeek === "function" && _isScrubbing) vid.fastSeek(t);
          else vid.currentTime = t;
        } catch (_) {}
      } else {
        vid.addEventListener("loadedmetadata", () => {
          try { vid.currentTime = t; } catch (_) {}
        }, { once: true });
        try { vid.load(); } catch (_) {}
      }
    };

    const scrubTo = (clientX, fetchFromServer = true) => {
      const rect = seekTrack.getBoundingClientRect();
      const frac = Math.min(1, Math.max(0, (clientX - rect.left) / rect.width));
      const dur = getEffectiveDuration();
      const targetT = frac * dur;
      const targetSignT = computeSignerTime(targetT);

      const newsVid = document.getElementById("p2-news-video");
      const signVid = document.getElementById("p2-sign-video");
      seekVideoEl(newsVid, targetT);
      seekVideoEl(signVid, targetSignT);

      const td = document.getElementById("p2-time-display");
      if (td) td.textContent = `${fmtTime(targetT)} / ${fmtTime(dur)}`;
      const fill = document.getElementById("p2-seek-fill");
      const thumb = document.getElementById("p2-seek-thumb");
      const pct = dur > 0 ? Math.min(100, Math.max(0, (targetT / dur) * 100)) : 0;
      if (fill) fill.style.width = `${pct.toFixed(1)}%`;
      if (thumb) thumb.style.left = `${pct.toFixed(1)}%`;
      seekTrack.setAttribute("aria-valuenow", String(Math.round(pct)));

      const segs = (p2State.learningPack && p2State.learningPack.segments) || [];
      const idx = segs.findIndex((x) => targetT >= x.subject_start && targetT <= x.subject_end);
      if (idx >= 0 && idx !== p2State.segIdx) {
        p2State.segIdx = idx;
        p2State.activeKeywordIdx = null;
        renderLearningPanels();
      }
      syncOverlayCaptions(getActiveSegment());

      if (fetchFromServer) {
        fetchScrubFrames(targetT, targetSignT);
      }
    };

    const endScrub = () => {
      if (!_isScrubbing) return;
      _isScrubbing = false;
      const newsVid = document.getElementById("p2-news-video");
      const signVid = document.getElementById("p2-sign-video");
      const hideScrubImgs = () => {
        if (_wasPlayingBeforeScrub) {
          document.getElementById("p2-news-scrub-img")?.classList.add("hidden");
          document.getElementById("p2-sign-scrub-img")?.classList.add("hidden");
        }
      };
      if (_wasPlayingBeforeScrub) {
        p2State.isPlaying = true;
        applyPlaybackRates();
        if (newsVid && newsVid.src) newsVid.play().catch(() => {});
        if (signVid && signVid.src) signVid.play().catch(() => {});
        updatePlayerModeClasses();
        setTimeout(hideScrubImgs, 180);
      }
    };

    seekTrack.addEventListener("pointerdown", (e) => {
      e.preventDefault();
      _isScrubbing = true;
      _wasPlayingBeforeScrub = p2State.isPlaying;
      if (_wasPlayingBeforeScrub) {
        document.getElementById("p2-news-video")?.pause();
        document.getElementById("p2-sign-video")?.pause();
      }
      if (seekTrack.setPointerCapture) {
        try { seekTrack.setPointerCapture(e.pointerId); } catch (_) {}
      }
      scrubTo(e.clientX, true);
    });
    seekTrack.addEventListener("pointermove", (e) => {
      if (!_isScrubbing) return;
      scrubTo(e.clientX, true);
    });
    seekTrack.addEventListener("pointerup", endScrub);
    seekTrack.addEventListener("pointercancel", endScrub);
    seekTrack.addEventListener("click", (e) => {
      if (!_isScrubbing) scrubTo(e.clientX, true);
    });
  }

  // Mode pills
  document.querySelectorAll(".p2-mode-pill").forEach((btn) => {
    btn.addEventListener("click", () => {
      p2State.mode = btn.dataset.mode;
      updatePlayerModeClasses();
      const labels = {
        play_together: "Play Together (1.0\u00d7 synced dual stream)",
        study_sign: `Study Sign (${p2State.studySpeed}\u00d7 slow signer focus)`,
        study_video: "Study Video (1.0\u00d7 news & caption focus)",
      };
      showToast(labels[p2State.mode] || "Mode updated");
    });
  });

  // Learn tabs
  document.querySelectorAll(".p2-tab").forEach((btn) => {
    btn.addEventListener("click", () => {
      p2State.tab = btn.dataset.tab;
      renderLearningPanels();
    });
  });

  document.getElementById("p2-kw-reset")?.addEventListener("click", () => {
    p2State.activeKeywordIdx = null;
    renderLearningPanels();
  });

  document.getElementById("p2-prev-seg")?.addEventListener("click", () => {
    const segs = (p2State.learningPack && p2State.learningPack.segments) || [];
    if (!segs.length) return;
    p2State.segIdx = (p2State.segIdx - 1 + segs.length) % segs.length;
    p2State.activeKeywordIdx = null;
    renderLearningPanels();
    replayActiveSegment(p2State.isPlaying);
  });
  document.getElementById("p2-next-seg")?.addEventListener("click", () => {
    const segs = (p2State.learningPack && p2State.learningPack.segments) || [];
    if (!segs.length) return;
    p2State.segIdx = (p2State.segIdx + 1) % segs.length;
    p2State.activeKeywordIdx = null;
    renderLearningPanels();
    replayActiveSegment(p2State.isPlaying);
  });

  document.getElementById("p2-btn-replay")?.addEventListener("click", () => replayActiveSegment(true));
  document.getElementById("p2-btn-add-learning")?.addEventListener("click", toggleAddToLearning);

  // Bottom bar (same bar as the app)
  document.querySelectorAll("#p2-std-nav .bnav-item").forEach((btn) => {
    btn.addEventListener("click", () => {
      const t = btn.dataset.tab || (btn.id === "btn-hamburger" ? "menu" : "");
      if (t === "Home") window.location.href = echoUrl("./");
      else if (t === "Alerts") window.location.href = echoUrl("./?tab=Alerts");
      else if (t === "sos") window.location.href = echoUrl("./?tab=sos");
      else if (t === "settings") window.location.href = echoUrl("./?tab=settings");
      else if (t === "saved") openSavedSheet();
      else if (t === "menu") openMenuSheet();
    });
  });

  document.getElementById("p2-sheet-backdrop")?.addEventListener("click", (e) => {
    if (e.target.id === "p2-sheet-backdrop") closeSheet();
  });

  // Desktop control panel bindings
  document.getElementById("p2-story-select")?.addEventListener("change", (e) => loadStory(e.target.value));
  document.getElementById("p2-width-select")?.addEventListener("change", (e) => {
    const ph = document.getElementById("p2-phone");
    if (!ph) return;
    ph.classList.remove("w360", "w390", "w412");
    ph.classList.add("w" + e.target.value);
  });
  document.getElementById("p2-speed-select")?.addEventListener("change", (e) => {
    setStudySpeed(parseFloat(e.target.value) || 0.7);
  });
  document.getElementById("p2-cc-toggle")?.addEventListener("change", (e) => {
    p2State.ccEnabled = e.target.checked;
    syncOverlayCaptions(getActiveSegment());
  });
  document.getElementById("p2-loop-toggle")?.addEventListener("change", (e) => {
    p2State.loopSegment = e.target.checked;
  });

  bindMainVideoSync();
}

wireEvents();
loadInitialFeed();


// ---- Look and feel the user can change in Settings (shared by the app and the Learn page) ----
const ECHO_NAV_SCHEMES = {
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
  const n = ECHO_NAV_SCHEMES[L.nav] || ECHO_NAV_SCHEMES.midnight || { bg: "linear-gradient(180deg,#163354 0%,#0e223b 62%,#09172a 100%)", border: "rgba(125,211,252,0.52)", fg: "#e0f2fe" };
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

echoApplyLook();


// ---- Enhanced Learn (P2) Video Controls Dock ----
(function wireP2ControlDock() {
  const speeds = [0.5, 0.75, 1.0, 1.25];
  const newsVid = () => document.getElementById("p2-news-video");
  const signVid = () => document.getElementById("p2-sign-video");

  const syncDock = () => {
    const nv = newsVid();
    const pb = document.getElementById("p2-btn-playpause");
    const mb = document.getElementById("p2-btn-mute");
    const sb = document.getElementById("p2-btn-speed");
    const lb = document.getElementById("p2-btn-loop");
    const cb = document.getElementById("p2-btn-cc");
    if (pb && nv) pb.innerHTML = nv.paused ? "&#9654;" : "&#10074;&#10074;";
    if (mb && nv) mb.innerHTML = nv.muted ? "&#128263;" : "&#128266;";
    if (sb) sb.textContent = `${p2State.studySpeed || 1.0}\u00d7`;
    if (lb) lb.classList.toggle("active", Boolean(p2State.loopVideo));
    if (cb) cb.classList.toggle("active", Boolean(p2State.ccEnabled));
  };

  document.getElementById("p2-btn-playpause")?.addEventListener("click", () => {
    togglePlayPause();
    syncDock();
  });

  const seekBoth = (delta) => {
    const nv = newsVid(), sv = signVid();
    if (!nv) return;
    const dur = Number.isFinite(nv.duration) ? nv.duration : 9999;
    const t = Math.max(0, Math.min(dur, (nv.currentTime || 0) + delta));
    nv.currentTime = t;
    if (sv && sv.src) sv.currentTime = Math.min(t, Number.isFinite(sv.duration) ? sv.duration : t);
    updateTimelineDisplay(t);
  };
  document.getElementById("p2-btn-rew5")?.addEventListener("click", () => seekBoth(-5));
  document.getElementById("p2-btn-fwd5")?.addEventListener("click", () => seekBoth(5));

  document.getElementById("p2-btn-speed")?.addEventListener("click", () => {
    const cur = Number(p2State.studySpeed) || 1.0;
    const idx = speeds.indexOf(cur);
    const next = speeds[(idx >= 0 ? idx + 1 : 0) % speeds.length];
    p2State.studySpeed = next;
    applyPlaybackRates();
    syncDock();
  });

  document.getElementById("p2-btn-loop")?.addEventListener("click", () => {
    p2State.loopVideo = !p2State.loopVideo;
    const nv = newsVid(), sv = signVid();
    if (nv) nv.loop = p2State.loopVideo;
    if (sv) sv.loop = p2State.loopVideo;
    syncDock();
  });

  document.getElementById("p2-btn-cc")?.addEventListener("click", () => {
    p2State.ccEnabled = !p2State.ccEnabled;
    syncOverlayCaptions(getActiveSegment());
    syncDock();
  });

  document.getElementById("p2-btn-mute")?.addEventListener("click", () => {
    const nv = newsVid();
    if (!nv) return;
    nv.muted = !nv.muted;
    syncDock();
  });

  try {
    document.body.classList.toggle("wide-video-controls", localStorage.getItem("echo.wideVideoControls") === "1");
  } catch {}

  let _p2FsState = null;
  document.getElementById("p2-btn-fs")?.addEventListener("click", async () => {
    const frame = document.getElementById("p2-player-container") || newsVid();
    const nv = newsVid(), sv = signVid();
    if (!frame) return;
    if (document.fullscreenElement) {
      await document.exitFullscreen?.().catch(() => {});
      return;
    }
    const bezel = document.querySelector(".phone-bezel");
    const wasPortrait = bezel ? !bezel.classList.contains("landscape-mode") : (window.innerHeight > window.innerWidth);
    _p2FsState = {
      wasPortrait,
      currentTime: nv ? (nv.currentTime || 0) : 0,
      paused: nv ? nv.paused : true,
      muted: nv ? nv.muted : true,
      rate: p2State.studySpeed || 1.0,
    };
    if (wasPortrait && bezel) bezel.classList.add("landscape-mode");
    try { await (frame.requestFullscreen || frame.webkitRequestFullscreen)?.call(frame); } catch {}
    try { if (screen.orientation && screen.orientation.lock) await screen.orientation.lock("landscape"); } catch {}
    if (nv && _p2FsState) {
      try { nv.currentTime = _p2FsState.currentTime; } catch {}
      nv.muted = _p2FsState.muted;
      nv.playbackRate = _p2FsState.rate;
      if (sv && sv.src) { try { sv.currentTime = _p2FsState.currentTime; } catch {} sv.playbackRate = _p2FsState.rate; }
      if (!_p2FsState.paused && nv.paused) { nv.play().catch(() => {}); if (sv && sv.src) sv.play().catch(() => {}); }
    }
  });

  document.addEventListener("fullscreenchange", () => {
    if (!document.fullscreenElement && _p2FsState) {
      const st = _p2FsState;
      _p2FsState = null;
      try { screen.orientation?.unlock?.(); } catch {}
      const bezel = document.querySelector(".phone-bezel");
      if (st.wasPortrait && bezel) bezel.classList.remove("landscape-mode");
      const nv = newsVid(), sv = signVid();
      if (nv) {
        try { nv.currentTime = st.currentTime; } catch {}
        nv.muted = st.muted;
        nv.playbackRate = st.rate;
        if (sv && sv.src) { try { sv.currentTime = st.currentTime; } catch {} sv.playbackRate = st.rate; }
        if (!st.paused && nv.paused) { nv.play().catch(() => {}); if (sv && sv.src) sv.play().catch(() => {}); }
      }
    }
  });

  const nv = newsVid();
  if (nv) {
    nv.addEventListener("play", syncDock);
    nv.addEventListener("pause", syncDock);
    nv.addEventListener("ended", syncDock);
    nv.addEventListener("volumechange", syncDock);
  }
  syncDock();
})();
