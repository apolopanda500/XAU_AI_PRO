//==================================================

// XAU_AI_PRO v1.2.359
//==================================================

#property strict

// v1.2.329 (12/12/2026) - P1.3830: O MODULO DA BASE DE DADOS DO ENTERPRISE DEIXA
// DE DEPENDER DA DLL E PASSA A USAR A API NATIVA DO MQL5.
// MEDIDO por leitura integral de Enterprise/DatabaseManager.mqh (248 linhas) em
// 12/12/2026 21:56, com o forward a correr v1.2.328: o modulo tinha as quatro
// funcoes do sqlite3 ligadas por #import (desligadas por macro desde o P1.3819) e
// montava um caminho ABSOLUTO com TERMINAL_DATA_PATH. A regra da API nativa foi
// medida no P1.3823: nome relativo a MQL5\Files abre, caminho absoluto devolve
// erro 5002. Logo o modulo nunca gravou um byte em build nenhum: com a macro
// desligada dizia [DATABASE] DESATIVADA, e com a macro ligada o EA crashava no
// arranque por ABI errada (P1.3819, Access violation em sqlite3_open).
// CORRECAO: (a) o #import e as quatro funcoes stubs saem do ficheiro - medido que
// nenhum outro ficheiro da arvore as chama; (b) a ligacao passa a DatabaseOpen/
// Execute/Prepare/Bind/Read/Finalize/Close, as mesmas do TradeLoggerSQLite desde o
// P1.3823; (c) o caminho passa a ser nome RELATIVO a MQL5\Files; (d) o ficheiro
// do modulo passa a ser <DatabasePath>_enterprise.db, porque a tabela trades daqui
// tem 12 colunas e a do logger tem 13 (no mesmo ficheiro o CREATE TABLE IF NOT
// EXISTS nao corrigiria nada e todos os INSERT falhariam); (e) o Connect respeita
// o input EnableDatabase, que com a DLL nunca chegava a ser um problema; (f) sai o
// guarda de backtest que existia porque a DLL nao estava no agente do tester;
// (g) os INSERT/UPDATE passam a ser parametrizados, porque um apostrofo no simbolo
// ou no comentario corrompia o SQL concatenado; (h) PRAGMA busy_timeout=1500, como
// no P1.3826. A API publica da classe nao mudou, portanto os chamadores deste
// ficheiro nao mudam uma linha. Nenhum limite, lote, alvo, stop, spread, preco,
// RR, confianca de IA, regra de entrada ou de saida foi alterado: e registo de
// dados, nao decisao de trading.
// As SEIS fontes de identidade passam a 1.2.329 / 1.529.

// v1.2.328 (12/12/2026) - P1.3829: UM INSERTO QUE FALHAVA NA PREPARACAO
// DECLARAVA-SE GRAVADO.
// MEDIDO por leitura integral de Monitoring/TradeLoggerSQLite.mqh (456 linhas)
// em 12/12/2026 21:50, com o forward a correr v1.2.327 nos dois graficos: os dois
// ramos de falha de InsertTradeOnce faziam
//   int e = GetLastError();  ...  return(e);
// e, se o GetLastError viesse 0, a funcao devolvia 0 - que e o codigo de SUCESSO
// para o chamador (InsertTrade: if(err == 0) return(true)). O trade ficava dado
// como GRAVADO e o bloco de fecho de deal imprimia historico gravado sem uma
// linha escrita. E a mentira simetrica do defeito que o P1.3824 corrigiu: antes
// era uma verdade que nao se via, aqui era uma gravacao que nao existia.
// CORRECAO no mesmo ficheiro: (a) os dois ramos substituem 0 por
// XAI_DB_ERRO_MUDO (-1) e o valor 0 passa a significar EXCLUSIVAMENTE sucesso;
// (b) as duas linhas de erro passam a nomear o ticket; (c) a recusa muda por
// base fechada, em InsertTrade e em GetTradeByTicket, passa a imprimir com o
// ticket; (d) a falha que nao e contencao em InsertTrade passa a dizer que so
// 5605 e repetido. Nada disto muda o que e gravado nem quando: muda o codigo de
// retorno e o rasto. A API publica (STradeRecord, TradeLoggerSQLiteInit/Log/
// Shutdown) nao mudou.
// Nenhum limite, lote, alvo, stop, spread, preco, RR, confianca de IA, regra de
// entrada ou de saida, ou parametro de risco foi alterado.
// Higiene de fim de linha no mesmo build (F4): os 3 LF soltos do
// Enterprise/VersionManager.mqh, entre literais do changelog, passaram a CRLF;
// e um CR solto neste ficheiro (linha em branco do bloco v1.2.279) foi limpo.
// Nenhum byte de codigo mudou por causa disso.
// As SEIS fontes de identidade passam a 1.2.328 / 1.528.

// v1.2.327 (12/12/2026) - P1.3826: A GRAVACAO DO HISTORICO PASSA A ESPERAR
// PELA BASE EM VEZ DE PERDER A LINHA.
// MEDIDO em 12/12/2026 num teste isolado, com base propria
// (XAI_SQLITE_ISOLADO.db, apagada no fim) e um script que NAO negocia:
//   (1) DatabaseOpen aceita apenas nomes RELATIVOS a MQL5\Files; com caminho
//       absoluto devolve handle invalido e erro 5002;
//   (2) DUAS instancias do terminal abrem o MESMO ficheiro em paralelo, com
//       handles distintos, logo partilhar o .db nao e' erro de desenho;
//   (3) com um BEGIN IMMEDIATE aberto na instancia A, a escrita da instancia B
//       devolve 5605 (SQLITE_BUSY) de forma INSTANTANEA - espera medida 0 ms -
//       porque o SQLite nativo do MQL5 arranca sem busy timeout;
//   (4) PRAGMA busy_timeout=1500 e' aceite por DatabaseExecute e, medido, a
//       mesma escrita passa a esperar 1719 ms antes de devolver 5605.
// Consequencia no EA: quando os dois graficos fecham um deal no mesmo instante,
// o INSERT de um deles podia falhar em 5605 e a linha era PERDIDA - sem espera
// e sem retry, restando apenas a linha de erro que o P1.3825 acrescentou.
// CORRECCAO em Monitoring/TradeLoggerSQLite.mqh: Connect() aplica
// PRAGMA busy_timeout=500; o INSERT antigo foi dividido em InsertTradeOnce()
// (uma tentativa, devolve o codigo de erro) e InsertTrade() (4 tentativas com
// 100 ms de pausa, que SO' repete em 5605). Qualquer outro erro devolve false
// de imediato, como antes.
// Custo delimitado: 500 ms x 4 + 100 ms de pausa ~= 2,4 s no pior caso, UMA
// vez por deal fechado; o caminho normal nao paga nada. O nome do ficheiro, o
// layout do .db, as colunas e o historico existente NAO foram alterados.
// Nenhum limite, lote, alvo, stop, spread, preco, RR, confianca de IA, regra de
// entrada ou de saida, ou parametro de risco foi alterado.
// As SEIS fontes de identidade passam a 1.2.327 / 1.527.
// v1.2.326 (12/12/2026) - P1.3825: A HORA GRAVADA NO HISTORICO ERA A DA
// ESCRITA, NAO A DO NEGOCIO.
// MEDIDO por leitura do bloco de fecho de deal em 12/12/2026 19:55, com o
// forward a correr v1.2.325 nos dois graficos: a linha de historico fazia
//   rec.time = TimeCurrent();
// TimeCurrent() e' o instante do PROCESSAMENTO, nao o instante do negocio.
// Quando a transaccao de fecho chega atrasada (retry, reconexao, fila do
// servidor), a linha fica datada do momento em que o EA a viu e nao do
// momento em que o deal aconteceu.
// E' exactamente a mesma classe de defeito que o P1.3823 corrigiu em
// rec.sl/rec.tp: o campo existe, o INSERT liga-o, e o preenchimento nao vem
// da origem. Aqui a origem e' DEAL_TIME, a hora do proprio deal.
// CORRECCAO: rec.time passa a (datetime)HistoryDealGetInteger(deal, DEAL_TIME).
// Nenhum limite, lote, alvo, stop, spread, preco, RR, confianca de IA, regra
// de entrada ou de saida, ou parametro de risco foi alterado: muda a hora
// escrita numa tabela de registo, nada mais.
// As SEIS fontes de identidade passam a 1.2.326 / 1.526.
// v1.2.325 (12/12/2026) - P1.3824: A GRAVACAO DO HISTORICO PASSA A DEIXAR
// RASTRO NO JOURNAL, EM VEZ DE SO' A AUSENCIA DE ERRO.
// MEDIDO por inspeccao do Monitoring/TradeLoggerSQLite.mqh em 12/12/2026, com o
// forward ja' a correr v1.2.324 nos dois graficos, sem tocar no terminal:
//   (1) Connect() imprime SEMPRE que falha a abrir a base e quando o
//       CREATE TABLE falha;
//   (2) InsertTrade() imprime nas falhas de PREPARE, BIND e STEP;
//   (3) InsertTrade() devolve false SEM IMPRIMIR NADA quando a base nao esta
//       ligada ("if(!m_connected || m_db_handle == INVALID_HANDLE)
//       return(false);");
//   (4) o caminho de SUCESSO nao imprime NADA.
// O P1.3823 ligou a gravacao mas deixou-a muda no caso bom e muda na recusa
// silenciosa, logo a prova de que o historico estava a ser gravado era
// INDIRECTA: o ficheiro aparecer em MQL5\Files e nenhuma das linhas de erro
// aparecer no journal. Este build fecha a lacuna onde a decisao acontece - o
// bloco de fecho de deal do EA - e NAO toca no modulo de gravacao.
// O QUE MUDOU NO BLOCO: o caminho passa a ser calculado UMA vez, ANTES do if
// (histPath), porque as tres saidas passam a nomea-lo; a recusa do logger
// ganha linha propria com ticket, simbolo, lucro e base; a gravacao BEM
// SUCEDIDA ganha linha propria com os mesmos campos; e o caso "interruptor
// ligado e base fechada" deixa de cair no vazio e diz que nao gravou e porque.
// As linhas novas comecam todas por "[SQLITE] historico", o que torna o filtro
// do journal trivial e a prova positiva imediata.
// Nenhum limite, lote, alvo, stop, spread, preco, RR, confianca de IA, regra de
// entrada ou de saida, ou parametro de risco foi alterado: um Print a mais no
// fecho de deal nao move a decisao de negociacao.
// As SEIS fontes de identidade passam a 1.2.325 / 1.525.
// v1.2.324 (12/12/2026) - P1.3823: A BASE DE DADOS SAI DO PORTAO FECHADO E
// PASSA A GRAVAR O HISTORICO, SEM DLL E SEM PERMISSAO DE DLL.
// MEDIDO em 12/12/2026 entre 19:24 e 19:35 no agente do Strategy Tester
// (127.0.0.1:3000, build 6380), em cinco runs isolados, nenhum no forward:
//   (1) #import "sqlite3.dll", run 7718547067531659428:
//       sqlite3_libversion_number devolve 3045003 (a DLL carrega e executa) e
//       sqlite3_open mata o processo com "Access violation at
//       0x0000000000000000" MESMO com o 2o parametro long de 8 bytes: o MQL5
//       entrega NULL como sqlite3**. A hipotese do P1.3819 (largura do
//       parametro) estava incompleta. Via #import: FECHADA.
//   (2) API nativa Database*, run 7718548618693225653: caminho ABSOLUTO devolve
//       INVALID_HANDLE com erro 5002 (nome de ficheiro invalido). Sem crash.
//   (3) run 7718548951245717920: nome RELATIVO abre, cria, escreve e le.
//   (4) run 7718549264814770987: subpasta (mesmo inexistente) e raiz de
//       MQL5\Files abrem; "..\Experts" e' RECUSADO com 5002; as QUATRO
//       tabelas e as CINCO instrucoes reais do DatabaseManager correm sem
//       alteracao (profit*100=1234 para 12.34, base com 24576 bytes).
//   (5) run 7718549609897580511: o Monitoring/TradeLoggerSQLite.mqh do proprio
//       projecto compila 0/0 e faz round-trip completo (BTCUSD, lucro 10.00,
//       volume 0.01, origem PROBE, 16384 bytes).
// CORRECAO: o include do TradeLoggerSQLite deixa de estar atras da macro
// XAI_USE_TRADELOG_SQLITE. O motivo escrito no EA ("precisa de Database.mqh,
// que nao existe") ja' tinha sido corrigido DENTRO do modulo no P2.11: o
// SQLite e' nativo da linguagem e nao precisa de include nenhum. A gravacao
// fica atras do input EnableDatabase (true nos dois graficos) e o caminho passa
// a vir do input DatabasePath, que existia desde sempre e NUNCA era lido - o
// DatabaseManager montava um caminho absoluto em Experts\XAU_AI_PRO\
// Enterprise\Data que a via nativa recusa com 5002.
// Dois defeitos de fidelidade corrigidos no mesmo bloco: a linha de historico
// gravava SL=0 e TP=0 numa operacao que teve os dois (rec.sl e rec.tp nunca
// eram preenchidos, apesar de a struct os ter e o INSERT os ligar) e a frase
// [DATABASE] DESATIVADA dizia que a base nao era suportada sem nomear que o
// historico passa a ser gravado pelo modulo nativo.
// Nenhum limite, lote, alvo, stop, spread, preco, RR, confianca de IA, regra de
// entrada ou de saida, ou parametro de risco foi alterado: liga-se um registo
// de historico que o operador ja' tinha pedido por input.
// As SEIS fontes de identidade passam a 1.2.324 / 1.524.
// v1.2.323 (12/12/2026) - P1.3820: O TECTO DE LOTE IMPRIMIA 0.000 QUANDO NAO
// HAVIA TECTO NENHUM.
// MEDIDO no journal do expert em 12/12/2026 19:05:29 (BTCUSD e ETHUSD M15,
// build v1.2.322, conta demo 1302510369): "[GROWTH] degrau=GRANDE |
// saldo=12497.49 | alvo=5.50 USD | tecto lote=0.000 | alvo minimo
// viavel(0.000 lote)=0.00 USD", duas vezes por arranque.
// Lido como numero, 0.000 anuncia "nenhum lote permitido", que e' o oposto do
// que o codigo faz: Management/GrowthPolicy.mqh GrowthLotCeiling() devolve 0.0
// de proposito quando o degrau NAO tem tecto (o degrau GRANDE nao usa
// GrowthSmallLotTarget/GrowthMediumLotTarget) e Core/ExecutionEngine.mqh so
// clampa o lote quando tetoDegrau > 0.0. A coluna "alvo minimo viavel" tambem
// saia sempre 0.00 sem tecto, porque GrowthMinViableTargetUsd recebia lote 0.
// CORRECAO em Management/MoneyLadder.mqh: com tecto a linha fica igual ao que
// era; sem tecto publica "tecto lote=SEM TECTO (o degrau X nao limita lote)" e
// cala a coluna que nao descreve nada.
// Nenhum limite, lote, alvo, stop, spread, preco, RR, confianca de IA, regra de
// entrada ou de saida, ou parametro de risco foi alterado: muda apenas a linha
// que o dono le.
// As SEIS fontes de identidade passam a 1.2.323 / 1.523.
// v1.2.323 (12/12/2026) - P1.3821: O PISO DA IA PASSA A DIZER O SENTIDO E O
// TOKEN DO COPILOT SAI DO .chr.
// MEDIDO em 12/12/2026 19:05 no forward vivo (conta demo 1302510369, BTCUSD e
// ETHUSD M15, build v1.2.322): tres pontos por decidir, todos de CONFIGURACAO
// e de SEGREDO, nenhum de logica de trading.
//
//  (1) PISO DA AUTORIDADE DA IA. Files\XAU_AI_PRO\ai_floor.txt = 30.0 sobre
//      AIAuthorityMinScore = 70.0. O override a quente e' decisao do dono
//      (v1.2.276) e NAO muda: continua a mandar o ficheiro. O que faltava era
//      o SENTIDO - o journal dizia "valor=30.00 (override) | input=70.00" e
//      nao nomeava que o ficheiro AFROUXAVA o piso em 40 pontos, ou seja, que
//      autorizava a IA a falar pelo dono 40 pontos antes do input. A linha
//      passa a publicar delta, direcao (AFROUXA/APERTA/IGUAL) e
//      MinAIConfidence na MESMA linha, porque esse input tambem pode divergir
//      entre graficos (30 num, 35 noutro) e nao saia em lado nenhum.
//
//  (2) TOKEN DO COPILOT. Era o ultimo segredo deste EA em texto claro no .chr
//      do grafico - exactamente o que o P1.3818 tirou ao token do MCP. Passa a
//      existir fonte em ficheiro privado, o mesmo padrao SecretFile:
//        MQL5\Files\XAU_AI_PRO\secrets.d\copilot_token.txt   (8+ caracteres)
//      A pasta Files/XAU_AI_PRO esta' no .gitignore, portanto o segredo nao e'
//      versionado. O input CopilotHubToken continua a MANDAR quando tem 8+
//      caracteres, logo nada quebra para quem ja' o tenha preenchido; a linha
//      [COPILOT] canal passa a declarar a ORIGEM (nunca o valor), e o token
//      pode ser apagado do .chr sem apagar o canal.
//
//  (3) Nao mexi em nada disto, e continua por decidir do lado do dono:
//      MinAIConfidence por grafico (30/35) e o proprio valor do ai_floor.
//      Nenhum limite, regra de entrada ou de saida, parametro de risco, lote,
//      spread, alvo ou precificacao foi tocado.
//
// v1.2.322 (12/12/2026) - P1.3819: O P1.3817 DERRUBAVA O EA NO ARRANQUE E FOI
// REVERTIDO. MEDIDO no journal do expert, conta demo 1302510369:
//   06:11:08.113 [START] XAU_AI_PRO v1.2.321        (ETHUSD,M15)
//   06:11:08.226 [DATABASE] DatabaseManager initialized
//   06:11:11.353 Access violation at 0x0000000000000000 write to 0x0000000000000000
//   06:11:17.589 / 06:11:17.670 / 06:11:19.349      (BTCUSD,M15, mesmo padrao)
// Journal do terminal: "initializing of XAU_AI_PRO (ETHUSD,M15) failed with code
// -1" e "expert XAU_AI_PRO (ETHUSD,M15) removed", e o mesmo no BTCUSD. As DUAS
// instancias foram removidas dos graficos e o forward ficou PARADO.
// A ultima linha util de cada arranque e' a do DatabaseManager: a violacao
// acontece no caminho que o P1.3817 passou a compilar.
// PROVA de que e' dentro do sqlite3_open: a pasta
// Experts\XAU_AI_PRO\Enterprise\Data continua VAZIA e xau_ai_pro.db nunca
// nasceu - o sqlite cria o ficheiro na propria chamada de open.
// CAUSA: as assinaturas do #import nao correspondem a ABI x64. O C espera
// int sqlite3_open(const char *filename, sqlite3 **ppDb) e escreve 8 bytes no
// segundo parametro; a declaracao local usa int & (4 bytes). sqlite3_exec
// declara string &errmsg onde o C espera char**, e sqlite3_errmsg esta'
// declarada como a devolver string onde devolve const char*.
// CORRECAO: Enterprise/DatabaseManager.mqh volta a ter a macro comentada, o que
// repoe o comportamento do P1.58 - o EA carrega em qualquer terminal e o
// Connect() publica 1 linha por sessao a dizer que a base esta ausente por
// decisao de COMPILACAO. O MCP do P1.3818 (token em ficheiro secrets.d) NAO e'
// afectado e continua activo.
// Para religar o sqlite falta: m_db a long, errmsg a uchar[], sqlite3_errmsg a
// long, e teste em ISOLAMENTO antes do forward.
// Nenhum limite, regra de entrada ou de saida, lote, alvo, stop, spread, preco,
// RR, confianca de IA ou parametro de risco foi alterado.
// As SEIS fontes de identidade passam a 1.2.322 / 1.522.
// v1.2.321 (12/12/2026) - P1.3817 + P1.3818: BUILD QUE TRAZ O QUE OS INPUTS
// PEDIAM, E A PRIMEIRA IDENTIDADE FORMAL DESDE 10/12.
// MEDIDO em 12/12/2026 no journal do expert (conta demo 1302510369, BTCUSD e
// ETHUSD M15, build v1.2.320): as duas charts corriam com EnableDatabase=true e
// EnableMCPServer=true e publicavam, no mesmo arranque, "[DATABASE] DESATIVADA |
// build sem sqlite3 (macro XAI_USE_SQLITE_DLL nao definida)" e "[MCP] nao
// arrancou | token com 0 caracteres, minimo 8". Nenhuma das duas era defeito de
// configuracao: o binario nao trazia a base de dados por decisao de COMPILACAO
// (P1.58) e o token do MCP so' podia vir de um input que esta vazio.
// P1.3817 liga o sqlite: Enterprise/DatabaseManager.mqh define
// XAI_USE_SQLITE_DLL, e a pre-condicao do P1.58 foi medida antes -
// experts_dll_allowed=true neste terminal, logo o #import resolve no
// carregamento. A pasta onde o .db nasce faltava e foi criada.
// P1.3818 da' fonte ao token do MCP: MQL5\Files\XAU_AI_PRO\secrets.d\mcp_token.txt
// (padrao SecretFile, pasta no .gitignore, segredo fora do repositorio), com o
// input MCPServerToken a mandar quando tem 8+ caracteres. O journal publica a
// ORIGEM do token, nunca o valor.
// Nenhum limite, lote, alvo, stop, spread, preco, RR, confianca de IA, regra de
// entrada ou de saida, ou parametro de risco foi alterado: liga-se uma base de
// dados de registo e um servidor MCP de LEITURA, ambos ja' pedidos por input.
// As SEIS fontes de identidade passam a 1.2.321 / 1.521.
// P1.3813 (v1.2.320): O CHECKLIST REPROVAVA UM ITEM POR OPCAO E O RELATORIO
// DE ARRANQUE NUNCA DIZIA 17/17.
// MEDIDO no relatorio de arranque
// Common\Files\XAU_AI_PRO\ProductionChecklist.txt (snapshot de init
// 2026.12.10 21:34, build v1.2.319): 16/17 passed | 1 failed | 0 critical
// failed, READY: YES, com a unica falha
//   "[OPTIONAL] Scanner: FAIL - Scanner multi-symbol desabilitado".
// CAUSA, por leitura de codigo em Monitoring\ProductionChecklist.mqh: o
// CProductionChecklist::CheckScanner copiava EnableMultiSymbol directamente
// para o bit de PASS, e o item 15 esta declarado NAO CRITICO (m_critical[15] =
// false). No modo escolhido para o forward (single-symbol, 1 simbolo por
// grafico) EnableMultiSymbol=false, logo o item reprovava em TODOS os
// arranques. MESMO DEFEITO no item 16 (m_critical[16] = false): o
// CheckPerformance copiava EnableBacktestAnalyzer || EnableBenchmark para o
// bit de PASS e reprovaria com as duas opcoes desligadas.
// REGRA JA RATIFICADA: o P1.46 (v1.2.64) fixou que desligar uma funcionalidade
// por opcao e PASS com a marca "(opcional)", e os itens 12 (Notificacoes),
// 13 (Auditoria) e 14 (Dashboard) ja o cumprem desde entao.
// CORRECAO: os itens 15 e 16 devolvem PASS sempre - "Multi-symbol
// habilitado" / "Metricas de performance ativas" quando a opcao esta ligada,
// e "... desativado (opcional)" quando esta desligada. O item 9 (Logs) fica
// de proposito como esta: sem log nao ha evidencia de auditoria, portanto logs
// desligados continuam a ser FAIL (nao critico, nao bloqueia).
// Nenhum limite, regra de entrada ou de saida, lote, alvo, stop, spread, preco
// ou parametro de risco foi alterado: muda apenas a classificacao de dois
// itens de diagnostico de arranque, e o portao de execucao continua a ser o
// SpreadFilter por tick (nada consulta IsReady()).
// As SEIS fontes de identidade passam a 1.2.320 / 1.520.

// P1.3812 (v1.2.319): O ECO [DATA] SAVED PROMETIA 1 LINHA POR SIMBOLO POR DIA
// E ENTREGAVA UMA POR RELOAD.
// MEDIDO no journal de 09/12/2026 (MQL5\Logs\20261209.log, hora local): 92
// linhas [DATA] SAVED no dia para 90 arranques do EA; por arranque a
// distribuicao foi 1 linha em 14 arranques, 2 em 33, 3 em 3 e 4 em 1, ou seja
// em 37 dos 90 arranques saiu mais do que uma linha. A MESMA vela foi
// anunciada 13 vezes: TIME=2026.12.09 12:45:00 as 08:03:56.657 (BTCUSD),
// 08:03:56.782 (ETHUSD) e 08:03:56.909 (SOLUSD) e outra vez as 08:04:21.179,
// 08:04:35.676, 08:05:12.441, 08:05:12.567, 08:05:12.693, 08:08:03.369,
// 08:08:04.810, 08:08:05.800, 08:13:29.721 e 08:13:30.216, com os builds
// v1.2.287 e v1.2.288.
// CAUSA MEDIDA com a sonda Scripts\XAI_GVProbe.mq5 (so leitura, compilada e
// corrida no grafico BTCUSD M15):
//   * 23:33:35.685 - XAI_LG_datasaved_BTCUSD = 2026.12.09 23:14:37 (idade
//     1138 s) e XAI_LG_datasaved_ETHUSD = 23:14:36: dentro da mesma sessao o
//     portao por GlobalVariable SEGURA a repeticao;
//   * 23:34:31.803/.871 - o EA recarrega com o build v1.2.318;
//   * 23:34:32 - as 43 chaves XAI_LG_* ficam TODAS re-carimbadas em 23:34:32
//     (config, init_all, sess_*, version_1.2.318 ...): o reload limpa as
//     variaveis globais do terminal;
//   * 23:34:32.485 (ETHUSD) e 23:34:33.940 (BTCUSD) - a linha sai outra vez
//     com TIME=2026.12.10 04:15:00, a MESMA vela, apesar da janela de 86400 s;
//   * 23:36:13.692 - a sonda le datasaved_BTCUSD = 23:34:33 (idade 100 s).
// Ou seja: o portao do P1.79 nao atravessa um reload, e cada reload do EA
// volta a anunciar a mesma vela uma vez por simbolo. E o mesmo mecanismo que
// o P1.3810 mediu no Kill Switch (duas charts publicaram com 210 ms de
// diferenca).
// SEGUNDO DEFEITO, este por leitura de codigo e nao medido no journal: o
// carimbo dlLastEchoDay[symbolIndex] so avancava quando a linha saia, portanto
// enquanto o portao dizia que nao, a condicao ficava verdadeira para sempre e o
// portao era consultado em cada vela fechada durante o resto do dia (ate 96
// consultas por simbolo por dia por grafico).
// CORRECAO em AI/DataLogger.mqh, so de impressao e de IO de log: (1) o eco
// passa a usar um marcador em FICHEIRO (Files\XAU_AI_PRO\logger_echo.visto,
// chave SIMBOLO;AAAA.MM.DD, com poda das chaves de outros dias), o mesmo
// mecanismo que o P1.3810 provou em producao, e deixa de depender de
// GlobalVariable; (2) o carimbo local avanca SEMPRE, logo o marcador e lido no
// maximo uma vez por simbolo por dia por grafico; (3) falha de ficheiro
// devolve false e a linha SAI (fail-open): erro de log nunca esconde
// informacao. O texto da mensagem publicada nao muda. Nenhum limite, regra de
// entrada ou de saida, lote, alvo, stop, spread, preco ou parametro de risco
// foi alterado.
// NOTA MEDIDA: o .mqproj tinha ficado em 1.517 / v1.2.317 porque o processo que
// compilou o build v1.2.318 as 23:33:45 nao actualiza esse ficheiro; este ciclo
// poe-no em 1.519 / v1.2.319 e o numero 1.518 / v1.2.318 fica sem registo no
// .mqproj, tal como aconteceu com o 1.515.

// P1.3807 (v1.2.314): O [EVENT] DROP ANUNCIAVA UMA PERDA QUE NAO ACONTECEU.
// MEDIDO 09/12/2026 22:52:13.239 (hora LOCAL, conta demo 1302510369, ETHUSD
// M15, build v1.2.313, reload simultaneo dos dois graficos): o journal do
// expert recebeu
//   "[EVENT] DROP | lock perdido antes da escrita | SYSTEM_START | ETHUSD |
//    total_dropped=1 | Lock | contention=0 | timeouts=0 | depth=1"
// e o ficheiro Data\forward_test_events.csv tem, na linha seguinte ao BTCUSD,
//   "2026.12.10 03:52:13,SYSTEM_START,ETHUSD,PERIOD_M15,0,INFO,EA,
//    EA inicializado 1.2.313,mode=live chart=ETHUSD,ONLINE".
// O evento NAO se perdeu: o EventEmit repete a escrita ate 3 vezes desde o
// P1.3668 e a 2.a tentativa escreveu-o. O que se perdeu foi a POSSE do lock,
// que e uma tentativa abandonada, nao um evento perdido; a linha e o contador
// total_dropped (205 no dia, 201 deles TRADE_REJECTED) mediam tentativas.
// Correcao em Monitoring/EventEmitter.mqh, so de impressao e de contagem:
// (1) a tentativa que perde a posse passa a "[EVENT] REPETIR | posse do lock
//     caiu antes de escrever | ... | tentativa=N/3 | nada escrito nesta
//     tentativa" e conta em g_ev_retried, nao em g_ev_dropped;
// (2) o "[EVENT] DROP | evento NAO escrito depois de 3 tentativas" sai UMA
//     vez, no fim das tres, onde a perda e real;
// (3) a linha de lock nao obtido passa a dizer "evento NAO escrito" e a
//     imprimir sym em vez do parametro cru symbol, que fica "" quando o
//     chamador o omite;
// (4) EventSummary passa a publicar Written, Dropped e Retried.
// Nenhum limite, regra de entrada ou de saida, lote, alvo, stop, spread,
// preco ou parametro de risco foi alterado, e nenhum evento deixou de ser
// tentado: muda o texto de duas linhas de journal e a atribuicao de dois
// contadores de observabilidade.

// P1.3810 (v1.2.317): O QUE O P1.3809 PROMETIA - UMA LINHA POR RELATORIO - NAO
// ACONTECEU. A DEDUPLICACAO POR GLOBALVARIABLE NAO SERVIU.
// MEDIDO 09/12/2026 23:10:13.407 (ETHUSD) e 23:10:13.617 (BTCUSD), build
// v1.2.315: as duas charts publicaram a MESMA linha 'relatorio antigo', com a
// mesma assinatura (escrito=2026.12.09 21:22, idade=1h47m); e outra vez as
// 23:10:59.379/.567 no build v1.2.316. Ou seja: a posse do GlobalVariable
// XAI_KS_AUTO_VISTO nao foi vista pela segunda chart, e o efeito prometido
// (-78 linhas/dia) nao se verificou.
// Correcao: a assinatura passa a um ficheiro-marcador
// MQL5\Files\XAU_AI_PRO\KILL_SWITCH.auto.visto (XAI_KS_VISTO_FILE), lido e
// escrito em cada arranque. O resto da linha do P1.3809 fica igual: escrito,
// idade, vigente, estado_agora e efeito_na_altura.
// NOTA MEDIDA: o build v1.2.315 das 23:10:13 foi compilado por OUTRO processo
// (mtime 23:07:39 nos ficheiros de identidade) 46 s depois de este corte ja
// estar no KillSwitch.mqh, portanto esse .ex5 levou o P1.3809 sem o
// documentar. Este build 1.2.317 documenta-o.

// P1.3811 (v1.2.318): A VELA VOLTAVA A FICAR LIVRE A CADA TICK QUANDO A
// EXECUCAO FALHAVA.
// MEDIDO 09/12/2026 no ficheiro Data\forward_test_events.csv: 20 069 linhas
// TRADE_REJECTED com retcode POSITION_LIMIT nas ultimas 30 000 linhas (BTCUSD
// 14 246 e ETHUSD 5 823), a ~40 por segundo entre 2026.12.09 01:51:59 e
// 2026.12.10 03:59:59 (hora de SERVIDOR). Mecanismo: OpenClaimTake() reclama a
// vela antes de ExecuteTrade() e o ramo de falha devolve a porta a LIVRE com
// OpenClaimRelease(); o latch e o intervalo minimo so sao escritos no SUCESSO.
// Enquanto ExecuteTrade devolvesse false (posicao ou limite, guarda manual,
// custo, lote) o pipeline inteiro voltava a correr em cada tick.
// Correcao em Core/MarketScanner.mqh: RetryGateBlocked/RetryGateMarkFailed
// (GlobalVariable XAI_PRO_RETRY_<simbolo>_<vela>) e a mesma vela passa a ser
// retentada no maximo 1 vez por MinSecondsBetweenTradesPerSymbol (60 s nesta
// chart), em vez de a cada tick. Nenhum portao muda de veredicto nem de
// limite: muda apenas a cadencia da retentativa.
// P1.3809 (v1.2.316): O RELATORIO DO KILL SWITCH AFIRMAVA UM BLOQUEIO QUE JA
// NAO EXISTIA - NO MESMO ARRANQUE QUE DIZIA LIVRE.
// MEDIDO 09/12/2026 (hora LOCAL, conta demo 1302510369, BTCUSD e ETHUSD M15):
// 84 arranques do EA produziram 186 linhas [KILL SWITCH]; 84 delas eram o
// "relatorio da sessao anterior". Em 53 desses arranques o journal publicou,
// no MESMO arranque, estas duas linhas:
//   22:56:54.080 | [KILL SWITCH] estado no arranque | LIVRE (sem
//                  XAU_AI_PRO\KILL_SWITCH.flag)
//   22:56:54.512 | [KILL SWITCH] relatorio da sessao anterior | XAU_AI_PRO |
//                  KILL SWITCH ARMADO AUTOMATICAMENTE motivo=DRAWDOWN ALTO
//                  29.93% >= 24.00% hora_local=2026.12.09 21:22:36
//                  efeito=entradas BLOQUEADAS ate reiniciar o EA nota=...
// O ficheiro MQL5\Files\XAU_AI_PRO\KILL_SWITCH.auto.txt (272 bytes) e um
// RELATORIO, nao o interruptor, e o estado real nesse instante era LIVRE.
// Pior: 39 das 84 linhas re-anunciavam um relatorio de 07/12/2026 23:08,
// dois dias depois de ter perdido efeito.
// Causa: PublicarRelatorioAnterior() despejava o ficheiro VERBATIM em cada
// OnInit, sem idade e sem vigencia.
// Correcao (Core\KillSwitch.mqh): a linha passa a chamar-se "relatorio
// antigo" e publica so o que consegue provar - escrito=<data de escrita do
// ficheiro>, idade=<...>, vigente=SIM/NAO lido de Ativo() nesse instante,
// estado_agora=<Estado()>, e o texto do ficheiro com "efeito=" renomeado
// para "efeito_na_altura=" e a nota removida; sai UMA vez por relatorio
// distinto (assinatura em GlobalVariable XAI_KS_AUTO_VISTO = data de escrita
// x tamanho), em vez de duas por arranque. Efeito medido esperado: -78
// linhas/dia de ruido e zero linhas a afirmar bloqueio com interruptor livre.
// NOTA DE BUILD: este .ex5 leva tambem o P1.3808 (v1.2.315), escrito por
// outro processo que edita este mesmo EA e ja registado no changelog. A
// numeracao P1.3809/v1.2.316 existe porque o P1.3808 ja estava tomado quando
// este corte foi aplicado.
// P1.3808 (v1.2.315): O EA ESCREVIA UMA REJEICAO POR TICK NO CSV.
// MEDIDO 09/12/2026 23:00 no ficheiro Data\forward_test_events.csv: 45,7 MB,
// 161 725 linhas e 103 250 TRADE_REJECTED, dos quais POSITION_LIMIT=20 516 a
// entrar a ~40 linhas/segundo (ultima 2026.12.10 03:59:59). O Print dos ramos
// !CanOpenPosition e !CanTrade ja estava limitado a 1 por 300 s pelo
// DiagGateAllow, mas o EventTradeRejected ficava FORA do portao e escrevia em
// cada tick; cada escrita toma o LOCK GLOBAL de eventos, portanto o flood
// agravava a contencao entre as duas charts (causa-raiz dos [EVENT] REPETIR do
// P1.3807). Correcao em Core/ExecutionEngine.mqh: o veto e o return false
// continuam em cada tick e so a escrita passa para dentro do portao, com o
// numero de tentativas recusadas publicado na linha.
// Nenhum limite, lote, alvo, stop, spread, preco, RR, confianca de IA ou regra
// de entrada e alterado: muda a cadencia de duas linhas de diagnostico.

// P1.3804 (v1.2.311): TRES ROTULOS QUE AFIRMAVAM MAIS DO QUE MEDIAM.
// MEDIDO no build v1.2.310, MQL5/Logs/20261209.log, janela 21:58:48 a
// 22:31:00 (32,2 min, 310 linhas, BTCUSD e ETHUSD M15):
// (1) o [SCANNER] RESUMO imprimia 'visitas=1463' e, no FIM DA MESMA LINHA,
//     '... (contagens de LEITURA na janela; NAO sao visitas)'. Esse aviso
//     foi escrito para os contadores de ADX e de sinal (6169 leituras contra
//     1463 visitas, logo nao podem ser visitas), mas lido no fim da linha
//     desmentia tambem o 'visitas='. O campo conta visitas a simbolo de
//     facto: ProcessSymbol (Core/MarketScanner.mqh) incrementa uma vez por
//     simbolo visitado. Passa a 'visitas_simbolo=' e o aviso passa a
//     nomear so os dois contadores que medem leituras.
// (2) o mesmo resumo imprimia 'bloqueios=1463' quando o [FUNIL] da linha
//     seguinte media 'bloqueios_AllowTrade=889'. A diferenca sao os 574
//     NoSignal, que sao ciclos sem sinal e nao bloqueios nenhuns; somados,
//     os 1463 liam-se como 1463 vetos. Passa a 'sem_trade=1463', com a
//     quebra por motivo na mesma linha logo depois.
// (3) o [RESUMO] imprimia 'dia fechado: +0.00 de 113.70 USD (0% da meta da
//     conta)' ao lado de 'entradas_hoje(conta)=5' e 40 minutos depois de o
//     dono fechar 5 posicoes manuais com -1770,83 USD de realizado. O
//     numero e de LucroRealizadoHojeUSD(), que filtra DEAL_MAGIC, e a meta
//     e da CONTA: o zero e o dia do EA, nao o dia da conta. Passa a
//     'dia fechado do EA'.
// Correcacao em Core/MarketScanner.mqh e Monitoring/OperatorBrief.mqh.
// Nenhum limite, regra de entrada ou de saida, lote, alvo, stop, spread,
// preco ou parametro de risco foi alterado: muda o NOME de tres campos e o
// ambito de um aviso. Nenhum contador foi zerado nem desligado.

