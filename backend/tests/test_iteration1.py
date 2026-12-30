import json
import os
import sys
import tempfile
import threading
import unittest
import urllib.error
import urllib.request

BACKEND_DIR = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
sys.path.insert(0, BACKEND_DIR)

# Test-only secrets: the server refuses to start without them, and demo tokens are opt-in.
os.environ.setdefault("ECHO_SIM_SECRET", "test-sim-secret-0123456789-abcdefghijklmnop")
os.environ.setdefault("ECHO_SBX_SECRET", "test-sbx-secret-0123456789-abcdefghijklmnop")
os.environ.setdefault("ANEESA_SESSION_SECRET", "test-aneesa-session-0123456789-abcdefghij")
os.environ["ANEESA_PREVIEW_PASSWORD"] = "EchoAneesa-2026!"
os.environ["ECHO_ALLOW_DEMO_TOKENS"] = "1"

from server import Iteration1Handler, Iteration1Server  # noqa: E402


class Iteration1IntegrationTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tmpdir = tempfile.TemporaryDirectory()
        cls.db_path = os.path.join(cls.tmpdir.name, "test_iter1.db")
        cls.srv = Iteration1Server(("127.0.0.1", 0), Iteration1Handler, db_path=cls.db_path)
        cls.port = cls.srv.server_address[1]
        cls.thread = threading.Thread(target=cls.srv.serve_forever, daemon=True)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls):
        cls.srv.shutdown()
        cls.srv.server_close()
        cls.tmpdir.cleanup()

    def req(self, path, method="GET", body=None, headers=None):
        hdrs = dict(headers or {})
        data = None
        if body is not None:
            data = json.dumps(body).encode("utf-8")
            hdrs["Content-Type"] = "application/json"
        r = urllib.request.Request(f"http://127.0.0.1:{self.port}{path}", data=data, headers=hdrs, method=method)
        try:
            with urllib.request.urlopen(r) as resp:
                return resp.status, json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as err:
            return err.code, json.loads(err.read().decode("utf-8"))

    def device_headers(self):
        """Headers for a freshly registered citizen device (user-data routes now require a device token)."""
        st, d = self.req("/v1/devices/register", "POST", {"platform": "test"}, headers={"X-Echo-Mode": "SIMULATED"})
        self.assertEqual(st, 200)
        return {"Authorization": f"Bearer {d['token']}", "X-Echo-Mode": "SIMULATED"}

    def staff_headers(self, role):
        """Headers for a demo staff token (life-safety and CMS read routes now require a role)."""
        st, d = self.req("/v1/auth/demo-token", "POST", {"actor_id": f"t-{role.lower()}", "role": role, "mode": "SIMULATED"})
        self.assertEqual(st, 200)
        return {"Authorization": f"Bearer {d['token']}", "X-Echo-Mode": "SIMULATED"}

    def test_01_wrapper_home_merges_bc7_and_bc2_verified_alert(self):
        st, d = self.req("/v1/wrapper/home", headers={"X-Echo-Mode": "SIMULATED"})
        self.assertEqual(st, 200)
        self.assertEqual(d["mode"], "SIMULATED")
        self.assertTrue(d["active_notice"]["verified"])
        self.assertGreaterEqual(len(d["lead_stories"]), 1)
        # Split alert segments + conditional Echo Alert shortcut (only when active verified emergency exists)
        self.assertIn("amber_status", d["banner_segments"])
        self.assertTrue(d["banner_segments"]["red_alert"]["visible"])
        self.assertEqual(len(d["shortcuts"]), 5)
        self.assertTrue(any(s["key"] == "echo_alert" for s in d["shortcuts"]))
        self.assertEqual([s["key"] for s in d["shortcuts"] if s.get("show_label")], ["services"])

    def test_02_tv_hud_01_chief_editor_cannot_publish_bc2_alert(self):
        _, tok = self.req("/v1/auth/demo-token", "POST", {"actor_id": "ed-1", "role": "CHIEF_EDITOR", "mode": "SIMULATED"})
        st, err = self.req(
            "/v1/alerts", "POST",
            {"title": "Spoofed Alert", "action_text": "Evacuate"},
            headers={"Authorization": f"Bearer {tok['token']}", "X-Echo-Mode": "SIMULATED"}
        )
        self.assertEqual(st, 403)
        self.assertEqual(err["error_code"], "ERR_INSUFFICIENT_SCOPE")

    def test_03_tv_hud_04_05_baked_overlay_and_unvetted_tsl_blocked(self):
        _, tok = self.req("/v1/auth/demo-token", "POST", {"actor_id": "ed-1", "role": "CHIEF_EDITOR", "mode": "SIMULATED"})
        hdr = {"Authorization": f"Bearer {tok['token']}", "X-Echo-Mode": "SIMULATED"}

        # Baked overlay rejected (Gate 2)
        st_ov, err_ov = self.req("/v1/cms/stories", "POST", {"headline": "Test", "summary": "Test sum", "has_baked_overlays": True}, headers=hdr)
        self.assertEqual(st_ov, 422)
        self.assertEqual(err_ov["error_code"], "ERR_BAKED_OVERLAY_DETECTED")

        # Unvetted TSL blocked on PUBLISH (A15)
        st_cr, st_obj = self.req("/v1/cms/stories", "POST", {"headline": "Tobago Advisory", "summary": "Monitor swell", "tsl_track_id": "tsl-tt-unvetted-002"}, headers=hdr)
        self.assertEqual(st_cr, 201)
        st_pub, err_pub = self.req(f"/v1/cms/stories/{st_obj['story_id']}/transition", "POST", {"expected_revision_seq": 1, "action": "APPROVE_AND_PUBLISH"}, headers=hdr)
        self.assertEqual(st_pub, 422)
        self.assertEqual(err_pub["error_code"], "ERR_TSL_UNVETTED")

    def test_04_cms_publish_takedown_and_audit_chain(self):
        _, tok = self.req("/v1/auth/demo-token", "POST", {"actor_id": "ed-1", "role": "CHIEF_EDITOR", "mode": "SIMULATED"})
        hdr = {"Authorization": f"Bearer {tok['token']}", "X-Echo-Mode": "SIMULATED"}
        _, st_obj = self.req("/v1/cms/stories", "POST", {"headline": "Approved TSL Story", "summary": "Clean Layer C story", "tsl_track_id": "tsl-tt-approved-001"}, headers=hdr)
        st_p, pub = self.req(f"/v1/cms/stories/{st_obj['story_id']}/transition", "POST", {"expected_revision_seq": 1, "action": "APPROVE_AND_PUBLISH"}, headers=hdr)
        self.assertEqual(st_p, 200)
        self.assertEqual(pub["lifecycle_state"], "PUBLISHED")

        st_td, td = self.req(f"/v1/cms/stories/{st_obj['story_id']}/transition", "POST", {"expected_revision_seq": 2, "action": "EMERGENCY_TAKEDOWN", "reason": "Correction"}, headers=hdr)
        self.assertEqual(st_td, 200)
        self.assertEqual(td["lifecycle_state"], "TAKEDOWN")

        st_aud, aud = self.req("/v1/audit/verify", headers=self.staff_headers("CMS_ADMIN"))
        self.assertEqual(st_aud, 200)
        self.assertTrue(aud["valid"])

    def test_05_live_authorized_blocked_and_sos_platform_received(self):
        st_blk, _ = self.req("/v1/wrapper/home", headers={"X-Echo-Mode": "LIVE_AUTHORIZED"})
        self.assertEqual(st_blk, 403)
        st_sos, sos = self.req("/v1/sos", "POST", {"landmark_text": "Arima"}, headers={**self.device_headers(), "Idempotency-Key": "iter1-sos-1"})
        self.assertEqual(st_sos, 202)
        self.assertEqual(sos["sos_state"], "PLATFORM_RECEIVED")

    def test_06_echo_alert_shortcut_removed_when_no_active_emergency(self):
        _, tok = self.req("/v1/auth/demo-token", "POST", {"actor_id": "sup-1", "role": "SUPERVISOR", "mode": "SIMULATED"})
        hdr = {"Authorization": f"Bearer {tok['token']}", "X-Echo-Mode": "SIMULATED"}
        st_c, _ = self.req("/v1/alerts/8c1f2a10-7b12-4c9a-9a11-000000000001/cancel", "POST", {"reason": "All clear"}, headers=hdr)
        self.assertEqual(st_c, 200)
        st_h, d = self.req("/v1/wrapper/home", headers={"X-Echo-Mode": "SIMULATED"})
        self.assertEqual(st_h, 200)
        self.assertFalse(d["banner_segments"]["red_alert"]["visible"])
        self.assertEqual(len(d["shortcuts"]), 4)
        self.assertFalse(any(s["key"] == "echo_alert" for s in d["shortcuts"]))

    def test_07_cms_categories_media_stream_206_and_live_badge_gate(self):
        # 1. Verify default 5 categories omit Weather & include Politics/Sports/Lifestyle/Business
        _, home = self.req("/v1/wrapper/home", headers={"X-Echo-Mode": "SIMULATED"})
        self.assertEqual(home["categories"], ["Latest", "Politics", "Sports", "Lifestyle", "Business"])
        # 2. Verify all 34 CMS videos cataloged (12 News + 16 TSL + 6 Alert Sign videos) + protected streaming
        st_m, cat_data = self.req("/v1/cms/media", headers=self.staff_headers("CHIEF_EDITOR"))
        self.assertEqual(st_m, 200)
        self.assertEqual(len(cat_data["media"]), 34)
        # Verify newly ingested Downloads & landing split-panel videos stream cleanly via byte-range 206
        for slug in (
            "sign_language_news_broadcast_0f6231b7.mp4",
            "landing_school_pos_subject_f3d3b201.mp4",
            "landing_school_pos_signer_f3d3b201.mp4",
        ):
            r_new = urllib.request.Request(
                f"http://127.0.0.1:{self.port}/v1/media/stream/{slug}",
                headers={"Range": "bytes=0-1023"},
            )
            with urllib.request.urlopen(r_new) as nresp:
                self.assertEqual(nresp.status, 206)
                self.assertEqual(len(nresp.read()), 1024)
        # Verify HEAD method works cleanly for Android NuPlayer/VideoView
        r_head = urllib.request.Request(f"http://127.0.0.1:{self.port}/v1/media/stream/signing_severe_flooding_safety_a_e1d5408d.mp4", method="HEAD")
        with urllib.request.urlopen(r_head) as hresp:
            self.assertEqual(hresp.status, 200)
            self.assertEqual(hresp.headers.get("Accept-Ranges"), "bytes")
        r_blk = urllib.request.Request(f"http://127.0.0.1:{self.port}/assets/streams/flooded_suburban_street_rising_w_acd54f5d.mp4")
        with self.assertRaises(urllib.error.HTTPError) as ctx:
            urllib.request.urlopen(r_blk)
        self.assertEqual(ctx.exception.code, 403)
        # Open-ended Range (bytes=0-) streams full file length cleanly
        r_rng = urllib.request.Request(
            f"http://127.0.0.1:{self.port}/v1/media/stream/signer_demonstrating_flood_safet_dd26218e.mp4",
            headers={"Range": "bytes=0-"}
        )
        with urllib.request.urlopen(r_rng) as resp:
            self.assertEqual(resp.status, 206)
            self.assertEqual(resp.headers.get("Content-Disposition"), "inline")
            self.assertEqual(len(resp.read()), 1700469)
        # 3. Verify non-breaking VOD story NEVER carries show_live_badge
        _, vod_story = self.req("/v1/wrapper/stories/3f9a1102-1122-4455-8899-abcdef010004")
        self.assertEqual(vod_story["is_live"], 0)
        self.assertFalse(vod_story["show_live_badge"])
        # 4. Verify custom CMS category editing rejects Weather
        _, ed_tok = self.req("/v1/auth/demo-token", "POST", {"actor_id": "ed-1", "role": "CHIEF_EDITOR", "mode": "SIMULATED"})
        st_cat, cat_upd = self.req(
            "/v1/cms/categories", "PUT",
            {"categories": ["Latest", "Weather", "Civic", "Culture", "Economy"]},
            headers={"Authorization": f"Bearer {ed_tok['token']}", "X-Echo-Mode": "SIMULATED"}
        )
        self.assertEqual(st_cat, 200)
        self.assertEqual(cat_upd["categories"], ["Latest", "Civic", "Culture", "Economy"])

    def test_08_alert_expiry_and_non_agency_cancel_blocked(self):
        # Newsroom Chief Editor must NOT be able to cancel/dismiss an active BC-2 alert globally
        _, tok_ed = self.req("/v1/auth/demo-token", "POST", {"actor_id": "ed-1", "role": "CHIEF_EDITOR", "mode": "SIMULATED"})
        st_blk, err_blk = self.req(
            "/v1/alerts/8c1f2a10-7b12-4c9a-9a11-000000000001/cancel",
            "POST",
            {"reason": "Unauthorized dismiss"},
            headers={"Authorization": f"Bearer {tok_ed['token']}", "X-Echo-Mode": "SIMULATED"},
        )
        self.assertEqual(st_blk, 403)
        self.assertEqual(err_blk["error_code"], "ERR_INSUFFICIENT_SCOPE")

        # Publish a new alert, force its expires_at_utc into the past, and verify automatic transition to EXPIRED on /v1/wrapper/home
        _, tok_sup = self.req("/v1/auth/demo-token", "POST", {"actor_id": "sup-1", "role": "SUPERVISOR", "mode": "SIMULATED"})
        hdr_sup = {"Authorization": f"Bearer {tok_sup['token']}", "X-Echo-Mode": "SIMULATED"}
        st_pub, pub = self.req(
            "/v1/alerts",
            "POST",
            {"title": "Short TTL Alert", "action_text": "Stand by", "severity_tier": 3, "region": "Port of Spain"},
            headers=hdr_sup,
        )
        self.assertEqual(st_pub, 201)
        aid = pub["alert_id"]
        import sqlite3
        conn = sqlite3.connect(self.db_path)
        conn.execute("UPDATE alerts SET expires_at_utc='2020-01-01T00:00:00Z' WHERE alert_id=?", (aid,))
        conn.commit()
        conn.close()

        st_home, home = self.req("/v1/wrapper/home", headers={"X-Echo-Mode": "SIMULATED"})
        self.assertEqual(st_home, 200)
        self.assertIsNone(home["active_notice"])
        self.assertFalse(home["banner_segments"]["red_alert"]["visible"])
        st_aud, aud = self.req("/v1/audit/verify", headers=self.staff_headers("CMS_ADMIN"))
        self.assertEqual(st_aud, 200)
        self.assertTrue(aud["valid"])

    def test_09_community_news_feed_detail_interest_and_submission(self):
        # 1. Home wrapper includes community_news separate from broadcast top_stories
        st, home = self.req("/v1/wrapper/home", headers={"X-Echo-Mode": "SIMULATED"})
        self.assertEqual(st, 200)
        self.assertIn("community_news", home)
        self.assertGreaterEqual(len(home["community_news"]), 5)
        first = home["community_news"][0]
        self.assertIn("parish", first)
        self.assertIn("topic_tag", first)
        self.assertIn("contributor_name", first)

        # 2. Topic filtering & detail retrieval
        st_l, filtered = self.req("/v1/wrapper/community?topic=Volunteer", headers={"X-Echo-Mode": "SIMULATED"})
        self.assertEqual(st_l, 200)
        self.assertGreaterEqual(len(filtered["items"]), 1)
        self.assertTrue(all(x["topic_tag"] == "Volunteer" for x in filtered["items"]))

        pid = first["post_id"]
        st_d, detail = self.req(f"/v1/wrapper/community/{pid}", headers={"X-Echo-Mode": "SIMULATED"})
        self.assertEqual(st_d, 200)
        self.assertEqual(detail["post_id"], pid)

        # 3. Interest toggle increments & decrements cleanly
        before_cnt = detail["interested_count"]
        st_i1, inc = self.req(f"/v1/wrapper/community/{pid}/interest", "POST", {"action": "add"}, headers=self.device_headers())
        self.assertEqual(st_i1, 200)
        self.assertEqual(inc["interested_count"], before_cnt + 1)
        st_i2, dec = self.req(f"/v1/wrapper/community/{pid}/interest", "POST", {"action": "remove"}, headers=self.device_headers())
        self.assertEqual(st_i2, 200)
        self.assertEqual(dec["interested_count"], before_cnt)

        # 4. Resident community note submission appends to feed and audit chain
        st_c, created = self.req(
            "/v1/wrapper/community",
            "POST",
            {
                "title": "Saturday Book Swap at Diego Martin Library",
                "parish": "Diego Martin",
                "topic_tag": "Neighbourhood",
                "contributor_name": "West End Readers",
                "summary": "Bring gently used novels and children's books to swap with neighbours.",
            },
            headers=self.device_headers(),
        )
        self.assertEqual(st_c, 201)
        self.assertEqual(created["parish"], "Diego Martin")
        st_aud, aud = self.req("/v1/audit/verify", headers=self.staff_headers("CMS_ADMIN"))
        self.assertEqual(st_aud, 200)
        self.assertTrue(aud["valid"])

    def test_10_aneesa_password_only_mobile_preview_gate(self):
        base = f"http://127.0.0.1:{self.port}"
        # 1. Unauthenticated GET /aneesa shows password gate ONLY (no phone frame, no dev panel, no CMS link)
        with urllib.request.urlopen(f"{base}/aneesa") as r_gate:
            self.assertEqual(r_gate.status, 200)
            gate_html = r_gate.read().decode("utf-8")
        self.assertIn("Access Password", gate_html)
        self.assertNotIn("phone-frame", gate_html)
        self.assertNotIn("dev-panel", gate_html)
        self.assertNotIn("./studio", gate_html)

        # 2. Wrong password rejected with 401
        st_bad, err_bad = self.req("/v1/aneesa/unlock", "POST", {"password": "wrong-password"})
        self.assertEqual(st_bad, 401)
        self.assertEqual(err_bad["error_code"], "ERR_INVALID_PASSWORD")

        # 3. Correct password unlocks and sets HttpOnly session cookie
        req_ok = urllib.request.Request(
            f"{base}/v1/aneesa/unlock",
            data=json.dumps({"password": "EchoAneesa-2026!"}).encode("utf-8"),
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        with urllib.request.urlopen(req_ok) as r_ok:
            self.assertEqual(r_ok.status, 200)
            set_cookie = r_ok.headers.get("Set-Cookie", "")
            self.assertIn("echo_aneesa_preview=", set_cookie)
            self.assertIn("HttpOnly", set_cookie)
        cookie_pair = set_cookie.split(";", 1)[0]

        # 4. Authenticated GET /aneesa serves ONLY the mobile preview (no dev-panel, no CMS link, no collab UI)
        req_prev = urllib.request.Request(f"{base}/aneesa", headers={"Cookie": cookie_pair})
        with urllib.request.urlopen(req_prev) as r_prev:
            self.assertEqual(r_prev.status, 200)
            prev_html = r_prev.read().decode("utf-8")
        self.assertIn("phone-frame", prev_html)
        self.assertIn("app-viewport", prev_html)
        self.assertNotIn("dev-panel", prev_html)
        self.assertNotIn("Open Editorial CMS", prev_html)
        self.assertNotIn("./studio", prev_html)

        # 5. Lock endpoint clears the cookie
        req_lock = urllib.request.Request(f"{base}/v1/aneesa/lock", data=b"{}", headers={"Content-Type": "application/json", "Cookie": cookie_pair}, method="POST")
        with urllib.request.urlopen(req_lock) as r_lock:
            self.assertEqual(r_lock.status, 200)
            self.assertIn("Max-Age=0", r_lock.headers.get("Set-Cookie", ""))

    def test_11_split_screen_caption_sync_gate_and_panel_review(self):
        _, tok = self.req("/v1/auth/demo-token", "POST", {"actor_id": "ed-sync-1", "role": "CHIEF_EDITOR", "mode": "SIMULATED"})
        hdr = {"Authorization": f"Bearer {tok['token']}", "X-Echo-Mode": "SIMULATED"}

        # 1. "No video streams unless captioned": video story without caption sync manifest MUST be blocked on publish
        st_cr, st_obj = self.req(
            "/v1/cms/stories", "POST",
            {
                "headline": "Uncaptioned Video Test",
                "summary": "Should be blocked until captioned",
                "tsl_track_id": "tsl-landing-school-pos-sign",
                "video_clip_url": "/v1/media/stream/landing_school_pos_subject_f3d3b201.mp4",
            },
            headers=hdr,
        )
        self.assertEqual(st_cr, 201)
        sid = st_obj["story_id"]
        st_blk, err_blk = self.req(
            f"/v1/cms/stories/{sid}/transition", "POST",
            {"expected_revision_seq": 1, "action": "APPROVE_AND_PUBLISH"},
            headers=hdr,
        )
        self.assertEqual(st_blk, 422)
        self.assertEqual(err_blk["error_code"], "ERR_UNCAPTIONED_VIDEO")

        # 2. Upload bilingual sync manifest with 1 verified cue + 1 unsigned cue flagged for Deaf Panel review
        st_put, man = self.req(
            f"/v1/cms/sync/{sid}", "PUT",
            {
                "sign_language": "ASL",
                "cues": [
                    {
                        "cue_id": "C_001", "subject_start": 0.0, "subject_end": 2.0,
                        "signer_start": 0.0, "signer_end": 2.3,
                        "subject_caption": "Breaking news update.",
                        "signer_caption": "Breaking news update.",
                        "signer_gloss": "BREAKING NEWS UPDATE",
                        "sign_activity_score": 0.94, "signed_verified": True,
                    },
                    {
                        "cue_id": "C_002", "subject_start": 2.0, "subject_end": 4.0,
                        "signer_start": 2.3, "signer_end": 4.0,
                        "subject_caption": "Stay tuned for shelter locations.",
                        "signer_caption": "[Pending Sign Verification]",
                        "signer_gloss": "AWAITING_SIGN_VERIFY",
                        "sign_activity_score": 0.11, "signed_verified": False,
                    },
                ],
            },
            headers=hdr,
        )
        self.assertEqual(st_put, 200)
        self.assertEqual(man["sign_language"], "ASL")
        self.assertEqual(man["gate_status"], "FLAGGED_PANEL_REVIEW")
        self.assertEqual(man["unsigned_cue_count"], 1)
        self.assertIn("WEBVTT", man["vtt_subject"])
        self.assertIn("[GLOSS]", man["vtt_signer"])

        # 3. Verify unsigned cue is queued in Deaf Panel Review Queue & publishing now succeeds
        st_q, q_data = self.req("/v1/cms/panel-review", headers=self.staff_headers("CHIEF_EDITOR"))
        self.assertEqual(st_q, 200)
        self.assertTrue(any(x["story_id"] == sid and x["cue_id"] == "C_002" and x["status"] == "PENDING_PANEL_REVIEW" for x in q_data["items"]))
        st_pub, pub = self.req(
            f"/v1/cms/stories/{sid}/transition", "POST",
            {"expected_revision_seq": 1, "action": "APPROVE_AND_PUBLISH"},
            headers=hdr,
        )
        self.assertEqual(st_pub, 200)
        self.assertEqual(pub["lifecycle_state"], "PUBLISHED")

        # 4. Deaf Panel approves the flagged unsigned cue -> turns VERIFIED_STREAMABLE & audit chain stays valid
        st_ap, appr = self.req(
            f"/v1/cms/sync/{sid}/cues/C_002/approve", "POST",
            {"signer_caption": "Watch for shelter locations.", "signer_gloss": "WATCH SHELTER LOCATIONS"},
            headers=hdr,
        )
        self.assertEqual(st_ap, 200)
        self.assertEqual(appr["gate_status"], "VERIFIED_STREAMABLE")
        self.assertEqual(appr["unsigned_cue_count"], 0)
        _, get_m = self.req(f"/v1/media/sync/{sid}")
        self.assertEqual(get_m["gate_status"], "VERIFIED_STREAMABLE")
        st_aud, aud = self.req("/v1/audit/verify", headers=self.staff_headers("CMS_ADMIN"))
        self.assertEqual(st_aud, 200)
        self.assertTrue(aud["valid"])

    def test_12_auto_sync_endpoint_runs_open_source_pipeline(self):
        _, tok = self.req("/v1/auth/demo-token", "POST", {"actor_id": "prod-1", "role": "SIGN_PRODUCER", "mode": "SIMULATED"})
        hdr = {"Authorization": f"Bearer {tok['token']}", "X-Echo-Mode": "SIMULATED"}
        st, res = self.req(
            "/v1/cms/sync/3f9a1102-1122-4455-8899-abcdef010000/auto-generate",
            "POST",
            {"sign_language": "TSL", "use_ollama_vlm": False},
            headers=hdr,
        )
        self.assertEqual(st, 200)
        self.assertEqual(res["sign_language"], "TSL")
        self.assertGreaterEqual(len(res["cues"]), 1)
        self.assertEqual(res["gate_status"], "VERIFIED_STREAMABLE")
        self.assertIn("WEBVTT", res["vtt_subject"])
        self.assertIn("[GLOSS]", res["vtt_signer"])


if __name__ == "__main__":
    unittest.main(verbosity=2)
