# -*- coding: utf-8 -*-
"""ETAPA 19 - alvo/features/porta corrigidos (26F-v3).

PORQUE ESTE MODULO EXISTE (medido em 01/12/2026, nao suposto)
--------------------------------------------------------------
O pipeline `train_v2` reprovou 21 de 21 combinacoes medidas (XAUUSD, EURUSD,
AUDUSD, BTCUSD, DOGEUSD, ETHUSD). A investigacao encontrou tres defeitos, todos
lidos no codigo:

 1. NOVE das 25 features de `train_v2.FEATURES` sao NIVEIS de preco absolutos
    (Open, High, Low, Close, Volume, Spread, ATR, KCI_VD, Volume_MA). Uma
    RandomForest divide por limiares e NAO extrapola: treinada nos precos de um
    periodo e testada num periodo com precos fora desse intervalo, a arvore nao
    tem onde cortar. Num instrumento com tendencia isto apaga o sinal. Medido:
    tirar so esses niveis melhorou o edge_acc em 4 de 4 combinacoes
    (XAUUSD M5 -0.0509 -> -0.0267; XAUUSD H1 -0.0448 -> -0.0158;
     EURUSD M5 -0.0736 -> -0.0379; EURUSD H1 -0.0044 -> +0.0004).

 2. O ALVO NAO DESCONTAVA CUSTO. `scripts/treinar_ia.py` nunca passava `ponto`
    a `train_v2.treinar`, portanto `custo_rel_de_spread` nunca era aplicado
    (`train_v2.py` L520: `if ponto else None`). O modelo era treinado a prever
    movimentos menores que o spread -- impossiveis de negociar.

 3. A PORTA MEDIA A COISA ERRADA. O criterio era `accuracy - classe
    maioritaria >= +0.05`. Mas accuracy e maximizada por prever SEMPRE a classe
    maioritaria, logo um gerador de sinal que se abstem na maioria das barras
    tem accuracy abaixo do palpite POR CONSTRUCAO. A porta rejeitava sempre o
    unico tipo de modelo que serve para negociar. Medido no XAUUSD M5: uma
    chamada selectiva com expectancy liquida +0.176 ATR em 967 sinais era
    "reprovada" porque no resto das barras o modelo se abstinha.

O QUE ESTE MODULO MUDA
----------------------
 a) `FEATURES_V3` (26) -- todas estacionarias/escala-livres: retornos,
    distancias normalizadas por ATR, racios, z-scores. Nenhum nivel absoluto.
 b) `inferir_ponto` -- o `point` do simbolo e derivado da propria serie
    (e sempre 10^-digits), para o alvo poder descontar o spread.
 c) `gate_expectancy` -- a publicacao passa a exigir DINHEIRO: expectancy
    liquida positiva em >= 4/5 folds e um minimo de sinais. A accuracy fica
    como metrica REPORTADA, nao como criterio.

O QUE ESTE MODULO NAO FAZ
-------------------------
 - Nao altera `train_v2.FEATURES`, `feature_contract.FEATURES` nem
   `model_registry.FEATURE_VERSION`. `backend/backtest.py` e o gateway de
   inferencia consomem a lista de 25 e o `model.pkl` em producao foi treinado
   com ela; mudar a lista global quebraria a inferencia ao vivo. O v3 e
   OPT-IN e convive com o v2.
 - Nao escreve a predicao sozinho. `montar_prediction_v3` monta o JSON que o
   EA le (`Data\\prediction_<SYMBOL>.json`), mas quem escreve e
   `scripts/treinar_ia.py --escrever-prediction`. O caminho gateway/in-processo
   continua no contrato de 25 features do v2: migrar gateway + registry para o
   v3 e trabalho coordenado, nao efeito colateral de treinar.
 - Nao promete edge. Se o gate reprovar, a resposta correcta e nao publicar.
"""
from __future__ import annotations

