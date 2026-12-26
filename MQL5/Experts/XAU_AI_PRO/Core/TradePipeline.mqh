// XAU_AI_PRO v1.2.53
#ifndef TRADEPIPELINE_MQH
#define TRADEPIPELINE_MQH

#include "../Core/SymbolManager.mqh"
#include "../Core/MarketScanner.mqh"
#include "../Indicators/MarketPulse.mqh"   // VIA RAPIDA (29/10/2026)
// v1.2.52 (P1.28): DiagGate para abafar a linha da via rapida.
#include "../Monitoring/DiagGate.mqh"
// P1.83 (v1.2.95): a permissao do proprio programa (MQL_TRADE_ALLOWED) passou
// a decidir quem pode ser dono do pipeline - ver PipelineIsMaster().
#include "../Core/TradeGate.mqh"

//==================================================
// TRADE PIPELINE
// XAU_AI_PRO
// MULTI SYMBOL + DIAGNOSTIC
//==================================================

#define PIPELINE_MASTER_TTL_SEC 180

// v1.2.240 (25/11/2026) - P1.3671: QUEM CONTA COMO "OUTRO DONO VIVO".
// MEDIDO no backtest de 24/11/2026 23:37 (v1.2.239, BTCUSD M5, 3 dias,
// deposito 10 USD, instancia unica): 72 linhas
// "[PIPELINE] STANDBY | esta instancia nao e a dona do pipeline |
// esta=12345 | dono=0" e ZERO [SCANNER], ZERO [SIGNAL], ZERO [GROWTH],
// ZERO trades - o pipeline NUNCA correu, apesar de so existir uma instancia.
// A condicao antiga perguntava apenas "dono != me e batimento recente":
//   (a) com o bastao publicado a 0 (nenhum dono real) ela respondia "ha outro
//       dono vivo" e a instancia recusava-se a si propria para sempre;
//   (b) com o batimento no FUTURO - a idade sai NEGATIVA e por isso sempre
//       "recente" - a mesma coisa, mesmo com o dono morto ha horas.
// Passa a exigir dono POSITIVO, diferente desta instancia, e idade entre 0 e
// o TTL. Um dono real publica sempre o ChartID() (> 0) e um batimento igual
// ao seu TimeLocal(), portanto a eleicao entre graficos vivos nao muda.
bool PipelineOutroDonoVivo(double dono, double me, datetime agora, datetime ultimo)
{
   if(dono <= 0.0)
      return(false);

   if((ulong)dono == (ulong)me)
      return(false);

   long idade = (long)(agora - ultimo);

   if(idade < 0)
      return(false);

   return(idade < PIPELINE_MASTER_TTL_SEC);
}

