//+------------------------------------------------------------------+
//| KillSwitch.mqh                                                   |
//| XAU_AI_PRO - F2.1 do PLANO_10_10 (bloqueante para conta real)    |
//+------------------------------------------------------------------+
// PROBLEMA QUE ESTE FICHEIRO FECHA
// ---------------------------------
// MEDIDO em 06/11/2026: busca por 'KillSwitch|Halt|Freeze|Panic|
// EmergencyStop' em toda a arvore do EA devolvia ZERO ocorrencias. O
// PLANO_10_10 (F2.1) exige "kill switch manual e automatico: 1 clique/palavra
// para fechar tudo; testado" e o GATE F2 e bloqueante para conta real. Ou seja:
// o projecto nao podia ir a conta real por falta deste mecanismo, e nao por
// falta de sinais.
//
// Os gates existentes NAO substituem este interruptor:
//   * CTradeGate  -> permissoes (terminal/conta/programa). Nao e uma decisao
//                    do operador, e uma condicao externa.
//   * AutoTrade   -> input do grafico, exige reconfigurar o EA no grafico.
//   * CircuitBreaker / SafetyManager / EquityProtection -> reagem a CONDICOES
//                    (falhas, perda diaria, drawdown). Nenhum responde a
//                    "para tudo agora" por ordem humana.
//
// DUAS VIAS, PORQUE UMA SO NAO CHEGA
// ----------------------------------
// 1) MANUAL, persistente: existe ou nao existe o ficheiro
//      <terminal>\MQL5\Files\XAU_AI_PRO\KILL_SWITCH.flag
//    O conteudo decide a gravidade:
//      * qualquer conteudo (ou vazio)  -> bloqueia ENTRADAS, mantem posicoes
//      * conteudo com FECHAR ou CLOSE  -> bloqueia ENTRADAS e FECHA tudo
//    Apagar o ficheiro rearma. O estado sobrevive a reinicio do EA, que e o
//    que se quer num interruptor de emergencia.
// 2) AUTOMATICO, em memoria: CKillSwitch::ArmarAutomatico(motivo). Fica
//    armado ate o EA reiniciar. Nao escreve ficheiro de proposito: um
//    lockout PERSISTENTE escrito por automatismo, com um bug, deixaria o
//    sistema parado sem ninguem perceber por que. Quem quiser persistencia
//    escreve o ficheiro a mao - as duas vias nao se confundem.
//    v1.2.278 (P1.3761): o latch automatico passa a deixar um RELATORIO em
//    MQL5\Files\XAU_AI_PRO\KILL_SWITCH.auto.txt (motivo, hora, efeito) e o
//    arranque publica-o. O relatorio NAO arma nada: apaga-lo nao rearma esta
//    via, que continua a exigir reiniciar o EA. Ver EscreverRelatorioAuto.
//
// PORQUE TAMBEM NO OnTimer
// ------------------------
// MEDIDO em 06/11/2026 23:59:58 (hora do servidor): o mercado fechou a sexta e
// o journal do EA parou as 18:58:59 locais. Sem tick nao ha OnTick, logo um
// kill switch que so vivesse no OnTick estaria MORTO exactamente quando o
// operador mais precisa dele (fim de semana, simbolo congelado, servidor em
// baixo). O EA ja tem EventSetTimer(30) e o OnTimer corre sem ticks, portanto
// a sonda corre la tambem. Isto cobre tambem o F2.9 (deteccao de freeze).
//+------------------------------------------------------------------+
#ifndef XAI_KILL_SWITCH_MQH
#define XAI_KILL_SWITCH_MQH

// Ficheiro-sinal, relativo a MQL5\Files (sandbox do terminal).
#ifndef XAI_KS_FILE
   #define XAI_KS_FILE "XAU_AI_PRO\\KILL_SWITCH.flag"
#endif
// Sonda ao disco no maximo 1x a cada 3 s (OnTick pode chegar a muitas por
// segundo; ler um ficheiro por tick seria desperdicio garantido).
// Ficheiro de RELATORIO da via automatica. NAO e o interruptor: existe para
// o operador poder saber, em disco, porque e que o EA parou sozinho. O
// interruptor manual continua a ser XAI_KS_FILE e continua a ser o unico
// ficheiro que ARMA alguma coisa.
#ifndef XAI_KS_AUTO_FILE
   #define XAI_KS_AUTO_FILE "XAU_AI_PRO\\KILL_SWITCH.auto.txt"
