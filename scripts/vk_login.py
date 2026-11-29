#!/usr/bin/env python3
"""Получение пользовательского токена через VK ID с PKCE. Без зависимостей."""

import base64
import getpass
import hashlib
import json
import os
from pathlib import Path
import re
import secrets
import sys
import tempfile
from urllib.error import HTTPError, URLError
from urllib.parse import parse_qs, urlencode, urlsplit
from urllib.request import HTTPRedirectHandler, Request, build_opener

APP_ID = "54930647"
REDIRECT = "https://localhost/callback"
ROOT = Path(__file__).resolve().parents[1]


def authorization_url(verifier, state):
    challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode("ascii")).digest()).rstrip(b"=").decode("ascii")
    return "https://id.vk.ru/authorize?" + urlencode({
        "response_type": "code", "client_id": APP_ID, "redirect_uri": REDIRECT,
        "code_challenge": challenge, "code_challenge_method": "s256", "state": state,
    })


def parse_callback(url, state):
    parsed = urlsplit(url.strip())
    if (parsed.scheme, parsed.netloc, parsed.path) != ("https", "localhost", "/callback"):
        raise ValueError("Нужен полный адрес https://localhost/callback?... после входа в VK")
    values = parse_qs(parsed.query, keep_blank_values=True)
    if values.get("state") != [state]:
        raise ValueError("Не совпадает state: адрес относится к другому запуску входа")
    if "error" in values:
        raise ValueError("VK отклонил авторизацию. Конфиг не изменён")
    for name in ("code", "device_id"):
        if len(values.get(name, [])) != 1 or not values[name][0]:
            raise ValueError("В адресе возврата отсутствует " + name)
    return values["code"][0], values["device_id"][0]


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def exchange(code, device_id, verifier, state):
    # Все секреты идут в POST-теле, а не в URL или диагностические сообщения.
    request = Request("https://id.vk.ru/oauth2/auth", data=urlencode({
        "grant_type": "authorization_code", "client_id": APP_ID,
        "redirect_uri": REDIRECT, "code": code, "device_id": device_id,
        "code_verifier": verifier, "state": state,
    }).encode("utf-8"), headers={"Content-Type": "application/x-www-form-urlencoded"})
    try:
        with build_opener(NoRedirect()).open(request, timeout=30) as response:
            result = json.load(response)
    except HTTPError as error:
        raise ValueError("Обмен кода отклонён: HTTP " + str(error.code) + ". Конфиг не изменён") from None
    except (URLError, TimeoutError):
        raise ValueError("Не удалось связаться с VK ID. Конфиг не изменён") from None
    if not isinstance(result, dict):
        raise ValueError("Некорректный ответ VK ID")
    if "error" in result:
        # Не печатаем error_description: в ответе могут оказаться секреты.
        kind = result.get("error")
        allowed = {"invalid_request", "invalid_grant", "invalid_client", "invalid_scope", "access_denied"}
        raise ValueError("VK ID отклонил обмен: " + (kind if isinstance(kind, str) and kind in allowed else "ошибка авторизации"))
    if result.get("state") != state:
        raise ValueError("Не совпадает state в ответе VK ID")
    token = result.get("access_token")
    if not isinstance(token, str) or not re.fullmatch(r"[A-Za-z0-9._~+/=-]+", token):
        raise ValueError("VK ID не вернул корректный access_token")
    return token


def save_token(path, token):
    if path.is_symlink():
        raise ValueError("Конфиг не должен быть символической ссылкой")
    source = path if path.exists() else ROOT / "config.example.properties"
    lines = source.read_text(encoding="utf-8").splitlines()
    # Поддерживаем обычный формат config.properties из проекта.
    lines = [line for line in lines if not re.match(r"^\s*vk\.api\.token\s*[=:]", line)]
    lines.append("vk.api.token=" + token)
    fd, temporary = tempfile.mkstemp(prefix=".vk-config-", dir=path.parent)
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as output:
            output.write("\n".join(lines) + "\n")
            output.flush()
            os.fsync(output.fileno())
        os.replace(temporary, path)
    finally:
        if os.path.exists(temporary):
            os.unlink(temporary)


def main():
    if not sys.stdin.isatty():
        raise ValueError("Запустите скрипт в своём терминале: ввод адреса должен быть скрыт")
    verifier, state = secrets.token_urlsafe(48), secrets.token_urlsafe(32)
    print("Откройте эту ссылку в браузере и войдите в свой VK:")
    print(authorization_url(verifier, state))
    print("\nПосле входа браузер перейдёт на https://localhost/callback?... .")
    print("Страница может не открыться: локальный HTTPS-сервер не запущен.")
    print("Скопируйте адрес из адресной строки и вставьте ниже. Ввод скрыт.")
    print("Не отправляйте этот адрес или токен в чат. Ctrl+C — отмена.")
    callback = getpass.getpass("Адрес возврата: ")
    code, device_id = parse_callback(callback, state)
    token = exchange(code, device_id, verifier, state)
    save_token(ROOT / "config.properties", token)
    print("Токен сохранён в config.properties. Значение не выводится.")
    print("Доступ к методам задания ещё необходимо проверить отдельно.")


if __name__ == "__main__":
    try:
        main()
    except (KeyboardInterrupt, EOFError):
        print("\nВход отменён. Конфиг не изменён.")
        sys.exit(1)
    except (ValueError, OSError):
        # Сообщения OSError могут содержать приватные пути; подробности не выводим.
        error = sys.exc_info()[1]
        print(str(error) if isinstance(error, ValueError) and not isinstance(error, json.JSONDecodeError)
              else "Ошибка чтения ответа или записи конфига. Токен не выводится.")
        sys.exit(1)
