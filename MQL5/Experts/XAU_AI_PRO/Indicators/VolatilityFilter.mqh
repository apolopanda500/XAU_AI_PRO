// XAU_AI_PRO v1.2.9
#ifndef VOLATILITYFILTER_MQH
#define VOLATILITYFILTER_MQH

#include "SymbolDataReady.mqh"
#include "SeriesIdentity.mqh"   // v1.2.198 - P1.3597
#include "HandleRegistry.mqh"    // v1.2.207 - P1.3602: numero -> dono


//==================================================
// VOLATILITY FILTER PRO (ATR)
//==================================================


#define VOLATILITY_ATR_PERIOD 14
// v1.2.151 - P1.112: teto de plausibilidade do ATR em percentagem do
// proprio preco. Nenhum simbolo desta lista passa de 2% (ouro ~0.7%, FX
// ~0.1%), logo 5% so pode ser leitura de OUTRO instrumento.
#define ATR_MAX_PLAUSIBLE_PCT 5.0


//==================================================
// HANDLE
//==================================================

int volatilityATRHandle = INVALID_HANDLE;

double volatilityATRBuffer[];

//==================================================
// v1.2.149 (05/11/2026) - P1.108: CACHE DE HANDLE ATR POR SIMBOLO
//
// MEDIDO no journal do expert as 22:39:42 de 04/11, build v1.2.148:
//   [DATA] SEM LEITURA | USDSEK | ATR=0.000000 | ADX=42.12 | RSI=42.99
//   [DATA] SEM LEITURA | USDCNH | ATR=0.000000 | ADX=23.78 | RSI=43.21
// ADX e RSI chegaram com valor real e o ATR chegou a zero no MESMO candle.
// A causa estava aqui: a versao multi-simbolo chamava iATR() e
// IndicatorRelease() na MESMA leitura. O MT5 calcula o indicador de forma
// assincrona, logo o primeiro CopyBuffer de um handle recem-criado pode
// devolver 0 barras - e a funcao deitava o handle fora antes de ele
// aquecer. E exactamente o defeito que o P1.85 corrigiu no ADX (v1.2.96)
// e que ficou por corrigir no ATR.
//
// Efeito medido do ATR a zero: (a) o candle NAO e gravado no dataset,
// porque o [DATA] SEM LEITURA regressa antes do FileWrite, portanto os
// simbolos que nao sao o do grafico nunca chegaram ao CSV; (b) em
// Core/ExecutionEngine.mqh:943 o armPts cai para StoplessArmMinPoints e a
// simulacao de RR corre com um R de 30 pontos em vez do R real do par, um
// fail-open no portao MinSimulationRR.
//
// O handle passa a ser criado UMA vez por simbolo e reutilizado. Sem isso
// nao ha como o indicador aquecer.
//==================================================
#define ATR_SYMBOL_CACHE 256

string g_atrCacheSymbol[ATR_SYMBOL_CACHE];
int    g_atrCacheHandle[ATR_SYMBOL_CACHE];
int    g_atrCacheCount = 0;

//==================================================
// v1.2.156 (05/11/2026) - P1.117: A QUEDA DA ENTRADA ENVENENADA
//
// MEDIDO no reload do perfil XAI_P216_LIVE as 13:53:25.943 de 05/11, uma
// linha por grafico em 240 ms:
//   [ATR] SEM LEITURA | XAUUSD | CopyBuffer sem barras | barsCalc=-1 | erro=4807
//   [ATR] SEM LEITURA | USDSEK | CopyBuffer sem barras | barsCalc=-1 | erro=4807
//   (idem USDJPY, USDCHF, NZDUSD, USDCNH, AUDUSD, GBPUSD, USDSGD, USDCAD,
//    USDCZK, USDBRL, USDRUB)
// Seguidamente, 12 linhas
//   [ATR] LEITURA SUSPEITA | <par> | ATR=22.068570 | grafico=<par> | devolvido=0.0
// com o ATR do OURO a subir 0.107 em 32 s: uma unica serie a evoluir, lida
// por todos os graficos.
//
// Causa: o ATRCacheDrop() do P1.113 foi escrito e NUNCA chamado. O handle
// envenenado ficava na cache para sempre, a guarda de plausibilidade
// devolvia 0.0 em cada leitura e o simbolo nunca sarava.
//
// A correcao nao pode ser "chamar sempre que a leitura e suspeita": um par
// cronicamente mal servido entraria num ciclo criar/libertar e voltaria ao
// defeito do P1.108 (handle deitado fora antes de aquecer, ATR a zero e
// candle fora do dataset). A queda leva um portao por simbolo de 60 s: a
// primeira suspeita deita a entrada fora, as seguintes dentro dessa janela
// apenas devolvem 0.0 e deixam o handle novo aquecer.
//==================================================
#define ATR_DROP_GATE_SEC 60

string   g_atrDropSymbol[ATR_SYMBOL_CACHE];
datetime g_atrDropStamp[ATR_SYMBOL_CACHE];
int      g_atrDropCount = 0;

//==================================================
// v1.2.157 (05/11/2026) - P1.118: O HANDLE QUE NUNCA AQUECE
//
// MEDIDO no reload de 05/11 as 15:12:30-15:12:33, build v1.2.156: os treze
// graficos escrevem [ATR] SEM LEITURA | <par> | CopyBuffer sem barras |
// barsCalc=-1 | erro=4807 - aquecimento normal, e por isso o P1.108 proibe
// libertar o handle nesta ramo. O que NAO estava previsto e o que veio
// depois: as 15:14:25 o mestre (USDCNH) ainda publicava
// [CENARIO] XAUUSD | ATR%=sem leitura e as 15:14:47
// [CENARIO] USDCNH | ATR%=sem leitura - o proprio simbolo do grafico, mais de
// dois minutos depois do arranque. As 15:18:10 a sonda XAI_AtrDiag, no MESMO
// grafico USDCNH H1, leu os dois com um handle novo: XAUUSD copy=1
// atr=22.476429 atrPct=0.5485 bars=60369 e USDCNH copy=1 atr=0.002087
// atrPct=0.0313 bars=66887. A serie existe e o dado esta la; o handle em
// cache e que nunca aqueceu.
//
// Este caminho devolve 0.0 sem valor nenhum, logo a guarda de plausibilidade
// do P1.112 nunca o ve e o ATRCacheDrop do P1.117 nunca dispara: o par fica
// sem ATR para sempre, que era exactamente o sintoma a fechar.
//
// A correcao respeita o P1.108: NAO se liberta no primeiro CopyBuffer falhado.
// Marca-se o instante da primeira falha por simbolo e, se a MESMA leitura
// continuar a falhar ATR_STALE_RECREATE_SEC (180 s) depois, a entrada sai da
// cache uma vez e o simbolo ganha um handle novo. Uma leitura com exito
// limpa a marca, portanto um handle que aquece tarde nunca e deitado fora.
//==================================================
#define ATR_STALE_RECREATE_SEC 180

string   g_atrStaleSymbol[ATR_SYMBOL_CACHE];
datetime g_atrStaleSince[ATR_SYMBOL_CACHE];
int      g_atrStaleCount = 0;

int ATRStaleSlot(string symbol)
{
   for(int i = 0; i < g_atrStaleCount; i++)
      if(g_atrStaleSymbol[i] == symbol)
         return i;

   if(g_atrStaleCount >= ATR_SYMBOL_CACHE)
      return -1;

   g_atrStaleSymbol[g_atrStaleCount] = symbol;
   g_atrStaleSince[g_atrStaleCount] = TimeCurrent();
   g_atrStaleCount++;

   return g_atrStaleCount - 1;
}

bool ATRStaleExpired(string symbol)
{
   int slot = ATRStaleSlot(symbol);
   if(slot < 0)
      return false;

   if(TimeCurrent() - g_atrStaleSince[slot] < ATR_STALE_RECREATE_SEC)
      return false;

   g_atrStaleSince[slot] = TimeCurrent();
   return true;
}

void ATRStaleClear(string symbol)
{
   int slot = ATRStaleSlot(symbol);
   if(slot < 0)
      return;

   g_atrStaleSince[slot] = TimeCurrent();
}

bool ATRCacheDropAllowed(string symbol)
{
   datetime agora = TimeCurrent();

   for(int i = 0; i < g_atrDropCount; i++)
      if(g_atrDropSymbol[i] == symbol)
        {
         if(agora - g_atrDropStamp[i] < ATR_DROP_GATE_SEC)
            return false;

         g_atrDropStamp[i] = agora;
         return true;
        }

   if(g_atrDropCount >= ATR_SYMBOL_CACHE)
      return false;

   g_atrDropSymbol[g_atrDropCount] = symbol;
   g_atrDropStamp[g_atrDropCount] = agora;
   g_atrDropCount++;

   return true;
}

