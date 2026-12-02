"""O EA precisa COMPILAR, e nada no repositorio cobra isso.

O QUE HOUVE
==========
`Core/ExecutionEngine.mqh:278` chamou `OrderSendResult()`:

    uint erroBroker = (uint)OrderSendResult();

Essa funcao NAO EXISTE em MQL5. Introduzida no commit `dbdce10` e nunca
compilada:

    error 256: undeclared identifier 'OrderSendResult'
    Result: 2 errors, 3 warnings

Ninguem viu por tres razoes que se somam:

1. **A suite Python nao compila MQL5.** Ela roda contra o fonte; `mq5`/`mqh`
   nao sao modulos.
2. **O `.ex5` nao e versionado** (`.gitignore:37`, `MQL5/Experts/*/*.ex5`), e
   nao havia nenhum no repositorio. O artefato que prova a compilacao e, por
   decisao, justamente o que nao existe.
3. **O build do repositorio tambem nao compila MQL5** (`AGENTS.md`). O CI
   inteiro e cego a isso.

Resultado: o EA estava quebrado e a tela toda verde — 833 testes Python
passando ao lado de um EA que nao compilava.

O QUE ESTE TESTE FAZ
====================
Compila de verdade com o `MetaEditor64` e reprova se sair qualquer erro.
E caro (medido: ~29 s) e externo ao repositorio, entao:

* pula quando o `MetaEditor64.exe` nao existe (Linux no CI, outra maquina);
* pula quando o `.mq5` nao esta no disco;
* **NUNCA e `xfail`**: onde o compilador existe e ha codigo, ele tem de
  passar. Um `skip` que mascarasse erro aqui seria o mesmo defeito que este
  arquivo denuncia.

A TRAVA NAO PODE REFAZER O QUE MEDE
===================================
MEDIDO 01/12/2026. A versao anterior deste arquivo compilava a copia
canonica com `/compile:<EA>`, e o `MetaEditor64` grava o `.ex5` SEMPRE ao
lado do fonte. Ou seja: `pytest tests/test_mql5_compila.py` reescrevia
`MQL5\\Experts\\XAU_AI_PRO\\XAU_AI_PRO.ex5` — o binario que os 13 graficos
executam — a cada execucao da suite. Uma trava que altera o objeto que mede.

O dano nao era teorico. Quatro `.ex5` sairam do MESMO codigo congelado (116
fontes, nenhum `mtime` posterior ao build declarado), todos com
`Result: 0 errors, 0 warnings`, `cpu='X64 Regular'`:

    #1  01/12 22:36:07Z  1.170.452  8CF324069D122D1C3A8DB2E41DE1961A  declarado
    #2  01/12 23:57:38Z  1.166.978  E63FACF1FB33FE71F761BD502DC523E5  este teste
    #3  02/12 00:03:50Z  1.169.702  39517FC6FC64EB4C4FC6C5524D5CBCE7  MCP compile
    #4  02/12 00:05:15Z  1.170.496  D1432E9DD9BD76DD10EAE2D6CF358B67  MCP compile

O compilador MQL5 nao e reprodutivel byte a byte. Por isso o `.ex5` deixou de
ser criterio de identidade: identidade e `ARVORE_SHA256` + `inputs_sha256` +
`#property version` (`tests/test_identidade_do_ea.py`), e o binario e apenas
observacao do build.

Agora a compilacao acontece numa COPIA dos fontes em `MQL5\\Files\\Temp` e o
`.ex5` de producao tem de sair identico — bytes, `mtime` e SHA-256. A prova
negativa (`test_compilar_nao_reescreve_o_ex5_de_producao`) exige as duas
metades: a copia compilou E a producao nao mudou. Sem a primeira metade, a
guarda ficaria verde com o compilador nem tendo corrido.
"""
from __future__ import annotations

import atexit
import hashlib
import os
import re
import shutil
import subprocess
import tempfile
from pathlib import Path

import pytest

RAIZ = Path(__file__).resolve().parent.parent
EMBUTIDA = RAIZ / "MQL5" / "Experts" / "XAU_AI_PRO" / "XAU_AI_PRO.mq5"
CANONICA = RAIZ.parents[1] / "Experts" / "XAU_AI_PRO" / "XAU_AI_PRO.mq5"

