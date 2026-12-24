#!/usr/bin/env python3
"""Validacao estrita dos fontes MQL5 do repositorio.

PORQUE EXISTE (MEDIDO 04/12/2026)
---------------------------------
Nenhum workflow deste repositorio tocava em `.mq5`/`.mqh`. O `.ex5` nao e
versionado e nenhum job compila MQL5, portanto **um fonte quebrado passava o
CI inteiro**: o `ci.yml` corria segredos, Rust, frontend e node, e dizia
verde com o EA sem compilar. A compilacao de verdade exige MetaEditor64, que
nao existe num runner hospedado; o que este script faz e a parte que um
runner consegue provar, e que cobre a classe de defeito que passa calada:

  1. o ficheiro nao decodifica como UTF-8          -> MetaEditor nao abre;
  2. o ficheiro esta vazio / so com NUL            -> compila "nada";
  3. chaves, parenteses ou parenteses retos
     desbalanceados fora de string e comentario    -> erro de sintaxe;
  4. `#include "x.mqh"` que nao resolve            -> compila so na maquina
                                                     do autor (a grafia do
                                                     ficheiro e sensivel a
                                                     caixa no Linux, nao no
                                                     Windows);
  5. string ou comentario de bloco sem fechar      -> erro de sintaxe.

RESOLUCAO DE INCLUDE (a ordem que o MetaEditor usa)
---------------------------------------------------
`#include "x.mqh"` procura primeiro na pasta do ficheiro que inclui e depois
em `MQL5\\Include`. Os dois sitios sao medidos; `--include-root` acrescenta
raizes. O que o repositorio NAO vendoriza (a biblioteca padrao da MetaQuotes,
por exemplo `Trade/Trade.mqh`) tem de estar declarado em `--externos ARQUIVO`,
uma entrada por linha, com comentario a dizer porque. Sem essa declaracao o
include e erro: um `#include` com typo tem de reprovar, e e por isso que a
lista e literal, nao um curinga.

O QUE ESTE SCRIPT **NAO** PROVA
-------------------------------
Que o EA compila com 0 erros. Isso continua a ser
`pytest -q tests/test_mql5_compila.py` na maquina com MetaEditor64, e a
recompilar + reanexar no grafico. Chamar a isto "compilacao no CI" seria
mentira: aqui mede-se a ESTRUTURA, nao a semantica.

Uso:
    python .github/scripts/validate_mql5.py --root MQL5/Experts/XAU_AI_PRO \
        --include-root MQL5/Include --externos .github/mql5_includes_externos.txt

Saida: uma linha por erro; no fim, o resumo. Exit 0 = nenhum erro estrutural;
exit 1 = erro; exit 2 = nenhum fonte encontrado ou raiz de include invalida
(para o CI nao passar verde num checkout vazio, que e a mesma classe de
"teste que nao mede nada").
"""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

EXTENSOES = {".mq5", ".mqh", ".mq4", ".mqproj"}

_NORMAL = 0
_STRING = 1
_CHAR = 2
_LINHA = 3
_BLOCO = 4


class Erro:
    __slots__ = ("caminho", "linha", "mensagem")

    def __init__(self, caminho: Path, linha: int, mensagem: str) -> None:
        self.caminho = caminho
        self.linha = linha
        self.mensagem = mensagem

    def __str__(self) -> str:
        if self.linha <= 0:
            return f"{self.caminho}: {self.mensagem}"
        return f"{self.caminho}:{self.linha}: {self.mensagem}"


def _decodificar(caminho: Path) -> tuple[str | None, list[Erro]]:
    """Devolve o texto, ou None com o erro de encoding ja registado."""
    bruto = caminho.read_bytes()
    if not bruto:
        return None, [Erro(caminho, 0, "ficheiro vazio (0 bytes)")]
    # Um ficheiro zerado tem o MESMO tamanho do original (AGENTS.md par. 14):
    # aqui a medicao e direta, porque um .mq5 de NUL nao compila nada.
    if set(bruto) == {0}:
        return None, [Erro(caminho, 0, f"ficheiro de NUL ({len(bruto)} bytes)")]
    try:
        return bruto.decode("utf-8-sig"), []
    except UnicodeDecodeError as exc:
        return None, [
            Erro(
                caminho,
                0,
                f"nao decodifica como UTF-8 (byte {exc.start}: {exc.reason})",
            )
        ]


