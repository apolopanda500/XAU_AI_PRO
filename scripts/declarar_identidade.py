"""A identidade do EA e a ARVORE de fontes, nunca o binario.

O QUE ESTAVA ERRADO
===================
O criterio declarado ate 01/12/2026 era o MD5 do `.ex5` (D-139/D-141).
MEDIDO: QUATRO binarios sairam da MESMA arvore de fontes congelada — 116
ficheiros, nenhum `mtime` posterior ao build declarado — todos com
`Result: 0 errors, 0 warnings`:

    #1  01/12 22:36:07Z  1.170.452  8CF324069D122D1C3A8DB2E41DE1961A  declarado
    #2  01/12 23:57:38Z  1.166.978  E63FACF1FB33FE71F761BD502DC523E5  suite (CLI)
    #3  02/12 00:03:50Z  1.169.702  39517FC6FC64EB4C4FC6C5524D5CBCE7  MCP
    #4  02/12 00:05:15Z  1.170.496  D1432E9DD9BD76DD10EAE2D6CF358B67  MCP (sha256)

O compilador MQL5 nao e reprodutivel byte a byte. Um criterio que muda quando
o codigo NAO mudou nao mede identidade: mede o build daquele minuto. Pior, a
medicao invalidava a si mesma — `pytest tests/test_mql5_compila.py` compilava
a copia canonica e reescrevia o `.ex5` de producao a cada execucao.

O QUE ESTE SCRIPT MEDE
======================
    arvore_sha256      SHA-256 de (caminho relativo + SHA-256) de cada
                       `.mq5`/`.mqh`, ordenado por caminho. Cobre os 115
                       `.mqh`, que o `fonte_sha256` (so o `.mq5`) ignorava.
                       Ordenar por CAMINHO, e nao por `mtime`, e deliberado:
                       com a ordem por `mtime`, um `touch` sem alteracao de
                       conteudo muda a hash — falso negativo medido em
                       01/12/2026 no primeiro `medir_arvore_fontes.py`.
    arvore_ficheiros   quantos ficheiros entraram. Um arquivo A MAIS muda a
                       hash; sem este numero a hash poderia nao mudar.
    property_version   o `#property version` do `.mq5`.
    inputs_sha256      SHA-256 das linhas `Nome=Valor` ordenadas do conjunto
                       declarado de parametros (`inputs` no DECLARADO.json).
    EA_VERSION_STRING  o texto de `#define EA_VERSION_STRING` no fonte, para
                       comparar com `versao` sem abrir o ficheiro a mao.

O `.ex5` continua a ser medido — bytes, MD5, `mtime` — mas como OBSERVACAO do
build daquele evento, nunca como porta. Um binario diferente com a mesma
arvore e o MESMO codigo; a observacao serve para voltar a dizer qual binario
estava em disco quando o evento foi escrito.

Uso:
    python scripts/declarar_identidade.py --check
    python scripts/declarar_identidade.py --declarar --motivo "texto"

`--check` nao escreve nada e sai com 1 quando diverge. `--declarar` acrescenta
um EVENTO ao `historico_declaracoes` e NAO move a janela (D-186): os campos
`janela_*` sao copiados intactos e o script aborta se mudarem.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import sys
from datetime import datetime
from pathlib import Path
from typing import Any, Iterable, Mapping

#: Repositorio do app embutido no terminal: `MQL5\Files\XAU_AI_PRO`.
RAIZ = Path(__file__).resolve().parents[1]
#: Pasta de dados do terminal, mae de `MQL5`.
TERMINAL_MQL5 = RAIZ.parent.parent

EA_PADRAO = TERMINAL_MQL5 / "Experts" / "XAU_AI_PRO"
DECLARADO_PADRAO = EA_PADRAO / "EQUIPE" / "FORWARD" / "DECLARADO.json"
MQ5_NOME = "XAU_AI_PRO.mq5"
SUFIXOS = (".mq5", ".mqh")

#: O que PROVA identidade. Mudar qualquer um destes cinco e mudar o codigo.
CAMPOS_IDENTIDADE = (
    "arvore_sha256",
    "arvore_ficheiros",
    "property_version",
    "inputs_sha256",
    "versao",
)

#: O que apenas DESCREVE o build daquele evento. Divergir aqui nao reprova.
CAMPOS_OBSERVACAO = (
    "md5",
    "ex5_bytes",
    "ex5_mtime",
    "fonte_bytes",
    "fonte_sha256",
    "fonte_mtime",
)

#: Campos da janela forward congelada. Copiados intactos, nunca recalculados.
CAMPOS_JANELA = (
    "janela_congelada",
    "janela_dias",
    "janela_inicio_servidor",
    "janela_inicio_local",
    "janela_fim",
    "offset_servidor_h",
    "decisao_ancora",
)

#: `input [int|double|bool|string|datetime|enum Tipo|Tipo] Nome = valor;`
#: O prefixo e obrigatorio: sem ele a regex casaria `input` dentro de comentario
#: e devolveria nomes que nao existem.
RE_INPUT = re.compile(
    r"^\s*input\s+(?:[A-Za-z_][\w:]*\s+)+\s*([A-Za-z_]\w*)\s*(?:=|;|\[)",
    re.MULTILINE,
)
RE_PROPERTY_VERSION = re.compile(r'^\s*#property\s+version\s+"([^"]+)"', re.MULTILINE)
RE_EA_VERSION = re.compile(r'^\s*#define\s+EA_VERSION_STRING\s+"([^"]+)"', re.MULTILINE)

MOTIVO_PADRAO = "re-declaracao (a janela nao se move; este registo e o evento)"


# --------------------------------------------------------------------------- #
# Medicao
# --------------------------------------------------------------------------- #
def sha256_ficheiro(caminho: Path) -> str:
    """SHA-256 em hexadecimal maiusculo, lido em blocos de 1 MB."""
    digestor = hashlib.sha256()
    with open(caminho, "rb") as ficheiro:
        for bloco in iter(lambda: ficheiro.read(1 << 20), b""):
            digestor.update(bloco)
    return digestor.hexdigest().upper()


def md5_ficheiro(caminho: Path) -> str:
    """MD5 do binario, so como observacao do build. Nunca e criterio."""
    digestor = hashlib.md5()
    with open(caminho, "rb") as ficheiro:
        for bloco in iter(lambda: ficheiro.read(1 << 20), b""):
            digestor.update(bloco)
    return digestor.hexdigest().upper()


def _quando(mtime: float) -> str:
    return datetime.fromtimestamp(mtime).strftime("%d/%m/%Y %H:%M:%S")


def ficheiros_fonte(raiz: Path) -> list[Path]:
    """Todo `.mq5`/`.mqh` abaixo de `raiz`, ordenado por caminho relativo."""
    return sorted(
        (p for p in raiz.rglob("*") if p.is_file() and p.suffix.lower() in SUFIXOS),
        key=lambda p: p.relative_to(raiz).as_posix().lower(),
    )


def medir_arvore(raiz: Path) -> tuple[str, list[tuple[str, int, str]]]:
    """`(ARVORE_SHA256, [(caminho_relativo, bytes, sha256), ...])`.

    A ordem e por CAMINHO relativo, nunca por `mtime`: tocar num ficheiro sem
    mudar o conteudo tem de dar a MESMA hash.
    """
    acumulador = hashlib.sha256()
    linhas: list[tuple[str, int, str]] = []
    for caminho in ficheiros_fonte(raiz):
        relativo = caminho.relative_to(raiz).as_posix()
        digesto = sha256_ficheiro(caminho)
        linhas.append((relativo, caminho.stat().st_size, digesto))
        acumulador.update(relativo.encode("utf-8"))
        acumulador.update(digesto.encode("ascii"))
    return acumulador.hexdigest().upper(), linhas


def nomes_de_input(raiz: Path) -> set[str]:
    """Nomes de `input` declarados no fonte do EA (`raiz`), sem valores."""
    nomes: set[str] = set()
    for caminho in ficheiros_fonte(raiz):
        nomes.update(RE_INPUT.findall(caminho.read_text(encoding="utf-8", errors="replace")))
    return nomes


def inputs_sha256(entradas: Mapping[str, Any]) -> str:
    """Hash do CONJUNTO declarado de parametros, em linhas `Nome=Valor` ordenadas.

    MEDIDO 01/12/2026: o `inputs_sha256` anterior (96B3A9D6...) nao e
    reproduzivel por nenhuma serializacao deste dicionario — nove formas
    testadas, nenhuma casou. Foi substituido por este algoritmo declarado.
    """
    texto = "\n".join(f"{nome}={entradas[nome]}" for nome in sorted(entradas))
    return hashlib.sha256(texto.encode("utf-8")).hexdigest().upper()


def medir(raiz_ea: Path | str = EA_PADRAO, declarado: Mapping[str, Any] | None = None) -> dict[str, Any]:
    """Mede a identidade de `raiz_ea` e devolve um dicionario plano.

    `declarado` entra apenas para saber QUAL conjunto de parametros comparar;
    a arvore, o `.ex5` e a versao sao lidos do disco.
    """
    raiz_ea = Path(raiz_ea)
    declarado = declarado or {}
    mq5 = raiz_ea / MQ5_NOME
    ex5 = mq5.with_suffix(".ex5")

    arvore, linhas = medir_arvore(raiz_ea)
    texto_mq5 = mq5.read_text(encoding="utf-8", errors="replace") if mq5.is_file() else ""

    entradas = dict(declarado.get("inputs") or {})
    fonte = nomes_de_input(raiz_ea) if raiz_ea.is_dir() else set()

    propriedade = RE_PROPERTY_VERSION.search(texto_mq5)
    semanticos = RE_EA_VERSION.search(
        (raiz_ea / "Enterprise" / "VersionManager.mqh").read_text(encoding="utf-8", errors="replace")
        if (raiz_ea / "Enterprise" / "VersionManager.mqh").is_file()
        else texto_mq5
    )

    medido: dict[str, Any] = {
        "arvore_sha256": arvore,
        "arvore_ficheiros": len(linhas),
        "property_version": propriedade.group(1) if propriedade else None,
        "ea_version_string": semanticos.group(1) if semanticos else None,
        "versao": f"v{semanticos.group(1)}" if semanticos else None,
        "inputs_sha256": inputs_sha256(entradas) if entradas else None,
        "inputs_declarados": len(entradas),
        "inputs_fora_do_fonte": sorted(set(entradas) - fonte),
        "fonte_bytes": mq5.stat().st_size if mq5.is_file() else 0,
        "fonte_sha256": sha256_ficheiro(mq5) if mq5.is_file() else None,
        "fonte_mtime": _quando(mq5.stat().st_mtime) if mq5.is_file() else None,
        "ex5_bytes": ex5.stat().st_size if ex5.is_file() else 0,
        "md5": md5_ficheiro(ex5) if ex5.is_file() else None,
        "ex5_mtime": _quando(ex5.stat().st_mtime) if ex5.is_file() else None,
    }
    return medido


# --------------------------------------------------------------------------- #
# Comparacao
# --------------------------------------------------------------------------- #
def _normalizar(valor: Any) -> Any:
    """`v1.2.259` e `1.2.259` sao a mesma versao; `116` e `"116"` o mesmo numero."""
    if isinstance(valor, str):
        texto = valor.strip()
        if texto.lower().startswith("v") and texto[1:2].isdigit():
            texto = texto[1:]
        if re.fullmatch(r"\d+", texto):
            return int(texto)
        return texto
    return valor


def divergencias(medido: Mapping[str, Any], declarado: Mapping[str, Any]) -> list[str]:
    """O que PROVA que o codigo declarado nao esta em disco. Lista vazia = bate.

    `md5`, `ex5_bytes` e os `mtime` NAO entram aqui de proposito: sao
    observacao do build e mudam sem o codigo mudar.
    """
    problemas: list[str] = []
    for campo in CAMPOS_IDENTIDADE:
        esperado = declarado.get(campo)
        if esperado is None:
            problemas.append(
                f"{campo}: AUSENTE no DECLARADO.json — o criterio de identidade "
                "ainda nao foi re-declarado (correr --declarar)"
            )
            continue
        atual = medido.get(campo)
        if _normalizar(esperado) != _normalizar(atual):
            problemas.append(f"{campo}: declarado={esperado!r} medido={atual!r}")

    fora = list(medido.get("inputs_fora_do_fonte") or [])
    if fora:
        problemas.append(
            "inputs declarados que NAO existem no fonte (parametro renomeado ou "
            "removido sem re-declarar): " + ", ".join(fora[:8])
            + (f" (+{len(fora) - 8})" if len(fora) > 8 else "")
        )
    return problemas


def observacoes(medido: Mapping[str, Any], declarado: Mapping[str, Any]) -> list[str]:
    """O que mudou no build e NAO e divergencia. Serve para o relatorio."""
    notas: list[str] = []
    for campo in CAMPOS_OBSERVACAO:
        esperado = declarado.get(campo)
        atual = medido.get(campo)
        if esperado is not None and atual is not None and _normalizar(esperado) != _normalizar(atual):
            notas.append(f"{campo}: declarado={esperado!r} medido={atual!r}")
    return notas


# --------------------------------------------------------------------------- #
# Declaracao
# --------------------------------------------------------------------------- #
def evento(medido: Mapping[str, Any], declarado: Mapping[str, Any], motivo: str, quando: str) -> dict[str, Any]:
    """Um EVENTO com a mesma forma dos 40 anteriores, mais a identidade nova."""
    return {
        "quando": quando,
        "arvore_sha256": medido["arvore_sha256"],
        "arvore_ficheiros": medido["arvore_ficheiros"],
        "property_version": medido["property_version"],
        "ea_version_string": medido["ea_version_string"],
        "inputs_sha256": medido["inputs_sha256"],
        "md5": medido["md5"],
        "ex5_bytes": medido["ex5_bytes"],
        "fonte_sha256": medido["fonte_sha256"],
        "governanca_sha256": declarado.get("governanca_sha256"),
        "frota_ligada": declarado.get("frota_ligada_no_declarado"),
        "versao": medido["versao"] or declarado.get("versao"),
        "motivo": motivo,
    }


def declarar(
    caminho: Path | str,
    medido: Mapping[str, Any],
    motivo: str = MOTIVO_PADRAO,
    quando: str | None = None,
) -> dict[str, Any]:
    """Reescreve o DECLARADO.json com a identidade MEDIDA e mais um evento.

    A janela nao se move (D-186). Se os campos `janela_*` mudarem entre o que
    esta no ficheiro e o que sai daqui, aborta antes de gravar.
    """
    caminho = Path(caminho)
    declarado = json.loads(caminho.read_text(encoding="utf-8"))
    quando = quando or datetime.now().strftime("%d/%m/%Y %H:%M:%S")

    novo = dict(declarado)
    for campo in CAMPOS_IDENTIDADE:
        if medido.get(campo) is not None:
            novo[campo] = medido[campo]
    for campo in CAMPOS_OBSERVACAO:
        if medido.get(campo) is not None:
            novo[campo] = medido[campo]
    novo["ea_version_string"] = medido.get("ea_version_string")
    novo["declarado_em"] = quando[:16]
    novo["declarado_por"] = "MetaTrader Assistant"
    novo["criterio_identidade"] = (
        "D-186 revisado em 01/12/2026: identidade = arvore_sha256 (fontes "
        ".mq5/.mqh ordenados por caminho) + arvore_ficheiros + property_version "
        "+ inputs_sha256 + EA_VERSION_STRING. O MD5/bytes/mtime do .ex5 sao "
        "OBSERVACAO do build daquele evento: o compilador MQL5 nao e "
        "reprodutivel byte a byte (4 binarios do mesmo fonte congelado). "
        "Verificar com scripts/declarar_identidade.py --check."
    )
    novo["historico_declaracoes"] = list(declarado.get("historico_declaracoes") or [])
    novo["historico_declaracoes"].append(evento(medido, declarado, motivo, quando))

    for campo in CAMPOS_JANELA:
        if campo in declarado and novo.get(campo) != declarado.get(campo):
            raise RuntimeError(
                f"a janela forward mudaria em {campo}: {declarado.get(campo)!r} -> "
                f"{novo.get(campo)!r}. D-186 proibe mover a janela numa "
                "re-declaracao; nada foi gravado."
            )

    caminho.write_text(json.dumps(novo, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return novo


# --------------------------------------------------------------------------- #
# CLI
# --------------------------------------------------------------------------- #
def _imprimir(medido: Mapping[str, Any]) -> None:
    print(f"arvore_sha256    {medido['arvore_sha256']}")
    print(f"arvore_ficheiros {medido['arvore_ficheiros']}")
    print(f"property_version {medido['property_version']}")
    print(f"EA_VERSION_STRING {medido['ea_version_string']} (versao {medido['versao']})")
    print(f"inputs_sha256    {medido['inputs_sha256']} ({medido['inputs_declarados']} parametros)")
    print(
        f"OBSERVACAO .ex5   {medido['ex5_bytes']} B | md5 {medido['md5']} | {medido['ex5_mtime']}"
    )
    print(f"OBSERVACAO .mq5   {medido['fonte_bytes']} B | sha256 {medido['fonte_sha256']}")


def main(argv: Iterable[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Identidade do EA pela ARVORE de fontes.")
    parser.add_argument("--ea", default=str(EA_PADRAO), help="pasta do EA (por omissao a canonica)")
    parser.add_argument("--declarado", default=str(DECLARADO_PADRAO), help="caminho do DECLARADO.json")
    parser.add_argument("--check", action="store_true", help="so verifica; nao escreve nada")
    parser.add_argument("--declarar", action="store_true", help="re-declara (acrescenta um evento)")
    parser.add_argument("--motivo", default=MOTIVO_PADRAO, help="texto do evento")
    args = parser.parse_args(list(argv) if argv is not None else None)

    caminho_declarado = Path(args.declarado)
    if not caminho_declarado.is_file():
        print(f"ERRO: DECLARADO.json ausente: {caminho_declarado}")
        return 2
    declarado = json.loads(caminho_declarado.read_text(encoding="utf-8"))

    medido = medir(Path(args.ea), declarado)
    _imprimir(medido)

    problemas = divergencias(medido, declarado)
    notas = observacoes(medido, declarado)

    if notas:
        print("\nobservacao (nao reprova):")
        for nota in notas:
            print(f"  - {nota}")

    if problemas:
        print("\nDIVERGE:")
        for problema in problemas:
            print(f"  - {problema}")
    else:
        print("\nIDENTIDADE CONFERE: arvore, ficheiros, versao e parametros batem com o declarado.")

    if args.declarar:
        try:
            novo = declarar(caminho_declarado, medido, args.motivo)
        except RuntimeError as erro:
            print(f"\nABORTA: {erro}")
            return 3
        eventos = len(novo.get("historico_declaracoes") or [])
        print(f"\nDECLARADO: evento #{eventos} gravado; janela intacta (D-186).")
        return 0

    return 0 if not problemas else 1


if __name__ == "__main__":
    sys.exit(main())
