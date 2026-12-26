// XAU_AI_PRO v1.2.9
#ifndef POSITIONMANAGER_MQH
#define POSITIONMANAGER_MQH

#include "../Management/BreakEven.mqh"
#include "../Management/MoneyLadder.mqh"
#include "../Core/Config.mqh"
#include "../Indicators/VolatilityFilter.mqh"
#include "../Indicators/MarketPulse.mqh"
#include <Trade/Trade.mqh>

extern CTrade trade;

//==================================================
// EXISTE POSIÃ‡ÃƒO DO EA
//==================================================

bool HasPosition(string symbol)
{
   for(int i=PositionsTotal()-1;i>=0;i--)
   {
      ulong ticket=PositionGetTicket(i);

      if(ticket==0)
         continue;

      if(!PositionSelectByTicket(ticket))
         continue;

      if(PositionGetString(POSITION_SYMBOL)!=symbol)
         continue;

      if(PositionGetInteger(POSITION_MAGIC)!=MagicNumber)
         continue;

      return true;
   }

   return false;
}

//==================================================
// POSIÃ‡ÃƒO NO SÃMBOLO ATUAL
//==================================================

bool HasOpenPosition()
{
   return HasPosition(_Symbol);
}

//==================================================
// CONTAR POSIÃ‡Ã•ES DO EA
//==================================================

int CountPositions()
{
   int total=0;

   for(int i=PositionsTotal()-1;i>=0;i--)
   {
      ulong ticket=PositionGetTicket(i);

      if(ticket==0)
         continue;

      if(!PositionSelectByTicket(ticket))
         continue;

      if(PositionGetInteger(POSITION_MAGIC)!=MagicNumber)
         continue;

      total++;
   }

   return total;
}

//==================================================
// PODE ABRIR
//==================================================

//==================================================
// POSICAO MANUAL (ou de outro EA) NO MESMO SIMBOLO
//
// CanOpenPosition so contava posicoes com o MagicNumber
// do EA. Uma posicao aberta a mao no mesmo simbolo ficava
// invisivel: o EA somava volume em cima dela e a exposicao
// real do dono dobrava — e o stop de uma nao protege a outra.
// Aqui a posicao "de fora" passa a ser vista.
//==================================================
// v1.2.248 (30/11/2026) - D-227: A GUARDA DEIXA DE SER TUDO OU NADA.
//
// MEDIDO a 30/11/2026 entre as 09:52 e as 10:04, build v1.2.247, conta
// 113568614: 13 linhas
//   [POSITION GUARD] XAUUSD | posicao MANUAL aberta no mesmo simbolo |
//   nova entrada recusada | dir_manual=1
// uma a cada ~60 s, emitidas pela instancia dona do ciclo do pipeline (o
// grafico USDCAD): o guard olha o SIMBOLO do sinal e a posicao manual do dono
// (ticket 11649400325, XAUUSD buy 0.05, sem magic) esta nesse simbolo. O guard
// fazia o que prometia - e o dono pediu para nao fechar a posicao - mas
// bloqueava XAUUSD para sempre em QUALQUER direcao e repetia a linha de minuto
// a minuto sem dizer nada de novo.
//
// A intencao escrita acima e outra: impedir que o EA DOBRE a exposicao do dono
// no mesmo simbolo. Dobrar exposicao acontece na MESMA direcao (duas entradas
// no mesmo sentido); na direcao OPOSTA o EA estaria a abrir cobertura contra a
// posicao manual - duas posicoes, um stop so, o caso realmente perigoso.
// ManualGuardMode torna a escolha explicita e o default passa a
// MANUAL_GUARD_OPPOSITE: a direcao oposta continua recusada, a mesma direcao
// e permitida, e o XAUUSD deixa de ser um bloqueio eterno sem informacao.
enum ENUM_MANUAL_GUARD_MODE
  {
   MANUAL_GUARD_BLOCK_ALL = 0,   // Qualquer posicao de fora no simbolo bloqueia
   MANUAL_GUARD_OPPOSITE  = 1,   // So a direcao OPOSTA a posicao de fora bloqueia
   MANUAL_GUARD_OFF       = 2    // Guarda desligada
  };

input bool EnableManualExposureGuard    = true;   // Nao abrir em simbolo com posicao manual aberta
input ENUM_MANUAL_GUARD_MODE ManualGuardMode = MANUAL_GUARD_OPPOSITE;  // Ver nota D-227
input bool ManualGuardAllowSameDirection = true;  // OBSOLETA (nao lida): ver ManualGuardMode

int ForeignPositionDirection(string symbol)
{
   if(symbol=="")
      return 0;

   int direcao=0;

   for(int i=PositionsTotal()-1;i>=0;i--)
   {
      ulong ticket=PositionGetTicket(i);

      if(ticket==0)
         continue;

      if(!PositionSelectByTicket(ticket))
         continue;

      if(PositionGetString(POSITION_SYMBOL)!=symbol)
         continue;

      if(PositionGetInteger(POSITION_MAGIC)==MagicNumber)
         continue;

      ENUM_POSITION_TYPE tipo=(ENUM_POSITION_TYPE)PositionGetInteger(POSITION_TYPE);

      if(tipo==POSITION_TYPE_BUY)
         direcao=1;
      else
         if(tipo==POSITION_TYPE_SELL)
            direcao=-1;
   }

   return direcao;
}

// 0 = sem posicao manual, 1 = posicao manual A FAVOR, -1 = bloqueia
int ManualGuardState(string symbol,int sinal)
{
   if(!EnableManualExposureGuard)
      return 0;

   int direcao=ForeignPositionDirection(symbol);

   if(direcao==0)
      return 0;

   if(ManualGuardMode == MANUAL_GUARD_BLOCK_ALL)
      return -1;

   if(ManualGuardMode == MANUAL_GUARD_OFF)
      return 0;

   // MANUAL_GUARD_OPPOSITE (default). sinal==0 = direcao ainda desconhecida:
   // o pre-filtro do MarketScanner pergunta antes de existir sinal, e recusar
   // sem saber a direcao e o mesmo que bloquear tudo com outro nome.
   if(sinal == 0)
      return 0;

   if(direcao == sinal)
      return 1;

   return -1;   // v1.2.248: direcao OPOSTA a posicao de fora -> recusa
}

//==================================================
// F2.2 (v1.2.181) - EXPOSICAO TOTAL DA CONTA (D-067)
//==================================================
// Margem EM USO da conta, lida de ACCOUNT_MARGIN. Fonte unica do servidor, sem
// laco por posicao e sem MagicNumber, pelos dois motivos escritos em
// Core/Config.mqh: o F2.8 nao pode fragmentar o teto em 13 tetos, e um simbolo
// sem margem calculavel nao pode bloquear a conta inteira.
// Devolve -1.0 apenas se o terminal nao publicar o valor, para o chamador
// continuar a falhar FECHADO.
double MargemUsadaEA()
{
   double margemConta = AccountInfoDouble(ACCOUNT_MARGIN);

   if(margemConta < 0.0)
      return(-1.0);

   return(margemConta);
}

