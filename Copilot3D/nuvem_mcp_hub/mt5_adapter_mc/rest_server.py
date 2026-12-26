"""
API REST local do adaptador MT5 (FastAPI).

Auth: header `Authorization: Bearer <token>` (ficheiro mt5_adapter/token.local,
ou env MT5_ADAPTER_TOKEN). Execução de ordens exige ARM=1 ou armed=true.

Arranque:
  python -m uvicorn mt5_adapter.rest_server:app --host 127.0.0.1 --port 9870
"""
import os
import secrets
from datetime import datetime, timedelta
from pathlib import Path

from fastapi import Depends, FastAPI, Header, HTTPException
from pydantic import BaseModel

from . import auto_operator, learning_loop, mt5_core

import logging

log = logging.getLogger("mt5_adapter.rest")


def _erro_400(rotulo: str, motivo: "str | None" = None) -> HTTPException:
    """HTTP 400 SEM `str(exc)` na resposta (py/stack-trace-exposure).

    O cliente recebe um rotulo FIXO e, quando existir, o `motivo` AUTORADO pelo
    adaptador — texto que o proprio codigo escreveu ("source vazio",
    "source tem de ser .mq5/.mqh/.mq4"). O detalhe completo da excecao, que
    pode carregar caminho, URL interna ou fragmento de consulta, vai para o
    LOG do servidor, nunca para a rede.
    """
    log.warning("%s recusado (motivo autorado=%s)", rotulo, motivo)
    # Nada derivado da EXCECAO entra na resposta: `motivo` chega como str.
    autorado = motivo if isinstance(motivo, str) and motivo else None
    if autorado:
        detalhe = f"{rotulo}: {autorado}"
    else:
        detalhe = f"{rotulo}: recusado pelo adaptador (detalhe no log do servidor)"
    return HTTPException(status_code=400, detail=detalhe)

BASE = Path(__file__).resolve().parent
TOKEN_FILE = BASE / "token.local"


def current_token() -> str:
    env = os.environ.get("MT5_ADAPTER_TOKEN")
    if env:
        return env.strip()
    if TOKEN_FILE.exists():
        return TOKEN_FILE.read_text(encoding="utf-8").strip()
    tok = secrets.token_urlsafe(32)
    TOKEN_FILE.write_text(tok, encoding="utf-8")
    return tok


async def auth(authorization: str | None = Header(default=None)):
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(401, "Bearer token em falta")
    if not secrets.compare_digest(authorization[7:].strip(), current_token()):
        raise HTTPException(403, "token invalido")
    return True


app = FastAPI(title="MT5 Copilot Adapter", version="1.0.0",
              description="Adaptador local para operar o MT5 por Copilots externos. "
                          "Leitura livre com token; execucao exige ARM=1 ou armed=true.")


class OrderIn(BaseModel):
    symbol: str
    side: str            # BUY | SELL
    volume: float
    sl: float | None = None
    tp: float | None = None
    comment: str = "copilot-adapter"
    armed: bool = False


class CloseIn(BaseModel):
    ticket: int
    comment: str = "copilot-adapter close"
    armed: bool = False


class DeleteIn(BaseModel):
    ticket: int
    armed: bool = False


class CompileIn(BaseModel):
    source: str


class DeployIn(BaseModel):
    ex5: str
    dest_relative: str = ""


@app.get("/health")
def health():
    return {"ok": True, "armed": mt5_core.ARMED, "stop_switch": mt5_core.STOP_FILE.exists(),
            "max_lot": mt5_core.MAX_LOT}


@app.get("/terminal", dependencies=[Depends(auth)])
def terminal(): return mt5_core.terminal()

@app.get("/account", dependencies=[Depends(auth)])
def account(): return mt5_core.account()

@app.get("/positions", dependencies=[Depends(auth)])
def positions(): return mt5_core.positions()

@app.get("/orders", dependencies=[Depends(auth)])
def orders(): return mt5_core.orders()

@app.get("/deals", dependencies=[Depends(auth)])
def deals(days: int = 7):
    now = datetime.now(); start = now - timedelta(days=max(1, min(days, 90)))
    return mt5_core.history_deals(start, now)

@app.get("/symbol/{symbol}", dependencies=[Depends(auth)])
def symbol(symbol: str): return mt5_core.symbol_info(symbol)

@app.get("/tick/{symbol}", dependencies=[Depends(auth)])
def tick(symbol: str): return mt5_core.tick(symbol)

@app.get("/bars/{symbol}", dependencies=[Depends(auth)])
def bars(symbol: str, timeframe: str = "H1", count: int = 100):
    return mt5_core.bars(symbol, timeframe, count)

@app.post("/order", dependencies=[Depends(auth)])
def order(o: OrderIn):
    try:
        return mt5_core.order_send(o.symbol, o.side, o.volume, o.sl, o.tp, o.comment, armed=o.armed)
    except mt5_core.AdapterError as e:
        raise _erro_400("pedido", getattr(e, "motivo", None)) from e

@app.post("/close", dependencies=[Depends(auth)])
def close(c: CloseIn):
    try:
        return mt5_core.position_close(c.ticket, c.comment, armed=c.armed)
    except mt5_core.AdapterError as e:
        raise _erro_400("pedido", getattr(e, "motivo", None)) from e

@app.post("/order/delete", dependencies=[Depends(auth)])
def order_delete(d: DeleteIn):
    try:
        return mt5_core.order_delete(d.ticket, armed=d.armed)
    except mt5_core.AdapterError as e:
        raise _erro_400("pedido", getattr(e, "motivo", None)) from e

# ---------------- piloto automatico + aprendizado ----------------

@app.get("/idle", dependencies=[Depends(auth)])
def idle():
    """Estado de ociosidade da tela do celular (sinal do mascote via ADB)."""
    return auto_operator.ler_estado_idle()


@app.get("/autopilot/status", dependencies=[Depends(auth)])
def autopilot_status():
    return auto_operator.OPERADOR.status()


@app.post("/autopilot/start", dependencies=[Depends(auth)])
def autopilot_start():
    return auto_operator.OPERADOR.start()


@app.post("/autopilot/stop", dependencies=[Depends(auth)])
def autopilot_stop():
    return auto_operator.OPERADOR.stop()


@app.post("/autopilot/tick", dependencies=[Depends(auth)])
def autopilot_tick():
    """Forca um ciclo de decisao agora (respeita o tempo ocioso)."""
    try:
        return auto_operator.OPERADOR.run_once()
    except Exception as e:
        log.exception("autopiloto: falha interna (detalhe so aqui)"); raise _erro_400("autopiloto") from None


@app.get("/learning/status", dependencies=[Depends(auth)])
def learning_status():
    return learning_loop.status()


@app.post("/learning/cycle", dependencies=[Depends(auth)])
def learning_cycle():
    """Um ciclo de melhoria (ler -> aprender -> gravar -> IA -> corrigir)."""
    try:
        return learning_loop.ciclo()
    except Exception:
        log.exception("aprendizado: falha interna (detalhe so aqui)"); raise _erro_400("aprendizado") from None


@app.post("/compile", dependencies=[Depends(auth)])
def compile_ep(c: CompileIn):
    try:
        return mt5_core.compile_mq5(c.source)
    except mt5_core.AdapterError as e:
        raise _erro_400("pedido", getattr(e, "motivo", None)) from e

@app.post("/deploy", dependencies=[Depends(auth)])
def deploy_ep(d: DeployIn):
    try:
        return mt5_core.deploy_ex5(d.ex5, d.dest_relative)
    except mt5_core.AdapterError as e:
        raise _erro_400("pedido", getattr(e, "motivo", None)) from e
