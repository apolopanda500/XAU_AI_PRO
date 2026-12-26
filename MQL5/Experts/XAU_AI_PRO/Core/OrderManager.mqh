// XAU_AI_PRO v1.2.9
#ifndef ORDERMANAGER_MQH
#define ORDERMANAGER_MQH

#include <Trade/Trade.mqh>
#include "../Core/Config.mqh"

extern CTrade trade;

//==================================================
// INIT
//==================================================

void InitOrderManager()
{
   trade.SetExpertMagicNumber(MagicNumber);
   trade.SetDeviationInPoints(Slippage);
   trade.LogLevel(LOG_LEVEL_ERRORS);   // v1.2.55 (P1.32): so erros da biblioteca
}

//==================================================
// BUY
//==================================================

bool OpenBuy(string symbol,double lot)
{
   if(symbol=="")
      return false;

   if(lot<=0)
      return false;

   double ask=
      SymbolInfoDouble(symbol,SYMBOL_ASK);

   double point=
      SymbolInfoDouble(symbol,SYMBOL_POINT);
   if(point<=0)
      point=_Point;

   double sl=0;
   double tp=0;

   // CORRIGIDO 11/11/2026 (P0): o stop NAO se deriva do risco em dinheiro.
   //
   // Antes, quando RiscoPorTradeUsd()>0, este bloco convertia o risco
   // configurado na DISTANCIA do stop (quantos pontos valem N USD neste lote).
   // MEDIDO: com o valor por ponto de XAUUSD 10x abaixo do real isso dava
   // 2435 pontos; depois da correcao daria 243. Nenhum dos dois e o stop - o
   // stop e uma decisao de mercado (StopLossPoints / ATR), nao o resto de uma
   // divisao por risco. O caminho VIVO (ExecutionEngine) nunca usou esta
   // derivacao: usa slBase, e o deal 11353977782 saiu com 300 pontos exatos.
   // Aqui fica a MESMA regra do caminho vivo, para que um chamador futuro nao
   // herde o defeito. Verificado 11/11/2026: esta funcao nao tem chamador.
   double slPontos=(double)StopLossPoints;
   double tpPontos=(double)TakeProfitPoints;

   if(slPontos>0.0)
      sl=NormalizeDouble(
         ask-(slPontos*point),
         (int)SymbolInfoInteger(symbol,SYMBOL_DIGITS)
      );

   if(tpPontos>0.0)
      tp=NormalizeDouble(
         ask+(tpPontos*point),
         (int)SymbolInfoInteger(symbol,SYMBOL_DIGITS)
      );

   bool result=
      trade.Buy(
         lot,
         symbol,
         ask,
         sl,
         tp,
         TradeComment
      );

   if(!result)
   {
      Print(
         "BUY ERROR ",
         symbol,
         " | ",
         trade.ResultRetcode(),
         " | ",
         trade.ResultRetcodeDescription()
      );
   }

   return result;
}

//==================================================
// SELL
//==================================================

bool OpenSell(string symbol,double lot)
{
   if(symbol=="")
      return false;

   if(lot<=0)
      return false;

   double bid=
      SymbolInfoDouble(symbol,SYMBOL_BID);

   double point=
      SymbolInfoDouble(symbol,SYMBOL_POINT);
   if(point<=0)
      point=_Point;

   double sl=0;
   double tp=0;

   // CORRIGIDO 11/11/2026 (P0): mesma regra do lado da compra, acima - o stop
   // vem de StopLossPoints, nunca do risco em dinheiro.
   // Verificado 11/11/2026: esta funcao nao tem chamador.
   double slPontos=(double)StopLossPoints;
   double tpPontos=(double)TakeProfitPoints;

   if(slPontos>0.0)
      sl=NormalizeDouble(
         bid+(slPontos*point),
         (int)SymbolInfoInteger(symbol,SYMBOL_DIGITS)
      );

   if(tpPontos>0.0)
      tp=NormalizeDouble(
         bid-(tpPontos*point),
         (int)SymbolInfoInteger(symbol,SYMBOL_DIGITS)
      );

   bool result=
      trade.Sell(
         lot,
         symbol,
         bid,
         sl,
         tp,
         TradeComment
      );

   if(!result)
   {
      Print(
         "SELL ERROR ",
         symbol,
         " | ",
         trade.ResultRetcode(),
         " | ",
         trade.ResultRetcodeDescription()
      );
   }

   return result;
}

//==================================================
// CLOSE POSITION
//==================================================

bool ClosePosition(string symbol)
{
   for(int i = PositionsTotal() - 1; i >= 0; i--)
   {
      ulong ticket = PositionGetTicket(i);
      if(ticket == 0)
         continue;

      if(!PositionSelectByTicket(ticket))
         continue;

      if(PositionGetString(POSITION_SYMBOL) != symbol)
         continue;

      if(PositionGetInteger(POSITION_MAGIC) != MagicNumber)
         continue;

      return trade.PositionClose(ticket);
   }

   return false;
}

#endif