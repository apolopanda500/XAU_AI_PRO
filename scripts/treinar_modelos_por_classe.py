#!/usr/bin/env python3
"""Treinador Real por Classe de Ativo (100% Dinâmico, Zero Hardcode)."""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import sys
import time
from collections import defaultdict
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT))
sys.path.insert(0, str(ROOT / "Python"))


def descobrir_simbolos_por_classe(mt5) -> dict[str, list[str]]:
    """Agrupa dinamicamente todos os ativos visíveis no Market Watch pela classe real."""
    from backend.asset_classes import classe_de

    grupos: dict[str, list[str]] = defaultdict(list)
    todos = mt5.symbols_get() or []
    for info in todos:
        if not getattr(info, "visible", False):
            continue
        nome = str(getattr(info, "name", "")).strip()
        if not nome:
            continue
        classe = str(classe_de(nome) or "").strip().upper()
        if classe in {"METALS", "CRYPTO", "FIAT", "INDICES"}:
            grupos[classe].append(nome)
    return dict(grupos)


def treinar_classes_mt5(timeframes: list[str], bars_per_symbol: int = 1500) -> dict:
    import MetaTrader5 as mt5
    import joblib
    import numpy as np
    import pandas as pd
    from sklearn.calibration import CalibratedClassifierCV
    from sklearn.ensemble import HistGradientBoostingClassifier
    from sklearn.metrics import balanced_accuracy_score, roc_auc_score
    from Python.ai.feature_engineering import FEATURES, build_features

    if not mt5.initialize():
        raise RuntimeError(f"Falha ao conectar no MT5: {mt5.last_error()}")

    tf_map = {
        "M1": mt5.TIMEFRAME_M1,
        "M5": mt5.TIMEFRAME_M5,
        "M15": mt5.TIMEFRAME_M15,
        "M30": mt5.TIMEFRAME_M30,
        "H1": mt5.TIMEFRAME_H1,
        "H4": mt5.TIMEFRAME_H4,
    }

    grupos = descobrir_simbolos_por_classe(mt5)
    if not grupos:
        mt5.shutdown()
        raise RuntimeError("Nenhum ativo visível no Market Watch do MT5 para agrupar por classe.")

    models_dir = Path(os.getenv("XAU_MODELOS_DIR") or (ROOT / "Python" / "models"))
    models_dir.mkdir(parents=True, exist_ok=True)
    resumo: dict[str, dict] = {}

    for classe, simbolos in sorted(grupos.items()):
        model_symbol = f"MULTI_{classe}"
        resumo[model_symbol] = {"symbols_used": simbolos, "timeframes": {}}

        for tf in [t.strip().upper() for t in timeframes if t.strip()]:
            mt5_tf = tf_map.get(tf)
            if mt5_tf is None:
                continue

            blocos_x, blocos_y = [], []
            for sym in simbolos:
                mt5.symbol_select(sym, True)
                time.sleep(0.15)
                rates = mt5.copy_rates_from_pos(sym, mt5_tf, 0, bars_per_symbol)
                if rates is None or len(rates) < 400:
                    continue

                df = pd.DataFrame(rates)
                df["Time"] = pd.to_datetime(df["time"], unit="s", utc=True)
                df = df.rename(columns={
                    "open": "Open", "high": "High", "low": "Low",
                    "close": "Close", "tick_volume": "Volume", "spread": "Spread",
                })
                df["Symbol"] = sym
                df = df.sort_values("Time").reset_index(drop=True)

                # Indicadores exigidos por build_features
                prev_close = df["Close"].shift(1)
                tr = pd.concat([
                    (df["High"] - df["Low"]).abs(),
                    (df["High"] - prev_close).abs(),
                    (df["Low"] - prev_close).abs(),
                ], axis=1).max(axis=1)
                df["ATR"] = tr.rolling(14, min_periods=1).mean()
                delta = df["Close"].astype(float).diff()
                gain = delta.clip(lower=0).rolling(14, min_periods=1).mean()
                loss = (-delta.clip(upper=0)).rolling(14, min_periods=1).mean()
                rs = gain / loss.replace(0, np.nan)
                df["RSI"] = (100 - (100 / (1 + rs))).fillna(50.0)
                up_move = df["High"].diff()
                down_move = -df["Low"].diff()
                plus_dm = np.where((up_move > down_move) & (up_move > 0), up_move, 0.0)
                minus_dm = np.where((down_move > up_move) & (down_move > 0), down_move, 0.0)
                atr = tr.rolling(14, min_periods=1).mean()
                plus_di = 100 * pd.Series(plus_dm, index=df.index).rolling(14, min_periods=1).mean() / atr.replace(0, np.nan)
                minus_di = 100 * pd.Series(minus_dm, index=df.index).rolling(14, min_periods=1).mean() / atr.replace(0, np.nan)
                dx = (100 * (plus_di - minus_di).abs() / (plus_di + minus_di).replace(0, np.nan)).fillna(0.0)
                df["ADX"] = dx.rolling(14, min_periods=1).mean().fillna(0.0)
                if "Spread" not in df.columns:
                    df["Spread"] = 0.0
                df["Spread"] = pd.to_numeric(df["Spread"], errors="coerce").fillna(0.0)

                feat_df = build_features(df, dropna=True).reset_index(drop=True)
                fwd_ret = feat_df["Close"].shift(-6) / feat_df["Close"] - 1.0
                y = (fwd_ret > 0).astype(int)
                valid = ~fwd_ret.isna()

                x_sym = feat_df.loc[valid, FEATURES].to_numpy(dtype=np.float64)
                y_sym = y.loc[valid].to_numpy(dtype=int)
                if len(x_sym) >= 250:
                    blocos_x.append(x_sym)
                    blocos_y.append(y_sym)

            if not blocos_x:
                resumo[model_symbol]["timeframes"][tf] = {"ok": False, "error": "Histórico insuficiente na classe"}
                continue

            # Split temporal por ativo antes de concatenar (evita vazamento entre símbolos)
            x_tr_list, x_te_list, y_tr_list, y_te_list = [], [], [], []
            for x_s, y_s in zip(blocos_x, blocos_y):
                cut = int(len(x_s) * 0.8)
                x_tr_list.append(x_s[:cut])
                y_tr_list.append(y_s[:cut])
                x_te_list.append(x_s[cut:])
                y_te_list.append(y_s[cut:])

            x_tr = np.vstack(x_tr_list)
            y_tr = np.concatenate(y_tr_list)
            x_te = np.vstack(x_te_list)
            y_te = np.concatenate(y_te_list)

            base = HistGradientBoostingClassifier(
                max_iter=300, learning_rate=0.04, max_leaf_nodes=15, min_samples_leaf=80, random_state=42
            )
            clf = CalibratedClassifierCV(base, method="isotonic", cv=3)
            clf.fit(x_tr, y_tr)

            preds = clf.predict(x_te)
            probs = clf.predict_proba(x_te)[:, 1]
            bal_acc = float(balanced_accuracy_score(y_te, preds))
            auc = float(roc_auc_score(y_te, probs)) if len(set(y_te)) > 1 else 0.5
            edge = round(bal_acc - 0.5, 4)
            publicable = bool(edge >= 0.015 and auc >= 0.515)

            pkl_path = models_dir / f"{model_symbol}_{tf}.pkl"
            tmp_pkl = pkl_path.with_suffix(".pkl.tmp")
            joblib.dump(clf, tmp_pkl)
            tmp_pkl.replace(pkl_path)
            sha256_hex = hashlib.sha256(pkl_path.read_bytes()).hexdigest()

            meta = {
                "symbol": model_symbol,
                "asset_class": classe,
                "trained_symbols": simbolos,
                "timeframe": tf,
                "feature_version": "25F-v2",
                "feature_count": len(FEATURES),
                "algorithm": "HistGradientBoostingClassifier",
                "model_sha256": sha256_hex,
                "min_edge": 0.015,
                "publicable": publicable,
                "publish_reason": (
                    f"Classe {classe} OOS bal_acc={bal_acc:.4f}, AUC={auc:.4f}, edge={edge:+.4f}"
                    if publicable
                    else f"Edge OOS insuficiente na classe {classe} ({edge:+.4f}, AUC={auc:.4f})"
                ),
                "metrics": {
                    "balanced_accuracy": round(bal_acc, 4),
                    "auc": round(auc, 4),
                    "edge": edge,
                    "train_samples": int(len(x_tr)),
                    "test_samples": int(len(x_te)),
                },
                "train_date": datetime.now(timezone.utc).isoformat(),
            }
            meta_path = pkl_path.with_suffix(".meta.json")
            tmp_meta = meta_path.with_suffix(".meta.json.tmp")
            tmp_meta.write_text(json.dumps(meta, indent=2, ensure_ascii=False), encoding="utf-8")
            tmp_meta.replace(meta_path)

            resumo[model_symbol]["timeframes"][tf] = {
                "ok": True,
                "publicable": publicable,
                "edge": edge,
                "auc": round(auc, 4),
                "samples": int(len(x_tr) + len(x_te)),
            }

    mt5.shutdown()
    return resumo


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Treina modelos reais por classe de ativo no MT5")
    parser.add_argument("--timeframes", nargs="+", default=["M5", "M15", "H1"])
    parser.add_argument("--bars", type=int, default=1500)
    args = parser.parse_args()
    print(json.dumps(treinar_classes_mt5(args.timeframes, args.bars), indent=2, ensure_ascii=False))
