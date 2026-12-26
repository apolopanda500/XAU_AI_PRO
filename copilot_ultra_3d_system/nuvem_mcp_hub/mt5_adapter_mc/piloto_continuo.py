r"""
PILOTO CONTINUO (o copiloto a trabalhar sozinho).

Corre o loop: a cada AUTO_POLL_SECONDS
  1. aprende (memoria artificial + IA)
  2. le o sinal de idle do aparelho
  3. se a tela estiver parada ha AUTO_IDLE_MINUTES -> decide e age na conta

Arranque (autorizado = conta demo):
  $env:MT5_ADAPTER_ARM = "1"
  .\.venv\Scripts\python.exe -m mt5_adapter.piloto_continuo
"""
from __future__ import annotations

import json
import signal
import sys
import time
from datetime import datetime
from pathlib import Path

from . import auto_operator, learning_loop, mt5_core

BASE = Path(__file__).resolve().parent
LOG = BASE / "logs" / "piloto_continuo.log"


def _log(msg: str) -> None:
    linha = f"{datetime.now().isoformat(timespec='seconds')} | {msg}"
    print(linha, flush=True)
    try:
        LOG.parent.mkdir(exist_ok=True)
        with open(LOG, "a", encoding="utf-8") as f:
            f.write(linha + "\n")
    except Exception:
        pass


PARAR = False


def _sinal(*_):
    global PARAR
    PARAR = True
    _log("pedido de paragem recebido")


def main() -> int:
    signal.signal(signal.SIGINT, _sinal)
    try:
        signal.signal(signal.SIGTERM, _sinal)
    except Exception:
        pass

    _log(f"PILITO CONT INUO | armed={mt5_core.ARMED} | max_lot={mt5_core.MAX_LOT} "
         f"| idle_min={auto_operator.IDLE_MINUTES} | poll={auto_operator.POLL_SECONDS}s")
    _log("regras: protege lucro (SL no break-even) | corta perda | abre pelo plano.json "
         "(so com tela parada) | kill-switch: STOP_MT5.txt")

    auto_operator.OPERADOR.start()
    ciclo = 0
    while not PARAR:
        ciclo += 1
        try:
            idle = auto_operator.ler_estado_idle()
            res = auto_operator.OPERADOR.run_once()
            _log(f"ciclo {ciclo} | idle={idle.get('idle_s', '?')}s "
                 f"| ocioso={idle.get('ok') and idle.get('idle_s', 0) >= auto_operator.IDLE_MINUTES * 60} "
                 f"| acao={res.get('acao')} "
                 f"{(json.dumps(res.get('acoes', res.get('motivo', '')), ensure_ascii=False)[:220])}")
        except Exception as e:
            _log(f"ciclo {ciclo} | ERRO: {e}")
        # espera interruptivel
        fim = time.time() + auto_operator.POLL_SECONDS
        while not PARAR and time.time() < fim:
            time.sleep(1)
    auto_operator.OPERADOR.stop()
    _log("PILITO CONT INUO parado")
    return 0


if __name__ == "__main__":
    sys.exit(main())