// Somatorio por posicao do MagicNumber, mantido SO como instrumento de medida:
// publica a divergencia entre o que o servidor diz que a conta usa e o que as
// posicoes deste magic justificam. NAO entra em nenhuma decisao.
double MargemSomadaPosicoes()
{
   double total = 0.0;
   bool   erro  = false;

   for(int i = PositionsTotal() - 1; i >= 0; i--)
   {
      ulong ticket = PositionGetTicket(i);
      if(ticket == 0)
         continue;

      if(!PositionSelectByTicket(ticket))
         continue;

      if(PositionGetInteger(POSITION_MAGIC) != MagicNumber)
         continue;

      string sym   = PositionGetString(POSITION_SYMBOL);
      double vol   = PositionGetDouble(POSITION_VOLUME);
      double preco = PositionGetDouble(POSITION_PRICE_CURRENT);

      if(preco <= 0.0)
         preco = PositionGetDouble(POSITION_PRICE_OPEN);

      if(sym == "" || vol <= 0.0 || preco <= 0.0)
      {
         erro = true;
         continue;
      }

      ENUM_ORDER_TYPE lado = (PositionGetInteger(POSITION_TYPE) == POSITION_TYPE_BUY ? ORDER_TYPE_BUY : ORDER_TYPE_SELL);
      double margem = 0.0;

      if(!OrderCalcMargin(lado, sym, vol, preco, margem))
      {
         erro = true;
         continue;
      }

      total += margem;
   }

   return(erro ? -1.0 : total);
}
bool ExposicaoDentroDoTeto(const string symbol)
{
   if(!EnableExposureCap)
      return(true);

   if(MaxExposurePercent <= 0.0)
      return(true);

   double equity = AccountInfoDouble(ACCOUNT_EQUITY);

   if(equity <= 0.0)
   {
      static datetime g_lastExpPrintEquity = 0;
      datetime agoraEq = TimeLocal();
      if(agoraEq - g_lastExpPrintEquity >= 60)
      {
         g_lastExpPrintEquity = agoraEq;
         Print("[EXPOSURE CAP] equity ilegivel (", DoubleToString(equity, 2),
               ") | nova entrada recusada | fail-closed");
      }
      return(false);
   }

   double usado = MargemUsadaEA();

   if(usado < 0.0)
   {
      static datetime g_lastExpPrintLeitura = 0;
      datetime agoraLeitura = TimeLocal();
      if(agoraLeitura - g_lastExpPrintLeitura >= 60)
      {
         g_lastExpPrintLeitura = agoraLeitura;
         Print("[EXPOSURE CAP] ", symbol,
               " | o terminal nao publica ACCOUNT_MARGIN",
               " | nova entrada recusada | fail-closed");
      }
      return(false);
   }

   double teto = equity * MaxExposurePercent / 100.0;

   if(usado < teto)
      return(true);

   static datetime g_lastExpPrint = 0;
   datetime agoraExp = TimeLocal();

   if(agoraExp - g_lastExpPrint >= 60)
   {
      g_lastExpPrint = agoraExp;
      Print("[EXPOSURE CAP] ", symbol,
            " | margem em uso=", DoubleToString(usado, 2),
            " | teto=", DoubleToString(teto, 2),
            " (", DoubleToString(MaxExposurePercent, 2), "% de ",
            DoubleToString(equity, 2), " )",
            " | soma_posicoes_magic=", DoubleToString(MargemSomadaPosicoes(), 2),
            " | nova entrada recusada | desligue EnableExposureCap para ignorar");
   }

   return(false);
}

bool CanOpenPosition(string symbol,int sinal=0)
{
   if(HasPosition(symbol))
      return false;

   // guarda de exposicao manual: posicao de fora no mesmo simbolo
   if(ManualGuardState(symbol,sinal)<0)
   {
      static datetime g_lastManualGuardPrint=0;
      datetime agoraGuard=TimeCurrent();

      if(agoraGuard-g_lastManualGuardPrint>=300)
      {
         g_lastManualGuardPrint=agoraGuard;

         Print("[POSITION GUARD] ",symbol,
               " | posicao MANUAL aberta no mesmo simbolo | entrada na direcao OPOSTA recusada",
               " | dir_manual=",IntegerToString(ForeignPositionDirection(symbol)),
               " | sinal=",IntegerToString(sinal),
               " | modo=",IntegerToString((int)ManualGuardMode),
               " | 0=bloqueia tudo, 1=so a oposta (default), 2=desligada");
      }

      return false;
   }

   if(!ExposicaoDentroDoTeto(symbol))
      return false;

   if(CountPositions()>=MaxOpenPositions)
      return false;

   return true;
}

//==================================================
// DIREÃ‡ÃƒO
//==================================================

int GetPositionDirection(string symbol)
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

      ENUM_POSITION_TYPE type = (ENUM_POSITION_TYPE)PositionGetInteger(POSITION_TYPE);

      if(type == POSITION_TYPE_BUY)
         return 1;

      if(type == POSITION_TYPE_SELL)
         return -1;
   }

   return 0;
}

//==================================================
// FECHAR POSIÃ‡ÃƒO
//==================================================

bool CloseSymbolPosition(string symbol)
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

//==================================================
// GERENCIAR
//==================================================

//==================================================
// TRAILING STOP ATR
//==================================================

// v1.2.320 build 11/12/2026 - P1.3814: MODIFICAR POR TICKET, NUNCA POR SIMBOLO.
// MEDIDO (journal do terminal, canal Trades) em dois dias seguidos:
//   10/12 05:13:32.762  failed modify #0 buy 0  sl: 0.00, tp: 0.00 -> sl: 48499.39, tp: 48259.94 [Position doesn't exist]
//   11/12 04:51:28.292  failed modify #0 buy 0  sl: 0.00, tp: 0.00 -> sl: 46491.67, tp: 46264.14 [Position doesn't exist]
// Nas DUAS vezes o pedido saiu no MESMO SEGUNDO em que a posicao fechou por
// take profit (10/12: deal #1095132460; 11/12: #2012699538 fechou 04:51:28).
// A causa esta no `CTrade::PositionModify(symbol,...)`: resolve a posicao por
// `PositionSelect(symbol)` no instante do pedido. Quando o TP disparou nesse
// tick ja nao ha posicao para selecionar, o campo `position` do pedido vai a 0
// e o servidor recusa com ticket #0 - a assinatura exata das duas linhas acima.
//
// A posicao alvo ja e conhecida por ticket (parametro das tres funcoes que
// modificam SL/TP), por isso o pedido passa a ser feito por ticket, com uma
// releitura imediatamente antes. Se a posicao ja nao existe, nao ha nada a
// proteger: a funcao sai em silencio, porque um fecho a chegar primeiro nao e
// erro de execucao. Dois SL/TP exatamente iguais aos da posicao tambem nao vao
// ao servidor (retcode 10025 "no changes"): nao mudam nada e so gastam um
// round-trip e uma linha de erro.
// Nao altera nenhum calculo de stop, alvo, lote ou risco: decide apenas COMO o
// stop ja calculado chega ao servidor e se vale a pena sair.
bool ModifyPositionByTicket(ulong ticket, string symbol, double sl, double tp)
{
   if(ticket == 0)
      return false;

   if(!PositionSelectByTicket(ticket))
      return false;

   int digits = (int)SymbolInfoInteger(symbol, SYMBOL_DIGITS);
   double point = SymbolInfoDouble(symbol, SYMBOL_POINT);

   if(point <= 0.0)
      point = _Point;

   sl = NormalizeDouble(sl, digits);
   tp = NormalizeDouble(tp, digits);

   double slAtual = PositionGetDouble(POSITION_SL);
   double tpAtual = PositionGetDouble(POSITION_TP);

   if(MathAbs(sl - slAtual) < point * 0.5 && MathAbs(tp - tpAtual) < point * 0.5)
      return true;

   return trade.PositionModify(ticket, sl, tp);
}

