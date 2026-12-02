# ALFA — estado medido do XAU_AI_PRO (30/11/2026, sessao da manha/tarde)

Conta demo 113568614 (MetaQuotes-Demo) | banca 13269.80 USD (medida as 12:45) | EA **v1.2.252** build 2026.11.30 (`.ex5` 1.155.046 bytes, 12:43:24 - compilado pelo *agente delta*) | prova de execucao em XAUUSD: ver `ALFA_20261130_PROVA_EXECUCAO_XAUUSD.md`
Perfil de graficos: `XAI_FROTA13` (13 graficos M5, 13 instancias do EA) | `MaxCorrelatedTrades` **6** (era 3, autorizado as 12:33 - seccao 15)

---

## 1. Subida do orcamento de risco (AUTORIZADA pelo dono)

Pedido: "Subir o orcamento de risco para o lote minimo do XAUUSD".

| input | antes | agora |
|---|---|---|
| `RiskPerTradeUsd` | 1.0 | **6.0** |
| `MaxRiskPerTradeUsd` (teto real de 1R) | 1.1 | **7.0** |
| `MicroAccountRiskCapUsd` | 1.0 | **7.0** |
| `MaxDailyLossPercent` | 0.08 | **0.18** |
| `MaxDailyLossUsd` | 10.0 | **24.0** |

Contas que justificam os valores: lote minimo XAUUSD = 0.010 com 1R = 559 pontos perde
**5.59 USD**; com stop nominal de 300 pontos perde **3.00 USD**. O teto antigo de 1.10
recusava tudo (`[ENVELOPE] envelope sem sobra para lote minimo` ->
`EXECUTION: LOTE INVALIDO | motivo=ENVELOPE_SEM_SOBRA_MIN_LOT`). Com teto 7.00 o lote
minimo cabe (5.59 <= 7.00). `RiskPerTradeUsd=6.0` da lote 0.02 no stop de 300 pontos, o
`LOT CAP REAL` corta para 0.01 pelo 1R de 559 pontos — ou seja, o EA opera no lote minimo
com o menor risco real possivel.

O limite diario (0.18 / 24.0) e a opcao (a), autorizada depois, e esta explicado na
seccao 5.

## 2. Como foi aplicado (e o que NAO se deve repetir)

1. **`chart_apply_template` NAO serve para isto.** Aplicar template no grafico XAUUSD
   (10:09) mudou o risco como esperado (`teto absoluto=7.00`) mas **desligou o bit
   "Permitir negociacao algoritmica"** daquele grafico:
   `[PERM] MQL_TRADE_ALLOWED=0 ... PROGRAMA sem permissao (bit POR GRAFICO)` e
   `[PIPELINE] SEM PERMISSAO | bastao libertado para uma instancia com permissao`.
2. Caminho usado: editar os inputs **dentro dos `chart01..13.chr` do perfil**, preservando
   UTF-16LE com BOM e `expertmode=5`, e recarregar o perfil inteiro.
   - copia editada em `MQL5\Profiles\Charts\XAI_FROTA13` (backup do estado anterior em
     `MQL5\Files\Backup\XAI_FROTA13_20261130_1015`);
   - `profile_apply("XAI_FROTA13")` as 10:15:41 recarregou os 13 graficos com os inputs
     novos e a permissao intacta.
3. **Armadilha real encontrada:** a primeira recarga (10:13) falhou nos 13 graficos com
   `MQL5: cannot open file 'XAU_AI_PRO.ex5'` + `loading of XAU_AI_PRO (X,M5) failed [556]`
   — o `.ex5` estava a ser reescrito nesse instante (ficou gravado as 10:14:32). Sintoma:
   13 graficos abertos e **zero EA**, forward test parado por ~2 min. Corrigido repetindo
   a recarga depois de confirmar o `.ex5` (1.147.188 bytes, 10:14:32).

## 3. Prova de que ficou a operar (medido, nao inferido)

- `[RISCO EM VIGOR] regra=ABSOLUTO 6.00 USD | ... | teto absoluto=7.00` em **13/13 inits**
  (10:15:44 - 10:15:45).
- `[PERM] MQL_TRADE_ALLOWED=1 ... PODE NEGOCIAR nesta instancia` em **13/13** (10:15:44+).
- `Experts: expert XAU_AI_PRO (X,M5) loaded successfully` para os 13 simbolos (10:15:41-44).
- Ordens reais da suite abertas em 15:15:46-15:16:02 (hora do servidor):
  EURUSD 0.01 buy, GBPUSD 0.02 buy, USDJPY 0.03 buy, AUDUSD 0.01 buy — `reason=Expert`,
  `magic=2026001`, todas com TP e `comment=XAU_AI_PRO`.
- `[AI] GATEWAY | XAUUSD | M5 | 1067 bytes | disponivel=true` (gateway 9027 vivo).

## 4. XAUUSD: a travessa do POSITION GUARD caiu (por acao do dono)

- `[SCANNER] BLOCK | NoSignal | XAUUSD` era o bloqueio tecnico inicial (RSI[1]=37.38,
  tendencia BAIXA; a regra pede BUY com RSI<45 **e a subir**).
