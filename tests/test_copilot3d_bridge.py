# -*- coding: utf-8 -*-
"""Testes da bridge Copilot 3D e das rotas `/api/copilot3d/*`.

A bridge e exercitada contra um hub HTTP de verdade em porta efemera (nao um
mock de funcao): assim o cabecalho `X-Copilot-Token`, o metodo, o caminho e o
JSON enviado sao medidos no lado que recebe. As rotas sao exercitadas via
TestClient para provar que o middleware de autenticacao do gateway continua
valendo tambem para elas.
"""
from __future__ import annotations

import json
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

import pytest
from fastapi.testclient import TestClient

from backend import copilot3d
from backend import fastapi_gateway as gw

TOKEN_HUB = "token-do-hub-de-teste"
TOKEN_GATEWAY = "token-do-gateway-de-teste"


class _HubFake:
    def __init__(self) -> None:
        self.pedidos: list[dict] = []
        self.token = TOKEN_HUB
        self.forcar_erro = 0
        self.snapshot = {
            "servidor_br": "01/01/2026 00:00:00",
            "dispositivos": {"DEV-TESTE": {"status": "VIVO_ONLINE", "online_real": True}},
            "fila_pendentes": [],
            "historico": [{"tipo": "BOOT", "detalhe": "hub de teste"}],
        }
        self._servidor: ThreadingHTTPServer | None = None
        self._thread: threading.Thread | None = None

    @property
    def url(self) -> str:
        assert self._servidor is not None
        return f"http://127.0.0.1:{self._servidor.server_port}"

    def iniciar(self) -> None:
        hub = self

        class Handler(BaseHTTPRequestHandler):
            def log_message(self, *args, **kwargs):  # noqa: D401 - silencio no teste
                return

            def _json(self, code: int, body: dict) -> None:
                bruto = json.dumps(body).encode("utf-8")
                self.send_response(code)
                self.send_header("Content-Type", "application/json")
                self.send_header("Content-Length", str(len(bruto)))
                self.end_headers()
                self.wfile.write(bruto)

            def _registrar(self, body=None) -> dict:
                pedido = {
                    "metodo": self.command,
                    "caminho": self.path,
                    "token": self.headers.get("X-Copilot-Token"),
                    "body": body,
                }
                hub.pedidos.append(pedido)
                return pedido

            def _autorizado(self) -> bool:
                return self.headers.get("X-Copilot-Token") == hub.token

            def do_GET(self):  # noqa: N802
                self._registrar()
                if hub.forcar_erro:
                    self._json(hub.forcar_erro, {"detail": "falha forcada"})
                    return
                if self.path == "/health":
                    self._json(200, {"status": "ok", "servico": "hub-fake"})
                    return
                if self.path == "/api/live-snapshot":
                    if not self._autorizado():
                        self._json(401, {"detail": "token invalido"})
                        return
                    self._json(200, hub.snapshot)
                    return
                self._json(404, {"detail": "rota desconhecida"})

            def do_POST(self):  # noqa: N802
                tam = int(self.headers.get("Content-Length") or 0)
                bruto = self.rfile.read(tam) if tam else b""
                try:
                    body = json.loads(bruto.decode("utf-8")) if bruto else None
                except json.JSONDecodeError:
                    body = None
                self._registrar(body)
                if hub.forcar_erro:
                    self._json(hub.forcar_erro, {"detail": "falha forcada"})
                    return
                if self.path == "/comando":
                    if not self._autorizado():
                        self._json(401, {"detail": "token invalido"})
                        return
                    self._json(200, {"enfileirado": True, "item": body})
                    return
                self._json(404, {"detail": "rota desconhecida"})

        self._servidor = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
        self._thread = threading.Thread(target=self._servidor.serve_forever, daemon=True)
        self._thread.start()

    def parar(self) -> None:
        if self._servidor is not None:
            self._servidor.shutdown()
            self._servidor.server_close()
        if self._thread is not None:
            self._thread.join(timeout=5)


