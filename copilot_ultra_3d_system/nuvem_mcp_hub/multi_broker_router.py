"""
============================================================================
PROJETO: Copilot Ultra 3D System (Roteador Universal Multi-Corretora)
DESENVOLVEDOR & AUTOR: Henrique De Carvalho
CONTATO / WHATSAPP: +55 (21) 98315-8911
E-MAIL: rickjax123@gmail.com
PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
============================================================================
"""
import os
import uuid

try:
    import ccxt
    _CCXT_AVAILABLE = True
except ImportError:
    ccxt = None
    _CCXT_AVAILABLE = False

import requests


def obter_exchange_ccxt(nome_corretora: str):
    """Cria instancia CCXT dinamicamente se as chaves existirem."""
    if not _CCXT_AVAILABLE:
        return None
    nome = (nome_corretora or "").upper().strip()
    api_key = os.getenv(f"{nome}_API_KEY", "")
    secret = os.getenv(f"{nome}_API_SECRET", "")
    if not api_key or not secret:
        return None
    exchange_class = getattr(ccxt, nome.lower(), None)
    if not exchange_class:
        return None
    return exchange_class({
        "apiKey": api_key,
        "secret": secret,
        "enableRateLimit": True,
        "options": {"defaultType": "future"},
    })


def rotear_ordem_multi_corretora(
    corretora: str,
    acao: str,
    ativo: str,
    volume: float,
    sl_pontos: int = 0,
    tp_pontos: int = 0,
    fila_mt5_ref: list | None = None,
) -> str:
    """Roteia ordem para MT5/B3/Forex, CCXT cripto ou Alpaca (EUA) ou Webhook."""
    broker = (corretora or "").upper().strip()
    side = (acao or "").upper().strip()
    symbol = (ativo or "").upper().strip()

    # 1) MT5 / MT4 (B3, Forex, MetaTrader)
    if broker in ("MT5", "XP", "BTG", "CLEAR", "GENIAL", "RICO", "MODAL", "TERRA",
                  "ICMARKETS", "EXNESS", "XM", "HFM", "PEPPERSTONE"):
        if fila_mt5_ref is None:
            return "Erro interno: fila MT5 nao vinculada."
        ordem = {
            "id": str(uuid.uuid4()),
            "corretora": broker,
            "acao": side,
            "ativo": symbol,
            "volume": volume,
            "sl_pontos": sl_pontos,
            "tp_pontos": tp_pontos,
        }
        fila_mt5_ref.append(ordem)
        return f"[{broker}/MT5] Ordem enfileirada: {side} {volume} {symbol}"

    # 2) Cripto via CCXT (Binance, Bybit, OKX, KuCoin, Gate.io, Bitget, Kraken)
    if broker in ("BINANCE", "BYBIT", "OKX", "KUCOIN", "GATEIO", "BITGET", "KRAKEN"):
        exchange = obter_exchange_ccxt(broker)
        if not exchange:
            return f"Configure {broker}_API_KEY e {broker}_API_SECRET nas variaveis da nuvem."
        try:
            par = symbol if "/" in symbol else symbol.replace("USDT", "/USDT")
            if side == "CLOSE_ALL":
                exchange.cancel_all_orders(par)
                return f"[{broker}] Ordens canceladas em {par}."
            ordem = exchange.create_market_order(
                symbol=par,
                side="buy" if side == "BUY" else "sell",
                amount=volume,
            )
            return f"[{broker}] Ordem executada. ID={ordem.get('id')}"
        except Exception as e:
            return f"Erro {broker}: {str(e)[:200]}"

    # 3) Acoes/ETFs EUA via Alpaca
    if broker == "ALPACA":
        key = os.getenv("ALPACA_API_KEY", "")
        secret = os.getenv("ALPACA_API_SECRET", "")
        base = os.getenv("ALPACA_BASE_URL", "https://paper-api.alpaca.markets")
        if not key or not secret:
            return "Configure ALPACA_API_KEY e ALPACA_API_SECRET na nuvem."
        try:
            resp = requests.post(
                f"{base}/v2/orders",
                headers={"APCA-API-KEY-ID": key, "APCA-API-SECRET-KEY": secret},
                json={"symbol": symbol, "qty": str(volume),
                      "side": "buy" if side == "BUY" else "sell",
                      "type": "market", "time_in_force": "gtc"},
                timeout=8,
            )
            return f"[ALPACA] HTTP {resp.status_code}: {resp.text[:200]}"
        except Exception as e:
            return f"Erro ALPACA: {str(e)[:200]}"

    # 4) Webhook universal (Profit, Tryd, qualquer corretora sem API)
    webhook = os.getenv("CUSTOM_BROKER_WEBHOOK_URL", "")
    if webhook:
        try:
            resp = requests.post(webhook, json={
                "corretora": broker, "acao": side, "ativo": symbol,
                "volume": volume, "sl": sl_pontos, "tp": tp_pontos,
            }, timeout=8)
            return f"[WEBHOOK/{broker}] Disparado (HTTP {resp.status_code})"
        except Exception as e:
            return f"Erro webhook: {str(e)[:200]}"

    return f"Corretora '{broker}' nao configurada. Adicione as chaves ou CUSTOM_BROKER_WEBHOOK_URL."


