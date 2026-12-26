//+------------------------------------------------------------------+
//|                                              EventLock.mqh       |
//|                               F4 - Lock global de escrita        |
//|                                            XAU_AI_PRO v1.2.9     |
//+------------------------------------------------------------------+
// F4 - LOCK GLOBAL DE ESCRITA
//
// Serializa a escrita concorrente em arquivos compartilhados do
// terminal (forward_test_events.csv, full_audit.csv, audit_log.csv).
// Usado pelas 11 instancias do EA (1 por grafico/simbolo) e por
// qualquer modulo que grave eventos/auditoria.
//
// Mecanismo: GlobalVariable do terminal + GlobalVariableSetOnCondition
// (CAS atomico) + TTL anti-orfao. O lock NAO e a serializacao em si:
// a serializacao acontece quando o escritor mantem o lock durante
// TODO o ciclo seek->write->flush. Nenhuma outra variavel global.
//
// PRINCIPIO: nunca bloqueia/interrompe a execucao por mais de ~1.2 s
// (EV_LOCK_RETRIES x Sleep(1): ~1.2 s, porque o Sleep(1) do Windows vale
// ~15,6 ms e nao 1 ms). Se nao conseguir, retorna false e o
// chamador decide (conta drop, nunca corrompe o arquivo).
//
// v1.2.231 (24/11/2026) - P1.3662: O TTL DE 2 s ERA O QUE DEIXAVA DUAS
// INSTANCIAS ESCREVEREM AO MESMO TEMPO
//
// MEDIDO em 24/11/2026 no Files\Data\forward_test_events.csv (14 720 218
// bytes, 65 688 linhas): 1 192 linhas malformadas (1,8%). As amostras nao
// sao lixo aleatorio, sao o resultado de DOIS escritores no MESMO offset:
//   "NE"                                    -> cauda de "ONLINE"
//   "VALID_LOT"                             -> cauda de um campo de estado
//   "mode=live chart=XRPUSD,ONLINE"         -> pedaco de uma linha alheia
//   "2026.11.23 21:08:572026.11.23 21:08:57,SYSTEM_START,Nvidia,..."
//                                           -> dois registos concatenados
// O FileOpen+FileSeek(END)+FileWrite+FileFlush+FileClose de cada instancia
// mantem o SEU ponteiro: se duas escrevem no mesmo instante, a segunda
// comeca exactamente onde a primeira comecou e sobrepoe-se-lhe. O lock
// existe desde a F4, logo o que falha e a EXCLUSIVIDADE, nao a escrita.
//
// Duas causas medidas por leitura do codigo:
//  (1) A IDADE DO LOCK ERA CALCULADA COM UM RELOGIO QUE PODE NAO SER O DO
//      GlobalVariableTime(): TimeCurrent() e hora do SERVIDOR do broker e
//      GlobalVariableTime() devolve a hora do ultimo Set() da variavel
//      global. Se os dois relogios nao coincidirem (a conta 420750145 tem
//      o servidor 5 h a frente do computador: 00:49 do servidor = 19:49
//      local), TimeCurrent()-touched vale ~18 000 s em cada leitura, ou
//      seja SEMPRE acima do TTL: qualquer instancia a espera "rouba" o lock
//      a quem o detem, legitimamente detido ou nao. Com uma janela de
//      escrita de ~1 ms e 5-6 instancias a emitir, a probabilidade de
//      sobreposicao cai na ordem dos 1-2% - o mesmo 1,8% medido no CSV.
//  (2) O MESMO lock e usado pelo Monitoring/TradeLogger.mqh, que o segura
//      enquanto chama GetATR/GetADX/GetRSI (CopyBuffer + CopyRates de 290
//      barras por simbolo estrangeiro). Essa seccao e ordens de grandeza
//      mais longa do que uma escrita de evento, logo um TTL curto expira-a
//      a meio e entrega o lock a outra instancia.
//
// CORRECAO (nenhum valor, lote, alvo, stop, spread, preco, RR, regra de
// entrada ou de saida, ou parametro de risco e tocado: muda apenas QUANDO
// o lock pode ser roubado e o que acontece a quem ja nao o detem):
//  (a) A idade passa a ser o MENOR desvio entre os dois relogios
//      (EventLockAgeSec). Assim o lock so e declarado orfao quando NENHUM
//      relogio o considera recente, e o resultado e o mesmo quer o
//      GlobalVariableTime use hora local quer use hora de servidor.
//  (b) TTL de 2 s para 10 s: uma escrita de evento dura milissegundos e a
//      seccao do TradeLogger dura o que durarem os indicadores; 10 s fica
//      acima de qualquer das duas e muito abaixo de um bloqueio eterno.
//  (c) O lock passa a ser REENTRANTE por profundidade. Antes, uma
//      aquisicao aninhada punha g_ev_lock_token a 0.0 e o Release do dono
//      deixava de o libertar: o lock ficava preso, o TTL expirava-o e dois
//      escritores passavam a estar dentro ao mesmo tempo.
//  (d) Quem escreve volta a confirmar a POSSE do lock imediatamente antes
//      do FileWrite (EventLockOwned). Se o token mudou, a escrita e
//      abandonada em vez de sobrepor a linha de outra instancia.
//====================================================================

