# -*- coding: utf-8 -*-
"""Retreina a IA com o pipeline corrigido e so publica o que passa na porta.

Uso:
    .\\.venv\\Scripts\\python.exe scripts\\treinar_ia.py --symbol XAUUSD
    .\\.venv\\Scripts\\python.exe scripts\\treinar_ia.py --todos --dry-run
    .\\.venv\\Scripts\\python.exe scripts\\treinar_ia.py --symbol XAUUSD --feature-set v3

Diferencas em relacao ao `Python/pipeline.py` antigo:
  - o timeframe e reamostrado em codigo (o dataset so tem M5)
  - o alvo nao vaza futuro (piso de ATR expansivo)
  - ha purga de lookahead na fronteira do split
  - as 4 features KCI, zeradas no dataset, sao derivadas da serie
  - nada e publicado sem advantage minima sobre o palpite
"""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

import joblib
import numpy as np
import pandas as pd

RAIZ = Path(__file__).resolve().parent.parent
for caminho in (RAIZ, RAIZ / "Python"):
    if str(caminho) not in sys.path:
        sys.path.insert(0, str(caminho))

from Python.ai import train_v2 as t  # noqa: E402
from Python.ai import train_v3 as t3  # noqa: E402
from data.data_engine_xau import DataEngineXAU  # noqa: E402

DATA = Path(
    r"C:\Users\Micro\AppData\Roaming\MetaQuotes\Terminal"
    r"\D0E8209F77C8CF37AD8BF550E51FF075\MQL5\Files\Data"
)
MODELOS = RAIZ / "Python" / "models"
#: Os modelos do conjunto 26F-v3 vivem FORA do catalogo de producao.
#: `Python/ai_inference.py` monta as 25 features do v2 e le
#: `Python/models/*.meta.json`; um `.pkl` v3 ali dentro rebenta a inferencia
#: ao vivo com "Feature names should match those that were passed during fit"
#: (medido 01/12/2026) e nao declara `edge_min`, que e a porta do catalogo v2.
#: O v3 chega ao EA por FICHEIRO (`Data\prediction_<SYMBOL>.json`). Migrar o
#: contrato do gateway/in-process para as 26 features e trabalho coordenado;
#: nao acontece como efeito colateral de treinar.
MODELOS_V3 = RAIZ / "Python" / "models_v3"
VERSAO_APP = "1.2.0"

# Timeframes faz sentido treinar a partir de uma base M5.
TIMEFRAMES = ["M5", "M15", "H1", "H4"]


def carregar(caminhos: list[Path]) -> pd.DataFrame:
    """Une varios datasets, dedup por (Time, Symbol) mantendo o mais recente."""
    partes = []
    for caminho in caminhos:
        if not caminho.exists():
            print(f"  ! ignorado (nao existe): {caminho.name}")
            continue
        engine = DataEngineXAU(caminho)
        df = engine.load()
        if df is None or df.empty:
            continue
        df = df.assign(_origem=caminho.name)
        partes.append(df)
        print(f"  + {caminho.name}: {len(df):,} linhas")
    if not partes:
        raise SystemExit("Nenhum dataset carregavel.")
    tudo = pd.concat(partes, ignore_index=True)
    antes = len(tudo)
    tudo = tudo.drop_duplicates(subset=["Time", "Symbol"], keep="last").reset_index(drop=True)
    print(f"  = {len(tudo):,} linhas unicas (dedup removeu {antes - len(tudo):,})")
    return tudo


# Banda de plausibilidade da barra contra o preco do PROPRIO simbolo.
# MEDIDO 11/11/2026 no journal dos 15 graficos: USDBRL trazia 7 barras de 810
# com valores 89657.89780..89658.77740 contra um par que vale 5.62, e USDCOP
# trazia 2270000.00000 e 1.39000 dentro de uma serie de 3312.72. O EA ja
# descarta essas barras (banda de 25% em Indicators/VolatilityFilter e em
# Core/SignalCore, P1.3596/P1.3598). O pipeline Python TEM de fazer o mesmo:
# treinar sobre barras que o EA nunca produz deixa o feature_hash a descrever
# um mundo que nao existe em producao.
SANE_TOL_PCT = 0.25
SANE_JANELA = 500