void TrailingStopATR(string symbol, ulong ticket)
{
   // v1.2.221 (23/11/2026) - P1.3653: o trailing ATR tambem obedece ao degrau.
   // Bancas PEQUENA nao tem stop a subir; so a MEDIA e a GRANDE.
   if(!EnableTrailingATR || !GrowthProtectStopEnabled())
      return;

   if(!PositionSelectByTicket(ticket))
      return;

   if(PositionGetInteger(POSITION_MAGIC)!=MagicNumber)
      return;

   double openPrice=PositionGetDouble(POSITION_PRICE_OPEN);
   double sl=PositionGetDouble(POSITION_SL);
   double tp=PositionGetDouble(POSITION_TP);
   ENUM_POSITION_TYPE type=(ENUM_POSITION_TYPE)PositionGetInteger(POSITION_TYPE);

   double point=SymbolInfoDouble(symbol,SYMBOL_POINT);
   if(point<=0)
      point=_Point;

   // Usar GetATR com sÃ­mbolo (jÃ¡ implementado)
   double atr=GetATR(symbol);

   if(atr<=0)
      atr=BreakEvenTrigger*point;

   double trailDistance=ATRMultiplier*atr;

   // MÃ­nimo de distÃ¢ncia do stop (proteÃ§Ã£o contra stops muito prÃ³ximos)
   // Usa o stop level do broker (em pontos) como distancia minima,
   // com piso de 10 pontos. Evita "Invalid stops" no trailing.
   long stopLevelBroker=SymbolInfoInteger(symbol,SYMBOL_TRADE_STOPS_LEVEL);
   double minStopDistance=MathMax((double)stopLevelBroker,10.0)*point;
   if(trailDistance<minStopDistance)
      trailDistance=minStopDistance;

   double currentPrice;
   if(type==POSITION_TYPE_BUY)
      currentPrice=SymbolInfoDouble(symbol,SYMBOL_BID);
   else
      currentPrice=SymbolInfoDouble(symbol,SYMBOL_ASK);

   double newSL;
   if(type==POSITION_TYPE_BUY)
   {
      // SÃ³ trailing se jÃ¡ estiver em lucro
      if(currentPrice-openPrice<trailDistance)
         return;

      newSL=currentPrice-trailDistance;

      // NÃ£o mover SL para baixo
      if(sl>0 && newSL<=sl)
         return;

      // Verificar distÃ¢ncia mÃ­nima do preÃ§o atual
      if(currentPrice-newSL<minStopDistance)
         return;
   }
   else
   {
      // SÃ³ trailing se jÃ¡ estiver em lucro
      if(openPrice-currentPrice<trailDistance)
         return;

      newSL=currentPrice+trailDistance;

      // NÃ£o mover SL para cima
      if(sl>0 && newSL>=sl)
         return;

      // Verificar distÃ¢ncia mÃ­nima do preÃ§o atual
      if(newSL-currentPrice<minStopDistance)
         return;
   }

   // Normalizar SL para o sÃ­mbolo
   int digits=(int)SymbolInfoInteger(symbol,SYMBOL_DIGITS);
   newSL=NormalizeDouble(newSL,digits);

   // v1.2.321 (11/12/2026) - P1.3805: PASSO MINIMO ANTES DE REENVIAR O STOP.
   // MEDIDO em 10/12/2026 (journal do terminal, canal Trades): 914 linhas
   // "modify #" num dia, ~305 pedidos para 2 posicoes, 13 "no changes". O
   // calculo acima refaz newSL = preco +/- ATRMultiplier*ATR a CADA tick; sem
   // um passo minimo, qualquer melhoria de poucos pontos virava um pedido ao
   // servidor. Aqui o pedido so sai quando o ganho sobre o SL que a posicao ja
   // tem chega a TrailingStepATRFraction x trailDistance (unidade ATR, nao
   // pontos de um ativo). Sem SL na posicao (sl==0) o passo nao se aplica:
   // colocar o primeiro stop nunca e adiado por esta guarda.
   // Nao altera a distancia de trailing nem qualquer regra de risco, entrada
   // ou saida: decide apenas QUANDO um degrau ja calculado e enviado.
   double passoMin = trailDistance * TrailingStepATRFraction;

   if(sl > 0.0 && passoMin > 0.0)
     {
      double ganho = (type == POSITION_TYPE_BUY) ? (newSL - sl) : (sl - newSL);

      if(ganho < passoMin)
         return;
     }

   // P1.3814: a posicao alvo ja e conhecida por ticket; modificar por simbolo
   // volta a resolver por PositionSelect(symbol) no instante do pedido.
   ModifyPositionByTicket(ticket, symbol, newSL, tp);
}

//==================================================
// PARTIAL CLOSE
//==================================================

//==================================================
// GATILHO DO PARCIAL, EM ATR OU EM PONTOS
//==================================================
// MEDIDO 05/10/2026: `PartialTrigger` era sempre em PONTOS. Com 150, a
// mesma configuracao e 0,17% no BTCUSD (86.439) e 1,5% no EURUSD (1,125).
// O numero e o mesmo; o significado nao. E a mesma armadilha do
// `XAUUSD`/`GOLD`.
//
// Em ATR, 1,0 significa "o preco percorreu uma unidade de volatilidade a
// favor" — que e o mesmo evento em metais, forex e cripto.

double PartialTriggerDistancia(string symbol, double point, double atr)
{
   if(!PartialTriggerInATR)
      return((double)PartialTrigger * point);

   if(atr<=0.0)
      return((double)PartialTrigger * point);

   return(atr * PartialTriggerATRMult);
}

//==================================================
// TP QUE SO APROXIMA (05/10/2026)
//==================================================
// MEDIDO: o SL se movia, o parcial fechava, mas o TP NUNCA se mexia. O alvo
// ficava no numero original enquanto o preco ia e voltava.
//
// POR QUE SO APROXIMA, E NAO PERSEGUE
// ------------------------------------
// Se o TP perseguisse o preco como o SL, uma oscilacao contra moveria os DOIS
// para baixo e o alvo que estava quase alcancado se afastaria junto. Com
// "so aproxima", um degrau ja alcancado NUNCA recua: um alvo que recua deixa
// de ser alvo.
//
// O DEGRAU E O ATR MULTIPLICADO
// -------------------------------
// A escala e ATR pelo mesmo motivo do parcial: um passo fixo em pontos e
// colado em um ativo e inteligente em outro.

void ApproxTakeProfit(string symbol, ulong ticket)
{
   if(!EnableDynamicTP)
      return;

   if(!PositionSelectByTicket(ticket))
      return;

   if(PositionGetInteger(POSITION_MAGIC)!=MagicNumber)
      return;

   double sl=PositionGetDouble(POSITION_SL);
   double tp=PositionGetDouble(POSITION_TP);
   double openPrice=PositionGetDouble(POSITION_PRICE_OPEN);
   double volume=PositionGetDouble(POSITION_VOLUME);

   // Sem TP, ou com volume minimo (contas micro nao aceitam modify de 0,001
   // com TP), nao ha o que aproximar.
   if(tp<=0.0 || volume<=0.0)
      return;

   ENUM_POSITION_TYPE type=(ENUM_POSITION_TYPE)PositionGetInteger(POSITION_TYPE);

   double point=SymbolInfoDouble(symbol,SYMBOL_POINT);
   if(point<=0)
      point=_Point;

   int digits=(int)SymbolInfoInteger(symbol,SYMBOL_DIGITS);

   double currentPrice;
   if(type==POSITION_TYPE_BUY)
      currentPrice=SymbolInfoDouble(symbol,SYMBOL_BID);
   else
      currentPrice=SymbolInfoDouble(symbol,SYMBOL_ASK);

   double atr=GetATR(symbol);
   if(atr<=0)
      return;

   double degrau=atr*TPAproxStepATRMult;

   double novoTP;
   if(type==POSITION_TYPE_BUY)
     {
      // Em BUY o TP so desce (fica mais proximo do preco, que subiu).
      novoTP=currentPrice-degrau;

      // JA ALCANCADO: nunca piora o TP. E o que garante a monotonicidade.
      if(tp<=novoTP)
         return;
     }
   else
     {
      // Em SELL o TP so sobe.
      novoTP=currentPrice+degrau;

      if(tp>=novoTP)
         return;
     }

   // O TP nao pode atravessar o preco: um TP do lado errado fecha a posicao na
   // hora, que e o oposto de segurar o alvo.
   if(type==POSITION_TYPE_BUY && novoTP>=currentPrice)
      return;

   if(type==POSITION_TYPE_SELL && novoTP<=currentPrice)
      return;

   // Teto: nao passa da fracao do caminho original autorizada. 1.0 = pode
   // chegar no alvo original, e nunca alem dele.
   if(TPAproxMaxFraction>0.0)
     {
      double teto=openPrice+(tp-openPrice)*TPAproxMaxFraction;
      if(type==POSITION_TYPE_BUY && novoTP<teto)
         novoTP=teto;

      if(type==POSITION_TYPE_SELL && novoTP>teto)
         novoTP=teto;
     }

   // Nunca encostar no SL: TP e SL trocados de lado fecham a posicao na hora.
   if(sl>0.0)
     {
      if(type==POSITION_TYPE_BUY && novoTP<=sl)
         return;

      if(type==POSITION_TYPE_SELL && novoTP>=sl)
         return;
     }

   // Stop level do broker: modification fora da faixa minima e rejeitada.
   long stopLevelBroker=SymbolInfoInteger(symbol,SYMBOL_TRADE_STOPS_LEVEL);
   double minStopDistance=MathMax((double)stopLevelBroker,10.0)*point;
   if(type==POSITION_TYPE_BUY && (currentPrice-novoTP)<minStopDistance)
      return;

   if(type==POSITION_TYPE_SELL && (novoTP-currentPrice)<minStopDistance)
      return;

   novoTP=NormalizeDouble(novoTP,digits);
   if(MathAbs(novoTP-tp)<point)
      return;

   ModifyPositionByTicket(ticket, symbol, sl, novoTP);
}

