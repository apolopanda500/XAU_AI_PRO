# Dependabot — medicao e correcao de 2026-12-25

> Regra deste arquivo: numero medido, com a fonte. Se um numero divergir do
> comando, o comando vence.

## 1. O que os alertas diziam

Oito alertas abertos no GitHub (`apolopanda500/XAU_AI_PRO`, aba Dependabot),
todos em `requirements-lock.txt` e `pyproject.toml`:

| Pacote | Alertas | Severidade |
|---|---|---|
| orjson | 4 (#247, #249, #250, #251) | critico, high, high, moderate |
| lightgbm | 2 (#244, #246) | high |
| pillow | 2 (#248, #252) | moderate |

## 2. O que foi medido antes de mexer

Fonte 1 — feed de advisories do PyPI (`https://pypi.org/pypi/<pacote>/json`,
campo `info.version` e `info.vulnerabilities`).
Fonte 2 — API publica de advisories do GitHub
(`https://api.github.com/advisories?ecosystem=pip&affects=<pacote>`), campo
`vulnerabilities[].first_patched_version`.

| Pacote | Ultima versao publicada | `first_patched_version` | Bump resolve? |
|---|---|---|---|
| orjson | 3.13.0 (a mesma do lock) | `null` em todos os 4 avisos | **nao** |
| lightgbm | 4.7.0 (a mesma do lock) | `null` (CVE-2026-92786) | **nao** |
| pillow | 13.0.0 (a mesma do lock) | `null` nos 2 avisos de ImageMath | **nao** |

Faixas vulneraveis medidas:

- orjson: `>= 3.10.6, <= 3.13.0` (CVE-2026-120506, critico),
  `>= 3.12.0, <= 3.13.0` (CVE-2026-111186),
  `>= 2.0.10, <= 3.13.0` (CVE-2026-111182),
  `>= 3.5.0, <= 3.13.0` (CVE-2026-111189).
- lightgbm: `<= 4.7.0` (CVE-2026-92786).
- pillow: `<= 13.0.0` (GHSA-rr9w-vmjp-9cg9 e GHSA-fmhg-jj2c-g77v).

**Conclusao medida: nao existe versao corrigida publicada para nenhum dos tres.**
"Nao funciona" nao e "nao tentei": o bump foi medido e nao existe alvo para onde
subir. Subir para uma versao inexistente quebraria a instalacao.

## 3. Uso real de cada pacote no repositorio

Comando (na raiz do repositorio):

```bat
findstr /s /i /n /c:"orjson" /c:"lightgbm" /c:"LGBM" *.py *.toml *.txt *.spec
```

Resultado medido:

| Pacote | Import no codigo | Onde aparece |
|---|---|---|
| orjson | **nenhum** | so no `requirements-lock.txt` |
| lightgbm | **nenhum** | `pyproject.toml`, `requirements-ml.txt`, `requirements-lock.txt`, `launcher.spec` (lista de exclusao) e o rotulo `"LGBMClassifier" -> "LightGBM"` em `backend/ai_inference.py` (exibicao, nao carrega a lib) |
| pillow | **sim, real** | `app/components/banner.py` (Image/ImageTk), `app/tabs/charts.py` (ImageGrab), `app/tabs/dashboard.py` (Image/ImageTk) |

`Models/manifest.json` nao referencia LGBM, e nenhum workflow instala a partir de
`requirements-lock.txt` nem de `requirements-ml.txt` (medido em
`.github/workflows/*`).

## 4. O que foi alterado

| Arquivo | Alteracao |
|---|---|
| `requirements-lock.txt` | pin de `lightgbm==4.7.0` e `orjson==3.13.0` substituidos por comentario com o motivo |
| `pyproject.toml` | `lightgbm` removido de `[project].dependencies` e de `[tool.poetry.dependencies]` |
| `requirements-ml.txt` | `lightgbm` removido |
| `tests/test_dependencias_sem_correcao.py` | trava: reprova se o codigo voltar a importar `orjson`/`lightgbm` ou se qualquer manifesto voltar a declara-los |
| `tests/test_pillow_sem_imagemath.py` | trava: reprova se qualquer `.py` importar ou usar `PIL.ImageMath` — a API dos dois avisos que restam |

Sem uso medido, uma dependencia vulneravel e sem correcao e superficie de ataque
gratuita. Remover e a unica correcao disponivel hoje; *fixar* nao e, porque nao
existe versao corrigida.

## 5. O que NAO foi resolvido, e por que

**pillow (2 alertas moderate) continua instalado.** Ele e usado de verdade pela
GUI Tkinter (banner, captura de tela do grafico). A 13.0.0 e a ultima publicada
e os dois avisos restantes (ImageMath com divisao/modulo por zero, `SIGFPE`)
seguem sem correcao publicada.

Mitigacao ja existente, que reduz o risco a quase zero no uso atual: o projeto
nao chama `ImageMath` em lugar nenhum — medido com o mesmo `findstr` — e as
imagens abertas sao locais (icone, banner), nao payload de terceiro.

Quando o Pillow publicar correcao, o bump e `pillow>=<versao corrigida>` no
manifesto que o instala (hoje ele entra transitivamente via `matplotlib`).

Re-medido em 26/12/2026, com duas fontes independentes: o
`first_patched_version` continua **nulo** nos dois avisos, e
`https://pypi.org/pypi/pillow/json` devolve `info.version == 13.0.0` — a **mesma**
versao do pin. Nao existe bump possivel; "atualizar a dependencia" nao e uma
acao disponivel, e por isso os dois alertas ficam abertos como risco aceito.

A mitigacao deixou de ser texto: `tests/test_pillow_sem_imagemath.py` reprova se
qualquer `.py` do repositorio importar ou usar `PIL.ImageMath` (o detector tem
prova negativa nos dois sentidos: reconhece as tres formas de importar e ignora
comentario/docstring que cite o nome). Se um dia for necessario usar `ImageMath`,
a trava obriga a registrar a decisao aqui antes.

### Re-medicao de 26/12/2026 20:30 UTC (tres fontes)

| Fonte | O que devolveu |
|---|---|
| `https://pypi.org/pypi/pillow/json` | `info.version == 13.0.0` — a ultima publicada, igual ao pin |
| OSV (`api.osv.dev/v1/query`, `GHSA-rr9w-vmjp-9cg9`) | `introduced: 0`, `last_affected: 13.0.0`, **`fixed: []`** |
| GitHub Advisory (`gh api advisories/GHSA-rr9w-vmjp-9cg9`) | `vulnerable_version_range: <= 13.0.0`, **`patched_versions: []`** |

As tres concordam: **nao existe versao corrigida**, e o aviso alcanca todas as
versoes (`introduced: 0`). Por isso "fazer downgrade" tambem nao resolve — nao
ha versao segura para onde descer. Sobram duas saidas honestas: manter os
alertas abertos como risco aceito (estado atual) ou **dispensar** os alertas
#248 e #252 no GitHub com este motivo escrito, o que apaga o sinal do painel e
por isso exige decisao do dono (secao 6).

Nao e possivel remover o pacote: `PIL` e usado de verdade em tres arquivos —
`app/components/banner.py` (`Image`, `ImageTk`), `app/tabs/dashboard.py`
(`Image`, `ImageTk`, `Image.LANCZOS`) e `app/tabs/charts.py` (`ImageGrab`).
Nenhum deles toca `ImageMath`.

## 6. O que exige decisao do dono

1. Algum modelo treinado de LightGBM sera usado em producao? Hoje nada no
   codigo carrega a biblioteca; se um dia carregar, o piso precisa voltar com
   o aviso de CVE-2026-92786 junto.
2. O `requirements-lock.txt` e um `pip freeze` de uma maquina especifica. Se
   algum ambiente tiver `orjson` instalado por dependencia transitiva, o pacote
   continua na maquina — a remocao do pin impede instalacao nova, nao desinstala
   o que ja esta la. Confirmar com `pip show orjson` no ambiente de build.
3. Os alertas **#248 e #252 (pillow)** devem ser **dispensados** no GitHub
   (motivo `tolerable_risk`, com a re-medicao da secao 5 colada na
   justificativa) ou continuar **abertos**? Dispensar limpa o painel e para de
   notificar, mas esconde o aviso de quem olhar depois; manter aberto custa
   ruido permanente. Enquanto o dono nao decidir, ficam abertos — e nenhuma
   automacao deste repositorio os fecha.
