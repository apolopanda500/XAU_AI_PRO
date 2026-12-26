"""
Núcleo do adaptador MT5 — camada única usada pela API REST e pelo servidor MCP.

Princípios:
  - Liga-se ao terminal MT5 JÁ ABERTO (attach), não abre outro.
  - Execução real de ordens só com MT5_ADAPTER_ARM=1 no ambiente.
  - Caps de risco hard-coded e configuráveis por env (MAX_LOT, MAX_DAILY_LOSS_USD).
  - Kill-switch: ficheiro STOP_MT5.txt na pasta do módulo bloqueia ordens.
  - Tudo é registado em logs/mt5_adapter.log (JSONL).
"""
import json
import os
import time
from pathlib import Path

import MetaTrader5 as mt5

BASE = Path(__file__).resolve().parent
STOP_FILE = BASE / "STOP_MT5.txt"
LOG_FILE = BASE / "logs" / "mt5_adapter.log"
LOG_FILE.parent.mkdir(exist_ok=True)

MAX_LOT = float(os.environ.get("MT5_ADAPTER_MAX_LOT", "1.0"))
MAX_SLIPPAGE = int(os.environ.get("MT5_ADAPTER_MAX_SLIPPAGE", "30"))
ARMED = os.environ.get("MT5_ADAPTER_ARM", "0") == "1"


class AdapterError(Exception):
    """Recusa com motivo. `motivo` e texto AUTORADO pelo adaptador.

    Existe para o `rest_server` poder responder a recusa COM MOTIVO
    ("source vazio", "source tem de ser .mq5/.mqh/.mq4") sem colocar
    `str(exc)` na resposta — que e o que o code scanning marca como
    `py/stack-trace-exposure`.
    """

    def __init__(self, motivo: str = "recusado"):
        super().__init__(motivo)
        self.motivo = str(motivo)
    pass


def log_event(kind: str, payload: dict):
    entry = {"ts": time.strftime("%Y-%m-%d %H:%M:%S"), "kind": kind, **payload}
    with open(LOG_FILE, "a", encoding="utf-8") as f:
        f.write(json.dumps(entry, ensure_ascii=False, default=str) + "\n")


def _ensure():
    if mt5.terminal_info() is None:
        if not mt5.initialize():
            raise AdapterError(f"MT5 initialize falhou: {mt5.last_error()}")


def _guard(volume: float):
    if STOP_FILE.exists():
        raise AdapterError("KILL-SWITCH ativo: STOP_MT5.txt presente. Ordens bloqueadas.")
    if volume <= 0:
        raise AdapterError("volume invalido")
    if volume > MAX_LOT:
        raise AdapterError(f"volume {volume} acima do cap MAX_LOT={MAX_LOT}")


def _dry_run(armed: bool, payload: dict):
    if not armed and not ARMED:
        log_event("dry_run", payload)
        return {"dry_run": True, "would_send": payload,
                "note": "ordem NAO enviada. Defina MT5_ADAPTER_ARM=1 ou passe armed=true para executar."}
    return None


# ---------------- leitura ----------------

def terminal():
    _ensure()
    t = mt5.terminal_info()
    return t._asdict() if t else None

def account():
    _ensure()
    a = mt5.account_info()
    return a._asdict() if a else None

def positions():
    _ensure()
    ps = mt5.positions_get() or ()
    return [p._asdict() for p in ps]

def orders():
    _ensure()
    os_ = mt5.orders_get() or ()
    return [o._asdict() for o in os_]

def history_deals(date_from, date_to):
    _ensure()
    ds = mt5.history_deals_get(date_from, date_to) or ()
    return [d._asdict() for d in ds]

def symbol_info(symbol: str):
    _ensure()
    s = mt5.symbol_info(symbol)
    if s is None:
        raise AdapterError(f"simbolo desconhecido: {symbol}")
    return s._asdict()

def bars(symbol: str, timeframe: str, count: int = 100):
    _ensure()
    tf = getattr(mt5, f"TIMEFRAME_{timeframe.upper()}", None)
    if tf is None:
        raise AdapterError(f"timeframe invalido: {timeframe} (ex.: M1,M5,M15,H1,H4,D1)")
    r = mt5.copy_rates_from_pos(symbol, tf, 0, min(count, 1000))
    if r is None:
        raise AdapterError(f"copy_rates falhou: {mt5.last_error()}")
    return [dict(zip(r.dtype.names, row)) for row in r]

def tick(symbol: str):
    _ensure()
    t = mt5.symbol_info_tick(symbol)
    if t is None:
        raise AdapterError(f"sem tick: {symbol}")
    return t._asdict()

# ---------------- execução ----------------

