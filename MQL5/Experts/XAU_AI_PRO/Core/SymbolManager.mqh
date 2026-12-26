// XAU_AI_PRO v1.2.9
#ifndef SYMBOLMANAGER_MQH
#define SYMBOLMANAGER_MQH

#include "../Core/Config.mqh"

//==================================================
// SYMBOL STORAGE
//==================================================

string ActiveSymbols[];

//--------------------------------------------------
// ESTADO DE SINCRONIZACAO (v1.2.0)
// Quando o terminal inicia, os simbolos ainda nao
// estao sincronizados. Antes isso fazia o OnInit
// falhar com code 1 / symbol synchronization timeout.
// Agora a resolucao e adiada e tentada de novo
// em OnTick/OnTimer (UpdateSymbolManager).
//--------------------------------------------------
bool SymbolsPending     = false;   // ha simbolos aguardando sincronizacao
bool SymbolsResolved    = false;   // resolucao concluida com sucesso
datetime LastSymbolRetry= 0;       // throttle do retry
int  SymbolRetryCount   = 0;       // retries do episodio atual (cap anti-loop v1.2.1)

// Maximo de retries de sincronizacao antes de desistir e liberar o
// pipeline com os simbolos ja resolvidos. 12 x 5s = ~60s de tolerancia
// no boot; simbolos inexistentes na corretora (ex.: US30/US500/USTEC)
// nao devem travar o EA para sempre.
#define SYMBOL_RETRY_MAX 12

//==================================================
// HELPERS
//==================================================

bool IsSymbolTradeable(string symbol)
{
   if(symbol == "")
      return false;

   ResetLastError();

   if(!SymbolSelect(symbol, true))
   {
      // 4301 = simbolo realmente desconhecido.
      // Qualquer outro erro (ex.: 4106, 4801) normalmente
      // significa que o simbolo ainda nao sincronizou.
      // v1.2.1: NAO seta mais SymbolsPending aqui. Candidatos
      // de fallback inexistentes (US30/US500/USTEC e sufixos
      // testados em ResolveBrokerSymbol) geram erros != 4301
      // a cada init/retry e travavam o OnTick antes do
      // RunTradePipeline. A pendencia real de boot continua
      // detectada pelo Market Watch vazio (ResolveBrokerSymbol)
      // e pelos fallbacks do _Symbol na InitSymbolManager.
      return false;
   }

   long tradeMode = SymbolInfoInteger(symbol, SYMBOL_TRADE_MODE);
   if(tradeMode == SYMBOL_TRADE_MODE_DISABLED)
   {
      // 23/11/2026: medido 240 linhas em 20 000 de journal so deste aviso -
      // o mesmo simbolo desactivado e re-resolvido em cada ciclo/recarga.
      // Passa a 1x/dia por CONTA e simbolo. A recusa (return false) e igual.
      if(AccountLogGatePodeImprimir("symmg_trade_off_" + symbol, 86400))
         Print("SYMBOL MANAGER | Trade disabled | ", symbol);

      return false;
   }

   if(tradeMode == SYMBOL_TRADE_MODE_CLOSEONLY)
   {
      if(AccountLogGatePodeImprimir("symmg_closeonly_" + symbol, 86400))
         Print("SYMBOL MANAGER | Close-only mode | ", symbol);

      return false;
   }

   return true;
}

string NormalizeInputSymbol(string symbol)
{
   StringTrimLeft(symbol);
   StringTrimRight(symbol);

   // Remove sufixo "c" apenas para casos conhecidos (contas cent/raw)
   string knownCent[] = {"XAUUSDc", "BTCUSDc", "ETHUSDc", "EURUSDc", "GBPUSDc", "USDJPYc"};
   for(int i = 0; i < ArraySize(knownCent); i++)
   {
      if(StringCompare(symbol, knownCent[i], false) == 0)
         return StringSubstr(symbol, 0, StringLen(symbol) - 1);
   }

   return symbol;
}

//==================================================
// RESOLVE BROKER SYMBOL
//==================================================

