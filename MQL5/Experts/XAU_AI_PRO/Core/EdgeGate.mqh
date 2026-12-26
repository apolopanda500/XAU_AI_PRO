// XAU_AI_PRO v1.2.340 - EdgeGate v1.0 (R2)
//==================================================
// SO SE OPERA ONDE A EXPECTANCIA MEDIDA E POSITIVA (R2 do plano institucional)
//==================================================
// MOTIVO MEDIDO (17/12/2026): o sistema decidia entrada sem olhar para o proprio
// resultado. O R1 mediu, no mesmo historico que o EA ja importa:
//   [EDGE] ETHUSD | T=83 W=28 L=55 WR=33.7% | PF=0.20 | EP=-0.79 USD
//   [EDGE] BTCUSD | T=19 W=4  L=15 WR=21.1% | PF=0.82 | EP=-0.19 USD (amostra <30)
//   [EDGE] conta  | T=102 W=32 WR=31.4% | PF=0.32 | EP=-0.68 USD
// PF 0.32 contra os 1.20 exigidos pelo protocolo. Este modulo transforma essa
// medicao em PORTao: simbolo com amostra suficiente e PF abaixo do minimo NAO
// recebe entrada nova.
//
// REGRAS (todas declaradas, nenhuma escondida)
//   1. Amostra abaixo de EdgeGateMinSample  -> PERMITIDO, em OBSERVACAO (o numero
//      ainda e ruido; bloquear por ruido mataria um simbolo novo para sempre).
//   2. Amostra suficiente e PF >= minimo     -> PERMITIDO.
//   3. Amostra suficiente e PF <  minimo     -> BLOQUEADO, com o numero na linha.
//   4. Historico indisponivel na leitura     -> PERMITIDO com aviso explicito
//      (falha de DADO nao e prova de edge negativo; fica registado no journal).
// Este portao SO RESTRINGE: nao aumenta lote, nao alarga alvo, nao mexe em SL/TP,
// spread, RR ou confianca de IA. Nao altera o historico nem a aprendizagem.
//
// O calculo usa os deals FECHADOS do proprio simbolo com a magic desta instancia
// (manuais e outros EAs ficam de fora) e e recalculado no maximo 1x/hora por
// simbolo, para nao varrer o historico a cada tick.
//==================================================
#ifndef EDGE_GATE_MQH
#define EDGE_GATE_MQH

#include "Config.mqh"

#define EDGE_GATE_SLOTS       16
#define EDGE_GATE_RECALC_SEC  3600

string   g_edgeSym[EDGE_GATE_SLOTS];
int      g_edgeSample[EDGE_GATE_SLOTS];
int      g_edgeWins[EDGE_GATE_SLOTS];
double   g_edgePF[EDGE_GATE_SLOTS];
double   g_edgeEP[EDGE_GATE_SLOTS];
double   g_edgeNet[EDGE_GATE_SLOTS];
datetime g_edgeWhen[EDGE_GATE_SLOTS];
datetime g_edgeLastLog[EDGE_GATE_SLOTS];
int      g_edgeSlots = 0;

//--------------------------------------------------
// DECISAO PURA: sem IO, sem estado, testavel por leitura.
// Devolve true = entrada permitida. `motivo` nunca vem vazio.
//--------------------------------------------------
bool EdgeGateDecide(double pf, int sample, double minPf, int minSample, string &motivo)
{
   motivo = "";

   if(EnableEdgeGate == false)
     {
      motivo = "gate desligado (EnableEdgeGate=false)";
      return(true);
     }

   if(minSample > 0 && sample < minSample)
     {
      motivo = StringFormat("OBSERVACAO: amostra %d < minimo %d (PF=%.2f, ainda ruido)", sample, minSample, pf);
      return(true);
     }

   if(sample <= 0)
     {
      motivo = "SEM HISTORICO FECHADO deste simbolo (T=0)";
      return(false);
     }

   if(pf >= minPf)
     {
      motivo = StringFormat("PF=%.2f >= minimo %.2f | T=%d", pf, minPf, sample);
      return(true);
     }

   motivo = StringFormat("PF=%.2f < minimo %.2f | T=%d (expectancia nao medida positiva)", pf, minPf, sample);
   return(false);
}