- Quando o sinal apareceu (`Signal=-1` as 10:17:15.951) o EA recusou por
  `[POSITION GUARD] XAUUSD | posicao MANUAL aberta no mesmo simbolo | entrada na direcao
  OPOSTA recusada | dir_manual=1 | sinal=-1 | modo=1`, seguido de 33x
  `EXECUTION FAIL | CanOpenPosition=false | symbol=XAUUSD` (10:17:16 - 10:17:35).
  Causa: duas posicoes manuais do dono no simbolo (11649400325 e 11649964137, 0.05 cada,
  sem SL) e `ManualGuardAllowSameDirection=false`.
- **A travessa caiu por acao do dono, nao do EA:** as duas manuais foram fechadas as
  15:17:35/36 do servidor com `reason=Client` (precos 3648.32, longe dos TP 3653.03 e
  3650.48), resultados -20.65 e +20.80 USD. **2 segundos depois o EA entrou**:
  `[RISK] RISCO REAL DA ORDEM | XAUUSD | DENTRO_DO_TETO | lote=0.010 | R=553 pts |
  risco=5.53 USD | teto=7.00 USD | 79.0% do teto` ->
  `[EXECUTION] SELL 0.01 XAUUSD @ 3647.79000 | Ticket: 11650248164 | Result: SUCCESS`.
- O proprio trade do EA (11650248164) foi fechado 14s depois, tambem `reason=Client`,
  -1.21 USD (TP era 3641.79). **RESPONDIDO pelo dono** ("Quem fechou os ticket eu dono"):
  os tres tickets (11649400325, 11649964137, 11650248164) foram fechados por ele - duvida encerrada, nada a apurar.

## 5. Limite de perda diaria — SUBIDO (opcao (a), AUTORIZADA pelo dono)

O ponto de atencao da medicao anterior era: `MaxDailyLossUsd=10.0` (limite real do dia =
10.61 USD) e menor que 2 trades do novo orcamento (5.53 USD cada) — o dia fecharia depois
de ~1.8 perdas. O dono respondeu **"a"**: subir o limite.

**A medicao que mudou a decisao:** no jornal o SafetyManager publicava
`[SAFETY] SafetyManager initialized | DailyLoss=10.61 | DailyDD=0.08%` — 10.61 e
**0.08% de 13258.58**, nao 10.00. Lendo `Core/Config.mqh:1336` (`OrcamentoDiarioPerda()`,
v1.2.230 de 24/11/2026, "DECISAO DO DONO"):

```mql5
double orcamento=(balance>0.0 && MaxDailyLossPercent>0.0 ? balance*MaxDailyLossPercent/100.0 : 0.0);
double teto=orcamento;
if(teto<=0.0 && MaxDailyLossUsd>0.0) teto=MaxDailyLossUsd;   // so entra se o % estiver desligado
```

Ou seja: **quem manda e o percentual**. Editar so o `MaxDailyLossUsd` nao teria mudado
nada. Por isso foram alterados os dois:

| input | antes | agora | efeito medido |
|---|---|---|---|
| `MaxDailyLossPercent` | 0.08 | **0.18** | `DailyLoss=23.87` (0.18% de 13258.58) |
| `MaxDailyLossUsd` | 10.0 | **24.0** | rede de seguranca se o percentual for desligado |

Resultado: ~4 trades de 5.53 USD em vez de ~1.8, sem mexer no risco por trade.

**Metodo (o mesmo da seccao 2, com uma volta extra):** `profile_apply("XAI_FROTA13")`
devolveu `ok:false` porque o perfil **ja estava selected**. Foi preciso:
backup -> editar os 13 `.chr` (UTF-16LE+BOM, `expertmode=5` preservado) -> copia dos
editados para `MQL5\Files\Backup\XAI_FROTA13_edit_1025` (o MT5 regrava os `.chr` a partir
da memoria ao sair do perfil) -> `profile_apply("XAI_TMP_D226")` `ok:true` -> repor os
`.chr` editados -> `profile_apply("XAI_FROTA13")` `ok:true` as ~10:27.

Script usado (unico artefacto de automacao criado):
`MQL5\Files\Temp\daily_loss_24.ps1` — valida tamanho/timestamp do `.ex5` antes de tudo
(1147022 bytes, 10:16:38), faz backup e imprime tabela de verificacao.

Backups: `XAI_FROTA13_20261130_1015`, `XAI_FROTA13_20261130_1025` (antes do 0.18/24.0),
`XAI_FROTA13_edit_1025` (copia dos editados).

## 6. Verificacao pos-recarga (medida, 10:27:27-33)

- **13/13** `[SAFETY] SafetyManager initialized | DailyLoss=23.87 | DailyDD=0.18% |
  MaxTrades=200 | MinMargin=1.00`
- **13/13** `[PERM] <SIMBOLO> | MQL_TRADE_ALLOWED=1 TERMINAL_TRADE_ALLOWED=1
  ACCOUNT_TRADE_ALLOWED=1 ACCOUNT_TRADE_EXPERT=1 TERMINAL_CONNECTED=1 | veredicto=0 |
  suite=0 | PODE NEGOCIAR nesta instancia` — nenhuma instancia perdeu o bit.
- A frota voltou a operar sem intervencao: 11650538276 buy 0.01 USDCHF @0.83941 (TP
  0.84541) e 11650538561 buy 0.03 USDJPY @159.519 (TP 160.119), ambas `reason=Expert`,
  `magic=2026001`, as 15:27:29/30 do servidor.
