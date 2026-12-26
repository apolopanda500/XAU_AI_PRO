// XAU_AI_PRO v1.2.9
#ifndef VALIDATIONENGINE_MQH
#define VALIDATIONENGINE_MQH

#include "../Core/Config.mqh"

#include "../Filters/SpreadFilter.mqh"
#include "../Filters/SessionFilter.mqh"
#include "../Filters/TrendFilter.mqh"
#include "../Filters/MultiTimeframeFilter.mqh"
#include "../Filters/NewsFilter.mqh"
#include "../Filters/MarketRegime.mqh"
#include "../Filters/MarketScenario.mqh"   // v1.2.21: cenario global
#include "../Filters/GlobalScenario.mqh"    // v1.2.23: horas proibidas em GMT

#include "../Indicators/ADX.mqh"

#include "../AI/AIEngine.mqh"

// F4/20.15: contador de bloqueos por ADX inválido (valor válido < MinimumADX).
// Complementa a los contadores de ADX.mqh (unavailable/valid). Si block_count
// crece mucho, el filtro ADX está siendo el cuello de botella de validación.
int g_adxBlockCount = 0;

//==================================================
// THROTTLE DE LOG DE VALIDACAO (v1.2.16, 29/10/2026)
//==================================================
// Medido no journal do Strategy Tester: um job de 3 meses em USDBRL gerou
// 1,08 GB de log em ~25 minutos. Causa: ValidateTrade() roda a cada tick e
// cada chamada imprimia de 2 a 4 linhas ("[VALIDATION] <sym> | Spread=..",
// "[VALIDATION] <sym> | ADX=..", "[VALIDATION] BLOCK | TREND BUY | <sym>"),
// sempre com o mesmo conteudo. Repetir a mesma recusa a cada tick nao
// acrescenta informacao e o volume de I/O chega a inviabilizar o backtest.
// Aqui cada par simbolo+motivo imprime no maximo 1x por janela, usando o
// horario do servidor (no tester = tempo simulado). Cada instancia do EA tem
// sua propria tabela, portanto a janela vale por grafico.
#define VALIDATION_LOG_SLOTS  64
#define VALIDATION_LOG_WINDOW 300

string   g_valLogKey[VALIDATION_LOG_SLOTS];
datetime g_valLogLast[VALIDATION_LOG_SLOTS];
int      g_valLogUsed = 0;

// v1.2.20 (29/10/2026): o scanner dizia apenas
// "[SCANNER] BLOCK | AllowTrade (Validation/Score/IA)" e o dono nao sabia
// QUAL dos gates barrou (spread? hora proibida? ADX? noticia? score? IA?).
// ValidateTrade ja chama ValidationLogAllowed() com o motivo exato em TODA
// saida de bloqueio, entao basta memoriza-lo aqui para o chamador exibir
// junto do seu proprio log. Recurso apenas de diagnostico: nao decide nada.
string   g_validationLastBlock = "";

// Motivos de bloqueio sao os que NAO sao informativos: as chamadas com
// "INFO"/" OK"/"APPROVED"/"SKIP" descrevem o caminho aprovado e nao podem
// sobrescrever o motivo real do veto.
bool ValidationReasonIsBlock(string reason)
{
   if(reason == "")
      return false;

   if(StringFind(reason, "INFO") >= 0)
      return false;

   if(StringFind(reason, "OK") >= 0)
      return false;

   if(StringFind(reason, "APPROVED") >= 0)
      return false;

   if(StringFind(reason, "SKIP") >= 0)
      return false;

   return true;
}

