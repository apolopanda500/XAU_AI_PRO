//+------------------------------------------------------------------+
//|                                      CopilotChartPainter.mq5     |
//|              Copilot Ultra 3D System - Pintor de setups do mascote|
//+------------------------------------------------------------------+
//| PT: Consome GET /grafico/pull?simbolo=<ativo> do Hub na nuvem e    |
//|     desenha no grafico do MT5 o cenario montado pelo mascote do    |
//|     app Android: zona de risco, zona de retorno, entrada, stop,    |
//|     alvos 1/2 e o racional da IA.                                  |
//|                                                                   |
//| IMPORTANTE: nao envia ordens. Apenas desenha objetos graficos.     |
//|                                                                   |
//| Configure em Ferramentas > Opcoes > Expert Advisors:               |
//|   - Permitir WebRequest para https://copilot-ultra-3d-hub.onrender.com |
//|   - InpToken = mesmo COPILOT_TOKEN configurado no Hub.             |
//| Anexe este EA no grafico do ativo que o app esta monitorando.      |
//+------------------------------------------------------------------+
#property copyright "Copilot Ultra 3D System"
#property version   "1.00"
#property strict
#property description "Desenha no MT5 os setups montados pelo mascote do app (via Hub)."

input string InpHubUrl          = "https://copilot-ultra-3d-hub.onrender.com"; // URL base do Hub
input string InpToken           = "";      // COPILOT_TOKEN (obrigatorio para consultar)
input int    InpPollMs          = 1500;    // Intervalo de consulta ao Hub (ms)
input string InpPrefixo         = "CP_IA_";// Prefixo dos objetos criados
input int    InpBarrasProjecao  = 36;      // Quantas velas a projecao avanca
input bool   InpDesenharTexto   = true;    // Escrever o racional no grafico
input bool   InpLimparAoRemover = false;   // Apagar os objetos ao remover o EA
input bool   InpMostrarAlerta   = true;    // Alerta ao receber um novo setup

string g_ultimoId = "";