- Conta as 10:28 (15:28 servidor): banca 13258.58 | equity 13257.80 | margem 183.61 |
  livre 13074.19 | flutuante -0.78. XAUUSD sem posicao.
- Nenhum `.mq5`/`.mqh` foi editado nem recompilado; nenhuma posicao foi aberta, fechada
  ou modificada pelo agente.

## 7. Filtros que continuam a vetar simbolos (por desenho)

`[VALIDATION] BLOCK | VOLATILITY/REGIME` (ex.: EURUSD em momentos de ATR baixo; o USDCNH
foi desbloqueado as 10:39 — ver seccao 9):
`IsGoodMarket()` exige regime != NONE e ATR entre 0.005% e 2.0% do preco
(`Filters/MarketRegime.mqh`). Nao e bug nem travamento do EA — e o filtro a funcionar.
Pedido do dono e "0 travas": se este veto nao for desejado, tem de ser dito
explicitamente, porque afrouxa-lo muda a qualidade das entradas.

## 8. Contas em aberto que podem trazer a travessa de volta

- Se o ATR subir e o 1R passar de ~700 pontos, o lote minimo do XAUUSD deixa de caber no
  teto de 7.00 USD e o `ENVELOPE_SEM_SOBRA_MIN_LOT` regressa. O teto tem de acompanhar a
  volatilidade.
- **POSITION GUARD DESLIGADO em 30/11** por autorizacao explicita do dono ("POSITION GUARD autorizado desligar").
  `EnableManualExposureGuard` passou a `false` nos 13 graficos; `ManualGuardMode=1` e
  `ManualGuardAllowSameDirection=false` ficaram como estavam. O EA pode entrar na direcao oposta a posicao manual do mesmo simbolo.
- O `.ex5` voltou a mudar debaixo da frota (1.147.022 -> **1.150.018** bytes, 11:10:44, **v1.2.251**).
  **RESPONDIDO pelo dono**: a recompilacao das 11:10:44 foi do **agente delta** (outro agente), com o terminal a correr. Nao foi o agente alfa - nada a apurar.

## 9. USDCNH — feed desbloqueado (pedido explicito do dono, autorizado)

**Sintoma medido** (10:15:50.280 e 10:16:44.054):

```
[VALIDATION] BLOCK | VOLATILITY/REGIME | USDCNH | Regime=TREND_DOWN | ATR%=0.004 |
banda=0.005..2.00 | regra=IsGoodMarketTREND_DOWN
```

**Causa:** `IsGoodMarket()` (`Filters/MarketRegime.mqh`) exige `regime != REGIME_NONE` **e**
`IsHealthyVolatility()`. A banda vem de dois inputs de `Core/Config.mqh:637-638`:
`MinHealthyAtrPct = 0.005` (piso, em % do preco) e `MaxHealthyAtrPct = 2.00` (teto). O ATR
M5 do USDCNH e ~26 pontos em 6.655 = **0.004%**, abaixo do piso 0.005. O proprio comentario
v1.2.248 / P1.3610 no `MarketRegime.mqh` ja registava que essa banda foi calibrada para o
**ouro** e que mede o instrumento, nao o mercado: USDCAD ATR%=0.02, GBPUSD 0.03, EURUSD
0.03, NZDUSD 0.04, XAUUSD 0.13 (medido 09:32-09:49 com v1.2.247).

**Alteracao aplicada:** `MinHealthyAtrPct` **0.005 -> 0.003 SO no `chart10.chr` (USDCNH)**.
Os outros 12 graficos continuam em 0.005 (o XAUUSD precisa do piso alto). Nenhum `.mq5` /
`.mqh` foi tocado, nada foi recompilado — o input e por grafico, vive no `.chr`.

**Metodo (e a armadilha que custou uma tentativa):**
1. Backup: `MQL5\Files\Backup\chart10_before_atr003_20261130.chr` (21224 bytes).
2. Script `MQL5\Files\Temp\usdcnh_atr_003.ps1`: valida `expertmode=5`, substitui ou insere
   `MinHealthyAtrPct=0.003` (ancora `MaxDailyLossPercent`), grava UTF-16LE + BOM e imprime
   tabela de verificacao.
3. **1a tentativa PERDIDA:** o script gravou e a verificacao passou, mas ao trocar de perfil
   (`profile_apply("XAI_TMP_D226")` -> voltar a `XAI_FROTA13`) o MT5 **regravou os `.chr` a
   partir da memoria** e o ficheiro voltou com `MinHealthyAtrPct=0.005` (21306 bytes).
   Licao: editar `.chr` **com o perfil fora**, ou editar **com o perfil ativo e reaplicar**
   logo a seguir.
4. **2a tentativa (a que ficou):** regex direto
   `Replace('MinHealthyAtrPct=0\.005','MinHealthyAtrPct=0.003',1)` no `chart10.chr` com o
   perfil ativo, `profile_apply("XAI_FROTA13")` devolveu `ok:true`.
5. Copia do editado: `MQL5\Files\Backup\chart10_after_atr003_20261130.chr` (21224 bytes).

**Prova de que ficou a operar** (jornal, 10:39:02 - 10:39:07):

