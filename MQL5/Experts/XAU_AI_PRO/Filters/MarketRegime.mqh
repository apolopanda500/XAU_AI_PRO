// XAU_AI_PRO v1.2.9
#ifndef MARKETREGIME_MQH
#define MARKETREGIME_MQH

//==================================================
// MARKET REGIME (SUBSTITUTO do antigo MarketAnalyzer)
//
// ANTES (orfaos): MarketRegime.mqh criava handles
// iMA proprios (MarketMAFastPeriod/MarketMASlowPeriod)
// duplicando FastEMA/SlowEMA e TrendFilter, com guard
// errado (MARKETANALYZER_MQH).
//
// AGORA: camada de leitura de regime SEM handles e SEM
// inputs proprios. Reutiliza os modulos ativos:
//   - TrendFilter  -> direcao (EMA200 H1, multi-symbol)
//   - VolatilityFilter (ATR) -> volatilidade
//   - ADX          -> forca da tendencia
//==================================================

#include "../Core/Config.mqh"
#include "../Filters/TrendFilter.mqh"
#include "../Indicators/VolatilityFilter.mqh"
#include "../Indicators/ADX.mqh"

//==================================================
// REGIME ENUM
//==================================================

enum MarketRegimeType
{
   REGIME_NONE       = 0,
   REGIME_TREND_UP   = 1,
   REGIME_TREND_DOWN = -1
};

//==================================================
// DIRECAO DA TENDENCIA (via TrendFilter - EMA200 H1)
//==================================================

MarketRegimeType GetMarketRegime(string symbol="")
{
   if(symbol=="")
      symbol=_Symbol;

   if(TrendBuy(symbol))
      return REGIME_TREND_UP;

   if(TrendSell(symbol))
      return REGIME_TREND_DOWN;

   return REGIME_NONE;
}

//==================================================
// FORCA DA TENDENCIA (via ADX)
//==================================================

bool IsStrongTrend(string symbol="", double minADX=20.0)
{
   if(symbol=="")
      symbol=_Symbol;

   double adx = GetADX(symbol);

   if(adx < 0.0)
      return false;

   return (adx >= minADX);
}

//==================================================
// VOLATILIDADE (ATR como % do preco)
// Percentual do preco -> comparavel entre simbolos
// (ouro, FX, indices, crypto), diferente de pontos fixos.
//==================================================

double MarketVolatilityPercent(string symbol="")
{
   if(symbol=="")
      symbol=_Symbol;

   double atr = GetATR(symbol);
   double price = SymbolInfoDouble(symbol, SYMBOL_BID);

   if(atr <= 0.0 || price <= 0.0)
      return -1.0;

   return (atr / price) * 100.0;
}

//==================================================
// VOLATILIDADE SAUDAVEL (dentro da faixa)
// A faixa vem de INPUTS (Core/Config.mqh): MinHealthyAtrPct / MaxHealthyAtrPct
//
// v1.2.248 (30/11/2026) - P1.3610: A BANDA MEDIA O INSTRUMENTO, NAO O MERCADO.
// MEDIDO a 30/11/2026 entre 09:32 e 09:49, build v1.2.247, 13 graficos em M5:
// USDCAD ATR%=0.02, GBPUSD 0.03, EURUSD 0.03, NZDUSD 0.04, XAUUSD 0.13. O piso
// era 0.05% (calibrado para o ouro): todos os pares de FX ficavam abaixo dele e
// todos os sinais morriam em
//   [VALIDATION] BLOCK | VOLATILITY/REGIME | USDCAD | Regime=TREND_UP
// com o regime PRESENTE e o ADX acima do minimo - o regime nunca foi o culpado
// desta linha, a banda era. Os argumentos passam a ser opcionais com sentinela
// negativa: quem chama sem valores (ValidationEngine e MarketIntelligence) usa
// os inputs; quem chama com valores explicitos continua a mandar. ATR sem
// leitura continua a recusar (MarketVolatilityPercent devolve -1).
//==================================================

