// XAU_AI_PRO v1.2.273 - GateState v1.0 (P1.3743)
//==================================================
// PERSISTENCIA DAS GUARDAS DE ENTRADA (F2.2 / F2.6)
//==================================================
// MEDIDO em 07/12/2026 na conta real 391773676 (Q-213): o latch por vela, a
// porta de abertura atomica e o intervalo minimo por simbolo viviam SO em
// GlobalVariable do cliente, e o cliente remove as variaveis do programa no
// instante em que o programa e removido do grafico. Resultado medido: tres
// ordens reais BUY 0.05 na MESMA vela M5 de SOLUSD em 101 s (19:46:41,
// 19:48:12, 19:48:22), -0,71 USD, com [STOP] motivo=1 (REASON_REMOVE) e
// [START] v1.2.267 entre a primeira e a segunda.
// A contagem de 07/12 fecha o caso: 23 cargas do EA no dia (23 [START]),
// portanto 23 janelas em que o estado anti-duplicacao estava vazio.
//
// Este modulo guarda os tres valores em ficheiro de dados comum
// (Common\Files\XAU_AI_PRO\gate_<simbolo>_<login>.bin) e volta a semeia-los no
// OnInit. Nao decide nada: nao abre, fecha, altera ou avalia ordem nenhuma, e
// nao toca em limite, lote, alvo, stop, spread, preco, RR, confianca de IA ou
// regra de entrada/saida. So garante que a guarda que ja existia sobrevive a
// recarga.
//
// Formato do ficheiro (binario, 32 bytes): tag, versao, login, latchBar,
// claimBar, lastTrade. O login dentro do ficheiro e a defesa contra restaurar
// estado de OUTRA conta no mesmo terminal.
//==================================================
#ifndef GATESTATE_MQH
#define GATESTATE_MQH

#define GATE_STATE_FOLDER   "XAU_AI_PRO"
#define GATE_STATE_TAG      1196444741        // 'GATE' em ASCII
#define GATE_STATE_VER      1
// Estado mais velho do que isto nao e restaurado: um latch de ontem nao deve
// bloquear a vela de hoje, e um lastTrade de ontem nao deve travar o intervalo
// minimo de hoje. 48 h cobre folgadamente um fim de semana curto.
#define GATE_STATE_MAX_AGE  172800

string GateStateFileName(string symbol, long login)
{
   return GATE_STATE_FOLDER + "\\gate_" + symbol + "_" +
      IntegerToString(login) + ".bin";
}

// Le o estado gravado. Devolve false quando o ficheiro nao existe, quando o
// conteudo nao e deste formato/versao, ou quando pertence a OUTRA conta.
bool GateStateLoad(string symbol, long login,
                   double &latchBar, double &claimBar, double &lastTrade)
{
   latchBar = 0.0;
   claimBar = 0.0;
   lastTrade = 0.0;

   if(symbol == "" || login <= 0)
      return false;

   int h = FileOpen(GateStateFileName(symbol, login),
                    FILE_READ|FILE_BIN|FILE_COMMON);

   if(h == INVALID_HANDLE)
      return false;

   if(FileIsEnding(h))
     {
      FileClose(h);
      return false;
     }

   int    tag = FileReadInteger(h, INT_VALUE);
   int    ver = FileReadInteger(h, INT_VALUE);
   long   lg  = FileReadLong(h);
   double lb  = FileReadDouble(h);
   double cb  = FileReadDouble(h);
   double lt  = FileReadDouble(h);

   FileClose(h);

   if(tag != GATE_STATE_TAG || ver != GATE_STATE_VER || lg != login)
      return false;

   latchBar  = lb;
   claimBar  = cb;
   lastTrade = lt;

   return true;
}

// Grava o estado. Um valor NEGATIVO significa "manter o que ja esta gravado",
// para que a reclamacao da vela (gravada antes da execucao) e a marcacao da
// vela (gravada depois) possam ser escritas em dois instantes sem uma apagar a
// outra.
bool GateStateSave(string symbol, long login,
                   double latchBar, double claimBar, double lastTrade)
{
   if(symbol == "" || login <= 0)
      return false;

   // A pasta pode nao existir no primeiro trade desta conta: criar antes de
   // abrir evita que a persistencia falhe em silencio (o FileOpen devolveria
   // INVALID_HANDLE e a guarda morreria com a recarga, como antes).
   FolderCreate(GATE_STATE_FOLDER, FILE_COMMON);

   if(latchBar < 0.0 || claimBar < 0.0 || lastTrade < 0.0)
     {
      double oLatch = 0.0, oClaim = 0.0, oLast = 0.0;

      GateStateLoad(symbol, login, oLatch, oClaim, oLast);

      if(latchBar  < 0.0) latchBar  = oLatch;
      if(claimBar  < 0.0) claimBar  = oClaim;
      if(lastTrade < 0.0) lastTrade = oLast;
     }

   int h = FileOpen(GateStateFileName(symbol, login),
                    FILE_WRITE|FILE_BIN|FILE_COMMON);

   if(h == INVALID_HANDLE)
      return false;

   FileWriteInteger(h, GATE_STATE_TAG, INT_VALUE);
   FileWriteInteger(h, GATE_STATE_VER, INT_VALUE);
   FileWriteLong(h, login);
   FileWriteDouble(h, latchBar);
   FileWriteDouble(h, claimBar);
   FileWriteDouble(h, lastTrade);
   FileClose(h);

   return true;
}