int EdgeGateSlot(string symbol)
{
   for(int i = 0; i < g_edgeSlots; i++)
      if(g_edgeSym[i] == symbol)
         return(i);

   if(g_edgeSlots >= EDGE_GATE_SLOTS)
      return(-1);

   g_edgeSym[g_edgeSlots]  = symbol;
   g_edgeSample[g_edgeSlots] = 0;
   g_edgeWins[g_edgeSlots]   = 0;
   g_edgePF[g_edgeSlots]     = 0.0;
   g_edgeEP[g_edgeSlots]     = 0.0;
   g_edgeNet[g_edgeSlots]    = 0.0;
   g_edgeWhen[g_edgeSlots]   = 0;
   g_edgeLastLog[g_edgeSlots]= 0;
   g_edgeSlots++;

   return(g_edgeSlots - 1);
}

//==================================================
// v1.2.346 (19/12/2026) - R16: A AMOSTRA PERTENCE A CONFIGURACAO QUE A PRODUZIU
//==================================================
// MOTIVO MEDIDO (19/12/2026, conta 1302510369, BTCUSD e ETHUSD M15, build v1.2.345):
//   [EDGE GATE] estado | BTCUSD | T=30 W=4  | PF=0.67 | net=-7.83  | BLOQUEADO
//   [EDGE GATE] estado | ETHUSD | T=84 W=28 | PF=0.19 | net=-68.19 | BLOQUEADO
//   [EDGE] conta | T=114 W=32 WR=28.1% | PF=0.30 | net=-76.02
// E, no mesmo dia, TODAS as 114 operacoes da janela estao entre 08/12 e 19/12
// (11 dias), produzidas por builds v1.2.28x..v1.2.345 com regras de saida
// diferentes das que estao em vigor (R10 em 18/12, R13 em 19/12).
//
// O IMPASSE, EM ARITMETICA: PF=0.30 com net=-76.02 significa lucro bruto
// ~32.58 e perda bruta ~108.60. Para PF>=1.00 sao precisos +76.02 USD de
// lucro bruto NOVO, com ZERO perdas novas - e o gate recusa 100% das entradas
// novas. O gate exige uma amostra que ele proprio impede de nascer. Nao e um
// limiar exigente: e um limiar que nunca pode ser satisfeito.
//
// O QUE MUDA
//   - Um SELO de configuracao por simbolo: assinatura dos inputs que decidem
//     entrada e saida, guardada em Files\XAU_AI_PRO\edge_epoch.txt como
//     "SIMBOLO|assinatura|data", uma linha por simbolo.
//   - Quando a assinatura muda, a data do selo passa a ser o INICIO da janela:
//     as operacoes feitas por OUTRA configuracao deixam de julgar esta.
//   - O selo e POR SIMBOLO porque os dois graficos tem inputs diferentes
//     (SL 8000/3500, TP 12000/5200): um selo global faria cada grafico
//     invalidar o do outro a cada leitura e a amostra nunca sairia de zero.
//
// O QUE NAO MUDA
//   - Mesmo PF minimo, mesma amostra minima, mesma regra: amostra < minimo =
//     OBSERVACAO, PF < minimo = BLOQUEADO. O gate continua a SO RESTRINGIR:
//     nao mexe em lote, alvo, SL, spread, RR ou confianca de IA.
//   - Se o selo nao puder ser lido nem escrito, a janela volta a ser apenas
//     EdgeGateHistoryDays e a linha [EDGE GATE] diz isso. Falha de ficheiro
//     nao vira permissao silenciosa nem bloqueio silencioso.
//==================================================
#define EDGE_EPOCH_FILE "XAU_AI_PRO\\edge_epoch.txt"
#define EDGE_EPOCH_MAX  16

datetime g_edgeEpoch[EDGE_GATE_SLOTS];
uint     g_edgeEpochHash[EDGE_GATE_SLOTS];
bool     g_edgeEpochLido[EDGE_GATE_SLOTS];
bool     g_edgeEpochFicheiroOk = true;

