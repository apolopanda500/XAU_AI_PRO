// XAU_AI_PRO v1.2.220
#ifndef MONEYLADDER_MQH
#define MONEYLADDER_MQH

#include "../Core/Config.mqh"
#include <Trade/Trade.mqh>

extern CTrade trade;

//==================================================
// ESCADA DE SAIDA EM DINHEIRO (29/10/2026)
//==================================================
// Regra pedida pelo operador: em DINHEIRO, nao em pontos e nao em R.
//   1) a posicao entra SEM stop (EnableStoplessEntry ja faz isso);
//   2) quando o lucro flutuante passa de LadderArmPct (% do saldo), o stop
//      ENTRADA (zero a zero) para nao virar perda;
//   3) quando passa de LadderLockTriggerPct (% do saldo), o stop vai ao PICO
//      menos um degrau (LadderLockPct, com piso de ruido) e SOBE com o preco;
//   4) o alvo passa a valer LadderTpPct (% do saldo) e fecha a posicao
//      inteira (sem parcial).
//   5) v1.2.214 / P1.3643: os quatro degraus sao PERCENTAGEM DO SALDO, lida
//      em cada passagem - nada fixo. O USD resulta de saldo x pct/100, logo a
//      distancia em PRECO de cada degrau fica constante e a escada acompanha a
//      banca viva sem ninguem reconfigurar nada.
//
// RISCO POR DESENHO: entre a entrada e (2) NAO existe stop. O prejuizo fica
// aberto ate o vigia CheckStoplessEmergency (StoplessEmergencyPoints) agir.
// Quem liga esta escada aceita esse risco.
//
// Dinheiro -> preco usa o valor do tick do simbolo e o VOLUME da posicao: o
// mesmo numero de dolares vale distancias diferentes em 0,01 e em 1,00 lote.

double MoneyToPriceDistance(string symbol, double volume, double usd)
{
   if(volume <= 0.0 || usd <= 0.0)
      return 0.0;

   double tickValue = SymbolInfoDouble(symbol, SYMBOL_TRADE_TICK_VALUE_PROFIT);

   if(tickValue <= 0.0)
      tickValue = SymbolInfoDouble(symbol, SYMBOL_TRADE_TICK_VALUE);

   double tickSize = SymbolInfoDouble(symbol, SYMBOL_TRADE_TICK_SIZE);

   if(tickSize <= 0.0)
      tickSize = SymbolInfoDouble(symbol, SYMBOL_POINT);

   if(tickValue <= 0.0 || tickSize <= 0.0)
      return 0.0;

   return (usd * tickSize) / (tickValue * volume);
}

// v1.2.16 - DISTANCIA DE RUIDO
// MEDIDO 29/10/2026 no forward test: LadderArmUsd=10 USD armava o stop na
// ENTRADA depois de 2,4 pips no GBPUSD 0,41 lote. O preco volta ao ponto de
// partida em qualquer respiracao e a posicao morria no zero-a-zero (ou no
// spread). O mesmo numero em USD e uma distancia minuscula em lote grande e
// enorme em lote 0,01: USD sozinho nao serve como gatilho.
// Esta funcao devolve a MENOR distancia em preco que nao e ruido: o maior
// entre ATR*StoplessArmATRMult, o piso StoplessArmMinPoints, o stops level do
// broker e 2x o spread.
double LadderNoiseDistance(string symbol)
{
   double point = SymbolInfoDouble(symbol, SYMBOL_POINT);

   if(point <= 0.0)
      point = _Point;

   double dist = 0.0;
   double atr  = GetATR(symbol);

   if(atr > 0.0)
      dist = atr * StoplessArmATRMult;

   double piso = (double)StoplessArmMinPoints * point;

   if(dist < piso)
      dist = piso;

   double stopsLevel = (double)SymbolInfoInteger(symbol, SYMBOL_TRADE_STOPS_LEVEL) * point;

   if(dist < stopsLevel)
      dist = stopsLevel;

   double spread = SymbolInfoDouble(symbol, SYMBOL_ASK) - SymbolInfoDouble(symbol, SYMBOL_BID);

   if(dist < spread * 2.0)
      dist = spread * 2.0;

   return(dist);
}

// Quanto essa distancia vale em USD para o lote da posicao. E o inverso de
// MoneyToPriceDistance: um gatilho em USD nunca pode valer menos que a
// distancia de ruido do simbolo.
double LadderDistanceToUsd(string symbol, double volume, double dist)
{
   if(dist <= 0.0 || volume <= 0.0)
      return(0.0);

   double tickValue = SymbolInfoDouble(symbol, SYMBOL_TRADE_TICK_VALUE_PROFIT);

   if(tickValue <= 0.0)
      tickValue = SymbolInfoDouble(symbol, SYMBOL_TRADE_TICK_VALUE);

   double tickSize = SymbolInfoDouble(symbol, SYMBOL_TRADE_TICK_SIZE);

   if(tickSize <= 0.0)
      tickSize = SymbolInfoDouble(symbol, SYMBOL_POINT);

   if(tickValue <= 0.0 || tickSize <= 0.0)
      return(0.0);

   return (dist / tickSize) * tickValue * volume;
}