```
[START] XAU_AI_PRO v1.2.248 | conta=113568614 | simbolo=USDCNH | saldo=13264.05
[RISCO EM VIGOR] regra=ABSOLUTO 6.00 USD | teto absoluto=7.00
[PERM] USDCNH | MQL_TRADE_ALLOWED=1 TERMINAL_TRADE_ALLOWED=1 ACCOUNT_TRADE_ALLOWED=1
       ACCOUNT_TRADE_EXPERT=1 TERMINAL_CONNECTED=1 | veredicto=0 | suite=0 |
       PODE NEGOCIAR nesta instancia
[SAFETY] SafetyManager initialized | DailyLoss=23.88 | DailyDD=0.18% | MaxTrades=200
[BROKER] USDCNH | digits=5 point=0.00001 | lot=0.01-1000.0 step=0.01 | stops=0 freeze=0
         | fill=ORDER_FILLING_FOK | slippage=21
```

**Resultado medido:** na janela 10:39:10 - 10:42 nao ha **uma unica** linha
`[VALIDATION] BLOCK | VOLATILITY/REGIME` do USDCNH (consulta `filter=VALIDATION`: 14
registos, nenhum do USDCNH; os simbolos que aparecem estao `READY=15 BLOCKED=0` ou
`REGIME OK`). O veto do USDCNH caiu.

**Custo assumido:** com piso 0.003 no USDCNH, uma entrada continua possivel ate ATR% 0.003;
abaixo disso o mesmo veto regressa. O piso global dos restantes 12 graficos nao mudou.

## 10. Estado do forward test as 10:41 (medido)

Conta 113568614 (MetaQuotes-Demo, hedging, synchronized, ping 220 ms):
banca **13264.05** | equity 13264.42 | margem 40.90 | livre 13223.52 | flutuante +0.37.

| ticket | simbolo | lado | lote | abertura | TP | P/L |
|---|---|---|---|---|---|---|
| 11650201779 | EURUSD | buy | 0.01 | 1.08966 | 1.09566 | -0.33 |
| 11650538276 | USDCHF | buy | 0.01 | 0.83941 | 0.84541 | +0.43 |
| 11651004058 | USDCAD | buy | 0.02 | 1.42547 | 1.43148 | +0.21 |

Todas `reason=Expert`, `magic=2026001`, `comment=XAU_AI_PRO`. XAUUSD **sem posicao**.

**O `erro_api=4503` do USDCAD resolveu-se sozinho:** as 10:27:30.119 o ciclo falhou
(`[EXECUTION] BUY 0.02 USDCAD @ 1.42719 | FAILED: RETRY_FAILED` +
`ERRO EXECUCAO | USDCAD | Signal=1 | Result=EXEC_RETRY_FAILED | CAUSA=erro_api=4503`) e as
10:39:04 o ciclo seguinte abriu o mesmo 0.02 em 1.42547 (ticket 11651004058). Nao recorreu
depois disso — era preco invalido momentaneo no retry, nao defeito de codigo.

**O ciclo 10:39-10:40 fechou sem trades, e o motivo nao e broker:**

```
[SCANNER] RESUMO | visitas=154 | sinais=67 | trades=0 | bloqueios=154 | NoSignal=87
ExecFail=67 | ADX(sem/ok)=0/555 | SIG(sem/neutro)=0/154
```

O unico simbolo com `ExecFail` e o USDCZK, e a causa esta escrita no jornal:

```
EXECUTION: LOTE DINAMICO | USDCZK | Conviccao=BASE | Conf=99.0 | ADX=26.1 | Fator=1.00
                          | Base=0.500 | Final=0.150
EXECUTION: CUSTO BLOQUEADO | USDCZK | custo 1.07 US$ = 26.7% do alvo (4.02 US$) e 53.3%
                          do risco (2.01 US$) | alvo minimo para pagar o custo: 267 pts
```

E o portao de custo a funcionar (spread do USDCZK muito largo, `slippage=254`), nao uma
recusa de execucao.

**Contas em aberto (ambas fechadas nesta sessao):** o `POSITION GUARD` foi **DESLIGADO** por autorizacao do dono e os tres tickets (11649400325 / 11649964137 / 11650248164) foram fechados pelo proprio dono (`reason=Client`) - ver seccoes 13 e 14.

---

## 11. Queda e restauro do bit de negociacao (11:11 - 11:19) - medido

Antes da reconstrucao da frota houve uma perda total do bit "Permitir negociacao algoritmica".

- **11:11-11:18** os 13 `.chr` do perfil ficaram com `expertmode=0` **dentro do bloco
  `<expert>`** (o `expertmode=0` da linha ~448 pertence ao bloco `name=Main` e nao conta).
  Sintoma no jornal: `[SISTEMA] EA finalizado (reason=2)` / `(reason=7)` / `(reason=9)` e
  `[PERM] <SIMBOLO> | MQL_TRADE_ALLOWED=0 ... | veredicto=3 | suite=3 | PROGRAMA sem
  permissao` + `[PIPELINE] SEM PERMISSAO`.
- **Correcao:** `MQL5\Files\Temp\perm_fix.ps1` (1880 bytes) localiza o bloco `<expert>...
  </expert>` e substitui **so a primeira** ocorrencia de `expertmode=0` por `expertmode=5`,
  gravando UTF-16LE + BOM. Backups: `XAI_FROTA13_20261130_1120` (estado quebrado) e
  `XAI_FROTA13_edit_1120` (copia corrigida).
