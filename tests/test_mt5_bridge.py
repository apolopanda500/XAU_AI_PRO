# -*- coding: utf-8 -*-
"""Ponte MT5 da VM: contratos que nao podem regredir.

Contexto (22/12/2026): o APK fala com o Worker -> VM, mas a VM nao tem MT5, e
o cabecalho mostrava "EA: sem terminal" com o app conectado. A ponte resolve
isso encaminhando somente LEITURAS ao gateway do PC. Estes testes travam:

  - comando (POST) nunca atravessa a ponte;
  - rotas de sessao/publicas nunca saem da VM;
  - PC offline nao vira erro para o app (None = handler local) nem insiste a
    cada polling (cooldown).
"""

from __future__ import annotations

import sys
import time
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

from backend import mt5_bridge  # noqa: E402


@pytest.fixture()
def ponte(tmp_path, monkeypatch):
    up = tmp_path / "pc_upstream.txt"
    tk = tmp_path / "pc_token.txt"
    monkeypatch.setattr(mt5_bridge, "UPSTREAM_FILE", up)
    monkeypatch.setattr(mt5_bridge, "TOKEN_FILE", tk)
    monkeypatch.setattr(mt5_bridge, "_config_cache", {"at": 0.0, "url": "", "token": ""})
    monkeypatch.setattr(mt5_bridge, "_fail_until", 0.0)
    return up, tk


def test_sem_configuracao_nao_encaminha(ponte):
    assert not mt5_bridge.habilitado()
    assert not mt5_bridge.deve_encaminhar("/api/ea/status", "GET")


def test_leitura_de_terminal_vai_para_o_pc(ponte):
    up, tk = ponte
    up.write_text("https://pc-teste.trycloudflare.com", encoding="utf-8")
    tk.write_text("token-do-pc", encoding="utf-8")
    assert mt5_bridge.habilitado()
    assert mt5_bridge.deve_encaminhar("/api/ea/status", "GET")
    assert mt5_bridge.deve_encaminhar("/api/account", "GET")
    # Dados de mercado/terminal da corretora tambem vem do PC (22/12/2026):
    # sem isso o grafico caia em "yahoo - dados publicos" mesmo com MT5 online.
    assert mt5_bridge.deve_encaminhar("/api/universal/candles?broker=mt5&market=forex", "GET")
    assert mt5_bridge.deve_encaminhar("/api/universal/account?broker=mt5&market=forex", "GET")


def test_comando_nunca_atravessa(ponte):
    up, tk = ponte
    up.write_text("https://pc-teste.trycloudflare.com", encoding="utf-8")
    tk.write_text("token-do-pc", encoding="utf-8")
    assert not mt5_bridge.deve_encaminhar("/api/trade/order", "POST")
    assert not mt5_bridge.deve_encaminhar("/api/ea/close", "POST")
    # start/stop do motor continua na VM: so a configuracao (sem ordem) passa.
    assert not mt5_bridge.deve_encaminhar("/api/auto/start", "POST")
    assert not mt5_bridge.deve_encaminhar("/api/auto/stop", "POST")
    assert mt5_bridge.deve_encaminhar("/api/auto/config", "POST")
    # Teste de conexao e leitura contra o terminal: so o PC tem MT5.
    assert mt5_bridge.deve_encaminhar("/api/connections/mt5%3Aforex%3ADemo/test", "POST")
    # O resto de /api/connections continua na VM (nao ha escrita passando).
    assert not mt5_bridge.deve_encaminhar("/api/connections", "POST")
    assert not mt5_bridge.deve_encaminhar("/api/connections/mt5%3Aforex%3ADemo", "PUT")
    assert not mt5_bridge.deve_encaminhar("/api/connections/mt5%3Aforex%3ADemo", "DELETE")


def test_rotas_locais_nunca_atravessam(ponte):
    up, tk = ponte
    up.write_text("https://pc-teste.trycloudflare.com", encoding="utf-8")
    tk.write_text("token-do-pc", encoding="utf-8")
    for caminho in (
        "/api/auth/me",
        "/api/health",
        "/api/economic/calendar",
        "/api/subscriptions/plans",
        "/api/publico/ohlc",
    ):
        assert not mt5_bridge.deve_encaminhar(caminho, "GET"), caminho


def test_url_sem_https_e_ignorada(ponte):
    up, tk = ponte
    up.write_text("http://192.168.0.10:9027", encoding="utf-8")
    tk.write_text("token-do-pc", encoding="utf-8")
    assert not mt5_bridge.habilitado()