// Sem este guarda, cada grafico com o EA anexado varre TODOS os simbolos.
// Alem do custo (13 x 11 = 143 pipelines por tick), o latch por vela usa
// PERIOD_CURRENT: o grafico M1 libera nova entrada a cada minuto e o H1 a
// cada hora para o MESMO simbolo, porque a chave do latch inclui o tempo da
// vela do grafico. Uma unica instancia dona resolve os dois problemas.
bool PipelineIsMaster()
{
   if(!EnablePipelineMasterGuard)
      return(true);

   string   key     = "XAI_PRO_PIPE_MASTER_" + IntegerToString((long)AccountInfoInteger(ACCOUNT_LOGIN));
   string   keyBeat = key + "_T";
   double   me      = (double)ChartID();
   datetime agora   = TimeLocal();

   // P1.83 (v1.2.95) - MEDIDO em 02/11/2026 21:50:33: o dono do pipeline era
   // o grafico USDCHF recem-recarregado, com MQL_TRADE_ALLOWED=0. O OnTick do
   // dono sai no portao de negociacao ANTES de chegar ao pipeline, logo NAO
   // varria o mercado; as outras 14 instancias viam um dono vivo e ficavam em
   // STANDBY. Resultado medido: 5 minutos sem uma unica linha [SCANNER],
   // [CENARIO] ou [SIGNAL] e zero operacoes possiveis, embora os 15 graficos
   // estivessem ligados. Um grafico sem permissao de programa nao pode ser
   // dono: devolve o bastao (apaga as duas chaves) e deixa assumir quem
   // consegue realmente negociar. Nao muda nenhuma regra de entrada, risco ou
   // execucao - decide apenas QUEM corre o pipeline.
   if(!CTradeGate::Mql())
     {
      if(GlobalVariableCheck(key) && (ulong)GlobalVariableGet(key) == (ulong)me)
        {
         GlobalVariableDel(key);
         GlobalVariableDel(keyBeat);
        }

      static datetime avisoSemPermissao = 0;

      if((avisoSemPermissao == 0 || (agora - avisoSemPermissao) >= 3600) && LogSessaoPodeImprimir("pipeline_sem_permissao"))
        {
         avisoSemPermissao = agora;

         Print("[PIPELINE] SEM PERMISSAO | esta instancia nao pode ser dona do pipeline | MQL_TRADE_ALLOWED=0 | bastao libertado para uma instancia com permissao | esta=", (long)me);
        }

      return(false);
     }

   if(GlobalVariableCheck(key) && GlobalVariableCheck(keyBeat))
   {
      double   dono   = GlobalVariableGet(key);
      datetime ultimo = (datetime)GlobalVariableGet(keyBeat);

      // Outra instancia viva: fica em standby (nao negocia, nao gerencia).
      if(PipelineOutroDonoVivo(dono, me, agora, ultimo))
         return(false);

      if(dono <= 0.0 || (long)(agora - ultimo) < 0)
        {
         if(DiagGateAllow(_Symbol, "pipeline_bastao_invalido", "TOMA", 3600))
            PrintFormat("[PIPELINE] BASTAO INVALIDO | dono=%.0f | idade=%ds | TTL=%ds | esta instancia assume o pipeline",
                        dono, (long)(agora - ultimo), PIPELINE_MASTER_TTL_SEC);
        }
   }

   // v1.2.239 (24/11/2026) - P1.3670: TOMADA ATOMICA DO BASTAO.
   // MEDIDO em 24/11/2026 23:12:24: BTCUSD (23:12:24.302) e Nvidia
   // (23:12:24.837) publicaram master=SIM no MESMO segundo. A leitura do
   // bastao e a escrita eram dois passos separados: quando o dono anterior
   // estava morto ha mais do que o TTL, duas instancias liam o mesmo estado
   // velho e as duas escreviam o SEU id, ficando as duas donas - e a partir
   // dai o pipeline corria duas vezes por ciclo. A tomada passa a CAS: so
   // troca o bastao quem consegue substituir EXACTAMENTE o valor que leu.
   // Quem perde a corrida fica em STANDBY e volta a tentar no ciclo seguinte.
   double donoAtual = 0.0;

   if(GlobalVariableCheck(key))
      donoAtual = GlobalVariableGet(key);

   //==================================================
   // v1.2.250 (30/11/2026) - P1.3700: A FROTA NAO PODE ELEGER VARIOS DONOS
   //==================================================
   // MEDIDO em 30/11/2026 10:50:25-35, build v1.2.249, perfil XAI_FROTA13
   // (13 graficos, mesmo EA, mesmo MagicNumber). Os 13 arrancaram em 8 s e o
   // bastao do pipeline saltou por EURUSD -> GBPUSD -> USDCAD -> XAUUSD ->
   // USDCHF -> AUDUSD -> USDSGD -> USDJPY -> USDCZK, com [RESUMO] master=SIM
   // publicado por USDSGD, USDJPY e USDCZK no MESMO segundo. Varios donos =
   // o pipeline corre varias vezes por ciclo e o risco por operacao vale
   // varias vezes, porque cada dona abre a sua entrada. CAUSA medida no
   // codigo, dois furos: (a) o portao de "outro dono vivo" exigia a chave E
   // o batimento; quando o batimento ainda nao existia o portao era SALTADO
   // e o CAS seguinte, cujo valor esperado era o proprio id do dono vivo,
   // SUCCEDIA e roubava-lhe o bastao; (b) a criacao do bastao nao e CAS: com
   // o bastao ausente todas as instancias o consideravam livre e cada uma
   // escrevia o seu id, declarando-se dona no mesmo instante.
   // CORRECAO, sem tocar em nenhuma regra de entrada, risco, lote, alvo,
   // stop, spread ou gestao de posicao - muda apenas QUANTAS instancias se
   // julgam donas: (1) dono positivo e batimento ausente e "publicacao em
   // curso" -> STANDBY (com prazo de 30 s para nao travar se o dono morrer a
   // publicar); (2) quem cria o bastao publica o batimento no mesmo instante
   // e so se declara dono num ciclo POSTERIOR, quando a chave ainda diz o seu
   // id - o ultimo escritor ganha e confirma sozinho.
   static double   s_publicadoId = 0.0;
   static datetime s_publicadoEm = 0;
   static datetime s_donoSemBatimento = 0;

   if(s_publicadoId > 0.0 && (ulong)s_publicadoId == (ulong)me)
     {
      if(GlobalVariableCheck(key) && (ulong)donoAtual == (ulong)me)
        {
         if((agora - s_publicadoEm) >= 1)
           {
            GlobalVariableSet(keyBeat, (double)agora);
            s_publicadoId = 0.0;

            return(true);
           }

         return(false);        // janela de assentamento: ainda nao e dona
        }

      s_publicadoId = 0.0;     // outra instancia publicou depois de mim
     }

   if(GlobalVariableCheck(key) && !GlobalVariableCheck(keyBeat) && donoAtual > 0.0 && (ulong)donoAtual != (ulong)me)
     {
      if(s_donoSemBatimento == 0)
         s_donoSemBatimento = agora;

      if((agora - s_donoSemBatimento) < 30)
         return(false);        // publicacao em curso: nao roubar o bastao
     }
   else
      s_donoSemBatimento = 0;

   if(donoAtual != me)
     {
      ResetLastError();

      if(!GlobalVariableSetOnCondition(key, me, donoAtual))
        {
         // v1.2.240 (25/11/2026) - P1.3671: O CAS PODIA SER RECUSADO SEM QUE
         // NINGUEM TIVESSE GANHO O BASTAO. O codigo antigo so sabia criar a
         // variavel quando o erro era exactamente 4202; qualquer outro codigo
         // devolvia false e a instancia ficava em STANDBY para sempre - foi o
         // que se mediu no backtest de 24/11/2026 23:37, onde o unico grafico
         // do teste nunca chegou a ser dono. Agora, quando o bastao esta LIVRE
         // (variavel ausente, dono <= 0, ou valor ainda igual ao que foi lido,
         // ou seja ninguem o mudou), a escrita directa e permitida e o id
         // publicado e reconfirmado. Quando outra instancia mudou o valor, a
         // instancia continua a ficar em STANDBY, como antes.
         bool bastaoLivre = (!GlobalVariableCheck(key) || donoAtual <= 0.0);

         if(!bastaoLivre && (ulong)GlobalVariableGet(key) == (ulong)donoAtual)
            bastaoLivre = true;

         if(!bastaoLivre)
            return(false);            // outra instancia ganhou a corrida

         // 4202 = variavel inexistente: nao tem detentor, pode ser criada.
         if(!GlobalVariableSet(key, me))
            return(false);

         // A criacao nao e um CAS: reconfirma quem ficou com o id publicado.
         if((ulong)GlobalVariableGet(key) != (ulong)me)
            return(false);
        }
     }
   // v1.2.250 (30/11/2026) - P1.3700: o ULTIMO escritor do bastao ganha.
   // Quem chega aqui com donoAtual != me acabou de publicar o seu id (por CAS
   // ou por criacao), mas ainda NAO se declara dona: registra a publicacao,
   // publica o batimento no mesmo instante - para que nenhuma outra instancia
   // veja "dono sem batimento" e o tome por morto - e volta a decidir no ciclo
   // SEGUIDO, quando a chave ainda disser o seu id. Assim sobrevive apenas uma
   // instancia, mesmo que todas escrevam o bastao no mesmo segundo.
   if(donoAtual != me)
     {
      s_publicadoId = me;
      s_publicadoEm = agora;
     }
   GlobalVariableSet(keyBeat, (double)agora);

   return(donoAtual == me);
}

