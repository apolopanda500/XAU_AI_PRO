# -*- coding: utf-8 -*-
"""Saneia o dataset.csv vivo: separa linha boa de linha corrompida.

POR QUE ESTE SCRIPT EXISTE, E POR QUE ANTES DE TREINAR
=======================================================
MEDIDO em 01/12/2026 no `MQL5/Files/Data/dataset.csv` vivo:
39.381 linhas, **2.115 malformadas (5,37%)**. Elas estao em toda a primeira
metade do arquivo, porque nasceram antes do P1.3683 (o trinco exclusivo da
escrita, v1.2.259). Depois do trinco, as 199 linhas seguintes ao checkpoint
deram **0 malformadas (0,00%)** — a correcao funciona, o passado e que ficou.

O `scripts/limpar_dataset.py` NAO resolve isto: ele aceita qualquer linha com
`len(partes) >= 7` e filtra por simbolo plausivel e por `Close > 0`. Uma linha
truncada em 9 campos passa pelo filtro dele, porque `partes[1]` ainda e o
simbolo e `partes[5]` ainda e um preco. O `DataEngineXAU` tambem e tolerante
de proposito (`on_bad_lines="skip"`, gate de ano, coerencia numerica), e
tolerante NAO e o mesmo que limpo: o treino recebe a linha que sobrou depois
do `dropna`, que pode ter o `Close` de uma barra e o `Spread` de outra.

Aqui o criterio e o LAYOUT, nao a tolerancia: 15 campos, tempo com forma de
tempo e ano plausivel, OHLC positivo e coerente. O que nao passa vai para a
quarentena com o motivo escrito, nunca e apagado em silencio.

O QUE ELE NAO FAZ
=================
Nao escreve no `dataset.csv`. O arquivo esta aberto em permanencia pelas 13
instancias do EA, que so fazem append; reescreve-lo por fora corromperia a
escrita que ja esta em curso. O resultado vai para um arquivo NOVO, no mesmo
layout de 15 colunas que o `DataEngineXAU` le e que o `scripts/treinar_ia.py`
ja varre sozinho pelo glob `dataset_mt5_*.csv`.

Nao treina, nao publica modelo, nao fala com a corretora e nao toca em ordem.

USO
====
    .\\.venv\\Scripts\\python.exe scripts\\sanear_dataset.py --simular
    .\\.venv\\Scripts\\python.exe scripts\\sanear_dataset.py
    .\\.venv\\Scripts\\python.exe scripts\\sanear_dataset.py --fontes "C:\\...\\dataset.csv"
"""
from __future__ import annotations

import argparse
import gzip
import os
import sys
from collections import Counter
from datetime import datetime, timedelta
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
if str(RAIZ) not in sys.path:
    sys.path.insert(0, str(RAIZ))

APP = Path(
    os.environ.get("APPDATA", str(Path.home()))
) / "MetaQuotes" / "Terminal" / "D0E8209F77C8CF37AD8BF550E51FF075" / "MQL5"
DATA = APP / "Files" / "Data"
BACKUP = APP / "Files" / "Backup"

#: Layout do produtor: `AI/DataLogger.mqh` grava 15 campos, sem cabecalho.
COLUNAS = 15

#: Indices no CSV. Time e Symbol nao sao numericos; OHLC sao os 4 seguintes.
I_TIME, I_SYMBOL = 0, 1
I_O, I_H, I_L, I_C, I_V, I_SPREAD = 2, 3, 4, 5, 6, 7

SEPARADORES = (".", "-", "/")


def detectar_encoding(caminho: Path) -> str:
    """UTF-16 LE (produtor atual) ou UTF-8/ANSI (legado), decidido por BOM.

    MEDIDO: `dataset.csv` e `FILE_UNICODE` (UTF-16 LE + BOM). Lido como UTF-8,
    `AUDUSD` vira ` A U D U S D ` e o filtro de simbolo reprova o arquivo
    inteiro — foi o que produziu o "677.011 lidas, 0 mantidas" de 02/10/2026.
    """
    with caminho.open("rb") as fh:
        amostra = fh.read(64)
    if amostra[:2] == b"\xff\xfe":
        return "utf-16"
    if amostra[:2] == b"\xfe\xff":
        return "utf-16"
    if amostra[:3] == b"\xef\xbb\xbf":
        return "utf-8-sig"
    return "utf-8"


