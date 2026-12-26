// XAU_AI_PRO v1.2.9
#ifndef HANDLEREGISTRY_MQH
#define HANDLEREGISTRY_MQH

//==================================================
// v1.2.207 (11/11/2026) - P1.3602: O NUMERO DO HANDLE NAO DIZ O QUE E
//
// MEDIDO no journal de 11/11/2026, build v1.2.206, grafico XAUUSD,H1:
//   15:13:07.851 [ATR] IDENTIDADE ERRADA | XAUUSD | doHandle=4053.760000 |
//        daSerie=13.828547 | falhas=1 | usaHandleAgora=SIM
//   15:42:44.302 [ATR] LEITURA SUSPEITA | XAUUSD | ATR=4053.660000 |
//        preco=3990.88 | ATR%=101.57 | handle=10 | barsCalc=60457 |
//        barrasSerie=60457 | devolvido=0.0
//   15:42:44.303 [ATR] SERIE ASSUME | XAUUSD | doHandle=4053.66 |
//        daSerie=13.89 | ATR%serie=0.35 | devolvido=daSerie
// O handle do ATR respondia 4053.76 e 4053.66 - e NAO era o preco: era a
// MEDIA MOVEL do ouro H1, a mesma familia que o proprio journal publica em
//   [SIGNAL] NEUTRO | XAUUSD | EMA50=4053.52 EMA200=4050.64  (16:00:06.353)
//   [SIGNAL] NEUTRO | XAUUSD | EMA50=4067.46 EMA200=4053.47  (09:00:00.248)
// barsCalc=60457 = barrasSerie=60457 prova que a serie e a H1 do PROPRIO
// ouro: o que mudou foi o INDICADOR que o numero passou a designar.
//
// A troca e simetrica e tem prova directa no mesmo ficheiro:
//   15:43:16.186 [TREND] LEITURA SUSPEITA | XAUUSD | EMA=22.07831 | bid=3990.99
//        (o handle da EMA a devolver um valor de escala de ATR)
//   15:45:15.206 [ATR]   LEITURA SUSPEITA | USDGEL | ATR=12808.552100
//   15:46:36.474 [TREND] LEITURA SUSPEITA | AAPL   | EMA=12808.55205
//        (o MESMO numero, igual ate a 5a casa, lido por duas caches que o
//         julgam dois indicadores diferentes)
//
// CAUSA: cada IndicatorRelease() devolve o numero ao espaco de handles do
// programa e o MT5 reutiliza-o no iATR/iADX/iRSI/iMA seguinte. As caches
// (ATR, ADX, RSI, TREND) guardam SO O NUMERO, portanto depois de uma
// reciclagem continuam a pedir CopyBuffer a um indicador que ja nao e o seu.
// Quem liberta handles neste EA, medido por leitura: ValidationChecklist
// (iATR+iADX+iRSI+iEMA criados e libertados de imediato), TrendFilter
// (liberta e recria a EMA), ATRCacheDrop, ADXCacheDrop, RSICacheDrop,
// TrendCacheDrop, SignalCore, ADX, RSI, MultiTimeframeFilter, TrendStrength,
// DecisionEngine e CircuitBreaker.
//
// CORRECCAO (esta versao): passa a existir um registo NUMERO -> DONO. Quem
// cria um handle registra-o com a chave que o identifica (tipo|simbolo|
// periodo|parametro) e quem o usa volta a perguntar de quem ele e. Se o
// numero foi reciclado por outro modulo, a chave deixa de bater e a cache
// deita fora a entrada SEM libertar nada (o numero ja nao lhe pertence) e
// cria um handle novo. Nenhum limite, lote, alvo, stop, spread, preco, RR,
// regra de entrada ou de saida, ou parametro de risco e alterado: muda
// apenas QUANDO uma cache aceita o numero que tem em maos.
//==================================================

