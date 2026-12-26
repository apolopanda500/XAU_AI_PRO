// XAU_AI_PRO v1.2.19
#ifndef OPERATORBRIEF_MQH
#define OPERATORBRIEF_MQH

#include "../Core/Config.mqh"
#include "../Core/TradePipeline.mqh"
#include "../AI/AIConnector.mqh"
#include "../Core/TradeGate.mqh"
#include "../Core/StalenessGuard.mqh"

//==================================================
// RESUMO PARA O OPERADOR (29/10/2026)
//==================================================
// PEDIDO DO DONO: "quero entender o que o EA esta fazendo".
//
// O journal do EA provava tudo o que ele decidia, mas espalhado em dezenas de
// linhas tecnicas por minuto. Aqui a informacao e CONDENSADA em duas partes:
//
//   1) uma linha de estado: quem manda no pipeline, quantas posicoes sao do
//      EA e quantas sao manuais, quanto o dia ja rendeu (FECHADO, a mesma
//      medida que a meta usa) contra a meta efetiva, o flutuante da conta e
//      se a IA esta respondendo;
//   2) uma linha por posicao do EA: em que degrau da escada em dinheiro ela
//      esta e quanto vale o alvo em USD.
//
// Este modulo NAO decide nada, NAO envia ordem e NAO modifica SL/TP. Ele so
// le estado. Se a leitura falhar, o resumo sai incompleto e nada mais muda.

// Distancia em dinheiro entre dois precos para o volume informado.
// Mesma matematica de MoneyToPriceDistance (Management/MoneyLadder.mqh), mas
// usada aqui apenas para EXPLICAR o alvo, nunca para decidir.
double BriefUsdBetween(string symbol, double volume, double from, double to)
{
   if(symbol == "" || volume <= 0.0)
      return 0.0;

   double tickValue = SymbolInfoDouble(symbol, SYMBOL_TRADE_TICK_VALUE_PROFIT);

   if(tickValue <= 0.0)
      tickValue = SymbolInfoDouble(symbol, SYMBOL_TRADE_TICK_VALUE);

   double tickSize = SymbolInfoDouble(symbol, SYMBOL_TRADE_TICK_SIZE);

   if(tickSize <= 0.0)
      tickSize = SymbolInfoDouble(symbol, SYMBOL_POINT);

   if(tickValue <= 0.0 || tickSize <= 0.0)
      return 0.0;

   double ticks = MathAbs(to - from) / tickSize;

   return ticks * tickValue * volume;
}

// Meta do dia em dinheiro: UMA unica fonte de verdade, a mesma que o
// ExecutionEngine (freio de entradas) e o PositionManager (trava das posicoes)
// consomem. Duplicar a conta aqui faria o resumo mentir sobre a meta.
double OperatorBriefDailyTarget()
{
   return DailyTargetEffectiveUsd();
}

//------------------------------------------------------------------
// ACERTIVIDADE DOS TRADES FECHADOS DO EA (DECISAO DO DONO 23/11)
// Conta apenas DEAL_ENTRY_OUT com o MagicNumber do EA. Lucro > 0 e'
// acerto; lucro <= 0 e' erro. Nao decide nada: so' le o historico e
// imprime no [RESUMO] para a meta de >90% ser MEDIDA, nao prometida.
//------------------------------------------------------------------
//------------------------------------------------------------------
// MAGIC DO FECHO HERDADO DA ENTRADA (AGENTE DELTA 25/11/2026)
// MEDIDO: nesta conta (XMGlobal-MT5 17) o deal de FECHO chega com
// DEAL_MAGIC=0. Dos 6 fechos com o magic do EA nos ultimos 180 dias,
// so o USDSGD (deal 103833466) trazia 2026001; os 5 fechos ETHUSD
// (103817180, 103817754, 103817755, 103817756, 103824013) ficavam fora
// e o [RESUMO] lia "acerto=0.0% (0W/1L)" com 1 fecho em vez de 6. O
// magic do fecho passa a vir do deal de ENTRADA da MESMA posicao
// (DEAL_POSITION_ID) quando o proprio fecho nao o traz - o mesmo
// fallback que o TradeLogger ja usa (P1.45/P1.52).
// Nao decide nada e nao toca em risco: e leitura de historico.
//------------------------------------------------------------------
long OperatorBriefDealMagic(ulong dealTicket)
{
   long magic = (long)HistoryDealGetInteger(dealTicket, DEAL_MAGIC);
   if(magic != 0)
      return magic;

   ulong posId = (ulong)HistoryDealGetInteger(dealTicket, DEAL_POSITION_ID);
   if(posId == 0)
      return 0;

   int total = HistoryDealsTotal();

   for(int i = 0; i < total; i++)
   {
      ulong other = HistoryDealGetTicket(i);
      if(other == 0)
         continue;
      if((ulong)HistoryDealGetInteger(other, DEAL_POSITION_ID) != posId)
         continue;
      if((int)HistoryDealGetInteger(other, DEAL_ENTRY) != DEAL_ENTRY_IN)
         continue;

      long entryMagic = (long)HistoryDealGetInteger(other, DEAL_MAGIC);
      if(entryMagic != 0)
         return entryMagic;
   }

   return 0;
}