// v1.2.283 (08/12/2026) - A PARCIAL E EXACTAMENTE UMA VEZ POR POSICAO.
// MEDIDO por leitura do codigo em 08/12/2026: ManagePositions() chama
// PartialClose() a CADA tick e a funcao nao guardava estado nenhum, portanto
// com o lote 0.10 do ETH a posicao descia 0.10 -> 0.07 -> 0.05 -> 0.03 -> 0.02
// em poucos ticks (cada passagem fechava 30% ou o volume_min) e o alvo de
// 6.00 USD ficava sem lote para ser alcancado. A v1.2.282 ja tinha tirado o
// fecho a 1xATR CONTRA; faltava o "uma vez so".
// A memoria e por ticket e vive no processo: um reload do EA pode permitir
// UMA segunda parcial na mesma posicao, nunca um ciclo.
ulong g_partialDoneTickets[64];
int   g_partialDoneCount=0;

bool PartialWasDone(ulong ticket)
{
   for(int i=0;i<g_partialDoneCount;i++)
      if(g_partialDoneTickets[i]==ticket)
         return true;

   return false;
}

void PartialMarkDone(ulong ticket)
{
   if(g_partialDoneCount<64)
   {
      g_partialDoneTickets[g_partialDoneCount]=ticket;
      g_partialDoneCount++;
      return;
   }

   // Anel cheio: descarta o ticket mais antigo.
   for(int i=1;i<64;i++)
      g_partialDoneTickets[i-1]=g_partialDoneTickets[i];

   g_partialDoneTickets[63]=ticket;
}

void PartialClose(string symbol, ulong ticket)
{
   if(PartialWasDone(ticket))
      return;

   if(!EnablePartialClose)
      return;

   if(!PositionSelectByTicket(ticket))
      return;

   if(PositionGetInteger(POSITION_MAGIC)!=MagicNumber)
      return;

   double openPrice=PositionGetDouble(POSITION_PRICE_OPEN);
   double volume=PositionGetDouble(POSITION_VOLUME);
   ENUM_POSITION_TYPE type=(ENUM_POSITION_TYPE)PositionGetInteger(POSITION_TYPE);

   double point=SymbolInfoDouble(symbol,SYMBOL_POINT);
   if(point<=0)
      point=_Point;

   double currentPrice;
   if(type==POSITION_TYPE_BUY)
      currentPrice=SymbolInfoDouble(symbol,SYMBOL_BID);
   else
      currentPrice=SymbolInfoDouble(symbol,SYMBOL_ASK);

   // v1.2.282 (08/12/2026) - A PARCIAL SO EXISTE NO LUCRO E NUNCA FECHA TUDO.
   // MEDIDO em 08/12/2026 (conta 1302510369, ETHUSD M15, magic 2026001):
   //   #2009193820 SELL 0.03 @1419.53 fechou 15:00:02 em 1428.72 = 919 pts
   //   CONTRA a posicao (1.0xATR), em dois deals 0.02 + 0.01 (-0.18 / -0.09);
   //   #2009237054 SELL 0.03 @1434.46 fechou 15:08:01 em 1444.68 = 1022 pts
   //   CONTRA, tambem em 0.02 + 0.01 (-0.20 / -0.10).
   // O journal NAO tem [SEM STOP] VIGIA FECHOU nem [SAIDA RAPIDA] nesses
   // instantes: quem fechou a posicao foi ESTA parcial. Duas causas somadas:
   //   (a) o gatilho media |preco-entrada|, logo disparava tambem CONTRA a
   //       posicao exactamente a 1 ATR (PartialTriggerATRMult=1.0) com o alvo
   //       a 20001 pts - um stop invisivel a 1xATR;
   //   (b) o piso MathMax(minLot,...) convertia 30% de 0.03 em 0.02 e a outra
   //       instancia (BTC e ETH partilham o MagicNumber) repetia a conta nos
   //       0.01 restantes, fechando o resto.
   // Passa a exigir distancia A FAVOR e a deixar sempre >= volume_min vivo.
   double distanciaAssinada=(type==POSITION_TYPE_BUY) ? (currentPrice-openPrice)
                                                      : (openPrice-currentPrice);

   // O gatilho segue a ESCALA escolhida: ATR por padrao, pontos quando
   // `PartialTriggerInATR` e falso.
   double triggerDistancia=PartialTriggerDistancia(symbol,point,GetATR(symbol));

   if(distanciaAssinada<triggerDistancia)   // parcial so no lucro
      return;
   double closeVolume=volume*(PartialPercent/100.0);
   double minLot=SymbolInfoDouble(symbol,SYMBOL_VOLUME_MIN);
   double step=SymbolInfoDouble(symbol,SYMBOL_VOLUME_STEP);

   if(step<=0)
      step=minLot;

   // Deixa sempre >= volume_min vivo: uma parcial nunca fecha a posicao toda.
   double maxPartial=volume-minLot;
   if(maxPartial<=0.0)
      return;
   if(closeVolume<minLot)
      closeVolume=minLot;
   if(closeVolume>maxPartial)
      closeVolume=maxPartial;
   closeVolume=MathFloor(closeVolume/step)*step;
   // Piso minLot removido (v1.2.282): elevava 30% a 100% em lotes pequenos.

   if(closeVolume<=0)
      return;

   if(trade.PositionClosePartial(symbol,closeVolume))
      PartialMarkDone(ticket);
}

//==================================================
// GERENCIAR
//==================================================

