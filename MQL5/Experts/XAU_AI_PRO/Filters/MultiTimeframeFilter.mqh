// XAU_AI_PRO v1.2.9
#ifndef MULTITIMEFRAMEFILTER_MQH
#define MULTITIMEFRAMEFILTER_MQH

//==================================================
// MULTI TIMEFRAME FILTER
// XAU_AI_PRO v1.2.9
// MULTI SYMBOL
//==================================================

//==================================================
// CONFIG
//==================================================

input ENUM_TIMEFRAMES ConfirmTF1 = PERIOD_M15;

input int MTF_FastEMA = 20;
input int MTF_SlowEMA = 50;

input bool MTFUseClosedCandle = true;


//==================================================
// CACHE DE HANDLES M15  (v1.2.245 | P1.3676)
// Antes, GetMTFValues criava dois iMA M15 e devolvia-os ao terminal na MESMA
// chamada, e o CopyBuffer imediatamente a seguir a criacao devolvia 0 barras:
// ConfirmBuyMTF e ConfirmSellMTF respondiam false sempre e o portao
// EnableMTFConfirmation recusava 100% dos sinais (0 LONG em 14 trades).
// Agora os handles vivem num cache por simbolo, criados uma vez, registados
// no HandleRegistry (para nenhum XAI_HandleReleaseIfUnowned de outro modulo os
// devolver ao terminal) e libertados so em ReleaseMTF/OnDeinit.
//==================================================

#define MTF_CACHE_MAX   64
#define MTF_READY_TRIES 40
#define MTF_READY_SLEEP 5

string g_mtfSymbol[MTF_CACHE_MAX];
int    g_mtfFast[MTF_CACHE_MAX];
int    g_mtfSlow[MTF_CACHE_MAX];
int    g_mtfCount  = 0;
int    g_mtfAvisos = 0;


//==================================================
// INIT
// Mantido por compatibilidade com o EA atual
// Os handles agora são criados por símbolo sob demanda
//==================================================

bool InitMTF()
{
   // v1.2.88 (02/11/2026) - P1.75: tag [MTF], a mesma informacao numa linha.
   if(LogInicioDetalhe()) Print("[MTF] INIT | TF=", EnumToString(ConfirmTF1),
         " | FAST=", MTF_FastEMA, " | SLOW=", MTF_SlowEMA);

   g_mtfCount=0;
   g_mtfAvisos=0;

   for(int i=0;i<MTF_CACHE_MAX;i++)
   {
      g_mtfFast[i]=INVALID_HANDLE;
      g_mtfSlow[i]=INVALID_HANDLE;
      g_mtfSymbol[i]="";
   }

   return true;
}


//==================================================
// RELEASE
// v1.2.245 - P1.3676: so aqui os dois iMA voltam ao terminal
//==================================================

void ReleaseMTF()
{
   for(int i=0;i<g_mtfCount;i++)
   {
      if(g_mtfFast[i]!=INVALID_HANDLE)
         XAI_HandleRelease(g_mtfFast[i]);

      if(g_mtfSlow[i]!=INVALID_HANDLE)
         XAI_HandleRelease(g_mtfSlow[i]);

      g_mtfFast[i]=INVALID_HANDLE;
      g_mtfSlow[i]=INVALID_HANDLE;
      g_mtfSymbol[i]="";
   }

   g_mtfCount=0;
}


//==================================================
// CREATE EMA HANDLES
//==================================================

bool CreateMTFHandles(
   string symbol,
   int &fastHandle,
   int &slowHandle
)
{
   fastHandle=INVALID_HANDLE;
   slowHandle=INVALID_HANDLE;

   if(symbol=="")
      return false;

   if(!SymbolSelect(symbol,true))
   {
      Print(
         "MTF SYMBOL SELECT ERROR | ",
         symbol
      );

      return false;
   }

   fastHandle=
      iMA(
         symbol,
         ConfirmTF1,
         MTF_FastEMA,
         0,
         MODE_EMA,
         PRICE_CLOSE
      );

   slowHandle=
      iMA(
         symbol,
         ConfirmTF1,
         MTF_SlowEMA,
         0,
         MODE_EMA,
         PRICE_CLOSE
      );

   if(
      fastHandle==INVALID_HANDLE ||
      slowHandle==INVALID_HANDLE
   )
   {
      Print(
         "MTF HANDLE ERROR | ",
         symbol
      );

      if(fastHandle!=INVALID_HANDLE)
      {
         XAI_HandleReleaseIfUnowned(
            fastHandle
         );

         fastHandle=INVALID_HANDLE;
      }

      if(slowHandle!=INVALID_HANDLE)
      {
         XAI_HandleReleaseIfUnowned(
            slowHandle
         );

         slowHandle=INVALID_HANDLE;
      }

      return false;
   }

   return true;
}