// P1.3803 (v1.2.310): O P1.3802 USAVA COMO CHAVE DE ESTADO O CAMINHO
// MEDIDO, E O CAMINHO MEDIDO MUDA A CADA TICK. MEDIDO no build v1.2.309,
// MQL5/Logs/20261209.log, janela 21:55:11.827 a 21:56:21.094 (69 s,
// BTCUSD e ETHUSD M15, conta demo 1302510369): 154 linhas
// '[VALIDATION] APPROVED |', 2,2 por segundo, contra as 41 por dia do
// build v1.2.308 que o P1.3802 queria reduzir. A causa foi de desenho, e
// deste turno: 'estadoApr = "S" + signal + "|" + caminho' levava ao
// portao os valores 'dist=' e 'atr%=' que se alteram a cada tick, pelo
// que o portao nunca reconhecia o mesmo estado. CORRECAO, em
// Core/ValidationEngine.mqh, um sitio: (1) ao lado de 'caminho' (texto
// medido, impresso na integra) passa a existir 'caminhoEstado', so com o
// qualitativo que nao muda tick a tick - 'trend_contra', 'adx_ok' ou
// 'adx_skip', 'regime=<nome>', 'ai' e 'news'; (2) a chave de estado passa
// a ser 'S<signal>|' + caminhoEstado, portanto a linha APPROVED só sai
// quando o desfecho qualitativo muda ou no heartbeat de 30 min, com
// 'repeticoes=N' contado de facto. O que muda e' o criterio de cadencia
// da linha; o texto publicado fica mais rico do que era. Nenhum limite,
// regra de entrada ou de saida, lote, alvo, stop, spread, preco ou
// parametro de risco foi alterado: muda a cadencia e o conteudo de
// linhas de journal.

// P1.3802 (v1.2.309): O CAMINHO APROVADO DO [VALIDATION] GASTAVA SEIS
// LINHAS POR AVALIACAO E VOLTAVA A ANUNCIA-LAS DE 5 EM 5 MINUTOS. MEDIDO em
// MQL5/Logs/20261209.log (build v1.2.308, conta demo 1302510369, BTCUSD e
// ETHUSD M15): 727 linhas [VALIDATION] no dia, e as mais repetidas eram
// 'REGIME OK | BTCUSD | TREND_DOWN' 54, 'AI OK | BTCUSD' 54, 'NEWS OK |
// BTCUSD' 54, 'APPROVED | BTCUSD | Signal=1' 41 e 'TREND CONTRA OK | BTCUSD'
// 39, alem de 47 'Iniciando checklist'. Cada avaliacao aprovada escrevia ate
// seis linhas para um unico desfecho, e o portao em vigor
// (ValidationLogAllowedLocal, janela de 300 s) so limitava a REPETICAO do
// mesmo texto: passados os 5 minutos a mesma frase voltava como se fosse um
// facto novo. CORRECAO, em Core/ValidationEngine.mqh e
// Monitoring/ValidationChecklist.mqh, sem tocar em nenhuma validacao:
// (1) o caminho aprovado passa a ser ACUMULADO numa so string 'caminho=' com
// os valores que foram medidos (ADX lido e minimo, regime, ATR% e banda, ai,
// news, e a contramao autorizada com o motivo dela) e sai numa UNICA linha
// APPROVED; (2) essa linha deixa de re-anunciar estado - sai quando o
// desfecho (Signal + caminho medido) MUDA e, quando nada muda, volta no
// maximo 1x/30 min como heartbeat com 'repeticoes=N', o numero de avaliacoes
// iguais caladas desde a ultima linha, contado de facto; (3) 'avaliacao=#N'
// e o numero REAL de chamadas a ValidateTrade nesta instancia, para a linha
// nao se ler como 'mais uma vez o mesmo facto'; (4) o veto 'BLOCK | ADX'
// passa a publicar o ADX lido e o minimo que o barrou; (5) o checklist de
// init passa de tres linhas para uma, com READY, WARNING e BLOCKED medidos e
// a nota de que e diagnostico de init e nao portao. Os vetos (BLOCK | ...)
// ficam exactamente como estavam, com o mesmo portao de 300 s: um veto e
// sempre noticia. Nenhum limite, regra de entrada ou de saida, lote, alvo,
// stop, spread, preco ou parametro de risco foi alterado: muda a cadencia e
// o conteudo de linhas de journal.

// P1.3801 (v1.2.308): os dois graficos do EA escreviam o snapshot de backup
// na MESMA pasta do dia. MEDIDO em MQL5/Logs/20261209.log, build v1.2.307,
// ciclo das 20:13:02: as duas instancias criaram a pasta
// 'backup_20261209_201302' no mesmo segundo e escreveram os mesmos nomes de
// destino (Predictions_55_<ts>.bak, Config_1_<ts>.bak), pelo que cada uma
// contou os ficheiros da outra como falha: BTCUSD 'copiados=50 falhas=35'
// (copia_falhada=32 destino_ruim=3) e ETHUSD 'copiados=37 falhas=48'
// (copia_falhada=48), com 'Destino vazio (0 bytes)' e 'Falha na copia ...
// Erro=5020' na mesma pasta. Correcao em Enterprise/BackupManager.mqh:
// (1) a pasta do snapshot passa a ser backup_<AAAAMMDD_HHMMSS>_<SIMBOLO>
// (InstanceTag, maiusculas alfanumericas do simbolo), portanto cada grafico
// escreve na sua propria pasta; (2) CleanupOldBackups passa a contar a
// retencao BackupMaxKeep POR INSTANCIA e continua a limpar as pastas da
// geracao anterior (backup_ + 15 digitos) para o disco nao crescer sem fim,
// sem tocar nas pastas marcadas de outras instancias; (3) GetLatestBackupPath
// prefere a pasta da propria instancia e so cai para a mais recente global
// quando ainda nao existe nenhuma sua. Nenhum limite, regra de entrada ou de
// saida, lote, alvo, stop, spread, preco ou parametro de risco foi alterado:
// muda o NOME da pasta onde o backup e escrito e a conta da retencao.
// P1.3800 (v1.2.307): O [TRADE BLOCK] RE-ANUNCIAVA O MESMO BLOQUEIO DE MINUTO
// EM MINUTO. MEDIDO 09/12/2026 na janela 20:04:27-20:06:48 (141 s, 406 linhas
// do journal): '[TRADE BLOCK] CIRCUIT BREAKER | State=SAFE_MODE | Reason=High
// drawdown detected' saiu 8 vezes, 2 por minuto por grafico, sempre com o texto
// identico e sem contador do que ficou calado - AllowBlockPrint() e' 1x/60 s
// por instancia e nao olha ao motivo. O anuncio passa a ser por ESTADO
// (State+Reason): a primeira leitura de cada estado sai na hora, as repeticoes
// do mesmo estado ficam abafadas e so voltam 1x/hora com o numero de leituras
// caladas. 2/min por grafico passam a no maximo 1/hora por grafico. O mesmo
// turno corrige o [BACKUP] em Enterprise/BackupManager.mqh. Nenhum limite,
// regra de entrada ou de saida, lote, alvo, stop, spread, preco ou parametro de
// risco foi alterado: muda a cadencia e o conteudo de linhas de journal.

// P1.3794 (v1.2.301): O CIRCUITO ANUNCIAVA O MESMO ESTADO DE 30 EM 30 S E O
// 'Trigger #N' CONTava PASSAGENS, NAO ACCIONAMENTOS. MEDIDO 09/12/2026: o par
// [CIRCUIT] HIGH DRAWDOWN + SAFE MODE saiu de 30 em 30 s por grafico entre
// 13:03 e 16:21 e o contador chegou a #376 com o estado sempre em SAFE MODE.
// (1) CheckHighDrawdown() -> uma linha por ENTRADA e uma por SAIDA, com o
//     numero de leituras caladas; (2) ForceSafeMode() -> nao re-conta nem
//     re-anuncia o mesmo motivo. O veredicto (true/false, return do Run) fica
//     igual: so muda o que se escreve no journal. Ver Enterprise/CircuitBreaker.mqh.
//
// P1.3791 (v1.2.298): O PISO DO TIMEOUT DE TICK DIZIA '2x HealthWatchdogInterval'
// E ERA 1x. MEDIDO no reload do v1.2.296, 09/12/2026 as 10:56 (hora LOCAL, conta
// demo 1302510369, BTCUSD e ETHUSD M15): os inputs EM VIGOR trazem
// HealthWatchdogInterval=120 nos dois graficos e o piso estava LITERAL em 120 s,
// logo a frase '2x' do P1.3789 descrevia 1x a cadencia configurada.
// CORRECAO (Monitoring\HealthMonitor.mqh, um sitio): o piso deixa de ser o
// literal 120 e passa a ser o MAIOR entre 120 s e 2x HealthWatchdogInterval lido
// do input em vigor, ANTES de HealthGetTickTimeoutLimitSec() aplicar a adaptacao
// por cadencia (3x a media observada). Com 60 -> 120 s; com 120 -> 240 s; com
// 300 -> 600 s. Nenhum limiar de risco, lote, SL, TP, spread, RR, confianca de IA
// ou regra de entrada foi alterado, e nenhuma guarda foi desligada.
//
// P1.3789 (v1.2.296): TRES RUIDOS MEDIDOS NO JOURNAL DE 09/12/2026.
// (1) HEALTH: piso do timeout de tick 15 s -> 120 s; a adaptacao por cadencia
//     mantem-se, um feed morto continua a reprovar. Nove blocos ERROR em 65 min
//     com todos os heartbeats e contadores a 0. O '2x HealthWatchdogInterval'
//     estava ERRADO e foi corrigido no P1.3791 (o watchdog em vigor e 120 s).
// (2) HEALTH: 'Segundos sem tick' passa a ser o valor capturado na checagem,
//     com a idade da medicao, e deixa de contradizer o 'Motivo:'.
// (3) KILL SWITCH: uma linha por armamento (o armamento marca o relogio do
//     aviso) e repeticao 1x/hora em vez de 300 s.
// (4) MARKET INTELLIGENCE: 14 linhas cruas -> uma linha [INTEL], sem o ' | '
//     pendurado quando nao ha motivo de bloqueio.
// Ver Monitoring\HealthMonitor.mqh, Core\KillSwitch.mqh e
// Filters\MarketIntelligence.mqh. Nenhum limite de risco, lote, SL, TP,
// spread, RR ou regra de entrada foi alterado.
//
// P1.3788 (v1.2.294): o resumo de saude acusava ERROR sem nomear a causa.
// Ver Monitoring\HealthMonitor.mqh: linha Motivo + limite de tick adaptativo.
// v1.2.293 (09/12/2026) - P1.3787: O JOURNAL DECLARAVA SAUDE ANTES DE MEDIR.
//
// MEDIDO no journal de 09/12/2026 as 08:51:16 (hora LOCAL do terminal, conta
// demo 1302510369, build v1.2.292), 30 s depois do reload:
//
//   [HEALTH] HEALTHY | uptime=30s | checks=0 | sem tick=0s | resumo completo 1x/hora
//
// A palavra HEALTHY vinha de HealthGetStateString(), que devolve o estado
// GUARDADO, e naquele instante o numero de checagens era ZERO: nenhuma
// verificacao tinha corrido e a linha ja afirmava que estava tudo saudavel.
// O checks=0 ao lado nao desmente a palavra - quem le a primeira metade da
// frase fica com um veredicto que nao foi medido.
//
// CORRECAO: quando g_healthCheckCount <= 0 a linha imprime
// 'SEM CHECAGEM AINDA' em vez do estado, e continua a mostrar uptime, checks
// e segundos sem tick. A partir da 1a checagem a linha volta a nomear o
// estado, como antes. Nenhuma checagem foi desligada, nenhum limiar de saude
// mudou e o bloco completo ([HEALTH] + HEALTH MONITOR) fica igual.
//
// SO TEXTO DE JOURNAL: nenhum limite, lote, SL, TP, spread, RR, confianca de IA
// ou regra de entrada foi alterado, e nenhuma guarda foi desligada.
//==================================================

// v1.2.292 (09/12/2026) - P1.3786: DUAS LINHAS DO JOURNAL QUE NOMEAVAM MAL O QUE
// MEDIAM, e o que MEDIAM era o proprio texto.
//
// (1) [SCHEDULER] "Tasks: 0 | " saia com um separador sem nada depois e com a
//     palavra "Tasks" a nao dizer de quem eram as tarefas. MEDIDO no journal de
//     09/12/2026 (builds v1.2.290 e v1.2.291, 08:31 e 08:36, conta demo
//     1302510369): a linha saiu nos DOIS graficos, sempre com zero tarefas e
//     sempre com o separador orfao. Passa a
//     "tarefas_registadas(nesta_instancia)=N | lista=..." e o separador so
//     aparece quando ha tarefas para listar. Enterprise/Scheduler.mqh.
// (2) [DATABASE] "DB: <caminho> | Connected: No" repetia o caminho que a linha
//     [DATABASE] DESATIVADA ja publica e o "No" lia-se como FALHA DE LIGACAO
//     quando a causa e o BUILD: sem a macro XAI_USE_SQLITE_DLL a base nunca e
//     aberta e nenhuma ligacao e tentada. Passa a "handle=aberto|fechado |
//     caminho_que_seria_usado=... | NAO ligada: base DESATIVADA POR BUILD ... -
//     nenhuma ligacao foi tentada"; no build com DLL distingue handle aberto de
//     fechado. Enterprise/DatabaseManager.mqh.
//
// SO TEXTO DE JOURNAL: nenhum limite, lote, SL, TP, spread, RR, confianca de IA ou
// regra de entrada foi alterado, e nenhuma guarda foi desligada.

// v1.2.291 (09/12/2026) - P1.3785: TRES LINHAS DO JOURNAL QUE AFIRMAVAM MAIS DO
// QUE MEDIAM, e uma quarta que afirmava gravacoes que nao verifica.
//
// (1) [NOTIFY] 'Push=ON' era m_push_enabled (input do EA, nasce true) e nao o estado
//     do canal no terminal; SendPush() sai antes de SendNotification quando
//     TERMINAL_NOTIFICATIONS_ENABLED=0. Passa a Push_ea=, push_terminal= e
//     push_efetivo=, e o Telegram= passa a Telegram_cfg= (mede config, nao entrega).
//     Enterprise/NotificationCenter.mqh.
// (2) [LEARN] resumo saia CORTADO a meio da palavra no 511.o caracter e nada o
//     dizia; passa por JournalFit() (500 + ' ... [CORTADO]'). AI/LearningHistory.mqh.
// (3) [COPILOT] 'ligado=SIM' era o input EnableCopilotHub e o poll sai sem token de
//     8+ caracteres; passa a 'input EnableCopilotHub=' com veredicto 'efetivo='.
//     XAU_AI_PRO.mq5.
// (4) [STOP] 'estado, resumo e relatorios gravados' sem verificar nada; passa a
//     'gravacao ... NAO verificada por esta linha'. XAU_AI_PRO.mq5.
//
// SO TEXTO DE JOURNAL: nenhum limite, lote, SL, TP, spread, RR, confianca de IA ou
// regra de entrada foi alterado, e nenhuma guarda foi desligada.
// v1.2.290 (09/12/2026) - P1.3784: DUAS LINHAS QUE AFIRMAVAM O QUE NAO TINHAM
// MEDIDO NO MOMENTO EM QUE FALAVAM.
//   (1) "[DATABASE] DESATIVADA | build sem sqlite3 (macro XAI_USE_SQLITE_DLL
//       nao definida) | nao e erro: EnableDatabase=false | ..." - a frase
//       AFIRMAVA um input que nunca leu. MEDIDO no journal de 09/12/2026,
//       conta demo 1302510369 (XMGlobal-MT5 6), build v1.2.289, 08:17:46: a
//       mesma frase saiu nos DOIS graficos (BTCUSD e ETHUSD) e os DOIS tinham
//       EnableDatabase=true nos inputs (list_open_charts). Ou seja: o operador
//       PEDIU a base de dados, o EA nao gravou nada, e a linha dizia-lhe que
//       ele nao a tinha pedido. Passa a LER o input e a distinguir
//       "true -> PEDIDA mas NAO suportada neste build: nada e gravado na base"
//       de "false -> base de dados nao pedida". Enterprise/DatabaseManager.mqh.
//   (2) "[DIAG] TODOS OS TESTES PASSARAM" - sem contagem, a frase tambem seria
//       verdadeira com ZERO checagens registadas, isto e nao informava nada.
//       Passa a "TODOS OS TESTES PASSARAM | checagens=N | falhas=0" (N lido de
//       ArraySize(g_diagnostics)). Monitoring/Diagnostics.mqh.
// SO TEXTO DE JOURNAL: nenhum limite, lote, SL, TP, spread, RR, confianca de IA
// ou regra de entrada foi alterado, e nenhuma guarda foi desligada.
// As SEIS fontes de identidade passam a 1.2.290 / 1.490.
// v1.2.289 (09/12/2026) - P1.3782: A MESMA LINHA DIZIA UM RISCO POR OPERACAO
// 13 VEZES MAIOR DO QUE O REAL. MEDIDO no journal de 09/12/2026, conta demo
// 1302510369 (XMGlobal-MT5 6), build v1.2.288, no arranque das duas instancias:
//   "[RISCO EM VIGOR] regra=PERCENTUAL 0.50% do saldo | risco por trade=54.70
//    USD (0.500% do saldo) | saldo=10939.45 | equity=... | teto absoluto=4.00
//    USD (RiskCapPerTradeUsd)"
// O 54.70 e RiscoPorTradeUsd(), a REGRA PERCENTUAL, mas o lote NAO e
// dimensionado por ele: Core/ExecutionEngine.mqh corta o lote por
// RiskCapPerTradeUsd() (LOT CAP REAL), 4.00 USD no BTCUSD e 5.50 no ETHUSD.
// O risco real e o MENOR dos dois e o journal publicava o MAIOR. Passa a
// "risco NOMINAL da regra=... | risco REAL por operacao <= ... (o menor dos
// dois)", alimentado por MathMin(risco, RiskCapPerTradeUsd()).
// SO TEXTO DE JOURNAL: nenhum limite, lote, SL, TP, spread, RR, confianca de
// IA ou regra de entrada foi alterado.
// As SEIS fontes de identidade passam a 1.2.289 / 1.489.
// v1.2.288 (09/12/2026) - P1.3781: A LINHA [RISCO EM VIGOR] PUBLICAVA DOIS
// TETOS SEM UNIDADE. MEDIDO no journal de 09/12/2026, conta demo 1302510369
// (XMGlobal-MT5 6), build v1.2.287, no arranque das instancias:
//   "[RISCO EM VIGOR] regra=PERCENTUAL 0.50% do saldo | risco por trade=54.70
//    USD (0.500% do saldo) | saldo=10939.45 | equity=... | teto por
//    operacao=10.00% do saldo | teto absoluto=4.00"
// O 4.00 e o valor de RiskCapPerTradeUsd(), isto e DOLARES, impresso sem moeda
// ao lado de uma percentagem: le-se como 4% do saldo ou como 4 pontos, e
// nenhuma dessas duas leituras e o que o EA usa. Passa a publicar
// "... teto por operacao=%.2f%% do saldo (MaxRiskPerTradePercentCap) |
//  teto absoluto=%.2f USD (RiskCapPerTradeUsd)", nomeando o input de origem de
// cada numero.
// SO TEXTO DE JOURNAL: nenhum limite, lote, SL, TP, spread, RR, confianca de
// IA ou regra de entrada foi alterado.
// As SEIS fontes de identidade passam a 1.2.288 / 1.488.
// NA MESMA VERSAO (v1.2.289, que carrega estas quatro correccoes) - P1.3783:
// QUATRO OUTRAS LINHAS DO JOURNAL QUE AFIRMAVAM MAIS DO QUE MEDIAM.
// MEDIDO no journal de 09/12/2026, conta demo 1302510369 (XMGlobal-MT5 6),
// BTCUSD/ETHUSD/SOLUSD M15, build v1.2.287:
//   (1) "[SCANNER] RESUMO | visitas=6294 | ... | ADX(sem/ok)=0/41852 |
//       SIG(sem/neutro)=0/6294" (BTCUSD 07:51:27) e "visitas=22 ...
//       ADX(sem/ok)=0/6" (SOLUSD 08:04:57). Ha mais leituras de ADX do que
//       visitas, portanto os numeros sao contagens de LEITURA da janela e o
//       rotulo ao lado de "visitas=" fazia-os passar por visitas. Passam a
//       "ADX_leituras(sem/ok)=" e "SIG_leituras(sem/neutro)=" com o sufixo
//       "(contagens de LEITURA na janela; NAO sao visitas)".
//       Core/MarketScanner.mqh.
//   (2) "[EVENT] LOCK ORFAO ROUBADO | criterio=idade ..." repetido a cada ~30 s
//       por instancia, sempre seguido de "[EVENT] DROP | lock perdido antes da
//       escrita". O medido e um CAS (GlobalVariableSetOnCondition) aceite sobre
//       um token parado >= EV_LOCK_TTL_SEC: prova que o dono NAO RENOVOU, nao
//       prova de roubo nem de intencao. Passa a
//       "LOCK ORFAO RECLAMADO | ... CAS aceite sobre token parado >= 5 s (o
//       dono nao renovou ...)", com throttle de 10 min (a primeira sai sempre)
//       e "reclamacoes_desde_arranque=". Monitoring/EventLock.mqh.
//   (3) "[LEARN] historico verificado | ... | deste_EA=0 | manuais=23 |
//       outros_EA=29" no BTCUSD (magic 2026003) e "... deste_EA=29 |
//       outros_EA=0" no ETHUSD (magic 2026001) no mesmo minuto: a atribuicao e
//       feita por magic==MagicNumber, ou seja pelo magic DESTA instancia, e o
//       rotulo nao o dizia. Passa a "deste_EA(magic desta instancia)=".
//       AI/LearningHistory.mqh.
//   (4) "[RESUMO] ... | trades=3 | acerto=sem fechados (0W/0L hist) | ...":
//       "trades" lia-se como operacoes fechadas, mas TradesToday e
//       incrementado em DEAL_ENTRY_IN (conta ENTRADAS) e vive no estado de
//       sessao, que e por CONTA e por DIA. MEDIDO 09/12/2026 08:22:37: o
//       BTCUSD publicou "trades=5" ao lado de "acerto=sem fechados". Passa
//       a "entradas_hoje(conta)=%d". NA MESMA LINHA, os inputs
//       LadderArmUsd/LadderLockUsd/LadderLockTriggerUsd/LadderTpUsd ("| inputs:
//       arma 0.30 / trava 0.10 em 0.20 / piso 0.60 USD") deixam de ser
//       publicados quando GrowthStopGoverned() e verdadeiro, porque nessa faixa
//       NAO governam a escada - quem manda sao GrowthTierArmUsd() e
//       GrowthTierLockUsd() -, e era tambem esse bloco que empurrava a linha do
//       SOLUSD para o corte silencioso dos 511 caracteres.
//       Monitoring/OperatorBrief.mqh.
// SO TEXTO DE JOURNAL: nenhum limite, lote, SL, TP, spread, RR, confianca de IA
// ou regra de entrada foi alterado, e nenhuma guarda foi desligada.
// As SEIS fontes de identidade passam a 1.2.289 / 1.489 - o P1.3782 (risco
// NOMINAL vs risco REAL do [RISCO EM VIGOR]) e o P1.3783 seguem na mesma versao.
// v1.2.287 (09/12/2026) - P1.3780: A LINHA DO [ADV AI] PASSOU A IMPRIMIR LIXO.
// MEDIDO no journal do BTCUSD em 09/12/2026, conta demo 1302510369
// (XMGlobal-MT5 6), build v1.2.286, as 07:02:30, 07:17:13, 07:18:13 e 07:21:18:
//   "[ADV AI] Score 66.89 | minimo consultivo(NAO veta) 0.00 | Symbol (missed
//    string parameter)"
// Regressao do P1.3773: o PrintFormat ficou com QUATRO slots
// ("Score %.2f | %s %.2f | Symbol %s") e recebia TRES argumentos (score,
// rotulo, symbol). O "0.00" era o slot do piso alimentado pelo valor errado e
// o %s final ficou sem argumento. Passa a "Score %.2f | %s | Symbol %s", com o
// valor do piso DENTRO do rotulo: "piso(VETO)=<MinAIConfidence>" quando
// AIGateRequired() veta; "piso da AUTORIDADE(nao veta aqui)=<PisoAutoridadeIA()>"
// quando nao veta (o 35.00 do ai_floor.txt, que veta o caminho da autoridade).
// SO TEXTO DE JOURNAL: nenhum limiar, comparacao, lote, SL, TP, spread ou regra
// de entrada mudou.
// NA MESMA VERSAO, O CORTE DO JOURNAL DEIXA DE SER SILENCIOSO. MEDIDO nas
// mesmas horas: as linhas [STATUS] e [HEALTH] terminam EXACTAMENTE no 511.o
// caracter, a meio da palavra ("... Last Quality: 0.0 (0.00 pips sli",
// "... | AuditLog | DecisionLo"), em tres variantes diferentes com o mesmo
// comprimento, e nenhuma delas dizia que estava cortada. O limite nao e 512 e
// nao e so do [RESUMO]. CORRECAO em JournalFit(): corta em JOURNAL_LINE_MAX=500
// e ACRESCENTA " ... [CORTADO]", aplicado as duas impressoes que passam por
// JournalOneLine ([STATUS] e [HEALTH]), para a linha dizer que o fim foi
// cortado em vez de o esconder.
// As SEIS fontes de identidade passam a 1.2.287 / 1.487.
//
// v1.2.286 (09/12/2026) - P1.3779: O RETRATO DA ESCADA DIZIA UM STOP GARANTIDO
// QUE NAO EXISTIA, E DIZIA-O COM OS DEGRAUS ERRADOS.
// MEDIDO em 08/12/2026 na conta demo 1302510369 (XMGlobal-MT5 6), SOLUSD M15,
// magic 2026001, build v1.2.285, as 23:20:59 e 23:30:28:
//   "[RESUMO] #2009411899 ETHUSD SELL 0.18 | flutuante +0.30 USD | TRAVADO:
//    0.10 USD garantidos | stop=sem stop | alvo=10.81 USD (TP)"
// TRES FALSIDADES NUMA SO LINHA:
//   (a) "TRAVADO: ... garantidos" impresso ao lado de "stop=sem stop". Nao
//       havia stop nenhum na posicao, portanto nada estava garantido.
//   (b) os 0.10 USD eram os inputs LadderLockUsd/LadderLockTriggerUsd, mas a
//       banca e GRANDE e nesse degrau os numeros sao GrowthTierArmUsd()=5.00
//       (arma) e GrowthTierLockUsd()=0.50 (garante) - os inputs legados nao
//       governam nada quando GrowthStopGoverned() e verdadeiro.
//   (c) o gatilho publicado nao era o gatilho real: com GrowthLockProfitActive()
//       o CheckMoneyLadder arma em MIN(degrau, GrowthLockProfitTriggerUsd)=2.00,
//       e a linha master do MESMO ciclo ja dizia "arma em 2.00" - duas linhas
//       do mesmo segundo a anunciar gatilhos diferentes para a mesma escada.
// CORRECAO em Monitoring/OperatorBrief.mqh, so texto e so leitura de estado: os
// degraus passam a ser os MESMOS que CheckMoneyLadder usa (trigEfetivo e
// lockEfetivo espelham GrowthStopGoverned()/GrowthTierArmUsd()/GrowthTierLockUsd(),
// depois o MIN com GrowthLockProfitTriggerUsd quando a trava de lucro esta
// activa, e GrowthLockProfitGuaranteeUsd como garantia), e o veredicto passa a
// depender de POSITION_SL: "stop garantido: X USD acima da entrada" quando ha
// stop na posicao, "trava pedida aos X USD mas o stop NAO esta na posicao"
// quando o gatilho foi atingido sem stop, e "escada por armar: aguarda X USD
// (garante Y USD)" antes disso.
// NA MESMA VERSAO, DUAS OUTRAS AFIRMACOES DA MESMA FAMILIA:
//   (d) "master=SIM (guarda OFF)" foi impresso por TODAS as instancias no mesmo
//       minuto (23:20:58, 23:20:59, 23:21), porque com
//       EnablePipelineMasterGuard=false o PipelineIsMaster() devolve true a todas
//       e o PipelineMasterChart() devolve 0: nao ha eleicao nenhuma. Passa a
//       "master=N/A (guarda OFF: nenhuma eleicao)".
//   (e) "dia fechado: +0.52 de 100.00 USD (1% da meta diaria)" apareceu no
//       ETH/SOL (magic 2026001) e "+0.00" no BTC (magic 2026003) no mesmo
//       minuto: LucroRealizadoHojeUSD() filtra DEAL_MAGIC e
//       DailyTargetEffectiveUsd() le o saldo da CONTA - dois escopos na mesma
//       frase. Passa a "(X% da meta da conta) [magic N]" e, quando o
//       simbolo do grafico difere do simbolo da posicao, acrescenta
//       " | config desta instancia=<simbolo>", porque o mesmo magic e gerido
//       por TODAS as instancias que o usam, cada uma com a SUA configuracao.
// SO TEXTO DE JOURNAL: nenhum input de risco por operacao, lote, SL, TP,
// spread, RR, confianca de IA ou regra de entrada foi alterado, e nenhuma
// guarda foi desligada.
// As SEIS fontes de identidade passam a 1.2.286 / 1.486.
// FECHO MEDIDO NA MESMA NOITE: O JOURNAL DO EXPERT CORTA A MENSAGEM EM 512
// CARACTERES. MEDIDO em 08/12/2026 23:48, no primeiro [RESUMO] do build
// v1.2.286: a linha master saiu cortada a meio, em "... / piso 0.6", porque
// o texto novo (master=N/A com a explicacao da guarda e o escopo da meta com
// o magic) empurrou a linha de 505 para mais de 512 caracteres. Como a linha
// ja era a mais longa do [RESUMO], encurtou-se o que era redundante:
//   - o rotulo do master passa a "nenhuma eleicao" (diz o facto medido e nao
//     repete a frase inteira);
//   - o escopo passa a "meta da conta" (a palavra diaria ja esta na linha);
//   - a trava de lucro deixa de repetir "garante 0.50 USD ACIMA da entrada",
//     porque o bloco do degrau ja imprime os mesmos dois numeros;
//   - o parentetico do piso passa a "(fecho = MAX(piso, TP))".
// Nenhuma informacao foi perdida: sai texto repetido, fica tudo o que e medido.