// FNV-1a de 32 bits: assinatura curta e estavel de uma string.
uint EdgeGateHash(string s)
{
   uint h = 2166136261;
   int  n = StringLen(s);

   for(int i = 0; i < n; i++)
     {
      h ^= (uint)StringGetCharacter(s, i);
      h *= 16777619;
     }

   return(h);
}

// Assinatura dos inputs que decidem ENTRADA e SAIDA. Nao inclui os limiares do
// proprio gate (EdgeGateMinProfitFactor/MinSample): afinar o gate nao e mudar
// a estrategia que ele mede.
string EdgeGateConfigSignature()
{
   return StringFormat("acc=%I64d|sl=%d|tp=%d|rpu=%.2f|rpp=%.2f|rpc=%.2f|tpd=%d|mop=%d|stopless=%d|ladder=%d|la=%.2f|ll=%.2f|lt=%.2f|ltp=%.2f|adapt=%d|partial=%d|trail=%d|be=%d|dtp=%d|minai=%.2f|aiauth=%.2f|glt=%.2f|gle=%.2f",
                       AccountInfoInteger(ACCOUNT_LOGIN),
                       StopLossPoints, TakeProfitPoints,
                       RiskPerTradeUsd, RiskPerTradePercent, MaxRiskPerTradeUsd,
                       MaxTradesPerDay, MaxOpenPositions,
                       (int)EnableStoplessEntry, (int)EnableMoneyLadder,
                       LadderArmUsd, LadderLockUsd, LadderLockTriggerUsd, LadderTpUsd,
                       (int)EnableAdaptiveTargets, (int)EnablePartialClose,
                       (int)EnableTrailingATR, (int)EnableBreakEven, (int)EnableDynamicTP,
                       MinAIConfidence, AIAuthorityMinScore,
                       GrowthLockProfitTriggerUsd, GrowthLockProfitExtendUsd);
}

// Le o selo do simbolo e, se a assinatura mudou, grava um novo com a hora atual.
// Deixa g_edgeEpoch[slot] = 0 quando nao ha selo utilizavel (cai na janela).
void EdgeGateLoadEpoch(string symbol, int slot)
{
   if(slot < 0 || g_edgeEpochLido[slot])
      return;

   g_edgeEpochLido[slot] = true;

   uint assinatura = EdgeGateHash(EdgeGateConfigSignature());
   g_edgeEpochHash[slot] = assinatura;

   string   sym[EDGE_EPOCH_MAX];
   uint     hashes[EDGE_EPOCH_MAX];
   datetime datas[EDGE_EPOCH_MAX];
   int      usados = 0;

   int h = FileOpen(EDGE_EPOCH_FILE,
                    FILE_READ|FILE_TXT|FILE_ANSI|FILE_SHARE_READ|FILE_SHARE_WRITE);

   if(h != INVALID_HANDLE)
     {
      while(!FileIsEnding(h) && usados < EDGE_EPOCH_MAX)
        {
         string l = FileReadString(h);
         StringTrimLeft(l);
         StringTrimRight(l);

         if(StringLen(l) == 0)
            continue;

         string p[];

         if(StringSplit(l, '|', p) < 3)
            continue;

         sym[usados]    = p[0];
         hashes[usados] = (uint)StringToInteger(p[1]);
         datas[usados]  = StringToTime(p[2]);
         usados++;
        }

      FileClose(h);
     }

   int achado = -1;

   for(int i = 0; i < usados; i++)
      if(sym[i] == symbol)
        {
         achado = i;
         break;
        }

   if(achado >= 0 && hashes[achado] == assinatura && datas[achado] > 0)
     {
      g_edgeEpoch[slot] = datas[achado];
      return;
     }

   // Assinatura nova, selo ausente ou ilegivel: a janela recomeca AGORA.
   datetime agora = TimeCurrent();

   if(achado >= 0)
     {
      hashes[achado] = assinatura;
      datas[achado]  = agora;
     }
   else if(usados < EDGE_EPOCH_MAX)
     {
      sym[usados]    = symbol;
      hashes[usados] = assinatura;
      datas[usados]  = agora;
      usados++;
     }
   else
     {
      // Tabela cheia: substitui a entrada mais antiga em vez de recusar o selo.
      int maisAntigo = 0;

      for(int i = 1; i < usados; i++)
         if(datas[i] < datas[maisAntigo])
            maisAntigo = i;

      sym[maisAntigo]    = symbol;
      hashes[maisAntigo] = assinatura;
      datas[maisAntigo]  = agora;
     }

   FileDelete(EDGE_EPOCH_FILE);

   int w = FileOpen(EDGE_EPOCH_FILE,
                    FILE_WRITE|FILE_TXT|FILE_ANSI|FILE_SHARE_READ|FILE_SHARE_WRITE);

   if(w == INVALID_HANDLE)
     {
      // Sem selo gravado nao se inventa um inicio de janela: fica a janela
      // inteira e a linha [EDGE GATE] publica a falha.
      g_edgeEpochFicheiroOk = false;
      g_edgeEpoch[slot]     = 0;
      return;
     }

   for(int i = 0; i < usados; i++)
      FileWriteString(w, StringFormat("%s|%u|%s\n", sym[i], hashes[i],
                                      TimeToString(datas[i], TIME_DATE|TIME_SECONDS)));

   FileClose(w);

   g_edgeEpochFicheiroOk = true;
   g_edgeEpoch[slot]     = agora;
}

