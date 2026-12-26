//+------------------------------------------------------------------+
//| PROJETO: Copilot Ultra 3D System (Adaptador MT5 / EA)            |
//| DESENVOLVEDOR & AUTOR: Henrique De Carvalho                      |
//| CONTATO / WHATSAPP: +55 (21) 98315-8911                          |
//| E-MAIL: rickjax123@gmail.com                                     |
//| PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS |
//+------------------------------------------------------------------+
// Consome a fila de ordens do Hub na nuvem: GET /mt5/pull (x-token).
// Configure em Ferramentas > Opções > Expert Advisors:
//   - Permitir WebRequest para: https://copilot-ultra-3d-hub.onrender.com
//   - Preencher ApiToken com o mesmo COPILOT_TOKEN do hub.

#property strict
#include <Trade\Trade.mqh>

CTrade trade;

input string HubURL                  = "https://copilot-ultra-3d-hub.onrender.com"; // URL base do hub (sem /mt5/pull)
input string ApiToken                = "";   // COPILOT_TOKEN (igual ao do hub) — OBRIGATÓRIO
input double PerdaMaximaDiariaReais  = 500.0;
input int    MaxPosicoesSimultaneas  = 3;
input int    PollMs                  = 1000; // intervalo de consulta à fila (ms)

double saldoInicialDia = 0;
int     diaReferencia    = -1;

void ResetarDiaSeNecessario()
{
   MqlDateTime dt;
   TimeCurrent(dt);
   int diaAtual = dt.year * 1000 + dt.day_of_year;
   if(diaAtual != diaReferencia)
   {
      diaReferencia = diaAtual;
      saldoInicialDia = AccountInfoDouble(ACCOUNT_BALANCE);
      Print("Copilot MT5: baseline diário resetado. Saldo=", saldoInicialDia);
   }
}

//+------------------------------------------------------------------+
int OnInit()
{
   trade.SetAsyncMode(true);
   ResetarDiaSeNecessario();
   EventSetMillisecondTimer(MathMax(200, PollMs));
   Print("Copilot MT5 Adapter ativo. Hub=", HubURL);
   return(INIT_SUCCEEDED);
}
//+------------------------------------------------------------------+
void OnDeinit(const int reason)
{
   EventKillTimer();
}
//+------------------------------------------------------------------+
void OnTick()
{
   ResetarDiaSeNecessario();
   VerificarBlindagemFinanceira();
}
//+------------------------------------------------------------------+
void OnTimer()
{
   ResetarDiaSeNecessario();
   VerificarBlindagemFinanceira();
   ConsultarFila();
}
//+------------------------------------------------------------------+
void ConsultarFila()
{
   if(StringLen(ApiToken) == 0) return; // sem token não consulta

   string url = HubURL;
   // garante que chamamos o endpoint correto da fila
   if(StringFind(url, "/mt5/pull") < 0)
   {
      if(StringSubstr(url, StringLen(url)-1, 1) == "/")
         url = StringSubstr(url, 0, StringLen(url)-1);
      url = url + "/mt5/pull";
   }

   char   post[];
   char   result[];
   string result_headers;
   string headers = "x-token: " + ApiToken + "\r\n";

   ResetLastError();
   int res = WebRequest("GET", url, headers, 5000, post, result, result_headers);
   if(res == -1)
   {
      // Erro comum: URL não liberada em Ferramentas>Opções>Expert Advisors>WebRequest
      // Print("WebRequest falhou: ", GetLastError());
      return;
   }
   if(res != 200) return;

   string json = CharArrayToString(result);
   if(StringLen(json) == 0) return;
   // Resposta ociosa: {"status":"IDLE"}
   if(StringFind(json, "IDLE") >= 0) return;
   if(StringFind(json, "acao") < 0 && StringFind(json, "\"acao\"") < 0) return;

   string acao  = ExtrairJson(json, "acao");
   string ativo = ExtrairJson(json, "ativo");
   double vol   = StringToDouble(ExtrairJson(json, "volume"));
   int    sl    = (int)StringToInteger(ExtrairJson(json, "sl_pontos"));
   int    tp    = (int)StringToInteger(ExtrairJson(json, "tp_pontos"));

   if(StringLen(acao) > 0)
      ExecutarDireto(acao, ativo, vol, sl, tp);
}
//+------------------------------------------------------------------+
double NormalizarVolume(string ativo, double vol)
{
   double minLot  = SymbolInfoDouble(ativo, SYMBOL_VOLUME_MIN);
   double maxLot  = SymbolInfoDouble(ativo, SYMBOL_VOLUME_MAX);
   double stepLot = SymbolInfoDouble(ativo, SYMBOL_VOLUME_STEP);
   if(minLot <= 0) minLot = 0.01;
   if(maxLot <= 0) maxLot = 100.0;
   if(stepLot <= 0) stepLot = minLot;
   if(vol <= 0.0) vol = minLot;
   vol = MathMax(minLot, MathMin(maxLot, vol));
   // arredonda para o step permitido pelo símbolo
   vol = MathFloor(vol / stepLot) * stepLot;
   if(vol < minLot) vol = minLot;
   return NormalizeDouble(vol, 4);
}

