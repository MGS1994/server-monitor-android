import base64
import io
import os
import subprocess
import sys
import tarfile
import tempfile
import unittest
from unittest import mock

AGENT_DIR = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
if AGENT_DIR not in sys.path:
    sys.path.insert(0, AGENT_DIR)

import server_agent  # noqa: E402


class _FakeHandler:
    """Minimal stand-in to test AgentHandler._authorized without opening a socket."""

    def __init__(self, auth_header="", client_ip="192.168.1.50"):
        self.headers = {"Authorization": auth_header} if auth_header is not None else {}
        self.client_address = (client_ip, 54321)

    _authorized = server_agent.AgentHandler._authorized


class SecurityRegressionTests(unittest.TestCase):
    def test_empty_token_never_authorizes_remote(self):
        with mock.patch.object(server_agent, "API_TOKEN", ""), \
             mock.patch.object(server_agent, "ALLOW_INSECURE_NO_AUTH", False):
            self.assertFalse(_FakeHandler("")._authorized())
            self.assertFalse(_FakeHandler("Bearer ")._authorized())
            self.assertFalse(_FakeHandler("", client_ip="127.0.0.1")._authorized())

    def test_bearer_token_validation(self):
        with mock.patch.object(server_agent, "API_TOKEN", "super-secret-token"):
            self.assertFalse(_FakeHandler("")._authorized())
            self.assertFalse(_FakeHandler("Bearer wrong")._authorized())
            self.assertFalse(_FakeHandler("super-secret-token")._authorized())
            self.assertTrue(_FakeHandler("Bearer super-secret-token")._authorized())

    def test_startup_refuses_empty_token(self):
        env = os.environ.copy()
        env["API_TOKEN"] = ""
        env.pop("ALLOW_INSECURE_NO_AUTH", None)
        proc = subprocess.run(
            [sys.executable, os.path.join(AGENT_DIR, "server_agent.py")],
            env=env,
            capture_output=True,
            text=True,
            timeout=5,
        )
        self.assertNotEqual(proc.returncode, 0)
        self.assertIn("API_TOKEN", proc.stderr + proc.stdout)

    def test_default_host_is_localhost(self):
        env = os.environ.copy()
        env.pop("HOST", None)
        env["API_TOKEN"] = "test-token"
        out = subprocess.check_output(
            [sys.executable, "-c", "import server_agent; print(server_agent.HOST)"],
            cwd=AGENT_DIR,
            env=env,
            text=True,
            timeout=5,
        )
        self.assertEqual(out.strip(), "127.0.0.1")

    def test_mismatched_tls_env_exits(self):
        with mock.patch.object(server_agent, "API_TOKEN", "tok"), \
             mock.patch.object(server_agent, "TLS_CERT", "/tmp/only_cert.pem"), \
             mock.patch.object(server_agent, "TLS_KEY", ""):
            with self.assertRaises(SystemExit):
                server_agent._validate_startup_config()

    def test_safe_backup_path_rejects_traversal(self):
        with self.assertRaises(ValueError):
            server_agent._safe_backup_path("../etc/passwd")
        with self.assertRaises(ValueError):
            server_agent._safe_backup_path("foo/bar")
        path = server_agent._safe_backup_path("mariadb_server")
        self.assertTrue(path.endswith("mariadb_server-latest.tar.gz"))

    def test_tar_validation_rejects_traversal_and_symlink_escape(self):
        with tempfile.TemporaryDirectory() as tmpdir:
            bad_tar = os.path.join(tmpdir, "traversal.tar.gz")
            with tarfile.open(bad_tar, "w:gz") as tf:
                info = tarfile.TarInfo("../evil.txt")
                data = b"pwn"
                info.size = len(data)
                tf.addfile(info, io.BytesIO(data))
            with self.assertRaises(ValueError):
                server_agent._validate_tar_archive(bad_tar, os.path.join(tmpdir, "dest"))

            sym_tar = os.path.join(tmpdir, "symlink.tar.gz")
            with tarfile.open(sym_tar, "w:gz") as tf:
                info = tarfile.TarInfo("link")
                info.type = tarfile.SYMTYPE
                info.linkname = "../../etc/shadow"
                tf.addfile(info)
            with self.assertRaises(ValueError):
                server_agent._validate_tar_archive(sym_tar, os.path.join(tmpdir, "dest"))

    def test_transactional_restore_rolls_back_on_swap_failure(self):
        with tempfile.TemporaryDirectory() as tmpdir:
            backup_dir = os.path.join(tmpdir, "backups")
            os.makedirs(backup_dir, exist_ok=True)
            cfg_dir = os.path.join(tmpdir, "app_cfg")
            os.makedirs(cfg_dir, exist_ok=True)
            original_file = os.path.join(cfg_dir, "config.yml")
            with open(original_file, "w", encoding="utf-8") as f:
                f.write("original: true\n")

            backup_file = os.path.join(backup_dir, "svc-latest.tar.gz")
            with tarfile.open(backup_file, "w:gz") as tf:
                info = tarfile.TarInfo("config.yml")
                data = b"restored: true\n"
                info.size = len(data)
                tf.addfile(info, io.BytesIO(data))

            real_move = server_agent.shutil.move
            call_count = {"n": 0}

            def failing_second_move(src, dst):
                call_count["n"] += 1
                if call_count["n"] == 2:
                    raise OSError("Simulated disk failure during atomic swap")
                return real_move(src, dst)

            with mock.patch.object(server_agent, "_BACKUP_DIR", backup_dir), \
                 mock.patch.object(server_agent, "_find_config_mount", return_value=cfg_dir), \
                 mock.patch.object(server_agent, "run_cmd", side_effect=[
                     (0, "", ""),  # tar -xzf into staging
                     (0, "", ""),  # docker stop
                     (0, "", ""),  # docker start in finally/except
                 ]), \
                 mock.patch.object(server_agent.shutil, "move", side_effect=failing_second_move):
                with self.assertRaises(OSError):
                    server_agent._restore_service_backup("svc")

            self.assertTrue(os.path.isfile(original_file))
            with open(original_file, "r", encoding="utf-8") as f:
                self.assertEqual(f.read(), "original: true\n")

    def test_signed_agent_update_verification(self):
        with tempfile.TemporaryDirectory() as tmpdir:
            priv_pem = os.path.join(tmpdir, "priv.pem")
            pub_pem = os.path.join(tmpdir, "pub.pem")
            payload_path = os.path.join(tmpdir, "agent.py")
            sig_path = os.path.join(tmpdir, "agent.sig")

            subprocess.run(["openssl", "ecparam", "-name", "prime256v1", "-genkey", "-noout", "-out", priv_pem], check=True)
            subprocess.run(["openssl", "ec", "-in", priv_pem, "-pubout", "-out", pub_pem], check=True, stderr=subprocess.DEVNULL)
            payload = b"print('valid agent')\n" * 100
            with open(payload_path, "wb") as f:
                f.write(payload)
            subprocess.run(["openssl", "dgst", "-sha256", "-sign", priv_pem, "-out", sig_path, payload_path], check=True)

            with open(pub_pem, "r", encoding="utf-8") as f:
                pub_text = f.read()
            with open(sig_path, "rb") as f:
                sig_b64 = base64.b64encode(f.read())

            server_agent._verify_agent_update_signature(payload, sig_b64, pubkey_pem=pub_text)
            with self.assertRaises(ValueError):
                server_agent._verify_agent_update_signature(payload + b"# tampered", sig_b64, pubkey_pem=pub_text)

    def test_exec_is_opt_in_by_default(self):
        self.assertFalse(server_agent.ALLOW_EXEC)
        self.assertFalse(server_agent.EXEC_ENABLED)

    def test_auth_rate_limiting_locks_out_and_resets(self):
        ip = "192.168.1.99"
        other_ip = "192.168.1.100"
        server_agent._clear_auth_failures(ip)
        server_agent._clear_auth_failures(other_ip)
        for _ in range(server_agent._AUTH_MAX_FAILURES):
            allowed, _ = server_agent._check_auth_rate_limit(ip)
            self.assertTrue(allowed)
            server_agent._record_auth_failure(ip)
        allowed, retry_after = server_agent._check_auth_rate_limit(ip)
        self.assertFalse(allowed)
        self.assertGreaterEqual(retry_after, 1)
        other_allowed, _ = server_agent._check_auth_rate_limit(other_ip)
        self.assertTrue(other_allowed)
        server_agent._clear_auth_failures(ip)
        self.assertTrue(server_agent._check_auth_rate_limit(ip)[0])

    def test_redact_secrets_masks_tokens_and_passwords(self):
        with mock.patch.object(server_agent, "API_TOKEN", "topsecret123"):
            redacted = server_agent._redact_secrets("Bearer topsecret123 PASSWORD=hunter2 API_TOKEN=topsecret123")
            self.assertNotIn("topsecret123", redacted)
            self.assertNotIn("hunter2", redacted)
            self.assertIn("[REDACTED]", redacted)


if __name__ == "__main__":
    unittest.main()
