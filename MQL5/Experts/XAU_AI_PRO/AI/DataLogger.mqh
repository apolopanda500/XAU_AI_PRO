// XAU_AI_PRO v1.2.9
#ifndef DATALOGGER_MQH
#define DATALOGGER_MQH

#include "../Core/Config.mqh"

#include "../Indicators/VolatilityFilter.mqh"
#include "../Indicators/ADX.mqh"
#include "../Indicators/RSI.mqh"
#include <KCI\\KCI_Volatility_Distance.mqh>
#include <KCI\\KCI_Directional_Matrix.mqh>

//+------------------------------------------------------------------+
//| v1.2.319 (09/12/2026) - P1.3812                                  |
//| MARCADOR EM FICHEIRO DO ECO [DATA] SAVED.                        |
//|                                                                  |
//| MEDIDO 09/12/2026: o portao por GlobalVariable do P1.79 segura a |
//| repeticao DENTRO de uma sessao (sonda Scripts\XAI_GVProbe.mq5 as  |
//| 23:33:35 leu datasaved_BTCUSD=23:14:37, idade 1138 s) mas NAO    |
//| atravessa um reload: as 23:34:31 o EA recarregou com o build     |
//| v1.2.318, as 23:34:32 as 43 chaves XAI_LG_* ficaram TODAS        |
//| re-carimbadas e as 23:34:32.485/.33.940 a MESMA vela voltou a    |
//| sair. E o mesmo mecanismo que o P1.3810 mediu no Kill Switch.    |
//|                                                                  |
//| Falha de ficheiro devolve false, logo a linha SAI (fail-open):   |
//| erro de log nunca esconde informacao.                            |
//+------------------------------------------------------------------+
#define XAI_DL_ECHO_FILE "XAU_AI_PRO\\logger_echo.visto"

bool DataLoggerEchoJaPublicado(const string symbol,const datetime dia)
  {
   string chave = symbol + ";" + TimeToString(dia, TIME_DATE);
   int h = FileOpen(XAI_DL_ECHO_FILE, FILE_READ | FILE_TXT | FILE_ANSI |
                    FILE_SHARE_READ | FILE_SHARE_WRITE);

   if(h == INVALID_HANDLE)
      return(false);

   bool achou = false;

   while(!FileIsEnding(h))
     {
      if(FileReadString(h) == chave)
        {
         achou = true;
         break;
        }
     }

   FileClose(h);
   return(achou);
  }

void DataLoggerEchoMarcar(const string symbol,const datetime dia)
  {
   string chave = symbol + ";" + TimeToString(dia, TIME_DATE);
   string hoje  = TimeToString(dia, TIME_DATE);
   string corpo = "";
   int h = FileOpen(XAI_DL_ECHO_FILE, FILE_READ | FILE_TXT | FILE_ANSI |
                    FILE_SHARE_READ | FILE_SHARE_WRITE);

   if(h != INVALID_HANDLE)
     {
      while(!FileIsEnding(h))
        {
         string l = FileReadString(h);

         // guarda apenas as chaves do MESMO dia: o ficheiro nao cresce
         if(StringLen(l) > 0 && l != chave && StringFind(l, ";" + hoje) > 0)
            corpo += l + "\r\n";
        }

      FileClose(h);
     }

   int w = FileOpen(XAI_DL_ECHO_FILE, FILE_WRITE | FILE_TXT | FILE_ANSI |
                    FILE_SHARE_READ | FILE_SHARE_WRITE);

   if(w == INVALID_HANDLE)
      return;

   FileWriteString(w, corpo + chave + "\r\n");
   FileClose(w);
  }


//==================================================
// DATA LOGGER
// XAU_AI_PRO v1.2.9
// MULTI SYMBOL
//==================================================

int dataFile=INVALID_HANDLE;


//==================================================
// ESTADO INDEPENDENTE POR SÃMBOLO
//==================================================

string   dlSymbols[];
datetime dlLastClosedBars[];


//==================================================
// LOCALIZAR SÃMBOLO
//==================================================