- **Prova do restauro:** 13/13 `[PERM] ... MQL_TRADE_ALLOWED=1 ... veredicto=0 | suite=0 |
  PODE NEGOCIAR nesta instancia` entre 11:19:06 e 11:19:08.

**Licao operacional:** o bit e **por grafico** e vive no `.chr` (`expertmode=5`). Qualquer
troca de perfil, template ou reconstrucao de ficheiros pode perde-lo sem aviso - o terminal
e a conta continuam `TERMINAL_TRADE_ALLOWED=1` / `ACCOUNT_TRADE_ALLOWED=1`, o que faz o
diagnostico parecer do servidor quando o defeito e local.

## 12. A frota perdeu 12 dos 13 `.chr` e foi reconstruida (11:19 - 11:30)

Depois do duplo `profile_apply` das 11:19, a pasta `MQL5\Profiles\Charts\XAI_FROTA13`
ficou com **apenas** `chart02.chr` (21358 bytes, 14:18:43Z) + `order.wnd` (366 bytes). Os
outros 12 `.chr` foram apagados/reescritos pelo terminal, embora os 13 EAs continuassem a
correr em memoria. Um crash nesse estado perderia a parametrizacao de 12 graficos.

Reconstrucao executada, por esta ordem:

1. `MQL5\Files\Temp\fleet_restore_20261130.ps1` (2158 bytes) edita os 13 `.chr` de
   `XAI_ALFA_R6` (perfil que existe como **pasta** mas **nao esta registado** em
   `profile_list`): `MaxDailyLossPercent` 0.08 -> 0.18, `MaxDailyLossUsd` 10.0 -> 24.0,
   `EnableManualExposureGuard` true -> false, e insere `MinHealthyAtrPct=0.003` **so** no
   `chart10.chr` (USDCNH). Verificacao 13/13 OK, UTF-16LE + BOM.
   Backup do estado pre-edicao: `MQL5\Files\Backup\XAI_ALFA_R6_bak_20261130_1128`.
2. Backup do estado degradado: `MQL5\Files\Backup\XAI_FROTA13_bak_20261130_1130`
   (so `chart02.chr` + `order.wnd`).
3. `profile_apply("XAI_ALFA_R6")` -> `ok:false` (nao registado) -> **nao se pode aplicar**.
   `profile_apply("Default")` -> `ok:true`; `Copy-Item` dos 13 `.chr` -> `XAI_FROTA13`;
   `profile_apply("XAI_FROTA13")` -> `ok:true`.
4. Estado final dos ficheiros: `chart01..13.chr` entre 21162 e 21226 bytes, `order.wnd` 28.

**Prova de que a frota reconstruida arrancou (jornal, 11:30:26 - 11:30:42):**

- 16 `[START] XAU_AI_PRO v1.2.251 | conta=113568614 | saldo=13267.66` (13 da frota + um
  grafico de sonda `GOLD` + repeticao de `EURUSD`/`XAUUSD` no segundo arranque).
- **13/13** `[PERM] ... MQL_TRADE_ALLOWED=1 ... veredicto=0 | suite=0 | PODE NEGOCIAR`.
- **13/13** `[RISCO EM VIGOR] regra=ABSOLUTO 6.00 USD | risco por trade=6.00 USD (0.045% do
  saldo) | teto por simbolo=30.00% do saldo | teto absoluto=7.00`.
- **13/13** `[SAFETY] SafetyManager initialized | DailyLoss=23.88 | DailyDD=0.18% |
  MaxTrades=200 | MinMargin=1.00`.
- **Zero** `[PIPELINE] SEM PERMISSAO` depois das 11:29. **Zero** `[VALIDATION] BLOCK` entre
  11:20 e 11:40.

**Dois factos que parecem defeito e nao sao:**

- **11:30:26** `EURUSD` e `XAUUSD` arrancaram com `MQL_TRADE_ALLOWED=0` (e um `GOLD` de
  sonda com `DailyLoss=13267.66 | DailyDD=100.00%`, ou seja sem referencia de dia). Esse
  arranque parcial **corrigiu-se sozinho** as 11:30:40/41, com os dois a `veredicto=0`.
  O grafico `GOLD` ja nao esta aberto.
- O campo `DailyLoss=` do `[SAFETY]` imprime o **orcamento**, nao a perda realizada. Prova
  numerica: as 11:30:26 dizia `10.61` = 0.08% de 13267.66 (orcamento antigo) e as 11:30:40
  passou a `23.88` = 0.18% de 13267.66 (orcamento novo). Serve, portanto, como **prova de
  que o novo limite esta em vigor na memoria**, nao apenas no `.chr`.

## 13. Decisoes do dono nesta sessao (registadas)

| Decisao (palavras do dono) | O que foi feito | Estado |
|---|---|---|
| "POSITION GUARD autorizado desligar" | `EnableManualExposureGuard` true -> **false** nos 13 graficos; `ManualGuardMode=1` e `ManualGuardAllowSameDirection=false` mantidos | FEITO |
| "Quem fechou os ticket eu dono" | 11649400325 (-20.65), 11649964137 (+20.80), 11650248164 (-1.21), todos `reason=Client` | ENCERRADO |
| "Piso global 0.005 por enquanto deixa assim" | `MinHealthyAtrPct=0.005` nos 12 graficos; **so** o USDCNH (chart10) fica em 0.003 | FEITO |

