"""
LOOP DE MELHORIA CONTINUA DO COPILOT (o "aprende a cada ciclo").

CICLO (roda sozinho; pode ser chamado on-demand pelo REST/MCP):

  1. LE      -> conta, posicoes, deals (30 dias), ticks
  2. APRENDE -> desempenho por setup (vitorias, derrotas, P&L, win rate, confianca)
  3. GRAVA   -> memoria artificial (JSONL append) + perfil de setups + resumo
  4. IA      -> o Gemini (chave do PC) analisa e propoe ajustes
  5. CORRIGE -> aplica o que e SEGURO (proteger lucro, cortar perda, escolher setup)
  6. CICLA   -> repete; cada ciclo grava mais contexto e apaga o que e obsoleto

A memoria e' artificial de verdade: fica em disco (JSONL), e uma copia
compactada vai para a memoria da equipe do EA (mesma pasta do MCP "memory").
"""
from __future__ import annotations

import json
import os
import shutil
import time
from datetime import datetime, timedelta
from pathlib import Path

from . import ai_brain, mt5_core

import logging

log = logging.getLogger("copilot.learning")

BASE = Path(__file__).resolve().parent
MEMORY_FILE = Path(os.environ.get("AUTO_MEMORY_FILE", str(BASE / "memory.jsonl")))
PERFIL_FILE = Path(os.environ.get("AUTO_PERFIL_FILE", str(BASE / "perfil_setups.json")))
RESUMO_FILE = Path(os.environ.get("AUTO_RESUMO_FILE", str(BASE / "resumo_memoria.json")))
AJUSTES_FILE = Path(os.environ.get("AUTO_AJUSTES_FILE", str(BASE / "ajustes.json")))
TEAM_MEMORY = Path(os.environ.get(
    "AUTO_TEAM_MEMORY",
    r"C:\Users\Micro\AppData\Roaming\MetaQuotes\Terminal\D0E8209F77C8CF37AD8BF550E51FF075"
    r"\MQL5\Experts\XAU_AI_PRO\EQUIPE\_SYNC\memory.jsonl",
))
MAX_LINHAS = int(os.environ.get("AUTO_MEMORY_MAX", "3000"))
JANELA_DEALS_DIAS = int(os.environ.get("AUTO_DEALS_DIAS", "30"))


# ---------------- memoria ----------------
def guardar(tipo: str, dados: dict) -> None:
    """Grava uma entrada na memoria artificial (JSONL)."""
    entrada = {
        "ts": datetime.now().isoformat(timespec="seconds"),
        "tipo": tipo,
        **dados,
    }
    try:
        with open(MEMORY_FILE, "a", encoding="utf-8") as f:
            f.write(json.dumps(entrada, ensure_ascii=False) + "\n")
    except Exception:
        return
    # copia compacta para a memoria da equipe (o MCP "memory" le essa)
    try:
        if TEAM_MEMORY.exists():
            resumo = {
                "ts": entrada["ts"],
                "tipo": "copilot_loop",
                "resumo": dados.get("resumo", dados.get("comentario", ""))[:300],
                "ciclos": dados.get("ciclo"),
                "pnl_dia": dados.get("pnl_dia"),
            }
            with open(TEAM_MEMORY, "a", encoding="utf-8") as f:
                f.write(json.dumps(resumo, ensure_ascii=False) + "\n")
    except Exception:
        pass
    compactar()


def compactar() -> int:
    """Apaga o que e obsoleto: mantem as ultimas MAX_LINHAS + um resumo."""
    try:
        if not MEMORY_FILE.exists():
            return 0
        linhas = MEMORY_FILE.read_text(encoding="utf-8", errors="replace").splitlines()
        if len(linhas) <= MAX_LINHAS:
            return len(linhas)
        manter = linhas[-MAX_LINHAS:]
        apagadas = len(linhas) - len(manter)
        backup = MEMORY_FILE.with_suffix(".jsonl.bak")
        shutil.copy2(MEMORY_FILE, backup)
        with open(MEMORY_FILE, "w", encoding="utf-8") as f:
            f.write("\n".join(manter) + "\n")
        resumo = {
            "ts": datetime.now().isoformat(timespec="seconds"),
            "total_apagadas": apagadas,
            "total_mantidas": len(manter),
        }
        RESUMO_FILE.write_text(json.dumps(resumo, indent=2, ensure_ascii=False), encoding="utf-8")
        return len(manter)
    except Exception:
        return 0