//+------------------------------------------------------------------+
//|                                                                  |
//+------------------------------------------------------------------+
int DL_FindSymbolIndex(string symbol)
  {
   int total=ArraySize(dlSymbols);

   for(int i=0; i<total; i++)
     {
      if(dlSymbols[i]==symbol)
         return i;
     }

   return -1;
  }


//==================================================
// CRIAR ESTADO DO SÃMBOLO
//==================================================

//+------------------------------------------------------------------+
//|                                                                  |
//+------------------------------------------------------------------+
int DL_GetOrCreateSymbolIndex(string symbol)
  {
   int index=DL_FindSymbolIndex(symbol);

   if(index>=0)
      return index;


   int newSize=ArraySize(dlSymbols)+1;


   if(ArrayResize(dlSymbols,newSize)!=newSize)
     {
      Print(
         "[DATA] ERRO | redimensionar simbolos"
      );

      return -1;
     }


   if(ArrayResize(dlLastClosedBars,newSize)!=newSize)
     {
      Print(
         "[DATA] | Erro redimensionando candles"
      );

      return -1;
     }


   index=newSize-1;

   dlSymbols[index]=symbol;
   dlLastClosedBars[index]=0;


   return index;
  }


//==================================================
// SPREAD DO CANDLE FECHADO
//==================================================

//+------------------------------------------------------------------+
//|                                                                  |
//+------------------------------------------------------------------+
double DL_GetSpread(
   string symbol,
   ENUM_TIMEFRAMES timeframe,
   int shift
)
  {
   long historicalSpread=
      iSpread(
         symbol,
         timeframe,
         shift
      );


   if(historicalSpread>=0)
      return (double)historicalSpread;


   double ask=
      SymbolInfoDouble(
         symbol,
         SYMBOL_ASK
      );


   double bid=
      SymbolInfoDouble(
         symbol,
         SYMBOL_BID
      );


   double point=
      SymbolInfoDouble(
         symbol,
         SYMBOL_POINT
      );


   if(
      ask<=0.0 ||
      bid<=0.0 ||
      point<=0.0
   )
     {
      return 0.0;
     }


   return(
            (ask-bid)/point
         );
  }


//==================================================
// INICIALIZAÃ‡ÃƒO
//==================================================

// P1.3704 (01/12/2026) - TRINCO DE ESCRITA DO dataset.csv
//==================================================
// MEDIDO em 01/12/2026 (probes 3 e 4, build 6363):
//  - FileLock/FileUnlock NAO existem no MQL5 (erro de compilacao).
//  - FileOpen SEM FILE_SHARE_READ/FILE_SHARE_WRITE equivale a
//    dwShareMode=0 do Windows = mutex real do sistema operativo:
//    exclui ate leitores que concedem shares (err 5004 = ocupado).
//  - O dataFile persistente das 13 instancias (com shares) BLOQUEIA
//    qualquer abertura exclusiva do MESMO ficheiro, portanto o trinco
//    nao pode ser o dataset.csv - tem de ser um ficheiro sentinela.
// O trinco liberta-se sozinho quando o dono fecha o handle ou morre,
// logo nao existe risco de lock obsoleto.
#define DL_LOCK_FILE  "Data\\dataset.lock"
// v1.2.260 (02/12/2026) - P1.3685: com 12 instancias a fechar a vela M5 no
// mesmo segundo, 200 x 5 ms (1 s) falhava dezenas de vezes por hora. Aos 2 s
// (400 x 5 ms) o teto continua limitado e o eco passa a 1x/hora por simbolo.
#define DL_LOCK_TRIES 400
#define DL_LOCK_SLEEP 5

//+------------------------------------------------------------------+
//| Adquire o trinco exclusivo do dataset. Devolve o handle ou -1.   |
//+------------------------------------------------------------------+
int DataLoggerLock()
  {
   int tentativas=0;

   while(tentativas<DL_LOCK_TRIES)
     {
      tentativas++;

      ResetLastError();

      int h=FileOpen(
                      DL_LOCK_FILE,
                      FILE_READ | FILE_WRITE | FILE_TXT | FILE_ANSI
                   );

      if(h!=INVALID_HANDLE)
         return h;

      Sleep(DL_LOCK_SLEEP);
     }

   return INVALID_HANDLE;
  }