@pytest.fixture(autouse=True)
def _ambiente_limpo(monkeypatch):
    for nome in ("XAU_COPILOT3D_HUB_URL", "XAU_COPILOT3D_TOKEN", "COPILOT_TOKEN"):
        monkeypatch.delenv(nome, raising=False)


@pytest.fixture()
def hub():
    servidor = _HubFake()
    servidor.iniciar()
    yield servidor
    servidor.parar()


@pytest.fixture()
def cliente():
    return TestClient(gw.app)


@pytest.fixture()
def gateway(monkeypatch, cliente):
    monkeypatch.setattr(gw, "API_TOKEN", TOKEN_GATEWAY)
    monkeypatch.setattr(gw.gw, "API_TOKEN", TOKEN_GATEWAY)
    monkeypatch.setattr(gw.gw, "RATE_LIMIT_MAX", 0)
    monkeypatch.setattr(gw.gw, "RATE_LIMIT_CMD_MAX", 0)
    gw._SESSION_CACHE.clear()
    yield cliente
    gw._SESSION_CACHE.clear()


def _auth() -> dict:
    return {"Authorization": f"Bearer {TOKEN_GATEWAY}"}


# ---------------------------------------------------------------------------
# Recusas com motivo (sem rede)
# ---------------------------------------------------------------------------

class TestSemConfiguracao:
    def test_sem_url_todas_as_funcoes_recusam_com_motivo(self):
        for resultado in (
            copilot3d.status(),
            copilot3d.snapshot(),
            copilot3d.enviar_comando("FALAR", "oi"),
        ):
            assert resultado["ok"] is False
            assert resultado["configured"] is False
            assert "XAU_COPILOT3D_HUB_URL" in resultado["error"]

    def test_url_invalida_e_recusada_antes_da_rede(self, monkeypatch):
        monkeypatch.setenv("XAU_COPILOT3D_HUB_URL", "ftp://exemplo.invalid")
        resultado = copilot3d.status()
        assert resultado["ok"] is False
        assert "invalida" in resultado["error"]

    def test_snapshot_sem_token_explica_qual_variavel_falta(self, hub, monkeypatch):
        monkeypatch.setenv("XAU_COPILOT3D_HUB_URL", hub.url)
        resultado = copilot3d.snapshot()
        assert resultado["ok"] is False
        assert resultado["configured"] is True
        assert resultado["token_configured"] is False
        assert "XAU_COPILOT3D_TOKEN" in resultado["error"]
        assert all(p["caminho"] != "/api/live-snapshot" for p in hub.pedidos)

    def test_comando_vazio_ou_longo_recusa_sem_tocar_a_rede(self, hub, monkeypatch):
        monkeypatch.setenv("XAU_COPILOT3D_HUB_URL", hub.url)
        monkeypatch.setenv("XAU_COPILOT3D_TOKEN", TOKEN_HUB)
        for cmd, payload in (
            ("   ", ""),
            ("A" * (copilot3d.MAX_COMANDO + 1), ""),
            ("FALAR", "x" * (copilot3d.MAX_PAYLOAD + 1)),
        ):
            resultado = copilot3d.enviar_comando(cmd, payload)
            assert resultado["ok"] is False
            assert resultado["invalid"] is True
        assert hub.pedidos == []

    def test_comando_nao_texto_recusa_sem_tocar_a_rede(self, hub, monkeypatch):
        monkeypatch.setenv("XAU_COPILOT3D_HUB_URL", hub.url)
        monkeypatch.setenv("XAU_COPILOT3D_TOKEN", TOKEN_HUB)
        assert copilot3d.enviar_comando(123)["invalid"] is True  # type: ignore[arg-type]
        assert copilot3d.enviar_comando("FALAR", ["nao", "texto"])["invalid"] is True  # type: ignore[arg-type]
        assert hub.pedidos == []


