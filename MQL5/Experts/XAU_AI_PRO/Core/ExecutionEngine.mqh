// XAU_AI_PRO v1.2.52
#ifndef EXECUTIONENGINE_MQH
#define EXECUTIONENGINE_MQH

#include "../Core/Config.mqh"
#include "../Core/EdgeGate.mqh"      // v1.2.340 (R2): portao de expectancia medida
#include "../Core/EdgeStamp.mqh"     // v1.2.341 (R1b): risco carimbado na entrada
#include "../Core/StateMachine.mqh"   // v1.4.0 (Etapa 4): StateSet/STATE_*
#include "../Core/OrderManager.mqh"
#include "../Core/RiskEngine.mqh"
#include "../Core/RiskCenter.mqh"       // ETAPA 15.5: gate unificado de risco
#include "../Core/KillSwitch.mqh"         // v1.2.297 (P1.3790): interruptor na ENTRADA
#include "../Core/PositionManager.mqh"
#include "../Core/TradeController.mqh"
#include "../Core/SymbolValidator.mqh"
#include "../Management/DailyRisk.mqh"
#include "../Management/PortfolioManager.mqh"
#include "../AI/AIEngine.mqh"
#include "../Enterprise/SmartExecution.mqh"
#include "../Enterprise/SimulationEngine.mqh"
#include "../Filters/NewsFilter.mqh"        // OPERAR NOTICIA (29/10/2026)
#include "../Filters/MarketScenario.mqh"   // v1.2.21: cenario global
#include "../Filters/GlobalScenario.mqh"    // v1.2.22: classe de ativo + sessao GMT + correlacao
#include "../Filters/CostGate.mqh"          // v1.2.25: custo (spread+comissao) vs alvo em US$
#include "../Filters/MarketIntelligence.mqh" // v1.3: ajuste de lote por inteligencia de mercado
#include "../Indicators/MarketPulse.mqh"     // VOLUME + VELOCIDADE (29/10/2026)
#include "../Enterprise/Telemetry.mqh"   // ETAPA 15.6.3: contadores reais
#include "../Monitoring/EventEmitter.mqh" // ETAPA 15.6.1/15.6.2: event stream (canonico)

//==================================================
// PONTUACAO DA IA LIGADA AO TRADE (P1.3831, 12/12/2026)
//==================================================
// MEDIDO em 12/12/2026 na conta demo 1302510369 (XMGlobal-MT5 6), build
// v1.2.327: as tres linhas de MQL5\Files\XAU_AI_PRO.db diziam
// "AIScore=0.0000" em operacoes que o proprio EA autorizou com
// AIAuthorityMinScore=70.0 e com [SCORE] TOTAL_0_100=85.96 no mesmo ciclo.
// A causa nao era a IA: XAU_AI_PRO.mq5 declara AIScore/AIConfidence a 0.0
// e NUNCA os escreve (2 declaracoes e 10 pontos de leitura, ZERO atribuicoes em todo
// o projecto), enquanto o par VIVO AI_Score/AI_Confidence existe em
// AI\AIConnector.mqh e e escrito em cada previsao. Os dois nomes existiam,
// os consumidores estavam ligados, e o preenchimento nao vinha da origem -
// a mesma familia do P1.3823 (rec.sl/rec.tp), do P1.3825 (rec.time) e do
// P1.3826 (espera pela base).
//
// A ponte e feita na ENTRADA e lida no FECHO, de proposito: ler AI_Score no
// fecho gravaria a leitura do instante da SAIDA, isto e, contaminaria a
// amostra com informacao posterior ao trade. O numero que interessa a quem
// avalia a IA e aquele que decidiu ESTA entrada.
//
// LIMITE DECLARADO: a chave e por SIMBOLO, logo duas posicoes abertas no
// mesmo simbolo partilham o ULTIMO valor publicado. Uma posicao cuja
// abertura aconteceu antes deste build, ou que foi aberta por outro
// programa, le 0.0000 - e nesse caso o zero e a verdade, porque nao ha
// pontuacao publicada para ela.
#define XAI_AI_SENT_PREFIXO   "XAI_PRO_AISENT_"
#define XAI_AI_CONF_PREFIXO   "XAI_PRO_AICONF_"

void PublicarPontuacaoIA(const string symbol)
{
   if(symbol == "")
      return;

   GlobalVariableSet(XAI_AI_SENT_PREFIXO + symbol, AI_Score);
   GlobalVariableSet(XAI_AI_CONF_PREFIXO + symbol, AI_Confidence);
}

void LerPontuacaoIA(const string symbol, double &score, double &conf)
{
   score = 0.0;
   conf  = 0.0;

   if(symbol == "")
      return;

   string chaveScore = XAI_AI_SENT_PREFIXO + symbol;
   string chaveConf  = XAI_AI_CONF_PREFIXO + symbol;

   if(GlobalVariableCheck(chaveScore))
      score = GlobalVariableGet(chaveScore);

   if(GlobalVariableCheck(chaveConf))
      conf = GlobalVariableGet(chaveConf);
}

//==================================================
// EXECUTION ENGINE
//==================================================

// P1.3640 (13/11/2026, FONTE - binario NAO recompilado durante a janela de 30 dias)
// O MOTIVO da recusa de lote passou a viajar numa variavel de modulo. Antes,
// o motivo so existia no texto das linhas [ENVELOPE]/[RISK], que o DiagGate
// abafa a 1x/hora; a linha de eco do ExecuteTrade imprimia "motivo acima" a
// apontar para uma linha que o operador ja nao ve - e repetia-se em cada tick.
// MEDIDO no journal de 13/11/2026: 670 linhas "EXECUTION: LOTE INVALIDO |
// GBPUSD | motivo acima (risco/escala)" entre 18:10:40 e 18:46:36, com a causa
// real (envelope sem sobra: sobra=1.33 USD contra 3.00 USD do lote minimo)
// impressa UMA vez. Nenhuma regra de risco, lote ou execucao e tocada: muda
// apenas o que se escreve, e a chave do portao e um desfecho pequeno e estavel
// (regra do P1.34).
string g_motivoRecusaLote = "NAO_CLASSIFICADO";

//==================================================
// NOTA DE CONVICCAO DO SINAL (29/10/2026)
//==================================================
// UMA nota (0..4) governa LOTE e ALVO. Ela junta as duas condicoes pedidas:
// "acima da metade de confianca" (GetAIConfidence) e "tendencia clara" (ADX).
// ADX indisponivel devolve -1 no warm-up e NAO sobe a nota: "nao sei" nunca
// e "tendencia clara".
int ConvictionGrade(double conf, double adx)
{
   if(conf >= DynConfElite  && adx >= DynADXStrong) return(4);
   if(conf >= DynConfStrong && adx >= DynADXStrong) return(3);
   if(conf >= DynConfClear  && adx >= DynADXClear)  return(2);
   if(conf >= DynConfBase)                          return(1);
   return(0);
}

string ConvictionGradeName(int grade)
{
   if(grade >= 4) return("ELITE");
   if(grade == 3) return("FORTE");
   if(grade == 2) return("CLARA");
   if(grade == 1) return("BASE");
   return("FRACA");
}

double LotFactorForGrade(int grade)
{
   if(!EnableDynamicLot)
      return(1.0);

   if(grade >= 4) return(DynLotFactorElite);
   if(grade == 3) return(DynLotFactorStrong);
   if(grade == 2) return(DynLotFactorClear);
   if(grade == 1) return(DynLotFactorBase);
   return(DynLotFactorMin);
}

double TargetFactorForGrade(int grade)
{
   if(!EnableAdaptiveTargets)
      return(RewardRatio);

   if(grade >= 4) return(DynTPFactorElite);
   if(grade == 3) return(DynTPFactorStrong);
   if(grade == 2) return(DynTPFactorClear);
   if(grade == 1) return(DynTPFactorBase);
   return(DynTPFactorMin);
}

//==================================================
// 1R REAL DA ENTRADA SEM STOP (P1.3507 - v1.2.190)
//==================================================
// Quando `EnableStoplessEntry` esta ligado a ordem sai SEM stop e a perda
// maxima real da posicao e a distancia de emergencia que o vigia
// `CheckStoplessEmergency` usa para a fechar. Ate a v1.2.189 o teto de
// `MaxRiskPerTradeUsd` media o risco com `NoiseDistancePointsForRisk()`, que
// e a distancia de ARMADURA (~0,8 ATR) e nao a de emergencia (1,5 x 1R).
// Resultado medido em 09/11/2026: 0,06 lote XAUUSD sem SL, ~2000 pontos ate
// 4076,21 = -119,40 USD, contra um teto de 8,00 USD por operacao e 60,00 USD
// por dia. O cap nunca disparava porque o 1R usado era pequeno de mais.
//
// A formula e a mesma de `StoplessEmergencyDistance()` (PositionManager.mqh),
// para que o risco MEDIDO pelo cap e o risco FECHADO pelo vigia sejam o mesmo
// numero. A conta e refeita aqui de proposito: este ficheiro e incluido antes
// de PositionManager.mqh no XAU_AI_PRO.mq5, e depender dessa ordem tornaria o
// cap refem de um #include.
double StoplessRiskDistancePoints(string symbol)
{
   if(symbol == "")
      return(0.0);

   double point = SymbolInfoDouble(symbol, SYMBOL_POINT);

   if(point <= 0.0)
      return(0.0);

   if(StoplessEmergencyPoints > 0)
      return((double)StoplessEmergencyPoints);

   double mult = RealGuardStoplessEmergencyRMult();

   if(mult <= 0.0)
      return(0.0);

   double atr  = GetATR(symbol);
   double umR  = ((atr > 0.0) ? (atr * StoplessArmATRMult / point) : 0.0);
   double piso = (double)StoplessArmMinPoints;

   if(umR < piso)
      umR = piso;

   return(umR * mult);
}

//==================================================
// LIMITE EFECTIVO DO VIGIA SEM STOP (P1.3851 - v1.2.334)
//==================================================
// O portao `SpreadVsEmergencyRMaxPct` comparava o spread com
// `StoplessRiskDistancePoints()`, que e o 1R ANTES do tecto e ainda
// multiplicado pelo multiplicador de emergencia. O VIGIA aplica outro
// numero: `StoplessEmergencyDistance()` dividido por esse multiplicador
// (o 1R base) e depois cortado pelo tecto de risco do lote final
// (`StoplessCapPointsForVolume`). MEDIDO em 13/12/2026 (P1.3849/P1.3850):
// 718 pts no portao, 478 pts anunciados, 282 pts aplicados - o spread de
// 300 pts passou o portao por 59 pts de margem que nao existia.
// Esta funcao devolve EXACTAMENTE o numero que o VIGIA aplica, para o
// portao julgar a distancia que FECHA a posicao e nao a que a dimensiona.
// Nao mexe em tecto, lote, alvo, SL nem no VIGIA: muda apenas o numero lido.
double StoplessEffectiveLimitPoints(string symbol, double volume)
{
   if(symbol == "")
      return(0.0);

   double point = SymbolInfoDouble(symbol, SYMBOL_POINT);

   if(point <= 0.0 || volume <= 0.0)
      return(0.0);

   // Mesmo 1R do vigia: a distancia de emergencia SEM o multiplicador.
   double base = StoplessRiskDistancePoints(symbol);

   if(EnableStoplessEntry)
   {
      double mult = RealGuardStoplessEmergencyRMult();

      if(mult > 1.0)
         base /= mult;
   }

   double tecto = StoplessCapPointsForVolume(symbol, point, volume);

   if(tecto > 0.0 && (base <= 0.0 || tecto < base))
      return(tecto);

   return(base);
}

// 1R usado pelo teto de risco: a distancia de emergencia quando a entrada
// nao leva stop, o SL real quando leva, e a distancia de armadura como
// ultimo recurso (nunca 0, para o teto nao desaparecer).
double RiskDistancePointsForCap(string symbol, int slRefPoints)
{
   if(EnableStoplessEntry)
   {
      double stoplessR = StoplessRiskDistancePoints(symbol);

      if(stoplessR > 0.0)
         return(stoplessR);
   }
   else if(slRefPoints > 0)
      return((double)slRefPoints);

   return(NoiseDistancePointsForRisk(symbol));
}