// P1.47 (v1.2.64): quem NAO e o dono precisa de saber quem e. O id do dono
// ja vivia no GlobalVariable acima; faltava expo-lo. Sem isto, o diagnostico
// de standby imprimia o proprio ChartID() logo a seguir a dizer que outra
// instancia era a dona - apontava para si proprio. MEDIDO em 01/11/2026:
// GBPUSD (chart 35819305996467) escrevia chart=35819305996467 enquanto o
// dono real era o USDCZK (chart 35819164653256), ausente de todas as linhas
// de standby do dia. Devolve 0 quando nao ha mestre publicado.
ulong PipelineMasterChart()
{
   if(!EnablePipelineMasterGuard)
      return(0);

   string key = "XAI_PRO_PIPE_MASTER_" + IntegerToString((long)AccountInfoInteger(ACCOUNT_LOGIN));

   if(!GlobalVariableCheck(key))
      return(0);

   return((ulong)GlobalVariableGet(key));
}

//+------------------------------------------------------------------+
//| P2.14 (03/11/2026)                                               |
//| A dona publicada pode ja estar MORTA: o id fica na GlobalVariable |
//| quando o grafico dono e fechado a mao, e o batimento (_T) envelhece|
//| em 180 s. O [STOP] do OnDeinit cala-se por "so a dona imprime",    |
//| portanto precisa de saber se a dona ainda respira - com a dona     |
//| morta ninguem imprimiria. true = ha dona E batimento fresco;       |
//| false = o chamador volta ao portao por conta, como antes.          |
//+------------------------------------------------------------------+
bool PipelineMasterFresh()
{
   if(!EnablePipelineMasterGuard)
      return(false);

   string key     = "XAI_PRO_PIPE_MASTER_" + IntegerToString((long)AccountInfoInteger(ACCOUNT_LOGIN));
   string keyBeat = key + "_T";

   if(!GlobalVariableCheck(key) || !GlobalVariableCheck(keyBeat))
      return(false);

   datetime ultimo = (datetime)GlobalVariableGet(keyBeat);
   datetime agora  = TimeLocal();

   return((agora - ultimo) < PIPELINE_MASTER_TTL_SEC);
}

