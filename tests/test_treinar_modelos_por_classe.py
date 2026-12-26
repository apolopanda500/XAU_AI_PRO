# -*- coding: utf-8 -*-
"""Testes do treinador MULTI por classe (`scripts/treinar_modelos_por_classe.py`).

Cobrem o que o script promete sem tocar o MT5 nem dados de producao:
- classificacao pela HIERARQUIA da corretora (`asset_registry._asset_class`);
- selecao de simbolos visiveis/ocultos e limite por classe;
- montagem da base estacionaria a partir de candles crus;
- corte estratificado sem quebrar a ordem cronologica;
- contrato de governanca: reprovado grava `.meta.reprovado.json` e nao
  publica `.pkl`; aprovado grava `.pkl` + `.meta.json` atomicos, com
  `model_sha256` conferivel por `Python.integridade_modelo`.
"""
from __future__ import annotations

import hashlib
import json
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np
import pandas as pd
import pytest

ROOT = Path(__file__).resolve().parent.parent
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))

from Python.ai.features_estacionarias import (  # noqa: E402
    FEATURES_ESTACIONARIAS,
    FEATURE_VERSION_ESTACIONARIA,
    feature_hash_estacionaria,
)
from Python.integridade_modelo import conferir  # noqa: E402
from scripts import treinar_modelos_por_classe as m  # noqa: E402


def _rates(n: int = 1500, seed: int = 7) -> np.ndarray:
    rng = np.random.default_rng(seed)
    passos = rng.normal(0.0, 0.6, size=n).cumsum()
    close = 2000.0 + passos
    abertura = np.concatenate([[close[0]], close[:-1]])
    maxima = np.maximum(abertura, close) + rng.uniform(0.1, 0.5, size=n)
    minima = np.minimum(abertura, close) - rng.uniform(0.1, 0.5, size=n)
    tempo = 1_700_000_000 + np.arange(n) * 300
    dtype = [
        ("time", "<i8"), ("open", "<f8"), ("high", "<f8"), ("low", "<f8"),
        ("close", "<f8"), ("tick_volume", "<i8"), ("spread", "<i4"),
    ]
    dados = np.zeros(n, dtype=dtype)
    dados["time"] = tempo
    dados["open"] = abertura
    dados["high"] = maxima
    dados["low"] = minima
    dados["close"] = close
    dados["tick_volume"] = rng.integers(10, 500, size=n)
    dados["spread"] = rng.integers(1, 20, size=n)
    return dados


def _base_sintetica(classe: str = "METALS", timeframe: str = "M5", n: int = 1500) -> pd.DataFrame:
    base = m.candles_para_base(_rates(n), "GOLD", timeframe, classe)
    assert not base.empty
    return base


def test_classes_do_asset_class_usa_hierarquia_e_tabela_como_reserva():
    assert m.classes_do_asset_class("metal", "GOLD") == "METALS"
    assert m.classes_do_asset_class("crypto", "BTCUSD") == "CRYPTO"
    assert m.classes_do_asset_class("forex", "EURUSD") == "FIAT"
    assert m.classes_do_asset_class("index", "US500") == "INDICES"
    # Sem hierarquia reconhecida, cai na tabela do projeto (nunca em simbolo
    # desconhecido que nao seja de uma das quatro classes MULTI).
    assert m.classes_do_asset_class("", "GOLD") == "METALS"
    assert m.classes_do_asset_class("", "BTCUSD") == "CRYPTO"
    assert m.classes_do_asset_class("acao", "XXXXXX") == ""


def test_descobrir_simbolos_agrupa_pela_hierarquia_publicada():
    itens = [
        SimpleNamespace(
            name="GOLD", path=r"Derivatives\Spot Metals\GOLD", visible=True,
            currency_base="XAU", currency_profit="USD", description="Gold",
        ),
        SimpleNamespace(
            name="BTCUSD", path=r"Cryptocurrency\Bitcoin\BTCUSD", visible=True,
            currency_base="BTC", currency_profit="USD", description="Bitcoin",
        ),
        SimpleNamespace(
            name="EURUSD", path=r"Forex\Standard\Majors\EURUSD", visible=False,
            currency_base="EUR", currency_profit="USD", description="Euro",
        ),
        SimpleNamespace(
            name="US500", path=r"Indices\Cash Indices\US500", visible=False,
            currency_base="USD", currency_profit="USD", description="Index",
        ),
    ]
    mt5 = SimpleNamespace(symbols_get=lambda: itens)
    mapa = m.descobrir_simbolos(mt5)
    assert [i["symbol"] for i in mapa["METALS"]] == ["GOLD"]
    assert [i["symbol"] for i in mapa["CRYPTO"]] == ["BTCUSD"]
    assert [i["symbol"] for i in mapa["FIAT"]] == ["EURUSD"]
    assert [i["symbol"] for i in mapa["INDICES"]] == ["US500"]