// v1.2.285 (09/12/2026) - P1.3772 a P1.3778: SETE LINHAS DO JOURNAL QUE
// AFIRMAVAM MAIS DO QUE MEDIAM.
// MEDIDO em 08 e 09/12/2026 na conta demo 1302510369 (XMGlobal-MT5 6),
// BTCUSD e ETHUSD M15, build v1.2.284:
//   (1) P1.3772 Core/GateState.mqh - "[GATE] latch restaurado | BTCUSD |
//       vela=1970.01.01 00:00 | idade=0s | claim=livre | ultimo=sem registo"
//       as 22:50:07. TimeToString(0) nao e uma vela e "idade=0s" ao lado de
//       uma vela de 1970 le-se como guarda fresca quando a guarda nunca foi
//       gravada. Passa a "vela=sem registo (nunca gravada)" e "idade=-".
//   (2) P1.3773 AI/AIEngine.mqh - "[ADV AI] Score 66.00 | Min 30.00 | Symbol
//       BTCUSD". O "Min" (MinAIConfidence) so veta quando AIGateRequired() e
//       verdadeiro, e nesta conta (EnableAutonomousMode=true) nao veta, tanto
//       que a entrada seguiu com SCORE=39.30 e [VALIDATION] APPROVED no mesmo
//       ciclo. Passa a "piso(VETO)" ou "minimo consultivo(NAO veta)".
//   (3) P1.3774 Monitoring/ProductionChecklist.mqh - "[CHECKLIST] 16/17
//       passed | falhas: Scanner(opcional) | READY=SIM". m_all_passed so
//       reprova item CRITICO, logo READY=SIM significa apenas "sem falha
//       critica". Passa a "READY(sem falha critica)=" com o numero de itens
//       OPCIONAIS reprovados escrito ao lado.
//   (4) P1.3775 Core/MarketScanner.mqh - "[SCANNER] BLOCK | ExecFail |
//       Signal=1" repetido 1946 vezes. "ExecFail" sugere falha no broker mas
//       a ordem NUNCA foi enviada: foi o ManualGuard a recusar antes do
//       OrderSend (9 linhas [POSITION GUARD] de 20:51 a 21:32). O balde
//       mantem-se para nao quebrar greps e o texto passa a nomear o motivo e
//       a avisar que a ordem pode nao ter chegado ao broker.
//   (5) P1.3776 Monitoring/OperatorBrief.mqh - "[RESUMO] ... | escada OFF
//       (break-even em R) | stop=sem stop" na posicao #2009411899. O
//       parentesis prometia uma gestao que nao existe, porque BTCUSD e ETHUSD
//       estao anexados com EnableMoneyLadder=false E EnableBreakEven=false.
//       Passa a depender de EnableBreakEven.
//   (6) P1.3777 AI/LearningHistory.mqh - "[LEARN] resumo | ... MELHOR_HORA=
//       1h(100%) ... PIOR_HORA=...". A hora vem de LearningServerHour(), isto
//       e do create_time dos deals, que e hora de SERVIDOR (servidor = local
//       + 5h), e a linha nao o dizia. Passa a "[hora SERVIDOR]" (confirmado
//       que nao e amostra de n=1: HourWinRate exige total >=
//       LearningHourMinTrades=4).
//   (7) P1.3778 Enterprise/SafetyManager.mqh - "[SAFETY] SafetyManager
//       initialized | DailyLoss=... | DailyDD=...% | MaxTrades=200 |
//       MinMargin=..." anunciava tres freios diarios que, neste simbolo, estao
//       DESLIGADOS por EnableCryptoNoDailyBrake + CryptoSymbolsList. Passa a
//       acrescentar " | ATENCAO: simbolo cripto - DailyLoss/DailyDD/MaxTrades
//       NAO se aplicam (EnableCryptoNoDailyBrake)" quando
//       CryptoDailyBrakeOff(_Symbol) e verdadeiro, e nada quando nao e.
// SO TEXTO DE JOURNAL: nenhum input de risco por operacao, lote, SL, TP,
// spread, RR, confianca de IA ou regra de entrada foi alterado, e nenhuma
// guarda foi desligada.
// As SEIS fontes de identidade passam a 1.2.285 / 1.485.
// v1.2.284 (08/12/2026) - P1.3771: TRES LINHAS DO JOURNAL QUE AFIRMAVAM MAIS DO
// QUE MEDIAM.
// MEDIDO em 08/12/2026 na conta demo 1302510369 (XMGlobal-MT5 6), BTCUSD e
// ETHUSD M15, build v1.2.283:
//   (1) "[RESUMO] ... | trades=3 | acerto=0.0% (0W/0L hist)" as 22:18:58 no
//       BTCUSD. OperatorBriefWinRate devolve pct=0.0 quando fechados==0, logo
//       a linha publicava "0% de acerto" sem amostra nenhuma. Passa a
//       "sem fechados (0W/0L hist)" quando nao ha nenhum trade fechado.
//   (2) "[FUNIL] AllowTrade=0 | (sem bloqueio AllowTrade)" as 22:33:27 no
//       BTCUSD. O rotulo lia-se como "permissao desligada" e a MESMA linha
//       dizia que nao havia bloqueio. O numero e g_scanQtd[SCAN_ALLOW_TRADE],
//       uma contagem de BLOQUEIOS feitos por esse portao. Passa a
//       "bloqueios_AllowTrade=" com o parentetico "(nenhum bloqueio por
//       AllowTrade)".
//   (3) "[SESSION] estado salvo | conta=1302510369 | dia=2026.12.09 |
//       trades=3 | W=0 | L=4" as 21:18 e 22:19. "dia" era
//       TimeToString(TimeCurrent()) em hora de SERVIDOR (servidor = local +
//       5h), logo o journal anunciava um dia que ainda nao tinha comecado na
//       maquina do dono; e "W"/"L" eram consecWins/consecLosses, isto e
//       streaks, ao lado de "trades=" dizendo "4 perdas em 3 trades", que e
//       impossivel. Passam a "dia_servidor=", "segW=" e "segL=".
// SO TEXTO DE JOURNAL: nenhum input de risco por operacao, lote, SL, TP,
// spread, RR, confianca de IA ou regra de entrada foi alterado.
// As SEIS fontes de identidade passam a 1.2.284 / 1.484.
// v1.2.283 (08/12/2026) - P1.3770: A PARCIAL PASSA A SER UMA VEZ POR POSICAO.
// MEDIDO por leitura do codigo em 08/12/2026 em Core/PositionManager.mqh:
// ManagePositions() chama PartialClose() a CADA tick e a funcao nao guardava
// estado, por isso a v1.2.282 - que ja tinha tirado o fecho a 1xATR CONTRA a
// posicao - ainda deixava a posicao descer em cascata: com o lote 0.10 do ETH
// cada passagem fechava 30% ou o volume_min e a posicao ia de 0.10 para 0.07,
// 0.05, 0.03 e 0.02 em poucos ticks, ficando sem lote para o alvo de 6.00 USD
// que e o objectivo do degrau GRANDE.
// CORRECAO, dois sitios no mesmo ficheiro e nenhum limiar de risco: um registo
// por ticket (g_partialDoneTickets, 64 posicoes, anel que descarta o mais
// antigo) e consultado no inicio de PartialClose e so e gravado quando
// trade.PositionClosePartial devolve true, de modo que cada posicao tem
// exactamente uma parcial durante a vida do processo.
// Nenhum input de risco por operacao, lote, SL, TP, spread, RR, confianca de
// IA ou regra de entrada foi alterado.
// As SEIS fontes de identidade passam a 1.2.283 / 1.483.
// v1.2.282 (08/12/2026) - P1.3769: A PARCIAL SO EXISTE NO LUCRO E NUNCA FECHA
// A POSICAO TODA.
// MEDIDO em 08/12/2026, conta demo 1302510369, ETHUSD M15, magic 2026001,
// build v1.2.281: 1 vitoria em 16 operacoes porque a parcial de 30% fechava
// 100% da posicao a 1xATR CONTRA a entrada. Provas: #2009193820 SELL 0.03
// @1419.53 fechou 15:00:02 em 1428.72/1428.82 (deals 1093120003/1093120010,
// -0.18/-0.09) e #2009237054 SELL 0.03 @1434.46 fechou 15:08:01 em
// 1444.68/1444.83 (deals 1093126602/1093126606, -0.20/-0.10). O journal nao
// tem [SEM STOP] VIGIA FECHOU nem [SAIDA RAPIDA] nesses instantes: quem
// fechou foi Core/PositionManager.mqh PartialClose().
// CORRECAO, tres sitios no mesmo ficheiro: (1) distanciaAssinada passa a ser
// assinada e a parcial sai cedo quando for menor que o gatilho, logo so
// existe no lucro; (2) o volume a fechar passa a ser limitado por
// maxPartial = volume - volume_min antes do floor para o step, com retorno
// imediato quando maxPartial <= 0; (3) o piso MathMax(minLot,...) foi
// removido, porque era ele que elevava 30% a 100% nos lotes pequenos.
// Efeito: 0.10 fecha 0.03 e deixa 0.07; 0.03 fecha 0.01 e deixa 0.02; 0.01
// (volume igual ao minimo, caso do BTCUSD) nao tem parcial nenhuma e o TP em
// dinheiro manda sozinho. Nenhum input de risco, lote, SL, TP, spread, RR,
// confianca de IA ou regra de entrada foi alterado.
// As SEIS fontes de identidade passam a 1.2.282 / 1.482.
// v1.2.281 (07/12/2026) - P1.3768: A TRAVA DE LUCRO A 2.00 PASSA A MANDAR NO
// ALVO MESMO ACIMA DO TECTO MaxTargetPoints.
// MEDIDO em 07/12/2026, conta real 391773676, BTCUSD H1, build v1.2.280: o
// piso de 4.00 USD criado pelo P1.3766 (40000 pts em 0.010 lote) era
// calculado em Core/ExecutionEngine.mqh e depois descartado, porque a
// condicao de subida exigia ptsPiso <= MaxTargetPoints=30000. O clamp de cima
// corre antes, o TP ficava no valor do cenario (20000 pts = 2.00 USD, o
// proprio gatilho da trava) e o servidor fechava ao preco do TP antes de a
// escada reescrever o alvo; nos tres trades do dia os TP nasceram a 1.01,
// 2.07 e 2.035 USD.
// CORRECAO, um sinal e um sitio: quando o alvo em dinheiro do degrau E a
// extensao declarada da trava (GrowthLockProfitExtendUsd) e a trava esta
// activa, esse piso deixa de ser limitado por MaxTargetPoints e a linha
// [COST] TP ELEVADO passa a publicar "ACIMA DO TECTO". O tecto continua a
// mandar no TP de cenario, no piso de custo, no alvo adaptativo e no clamp.
// A sequencia do dono fica garantida por construcao: a ordem nasce SEM stop,
// o alvo nasce em 4.00 USD, aos 2.00 USD de lucro a escada trava o stop
// ACIMA da entrada com GrowthLockProfitGuaranteeUsd (0.50 USD) garantidos, e
// o TP de 4.00 nunca e alcancado antes desse gatilho. Nenhum input de risco
// por operacao, lote, SL, spread, RR, confianca de IA ou regra de entrada foi
// alterado. As SEIS fontes de identidade passam a 1.2.281 / 1.481.
// v1.2.280 (07/12/2026) - P1.3766: O ALVO DA ENTRADA NASCE EM 4.00 USD QUANDO
// A TRAVA DE LUCRO A 2.00 ESTA ACTIVA, PARA A SEQUENCIA PEDIDA PELO DONO
// ("ao tocar +2.00 o alvo sobe para 4.00 e o SL entra a +0.50 acima da
// entrada") NAO SER PERDIDA POR UM TP DO SERVIDOR MAIS CURTO.
// MEDIDO em 07/12/2026 nos tres trades do EA (conta real 391773676): os TP
// nasceram a 1.01, 2.07 e 2.035 USD (#270636199, #270632195 e #270638982).
// Com TP em 1.01 USD o lucro nunca chega aos 2.00 e a trava nunca arma; com
// TP em 2.035 USD o servidor fecha ao preco do TP antes de a escada reescrever
// o alvo. CORRECCAO, um piso e um sitio: Management/GrowthPolicy.mqh
// GrowthViableTargetUsd passa a devolver MAX(alvo do degrau, minimo viavel,
// GrowthLockProfitExtendUsd) quando GrowthLockProfitEnabled esta ligado e
// GrowthLockProfitTriggerUsd maior que zero; essa funcao e a fonte UNICA do
// TP (Core/ExecutionEngine.mqh:395 e :1130) e do piso da escada
// (Management/MoneyLadder.mqh:343). A ordem continua a nascer SEM stop; antes
// dos 2.00 USD a exposicao e o stop out da conta. Aos 2.00 USD de lucro a
// escada trava o stop acima da entrada com GrowthLockProfitGuaranteeUsd
// (0.50 USD) garantidos e o alvo de 4.00 USD passa a ser alcancavel.
// Nenhum input de risco por operacao, lote, SL, spread, RR ou regra de
// entrada foi alterado: muda o ALVO de saida, que passa a ser o pedido.
// As SEIS fontes de identidade passam a 1.2.280 / 1.480.

// v1.2.279 (07/12/2026) - P1.3762: O VIGIA SEM STOP CORTA A 1.0 R DECLARADO,
// E NAO A 1.5 R. MEDIDO no #270638982 (BTCUSD, conta real 391773676,
// 07/12/2026): a entrada publicou risco de referencia 12000 pts (1.20 USD ao
// lote minimo 0.01) e o vigia sem stop fechou a posicao a 26840 pts
// (2.68 USD), ou seja 2.23x o risco que o proprio motor de risco anunciou.
// A regra do dono e um corte por operacao, nao um multiplo do ATR.
// CORRECAO em Core/PositionManager.mqh, dentro de CheckStoplessEmergency e
// ANTES do bloco do congelamento da v1.2.277: com EnableStoplessEntry ligado
// a distancia de emergencia passa a ser dividida por
// RealGuardStoplessEmergencyRMult(), porque StoplessEmergencyDistance ja vale
// UM R vezes esse multiplicador - dividir devolve exactamente o 1.0 R que o
// motor de risco publicou na entrada, sem inventar um segundo R. O tecto em
// USD (StoplessRiskCapPoints) continua a apertar por cima e a distancia
// congelada na abertura da posicao (StoplessFrozenLimit, v1.2.277) continua a
// ser a que manda, para o limite nao crescer com o ATR depois da entrada.
// Nenhum alvo, lote, spread, RR, confianca de IA, regra de entrada ou de saida
// foi alterado: muda apenas onde o corte sem stop dispara, e dispara mais
// cedo. AVISO REGISTADO: com StoplessEmergencyPoints=-1 (valor em vigor no
// grafico) o vigia continua DESLIGADO por decisao expressa da v1.2.278, logo
// esta correcao so passa a morder no dia em que o vigia for religado.
// As SEIS fontes de identidade passam a 1.2.279 / 1.479.
// v1.2.278 (07/12/2026) - P1.3761: O KILL SWITCH AUTOMATICO DEIXA DE MENTIR
// AO OPERADOR. MEDIDO em 07/12/2026 (Q-226/P1.3758): o EA armou-se sozinho
// cinco vezes por DRAWDOWN ALTO e escreveu sempre "entradas BLOQUEADAS
// (apagar o ficheiro para rearmar)" - mas a via automatica vivia SO em
// memoria e NUNCA escreveu XAU_AI_PRO\KILL_SWITCH.flag. A instrucao era
// impossivel de cumprir: apagar um ficheiro que nao existe nao rearma nada,
// e a unica saida era reiniciar o EA (F7). Pior: ao reiniciar, o motivo do
// bloqueio desaparecia sem rasto em disco.
// CORRECAO em Core/KillSwitch.mqh, sem mudar a decisao de bloquear:
//   1) ArmarAutomatico escreve um RELATORIO proprio,
//      MQL5\Files\XAU_AI_PRO\KILL_SWITCH.auto.txt, com motivo, hora local e
//      efeito. O relatorio NAO e o interruptor e NAO arma nada: o lockout
//      persistente escrito por automatismo continua recusado (ver cabecalho),
//      porque um bug no gatilho pararia o sistema sem ninguem perceber por que.
//   2) O aviso periodico passa a dizer a verdade conforme a origem: MANUAL
//      mantem "apagar o ficheiro para rearmar"; AUTOMATICO diz "so reiniciar
//      o EA rearma" e nomeia o relatorio.
//   3) O OnInit publica o relatorio da sessao anterior, para o motivo do
//      bloqueio nao morrer no reinicio.
// Nenhum gatilho, limite, lote, alvo, stop, spread, preco ou parametro de
// risco foi alterado: o interruptor continua a bloquear exactamente quando
// bloqueava, e continua a exigir reinicio para rearmar a via automatica.
// v1.2.277 (07/12/2026) - P1.3762: O VIGIA SEM STOP DEIXA DE ALARGAR O RISCO.
// MEDIDO no #270638982 (BTCUSD, conta real 391773676, build v1.2.276): a
// entrada das 17:08:59 saiu com "risco de referencia=12000 pts" (= 1.20 USD
// ao lote 0.01) e RR publicado 1.67; as 17:16:52 o vigia fechou a MESMA
// posicao com perda 26840 pts (= 2.68 USD), porque recalculou o ATR no tick
// do corte, ja com a volatilidade 46% maior. O risco que o EA anunciava nao
// era o risco que o EA cortava: o RR publicado era ficcao (real ~0.76) e o
// orcamento do dia estourou (64.82%/15.00%) num unico corte.
// O limite passa a ficar FIXADO na primeira observacao da posicao sem stop
// -- o instante da abertura, portanto a MESMA R que o motor de risco
// publicou. Vale por posicao, nunca sobe ao vivo dentro da mesma. O tecto
// em USD (StoplessRiskCapPoints) continua a apertar por cima, ao vivo.
// Nenhum lote, alvo, regra de entrada ou de saida, RR, spread, preco ou
// input de risco foi alterado.
// v1.2.276 (07/12/2026) - P1.3760: O PISO DA IA DEIXA DE PRECISAR DE F7.
//
// PEDIDO DO DONO as 16:34 de 07/12/2026: "eu quero tudo automatico".
// O bloqueio vivo na altura era [AI] AUTORIDADE RECUSADA com score=42.90
// contra piso=70.00: o EA estava autorizado, permitido e livre e mesmo assim
// parado, porque AIAuthorityMinScore so mudava com F7 no grafico - e o
// re-attach repoe os 272 inputs guardados, com risco de zero silencioso num
// input de risco em conta real.
//
// O QUE MUDA: AI/AIEngine.mqh ganha PisoAutoridadeIA(), que le
// <Files>\XAU_AI_PRO\ai_floor.txt com cache de 5 s e devolve esse valor no
// lugar do input. O ficheiro aceita "40.0" ou "AIAuthorityMinScore=40.0";
// ausente, ilegivel ou fora de 0..100 vale o input, como antes. A linha
// [AI] PISO publica o valor efectivo sempre que ele muda, para a afinacao
// ficar auditavel no journal.
//
// NENHUMA GUARDA E DESLIGADA e nenhum parametro de risco muda: MTF,
// tendencia, spread, custo, noticias, RequireStopLoss, o veto do validador,
// lote, stop, alvo, RR, RiskPercent, MaxDailyLossPercent, MaxDrawdownPercent
// e AIHasSignalAuthority ficam iguais. O que muda e QUEM fornece o piso.
// Identidade: as SEIS fontes passam a 1.2.276 / 1.476.
//
// AVISO AO OPERADOR: compilar recarrega o EA no grafico com os inputs que ja
// estao la (nao ha re-attach nem reconstrucao de parametros). O ficheiro
// ai_floor.txt, esse, vale a quente em 5 s, sem reiniciar nada.
// v1.2.275 (07/12/2026) - P1.3759: A LINHA DA AUTORIDADE DA IA PASSA A DIZER A VERDADE.
//
// MEDIDO em 07/12/2026 as 16:19:12, conta real 391773676, BTCUSD H1, build
// v1.2.274, no primeiro ciclo depois do reinicio que desarmou o kill switch:
//   [AI] AUTORIDADE RECUSADA | BTCUSD | ai=1 | score=42.90 | piso=70.00
//     | mtf=A FAVOR | motivo=MTF contra a IA | decisao=SEM SINAL
// A MTF estava A FAVOR e o score estava 27.10 pontos ABAIXO do piso, mas a
// linha culpou exactamente a guarda que aprovou e escondeu a que recusou. A
// causa e uma inversao no texto: iaNoPiso vale (AI_Score >= AIAuthorityMinScore),
// portanto quando e TRUE o score passou e o motivo so pode ser a MTF; quando e
// FALSE o motivo e o score. O par estava trocado desde a v1.2.271.
//
// O QUE MUDA: SO A FRASE. A decisao ja era tomada por iaNoPiso && iaNaMTF e
// continua igual; AIHasSignalAuthority, AIAuthorityMinScore, MinAIConfidence,
// EnableMTFConfirmation, o veto do validador, o fallback tecnico, o lote, o
// stop, o alvo, o spread, o RR e todos os parametros de risco ficam iguais.
// A classe do erro e a mesma do v1.2.272 (2): observabilidade que mente custa
// mais do que a ausencia de log, porque manda o operador consertar o que esta
// certo. Identidade: as SEIS fontes passam a 1.2.275 / 1.475.
// v1.2.274 (07/12/2026) - P1.3754: A ZONA MORTA 45..55 DO RSI DEIXA DE MATAR O SINAL.
//
// MEDIDO em 07/12/2026, conta real 391773676, BTCUSD H1, build v1.2.273:
//   [SCANNER] RESUMO | visitas=3679 | sinais=0 | trades=0 | NoSignal=3679
//   [AI] AUTORIDADE RECUSADA | BTCUSD | ai=-1 | score=40.80 | piso=70.00
//     | mtf=CONTRA | motivo=MTF contra a IA | decisao=SEM SINAL
// Nenhum motor produzia sinal: o tecnico ficava em zona morta e a IA abaixo
// do piso. Correcao ESCOLHIDA PELO DONO (opcao b): patch da regra tecnica na
// copia canonica, sem tocar em AIAuthorityMinScore.
//
// A REGRA DE PULLBACK FICA INTACTA. Em Core/SignalCore.mqh acrescenta-se um
// SEGUNDO gatilho, de CONTINUACAO DE TENDENCIA, que so e avaliado quando o
// primeiro nao deu sinal: a direccao vem da tendencia (EMA50 vs EMA200) e o
// gatilho vem da viragem do RSI em torno do MEIO da banda configurada
// (rsiMeio = (RSIPullbackBuy+RSIPullbackSell)*0.5 = 50.0 nesta conta).
// Continua a exigir tendencia a favor E RSI a virar, em lados opostos, e a
// confirmacao M15 (v1.2.244) continua a ser exigida para as duas regras.
//
// NENHUM parametro de risco muda: RSIPullbackBuy/Sell continuam 45/55,
// RiskPercent, MicroAccountRiskCapUsd, MaxDailyLossPercent, MaxDrawdownPercent,
// spread, RR, lote, alvo, stop, AIAuthorityMinScore e o veto do validador
// ficam iguais. O que muda e apenas QUANTAS configuracoes de mercado produzem
// sinal. Identidade: as SEIS fontes passam a 1.2.274 / 1.474 (comentario e
// #property version, version e description do .mqproj,
// Enterprise/VersionManager.mqh e Monitoring/EventEmitter.mqh).
//
// AVISO AO OPERADOR: compilar NAO reanexa. O .ex5 novo so governa o grafico
// depois de o EA ser reanexado, e o re-attach repoe os inputs guardados no
// grafico. Verificar o risco por operacao antes de reanexar.

// v1.2.273 (07/12/2026) - P1.3743: AS GUARDAS DE ENTRADA SOBREVIVEM A RECARGA.
//
// MEDIDO em 07/12/2026 (Q-213 e Q-214): o latch por vela, a porta de abertura
// atomica e o intervalo minimo por simbolo viviam SO em GlobalVariable e
// morriam com a instancia. A frota recarregou 23 vezes num dia (P1.3746); na
// primeira dessas janelas sairam tres ordens reais BUY 0.05 na MESMA vela M5
// de SOLUSD em 101 s (-0,71 USD), com [STOP] motivo=1 e [START] entre a
// primeira e a segunda.
// Passa a gravar e a restaurar esse estado em
// Common\Files\XAU_AI_PRO\gate_<simbolo>_<login>.bin (Core/GateState.mqh) e a
// usar uma vela de latch com timeframe proprio (input LatchTF=PERIOD_M5),
// igual em todos os graficos da frota.
// Nenhum limite, lote, alvo, stop, spread, preco, RR, confianca da IA, regra
// de entrada/saida ou parametro de risco foi alterado.
//
//
// v1.2.268 (07/12/2026) - O VIGIA SEM STOP PASSA A TER DONO (P1.3737).
// v1.2.272 (07/12/2026) - AUDITORIA DO PATCH v1.2.271 (decisao do dono).
//
// O diff do v1.2.271 contra o commit 240a013 mostrou DUAS coisas que o
// proprio changelog nao declarava. Ambas fecham aqui.
//
// (1) AFROUXAMENTO NAO DECLARADO. No ramo da IA SEM autoridade, o v1.2.271
// trocou "AI_Score>75" por "AI_Score>=AIAuthorityMinScore", o que baixou a
// fasquia de > 75 para >= 70 (AIAuthorityMinScore=70.0 nesta conta) e passou
// a aceitar o proprio 75.0, antes recusado. O argumento escrito era "o numero
// passa a ter um dono so", mas o piso que governa o ramo COM autoridade nao
// e a barra historica do ramo SEM autoridade. Reposto o rigor original:
// AI_Score>75, comentado em AI/AIEngine.mqh. Fica INERTE enquanto
// AIHasSignalAuthority=true (e o caso do grafico em vigor) e so contaria no
// dia em que a autoridade fosse desligada - que e exactamente quando o
// afrouxamento ia decidir.
//
// (2) LINHA QUE MENTIA SOBRE A DECISAO. "[AI] AUTORIDADE RECUSADA | ...
// | decisao=TECNICO" saia mesmo quando o tecnico tambem nao tinha sinal e a
// funcao devolvia 0. A decisao passa a ser tomada uma vez (techServe), a
// linha publica "decisao=TECNICO" ou "decisao=SEM SINAL" conforme o que vai
// ser devolvido, e o mesmo booleano evita chamar MTFApproved duas vezes.
//
// NENHUMA guarda muda: EnableMTFConfirmation, AIHasSignalAuthority,
// AIAuthorityMinScore, MinAIConfidence, spread, RR, lote, alvo, stop e o veto
// do validador ficam iguais. Identidade: as SEIS fontes passam a 1.2.272 /
// 1.472 (comentario e #property version, version e description do .mqproj,
// Enterprise/VersionManager.mqh e Monitoring/EventEmitter.mqh).
//// v1.2.271 (07/12/2026) - A AUTORIDADE DA IA DEIXA DE SALTAR O PROPRIO
// PISO E A MTF (coerencia IA x MTF, a mesma classe do P1.3675).
//
// MEDIDO em 07/12/2026, conta real 391773676, BTCUSD H1, build v1.2.270:
//   [AI] PYTHON | BTCUSD | SELL | PRICE=47656.25 | SELL=39.62%
//   [FUNIL] AllowTrade=75 | VAL_MTF=75
//   [VALIDATION] BLOCK | MTF | BTCUSD   (100% dos sinais)
// O tecnico ja tinha desistido do SELL (ConfirmSellMTF exige EMA20<EMA50
// na H1 e a EMA20 estava ACIMA), mas GetCombinedSignal devolvia o SELL da
// IA porque o ramo AIHasSignalAuthority fazia "if(ai!=0) return ai;" sem
// olhar a AIAuthorityMinScore nem a EnableMTFConfirmation. Resultado: 100%
// dos sinais nasciam para morrer no validador, com score 39.62 contra um
// piso de 75.00.
//
// Correcao: a IA continua a decidir QUANDO passa as duas guardas; se nao
// passa, a decisao desce ao TECNICO, que ja nasce filtrado pela MTF na
// origem (v1.2.244/P1.3675) e volta a ser julgado pelo validador. O literal
// 75 que restava no ramo sem autoridade passa a ler AIAuthorityMinScore,
// para o numero ter um dono so.
//
// NENHUMA GUARDA FOI DESLIGADA: EnableMTFConfirmation, AIHasSignalAuthority,
// AIAuthorityMinScore, MinAIConfidence, spread, RR, lote, alvo, stop e o
// veto do validador ficam iguais. Identidade: as SEIS fontes passam a
// 1.2.271 / 1.471 - o #property version e o "version" do .mqproj estavam
// em 1.469 (= v1.2.269), uma versao atras, e ficam alinhados.
//

// v1.2.270 (07/12/2026) - OPERAR SO BTCUSD (decisao do dono).
//
// Input nova TradeSymbolAllowlist (Core/Config.mqh, default "BTCUSD") e
// guarda no inicio de ExecuteTrade: nenhum simbolo fora da lista recebe
// ordem, venha o pedido do scan interno, do CopilotHub (BUY/SELL/AI_ENTRY)
// ou de um grafico reaparecido noutro simbolo. Vazio = sem restricao.
// O motivo medido esta no cabecalho da input: 3 entradas SOLUSD de 06/12
// fecharam no mesmo segundo, -0,71 USD, porque o spread era maior que o
// stop do vigia.
//
//
// DEFEITO MEDIDO em 06/12/2026, conta real 391773676, 5 instancias abertas
// (BTCUSD M5/H1, ETHUSD M5, SOLUSD M5, DOGEUSD M5), build v1.2.267:
//   19:48:12.720 (ETHUSD,M5) [SEM STOP] VIGIA FECHOU #270061649 | SOLUSD |
//                perda 48 pts >= 45 (auto R)
//   19:48:12.744 (BTCUSD,M5) [SEM STOP] VIGIA FALHOU #270061649 | SOLUSD |
//                erro 4756
// CheckStoplessEmergency() percorria PositionsTotal() e filtrava SO por
// POSITION_MAGIC - igual nas 5 instancias - e nunca por POSITION_SYMBOL.
// Resultado: a instancia do ETHUSD fechou a posicao do SOLUSD com os SEUS
// inputs de emergencia e a do BTCUSD tentou fechar a MESMA posicao 24 ms
// depois. Um vigia de protecao que aplica o limite de um grafico a posicao
// de outro nao e protecao: e um stop aleatorio.
//
// CORRECCAO: novo input StoplessGuardOwnSymbolOnly (default true). O laco
// compara symbol != _Symbol e ignora o que nao e do proprio grafico. O erro
// 4756 (posicao ja fechada) deixa de ser impresso como falha: com dois
// graficos do mesmo simbolo (BTCUSD M5 e H1) a corrida perdida e normal.
// Custo: quem opera varios simbolos num unico grafico tem de desligar o
// input - nesse modo o vigia volta ao comportamento anterior.
//
// v1.2.267 (06/12/2026) - D2' NO SIGNALCORE: B + A ALARGADA (P1.3736).
// (1) A guarda D2 deixa de recusar a EMA apenas por "25% do bid". Passa a ser
//     SignalEmaLixo(): (a) EMA nao positiva; (b) EMA fora de [0,25x ; 4x] a
//     MEDIANA da propria janela; (c) EMA a mais de 4x do bid do proprio
//     simbolo. (b) apanha blocos contiguos corrompidos, (c) apanha erro de
//     escala da janela inteira. Os dois sao necessarios: (b) sozinha e cega a
//     erro de escala, porque EMA(k*c)/med(k*c) = EMA(c)/med(c).
// (2) MEDIDO em 06/12 as 18:17 com Scripts/delta_d2_measure.mq5 em 56 series
//     (21616 barras): a banda de 25% recusava 1757 barras (8,1%) e deixava 14
//     das 56 series SEM LEITURA na ultima barra (cripto D1/H4); a banda por
//     mediana recusava 0; as DUAS apanham 56/56 injeccoes de bloco contiguo
//     corrompido. Pior desvio legitimo medido: 66% (DOGEUSD D1 p200), logo a
//     folga de 4x deixa margem de 6x e ainda apanha o erro de 100x do caso de
//     09/11. Ver EQUIPE/RELATORIOS/20261206_DELTA_MEDICAO_D2.md.
// (3) Sondado nos 5 sitios: SignalEmaFromCloses (fallback dos fechos), a
//     guarda da cache fast/slow, o re-check dos handles temporarios (que herda
//     as duas medianas ja calculadas) e o log SEM LEITURA. A terceira via
//     herda a guarda do fallback. Logs passam a publicar mediana e os dois
//     desvios (bid e mediana) em percentagem.
// Nenhum limite, lote, alvo, stop, spread, preco, RR, regra de entrada ou de
// saida, ou parametro de risco foi alterado: muda apenas QUANDO a EMA e
// considerada ilegivel - o que hoje trava o sinal em 14 series de cripto.
//
// v1.2.266 (06/12/2026) - DEPLOY DOS TRES PATCHES JA VALIDADOS (ALFA/DELTA).
// (1) P1.3671 - Indicators/VolatilityFilter.mqh: o saneamento do ATR deixa de
//     usar a banda GLOBAL ancorada no bid e passa a usar a REFERENCIA LOCAL
//     (mediana aparada em DUAS passagens, janela de 21 barras, HI 4.0 / LO
//     0.25). MEDIDO em 06/12/2026 em 25 series (ver
//     EQUIPE/RELATORIOS/20261206_DELTA_PATCH_ATR_P2.md): a banda global
//     descartava barras legitimas de cripto. Guarda final de 25% intacta.
// (2) P1.3672 - Filters/GlobalScenario.mqh: a CRIPTO NAO FECHA AO FIM DE
//     SEMANA. SessionBucketNow(symbol) passa a julgar a sessao para o SIMBOLO
//     pedido e devolve SESSION_CLOSED ao sabado/domingo apenas para as classes
//     que realmente fecham; a cripto mantem o lote de sessao, com teto
//     SessionLotLate. Core/ExecutionEngine.mqh passa a registar a sessao POR
//     SIMBOLO em vez do simbolo do grafico.
// (3) P1.3735 - Core/SignalCore.mqh: o saneamento dos fechos da janela da EMA
//     deixa de usar a banda global bid*[0.75,1.25] - que amputava a cauda
//     antiga e reconstruia a EMA so com o recente, produzindo valores
//     "bonitos e errados" - e passa a exigir continuidade LOCAL em DUAS
//     passagens (mediana aparada, 21 fechos, HI 4.0 / LO 0.25). MEDIDO em 40
//     series de cripto: 10938 fechos descartados pelo criterio antigo contra 0
//     pelo novo, e 14 series SEM LEITURA passam a 12 (ver
//     EQUIPE/RELATORIOS/20261206_DELTA_MEDICAO_SIGCORE.md). Guardas finais de
//     25% (D2) NAO foram tocadas.
// NENHUM limite, lote, alvo, stop, spread, preco, RR, regra de entrada ou de
// saida, ou parametro de risco foi alterado por estes tres patches: eles
// mudam apenas QUE barras entram na medicao, nao a decisao de negociar.
// Numeracao: P1.3735 e o primeiro numero livre (3673 e 3674 ja estavam em uso
// e o rotulo inicial 3701 colidia com Core/MarketScanner.mqh).
//
// v1.2.27 (30/10/2026) - HG-02: este bloco mandava procurar a versao em
// `VERSION` na raiz, em `scripts/sync_version.py` e em `Docs/version.json`.
// Nenhum dos tres existe nesta arvore, logo descrevia um mecanismo morto.
// Fonte unica real: `EA_VERSION_STRING` em `Enterprise/VersionManager.mqh`,
// publicada no journal pela linha `[VERSION]` do arranque.
//
// Dois formatos convivem aqui, por exigencia do compilador:
//   * texto semantico "1.2.27" -> `EA_VERSION_STRING`, `EV_VERSION_STRING`
//     e o log `[VERSION]`;
//   * `#property version` aceita SO `xxx.yyy` (dois numeros), por isso a
//     identidade numerica e minor*100 + patch: 1.2.27 -> "1.227". Sem isso o
//     MetaEditor emite `warning 68: version ... is incompatible with MQL5
//     Market` e o produto deixa de passar a validacao do catalogo.
// A versao legivel ("1.2.27") vai na descricao do projeto (XAU_AI_PRO.mqproj),
// tambem exibida na aba de propriedades. O build do projeto ja injeta essa
// propriedade; repetir com `#property description` gera `warning 90`.

//

// v1.2.210 (12/11/2026) - P1.3593: a identidade numerica tinha derivado. O

// valor a vista era "1.407", que pela regra acima (minor*100 + patch) diz

// v1.2.207, enquanto EA_VERSION_STRING ja dizia 1.2.209 e a frota publicava

// v1.2.209 no [START]. Passa a ser derivado do texto semantico:

// 1.2.210 -> "1.410". Nao altera comportamento, lote, alvo, stop, spread,

// preco nem risco: corrige apenas o numero que o produto declara sobre si.
// v1.2.253 (01/12/2026) - P1.3641 publicado: o EventTradeRejected do lote
// nulo passa pela MESMA decisao do DiagGate que ja abafava o Print, para a
// repeticao identica nao inflar a metrica ExecFail. A recusa NAO mudou.
// v1.2.259 (01/12/2026) - P1.3704: trinco exclusivo (mutex por flags de
// partilha, medido no build 6363) na escrita do dataset.csv. Fim da
// sobreposicao que corrompia 5,35% das linhas (8,5% nas ultimas 3.000).
// v1.2.258 (01/12/2026) - P1.3703: piso da memoria no score
// (LearningScoreFloor) e escrita do dataset.csv sem EOF em cache.
// v1.2.260 (02/12/2026) - P1.3705: trinco do dataset por CICLO, nao por
// registo. MEDIDO no journal das 23:26:25 de 02/12: "HealthMonitor:
// timeout de tick | Seconds=16" com 12 simbolos a serem gravados dentro do
// OnTick, cada um a poder esperar 200x5 ms pelo trinco. O trinco passa a ser
// pedido uma vez em UpdateDataset e os 12 registos escrevem sob a mesma
// aquisicao; a espera maxima no tick cai de 12 s para 1 s e as aquisicoes
// por vela caem de 144 para 12. Se o trinco estiver ocupado, o ciclo e
// descartado inteiro (o P1.3704 nao muda: sem trinco nao se escreve).
// Nenhum limite, regra de entrada ou de saida, lote, alvo, stop, spread,
// preco ou parametro de risco foi alterado.
// v1.2.261 (02/12/2026) - P1.3690+P1.3691+P1.3692: os tres bloqueios que
// apareciam no journal como se fossem de mercado. (1) O ATR do primeiro
// ciclo depois de cada reload chegava a zero - handle criado e lido no mesmo
// OnTick, calculo assincrono do MT5 - e o portao respondia
// "[VALIDATION] BLOCK | VOLATILITY/REGIME | ATR%=-1.00", que nao e
// volatilidade medida: nasce ATRPreWarmSymbols, chamado no OnInit, que cria o
// handle e forca a primeira leitura com orcamento de 3 s, o simbolo do
// grafico primeiro. (2) Se a leitura continuar ausente, o portao ADIA em vez
// de bloquear, mas so dentro de uma janela de 180 s contada da primeira vez
// que o simbolo foi visto (ATRSemLeituraEmAquecimento); expirada a janela o
// fail-closed volta a ser o de sempre - e um adiamento com prazo, nao um
// fail-open. A linha do BLOCK passa a nomear a causa (ATR sem leitura vs ATR
// fora da banda) e deixa de repetir o regime sem rotulo. (3) O codigo 1003 do
// gateway deixa de ser "codigo devolvido pelo transporte": a linha passa a
// dizer TRANSPORTE e nomeia o codigo, com os ms da chamada, os 200 desta
// instancia e o tempo desde o ultimo, e o pedido leva Connection: close para
// o transporte nao reutilizar um socket que o servidor ja encerrou. Nenhum
// limite, lote, alvo, stop, spread, preco, RR, regra de entrada ou de saida,
// ou parametro de risco foi alterado.
// v1.2.263 (04/12/2026) - P1.3703/P1.3704/P1.3705: os IDs do trinco do
// dataset e do piso da memoria estavam OCUPADOS por outros assuntos, e o
// travao de compilacao do CI nunca podia disparar por tres razoes empilhadas.
// MEDIDO em 04/12/2026: (1) dois espacos de numeracao colidiam. EQUIPE\IDS.md
// usa 3680/3681 para o risco da mesa manual, 3683 para os dois 1003 do
// gateway e 3684 para o G12 (b) bistavel; o codigo do EA usava os mesmos
// quatro numeros para o piso da memoria e para o trinco do dataset. E os
// numeros 3700/3701/3702 ja estavam em uso REAL em Core\TradePipeline.mqh
// (P1.3700, frota com varios donos) e Core\MarketScanner.mqh (P1.3701 porta
// atomica, P1.3702 reclamacao da vela): a primeira reserva deste dia caiu
// nessa armadilha e foi corrigida aqui. Mapa final: P1.3703 = piso da memoria
// no score (AI\LearningHistory.mqh, 3 sitios), P1.3704 = trinco exclusivo do
// dataset (AI\DataLogger.mqh, 5 sitios) e P1.3705 = trinco por CICLO
// (AI\DataLogger.mqh, 3 sitios). (2) A nota das 01:26 afirmava ZERO
// ocorrencias de 3680/3681 nos dois .mqh: a medicao estava ERRADA, os sitios
// existiam (11 ao todo) e foram todos renumerados nesta build. (3) O job
// build-windows do ci.yml tinha runs-on windows-latest com if: false e, mesmo
// ligado, o passo de compilacao nunca corria porque o id find nunca escrevia
// em GITHUB_OUTPUT; passa a [self-hosted, windows, x64], sem if: false, com
// FOUND exportado e falha dura quando o runner nao tem MetaEditor. Nenhum
// limite, lote, alvo, stop, spread, preco, RR, regra de entrada ou de saida,
// ou parametro de risco foi alterado: muda rotulo de comentario e o travao do
// CI.
#property version   "1.559"

#include <Trade/Trade.mqh>

CTrade trade;


//==================================================
// CORE
//==================================================

#include "Core/Config.mqh"
// v1.2.207 - P1.3602: registo NUMERO -> DONO dos handles de indicador. Fica no
// topo, antes de qualquer modulo que crie, use ou liberte um handle, porque a
// pergunta "este numero ainda e meu?" tem de estar respondivel em todos eles.
#include "Indicators/HandleRegistry.mqh"
#include "Core/MCPServer.mqh"      // ETAPA MCP: servidor MCP (Model Context Protocol)
// v1.2.115: expoe funcionalidades do EA para IA externa (risco, sinais, saude, contas, posicoes)
#include "Monitoring/AccountLogGate.mqh"   // v1.2.91 P1.78: um facto por CONTA
// P1.61 (v1.2.75): fonte unica de verdade das permissoes de negociacao.
// Incluido logo apos Config, antes de qualquer modulo que possa negociar.
#include "Core/TradeGate.mqh"
// P1.3590 (v1.2.194): estado do bit POR GRAFICO publicado por cada instancia.
// Uma sonda externa (script) le o bit do TERMINAL, nao o do grafico - medido
// em 10/11/2026, ver o cabecalho de Core/PermState.mqh.
#include "Core/PermState.mqh"
// F2.1 (v1.2.176): kill switch do PLANO_10_10. Incluido DEPOIS de
// <Trade/Trade.mqh> (usa CTrade) e de Monitoring/AccountLogGate.mqh (usa
// AccountLogGatePodeImprimir), e antes de qualquer modulo que negocie.
#include "Core/KillSwitch.mqh"
#include "Core/StalenessGuard.mqh"
// v1.2.42 (31/10/2026) P1.17: portao de diagnostico do journal. Incluido
// logo apos Config para estar disponivel a TODOS os modulos seguintes
// (StateMachine, RiskEngine, ExecutionEngine). Nao depende de inputs.
#include "Monitoring/DiagGate.mqh"
// ETAPA 15.6: EventEmitter - camada unica de eventos (forward_test_events.csv)
#include "Monitoring/EventEmitter.mqh"
#include "Core/StateMachine.mqh"   // v1.4.0 (Etapa 4): maquina de estados
#include "Core/RiskCenter.mqh"     // ETAPA 15.5: Risk Control Center (fachada unica de risco)
#include "Core/SystemManager.mqh"
#include "Core/BrokerConfig.mqh"
#include "Core/BrokerInfo.mqh"
#include "Core/EnvironmentManager.mqh"
#include "Core/RealAccountGuard.mqh"   // v1.2.37 P1.10: endurecimento de conta REAL
#include "Core/CompatibilityManager.mqh"
#include "Core/PathManager.mqh"
#include "Core/TimeFrameManager.mqh"

