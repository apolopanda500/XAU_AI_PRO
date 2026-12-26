//+------------------------------------------------------------------+
//|                                            CopilotLiveBridge.mq5 |
//|                        Copilot Ultra 3D System - MT5 Live Bridge |
//+------------------------------------------------------------------+
//| EN: Ponte de eventos em tempo real entre o MetaTrader 5 e o       |
//|     mascote 3D no Android (via /comando do Hub na nuvem).          |
//| PT: Envia sinais de entrada/saida e alertas de mercado direto da  |
//|     MT5 para o /comando do Hub; o mascote fala e exibe na tela.   |
//+------------------------------------------------------------------+
//| IMPORTANTE: No MT5 acesse                                         |
//| Ferramentas > Opcoes > Expert Advisors > Permitir WebRequest e    |
//| adicione a URL do Hub (producao: https://copilot-ultra-3d-hub.    |
//| onrender.com) ou use localhost para teste (http://127.0.0.1:8000   |
//| com o hub rodando localmente via uvicorn na porta 8000).           |
//+------------------------------------------------------------------+

#property copyright "Copilot Ultra 3D System"
#property version   "4.20"
#property strict

input string InpHubUrl = "https://copilot-ultra-3d-hub.onrender.com/comando"; // URL do Hub /comando (producao ou localhost)
input string InpApiToken = "";   // COPILOT_TOKEN do Hub. Vazio = sem autenticacao (o Hub responde 401)
input int    InpTimeoutMs = 5000;

//+------------------------------------------------------------------+
//| Envia uma mensagem/sinal direto ao mascote no Android            |
//+------------------------------------------------------------------+
bool EnviarSinalParaMascote(string comando, string mensagem)
{
   char postData[];
   char resultData[];
   string resultHeaders;

   // Escapa aspas duplas para JSON valido
   StringReplace(mensagem, "\"", "'");

   string jsonPayload = StringFormat("{\"comando\":\"%s\",\"payload\":\"%s\"}", comando, mensagem);

   StringToCharArray(jsonPayload, postData, 0, StringLen(jsonPayload), CP_UTF8);

   // Token no cabecalho: o hub na nuvem le "x-token"; o gateway local
   // (uvicorn backend.fastapi_gateway:app em 127.0.0.1:9027) le "Authorization: Bearer".
   // Enviar os dois: quem nao reconhece um cabecalho simplesmente o ignora.
   string headers = "Content-Type: application/json; charset=utf-8\r\n";
   if(StringLen(InpApiToken) > 0)
   {
      headers += "x-token: " + InpApiToken + "\r\n";
      headers += "Authorization: Bearer " + InpApiToken + "\r\n";
   }

   ResetLastError();
   int res = WebRequest("POST", InpHubUrl, headers, InpTimeoutMs, postData, resultData, resultHeaders);

   if(res == 200 || res == 201 || res == 202)
   {
      Print("[CopilotBridge] Sinal enviado com sucesso: ", mensagem);
      return true;
   }
   else
   {
      int err = GetLastError();
      Print("[CopilotBridge] Falha HTTP ", res, " | Erro: ", err,
            (res == 401 || res == 403 || err == 5203
               ? " (autenticacao/HTTP: preencha InpApiToken com o COPILOT_TOKEN do Hub)"
               : " (verifique Ferramentas > Opcoes > Expert Advisors > Permitir WebRequest)"));
      return false;
   }
}

//+------------------------------------------------------------------+
//| Inicializacao do Expert Advisor                                  |
//+------------------------------------------------------------------+
int OnInit()
{
   EnviarSinalParaMascote("FALAR", "MetaTrader 5 conectado ao Copilot Ultra 3D no ativo " + _Symbol);
   return(INIT_SUCCEEDED);
}

//+------------------------------------------------------------------+
//| Dispara alerta automatico quando uma nova ordem for aberta       |
//+------------------------------------------------------------------+
void OnTradeTransaction(const MqlTradeTransaction& trans,
                        const MqlTradeRequest& request,
                        const MqlTradeResult& result)
{
   if(trans.type == TRADE_TRANSACTION_DEAL_ADD)
   {
      string direcao = (trans.deal_type == DEAL_TYPE_BUY) ? "COMPRA" : "VENDA";
      string texto = StringFormat("Alerta Trader: %s executada em %s no preco %.5f",
                                  direcao, trans.symbol, trans.price);
      EnviarSinalParaMascote("FALAR", texto);
   }
}