//==================================================
// v1.2.249 (30/11/2026) - MODO LEVE DA FROTA
//==================================================
// O perfil XAI_FROTA13 tem 13 graficos com o MESMO EA e o MESMO MagicNumber.
// So a dona do pipeline decide e negoceia (PipelineIsMaster), mas as outras
// 12 corriam o ciclo de manutencao de CONTA inteiro a cada 30 s:
// SystemStatusUpdate, DashboardUpdate, import do historico de aprendizado e
// Scheduler. Era o mesmo retrato da mesma conta escrito 13 vezes.
//
// Esta funcao diz "esta instancia pode saltar a manutencao de conta".
// NAO desliga: gate de negociacao, gestao de posicoes, feed do proprio
// simbolo, gravacao do dataset do proprio simbolo, heartbeat, kill switch e
// deteccao de cotacao velha. Tudo o que a dona precisa continua a ser feito
// por ela - que nunca entra neste modo.
bool FleetLightMode()
{
   if(!EnableFleetLightMode)
      return(false);

   // PipelineIsMaster() devolve true quando o guarda esta desligado, portanto
   // com EnablePipelineMasterGuard=false o modo leve fica inerte e a frota
   // volta ao comportamento antigo (todas fazem tudo).
   return(!PipelineIsMaster());
}