# MEDIDO 25/11/2026: este teste compilava SOMENTE a copia embutida no repo do
# app. A copia canonica (a que o grafico executa) mudou as 05:48 e o `.ex5`
# continuou das 05:41 — o teste passava com o EA de producao defasado. A
# canonica vence quando existe; a embutida e o fallback para CI sem o terminal.
EA = CANONICA if CANONICA.is_file() else EMBUTIDA

#: Onde a copia de fontes e montada. `MQL5\Files\Temp` e a pasta de rascunho
#: do terminal e esta dentro das raizes de escrita do MCP; o `tempfile` do
#: sistema cai fora delas e por isso deixou de ser usado em 01/12/2026.
TEMP = RAIZ.parents[1] / "Files" / "Temp"

#: Sufixos que o compilador consome. A copia precisa dos dois: o EA nao
#: compila sem os `.mqh` que inclui.
SUFIXOS = (".mq5", ".mqh")

#: Candidatos de instalacao, do mais especifico ao generico. O primeiro
#: achado vence. `C:\Program Files\MetaTrader 5` e o padrao do MT5 no
#: Windows; as variantes cobrem `Program Files (x86)` e o `build` do
#: instalador portable.
CANDIDATOS_METAEDITOR = (
    Path(r"C:\Program Files\MetaTrader 5\MetaEditor64.exe"),
    Path(r"C:\Program Files (x86)\MetaTrader 5\MetaEditor64.exe"),
    Path(r"C:\Program Files\MetaTrader 5\build\MetaEditor64.exe"),
)

#: `Result: N errors, M warnings, ...` e a ultima linha de quem NAO teve
#: erro de parse (quem falhou nao chega a esse ponto). Os dois numeros sao
#: lidos para que um aviso novo apareca no teste em vez de passar calado.
RE_RESULT = re.compile(r"Result:\s*(\d+)\s+errors?,\s*(\d+)\s+warnings?", re.IGNORECASE)
RE_ERROR = re.compile(r"^.*:\s*(error|warning)\s+\d+:", re.IGNORECASE)

#: O `MetaEditor64` custa ~29 s por compilacao. Dois testes compilavam a mesma
#: arvore duas vezes; o cache guarda `(codigo, log, stage)` para compilar uma
#: vez por processo. A chave e o par compilador+fonte, e nao o resultado, para
#: que um segundo teste nao receba um log de outro arquivo.
_CACHE_COMPILACAO: dict[tuple[str, str], tuple[int, str, Path]] = {}
_STAGES: list[Path] = []


def _limpar_stages() -> None:
    """Apaga as copias de fontes no fim do processo."""
    for stage in _STAGES:
        shutil.rmtree(stage, ignore_errors=True)


atexit.register(_limpar_stages)


def _metaeditor() -> Path | None:
    for caminho in CANDIDATOS_METAEDITOR:
        if caminho.is_file():
            return caminho
    achado = shutil.which("metaeditor64.exe")
    return Path(achado) if achado else None


def _fontes(ea: Path) -> list[Path]:
    """Todo `.mq5`/`.mqh` abaixo da pasta do EA, incluindo o proprio EA."""
    return sorted(
        (p for p in ea.parent.rglob("*") if p.is_file() and p.suffix.lower() in SUFIXOS),
        key=lambda p: str(p).lower(),
    )