#endif
// P1.3810 (v1.2.317): assinatura do ultimo relatorio JA publicado. Ficheiro e
// nao GlobalVariable: medido 09/12/2026 23:10:13.407 e .617 que as duas charts
// publicaram a mesma linha com a mesma assinatura, portanto o GlobalVariable
// XAI_KS_AUTO_VISTO nao foi visto pela segunda. Ver RelatorioJaPublicado.
#ifndef XAI_KS_VISTO_FILE
   #define XAI_KS_VISTO_FILE "XAU_AI_PRO\\KILL_SWITCH.auto.visto"
#endif

#ifndef XAI_KS_CACHE_SEC
   #define XAI_KS_CACHE_SEC 3
#endif
// Entre tentativas de fechar posicoes: 10 s. Evita martelar o servidor.
#ifndef XAI_KS_RETRY_SEC
   #define XAI_KS_RETRY_SEC 10
#endif
// Repeticao da linha de estado no journal.
#ifndef XAI_KS_LOG_SEC
   #define XAI_KS_LOG_SEC 300
#endif


// P1.3789: o aviso de estado armado passa a ter cadencia propria. MEDIDO
// 09/12/2026: 10:37:25.137 "ARMADO AUTOMATICAMENTE" e 10:37:25.300
// "ARMADO | ficheiro=..." na MESMA passagem, e o par outra vez as
// 10:42:25/10:42:30 - duas linhas por evento para dizer a mesma coisa, e
// doze por hora enquanto durasse o armamento. O armamento passa a marcar o
// relogio do aviso e a repeticao passa a 1x/hora.
// XAI_KS_LOG_SEC=300 fica como esta para as mensagens de FALHA de fecho,
// que nao sao repeticao de estado.
#ifndef XAI_KS_AVISO_SEC
   #define XAI_KS_AVISO_SEC 3600
#endif
struct XAI_KillSwitchState
{
   bool     ativo;            // entradas bloqueadas
   bool     fecharTudo;       // pedido de fecho total (ficheiro)
   int      estadoAntes;      // 0=desconhecido, 1=LIVRE, 2=ARMADO (publica transicoes)
   datetime ultimaSonda;
   datetime ultimoLog;
   datetime ultimaTentativa;
   int      fechados;         // posicoes fechadas pelo interruptor nesta sessao
   bool     autoArmado;       // via automatica (memoria)
   string   motivoAuto;
};

XAI_KillSwitchState g_ks;
CTrade              g_ksTrade;   // instancia propria: nao herda estado do trade global

class CKillSwitch
{
private:
   //--- le o ficheiro-sinal e actualiza o estado (fail-safe para o lado seguro)
   static void SondarFicheiro()
   {
      g_ks.ultimaSonda = TimeLocal();
      g_ks.ativo       = false;
      g_ks.fecharTudo  = false;

      if(!FileIsExist(XAI_KS_FILE))
         return;

      g_ks.ativo      = true;
      g_ks.fecharTudo = true;   // enquanto nao provar o contrario, assume o pior

      int h = FileOpen(XAI_KS_FILE, FILE_READ | FILE_TXT | FILE_ANSI |
                       FILE_SHARE_READ | FILE_SHARE_WRITE);
      if(h == INVALID_HANDLE)
         return;                // sem leitura: mantem fechar_tudo=true

      string txt = "";
      while(!FileIsEnding(h))
         txt += FileReadString(h) + " ";
      FileClose(h);

      StringToUpper(txt);
      g_ks.fecharTudo = (StringFind(txt, "FECHAR") >= 0 ||
                         StringFind(txt, "CLOSE")  >= 0);
   }

   //--- publica a TRANSICAO de estado (LIVRE <-> ARMADO), so quando muda.
   //    F2.1 v1.2.177: MEDIDO em 06/11/2026 que a versao anterior publicava o
   //    estado no arranque e repetia a linha ARMADO a cada 300 s, mas NAO
   //    publicava NADA quando o operador APAGAVA o ficheiro. Quem desarmava o
   //    interruptor nao tinha como confirmar no journal que o pedido foi lido:
   //    o silencio ficava ambiguo entre "rearmei" e "o EA nao viu". Como o
   //    PLANO_10_10 F2.1 exige o interruptor TESTADO, a falta desta linha
   //    tornava o teste impossivel de fechar sem reiniciar o EA. A transicao e
   //    publicada uma vez, sem throttle, porque transicao e rara; a repeticao
   //    periodica do estado continua a cargo do Verificar.
   static void PublicarTransicao()
   {
      int estado = (g_ks.ativo ? 2 : 1);
      if(estado == g_ks.estadoAntes)
         return;

      bool primeira    = (g_ks.estadoAntes == 0);
      g_ks.estadoAntes = estado;

      // A primeira observacao coincide com a linha de arranque do OnInit;
      // nao duplicamos no journal.
      if(primeira)
         return;

      if(estado == 2)
         Print("[KILL SWITCH] ARMADO | ficheiro=", XAI_KS_FILE,
               " | origem=MANUAL",
               " | fechar_tudo=", (g_ks.fecharTudo ? "SIM" : "NAO"),
               " | entradas BLOQUEADAS (apagar o ficheiro para rearmar)");
      else
         Print("[KILL SWITCH] REARMADO | ficheiro=", XAI_KS_FILE,
               " | estado=LIVRE | entradas LIBERTADAS");

      g_ks.ultimoLog = TimeLocal();  // o aviso periodico espera o seu intervalo
   }