bool OperatorBriefDealIsOut(ulong dealTicket)
{
   int entry = (int)HistoryDealGetInteger(dealTicket, DEAL_ENTRY);
   return (entry == DEAL_ENTRY_OUT || entry == DEAL_ENTRY_OUT_BY);
}

void OperatorBriefWinRate(int &wins, int &losses, double &pct)
{
   wins = 0;
   losses = 0;
   pct = 0.0;

   if(!HistorySelect(0, TimeCurrent()))
      return;

   int total = HistoryDealsTotal();

   for(int i = 0; i < total; i++)
   {
      ulong ticket = HistoryDealGetTicket(i);
      if(ticket == 0)
         continue;
      if(OperatorBriefDealMagic(ticket) != (long)MagicNumber)
         continue;
      if(OperatorBriefDealIsOut(ticket) == false)
         continue;
      // Exclui depósito/saque/crédito/bônus (nao tem simbolo operavel).
      string sym = HistoryDealGetString(ticket, DEAL_SYMBOL);
      if(sym == "")
         continue;

      double profit = HistoryDealGetDouble(ticket, DEAL_PROFIT)
                    + HistoryDealGetDouble(ticket, DEAL_SWAP)
                    + HistoryDealGetDouble(ticket, DEAL_COMMISSION);
      if(profit > 0.0)
         wins++;
      else
         losses++;
   }

   int fechados = wins + losses;
   if(fechados > 0)
      pct = (double)wins / (double)fechados * 100.0;
}

//------------------------------------------------------------------
// ENTRADAS DE HOJE MEDIDAS NA CONTA (nao por instancia)
//
// MEDIDO em 10/12/2026: o [RESUMO] publicava "entradas_hoje(conta)=N" com
// o contador TradesToday da PROPRIA instancia (XAU_AI_PRO.mq5, incrementado
// em DEAL_ENTRY_IN e restaurado do ficheiro de sessao). Duas instancias da
// MESMA conta publicaram valores diferentes no mesmo minuto:
//   21:52:47 ETHUSD -> entradas_hoje(conta)=1
//   21:57:46 BTCUSD -> entradas_hoje(conta)=0
// O rotulo dizia "conta" e o numero era da instancia: uma frase que se
// contradiz com a instancia ao lado.
//
// Aqui a contagem passa a ser MEDIDA no historico da conta: todos os deals
// DEAL_ENTRY_IN com simbolo operavel desde o inicio do dia do SERVIDOR
// (mesma fronteira de LucroRealizadoHojeUSD, Core/Config.mqh), sem filtro
// de magic - logo inclui as entradas do EA e as manuais, que e o que
// "entradas_hoje(conta)" promete. Devolve -1 quando o historico nao pode
// ser lido, para o chamador dizer que nao mediu em vez de inventar 0.
//
// Nao decide nada: e leitura de historico e texto de journal.
//------------------------------------------------------------------
int OperatorBriefEntriesToday()
{
   MqlDateTime dt;
   TimeToStruct(TimeCurrent(), dt);
   dt.hour = 0;
   dt.min  = 0;
   dt.sec  = 0;
   datetime inicio = StructToTime(dt);

   if(!HistorySelect(inicio, TimeCurrent() + 60))
      return -1;

   int total    = HistoryDealsTotal();
   int entradas = 0;

   for(int i = 0; i < total; i++)
   {
      ulong ticket = HistoryDealGetTicket(i);

      if(ticket == 0)
         continue;

      if((int)HistoryDealGetInteger(ticket, DEAL_ENTRY) != DEAL_ENTRY_IN)
         continue;

      // Deposito/saque/credito nao tem simbolo operavel: nao e entrada.
      if(HistoryDealGetString(ticket, DEAL_SYMBOL) == "")
         continue;

      entradas++;
   }

   return entradas;
}

//--------------------------------------------------

