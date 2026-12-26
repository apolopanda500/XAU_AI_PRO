//+------------------------------------------------------------------+
//|                                 TradeLoggerSQLite.mqh            |
//| XAU_AI_PRO v1.2.121 - TradeLogger com SQLite NATIVO do MQL5      |
//| Historico de trades em banco estruturado, sem CSV colado.        |
//+------------------------------------------------------------------+
// ESTADO: ATIVO e a compilar 0 errors / 0 warnings no EA e no script
// de prova Scripts/XAI_SqliteLoggerProbe.mq5.
//
// CORRECAO P2.11 (03/11/2026) - o ficheiro NAO COMPILAVA e quebrava o
// EA inteiro com 23 erros. Defeitos medidos:
//   (1) `#include <Database.mqh>` - esse ficheiro NAO EXISTE no MQL5.
//       `dir /b /s Database.mqh` no terminal devolve vazio e nao ha
//       Database.mqh na pasta Include. O SQLite e NATIVO da linguagem
//       (DatabaseOpen, DatabasePrepare, DatabaseBind, DatabaseRead,
//       DatabaseFinalize, ...), nao precisa de include nenhum. Por isso
//       este modulo NAO fica atras de um #ifdef: nao ha dependencia
//       externa para desligar.
//   (2) `CDatabase` e os metodos `db.Attach/Prepare/BindInteger/Step/
//       ColumnInteger` tambem nao existem: eram de uma biblioteca
//       imaginaria. As funcoes reais sao livres e recebem o handle.
//   (3) Assinaturas reais medidas por compilacao de sonda
//       (Files/Temp/db_probe.mq5): DatabaseClose e DatabaseFinalize
//       devolvem void; DatabaseColumnText/Integer/Double devolvem bool e
//       escrevem o valor por REFERENCIA; DatabaseColumnInteger so aceita
//       int& (nao ha overload long&), por isso ticket e time (64 bits)
//       sao lidos como texto e convertidos com StringToInteger.
//   (4) O INSERT por prepared statement EXECUTA no DatabaseRead() e nao
//       devolve linha. Medido em runtime: o DatabaseRead de um INSERT
//       bem sucedido deixa 5126 ("sem mais dados"). A primeira versao
//       tratava 5126 como erro e dizia "falha" em gravacoes que tinham
//       sido gravadas. 5126 passou a ser resultado normal.
// P1.3826 (12/12/2026) - DUAS INSTANCIAS, UM FICHEIRO: A SEGUNDA PERDIA
// A LINHA EM SILENCIO.
// MEDIDO por Scripts/XAI_SQLiteIsolatedTest.mq5 em 12/12/2026 19:57, num
// grafico sem EA e num ficheiro proprio (XAI_SQLITE_ISOLADO.db, apagado no
// fim). Doze provas, doze PASS:
//   - DatabaseOpen com nome relativo abre (handle 65537);
//   - DatabaseOpen com caminho ABSOLUTO devolve handle=-1 e erro=5002;
//   - dois handles no MESMO ficheiro abrem os dois e veem a mesma tabela;
//   - escritas alternadas das duas instancias: ok, ambas leem 2 linhas;
//   - com a instancia A a segurar BEGIN IMMEDIATE, o INSERT da B devolveu
//     erro=5605 com espera_ms=0 - falha INSTANTANEA, nao espera;
//   - depois de A libertar o lock, B escreveu normalmente;
//   - "PRAGMA busy_timeout=1500" foi aceite e a mesma escrita passou a
//     esperar 1719 ms.
// DEFEITO: o Connect abria com READWRITE|CREATE e nao punha timeout nenhum,
// logo quando BTCUSD e ETHUSD fechavam negocio no mesmo instante a segunda
// instancia recebia 5605 na hora e o InsertTrade devolvia false. Como o
// bloco de fecho de deal so imprime, a linha de historico perdia-se - e o
// registo e justamente a prova que se quer ter.
// CORRECCAO: (a) Connect passa a executar PRAGMA busy_timeout=500 antes de
// qualquer escrita; (b) o INSERT passa a ter 4 tentativas com 100 ms de
// pausa, e SO repete quando o erro e 5605 - qualquer outra falha sai a
// primeira. Custo maximo ~2,4 s, uma vez por trade fechado, e o caminho
// normal nao paga nada. Nenhum limite, lote, alvo, stop, spread, preco,
// RR, confianca de IA, regra de entrada ou de saida foi alterado.
// A API publica ficou identica (STradeRecord, CTradeLoggerSQLite,
// g_trade_logger_sqlite, TradeLoggerSQLiteInit/Log/Shutdown), portanto
// XAU_AI_PRO.mq5 nao precisou de mudar uma linha.
// Isto grava historico; nao abre, fecha nem altera nenhuma posicao.
// P1.3829 (12/12/2026) - UM INSERTO QUE FALHAVA NA PREPARACAO DECLARAVA-SE
// GRAVADO, E ISSO E A MENTIRA SIMETRICA DO DEFEITO DO P1.3824.
// MEDIDO por leitura, em 12/12/2026 21:50, com o forward a correr v1.2.327:
//   os dois ramos de falha de InsertTradeOnce faziam
//     int e = GetLastError();  ...  return(e);
//   Se o GetLastError viesse 0, a funcao devolvia 0 - e 0 e o codigo de
//   SUCESSO para o chamador (InsertTrade: if(err == 0) return(true)).
//   Resultado: o bloco de fecho de deal imprimia historico gravado sem uma
//   unica linha escrita. Antes, o P1.3824 tirou o silencio do caminho bom;
//   aqui tira-se o silencio do caminho mau.
// CORRECAO: (a) os dois ramos substituem 0 por XAI_DB_ERRO_MUDO (-1), e 0 fica
// reservado ao sucesso; (b) as duas linhas de erro passam a nomear o ticket;
// (c) a recusa muda por base fechada (InsertTrade e GetTradeByTicket) passa a
// imprimir com o ticket; (d) a falha que nao e contencao em InsertTrade passa
// a dizer que so 5605 e repetido. Nada disto muda o que e gravado nem quando:
// muda o codigo de retorno e o rasto. A API publica nao mudou.
// Nenhum limite, lote, alvo, stop, spread, preco, RR, confianca de IA, regra de
// entrada ou de saida, ou parametro de risco foi alterado.
//+------------------------------------------------------------------+
#ifndef TRADE_LOGGER_SQLITE_MQH
#define TRADE_LOGGER_SQLITE_MQH

