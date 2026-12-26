// XAU_AI_PRO v1.2.154
#ifndef TRENDFILTER_MQH
#define TRENDFILTER_MQH

#include "../Core/Config.mqh"
#include "../Indicators/SymbolDataReady.mqh"
#include "../Indicators/SeriesIdentity.mqh"   // v1.2.198 - P1.3597
// v1.2.207 - P1.3602: numero do handle -> dono. A cache TREND guardava so o
// numero e, depois de uma reciclagem por IndicatorRelease, pedia CopyBuffer a
// um indicador que ja nao era a EMA (medido: [TREND] EMA=22.07831 as 15:43:16
// e EMA=12808.55205 em AAPL as 15:46:36 de 11/11/2026).
#include "../Indicators/HandleRegistry.mqh"

#define TREND_EMA_PERIOD 200

//==================================================
// v1.2.154 (05/11/2026) - P1.115: GUARDA LOCAL AO SIMBOLO
//
// A P1.113 comparava a EMA do simbolo estrangeiro com a EMA do simbolo do
// grafico e descartava o handle quando os dois valores eram indistinguiveis.
// Essa comparacao produz falsos positivos, medidos as 23:40:51 de 04/11 no
// grafico USDCNH:
//   [TREND] VALOR DE OUTRO SIMBOLO | AUDUSD | EMA=0.70084 | grafico=USDCNH
// 0.70084 e a EMA200 H1 verdadeira do AUDUSD (bid 0.70188): a leitura estava
// CERTA e o handle foi descartado a mesma. O que estava contaminado era o
// handle do proprio grafico, criado em OnInit antes de a serie do par existir.
// A guarda passa a ser local ao simbolo: a EMA200 H1 nao pode estar a mais de
// TREND_EMA_MAX_DEVIATION_PCT do preco do PROPRIO simbolo. Assim apanha a
// contaminacao nos dois sentidos sem depender do valor do grafico.
#define TREND_EMA_MAX_DEVIATION_PCT 50.0

input ENUM_TIMEFRAMES TrendTF = PERIOD_H1;

int trendEMAHandle = INVALID_HANDLE;

double trendEMABuffer[];

//==================================================
// v1.2.152 (05/11/2026) - P1.113: CACHE DE EMA POR SIMBOLO
//
// GetTrendEMA(valor, symbol) criava um handle iMA() e chamava
// IndicatorRelease() na MESMA leitura, para CADA simbolo estrangeiro. E o
// defeito do ATR (P1.108) e do ADX (P1.85) outra vez, medido no journal:
//   [SIGNAL] SEM LEITURA | USDCAD | EMA Fast em aquecimento (MT5 calcula
//   apos reload) | BarsCalc=-1 | Error=4022
// repetido em NZDUSD, USDCHF, USDSEK e USDCNH. Sem EMA nao ha direcao, logo
// TrendBuy e TrendSell devolvem false e o [CENARIO] imprime tendencia=RANGING
// mesmo com ADX de tendencia forte - foi exactamente o que saiu as 23:26:34
// de 04/11 no grafico USDCNH (ADX=33.8 e RANGING na mesma linha).
// O handle passa a ser criado UMA vez por simbolo e reutilizado; o handle do
// simbolo do grafico continua a ser o da instancia (InitTrendFilter).
//==================================================
#define TREND_SYMBOL_CACHE 64

string g_trendCacheSymbol[TREND_SYMBOL_CACHE];
int    g_trendCacheHandle[TREND_SYMBOL_CACHE];
int    g_trendCacheCount = 0;

//==================================================
// v1.2.207 (11/11/2026) - P1.3602: A CACHE DEIXA DE CONFIAR NO NUMERO
//
// A chave identifica o indicador (tipo|simbolo|periodo|parametro). Se o numero
// gravado na cache ja nao corresponder a essa chave, o numero foi reciclado por
// outro modulo e a entrada e descartada SEM IndicatorRelease - devolve-lo ao
// terminal apagaria o handle de outro indicador. A leitura seguinte cria um
// handle novo. Nenhum limite, lote, alvo, stop, spread, preco, RR ou regra de
// entrada/saida e tocado: muda apenas QUANDO a cache aceita o numero.
//==================================================
string TrendEMAKey(string symbol)
{
   return XAI_HandleKey("EMA", symbol, TrendTF, TREND_EMA_PERIOD);
}

