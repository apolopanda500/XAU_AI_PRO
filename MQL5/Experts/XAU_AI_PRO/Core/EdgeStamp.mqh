// XAU_AI_PRO v1.2.341 - EdgeStamp v1.0 (R1b)
//==================================================
// CARIMBO DE RISCO NA ENTRADA - para o EP deixar de ser em USD e passar a ser em R
//==================================================
// PORQUE: o [EDGE] de 17/12/2026 mediu PF e EP em USD (T=102, PF=0.32,
// EP=-0.68 USD) e teve de publicar EP_R=A_MEDIR, porque o historico de deals do
// MT5 NAO guarda o risco com que a posicao nasceu. Sem denominador nao ha R, e
// sem R nao se compara uma perda de 0.20 USD num lote de 0.01 com uma de 2.80
// USD num lote de 0.08.
//
// O QUE FAZ: no instante em que o deal de ENTRADA chega, mede a distancia entre
// o preco de abertura e o STOP LOSS que a posicao tem (o SL de entrada, antes de
// qualquer trailing) e converte-a em USD pela ficha do simbolo. Grava uma linha
// por posicao num CSV. Nao decide nada, nao altera ordem, SL, TP, lote ou risco.
//
// Formato: position_id;symbol;risk_usd;risk_points;sl_price;time
//
// UM DEAL SEM STOP GRAVA risk_usd=0 (e fica registado como tal): ficar sem
// denominador e um facto medido, nao um erro a esconder.
//==================================================
#ifndef EDGE_STAMP_MQH
#define EDGE_STAMP_MQH

#define EDGE_STAMP_FILE      "XAU_AI_PRO\\edge_risk_stamp.csv"
#define EDGE_STAMP_SLOTS     512
#define EDGE_STAMP_REFRESH   300

ulong    g_st_id[EDGE_STAMP_SLOTS];
double   g_st_risk[EDGE_STAMP_SLOTS];
int      g_st_n = 0;
datetime g_st_loaded = 0;

//--------------------------------------------------
// Gravacao: chamada a partir do OnTradeTransaction (deal de entrada).
//--------------------------------------------------
void EdgeStampFromDeal(ulong deal)
{
   if(deal == 0)
      return;

   if(!HistoryDealSelect(deal))
      return;

   if(HistoryDealGetInteger(deal, DEAL_ENTRY) != DEAL_ENTRY_IN)
      return;

   if(HistoryDealGetInteger(deal, DEAL_MAGIC) != MagicNumber)
      return;

   string symbol = HistoryDealGetString(deal, DEAL_SYMBOL);

   if(symbol == "")
      return;

   ulong posId = (ulong)HistoryDealGetInteger(deal, DEAL_POSITION_ID);

   if(posId == 0)
      return;

   double priceOpen = HistoryDealGetDouble(deal, DEAL_PRICE);
   double volume    = HistoryDealGetDouble(deal, DEAL_VOLUME);
   double sl        = 0.0;

   if(PositionSelectByTicket(posId))
     {
      sl     = PositionGetDouble(POSITION_SL);
      volume = PositionGetDouble(POSITION_VOLUME);
     }

   double point     = SymbolInfoDouble(symbol, SYMBOL_POINT);
   double tickSize  = SymbolInfoDouble(symbol, SYMBOL_TRADE_TICK_SIZE);
   double tickValue = SymbolInfoDouble(symbol, SYMBOL_TRADE_TICK_VALUE);

   double riskUsd = 0.0;
   double riskPts = 0.0;

   if(sl > 0.0 && priceOpen > 0.0 && volume > 0.0 &&
      point > 0.0 && tickSize > 0.0 && tickValue > 0.0)
     {
      double dist = MathAbs(priceOpen - sl);
      riskPts = dist / point;
      riskUsd = (dist / tickSize) * tickValue * volume;
     }

   bool novo = false;
   int h = FileOpen(EDGE_STAMP_FILE,
                    FILE_READ|FILE_WRITE|FILE_TXT|FILE_ANSI|FILE_SHARE_READ|FILE_SHARE_WRITE);

   if(h == INVALID_HANDLE)
      return;

   if(FileSize(h) <= 0)
      novo = true;

   FileSeek(h, 0, SEEK_END);

   if(novo)
      FileWriteString(h, "position_id;symbol;risk_usd;risk_points;sl_price;time\r\n");

   FileWriteString(h, StringFormat("%I64u;%s;%.2f;%.1f;%.5f;%s\r\n",
                    posId, symbol, riskUsd, riskPts, sl,
                    TimeToString(TimeCurrent(), TIME_DATE|TIME_SECONDS)));

   FileFlush(h);
   FileClose(h);

   static datetime ultLog = 0;
   bool logar = (ultLog == 0 || (TimeCurrent() - ultLog) >= 3600);
   if(logar)
      ultLog = TimeCurrent();
   if(logar)
      PrintFormat("[EDGE STAMP] %s | posicao=%I64u | risco=%.2f USD em %.0f pts | sl=%.5f | fonte=SL de entrada",
                  symbol, posId, riskUsd, riskPts, sl);
}

//--------------------------------------------------
// Leitura: devolve o risco carimbado da posicao (0 = sem carimbo / sem stop).
// Recarrega no maximo 1x/300 s.
//--------------------------------------------------
void EdgeStampLoad()
{
   datetime agora = TimeCurrent();

   if(g_st_loaded > 0 && (agora - g_st_loaded) < EDGE_STAMP_REFRESH)
      return;

   g_st_loaded = agora;
   g_st_n = 0;

   int h = FileOpen(EDGE_STAMP_FILE, FILE_READ|FILE_TXT|FILE_ANSI|FILE_SHARE_READ|FILE_SHARE_WRITE);

   if(h == INVALID_HANDLE)
      return;

   while(!FileIsEnding(h) && g_st_n < EDGE_STAMP_SLOTS)
     {
      string linha = FileReadString(h);

      if(StringLen(linha) < 5 || StringFind(linha, "position_id") == 0)
         continue;

      string p[6];
      int    np = StringSplit(linha, ';', p);

      if(np < 3)
         continue;

      g_st_id[g_st_n]   = (ulong)StringToInteger(p[0]);
      g_st_risk[g_st_n] = StringToDouble(p[2]);
      g_st_n++;
     }

   FileClose(h);
}

double EdgeStampRiskOf(ulong positionId)
{
   if(positionId == 0)
      return(0.0);

   EdgeStampLoad();

   for(int i = 0; i < g_st_n; i++)
      if(g_st_id[i] == positionId)
         return(g_st_risk[i]);

   return(0.0);
}

#endif