// Codigo de erro devolvido por DatabaseRead quando o statement nao tem
// linha de resultado (caso do INSERT). Nao e falha.
#define XAI_DB_NO_MORE_DATA 5126

// Nome do banco por omissao (ficheiro criado em MQL5\Files pelo sandbox).
#define XAI_TRADE_DB_NAME "trade_history.db"
// P1.3826: codigos e tempos da contencao entre instancias.
// MEDIDO em 12/12/2026 19:57 por Scripts/XAI_SQLiteIsolatedTest.mq5:
// com A a segurar um lock de escrita, o INSERT de B devolveu 5605 com
// espera_ms=0 (falha instantanea); depois de "PRAGMA busy_timeout=1500"
// a mesma escrita esperou 1719 ms. Ou seja: sem timeout a linha perde-se.
#define XAI_DB_BUSY              5605   // SQLITE_BUSY - outra instancia escreve
#define XAI_DB_BUSY_TIMEOUT_MS   500    // espera maxima por lock, por tentativa
#define XAI_DB_MAX_TENTATIVAS    4      // tentativas de INSERT antes de desistir
#define XAI_DB_PAUSA_MS          100    // pausa entre tentativas

// P1.3829: falha SEM codigo do SQLite. GetLastError() pode devolver 0 mesmo
// quando DatabasePrepare/DatabaseBind falham, e 0 nunca pode significar
// sucesso (a linha veria o trade como gravado sem o estar).
#define XAI_DB_ERRO_MUDO         (-1)   // falhou sem codigo - nunca e sucesso

//+------------------------------------------------------------------+
//| Estrutura de registro de trade (13 colunas)                      |
//+------------------------------------------------------------------+
struct STradeRecord
{
   ulong    ticket;
   long     magic;
   string   origin;          // "EA", "MANUAL", "COPY", "MCP"
   datetime time;
   string   symbol;
   long     type;            // POSITION_TYPE_BUY / POSITION_TYPE_SELL
   double   volume;
   double   price_open;
   double   sl;
   double   tp;
   double   price_close;
   double   profit;
   string   details;
};

//+------------------------------------------------------------------+
//| Classe TradeLoggerSQLite                                         |
//+------------------------------------------------------------------+
class CTradeLoggerSQLite
{
private:
   int      m_db_handle;
   bool     m_connected;
   string   m_db_path;
   int   InsertTradeOnce(const STradeRecord &rec);   // P1.3826: uma tentativa

public:
   CTradeLoggerSQLite();
   ~CTradeLoggerSQLite();

