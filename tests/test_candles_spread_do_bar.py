# -*- coding: utf-8 -*-
"""O spread do bar chega ao contrato de features — e so onde ele existe.

A REGRA, escrita como regra e nao como palavra: *se a origem manda o spread do
bar, ele chega ao payload; se nao manda, o payload nao inventa.*

MEDIDO em 01/12/2026: o `MqlRates` do MT5 traz `spread` (pontos) e
`mt5_gateway._candle_row` o descartava. O `26F-v3` treina com `Spread_Rel` e o
`retorno_liquido`, entao sem a coluna a derivacao produz NaN em toda a serie e
a inferencia recusa por "features incompletas": o modelo publicado ficaria
inalcancavel para sempre e o operador leria "IA sem modelo" (AGENTS #5 — o
defeito estava do lado de quem consome, nao do modelo).

O que este arquivo mede, em tres camadas, com o caso negativo de cada uma:

1. `_candle_row` (linha DICT, o formato que o bridge do MT5 entrega):
   publica `spread`; sem `spread` na origem a chave fica `None`, nunca `0.0`.
2. `_columnar_candle_rows` (payload por COLUNAS): a coluna nomeada `spread`
   nao pode ser perdida so porque o payload veio transposto.
3. Fim a fim: payload do gateway -> `_fonte_do_contrato(com_spread=True)` ->
   `train_v3.acrescentar_features_v3` produz `Spread_Rel` com valor real.

`0.0` seria pior que `None`: `Spread_Rel = Spread / rolling(50).mean()` com
Spread zerado da 0/0 e o `dropna` apaga a janela inteira — a falta de dado
viraria "sem sinal" em vez de recusa com motivo.
"""
from __future__ import annotations

import pandas as pd
import pytest

import backend.mt5_gateway as gw
from backend import ai_inference as ai

#: Base fixa: qualquer valor serve, o que importa e o passo de 5 min (M5).
_BASE = 1_794_542_700


def _raw_colunar(n: int = 200, spreads: list | None = None) -> dict:
    """Payload no formato COLUNAR (listas paralelas), como o bridge transpoe."""
    valores = spreads if spreads is not None else [30 + (i % 5) for i in range(n)]
    return {
        "time": [_BASE + i * 300 for i in range(n)],
        "open": [3900.0 + i * 0.01 for i in range(n)],
        "high": [3901.0 + i * 0.01 for i in range(n)],
        "low": [3899.0 + i * 0.01 for i in range(n)],
        "close": [3900.5 + i * 0.01 for i in range(n)],
        "volume": [100.0 + i for i in range(n)],
        "spread": valores,
    }


def _raw_linhas(n: int = 3, spreads: list | None = None) -> dict:
    """Payload no formato de LINHAS: `{"candles": [{...}, ...]}`."""
    valores = spreads if spreads is not None else [31 + i for i in range(n)]
    return {
        "candles": [
            {
                "time": _BASE + i * 300,
                "open": 3900.0 + i,
                "high": 3901.0 + i,
                "low": 3899.0 + i,
                "close": 3900.5 + i,
                "volume": 100.0 + i,
                "spread": valores[i],
            }
            for i in range(n)
        ]
    }


# --------------------------------------------------- camada 1: linha dict


def test_candle_row_publica_o_spread_que_a_corretora_mandou():
    """O campo que o `MqlRates` traz e que era descartado."""
    linha = gw._candle_row({"time": _BASE, "open": 1.0, "high": 1.1, "low": 0.9,
                            "close": 1.05, "volume": 7.0, "spread": 37})
    assert linha["spread"] == pytest.approx(37.0)


def test_candle_row_sem_spread_devolve_none_e_nao_zero():
    """PROVA NEGATIVA: ausencia na origem nao pode virar `0.0`.

    `0.0` e um valor plausivel (ha bar com spread zero) e por isso e o pior
    preenchimento possivel: passaria por dado real e produziria `Spread_Rel`
    NaN em silencio. Ausente tem de ser `None`.
    """
    linha = gw._candle_row({"time": _BASE, "open": 1.0, "high": 1.1, "low": 0.9,
                            "close": 1.05, "volume": 7.0})
    assert "spread" in linha, "a chave tem de existir no contrato, com valor nulo"
    assert linha["spread"] is None
    assert linha["spread"] != 0.0


# ----------------------------------------------- camada 2: payload colunar