//==================================================
// v1.2.169 (05/11/2026) - P1.132: A IDENTIDADE DO HANDLE DO ATR
//
// MEDIDO no journal do expert de 05/11 entre as 22:10:48 e as 22:11:06, com
// get_expert_journal sobre 47 registos: o MESMO handle=10 serve XAUUSD,
// USDJPY, USDSEK, USDCNH, USDCAD, AUDUSD, USDCZK, USDCHF, GBPUSD, USDSGD e
// NZDUSD; barsCalc=60374 em todos (que e exactamente Bars(XAUUSD,H1)) contra
// barrasSerie 100016 / 72098 / 66894; e o valor devolvido e o mesmo
// ATR=34.857860 em oito pares cujos precos vao de 0.5594 (NZDUSD) a 157.8
// (USDJPY). A guarda de plausibilidade do P1.112 faz o que promete e devolve
// 0.0 ("[ATR] LEITURA SUSPEITA ... ATR%=2487.31"), mas nao pode mudar a
// identidade da serie: ATRCacheDrop + IndicatorRelease + iATR devolvem o
// MESMO handle 10. Foi por isso que as "auto-curas" do P1.113/P1.117/P1.122
// falharam tres vezes - recriar nao desliga o handle da serie errada.
//
// Correcao em tres partes, nenhuma delas a mexer em limites, lote, alvo,
// stop, spread, RR, regra de entrada/saida ou parametro de risco:
//  (1) O handle deixa de ser a unica fonte. Passa a haver um ATR calculado
//      da PROPRIA serie do simbolo (CopyRates + True Range + suavizacao de
//      Wilder, a mesma formula do iATR), que nao depende de handle nenhum.
//  (2) Cada leitura com sucesso e conferida contra esse valor, no maximo uma
//      vez por ATR_VERIFY_SEC por simbolo. Diferenca acima de
//      ATR_IDENTITY_TOL_PCT por cento significa que o handle responde por
//      outra serie: publica-se [ATR] IDENTIDADE ERRADA com os dois valores e
//      devolve-se o valor da serie certa, em vez do ATR do ouro.
//  (3) Depois de ATR_IDENTITY_MAX_FAIL falhas provadas no mesmo build, o
//      simbolo deixa de pedir handles e passa a usar sempre o calculo da
//      serie propria. E fail-closed: sem leitura devolve 0.0, nunca um valor
//      de outro instrumento.
//==================================================
#define ATR_SERIE_TOL_PCT     25.0
#define ATR_IDENTITY_MAX_FAIL  2
// v1.2.207 - P1.3602 / P0-a: 25.0 -> 3.0. MEDIDO em 11/11/2026 no XAUUSD H1:
// o ATR verdadeiro e 0.33-0.35% do preco, portanto a banda de 25% aceitava um
// handle a responder ate 70x o ATR real. A banda de 3% fica acima da
// diferenca legitima entre iATR (Wilder sobre ticks) e ATRFromRates (Wilder
// sobre OHLC) e muito abaixo de qualquer leitura de outro instrumento.
// v1.2.231 (24/11/2026) - P1.3662: 3.0 -> 35.0. A BANDA ESTAVA ABAIXO DO
// ERRO LEGITIMO DA PROPRIA COMPARACAO.
//
// MEDIDO no journal do expert a 24/11/2026 entre as 19:22 e as 19:55, conta
// 420750145, build v1.2.230, comparando o MESMO indicador (iATR) com a
// serie do PROPRIO simbolo:
//   [ATR] IDENTIDADE ERRADA | GOLD   | doHandle=2.850000  | daSerie=3.211651  | 11.3%
//   [ATR] IDENTIDADE ERRADA | Nvidia | doHandle=0.320000  | daSerie=0.421023  | 24.0%
//   [ATR] IDENTIDADE ERRADA | BTCUSD | doHandle=69.460000 | daSerie=82.679562 | 16.0%
//   [ATR] IDENTIDADE ERRADA | ETHUSD | doHandle=2.340000  | daSerie=2.705176  | 13.5%
//   [ATR] IDENTIDADE ERRADA | EURUSD | doHandle=0.000150  | daSerie=0.000139  |  7.9%
// Os cinco desvios estao ENTRE 7,9% e 24,0%, portanto todos acima da banda
// de 3%: a banda acusava "identidade errada" em TODOS os simbolos, em todos
// os ciclos. Um handle preso a serie de OUTRO instrumento nao produz 12-25%:
// o P1.132 e o P1.197 mediram esse caso e os racios sao de 100x a 2274x
// (ATR do ouro em pares de FX, ATR de 45.89 num par que vale 1.28).
// Ou seja: a banda de 3% media a diferenca entre DUAS FORMULAS do mesmo
// indicador (iATR do terminal vs Wilder sobre 290 barras OHLC, com a barra
// em formacao e com saneamento de barras), nao a identidade da serie.
//
// CONSEQUENCIA MEDIDA do falso positivo: a cada ATR_VERIFY_SEC (300 s) o
// simbolo trocava a FONTE do ATR (handle -> serie) e voltava atras quando o
// desvio caia abaixo da banda (ATRIdentityClear). O ATR alimenta stop,
// alvo dinamico e PartialTriggerInATR, logo o dimensionamento oscilava ~15%
// a cada 5 minutos sem que nada no mercado tivesse mudado - o mesmo defeito
// que a nota de 23/11 ja tinha visto como "1563 linhas IDENTIDADE ERRADA e
// volatilidade nao-deterministica".
//
// 35% fica acima da maior divergencia legitima medida (24,0%) e duas ordens
// de grandeza abaixo do menor desvio de uma troca de serie real (10000%).
// Nenhum limite, lote, alvo, stop, spread, preco, RR, regra de entrada ou
// de saida, ou parametro de risco e tocado: muda apenas QUANDO a divergencia
// entre as duas fontes e tratada como prova de troca de instrumento.
#define ATR_IDENTITY_TOL_PCT    35.0
#define ATR_VERIFY_SEC         300
#define ATR_4807_DROP_SEC      900

string   g_atrIdSymbol[ATR_SYMBOL_CACHE];
int      g_atrIdFail[ATR_SYMBOL_CACHE];
bool     g_atrIdRatesOnly[ATR_SYMBOL_CACHE];
datetime g_atrIdStamp[ATR_SYMBOL_CACHE];
datetime g_atrIdDrop[ATR_SYMBOL_CACHE];
int      g_atrIdCount = 0;

int ATRIdentitySlot(string symbol)
{
   for(int i = 0; i < g_atrIdCount; i++)
      if(g_atrIdSymbol[i] == symbol)
         return i;

   if(g_atrIdCount >= ATR_SYMBOL_CACHE)
      return -1;

   g_atrIdSymbol[g_atrIdCount] = symbol;
   g_atrIdFail[g_atrIdCount] = 0;
   g_atrIdRatesOnly[g_atrIdCount] = false;
   g_atrIdStamp[g_atrIdCount] = 0;
   g_atrIdDrop[g_atrIdCount] = 0;
   g_atrIdCount++;

   return g_atrIdCount - 1;
}

bool ATRRatesOnly(string symbol)
{
   int slot = ATRIdentitySlot(symbol);
   if(slot < 0)
      return false;

   return g_atrIdRatesOnly[slot];
}

bool ATRIdentityShouldVerify(string symbol)
{
   int slot = ATRIdentitySlot(symbol);
   if(slot < 0)
      return false;

   datetime agora = TimeCurrent();
   if(g_atrIdStamp[slot] > 0 && agora - g_atrIdStamp[slot] < ATR_VERIFY_SEC)
      return false;

   g_atrIdStamp[slot] = agora;
   return true;
}

void ATRIdentityClear(string symbol)
{
   int slot = ATRIdentitySlot(symbol);
   if(slot < 0)
      return;

   g_atrIdFail[slot] = 0;
}

void ATRIdentityFail(string symbol, double doHandle, double daSerie)
{
   int slot = ATRIdentitySlot(symbol);
   if(slot < 0)
      return;

   // Um falso positivo nao pode matar o handle para sempre: so a falha
   // repetida no mesmo build muda o simbolo para o calculo da serie.
   if(g_atrIdFail[slot] < ATR_IDENTITY_MAX_FAIL)
      g_atrIdFail[slot]++;

   // v1.2.173 - P1.137: FALHA PROVADA REVERIFICA JA NA LEITURA SEGUINTE.
   //
   // A marca de ATR_VERIFY_SEC existe para nao pagar um CopyRates em cada
   // leitura. Mas depois de o desvio ser PROVADO, manter a marca significa
   // continuar a entregar ao pipeline o valor do handle errado durante os
   // 300 s seguintes - que e exactamente o que o P1.132 quis fechar. Com a
   // marca a zero a leitura seguinte volta a conferir e, apos
   // ATR_IDENTITY_MAX_FAIL falhas provadas (2 leituras), o simbolo cai em
   // rates-only, em vez de esperar 10 minutos. Nenhum limite, lote, alvo,
   // stop, spread, preco, RR ou regra de entrada ou de saida e tocado.
   // REFINE 23/11 (auditoria): so REVERIFICA JA na falha CONFIRMADA. Na
   // primeira falha (exoticos: iATR vs ATRFromRates divergem ~5% naturalmente)
   // manter o carimbo evita a oscilacao handle<->serie que gerou 1563 linhas
   // IDENTIDADE ERRADA e volatilidade nao-deterministica no dimensionamento.
   if(g_atrIdFail[slot] >= ATR_IDENTITY_MAX_FAIL)
   {
      g_atrIdStamp[slot] = 0;
      g_atrIdRatesOnly[slot] = true;
   }

   if(AccountLogGatePodeImprimir("atr_identidade_" + symbol + "_" + IntegerToString((long)__DATETIME__), 3600))
      Print("[ATR] IDENTIDADE ERRADA | ", symbol,
            " | doHandle=", DoubleToString(doHandle, 6),
            " | daSerie=", DoubleToString(daSerie, 6),
            " | falhas=", IntegerToString(g_atrIdFail[slot]),
            " | usaHandleAgora=", (g_atrIdRatesOnly[slot] ? "NAO" : "SIM"),
            " | grafico=", _Symbol);
}

void ATRIdentityReset()
{
   g_atrIdCount = 0;
}

