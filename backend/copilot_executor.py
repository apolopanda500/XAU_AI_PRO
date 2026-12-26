from __future__ import annotations

import re
from typing import Any

from backend import ai_inference, auto_engine


def interpretar_e_executar(
    comando: str,
    symbol: str = "",
    timeframe: str = "",
    confirm: bool = False,
    gw_module: Any = None,
) -> dict[str, Any]:
    """Roteador ativo EA + Copilot + IA (fail-closed, sem hardcode de simbolos)."""
    texto = (comando or "").strip()
    if not texto:
        return {"ok": False, "error": "comando vazio"}

    low = texto.lower()
    sym = (symbol or auto_engine.motor.simbolo or "").strip().upper()
    tf = (timeframe or auto_engine.motor.timeframe or "").strip().upper()

    # 1) Leitura de estado (somente leitura)
    if any(k in low for k in ("status", "estado", "resumo", "saude", "conta", "ea")):
        snap = auto_engine.motor.snapshot()
        modelos = [m.get("id") for m in ai_inference.listar_modelos() if m.get("publicable")]
        payload_mt5 = gw_module._payload() if gw_module and hasattr(gw_module, "_payload") else {}
        account = payload_mt5.get("account") if isinstance(payload_mt5, dict) else None
        positions = payload_mt5.get("positions") if isinstance(payload_mt5, dict) else []
        return {
            "ok": True,
            "intent": "STATUS_COMPLETO",
            "requires_confirmation": False,
            "ea_copilot_ia": {
                "motor_ativo": snap.get("ativo"),
                "simbolo_atual": snap.get("simbolo"),
                "timeframe_atual": snap.get("timeframe"),
                "modelos_publicaveis": modelos,
                "conta": account,
                "posicoes_abertas": len(positions or []),
            },
        }

    # 2) Analise IA ao vivo (somente leitura)
    if any(k in low for k in ("analis", "previs", "sinal", "mercado", "ia", "predict")):
        if not sym or not tf:
            return {
                "ok": False,
                "intent": "ANALISE_IA",
                "error": "selecione o ativo e o timeframe no grafico antes de pedir analise da IA",
            }
        if gw_module is None or not hasattr(gw_module, "_mt5_candles"):
            return {"ok": False, "error": "gateway indisponivel para leitura de candles"}
        from backend.symbol_aliases import para_corretora

        candles = gw_module._mt5_candles(para_corretora("mt5", sym), tf, 600)
        linhas = candles.get("candles") if isinstance(candles, dict) else []
        if not linhas:
            return {"ok": False, "error": f"sem candles reais para {sym} {tf}"}
        import pandas as pd

        df = pd.DataFrame(linhas).rename(columns={c: str(c).capitalize() for c in pd.DataFrame(linhas).columns})
        if "Time" in df.columns:
            df["Time"] = pd.to_datetime(df["Time"], unit="s", errors="coerce", utc=True)
            df = df.dropna(subset=["Time"]).sort_values("Time").set_index("Time", drop=False)
        inf = ai_inference.inferir(sym, df, tf).para_dict()
        return {"ok": True, "intent": "ANALISE_IA", "requires_confirmation": False, "analise": inf}

    # 3) Sugerir limites (somente leitura; aplicar e acao separada no fluxo existente)
    if any(k in low for k in ("limite", "risco", "suger", "configur")):
        if not sym or not tf:
            return {"ok": False, "error": "informe o ativo e timeframe ativos para calcular limites"}
        sug = auto_engine.sugerir_limites(
            sym, tf, auto_engine.motor.broker or "mt5", auto_engine.motor.market or "forex"
        )
        return {"ok": bool(sug.get("ok")), "intent": "SUGERIR_LIMITES", "requires_confirmation": False, "sugestao": sug}

    # 4) Parada de emergencia / desligar (mutacao: confirm obrigatorio)
    if any(k in low for k in ("emergencia", "emergency", "travar tudo", "parar tudo")) or re.search(r"\b(desligar|pausar|parar|stop)\b", low):
        if not confirm:
            return {
                "ok": False,
                "intent": "STOP_AUTO",
                "requires_confirmation": True,
                "message": "Confirme para pausar/desligar a operacao automatica.",
            }
        res = auto_engine.motor.desligar()
        return {"ok": bool(res.get("ok", True)), "intent": "STOP_AUTO", "executed": True, "resultado": res}

    # 5) Ligar (mutacao: confirm obrigatorio)
    if re.search(r"\b(ligar|ativar|iniciar|start)\b", low):
        if not confirm:
            return {
                "ok": False,
                "intent": "START_AUTO",
                "requires_confirmation": True,
                "message": f"Confirme para ligar o motor automatico em {sym or 'ativo atual'} {tf}.",
            }
        res = auto_engine.motor.ligar()
        return {"ok": bool(res.get("ok")), "intent": "START_AUTO", "executed": True, "resultado": res}

    return {
        "ok": False,
        "intent": "DESCONHECIDO",
        "error": "comando nao reconhecido; use: status, analisar mercado, sugerir limites, ligar/pausar auto ou emergencia",
    }