string ResolveBrokerSymbol(string symbol)
{
   StringTrimLeft(symbol);
   StringTrimRight(symbol);

   if(symbol == "")
   {
      Print("SYMBOL MANAGER | Empty symbol requested");
      return "";
   }

   string baseSymbol = NormalizeInputSymbol(symbol);

   string candidates[];
   ArrayResize(candidates, 16);

   candidates[0]  = symbol;
   candidates[1]  = baseSymbol;
   candidates[2]  = baseSymbol + "c";
   candidates[3]  = baseSymbol + ".";
   candidates[4]  = baseSymbol + "#";
   candidates[5]  = baseSymbol + "m";
   candidates[6]  = baseSymbol + "micro";
   candidates[7]  = baseSymbol + ".pro";
   candidates[8]  = baseSymbol + "_i";
   candidates[9]  = baseSymbol + ".cash";
   candidates[10] = baseSymbol + ".r";
   candidates[11] = "";
   candidates[12] = "";
   candidates[13] = "";
   candidates[14] = "";
   candidates[15] = "";

   if(baseSymbol == "XAUUSD")
   {
      candidates[11] = "GOLD";
      candidates[12] = "GOLD#";
      candidates[13] = "XAUUSDm";
      candidates[14] = "XAUUSDmicro";
      candidates[15] = "XAUUSD.pro";
   }
   else
   if(baseSymbol == "BTCUSD")
   {
      candidates[11] = "BTCUSD#";
      candidates[12] = "BTCUSDm";
      candidates[13] = "BTCUSDmicro";
      candidates[14] = "BTCUSD.pro";
      candidates[15] = "BTCUSD.cash";
   }
   else
   if(baseSymbol == "ETHUSD")
   {
      candidates[11] = "ETHUSD#";
      candidates[12] = "ETHUSDm";
      candidates[13] = "ETHUSDmicro";
      candidates[14] = "ETHUSD.pro";
      candidates[15] = "ETHUSD.cash";
   }

   for(int i = 0; i < ArraySize(candidates); i++)
   {
      if(candidates[i] == "")
         continue;

      if(IsSymbolTradeable(candidates[i]))
      {
         // v1.2.81 (02/11/2026) - P1.68: medido 7 955 linhas hoje, quase todas
         // a dizer o obvio (XAUUSD -> XAUUSD). So interessa quando ha
         // REMAPEAMENTO real entre o nome pedido e o nome do broker.
         if(StringCompare(candidates[i], symbol, false) != 0)
            if(AccountLogGatePodeImprimir("symres_" + symbol, 3600))
               Print("SYMBOL MANAGER | Resolved: ", symbol, " -> ", candidates[i]);
         return candidates[i];
      }
   }

   // Fallback 1: match exato no Market Watch
   int total = SymbolsTotal(true);
   for(int i = 0; i < total; i++)
   {
      string broker = SymbolName(i, true);

      if(StringCompare(broker, symbol, false) == 0 ||
         StringCompare(broker, baseSymbol, false) == 0)
      {
         if(IsSymbolTradeable(broker))
         {
            if(AccountLogGatePodeImprimir("symexact_" + symbol, 3600))
               Print("SYMBOL MANAGER | Exact match: ", symbol, " -> ", broker);
            return broker;
         }
      }
   }

   // Fallback 2: match parcial (mais permissivo, mas logado)
   // v1.2.1: protecao para Market Watch vazio (boot/sincronizacao pendente)
   if(total <= 0)
   {
      Print("SYMBOL MANAGER | Market Watch vazio (sincronizacao pendente) | ", symbol);
      SymbolsPending = true;
      return "";
   }
   for(int i = 0; i < total; i++)
   {
      string broker = SymbolName(i, true);

      if(StringFind(broker, baseSymbol, 0) == 0)
      {
         if(IsSymbolTradeable(broker))
         {
            if(AccountLogGatePodeImprimir("sympart_" + symbol, 3600))
               Print("SYMBOL MANAGER | Partial match: ", symbol, " -> ", broker);
            return broker;
         }
      }
   }

   Print("SYMBOL MANAGER | Symbol not found: ", symbol);
   return "";
}

//==================================================
// INIT
//==================================================

bool SymbolAlreadyActive(string symbol)
{
   int total = ArraySize(ActiveSymbols);
   for(int i = 0; i < total; i++)
   {
      if(StringCompare(ActiveSymbols[i], symbol, false) == 0)
         return true;
   }
   return false;
}

//--------------------------------------------------
// v1.2.252: le a lista de simbolos do ficheiro de universo, se existir.
// Devolve true e preenche `lista` (separada por virgulas) quando o ficheiro
// existe e tem pelo menos um simbolo; false mantem o comportamento anterior
// (input Symbols). Falha em silencio: um ficheiro ilegivel nao pode impedir
// o EA de arrancar, e o [SYMS] publica sempre de onde veio o universo.
//--------------------------------------------------
string s_universoFicheiro = "";