def _varrer(texto: str, caminho: Path) -> tuple[list[Erro], dict[str, int]]:
    """Percorre o texto uma vez: balanceamento, strings e linhas de #include.

    Ignorar string e comentario NAO e detalhe: um `{` dentro de uma string
    (mensagem de log, JSON montado a mao) nao abre bloco, e um `#include`
    dentro de comentario nao e include. Foi essa a licao do par. 6 do
    AGENTS.md: casar a REGRA, nao a palavra.
    """
    erros: list[Erro] = []
    abre = {"(": ")", "[": "]", "{": "}"}
    fecha = {v: k for k, v in abre.items()}
    pilha: list[tuple[str, int]] = []
    includes: dict[str, int] = {}

    estado = _NORMAL
    linha = 1
    i = 0
    n = len(texto)

    while i < n:
        c = texto[i]

        if c == "\n":
            if estado == _LINHA:
                estado = _NORMAL
            linha += 1
            i += 1
            continue

        if estado == _LINHA:
            i += 1
            continue

        if estado == _BLOCO:
            if c == "*" and i + 1 < n and texto[i + 1] == "/":
                estado = _NORMAL
                i += 2
                continue
            i += 1
            continue

        if estado == _STRING:
            if c == "\\":
                i += 2
                continue
            if c == '"':
                estado = _NORMAL
            i += 1
            continue

        if estado == _CHAR:
            if c == "\\":
                i += 2
                continue
            if c == "'":
                estado = _NORMAL
            i += 1
            continue

        # estado == _NORMAL
        if c == "/" and i + 1 < n:
            prox = texto[i + 1]
            if prox == "/":
                estado = _LINHA
                i += 2
                continue
            if prox == "*":
                estado = _BLOCO
                i += 2
                continue
        if c == '"':
            estado = _STRING
            i += 1
            continue
        if c == "'":
            estado = _CHAR
            i += 1
            continue
        if c == "#":
            fim = texto.find("\n", i)
            if fim < 0:
                fim = n
            directiva = texto[i:fim].strip()
            if directiva.lower().startswith("#include"):
                resto = directiva[len("#include") :].strip()
                if len(resto) >= 2 and resto[0] == '"' and resto[-1] == '"':
                    includes[resto[1:-1].replace("\\\\", "\\")] = linha
                elif len(resto) >= 2 and resto[0] == "<" and resto[-1] == ">":
                    includes[resto[1:-1]] = linha
            i = fim
            continue
        if c in abre:
            pilha.append((c, linha))
            i += 1
            continue
        if c in fecha:
            if not pilha:
                erros.append(Erro(caminho, linha, f"'{c}' sem abertura"))
            else:
                esperado, linha_abre = pilha.pop()
                if abre[esperado] != c:
                    erros.append(
                        Erro(
                            caminho,
                            linha,
                            f"'{c}' fecha '{esperado}' aberto na linha {linha_abre}",
                        )
                    )
            i += 1
            continue
        i += 1

    if estado == _BLOCO:
        erros.append(Erro(caminho, linha, "comentario de bloco /* sem fechar"))
    if estado == _STRING:
        erros.append(Erro(caminho, linha, 'string " sem fechar'))
    for simbolo, linha_abre in pilha:
        erros.append(Erro(caminho, linha_abre, f"'{simbolo}' aberto e nao fechado"))
    return erros, includes


def _dentro(caminho: Path, limites: list[Path]) -> bool:
    """O caminho resolvido tem de ficar dentro de uma raiz declarada.

    `#include "../Core/Config.mqh"` e legal em MQL5 e e usado a serio, mas
    `..` tambem e o caminho mais curto para sair da arvore. Por isso o `..`
    e aceite e, no fim, o alvo tem de estar sob a raiz varrida ou sob uma
    raiz de include - senao o include nao vale.
    """
    alvo = caminho.resolve()
    for limite in limites:
        try:
            alvo.relative_to(limite.resolve())
            return True
        except (ValueError, OSError):
            continue
    return False


def _resolver_em(base: Path, alvo: str, limites: list[Path]) -> Path | None:
    """Resolve `alvo` sob `base` conferindo a grafia REAL de cada componente.

    No Windows `A.mqh` e `a.mqh` sao o mesmo ficheiro, portanto um include com
    a caixa trocada compila aqui e quebra no CI Linux. Comparar os nomes
    reais faz o teste medir a mesma coisa nos dois sistemas.
    """
    partes = [p for p in alvo.replace("/", "\\").split("\\") if p not in ("", ".")]
    if not partes:
        return None
    atual = base
    for parte in partes[:-1]:
        if parte == "..":
            atual = atual.parent
            continue
        candidato = atual / parte
        if candidato.is_dir():
            atual = candidato
            continue
        achado = None
        try:
            for filho in atual.iterdir():
                if filho.is_dir() and filho.name.lower() == parte.lower():
                    achado = filho
                    break
        except OSError:
            achado = None
        if achado is None:
            return None
        atual = achado
    final = partes[-1]
    achado_final = None
    try:
        for filho in atual.iterdir():
            if filho.name == final and filho.is_file():
                achado_final = filho
                break
    except OSError:
        return None
    if achado_final is None:
        return None
    if not _dentro(achado_final, limites):
        return None
    return achado_final


def _carregar_externos(caminho: Path | None) -> set[str]:
    if caminho is None:
        return set()
    externos: set[str] = set()
    for linha in caminho.read_text(encoding="utf-8-sig").splitlines():
        limpa = linha.split("#", 1)[0].strip()
        if limpa:
            externos.add(limpa.replace("/", "\\"))
    return externos