int TrendSymbolHandle(string symbol)
{
   string chave = TrendEMAKey(symbol);

   for(int i = 0; i < g_trendCacheCount; i++)
     {
      if(g_trendCacheSymbol[i] != symbol)
         continue;

      if(XAI_HandleIsOurs(g_trendCacheHandle[i], chave))
         return g_trendCacheHandle[i];

      if(AccountLogGatePodeImprimir(
            "trend_handle_reciclado_" + symbol + "_" +
            IntegerToString((long)__DATETIME__), 300))
         Print("[TREND] HANDLE RECICLADO | ", symbol,
               " | numero=", IntegerToString(g_trendCacheHandle[i]), " | dono=", XAI_HandleOwnerKey(g_trendCacheHandle[i]),
               " | esperado=", chave,
               " | acao=entrada descartada sem IndicatorRelease",
               " | grafico=", _Symbol);

      for(int j = i; j < g_trendCacheCount - 1; j++)
        {
         g_trendCacheSymbol[j] = g_trendCacheSymbol[j + 1];
         g_trendCacheHandle[j] = g_trendCacheHandle[j + 1];
        }

      g_trendCacheCount--;
      g_trendCacheSymbol[g_trendCacheCount] = "";
      g_trendCacheHandle[g_trendCacheCount] = INVALID_HANDLE;

      break;
     }

   if(g_trendCacheCount >= TREND_SYMBOL_CACHE)
      return INVALID_HANDLE;

   // v1.2.152 - P1.113: handle so nasce com a serie do simbolo provada.
   XAI_WaitSeriesReady(symbol, TrendTF);

   int handle = iMA(symbol, TrendTF, TREND_EMA_PERIOD, 0, MODE_EMA, PRICE_CLOSE);

   if(handle == INVALID_HANDLE)
      return INVALID_HANDLE;

   XAI_HandleRegister(handle, chave);

   g_trendCacheSymbol[g_trendCacheCount] = symbol;
   g_trendCacheHandle[g_trendCacheCount] = handle;
   g_trendCacheCount++;

   return handle;
}

void TrendCacheDrop(string symbol)
{
   for(int i = 0; i < g_trendCacheCount; i++)
     {
      if(g_trendCacheSymbol[i] != symbol)
         continue;

      // v1.2.207 - P1.3602: so devolve ao terminal o numero que AINDA e a EMA
      // deste simbolo. Um numero reciclado pertence a outro indicador.
      if(g_trendCacheHandle[i] != INVALID_HANDLE)
        {
         if(XAI_HandleIsOurs(g_trendCacheHandle[i], TrendEMAKey(symbol)))
            XAI_HandleRelease(g_trendCacheHandle[i]);
         else
            XAI_HandleForgetKey(g_trendCacheHandle[i], TrendEMAKey(symbol));
        }

      for(int j = i; j < g_trendCacheCount - 1; j++)
        {
         g_trendCacheSymbol[j] = g_trendCacheSymbol[j + 1];
         g_trendCacheHandle[j] = g_trendCacheHandle[j + 1];
        }

      g_trendCacheCount--;
      g_trendCacheSymbol[g_trendCacheCount] = "";
      g_trendCacheHandle[g_trendCacheCount] = INVALID_HANDLE;

      return;
     }
}

void TrendReleaseSymbolHandles()
{
   for(int i = 0; i < g_trendCacheCount; i++)
     {
      if(g_trendCacheHandle[i] == INVALID_HANDLE)
         continue;

      // v1.2.207 - P1.3602: idem TrendCacheDrop.
      if(XAI_HandleIsOurs(g_trendCacheHandle[i], TrendEMAKey(g_trendCacheSymbol[i])))
         XAI_HandleRelease(g_trendCacheHandle[i]);
      else
         XAI_HandleForgetKey(g_trendCacheHandle[i], TrendEMAKey(g_trendCacheSymbol[i]));

      g_trendCacheSymbol[i] = "";
      g_trendCacheHandle[i] = INVALID_HANDLE;
     }

   g_trendCacheCount = 0;
}

//==================================================
// v1.2.154 - P1.115: PLAUSIBILIDADE DA EMA (LOCAL AO SIMBOLO)
//==================================================

bool TrendEMAImplausivel(double ema, string symbol)
{
   if(ema <= 0.0)
      return false;   // ausencia de leitura nao e leitura suspeita

   if(symbol == "")
      symbol = _Symbol;

   double bid = SymbolInfoDouble(symbol, SYMBOL_BID);

   if(bid <= 0.0)
      return false;   // sem preco do proprio simbolo nao se julga

   return ((MathAbs(ema - bid) / bid) * 100.0 > TREND_EMA_MAX_DEVIATION_PCT);
}