def test_pc_offline_devolve_none_e_entra_em_cooldown(ponte, monkeypatch):
    up, tk = ponte
    up.write_text("https://pc-offline.trycloudflare.com", encoding="utf-8")
    tk.write_text("token-do-pc", encoding="utf-8")

    def explode(*_a, **_k):
        raise OSError("sem rede")

    monkeypatch.setattr(mt5_bridge, "_requisitar", explode)

    class FakeURL:
        path = "/api/ea/status"
        query = ""

    class FakeReq:
        url = FakeURL()
        method = "GET"
        headers: dict[str, str] = {}

    import asyncio

    assert asyncio.run(mt5_bridge.encaminhar(FakeReq())) is None  # type: ignore[arg-type]
    assert mt5_bridge._fail_until > time.time()


def _fake_request(path: str = "/api/ea/status"):
    class FakeURL:
        pass

    class FakeReq:
        pass

    req = FakeReq()
    req.url = FakeURL()
    req.url.path = path  # type: ignore[attr-defined]
    req.url.query = ""  # type: ignore[attr-defined]
    req.method = "GET"
    req.headers = {}
    return req


def test_http_error_do_pc_e_resposta_http_nao_falha_de_rede(ponte, monkeypatch):
    import io
    import urllib.error
    import urllib.request

    def fake_urlopen(*_a, **_k):
        raise urllib.error.HTTPError(
            "https://pc/api/universal/account", 503, "Service Unavailable",
            {"Content-Type": "application/json"}, io.BytesIO(b'{"ok":false}'),
        )

    monkeypatch.setattr(urllib.request, "urlopen", fake_urlopen)
    status, corpo, ctype = mt5_bridge._requisitar("https://pc/x", "tok", {}, 5.0)
    assert status == 503
    assert corpo == b'{"ok":false}'
    assert ctype == "application/json"


def test_5xx_do_pc_e_repassado_sem_cooldown(ponte, monkeypatch):
    up, tk = ponte
    up.write_text("https://pc-teste.trycloudflare.com", encoding="utf-8")
    tk.write_text("token-do-pc", encoding="utf-8")
    monkeypatch.setattr(mt5_bridge, "_requisitar", lambda *_a, **_k: (503, b'{"ok":false}', "application/json"))
    import asyncio

    resposta = asyncio.run(mt5_bridge.encaminhar(_fake_request()))  # type: ignore[arg-type]
    assert resposta is not None
    assert resposta.status_code == 503
    assert resposta.headers.get("x-xau-bridge") == "pc"
    assert mt5_bridge._fail_until == 0.0


def test_timeout_de_uma_rota_nao_derruba_a_ponte(ponte, monkeypatch):
    up, tk = ponte
    up.write_text("https://pc-teste.trycloudflare.com", encoding="utf-8")
    tk.write_text("token-do-pc", encoding="utf-8")

    def estoura(*_a, **_k):
        raise TimeoutError("lento")

    monkeypatch.setattr(mt5_bridge, "_requisitar", estoura)
    import asyncio

    assert asyncio.run(mt5_bridge.encaminhar(_fake_request())) is None  # type: ignore[arg-type]
    assert mt5_bridge._fail_until == 0.0


def test_path_com_espaco_e_reencodado_na_url_do_pc(ponte, monkeypatch):
    """Caminho decodificado (espaco, @, :) nao pode virar URL invalida."""
    up, tk = ponte
    up.write_text("https://pc-teste.trycloudflare.com", encoding="utf-8")
    tk.write_text("token-do-pc", encoding="utf-8")
    visto: dict[str, str] = {}

    def captura(url, *_a, **_k):
        visto["url"] = url
        return (200, b"{}", "application/json")

    monkeypatch.setattr(mt5_bridge, "_requisitar", captura)

    class FakeURL:
        path = "/api/connections/mt5:forex:Demo Account @ XMGlobal-MT5 6/test"
        query = ""

    class FakeReq:
        url = FakeURL()
        method = "POST"
        headers = {}

        async def body(self):
            return b"{}"

    import asyncio

    resposta = asyncio.run(mt5_bridge.encaminhar(FakeReq()))  # type: ignore[arg-type]
    assert resposta is not None
    vista_url = visto["url"]
    assert vista_url
    assert " " not in vista_url
    assert "mt5%3Aforex%3ADemo%20Account%20%40%20XMGlobal-MT5%206/test" in vista_url


def test_estado_devolve_diagnostico(ponte):
    up, tk = ponte
    up.write_text("https://pc-teste.trycloudflare.com", encoding="utf-8")
    tk.write_text("token-do-pc", encoding="utf-8")
    estado = mt5_bridge.estado()
    assert estado["enabled"] is True
    assert estado["upstream_host"] == "pc-teste.trycloudflare.com"