bool UniverseDoFicheiro(string &lista)
{
   lista = "";

   if(SymbolsFile == "")
      return false;

   int h = FileOpen(SymbolsFile, FILE_READ | FILE_TXT | FILE_ANSI | FILE_SHARE_READ);

   if(h == INVALID_HANDLE)
      return false;

   while(!FileIsEnding(h))
   {
      string linha = FileReadString(h);

      StringTrimLeft(linha);
      StringTrimRight(linha);

      if(linha == "")
         continue;

      ushort primeiro = StringGetCharacter(linha, 0);

      if(primeiro == '#' || primeiro == ';')
         continue;

      int corte = StringFind(linha, "#");

      if(corte > 0)
      {
         linha = StringSubstr(linha, 0, corte);
         StringTrimRight(linha);
      }

      if(linha == "")
         continue;

      if(lista != "")
         lista += ",";

      lista += linha;
   }

   FileClose(h);

   return(lista != "");
}

bool InitSymbolManager()
{
   ArrayResize(ActiveSymbols, 0);

   if(!EnableMultiSymbol)
   {
      ArrayResize(ActiveSymbols, 1);

      // Tenta resolver o simbolo do grafico para a convencao da corretora.
      // Se nao encontrar um tradeable, usa _Symbol diretamente.
      string resolved = ResolveBrokerSymbol(_Symbol);
      if(resolved != "" && IsSymbolTradeable(resolved))
      {
         ActiveSymbols[0] = resolved;
         Print("SYMBOL MANAGER | Single-symbol mode mapped: ", _Symbol, " -> ", resolved);
      }
      else
      {
         ActiveSymbols[0] = _Symbol;
         if(!IsSymbolTradeable(ActiveSymbols[0]))
         {
            // Nao e fatal: o simbolo pode ainda nao estar sincronizado.
            // O retry (UpdateSymbolManager) tenta de novo em OnTick/OnTimer.
            Print("SYMBOL MANAGER | _Symbol ainda nao negociavel (pendente): ", ActiveSymbols[0]);
            SymbolsPending = true;
         }
         Print("SYMBOL MANAGER | Single-symbol mode: ", ActiveSymbols[0]);
      }

      return true;
   }

   // v1.2.252: a lista base pode vir do FICHEIRO de universo. O ficheiro
   // ganha a input porque e o unico caminho que nao custa a permissao por
   // grafico: muda-se o ficheiro e o OnTimer recarrega ActiveSymbols.
   string listaBase        = Symbols;
   string listaFicheiro    = "";
   bool   universoFicheiro = false;

   if(UniverseDoFicheiro(listaFicheiro))
     {
      listaBase          = listaFicheiro;
      universoFicheiro   = true;
      s_universoFicheiro = listaFicheiro;
     }

   string temp[];
   int count = StringSplit(listaBase, ',', temp);

   if(count <= 0)
   {
      ArrayResize(ActiveSymbols, 1);
      ActiveSymbols[0] = _Symbol;

      if(!IsSymbolTradeable(ActiveSymbols[0]))
      {
         Print("SYMBOL MANAGER | _Symbol ainda nao negociavel (pendente): ", ActiveSymbols[0]);
         SymbolsPending = true;
      }

      Print("SYMBOL MANAGER | Fallback single-symbol mode: ", ActiveSymbols[0]);
      return true;
   }

   // v1.2.87 (02/11/2026) - P1.74: MEDIDO 9 863 linhas/dia so neste modulo e
   // 57 delas num unico arranque de 16 graficos. Nada disto era evento: era o
   // mesmo retrato da configuracao repetido por instancia. Passa a UMA linha.
   int    totalMW    = SymbolsTotal(true);
   string duplicados = "";

   // v1.2.206 (11/11/2026): simbolos retirados por SymbolsExclude. Contados
   // para a linha [SYMS] provar que a exclusao agiu, em vez de a lista
   // parecer apenas mais curta do que a configuracao.
   int    excluidos      = 0;
   string listaExcluidos = "";

   // v1.2.360 (26/12/2026) - R31: O UNIVERSO VISITAVA SIMBOLO QUE A ALLOWLIST
   // JA RECUSA. MEDIDO em 23/12/2026 no journal da conta 1302510369, grafico
   // GOLD: dez linhas "[RISK] SIMBOLO FORA DA LISTA | XRPUSD |
   // permitidos=BTCUSD,ETHUSD | nenhuma ordem enviada" entre 16:14:14 e
   // 23:00:14 - cada uma o fim de uma visita do scanner a um simbolo que o
   // ExecutionEngine recusa sempre, e uma delas com GOLD. Visita que nao pode
   // virar ordem gasta tick, ATR, ADX e leitura de sinal para terminar em
   // recusa, e ainda enche o journal. O universo passa a ser filtrado pela
   // MESMA funcao que decide a execucao (SymbolAllowedToTrade), e o numero
   // sai na linha [SYMS] para a divergencia nunca mais ficar muda.
   // DIRECAO: SO RESTRINGE o que e VISITADO. Nenhum limite, lote, alvo,
   // SL/TP, spread, RR, piso/confianca de IA, EdgeGate, MTF, allowlist ou
   // regra de entrada/saida foi tocado - a execucao continua a recusar
   // exactamente o mesmo que antes, e o simbolo do grafico continua a entrar
   // na lista para a instancia poder relatar o proprio estado.
   int    foraAllowlist      = 0;
   string listaForaAllowlist = "";

   for(int i = 0; i < count; i++)
   {
      string symbol = ResolveBrokerSymbol(temp[i]);

      if(symbol == "")
         continue;

      if(SymbolExcluido(symbol))
      {
         if(listaExcluidos != "")
            listaExcluidos += ",";
         listaExcluidos += symbol;
         excluidos++;
         continue;
      }

      // v1.2.360: simbolo que a allowlist recusa nao e visitado (custo sem
      // desfecho: o ExecutionEngine recusaria a ordem no fim da visita).
      if(!SymbolAllowedToTrade(symbol))
      {
         if(listaForaAllowlist != "")
            listaForaAllowlist += ",";
         listaForaAllowlist += symbol;
         foraAllowlist++;
         continue;
      }

      if(SymbolAlreadyActive(symbol))
      {
         if(duplicados != "")
            duplicados += ",";
         duplicados += symbol;
         continue;
      }

      int size = ArraySize(ActiveSymbols);
      ArrayResize(ActiveSymbols, size + 1);
      ActiveSymbols[size] = symbol;
   }


   //--------------------------------------------------
   // v1.2.167 (05/11/2026) - P1.130: UNIVERSO UNIVERSAL.
   // MEDIDO em 05/11 as 21:30, conta 113568614: Market Watch com 21 simbolos,
   // `Symbols` com 11, e 10 simbolos do Market Watch fora da lista (AMD, MSFT,
   // INTC, NVDA, GOLD, USDCLP, USDCOP, USDCZK, USDRUB e USDSGD). A instancia
   // mestre percorre ActiveSymbols, logo esses 10 NUNCA eram avaliados; tres
   // deles (USDCZK, USDRUB e USDSGD) tinham grafico aberto no perfil e ficavam
   // a operar apenas por si mesmos, sem passar pelo pipeline. O universo do EA
   // era um retrato fixo que comecava em XAUUSD.
   // Agora o universo e o do TERMINAL: os simbolos de `Symbols` (base, por
   // ordem de prioridade) mais o Market Watch mais o simbolo do proprio
   // grafico. Nenhum simbolo e privilegiado. Com SymbolsFromMarketWatch=false
   // fica o comportamento anterior (Symbols + simbolo do grafico).
   int mwAdicionados = 0;

   if(SymbolsFromMarketWatch)
     {
      int totalMWAdd = SymbolsTotal(true);

      for(int mw = 0; mw < totalMWAdd; mw++)
        {
         string mwSymbol = SymbolName(mw, true);

         if(mwSymbol == "")
            continue;

         if(SymbolExcluido(mwSymbol))
         {
            if(listaExcluidos != "")
               listaExcluidos += ",";
            listaExcluidos += mwSymbol;
            excluidos++;
            continue;
         }

         if(!SymbolAllowedToTrade(mwSymbol))
         {
            if(listaForaAllowlist != "")
               listaForaAllowlist += ",";
            listaForaAllowlist += mwSymbol;
            foraAllowlist++;
            continue;
         }

         if(SymbolAlreadyActive(mwSymbol))
            continue;

         if(!IsSymbolTradeable(mwSymbol))
            continue;

         int mwSize = ArraySize(ActiveSymbols);
         ArrayResize(ActiveSymbols, mwSize + 1);
         ActiveSymbols[mwSize] = mwSymbol;
         mwAdicionados++;
        }
     }

   // O simbolo do GRAFICO entra sempre, mesmo fora de `Symbols` e fora do
   // Market Watch: e o unico simbolo que este programa tem a vista garantida.
   string selfResolved = ResolveBrokerSymbol(_Symbol);
   if(selfResolved == "")
      selfResolved = _Symbol;

   bool graficoAdicionado = false;

   // v1.2.206: o proprio grafico pode estar no simbolo excluido. Nao entra,
   // e a recusa e contada para o operador ver que a exclusao venceu o
   // privilegio do simbolo do grafico.
   if(SymbolExcluido(selfResolved))
     {
      if(listaExcluidos != "")
         listaExcluidos += ",";
      listaExcluidos += selfResolved;
      excluidos++;
     }
   else if(!SymbolAlreadyActive(selfResolved) && IsSymbolTradeable(selfResolved))
     {
      int selfSize = ArraySize(ActiveSymbols);
      ArrayResize(ActiveSymbols, selfSize + 1);
      ActiveSymbols[selfSize] = selfResolved;
      graficoAdicionado = true;
     }

   // P2.00: e configuracao estatica, nao um evento - 1x/dia por CONTA. A linha
   // que o P1.19 publicava continua, agora com o universo JA completo e com a
   // origem dita por extenso (antes avisava que o simbolo do grafico nao estava
   // em `Symbols` e nada era feito com essa informacao).
   // v1.2.206: linha propria, com gate proprio. A [SYMS] UNIVERSO e 1x/dia
   // por conta e por isso nao serve para provar a exclusao num reinicio.
   if(excluidos > 0 && AccountLogGatePodeImprimir("syms_exclusao", 3600))
      Print("[SYMS] EXCLUIDOS | ", listaExcluidos, " | retirados=", excluidos,
            " | deSymbols=", count, " | ativos=", ArraySize(ActiveSymbols));

   if(AccountLogGatePodeImprimir("syms_universo", 86400))
      Print("[SYMS] UNIVERSO | marketwatch=", totalMW, " | deSymbols=", count,
            " | adicionadosDoMarketWatch=", mwAdicionados,
            " | foraAllowlist=", foraAllowlist, (listaForaAllowlist != "" ? (" (" + listaForaAllowlist + ")") : ""), " | excluidos=", excluidos, (listaExcluidos != "" ? (" (" + listaExcluidos + ")") : ""),
            " | grafico=", selfResolved, (graficoAdicionado ? " (adicionado)" : ""),
            " | ativos=", ArraySize(ActiveSymbols), " | origem=",
            (SymbolsFromMarketWatch ? "Symbols+MarketWatch+grafico" : "Symbols+grafico"));
   string listaAtivos = "";
   for(int i = 0; i < ArraySize(ActiveSymbols); i++)
   {
      if(i > 0)
         listaAtivos += ",";
      listaAtivos += ActiveSymbols[i];
   }

   if(LogInicioDetalhe()) Print("[SYMS] configurados=", count, " | ativos=", ArraySize(ActiveSymbols),
         " | marketwatch=", totalMW, " | fonte=", (universoFicheiro ? ("ficheiro:" + SymbolsFile) : "input:Symbols"), " | grafico=", _Symbol,
         (duplicados != "" ? (" | duplicados=" + duplicados) : ""),
         " | ", listaAtivos, " | mwAdicionados=", mwAdicionados);

   if(ArraySize(ActiveSymbols) == 0)
   {
      Print("SYMBOL MANAGER | WARNING: No symbols resolved, using _Symbol: ", _Symbol);
      ArrayResize(ActiveSymbols, 1);
      ActiveSymbols[0] = _Symbol;

      if(!IsSymbolTradeable(ActiveSymbols[0]))
      {
         // Nao e fatal: apenas sinaliza que a sincronizacao esta pendente.
         Print("SYMBOL MANAGER | WARNING: _Symbol ainda nao negociavel (pendente): ", ActiveSymbols[0]);
         SymbolsPending = true;
      }
   }

   return true;
}

