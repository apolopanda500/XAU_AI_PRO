# -*- coding: utf-8 -*-
"""Escolha de conta da simulacao real: so conexao ATIVA conta."""
from __future__ import annotations

from types import SimpleNamespace

from scripts import simulacao_real as sr


def test_conta_id_ignora_conexao_desativada(monkeypatch):
    conexoes = [
        {"id": "mt5:forex:desativada", "broker": "mt5", "market": "forex", "active": False},
        {"id": "mt5:forex:ativa", "broker": "mt5", "market": "forex", "active": True},
    ]
    monkeypatch.setattr(sr, "_req", lambda *a, **k: (200, {"ok": True, "connections": conexoes}))
    args = SimpleNamespace(broker="mt5", market="forex")
    assert sr._conta_id(args) == "mt5:forex:ativa"


def test_conta_id_sessao_mt5_serve_todos_os_mercados(monkeypatch):
    conexoes = [
        {
            "id": "mt5:forex:conta",
            "broker": "mt5",
            "market": "forex",
            "active": True,
            "credential_source": "session",
        },
    ]
    monkeypatch.setattr(sr, "_req", lambda *a, **k: (200, {"ok": True, "connections": conexoes}))
    args = SimpleNamespace(broker="mt5", market="metals")
    assert sr._conta_id(args) == "mt5:forex:conta"


def test_conta_id_sem_ativa_matching_retorna_none(monkeypatch):
    conexoes = [
        {"id": "mt5:metals:desativada", "broker": "mt5", "market": "metals", "active": False},
        {"id": "binance:crypto-spot:outra", "broker": "binance", "market": "crypto-spot", "active": True},
    ]
    monkeypatch.setattr(sr, "_req", lambda *a, **k: (200, {"ok": True, "connections": conexoes}))
    args = SimpleNamespace(broker="mt5", market="metals")
    assert sr._conta_id(args) is None
