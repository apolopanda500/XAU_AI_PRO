# PROVA DE EXECUCAO EM XAUUSD — 30/11/2026 (duas provas: 10:17 e 12:36, hora local)

Conta demo 113568614 (MetaQuotes-Demo, hedging) | EA `XAU_AI_PRO` **v1.2.248** build 2026.11.30
Perfil `XAI_FROTA13` (13 graficos M5) | risco em vigor: `RiskPerTradeUsd=6.0`,
`MaxRiskPerTradeUsd=7.0`, `MicroAccountRiskCapUsd=7.0`

Este documento regista o **fim da trava dupla** que impedia o XAUUSD de entrar:
o teto de risco (resolvido pela subida autorizada) e o `POSITION GUARD` (resolvido pelo
dono, que fechou as duas posicoes manuais).

---

## 1. Linha temporal medida (jornal do EA)

| hora local | evento |
|---|---|
| 10:16:39.031 | `[RISCO EM VIGOR] regra=ABSOLUTO 6.00 USD ... teto absoluto=7.00` |
| 10:16:39.031 | `[PERM] XAUUSD | MQL_TRADE_ALLOWED=1 ... PODE NEGOCIAR nesta instancia` |
| 10:16:39.023 | `[CHECKLIST] 17/17 passed | sem falhas | READY=SIM` (13/13 instancias) |
| 10:17:15.951 | `[SCANNER] SIGNAL OK | XAUUSD | Signal=-1` |
| 10:17:15.951 | `[POSITION GUARD] XAUUSD | posicao MANUAL aberta no mesmo simbolo | entrada na direcao OPOSTA recusada | dir_manual=1 | sinal=-1 | modo=1` |
| 10:17:15.952 | `[SCANNER] BLOCK | ExecFail | XAUUSD | Signal=-1` |
| 10:17:16 → 10:17:35 | 33 x `EXECUTION FAIL | CanOpenPosition=false | symbol=XAUUSD` |
| **10:17:35 / 10:17:36** | **posicoes manuais fechadas — `reason=Client`** (nao foi o EA) |
| 10:17:38.095 | `[RISK] RISCO REAL DA ORDEM | XAUUSD | DENTRO_DO_TETO | lote=0.010 | R=553 pts | risco=5.53 USD | teto=7.00 USD | 79.0% do teto` |
| 10:17:38.095 | `EXECUTION: LOTE DINAMICO | XAUUSD | Conviccao=ELITE | Conf=100.0 | ADX=36.3 | Fator=4.00 | Base=0.020 | Final=0.010` |
| 10:17:38.095 | `EXECUTION: SEM STOP NA ENTRADA | XAUUSD | risco de referencia=300 pts | alvo=600 pts` |
| 10:17:38.095 | `EXECUTION: SIMULACAO APROVADA | XAUUSD | Prob=0.95 | RR=2.00` |
| **10:17:38.328** | **`[EXECUTION] SELL 0.01 XAUUSD @ 3647.79000 | Ticket: 11650248164 | Result: SUCCESS`** |
| 10:17:38.393 | `[SCANNER] TRADE SUCCESS | XAUUSD | Signal=-1` |
| 10:17:52 | posicao do EA fechada — `reason=Client`, resultado **-1.21 USD** |
| 10:17:53.493 | `[SCANNER] BLOCK | JaNegociado | XAUUSD` |
| 10:20:00.141 | `[SCANNER] BLOCK | Cooldown | XAUUSD | faltam=158s` |

Instancia que executou: `USDSEK,M5` (dona do pipeline naquele ciclo). O `[PIPELINE]` alterna
entre instancias (`dono=110947606573402`, `114064767004478`, `114069081817029`), e a escolha
do simbolo e feita por `[SCANNER]` — **nenhum simbolo e presumido**.

## 2. Ordens no historico (conta, symbol XAUUSD, 30/11)

| order | tipo | hora servidor | vol | preco | motivo | resultado |
|---|---|---|---|---|---|---|
| 11650246685 | sell (fecho da 11649400325) | 15:17:35 | 0.05 | 3648.32 | Client | -20.65 USD |
| 11650247130 | sell (fecho da 11649964137) | 15:17:36 | 0.05 | 3648.32 | Client | +20.80 USD |
| **11650248164** | **sell (abertura EA)** | **15:17:38** | **0.01** | **3647.78** | **Expert, magic 2026001** | TP 3641.79 |
| 11650253491 | buy (fecho da 11650248164) | 15:17:52 | 0.01 | 3648.99 | Client | -1.21 USD |