// v1.2.213 (13/11/2026) - P1.3642: ESCALA DA ESCADA PELA BANCA.
// Pedido do dono: "armar stop na entrada quando passar de 5 USD mas dependendo
// da banca". O dono configura a escada em USD para uma conta de referencia
// (LadderBalanceRefUsd, 10.000 por omissao); no saldo real os quatro degraus
// valem (saldo / referencia) vezes o valor configurado.
// PORQUE ISTO E PRECISO (medido em 13/11/2026, banca 12.810,96): a armadura
// armou 9 vezes, todas entre 5,01 e 6,93 USD de lucro, porque o gatilho e fixo
// em USD enquanto o lote cresce com o saldo (RiskPercent 0,5 por cento). Com o
// saldo a dobrar, 5 USD valem METADE dos pontos e a armadura dispara dentro do
// ruido - o mesmo defeito que o v1.2.16 mediu no GBPUSD 0,41 e o P1.55 a 1R.
// A escala mantem a GEOMETRIA EM PRECO constante, que e o que o mercado mede.
// Sem banca legivel ou com referencia <= 0 devolve 1.0 (valores fixos, como
// antes) e nunca aperta abaixo de 1.0: banca menor nao torna a escada mais
// apertada do que o dono configurou. Tecto de 10x para uma banca anormalmente
// grande nao transformar a escada noutra estrategia.
double LadderBalanceScale()
{
   if(LadderBalanceRefUsd <= 0.0)
      return(1.0);

   double saldo = AccountInfoDouble(ACCOUNT_BALANCE);

   if(saldo <= 0.0)
      return(1.0);

   double escala = saldo / LadderBalanceRefUsd;

   if(escala < 1.0)
      escala = 1.0;

   if(escala > 10.0)
      escala = 10.0;

   return(escala);
}

// v1.2.214 (13/11/2026) - P1.3643: PERCENTAGEM DA BANCA. NADA FIXO.
// Pedido do dono: "acompanhar banca atual sempre atualizada, nada fixo, com
// porcentagens certas".
//
// Cada degrau e `pct` por cento do saldo LIDO AGORA. O valor em USD deixa de
// ser configurado por si: resulta da banca. Se a banca sobe, o degrau sobe; se
// desce, desce. Nenhum valor fica guardado entre passagens.
//
// PORQUE A PERCENTAGEM E A UNIDADE CERTA (e a razao de nao haver numero fixo):
// o lote nasce de RiskPercent x saldo, logo volume e saldo crescem juntos. O
// que o mercado mede e a DISTANCIA EM PRECO do degrau, que vale
//   USD / (volume x valor do ponto)
// Com o USD proporcional ao saldo e o volume proporcional ao saldo, a distancia
// fica CONSTANTE. Ou seja: a mesma escada, a mesma geometria, em qualquer
// banca. Um valor fixo em USD encolhe em pontos a medida que a banca cresce -
// foi o que fez a armadura disparar 9 vezes entre 5,01 e 6,93 USD em 13/11.
//
// ROLLBACK SEM RECOMPILAR: `pct <= 0` recusa a percentagem e devolve o valor
// legado em USD (escalado pela referencia, se LadderBalanceRefUsd > 0), que e
// exactamente o comportamento da v1.2.213. `saldo <= 0` (conta ainda a
// sincronizar) tambem cai no legado, para nunca armar com dinheiro invalido.
double LadderStepUsd(const double saldo, const double pct, const double usdLegado)
{
   if(pct > 0.0 && saldo > 0.0)
      return(saldo * pct / 100.0);

   return(usdLegado * LadderBalanceScale());
}

void CheckMoneyLadder()