def abrir_texto(caminho: Path):
    if str(caminho).lower().endswith(".gz"):
        return gzip.open(caminho, "rt", encoding="utf-8", errors="replace", newline="")
    return caminho.open("r", encoding=detectar_encoding(caminho), errors="replace", newline="")


def numero(texto: str) -> float | None:
    try:
        valor = float(texto)
    except (TypeError, ValueError):
        return None
    # `nan` e `inf` passam por `float()` e envenenam qualquer media a jusante.
    if valor != valor or valor in (float("inf"), float("-inf")):
        return None
    return valor


def tempo_de(texto: str) -> datetime | None:
    """`YYYY.MM.DD HH:MM:SS`, a forma que o `DataLogger` grava.

    Aceita `.`, `-` e `/` porque o dataset antigo e o export do MT5 usam
    separadores diferentes. A prova e a forma do campo, nunca o nome do ativo.
    """
    bruto = texto.strip()
    if len(bruto) != 19:
        return None
    sep = bruto[4]
    if sep not in SEPARADORES:
        return None
    if bruto[7] != sep or bruto[10] not in (" ", "T") or bruto[13] != ":" or bruto[16] != ":":
        return None
    digitos = bruto.replace(sep, "").replace(" ", "").replace("T", "").replace(":", "")
    if not digitos.isdigit():
        return None
    try:
        return datetime(
            int(bruto[0:4]), int(bruto[5:7]), int(bruto[8:10]),
            int(bruto[11:13]), int(bruto[14:16]), int(bruto[17:19]),
        )
    except ValueError:
        return None


def simbolo_plausivel(nome: str) -> bool:
    """Nome de ativo por FORMA, nunca por lista.

    MEDIDO (01/11/2026, P1.49): filtrar por lista de nomes descartou 9 dos 16
    ativos operados em silencio. Preco sem cabecalho vira `Symbol` com forma
    numerica (`69.136`, `1.37933`) e cai aqui pela forma.
    """
    if not 3 <= len(nome) <= 20:
        return False
    if numero(nome) is not None:
        return False
    return all(c.isalnum() or c in "._#-" for c in nome)


def classificar(partes: list[str], agora: datetime) -> str:
    """Devolve `""` para linha boa, ou o motivo da recusa."""
    if len(partes) != COLUNAS:
        return f"campos={len(partes)}"
    momento = tempo_de(partes[I_TIME])
    if momento is None:
        return "time_forma"
    if not (2000 <= momento.year <= agora.year + 1):
        return "time_ano"
    simbolo = partes[I_SYMBOL].strip().upper()
    if not simbolo_plausivel(simbolo):
        return "simbolo"
    precos = []
    for indice in (I_O, I_H, I_L, I_C):
        valor = numero(partes[indice])
        if valor is None:
            return "preco_nao_numerico"
        if valor <= 0.0:
            return "preco_nao_positivo"
        precos.append(valor)
    abertura, maxima, minima, fecho = precos
    if maxima < minima:
        return "high_menor_que_low"
    if not (minima <= abertura <= maxima) or not (minima <= fecho <= maxima):
        return "ohlc_fora_da_faixa"
    for indice in (I_V, I_SPREAD, 8, 9, 10, 11, 12, 13, 14):
        if numero(partes[indice]) is None:
            return "indicador_nao_numerico"
    return ""