def test_payload_colunar_nao_perde_a_coluna_spread():
    """O payload transposto tambem carrega o spread do bar."""
    resposta = gw._candles_from_raw(
        "mt5", "metals", "XAUUSD", _raw_colunar(5, [30, 31, 32, 33, 34]), "M5"
    )
    assert resposta["count"] == 5
    assert [c["spread"] for c in resposta["candles"]] == [30.0, 31.0, 32.0, 33.0, 34.0]


def test_payload_colunar_sem_spread_nao_inventa_a_coluna():
    """PROVA NEGATIVA da camada colunar: sem a coluna, valor nulo."""
    cru = _raw_colunar(3)
    cru.pop("spread")
    resposta = gw._candles_from_raw("mt5", "metals", "XAUUSD", cru, "M5")
    assert resposta["count"] == 3
    assert all(c["spread"] is None for c in resposta["candles"])


def test_payload_de_linhas_leva_o_spread_ate_o_fim():
    """O formato `{"candles": [...]}` e o que o bridge do MT5 usa."""
    resposta = gw._candles_from_raw(
        "mt5", "metals", "XAUUSD", _raw_linhas(3, [40, 41, 42]), "M5"
    )
    assert [c["spread"] for c in resposta["candles"]] == [40.0, 41.0, 42.0]


def test_linha_posicional_nao_adivinha_indice_de_spread():
    """PROVA NEGATIVA: linha posicional nao nomeia campo, entao nao chuta.

    Ha venue que manda turnover na setima posicao. Chutar `data[6]` como
    spread seria presuncao com cara de dado — e o v3 treinaria/inferiria com
    um numero de outra grandeza.
    """
    linha = gw._candle_row([_BASE, 1.0, 1.1, 0.9, 1.05, 7.0, 123456.0])
    assert linha["close"] == pytest.approx(1.05)
    assert linha["spread"] is None


# ------------------------------------------------------ camada 3: fim a fim


def test_o_spread_do_gateway_alimenta_o_spread_rel_do_v3():
    """Do payload do gateway ao `Spread_Rel`: o dado nao se perde no caminho.

    Sem a coluna `Spread`, `acrescentar_features_v3` produz `Spread_Rel` NaN e
    `dropna` esvazia a base — a inferencia recusa. Aqui a prova e positiva
    (valor real) e negativa (sem spread, a razao nao existe).
    """
    from Python.ai import train_v2 as t
    from Python.ai import train_v3 as t3

    spreads = [30 + (i % 5) for i in range(200)]
    resposta = gw._candles_from_raw(
        "mt5", "metals", "XAUUSD", _raw_colunar(200, spreads), "M5"
    )
    assert resposta["count"] == 200

    base = ai._fonte_do_contrato(pd.DataFrame(resposta["candles"]), com_spread=True)
    assert "Spread" in base.columns, "o gateway entregou spread e ele se perdeu"
    assert float(base["Spread"].iloc[-1]) == pytest.approx(34.0)

    # O caminho real do gateway e `reamostrar` -> `construir_features` ->
    # `acrescentar_features_v3` (ver `ai_inference._features_v3`). Usar so
    # `reamostrar` aqui mediria um caminho que nao existe.
    janela = t.reamostrar(base, "M5")
    derivado = t3.acrescentar_features_v3(t.construir_features(janela))
    razao = derivado["Spread_Rel"].dropna()
    assert len(razao) > 100, f"Spread_Rel ficou quase toda nula: {len(razao)} linhas"
    assert (razao > 0).all()

    # Prova negativa do mesmo caminho: sem spread na origem, nenhum valor e
    # inventado. A coluna existe (forma uniforme do contrato) e e toda nula;
    # `0.0` seria pior que nulo, porque passaria por spread real.
    sem_spread = _raw_colunar(200, spreads)
    sem_spread.pop("spread")
    resposta_seca = gw._candles_from_raw("mt5", "metals", "XAUUSD", sem_spread, "M5")
    base_seca = ai._fonte_do_contrato(
        pd.DataFrame(resposta_seca["candles"]), com_spread=True
    )
    assert "Spread" in base_seca.columns
    assert base_seca["Spread"].isna().all(), "o gateway inventou spread que nao veio"
    derivado_seco = t3.acrescentar_features_v3(
        t.construir_features(t.reamostrar(base_seca, "M5"))
    )
    assert derivado_seco["Spread_Rel"].dropna().empty, (
        "sem spread na origem o Spread_Rel tem de ficar nulo em toda a serie"
    )
