//+------------------------------------------------------------------+
//|  EA_Exemplo_CruzesMedia.mq5  -  exemplo para o Leitor de Estrategia |
//|  Somente LEITURA: o mascote NUNCA executa ordens, ele resume.     |
//+------------------------------------------------------------------+
#property copyright "exemplo"
#property version   "1.00"

input int    MediaRapidaPeriodo   = 9;      // Media rapida (EMA)
input int    MediaLentaPeriodo    = 21;     // Media lenta (EMA)
input double RsiPeriodo           = 14;     // RSI
input double RsiSobrevenda        = 30;     // zona de sobrevenda
input double RsiSobrecompra       = 70;     // zona de sobrecompra
input int    HorarioInicioMin      = 570;    // 09:30
input int    HorarioFimMin         = 1020;   // 17:00
input double StopLossPontos        = 150;    // stop em pontos
input double TakeProfitPontos      = 300;    // alvo em pontos
input double LotePadrao            = 0.01;   // lote

//--- Estado da estrategia
datetime ultimoBarraFechada = 0;
bool     sinalEmitido       = false;

//+------------------------------------------------------------------+
//| Vira a estrategia em um objeto para o Leitor interpretar         |
//+------------------------------------------------------------------+
string Estrategia()
{
   string  regrasEntrada = "";
   string  regrasSaida    = "";

   if( MediaRapidaPeriodo < MediaLentaPeriodo )
   {
      //--- ENTRADA COMPRA: cruzamento da media rapida para cima da lenta
      regrasEntrada += "1) COMPRA quando a Media Rapida (" + IntegerToString(MediaRapidaPeriodo)
                     + ") cruzar para CIMA da Media Lenta (" + IntegerToString(MediaLentaPeriodo)
                     + ") com a vela FECHADA em verde forte;\n";

      //--- ENTRADA VENDA: cruzamento para baixo
      regrasEntrada += "2) VENDA quando a Media Rapida cruzar para BAIXO da Media Lenta com vela fechada em vermelho;\n";

      //--- CONFIRMACAO COM RSI
      regrasEntrada += "3) Confirmacao por RSI(" + DoubleToString(RsiPeriodo,1)
                     + "): nao comprar com RSI acima de " + DoubleToString(RsiSobrecompra,0)
                     + " e nao vender com RSI abaixo de " + DoubleToString(RsiSobrevenda,0) + ";\n";

      //--- HORARIO
      regrasEntrada += "4) Operar apenas entre " + TimeToString(TimeCurrent(),TIME_MINUTES)
                     + " e " + TimeToString(TimeCurrent(),TIME_MINUTES)
                     + " (09:30 as 17:00), evitando abertura e noticias;\n";

      //--- SAIDA E GESTAO
      regrasSaida += "a) Stop Loss de " + DoubleToString(StopLossPontos,0) + " pontos;\n";
      regrasSaida    += "b) Take Profit de " + DoubleToString(TakeProfitPontos,0) + " pontos;\n";
      regrasSaida    += "c) Lote padrao " + DoubleToString(LotePadrao,2) + ";\n";
      regrasSaida    += "d) Nao acumular posicao: uma posicao por vez.";
   }
   return("ENTRADA:\n" + regrasEntrada + "\nSAIDA/GESTAO:\n" + regrasSaida);
}

//+------------------------------------------------------------------+
//| OnTick: aqui ficaria a execucao real no MetaTrader                |
//+------------------------------------------------------------------+
void OnTick()
{
   // Em modo leitura, o EA apenas registra os sinais no comentario.
   Comment("Estrategia de cruzamento de medias + RSI. " + Estrategia());
}
//+------------------------------------------------------------------+