//==================================================
// v1.2.230 (24/11/2026) - P1.3661: O MESMO INDICADOR PEDIDO POR DOIS MODULOS
// DEIXA DE SER DUAS IDENTIDADES.
//
// MEDIDO no journal da conta 420750145, build v1.2.229, graficos BTCUSD e
// Nvidia M5:
//   19:31:xx [HANDLE] COLISAO DE NUMERO | numero=16 |
//        dono_anterior=<chart>|RSI|BTCUSD|5|14 |
//        novo_dono=<chart>|RSI_SIGNAL|BTCUSD|0|14 | colisoes=1
// e, no ciclo seguinte, quem tinha pedido o indicador recusou o proprio numero:
//   [RSI] HANDLE RECICLADO | BTCUSD | numero=16 |
//        dono=<chart>|RSI_SIGNAL|BTCUSD|0|14 |
//        esperado=<chart>|RSI|BTCUSD|5|14 |
//        acao=entrada descartada sem IndicatorRelease
//
// CAUSA (provada por leitura, nao por hipotese): os dois sitios pedem o MESMO
// indicador ao terminal e recebem, por isso, o MESMO numero.
//   Indicators/RSI.mqh:81   iRSI(symbol, (ENUM_TIMEFRAMES)Period(), RSIPeriod,
//                           PRICE_CLOSE)  -> chave RSI|...
//   Core/SignalCore.mqh:112 iRSI(symbol, PERIOD_CURRENT, RSIPeriod,
//                           PRICE_CLOSE)  -> chave RSI_SIGNAL|...
// Como PERIOD_CURRENT == Period() no grafico, e o mesmo indicador, com os
// mesmos parametros, logo o terminal devolve o mesmo numero. O registo guarda
// UMA chave por numero, portanto a segunda registacao TOMAVA a chave da
// primeira, a cache RSI recusava o handle que era dela, deitava fora a entrada
// (uma leitura perdida por simbolo e por ciclo) e voltava a criar - e o iRSI
// devolvia o mesmo numero, logo o ciclo repetia-se indefinidamente.
//
// CORRECCAO (esta versao): a chave passa a descrever a IDENTIDADE do
// indicador, e nao a etiqueta de quem o pediu.
//   (a) XAI_HandleKey normaliza PERIOD_CURRENT para o periodo do grafico e
//       reduz a familia os nomes que designam a mesma chamada (RSI_SIGNAL ->
//       RSI, EMA_FAST/EMA_SLOW -> EMA), portanto os dois sitios produzem a
//       MESMA chave para o MESMO indicador;
//   (b) XAI_HandleIdentity() extrai familia|simbolo|periodo|parametro de uma
//       chave, e XAI_HandleRegister/XAI_HandleIsOurs comparam por identidade:
//       numero com a mesma identidade NUNCA troca de dono e continua a
//       responder "e meu?" a todos os consumidores do mesmo indicador;
//   (c) numero com identidade DIFERENTE continua a ser reciclagem: o registo
//       toma a chave e a linha COLISAO DE NUMERO sai como antes;
//   (d) nasce a linha [HANDLE] MESMO INDICADOR (limitada a XAI_HREG_REUSO_MAX)
//       para a fusao das duas etiquetas deixar prova no journal.
// Nenhum limite, lote, alvo, stop, spread, preco, RR, confianca de IA, regra de
// entrada ou de saida, ou parametro de risco foi alterado: muda apenas QUEM e
// reconhecido como dono do numero que o terminal devolveu.
//==================================================

#define XAI_HREG_REUSO_MAX 200
int    g_xaiHRegReusos = 0;

#define XAI_HANDLE_REG 1024

int    g_xaiHRegNum[XAI_HANDLE_REG];
string g_xaiHRegKey[XAI_HANDLE_REG];
int    g_xaiHRegCount = 0;

// Nome canonico da FAMILIA a que um tipo de indicador pertence. Dois tipos da
// mesma familia designam a MESMA chamada ao terminal quando o simbolo, o
// periodo e o parametro coincidem - que e exactamente o caso de RSI.mqh
// ("RSI") e Core/SignalCore.mqh ("RSI_SIGNAL") a pedirem o mesmo iRSI.
// Tipo fora da lista fica com o proprio nome: sem prova de equivalencia, nao
// se funde nada.
string XAI_HandleFamily(const string kind)
{
   if(kind == "RSI_SIGNAL")
      return("RSI");

   if(kind == "EMA_FAST" || kind == "EMA_SLOW")
      return("EMA");

   return(kind);
}

