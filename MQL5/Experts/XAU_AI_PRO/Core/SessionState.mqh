// XAU_AI_PRO v1.2.10
#ifndef SESSIONSTATE_MQH
#define SESSIONSTATE_MQH

//==================================================
// PERSISTENCIA DO ESTADO DA SESSAO
//
// `TradesToday`, `ConsecutiveWins/Losses` e `PeakEquity`
// viviam so na memoria do programa. Medido em 29/10/2026:
// cada recarga (recompilar, trocar de grafico, reiniciar
// o MT5) zerava PeakEquity para o equity atual — e o
// drawdown, que e medido contra o pico, recomecava de
// zero. O freio de drawdown ficava mais frouxo a cada
// recarga, sem nenhum aviso.
//
// Aqui esses contadores vao para MQL5\Files\Data\ e
// voltam no OnInit, com dois limites explicitos:
//   - o estado e POR CONTA (login) e POR DIA: pico de
//     equity e contagem de trades sao intradiarios;
//   - dia diferente = estado novo (nao herda nada).
//
// Formato (uma linha):
//   login;data(dia);trades;wins;losses;pico;saved
//==================================================

#define SESSION_STATE_FILE      "Data\\XAU_AI_PRO_session.csv"
#define SESSION_STATE_FILE_ALT  "XAU_AI_PRO_session.csv"

input bool EnableSessionStatePersistence = true;   // Mantem contadores/pico ao recarregar o EA

struct EASessionState
{
   long     login;
   string   day;              // "YYYY.MM.DD" no horario do servidor
   int      tradesToday;
   int      consecWins;
   int      consecLosses;
   double   peakEquity;
   datetime savedAt;
};

//--------------------------------------------------

string SessionStateToday()
{
   return(TimeToString(TimeCurrent(),TIME_DATE));
}

//--------------------------------------------------

int SessionStateOpen(int flags)
{
   ResetLastError();

   int handle=FileOpen(
      SESSION_STATE_FILE,
      flags|FILE_TXT|FILE_ANSI|FILE_SHARE_READ|FILE_SHARE_WRITE
   );

   if(handle!=INVALID_HANDLE)
      return handle;

   handle=FileOpen(
      SESSION_STATE_FILE_ALT,
      flags|FILE_TXT|FILE_ANSI|FILE_SHARE_READ|FILE_SHARE_WRITE
   );

   return handle;
}

//--------------------------------------------------

bool SessionStateExists()
{
   if(FileIsExist(SESSION_STATE_FILE))
      return true;

   return FileIsExist(SESSION_STATE_FILE_ALT);
}

//--------------------------------------------------

bool SessionStateSave(EASessionState &st)
{
   if(!EnableSessionStatePersistence)
      return false;

   // R22 (20/12/2026): UMA INSTANCIA SEM MANDATO NAO GRAVA O ESTADO DA CONTA.
   // O ficheiro Data\XAU_AI_PRO_session.csv e UM so, partilhado por todas as
   // instancias, e a ultima que grava ganha. MEDIDO em 20/12/2026 15:52:41:
   // o grafico GOLD - que o proprio EA marcava como
   // "[ALLOWLIST] simbolo_do_grafico=GOLD | pode_executar=NAO" - arrancou com
   // os inputs de fabrica e gravou "1302510369;2026.12.20;4;0;1;12432.48"
   // (segW=0 segL=1), quando as instancias a serio tinham segW=1 segL=0. Cada
   // instancia tem a SUA vista dos contadores; sem esta guarda a vista de uma
   // instancia que nem pode operar sobrepoe-se as das que podem.
   // Quem pode operar nao muda nada: a LEITURA continua a ser feita por todos.
   if(!SymbolAllowedToTrade(_Symbol))
     {
      // R23 (20/12/2026): A RECUSA PASSA A TER LINHA. Sem isto, a guarda do
      // R22 era invisivel: o ficheiro nao mudava e nao havia nada que dissesse
      // que a instancia nao tinha mandato. Prova negativa exigida pelo plano
      // (Fase A / A3): instancia sem mandato -> recusa impressa e ficheiro intacto.
      static datetime sAvisoSemMandato = 0;
      datetime agoraSemMandato = TimeCurrent();

      if(sAvisoSemMandato == 0 || agoraSemMandato >= sAvisoSemMandato + 3600)
        {
         sAvisoSemMandato = agoraSemMandato;
         PrintFormat("[SESSION] RECUSA SEM MANDATO | simbolo=%s | trades=%d | W=%d | L=%d | pico=%.2f | motivo=SymbolAllowedToTrade=false | acao=NAO GRAVA",
                     _Symbol, st.tradesToday, st.consecWins, st.consecLosses, st.peakEquity);
        }

      return false;
     }

   int handle=SessionStateOpen(FILE_WRITE);

   if(handle==INVALID_HANDLE)
      return false;

   st.login   = (long)AccountInfoInteger(ACCOUNT_LOGIN);
   st.day     = SessionStateToday();
   st.savedAt = TimeCurrent();

   string line=
      IntegerToString(st.login)+";"+
      st.day+";"+
      IntegerToString(st.tradesToday)+";"+
      IntegerToString(st.consecWins)+";"+
      IntegerToString(st.consecLosses)+";"+
      DoubleToString(st.peakEquity,2)+";"+
      IntegerToString((long)st.savedAt);

   FileWrite(handle,line);

   FileClose(handle);

   return true;
}