   //--- sonda o ficheiro e publica a transicao correspondente
   static void Sondar()
   {
      SondarFicheiro();
      PublicarTransicao();
   }

   //--- fecha todas as posicoes do EA (mesmo magic), com throttle
   static void FecharTudo(const long magic)
   {
      if(g_ks.ultimaTentativa > 0 &&
         (TimeLocal() - g_ks.ultimaTentativa) < XAI_KS_RETRY_SEC)
         return;

      g_ks.ultimaTentativa = TimeLocal();

      g_ksTrade.SetExpertMagicNumber((ulong)magic);
      g_ksTrade.SetDeviationInPoints(50);

      int total = PositionsTotal();
      int feitos = 0;

      for(int i = total - 1; i >= 0; i--)
      {
         ulong ticket = PositionGetTicket(i);   // selecciona a posicao i
         if(ticket == 0)
            continue;
         if((long)PositionGetInteger(POSITION_MAGIC) != magic)
            continue;                           // nao e deste EA

         string sym = PositionGetString(POSITION_SYMBOL);

         if(g_ksTrade.PositionClose(ticket))
           {
            feitos++;
            if(AccountLogGatePodeImprimir("killswitch_fecho_" + sym, XAI_KS_LOG_SEC))
               Print("[KILL SWITCH] POSICAO FECHADA | ", sym,
                     " | ticket=", (string)ticket,
                     " | retcode=", IntegerToString(g_ksTrade.ResultRetcode()),
                     " | ", g_ksTrade.ResultComment());
           }
         else
           {
            // P0 medido em 06/11: com MQL_TRADE_ALLOWED=0 o fecho TAMBEM e
            // recusado. Nao escondemos isso: sem esta linha o operador
            // acreditava que o interruptor tinha fechado o que nao fechou.
            if(AccountLogGatePodeImprimir("killswitch_falha_" + sym, XAI_KS_LOG_SEC))
               Print("[KILL SWITCH] FALHA AO FECHAR | ", sym,
                     " | ticket=", (string)ticket,
                     " | retcode=", IntegerToString(g_ksTrade.ResultRetcode()),
                     " | ", g_ksTrade.ResultComment(),
                     " | MQL_TRADE_ALLOWED=", IntegerToString(MQLInfoInteger(MQL_TRADE_ALLOWED)));
           }
      }

      g_ks.fechados += feitos;

      if(feitos > 0 && AccountLogGatePodeImprimir("killswitch_total", XAI_KS_LOG_SEC))
         Print("[KILL SWITCH] FECHO CONCLUIDO | posicoes fechadas=", IntegerToString(feitos),
               " | total nesta sessao=", IntegerToString(g_ks.fechados));
   }