def sanear_barras(base: pd.DataFrame, simbolo: str) -> pd.DataFrame:
    """Descarta barras fora da banda de 25% em volta do preco do simbolo.

    A referencia e a mediana CORRENTE dos fechos (janela de 500 barras, sempre
    deslocada para tras): uma serie de 16 meses tem tendencia legitima e um
    preco unico de referencia cortaria historico real junto com as barras
    corrompidas. Sem o deslocamento a barra julgaria a si propria.
    """
    if base.empty:
        return base
    fecho = pd.to_numeric(base["Close"], errors="coerce")
    referencia = fecho.rolling(SANE_JANELA, min_periods=20).median().shift(1).bfill().ffill()
    referencia = referencia.where(referencia > 0.0, fecho.abs())
    piso = referencia * (1.0 - SANE_TOL_PCT)
    teto = referencia * (1.0 + SANE_TOL_PCT)

    alto = pd.to_numeric(base["High"], errors="coerce")
    baixo = pd.to_numeric(base["Low"], errors="coerce")
    sanas = (
        (fecho > 0.0) & (alto > 0.0) & (baixo > 0.0) & (alto >= baixo)
        & (fecho >= piso) & (fecho <= teto)
        & (alto >= piso) & (alto <= teto)
        & (baixo >= piso) & (baixo <= teto)
    ).fillna(False)

    descartadas = int((~sanas).sum())
    if descartadas:
        exemplo = base.loc[~sanas].head(3)
        valores = ", ".join("%.5f" % float(v) for v in exemplo["Close"].tolist())
        print(
            f"  [SANE] {simbolo} | descartadas={descartadas} de {len(base)}"
            f" | exemplos de fecho={valores}"
        )
    return base.loc[sanas].reset_index(drop=True)


def evidencia_predicao(resultado) -> float:
    """Retorno por sinal em ATR quando medido; senao o edge do feature-set v2.

    O v3 (train_v3) mede dinheiro em ATR por sinal. O v2 so mede accuracy e
    reporta o edge sobre o palpite. Comparar os dois pelo mesmo numero seria
    comparar escalas diferentes, por isso o v2 cai no edge.
    """
    expectancy = getattr(resultado, "expectancy", None)
    if expectancy is not None:
        return float(expectancy)
    return float(resultado.edge or 0.0)


def escolher_predicao(resultados, timeframe: str):
    """Devolve (simbolo, resultado) do MELHOR resultado PUBLICAVEL do timeframe.

    Devolve None quando nenhum passou na porta de qualidade. Nunca devolve o
    ultimo da lista: era esse o defeito do P1-B, um ficheiro por simbolo
    escrito no mesmo destino, com o ultimo a apagar os anteriores.
    """
    candidatos = escolher_por_simbolo(resultados, timeframe)
    if not candidatos:
        return None
    return max(candidatos, key=lambda item: evidencia_predicao(item[1]))


def escolher_por_simbolo(resultados, timeframe: str) -> list[tuple[str, object]]:
    """Um resultado PUBLICAVEL por simbolo, no timeframe pedido.

    O consumidor real e o EA: `AI/AIConnector.mqh` (l.1507) le
    `Data\\prediction_<SYMBOL>.json`, um ficheiro POR SIMBOLO. Um unico
    `prediction.json` com o melhor simbolo do lote deixaria os outros 12 sem
    leitura -- dois lados do mesmo dado com nomes diferentes, que e o defeito
    mais caro deste projecto (AGENTS.md §5).

    Escolha dentro do simbolo: o de maior evidencia; empate resolvido pela
    ordem de `resultados`, que e estavel. Simbolo sem resultado publicavel
    simplesmente nao aparece -- e nao se escreve ficheiro inerte por cima de
    um modelo vivo.
    """
    melhores: dict[str, object] = {}
    for simbolo, resultado in resultados:
        if resultado.timeframe != timeframe or not resultado.publicavel:
            continue
        actual = melhores.get(simbolo)
        if actual is None or evidencia_predicao(resultado) > evidencia_predicao(actual):
            melhores[simbolo] = resultado
    return list(melhores.items())


