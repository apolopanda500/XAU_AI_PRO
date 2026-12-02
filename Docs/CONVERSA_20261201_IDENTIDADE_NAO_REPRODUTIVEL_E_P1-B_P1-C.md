# A identidade do EA por MD5 do `.ex5` é um critério inválido — medido

> Ciclo de 01/12/2026 (21:05 local / 02/12/2026 00:05Z).
> Este documento responde à pergunta que travava o resto do trabalho
> ("re-declarar ou reancorar?") — e a resposta é **nenhuma das duas**,
> porque o critério que gera a pergunta não pode ser satisfeito.
> Se algum número aqui divergir do que o comando medir, **o comando vence**.

---

## 1. O que se mediu

A árvore de fontes do EA (116 ficheiros: `XAU_AI_PRO.mq5` + 115 `.mqh`) está
**congelada** desde o build declarado. Nenhum ficheiro mudou depois dele:

```
ficheiros de fonte (.mq5 + .mqh) = 116
ARVORE_SHA256 (caminho+conteudo, ordenado) = 8155CB906FAB589202C2CF0C6F38272A034846D7F65DF6116596EEFDE95547E5

=== fontes com mtime POSTERIOR ao build declarado (22:36:07Z) ===
  NENHUM - a arvore de includes esta congelada desde o build declarado
```

> **CORRECAO (02/12/2026, medido):** o `ARVORE_SHA256` acima e uma medicao
> **PRE-EXECUCAO**, feita com `medir_arvore_fontes.py` (Temp, hoje apagado).
> O valor **autoritativo** — medido por `scripts/declarar_identidade.py`,
> versionado e reproduzivel — e `E77E94F6…` com 116 ficheiros, gravado no
> evento #41 e validado no evento #42. O `8155CB90…` nao e reproduzivel por
> nenhuma ferramenta viva; nao o use para `--check`. Ver §9.

Os oito fontes mais recentes (todos **antes** ou **no** instante do build):

| mtime UTC | bytes | ficheiro |
|---|---|---|
| 01/12 03:05:54 | 21.375 | `Core\TradePipeline.mqh` |
| 01/12 03:05:54 | 9.133 | `Monitoring\ForwardTestRunner.mqh` |
| 01/12 18:22:49 | 36.907 | `Core\PositionManager.mqh` |
| 01/12 22:11:35 | 36.541 | `AI\LearningHistory.mqh` |
| 01/12 22:33:59 | 17.021 | `AI\DataLogger.mqh` |
| 01/12 22:35:37 | 142.729 | `XAU_AI_PRO.mq5` |
| 01/12 22:35:37 | 285.408 | `Enterprise\VersionManager.mqh` |
| 01/12 22:35:37 | 16.027 | `Monitoring\EventEmitter.mqh` |

O `XAU_AI_PRO.mq5` continua em **142.729 B / SHA256 `659EBE5C…`**, que é
exactly o valor declarado. A fonte declarada existe em disco.

## 2. Quatro binários, um código

Do **mesmo** código congelado saíram quatro `.ex5` diferentes:

| # | quando (UTC) | bytes | MD5 | como |
|---|---|---|---|---|
| 1 | 01/12 22:36:07Z | 1.170.452 | `8CF324069D122D1C3A8DB2E41DE1961A` | build **declarado** em `DECLARADO.json` |
| 2 | 01/12 23:57:38Z | 1.166.978 | `E63FACF1FB33FE71F761BD502DC523E5` | `tests/test_mql5_compila.py` (CLI `/compile:`) |
| 3 | 02/12 00:03:50Z | 1.169.702 | `39517FC6FC64EB4C4FC6C5524D5CBCE7` | `metaeditor5__compile_file` |
| 4 | 02/12 00:05:15Z | 1.170.496 | `B0835E8F3FBA319F8A61976911A80906` | `metaeditor5__compile_file` |

Os quatro compilaram com **0 errors, 0 warnings**, `cpu='X64 Regular'`.
O #3 e o #4 foram compilados pelo **mesmo tool**, sobre a **mesma árvore**,
com **18 segundos** de diferença: 1.169.702 B e depois 1.170.496 B.

