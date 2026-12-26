//+------------------------------------------------------------------+
//|                                              DatabaseManager.mqh |
//|                                  SQLite Database Manager         |
//|                                            XAU_AI_PRO v1.2.9     |
//+------------------------------------------------------------------+

#ifndef DATABASE_MANAGER_MQH
#define DATABASE_MANAGER_MQH

// P1.58 (v1.2.72): MEDIDO em 02/11/2026 06:03 - este #import incondicional
// tornava o EA impossivel de CARREGAR onde a permissao de DLL nao esta dada:
// ao tentar reanexar o EA (chart_add_expert) e ao aplicar um template gerado
// pelo proprio grafico, o terminal escrevia
//   "expert XAU_AI_PRO (USDSGD,H1) loaded successfully"
//   "initializing of XAU_AI_PRO (USDSGD,H1) failed with code 0 (prepare to execution failed)"
//   "DLL loading is not allowed"
// e o EA era removido do grafico. O grafico ficou sem EA as 06:03. O modulo que
// usa a DLL e o DatabaseManager, chamado em OnInit apenas quando EnableDatabase=true
// (input que esta false nos 16 graficos); a ligacao `#import` e resolvida no
// carregamento do programa, portanto bloqueava o EA por uma funcionalidade que
// esta desligada. O import passa a ser condicional: sem a macro, as quatro
// funcoes existem como stubs que devolvem falha e o Connect() registra
// "[DATABASE] sqlite3 indisponivel (compilado sem DLL)" em vez de o programa
// nao arrancar. Nenhuma regra de trading, risco, limite ou return de execucao
// foi alterado: muda o carregamento do modulo, nao a operacao.
// Para repor a base de dados: compilar com -DXAI_USE_SQLITE_DLL e permitir DLL.
//
// v1.2.321 (12/12/2026) - P1.3817: A MACRO PASSA A ESTAR DEFINIDA NESTE BUILD.
// MEDIDO em 12/12/2026 02:57 no journal do expert (BTCUSD e ETHUSD M15, build
// v1.2.320): os DOIS graficos publicaram
//   "[DATABASE] DESATIVADA | build sem sqlite3 (macro XAI_USE_SQLITE_DLL nao
//    definida) | input EnableDatabase=true -> PEDIDA mas NAO suportada neste
//    build: nada e gravado na base | caminho que seria usado=..."
// ou seja: o operador pediu a base de dados, o build nao a trazia, e nada no
// arranque dizia que a funcionalidade estava ausente por decisao de COMPILACAO.
// A pre-condicao que o P1.58 exigia para poder ligar a macro foi MEDIDA neste
// terminal antes desta alteracao: terminal_get_info devolve
// experts_dll_allowed=true, portanto o #import resolve no carregamento e o EA
// nao volta a falhar com "DLL loading is not allowed". MEDIDO tambem que
// MQL5\Libraries\sqlite3.dll existe (1 541 992 B) e que a pasta onde o ficheiro
// nasce, Experts\XAU_AI_PRO\Enterprise\Data, FALTAVA - sem ela o sqlite3_open
// devolve "unable to open database file" e a base falhava em silencio dentro do
// ramo que este build passa a compilar. A pasta foi criada.
// Continua condicional de proposito: num terminal sem permissao de DLL o build
// tem de continuar a carregar, e basta voltar a comentar esta linha.
// v1.2.322 (12/12/2026) - P1.3819: A MACRO FOI DESLIGADA. MEDIDO que o build
// que a ligou CRASHAVA o EA no arranque, e o caminho era este.
// Journal do expert, 12/12/2026, conta demo 1302510369:
//   06:11:08.113 [START] XAU_AI_PRO v1.2.321     (ETHUSD,M15)
//   06:11:08.226 [DATABASE] DatabaseManager initialized
//   06:11:11.353 Access violation at 0x0000000000000000 write to 0x0000000000000000
//   (BTCUSD,M15 com o mesmo padrao: 06:11:17.589 / 06:11:17.670 / 06:11:19.349)
// Journal do terminal: "initializing of XAU_AI_PRO (ETHUSD,M15) failed with
// code -1" e "expert XAU_AI_PRO (ETHUSD,M15) removed", e o mesmo no BTCUSD:
// as DUAS instancias foram removidas dos graficos e o forward ficou PARADO.
// PROVA de que a violacao esta' DENTRO do sqlite3_open: a pasta Enterprise\Data
// criada no P1.3817 continua VAZIA - xau_ai_pro.db nunca nasceu, e o sqlite cria
// o ficheiro na propria chamada de open, portanto o codigo morre antes de
// qualquer CREATE TABLE.
// CAUSA, por leitura do #import: as assinaturas nao correspondem a ABI x64.
// O C espera  int sqlite3_open(const char *filename, sqlite3 **ppDb)  e devolve
// um ponteiro de 8 bytes; aqui o segundo parametro e' int &, de 4 bytes, e a
// DLL escreve 8 em 4. O mesmo defeito em sqlite3_exec(..., char **errmsg), e
// sqlite3_errmsg esta' declarada como a devolver string quando devolve
// const char*.
// PARA RELIGAR (nenhum destes passos foi feito ainda): (1) m_db passa a long,
// 64 bits; (2) errmsg passa a uchar[] e o retorno de sqlite3_errmsg a long,
// lido para um buffer; (3) as tres assinaturas passam a usar esses tipos;
// (4) testar em ISOLAMENTO, num grafico de teste, nunca directamente no
// forward. Sem isso, a violacao repete-se no arranque seguinte.
//#define XAI_USE_SQLITE_DLL