// v1.2.172 - P1.135: handle recusado (4807) passa a ser RECRIADO.
//
// MEDIDO no B-031b (job 20260801_20261105, 06/11): o terminal responde
// erro=4807 (ERR_INDICATOR_WRONG_HANDLE) e barsCalc=-1 ao MESMO handle em
// todos os ticks, com barrasSerie=barrasGrafico e serieSync=1. Um handle que
// o terminal declara ERRADO nao aquece com o tempo: ao contrario do ramo de
// 'sem barras' do P1.108/P1.113, onde esperar e o comportamento certo, aqui
// esperar deixa o simbolo dependente da serie para sempre. O P1.134 garante
// que o ATR nao fica cego; este garante que o handle primario volta a existir.
//
// Carimbo por simbolo limita a recriacao a 1x/ATR_4807_DROP_SEC, para um
// terminal que recusa sempre nao ser bombardeado com iATR no tester.
// Nenhum limite, lote, alvo, stop, spread, preco, regra de entrada ou de
// saida muda: muda apenas QUANDO a entrada da cache e descartada.
bool ATRDropShouldForce(string symbol)
{
   int slot = ATRIdentitySlot(symbol);
   if(slot < 0)
      return false;

   datetime agora = TimeCurrent();
   if(g_atrIdDrop[slot] > 0 && agora - g_atrIdDrop[slot] < ATR_4807_DROP_SEC)
      return false;

   g_atrIdDrop[slot] = agora;
   return true;
}

//==================================================
// P1.3671 (06/12/2026) - DELTA: A BANDA GLOBAL ANCORADA NO BID DESCARTA
// HISTORIA LEGITIMA EM TENDENCIA FORTE.
//
// MEDIDO ANTES DE MEXER, com a sonda de leitura Scripts\delta_atr_measure.mq5
// (nenhuma ordem, nenhum ficheiro do EA tocado), na janela real do EA
// (period*20+10 = 290 barras) contra o bid do instante:
//   BTCUSD H1 | 196 de 290 descartadas | sanas=94  | ATR 884.32 vs 883.47
//   BTCUSD H4 | 264 de 290 descartadas | sanas=26  | ATR 2369.18 vs 2033.86 (-14.15%)
//   BTCUSD D1 | 286 de 290 descartadas | sanas=4   | ATR 0.00 SEM LEITURA
//   ETHUSD D1 | 229 de 290 descartadas | sanas=61  | ATR 115.41 vs 118.85 (+2.98%)
//   SOLUSD D1 | 197 de 290 descartadas | sanas=93  | ATR 4.88 vs 5.31 (+8.82%)
//   DOGEUSD D1| 267 de 290 descartadas | sanas=23  | ATR 0.00417 vs 0.00428
//   XRPUSD H4 | 164 de 290 descartadas | sanas=126 | ATR identico
// e ZERO barras descartadas por baixo da banda em todas as series: o descarte
// e todo do lado de CIMA, ou seja historia legitima que negociou acima de
// bid*1.25. Causa: a banda e ancorada no bid de AGORA e a janela cobre ~12
// dias de H1, ~48 dias de H4 e ~290 dias de D1; o BTC caiu ~33% em 12 dias,
// logo tudo o que negociou acima de 58471 passou a ser "impossivel".
//
// O EFEITO NAO E SO PERDER BARRAS: o alisamento de Wilder perde AQUECIMENTO,
// que e exactamente o defeito que o P1.137 mediu e corrigiu ao passar a janela
// de 45 para 290 barras. Com 26 barras de semente o residuo e (13/14)^11 = 46%
// e o ATR sai 14% acima do convergido, que e o numero usado pelo trailing
// (ATRMultiplier=1.2), pelo alvo dinamico e pelo armPts. Com 4 barras nao ha
// leitura nenhuma.
//
// CORRECAO: o criterio deixa de ser GLOBAL (banda contra o bid) e passa a ser
// LOCAL (continuidade com a vizinhanca). Uma barra so e descartada quando nao
// e continua com as barras ao lado: high acima de ATR_SAN_REF_HI_FAC vezes a
// mediana local, low abaixo de ATR_SAN_REF_LO_FAC, preco nao positivo, ou
// high < low. O caso que a guarda original existia para apanhar continua a ser
// apanhado: o USDBRL media 7 barras de 89657 dentro de uma serie de 5.62
// (factor 15950) e o USDCOP 2270000 e 0.61 contra 3312 (factor 685 e 0.0002).
// A mediana e apurada em segunda passagem, para cobrir blocos CONTIGUOS de
// barras corrompidas. A prova de identidade de serie que ja existia acima
// (XAI_FechoPertenceAoSimbolo, 20% contra o bid) NAO foi tocada e continua a
// ser a guarda que recusa uma serie inteira de outro instrumento.
//
// Nenhum limite, lote, alvo, stop, spread, preco, RR, regra de entrada ou de
// saida, ou parametro de risco e alterado: muda QUAIS barras entram no mesmo
// calculo de True Range + Wilder. Quando a serie nao traz barras de outra
// escala - que e o caso normal - o valor devolvido e o mesmo de antes.
//==================================================
#define ATR_SAN_REF_HALF        10     // meia-janela: 21 fechos em volta da barra
#define ATR_SAN_REF_HI_FAC       4.0   // high > mediana local * 4 => outra escala
#define ATR_SAN_REF_LO_FAC       0.25  // low  < mediana local * 0.25 => outra escala

// Mediana de um vetor de doubles (ordena in-place; n <= 2*half+1).
double ATRMedianaDe(double &v[], const int n)
{
   if(n <= 0)
      return 0.0;

   for(int a = 1; a < n; a++)
     {
      double chave = v[a];
      int b = a - 1;

      while(b >= 0 && v[b] > chave)
        {
         v[b + 1] = v[b];
         b--;
        }

      v[b + 1] = chave;
     }

   if(n % 2 == 1)
      return v[n / 2];

   return 0.5 * (v[n / 2 - 1] + v[n / 2]);
}

// Referencia LOCAL da barra i: mediana aparada dos fechos da vizinhanca.
// A primeira mediana e bruta; a segunda corre so sobre os valores que caem na
// banda HI_FAC/LO_FAC em volta dela, o que a torna resistente a um bloco
// contiguo de barras de outra escala (o USDBRL trazia 7 seguidas).
double ATRRefLocal(const MqlRates &rates[], const int i, const int copied, const int half)
{
   double buf[];
   int n = 0;
   int ini = MathMax(0, i - half);
   int fim = MathMin(copied - 1, i + half);

   if(fim < ini)
      return 0.0;

   ArrayResize(buf, fim - ini + 1);

   for(int k = ini; k <= fim; k++)
     {
      if(rates[k].close <= 0.0)
         continue;

      buf[n] = rates[k].close;
      n++;
     }

   if(n <= 0)
      return 0.0;

   double med0 = ATRMedianaDe(buf, n);

   if(med0 <= 0.0)
      return 0.0;

   double loRef = med0 * ATR_SAN_REF_LO_FAC;
   double hiRef = med0 * ATR_SAN_REF_HI_FAC;
   int m = 0;

   for(int k = 0; k < n; k++)
     {
      if(buf[k] < loRef || buf[k] > hiRef)
         continue;

      buf[m] = buf[k];
      m++;
     }

   if(m <= 0)
      return 0.0;

   return ATRMedianaDe(buf, m);
}

