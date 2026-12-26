//+------------------------------------------------------------------+
//|                                                 GrowthPolicy.mqh |
//|      Degraus de crescimento da banca (regra do dono, 23/11/2026) |
//+------------------------------------------------------------------+
// REGRA DO DONO (23/11/2026):
//   banca < 100 USD    -> alvo 0.50-1.00 USD por operacao, lote minimo, SEM stop na entrada (25/11 DONO)
//   100 <= banca < 200 -> alvo 1.00-2.00 USD por operacao, lote 0.02
//   banca >= 200 USD   -> livre (a escada volta a mandar)
//
// O QUE ESTA CAMADA FAZ
//   1) le o saldo a cada passagem e devolve o degrau (pequena/media/grande);
//   2) da o alvo em dinheiro do degrau (piso, nunca tecto);
//   3) da o tecto de lote do degrau (0.01 / 0.02), respeitando o minimo do
//      simbolo - no GOLD o minimo e 0.001 e o lote nunca sobe acima do degrau;
//   4) recusa a entrada quando o alvo do degrau nao cobre 5x o custo do
//      spread para aquele lote: nesse caso a operacao NAO consegue "bater no
//      minimo" que o dono pediu (0.50 USD) e nao deve ser aberta.
//
// O QUE ESTA CAMADA NAO FAZ
//   - nao aumenta lote, nao aumenta risco, nao mexe em stops;
//   - nao substitui o CostGate nem o envelope: corre ANTES deles;
//   - nao promete taxa de acerto. So garante que o alvo em dinheiro e
//     geometricamente possivel face ao spread do momento.
//
// NOTA: `GrowthMaxCostPctOfTarget` e o mesmo criterio do CostGate (20%).
// Alvo minimo viavel = custo do spread / 20%. Exemplos medidos 23/11/2026:
//   GOLD   0.001 lote -> 0.28 USD | 0.01 lote -> 2.80 USD
//   ETHUSD 0.02  lote -> 0.30 USD | 0.04 lote -> 0.60 USD
//   BTCUSD 0.01  lote -> 2.00 USD | 0.02 lote -> 4.00 USD
//   SOLUSD 0.05  lote -> 1.83 USD
//+------------------------------------------------------------------+
#ifndef XAI_GROWTH_POLICY_MQH
#define XAI_GROWTH_POLICY_MQH

enum ENUM_GROWTH_TIER
{
   GROWTH_TIER_SMALL  = 0,   // banca pequena (abaixo do limite pequeno)
   GROWTH_TIER_MEDIUM = 1,   // banca media (entre os dois limites)
   GROWTH_TIER_LARGE  = 2    // banca grande (sem tecto de crescimento)
};

//--------------------------------------------------
// SALDO VIVO (nunca guardado entre passagens)
//--------------------------------------------------

double GrowthBalance()
{
   double saldo = AccountInfoDouble(ACCOUNT_BALANCE);

   if(saldo <= 0.0)
      saldo = AccountInfoDouble(ACCOUNT_EQUITY);

   return(saldo);
}

//--------------------------------------------------
// DEGRAU ATUAL
//--------------------------------------------------

ENUM_GROWTH_TIER GrowthTier()
{
   if(!EnableGrowthPolicy)
      return(GROWTH_TIER_LARGE);

   double saldo = GrowthBalance();

   if(saldo <= 0.0)
      return(GROWTH_TIER_SMALL);

   if(saldo < GrowthSmallLimitUsd)
      return(GROWTH_TIER_SMALL);

   if(saldo < GrowthMediumLimitUsd)
      return(GROWTH_TIER_MEDIUM);

   return(GROWTH_TIER_LARGE);
}

string GrowthTierName(ENUM_GROWTH_TIER tier)
{
   if(tier == GROWTH_TIER_SMALL)
      return("PEQUENA");

   if(tier == GROWTH_TIER_MEDIUM)
      return("MEDIA");

   return("GRANDE");
}

//--------------------------------------------------
// ALVO EM DINHEIRO DO DEGRAU (0 = sem opiniao)
//--------------------------------------------------

