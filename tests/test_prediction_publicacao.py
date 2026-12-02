# -*- coding: utf-8 -*-
"""P1-B e P1-C: o melhor resultado publica, e a classe nao se adivinha.

P1-B (scripts/treinar_ia.py)
    O comentario do proprio codigo prometia "o melhor resultado por timeframe",
    mas `destino = DATA / "prediction.json"` estava DENTRO do laco de simbolos:
    o ultimo vencia e apagava os anteriores. Agora `escolher_predicao` e a
    unica porta de escolha e nunca devolve o ultimo da lista.

P1-C (Python/ai/train_v2.py)
    A chave `category` era
    `"Metals" if ... and "XAU" in symbol else "Unknown"` - classe adivinhada
    pelo NOME do simbolo, que e exactamente o que a regra 3 do AGENTS.md
    proibe. A fonte passa a ser o catalogo do projeto
    (backend/asset_classes.py), cujo `classe_de` declara nao adivinhar.

Cada teste tem o caso que DEVERIA reprovar: um teste que so passa nao prova
que a guarda funciona.
"""
from __future__ import annotations

import json
from pathlib import Path
from types import SimpleNamespace

import numpy as np
import pandas as pd
import pytest

from Python.ai.train_v2 import montar_prediction
from Python.ai.train_v3 import FEATURE_VERSION_V3, FEATURES_V3, montar_prediction_v3
from backend.asset_classes import classe_de
from scripts.treinar_ia import MODELOS, MODELOS_V3, escolher_predicao, evidencia_predicao


def _resultado(symbol: str, timeframe: str, **campos) -> SimpleNamespace:
    """Duble com a mesma superficie de atributos que `montar_prediction` le."""
    base = {
        "symbol": symbol,
        "timeframe": timeframe,
        "Treinou": True,
        "publicavel": True,
        "motivo": "",
        "edge": 0.0,
        "accuracy": 0.0,
        "modelo": None,
    }
    base.update(campos)
    return SimpleNamespace(**base)


def _df_minimo() -> pd.DataFrame:
    """Basta para o caminho nao-publicado: le Close e ATR da ultima linha."""
    return pd.DataFrame({"Close": [1.0, 1.1], "ATR": [0.01, 0.01]})


# ------------------------------------------------------------- P1-B escolha


def test_melhor_resultado_vence_e_nao_o_ultimo_da_lista():
    resultados = [
        ("EURUSD", _resultado("EURUSD", "M5", expectancy=0.10)),
        ("XAUUSD", _resultado("XAUUSD", "M5", expectancy=0.35)),
        ("USDJPY", _resultado("USDJPY", "M5", expectancy=0.05)),
    ]
    escolhido = escolher_predicao(resultados, "M5")
    assert escolhido is not None
    assert escolhido[0] == "XAUUSD", (
        "venceu o ultimo da lista em vez do melhor: e o defeito do P1-B outra vez"
    )


def test_timeframe_errado_nao_entra_na_escolha():
    resultados = [
        ("XAUUSD", _resultado("XAUUSD", "H1", expectancy=0.90)),
        ("EURUSD", _resultado("EURUSD", "M5", expectancy=0.10)),
    ]
    escolhido = escolher_predicao(resultados, "M5")
    assert escolhido is not None
    assert escolhido[0] == "EURUSD"


def test_reprovado_nunca_e_escolhido_mesmo_com_evidencia_maior():
    aprovado = _resultado("EURUSD", "M5", expectancy=0.10)
    reprovado = _resultado("XAUUSD", "M5", expectancy=9.0, publicavel=False, motivo="porta")
    assert escolher_predicao([("XAUUSD", reprovado), ("EURUSD", aprovado)], "M5")[0] == "EURUSD"
    # prova negativa: so com reprovados nao ha nada a escrever
    assert escolher_predicao([("XAUUSD", reprovado)], "M5") is None


def test_sem_expectancy_usa_o_edge_do_v2():
    v2 = _resultado("XAUUSD", "M5", edge=0.2686)
    assert evidencia_predicao(v2) == pytest.approx(0.2686)
    v3 = _resultado("XAUUSD", "M5", edge=-0.0152, expectancy=0.2686)
    assert evidencia_predicao(v3) == pytest.approx(0.2686)


# ---------------------------------------------------------- P1-C classe real


def test_category_vem_do_catalogo_do_projeto():
    df = _df_minimo()
    for simbolo in ("XAUUSD", "GOLD", "EURUSD", "BTCUSD"):
        pred = montar_prediction(_resultado(simbolo, "M5", publicavel=False), df)
        assert pred["category"] == classe_de(simbolo)


def test_category_nao_adivinha_por_pedaco_do_nome():
    """Prova negativa: nome com XAU que nao esta no catalogo nao vira metal.

    O codigo antigo devolvia "Metals" para qualquer simbolo terminado em USD
    que tivesse XAU dentro; o catalogo devolve OUTROS, que e a recusa honesta.
    """
    df = _df_minimo()
    for simbolo in ("XAUXAU", "XAUUSD.raw", "SOLVAR"):
        pred = montar_prediction(_resultado(simbolo, "M5", publicavel=False), df)
        assert pred["category"] == "OUTROS", (
            f"{simbolo} saiu como {pred['category']}: a classe voltou a ser "
            "adivinhada pelo nome"
        )


# ------------------------------------ v3: 26 features e sinal so do lado BUY