// ATR da propria serie do simbolo: True Range + suavizacao de Wilder.
// Nao usa handle, logo nao pode ficar ligado a serie de outro instrumento.
double ATRFromRates(string symbol, ENUM_TIMEFRAMES tf, int period)
{
   if(period < 1)
      return 0.0;

   MqlRates rates[];
   // v1.2.173 - P1.137: A JANELA DE AQUECIMENTO ERA CURTA DE MAIS.
   //
   // MEDIDO no journal do expert a 06/11 as 14:11:29, logo depois do reload
   // do perfil: [ATR] IDENTIDADE ERRADA | XAUUSD | doHandle=15.890000 |
   // daSerie=22.774173 e, no mesmo segundo, USDSGD | doHandle=0.000350 |
   // daSerie=0.000511. Os dois desvios sao o MESMO racio (0.698 e 0.685) em
   // instrumentos sem relacao nenhuma (ouro com duas casas, SGD com seis).
   // Um handle preso noutra serie - que e o que o P1.132 procura - devolve o
   // ATR do OURO dentro de um par de FX: racios de milhares, nunca 0.69. Um
   // racio constante em simbolos diferentes e vies de CALCULO, nao troca de
   // identidade; a comparacao do P1.132 estava a medir o aquecimento DESTA
   // funcao em vez da identidade do handle.
   //
   // Causa: period*3+3 = 45 barras dao apenas 31 iteracoes de Wilder depois
   // da semente SMA, logo o peso que resta a semente e (13/14)^31 = 10% e o
   // valor depende do troco de 45 barras atras, nao do presente. O iATR usa a
   // serie inteira e esta convergido. Numa sessao em que a volatilidade subiu,
   // a semente antiga puxa o resultado para baixo do real; com o ATR a subir
   // depressa, a semente puxa para cima - que e a direcao medida (daSerie >
   // doHandle nos dois simbolos).
   //
   // Com period*20+10 = 290 barras o residuo da semente e (13/14)^275 ~ 1e-9,
   // portanto a funcao passa a devolver o Wilder CONVERGIDO, que e a definicao
   // do ATR e o que o handle devolve. Nenhum limite, lote, alvo, stop, spread,
   // preco, RR, regra de entrada ou de saida muda: muda o valor de um
   // indicador que estava a ser calculado com aquecimento insuficiente.
   int need = period * 20 + 10;
   int copied = CopyRates(symbol, tf, 0, need, rates);
   if(copied < period + 2)
      return 0.0;
   //==================================================
   // v1.2.198 (10/11/2026) - P1.3597: A SERIE TEM DE SER DESTE SIMBOLO
   //
   // MEDIDO a 10/11/2026, build v1.2.197, 15:52:39, grafico USDJPY:
   //   [ATR] SERIE OK | USDBRL | atrSerie=61.4697 | handleRecusado=56
   //   [ATR] IDENTIDADE | USDBRL | serie impossivel descartada |
   //        daSerie=61.4697 | ATR%=1093.65 | mantido doHandle=0.0181
   // O USDBRL vale 5.62 e a FUNCAO DE SERIE devolveu 61.4697: o CopyRates de
   // um par estrangeiro, dentro do contexto de um expert, tambem pode
   // devolver a serie de outro instrumento. Ate aqui a unica defesa era a
   // banda de plausibilidade no fim do GetATR, que recusa o valor mas nao
   // impede a funcao de o produzir - e os dois simbolos mudos do P1.3592
   // ficaram mudos precisamente porque a unica fonte alternativa tambem
   // estava contaminada.
   //
   // CORRECAO: o ultimo fecho da serie copiada tem de estar a menos de
   // XAI_IDENT_TOL_PCT (20%) do preco actual do PROPRIO simbolo. E uma prova
   // de identidade sobre os DADOS, nao sobre o numero do slot do handle, logo
   // vale em qualquer contexto e para qualquer timeframe. Quando falha, a
   // funcao devolve 0.0 (sem leitura), exactamente como ja devolvia quando
   // nao havia barras suficientes: nada e inventado.
   // Nenhum limite, lote, alvo, stop, spread, preco, RR, regra de entrada ou
   // de saida, ou parametro de risco e alterado.
   //==================================================
   double fechoDaSerie = rates[copied - 1].close;

   if(!XAI_FechoPertenceAoSimbolo(symbol, fechoDaSerie, XAI_IDENT_TOL_PCT))
     {
      int digSerie = (int)SymbolInfoInteger(symbol, SYMBOL_DIGITS);

      if(digSerie <= 0)
         digSerie = _Digits;

      if(AccountLogGatePodeImprimir("atr_serie_outro_sim_" + symbol + "_" + IntegerToString((long)__DATETIME__), 3600))
         Print("[ATR] SERIE NAO E DESTE SIMBOLO | ", symbol,
               " | ultimoFecho=", DoubleToString(fechoDaSerie, digSerie),
               " | bid=", DoubleToString(SymbolInfoDouble(symbol, SYMBOL_BID), digSerie),
               " | barras=", IntegerToString(copied),
               " | grafico=", _Symbol,
               " | devolvido=0.0");

      return 0.0;
     }

      //==================================================
   // v1.2.199 (10/11/2026) - P1.3598: A SERIE TRAZ BARRAS DE OUTRA ESCALA
   //
   // MEDIDO a 10/11/2026, build v1.2.198, 15:56:48.319, grafico XAUUSD:
   //   [ATR] IDENTIDADE | USDBRL | serie impossivel descartada |
   //        daSerie=61.4697 | ATR%=1093.57 | limite=5.00%
   // O ultimo fecho da serie estava CERTO (a guarda de identidade do P1.3597
   // deixou passar) e o valor saiu 61.4697 para um par que vale 5.62. A causa
   // e a que o SignalCore ja tinha medido a 15:51:20 com a sonda
   // Scripts/XAI_EmaProbe.mq5, na MESMA serie:
   //   USDBRL | 7 barras de 810 FORA da banda | indices 733..739 |
   //           valores 89657.89780 .. 89658.77740 | bid 5.62110
   //   USDCOP | 7 barras de 810 FORA da banda | valores 2270000.00000,
   //           1.39000, 8965790.44000, 0.61000, 0.13000 | bid 3312.72000
   // Ou seja: nao e a serie INTEIRA de outro instrumento - sao POUCAS barras
   // de outra escala dentro de uma serie por resto correcta. Uma so delas,
   // passada pelo alisamento de Wilder, contamina tudo o que vem depois; por
   // isso o ATR da serie tambem saia impossivel e o simbolo ficava sem leitura.
   //
   // CORRECAO: as barras cujo high/low/fecho nao cabem na banda de
   // ATR_SERIE_TOL_PCT (25%) em volta do preco do PROPRIO simbolo sao
   // descartadas antes do calculo, e o True Range e o alisamento passam a
   // correr sobre as barras que ficaram, em ordem cronologica - o mesmo
   // criterio que o SignalCore ja usa para os fechos. Nada e inventado: se
   // sobrarem menos de 'period + 2' barras sas, devolve 0.0 (sem leitura),
   // como antes.
   // Nenhum limite, lote, alvo, stop, spread, preco, RR, regra de entrada ou
   // de saida, ou parametro de risco e alterado.
   //==================================================
   double refSaneio = SymbolInfoDouble(symbol, SYMBOL_BID);

   if(refSaneio <= 0.0)
      refSaneio = rates[copied - 1].close;

   // P1.3671: loSaneio/hiSaneio ficam como referencia de DIAGNOSTICO apenas -
   // a decisao de descarte passa a ser LOCAL, pela vizinhanca (ATRRefLocal).
   double loSaneio = refSaneio * (1.0 - ATR_SERIE_TOL_PCT / 100.0);
   double hiSaneio = refSaneio * (1.0 + ATR_SERIE_TOL_PCT / 100.0);

   int sanas = 0;
   int descartadas = 0;
   int dentroBandaAntiga = 0;

   //--- PASSAGEM 1: julga cada barra contra a vizinhanca ORIGINAL. O
   // julgamento corre antes de qualquer compactacao, para que a mediana local
   // nunca leia posicoes ja reescritas pelo proprio saneamento.
   bool manter[];
   ArrayResize(manter, copied);

   for(int i = 0; i < copied; i++)
      manter[i] = false;

   for(int i = 0; i < copied; i++)
     {
      if(rates[i].high >= loSaneio && rates[i].low <= hiSaneio &&
         rates[i].close >= loSaneio && rates[i].close <= hiSaneio)
         dentroBandaAntiga++;

      double refLocal = ATRRefLocal(rates, i, copied, ATR_SAN_REF_HALF);

      if(refLocal <= 0.0 ||
         rates[i].high <= 0.0 || rates[i].low <= 0.0 || rates[i].close <= 0.0 ||
         rates[i].high > refLocal * ATR_SAN_REF_HI_FAC ||
         rates[i].low  < refLocal * ATR_SAN_REF_LO_FAC ||
         rates[i].high < rates[i].low)
        {
         descartadas++;
         continue;
        }

      manter[i] = true;
     }

   //--- PASSAGEM 2: compacta preservando a ordem cronologica, como antes.
   for(int i = 0; i < copied; i++)
     {
      if(!manter[i])
         continue;

      rates[sanas].high  = rates[i].high;
      rates[sanas].low   = rates[i].low;
      rates[sanas].close = rates[i].close;
      sanas++;
     }

   if(descartadas > 0)
     {
      if(AccountLogGatePodeImprimir("atr_barras_saneadas_" + symbol + "_" + IntegerToString((long)__DATETIME__), 3600))
         Print("[ATR] BARRAS SANEADAS | ", symbol,
               " | descartadas=", IntegerToString(descartadas), " de ", IntegerToString(copied),
               " | criterio=LOCAL | janela=", IntegerToString(2 * ATR_SAN_REF_HALF + 1),
               " | naBandaAntiga=", IntegerToString(dentroBandaAntiga),
               " | precoRef=", DoubleToString(refSaneio, 5),
               " | grafico=", _Symbol);
     }

   if(sanas < period + 2)
      return 0.0;

   // CopyRates sem ArraySetAsSeries ordena do mais antigo para o mais novo, e
   // o saneamento acima preserva essa ordem (compacta sem trocar posicoes).
   double soma = 0.0;
   for(int i = 1; i <= period; i++)
     {
      double fechoAnterior = rates[i - 1].close;
      double tr = MathMax(rates[i].high - rates[i].low,
                          MathMax(MathAbs(rates[i].high - fechoAnterior),
                                  MathAbs(rates[i].low - fechoAnterior)));
      soma += tr;
     }

   double atr = soma / (double)period;

   for(int i = period + 1; i < sanas; i++)
     {
      double fechoAnterior = rates[i - 1].close;
      double tr = MathMax(rates[i].high - rates[i].low,
                          MathMax(MathAbs(rates[i].high - fechoAnterior),
                                  MathAbs(rates[i].low - fechoAnterior)));
      atr = (atr * (period - 1) + tr) / (double)period;
     }
   return atr;
}

//==================================================
// v1.2.207 (11/11/2026) - P1.3602: A CACHE DEIXA DE CONFIAR NO NUMERO
//
// A chave diz QUEM o numero deve ser. Se o numero gravado ja nao for esse, a
// entrada e descartada SEM IndicatorRelease: o numero passou a pertencer a
// outro indicador e devolve-lo ao terminal apagaria o handle alheio. A leitura
// seguinte cria um handle novo.
// Nenhum limite, lote, alvo, stop, spread, preco, RR, regra de entrada ou de
// saida, ou parametro de risco e tocado aqui: muda apenas QUANDO a cache aceita
// o numero que tem em maos.
//==================================================
string ATRCacheKey(string symbol)
{
   return XAI_HandleKey("ATR", symbol, (ENUM_TIMEFRAMES)Period(),
                        VOLATILITY_ATR_PERIOD);
}

