# -*- coding: utf-8 -*-
"""Bateria de simulacao REAL do app XAU AI PRO.

Roda contra o gateway que estiver no ar (porta lida de XAU_GATEWAY_PORT ou
9027) e exercita o motor automatico de ponta a ponta em DEMO:

  1. /api/health (gateway vivo)
  2. /api/auto/sugerir-limites (IA estuda a serie)
  3. /api/auto/config (aplica os limites sugeridos)
  4. /api/auto/start (liga o motor)
  5. /api/auto/tick N vezes (ciclos reais: inferencia + risk_gate + intent_log)
  6. /api/auto/state (confirma ligado e contadores)
  7. /api/auto/stop (desliga)

Uso:
    python scripts/simulacao_real.py [--simbolo EURUSD] [--tf H1] [--ticks 3]

Nao liga ordem real: depende dos gates XAU_ENABLE_DEMO_ORDERS / XAU_ENABLE_REAL_ORDERS
estarem desligados por padrao (default do gateway). So exercita o ciclo.
"""
from __future__ import annotations

import argparse
import json
import os
import sys
import time
import urllib.request


def _porta() -> int:
    return int(os.getenv("XAU_GATEWAY_PORT", "9027") or "9027")


def _token() -> str:
    # O token de sessao (Tauri) prevalece; aqui lemos do env para CI/manual.
    return os.getenv("XAU_GATEWAY_TOKEN", "").strip()


def _req(metodo: str, caminho: str, corpo=None, timeout: int = 30):
    url = f"http://127.0.0.1:{_porta()}{caminho}"
    dados = None if corpo is None else json.dumps(corpo).encode("utf-8")
    req = urllib.request.Request(url, data=dados, method=metodo)
    req.add_header("Content-Type", "application/json")
    tok = _token()
    if tok:
        req.add_header("Authorization", f"Bearer {tok}")
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.status, json.loads(r.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        try:
            return e.code, json.loads(e.read().decode("utf-8"))
        except Exception:
            return e.code, {"error": str(e)}
    except Exception as exc:  # noqa: BLE001
        return 0, {"error": f"{type(exc).__name__}: {exc}"}


def _conexoes() -> list[dict]:
    """Lista as conexoes ativas no gateway."""
    st, d = _req("GET", "/api/connections")
    if st == 200 and d.get("ok"):
        return d.get("connections", [])
    return []


def _conta_id(args) -> str | None:
    """Retorna o account_id da primeira conexao ativa que casa com
    broker/market da simulacao. Necessario quando ha mais de uma conta
    ativa para o mesmo par."""
    # Mesma regra de `connection_store.resolve_connection`: conexao de sessao
    # MT5 serve todos os mercados (o `market` gravado e so rotulo); exchange
    # com API key continua exigindo o mercado exato. Sempre ATIVA.
    candidatas = []
    for c in _conexoes():
        if not c.get("active", True):
            continue
        if str(c.get("broker", "")).lower() != args.broker.lower():
            continue
        mesmo_mercado = str(c.get("market", "")).lower() == args.market.lower()
        if mesmo_mercado or str(c.get("credential_source", "")) == "session":
            candidatas.append(c)
    exata = next(
        (c for c in candidatas if str(c.get("market", "")).lower() == args.market.lower()),
        None,
    )
    escolhida = exata or (candidatas[0] if candidatas else None)
    return str(escolhida.get("id", "")).strip() if escolhida else None


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--simbolo", default="EURUSD")
    ap.add_argument("--tf", default="H1")
    ap.add_argument("--broker", default="mt5")
    ap.add_argument("--market", default="forex")
    ap.add_argument("--ticks", type=int, default=3)
    args = ap.parse_args()

    falhas = 0
    def passo(nome, ok, detalhe=""):
        nonlocal falhas
        marca = "OK " if ok else "FAIL"
        print(f"[{marca}] {nome}{(' - ' + detalhe) if detalhe else ''}")
        if not ok:
            falhas += 1

    # 1. health
    st, d = _req("GET", "/api/health")
    passo("health", st == 200 and bool(d.get("ok", True)), f"status={st}")

    # 2. sugerir limites (IA)
    st, d = _req("POST", "/api/auto/sugerir-limites", {
        "simbolo": args.simbolo, "timeframe": args.tf,
        "broker": args.broker, "market": args.market,
    })
    ok = st == 200 and d.get("ok") is True
    limites = d.get("limites") if ok else None
    passo("sugerir-limites", ok, f"status={st} conf={limites.get('confianca_minima') if limites else None}")

    # 3. selecionar a conta ativa para o broker/market (o motor exige
    # account_id quando ha mais de uma conta ativa para o mesmo par)
    conta_id = _conta_id(args)
    if conta_id:
        print(f"[INFO] conta selecionada: {conta_id}")

    # 3. aplicar limites (o payload de config aceita account_id)
    if ok:
        payload_config = {
            "simbolo": args.simbolo, "timeframe": args.tf,
            "broker": args.broker, "market": args.market,
            "limites": limites,
        }
        if conta_id:
            payload_config["account_id"] = conta_id
        st, d = _req("POST", "/api/auto/config", payload_config)
        passo("config", st == 200 and d.get("ok") is True, f"status={st}")

    # 4. ligar motor
    st, d = _req("POST", "/api/auto/start", {
        "simbolo": args.simbolo, "timeframe": args.tf,
        "broker": args.broker, "market": args.market,
    })
    passo("start", st == 200, f"status={st} {d.get('error','')}")

    # 5. ticks
    for i in range(args.ticks):
        st, d = _req("POST", "/api/auto/tick", {
            "simbolo": args.simbolo, "timeframe": args.tf,
            "broker": args.broker, "market": args.market,
        })
        passo(f"tick {i+1}", st == 200, f"status={st} {str(d)[:80]}")
        time.sleep(0.5)

    # 6. status
    st, d = _req("GET", "/api/auto/state")
    # `/api/auto/state` devolve o snapshot do motor: a chave e `ativo`, nao
    # `ligado` (nome do endpoint antigo /api/auto/status).
    ativo = d.get("ativo", d.get("ligado")) if isinstance(d, dict) else "?"
    passo("status", st == 200, f"status={st} ativo={ativo}")

    # 7. desligar
    st, d = _req("POST", "/api/auto/stop", {})
    passo("stop", st in (200, 204), f"status={st}")

    print(f"\nRESULTADO: {falhas} falha(s)")
    return 1 if falhas else 0


if __name__ == "__main__":
    sys.exit(main())