// P2.15 (03/11/2026): o corpo abaixo passou a ser a janela por INSTANCIA e o
// portao por CONTA embrulha-o em ValidationLogAllowed(). Renomeado, sem
// alteracao de logica; o g_validationLastBlock continua a ser escrito aqui,
// antes de qualquer filtro, como sempre foi.
bool ValidationLogAllowedLocal(string symbol, string reason)
{
   if(ValidationReasonIsBlock(reason))
      g_validationLastBlock = reason;

   string key = symbol + "|" + reason;
   datetime now = TimeCurrent();

   for(int i = 0; i < g_valLogUsed; i++)
   {
      if(g_valLogKey[i] != key)
         continue;

      if(now - g_valLogLast[i] < VALIDATION_LOG_WINDOW)
         return false;

      g_valLogLast[i] = now;
      return true;
   }

   if(g_valLogUsed >= VALIDATION_LOG_SLOTS)
   {
      // Tabela cheia: descarta a entrada mais antiga (FIFO) em vez de liberar
      // o log sem limite quando muitos motivos se acumulam.
      for(int j = 1; j < VALIDATION_LOG_SLOTS; j++)
      {
         g_valLogKey[j-1]  = g_valLogKey[j];
         g_valLogLast[j-1] = g_valLogLast[j];
      }

      g_valLogUsed = VALIDATION_LOG_SLOTS - 1;
   }

   g_valLogKey[g_valLogUsed]  = key;
   g_valLogLast[g_valLogUsed] = now;
   g_valLogUsed++;

   return true;
}

//+------------------------------------------------------------------+
//| P2.15 (03/11/2026) - um facto por CONTA, nao por grafico.         |
//| A janela acima e por INSTANCIA (o comentario de v1.2.16 di-lo:    |
//| "a janela vale por grafico"). Com 15 graficos, o MESMO veto saia  |
//| uma vez em cada um a cada 5 min. MEDIDO no journal do expert:     |
//| "[VALIDATION] BLOCK | TREND SELL | <sym> | contramao vetada |     |
//| ADX indisponivel" 23 vezes na sessao, sempre o mesmo texto e      |
//| sempre o mesmo par simbolo+motivo. Aqui a mesma chave passa       |
//| tambem pelo portao por conta (Monitoring\AccountLogGate.mqh), com |
//| a mesma janela de 5 min: a primeira instancia escreve, as outras  |
//| calam-se. No tester nao ha portao (FILE_COMMON e partilhado entre |
//| passes): cada passe continua a registar o proprio veto. Decide    |
//| apenas se a linha volta a sair; nenhuma validacao muda.          |
//+------------------------------------------------------------------+
string ValidationGateTag(string symbol, string reason)
{
   string tag = symbol + "_" + reason;

   // O portao usa a tag como NOME DE FICHEIRO: nada de "|", "=", "%", ">".
   StringReplace(tag, " ", "_");
   StringReplace(tag, "|", "_");
   StringReplace(tag, "=", "_");
   StringReplace(tag, "-", "_");
   StringReplace(tag, ".", "p");
   StringReplace(tag, "%", "pc");
   StringReplace(tag, ">", "g");
   StringReplace(tag, "<", "l");
   StringReplace(tag, ",", "_");

   if(StringLen(tag) > 48)
      tag = StringSubstr(tag, 0, 48);

   return("val_" + tag);
}

bool ValidationLogAllowed(string symbol, string reason)
{
   if(!ValidationLogAllowedLocal(symbol, reason))
      return(false);

   if(MQLInfoInteger(MQL_TESTER))
      return(true);

   return(AccountLogGatePodeImprimir(ValidationGateTag(symbol, reason), VALIDATION_LOG_WINDOW));
}