# ---------------------------------------------------------------------------
# Bridge contra o hub HTTP real de teste
# ---------------------------------------------------------------------------

class TestBridgeComHub:
    def test_status_consulta_health_sem_enviar_token(self, hub, monkeypatch):
        monkeypatch.setenv("XAU_COPILOT3D_HUB_URL", hub.url + "/")
        monkeypatch.setenv("XAU_COPILOT3D_TOKEN", TOKEN_HUB)
        resultado = copilot3d.status()
        assert resultado["ok"] is True
        assert resultado["available"] is True
        assert resultado["configured"] is True
        assert resultado["token_configured"] is True
        assert resultado["hub"]["status"] == "ok"
        # /health e publico; o token nao precisa (nem deve) sair nessa sonda.
        assert hub.pedidos[-1]["caminho"] == "/health"
        assert hub.pedidos[-1]["token"] is None
        assert TOKEN_HUB not in json.dumps(resultado)

    def test_snapshot_envia_token_e_devolve_dados_reais(self, hub, monkeypatch):
        monkeypatch.setenv("XAU_COPILOT3D_HUB_URL", hub.url)
        monkeypatch.setenv("XAU_COPILOT3D_TOKEN", TOKEN_HUB)
        resultado = copilot3d.snapshot()
        assert resultado["ok"] is True
        assert resultado["snapshot"] == hub.snapshot
        pedido = hub.pedidos[-1]
        assert pedido["metodo"] == "GET"
        assert pedido["caminho"] == "/api/live-snapshot"
        assert pedido["token"] == TOKEN_HUB

    def test_snapshot_aceita_copilot_token_como_alternativa(self, hub, monkeypatch):
        monkeypatch.setenv("XAU_COPILOT3D_HUB_URL", hub.url)
        monkeypatch.setenv("COPILOT_TOKEN", TOKEN_HUB)
        resultado = copilot3d.snapshot()
        assert resultado["ok"] is True
        assert hub.pedidos[-1]["token"] == TOKEN_HUB

    def test_token_invalido_no_hub_vira_erro_sem_vazar_segredo(self, hub, monkeypatch):
        segredo = "segredo-que-nao-pode-vazar"
        hub.token = "outro-token"
        monkeypatch.setenv("XAU_COPILOT3D_HUB_URL", hub.url)
        monkeypatch.setenv("XAU_COPILOT3D_TOKEN", segredo)
        resultado = copilot3d.snapshot()
        assert resultado["ok"] is False
        assert "autenticacao" in resultado["error"]
        assert segredo not in json.dumps(resultado)

    def test_hub_http_500_vira_erro_com_codigo(self, hub, monkeypatch):
        hub.forcar_erro = 500
        monkeypatch.setenv("XAU_COPILOT3D_HUB_URL", hub.url)
        monkeypatch.setenv("XAU_COPILOT3D_TOKEN", TOKEN_HUB)
        resultado = copilot3d.snapshot()
        assert resultado["ok"] is False
        assert "HTTP 500" in resultado["error"]

    def test_enviar_comando_normaliza_e_envia_payload_e_origem(self, hub, monkeypatch):
        monkeypatch.setenv("XAU_COPILOT3D_HUB_URL", hub.url)
        monkeypatch.setenv("XAU_COPILOT3D_TOKEN", TOKEN_HUB)
        resultado = copilot3d.enviar_comando("  falar ", "ola mascote")
        assert resultado["ok"] is True
        assert resultado["resultado"]["enfileirado"] is True
        pedido = hub.pedidos[-1]
        assert pedido["metodo"] == "POST"
        assert pedido["caminho"] == "/comando"
        assert pedido["token"] == TOKEN_HUB
        assert pedido["body"] == {
            "comando": "FALAR",
            "payload": "ola mascote",
            "origem": "XAU_AI_PRO",
        }
        assert TOKEN_HUB not in json.dumps(resultado)