def _serie_m5(n: int = 300) -> pd.DataFrame:
    """Serie OHLC sintetica para exercitar o caminho real da inferencia v3.

    Nao e dado de mercado e nao se faz passar por ele: o objectivo e apenas
    percorrer `reamostrar -> construir_features -> acrescentar_features_v3`,
    que e onde o modelo v3 e treinado e onde ele e lido na inferencia. ATR,
    RSI, ADX e KCI sao derivados da propria serie pelo codigo de producao.
    """
    gerador = np.random.default_rng(7)
    fecho = 3500.0 + gerador.normal(0.0, 0.4, n).cumsum()
    abertura = fecho + gerador.normal(0.0, 0.15, n)
    alto = np.maximum(abertura, fecho) + np.abs(gerador.normal(0.0, 0.2, n))
    baixo = np.minimum(abertura, fecho) - np.abs(gerador.normal(0.0, 0.2, n))
    return pd.DataFrame(
        {
            "Time": pd.date_range("2026-01-01", periods=n, freq="5min"),
            "Symbol": "XAUUSD",
            "Open": abertura,
            "High": alto,
            "Low": baixo,
            "Close": fecho,
            "Volume": gerador.integers(50, 500, n).astype(float),
            "Spread": gerador.integers(10, 30, n).astype(float),
        }
    )


class _ModeloFixo:
    """Duble com a superficie que `montar_prediction_v3` usa do modelo."""

    classes_ = np.array([0, 1, 2])

    def __init__(self, p_sell: float, p_neutral: float, p_buy: float) -> None:
        self._probabilidades = np.array([[p_sell, p_neutral, p_buy]])

    def predict_proba(self, x: pd.DataFrame) -> np.ndarray:
        # A ordem das colunas e o contrato do treino: se `montar_prediction_v3`
        # montar as 25 features do v2 (ou noutra ordem), isto reprova antes de
        # chegar ao sklearn -- que era o traceback medido em 01/12/2026.
        assert list(x.columns) == FEATURES_V3
        return self._probabilidades


def _resultado_v3(modelo, **campos) -> SimpleNamespace:
    base = {
        "symbol": "XAUUSD",
        "timeframe": "M5",
        "Treinou": True,
        "publicavel": True,
        "motivo": "",
        "edge": -0.0140,
        "accuracy": 0.3825,
        "expectancy": 0.3180,
        "sinais": 531,
        "modelo": modelo,
    }
    base.update(campos)
    return SimpleNamespace(**base)


def test_v3_publica_as_26_features_do_proprio_contrato():
    pred = montar_prediction_v3(
        _resultado_v3(_ModeloFixo(0.20, 0.25, 0.55)), _serie_m5()
    )
    assert pred["available"] is True
    assert pred["feature_version"] == FEATURE_VERSION_V3 == "26F-v3"
    assert pred["feature_count"] == len(FEATURES_V3) == 26
    assert pred["feature_set"] == "v3"


def test_v3_nunca_emite_sell_por_argmax():
    """Prova negativa: SELL dominante nao vira sinal.

    O gate do v3 so mediu o lado BUY. Um SELL aqui sairia de uma classe nunca
    validada, e o EA tem autoridade de sinal: publicar isso e mandar vender
    com base em nada medido.
    """
    pred = montar_prediction_v3(
        _resultado_v3(_ModeloFixo(0.70, 0.05, 0.25)), _serie_m5()
    )
    assert pred["signal"] == "NEUTRAL"
    assert pred["prob_sell"] == pytest.approx(0.70)  # publicado, mas nao usado
    assert pred["available"] is True


def test_v3_emite_buy_quando_a_probabilidade_passa_o_limiar():
    pred = montar_prediction_v3(
        _resultado_v3(_ModeloFixo(0.05, 0.04, 0.91)), _serie_m5()
    )
    assert pred["signal"] == "BUY"
    assert pred["confidence"] == pytest.approx(91.0)
    assert pred["risk"] == "LOW"


def test_v3_reprovado_sai_inerte_com_o_motivo():
    pred = montar_prediction_v3(
        _resultado_v3(_ModeloFixo(0.1, 0.1, 0.8), publicavel=False, motivo="porta"),
        _serie_m5(),
    )
    assert pred["available"] is False
    assert pred["signal"] == "NEUTRAL"
    assert pred["reason"] == "porta"


def test_v3_nao_polui_o_catalogo_do_caminho_de_25_features():
    """A regra: `Python/models` e o catalogo que `ai_inference` carrega.

    `Python/ai_inference.py` monta as 25 features do v2 e le
    `Python/models/*.meta.json`. MEDIDO em 01/12/2026: um `.pkl` v3 dentro
    desse catalogo rebentou a inferencia ao vivo com
    "The feature names should match those that were passed during fit", e os
    metadados v3 nao declaram `edge_min`, que os testes de governanca exigem.
    Logo o v3 grava em `Python/models_v3`, fora do catalogo.
    """
    assert MODELOS_V3 != MODELOS
    assert MODELOS_V3.parent == MODELOS.parent
    intrusos = []
    if MODELOS.is_dir():
        for meta in sorted(MODELOS.glob("*.meta.json")):
            try:
                conteudo = json.loads(meta.read_text(encoding="utf-8"))
            except (OSError, ValueError):
                continue
            if conteudo.get("feature_version") == FEATURE_VERSION_V3:
                intrusos.append(meta.name)
    assert not intrusos, (
        f"modelo v3 dentro do catalogo do v2: {intrusos}. "
        "O caminho de 25 features vai tentar carregar isto ao vivo."
    )


def test_o_destino_do_v3_tem_dono_explicito():
    """Prova negativa do namespace: um caminho arbitrario nao passa.

    Sem esta verificacao, `MODELOS_V3` poderia voltar a apontar para
    `Python/models` numa refatoracao e so a inferencia ao vivo o diria.
    """
    assert Path(MODELOS_V3).name == "models_v3"