// v1.2.232 (24/11/2026) - P1.3663: O P1.3662 TROCOU A CORRUPCAO POR PERDA
//
// MEDIDO no arranque de 24/11/2026 as 21:11:26 (5 graficos a subir em
// simultaneo, build v1.2.231, conta 420750145), no journal do expert:
//   [EVENT] DROP | SYSTEM_START       | total_dropped=1 | timeouts=1   (Nvidia)
//   [EVENT] DROP | SYSTEM_START       | total_dropped=1 | timeouts=1   (BTCUSD)
//   [EVENT] DROP | FORWARD_TEST_START | total_dropped=2 | timeouts=2   (BTCUSD)
//   [EVENT] DROP | FORWARD_TEST_START | total_dropped=2 | timeouts=2   (Nvidia)
//   [EVENT] DROP | SYSTEM_START       | total_dropped=1 | timeouts=1   (GOLD)
//   [EVENT] DROP | FORWARD_TEST_START | total_dropped=2 | timeouts=2   (GOLD)
// Ou seja 5 de 7 marcadores de arranque perdidos: o CSV fica sem as linhas
// SYSTEM_START/FORWARD_TEST_START de GOLD, Nvidia e BTCUSD, que sao
// exactamente as linhas com que o agregador Python segmenta o forward.
//
// CAUSA: o comentario original supunha "EV_LOCK_RETRIES x 1ms = ~20ms",
// mas no Windows o Sleep(1) e arredondado ao tick do scheduler e vale
// ~15,6 ms. As 20 tentativas davam ~312 ms de paciencia, menos do que o
// dono do lock demora a fazer FileSeek+FileWrite+FileFlush num CSV de
// 14 MB. O TryLock estava correcto; a espera e que era curta.
//
// CORRECAO: EV_LOCK_RETRIES de 20 para 80 (~1,2 s de paciencia no pior
// caso). O custo e zero no caminho normal, porque a primeira tentativa
// ganha sempre que o lock esta livre; so se paga quando ha contencao real.
// O TTL de 10 s continua a ser o tecto absoluto: um lock orfao e roubado
// ao fim de 10 s e nunca se espera por ele mais do que isso.
// Nenhum limite, lote, alvo, stop, spread, preco, RR, regra de entrada ou
// de saida, ou parametro de risco e alterado.
//====================================================================

#ifndef EVENT_LOCK_MQH
#define EVENT_LOCK_MQH

#define EV_LOCK_NAME        "XAI_PRO_EVENT_LOCK"
// v1.2.234 - P1.3665: 10 s -> 5 s. A seccao critica que resta (depois de o
// P1.3664 tirar as leituras de indicador do TradeLogger) e apenas
// FileOpen+FileSeek+FileWrite+FileFlush+FileClose, de milissegundos. Com 5 s
// o orfao e roubado DENTRO da paciencia de arranque (400 x ~15,6 ms = ~6,2 s),
// que com 10 s ficava de fora - foi exactamente o que se mediu em GOLD/BTCUSD.
#define EV_LOCK_TTL_SEC     5
#define EV_LOCK_RETRIES     80
// v1.2.233 - P1.3664: paciencia maior, mas SO durante o arranque (OnInit).
// Em OnTick continua a ser EV_LOCK_RETRIES (~1,2 s): um marcador perdido no
// arranque estraga a segmentacao do forward, mas um atraso de ~6 s a meio de
// um tick estragaria a gestao da posicao.
#define EV_LOCK_RETRIES_INIT 400

