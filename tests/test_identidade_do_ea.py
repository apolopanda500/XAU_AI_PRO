r"""A identidade do EA tem de estar em disco — e o binario NAO e a identidade.

O QUE ESTE ARQUIVO FECHA
========================
`Docs/CONVERSA_20261201_...` e o `DECLARADO.json` declaravam o MD5 do `.ex5`
como criterio. Dois problemas medidos:

1. **O criterio era invalido.** QUATRO binarios sairam da MESMA arvore de 116
   fontes congelada, com `0 errors` em todas:
   `1.170.452 / 1.166.978 / 1.169.702 / 1.170.496` B. O compilador MQL5 nao e
   reprodutivel byte a byte, logo o MD5 muda quando o codigo nao mudou.
2. **O criterio nao tinha consumidor.** Varredura de 908 ficheiros
   (`.py`/`.json`/`.md` em `scripts`, `tests`, `backend`, `Python`,
   `EQUIPE\FORWARD`, `Docs`, sem `__pycache__`) nao achou um unico leitor de
   `DECLARADO.json` nem de `fonte_sha256|ex5_bytes|ARVORE_SHA256`. O valor
   vivia so no ficheiro e nos documentos: nada o verificava.

ESTE ARQUIVO E O CONSUMIDOR. Ele exercita o caminho real importando
`scripts.declarar_identidade` (AGENTS §5: um teste que repete o codigo prova
que a copia esta certa, nao que o codigo esta certo).

AS DUAS METADES, SEMPRE
=======================
Nenhuma trava aqui se contenta em passar. Cada uma tem a prova NEGATIVA:

    arvore alterada            -> tem de REPROVAR
    ficheiro a mais na arvore  -> tem de REPROVAR
    parametro declarado inexistente no fonte -> tem de REPROVAR
    .ex5 com outro MD5/bytes   -> NAO pode reprovar (e observacao do build)
    mesma arvore, outros mtimes-> NAO pode reprovar
    --check                    -> nao pode escrever nada
"""
from __future__ import annotations

import json
import os
import shutil
from pathlib import Path

import pytest

from scripts.declarar_identidade import (
    CAMPOS_JANELA,
    declarar,
    divergencias,
    ficheiros_fonte,
    main as identidade_main,
    medir,
    medir_arvore,
)

RAIZ = Path(__file__).resolve().parent.parent
CANONICA = RAIZ.parents[1] / "Experts" / "XAU_AI_PRO"
DECLARADO = CANONICA / "EQUIPE" / "FORWARD" / "DECLARADO.json"


def _precisa_do_ea() -> None:
    if not (CANONICA / "XAU_AI_PRO.mq5").is_file():
        pytest.skip(f"EA canonico ausente neste ambiente: {CANONICA}")
    if not DECLARADO.is_file():
        pytest.skip(f"DECLARADO.json ausente neste ambiente: {DECLARADO}")


def _declarado() -> dict:
    return json.loads(DECLARADO.read_text(encoding="utf-8"))


def _copiar_arvore(destino: Path) -> Path:
    """Copia SO os `.mq5`/`.mqh` da canonica, com o caminho relativo intacto.

    `Data`, `Docs` e `EQUIPE` ficam de fora: nao tem fonte MQL5 e nao entram
    na hash, por isso a copia mede o MESMO `arvore_sha256` que a producao —
    que e o que permite alterar uma copia e comparar com o declarado real.
    """
    for fonte in ficheiros_fonte(CANONICA):
        alvo = destino / fonte.relative_to(CANONICA)
        alvo.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(fonte, alvo)
    return destino


# --------------------------------------------------------------------------- #
# Prova POSITIVA: o que esta declarado e o que esta em disco
# --------------------------------------------------------------------------- #
def test_identidade_atual_confere_com_o_declarado() -> None:
    """Arvore, numero de ficheiros, versao e parametros batem com o declarado."""
    _precisa_do_ea()
    declarado = _declarado()
    problemas = divergencias(medir(CANONICA, declarado), declarado)
    assert not problemas, (
        "a identidade declarada NAO esta em disco. Re-declare com\n"
        "  python scripts/declarar_identidade.py --declarar --motivo \"...\"\n"
        "ou reverta o que mudou no EA:\n  - " + "\n  - ".join(problemas)
    )