O piso 0.005 continua a vetar simbolos de ATR baixo por desenho (`[VALIDATION] BLOCK |
VOLATILITY/REGIME`). Isso **nao** foi alterado - e o filtro a funcionar, nao uma trava do EA.

## 14. Estado medido as 11:33 (fim do ciclo)

Conta 113568614 (MetaQuotes-Demo, hedging, `synchronized`, build 6361, ping 220 ms):
banca **13266.78** | equity **13274.31** | margem 150.00 | livre 13124.31 | flutuante **+7.53**
| swaps 0.00 | comissoes 0.00. `experts_trade_allowed=true`, `mcp_trade_allowed=true`.

| ticket | simbolo | lado | lote | abertura | TP | P/L |
|---|---|---|---|---|---|---|
| 11650538276 | USDCHF | buy | 0.01 | 0.83941 | 0.84541 | +3.75 |
| 11651004058 | USDCAD | buy | 0.02 | 1.42547 | 1.43148 | +2.55 |
| 11651505648 | USDJPY | buy | 0.03 | 159.582 | 160.176 | -0.11 |
| 11651508418 | USDJPY | buy | 0.03 | 159.580 | 160.178 | -0.08 |
| 11651510903 | USDSGD | buy | 0.04 | 1.29186 | 1.29788 | +1.11 |
| 11651924285 | USDSEK | buy | 0.02 | 10.32001 | 10.32750 | +0.31 |

Todas `reason=Expert`, `magic=2026001`, `comment=XAU_AI_PRO`, todas com TP.

**XAUUSD operou com o orcamento novo e ganhou (prova da subida de risco):**
`sell 0.01 XAUUSD @ 3629.08` as 15:42:25 do servidor (ticket 11651095845) -> fecho por
`Take profit` em 3623.10 as 15:55:10, **+5.98 USD** (deal 11424187006). O lote minimo
coube no teto 7.00 e o trade pagou o proprio risco.

**Fechos do dia pelo EA (hora do servidor):** USDSEK TP +8.14 (15:38:48), XAUUSD TP +5.98
(15:55:10), AUDUSD -0.46 (15:30:03), USDJPY -0.87 (15:30:19), GBPUSD -1.34 (15:35:40),
EURUSD -0.57 (15:43:58), GBPUSD -1.26 (16:01:41), EURUSD -0.54 (16:28:01), AUDUSD -0.88
(16:31:05), USDJPY -0.71 (15:17:16). Saldo do dia nas operacoes do EA: **+6.43 USD**.

**Nada foi tocado pelo agente:** nenhum `.mq5`/`.mqh` editado, nada recompilado, nenhuma
posicao aberta, fechada ou modificada. O `.ex5` v1.2.251 (1.150.018 bytes, 11:10:44) foi
gravado **antes** deste ciclo - o dono confirmou que a recompilacao foi do **agente delta**.

**Contas em aberto:**
1. ~~Confirmar a autoria da recompilacao v1.2.251~~ - **FECHADO**: foi o *agente delta* (resposta do dono).
2. ~~`MaxCorrelatedTrades=3`~~ - **FECHADO**: subiu para **6** por autorizacao do dono (seccao 15).
3. Se o ATR do XAUUSD subir e o 1R passar de ~700 pontos, o lote minimo volta a nao caber no
   teto 7.00 e o `ENVELOPE_SEM_SOBRA_MIN_LOT` regressa.
---

## 15. Teto de correlacao 3 -> 6 (AUTORIZADO pelo dono)

**Pedido do dono:** "Quer que o MaxCorrelatedTrades=3 suba? autorizado sim suba".

**O que a guarda faz** (`Filters/GlobalScenario.mqh`, `CurrencyExposureGuard()`): para cada
**perna** do simbolo (`CurrencyTradesOnSide`) conta as posicoes abertas naquele lado da moeda
e compara com **dois** tetos - `MaxCorrelatedTrades` (contagem) e `MaxCorrelatedRiskPercent=30`
(dinheiro, 30% do saldo). Ha piso de 1 risco por trade quando `EnableGrowthPolicy` e o saldo
< `GrowthSmallLimitUsd` (v1.2.217 / D-221) e tolerancia de 1% no teto de dinheiro.

**Porque 3 nao segurava:** com teto 3 estavam abertas **5 pernas USD LONGAS** ao mesmo tempo
(USDCHF, USDCAD, USDJPY x2, USDSGD, USDSEK). As 13 instancias avaliam a guarda no **mesmo
instante, em paralelo**, e todas passam antes de qualquer ordem preencher - o teto 3 na
pratica deixou entrar 5. Subir para 4 ou 5 nao fechava a janela; 6 cobre o pior caso medido.

**Porque 6 e seguro:** 6 x 6.00 USD = 36 USD = **0.27% da banca**, muito dentro de
`MaxTotalRiskPercent=30` (30% do saldo) e `MaxExposurePercent=20`. Medido no primeiro sinal
depois da mudanca: `[GLOBAL] XAUUSD | classe=METAL | exp xau=0.00 | usd=19.05 | teto=30.00%`.

**Como foi aplicado** (sem reanexar o EA e sem tocar em `.mq5`/`.mqh`):