int ATRSymbolHandle(string symbol)
{
   string chave = ATRCacheKey(symbol);

   for(int i = 0; i < g_atrCacheCount; i++)
     {
      if(g_atrCacheSymbol[i] != symbol)
         continue;

      if(XAI_HandleIsOurs(g_atrCacheHandle[i], chave))
         return g_atrCacheHandle[i];

      if(AccountLogGatePodeImprimir(
            "atr_handle_reciclado_" + symbol + "_" +
            IntegerToString((long)__DATETIME__), 300))
         Print("[ATR] HANDLE RECICLADO | ", symbol,
               " | numero=", IntegerToString(g_atrCacheHandle[i]), " | dono=", XAI_HandleOwnerKey(g_atrCacheHandle[i]),
               " | esperado=", chave,
               " | acao=entrada descartada sem IndicatorRelease",
               " | grafico=", _Symbol);

      for(int j = i; j < g_atrCacheCount - 1; j++)
        {
         g_atrCacheSymbol[j] = g_atrCacheSymbol[j + 1];
         g_atrCacheHandle[j] = g_atrCacheHandle[j + 1];
        }

      g_atrCacheCount--;
      g_atrCacheSymbol[g_atrCacheCount] = "";
      g_atrCacheHandle[g_atrCacheCount] = INVALID_HANDLE;

      break;
     }

   if(g_atrCacheCount >= ATR_SYMBOL_CACHE)
      return INVALID_HANDLE;

   // v1.2.152 - P1.113: o handle so nasce depois de a serie do simbolo
   // existir. Antes, um handle criado com a serie ainda por construir ficava
   // ligado a serie do GRAFICO para sempre (medido: ATR do ouro em 7 pares).
   XAI_WaitSeriesReady(symbol, (ENUM_TIMEFRAMES)Period());

   int handle = iATR(symbol, (ENUM_TIMEFRAMES)Period(), VOLATILITY_ATR_PERIOD);

   if(handle == INVALID_HANDLE)
      return INVALID_HANDLE;

   XAI_HandleRegister(handle, chave);

   g_atrCacheSymbol[g_atrCacheCount] = symbol;
   g_atrCacheHandle[g_atrCacheCount] = handle;
   g_atrCacheCount++;

   return handle;
}

//==================================================
// v1.2.152 (05/11/2026) - P1.113: CACHE AUTOLIMPAVEL
//
// A cache por simbolo do P1.108 resolveu o aquecimento, mas guardava para
// sempre o PRIMEIRO handle criado para cada simbolo. Se esse handle nasceu
// enquanto a serie do par ainda nao existia no terminal, ele responde com a
// serie de OUTRO instrumento e nunca mais e substituido - foi exactamente
// isso que manteve o ATR do OURO (29.454290) a ser devolvido em GBPUSD,
// USDJPY, AUDUSD, USDCAD, NZDUSD, USDCHF e USDCNH depois do reload das
// 23:16:40 de 04/11, e que deixou esses pares sem ATR (e sem candle no
// dataset) durante horas.
//
// A leitura invalida passa a deitar fora a entrada da cache, para a leitura
// seguinte criar um handle novo e o simbolo poder sarar sem reiniciar o
// terminal.
//==================================================
void ATRCacheDrop(string symbol)
{
   for(int i = 0; i < g_atrCacheCount; i++)
     {
      if(g_atrCacheSymbol[i] != symbol)
         continue;

      // v1.2.207 - P1.3602: so se devolve ao terminal um numero que AINDA seja
      // o ATR deste simbolo. Um numero reciclado pertence a outro indicador e
      // liberta-lo aqui apagaria o handle alheio.
      if(g_atrCacheHandle[i] != INVALID_HANDLE)
        {
         if(XAI_HandleIsOurs(g_atrCacheHandle[i], ATRCacheKey(symbol)))
            XAI_HandleRelease(g_atrCacheHandle[i]);
         else
            XAI_HandleForgetKey(g_atrCacheHandle[i], ATRCacheKey(symbol));
        }

      for(int j = i; j < g_atrCacheCount - 1; j++)
        {
         g_atrCacheSymbol[j] = g_atrCacheSymbol[j + 1];
         g_atrCacheHandle[j] = g_atrCacheHandle[j + 1];
        }

      g_atrCacheCount--;
      g_atrCacheSymbol[g_atrCacheCount] = "";
      g_atrCacheHandle[g_atrCacheCount] = INVALID_HANDLE;

      return;
     }
}

void ATRReleaseSymbolHandles()
{
   for(int i = 0; i < g_atrCacheCount; i++)
     {
      if(g_atrCacheHandle[i] == INVALID_HANDLE)
         continue;

      // v1.2.207 - P1.3602: idem ATRCacheDrop. So o numero que ainda e deste
      // simbolo volta para o terminal; o resto sai do registo sem release.
      if(XAI_HandleIsOurs(g_atrCacheHandle[i], ATRCacheKey(g_atrCacheSymbol[i])))
         XAI_HandleRelease(g_atrCacheHandle[i]);
      else
         XAI_HandleForgetKey(g_atrCacheHandle[i], ATRCacheKey(g_atrCacheSymbol[i]));

      g_atrCacheSymbol[i] = "";
      g_atrCacheHandle[i] = INVALID_HANDLE;
     }

   g_atrCacheCount = 0;
}



//==================================================
// INIT
//==================================================

bool InitATR()
{

   // v1.2.149 - P1.108: a cache e indexada por simbolo mas o timeframe entra
   // na criacao do handle (PERIOD_CURRENT), logo os handles antigos
   // responderiam com o periodo errado numa mudanca de timeframe.
   ATRReleaseSymbolHandles();

   // v1.2.207 - P1.3602 / P0-c: DEIXA DE HAVER UM SEGUNDO DONO.
   // Antes, aqui nascia um iATR proprio para _Symbol, ao lado do iATR da cache
   // por simbolo: dois numeros para o mesmo par e, quando um era libertado, o
   // outro continuava a apontar para um numero reciclado. O handle do simbolo
   // do grafico passa a ser o da cache - um dono unico, com chave registada.
   volatilityATRHandle = ATRSymbolHandle(_Symbol);


   if(volatilityATRHandle == INVALID_HANDLE)
   {
      Print("Erro criando ATR");
      return false;
   }


   ArraySetAsSeries(
      volatilityATRBuffer,
      true
   );


   return true;

}



//==================================================
// GET ATR
//==================================================

double GetATRInstance()
{

   if(volatilityATRHandle == INVALID_HANDLE)
      return 0.0;



   if(
      CopyBuffer(
         volatilityATRHandle,
         0,
         0,
         3,
         volatilityATRBuffer
      ) <= 0
   )
      return 0.0;



   return NormalizeDouble(
      volatilityATRBuffer[0],
      _Digits
   );

}


//==================================================
// v1.2.155 (05/11/2026) - P1.116: o ATR sem leitura nao dizia PORQUE
//
// MEDIDO no journal do expert as 23:45-23:51 de 04/11, build v1.2.154, master
// USDCNH H1: as linhas [CENARIO] do ciclo saem com ATR% real em nove simbolos
// (EURUSD 0.12, GBPUSD 0.10, USDJPY 0.12, NZDUSD 0.17, USDCAD 0.10, USDCHF
// 0.15) e com "ATR%=sem leitura" exactamente em XAUUSD e USDCNH. No MESMO
// segundo, a sonda Scripts/XAI_AtrDiag.mq5 executada no grafico USDCNH H1 as
// 23:50:44 leu ATR nos dois: XAUUSD atr=29.543571 atrPct=0.7145 barsCalc=60353
// copy=1; USDCNH atr=0.002889 atrPct=0.0433 barsCalc=66871 copy=1; err=0.
// A serie existe, o simbolo esta sincronizado e o indicador aquece, logo o
// zero vem do getter do EA - e nao podia ser nomeado porque GetATR(string)
// tem TRES saidas silenciosas que devolvem 0.0 sem escrever nada: serie nao
// provada (XAI_SymbolDataReady), handle invalido e CopyBuffer sem barras.
// O ADX tem ADXLogNoRead desde o P1.91; o ATR nao tinha equivalente, e foi
// por isso que este defeito atravessou varios ciclos de medicao sem nome.
// Esta funcao NAO altera valor nenhum: publica o motivo em 1 linha por
// simbolo por hora por CONTA, com o handle e as barras calculadas, para a
// proxima medicao dizer QUAL dos tres ramos dispara. Nenhum limite, lote,
// alvo, stop, spread, preco, regra de entrada ou de saida, ou parametro de
// risco e tocado: muda o texto de um diagnostico que antes nao existia.
// v1.2.159 - P1.121: a chave do portao leva a marca de COMPILACAO, senao o
// ficheiro de Common\Files gravado por um build antigo calava o build novo.
//==================================================
void ATRLogNoRead(string symbol, string motivo)
  {
   // P1.133: o contador sobrevive ao throttle - a linha diz QUANTAS vezes
   // o ramo disparou, nao so que disparou. Sem isto, com o gate a filtrar,
   // a frequencia do defeito ficaria invisivel no journal.
   static int s_ocorrSemLeitura = 0;
   s_ocorrSemLeitura++;
   if(!AccountLogGatePodeImprimir("atr_no_read_" + symbol + "_" + IntegerToString((long)__DATETIME__), 3600))
      return;

   Print("[ATR] SEM LEITURA | ", symbol,
         " | ", motivo,
         " | ocorrencias_instancia=", IntegerToString(s_ocorrSemLeitura),
         " | grafico=", _Symbol);
  }

