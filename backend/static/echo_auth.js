/* Echo Alert web client helper.
   - Gives every browser its own device identity (stored in localStorage) and attaches it to same-origin /v1/ calls.
   - Dev consoles (Studio, Simulator) opt in with window.ECHO_STAFF_SHIM = true to use loopback-only demo staff tokens.
     A production console must use real staff sign-in instead.
   - Opens the live-push stream with a short-lived ticket, so no long-lived token appears in a URL, and reconnects with replay.
   - Provides window.escHtml for safe HTML templating. */
(function () {
  "use strict";
  if (window.EchoAuth) return;

  var BASE = window.location.pathname.indexOf("/echo-alert") === 0 ? "/echo-alert" : "";
  var DEVICE_KEY = "echo_web_device_token";
  var origFetch = window.fetch.bind(window);
  var devicePromise = null;
  var staffPromises = {};

  window.escHtml = function (s) {
    return String(s == null ? "" : s).replace(/[&<>"']/g, function (c) {
      return { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c];
    });
  };

  function tokenExp(t) {
    try {
      var s = String(t).split(".")[1].replace(/-/g, "+").replace(/_/g, "/");
      while (s.length % 4) s += "=";
      return JSON.parse(atob(s)).exp || 0;
    } catch (e) {
      return 0;
    }
  }
  function isFresh(t) { return !!t && tokenExp(t) - Date.now() / 1000 > 86400; }
  function stored() { try { return localStorage.getItem(DEVICE_KEY) || ""; } catch (e) { return ""; } }
  function store(t) { try { localStorage.setItem(DEVICE_KEY, t); } catch (e) { /* private mode */ } }

  function registerDevice() {
    var prev = stored();
    var headers = { "Content-Type": "application/json", "X-Echo-Mode": "SIMULATED" };
    if (prev) headers["Authorization"] = "Bearer " + prev;
    return origFetch(BASE + "/v1/devices/register", {
      method: "POST",
      headers: headers,
      body: JSON.stringify({ platform: "web", app_version: "1.2.0-prod", parish: "Port of Spain" })
    }).then(function (r) {
      if (!r.ok) throw new Error("device registration failed (" + r.status + ")");
      return r.json();
    }).then(function (d) {
      store(d.token);
      return d.token;
    });
  }

  function deviceToken(force) {
    if (!force) {
      var t = stored();
      if (isFresh(t)) return Promise.resolve(t);
    }
    if (!devicePromise) {
      devicePromise = registerDevice().then(function (t) { devicePromise = null; return t; },
                                            function (e) { devicePromise = null; throw e; });
    }
    return devicePromise;
  }

  function staffToken(role) {
    if (!staffPromises[role]) {
      staffPromises[role] = origFetch(BASE + "/v1/auth/demo-token", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ actor_id: "console-" + role.toLowerCase(), role: role, mode: "SIMULATED" })
      }).then(function (r) {
        if (!r.ok) throw new Error("demo token unavailable (" + r.status + ")");
        return r.json();
      }).then(function (d) { return d.token; })
        .catch(function (e) { delete staffPromises[role]; throw e; });
    }
    return staffPromises[role];
  }

  var EXEMPT = /^\/v1\/(devices\/register|auth\/demo-token|aneesa\/|events\/)/;
  var STAFF_GET = [
    [/^\/v1\/cms\/(panel-review|media|conditions|categories|alert-panel)$/, "CHIEF_EDITOR"],
    [/^\/v1\/(config\/remote|devices)$/, "CHIEF_EDITOR"],
    [/^\/v1\/audit\/verify$/, "CMS_ADMIN"],
    [/^\/v1\/(sos|curator\/queue)$/, "SUPERVISOR"]
  ];
  var STAFF_POST = [[/^\/v1\/(curator\/ingest|utilities\/outages)$/, "SUPERVISOR"]];

  function staffRole(method, path) {
    if (!window.ECHO_STAFF_SHIM) return null;
    var table = method === "GET" ? STAFF_GET : (method === "POST" ? STAFF_POST : []);
    for (var i = 0; i < table.length; i++) {
      if (table[i][0].test(path)) return table[i][1];
    }
    return null;
  }

  window.fetch = function (input, init) {
    var method, hdrs, path;
    try {
      var url = new URL(typeof input === "string" ? input : ((input && input.url) || String(input)), window.location.href);
      if (url.origin !== window.location.origin) return origFetch(input, init);
      path = url.pathname.indexOf(BASE + "/v1/") === 0 ? url.pathname.slice(BASE.length) : url.pathname;
      if (path.indexOf("/v1/") !== 0 || EXEMPT.test(path)) return origFetch(input, init);
      method = String((init && init.method) || (input && typeof input !== "string" && input.method) || "GET").toUpperCase();
      hdrs = new Headers((init && init.headers) || (input && typeof input !== "string" ? input.headers : undefined) || undefined);
      if (hdrs.has("Authorization")) return origFetch(input, init);
    } catch (e) {
      return origFetch(input, init);
    }
    var role = staffRole(method, path);
    function getTok(force) { return role ? staffToken(role) : deviceToken(force); }
    function send(tok) {
      var h = new Headers(hdrs);
      h.set("Authorization", "Bearer " + tok);
      return origFetch(input, Object.assign({}, init || {}, { headers: h }));
    }
    return getTok(false).then(send).then(function (res) {
      if (res.status === 401 && !role) return getTok(true).then(send);  // stale device token: re-register once
      return res;
    }, function () {
      return origFetch(input, init);
    });
  };

  function postTicket(tok) {
    return origFetch(BASE + "/v1/events/ticket", {
      method: "POST",
      headers: { "Authorization": "Bearer " + tok, "Content-Type": "application/json", "X-Echo-Mode": "SIMULATED" },
      body: "{}"
    });
  }
  function eventStreamUrl(lastId) {
    return deviceToken(false).then(postTicket).then(function (r) {
      if (r.status === 401) return deviceToken(true).then(postTicket);
      return r;
    }).then(function (r) {
      if (!r.ok) throw new Error("stream ticket failed (" + r.status + ")");
      return r.json();
    }).then(function (d) {
      return BASE + "/v1/events/stream?ticket=" + encodeURIComponent(d.ticket) +
             (lastId ? "&last_event_id=" + encodeURIComponent(lastId) : "");
    });
  }

  // EventSource that survives ticket expiry and network drops, resuming from the last event it saw.
  function ResilientEventSource() {
    this.listeners = [];
    this.es = null;
    this.closed = false;
    this.backoff = 1000;
    this.lastId = "";
    this._open();
  }
  ResilientEventSource.prototype._wrap = function (cb) {
    var self = this;
    return function (e) {
      if (e && e.lastEventId) self.lastId = e.lastEventId;
      cb(e);
    };
  };
  ResilientEventSource.prototype.addEventListener = function (type, cb) {
    var wrapped = this._wrap(cb);
    this.listeners.push([type, wrapped]);
    if (this.es) this.es.addEventListener(type, wrapped);
  };
  ResilientEventSource.prototype._retry = function () {
    var self = this;
    if (self.closed) return;
    setTimeout(function () { self._open(); }, self.backoff);
    self.backoff = Math.min(self.backoff * 2, 30000);
  };
  ResilientEventSource.prototype._open = function () {
    var self = this;
    if (self.closed) return;
    eventStreamUrl(self.lastId).then(function (url) {
      if (self.closed) return;
      var es = new EventSource(url);
      self.es = es;
      self.listeners.forEach(function (l) { es.addEventListener(l[0], l[1]); });
      es.onopen = function () { self.backoff = 1000; };
      es.onerror = function () {
        if (es.readyState === 2) {  // CLOSED: the browser will not retry on its own (e.g. expired ticket)
          self.es = null;
          self._retry();
        }
      };
    }, function () { self._retry(); });
  };
  ResilientEventSource.prototype.close = function () {
    this.closed = true;
    if (this.es) this.es.close();
  };

  window.EchoAuth = {
    deviceToken: deviceToken,
    staffToken: staffToken,
    eventStreamUrl: eventStreamUrl,
    openEventSource: function () { return new ResilientEventSource(); }
  };
})();