double g_ev_lock_token      = 0.0;   // token desta instancia (0 = livre)
int    g_ev_lock_contention = 0;    // tentativas extras necessarias (contencao)
int    g_ev_lock_timeouts   = 0;    // aquisicoes que falharam (drop / skip)
int    g_ev_lock_retries    = EV_LOCK_RETRIES; // v1.2.233: paciencia em vigor

// v1.2.234 - P1.3665: detentor observado por ESTA instancia.
// s_ev_holdToken recebe o valor que a variavel global tem quando a vemos
// presa; s_ev_holdSince guarda o instante (TimeLocal) em que esse valor
// passou a ser observado. Se o valor NAO mudar durante EV_LOCK_TTL_SEC,
// nenhum escritor vivo o largou nesse intervalo: o detentor esta morto.
// Nenhum relogio da API e consultado para esta prova.
static double   s_ev_holdToken = 0.0;
static datetime s_ev_holdSince = 0;
int    g_ev_lock_stolen     = 0;    // reclamacoes de orfao aceites (observabilidade)
// v1.2.289 (09/12/2026) - P1.3783: o texto dizia ROUBADO e saia a cada ~30 s.
// O que aqui se mede e um GlobalVariableSetOnCondition ACEITE sobre um token
// que ficou parado >= EV_LOCK_TTL_SEC, isto e, um dono que NAO renovou: o codigo
// nao mede roubo nem intencao, e "roubado" afirmava as duas coisas. A linha
// repetia-se por instancia e vinha sempre seguida de
// "[EVENT] DROP | lock perdido antes da escrita". Passa a RECLAMADO, com o
// criterio medido escrito na frase, throttle de 10 minutos (a primeira
// ocorrencia sai sempre) e contador desde o arranque. Nada da eleicao, do TTL,
// do CAS ou do backoff mudou.
static datetime s_ev_lockNoticeAt  = 0;   // ultima reclamacao publicada (TimeLocal)
static int      s_ev_lockReclaimed = 0;   // reclamacoes de orfao desde o arranque
int    g_ev_lock_recriada   = 0;    // v1.2.236: variavel ausente recriada (erro 4202)

// v1.2.235 - P1.3666: rotacao do detentor vista por ESTA instancia.
// Conta as vezes em que o token observado mudou durante uma espera. Se o
// valor saltar de token em token a cada volta, nenhum detentor vive o
// suficiente para ser declarado orfao e a espera inteira e gasta em
// colisoes: e a medida que separa orfao de starvation.
int    g_ev_lock_switches   = 0;

// v1.2.235 - P1.3666: semente do jitter do backoff. Cada instancia arranca
// com a fraccao do proprio token (ChartID + tick), portanto dois graficos
// nunca desviam para o mesmo lado. O passo e o numero de ouro, para a
// sequencia nao repetir a cada poucas voltas.
static double s_ev_jitterSeed = 0.0;
static bool   s_ev_jitterInit = false;

// v1.2.231 - P1.3662: profundidade de aquisicao desta instancia.
// 0 = nao detem | 1 = detem | >1 = aquisicoes aninhadas
static int  s_ev_lockDepth        = 0;
static bool s_ev_lockVarGarantida = false;

