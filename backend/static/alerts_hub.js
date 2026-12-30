const ECHO_BASE = window.location.pathname.startsWith("/echo-alert") ? "/echo-alert" : "";
function echoUrl(u) {
  if (!u || /^https?:\/\//i.test(u)) return u;
  return (u.startsWith("/") && ECHO_BASE && !u.startsWith(ECHO_BASE + "/")) ? `${ECHO_BASE}${u}` : u;
}
function esc(s) {
  return String(s ?? "").replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]));
}

const ahState = {
  data: null,
  screen: "overview",      // overview | weather | traffic | utilities | community
  location: "Point Fortin",
  weatherTab: "today",     // today | 3days | 7days
  trafficTab: "updates",   // updates | map | routes
  commTab: "all",          // all | nearby | my
  searchQuery: "",
};

function openP2Study(storyId) {
  window.location.href = echoUrl(`/p2.html?story=${encodeURIComponent(storyId)}`);
}

function renderAlertSplitThumb({ title, subtitle, badge, badgeCls, sceneImg, signerImg, onClick }) {
  return `
    <div class="ah-split-thumb" onclick="${onClick}">
      <div class="ah-split-main">
        <img src="${esc(sceneImg)}" alt="${esc(title)}" />
        <div class="ah-split-ov">
          ${badge ? `<span class="ah-split-badge ${esc(badgeCls || '')}">${esc(badge)}</span>` : ""}
          <h4>${esc(title)}</h4>
          ${subtitle ? `<p>${esc(subtitle)}</p>` : ""}
        </div>
      </div>
      <div class="ah-split-signer">
        <img src="${esc(signerImg)}" alt="TSL Signer" />
        <span class="ah-tsl-chip">TSL</span>
        <span class="ah-play-ov">&#9654;</span>
      </div>
    </div>
  `;
}

window.setAlertsScreen = (scr) => {
  ahState.screen = scr;
  if (typeof closeAlertsSheet === "function") closeAlertsSheet();
  document.querySelectorAll(".ah-nav-pill").forEach((b) => b.classList.toggle("active", b.dataset.screen === scr));
  renderScreen();
};

let _ahToastTimer = null;
function showAlertsToast(msg, isError = false) {
  const el = document.getElementById("ah-toast");
  if (!el) return;
  el.textContent = msg;
  el.classList.toggle("err", isError);
  el.classList.remove("hidden");
  clearTimeout(_ahToastTimer);
  _ahToastTimer = setTimeout(() => el.classList.add("hidden"), 2800);
}

window.openAlertsMenuSheet = () => {
  openAlertsSheet(`
    <div style="display:flex;justify-content:space-between;align-items:center;border-bottom:1px solid rgba(186,224,255,0.14);padding-bottom:6px;margin-bottom:2px">
      <strong style="font-size:0.9rem;color:#f8fafc">Menu</strong>
      <button type="button" style="background:none;border:none;color:#e2e8f0;font-size:1.3rem;cursor:pointer" onclick="closeAlertsSheet()">&times;</button>
    </div>
    <button type="button" class="ah-menu-row ah-menu-sos" onclick="window.location.href='./?tab=sos'">
      <span class="ah-menu-ico">&#9888;</span><span>SOS</span>
    </button>
    <button type="button" class="ah-menu-row" onclick="window.location.href='./?tab=Watch'">
      <span class="ah-menu-ico">&#9654;</span><span>Watch</span>
    </button>
    <button type="button" class="ah-menu-row" onclick="window.location.href='./?tab=categories'">
      <span class="ah-menu-ico">&#9638;</span><span>Categories</span>
    </button>
    <button type="button" class="ah-menu-row" onclick="window.location.href='./?tab=saved'">
      <span class="ah-menu-ico">&#128278;</span><span>Saved</span>
    </button>
    <button type="button" class="ah-menu-row" onclick="window.location.href='./?tab=you'">
      <span class="ah-menu-ico">&#9855;</span><span>Accessibility</span>
    </button>
    <button type="button" class="ah-menu-row" onclick="window.location.href='./?tab=settings'">
      <span class="ah-menu-ico">&#9881;</span><span>Settings</span>
    </button>
  `);
};