//==================================================
// LOTE DINAMICO (29/10/2026) - NAO existe lote fixo
//==================================================
// O lote e o MENOR entre:
//   (a) o lote de referencia (risco permitido para a distancia StopLossPoints)
//       multiplicado pela faixa de conviccao / forca da tendencia;
//   (b) o teto por operacao MaxRiskPerTradePercentCap do saldo.
// Devolve 0 quando nao ha lote valido: quem chama recusa a entrada.
double CalculateDynamicLot(
   string symbol,
   int    signal,
   int    slRefPoints,
   double slowFactor,
   double &confOut,
   double &adxOut,
   int    &gradeOut
)
{
   confOut  = GetAIConfidence(signal, symbol);
   adxOut   = GetADX(symbol);
   gradeOut = ConvictionGrade(confOut, adxOut);

   // P1.3640: cada chamada comeca sem motivo; quem recusa escreve o seu.
   g_motivoRecusaLote = "NAO_CLASSIFICADO";

   double baseLot = CalculateLotByRiskAuto(symbol, slRefPoints);

   if(baseLot <= 0.0)
   {
      Print("[TRADE] BLOQUEADA | ", symbol,
            " | lote de referencia = 0 | motivo medido: ",
            RiskLotBlockReason(symbol));
      return(0.0);
   }

   double factor = LotFactorForGrade(gradeOut);

   if(slowFactor > 0.0)
      factor *= slowFactor;

   double lot = baseLot * factor;

   //--------------------------------------------------
   // v1.3: AJUSTE DE LOTE POR INTELIGÊNCIA DE MERCADO
   // Reduz o lote quando o mercado tem baixa inteligencia
   // (fora de sessao, proximo de fechamento, evento proximo).
   //--------------------------------------------------
   double intelLotFactor = GetIntelligenceLotFactor();
   if(intelLotFactor < 1.0)
   {
      lot = lot * intelLotFactor;
      Print(
         "[INTEL LOT] ", symbol,
         " | fator=", DoubleToString(intelLotFactor, 2),
         " | lote=", DoubleToString(lot, 3)
      );
   }

   // Teto de risco POR OPERACAO: a faixa de conviccao pode pedir 2x/3x/4x o
   // lote de referencia. Este teto impede que "muita confianca" vire, sozinha,
   // uma aposta que estoura o dia.
   if(MaxRiskPerTradePercentCap > 0.0)
   {
      double balance = AccountInfoDouble(ACCOUNT_BALANCE);
      double perLot  = RiscoEmDinheiroDaOrdem(symbol, 1.0, (double)slRefPoints);

      if(balance > 0.0 && perLot > 0.0)
      {
         // v1.2.219 (23/11/2026): em conta micro o tecto percentual (10% de
         // 4,13 = 0,41 USD) nao paga um lote minimo do broker. O tecto passa a
         // ter como piso MicroAccountRiskCapUsd (3,00 USD desde 25/11/2026), o valor autorizado
         // pelo dono, para o lote minimo caber no orcamento por operacao.
         double capUsd       = balance * MaxRiskPerTradePercentCap / 100.0;
         double pisoMicroCap = MicroAccountRiskFloor();

         if(pisoMicroCap > 0.0 && capUsd < pisoMicroCap)
            capUsd = pisoMicroCap;

         double capLot = capUsd / perLot;

         if(lot > capLot)
         {
            if(AccountLogGatePodeImprimir("lot_cap_" + symbol, 300))
               Print("LOT CAP | ", symbol,
                     " | teto por operacao ", DoubleToString(capUsd, 2), " USD (", DoubleToString(MaxRiskPerTradePercentCap, 2),
                     "% = ", DoubleToString(capLot, 3),
                     " lotes | faixa pedia ", DoubleToString(lot, 3));
            lot = capLot;
         }
      }
   }

   //--------------------------------------------------
   // TETO DE RISCO REAL (v1.2.26)
   // O teto percentual acima usa `slRefPoints` (300 pts), mas a escada de
   // saida arma o stop a 1R, que costuma ser MUITO menor. Aqui o lote e
   // capado pela distancia que o stop realmente vai usar. Sem isto, um
   // NZDUSD de 0,60 lotes com stop de 5 pts custou -20,92 USD em 29/10/2026.
   //--------------------------------------------------
   // v1.2.219 (23/11/2026): tecto efectivo por operacao ANTES do arredondamento
   // por step. Em conta micro vale MicroAccountRiskCapUsd (3,00 desde 25/11/2026).
   double capRealUsd = RiskCapPerTradeUsd();

   if(capRealUsd > 0.0)
   {
      double oneRPoints = RiskDistancePointsForCap(symbol, slRefPoints);

      if(oneRPoints > 0.0)
      {
         double perLotReal = RiscoEmDinheiroDaOrdem(symbol, 1.0, oneRPoints);

         if(perLotReal > 0.0)
         {
            double capReal = capRealUsd / perLotReal;

            if(lot > capReal)
            {
               // v1.2.57 (P1.34): esta linha nao tinha portao nenhum. MEDIDO:
               // 2 233 linhas no journal do backtest. O cap (lot = capReal)
               // acontece SEMPRE; so o texto passa a sair 1x/hora.
               if(DiagGateAllow(symbol, "LOT_CAP", "REAL", 3600))
               PrintFormat("LOT CAP REAL | %s | 1R=%.0f pts | perda no stop com %.3f lotes = %.2f USD > teto %.2f | lote -> %.3f",
                           symbol, oneRPoints, lot, lot * perLotReal, capRealUsd, capReal);
               lot = capReal;
            }
         }
      }
   }

   double step   = SymbolInfoDouble(symbol, SYMBOL_VOLUME_STEP);
   double minLot = SymbolInfoDouble(symbol, SYMBOL_VOLUME_MIN);
   double maxLot = SymbolInfoDouble(symbol, SYMBOL_VOLUME_MAX);

   if(step <= 0.0)
      step = minLot;

   if(step > 0.0)
      lot = MathFloor(lot / step + 1e-8) * step;

   if(maxLot > 0.0 && lot > maxLot)
      lot = maxLot;

   //==================================================
   // TECTO DE LOTE DO DEGRAU DE CRESCIMENTO (v1.2.215 - 23/11/2026)
   //==================================================
   // O lote nunca cresce mais depressa do que o degrau da banca permite:
   // 0.01 abaixo de 50 USD, 0.02 dos 50 aos 200 USD. Esta camada SO reduz -
   // nunca aumenta lote, nunca mexe em risco nem em stops.
   double tetoDegrau = GrowthLotCeiling(symbol);

   if(tetoDegrau > 0.0 && lot > tetoDegrau + 1e-8)
   {
      if(DiagGateAllow(symbol, "GROWTH_LOT", DoubleToString(tetoDegrau, 3), 3600))
         PrintFormat("[GROWTH] lote limitado pelo degrau | %s | %.3f -> %.3f | banca %s (%.2f USD) | alvo %.2f USD",
                     symbol, lot, tetoDegrau, GrowthTierName(GrowthTier()),
                     GrowthBalance(), GrowthEffectiveTargetUsd());

      lot = tetoDegrau;
   }

   if(lot < minLot - 1e-8)
   {
      if(!AllowMinLotOverride)
      {
         g_motivoRecusaLote = "LOT_MIN_SEM_OVERRIDE";
         Print("EXECUTION BLOCK | LOT MIN | ", symbol,
               " | Lot=", DoubleToString(lot, 3),
               " | Min=", DoubleToString(minLot, 3));
         return(0.0);
      }

      // v1.2.57 (P1.34): o desfecho era lot|minLot e ambos variam por
      // candidato, o que anulava o portao. MEDIDO: 147 241 linhas desta
      // mensagem no journal do backtest. Desfecho estavel "FORCA_MIN".
      //
      // 30/11/2026: o texto era FIXO - "Risco real excede o configurado" - e
      // passou a MENTIR quando o risco por trade subiu de 1,00 para 7,00 USD:
      // MEDIDO no journal das 20:59, 'FORCA LOTE MINIMO | EURUSD | Lot=0.000
      // | Min=0.010 | Risco real excede o configurado', quando o lote minimo
      // de um MAJOR custa ~3,00 USD, isto e, METADE do configurado. O aviso
      // agora compara os dois valores: so chama WARNING quando o risco do
      // lote minimo realmente passa do teto disponivel; caso contrario publica
      // linha informativa com os dois numeros. Nenhum limite, lote, alvo, stop,
      // spread, preco ou parametro de risco foi alterado - muda o texto e a
      // comparacao que decide qual dos dois textos sai.
      double riscoMinUsd  = RiscoEmDinheiroDaOrdem(symbol, minLot, (double)slRefPoints);
      double riscoTetoUsd = RiscoPorTradeUsd();

      if(riscoTetoUsd <= 0.0)
         riscoTetoUsd = RiskCapPerTradeUsd();

      if(DiagGateAllow(symbol, "LOT_MIN", "FORCA_MIN", 3600))
      {
         if(riscoTetoUsd > 0.0 && riscoMinUsd > riscoTetoUsd)
            Print("EXECUTION WARNING | FORCA LOTE MINIMO | ", symbol,
                  " | Lot=", DoubleToString(lot, 3),
                  " | Min=", DoubleToString(minLot, 3),
                  " | risco do minimo ", DoubleToString(riscoMinUsd, 2),
                  " USD > teto ", DoubleToString(riscoTetoUsd, 2),
                  " USD (excede o configurado)");
         else
            Print("EXECUTION: LOTE MINIMO | ", symbol,
                  " | Lot=", DoubleToString(lot, 3),
                  " | Min=", DoubleToString(minLot, 3),
                  " | risco do minimo ", DoubleToString(riscoMinUsd, 2),
                  " USD <= teto ", DoubleToString(riscoTetoUsd, 2),
                  " USD (dentro do configurado)");
      }
      lot = minLot;
   }

    //==================================================
   //==================================================
   // ALVO MINIMO VIAVEL (v1.2.215 - 23/11/2026)
   //==================================================
   // Se o alvo em dinheiro do degrau nao cobre o custo do spread neste lote,
   // a operacao nao tem como "bater no minimo" pedido pelo dono - recusa com
   // motivo proprio em vez de abrir um trade que nasce devendo o spread.
   if(EnableGrowthPolicy && !GrowthRaiseTargetToViable && !GrowthTargetFeasible(symbol, lot))
   {
      g_motivoRecusaLote = "GROWTH_TARGET_BELOW_COST";

      if(DiagGateAllow(symbol, "GROWTH_COST", "BLOCK", 3600))
         PrintFormat("[GROWTH] BLOCK | %s | alvo %.2f USD < minimo viavel %.2f USD | custo do spread %.2f USD em %.3f lote",
                     symbol, GrowthEffectiveTargetUsd(), GrowthMinViableTargetUsd(symbol, lot),
                     GrowthCostUsd(symbol, lot), lot);

      return(0.0);
   }

   // v1.2.239 (24/11/2026) - P1.3670: o gate acima recusava TODAS as entradas
   // na banca pequena (medido no backtest: 0 ordens em 240 visitas, alvo 0.70
   // USD contra minimo viavel 2.00-2.70 USD). Com GrowthRaiseTargetToViable o
   // alvo do degrau SOBE ate ao minimo viavel e a entrada segue; o alvo novo e
   // o mesmo que MoneyLadder usa como piso do fecho em dinheiro, portanto a
   // operacao so fecha depois de pagar o spread e sobrar.
   if(EnableGrowthPolicy && GrowthRaiseTargetToViable)
   {
      double alvoDegrau  = GrowthEffectiveTargetUsd();
      double alvoViavel  = GrowthViableTargetUsd(symbol, lot);

      if(alvoViavel > alvoDegrau + 1e-9 &&
         DiagGateAllow(symbol, "GROWTH_COST_RAISE", DoubleToString(alvoViavel, 2), 3600))
         PrintFormat("[GROWTH] ALVO AJUSTADO | %s | alvo %.2f -> %.2f USD (minimo viavel) | custo do spread %.2f USD em %.3f lote",
                     symbol, alvoDegrau, alvoViavel, GrowthCostUsd(symbol, lot), lot);
   }

    // ENVELOPE DE RISCO - a decisao que faltava
    //==================================================
    // MEDIDO no journal de 05:42:19 (GBPUSD): ordem enviada 0.84 lote =
    // 252.00 USD contra um envelope de 63.57 USD (0,50% x 12.713,23). O
    // bloco acima protege o risco por operacao, mas o envelope de risco
    // aberto nao chegou a entrar no CALCULO do lote. Este bloco reduz o
    // lote ate caber no envelope real.
    //
    // `RiscoPorTradeUsd()` devolve
    //   - o risco-percent-por-trade configurado (ex.: 0,50% do saldo) se
    //     nao houver posicoes com risco aberto; ou
    //   - o que SOBRA no envelope, se as abertas ja comprometerem parte dele.
    // Se devolver 0,0, o envelope esta CHEIO e o lote vai a 0 (recusa).
    // Se ValorPorPontoUSD devolver 0,0, e fail-closed: bloqueia a entrada.
    if(MaxTotalRiskPercent > 0.0)
    {
       double riscoDisponivel = RiscoPorTradeUsd();
       double valorPorPonto   = ValorPorPontoUSD(symbol);
       double stopPoints      = (double)slRefPoints;

       // FAIL-CLOSED: nao sei o valor do ponto -> nunca deixar passar.
       if(valorPorPonto <= 0.0)
       {
          g_motivoRecusaLote = "ENVELOPE_VPP_DESCONHECIDO";
          if(DiagGateAllow(symbol, "ENVELOPE", "REFUSE_VPP", 3600))
             Print("EXECUTION BLOCK | ENVELOPE | ", symbol,
                   " | ValorPorPonto desconhecido | bloqueio de entrada");
          return(0.0);
       }

       if(stopPoints > 0.0 && riscoDisponivel <= 0.0)
       {
          // Envelope cheio: recusa sem duplicar o log de ExecuteTrade:847.
          g_motivoRecusaLote = "ENVELOPE_CHEIO";
          if(DiagGateAllow(symbol, "ENVELOPE", "FULL", 3600))
             Print("EXECUTION BLOCK | ENVELOPE DE RISCO ABERTO CHEIO | ", symbol,
                   " | aberto=", DoubleToString(RiscoAbertoUSD(), 2),
                   " | teto=", DoubleToString(MaxTotalRiskPercent, 2), "%");
          return(0.0);
       }

       if(stopPoints > 0.0 && riscoDisponivel > 0.0)
       {
          double riscoEsteLote = valorPorPonto * stopPoints * lot;

          if(riscoEsteLote > riscoDisponivel && riscoEsteLote > 0.0)
          {
             double fator = riscoDisponivel / riscoEsteLote;

             if(fator > 0.0)
             {
                double novoEnvLot = lot * fator;

                if(step > 0.0)
                   novoEnvLot = MathFloor(novoEnvLot / step + 1e-8) * step;

                if(novoEnvLot >= minLot - 1e-8 && novoEnvLot > 0.0)
                {
                   if(DiagGateAllow(symbol, "ENVELOPE", "REDUCED", 3600))
                      PrintFormat("[ENVELOPE] teto por sobra | %s | lote %.3f -> %.3f | risco %.2f -> %.2f USD | sobra %.2f USD",
                                  symbol, lot, novoEnvLot, riscoEsteLote,
                                  novoEnvLot * valorPorPonto * stopPoints, riscoDisponivel);
                   lot = novoEnvLot;
                }
                else
                {
                   g_motivoRecusaLote = "ENVELOPE_SEM_SOBRA_MIN_LOT";
                   if(DiagGateAllow(symbol, "ENVELOPE", "NO_ROOM", 3600))
                      PrintFormat("[ENVELOPE] envelope sem sobra para lote minimo | %s | lote %.3f derivado=%.3f | sobra=%.2f USD",
                                  symbol, lot, novoEnvLot, riscoDisponivel);
                   return(0.0);
                }
             }
          }
       }
    }

   // v1.2.57 (P1.34): o desfecho era ConvictionGradeName+lot, e o lote muda a
   // cada candidato - logo o portao nunca via repeticao. MEDIDO no journal do
   // backtest (5 077 002 linhas): 177 619 linhas desta mensagem, o maior
   // emissor unico que sobrou. O desfecho passou a ser a GRADE (conjunto
   // pequeno e estavel) e os numeros continuam a sair no texto.
   if(DiagGateAllow(symbol, "LOTE_DIN",
            ConvictionGradeName(gradeOut), 14400))
   Print("EXECUTION: LOTE DINAMICO | ", symbol,
         " | Conviccao=", ConvictionGradeName(gradeOut),
         " | Conf=", DoubleToString(confOut, 1),
         " | ADX=", DoubleToString(adxOut, 1),
         " | Fator=", DoubleToString(factor, 2),
         " | Base=", DoubleToString(baseLot, 3),
         " | Final=", DoubleToString(lot, 3));

   return(lot);
}