//+------------------------------------------------------------------+
//| P1.3802 (v1.2.309): um desfecho medido por avaliacao, nao seis.   |
//|                                                                  |
//| MEDIDO em MQL5/Logs/20261209.log (build v1.2.308, conta demo      |
//| 1302510369, BTCUSD e ETHUSD M15): 727 linhas [VALIDATION] no dia, |
//| e as mais repetidas eram 'REGIME OK | BTCUSD | TREND_DOWN' 54 e   |
//| 'AI OK | BTCUSD' 54, 'NEWS OK | BTCUSD' 54, 'APPROVED | BTCUSD' 41|
//| e 'TREND CONTRA OK | BTCUSD' 39. Cada avaliacao      |
//| aprovada escrevia ate SEIS linhas para descrever um unico         |
//| desfecho, e o portao em vigor (ValidationLogAllowedLocal, com     |
//| VALIDATION_LOG_WINDOW=300) so limitava a REPETICAO do mesmo texto |
//| - passados os 5 minutos a mesma frase voltava como se fosse um    |
//| facto novo. Um journal nao e um contador de leituras.             |
//|                                                                  |
//| CORRECAO, sem tocar em nenhuma validacao:                         |
//| (1) o caminho aprovado passa a ser ACUMULADO numa so string       |
//|     'caminho=' com os valores que foram medidos (ADX lido e       |
//|     minimo, regime e ATR% da banda, ai, news, e a contramao       |
//|     autorizada com o motivo dela) e sai numa UNICA linha;         |
//| (2) essa linha deixa de re-anunciar estado: sai quando o          |
//|     desfecho MUDA - ver P1.3803 abaixo, que corrigiu esta frase |
//|     volta no maximo 1x/30 min como heartbeat, com 'repeticoes=N'  |
//|     - o numero de avaliacoes iguais que ficaram caladas desde a   |
//|     ultima linha, contado de facto;                              |
//| (3) 'avaliacao=#N' e o numero REAL de chamadas a ValidateTrade     |
//|     nesta instancia, para a linha nao se ler como 'mais uma vez'. |
//|                                                                  |
//| P1.3803 (v1.2.310) - CORRECAO DO PROPRIO P1.3802. O P1.3802      |
//| dizia 'o desfecho (Signal + caminho medido) MUDA' mas usava      |
//| como chave o caminho INTEIRO, e o caminho inclui 'dist=' e       |
//| 'atr%='. Esses dois valores mudam a cada tick, logo a chave      |
//| mudava a cada tick e o portao nao abafava nada. MEDIDO no build   |
//| v1.2.309, MQL5/Logs/20261209.log, janela 21:55:11.827 a          |
//| 21:56:21.094 (69 s, BTCUSD e ETHUSD): 154 linhas 'APPROVED |',   |
//| 2,2 por segundo, contra as 41 por dia que o P1.3802 queria        |
//| reduzir. CORRECAO: a chave passa a ser um SEGUNDO texto,          |
//| 'caminhoEstado', so com o que e' qualitativo e estavel -          |
//| 'trend_contra', 'adx_ok' ou 'adx_skip', 'regime=<nome>', 'ai' e   |
//| 'news'. O texto 'caminho=' com os valores medidos continua a ser  |
//| impresso na integra; deixa apenas de decidir se a linha sai.      |
//|                                                                  |
//| Os vetos (BLOCK | ...) ficam exactamente como estavam, com o      |
//| mesmo portao de 300 s: um veto e sempre noticia.                 |
//+------------------------------------------------------------------+
#define VALIDATION_APPROVED_HEARTBEAT 1800   // 30 min: so liveness, nao veredicto

string   g_valAprKey[VALIDATION_LOG_SLOTS];
string   g_valAprEstado[VALIDATION_LOG_SLOTS];
datetime g_valAprLast[VALIDATION_LOG_SLOTS];
int      g_valAprRepeticoes[VALIDATION_LOG_SLOTS];
int      g_valAprUsed = 0;

long     g_valAvaliacoes = 0;             // chamadas reais a ValidateTrade
int      g_valAprRepeticoesUltimas = 0;   // leituras iguais caladas desde a ultima linha