double GetATR(string symbol)
{
   // v1.2.150 - P1.109: o simbolo do grafico deixa de usar o handle
   // criado em OnInit (ver a nota do wrapper GetATR() mais abaixo).
   if(symbol=="")
      symbol=_Symbol;

   // v1.2.152 - P1.113: sem serie provada nao ha leitura. O simbolo do
   // grafico passa sempre; um par estrangeiro so le depois de o terminal
   // declarar a serie sincronizada e com barras (ver SymbolDataReady.mqh).
   // v1.2.155 - P1.116: avaliar a prontidao UMA vez e publicar o motivo
   bool xaiSeriePronta = XAI_SymbolDataReady(symbol);
   if(!xaiSeriePronta)
      ATRLogNoRead(symbol, "serie do simbolo nao provada (XAI_SymbolDataReady=false)");
   if(!xaiSeriePronta)
      return 0.0;

   // Normaliza com os digitos do proprio simbolo (nao do chart),
   // senao ATR de pares com mais casas (ex: EURUSD, 5 digitos)
   // e arredondado a zero (NormalizeDouble(x,_Digits) com _Digits=2).
   int symbolDigits=(int)SymbolInfoInteger(symbol, SYMBOL_DIGITS);
   if(symbolDigits<=0)
      symbolDigits=_Digits;

   // v1.2.149 - P1.108: handle por simbolo, em CACHE, e nunca libertado
   // na leitura. Era a libertacao imediata que impedia o aquecimento.
   // v1.2.169 - P1.132: simbolo cuja identidade foi provada errada
   // ATR_IDENTITY_MAX_FAIL vezes neste build deixa de pedir handles. O valor
   // continua a vir da propria serie, logo nao ha risco de ler outro
   // instrumento; sem leitura devolve 0.0 e o resto do pipeline trata o zero
   // como sempre tratou (fail-closed).
   if(ATRRatesOnly(symbol))
     {
      double atrSerie=ATRFromRates(symbol, (ENUM_TIMEFRAMES)Period(), VOLATILITY_ATR_PERIOD);
      if(atrSerie>0.0)
         return NormalizeDouble(atrSerie, symbolDigits);
     }

   int handle=ATRSymbolHandle(symbol);
   if(handle==INVALID_HANDLE)
     {
      ATRLogNoRead(symbol, "handle invalido (ATRSymbolHandle sem entrada na cache)");
      return 0.0;
     }
   // handle ja validado no bloco acima; verificacao duplicada removida.

   double buf[];
   ArraySetAsSeries(buf, true);

   double result=0.0;

   if(CopyBuffer(handle, 0, 0, 1, buf) > 0)
     {
      result=NormalizeDouble(buf[0], symbolDigits);
      ATRStaleClear(symbol);   // v1.2.157 - P1.118: aqueceu, zera a marca de falha

      // v1.2.169 - P1.132: a leitura do handle so vale se for a serie DESTE
      // simbolo. Uma vez por ATR_VERIFY_SEC confere-se contra o ATR calculado
      // da propria serie; desvio acima de ATR_IDENTITY_TOL_PCT e prova de
      // handle preso noutra serie (medido: ATR do ouro em oito pares). Nesse
      // caso devolve-se o valor da serie certa e conta-se a falha, em vez de
      // entregar ao pipeline o ATR de outro instrumento.
      // v1.2.243 (25/11/2026) - P1.3663: O AQUECIMENTO DO HANDLE NAO E TROCA DE SERIE.
      //
      // MEDIDO no reload das 03:33:00.889 de 25/11/2026, build v1.2.242, conta
      // 420750145, grafico BTCUSD M5, bid~59185:
      //   [ATR] IDENTIDADE ERRADA | BTCUSD | doHandle=191.790000 |
      //        daSerie=122.073829 | falhas=1 | usaHandleAgora=SIM
      // 57,1% de desvio, acima da banda de 35%. Na MESMA sessao, dez minutos
      // depois, a sonda Scripts/XAI_LockAtrProbe.ex5 mediu no mesmo simbolo
      //   handle[0]=116.93 | serie_formacao=124.35 | razao=0.9403 | barsCalc=100053
      // ou seja 6,0%: convergiu. E o handle CAIU 39% (191,79 -> 116,93)
      // enquanto a serie ficou parada (122,07 -> 124,35), com o mercado calmo.
      // Um handle preso a serie de OUTRO instrumento nao desce 39% em dez
      // minutos; um buffer lido antes de o indicador acabar de calcular desce.
      // O valor inicial saiu de janela parcial (a que continha a queda do dia,
      // 60079 -> 58930): a comparacao media aquecimento contra uma serie de
      // 290 barras ja convergida, nao a identidade da serie.
      // CORRECAO: so confere quando o handle cobre a MESMA janela que
      // ATRFromRates usa (period*20+10 barras). Antes disso nao ha comparacao
      // possivel e nada e contado como falha; o carimbo de ATR_VERIFY_SEC
      // tambem nao e gasto, logo a primeira leitura ja convergida verifica.
      // Nenhum limite, lote, alvo, stop, spread, preco, RR, regra de entrada
      // ou de saida, ou parametro de risco muda: muda QUANDO a divergencia
      // entre as duas fontes pode ser tratada como prova de troca de serie.
      if((int)BarsCalculated(handle) >= VOLATILITY_ATR_PERIOD * 20 + 10 && ATRIdentityShouldVerify(symbol))
        {
         double atrDaSerie=ATRFromRates(symbol, (ENUM_TIMEFRAMES)Period(), VOLATILITY_ATR_PERIOD);
         if(atrDaSerie>0.0 && result>0.0)
           {
            double desvio=MathAbs(result-atrDaSerie)/atrDaSerie*100.0;
            if(desvio>ATR_IDENTITY_TOL_PCT)
              {
               //================================================
               // v1.2.183 (07/11/2026) - P1.137
               // A IDENTIDADE ERRADA ESCOLHIA O LADO ERRADO
               //================================================
               // MEDIDO no reload das 00:07:12 e 00:07:38 de 07/11, build
               // v1.2.182, conta 113568614:
               //   [ATR] IDENTIDADE ERRADA | USDCLP | doHandle=4.315000 |
               //        daSerie=203.576255 | falhas=1 | usaHandleAgora=SIM
               //   [ATR] LEITURA SUSPEITA | USDCLP | ATR=203.576300 |
               //        preco=971.0500 | ATR%=20.96
               //   [ATR] IDENTIDADE ERRADA | USDCOP | doHandle=14.780000 |
               //        daSerie=73950.936209 | falhas=1 | usaHandleAgora=SIM
               //   [ATR] LEITURA SUSPEITA | USDCOP | ATR=73950.940000 |
               //        preco=3251.56 | ATR%=2274.32
               // O handle dava o ATR PLAUSIVEL (4.315 sobre 971.05 = 0.44%;
               // 14.78 sobre 3251.56 = 0.45%) e a serie dava o impossivel
               // (20.96% e 2274.32%). A regra existente assumia sempre que o
               // handle era o culpado e substituia-o pelo valor da serie, ou
               // seja escolhia o lado errado exactamente nos dois simbolos.
               // Pior: ATRIdentityFail contava a falha e, apos
               // ATR_IDENTITY_MAX_FAIL=2 leituras, ATRRatesOnly(symbol) ficava
               // verdadeiro para o resto do build - o simbolo passava a ler a
               // serie errada para sempre e a guarda de plausibilidade
               // devolvia 0.0 em cada ciclo: ATR permanentemente sem leitura.
               // CORRECCAO: quando a serie e fisicamente impossivel (> 
               // ATR_MAX_PLAUSIBLE_PCT do preco) ela nao pode ser a leitura
               // certa. Nesse caso mantem-se o valor do handle, a falha NAO e
               // contada (ATRIdentityClear) e a escolha fica publicada uma vez
               // por simbolo por build. Quando a serie e plausivel, o
               // comportamento anterior mantem-se intacto: adopta-se a serie
               // e conta-se a falha. Nenhum limite, lote, stop, alvo, spread,
               // preco, regra de entrada ou de saida muda: muda de ONDE vem o
               // ATR quando as duas fontes discordam e uma delas e absurda.
               double precoRef = SymbolInfoDouble(symbol, SYMBOL_BID);

               bool seriePlausivel = true;

               if(precoRef > 0.0)
                  seriePlausivel = ((atrDaSerie / precoRef) * 100.0 <= ATR_MAX_PLAUSIBLE_PCT);

               if(!seriePlausivel)
                 {
                  ATRIdentityClear(symbol);

                  if(AccountLogGatePodeImprimir("atr_id_serie_maluca_" + symbol + "_" + IntegerToString((long)__DATETIME__), 3600))
                     Print("[ATR] IDENTIDADE | ", symbol,
                           " | serie impossivel descartada | daSerie=", DoubleToString(atrDaSerie, symbolDigits),
                           " | ATR%=", DoubleToString((atrDaSerie / precoRef) * 100.0, 2),
                           " | limite=", DoubleToString(ATR_MAX_PLAUSIBLE_PCT, 2), "%",
                           " | mantido doHandle=", DoubleToString(result, symbolDigits),
                           " | grafico=", _Symbol);
                 }
               else
                 {
                  ATRIdentityFail(symbol, result, atrDaSerie);
                  result=NormalizeDouble(atrDaSerie, symbolDigits);
                 }
              }
            else
               ATRIdentityClear(symbol);
           }
        }
     }
   else
     {
      // v1.2.152 - P1.113: sem barras o handle CONTINUA na cache. Retira-lo
      // aqui seria repetir o defeito do P1.108: libertar durante o
      // aquecimento impede o indicador de aquecer.
      int copyErr=GetLastError();
      int barsCalcAgora=(int)BarsCalculated(handle);
      // v1.2.172 - P1.135: 4807 e handle ERRADO, nao handle a aquecer. Deita
      // fora a entrada da cache (no maximo 1x/ATR_4807_DROP_SEC por simbolo)
      // para a leitura seguinte criar handle novo. A serie do P1.134 continua
      // a servir o valor enquanto o handle nao volta.
      if(copyErr == 4807 && ATRDropShouldForce(symbol))
        {
         ATRCacheDrop(symbol);

         if(AccountLogGatePodeImprimir("atr_handle_recriado_" + symbol + "_" + IntegerToString((long)__DATETIME__), 3600))
            Print("[ATR] HANDLE RECRIADO | ", symbol,
                  " | erro=4807 (ERR_INDICATOR_WRONG_HANDLE) | barsCalc=", IntegerToString(barsCalcAgora),
                  " | entrada antiga removida da cache | grafico=", _Symbol);
        }


      // v1.2.171 - P1.134: um handle recusado nao pode cegar o ATR.
      // MEDIDO no B-031b a 06/11 00:26: no tester o handle 10 e recusado
      // pelo terminal (erro=4807, barsCalc=-1) em todos os ticks depois da
      // virada de dia simulada, com barrasSerie=barrasGrafico e serieSync=1.
      // O P1.132 so mandava ler a serie DEPOIS de ATR_IDENTITY_MAX_FAIL
      // falhas de IDENTIDADE, e essas so contam quando o CopyBuffer devolve
      // valor: com o handle sempre recusado o simbolo nunca chegava ao
      // rates-only e o ATR ficava em 0.0 para sempre (fail-closed). Aqui a
      // serie do proprio simbolo passa a ser a primeira alternativa quando
      // o handle falha, logo o ATR fica disponivel mesmo com handle morto.
      // Nenhum limite, lote, alvo, stop, spread, preco ou regra de entrada
      // ou de saida muda: muda de ONDE vem o ATR quando o handle nao serve.
      double atrDaSerieAgora=ATRFromRates(symbol, (ENUM_TIMEFRAMES)Period(), VOLATILITY_ATR_PERIOD);
      if(atrDaSerieAgora>0.0)
        {
         if(AccountLogGatePodeImprimir("atr_rates_ok_" + symbol + "_" + IntegerToString((long)__DATETIME__), 3600))
            Print("[ATR] SERIE OK | ", symbol,
                  " | atrSerie=", DoubleToString(atrDaSerieAgora, symbolDigits),
                  " | handleRecusado=", IntegerToString(handle),
                  " | barsCalc=", IntegerToString(barsCalcAgora),
                  " | erro=", IntegerToString(copyErr),
                  " | grafico=", _Symbol);
         return NormalizeDouble(atrDaSerieAgora, symbolDigits);
        }
      // v1.2.160 - P1.122: a falha passa a publicar a IDENTIDADE do handle.
      // MEDIDO no mestre USDCNH,H1 a 05/11 entre as 18:51:02 e as 19:07:18: a
      // MESMA instancia alterna [CENARIO] USDCNH | ATR%=0.03 (leitura boa) e
      // ATR%=sem leitura(atr=0.000000,bid=6.665560) a cada ~90 s, o que prova
      // que o handle deste simbolo nao esta morto - o "nunca aquece" do P1.119
      // descrevia mal o defeito. O que a linha nao dizia era QUAL das duas
      // causas: serie sem barras no terminal, ou handle ligado a serie de
      // OUTRO simbolo. barsCalc (do handle) ao lado de barrasSerie (da serie
      // pedida) separa os dois casos: iguais = handle certo, diferentes =
      // handle preso noutra serie. serieSync diz se o terminal considera a
      // serie sincronizada. Nenhum limite, lote, alvo, stop, spread, preco,
      // regra de entrada ou de saida, ou parametro de risco foi alterado.
      long xaiSerieSync=0;
      SeriesInfoInteger(symbol, (ENUM_TIMEFRAMES)Period(), SERIES_SYNCHRONIZED, xaiSerieSync);
      ATRLogNoRead(symbol, "CopyBuffer sem barras | barsCalc=" + IntegerToString(barsCalcAgora) + " | erro=" + IntegerToString(copyErr)
                   + " | handle=" + IntegerToString(handle)
                   + " | barrasSerie=" + IntegerToString(Bars(symbol, (ENUM_TIMEFRAMES)Period()))
                   + " | barrasGrafico=" + IntegerToString(Bars(_Symbol, (ENUM_TIMEFRAMES)Period()))
                   + " | serieSync=" + IntegerToString((int)xaiSerieSync)
                   + " | bid=" + DoubleToString(SymbolInfoDouble(symbol, SYMBOL_BID), symbolDigits));

      // v1.2.157 - P1.118: handle que NUNCA aquece. MEDIDO as 15:14:25 e
      // 15:14:47: XAUUSD e USDCNH ainda com ATR%=sem leitura mais de dois
      // minutos depois do arranque, enquanto uma sonda com handle novo leu os
      // dois (atrPct 0.5485 e 0.0313). Como este ramo devolve 0.0 sem valor,
      // a guarda de plausibilidade nao o ve e o ATRCacheDrop do P1.117 nunca
      // dispara. O P1.108 proibe deitar o handle fora no PRIMEIRO CopyBuffer
      // falhado; aqui so se deita fora quando a MESMA falha dura ha mais de
      // ATR_STALE_RECREATE_SEC, e uma leitura com exito limpa a marca.
      if(ATRStaleExpired(symbol) && ATRCacheDropAllowed(symbol))
        {
         ATRCacheDrop(symbol);

         if(AccountLogGatePodeImprimir("atr_handle_morto_" + symbol + "_" + IntegerToString((long)__DATETIME__), 3600))
            Print("[ATR] HANDLE MORTO | ", symbol,
                  " | sem barras ha ", IntegerToString(ATR_STALE_RECREATE_SEC), " s",
                  " | barsCalc=", IntegerToString(barsCalcAgora),
                  " | erro=", IntegerToString(copyErr),
                  " | entrada removida da cache | grafico=", _Symbol);
        }
      return 0.0;
     }

   // v1.2.149 - P1.108: handle NAO libertado aqui; fica na cache e e
   // libertado em ReleaseATR e em InitATR. Sem barras calculadas o
   // resultado e 0.0 e a leitura seguinte ja encontra o indicador quente.

   // v1.2.151 - P1.112: guarda de plausibilidade. MEDIDO a 22:46:55 de 04/11:
   // [CENARIO] USDJPY | VOLATILIDADE_ALTA | ADX=33.2 | ATR%=17.97 - o ATR do
   // OURO (28.39) lido num par de iene (158.354), 150x o ATR real (0.195).
   // Aqui o valor absurdo deixa de sair como se fosse leitura: devolve 0.0
   // (o consumidor trata como sem leitura, o mesmo caminho de quando o
   // indicador ainda aquece) e escreve uma linha com os DOIS simbolos, para
   // a proxima medicao dizer QUAL instancia le o par errado.
   if(result > 0.0)
     {
      double precoAtual = SymbolInfoDouble(symbol, SYMBOL_BID);
      if(precoAtual > 0.0 && (result / precoAtual) * 100.0 > ATR_MAX_PLAUSIBLE_PCT)
        {
         if(AccountLogGatePodeImprimir("atr_absurdo_" + symbol + "_" + IntegerToString((long)__DATETIME__), 3600))
            Print("[ATR] LEITURA SUSPEITA | ", symbol,
                  " | ATR=", DoubleToString(result, 6),
                  " | preco=", DoubleToString(precoAtual, symbolDigits),
                  " | ATR%=", DoubleToString((result / precoAtual) * 100.0, 2),
                  " | grafico=", _Symbol,
                  " | handle=", IntegerToString(handle),
                  " | barsCalc=", IntegerToString(BarsCalculated(handle)),
                  " | barrasSerie=", IntegerToString(Bars(symbol, (ENUM_TIMEFRAMES)Period())),
                  " | barrasGrafico=", IntegerToString(Bars(_Symbol, (ENUM_TIMEFRAMES)Period())),
                  " | devolvido=0.0");

         // v1.2.152 - P1.113: valor impossivel = handle preso a serie de
         // outro instrumento. A entrada sai da cache e o simbolo sara na
         // leitura seguinte, com um handle novo (v1.2.156 - P1.117).
         // A queda e limitada a uma por simbolo a cada ATR_DROP_GATE_SEC
         // segundos, para nao repetir o defeito do P1.108 (handle libertado
         // antes de aquecer).
         if(ATRCacheDropAllowed(symbol))
            ATRCacheDrop(symbol);

         
         //==================================================
         // v1.2.197 (10/11/2026) - P1.3596: O SIMBOLO NAO FICA CEGO
         //
         // MEDIDO no journal do expert a 10/11/2026, build v1.2.196, com os
         // 15 graficos no perfil XAU_AI_PRO_15CHARTS_Q071:
         //   15:04:04.876 XAU_AI_PRO (USDBRL,M5)  [ATR] LEITURA SUSPEITA |
         //        USDBRL | ATR=3015.190400 | preco=5.6202 | ATR%=53649.17 |
         //        handle=10 | barsCalc=2228 | barrasSerie=24862 | devolvido=0.0
         //   15:10:55.328 XAU_AI_PRO (USDBRL,M5)  [ATR] LEITURA SUSPEITA |
         //        USDBRL | ATR=3015.190500 | preco=5.6251 | ATR%=53602.43 |
         //        handle=10 | barsCalc=2228 | barrasSerie=24862 | devolvido=0.0
         //   15:04:42.852 XAU_AI_PRO (USDSGD,H1)  [ATR] LEITURA SUSPEITA |
         //        USDSGD | ATR=45.894210 | preco=1.28246 | ATR%=3578.61 |
         //        handle=30 | barsCalc=60435 | barrasSerie=100013 | devolvido=0.0
         //
         // A linha ja PROVA a troca de serie por duas vias independentes:
         // (a) barsCalc <> barrasSerie - o handle responde por uma serie com
         //     outro numero de barras (60435 e exactamente Bars(XAUUSD,H1),
         //     medido antes no P1.132; 2228 e a serie H1 do proprio USDBRL num
         //     grafico M5 que pediu 24862 barras);
         // (b) o valor - 45.89 e o ATR do OURO lido dentro do USDSGD.
         // A guarda do P1.112 faz o que promete e recusa o valor, mas o unico
         // caminho de saida era devolver 0.0 e mandar a entrada da cache fora.
         // Recriar NAO cura: o proprio P1.132 mediu que ATRCacheDrop +
         // IndicatorRelease + iATR devolvem o MESMO handle. Logo o simbolo
         // ficava sem ATR de forma permanente, e o P1.108 ja tinha medido o
         // custo disso: o candle nao e gravado no dataset
         // (AI/DataLogger.mqh regressa no [DATA] SEM LEITURA antes do
         // FileWrite) e em Core/ExecutionEngine.mqh o armPts cai para
         // StoplessArmMinPoints, um fail-open no portao MinSimulationRR.
         //
         // CORRECCAO: quando o valor do handle e fisicamente impossivel, a
         // funcao que ja existe para este fim - ATRFromRates(), True Range +
         // suavizacao de Wilder sobre a PROPRIA serie do simbolo, sem handle
         // nenhum - passa a ser tentada ANTES de desistir. Se devolver um valor
         // plausivel pela MESMA banda do P1.112, e esse o valor devolvido; se
         // tambem for impossivel, devolve-se 0.0 como antes (fail-closed, nada
         // inventado). A falha e contada no mecanismo do P1.132, portanto ao
         // fim de ATR_IDENTITY_MAX_FAIL leituras provadas o simbolo passa a
         // rates-only e deixa de pedir handles de todo.
         // Nenhum limite, lote, alvo, stop, spread, preco, RR, regra de
         // entrada ou de saida, ou parametro de risco e alterado: muda apenas
         // de ONDE vem o ATR quando o handle esta provado errado, e hoje esse
         // caminho devolve zero.
         //==================================================
         double atrDaSerieGuarda = ATRFromRates(symbol, (ENUM_TIMEFRAMES)Period(), VOLATILITY_ATR_PERIOD);

         if(atrDaSerieGuarda > 0.0 &&
            (atrDaSerieGuarda / precoAtual) * 100.0 <= ATR_MAX_PLAUSIBLE_PCT)
           {
            ATRIdentityFail(symbol, result, atrDaSerieGuarda);

            if(AccountLogGatePodeImprimir("atr_serie_assume_" + symbol + "_" + IntegerToString((long)__DATETIME__), 3600))
               Print("[ATR] SERIE ASSUME | ", symbol,
                     " | handle provado errado | doHandle=", DoubleToString(result, symbolDigits),
                     " | daSerie=", DoubleToString(atrDaSerieGuarda, symbolDigits),
                     " | ATR%serie=", DoubleToString((atrDaSerieGuarda / precoAtual) * 100.0, 2),
                     " | handle=", IntegerToString(handle),
                     " | barsCalc=", IntegerToString(BarsCalculated(handle)),
                     " | barrasSerie=", IntegerToString(Bars(symbol, (ENUM_TIMEFRAMES)Period())),
                     " | devolvido=daSerie | grafico=", _Symbol);

            return NormalizeDouble(atrDaSerieGuarda, symbolDigits);
           }

         return 0.0;
        }
     }

   return result;
}



