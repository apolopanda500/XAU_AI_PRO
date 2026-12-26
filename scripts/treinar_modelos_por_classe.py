#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Treina os modelos MULTI por classe a partir do Market Watch do MT5.

O QUE ESTE SCRIPT FAZ
=====================
Le os simbolos que a CORRETORA publica no terminal (`mt5.symbols_get()`), separa
cada um pela HIERARQUIA de `path` (ver `backend/asset_registry.py`) e treina um
unico modelo MULTI por classe — `MULTI_METALS`, `MULTI_CRYPTO`, `MULTI_FIAT` e
`MULTI_INDICES` — com as features estacionarias de
`Python/ai/features_estacionarias.py` (`25F-est-v1`, 22 features).

Zero hardcode: nenhum simbolo, corretora, timeframe ou preco fixo e presumido.
Os simbolos vem do Market Watch; se nao houver simbolo visivel da classe, o
script usa os simbolos validos da classe no catalogo da corretora (ex.: indices
que a conta somente lista como ocultos). `--max-symbols` limita por classe e
`0` significa todos.

GOVERNANCA
==========
- Validacao walk-forward cronologica com 5 folds e purga de 10 barras
  (`train_v2.edge_consistente` exige folds positivos e edge medio >= `--min-edge`,
  padrao 0.02);
- Modelo reprovado NAO sobrescreve o `.meta.json` publicado: vai para
  `<NOME>.meta.reprovado.json`;
- Modelo aprovado e gravado de forma atomica (`*.tmp` + replace), com
  `model_sha256` conferido pela inferencia (`Python/integridade_modelo.py`);
- Nao envia ordem, nao movimenta dinheiro; `live_execution`, `withdrawals_enabled`
  e `transfers_enabled` sao sempre `False`.

USO
===
    .\\.venv\\Scripts\\python.exe scripts\\treinar_modelos_por_classe.py
    .\\.venv\\Scripts\\python.exe scripts\\treinar_modelos_por_classe.py --classes METALS CRYPTO --bars 3000