window.handleAlertsBack = () => {
  if (ahState.screen !== "overview") {
    setAlertsScreen("overview");
  } else {
    window.location.href = echoUrl("./");
  }
};

window.toggleAlertsSearch = (force) => {
  const box = document.getElementById("ah-hdr-search-box");
  if (!box) return;
  const show = force !== undefined ? force : box.classList.contains("hidden");
  box.classList.toggle("hidden", !show);
  if (show) document.getElementById("ah-search-input")?.focus();
  else {
    ahState.searchQuery = "";
    renderScreen();
  }
};
window.onAlertsSearch = (q) => {
  ahState.searchQuery = q;
  renderScreen();
};

window.openLocationPicker = () => {
  const locs = (ahState.data && ahState.data.locations) || ["Point Fortin", "Port of Spain", "San Fernando", "Arima"];
  openAlertsSheet(`
    <div style="display:flex;justify-content:space-between;align-items:center">
      <strong>Select Region / Parish</strong>
      <button type="button" style="background:none;border:none;color:#fff;font-size:1.1rem;cursor:pointer" onclick="closeAlertsSheet()">&times;</button>
    </div>
    ${locs.map((l) => `<button type="button" class="ah-sheet-row" onclick="selectLocation('${esc(l)}')">&#128205; ${esc(l)} ${ahState.location === l ? "&#10003;" : ""}</button>`).join("")}
  `);
};
window.selectLocation = (loc) => {
  ahState.location = loc;
  closeAlertsSheet();
  loadHubData();
};

function openAlertsSheet(html) {
  document.getElementById("ah-sheet-card").innerHTML = html;
  document.getElementById("ah-sheet-backdrop").classList.remove("hidden");
}
window.closeAlertsSheet = () => {
  document.getElementById("ah-sheet-backdrop").classList.add("hidden");
};

function renderOverview() {
  const d = ahState.data || {};
  const em = d.emergency || null;
  const commCount = (Array.isArray(d.community_reports) && d.community_reports.length) ? d.community_reports.length : 3;
  const statusBannerHtml = em
    ? `<div class="ah-emerg-banner" onclick="setAlertsScreen('weather')" style="cursor:pointer">
         <img src="./assets/alerts/ah_ico_warning_tri.png" alt="Alert" />
         <div>
           <h3>${esc(em.title)}</h3>
           <p>${esc(em.region || "")}</p>
         </div>
       </div>`
    : `<div class="ah-calm-banner" role="status" aria-label="No active emergency alerts">
         <span class="ah-calm-dot" aria-hidden="true"></span>
         <div>
           <h3>Network Clear</h3>
           <p>No active T&amp;T emergency warnings</p>
         </div>
       </div>`;
  return `
    ${statusBannerHtml}
    <div class="ah-sec-row">
      <h2 class="ah-sec-title">Alerts Overview</h2>
      <span class="ah-updated">${em ? 'Active Alert' : 'Standby'}</span>
    </div>
    <div class="ah-ov-sec-card" onclick="setAlertsScreen('weather')">
      <div class="ah-list-card ah-list-card-inner">
        <img class="ah-card-ico" src="./assets/alerts/ah_ico_weather.png" alt="" />
        <div class="ah-card-mid"><h4>Weather</h4><p>Heavy rainfall today</p></div>
        <span class="ah-badge-circle warn">!</span><span class="ah-chev">&rsaquo;</span>
      </div>
      ${renderAlertSplitThumb({
        title: "Weather Briefing (TSL)",
        subtitle: "Heavy Rainfall • Regions 3, 4, 5",
        badge: "TSL BRIEF",
        badgeCls: "blue",
        sceneImg: "./assets/alerts/ah_situation_bg.jpg",
        signerImg: "./assets/alerts/ah_weather_tsl_presenter.jpg",
        onClick: "event.stopPropagation();openP2Study('alerts-learn-weather')"
      })}
    </div>
    <div class="ah-ov-sec-card" onclick="setAlertsScreen('traffic')">
      <div class="ah-list-card ah-list-card-inner">
        <img class="ah-card-ico" src="./assets/alerts/ah_ico_traffic.png" alt="" />
        <div class="ah-card-mid"><h4>Traffic</h4><p>2 road disruptions</p></div>
        <span class="ah-badge-circle warn">!</span><span class="ah-chev">&rsaquo;</span>
      </div>
      ${renderAlertSplitThumb({
        title: "Road Closures & Detours (TSL)",
        subtitle: "Southern Main Rd • La Brea By-Pass",
        badge: "CONFIRMED",
        badgeCls: "red",
        sceneImg: "./assets/story_caroni_gauge.jpg",
        signerImg: "./assets/tsl_signer_sim.jpg",
        onClick: "event.stopPropagation();openP2Study('alerts-learn-traffic')"
      })}
    </div>
    <div class="ah-ov-sec-card" onclick="setAlertsScreen('utilities')">
      <div class="ah-list-card ah-list-card-inner">
        <img class="ah-card-ico" src="./assets/alerts/ah_ico_utilities.png" alt="" />
        <div class="ah-card-mid"><h4>Utilities</h4><p>Power and water updates</p></div>
        <span class="ah-badge-circle ok">&#10003;</span><span class="ah-chev">&rsaquo;</span>
      </div>
      ${renderAlertSplitThumb({
        title: "Utilities Status (TSL)",
        subtitle: "Electricity Restored • Water Low Pressure",
        badge: "VERIFIED",
        badgeCls: "green",
        sceneImg: "./assets/story_studio_anchor.jpg",
        signerImg: "./assets/pip_tsl_indo_trini.jpg",
        onClick: "event.stopPropagation();openP2Study('alerts-learn-utilities')"
      })}
    </div>
    <div class="ah-ov-sec-card" onclick="setAlertsScreen('community')">
      <div class="ah-list-card ah-list-card-inner">
        <img class="ah-card-ico" src="./assets/alerts/ah_ico_community.png" alt="" />
        <div class="ah-card-mid"><h4>Community Reports</h4><p>${commCount} new local updates</p></div>
        <span class="ah-chev">&rsaquo;</span>
      </div>
      ${renderAlertSplitThumb({
        title: "Community Local Reports (TSL)",
        subtitle: "Belle Vue Rd • Recreation Ground",
        badge: "COMMUNITY",
        badgeCls: "blue",
        sceneImg: "./assets/alerts/ah_comm_flood.jpg",
        signerImg: "./assets/tsl_signer_sim.jpg",
        onClick: "event.stopPropagation();setAlertsScreen('community')"
      })}
    </div>
    <div class="ah-situation-card" onclick="setAlertsScreen('community')">
      <img src="./assets/alerts/ah_situation_bg.jpg" alt="South Trinidad situation view" />
      <div class="ah-situation-ov">
        <span style="font-size:1.4rem">&#128205;</span>
        <div>
          <h4>Situation View</h4>
          <p>South Trinidad</p>
          <span>See all related updates &rsaquo;</span>
        </div>
      </div>
    </div>
  `;
}

function renderWeather() {
  const w = (ahState.data && ahState.data.weather) || {};
  const list = ahState.weatherTab === "3days" ? (w.three_day || []) : ahState.weatherTab === "7days" ? (w.seven_day || []) : (w.hourly || []);
  const icoMap = { rain: "&#127783;", storm: "&#9889;", sun: "&#9728;" };
  return `
    <div class="ah-sub-head">
      <div class="ah-sub-title-grp"><span style="font-size:1.25rem">&#127783;</span><h2>Weather</h2></div>
      <button type="button" class="ah-loc-btn" onclick="openLocationPicker()">&#128205; ${esc(ahState.location)} &#9662;</button>
    </div>
    <div class="ah-weather-hero">
      <div class="ah-w-top">
        <img src="./assets/alerts/ah_ico_cloud_rain_hero.png" alt="Heavy rainfall" />
        <div>
          <div class="ah-w-temp">${w.temp_c ?? 27}&deg;C</div>
          <div class="ah-w-cond">${esc(w.condition || "Heavy Rainfall")}</div>
        </div>
      </div>
      <div class="ah-w-metrics">
        Feels Like ${w.feels_like_c ?? 29}&deg;C &nbsp;|&nbsp; Humidity ${w.humidity_pct ?? 88}%<br/>
        Wind ${esc(w.wind || "18 km/h E")} &bull; Rain Chance ${w.rain_chance_pct ?? 90}%
      </div>
    </div>
    <div class="ah-seg-bar">
      <button type="button" class="ah-seg-pill purple ${ahState.weatherTab === 'today' ? 'active' : ''}" onclick="ahState.weatherTab='today';renderScreen()">Today</button>
      <button type="button" class="ah-seg-pill purple ${ahState.weatherTab === '3days' ? 'active' : ''}" onclick="ahState.weatherTab='3days';renderScreen()">3 Days</button>
      <button type="button" class="ah-seg-pill purple ${ahState.weatherTab === '7days' ? 'active' : ''}" onclick="ahState.weatherTab='7days';renderScreen()">7 Days</button>
    </div>
    <div class="ah-hourly-grid">
      ${list.map((h) => `<div class="ah-hour-tile"><span>${esc(h.time)}</span><div style="font-size:1.15rem">${icoMap[h.kind] || "&#127783;"}</div><strong>${esc(h.temp)}</strong></div>`).join("")}
    </div>
    <div class="ah-learn-cta" onclick="openP2Study('alerts-learn-weather')">
      <img src="./assets/p2/p2_ico_grad_cap.png?v=2" alt="" />
      <div style="flex:1">
        <h4>Understand this weather</h4>
        <p>What does a rainfall warning mean? (Open in Learn)</p>
      </div>
      <span class="ah-chev">&rsaquo;</span>
    </div>
    ${renderAlertSplitThumb({
      title: "Weather Briefing (TSL)",
      subtitle: "Tap to watch & study rainfall signs",
      badge: "TSL SIGNED",
      badgeCls: "blue",
      sceneImg: "./assets/alerts/ah_situation_bg.jpg",
      signerImg: "./assets/alerts/ah_weather_tsl_presenter.jpg",
      onClick: "openP2Study('alerts-learn-weather')"
    })}
  `;
}

function renderTraffic() {
  const tr = (ahState.data && ahState.data.traffic) || { items: [] };
  const q = ahState.searchQuery.trim().toLowerCase();
  const items = (tr.items || []).filter((x) => !q || `${esc(x.title)} ${esc(x.detail)} ${x.status}`.toLowerCase().includes(q));
  const pillCls = { CONFIRMED: "red", REPORTED: "amber", VERIFIED: "green" };
  return `
    <div class="ah-sub-head">
      <div class="ah-sub-title-grp"><span style="font-size:1.25rem">&#128663;</span><h2>Traffic</h2></div>
      <button type="button" class="ah-loc-btn" onclick="openLocationPicker()">&#128205; ${esc(ahState.location)} &#9662;</button>
    </div>
    <div class="ah-seg-bar">
      <button type="button" class="ah-seg-pill ${ahState.trafficTab === 'updates' ? 'active' : ''}" onclick="ahState.trafficTab='updates';renderScreen()">Updates</button>
      <button type="button" class="ah-seg-pill ${ahState.trafficTab === 'map' ? 'active' : ''}" onclick="ahState.trafficTab='map';renderScreen()">Map</button>
      <button type="button" class="ah-seg-pill ${ahState.trafficTab === 'routes' ? 'active' : ''}" onclick="ahState.trafficTab='routes';renderScreen()">Routes</button>
    </div>
    ${ahState.trafficTab === "updates" ? items.map((x) => `
      <div class="ah-list-card" onclick="openP2Study('alerts-learn-traffic')">
        <img class="ah-card-ico" src="${echoUrl(x.icon)}" alt="" />
        <div class="ah-card-mid">
          <h4>${esc(x.title)}</h4>
          <p>${esc(x.detail)}</p>
          <span class="ah-pill-badge ${pillCls[x.status] || 'blue'}">${esc(x.status)}</span>
        </div>
        <span class="ah-chev">&rsaquo;</span>
      </div>
    `).join("") : `
      <div class="ah-list-card" style="display:block;padding:12px">
        <h4 style="margin:0 0 4px">${ahState.trafficTab === "map" ? "Regional Road Map" : "Alternate Detour Routes"} (${esc(ahState.location)})</h4>
        <p style="margin:0;font-size:0.74rem;color:#cbd5e1">Avoid Southern Main Rd (Guapo) &amp; La Brea By-Pass due to floodwater. Use Penal–Siparia bypass.</p>
      </div>
    `}
    ${renderAlertSplitThumb({
      title: "Traffic & Road Closures (TSL)",
      subtitle: "Southern Main Rd • S.S. Erin Rd • La Brea By-Pass",
      badge: "TSL SIGNED",
      badgeCls: "amber",
      sceneImg: "./assets/story_caroni_gauge.jpg",
      signerImg: "./assets/tsl_signer_sim.jpg",
      onClick: "openP2Study('alerts-learn-traffic')"
    })}
    <div class="ah-learn-cta" onclick="openP2Study('alerts-learn-traffic')">
      <img src="./assets/p2/p2_ico_grad_cap.png?v=2" alt="" />
      <div style="flex:1">
        <h4>Learn &amp; Know</h4>
        <p>Reading road and traffic signs (English &amp; TSL)</p>
      </div>
      <span class="ah-chev">&rsaquo;</span>
    </div>
  `;
}

function renderUtilities() {
  const ut = (ahState.data && ahState.data.utilities) || { items: [] };
  const q = ahState.searchQuery.trim().toLowerCase();
  const items = (ut.items || []).filter((x) => !q || `${esc(x.title)} ${x.state} ${esc(x.detail)}`.toLowerCase().includes(q));
  return `
    <div class="ah-sub-head">
      <div class="ah-sub-title-grp"><span style="font-size:1.25rem">&#128268;</span><h2>Utilities</h2></div>
      <button type="button" class="ah-loc-btn" onclick="openLocationPicker()">&#128205; ${esc(ahState.location)} &#9662;</button>
    </div>
    ${items.map((x) => `
      <div class="ah-list-card" onclick="openP2Study('alerts-learn-utilities')">
        <img class="ah-card-ico" src="${echoUrl(x.icon)}" alt="" />
        <div class="ah-card-mid">
          <h4>${esc(x.title)}</h4>
          <div class="ah-status-lbl ${x.status === 'OK' ? 'ok' : 'warn'}">${esc(x.state)}</div>
          ${x.detail ? `<p>${esc(x.detail)}</p>` : ""}
          <p style="color:#94a3b8;font-size:0.62rem">${esc(x.updated)}</p>
        </div>
        <span class="ah-badge-circle ${x.status === 'OK' ? 'ok' : 'warn'}">${x.status === 'OK' ? '&#10003;' : '!'}</span>
      </div>
    `).join("")}
    ${renderAlertSplitThumb({
      title: "Utilities Status Briefing (TSL)",
      subtitle: "Electricity Restored • Water Low Pressure",
      badge: "TSL SIGNED",
      badgeCls: "green",
      sceneImg: "./assets/story_studio_anchor.jpg",
      signerImg: "./assets/pip_tsl_indo_trini.jpg",
      onClick: "openP2Study('alerts-learn-utilities')"
    })}
    <div class="ah-learn-cta" onclick="openP2Study('alerts-learn-utilities')">
      <img src="./assets/p2/p2_ico_grad_cap.png?v=2" alt="" />
      <div style="flex:1">
        <h4>Understand Utility Terms</h4>
        <p>Outage, low pressure, service restoration and more.</p>
      </div>
      <span class="ah-chev">&rsaquo;</span>
    </div>
  `;
}

function renderCommunityReports() {
  const apiList = (ahState.data && Array.isArray(ahState.data.community_reports) && ahState.data.community_reports.length)
    ? ahState.data.community_reports
    : null;
  const fallbackImgs = ["./assets/alerts/ah_comm_flood.jpg", "./assets/alerts/ah_comm_tree.jpg", "./assets/alerts/ah_comm_a11y.jpg"];
  const reports = apiList
    ? apiList.map((r, i) => {
        const isMy = (r.contributor_name || "").toLowerCase().includes("alerts hub user");
        const stLabel = r.topic_tag || r.status || "Community";
        const cls = /access/i.test(stLabel) ? "green" : /watch|weather|drain|road/i.test(stLabel) ? "amber" : "blue";
        return {
          id: r.post_id || `cr-${i}`,
          tab: isMy ? "my" : "nearby",
          title: r.title || "Community Update",
          loc: r.parish || ahState.location,
          age: r.event_when || "Recent",
          status: stLabel,
          cls,
          img: r.image_url ? echoUrl(r.image_url) : fallbackImgs[i % fallbackImgs.length],
        };
      })
    : [
        { id: "cr-1", tab: "nearby", title: "Flooding on Belle Vue Road", loc: ahState.location, age: "15 min ago", status: "Community", cls: "blue", img: "./assets/alerts/ah_comm_flood.jpg" },
        { id: "cr-2", tab: "nearby", title: "Tree blocking road near Recreation Ground", loc: ahState.location, age: "42 min ago", status: "Corroborated", cls: "amber", img: "./assets/alerts/ah_comm_tree.jpg" },
        { id: "cr-3", tab: "my", title: "Accessibility barrier at public building", loc: ahState.location, age: "1 hr ago", status: "Confirmed", cls: "green", img: "./assets/alerts/ah_comm_a11y.jpg" },
      ];
  const q = ahState.searchQuery.trim().toLowerCase();
  const visible = reports.filter((r) =>
    (ahState.commTab === "all" || r.tab === ahState.commTab) &&
    (!q || `${esc(r.title)} ${r.status} ${r.loc}`.toLowerCase().includes(q))
  );
  return `
    <div class="ah-sub-head">
      <div class="ah-sub-title-grp"><span style="font-size:1.25rem">&#128101;</span><h2>Community Reports</h2></div>
      <button type="button" class="ah-loc-btn" onclick="openLocationPicker()">&#128205; ${esc(ahState.location)} &#9662;</button>
    </div>
    <div class="ah-seg-bar">
      <button type="button" class="ah-seg-pill purple ${ahState.commTab === 'all' ? 'active' : ''}" onclick="ahState.commTab='all';renderScreen()">All (${reports.length})</button>
      <button type="button" class="ah-seg-pill purple ${ahState.commTab === 'nearby' ? 'active' : ''}" onclick="ahState.commTab='nearby';renderScreen()">Nearby</button>
      <button type="button" class="ah-seg-pill purple ${ahState.commTab === 'my' ? 'active' : ''}" onclick="ahState.commTab='my';renderScreen()">My Reports</button>
    </div>
    ${visible.length ? visible.map((r, idx) => {
      const signerImgs = ["./assets/tsl_signer_sim.jpg", "./assets/pip_tsl_indo_trini.jpg", "./assets/alerts/ah_weather_tsl_presenter.jpg"];
      return `
      <div class="ah-comm-split-card" onclick="window.location.href='./'">
        ${renderAlertSplitThumb({
          title: r.title,
          subtitle: `${r.loc} • ${r.age}`,
          badge: r.status,
          badgeCls: r.cls,
          sceneImg: r.img,
          signerImg: signerImgs[idx % signerImgs.length],
          onClick: "window.location.href='./'"
        })}
      </div>`;
    }).join("") : `<div class="ah-list-card" style="justify-content:center;color:#94a3b8;font-size:0.76rem">No reports in this tab yet.</div>`}
    <button type="button" class="ah-cta-primary" onclick="openReportModal('Submit a Report')">&#128247; Submit a Report</button>
    <button type="button" class="ah-cta-outline" onclick="openReportModal('Report an Accessibility Issue')">&#9855; Report an Accessibility Issue</button>
  `;
}

window.openReportModal = (title) => {
  const tag = /accessibility/i.test(title) ? "Local Access" : "Community";
  openAlertsSheet(`
    <div style="display:flex;justify-content:space-between;align-items:center">
      <strong>${esc(title)}</strong>
      <button type="button" style="background:none;border:none;color:#fff;font-size:1.1rem;cursor:pointer" onclick="closeAlertsSheet()">&times;</button>
    </div>
    <input id="ah-rep-title" class="ah-sheet-row" style="cursor:text" placeholder="Describe issue in ${esc(ahState.location)}..." />
    <button type="button" class="ah-cta-primary" onclick="submitHubReport('${tag}')">Publish Community Report</button>
  `);
};
window.submitHubReport = async (tag = "Local Access") => {
  const t = (document.getElementById("ah-rep-title")?.value || "").trim();
  if (!t) {
    showAlertsToast("Please enter a short description.", true);
    return;
  }
  try {
    const res = await fetch(echoUrl("/v1/wrapper/community"), {
      method: "POST",
      headers: { "Content-Type": "application/json", "X-Echo-Mode": "SIMULATED" },
      body: JSON.stringify({ title: t, summary: t, parish: ahState.location, topic_tag: tag, contributor_name: "Alerts Hub User" }),
    });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    closeAlertsSheet();
    showAlertsToast("Community report published!");
    await loadHubData();
    ahState.commTab = "my";
    renderScreen();
  } catch (err) {
    showAlertsToast(`Could not publish report (${esc(err.message)}).`, true);
  }
};

function renderScreen() {
  const vp = document.getElementById("ah-viewport");
  if (!vp) return;
  if (ahState.screen === "weather") vp.innerHTML = renderWeather();
  else if (ahState.screen === "traffic") vp.innerHTML = renderTraffic();
  else if (ahState.screen === "utilities") vp.innerHTML = renderUtilities();
  else if (ahState.screen === "community") vp.innerHTML = renderCommunityReports();
  else vp.innerHTML = renderOverview();
}

async function loadHubData() {
  try {
    const res = await fetch(echoUrl(`/v1/alerts/hub?location=${encodeURIComponent(ahState.location)}`), {
      headers: { "X-Echo-Mode": "SIMULATED" },
    });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const data = await res.json();
    if (data && !data.error_code) {
      ahState.data = data;
    }
  } catch (_) {
    // Keep existing data or clean calm defaults on offline / tunnel 404
    if (!ahState.data) {
      ahState.data = {
        emergency: null,
        weather: {
          temp_c: 27, condition: "Heavy Rainfall", feels_like_c: 29, humidity_pct: 88, wind: "18 km/h E", rain_chance_pct: 90,
          hourly: [{ time: "Now", kind: "rain", temp: "27°" }, { time: "3 PM", kind: "rain", temp: "26°" }, { time: "6 PM", kind: "storm", temp: "25°" }, { time: "9 PM", kind: "rain", temp: "24°" }],
          three_day: [{ time: "Today", kind: "rain", temp: "27°" }, { time: "Thu", kind: "storm", temp: "28°" }, { time: "Fri", kind: "sun", temp: "30°" }],
          seven_day: [{ time: "Today", kind: "rain", temp: "27°" }, { time: "Thu", kind: "storm", temp: "28°" }, { time: "Fri", kind: "sun", temp: "30°" }, { time: "Sat", kind: "sun", temp: "31°" }],
        },
        traffic: { items: [] },
        utilities: { items: [] },
        community_reports: [],
      };
    }
  }
  renderScreen();
}

const _reqScr = new URLSearchParams(window.location.search).get("screen");
if (_reqScr && ["overview", "weather", "traffic", "utilities", "community"].includes(_reqScr)) {
  ahState.screen = _reqScr;
}
loadHubData();
