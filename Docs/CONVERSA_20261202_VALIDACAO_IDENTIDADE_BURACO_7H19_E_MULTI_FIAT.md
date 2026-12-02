# Ciclo 02/12/2026 — janela D-186 validada, buraco de 7h19 medido, MULTI_FIAT medido

> Executado pelo agente delta (equipe alfa+delta). Nenhuma ordem enviada, nenhum
> input de risco alterado, nenhuma exposição mudada. Todos os números abaixo
> foram medidos neste ciclo; onde um número deste doc divergir do comando, o
> comando vence.

---

## 1. Janela forward D-186 — VALIDADA, não reancorada

A janela continua **01/12/2026 05:32 → 31/12/2026 05:32 (hora do SERVIDOR)**.
Ela não se move porque a árvore de fontes não mudou. A prova:

| Medida | Valor |
|---|---|
| `arvore_sha256` | `E77E94F65BB020553D4239302A93D246BB4E97082732228A25FCAF7031F0284E` |
| `arvore_ficheiros` | 116 |
| `property_version` | 1.459 |
| `EA_VERSION_STRING` | 1.2.259 |
| `inputs_sha256` | `768FEE1D54E8FE3F8E350A75A4A769051BC6B788D4F5C90D313A805FEDDDD418` (48 parâmetros) |
| fonte (`.mq5`) | 142 729 B, sha256 `659EBE5C…63DA1` |
| fonte mais recente da árvore | 01/12/2026 19:35:37 |
| build do `.ex5` | 01/12/2026 21:05:15 (1 170 496 B) |
| **fontes com `mtime` posterior ao `.ex5`** | **0** |

`declarar_identidade.py --check` → **EXIT 0**, `IDENTIDADE CONFERE`.
`--declarar` → **evento #42** gravado em
`Experts/XAU_AI_PRO/EQUIPE/FORWARD/DECLARADO.json`, janela intacta (o script
aborta se qualquer campo `janela_*` mudasse).

### A "divergência de identidade" do ciclo anterior não era divergência

O relatório anterior registou uma contradição: o doc de 01/12 citava
`ARVORE_SHA256 = 8155CB90…` e `inputs_sha256 = 96B3A9D6…`, mas a medição de
hoje dava `E77E94F6…` e `768FEE1D…`, e o `--check` saía 0 mesmo assim.

Causa medida, e o erro era do relatório:

1. **Há dois ficheiros com o mesmo nome.** O `--check` lê
   `Experts/XAU_AI_PRO/EQUIPE/FORWARD/DECLARADO.json` (o repositório canónico
   do EA). O ciclo anterior comparou com `Files/Data/DECLARADO.json`, que é de
   outro forward (o 2, de 11/11T15:12) e não tem os campos de árvore. Dois
   lados do mesmo dado com o mesmo nome e conteúdo diferente — exatamente a
   armadilha do §5 do AGENTS.md.
2. **O `8155CB90…` nunca foi o valor declarado.** Saiu de
   `medir_arvore_fontes.py`, uma ferramenta em `Temp` que **já não existe** e
   cuja serialização não é reproduzível por nenhuma ferramenta viva. O evento
   #41, gravado pelo script versionado em 01/12 21:56:23, já continha
   `E77E94F6…`. O doc de 01/12 trazia a medição **pré-execução** e a §9 dele
   trazia a correta; só a parte de cima ficou com o número velho.

Corrigido no doc de origem: três notas de "SUBSTITUÍDA em §9" em
`CONVERSA_20261201_IDENTIDADE_NAO_REPRODUTIVEL_E_P1-B_P1-C.md`, para o próximo
agente não voltar a medir contra um número morto.

---

## 2. Buraco de 7h18m48s na janela — medido, causa é desligamento do PC

| Instante (local) | Evento |
|---|---|
| 02/12 05:49:42 | `[SVC]` última linha antes da paragem: `transporte 1003`, `refresco parado` |
| 05:49:48 | terminal `shutdown with 0` |
| 05:49:57 | terminal relançado pelo vigia do gateway |
| 05:50:00 | autorizado, serviço de refresh iniciado |
| 05:50:13 | serviço: `refresco parado` |
| **05:50:17** | **System 1074 (User32): desligamento iniciado pelo usuário HENRIQUE\Micro, motivo "Outro (não planejada)"** |
| 05:50:30 | System 109 (Kernel-Power): transição de desligamento |
| **13:09:11** | `[SVC] refresco iniciado` — retomada |

`LastBootUpTime` = 02/12/2026 13:07:16. Processos na retomada: gateway uvicorn
PID 1212 (13:08:50), `terminal64` PID 7652 (13:08:58, filho do gateway).

