#!/usr/bin/env python3
"""Offline unit tests for tools/circleci_monitor.py (security, redaction, parsing)."""

import os
import tempfile
import unittest
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
import circleci_monitor as cm


class CircleCIMonitorTest(unittest.TestCase):
    def test_token_redaction_strips_secret(self) -> None:
        secret = "CCIPAT_super_secret_token_value_12345"
        raw = f"HTTP 401 with token {secret} in text"
        redacted = cm.redact_secret(raw, secret)
        self.assertNotIn(secret, redacted)
        self.assertIn("[REDACTED]", redacted)

    def test_load_token_enforces_0600_permissions(self) -> None:
        old_env = os.environ.pop("CIRCLE_TOKEN", None)
        try:
            with tempfile.TemporaryDirectory() as td:
                tok = Path(td) / "token"
                tok.write_text("dummy_token_for_test\n", encoding="utf-8")
                os.chmod(tok, 0o644)
                with self.assertRaises(cm.CircleCIError):
                    cm.load_token(tok)
                os.chmod(tok, 0o600)
                self.assertEqual("dummy_token_for_test", cm.load_token(tok))
        finally:
            if old_env is not None:
                os.environ["CIRCLE_TOKEN"] = old_env

    def test_auth_header_only_sent_to_circleci_https(self) -> None:
        self.assertTrue(cm.should_send_auth_header("https://circleci.com/api/v2/me"))
        self.assertTrue(cm.should_send_auth_header("https://output.circleci.com/logs/1"))
        self.assertFalse(cm.should_send_auth_header("http://circleci.com/api/v2/me"))
        self.assertFalse(cm.should_send_auth_header("https://circle-production-action-output.s3.amazonaws.com/foo"))
        self.assertFalse(cm.should_send_auth_header("https://evil-circleci.com/api/v2/me"))

    def test_select_pipeline_matches_sha_prefix(self) -> None:
        pipes = [
            {"number": 2, "vcs": {"revision": "6358c73042aae8a350ed25dd7ec918687c2399a9"}},
            {"number": 1, "vcs": {"revision": "a438b0697cc1eba207757a7591d0e92d6c42e5bf"}},
        ]
        self.assertEqual(2, cm.select_pipeline(pipes, "6358c73")["number"])
        self.assertEqual(1, cm.select_pipeline(pipes, "a438b06")["number"])
        self.assertIsNone(cm.select_pipeline(pipes, "deadbeef"))

    def test_extract_failed_steps_identifies_nonzero_exit_and_failed_status(self) -> None:
        job_v1 = {
            "steps": [
                {"name": "Checkout", "actions": [{"status": "success", "exit_code": 0}]},
                {
                    "name": "Install SDK",
                    "actions": [
                        {
                            "status": "failed",
                            "exit_code": 141,
                            "output_url": "https://circle-output.s3.amazonaws.com/log.json",
                        }
                    ],
                },
            ]
        }
        failed = cm.extract_failed_steps(job_v1)
        self.assertEqual(1, len(failed))
        self.assertEqual("Install SDK", failed[0]["step"])
        self.assertEqual(141, failed[0]["exit_code"])


if __name__ == "__main__":
    unittest.main()