//--------------------------------------------------
// Le o estado. Devolve false quando nao ha nada
// aproveitavel: arquivo ausente, outra conta, outro dia
// ou linha corrompida. Nunca "chuta" valores.
//--------------------------------------------------

bool SessionStateLoad(EASessionState &st)
{
   if(!EnableSessionStatePersistence)
      return false;

   if(!SessionStateExists())
      return false;

   int handle=SessionStateOpen(FILE_READ);

   if(handle==INVALID_HANDLE)
      return false;

   string hoje=SessionStateToday();
   bool   ok=false;
   string motivo="sem linha valida";

   while(!FileIsEnding(handle))
   {
      string line=FileReadString(handle);

      StringTrimLeft(line);
      StringTrimRight(line);

      if(line=="")
         continue;

      string part[];

      int n=StringSplit(line,(ushort)';',part);

      if(n<6)
      {
         motivo="linha com "+IntegerToString(n)+" campos";
         continue;
      }

      long login=(long)StringToInteger(part[0]);

      if(login!=(long)AccountInfoInteger(ACCOUNT_LOGIN))
      {
         motivo="outra conta ("+part[0]+")";
         continue;
      }

      if(part[1]!=hoje)
      {
         motivo="outro dia ("+part[1]+", hoje="+hoje+")";
         continue;
      }

      st.login          = login;
      st.day            = part[1];
      st.tradesToday    = (int)StringToInteger(part[2]);
      st.consecWins     = (int)StringToInteger(part[3]);
      st.consecLosses   = (int)StringToInteger(part[4]);
      st.peakEquity     = StringToDouble(part[5]);
      st.savedAt        = (n>=7 ? (datetime)StringToInteger(part[6]) : 0);

      ok=true;

      break;
   }

   FileClose(handle);

   if(!ok)
      Print("[SESSION] nada a restaurar | motivo=",motivo);

   return ok;
}

//--------------------------------------------------

// v1.2.284 (08/12/2026) - P1.3771: DUAS ETIQUETAS QUE DIZIAM OUTRA COISA.
// MEDIDO 08/12/2026 21:18 e 22:19 (hora LOCAL do terminal):
//   "[SESSION] estado salvo | conta=1302510369 | dia=2026.12.09 | trades=3
//    | W=0 | L=4 | pico=10471.57"
// (1) "dia=" nao e a data de hoje do operador: SessionStateToday() usa
//     TimeToString(TimeCurrent(),TIME_DATE) e TimeCurrent() vem do SERVIDOR
//     (servidor = local + 5h). As 21:18 de 08/12 o journal anunciava
//     2026.12.09 - um dia que ainda nao tinha comecado na maquina do dono.
//     Passa a chamar-se dia_servidor= para nao se confundir com "hoje".
// (2) "W=" e "L=" sao consecWins/consecLosses: PERDAS/ACERTOS CONSECUTIVOS
//     (a serie corrente), nunca os totais do dia. Lidos ao lado de "trades=3"
//     diziam "4 perdas em 3 trades", que e impossivel. Passam a segW= e segL=
//     (sequencia vencedora / sequencia perdedora).
// So texto de journal: nada aqui decide entrada, saida, lote, alvo, stop,
// spread, preco ou parametro de risco.
string SessionStateSummary(EASessionState &st)
{
   return(
      "conta="+IntegerToString(st.login)+
      " | dia_servidor="+st.day+
      " | trades="+IntegerToString(st.tradesToday)+
      " | segW="+IntegerToString(st.consecWins)+
      " | segL="+IntegerToString(st.consecLosses)+
      " | pico="+DoubleToString(st.peakEquity,2)
   );
}

#endif