def test_declarado_tem_arvore_e_nao_so_o_mq5() -> None:
    """O criterio tem de cobrir os `.mqh`, e nao apenas o `XAU_AI_PRO.mq5`."""
    _precisa_do_ea()
    declarado = _declarado()
    assert declarado.get("arvore_sha256"), "o DECLARADO nao tem arvore_sha256"
    assert declarado.get("arvore_ficheiros") == len(ficheiros_fonte(CANONICA)), (
        "arvore_ficheiros declarado nao bate com os ficheiros em disco"
    )
    # 116 medidos em 01/12/2026: 1 `.mq5` + 115 `.mqh`. Um limite, e nao o
    # valor: o que se proibe e um criterio que so olha para o `.mq5`.
    assert declarado["arvore_ficheiros"] > 1, "um criterio de 1 ficheiro nao cobre includes"


# --------------------------------------------------------------------------- #
# Prova NEGATIVA: o que TEM de reprovar
# --------------------------------------------------------------------------- #
def test_arvore_alterada_reprova(tmp_path: Path) -> None:
    """Um `.mqh` com um byte diferente tem de ser acusado.

    O alvo e um `.mqh` e nao o `.mq5` de proposito: foi exactamente esse o
    ponto cego do criterio anterior, que so media o `.mq5`.
    """
    _precisa_do_ea()
    declarado = _declarado()
    copia = _copiar_arvore(tmp_path / "ea")
    assert not divergencias(medir(copia, declarado), declarado), (
        "a copia intacta tem de medir o mesmo que a producao; se nao mede, "
        "este teste estaria a provar a coisa errada"
    )

    alvo = copia / "Core" / "Config.mqh"
    original = alvo.read_text(encoding="utf-8")
    alvo.write_text(original + "\n// um byte a mais: o codigo mudou\n", encoding="utf-8")

    problemas = divergencias(medir(copia, declarado), declarado)
    assert problemas, "alterar um `.mqh` NAO foi acusado: a hash nao cobre os includes"
    assert any("arvore_sha256" in p for p in problemas), problemas


def test_ficheiro_a_mais_na_arvore_reprova(tmp_path: Path) -> None:
    """Um `.mqh` novo tem de mudar a hash — e o contador tem de o dizer."""
    _precisa_do_ea()
    declarado = _declarado()
    copia = _copiar_arvore(tmp_path / "ea")
    (copia / "Core" / "NovoModulo.mqh").write_text("// novo\n", encoding="utf-8")

    medido = medir(copia, declarado)
    assert medido["arvore_ficheiros"] == declarado["arvore_ficheiros"] + 1
    problemas = divergencias(medido, declarado)
    assert any("arvore_ficheiros" in p for p in problemas), problemas


def test_parametro_declarado_que_nao_existe_no_fonte_reprova() -> None:
    """`inputs` a apontar para um `input` que ja nao existe e deriva, nao estilo."""
    _precisa_do_ea()
    declarado = dict(_declarado())
    entradas = dict(declarado.get("inputs") or {})
    entradas["ParametroQueNaoExisteEmLugarNenhum"] = "1.0"
    declarado["inputs"] = entradas

    problemas = divergencias(medir(CANONICA, declarado), declarado)
    assert any("NAO existem no fonte" in p for p in problemas), problemas


def test_property_version_ausente_no_declarado_reprova() -> None:
    """O campo novo nao pode faltar — senao o criterio volta a ser so a hash."""
    _precisa_do_ea()
    declarado = dict(_declarado())
    for campo in ("arvore_sha256", "arvore_ficheiros", "property_version", "inputs_sha256"):
        declarado.pop(campo, None)
    problemas = divergencias(medir(CANONICA, declarado), declarado)
    assert len([p for p in problemas if "AUSENTE" in p]) == 4, problemas


# --------------------------------------------------------------------------- #
# Prova NEGATIVA ao contrario: o que NAO pode reprovar
# --------------------------------------------------------------------------- #
def test_ex5_com_hash_diferente_nao_reprova() -> None:
    """O binario e OBSERVACAO. Quatro binarios do mesmo fonte provaram-no.

    1.170.452 / 1.166.978 / 1.169.702 / 1.170.496 B, todos `0 errors`. Se o
    MD5 fosse criterio, o EA estaria "diferente" tres vezes sem uma linha de
    codigo alterada.
    """
    _precisa_do_ea()
    declarado = _declarado()
    medido = medir(CANONICA, declarado)

    declarado_binario_antigo = dict(declarado)
    declarado_binario_antigo.update(
        {
            "md5": "8CF324069D122D1C3A8DB2E41DE1961A",
            "ex5_bytes": 1170452,
            "ex5_mtime": "01/12/2026 19:36:07",
            "fonte_bytes": 1,
            "fonte_mtime": "01/01/2000 00:00:00",
        }
    )
    assert not divergencias(medido, declarado_binario_antigo), (
        "o criterio ainda depende do binario: um `.ex5` de outro build foi "
        "tratado como codigo diferente"
    )