"""
from __future__ import annotations

import argparse
import gc
import json
import os
import sys
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import numpy as np
import pandas as pd

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT))
sys.path.insert(0, str(ROOT / "Python"))

from Python.ai import train_v2 as t  # noqa: E402
from Python.ai.features_estacionarias import (  # noqa: E402
    FEATURES_ESTACIONARIAS,
    FEATURE_VERSION_ESTACIONARIA,
    construir_features_estacionarias,
    feature_hash_estacionaria,
)
from Python.integridade_modelo import registrar as registrar_hash  # noqa: E402
from backend.asset_classes import (  # noqa: E402
    CLASSES_COM_DADO,
    CLASSES_SEM_DADO,
    classe_de,
    nome_do_modelo_multi,
    simbolo_valido,
)
from backend.asset_registry import _asset_class  # noqa: E402

#: Classes MULTI treinadas por este script, na ordem canonica. `INDICES` esta
#: em `CLASSES_SEM_DADO` (contrato de `test_governanca_multi`): nao pode gerar
#: artefato publicavel.
CLASSES: tuple[str, ...] = tuple(CLASSES_COM_DADO)

#: Classe da HIERARQUIA da corretora (`backend.asset_registry`) -> classe MULTI.
CLASSE_POR_ASSET_CLASS: dict[str, str] = {
    "metal": "METALS",
    "crypto": "CRYPTO",
    "forex": "FIAT",
    "index": "INDICES",
}

TIMEFRAMES_PADRAO: tuple[str, ...] = ("M5", "M15", "H1", "H4")

MIN_AMOSTRAS = 800
MIN_BARRAS = 200
PURGA = 10
MIN_EDGE_PADRAO = 0.02
MAX_TENTATIVAS_BARRAS: tuple[int, ...] = (3000, 1000, 600, 300)


def classes_do_asset_class(asset_class: str, simbolo: str) -> str:
    """Classe MULTI do simbolo, lida da hierarquia; tabela do projeto e reserva.

    `asset_class` vem de `asset_registry._asset_class`, que usa o `path` da
    corretora. A tabela de `asset_classes.classe_de` so entra quando a
    hierarquia nao classificou em nenhuma das quatro classes MULTI. Nome de
    simbolo nunca e adivinhado.
    """
    classe = CLASSE_POR_ASSET_CLASS.get(str(asset_class or "").strip().lower(), "")
    if classe:
        return classe
    da_tabela = classe_de(simbolo)
    return da_tabela if da_tabela in CLASSES else ""


def descobrir_simbolos(mt5) -> dict[str, list[dict[str, Any]]]:
    """Agrupa os simbolos do MT5 nas classes MULTI pela hierarquia publicada."""
    mapa: dict[str, list[dict[str, Any]]] = {
        c: [] for c in (*CLASSES, *CLASSES_SEM_DADO)
    }
    for item in mt5.symbols_get() or []:
        nome = str(getattr(item, "name", "") or "").strip().upper()
        if not nome or not simbolo_valido(nome):
            continue
        asset_class = _asset_class(
            nome,
            str(getattr(item, "path", "") or ""),
            str(getattr(item, "currency_base", "") or ""),
            str(getattr(item, "currency_profit", "") or ""),
            str(getattr(item, "description", "") or ""),
        )
        classe = classes_do_asset_class(asset_class, nome)
        if not classe:
            continue
        mapa[classe].append({
            "symbol": nome,
            "visible": bool(getattr(item, "visible", False)),
        })
    return mapa


def simbolos_publicaveis(mapa: dict[str, list[dict[str, Any]]], classe: str) -> list[dict[str, Any]]:
    """So os simbolos que o mapa oficial de `asset_classes` reconhece na classe.

    A hierarquia da corretora descobre o universo (ex.: LINKUSD aparece em
    `Cryptocurrency`), mas o contrato do `.meta.json` MULTI
    (`tests/test_governanca_multi.py::test_simbolos_batem_com_a_classe`) exige
    que todo simbolo declarado em `metrics.symbols` pertenca ao mapa oficial
    `classe_de(simbolo) == classe`. Simbolo fora do mapa fica de fora ate o
    mapa ser atualizado — o treino nunca publica classe que o gateway nao
    reconhece.
    """
    return [
        item for item in mapa.get(classe, [])
        if classe_de(item["symbol"]) == classe
    ]


def escolher_simbolos(
    mapa: dict[str, list[dict[str, Any]]],
    classe: str,
    *,
    incluir_ocultos: bool = False,
    max_symbols: int = 0,
) -> list[str]:
    """Escolhe os simbolos da classe: visiveis primeiro, todos se nao houver."""
    itens = mapa.get(classe, [])
    visiveis = sorted(i["symbol"] for i in itens if i["visible"])
    todos = sorted(i["symbol"] for i in itens)
    nomes = todos if (incluir_ocultos or not visiveis) else visiveis
    if max_symbols and max_symbols > 0:
        nomes = nomes[:max_symbols]
    return nomes


def _codigo_timeframe(mt5, timeframe: str) -> int | None:
    return getattr(mt5, f"TIMEFRAME_{timeframe}", None)


def _ler_candles(mt5, simbolo: str, timeframe: str, bars: int):
    codigo = _codigo_timeframe(mt5, timeframe)
    if codigo is None:
        return None
    tentativas: list[int] = []
    for n in (int(bars), *MAX_TENTATIVAS_BARRAS):
        if n > 0 and n not in tentativas:
            tentativas.append(n)
    # Ordem decrescente: pedir mais barras primeiro; as menores sao fallback
    # quando o terminal ainda nao carregou o historico inteiro do simbolo.
    tentativas.sort(reverse=True)
    rates = None
    for n in tentativas:
        rates = mt5.copy_rates_from_pos(simbolo, codigo, 0, n)
        if rates is not None and len(rates) >= MIN_BARRAS:
            return rates
        time.sleep(0.2)
    return rates


def candles_para_base(
    rates,
    simbolo: str,
    timeframe: str,
    classe: str,
) -> pd.DataFrame:
    """Transforma candles crus do MT5 na base de treino estacionaria."""
    df = pd.DataFrame(rates)
    if df.empty:
        return pd.DataFrame()
    df["Time"] = pd.to_datetime(df["time"], unit="s", utc=True)
    df = df.rename(columns={
        "open": "Open",
        "high": "High",
        "low": "Low",
        "close": "Close",
        "tick_volume": "Volume",
        "spread": "Spread",
    })
    faltando = [c for c in ("Time", "Open", "High", "Low", "Close") if c not in df.columns]
    if faltando:
        return pd.DataFrame()
    if "Volume" not in df.columns:
        df["Volume"] = 0.0
    if "Spread" not in df.columns:
        df["Spread"] = 0.0
    for coluna in ("Open", "High", "Low", "Close", "Volume", "Spread"):
        df[coluna] = pd.to_numeric(df[coluna], errors="coerce")
    df = df.dropna(subset=["Open", "High", "Low", "Close"])
    df["Volume"] = df["Volume"].fillna(0.0)
    df["Spread"] = df["Spread"].fillna(0.0)
    df = (
        df[["Time", "Open", "High", "Low", "Close", "Volume", "Spread"]]
        .sort_values("Time")
        .drop_duplicates(subset=["Time"])
        .reset_index(drop=True)
    )
    if len(df) < MIN_BARRAS:
        return pd.DataFrame()
    # A inferencia ao vivo deriva ATR/ADX/RSI de Wilder quando a fonte so traz
    # OHLCV (train_v2._derivar_indicadores). O treino tem de ver a MESMA coisa.
    df = t._derivar_indicadores(df)
    base = construir_features_estacionarias(df, timeframe, classe)
    horizonte = t.LOOKAHEAD.get(timeframe, 2)
    base = t.construir_target(base, horizonte)
    colunas = [*FEATURES_ESTACIONARIAS, "Target"]
    if base.empty:
        return pd.DataFrame()
    valores = base[colunas].to_numpy(dtype="float64", na_value=np.nan)
    base.loc[:, colunas] = base[colunas].mask(np.isinf(valores))
    base = base.dropna(subset=colunas)
    if base.empty:
        return pd.DataFrame()
    base["Symbol"] = simbolo
    return base


def montar_base_classe(
    mt5,
    classe: str,
    simbolos: list[str],
    timeframes: list[str],
    bars: int,
) -> tuple[pd.DataFrame, list[dict[str, Any]]]:
    """Coleta os candles reais da classe no MT5 e empilha a base de treino."""
    blocos: list[pd.DataFrame] = []
    detalhes: list[dict[str, Any]] = []
    for simbolo in simbolos:
        if not mt5.symbol_select(simbolo, True):
            detalhes.append({
                "symbol": simbolo,
                "ok": False,
                "error": "symbol_select recusou o simbolo no Market Watch",
            })
            continue
        time.sleep(0.2)
        for timeframe in timeframes:
            try:
                rates = _ler_candles(mt5, simbolo, timeframe, bars)
                if rates is None or len(rates) < MIN_BARRAS:
                    detalhes.append({
                        "symbol": simbolo,
                        "timeframe": timeframe,
                        "ok": False,
                        "error": f"candles insuficientes ({0 if rates is None else len(rates)})",
                    })
                    continue
                base = candles_para_base(rates, simbolo, timeframe, classe)
            except Exception as exc:  # o simbolo problemático não derruba a classe
                detalhes.append({
                    "symbol": simbolo,
                    "timeframe": timeframe,
                    "ok": False,
                    "error": str(exc),
                })
                continue
            if base.empty or len(base) < MIN_BARRAS:
                detalhes.append({
                    "symbol": simbolo,
                    "timeframe": timeframe,
                    "ok": False,
                    "error": "base vazia ou insuficiente apos features/target",
                })
                continue
            blocos.append(base)
            detalhes.append({
                "symbol": simbolo,
                "timeframe": timeframe,
                "ok": True,
                "bars": int(len(rates)),
                "samples": int(len(base)),
            })
            del base, rates
        gc.collect()
    if not blocos:
        return pd.DataFrame(), detalhes
    base_classe = pd.concat(blocos, ignore_index=True)
    base_classe = base_classe.sort_values("Time").reset_index(drop=True)
    return base_classe, detalhes


def limitar_base(base: pd.DataFrame, teto: int) -> pd.DataFrame:
    """Reduz a base por estrato (Target x Timeframe_Cod), preservando ordem.

    Mesmo desenho de `train_multi._balancear`: o corte e estratificado para
    treino e validacao verem a mesma distribuicao de classe e timeframe.
    """
    if teto <= 0 or len(base) <= teto:
        return base.sort_values("Time").reset_index(drop=True)
    trabalho = base.assign(
        _estrato=(
            base["Target"].astype(int).astype(str)
            + "|"
            + base["Timeframe_Cod"].astype(int).astype(str)
        )
    )
    pesos = trabalho["_estrato"].value_counts()
    minimo = max(200, int(teto * 0.004))
    relevantes = pesos[pesos >= minimo].index
    if not len(relevantes):
        relevantes = pesos.index[:1]
    partes: list[pd.DataFrame] = []
    for estrato in relevantes:
        grupo = trabalho[trabalho["_estrato"] == estrato]
        n = max(1, int(round(teto * len(grupo) / len(trabalho))))
        partes.append(grupo.sample(n=min(n, len(grupo)), random_state=42))
    return (
        pd.concat(partes, ignore_index=True)
        .drop(columns=["_estrato"])
        .sort_values("Time")
        .reset_index(drop=True)
    )


def walk_forward(base: pd.DataFrame, n_folds: int, n_jobs: int) -> list[dict[str, Any]]:
    """Valida em folds cronologicos expanding-window com purga de 10 barras."""
    from sklearn.ensemble import RandomForestClassifier
    from sklearn.metrics import accuracy_score

    folds: list[dict[str, Any]] = []
    total = len(base)
    min_treino = min(500, max(200, total // 4))
    if total < min_treino + 200:
        return folds
    passo = (total - min_treino) // n_folds
    for k in range(n_folds):
        fim_treino = min_treino + k * passo
        ini_teste = fim_treino + PURGA
        fim_teste = min(total, ini_teste + passo)
        if fim_treino < 200 or fim_teste - ini_teste < 50:
            continue
        X_tr = base[FEATURES_ESTACIONARIAS].iloc[:fim_treino]
        y_tr = base["Target"].iloc[:fim_treino].astype(int)
        X_te = base[FEATURES_ESTACIONARIAS].iloc[ini_teste:fim_teste]
        y_te = base["Target"].iloc[ini_teste:fim_teste].astype(int)
        modelo = RandomForestClassifier(
            n_estimators=200,
            max_depth=10,
            min_samples_leaf=5,
            class_weight="balanced",
            random_state=42 + k,
            n_jobs=n_jobs,
        )
        modelo.fit(X_tr, y_tr)
        acc = float(accuracy_score(y_te, modelo.predict(X_te)))
        palpite = 1.0 / max(int(base["Target"].nunique()), 2)
        folds.append({
            "fold": k + 1,
            "accuracy": acc,
            "baseline": palpite,
            "edge": acc - palpite,
            "train": int(len(X_tr)),
            "test": int(len(X_te)),
        })
    return folds


def escrever_atomico(caminho: Path, conteudo: str) -> None:
    temporario = caminho.with_name(caminho.name + ".tmp")
    temporario.write_text(conteudo, encoding="utf-8")
    temporario.replace(caminho)


def _resolver_saida(saida: str = "") -> Path:
    if saida.strip():
        return Path(saida.strip())
    return Path(os.getenv("XAU_MODELOS_DIR") or (ROOT / "Python" / "models"))


def treinar_classe(
    classe: str,
    base: pd.DataFrame,
    timeframes: list[str],
    simbolos: list[str],
    detalhes: list[dict[str, Any]],
    *,
    modelos_dir: Path,
    min_edge: float = MIN_EDGE_PADRAO,
    max_samples: int = 150000,
    n_jobs: int = 2,
) -> dict[str, Any]:
    """Valida, treina e grava `MULTI_<CLASSE>.pkl` + `.meta.json` (ou reprovado)."""
    from sklearn.ensemble import RandomForestClassifier
    from sklearn.metrics import accuracy_score, f1_score

    nome = nome_do_modelo_multi(classe)
    resultado: dict[str, Any] = {
        "symbol": nome,
        "class": classe,
        "model_type": "multi",
        "feature_version": FEATURE_VERSION_ESTACIONARIA,
        "feature_hash": feature_hash_estacionaria(),
        "feature_count": len(FEATURES_ESTACIONARIAS),
        "features": list(FEATURES_ESTACIONARIAS),
        "timeframes": list(timeframes),
        "algorithm": "RandomForestClassifier",
        "train_date": datetime.now(timezone.utc).isoformat(),
        "min_edge": float(min_edge),
        "source": "mt5_market_watch",
        "live_execution": False,
        "withdrawals_enabled": False,
        "transfers_enabled": False,
        "symbols_usados": list(simbolos),
        "coleta": detalhes,
    }

    if base.empty or len(base) < MIN_AMOSTRAS:
        resultado.update(
            publicable=False,
            publish_reason=(
                f"amostras insuficientes: {len(base)} < {MIN_AMOSTRAS}"
            ),
        )
        modelos_dir.mkdir(parents=True, exist_ok=True)
        escrever_atomico(
            modelos_dir / f"{nome}.meta.reprovado.json",
            json.dumps(resultado, indent=2, ensure_ascii=False),
        )
        return resultado

    total_bruto = int(len(base))
    reduzida = limitar_base(base, max_samples)
    folds = walk_forward(reduzida, t.N_FOLDS, n_jobs)
    estavel, motivo = t.edge_consistente(folds, min_edge=min_edge)

    X = reduzida[FEATURES_ESTACIONARIAS]
    y = reduzida["Target"].astype(int)
    media_folds = float(np.mean([f["edge"] for f in folds])) if folds else 0.0

    if not estavel:
        resultado.update(
            publicable=False,
            publish_reason=motivo,
            metrics={
                "edge_media_folds": media_folds,
                "train_samples": int(len(X)),
                "train_samples_bruto": total_bruto,
                "amostra_estratificada": bool(total_bruto > len(X)),
                "estratos": int(
                    reduzida["Target"].nunique()
                    * max(1, reduzida["Timeframe_Cod"].nunique())
                ),
                "classes": int(y.nunique()),
                "symbols": sorted(reduzida["Symbol"].unique().tolist()),
                "purged": PURGA,
                "folds": folds,
                "edge_estavel": False,
            },
        )
        modelos_dir.mkdir(parents=True, exist_ok=True)
        escrever_atomico(
            modelos_dir / f"{nome}.meta.reprovado.json",
            json.dumps(resultado, indent=2, ensure_ascii=False),
        )
        return resultado

    # Modelo final so depois dos folds aprovados: publicar antes seria treinar
    # na mesma fatia usada para validar.
    modelo = RandomForestClassifier(
        n_estimators=300,
        max_depth=12,
        min_samples_leaf=5,
        class_weight="balanced",
        random_state=42,
        n_jobs=n_jobs,
    )
    modelo.fit(X, y)
    previsto = modelo.predict(X)
    acc = float(accuracy_score(y, previsto))
    f1 = float(f1_score(y, previsto, average="weighted", zero_division=0))
    palpite = 1.0 / max(int(y.nunique()), 2)

    resultado["metrics"] = {
        "accuracy": acc,
        "f1_score": f1,
        "baseline": palpite,
        "edge": acc - palpite,
        "edge_media_folds": media_folds,
        "train_samples": int(len(X)),
        "train_samples_bruto": total_bruto,
        "amostra_estratificada": bool(total_bruto > len(X)),
        "estratos": int(
            reduzida["Target"].nunique()
            * max(1, reduzida["Timeframe_Cod"].nunique())
        ),
        "classes": int(y.nunique()),
        "symbols": sorted(reduzida["Symbol"].unique().tolist()),
        "purged": PURGA,
        "folds": folds,
        "edge_estavel": True,
    }

    modelos_dir.mkdir(parents=True, exist_ok=True)
    caminho_pkl = modelos_dir / f"{nome}.pkl"
    temporario_pkl = modelos_dir / f"{nome}.pkl.tmp"
    import joblib

    joblib.dump(modelo, temporario_pkl)
    temporario_pkl.replace(caminho_pkl)
    registrar_hash(caminho_pkl, resultado)
    resultado.update(publicable=True, publish_reason="")
    escrever_atomico(
        modelos_dir / f"{nome}.meta.json",
        json.dumps(resultado, indent=2, ensure_ascii=False),
    )
    (modelos_dir / f"{nome}.meta.reprovado.json").unlink(missing_ok=True)
    return resultado


def main(argv: list[str] | None = None) -> int:
    for fluxo in (sys.stdout, sys.stderr):
        try:
            fluxo.reconfigure(encoding="utf-8", errors="replace")
        except (AttributeError, ValueError):
            pass

    parser = argparse.ArgumentParser(
        description="Treina os modelos MULTI por classe a partir do MT5 (zero hardcode)"
    )
    parser.add_argument(
        "--classes",
        nargs="+",
        default=list(CLASSES),
        choices=[*CLASSES, *CLASSES_SEM_DADO],
    )
    parser.add_argument("--timeframes", nargs="+", default=list(TIMEFRAMES_PADRAO))
    parser.add_argument("--bars", type=int, default=3000)
    parser.add_argument("--max-symbols", type=int, default=24,
                        help="Limite de simbolos por classe (0 = todos)")
    parser.add_argument("--incluir-ocultos", action="store_true",
                        help="Inclui simbolos ocultos do catalogo mesmo havendo visiveis")
    parser.add_argument("--min-edge", type=float, default=MIN_EDGE_PADRAO)
    parser.add_argument(
        "--max-samples",
        type=int,
        default=int(os.environ.get("XAU_MULTI_MAX_AMOSTRAS", "150000")),
    )
    parser.add_argument(
        "--n-jobs",
        type=int,
        default=max(1, min(int(os.environ.get("XAU_AI_PRO_N_JOBS", "2")), 8)),
    )
    parser.add_argument("--saida", default="", help="Pasta de modelos (padrao: Python/models)")
    args = parser.parse_args(argv)

    timeframes = [tf.strip().upper() for tf in args.timeframes if tf.strip()]
    invalidos = [tf for tf in timeframes if tf not in CODIGO_ESTACIONARIO]
    if invalidos:
        parser.error(f"timeframe(s) sem suporte estacionario: {', '.join(invalidos)}")
    sem_dado = [c for c in args.classes if c in CLASSES_SEM_DADO]
    if sem_dado:
        parser.error(
            f"classe(s) declarada(s) sem dado ({', '.join(sem_dado)}); "
            "CLASSES_SEM_DADO nao pode gerar modelo publicavel"
        )

    import MetaTrader5 as mt5

    if not mt5.initialize():
        print(f"Falha ao conectar no MT5: {mt5.last_error()}", file=sys.stderr)
        return 1
    try:
        mapa = descobrir_simbolos(mt5)
        modelos_dir = _resolver_saida(args.saida)
        print(f"saida: {modelos_dir}")
        for classe in args.classes:
            simbolos = escolher_simbolos(
                {classe: simbolos_publicaveis(mapa, classe)},
                classe,
                incluir_ocultos=args.incluir_ocultos,
                max_symbols=args.max_symbols,
            )
            print(f"=== {nome_do_modelo_multi(classe)} ({classe}) ===")
            print(f"  simbolos ({len(simbolos)}): {', '.join(simbolos) or '-'}")
            if not simbolos:
                print("  sem simbolos da classe no Market Watch; nada a treinar\n")
                continue
            base, detalhes = montar_base_classe(mt5, classe, simbolos, timeframes, args.bars)
            resultado = treinar_classe(
                classe,
                base,
                timeframes,
                simbolos,
                detalhes,
                modelos_dir=modelos_dir,
                min_edge=args.min_edge,
                max_samples=args.max_samples,
                n_jobs=args.n_jobs,
            )
            metricas = resultado.get("metrics", {})
            print(f"  amostras: {metricas.get('train_samples', len(base)):,}")
            if metricas:
                print(
                    f"  edge folds: {metricas.get('edge_media_folds', 0):+.4f} "
                    f"| acc: {metricas.get('accuracy', 0):.4f}"
                )
            if resultado.get("publicable"):
                print("  PUBLICADO")
                print(f"  sha256: {resultado.get('model_sha256', '')}")
            else:
                print(f"  REPROVADO: {resultado.get('publish_reason', '')}")
            print()
    finally:
        mt5.shutdown()
    return 0


#: Timeframes aceitos pelo esquema estacionario (fonte unica: features_estacionarias.py).
from Python.ai.features_estacionarias import CODIGO_TIMEFRAME as CODIGO_ESTACIONARIO  # noqa: E402

if __name__ == "__main__":
    sys.exit(main())