//--------------------------------------------------
// TOKEN UNICO DESTA INSTANCIA
//--------------------------------------------------
double EventLockBuildToken()
{
   // v1.2.301 - P1.3794: O TOKEN NAO ERA UNICO E O CRITERIO DE ORFAO POR
   // OBSERVACAO HERDOU ESSE DEFEITO. MEDIDO em 09/12/2026 17:25:00.768 e
   // 17:25:01.591 (conta demo 1302510369, BTCUSD e ETHUSD M15, hora LOCAL):
   // a mesma variavel global alternou de dono e 2 ms e 25 ms depois o
   // outro grafico escreveu "[EVENT] DROP | lock perdido antes da escrita" -
   // isto e, o dono RECLAMADO estava vivo e a escrever. Causa: ChartID()
   // vale ~1,2e14 e um double so distingue 6 bits de fraccao nessa magnitude,
   // portanto o token (ChartID + tick/1e6) tinha apenas 64 valores distintos
   // (o journal mostra .468750 = 30/64 nas duas instancias) e voltava a
   // repetir-se; com o MESMO valor repetido o observador nao refrescava
   // s_ev_holdSince e ao fim de EV_LOCK_TTL_SEC declarava orfao um dono que
   // estava a escrever. O token passa a ser INTEIRO e unico por aquisicao:
   // instancia no multiplo de 1e6 e numero de serie no resto; fica abaixo de
   // 2^53 (9,0e15), logo exacto em double e sem quantizacao.
   static uint s_ev_tokenSerial = 0;
   s_ev_tokenSerial++;
   double token = (double)((ChartID() % 999983) + 1) * 1000000.0 +
                  (double)(s_ev_tokenSerial % 1000000);
   // v1.2.301 - P1.3794: o tick do relogio saiu do token (ver bloco acima):
   // era exactamente ele que se perdia na quantizacao do double em 1,2e14.

   if(token <= 0.0)
      token = 1.0;   // v1.2.301: inalcancavel - o token acima e sempre >= 1e6

   return token;
}

//--------------------------------------------------
// IDADE DO LOCK (v1.2.231 - P1.3662)
//
// TimeCurrent() e a hora do servidor do broker; TimeLocal() e a do
// computador; GlobalVariableTime() devolve a hora do ultimo Set() da
// variavel global e o MQL5 nao documenta qual dos dois relogios usa.
// Devolver o MENOR desvio entre os dois garante que o lock so e
// considerado orfao quando nenhum relogio o ve como recente - verdadeiro
// em qualquer dos casos, e nunca rouba um lock legitimamente detido.
//--------------------------------------------------
long EventLockAgeSec(const datetime touched)
{
   if(touched <= 0)
      return(0);

   long dServidor = (long)TimeCurrent() - (long)touched;
   long dLocal    = (long)TimeLocal()   - (long)touched;

   if(dServidor < 0)
      dServidor = -dServidor;

   if(dLocal < 0)
      dLocal = -dLocal;

   return(dServidor < dLocal ? dServidor : dLocal);
}

//--------------------------------------------------
// POSSE (v1.2.231 - P1.3662)
//
// true somente se o valor actual da variavel global ainda for o token
// desta instancia. Um roubo por TTL, um Release alheio ou uma escrita
// aninhada que tenha apagado o token passam a ser DETECTAVEIS: quem vai
// escrever pergunta antes e desiste, em vez de sobrepor a linha de outra
// instancia no ficheiro.
//--------------------------------------------------
bool EventLockOwned()
{
   if(g_ev_lock_token <= 0.0)
      return(false);

   return(GlobalVariableGet(EV_LOCK_NAME) == g_ev_lock_token);
}

//--------------------------------------------------
// ACQUIRE - CAS atomico + TTL anti-orfao
//--------------------------------------------------
//--------------------------------------------------
// PACIENTE - v1.2.233 - P1.3664
//
// Define quantas tentativas de aquisicao cada evento espera. O arranque usa
// EV_LOCK_RETRIES_INIT (~6 s) porque os 5 graficos sobem no mesmo instante e
// so um escreve de cada vez; fora do arranque fica EV_LOCK_RETRIES (~1,2 s),
// para nao atrasar a gestao de posicao num tick.
//--------------------------------------------------
void EventLockPatience(const int retries)
{
   g_ev_lock_retries = (retries > 0 ? retries : EV_LOCK_RETRIES);
}