1. `profile_apply("Default")` -> `ok:true` (perfil fora da memoria; o MT5 regrava o `.chr` ao sair do perfil).
2. Backup dos 13 `.chr` para `MQL5\Files\Backup\XAI_FROTA13_bak_1145`.
3. `Replace` de `MaxCorrelatedTrades=3` por `MaxCorrelatedTrades=6`, UTF-16LE, nos 13 ficheiros.
4. `profile_apply("XAI_FROTA13")` -> `ok:true`.

**Prova da edicao:** `FICHEIROS: 13 | LINHAS COM =6: 13 | LINHAS COM =3: 0`, todos com
`expertmode=5` preservado, 21.346..21.384 bytes por ficheiro.

**Prova no jornal depois da recarga (12:36):** 13/13 `[PERM] ... veredicto=0 | suite=0 | PODE
NEGOCIAR nesta instancia` as 12:36:19.525-636; **zero** linhas `CORRELACAO` e **zero**
`MQL_TRADE_ALLOWED=0` na janela 12:36:20-12:55. A guarda continua a **medir** a exposicao
(`[GLOBAL] ... usd=19.05`) sem vetar.

**Efeito imediato medido:** as 12:36:22 o EA abriu `SELL 0.01 XAUUSD @ 3641.48`
(ticket 11654791824, `[RETRY] SUCCESS ... Retcode=10009`, deal 11427722065) - primeiro trade
depois da mudanca, com sinal da IA (`[AI] PYTHON | XAUUSD | SELL | SELL=46.27%`).

**Conta em aberto que isto expos (importante):** o risco REAL do lote minimo do XAUUSD **nao**
e 6.00 USD.

```
LOT CAP REAL | XAUUSD | 1R=1138 pts | perda no stop com 0.018 lotes = 20.48 USD > teto 7.00 | lote -> 0.006
EXECUTION WARNING | FORCA LOTE MINIMO | XAUUSD | Lot=0.000 | Min=0.010 | Risco real excede o configurado
[RISK] MIN_LOT_EXCEEDS_RISK_CAP | XAUUSD | lote minimo 0.010 | R=1138 pts | risco 11.38 USD > teto 7.00 USD | liberado (BlockWhenMinLotExceedsRiskCap=false)
[RISK] RISCO REAL DA ORDEM | XAUUSD | MIN_LOT_LIBERADO | lote=0.010 | R=1138 pts | risco=11.38 USD | teto=7.00 USD | 162.5% do teto
```

Com ATR alto o 1R do ouro e 1138 pontos e o lote minimo arrisca **11.38 USD = 162.5% do teto**;
o trade e liberado porque `BlockWhenMinLotExceedsRiskCap=false`. **Pergunta ao dono:** manter
liberado (arrisca 11.38 por trade no ouro) ou ligar o bloqueio e ficar **sem XAUUSD** enquanto
o ATR estiver alto?

**Risco estrutural que se mantem:** as posicoes nao levam stop no broker
(`EXECUTION: SEM STOP NA ENTRADA | risco de referencia=300 pts | alvo=600 pts`). A protecao e
a escada em dinheiro (`[GROWTH] arma 5.00 | garante 0.50 | fecha 5.50`). Sem stop no servidor,
uma desconexao longa nao tem travessao de preco.

**O que o agente tocou neste ciclo:** apenas os 13 `.chr` de `XAI_FROTA13`, o backup
`XAI_FROTA13_bak_1145`, este documento e os scripts em `MQL5\Files\Temp`. Nenhum `.mq5`/`.mqh`
editado, nada recompilado, nenhuma posicao aberta, fechada ou modificada.
---

## 16. `erro_api=4503` nao e preco invalido - e ordem duplicada na janela de recarga

**Sintoma:** `ERRO EXECUCAO | EURUSD | Signal=1 | Result=EXEC_RETRY_FAILED | CAUSA=erro_api=4503`
as 12:43:31.219. A mesma assinatura ja tinha aparecido as 10:27:30 no USDCAD.

**O que o jornal mostra no mesmo segundo:**

```
12:43:31.216  XAUUSD,M5   EXECUTION: SIMULACAO APROVADA | EURUSD | Prob=0.95 | RR=14.29
12:43:31.219  EURUSD,M5   EXECUTION: SIMULACAO APROVADA | EURUSD | Prob=0.95 | RR=14.29
12:43:31.219  EURUSD,M5   [EXECUTION] BUY 0.01 EURUSD @ 1.08824 | FAILED: RETRY_FAILED
12:43:31.579  XAUUSD,M5   [EXECUTION] BUY 0.01 EURUSD @ 1.08824 | Ticket: 11654944130 | Result: SUCCESS
```

**Duas instancias processaram o MESMO simbolo ao mesmo tempo** e mandaram a mesma ordem. Uma ganhou
(ticket 11654944130), a outra foi rejeitada - e o log chamou a isso `ERRO EXECUCAO`. Nao houve preco
errado nem posicao duplicada: a rejeicao foi a protecao a funcionar.

Um segundo depois a mesma disputa aconteceu em GBPUSD e desta vez o perdedor **bloqueou** em vez de
errar:

```
12:43:32.502  EURUSD,M5   [EXECUTION] SELL 0.02 GBPUSD @ 1.30249 | Ticket: 11654944367 | Result: SUCCESS
12:43:32.491  XAUUSD,M5   EXECUTION FAIL | CanTrade=false | symbol=GBPUSD
```