   bool  Connect(const string db_name = XAI_TRADE_DB_NAME);
   void  Disconnect();

   bool  InsertTrade(const STradeRecord &rec);
   bool  CreateTableIfNotExists();

   //--- Consulta por ticket
   bool  GetTradeByTicket(ulong ticket, STradeRecord &rec);

   //--- Estatisticas
   int   GetTotalTrades();
   double GetTotalProfit();

   //--- Diagnostico
   bool  IsConnected() const { return(m_connected); }
   string DatabasePath() const { return(m_db_path); }
};

//+------------------------------------------------------------------+
CTradeLoggerSQLite::CTradeLoggerSQLite()
{
   m_db_handle = INVALID_HANDLE;
   m_connected = false;
   m_db_path   = "";
}

//+------------------------------------------------------------------+
CTradeLoggerSQLite::~CTradeLoggerSQLite()
{
   Disconnect();
}

//+------------------------------------------------------------------+
//| Abre (ou cria) o banco e garante a tabela.                       |
//| Idempotente: o chamador abre e fecha a cada trade fechado.       |
//+------------------------------------------------------------------+
bool CTradeLoggerSQLite::Connect(const string db_name)
{
   if(m_connected)
      Disconnect();

   m_db_path = (db_name == "" ? (string)XAI_TRADE_DB_NAME : db_name);

   ResetLastError();
   m_db_handle = DatabaseOpen(m_db_path, DATABASE_OPEN_READWRITE | DATABASE_OPEN_CREATE);
   if(m_db_handle == INVALID_HANDLE)
   {
      Print("[SQLITE] Falha ao abrir banco: ", m_db_path, " erro=", GetLastError());
      m_connected = false;
      return(false);
   }

   m_connected = true;

   // P1.3826: o timeout TEM de ser posto ANTES de qualquer escrita. Sem
   // isto, a segunda instancia (BTCUSD + ETHUSD no mesmo ficheiro) recebe
   // 5605 na hora e a linha de historico perde-se em silencio.
   ResetLastError();
   if(!DatabaseExecute(m_db_handle, "PRAGMA busy_timeout=" + (string)XAI_DB_BUSY_TIMEOUT_MS))
      Print("[SQLITE] AVISO | PRAGMA busy_timeout recusado | erro=", GetLastError());

   if(!CreateTableIfNotExists())
   {
      Print("[SQLITE] Falha ao criar tabela em ", m_db_path);
      Disconnect();
      return(false);
   }

   return(true);
}

//+------------------------------------------------------------------+
void CTradeLoggerSQLite::Disconnect()
{
   if(m_db_handle != INVALID_HANDLE)
   {
      DatabaseClose(m_db_handle);   // retorna void
      m_db_handle = INVALID_HANDLE;
   }
   m_connected = false;
}

//+------------------------------------------------------------------+
bool CTradeLoggerSQLite::CreateTableIfNotExists()
{
   if(!m_connected || m_db_handle == INVALID_HANDLE)
      return(false);

   string sql =
      "CREATE TABLE IF NOT EXISTS trades ("
      "  ticket      INTEGER PRIMARY KEY,"
      "  magic       INTEGER NOT NULL,"
      "  origin      TEXT    NOT NULL,"
      "  time        INTEGER NOT NULL,"
      "  symbol      TEXT    NOT NULL,"
      "  type        INTEGER NOT NULL,"
      "  volume      REAL    NOT NULL,"
      "  price_open  REAL    NOT NULL,"
      "  sl          REAL    NOT NULL,"
      "  tp          REAL    NOT NULL,"
      "  price_close REAL    DEFAULT 0,"
      "  profit      REAL    DEFAULT 0,"
      "  details     TEXT"
      ");";

   ResetLastError();
   if(!DatabaseExecute(m_db_handle, sql))
   {
      Print("[SQLITE] Erro CREATE TABLE: erro=", GetLastError());
      return(false);
   }

   // Indices para consulta por simbolo e por data (falha nao e fatal).
   DatabaseExecute(m_db_handle, "CREATE INDEX IF NOT EXISTS idx_trades_symbol ON trades(symbol);");
   DatabaseExecute(m_db_handle, "CREATE INDEX IF NOT EXISTS idx_trades_time ON trades(time);");

   return(true);
}

