#!/usr/bin/env python3
"""Treinador Universal Real (Zero Hardcode) - coleta candles reais do MT5 e treina."""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import sys
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT))
sys.path.insert(0, str(ROOT / "Python"))


def resolver_simbolo_mt5(mt5, requested: str) -> str:
    """Localiza o nome real do simbolo no Market Watch do MT5 sem hardcode."""
    alvo = requested.strip().upper()
    candidatos = [alvo]
    if len(alvo) == 6 and alvo.isalpha():
        candidatos.append(alvo[3:] + alvo[:3])  # ex: par invertido
    todos = [s.name for s in (mt5.symbols_get() or [])]
    for cand in candidatos:
        if cand in todos:
            return cand
        for nome_mt5 in todos:
            up = nome_mt5.upper()
            if up.startswith(cand) or up.replace(".", "").replace("#", "").startswith(cand):
                return nome_mt5
    return alvo


def treinar_simbolo_mt5(symbol: str, timeframes: list[str], bars: int = 3000) -> dict:
    import MetaTrader5 as mt5
    import joblib
    import numpy as np
    import pandas as pd
    from sklearn.calibration import CalibratedClassifierCV
    from sklearn.ensemble import HistGradientBoostingClassifier
    from sklearn.metrics import balanced_accuracy_score, roc_auc_score
    from backend.symbol_aliases import para_corretora
    from Python.ai.feature_engineering import FEATURES, build_features

    sym_clean = symbol.strip().upper()
    if not sym_clean:
        raise ValueError("Informe --symbols obrigatoriamente (nenhum ativo presumido).")

    if not mt5.initialize():
        raise RuntimeError(f"Falha ao conectar no MT5: {mt5.last_error()}")

    import time

    broker_sym = para_corretora("mt5", sym_clean)
    # tenta resolver no market watch (inclui sufixos/invertidos)
    resolved = resolver_simbolo_mt5(mt5, broker_sym)
    if resolved:
        broker_sym = resolved
    mt5.symbol_select(broker_sym, True)
    time.sleep(0.5)

    tf_map = {
        "M1": mt5.TIMEFRAME_M1,
        "M5": mt5.TIMEFRAME_M5,
        "M15": mt5.TIMEFRAME_M15,
        "M30": mt5.TIMEFRAME_M30,
        "H1": mt5.TIMEFRAME_H1,
        "H4": mt5.TIMEFRAME_H4,
    }

    models_dir = Path(os.getenv("XAU_MODELOS_DIR") or (ROOT / "Python" / "models"))
    models_dir.mkdir(parents=True, exist_ok=True)
    relatorio = {}

    for tf in [t.strip().upper() for t in timeframes if t.strip()]:
        mt5_tf = tf_map.get(tf)
        if mt5_tf is None:
            relatorio[tf] = {"ok": False, "error": f"Timeframe {tf} nao suportado"}
            continue

        rates = None
        for tentativa_bars in [bars, 1000, 600]:
            rates = mt5.copy_rates_from_pos(broker_sym, mt5_tf, 0, tentativa_bars)
            if rates is not None and len(rates) >= 500:
                break
        if rates is None or len(rates) < 500:
            relatorio[tf] = {"ok": False, "error": f"Candles insuficientes para {broker_sym} {tf}", "broker_symbol": broker_sym}
            continue

        df = pd.DataFrame(rates)
        df["Time"] = pd.to_datetime(df["time"], unit="s", utc=True)
        df = df.rename(columns={
            "open": "Open", "high": "High", "low": "Low",
            "close": "Close", "tick_volume": "Volume", "spread": "Spread",
        })
        df["Symbol"] = sym_clean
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
        future_ret = feat_df["Close"].shift(-6) / feat_df["Close"] - 1.0
        y = (future_ret > 0).astype(int)
        valid = ~future_ret.isna()
        X = feat_df.loc[valid, FEATURES].to_numpy(dtype=np.float64)
        y_arr = y.loc[valid].to_numpy(dtype=int)

        if len(X) < 400:
            relatorio[tf] = {"ok": False, "error": "Amostras insuficientes apos features", "broker_symbol": broker_sym}
            continue

        split = int(len(X) * 0.8)
        X_tr, X_te = X[:split], X[split:]
        y_tr, y_te = y_arr[:split], y_arr[split:]

        base = HistGradientBoostingClassifier(max_iter=250, learning_rate=0.04, max_leaf_nodes=15, random_state=42)
        clf = CalibratedClassifierCV(base, method="isotonic", cv=3)
        clf.fit(X_tr, y_tr)

        preds = clf.predict(X_te)
        probs = clf.predict_proba(X_te)[:, 1]
        bal_acc = float(balanced_accuracy_score(y_te, preds))
        auc = float(roc_auc_score(y_te, probs)) if len(set(y_te)) > 1 else 0.5
        edge = round(bal_acc - 0.5, 4)
        publicable = bool(edge >= 0.015 and auc >= 0.515)

        pkl_path = models_dir / f"{sym_clean}_{tf}.pkl"
        tmp_pkl = pkl_path.with_suffix(".pkl.tmp")
        joblib.dump(clf, tmp_pkl)
        tmp_pkl.replace(pkl_path)
        sha256_hex = hashlib.sha256(pkl_path.read_bytes()).hexdigest()

        meta = {
            "symbol": sym_clean,
            "broker_symbol": broker_sym,
            "timeframe": tf,
            "feature_version": "25F-v2",
            "feature_count": len(FEATURES),
            "algorithm": "HistGradientBoostingClassifier",
            "model_sha256": sha256_hex,
            "min_edge": 0.015,
            "publicable": publicable,
            "publish_reason": (
                f"OOS bal_acc={bal_acc:.4f}, AUC={auc:.4f}, edge={edge:+.4f}"
                if publicable
                else f"Edge OOS insuficiente ({edge:+.4f}, AUC={auc:.4f})"
            ),
            "metrics": {
                "balanced_accuracy": round(bal_acc, 4),
                "auc": round(auc, 4),
                "edge": edge,
                "train_samples": len(X_tr),
                "test_samples": len(X_te),
            },
            "train_date": datetime.now(timezone.utc).isoformat(),
        }
        meta_path = pkl_path.with_suffix(".meta.json")
        tmp_meta = meta_path.with_suffix(".meta.json.tmp")
        tmp_meta.write_text(json.dumps(meta, indent=2, ensure_ascii=False), encoding="utf-8")
        tmp_meta.replace(meta_path)

        relatorio[tf] = {"ok": True, "publicable": publicable, "edge": edge, "auc": round(auc, 4), "file": str(pkl_path), "broker_symbol": broker_sym}

    mt5.shutdown()
    return relatorio


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Treinador Universal Real (Zero Hardcode)")
    parser.add_argument("--symbols", nargs="+", default=[], help="Lista de simbolos (passados via CLI)")
    parser.add_argument("--timeframes", nargs="+", default=["M5", "M15", "H1"])
    parser.add_argument("--bars", type=int, default=3000)
    parser.add_argument("--auto-market-watch", action="store_true", help="Descobre simbolos visiveis no Market Watch do MT5")
    args = parser.parse_args()

    symbols = [s.strip().upper() for s in args.symbols if s.strip()]
    if args.auto_market_watch:
        import MetaTrader5 as mt5
        if not mt5.initialize():
            raise RuntimeError(f"Falha ao conectar no MT5: {mt5.last_error()}")
        vistos = mt5.symbols_get(visible=True) or []
        mt5.shutdown()
        for s in vistos:
            nome = str(getattr(s, "name", "")).strip().upper()
            if nome and nome not in symbols:
                symbols.append(nome)

    if not symbols:
        raise SystemExit("Informe --symbols ou use --auto-market-watch (nenhum ativo presumido).")

    resumo_geral = {}
    for sym in symbols:
        try:
            resumo_geral[sym.upper()] = treinar_simbolo_mt5(sym, args.timeframes, args.bars)
        except Exception as e:
            resumo_geral[sym.upper()] = {"ok": False, "error": str(e)}
    print(json.dumps(resumo_geral, indent=2, ensure_ascii=False))