void RunTradePipeline()
{
   // Log de diagnostico 1x por minuto (evita spam a cada tick)
   static datetime lastLogTime = 0;
   datetime now = TimeCurrent();
   bool logOnce = (now - lastLogTime >= 60);
   if(logOnce)
      lastLogTime = now;

   // Uma unica instancia por conta executa o pipeline (ver PipelineIsMaster).
   if(!PipelineIsMaster())
   {
      // v1.2.27 (30/10/2026) - P1.3: 15 das 16 instancias ficam em STANDBY e
      // imprimiam esta linha 1x/minuto cada (~900 linhas por hora de ruido).
      static datetime lastStandbyLog = 0;

      // P2.00 (03/11/2026): o static sozinho e por INSTANCIA, portanto 13
      // graficos davam 13 linhas/hora a dizer o mesmo (150 no dia 03/11).
      // Passa a exigir tambem a janela por CONTA (AccountLogGate.mqh).
      if(now - lastStandbyLog >= 3600)
      {
         // P2.13 (03/11/2026): o carimbo avancava SO quando a linha era
         // impressa. Enquanto o portao por conta dizia "outra instancia ja
         // escreveu", a condicao ficava verdadeira para sempre e o FileOpen do
         // portao corria a cada tick - 14 instancias a abrir o mesmo ficheiro
         // comum sem necessidade. O carimbo passa a avancar em TODA tentativa;
         // quem imprime continua a ser decidido pelo portao por conta.
         lastStandbyLog = now;

         if(AccountLogGatePodeImprimir("pipe_standby", 3600))
            Print(
               "[PIPELINE] STANDBY | esta instancia nao e a dona do pipeline | esta=",
               ChartID(),
               " | dono=",
               PipelineMasterChart()
            );
      }

      return;
   }

   int total=
      TotalSymbols();

   // v1.2.53 (31/10/2026) - P1.30: linha de "estou vivo" a 1 por minuto.
   // MEDIDO no ultimo run (1 252 528 linhas de journal): INICIO 26 979 e
   // FINALIZADO 26 979, ou seja 53 958 linhas, 4,31 por cento de todo o
   // output, sempre com o mesmo desfecho (Symbols=11). O PROCESSANDO ja tinha
   // sido baixado a 1 por hora no P1.3; estas duas ficaram a 1 por minuto.
   // Passam a usar o mesmo portao de diagnostico das outras linhas: 1 por hora
   // por desfecho. O heartbeat continua a existir, so deixa de gastar uma
   // linha por minuto.
   if(logOnce && DiagGateAllow(_Symbol, "PIPELINE_INICIO", IntegerToString(total), 3600))
      Print(
         "[PIPELINE] INICIO | Symbols=",
         total
      );

   if(total<=0)
   {
      if(logOnce)
         Print(
            "[PIPELINE] BLOQUEADO | Nenhum símbolo configurado"
         );

      return;
   }


   // v1.2.33 (30/10/2026) - P1.3 rodada 5: "[PIPELINE] PROCESSANDO" e progresso
   // puro e saia 1x/minuto POR SIMBOLO. Medido em 17:30-17:35 da v1.2.32: 160
   // linhas em 5 min no grafico master (~1 900/hora com as linhas do scanner).
   // Passa a 1x/hora para o ciclo inteiro: continua provando que o pipeline
   // esta vivo, sem uma linha por simbolo por minuto.
   static datetime pipelineInfoTime = 0;
   bool pipelineInfo = (TimeCurrent() - pipelineInfoTime >= 3600);

   if(pipelineInfo)
      pipelineInfoTime = TimeCurrent();

   for(int i=0; i<total; i++)
   {
      string symbol=
         GetTradeSymbol(i);

      if(symbol=="")
      {
         if(logOnce)
            Print(
               "[PIPELINE] Symbol vazio | Index=",
               i
            );

         continue;
      }


      // P2.00: o ciclo imprimia uma linha por simbolo (11); o progresso e o
      // mesmo de hora em hora, por isso passa a 1 por CONTA e por hora.
      if(pipelineInfo && AccountLogGatePodeImprimir("pipe_proc", 3600))
         Print(
            "[PIPELINE] PROCESSANDO | Index=",
            i,
            " | Symbol=",
            symbol
         );


      if(!SymbolSelect(symbol,true))
      {
         if(logOnce)
            Print(
               "[PIPELINE] BLOQUEADO | SymbolSelect | ",
               symbol,
               " | Error=",
               GetLastError()
            );

         continue;
      }


      // ETAPA 11 - NEWS FILTER (bloqueia novas entradas, nao mata o EA)
      if(NewsModuleActive() && !CanTradeNews(symbol))
         continue;

      ProcessSymbol(symbol);
   }


   if(logOnce && DiagGateAllow(_Symbol, "PIPELINE_FIM", "FINALIZADO", 3600))
      Print(
         "[PIPELINE] FINALIZADO"
      );
}