from dataclasses import dataclass
from datetime import datetime, timezone
from typing import Any

import numpy as np
import pandas as pd

from . import train_v2 as t
from backend.asset_classes import classe_de

FEATURE_VERSION_V3 = "26F-v3"

#: Horizonte do retorno liquido usado no gate. O alvo usa `LOOKAHEAD`, que no
#: M5 e 1 barra -- curto demais para pagar o spread e por isso o expectancy
#: sairia negativo por construção. O gate avalia a operacao real (algumas
#: barras de detencao), nao o tick seguinte.
HORIZONTE_LIQ_MINIMO = 3

#: Limiar de probabilidade que define "o modelo chamou direcao".
LIMIAR_SINAL = 0.45

#: Janela das estatisticas rotativas usadas nas features v3.
JANELA_Z = 100

#: Fraccao minima da serie que o PRIMEIRO fold do walk-forward tem de
#: ver no treino. MEDIDO 01/12/2026: com `min_amostras` (300) o fold 1 do
#: XAUUSD M5 treinava com 300 de 113 326 barras, chamava 44% das barras e
#: era negativo em 4 de 4 sementes. Esse fold nao media o modelo, media a
#: falta de dados -- e consumia a tolerancia de 1 dobra da porta.
FRACAO_TREINO_INICIAL = 0.20

FEATURES_V3: list[str] = [
    # momentum, tudo em retorno ou em multiplos de ATR
    "Ret1", "Ret3", "Ret5", "Ret10", "Move_Norm",
    # volatilidade e forma da barra, divididas pelo ATR do proprio momento
    "ATR_Pct", "Body_ATR", "Range_ATR", "Upper_ATR", "Lower_ATR",
    "ClosePos", "Gap_ATR",
    # posicao relativa a referencia movel
    "EMA_Dist", "Trend20",
    # osciladores ja limitados por construcao
    "RSI", "RSI_Diff", "ADX", "ADX_Change",
    "KDI_PLUS", "KDI_MINUS", "KDI_Diff",
    # z-scores (media/desvio rotativos, deslocados no passado)
    "KCI_MAIN_Z", "KCI_VD_Z",
    # volume e custo relativos a si mesmos
    "Vol_Ratio", "Vol_Z", "Spread_Rel",
]


def feature_hash_v3() -> str:
    import hashlib

    return hashlib.sha256("|".join(FEATURES_V3).encode("utf-8")).hexdigest()[:16]