//==================================================
double GetATR()
{
   // v1.2.150 - P1.109: o simbolo do grafico passa a ler pela cache por
   // simbolo, tal como o GetADX e o GetRSI ja faziam. O handle unico criado
   // em OnInit sobrevivia ao reload do perfil e podia devolver a serie de
   // OUTRO par (medido a 22:46:55: [CENARIO] USDJPY | ADX=33.2 | ATR%=17.97,
   // que sao o ADX e o ATR do XAUUSD). A leitura antiga fica em
   // GetATRInstance() e so e usada se alguem a chamar de proposito.
   return GetATR(_Symbol);
}


// RELEASE
//==================================================

void ReleaseATR()
{

   // v1.2.207 - P1.3602 / P0-c: o numero em volatilityATRHandle e o MESMO que
   // a cache por simbolo guarda. ATRReleaseSymbolHandles ja o devolve ao
   // terminal (e so se ainda for nosso), portanto libertar outra vez aqui
   // devolveria um numero que ja nao pertence a este programa.
   ATRReleaseSymbolHandles();

   volatilityATRHandle = INVALID_HANDLE;

}



//==================================================
// ATR POINTS
//==================================================

double GetATRPoints()
{

   double atr =
      GetATR();


   if(atr <= 0)
      return 0;



   return(
      atr /
      _Point
   );

}



