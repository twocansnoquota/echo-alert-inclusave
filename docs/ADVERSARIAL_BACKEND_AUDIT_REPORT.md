# Echo Alert × Inclusave — Adversarial Backend & Database Audit Report

**Scope Audited (Line-by-Line):**
- `backend/server.py` (3,445 lines — unified HTTP/1.1 API, SQLite WAL persistence including `story_comments` & `story_sync_settings`, SSE broker, media streamer, static server)
- `backend/app.py` (19 lines — `ThreadingHTTPServer` entrypoint)
- `backend/caption_sync_worker.py` (589 lines — Whisper ASR + MediaPipe Pose + DTW + Ollama VLM caption-sync pipeline)
- `backend/static/dual_feed.js` & `backend/static/dual_feed.css` (Inclusave Dual-Feed Player, Upres Comparison Slider, Literal Below-Video Captions, Cinema Mode, and DHH Signed Commentary with `localStorage` fallback)

**Audit Posture:** Zero assumptions, life-safety critical lens. Every SQLite query, transaction, lock, HTTP route, auth check, and subprocess call was inspected for everyday resilience, concurrency safety, and security.

---

## 1. Executive Summary & Immediate Hardenings Applied

| Severity | Total Findings | Remediated & Verified Now | Remaining Pre-Production Gate |
|---|---:|---:|---:|
| **CRITICAL** | 5 | 2 (FK enforcement + runtime indexes; safe JSON/token guards) | 3 (Replace demo-token with IdP/OAuth2, fail-closed env secrets, auth on remaining admin/SOS read routes) |
| **HIGH** | 8 | 4 (Case-insensitive stream block + realpath traversal guard, daemon threads, SSE story push, malformed JSON 400 guard) | 4 (Full `db_conn()` context-manager refactor across all 35 call sites, multi-user ID isolation, live DB-backed `/v1/alerts/hub`, strict `VERIFIED_STREAMABLE` publish gate) |
| **MEDIUM** | 6 | 3 (RFC 9110 suffix Range + `Content-Length: 0`, `ffmpeg` 90s timeout, `--push-url` http/https SSRF guard) | 3 (Rate limiting, full audit log coverage on all mutations, PyAV `try/finally` close) |
| **LOW** | 1 | — | 1 (Deduplicate PUT/POST categories & sync routes, percent-decoding) |

### Verified Live After Hardening (`http://127.0.0.1:8121`)
- `PRAGMA foreign_keys = 1` confirmed on every runtime `get_conn()` connection (`busy_timeout = 5000ms`).
- `6` new composite SQLite indexes created and verified: `idx_alerts_mode_state`, `idx_stories_mode_state`, `idx_sos_mode_created`, `idx_comm_mode_created`, `idx_util_mode_updated`, `idx_devices_seen`.
- Malformed JSON (`POST /v1/sos` with `{bad`) returns **`400 ERR_BAD_JSON`** instead of dropping connection / 500.
- Windows case-variation stream bypass (`GET /Assets/Streams/test.mp4`) returns **`403 ERR_DIRECT_DOWNLOAD_DISABLED`**.
- Invalid auth mode (`POST /v1/auth/demo-token` with `{"mode":"INVALID"}`) returns **`403 ERR_AUTH_DENIED`** instead of 500.
- `Iteration1Server` now sets `daemon_threads = True` and `allow_reuse_address = True` so shutdown does not hang on active SSE connections.

---

## 2. Detailed Adversarial Findings Register

### CRITICAL
1. **Unauthenticated Privilege Escalation (`POST /v1/auth/demo-token`, `server.py:2807`)**: Any caller can mint a signed Bearer token for `SUPERVISOR`, `CHIEF_EDITOR`, `CMS_ADMIN`, `RESPONDER`, or `CURATOR` without credentials. **Required for Production:** Gate behind `ECHO_ALLOW_DEMO_TOKENS=1` in dev only; replace with OIDC/OAuth2 + MFA for agency/editorial staff.
2. **Hardcoded Fallback Secrets (`server.py:23-29`)**: `ECHO_SIM_SECRET`, `ECHO_SBX_SECRET`, `ANEESA_PREVIEW_PASSWORD`, and `ANEESA_SESSION_SECRET` fall back to literal strings in source code. **Required for Production:** Fail-closed on startup if secrets are unset in environment/vault.
3. **Unauthenticated Sensitive / Life-Safety Endpoints**: `GET /v1/sos` (exposes citizen landmarks/consent), `POST /v1/utilities/outages`, `POST/GET /v1/curator/*`, `GET /v1/audit/verify` (CPU + `DB_LOCK` DoS), and optional-auth `GET /v1/events/stream`. **Required for Production:** Enforce Bearer RBAC on all responder, curator, and audit routes.
4. **SQLite `PRAGMA foreign_keys = ON` Not Set Per Connection (`server.py:313`)** — **FIXED NOW**: `get_conn()` now executes `PRAGMA foreign_keys = ON;` and `PRAGMA busy_timeout = 5000;` on every connection.
5. **Unclosed SQLite Connections on Exception (`server.py` 35+ call sites)**: `get_conn()` calls lack `try/finally: conn.close()`, risking leaked handles/WAL locks if an exception occurs mid-handler. **Next Refactor:** Wrap `get_conn()` in a `@contextmanager` (`with db_conn(self.server.db_path) as conn:`) with automatic rollback on exception and guaranteed close.