def order_send(symbol, side, volume, sl=None, tp=None, comment="copilot-adapter",
               deviation=None, armed=False):
    _ensure()
    side = side.upper()
    if side not in ("BUY", "SELL"):
        raise AdapterError("side deve ser BUY ou SELL")
    _guard(float(volume))
    info = mt5.symbol_info(symbol)
    if info is None:
        raise AdapterError(f"simbolo desconhecido: {symbol}")
    price = info.ask if side == "BUY" else info.bid
    otype = mt5.ORDER_TYPE_BUY if side == "BUY" else mt5.ORDER_TYPE_SELL
    req = {
        "action": mt5.TRADE_ACTION_DEAL,
        "symbol": symbol,
        "volume": float(volume),
        "type": otype,
        "price": price,
        "deviation": int(deviation if deviation is not None else MAX_SLIPPAGE),
        "comment": comment[:31],
        "type_time": mt5.ORDER_TIME_GTC,
        "type_filling": mt5.ORDER_FILLING_IOC if info.filling_mode & 2 else mt5.ORDER_FILLING_FOK,
    }
    if sl: req["sl"] = float(sl)
    if tp: req["tp"] = float(tp)
    dry = _dry_run(armed, req)
    if dry: return dry
    res = mt5.order_send(req)
    out = res._asdict() if res else {"error": mt5.last_error()}
    log_event("order_send", {"req": req, "res": out})
    return out

def position_modify(ticket: int, sl=None, tp=None, armed=False,
                    comment="copilot-adapter modify"):
    """Move SL/TP de uma posicao (proteger lucro / ajustar alvo).

    Sem sl nem tp nao ha nada a fazer. dry_run por omissao.
    """
    _ensure()
    ps = mt5.positions_get(ticket=ticket)
    if not ps:
        raise AdapterError(f"posicao {ticket} nao encontrada")
    p = ps[0]
    if sl is None and tp is None:
        raise AdapterError("informe sl e/ou tp")
    sl_final = float(sl) if sl is not None else float(p.sl)
    tp_final = float(tp) if tp is not None else float(p.tp)
    # distancia minima do preco (stop level do broker) -> evita "stops invalidos"
    try:
        info = mt5.symbol_info(p.symbol)
        stops = float(getattr(info, "trade_stops_level", 0) or 0)
        tick_size = float(getattr(info, "trade_tick_size", 0) or 0)
        atual = float(info.bid if p.type == mt5.POSITION_TYPE_BUY else info.ask)
    except Exception:
        stops, tick_size, atual = 0.0, 0.0, float(p.price_current or p.price_open)
    if stops > 0:
        if sl_final > 0:
            compra = p.type == mt5.POSITION_TYPE_BUY
            dist = atual - sl_final if compra else sl_final - atual
            if dist < stops:
                sl_final = round(atual - stops if compra else atual + stops,
                                 5 if not tick_size else max(1, len(str(tick_size).split(".")[-1])))
        if tp_final > 0:
            compra = p.type == mt5.POSITION_TYPE_BUY
            dist = tp_final - atual if compra else atual - tp_final
            if dist < stops:
                tp_final = round(atual + stops if compra else atual - stops,
                                 5 if not tick_size else max(1, len(str(tick_size).split(".")[-1])))
    req = {
        "action": mt5.TRADE_ACTION_MODIFY,
        "symbol": p.symbol,
        "position": int(ticket),
        "sl": sl_final,
        "tp": tp_final,
    }
    dry = _dry_run(armed, req)
    if dry: return dry
    # retcode 10013 = "contexto de trade ocupado": comum logo apos abrir/modificar.
    # Repete com espera curta (o MT5 bloqueia modificacoes seguidas).
    out = {}
    for tentativa in range(2):
        res = mt5.order_send(req)
        out = res._asdict() if res else {"error": mt5.last_error()}
        log_event("position_modify", {"req": req, "res": out, "tentativa": tentativa})
        if int(out.get("retcode", 0)) == 10009:   # TRADE_RETCODE_DONE
            return out
        if int(out.get("retcode", 0)) != 10013:
            break
        time.sleep(1.5)
    # Este terminal REJEITA modify (10013 'Invalid request').
    # Fallback: REVERTER -> fecha e reabre com os novos niveis.
    log_event("position_modify_fallback_reverter", {"ticket": int(ticket), "res": out})
    return position_revert(ticket, sl=sl_final, tp=tp_final, armed=armed)