// Identidade do INDICADOR por tras de uma chave: familia|simbolo|periodo|
// parametro, sem o prefixo do grafico (que so diz de que instancia e).
// PERIOD_CURRENT e traduzido para o periodo do grafico pela mesma razao que em
// XAI_HandleKey. Chave mal formada devolve-se a si propria: nunca se inventa
// uma identidade a partir de texto que nao se entende.
string XAI_HandleIdentity(const string key)
{
   string partes[];
   int n = StringSplit(key, (short)'|', partes);

   if(n < 4)
      return(key);

   string kind = partes[n - 4];
   string sym  = partes[n - 3];
   string tf   = partes[n - 2];
   string prm  = partes[n - 1];

   if((int)StringToInteger(tf) == (int)PERIOD_CURRENT)
      tf = IntegerToString((int)Period());

   return(XAI_HandleFamily(kind) + "|" + sym + "|" + tf + "|" + prm);
}

// Diagnostico: o numero ja era deste indicador e voltou a ser registado por
// outro consumidor do mesmo indicador. Nao decide nada - existe para a fusao
// das duas etiquetas deixar prova no journal em vez de ser silencio.
void XAI_HandleReuse(const int handle, const string guardada, const string recebida)
{
   if(g_xaiHRegReusos >= XAI_HREG_REUSO_MAX)
      return;

   g_xaiHRegReusos++;

   Print("[HANDLE] MESMO INDICADOR | numero=", handle,
         " | chave=", guardada,
         " | recebida=", recebida,
         " | identidade=", XAI_HandleIdentity(guardada),
         " | reusos=", g_xaiHRegReusos);
}

// v1.2.211 (13/11/2026) - P1.3640: A COLISAO DE HANDLE DEIXA DE SER MUDA.
// Medido no journal de 13/11/2026, build v1.2.210, EM ROTINA e nao so no
// arranque (oito minutos depois do reload):
//   14:36:43.431 [ATR] HANDLE RECICLADO | USDCZK | numero=10 |
//        esperado=ATR|USDCZK|16385|14
//   14:36:43.537 [ATR] HANDLE RECICLADO | USDSEK | numero=10 | ...
// O registo fazia o seu trabalho (descartava em vez de servir valor alheio),
// mas nao dizia QUEM tinha ficado com o numero, por isso a causa continuava
// invisivel e o ciclo repetia-se. Passa a sair uma linha por colisao, com as
// duas chaves, limitada a XAI_HREG_COLISAO_MAX para nao inundar o journal.
// Isto e LOG: nao muda nenhuma decisao, nenhum limite, nenhum lote, alvo, stop,
// spread, preco ou regra de entrada/saida.
#define XAI_HREG_COLISAO_MAX 200
int    g_xaiHRegColisoes = 0;

// Toda a troca de dono de um numero passa por aqui: escreve as duas chaves no
// journal (limitado por XAI_HREG_COLISAO_MAX) e nao decide nada. Existe para a
// pergunta "quem ficou com o handle 10" deixar de ser hipotese.
void XAI_HandleCollision(const int handle, const string antigo, const string novo)
{
   if(antigo == novo)
      return;

   if(g_xaiHRegColisoes >= XAI_HREG_COLISAO_MAX)
      return;

   g_xaiHRegColisoes++;

   Print("[HANDLE] COLISAO DE NUMERO | numero=", handle,
         " | dono_anterior=", antigo,
         " | novo_dono=", novo,
         " | colisoes=", g_xaiHRegColisoes);
}

//==================================================
// Chave de identidade de um indicador neste programa.
//==================================================
string XAI_HandleKey(const string kind, const string symbol,
                     const ENUM_TIMEFRAMES tf, const int param)
{
// REFINE 23/11 (auditoria): o numero do indicador e global por TERMINAL, mas
// ha 22 instancias do EA a partilhar o mesmo espaco. Sem o owner na chave, uma
// instancia esquece/apaga a identidade de outra -> 394 HANDLE RECICLADO com
// dono=<sem dono> e 95 SEM LEITURA (4807) no journal de 23/11.
// ChartID() e estavel dentro da instancia e distingue graficos. Mantemos o
// formato antigo quando ChartID()==0 (testes/indicadores sem grafico).
   string owner = (ChartID() > 0 ? IntegerToString((long)ChartID()) + "|" : "");

// v1.2.230 - P1.3661: (1) o tipo passa pela familia, para o MESMO iRSI pedido
// por RSI.mqh ("RSI") e por SignalCore.mqh ("RSI_SIGNAL") dar a MESMA chave;
// (2) PERIOD_CURRENT deixa de ser uma etiqueta a parte - vale o periodo do
// grafico, que e o que o terminal usa de facto ao criar o indicador.
   ENUM_TIMEFRAMES tfReal = (tf == PERIOD_CURRENT ? (ENUM_TIMEFRAMES)Period() : tf);
   string kindReal = XAI_HandleFamily(kind);
   return owner + kindReal + "|" + symbol + "|" + IntegerToString((int)tfReal) + "|" +
          IntegerToString(param);
}