// Recalcula o retrato do simbolo (no maximo 1x/hora). false = sem leitura.
bool EdgeGateRefresh(string symbol, int slot)
{
   if(slot < 0)
      return(false);

   datetime agora = TimeCurrent();

   if(g_edgeWhen[slot] > 0 && (agora - g_edgeWhen[slot]) < EDGE_GATE_RECALC_SEC)
      return(true);

   datetime desde = agora - ((datetime)EdgeGateHistoryDays * 86400);

   if(desde <= 0)
      desde = 0;

   // R18 (20/12/2026, decisao do dono): o selo de configuracao deixa de cortar a
   // janela por omissao. MEDIDO com o selo em vigor: BTCUSD T=5 PF=0.302 e ETHUSD
   // T=0, portanto o gate nao podia julgar nenhum dos dois. MEDIDO com a janela
   // cheia (Scripts/XAI_EdgeGateDiag.mq5, 90 dias): BTCUSD T=35 PF=0.629 e ETHUSD
   // T=84 PF=0.194 - ambos com amostra acima do minimo e PF abaixo do minimo, logo
   // ambos BLOQUEADOS. EdgeGateUseEpoch=true devolve o comportamento do R16.
   if(EdgeGateUseEpoch)
     {
      EdgeGateLoadEpoch(symbol, slot);

      if(g_edgeEpoch[slot] > 0 && g_edgeEpoch[slot] > desde)
         desde = g_edgeEpoch[slot];
     }

   if(HistorySelect(desde, agora) == false)
      return(false);

   int    total = HistoryDealsTotal();
   int    w = 0, l = 0; int rejMagic = 0;
   double gw = 0.0, gl = 0.0, net = 0.0;

   for(int i = 0; i < total; i++)
     {
      ulong d = HistoryDealGetTicket(i);

      if(d == 0)
         continue;

      long en = HistoryDealGetInteger(d, DEAL_ENTRY);

      if(en != DEAL_ENTRY_OUT && en != DEAL_ENTRY_OUT_BY)
         continue;

      long tp = HistoryDealGetInteger(d, DEAL_TYPE);

      if(tp != DEAL_TYPE_BUY && tp != DEAL_TYPE_SELL)
         continue;

      if(HistoryDealGetString(d, DEAL_SYMBOL) != symbol)
         continue;

      long mg = HistoryDealGetInteger(d, DEAL_MAGIC);

      if(mg == 0 || mg != MagicNumber)
        { rejMagic++; continue; }

      double p = HistoryDealGetDouble(d, DEAL_PROFIT) +
                 HistoryDealGetDouble(d, DEAL_SWAP) +
                 HistoryDealGetDouble(d, DEAL_COMMISSION);

      if(MathAbs(p) < 0.0000001)
         continue;

      net += p;

      if(p > 0.0)
        {
         gw += p;
         w++;
        }
      else
        {
         gl -= p;
         l++;
        }
     }

   g_edgeSample[slot] = w + l;
   g_edgeWins[slot]   = w;
   g_edgePF[slot]     = (gl > 0.0 ? gw / gl : (gw > 0.0 ? 99.0 : 0.0));
   g_edgeEP[slot]     = (w + l > 0 ? net / (w + l) : 0.0);
   g_edgeNet[slot]    = net;
   g_edgeWhen[slot]   = agora;

   PrintFormat("[EDGE GATE] medido | %s | desde=%s | agora=%s | deals=%d | rejeitadosMagic=%d | T=%d | PF=%.3f", symbol, TimeToString(desde), TimeToString(agora), total, rejMagic, w + l, g_edgePF[slot]);
   return(true);
}