// Devolve true quando a linha APPROVED deve sair: na primeira leitura do
// simbolo, quando o desfecho medido muda, ou quando o heartbeat vence.
// Nenhuma validacao depende disto: so a escrita no journal.
bool ValidationApprovedAllowed(string symbol, string estado)
{
   datetime now = TimeCurrent();

   for(int i = 0; i < g_valAprUsed; i++)
   {
      if(g_valAprKey[i] != symbol)
         continue;

      bool mesmoEstado = (g_valAprEstado[i] == estado);

      if(mesmoEstado && (now - g_valAprLast[i]) < VALIDATION_APPROVED_HEARTBEAT)
      {
         g_valAprRepeticoes[i]++;
         return false;
      }

      // Mudou o desfecho: nao ha repeticao nenhuma a reportar.
      g_valAprRepeticoesUltimas = (mesmoEstado ? g_valAprRepeticoes[i] : 0);

      g_valAprEstado[i]     = estado;
      g_valAprLast[i]       = now;
      g_valAprRepeticoes[i] = 0;
      return true;
   }

   if(g_valAprUsed >= VALIDATION_LOG_SLOTS)
   {
      // Tabela cheia: descarta a entrada mais antiga (FIFO), como no portao
      // dos vetos, para a memoria nao crescer com simbolos que ja nao correm.
      for(int j = 1; j < VALIDATION_LOG_SLOTS; j++)
      {
         g_valAprKey[j-1]        = g_valAprKey[j];
         g_valAprEstado[j-1]     = g_valAprEstado[j];
         g_valAprLast[j-1]       = g_valAprLast[j];
         g_valAprRepeticoes[j-1] = g_valAprRepeticoes[j];
      }

      g_valAprUsed = VALIDATION_LOG_SLOTS - 1;
   }

   g_valAprKey[g_valAprUsed]        = symbol;
   g_valAprEstado[g_valAprUsed]     = estado;
   g_valAprLast[g_valAprUsed]       = now;
   g_valAprRepeticoes[g_valAprUsed] = 0;
   g_valAprRepeticoesUltimas        = 0;
   g_valAprUsed++;

   return true;
}


//==================================================
// VALIDATION ENGINE
// XAU_AI_PRO v1.2.9
// MULTI SYMBOL
//==================================================

