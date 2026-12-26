"""Trava: dependencia vulneravel e sem uso nao volta para os manifestos.

Medido em 2026-12-25 (ver Docs/SEGURANCA_DEPENDABOT_20261225.md):

- `orjson` 3.13.0 e a ultima versao publicada e continua vulneravel a quatro
  avisos (CVE-2026-120506 critico, CVE-2026-111186, CVE-2026-111182,
  CVE-2026-111189), todos com `first_patched_version` nulo.
- `lightgbm` 4.7.0 e a ultima publicada e continua vulneravel a
  CVE-2026-92786 / GHSA-fhjh-xqqj-cjf5, tambem sem correcao publicada.

Nenhum dos dois e importado pelo codigo do repositorio. Manter uma dependencia
sem uso e sem correcao e superficie de ataque gratuita, entao ela foi removida
dos manifestos. Esta trava impede a volta silenciosa.
"""

from __future__ import annotations

import ast
import pathlib
import tomllib

RAIZ = pathlib.Path(__file__).resolve().parent.parent

# Raizes de import proibidas enquanto nao houver versao corrigida publicada.
SEM_CORRECAO_UPSTREAM = ("orjson", "lightgbm")

# Diretorios que nao sao codigo de produto: build, ambiente virtual, cache.
IGNORAR_DIRS = {
    ".git",
    ".pytest_cache",
    ".venv",
    "build",
    "dist",
    "node_modules",
    "__pycache__",
    "Temp",
}


# O `pytest.ini` fixa `--basetemp=.pytest-tmp-basetemp` DENTRO da raiz do
# repositorio. MEDIDO em 26/12/2026: um teste de prova negativa grava ali um
# `.py` de proposito invalido (`quebrado.py`), e esta varredura tentava
# `ast.parse` nele — a trava morria com `IndentationError` em vez de medir.
# Pular o diretorio temporario do pytest nao afrouxa a regra: nenhum codigo de
# produto mora em `.pytest-tmp-*`.
PREFIXOS_IGNORADOS = (".pytest-tmp",)


def ignorar_parte(parte: str) -> bool:
    return parte in IGNORAR_DIRS or parte.startswith(PREFIXOS_IGNORADOS)


def linhas_ativas(texto: str) -> list[str]:
    """Devolve apenas as linhas que o resolvedor realmente le.

    Comentario de `#` nao e dependencia: e documentacao. Um teste textual que
    reprovasse no texto que explica a remocao seria o defeito, nao a protecao.
    """
    ativas = []
    for linha in texto.splitlines():
        limpa = linha.split("#", 1)[0].strip()
        if limpa:
            ativas.append(limpa)
    return ativas


def arquivos_python() -> list[pathlib.Path]:
    encontrados = []
    for caminho in RAIZ.rglob("*.py"):
        if any(ignorar_parte(parte) for parte in caminho.parts):
            continue
        encontrados.append(caminho)
    return encontrados


def modulos_importados(caminho: pathlib.Path) -> set[str]:
    """Raizes de import de um arquivo, usando ast (nao regex).

    `utf-8-sig` porque parte dos scripts do repositorio tem BOM: ler como
    `utf-8` puro deixa o U+FEFF no inicio e o ast reprova o arquivo inteiro.
    """
    fonte = caminho.read_text(encoding="utf-8-sig", errors="replace")
    arvore = ast.parse(fonte)
    raizes: set[str] = set()
    for no in ast.walk(arvore):
        if isinstance(no, ast.Import):
            for alias in no.names:
                raizes.add(alias.name.split(".")[0])
        elif isinstance(no, ast.ImportFrom):
            if no.level == 0 and no.module:
                raizes.add(no.module.split(".")[0])
    return raizes


def test_guard_rejeita_pin_real_e_aceita_comentario() -> None:
    """Prova negativa: a trava enxerga o pin e ignora o comentario."""
    amostra = "orjson==3.13.0\n# lightgbm removido\n   \n"
    ativas = linhas_ativas(amostra)
    assert ativas == ["orjson==3.13.0"], ativas


def test_codigo_nao_importa_pacote_sem_correcao() -> None:
    arquivos = arquivos_python()
    # Sanidade: a varredura precisa enxergar o repositorio de verdade.
    assert len(arquivos) > 100, len(arquivos)

    achados = []
    for caminho in arquivos:
        for raiz in modulos_importados(caminho) & set(SEM_CORRECAO_UPSTREAM):
            achados.append(f"{caminho.relative_to(RAIZ)} importa {raiz}")

    assert not achados, (
        "Codigo passou a importar pacote sem versao corrigida publicada: "
        + "; ".join(sorted(achados))
    )


def test_manifestos_nao_declaram_pacote_sem_correcao() -> None:
    dados = tomllib.loads((RAIZ / "pyproject.toml").read_text(encoding="utf-8"))
    declaradas = list(dados["project"]["dependencies"])
    declaradas += list(dados["tool"]["poetry"]["dependencies"].keys())

    presos = [
        item
        for item in declaradas
        if isinstance(item, str)
        and item.split("=")[0].split(">")[0].split("<")[0].strip().lower()
        in SEM_CORRECAO_UPSTREAM
    ]
    assert not presos, f"pyproject.toml voltou a declarar: {presos}"

    for nome in ("requirements-lock.txt", "requirements-ml.txt"):
        texto = (RAIZ / nome).read_text(encoding="utf-8")
        for linha in linhas_ativas(texto):
            pacote = linha.split("=")[0].split(">")[0].split("<")[0].strip().lower()
            assert pacote not in SEM_CORRECAO_UPSTREAM, f"{nome} fixa {linha}"