**Causa:** a janela de recarga (12:43:25-12:43:32). As 13 instancias arrancaram quase juntas e o
"dono do pipeline" ainda nao estava exclusivo quando o scanner correu - a **mesma classe de corrida**
do teto de correlacao (seccao 15). A guarda `CanTrade=false` existe, mas chega **depois** do scanner.

**Impacto medido:** 1 ordem rejeitada por recarga, 0 posicoes duplicadas. Custo: ruido no jornal e um
pedido a mais no servidor. Em mercado rapido, duas ordens iguais podem as duas passar - e ai sao duas
posicoes.

**Prova de que nao e o preco:** o preco da ordem que falhou e o da que passou sao **identicos**
(`1.08824`). Se fosse preco invalido, os dois teriam falhado.

**Nao corrigido por mim:** e `.mq5` - area do agente delta, que esta a compilar agora. Fica como
achado para ele: o *claim* do pipeline tem de ser tomado **antes** do scanner, nao na inicializacao.

---

## 17. v1.2.252 (12:43:24) e o USDCNH a entrar

O agente **delta** gravou o `.ex5` as **12:43:24** (1.155.046 bytes, v1.2.252) e a frota recarregou
sozinha: 13/13 `[START] XAU_AI_PRO v1.2.252` entre 12:43:25.450 e 12:43:32.016, e 13/13
`[PERM] ... veredicto=0 | suite=0 | PODE NEGOCIAR`. Zero `MQL_TRADE_ALLOWED=0` nesta recarga
(contraste com 11:30 e 12:35, que tiveram 2 instancias sem permissao por alguns segundos).

**Mudanca visivel no arranque:** `[SYMS] configurados=13 | ativos=13 | fonte=ficheiro:Config\xai_universe.txt`
- antes cada instancia reportava `configurados=1`. O universo passou a vir de ficheiro.

**Prova de que o piso ATR do USDCNH funcionou:** as 17:45:06 do servidor (12:45 local) o EA abriu
**USDCNH sell 0.13 @ 6.65536**, ticket 11654976572 - o primeiro trade neste simbolo depois do veto
`[VALIDATION] BLOCK | VOLATILITY/REGIME | USDCNH | ATR%=0.004` que durou a manha (seccao 9).

**Fechos entre 12:38 e 12:45:** XAUUSD (o da prova 2) fechou em **+5.62 USD** - banca 13264.18 ->
13269.80, exactamente o alvo que o `[GROWTH]` tinha anunciado (`fecha=5.50`, alvo TP 5.62).

**Estado as 12:45:** banca 13269.80 | equity 13273.18 | margem 293.28 | livre 12979.90 | flutuante
+3.38 | **8 posicoes** do EA: USDCHF +3.10, USDCAD +2.87, USDJPY +0.34, USDJPY +0.38, XAUUSD -2.42,
EURUSD -0.02, GBPUSD -0.60, USDCNH -0.27.

**Pernas USD LONGAS abertas: 5** (USDCHF, USDCAD, USDJPY x2, GBPUSD). Com o teto antigo (3) a
GBPUSD teria sido vetada; com 6 passou. O teto novo esta a ser **usado**, nao apenas tolerado.
---

## 18. O teto 6 esta a ser atingido (medido as 12:45-12:46)

A guarda passou a **bloquear** - e a citar o valor novo, o que prova que os 13 `.chr` carregaram:

```
12:45:35.661  AUDUSD,M5  DECISION BLOCKED | CORRELACAO | Symbol=USDSEK / Signal=1 |
                         Reason=CORRELACAO | usd LONGA ja tem 6 posicoes (teto 6)
12:46:23.859  AUDUSD,M5  [SCANNER] BLOCK | AllowTrade | NZDUSD | Signal=-1 |
                         Motivo=CORRELACAO | usd LONGA ja tem 6 posicoes (teto 6)
```

**As 6 pernas USD LONGAS**, contando cada perna do simbolo:

| simbolo | lado | perna USD |
|---|---|---|
| USDCHF | buy | base USD longa |
| USDCAD | buy | base USD longa |
| USDJPY | buy | base USD longa |
| USDJPY | buy | base USD longa |
| GBPUSD | sell | cotada USD longa |
| XAUUSD | sell | cotada USD longa |

`EURUSD buy` (cotada USD curta) e `USDCNH sell` (base USD curta) ficam no outro lado e nao contam.

**Consequencia pratica:** a frota esta **saturada do lado USD longo**. A maioria dos 13 simbolos
abre perna USD (USDxxx = base, xxxUSD = cotada), portanto o EA vai recusar quase todas as entradas
novas naquele lado ate alguma fechar.

**Antes (teto 3):** deixava passar 5 e o 6.o entrava - a guarda era **furada**.
**Agora (teto 6):** bloqueia exactamente em 6 - a guarda **funciona**.

Isto nao e defeito: e o teto a fazer o que foi pedido. Mas muda o comportamento observavel - a
partir de agora a maioria dos `[SCANNER] BLOCK` do dia sera `CORRELACAO`, e nao `NoSignal`.

**Decisao do dono, se quiser mais entradas:** 6 -> 9 subiria o pior caso para ~54 USD (0.41% da
banca), ainda dentro de `MaxTotalRiskPercent=30`. **Nao alterado** - o pedido foi subir de 3, e o
valor autorizado foi aplicado.