int XAI_HandleIndex(const int handle)
{
   if(handle == INVALID_HANDLE)
      return -1;

   for(int i = 0; i < g_xaiHRegCount; i++)
      if(g_xaiHRegNum[i] == handle)
         return i;

   return -1;
}

// O ultimo que registra o numero e o dono. Uma reciclagem troca o dono sem
// que ninguem tenha de ser avisado - e e por isso que a pergunta "e meu?"
// se faz no momento do uso e nao no momento da criacao.
bool XAI_HandleRegister(const int handle, const string key)
{
   if(handle == INVALID_HANDLE)
      return false;

   int idx = XAI_HandleIndex(handle);

   if(idx >= 0)
   {
      // v1.2.230 - P1.3661: mesma identidade = mesmo indicador = o dono NAO
      // muda. Antes, a segunda registacao tomava a chave da primeira e o
      // dono verdadeiro passava a recusar o proprio numero no ciclo seguinte.
      if(XAI_HandleIdentity(g_xaiHRegKey[idx]) == XAI_HandleIdentity(key))
        {
         XAI_HandleReuse(handle, g_xaiHRegKey[idx], key);
         return true;
        }

      XAI_HandleCollision(handle, g_xaiHRegKey[idx], key);
      g_xaiHRegKey[idx] = key;
      return true;
   }

   if(g_xaiHRegCount >= XAI_HANDLE_REG)
      return false;   // registo cheio: a cache cai para o comportamento antigo

   g_xaiHRegNum[g_xaiHRegCount] = handle;
   g_xaiHRegKey[g_xaiHRegCount] = key;
   g_xaiHRegCount++;

   return true;
}

bool XAI_HandleIsOurs(const int handle, const string key)
{
   int idx = XAI_HandleIndex(handle);

   // Numero desconhecido = nao se assume que seja nosso. A cache recria.
   if(idx < 0)
      return false;

   if(g_xaiHRegKey[idx] == key)
      return true;

// v1.2.230 - P1.3661: a pergunta "e meu?" passa a ser feita a IDENTIDADE do
// indicador e nao a etiqueta que o modulo lhe deu. Um numero que o terminal
// devolveu para o mesmo simbolo, periodo e parametro E o mesmo indicador, logo
// recusa-lo era deitar fora um handle valido (HANDLE RECICLADO com entrada
// descartada). Identidade diferente continua a ser reciclagem e continua a
// devolver false.
   return (XAI_HandleIdentity(g_xaiHRegKey[idx]) == XAI_HandleIdentity(key));
}

void XAI_HandleForget(const int handle)
{
   int idx = XAI_HandleIndex(handle);

   if(idx < 0)
      return;

   for(int j = idx; j < g_xaiHRegCount - 1; j++)
   {
      g_xaiHRegNum[j] = g_xaiHRegNum[j + 1];
      g_xaiHRegKey[j] = g_xaiHRegKey[j + 1];
   }

   g_xaiHRegCount--;
   g_xaiHRegNum[g_xaiHRegCount] = INVALID_HANDLE;
   g_xaiHRegKey[g_xaiHRegCount] = "";
}

// v1.2.223 (23/11/2026) - P1.3654: ESQUECER UM NUMERO EXIGE SER O DONO DELE.
// MEDIDO no journal de 23/11/2026 as 11:46:33.360, build v1.2.222, grafico
// BTCUSD: [ATR] HANDLE RECICLADO | ETHUSD | numero=15 | dono=<sem dono> |
// esperado=ATR|ETHUSD|15|14. O numero JA nao tinha dono nenhum, ou seja a
// chave ATR|ETHUSD|15|14 tinha sido APAGADA por alguem e nao tomada por outro
// dono. Quem a apagou foi o ramo else das caches: quando o numero de uma
// entrada deixou de ser seu, a cache chamava XAI_HandleForget(handle), que
// apaga o registo pelo NUMERO e nao pela chave - logo apagava a chave do
// dono verdadeiro, que ficava sem identidade na volta seguinte.
// CORRECCAO: nasce XAI_HandleForgetKey(), que so esquece o numero quando a
// chave registada e a esperada. As caches ATR/ADX/RSI/TREND passam a usar
// esta forma no ramo else. Diagnostico apenas no efeito visivel: muda QUEM
// pode apagar a identidade de um numero, nao o que se le dele.
void XAI_HandleForgetKey(const int handle, const string key)
{
   if(handle == INVALID_HANDLE)
      return;

   int idx = XAI_HandleIndex(handle);

   if(idx < 0)
      return;

   if(g_xaiHRegKey[idx] != key)
      return;   // o numero ja e de outro dono: nao lhe tocamos

   XAI_HandleForget(handle);
}