//+------------------------------------------------------------------+
//| INSERT OR REPLACE parametrizado (sem concatenar strings).        |
//+------------------------------------------------------------------+
//+------------------------------------------------------------------+
//| Uma tentativa de INSERT. Devolve 0 em sucesso ou o codigo de     |
//| erro do SQLite (5605 = base ocupada por outra instancia).        |
//+------------------------------------------------------------------+
int CTradeLoggerSQLite::InsertTradeOnce(const STradeRecord &rec)
{
   ResetLastError();
   int req = DatabasePrepare(m_db_handle,
      "INSERT OR REPLACE INTO trades ("
      "  ticket, magic, origin, time, symbol, type, volume, "
      "  price_open, sl, tp, price_close, profit, details"
      ") VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?);");

   if(req == INVALID_HANDLE)
   {
      // P1.3829: 0 NUNCA sai deste ramo - ver XAI_DB_ERRO_MUDO.
      int e = GetLastError();
      if(e == 0)
         e = XAI_DB_ERRO_MUDO;
      Print("[SQLITE] Erro PREPARE INSERT: erro=", e,
            " | ticket=", IntegerToString((long)rec.ticket));
      return(e);
   }

   bool bound = true;
   bound = DatabaseBind(req,  0, (long)rec.ticket)  && bound;
   bound = DatabaseBind(req,  1, rec.magic)         && bound;
   bound = DatabaseBind(req,  2, rec.origin)        && bound;
   bound = DatabaseBind(req,  3, (long)rec.time)    && bound;
   bound = DatabaseBind(req,  4, rec.symbol)        && bound;
   bound = DatabaseBind(req,  5, rec.type)          && bound;
   bound = DatabaseBind(req,  6, rec.volume)        && bound;
   bound = DatabaseBind(req,  7, rec.price_open)    && bound;
   bound = DatabaseBind(req,  8, rec.sl)            && bound;
   bound = DatabaseBind(req,  9, rec.tp)            && bound;
   bound = DatabaseBind(req, 10, rec.price_close)   && bound;
   bound = DatabaseBind(req, 11, rec.profit)        && bound;
   bound = DatabaseBind(req, 12, rec.details)       && bound;

   if(!bound)
   {
      // P1.3829: idem - 0 nunca significa sucesso neste ramo.
      int e = GetLastError();
      if(e == 0)
         e = XAI_DB_ERRO_MUDO;
      Print("[SQLITE] Erro BIND INSERT: erro=", e,
            " | ticket=", IntegerToString((long)rec.ticket));
      DatabaseFinalize(req);
      return(e);
   }

   // Um INSERT executa aqui e NAO devolve linha. Medido em runtime: o
   // DatabaseRead de um INSERT bem sucedido deixa 5126 (sem mais dados),
   // logo so uma falha REAL conta como falha.
   ResetLastError();
   DatabaseRead(req);
   int err = GetLastError();
   DatabaseFinalize(req);

   if(err != 0 && err != XAI_DB_NO_MORE_DATA)
   {
      Print("[SQLITE] Erro STEP INSERT: erro=", err,
            " | 5605 significa base ocupada por outra instancia");
      return(err);
   }

   return(0);
}

//+------------------------------------------------------------------+
//| INSERT OR REPLACE com contencao tratada (P1.3826).               |
//| O laco NUNCA repete uma falha que nao seja 5605.                 |
//| Custo maximo fica limitado a (tentativas x timeout + pausas).    |
//+------------------------------------------------------------------+
bool CTradeLoggerSQLite::InsertTrade(const STradeRecord &rec)
{
   if(!m_connected || m_db_handle == INVALID_HANDLE)
   {
      // P1.3829: recusa com rasto. Antes saia em silencio.
      Print("[SQLITE] INSERT recusado | base nao esta aberta | ticket=",
            IntegerToString((long)rec.ticket), " | simbolo=", rec.symbol);
      return(false);
   }

   int err = 0;
   for(int tentativa = 1; tentativa <= XAI_DB_MAX_TENTATIVAS; tentativa++)
   {
      err = InsertTradeOnce(rec);
      if(err == 0)
         return(true);

      // Falha que nao e contencao (disco, SQL, tabela): repetir nao ajuda.
      if(err != XAI_DB_BUSY)
      {
         Print("[SQLITE] INSERT falhou e NAO e contencao | erro=", err,
               " | ticket=", IntegerToString((long)rec.ticket),
               " | so 5605 e repetido");
         return(false);
      }

      if(tentativa < XAI_DB_MAX_TENTATIVAS)
         Sleep(XAI_DB_PAUSA_MS);
   }

   Print("[SQLITE] base OCUPADA | ", (string)XAI_DB_MAX_TENTATIVAS,
         " tentativas esgotadas | erro=", err,
         " | ticket=", IntegerToString((long)rec.ticket),
         " | a linha NAO foi gravada - outra instancia segurava o lock");
   return(false);
}