// ETAPA 11: o AuditLog e incluido cedo porque NewsFilter/DecisionEngine
// precisam registrar o motivo do bloqueo por noticias (AuditLogSimple).
#include "Monitoring/AuditLog.mqh"


//==================================================
// INDICATORS
//==================================================

#include "Indicators/ATR.mqh"
#include "Indicators/ADX.mqh"
#include "Indicators/RSI.mqh"
#include "Indicators/TrendStrength.mqh"
#include "Indicators/VolatilityFilter.mqh"


//==================================================
// FILTERS
//==================================================

#include "Filters/SpreadFilter.mqh"
#include "Filters/SessionFilter.mqh"
#include "Filters/TrendFilter.mqh"
#include "Filters/MultiTimeframeFilter.mqh"
#include "Filters/NewsFilter.mqh"
#include "Filters/MarketIntelligence.mqh"


//==================================================
// AI
//==================================================

#include "AI/AIClient.mqh"
#include "AI/AIConnector.mqh"
#include "AI/ModelGovernance.mqh"   // ETAPA 15/16: versionamento modelo/dataset
#include "AI/AIEngine.mqh"
#include "AI/Dataset.mqh"
#include "AI/DataLogger.mqh"
#include "AI/AdaptiveWeights.mqh"
#include "AI/LearningHistory.mqh"   // v1.2.10: aprendizado persistente (manual + EA)
#include "Core/SessionState.mqh"    // v1.2.10: contadores/pico sobrevivem a recarga


//==================================================
// SIGNAL
//==================================================

#include "Core/SignalCore.mqh"
// Signal Core v2 (paralelo): seletor SignalCoreVersion + GetActiveSignal.
// Modulo paralelo ao v1 por decisao propria do autor: nao altera RiskHub,
// SafetyManager, ExecutionEngine nem a gestao de posicoes.
#include "Core/SignalCoreV2.mqh"
// Ponte somente leitura EA -> Gateway -> App. Grava
// XAU_AI_PRO_heartbeat.json em FILE_COMMON, consumido por backend/ea_manager.py.
#include "Integration/EAHeartbeat.mqh"
#include "Integration/ExternalBridge.mqh"
#include "Core/DecisionEngine.mqh"
#include "Core/ValidationEngine.mqh"


//==================================================
// MANAGEMENT
//==================================================

#include "Management/BreakEven.mqh"
#include "Management/GrowthPolicy.mqh"
#include "Management/MoneyLadder.mqh"
#include "Management/DailyRisk.mqh"
#include "Management/EquityProtection.mqh"
#include "Management/PortfolioManager.mqh"


//==================================================
// EXECUTION
//==================================================

#include "Core/RiskEngine.mqh"
#include "Core/ExecutionEngine.mqh"
#include "Core/OrderManager.mqh"
#include "Core/PositionManager.mqh"


//==================================================
// MULTI SYMBOL
//==================================================

#include "Core/SymbolValidator.mqh"
#include "Core/SymbolManager.mqh"
#include "Core/MarketScanner.mqh"
#include "Core/TradePipeline.mqh"


//==================================================
// MONITORING
//==================================================

#include "Monitoring/Dashboard.mqh"
// v1.2.91 (02/11/2026) - P1.78: o portao de conta passou para o topo do EA,
// logo a seguir ao Core/Config.mqh, para que qualquer modulo possa chamar
// AccountLogGatePodeImprimir sem repetir o #include em cada .mqh.
#include "Monitoring/SystemStatus.mqh"  // ETAPA 15.6: snapshot JSON para o app
#include "Monitoring/TradeLogger.mqh"
#include "Monitoring/Logger.mqh"          // v1.2.95: LoggerInit() no OnInit
// P1.3823 (12/12/2026): O PORTAO DESTE INCLUDE TINHA UM MOTIVO QUE JA' NAO
// EXISTE. O comentario anterior dizia que Monitoring/TradeLoggerSQLite.mqh
// precisa de Database.mqh, ficheiro que nao existe; o proprio cabecalho do
// modulo (P2.11, v1.2.121) declara que esse include foi removido porque o
// SQLite e' NATIVO da linguagem. Medido em 12/12/2026 19:34 no agente do
// tester (run 7718549609897580511): o modulo compila 0 errors / 0 warnings
// e grava e le uma linha completa pela API Database*. O include passa a ser
// incondicional.
#include "Monitoring/TradeLoggerSQLite.mqh"  // v1.2.116: SQLite nativo para histórico de trades
#include "Monitoring/PerformanceAnalyzer.mqh"
#include "Monitoring/Statistics.mqh"
#include "Monitoring/OperatorBrief.mqh"   // v1.2.19: resumo periodico para o operador

// ETAPA 6: Monitoring & Auditoria
#include "Monitoring/HealthMonitor.mqh"   // HealthMonitor + WatchDog integrado
// Auditoria (AuditLog + FullAudit fundidos) - incluÃƒÆ’Ã†â€™Ãƒâ€ Ã¢â‚¬â„¢ÃƒÆ’Ã¢â‚¬Â ÃƒÂ¢Ã¢â€šÂ¬Ã¢â€žÂ¢ÃƒÆ’Ã†â€™ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â ÃƒÆ’Ã‚Â¢ÃƒÂ¢Ã¢â‚¬Å¡Ã‚Â¬ÃƒÂ¢Ã¢â‚¬Å¾Ã‚Â¢ÃƒÆ’Ã†â€™Ãƒâ€ Ã¢â‚¬â„¢ÃƒÆ’Ã‚Â¢ÃƒÂ¢Ã¢â‚¬Å¡Ã‚Â¬Ãƒâ€¦Ã‚Â¡ÃƒÆ’Ã†â€™ÃƒÂ¢Ã¢â€šÂ¬Ã…Â¡ÃƒÆ’Ã¢â‚¬Å¡Ãƒâ€šÃ‚Â­do no top (ETAPA 11)
#include "Monitoring/Diagnostics.mqh"     // Diagnostico completo

// ETAPA 7: Data Recovery, Replay & Backup
#include "Monitoring/ReplayEngine.mqh"    // Replay de decisoes/OHLC/auditoria (REPLAY != LIVE)
#include "Monitoring/BacktestAnalyzer.mqh" // Analise de backtest + metricas (ETAPA 8)
#include "Monitoring/ProductionChecklist.mqh" // Readiness em producao (ETAPA 10)
#include "Monitoring/ValidationChecklist.mqh" // Validacao READY/WARNING/BLOCKED (ETAPA 10)


//==================================================
// ENTERPRISE
//==================================================

#include "Enterprise/SafetyManager.mqh"
#include "Enterprise/CircuitBreaker.mqh"
#include "Enterprise/RecoveryManager.mqh"
#include "Enterprise/SmartExecution.mqh"
#include "Enterprise/TradeMonitor.mqh"
#include "Enterprise/Scheduler.mqh"
#include "Enterprise/DatabaseManager.mqh"
#include "Enterprise/Telemetry.mqh"
#include "Enterprise/BackupManager.mqh"   // Backup/restore com validacao real (ETAPA 7)
#include "Enterprise/BenchmarkEngine.mqh"  // Benchmark de estrategias (ETAPA 8)
#include "Enterprise/NotificationCenter.mqh" // Central de notificacoes (ETAPA 9)
#include "Enterprise/ConfigManager.mqh"  // Perfis de config persistidos (ETAPA 10)
#include "Enterprise/VersionManager.mqh" // Versao/build/estado dos modulos (ETAPA 10)
#include "Enterprise/FailureMode.mqh"     // ETAPA 12: maquina de estados de resiliencia (SAFE/RECOVERY/RESUME)
#include "Enterprise/ConnectionGuard.mqh"

// ETAPA 14: matriz de avaliacao quantitativa (11 metricas) - passivo/observacao
#include "Monitoring/QuantValidator.mqh"

// ETAPA 13: colector de datos de sesion de forward test (reconciliacion Fase A/B/C)
#include "Monitoring/ForwardTestRunner.mqh"


//==================================================
// UTILS
//==================================================


//==================================================
// OBJETOS GLOBAIS
//==================================================


//==================================================
// ESTADO DO SISTEMA
//==================================================

bool SystemInitialized = false;
bool TradingEnabled    = true;
bool AIReady           = false;
bool DatasetReady      = false;

//==================================================
// CONTROLE DE TEMPO
//==================================================

datetime LastTick             = 0;
datetime LastBar              = 0;
datetime LastDatasetBar       = 0;
datetime LastPerformanceCheck = 0;
datetime LastHealthCheck      = 0;
datetime g_lastBackupTime     = 0;   // ETAPA 7: ultimo backup agendado
// ETAPA 9: estado da central de notificacoes
int      g_lastRejectedOrders  = 0;   // contador de rejeicoes (falhas de execucao)
bool     g_notifyHealthFailed  = false; // dedup do alerta de saude
datetime g_lastDailyReport     = 0;   // relatorio diario

//==================================================
// CONTROLE DE ORDENS
//==================================================

ulong LastOrderTicket   = 0;
ulong LastPositionTicket= 0;

int TradesToday         = 0;
int ConsecutiveLosses   = 0;
int ConsecutiveWins     = 0;

//==================================================
// FREIO DE SEQUENCIA PERDEDORA (v1.2.20)
//==================================================
datetime g_streakBrakeUntil = 0;   // fim da pausa (0 = sem pausa)
datetime g_streakBrakeLogAt = 0;   // throttle do log de bloqueio
datetime g_streakScanAt     = 0;   // throttle da recontagem por historico

// v1.2.255 (01/12/2026) - P1b-2: o freio passa a ter estado PARTILHADO.
// MEDIDO em 01/12/2026: a recontagem por historico e' exacta, mas cada
// instancia so a corre a cada 60 s (g_streakScanAt). Quem fecha a perda arma
// o freio no mesmo segundo (StreakBrakeOnLoss); as outras 12 instancias
// continuam com g_streakBrakeUntil=0 ate ao seu proximo scan - havia portanto
// uma janela cega de ate 60 s em que qualquer das outras podia abrir entrada.
// O ficheiro comum fecha essa janela a <=2 s. O historico continua a ser a
// autoridade: o ficheiro so ADIANTA um valor que o historico ja' confirma,
// nunca inventa um.
#define STREAK_STATE_FILE "streak_state.csv"
datetime g_streakPublishAt  = 0;     // ultimo valor publicado (evita escrita repetida)
datetime g_streakFileAt     = 0;     // throttle de leitura do ficheiro comum
bool     g_streakWasArmed   = false; // ja armou nesta sessao (anuncia o fim UMA vez)

// Escreve o estado do freio no ficheiro comum. Uma linha, campos com ';':
//   <epoch ate>;<perdas seguidas>;<epoch gravacao>;<simbolo>
// Aberto a leitores concorrentes (FILE_SHARE_READ): 13 instancias leem
// enquanto uma escreve. Nao decide nada, so publica.
void StreakStatePublish(datetime ate, int perdas)
  {
   // P1.3706 (04/12/2026): o Strategy Tester NAO publica o estado do freio.
   // O streak_state.csv vive na pasta Common e e' o MESMO ficheiro que o
   // terminal vivo le: um teste com tempo simulado gravaria uma pausa com
   // epoch do futuro na conta real e bloquearia as instancias vivas.
   if(MQLInfoInteger(MQL_TESTER))
      return;

   if(ate <= 0 || ate == g_streakPublishAt)
      return;   // nada mudou: nao reescreve (evita 13 escritas por minuto)

   int h = FileOpen(STREAK_STATE_FILE,
                    FILE_WRITE|FILE_TXT|FILE_ANSI|FILE_COMMON|FILE_SHARE_READ);
   if(h == INVALID_HANDLE)
      return;

   FileWriteString(h, (string)(long)ate + ";" + (string)perdas + ";"
                       + (string)(long)TimeCurrent() + ";" + _Symbol + "\r\n");
   FileClose(h);

   g_streakPublishAt = ate;
  }

// Le o estado partilhado. Devolve true SO quando ha uma pausa NO FUTURO.
// Um valor ja' vencido e' lixo de um dia anterior e e' ignorado de proposito:
// adoptar um "ate" no passado faria a pausa existir outra vez.
bool StreakStateLoad(datetime &ateOut, int &perdasOut)
  {
   ateOut    = 0;
   perdasOut = 0;

   // P1.3706 (04/12/2026): o Strategy Tester NAO herda o estado do terminal
   // vivo. MEDIDO em 04/12/2026 no run do item 8: as 4 perdas seguidas da
   // conta real (pausa ate 2026.12.04 11:22) bloquearam todos os ciclos
   // contra um tempo simulado de 2026.11.27 e o backtest saiu com 0 deals.
   // No testador a autoridade e' o historico da propria conta simulada, que
   // StreakBrakeRecompute ja' deriva por DEAL_POSITION_ID.
   if(MQLInfoInteger(MQL_TESTER))
      return(false);

   int h = FileOpen(STREAK_STATE_FILE,
                    FILE_READ|FILE_TXT|FILE_ANSI|FILE_COMMON|FILE_SHARE_READ|FILE_SHARE_WRITE);
   if(h == INVALID_HANDLE)
      return(false);

   string linha = FileReadString(h);
   FileClose(h);

   if(StringLen(linha) < 3)
      return(false);

   string p[];
   if(StringSplit(linha, (ushort)59, p) < 2)
      return(false);

   ateOut    = (datetime)(long)StringToInteger(p[0]);
   perdasOut = (int)StringToInteger(p[1]);

   return(ateOut > TimeCurrent());
  }

// P1b (01/12/2026): o contador era POR INSTANCIA (uma por grafico) e a pausa so
// existia no grafico que detetou o fecho. MEDIDO em 30/11/2026 23:25:49: armou
// no USDCHF e o mestre (USDSEK) abriu XAUUSD 4 s depois. O numero passa a ser
// DERIVADO do historico da conta - as 13 instancias chegam ao mesmo valor, sem
// estado partilhado e sem contar o mesmo deal duas vezes.
bool StreakBrakeRecompute()
  {
   if(!EnableStreakBrake || StreakBrakeLosses <= 0 || StreakBrakePauseMinutes <= 0)
      return(false);

   datetime agora = TimeCurrent();
   datetime desde = agora - (7 * 24 * 3600);

   if(!HistorySelect(desde, agora + 60))
      return(false);

   int total = HistoryDealsTotal();

   double   lucros[];
   datetime fechos[];
   long     posids[];
   int      n = 0;

   // Agrega por POSICAO (DEAL_POSITION_ID): o lucro real inclui a comissao
   // cobrada no deal de ENTRADA, que vive noutro deal. A ordem do historico
   // deixa de ser assumida - cada posicao tem o seu fecho e as posicoes sao
   // comparadas por TEMPO, nao por indice.
   for(int i = 0; i < total; i++)
     {
      ulong d = HistoryDealGetTicket(i);
      if(d == 0)
         continue;

      if((long)HistoryDealGetInteger(d, DEAL_MAGIC) != (long)MagicNumber)
         continue;

      long pid = (long)HistoryDealGetInteger(d, DEAL_POSITION_ID);
      double valor = HistoryDealGetDouble(d, DEAL_PROFIT)
                   + HistoryDealGetDouble(d, DEAL_SWAP)
                   + HistoryDealGetDouble(d, DEAL_COMMISSION);

      int idx = -1;
      for(int k = 0; k < n; k++)
         if(posids[k] == pid)
           {
            idx = k;
            break;
           }

      if(idx < 0)
        {
         ArrayResize(lucros, n + 1);
         ArrayResize(fechos, n + 1);
         ArrayResize(posids, n + 1);
         idx         = n;
         posids[idx] = pid;
         lucros[idx] = 0.0;
         fechos[idx] = 0;
         n++;
        }

      lucros[idx] += valor;

      ENUM_DEAL_ENTRY entrada = (ENUM_DEAL_ENTRY)HistoryDealGetInteger(d, DEAL_ENTRY);
      if(entrada == DEAL_ENTRY_OUT || entrada == DEAL_ENTRY_OUT_BY || entrada == DEAL_ENTRY_INOUT)
        {
         datetime t = (datetime)HistoryDealGetInteger(d, DEAL_TIME);
         if(t > fechos[idx])
            fechos[idx] = t;
        }
     }

   int      perdas      = 0;
   datetime ultimoFecho = 0;

   if(n > 0)
     {
      int marcado[];
      ArrayResize(marcado, n);
      ArrayInitialize(marcado, 0);

      // Do fecho mais recente para tras, ate ao primeiro resultado >= 0.
      // Conta TODAS as perdas seguidas (o contador deixa de ficar capado em
      // StreakBrakeLosses): quem trava e a comparacao, nao o numero guardado.
      while(perdas < n)
        {
         int melhor = -1;

         for(int k = 0; k < n; k++)
           {
            if(marcado[k] != 0 || fechos[k] <= 0)   // posicao aberta nao entra
               continue;
            if(melhor < 0 || fechos[k] > fechos[melhor])
               melhor = k;
           }

         if(melhor < 0)
            break;

         marcado[melhor] = 1;

         if(lucros[melhor] >= 0.0)
            break;                                // sequencia interrompida

         perdas++;
         if(ultimoFecho == 0)
            ultimoFecho = fechos[melhor];
        }
     }

   ConsecutiveLosses = perdas;

   // v1.2.255 (01/12/2026) - P1b-3: a pausa NUNCA e' reescrita no passado.
   // Defeito latente medido em 01/12/2026 por leitura do codigo: com o ultimo
   // fecho AINDA em perda passados os StreakBrakePauseMinutes, cada scan
   // recalculava ate = ultimoFecho + 240 min (no PASSADO), a comparacao
   // "agora >= g_streakBrakeUntil" ficava verdadeira e a linha
   // "[STREAK] pausa encerrada" saia outra vez, 1x/min/instancia = 13/min na
   // frota, indefinidamente, sem nada estar armado. Agora a pausa so existe
   // enquanto estiver no FUTURO; quando vence, o valor volta a 0.
   datetime ate = ultimoFecho + (StreakBrakePauseMinutes * 60);

   if(perdas >= StreakBrakeLosses && ultimoFecho > 0 && ate > agora)
     {
      g_streakBrakeUntil = ate;
      g_streakWasArmed   = true;
     }
   else
      g_streakBrakeUntil = 0;

   // publica so quando ha pausa activa: o valor 0 nao precisa de viajar,
   // porque quem le o ficheiro trata ausencia/vencido como "sem pausa"
   if(g_streakBrakeUntil > 0)
      StreakStatePublish(g_streakBrakeUntil, perdas);

   return(true);
  }

// true = pode abrir novas entradas. false = pausa por sequencia perdedora
// ainda em curso. Nunca interfere na gestao das posicoes ja abertas.
bool StreakBrakeAllowsEntry()
  {
   if(!EnableStreakBrake || StreakBrakeLosses <= 0 || StreakBrakePauseMinutes <= 0)
      return(true);

   datetime agora = TimeCurrent();

   // Recontagem barata (1x por minuto e por instancia). Apanha o fecho que
   // outra instancia registou, a expiracao da pausa e o reinicio do terminal.
   // v1.2.255 (01/12/2026) - P1b-5: janela cega de 60 s fechada a 2 s. Le o
   // estado que outra instancia acabou de publicar. Custa um FileOpen de uma
   // linha por instancia a cada 2 s; o historico continua a mandar no scan.
   if(g_streakFileAt == 0 || agora - g_streakFileAt >= 2)
     {
      g_streakFileAt = agora;

      datetime ateF  = 0;
      int      perdF = 0;

      if(StreakStateLoad(ateF, perdF) && ateF > g_streakBrakeUntil)
        {
         g_streakBrakeUntil = ateF;
         if(perdF > ConsecutiveLosses)
            ConsecutiveLosses = perdF;
         g_streakWasArmed = true;
        }
     }
   if(g_streakScanAt == 0 || agora - g_streakScanAt >= 60)
     {
      g_streakScanAt = agora;
      StreakBrakeRecompute();
     }

   if(g_streakBrakeUntil == 0)
      return(true);

   if(agora >= g_streakBrakeUntil)
     {
      g_streakBrakeUntil = 0;
      if(g_streakWasArmed)   // UMA linha por pausa, nao uma por minuto
        {
         Print("[STREAK] pausa encerrada | novas entradas liberadas");
         g_streakWasArmed = false;
        }
      return(true);
     }

   if(agora - g_streakBrakeLogAt >= 300)
     {
      g_streakBrakeLogAt = agora;
      Print("[TRADE BLOCK] STREAK | perdas seguidas=", ConsecutiveLosses,
            " | pausa ate ", TimeToString(g_streakBrakeUntil, TIME_DATE|TIME_MINUTES));
     }

   return(false);
  }

// Chamado a cada perda fechada: forca a recontagem e anuncia a pausa quando o
// limite cai. `ticketFecho` devolve a selecao de historico a quem chamou.
void StreakBrakeOnLoss(ulong ticketFecho)
  {
   if(!EnableStreakBrake || StreakBrakeLosses <= 0 || StreakBrakePauseMinutes <= 0)
      return;

   datetime ateAntes = g_streakBrakeUntil;

   g_streakScanAt = 0;                 // forca recontagem imediata
   StreakBrakeRecompute();

   if(ticketFecho > 0)
      HistoryDealSelect(ticketFecho);  // RiscoDaPosicao/este bloco trocam a selecao

   if(g_streakBrakeUntil > 0 && g_streakBrakeUntil != ateAntes)
      Print("[STREAK] FREIO ARMADO | perdas seguidas=", ConsecutiveLosses,
            " | sem novas entradas por ", StreakBrakePauseMinutes, " min",
            " | ate ", TimeToString(g_streakBrakeUntil, TIME_DATE|TIME_MINUTES));
  }
//==================================================
// PERFORMANCE
//==================================================

double DailyProfit      = 0.0;
double WeeklyProfit     = 0.0;
double MonthlyProfit    = 0.0;

double PeakEquity       = 0.0;
double CurrentDrawdown  = 0.0;

//==================================================
// IA
//==================================================

bool AIConnected        = false;
string AIStatus         = "OFFLINE";

double AIScore          = 0.0;
double AIConfidence     = 0.0;

//==================================================
// DATASET
//==================================================

int DatasetIndex        = -1;
bool DatasetUpdated     = false;

//==================================================
// DASHBOARD
//==================================================

bool DashboardCreated   = false;

//==================================================
// CIRCUIT BREAKER
//==================================================

bool SafeMode           = false;

//==================================================
// RECOVERY
//==================================================

bool RecoveryRunning    = false;

//==================================================
// SMART EXECUTION
//==================================================

bool ExecutionReady     = false;

//==================================================
// DEBUG
//==================================================

bool VerboseMode = (EnableVerboseDebug && !MQLInfoInteger(MQL_TESTER));   // v1.2.35: verbose OFF no tester

//+------------------------------------------------------------------+
//|                                                                  |
//+------------------------------------------------------------------+
bool InitializeModules()
  {
   // v1.2.89 (02/11/2026) - P1.76: "Inicializando modulos..." nao trazia
   // um dado e saia 16x por arranque; o [INIT] all modules OK diz o mesmo
   // com o resultado a frente.

   if(!InitSystem())
      return false;

// v1.2.1: cache de handles de indicadores do SignalCore
   SignalCoreInit();
   SignalCoreV2Init();   // modulo paralelo (SignalCoreVersion)
   EAHeartbeatWrite("RUNNING");
   StateMachineInit();   // v1.4.0 (Etapa 4): maquina de estados
   if(AccountLogGatePodeImprimir("init_base", 3600))
      Print("[INIT] system + signalcore OK");

   if(!InitATR())
      Print("[INIT] ATR OFF");

   if(!InitADX())
      Print("[INIT] ADX OFF");

   if(!InitRSI())
      Print("[INIT] RSI OFF");

   if(!InitTrendFilter())
      Print("[INIT] TrendFilter OFF");

   if(!InitMTF())
      Print("[INIT] MTF OFF");

   if(!InitSymbolManager())
      return false;

   if(SymbolsPending)
      Print("[SYMS] Simbolos pendentes de sincronizacao (retry automatico ativo)");

   if(AccountLogGatePodeImprimir("init_syms", 3600))
      Print("[INIT] symbol manager OK");
   AIClientInit();
   ModelGovernanceRefresh();   // ETAPA 15/16: metadados do modelo (vazio=nao-governado)

   if(!DataLoggerInit())
      Print("[INIT] DataLogger OFF");

   InitDailyRisk();

   PerformanceInit();

   CSafetyManager::Init();

   CCircuitBreaker::Init();

   CRecoveryManager::Init();
   FailureClassify(false, "Init");   // ETAPA 12: estado inicial NORMAL
   ConnectionGuardRefresh();         // ETAPA 12: guard de conexao pronta

   CSmartExecution::Init();
   if(AccountLogGatePodeImprimir("init_exec", 3600))
      Print("[INIT] execution engine OK");

//------------------------------------------------
// v1.2.0 - TRADE LOGGER / DATABASE / SCHEDULER / STATISTICS
//------------------------------------------------

   if(!InitTradeLogger())
      Print("[INIT] TradeLogger OFF");

   CDatabaseManager::Init();

   if(EnableDatabase)
     {
      CDatabaseManager::Connect();
      CDatabaseManager::LogStatus();
     }

   CScheduler::Init();

   // v1.2.10: restaura a memoria de aprendizado do disco e importa o
   // historico real da conta (operacoes manuais + operacoes do EA).
   AILearningInit();

   if(EnableScheduler)
     {
      // Registra tarefa de rotina diaria (ex.: backup)
      CScheduler::LogStatus();
     }

   StatisticsInit();
   if(AccountLogGatePodeImprimir("init_all", 3600))
      Print("[INIT] all modules OK");

//------------------------------------------------
// ETAPA 6 - MONITORING & AUDITORIA
//------------------------------------------------

   if(EnableHealthMonitor)
     {
      HealthMonitorInit();

      // Heartbeat inicial dos modulos
      HealthMonitorHeartbeat("ATR");
      HealthMonitorHeartbeat("ADX");
      HealthMonitorHeartbeat("RSI");
      HealthMonitorHeartbeat("AI");

      if(EnableDataset)
        {
         HealthMonitorHeartbeat("CSV");
         HealthMonitorHeartbeat("JSON");
         HealthMonitorHeartbeat("PYTHON");
        }
     }

   if(EnableAuditLog)
     {
      if(!AuditLogInit())
         Print("[AUDIT] AuditLog OFF");
     }

   if(EnableDiagnostics)
     {
      bool diagOK = DiagnosticsRun();
      // v1.2.109 (03/11/2026) - P1.97: o else pertencia ao if INTERNO, nao ao
      // if(diagOK). MEDIDO no journal de 03/11 as 05:45 do servidor, XAUUSD:
      // o mesmo arranque imprimia "[STATUS] HEALTHY | 6 modulos OK |
      // Overall=RECOVERY_OK" e, dois segundos depois, "[DIAG] FALHAS
      // DETECTADAS" sem NENHUM [DIAG] FALHA a seguir - porque todos os testes
      // passaram e o que era falso era apenas o portao de impressao
      // LogInicioDetalhe() (falso nos graficos que nao sao o primeiro do
      // reload). A linha de falha era portanto impressa exactamente quando
      // NAO havia falha. Passa a haver chavetas e o else fica ligado ao
      // if(diagOK), que e o que o texto sempre quis dizer.
      if(diagOK)
      {
         // v1.2.290 (09/12/2026) - P1.3784: dizer QUANTAS checagens passaram.
         if(LogInicioDetalhe()) PrintFormat("[DIAG] TODOS OS TESTES PASSARAM | checagens=%d | falhas=0", DiagnosticsCount());
      }
      else
      {
         Print("[DIAG] FALHAS DETECTADAS");
         DiagnosticsPrintFailures();
      }
     }

//------------------------------------------------
// v1.2.0 - TELEMETRY
//------------------------------------------------

   if(EnableTelemetry)
     {
      CTelemetry::Init();
      CTelemetry::RecordBrokerLatency(0);
      CTelemetry::RecordExecutionStart();  // ETAPA 15.6.3: uptime real
     }

//------------------------------------------------
// ETAPA 8 - BACKTEST ANALYZER & BENCHMARK
//------------------------------------------------

   if(EnableBacktestAnalyzer)
     {
      if(!BacktestInit())
         Print("[BACKTEST] BacktestAnalyzer OFF");
     }

   if(EnableBenchmark)
     {
      CBenchmarkEngine::Init();
     }

//------------------------------------------------
// ETAPA 9 - NOTIFICATION CENTER
//------------------------------------------------

   if(EnableNotifications)
     {
      CNotificationCenter::Init();
      CNotificationCenter::SetPushEnabled(NotifyPushEnabled);

      if(NotifyTelegramToken != "" && NotifyTelegramChatID != "")
         CNotificationCenter::SetTelegram(NotifyTelegramToken, NotifyTelegramChatID);

      CNotificationCenter::SetCooldown(NCAT_TRADE_OPEN, NotifyCooldownSec);
      CNotificationCenter::SetCooldown(NCAT_TRADE_CLOSE, NotifyCooldownSec);
      CNotificationCenter::SetCooldown(NCAT_HEALTH, 600);
      CNotificationCenter::SetCooldown(NCAT_CIRCUIT, 300);
      CNotificationCenter::SetCooldown(NCAT_EXECUTION, 300);
      CNotificationCenter::SetCooldown(NCAT_DRAWDOWN, 600);
      CNotificationCenter::SetMaxPerMinute(NotifyMaxPerMinute);

      if(AccountLogGatePodeImprimir("notify", 3600))
         Print("[NOTIFY] " + CNotificationCenter::GetStatus());
     }

//------------------------------------------------
// ETAPA 10 - CONFIG MANAGER + VERSION MANAGER
//------------------------------------------------

   CConfigManager::Init();
   CConfigManager::SetProfile(CConfigManager::GetCurrentProfile());
   CConfigManager::LogStatus();

   CVersionManager::Init();
   CVersionManager::RegisterModules();
   CVersionManager::LogStatus();

//------------------------------------------------
// F2.1 (v1.2.176) - KILL SWITCH: estado no arranque
//------------------------------------------------
// Sem esta linha, um EA que arranca ARMADO (ficheiro esquecido de uma paragem
// anterior) ficava calado a nao negociar e o operador procurava o defeito no
// sitio errado. Publica sempre, mesmo quando LIVRE, porque "LIVRE" e a
// informacao que autoriza confiar no silencio seguinte.
   if(AccountLogGatePodeImprimir("killswitch_arranque", XAI_KS_LOG_SEC))
      Print("[KILL SWITCH] estado no arranque | ", CKillSwitch::Estado());

   // v1.2.278 (P1.3761): se a sessao anterior foi parada pelo interruptor
   // AUTOMATICO, o motivo fica em disco e passa a ser publicado aqui. Sem
   // esta linha, o unico registo do que aconteceu morria no reinicio.
   // v1.2.316 (P1.3809): publicado uma vez por relatorio, com idade e
   // vigencia. Um relatorio de dois dias atras nao pode afirmar bloqueio.
   CKillSwitch::PublicarRelatorioAnterior();

//------------------------------------------------
// ETAPA MCP - SERVIDOR MCP (Model Context Protocol)
//------------------------------------------------
   if(EnableMCPServer)
     {
      // P2.16 (03/11/2026): o token literal esteve versionado em Core/Config.mqh
      // (publico no GitHub) e o servidor MCP embutido arrancava com ele nos 15
      // graficos - medido em "[MCP] servidor ativo | metodos=7/7 ..." as 21:44:59.
      // O codigo deixa de ter segredo (input privado do grafico) e o valor antigo
      // e recusado aqui, sem depender de reconfigurar os 15 graficos a mao.
      if(MCPServerToken == "xau-mcp-local-2026")
        {
         if(AccountLogGatePodeImprimir("mcp_publico", 3600))
            Print("[MCP] DESATIVADO | token literal publico recusado | ",
                  "defina um token privado no input MCPServerToken");
        }
      else
        {
         string mcpOrigem = "";
         const string mcpToken = MCPResolveToken(MCPServerToken, mcpOrigem);

         MCPServer.Init(mcpToken);
         if(MCPServer.IsEnabled())
           {
            if(AccountLogGatePodeImprimir("mcp", 3600))
               Print("[MCP] servidor ativo | metodos=", MCPServer.SelfTest(), " | token de ", mcpOrigem);   // P2.08: prova de vida
           }
         else
           {
            if(AccountLogGatePodeImprimir("mcp_fail", 3600))
               Print("[MCP] nao arrancou | ", mcpOrigem);
           }
        }
     }

//------------------------------------------------
// ETAPA 10 - PRODUCTION + VALIDATION CHECKLISTS
//------------------------------------------------

   CProductionChecklist::Init();
   // v1.2.260 (02/12/2026) - P1.3685: o Run() e ValidationChecklistRun() sairam
   // daqui para o primeiro tick valido (ver OnTick). Init() fica: nao julga nada.

   if(EnableBackupManager)
     {
      CBackupManager::Init();
     }

   if(EnableReplay)
     {
      if(ReplayEngineInit())
        {
         if(ReplaySymbolFilter != "")
            ReplayEngineSetSymbolFilter(ReplaySymbolFilter);

         Print("[REPLAY] MODO REPLAY ATIVO | trades reais BLOQUEADOS | origem=", ReplayEngineSource());
        }
      else
        {
         Print("[REPLAY] Falha ao inicializar replay (operacao normal)");
        }
     }
   return true;
  }

//+------------------------------------------------------------------+
//|                                                                  |
//+------------------------------------------------------------------+
void ShutdownModules()
  {
   ReleaseTrendFilter();

   ReleaseATR();

   ReleaseADX();

   ReleaseRSI();

   ReleaseMTF();

// v1.2.1: libera handles cacheados do SignalCore
   ReleaseSignalHandles();
   SignalCoreV2Release();   // libera handles do modulo paralelo
   EAHeartbeatWrite("STOPPED");

   DataLoggerClose();

   AIClientShutdown();

   CloseTradeLogger();

   CDatabaseManager::Disconnect();

   if(EnableMCPServer)
      MCPServer.LogRequest("SHUTDOWN", true);

   ShutdownSystem();
  }

//+------------------------------------------------------------------+
//|                                                                  |
//+------------------------------------------------------------------+
void UpdatePerformance()
  {
//==================================================
// PERFORMANCE UPDATE
//
// NAO chama ProcessClosedTrades() aqui.
//
// O registro de trades fechados e responsabilidade
// exclusiva de OnTradeTransaction() (evento por deal),
// evitando duplicidade em RegisterTradePerformance().
//
// Antes, ProcessClosedTrades() reprocessava as ultimas
// 24h a cada tick, somando o mesmo profit multiplas
// vezes e inflando DailyProfit / ConsecutiveWins /
// ConsecutiveLosses.
//==================================================

   DailyProfit =
      AccountInfoDouble(
         ACCOUNT_PROFIT
      );

   double equity =
      AccountInfoDouble(
         ACCOUNT_EQUITY
      );

// v1.2.204 (11/11/2026) - P1.3608: o pico de equity passa a ser
// INTRADIARIO de facto, medido pelo dia do SERVIDOR.
//
// MEDIDO: o `Files\Data\XAU_AI_PRO_session.csv` de 11/11 continha
// `113568614;2026.11.11;0;0;0;15160.94;...` - pico 15 160,94 com a conta em
// 12 610,68 e ZERO trades no dia - e o `forward-gate.ps1` publicava 16,82 por
// cento de drawdown que nunca existiu, enquanto o proprio motor de risco
// (`risk.drawdown_pct` do `system_status.json`) dizia 0,00. O pico de 10/11
// atravessou a meia-noite do servidor dentro de uma instancia que nunca
// reiniciou e o `SessionStateStore()` gravou-o com a data de HOJE; o
// `SessionStateLoad()` so rejeita dia DIFERENTE, logo o valor passou a ser
// herdado por todas as instancias que recarregassem. Nada o resetava:
// `ResetDaily()` em Management\DailyRisk.mqh e' um corpo vazio que nenhuma
// fonte chama, e o `PeakEquity` so era inicializado no `OnInit`.
//
// Aqui o dia do servidor e' comparado a cada tick. Quando muda, o pico
// recomeca no equity actual, que e' a definicao de pico intradiario.
// Nao altera limite, lote, regra de entrada ou de saida, alvo, stop, spread,
// preco ou parametro de risco: muda apenas de que dia e' o pico.
   static int sPeakDayKey = 0;
   MqlDateTime dtPico;
   TimeToStruct(TimeCurrent(), dtPico);
   int diaPico = dtPico.year * 1000 + dtPico.day_of_year;

   if(sPeakDayKey == 0)
     {
      // primeira leitura desta instancia: adopta o dia e NAO mexe no pico,
      // porque o `SessionStateRestore()` pode ter herdado o pico de HOJE.
      sPeakDayKey = diaPico;
     }
   else if(sPeakDayKey != diaPico)
     {
      if(PeakEquity > 0.0 && AccountLogGatePodeImprimir("peak_day_reset", 600))
         Print("[PEAK] RESET DIARIO | dia=", IntegerToString(diaPico),
               " | pico_anterior=", DoubleToString(PeakEquity, 2),
               " | equity=", DoubleToString(equity, 2),
               " | o pico e' intradiario (dia do SERVIDOR)");

      sPeakDayKey = diaPico;
      PeakEquity  = equity;
     }
   if(equity > PeakEquity)
      PeakEquity = equity;

   if(PeakEquity > 0.0)
     {
      CurrentDrawdown =
         (
            (PeakEquity - equity)
            /
            PeakEquity
         )
         * 100.0;
     }
   else
     {
      CurrentDrawdown = 0.0;
     }
  }