//==================================================
// SEM STOP: VIGIA DE PERDA (29/10/2026)
//==================================================
// Entrada sem stop nao tem limite individual no servidor. Quando
// StoplessEmergencyPoints > 0 este vigia FECHA a posicao a mercado ao atingir
// a perda configurada em pontos. E a unica forma de "stop" sem stop: um SL
// colocado nesse nivel ja nasceria violado. 0 = automatico em R (v1.2.29).
// v1.2.13: 0 passou a significar AUTOMATICO.
// v1.2.29 (30/10/2026): o automatico deixou de ser 3xATR e passou a ser
// `StoplessEmergencyRMult` x 1R, onde 1R = max(ATR x StoplessArmATRMult,
// StoplessArmMinPoints) - a MESMA referencia usada para dimensionar o risco da
// entrada. Motivo medido em ai_feedback.csv (402 trades): a perda media (1,31)
// e 2,4x o ganho medio (0,55) e metade do prejuizo bruto vem de 12 trades. O
// corte antigo em 3xATR equivalia a ~3,75R, ou seja a posicao podia perder
// quase quatro vezes o que foi orcado para ela. 1,5R corta a cauda sem
// estrangular a entrada: o limite novo e SEMPRE menor ou igual ao antigo
// (3xATR com piso 150 pts), portanto esta mudanca so aperta, nunca afrouxa.
// v1.2.268 (07/12/2026) - O VIGIA PASSA A TER DONO.
//
// MEDIDO em 06/12/2026, conta real 391773676, 5 instancias abertas (BTCUSD
// M5/H1, ETHUSD M5, SOLUSD M5, DOGEUSD M5), build v1.2.267:
//   19:48:12.720 (ETHUSD,M5) [SEM STOP] VIGIA FECHOU #270061649 | SOLUSD |
//                perda 48 pts >= 45 (auto R)
//   19:48:12.744 (BTCUSD,M5) [SEM STOP] VIGIA FALHOU #270061649 | SOLUSD |
//                erro 4756
// A posicao do SOLUSD foi fechada pela instancia do ETHUSD e a instancia do
// BTCUSD tentou fechar a MESMA posicao 24 ms depois. O laco filtrava por
// POSITION_MAGIC (igual nas 5 instancias) e NUNCA por POSITION_SYMBOL:
// qualquer instancia fechava posicoes de QUALQUER simbolo usando os SEUS
// inputs de emergencia (StoplessArmMinPoints, StoplessEmergencyPoints,
// MaxRiskPerTradeUsd). Com um grafico por simbolo, cada vigia passa a olhar
// so o proprio simbolo. Quem opera varios simbolos num unico grafico desliga
// esta guarda.
input bool StoplessGuardOwnSymbolOnly = true;  // Vigia sem stop: so o simbolo do grafico

double StoplessEmergencyDistance(string symbol, double point)
{
   if(StoplessEmergencyPoints > 0)
      return((double)StoplessEmergencyPoints);

   // v1.2.37 P1.10: em conta REAL o guarda garante que existe teto de perda.
   // StoplessEmergencyRMult=0 continua a desligar o vigia em demo/backtest,
   // mas numa conta real passa a valer o piso do guarda (1,5R por omissao).
   double mult = RealGuardStoplessEmergencyRMult();

   if(mult <= 0.0)
      return(0.0);

   double atr  = GetATR(symbol);
   double umR  = ((atr > 0.0 && point > 0.0) ? (atr * StoplessArmATRMult / point) : 0.0);
   double piso = (double)StoplessArmMinPoints;

   if(umR < piso)
      umR = piso;

   return(umR * mult);
}

//==================================================
// TECTO DE PERDA DO VIGIA SEM STOP (v1.2.256)
//==================================================
// MEDIDO em 01/12/2026, antes de escrever esta linha: o vigia disparou na
// XAUUSD a 668 pts (668 x 0,01 x 0,01 lote = 6,68 USD) e a posicao fechou a
// 737 pts (7,37 USD), contra um tecto declarado de 7,00 USD. E o vigia nao
// consultava MaxRiskPerTradeUsd em lado nenhum: a distancia de emergencia e
// um numero de ATR (1,2 x ATR), nao um numero de dinheiro. Sempre que
// 1,2 x ATR x lote minimo passa do tecto, a perda excede-o POR CONSTRUCAO -
// nao e derrapagem, e aritmetica.
//
// Esta funcao devolve quantos PONTOS o orcamento permite perder para este
// volume, ja com reserva para o custo de sair a mercado (a distancia acima
// foi medida COM o custo dentro: 69 pts entre o gatilho e o fecho).
//   0.0 = sem tecto aplicavel (orcamento desligado ou ficha do simbolo sem
//         tick_value/tick_size) -> nao aperta nada e o vigia fica como estava.
// A conversao usa a ficha do PROPRIO simbolo: o mesmo numero de pontos vale
// coisas diferentes em pares, ouro e indices, e um valor fixo estaria errado
// em 12 dos 13 graficos.
#define STOPLESS_CAP_SPREAD_MULT 1.5   // folga sobre o spread corrente
double StoplessRiskCapPoints(string symbol, double point, double volume)
  {
   // v1.2.270: tecto EFECTIVO (piso micro incluido), o mesmo numero que o
   // motor de risco aplica ao lote. O bruto MaxRiskPerTradeUsd (3.00) nunca
   // esteve em vigor nesta conta: o [RISCO EM VIGOR] ja publicava 9.00 e o
   // vigia anunciava 3.00, portanto o corte e o risco declarado divergiam.
   // v1.2.270: tecto EFECTIVO (piso micro incluido), o mesmo numero que o
   // motor de risco aplica ao lote. O bruto MaxRiskPerTradeUsd (3.00) nunca
   // esteve em vigor nesta conta: o [RISCO EM VIGOR] ja publicava 9.00 e o
   // vigia anunciava 3.00, portanto o corte e o risco declarado divergiam.
   //
   // P1.3848 (13/12/2026): a formula passou a viver em Core/Config.mqh
   // (StoplessCapPointsForVolume) porque o Core/ExecutionEngine.mqh e'
   // incluido ANTES deste ficheiro e tem de medir o MESMO tecto antes de
   // abrir a ordem. Esta funcao fica como o nome que o vigia usa e delega
   // na fonte unica: mesma aritmetica, mesmo valor de retorno, mesma marca
   // TECTO risco efectivo no journal. Nenhum limite novo entra aqui.
   return(StoplessCapPointsForVolume(symbol, point, volume));
  }

// v1.2.277: o limite do vigia deixa de seguir o ATR ao vivo. MEDIDO no
// #270638982 (BTCUSD, 07/12): a entrada declarou "risco de referencia=12000
// pts" (= 1.20 USD ao lote 0.01, e o RR 1.67 publicado) e o vigia fechou a
// posicao com perda 26840 pts (= 2.68 USD) porque recalculou o ATR oito
// minutos depois, ja com a volatilidade 46% maior. O risco que o EA
// anunciava nao era o risco que o EA cortava: o RR publicado era ficcao
// (real ~0.76) e o orcamento do dia estourou num unico corte.
// O limite passa a ficar FIXADO na PRIMEIRA observacao da posicao sem
// stop, que e o instante em que a ordem nasceu: e a mesma R que o motor
// de risco publicou na entrada. Assim o numero anunciado e o numero
// cortado sao o mesmo. Vale por posicao -- nunca sobe ao vivo dentro da
// mesma posicao. O tecto em USD (StoplessRiskCapPoints) continua a
// apertar por cima, ao vivo, porque apertar nunca mente.
// Sem ficha de simbolo (limite 0.0) nao fixa nada: o vigia fica
// desligado como estava e nao herda um zero que o imobilizaria depois.
#define STOPLESS_FROZEN_MAX 64
// P1.3806 (11/12/2026): A TABELA DO LIMITE CONGELADO PASSA A SER LEGIVEL
// FORA DESTA FUNCAO. Era `static` LOCAL, portanto visivel apenas por
// StoplessFrozenLimit(), e por isso o [RESUMO] nao tinha como publicar o
// limite que o vigia aplica a uma posicao sem stop: dizia "stop=sem stop" e
// deixava o dono sem o numero que decide o corte. A MEDICAO que abriu isto,
// em 11/12/2026 05:30: #2012836826 BTCUSD SELL 0.01 (MagicNumber=2026003)
// sem SL na ordem e ZERO linhas "[SEM STOP] VIGIA ESCOPO" no journal depois
// da recarga das 05:37 -- o limite existia e nao era publicado em lado
// nenhum.
//
// A tabela passa para o ambito do modulo: continua a haver UMA tabela por
// programa (o `static` local tambem era unico), o congelamento continua a
// acontecer SO na primeira observacao de cada ticket e a linha
// "[SEM STOP] VIGIA FIXOU #..." continua a sair no mesmo instante - desde o
// P1.3833 sai de CheckStoplessEmergency() e publica o limite EFECTIVO (ja
// com o tecto aplicado), nao apenas o R da abertura. Nada
// muda no que o vigia FAZ; muda quem o consegue LER.
ulong  g_stoplessLimiteId[STOPLESS_FROZEN_MAX];
double g_stoplessLimitePts[STOPLESS_FROZEN_MAX];
ulong  g_stoplessLimiteVisto[STOPLESS_FROZEN_MAX];
int    g_stoplessLimiteUsados  = 0;
ulong  g_stoplessLimiteRelogio = 0;