   //--- v1.2.278 (P1.3761): a via automatica passa a deixar rasto em disco.
   //    MEDIDO em 07/12/2026: o latch automatico vivia SO em memoria e a
   //    linha periodica mandava "apagar o ficheiro para rearmar" - instrucao
   //    que nao podia ser cumprida, porque ficheiro nenhum era escrito. Pior:
   //    ao reiniciar o EA o motivo desaparecia sem rasto.
   //    Nao se escreve o ficheiro do interruptor (um lockout persistente
   //    escrito por automatismo, com um bug, parava o sistema sem ninguem
   //    perceber por que - ver o cabecalho). Escreve-se um RELATORIO, com
   //    outro nome, que nao arma nada e que o operador pode ler e apagar.
   static void EscreverRelatorioAuto(const string motivo)
   {
      int h = FileOpen(XAI_KS_AUTO_FILE, FILE_WRITE | FILE_TXT | FILE_ANSI);

      if(h == INVALID_HANDLE)
         return;   // sem escrita o interruptor funciona igual: so perde rasto

      FileWriteString(h, "XAU_AI_PRO | KILL SWITCH ARMADO AUTOMATICAMENTE\r\n");
      FileWriteString(h, "motivo=" + motivo + "\r\n");
      FileWriteString(h, "hora_local=" + TimeToString(TimeLocal(), TIME_DATE | TIME_SECONDS) + "\r\n");
      FileWriteString(h, "efeito=entradas BLOQUEADAS ate reiniciar o EA\r\n");
      FileWriteString(h, "nota=este ficheiro e RELATORIO, nao e o interruptor; o interruptor manual e " + XAI_KS_FILE + "\r\n");
      FileClose(h);
   }

public:
   //--- ha pedido de paragem? (manual ou automatico)
   static bool Ativo()
   {
      if(g_ks.autoArmado)
         return(true);

      if(g_ks.ultimaSonda == 0 ||
         (TimeLocal() - g_ks.ultimaSonda) >= XAI_KS_CACHE_SEC)
         Sondar();

      return(g_ks.ativo);
   }

   //--- via automatica (em memoria, sobrevive ate reiniciar o EA)
   static void ArmarAutomatico(const string motivo)
   {
      if(g_ks.autoArmado)
         return;

      g_ks.autoArmado = true;
      g_ks.motivoAuto = motivo;
      g_ks.estadoAntes = 2;   // coerencia: o estado publicado passa a ARMADO

      EscreverRelatorioAuto(motivo);

      // v1.2.278: a frase "ate reiniciar o EA" era verdadeira, mas o aviso
      // periodico mandava apagar um ficheiro que nunca foi escrito. Passa a dizer
      // as duas coisas: so o reinicio rearma esta via, e o rasto fica em disco.
      Print("[KILL SWITCH] ARMADO AUTOMATICAMENTE | motivo=", motivo,
            " | entradas BLOQUEADAS ate reiniciar o EA",
            " | rasto=", XAI_KS_AUTO_FILE,
            " | o ficheiro do interruptor NAO foi escrito (apaga-lo nao rearma esta via)");

      // P1.3789: sem isto o Verificar() imprimia a SEGUNDA linha do mesmo
      // armamento 0,16 s depois (medido 10:37:25.137 e 10:37:25.300).
      g_ks.ultimoLog = TimeLocal();
   }

   //--- veredicto unico. Devolve true quando as entradas devem parar.
   //    fechar = autoriza o fecho de posicoes quando pedido.
   static bool Verificar(const long magic, const bool fechar)
   {
      if(!Ativo())
         return(false);

      if(fechar && (g_ks.autoArmado || g_ks.fecharTudo))
         FecharTudo(magic);

      if(g_ks.ultimoLog == 0 ||
         (TimeLocal() - g_ks.ultimoLog) >= XAI_KS_AVISO_SEC)
        {
         g_ks.ultimoLog = TimeLocal();
         Print("[KILL SWITCH] ARMADO | ficheiro=", XAI_KS_FILE,
               " | origem=", (g_ks.autoArmado ? "AUTOMATICO:" + g_ks.motivoAuto : "MANUAL"),
               " | fechar_tudo=", ((g_ks.autoArmado || g_ks.fecharTudo) ? "SIM" : "NAO"),
               " | fechadas_sessao=", IntegerToString(g_ks.fechados),
               (g_ks.autoArmado
                  ? " | entradas BLOQUEADAS (origem AUTOMATICA: so reiniciar o EA rearma | rasto=" + XAI_KS_AUTO_FILE + ")"
                  : " | entradas BLOQUEADAS (apagar o ficheiro para rearmar)"));

        }

      return(true);
   }

   //--- v1.2.278: publica o motivo do ultimo armamento AUTOMATICO desta maquina.
   //    Sem isto, um EA que parou sozinho ha duas sessoes arranca LIVRE e cala
   //    a unica informacao que explica o que aconteceu.
   //--- idade em texto curto: dias/horas ou horas/minutos
   static string IdadeTexto(const long seg)
   {
      if(seg < 0)
         return("desconhecida");

      long h = seg / 3600;
      long m = (seg % 3600) / 60;

      if(h >= 24)
         return(StringFormat("%dd%02dh", (int)(h / 24), (int)(h % 24)));

      return(StringFormat("%dh%02dm", (int)h, (int)m));
   }