double GrowthTargetUsdForTier(ENUM_GROWTH_TIER tier)
{
   if(tier == GROWTH_TIER_SMALL)
      return(GrowthSmallTargetUsd);

   if(tier == GROWTH_TIER_MEDIUM)
      return(GrowthMediumTargetUsd);

   // v1.2.220 (23/11/2026) - D-223: banca grande tem alvos MAIORES.
   // 0 desliga o piso do degrau e devolve a decisao a escada (comportamento
   // anterior a esta versao).
   return(GrowthLargeTargetUsd);
}

double GrowthTargetUsd()
{
   if(!EnableGrowthPolicy)
      return(0.0);

   return(GrowthTargetUsdForTier(GrowthTier()));
}

// Alvo efetivo da operacao: o degrau e a escada em USD jogam os dois, e o
// maior manda (o alvo em dinheiro nunca encolhe). Se a escada estiver no
// caminho em percentagem, o valor em USD dela nao vale (nao e comparavel).
double GrowthEffectiveTargetUsd()
{
   double alvo = GrowthTargetUsd();
   double escadaUsd = (LadderTpPct > 0.0 ? 0.0 : LadderTpUsd);

   if(escadaUsd > alvo)
      alvo = escadaUsd;

   return(alvo);
}

//--------------------------------------------------
// TECTO DE LOTE DO DEGRAU (0 = sem tecto)
//--------------------------------------------------

double GrowthLotCeiling(string symbol)
{
   if(!EnableGrowthPolicy)
      return(0.0);

   ENUM_GROWTH_TIER tier = GrowthTier();
   double alvoLote = 0.0;

   if(tier == GROWTH_TIER_SMALL)
      alvoLote = GrowthSmallLotTarget;
   else if(tier == GROWTH_TIER_MEDIUM)
      alvoLote = GrowthMediumLotTarget;

   if(alvoLote <= 0.0)
      return(0.0);

   double minLot = SymbolInfoDouble(symbol, SYMBOL_VOLUME_MIN);
   double step   = SymbolInfoDouble(symbol, SYMBOL_VOLUME_STEP);

   if(step <= 0.0)
      step = minLot;

   if(minLot > 0.0 && alvoLote < minLot)
      alvoLote = minLot;

   if(step > 0.0)
      alvoLote = MathFloor(alvoLote / step + 1e-8) * step;

   return(NormalizeDouble(alvoLote, 8));
}

//--------------------------------------------------
// CUSTO DO SPREAD EM USD PARA UM LOTE
//--------------------------------------------------

double GrowthCostUsd(string symbol, double lot)
{
   double tickValue = SymbolInfoDouble(symbol, SYMBOL_TRADE_TICK_VALUE);
   double tickSize  = SymbolInfoDouble(symbol, SYMBOL_TRADE_TICK_SIZE);
   double point     = SymbolInfoDouble(symbol, SYMBOL_POINT);
   double ask       = SymbolInfoDouble(symbol, SYMBOL_ASK);
   double bid       = SymbolInfoDouble(symbol, SYMBOL_BID);

   if(tickValue <= 0.0 || tickSize <= 0.0 || point <= 0.0)
      return(0.0);

   if(ask <= 0.0 || bid <= 0.0 || ask <= bid)
      return(0.0);

   if(lot <= 0.0)
      return(0.0);

   double pontos = (ask - bid) / point;
   double usdPorPonto = (point / tickSize) * tickValue * lot;

   return(pontos * usdPorPonto);
}

//--------------------------------------------------
// TOLERANCIA DE CUSTO EM VIGOR (por degrau)
//--------------------------------------------------
// 25/11/2026 - REGRA DO DONO: a banca pequena opera alvos curtos e sem stop.
// O criterio de 20% do CostGate e o da banca grande; na banca pequena ele
// obrigava o GOLD (custo ~0.56 USD a 0.01 lote) a um alvo de 2.80 USD. O
// degrau PEQUENA passa a tolerar GrowthSmallMaxCostPctOfTarget (40%), o que
// ainda garante que um acerto vale >= 1.5x o custo, e devolve o alvo viavel do
// GOLD a ~1.40 USD. Este numero NUNCA aperta o limite do CostGate: ou e igual,
// ou e mais largo, e so na banca pequena.
//--------------------------------------------------