def _excluido(relativo: Path, excluir: tuple[str, ...]) -> bool:
    """Caminhos declarados fora do alcance, por prefixo, com motivo escrito.

    Nao e um curinga silencioso: `--exclude Release` esta no workflow com o
    comentario a dizer porque. Um `Release/v1.2.0` congelado nao e compilado
    por ninguem, e mante-lo na medicao deixaria o job vermelho para sempre -
    um teste que reprova sempre e tao inutil como um que nunca reprova.
    """
    if not excluir:
        return False
    texto = relativo.as_posix()
    return any(texto == e or texto.startswith(e.rstrip("/") + "/") for e in excluir)


def validar(
    raiz: Path,
    raizes_include: list[Path],
    externos: set[str],
    excluir: tuple[str, ...] = (),
    verboso: bool = False,
) -> tuple[list[Erro], int, dict[str, int]]:
    limites = [raiz, *raizes_include]
    fontes = sorted(
        p
        for p in raiz.rglob("*")
        if p.is_file()
        and p.suffix.lower() in EXTENSOES
        and not _excluido(p.relative_to(raiz), excluir)
    )
    erros: list[Erro] = []
    contagem = {"local": 0, "externo": 0}
    for caminho in fontes:
        texto, erros_enc = _decodificar(caminho)
        erros.extend(erros_enc)
        if texto is None:
            continue
        erros_sint, includes = _varrer(texto, caminho)
        erros.extend(erros_sint)
        for alvo, linha in includes.items():
            achado = None
            for base in [caminho.parent, *raizes_include]:
                if not base.is_dir():
                    continue
                achado = _resolver_em(base, alvo, limites)
                if achado is not None:
                    break
            if achado is not None:
                contagem["local"] += 1
            elif alvo.replace("/", "\\") in externos:
                contagem["externo"] += 1
            else:
                erros.append(
                    Erro(
                        caminho,
                        linha,
                        f'#include "{alvo}" nao resolve (grafia, caminho ou '
                        "falta declarar em --externos)",
                    )
                )
        if verboso:
            print(f"ok  {caminho} ({len(texto)} chars)")
    return erros, len(fontes), contagem


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(
        description="Validacao estrutural dos fontes MQL5 (nao compila)."
    )
    ap.add_argument("--root", default="MQL5/Experts", help="raiz a varrer")
    ap.add_argument(
        "--include-root",
        action="append",
        default=None,
        help="raiz de include (repetivel). Padrao: MQL5/Include",
    )
    ap.add_argument(
        "--externos",
        default=None,
        help="ficheiro com os includes nao vendorizados, um por linha",
    )
    ap.add_argument(
        "--exclude",
        action="append",
        default=None,
        help="prefixo de caminho relativo fora da medicao (repetivel)",
    )
    ap.add_argument("--verbose", action="store_true", help="lista cada fonte lida")
    args = ap.parse_args(argv)

    raiz = Path(args.root)
    if not raiz.is_dir():
        print(f"ERRO: raiz inexistente: {raiz}", file=sys.stderr)
        return 2

    nomes_include = args.include_root if args.include_root else ["MQL5/Include"]
    raizes_include = [Path(p) for p in nomes_include]
    existentes = [p for p in raizes_include if p.is_dir()]
    if not existentes:
        # Sem a raiz de include, todo `#include` relativo a MQL5\Include
        # pareceria quebrado - ou pior, seria "consertado" com um curinga.
        print(
            "ERRO: nenhuma raiz de include existe: "
            + ", ".join(str(p) for p in raizes_include),
            file=sys.stderr,
        )
        return 2

    externos = _carregar_externos(Path(args.externos) if args.externos else None)
    excluir = tuple(args.exclude) if args.exclude else ()

    erros, total, contagem = validar(
        raiz, existentes, externos, excluir, args.verbose
    )
    if total == 0:
        # Checkout vazio devolvendo 0 e o mesmo defeito que um teste que nao
        # mede nada: o CI diria verde sem ter lido um unico .mq5.
        print(f"ERRO: nenhum fonte MQL5 encontrado em {raiz}", file=sys.stderr)
        return 2

    for erro in erros:
        print(erro)

    sufixo = "s" if total != 1 else ""
    resumo = (
        f"includes: {contagem['local']} resolvidos no repositorio, "
        f"{contagem['externo']} declarados externos"
    )
    if erros:
        print(
            f"\nFALHA: {len(erros)} erro(s) estrutural(is) em {total} fonte{sufixo} "
            f"({resumo}).",
            file=sys.stderr,
        )
        return 1

    print(f"OK: {total} fonte{sufixo} lido(s), 0 erros estruturais ({resumo}).")
    print(
        "NOTA: isto NAO prova compilacao. A compilacao de verdade e "
        "tests/test_mql5_compila.py na maquina com MetaEditor64."
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
