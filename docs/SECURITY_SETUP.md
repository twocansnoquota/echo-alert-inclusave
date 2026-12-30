# Security setup

The hardening patches change how the backend starts and how clients authenticate.

## Start the backend (development)

1. In PowerShell, from the project root: `. .\dev_env.ps1` (note the leading dot). The first run creates `.env.local` with fresh random secrets and prints the preview password.
2. Start the server: `python backend\app.py`.
3. Run the tests: `python -m pytest backend\tests -q` (the tests set their own throw-away secrets).

`dev_env.ps1` also sets `ECHO_ALLOW_DEMO_TOKENS=1`, which lets the Studio, Simulator and the caption worker mint staff tokens from this computer only. Never set it in production.

## Environment variables

| Variable | Purpose |
|---|---|
| ECHO_SIM_SECRET, ECHO_SBX_SECRET | Token and response-signing keys (at least 32 characters). The server will not start without them. |
| ANEESA_SESSION_SECRET | Signs the preview-gate cookie (at least 32 characters). |
| ANEESA_PREVIEW_PASSWORD | Preview-gate password (at least 12 characters). |
| ECHO_ALLOW_DEMO_TOKENS | Set to 1 in development only. Enables `/v1/auth/demo-token` for loopback requests. |
| ECHO_WORKER_TOKEN | Optional service token for the caption worker, used instead of a demo token. |
| ECHO_COOKIE_SECURE | Set to 1 when served over HTTPS to add the Secure flag to the preview cookie. |

Generate a value with: `python -c "import secrets; print(secrets.token_urlsafe(48))"`. Rotate any secret that was ever stored in source code or backups.

## How clients authenticate now

- Every phone or browser registers once (`POST /v1/devices/register`) and receives a token for its own device identity. It presents that token on later registrations to keep the same identity (saved stories, preferences).
- The web pages load `echo_auth.js`, which does this automatically, attaches the token to `/v1/` calls, and opens the live-push stream using a short-lived ticket (`POST /v1/events/ticket`).
- The Android app sends its device token on every call, including the event stream.
- Staff-only routes need a staff role. The Studio and Simulator use development tokens; a real deployment needs staff sign-in (OIDC) before going live.

## Backups

`python backup_inclusave.py` copies the project (without secrets or database files) and takes a consistent copy of the SQLite database. Keep the OneDrive copy encrypted: the database contains citizen SOS data.

## Known follow-ups

OIDC/MFA staff sign-in, token revocation, per-user sync offsets, versioned database migrations, background alert expiry, a validated sound-classification model, and splitting the large Android files.