// P1.3830 (12/12/2026) - A VIA DA DLL FOI ABANDONADA E O MODULO PASSA A USAR A
// API NATIVA DO MQL5. MEDIDO por leitura, em 12/12/2026 21:56, com o forward a
// correr v1.2.328: este ficheiro continuava com as quatro funcoes do sqlite3
// ligadas por #import (desligadas por macro) e um caminho ABSOLUTO montado com
// TERMINAL_DATA_PATH - exactamente o que a API nativa RECUSA com erro 5002. O
// modulo nunca gravou um byte em nenhum build: com a macro desligada imprimia
// "[DATABASE] DESATIVADA"; com a macro ligada (P1.3817) crashou o EA no
// arranque por ABI errada (P1.3819, Access violation em sqlite3_open).
// O que muda agora:
//   (1) as 4 funcoes do sqlite3 e o #import SAEM do ficheiro. Nenhum outro
//       ficheiro da arvore as chama (medido: 0 ocorrencias fora daqui, fora de
//       texto de changelog). O EA deixa de depender de MQL5\Libraries\sqlite3.dll
//       e da permissao de DLL do terminal;
//   (2) a ligacao passa a DatabaseOpen/DatabaseExecute/DatabasePrepare/
//       DatabaseBind/DatabaseRead/DatabaseFinalize/DatabaseClose - as mesmas que
//       o Monitoring\TradeLoggerSQLite.mqh usa desde o P1.3823 e que estao
//       provadas em producao desde o P1.3824 (7 linhas gravadas por run, 3 linhas
//       reais do forward em MQL5\Files\XAU_AI_PRO.db);
//   (3) o caminho passa a ser um NOME RELATIVO a MQL5\Files. A regra foi medida
//       no P1.3823: nome relativo abre (handle valido) e caminho absoluto devolve
//       erro 5002. O TERMINAL_DATA_PATH sai do codigo;
//   (4) o ficheiro deste modulo passa a ser <DatabasePath>_enterprise.db. O input
//       DatabasePath ja' e' do operador, mas o TradeLoggerSQLite usa-o para a
//       tabela `trades` com 13 colunas, e este modulo tem uma tabela `trades` com
//       12 colunas DIFERENTES: no mesmo ficheiro o CREATE TABLE IF NOT EXISTS
//       nao corrigiria a tabela existente e todos os INSERT deste modulo
//       falhariam. Ficheiro proprio = zero colisao de esquema e zero contencao
//       com o logger;
//   (5) o Connect() respeita o input EnableDatabase. Sem essa guarda, a via
//       nativa passaria a gravar mesmo com o operador a pedir o contrario - com a
//       DLL desligada isso nunca acontecia. O interruptor continua a ser do dono;
//   (6) sai o guarda que desistia em backtest porque "o sqlite3.dll nao esta no
//       agente do tester". Com a API nativa o modulo funciona no tester, e um run
//       e' a prova que faltava;
//   (7) os INSERT/UPDATE passam a ser parametrizados (DatabaseBind) em vez de
//       SQL concatenado com StringFormat: um apostrofo no simbolo ou no
//       comentario deixava de corromper a instrucao;
//   (8) a contencao entre os dois graficos e' tratada com PRAGMA busy_timeout,
//       como no P1.3826: sem timeout a segunda ligacao recebe 5605 na hora.
// A API publica da classe nao muda (Init/Connect/Disconnect/IsConnected/
// InsertTrade/UpdateTrade/InsertTick/InsertDecision/InsertError/GetTotalProfit/
// GetTotalTrades/GetWinRate/Backup/Restore/GetStatus/LogStatus), portanto
// XAU_AI_PRO.mq5 nao precisa de mudar uma linha nos chamadores.
// Nenhum limite, lote, alvo, stop, spread, preco, RR, confianca de IA, regra de
// entrada ou de saida, ou parametro de risco foi alterado: isto e' um registo de
// dados, nao uma decisao de trading.