//==================================================
// UPDATE (RETRY) - SIMBOLOS PENDENTES
// Chamado em OnTick/OnTimer enquanto SymbolsPending.
// Reexecuta a resolucao com throttle para nao travar
// o OnInit nem inundar o log quando o terminal inicia
// antes da sincronizacao dos simbolos.
//==================================================

bool UpdateSymbolManager()
{
   if(!SymbolsPending)
      return true;

   datetime now = TimeCurrent();

   if(now - LastSymbolRetry < 5)
      return false;

   LastSymbolRetry  = now;
   SymbolRetryCount++;

   //--------------------------------------------------
   // CAP ANTI-LOOP (v1.2.1)
   // Se apos SYMBOL_RETRY_MAX tentativas algum simbolo
   // continuar sem sincronizar (ex.: US30/US500/USTEC
   // inexistentes na corretora), desiste da pendencia e
   // libera o pipeline com os simbolos ja resolvidos.
   // Sem isso o OnTick retorna antes do RunTradePipeline
   // para sempre e o EA nunca avalia sinais.
   //--------------------------------------------------
   if(SymbolRetryCount >= SYMBOL_RETRY_MAX)
   {
      SymbolsPending   = false;
      SymbolsResolved  = true;
      SymbolRetryCount = 0;
      Print("SYMBOL MANAGER | WARNING: sincronizacao nao concluida apos ",
            SYMBOL_RETRY_MAX, " tentativas. Liberando operacao com ",
            ArraySize(ActiveSymbols), " simbolo(s) ativo(s).");
      return true;
   }

   Print("SYMBOL MANAGER | Retentando sincronizacao de simbolos (",
         SymbolRetryCount, "/", SYMBOL_RETRY_MAX, ")...");

   SymbolsPending = false;
   InitSymbolManager();

   if(!SymbolsPending)
   {
      SymbolsResolved  = true;
      SymbolRetryCount = 0;
      Print("SYMBOL MANAGER | Simbolos sincronizados com sucesso (", ArraySize(ActiveSymbols), ")");
   }

   return !SymbolsPending;
}

