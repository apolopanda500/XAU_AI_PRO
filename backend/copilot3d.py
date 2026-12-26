# -*- coding: utf-8 -*-
"""Bridge entre o gateway do XAU AI PRO e o hub do Copilot 3D.

O hub do Copilot 3D e um servico separado (veja `Copilot3D/nuvem_mcp_hub/`).
Este modulo NAO embute o hub nem presume uma URL fixa: a URL vem de
`XAU_COPILOT3D_HUB_URL` e o token de `XAU_COPILOT3D_TOKEN` (ou `COPILOT_TOKEN`),
lidos a cada chamada para o operador poder trocar sem recompilar.

Regras que os testes protegem:
  - sem URL configurada, a resposta e RECUSA COM MOTIVO (nunca um endpoint
    padrao inventado);
  - token, quando existe, so sai daqui no cabecalho `X-Copilot-Token` para o
    hub; nunca aparece em resposta HTTP, log ou mensagem de erro;
  - o hub e contatado com timeout curto e sem seguir redirecionamento, para o
    cabecalho de autenticacao nao vazar para outro host;
  - comandos sao validados antes de entrar na fila do mascote: comando vazio,
    longo demais ou payload longo demais sao recusados sem tocar a rede.

NAO ha rota de ordem/execucao real aqui. O unico POST e `/comando`, que
enfileira uma fala/acao do assistente 3D no hub — a mesma fila que o app
Android do mascote consome. Nada disso movimenta dinheiro.
"""
from __future__ import annotations

import json
import os
from urllib.error import HTTPError, URLError
from urllib.parse import urlsplit
from urllib.request import HTTPRedirectHandler, Request, build_opener

HUB_URL_ENV = "XAU_COPILOT3D_HUB_URL"
TOKEN_ENVS = ("XAU_COPILOT3D_TOKEN", "COPILOT_TOKEN")

TIMEOUT_S = 8.0
ORIGEM_PADRAO = "XAU_AI_PRO"
MAX_COMANDO = 40
MAX_PAYLOAD = 500


class _SemRedirecionamento(HTTPRedirectHandler):
    """Recusa redirecionamento: o token nao pode seguir para outro host."""

    def redirect_request(self, req, fp, code, msg, headers, newurl):  # noqa: D102
        return None


_OPENER = build_opener(_SemRedirecionamento())


def _base_url() -> tuple[str, str]:
    """Devolve (url_normalizada, motivo_do_erro)."""
    bruto = (os.getenv(HUB_URL_ENV) or "").strip().rstrip("/")
    if not bruto:
        return "", (
            f"Hub Copilot 3D nao configurado: defina {HUB_URL_ENV} com a URL do hub."
        )
    partes = urlsplit(bruto)
    if partes.scheme not in {"http", "https"} or not partes.netloc:
        return "", (
            f"{HUB_URL_ENV} invalida: informe uma URL http:// ou https:// completa."
        )
    return bruto, ""


def _token() -> str:
    for nome in TOKEN_ENVS:
        valor = (os.getenv(nome) or "").strip()
        if valor:
            return valor
    return ""


def _configuracao() -> tuple[tuple[str, str] | None, str]:
    base, erro = _base_url()
    if erro:
        return None, erro
    return (base, _token()), ""