### HIGH
6. **Path Traversal Prefix & Windows Case Bypass (`_serve_static`, `server.py:1828`)** — **FIXED NOW**: Enforced `.lower()` on `assets/streams/` guard, switched to `os.path.realpath()` + `os.path.commonpath()`, used `with open(...)`, and added `X-Content-Type-Options: nosniff` and `X-Frame-Options: SAMEORIGIN`.
7. **SSE Unbounded Threads & Shutdown Hang (`Iteration1Server`, `server.py:1776`)** — **PARTIALLY FIXED NOW**: Added `daemon_threads = True` and `allow_reuse_address = True`. **For Production:** Move from stdlib `ThreadingHTTPServer` to ASGI (`FastAPI`/`Uvicorn`) + Redis pub/sub with mode-scoped channels (`SIMULATED` vs `LIVE_AUTHORIZED`).
8. **Uncaught JSON / Token / Input Validation Crashes (`_read_json`, `verify_token_raw`)** — **FIXED NOW**: `_read_json()` rejects negative/oversized `Content-Length`, catches `UnicodeDecodeError`/`JSONDecodeError`, and enforces dict root; `verify_token_raw()` safely converts decode/parse errors to `401 ERR_INVALID_TOKEN`; `do_POST` returns `400 ERR_BAD_JSON`.
9. **Hardcoded `'demo-citizen-01'` Multi-User Collision**: All bookmarks, learning segments, preferences, and SOS idempotency keys share one user ID. **Next Refactor:** Derive `user_id` from authenticated device/user token (`claims["sub"]`).
10. **Hardcoded `/v1/alerts/hub` Payload & Uneven Alert TTL Expiry**: `/v1/alerts/hub` echoes `location` without filtering DB rows, and alert TTL expiry only runs inside `/v1/wrapper/home`. **Next Refactor:** Extract `expire_stale_alerts(conn, mode)` and query live `cms_conditions` + `utility_notices` filtered by parish.
11. **Missing SSE Broadcasts on Secondary Mutations**: Added `SSE_EVENT_BUS.publish("story_published", ...)` on story transitions. Next: also broadcast on `PUT /v1/cms/conditions`, `POST /v1/sos`, and `POST /v1/responder/sos/<id>/reply`.
12. **Caption Accessibility Gate Check (`APPROVE_AND_PUBLISH`, `server.py:3227`)**: Currently checks `if not mcues:` rather than `gate_status == 'VERIFIED_STREAMABLE'`. **Next Refactor:** Enforce zero unapproved/unsigned cues before allowing `PUBLISHED`.
13. **`seed_db()` Startup Overwrites**: The `else:` branch updates seeded story rows on restart, overwriting editorial edits. **Next Refactor:** Convert to versioned one-time migrations.

### MEDIUM & LOW
14. **Media Range-Request & HTTP/1.1 Framing (`_serve_video_stream`, `do_HEAD`)** — **FIXED NOW**: Added RFC 9110 suffix range (`bytes=-500`) handling, invalid/multi-range `416` guard, and `Content-Length: 0` on `416` and `HEAD`.
15. **Missing Secondary DB Indexes** — **FIXED NOW**: Added 6 composite indexes in `SCHEMA_SQL`.
16. **Worker Subprocess Timeout & SSRF (`caption_sync_worker.py`)** — **FIXED NOW**: Added `timeout=90` to `ffmpeg`, enforced `http://`/`https://` scheme check on `--push-url`, and URL-encoded `story_id`.
17. **Remaining Medium/Low Items**: Rate-limit `/v1/aneesa/unlock`, `/v1/sos`, and `/v1/wrapper/stories/<id>/comments` (plus enforce payload size limits on `signed_video_data_url` uploads), add `Secure` cookie flag behind TLS, enforce `expected_revision_seq` on alert cancel and SOS reply, verify `request_sha256` on SOS idempotency hits, and close PyAV container in `finally` in `_serve_scrub_frame()`.
18. **Dual-Feed Commentary & Sync Endpoints (`server.py:313-335`, `3023-3055`)**: Added `story_comments` (`CHECK (comment_type IN ('text', 'signed_video'))`) and `story_sync_settings` tables with `idx_story_comments_sid`. Note: `dual_feed.js` includes a client-side `localStorage` fallback if the live gateway service has not yet been restarted to pick up the new routes; in production, all comment/sync mutations should require authenticated session/device tokens and server-side media validation.


---

## Addendum: remediation status (30 Dec 2026)

A follow-up review applied hardening patches P1-P19 to this codebase and re-verified several claims above against the code.

**Fixed in code:** demo-token is opt-in, loopback-only and role-validated; secrets fail closed (no literals); auth added to SOS, curator, outage, audit and CMS read routes; per-device identity replaces the shared `demo-citizen-01` user; device registration no longer accepts a client-chosen id; live push requires a token or short-lived ticket, is scoped by mode, capped, and resumable; connections are always closed via a context manager; signed-video uploads are authenticated, validated and quota-limited; security headers (including a Content-Security-Policy) are sent on every response; rate limits on unlock, registration, SOS, comments and audit verify; optimistic-concurrency checks on alert cancel and SOS reply; SOS idempotency checks the request hash; the caption gate now requires `VERIFIED_STREAMABLE`; HTML templates escape API text; Android runs the sound listener in a microphone foreground service; cleartext HTTP is debug-only.

**Corrections to this report:** the scrub-frame cache was already bounded (FIFO, 360 entries); the invalid-mode SOS case is rejected by a database CHECK constraint (a 500, not stored data); the service worker never cached `/v1/` responses (the stale-data risk is the app's own offline feed cache).

**Still open:** OIDC/MFA staff sign-in to replace demo tokens; token revocation; per-user (not per-story) sync offsets; versioned database migrations; background alert expiry; real sound-classification model and evaluation; splitting the large Android files. See `docs/SECURITY_SETUP.md` for setup and `Audit_Register` in the workbook for the full list.
