# -*- coding: utf-8 -*-
"""Rotas do copiloto em forma NEUTRA de framework.

POR QUE ESTE MODULO EXISTE (26/12/2026)
---------------------------------------
Os dois gateways deste repositorio respondem HTTP de formas diferentes:

  * `backend/mt5_gateway.py`      -> `http.server` puro, porta 9001, e o que o
                                     app desktop consome (`apiBase()` sem
                                     storage devolve localhost:9001);
  * `backend/fastapi_gateway.py`  -> FastAPI, porta 9003.

MEDIDO em 26/12/2026: as seis rotas do copiloto existiam SO no segundo.
`backend/mt5_gateway.py` tinha ZERO ocorrencias de "copilot". E o frontend
chama `/api/copilot/contexto`, `/api/copilot/perguntar`, `/api/copilot/executar`
e `/api/copilot3d/{status,snapshot,comando}` em `apiBase()` - ou seja, pedia as
rotas a um servidor que nao declarava nenhuma delas. O 404 virava "copiloto
quebrado" na tela (AGENTS.md 5: dois lados do mesmo dado com nomes diferentes,
e o relatorio culpa o lado errado).

Aqui fica a VALIDACAO e a DELEGACAO, uma vez so. Cada gateway apenas
transporta: FastAPI devolve JSONResponse, http.server devolve self._send. A
logica de negocio continua onde sempre esteve (`backend/copilot.py`,
`backend/copilot_executor.py`, `backend/copilot3d.py`) - este modulo nao
reimplementa nada, so da uma assinatura unica aos dois transportes.

CONVENCAO: toda funcao publica devolve `(codigo_http, corpo_dict)`.
"""
from __future__ import annotations

import asyncio
import concurrent.futures
from typing import Any


def _rodar(coro):
    """Executa uma coroutine a partir de codigo sincrono.

    `copilot3d` expoe `status`/`snapshot`/`enviar_comando` como `async def`.
    `http.server` responde em thread sem event loop, logo `asyncio.run` serve.
    Se ja existir loop no thread chamador (FastAPI), a coroutine vai para uma
    thread propria - o mesmo que o `_read_call` do fastapi_gateway ja fazia.
    """
    try:
        asyncio.get_running_loop()
    except RuntimeError:
        return asyncio.run(coro)

    with concurrent.futures.ThreadPoolExecutor(max_workers=1) as pool:
        return pool.submit(asyncio.run, coro).result()


def _corpo_invalido() -> tuple[int, dict]:
    return 400, {"ok": False, "error": "corpo JSON invalido"}


# --------------------------------------------------------------------------
# /api/copilot/*
# --------------------------------------------------------------------------
def contexto() -> tuple[int, dict]:
    """O que o copiloto sabe (mapa do EA, achados, limites)."""
    from backend import copilot

    return 200, copilot.contexto()


def perguntar(corpo: Any) -> tuple[int, dict]:
    """Pergunta ao copiloto. Recusa corpo vazio, pergunta vazia ou >2000."""
    if not isinstance(corpo, dict):
        return _corpo_invalido()

    pergunta = str(corpo.get("pergunta", "")).strip()

    if not pergunta:
        return 400, {"ok": False, "error": "pergunta vazia"}

    if len(pergunta) > 2000:
        return 400, {"ok": False, "error": "pergunta longa demais (max 2000)"}

    from backend import copilot

    return 200, copilot.perguntar(pergunta)


def executar(corpo: Any, gw_module=None) -> tuple[int, dict]:
    """Comando do copiloto (EA + IA). Recusa corpo vazio ou comando vazio.

    Fail-closed: comando vazio e recusa com motivo; toda mutacao
    (ligar/desligar/emergencia) exige `confirm=true` e a primeira chamada
    devolve `requires_confirmation` SEM agir - quem garante isso e
    `copilot_executor`, nao este transporte. Nenhuma ordem de mercado sai
    daqui.
    """
    if not isinstance(corpo, dict):
        return _corpo_invalido()

    comando = str(corpo.get("comando", "")).strip()

    if not comando:
        return 400, {"ok": False, "error": "comando vazio"}

    if len(comando) > 500:
        return 400, {"ok": False, "error": "comando longo demais (max 500)"}

    from backend import copilot_executor

    resultado = copilot_executor.interpretar_e_executar(
        comando,
        symbol=str(corpo.get("symbol") or ""),
        timeframe=str(corpo.get("timeframe") or ""),
        confirm=bool(corpo.get("confirm")),
        gw_module=gw_module,
    )

    return 200, resultado if isinstance(resultado, dict) else {"ok": True}


# --------------------------------------------------------------------------
# /api/copilot3d/*  (bridge para o hub externo, mesma autenticacao)
# --------------------------------------------------------------------------
def hub_status() -> tuple[int, dict]:
    """Estado do hub Copilot 3D: configurado, token presente e /health."""
    from backend import copilot3d

    return 200, _rodar(asyncio.wait_for(asyncio.to_thread(copilot3d.status), timeout=12.0))


def hub_snapshot() -> tuple[int, dict]:
    """Leitura ao vivo do hub. Sem hub/token devolve 503 com o motivo."""
    from backend import copilot3d

    resultado = _rodar(asyncio.wait_for(asyncio.to_thread(copilot3d.snapshot), timeout=12.0))

    if not isinstance(resultado, dict):
        return 503, {"ok": False, "error": "resposta invalida do hub"}

    return (200 if resultado.get("ok") else 503), resultado


def hub_comando(corpo: Any) -> tuple[int, dict]:
    """Enfileira um comando para o mascote 3D no hub (nao e ordem de mercado)."""
    if not isinstance(corpo, dict):
        return 400, {"ok": False, "invalid": True, "error": "corpo JSON invalido"}

    from backend import copilot3d

    comando = corpo.get("comando", "")
    payload = corpo.get("payload", "")

    resultado = _rodar(
        asyncio.wait_for(asyncio.to_thread(copilot3d.enviar_comando, comando, payload), timeout=12.0)
    )

    if not isinstance(resultado, dict):
        return 503, {"ok": False, "error": "resposta invalida do hub"}

    if resultado.get("ok"):
        return 200, resultado

    if resultado.get("invalid"):
        return 400, resultado

    return 503, resultado
