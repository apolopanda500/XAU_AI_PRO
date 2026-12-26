// XAU_AI_PRO v1.2.9
#ifndef ENVIRONMENTMANAGER_MQH
#define ENVIRONMENTMANAGER_MQH

//==================================================
// ENVIRONMENT MANAGER
//==================================================

bool IsTester=false;
bool IsOptimization=false;
bool IsVisualMode=false;
// v1.2.211 (13/11/2026) - P1.3640: O GUARDA DE CONTA REAL FALHAVA PARA O LADO
// PERMISSIVO. Medido por leitura: `IsRealAccount` nascia a `false` e so era
// definido dentro de InitEnvironment(). Se essa inicializacao nao corresse, ou
// corresse depois do primeiro OnTick, RealGuardIsActive() devolvia false,
// RealGuardAccountBlocked() devolvia false e o EA negociava em conta REAL sem
// uma unica linha de aviso - o mesmo modo de falha do incidente de 10/11/2026
// (EA anexado a conta real de 15 USD, 17 linhas [PERM] a dizer "PODE NEGOCIAR").
// A omissao passa a ser `true`: o EA nega-se a negociar ate InitEnvironment()
// PROVAR que a conta e demo. Testador continua intacto porque RealGuardIsActive()
// devolve false com IsTester/IsOptimization antes de consultar este bit.
bool IsRealAccount=true;
bool IsDemoAccount=false;

//==================================================
// INIT
//==================================================

bool InitEnvironment()
{

   IsTester=
      MQLInfoInteger(MQL_TESTER);

   IsOptimization=
      MQLInfoInteger(MQL_OPTIMIZATION);

   IsVisualMode=
      MQLInfoInteger(MQL_VISUAL_MODE);

   IsRealAccount=
      AccountInfoInteger(ACCOUNT_TRADE_MODE)==ACCOUNT_TRADE_MODE_REAL;

   IsDemoAccount=
      AccountInfoInteger(ACCOUNT_TRADE_MODE)==ACCOUNT_TRADE_MODE_DEMO;

   if(LogInicioDetalhe()) Print("[ENV] tester=",(IsTester?"1":"0")," otimizacao=",(IsOptimization?"1":"0"),
         " visual=",(IsVisualMode?"1":"0")," conta_real=",(IsRealAccount?"1":"0"),
         " conta_demo=",(IsDemoAccount?"1":"0"));

   return true;

}

//==================================================
// GETTERS
//==================================================

bool InTester()
{
   return IsTester;
}

bool InOptimization()
{
   return IsOptimization;
}

bool InVisual()
{
   return IsVisualMode;
}

bool IsReal()
{
   return IsRealAccount;
}

bool IsDemo()
{
   return IsDemoAccount;
}

#endif