input double MinRewardRatio          = 0.55;  // piso de RR por operacao (era 0.0 = sem piso)
input double EffectiveRiskWarnFactor = 1.5;
// v1.2.269 (07/12/2026): 1R do vigia sem stop vs custo de entrar.
// 0 = desliga. Ver a nota completa em ExecuteTrade (bloco SEM STOP).
input double SpreadVsEmergencyRMaxPct = 50.0;  // spread maximo em % do stop do vigia sem stop

// v1.2.360 (26/12/2026) - PISO DE SL EM MULTIPLOS DO SPREAD.
// O guarda R10 recusava so quando o spread corrente era MAIOR OU IGUAL ao SL,
// isto e um piso de 1,00x. MEDIDO em 26/12/2026 na conta 1302510369: BTCUSD
// com spread de 30.00 USD (3000 pontos, lido do terminal) e SL de 3200 a 3600
// pontos dava 1,07x a 1,20x - o stop ficava dentro do ruido bid/ask e o preco
// nem precisava de ir contra: a oscilacao normal do spread fechava a posicao.
// Os oito trades desse cluster (19 e 20/12) fecharam TODOS em stop.
// Default 2.0: o SL precisa de valer o dobro do spread para a entrada existir.
// 1.0 devolve exactamente o comportamento anterior, sem recompilar nada.
input double MinSlSpreadMultiplier = 2.0;  // piso do SL em multiplos do spread (1.0 = so o guarda R10)

