"""
PILOTO AUTOMATICO (operador "sem tampa"): age sozinho quando a tela do
celular fica 10 minutos SEM toque humano.

O QUE ELE FAZ (tudo com limites duros, tudo registado):
  1. CORTA PERDA   : posicao com P&L abaixo do limite -> fecha.
  2. PROTEGE LUCRO : posicao com P&L acima do limite -> move o SL para o
                     break-even (+ passo), sem mexer no TP.
  3. ABRE NOVAS    : so com um PLANO explicito (plano.json) e teto de posicoes.

CONDICOES PARA ATUAR (todas tem de ser verdade):
  - ARMED: MT5_ADAPTER_ARM=1 ou "armed": true  (senao e' so dry_run)
  - tela ociosa >= AUTO_IDLE_MINUTES (padrao 10 min), lida do aparelho via ADB
  - kill-switch STOP_MT5.txt ausente
  - perda diaria dentro do teto (AUTO_MAX_DAILY_LOSS_USD)

O MASCOTE (Android) nunca envia ordem: ele apenas ASSUME a tela e comenta.
A execucao real e' feita aqui, no PC, atraves do terminal MT5.
"""
from __future__ import annotations

import json
import os
import subprocess
import threading
import time
from datetime import datetime, timedelta
from pathlib import Path

from . import learning_loop, mt5_core

BASE = Path(__file__).resolve().parent

# ---------------- configuracao (env) ----------------
IDLE_MINUTES = float(os.environ.get("AUTO_IDLE_MINUTES", "10"))
PROTECT_USD = float(os.environ.get("AUTO_PROTECT_USD", "5"))
CUT_LOSS_USD = float(os.environ.get("AUTO_CUT_LOSS_USD", "15"))
MAX_POSITIONS = int(os.environ.get("AUTO_MAX_POSITIONS", "3"))
MAX_DAILY_LOSS_USD = float(os.environ.get("AUTO_MAX_DAILY_LOSS_USD", "50"))
POLL_SECONDS = float(os.environ.get("AUTO_POLL_SECONDS", "60"))
BE_STEP_PCT = float(os.environ.get("AUTO_BE_STEP_PCT", "0.0005"))  # 0.05% do preco
ADB_SERIAL = os.environ.get("AUTO_ADB_SERIAL", os.environ.get("ANDROID_SERIAL", "R9XY1016R6V"))
IDLE_FILE = os.environ.get(
    "AUTO_IDLE_FILE",
    "/sdcard/Android/data/com.mascotecopilot/files/idle.txt",
)
PLANO_FILE = Path(os.environ.get("AUTO_PLAN_FILE", str(BASE / "plano.json")))
ADB = os.environ.get("ADB_BIN", "adb")

LOG_DIR = BASE / "logs"
LOG_DIR.mkdir(exist_ok=True)
LOG_FILE = LOG_DIR / "auto_operator.jsonl"


def _log(kind: str, payload: dict) -> None:
    evento = {"ts": datetime.now().isoformat(timespec="seconds"), "kind": kind, **payload}
    with open(LOG_FILE, "a", encoding="utf-8") as f:
        f.write(json.dumps(evento, ensure_ascii=False) + "\n")


# ---------------- leitura do idle (aparelho) ----------------
def ler_estado_idle() -> dict:
    """Le o sinal de idle escrito pelo mascote no aparelho (via ADB).

    Tenta primeiro /sdcard/Android/data/<pkg>/files/idle.txt; se falhar
    (scoped storage no Android 11+), cai para `run-as` (app debuggable).
    """
    caminhos = [
        ["shell", "cat", IDLE_FILE],
        ["shell", "run-as", "com.mascotecopilot", "cat",
         "files/idle.txt"],
        ["shell", "run-as", "com.mascotecopilot", "cat",
         "/data/data/com.mascotecopilot/files/idle.txt"],
    ]
    ultimo_erro = ""
    for caminho in caminhos:
        cmd = [ADB]
        if ADB_SERIAL:
            cmd += ["-s", ADB_SERIAL]
        cmd += caminho
        try:
            r = subprocess.run(cmd, capture_output=True, text=True, timeout=20,
                               encoding="utf-8", errors="replace")
        except Exception as e:
            ultimo_erro = str(e)
            continue
        if r.returncode != 0 or not r.stdout.strip():
            ultimo_erro = (r.stderr or "").strip()[:160]
            continue
        # conseguiu ler: segue para o parse
        r = type("R", (), {"stdout": r.stdout, "returncode": 0, "stderr": ""})()
        return _parsear_idle(r)
    # O texto de `stderr` e do erro do ADB fica SO no log: devolver isso na
    # resposta e a exposicao que py/stack-trace-exposure mede, e nada no repo
    # (backend ou frontend) consome esse campo.
    if ultimo_erro:
        _log("idle_erro", {"stderr": ultimo_erro})
    return {"ok": False, "motivo": "sem sinal do aparelho"}