//==================================================
// RECARGA A QUENTE DO UNIVERSO (v1.2.252)
// Chamado no OnTimer. Se o ficheiro de universo mudou, reconstroi
// ActiveSymbols SEM reanexar o EA - e por isso sem tocar no bit
// MQL_TRADE_ALLOWED do grafico.
//==================================================

bool SymbolManagerHotReload()
{
   if(SymbolsFile == "")
      return false;

   static datetime s_proximaLeitura = 0;
   datetime agora = TimeLocal();

   if(s_proximaLeitura != 0 && agora < s_proximaLeitura)
      return false;

   s_proximaLeitura = agora + 60;

   string lista = "";

   if(!UniverseDoFicheiro(lista))
      return false;

   if(lista == s_universoFicheiro)
      return false;

   int antes = ArraySize(ActiveSymbols);

   SymbolsPending = false;
   InitSymbolManager();

   // v1.2.253 (06/12/2026): com EnableMultiSymbol=false o InitSymbolManager sai
   // antes de ler o ficheiro, portanto s_universoFicheiro fica vazio e o aviso
   // abaixo voltava a sair a cada 60 s em cada grafico (5 graficos = ~7.200
   // linhas/dia de journal). Aqui a lista lida e registada UMA vez: o aviso
   // passa a sair apenas quando o conteudo do ficheiro muda de facto. O
   // universo continua NAO aplicado e nenhum simbolo, lote ou regra opera-
   // cional e alterado.
   if(!EnableMultiSymbol)
     {
      Print("[SYMS] RECARGA | ficheiro=", SymbolsFile, " | leitura=", lista,
            " | universo NAO aplicado (EnableMultiSymbol=false) | ativos=", ArraySize(ActiveSymbols));
      s_universoFicheiro = lista;
      return false;
     }

   if(lista != s_universoFicheiro)
     {
      Print("[SYMS] RECARGA | ficheiro=", SymbolsFile, " | leitura=", lista,
            " | universo NAO aplicado | ativos=", ArraySize(ActiveSymbols));
      return false;
     }

   Print("[SYMS] RECARGA | ficheiro=", SymbolsFile, " | antes=", antes,
         " | agora=", ArraySize(ActiveSymbols), " | ", lista);
   return true;
}

//==================================================
// STATUS
//==================================================

bool AreSymbolsReady()
{
   return !SymbolsPending;
}

//==================================================
// TOTAL
//==================================================

int TotalSymbols()
{
   return ArraySize(ActiveSymbols);
}

//==================================================
// GET SYMBOL
//==================================================

string GetTradeSymbol(int index)
{
   if(index < 0 || index >= ArraySize(ActiveSymbols))
      return "";

   return ActiveSymbols[index];
}

//==================================================
// RELEASE
//==================================================

void ReleaseSymbolManager()
{
   ArrayFree(ActiveSymbols);
}

#endif