void OperatorBriefTick(int tradesToday)
{
   if(!EnableOperatorBrief || OperatorBriefSeconds <= 0)
      return;

   static datetime lastBrief = 0;

   // P1.3731 (v1.2.265+): mesma causa medida no [RESUMO] e no system_status.
   // O intervalo era medido em TimeCurrent(), que congela em 23:59:59 com o
   // mercado fechado: depois de um resumo sair faltando 3 s para a meia-noite
   // do servidor, a diferenca ficava presa em 3 s e o [RESUMO] (com a coluna
   // master=SIM) parava ate ao reinicio. O relogio do throttle passa a ser
   // TimeLocal(). So decide QUANDO a linha sai: nao muda nenhum numero,
   // nenhuma contagem, nenhuma regra de entrada, risco, lote, alvo ou stop.
   datetime agoraLocal = TimeLocal();

   // O primeiro resumo sai assim que o EA inicia; depois, respeita o intervalo.
   if(lastBrief != 0 && (agoraLocal - lastBrief) < (datetime)OperatorBriefSeconds)
      return;

   lastBrief = agoraLocal;

   //---------------- CONTAGEM DE POSICOES ----------------
   int    eaPositions     = 0;
   int    manualPositions = 0;
   // v1.2.320 build 11/12/2026 - P1.3815: "manual" contava posicoes de OUTRA
   // instancia do proprio EA. MEDIDO em 11/12/2026 05:31:06: o [RESUMO] do
   // ETHUSD publicou "posicoes: 0 EA + 2 manual" quando a conta tinha UMA
   // manual (ETHUSD 0.02, reason=Client) e UMA do outro EA (BTCUSD 0.01,
   // magic 2026003). O contador somava em "manual" tudo o que nao tinha o
   // magic DESTA instancia. Passa a haver tres baldes: EA (magic desta
   // instancia), manual (magic 0) e outro EA (magic de outra instancia).
   int    otherEaPositions = 0;
   double eaFloating      = 0.0;

   for(int i = PositionsTotal() - 1; i >= 0; i--)
   {
      ulong ticket = PositionGetTicket(i);

      if(ticket == 0)
         continue;

      if(!PositionSelectByTicket(ticket))
         continue;

      if(PositionGetInteger(POSITION_MAGIC) == MagicNumber)
      {
         eaPositions++;

         eaFloating += PositionGetDouble(POSITION_PROFIT) + PositionGetDouble(POSITION_SWAP);
      }
      else
         {
            // magic 0 = aberta por mao (reason=Client). Magic diferente e de
            // OUTRA instancia do EA, nao e manual: chamar-lhe manual afirmava
            // uma origem que o terminal desmente no campo reason.
            long otherMagic = (long)PositionGetInteger(POSITION_MAGIC);

            if(otherMagic == 0)
               manualPositions++;
            else
               otherEaPositions++;
         }
   }

   //---------------- LINHA 1: ESTADO ----------------
   double meta      = OperatorBriefDailyTarget();
   double realizado = LucroRealizadoHojeUSD();      // FECHADO do EA (a meta usa este numero)
   double flutuante = AccountInfoDouble(ACCOUNT_PROFIT);
   double pctMeta   = (meta > 0.0) ? (realizado / meta * 100.0) : 0.0;

   // P1.3591 (v1.2.194) - MEDIDO: a primeira linha do [RESUMO] dizia
   //   dia fechado: -61.80 de 40.00 USD (-154%)
   // e o numero 40.00 lia-se como limite de PERDA, contradizendo o limite
   // efetivo do dia (MIN(MaxDailyLossUsd, saldo*MaxDailyLossPercent/100)).
   // Nao ha contradicao: 40.00 e' a META diaria (DailyTargetEffectiveUsd,
   // limitada por DailyProfitTargetMaxUsd=40.0) e o -154% e' a distancia a
   // essa meta, nao a violacao de um limite. Nenhum numero muda e nenhuma
   // regra de risco e' tocada: o rotulo passa a dizer de que numero fala.
   // v1.2.286 (09/12/2026) - P1.3779: O REALIZADO E DO MAGIC, A META E DA CONTA.
   // LucroRealizadoHojeUSD() filtra DEAL_MAGIC; DailyTargetEffectiveUsd() le o
   // saldo da CONTA. Sem dizer o escopo, dois graficos com magics diferentes
   // publicam "dia fechado" diferente no mesmo minuto (medido 08/12 23:30:
   // +0.52 no ETHUSD/SOLUSD magic 2026001 e +0.00 no BTCUSD magic 2026003) e
   // parece que um deles mente. O rotulo passa a nomear os dois escopos.
   string diaTxt = StringFormat("%+.2f de %.2f USD (%.0f%% da meta da conta) [magic %I64d]",
                                realizado, meta, pctMeta, (long)MagicNumber);

   // v1.2.239 (24/11/2026) - P1.3670: IMPRIMIR O RESUMO NAO ELEGE DONO.
   // MEDIDO em 24/11/2026 23:12:24: dois graficos publicaram master=SIM no
   // MESMO segundo (BTCUSD 23:12:24.302 e Nvidia 23:12:24.837). Esta linha
   // chamava PipelineIsMaster(), que ESCREVE as GlobalVariables do bastao e
   // renova o batimento - ou seja, imprimir o [RESUMO] tambem elegia dono.
   // O [RESUMO] e LEITURA: passa a ler o dono publicado e nao toca no bastao.
   ulong donoPipeline = PipelineMasterChart();
   // v1.2.286 (09/12/2026) - P1.3779: "master=SIM (guarda OFF)" lia-se como
   // "esta instancia foi eleita dona" quando nao ha eleicao nenhuma. Com
   // EnablePipelineMasterGuard=false, PipelineIsMaster() (Core/TradePipeline.mqh)
   // devolve TRUE a todas as instancias: todas correm o pipeline e todas gerem
   // as posicoes do magic. MEDIDO 08/12/2026 23:20-23:35: os tres graficos
   // (BTCUSD, ETHUSD, SOLUSD) imprimiam "master=SIM (guarda OFF)" no mesmo
   // minuto, cada um a declarar-se dono do pipeline. Com o guarda desligado o
   // rotulo passa a dizer que nao ha dono eleito.
   string master = (!EnablePipelineMasterGuard)
                   ? "N/A (guarda OFF: nenhuma eleicao)"
                   : ((donoPipeline == (ulong)ChartID()) ? "SIM" : "STANDBY");

   // P1.102: AI_Symbol/AI_Signal sao um slot unico e o pipeline do master
   // percorre 11 simbolos por volta; o [RESUMO] mostrava o estado do ULTIMO
   // visitado, nao do par dono do grafico. MEDIDO a 21:27:55: XAUUSD SELL
   // 76.80% escrito e, 5 s depois, "IA=UNAVAILABLE 0.0%" no resumo.
   string aiSignal="";
   double aiConf=0.0;
   datetime aiWhen=0;
   string ai;

   if(AIStateForSymbol(_Symbol, aiSignal, aiConf, aiWhen))
   {
      ai = aiSignal + " " + DoubleToString(aiConf, 1) + "%";

      // v1.2.167 (P1.131): a idade tem de ser medida com o MESMO relogio que a
      // gravou. AIConnector grava g_aiStateWhen com AIClockRelogio (TimeLocal em
      // producao); comparar aqui com TimeCurrent, que e tempo do servidor e fica
      // parado com o broker em baixo, dava idade errada por +/- 18000 s.
      if(aiWhen > 0 && AIClockRelogio() >= aiWhen)
         ai += " (ha " + IntegerToString((int)(AIClockRelogio() - aiWhen)) + "s)";

      // v1.2.336 (13/12/2026) P1.3853: a idade acima passou a ser a do DADO
      // (mtime do ficheiro local, quando o JSON nao traz timestamp proprio).
      // Quando passa do limite, a linha diz isso em vez de deixar o operador
      // ler um estado velho como fresco: MEDIDO 13/12/2026 19:12 no BTCUSD,
      // o dado era de 15:51 e o [RESUMO] publicava "(ha 18s)" a cada ciclo.
      if(MaxPredictionAgeSec > 0 && (long)(AIClockRelogio() - aiWhen) > (long)MaxPredictionAgeSec)
         ai += " CONGELADO (limite " + IntegerToString(MaxPredictionAgeSec) + "s)";

      // v1.2.355 (25/12/2026) - R24: O [RESUMO] PUBLICA COMO OPINIAO UMA IA
      // QUE O MOTOR JA RECUSA.
      // MEDIDO em 25/12/2026 no journal da conta 1302510369: as 12:29:20 o
      // motor imprimiu "[AI] MODELO DE CLASSE RECUSADO | ETHUSD | ai=1 |
      // score=42.10 | classe=MULTI_CRYPTO | motivo=modelo do ativo reprovado |
      // decisao=SEM SINAL" (R20/v1.2.351) e, apesar disso, o [RESUMO] das
      // 12:32:55 publicou "IA(ETHUSD)=BUY 40.1% (ha 94s)"; o das 12:31:42
      // publicou "IA(BTCUSD)=BUY 39.5%" e o das 12:33:50 "IA(GOLD)=BUY 37.8%".
      // O operador le um lado e uma confianca da IA para os TRES simbolos e o
      // EA nao vai usar nenhum deles: com BlockClassModelAI=true aquele score
      // nao tem mandato. E a mesma classe de defeito do R21 (o checklist dizia
      // 17/17 a um EA bloqueado), agora no resumo em vez do checklist.
      // DIRECAO: SO ACRESCENTA observabilidade a uma linha de texto - nenhum
      // limite, lote, alvo, SL/TP, piso da IA, EdgeGate, regra de entrada ou
      // de saida foi tocado, e o motor continua a recusar exactamente o mesmo.
      // AI_Symbol==_Symbol evita carimbar o resumo com a classe de OUTRO
      // simbolo: AI_ModelClass e um slot unico preenchido no ultimo parse.
      if(BlockClassModelAI && AI_ModelClass != "" && AI_Symbol == _Symbol)
         ai += " SEM MANDATO: modelo por classe (" + AI_ModelClass + ") recusado";
   }
   else if(AI_Signal != "")
      ai = AI_Signal + " " + DoubleToString(AI_Confidence, 1) + "%"
           + (AI_Symbol != "" ? " (ultimo " + AI_Symbol + ")" : "");
   else
      ai = "SEM PRECO";

   // v1.2.358 (25/12/2026) - R29: O [RESUMO] PUBLICAVA UMA IA PARA UM SIMBOLO
   // QUE NAO PODE EXECUTAR NESTA INSTANCIA.
   // MEDIDO em 25/12/2026 no journal da conta 1302510369, grafico GOLD, entre
   // as 17:05:21 e as 18:05:51: a cada 30 s o [RESUMO] publicava
   // "master=SIM | ... | IA(GOLD)=BUY 37.8% (ha 0s)" ao lado das duas recusas
   // da MESMA instancia - "[ALLOWLIST] simbolo_do_grafico=GOLD |
   // pode_executar=NAO | lista_em_vigor=BTCUSD,ETHUSD" e "[TRADE BLOCK]
   // COTACAO VELHA (timer) | GOLD | idade=97552s | limite=900s", mais
   // "[SESSION] RECUSA SEM MANDATO | simbolo=GOLD |
   // motivo=SymbolAllowedToTrade=false". O operador le um lado e uma
   // confianca da IA para um simbolo fora da allowlist E com o preco parado
   // ha 27 horas: nenhum dos dois factos aparece na linha que ele le.
   // E a mesma classe do R24 (o resumo a publicar como opiniao o que o motor
   // nao vai usar), agora nos outros dois motivos de recusa.
   // DIRECAO: SO ACRESCENTA observabilidade - nenhum limite, lote, alvo,
   // SL/TP, piso da IA, MTF, EdgeGate, allowlist, guarda de cotacao velha,
   // regra de entrada ou de saida foi tocado, e o EA continua a recusar
   // exactamente o mesmo.
   if(!SymbolAllowedToTrade(_Symbol))
      ai += " SEM MANDATO: fora da allowlist (pode_executar=NAO)";

   if(CStalenessGuard::CotacaoVelha(_Symbol))
     {
      int idadeBrief = CStalenessGuard::IdadeSegundos(_Symbol);
      string idadeTxt = (idadeBrief < 0) ? "sem leitura de tick" : (IntegerToString(idadeBrief) + "s");

      ai += " SEM MANDATO: cotacao velha (" + idadeTxt + " > " +
            IntegerToString(CStalenessGuard::Limite()) + "s)";
     }

   string ladder = "OFF";

   if(EnableMoneyLadder)
      ladder = "ON" +
               (GrowthStopGoverned() && !GrowthProtectStopEnabled()
                ? " | banca " + GrowthTierName(GrowthTier()) + " = CRESCIMENTO: sem stop a subir" +
                  (GrowthLockProfitActive()
                   ? " ate " + DoubleToString(GrowthLockProfitTriggerUsd, 2) + " USD"
                   : " (protecao so acima de " + DoubleToString(GrowthStopMinBancaUsd, 0) + " USD)")
                : (GrowthStopGoverned()
                   ? " | banca " + GrowthTierName(GrowthTier()) + " = arma " + DoubleToString(GrowthTierArmUsd(), 2) + " / garante " + DoubleToString(GrowthTierLockUsd(), 2) + " USD ACIMA da entrada"
                   : "")) +
               (GrowthLockProfitActive()
                ? " | trava: arma em " + DoubleToString(GrowthLockProfitTriggerUsd, 2) +
                  " (garante " + DoubleToString(GrowthLockProfitGuaranteeUsd, 2) +
                  "), alvo sobe para " + DoubleToString(GrowthLockProfitExtendUsd, 2) + " USD"
                : "") +
               // v1.2.289 (09/12/2026) - P1.3783: os inputs Ladder* so
               // governam quando GrowthStopGoverned() e FALSO. Com a banca a
               // governar, publica-los ao lado dos degraus que mandam lia-se
               // como se ainda mandassem (foi o que produziu o "TRAVADO: 0.10
               // garantidos" do P1.3779), e era esse bloco que empurrava a linha
               // do SOLUSD para o corte silencioso dos 511 caracteres. Passam a
               // sair apenas quando sao eles que decidem.
               (!GrowthStopGoverned()
                ? " | inputs: arma " + DoubleToString(LadderArmUsd, 2) +
                  " / trava " + DoubleToString(LadderLockUsd, 2) +
                  " em " + DoubleToString(LadderLockTriggerUsd, 2) +
                  " / piso " + DoubleToString(LadderTpUsd, 2) + " USD" +
                  " (fecho = MAX(piso, TP))"
                : "");

   int wrWins=0, wrLosses=0;
   double wrPct=0.0;
   OperatorBriefWinRate(wrWins, wrLosses, wrPct);
   // 25/11/2026 (agente delta) - os dois numeros da mesma linha mediam janelas
   // diferentes e por isso se contradiziam: trades= conta o DIA, acerto= conta
   // TODO o historico do magic. O rotulo passa a dizer de que janela fala.
   // v1.2.284 (08/12/2026) - P1.3771: com ZERO fechados a linha imprimia
   // "acerto=0.0% (0W/0L hist)", que AFIRMA um resultado medido onde nao ha
   // amostra nenhuma. MEDIDO 08/12/2026 22:18 no BTCUSD:
   //   "[RESUMO] ... | trades=3 | acerto=0.0% (0W/0L hist)"
   // 0W/0L e zero fechados: 0.0% nao tem denominador e o operador le
   // "0% de acerto" quando a verdade e "ainda nao fechou nada neste simbolo".
   // Sem fechados o texto passa a dizer que nao ha amostra.
   string acerto=(wrWins+wrLosses>0)
                 ? StringFormat("%.1f%% (%dW/%dL hist)", wrPct, wrWins, wrLosses)
                 : "sem fechados (0W/0L hist)";

   // Entradas do dia medidas na CONTA (todas as instancias e as manuais).
   // Se o historico nao puder ser lido, o campo diz que nao mediu e mostra
   // ao lado o contador da instancia, para nunca se ler um 0 inventado.
   int entradasConta = OperatorBriefEntriesToday();

   string entradasTxt = (entradasConta >= 0)
                        ? IntegerToString(entradasConta)
                        : "n/d (historico indisponivel; instancia=" + IntegerToString(tradesToday) + ")";

   PrintFormat(
      // v1.2.289 (09/12/2026) - P1.3783: "trades=%d" nao dizia o que mede.
      // MEDIDO em 09/12/2026 08:22:37: o BTCUSD (magic 2026003) publicou
      // "trades=5" ao lado de "acerto=sem fechados (0W/0L hist)" - cinco
      // "trades" com ZERO fechados. TradesToday (XAU_AI_PRO.mq5) e
      // incrementado em DEAL_ENTRY_IN, isto e conta ENTRADAS, e vive no
      // ficheiro de estado de sessao, que e por CONTA e por DIA - nao e por
      // magic e nao e um numero de operacoes fechadas. O rotulo passa a
      // dizer as duas coisas: entradas e conta.
      // P1.3804 (v1.2.311): "dia fechado: +0.00 ..." lia-se como o dia da CONTA.
      // O numero e de LucroRealizadoHojeUSD(), que filtra DEAL_MAGIC, e a meta e da
      // conta. MEDIDO 09/12/2026 22:28:52: "dia fechado: +0.00 de 113.70 USD (0% da
      // meta da conta)" ao lado de "entradas_hoje(conta)=5", 40 min depois de o dono
      // fechar 5 posicoes manuais com -1770,83 USD. O zero era do EA, nao do dia.
      // O rotulo passa a nomear o dono do numero.
      "[RESUMO] master=%s | posicoes: %d EA (%+.2f USD) + %d manual + %d outro EA | dia fechado do EA: %s | flutuante conta: %+.2f | entradas_hoje(conta)=%s | acerto=%s | IA(" + _Symbol + ")=%s | escada=%s",
      master,
      eaPositions,
      eaFloating,
      manualPositions,
      otherEaPositions,
      diaTxt,
      flutuante,
      entradasTxt,
      acerto,
      ai,
      ladder
   );

   //---------------- LINHA 2+: UMA POR POSICAO DO EA ----------------
   for(int i = PositionsTotal() - 1; i >= 0; i--)
   {
      ulong ticket = PositionGetTicket(i);

      if(ticket == 0)
         continue;

      if(!PositionSelectByTicket(ticket))
         continue;

      if(PositionGetInteger(POSITION_MAGIC) != MagicNumber)
         continue;

      string symbol = PositionGetString(POSITION_SYMBOL);
      long   type   = PositionGetInteger(POSITION_TYPE);

      double openPrice = PositionGetDouble(POSITION_PRICE_OPEN);
      double volume    = PositionGetDouble(POSITION_VOLUME);
      double sl        = PositionGetDouble(POSITION_SL);
      double tp        = PositionGetDouble(POSITION_TP);
      double floating  = PositionGetDouble(POSITION_PROFIT) + PositionGetDouble(POSITION_SWAP);

      // Em que degrau da escada esta esta posicao AGORA.
      //
      // P1.3589 (v1.2.210) - MEDIDO em 12/11/2026 16:36 na posicao que o
      // proprio forward 4 abriu:
      //   [RESUMO] #11377642274 AUDUSD SELL 0.13 | flutuante +1.30 USD |
      //            SEM STOP: arma em 5.00 USD | stop=0.68523 | alvo=162.24 USD
      // A posicao TINHA stop loss a 480 pts (0.68523, impresso na MESMA linha)
      // e o rotulo "SEM STOP" era o nome do PRIMEIRO DEGRAU da escada de
      // dinheiro, nao a ausencia de stop. Numa linha que o operador le como
      // retrato da posicao, isso e uma frase que se contradiz a si mesma - e
      // sugeria um risco que nao existe. O degrau passa a dizer o que e.
      // Nao decide nada e nao toca em stop, alvo, lote, spread, preco nem em
      // qualquer regra de entrada ou de saida: muda texto de journal.
      // v1.2.285 (09/12/2026) - P1.3776: "escada OFF (break-even em R)" COM O
      // BREAK-EVEN DESLIGADO. MEDIDO em 08/12/2026 nos graficos vivos: o BTCUSD
      // e o ETHUSD estao anexados com EnableMoneyLadder=false E
      // EnableBreakEven=false, e o journal publicava
      //   "[RESUMO] #2009411899 ETHUSD SELL 0.18 | ... | escada OFF
      //    (break-even em R) | stop=sem stop | alvo=10.81 USD (TP)"
      // O parentetico prometia uma gestao que nao existe: com a escada OFF e o
      // break-even OFF nada sobe o stop - fica so o SL/TP da ordem (aqui nem SL
      // havia) e o vigia sem stop. O texto passa a dizer o que esta ligado.
      // So texto de journal: nao toca em stop, alvo, lote nem regra de saida.
      string step = EnableBreakEven
                    ? "escada OFF | break-even em R ACTIVO (sobe o stop)"
                    : "escada OFF e break-even OFF | nenhum stop sobe (so SL/TP da ordem)";

      if(EnableMoneyLadder)
      {
         // v1.2.286 (09/12/2026) - P1.3779: O RETRATO DA ESCADA PASSA A USAR OS
         // DEGRAUS EFECTIVOS E A OLHAR PARA O STOP QUE EXISTE.
         // MEDIDO 08/12/2026 23:30 no grafico SOLUSD (magic 2026001, que gere
         // TODAS as posicoes desse magic, nao so as do seu simbolo):
         //   "[RESUMO] #2009411899 ETHUSD SELL 0.18 | flutuante +0.30 USD |
         //    TRAVADO: 0.10 USD garantidos | stop=sem stop | alvo=10.81 USD"
         // Tres afirmacoes falsas na MESMA linha: (1) "TRAVADO" com
         // "stop=sem stop" impresso ao lado, isto e uma garantia que nao existe
         // no servidor; (2) "0.10 USD" eram os inputs LadderLockUsd e
         // LadderLockTriggerUsd, mas com banca GRANDE os degraus que
         // CheckMoneyLadder (Management/MoneyLadder.mqh) usa sao
         // GrowthTierArmUsd()=5.00 e GrowthTierLockUsd()=0.50; (3) o gatilho
         // aplicado (0.20) nao era o da escada. Com a trava de lucro activa o
         // PRIMEIRO gatilho e GrowthLockProfitTriggerUsd (2.00), nao o degrau.
         // Passa a usar os MESMOS degraus de CheckMoneyLadder e a distinguir
         // "trava pedida" de "stop na posicao". So texto de journal: nao toca
         // em stop, alvo, lote, spread nem em qualquer regra de saida.
         double trigEfetivo = GrowthStopGoverned() ? GrowthTierArmUsd()  : LadderLockTriggerUsd;
         double lockEfetivo = GrowthStopGoverned() ? GrowthTierLockUsd() : LadderLockUsd;
         bool   protege     = GrowthProtectStopEnabled();

         if(GrowthLockProfitActive() && GrowthLockProfitTriggerUsd > 0.0)
         {
            if(GrowthLockProfitTriggerUsd > 0.0 &&
               (trigEfetivo <= 0.0 || GrowthLockProfitTriggerUsd < trigEfetivo))
               trigEfetivo = GrowthLockProfitTriggerUsd;

            if(GrowthLockProfitGuaranteeUsd > 0.0)
               lockEfetivo = GrowthLockProfitGuaranteeUsd;

            protege = (protege || floating >= GrowthLockProfitTriggerUsd);
         }

         if(!protege)
            step = "banca " + GrowthTierName(GrowthTier()) + ": nenhum stop sobe (abaixo de " +
                   DoubleToString(GrowthStopMinBancaUsd, 0) + " USD)";
         else if(floating >= trigEfetivo)
            step = (sl > 0.0)
                   ? "stop garantido: " + DoubleToString(lockEfetivo, 2) + " USD acima da entrada"
                   : "trava pedida aos " + DoubleToString(trigEfetivo, 2) + " USD mas o stop NAO esta na posicao";
         else
            step = "escada por armar: aguarda " + DoubleToString(trigEfetivo, 2) +
                   " USD (garante " + DoubleToString(lockEfetivo, 2) + " USD)";
      }

      // v1.2.286 (09/12/2026) - P1.3779: o magic e gerido por TODAS as
      // instancias que o usam, e esta linha e o retrato da config DESTA
      // instancia. Sem o nome do grafico, duas instancias publicam retratos
      // diferentes da MESMA posicao no mesmo minuto (medido 08/12 23:30:
      // SOLUSD com escada ON e ETHUSD com escada OFF no #2009411899).
      if(symbol != _Symbol)
         step = step + " | config desta instancia=" + _Symbol;

      // P1.3806 (11/12/2026): UMA POSICAO SEM STOP PASSA A PUBLICAR O LIMITE
      // QUE O VIGIA VAI APLICAR. MEDIDO em 11/12/2026 05:30 no #2012836826
      // (BTCUSD SELL 0.01, MagicNumber=2026003): esta linha dizia
      // "stop=sem stop" e mais nada, e o journal nao tinha UMA unica linha
      // "[SEM STOP] VIGIA ESCOPO" depois da recarga das 05:37. Com
      // EnableStoplessEntry=true, MoneyLadder=false e BreakEven=false nada
      // sobe o SL, logo o corte do vigia e a UNICA proteccao daquela
      // posicao -- e era o unico numero que a linha nao publicava. "sem stop"
      // e verdade incompleta quando existe corte automatico com valor
      // declarado, e omite o risco que o dono precisa de ler.
      //
      // Leitura pura: StoplessGuardLimitForTicket() nao congela nada nem
      // escreve no journal; o limite congelado continua a ser fixado pela
      // primeira observacao do vigia, como antes.
      string stopText = "";

      if(sl > 0.0)
         stopText = DoubleToString(sl, (int)SymbolInfoInteger(symbol, SYMBOL_DIGITS));
      else
        {
         double pontoVigia = SymbolInfoDouble(symbol, SYMBOL_POINT);
         double limitePts  = 0.0;
         double limiteUsd  = 0.0;
         int    vigiaEstado = StoplessGuardLimitForTicket(ticket, symbol, pontoVigia,
                                                          volume, limitePts, limiteUsd);

         if(StoplessGuardOwnSymbolOnly && symbol != _Symbol)
            stopText = "sem stop | vigia desta instancia nao olha " + symbol +
                       " (so o simbolo do grafico)";
         else if(vigiaEstado == -1)
            stopText = "sem stop | vigia DESLIGADO pelo dono (StoplessEmergencyPoints=-1)";
         else if(vigiaEstado == 1)
            stopText = "sem stop | corte do vigia a " + DoubleToString(limitePts, 0) +
                       " pts de perda" +
                       ((limiteUsd > 0.0)
                        ? (" (" + DoubleToString(limiteUsd, 2) + " USD ao lote " +
                           DoubleToString(volume, 2) + ")")
                        : "");
         else
            stopText = "sem stop | vigia SEM limite calculavel (ficha do simbolo incompleta)";
        }

      // P1.3806: HONESTIDADE MEDIDA, nao suposta. O vigia so corre quando
      // ManagePositions() e chamado (XAU_AI_PRO.mq5), e essa chamada exige
      // CTradeGate::Evaluate() == TG_OK. MEDIDO em 11/12/2026 05:30 e 05:50
      // nas DUAS instancias: [PERM] MQL_TRADE_ALLOWED=0, [DIAGSCAN] portao do
      // grafico=FECHADO codigo=3 e [STATUS] veredicto=BLOQUEADO, com ZERO
      // linhas "[SEM STOP] VIGIA" no journal enquanto a posicao #2012836826
      // (BTCUSD SELL 0.01, sem SL) esteve aberta. Publicar um limite sem
      // dizer que a gestao esta parada seria trocar uma omissao por outra: o
      // numero passaria a prometer um corte que NAO acontece.
      if(sl <= 0.0 && CTradeGate::Evaluate() != TG_OK)
         stopText += " | ATENCAO: gestao de posicoes PARADA (portao do grafico fechado): este corte NAO corre agora";

      // P1.3591 (v1.2.210) - MEDIDO em 12/11/2026 16:36: a linha por posicao
      // imprimia "alvo=162.24 USD" (o valor em DINHEIRO do TP de 1248 pts a
      // 0.13 lote) enquanto a linha master imprimia "alvo 10.00 USD" (o INPUT
      // LadderTpUsd). Com o PISO do P1.3570 o fecho em dinheiro usa
      // alvoUsd = MAX(LadderTpUsd, valor do TP), ou seja dispara aos 162.24 e
      // nao aos 10.00. Eram dois numeros com o nome "alvo" e so um decide a
      // saida. O campo passa a imprimir os dois: o valor do TP e o gatilho
      // EFETIVO do fecho em dinheiro. Isto e leitura de estado - nao decide
      // nada e nao altera alvo, stop, lote, spread nem regra de saida.
      string tpUsd = "-";

      if(tp > 0.0)
      {
         double tpDeclUsd = BriefUsdBetween(symbol, volume, openPrice, tp);

         tpUsd = DoubleToString(tpDeclUsd, 2) + " USD (TP)";

         if(EnableMoneyLadder)
         {
            double alvoEfetivo = (LadderTpUsd > tpDeclUsd) ? LadderTpUsd : tpDeclUsd;

            tpUsd += " | escada fecha a " + DoubleToString(alvoEfetivo, 2) + " USD";
         }
      }

      PrintFormat(
         "[RESUMO] #%I64u %s %s %.2f | flutuante %+.2f USD | %s | stop=%s | alvo=%s",
         ticket,
         symbol,
         (type == POSITION_TYPE_BUY ? "BUY" : "SELL"),
         volume,
         floating,
         step,
         stopText,
         tpUsd
      );
   }
}

#endif