**Consequência para o forward:** o intervalo **05:50:13 → 13:09:11 local
(7h18m58s)** é **intervalo SEM AMOSTRA** dentro da janela D-186. Não é falha de
software e não invalida a janela; invalida qualquer contagem que assuma 24 h
contínuas nesse dia.

**Risco residual que continua aberto:** a tarefa `XAU_AI_PRO Gateway Heartbeat`
corre a cada ~2 min e devolvia `result=0`, mas não avisa ninguém e não cobre PC
desligado. Durante as 7h18 havia 6 posições abertas com SL/TP em livro, sem
gestão do EA.

---

## 3. MULTI_FIAT — a porta já exige `edge_media_folds`; o relatório estava errado

O relatório anterior pedia "decidir se a porta passa a exigir
`edge_media_folds`", citando `min_edge` do meta = **0.02**. Medido:

- `Python/ai/train_v2.py:85` → `PUBLICACAO_MIN_EDGE = 0.05`
- `Python/ai/train_v2.py:412` → `MIN_FOLDS_POSITIVOS = 4`
- `Python/ai/train_multi.py:399` → `t.edge_consistente(folds, min_edge=t.PUBLICACAO_MIN_EDGE)`
- `Python/models/MULTI_FIAT.meta.json` → `"min_edge": 0.05`, **não** 0.02

Ou seja: **a porta já exige o edge médio dos folds.** Não há nada a acrescentar.

### O que a porta mediu no MULTI_FIAT (treinado 25/11 02:57 UTC)

| Métrica | Valor |
|---|---|
| accuracy (amostra completa) | 0.7247 |
| edge (amostra completa) | +0.3913 |
| **edge_media_folds (a porta)** | **+0.0592** |
| `min_edge` | 0.05 |
| folds positivos | **4 / 5** (mínimo exigido: 4) |
| `edge_estavel` | true |
| `publicable` | true |
| amostras | 26 135 |

Edge por fold: `-0.0031, +0.0554, +0.1580, +0.0162, +0.0696`.

**Observação que importa:** passou nas **duas** condições no limite —
4/5 positivos é exatamente o mínimo, e +0.0592 está 18 % acima do piso de 0.05.
Um fold negativo a mais, ou uma média 0.0092 menor, e o artefato deixa de ser
publicável. O fold 1 é naturalmente o mais fraco porque é o primeiro bloco de
treino (`min_amostras_treino = 500`, walk-forward), não por defeito.

**Não altero a porta.** Enfraquecer ou endurecer limiar de governança sem ordem
do dono é o que o AGENTS.md proíbe. A decisão a levar ao dono é a do §5.

---

## 4. Backtest 2026-10-01 → 2026-11-30 (m1 OHLC)

Reaproveitada a configuração do run interrompido, para o comparativo ser válido:

- `Profiles/Tester/XAI_bt_XAUUSD_M5.ini` — `Model=1` (1 minute OHLC),
  `FromDate=2026.10.01`, `ToDate=2026.11.30`, XAUUSD M5, depósito 13 000 USD,
  leverage 100, `Optimization=0`.
- `Profiles/Tester/XAI_bt_XAUUSD_M5.set` — inputs copiados do gráfico vivo, com
  os desvios obrigatórios do tester: `AIUseGateway=false` (WebRequest não existe
  no Strategy Tester), `BlockZeroAIScore=false`, `AIGatewayToken` vazio (segredo
  não se escreve em ficheiro de teste).

`run_id = 7714742379087255373`.

---

## 5. O que exige decisão do DONO

1. **USDBRL na frota.** `prediction_USDBRL.json` está vivo (M5, NEUTRAL), mas
   `SymbolsExclude='USDRUB,USDBRL'` faz o gráfico gastar ciclo sem poder operar.
   Também é o único símbolo declarado como "cotação morta" no `DECLARADO.json`
   (`preco morto ultimo tick ha 13506`). Opções: (a) manter excluído e remover o
   gráfico; (b) manter como observador; (c) tirar do `SymbolsExclude` — só esta
   mexe em exposição real. **Não executo nenhuma sem ordem.**
2. **MULTI_FIAT está publicável, mas no limite** (4/5 folds, média 18 % acima do
   piso). Pergunta: quer margem maior (subir `PUBLICACAO_MIN_EDGE` ou
   `MIN_FOLDS_POSITIVOS`), ou manter a porta como está e aceitar que o artefato
   possa cair no próximo retreino?
3. **Alarme para queda simultânea gateway+terminal.** O buraco de 7h19 só foi
   descoberto por leitura manual; o heartbeat devolve 0 e não avisa. Quer que eu
   proponha um alarme (Telegram/arquivo de estado com timestamp) que dispare
   quando o serviço de refresh ficar sem ciclo por mais de N minutos?