//+------------------------------------------------------------------+
int OnInit()
{
   if(StringLen(InpToken) == 0)
      Print("CopilotChartPainter: InpToken vazio - o Hub vai recusar (401).");
   if(StringFind(InpHubUrl, "http") != 0)
      Print("CopilotChartPainter: InpHubUrl invalida. Use https://copilot-ultra-3d-hub.onrender.com");

   EventSetMillisecondTimer((int)MathMax(400, InpPollMs));
   DesenharCabecalho();
   Print("CopilotChartPainter ativo em ", _Symbol, " | Hub=", InpHubUrl);
   return(INIT_SUCCEEDED);
}
//+------------------------------------------------------------------+
void OnDeinit(const int reason)
{
   EventKillTimer();
   if(InpLimparAoRemover)
      ApagarObjetos();
}
//+------------------------------------------------------------------+
void OnTimer()
{
   ConsultarERedesenhar();
}
//+------------------------------------------------------------------+
void ConsultarERedesenhar()
{
   if(StringLen(InpToken) == 0)
      return;

   string url = InpHubUrl;
   if(StringFind(url, "/grafico/pull") < 0)
   {
      if(StringSubstr(url, StringLen(url) - 1, 1) == "/")
         url = StringSubstr(url, 0, StringLen(url) - 1);
      url = url + "/grafico/pull";
   }
   url = url + "?simbolo=" + _Symbol;

   char   post[];
   char   result[];
   string result_headers;
   string headers = "x-token: " + InpToken + "\r\n";

   ResetLastError();
   int res = WebRequest("GET", url, headers, 5000, post, result, result_headers);
   if(res == -1)
      return; // URL nao liberada em Ferramentas > Opcoes > Expert Advisors > WebRequest
   if(res != 200)
   {
      if(res == 401)
         Print("CopilotChartPainter: token recusado pelo Hub (401).");
      return;
   }

   string json = CharArrayToString(result);
   if(StringLen(json) == 0)
      return;
   if(StringFind(json, "IDLE") >= 0)
      return;

   string id = ExtrairJson(json, "id");
   if(StringLen(id) > 0 && id == g_ultimoId)
      return;

   string acao = ExtrairJson(json, "acao");
   if(StringLen(acao) == 0)
      return;

   if(acao == "LIMPAR")
   {
      ApagarObjetos();
      g_ultimoId = id;
      Print("CopilotChartPainter: cenario limpo em ", _Symbol);
      return;
   }

   double entrada = StringToDouble(ExtrairJson(json, "entrada"));
   double stop    = StringToDouble(ExtrairJson(json, "stop"));
   double alvo1   = StringToDouble(ExtrairJson(json, "alvo1"));
   double alvo2   = StringToDouble(ExtrairJson(json, "alvo2"));
   string direcao = ExtrairJson(json, "direcao");
   string nome    = ExtrairJson(json, "nome");
   string racional = ExtrairJson(json, "racional");
   string confianca = ExtrairJson(json, "confianca");
   string rr1     = ExtrairJson(json, "rr1");
   string rr2     = ExtrairJson(json, "rr2");

   if(entrada <= 0.0 || stop <= 0.0 || alvo1 <= 0.0)
   {
      Print("CopilotChartPainter: setup incompleto recebido. entrada=", entrada, " stop=", stop);
      return;
   }

   DesenharSetup(direcao, nome, entrada, stop, alvo1, alvo2, confianca, rr1, rr2, racional);
   g_ultimoId = id;

   if(InpMostrarAlerta)
      Alert("Copilot IA: ", direcao, " ", _Symbol, " | entrada ", DoubleToString(entrada, _Digits),
            " | stop ", DoubleToString(stop, _Digits), " | alvo1 ", DoubleToString(alvo1, _Digits));

   Print("CopilotChartPainter: cenario ", direcao, " desenhado em ", _Symbol, " id=", id);
}
//+------------------------------------------------------------------+
void DesenharCabecalho()
{
   string nome = InpPrefixo + "HEADER";
   if(ObjectFind(0, nome) < 0)
      ObjectCreate(0, nome, OBJ_LABEL, 0, 0, 0);
   ObjectSetInteger(0, nome, OBJPROP_CORNER, CORNER_LEFT_UPPER);
   ObjectSetInteger(0, nome, OBJPROP_XDISTANCE, 12);
   ObjectSetInteger(0, nome, OBJPROP_YDISTANCE, 18);
   ObjectSetInteger(0, nome, OBJPROP_COLOR, clrAqua);
   ObjectSetInteger(0, nome, OBJPROP_FONTSIZE, 9);
   ObjectSetString(0, nome, OBJPROP_FONT, "Consolas");
   ObjectSetString(0, nome, OBJPROP_TEXT, "COPILOT IA - aguardando cenário do mascote...");
   ObjectSetInteger(0, nome, OBJPROP_SELECTABLE, false);
}
//+------------------------------------------------------------------+
void DesenharSetup(string direcao, string nome, double entrada, double stop,
                   double alvo1, double alvo2, string confianca,
                   string rr1, string rr2, string racional)
{
   ApagarObjetos();

   bool compra = (direcao == "COMPRA");
   bool venda  = (direcao == "VENDA");
   color corEntrada = clrWhite;
   color corStop    = clrTomato;
   color corAlvo    = clrLimeGreen;
   color corZonaRisco  = C'70,20,20';
   color corZonaRetorno = C'15,60,35';

   datetime t1 = TimeCurrent() - PeriodSeconds() * 2;
   datetime t2 = TimeCurrent() + PeriodSeconds() * (int)MathMax(5, InpBarrasProjecao);

   // Zonas (retangulos atras das velas)
   CriarRetangulo("ZONA_RISCO", t1, entrada, t2, stop, corZonaRisco);
   CriarRetangulo("ZONA_RETORNO", t1, entrada, t2, alvo1, corZonaRetorno);

   // Linhas de niveis
   CriarHLine("ENTRADA", entrada, corEntrada, STYLE_SOLID, 2);
   CriarHLine("STOP", stop, corStop, STYLE_DASH, 1);
   CriarHLine("ALVO1", alvo1, corAlvo, STYLE_DASH, 1);
   if(alvo2 > 0.0)
      CriarHLine("ALVO2", alvo2, clrMediumSeaGreen, STYLE_DOT, 1);

   // Etiquetas de preco do lado direito
   CriarTexto("TXT_ENTRADA", t2, entrada, "ENTRADA " + DoubleToString(entrada, _Digits), corEntrada, 9);
   CriarTexto("TXT_STOP", t2, stop, "STOP " + DoubleToString(stop, _Digits), corStop, 9);
   CriarTexto("TXT_ALVO1", t2, alvo1, "TP1 " + DoubleToString(alvo1, _Digits), corAlvo, 9);
   if(alvo2 > 0.0)
      CriarTexto("TXT_ALVO2", t2, alvo2, "TP2 " + DoubleToString(alvo2, _Digits), clrMediumSeaGreen, 9);

   // Cabecalho com o racional
   string linha = "COPILOT IA " + direcao + " " + _Symbol;
   if(StringLen(confianca) > 0)
      linha += "  | confianca " + confianca + "%";
   if(StringLen(rr1) > 0)
      linha += "  | R:R " + rr1 + (StringLen(rr2) > 0 ? " / " + rr2 : "");
   if(StringLen(nome) > 0)
      linha += "  | " + nome;

   string objHeader = InpPrefixo + "HEADER";
   if(ObjectFind(0, objHeader) < 0)
      ObjectCreate(0, objHeader, OBJ_LABEL, 0, 0, 0);
   ObjectSetInteger(0, objHeader, OBJPROP_CORNER, CORNER_LEFT_UPPER);
   ObjectSetInteger(0, objHeader, OBJPROP_XDISTANCE, 12);
   ObjectSetInteger(0, objHeader, OBJPROP_YDISTANCE, 18);
   ObjectSetInteger(0, objHeader, OBJPROP_COLOR, compra ? clrAqua : (venda ? clrHotPink : clrGold));
   ObjectSetInteger(0, objHeader, OBJPROP_FONTSIZE, 9);
   ObjectSetString(0, objHeader, OBJPROP_FONT, "Consolas");
   ObjectSetString(0, objHeader, OBJPROP_TEXT, linha);
   ObjectSetInteger(0, objHeader, OBJPROP_SELECTABLE, false);

   if(InpDesenharTexto && StringLen(racional) > 0)
   {
      string objRacional = InpPrefixo + "RACIONAL";
      if(ObjectFind(0, objRacional) < 0)
         ObjectCreate(0, objRacional, OBJ_LABEL, 0, 0, 0);
      ObjectSetInteger(0, objRacional, OBJPROP_CORNER, CORNER_LEFT_UPPER);
      ObjectSetInteger(0, objRacional, OBJPROP_XDISTANCE, 12);
      ObjectSetInteger(0, objRacional, OBJPROP_YDISTANCE, 32);
      ObjectSetInteger(0, objRacional, OBJPROP_COLOR, clrSilver);
      ObjectSetInteger(0, objRacional, OBJPROP_FONTSIZE, 8);
      ObjectSetString(0, objRacional, OBJPROP_FONT, "Consolas");
      ObjectSetString(0, objRacional, OBJPROP_TEXT, racional);
      ObjectSetInteger(0, objRacional, OBJPROP_SELECTABLE, false);
   }

   ChartRedraw(0);
}
//+------------------------------------------------------------------+
void CriarHLine(string sufixo, double preco, color cor, ENUM_LINE_STYLE estilo, int largura)
{
   string nome = InpPrefixo + sufixo;
   if(ObjectFind(0, nome) < 0)
      ObjectCreate(0, nome, OBJ_HLINE, 0, 0, preco);
   else
      ObjectMove(0, nome, 0, 0, preco);

   ObjectSetInteger(0, nome, OBJPROP_COLOR, cor);
   ObjectSetInteger(0, nome, OBJPROP_STYLE, estilo);
   ObjectSetInteger(0, nome, OBJPROP_WIDTH, largura);
   ObjectSetInteger(0, nome, OBJPROP_BACK, false);
   ObjectSetInteger(0, nome, OBJPROP_SELECTABLE, false);
   ObjectSetInteger(0, nome, OBJPROP_HIDDEN, true);
   ObjectSetInteger(0, nome, OBJPROP_RAY_RIGHT, false);
}
//+------------------------------------------------------------------+
void CriarRetangulo(string sufixo, datetime t1, double p1, datetime t2, double p2, color cor)
{
   string nome = InpPrefixo + sufixo;
   if(ObjectFind(0, nome) < 0)
      ObjectCreate(0, nome, OBJ_RECTANGLE, 0, t1, p1, t2, p2);
   else
   {
      ObjectMove(0, nome, 0, t1, p1);
      ObjectMove(0, nome, 1, t2, p2);
   }
   ObjectSetInteger(0, nome, OBJPROP_COLOR, cor);
   ObjectSetInteger(0, nome, OBJPROP_FILL, true);
   ObjectSetInteger(0, nome, OBJPROP_BACK, true);
   ObjectSetInteger(0, nome, OBJPROP_SELECTABLE, false);
   ObjectSetInteger(0, nome, OBJPROP_HIDDEN, true);
}
//+------------------------------------------------------------------+
void CriarTexto(string sufixo, datetime t, double preco, string texto, color cor, int fonte)
{
   string nome = InpPrefixo + sufixo;
   if(ObjectFind(0, nome) < 0)
      ObjectCreate(0, nome, OBJ_TEXT, 0, t, preco);
   else
      ObjectMove(0, nome, 0, t, preco);

   ObjectSetString(0, nome, OBJPROP_TEXT, texto);
   ObjectSetInteger(0, nome, OBJPROP_COLOR, cor);
   ObjectSetInteger(0, nome, OBJPROP_FONTSIZE, fonte);
   ObjectSetString(0, nome, OBJPROP_FONT, "Consolas");
   ObjectSetInteger(0, nome, OBJPROP_ANCHOR, ANCHOR_LEFT);
   ObjectSetInteger(0, nome, OBJPROP_SELECTABLE, false);
   ObjectSetInteger(0, nome, OBJPROP_HIDDEN, true);
}
//+------------------------------------------------------------------+
void ApagarObjetos()
{
   int total = ObjectsTotal(0, -1, -1);
   for(int i = total - 1; i >= 0; i--)
   {
      string nome = ObjectName(0, i, -1, -1);
      if(StringFind(nome, InpPrefixo) == 0)
         ObjectDelete(0, nome);
   }
   ChartRedraw(0);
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