def _copiar_fontes(ea: Path) -> tuple[Path, Path, int]:
    """Monta a copia em `MQL5\\Files\\Temp` e devolve `(stage, ea_da_copia, n)`.

    A arvore relativa e preservada porque todos os `#include` do EA sao
    relativos a sua raiz (`"Core/Config.mqh"`, `"AI/AIConnector.mqh"`). Os
    `#include <...>` (`<Trade/Trade.mqh>`, `<KCI\\...>`) resolvem para
    `MQL5\\Include` pela raiz do terminal, e nao pela pasta do fonte.

    MEDIDO 01/12/2026: compilar a copia em `MQL5\\Files\\Temp\\...` devolve
    `Result: 0 errors, 0 warnings` com os 116 fontes, o que prova que a raiz
    MQL5 continua sendo encontrada de dentro de `Files`.
    """
    base = TEMP if TEMP.is_dir() else Path(tempfile.gettempdir())
    stage = Path(tempfile.mkdtemp(prefix="xau_mql5_compile_", dir=str(base)))
    _STAGES.append(stage)

    raiz_origem = ea.parent
    destino = stage / raiz_origem.name
    copiados = 0
    ea_copia: Path | None = None
    for fonte in _fontes(ea):
        alvo = destino / fonte.relative_to(raiz_origem)
        alvo.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(fonte, alvo)
        copiados += 1
        if fonte == ea:
            ea_copia = alvo

    assert ea_copia is not None, f"o EA {ea} nao entrou na copia de fontes"
    return stage, ea_copia, copiados


def _ler_log(log: Path) -> str:
    if not log.is_file():
        return ""
    # O log e gravado em UTF-16 pelo MetaEditor; se vier vazio, tenta-se
    # UTF-8 antes de concluir que nao houve log.
    conteudo = log.read_text(encoding="utf-16", errors="replace")
    if not conteudo.strip():
        conteudo = log.read_text(encoding="utf-8", errors="replace")
    return conteudo


def _compilar(exe: Path, ea: Path | None = None) -> tuple[int, str, Path]:
    """Compila uma COPIA do EA e devolve `(codigo_de_saida, log, stage)`.

    O `.ex5` e gerado ao lado do fonte copiado, dentro do `stage`. O binario
    de producao nao e tocado: essa e a razao de existir a copia.
    """
    ea = EA if ea is None else ea
    chave = (str(exe), str(ea))
    if chave in _CACHE_COMPILACAO:
        return _CACHE_COMPILACAO[chave]

    stage, ea_copia, n_fontes = _copiar_fontes(ea)
    log = stage / "compile.log"
    concluida = subprocess.run(
        [str(exe), f"/compile:{ea_copia}", f"/log:{log}"],
        capture_output=True,
        text=True,
        timeout=600,
        creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
    )
    conteudo = _ler_log(log)
    # O nome do fonte copiado aparece no log (`<stage>\...\XAU_AI_PRO.mq5`).
    # Sem esta linha, um log velho de outra pasta passaria por compilacao
    # desta copia.
    if ea_copia.name not in conteudo:
        conteudo = (
            f"[copia com {n_fontes} fontes em {stage}; o log NAO menciona "
            f"{ea_copia.name}]\n" + conteudo
        )
    resultado = (concluida.returncode, conteudo, stage)
    _CACHE_COMPILACAO[chave] = resultado
    return resultado


def _impressao_digital(ex5: Path) -> tuple[int, int, str]:
    """`(bytes, mtime_ns, sha256)` do binario, ou `(0, 0, 'ausente')`."""
    if not ex5.is_file():
        return 0, 0, "ausente"
    dados = ex5.read_bytes()
    return len(dados), ex5.stat().st_mtime_ns, hashlib.sha256(dados).hexdigest().upper()


def test_ea_compila_sem_erro():
    """O EA compila com `0 errors`.

    Este e o teste que teria reprovado o commit `dbdce10` no proprio dia.
    """
    exe = _metaeditor()
    if exe is None:
        pytest.skip(
            "MetaEditor64.exe nao encontrado: este teste so roda na maquina de "
            "compilacao MQL5 (o CI em Linux nao tem MetaEditor)"
        )
    if not EA.is_file():
        pytest.skip(f"EA nao encontrado: {EA}")

    codigo, log, stage = _compilar(exe)

    # As linhas de erro do compilador sao a fonte da verdade. A linha `Result`
    # e a confirmacao; as duas sao verificadas porque ja acontece de o log
    # vir truncado e ainda conter "Result: 0 errors".
    problemas = [ln for ln in log.splitlines() if RE_ERROR.search(ln)]
    erros = [ln for ln in problemas if "error" in ln.lower()]

    assert not erros, (
        "o EA NAO COMPILA. Erros do MetaEditor64:\n  "
        + "\n  ".join(erros[:25])
        + f"\n\n(codigo de saida {codigo}; log com {len(log)} chars; "
        f"copia compilada em {stage})"
    )

    # `warning 63: cannot be used for static allocated array` e o aviso que
    # apareceu ao usar `ArrayResize` em array estatico: indica que o binario
    # gerado NAO corresponde ao fonte. Compilar limpo com esse aviso e o build
    # silenciosamente diferente do que se le no editor.
    w63 = [ln for ln in problemas if "warning 63" in ln.lower()]
    assert not w63, (
        "o EA compila mas com `warning 63` (ArrayResize em array estatico): "
        "o resultado NAO corresponde ao fonte.\n  " + "\n  ".join(w63[:15])
    )