// O handle do simbolo do grafico tambem pode nascer contaminado em OnInit
// (antes de a serie do par existir). Aqui ele e recriado para sarar sozinho.
void TrendChartHandleReset()
{
   // v1.2.207 - P1.3602 / P0-e: recriar o handle do grafico deixa de ser um
   // segundo iMA. A entrada da cache e descartada (devolvendo ao terminal so o
   // numero que ainda seja nosso) e a cache volta a criar UM handle, com a
   // chave registada - o mesmo dono que as leituras multi-simbolo usam. Antes,
   // cada reset criava um numero novo para o mesmo par, ao lado do numero da
   // cache, e nenhum dos dois sabia do outro.
   TrendCacheDrop(_Symbol);

   trendEMAHandle = TrendSymbolHandle(_Symbol);
}

//==================================================
// INIT
//==================================================

bool InitTrendFilter()
{
   // v1.2.152 - P1.113: o timeframe entra no handle, a cache e limpa.
   TrendReleaseSymbolHandles();

   // v1.2.207 - P1.3602 / P0-e: UM DONO UNICO PARA O SIMBOLO DO GRAFICO.
   // O iMA criado aqui era um segundo dono do mesmo par (a cache por simbolo
   // ja tem um para _Symbol) e, ao libertar um dos dois, o outro ficava a
   // pedir CopyBuffer a um numero reciclado. Passa a ser o handle da cache,
   // com chave registada.
   trendEMAHandle = TrendSymbolHandle(_Symbol);

   if(trendEMAHandle == INVALID_HANDLE)
   {
      Print(
         "[TREND] INIT ERROR | Error=",
         GetLastError()
      );

      return false;
   }

   ArrayResize(trendEMABuffer, 3);
   ArraySetAsSeries(trendEMABuffer, true);

   if(LogSessaoPodeImprimir("trend_init_" + _Symbol))
   Print(
      "[TREND] INIT OK | ",
      _Symbol,
      " | TF=",
      EnumToString(TrendTF),
      " | EMA=",
      TREND_EMA_PERIOD
   );

   return true;
}

//==================================================
// GET EMA
//==================================================

bool GetTrendEMA(double &value)
{
      // v1.2.207 - P1.3602: o numero do handle do grafico volta a ser perguntado
   // no momento do USO. Se foi reciclado por outro modulo, a cache e quem
   // decide e devolve um handle com a chave registada.
   if(trendEMAHandle == INVALID_HANDLE ||
      !XAI_HandleIsOurs(trendEMAHandle, TrendEMAKey(_Symbol)))
      trendEMAHandle = TrendSymbolHandle(_Symbol);

   value = 0.0;

   if(trendEMAHandle == INVALID_HANDLE)
      return false;

   if(CopyBuffer(
      trendEMAHandle,
      0,
      0,
      1,
      trendEMABuffer
   ) != 1)
   {
      return false;
   }

   value = trendEMABuffer[0];

   // v1.2.154 - P1.115: leitura impossivel para o proprio simbolo = handle
   // contaminado. Descarta o valor e recria o handle do grafico.
   if(TrendEMAImplausivel(value, _Symbol))
   {
      if(AccountLogGatePodeImprimir("trend_chart_suspeito", 3600))
         Print("[TREND] LEITURA SUSPEITA | ", _Symbol,
               " | EMA=", DoubleToString(value, 5),
               " | bid=", DoubleToString(SymbolInfoDouble(_Symbol, SYMBOL_BID), 5),
               " | handle do grafico RECRIADO (proxima leitura)");

      TrendChartHandleReset();

      // v1.2.198 - P1.3597: recriar o handle NAO cura (o P1.132 mediu que
      // ATRCacheDrop + IndicatorRelease + criacao devolvem o MESMO slot), e
      // devolver 0.0 deixava a familia TREND sem leitura para sempre. A serie
      // de fechos do PROPRIO simbolo, com a guarda de identidade da
      // SeriesIdentity.mqh, e a terceira via.
      double emaDaSerie = XAI_EmaDeFechos(_Symbol, TrendTF, TREND_EMA_PERIOD);

      if(emaDaSerie > 0.0)
      {
         if(AccountLogGatePodeImprimir("trend_chart_serie", 3600))
            Print("[TREND] EMA DA SERIE | ", _Symbol,
                  " | handle provado errado | EMAserie=", DoubleToString(emaDaSerie, 5),
                  " | bid=", DoubleToString(SymbolInfoDouble(_Symbol, SYMBOL_BID), 5),
                  " | devolvido=daSerie");

         value = emaDaSerie;
         return (value > 0.0);
      }

      value = 0.0;

      return false;
   }

   return (value > 0.0);
}

//==================================================
// MULTI SYMBOL
//==================================================