// Re-semeia no cliente o que foi gravado, para os simbolos cujo estado ainda
// e recente. As chaves sao construidas com os PREFIXOS RECEBIDOS por parametro
// (LATCH_PREFIX, OPENCLAIM_PREFIX, LASTTRADE_PREFIX do MarketScanner), para
// existir UMA so fonte do nome da chave em todo o projecto.
// Devolve quantos simbolos foram restaurados.
int GateStateRestoreAll(string latchPrefix, string claimPrefix, string lastPrefix,
                        long login)
{
   if(login <= 0)
     {
      Print("[GATE] estado nao restaurado | conta desconhecida | login=", login);
      return 0;
     }

   string found = "";
   long   fh    = FileFindFirst(GATE_STATE_FOLDER + "\\gate_*.bin", found, FILE_COMMON);

   if(fh == INVALID_HANDLE)
     {
      Print("[GATE] estado sem ficheiros | conta=", login,
            " | nenhuma guarda a restaurar");
      return 0;
     }

   datetime agora    = TimeCurrent();
   string   sufixo   = "_" + IntegerToString(login);
   int      restaurados = 0;
   int      vistos      = 0;
   int      expirados   = 0;
   int      deOutraConta = 0;

   do
     {
      vistos++;

      string base = found;
      int    p1   = StringFind(base, "gate_");
      int    p2   = StringFind(base, sufixo);

      if(p1 >= 0 && p2 > p1 + 5)
        {
         string sym = StringSubstr(base, p1 + 5, p2 - (p1 + 5));

         double lb = 0.0, cb = 0.0, lt = 0.0;

         if(GateStateLoad(sym, login, lb, cb, lt))
           {
            long idade = (lb > 0.0 ? (long)agora - (long)lb : 0);

            if(lb > 0.0 && idade > GATE_STATE_MAX_AGE)
              {
               expirados++;
              }
            else
              {
               if(lb > 0.0)
                  GlobalVariableSet(latchPrefix + sym + "_" +
                                    IntegerToString((long)lb), lb);

               if(cb > 0.0 && ((long)agora - (long)cb) <= GATE_STATE_MAX_AGE)
                  GlobalVariableSet(claimPrefix + sym + sufixo, cb);

               if(lt > 0.0 && ((long)agora - (long)lt) <= GATE_STATE_MAX_AGE)
                  GlobalVariableSet(lastPrefix + sym + sufixo, lt);

               // vela= e idade= sao o que prova no journal que a guarda foi
               // re-semeada; sem esta linha a persistencia seria invisivel.
               // v1.2.285 (09/12/2026) - P1.3772: SEM VELA GRAVADA O JOURNAL
               // INVENTAVA UMA DATA.
               // MEDIDO em 08/12/2026 22:50:07, no arranque da instancia SOLUSD:
               //   "[GATE] latch restaurado | BTCUSD | vela=1970.01.01 00:00 |
               //    idade=0s | claim=livre | ultimo=sem registo"
               // lb == 0 quer dizer "nunca gravada". TimeToString(0) nao e uma
               // vela, e "1970.01.01" ao lado de "idade=0s" le-se como "a guarda
               // esta fresca" quando nao ha guarda nenhuma. O texto passa a
               // dizer que nao ha vela gravada e a idade passa a "-".
               // So texto de journal: nada aqui decide entrada, saida, lote,
               // alvo, stop, spread, preco ou parametro de risco.
               string velaTxt  = (lb > 0.0)
                                 ? TimeToString((datetime)((long)lb), TIME_DATE|TIME_MINUTES)
                                 : "sem registo (nunca gravada)";
               string idadeTxt = (lb > 0.0) ? IntegerToString(idade) + "s" : "-";

               Print("[GATE] latch restaurado | ", sym,
                     " | vela=", velaTxt,
                     " | idade=", idadeTxt,
                     " | claim=", (cb > 0.0 ? TimeToString((datetime)((long)cb), TIME_DATE|TIME_MINUTES) : "livre"),
                     " | ultimo=", (lt > 0.0 ? IntegerToString((long)agora - (long)lt) + "s" : "sem registo"));

               restaurados++;
              }
           }
         else
           {
            deOutraConta++;
           }
        }
     }
   while(FileFindNext(fh, found));

   FileFindClose(fh);

   Print("[GATE] estado restaurado | conta=", login,
         " | ficheiros=", vistos,
         " | restaurados=", restaurados,
         " | expirados=", expirados,
         " | ignorados=", deOutraConta);

   return restaurados;
}

#endif