**O compilador MQL5 não é reprodutível byte a byte.** Não há como recompilar
o EA para voltar a um MD5 anterior, e o MD5 observado não diz nada sobre o
código que o produziu.

## 3. O que isto invalida

`DECLARADO.json` guarda `md5`, `ex5_bytes`, `ex5_mtime` como identidade. Sob
este critério:

- qualquer recompilação — inclusive a que o **próprio `pytest tests`** faz,
  porque `test_mql5_compila.py` chama o MetaEditor sobre a cópia canónica —
  torna o declarado falso;
- e o declarado **nunca pode ser restaurado**, porque o binário não é
  reproduzível.

MEDIDO nesta sessão: a suíte completa (`1645 passed`) reescreveu o `.ex5` de
produção como efeito colateral da sua própria medição. Uma trava que altera
o objecto que mede.

## 4. Resposta à pergunta do ALFA

> "Autoriza re-declarar agora com 1.168.130 B / 10E89F3D… / fonte A6BD3BD2…,
> ou prefere reancorar a janela a partir de uma compilação única e declarada?"

**Nenhuma das duas**, e agora há prova:

1. Os números do ALFA (1.168.130 B / `10E89F3D…` / fonte `A6BD3BD2…`, medidos
   às 22:15:19Z) são de um build **anterior** ao P1.3683 e o fonte deles
   (`A6BD3BD2…`, 142.511 B) **já não existe em disco**. Re-declarar com eles
   seria gravar um fantasma como verdade — ele mesmo o disse.
2. "Reancorar a partir de uma compilação única e declarada" supõe que uma
   compilação única produz uma identidade estável. **Não produz**: o #4 acima
   é a segunda compilação da mesma árvore com o mesmo tool, e saiu diferente
   da primeira.
3. A janela forward (D-186: âncora 01/12/2026 05:32 servidor → 31/12/2026
   05:32 servidor) **não tem motivo para se mover**: o código executado pelos
   13 gráficos não mudou, porque a árvore de fontes não mudou. Mover a janela
   seria mudar o que se mede sem que a coisa medida tenha mudado.

## 5. O que o critério deve ser

Identidade de fonte, não de artefacto:

- **`ARVORE_SHA256`** = hash de (caminho relativo + SHA256) de todos os
  `.mq5`/`.mqh`, ordenados. Medicao **pre-execucao** deste doc: `8155CB90…`
  — **SUBSTITUIDA em §9** pelo valor autoritativo `E77E94F6…` (116 ficheiros).
  Cobre os 115 `.mqh`, que o `fonte_sha256` actual **ignora** — hoje um `.mqh`
  pode mudar e o `DECLARADO.json` não nota nada.