def _zscore(serie: pd.Series, janela: int = JANELA_Z) -> pd.Series:
    """Z-score com estatisticas ROTATIVAS.

    Nao usa a media/desvio da serie inteira: isso seria olhar para o futuro
    (o valor de hoje normalizado por estatisticas que ainda nao existiam).
    """
    mu = serie.rolling(janela, min_periods=max(5, janela // 5)).mean()
    sd = serie.rolling(janela, min_periods=max(5, janela // 5)).std()
    return (serie - mu) / sd.replace(0.0, np.nan)


def inferir_ponto(close: pd.Series) -> float:
    """Passo minimo de preco do simbolo, estimado da propria serie.

    O `point` de um simbolo do MT5 e sempre uma potencia de 10 negativa
    (0.01 no XAUUSD, 0.00001 no EURUSD, 0.001 nos pares com JPY). Estimar da
    serie evita uma tabela de digitos que envelhece: o pipeline recebe CSVs de
    contas e simbolos diferentes e nao tem `symbol_info` do terminal.

    Devolve 0.0 quando a serie nao permite estimar -- e nesse caso o alvo sai
    sem custo, como antes, em vez de sair com um custo inventado.
    """
    valores = np.unique(np.round(np.asarray(close, dtype=float), 10))
    difs = np.diff(valores)
    difs = difs[difs > 0.0]
    if difs.size == 0:
        return 0.0
    bruto = float(np.quantile(difs, 0.01))
    if not np.isfinite(bruto) or bruto <= 0.0:
        return 0.0
    return float(10.0 ** round(float(np.log10(bruto))))


def acrescentar_features_v3(df: pd.DataFrame) -> pd.DataFrame:
    """Recebe a saida de `train_v2.construir_features` e acrescenta as v3.

    Reutiliza de proposito as colunas ja derivadas la (BodySize, RangeSize,
    sombras, ATR_Pct, RSI, ADX, KDI_*) em vez de as recalcular: duas
    implementacoes do mesmo indicador divergem com o tempo.
    """
    d = df.copy()
    fecho = d["Close"].astype(float)
    atr = d["ATR"].astype(float).replace(0.0, np.nan)
    volume = d["Volume"].astype(float)
    ema20 = fecho.ewm(span=20, adjust=False, min_periods=20).mean()

    d["Ret1"] = fecho.pct_change(1)
    d["Ret3"] = fecho.pct_change(3)
    d["Ret5"] = fecho.pct_change(5)
    d["Ret10"] = fecho.pct_change(10)
    d["Move_Norm"] = (fecho - fecho.shift(1)) / atr
    d["Body_ATR"] = d["BodySize"].astype(float) / atr
    d["Range_ATR"] = d["RangeSize"].astype(float) / atr
    d["Upper_ATR"] = d["UpperShadow"].astype(float) / atr
    d["Lower_ATR"] = d["LowerShadow"].astype(float) / atr
    d["ClosePos"] = (fecho - (d["High"].astype(float) + d["Low"].astype(float)) / 2.0) / atr
    d["Gap_ATR"] = (d["Open"].astype(float) - fecho.shift(1)) / atr
    d["EMA_Dist"] = (fecho - ema20) / atr
    d["Trend20"] = (fecho - fecho.shift(20)) / atr
    d["KCI_MAIN_Z"] = _zscore(d["KCI_MAIN"].astype(float))
    d["KCI_VD_Z"] = _zscore(d["KCI_VD"].astype(float))
    vol_ma = volume.rolling(20, min_periods=5).mean().replace(0.0, np.nan)
    d["Vol_Ratio"] = volume / vol_ma
    d["Vol_Z"] = _zscore(volume)
    spread_ma = d["Spread"].astype(float).rolling(50, min_periods=10).mean().replace(0.0, np.nan)
    d["Spread_Rel"] = d["Spread"].astype(float) / spread_ma
    return d


def retorno_liquido(base: pd.DataFrame, timeframe: str, custo: pd.Series | None) -> pd.Series:
    """Retorno futuro em unidades de ATR, JA LIQUIDO do custo de spread.

    E o unico numero que decide se ha dinheiro a ganhar. Positivo significa que
    a barra pagou o custo de entrar e sair; negativo significa que o movimento
    nao chegou para o spread, por muito bonita que seja a accuracy.
    """
    h = max(HORIZONTE_LIQ_MINIMO, int(t.LOOKAHEAD.get(timeframe, 1)))
    atr_rel = (base["ATR"].astype(float) / base["Close"].astype(float)).clip(lower=1e-9)
    liquido = (base["Close"].astype(float).shift(-h) / base["Close"].astype(float) - 1.0) / atr_rel
    if custo is not None:
        liquido = liquido - (custo.astype(float) / atr_rel)
    return liquido


def walk_forward_v3(
    base: pd.DataFrame,
    liquido: pd.Series,
    feats: list[str] | None = None,
    min_amostras_treino: int = 500,
    n_folds: int = t.N_FOLDS,
    seed: int = 42,
    limiar: float = LIMIAR_SINAL,
) -> list[dict[str, Any]]:
    """Igual ao walk_forward do v2, mas mede DINHEIRO por fold.

    Mantem accuracy e edge (para poder comparar com o historico) e acrescenta,
    por fold: numero de sinais, cobertura, precisao direccional e expectancy
    liquida. Sem isto nao se sabe se o dinheiro aparece em todas as dobras ou
    numa so.
    """
    from sklearn.ensemble import RandomForestClassifier
    from sklearn.metrics import accuracy_score

    cols = feats or FEATURES_V3
    folds: list[dict[str, Any]] = []
    total = len(base)
    if total < min_amostras_treino + 200:
        return folds
    passo = (total - min_amostras_treino) // n_folds
    for k in range(n_folds):
        fim_treino = min_amostras_treino + k * passo
        ini_teste = fim_treino + 10  # purga
        fim_teste = min(total, ini_teste + passo)
        if fim_treino < 200 or fim_teste - ini_teste < 50:
            continue
        x_train = base[cols].iloc[:fim_treino]
        y_train = base["Target"].iloc[:fim_treino].astype(int)
        x_test = base[cols].iloc[ini_teste:fim_teste]
        y_test = base["Target"].iloc[ini_teste:fim_teste].astype(int)
        modelo = RandomForestClassifier(
            n_estimators=200, max_depth=10, min_samples_leaf=5,
            class_weight="balanced", random_state=seed + k, n_jobs=-1,
        )
        modelo.fit(x_train, y_train)
        acc = float(accuracy_score(y_test, modelo.predict(x_test)))
        palpite = float(y_test.value_counts(normalize=True).max()) if len(y_test) else 0.0

        entrada: dict[str, Any] = {
            "fold": k + 1,
            "accuracy": acc,
            "baseline": palpite,
            "edge": acc - palpite,
            "train": int(len(x_train)),
            "test": int(len(x_test)),
            "sinais": 0,
            "cobertura": 0.0,
            "precisao": 0.0,
            "expectancy": 0.0,
        }
        proba = modelo.predict_proba(x_test)
        indice = {int(c): i for i, c in enumerate(modelo.classes_)}
        if 2 in indice:
            pu = proba[:, indice[2]]
            lq = liquido.iloc[ini_teste:fim_teste].to_numpy(dtype=float)
            selecao = pu >= limiar
            n = int(np.count_nonzero(selecao))
            entrada["sinais"] = n
            entrada["cobertura"] = n / max(1, len(pu))
            if n:
                entrada["precisao"] = float((lq[selecao] > 0.0).mean())
                entrada["expectancy"] = float(lq[selecao].mean())
        folds.append(entrada)
    return folds


def gate_expectancy(
    folds: list[dict[str, Any]],
    min_expectancy: float = 0.0,
    min_sinais: int = 300,
) -> tuple[bool, str]:
    """Porta de publicacao por DINHEIRO, nao por accuracy.

    Exige, em >= MIN_FOLDS_POSITIVOS folds, dois coisas ao mesmo tempo:
      - expectancy liquida acima de `min_expectancy` (retorno futuro em ATR ja
        descontado o spread); e
      - pelo menos `min_sinais` sinais, para o numero nao ser um acidente de
        tres barras nem o resultado de escolher o fold mais ruidoso.
    """
    if not folds:
        return False, "sem folds para validar"
    expes = [float(f.get("expectancy", 0.0)) for f in folds]
    sinais = [int(f.get("sinais", 0)) for f in folds]
    validos = [e for e, n in zip(expes, sinais) if e > min_expectancy and n >= min_sinais]
    detalhe = (
        "expectancy por fold: " + " ".join("%+.4f" % e for e in expes)
        + f" | sinais por fold: {' '.join(str(n) for n in sinais)}"
        + f" | {len(validos)}/{len(folds)} folds com expectancy > {min_expectancy:+.4f} e >= {min_sinais} sinais"
    )
    if len(validos) < t.MIN_FOLDS_POSITIVOS:
        return False, f"sem dinheiro consistente entre folds: {detalhe}"
    return True, detalhe


@dataclass
class ResultadoV3:
    symbol: str
    timeframe: str
    Treinou: bool = False
    accuracy: float | None = None
    f1: float | None = None
    palpite: float = 1 / 3
    edge: float | None = None
    expectancy: float | None = None
    sinais: int = 0
    publicavel: bool = False
    motivo: str = ""
    treino: int = 0
    teste: int = 0
    modelo: Any = None
    folds: list[dict[str, Any]] = None  # type: ignore[assignment]
    estavel: bool = False
    meta: dict[str, Any] = None  # type: ignore[assignment]

    def __post_init__(self) -> None:
        if self.folds is None:
            self.folds = []
        if self.meta is None:
            self.meta = {}


def treinar_v3(
    df: pd.DataFrame,
    symbol: str,
    timeframe: str = "M5",
    min_amostras: int = 800,
    seed: int = 42,
    ponto: float | None = None,
    min_expectancy: float = 0.0,
    min_sinais: int = 300,
    limiar: float = LIMIAR_SINAL,
) -> ResultadoV3:
    """Treina com alvo que paga o spread, features estacionarias e porta por dinheiro."""
    from sklearn.ensemble import RandomForestClassifier
    from sklearn.metrics import accuracy_score, f1_score

    resultado = ResultadoV3(symbol=symbol, timeframe=timeframe)
    if timeframe not in t.MINUTOS_TIMEFRAME:
        resultado.motivo = f"timeframe nao suportado: {timeframe}"
        return resultado
    if df is None or df.empty:
        resultado.motivo = "sem dados"
        return resultado

    base = t.reamostrar(df, timeframe)
    if base is None or base.empty:
        resultado.motivo = "serie vazia apos reamostragem"
        return resultado

    base = acrescentar_features_v3(t.construir_features(base))
    ponto_ef = float(ponto) if ponto else inferir_ponto(base["Close"])
    custo = t.custo_rel_de_spread(base, ponto_ef) if ponto_ef > 0.0 else None
    base = t.construir_target(base, t.LOOKAHEAD.get(timeframe, 1), custo_rel=custo)
    base = base.replace([np.inf, -np.inf], np.nan).dropna(subset=FEATURES_V3)

    liquido = retorno_liquido(base, timeframe, custo)
    base = base.assign(_liq=liquido).dropna(subset=["_liq"]).reset_index(drop=True)

    if len(base) < min_amostras:
        resultado.motivo = f"amostras insuficientes: {len(base)} (minimo {min_amostras})"
        return resultado

    x = base[FEATURES_V3]
    y = base["Target"].astype(int)
    fronteira = int(len(x) * 0.8)
    purga = 10
    fim_treino = max(0, fronteira - purga)
    inicio_teste = min(len(x), fronteira + purga)
    if fim_treino < 100 or (len(x) - inicio_teste) < 50:
        resultado.motivo = (
            f"serie curta demais para split com purga: "
            f"treino={fim_treino} teste={len(x) - inicio_teste}"
        )
        return resultado

    x_train, y_train = x.iloc[:fim_treino], y.iloc[:fim_treino]
    x_test, y_test = x.iloc[inicio_teste:], y.iloc[inicio_teste:]

    modelo = RandomForestClassifier(
        n_estimators=300, max_depth=10, min_samples_leaf=5,
        class_weight="balanced", random_state=seed, n_jobs=-1,
    )
    modelo.fit(x_train, y_train)

    predito = modelo.predict(x_test)
    acc = float(accuracy_score(y_test, predito))
    f1 = float(f1_score(y_test, predito, average="weighted"))
    palpite = float(y_test.value_counts(normalize=True).max()) if len(y_test) else 0.0
    edge = acc - palpite

    # Expectancy da divisao unica (mesma leitura do walk_forward, para coerencia)
    exp_unica = 0.0
    sinais_unica = 0
    proba = modelo.predict_proba(x_test)
    indice = {int(c): i for i, c in enumerate(modelo.classes_)}
    if 2 in indice:
        pu = proba[:, indice[2]]
        lq = base["_liq"].iloc[inicio_teste:].to_numpy(dtype=float)
        selecao = pu >= limiar
        sinais_unica = int(np.count_nonzero(selecao))
        if sinais_unica:
            exp_unica = float(lq[selecao].mean())

    resultado.Treinou = True
    resultado.accuracy = acc
    resultado.f1 = f1
    resultado.palpite = palpite
    resultado.edge = edge
    resultado.expectancy = exp_unica
    resultado.sinais = sinais_unica
    resultado.treino = len(x_train)
    resultado.teste = len(x_test)

    # O primeiro fold tem de treinar sobre uma fraccao real da serie.
    min_treino_folds = max(int(min_amostras), int(len(base) * FRACAO_TREINO_INICIAL))
    folds = walk_forward_v3(base, base["_liq"], min_amostras_treino=min_treino_folds,
                            seed=seed, limiar=limiar)
    passou, detalhe = gate_expectancy(folds, min_expectancy=min_expectancy, min_sinais=min_sinais)
    resultado.folds = folds
    resultado.estavel = passou
    resultado.publicavel = bool(passou)
    if not passou:
        resultado.motivo = detalhe

    resultado.meta = {
        "symbol": symbol,
        "timeframe": timeframe,
        "feature_version": FEATURE_VERSION_V3,
        "feature_hash": feature_hash_v3(),
        "feature_count": len(FEATURES_V3),
        "algorithm": "RandomForestClassifier",
        "ponto_estimado": ponto_ef,
        "limiar_sinal": limiar,
        "metrics": {
            "accuracy": acc,
            "f1_score": f1,
            "baseline": palpite,
            "edge": edge,
            "expectancy": exp_unica,
            "sinais": sinais_unica,
            "train_samples": len(x_train),
            "test_samples": len(x_test),
            "purged": purga,
            "folds": folds,
            "gate_expectancy": passou,
        },
        "publicable": resultado.publicavel,
        "publish_reason": resultado.motivo,
        "min_expectancy": min_expectancy,
        "min_sinais": min_sinais,
        "min_treino_folds": min_treino_folds,
        "train_date": datetime.now(timezone.utc).isoformat(),
    }
    resultado.modelo = modelo
    return resultado


# ------------------------------------------------------------- predicao


def montar_prediction_v3(
    resultado: ResultadoV3,
    df: pd.DataFrame,
    versao_app: str = "1.2.0",
    limiar: float = LIMIAR_SINAL,
) -> dict[str, Any]:
    """Monta o JSON de predicao v3 no MESMO esquema de chaves do v2.

    O consumidor e `AI/AIConnector.mqh::ParsePredictionJSON`, que le symbol,
    signal, available, reason, price, buy, sell, score, confidence, prob_buy,
    prob_sell, model_version, model_id, feature_hash, timestamp_utc,
    algorithm, train_date, dataset_version e metrics. Este modulo escreve todas
    as chaves que dependem do modelo; `timestamp_utc` e do lado de quem serve o
    ficheiro.

    DUAS DIFERENCAS EM RELACAO AO v2, ambas por medicao:

    1. As features sao as 26 de `FEATURES_V3`, nao as 25 do contrato v2. O
       modelo publicado foi treinado com elas; montar as 25 aqui rebenta com
       "The feature names should match those that were passed during fit"
       (medido em 01/12/2026, `train_v2.montar_prediction` sobre um modelo v3).

    2. O sinal e BUY ou NEUTRAL. O gate do v3 mediu APENAS o lado BUY (classe 2,
       pu >= limiar); um SELL sairia de argmax, isto e, de uma classe que nunca
       foi validada. Publicar isso seria pior do que nao publicar sinal.
    """
    ultimo = df.iloc[-1]
    preco = float(ultimo["Close"])
    atr = float(ultimo.get("ATR", 0.0))
    model_id = f"random_forest_v3_{resultado.symbol}_{resultado.timeframe}"

    base: dict[str, Any] = {
        "symbol": resultado.symbol,
        # A classe vem do catalogo do projeto (backend/asset_classes.py), nunca
        # do nome do simbolo -- regra 3 do AGENTS.md.
        "category": classe_de(resultado.symbol),
        "signal": "NEUTRAL",
        "confidence": 0.0,
        "score": 0.0,
        "buy": 0.0,
        "sell": 0.0,
        "prob_buy": 0.0,
        "prob_sell": 0.0,
        "risk": "VERY_HIGH",
        "model": "random_forest_v3",
        "model_version": versao_app,
        "model_id": model_id,
        "feature_version": FEATURE_VERSION_V3,
        "feature_hash": feature_hash_v3(),
        "feature_count": len(FEATURES_V3),
        "feature_set": "v3",
        "timeframe": resultado.timeframe,
        "price": preco,
        "atr": atr,
        "available": False,
        "edge": resultado.edge,
        "accuracy": resultado.accuracy,
        "expectancy": resultado.expectancy,
        "sinais": resultado.sinais,
        "limiar_sinal": limiar,
        "reason": resultado.motivo or "modelo nao publicado",
        "generated_at": datetime.now(timezone.utc).isoformat(),
    }

    if not resultado.Treinou or not resultado.publicavel or resultado.modelo is None:
        return base

    modelo = resultado.modelo
    base_tf = t.reamostrar(df, resultado.timeframe)
    if base_tf is None or base_tf.empty:
        base["reason"] = "serie vazia apos reamostragem: sinal nao emitido"
        return base
    ultima = acrescentar_features_v3(t.construir_features(base_tf)).iloc[[-1]][FEATURES_V3]
    if not np.isfinite(ultima.to_numpy(dtype=float)).all():
        # Alvo mais honesto que preencher com zero: uma feature constante no
        # treino e um valor inventado na inferencia sao mundos diferentes.
        base["reason"] = "features v3 indisponiveis na ultima barra (NaN): sinal nao emitido"
        return base

    probs = modelo.predict_proba(ultima)[0]
    indice = {int(c): i for i, c in enumerate(modelo.classes_)}
    p_buy = float(probs[indice[2]]) if 2 in indice else 0.0
    p_sell = float(probs[indice[0]]) if 0 in indice else 0.0
    p_neutral = float(probs[indice[1]]) if 1 in indice else 0.0
    chamou = p_buy >= limiar

    base.update(
        {
            "signal": "BUY" if chamou else "NEUTRAL",
            "confidence": round(p_buy * 100.0, 1),
            "score": round(p_buy * 100.0, 1),
            # As probabilidades publicadas sao as do modelo (nenhum valor
            # inventado). O lado SELL nao e validado, mas tambem nao e usado:
            # `AIEngine.mqh::GetAIEngineSignal` so consulta as probabilidades
            # quando `AI_Signal` vem VAZIO; com o texto "NEUTRAL" explicito a
            # decisao e 0 e nenhuma probabilidade a inverte (v1.2.245/P1.3677).
            "buy": p_buy,
            "sell": p_sell,
            "prob_buy": p_buy,
            "prob_sell": p_sell,
            "prob_neutral": p_neutral,
            "risk": "LOW" if p_buy >= 0.85 else "MEDIUM" if chamou else "HIGH",
            "available": True,
            "reason": (
                "modelo v3 publicado: expectancy %+.4f ATR em %d sinais "
                "(lado SELL nao validado neste feature-set)"
                % (resultado.expectancy or 0.0, resultado.sinais)
            ),
        }
    )
    return base


#: Features de producao que este modulo NAO toca. Existe para que um teste ou
#: um revisor veja, num unico sitio, que a migracao vive num modulo a parte.
FEATURES_PRODUCAO_INTOCADAS = t.FEATURES