//+------------------------------------------------------------------+
//|                                                                  |
//+------------------------------------------------------------------+
void UpdateSafety()
  {
   CSafetyManager::UpdateStats();

   CCircuitBreaker::Run();

   CRecoveryManager::Run();
  }

//+------------------------------------------------------------------+
//|                                                                  |
//+------------------------------------------------------------------+
// F4/1.2: retorna TRUE apenas com progresso REAL (nova vela detectada),
// para que HealthMonitorProgress seja chamado somente com avance verificado.
bool UpdateDataset()
  {
   if(!EnableDataset)
      return false;

   datetime candle =
      iTime(
         _Symbol,
         PERIOD_CURRENT,
         0
      );

   if(candle==LastDatasetBar)
      return false;   // sem nova vela => sem progresso

   // v1.2.260 (02/12/2026) - P1.3685: o marcador avanca aqui, antes do trinco:
   // um ciclo perdedor nao e' retentado (ver o comentario no fim da funcao).
   LastDatasetBar=candle;




   int total=TotalSymbols();

   // v1.2.260 (02/12/2026) - P1.3705: o trinco do dataset passa a ser
   // adquirido UMA vez por ciclo, nao uma vez por registo. Com 12 simbolos a
   // espera maxima dentro do OnTick cai de 12x1 s para 1x2 s - era isto que
   // fazia o HealthMonitor acusar "timeout de tick | Seconds=16" as 23:26:25
   // de 02/12/2026. Se ao fim de 2 s o trinco continuar noutra instancia, o
   // ciclo desta e descartado sem retentativa (regra do P1.3704: um registo
   // perdido e melhor do que um dataset corrompido). Quem tem o trinco grava os
   // 12 simbolos de uma vez, logo este ciclo nao deixa buraco no dataset.
   if(!DataLoggerBeginCycle())
     {
      if(AccountLogGatePodeImprimir("dataset_ciclo_ocupado_"+_Symbol, 300))
         Print("[DATA] TRINCO OCUPADO | ciclo descartado | ", _Symbol, " | registos=", IntegerToString(total), " | gravado por quem tinha o trinco");

      return false;   // a vela ja foi gravada por quem tinha o trinco
     }

   for(int i=0;i<total;i++)
     {
      string symbol=
         GetTradeSymbol(i);

      if(symbol!="")
         SaveMarketData(symbol);
     }

   DataLoggerEndCycle();

   // v1.2.260 (02/12/2026) - P1.3685: NAO retentar a vela depois de o trinco
   // sair. Medido as 23:50: quem tem o trinco grava os 12 simbolos de uma vez,
   // logo o ciclo perdedor nao deixa buraco. Repetir a mesma vela duplicava
   // linhas no dataset (4 medidas as 04:45:00), porque o guarda por simbolo
   // (dlLastClosedBars) e' so em memoria e nao ve o que outra instancia gravou.


   return true;   // nova vela processada => progresso real do pipeline
  }

//+------------------------------------------------------------------+
//|                                                                  |
//+------------------------------------------------------------------+
void UpdateDashboard()
  {
   if(!EnableDashboard)
      return;

   DashboardUpdate();
  }

//+------------------------------------------------------------------+
//|                                                                  |
//+------------------------------------------------------------------+
bool CheckTradingConditions()
  {
   if(!TradingEnabled)
      return false;

   if(!CheckEquityProtection())
      return false;

   if(!CSafetyManager::CheckAll())
      return false;

   if(!CCircuitBreaker::CanTrade())
      return false;

   return true;
  }

// FUNCOES AUXILIARES AUSENTES
//==================================================

// Processa trades fechados para atualizar performance
void ProcessClosedTrades()
  {
   datetime from = TimeCurrent() - 86400; // ultimas 24h
   if(!HistorySelect(from, TimeCurrent()))
      return;

   int deals = HistoryDealsTotal();
   for(int i = 0; i < deals; i++)
     {
      ulong deal = HistoryDealGetTicket(i);
      if(deal == 0)
         continue;

      if(HistoryDealGetInteger(deal, DEAL_ENTRY) != DEAL_ENTRY_OUT)
         continue;

      if(HistoryDealGetInteger(deal, DEAL_MAGIC) != MagicNumber)
         continue;

      double profit = HistoryDealGetDouble(deal, DEAL_PROFIT);
      RegisterTradePerformance(profit);
     }
  }

// Atualiza o estado do cliente IA (fallback local)
void UpdateAIStatus()
  {
// IA local - apenas mantem o estado atualizado
   if(EnableAIFilter)
     {
      AIReady = AIClientConnected();
      AIStatus = AIReady ? "ONLINE" : "OFFLINE";
     }
  }

// v1.2.10: grava trades do dia, sequencia e pico de equity (por conta e dia)
void SessionStateStore()
{
   static datetime g_lastSessionSave=0;
   datetime agoraSession=TimeCurrent();

   if(g_lastSessionSave>0 && (agoraSession-g_lastSessionSave)<300)
      return;

   g_lastSessionSave=agoraSession;

   if(!EnableSessionStatePersistence)
      return;

   EASessionState st;

   st.tradesToday   = TradesToday;
   st.consecWins    = ConsecutiveWins;
   st.consecLosses  = ConsecutiveLosses;
   st.peakEquity    = PeakEquity;

   if(!SessionStateSave(st))
      return;

   EASessionState chk;

   if(SessionStateLoad(chk))
     {
      // v1.2.83 (02/11/2026) - P1.70: MEDIDO no Logs de 02/11 - 3 181 linhas
      // "[SESSION] estado salvo" (2,3 por cento do journal), 16 instancias a
      // repetir a MESMA linha (trades=1 | W=0 | L=0 | pico=12535.64) a cada
      // 5 minutos. Agora so imprime quando o resumo MUDA, com heartbeat de
      // 30 min para se saber que a gravacao continua viva.
      static string   sUltimoResumoSession = "";
      static datetime sUltimoLogSession    = 0;
      string resumoSession = SessionStateSummary(chk);
      datetime agoraSessao = TimeCurrent();
      // P1.73: MEDIDO - 16 instancias imprimiam o MESMO "estado salvo" (no
      // rollover de 03/11 foram 12 linhas iguais em 40 s). A condicao passou
      // a incluir a janela por CONTA: 1 linha a cada 10 min no maximo.
      bool sessaoQuerLog = (resumoSession != sUltimoResumoSession || (agoraSessao - sUltimoLogSession) >= 3600);

      if(sessaoQuerLog && AccountLogGatePodeImprimir("session", 600))
        {
         sUltimoResumoSession = resumoSession;
         sUltimoLogSession    = agoraSessao;
         Print("[SESSION] estado salvo | ",resumoSession);
        }
     }
}

// v1.2.10: restaura o estado da sessao. PeakEquity so herda o pico do MESMO
// dia; em dia novo o pico recomeca no equity atual (drawdown e intradiario).
void SessionStateRestore()
{
   EASessionState st;

   if(!SessionStateLoad(st))
   {
      SessionStateStore();
      return;
   }

   TradesToday       = st.tradesToday;
   ConsecutiveWins   = st.consecWins;
   ConsecutiveLosses = st.consecLosses;

// v1.2.204 (11/11/2026) - P1.3608: o pico herdado do ficheiro tem de ser
// coerente com o pico do DIA que o RiskHub mantem por GlobalVariable
// (`XAI_PRO_RH_PEAK_<ano*1000+dia>`, chaveado pelo dia e autolimpante), que e'
// o que o motor de risco usa em `GetDrawdownPercent()`. O ficheiro de sessao
// guarda o `PeakEquity` em memoria, e em 11/11 guardou um pico de 10/11 com a
// data de hoje (15 160,94 com a conta em 12 610,68 e zero trades). Uma
// diferenca acima de 1 por cento entre os dois picos nao e' ruido de leitura:
// e' contaminacao de outro dia. Nesse caso o pico recomeca no equity actual e
// o valor do ficheiro e' recusado, com o motivo publicado.
// Nao altera limite, lote, regra de entrada ou de saida, alvo, stop, spread,
// preco ou parametro de risco: o pico do RiskHub, que e' o que bloqueia,
// fica intocado.
   if(st.peakEquity > PeakEquity)
     {
      double picoDoDia = GetDailyPeakEquity();

      if(picoDoDia <= 0.0 || st.peakEquity <= picoDoDia * 1.01)
        {
         PeakEquity = st.peakEquity;
        }
      else
        {
         if(AccountLogGatePodeImprimir("session_peak_reject", 600))
            Print("[SESSION] pico do ficheiro RECUSADO | ficheiro=",
                  DoubleToString(st.peakEquity, 2),
                  " | pico_do_dia(RiskHub)=", DoubleToString(picoDoDia, 2),
                  " | equity=", DoubleToString(AccountInfoDouble(ACCOUNT_EQUITY), 2),
                  " | diferenca acima de 1 por cento: o pico e' intradiario e recomeca no equity");
        }
     }

   if(LogInicioDetalhe()) Print("[SESSION] estado restaurado | ",SessionStateSummary(st),
         " | pico_atual=",DoubleToString(PeakEquity,2));
}

// Salva as estatisticas de performance em arquivo
void PerformanceSave()
  {
   // v1.2.124 (03/11/2026) - P2.16: MEDIDO por leitura de codigo no varrimento
   // de FileOpen com FILE_WRITE: este era o ULTIMO ponto do EA sem partilha.
   // O ficheiro XAU_AI_PRO_stats.csv esta em Files (pasta comum a todas as
   // instancias do terminal) e e reescrito por cada grafico, logo a abertura
   // em corrida devolvia 5004 e a funcao saia em silencio sem gravar. Passa a
   // pedir FILE_SHARE_READ | FILE_SHARE_WRITE e a repetir 3x com Sleep(10),
   // que e o mesmo padrao ja usado no AuditLog, no SystemStatus e no
   // BackupManager. Nenhum contador, limite, regra de entrada ou de saida,
   // lote, spread, alvo, precificacao ou parametro de risco muda: muda apenas
   // se a gravacao deste retrato de estatisticas consegue abrir o ficheiro.
   int handle = INVALID_HANDLE;

   for(int tentativaStats = 0; tentativaStats < 3; tentativaStats++)
     {
      handle = FileOpen("XAU_AI_PRO_stats.csv",
                        FILE_WRITE | FILE_CSV | FILE_ANSI |
                        FILE_SHARE_READ | FILE_SHARE_WRITE, ',');

      if(handle != INVALID_HANDLE)
         break;

      Sleep(10);
     }

   if(handle == INVALID_HANDLE)
      return;

   FileWrite(handle, "metric,value");
   FileWrite(handle, "TradesToday", TradesToday);
   FileWrite(handle, "ConsecutiveWins", ConsecutiveWins);
   FileWrite(handle, "ConsecutiveLosses", ConsecutiveLosses);
   FileWrite(handle, "DailyProfit", DoubleToString(DailyProfit, 2));
   FileWrite(handle, "PeakEquity", DoubleToString(PeakEquity, 2));
   FileWrite(handle, "CurrentDrawdown", DoubleToString(CurrentDrawdown, 2));
   FileClose(handle);
  }

//==================================================
// ON INIT
//==================================================

//+------------------------------------------------------------------+
//|                                                                  |
//+------------------------------------------------------------------+
//+------------------------------------------------------------------+
//| P1.3821 - TOKEN DO COPILOT: INPUT OU FICHEIRO PRIVADO            |
//|                                                                  |
//| O CopilotHubToken era o unico segredo deste EA que ainda vivia em |
//| texto claro no .chr do grafico, que e' o que o P1.3818 corrigiu    |
//| para o token do MCP. O padrao passa a ser o mesmo:                |
//|   MQL5\Files\XAU_AI_PRO\secrets.d\copilot_token.txt               |
//| (uma linha, 8+ caracteres; Files/XAU_AI_PRO esta' no .gitignore).  |
//| Precedencia: input com 8+ caracteres, senao o ficheiro. O journal  |
//| publica a ORIGEM e o comprimento, nunca o valor.                   |
//+------------------------------------------------------------------+
#define COPILOT_TOKEN_FILE    "XAU_AI_PRO\\secrets.d\\copilot_token.txt"
#define COPILOT_MIN_TOKEN_LEN 8

string CopilotTokenEfetivo(string &origem)
{
   origem = "";

   if(StringLen(CopilotHubToken) >= COPILOT_MIN_TOKEN_LEN)
     {
      origem = "input CopilotHubToken (" + IntegerToString(StringLen(CopilotHubToken)) +
               " caracteres)";
      return(CopilotHubToken);
     }

   // MCPLoadTokenFromFile (Core/MCPServer.mqh, P1.3818) ja' remove espacos,
   // CR/LF e o BOM UTF-8 que o Notepad grava por omissao, e exige o mesmo
   // minimo de 8 caracteres - logo os dois canais seguem o mesmo contrato.
   string doFicheiro = "";
   if(MCPLoadTokenFromFile(COPILOT_TOKEN_FILE, doFicheiro))
     {
      origem = "ficheiro MQL5\\Files\\" + COPILOT_TOKEN_FILE + " (" +
               IntegerToString(StringLen(doFicheiro)) + " caracteres)";
      return(doFicheiro);
     }

   origem = "sem token valido: input com " + IntegerToString(StringLen(CopilotHubToken)) +
            " caracteres e ficheiro MQL5\\Files\\" + COPILOT_TOKEN_FILE + " ausente ou ilegivel";
   return("");
}

int OnInit()
  {
   // v1.2.87 (02/11/2026) - P1.74: eram 9 linhas (3 separadores + 6 campos)
   // por arranque, 144 num reload dos 16 graficos. Passam a UMA linha.
   Print("[START] XAU_AI_PRO v", EA_VERSION_STRING,
         " | conta=", AccountInfoInteger(ACCOUNT_LOGIN),
         " | ", AccountInfoString(ACCOUNT_COMPANY), "/", AccountInfoString(ACCOUNT_SERVER),
         " | simbolo=", _Symbol,
         " | saldo=", DoubleToString(AccountInfoDouble(ACCOUNT_BALANCE),2),
         " | equity=", DoubleToString(AccountInfoDouble(ACCOUNT_EQUITY),2));

   // 11/11/2026 (P0): o journal dizia "Risco=60.00 USD" e nao dizia de onde
   // vinha. Passa a publicar no arranque a regra de risco em vigor. Nao
   // decide nada e nao altera limite nenhum.
   DeclararRegimeDeRisco();
   // v1.2.340 (17/12/2026) - R2: retrato do portao de expectancia medida no
   // arranque, permita ou bloqueie. Prova positiva/negativa sem depender de
   // uma entrada acontecer: o veredicto sai com os numeros que o sustentam.
   EdgeGateDescribe(_Symbol);

   // v1.2.295 (09/12/2026) - P1.3789: NENHUMA INSTANCIA DIZIA QUAL LISTA DE
   // SIMBOLOS ESTAVA EM VIGOR, e por isso o ETHUSD ficou bloqueado sem uma
   // unica linha a explicar por que. MEDIDO em 09/12/2026 09:21:00 no grafico
   // do ETHUSD: "[RISK] SIMBOLO FORA DA LISTA | ETHUSD | permitidos=BTCUSD |
   // nenhuma ordem enviada" - o grafico do ETH nao podia abrir ETH. A recusa
   // existia, mas so aparecia no instante em que ja havia sinal (DiagGate 3600
   // s); quem olhasse para o arranque nao via nada de errado. Passa a publicar
   // a lista efectiva no arranque, ao lado da regra de risco. Nao decide nada.
   PrintFormat("[ALLOWLIST] simbolo_do_grafico=%s | pode_executar=%s | lista_em_vigor=%s",
               _Symbol,
               (SymbolAllowedToTrade(_Symbol) ? "SIM" : "NAO"),
               (TradeSymbolAllowlist == "" ? "(vazia - sem restricao)" : TradeSymbolAllowlist));

   // v1.2.192 (10/11/2026) - P1.3520: o estado de permissao POR GRAFICO passa a
   // ser legivel no instante em que muda. MEDIDO em 10/11/2026 nos 15 graficos:
   // quatro instancias perderam MQL_TRADE_ALLOWED em reinicios com motivo=7
   // (REASON_TEMPLATE) - XAUUSD 10:02:57, USDCOP 10:10:05, USDCAD 10:27:05,
   // USDRUB 10:29:26. O journal so deixou ver o estado de cada uma por sorte,
   // porque a linha que o publica e' filtrada por CONTA: [TRADE BLOCK] PROGRAMA
   // sem permissao passa por AccountLogGatePodeImprimir("tradeblock_nova",120)
   // quando a causa e' nova e por ("tradeblock",3600) depois - ou seja, 15
   // graficos sem o bit produzem no maximo 1 linha/2 min e, com a causa ja'
   // conhecida, 1 linha/HORA para a conta inteira. E o [STATUS] com [PERM] exige
   // EnableVerboseDebug e espera LOG_JANELA_SESSAO_SEC (12 h) na primeira
   // impressao. Medido as 10:44 com EQUIPE/tools/perm-sweep.ps1: 1 LIGADO,
   // 7 DESLIGADO, 7 DESCONHECIDO, com leituras de 12 a 95 min - todas anteriores
   // ao reinicio das 10:37, ou seja o estado real da frota era ilegivel.
   // Correcao: o OnInit publica o veredicto DESTA instancia, sem throttle. O
   // OnInit corre em TODOS os reinicios e reaplicacoes de template, que e'
   // exactamente quando o bit se perde, logo sao 15 linhas por reinicio e
   // nenhuma em rotina. Nao decide nada: le o mesmo Core/TradeGate.mqh que
   // decide, e neste ponto o EA ainda nao abriu, fechou ou alterou nada.
   Print("[PERM] ", _Symbol, " | ", CTradeGate::Bits(),
         " | veredicto=", (int)CTradeGate::Evaluate(),
         " | suite=", (int)CTradeGate::EvaluateSuite(),
         " | ", (CTradeGate::Ok() ? "PODE NEGOCIAR nesta instancia"
                                  : CTradeGate::Cause(CTradeGate::Evaluate())));

   // P1.3590 (v1.2.194): a mesma pergunta que o [PERM] acabou de responder,
   // agora gravada num ficheiro por simbolo. Forcada no arranque, porque e'
   // aqui que o bit se perde: 15 graficos a reiniciar sem permissao deixam de
   // ser um facto invisivel no journal e passam a ser 15 linhas datadas.
   CPermState::Publish(_Symbol, (int)CTradeGate::Evaluate(), "init", true);

   // v1.2.95 (02/11/2026) - P1.83: o logger de ficheiro nunca era aberto
   // porque LoggerInit() nao era chamado em lado nenhum. Medido no journal
   // de 02/11: 1 366 linhas "[LOGGER OFFLINE]" e 284 registos importantes
   // descartados so na ultima hora. Passa a abrir AGORA, com ficheiro por
   // grafico (symbol+period), e o fallback deixa de ser o caminho normal.
   LoggerInit();

   trade.SetExpertMagicNumber(MagicNumber);
   trade.SetDeviationInPoints(Slippage);
   // v1.2.55 (P1.32): o CTrade da biblioteca standard imprime em INFO cada
   // OrderSend/modify e cada 'position modified'. Medido no run 1 287 596 linhas:
   // 32 505 + 13 187 = 45 692 linhas (3,55 por cento) que repetem o que o proprio
   // EA ja registra com o retcode. Aqui so ficam os ERROS da biblioteca; nenhuma
   // regra de execucao muda, so a verbosidade.
   trade.LogLevel(LOG_LEVEL_ERRORS);

   //==================================================
   // v1.2.273 (07/12/2026) - P1.3743: AS GUARDAS DE ENTRADA SOBREVIVEM A RECARGA
   //
   // MEDIDO em 07/12/2026 (Q-213): o latch por vela, a porta de abertura e o
   // intervalo minimo por simbolo viviam SO em GlobalVariable, que o cliente
   // apaga no instante em que o programa sai do grafico. A frota recarregou 23
   // vezes num dia (P1.3746) - 23 janelas com o anti-duplicacao vazio. Na
   // primeira delas sairam tres ordens reais BUY 0.05 na MESMA vela M5 de
   // SOLUSD em 101 s (-0,71 USD).
   // Aqui o que esta em disco volta a ser semeado antes do primeiro tick.
   // Nao muda limite, lote, alvo, stop, spread, preco, RR nem risco: so repoe
   // guardas que ja existiam e que a recarga apagava.
   //==================================================
   Print("[GATE] vela de referencia | LatchTF=", EnumToString(LatchTF),
         " | segundos=", PeriodSeconds(LatchTF),
         " | intervalo minimo=", MinSecondsBetweenTradesPerSymbol, "s");

   GateStateRestoreAll(LATCH_PREFIX, OPENCLAIM_PREFIX, LASTTRADE_PREFIX,
                       (long)AccountInfoInteger(ACCOUNT_LOGIN));

   // P1.3644 - o canal remoto passa a declarar no arranque se esta ARMADO.
   // Sem esta linha, EnableCopilotHub=false, token vazio e hub calado produzem
   // o mesmo journal mudo, e o dono nao tem como saber qual dos tres e'.
   // O token NUNCA e' impresso: so o comprimento, que basta para provar que
   // foi colado e que nao foi truncado.
   // v1.2.291 (09/12/2026) - P1.3785: "ligado=SIM" era o INPUT EnableCopilotHub e
   // nao o canal. CopilotHubPoll() sai em "StringLen(copilotTok) < 8" (P1.3821: o
   // token resolvido) antes de qualquer WebRequest, e o journal publicava "ligado=SIM | token=ausente" (medido
   // 09/12/2026 08:32:47.460 e .573): canal armado que nao puxa nada. Passa a declarar
   // o input, o token e um veredicto efetivo=, que e o unico que diz se a ponte esta no ar.
   string copTokOrigem = "";
   string copTok = CopilotTokenEfetivo(copTokOrigem);

   Print("[COPILOT] canal | input EnableCopilotHub=", (EnableCopilotHub ? "SIM" : "NAO"),
         " | token=", (StringLen(copTok) >= COPILOT_MIN_TOKEN_LEN
                       ? "presente(" + IntegerToString(StringLen(copTok)) + ")"
                       : "ausente"),
         " | origem=", copTokOrigem,
         " | efetivo=", (!EnableCopilotHub
                           ? "NAO (input desligado: nada e puxado)"
                           : (StringLen(copTok) < COPILOT_MIN_TOKEN_LEN
                              ? "NAO (sem token de 8+ caracteres: nenhum poll sai da maquina)"
                              : "SIM (consulta a fila com x-token)")),
         " | url=", CopilotHubUrlEfetiva(),
         " | acoes=BUY,SELL,AI_ENTRY,CLOSE_ALL,PING,STATUS");

   ForwardFileInit(); // ETAPA 13: abre CSV de sesion de forward test (FILE_COMMON)

// ETAPA 15.6: EventEmitter (canal oficial de eventos)
   EventInit();
   // v1.2.233 - P1.3664: no arranque os dois marcadores de sistema esperam ate
   // ~6 s pelo lock (EV_LOCK_RETRIES_INIT). MEDIDO no arranque de 21:19: com 1,2 s
   // de paciencia, GOLD, BTCUSD e EURUSD perderam SYSTEM_START e FORWARD_TEST_START
   // porque o lock estava ocupado por outro grafico - e sao exactamente as linhas com
   // que o agregador Python segmenta o forward. Fora do arranque volta a 1,2 s.
   EventLockPatience(EV_LOCK_RETRIES_INIT);
   EventSystemStart("mode=live chart=" + _Symbol);
   EventForwardStart("forward test ativo");
   EventLockPatience(EV_LOCK_RETRIES);

   if(!InitializeModules())
     {
      Print("ERRO: Falha ao inicializar modulos.");
      return INIT_FAILED;
     }

   // v1.2.37 P1.10: publica no journal o que o guarda de conta REAL esta a fazer.
   // v1.2.261 (02/12/2026) - P1.3691: o ATR passa a ser pre-aquecido AQUI,
   // antes do primeiro OnTick. Medido no journal das 13:09-14:45 de 02/12:
   // o primeiro ciclo depois do reload decidia com ATR a zero e pagava o
   // aquecimento em [VALIDATION] BLOCK. Cria o handle e faz a primeira
   // leitura com orcamento limitado (3 s), o simbolo do grafico primeiro.
   // Nao decide nada e nao altera nenhum limite nem parametro de risco.
   ATRPreWarmSymbols(Symbols + "," + _Symbol);

   RealGuardLogBanner();
   PeakEquity = AccountInfoDouble(ACCOUNT_EQUITY);
   // v1.2.10: recupera trades do dia, sequencia e PICO de equity do mesmo dia
   SessionStateRestore();
   // v1.2.255 (01/12/2026) - P1b-4: o arranque passa a consultar o freio.
   // MEDIDO em 01/12/2026 10:52:32: 13 instancias fizeram OnInit com
   // g_streakBrakeUntil=0 e a primeira entrada pos-reinicio (USDSGD, 26 s
   // depois) nao consultou historico nenhum. Sem esta chamada o reinicio de
   // terminal e' o SEGUNDO caminho silencioso para dentro da pausa.
   g_streakFileAt = 0;
   g_streakScanAt = 0;
     {
      datetime ateInit  = 0;
      int      perdInit = 0;

      if(StreakStateLoad(ateInit, perdInit))
        {
         g_streakBrakeUntil = ateInit;
         ConsecutiveLosses  = perdInit;
         g_streakWasArmed   = true;
        }

      StreakBrakeRecompute();
      g_streakScanAt = TimeCurrent();

      Print("[STREAK] estado no arranque | perdas seguidas=", ConsecutiveLosses,
            " | pausa ate ",
            (g_streakBrakeUntil > 0 ? TimeToString(g_streakBrakeUntil, TIME_DATE|TIME_MINUTES)
                                    : "nenhuma"));
     }
//------------------------------------------------
// F2.9 (v1.2.179) - FONTE UNICA do limite de frescura
//------------------------------------------------
// EnableStaleDataGuard/MaxSymbolTickAgeSec ja eram as inputs do
// SymbolDataFresh() do MarketScanner. O guarda do OnTick/OnTimer passa a
// ler as MESMAS, em vez de carregar 120 s escondidos no codigo: uma
// pergunta, uma resposta. Sem esta chamada o guarda usa o valor de recurso.
   CStalenessGuard::Configurar(EnableStaleDataGuard, MaxSymbolTickAgeSec);
   EventSetTimer(30);   // executa a cada 30 segundos

   SystemInitialized = true;

   // Ponte app -> EA: recupera o ultimo request_id processado, para um
   // comando nao ser reexecutado depois de reattach. Inerte se desligada.
   ExternalBridgeInit();

   if(LogSessaoPodeImprimir("init_pronto_" + _Symbol))
   Print("[INIT] pronto | simbolo=", _Symbol, " | timer=30s");


   return INIT_SUCCEEDED;
  }


//==================================================
// ON TICK
//==================================================

//==================================================
// THROTTLE DE LOG (v1.2.0)
// Evita spam de "[TRADE BLOCK]" no OnTick.
//==================================================
datetime g_lastBlockPrint = 0;

//+------------------------------------------------------------------+
//| v1.2.81 (02/11/2026) - P1.68: journal legivel, sem repeticao.      |
//| O gate antigo deixava sair o MESMO [TRADE BLOCK] 1x/60 s por       |
//| grafico: medido no Logs de 02/11, 7 272 linhas com a mesma causa.  |
//| Agora a CAUSA e a chave: causa nova imprime na hora, causa igual   |
//| sai 1x/10 min. Nao decide nada, so decide se a linha volta a sair. |
// v1.2.85 (02/11/2026) - P1.72: MEDIDO na janela 17:40-18:44 do Logs de
// 02/11 (872 linhas): 117 eram ESTA linha com a MESMA causa, 16 instancias
// a 1/10 min. O bit por programa nao se cura sozinho e a causa ja sai por
// inteiro, logo a janela passou a 1x/hora: 117/h -> ~19/h. Causa NOVA
// continua a sair na hora. Decide apenas se a linha volta a ser escrita.
//+------------------------------------------------------------------+
string   g_lastBlockCausa     = "";
datetime g_lastBlockCausaHora = 0;

bool AllowBlockPrintCausa(string causa)
  {
   datetime agora = TimeLocal();
   if(causa != g_lastBlockCausa)
     {
      g_lastBlockCausa     = causa;
      g_lastBlockCausaHora = agora;
      g_lastBlockPrint     = agora;
      // P1.73: causa NOVA continua a sair na hora, mas so uma vez por CONTA
      // a cada 2 min - o reload dos 16 graficos escrevia a mesma causa 16x.
      return AccountLogGatePodeImprimir("tradeblock_nova", 120);
     }
   if(agora - g_lastBlockCausaHora >= 3600)
     {
      g_lastBlockCausaHora = agora;
      g_lastBlockPrint     = agora;
      // P1.73: MEDIDO - a 1x/hora POR INSTANCIA o journal voltava a ter 16
      // linhas/hora com o MESMO texto (16 graficos). A janela passou a ser
      // por CONTA: 1 linha/hora no total.
      return AccountLogGatePodeImprimir("tradeblock", 3600);
     }
   return false;
  }

//+------------------------------------------------------------------+
//| JournalOneLine: colapsa um retrato multi-linha numa linha so.     |
//| Usado pelos retratos periodicos (STATUS e HEALTH) para que o      |
//| journal tenha os MESMOS numeros em 1 linha em vez de 14 ou 20.    |
//+------------------------------------------------------------------+
string JournalOneLine(string texto)
  {
   StringReplace(texto, "\r\n", " | ");
   StringReplace(texto, "\n", " | ");
   StringReplace(texto, "\r", " | ");
   for(int i = 0; i < 8; i++)
      StringReplace(texto, " |  | ", " | ");
   for(int i = 0; i < 8; i++)
      StringReplace(texto, "| |", "|");
   return texto;
  }

// v1.2.287 (09/12/2026) - P1.3780: o journal do expert CORTA a mensagem.
// MEDIDO em 09/12/2026 07:08-07:10 na conta demo 1302510369: as linhas
// [STATUS] e [HEALTH] saem com EXACTAMENTE 511 caracteres e a meio da
// palavra, sem avisar, e perdem os ultimos campos (Last Quality, DecisionLog).
// JournalFit corta em 500 e ACRESCENTA que cortou; o fim perdido deixa de ser
// invisivel.
#define JOURNAL_LINE_MAX 500
#define JOURNAL_CUT_TAG  " ... [CORTADO]"

string JournalFit(string linha)
  {
   if(StringLen(linha) <= JOURNAL_LINE_MAX)
      return linha;
   int mantem = JOURNAL_LINE_MAX - StringLen(JOURNAL_CUT_TAG);
   if(mantem < 0)
      mantem = 0;
   return StringSubstr(linha, 0, mantem) + JOURNAL_CUT_TAG;
  }

//+------------------------------------------------------------------+
//|                                                                  |
//+------------------------------------------------------------------+
bool AllowBlockPrint()
  {
   datetime now = TimeCurrent();
   if(now - g_lastBlockPrint >= 60)
     {
      g_lastBlockPrint = now;
      return true;
     }
   return false;
  }

//==================================================
// COPILOT HUB -> EA (Adaptador do Cloud MCP Hub)
// v1.2.192 - a ordem do Copilot e executada pelo proprio EA, via
// CExecutionEngine (RiskCenter unico gate de risco). O AdaptadorCopilot
// separado foi removido; este modulo e a mesma ponte dentro do robao.
//==================================================

#define COPILOT_HUB_TIMEOUT_MS 10000

string CopilotJsonGet(string json, string chave)
{
   string busca = "\"" + chave + "\"";
   int inicio = StringFind(json, busca);
   if(inicio < 0)
   {
      return("");
   }
   int pos = StringFind(json, ":", inicio);
   int fim = StringFind(json, ",", pos);
   if(fim < 0)
   {
      fim = StringFind(json, "}", pos);
   }
   if(fim < 0)
   {
      fim = StringLen(json);
   }
   int inicioValor = pos + 1;
   int fimValor = fim;
   while(inicioValor < fimValor && StringSubstr(json, inicioValor, 1) == " ")
   {
      inicioValor++;
   }
   while(fimValor > inicioValor && StringSubstr(json, fimValor - 1, 1) == " ")
   {
      fimValor--;
   }
   string valor = StringSubstr(json, inicioValor, fimValor - inicioValor);
   if(StringLen(valor) > 1 && StringSubstr(valor, 0, 1) == "\"")
   {
      valor = StringSubstr(valor, 1, StringLen(valor) - 2);
   }
   return(valor);
}

//--------------------------------------------------------------
// P1.3643 - endurecimento do adaptador remoto (13/11/2026, ordem do DONO)
// Um canal HTTP que executa ordens tem de ter perimetro fechado:
//  (a) CLOSE_ALL fecha SO as posicoes DESTE EA neste grafico (magic + _Symbol).
//      Posicao manual nunca e tocada, e nenhuma instancia fecha a posicao de outra.
//  (b) o comando so e aceite se "ativo" for o simbolo DESTE grafico: um comando
//      do hub deixa de poder abrir 15 posicoes iguais nas 15 abas.
//  (c) "ativo" tem de estar na lista Symbols (universo declarado do EA).
//  (d) poll com throttle e backoff: nao bate no hub a cada timer.
//  (e) cada desfecho deixa 1 linha no journal via DiagGate. O token NUNCA
//      aparece em log; falhas dizem o codigo (401, 4060 = allowlist WebRequest).
//--------------------------------------------------------------

#define COPILOT_HUB_POLL_MIN_SEC     5
#define COPILOT_HUB_BACKOFF_MAX_SEC  300

datetime g_copilotUltimoPoll = 0;
int      g_copilotNivelFalha  = 0;

bool CopilotSimboloPermitido(string simbolo)
{
   if(StringLen(simbolo) == 0)
   {
      return(false);
   }
   string alvo = simbolo;
   StringToUpper(alvo);
   string lista = Symbols;
   StringToUpper(lista);
   int ini = 0;
   int total = StringLen(lista);
   while(ini <= total)
   {
      int fim = StringFind(lista, ",", ini);
      if(fim < 0)
      {
         fim = total;
      }
      string item = StringSubstr(lista, ini, fim - ini);
      StringTrimLeft(item);
      StringTrimRight(item);
      if(item == alvo)
      {
         return(true);
      }
      if(fim >= total)
      {
         break;
      }
      ini = fim + 1;
   }
   return(false);
}

// 06/12/2026 - REGRA DO DONO: "EU NAO SEI BUY OU SELL, quero IA decidindo".
// Conta as posicoes DESTE EA no simbolo (mesmo perimetro do CLOSE_ALL), para
// provar no journal se o pipeline realmente abriu alguma coisa.
int CopilotContarPosicoes(string simbolo)
{
   int total = 0;
   for(int i = PositionsTotal() - 1; i >= 0; i--)
   {
      ulong tk = PositionGetTicket(i);
      if(tk == 0 || !PositionSelectByTicket(tk))
         continue;
      if(PositionGetInteger(POSITION_MAGIC) != MagicNumber)
         continue;
      if(PositionGetString(POSITION_SYMBOL) != simbolo)
         continue;
      total++;
   }
   return(total);
}

