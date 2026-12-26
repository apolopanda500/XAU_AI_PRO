#ifndef __XAI_STALENESS_GUARD_MQH__
#define __XAI_STALENESS_GUARD_MQH__
//+------------------------------------------------------------------+
//|                                            Core/StalenessGuard.mqh|
//|                XAU_AI_PRO - F2.9: cotacao velha nao opera         |
//+------------------------------------------------------------------+
// F2.9 do PLANO_10_10 (fase F2, BLOQUEANTE para conta real):
//   "Deteccao de desconexao/freeze | ultima cotacao velha -> nao opera"
//
// DUAS DECISOES ESTAO GRAVADAS AQUI (D-029 e D-064):
//
// 1) RELOGIO. A referencia e TimeTradeServer(), a MESMA escala de MqlTick.time,
//    com TimeCurrent() apenas como recurso final. TimeCurrent() congela quando
//    o feed morre: medir um relogio parado contra outro relogio parado da
//    sempre idade ~0, ou seja dava "cotacao fresca" exactamente no freeze que
//    este guarda existe para apanhar.
//
// 2) LIMITE. Nao e uma constante escondida no codigo: vem das inputs
//    EnableStaleDataGuard / MaxSymbolTickAgeSec (Core/Config.mqh), que ja eram
//    a fonte de verdade do SymbolDataFresh() do MarketScanner. Duas respostas
//    diferentes para a mesma pergunta era o defeito. O OnInit chama
//    CStalenessGuard::Configurar() e o valor passa a ser UM so em todo o EA.
//    Sem essa chamada (por exemplo num script de medicao) fica o valor de
//    recurso XAI_STALE_MAX_SEC.

// Valor de recurso: quando ninguem chamou Configurar() e como limite minimo
// aceitavel quando a input chega a zero.
#ifndef XAI_STALE_MAX_SEC
   #define XAI_STALE_MAX_SEC 120
#endif

// Estado deste programa compilado. Prefixo g_xaiStale para nao colidir com
// nenhuma global do EA.
bool g_xaiStaleAtivo  = true;
int  g_xaiStaleLimite = XAI_STALE_MAX_SEC;