def _parsear_idle(r) -> dict:
    try:
        dados = {}
        for linha in r.stdout.splitlines():
            if "=" in linha:
                k, v = linha.split("=", 1)
                dados[k.strip()] = v.strip()
        ultimo = int(dados.get("last_touch_ms", "0") or 0)
        if ultimo <= 0:
            return {"ok": False, "motivo": "sinal sem timestamp"}
        agora_ms = int(time.time() * 1000)
        return {
            "ok": True,
            "last_touch_ms": ultimo,
            "idle_s": max(0, (agora_ms - ultimo) // 1000),
            "ligado": dados.get("ligado", ""),
            "app": dados.get("app", ""),
            "objetivo": dados.get("objetivo", ""),
        }
    except Exception as e:
        _log("idle_erro", {"erro": str(e)})
        return {"ok": False, "motivo": "adb falhou (detalhe no log)"}


# ---------------- plano (entradas novas) ----------------
def ler_plano() -> dict:
    try:
        if PLANO_FILE.exists():
            return json.loads(PLANO_FILE.read_text(encoding="utf-8"))
    except Exception as e:
        _log("plano_erro", {"erro": str(e)})
    return {}


def perda_do_dia() -> float:
    """Soma do resultado fechado hoje (deals de hoje)."""
    try:
        inicio = datetime.now().replace(hour=0, minute=0, second=0, microsecond=0)
        deals = mt5_core.history_deals(inicio, datetime.now()) or []
        return float(sum(float(d.get("profit", 0) or 0) for d in deals))
    except Exception:
        return 0.0


# ---------------- o piloto ----------------
class AutoOperator:
    def __init__(self):
        self._thread = None
        self._stop = threading.Event()
        self._lock = threading.Lock()
        self.ativo = False
        self.ultimo_resultado = {}
        self.ultimo_tick = 0.0
        self.total_acoes = 0

    # ---------- API ----------
    def status(self) -> dict:
        idle = ler_estado_idle()
        return {
            "ativo": self.ativo,
            "armed": mt5_core.ARMED,
            "stop_switch": mt5_core.STOP_FILE.exists(),
            "idle_minutes": IDLE_MINUTES,
            "idle": idle,
            "ocioso": idle.get("ok") and idle.get("idle_s", 0) >= IDLE_MINUTES * 60,
            "protecao_usd": PROTECT_USD,
            "corte_perda_usd": CUT_LOSS_USD,
            "max_posicoes": MAX_POSITIONS,
            "max_perda_dia_usd": MAX_DAILY_LOSS_USD,
            "total_acoes": self.total_acoes,
            "ultimo_tick": self.ultimo_tick,
            "ultimo_resultado": self.ultimo_resultado,
        }

    def start(self) -> dict:
        with self._lock:
            if self.ativo:
                return {"ok": True, "msg": "piloto ja estava ligado"}
            self._stop.clear()
            self.ativo = True
            self._thread = threading.Thread(target=self._loop, daemon=True, name="auto-operator")
            self._thread.start()
        _log("start", {"idle_minutes": IDLE_MINUTES})
        return {"ok": True, "msg": "piloto automatico ligado"}

    def stop(self) -> dict:
        with self._lock:
            self.ativo = False
            self._stop.set()
        _log("stop", {})
        return {"ok": True, "msg": "piloto automatico desligado"}

    # ---------- laco ----------
    def _loop(self) -> None:
        while not self._stop.is_set():
            try:
                # 1) aprende (sempre, mesmo com o humano ativo)
                try:
                    learning_loop.ciclo()
                except Exception as e:
                    _log("erro_aprendizado", {"erro": str(e)})
                # 2) age (so quando a tela esta parada)
                self.run_once()
            except Exception as e:
                _log("erro", {"erro": str(e)})
            self._stop.wait(POLL_SECONDS)

    # ---------- um ciclo de decisao ----------
    def run_once(self, armed: bool | None = None) -> dict:
        agora = time.time()
        self.ultimo_tick = agora
        idle = ler_estado_idle()
        if not idle.get("ok"):
            res = {"acao": "standby", "motivo": idle.get("motivo", "sem sinal")}
            self.ultimo_resultado = res
            return res
        ocioso = idle.get("idle_s", 0)
        if ocioso < IDLE_MINUTES * 60:
            res = {"acao": "standby", "motivo": "humano ativo",
                   "idle_s": ocioso, "espera_s": int(IDLE_MINUTES * 60 - ocioso)}
            self.ultimo_resultado = res
            return res
        if mt5_core.STOP_FILE.exists():
            res = {"acao": "standby", "motivo": "kill-switch ativo"}
            self.ultimo_resultado = res
            return res
        if armed is None:
            armed = mt5_core.ARMED
        acoes = self._decidir(armed)
        res = {"acao": "atuou", "idle_s": ocioso, "armado": bool(armed), "acoes": acoes}
        self.ultimo_resultado = res
        if acoes:
            self.total_acoes += len(acoes)
        _log("tick", res)
        return res

    # ---------- limites (a IA pode ajustar) ----------
    def _limites(self) -> tuple:
        """(protecao_usd, corte_perda_usd) - vindos da memoria/IA quando existem."""
        aj = {}
        try:
            aj = learning_loop.ler_ajustes() or {}
        except Exception:
            aj = {}
        prot = float(aj.get("protecao_usd", PROTECT_USD) or PROTECT_USD)
        corte = float(aj.get("corte_perda_usd", CUT_LOSS_USD) or CUT_LOSS_USD)
        return prot, corte

    # ---------- as regras ----------
    def _decidir(self, armed: bool) -> list:
        acoes = []
        protecao_usd, corte_perda_usd = self._limites()
        try:
            posicoes = mt5_core.positions() or []
        except Exception as e:
            _log("decidir_erro", {"erro": str(e)})
            return [{"tipo": "erro", "erro": "falha ao ler posicoes (detalhe no log)"}]

        # 1) cortar perda
        for p in posicoes:
            lucro = float(p.get("profit", 0) or 0)
            if lucro <= -corte_perda_usd:
                try:
                    r = mt5_core.position_close(int(p["ticket"]), comment="auto cut loss",
                                                armed=armed)
                    acoes.append({"tipo": "fecha_perda", "ticket": p["ticket"],
                                   "symbol": p["symbol"], "profit": lucro, "r": r})
                except Exception as e:
                    _log("acao_erro", {"erro": str(e), "ticket": p.get("ticket")})
                    acoes.append({"tipo": "erro", "ticket": p.get("ticket"), "erro": "falha na acao (detalhe no log)"})

        # 2) proteger lucro (SL no break-even)
        for p in posicoes:
            lucro = float(p.get("profit", 0) or 0)
            if lucro < protecao_usd:
                continue
            entrada = float(p.get("price_open", 0) or 0)
            if entrada <= 0:
                continue
            passo = abs(entrada) * BE_STEP_PCT
            compra = int(p.get("type", 0)) == 0
            novo_sl = round(entrada + passo if compra else entrada - passo, 5)
            sl_atual = float(p.get("sl", 0) or 0)
            melhor = (sl_atual == 0) or (compra and sl_atual < novo_sl) or (not compra and sl_atual > novo_sl)
            if not melhor:
                continue
            try:
                r = mt5_core.position_modify(int(p["ticket"]), sl=novo_sl, tp=None, armed=armed)
                acoes.append({"tipo": "protege_lucro",
                               "ticket": p["ticket"], "symbol": p["symbol"],
                               "profit": lucro, "sl_novo": novo_sl, "r": r})
            except Exception as e:
                _log("acao_erro", {"erro": str(e), "ticket": p.get("ticket")})
                acoes.append({"tipo": "erro", "ticket": p.get("ticket"), "erro": "falha na acao (detalhe no log)"})

        # 3) abrir novas (so com plano explicito e teto de posicoes)
        perda_dia = perda_do_dia()
        if perda_dia <= -MAX_DAILY_LOSS_USD:
            acoes.append({"tipo": "bloqueado", "motivo": "perda diaria no teto",
                          "perda_dia": perda_dia})
            return acoes
        plano = ler_plano()
        entradas = plano.get("abrir", []) if isinstance(plano, dict) else []
        teto = int(plano.get("max_posicoes", MAX_POSITIONS) or MAX_POSITIONS)
        # o teto conta SO as posicoes do copilot (as do EA nao contam)
        meus = [p for p in posicoes
                if (p.get("comment") or "").strip().lower().startswith("copilot")]
        total_max = int(os.environ.get("AUTO_MAX_TOTAL_POSICOES", "12"))
        if entradas and len(meus) < min(teto, MAX_POSITIONS) and len(posicoes) < total_max:
            e = entradas[0]
            try:
                volume = min(float(e.get("volume", 0.01)), mt5_core.MAX_LOT)
                r = mt5_core.order_send(
                    e["symbol"], e["side"], volume,
                    sl=e.get("sl"), tp=e.get("tp"),
                    comment=str(e.get("comment", "auto plan"))[:31], armed=armed)
                acoes.append({"tipo": "abre", "symbol": e["symbol"], "side": e["side"],
                               "volume": volume, "r": r})
            except Exception as ex:
                _log("abrir_erro", {"erro": str(ex),
                                    "symbol": e.get("symbol")})
                acoes.append({"tipo": "erro",
                              "erro": "falha ao abrir (detalhe no log)"})
        return acoes


# instancia partilhada (REST/MCP)
OPERADOR = AutoOperator()