double GrowthCostPctOfTarget()
{
   double pct = GrowthMaxCostPctOfTarget;

   if(EnableGrowthPolicy && GrowthSmallMaxCostPctOfTarget > 0.0 && GrowthTier() == GROWTH_TIER_SMALL)
      pct = GrowthSmallMaxCostPctOfTarget;

   return(pct);
}

//--------------------------------------------------
// ALVO MINIMO VIAVEL (custo <= tolerancia do degrau)
//--------------------------------------------------

double GrowthMinViableTargetUsd(string symbol, double lot)
{
   double custo = GrowthCostUsd(symbol, lot);

   if(custo <= 0.0)
      return(0.0);

   double pct = GrowthCostPctOfTarget() / 100.0;

   if(pct <= 0.0)
      return(0.0);

   return(custo / pct);
}

bool GrowthTargetFeasible(string symbol, double lot)
{
   if(!EnableGrowthPolicy)
      return(true);

   double alvo = GrowthEffectiveTargetUsd();

   if(alvo <= 0.0)
      return(true);

   double minimo = GrowthMinViableTargetUsd(symbol, lot);

   if(minimo <= 0.0)
      return(true);

   return(alvo + 1e-9 >= minimo);
}

//--------------------------------------------------
// ALVO EFETIVO AJUSTADO AO CUSTO (v1.2.239 - 24/11/2026)
//--------------------------------------------------
// MEDIDO no backtest de 24/11/2026: com saldo 10.00 USD o degrau PEQUENA
// pedia 0.70 USD de alvo e o minimo viavel era 2.00 USD (BTCUSD) e 2.45-2.70
// USD (GOLD) porque o spread em 0.010 lote custa 0.40-0.54 USD. O gate
// GrowthTargetFeasible recusava TODAS as entradas (0 ordens em 240 visitas).
// Aqui o alvo do degrau e ELEVADO ate ao minimo viavel, que e o numero que
// traduz a regra do dono: a operacao tem de pagar o spread e ainda sobrar.
// Nunca reduz: devolve sempre >= GrowthEffectiveTargetUsd().
double GrowthViableTargetUsd(string symbol, double lot)
{
   double alvo = GrowthEffectiveTargetUsd();

   if(!EnableGrowthPolicy)
      return(alvo);

   // v1.2.280 (07/12/2026) - REGRA DO DONO (06/12): o ALVO da entrada nasce
   // ja em GrowthLockProfitExtendUsd (4.00 USD) quando a trava de lucro a
   // 2.00 USD esta activa. Sem isto a sequencia pedida pelo dono era
   // perdida pelo TP do servidor.
   // MEDIDO em 07/12/2026 nos tres trades do EA (conta real 391773676): TP
   // nascidos a 1.01, 2.07 e 2.035 USD (#270636199, #270632195, #270638982).
   // Com TP em 1.01 USD o lucro nunca chega aos 2.00 e a trava nunca arma;
   // com TP em 2.035 USD o servidor fecha ao preco do TP antes de a escada
   // reescrever o alvo para 4.00. O stop a +0.50 acima da entrada e o
   // alargamento para 4.00 passam a ser GARANTIDOS por construcao.
   if(GrowthLockProfitEnabled && GrowthLockProfitTriggerUsd > 0.0 &&
      GrowthLockProfitExtendUsd > alvo)
      alvo = GrowthLockProfitExtendUsd;

   double minimo = GrowthMinViableTargetUsd(symbol, lot);

   if(minimo > alvo)
      return(minimo);

   return(alvo);
}

//--------------------------------------------------
// PONTE PARA A ESCADA (MoneyLadder): sobe o piso, nunca encurta
//--------------------------------------------------

