"""Trava: o unico caminho vulneravel do Pillow nao pode ser alcancavel.

MEDIDO em 26/12/2026 — os dois unicos alertas Dependabot que restam abertos:

| alerta | pacote | tipo | manifesto |
|---|---|---|---|
| #248 | pillow | transitivo | `pyproject.toml` |
| #252 | pillow | direto | `requirements-lock.txt` |

O aviso (GHSA-rr9w-vmjp-9cg9) e sobre `PIL.ImageMath`: divisao e modulo por zero
podem disparar excecao de hardware (`SIGFPE`). Duas medicoes feitas hoje:

1. **Nao existe versao para instalar.** `https://pypi.org/pypi/pillow/json`
   devolve `info.version == "13.0.0"`, que e exatamente o pin do
   `requirements-lock.txt`; o `first_patched_version` do aviso e nulo. Subir a
   versao nao e uma correcao possivel hoje.
2. **O projeto usa Pillow de verdade** — `Image.open` / `ImageTk.PhotoImage`
   (`app/components/banner.py`, `app/tabs/dashboard.py`) e `ImageGrab.grab`
   (`app/tabs/charts.py`). Remover o pacote quebraria a GUI Tkinter.

O que sobra, e o que esta trava garante: **`ImageMath` nao e importado em lugar
nenhum**. Sem essa importacao, a funcao vulneravel nao e alcancavel por este
codigo. O aviso fica aberto como risco aceito e documentado em
`Docs/SEGURANCA_DEPENDABOT_20261225.md` — o que nao pode acontecer em silencio e
alguem passar a usar `ImageMath` sem ninguem medir.

PROVA NEGATIVA: `test_detector_*` exercita o detector com fonte sintetica nos
dois sentidos (usa / nao usa). Sem ela, um detector quebrado passaria verde.
"""

from __future__ import annotations

import ast
import pathlib

RAIZ = pathlib.Path(__file__).resolve().parent.parent

# Nao e codigo de produto: build, ambiente virtual, cache, temporario de teste.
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


def ignorar_parte(parte: str) -> bool:
    return parte in IGNORAR_DIRS or parte.startswith(".pytest-tmp")


def usa_imagemath(fonte: str) -> bool:
    """True se a fonte importa ou usa `PIL.ImageMath`.

    Usa `ast`, nao regex: um comentario que cita `ImageMath` e documentacao, e um
    teste textual que reprovasse no texto que explica o risco seria o defeito,
    nao a protecao (AGENTS.md 6).
    """
    arvore = ast.parse(fonte)
    for no in ast.walk(arvore):
        if isinstance(no, ast.Import):
            for alias in no.names:
                if alias.name == "PIL.ImageMath" or alias.name.startswith("PIL.ImageMath."):
                    return True
        elif isinstance(no, ast.ImportFrom):
            modulo = no.module or ""
            if modulo == "PIL.ImageMath" or modulo.startswith("PIL.ImageMath."):
                return True
            if modulo == "PIL":
                for alias in no.names:
                    if alias.name == "ImageMath":
                        return True
        elif isinstance(no, ast.Attribute) and no.attr == "ImageMath":
            return True
    return False


def arquivos_python() -> list[pathlib.Path]:
    encontrados = []
    for caminho in RAIZ.rglob("*.py"):
        if any(ignorar_parte(parte) for parte in caminho.parts):
            continue
        encontrados.append(caminho)
    return encontrados


def test_detector_reconhece_as_tres_formas_de_importar() -> None:
    assert usa_imagemath("from PIL import ImageMath\n")
    assert usa_imagemath("import PIL.ImageMath\n")
    assert usa_imagemath("from PIL.ImageMath import unsafe_eval\n")
    assert usa_imagemath("from PIL import Image, ImageMath\n")


def test_detector_ignora_comentario_docstring_e_uso_normal_do_pillow() -> None:
    fonte = (
        '"""Cuidado: ImageMath tem SIGFPE (GHSA-rr9w-vmjp-9cg9)."""\n'
        "# ImageMath nao pode ser usado aqui\n"
        "from PIL import Image, ImageTk\n"
        "from PIL import ImageGrab\n"
        "img = Image.open('banner.png')\n"
        "photo = ImageTk.PhotoImage(img)\n"
    )
    assert not usa_imagemath(fonte)


def test_codigo_do_repositorio_nao_usa_imagemath() -> None:
    arquivos = arquivos_python()
    # Sanidade: a varredura precisa enxergar o repositorio de verdade.
    assert len(arquivos) > 100, len(arquivos)

    achados = []
    for caminho in arquivos:
        fonte = caminho.read_text(encoding="utf-8-sig", errors="replace")
        try:
            usa = usa_imagemath(fonte)
        except SyntaxError:
            # Fonte sintatica invalida nao e desta trava (o dono do arquivo
            # responde por ele); registra para nao sumir em silencio.
            achados.append(f"{caminho.relative_to(RAIZ)} nao e Python valido")
            continue
        if usa:
            achados.append(f"{caminho.relative_to(RAIZ)} usa PIL.ImageMath")

    assert not achados, (
        "ImageMath e a API dos alertas #248/#252 (sem correcao publicada). "
        "Se houver necessidade real, registre a decisao em Docs/ antes: "
        + "; ".join(sorted(achados))
    )