void ExecutarDireto(string acao, string ativo, double vol, int sl_pts, int tp_pts)
{
   if(acao == "CLOSE_ALL")
   {
      FecharTodasPosicoes();
      return;
   }
   if(StringLen(ativo) == 0) return;

   if(!SymbolSelect(ativo, true)) return;
   double point = SymbolInfoDouble(ativo, SYMBOL_POINT);
   if(point <= 0.0) return;
   vol = NormalizarVolume(ativo, vol);

   if(acao == "BUY")
   {
      double ask = SymbolInfoDouble(ativo, SYMBOL_ASK);
      double sl  = (sl_pts > 0) ? ask - sl_pts * point : 0.0;
      double tpv = (tp_pts > 0) ? ask + tp_pts * point : 0.0;
      trade.Buy(vol, ativo, ask, sl, tpv, "Copilot Ultra");
   }
   else if(acao == "SELL")
   {
      double bid = SymbolInfoDouble(ativo, SYMBOL_BID);
      double sl  = (sl_pts > 0) ? bid + sl_pts * point : 0.0;
      double tpv = (tp_pts > 0) ? bid - tp_pts * point : 0.0;
      trade.Sell(vol, ativo, bid, sl, tpv, "Copilot Ultra");
   }
}
//+------------------------------------------------------------------+
void VerificarBlindagemFinanceira()
{
   double equity = AccountInfoDouble(ACCOUNT_EQUITY);
   bool limitePerda = (PerdaMaximaDiariaReais > 0.0 && (equity - saldoInicialDia) <= -MathAbs(PerdaMaximaDiariaReais));
   bool limitePos   = (MaxPosicoesSimultaneas > 0 && PositionsTotal() > MaxPosicoesSimultaneas);
   if(limitePerda || limitePos)
   {
      FecharTodasPosicoes();
      ExpertRemove();
   }
}
//+------------------------------------------------------------------+
void FecharTodasPosicoes()
{
   for(int i = PositionsTotal() - 1; i >= 0; i--)
   {
      ulong ticket = PositionGetTicket(i);
      if(PositionSelectByTicket(ticket))
         trade.PositionClose(ticket);
   }
}
//+------------------------------------------------------------------+
// Extrai valor simples de JSON plano {"chave":"valor"} ou {"chave":123}
string ExtrairJson(string json, string chave)
{
   string padrao = "\"" + chave + "\"";
   int inicio = StringFind(json, padrao);
   if(inicio < 0) return "";
   inicio = StringFind(json, ":", inicio);
   if(inicio < 0) return "";
   inicio++;

   // pula espaços
   while(inicio < StringLen(json))
   {
      ushort c = StringGetCharacter(json, inicio);
      if(c != ' ' && c != '\t' && c != '\r' && c != '\n') break;
      inicio++;
   }
   if(inicio >= StringLen(json)) return "";

   bool quoted = (StringGetCharacter(json, inicio) == '"');
   if(quoted) inicio++;

   int fim = inicio;
   while(fim < StringLen(json))
   {
      ushort c = StringGetCharacter(json, fim);
      if(quoted)
      {
         if(c == '"') break;
      }
      else
      {
         if(c == ',' || c == '}' || c == ' ' || c == '\r' || c == '\n' || c == '\t') break;
      }
      fim++;
   }
   if(fim <= inicio) return "";
   return StringSubstr(json, inicio, fim - inicio);
}
//+------------------------------------------------------------------+