// Toda a libertacao passa por aqui: o numero sai do registo no mesmo instante
// em que e devolvido ao terminal, para nenhuma cache o poder reclamar depois.
bool XAI_HandleRelease(const int handle)
{
   if(handle == INVALID_HANDLE)
      return false;

   XAI_HandleForget(handle);

   return IndicatorRelease(handle);
}

//==================================================
// v1.2.220 (23/11/2026) - P1.3651: QUEM NAO E DONO NAO LIBERTA.
//
// MEDIDO no journal de 23/11/2026, build v1.2.219, conta 391773676, nos 16
// graficos H1: 144 linhas HANDLE RECICLADO entre 09:30 e 10:53, sempre com o
// MESMO numero por grafico e a cada ~5 minutos:
//   09:30:33 [ATR]   HANDLE RECICLADO | GOLD   | numero=10 | esperado=ATR|GOLD|16385|14
//   09:30:42 [TREND] HANDLE RECICLADO | GBPUSD | numero=10 | esperado=EMA|GBPUSD|16385|200 | grafico=LINKUSD
//   09:30:49 [RSI]   HANDLE RECICLADO | GBPUSD | numero=24 | esperado=RSI|GBPUSD|16385|14 | grafico=LINKUSD
//
// CAUSA: o MT5 devolve o MESMO numero para o MESMO indicador (simbolo,
// periodo, parametro). Quando um modulo cria esse indicador para ler uma vez
// e o liberta logo a seguir (CircuitBreaker GetATRValue/GetAverageATR,
// MultiTimeframeFilter, DecisionEngine, SignalCore), o numero e o mesmo que a
// cache ATR/TREND/RSI ja tinha registado - portanto XAI_HandleRelease apagava
// a chave do DONO e a cache passava a recusar o proprio handle no ciclo
// seguinte, deitava fora a entrada e criava outro. O ciclo repetia-se.
//
// CORRECCAO: nasce XAI_HandleReleaseIfUnowned(), que so devolve o numero ao
// terminal quando ele NAO pertence a nenhum dono registado. Quem cria um
// indicador para ler uma vez passa a usar esta funcao; as caches continuam a
// usar XAI_HandleRelease() porque sao elas as donas. Nenhum limite, lote,
// alvo, stop, spread, preco, RR, regra de entrada ou de saida, ou parametro
// de risco e alterado: muda apenas QUEM pode devolver um numero ao terminal.
//==================================================

// v1.2.221 (23/11/2026) - P1.3652: QUEM FICOU COM O NUMERO.
// Diagnostico apenas: devolve a chave que o registo tem agora para este
// numero, ou "<sem dono>" quando o numero nao tem dono nenhum. A linha
// HANDLE RECICLADO passa a dizer se a chave foi ESQUECIDA (sem dono) ou
// TOMADA por outro dono - as duas causas imprimiam o mesmo texto.
string XAI_HandleOwnerKey(const int handle)
{
   int idx = XAI_HandleIndex(handle);

   if(idx < 0)
      return("<sem dono>");

   return(g_xaiHRegKey[idx]);
}

bool XAI_HandleIsRegistered(const int handle)
{
   return(XAI_HandleIndex(handle) >= 0);
}

// Devolve o numero ao terminal SO se ele nao tiver dono. Se tiver, o numero
// fica vivo nas maos de quem o registou e a leitura temporaria apenas o usa.
bool XAI_HandleReleaseIfUnowned(const int handle)
{
   if(handle == INVALID_HANDLE)
      return false;

   if(XAI_HandleIsRegistered(handle))
      return false;

   return IndicatorRelease(handle);
}

#endif