bool CopilotHubExecute(string acao, string ativo)
{
   // P1.3644 - acoes de LEITURA. Um canal remoto que so sabe mandar ordens nao
   // tem como ser provado em seguranca: o dono nao consegue distinguir "token
   // errado" de "hub calado" de "canal a funcionar" sem arriscar capital.
   // PING e STATUS respondem a essa pergunta e nao abrem, fecham nem alteram
   // nada. O perimetro e o mesmo do CLOSE_ALL: magic + _Symbol deste grafico.
   if(acao == "PING" || acao == "STATUS")
   {
      int abertas = 0;
      double flutuante = 0.0;
      for(int i = PositionsTotal() - 1; i >= 0; i--)
      {
         ulong tk = PositionGetTicket(i);
         if(tk == 0 || !PositionSelectByTicket(tk))
         {
            continue;
         }
         if(PositionGetInteger(POSITION_MAGIC) != MagicNumber)
         {
            continue;
         }
         if(PositionGetString(POSITION_SYMBOL) != _Symbol)
         {
            continue;
         }
         abertas++;
         flutuante += PositionGetDouble(POSITION_PROFIT) + PositionGetDouble(POSITION_SWAP);
      }
      if(DiagGateAllow(_Symbol, "COPILOT_HUB", "leitura_" + acao, 60))
      {
         Print("COPILOT: ", acao, " | ", _Symbol, " | v", EA_VERSION_STRING,
               " | magic=", MagicNumber,
               " | posicoes=", abertas,
               " | flutuante=", DoubleToString(flutuante, 2),
               " | pode_negociar=", (CTradeGate::Ok() ? "SIM" : "NAO"));
      }
      return(true);
   }
   if(acao == "CLOSE_ALL")
   {
      int fechadas = 0;
      for(int i = PositionsTotal() - 1; i >= 0; i--)
      {
         ulong ticket = PositionGetTicket(i);
         if(ticket == 0)
         {
            continue;
         }
         if(!PositionSelectByTicket(ticket))
         {
            continue;
         }
         if(PositionGetInteger(POSITION_MAGIC) != MagicNumber)
         {
            continue;   // posicao manual: fora do perimetro
         }
         if(PositionGetString(POSITION_SYMBOL) != _Symbol)
         {
            continue;   // outra instancia fecha a sua
         }
         if(trade.PositionClose(ticket))
         {
            fechadas++;
         }
      }
      if(DiagGateAllow(_Symbol, "COPILOT_HUB", "close_all_" + IntegerToString(fechadas), 60))
      {
         Print("COPILOT: CLOSE_ALL | ", _Symbol, " | fechadas=", fechadas,
               " | so posicoes do EA (magic=", MagicNumber, ")");
      }
      return(fechadas > 0);
   }

   // 06/12/2026 - REGRA DO DONO: "EU NAO SEI BUY OU SELL, quero a IA decidindo".
   // AI_ENTRY (aliases IA/AUTO) nao traz lado nenhum: o app so diz "opera este
   // ativo" e O PROPRIO EA decide, pelo pipeline completo (IA + filtros +
   // RiskCenter + freio de sequencia), em RunTradePipelineSymbol(). Se a IA
   // estiver NEUTRAL ou abaixo do piso de confianca, ou se um filtro/risco
   // barrar, NADA e aberto - e o journal diz porquê. O perimetro e o mesmo das
   // outras acoes: ativo tem de ser o simbolo deste grafico e estar em Symbols.
   if(acao == "AI_ENTRY" || acao == "IA" || acao == "AUTO")
   {
      if(ativo != _Symbol)
      {
         if(DiagGateAllow(_Symbol, "COPILOT_HUB", "ai_outro_grafico_" + ativo, 600))
         {
            Print("COPILOT: AI_ENTRY ignorado | ativo=", ativo,
                  " | este grafico e ", _Symbol, " (um comando = um grafico)");
         }
         return(false);
      }
      if(!CopilotSimboloPermitido(ativo))
      {
         if(DiagGateAllow(_Symbol, "COPILOT_HUB", "ai_fora_universo_" + ativo, 600))
            Print("COPILOT: AI_ENTRY recusado | ", ativo, " | nao esta na lista Symbols");
         return(false);
      }

      int antes  = CopilotContarPosicoes(ativo);
      bool rodou = RunTradePipelineSymbol(ativo);
      int depois = CopilotContarPosicoes(ativo);
      bool abriu = (depois > antes);

      if(DiagGateAllow(_Symbol, "COPILOT_HUB", "ai_entry_" + ativo, 60))
      {
         Print("COPILOT: AI_ENTRY | ", ativo,
               " | pipeline=", (rodou ? "rodou" : "nao_rodou"),
               " | posicoes ", antes, "->", depois,
               " | ", (abriu ? "ABRIU pelo sinal da IA"
                             : "sem ordem (IA neutra, filtro ou risco barraram)"));
      }
      return(abriu);
   }

   int signal = 0;
   if(acao == "BUY")
   {
      signal = 1;
   }
   else
   {
      if(acao == "SELL")
      {
         signal = -1;
      }
   }
   if(signal == 0)
   {
      if(DiagGateAllow(_Symbol, "COPILOT_HUB", "acao_recusada_" + acao, 600))
      {
         Print("COPILOT: acao recusada | '", acao, "' | contrato aceita BUY, SELL, AI_ENTRY, CLOSE_ALL, PING, STATUS");
      }
      return(false);
   }
   if(ativo != _Symbol)
   {
      if(DiagGateAllow(_Symbol, "COPILOT_HUB", "outro_grafico_" + ativo, 600))
      {
         Print("COPILOT: comando ignorado | ativo=", ativo,
               " | este grafico e ", _Symbol, " (um comando = um grafico)");
      }
      return(false);
   }
   if(!CopilotSimboloPermitido(ativo))
   {
      if(DiagGateAllow(_Symbol, "COPILOT_HUB", "fora_do_universo_" + ativo, 600))
      {
         Print("COPILOT: simbolo recusado | ", ativo, " | nao esta na lista Symbols");
      }
      return(false);
   }
   bool ok = ExecuteTrade(ativo, signal);
   if(DiagGateAllow(_Symbol, "COPILOT_HUB", acao + "_" + ativo + "_" + (ok ? "ok" : "recusada"), 60))
   {
      Print("COPILOT: ordem remota | ", acao, " ", ativo, " | resultado=",
            (ok ? "executada" : "recusada pelo motor de execucao"));
   }
   return(ok);
}

//+------------------------------------------------------------------+
//| URL efetiva do hub Copilot                                       |
//+------------------------------------------------------------------+
// MEDIDO em 06/12/2026: a instancia rodava com
// CopilotHubURL="https://copilot-ultra-3d-hub.onrender.com" (raiz nua). O
// WebRequest ia para "/", recebia 200 text/html (o painel do hub) e o codigo
// saia por "resposta sem ordem" -- silenciosamente, sem erro no journal e sem
// NUNCA ler a fila. O canal parecia armado (ligado=SIM, token=presente(32)) e
// nao entregava ordem nenhuma. A raiz nua passa a ser completada com o caminho
// da fila, para que um input incompleto nao vire canal morto e mudo.
string CopilotHubUrlEfetiva()
{
   string url = CopilotHubURL;
   StringTrimLeft(url);
   StringTrimRight(url);
   if(StringLen(url) == 0)
      return(url);

   // A primeira barra depois do host e' o inicio do caminho.
   int esquema = StringFind(url, "://");
   int inicioHost = (esquema >= 0) ? esquema + 3 : 0;
   int barra = StringFind(url, "/", inicioHost);
   string caminho = (barra >= 0) ? StringSubstr(url, barra) : "";

   bool raizNua = (barra < 0 || StringLen(caminho) == 0 || caminho == "/"
                   || StringGetCharacter(caminho, 0) == '?');
   if(!raizNua)
      return(url);

   while(StringLen(url) > 0 && StringGetCharacter(url, StringLen(url) - 1) == '/')
      url = StringSubstr(url, 0, StringLen(url) - 1);
   return(url + "/mt5/pull");
}

// v1.2.297 (09/12/2026) - P1.3790: O PORTAO DO COPILOT ERA UM 'return' MUDO.
// MEDIDO em 09/12/2026 as 10:56: token presente(32) nos dois graficos, a URL
// do hub na allowlist ("[WEBREQ] PERMITIDA | HTTP=401" pelo script
// XAI_WebRequestCheck) e o journal SEM UMA linha de poll. Causa medida: depois
// de reanexar o EA por template, MQL_TRADE_ALLOWED=0 (veredicto=3) e
// CopilotHubPoll() saia antes de qualquer WebRequest, sem imprimir nada.
// "Canal configurado" e "canal vivo" ficavam com o mesmo journal. Esta funcao
// devolve exactamente o que CTradeGate::Ok() devolvia; a diferenca e que
// NOMEIA o veredicto e o caminho da correcao. Nao altera nada de negociacao.
bool CopilotPortaoAberto()
{
   int veredicto = (int)CTradeGate::Evaluate();
   if(veredicto == TG_OK)
      return(true);

   if(DiagGateAllow(_Symbol, "COPILOT_HUB", "portao_" + IntegerToString(veredicto), 600))
      Print("COPILOT: poll PARADO | portao de negociacao FECHADO | veredicto=", veredicto,
            " | 1=terminal 2=conta 3=programa(MQL_TRADE_ALLOWED) 4=broker 5=sem ligacao",
            " | nenhum pedido enviado ao hub",
            " | se for 3: F7 > Comum > 'Permitir negociacao algoritmica'");

   return(false);
}

bool CopilotHubPoll()
{
   if(!EnableCopilotHub)
   {
      return(false);
   }
   // P1.3821: sem token no input, o ficheiro privado pode ter o token.
   string copilotTokenOrigem = "";
   string copilotTok = CopilotTokenEfetivo(copilotTokenOrigem);

   if(StringLen(copilotTok) < COPILOT_MIN_TOKEN_LEN)
   {
      // Canal ARMADO sem credencial. Sem esta linha o operador ve
      // "ligado=SIM" no arranque e conclui que a ponte esta no ar, quando o
      // poll nem sai da maquina (medido em 06/12/2026: ligado=SIM,
      // token=ausente, zero WebRequest e zero erro no journal).
      if(DiagGateAllow(_Symbol, "COPILOT_HUB", "sem_token", 600))
         Print("COPILOT: poll PARADO | ", copilotTokenOrigem,
               " | o canal so consulta a fila com token de 8+ caracteres");
      return(false);   // sem token nao ha canal
   }
   if(!CopilotPortaoAberto())
   {
      return(false);
   }
   datetime agora = TimeLocal();
   int espera = COPILOT_HUB_POLL_MIN_SEC;
   if(g_copilotNivelFalha > 0)
   {
      int mult = 1;
      for(int i = 0; i < g_copilotNivelFalha && i < 7; i++)
      {
         mult *= 2;
      }
      espera = COPILOT_HUB_POLL_MIN_SEC * mult;
      if(espera > COPILOT_HUB_BACKOFF_MAX_SEC)
      {
         espera = COPILOT_HUB_BACKOFF_MAX_SEC;
      }
   }
   if(g_copilotUltimoPoll > 0 && (agora - g_copilotUltimoPoll) < espera)
   {
      return(false);
   }
   g_copilotUltimoPoll = agora;

   char post[];
   char result[];
   string result_headers;
   string headers = "x-token: " + copilotTok;

   // 06/12/2026 - CORRECAO DE ENTREGA: a fila do hub e GLOBAL e o primeiro
   // grafico a fazer poll consumia a ordem de QUALQUER simbolo. MEDIDO em
   // 06/12/2026 23:40:47: a ordem SELL BTCUSD (id fe4bbdae...) foi entregue ao
   // grafico DOGEUSD, que a descartou com "comando ignorado | ativo=BTCUSD" -
   // a ordem foi perdida na fila, sem executar e sem erro para o app.
   // O poll passa a dizer QUEM esta a perguntar; o hub so entrega ordem cujo
   // ativo e este simbolo (ou CLOSE_ALL/ALL, que valem para todos).
   string urlPoll = CopilotHubUrlEfetiva();
   string sepPoll = (StringFind(urlPoll, "?") >= 0) ? "&" : "?";
   urlPoll += sepPoll + "simbolo=" + _Symbol;

   ResetLastError();
   int res = WebRequest("GET", urlPoll, headers, COPILOT_HUB_TIMEOUT_MS, post, result, result_headers);
   if(res != 200)
   {
      if(g_copilotNivelFalha < 8)
      {
         g_copilotNivelFalha++;
      }
      if(DiagGateAllow(_Symbol, "COPILOT_HUB_HTTP", "http_" + IntegerToString(res), 600))
      {
         Print("COPILOT: poll falhou | http=", res, " | erro=", GetLastError(),
               " | nivel_backoff=", g_copilotNivelFalha,
               " | 401=token nao bate | 4060=URL fora da allowlist WebRequest do terminal");
      }
      return(false);
   }
   g_copilotNivelFalha = 0;

   // Sucesso era MUDO: um poll que retorna 200 e nao traz ordem nao imprimia
   // nada, entao "ponte a funcionar" e "ponte que nunca chamou" tinham o mesmo
   // journal. Uma linha por arranque resolve a ambiguidade sem poluir.
   static bool s_copilotCanalOk = false;
   if(!s_copilotCanalOk)
   {
      s_copilotCanalOk = true;
      Print("COPILOT: canal OK | http=200 | url=", CopilotHubUrlEfetiva(),
            " | a ponte hub->MT5 esta a consultar a fila");
   }

   string json = CharArrayToString(result, 0, WHOLE_ARRAY, CP_UTF8);
   if(StringFind(json, "\"acao\"") < 0)
   {
      return(false);   // resposta sem ordem (ex.: {"status":"IDLE"})
   }
   string acao = CopilotJsonGet(json, "acao");
   string ativo = CopilotJsonGet(json, "ativo");
   return(CopilotHubExecute(acao, ativo));
}

//+------------------------------------------------------------------+
//|                                                                  |
//+------------------------------------------------------------------+
void OnTick()
  {
//------------------------------------------------
// Telemetria real: contador de ticks (ETAPA 15.6.3)
//------------------------------------------------

   CTelemetry::RecordTick();

//------------------------------------------------
// Sistema inicializado?
//------------------------------------------------

   if(!SystemInitialized)
     {
      Print("[TRADE BLOCK] SYSTEM NOT INITIALIZED");
      return;
     }

// ETAPA 13 - heartbeat de sesion live (1Hz via throttle interno).
// Corre SEMPRE que recibe tick, incluso cando bloqueado, para monitorizar
// estado de conexion/failure_mode/news/IA no forward test.
   ForwardHeartbeat();

// Watchdog do EA (P1.84 / v1.2.203): grava o heartbeat consumido por
// backend/watchdog.py no minimo uma vez por segundo (throttle interno de
// 1s em EAHeartbeatWrite). Sem isso o TTL de 120s nunca vencia e o EA mudo
// aparecia "alive" enquanto o arquivo nao era reescrito.
   EAHeartbeatWrite("RUNNING");

// Ponte app -> EA (Integration/ExternalBridge.mqh). Throttle interno de 1 Hz e
// duas comparacoes quando desligada. So leitura: nao manda ordem.
   ExternalBridgePoll();

//------------------------------------------------
// P1.3711 (v1.2.265): TELEMETRIA ACIMA DAS GUARDAS DE NEGOCIACAO
//------------------------------------------------
// MEDIDO em 04/12/2026: o dataset ficou congelado em 2026.12.04 06:30:00
// (cerca de 18 h) e o HealthMonitor acusou "modulo de pipeline parado"
// em CSV, JSON e PYTHON. Causa: UpdateDataset() estava DEPOIS das guardas
// de trade, e a guarda de perda diaria disparou. Todos os `return;` acima
// (KillSwitch, TradeGate, cotacao velha, AutoTrade, simbolos pendentes,
// CircuitBreaker, SafetyManager, EquityProtection) saltavam a medicao.
// Ou seja: quanto mais o sistema se protegia, mais cego ficava.
//
// Decisao: a TELEMETRIA sobe para ANTES de qualquer guarda. Medir nao e
// negociar. NENHUMA guarda foi removida, relaxada ou reordenada - o
// desacoplamento e' so' entre a MEDICAO e a DECISAO, e o bloqueio de
// entrada continua exactamente onde estava.
// UpdateDataset() ja' se auto-limita: sai em EnableDataset==false e so
// trabalha uma vez por vela nova (LastDatasetBar).
//------------------------------------------------

   bool datasetProgressed = UpdateDataset();

//------------------------------------------------
// Health Monitor - heartbeat dataset/python (ETAPA 6)
//------------------------------------------------
// Progresso REAL (F4/1.2): HealthMonitorProgress avanza SOLO quando
// UpdateDataset reporta nova vela (datasetProgressed==true). Nunca por tick.

   if(EnableHealthMonitor && EnableDataset && datasetProgressed)
     {
      HealthMonitorProgress("CSV");
      HealthMonitorProgress("JSON");
      HealthMonitorProgress("PYTHON");
     }

//------------------------------------------------
//------------------------------------------------
// Health Monitor (ETAPA 6)
//------------------------------------------------

   if(EnableHealthMonitor)
     {
      HealthMonitorUpdateTicks();
      HealthMonitorHeartbeat("ATR");
      HealthMonitorHeartbeat("ADX");
      HealthMonitorHeartbeat("RSI");
      HealthMonitorHeartbeat("AI");
     }
//------------------------------------------------
// ETAPA 15.6 - EventEmitter: HEALTH + AI_BLOCK
//------------------------------------------------
   static bool g_lastEventHealthOK = true;
   bool _hOk = HealthMonitorCheck();
   if(!_hOk && g_lastEventHealthOK)
     {
      EventHealthFailure("HealthMonitor", "check falhou");
      g_lastEventHealthOK = false;
     }
   else
      if(_hOk && !g_lastEventHealthOK)
        {
         EventRecovery("health restaurado");
         g_lastEventHealthOK = true;
        }

   if(AI_Signal == "UNAVAILABLE" || AI_Signal == "ERROR" || AI_Signal == "HOLD")
     {
      static datetime g_lastEventAIBlock = 0;
      datetime _now = TimeCurrent();
      if(_now - g_lastEventAIBlock >= 300)
        {
         EventAIBlock(_Symbol, "AI_" + AI_Signal, AIBlockCausa(_Symbol));  // P1.3601
         g_lastEventAIBlock = _now;
        }
     }

//------------------------------------------------
// Portao de negociacao (v1.2.75: 5 bits, fonte unica)
//------------------------------------------------

//------------------------------------------------
// F2.1 (v1.2.176) - KILL SWITCH: precedencia sobre todos os portoes
//------------------------------------------------
// MEDIDO em 06/11/2026: nao existia neste EA nenhum interruptor accionavel
// por uma pessoa (busca por KillSwitch|Halt|Freeze|Panic|EmergencyStop em toda
// a arvore: zero ocorrencias). O PLANO_10_10 F2.1 exige-o e o GATE F2 e
// bloqueante para conta real.
// Este teste vem ANTES do portao de permissoes de proposito:
//  (1) quem manda parar quer ver a PARAGEM como primeira causa no journal, e
//      nao uma linha [TRADE BLOCK] que sugere que o problema e do terminal;
//  (2) e o que torna o interruptor observavel enquanto o P0 mantem
//      MQL_TRADE_ALLOWED=0 nos 13 graficos - sem isto, o kill switch ficaria
//      atras de um portao fechado e nao se podia provar que funciona.
   //------------------------------------------------
   // v1.2.303 (09/12/2026) - P1.3796: A DEFESA DE CAPITAL CALAVA-SE QUANDO O
   // PROPRIO INTERRUPTOR ARMAVA.
   //------------------------------------------------
   // MEDIDO em 09/12/2026 (conta demo 1302510369, BTCUSD e ETHUSD M15, hora
   // LOCAL): o BTCUSD armou automaticamente as 17:35:27 e o ETHUSD as 17:42:17;
   // a partir de cada um desses instantes NAO saiu mais nenhuma linha [EQUITY]
   // desse grafico, e as 17:56:14 o CircuitBreaker ja lia 30.42% - acima dos
   // 30.00% de MaxDrawdownPercent - sem que o [EQUITY] DRAWDOWN CRITICO, e o
   // EmergencyCloseAll que ele dispara, alguma vez aparecesse. Causa: o return
   // de CKillSwitch::Verificar logo abaixo saia do OnTick antes do bloco
   // CheckEquityProtection() que o P1.3792 tinha subido para antes do PORTAO.
   // Uma guarda que e' accionada pelo sintoma nao pode ser a que decide se a
   // guarda seguinte corre. A leitura da conta e o fecho de emergencia (que so
   // toca nas posicoes do magic DESTE EA) sobem para ANTES do interruptor, com
   // o mesmo throttle de 30 s; o interruptor continua a barrar ENTRADAS no
   // mesmo ponto de sempre.
   {
    static datetime xaiUltProtecaoAntesKS = 0;

    if(xaiUltProtecaoAntesKS == 0 || TimeCurrent() - xaiUltProtecaoAntesKS >= 30)
      {
       xaiUltProtecaoAntesKS = TimeCurrent();
       CheckEquityProtection();
      }
   }

//------------------------------------------------
// v1.2.306 (09/12/2026) - P1.3799: A GESTAO CONGELAVA COM O KILL SWITCH
//------------------------------------------------
// ORDEM DO DONO nesta sessao (opcao D): o EA nunca pode ficar com posicoes
// proprias abertas sem gestao so porque uma trava disparou.
//
// MEDIDO por leitura do codigo, antes desta alteracao: a chamada a
// ManagePositions() vivia DEPOIS do return de CKillSwitch::Verificar. Com o
// interruptor armado - automaticamente as 17:35:27 no BTCUSD e as 17:42:17 no
// ETHUSD, medido no journal desta conta - o OnTick saia nesse return e
// trailing, break-even, escada em dinheiro e trava de lucro NAO corriam. A
// nota de 07/12 (bloco "GESTAO DE POSICOES ABERTAS", mais abaixo) mantinha
// essa ordem de proposito; esta e' a decisao que a substitui.
//
// O QUE SOBE, E O QUE NAO SOBE, com o motivo medido:
//   (1) SOBE para antes do kill switch: gerir o que JA esta aberto nao abre
//       posicao nenhuma, e uma paragem de emergencia nao deve desligar a
//       proteccao do que ficou em mercado.
//   (2) NAO sobe acima do guarda de COTACAO VELHA (CStalenessGuard, abaixo):
//       um fecho parcial envia ordem a MERCADO e o preco lido estaria morto -
//       decidir sobre preco parado e' adivinhar (F2.9, v1.2.178).
//   (3) NAO sobe acima do portao de permissoes: sem MQL_TRADE_ALLOWED o
//       servidor recusa qualquer alteracao de SL/TP (medido no P1.3792, nota
//       logo abaixo), portanto a gestao ali so produziria erro. Por isso a
//       condicao abaixo LE o portao antes de gerir.
//   (4) A chamada antiga, mais abaixo no OnTick, sai: correria 2x por tick.
//
// CTradeGate::Evaluate() e' leitura pura de bits (Core/TradeGate.mqh:80); a
// segunda chamada do mesmo tick, mais abaixo, nao tem efeito secundario.
// Nenhum limite, lote, alvo, stop, spread, preco, RR ou parametro de risco
// foi alterado, e nenhuma guarda foi removida ou relaxada.

   if(PipelineIsMaster() &&
      !CStalenessGuard::CotacaoVelha(_Symbol) &&
      CTradeGate::Evaluate() == TG_OK)
      ManagePositions();

   if(CKillSwitch::Verificar(MagicNumber, true))
      return;

//------------------------------------------------
// v1.2.299 (09/12/2026) - P1.3792: A PROTECCAO DE CAPITAL CORRIA ATRAS DO PORTAO
//------------------------------------------------
// MEDIDO em 09/12/2026 (conta demo 1302510369, BTCUSD e ETHUSD M15): com
// MQL_TRADE_ALLOWED=0 (veredicto=3) o OnTick saia no portao abaixo e NUNCA
// chegava a CheckEquityProtection(). Prova: mais de
// duas horas de journal SEM UMA linha [EQUITY], com o drawdown a subir de
// 28.42% para 53.46% (equity 5091.26 contra balance 10939.45). O kill switch
// automatico armou UMA vez (10:37, 28.42% >= 24.00%) e nunca mais.
// A rotina que sobe NAO abre posicao nenhuma: le a conta e corta entradas,
// por isso sobe para ANTES do portao. O CKillSwitch
// continua ACIMA e o portao continua a decidir ENTRADA: uma permissao que
// falta nao pode deixar a conta sem defesa.
   // v1.2.299 - P1.3792: a gestao (ManagePositions) NAO sobe para aqui de
   // proposito: com o bit MQL_TRADE_ALLOWED=0 o servidor recusa qualquer
   // alteracao de SL/TP, portanto trailing e break-even nao passariam aqui de
   // qualquer forma; so a proteccao de capital, que LE a conta e nao envia
   // ordem, corre acima do portao.

   // Uma leitura a cada 30 s chega: o que se perde e' a latencia de 30 s na
   // defesa quando o portao esta fechado, e o que se ganha e' nao escrever uma
   // linha [EQUITY] por tick no journal. Com o portao aberto o fluxo normal
   // abaixo volta a avaliar a cada tick.
   static datetime xaiUltProtecaoEquity = 0;

   if(xaiUltProtecaoEquity == 0 || TimeCurrent() - xaiUltProtecaoEquity >= 30)
     {
      xaiUltProtecaoEquity = TimeCurrent();
      CheckEquityProtection();
     }

   ETradeGate tradeGate = CTradeGate::Evaluate();

   // P1.3590 (v1.2.194): publica o estado desta instancia ANTES de o portao
   // devolver, para que um grafico FECHADO apareca no ficheiro com codigo e
   // idade - a varredura passa a distinguir "fechado" de "grafico morto" sem
   // esperar pelo [PERM] do proximo reinicio. So' escreve quando muda ou a
   // cada 60 s; falha em silencio.
   CPermState::Publish(_Symbol, (int)tradeGate, "tick", false);

   if(tradeGate != TG_OK)
     {
      if(AllowBlockPrintCausa(CTradeGate::Cause(tradeGate)))
         Print("[TRADE BLOCK] ", CTradeGate::Cause(tradeGate), " | ", CTradeGate::Bits());

      // P1.83 (v1.2.95): portao fechado barra NEGOCIACAO, nao barra LEITURA.
      // Sem esta chamada o journal fica vazio e nao ha como saber o que
      // bloqueia (ver o comentario de ReadOnlyScanTick em MarketScanner.mqh).
      ReadOnlyScanTick((int)tradeGate);

      return;
     }

//------------------------------------------------
// AutoTrade (input) - RELIGADO em 05/10/2026
//------------------------------------------------
// Antes era `if(false)`, com o comentario "AutoTrade nao bloqueia mais
// (controle = botao Algoritmos do terminal)". O input existia em
// `Config.mqh:8`, aparecia na aba Inputs do MT5 e NUNCA era lido.
//
// MEDIDO em 02/11 as 08:34: quem barra o trade e o portao acima, que le os
// CINCO bits em `Core/TradeGate.mqh` (MQL_TRADE_ALLOWED, TERMINAL_TRADE_ALLOWED,
// ACCOUNT_TRADE_ALLOWED, ACCOUNT_TRADE_EXPERT, TERMINAL_CONNECTED) e nomeia a
// causa. CircuitBreaker, SafetyManager e EquityProtection continuam a ser
// gates independentes e NAO substituem o portao.
// O `AutoTrade` e o UNICO ponto em que o operador desliga o EA sem fechar
// o MT5 — e ele estava inerte.
//
// Deixar assim e pior do que nao existir: o painel mostra um interruptor que
// nao faz nada, e o operador acredita que parou o sistema quando nao parou.
// Este bloco nao substitui os gates; e o interruptor que eles nao cobrem.
//
//------------------------------------------------
// F2.9 (v1.2.178) - COTACAO VELHA NAO OPERA
//------------------------------------------------
// O portao de permissoes le TERMINAL_CONNECTED. Estar LIGADO ao servidor
// nao e o mesmo que estar a RECEBER precos: um feed congelado, um simbolo
// suspenso ou uma sessao que fechou deixam o bit a 1 e a ultima cotacao
// parada. Decidir sobre um preco parado nao e operar, e adivinhar - e o
// resultado e uma entrada com preco e spread de um mercado que ja nao
// existe. Fail-closed: sem leitura de tick tambem nao opera.
   if(CStalenessGuard::CotacaoVelha(_Symbol))
     {
      static datetime g_lastEventStale = 0;
      datetime _agoraStale = TimeLocal();   // relogio do PC: avanca mesmo sem ticks
      if(_agoraStale - g_lastEventStale >= 300)
        {
         if(AllowBlockPrint())
            {
            // v1.2.249 (30/11/2026): o preco parado NAO e' sempre avaria.
            // MEDIDO em 30/11 as 10:16 no grafico USDBRL: idade=231380s
            // (64 h) era exactamente o fim de semana - a sessao do par
            // estava encerrada e as 10:30:29 o feed voltou com idade=0s.
            // Sessao fechada passa a [FEED] (esperado, 1x/hora); avaria
            // (sessao aberta e preco parado) continua [TRADE BLOCK] e
            // agora tenta reanimar a subscricao. O veto e' o mesmo nos
            // dois casos: preco parado nao opera.
            static datetime _ultimoFechado = 0;

            if(!CStalenessGuard::MercadoAberto(_Symbol))
              {
               if(_agoraStale - _ultimoFechado >= 3600)
                 {
                  _ultimoFechado = _agoraStale;
                  if(AllowBlockPrint())
                     Print("[FEED] MERCADO FECHADO | ", CStalenessGuard::Diagnostico(_Symbol),
                           " | sessao encerrada: preco parado e esperado, sem entrada");
                 }
              }
            else
              {
               if(AllowBlockPrint())
                  Print("[TRADE BLOCK] COTACAO VELHA | ", CStalenessGuard::Diagnostico(_Symbol), " | preco parado nao opera");

               if(CStalenessGuard::Reanimar(_Symbol))
                  Print("[FEED] REANIMADO | ", CStalenessGuard::Diagnostico(_Symbol),
                        " | subscricao renovada, tick fresco");
              }
            }
         g_lastEventStale = _agoraStale;
        }
      return;
     }

   if(!AutoTrade)
     {
      static datetime g_lastEventAutoTradeBlock = 0;
      datetime _now = TimeCurrent();
      if(_now - g_lastEventAutoTradeBlock >= 300)
        {
         if(AllowBlockPrint())
            Print("[TRADE BLOCK] AUTOTRADE OFF | AutoTrade=false neste EA");
         g_lastEventAutoTradeBlock = _now;
        }
      return;
     }

//------------------------------------------------
// Retry de simbolos pendentes (abertura do terminal)
//------------------------------------------------

   if(SymbolsPending)
     {
      UpdateSymbolManager();
      if(SymbolsPending)
         return;
     }

   LastTick = TimeCurrent();

//------------------------------------------------
// ETAPA 10 - CHECKLIST DE PRODUCAO (1x, pos-portao)
//------------------------------------------------
// v1.2.260 (02/12/2026) - P1.3685: aqui os bits lidos sao os reais, porque
// este ponto so e' alcancado depois de KillSwitch, CTradeGate e simbolos OK.
// No OnInit o mesmo checklist reprovava com PERM=0/TERMINAL_CONNECTED=0
// durante a reconexao e gravava READY=NAO 12x por reload. Julga 1x por sessao
// e nao volta a julgar em rotina: nenhum gate de negociacao depende dele.
   static bool g_chkProducaoFeito = false;

   if(!g_chkProducaoFeito)
     {
      CProductionChecklist::Run();
      ValidationChecklistRun();
      g_chkProducaoFeito = true;
     }

//------------------------------------------------
// GESTAO DE POSICOES ABERTAS (v1.2.279)
//------------------------------------------------
// DECISAO DO DONO em 07/12/2026. MEDIDO no mesmo dia: com o freio diario
// armado (PerdaDia 64.82% / 15.00%) o OnTick retornava em
// CSafetyManager::CheckAll() e NUNCA chegava a ManagePositions(). Trailing,
// break-even, escada em dinheiro e a trava de lucro (arma 2.00, garante 0.50
// acima da entrada) ficavam parados exactamente quando havia posicao aberta
// a defender. Gerir o que esta aberto nao e abrir posicao nova: a gestao
// sobe para ANTES das guardas de ENTRADA (CircuitBreaker, Safety, Equity).
// KillSwitch e TradeGate continuam ACIMA de proposito: paragem de emergencia
// e permissao do terminal bloqueiam TUDO, gestao incluida. RunTradePipeline()
// e MarketPulseFastLane() continuam ABAIXO: sao ENTRADA e nao podem
// contornar o freio diario.

   // v1.2.306 (09/12/2026) - P1.3799 (ordem do dono, opcao D): a chamada a
   // ManagePositions() vive agora ANTES do kill switch (bloco v1.2.306).

//------------------------------------------------
// Circuit Breaker
//------------------------------------------------

   CCircuitBreaker::Run();

   if(!CCircuitBreaker::CanTrade())
     {
      // P1.3800 (v1.2.307): anuncio por ESTADO em vez de por relogio. A
      // AllowBlockPrint() responde 1x/60 s sem olhar ao motivo, portanto o
      // MESMO bloqueio voltava ao journal de minuto em minuto para sempre
      // (medido: 2 linhas por minuto por grafico). Agora o motivo novo sai na
      // hora e o repetido fica 1x/hora com o contador das leituras caladas.
      static string   s_circMotivo    = "";
      static datetime s_circHora      = 0;
      static int      s_circAbfadadas = 0;

      string circMotivo = CCircuitBreaker::GetStateString() + " | " + CCircuitBreaker::GetTriggerReason();

      if(circMotivo != s_circMotivo)
        {
         s_circMotivo    = circMotivo;
         s_circHora      = TimeCurrent();
         s_circAbfadadas = 0;

         Print("[TRADE BLOCK] CIRCUIT BREAKER | State=", CCircuitBreaker::GetStateString(),
               " | Reason=", CCircuitBreaker::GetTriggerReason(),
               " | primeiro anuncio deste estado | repeticoes seguintes so na mudanca de estado ou 1x/hora");
        }
      else if((TimeCurrent() - s_circHora) >= 3600)
        {
         s_circHora = TimeCurrent();

         Print("[TRADE BLOCK] CIRCUIT BREAKER | State=", CCircuitBreaker::GetStateString(),
               " | Reason=", CCircuitBreaker::GetTriggerReason(),
               " | ainda bloqueado | leituras iguais abafadas=", IntegerToString(s_circAbfadadas),
               " | proximo aviso em 1 hora ou quando o estado mudar");

         s_circAbfadadas = 0;
        }
      else
         s_circAbfadadas++;

      return;
     }

//------------------------------------------------
// Recovery
//------------------------------------------------

   CRecoveryManager::Run();

//------------------------------------------------
// Safety
//------------------------------------------------

   if(!CSafetyManager::CheckAll())
     {
      if(AllowBlockPrint())
         Print("[TRADE BLOCK] SAFETY | ", CSafetyManager::GetSafetySummary());
      return;
     }

//------------------------------------------------
// Equity Protection
//------------------------------------------------

   if(!CheckEquityProtection())
     {
      if(AllowBlockPrint())
         Print("[TRADE BLOCK] EQUITY PROTECTION");
      return;
     }

//------------------------------------------------
// Atualiza Performance
//------------------------------------------------

   UpdatePerformance();

//------------------------------------------------
// Atualiza IA
//------------------------------------------------

   if(EnableAIFilter)
     {
      UpdateAIStatus();
     }


//------------------------------------------------
// Market Intelligence (sessoes, calendario, fechamento, score)
//------------------------------------------------

   // v1.2.249: contexto de mercado alimenta a DECISAO. Quem nao decide (nao e'
   // dona do pipeline) nao precisa de o recalcular - ver FleetLightMode().
   if(!FleetLightMode())
      UpdateMarketContext();

//------------------------------------------------
// v1.2.138 P2.24: o retrato de MARKET INTELLIGENCE estava calculado e
// nunca publicado. PrintMarketIntelligence() existia em
// Filters/MarketIntelligence.mqh e nenhum ponto do pipeline a chamava,
// logo sessao, dia, feriado, minutos para fechar, proximo evento,
// score 0-100 e o veredicto de pode negociar ficavam so na memoria.
// 1x/hora por CONTA (o mesmo portao dos outros retratos) e fora do
// tester, para os 13 graficos nao repetirem a mesma foto.
//------------------------------------------------

   if(EnableMarketIntelligence && !MQLInfoInteger(MQL_TESTER) &&
      AccountLogGatePodeImprimir("market_intel", 3600))
     {
      PrintMarketIntelligence();
     }

//------------------------------------------------
// Scanner Multi Symbol
//------------------------------------------------

   if(EnableVerboseDebug && !MQLInfoInteger(MQL_TESTER))
      {
      // v1.2.18 (29/10/2026): 1x por minuto por grafico. Antes esta linha
      // saia A CADA TICK (dezenas por segundo) e afogava o journal: o
      // operador nao conseguia ver o que o EA estava decidindo.
      static datetime lastPipelineLog = 0;
      datetime pipelineNow = TimeCurrent();

      if(pipelineNow - lastPipelineLog >= 60)
        {
         lastPipelineLog = pipelineNow;

         // v1.2.92 (02/11/2026) - P1.79: 15 graficos x 1/minuto = 900 linhas
         // por hora com o mesmo texto. Passa a 1x/30 min por CONTA.
         if(AccountLogGatePodeImprimir("pipeline", 1800))
            Print("[TRADE PIPELINE] INICIANDO | ", _Symbol, " ", EnumToString((ENUM_TIMEFRAMES)Period()));
        }
      }

   StateSet("", STATE_MARKET_SCAN);   // v1.4.0 (Etapa 4)

// ETAPA 7 - SEPARACAO ABSOLUTA REPLAY vs LIVE
   if(EnableReplay && ReplayEngineBlocksLiveTrading())
     {
      if(AllowBlockPrint())
         Print("[REPLAY] Modo replay ativo - execucao real BLOQUEADA");
     }
   else
      if(!ConnectionGuardCanOperate())
        {
         if(AllowBlockPrint())
            Print("[TRADE BLOCK] CONNECTION | ", ConnectionGuardGetError());
        }
      else
         if(!FailureModeOperational())
           {
            if(AllowBlockPrint())
               Print("[TRADE BLOCK] FAILURE MODE | State=", GetFailureStateString(), " | Reason=", g_failureReason);
           }
         else
            if(!StreakBrakeAllowsEntry())
              {
               // v1.2.20: pausa por sequencia perdedora. Bloqueia apenas NOVAS
               // entradas; a gestao das posicoes abertas roda logo abaixo.
              }
            else
              {
               RunTradePipeline();
              }

// ETAPA 12 (HARDENING): guard de conexao e failure mode bloqueiam
// NOVAS ENTRADAS sem parar a gestao de posicoes abertas.

//------------------------------------------------
// Gerenciamento das posicoes
//------------------------------------------------

   // ETAPA 12 (HARDENING): guard de conexao e failure mode bloqueiam
// NOVAS entradas sem parar a gestao de posicoes abertas.
// PIPELINE MASTER: so a instancia dona gerencia posicoes; as demais ficam em
// standby e assumem automaticamente se o mestre cair (ver PipelineIsMaster).

   if(PipelineIsMaster())
     {
      // v1.2.279: ManagePositions() corre ACIMA, antes das guardas de
      // entrada (ver GESTAO DE POSICOES ABERTAS). Aqui ficam apenas as
      // rotinas de leitura e a via rapida de ENTRADA.

      // RESUMO PARA O OPERADOR (v1.2.19): somente leitura. Condensa o estado
      // (master, posicoes, meta do dia, degrau da escada) em poucas linhas
      // `[RESUMO]` a cada OperatorBriefSeconds. Nao decide, nao envia ordem e
      // nao toca em SL/TP. Roda so na instancia mestre, junto da gestao.
      OperatorBriefTick(TradesToday);

      // VIA RAPIDA (29/10/2026): volume alto + preco correndo nao espera o
      // ciclo do scheduler; roda o pipeline so para os simbolos em disparada.
      // O latch "1 operacao por vela" impede entrada duplicada no candle.
      if(EnableMarketPulse)
         MarketPulseFastLane();
     }

//------------------------------------------------
// v1.4.0 (Etapa 4): posicoes abertas -> MANAGING
//------------------------------------------------

   for(int pi = PositionsTotal() - 1; pi >= 0; pi--)
     {
      ulong pt = PositionGetTicket(pi);
      if(pt == 0)
         continue;
      if(!PositionSelectByTicket(pt))
         continue;
      if(PositionGetInteger(POSITION_MAGIC) != MagicNumber)
         continue;
      StateSet(PositionGetString(POSITION_SYMBOL), STATE_MANAGING);
     }

//------------------------------------------------
// Dashboard
//------------------------------------------------

   UpdateDashboard();

  }

