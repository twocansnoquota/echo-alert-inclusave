"""Security regression tests for the hardening patches (P1-P19).

SecurityHelperTests are pure unit tests. SecurityIntegrationTests start the real server on a random port.
Run from the backend folder:   python -m pytest tests -q      (secrets are set below for tests only)
"""
import base64
import http.client
import json
import os
import sys
import tempfile
import threading
import unittest
import urllib.error
import urllib.parse
import urllib.request

BACKEND_DIR = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
sys.path.insert(0, BACKEND_DIR)

# Test-only secrets: the server refuses to start without them.
os.environ.setdefault("ECHO_SIM_SECRET", "test-sim-secret-0123456789-abcdefghijklmnop")
os.environ.setdefault("ECHO_SBX_SECRET", "test-sbx-secret-0123456789-abcdefghijklmnop")
os.environ.setdefault("ANEESA_SESSION_SECRET", "test-aneesa-session-0123456789-abcdefghij")
os.environ["ANEESA_PREVIEW_PASSWORD"] = "EchoAneesa-2026!"
os.environ["ECHO_ALLOW_DEMO_TOKENS"] = "1"


class SecurityHelperTests(unittest.TestCase):
    def test_rate_limiter_blocks_after_limit_and_is_per_key(self):
        from server import RateLimiter
        r = RateLimiter()
        self.assertEqual([r.allow("a", 3, 60) for _ in range(5)], [True, True, True, False, False])
        self.assertTrue(r.allow("b", 3, 60))

    def test_event_bus_is_scoped_by_mode_and_replays_only_missed_events(self):
        from server import _EventBus
        bus = _EventBus()
        sim = bus.subscribe("SIMULATED", 0)
        sbx = bus.subscribe("SANDBOX", 0)
        self.assertEqual(bus.publish("SIMULATED", "alert_published", {"a": 1}), 1)
        self.assertEqual(sim.get_nowait()[1], "alert_published")
        self.assertTrue(sbx.empty())
        bus.publish("SIMULATED", "x", {})
        replay = bus.subscribe("SIMULATED", 1)          # reconnect after event 1
        self.assertEqual(replay.get_nowait()[0], 2)
        self.assertTrue(replay.empty())
        fresh = bus.subscribe("SIMULATED", bus.current_seq())   # brand-new client: no old alerts replayed
        self.assertTrue(fresh.empty())

    def test_event_bus_evicts_slow_clients_and_caps_connections(self):
        from server import _EventBus
        bus = _EventBus()
        slow = bus.subscribe("SIMULATED", 0)
        for i in range(slow.maxsize + 5):
            bus.publish("SIMULATED", "z", {"i": i})
        self.assertFalse(bus.alive(slow))
        bus.MAX_SUBS = len(bus._subs)
        self.assertIsNone(bus.subscribe("SIMULATED", 0))

    def test_upload_validation(self):
        import server
        from server import UploadError, store_signed_video
        old_dir = server.STATIC_DIR
        with tempfile.TemporaryDirectory() as tmp:
            server.STATIC_DIR = tmp
            try:
                webm = b"\x1a\x45\xdf\xa3" + b"0" * 64
                mp4 = b"\x00\x00\x00\x18ftypmp42" + b"0" * 64

                def url(kind, blob, params=""):
                    return "data:video/%s%s;base64,%s" % (kind, params, base64.b64encode(blob).decode())

                self.assertTrue(store_signed_video(url("webm", webm, ";codecs=vp9,opus")).endswith(".webm"))
                self.assertTrue(store_signed_video(url("mp4", mp4)).endswith(".mp4"))
                for bad, status in (
                    ("data:text/html;base64,PHNjcmlwdD4=", 400),      # not a video
                    (url("webm", mp4), 400),                          # content does not match declared type
                    ("data:video/webm;base64,@@@", 400),              # not base64
                    (url("webm", b"\x1a\x45\xdf\xa3" + b"0" * (server.MAX_UPLOAD_BYTES + 1)), 413),
                ):
                    with self.assertRaises(UploadError) as ctx:
                        store_signed_video(bad)
                    self.assertEqual(ctx.exception.status, status)
            finally:
                server.STATIC_DIR = old_dir


class SecurityIntegrationTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        from server import Iteration1Handler, Iteration1Server
        cls.tmpdir = tempfile.TemporaryDirectory()
        cls.srv = Iteration1Server(("127.0.0.1", 0), Iteration1Handler, db_path=os.path.join(cls.tmpdir.name, "sec.db"))
        cls.port = cls.srv.server_address[1]
        threading.Thread(target=cls.srv.serve_forever, daemon=True).start()

    @classmethod
    def tearDownClass(cls):
        cls.srv.shutdown()
        cls.srv.server_close()
        cls.tmpdir.cleanup()

    def call(self, path, method="GET", body=None, token=None, headers=None):
        hdrs = {"X-Echo-Mode": "SIMULATED"}
        hdrs.update(headers or {})
        if token:
            hdrs["Authorization"] = "Bearer " + token
        data = None
        if body is not None:
            data = json.dumps(body).encode("utf-8")
            hdrs["Content-Type"] = "application/json"
        req = urllib.request.Request("http://127.0.0.1:%d%s" % (self.port, path), data=data, headers=hdrs, method=method)
        try:
            with urllib.request.urlopen(req, timeout=10) as resp:
                return resp.status, json.loads(resp.read().decode("utf-8") or "{}")
        except urllib.error.HTTPError as err:
            return err.code, json.loads(err.read().decode("utf-8") or "{}")

    def mint(self, role):
        st, d = self.call("/v1/auth/demo-token", "POST", {"actor_id": "t-" + role.lower(), "role": role, "mode": "SIMULATED"})
        self.assertEqual(st, 200)
        return d["token"]

    def device(self):
        st, d = self.call("/v1/devices/register", "POST", {"platform": "test"})
        self.assertEqual(st, 200)
        return d["token"], d["device_id"]

    # ---- P1 / P2: tokens ----
    def test_demo_token_is_opt_in_and_rejects_unknown_roles(self):
        os.environ["ECHO_ALLOW_DEMO_TOKENS"] = "0"
        try:
            st, _ = self.call("/v1/auth/demo-token", "POST", {"role": "CMS_ADMIN", "mode": "SIMULATED"})
            self.assertEqual(st, 404)
        finally:
            os.environ["ECHO_ALLOW_DEMO_TOKENS"] = "1"
        st, _ = self.call("/v1/auth/demo-token", "POST", {"role": "GOD_MODE", "mode": "SIMULATED"})
        self.assertEqual(st, 400)

    def test_forged_and_malformed_tokens_are_rejected(self):
        tok, _ = self.device()
        head, body, sig = tok.split(".")
        forged = ".".join([head, body, ("0" if sig[0] != "0" else "1") + sig[1:]])
        for bad in (forged, "garbage", head + ".!!!." + sig):
            st, _ = self.call("/v1/sos", token=bad)
            self.assertEqual(st, 401, bad[:20])

    # ---- P3: routes that used to be open ----
    def test_life_safety_routes_require_the_right_role(self):
        for path, method in (("/v1/sos", "GET"), ("/v1/curator/queue", "GET"), ("/v1/audit/verify", "GET"),
                             ("/v1/cms/media", "GET"), ("/v1/cms/panel-review", "GET"),
                             ("/v1/curator/ingest", "POST"), ("/v1/utilities/outages", "POST"), ("/v1/sos", "POST")):
            st, _ = self.call(path, method, {} if method == "POST" else None)
            self.assertEqual(st, 401, "%s %s should require a token" % (method, path))
        dev, _ = self.device()
        st, _ = self.call("/v1/sos", token=dev)                     # a citizen device may not read SOS packets
        self.assertEqual(st, 403)
        st, _ = self.call("/v1/curator/ingest", "POST", {"raw_text": "x"}, token=dev)
        self.assertEqual(st, 403)
        st, d = self.call("/v1/sos", token=self.mint("SUPERVISOR"))
        self.assertEqual(st, 200)
        self.assertIn("items", d)

    # ---- P4 / P5: identity ----
    def test_each_device_gets_its_own_identity_and_cannot_choose_it(self):
        _, a = self.device()
        _, b = self.device()
        self.assertNotEqual(a, b)
        st, d = self.call("/v1/devices/register", "POST", {"device_id": "victim-device", "platform": "test"})
        self.assertEqual(st, 200)
        self.assertNotEqual(d["device_id"], "victim-device")
        # presenting the previous token keeps the same identity
        st, again = self.call("/v1/devices/register", "POST", {"platform": "test"}, token=d["token"])
        self.assertEqual(again["device_id"], d["device_id"])

    def test_sos_is_attributed_to_the_calling_device(self):
        tok_a, id_a = self.device()
        tok_b, id_b = self.device()
        for tok, note in ((tok_a, "Arima"), (tok_b, "Couva")):
            st, _ = self.call("/v1/sos", "POST", {"landmark_text": note}, token=tok)
            self.assertEqual(st, 202)
        st, d = self.call("/v1/sos", token=self.mint("SUPERVISOR"))
        owners = {i["citizen_id"] for i in d["items"]}
        self.assertTrue({id_a, id_b} <= owners)

    def test_sos_idempotency_key_cannot_be_reused_for_a_different_request(self):
        tok, _ = self.device()
        hdr = {"Idempotency-Key": "idem-1"}
        st1, first = self.call("/v1/sos", "POST", {"landmark_text": "Arima"}, token=tok, headers=hdr)
        st2, replay = self.call("/v1/sos", "POST", {"landmark_text": "Arima"}, token=tok, headers=hdr)
        st3, _ = self.call("/v1/sos", "POST", {"landmark_text": "Somewhere else"}, token=tok, headers=hdr)
        self.assertEqual((st1, st2, st3), (202, 202, 422))
        self.assertEqual(first["sos_id"], replay["sos_id"])

    def test_personal_collections_are_private(self):
        self.assertEqual(self.call("/v1/wrapper/learning")[0], 401)
        tok, _ = self.device()
        st, d = self.call("/v1/wrapper/learning", token=tok)
        self.assertEqual((st, d["count"]), (200, 0))

    # ---- P7: live push ----
    def test_stream_needs_auth_and_works_with_a_ticket(self):
        self.assertEqual(self.call("/v1/events/stream")[0], 401)
        tok, _ = self.device()
        st, d = self.call("/v1/events/ticket", "POST", {}, token=tok)
        self.assertEqual(st, 200)
        # a ticket must not work as a normal bearer token
        self.assertEqual(self.call("/v1/sos", "POST", {"landmark_text": "x"}, token=d["ticket"])[0], 403)
        conn = http.client.HTTPConnection("127.0.0.1", self.port, timeout=5)
        try:
            conn.request("GET", "/v1/events/stream?ticket=" + urllib.parse.quote(d["ticket"]))
            resp = conn.getresponse()
            self.assertEqual(resp.status, 200)
            self.assertEqual(resp.readline(), b"retry: 3000\n")
        finally:
            conn.close()

    # ---- P10: comments ----
    def test_comment_input_is_validated(self):
        self.assertEqual(self.call("/v1/wrapper/stories/s1/comments", "POST", {"body_text": "hi"})[0], 401)
        tok, _ = self.device()
        st, _ = self.call("/v1/wrapper/stories/s1/comments", "POST", {"body_text": "hi", "timestamp_sec": "abc"}, token=tok)
        self.assertEqual(st, 400)
        st, _ = self.call("/v1/wrapper/stories/s1/comments", "POST",
                          {"comment_type": "signed_video", "signed_video_data_url": "data:text/html;base64,PHNjcmlwdD4="}, token=tok)
        self.assertEqual(st, 400)

    # ---- P9: headers ----
    def test_security_headers_are_sent_on_json_and_html(self):
        for path in ("/v1/wrapper/home", "/aneesa"):
            with urllib.request.urlopen("http://127.0.0.1:%d%s" % (self.port, path), timeout=10) as r:
                self.assertIn("default-src 'self'", r.headers.get("Content-Security-Policy", ""), path)
                self.assertEqual(r.headers.get("X-Content-Type-Options"), "nosniff", path)


if __name__ == "__main__":
    unittest.main()