// DatabaseRead de um INSERT nao devolve linha e deixa este codigo. Nao e falha.
// (Mesmo valor medido no P1.3823 para o TradeLoggerSQLite.)
#define XAI_ENT_NO_MORE_DATA   5126

// Espera maxima por lock de escrita, em ms, antes de o SQLite devolver 5605.
// Medido no P1.3826: sem timeout a segunda ligacao falha na hora.
#define XAI_ENT_BUSY_TIMEOUT_MS 1500

class CDatabaseManager
{
private:
   static int    m_db;                      // handle NATIVO de DatabaseOpen
   static bool   m_initialized;
   static string m_db_path;                 // nome RELATIVO a MQL5\Files
   static string NomeDoFicheiro();
   static bool   ExecuteQuery(const string sql);
   static bool   StepFinaliza(int req, const string contexto);
public:
   static void Init();
   static bool Connect();
   static void Disconnect();
   static bool IsConnected();
   static bool InsertTrade(ulong ticket, string symbol, int type, double volume, double price, datetime time, string comment);
   static bool UpdateTrade(ulong ticket, double close_price, datetime close_time, double profit, double commission, double swap);
   static bool InsertTick(string symbol, datetime time, double bid, double ask, double volume);
   static bool InsertDecision(datetime time, string symbol, string signal, double confidence, double score, string reason);
   static bool InsertError(datetime time, string module, string error_msg, int error_code);
   static double GetTotalProfit();
   static int GetTotalTrades();
   static double GetWinRate();
   static bool Backup(const string backup_path);
   static bool Restore(const string backup_path);
   static string GetStatus();
   static void LogStatus();
};

int CDatabaseManager::m_db = INVALID_HANDLE;
bool CDatabaseManager::m_initialized = false;
string CDatabaseManager::m_db_path = "";

//+------------------------------------------------------------------+
//| Nome do ficheiro deste modulo, derivado do input DatabasePath.    |
//| Derivado porque o TradeLoggerSQLite ja' usa o DatabasePath cru     |
//| para a tabela `trades` dele (13 colunas contra 12 daqui).         |
//+------------------------------------------------------------------+
string CDatabaseManager::NomeDoFicheiro()
{
   string base = (DatabasePath == "" ? (string)"XAU_AI_PRO.db" : DatabasePath);
   int pos = StringFind(base, ".db");
   if(pos > 0)
      return StringSubstr(base, 0, pos) + "_enterprise.db";
   return base + "_enterprise.db";
}

void CDatabaseManager::Init()
{
   if(m_initialized) return;
   // P1.3830: o caminho deixou de ser absoluto. A via nativa so aceita nome
   // relativo a MQL5\Files (medido no P1.3823: absoluto -> erro 5002).
   m_db_path = NomeDoFicheiro();
   m_initialized = true;
   if(LogInicioDetalhe())
      Print("[DATABASE] DatabaseManager inicializado | ficheiro=MQL5\\Files\\", m_db_path,
            " | via=NATIVA (Database*), sem DLL");
}