As duas posicoes manuais e a posicao do EA **nao fecharam por TP nem por SL**: todas as
saidas tem `reason=Client`, ou seja, fecho iniciado do lado do operador. O ticket
11649400325 foi fechado as 15:17:35 — **antes** de o EA tentar, nao depois; o preco de
fecho (3648.32) estava longe do TP (3653.03).

## 3. O que isto prova, e o que NAO prova

**Provado por medicao:**
- o teto de risco deixou de ser a trava: `risco=5.53 USD` contra `teto=7.00` -> `DENTRO_DO_TETO`;
- o lote minimo do XAUUSD passou: ordem real de `0.01` aceite pela corretora (`Result: SUCCESS`);
- a cadeia `SCANNER -> VALIDATION+SCORE -> RISK -> EXECUTION` funciona de ponta a ponta
  com o novo orcamento;
- `[PERM]` e `[CHECKLIST]` limpos nas 13 instancias; `[ENVELOPE]` e
  `ENVELOPE_SEM_SOBRA_MIN_LOT` **nao voltaram** a aparecer.

**Nao provado:**
- que o resultado seja positivo — a unica entrada XAUUSD do dia fechou em **-1.21 USD** por
  decisao do operador 14 segundos depois de abrir; uma amostra de 1 nao mede nada;
- que o teto de 7.00 aguente um 1R maior: se o ATR subir, `R` cresce e `risco` pode passar
  de 7.00 -> o `LOT CAP REAL` cortara abaixo do lote minimo e voltara o `ENVELOPE`. O valor
  foi dimensionado para `R=553 pts` (hoje 5.53 USD); margem ate 700 pontos.

## 4. Trava que restou (e como caiu)

`EnableManualExposureGuard=true`, `ManualGuardMode=1`, `ManualGuardAllowSameDirection=false`:
com posicao manual aberta no mesmo simbolo, a entrada na direcao oposta e recusada
(`dir_manual=1`, `sinal=-1`). Nao foi alterado no EA — **o dono fechou as posicoes manuais** e
o guard deixou de ter o que bloquear. O guard continua ligado: se voltar a haver posicao
manual em XAUUSD contra o sinal, a entrada volta a ser recusada. Isso e desenho, nao defeito.

## 5. Ponto de atencao aberto (nao alterado)

`MaxDailyLossUsd = 10.0` continua **igual ao que estava**. Com risco real de 5.53 USD por
trade, o dia aguenta ~1.8 perdas antes de o `SafetyManager` fechar a operacao. Se a intencao
for deixar a suite correr o dia, o limite tem de subir (sugestao: 20-24 USD) — **decisao do
dono**, nao foi tocado.

## 6. Estado no fim desta medicao (10:20 local / 15:19 servidor)

- `connection: synchronized`, build 6361, `experts_trade_allowed=true`, `mcp_trade_allowed=true`
- banca 13258.58 USD | equity 13257.80 | margem 183.61 | livre 13074.19 | flutuante -0.78
- posicoes do EA abertas: EURUSD 0.01 (+0.33), GBPUSD 0.02 (+0.52), AUDUSD 0.01 (+0.03),
  USDSEK 0.14 (-1.66) — todas `reason=Expert`, magic 2026001
- XAUUSD: sem posicao; em cooldown de `MinSecondsBetweenTradesPerSymbol=300` ate ~10:22:38
## 7. Prova 2 - 12:36:22, com v1.2.251 e o teto de correlacao em 6

Mesma conta, mesma frota. O que mudou desde a prova 1: `.ex5` recompilado pelo **agente delta**
para **v1.2.251** (1.150.018 B, 11:10:44); `MaxCorrelatedTrades` **3 -> 6**;
`MaxDailyLossPercent` 0.08 -> 0.18 (`[SAFETY] DailyLoss=23.88`); `EnableManualExposureGuard=false`;
piso ATR do USDCNH em 0.003.