//==================================================
// ON TRADE TRANSACTION
//==================================================

//+------------------------------------------------------------------+
//|                                                                  |
//+------------------------------------------------------------------+
//+------------------------------------------------------------------+
//| Risco em DINHEIRO de uma posicao, lido do SL do deal de entrada.  |
//| Devolve 0.0 quando o broker nao devolve SL no deal: quem consome   |
//| trata 0.0 como "nao sei" e nao inventa R.                          |
//+------------------------------------------------------------------+
double RiscoDaPosicao(ulong positionId, double volumeFechado)
  {
   if(positionId == 0 || volumeFechado <= 0.0)
      return(0.0);

   if(!HistorySelectByPosition(positionId))
      return(0.0);

   for(int i = HistoryDealsTotal() - 1; i >= 0; i--)
     {
      ulong d = HistoryDealGetTicket(i);
      if(d == 0)
         continue;
      if((ENUM_DEAL_ENTRY)HistoryDealGetInteger(d, DEAL_ENTRY) != DEAL_ENTRY_IN)
         continue;

      double sl    = HistoryDealGetDouble(d, DEAL_SL);
      double price = HistoryDealGetDouble(d, DEAL_PRICE);
      string sym   = HistoryDealGetString(d, DEAL_SYMBOL);

      if(sl <= 0.0 || price <= 0.0 || sym == "")
         return(0.0);

      double point    = SymbolInfoDouble(sym, SYMBOL_POINT);
      double tickVal  = SymbolInfoDouble(sym, SYMBOL_TRADE_TICK_VALUE);
      double tickSize = SymbolInfoDouble(sym, SYMBOL_TRADE_TICK_SIZE);

      if(point <= 0.0 || tickVal <= 0.0 || tickSize <= 0.0)
         return(0.0);

      double valorPorPonto = (tickVal / tickSize) * point;
      double distancia     = MathAbs(price - sl) / point;

      return(distancia * valorPorPonto * volumeFechado);
     }

   return(0.0);
  }

//+------------------------------------------------------------------+
//|                                                                  |
//+------------------------------------------------------------------+
//+------------------------------------------------------------------+
//| v1.2.253 (30/11/2026) - P1.3600: DEDUP DE DEAL ATOMICO            |
//|                                                                  |
//| O dedup inter-instancia era CHECK-THEN-ACT:                      |
//|   if(GlobalVariableCheck(gv)) return;  GlobalVariableSet(gv,1.0); |
//| MEDIDO em 30/11: 25 linhas [TRADE] OPEN para 6 deals, porque ~4    |
//| instancias passavam o Check antes do primeiro Set. Tudo o que      |
//| vem depois do dedup (TradesToday, EventTradeOpen,                  |
//| CSmartExecution::Synchronize, InsertTrade, ModelLogTradeUsage)     |
//| corria em duplicado e inflacionava a contabilidade de risco.       |
//|                                                                  |
//| Passa a haver uma reclamacao por CAS (GlobalVariableSetOnCondition |
//| e indivisivel): 0.0 significa LIVRE e o proprio ticket do deal e   |
//| o carimbo de quem reclamou. Quem perde o CAS nao trata o deal.     |
//+------------------------------------------------------------------+
bool DealClaimFirst(string prefix, ulong deal)
  {
   if(deal == 0)
      return(false);

   // No testador ha uma unica instancia: nada a arbitrar.
   if(MQLInfoInteger(MQL_TESTER) != 0)
      return(true);

   string gv      = prefix + IntegerToString((long)deal);
   double carimbo = (double)(long)deal;   // ticket exato em double (< 2^53)

   if(carimbo <= 0.0)
      return(false);

   if(GlobalVariableSetOnCondition(gv, carimbo, 0.0))
      return(true);

   // Primeira utilizacao: SetOnCondition nao cria a variavel. Cria-se em
   // LIVRE (0.0) e tenta-se o CAS outra vez - as duas partes escrevem o
   // mesmo valor, por isso a criacao nao pode apagar uma reclamacao feita.
   if(!GlobalVariableCheck(gv))
     {
      GlobalVariableSet(gv, 0.0);

      if(GlobalVariableSetOnCondition(gv, carimbo, 0.0))
         return(true);
     }

   return(false);
  }

//+------------------------------------------------------------------+
//| Mecanismo de saida de um deal de FECHO, numa palavra.              |
//|                                                                  |
//| p13854 (16/12/2026): o journal so dizia "TRADE CLOSED | ETHUSD |   |
//| PROFIT=2.09". Sem R e sem QUEM fechou, ler o dia obrigava a        |
//| reconstruir tudo pelo historico do terminal - e o log de entrada   |
//| anunciava RR 7.14 enquanto a saida realizada valia 0.75R.          |
//|                                                                  |
//| DEAL_REASON e a fonte do servidor: SL/TP foram executados por ele   |
//| e EXPERT e decisao do EA (escada em dinheiro, trava de lucro,       |
//| break-even ou trailing). CLIENT/MOBILE/WEB = fecho do operador.     |
//| Nao decide nada: so nomeia o que ja aconteceu.                     |
//+------------------------------------------------------------------+
string MotivoSaidaDeal(ulong deal)
  {
   if(deal == 0)
      return("?");

   ENUM_DEAL_REASON motivo = (ENUM_DEAL_REASON)HistoryDealGetInteger(deal, DEAL_REASON);

   switch(motivo)
     {
      case DEAL_REASON_SL:       return("SL");
      case DEAL_REASON_TP:       return("TP");
      case DEAL_REASON_SO:       return("STOPOUT");
      case DEAL_REASON_EXPERT:   return("EA");
      case DEAL_REASON_CLIENT:   return("MANUAL");
      case DEAL_REASON_MOBILE:   return("MANUAL");
      case DEAL_REASON_WEB:      return("MANUAL");
      case DEAL_REASON_ROLLOVER: return("ROLLOVER");
      case DEAL_REASON_VMARGIN:  return("VMARGIN");
      case DEAL_REASON_SPLIT:    return("SPLIT");
     }

   return("OUTRO");
  }

void OnTradeTransaction(
   const MqlTradeTransaction &trans,
   const MqlTradeRequest &request,
   const MqlTradeResult &result
)
  {
//------------------------------------------------
// Apenas DEALS
//------------------------------------------------

   if(trans.type != TRADE_TRANSACTION_DEAL_ADD)
      return;

   ulong deal = trans.deal;

   if(deal == 0)
      return;

   if(!HistoryDealSelect(deal))
      return;

//------------------------------------------------
// v1.2.2 - FILTRO MAGIC + DEDUP INTER-INSTANCIA
//------------------------------------------------

   // v1.2.341 (17/12/2026) - R1b: carimba o risco com que a posicao nasceu
   // (distancia entrada->SL de entrada, convertida em USD pela ficha). E o
   // denominador que faltava para o [EDGE] publicar EP em R em vez de A_MEDIR.
   EdgeStampFromDeal(deal);

   long dealMagic = HistoryDealGetInteger(deal, DEAL_MAGIC);

   if(dealMagic != MagicNumber)
     {
      // OPERACAO MANUAL (29/10/2026): pedido do dono - o EA aprende com o
      // historico DELE. Antes este filtro devolvia em todo deal manual
      // (magic 0), e 100% das operacoes do operador eram descartadas: o EA
      // nunca aprendia com a mao de quem opera no grafico.
      //
      // O deal manual NAO e do EA, entao nada da contabilidade propria roda
      // aqui (telemetria, dataset, auditoria, painel, contadores, forward
      // log). Apenas o aprendizado.
      ENUM_DEAL_ENTRY manualEntry =
         (ENUM_DEAL_ENTRY)HistoryDealGetInteger(deal, DEAL_ENTRY);

      if(dealMagic == 0 &&
         EnableLearningFromHistory &&
         (manualEntry == DEAL_ENTRY_OUT || manualEntry == DEAL_ENTRY_OUT_BY))
        {
         // Uma vez por deal, mesmo com varios graficos com o EA anexado.
         // v1.2.253 (30/11/2026) - P1.3600: mesma reclamacao atomica do deal
         // do EA; o registo de aprendizado tambem corria em duplicado.
         if(DealClaimFirst("XAI_PRO_MDEAL_", deal))
           {
            string manualSymbol = HistoryDealGetString(deal, DEAL_SYMBOL);
            double manualProfit = HistoryDealGetDouble(deal, DEAL_PROFIT);

            AILearningRecordDeal(deal, manualSymbol, manualProfit);

            Print(
               "[LEARN] OPERACAO MANUAL APRENDIDA | ",
               manualSymbol,
               " | deal=",
               IntegerToString((long)deal),
               " | profit=",
               DoubleToString(manualProfit, 2)
            );
           }
        }

      return;
     }

   // v1.2.253 (30/11/2026) - P1.3600: reclamacao ATOMICA por deal.
   // O par GlobalVariableCheck + GlobalVariableSet nao era indivisivel: varias
   // instancias passavam o Check antes do primeiro Set e todas seguiam para a
   // contabilidade. DealClaimFirst() faz o mesmo com CAS.
   if(!DealClaimFirst("XAI_PRO_DEAL_", deal))
      return;

   string symbol =
      HistoryDealGetString(
         deal,
         DEAL_SYMBOL
      );

   // P1.3831: AIScore/AIConfidence deixam de ser o zero fixo que estava
   // declarado na linha 1928 e passam a vir da pontuacao PUBLICADA na
   // abertura desta posicao (PublicarPontuacaoIA/LerPontuacaoIA em
   // Core\ExecutionEngine.mqh). Sem chave publicada o valor e 0.0000 e
   // nao ha nada a inventar.
   LerPontuacaoIA(symbol, AIScore, AIConfidence);

   double profit =
      HistoryDealGetDouble(
         deal,
         DEAL_PROFIT
      );

   double volume =
      HistoryDealGetDouble(
         deal,
         DEAL_VOLUME
      );

   ENUM_DEAL_ENTRY entry =
      (ENUM_DEAL_ENTRY)
      HistoryDealGetInteger(
         deal,
         DEAL_ENTRY
      );

//------------------------------------------------
// Entrada
//------------------------------------------------

   if(entry == DEAL_ENTRY_IN)
     {
      TradesToday++;

      // v1.4.0 (Etapa 4): maquina de estados
      StateSet(symbol, STATE_POSITION_OPEN);

      // ETAPA 15.6: evento de abertura
      EventTradeOpen(symbol, (long)deal, DoubleToString(volume,2));

      Print(
         "[TRADE] OPEN | ",
         symbol,
         " | LOT=",
         DoubleToString(volume,2)
      );

      //------------------------------------------------
      // v1.2.0 - POSITION SYNC + DATABASE
      //------------------------------------------------

      CSmartExecution::Synchronize();

      if(EnableDatabase)
        {
         int type = (int)HistoryDealGetInteger(deal, DEAL_TYPE);
         CDatabaseManager::Connect();

         CDatabaseManager::InsertTrade(
            deal,
            symbol,
            type,
            volume,
            HistoryDealGetDouble(deal, DEAL_PRICE),
            TimeCurrent(),
            TradeComment
         );
        }

      // ETAPA 15/16 - registra modelo usado neste trade (auditoria)
      ModelLogTradeUsage((ulong)HistoryDealGetInteger(deal, DEAL_POSITION_ID), symbol);   // ETAPA 15/16

      //------------------------------------------------
      // ETAPA 6 - AUDITORIA (entrada)
      //------------------------------------------------

      if(EnableAuditLog)
        {
         ENUM_DEAL_TYPE dType = (ENUM_DEAL_TYPE)HistoryDealGetInteger(deal, DEAL_TYPE);
         ulong positionId = HistoryDealGetInteger(deal, DEAL_POSITION_ID);

         double spread = 0.0;
         double ask = SymbolInfoDouble(symbol, SYMBOL_ASK);
         double bid = SymbolInfoDouble(symbol, SYMBOL_BID);
         double point = SymbolInfoDouble(symbol, SYMBOL_POINT);

         if(ask > 0.0 && bid > 0.0 && point > 0.0)
            spread = (ask - bid) / point;

         AuditLogTrackEntry(
            symbol,
            positionId,
            HistoryDealGetDouble(deal, DEAL_PRICE),
            GetRSI(symbol),
            GetADX(symbol),
            GetATR(symbol),
            0.0,
            spread,
            IsTradingSession() ? "OPEN" : "CLOSED",
            (dType == DEAL_TYPE_BUY) ? "BUY" : "SELL",
            AIConfidence,
            AIScore,
            "ENTRY_DEAL"
         );

         // ETAPA 13 - forward test: registra entrada de posicion
         ForwardLogTrade(symbol, "OPEN",
                         (dType == DEAL_TYPE_BUY) ? 1 : -1,
                         GetMarketScoreFor(symbol),
                         DoubleToString(AIConfidence, 2),
                         (dType == DEAL_TYPE_BUY) ? "BUY" : "SELL",
                         HistoryDealGetDouble(deal, DEAL_VOLUME),
                         HistoryDealGetDouble(deal, DEAL_PRICE),
                         HistoryDealGetDouble(deal, DEAL_SL),
                         HistoryDealGetDouble(deal, DEAL_TP),
                         positionId,
                         "OPEN",
                         0,
                         "");
        }

      //------------------------------------------------
      // ETAPA 8 - BACKTEST ANALYZER (entrada)
      //------------------------------------------------

      if(BacktestIsReady())
        {
         ENUM_DEAL_TYPE bType = (ENUM_DEAL_TYPE)HistoryDealGetInteger(deal, DEAL_TYPE);
         double bAsk = SymbolInfoDouble(symbol, SYMBOL_ASK);
         double bBid = SymbolInfoDouble(symbol, SYMBOL_BID);
         double bPoint = SymbolInfoDouble(symbol, SYMBOL_POINT);
         double bSpread = 0.0;

         if(bAsk > 0.0 && bBid > 0.0 && bPoint > 0.0)
            bSpread = (bAsk - bBid) / bPoint;

         BacktestLog(
            (bType == DEAL_TYPE_BUY) ? 1 : -1,
            HistoryDealGetDouble(deal, DEAL_PRICE),
            volume,
            bSpread,
            GetATR(symbol),
            GetADX(symbol),
            GetRSI(symbol),
            AIScore,
            "OPEN"
         );
        }

      //------------------------------------------------
      // ETAPA 9 - NOTIFICACAO (entrada)
      //------------------------------------------------

      if(EnableNotifications && NotifyTradeEvents)
        {
         ENUM_DEAL_TYPE nType = (ENUM_DEAL_TYPE)HistoryDealGetInteger(deal, DEAL_TYPE);

         CNotificationCenter::SendTradeOpen(
            symbol,
            volume,
            HistoryDealGetDouble(deal, DEAL_PRICE),
            (nType == DEAL_TYPE_BUY) ? "BUY" : "SELL"
         );
        }

      return;
     }

//------------------------------------------------
// Saida
//------------------------------------------------

   if(entry == DEAL_ENTRY_OUT || entry == DEAL_ENTRY_OUT_BY)
     {
      //------------------------------------------------
      // Performance
      //------------------------------------------------

      ulong posIdRisco  = HistoryDealGetInteger(deal, DEAL_POSITION_ID);
      double riscoPos   = RiscoDaPosicao(posIdRisco, volume);
      double rMultiplo  = (riscoPos > 0.0) ? (profit / riscoPos) : 0.0;

      HistoryDealSelect(deal);   // RiscoDaPosicao troca a selecao de historico

      // p13854: o motivo tem de ser lido AQUI. Mais abaixo o TradeLogger
      // faz HistorySelectByPosition e a seleccao muda outra vez.
      string motivoSaida = MotivoSaidaDeal(deal);

      // v1.2.10: alimenta o aprendizado persistente com o resultado real
      AILearningRecordDeal(deal, symbol, profit);

      RegisterTradePerformance(profit);

      // v1.4.0 (Etapa 4): maquina de estados
      StateSet(symbol, STATE_CLOSED);
      StateSet(symbol, STATE_LEARNING);

      // ETAPA 15.6: evento de fechamento
      EventTradeClose(symbol, (long)deal, DoubleToString(profit,2));

      //------------------------------------------------
      // Estatisticas
      //------------------------------------------------

      if(profit > 0)
        {
         ConsecutiveWins++;
         ConsecutiveLosses=0;
        }
      else
        {
         ConsecutiveLosses++;
         ConsecutiveWins=0;

         // v1.2.20: freio de sequencia perdedora
         StreakBrakeOnLoss(deal);
        }

      //------------------------------------------------
      // Dataset
      //------------------------------------------------

      if(EnableDataset)
        {
         UpdateDatasetResult(
            DatasetIndex,
            (profit>0)
         );
        }

      //------------------------------------------------
      // Feedback IA
      //------------------------------------------------

      if(EnableAIFilter)
        {
         LogAIFeedback(
            symbol,
            profit
         );
        }

      //------------------------------------------------
      // Smart Execution
      //------------------------------------------------

      CExecutionStats::UpdateAfterTrade(
         profit
      );

      //------------------------------------------------
      // Dashboard
      //------------------------------------------------

      DashboardUpdate();

      //------------------------------------------------
      // Log
      //------------------------------------------------

      //------------------------------------------------
      // p13854 (16/12/2026) - R POR MECANISMO DE SAIDA
      //------------------------------------------------
      // MEDIDO em 16/12/2026: o fecho publicava apenas o lucro em USD.
      // Sem o risco em dinheiro (1R) e sem QUEM fechou, a unica leitura
      // possivel do dia era "acertou 4 de 7" - e o 1R real, que e o que
      // decide se a estrategia tem margem, ficava invisivel.
      // riscoPos vem de RiscoDaPosicao (SL do deal de ENTRADA) e vale 0.0
      // nas posicoes que nasceram sem stop: nesse caso imprime NA em vez
      // de 0.00, para nao inventar um R que nao existe.
      // Nao decide nada, nao altera SL/TP, lote, alvo nem ordem: so escreve.

      Print(
         "TRADE CLOSED | ",
         symbol,
         " | PROFIT=",
         DoubleToString(
            profit,
            2
         ),
         " | RISCO_USD=",
         DoubleToString(
            riscoPos,
            2
         ),
         " | R=",
         (riscoPos > 0.0) ? DoubleToString(rMultiplo, 2) : "NA",
         " | SAIDA=",
         motivoSaida
      );

      //------------------------------------------------
      // v1.2.0 - POSITION SYNC
      //------------------------------------------------

      CSmartExecution::Synchronize();

      //------------------------------------------------
      // v1.2.0 - TRADE LOGGER
      //------------------------------------------------

      // v1.2.41 - P1.16: o TradeLogger deixou de ter handle persistente.
      // O estado passou a ser explicito em TradeLoggerReady().
      if(TradeLoggerReady())
        {
         //--------------------------------------------------
         // P1.45 - o registo descreve a POSICAO, nao o deal de fecho
         //--------------------------------------------------
         //
         // O deal que chega aqui e DEAL_ENTRY_OUT: a sua DEAL_PRICE e o preco
         // de FECHO e a sua DEAL_TYPE e o lado do FECHO, por isso uma compra
         // fechada por venda era escrita como SELL. A direcao e o preco de
         // abertura de uma posicao estao no deal DEAL_ENTRY_IN da MESMA
         // posicao, que se pede por DEAL_POSITION_ID.
         //
         // Nota de escopo: dealMagic ja existe no inicio desta funcao, por isso
         // o magic e lido em linha em vez de repetir a declaracao.
         double closeFill = HistoryDealGetDouble(deal, DEAL_PRICE);
         ulong  posId     = (ulong)HistoryDealGetInteger(deal, DEAL_POSITION_ID);

         // Fallback: se a posicao nao for seleccionavel, mantem-se o
         // comportamento antigo em vez de gravar zeros.
         double posOpen  = closeFill;
         bool   posDealFound = false;
         bool   posIsBuy = (HistoryDealGetInteger(deal, DEAL_TYPE) == DEAL_TYPE_BUY);

         if(posId > 0 && HistorySelectByPosition(posId))
           {
            int posDeals = HistoryDealsTotal();

            for(int pd = 0; pd < posDeals; pd++)
              {
               ulong pdTicket = HistoryDealGetTicket(pd);

               if(pdTicket == 0)
                  continue;

               if(HistoryDealGetInteger(pdTicket, DEAL_ENTRY) == DEAL_ENTRY_IN)
                 {
                  posOpen  = HistoryDealGetDouble(pdTicket, DEAL_PRICE);
                  posIsBuy = (HistoryDealGetInteger(pdTicket, DEAL_TYPE) == DEAL_TYPE_BUY);
                  posDealFound = true;
                  break;
                 }
              }
           }

         // P1.52 - o fallback do P1.45 passa a ser CONTADO, nao inferido.
         static ulong s_logFallbackCount = 0;

         if(!posDealFound)
           {
            s_logFallbackCount++;
            Print("TRADELOG FALLBACK | deal=", deal,
                  " | posId=", posId,
                  " | direcao e preco herdados do deal de FECHO",
                  " | acumulado=", s_logFallbackCount);
           }

         // HistorySelectByPosition troca a seleccao de historico que o resto
         // deste bloco usa; devolve-a ao deal do evento.
         HistoryDealSelect(deal);

         LogTradeCSV(
            symbol,               // P1.22: simbolo do DEAL
            posIsBuy,             // P1.45: direcao da POSICAO
            posOpen,              // P1.45: preco de ABERTURA da posicao
            closeFill,            // P1.45: preco de FECHO executado
            profit,
            AIScore,
            // P1.21: identidade do deal. DEAL_POSITION_ID liga a linha ao
            // historico do broker e DEAL_MAGIC diz quem a abriu - e o unico
            // campo causal para separar uma operacao deste EA (magic
            // 2026001) de uma operacao manual (magic 0) ou de outro EA.
            posId,
            HistoryDealGetInteger(deal, DEAL_MAGIC)
         );

         //------------------------------------------------
         // v1.2.116 - TRADELOGGER SQLITE: grava em banco estruturado
         //------------------------------------------------
         // P1.3823: sem portao de compilacao. A gravacao passa a depender do
         // input EnableDatabase, que e' o interruptor que o dono ja' tem (true
         // nos dois graficos), e o caminho vem do input DatabasePath, que
         // existia desde sempre e nunca era lido. O valor por omissao do input
         // ("XAU_AI_PRO.db") ja' e' relativo a MQL5\Files, que e' a unica
         // forma que a API nativa aceita.
         // P1.3824: o caminho e' calculado UMA vez, antes do if, porque as tres
         // saidas do bloco passam a nomea-lo.
         string histPath = (DatabasePath == "" ? (string)"XAU_AI_PRO.db" : DatabasePath);
         if(EnableDatabase && TradeLoggerSQLiteInit(histPath))
           {
            STradeRecord rec;
            rec.ticket    = deal;
            rec.magic     = HistoryDealGetInteger(deal, DEAL_MAGIC);
            rec.origin    = "EA";
            // P1.3825: a hora da linha era a da ESCRITA, nao a do negocio.
            // DEAL_TIME e' o instante do proprio deal - a mesma classe de
            // defeito que o P1.3823 corrigiu em rec.sl/rec.tp: o campo existe,
            // o INSERT liga-o, e o preenchimento nao vinha da origem.
            rec.time      = (datetime)HistoryDealGetInteger(deal, DEAL_TIME);
            rec.symbol    = symbol;
            rec.type      = posIsBuy ? (long)POSITION_TYPE_BUY : (long)POSITION_TYPE_SELL;   // P2.10: cast explicito (STradeRecord::type e long)
            rec.volume    = volume;
            // P1.3823: SL e TP iam a ZERO. A struct tem os dois campos e o
            // INSERT liga-os, mas este preenchimento nunca os escrevia, logo
            // a linha de historico dizia sem stop e sem alvo numa operacao
            // que teve os dois. Os valores sao os do proprio deal, os mesmos
            // que a coluna details ja' publicava.
            rec.sl        = HistoryDealGetDouble(deal, DEAL_SL);
            rec.tp        = HistoryDealGetDouble(deal, DEAL_TP);
            rec.price_open= posOpen;
            rec.price_close= closeFill;
            rec.profit    = profit;
            rec.details   = StringFormat(
               "SL=%.5f TP=%.5f AIScore=%.4f",
               HistoryDealGetDouble(deal, DEAL_SL),
               HistoryDealGetDouble(deal, DEAL_TP),
               AIScore
            );

            // P1.3824: as TRES saidas falam. O caminho bom era mudo e o
            // InsertTrade devolvia false sem imprimir quando a base nao estava
            // ligada, logo a unica prova de gravacao era a AUSENCIA de erro.
            // Se o InsertTrade falhar aqui, o motivo real ja' foi impresso
            // pelo modulo (PREPARE, BIND ou STEP), porque Init devolveu true.
            if(!TradeLoggerSQLiteLog(rec))
              {
               Print("[SQLITE] historico RECUSADO | ticket=", IntegerToString((long)rec.ticket),
                     " | simbolo=", rec.symbol,
                     " | lucro=", DoubleToString(rec.profit, 2),
                     " | base=MQL5\\Files\\", histPath,
                     " | detalhe=ver a linha [SQLITE] acima");
              }
            else
              {
               Print("[SQLITE] historico gravado | ticket=", IntegerToString((long)rec.ticket),
                     " | simbolo=", rec.symbol,
                     " | lucro=", DoubleToString(rec.profit, 2),
                     " | base=MQL5\\Files\\", histPath);
              }
            TradeLoggerSQLiteShutdown();
           }
         else if(EnableDatabase)
           {
            // P1.3824: chegou aqui com o interruptor LIGADO e a base FECHADA.
            // Isso e' falta, nao e' escolha. O Connect ja' imprimiu o motivo.
            Print("[SQLITE] historico NAO gravado neste trade | motivo=base nao abriu | ticket=",
                  IntegerToString((long)deal),
                  " | simbolo=", symbol,
                  " | lucro=", DoubleToString(profit, 2),
                  " | base=MQL5\\Files\\", histPath,
                  " | detalhe=ver a linha [SQLITE] Falha ao abrir banco acima");
           }
        }

      //------------------------------------------------
      // v1.2.0 - DATABASE
      //------------------------------------------------

      if(EnableDatabase)
        {
         CDatabaseManager::Connect();

         CDatabaseManager::UpdateTrade(
            deal,
            SymbolInfoDouble(symbol, SYMBOL_BID),
            TimeCurrent(),
            profit,
            HistoryDealGetDouble(deal, DEAL_COMMISSION),
            HistoryDealGetDouble(deal, DEAL_SWAP)
         );
        }

      //------------------------------------------------
      // v1.2.0 - STATISTICS
      //------------------------------------------------

      StatisticsRegisterTrade(profit, symbol, deal);   // P2.12: simbolo NEGOCIADO + deal, nao o simbolo do grafico

      // ETAPA 14 - matriz quantitativa: registra resultado p/ Avg R
      QuantRecordResult(profit, rMultiplo);

      //------------------------------------------------
      // ETAPA 6 - AUDITORIA (saida)
      //------------------------------------------------

      if(EnableAuditLog)
        {
         ulong positionId = HistoryDealGetInteger(deal, DEAL_POSITION_ID);

         AuditLogTrackExit(
            positionId,
            (profit > 0.0 ? "WIN" : (profit < 0.0 ? "LOSS" : "BE")),
            profit
         );

         AuditLogTradeResult(
            symbol,
            positionId,
            profit,
            (profit > 0.0 ? "WIN" : (profit < 0.0 ? "LOSS" : "BE"))
         );

         // ETAPA 13 - forward test: registra saida/close de posicion
           {
            ENUM_DEAL_TYPE exType = (ENUM_DEAL_TYPE)HistoryDealGetInteger(deal, DEAL_TYPE);
            ForwardLogDeal(symbol,
                           positionId,
                           (exType == DEAL_TYPE_BUY) ? 1 : -1,
                           GetMarketScoreFor(symbol),
                           DoubleToString(AIConfidence, 2),
                           (exType == DEAL_TYPE_BUY) ? "BUY" : "SELL",
                           HistoryDealGetDouble(deal, DEAL_VOLUME),
                           HistoryDealGetDouble(deal, DEAL_PRICE),
                           profit,
                           "CLOSE",
                           0);
           }
        }

      //------------------------------------------------
      // ETAPA 8 - BACKTEST ANALYZER + BENCHMARK (saida)
      //------------------------------------------------

      if(BacktestIsReady())
        {
         ENUM_DEAL_TYPE outType = (ENUM_DEAL_TYPE)HistoryDealGetInteger(deal, DEAL_TYPE);

         BacktestLogResult(
            (outType == DEAL_TYPE_BUY) ? 1 : -1,
            HistoryDealGetDouble(deal, DEAL_PRICE),
            volume,
            0.0,
            GetATR(symbol),
            GetADX(symbol),
            GetRSI(symbol),
            AIScore,
            (profit > 0.0 ? "WIN" : (profit < 0.0 ? "LOSS" : "BE")),
            profit
         );
        }

      if(EnableBenchmark)
        {
         StrategyType st = (EnableAIFilter && AIConfidence > 0.0) ? STRATEGY_HYBRID : STRATEGY_TECHNICAL;
         CBenchmarkEngine::RecordTrade(st, profit, 0.0, 0.0);
        }

      //------------------------------------------------
      // ETAPA 9 - NOTIFICACAO (saida)
      //------------------------------------------------

      if(EnableNotifications && NotifyTradeEvents)
        {
         CNotificationCenter::SendTradeClose(
            symbol,
            profit,
            (profit > 0.0 ? "WIN" : (profit < 0.0 ? "LOSS" : "BE"))
         );
        }

     }
  }

//==================================================
// ON TIMER
//==================================================