//==================================================
// v1.2.261 (02/12/2026) - P1.3690: "SEM LEITURA" NAO E VETO DE MERCADO
//
// MEDIDO no journal do expert das 13:09-14:45 de 02/12/2026 (build v1.2.260,
// 12 graficos M5, conta MetaQuotes-Demo): cada reload abria a sessao com
//   [VALIDATION] BLOCK | VOLATILITY/REGIME | <par> | ATR%=-1.00
// e -1.00 nao e volatilidade: e o sentinela de "sem leitura" de
// MarketVolatilityPercent, devolvido quando GetATR entrega 0.0. A causa
// medida e aquecimento - o handle do ATR nasce e e lido no mesmo ciclo, e o
// MT5 calcula de forma assincrona -, portanto as primeiras decisoes de cada
// instancia caiam no ramo fail-closed de IsGoodMarket e apareciam no journal
// como veto de regime, mandando o operador olhar para o mercado em vez do
// terminal.
// Esta funcao devolve true enquanto o simbolo esta dentro da janela de
// aquecimento contada a partir da PRIMEIRA vez que foi visto. Fora dela o
// comportamento volta a ser o de sempre (fail-closed): um simbolo que nunca
// leia ATR volta a bloquear. E um adiamento com prazo, nao um fail-open.
// Nenhum limite, lote, alvo, stop, spread, preco ou parametro de risco muda.
//==================================================
#define ATR_AQUEC_MAX_SIMBOLOS 64
#define ATR_AQUEC_JANELA_SEC   180

bool ATRSemLeituraEmAquecimento(string symbol, int janelaSec = ATR_AQUEC_JANELA_SEC)
  {
   if(symbol == "")
      symbol = _Symbol;

   static string   s_simbolo[ATR_AQUEC_MAX_SIMBOLOS];
   static datetime s_primeira[ATR_AQUEC_MAX_SIMBOLOS];
   static int      s_total = 0;

   datetime agora = TimeCurrent();

   for(int i = 0; i < s_total; i++)
     {
      if(s_simbolo[i] != symbol)
         continue;

      if(s_primeira[i] <= 0)
         s_primeira[i] = agora;

      long decorrido = (long)agora - (long)s_primeira[i];

      return(decorrido <= (long)janelaSec);
     }

   // Sem vaga na tabela: nao ha como provar aquecimento -> fail-closed.
   if(s_total >= ATR_AQUEC_MAX_SIMBOLOS)
      return(false);

   s_simbolo[s_total]  = symbol;
   s_primeira[s_total] = agora;
   s_total++;

   return(true);
  }

bool IsHealthyVolatility(string symbol="", double minPct=-1.0, double maxPct=-1.0)
{
   if(symbol=="")
      symbol=_Symbol;

   double vol = MarketVolatilityPercent(symbol);

   if(vol < 0.0)
      return false;

   if(minPct < 0.0)
      minPct = MinHealthyAtrPct;

   if(maxPct < 0.0)
      maxPct = MaxHealthyAtrPct;

   return (vol >= minPct && vol <= maxPct);
}

//==================================================
// QUALIDADE DE MERCADO
// Tendencia presente + volatilidade saudavel
// (equivalente funcional do antigo IsGoodMarket)
//==================================================

bool IsGoodMarket(string symbol="")
{
   if(symbol=="")
      symbol=_Symbol;

   if(GetMarketRegime(symbol) == REGIME_NONE)
      return false;

   if(!IsHealthyVolatility(symbol))
      return false;

   return true;
}

//==================================================
// NOME LEGIVEL
//==================================================

string MarketRegimeToString(MarketRegimeType regime)
{
   if(regime == REGIME_TREND_UP)
      return "TREND_UP";

   if(regime == REGIME_TREND_DOWN)
      return "TREND_DOWN";

   return "RANGING";
}

#endif