def ler_memoria(limite: int = 20) -> list:
    try:
        linhas = MEMORY_FILE.read_text(encoding="utf-8", errors="replace").splitlines()
        saida = []
        for l in linhas[-limite:]:
            try:
                saida.append(json.loads(l))
            except Exception:
                continue
        return saida
    except Exception:
        return []


# ---------------- perfil dos setups (aprender) ----------------
def ler_perfil() -> dict:
    try:
        if PERFIL_FILE.exists():
            return json.loads(PERFIL_FILE.read_text(encoding="utf-8"))
    except Exception:
        pass
    return {"setups": {}, "ciclos": 0, "atualizado": ""}


def guardar_perfil(perfil: dict) -> None:
    perfil["atualizado"] = datetime.now().isoformat(timespec="seconds")
    PERFIL_FILE.write_text(json.dumps(perfil, indent=2, ensure_ascii=False), encoding="utf-8")


# ---------------- ajustes (o que a IA mandou mudar) ----------------
def ler_ajustes() -> dict:
    try:
        if AJUSTES_FILE.exists():
            return json.loads(AJUSTES_FILE.read_text(encoding="utf-8"))
    except Exception:
        pass
    return {}


def guardar_ajustes(aj: dict) -> None:
    AJUSTES_FILE.write_text(json.dumps(aj, indent=2, ensure_ascii=False), encoding="utf-8")


# ---------------- aprendizado ----------------
def aprender_com_deals(deals: list) -> dict:
    """Estatisticas por setup (simbolo + comentario do EA)."""
    perfil = ler_perfil()
    setups = perfil.setdefault("setups", {})
    hoje = datetime.now().date().isoformat()
    for d in deals:
        simbolo = d.get("symbol", "?")
        comentario = (d.get("comment") or "").strip() or "manual"
        entrada = int(d.get("entry", 0) or 0)  # 0=in, 1=out
        lucro = float(d.get("profit", 0) or 0)
        chave = f"{simbolo}:{comentario}"
        s = setups.setdefault(chave, {
            "vitorias": 0, "derrotas": 0, "pnl": 0.0, "fechados": 0,
            "ultimo": "", "horas": [], "confianca": 0.5,
        })
        if entrada == 1:  # fechamento
            s["fechados"] += 1
            s["pnl"] = round(s["pnl"] + lucro, 2)
            if lucro > 0:
                s["vitorias"] += 1
            elif lucro < 0:
                s["derrotas"] += 1
            s["ultimo"] = d.get("time", "")
            try:
                h = datetime.fromtimestamp(int(d.get("time", 0))).hour
                s["horas"].append(h)
                if len(s["horas"]) > 60:
                    s["horas"] = s["horas"][-60:]
            except Exception:
                pass
    # confianca = win rate com_amostra_minima (nao inventa numero)
    for chave, s in setups.items():
        total = s["vitorias"] + s["derrotas"]
        if total >= 3:
            s["confianca"] = round(s["vitorias"] / total, 3)
        s["horas"] = s["horas"][-60:]
    guardar_perfil(perfil)
    return perfil


def resumo_perfil(perfil: dict, top: int = 5) -> list:
    linhas = []
    for chave, s in perfil.get("setups", {}).items():
        if s.get("fechados", 0) <= 0:
            continue
        linhas.append({
            "setup": chave,
            "vitorias": s.get("vitorias", 0),
            "derrotas": s.get("derrotas", 0),
            "pnl": s.get("pnl", 0.0),
            "confianca": s.get("confianca", 0.5),
        })
    linhas.sort(key=lambda x: x["pnl"], reverse=True)
    return linhas[:top]