bool GetTrendEMA(
   double &value,
   string symbol
)
{
   value = 0.0;

   if(symbol == "" || symbol == _Symbol)
      return GetTrendEMA(value);

   if(!SymbolSelect(symbol, true))
      return false;

   int handle = TrendSymbolHandle(symbol);   // v1.2.152 - P1.113: handle em cache por simbolo

   if(handle == INVALID_HANDLE)
      return false;

   double buffer[];

   ArraySetAsSeries(buffer, true);

   bool ok = false;

   if(CopyBuffer(
      handle,
      0,
      0,
      1,
      buffer
   ) == 1)
   {
      value = buffer[0];
      ok = (value > 0.0);
   }

   // v1.2.152 (05/11/2026) - P1.113: o handle NAO e libertado na leitura.
   // Criar e libertar no mesmo instante era o que impedia a EMA de aquecer
   // (Error=4022) e deixava TrendBuy/TrendSell sem direcao.
   // v1.2.154 - P1.115: sem leitura, ou com uma EMA impossivel para o PROPRIO
   // simbolo, a entrada da cache e descartada para o par sarar na leitura
   // seguinte. A comparacao com a EMA do grafico foi removida (falso positivo).
   bool suspeito = (ok && TrendEMAImplausivel(value, symbol));

   if(!ok || suspeito)
     {
      if(suspeito && AccountLogGatePodeImprimir("trend_leitura_suspeita_" + symbol, 3600))
         Print("[TREND] LEITURA SUSPEITA | ", symbol,
               " | EMA=", DoubleToString(value, 5),
               " | bid=", DoubleToString(SymbolInfoDouble(symbol, SYMBOL_BID), 5),
               " | desvio acima de ", DoubleToString(TREND_EMA_MAX_DEVIATION_PCT, 0),
               "% | handle DESCARTADO (recriado na proxima leitura)");

      TrendCacheDrop(symbol);
      value = 0.0;
      ok = false;

      // v1.2.198 - P1.3597: mesma terceira via do simbolo do grafico. Sem
      // isto, um par cujo handle esta preso noutra serie ficava sem EMA - e
      // sem EMA nao ha direcao, TrendBuy/TrendSell devolvem false e o sinal
      // morre por defeito de LEITURA, nao por regra.
      double emaDaSerie = XAI_EmaDeFechos(symbol, TrendTF, TREND_EMA_PERIOD);

      if(emaDaSerie > 0.0)
      {
         if(AccountLogGatePodeImprimir("trend_serie_" + symbol, 3600))
            Print("[TREND] EMA DA SERIE | ", symbol,
                  " | handle provado errado | EMAserie=", DoubleToString(emaDaSerie, 5),
                  " | bid=", DoubleToString(SymbolInfoDouble(symbol, SYMBOL_BID), 5),
                  " | devolvido=daSerie | grafico=", _Symbol);

         value = emaDaSerie;
         ok = true;
      }
     }

   return ok;
}

//==================================================
// BUY
//==================================================

bool TrendBuy(string symbol = "")
{
   if(symbol == "")
      symbol = _Symbol;

   double ema = 0.0;

   if(!GetTrendEMA(ema, symbol))
      return false;

   double bid = SymbolInfoDouble(
      symbol,
      SYMBOL_BID
   );

   if(bid <= 0.0)
      return false;

   return (bid > ema);
}

//==================================================
// SELL
//==================================================

bool TrendSell(string symbol = "")
{
   if(symbol == "")
      symbol = _Symbol;

   double ema = 0.0;

   if(!GetTrendEMA(ema, symbol))
      return false;

   double bid = SymbolInfoDouble(
      symbol,
      SYMBOL_BID
   );

   if(bid <= 0.0)
      return false;

   return (bid < ema);
}

//==================================================
// SIGNAL
//==================================================

int GetTrendSignal()
{
   if(TrendBuy())
      return 1;

   if(TrendSell())
      return -1;

   return 0;
}

//==================================================
// DISTANCE
//==================================================

double GetTrendDistance()
{
   double ema = 0.0;

   if(!GetTrendEMA(ema))
      return 0.0;

   double bid = SymbolInfoDouble(
      _Symbol,
      SYMBOL_BID
   );

   if(bid <= 0.0)
      return 0.0;

   double point = SymbolInfoDouble(
      _Symbol,
      SYMBOL_POINT
   );

   if(point <= 0.0)
      return 0.0;

   return NormalizeDouble(
      MathAbs(bid - ema) / point,
      2
   );
}

//==================================================
// RELEASE
//==================================================

void ReleaseTrendFilter()
{
   // v1.2.207 - P1.3602 / P0-e: trendEMAHandle e o numero da cache (Init e
   // reset deixaram de criar um segundo iMA). TrendReleaseSymbolHandles ja o
   // devolve ao terminal se ainda for nosso; libertar outra vez aqui
   // devolveria um numero que ja nao pertence a este programa.
   TrendReleaseSymbolHandles();   // v1.2.152 - P1.113

   trendEMAHandle = INVALID_HANDLE;

   ArrayFree(trendEMABuffer);
}

#endif