//+------------------------------------------------------------------+
//|                                                                  |
//+------------------------------------------------------------------+
void OnTimer()
  {
//------------------------------------------------
// Sistema inicializado?
//------------------------------------------------

   if(!SystemInitialized)
      return;
//------------------------------------------------
// P1.3594 (v1.2.196) - o bit POR GRAFICO passa a ser
// legivel SEM TICK
//------------------------------------------------
// O sensor Core/PermState.mqh era escrito no OnInit e no
// OnTick. MEDIDO em 10/11/2026, depois do deploy da
// v1.2.195: USDCLP, USDCOP e USDRUB tinham cotacao
// esparsa (USDCOP com update_time 19:59:50 no servidor e
// ZERO ticks entre 20:02 e 20:08) e o ficheiro ficou em
// stage=init para sempre - o bit podia estar LIGADO e a
// frota lia DESLIGADO, o que impede distinguir "ninguem
// ligou" de "ninguem consegue ver". E o mesmo mecanismo do
// P1.84: um sensor que so vive no OnTick morre exactamente
// quando o feed morre. O OnTimer corre a cada 30 s e nao
// depende de cotacao, e MQLInfoInteger(MQL_TRADE_ALLOWED)
// aqui responde pelo GRAFICO (como no OnTick), porque quem
// corre e' o EA e nao um script - ver P1.3590.
// Nao decide nada, nao retorna e falha em silencio
// (fail-open): so publica.
   CPermState::Publish(_Symbol, (int)CTradeGate::Evaluate(), "timer", false);

//------------------------------------------------
// v1.2.96 (03/11/2026) - P1.84: heartbeat no timer
//------------------------------------------------
// MEDIDO em 02/11 22:25 (graficos sem tick, mercado parado no simbolo):
// 48 linhas [WARNING] "HealthMonitor: modulo sem heartbeat" em ~7 minutos,
// 4 modulos (ATR/ADX/RSI/AI) x cada instancia. A causa nao era modulo morto:
// o heartbeat so era enviado em OnInit e em OnTick, e sem tick nao ha OnTick.
// O proprio HealthMonitor documenta que esses quatro modulos usam liveness
// (sinal de vida), nao progresso - e o timer de 30 s e prova de vida melhor
// que o tick. Sem esta linha o journal enche quando o mercado esta parado e
// o operador aprende a ignorar [WARNING], que e o pior resultado possivel.
   if(EnableHealthMonitor)
     {
      HealthMonitorUpdateTicks();
      HealthMonitorHeartbeat("ATR");
      HealthMonitorHeartbeat("ADX");
      HealthMonitorHeartbeat("RSI");
      HealthMonitorHeartbeat("AI");
     }

// Watchdog do EA no timer (v1.2.203): simbolos sem feed nao geram OnTick,
// entao o timer de 30 s mantem o heartbeat do watchdog vivo mesmo sem cotacao
// (mesma razao de P1.3594/CPermState::Publish aqui no OnTimer).
   EAHeartbeatWrite("RUNNING");

//------------------------------------------------
// Retry de simbolos pendentes
//------------------------------------------------

   if(SymbolsPending)
      UpdateSymbolManager();

//------------------------------------------------
// v1.2.252: recarrega o universo se o ficheiro mudou.
// O universo deixa de depender da input Symbols, logo deixar de
// exigir reanexar o EA - que e o que custa o bit por grafico.
//------------------------------------------------
   SymbolManagerHotReload();

   CRecoveryManager::Run();

// ETAPA 12 - failure mode (recuperacion automatica)
   bool fBrokerOK = CRecoveryManager::IsModuleHealthy("Broker");
   bool fAiOK     = CRecoveryManager::IsModuleHealthy("AI");
   FailureModeFeed(fBrokerOK, fAiOK);
   FailureModeRun();

//------------------------------------------------
// Circuit Breaker
//------------------------------------------------

   CCircuitBreaker::Run();

//------------------------------------------------
// Safety
//------------------------------------------------

   CSafetyManager::UpdateStats();

//------------------------------------------------
// F2.1 (v1.2.176) - KILL SWITCH tambem SEM TICK
//------------------------------------------------
// O OnTimer corre a cada 30 s e nao depende de cotacoes. MEDIDO em 06/11/2026
// 23:59:58 (hora do servidor): sexta-feira, mercado fechado, journal do EA
// parado as 18:58:59 locais. Um interruptor que so vivesse no OnTick estaria
// morto exactamente no fim de semana, que e quando o operador tem tempo para
// o accionar. Nao retorna: o timer tem de continuar a alimentar o
// HealthMonitor (ver o comentario de P1.84 acima).
   CKillSwitch::Verificar(MagicNumber, true);
//------------------------------------------------
// F2.9b (v1.2.179) - COTACAO VELHA: deteccao tambem SEM TICK
//------------------------------------------------
// O F2.9 decide no OnTick, porque e la que se decide operar - mas e
// exactamente quando o feed morre que o OnTick deixa de correr. MEDIDO em
// 07/11/2026 01:33 (sabado): 21/21 simbolos com cotacao velha (5590 s a
// 30796 s) e ZERO linhas [TRADE BLOCK] no journal do EA, porque o guarda
// nunca chegou a ser avaliado. Aqui, no timer de 30 s, publica-se a
// TRANSICAO (congelou / voltou) e nao um aviso por ciclo: o estado muda
// duas vezes por fim de semana, nao a cada 30 s.
// Nao retorna: o timer tem de continuar a alimentar o HealthMonitor, a
// ponte e o resto (mesma regra do F2.1 acima).
   {
    static bool     s_cotacaoVelhaPublicada = false;
    static datetime s_cotacaoVelhaAviso     = 0;

    bool cotacaoVelhaAgora = CStalenessGuard::CotacaoVelha(_Symbol);

    //------------------------------------------------
    // v1.2.249 (30/11/2026) - REANIMACAO ACTIVA DO FEED
    //------------------------------------------------
    // Ate aqui o guarda so VETAVA. Com a sessao aberta e o preco parado, o
    // OnTick nao corre (sem tick nao ha evento) e nada voltava a pedir
    // cotacoes ao servidor por iniciativa do EA: o simbolo ficava parado ate
    // alguem recarregar o grafico. Aqui, no timer de 30 s (que nao depende de
    // tick), a subscricao e' renovada e o historico recente pedido. Uma
    // tentativa por minuto, so com a sessao ABERTA - sessao encerrada nao se
    // reanima porque nao ha feed para pedir. Publica-se o desfecho, nao a
    // tentativa: falha a 1x/30 min, sucesso na hora.
    if(cotacaoVelhaAgora && CStalenessGuard::MercadoAberto(_Symbol))
      {
       static datetime s_reanimacaoAviso  = 0;
       static datetime s_reanimacaoFalhou = 0;
       datetime agoraReanimar = TimeLocal();

       if(s_reanimacaoAviso == 0 || (agoraReanimar - s_reanimacaoAviso) >= 60)
         {
          s_reanimacaoAviso = agoraReanimar;

          if(CStalenessGuard::Reanimar(_Symbol))
            {
             Print("[FEED] REANIMADO (timer) | ", CStalenessGuard::Diagnostico(_Symbol),
                   " | subscricao renovada, tick fresco outra vez");
            }
          else if(s_reanimacaoFalhou == 0 || (agoraReanimar - s_reanimacaoFalhou) >= 1800)
            {
             s_reanimacaoFalhou = agoraReanimar;
             Print("[FEED] REANIMACAO FALHOU (timer) | ", CStalenessGuard::Diagnostico(_Symbol),
                   " | SymbolSelect+CopyRates sem tick fresco | nova tentativa em 60s");
            }
         }
      }

    // v1.2.249: sessao encerrada e' o caso ESPERADO (fim de semana, feriado,
    // fora de horas do par) e nao uma avaria - ver MercadoAberto() em
    // Core/StalenessGuard.mqh. Publica-se na transicao, sem [TRADE BLOCK] e
    // sem lembrete horario. O veto a operar e' o mesmo.
    bool mercadoFechadoAgora = !CStalenessGuard::MercadoAberto(_Symbol);

    if(cotacaoVelhaAgora && mercadoFechadoAgora)
      {
       if(!s_cotacaoVelhaPublicada)
         {
          s_cotacaoVelhaPublicada = true;
          s_cotacaoVelhaAviso     = TimeLocal();
          Print("[FEED] MERCADO FECHADO (timer) | ", CStalenessGuard::Diagnostico(_Symbol),
                " | sessao encerrada: preco parado e esperado, sem entrada");
         }
      }
    else if(cotacaoVelhaAgora && !s_cotacaoVelhaPublicada)
      {
       s_cotacaoVelhaPublicada = true;
       s_cotacaoVelhaAviso     = TimeLocal();
       Print("[TRADE BLOCK] COTACAO VELHA (timer) | ", CStalenessGuard::Diagnostico(_Symbol),
             " | sem tick o OnTick nao corre: preco parado nao opera");
      }
    else if(cotacaoVelhaAgora && s_cotacaoVelhaAviso > 0 &&
            (TimeLocal() - s_cotacaoVelhaAviso) >= 3600)
      {
       s_cotacaoVelhaAviso = TimeLocal();
       Print("[TRADE BLOCK] COTACAO VELHA (timer, lembrete 1h) | ",
             CStalenessGuard::Diagnostico(_Symbol), " | continua sem tick");
      }
    else if(!cotacaoVelhaAgora && s_cotacaoVelhaPublicada)
      {
       s_cotacaoVelhaPublicada = false;
       s_cotacaoVelhaAviso     = 0;
       Print("[FEED] COTACAO VOLTOU (timer) | ", CStalenessGuard::Diagnostico(_Symbol),
             " | feed vivo outra vez, o OnTick volta a decidir");
      }
   }


//------------------------------------------------
// Atualizacao IA
//------------------------------------------------

   if(EnableAIFilter)
     {
      UpdateAIStatus();
     }

//------------------------------------------------
// Sincronizar posicoes
//------------------------------------------------

   CSmartExecution::Synchronize();

//------------------------------------------------
// Scheduler (v1.2.0)
//------------------------------------------------

   if(EnableScheduler)
     {
      // v1.2.10: atualiza o aprendizado com o historico real
      // (throttle interno de 1 hora por conta)
      // v1.2.249: o historico de aprendizado e' da CONTA e ja tem throttle de
      // 1 hora por conta; o import em si varre 180 dias. Fica na dona.
      if(!FleetLightMode())
         AILearningImportHistory(LearningHistoryDays);

      CScheduler::Run();
     }

//------------------------------------------------
// Atualizar Dashboard
//------------------------------------------------

   if(EnableDashboard)
     {
      DashboardUpdate();
     }

//------------------------------------------------
// System Status Snapshot (ETAPA 15.6)
// JSON para o app: health/trading/risk/ai/news/
// python/database. Throttle interno de 15s.
//------------------------------------------------

   // v1.2.249: o estado do sistema e' da CONTA, nao do grafico. A dona do
   // pipeline publica-o; as outras instancias escreviam o mesmo JSON.
   if(!FleetLightMode())
      SystemStatusUpdate();

//------------------------------------------------
// RESUMO PARA O OPERADOR (v1.2.19)
// Tambem no timer, e nao so no tick: com o mercado parado (madrugada,
// feriado, simbolo sem cotacao) nao chega tick e o dono ficaria sem saber
// em que degrau da escada cada posicao esta. O throttle interno de
// OperatorBriefSeconds impede repeticao, e a funcao e somente leitura.
//------------------------------------------------

   if(EnableOperatorBrief && PipelineIsMaster())
      OperatorBriefTick(TradesToday);

//------------------------------------------------
// Ponte app -> EA (Integration/ExternalBridge.mqh)
// Tambem aqui, e nao so no OnTick: sem tick (mercado fechado, simbolo
// parado) o app ficaria sem resposta ao ping. O throttle interno e por
// segundo, entao chamar nos dois lugares nao duplica leitura de disco.
//------------------------------------------------

   // v1.2.251 (30/11/2026) - MODO LEVE DA FROTA: a ponte externa e o hub
   // Copilot sao chamadas de REDE por instancia. Nesta frota ambas estao
   // desligadas por input, mas cada uma das 13 instancias as avaliava a cada
   // 30 s. Passam a correr so na dona do pipeline; as restantes ficam em modo
   // leve e nao geram trafego nem journal redundante.
   if(!FleetLightMode())
     {
      ExternalBridgePoll();
      CopilotHubPoll();
     }

//------------------------------------------------
// Salvar estatisticas
//------------------------------------------------

   // v1.2.10: estado da sessao (throttle interno de 300s)
   // v1.2.251 (30/11/2026) - MODO LEVE DA FROTA: estado de sessao e desempenho
   // sao estado da CONTA, nao da instancia. As 13 instancias gravavam o mesmo
   // ficheiro a cada 30 s. So a dona do pipeline grava; as instancias leves
   // continuam a LER o que ja existe (OnInit/OnDeinit mantem-se).
   if(!FleetLightMode())
     {
      SessionStateStore();

      PerformanceSave();
     }

//------------------------------------------------
// Health Monitor + Auditoria (ETAPA 6)
//------------------------------------------------

   if(EnableHealthMonitor)
     {
      HealthMonitorCheck();

      // v1.2.29 (30/10/2026) - P1.3/P0.4: este bloco era o maior emissor do
      // journal (~25 linhas por ciclo do OnTimer, por grafico). Medido na
      // janela 16:15-16:45 da v1.2.28: 959 blocos em 30 min nos 16 graficos,
      // ~60% das 40 203 linhas. Agora o bloco completo sai so quando HA algo
      // a dizer (estado nao saudavel ou mudanca de estado, no maximo 1x/5 min)
      // e o estado saudavel imprime UMA linha por hora. HealthMonitorCheck()
      // continua a rodar em todos os ciclos: muda apenas a impressao.
      static datetime s_lastHealthLog   = 0;
      static string   s_lastHealthState = "";
      const int       HEALTH_LOG_ALERT_SEC = 300;
      const int       HEALTH_LOG_QUIET_SEC = 3600;

      string healthState     = HealthGetStateString();
      bool   healthUnhealthy = (healthState != "HEALTHY");
      bool   healthChanged   = (s_lastHealthState != "" && healthState != s_lastHealthState);
      // P1.3733 (v1.2.265+): mesma causa raiz do P1.3731. As duracoes deste
      // bloco eram medidas em TimeCurrent(), que e a hora do ULTIMO tick:
      // parada no fim de semana, o intervalo nunca vence e o [HEALTH] deixa
      // de sair. Passa a relogio local (TimeLocal); os valores de mercado
      // deste retrato continuam a vir do estado real, nao do relogio.
      long   healthSince     = (s_lastHealthLog == 0 ? 2147483647 : (long)(TimeLocal() - s_lastHealthLog));
      int    healthNeedSec   = (healthUnhealthy ? HEALTH_LOG_ALERT_SEC : HEALTH_LOG_QUIET_SEC);

      if(EnableVerboseDebug && !MQLInfoInteger(MQL_TESTER) && (healthChanged || healthSince >= healthNeedSec))
        {
         s_lastHealthLog   = TimeLocal();
         s_lastHealthState = healthState;

         static datetime s_lastHealthFull = 0;
         bool healthFullDue = (s_lastHealthFull == 0 || (TimeLocal() - s_lastHealthFull) >= 3600);

         // v1.2.39 (30/10/2026) - P1.12. O bloco de 25 linhas ja tinha passado a
         // sair 1x/5 min por grafico quando o estado NAO e saudavel, mas com o
         // mercado fechado o estado fica nao-saudavel para sempre (sem tick),
         // logo o throttle por tempo nunca cortava: medido no journal de 30/10,
         // 2 064 blocos entre 16:02 e 21:44 (~9 000 linhas/hora com 16 graficos).
         // Agora o bloco COMPLETO sai 1x/hora; nos ciclos de 5 min sem mudanca de
         // estado sai UMA linha de resumo. Mudanca de estado imprime na hora.
         if((healthUnhealthy || healthChanged) && (healthChanged || healthFullDue))
           {
            s_lastHealthFull = TimeLocal();

            // v1.2.81 (02/11/2026) - P1.68: o bloco de 20 linhas foi medido
            // 152 vezes hoje. Continua a sair com TODOS os valores, agora
            // colapsado numa linha com o tag [HEALTH].
            string retratoSaude = HealthMonitorSummary() + "\n" +
                                  (EnableAuditLog ? AuditLogSummary() : "AuditLog OFF") + "\n" +
                                  ADXMetricsSummary() + " | block=" + IntegerToString(g_adxBlockCount);
            Print(JournalFit("[HEALTH] " + healthState + " | " + JournalOneLine(retratoSaude)));
           }
         else
           {
            // P1.73: o resumo de hora sai 1x por CONTA (eram 16/hora iguais).
            // Mudanca de estado continua a sair na hora, sem filtro.
            if(AccountLogGatePodeImprimir("health", 3600))
              {
               // P1.3787: 0 checagens nao e um veredicto de saude.
               string estadoSaudeHonesto = ((long)g_healthCheckCount <= 0
                                            ? "SEM CHECAGEM AINDA"
                                            : healthState);
               Print("[HEALTH] ", estadoSaudeHonesto,
                     " | uptime=", IntegerToString(HealthGetUptimeSeconds()), "s",
                     " | checks=", IntegerToString((long)g_healthCheckCount),
                     " | sem tick=", IntegerToString(HealthGetSecondsSinceTick()), "s",
                     " | resumo completo 1x/hora");
              }
           }
        }
     }

   if(EnableAuditLog)
     {
      AuditLogFlush();
     }

   //------------------------------------------------
   // Backup agendado (ETAPA 7)
   //------------------------------------------------
   // v1.2.38 (30/10/2026) - P1.11. Dois defeitos medidos neste bloco:
   //   1) o backup vivia DENTRO de `if(EnableAuditLog)`. Com o audit log
   //      desligado o BackupManager nunca corria, apesar de
   //      `EnableBackupManager=true`. Sao dois assuntos independentes: o
   //      backup passou a ter bloco proprio.
   //   2) os 16 graficos avaliavam o mesmo minuto e corriam RunBackup() no
   //      mesmo instante, copiando o MESMO conjunto de ficheiros para o
   //      MESMO destino - 16x o mesmo IO. Numa maquina que ja abortou
   //      backtests por disco cheio (0,37 GB livres em 30/10) isso e
   //      desperdicio puro. Passa a correr so na instancia mestre do
   //      pipeline (mesmo padrao do OperatorBrief acima); as restantes
   //      avisam 1x/hora.

   if(EnableBackupManager && BackupIntervalMinutes > 0)
     {
      // P1.3734 (v1.2.265+): agenda medida no relogio que avanca sempre. Em
      // TimeCurrent() o backup automatico parava em qualquer paragem longa do
      // servidor (fim de semana) e so' voltava com o primeiro tick.
      if(TimeLocal() - g_lastBackupTime >= BackupIntervalMinutes * 60)
        {
         if(!PipelineIsMaster())
           {
            static datetime s_lastBackupSkipLog = 0;

            if(TimeLocal() - s_lastBackupSkipLog >= 14400)
              {
               s_lastBackupSkipLog = TimeLocal();

               if(AccountLogGatePodeImprimir("backup_standby", 21600)) Print("[BACKUP] STANDBY | esta instancia nao e a dona do backup | esta=", ChartID(), " | dono=", PipelineMasterChart());
              }
           }
         else
           {
            g_lastBackupTime = TimeLocal();

            // P2.05: o CBackupManager publica a linha final (sucesso ou
            // problemas) com copiados, falhas e snapshot; este Print
            // repetia exactamente a mesma informacao.
            CBackupManager::RunBackup();
           }
        }
     }

//------------------------------------------------
//------------------------------------------------
// ETAPA 9 - NOTIFICATION CENTER (alertas periodicos)
//------------------------------------------------

   if(EnableNotifications)
     {
      // HealthMonitor
      if(NotifyHealth && EnableHealthMonitor)
        {
         bool healthy = HealthMonitorCheck();
         if(!healthy && !g_notifyHealthFailed)
           {
            // 14/11/2026 - P1.3642: fora de sessao declarada ABERTA o alerta
            // fica no journal e nao vai para o telefone. Pedido do dono em
            // 13/11 20:19, depois do falso ERROR das 20:02 com o mercado
            // fechado. ABERTA e o unico estado que autoriza o telemovel;
            // FECHADA e DESCONHECIDA calam o envio.
            int estadoSessao = HealthSymbolSessionState();
            string nomeSessao = (estadoSessao == HEALTH_SESSION_OPEN ? "ABERTA" :
                                 (estadoSessao == HEALTH_SESSION_CLOSED ? "FECHADA" : "DESCONHECIDA"));
            if(estadoSessao == HEALTH_SESSION_OPEN)
              {
               g_notifyHealthFailed = true;
               CNotificationCenter::SendHealthAlert(HealthMonitorSummary());
              }
            else if(DiagGateAllow(_Symbol, "SAUDE_FORA_SESSAO", nomeSessao, 900))
               Print("HEALTH: alerta de saude abafado | sessao=", nomeSessao,
                     " | fica no journal, nao vai para o telefone");
           }
         if(healthy)
            g_notifyHealthFailed = false;
        }

      // Circuit Breaker / SAFE
      if(NotifyCircuitBreaker && !CCircuitBreaker::CanTrade())
        {
         CNotificationCenter::SendCircuitBreaker(
            CCircuitBreaker::GetStateString(),
            CCircuitBreaker::GetTriggerReason()
         );
        }

      // Drawdown
      if(NotifyDrawdown && CurrentDrawdown >= NotifyDrawdownThreshold)
        {
         CNotificationCenter::SendDrawdown(CurrentDrawdown);
        }

      // Falhas de execucao (rejeicoes de ordem)
      if(NotifyExecutionFailures)
        {
         int rej = CExecutionStats::GetStats().rejected;
         if(rej > g_lastRejectedOrders)
           {
            g_lastRejectedOrders = rej;
            CNotificationCenter::SendExecutionFailure(_Symbol, "ordem rejeitada (total=" + IntegerToString(rej) + ")");
           }
        }

      // Relatorio diario (1x/dia) - v1.2.166 (P1.129): 1x por CONTA.
      // MEDIDO em Common\Files\Notifications.log: o mesmo [RELATORIO] saiu 14
      // vezes por recarga, uma por grafico, porque a ancora g_lastDailyReport
      // e por INSTANCIA e nasce a zero em cada carga. Passa a exigir o portao
      // por conta de 23 h. A primeira utilizacao do ficheiro do portao ainda
      // pode deixar passar mais do que uma instancia no mesmo segundo (a
      // licao do P2.14); a partir dai e 1 por conta e por dia.
      // P1.3734 (v1.2.265+): mesma troca de relogio do backup. Quem decide
      // quantas instancias imprimem continua a ser o portao por CONTA
      // (AccountLogGatePodeImprimir), nao o relogio.
      if(TimeLocal() - g_lastDailyReport >= 86400)
        {
         g_lastDailyReport = TimeLocal();
         if(AccountLogGatePodeImprimir("relatorio_diario", 82800))
            CNotificationCenter::SendDailyReport(DailyProfit, TradesToday, 0.0);
        }
     }

// Health Check
//------------------------------------------------

   // v1.2.27 (30/10/2026) - P0.4/P1.3: com EnableVerboseDebug=true este bloco
   // escrevia 5 linhas a cada tick (792 ocorrencias de EXECUTION SUMMARY em
   // cada 8 MB de log no backtest de 3 meses da v1.2.26). Passou a 1x/minuto.
   //
   // v1.2.30 (30/10/2026) - P1.3/P0.4 rodada 2: 1x/minuto ainda custa caro
   // porque ESTE bloco e o pai de TRES resumos: CRecoveryManager::GetHealthSummary()
   // (8 linhas "=== RECOVERY STATUS ==="), CSmartExecution::GetExecutionSummary()
   // (2 linhas "=== EXECUTION SUMMARY ===") e CSafetyManager::GetSafetySummary().
   // MEDIDO na v1.2.29, janela 17:05:00-17:08:30 (3,5 min, 16 graficos,
   // 1 426 linhas): 66 blocos RECOVERY (37% das linhas), 50 SYSTEM STATUS mais
   // 50 EXECUTION SUMMARY (28%). Nada disso era saude nem era evento: era o
   // mesmo retrato periodico. Agora, com tudo OK, sai 1x/4 h; com QUALQUER
   // problema (estado de saude != HEALTHY ou circuito aberto) ou na mudanca de
   // estado, sai em 60 s. O diagnostico nao foi removido, foi tornado raro.
   static datetime lastSystemStatusLog = 0;
   static string   lastSystemStatusState = "";
   // P1.3797 (v1.2.304): o veredicto medido (pode/bloqueado) passa a fazer
   // parte do criterio de "mudou". Sem isto, quando o operador religa o
   // "Permitir negociacao algoritmica", o retrato so mostrava a diferenca ao
   // fim do intervalo (4 h com tudo OK).
   static string   lastSystemStatusVeredicto = "";
   // P1.3733 (v1.2.265+): este retrato sai por INTERVALO medido desde a
   // ultima impressao. Medido em TimeCurrent() o intervalo nunca vence com
   // o servidor parado, e o "[STATUS] HEALTHY | ... Positions: N" que o
   // forward-gate le como proveniencia deixa de sair ao fim de semana.
   // So a DURACAO muda de relogio: diagHealthState e o CircuitBreaker
   // continuam a ler o estado medido agora.
   datetime agoraSystemStatus = TimeLocal();

   string diagHealthState = HealthGetStateString();
   bool   diagCircuitOk   = CCircuitBreaker::CanTrade();

   // P1.3797 (v1.2.304): a primeira palavra deste retrato era "HEALTHY" do
   // monitor de saude, e a linha continuava a sair com o PROGRAMA sem
   // permissao de negociar. MEDIDO 09/12/2026, 17:29-18:03, no journal do
   // expert dos dois graficos: "[STATUS] HEALTHY | [PERM] MQL_TRADE_ALLOWED=0
   // | ..." de 60 em 60 s, com o bit do programa a 0. "HEALTHY" era verdade
   // sobre o monitor e nao sobre a capacidade de negociar: a linha nao
   // nomeava um unico motivo de bloqueio.
   // Passa a haver um veredicto MEDIDO, na ordem em que o terminal aplica os
   // portoes, e a saude e o circuito passam a campos rotulados em vez de
   // emprestarem o sentido a linha. O kill switch e o getter que ja existe
   // (CKillSwitch::Ativo(), com sonda em cache de 3 s), por isso nao ha
   // leitura extra de disco por causa desta linha.
   // Isto e leitura de estado: nao altera filtro, entrada, saida, lote,
   // spread, alvo, precificacao nem qualquer parametro de risco.
   int diagPermPrograma = (int)MQLInfoInteger(MQL_TRADE_ALLOWED);
   int diagPermTerminal = (int)TerminalInfoInteger(TERMINAL_TRADE_ALLOWED);
   int diagPermConta    = (int)AccountInfoInteger(ACCOUNT_TRADE_ALLOWED);
   int diagPermExpert   = (int)AccountInfoInteger(ACCOUNT_TRADE_EXPERT);
   int diagConectado    = (int)TerminalInfoInteger(TERMINAL_CONNECTED);
   bool diagKillSwitch  = CKillSwitch::Ativo();

   string diagVeredicto = "PODE NEGOCIAR";
   if(diagConectado != 1)
      diagVeredicto = "BLOQUEADO: sem ligacao ao servidor (TERMINAL_CONNECTED=0)";
   else if(diagPermTerminal != 1)
      diagVeredicto = "BLOQUEADO: negociacao desligada no terminal (TERMINAL_TRADE_ALLOWED=0)";
   else if(diagPermConta != 1)
      diagVeredicto = "BLOQUEADO: conta sem permissao de negociar (ACCOUNT_TRADE_ALLOWED=0)";
   else if(diagPermExpert != 1)
      diagVeredicto = "BLOQUEADO: conta sem permissao para experts (ACCOUNT_TRADE_EXPERT=0)";
   else if(diagPermPrograma != 1)
      diagVeredicto = "BLOQUEADO: este grafico sem permissao do programa (MQL_TRADE_ALLOWED=0; bit por grafico, F7 > Comum)";
   else if(diagKillSwitch)
      diagVeredicto = "BLOQUEADO: kill switch armado (entradas bloqueadas ate reiniciar o EA)";
   else if(!diagCircuitOk)
      diagVeredicto = "BLOQUEADO: circuito aberto (motivo nas linhas [CIRCUIT])";

   bool   diagChanged     = ((lastSystemStatusState != "" && diagHealthState != lastSystemStatusState) ||
                             (lastSystemStatusVeredicto != "" && diagVeredicto != lastSystemStatusVeredicto));

   // v1.2.31: tres niveis, porque a v1.2.30 usava 60 s para QUALQUER estado
   // diferente de HEALTHY. Com 16 graficos multi-ativo, a maioria dos simbolos
   // fica sem tick legitimo e responde FAILURE para sempre - o "alerta" de 60 s
   // virava o proprio ruido. Circuito ABERTO e o unico caso que bloqueia ordem
   // e merece 60 s; saude degradada com sessao aberta fica em 15 min; o resto
   // em 4 h.
   // P1.3798 (v1.2.305): MEDIDO 09/12/2026, janela 18:08:04-20:02:05 (build
   // v1.2.304, 1 155 linhas de XAU_AI_PRO no journal): este retrato gastou
   // 204 [STATUS] + 189 [STATUS+] + 189 [STATUS++] = 582 linhas, METADE do
   // journal da janela, a repetir um estado BLOQUEADO que nao mudava (kill
   // switch armado desde as 18:09). O unico bloqueio que muda sozinho e o
   // circuito, e mesmo esse ja e anunciado por transicao nas linhas
   // [CIRCUIT]; os bloqueios persistentes (kill switch, permissao) so mudam
   // por accao humana e para esses 60 s eram re-anuncio puro.
   // Cadencia: mudou -> imediato (diagChanged); circuito aberto -> 300 s;
   // qualquer outro bloqueio ou saude degradada -> 900 s; tudo OK -> 4 h.
   int    diagLogSec      = 14400;
   if(diagVeredicto != "PODE NEGOCIAR")
      diagLogSec = 900;
   if(!diagCircuitOk)
      diagLogSec = 300;
   if(diagHealthState != "HEALTHY" && diagLogSec > 900)
      diagLogSec = 900;

   if(EnableVerboseDebug && !MQLInfoInteger(MQL_TESTER) &&
      (diagChanged ||
       (lastSystemStatusLog == 0 && LogSessaoPodeImprimir("status_retrato")) ||
       ((agoraSystemStatus - lastSystemStatusLog) >= diagLogSec && LogSessaoPodeImprimir("status_retrato"))))
     {
      lastSystemStatusLog = agoraSystemStatus;
      lastSystemStatusState = diagHealthState;
      lastSystemStatusVeredicto = diagVeredicto;
      // v1.2.81 (02/11/2026) - P1.68: este retrato saia em 14 linhas e foi
      // medido 586 vezes no Logs de hoje. Os valores sao os mesmos; o que
      // muda e que passam a caber numa linha, com o tag [STATUS].
      string retratoRecovery = CRecoveryManager::GetHealthSummary();
      string retratoExecucao = CSmartExecution::GetExecutionSummary();
      string retratoSeguranca = CSafetyManager::GetSafetySummary();

      // v1.2.107 (03/11/2026) - P1.97: a idade da previsao so existia dentro do
      // system_status.json e do ficheiro do ULTIMO grafico que o escreveu
      // (auditoria de 03/11: o JSON dizia age_seconds=30/stale=false enquanto
      // Data\prediction_XAUUSD.json tinha 1860 s e o limite era 900 s). O
      // [STATUS] passa a mostrar, no jornal, a idade do ficheiro do PROPRIO
      // simbolo do grafico e o limite que a reprova, para que a frescura da IA
      // seja verificavel simbolo a simbolo sem depender do heartbeat.
      // Isto e leitura de estado: nao altera filtro, entrada, saida, lote,
      // spread, alvo, precificacao nem qualquer parametro de risco.
      // v1.2.345 (19/12/2026) - R12: A IDADE DA IA PASSA A VIR TAMBEM DA CACHE.
      // MEDIDO em 19/12/2026 02:57, conta demo 1302510369, BTCUSD M15, build
      // v1.2.344, com o gateway VIVO ([AI] GATEWAY ... disponivel=true e
      // [AI] PYTHON ... CONF=41.90% no mesmo segundo): o [STATUS++] publicou
      // "[AI] BTCUSD | idade=-1s | limite=900s | estado=SEM_DADO | modelo=sem_modelo"
      // enquanto o [RESUMO] da MESMA instancia publicava "IA(BTCUSD)=SELL 41.9%
      // (ha 0s)". Duas leituras do mesmo dado, uma delas a afirmar ausencia.
      // Causa: AI_AgeSeconds fica em -1 depois de a previsao ser consumida no
      // ciclo, mas a cache por simbolo conserva o carimbo - e essa cache e a
      // fonte que o [RESUMO] usa. Agora, quando a leitura directa nao tem idade,
      // o [STATUS] cai na cache do PROPRIO simbolo e diz de onde veio
      // (fonte=cache); se nem a cache tiver carimbo, publica IDADE_NAO_MEDIDA em
      // vez de SEM_DADO, que se lia como "a IA nao existe" quando o que faltava
      // era a MEDICAO. SO LEITURA DE ESTADO: nenhuma decisao, limiar, lote, SL,
      // TP, RR ou regra de entrada muda.
      double idadeIA=AI_AgeSeconds;
      string fonteIdadeIA="leitura";

      if(idadeIA < 0.0)
        {
         string sCacheIA=""; double cCacheIA=0.0; datetime wCacheIA=0;

         if(AIStateForSymbol(NormalizeAISymbol(_Symbol), sCacheIA, cCacheIA, wCacheIA) &&
            wCacheIA > 0)
           {
            long idadeCache=(long)AIClockRelogio()-(long)wCacheIA;
            if(idadeCache < 0)
               idadeCache=0;

            idadeIA=(double)idadeCache;
            fonteIdadeIA="cache";
           }
        }

      string retratoAI =
         StringFormat("[AI] %s | idade=%ds | limite=%ds | estado=%s | modelo=%s | fonte=%s",
                      _Symbol,
                      (int)idadeIA,
                      MaxPredictionAgeSec,
                      (AI_IsStale ? "VENCIDA"
                                  : (idadeIA < 0.0 ? "IDADE_NAO_MEDIDA" : "OK")),
                      (AI_ModelVersion == "" ? "sem_modelo" : AI_ModelVersion),
                      fonteIdadeIA);
      // v1.2.110 (03/11/2026) - P1.98: o bit de permissao do PROGRAMA e POR
      // GRAFICO (MQL_TRADE_ALLOWED), nao do terminal nem do .ex5. A auditoria de
      // 03/11 mostrou o grafico XAUUSD com este bit a 0 enquanto outro grafico
      // negociava, e a unica prova de =1 era o snapshot de INIT do ULTIMO grafico
      // que escreveu ProductionChecklist.txt (que nem sempre e o grafico em
      // causa). O [STATUS] passa a trazer os cinco bits medidos AGORA, nesta
      // instancia, para que a permissao seja verificavel no jornal por grafico.
      // Isto e leitura de estado: nao altera filtro, entrada, saida, lote,
      // spread, alvo, precificacao nem qualquer parametro de risco.
      // P1.3797 (v1.2.304): quatro seccoes numa so linha nao cabiam no
      // limite de 511 caracteres e o corte comia o fim - o journal mostrava
      // "... | Last Q ... [CORTADO]" e as ultimas seccoes desapareciam sem
      // que a linha o dissesse. Passa a 3 linhas com tag propria, cada uma
      // passada pelo JournalFit, para que nenhuma seccao se perca no corte.
      string retratoStatus =
         StringFormat("[STATUS] veredicto=%s | saude=%s | circuito=%s | [PERM] MQL_TRADE_ALLOWED=%d | TERMINAL_TRADE_ALLOWED=%d | ACCOUNT_TRADE_ALLOWED=%d | ACCOUNT_TRADE_EXPERT=%d | TERMINAL_CONNECTED=%d | kill_switch=%s",
                      diagVeredicto, diagHealthState, (diagCircuitOk ? "FECHADO" : "ABERTO"),
                      diagPermPrograma, diagPermTerminal, diagPermConta, diagPermExpert, diagConectado,
                      (diagKillSwitch ? "ARMADO" : "LIVRE"));
      Print(JournalFit(JournalOneLine(retratoStatus)));
      string retratoExecucaoLinha = "[STATUS+] " + retratoRecovery + " | " + retratoExecucao;
      Print(JournalFit(JournalOneLine(retratoExecucaoLinha)));
      string retratoSegurancaLinha = "[STATUS++] " + retratoSeguranca + " | " + retratoAI;
      Print(JournalFit(JournalOneLine(retratoSegurancaLinha)));
     }
  }

//==================================================
// ON DEINIT
//==================================================

//+------------------------------------------------------------------+
//|                                                                  |
//+------------------------------------------------------------------+
double OnTester()
  {
   const double profit       = TesterStatistics(STAT_PROFIT);
   const double profitFactor = TesterStatistics(STAT_PROFIT_FACTOR);
   const double drawdownPct  = TesterStatistics(STAT_EQUITY_DDREL_PERCENT);
   const double trades       = TesterStatistics(STAT_TRADES);

// O criterio so ordena os passes do Strategy Tester; nunca altera ordens.
   if(trades <= 0.0 || profit <= 0.0 || profitFactor <= 1.0)
      return 0.0;

   return (profit * profitFactor) / (1.0 + MathMax(0.0, drawdownPct));
  }

//+------------------------------------------------------------------+
//|                                                                  |
//+------------------------------------------------------------------+
void OnDeinit(
   const int reason
)
  {
   // v1.2.88 (02/11/2026) - P1.75: eram 3 linhas decorativas no inicio do
   // encerramento (2 separadores + "FINALIZANDO" + "Reason=") e mais 2 no fim.
   // MEDIDO no Logs de 02/11, janela 19:34-19:40: 32 separadores "====", 16
   // "XAU_AI_PRO FINALIZANDO", 16 "Reason=N", 16 "XAU_AI_PRO FINALIZADO" e 16
   // "SYSTEM CLOSED" = 96 linhas para dizer que 16 graficos fecharam. Passa a
   // sair UMA linha [STOP] no fim, com simbolo, motivo e equity.

//================================================
// PARAR TIMER
//================================================

// ETAPA 15.6: sinaliza parada no event stream
   EventSystemStop("reason=" + IntegerToString(reason));
   EventShutdown();

// v1.2.0 - SALVAR RESUMO (win rate) em FILE_COMMON
   // v1.2.10: ultimo estado antes de sair (forca gravacao, ignora throttle)
   SessionStateStore();
   StatisticsSaveSummary();
   QuantSaveReport();   // ETAPA 14: matriz quantitativa (FILE_COMMON)
   // v1.2.83 (02/11/2026) - P1.70: o retrato quantitativo (14 linhas) e o
   // benchmark (10 linhas) saiam no encerramento de CADA uma das 16
   // instancias, e cada reanexacao produz 16 encerramentos. MEDIDO em
   // 02/11/2026 no MQL5\Logs: QUANT MATRIX 316 linhas, BENCHMARK 625,
   // BACKTEST ANALYZER 948 - quase tudo copia de [Trades=0 / PF=0.00].
   // O CSV continua a ser gravado (QuantSaveReport acima); o jornal de
   // producao deixa de repetir a mesma tabela. No tester continua igual.
   if(MQLInfoInteger(MQL_TESTER))
      Print(QuantSummary());

   // P1.17: auditoria do portao de diagnostico (linhas abafadas nesta sessao)
   if(LogInicioDetalhe()) Print(DiagGateSummary());

   EventKillTimer();


//================================================
// DESABILITAR SISTEMA
//================================================

   SystemInitialized=false;

   TradingEnabled=false;


//================================================
// SHUTDOWN DOS MODULOS
//================================================

   ShutdownModules();

//================================================
// MONITORING & AUDITORIA (ETAPA 6)
//================================================

   if(EnableHealthMonitor)
     {
      HealthMonitorShutdown();
     }

   if(EnableAuditLog)
     {
      AuditLogClose();
     }

   ForwardLogClose(); // ETAPA 13: pecha CSV de sesion de forward test (flush+close)

//================================================
// REPLAY (ETAPA 7)
//================================================

   if(EnableReplay)
      ReplayEngineClose();

//================================================
// ETAPA 8 - BACKTEST ANALYZER + BENCHMARK
//================================================

   if(EnableBacktestAnalyzer)
      BacktestClose();

   // v1.2.83 (02/11/2026) - P1.70: mesma razao do P1.70 acima - o relatorio
   // de benchmark volta a sair so no tester; BenchmarkReport.txt continua
   // a ser gravado em FILE_COMMON por LogComparison.
   if(EnableBenchmark && MQLInfoInteger(MQL_TESTER))
      CBenchmarkEngine::LogComparison();

//================================================
// ETAPA 9 - NOTIFICATION CENTER (encerramento)
//================================================

   if(EnableNotifications)
     {
      if(reason == REASON_INITFAILED)
         CNotificationCenter::SendError("EA", "falha na inicializacao");

      // v1.2.166 (P1.129): 14 graficos enviavam 14 notificacoes do MESMO
      // encerramento. MEDIDO em Common\Files\Notifications.log: [SISTEMA] EA
      // finalizado (reason=9) saiu 14 vezes as 20:26:51, 13 as 20:40:11 e
      // (reason=2) 14 vezes na recarga das 20:05:05. Os motivos que acordam
      // TODAS as instancias no mesmo segundo (recompilacao, conta, template e
      // fecho do terminal) passam a sair so da dona do pipeline, com o portao
      // por conta de 120 s por cima; os restantes continuam no portao.
      bool finalizadoPermitido = true;

      if(!MQLInfoInteger(MQL_TESTER))
        {
         bool simultaneo = (reason == REASON_RECOMPILE || reason == REASON_ACCOUNT ||
                            reason == REASON_TEMPLATE || reason == REASON_CLOSE);

         if(simultaneo && PipelineMasterFresh())
            finalizadoPermitido = (ChartID() == PipelineMasterChart()) &&
                                 AccountLogGatePodeImprimir("ea_finalizado_" + IntegerToString(reason), 120);
         else
            finalizadoPermitido = AccountLogGatePodeImprimir("ea_finalizado_" + IntegerToString(reason), 120);
        }

      if(finalizadoPermitido)
         CNotificationCenter::SendSystemAlert("EA finalizado (reason=" + IntegerToString(reason) + ")");
      CNotificationCenter::LogStatus();
     }

//================================================
// ETAPA 10 - CONFIG + VERSION (encerramento)
//================================================

   CConfigManager::LogStatus();
   CVersionManager::LogStatus();


//================================================
// LOG FINAL
//================================================

   // v1.2.88 (02/11/2026) - P1.75: uma linha por instancia em vez de cinco.
   // P2.13 (03/11/2026): MEDIDO no journal do expert - cada reload deixa uma
   // rajada de linhas [STOP], todas no mesmo segundo, com o mesmo motivo e a
   // mesma equity, uma por grafico (21:15:11 e 21:19:10 de 03/11, 15 linhas
   // cada). O motivo NOVO continua a sair na hora; a rajada do reload, que
   // repete o mesmo motivo, passa a 1 linha por conta. No tester nao ha portao
   // e a linha sai sempre, como antes.
   // P2.14 (03/11/2026): o portao por conta sozinho ainda deixava passar a
   // rajada na PRIMEIRA utilizacao - o ficheiro do portao nao existia, as 15
   // instancias leram "nunca impresso" ao mesmo tempo e escreveram todas.
   // MEDIDO no journal do expert: o reload de 21:29:47 (o primeiro com o
   // P2.13) deixou 15 linhas "[STOP] <SYM> | motivo=2 | equity=12592.02"; o
   // reload seguinte, as 21:32:13, ja deixou 1. O reload de recompilacao
   // (REASON_RECOMPILE) acorda TODAS as instancias no mesmo segundo, portanto
   // essa linha passa a sair so da dona do pipeline - eleicao que ja existe,
   // e uma so por conta. Qualquer outro motivo (fecho de um grafico, mudanca
   // de periodo, parametros) nao e simultaneo e continua a passar pelo portao
   // por conta, 1x/120 s. Sem dona publicada (init falhado ou guarda
   // desligada) o portao volta a decidir, como antes.
   bool stopLogPermitido = true;

   if(!MQLInfoInteger(MQL_TESTER))
     {
      // PipelineMasterFresh (nao PipelineMasterChart): id publicado com
      // batimento fresco. Dono morto ou batimento velho -> portao por conta.
      if(reason == REASON_RECOMPILE && PipelineMasterFresh())
         stopLogPermitido = (ChartID() == PipelineMasterChart());
      else
         stopLogPermitido = AccountLogGatePodeImprimir("stop_" + IntegerToString(reason), 120);
     }

   if(stopLogPermitido)
      Print("[STOP] ", _Symbol, " | motivo=", reason,
            " | equity=", DoubleToString(AccountInfoDouble(ACCOUNT_EQUITY), 2),
            " | gravacao de estado/resumo/relatorios NAO verificada por esta linha");

   // v1.2.95 (02/11/2026) - P1.83: flush + close do logger de ficheiro que
   // o OnInit passou a abrir. Sem isto, o handle morria com a instancia e as
   // ultimas linhas podiam nao chegar ao disco.
   LoggerClose();
  }

//+------------------------------------------------------------------+