# ---------------------------------------------------------------------------
# Rotas do gateway
# ---------------------------------------------------------------------------

class TestRotasGateway:
    def test_rotas_exigem_token_do_gateway(self, gateway, hub, monkeypatch):
        monkeypatch.setenv("XAU_COPILOT3D_HUB_URL", hub.url)
        monkeypatch.setenv("XAU_COPILOT3D_TOKEN", TOKEN_HUB)
        assert gateway.get("/api/copilot3d/status").status_code == 401
        assert gateway.get("/api/copilot3d/snapshot").status_code == 401
        assert gateway.post("/api/copilot3d/comando", json={"comando": "FALAR"}).status_code == 401
        assert hub.pedidos == []
        # Token errado tambem e recusado.
        assert gateway.get(
            "/api/copilot3d/status", headers={"Authorization": "Bearer errado"}
        ).status_code == 401

    def test_rotas_autenticadas_respondem_com_dados_do_hub(self, gateway, hub, monkeypatch):
        monkeypatch.setenv("XAU_COPILOT3D_HUB_URL", hub.url)
        monkeypatch.setenv("XAU_COPILOT3D_TOKEN", TOKEN_HUB)
        r_status = gateway.get("/api/copilot3d/status", headers=_auth())
        assert r_status.status_code == 200, r_status.text
        assert r_status.json()["ok"] is True
        assert r_status.json()["available"] is True

        r_snap = gateway.get("/api/copilot3d/snapshot", headers=_auth())
        assert r_snap.status_code == 200, r_snap.text
        assert r_snap.json()["ok"] is True
        assert r_snap.json()["snapshot"]["dispositivos"]["DEV-TESTE"]["status"] == "VIVO_ONLINE"

        r_cmd = gateway.post(
            "/api/copilot3d/comando",
            headers=_auth(),
            json={"comando": "falar", "payload": "teste pela rota"},
        )
        assert r_cmd.status_code == 200, r_cmd.text
        assert r_cmd.json()["ok"] is True
        assert r_cmd.json()["resultado"]["enfileirado"] is True
        ultimo = hub.pedidos[-1]
        assert ultimo["body"]["comando"] == "FALAR"
        assert ultimo["body"]["payload"] == "teste pela rota"

    def test_corpo_invalido_ou_comando_vazio_responde_400(self, gateway, hub, monkeypatch):
        monkeypatch.setenv("XAU_COPILOT3D_HUB_URL", hub.url)
        monkeypatch.setenv("XAU_COPILOT3D_TOKEN", TOKEN_HUB)
        assert gateway.post("/api/copilot3d/comando", headers=_auth(), content=b"{").status_code == 400
        assert gateway.post("/api/copilot3d/comando", headers=_auth(), json=["x"]).status_code == 400
        assert gateway.post("/api/copilot3d/comando", headers=_auth(), json={"comando": "  "}).status_code == 400
        assert gateway.post(
            "/api/copilot3d/comando", headers=_auth(), json={"comando": "FALAR", "payload": 10}
        ).status_code == 400
        assert hub.pedidos == []

    def test_sem_hub_configurado_rota_snapshot_responde_503_com_motivo(self, gateway):
        r = gateway.get("/api/copilot3d/snapshot", headers=_auth())
        assert r.status_code == 503
        body = r.json()
        assert body["ok"] is False
        assert "XAU_COPILOT3D_HUB_URL" in body["error"]

    def test_rota_status_funciona_sem_token_do_hub_configurado(self, gateway, hub, monkeypatch):
        monkeypatch.setenv("XAU_COPILOT3D_HUB_URL", hub.url)
        r = gateway.get("/api/copilot3d/status", headers=_auth())
        assert r.status_code == 200, r.text
        body = r.json()
        assert body["ok"] is True
        assert body["token_configured"] is False