//==================================================
// CACHE: LOCALIZAR ENTRADA
//==================================================

int MTFCacheSlot(
   const string symbol
)
{
   for(int i=0;i<g_mtfCount;i++)
   {
      if(g_mtfSymbol[i]==symbol)
         return i;
   }

   return -1;
}


//==================================================
// CACHE: ESQUECER ENTRADA
// Devolve os dois numeros ao terminal e deixa o lugar vazio
//==================================================

void MTFCacheForget(
   const int slot
)
{
   if(slot<0 || slot>=g_mtfCount)
      return;

   if(g_mtfFast[slot]!=INVALID_HANDLE)
      XAI_HandleRelease(g_mtfFast[slot]);

   if(g_mtfSlow[slot]!=INVALID_HANDLE)
      XAI_HandleRelease(g_mtfSlow[slot]);

   g_mtfFast[slot]=INVALID_HANDLE;
   g_mtfSlow[slot]=INVALID_HANDLE;
   g_mtfSymbol[slot]="";
}


//==================================================
// CACHE: CRIAR E GUARDAR
//==================================================

bool MTFCacheBuild(
   const string symbol,
   int &fastHandle,
   int &slowHandle
)
{
   fastHandle=INVALID_HANDLE;
   slowHandle=INVALID_HANDLE;

   if(!CreateMTFHandles(symbol,fastHandle,slowHandle))
      return false;

   // O numero fica registado no nome deste modulo para que nenhum
   // XAI_HandleReleaseIfUnowned de outro modulo o devolva ao terminal.
   XAI_HandleRegister(
      fastHandle,
      XAI_HandleKey("EMA",symbol,ConfirmTF1,MTF_FastEMA)
   );

   XAI_HandleRegister(
      slowHandle,
      XAI_HandleKey("EMA",symbol,ConfirmTF1,MTF_SlowEMA)
   );

   int slot=MTFCacheSlot(symbol);

   if(slot<0)
   {
      for(int i=0;i<g_mtfCount;i++)
      {
         if(g_mtfSymbol[i]=="")
         {
            slot=i;
            break;
         }
      }
   }

   if(slot<0)
   {
      if(g_mtfCount<MTF_CACHE_MAX)
      {
         slot=g_mtfCount;
         g_mtfCount++;
      }
      else
      {
         // Cache cheio: recicla o lugar mais antigo em vez de crescer sem tecto.
         MTFCacheForget(0);
         slot=0;
      }
   }

   g_mtfSymbol[slot]=symbol;
   g_mtfFast[slot]=fastHandle;
   g_mtfSlow[slot]=slowHandle;

   if(g_mtfAvisos<40)
   {
      g_mtfAvisos++;
      Print("[MTF] HANDLES | ",symbol," | TF=",EnumToString(ConfirmTF1),
            " | FAST=",MTF_FastEMA," | SLOW=",MTF_SlowEMA,
            " | fast=",fastHandle," | slow=",slowHandle);
   }

   return true;
}


//==================================================
// CACHE: OBTER (E RECONSTRUIR SE O NUMERO MORREU)
//==================================================

bool MTFHandlesCached(
   const string symbol,
   int &fastHandle,
   int &slowHandle
)
{
   fastHandle=INVALID_HANDLE;
   slowHandle=INVALID_HANDLE;

   if(symbol=="")
      return false;

   int slot=MTFCacheSlot(symbol);

   if(slot>=0)
   {
      fastHandle=g_mtfFast[slot];
      slowHandle=g_mtfSlow[slot];

      // BarsCalculated < 0 = handle morto (simbolo removido, historico limpo).
      // Zero e apenas serie a aquecer: nao justifica recriar.
      bool morto=(
         fastHandle==INVALID_HANDLE ||
         slowHandle==INVALID_HANDLE ||
         BarsCalculated(fastHandle)<0 ||
         BarsCalculated(slowHandle)<0
      );

      if(!morto)
         return true;

      MTFCacheForget(slot);
   }

   return MTFCacheBuild(symbol,fastHandle,slowHandle);
}


//==================================================
// GET MTF EMA VALUES
// v1.2.245 - P1.3676: espera a serie aquecer em vez de ler 0 barras
//==================================================