double StoplessFrozenLimit(ulong ticket, double limiteVivo, bool &fixadoAgora)
{
   fixadoAgora = false;

   if(limiteVivo <= 0.0)
      return(0.0);

   g_stoplessLimiteRelogio++;

   int maisAntigo = -1;

   for(int i = 0; i < g_stoplessLimiteUsados; i++)
   {
      if(g_stoplessLimiteId[i] == ticket)
      {
         g_stoplessLimiteVisto[i] = g_stoplessLimiteRelogio;
         return(g_stoplessLimitePts[i]);
      }

      if(maisAntigo < 0 || g_stoplessLimiteVisto[i] < g_stoplessLimiteVisto[maisAntigo])
         maisAntigo = i;
   }

   int slot = (g_stoplessLimiteUsados < STOPLESS_FROZEN_MAX) ? g_stoplessLimiteUsados++ : maisAntigo;

   g_stoplessLimiteId[slot]    = ticket;
   g_stoplessLimitePts[slot]   = limiteVivo;
   g_stoplessLimiteVisto[slot] = g_stoplessLimiteRelogio;
   fixadoAgora = true;

   // P1.3833: o anuncio SAIU daqui. Ver CheckStoplessEmergency(), onde o
   // tecto de risco em USD ja foi aplicado e portanto se pode publicar o
   // limite EFECTIVO. O congelamento, o valor guardado e o instante em que
   // ele acontece continuam exactamente iguais.

   return(limiteVivo);
}

//==================================================
// LEITURA DO LIMITE DO VIGIA SEM STOP (P1.3806, 11/12/2026)
//==================================================
// Devolve, SEM congelar nada e SEM escrever no journal, o limite que o
// vigia CheckStoplessEmergency() aplicaria a esta posicao AGORA:
//   - o limite CONGELADO, se a posicao ja foi observada (a mesma 1R da
//     abertura, imune ao ATR que sobe);
//   - a distancia de emergencia calculada ao vivo, se ainda nao foi;
// e aplica por cima o tecto em USD (StoplessRiskCapPoints), que aperta
// sempre e nunca afrouxa.
//
// Porque NAO se chama StoplessFrozenLimit() daqui: essa funcao CONGELA na
// primeira chamada e escreve "[SEM STOP] VIGIA FIXOU #..." no journal. Um
// modulo de LEITURA (o [RESUMO]) a chamar aquilo fixaria o limite no
// instante errado e escreveria uma accao a partir de uma leitura.
//
// Devolve: 1 = limite publicado em limitePts/limiteUsd;
//          0 = sem limite calculavel (ficha do simbolo sem
//              tick_value/tick_size, ou volume/point invalidos);
//         -1 = vigia desligado pelo dono (StoplessEmergencyPoints = -1).
int StoplessGuardLimitForTicket(ulong ticket, string symbol, double point,
                                double volume, double &limitePts, double &limiteUsd)
{
   limitePts = 0.0;
   limiteUsd = 0.0;

   // Mesma guarda de CheckStoplessEmergency(): -1 significa "nao fechar".
   if(StoplessEmergencyPoints < 0)
      return(-1);

   if(ticket == 0 || symbol == "" || point <= 0.0 || volume <= 0.0)
      return(0);

   double limite = 0.0;

   for(int i = 0; i < g_stoplessLimiteUsados; i++)
      if(g_stoplessLimiteId[i] == ticket)
        {
         limite = g_stoplessLimitePts[i];
         break;
        }

   if(limite <= 0.0)
     {
      limite = StoplessEmergencyDistance(symbol, point);

      if(EnableStoplessEntry)
        {
         double multR = RealGuardStoplessEmergencyRMult();

         if(multR > 1.0)
            limite /= multR;
        }
     }

   double tectoPts = StoplessRiskCapPoints(symbol, point, volume);

   if(tectoPts > 0.0 && (limite <= 0.0 || tectoPts < limite))
      limite = tectoPts;

   if(limite <= 0.0)
      return(0);

   double tickSize  = SymbolInfoDouble(symbol, SYMBOL_TRADE_TICK_SIZE);
   double tickValue = SymbolInfoDouble(symbol, SYMBOL_TRADE_TICK_VALUE);
   double porPonto  = 0.0;

   if(tickSize > 0.0 && tickValue > 0.0)
      porPonto = tickValue * (point / tickSize) * volume;

   limitePts = limite;
   limiteUsd = (porPonto > 0.0 ? limite * porPonto : 0.0);

   return(1);
}