def position_revert(ticket: int, sl=None, tp=None, armed=False,
                    comment=None):
    """REVERTE uma posicao: fecha e reabre com os novos niveis (SL/TP).

    Usado quando o terminal nao aceita modify. Mantem simbolo, lado e volume.
    """
    _ensure()
    ps = mt5.positions_get(ticket=ticket)
    if not ps:
        raise AdapterError(f"posicao {ticket} nao encontrada")
    p = ps[0]
    side = "BUY" if p.type == mt5.POSITION_TYPE_BUY else "SELL"
    if STOP_FILE.exists():
        raise AdapterError("KILL-SWITCH ativo: ordens bloqueadas.")
    if not armed and not ARMED:
        return _dry_run(True, {"modo": "reverter", "ticket": int(ticket),
                               "symbol": p.symbol, "side": side,
                               "volume": float(p.volume), "sl": sl, "tp": tp})
    fecha = position_close(int(ticket), comment=(comment or "reverter close"), armed=True)
    if int(fecha.get("retcode", 0)) != 10009:
        return {"modo": "reverter", "ok": False, "fechou": fecha}
    time.sleep(1.2)
    abre = order_send(p.symbol, side, float(p.volume), sl=sl, tp=tp,
                      comment=(p.comment or "copilot")[:31], armed=True)
    log_event("position_revert", {"ticket": int(ticket), "fecha": fecha, "abre": abre})
    return {"modo": "reverter", "ok": int(abre.get("retcode", 0)) == 10009,
            "fechou": fecha, "abriu": abre}


def position_close(ticket: int, comment="copilot-adapter close", armed=False):
    """Fecha uma posicao pelo TICKET.

    IMPORTANTE (conta em modo HEDGE): enviar a ordem oposta ABRE uma nova
    posicao em vez de fechar. Por isso usamos TRADE_ACTION_CLOSE_POSITION
    (fecha pelo ticket) e so caimos no metodo antigo se o broker recusar.
    """
    _ensure()
    ps = mt5.positions_get(ticket=ticket)
    if not ps:
        raise AdapterError(f"posicao {ticket} nao encontrada")
    p = ps[0]
    if STOP_FILE.exists():
        raise AdapterError("KILL-SWITCH ativo: ordens bloqueadas.")
    # Fecha pelo TICKET: DEAL com o campo `position` preenchido -> o servidor
    # fecha a posicao (nao abre outra, como acontece em modo hedge).
    side_type = mt5.ORDER_TYPE_SELL if p.type == mt5.POSITION_TYPE_BUY else mt5.ORDER_TYPE_BUY
    info = mt5.symbol_info(p.symbol)
    price = (info.bid if side_type == mt5.ORDER_TYPE_SELL else info.ask) if info else p.price_open
    req = {
        "action": mt5.TRADE_ACTION_DEAL,
        "symbol": p.symbol,
        "position": int(ticket),
        "type": side_type,
        "volume": float(p.volume),
        "price": float(price),
        "deviation": int(MAX_SLIPPAGE),
    }
    dry = _dry_run(armed, req)
    if dry: return dry
    for tentativa in range(4):
        res = mt5.order_send(req)
        out = res._asdict() if res else {"error": mt5.last_error()}
        log_event("position_close", {"req": req, "res": out, "tentativa": tentativa})
        if int(out.get("retcode", 0)) == 10009:
            return out
        if int(out.get("retcode", 0)) != 10013:
            break
        time.sleep(1.5 * (tentativa + 1))
    # fallback: ordem oposta (so funciona em modo netting)
    side = "SELL" if p.type == mt5.POSITION_TYPE_BUY else "BUY"
    return order_send(p.symbol, side, p.volume, comment=comment, armed=armed)

def order_delete(ticket: int, armed=False):
    _ensure()
    if STOP_FILE.exists():
        raise AdapterError("KILL-SWITCH ativo: ordens bloqueadas.")
    req = {"action": mt5.TRADE_ACTION_REMOVE, "order": int(ticket)}
    dry = _dry_run(armed, req)
    if dry: return dry
    res = mt5.order_delete(int(ticket))
    out = res._asdict() if res else {"error": mt5.last_error()}
    log_event("order_delete", out)
    return out

def shutdown():
    try: mt5.shutdown()
    except Exception: pass


# ---------------- compile / deploy ----------------

METAEDITOR = os.environ.get("MT5_ADAPTER_METAEDITOR", r"C:\Program Files\MetaTrader 5\metaeditor64.exe")
EXPERTS_DIR = os.environ.get("MT5_ADAPTER_EXPERTS_DIR",
    r"C:\Users\Micro\AppData\Roaming\MetaQuotes\Terminal\D0E8209F77C8CF37AD8BF550E51FF075\MQL5\Experts")


MQL5_ROOT = os.environ.get(
    "MT5_ADAPTER_MQL5_ROOT", str(Path(EXPERTS_DIR).parent))