bool GetMTFValues(
   string symbol,
   double &fastValue,
   double &slowValue
)
{
   fastValue=0.0;
   slowValue=0.0;

   if(symbol=="")
      return false;

   int fastHandle=INVALID_HANDLE;
   int slowHandle=INVALID_HANDLE;

   if(!MTFHandlesCached(symbol,fastHandle,slowHandle))
      return false;

   int shift=0;

   if(MTFUseClosedCandle)
      shift=1;

   double fastBuffer[];
   double slowBuffer[];

   ArrayResize(fastBuffer,2);
   ArrayResize(slowBuffer,2);

   ArraySetAsSeries(fastBuffer,true);
   ArraySetAsSeries(slowBuffer,true);

   for(int tentativa=0;tentativa<MTF_READY_TRIES;tentativa++)
   {
      int fastCopied=CopyBuffer(fastHandle,0,shift,1,fastBuffer);
      int slowCopied=CopyBuffer(slowHandle,0,shift,1,slowBuffer);

      if(fastCopied>0 && slowCopied>0)
      {
         fastValue=fastBuffer[0];
         slowValue=slowBuffer[0];

         return true;
      }

      // Handle morto durante a leitura: reconstroi uma vez e volta a tentar.
      if(BarsCalculated(fastHandle)<0 || BarsCalculated(slowHandle)<0)
      {
         MTFCacheForget(MTFCacheSlot(symbol));

         if(!MTFHandlesCached(symbol,fastHandle,slowHandle))
            return false;
      }

      Sleep(MTF_READY_SLEEP);
   }

   if(g_mtfAvisos<40)
   {
      g_mtfAvisos++;

      Print("[MTF] SEM LEITURA | ",symbol," | TF=",EnumToString(ConfirmTF1),
            " | shift=",shift,
            " | barsFast=",BarsCalculated(fastHandle),
            " | barsSlow=",BarsCalculated(slowHandle),
            " | tentativas=",MTF_READY_TRIES);
   }

   return false;
}


//==================================================
// UPDATE MTF
// Compatibilidade
//==================================================

bool UpdateMTF(
   string symbol=""
)
{
   if(symbol=="")
      symbol=_Symbol;

   double fastValue=0.0;
   double slowValue=0.0;

   return GetMTFValues(
      symbol,
      fastValue,
      slowValue
   );
}


//==================================================
// BUY CONFIRMATION
//==================================================

bool ConfirmBuyMTF(
   string symbol=""
)
{
   if(symbol=="")
      symbol=_Symbol;

   double fastValue=0.0;
   double slowValue=0.0;

   if(
      !GetMTFValues(
         symbol,
         fastValue,
         slowValue
      )
   )
   {
      return false;
   }

   return(
      fastValue>
      slowValue
   );
}


//==================================================
// SELL CONFIRMATION
//==================================================

bool ConfirmSellMTF(
   string symbol=""
)
{
   if(symbol=="")
      symbol=_Symbol;

   double fastValue=0.0;
   double slowValue=0.0;

   if(
      !GetMTFValues(
         symbol,
         fastValue,
         slowValue
      )
   )
   {
      return false;
   }

   return(
      fastValue<
      slowValue
   );
}


//==================================================
// MTF STRENGTH
//==================================================

double GetMTFStrength(
   string symbol=""
)
{
   if(symbol=="")
      symbol=_Symbol;

   double fastValue=0.0;
   double slowValue=0.0;

   if(
      !GetMTFValues(
         symbol,
         fastValue,
         slowValue
      )
   )
   {
      return 0.0;
   }

   double point=
      SymbolInfoDouble(
         symbol,
         SYMBOL_POINT
      );

   if(point<=0.0)
      return 0.0;

   double distance=
      MathAbs(
         fastValue-
         slowValue
      )
      /
      point;


   if(distance>300.0)
      return 100.0;

   if(distance>150.0)
      return 75.0;

   if(distance>50.0)
      return 50.0;

   return 25.0;
}


//==================================================
// FINAL FILTER
// MULTI SYMBOL
//==================================================

bool MTFApproved(
   int signal,
   string symbol
)
{
   if(symbol=="")
      return false;

   if(signal==1)
   {
      return ConfirmBuyMTF(
         symbol
      );
   }

   if(signal==-1)
   {
      return ConfirmSellMTF(
         symbol
      );
   }

   return false;
}


//==================================================
// COMPATIBILITY OVERLOAD
//==================================================

bool MTFApproved(
   int signal
)
{
   return MTFApproved(
      signal,
      _Symbol
   );
}


//==================================================
// COMPATIBILITY BUY
//==================================================

bool ConfirmBuyMTF()
{
   return ConfirmBuyMTF(
      _Symbol
   );
}


//==================================================
// COMPATIBILITY SELL
//==================================================

bool ConfirmSellMTF()
{
   return ConfirmSellMTF(
      _Symbol
   );
}


//==================================================
// COMPATIBILITY STRENGTH
//==================================================

double GetMTFStrength()
{
   return GetMTFStrength(
      _Symbol
   );
}


#endif