//+------------------------------------------------------------------+
//| Liberta o trinco do dataset.                                     |
//+------------------------------------------------------------------+
void DataLoggerUnlock(int &h)
  {
   if(h!=INVALID_HANDLE)
     {
      FileClose(h);
      h=INVALID_HANDLE;
     }
  }

//+------------------------------------------------------------------+
//| TRINCO POR CICLO (v1.2.260 / P1.3705)                            |
//|                                                                  |
//| MEDIDO em 02/12/2026, journal 23:26:25: o HealthMonitor acusou   |
//| "timeout de tick | Seconds=16". Causa: UpdateDataset percorre os |
//| 12 simbolos do universo dentro do OnTick e cada SaveMarketData   |
//| tentava o trinco 200x5 ms = 1 s, portanto 12 registos podiam     |
//| somar ate 12 s de Sleep no MESMO tick.                           |
//| CORRECCAO: o trinco passa a ser adquirido UMA vez por ciclo      |
//| (UpdateDataset) em vez de uma vez por registo. As aquisicoes por |
//| vela caem de 144 (12 instancias x 12 simbolos) para 12, e a      |
//| espera maxima dentro do OnTick cai de 12 s para 2 s. A regra do  |
//| P1.3704 nao muda: sem trinco NAO se escreve.                     |
//+------------------------------------------------------------------+
int dlCycleLock=INVALID_HANDLE;

//+------------------------------------------------------------------+
//| Adquire o trinco para um ciclo inteiro. false = outra instancia  |
//| o tem; o chamador descarta o ciclo em vez de esperar 1 s por     |
//| registo.                                                         |
//+------------------------------------------------------------------+
bool DataLoggerBeginCycle()
  {
   if(dlCycleLock!=INVALID_HANDLE)
      return true;   // ja esta na mao desta instancia neste ciclo

   dlCycleLock=DataLoggerLock();

   return(dlCycleLock!=INVALID_HANDLE);
  }

//+------------------------------------------------------------------+
//| Liberta o trinco do ciclo (no-op quando nunca foi adquirido).    |
//+------------------------------------------------------------------+
void DataLoggerEndCycle()
  {
   DataLoggerUnlock(dlCycleLock);
  }


//+------------------------------------------------------------------+
//|                                                                  |
//+------------------------------------------------------------------+
bool DataLoggerInit()
  {
   ArrayFree(dlSymbols);
   ArrayFree(dlLastClosedBars);


   ResetLastError();


   dataFile=
      FileOpen(
         "Data\\dataset.csv",
         FILE_READ |
         FILE_WRITE |
         FILE_CSV |
         FILE_UNICODE |
         FILE_SHARE_READ |
         FILE_SHARE_WRITE,
         ','
      );


   if(dataFile==INVALID_HANDLE)
     {
      Print(
         "[DATA] INIT ERROR | codigo=",
         GetLastError()
      );

      return false;
     }


   FileSeek(
      dataFile,
      0,
      SEEK_END
   );


//================================================
// CABEÃ‡ALHO
//================================================

   int dlInitLock=DataLoggerLock();

   if(dlInitLock==INVALID_HANDLE)
     {
      Print("[DATA] TRINCO OCUPADO no arranque | cabecalho nao verificado nesta instancia");
     }
   else
     {
      if(FileSize(dataFile)==0)
        {
         FileWrite(
            dataFile,
            "Time",
            "Symbol",
            "Open",
            "High",
            "Low",
            "Close",
            "Volume",
            "Spread",
            "ATR",
            "ADX",
            "RSI","KCI_VD","KCI_MAIN","KDI_PLUS","KDI_MINUS"
         );


         FileFlush(dataFile);
        }

      DataLoggerUnlock(dlInitLock);
     }


   // v1.2.88 (02/11/2026) - P1.75: linha sem tag; passa a [DATA], com o ficheiro.
   if(LogInicioDetalhe()) Print("[DATA] logger multi-simbolo online | ficheiro=Data\\dataset.csv");


   return true;
  }


