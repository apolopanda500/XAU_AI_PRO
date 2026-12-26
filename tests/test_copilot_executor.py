from __future__ import annotations

from backend import copilot_executor


class _Motor:
    simbolo = "XAUUSD"
    timeframe = "M5"
    broker = "mt5"
    market = "forex"

    def snapshot(self):
        return {"ativo": False, "simbolo": self.simbolo, "timeframe": self.timeframe}

    def desligar(self):
        return {"ok": True, "ativo": False}

    def ligar(self):
        return {"ok": True, "ativo": True}


def test_status_nao_exige_confirmacao(monkeypatch):
    monkeypatch.setattr(copilot_executor.auto_engine, "motor", _Motor())
    monkeypatch.setattr(copilot_executor.ai_inference, "listar_modelos", lambda: [{"id": "MULTI_METALS_M5", "publicable": True}])
    r = copilot_executor.interpretar_e_executar("status do EA")
    assert r["ok"] is True
    assert r["intent"] == "STATUS_COMPLETO"
    assert r["requires_confirmation"] is False


def test_ligar_exige_confirmacao(monkeypatch):
    monkeypatch.setattr(copilot_executor.auto_engine, "motor", _Motor())
    r = copilot_executor.interpretar_e_executar("ligar auto")
    assert r["ok"] is False
    assert r["requires_confirmation"] is True
    assert r["intent"] == "START_AUTO"


def test_ligar_com_confirmacao(monkeypatch):
    monkeypatch.setattr(copilot_executor.auto_engine, "motor", _Motor())
    r = copilot_executor.interpretar_e_executar("ligar auto", confirm=True)
    assert r["ok"] is True
    assert r["executed"] is True
    assert r["intent"] == "START_AUTO"


def test_parar_exige_confirmacao(monkeypatch):
    monkeypatch.setattr(copilot_executor.auto_engine, "motor", _Motor())
    r = copilot_executor.interpretar_e_executar("pausar auto")
    assert r["ok"] is False
    assert r["requires_confirmation"] is True


def test_comando_vazio():
    r = copilot_executor.interpretar_e_executar("   ")
    assert r["ok"] is False