double GrowthLadderTargetUsd(const double alvoEscadaUsd)
{
   if(!EnableGrowthPolicy)
      return(alvoEscadaUsd);

   double alvoDegrau = GrowthTargetUsd();

   if(alvoDegrau <= 0.0)
      return(alvoEscadaUsd);

   return(alvoDegrau > alvoEscadaUsd ? alvoDegrau : alvoEscadaUsd);
}

//--------------------------------------------------
// STOP POR DEGRAU DE BANCA (v1.2.222 - 23/11/2026, D-224)
//--------------------------------------------------
// REGRA DO DONO (23/11/2026): "so poder ativar estrategia stop com banca
// media acima de 100 usd" e "sim sem stop [a subir] crescimento".
//
//   SALDO < GrowthStopMinBancaUsd (100 USD) -> a escada NAO arma nem sobe
//              stop nenhum. A posicao vive com o SL que a entrada trouxe
//              (RequireStopLoss) e sai pelo alvo em dinheiro. E a estrategia
//              do CRESCIMENTO: nada corta a subida, e uma vencedora pode
//              devolver o lucro ate ao SL da entrada.
//   SALDO >= GrowthStopMinBancaUsd -> arma em GrowthStopArmUsd (5.00 USD de
//              lucro) e a trava fica ACIMA da entrada, garantindo
//              GrowthStopLockUsd (0.50 USD).
//   BANCA GRANDE -> idem, com o alvo maior do degrau.
//
// GrowthStopGoverned() diz se a CAMADA manda na escada. Sem a camada
// (EnableGrowthPolicy=false ou GrowthStopEnabled=false) tudo volta ao
// comportamento anterior: a escada em USD/percentagem governa sozinha.
bool GrowthStopGoverned()
{
   return(EnableGrowthPolicy && GrowthStopEnabled);
}

// 06/12/2026 - REGRA DO DONO: trava de lucro a 2.00 USD e alvo estendido a
// 4.00 USD. Vale nos TRES degraus e NAO depende de GrowthStopMinBancaUsd: a
// banca pequena continua a entrar SEM stop (nada sobe antes do gatilho), mas a
// vencedora que chega aos 2.00 USD passa a ter 0.50 USD garantidos e alvo de
// 4.00 USD. Desligada, o comportamento e exactamente o de antes.
bool GrowthLockProfitActive()
{
   return(EnableGrowthPolicy && GrowthLockProfitEnabled &&
          GrowthLockProfitTriggerUsd > 0.0);
}

bool GrowthProtectStopEnabled()
{
   if(!GrowthStopGoverned())
      return(true);

   // v1.2.222 (23/11/2026) - D-224: o dono so quer protecao ACIMA de 100 USD
   // de banca. Abaixo disso a banca e de CRESCIMENTO e nada sobe o stop.
   if(GrowthTier() == GROWTH_TIER_SMALL)
      return(false);

   if(GrowthBalance() + 1e-9 < GrowthStopMinBancaUsd)
      return(false);

   return(true);
}

double GrowthTierArmUsd()
{
   if(!GrowthStopGoverned())
      return(0.0);

   return(GrowthStopArmUsd);
}

double GrowthTierLockUsd()
{
   if(!GrowthStopGoverned())
      return(0.0);

   return(GrowthStopLockUsd);
}

// Alvo em dinheiro MINIMO que a protecao exige (0 = sem protecao).
//
// P-223-B: com o alvo do degrau (0.60-1.50 USD) a posicao fecha MUITO antes
// dos 5.00 USD que armam o stop, portanto o stop da banca media existia no
// codigo e nunca chegava a ser armado. Este numero e o primeiro valor em que
// o braco ja armou e o fecho ainda tem margem para viver: braco + garantia
// (5.00 + 0.50 = 5.50 USD com os valores do dono).
double GrowthStopTargetUsd()
{
   if(!GrowthStopGoverned())
      return(0.0);

   if(!GrowthProtectStopEnabled())
      return(0.0);

   double braco = GrowthStopArmUsd;

   if(braco <= 0.0)
      return(0.0);

   double garantia = (GrowthStopLockUsd > 0.0 ? GrowthStopLockUsd : 0.0);

   return(braco + garantia);
}

#endif // XAI_GROWTH_POLICY_MQH