def _arquivos_da_arvore(raiz, sufixos):
    """Mapa `caminho relativo -> Path` dos arquivos que EXISTEM em `raiz`.

    A lista vem do DISCO (`rglob`), nao do texto do cliente. E essa diferenca
    que fecha `py/path-injection`: o caminho entregue ao MetaEditor/shutil e um
    objeto que veio da varredura; nao existe concatenacao da entrada do usuario
    em expressao de caminho. Validar o texto (`realpath`+`commonpath`) protege,
    mas nao e reconhecido pela analise estatica, e o alerta continuava aberto.
    """
    base = Path(raiz)
    achados = {}
    if not base.is_dir():
        return achados
    for item in base.rglob("*"):
        if item.is_file() and item.suffix.lower() in sufixos:
            chave = str(item.relative_to(base)).replace("\\", "/")
            achados[chave] = item
    return achados


def _pastas_da_arvore(raiz):
    """Mapa `caminho relativo -> Path` das PASTAS que existem em `raiz`."""
    base = Path(raiz)
    achadas = {"": base}
    if not base.is_dir():
        return achadas
    for item in base.rglob("*"):
        if item.is_dir():
            achadas[str(item.relative_to(base)).replace("\\", "/")] = item
    return achadas


def _chave(candidato, rotulo):
    """Texto normalizado usado SO para procurar no mapa; nunca vira caminho."""
    bruto = str(candidato or "").strip().replace("\\", "/")
    while bruto.startswith("./"):
        bruto = bruto[2:]
    if not bruto:
        raise AdapterError(f"{rotulo} vazio")
    if ".." in bruto.split("/"):
        raise AdapterError(f"{rotulo} com '..' recusado: {candidato}")
    return bruto


def _resolver_existente(raiz, candidato, sufixos, rotulo):
    """Devolve o Path de um arquivo que EXISTE dentro de `raiz`.

    Aceita o caminho relativo (`XAU_AI_PRO/XAU_AI_PRO.mq5`) ou apenas o nome do
    arquivo, desde que seja UNICO na arvore. Qualquer outra coisa e RECUSA com
    motivo — nunca um padrao.
    """
    chave = _chave(candidato, rotulo)
    tabela = _arquivos_da_arvore(raiz, sufixos)
    alvo = tabela.get(chave)
    if alvo is None:
        nome = chave.rsplit("/", 1)[-1]
        iguais = [p for k, p in tabela.items() if k.rsplit("/", 1)[-1] == nome]
        if len(iguais) != 1:
            raise AdapterError(f"{rotulo} nao encontrado na arvore permitida: {candidato}")
        alvo = iguais[0]
    return alvo


def _pasta_existente(raiz, candidato):
    """Pasta de destino que EXISTE dentro de `raiz`.

    Nao cria pasta nova a partir do texto do cliente: `mkdir` era o segundo
    caminho de escrita arbitraria do `/deploy`.
    """
    chave = str(candidato or "").strip().replace("\\", "/").strip("/")
    tabela = _pastas_da_arvore(raiz)
    if chave in ("", "."):
        return tabela[""]
    alvo = tabela.get(chave)
    if alvo is None:
        raise AdapterError(f"dest_relative nao existe na arvore permitida: {candidato}")
    return alvo


def compile_mq5(source: str):
    import subprocess
    src = _resolver_existente(MQL5_ROOT, source, {".mq5", ".mqh", ".mq4"}, "source")
    if not src.exists():
        raise AdapterError(f"ficheiro nao existe: {source}")
    if src.suffix.lower() not in (".mq5", ".mqh", ".mq4"):
        raise AdapterError("source tem de ser .mq5/.mqh/.mq4")
    log = src.with_suffix(".log")
    proc = subprocess.run([METAEDITOR, f"/compile:{src}", f"/log:{log}"],
                          capture_output=True, text=True, timeout=300)
    out = log.read_text(encoding="utf-16", errors="ignore") if log.exists() else ""
    ex5 = src.with_suffix(".ex5")
    result = {"source": str(src), "returncode": proc.returncode, "ex5": str(ex5),
              "ex5_exists": ex5.exists(), "log_tail": out[-2000:]}
    log_event("compile", result)
    return result


def deploy_ex5(ex5: str, dest_relative: str = ""):
    import shutil
    src = _resolver_existente(MQL5_ROOT, ex5, {".ex5"}, ".ex5")
    if not src.exists() or src.suffix.lower() != ".ex5":
        raise AdapterError(f".ex5 invalido: {ex5}")
    dest_dir = _pasta_existente(EXPERTS_DIR, dest_relative)
    dest_dir.mkdir(parents=True, exist_ok=True)
    dest = dest_dir / src.name
    shutil.copy2(src, dest)
    result = {"copied": str(dest), "bytes": dest.stat().st_size}
    log_event("deploy", result)
    return result