class CStalenessGuard
  {
public:
   // Chamado uma vez no OnInit. limiteSegundos <= 0 mantem o valor de recurso.
   static void Configurar(const bool ativo, const int limiteSegundos)
     {
      g_xaiStaleAtivo = ativo;

      if(limiteSegundos > 0)
         g_xaiStaleLimite = limiteSegundos;
     }

   static bool Ativo()
     {
      return(g_xaiStaleAtivo);
     }

   static int Limite()
     {
      return(g_xaiStaleLimite);
     }

   // Idade do ultimo tick em segundos. -1 = nao foi possivel medir.
   static int IdadeSegundos(const string symbol)
     {
      if(symbol == "")
         return(-1);

      MqlTick cotacao;

      if(!SymbolInfoTick(symbol, cotacao))
         return(-1);

      if(cotacao.time <= 0)
         return(-1);

      datetime agora = TimeTradeServer();

      if(agora <= 0)
         agora = TimeCurrent();

      if(agora <= 0)
         return(-1);

      long idade = (long)agora - (long)cotacao.time;

      if(idade < 0)
         idade = 0;   // carimbo no futuro: feed adiantado, nao e motivo de veto

      return((int)idade);
     }

   // Fail-closed: sem leitura de tick tambem nao opera.
   static bool CotacaoVelha(const string symbol)
     {
      if(!g_xaiStaleAtivo)
         return(false);   // a input desligou a verja: nao veta

      if(g_xaiStaleLimite <= 0)
         return(false);

      int idade = IdadeSegundos(symbol);

      if(idade < 0)
         return(true);

      return(idade > g_xaiStaleLimite);
     }

   //--------------------------------------------------
   // v1.2.249 (30/11/2026) - MERCADO FECHADO NAO E AVARIA
   //--------------------------------------------------
   // MEDIDO em 30/11/2026 10:16 no grafico USDBRL (CHART12 do perfil
   // XAI_FROTA13): "[TRADE BLOCK] COTACAO VELHA (timer) | USDBRL |
   // idade=231380s | limite=900s". 231 380 s = 64 h, exactamente o fim de
   // semana: o USDBRL nao tem sessao sabado/domingo, logo o preco PARADO era
   // o comportamento correcto do servidor, nao um feed quebrado. As 10:30:29
   // do mesmo dia a linha seguinte foi "COTACAO VOLTOU | idade=0s" - a sessao
   // de segunda abriu. Nada estava avariado e o jornal dizia o contrario.
   //
   // O guarda continua a VETAR (fail-closed, ver CotacaoVelha): preco parado
   // nao opera, aberto ou fechado. O que muda e' a LEITURA do evento - quem
   // chama passa a distinguir "sessao encerrada" (esperado) de "feed parado
   // com a sessao aberta" (avaria) e so a segunda e' [TRADE BLOCK].
   //
   // Devolve TRUE quando nao ha informacao de sessoes (corretora que nao
   // publica horarios): nesse caso nunca se afirma "fechado" e a avaria
   // continua a ser reportada como antes. Fail-safe, nao fail-silent.
   static bool MercadoAberto(const string symbol)
     {
      if(symbol == "")
         return(true);

      datetime agora = TimeTradeServer();

      if(agora <= 0)
         agora = TimeCurrent();

      if(agora <= 0)
         return(true);   // sem relogio nao se afirma que esta fechado

      MqlDateTime relogio;
      TimeToStruct(agora, relogio);

      ENUM_DAY_OF_WEEK dia = (ENUM_DAY_OF_WEEK)relogio.day_of_week;

      long segundoDoDia = (long)relogio.hour * 3600 + (long)relogio.min * 60 + (long)relogio.sec;

      //--------------------------------------------------
      // v1.2.360 (26/12/2026) - O FAIL-SAFE ERA POR DIA, NAO POR SEMANA
      //--------------------------------------------------
      // MEDIDO em 26/12/2026 22:34 (sabado, hora do servidor) com a sonda
      // Scripts/XAI_ProbeSessoes.mq5 no grafico GOLD: SymbolInfoSessionTrade
      // devolve sessao em TODOS os dias 1..5 (01:02-23:58) e ZERO nos dias 0
      // e 6. A leitura anterior contava sessoes SO do dia corrente; num
      // sabado a contagem dava 0 e o guarda caia no fail-safe "a corretora
      // nao publica horarios" e devolvia TRUE, isto e, "mercado ABERTO".
      //
      // Efeito medido desse TRUE: o timer do EA tentava reanimar o feed do
      // GOLD de 60 em 60 segundos durante todo o fim de semana - com a
      // cotacao em idade=182086s (ultimo tick sexta 19:59:59) - e publicava
      // "[FEED] REANIMACAO FALHOU (timer)" a cada 30 min. O preco parado era
      // o comportamento CORRECTO do servidor, e o journal dizia avaria.
      //
      // A distincao correcta e' por SEMANA: se a corretora publica horarios
      // em ALGUM dia, entao um dia sem sessao e' mercado FECHADO - nao
      // ausencia de informacao. O fail-safe continua a existir para a
      // corretora que nao publica horario nenhum.
      //
      // Nenhum veto muda: CotacaoVelha continua a barrar a entrada com a
      // sessao aberta ou fechada (ver OnTick). Muda o que o journal diz e
      // se vale a pena pedir cotacoes ao servidor.
      bool corretoraPublicaHorarios = false;

      for(int diaSemana = 0; diaSemana < 7 && !corretoraPublicaHorarios; diaSemana++)
        {
         datetime inicioSemana = 0;
         datetime fimSemana    = 0;

         if(SymbolInfoSessionTrade(symbol, (ENUM_DAY_OF_WEEK)diaSemana, 0, inicioSemana, fimSemana))
            corretoraPublicaHorarios = true;
        }

      for(uint indice = 0; indice < 8; indice++)
        {
         datetime inicio = 0;
         datetime fim    = 0;

         if(!SymbolInfoSessionTrade(symbol, dia, indice, inicio, fim))
            break;

         long de  = (long)inicio % 86400;
         long ate = (long)fim    % 86400;

         if(de < 0)  de  += 86400;
         if(ate < 0) ate += 86400;

         // Sessao que atravessa a meia-noite (ex.: 22:00 -> 02:00).
         if(ate <= de)
           {
            if(segundoDoDia >= de || segundoDoDia < ate)
               return(true);
           }
         else
           if(segundoDoDia >= de && segundoDoDia < ate)
              return(true);
        }

      if(!corretoraPublicaHorarios)
         return(true);   // sem horarios em NENHUM dia: nao se afirma "fechado"

      return(false);     // ha horarios e nenhum contem a hora actual
     }

   //--------------------------------------------------
   // v1.2.249 (30/11/2026) - REANIMACAO ACTIVA DO FEED
   //--------------------------------------------------
   // Ate aqui o guarda apenas VETAVA. Um simbolo com a sessao aberta e o
   // preco parado ficava parado para sempre: o OnTick nao corre sem tick,
   // portanto nada voltava a pedir cotacoes ao servidor por iniciativa do EA.
   // SymbolSelect renova a subscricao e CopyRates forca o terminal a pedir
   // historico recente - as duas accoes que, do lado do programa, fazem o
   // terminal voltar a falar com o servidor sobre aquele simbolo.
   //
   // Nao negocia, nao altera risco e nao mexe em posicoes: so pede dados.
   // Devolve TRUE quando o tick passou a estar dentro do limite.
   static bool Reanimar(const string symbol)
     {
      if(symbol == "")
         return(false);

      SymbolSelect(symbol, true);

      MqlRates velas[];
      CopyRates(symbol, PERIOD_M5, 0, 3, velas);

      int idade = IdadeSegundos(symbol);

      if(idade < 0)
         return(false);

      if(g_xaiStaleLimite <= 0)
         return(true);

      return(idade <= g_xaiStaleLimite);
     }

   static string Diagnostico(const string symbol)
     {
      int idade = IdadeSegundos(symbol);

      if(idade < 0)
         return(StringFormat("%s | sem leitura de tick (SymbolInfoTick falhou) | limite=%ds", symbol, g_xaiStaleLimite));

      return(StringFormat("%s | idade=%ds | limite=%ds", symbol, idade, g_xaiStaleLimite));
     }
  };

#endif // __XAI_STALENESS_GUARD_MQH__
