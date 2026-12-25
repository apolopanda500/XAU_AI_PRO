# -*- coding: utf-8 -*-
"""/api/assets/{symbol}/quote no modo nuvem: cotacao publica, nunca HTTP 500.

O QUE ACONTECEU (medido 20/12/2026 na VM Oracle, container cloud_free-gateway-1)
==============================================================================
Com XAU_CLOUD_STANDALONE=1 e sem terminal MT5:

    GET /api/assets/XAUUSD/quote -> HTTP 500 {"ok":false,"error":"internal_error"}

Causa no log do container, nao presumida: a rota chamava `gw._quote`, que faz
`import MetaTrader5` e levanta `ModuleNotFoundError` no Linux. As rotas
vizinhas (/api/mt5/quote, /api/mt5/quotes, /api/mt5/candles) ja tinham o ramo
standalone; esta nao tinha.

A REGRA
=======
No modo nuvem a rota responde pelo publico, DECLARANDO a procedencia e
`execucao=False`. Fora do modo nuvem continua sendo a cotacao da corretora.

As duas provas negativas importam: no modo nuvem `gw._quote` NAO pode ser
chamado (o duble reprova se for), e fora dele `_public_quote` NAO pode ser
chamado. Sem elas o teste passaria mesmo com o ramo trocado.
"""
from __future__ import annotations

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


def _publico_respondendo(monkeypatch, fonte: str = "publica-teste") -> list[str]:
    """Fonte publica que responde; devolve a lista de simbolos pedidos."""
    pedidos: list[str] = []

    def _responde(symbol):
        pedidos.append(symbol)
        return {"price": 3910.5, "fonte": fonte}

    monkeypatch.setattr("backend.mercado_publico.cotacao", _responde)
    return pedidos


def test_standalone_responde_pelo_publico_e_nao_toca_no_mt5(client, monkeypatch):
    """O defeito medido: sem MT5, a rota devolvia 500."""
    monkeypatch.setenv("XAU_CLOUD_STANDALONE", "1")
    monkeypatch.setattr(fgw, "_mt5_conectado", lambda: False)

    def _mt5_proibido(symbol):
        raise AssertionError("modo nuvem chamou gw._quote (caminho do terminal MT5)")

    monkeypatch.setattr(fgw.gw, "_quote", _mt5_proibido)
    pedidos = _publico_respondendo(monkeypatch)

    r = client.get("/api/assets/XAUUSD/quote", headers={"Authorization": f"Bearer {TOKEN}"})

    assert r.status_code == 200, r.text
    corpo = r.json()
    assert corpo["symbol"] == "XAUUSD"
    assert corpo["source"] == "mercado_publico"
    assert corpo["fallback_publico"] is True
    assert corpo["execucao"] is False
    assert corpo["price"] == 3910.5
    assert corpo["fonte"] == "publica-teste"
    assert pedidos == ["XAUUSD"]


def test_standalone_publico_fora_do_ar_declara_motivo_e_nao_vira_500(client, monkeypatch):
    """Fonte fora do ar: resposta JSON com motivo, nunca excecao."""
    monkeypatch.setenv("XAU_CLOUD_STANDALONE", "1")
    monkeypatch.setattr(fgw, "_mt5_conectado", lambda: False)

    def _fora(symbol):
        raise RuntimeError("sem rede")

    monkeypatch.setattr("backend.mercado_publico.cotacao", _fora)

    r = client.get("/api/assets/XAUUSD/quote", headers={"Authorization": f"Bearer {TOKEN}"})

    assert r.status_code == 200, r.text
    corpo = r.json()
    assert corpo["status"] == "unavailable"
    assert corpo["price"] is None
    assert corpo["error"], "falha sem motivo e tela morta sem nome"
    assert "sem rede" not in corpo["error"], "texto interno da excecao vazou"


def test_fora_da_nuvem_continua_usando_a_corretora(client, monkeypatch):
    """PROVA NEGATIVA: sem standalone, o publico nao pode assumir o lugar."""
    monkeypatch.delenv("XAU_CLOUD_STANDALONE", raising=False)
    chamadas: list[str] = []

    def _quote(symbol):
        chamadas.append(symbol)
        return {"symbol": symbol, "bid": 1.0, "ask": 1.1, "source": "corretora"}

    monkeypatch.setattr(fgw.gw, "_quote", _quote)

    def _publico_proibido(symbol):
        raise AssertionError("modo local chamou _public_quote")

    monkeypatch.setattr("backend.mercado_publico.cotacao", _publico_proibido)

    r = client.get("/api/assets/XAUUSD/quote", headers={"Authorization": f"Bearer {TOKEN}"})

    assert r.status_code == 200, r.text
    assert chamadas == ["XAUUSD"]
    assert r.json()["source"] == "corretora"
