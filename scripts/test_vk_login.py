import io
from pathlib import Path
import tempfile
import unittest
from unittest.mock import MagicMock, patch
from urllib.parse import parse_qs, urlsplit

import vk_login


class LoginTest(unittest.TestCase):
    def test_pkce_challenge(self):
        url = vk_login.authorization_url("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk", "test-state")
        self.assertEqual(parse_qs(urlsplit(url).query), {
            "response_type": ["code"], "client_id": ["54930647"],
            "redirect_uri": ["https://localhost/callback"],
            "code_challenge": ["E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"],
            "code_challenge_method": ["s256"], "state": ["test-state"],
        })
        self.assertEqual(urlsplit(url)._replace(query="").geturl(), "https://id.vk.ru/authorize")

    def test_callback(self):
        result = vk_login.parse_callback("https://localhost/callback?code=abc&device_id=xyz&state=s", "s")
        self.assertEqual(result, ("abc", "xyz"))

    def test_invalid_callback(self):
        for name, url in [
            ("wrong_host", "https://example.com/callback?code=abc&device_id=xyz&state=s"),
            ("wrong_state", "https://localhost/callback?code=abc&device_id=xyz&state=other"),
            ("duplicate_code", "https://localhost/callback?code=a&code=b&device_id=xyz&state=s"),
            ("missing_device", "https://localhost/callback?code=abc&state=s"),
            ("denied", "https://localhost/callback?error=access_denied&state=s"),
        ]:
            with self.subTest(name=name):
                with self.assertRaises(ValueError):
                    vk_login.parse_callback(url, "s")

    def test_exchange(self):
        opener = MagicMock()
        opener.open.return_value.__enter__.return_value = io.StringIO('{"access_token":"test-token","state":"s"}')
        with patch.object(vk_login, "build_opener", return_value=opener) as factory:
            result = vk_login.exchange("abc", "xyz", "verifier", "s")
        self.assertEqual(result, "test-token")
        factory.assert_called_once()
        self.assertIsInstance(factory.call_args[0][0], vk_login.NoRedirect)
        opener.open.assert_called_once()
        request = opener.open.call_args[0][0]
        self.assertEqual(opener.open.call_args[1], {"timeout": 30})
        self.assertEqual(request.full_url, "https://id.vk.ru/oauth2/auth")
        self.assertEqual(request.get_method(), "POST")
        self.assertEqual(parse_qs(request.data.decode()), {
            "grant_type": ["authorization_code"], "client_id": ["54930647"],
            "redirect_uri": ["https://localhost/callback"], "code": ["abc"],
            "device_id": ["xyz"], "code_verifier": ["verifier"], "state": ["s"],
        })

    def test_save_preserves_settings(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "config.properties"
            path.write_text("# настройки\ncity.id=99\nvk.api.token=old\n", encoding="utf-8")
            vk_login.save_token(path, "test-token")
            self.assertEqual(path.read_text(encoding="utf-8"), "# настройки\ncity.id=99\nvk.api.token=test-token\n")
            self.assertEqual(path.stat().st_mode & 0o777, 0o600)
            self.assertEqual(list(Path(directory).iterdir()), [path])


if __name__ == "__main__":
    unittest.main()