bool CDatabaseManager::Connect()
{
   // P1.3830: o input do dono manda. Sem esta guarda a via nativa gravaria
   // mesmo com EnableDatabase=false, que nunca aconteceu com a DLL desligada.
   if(!EnableDatabase)
      return false;

   if(m_db != INVALID_HANDLE) return true;

   m_db_path = NomeDoFicheiro();

   ResetLastError();
   m_db = DatabaseOpen(m_db_path, DATABASE_OPEN_READWRITE | DATABASE_OPEN_CREATE);
   if(m_db == INVALID_HANDLE)
   {
      Print("[DATABASE] Failed | erro=", GetLastError(),
            " | ficheiro=MQL5\\Files\\", m_db_path,
            " | a API nativa so aceita nome RELATIVO a MQL5\\Files (absoluto da erro 5002)");
      return false;
   }

   // P1.3830: os dois graficos abrem o MESMO ficheiro. Medido no P1.3826: sem
   // timeout a segunda ligacao recebe 5605 na hora e a escrita perde-se.
   ResetLastError();
   if(!DatabaseExecute(m_db, "PRAGMA busy_timeout=" + IntegerToString(XAI_ENT_BUSY_TIMEOUT_MS)))
      Print("[DATABASE] AVISO | PRAGMA busy_timeout recusado | erro=", GetLastError());

   if(!ExecuteQuery("CREATE TABLE IF NOT EXISTS trades (ticket INTEGER PRIMARY KEY, symbol TEXT, type INTEGER, volume REAL, open_price REAL, open_time INTEGER, close_price REAL, close_time INTEGER, profit REAL, commission REAL, swap REAL, comment TEXT)"))
   {
      Disconnect();
      return false;
   }
   ExecuteQuery("CREATE TABLE IF NOT EXISTS ticks (id INTEGER PRIMARY KEY AUTOINCREMENT, symbol TEXT, time INTEGER, bid REAL, ask REAL, volume REAL)");
   ExecuteQuery("CREATE TABLE IF NOT EXISTS decisions (id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER, symbol TEXT, signal TEXT, confidence REAL, score REAL, reason TEXT)");
   ExecuteQuery("CREATE TABLE IF NOT EXISTS errors (id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER, module TEXT, error_msg TEXT, error_code INTEGER)");
   ExecuteQuery("CREATE INDEX IF NOT EXISTS idx_ent_trades_symbol ON trades(symbol);");
   ExecuteQuery("CREATE INDEX IF NOT EXISTS idx_ent_trades_time ON trades(open_time);");

   Print("[DATABASE] Connected: MQL5\\Files\\", m_db_path);
   return true;
}

void CDatabaseManager::Disconnect()
{
   if(m_db != INVALID_HANDLE)
   {
      DatabaseClose(m_db);   // devolve void
      m_db = INVALID_HANDLE;
      Print("[DATABASE] Disconnected");
   }
}

bool CDatabaseManager::IsConnected() { return (m_db != INVALID_HANDLE); }

//+------------------------------------------------------------------+
//| Instrucao sem resultado: CREATE TABLE, CREATE INDEX, PRAGMA.     |
//+------------------------------------------------------------------+
bool CDatabaseManager::ExecuteQuery(const string sql)
{
   if(m_db == INVALID_HANDLE) return false;
   ResetLastError();
   if(!DatabaseExecute(m_db, sql))
   {
      Print("[DATABASE] SQL error | erro=", GetLastError(), " | sql=", sql);
      return false;
   }
   return true;
}

//+------------------------------------------------------------------+
//| INSERT/UPDATE parametrizado executa no DatabaseRead e nao devolve |
//| linha: 5126 e resultado normal. Qualquer outro codigo e' falha.   |
//+------------------------------------------------------------------+
bool CDatabaseManager::StepFinaliza(int req, const string contexto)
{
   ResetLastError();
   DatabaseRead(req);
   int err = GetLastError();
   DatabaseFinalize(req);
   if(err != 0 && err != XAI_ENT_NO_MORE_DATA)
   {
      Print("[DATABASE] Erro STEP | ", contexto, " | erro=", err,
            " | 5605 significa base ocupada por outra instancia");
      return false;
   }
   return true;
}

