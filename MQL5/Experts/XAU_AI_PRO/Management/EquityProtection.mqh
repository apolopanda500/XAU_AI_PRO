// XAU_AI_PRO v1.2.300
#ifndef EQUITYPROTECTION_MQH
#define EQUITYPROTECTION_MQH

#include "../Core/Config.mqh"
#include "../Core/PositionManager.mqh"
#include <Trade/Trade.mqh>

extern CTrade trade;

//---------------------------------------------------------------
// v1.2.300 (09/12/2026) - P1.3793: O [EQUITY] ESCREVIA O MESMO TEXTO
// A CADA 30 S EM CADA GRAFICO E ENCHIA O JOURNAL DE RUIDO.
//---------------------------------------------------------------
// MEDIDO em 09/12/2026 (conta demo 1302510369, BTCUSD e ETHUSD M15): entre
// 15:00 e 15:25 a consulta ao journal do expert atingiu o limite de 200
// registos com truncated=true - 25 minutos de duas linhas por grafico, sempre
// o mesmo par 'DRAWDOWN CRITICO' + 'EMERGENCY CLOSE ALL', so o numero do
// drawdown a mudar, e o veredicto SEMPRE igual (fechar e devolver false).
// O journal nao e' um contador de ticks: e' o rasto do que mudou.
//
// O QUE MUDA, e so isto:
//   (1) A PUBLICACAO passa a ser por NIVEL e nao por chamada. Uma mudanca de
//       nivel (NORMAL / ALTO / CRITICO) publica de imediato; o MESMO nivel so
//       volta a publicar se o numero se afastar >= 1.00 ponto E tiverem
//       passado 600 s desde a ultima linha desse nivel.
//   (2) O VEREDICTO continua a ser recalculado em TODAS as chamadas. O gate
//       e' de escrita no journal, nunca de decisao: o fecho de emergencia e o
//       return(false) acontecem exactamente as vezes que aconteciam antes.
//   (3) EmergencyCloseAll() passa a uma unica linha de resumo e fica CALADO
//       quando nao encontra posicoes deste EA. Medido hoje: as 7 posicoes do
//       dono sao magic 0 (Client), portanto a rotina nunca fechou nada e
//       imprimia duas linhas a cada 30 s para dizer que nao fez nada.
//   (4) Mensagens em ASCII puro. O source e' UTF-8 e o journal usa a code page
//       do terminal (1252), pelo que 'CRITICO' com acento saia como 'CR?TICO'
//       e 'posicoes' como 'posi????es'.
//
// NENHUM limite, lote, alvo, stop, spread, preco ou parametro de risco foi
// alterado, e nenhuma guarda foi desligada.
//---------------------------------------------------------------

#define XAI_EQ_NIVEL_NORMAL   0
#define XAI_EQ_NIVEL_ALTO     1
#define XAI_EQ_NIVEL_CRITICO  2

// Piso entre duas publicacoes do MESMO nivel, e passo minimo do numero.
#define XAI_EQ_PISO_PUBLICACAO_SEG     600
#define XAI_EQ_PASSO_PUBLICACAO_PONTOS  1.0

static int      g_eqNivelPublicado   = -1;
static double   g_eqValorPublicado   = -1000.0;
static datetime g_eqUltimaPublicacao  = 0;

// P1.3798 (v1.2.305): o "[EQUITY] DRAWDOWN CRITICO" afirmava "fecha APENAS as
// posicoes do EA" e nunca dizia quantas encontrou. MEDIDO 09/12/2026: as
// posicoes do dono sao todas magic 0 (Client), portanto o fecho de emergencia
// encontra 0 em cada chamada - e a linha lia-se como um fecho que nao houve.
// Estes contadores guardam o que a ultima tentativa MEDIU, para a linha poder
// dizer o resultado em vez de prometer a accao.
static int      g_eqUltEncontradas   = 0;
static int      g_eqUltFechadas      = 0;
static int      g_eqUltFalhadas      = 0;

int NivelDoDrawdown(const double drawdown)
{
   if(drawdown >= MaxDrawdownPercent)
      return(XAI_EQ_NIVEL_CRITICO);

   if(drawdown >= MaxDrawdownPercent * 0.8)
      return(XAI_EQ_NIVEL_ALTO);

   return(XAI_EQ_NIVEL_NORMAL);
}

bool DevePublicar(const int nivel, const double drawdown)
{
   // Nivel diferente do ultimo publicado: e' noticia, sai logo.
   if(nivel != g_eqNivelPublicado)
      return(true);

   bool passouTempo = (g_eqUltimaPublicacao == 0) ||
                      (TimeCurrent() - g_eqUltimaPublicacao >= XAI_EQ_PISO_PUBLICACAO_SEG);

   bool afastou = (MathAbs(drawdown - g_eqValorPublicado) >= XAI_EQ_PASSO_PUBLICACAO_PONTOS);

   return(passouTempo && afastou);
}

void RegistarPublicacao(const int nivel, const double drawdown)
{
   g_eqNivelPublicado    = nivel;
   g_eqValorPublicado    = drawdown;
   g_eqUltimaPublicacao  = TimeCurrent();
}

//--- legado. Sem chamadores no projecto; mantida com o mesmo contrato.
bool EquityProtection(double maxDrawdownPercent = 15.0)
{
   double balance = AccountInfoDouble(ACCOUNT_BALANCE);
   double equity  = AccountInfoDouble(ACCOUNT_EQUITY);

   if(balance <= 0.0)
      return(false);

   double drawdown = ((balance - equity) / balance) * 100.0;

   if(drawdown >= maxDrawdownPercent)
     {
      Print("[EQUITY] PROTECTION ATIVADO | DD: ", DoubleToString(drawdown, 2), "%");
      return(false);
     }

   return(true);
}