def test_log_da_compilacao_e_interpretavel():
    """A linha `Result:` existe e diz zero erros.

    Sem este teste, um MetaEditor que falha em silencio (log vazio, ou nao
    gravado) passaria: `erros` seria uma lista vazia e o `assert` do teste
    acima ficaria verde sem nunca ter compilado nada.
    """
    exe = _metaeditor()
    if exe is None:
        pytest.skip("MetaEditor64.exe nao encontrado")
    if not EA.is_file():
        pytest.skip(f"EA nao encontrado: {EA}")

    _codigo, log, _stage = _compilar(exe)

    achado = RE_RESULT.search(log)
    assert achado is not None, (
        "o log da compilacao nao tem a linha `Result:`. Ou o MetaEditor "
        "falhou antes de compilar, ou mudou o formato do log — e nesse caso "
        "este teste mede NADA sem avisar.\n"
        f"log ({len(log)} chars):\n{log[:800]}"
    )
    n_err = int(achado.group(1))
    assert n_err == 0, f"a propria linha Result reporta {n_err} erro(s)"
    # Nao se fixa um teto de warnings aqui: escolher quais avisos importam e
    # discussao de estilo. O que nao pode e `errors != 0`.


def test_compilar_nao_reescreve_o_ex5_de_producao() -> None:
    """A trava nao pode alterar o objeto que mede.

    Duas metades, e as duas sao obrigatorias:

    1. a compilacao da copia tem de produzir um `.ex5` DENTRO do `stage` —
       senao a guarda ficaria verde com o compilador nem tendo corrido;
    2. o `.ex5` de producao tem de sair identico: bytes, `mtime_ns` e
       SHA-256.

    A metade 1 e o que impede a prova negativa de ser um `assert` sobre nada.
    """
    exe = _metaeditor()
    if exe is None or not EA.is_file():
        pytest.skip("sem MetaEditor64 ou sem EA neste ambiente")

    ex5_producao = EA.with_suffix(".ex5")
    antes = _impressao_digital(ex5_producao)

    _codigo, log, stage = _compilar(exe)

    ex5_copia = stage / EA.parent.name / EA.with_suffix(".ex5").name
    assert ex5_copia.is_file(), (
        "a copia NAO gerou `.ex5`: sem isso a prova negativa abaixo estaria "
        f"verificando um arquivo que ninguem escreveu (stage {stage})\n"
        f"log ({len(log)} chars):\n{log[:800]}"
    )
    assert ex5_copia.stat().st_size > 0, f"`.ex5` da copia vazio em {ex5_copia}"
    assert ex5_copia.resolve() != ex5_producao.resolve(), (
        "a compilacao escreveu no proprio arquivo de producao: a copia nao "
        f"isolou o build ({ex5_copia})"
    )

    depois = _impressao_digital(ex5_producao)
    assert depois == antes, (
        "compilar a COPIA alterou o `.ex5` de PRODUCAO — a trava voltou a "
        "reescrever o artefato que os graficos executam.\n"
        f"  antes:  {antes[0]} B, mtime_ns={antes[1]}, sha256={antes[2]}\n"
        f"  depois: {depois[0]} B, mtime_ns={depois[1]}, sha256={depois[2]}\n"
        f"  copia compilada em {stage}"
    )