   //--- P1.3810: a assinatura do ultimo relatorio publicado vive em disco.
   static bool RelatorioJaPublicado(const double assinatura)
   {
      int h = FileOpen(XAI_KS_VISTO_FILE, FILE_READ | FILE_TXT | FILE_ANSI |
                       FILE_SHARE_READ | FILE_SHARE_WRITE);

      if(h == INVALID_HANDLE)
         return(false);

      string t = "";

      while(!FileIsEnding(h))
         t += FileReadString(h);

      FileClose(h);

      StringReplace(t, " ", "");

      return(MathAbs(StringToDouble(t) - assinatura) < 0.5);
   }

   static void MarcarRelatorioPublicado(const double assinatura)
   {
      int h = FileOpen(XAI_KS_VISTO_FILE, FILE_WRITE | FILE_TXT | FILE_ANSI |
                       FILE_SHARE_READ | FILE_SHARE_WRITE);

      if(h == INVALID_HANDLE)
         return;

      FileWriteString(h, DoubleToString(assinatura, 0));
      FileClose(h);
   }

   //--- v1.2.316 (P1.3809): o relatorio antigo dizia "ARMADO ... entradas
   //    BLOQUEADAS" sem dizer quando foi escrito nem se ainda valia. MEDIDO
   //    09/12/2026: em 53 dos 84 arranques o journal publicou, no MESMO
   //    arranque, "estado no arranque | LIVRE" e a seguir
   //    "efeito=entradas BLOQUEADAS"; e 39 das 84 linhas re-anunciavam um
   //    relatorio de 07/12. Publica so o que prova: data de escrita, idade,
   //    vigencia lida de Ativo(), estado de agora, e o texto com "efeito="
   //    renomeado para "efeito_na_altura=". Uma vez por relatorio distinto (marcador em disco: ver P1.3810).
   static void PublicarRelatorioAnterior()
   {
      if(!FileIsExist(XAI_KS_AUTO_FILE))
         return;

      long escrito = FileGetInteger(XAI_KS_AUTO_FILE, FILE_MODIFY_DATE);

      int h = FileOpen(XAI_KS_AUTO_FILE, FILE_READ | FILE_TXT | FILE_ANSI |
                       FILE_SHARE_READ | FILE_SHARE_WRITE);

      if(h == INVALID_HANDLE)
         return;

      string txt = "";

      while(!FileIsEnding(h))
         txt += FileReadString(h) + " ";

      FileClose(h);

      // A nota do ficheiro fala de OUTRO ficheiro; a linha ja publica o
      // estado real deste arranque. Cortada para nao dizer duas vezes.
      int pNota = StringFind(txt, "nota=");
      if(pNota > 0)
         txt = StringSubstr(txt, 0, pNota);

      StringReplace(txt, "efeito=entradas BLOQUEADAS",
                    "efeito_na_altura=entradas BLOQUEADAS");

      if(StringLen(txt) > 250)
         txt = StringSubstr(txt, 0, 250) + " ...";

      // Uma linha por relatorio distinto: a assinatura muda quando o
      // ficheiro e reescrito (data de escrita) ou muda de tamanho. O marcador
      // fica em disco porque o GlobalVariable nao chegou a segunda chart
      // (medido 23:10:13.407 e .617, a mesma assinatura duas vezes).
      double assinatura = (double)escrito * 1000.0 + (double)StringLen(txt);

      if(RelatorioJaPublicado(assinatura))
         return;

      MarcarRelatorioPublicado(assinatura);

      Print("[KILL SWITCH] relatorio antigo | ficheiro=", XAI_KS_AUTO_FILE,
            " | escrito=", (escrito > 0 ? TimeToString((datetime)escrito, TIME_DATE | TIME_MINUTES)
                                          : "desconhecido"),
            " | idade=", IdadeTexto(escrito > 0 ? (long)(TimeLocal() - escrito) : -1),
            " | vigente=", (Ativo() ? "SIM" : "NAO"),
            " | estado_agora=", Estado(),
            " | declarado=", txt);
   }

   //--- texto para painel/journal de arranque
   static string Estado()
   {
      if(!Ativo())
         return("LIVRE (sem " + XAI_KS_FILE + ")");

      return(StringFormat("ARMADO | origem=%s | fechar_tudo=%s | fechadas=%d",
                          (g_ks.autoArmado ? "AUTOMATICO" : "MANUAL"),
                          ((g_ks.autoArmado || g_ks.fecharTudo) ? "SIM" : "NAO"),
                          g_ks.fechados));
   }
};

#endif // XAI_KILL_SWITCH_MQH
//+------------------------------------------------------------------+