{
   if(!EnableMoneyLadder)
      return;

   // v1.2.214 - P1.3643: a escada deixou de ter valores fixos em USD.
   // (os degraus em USD da v1.2.213 ficam so no caminho legado.)
   // v1.2.214 - P1.3643: NADA FIXO. Os quatro degraus sao PERCENTAGEM do
   // saldo, lido AQUI, a cada passagem. O saldo so muda quando uma posicao
   // fecha, portanto a escada acompanha a banca viva sem reconfiguracao.
   double saldoAgora = AccountInfoDouble(ACCOUNT_BALANCE);
   double armUsdBase  = LadderStepUsd(saldoAgora, LadderArmPct,         LadderArmUsd);
   double lockUsdBase = LadderStepUsd(saldoAgora, LadderLockPct,        LadderLockUsd);
   double trigUsdBase = LadderStepUsd(saldoAgora, LadderLockTriggerPct, LadderLockTriggerUsd);
   double alvoUsdBase = LadderStepUsd(saldoAgora, LadderTpPct,          LadderTpUsd);

   // v1.2.215 (23/11/2026): DEGRAU DE CRESCIMENTO DA BANCA.
   // O alvo em dinheiro passa a seguir a faixa de saldo (0.70 abaixo de 50 USD,
   // 1.50 dos 50 aos 200) sem reconfigurar graficos. So SOBE o piso: o TP que
   // a entrada ja trazia continua a mandar quando vale mais (P1.3570).
   alvoUsdBase = GrowthLadderTargetUsd(alvoUsdBase);

   // v1.2.222 (23/11/2026) - D-224: QUANDO A PROTECAO ESTA ACTIVA O FECHO EM
   // DINHEIRO NAO PODE ACONTECER ANTES DE O STOP ARMAR (fecho do P-223-B).
   // Com o alvo do degrau (0.60-1.50 USD) a posicao fechava muito antes dos
   // 5.00 USD que armam o stop, portanto na banca media o stop nunca armava.
   // O piso do fecho passa a ser GrowthStopTargetUsd() = braco + garantia
   // (5.50 USD): o braco arma aos 5.00 e o fecho so acontece depois disso.
   // Abaixo do limiar de banca (GrowthStopMinBancaUsd) devolve 0 e a escada
   // fica exactamente como estava: e a estrategia do CRESCIMENTO.
   double alvoProtecao = GrowthStopTargetUsd();

   if(alvoProtecao > 0.0 && alvoProtecao > alvoUsdBase)
      alvoUsdBase = alvoProtecao;

   if(EnableGrowthPolicy && DiagGateAllow(_Symbol, "GROWTH_TIER",
         GrowthTierName(GrowthTier()) + "|" + DoubleToString(alvoUsdBase, 2), 3600))
   {
      // v1.2.323 (12/12/2026) - P1.3820: O TECTO DE LOTE IMPRIMIA 0.000 QUANDO
      // NAO HAVIA TECTO NENHUM. MEDIDO no journal do expert em 12/12/2026
      // 19:05:29 (BTCUSD e ETHUSD M15, build v1.2.322): "[GROWTH]
      // degrau=GRANDE | saldo=12497.49 | alvo=5.50 USD | tecto lote=0.000 |
      // alvo minimo viavel(0.000 lote)=0.00 USD". Lido como numero, 0.000 diz
      // "nenhum lote permitido", que e' o oposto do que o codigo faz:
      // GrowthLotCeiling() devolve 0.0 de proposito quando o degrau NAO tem
      // tecto (o degrau GRANDE nao usa GrowthSmall/MediumLotTarget) e
      // Core/ExecutionEngine.mqh clampa o lote apenas quando tetoDegrau > 0.0.
      // A coluna "alvo minimo viavel" tambem saia sempre 0.00 sem tecto, porque
      // GrowthMinViableTargetUsd recebia lote 0.
      // CORRECAO: com tecto, a linha fica igual ao que era; sem tecto, publica
      // "tecto lote=SEM TECTO" e cala a coluna que nao descreve nada. Nenhum
      // lote, alvo, stop, spread, preco, RR, confianca de IA, regra de entrada
      // ou de saida, ou parametro de risco foi alterado.
      double tectoDegrauLog = GrowthLotCeiling(_Symbol);

      if(tectoDegrauLog > 0.0)
         PrintFormat("[GROWTH] degrau=%s | saldo=%.2f | alvo=%.2f USD | tecto lote=%.3f | alvo minimo viavel(%.3f lote)=%.2f USD",
                     GrowthTierName(GrowthTier()), GrowthBalance(), alvoUsdBase,
                     tectoDegrauLog, tectoDegrauLog,
                     GrowthMinViableTargetUsd(_Symbol, tectoDegrauLog));
      else
         PrintFormat("[GROWTH] degrau=%s | saldo=%.2f | alvo=%.2f USD | tecto lote=SEM TECTO (o degrau %s nao limita lote)",
                     GrowthTierName(GrowthTier()), GrowthBalance(), alvoUsdBase,
                     GrowthTierName(GrowthTier()));
   }

   //--------------------------------------------------
   // v1.2.222 (23/11/2026) - D-224: O DEGRAU DE BANCA GOVERNA O STOP
   //--------------------------------------------------
   // Regra do dono: "so poder estrategia stop com banca media acima de 100 usd".
   //   SALDO < GrowthStopMinBancaUsd (100 USD) -> protectStop=false: a escada
   //              NAO mexe no stop. Fica o SL que a entrada trouxe
   //              (RequireStopLoss) e o alvo em dinheiro e que fecha no
   //              lucro. E a estrategia do CRESCIMENTO.
   //   SALDO >= GrowthStopMinBancaUsd -> protectStop=true: arma em
   //              GrowthTierArmUsd (5.00 USD) e a trava fica ACIMA da entrada
   //              garantindo GrowthTierLockUsd (0.50 USD).
   //   BANCA GRANDE -> protectStop=true, com o alvo maior do degrau.
   // Armar, travar e o gatilho da trava passam a ser o MESMO numero do degrau:
   // travar antes de armar nao e uma escada, e um stop escondido.
   bool protectStop = GrowthProtectStopEnabled();

   if(GrowthStopGoverned())
   {
      double armDegrau  = GrowthTierArmUsd();
      double lockDegrau = GrowthTierLockUsd();

      if(armDegrau > 0.0)
      {
         armUsdBase  = armDegrau;
         trigUsdBase = armDegrau;
      }

      if(lockDegrau > 0.0)
         lockUsdBase = lockDegrau;

      if(DiagGateAllow(_Symbol, "GROWTH_STOP", GrowthTierName(GrowthTier()) + "|" + (protectStop ? "SIM" : "NAO"), 3600))
         PrintFormat("[GROWTH] stop por degrau | %s | banca=%s | saldo=%.2f | minimo=%.2f USD | protecao=%s | arma=%.2f USD | garante=%.2f USD | fecha=%.2f USD",
                     _Symbol, GrowthTierName(GrowthTier()), GrowthBalance(), GrowthStopMinBancaUsd,
                     protectStop ? "SIM" : "NAO", armUsdBase, lockUsdBase, alvoUsdBase);
   }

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
      double curSl     = PositionGetDouble(POSITION_SL);
      double curTp     = PositionGetDouble(POSITION_TP);
      double volume    = PositionGetDouble(POSITION_VOLUME);
      double profit    = PositionGetDouble(POSITION_PROFIT) + PositionGetDouble(POSITION_SWAP);

      if(openPrice <= 0.0 || volume <= 0.0)
         continue;

      double point = SymbolInfoDouble(symbol, SYMBOL_POINT);

      if(point <= 0.0)
         point = _Point;

      int digits = (int)SymbolInfoInteger(symbol, SYMBOL_DIGITS);

      double ask = SymbolInfoDouble(symbol, SYMBOL_ASK);
      double bid = SymbolInfoDouble(symbol, SYMBOL_BID);

      if(ask <= 0.0 || bid <= 0.0)
         continue;

      double currentPrice = (type == POSITION_TYPE_BUY) ? bid : ask;

      // distancia minima pratica: stops level do broker, freeze level e o
      // dobro do spread (evita "invalid stops" e alvo dentro do spread)
      double minDist = MathMax((double)SymbolInfoInteger(symbol, SYMBOL_TRADE_STOPS_LEVEL),
                               (double)SymbolInfoInteger(symbol, SYMBOL_TRADE_FREEZE_LEVEL)) * point;

      if((ask - bid) * 2.0 > minDist)
         minDist = (ask - bid) * 2.0;

      if(minDist <= 0.0)
         minDist = 5.0 * point;

      //---------------- PISO DO FECHO EM DINHEIRO ----------------
      // v1.2.209 (12/11/2026) - P1.3570: O ALVO EM DINHEIRO NUNCA PODE VALER
      // MENOS DO QUE O ALVO QUE A ENTRADA JA TINHA.
      // MEDIDO em 12/11/2026, 13:13:14.722 -> 13:13:16.089 (GBPUSD 0,84): a
      // ordem nasceu com TP a 600 pts (RR 2,00 sobre 300 pts de stop) e 1,9
      // segundos depois, com lucro a 0.00, a escada reescreveu o TP para 12
      // pts = 10,08 USD. O tecto real de ganho passou a ser 10,08 USD contra
      // 252,00 USD de risco (RR 0,04) e a posicao fechou em BE, sem nunca
      // poder alcancar o alvo declarado na entrada.
      // LadderTpUsd continua a ser o gatilho do fecho em dinheiro (a regra do
      // dono) mas passa a ser um PISO e nao um tecto: se o alvo em preco da
      // entrada valer mais em dinheiro, e esse valor que manda. Em lote grande
      // (ELITE 4x) 10 USD sao 12 pontos; em lote minimo continuam a ser os
      // 10 USD configurados, exactamente como antes.
      // P1.3642: LadderTpUsd escalado pela banca. Continua a ser PISO contra o
      // alvo que a entrada ja trazia (tpDeclUsd), como desde o P1.3570.
      double alvoUsd   = alvoUsdBase;
      double tpDeclPts = (curTp > 0.0) ? MathAbs(curTp - openPrice) / point : 0.0;
      double tpDeclUsd = LadderDistanceToUsd(symbol, volume, tpDeclPts * point);

      if(tpDeclUsd > alvoUsd)
         alvoUsd = tpDeclUsd;

      // v1.2.239 (24/11/2026) - P1.3670: O PISO DO FECHO EM DINHEIRO PASSA A
      // COBRIR O SPREAD. O alvo do degrau (0.70 USD na banca pequena) e menor
      // do que o custo do spread em lote minimo (0.40-0.54 USD), portanto um
      // fecho em 0.70 USD deixava mais de metade do lucro no spread. O piso
      // sobe ate ao minimo viavel do MESMO lote da posicao; nunca desce e
      // nunca encurta o TP da entrada (o P1.3570 continua a mandar quando
      // vale mais).
      double alvoViavel = GrowthViableTargetUsd(symbol, volume);

      if(alvoViavel > alvoUsd)
         alvoUsd = alvoViavel;

      // 06/12/2026 - REGRA DO DONO: ao bater GrowthLockProfitTriggerUsd (2.00)
      // o alvo SOBE para GrowthLockProfitExtendUsd (4.00) em vez de fechar aos
      // 2. A trava de 0.50 USD acima da entrada e armada no mesmo instante,
      // mais abaixo. O alvo nunca desce: so sobe para o valor estendido.
      if(GrowthLockProfitActive() && profit >= GrowthLockProfitTriggerUsd &&
         GrowthLockProfitExtendUsd > alvoUsd)
      {
         alvoUsd = GrowthLockProfitExtendUsd;
      }

      // v1.2.16 - ALVO EM DINHEIRO EXECUTADO A MERCADO
      // O TP em preco nem sempre e executavel: com lote grande, LadderTpUsd
      // vale menos que o spread e a ordem e recusada ("invalid stops"), ou o
      // preco ja passou dele e a posicao nunca fecha. Aqui o alvo em USD e
      // cumprido fechando a posicao inteira - e uma saida NO LUCRO, a regra
      // do dono.
      if(alvoUsd > 0.0 && profit >= alvoUsd)
      {
         ResetLastError();

         if(trade.PositionClose(ticket))
         {
            PrintFormat("[LADDER] ALVO EM DINHEIRO #%I64u | %s | lucro %.2f USD >= %.2f | fechada",
                        ticket, symbol, profit, alvoUsd);
            continue;
         }

         PrintFormat("[LADDER] Falha ao fechar no alvo #%I64u | %s | lucro %.2f USD | erro %d",
                     ticket, symbol, profit, GetLastError());
      }

      //---------------- ALVO EM DINHEIRO ----------------
      // v1.2.209 - P1.3570: so DEPOIS da armadura e so se NAO ENCURTAR.
      // A armadura e o mesmo degrau em dinheiro que ja governa a trava
      // (LadderArmUsd); antes dela o TP que a entrada trouxe fica intocado,
      // que e o que garante o RR declarado no instante em que a ordem nasce.
      // Segunda condicao: um alvo em dinheiro mais perto da entrada do que o
      // alvo que ja la esta nao e um alvo, e um tecto de ganho - e recusado.
      double dTp    = MoneyToPriceDistance(symbol, volume, alvoUsd);
      double newTp  = curTp;
      bool   armado = (armUsdBase > 0.0) ? (profit >= armUsdBase) : (profit > 0.0);

      if(armado && dTp > 0.0)
      {
         double tpPrice = (type == POSITION_TYPE_BUY) ? (openPrice + dTp) : (openPrice - dTp);
         tpPrice = NormalizeDouble(tpPrice, digits);

         bool naoEncurta = (curTp <= 0.0) ||
                           (MathAbs(tpPrice - openPrice) >= MathAbs(curTp - openPrice) - point * 0.5);

         // se o alvo em dinheiro cair dentro do spread/stop level para este
         // lote, ele nao e executavel: mantem o alvo atual em vez de piorar
         if(naoEncurta && MathAbs(tpPrice - currentPrice) >= minDist)
            newTp = tpPrice;
      }

      //---------------- STOP EM DINHEIRO ----------------
      double dLock    = MoneyToPriceDistance(symbol, volume, lockUsdBase);
      double targetSl = curSl;
      bool   wantSl   = false;
      string motivo   = "";

      // v1.2.16 - PISO DE RUIDO NO GATILHO
      // Armava em 10 USD e, no GBPUSD 0,41 lote, isso era 2,4 pips: o stop
      // nascia colado na entrada e morria na primeira respiracao. Agora o
      // gatilho em USD so vale se ele for MAIOR que a distancia de ruido;
      // caso contrario, espera o preco andar de verdade.
      double noiseDist = LadderNoiseDistance(symbol);
      double noiseUsd  = LadderDistanceToUsd(symbol, volume, noiseDist);

      // v1.2.23 - ARMADURA PROPORCIONAL AO RISCO (1R)
      // MEDIDO no backtest XAUUSD M15 20-29/10/2026 (banca 200 USD): com lote
      // pequeno o gatilho fixo de LadderArmUsd (10 USD) nunca era atingido - o
      // melhor trade do periodo fechou em 6,46 USD - e os trades que subiam
      // 2-3 USD devolviam tudo e terminavam em PERDA. Agora a armadura ocorre
      // a 1R, que e exatamente a distancia do stop de emergencia (ATR/pontos/
      // spread convertidos em dinheiro para este lote).
      // A regra do dono fica intacta: o stop so sobe para a ENTRADA ou acima
      // dela, nunca abaixo; e o alvo em LadderTpUsd continua a fechar no lucro.
      // Em lote grande noiseUsd > LadderArmUsd e a armadura espera o preco
      // andar de verdade, como na v1.2.16.
      // v1.2.43 (31/10/2026): a linha seguinte era CODIGO MORTO. Com
      // armUsd = noiseUsd quando noiseUsd > 0, a condicao `noiseUsd > armUsd`
      // nunca podia ser verdadeira. Removida sem mudar comportamento: a
      // armadura continua a ser 1R (v1.2.23) e so cai em LadderArmUsd quando
      // o ruido nao e mensuravel.
      // v1.2.69 (02/11/2026) - P1.55: o gatilho voltou a ser o INPUT DO DONO.
      // MEDIDO pela leitura do codigo da v1.2.68: `armUsd = noiseUsd` quando o
      // ruido era mensuravel, logo LadderArmUsd era codigo morto - configurar
      // 5 USD nao valia nada, a armadura acontecia a 1R (no XAUUSD 0.01 lote o
      // ruido vale ~2,4 USD, no GBPUSD 0.41 lote ~10 USD). O dono pediu o
      // degrau em DINHEIRO e e isso que passa a valer: armUsd = LadderArmUsd.
      // O gatilho apertado NAO consegue criar stop invalido: a armadura so e
      // aplicada se o preco ja estiver a mais de minDist da entrada (stops
      // level, freeze level e 2x spread) - com 5 USD apertado demais para o
      // lote, o stop simplesmente espera o preco andar, como antes.
      // LadderArmUsd <= 0 volta ao comportamento antigo (1R).
      // v1.2.214 - P1.3643: a ARMADURA continua a armar o stop na ENTRADA
      // depois do lucro, mas o gatilho e percentagem do saldo, nao 5 USD.
      double armUsd = armUsdBase;

      if(armUsd <= 0.0)
         armUsd = noiseUsd;

      // 06/12/2026 - REGRA DO DONO: trava de lucro a 2.00 USD com 0.50 USD
      // garantidos ACIMA da entrada, em TODOS os degraus (banca pequena
      // incluida). Antes do gatilho nada muda: a posicao entra sem stop acima
      // da entrada e a escada nao sobe nada.
      bool   protegerLock = (GrowthLockProfitActive() && profit >= GrowthLockProfitTriggerUsd);
      double lockGarantia = lockUsdBase;

      if(protegerLock)
      {
         if(GrowthLockProfitTriggerUsd > 0.0 && GrowthLockProfitTriggerUsd < armUsd)
            armUsd = GrowthLockProfitTriggerUsd;

         if(GrowthLockProfitGuaranteeUsd > 0.0)
            lockGarantia = GrowthLockProfitGuaranteeUsd;
      }

      // A trava tambem nunca nasce dentro do ruido: usa o maior entre o valor
      // em dinheiro e a trava em ATR/pontos (mesma escala da v1.2.13).
      double lockMin = noiseDist * StoplessLockATRMult;
      double lockPiso = (double)StoplessLockMinPoints * SymbolInfoDouble(symbol, SYMBOL_POINT);

      if(lockPiso > 0.0 && lockMin < lockPiso)
         lockMin = lockPiso;

      if(dLock > 0.0 && dLock < lockMin)
         dLock = lockMin;

      // 06/12/2026: a trava de lucro a 2.00 USD usa SEMPRE a distancia que vale
      // a garantia pedida (0.50 USD), nunca menos. So pode crescer com o piso
      // de ruido acima, nunca encolher.
      double dGarantiaUsd = MoneyToPriceDistance(symbol, volume, lockGarantia);

      if(dGarantiaUsd > dLock)
         dLock = dGarantiaUsd;

      bool lockOk = false;

      // v1.2.220 (23/11/2026) - D-223: na banca PEQUENA a escada nao arma
      // nem trava nada. So a MEDIA e a GRANDE tem stop de protecao.
      // 06/12/2026 - REGRA DO DONO: com a trava de lucro activa (gatilho 2.00
      // USD), a posicao passa a ser protegida em TODOS os degraus. O gatilho da
      // trava e o menor entre o do degrau e o pedido pelo dono.
      double trigArmar = trigUsdBase;

      if(protegerLock && (trigArmar <= 0.0 || GrowthLockProfitTriggerUsd < trigArmar))
         trigArmar = GrowthLockProfitTriggerUsd;

      if((protectStop || protegerLock) && profit >= trigArmar && dLock > 0.0)

      {
         // v1.2.212 (13/11/2026) - P1.3641: A TRAVA PASSA A ANCORAR NO PICO.
         // MEDIDO no journal de 13/11 (13 linhas [LADDER], 9 tickets): a trava
         // era calculada a partir da ENTRADA e ficava PARADA. No melhor trade
         // do dia (#11385277512 GBPUSD) o lucro chegou a 9,03 USD e a trava
         // calculada valia 33 pontos desde a entrada: o preco estava a ~90
         // pontos a favor e a escada devolvia 57 pontos livres. O mesmo padrao
         // em #11382850454. Resultado medido no dia: melhor trade +9,03 USD
         // contra um alvo em dinheiro de 31,24 USD que NUNCA foi tocado -
         // 0 linhas "ALVO EM DINHEIRO" em 13.
         // Agora o degrau acompanha o PICO: a MESMA distancia dLock (mesmo
         // piso de ruido) passa a ser contada do preco atual, nao da entrada.
         // O preco atual e o melhor preco que existe neste instante, logo o
         // stop deixa de ser um degrau fixo e passa a ser uma escada que sobe.
         // A regra do dono fica intacta e ate fica mais forte: o stop nunca
         // desce (guarda 'so melhora' mais abaixo), nunca fica abaixo da
         // entrada (clamp abaixo) e nunca nasce dentro de minDist do preco.
         double lockEntrada = (type == POSITION_TYPE_BUY) ? (openPrice + dLock)
                                                        : (openPrice - dLock);
         double lockPico    = (type == POSITION_TYPE_BUY) ? (currentPrice - dLock)
                                                        : (currentPrice + dLock);

         // o degrau mais protector dos dois: para BUY o preco maior, para
         // SELL o preco menor.
         double lockPrice = (type == POSITION_TYPE_BUY) ? MathMax(lockEntrada, lockPico)
                                                       : MathMin(lockEntrada, lockPico);

         // REGRA DO DONO: a trava nunca fica abaixo da entrada.
         // v1.2.220 (23/11/2026) - D-223: na banca MEDIA/GRANDE o piso da
         // trava deixa de ser a entrada e passa a ser entrada +/- a distancia
         // que vale GrowthTierLockUsd (0.50 USD de lucro GARANTIDO).
         double pisoTrava = openPrice;

         if(GrowthStopGoverned() && (protectStop || protegerLock))
         {
            double dGarantia = MoneyToPriceDistance(symbol, volume, lockGarantia);

            if(dGarantia > 0.0)
               pisoTrava = (type == POSITION_TYPE_BUY) ? (openPrice + dGarantia)
                                                       : (openPrice - dGarantia);
         }

         if(type == POSITION_TYPE_BUY && lockPrice < pisoTrava)
            lockPrice = pisoTrava;

         if(type == POSITION_TYPE_SELL && lockPrice > pisoTrava)
            lockPrice = pisoTrava;
         lockPrice = NormalizeDouble(lockPrice, digits);

         bool ok = (type == POSITION_TYPE_BUY) ? (lockPrice <= currentPrice - minDist)
                                               : (lockPrice >= currentPrice + minDist);

         if(ok)
         {
            targetSl = lockPrice;
            wantSl   = true;
            // P1.3641: distinguir no log qual dos dois degraus venceu, para a
            // proxima medicao provar se a escada esta a subir com o preco.
            motivo   = (MathAbs(lockPrice - lockEntrada) > point * 0.5)
                       ? "STOP TRAVADO (PICO)"
                       : "STOP TRAVADO";
            lockOk   = true;
         }
      }
      // v1.2.69 (02/11/2026) - P1.55: esta armadura deixou de ser o "else" da
      // trava (ver nota acima). Se a trava for recusada, cai-se aqui.
      if((protectStop || protegerLock) && !lockOk && profit >= armUsd)
         {
            // v1.2.220 (23/11/2026) - D-223: na banca MEDIA/GRANDE a armadura
            // tambem garante GrowthTierLockUsd (0.50 USD) ACIMA da entrada.
            // 06/12/2026: com a trava de lucro activa a garantia e a do dono
            // (GrowthLockProfitGuaranteeUsd) e vale tambem na banca pequena.
            double bePrice = NormalizeDouble(openPrice, digits);

            if(GrowthStopGoverned())
            {
               double dGarantiaArm = MoneyToPriceDistance(symbol, volume, lockGarantia);

               if(dGarantiaArm > 0.0)
                  bePrice = NormalizeDouble((type == POSITION_TYPE_BUY) ? (openPrice + dGarantiaArm)
                                                                       : (openPrice - dGarantiaArm), digits);
            }

            bool ok = (type == POSITION_TYPE_BUY) ? (bePrice <= currentPrice - minDist)
                                                  : (bePrice >= currentPrice + minDist);

            if(ok)
            {
               targetSl = bePrice;
               wantSl   = true;
               motivo   = "STOP NA ENTRADA";
            }
         }

      //---------------- so melhora, nunca afasta o stop ----------------
      if(wantSl && curSl > 0.0)
      {
         if(type == POSITION_TYPE_BUY && targetSl <= curSl)
            wantSl = false;

         if(type == POSITION_TYPE_SELL && targetSl >= curSl)
            wantSl = false;
      }

      // v1.2.212 (13/11/2026) - P1.3641: BANDA MORTA NO DEGRAU DO PICO.
      // A trava passou a ser recalculada a partir do preco atual em cada
      // passagem, e o preco muda a cada tick: sem banda morta isso e um
      // PositionModify por tick, exactamente o problema que o P1.17/P1.30
      // corrigiu no TP. A banda e o minDist do simbolo (stops level, freeze
      // level e 2x spread), que esta funcao ja calcula. O primeiro degrau
      // (STOP NA ENTRADA) e a trava inicial continuam a sair sempre: aqui so
      // se descarta a subida do degrau que vale menos que o ruido.
      if(wantSl && lockOk && curSl > 0.0 &&
         MathAbs(targetSl - curSl) <= MathMax(point * 0.5, minDist))
         wantSl = false;

      bool tpChanged = (newTp > 0.0 && MathAbs(newTp - curTp) > point * 0.5);

      if(!wantSl && !tpChanged)
         continue;

      double sendSl = wantSl ? targetSl : curSl;
      double sendTp = tpChanged ? newTp : curTp;

      // v1.2.42 (31/10/2026) - P1.17: nao reenviar o que ja esta la.
      // MEDIDO no log do tester de 31/10 (2 970 941 linhas): 54 093 linhas
      // [LADDER] para 269 tickets (201 por ticket) e, em cada ticket, o SL so
      // assumiu DOIS valores - 0,0 e a entrada. Isto e: a escada reenviava
      // PositionModify com o MESMO SL centenas de vezes por posicao, sem
      // falhar nenhuma vez (0 linhas "[LADDER] Falha"). Cada reenvio e um
      // round-trip ao servidor mais uma linha de log, e nada muda no stop.
      // A comparacao usa meia ponta para nao brigar com o arredondamento do
      // broker. A regra de trading fica intacta: se o SL ou o TP mudam de
      // facto, a ordem sai exactamente como antes.
      // v1.2.53 (31/10/2026) - P1.30: o TP em dinheiro e RECALCULADO a cada
      // passagem a partir do alvo em USD e do valor do tick, por isso mudava
      // 1 a 2 pontos de cada vez e o guarda do P1.18 (meia ponta) deixava
      // passar tudo. MEDIDO no ultimo run do backtest, sobre as linhas
      // [LADDER] do proprio journal: 88 287 PositionModify para 444 tickets
      // (198 por ticket, maximo 7 315 num unico ticket). Replicando a mesma
      // sequencia por ticket com banda morta: 2 pontos deixam sobreviver
      // 3 545 linhas (corte 95,98 por cento), 3 pontos 2 252 (97,45) e 5
      // pontos 1 623 (98,16); a partir dai a curva achata. Logo o que se
      // reenviava nao era o alvo a mover-se a serio, era ruido de recalculo.
      // A banda morta passa a ser o minDist que esta funcao ja calcula
      // (stops level, freeze level e 2x spread), ou seja o piso de ruido do
      // proprio simbolo, nunca menos de meia ponta.
      // A regra de saida nao muda: o SL continua a ir para a entrada e para a
      // trava quando o lucro passa dos gatilhos, o alvo em dinheiro continua a
      // fechar a posicao inteira a mercado, e se o SL mudar a ordem sai sempre
      // - o que deixa de existir e o reenvio de TP dentro do ruido.
      double tpTol = MathMax(point * 0.5, minDist);

      bool slSame = (MathAbs(sendSl - curSl) <= point * 0.5);
      bool tpSame = (MathAbs(sendTp - curTp) <= tpTol);

      if(slSame && tpSame)
         continue;

      if(motivo == "")
         motivo = "SO ALVO";

      ResetLastError();

      // ticket, e nao symbol: a conta e hedging e pode haver mais de uma
      // posicao do EA no mesmo simbolo.
      if(!trade.PositionModify(ticket, sendSl, sendTp))
      {
         PrintFormat("[LADDER] Falha #%I64u | %s | lucro %.2f USD | SL %.5f | TP %.5f | erro %d",
                     ticket, symbol, profit, sendSl, sendTp, GetLastError());
         continue;
      }

      PrintFormat("[LADDER] #%I64u | %s | lucro %.2f USD | SL %.5f | TP %.5f | arm %.2f | alvo %.2f | %s",
                  ticket, symbol, profit, sendSl, sendTp, armUsdBase, alvoUsdBase, motivo);
   }
}
#endif