void CheckStoplessEmergency()
{
   // v1.2.278 (07/12/2026) - DECISAO DO DONO: vigia DESLIGADO.
   // StoplessEmergencyPoints = -1 passa a significar "nao fechar a posicao
   // sem stop". Nao se toca em StoplessEmergencyDistance() nem em
   // StoplessRiskDistancePoints() (Core/ExecutionEngine.mqh) de proposito: o
   // dimensionamento do lote continua a medir a mesma 1R; o que muda e apenas
   // a ACCAO de fechar. Sem vigia, uma posicao sem stop corre ate ao alvo em
   // dinheiro (GrowthLockProfit) ou ate ao stop out do servidor.
   if(StoplessEmergencyPoints < 0)
   {
      static bool vigiaDesligadoPublicado = false;

      if(!vigiaDesligadoPublicado)
      {
         vigiaDesligadoPublicado = true;

         Print("[SEM STOP] VIGIA DESLIGADO pelo dono (StoplessEmergencyPoints=-1) | ",
               _Symbol,
               " | sem corte automatico de perda: a posicao sem stop corre ate ao alvo ou ao stop out");
      }

      return;
   }

   // v1.2.268: prova em journal de que escopo e limite estao em vigor. Uma
   // linha por carga de instancia (latch static), sem throttle e sem ruido:
   // e a unica forma de o dono ver, sem abrir o dialogo de inputs, que o
   // vigia desta instancia olha SO o proprio simbolo e com que limite.
   static bool escopoVigiaPublicado = false;

   if(!escopoVigiaPublicado)
   {
      escopoVigiaPublicado = true;

      double pontoVigia  = SymbolInfoDouble(_Symbol, SYMBOL_POINT);
      double limiteVigia = StoplessEmergencyDistance(_Symbol, pontoVigia);

      Print("[SEM STOP] VIGIA ESCOPO | ", _Symbol,
            " | so o simbolo do grafico=", (StoplessGuardOwnSymbolOnly ? "SIM" : "NAO"),
            " | piso=", StoplessArmMinPoints, " pts",
            " | limite=", DoubleToString(limiteVigia, 0), " pts",
            " | tecto=", DoubleToString(RiskCapPerTradeUsd(), 2), " USD");
   }

   // v1.2.257 (P1b-7): a guarda de entrada saiu daqui. Com
   // EnableStoplessEntry=false o vigia ficava DESLIGADO por inteiro -- e a
   // distancia de emergencia NAO e zero nesse estado: usa
   // RealGuardStoplessEmergencyRMult() (piso 1.5) x max(0.8*ATR, 30 pts).
   // EnableStoplessEntry governa a ENTRADA sem SL; este vigia governa a
   // EXISTENCIA de uma posicao sem SL -- sao perguntas diferentes e a
   // segunda e de proteccao, nao de estrategia. A decisao passa a ser POR
   // POSICAO: quem ja tem SL cai no continue de POSITION_SL > 0.0 logo
   // abaixo, quem nao tem e fechado ao limite. O tecto StoplessRiskCapPoints
   // (v1.2.256) mantem-se: aperta so, nunca afrouxa.
   for(int i = PositionsTotal() - 1; i >= 0; i--)
   {
      ulong ticket = PositionGetTicket(i);

      if(ticket == 0)
         continue;

      if(!PositionSelectByTicket(ticket))
         continue;

      if(PositionGetInteger(POSITION_MAGIC) != MagicNumber)
         continue;

      if(PositionGetDouble(POSITION_SL) > 0.0)
         continue;

      string symbol = PositionGetString(POSITION_SYMBOL);

      // v1.2.268: ver a nota do input StoplessGuardOwnSymbolOnly. Sem este
      // continue o vigia de uma instancia fechava a posicao de outra.
      if(StoplessGuardOwnSymbolOnly && symbol != _Symbol)
         continue;

      long   type   = PositionGetInteger(POSITION_TYPE);
      double open   = PositionGetDouble(POSITION_PRICE_OPEN);
      double point  = SymbolInfoDouble(symbol, SYMBOL_POINT);

      if(point <= 0.0)
         point = _Point;

      double price = 0.0;

      if(type == POSITION_TYPE_BUY)
         price = SymbolInfoDouble(symbol, SYMBOL_BID);
      else if(type == POSITION_TYPE_SELL)
         price = SymbolInfoDouble(symbol, SYMBOL_ASK);
      else
         continue;

      if(price <= 0.0)
         continue;

      double perda = (type == POSITION_TYPE_BUY)
                     ? (open - price) / point
                     : (price - open) / point;

      // v1.2.279 (P1.3762): o corte passa a ser 1.0 R declarado e nao 1.5 R.
      // MEDIDO no #270638982 (BTCUSD, 07/12/2026): a entrada publicou
      // risco de referencia 12000 pts (= 1.20 USD ao lote 0.01) e o vigia
      // fechou a 26840 pts (= 2.68 USD), 2.23x o risco anunciado. A
      // distancia de emergencia vale UM R vezes
      // RealGuardStoplessEmergencyRMult() (1.5), logo dividir pelo
      // multiplicador devolve exactamente 1.0 R - o mesmo numero que o
      // motor de risco publicou, sem inventar um segundo R. O tecto em USD
      // (StoplessRiskCapPoints) continua a apertar por cima.
      double limiteVivo = StoplessEmergencyDistance(symbol, point);

      if(EnableStoplessEntry)
      {
         double multR = RealGuardStoplessEmergencyRMult();

         if(multR > 1.0)
            limiteVivo /= multR;
      }

      double volume = PositionGetDouble(POSITION_VOLUME);
      // v1.2.277: limite fixado na abertura desta posicao, nao ao vivo.
      bool   fixadoAgora = false;
      double limite = StoplessFrozenLimit(ticket, limiteVivo, fixadoAgora);
      // P1.3833: valor devolvido pela funcao (o R da abertura, congelado),
      // guardado para o anuncio poder mostrar os DOIS numeros.
      double congelado = limite;

      // v1.2.256: o limite passa a ser o MENOR entre a distancia de ATR e o
      // que o orcamento MaxRiskPerTradeUsd permite para ESTE volume. Aperta
      // so; nunca afrouxa. Sem ficha de simbolo utilizavel devolve 0.0 e o
      // vigia fica exactamente como estava.
      double tectoPts = StoplessRiskCapPoints(symbol, point, volume);
      bool   apertado = (tectoPts > 0.0 && limite > tectoPts);

      if(apertado)
         limite = tectoPts;

      // P1.3833: O ANUNCIO PASSA A PUBLICAR O LIMITE EFECTIVO.
      // MEDIDO em 12/12/2026 (build v1.2.327, conta demo 1302510369): o
      // #2013744150 anunciou 9614 pts no FIXOU e foi cortado a 9000 pts, 614
      // pts (6,4%) mais apertado, sem o anuncio dizer porque. O numero que
      // decide o corte e este, depois do tecto, e e este que passa a sair.
      // Sai no mesmo instante em que o limite e congelado (a funcao chamada
      // duas linhas acima), uma vez por posicao, antes da guarda de corte.
      if(fixadoAgora && limite > 0.0)
         Print("[SEM STOP] VIGIA FIXOU #", ticket, " | ", symbol,
               " | limite EFECTIVO=", DoubleToString(limite, 0), " pts",
               (apertado ? " | TECTO risco efectivo" : ""),
               " | R da abertura=", DoubleToString(congelado, 0),
               " pts (nao sobe com o ATR)");

      if(limite <= 0.0 || perda < limite)
         continue;

      ResetLastError();

      if(trade.PositionClose(ticket))
         Print("[SEM STOP] VIGIA FECHOU #", ticket, " | ", symbol,
               " | perda ", DoubleToString(perda, 0), " pts >= ",
               DoubleToString(limite, 0),
               ((StoplessEmergencyPoints > 0) ? " (fixo)" : " (auto R)"),
               (apertado ? " | TECTO risco efectivo" : ""));
      else
         {
            // v1.2.268: 4756 = posicao ja fechada no servidor. Com dois
            // graficos do mesmo simbolo (BTCUSD M5 e H1) o mesmo ticket pode
            // ser fechado por duas instancias: a corrida perdida nao e falha.
            int erroVigia = GetLastError();

            if(erroVigia != 4756)
               Print("[SEM STOP] VIGIA FALHOU #", ticket, " | ", symbol,
                     " | erro ", erroVigia);
         }

   }
}