//--- Fecha APENAS as posicoes deste EA (POSITION_MAGIC == MagicNumber).
//    As posicoes manuais do dono (magic 0) nunca sao tocadas aqui.
void EmergencyCloseAll()
{
   int encontradas = 0;
   int fechadas    = 0;
   int falhadas    = 0;

   for(int i = PositionsTotal() - 1; i >= 0; i--)
     {
      ulong ticket = PositionGetTicket(i);
      if(ticket == 0)
         continue;

      if(!PositionSelectByTicket(ticket))
         continue;

      if(PositionGetInteger(POSITION_MAGIC) != MagicNumber)
         continue;

      encontradas++;

      string symbol = PositionGetString(POSITION_SYMBOL);

      ResetLastError();

      if(trade.PositionClose(ticket))
        {
         fechadas++;
        }
      else
        {
         falhadas++;
         Print("[EQUITY] ERRO AO FECHAR | ", symbol, " #", ticket,
               " | error=", GetLastError());
        }
     }

   // P1.3798: guarda o que foi medido, mesmo quando nada foi encontrado,
   // para o [EQUITY] DRAWDOWN CRITICO poder publicar o resultado.
   g_eqUltEncontradas = encontradas;
   g_eqUltFechadas    = fechadas;
   g_eqUltFalhadas    = falhadas;

   // Nada deste EA em risco: nao se escreve linha nenhuma.
   if(encontradas == 0)
      return;

   Print("[EQUITY] EMERGENCY CLOSE ALL | posicoes do EA=", encontradas,
         " | fechadas=", fechadas, " | falhadas=", falhadas);
}

bool CheckEquityProtection()
{
   double balance = AccountInfoDouble(ACCOUNT_BALANCE);
   double equity  = AccountInfoDouble(ACCOUNT_EQUITY);

   if(balance <= 0.0)
      return(true);

   double drawdown = ((balance - equity) / balance) * 100.0;
   int    nivel    = NivelDoDrawdown(drawdown);
   bool   publicar = DevePublicar(nivel, drawdown);

   //------------------------------------------------------------
   // CRITICO: fecha as posicoes deste EA e corta as entradas.
   //------------------------------------------------------------
   if(nivel == XAI_EQ_NIVEL_CRITICO)
     {
      // P1.3798: o fecho corre ANTES da publicacao, para a linha poder dizer
      // quantas posicoes do EA foram encontradas e fechadas. A ordem inverte,
      // a decisao nao: o nivel CRITICO continua a fechar e a devolver false.
      EmergencyCloseAll();

      if(publicar)
        {
         Print("[EQUITY] DRAWDOWN CRITICO | ", DoubleToString(drawdown, 2),
               "% >= ", DoubleToString(MaxDrawdownPercent, 2),
               "% | posicoes do EA (magic ", IntegerToString(MagicNumber), ") encontradas=",
               IntegerToString(g_eqUltEncontradas),
               " fechadas=", IntegerToString(g_eqUltFechadas),
               " falhadas=", IntegerToString(g_eqUltFalhadas),
               " | posicoes manuais do dono NAO sao tocadas",
               " | entradas bloqueadas enquanto o drawdown nao descer do limite");
         RegistarPublicacao(nivel, drawdown);
        }

      return(false);
     }

   //------------------------------------------------------------
   // ALTO: avisa e arma o kill switch automatico.
   //------------------------------------------------------------
   if(nivel == XAI_EQ_NIVEL_ALTO)
     {
      if(publicar)
        {
         Print("[EQUITY] DRAWDOWN ALTO | ", DoubleToString(drawdown, 2),
               "% >= ", DoubleToString(MaxDrawdownPercent * 0.8, 2),
               "% (0.8 x MaxDrawdownPercent) | o kill switch automatico bloqueia as ENTRADAS",
               " e so REINICIAR o EA o rearma (F7 nao rearma esta via)");
         RegistarPublicacao(nivel, drawdown);
        }

      // O armamento fica FORA do gate de publicacao: e' ele que bloqueia as
      // entradas, nao a linha do journal. ArmarAutomatico() e' idempotente e
      // devolve de imediato se ja estiver armado (Core/KillSwitch.mqh:277).
      if(!CKillSwitch::Ativo())
         CKillSwitch::ArmarAutomatico(
            "DRAWDOWN ALTO " +
            DoubleToString(drawdown, 2) + "% >= " +
            DoubleToString(MaxDrawdownPercent * 0.8, 2) + "%"
         );

      return(true);
     }

   //------------------------------------------------------------
   // NORMAL: sem aviso de capital. Mas se o interruptor automatico ja armou
   // antes (vive em memoria, Core/KillSwitch.mqh:264), o EA continua sem
   // poder abrir e o silencio parecia avaria. Diz-se uma vez a cada 30 min.
   //------------------------------------------------------------
   if(publicar)
     {
      Print("[EQUITY] DRAWDOWN NORMAL | ", DoubleToString(drawdown, 2),
            "% < ", DoubleToString(MaxDrawdownPercent * 0.8, 2), "% | operacao normal");
      RegistarPublicacao(nivel, drawdown);
     }

   if(CKillSwitch::Ativo())
     {
      static datetime xaiEqAvisoKill = 0;

      if(xaiEqAvisoKill == 0 || (TimeCurrent() - xaiEqAvisoKill) >= 1800)
        {
         xaiEqAvisoKill = TimeCurrent();
         Print("[EQUITY] KILL SWITCH CONTINUA ARMADO com drawdown NORMAL (",
               DoubleToString(drawdown, 2), "%) | ENTRADAS BLOQUEADAS",
               " | rearmar exige reiniciar o EA");
        }
     }

   return(true);
}

#endif