def main() -> int:
    for fluxo in (sys.stdout, sys.stderr):
        try:
            fluxo.reconfigure(encoding="utf-8", errors="replace")
        except (AttributeError, ValueError):
            pass

    hoje = f"{datetime.now():%Y%m%d}"
    parser = argparse.ArgumentParser(description="Saneia o dataset.csv com quarentena")
    parser.add_argument("--fontes", default="", help="CSVs de entrada separados por virgula")
    parser.add_argument("--saida", default=str(DATA / f"dataset_mt5_{hoje}_frota.csv"))
    parser.add_argument("--quarentena", default=str(BACKUP / f"dataset_quarentena_{hoje}.txt"))
    parser.add_argument("--simular", action="store_true", help="mede sem gravar")
    parser.add_argument(
        "--minimo", type=int, default=0,
        help="linhas boas minimas por simbolo para entrar na saida (0 = sem minimo)",
    )
    args = parser.parse_args()

    if args.fontes:
        fontes = [Path(x.strip()) for x in args.fontes.split(",") if x.strip()]
    else:
        fontes = [DATA / "dataset.csv"]

    existentes = [f for f in fontes if f.exists()]
    if not existentes:
        print("NENHUMA FONTE EXISTE: " + ", ".join(str(f) for f in fontes))
        return 1

    agora = datetime.now()
    validas: dict[tuple[str, str], list[str]] = {}
    motivos: Counter = Counter()
    por_simbolo: Counter = Counter()
    total = 0

    quarentena = None if args.simular else Path(args.quarentena).open("w", encoding="utf-8", newline="\n")
    try:
        for origem in existentes:
            antes = total
            with abrir_texto(origem) as fh:
                for numero_linha, bruta in enumerate(fh, start=1):
                    linha = bruta.rstrip("\r\n")
                    if not linha.strip():
                        continue
                    total += 1
                    partes = linha.split(",")
                    motivo = classificar(partes, agora)
                    if motivo:
                        motivos[motivo] += 1
                        if quarentena is not None:
                            quarentena.write(f"{origem.name}:{numero_linha}|{motivo}|{linha}\n")
                        continue
                    chave = (partes[I_TIME].strip(), partes[I_SYMBOL].strip().upper())
                    validas[chave] = partes
                    por_simbolo[chave[1]] += 1
            print(f"  lido {origem.name}: {total - antes:,} linhas")
    finally:
        if quarentena is not None:
            quarentena.close()

    # Dedup por (Time, Symbol) mantendo a ultima, igual ao `escrever` do
    # `exportar_dataset_mt5.py`: a mesma barra vista duas vezes e a mesma barra.
    if args.minimo > 0:
        aprovados = {s for s, q in por_simbolo.items() if q >= args.minimo}
        descartados_minimo = {s: q for s, q in por_simbolo.items() if q < args.minimo}
        finais = {k: v for k, v in validas.items() if k[1] in aprovados}
    else:
        descartados_minimo = {}
        finais = validas

    ordenadas = [finais[k] for k in sorted(finais, key=lambda k: (k[1], k[0]))]
    boas = len(ordenadas)
    ruins = sum(motivos.values())

    print("\n=== SANEAMENTO ===")
    print(f"lidas:        {total:,}")
    print(f"boas:         {boas:,}  ({boas / max(total, 1) * 100:.2f}%)")
    print(f"recusadas:    {ruins:,}  ({ruins / max(total, 1) * 100:.2f}%)")
    print(f"simbolos:     {len(por_simbolo)}")
    if motivos:
        print("\n--- MOTIVOS DE RECUSA ---")
        for motivo, qtd in motivos.most_common():
            print(f"  {motivo:24} {qtd:>8,}")
    if descartados_minimo:
        print("\n--- SIMBOLO ABAIXO DO MINIMO ---")
        for simbolo, qtd in sorted(descartados_minimo.items(), key=lambda x: -x[1]):
            print(f"  {simbolo:12} {qtd:>8,}")

    print("\n--- POR SIMBOLO (top 30) ---")
    for simbolo, qtd in por_simbolo.most_common(30):
        print(f"  {simbolo:12} {qtd:>8,}")

    if args.simular:
        print("\nSIMULACAO: nada gravado.")
        return 0

    destino = Path(args.saida)
    destino.parent.mkdir(parents=True, exist_ok=True)
    temporario = destino.with_suffix(destino.suffix + ".tmp")
    with temporario.open("w", encoding="utf-8", newline="\n") as fh:
        for partes in ordenadas:
            if len(partes) != COLUNAS:  # pragma: no cover - guarda de layout
                raise ValueError(f"linha com {len(partes)} campos: {partes!r}")
            fh.write(",".join(partes) + "\n")
    temporario.replace(destino)

    print(f"\nsaida limpa:  {destino}  ({destino.stat().st_size:,} bytes)")
    print(f"quarentena:   {args.quarentena}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