def test_escolher_simbolos_prioriza_visiveis_e_respeita_limite():
    mapa = {
        "METALS": [
            {"symbol": "GOLD", "visible": True},
            {"symbol": "SILVER", "visible": True},
            {"symbol": "XPTUSD", "visible": False},
        ],
        "INDICES": [
            {"symbol": "US500", "visible": False},
            {"symbol": "US30", "visible": False},
        ],
    }
    assert m.escolher_simbolos(mapa, "METALS") == ["GOLD", "SILVER"]
    assert m.escolher_simbolos(mapa, "METALS", max_symbols=1) == ["GOLD"]
    assert m.escolher_simbolos(mapa, "METALS", incluir_ocultos=True) == [
        "GOLD", "SILVER", "XPTUSD",
    ]
    # Sem nenhum visivel da classe, usa os validos do catalogo (nao desiste).
    assert m.escolher_simbolos(mapa, "INDICES") == ["US30", "US500"]
    assert m.escolher_simbolos(mapa, "CRYPTO") == []


def test_simbolos_publicaveis_exigem_mapa_oficial_da_classe():
    mapa = {
        "CRYPTO": [
            {"symbol": "BTCUSD", "visible": True},   # hierarquia + mapa oficial
            {"symbol": "LINKUSD", "visible": True},  # hierarquia crypto, mapa=OUTROS
            {"symbol": "EURUSD", "visible": True},   # hierarquia forex
        ],
        "METALS": [{"symbol": "GOLD", "visible": True}],
    }
    publicaveis = m.simbolos_publicaveis(mapa, "CRYPTO")
    assert [i["symbol"] for i in publicaveis] == ["BTCUSD"]
    assert m.simbolos_publicaveis(mapa, "METALS") == [{"symbol": "GOLD", "visible": True}]


def test_classe_sem_dado_e_recusada_sem_treinar(tmp_path, capsys):
    with pytest.raises(SystemExit) as excinfo:
        m.main(["--classes", "INDICES", "--saida", str(tmp_path)])
    assert excinfo.value.code != 0
    assert "sem dado" in capsys.readouterr().err
    assert not list(tmp_path.glob("MULTI_*"))


def test_limitar_base_preserva_estratos_ordem_e_colunas():
    partes = []
    for tf_cod in (5, 15):
        for i in range(1200):
            linha = {nome: float(i + tf_cod) for nome in FEATURES_ESTACIONARIAS}
            linha.update(
                Time=pd.Timestamp("2026-01-01", tz="UTC") + pd.Timedelta(minutes=i),
                Timeframe_Cod=float(tf_cod),
                Target=int(i % 3),
                Symbol="GOLD",
            )
            partes.append(linha)
    base = pd.DataFrame(partes)
    reduzida = m.limitar_base(base, teto=600)
    assert len(reduzida) == 600
    assert len(reduzida) > 0
    assert reduzida["Time"].is_monotonic_increasing
    assert set(reduzida["Timeframe_Cod"].unique()) == {5.0, 15.0}
    assert set(reduzida["Target"].unique()) == {0, 1, 2}
    assert list(reduzida.columns) == list(base.columns)


def test_candles_para_base_usa_features_estacionarias_e_symbol():
    base = _base_sintetica()
    assert set([*FEATURES_ESTACIONARIAS, "Target", "Symbol"]).issubset(base.columns)
    assert base["Symbol"].eq("GOLD").all()
    assert base["Target"].isin([0, 1, 2]).all()
    assert len(base) >= m.MIN_BARRAS
    assert not base[FEATURES_ESTACIONARIAS].isna().any().any()
    assert np.isfinite(base[FEATURES_ESTACIONARIAS].to_numpy()).all()