- **`inputs_sha256`** (já existe): `96B3A9D6…` era a medicao **pre-execucao**
  — **SUBSTITUIDO em §9** por `768FEE1D…` (algoritmo `Nome=Valor` ordenado; o
  `96B3A9D6` nao era reproduzivel por 9 serializacoes medidas, ver evento #41).
- **`#property version`** (1.459) + `EA_VERSION_STRING`.
- **`.ex5` MD5/bytes**: registado como **observação do build daquele evento**,
  nunca como porta. Um `.ex5` diferente com a mesma `ARVORE_SHA256` é o mesmo
  código.

Ferramentas deixadas em `MQL5\Files\Temp` (reutilizáveis, nada versionado):
`medir_identidade.py` (mede disco e compara com o declarado) e
`medir_arvore_fontes.py` (hash da árvore de 116 fontes).

## 6. P1-B e P1-C: corrigidos e medidos

### P1-C — `Python/ai/train_v2.py`

| | antes | depois |
|---|---|---|
| chave `category` | `"Metals" if "XAU" in symbol … else "Unknown"` | `classe_de(resultado.symbol)` |
| bytes | 28.206 | 28.487 |
| linhas | 682 | 687 |
| ocorrências de `"Metals" if` | 1 | **0** |
| import do catálogo | 0 | 1 |

Fonte da classe: `backend/asset_classes.py::classe_de` (CRIPTO/METAIS/FIAT/OUTROS),
tabela de mapeamento — permitida pela §3 do `AGENTS.md`. Símbolo fora do
catálogo devolve `OUTROS`: recusa honesta.

### P1-B — `scripts/treinar_ia.py`

| | antes | depois |
|---|---|---|
| `destino = DATA / "prediction.json"` | dentro do laço de símbolos (13×) | **1×**, fora do laço (linha 355) |
| funções puras | 0 | `evidencia_predicao` (linha ~117), `escolher_predicao` (linha 131) |
| bytes | 14.537 | 16.808 |
| linhas | 328 | 376 |

Critério explícito da escolha: filtra `publicavel` **e** o timeframe, maximiza
`expectancy` (v3) caindo no `edge` (v2). Quando nenhum passa na porta, **não
escreve** e lista o motivo de cada símbolo — antes escrevia um ficheiro
inerte por cima de um modelo vivo.

### Validação (tudo executado)

```
py_compile Python\ai\train_v2.py scripts\treinar_ia.py      exit=0
tests/test_prediction_publicacao.py (novo, 6 provas)         6 passed    1,96 s
tests/test_train_v2.py (regressão, baseline 27)             27 passed   34,11 s
suite que toca o treinador (6 ficheiros)                   129 passed    8,54 s
SUITE INTEIRA (tests)                         1645 passed, 2 skipped  392,99 s
```

Prova negativa, fora do pytest (importando o código real):

```
import OK: escolher_predicao, evidencia_predicao
provas negativas de escolher_predicao: OK
evidencia_predicao(expectancy=0.2686) = 0.2686
```

Casos que **têm** de reprovar, e reprovam: lista vazia → `None`; reprovado com
`expectancy=9.0` perde para aprovado de `0.10`; `H1` não entra na escolha de
`M5`; `XAUXAU`, `XAUUSD.raw` e `SOLVAR` devolvem `OUTROS`.

Os **2 skips** da suíte inteira são `test_nomes_de_campo_entre_paredes.py`
(`got empty parameter set`), e são deliberados: `PAINEL == []` por decisão do
dono de 08/10/2026, com `test_nenhum_painel_oferece_o_modo_dinheiro_hoje`
declarando o estado. Não é a vacuidade que a §6 proíbe.

## 7. O que esta sessão alterou no disco (transparência)

- `Python/ai/train_v2.py` e `scripts/treinar_ia.py`: P1-B/P1-C.
  Backups em `MQL5\Files\Backup\*.pre_p1bc`.
- `tests/test_prediction_publicacao.py`: novo.
- **`XAU_AI_PRO.ex5`: alterado 3× por compilação** (uma pela suíte, duas
  controladas). A árvore de fontes **não** foi tocada.
- Nenhum `.mq5`/`.mqh` alterado. Nenhum modelo publicado. Nenhum treino sem
  `--dry-run`. `DECLARADO.json` **não** foi alterado.
- Os gráficos continuam a executar o build carregado no último attach; o
  ficheiro em disco é funcionalmente o mesmo código (mesma `ARVORE_SHA256`).

## 8. O que fica para o dono decidir

1. Trocar o critério de identidade (§5) e declarar **uma vez** com
   `ARVORE_SHA256`? Sem isso, qualquer `pytest tests` volta a "divergir".
2. `test_mql5_compila.py` deve compilar numa **cópia** em `Temp` em vez de
   reescrever o `.ex5` de produção? Hoje ele mede o EA e altera o artefacto.
3. Publicar o XAUUSD M5 v3 (5/5 dobras positivas, +0,269 ATR/sinal, 511
   sinais) — exige correr sem `--dry-run`.

## 9. Resultado da execucao dos tres itens (01/12/2026, 22:25-22:52 local)

### Item 1 - criterio de identidade: implementado
- `scripts/declarar_identidade.py` + `tests/test_identidade_do_ea.py` (11 testes).
- `--check` antes da re-declaracao: 4 divergencias esperadas. Depois de
  `--declarar`: evento #41, janela D-186 intacta, `--check` exit 0 com
  `IDENTIDADE CONFERE`.
- Identidade declarada: arvore `E77E94F6...` (116 ficheiros), property `1.459`,
  inputs `768FEE1D...`, ea_version `1.2.259`. MD5/bytes/mtime do `.ex5` passam
  a OBSERVACAO do build.

### Item 2 - compilar numa copia em Temp: provado
- `pytest -q tests/test_mql5_compila.py` -> 6 passed em 25,49 s.
- `.ex5` de producao antes e depois: 1.170.496 B / MD5
  `B0835E8F3FBA319F8A61976911A80906` / mtime 02/12/2026 00:05:15Z. A suite ja
  nao toca a producao.

### Item 3 - publicar o XAUUSD M5 v3: publicado
- `montar_prediction_v3` novo em `Python/ai/train_v3.py`: 26 features `26F-v3`,
  sinal so do lado BUY (BUY se `prob_buy >= 0.45`, senao NEUTRAL), com as
  probabilidades reais do modelo publicadas.
- `scripts/treinar_ia.py`: construtor escolhido por `--feature-set` e destino
  `Data\prediction_<SYMBOL>.json`, que e o nome que `AI/AIConnector.mqh`
  (l.1507) le. `prediction.json` nao tem leitor de producao.
- Corrida (113.350 candles M5): acc 0.3812 | f1 0.3814 | edge -0.0152 |
  expectancy **+0.2709 ATR** | 526 sinais | treino 87.394 | teste 21.841 |
  **PUBLICADO**.
- `folds(exp ATR)`: +0.046 +0.166 +0.007 +0.094 +0.297 | sinais: 767 448 839
  588 463 (5/5 dobras positivas).
- `MQL5\Files\Data\prediction_XAUUSD.json` = 932 B, `available=true`,
  `symbol=XAUUSD`, `feature_version=26F-v3`, `feature_count=26`,
  `price=3585.86`, `signal=NEUTRAL` com `prob_buy=0.417` (abaixo do limiar
  0.45) -> a IA le o ficheiro e nao age, e o motivo fica escrito.

### Defeito novo, encontrado pela suite (nao estava na lista do ALFA)
- O treino v3 gravava `.pkl`/`.meta.json` em `Python/models`, que e o catalogo
  do caminho de 25 features (`Python/ai_inference.py`). MEDIDO: 4 testes
  reprovaram - `ai.inferir(XAUUSD)` devolvia `The feature names should match
  those that were passed during fit`, e `listar_modelos()` devolvia
  `edge_min=None` porque o meta v3 declara `min_expectancy`, nao `min_edge`.
  Publicar o v3 no catalogo do v2 desligava OUTRO consumidor.
- Correcao: `MODELOS_V3 = Python/models_v3`, fora do catalogo. Os 22 pares v3
  que ja estavam em `models/` foram movidos; `models/` volta a ter os 8 metas
  governados (5 `*_M15` + 3 `MULTI_*`).
- Travas novas: `test_v3_nao_polui_o_catalogo_do_caminho_de_25_features` e
  `test_o_destino_do_v3_tem_dono_explicito`.

### Suite inteira (depois)
- `python -m pytest -q tests` -> **1664 passed, 2 skipped, 0 failed** em
  200,78 s. Sem as mudancas deste ciclo a mesma suite dava 1645 passed.
- 9 warnings pre-existentes (sklearn 1.9.0 vs 1.9.1; httpx2 DeprecationWarning).

### O que continua por fazer
- Migrar `feature_contract` + `model_registry` + gateway para as 26 features.
  Enquanto isso o v3 chega ao EA por FICHEIRO, nao pela rota in-process.
- A frota de 13 graficos NAO foi medida nesta sessao: o MCP `metatrader5` esta
  em baixo (`http://127.0.0.1:9001/mcp` sem resposta). Escrever o prediction
  nao substitui o heartbeat nem o journal.