//==================================================
// META DIARIA BATIDA -> PROTEGER O QUE ESTA ABERTO (29/10/2026)
//==================================================
// Pedido do dono: "chegando na meta do dia ja pode colocar stop na entrada ou
// acima da entrada". A meta e de lucro FECHADO (LucroRealizadoHojeUSD), mas o
// que esta aberto continua exposto. Esta rotina trava o resultado:
//   BUY  -> SL = entrada + trava   (nunca pior que a entrada)
//   SELL -> SL = entrada - trava   (nunca pior que a entrada)
// A trava e a mesma do stop armado no lucro (ATR, com piso em pontos), e o
// stop level do broker manda: se nao couber, aproxima do preco; se nem a
// entrada couber, espera o proximo tick.
void ProtectPositionsOnDailyTarget()
{
   if(!EnableDailyProfitTarget || !DailyProfitProtectPositions)
      return;

   double metaBase = EnableDailyTargetBalancePct ? DailyTargetEffectiveUsd()
                                                 : DailyProfitTargetUsd;

   if(metaBase <= 0.0)
      return;

   double pct  = MathMin(MathMax(DailyProfitSlowPercent, 0.0), 100.0);
   double meta = metaBase * pct / 100.0;

   if(meta <= 0.0)
      return;

   if(LucroRealizadoHojeUSD() < meta)
      return;

   for(int i = PositionsTotal() - 1; i >= 0; i--)
   {
      ulong ticket = PositionGetTicket(i);

      if(ticket == 0)
         continue;

      if(!PositionSelectByTicket(ticket))
         continue;

      if(PositionGetInteger(POSITION_MAGIC) != MagicNumber)
         continue;

      string symbol = PositionGetString(POSITION_SYMBOL);
      long   type   = PositionGetInteger(POSITION_TYPE);
      double open   = PositionGetDouble(POSITION_PRICE_OPEN);
      double sl     = PositionGetDouble(POSITION_SL);
      double tp     = PositionGetDouble(POSITION_TP);

      double point = SymbolInfoDouble(symbol, SYMBOL_POINT);
      if(point <= 0.0)
         point = _Point;

      double atr = GetATR(symbol);

      double trava = (atr > 0.0) ? (atr * StoplessLockATRMult / point)
                                 : (double)StoplessLockMinPoints;

      if(trava < (double)StoplessLockMinPoints)
         trava = (double)StoplessLockMinPoints;

      double minDist = MathMax((double)SymbolInfoInteger(symbol, SYMBOL_TRADE_STOPS_LEVEL), 10.0) * point;

      double price = 0.0;

      if(type == POSITION_TYPE_BUY)
         price = SymbolInfoDouble(symbol, SYMBOL_BID);
      else if(type == POSITION_TYPE_SELL)
         price = SymbolInfoDouble(symbol, SYMBOL_ASK);
      else
         continue;

      if(price <= 0.0)
         continue;

      int digits = (int)SymbolInfoInteger(symbol, SYMBOL_DIGITS);
      double novo = 0.0;

      if(type == POSITION_TYPE_BUY)
      {
         novo = open + trava * point;

         double maxAllowed = price - minDist;
         if(novo > maxAllowed)
            novo = maxAllowed;

         // Nunca pior que a entrada: a meta pedida e "entrada ou acima".
         if(novo < open)
            novo = open;

         if(novo > maxAllowed)
            continue;

         if(sl > 0.0 && novo <= sl)
            continue;
      }
      else
      {
         novo = open - trava * point;

         double minAllowed = price + minDist;
         if(novo < minAllowed)
            novo = minAllowed;

         if(novo > open)
            novo = open;

         if(novo < minAllowed)
            continue;

         if(sl > 0.0 && novo >= sl)
            continue;
      }

      novo = NormalizeDouble(novo, digits);

      ResetLastError();

      if(ModifyPositionByTicket(ticket, symbol, novo, tp))
         Print("[META DIA] STOP PROTEGIDO #", ticket, " | ", symbol,
               " | entrada=", DoubleToString(open, digits),
               " | SL=", DoubleToString(novo, digits));
      else
         Print("[META DIA] FALHA AO PROTEGER #", ticket, " | ", symbol,
               " | erro ", GetLastError());
   }
}

//==================================================
// SAIDA RAPIDA EM REGIME DE DISPARADA (29/10/2026)
//==================================================
// Pedido do dono: com volume alto e preco correndo, "se melhor ja fechar a
// posicao" quando o lucro passar de ~10 USD (ou um % do saldo, o que for
// maior). Sem volume, nada acontece aqui: quem cuida e o break-even/trailing.
double PulseQuickProfitTargetUsd()
{
   double alvo = PulseQuickProfitMinUsd;

   if(PulseQuickProfitBalancePct > 0.0)
   {
      double saldo = AccountInfoDouble(ACCOUNT_BALANCE);

      if(saldo > 0.0)
      {
         double porPct = saldo * PulseQuickProfitBalancePct / 100.0;

         if(porPct > alvo)
            alvo = porPct;
      }
   }

   // Teto absoluto: 3% de uma conta grande nao e 'saida rapida'. Com
   // PulseQuickProfitMaxUsd > 0 o alvo nunca passa desse valor.
   if(PulseQuickProfitMaxUsd > 0.0 && alvo > PulseQuickProfitMaxUsd)
      alvo = PulseQuickProfitMaxUsd;

   return(alvo);
}

void PulseQuickExit()
{
   if(!EnableMarketPulse)
      return;

   double alvo = PulseQuickProfitTargetUsd();

   if(alvo <= 0.0)
      alvo = 10.0;

   for(int i = PositionsTotal() - 1; i >= 0; i--)
   {
      ulong ticket = PositionGetTicket(i);

      if(ticket == 0)
         continue;

      if(!PositionSelectByTicket(ticket))
         continue;

      if(PositionGetInteger(POSITION_MAGIC) != MagicNumber)
         continue;

      string symbol = PositionGetString(POSITION_SYMBOL);

      double pulseVol = 0.0;
      double pulseVel = 0.0;
      ENUM_PULSE_REGIME regime = GetMarketPulse(symbol, pulseVol, pulseVel);

      // Mercado normal: sai daqui. A gestao paciente (break-even/trailing)
      // continua sendo a dona da posicao.
      if(regime == PULSE_NORMAL)
         continue;

      double lucro = PositionGetDouble(POSITION_PROFIT)
                   + PositionGetDouble(POSITION_SWAP);

      bool sairNoLucro = (lucro >= alvo);
      // REGRA DO DONO: saida SEMPRE no lucro. O freio de perda exige lucro
      // NEGATIVO, logo nunca fecha posicao no zero ou no positivo.
      bool sairNaPerda = (PulseQuickLossUsd > 0.0 && lucro < 0.0 &&
                          lucro <= -PulseQuickLossUsd);

      if(!sairNoLucro && !sairNaPerda)
         continue;

      ResetLastError();

      if(trade.PositionClose(ticket))
         Print("[SAIDA RAPIDA] FECHOU #", ticket, " | ", symbol,
               " | lucro=", DoubleToString(lucro, 2),
               " | alvo=", DoubleToString(alvo, 2),
               " | motivo=", (sairNoLucro ? "LUCRO" : "FREIO DE PERDA"),
               " | Regime=", PulseRegimeName(regime),
               " | Volume x", DoubleToString(pulseVol, 2));
      else
         Print("[SAIDA RAPIDA] FALHOU #", ticket, " | ", symbol,
               " | erro ", GetLastError());
   }
}

void ManagePositions()
{
   // SEM STOP: vigia de perda a mercado (somente se StoplessEmergencyPoints > 0)
   CheckStoplessEmergency();

   // REGIME DE DISPARADA: fecha no lucro sem esperar o alvo/trailing
   // v1.2.17: com a escada em dinheiro ligada, a saida e decidida por ela
   // (fechamento total no alvo em USD), nao pelo regime de disparada.
   if(!EnableMoneyLadder)
      PulseQuickExit();

   // META DIARIA BATIDA: trava entrada/entrada+trava em tudo que esta aberto
   ProtectPositionsOnDailyTarget();

   // Break-even management (iterates all positions internally)
   // v1.2.17: a escada em dinheiro e a UNICA dona de SL/TP quando ligada.
   // Break-even em R e escada em USD nao podem disputar o mesmo stop.
   if(EnableMoneyLadder)
      CheckMoneyLadder();
   else
      CheckBreakEven();

   for(int i=PositionsTotal()-1;i>=0;i--)
   {
      ulong ticket=PositionGetTicket(i);

      if(ticket==0)
         continue;

      if(!PositionSelectByTicket(ticket))
         continue;

      if(PositionGetInteger(POSITION_MAGIC)!=MagicNumber)
         continue;

      string symbol=PositionGetString(POSITION_SYMBOL);

      // O TP ANTES do parcial: se o parcial fecha parte da posicao, o TP
      // restante precisa ser ajustado sobre a posicao que sobrou, e o preco
      // pode ja ter saido da zona do alvo antigo.
      if(!EnableMoneyLadder)
         ApproxTakeProfit(symbol,ticket);
      if(!EnableMoneyLadder)
         TrailingStopATR(symbol,ticket);
      // v1.2.17: a escada em dinheiro fecha a posicao INTEIRA no alvo em
      // USD, portanto a parcial de 30% fica desligada quando ela esta ativa.
      if(!EnableMoneyLadder)
         PartialClose(symbol,ticket);
   }
}

#endif