bool CDatabaseManager::InsertTrade(ulong ticket, string symbol, int type, double volume, double price, datetime time, string comment)
{
   if(m_db == INVALID_HANDLE) return false;

   ResetLastError();
   int req = DatabasePrepare(m_db,
      "INSERT OR REPLACE INTO trades ("
      "  ticket, symbol, type, volume, open_price, open_time,"
      "  close_price, close_time, profit, commission, swap, comment"
      ") VALUES (?,?,?,?,?,?,0,0,0,0,0,?);");
   if(req == INVALID_HANDLE)
   {
      Print("[DATABASE] Erro PREPARE InsertTrade | erro=", GetLastError(),
            " | ticket=", IntegerToString((long)ticket));
      return false;
   }

   bool bound = true;
   bound = DatabaseBind(req, 0, (long)ticket) && bound;
   bound = DatabaseBind(req, 1, symbol)       && bound;
   bound = DatabaseBind(req, 2, (long)type)   && bound;
   bound = DatabaseBind(req, 3, volume)       && bound;
   bound = DatabaseBind(req, 4, price)        && bound;
   bound = DatabaseBind(req, 5, (long)time)   && bound;
   bound = DatabaseBind(req, 6, comment)      && bound;
   if(!bound)
   {
      Print("[DATABASE] Erro BIND InsertTrade | erro=", GetLastError(),
            " | ticket=", IntegerToString((long)ticket));
      DatabaseFinalize(req);
      return false;
   }

   return StepFinaliza(req, "InsertTrade | ticket=" + IntegerToString((long)ticket));
}

bool CDatabaseManager::UpdateTrade(ulong ticket, double close_price, datetime close_time, double profit, double commission, double swap)
{
   if(m_db == INVALID_HANDLE) return false;

   ResetLastError();
   int req = DatabasePrepare(m_db,
      "UPDATE trades SET close_price=?, close_time=?, profit=?, commission=?, swap=? WHERE ticket=?;");
   if(req == INVALID_HANDLE)
   {
      Print("[DATABASE] Erro PREPARE UpdateTrade | erro=", GetLastError(),
            " | ticket=", IntegerToString((long)ticket));
      return false;
   }

   bool bound = true;
   bound = DatabaseBind(req, 0, close_price)        && bound;
   bound = DatabaseBind(req, 1, (long)close_time)   && bound;
   bound = DatabaseBind(req, 2, profit)             && bound;
   bound = DatabaseBind(req, 3, commission)         && bound;
   bound = DatabaseBind(req, 4, swap)               && bound;
   bound = DatabaseBind(req, 5, (long)ticket)       && bound;
   if(!bound)
   {
      Print("[DATABASE] Erro BIND UpdateTrade | erro=", GetLastError(),
            " | ticket=", IntegerToString((long)ticket));
      DatabaseFinalize(req);
      return false;
   }

   return StepFinaliza(req, "UpdateTrade | ticket=" + IntegerToString((long)ticket));
}

bool CDatabaseManager::InsertTick(string symbol, datetime time, double bid, double ask, double volume)
{
   if(m_db == INVALID_HANDLE) return false;

   ResetLastError();
   int req = DatabasePrepare(m_db,
      "INSERT INTO ticks (symbol, time, bid, ask, volume) VALUES (?,?,?,?,?);");
   if(req == INVALID_HANDLE)
   {
      Print("[DATABASE] Erro PREPARE InsertTick | erro=", GetLastError());
      return false;
   }

   bool bound = true;
   bound = DatabaseBind(req, 0, symbol)     && bound;
   bound = DatabaseBind(req, 1, (long)time) && bound;
   bound = DatabaseBind(req, 2, bid)        && bound;
   bound = DatabaseBind(req, 3, ask)        && bound;
   bound = DatabaseBind(req, 4, volume)     && bound;
   if(!bound)
   {
      Print("[DATABASE] Erro BIND InsertTick | erro=", GetLastError(), " | simbolo=", symbol);
      DatabaseFinalize(req);
      return false;
   }

   return StepFinaliza(req, "InsertTick | simbolo=" + symbol);
}