//==================================================
// PROCESS SINGLE SYMBOL
//==================================================

// P1a (01/12/2026): definida em XAU_AI_PRO.mq5 (ETAPA 7 - freio de sequencia
// perdedora). Declarada aqui porque este header e incluido antes da definicao.
bool StreakBrakeAllowsEntry();

bool RunTradePipelineSymbol(
   string symbol
)
{
   if(symbol=="")
      return false;

   // P1a (01/12/2026): a VIA RAPIDA (OnTick -> MarketPulseFastLane) chama esta
   // funcao diretamente e nao passava por StreakBrakeAllowsEntry(), que so
   // guardava o RunTradePipeline() do OnTimer. MEDIDO em 30/11/2026 23:25:49:
   // o freio armou no USDCHF e 4 s depois a XAUUSD saiu pelo mestre por este
   // caminho. O portao passa a viver aqui, comum a todos os chamadores.
   if(!StreakBrakeAllowsEntry())
      return false;


   if(!SymbolSelect(symbol,true))
   {
      Print(
         "[PIPELINE] SymbolSelect falhou | ",
         symbol,
         " | Error=",
         GetLastError()
      );

      return false;
   }


   ProcessSymbol(symbol);

   return true;
}

//==================================================
// VIA RAPIDA - VOLUME ALTO + PRECO CORRENDO (29/10/2026)
//==================================================
// Com volume alto, esperar o ciclo do scheduler (60s) e perder o movimento.
// Esta rotina roda no OnTick, com throttle proprio, e chama o pipeline SO para
// os simbolos em disparada. O latch "1 operacao por vela" continua valendo,
// logo ela NAO duplica entrada no mesmo candle.
void MarketPulseFastLane()
{
   if(!EnableMarketPulse)
      return;

   static datetime ultimo = 0;

   datetime agora  = TimeCurrent();
   int      janela = (PulseFastLaneSec > 0) ? PulseFastLaneSec : 5;

   if(ultimo > 0 && (agora - ultimo) < janela)
      return;

   ultimo = agora;

   int total = TotalSymbols();

   for(int i = 0; i < total; i++)
   {
      string symbol = GetTradeSymbol(i);

      if(symbol == "")
         continue;

      double pulseVol = 0.0;
      double pulseVel = 0.0;
      ENUM_PULSE_REGIME regime = GetMarketPulse(symbol, pulseVol, pulseVel);

      if(regime == PULSE_NORMAL)
         continue;

      if(NewsModuleActive() && !CanTradeNews(symbol))
         continue;

      // v1.2.52 (P1.28): medido em 31/10/2026 no run actual do backtest
      // (1 234 648 linhas): 131 227 linhas desta mensagem = 10,63% do
      // journal, sem portao nenhum, uma por simbolo a cada 5 s de tempo de
      // modelo. A chave do desfecho e o REGIME - o volume e a velocidade
      // variam a cada tick e nao podem servir de chave. A chamada ao
      // pipeline fica FORA do portao: nenhuma operacao muda.
      if(DiagGateAllow(symbol, "VIA_RAPIDA", PulseRegimeName(regime), 3600))
         Print("[VIA RAPIDA] ", symbol,
               " | Regime=", PulseRegimeName(regime),
               " | Volume x", DoubleToString(pulseVol, 2),
               " | Velocidade ", DoubleToString(pulseVel, 2), " ATR");

      RunTradePipelineSymbol(symbol);
   }
}

#endif