def test_mtime_diferente_sem_conteudo_diferente_nao_reprova(tmp_path: Path) -> None:
    """A hash ordena por CAMINHO, nunca por `mtime`.

    MEDIDO 01/12/2026: a primeira ferramenta ordenava por `mtime` e um `touch`
    mudava a hash — falso negativo que faria o criterio acusar o EA de ter
    mudado quando ninguem o tocou.
    """
    raiz = tmp_path / "ea"
    (raiz / "Core").mkdir(parents=True)
    (raiz / "EA.mq5").write_text("// ea\n", encoding="utf-8")
    (raiz / "Core" / "A.mqh").write_text("// a\n", encoding="utf-8")
    (raiz / "Core" / "B.mqh").write_text("// b\n", encoding="utf-8")

    antes, _ = medir_arvore(raiz)

    # Toca em todos, sem mudar um byte: ordem por caminho => hash igual.
    for ficheiro in raiz.rglob("*"):
        if ficheiro.is_file():
            os.utime(ficheiro, (1_000_000_000, 1_000_000_000))

    depois, _ = medir_arvore(raiz)
    assert depois == antes, "`touch` mudou a ARVORE_SHA256: a ordem ainda e por mtime"


# --------------------------------------------------------------------------- #
# A declaracao: acrescenta evento, nao move a janela, nao escreve no --check
# --------------------------------------------------------------------------- #
def test_declarar_acrescenta_evento_e_nao_move_a_janela(tmp_path: Path) -> None:
    """D-186: re-declarar e um EVENTO. A janela forward fica onde esta."""
    _precisa_do_ea()
    copia = tmp_path / "DECLARADO.json"
    shutil.copy2(DECLARADO, copia)
    declarado = json.loads(copia.read_text(encoding="utf-8"))
    eventos_antes = len(declarado.get("historico_declaracoes") or [])
    antes_janela = {campo: declarado.get(campo) for campo in CAMPOS_JANELA}

    medido = medir(CANONICA, declarado)
    novo = declarar(copia, medido, motivo="teste: a janela nao se move", quando="01/12/2026 23:59:00")

    assert len(novo["historico_declaracoes"]) == eventos_antes + 1, (
        "re-declarar tem de acrescentar UM evento"
    )
    assert {campo: novo.get(campo) for campo in CAMPOS_JANELA} == antes_janela, (
        "a janela forward mudou numa re-declaracao: D-186 proibe"
    )
    ultimo = novo["historico_declaracoes"][-1]
    assert ultimo["arvore_sha256"] == medido["arvore_sha256"]
    assert ultimo["arvore_ficheiros"] == medido["arvore_ficheiros"]
    assert ultimo["property_version"] == medido["property_version"]
    assert ultimo["inputs_sha256"] == medido["inputs_sha256"]
    assert ultimo["quando"] == "01/12/2026 23:59:00"
    assert novo["arvore_sha256"] == medido["arvore_sha256"]


def test_declarar_duas_vezes_da_dois_eventos(tmp_path: Path) -> None:
    """Re-declarar e append, nunca idempotente: o historico e a prova do ciclo."""
    _precisa_do_ea()
    copia = tmp_path / "DECLARADO.json"
    shutil.copy2(DECLARADO, copia)
    base = len(json.loads(copia.read_text(encoding="utf-8"))["historico_declaracoes"])

    declarado = json.loads(copia.read_text(encoding="utf-8"))
    medido = medir(CANONICA, declarado)
    declarar(copia, medido, quando="01/12/2026 23:59:01")
    segundo = declarar(copia, medido, quando="01/12/2026 23:59:02")

    assert len(segundo["historico_declaracoes"]) == base + 2
    assert [e["quando"] for e in segundo["historico_declaracoes"][-2:]] == [
        "01/12/2026 23:59:01",
        "01/12/2026 23:59:02",
    ]


def test_check_nao_escreve_nada(tmp_path: Path) -> None:
    """`--check` e leitura pura: bytes e `mtime` do DECLARADO tem de sair iguais."""
    _precisa_do_ea()
    copia = tmp_path / "DECLARADO.json"
    shutil.copy2(DECLARADO, copia)
    antes = (copia.read_bytes(), copia.stat().st_mtime_ns)

    codigo = identidade_main(["--check", "--ea", str(CANONICA), "--declarado", str(copia)])

    depois = (copia.read_bytes(), copia.stat().st_mtime_ns)
    assert codigo == 0, "o estado em disco tem de conferir com o declarado"
    assert depois == antes, "`--check` escreveu no DECLARADO.json"