# ---------------- o ciclo ----------------
def ciclo(usar_ia: bool = True, armed: bool | None = None) -> dict:
    """Um ciclo completo de melhoria. Devolve o relatorio do ciclo."""
    t0 = time.time()
    ciclo_n = ler_perfil().get("ciclos", 0) + 1
    relatorio: dict = {"ciclo": ciclo_n, "ts": datetime.now().isoformat(timespec="seconds")}

    # 1. LE
    conta, posicoes, deals = {}, [], []
    try:
        conta = mt5_core.account() or {}
    except Exception as e:
        log.warning("ciclo: falha ao ler a conta", exc_info=True)
        relatorio["erro_conta"] = "falha ao ler a conta (detalhe no log)"
    try:
        posicoes = mt5_core.positions() or []
    except Exception as e:
        log.warning("ciclo: falha ao ler as posicoes", exc_info=True)
        relatorio["erro_posicoes"] = "falha ao ler as posicoes (detalhe no log)"
    try:
        desde = datetime.now() - timedelta(days=JANELA_DEALS_DIAS)
        deals = mt5_core.history_deals(desde, datetime.now()) or []
    except Exception as e:
        log.warning("ciclo: falha ao ler os deals", exc_info=True)
        relatorio["erro_deals"] = "falha ao ler os deals (detalhe no log)"

    pnl_dia = sum(float(d.get("profit", 0) or 0) for d in deals
                   if _hoje(d.get("time")))
    relatorio.update({
        "balance": conta.get("balance"),
        "equity": conta.get("equity"),
        "pnl_dia": round(pnl_dia, 2),
        "posicoes": len(posicoes),
        "deals_janela": len(deals),
    })

    # 2. APRENDE
    perfil = aprender_com_deals(deals) if deals else ler_perfil()
    perfil["ciclos"] = ciclo_n
    guardar_perfil(perfil)
    top = resumo_perfil(perfil)
    relatorio["melhores_setups"] = top
    relatorio["pior_setup"] = top[-1] if top else None

    # 3. GRAVA (memoria artificial)
    guardar("ciclo", {
        "ciclo": ciclo_n,
        "pnl_dia": relatorio["pnl_dia"],
        "posicoes": len(posicoes),
        "resumo": f"ciclo {ciclo_n}: pnl_dia={relatorio['pnl_dia']} pos={len(posicoes)} "
                  f"top={top[0]['setup'] if top else '-'}",
    })

    # 4. IA (real)
    if usar_ia and ai_brain.tem_chave():
        contexto = json.dumps({
            "conta": {k: conta.get(k) for k in ("balance", "equity", "profit", "margin_free")},
            "pnl_dia": relatorio["pnl_dia"],
            "posicoes": [{k: p.get(k) for k in ("symbol", "type", "volume", "price_open",
                                                "price_current", "sl", "tp", "profit")}
                         for p in posicoes],
            "setups": top,
            "ajustes_atuais": ler_ajustes(),
        }, ensure_ascii=False)
        resposta = ai_brain.perguntar(
            "Voce e o copiloto de trading do MASCOTE. Analisa o estado e responde com JSON: "
            "'comentario' (1 frase, em portugues, sem{j}chave'), 'protecao_usd' (proteger lucro a partir de), "
            "'corte_perda_usd' (fechar abaixo de), 'setup_preferido' (simbolo) e 'acao' "
            "(manter|proteger|cortar|abrir). Se nao souber, usa 'manter' e valores iguais aos atuais.",
            contexto, quer_json=True)
        relatorio["ia"] = {"ok": resposta["ok"], "erro": resposta["erro"]}
        if resposta["ok"]:
            j = resposta.get("json") or {}
            if j:
                relatorio["ia"]["comentario"] = str(j.get("comentario", ""))[:300]
                relatorio["ia"]["proposta"] = j
                # 5. CORRIGE (so o que for seguro)
                ajustes = ler_ajustes()
                for campo, piso, teto in (("protecao_usd", 1.0, 500.0),
                                          ("corte_perda_usd", 1.0, 500.0)):
                    v = j.get(campo)
                    if isinstance(v, (int, float)) and piso <= float(v) <= teto:
                        ajustes[campo] = float(v)
                if isinstance(j.get("setup_preferido"), str) and j["setup_preferido"].strip():
                    ajustes["setup_preferido"] = j["setup_preferido"].strip().upper()
                ajustes["comentario"] = str(j.get("comentario", ""))[:300]
                ajustes["ciclo"] = ciclo_n
                ajustes["ts"] = datetime.now().isoformat(timespec="seconds")
                guardar_ajustes(ajustes)
                relatorio["ajustes_aplicados"] = ajustes
                guardar("ia", {"ciclo": ciclo_n,
                               "resumo": ajustes.get("comentario", ""),
                               "ajustes": ajustes})
    elif usar_ia:
        relatorio["ia"] = {"ok": False, "erro": "sem chave no PC (offline)"}

    relatorio["duracao_ms"] = int((time.time() - t0) * 1000)
    return relatorio


def _hoje(ts) -> bool:
    try:
        return datetime.fromtimestamp(int(ts)).date() == datetime.now().date()
    except Exception:
        return False


def status() -> dict:
    perfil = ler_perfil()
    return {
        "ciclos": perfil.get("ciclos", 0),
        "memoria": str(MEMORY_FILE),
        "memoria_linhas": len(ler_memoria(10_000)),
        "perfil": str(PERFIL_FILE),
        "ajustes": ler_ajustes(),
        "top_setups": resumo_perfil(perfil),
        "ultimas": ler_memoria(8),
        "ia_disponivel": ai_brain.tem_chave(),
    }
