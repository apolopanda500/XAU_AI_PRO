# EQUIPE DE AGENTES — XAU AI PRO

Decisao do dono, 30/11/2026 12:41:

> "temos uma equipe aonde esta trabalhando hoje agora 2 agentes ativos / cmd nao esta
> ativo entao delta e alfa estao autorizados a ocupar todos espacos e trabalhar 100% 10/10"

| agente | estado | pode ocupar todos os espacos |
|---|---|---|
| **ALFA** | ATIVO | sim |
| **DELTA** | ATIVO | sim |
| **CMD** | INATIVO | nao |

Sem particao de espaco reservado. O que **nao** se pode dividir e o recurso unico.

---

## 1. O recurso que nao se divide

Existe **um** terminal, **uma** conta (113568614), **uma** frota (`XAI_FROTA13`, 13 graficos,
13 instancias), **um** `.ex5`, **um** perfil ativo. Dois agentes a mexer nisso ao mesmo tempo
produzem defeitos ja medidos neste projeto:

| defeito | causa | medido |
|---|---|---|
| edicao do `.chr` perdida | MT5 regrava o `.chr` da memoria ao sair do perfil | `MinHealthyAtrPct` voltou a 0.005 |
| reload falhado | um compila o `.ex5` enquanto o outro recarrega | `cannot open file XAU_AI_PRO.ex5`, `failed [556]` |
| guarda furada | 13 instancias avaliam a mesma condicao em paralelo | teto 3 deixou entrar 5 pernas USD |
| bit de negociacao caido | `chart_apply_template` apaga `MQL_TRADE_ALLOWED` | `[PERM] ... veredicto=3` |

Portanto: **terminal, frota, perfil e `.ex5` sao serializados**. Ficheiros de codigo, docs,
analise e diagnostico continuam livres para os dois.

---

## 2. Lock (obrigatorio antes de qualquer operacao de terminal)

Ficheiro vivo: `MQL5\Files\Temp\LOCK_TERMINAL.md`.
Formato: uma linha de cabecalho com dono, escopo e hora-limite, e o registo de quem passou.

**Tomar o lock antes de:**

- `profile_apply` (qualquer perfil);
- editar qualquer `.chr` / `.tpl` / `.set`;
- `chart_add_expert` / `chart_remove_expert` / `chart_apply_template`;
- compilar (`.ex5`) e reanexar EA;
- `tester_run_backtest` / `tester_run_optimization`;
- qualquer ordem de trading (o EA opera sozinho; o agente nao opera).

**Nao precisa de lock:** ler jornal, ler posicoes/conta/historico, ler `.mq5`/`.mqh`, escrever
docs, correr scripts de leitura, analisar.

**Regras do lock:**

1. Se o lock estiver de outro dono e dentro da validade, **esperar** — nao roubar.
2. Validade curta: 15 minutos por omissao. Expirado, o proximo toma e **regista que tomou por
   expiracao**.
3. Libertar sempre no fim, mesmo em falha (`LIBERTADO por <dono> as <hora> <motivo>`).
4. Quem compila avisa no lock **qual** `.ex5` e **qual** versao vai gravar.
5. Uma operacao de cada vez: nao tomar o lock para "a sessao toda".

---

## 3. Particao por natureza do trabalho (nao por espaco)

Sugestao de arrumacao para nao haver dois a escrever no mesmo ficheiro. **Nao e exclusividade
de espaco** — e para evitar colisao de escrita.

| natureza | quem toca primeiro | nota |
|---|---|---|
| `.mq5` / `.mqh` (codigo do EA) | **DELTA** | quem mexe no codigo compila e reanexa |
| `Docs/*.md` (estado, decisoes, indices) | **ALFA** | delta escreve o seu proprio `Docs/DELTA_*.md` |
| `.chr` da frota (inputs por grafico) | quem tiver o lock | ALFA tem historico aqui; avisar |
| jornal, conta, posicoes, historico (leitura) | os dois | leitura nao colide |
| `Files/Temp/*.ps1` | prefixo por agente | `alfa_*.ps1`, `delta_*.ps1` |
| `Files/Backup/*` | subpasta por agente e por hora | nunca escrever por cima do backup do outro |

**Regra dura:** um agente **nao** edita o ficheiro que o outro acabou de alterar sem reler. O
worktree e partilhado; o que esta no disco pode nao ser o que estava ha um minuto.

---

## 4. Estado que os dois tem de conhecer (medido as 12:40)

| item | valor |
|---|---|
| EA | **v1.2.251**, `.ex5` 1.150.018 B, gravado 11:10:44 pelo **DELTA** |
| frota | 13 graficos `XAI_FROTA13`, 13/13 `PODE NEGOCIAR` |
| `MaxCorrelatedTrades` | **6** (era 3, autorizado as 12:33, aplicado pelo ALFA) |
| `MaxDailyLossPercent` / `Usd` | 0.18 / 24.0 |
| `RiskPerTradeUsd` / teto | 6.0 / 7.0 |
| `MinHealthyAtrPct` | 0.005 (0.003 so no `chart10` = USDCNH) |
| `EnableManualExposureGuard` | **false** (autorizado pelo dono) |
| conta | 13 264.18 | equity 13 273.65 | 5 posicoes EA |
| travas conhecidas | nenhuma activa |

Estado detalhado e decisoes: [`ALFA_20261130_ESTADO.md`](./ALFA_20261130_ESTADO.md).

---

## 5. O que continua proibido, com um agente ou com dois

- `chart_apply_template` para mexer em risco — **apaga** o `MQL_TRADE_ALLOWED`.
- Reanexar o EA — **reseta os ~190 inputs** de cada grafico.
- Editar o default em `Core/Config.mqh` a pensar que muda o grafico — o MT5 repoe o valor do
  **grafico**, nao o default.
- Remover guardas de risco, esconder atividade ou falsificar historico — em nenhuma hipotese.
- Operar (abrir/fechar/modificar) sem pedido explicito do dono. O EA opera; o agente observa.

---

## 6. Como se prova que o trabalho foi feito

Nao se reporta "pronto" sem numero. Cada agente fecha o seu ciclo com:

1. **antes / depois** medidos (bytes, contagem, versao, hora);
2. **prova negativa** (o que deveria reprovar e reprovou);
3. **backup** com caminho e tamanho;
4. o que **nao** foi feito e por que;
5. o que exige decisao do dono, escrito como pergunta.