def _requisitar(
    base: str, token: str, metodo: str, rota: str, payload: dict | None = None
) -> tuple[dict | None, str]:
    """Chama o hub e devolve (json, motivo_do_erro). Nao inclui token no erro."""
    cabecalhos = {"Accept": "application/json"}
    if token:
        cabecalhos["X-Copilot-Token"] = token
    dados = None
    if payload is not None:
        dados = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        cabecalhos["Content-Type"] = "application/json; charset=utf-8"
    req = Request(base + rota, data=dados, headers=cabecalhos, method=metodo)
    try:
        with _OPENER.open(req, timeout=TIMEOUT_S) as resp:  # noqa: S310 - URL validada
            corpo = resp.read()
    except HTTPError as exc:
        if exc.code in {401, 403}:
            return None, (
                "Hub Copilot 3D recusou a autenticacao (token invalido ou ausente no hub)."
            )
        if 300 <= exc.code < 400:
            return None, (
                f"Hub Copilot 3D respondeu redirecionamento HTTP {exc.code}; "
                "redirecionamento nao e seguido para proteger o token."
            )
        return None, f"Hub Copilot 3D respondeu HTTP {exc.code}."
    except (URLError, TimeoutError, OSError) as exc:
        motivo = getattr(exc, "reason", exc)
        return None, f"Hub Copilot 3D indisponivel: {motivo}."
    try:
        bruto = json.loads(corpo.decode("utf-8")) if corpo else {}
    except (UnicodeDecodeError, json.JSONDecodeError):
        return None, "Hub Copilot 3D devolveu uma resposta que nao e JSON valido."
    if not isinstance(bruto, dict):
        return None, "Hub Copilot 3D devolveu um JSON inesperado (objeto esperado)."
    return bruto, ""


def status() -> dict:
    """Estado do hub: configurado? token presente? `/health` respondeu?"""
    base, erro = _base_url()
    token = _token()
    if erro:
        return {
            "ok": False,
            "available": False,
            "configured": False,
            "token_configured": bool(token),
            "error": erro,
        }
    dados, erro_health = _requisitar(base, "", "GET", "/health")
    resposta = {
        "ok": erro_health == "",
        "available": erro_health == "",
        "configured": True,
        "token_configured": bool(token),
    }
    if erro_health:
        resposta["error"] = erro_health
    else:
        resposta["hub"] = dados
    return resposta


def snapshot() -> dict:
    """Leitura ao vivo (dispositivos, fila, historico) do hub."""
    cfg, erro = _configuracao()
    if cfg is None:
        return {"ok": False, "configured": False, "token_configured": bool(_token()), "error": erro}
    base, token = cfg
    if not token:
        return {
            "ok": False,
            "configured": True,
            "token_configured": False,
            "error": (
                "Token do hub Copilot 3D ausente: defina XAU_COPILOT3D_TOKEN "
                "(ou COPILOT_TOKEN) no ambiente do gateway."
            ),
        }
    dados, erro_req = _requisitar(base, token, "GET", "/api/live-snapshot")
    if erro_req:
        return {"ok": False, "configured": True, "token_configured": True, "error": erro_req}
    return {
        "ok": True,
        "configured": True,
        "token_configured": True,
        "snapshot": dados,
    }


def enviar_comando(comando: str, payload: str = "") -> dict:
    """Enfileira um comando para o mascote 3D no hub (nao e ordem de mercado)."""
    if not isinstance(comando, str):
        return {"ok": False, "invalid": True, "error": "comando deve ser texto."}
    cmd = comando.strip().upper()
    if not cmd:
        return {"ok": False, "invalid": True, "error": "comando vazio."}
    if len(cmd) > MAX_COMANDO:
        return {
            "ok": False,
            "invalid": True,
            "error": f"comando longo demais (max {MAX_COMANDO} caracteres).",
        }
    if not isinstance(payload, str):
        return {"ok": False, "invalid": True, "error": "payload deve ser texto."}
    if len(payload) > MAX_PAYLOAD:
        return {
            "ok": False,
            "invalid": True,
            "error": f"payload longo demais (max {MAX_PAYLOAD} caracteres).",
        }

    cfg, erro = _configuracao()
    if cfg is None:
        return {"ok": False, "configured": False, "token_configured": bool(_token()), "error": erro}
    base, token = cfg
    if not token:
        return {
            "ok": False,
            "configured": True,
            "token_configured": False,
            "error": (
                "Token do hub Copilot 3D ausente: defina XAU_COPILOT3D_TOKEN "
                "(ou COPILOT_TOKEN) no ambiente do gateway."
            ),
        }
    dados, erro_req = _requisitar(
        base,
        token,
        "POST",
        "/comando",
        {"comando": cmd, "payload": payload, "origem": ORIGEM_PADRAO},
    )
    if erro_req:
        return {"ok": False, "configured": True, "token_configured": True, "error": erro_req}
    return {
        "ok": True,
        "configured": True,
        "token_configured": True,
        "resultado": dados,
    }