//+------------------------------------------------------------------+
//| Le um trade pelo ticket. Devolve false se o ticket nao existir.  |
//+------------------------------------------------------------------+
bool CTradeLoggerSQLite::GetTradeByTicket(ulong ticket, STradeRecord &rec)
{
   if(!m_connected || m_db_handle == INVALID_HANDLE)
   {
      Print("[SQLITE] SELECT recusado | base nao esta aberta | ticket=",
            IntegerToString((long)ticket));
      return(false);
   }

   ResetLastError();
   int req = DatabasePrepare(m_db_handle, "SELECT * FROM trades WHERE ticket = ?;");
   if(req == INVALID_HANDLE)
   {
      Print("[SQLITE] Erro PREPARE SELECT: erro=", GetLastError());
      return(false);
   }

   if(!DatabaseBind(req, 0, (long)ticket))
   {
      DatabaseFinalize(req);
      return(false);
   }

   if(!DatabaseRead(req))
   {
      DatabaseFinalize(req);
      return(false);
   }

   // Colunas por referencia. ticket/time tem 64 bits e nao ha overload
   // long& em DatabaseColumnInteger, logo vao por texto.
   int    iv = 0;
   string st = "";

   if(DatabaseColumnText(req, 0, st))
      rec.ticket = (ulong)StringToInteger(st);
   if(DatabaseColumnInteger(req, 1, iv))
      rec.magic = (long)iv;

   DatabaseColumnText(req, 2, rec.origin);

   st = "";
   if(DatabaseColumnText(req, 3, st))
      rec.time = (datetime)StringToInteger(st);

   DatabaseColumnText(req, 4, rec.symbol);

   if(DatabaseColumnInteger(req, 5, iv))
      rec.type = (long)iv;

   DatabaseColumnDouble(req,  6, rec.volume);
   DatabaseColumnDouble(req,  7, rec.price_open);
   DatabaseColumnDouble(req,  8, rec.sl);
   DatabaseColumnDouble(req,  9, rec.tp);
   DatabaseColumnDouble(req, 10, rec.price_close);
   DatabaseColumnDouble(req, 11, rec.profit);
   DatabaseColumnText(req,   12, rec.details);

   DatabaseFinalize(req);

   return(true);
}

//+------------------------------------------------------------------+
int CTradeLoggerSQLite::GetTotalTrades()
{
   if(!m_connected || m_db_handle == INVALID_HANDLE)
      return(0);

   ResetLastError();
   int req = DatabasePrepare(m_db_handle, "SELECT COUNT(*) FROM trades;");
   if(req == INVALID_HANDLE)
      return(0);

   int total = 0;
   if(DatabaseRead(req))
      DatabaseColumnInteger(req, 0, total);

   DatabaseFinalize(req);
   return(total);
}

//+------------------------------------------------------------------+
double CTradeLoggerSQLite::GetTotalProfit()
{
   if(!m_connected || m_db_handle == INVALID_HANDLE)
      return(0.0);

   ResetLastError();
   int req = DatabasePrepare(m_db_handle, "SELECT COALESCE(SUM(profit),0) FROM trades;");
   if(req == INVALID_HANDLE)
      return(0.0);

   double total = 0.0;
   if(DatabaseRead(req))
      DatabaseColumnDouble(req, 0, total);

   DatabaseFinalize(req);
   return(total);
}

//+------------------------------------------------------------------+
//| Instancia global                                                 |
//+------------------------------------------------------------------+
CTradeLoggerSQLite g_trade_logger_sqlite;

//+------------------------------------------------------------------+
//| Funcoes de conveniencia (contrato usado por XAU_AI_PRO.mq5)       |
//+------------------------------------------------------------------+
bool TradeLoggerSQLiteInit(const string db_name = XAI_TRADE_DB_NAME)
{
   return(g_trade_logger_sqlite.Connect(db_name));
}

void TradeLoggerSQLiteShutdown()
{
   g_trade_logger_sqlite.Disconnect();
}

bool TradeLoggerSQLiteLog(const STradeRecord &rec)
{
   return(g_trade_logger_sqlite.InsertTrade(rec));
}

#endif
//+------------------------------------------------------------------+