//==================================================
// VOLATILITY FILTER
//==================================================

bool GoodVolatility(
   double minATRPoints
)
{

   double points =
      GetATRPoints();


   if(points <= 0)
      return false;


   return(
      points >= minATRPoints
   );

}



//==================================================
// AI VOLATILITY SCORE
//==================================================

double GetVolatilityScore()
{

   double atrPoints =
      GetATRPoints();



   if(atrPoints >= 300)
      return 100;


   if(atrPoints >= 150)
      return 80;


   if(atrPoints >= 70)
      return 60;


   if(atrPoints >= 30)
      return 40;


   return 20;

}



//==================================================
// HIGH VOLATILITY
//==================================================

bool HighVolatility(
   double multiplier
)
{

   double atr =
      GetATR();


   if(atr <= 0)
      return false;



   double averageATR = 0;


   // v1.2.150 - P1.109: a media de 20 barras tem de vir do MESMO
   // handle que o valor comparado, senao compara dois simbolos.
   int hVol = ATRSymbolHandle(_Symbol);
   int copied = 0;

   if(hVol != INVALID_HANDLE)
      copied = CopyBuffer(
         hVol,
         0,
         1,
         20,
         volatilityATRBuffer
      );


   if(copied <= 0)
      return false;



   for(int i=0;i<copied;i++)
      averageATR += volatilityATRBuffer[i];


   averageATR /= copied;



   return(
      atr >=
      averageATR * multiplier
   );

}



//==================================================
// MARKET STATE
//==================================================

bool IsLowVolatility()
{

   return(
      GetATRPoints() < 30
   );

}



bool IsNormalVolatility()
{

   double p =
      GetATRPoints();


   return(
      p >= 30 &&
      p < 150
   );

}



//==================================================
// v1.2.261 (02/12/2026) - P1.3691: PRE-AQUECIMENTO DO ATR NO OnInit
//
// MEDIDO no journal das 13:09-14:45 de 02/12/2026 (build v1.2.260, 12
// graficos M5): o primeiro ciclo depois de cada reload decide com ATR a
// zero, porque o handle nasce dentro do OnTick e o MT5 calcula de forma
// assincrona. GetATR devolve 0.0, MarketVolatilityPercent devolve -1 e
// IsGoodMarket responde false - a instancia paga o aquecimento em
// [VALIDATION] BLOCK, que parece veto de mercado e nao e.
// Esta funcao NAO decide nada: cria o handle e forca a primeira leitura no
// OnInit, quando ainda nao ha sinal nenhum a avaliar, para o OnTick
// encontrar a serie ja quente. A espera e limitada por simbolo (250 ms) e
// por orcamento total, e o simbolo do grafico vai primeiro.
// Nenhum limite, lote, alvo, stop, spread, preco, RR, regra de entrada ou
// de saida, ou parametro de risco e tocado.
//==================================================
int ATRPreWarmSymbols(string listaCsv, int orcamentoMs = 3000)
  {
   // No tester o aquecimento so alongaria cada passe; a producao e o alvo.
   if(MQLInfoInteger(MQL_TESTER))
      return 0;

   string alvos[];
   ArrayResize(alvos, 1);
   alvos[0] = _Symbol;   // o simbolo desta instancia decide primeiro

   string partes[];
   int nPartes = StringSplit(listaCsv, ',', partes);

   for(int i = 0; i < nPartes; i++)
     {
      string s = partes[i];
      StringTrimLeft(s);
      StringTrimRight(s);

      if(StringLen(s) == 0)
         continue;

      // nome que o broker nao tem nao gasta espera nenhuma
      if(!SymbolSelect(s, true))
         continue;

      bool ja = false;
      for(int j = 0; j < ArraySize(alvos); j++)
         if(alvos[j] == s)
           {
            ja = true;
            break;
           }

      if(ja)
         continue;

      int n = ArraySize(alvos);
      ArrayResize(alvos, n + 1);
      alvos[n] = s;
     }

   int nAlvos    = ArraySize(alvos);
   int comHandle = 0;
   int comLeitura = 0;
   int semSerie  = 0;
   ulong t0      = GetTickCount();

   for(int i = 0; i < nAlvos; i++)
     {
      // orcamento: o OnInit nunca fica refem de um simbolo lento
      if((int)(GetTickCount() - t0) > orcamentoMs)
         break;

      string sym = alvos[i];

      if(!XAI_WaitSeriesReady(sym, (ENUM_TIMEFRAMES)Period(), 250))
        {
         semSerie++;
         continue;
        }

      if(ATRSymbolHandle(sym) != INVALID_HANDLE)
         comHandle++;

      // a primeira leitura forca o CopyBuffer; sem barras o getter devolve
      // 0.0 e o ramo de aquecimento fica publicado como sempre
      if(GetATR(sym) > 0.0)
         comLeitura++;
     }

   Print("[ATR] PRE-AQUECIMENTO | grafico=", _Symbol,
         " | alvos=", nAlvos,
         " | serie_pronta=", nAlvos - semSerie,
         " | com_handle=", comHandle,
         " | com_leitura=", comLeitura,
         " | ms=", (int)(GetTickCount() - t0));

   return comLeitura;
  }



bool IsExtremeVolatility()
{

   return(
      GetATRPoints() >= 300
   );

}



#endif