def main() -> int:
    parser = argparse.ArgumentParser(description="Retreino da IA com porta de qualidade")
    parser.add_argument("--symbol", default="XAUUSD")
    parser.add_argument("--todos", action="store_true", help="treina todos os simbolos do dataset")
    parser.add_argument(
        "--simbolos",
        default="",
        help="lista explicita separada por virgula (ex.: EURUSD,GBPUSD). "
        "Treina so esses, sem carregar simbolo de layout misto do dataset antigo.",
    )
    parser.add_argument(
        "--fontes",
        default="",
        help="CSVs explicitos separados por virgula. Vazio usa os datasets "
        "padrao (legacy, dataset.csv e dataset_mt5_*.csv). Serve para treinar "
        "sobre um export fresco, sem misturar dataset antigo.",
    )
    parser.add_argument("--timeframes", default=",".join(TIMEFRAMES))
    parser.add_argument("--min-edge", type=float, default=t.PUBLICACAO_MIN_EDGE)
    parser.add_argument("--min-amostras", type=int, default=300)
    parser.add_argument(
        "--feature-set",
        choices=("v2", "v3"),
        default="v2",
        help="v2 = as 25 features de producao (inclui 9 niveis de preco, que "
        "uma arvore nao extrapola). v3 = 26 features estacionarias de "
        "train_v3.py. O padrao e v2 para nao mudar o resultado de uma chamada "
        "antiga; a producao continua no contrato de 25 features.",
    )
    parser.add_argument(
        "--gate",
        choices=("edge", "expectancy"),
        default=None,  # P1-D: None = nao pedida; resolve-se pela feature-set (ver [PORTA] no arranque).
        help="Porta de publicacao. expectancy = dinheiro: retorno futuro em "
        "ATR ja descontado o spread, positivo em >= 4/5 dobras e com minimo "
        "de sinais. edge = accuracy - classe maioritaria (porta antiga, so "
        "se aplica ao feature-set v2).",
    )
    parser.add_argument(
        "--min-expectancy",
        type=float,
        default=0.0,
        help="Expectancy liquida minima por dobra, em unidades de ATR. "
        "0.0 exige apenas que a chamada pague o custo.",
    )
    parser.add_argument(
        "--min-sinais",
        type=int,
        default=300,
        help="Sinais minimos por dobra, para a expectancy nao ser um "
        "acidente de poucas barras.",
    )
    parser.add_argument("--dry-run", action="store_true", help="nao grava modelo nem prediction")
    parser.add_argument("--escrever-prediction", action="store_true")
    parser.add_argument(
        "--prediction-tf",
        default="M5",
        help="timeframe da prediction.json. Padrao M5, que e o timeframe em que "
        "o produto roda. Se nao houver modelo publicado nele, o arquivo sai "
        "com available=false e signal NEUTRAL — a IA fica inerte e o motivo "
        "fica escrito, em vez de servir sinal de outro timeframe.",
    )
    args = parser.parse_args()

    sys.stdout.reconfigure(encoding="utf-8", errors="replace")

    print("datasets:")
    if args.fontes:
        fontes = [Path(x.strip()) for x in args.fontes.split(",") if x.strip()]
    else:
        fontes = [DATA / "dataset_legacy_20260910_1730.csv", DATA / "dataset.csv"]
        fontes += sorted(DATA.glob("dataset_mt5_*.csv"))
        # .csv.gz entra na mesma lista: e o mesmo dataset comprimido para nao
        # encher o disco (11/11/2026). DataEngineXAU descomprime em memoria, e
        # a dedup por (Time, Symbol) resolve o caso de existirem os dois.
        # O arquivo legado so existe em .gz (higiene de disco de 11/11/2026 deu
        # esse nome ao .csv de 140 MB). A lista antiga procurava
        # "dataset_legacy_20260910_1730.csv" e por isso NAO o encontrava:
        # medido 01/12/2026, ele tem 645 671 linhas boas de 2026-01 a 2026-08
        # e era o maior bloco de historico legitimo ficando fora do treino.
        fontes += sorted(DATA.glob("dataset_legacy_*.csv.gz"))
        fontes += sorted(DATA.glob("dataset_mt5_*.csv.gz"))
    df = carregar(fontes)

    if args.simbolos:
        simbolos = [s.strip().upper() for s in args.simbolos.split(",") if s.strip()]
    elif args.todos:
        simbolos = sorted(df["Symbol"].dropna().unique())
    else:
        simbolos = [args.symbol]
    timeframes = [x.strip() for x in args.timeframes.split(",") if x.strip()]

    # --- P1-D: a porta que se pede e a porta que corre. ---
    # Antes desta resolucao o --gate era aceito e depois ignorado em silencio:
    # com feature-set v2 as dobras nao medem dinheiro, logo a porta por
    # expectancy nao e aplicavel e o treino caia na porta por edge sem o dizer.
    # Nenhum limiar muda aqui; muda a HONESTIDADE do que se imprime.
    porta_aplicavel = "expectancy" if args.feature_set == "v3" else "edge"
    if args.gate is None:
        args.gate = porta_aplicavel
        print(f"[PORTA] nao pedida | feature-set={args.feature_set} | efectiva={args.gate}")
    elif args.gate != porta_aplicavel:
        print(f"[PORTA] ATENCAO: --gate {args.gate} NAO se aplica ao feature-set"
              f" {args.feature_set} | a correr com a porta por {porta_aplicavel}")
        args.gate = porta_aplicavel
    else:
        print(f"[PORTA] pedida={args.gate} | feature-set={args.feature_set} | efectiva={args.gate}")

    MODELOS.mkdir(parents=True, exist_ok=True)
    resumo: list[dict] = []
    publicados = 0
    # Guarda o melhor resultado por timeframe, para a prediction sair do modelo
    # com melhor evidence — e nao do primeiro da lista.
    resultados_treino: list[tuple[str, object]] = []

    for simbolo in simbolos:
        base = df[df["Symbol"].astype(str).str.upper() == simbolo.upper()]
        base = base.sort_values("Time").reset_index(drop=True)
        # As barras de outra escala sao descartadas ANTES do treino, com a
        # mesma banda de 25% que o EA aplica ao vivo.
        base = sanear_barras(base, simbolo)
        # Ponto do simbolo derivado da propria serie: o dataset nao traz
        # symbol_info. Sem este valor o alvo era treinado SEM descontar o
        # spread -- `train_v2.treinar` so aplica `custo_rel_de_spread` quando
        # recebe `ponto` (train_v2.py L520) e este script nunca o passava.
        ponto = t3.inferir_ponto(base["Close"]) if len(base) else 0.0
        if ponto > 0.0:
            print(f"  [PONTO] {simbolo} = {ponto:g} (derivado da serie)")
        else:
            print(f"  [PONTO] {simbolo} = 0 (nao estimavel: alvo sem custo)")
        if base.empty:
            print(f"\n{simbolo}: sem barras sanas no dataset")
            continue
        if base.empty:
            # serie vazia ja recusada acima, depois do saneamento
            continue
        print(f"\n=== {simbolo} ({len(base):,} candles M5) ===")
        print(
            f"{'tf':<5}{'acc':>8}{'f1':>8}{'edge':>9}{'exp':>9}{'sinais':>7}"
            f"{'treino':>9}{'teste':>8}  disposicao"
        )
        for tf in timeframes:
            if args.feature_set == "v3":
                r = t3.treinar_v3(
                    base, simbolo, tf,
                    min_amostras=args.min_amostras,
                    ponto=ponto,
                    min_expectancy=args.min_expectancy,
                    min_sinais=args.min_sinais,
                )
            else:
                # P1-D (DELTA 03/12): o aviso de porta subiu para o arranque e e
                # impresso UMA vez, fora do laco. Dentro do laco so aparecia no
                # primeiro simbolo/timeframe e podia nunca aparecer (se o primeiro
                # simbolo fosse recusado antes). O treino nao mudou.
                r = t.treinar(
                    base, simbolo, tf,
                    min_amostras=args.min_amostras,
                    min_edge=args.min_edge,
                    ponto=ponto,
                )
            if not r.Treinou:
                print(f"{tf:<5}{'-':>8}{'-':>8}{'-':>9}{'-':>9}{'-':>9}{'-':>7}{'-':>8}  REPROVADO: {r.motivo}")
                resumo.append({"symbol": simbolo, "timeframe": tf, "publicavel": False, "motivo": r.motivo})
                continue
            situacao = "PUBLICADO" if r.publicavel else f"reprovado ({r.motivo})"
            exp = getattr(r, "expectancy", None)
            exp = 0.0 if exp is None else float(exp)
            sinais = int(getattr(r, "sinais", 0) or 0)
            print(
                f"{tf:<5}{r.accuracy:>8.4f}{r.f1:>8.4f}{r.edge:>+9.4f}"
                f"{exp:>+9.4f}{sinais:>7}{r.treino:>9}{r.teste:>8}  {situacao}"
            )
            if r.folds:
                marcas = " ".join("%+.3f" % f["edge"] for f in r.folds)
                print(f"      folds(edge): {marcas}   estavel={r.estavel}")
                if any("expectancy" in f for f in r.folds):
                    marcas = " ".join("%+.3f" % f["expectancy"] for f in r.folds)
                    contagem = " ".join(str(f["sinais"]) for f in r.folds)
                    print(f"      folds(exp ATR): {marcas}   sinais: {contagem}")
            resumo.append(
                {"symbol": simbolo, "timeframe": tf, "publicavel": r.publicavel,
                 "accuracy": r.accuracy, "f1": r.f1, "edge": r.edge,
                 "expectancy": getattr(r, "expectancy", None),
                 "sinais": getattr(r, "sinais", 0),
                 "motivo": r.motivo}
            )
            if r.publicavel:
                publicados += 1
            if args.dry_run:
                continue
            # Grava sempre, mas o `publicable` fica nos metadados: um revisor
            # humano ve a razao da reprovacao em vez de um arquivo ausente.
            pasta = MODELOS_V3 if args.feature_set == "v3" else MODELOS
            pasta.mkdir(parents=True, exist_ok=True)
            joblib.dump(r.modelo, pasta / f"{simbolo}_{tf}.pkl")
            (pasta / f"{simbolo}_{tf}.meta.json").write_text(
                json.dumps(r.meta, indent=2, ensure_ascii=False), encoding="utf-8"
            )
            resultados_treino.append((simbolo, r))

    if args.escrever_prediction and resultados_treino:
        # O comentario de `resultados_treino` promete "o melhor resultado por
        # timeframe", mas este bloco escrevia DENTRO do laco de simbolos: um
        # ficheiro por simbolo no mesmo destino, o ultimo vencia e apagava os
        # anteriores. Agora a escolha e explicita (escolher_por_simbolo) e o
        # destino tem o NOME QUE O EA LE: `Data\prediction_<SYMBOL>.json`
        # (AI\AIConnector.mqh l.1507). `prediction.json`, o nome sugerido por
        # Core\PathManager.mqh, nao tem leitor de producao -- escrever nele
        # deixaria a IA inerte sem erro nenhum a vista.
        construtor = t3.montar_prediction_v3 if args.feature_set == "v3" else t.montar_prediction
        por_simbolo = escolher_por_simbolo(resultados_treino, args.prediction_tf)
        if not por_simbolo:
            no_tf = [(s, r) for s, r in resultados_treino if r.timeframe == args.prediction_tf]
            print(
                f"\nprediction NAO escrita: nenhum dos {len(no_tf)} resultados"
                f" em {args.prediction_tf} passou na porta de qualidade."
            )
            for simbolo, r in no_tf:
                print(f"  {simbolo}: {r.motivo}")
            print(
                "  Escrever um ficheiro inerte por cima de um modelo vivo"
                " desligaria a IA do simbolo sem que nada tivesse piorado."
            )
        for simbolo, r in por_simbolo:
            base = df[df["Symbol"].astype(str).str.upper() == simbolo.upper()]
            base = base.sort_values("Time").reset_index(drop=True)
            # A mesma banda de 25% que o EA aplica ao vivo: a ultima barra
            # nao pode vir de uma serie que o terminal jamais produziria.
            base = sanear_barras(base, simbolo)
            pred = construtor(r, base, VERSAO_APP)
            destino = DATA / f"prediction_{simbolo.upper()}.json"
            destino.write_text(json.dumps(pred, indent=2, ensure_ascii=False), encoding="utf-8")
            estado = "SINAL" if pred["available"] else "INERTE (available=false)"
            print(
                f"\n{destino.name} <- {simbolo} {r.timeframe}: {estado}"
                f" (melhor de {len(resultados_treino)} resultados,"
                f" evidencia {evidencia_predicao(r):+.4f})"
            )
            print(f"  signal={pred['signal']} confianca={pred['confidence']} motivo={pred['reason']}")
    total = len(resumo)
    print("\n" + "=" * 66)
    print(f"publicados: {publicados} de {total} combinacoes")
    if not publicados:
        print("Nenhum modelo passou na porta de qualidade.")
        print("Isso e o resultado correto: melhor sem sinal do que com sinal ruim.")
        return 0
    print("Modelos reprovados ficam gravados com publicable=false e o motivo.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
