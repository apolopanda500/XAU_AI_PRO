# -*- coding: utf-8 -*-
"""Rotas de EA e historico no modo nuvem sem terminal MT5: nunca HTTP 500.

O QUE ACONTECEU (medido 21/12/2026 no emulador Android contra a VM Oracle)
=========================================================================
Com XAU_CLOUD_STANDALONE=1 e sem terminal MT5:

    GET /api/ea/status         -> HTTP 500 {"ok":false,"error":"internal_error"}
    GET /api/history?days=7    -> HTTP 500 {"ok":false,"error":"internal_error"}
    GET /api/execution/history -> HTTP 500 {"ok":false,"error":"internal_error"}

Causa no log do container: as tres rotas chamavam `gw._ea_status` / `gw._history`,
que fazem `import MetaTrader5` e levantam `ModuleNotFoundError` no Linux.

A REGRA
=======
No modo nuvem as rotas respondem JSON com a mesma forma do contrato (lista
vazia / EA ausente), `standalone=True` e `source="cloud_standalone"`. Fora do
modo nuvem continuam chamando o gateway MT5 — prova negativa inclusa.
"""
from __future__ import annotations

import json

import pytest
from fastapi.testclient import TestClient

from backend import fastapi_gateway as fgw

TOKEN = "token-estatico-do-teste"


@pytest.fixture(autouse=True)
def _ambiente(monkeypatch):
    """Token ativo e rate limit desligado, como nos testes de auth."""
    monkeypatch.setattr(fgw, "API_TOKEN", TOKEN)
    monkeypatch.setattr(fgw.gw, "API_TOKEN", TOKEN)
    monkeypatch.setattr(fgw.gw, "RATE_LIMIT_MAX", 0)
    monkeypatch.setattr(fgw.gw, "RATE_LIMIT_CMD_MAX", 0)
    monkeypatch.setattr(fgw.gw, "THIRD_PARTY_READ_ONLY", False)


@pytest.fixture()
def client():
    return TestClient(fgw.app)


AUTH = {"Authorization": f"Bearer {TOKEN}"}


def test_standalone_ea_status_responde_200_e_nao_toca_no_mt5(client, monkeypatch):
    monkeypatch.setenv("XAU_CLOUD_STANDALONE", "1")
    monkeypatch.setattr(fgw, "_mt5_conectado", lambda: False)

    def _proibido():
        raise AssertionError("modo nuvem chamou gw._ea_status (caminho do terminal MT5)")

    monkeypatch.setattr(fgw.gw, "_ea_status", _proibido)

    r = client.get("/api/ea/status", headers=AUTH)

    assert r.status_code == 200, r.text
    corpo = r.json()
    assert corpo["ok"] is True
    assert corpo["live"] is False
    assert corpo["terminal_connected"] is False
    assert corpo["autotrading"] is False
    assert corpo["standalone"] is True
    assert corpo["source"] == "cloud_standalone"


@pytest.mark.parametrize(
    "rota,esperado_dias",
    [("/api/history?days=7", 7), ("/api/execution/history", 30)],
)
def test_standalone_historico_responde_lista_vazia_e_nao_toca_no_mt5(
    client, monkeypatch, rota, esperado_dias
):
    monkeypatch.setenv("XAU_CLOUD_STANDALONE", "1")
    monkeypatch.setattr(fgw, "_mt5_conectado", lambda: False)

    def _proibido(days, symbol):
        raise AssertionError("modo nuvem chamou gw._history (caminho do terminal MT5)")

    monkeypatch.setattr(fgw.gw, "_history", _proibido)

    r = client.get(rota, headers=AUTH)

    assert r.status_code == 200, r.text
    corpo = r.json()
    assert corpo["deals"] == []
    assert corpo["count"] == 0
    assert corpo["days"] == esperado_dias
    assert corpo["standalone"] is True
    assert corpo["source"] == "cloud_standalone"


def test_standalone_universal_history_mt5_declara_terminal_ausente_e_nao_vira_erro(
    client, monkeypatch
):
    """A aba Historico mostrava o texto cru `No module named 'MetaTrader5'`."""
    monkeypatch.setenv("XAU_CLOUD_STANDALONE", "1")
    monkeypatch.setattr(fgw, "_mt5_conectado", lambda: False)

    def _proibido(*args, **kwargs):
        raise AssertionError("modo nuvem chamou gw._universal_history")

    monkeypatch.setattr(fgw.gw, "_universal_history", _proibido)

    r = client.get(
        "/api/universal/history?broker=mt5&market=other&days=30", headers=AUTH
    )

    assert r.status_code == 200, r.text
    corpo = r.json()
    assert corpo["ok"] is True
    assert corpo["deals"] == []
    assert corpo["count"] == 0
    assert corpo["connected"] is False
    assert corpo["source"] == "cloud_standalone"
    assert "MetaTrader5" not in json.dumps(corpo)


def test_fora_da_nuvem_ea_status_continua_usando_o_gateway_mt5(client, monkeypatch):
    """PROVA NEGATIVA: sem standalone, o ramo MT5 e o unico chamado."""
    monkeypatch.delenv("XAU_CLOUD_STANDALONE", raising=False)
    chamadas: list[str] = []

    def _ea_status():
        chamadas.append("ea")
        return {"ok": True, "live": True, "source": "mt5_gateway"}

    monkeypatch.setattr(fgw.gw, "_ea_status", _ea_status)

    r = client.get("/api/ea/status", headers=AUTH)

    assert r.status_code == 200, r.text
    assert chamadas == ["ea"]
    assert r.json()["source"] == "mt5_gateway"


def test_fora_da_nuvem_historico_continua_usando_o_gateway_mt5(client, monkeypatch):
    """PROVA NEGATIVA: sem standalone, o historico vem do MT5."""
    monkeypatch.delenv("XAU_CLOUD_STANDALONE", raising=False)
    chamadas: list[tuple[int, str]] = []

    def _history(days, symbol):
        chamadas.append((days, symbol))
        return {"deals": [{"ticket": 1}], "count": 1, "days": days, "source": "mt5_gateway"}

    monkeypatch.setattr(fgw.gw, "_history", _history)

    r = client.get("/api/history?days=7", headers=AUTH)

    assert r.status_code == 200, r.text
    assert chamadas == [(7, "")]
    assert r.json()["count"] == 1