// Avalia sem imprimir. true = entrada permitida.
bool EdgeGateEvaluate(string symbol, string &motivo)
{
   motivo = "";

   if(EnableEdgeGate == false)
     {
      motivo = "gate desligado";
      return(true);
     }

   if(symbol == "")
      symbol = _Symbol;

   int slot = EdgeGateSlot(symbol);

   if(slot < 0 || EdgeGateRefresh(symbol, slot) == false)
     {
      motivo = "SEM MEDICAO: historico indisponivel (permitido por falha de dado, nao por edge)";
      return(true);
     }

   return(EdgeGateDecide(g_edgePF[slot], g_edgeSample[slot],
                         EdgeGateMinProfitFactor, EdgeGateMinSample, motivo));
}

// Portao de entrada: avalia e imprime quando BLOQUEIA (1x/hora por simbolo).
bool EdgeGateCheck(string symbol, string &motivo)
{
   bool ok = EdgeGateEvaluate(symbol, motivo);

   if(!ok)
     {
      int slot = EdgeGateSlot(symbol);
      datetime agora = TimeCurrent();

      if(slot >= 0)
        {
         if(g_edgeLastLog[slot] == 0 || (agora - g_edgeLastLog[slot]) >= 3600)
           {
            g_edgeLastLog[slot] = agora;
            PrintFormat("[EDGE GATE] BLOQUEADO | %s | %s | hora=%s",
                        symbol, motivo, TimeToString(agora, TIME_DATE|TIME_MINUTES));
           }
        }
     }

   return(ok);
}

// Retrato de arranque: publica o que o portao mediu, permita ou bloqueie.
void EdgeGateDescribe(string symbol = "")
{
   if(symbol == "")
      symbol = _Symbol;

   if(EnableEdgeGate == false)
     {
      Print("[EDGE GATE] desligado | EnableEdgeGate=false | nenhuma entrada e filtrada por expectancia");
      return;
     }

   int slot = EdgeGateSlot(symbol);

   if(slot < 0 || EdgeGateRefresh(symbol, slot) == false)
     {
      PrintFormat("[EDGE GATE] SEM MEDICAO | %s | historico indisponivel | min_PF=%.2f | min_amostra=%d",
                  symbol, EdgeGateMinProfitFactor, EdgeGateMinSample);
      return;
     }

   string motivo = "";
   bool ok = EdgeGateDecide(g_edgePF[slot], g_edgeSample[slot],
                            EdgeGateMinProfitFactor, EdgeGateMinSample, motivo);

   // R16: o selo e a janela passam a sair na MESMA linha do veredicto. Sem
   // isto o operador le "T=0" e nao sabe se e simbolo novo ou selo recem-criado.
   string seloTxt = (g_edgeEpoch[slot] > 0
                     ? TimeToString(g_edgeEpoch[slot], TIME_DATE|TIME_MINUTES)
                     : (g_edgeEpochFicheiroOk
                        ? "sem selo (janela inteira)"
                        : "SELO NAO GRAVAVEL (janela inteira)"));

   PrintFormat("[EDGE GATE] estado | %s | T=%d W=%d | PF=%.2f | EP=%.2f USD | net=%.2f | min_PF=%.2f | min_amostra=%d | janela=%dd | selo=%s | veredicto=%s | %s",
               symbol, g_edgeSample[slot], g_edgeWins[slot], g_edgePF[slot],
               g_edgeEP[slot], g_edgeNet[slot], EdgeGateMinProfitFactor,
               EdgeGateMinSample, EdgeGateHistoryDays, seloTxt,
               (ok ? "PERMITIDO" : "BLOQUEADO"), motivo);
}

#endif