bool ExecuteTrade(string symbol,int signal)
{
   if(symbol=="")
      return false;

   if(signal==0)
      return false;

   // v1.2.297 (09/12/2026) - P1.3790: O KILL SWITCH NAO GUARDAVA ESTE PONTO.
   // O corte do interruptor estava so no OnTick (XAU_AI_PRO.mq5) e o CopilotHub
   // chama ExecuteTrade() DIRECTAMENTE, fora do OnTick: com o interruptor armado
   // (medido 09/12/2026 as 10:52: drawdown 28.42% >= 24.00%) uma ordem BUY/SELL
   // remota PODIA abrir posicao. Este teste SO trava a ENTRADA - nunca abre
   // exposicao nem mexe em lote, alvo, spread, preco ou SL; a gestao das
   // posicoes ja abertas continua a correr no OnTick, porque esta guarda vive
   // na entrada e nao na gestao.
   if(CKillSwitch::Ativo())
     {
      if(DiagGateAllow(symbol, "KILLSWITCH", "ENTRADA_RECUSADA", 600))
         Print("[RISK] KILL SWITCH ATIVO | ", symbol,
               " | entrada recusada na origem | nenhuma ordem enviada",
               " | a gestao das posicoes abertas continua");

      EventTradeRejected(symbol, "kill switch ativo", "KILL_SWITCH_ACTIVE");
      return false;
     }

   // v1.2.270 (07/12/2026) - OPERAR SO BTCUSD (decisao do dono).
   // Aqui, e nao no scanner: e este o ponto por onde passam TODOS os
   // caminhos que podem enviar ordem - scan interno, CopilotHub (BUY,
   // SELL, AI_ENTRY) e qualquer grafico reaproveitado noutro simbolo.
   // Ver TradeSymbolAllowlist em Core/Config.mqh.
   if(!SymbolAllowedToTrade(symbol))
   {
      if(DiagGateAllow(symbol, "ALLOWLIST", "RECUSADO", 3600))
         PrintFormat("[RISK] SIMBOLO FORA DA LISTA | %s | permitidos=%s | nenhuma ordem enviada",
                     symbol, TradeSymbolAllowlist);

      EventTradeRejected(symbol, "simbolo fora da lista de operacao",
                         "SYMBOL_NOT_ALLOWED");
      return false;
   }

   //------------------------------------------------
   // CONTA REAL - NENHUMA ENTRADA NOVA (10/11/2026)
   //------------------------------------------------
   // O guarda de conta real apertava lote e exposicao sem stop, mas nao
   // recusava abrir: medido em 10/11/2026, com o EA anexado por engano a uma
   // conta REAL de 15 USD, as 17 linhas [PERM] diziam "PODE NEGOCIAR" e nada
   // travava a entrada. Este teste e o bit que faltava.
   //
   // Fica na ENTRADA e nao no OnTick de proposito: no OnTick pararia tambem
   // trailing, breakeven, alvos e fecho, deixando posicoes vivas sem vigia.
   if(RealGuardAccountBlocked())
     {
      static datetime g_lastRealBlockPrint = 0;
      datetime agoraRealBlock = TimeLocal();
      if(agoraRealBlock - g_lastRealBlockPrint >= 300)
        {
         Print("[TRADE BLOCK] CONTA REAL BLOQUEADA | BlockRealAccounts=true | login=",
               (long)AccountInfoInteger(ACCOUNT_LOGIN),
               " | entrada recusada; a gestao das posicoes existentes continua");
         EventTradeRejected(symbol, "conta real bloqueada", "BLOCK_REAL_ACCOUNTS");
         g_lastRealBlockPrint = agoraRealBlock;
        }
      return false;
     }

   if(!CanTrade(symbol))
   {
      // P1.3808 (v1.2.315): MEDIDO 09/12/2026 23:00 no ficheiro Data\forward_test_events.csv
      // (45 685 198 bytes, 161 725 linhas): 103 250 TRADE_REJECTED, dos quais
      // POSITION_LIMIT=20 516 a entrar a ~40 linhas/segundo e CAN_TRADE=false=528.
      // O Print ja estava limitado a 1 por 300 s pelo DiagGateAllow, mas o
      // EventTradeRejected ficava FORA do portao e escrevia no CSV em cada tick;
      // como cada escrita toma o LOCK GLOBAL de eventos, o flood agravava a
      // contencao entre as duas charts. O VETO nao muda (return false em cada
      // tick, retry no tick seguinte); so a ESCRITA passa para dentro do portao,
      // publicando quantas tentativas ficaram caladas desde a ultima linha.
      static int s_cantradeSuppressed = 0;
      if(DiagGateAllow(symbol, "CANTRADE_FALSE", "BLOQUEADO", 300))
        {
         Print("EXECUTION FAIL | CanTrade=false | symbol=",symbol,
               " | tentativas recusadas desde a ultima linha=",s_cantradeSuppressed + 1);
         Print("  - LastTradeTime=",LastTradeTime," | Now=",TimeCurrent());
         EventTradeRejected(symbol, "cooldown entre trades", "CAN_TRADE=false");
         s_cantradeSuppressed = 0;
        }
      else
         s_cantradeSuppressed++;
      return false;
   }

   if(!CanOpenPosition(symbol,signal))
   {
      // P1.3808 (v1.2.315): o veto mantem-se em cada tick; a ESCRITA (Print e
      // evento) passa para dentro do DiagGateAllow, 1 linha por 300 s por
      // simbolo, com o numero de tentativas recusadas desde a ultima linha.
      // Este ramo era a maior fonte de ruido do CSV: 20 516 POSITION_LIMIT a
      // ~40 por segundo com as duas vendas manuais do dono abertas no ETHUSD.
      static int s_canopenSuppressed = 0;
      if(DiagGateAllow(symbol, "CANOPEN_FALSE", "BLOQUEADO", 300))
        {
         Print("EXECUTION FAIL | CanOpenPosition=false | symbol=",symbol,
               " | tentativas recusadas desde a ultima linha=",s_canopenSuppressed + 1);
         EventTradeRejected(symbol, "posicao aberta ou limite de posicoes",
                            "POSITION_LIMIT");
         s_canopenSuppressed = 0;
        }
      else
         s_canopenSuppressed++;
      return false;
   }

    // v1.4.0 (Etapa 4): risco verificado
    StateSet(symbol, STATE_RISK_CHECK);

    // Verificar limite diario
    if(!CanTradeToday())
    {
       Print("EXECUTION: Limite diario atingido");
       EventRiskBlock(symbol, "limite diario de trades atingido");
       return false;
    }

    //==================================================
    // RISK CENTER — GATE UNIFICADO (ETAPA 15.5)
    //==================================================
    // RiskCenter.mqh existia mas NAO era chamado no fluxo
    // de execução. As checagens eram feitas de forma
    // espalhada: CanTradeToday() aqui, CSafetyManager::
    // CheckAll() no OnTick, EquityProtection no OnTick.
    //
    // Agora o RiskCenter é o gate ÚNICO e OBRIGATÓRIO
    // para novas entradas. Ele consolida em ordem
    // determinística:
    //   1. DAILY_LOSS      — perda diária vs limite
    //   2. DAILY_DRAWDOWN  — drawdown vs limite
    //   3. MAX_TRADES_PER_DAY — contagem de trades
    //   4. FREE_MARGIN     — margem livre mínima
    //   5. TOTAL_EXPOSURE  — exposição total
    //
    // Fail-closed: se qualquer leitura falhar, bloqueia.
    string riskReason = "";
    if(!RiskAllowEntry(symbol, riskReason))
    {
       Print("EXECUTION: RISK CENTER BLOCK | ", symbol, " | Motivo=", riskReason);
       EventRiskBlock(symbol, "RiskCenter bloqueou: " + riskReason);
       return false;
    }

   //==================================================
   // NOTICIA + REGIME DE MERCADO (29/10/2026)
   //==================================================
   // Noticia deixou de ser apenas bloqueio: NewsTradeAllow devolve os
   // multiplicadores do evento (lote menor, referencia e alvo maiores) ou
   // barra a entrada quando o modo e BLOCK.
   double newsLotFactor = 1.0;
   double newsRiskMult  = 1.0;
   double newsTPMult    = 1.0;
   double newsMinConf   = 0.0;
   string newsReason    = "";
   bool   emNoticia     = false;

   if(!NewsTradeAllow(symbol, newsLotFactor, newsRiskMult, newsTPMult, newsReason))
   {
      Print("[TRADE] BLOQUEADA | ", symbol, " | noticia | ", newsReason);
      EventRiskBlock(symbol, "noticia: " + newsReason);
      return false;
   }

   if(newsReason != "")
   {
      emNoticia   = true;
      // v1.2.98 (03/11/2026) - P1.88: o piso de confianca da noticia nao pode
      // ser MAIOR que o piso normal de entrada (MinAIConfidence). Medido: no
      // journal de 02/11 o EA pedia Conf >= 70 durante a noticia enquanto a
      // propria IA entregava 51-67 de rotina — a noticia desligava o EA mesmo
      // com sinal aprovado no score e no ADV AI. A protecao real do modo
      // noticia e o lote x0.35 e a referencia x1.6, que continuam aplicados.
      newsMinConf = NewsTradeMinConf;
      if(MinAIConfidence > 0.0 && newsMinConf > MinAIConfidence)
         newsMinConf = MinAIConfidence;

      // v1.2.97 (03/11/2026) - P1.86: a mesma noticia reimprimia este bloco a
      // cada ciclo de 6 s por simbolo. Passa a 1x/30 min por simbolo.
      if(DiagGateAllow(symbol, "NEWS_MODE", newsReason, 1800))
      Print("[TRADE] MODO NOTICIA | ", symbol,
            " | ", newsReason,
            " | Lote x", DoubleToString(newsLotFactor, 2),
            " | Referencia x", DoubleToString(newsRiskMult, 2),
            " | Alvo x", DoubleToString(newsTPMult, 2));
   }

   // Distancia de REFERENCIA da entrada: dimensiona o lote, cobra o orcamento
   // do dia e define o alvo. Na noticia ela e alargada porque o evento anda
   // mais que o mercado normal.
   double slBase = (double)StopLossPoints;

   if(newsRiskMult > 1.0 && slBase > 0.0)
      slBase *= newsRiskMult;

   // REGIME DE MERCADO: volume alto + preco correndo = modo rapido.
   double pulseVol = 0.0;
   double pulseVel = 0.0;
   ENUM_PULSE_REGIME pulseRegime = GetMarketPulse(symbol, pulseVol, pulseVel);

   if(pulseRegime != PULSE_NORMAL)
      Print("EXECUTION: REGIME RAPIDO | ", symbol,
            " | Regime=", PulseRegimeName(pulseRegime),
            " | Volume x", DoubleToString(pulseVol, 2),
            " | Velocidade ", DoubleToString(pulseVel, 2), " ATR");

   //==================================================
   // LOTE DINAMICO (29/10/2026) - SEM lote fixo
   //==================================================
   // Meta de lucro do dia: depois de batida, ou para de abrir, ou reduz o
   // lote. O freio olha LucroRealizadoHojeUSD() (deals FECHADOS do EA), nao
   // posicao aberta.
   double slowFactor = 1.0;
   // v1.2.217 (23/11/2026) - DECISAO DO DONO: em cripto a meta diaria de lucro
   // NAO fecha o dia (mercado 24/7). A meta deixa de travar entradas, mas o
   // risco por operacao e o custo minimo do alvo continuam a decidir cada uma.
   double metaDia    = (EnableDailyProfitTarget && !CryptoDailyBrakeOff(symbol))
                       ? DailyTargetEffectiveUsd() : 0.0;

   if(EnableDailyProfitTarget && metaDia > 0.0)
   {
      double lucroHoje = LucroRealizadoHojeUSD();
      double pctMeta   = MathMin(MathMax(DailyProfitSlowPercent, 0.0), 100.0);
      double meta      = metaDia * pctMeta / 100.0;

      if(meta > 0.0 && lucroHoje >= meta)
      {
         if(DailyProfitStopTrading)
         {
            Print("EXECUTION: META DIARIA BATIDA | ", symbol,
                  " | Lucro=", DoubleToString(lucroHoje, 2),
                  " | Meta=", DoubleToString(metaDia, 2),
                  " | novas entradas bloqueadas ate o proximo dia");
            EventRiskBlock(symbol, "meta diaria de lucro batida");
            return false;
         }

         slowFactor = (DailyProfitSlowLotFactor > 0.0) ? DailyProfitSlowLotFactor : 1.0;

         static datetime ultimoAvisoMeta = 0;

         if(TimeCurrent() - ultimoAvisoMeta >= 300)
         {
            ultimoAvisoMeta = TimeCurrent();
            Print("EXECUTION: META DIARIA BATIDA | desacelerando | Lucro=",
                  DoubleToString(lucroHoje, 2),
                  " | Fator de lote=", DoubleToString(slowFactor, 2));
         }
      }
   }

   // Noticia reduz o lote; disparada EXTREMA reduz mais (spike e o pior lugar
   // do dia para tamanho grande).
   slowFactor *= newsLotFactor;

   if(pulseRegime == PULSE_EXTREME && PulseFastLotFactor > 0.0)
      slowFactor *= PulseFastLotFactor;

   // APRENDIZADO (v1.2.14): par/direcao/hora com historico ruim reduz o LOTE.
   // Nunca veta a entrada - o dono pediu "corrigir tudo" sem bloqueios indevidos.
   double learnLot = LearningLotPenalty(symbol, signal)
                   * LearningHourLotPenalty(symbol);

   if(learnLot < 1.0)
   {
      slowFactor *= learnLot;

      // v1.2.52 (P1.29): medido em 31/10/2026 no run actual do backtest:
      // 13 228 linhas desta mensagem (1,07%), sem portao nenhum. A chave do
      // desfecho e o proprio fator de lote - e o valor que reduz o lote e o
      // unico que interessa acompanhar; o resumo do historico muda a cada
      // trade e nao pode servir de chave. slowFactor fica FORA do portao.
      if(DiagGateAllow(symbol, "APRENDIZADO", DoubleToString(learnLot, 2), 14400))
         Print("EXECUTION: APRENDIZADO | ", symbol,
               " | lote x", DoubleToString(learnLot, 2),
               " | ", LearningSymbolSummary(symbol));
   }

   // CENARIO GLOBAL (v1.2.21): o TIPO de mercado define o TAMANHO.
   // Lateral e volatilidade reduzem; tendencia forte mantem. Nunca aumenta
   // (fatores <= 1.0), entao o envelope de risco continua sendo o teto.
   double cenarioLot = ScenarioLotFactor(symbol);
   string cenarioNome = ScenarioToString(MarketScenarioDetect(symbol));

   if(cenarioLot < 1.0)
   {
      slowFactor *= cenarioLot;

      static datetime ultimoAvisoCenario = 0;

      if(TimeCurrent() - ultimoAvisoCenario >= 300)
      {
         ultimoAvisoCenario = TimeCurrent();
         Print("EXECUTION: CENARIO | ", symbol,
               " | ", cenarioNome,
               " | lote x", DoubleToString(cenarioLot, 2),
               " | alvo x", DoubleToString(ScenarioTargetFactor(symbol), 2));
      }
   }
   // SESSAO GLOBAL (v1.2.22): a mesma estrategia nao tem o mesmo tamanho na
   // Asia e no cruzamento Londres/NY. A sessao vem em GMT (nao em hora de
   // servidor) e o efeito e SO no lote - reduzir liquidez nao deve vetar.
   double sessaoLot = SessionLotFactor(symbol);

   if(sessaoLot < 1.0)
   {
      slowFactor *= sessaoLot;

      static datetime ultimoAvisoSessao = 0;

      if(TimeCurrent() - ultimoAvisoSessao >= 300)
      {
         ultimoAvisoSessao = TimeCurrent();
         Print("EXECUTION: SESSAO | ", symbol,
               " | ", SessionBucketToString(SessionBucketNow(symbol)),
               " GMT | classe ", AssetClassToString(AssetClassOf(symbol)),
               " | lote x", DoubleToString(sessaoLot, 2));
      }
   }

   double aiConfidence = 0.0;
   double adxNow       = 0.0;
   int    conviction   = 0;
   int    slRefPts     = (int)MathRound(slBase);
   double lot = CalculateDynamicLot(symbol, signal, slRefPts,
                                    slowFactor, aiConfidence, adxNow, conviction);

   if(lot <= 0.0)
   {
      // P1.3640: motivo vindo da variavel de modulo, e a propria linha de
      // eco passa pelo DiagGate (desfecho = motivo): a primeira ocorrencia
      // de cada motivo sai sempre, a repeticao identica sai no maximo a
      // cada 30 min como prova de vida.
      // P1.3641 (01/12/2026): o evento e o Print passam a partilhar a MESMA
      // decisao do portao. MEDIDO em 01/12/2026 entre 00:18 e 00:50 server: o
      // Print ja era abafado mas o EventTradeRejected nao, portanto o
      // forward_test_events.csv recebia uma linha INVALID_LOT a cada ~26 s por
      // simbolo (USDSGD e depois USDJPY) e a metrica ExecFail contava ticks em
      // vez de estados. A recusa em si NAO mudou: o return false continua a
      // acontecer em TODAS as tentativas; muda so a repeticao identica.
      const bool loteInvalidoVisivel =
         DiagGateAllow(symbol, "LOTE_NULO", g_motivoRecusaLote, 1800);

      if(loteInvalidoVisivel)
      {
         Print("EXECUTION: LOTE INVALIDO | ", symbol,
               " | motivo=", g_motivoRecusaLote,
               " | valores na 1a linha [ENVELOPE]/[RISK] do simbolo");
         EventTradeRejected(symbol, "lote invalido (bloqueio de risco)", "INVALID_LOT");
      }
      return false;
   }

   // v1.2.37 P1.10: REAL GUARD - exposicao SEM stop no mesmo simbolo.
   // A regra do dono e entrar sem stop e armar depois. Numa conta real,
   // varias posicoes nuas ao mesmo tempo multiplicam a exposicao sem limite
   // definido; o guarda limita a quantidade (RealGuardMaxUnarmedPositions,
   // default 1). Em demo/backtest a funcao devolve sempre false.
   if(RealGuardUnarmedExposureBlocked(symbol))
   {
      PrintFormat("[REAL GUARD] ENTRADA BLOQUEADA | %s | posicoes sem stop=%d | limite=%d",
                  symbol, RealGuardCountUnarmedPositions(symbol), RealGuardMaxUnarmedPositionsEffective());

      EventTradeRejected(symbol, "exposicao sem stop acima do limite do guarda real", "REAL_GUARD_UNARMED");
      return false;
   }


   //==================================================
   // TETO DE RISCO REAL COM O LOTE FINAL (v1.2.27 - 30/10/2026)
   //==================================================
   // P0.3: o cap de `MaxRiskPerTradeUsd` da v1.2.26 vive DENTRO de
   // CalculateDynamicLot, ANTES do arredondamento por step e do FORCAR LOTE
   // MINIMO. Duas consequencias medidas em 30/10/2026:
   //   1) nenhuma linha "LOT CAP REAL" apareceu no backtest de 3 meses -
   //      o cap nunca foi provado, apenas existia no codigo;
   //   2) quando o lote cai no minimo do simbolo o risco VOLTA a subir sem
   //      ninguem recalcular nada (era o caso do aviso FORCA LOTE MINIMO).
   // Aqui o risco e medido com o LOTE FINAL e com a distancia que o stop
   // realmente usa: a distancia de EMERGENCIA na entrada sem stop (o que a
   // posicao pode mesmo perder), ou o SL de verdade quando a entrada leva
   // stop. Toda ordem declara o proprio risco em USD ANTES do envio.
   double oneRDist = RiskDistancePointsForCap(symbol, slRefPts);

   //------------------------------------------------
   // P1.3848 (13/12/2026): A ENTRADA QUE NAO CABE NO PROPRIO TECTO
   //------------------------------------------------
   // MEDIDO no forward de 13/12/2026 (conta demo 1302510369, build v1.2.332,
   // ETHUSD M15): 22 posicoes abertas entre 08:38 e 10:40, 22 derrotas,
   // -32.13 USD, cada uma fechada pelo VIGIA em 1-8 s com a marca
   // TECTO risco efectivo e limites EFECTIVOS de 162-202 pts contra um
   // spread de 300 pts. A causa e' aritmetica, nao de mercado: o tecto
   // (RiskCapPerTradeUsd = 3.00 USD) e' gasto PRIMEIRO pela reserva de saida
   // (spread x 1.5) e so o resto sobra para a distancia. Com 0.49 lotes de
   // ETHUSD a reserva vale 2.21 USD dos 3.00 e sobram 0.79 USD = 162 pts,
   // MENOS que o spread: a posicao nasce com -1R e o VIGIA, obedecendo ao
   // tecto, fecha-a ao primeiro tick. O defeito nao esta no VIGIA nem no
   // tecto - esta em ABRIR uma ordem cujo tecto nao paga nem a saida nem a
   // distancia que a propria ordem anunciou como 1R.
   //
   // Regra: o tecto tem de pagar DUAS coisas - o custo de sair a mercado
   // (spread x 1.5) e o 1R que dimensionou o lote (oneRDist). O alvo e' o
   // MAIOR dos dois. Quando o tecto do lote pedido nao chega, o volume desce
   // para o maior que chega; se nem o lote minimo chega, a entrada e'
   // recusada com motivo, em vez de ser aberta para morrer. Nao mexe em
   // RiskCapPerTradeUsd, no tecto do vigia, no VIGIA, no alvo nem no SL:
   // muda QUANTOS lotes entram (para baixo) e quando nao entram de todo.
   if(EnableStoplessEntry && lot > 0.0 && oneRDist > 0.0)
   {
      double pontoT = SymbolInfoDouble(symbol, SYMBOL_POINT);

      if(pontoT <= 0.0)
         pontoT = _Point;

      double askT = SymbolInfoDouble(symbol, SYMBOL_ASK);
      double bidT = SymbolInfoDouble(symbol, SYMBOL_BID);
      double spreadT = ((askT > bidT && bidT > 0.0 && pontoT > 0.0)
                        ? (askT - bidT) / pontoT : 0.0);

      if(spreadT > 0.0)
      {
         double alvoT  = MathMax(spreadT * CAP_TECTO_MIN_SPREAD_MULT, oneRDist);
         double tectoT = StoplessCapPointsForVolume(symbol, pontoT, lot);

         if(tectoT > 0.0 && tectoT < alvoT - 1e-8)
         {
            double lotViavel = VolumeComTectoViavel(symbol, pontoT, lot, alvoT);

            if(lotViavel > 0.0 && lotViavel < lot - 1e-8)
            {
               if(DiagGateAllow(symbol, "TECTO_SPREAD", "REDUZIDO", 300))
                  PrintFormat("[RISCO] LOTE REDUZIDO PELO TECTO | %s | spread=%.0f pts | R=%.0f pts | alvo=%.0f pts | tecto com %.3f lotes=%.0f pts (nao paga) | tecto com %.3f lotes=%.0f pts | teto=%.2f USD",
                              symbol, spreadT, oneRDist, alvoT, lot, tectoT,
                              lotViavel, StoplessCapPointsForVolume(symbol, pontoT, lotViavel),
                              RiskCapPerTradeUsd());

               lot = lotViavel;
            }
            else if(lotViavel <= 0.0)
            {
               if(DiagGateAllow(symbol, "TECTO_SPREAD", "RECUSADA", 300))
                  PrintFormat("[RISCO] ENTRADA RECUSADA | %s | alvo=%.0f pts (R=%.0f, spread=%.0f x %.2f) | tecto com %.3f lotes=%.0f pts e nem o lote minimo %.3f chega | teto=%.2f USD | a posicao nasceria morta",
                              symbol, alvoT, oneRDist, spreadT, CAP_TECTO_MIN_SPREAD_MULT,
                              lot, tectoT, SymbolInfoDouble(symbol, SYMBOL_VOLUME_MIN),
                              RiskCapPerTradeUsd());

               EventTradeRejected(symbol,
                                  "tecto de risco nao paga a saida nem o 1R anunciado",
                                  "CAP_ABAIXO_DO_SPREAD");
               return false;
            }
         }
      }
   }

   // v1.2.219 (23/11/2026): tecto efectivo por operacao com o lote FINAL.
   // Em conta micro vale MicroAccountRiskCapUsd (3,00 desde 25/11/2026) em vez do valor
   // dos inputs, porque 10% de 4,13 USD nao paga sequer o lote minimo.
   double capOperFinal = RiskCapPerTradeUsd();

   // P1.3806 (11/12/2026): O RR E O RISCO PUBLICADOS AQUI SAO MEDIDOS NA
   // DISTANCIA DE REFERENCIA, NAO NUM STOP QUE A ORDEM LEVA.
   // MEDIDO em 11/12/2026 no journal: "[RISK] risco=5.28 USD | 96.1% do
   // teto" e "[RISK] RR da entrada | ... | RR=1.71" sairam para uma ordem
   // que a propria linha seguinte descrevia como "SEM STOP NA ENTRADA".
   // Nenhum dos dois numeros esta errado na aritmetica; os dois estao
   // errados no que AFIRMAM: RR=1.71 so existe se houver stop a 3500 pts e
   // a ordem nao levou stop nenhum. Com EnableStoplessEntry o SL da ordem e
   // zero (slPontos = 0.0 no bloco abaixo), portanto o numero passa a ser
   // publicado como REFERENCIA e nao como risco da ordem.
   bool   semStopNaOrdem = EnableStoplessEntry;
   string seloRisco = (semStopNaOrdem
                       ? " | ATENCAO: a ordem sai SEM SL; R e distancia de REFERENCIA (1R do vigia)"
                       : " | SL da ordem");

   if(capOperFinal > 0.0 && oneRDist > 0.0)
   {
      double perLot1R = RiscoEmDinheiroDaOrdem(symbol, 1.0, oneRDist);

      if(perLot1R > 0.0)
      {
         double riscoFinal = perLot1R * lot;
         string ajuste     = "DENTRO_DO_TETO";

         if(riscoFinal > capOperFinal * 1.02)
         {
            double capLot = capOperFinal / perLot1R;
            double stepL  = SymbolInfoDouble(symbol, SYMBOL_VOLUME_STEP);
            double minL   = SymbolInfoDouble(symbol, SYMBOL_VOLUME_MIN);

            if(stepL <= 0.0)
               stepL = minL;

            if(stepL > 0.0)
               capLot = MathFloor(capLot / stepL + 1e-8) * stepL;

            if(capLot > 0.0 && capLot >= minL - 1e-8)
            {
               PrintFormat("[RISK] TETO REAL APLICADO | %s | lote %.3f -> %.3f | R=%.0f pts | risco %.2f -> %.2f USD | teto %.2f USD",
                           symbol, lot, capLot, oneRDist, riscoFinal,
                           capLot * perLot1R, capOperFinal);

               lot        = capLot;
               riscoFinal = lot * perLot1R;
               ajuste     = "REDUZIDO";
            }
            else
            {
               // Nem o lote MINIMO cabe no teto. Decidir, nao avisar (P1.4).
               if(RealGuardBlockOnMinLot())
               {
                  if(DiagGateAllow(symbol, "MIN_LOT_RISK_CAP", "BLOQUEADO", 3600))
                     PrintFormat("[RISK] MIN_LOT_EXCEEDS_RISK_CAP | %s | lote minimo %.3f | R=%.0f pts | risco %.2f USD > teto %.2f USD | entrada BLOQUEADA",
                              symbol, minL, oneRDist, minL * perLot1R, capOperFinal);

                  EventTradeRejected(symbol,
                                     "risco do lote minimo excede o teto por operacao",
                                     "MIN_LOT_EXCEEDS_RISK_CAP");
                  return false;
               }

               if(DiagGateAllow(symbol, "MIN_LOT_RISK_CAP", "LIBERADO", 3600))
                  PrintFormat("[RISK] MIN_LOT_EXCEEDS_RISK_CAP | %s | lote minimo %.3f | R=%.0f pts | risco %.2f USD > teto %.2f USD | liberado (BlockWhenMinLotExceedsRiskCap=false)",
                           symbol, minL, oneRDist, minL * perLot1R, capOperFinal);

               ajuste = "MIN_LOT_LIBERADO";
            }
         }

         // v1.2.58 (P1.35): o desfecho era ajuste|riscoFinal e o risco muda a
         // cada candidato, por isso o portao nunca via repeticao. MEDIDO no
         // journal do backtest (5 120 234 linhas): 179 619 linhas desta
         // mensagem. O desfecho passou a ser o AJUSTE (estado pequeno e
         // estavel) e o risco continua a sair no texto.
         if(DiagGateAllow(symbol, "RISCO_REAL", ajuste, 14400))
         PrintFormat("[RISK] RISCO REAL DA ORDEM | %s | %s | lote=%.3f | R=%.0f pts | risco=%.2f USD | teto=%.2f USD | %.1f%% do teto | %s",
                     symbol, ajuste, lot, oneRDist, riscoFinal, capOperFinal,
                     (capOperFinal > 0.0 ? 100.0 * riscoFinal / capOperFinal : 0.0),
                     seloRisco);
      }
   }

   // NOTICIA exige conviccao ACIMA DA METADE e tendencia clara: em evento o
   // mercado engana duas vezes (spike e retorno). Sem as duas leituras, o EA
   // fica de fora em vez de adivinhar.
   if(emNoticia && NewsTradeMode != NEWS_TRADE_FULL)
   {
      if(newsMinConf > 0.0 && aiConfidence < newsMinConf)
      {
         Print("[TRADE] BLOQUEADA | ", symbol,
               " | noticia sem conviccao | Conf=", DoubleToString(aiConfidence, 1),
               " < ", DoubleToString(newsMinConf, 1));
         EventTradeRejected(symbol, "noticia sem conviccao minima", "NEWS_CONFIDENCE");
         return false;
      }

      // v1.2.97 (03/11/2026) - P1.86: ADX AUSENTE nao e tendencia fraca.
      // Indicators/ADX.mqh devolve -1.0 como sentinel "sem leitura" e o resto
      // do EA trata esse caso como neutro (fail-open). Este gate era o unico
      // ponto que convertia a AUSENCIA de dado em veto PERMANENTE: medido em
      // 02/11 23:20 (v1.2.93), XAUUSD era rejeitado 3x/minuto com
      // "ADX=-1.0 < 35.0" durante as 5 h que antecederam um evento de calendario.
      // Regra nova: so veta quando existe leitura E ela e fraca.
      double newsADXMin = (NewsTrendMinADX > 0.0 ? NewsTrendMinADX : DynADXClear);
      // v1.2.98 (03/11/2026) - P1.89: NewsTrendMinADX (18.0) substitui o piso
      // de tendencia clara (35.0) neste veto: ouro vive entre ADX 18 e 30.
         if(NewsTradeTrendOnly && adxNow > 0.0 && adxNow < newsADXMin)
         {
         if(DiagGateAllow(symbol, "NEWS_NO_TREND", "FRACO", 1800))
         Print("[TRADE] BLOQUEADA | ", symbol,
               " | noticia sem tendencia clara | ADX=", DoubleToString(adxNow, 1),
               " < ", DoubleToString(newsADXMin, 1));
         EventTradeRejected(symbol, "noticia sem tendencia clara", "NEWS_NO_TREND");
         return false;
      }
   }

   //------------------------------------------------
   // DELEGAR PARA SMART EXECUTION
   //------------------------------------------------

   ExecRequest req;
   req.symbol  = symbol;
   req.volume  = lot;
   req.magic   = MagicNumber;
   req.comment = TradeComment;
   req.sl      = 0.0;   // entrada sem stop: SL e armado depois, no lucro
   req.tp      = 0.0;

   // Calcular preco de entrada
   double point = SymbolInfoDouble(symbol, SYMBOL_POINT);
   if(point <= 0.0)
      point = _Point;

   int digits = (int)SymbolInfoInteger(symbol, SYMBOL_DIGITS);

   //----------------------------------------------
   // Distancias de SL/TP: em DINHEIRO quando pedido, em PONTOS senao
   //----------------------------------------------
   // MEDIDO 08/10/2026 na conta 391773676: `StopLossPoints=300` valia US$ 3,00
   // no GOLD e US$ 3,00 no EURUSD, US$ 20 no USDJPY e US$ 0,03 no BTCUSD.
   // Um numero so, quatro riscos diferentes — e US$ 3,00 contra um orcamento
   // diario de US$ 0,61. Decisao do dono: risco por operacao em DOLARES, com
   // alvo simetrico. A formula mora em `DistanciaPontosParaRiscoUSD`.
   //
   // Se a distancia em dinheiro nao pode ser calculada (falta point ou
   // contrato), cai nos inputs em PONTOS em vez de mandar ordem sem
   // protecao. Zero aqui e "nao sei", e "nao sei" tem saida.
   double slPontos = (double)StopLossPoints;
   double tpPontos = (double)TakeProfitPoints;

   // ALVO VARIAVEL (29/10/2026): multiplo da distancia de referencia pela nota
   // de conviccao. Alvo curto na duvida, longo na certeza.
   if(EnableAdaptiveTargets)
   {
      tpPontos = slBase * TargetFactorForGrade(conviction);

      // v1.2.21: o cenario tambem define a AMPLITUDE do alvo. Em disparada o
      // preco percorre mais (alvo x1.15) e em lateral ele volta (x0.90). O
      // resultado continua limitado por MinTargetPoints/MaxTargetPoints
      // logo abaixo.
      double cenarioAlvo = ScenarioTargetFactor(symbol);

      if(cenarioAlvo > 0.0 && MathAbs(cenarioAlvo - 1.0) > 0.0001)
         tpPontos *= cenarioAlvo;

      // Noticia abre o alvo: o evento entrega mais amplitude que o normal.
      if(newsTPMult > 1.0)
         tpPontos *= newsTPMult;

      // v1.2.243 (25/11/2026) - P1.3674: O ALVO ADAPTATIVO NAO PODE DESCER ABAIXO
      // DO TakeProfitPoints CONFIGURADO.
      // MEDIDO no backtest de 25/11/2026 (GOLD M5, 01-08/10, build v1.2.242):
      // "EXECUTION: SIMULACAO BLOQUEADA | GOLD | Razao=Low probability | Prob=0.40
      // | RR=1.00 | R_sim=300 pts" em 42 de 55 sinais, com TakeProfitPoints=600 e
      // StopLossPoints=300 no .set. A linha acima devolvia 300 pts (= slBase x
      // TargetFactorForGrade), ou seja o alvo ficava do tamanho do stop e um RR
      // nominal de 2.0 chegava a simulacao como 1.0 - esperanca negativa, recusa
      // correcta, funil vazio. O alvo adaptativo continua a mandar quando vale
      // MAIS (regra simetrica ao P1.3672); aqui so deixa de degradar o input.
      // O SL nao e tocado e os pisos/tectos abaixo continuam a mandar.
      if((double)TakeProfitPoints > 0.0 && tpPontos < (double)TakeProfitPoints)
         tpPontos = (double)TakeProfitPoints;

      if(tpPontos < (double)MinTargetPoints)
         tpPontos = (double)MinTargetPoints;

      if(MaxTargetPoints > 0 && tpPontos > (double)MaxTargetPoints)
         tpPontos = (double)MaxTargetPoints;
   }

   // ENVELOPE DE RISCO (29/10/2026): RiscoPorTradeUsd() devolve 0 quando a soma
   // do risco das posicoes abertas ja atingiu MaxTotalRiskPercent. Entrada
   // recusada com motivo, em vez de stop calculado com risco inexistente.
   double riscoTrade = RiscoPorTradeUsd();

   if(riscoTrade <= 0.0)
   {
      Print("[TRADE] BLOQUEADA | ", symbol,
            " | envelope de risco aberto cheio | MaxTotalRiskPercent=",
            DoubleToString(MaxTotalRiskPercent, 2),
            " | aberto=", DoubleToString(RiscoAbertoUSD(), 2),
            " | saldo=", DoubleToString(AccountInfoDouble(ACCOUNT_BALANCE), 2),
            " | teto_usd=", DoubleToString(MaxTotalRiskOpenUsd, 2));
      EventTradeRejected(symbol, "envelope de risco aberto cheio", "RISK_ENVELOPE_FULL");
      return false;
   }

   if(riscoTrade > 0.0)
   {
      // 29/10/2026: o LOTE ja foi dimensionado por CalculateLotByRiskAuto para
      // que ESTA distancia (StopLossPoints) valha RiskPerTradeUsd. Deduzir a
      // distancia de volta do lote (risco/lote) devolvia 5 pontos quando o lote
      // era 0,41 - stop de 0,5 pip, dentro do spread.
      double slUSD = slBase;

      // MEDIDO 23/10/2026: quando a distancia em dinheiro nao podia ser
      // calculada, este bloco caia CALADO para os pontos do input. O risco
      // configurado deixava de valer sem ninguem saber. "Nao sei" tem saida:
      // bloqueia e diz o motivo.
      if(slUSD <= 0.0)
      {
         Print("[TRADE] BLOQUEADA | ", symbol,
               " | risco em US$ configurado mas a distancia em pontos nao pode ser calculada",
               " | tick_value=", DoubleToString(SymbolInfoDouble(symbol, SYMBOL_TRADE_TICK_VALUE), 5),
               " | tick_size=", DoubleToString(SymbolInfoDouble(symbol, SYMBOL_TRADE_TICK_SIZE), 5),
               " | point=", DoubleToString(SymbolInfoDouble(symbol, SYMBOL_POINT), 5));
         EventTradeRejected(symbol, "distancia de risco nao calculavel", "RISK_DISTANCE_UNKNOWN");
         return false;
      }

      slPontos = slUSD;

      // O alvo NAO sai mais de RewardRatio fixo: com EnableAdaptiveTargets
      // ele ja veio calculado pela nota de conviccao, acima.
      if(!EnableAdaptiveTargets)
         tpPontos = slPontos * RewardRatio;

      if(tpPontos <= 0.0)
         tpPontos = 0.0;
   }

   //------------------------------------------------
   // ENTRADA SEM STOP (29/10/2026)
   //------------------------------------------------
   // slRefPontos e a distancia usada para DIMENSIONAR o lote e para cobrar o
   // orcamento do dia. Com EnableStoplessEntry o SL nao vai na ordem: ele e
   // armado depois, quando o preco andar a favor (Management/BreakEven.mqh).
   if(MinRewardRatio>0.0 && slPontos>0.0)
   {
      double alvoMinimo=slPontos*MinRewardRatio;

      if(tpPontos<alvoMinimo)
      {
         // v1.2.51 (P1.27): medido em 31/10/2026 no journal do tester: 58 310
         // linhas desta mensagem num unico run (1,39% do output) e sem portao
         // nenhum. O desfecho e TP|alvo, a mesma forma que o RR_ENTRADA ja
         // usava; enquanto o stop nao muda, o alvo calculado tambem nao.
         // v1.2.58 (P1.35): o desfecho era tp|alvoMinimo, ambos recalculados
         // por candidato (nota de conviccao e cenario), por isso o portao
         // nunca abafava. MEDIDO: 147 612 linhas no journal do backtest.
         // Desfecho estavel "ALVO_MIN"; os pontos continuam no texto.
         if(DiagGateAllow(symbol, "ALVO_RR", "ALVO_MIN", 14400))
            Print("[RISK] alvo elevado para respeitar o RR minimo | ",symbol,
                  " | RR_min=",DoubleToString(MinRewardRatio,2),
                  " | TP=",DoubleToString(tpPontos,0)," -> ",DoubleToString(alvoMinimo,0)," pts");

         tpPontos=alvoMinimo;
   }
   }

   // 07/12/2026 (ALFA): o alvo em dinheiro do degrau deixa de estar preso ao
   // piso de RR. O bloco abaixo vivia dentro de 'if(MinRewardRatio>0.0)' e, com
   // MinRewardRatio=0, nunca corria: o alvo em USD existia no lote e na escada,
   // nunca no TP. Saiu para fora e passa a valer por si.
   // v1.2.241 (25/11/2026) - P1.3672: O TP EM PRECO PASSA A PAGAR O CUSTO E A
   // VALER O ALVO EM DINHEIRO DO DEGRAU.
   // MEDIDO no backtest DELTA_A_GOLD_2D_M1OHLC de 25/11/2026 (GOLD M5, deposito
   // 1000 USD, modelo m1 ohlc, build v1.2.240): [SCANNER] RESUMO visitas=60 |
   // sinais=20 | trades=0 | NoSignal=40 AllowTrade=14 ExecFail=6 e, em cada
   // tentativa aprovada, "EXECUTION: CUSTO BLOQUEADO | GOLD | custo 0.49 US$ =
   // 29.7% do alvo (1.65 US$)". O alvo de 1.65 USD eram 165 pts (TP do cenario
   // contra o piso de RR slPontos*MinRewardRatio), enquanto o spread em 0.010
   // lote custa 0.49 USD e MaxCostPctOfTarget=20 exige alvo >= 5x o custo, ou
   // seja 2.45 USD = 245 pts. O alvo em dinheiro do degrau (GrowthViableTargetUsd
   // = 2.45 USD) nunca chegava ao TP em PRECO: vivia apenas no lote e na escada.
   // Aqui o TP sobe para o MAIOR entre (a) o alvo minimo que paga o custo e (b)
   // o alvo viavel em dinheiro do degrau, ambos convertidos em pontos pelo MESMO
   // lote da ordem. Nunca desce: o TP do cenario continua a mandar quando vale
   // mais, o tecto MaxTargetPoints continua a mandar e o SL nao e tocado.
   if(EnableGrowthPolicy && GrowthRaiseTargetToViable && lot > 0.0)
     {
      double alvoUsdDegrau = GrowthViableTargetUsd(symbol, lot);
      double ptsAlvoUsd    = CostUsdToPoints(symbol, lot, alvoUsdDegrau);
      double ptsCusto      = CostMinViableTargetPoints(symbol, lot);
      double ptsPiso       = MathMax(ptsAlvoUsd, ptsCusto);

      if(ptsCusto > 0.0 && ptsPiso > 0.0)
         ptsPiso += 1.0;

      // v1.2.281 (07/12/2026) - P1.3768: A TRAVA DE LUCRO MANDA ACIMA DO TECTO.
      //
      // MEDIDO em 07/12/2026, conta real 391773676, BTCUSD H1, build v1.2.280:
      // o piso de 4.00 USD (40000 pts em 0.010 lote) era calculado aqui e
      // depois descartado, porque a condicao de subida exigia
      // ptsPiso <= MaxTargetPoints=30000 (valor do grafico). O clamp de cima
      // corre antes, portanto o TP ficava no valor do cenario
      // (20000 pts = 2.00 USD, exactamente o gatilho da trava) e o servidor
      // fechava ao preco do TP antes de a escada reescrever o alvo. Nos tres
      // trades do dia os TP nasceram a 1.01, 2.07 e 2.035 USD, nunca 4.00.
      //
      // Regra: quando o alvo em dinheiro do degrau E a extensao declarada da
      // trava de lucro (GrowthLockProfitExtendUsd), esse piso deixa de ser
      // limitado por MaxTargetPoints. O tecto continua a mandar em todo o
      // resto: TP de cenario, piso de custo, alvo adaptativo e o clamp acima.
      // Nao mexe em lote, SL, distancia de risco nem em regra de entrada.
      double alvoTrava    = GrowthLockProfitExtendUsd;
      bool   alvoVemTrava = (GrowthLockProfitActive() && alvoTrava > 0.0 &&
                             alvoUsdDegrau + 1e-9 >= alvoTrava);

      if(ptsPiso > tpPontos &&
         (alvoVemTrava || MaxTargetPoints <= 0 ||
          ptsPiso <= (double)MaxTargetPoints))
        {
         if(DiagGateAllow(symbol, "TP_COST_FLOOR", DoubleToString(ptsPiso, 0), 14400))
            PrintFormat("[COST] TP ELEVADO | %s | TP %.0f -> %.0f pts | alvo em dinheiro %.2f USD | custo do spread %.2f USD em %.3f lote%s",
                        symbol, tpPontos, ptsPiso, alvoUsdDegrau,
                        CostUsdOfTrade(symbol, lot), lot,
                        ((alvoVemTrava && MaxTargetPoints > 0 &&
                          ptsPiso > (double)MaxTargetPoints)
                         ? " | ACIMA DO TECTO MaxTargetPoints (a trava manda)" : ""));

         tpPontos = ptsPiso;
        }
     }

   double slRefPontos = slPontos;

   if(EnableStoplessEntry)
   {
      slPontos = 0.0;
            // P1.3836 (13/12/2026): ESTE ANUNCIO DEIXA DE SER ABAFADO PELO PORTAO.
      // MEDIDO no journal do forward, 11/12 00:00 a 13/12 00:40 (hora local):
      // 8 linhas "SIMULACAO APROVADA" - que sempre saiu SEM portao - contra
      // apenas 4 linhas "SEM STOP NA ENTRADA" no mesmo par de dias. Ou seja,
      // METADE das entradas sem stop nao deixou rasto nenhum. A causa e a
      // chave do portao: alvo|risco. Dois alvos em dinheiro iguais dentro de
      // 4 h produzem o mesmo desfecho e a segunda entrada e engolida em
      // silencio - exactamente o que o dono nao pode aceitar num EA que abre
      // ordem sem stop. O volume medido e o do proprio caminho (8 em 2 dias),
      // nao o de um tick: esta linha e impressa por DECISAO de envio, no mesmo
      // ponto onde SIMULACAO APROVADA ja saia sem portao. Por isso a guarda
      // sai e a linha passa a sair sempre.
      Print("EXECUTION: SEM STOP NA ENTRADA | ", symbol,
            " | risco de referencia=", DoubleToString(slRefPontos, 0), " pts",
            " | alvo=", DoubleToString(tpPontos, 0), " pts",
            " | SEM SL na ordem: o journal tem de dizer isto em TODA a entrada");

      // v1.2.343 (18/12/2026) - R8: ENTRADA SEM STOP NUM SIMBOLO QUE ESTA
      // INSTANCIA NAO VIGIA PASSA A SER RECUSADA.
      //
      // MEDIDO no journal do Strategy Tester em 18/12/2026 04:54 (run
      // XAI_R6_regressao_v12342, build v1.2.342), com o EA a correr os defaults
      // compilados:
      //   EXECUTION: SEM STOP NA ENTRADA | ETHUSD | risco de referencia=300 pts
      //   [RESUMO] #8 ETHUSD BUY 0.09 | ... stop=sem stop | vigia desta
      //   instancia nao olha ETHUSD (so o simbolo do grafico)
      // A instancia do grafico BTCUSD abriu ETHUSD SEM SL e sem vigia, porque
      // `StoplessGuardOwnSymbolOnly=true` limita a gestao de posicoes ao simbolo
      // do grafico. Sem SL na ordem E sem vigia nao existe stop nenhum: a
      // posicao ficou a deriva (flutuante medido -32.45 USD) e so o dono a
      // podia fechar. O defeito e de combinacao - `EnableStoplessEntry` ligado
      // com `EnableMultiSymbol` ligado e o vigia por simbolo - e nenhuma das
      // tres chaves dizia isso em separado.
      //
      // A guarda so RESTRINGE: recusa abrir quando a ordem sai sem SL e esta
      // instancia nao a vai vigiar. Com SL na ordem (EnableStoplessEntry=false)
      // a mesma entrada continua a passar, e nada de lote, alvo, stop, spread ou
      // limite de risco e alterado.
      if(StoplessGuardOwnSymbolOnly && symbol != _Symbol)
        {
         string motivoSemVigia = StringFormat(
            "entrada sem stop recusada: o vigia desta instancia so olha %s e a ordem ia sem SL para %s",
            _Symbol, symbol);

         Print("EXECUTION: BLOQUEADA | ", symbol, " | ", motivoSemVigia);
         EventTradeRejected(symbol, motivoSemVigia, "STOPLESS_SEM_VIGIA");
         return false;
        }


      // v1.2.269 (07/12/2026) - A ENTRADA QUE NASCE DENTRO DO PROPRIO VIGIA.
      //
      // MEDIDO em 06/12/2026, conta real 391773676, SOLUSD M5, build v1.2.267:
      //   19:46:41.396 (SOLUSD,M5) [TRADE] OPEN | SOLUSD | LOT=0.05 @ 60.86
      //   19:46:41.908 (SOLUSD,M5) [SEM STOP] VIGIA FECHOU #270061462 |
      //                SOLUSD | perda 47 pts >= 45 (auto R)
      // O spread do SOLUSD era 47 pts e o stop automatico do vigia era 45 pts
      // (piso StoplessArmMinPoints=30 x 1,5). A posicao nasceu com -1R: aberta
      // ao ASK e marcada ao BID, a perda do primeiro tick (47 pts) ja passava o
      // limite (45 pts) e o vigia fechou-a 512 ms depois. Repetiu-se 3x
      // (00:46:41, 00:48:12 e 00:48:22 no servidor = -0,24 -0,24 -0,23 USD),
      // -0,71 USD no total, 10,8% do saldo de 6,60: o custo era o spread, por
      // aritmetica, nao por mercado.
      //
      // Regra: se o spread corrente consome SpreadVsEmergencyRMaxPct % ou mais
      // do stop que o vigia vai usar, a entrada e recusada. Nao mexe em tecto,
      // lote, alvo nem distancia: apenas impede abrir uma posicao que ja nasce
      // no gatilho. ATE a v1.2.333 a distancia lida era StoplessRiskDistancePoints(),
      // o 1R que dimensiona o lote. DESDE a v1.2.334 (P1.3851) le o limite
      // EFECTIVO do VIGIA (StoplessEffectiveLimitPoints) - o numero que fecha a posicao.
      if(SpreadVsEmergencyRMaxPct > 0.0)
      {
         double pontoG   = ((point > 0.0) ? point : _Point);
         double askG     = SymbolInfoDouble(symbol, SYMBOL_ASK);
         double bidG     = SymbolInfoDouble(symbol, SYMBOL_BID);
         double spreadG  = ((askG > bidG && bidG > 0.0 && pontoG > 0.0)
                            ? (askG - bidG) / pontoG : 0.0);
         // P1.3851: o portao le o limite EFECTIVO (o que o VIGIA aplica),
         // nao o 1R que dimensiona o lote. Ver StoplessEffectiveLimitPoints.
         double rPortao   = StoplessRiskDistancePoints(symbol);
         double vigiaPts  = StoplessEffectiveLimitPoints(symbol, lot);

         if(vigiaPts > 0.0 && spreadG > 0.0 &&
            spreadG * 100.0 >= vigiaPts * SpreadVsEmergencyRMaxPct)
         {
            if(DiagGateAllow(symbol, "SPREAD_VS_VIGIA",
                             DoubleToString(spreadG, 0), 3600))
               PrintFormat("[RISK] ENTRADA RECUSADA | %s | spread %.0f pts = %.0f%% do limite EFECTIVO do vigia (%.0f pts) | R que dimensionou=%.0f pts | limite %.0f%% | a posicao nasceria no gatilho",
                           symbol, spreadG, (spreadG * 100.0 / vigiaPts),
                           vigiaPts, rPortao, SpreadVsEmergencyRMaxPct);

            EventTradeRejected(symbol, "spread consome o stop do vigia sem stop",
                               "SPREAD_NO_STOP");
            return false;
         }
      }
   }

   //==================================================
   // v1.2.344 (18/12/2026) - R10: O SL NAO PODE NASCER DENTRO DO SPREAD.
   //------------------------------------------------
   // MEDIDO no Strategy Tester em 18/12/2026 (run 7720789942394125546),
   // conta demo 1302510369, BTCUSD M15, perfil vivo (StopLossPoints=3500),
   // Model=1: 639 tentativas de ordem e 639 recusas do servidor com
   // "[RETRY] ORDERCHECK FAILED | Retcode=10016 | Comment=Invalid stops",
   // ZERO ordens aceites em 5,7 dias simulados - e o portao de custo tinha
   // aprovado 133 dessas entradas ([COST] OK).
   //
   // A causa e aritmetica e nao depende do alvo: a ancora do stop e o MESMO
   // lado do preco que a ordem (ask numa compra, bid numa venda), logo
   // req.sl = ask - 3500*point = ask - 35.00; com o spread medido de 3000 a
   // 4000 pts (30 a 40) esse SL fica ACIMA do bid, isto e dentro do spread,
   // e o servidor recusa. Na venda o simetrico: bid + 35.00 fica abaixo do
   // ask.
   //
   // Regra: se o spread corrente for maior ou igual a distancia do SL, a
   // entrada e recusada e o motivo e nomeado. NAO se alarga o SL (o risco
   // ja dimensionado mudaria) e NAO se muda a ancora: so se deixa de gastar
   // centenas de envios que o servidor recusaria de qualquer forma.
   if(slPontos > 0.0 && point > 0.0)
     {
      double askSlGate = SymbolInfoDouble(symbol, SYMBOL_ASK);
      double bidSlGate = SymbolInfoDouble(symbol, SYMBOL_BID);
      double spreadSlPts = ((askSlGate > bidSlGate && bidSlGate > 0.0)
                            ? (askSlGate - bidSlGate) / point : 0.0);

      // v1.2.360 (26/12/2026): o piso deixa de ser 1,00x o spread e passa a ser
      // `MinSlSpreadMultiplier` x spread. A direcao e unica - so transforma
      // entrada aceita em recusada, e nunca alarga o SL nem mexe no lote (o
      // risco ja dimensionado continua o mesmo; o que muda e que a entrada que
      // nasceria morta nao chega a existir).
      double multiplicadorPiso = (MinSlSpreadMultiplier > 0.0 ? MinSlSpreadMultiplier : 1.0);
      double pisoSlPts         = spreadSlPts * multiplicadorPiso;

      if(spreadSlPts > 0.0 && pisoSlPts >= slPontos)
        {
         if(DiagGateAllow(symbol, "SL_DENTRO_DO_SPREAD",
                          DoubleToString(multiplicadorPiso, 1), 3600))
            PrintFormat("[RISK] ENTRADA RECUSADA | %s | SL %.0f pts < piso %.0f pts (%.1fx o spread de %.0f pts) | o stop nasceria dentro do ruido bid/ask e o preco nao precisaria de ir contra | alargar o SL mudaria o risco ja dimensionado (lote %.3f) | cruzar o spread custa %.2f USD por lote", 
                        symbol, slPontos, pisoSlPts, multiplicadorPiso, spreadSlPts, lot,
                        ((spreadSlPts * point) > 0.0
                         ? (spreadSlPts * point) * SymbolInfoDouble(symbol, SYMBOL_TRADE_TICK_VALUE) / (SymbolInfoDouble(symbol, SYMBOL_TRADE_TICK_SIZE) > 0.0 ? SymbolInfoDouble(symbol, SYMBOL_TRADE_TICK_SIZE) : point)
                         : 0.0));

         EventTradeRejected(symbol, "SL dentro do spread", "SL_DENTRO_DO_SPREAD");

         return false;
        }
     }

   if(signal == 1) // BUY
   {
      req.type  = ORDER_TYPE_BUY;
      req.price = SymbolInfoDouble(symbol, SYMBOL_ASK);

      if(slPontos > 0.0)
         req.sl = NormalizeDouble(req.price - (slPontos * point), digits);

      if(tpPontos > 0.0)
         req.tp = NormalizeDouble(req.price + (tpPontos * point), digits);
   }
   else if(signal == -1) // SELL
   {
      req.type  = ORDER_TYPE_SELL;
      req.price = SymbolInfoDouble(symbol, SYMBOL_BID);

      if(slPontos > 0.0)
         req.sl = NormalizeDouble(req.price + (slPontos * point), digits);

      if(tpPontos > 0.0)
         req.tp = NormalizeDouble(req.price - (tpPontos * point), digits);
   }
   else
   {
      return false;
   }

   //==================================================
   // v1.2.25 - TRAVA DE CUSTO (spread + comissao) vs ALVO
   //--------------------------------------------------
   // Roda depois de lote, alvo e risco de referencia ja estarem definidos e
   // ANTES de qualquer envio. Se o custo come mais que `MaxCostPctOfTarget`
   // do alvo, a entrada e recusada com o numero na cara - nao com um generico
   // "spread alto".
   //==================================================
   // v1.2.340 (17/12/2026) - R2: PORTAO DE EXPECTANCIA MEDIDA
   //--------------------------------------------------
   // Corre DEPOIS do lote/alvo/stop estarem definidos e ANTES de qualquer envio,
   // ao lado do portao de custo. Mede o proprio resultado do simbolo (deals
   // fechados com a magic desta instancia, janela EdgeGateHistoryDays) e recusa
   // entrada nova quando a amostra ja e suficiente e o PF esta abaixo do minimo.
   // Medido em 17/12/2026 19:09 com o R1: conta PF=0.32 EP=-0.68 USD em T=102.
   // SO RESTRINGE: nenhum lote, alvo, stop, spread, RR ou limite e aumentado.
   //==================================================
   string motivoEdge = "";

   if(!EdgeGateCheck(symbol, motivoEdge))
     {
      Print("EXECUTION: EDGE BLOQUEADO | ", symbol, " | ", motivoEdge);
      EventTradeRejected(symbol, motivoEdge, "EDGE_NAO_POSITIVO");
      return(false);
     }

   //--------------------------------------------------
   // v1.2.342 (17/12/2026) - R4: O PORTAO DE CUSTO MUDOU DE LUGAR E DE
   // CRITERIO. Ele ficava AQUI, antes da simulacao, e julgava o custo por duas
   // percentagens (custo/alvo e custo/risco) - um veredicto binario que ignora
   // a probabilidade de o alvo ser atingido. Passa a correr DEPOIS da
   // simulacao, com o `probability_success` que a propria entrada produziu, e a
   // decidir por EV = p*alvo - (1-p)*risco - custo (Filters/CostGate.mqh).
   // Nada entre este ponto e a simulacao altera lote, alvo ou stop, portanto os
   // numeros de custo sao os mesmos de antes; o que muda e o criterio e a ordem
   // no funil. Sem probabilidade medida o portao cai na regra percentual.
   //--------------------------------------------------


   // RISCO EM DINHEIRO x ORCAMENTO DO DIA (23/10/2026)
   //==================================================
   // O risco desta entrada e comparado com o orcamento que o proprio sistema
   // usa para parar (`MaxDailyLossPercent` do saldo). Sem esta comparacao, um
   // `RiskPerTradeUsd` maior que o orcamento faz UMA operacao estourar o dia.
   // Com entrada sem stop o risco continua medido pela distancia de REFERENCIA,
   // senao o orcamento do dia viraria uma comparacao com zero.
   double riscoUSD = RiscoEmDinheiroDaOrdem(symbol, lot,
                       (slRefPontos > 0.0 ? slRefPontos : slPontos));
   string motivoOrcamento = "";

   if(!RiscoCabeNoOrcamento(riscoUSD, motivoOrcamento))
   {
      Print("EXECUTION: RISCO BLOQUEADO | ", symbol, " | ", motivoOrcamento);
      EventRiskBlock(symbol, motivoOrcamento);
      return false;
   }

   //==================================================
   //==================================================
   // RISCO PEDIDO x RISCO EFETIVO (29/10/2026)
   //==================================================
   // `RiscoPorTradeUsd()` e o risco que o input pede. `riscoUSD` e o risco
   // que a ordem REALMENTE carrega com o lote e o stop escolhidos. Os dois
   // divergem quando o lote cai no minimo do simbolo: o risco real passa a
   // ser o do lote minimo, nao o do input. Aqui a divergencia fica visivel
   // em vez de silenciosa.
   double riscoPedido=RiscoPorTradeUsd();

   if(riscoPedido>0.0 && riscoUSD>0.0)
   {
      double fatorRisco=riscoUSD/riscoPedido;

      if(fatorRisco>=EffectiveRiskWarnFactor)
         if(DiagGateAllow(symbol, "RISK_EFETIVO",
                  DoubleToString(riscoUSD, 2) + "|" + DoubleToString(lot, 3), 14400))
         Print("[RISK] risco EFETIVO acima do pedido | ",symbol,
               " | pedido=",DoubleToString(riscoPedido,2),
               " | efetivo=",DoubleToString(riscoUSD,2),
               " | fator=",DoubleToString(fatorRisco,2),
               " | lot=",DoubleToString(lot,3),
               " | stop",(semStopNaOrdem ? "_ref" : ""),"=",DoubleToString(slRefPontos,0)," pts",
               " | ajuste RiskPerTradePercent/StopLossPoints se nao for isso",
               (semStopNaOrdem ? " | ATENCAO: a ordem sai SEM SL" : ""));
   }

   // RR realizado desta entrada (alvo / stop de referencia)
   if(slRefPontos>0.0 && tpPontos>0.0)
      if(DiagGateAllow(symbol, "RR_ENTRADA",
               DoubleToString(slRefPontos, 0) + "|" + DoubleToString(tpPontos, 0), 14400))
      Print("[RISK] RR ",
            (semStopNaOrdem ? "de REFERENCIA (a ordem sai SEM SL)" : "da entrada"),
            " | ",symbol,
            " | TP=",DoubleToString(tpPontos,0)," pts",
            " | SL",(semStopNaOrdem ? "_ref" : ""),"=",DoubleToString(slRefPontos,0)," pts",
            " | RR=",DoubleToString(tpPontos/slRefPontos,2),
            (semStopNaOrdem ? " (so existe com um stop que a ordem nao levou)" : ""));

   // STOP LOSS OBRIGATORIO (05/10/2026)
   //==================================================
   // MEDIDO na conta real 391773676: posicao aberta no MT5 com `sl = 0.0`
   // e TP 86.584,30. Sem protecao, uma queda de 2% no BTCUSD levava o
   // equity de 11,63 para -5,65 — STOP OUT, nao apenas perda.
   //
   // As linhas acima so calculam o SL quando `StopLossPoints > 0`. Com zero,
   // `req.sl` fica 0.0 e a ordem SAI MESMO ASSIM. O backend ja recusava
   // ("Stop Loss calculou zero", `auto_engine.py`); o EA nao recusava.
   // Essa era a diferenca entre os dois caminhos de ordem.
   //
   // A ordem do teste importa: `req.sl <= 0` cobre os dois casos, o SL
   // desligado E o SL calculado em zero por falta de espaco de preco.
   if(RequireStopLoss && req.sl <= 0.0 && !EnableStoplessEntry)
     {
      Print("[TRADE] BLOQUEADA | ", symbol,
            " | stop loss obrigatorio e o SL calculado e ",
            DoubleToString(req.sl, (int)SymbolInfoInteger(symbol, SYMBOL_DIGITS)),
            " | ative StopLossPoints>0 ou desmarque RequireStopLoss");
      return false;
     }

   if(req.price <= 0.0)
   {
      Print("EXECUTION: PRECO INVALIDO | ", symbol);
      EventTradeRejected(symbol, "preco de entrada invalido", "INVALID_PRICE");
      return false;
   }

   //------------------------------------------------
   // v1.4.0 (Etapa 4): simulacao
   StateSet(symbol, STATE_SIMULATING);

   // SIMULATION - Pre-execucao
   // Avalia a operacao antes de envia-la ao broker.
   // Fase de SIMULATION do pipeline v1.2.0.
   //------------------------------------------------
   CSimulationEngine::Init();   // idempotente

   // A simulacao mede risco/recompensa. Numa entrada sem stop ela recebe a
   // distancia de REFERENCIA, senao RR = 0 e toda entrada seria reprovada.
   //
   // v1.2.16 - O R DA SIMULACAO NUMA ENTRADA SEM STOP E A ARMADURA
   // ---------------------------------------------------------------
   // MEDIDO no Strategy Tester em 29/10/2026 (XAUUSD M15):
   //   EXECUTION: SIMULACAO BLOQUEADA | Razao=Low expected profit | Prob=0.66 | RR=0.50
   // em praticamente todo sinal. A causa era a escala: com entrada sem stop a
   // simulacao recebia `StopLossPoints` (300 pts) como risco, mas o stop REAL
   // desta estrategia nasce na ARMADURA (ATR x StoplessArmATRMult, piso
   // StoplessArmMinPoints) - bem mais perto que 300 pts. Comparar um alvo de
   // 150 pts contra um risco de 300 pts da RR 0,50 e, com probabilidade 0,66,
   // EP = 0,66*0,50 - 0,34 = -0,01: reprovado por aritmetica, nunca por
   // qualidade do sinal.
   //
   // Com `EnableStoplessEntry`, o R usado aqui passa a ser a distancia em que
   // a operacao VIRA ZERO A ZERO. Nunca maior que a referencia: o envelope de
   // risco continua mandando.
   double slRefSim = slRefPontos;

   if(EnableStoplessEntry && slRefPontos > 0.0)
     {
      double atrArm = GetATR(symbol);
      double armPts = (atrArm > 0.0) ? (atrArm * StoplessArmATRMult / point) : 0.0;

      if(armPts < (double)StoplessArmMinPoints)
         armPts = (double)StoplessArmMinPoints;

      if(armPts > 0.0 && armPts < slRefSim)
         slRefSim = armPts;
     }

   double slSimulacao = req.sl;

   if(slSimulacao <= 0.0 && slRefSim > 0.0)
      slSimulacao = NormalizeDouble(
         (signal == 1) ? (req.price - slRefSim * point)
                       : (req.price + slRefSim * point), digits);

   SimulationResult simResult =
      CSimulationEngine::Evaluate(
         symbol,
         req.type,
         lot,
         req.price,
         slSimulacao,
         req.tp,
         aiConfidence
      );

   if(!CSimulationEngine::ShouldExecute(simResult))
   {
      if(DiagGateAllow(symbol, "SIM_BLOCK",
               simResult.reason + "|" + DoubleToString(simResult.probability_success, 2) + "|" + DoubleToString(simResult.risk_reward, 2), 3600))
      Print(
         "EXECUTION: SIMULACAO BLOQUEADA | ",
         symbol,
         " | Signal=",
         signal,
         " | Razao=",
         simResult.reason,
         " | Prob=",
         DoubleToString(simResult.probability_success,2),
         " | RR_sim=",
         DoubleToString(simResult.risk_reward,2),
         " | R_sim=",
         DoubleToString(slRefSim,0),
         " pts",
         (semStopNaOrdem ? " (R de referencia; a ordem sai SEM SL)" : "")
      );

      EventTradeRejected(symbol, simResult.reason, "SIM_BLOCKED");

      return false;
   }

   Print(
      "EXECUTION: SIMULACAO APROVADA | ",
      symbol,
      " | Prob=",
      DoubleToString(simResult.probability_success,2),
      " | RR_sim=",
      DoubleToString(simResult.risk_reward,2),
      (semStopNaOrdem ? " | R de referencia (a ordem sai SEM SL)" : "")
   );
   //==================================================
   // v1.2.342 (17/12/2026) - R4: TRAVA DE CUSTO POR VALOR ESPERADO
   //--------------------------------------------------
   // Corre com o numero que a simulacao acabou de medir. Se `p` nao existir
   // (probabilidade fora de 0..1) a funcao cai na regra percentual da v1.2.25 e
   // a linha [COST] diz que o EV nao foi medido - nada e estimado no lugar.
   //==================================================
   string motivoCusto = "";

   if(!CostGateCheck(symbol, lot, tpPontos,
                     MathMax((slRefPontos > 0.0 ? slRefPontos : slPontos), RiskDistancePointsForCap(symbol, (int)MathRound(slRefPontos))),
                     motivoCusto, simResult.probability_success))
   {
      // v1.2.54 (31/10/2026) - P1.31: o desfecho por simbolo fica a 1 linha por
      // 4 h (o [COST] BLOQUEADO do proprio portao ja traz os numeros). A recusa
      // em si nao mudou: EventTradeRejected e o return false acontecem sempre.
      if(DiagGateAllow(symbol, "CUSTO_BLOQ", "BLOQUEADO", 14400))
         Print("EXECUTION: CUSTO BLOQUEADO | ", symbol, " | ", motivoCusto);
      EventTradeRejected(symbol, motivoCusto, "COST_TOO_HIGH");
      return false;
   }


   // v1.4.0 (Etapa 4): pronto para executar
   StateSet(symbol, STATE_EXECUTION_READY);

   //--------------------------------------------------
   // PORTAO FINAL DO SIMBOLO (v1.2.65 - P1.51)
   //--------------------------------------------------
   // MEDIDO em 02/11/2026 sobre 104 ficheiros .mq5/.mqh: a ValidateSymbol de
   // Core\SymbolValidator.mqh tinha 1 definicao e ZERO chamadas. O simbolo
   // nunca era perguntado se estava sincronizado (lacuna 1 da secao 45), se a
   // sessao aceitava ordens, nem se ask/bid eram cotacoes reais: o lote era
   // validado inline e o resto ficava para o broker recusar sem explicacao.
   // Toda a entrada passa a ser filtrada AQUI, com motivo escrito no journal.
   string symbolReject = "";
   double slGuardPts   = (slRefPts > 0 ? (double)slRefPts : 0.0);

   if(!ValidateSymbol(symbol, lot, slGuardPts, symbolReject))
   {
      Print("EXECUTION BLOCK | SYMBOL | ", symbol,
            " | Lot=", DoubleToString(lot, 3),
            " | SL=", DoubleToString(slGuardPts, 0),
            " | Motivo=", symbolReject);

      EventTradeRejected(symbol,
                         "simbolo reprovado na validacao final: " + symbolReject,
                         "SYMBOL_INVALID");
      return false;
   }
   ulong ticket = 0;
   ExecResult execResult = CSmartExecution::OpenPosition(req, ticket);

   if(execResult == EXEC_SUCCESS)
   {
      RegisterTrade();
      RegisterDailyTrade();
      CTelemetry::RecordTradeOpen();   // ETAPA 15.6.3: contador real

      EventTradeApproved(symbol,
                         (signal == 1 ? "BUY" : "SELL"),
                         DoubleToString(lot, 2));

      // v1.4.0 (Etapa 4): executando
      StateSet(symbol, STATE_EXECUTING);

      Print(
         "TRADE EXECUTADO | ",
         symbol,
         " | SIGNAL=",
         signal,
         " | LOT=",
         DoubleToString(lot,2),
         " | Ticket=",
         IntegerToString(ticket)
      );


      // P1.3831: a pontuacao que autorizou ESTA entrada fica publicada por
      // simbolo, para o fecho a poder gravar no historico sem inventar um
      // valor novo. Ver o bloco no topo deste ficheiro.
      PublicarPontuacaoIA(symbol);
      return true;
   }
   else
   {
      // O `retcode` e o unico campo que diz POR QUE o broker recusou. Sem
      // ele, os 4.246 BROKER_ERROR do forward test tinham uma unica mensagem
      // ("Erro de broker") e a taxa de 3,4 erros por ciclo nao era
      // diagnosticavel: sabia-se que falhou, nunca por que.
      //
      // Os dois codigos sao necessarios e significam coisas diferentes:
      // `retcode` vem do SERVIDOR do broker (10004 = requote, 10006 =
      // rejeitado) e `GetLastError()` vem da API local (134 = sem margem,
      // 4108 = ordem invalida). O servidor pode recusar por politica
      // enquanto a API estava correta.
      //
      // COMO PEGAR O retcode (03/10/2026)
      // ----------------------------------
      // `OrderSendResult()` NAO EXISTE em MQL5 — nao e funcao da linguagem e
      // nao de `Trade.mqh`. A linha `uint erroBroker = (uint)OrderSendResult();`
      // foi introduzida no commit dbdce10 e nunca compilou:
      //
      //   ExecutionEngine.mqh(278,31) : error 256: undeclared identifier 'OrderSendResult'
      //   Result: 2 errors, 3 warnings
      //
      // Nao havia `.ex5` no repositorio para revelar isso: o EA estava
      // quebrado desde entao e a suite Python nao compila MQL5.
      //
      // A forma correta neste ponto do codigo e `GetLastError()`. O
      // `MqlTradeResult` com o `retcode` do servidor vive dentro de
      // `CSmartExecution::ExecuteOrder`, que e `private`; o `ExecResult`
      // devolvido por `OpenPosition` aqui e um enum local que nao carrega o
      // retcode. Entao este ponto registra o codigo da API, que e 134 =
      // "Not enough money" — exatamente o `EXEC_NO_MARGIN` medido.
      int  erroApi = GetLastError();

      // O `EXEC_NO_MARGIN` mapeia para o erro 134 da API do MT5
      // (TRADE_RETCODE_ERROR / ERROR_TRADE_NOT_ENOUGH_MONEY). Traduzir aqui
      // deixa o log do broker legivel sem inventar um retcode de servidor.
      string causaBroker;
      if(execResult == EXEC_NO_MARGIN)
         causaBroker = StringFormat(
            "margem insuficiente (erro_api=%d, sem_margem=%d)",
            erroApi, 134);
      else if(execResult == EXEC_SPREAD_TOO_HIGH)
         causaBroker = StringFormat("spread alto demais (erro_api=%d)", erroApi);
      else
         causaBroker = StringFormat("erro_api=%d", erroApi);

      string motivo = causaBroker;

      Print(
         "ERRO EXECUCAO | ",
         symbol,
         " | Signal=",
         signal,
         " | Result=",
         EnumToString(execResult),
         " | CAUSA=",
         motivo,
         " | ERRO_API=",
         erroApi
      );

      // A causa vai no campo `reason`, que e o que o log e a tela leem. Era
      // aqui que a informacao se perdia: o evento saia com o motivo vazio
      // e o forward test so conseguia contar falhas, nunca explica-las.
      EventBrokerError(EnumToString(execResult) + " | " + motivo);

      return false;
   }
}

//==================================================
// COMPATIBILIDADE
//==================================================

bool ExecuteTrade(int signal)
{
   return ExecuteTrade(
      _Symbol,
      signal
   );
}

#endif