def fechar_todas_corretoras_emergencia(fila_mt5_ref: list | None = None) -> str:
    """Fechamento de emergencia em TODAS as corretoras configuradas.

    Chamada pelo /emergency/kill quando o usuario pressiona Volume(-) 3x ou aciona o Kill-Switch.
    Fila MT5: insere CLOSE_ALL. CCXT: cancela ordens. Alpaca: FECHA posicoes abertas. Webhook: dispara close.
    """
    resultados = []

    # 1) MT5: insere CLOSE_ALL na fila para o EA fechar tudo
    if fila_mt5_ref is not None:
        fila_mt5_ref.append({
            "id": str(uuid.uuid4()),
            "corretora": "ALL",
            "acao": "CLOSE_ALL",
            "ativo": "ALL",
            "volume": 0,
            "sl_pontos": 0,
            "tp_pontos": 0,
        })
        resultados.append("[MT5] CLOSE_ALL enfileirado")

    # 2) CCXT: cancela todas as ordens em todas as cripto configuradas
    for broker in ("BINANCE", "BYBIT", "OKX", "KUCOIN", "GATEIO", "BITGET", "KRAKEN"):
        exchange = obter_exchange_ccxt(broker)
        if not exchange:
            continue
        try:
            exchange.cancel_all_orders()
            resultados.append(f"[{broker}] Ordens canceladas")
        except Exception as e:
            resultados.append(f"[{broker}] Falha ao cancelar: {str(e)[:80]}")

    # 3) Alpaca: fecha todas as posicoes abertas
    alpaca_key = os.getenv("ALPACA_API_KEY", "")
    alpaca_sec = os.getenv("ALPACA_API_SECRET", "")
    alpaca_base = os.getenv("ALPACA_BASE_URL", "https://paper-api.alpaca.markets")
    if alpaca_key and alpaca_sec:
        try:
            resp = requests.delete(
                f"{alpaca_base}/v2/positions",
                headers={"APCA-API-KEY-ID": alpaca_key, "APCA-API-SECRET-KEY": alpaca_sec},
                timeout=8,
            )
            resultados.append(f"[ALPACA] Posicoes fechadas (HTTP {resp.status_code})")
        except Exception as e:
            resultados.append(f"[ALPACA] Falha: {str(e)[:80]}")

    # 4) Webhook universal: envia acao CLOSE_ALL
    webhook = os.getenv("CUSTOM_BROKER_WEBHOOK_URL", "")
    if webhook:
        try:
            resp = requests.post(webhook, json={
                "corretora": "ALL", "acao": "CLOSE_ALL", "ativo": "ALL",
                "volume": 0, "sl": 0, "tp": 0,
            }, timeout=8)
            resultados.append(f"[WEBHOOK] CLOSE_ALL disparado (HTTP {resp.status_code})")
        except Exception as e:
            resultados.append(f"[WEBHOOK] Falha: {str(e)[:80]}")

    return " | ".join(resultados) if resultados else "Nenhuma corretora configurada."