| hora local | evento |
|---|---|
| 12:36:19.525-636 | 13/13 `[PERM] ... veredicto=0 \| suite=0 \| PODE NEGOCIAR nesta instancia` |
| 12:36:21.132 | `[MARKET INTELLIGENCE] Score 100.0/100 \| Nivel=MS_INTEL_EXPERT \| Pode negociar: SIM` |
| 12:36:22.035 | `[GLOBAL] XAUUSD \| classe=METAL \| sessao=NOVA_IORQUE GMT=15:36 \| exp xau=0.00 \| usd=19.05 \| teto=30.00%` |
| 12:36:22.158 | `[SIGNAL] NEUTRO \| XAUUSD \| tendencia=BAIXA \| RSI[1]=51.97 RSI[2]=55.49` (o sinal vem da IA, nao da regra) |
| 12:36:22.290 | `[AI] GATEWAY ... disponivel=true` e `[AI] PYTHON \| XAUUSD \| SELL \| SELL=46.27% \| CONF=46.30%` |
| 12:36:22.290 | `[VALIDATION] Spread=15.00 \| Max=2184.98` / `ADX=24.15 \| Min=18.00` / `REGIME OK TREND_DOWN` / `AI OK` / `NEWS OK` / `APPROVED` |
| 12:36:22.291 | `[RISK] CALC USD \| Balance=13264.18 \| Risco=6.00 USD \| Stop=300 pts \| ValorPorLote=300.00 \| Lot=0.02` |
| 12:36:22.291 | `LOT CAP REAL \| 1R=1138 pts \| perda no stop com 0.018 lotes = 20.48 USD > teto 7.00 \| lote -> 0.006` |
| 12:36:22.291 | `[RISK] MIN_LOT_EXCEEDS_RISK_CAP \| risco 11.38 USD > teto 7.00 USD \| liberado (BlockWhenMinLotExceedsRiskCap=false)` |
| 12:36:22.291 | `[RISK] RISCO REAL DA ORDEM \| MIN_LOT_LIBERADO \| lote=0.010 \| R=1138 pts \| risco=11.38 USD \| 162.5% do teto` |
| 12:36:22.291 | `EXECUTION: SEM STOP NA ENTRADA \| risco de referencia=300 pts \| alvo=600 pts` |
| 12:36:22.291 | `[COST] OK \| custo=0.15 US$ = 2.5% do alvo \| spread=15.0 pts \| alvo=600 pts` |
| 12:36:22.291 | `[RISK] RR da entrada \| TP=600 pts \| SL=300 pts \| RR=2.00` |
| **12:36:22.508** | **`[EXECUTION] SELL 0.01 XAUUSD @ 3641.48000 \| Ticket: 11654791824 \| Result: SUCCESS`** (`Retcode=10009`) |
| 12:36:22.575 | `[SCANNER] TRADE SUCCESS \| XAUUSD \| Signal=-1` |
| 12:36:22.575 | `[GROWTH] stop por degrau \| banca=GRANDE \| arma=5.00 \| garante=0.50 \| fecha=5.50 USD` |
| 12:36:22.635 | `[SCANNER] BLOCK \| CanOpen \| XAUUSD` (posicao ja aberta - sem duplicar) |

Ordem no historico: deal **11427722065**, position **11654791824**, `sell 0.01 @ 3641.10`,
TP 3635.48, `reason=Expert`, magic 2026001.

**Provado por medicao (prova 2):**

- a frota voltou inteira depois de trocar 13 `.chr`: 13/13 `PODE NEGOCIAR`, `[CHECKLIST] 17/17 passed`;
- o teto 6 **nao** vetou: zero `CORRELACAO` e zero `MQL_TRADE_ALLOWED=0` na janela 12:36:20-12:55;
- o orcamento novo esta **na memoria**, nao so no ficheiro: `[SAFETY] DailyLoss=23.88 \| DailyDD=0.18%`;
- a IA e a cadeia de validacao voltaram a aprovar, e a corretora aceitou a ordem.

**Nao provado:** o resultado. A posicao abriu com alvo de 5.62 USD; uma amostra de 1 nao mede nada.

## 8. O que a prova 2 expos (aberto, precisa de decisao do dono)

Com o ATR de agora o 1R do ouro e **1138 pontos**, e o lote minimo (0.01) arrisca **11.38 USD**,
**162.5% do teto de 7.00**. O trade passa porque `BlockWhenMinLotExceedsRiskCap=false`.

- **manter liberado:** arrisca ate 11.38 USD por trade no ouro (0.086% da banca), sem bloquear;
- **ligar o bloqueio:** fica **sem XAUUSD** enquanto o ATR estiver alto.

Risco estrutural que se mantem: **sem stop no servidor**. A protecao e o vigia interno, que ja
fechou por regra medida:
`[SEM STOP] VIGIA FECHOU #11651510903 \| USDSGD \| perda 45 pts >= 45 (auto R)` (11:55:26,
-1.36 USD). Funciona, mas depende do EA estar vivo e ligado.