def _fonte_mais_recente(ea: Path) -> Path:
    """O `.mq5` ou qualquer `.mqh` include com mtime maior."""
    fontes = [ea, *ea.parent.rglob("*.mqh")]
    return max(fontes, key=lambda p: p.stat().st_mtime)


def ex5_defasado(ea: Path) -> bool:
    """O binario executado pelo grafico e mais velho que algum fonte?"""
    ex5 = ea.with_suffix(".ex5")
    if not ex5.is_file():
        return True
    return ex5.stat().st_mtime < _fonte_mais_recente(ea).stat().st_mtime


def test_ex5_canonico_nao_esta_defasado() -> None:
    """Compilar na embutida nao prova nada sobre o EA que o MT5 executa.

    MEDIDO 25/11/2026: fonte canonico alterado as 05:48, `.ex5` das 05:41,
    e `pytest tests/test_mql5_compila.py` verde. A causa era o `EA` desta
    arquivo apontando para a copia embutida no repositorio do app.

    Este teste continua a exigir RECOMPILACAO MANUAL: a partir de 01/12/2026
    a suite compila numa copia e nao atualiza o binario de producao. Um fonte
    editado sem recompilar deixa o `.ex5` mais velho e este teste reprova —
    que e exatamente o que se quer.
    """
    if _metaeditor() is None or not CANONICA.is_file():
        pytest.skip("sem MetaEditor64 ou sem copia canonica neste ambiente")
    assert not ex5_defasado(CANONICA), (
        f"`.ex5` canonico mais velho que {_fonte_mais_recente(CANONICA)}: "
        "recompile no MetaEditor64 antes de tratar a alteracao como valida"
    )


def test_prova_negativa_detecta_ex5_defasado(tmp_path: Path) -> None:
    """Arquivo mais velho TEM de ser acusado; mais novo TEM de passar."""
    ea = tmp_path / "EA.mq5"
    ea.write_text("// fonte", encoding="utf-8")
    (tmp_path / "Inc.mqh").write_text("// include", encoding="utf-8")
    ex5 = ea.with_suffix(".ex5")
    ex5.write_bytes(b"binario")
    # Iguala os mtimes ao FONTE MAIS RECENTE, nao ao `.mq5`: o include e
    # escrito logo depois e, se o binario casar so com o `.mq5`, a guarda
    # corretamente acusa defasagem e a prova negativa falha por erro do teste.
    agora = _fonte_mais_recente(ea).stat().st_mtime
    os.utime(ex5, (agora, agora))
    assert not ex5_defasado(ea)

    # Include editado DEPOIS do binario: defasado, tem de reprovar.
    futuro = agora + 60
    os.utime(tmp_path / "Inc.mqh", (futuro, futuro))
    assert ex5_defasado(ea)

    # Recompilou: binario mais novo que todos os fontes, volta a passar.
    os.utime(ex5, (futuro + 60, futuro + 60))
    assert not ex5_defasado(ea)


def test_prova_negativa_a_copia_preserva_a_arvore(tmp_path: Path) -> None:
    """A copia tem de levar os `.mqh` com o caminho relativo intacto.

    Se a copia achatasse a arvore, `#include "Core/Config.mqh"` quebraria e a
    compilacao passaria a medir outro programa — ou nenhum.
    """
    ea = tmp_path / "EA.mq5"
    ea.write_text('#include "Core/Config.mqh"\n', encoding="utf-8")
    (tmp_path / "Core").mkdir()
    (tmp_path / "Core" / "Config.mqh").write_text("// config", encoding="utf-8")
    (tmp_path / "AI").mkdir()
    (tmp_path / "AI" / "Engine.mqh").write_text("// engine", encoding="utf-8")

    stage, ea_copia, n = _copiar_fontes(ea)  # raiz da copia = ea.parent.name
    try:
        assert n == 3
        assert ea_copia.is_file()
        assert (ea_copia.parent / "Core" / "Config.mqh").is_file()
        assert (ea_copia.parent / "AI" / "Engine.mqh").is_file()
    finally:
        shutil.rmtree(stage, ignore_errors=True)
        if stage in _STAGES:
            _STAGES.remove(stage)