bool ValidateTrade(
   string symbol,
   const int signal
)
{
   // P1.3802: numero real de avaliacoes desta instancia e resumo do
   // caminho aprovado, preenchido pelos gates que forem passando.
   g_valAvaliacoes++;
   string caminho = "";
   string caminhoEstado = "";   // P1.3803: so o qualitativo estavel

   if(symbol=="")
   {
      if(ValidationLogAllowed(symbol, "EMPTY SYMBOL"))
         Print("[VALIDATION] BLOCK | Empty symbol");
      return false;
   }

   if(signal==0)
   {
      if(ValidationLogAllowed(symbol, "SIGNAL 0"))
      Print(
         "[VALIDATION] BLOCK | Signal=0 | ",
         symbol
      );

      return false;
   }


   //================================================
   // SPREAD
   //================================================

   if(EnableSpreadFilter)
   {
      double ask=
         SymbolInfoDouble(
            symbol,
            SYMBOL_ASK
         );

      double bid=
         SymbolInfoDouble(
            symbol,
            SYMBOL_BID
         );

      double point=
         SymbolInfoDouble(
            symbol,
            SYMBOL_POINT
         );

      if(
         ask<=0.0 ||
         bid<=0.0 ||
         point<=0.0
      )
      {
         if(ValidationLogAllowed(symbol, "INVALID PRICE"))
         Print(
            "[VALIDATION] BLOCK | Invalid price | ",
            symbol
         );

         return false;
      }

      double maxAllowed = GetMaxSpread(symbol);

      double spread=
         (ask-bid)/
         point;

      // P2.01 (03/11/2026): a linha de CONTEXTO do spread (spread lido vs
      // maximo permitido) saia 1x/5 min por INSTANCIA, ou seja 15 linhas por
      // 5 minutos a dizer a mesma leitura. Passa a 1x/hora por CONTA e por
      // simbolo. O veto real ("[VALIDATION] BLOCK | SPREAD") nao e tocado.
      if(ValidationLogAllowed(symbol, "SPREAD INFO") &&
         AccountLogGatePodeImprimir("val_spread_" + symbol, 3600))
      Print(
         "[VALIDATION] ",
         symbol,
         " | Spread=",
         DoubleToString(
            spread,
            2
         ),
         " | Max=",
         DoubleToString(
            maxAllowed,
            2
         )
      );

      if(
         spread>
         maxAllowed
      )
      {
         if(ValidationLogAllowed(symbol, "SPREAD"))
         Print(
            "[VALIDATION] BLOCK | SPREAD | ",
            symbol
         );

         return false;
      }
   }


   //================================================
   // SESSION
   //================================================

   //================================================
   // HORAS PROIBIDAS (29/10/2026)
   //================================================
   // Veto PROPRIO, independente de EnableSessionFilter. Ate agora o filtro de
   // sessao so agia com EnableSessionFilter=true, que e false por padrao — ou
   // seja, a janela de horas nunca barrava nada. Aqui a lista AvoidHoursList
   // (Config.mqh) fecha as horas 0 e 20 por padrao, com evidencia medida em
   // ai_feedback.csv. Vale so para entradas novas: posicoes abertas seguem
   // geridas por BreakEven/DailyRisk/EquityProtection.
   // v1.2.23 (29/10/2026): a lista passa a ser lida em GMT (ou por classe de
   // ativo) em vez de hora de servidor. Motivo medido: este servidor esta em
   // GMT+2, entao a lista antiga "0,20" bania GMT 22 (fecho de NY, correto) e
   // GMT 18 (MEIO da sessao de NY, errado para majors) - e ainda derivava com
   // o DST do broker. Ver Filters/GlobalScenario.mqh.
   if(IsAvoidedHourGlobal(symbol))
   {
      if(ValidationLogAllowed(symbol, "AVOID HOUR"))
      Print(
         "[VALIDATION] BLOCK | AVOID HOUR | ",
         symbol,
         " | ", AvoidedHourDetail(symbol)
      );

      return false;
   }


   if(EnableSessionFilter)
   {
      if(!IsTradingSession())
      {
         if(ValidationLogAllowed(symbol, "SESSION"))
         Print(
            "[VALIDATION] BLOCK | SESSION | ",
            symbol
         );

         return false;
      }
   }


   //================================================
   // TREND
   //================================================

   if(EnableTrendFilter)
   {
      // v1.2.21 (29/10/2026): GATE ADAPTATIVO.
      //
      // O veto antigo era binario: BUY so acima da EMA200 H1, SELL so abaixo.
      // Em mercado sem tendencia isso veta TODA entrada - medido no journal
      // em 29/10/2026 como "VALIDATION: TREND SELL" (EURUSD) e "VALIDATION:
      // TREND BUY" (USDCHF), as duas unicas do dia.
      //
      // Agora quem decide e o CENARIO (Filters/MarketScenario.mqh):
      //   * tendencia formada (ADX >= ScenarioCounterTrendMaxADX) -> VETA;
      //   * volatilidade alta                                  -> VETA;
      //   * lateral / tendencia fraca                          -> PERMITE,
      //     com lote reduzido por ScenarioLotFactor.
      // Sem leitura de ADX o rigor antigo e mantido.
      string trendWhy = "";

      if(!ScenarioTrendGate(symbol, signal, trendWhy))
      {
         string motivoTrend = (signal == 1) ? "TREND BUY" : "TREND SELL";

         if(ValidationLogAllowed(symbol, motivoTrend))
            Print(
               "[VALIDATION] BLOCK | ",
               motivoTrend,
               " | ",
               symbol,
               " | ",
               trendWhy
            );

         return false;
      }

      // Contra-tendencia autorizada pelo cenario: o journal PRECISA dizer
      // por que, senao a permissao parece falha de filtro. O motivo carrega
      // "OK" de proposito (nao e um veto, nao deve poluir
      // g_validationLastBlock).
      // v1.2.186 - P1.2339: o prefixo era "contramao PERMITIDA" e a folga da
      // Q-079/B publica "contramao dentro da folga...". Resultado: o veto era
      // impresso e a PERMISSAO nao, logo a unica autorizacao nova do build era
      // invisivel no journal. "contramao" cobre as duas.
      if(StringFind(trendWhy, "contramao") == 0)
      {
         // P1.3802: entra no resumo da linha APPROVED, inteiro, em vez
         // de gastar uma linha propria a repetir a permissao.
         if(caminho != "") caminho += ",";
         caminho += "trend_contra=" + trendWhy;
         if(caminhoEstado != "") caminhoEstado += ",";
         caminhoEstado += "trend_contra";
      }
   }


   //================================================
   // ADX
   //================================================

   if(EnableADXFilter)
   {
      double adx=
         GetADX(
            symbol
         );

      // P1.3802: o valor do ADX deixa de sair em linha propria de 5 em
      // 5 minutos; passa para o resumo da linha APPROVED.
      if(caminho != "") caminho += ",";
      caminho += "adx=" + DoubleToString(adx, 2) + "/min=" + DoubleToString(MinimumADX, 2);
      if(caminhoEstado != "") caminhoEstado += ",";
      if(adx < 0.0)
         caminhoEstado += "adx_skip";
      else
         caminhoEstado += "adx_ok";

      if(
         adx<
         0.0
      )
      {
         // F4/20.15 §3: ADX indisponivel (warm-up/erro) -> neutro, nao bloqueia
         if(ValidationLogAllowed(symbol, "ADX SKIP"))
         Print(
            "[VALIDATION] SKIP | ADX | ",
            symbol,
            " | nao disponivel"
         );
      }
      else
      if(
         adx<
         MinimumADX
      )
      {
         g_adxBlockCount++;

         if(ValidationLogAllowed(symbol, "ADX BLOCK"))
         Print(
            "[VALIDATION] BLOCK | ADX | ",
            symbol,
            " | ADX=",
            DoubleToString(adx, 2),
            " | Min=",
            DoubleToString(MinimumADX, 2)
         );

         return false;
      }
   }


   //================================================
   // VOLATILITY / MARKET REGIME
   //================================================

   if(EnableVolatilityFilter)
   {
      MarketRegimeType regime = GetMarketRegime(symbol);

      // v1.2.261 (02/12/2026) - P1.3690: ATR a zero NAO e volatilidade medida.
      //
      // MEDIDO no journal das 13:09-14:45 de 02/12 (build v1.2.260, 12
      // graficos M5): cada reload abria com
      //   [VALIDATION] BLOCK | VOLATILITY/REGIME | <par> | ATR%=-1.00
      // e -1.00 e o sentinela de "sem leitura", nao um ATR pequeno. A causa e
      // aquecimento do handle. Enquanto o simbolo estiver dentro da janela de
      // aquecimento o portao ADIA (DEFER) em vez de bloquear; fora dela o
      // fail-closed continua exactamente como antes. A leitura e unica e
      // alimenta as duas decisoes e a linha do journal.
      double volPctVol = MarketVolatilityPercent(symbol);

      if(volPctVol < 0.0 && ATRSemLeituraEmAquecimento(symbol))
        {
         if(ValidationLogAllowed(symbol, "VOLATILITY DEFER"))
            Print("[VALIDATION] DEFER | VOLATILITY/ATR SEM LEITURA | ", symbol,
                  " | motivo=serie ou handle do ATR a aquecer depois do reload",
                  " | regra=avalia no proximo ciclo, nao bloqueia",
                  " | grafico=", _Symbol);
        }
      else
      if(!IsGoodMarket(symbol))
      {
         if(ValidationLogAllowed(symbol, "VOLATILITY"))
         Print(
            "[VALIDATION] BLOCK | VOLATILITY/REGIME | ",
            symbol,
            " | Regime=",
            MarketRegimeToString(regime),
            " | ATR%=",
            DoubleToString(volPctVol, 3),
            " | banda=",
            DoubleToString(MinHealthyAtrPct, 3),
            "..",
            DoubleToString(MaxHealthyAtrPct, 2),
            " | regra=IsGoodMarket",
            " | causa=", (volPctVol < 0.0
                          ? "ATR sem leitura (janela de aquecimento expirada: fail-closed)"
                          : "ATR fora da banda saudavel"),
            " | regime_msg=",
            MarketRegimeToString(regime)
         );

         return false;
      }

      // P1.3802: regime, ATR% e banda entram no resumo da linha APPROVED.
      if(caminho != "") caminho += ",";
      caminho += "regime=" + MarketRegimeToString(regime);
      if(caminhoEstado != "") caminhoEstado += ",";
      caminhoEstado += "regime=" + MarketRegimeToString(regime);
      caminho += " atr%=" + DoubleToString(volPctVol, 3);
      caminho += " banda=" + DoubleToString(MinHealthyAtrPct, 3) + ".." + DoubleToString(MaxHealthyAtrPct, 2);
   }


   //================================================
   // AI
   //================================================

   if(EnableAIFilter)
   {
      if(
         !AITradeAllowed(
            symbol
         )
      )
      {
         if(ValidationLogAllowed(symbol, "AI"))
         Print(
            "[VALIDATION] BLOCK | AI | ",
            symbol
         );

         return false;
      }

      // P1.3802: a aprovacao da IA entra no resumo da linha APPROVED.
      if(caminho != "") caminho += ",";
      caminho += "ai=ok";
      if(caminhoEstado != "") caminhoEstado += ",";
      caminhoEstado += "ai";
   }


   //================================================
   // MTF
   //================================================

   if(EnableMTFConfirmation)
   {
      if(
         !MTFApproved(
            signal,
            symbol
         )
      )
      {
         if(ValidationLogAllowed(symbol, "MTF"))
         Print(
            "[VALIDATION] BLOCK | MTF | ",
            symbol
         );

         return false;
      }
   }

   //================================================
   // NEWS (Economic Calendar)
   //================================================

   // v1.2.9 (29/10/2026): o modulo de noticia vale para FILTRAR e para
   // OPERAR. NewsModuleActive() liga com EnableNewsFilter ou com
   // EnableNewsTrading, e o gate passou a ser POR SIMBOLO (a versao sem
   // simbolo consultava sempre o grafico mestre).
   if(NewsModuleActive())
   {
      if(!CanTradeNews(symbol))
      {
         if(ValidationLogAllowed(symbol, "NEWS"))
         Print(
            "[VALIDATION] BLOCK | NEWS | ",
            symbol
         );

         return false;
      }

      // P1.3802: a aprovacao de noticias entra no resumo da linha APPROVED.
      if(caminho != "") caminho += ",";
      caminho += "news=ok";
      if(caminhoEstado != "") caminhoEstado += ",";
      caminhoEstado += "news";
   }

   //================================================
   // APPROVED
   //================================================

   // P1.3802 (v1.2.309): UMA linha por avaliacao, e so quando o desfecho
   // medido muda (ou quando o heartbeat de 30 min vence). 'avaliacao=#N' e
   // o numero real de chamadas a ValidateTrade nesta instancia;
   // 'repeticoes=k' e o numero de avaliacoes iguais caladas desde a ultima.
   if(caminho == "")
      caminho = "sem filtro activo";

   if(StringLen(caminho) > 300)
      caminho = StringSubstr(caminho, 0, 300) + " ...[CORTADO 300]";

   string estadoApr = "S" + IntegerToString(signal) + "|" + caminhoEstado;   // P1.3803: chave estavel, nao o texto medido

   if(ValidationApprovedAllowed(symbol, estadoApr))
      Print(
         "[VALIDATION] APPROVED | ",
         symbol,
         " | Signal=",
         signal,
         " | avaliacao=#",
         IntegerToString(g_valAvaliacoes),
         " | repeticoes=",
         IntegerToString(g_valAprRepeticoesUltimas),
         " | caminho=",
         caminho
      );

   return true;
}


//==================================================
// COMPATIBILITY OVERLOAD
// MANTÉM MÓDULOS ANTIGOS FUNCIONANDO
//==================================================

bool ValidateTrade(
   const int signal
)
{
   return ValidateTrade(
      _Symbol,
      signal
   );
}


#endif

