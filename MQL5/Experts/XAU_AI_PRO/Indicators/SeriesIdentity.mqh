// XAU_AI_PRO v1.2.198
#ifndef SERIESIDENTITY_MQH
#define SERIESIDENTITY_MQH

//==================================================
// v1.2.198 (10/11/2026) - P1.3597: A IDENTIDADE E JULGADA NOS DADOS
//
// MEDIDO no journal do expert a 10/11/2026, build v1.2.196/v1.2.197, perfil
// XAU_AI_PRO_15CHARTS_Q071, conta 113568614. O MESMO valor errado servido a
// familias de indicadores diferentes, para o MESMO simbolo:
//   15:08:50 [SIGNAL] SEM LEITURA | USDCOP | quem mediu=USDSGD |
//            EMAfast=54641.68943 | EMAslow=58284.59332 | bid=3312.72000
//   15:52:39 [ATR] SERIE OK | USDBRL | atrSerie=61.4697 | grafico=USDJPY
//   15:52:38 [ATR] LEITURA SUSPEITA | USDBRL | ATR=3015.1904 | preco=5.6207
//            | handle=10 | barsCalc=2228 | barrasSerie=24872
//   [TREND] LEITURA SUSPEITA | USDBRL | EMA=3015.19041 | bid=5.62020
// As tres familias liam o MESMO numero (3015.1904) e as duas funcoes de
// serie devolviam valores que nao pertencem ao simbolo pedido (61.4697,
// 54641.68) porque CopyRates/CopyClose de um par estrangeiro, dentro do
// contexto de um expert, tambem pode devolver a serie de outro instrumento.
//
// Ate aqui cada familia julgava a IDENTIDADE DO HANDLE (numero do slot) ou
// comparava o valor com o do grafico. O slot e reciclado pelo terminal
// (P1.123) e a comparacao com o grafico da falsos positivos (P1.115), logo
// nenhuma das duas provas e estavel. O sinal que e SEMPRE observavel e o
// PRECO: o ultimo fecho da serie copiada tem de estar perto do preco actual
// do PROPRIO simbolo, seja qual for o indicador, o timeframe ou o contexto.
// E essa a prova que passa a ser exigida aqui.
//
// Nenhum limite, lote, alvo, stop, spread, preco, RR, regra de entrada ou de
// saida, ou parametro de risco e alterado: muda apenas de ONDE vem o valor de
// um indicador quando a serie provada nao e a do simbolo.
//==================================================

#define XAI_IDENT_TOL_PCT 20.0

// O ultimo fecho da serie copiada pertence a 'symbol'?
// Devolve true quando nao ha preco para julgar: a ausencia de preco nao e
// prova de contaminacao, e recusar sem prova cegaria o simbolo.
bool XAI_FechoPertenceAoSimbolo(const string symbol, const double ultimoFecho,
                                const double tolPct = XAI_IDENT_TOL_PCT)
{
   if(symbol == "")
      return false;

   if(ultimoFecho <= 0.0)
      return false;

   double bid = SymbolInfoDouble(symbol, SYMBOL_BID);

   if(bid <= 0.0)
     {
      MqlTick tick;
      if(SymbolInfoTick(symbol, tick))
         bid = tick.bid;
     }

   if(bid <= 0.0)
      return true;

   return(((MathAbs(ultimoFecho - bid) / bid) * 100.0) <= tolPct);
}

// EMA semeada por SMA sobre os fechos do PROPRIO simbolo, sem handle nenhum,
// com a guarda de identidade aplicada ao ultimo fecho e ao resultado.
// Devolve 0.0 quando a serie nao e do simbolo ou quando nao ha fechos
// suficientes - o consumidor trata 0.0 como sem leitura, como sempre tratou.
double XAI_EmaDeFechos(const string symbol, const ENUM_TIMEFRAMES tf,
                       const int periodo, const double precoRef = 0.0)
{
   if(symbol == "" || periodo < 2)
      return 0.0;

   ENUM_TIMEFRAMES tfUso = tf;

   if(tfUso == PERIOD_CURRENT)
      tfUso = (ENUM_TIMEFRAMES)Period();

   if((int)tfUso < 2)
      return 0.0;

   // Janela curta de proposito: a EMA tem peso decrescente, (1-k)^n com
   // k = 2/(periodo+1); para 200 periodos e 810 barras o residuo da semente
   // SMA e (199/201)^610 ~ 2e-3, suficiente para a direcao e para a banda.
   int precisos = periodo * 4 + 10;

   if(precisos > 2000)
      precisos = 2000;

   double fechos[];
   ArraySetAsSeries(fechos, false);

   int copiadas = CopyClose(symbol, tfUso, 0, precisos, fechos);

   if(copiadas < periodo + 2)
      return 0.0;

   double ref = precoRef;

   if(ref <= 0.0)
      ref = SymbolInfoDouble(symbol, SYMBOL_BID);

   // v1.2.198 - P1.3597: o fecho mais recente tem de ser o preco deste simbolo.
   double ultimoFecho = fechos[copiadas - 1];

   if(ref > 0.0 && !XAI_FechoPertenceAoSimbolo(symbol, ultimoFecho, XAI_IDENT_TOL_PCT))
      return 0.0;

   double soma = 0.0;

   for(int i = 0; i < periodo; i++)
      soma += fechos[i];

   double ema = soma / (double)periodo;
   double k   = 2.0 / (double)(periodo + 1);

   for(int i = periodo; i < copiadas; i++)
      ema = fechos[i] * k + ema * (1.0 - k);

   if(ema <= 0.0)
      return 0.0;

   if(ref > 0.0 && ((MathAbs(ema - ref) / ref) * 100.0) > XAI_IDENT_TOL_PCT)
      return 0.0;

   return ema;
}

#endif