bool CDatabaseManager::InsertDecision(datetime time, string symbol, string signal, double confidence, double score, string reason)
{
   if(m_db == INVALID_HANDLE) return false;

   ResetLastError();
   int req = DatabasePrepare(m_db,
      "INSERT INTO decisions (time, symbol, signal, confidence, score, reason) VALUES (?,?,?,?,?,?);");
   if(req == INVALID_HANDLE)
   {
      Print("[DATABASE] Erro PREPARE InsertDecision | erro=", GetLastError());
      return false;
   }

   bool bound = true;
   bound = DatabaseBind(req, 0, (long)time) && bound;
   bound = DatabaseBind(req, 1, symbol)     && bound;
   bound = DatabaseBind(req, 2, signal)     && bound;
   bound = DatabaseBind(req, 3, confidence) && bound;
   bound = DatabaseBind(req, 4, score)      && bound;
   bound = DatabaseBind(req, 5, reason)     && bound;
   if(!bound)
   {
      Print("[DATABASE] Erro BIND InsertDecision | erro=", GetLastError(), " | simbolo=", symbol);
      DatabaseFinalize(req);
      return false;
   }

   return StepFinaliza(req, "InsertDecision | simbolo=" + symbol);
}

bool CDatabaseManager::InsertError(datetime time, string module, string error_msg, int error_code)
{
   if(m_db == INVALID_HANDLE) return false;

   ResetLastError();
   int req = DatabasePrepare(m_db,
      "INSERT INTO errors (time, module, error_msg, error_code) VALUES (?,?,?,?);");
   if(req == INVALID_HANDLE)
   {
      Print("[DATABASE] Erro PREPARE InsertError | erro=", GetLastError());
      return false;
   }

   bool bound = true;
   bound = DatabaseBind(req, 0, (long)time)  && bound;
   bound = DatabaseBind(req, 1, module)      && bound;
   bound = DatabaseBind(req, 2, error_msg)   && bound;
   bound = DatabaseBind(req, 3, (long)error_code) && bound;
   if(!bound)
   {
      Print("[DATABASE] Erro BIND InsertError | erro=", GetLastError(), " | modulo=", module);
      DatabaseFinalize(req);
      return false;
   }

   return StepFinaliza(req, "InsertError | modulo=" + module);
}

double CDatabaseManager::GetTotalProfit() { return 0; }
int CDatabaseManager::GetTotalTrades() { return 0; }
double CDatabaseManager::GetWinRate() { return 0; }

// P1.3830: Backup/Restore copiam entre MQL5\Files e o caminho dado. Com o
// m_db_path relativo (e' o que a API nativa aceita) o FileCopy passa a poder
// resolver os dois lados; antes o origem era um caminho absoluto fora da
// sandbox. Nenhum chamador usa estas duas funcoes (medido: 0 chamadas).
bool CDatabaseManager::Backup(const string backup_path) { if(m_db == INVALID_HANDLE) return false; Disconnect(); bool ok = FileCopy(backup_path, 0, m_db_path, 0); Connect(); return ok; }
bool CDatabaseManager::Restore(const string backup_path) { return Backup(backup_path); }

string CDatabaseManager::GetStatus()
{
   // P1.3830: uma so via. A frase antiga distinguia "build com DLL" de "build
   // sem DLL"; agora nao ha DLL e o estado real e' handle aberto ou fechado.
   if(m_db != INVALID_HANDLE)
      return StringFormat("handle=aberto | ficheiro=MQL5\\Files\\%s | ligada: DatabaseOpen obteve handle (via NATIVA, sem DLL)",
                          m_db_path);

   return StringFormat("handle=fechado | ficheiro=MQL5\\Files\\%s | NAO ligada: %s",
                       m_db_path,
                       (EnableDatabase
                        ? "o operador PEDIU a base (EnableDatabase=true) e o Connect nao obteve handle - ver as linhas [DATABASE] Failed / SQL error"
                        : "base de dados nao pedida (EnableDatabase=false): nada e gravado"));
}

void CDatabaseManager::LogStatus() { if(AccountLogGatePodeImprimir("database", 3600)) { Print("[DATABASE] " + GetStatus()); } }

#endif // DATABASE_MANAGER_MQH