def test_inexistente_timeframe_e_recusado_sem_mt5(tmp_path, capsys):
    with pytest.raises(SystemExit) as excinfo:
        m.main(["--timeframes", "XYZ", "--saida", str(tmp_path)])
    assert excinfo.value.code != 0
    assert "sem suporte estacionario" in capsys.readouterr().err


def test_treinar_classe_reprovado_grava_apenas_meta_reprovado(tmp_path, monkeypatch):
    base = _base_sintetica()
    monkeypatch.setattr(
        m.t, "edge_consistente",
        lambda folds, min_edge=0.0: (False, "edge instavel entre folds"),
    )
    monkeypatch.setattr(
        m, "walk_forward",
        lambda base, n_folds, n_jobs: [
            {"fold": 1, "accuracy": 0.3, "baseline": 0.33, "edge": -0.03},
        ],
    )
    resultado = m.treinar_classe(
        "METALS", base, ["M5"], ["GOLD"], [],
        modelos_dir=tmp_path, min_edge=0.02, max_samples=100000, n_jobs=1,
    )
    assert resultado["publicable"] is False
    assert not (tmp_path / "MULTI_METALS.pkl").exists()
    assert not (tmp_path / "MULTI_METALS.meta.json").exists()
    meta = json.loads((tmp_path / "MULTI_METALS.meta.reprovado.json").read_text(encoding="utf-8"))
    assert meta["publicable"] is False
    assert meta["live_execution"] is False
    assert meta["withdrawals_enabled"] is False
    assert meta["transfers_enabled"] is False
    assert meta["feature_version"] == FEATURE_VERSION_ESTACIONARIA
    assert meta["feature_hash"] == feature_hash_estacionaria()


def test_treinar_classe_aprovado_grava_pkl_e_meta_com_hash_verificavel(tmp_path, monkeypatch):
    base = _base_sintetica()
    folds_ok = [
        {"fold": i + 1, "accuracy": 0.5, "baseline": 0.33, "edge": 0.17}
        for i in range(5)
    ]
    monkeypatch.setattr(m.t, "edge_consistente", lambda folds, min_edge=0.0: (True, "ok"))
    monkeypatch.setattr(m, "walk_forward", lambda base, n_folds, n_jobs: folds_ok)
    # Marca um reprovado antigo para confirmar que o aprovado o remove.
    (tmp_path / "MULTI_METALS.meta.reprovado.json").write_text("{}", encoding="utf-8")

    resultado = m.treinar_classe(
        "METALS", base, ["M5"], ["GOLD"], [],
        modelos_dir=tmp_path, min_edge=0.02, max_samples=100000, n_jobs=1,
    )
    pkl = tmp_path / "MULTI_METALS.pkl"
    meta_json = tmp_path / "MULTI_METALS.meta.json"
    assert resultado["publicable"] is True
    assert pkl.exists() and meta_json.exists()
    assert not (tmp_path / "MULTI_METALS.meta.reprovado.json").exists()
    meta = json.loads(meta_json.read_text(encoding="utf-8"))
    assert meta["model_sha256"] == hashlib.sha256(pkl.read_bytes()).hexdigest()
    ok, motivo = conferir(pkl, meta)
    assert ok, motivo
    assert meta["feature_version"] == FEATURE_VERSION_ESTACIONARIA
    assert meta["feature_hash"] == feature_hash_estacionaria()
    assert meta["metrics"]["folds"] == folds_ok
    assert meta["live_execution"] is False
    assert meta["withdrawals_enabled"] is False
    assert meta["transfers_enabled"] is False


def test_treinar_classe_sem_amostras_reprova_com_motivo(tmp_path):
    vazia = pd.DataFrame(columns=[*FEATURES_ESTACIONARIAS, "Target", "Symbol"])
    resultado = m.treinar_classe(
        "FIAT", vazia, ["M5"], [], [],
        modelos_dir=tmp_path, n_jobs=1,
    )
    assert resultado["publicable"] is False
    assert "amostras insuficientes" in resultado["publish_reason"]
    assert not (tmp_path / "MULTI_FIAT.pkl").exists()
    assert (tmp_path / "MULTI_FIAT.meta.reprovado.json").exists()