bool EventLockAcquire()
{
   // v1.2.231 - P1.3662: REENTRANTE. Se esta instancia ja detem o lock,
   // nao tenta outra vez nem apaga o proprio token (era o que prendia o
   // lock para sempre quando havia aquisicao aninhada).
   if(g_ev_lock_token > 0.0 && EventLockOwned())
     {
      s_ev_lockDepth++;
      return(true);
     }

   s_ev_lockDepth = 0;

   datetime touched = 0;
   double token = EventLockBuildToken();
   g_ev_lock_token = 0.0;

   // Garante existencia da var (idempotente entre instancias).
   // v1.2.231 - P1.3662: so na PRIMEIRA aquisicao de cada instancia.
   // Antes corria em cada tentativa: um GlobalVariableCheck que devolvesse
   // false a meio de outra instancia deter o lock fazia o Set(0.0) apagar
   // o token alheio e libertar o lock a força.
   // v1.2.237 - P1.3668: ESTA INSTANCIA NAO ESCREVE 0.0 PARA
   // GARANTIR QUE A VARIAVEL EXISTE. MEDIDO no arranque simultaneo
   // dos 5 graficos as 22:07:23.861 (build v1.2.236): BTCUSD
   // adquiriu o lock (depth=1, contention=0, timeouts=0) e 60 ms
   // depois ja nao era dono. Um GlobalVariableSet(0.0) de OUTRA
   // instancia apaga o token de quem o detem nesse instante, e essa
   // escrita existia aqui e na auto-cura do P1.3667. A criacao da
   // variavel passa a ser feita a partir do erro do proprio CAS
   // (ver abaixo): se a variavel nao existir, nao ha detentor a
   // respeitar e a instancia toma-a com o SEU token, nunca com 0.0.
   s_ev_lockVarGarantida = true;

   // v1.2.235 - P1.3666: relogio de parede desta espera, para a linha
   // LOCK DISPUTA medir tempo real e nao numero de tentativas.
   uint msInicio = GetTickCount();

   // v1.2.235 - P1.3666: semente do jitter por instancia (fraccao do
   // token). ChartID diferente -> semente diferente -> desvio diferente.
   if(!s_ev_jitterInit)
     {
      s_ev_jitterSeed = token - MathFloor(token);
      s_ev_jitterInit = true;
     }

   // v1.2.236 - P1.3667: ultima observacao crua do lock. A linha LOCK DISPUTA
   // passa a publicar estes valores em vez de os inferir.
   double ultimoCur    = 0.0;
   long   ultimaIdade  = 0;
   int    ultimoErrCas = 0;

   for(int attempt = 0; attempt < g_ev_lock_retries; attempt++)
     {
      // Tenta obter o lock (0 -> token unico) de forma atomica
      if(GlobalVariableSetOnCondition(EV_LOCK_NAME, token, 0.0))
        {
         g_ev_lock_token = token;
         s_ev_lockDepth = 1;
         if(attempt > 0)
            g_ev_lock_contention++;
         return true;
        }

      // v1.2.236 - P1.3667: o erro do CAS recusado separa lock OCUPADO
      // (o valor mudou) de variavel INEXISTENTE (erro 4202). No segundo
      // caso nao existe detentor nenhum a respeitar: a variavel e recriada
      // livre e a tentativa repete. Recriar uma variavel ausente nunca
      // liberta nem rouba o lock de outra instancia.
      ultimoErrCas = GetLastError();
      if(ultimoErrCas == ERR_GLOBALVARIABLE_NOT_FOUND)
        {
         // v1.2.238 - P1.3669: CRIAR NAO E ADQUIRIR, E A
         // AUTO-CURA TAMBEM PODE SOBREPOR UM TOKEN VIVO.
         // MEDIDO no arranque simultaneo dos 5 graficos as
         // 22:09:30.916 (build v1.2.237): 10 marcadores de 10
         // escritos e zero DISPUTA, mas ficou um [EVENT] DROP |
         // lock perdido antes da escrita | SYSTEM_START | BTCUSD |
         // contention=1 | timeouts=0. contention=1 diz que a
         // aquisicao nao foi ganha na primeira tentativa: foi
         // ganha pelo ramo de auto-cura, e o token dessa
         // instancia foi de seguida substituido pela auto-cura
         // de OUTRA instancia que viu a variavel ausente no mesmo
         // milissegundo. Duas instancias a tomarem a variavel
         // ausente resultam ambas em "adquiri", e a primeira
         // perde a posse antes de escrever.
         // A criacao passa a exigir que a variavel continue
         // AUSENTE no momento da escrita, e quem perde a corrida
         // de criacao NAO devolve adquirido: volta ao CAS.
         if(!GlobalVariableCheck(EV_LOCK_NAME))
           {
            GlobalVariableSet(EV_LOCK_NAME, token);

            if(GlobalVariableGet(EV_LOCK_NAME) == token)
              {
               g_ev_lock_token = token;
               s_ev_lockDepth = 1;
               g_ev_lock_recriada++;

               if(attempt > 0)
                  g_ev_lock_contention++;

               return true;
              }
           }
         // Perdeu a corrida: a variavel ja tem dono. Nao se
         // declara adquirido e a proxima volta do laco espera
         // pelo Release de quem a criou.
        }

      // Lock preso por outra instancia: verifica TTL anti-orfao
      double cur = GlobalVariableGet(EV_LOCK_NAME);
      ultimoCur   = cur;
      touched = GlobalVariableTime(EV_LOCK_NAME);
      ultimaIdade = EventLockAgeSec(touched);

      // v1.2.231 - P1.3662: idade pelo MENOR desvio entre os dois
      // relogios (ver EventLockAgeSec). Antes era TimeCurrent()-touched,
      // que com servidor e computador em fusos diferentes valia horas e
      // roubava o lock em cada leitura.
      //
      // v1.2.234 - P1.3665: o criterio de idade NAO BASTA. Se
      // GlobalVariableGet() ou um GlobalVariableSetOnCondition() recusado
      // (ambos executados a cada volta deste laco) refrescarem o carimbo
      // de GlobalVariableTime(), a idade nunca passa o TTL enquanto houver
      // alguem a sondar o lock, e o orfao de uma instancia morta fica
      // preso para sempre. Medido: 12,576 s de espera em GOLD/BTCUSD sem
      // uma unica aquisicao.
      // Criterio novo, independente de relogio da API: se ESTA instancia
      // observa o MESMO token durante EV_LOCK_TTL_SEC seguidos, nenhum
      // escritor vivo o libertou nesse intervalo - o detentor esta morto.
      // O roubo usa CAS sobre o token OBSERVADO, para que duas instancias
      // que o vejam ao mesmo tempo nao ganhem as duas.
      if(cur <= 0.0)
        {
         s_ev_holdToken = 0.0;
         s_ev_holdSince = 0;
        }
      else
         if(cur != s_ev_holdToken)
           {
            // v1.2.235 - P1.3666: o detentor mudou. Uma troca real
            // (token anterior > 0) conta; a primeira observacao nao.
            if(s_ev_holdToken > 0.0)
               g_ev_lock_switches++;
            s_ev_holdToken = cur;
            s_ev_holdSince = TimeLocal();
           }

      bool orfaoPorIdade      = (cur > 0.0 && EventLockAgeSec(touched) > EV_LOCK_TTL_SEC);
      bool orfaoPorObservacao = (cur > 0.0 && s_ev_holdSince > 0 &&
                                 ((long)TimeLocal() - (long)s_ev_holdSince) >= EV_LOCK_TTL_SEC);

      if(orfaoPorIdade || orfaoPorObservacao)
        {
         if(GlobalVariableSetOnCondition(EV_LOCK_NAME, token, cur))
           {
            g_ev_lock_token = token;
            s_ev_lockDepth = 1;
            g_ev_lock_stolen++;
            if(attempt > 0)
               g_ev_lock_contention++;

            // v1.2.289 (P1.3783): RECLAMADO, o medido na frase, throttle 10 min.
            s_ev_lockReclaimed++;
            datetime agoraReclamo = TimeLocal();
            if(s_ev_lockReclaimed == 1 || s_ev_lockNoticeAt == 0 ||
               (agoraReclamo - s_ev_lockNoticeAt) >= 600)
              {
               s_ev_lockNoticeAt = agoraReclamo;
               Print("[EVENT] LOCK ORFAO RECLAMADO | criterio=",
                     (orfaoPorObservacao ? "observacao" : "idade"),
                     " | CAS aceite sobre token parado >= ", EV_LOCK_TTL_SEC,
                     " s: o dono nao renovou (nao ha prova de intencao)",
                     " | token_anterior=", DoubleToString(cur, 6),
                     " | espera_ms=", IntegerToString((int)(attempt * 15.6)),
                     " | reclamacoes_desde_arranque=", s_ev_lockReclaimed);
              }

            s_ev_holdToken = 0.0;
            s_ev_holdSince = 0;
            return true;
           }
        }

      // v1.2.235 - P1.3666: backoff exponencial com jitter.
      // Sleep(1) no Windows e arredondado ao tick do scheduler (~15,6 ms),
      // portanto 1, 2, 4 e 8 ms valem todos o mesmo e todas as instancias
      // em disputa acordam em FASE. O intervalo cresce 1, 2, 4, 8, 16 ms
      // (teto 16) e leva 0..15 ms de jitter, para as instancias se
      // desencontrarem e o lock encontrar uma janela livre.
      if(attempt < g_ev_lock_retries - 1)
        {
         int esperaMs = 1 << (attempt < 4 ? attempt : 4);

         s_ev_jitterSeed = s_ev_jitterSeed + 0.6180339887498949;
         if(s_ev_jitterSeed >= 1.0)
            s_ev_jitterSeed = s_ev_jitterSeed - 1.0;
         if(s_ev_jitterSeed < 0.0)
            s_ev_jitterSeed = 0.0;

         esperaMs += (int)(s_ev_jitterSeed * 16.0);
         Sleep(esperaMs);
        }
     }

   g_ev_lock_timeouts++;

   // v1.2.235 - P1.3666: a paciencia de arranque esgotou sem aquisicao.
   // Publica trocas de detentor e tempo real para a proxima medicao nao
   // depender de inferencia. Em OnTick (paciencia 80) nao imprime.
   string existeAgora = (GlobalVariableCheck(EV_LOCK_NAME) ? "SIM" : "NAO");
   int    holdSec     = (s_ev_holdSince > 0 ? (int)((long)TimeLocal() - (long)s_ev_holdSince) : 0);

   if(g_ev_lock_retries >= EV_LOCK_RETRIES_INIT)
      Print("[EVENT] LOCK DISPUTA | tentativas=", IntegerToString(g_ev_lock_retries),
            " | trocas=", IntegerToString(g_ev_lock_switches),
            " | espera_ms=", IntegerToString((int)(GetTickCount() - msInicio)),
            " | token_obs=", DoubleToString(ultimoCur, 6),
            " | existe=", existeAgora,
            " | idade_s=", IntegerToString((int)ultimaIdade),
            " | hold_s=", IntegerToString(holdSec),
            " | erro_cas=", IntegerToString(ultimoErrCas),
            " | recriada=", IntegerToString(g_ev_lock_recriada));

   return false;
}

//--------------------------------------------------
// RELEASE - libera somente com o token desta instancia
//--------------------------------------------------
void EventLockRelease()
{
   if(g_ev_lock_token <= 0.0)
      return;

   // v1.2.231 - P1.3662: so liberta quando a profundidade volta a zero.
   if(s_ev_lockDepth > 1)
     {
      s_ev_lockDepth--;
      return;
     }

   GlobalVariableSetOnCondition(EV_LOCK_NAME, 0.0, g_ev_lock_token);
   g_ev_lock_token = 0.0;
   s_ev_lockDepth = 0;
}

//--------------------------------------------------
// STATS - para observabilidade (EventSummary etc.)
//--------------------------------------------------
string EventLockStats()
{
   return StringFormat("Lock | contention=%d | timeouts=%d | depth=%d",
                       g_ev_lock_contention,
                       g_ev_lock_timeouts,
                       s_ev_lockDepth);
}

#endif // EVENT_LOCK_MQH