//==================================================
// SALVAR DADOS DE MERCADO
//==================================================

//+------------------------------------------------------------------+
//|                                                                  |
//+------------------------------------------------------------------+
void SaveMarketData(string symbol="")
  {
   if(symbol=="")
      symbol=_Symbol;


   StringTrimLeft(symbol);
   StringTrimRight(symbol);


   if(symbol=="")
      return;


   if(dataFile==INVALID_HANDLE)
     {
      Print(
         "[DATA] ERRO | arquivo nao inicializado"
      );

      return;
     }


   if(!SymbolSelect(symbol,true))
     {
      Print(
         "[DATA] ERRO | simbolo indisponivel | ",
         symbol
      );

      return;
     }


   ENUM_TIMEFRAMES timeframe=
      PERIOD_CURRENT;


   const int shift=1;


//================================================
// CANDLE FECHADO
//================================================

   datetime closedBarTime=
      iTime(
         symbol,
         timeframe,
         shift
      );


   if(closedBarTime<=0)
      return;


//================================================
// ESTADO INDEPENDENTE POR SÃMBOLO
//================================================

   int symbolIndex=
      DL_GetOrCreateSymbolIndex(
         symbol
      );


   if(symbolIndex<0)
      return;


   if(
      dlLastClosedBars[symbolIndex]
      ==
      closedBarTime
   )
     {
      return;
     }


//================================================
// OHLCV
//================================================

   double open=
      iOpen(
         symbol,
         timeframe,
         shift
      );


   double high=
      iHigh(
         symbol,
         timeframe,
         shift
      );


   double low=
      iLow(
         symbol,
         timeframe,
         shift
      );


   double close=
      iClose(
         symbol,
         timeframe,
         shift
      );


   long volume=
      iVolume(
         symbol,
         timeframe,
         shift
      );


//================================================
// VALIDAÃ‡ÃƒO DO CANDLE
//================================================

   if(
      open<=0.0 ||
      high<=0.0 ||
      low<=0.0 ||
      close<=0.0
   )
     {
      Print(
         "[DATA] ERRO | OHLC invalido | ",
         symbol
      );

      return;
     }


   if(
      high<low ||
      high<open ||
      high<close ||
      low>open ||
      low>close
   )
     {
      Print(
         "[DATA] ERRO | estrutura OHLC invalida | ",
         symbol
      );

      return;
     }


//================================================
// INDICADORES
//================================================

   double spread=
      DL_GetSpread(
         symbol,
         timeframe,
         shift
      );


   double atr=
      GetATR(
         symbol
      );


   double adx=
      GetADX(
         symbol
      );


   double rsi=
      GetRSI(
         symbol
      );

// --- KCI Indicators ---
   double kci_vd = GetKCIVolatilityDistance(symbol, timeframe, KCI_VD_Period, shift);
   double kci_main = 0.0, kdi_plus = 0.0, kdi_minus = 0.0;
   GetKCIDirectionalMatrix(symbol, timeframe, kci_main, kdi_plus, kdi_minus, KCI_DX_BasePeriod, KCI_DX_ZScorePeriod, KCI_DX_Sensitivity);



   if(
      atr<=0.0 ||
      adx<0.0 ||
      rsi<0.0 ||
      rsi>100.0
   )
     {
      // v1.2.111 (03/11/2026) - P1.99: MEDIDO no journal de 03/11 - 176 linhas
      // com o texto identico (11 simbolos x varias instancias), porque o ADX
      // chega aqui a -1.00 enquanto os indicadores aquecem e o estado repete-se
      // a cada ciclo. A recusa de gravar o candle continua igual: muda so a
      // frequencia da linha (1x/1h por CONTA e por simbolo).
      if(!AccountLogGatePodeImprimir("data_sem_leitura_" + symbol, 3600))
         return;
      Print(
         "[DATA] SEM LEITURA | ",
         symbol,
         " | ATR=",
         DoubleToString(atr,6),
         " | ADX=",
         DoubleToString(adx,2),
         " | RSI=",
         DoubleToString(rsi,2)
      );

      return;
     }


//================================================
// GRAVAÃ‡ÃƒO
//================================================

   // P1.3704 (01/12/2026): o FileSeek(dataFile,0,SEEK_END) daqui foi
   // substituido pela aquisicao do trinco exclusivo. Sem trinco NAO se
   // escreve: um registo perdido e melhor do que um dataset corrompido.
      // v1.2.260 (02/12/2026) - P1.3705: o trinco pode ja estar na mao desta
   // instancia, adquirido uma vez por ciclo em UpdateDataset(). Nesse caso o
   // registo usa-o sem nova aquisicao nem libertecao: quem pediu o ciclo e
   // quem o liberta no fim do ciclo.
   int dlLock=dlCycleLock;
   bool dlLockProprio=false;

   if(dlLock==INVALID_HANDLE)
     {
      dlLock=DataLoggerLock();
      dlLockProprio=true;
     }

   if(dlLock==INVALID_HANDLE)
     {
      // P1.3705: o registo NAO se perde - dlLastClosedBars[ ] so avanca
      // depois de gravar, logo a vela volta a ser tentada no tick seguinte.
      // O que inflacionava era o eco: 1 linha por tentativa falhada.
      if(AccountLogGatePodeImprimir("data_trinco_" + symbol, 3600))
         Print("[DATA] TRINCO OCUPADO | ", symbol, " | registo adiado para a proxima tentativa (dataset intacto)");

      return;
     }

   // P1.3704 (01/12/2026): A ESCRITA CONCORRENTE DO dataset.csv. Unificado:
   // era P1.3681 aqui e P1.3683 nos restantes 11 sitios do mesmo defeito; mapa unificado de 04/12/2026: P1.3704 (ver EQUIPE/IDS.md).
   // MEDIDO em 01/12/2026 no ficheiro vivo: 570 de 35.728 linhas (1,6%)
   // truncadas, com amostras '9.16 04:25:00,USDSEK,...' e '.16 04:30:00,...'.
   // CAUSA: as 13 instancias mantinham cada uma o SEU handle aberto e o SEU
   // fim-de-ficheiro em cache (dataFile), portanto uma instancia que tinha
   // lido o EOF antes de outra escrever gravava por cima dos bytes alheios -
   // a mesma classe de defeito que o P1.16 corrigiu no trade_history.csv.
   // CORRECAO: ABRIR -> SEEK(END) -> ESCREVER -> FLUSH -> FECHAR por registo,
   // com partilha declarada, para o fim do ficheiro ser lido no instante da
   // escrita e nao de uma cache. O handle persistente dataFile fica apenas
   // como marcador de inicializacao, porque o guarda do topo depende dele.
   static int dlWriteHandle=INVALID_HANDLE;

   if(dlWriteHandle!=INVALID_HANDLE)
     {
      FileClose(dlWriteHandle);
      dlWriteHandle=INVALID_HANDLE;
     }

   dlWriteHandle=FileOpen("Data\\dataset.csv",
                          FILE_READ|FILE_WRITE|FILE_CSV|FILE_UNICODE|FILE_SHARE_READ|FILE_SHARE_WRITE,
                          ',');

   if(dlWriteHandle==INVALID_HANDLE)
     {
      Print("[DATA] WRITE OPEN ERROR | ", symbol, " | codigo=", GetLastError());
      if(dlLockProprio) DataLoggerUnlock(dlLock);
      return;
     }

   FileSeek(dlWriteHandle, 0, SEEK_END);

   uint written=
      FileWrite(
         dlWriteHandle,

         TimeToString(
            closedBarTime,
            TIME_DATE |
            TIME_SECONDS
         ),

         symbol,

         open,
         high,
         low,
         close,

         volume,

         spread,

         atr,
         adx,
         rsi,
         kci_vd,
         kci_main,
         kdi_plus,
         kdi_minus
      );


   if(written==0)
     {
      Print(
         "DATA LOGGER WRITE ERROR | ",
         symbol,
         " | codigo=",
         GetLastError()
      );

      if(dlLockProprio) DataLoggerUnlock(dlLock);
      return;
     }


   FileFlush(dlWriteHandle);
   FileClose(dlWriteHandle);
   dlWriteHandle=INVALID_HANDLE;

   if(dlLockProprio) DataLoggerUnlock(dlLock);


// Atualiza somente depois da gravaÃ§Ã£o correta
   dlLastClosedBars[symbolIndex]=
      closedBarTime;


   // v1.2.26: silenciado por padrao. Com 17 graficos abertos, cada simbolo
   // gravava esta linha a cada vela fechada e o journal recebia centenas de
   // registos por hora, empurrando avisos e erros para fora da janela visivel.
   // A gravacao continua igual - so o eco no journal passou a ser opt-in.
   // v1.2.27 (30/10/2026) - P1.3: com 11 simbolos e velas fechadas este eco
   // saia 11 vezes por vela. A gravacao no CSV continua igual; o eco no
   // journal passa a 1x/dia por simbolo (mesmo com EnableVerboseDebug=true).
   static datetime dlLastEchoDay[64];

   if(symbolIndex >= 0 && symbolIndex < 64)
   {
      datetime diaAtual = (datetime)((long)closedBarTime - (long)(closedBarTime % 86400));

      // v1.2.92 (02/11/2026) - P1.79: era 1 linha por simbolo por INSTANCIA
      // (11 simbolos x 15 graficos = 165 linhas por dia a dizer o mesmo).
      // Passa a 1 linha por simbolo por CONTA por dia.
      // v1.2.319 (09/12/2026) - P1.3812: A PROMESSA ACIMA NAO SE CUMPRIA.
      // MEDIDO no journal de 09/12/2026: 92 linhas [DATA] SAVED no dia para
      // 90 arranques do EA (1 linha em 14 arranques, 2 em 33, 3 em 3 e 4 em
      // 1) e a MESMA vela TIME=2026.12.09 12:45:00 anunciada 13 vezes entre
      // 08:03:56.657 e 08:13:30.216. O portao por GlobalVariable nao
      // atravessa um reload (medido: ver o bloco dos helpers no topo). O eco
      // passa a usar marcador em ficheiro, que e o mecanismo provado no
      // P1.3810, e o carimbo local avanca SEMPRE, para o marcador nao ser
      // lido em cada vela fechada durante o resto do dia.
      if(EnableVerboseDebug && !MQLInfoInteger(MQL_TESTER) && dlLastEchoDay[symbolIndex] != diaAtual)
      {
         // decide UMA vez por dia por instancia, saia a linha ou nao
         dlLastEchoDay[symbolIndex] = diaAtual;

         if(!DataLoggerEchoJaPublicado(symbol, diaAtual))
         {
            DataLoggerEchoMarcar(symbol, diaAtual);

            Print(
               "[DATA] SAVED | ",
               symbol,
               " | TIME=",
               TimeToString(
                  closedBarTime,
                  TIME_DATE |
                  TIME_SECONDS
               )
            );
         }
      }
   }
  }

//==================================================
// FECHAR DATA LOGGER
//==================================================

//+------------------------------------------------------------------+
//|                                                                  |
//+------------------------------------------------------------------+
void DataLoggerClose()
  {
   // v1.2.84 (02/11/2026) - P1.71: a linha DATA LOGGER OFFLINE saia em TODO o OnDeinit,
   // mesmo quando o logger nunca abriu ficheiro nenhum, e deu 316 linhas no dia 02/11
   // so com os reloads das 16 instancias. Passa a sair apenas quando havia um ficheiro
   // aberto, que e o caso em que a informacao significa alguma coisa.
   bool dlTinhaFicheiro = (dataFile!=INVALID_HANDLE);

   if(dataFile!=INVALID_HANDLE)
     {
      FileFlush(dataFile);
      FileClose(dataFile);

      dataFile=INVALID_HANDLE;
     }


   ArrayFree(dlSymbols);
   ArrayFree(dlLastClosedBars);


   if(dlTinhaFicheiro)
      if(LogInicioDetalhe()) Print("[DATA] logger offline");
  }


#endif

//+------------------------------------------------------------------+


