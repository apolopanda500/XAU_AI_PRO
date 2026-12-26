import { useEffect, useMemo, useState } from 'react';
import EditarConexao from './EditarConexao';
import { contaAtivaId, definirEscopoAtivo, escopoAtivo, limparEscopoAtivo } from '../lib/escopoAtivo';
import {
  connectionAction,
  detectTerminal,
  exigePassphrase,
  marketsFor,
  requestConnection,
  saveExchange,
  ROTULO_BROKER,
  type Broker,
  type Connection,
  type TerminalAccount,
} from '../lib/connections';
import {
  resumoSincronizacaoMt5,
  sincronizarMercadosMt5,
} from '../lib/sincronizarMt5';

const TODAS: Broker[] = ['mt5', 'binance', 'mexc', 'bybit', 'okx'];

export default function ConnectionSettings() {
  const [broker, setBroker] = useState<Broker>('mt5');
  /*
    O MERCADO NASCE ESCOLHIDO (05/10/2026).

    Começava em `''`, e a pendência "Escolha o mercado" mantinha o botão de
    salvar cinza numa tela que já mostra corretora, mercado e campos prontos —
    sem nada visualmente faltando. O operador não tinha o que clicar para
    destravar.

    Agora nasce no primeiro mercado da corretora, exatamente como `trocaBroker`
    já fazia ao trocar de corretora. E não é presunção de ATIVO nem de
    CORRETORA: o mercado é a divisão que o app oferece para aquela corretora
    (`marketsFor`), e o operador troca numa linha se quiser outra.
  */
  const [market, setMarket] = useState<string>(() => marketsFor('mt5')[0] ?? '');
  const [name, setName] = useState('');
  const [server, setServer] = useState('');
  const [key, setKey] = useState('');
  const [secret, setSecret] = useState('');
  const [passphrase, setPassphrase] = useState('');
  const [rows, setRows] = useState<Connection[]>([]);
  const [account, setAccount] = useState<TerminalAccount | null>(null);
  const [status, setStatus] = useState('');
  const [busy, setBusy] = useState(false);
  const [verified, setVerified] = useState<Record<string, string>>({});
  const precisaPassphrase = exigePassphrase(broker);

  /**
   * O QUE FALTA PARA PODER SALVAR — escrito, não só desabilitado.
   *
   * MEDIDO (05/10/2026): o botão ficava `disabled` enquanto não houvesse NOME
   * digitado, e para MT5 o nome é OPCIONAL — `save()` usa o nome do terminal
   * quando o campo está vazio. Resultado: o operador que só queria sincronizar
   * a sessão do MT5 via um botão morto, sem nenhuma explicação na tela. É a
   * "dificuldade" de configurar conta.
   *
   * Botão desabilitado SEM dizer o que falta é um botão quebrado com aparência
   * de espera. Aqui a lista aparece junto do botão.
   */
  const pendencias = useMemo<string[]>(() => {
    const lista: string[] = [];
    if (!market) lista.push('Escolha o mercado');
    if (broker === 'mt5') {
      if (!account) lista.push('Abra e logue no MetaTrader 5 — nenhuma sessão detectada');
    } else {
      if (!name.trim()) lista.push('Dê um nome à conexão');
      if (!key.trim()) lista.push('Cole a API key');
      if (!secret.trim()) lista.push('Cole o secret');
      if (precisaPassphrase && !passphrase.trim()) lista.push('Cole a passphrase');
    }
    return lista;
  }, [market, broker, account, name, key, secret, passphrase, precisaPassphrase]);
  const load = async () => {
    const data = await requestConnection('/api/connections');
    setRows(data.connections ?? []);
  };
  const sync = async () => {
    setAccount(null);
    const current = await detectTerminal();
    setAccount(current);
    setStatus(`MT5 sincronizado: ${current.login} · ${current.server}.`);
  };
  useEffect(() => {
    let active = true;
    requestConnection('/api/connections')
      .then((data) => {
        if (active) setRows(data.connections ?? []);
      })
      .catch(() => {
        if (active) setStatus('Gateway indisponível. Tente novamente.');
      });
    detectTerminal()
      .then((current) => {
        if (active) setAccount(current);
      })
      .catch(() => {
        if (active) setAccount(null);
      });
    return () => {
      active = false;
    };
  }, []);
  const run = async (task: () => Promise<void>) => {
    if (busy) return;
    setBusy(true);
    setStatus('Verificando…');
    try {
      await task();
    } catch (error) {
      setStatus(error instanceof Error ? error.message : 'Falha na comunicação com o gateway.');
    } finally {
      setBusy(false);
    }
  };
  // Trocar de corretora limpa o segredo: a passphrase de uma exchange nao
  // pertence a outra, e manter o campo preenchido convida a gravar errado.
  //
  // O NOME tbem e limpo. Sem isso, ao voltar para a corretora anterior o
  // campo continuava com o rotulo da outra e o `id` gerado apontava para uma
  // conexao com nome trocado — conexao nova silenciosa a cada troca.
  const trocaBroker = (proxima: Broker) => {
    setBroker(proxima);
    setMarket(marketsFor(proxima)[0] ?? '');
    setName('');
    setServer('');
    setKey('');
    setSecret('');
    setPassphrase('');
    setStatus('');
  };
  // MT5 GRAVA A CONEXAO COMO AS OUTRAS (2026-09-30)
  //
  // Antes: `if (broker === 'mt5') { await sync(); return; }` — o MT5 lia a
  // sessao e nao criava registro nenhum. A linha dele era filtrada da tabela
  // (linha 113), entao o operador via as exchanges e nao via o proprio
  // terminal. Isso e MT5 como caminho paralelo, que e a regra que o projeto
  // proibe: a diferenca real dele e o CAMPO (login/servidor em vez de
  // API key), nao o fluxo.
  //
  // O nome da conexao do MT5 vem do proprio terminal, para o operador nao
  // ter que inventar um apelido so para a linha aparecer.
  const save = async () => {
    if (broker === 'mt5') {
      /*
        UM CLIQUE, TODOS OS MERCADOS (25/11/2026).
        ==========================================
        Antes aqui so entrava `market` — o mesmo mercado do `<select>`. O
        operador cadastrava forex e achava que cripto/indices ficavam de fora.
        O catalogo MT5 tem nove mercados e a sessao do terminal serve todos;
        `sincronizarMercadosMt5` faz o mesmo caminho de leitura/gravacao em
        cada um, sem ordem. O `<select>` agora escolhe qual mercado fica ATIVO,
        nao quais mercados sao cadastrados.
      */
      const relatorio = await sincronizarMercadosMt5({ nome: name, servidor: server });
      setAccount(relatorio.conta);
      await load();
      setVerified((values) => ({
        ...values,
        ...Object.fromEntries(
          relatorio.validadas.map((id) => [id, 'Sessão do terminal']),
        ),
      }));
      /*
        SINCRONIZAR TAMBEM ESCOLHE (11/10/2026, fim do beco sem saida).
        ================================================================
        MEDIDO no app instalado: "Sem corretora escolhida" em toda a ROBO com
        o MT5 conectado e sessao detectada — e NADA no app gravava
        `xau-active-account` (`definirEscopoAtivo` nao tinha um chamador
        sequer). A recusa mandava "escolher a conta" para telas onde a escolha
        nao existia. Sincronizar o terminal E a escolha: passou no teste de
        leitura, virou a conta ativa da ROBO.
      */
      const mercadoAtivo = relatorio.ids[market] ? market : relatorio.mercados[0];
      definirEscopoAtivo('mt5', mercadoAtivo, relatorio.ids[mercadoAtivo]);
      setStatus(resumoSincronizacaoMt5(relatorio));
      return;
    }
    const id = await saveExchange(broker, market, name, key, secret, passphrase);
    setKey('');
    setSecret('');
    setPassphrase('');
    await load();
    try {
      await connectionAction(id, 'test');
      setVerified((values) => ({ ...values, [id]: 'Leitura validada' }));
      // Salvar + validar TAMBEM escolhe (mesmo motivo do MT5 acima): quem
      // acabou de provar a credencial escolheu operar por ela. O ID da
      // conexao vai junto — mesma razao do caminho MT5 acima.
      definirEscopoAtivo(broker, market, id);
      setStatus(
        'Credenciais salvas e leitura da conta validada — marcada como conta ativa. Nenhuma ordem foi enviada.',
      );
    } catch {
      setVerified((values) => ({ ...values, [id]: 'Falha na validação' }));
      throw new Error(
        'Credenciais salvas, mas a conexão não foi validada. Confira permissões de leitura, restrições de IP e mercado.',
      );
    }
  };
  /*
    ESCOLHER A CONTA E UMA ACAO PROPRIA (22/10/2026)
    =================================================
    MEDIDO no app instalado: as tres conexoes apareciam como ativas, o botao de
    cada linha dizia "Desativar" e NAO existia como dizer qual delas o app usa.
    A escolha so era gravada dentro de `action('activate')`, que so acontece no
    caminho inverso (linha desativada -> "Ativar"). Com tudo ativo, o operador
    nao tinha esse caminho: a ROBO ficava sem escopo, a faixa dizia "sem
    corretora", o seletor nao listava o catalogo e o AUTO recusava com "sem
    catalogo da corretora". A recusa estava certa; a acao para sair dela nao
    existia na tela.

    "Usar esta conta" grava o escopo (broker + market) e o ID da conexao, que e
    o que o motor le depois. Nao mexe em `active` do gateway: desativar uma
    conta e outra coisa, e o codigo ja tratava as duas como uma so.
  */
  const escolherConta = (linha: { id: string; broker: string; market: string }) => {
    definirEscopoAtivo(linha.broker, linha.market, linha.id);
    setStatus(`${linha.id.split(':').slice(2).join(':') || linha.id} passa a ser a conta usada pelo app.`);
    void load();
  };

  const escopo = escopoAtivo();
  const idEscolhido = contaAtivaId();
  const emUso = (linha: { id: string; broker: string; market: string }) =>
    Boolean(escopo.broker) &&
    linha.broker === escopo.broker &&
    (idEscolhido ? idEscolhido === linha.id : linha.market === escopo.market);

  /*
    UMA CONTA, NOVE MERCADOS (23/12/2026)
    =====================================
    O MT5 expoe a MESMA conta numa conexao por mercado (forex, metais,
    indices...). A tabela listava "Demo Account @ XMGlobal-MT5 6 ·
    1302510369" NOVE vezes, cada uma com o proprio "Usar esta conta" - o dono
    leu como CONTAS FANTASMAS, e com razao: nada na tela dizia que era a
    mesma conta.

    Agrupado por conta: os mercados viram chips (trocam o mercado ativo do
    app) e as acoes valem para o mercado escolhido. Nenhuma linha e
    escondida - continua sendo possivel testar, desativar ou excluir cada
    mercado, mas a tela mostra UMA conta.
  */
  const gruposMt5 = useMemo(() => {
    const mapa = new Map<string, Connection[]>();
    for (const row of rows) {
      if (row.broker !== 'mt5') continue;
      const conta = row.id.split(':').slice(2).join(':') || row.id;
      mapa.set(conta, [...(mapa.get(conta) ?? []), row]);
    }
    return [...mapa.entries()];
  }, [rows]);
  const outrasLinhas = useMemo(() => rows.filter((row) => row.broker !== 'mt5'), [rows]);

  const action = async (id: string, command: 'test' | 'activate' | 'deactivate') => {
    setVerified((values) => ({ ...values, [id]: 'Não verificada' }));
    await connectionAction(id, command);
    await load();
    /*
      ATIVAR NA TABELA TAMBEM ESCOLHE (11/10/2026, mesmo beco sem saida do
      `save`). O botao "Ativar" da linha e a escolha EXPLICITA de conta — e a
      ROBO le a escolha do `localStorage`. Sem esta linha, ativar no gateway
      nao mudava nada na ROBO, e a recusa "escolha a conta" continuava mesmo
      com a conta ativa. Desativar a conta ESCOLHIDA limpa a escolha, pelo
      motivo inverso: senao a ROBO falaria da corretora que acabou de cair.
    */
    if (command === 'activate') {
      const linha = rows.find((r) => r.id === id);
      // O ID da linha e a escolha EXPLICITA de conta (22/10/2026): duas
      // contas MT5 ativas se distinguem so pelo ID, e e ele que o motor
      // recebe via `/api/auto/config` na hora de ligar.
      if (linha) definirEscopoAtivo(linha.broker, linha.market, linha.id);
    } else if (command === 'deactivate') {
      const linha = rows.find((r) => r.id === id);
      const atual = escopoAtivo();
      if (linha && linha.broker === atual.broker && linha.market === atual.market) {
        limparEscopoAtivo();
      }
    }
    setVerified((values) => ({
      ...values,
      [id]: command === 'deactivate' ? 'Desativada' : 'Leitura validada',
    }));
    setStatus(
      command === 'deactivate' ? 'Conexão desativada no aplicativo.' : 'Leitura da conta validada.',
    );
  };

  return (
    <div className="card compact-card connection-manager">
      <h2>Contas e conexões</h2>
      {/*
        ONDE A CORRETAORA É ESCOLHIDA, DE VERDADE
        ==========================================
        Antes o `select` estava DENTRO do `<fieldset disabled={busy}>` de
        criação. Bastava uma validação em voo e a troca de corretora era
        bloqueada junto — o operador ficava preso na corretora que deu erro
        de leitura, sem caminho para sair. Agora a escolha fica acima do
        fieldset: trocar corretora é sempre possível.
      */}
      <p className="muted">
        MT5 usa a sessão do terminal. Binance e MEXC usam API key e secret. Validar leitura não
        autoriza negociação.
      </p>

      {/*
        A SESSÃO DO TERMINAL, LIDA DE VERDADE.

        `account` é null até a detecção responder, e as duas coisas possíveis
        depois dela — "não há terminal aberto" e "falhou a leitura" — não podem
        virar a mesma tela vazia. Sem esta linha, o campo "Login do terminal"
        mostra "Nenhuma sessão detectada" e o operador não sabe se falta abrir
        o MT5 ou se o app que não conseguiu ler.
      */}
      {broker === 'mt5' && (
        <p className={`hint ${account ? 'con-ok' : 'con-aviso'}`}>
          {account
            ? `Sessão detectada: ${account.login} · ${account.server}.`
            : 'Nenhuma sessão do MetaTrader 5 detectada. Abra o terminal e logue na conta.'}
        </p>
      )}

      {/*
        A CONFERÊNCIA QUE VALE MAIS QUE O CAMPO.

        MEDIDO: o campo "Servidor" é o nome que VOCÊ escreve, e a sessão real
        vem do terminal. Se divergirem, a tela mentiria sobre onde a ordem vai
        sair — que é o defeito mais caro desta tela: o operador acredita na linha
        errada e a ordem vai para a outra corretora.

        Por isso a divergência é dita na tela, em vez de ser discoverta na hora
        do envio. Trocar o servidor de verdade continua sendo no terminal; aqui
        só se avisa que os dois lados estão diferentes.
      */}
      {broker === 'mt5' &&
        account &&
        server.trim() &&
        server.trim().toLowerCase() !== String(account.server || '').toLowerCase() && (
          <p className="hint con-aviso" role="status">
            A conexão está marcada como <strong>{server.trim()}</strong>, mas o terminal está
            logado em <strong>{account.server}</strong>. Troque o servidor no terminal e
            clique em Sincronizar MT5 — o app não troca de servidor sozinho.
          </p>
        )}
      <div className="order-ticket-grid">
        {/*
          A CORRETAORA NUNCA TRAVA.

          O comentário acima diz que a escolha ficou fora do `<fieldset
          disabled>` justamente para o operador poder sair da corretora que deu
          erro. Mas o `disabled={busy}` aqui desfazia isso: durante a validação
          — que é o momento exato em que se quer trocar de caminho — a troca
          ficava bloqueada. Comentário que mente sobre o próprio código é a
          forma mais cara de defeito, porque ninguém vai conferi-lo.
        */}
        <label className="field">
          Corretora
          <select value={broker} onChange={(event) => trocaBroker(event.target.value as Broker)}>
            {TODAS.map((value) => (
              <option key={value} value={value}>
                {ROTULO_BROKER[value]}
              </option>
            ))}
          </select>
        </label>
        <label className="field">
          Mercado
          <select value={market} onChange={(event) => setMarket(event.target.value)}>
            {marketsFor(broker).map((value) => (
              <option key={value} value={value}>
                {value}
              </option>
            ))}
          </select>
        </label>
      </div>
      {broker === 'mt5' && (
        <p className="hint">
          Sincronizar MT5 registra todos os mercados do terminal de uma vez. O mercado
          escolhido acima e apenas o que fica ativo para o app.
        </p>
      )}

<fieldset disabled={busy} style={{ border: 0, padding: 0 }}>
        <div className="order-ticket-grid">
          {broker === 'mt5' ? (
            <>
              {/*
                MT5 NAO TEM CAMPO DE SENHA AQUI — E ISSO E INTENCIONAL
                ==========================================================
                O `readOnly` nos dois campos de MT5 não é falha: login e
                servidor são DADOS DA SESSÃO, lidos do terminal que já está
                aberto. Digitá-los aqui não conecta nada — o app não guarda
                senha de terminal em lugar nenhum.

                O que o operador digita de verdade, quando a corretora é
                sessão, é o NOME da conexão (que é o rótulo da linha na
                tabela). Antes esse campo só existia para exchanges, e uma
                conexão de sessão ficava com nome automático vindo do
                terminal — sem forma de renomear. Agora o campo existe
                para os dois caminhos.
              */}
              <label className="field">
                Nome da conexão
                <input
                  value={name}
                  placeholder="padrão: nome e servidor do terminal"
                  onChange={(event) => setName(event.target.value)}
                />
              </label>
              {/*
                SERVIDOR — EDITÁVEL, e sem senha. (05/10/2026)

                O dono pediu: "adicionar servidores e poder trocar eles estilo
                MT5". A escolha de desenho, confirmada com ele: **vários
                servidores viram contas distintas**, e o app nunca guarda a
                senha do terminal.

                O PORQUÊ DE NÃO SER UM TROCADOR DE VERDADE
                ---------------------------------------------
                MEDIDO: o MT5 não expõe lista de servidores nem de contas.
                `account_info()` devolve só a sessão atual, e os servidores ficam
                em `accounts.dat`, cifrado. Trocar de servidor na prática exige
                **autenticar** naquela conta — login e senha do terminal.

                Então este campo é o NOME do servidor, e ele vai para o rótulo da
                conexão. É isso que permite dois servidores da mesma corretora
                como duas linhas distintas, e o operador troca pela tela de
                conexões — **a troca verdadeira acontece no terminal**, que
                é onde o login existe.

                O app continua sendo fail-closed: sem sessão do terminal
                aberta, este campo não conecta nada. Dizer o nome do servidor não
                é autenticar nele.
              */}
              <label className="field">
                Servidor
                <input
                  value={server}
                  onChange={(event) => setServer(event.target.value)}
                  placeholder={account?.server || 'ex.: XMGlobal-MT5 14'}
                  aria-label="Servidor do terminal"
                />
              </label>
              <label className="field">
                Login do terminal
                <input
                  readOnly
                  value={account?.login ?? ''}
                  placeholder="Nenhuma sessão detectada"
                />
              </label>
            </>
          ) : (
            <>
              <label className="field">
                Nome
                <input value={name} onChange={(event) => setName(event.target.value)} />
              </label>
              <label className="field">
                API key
                <input
                  type="password"
                  autoComplete="off"
                  value={key}
                  onChange={(event) => setKey(event.target.value)}
                />
              </label>
              <label className="field">
                Secret
                <input
                  type="password"
                  autoComplete="off"
                  value={secret}
                  onChange={(event) => setSecret(event.target.value)}
                />
              </label>
              {precisaPassphrase && (
                <label
                  className="field"
                  title="A OKX recusa a conexão sem a passphrase criada junto com a API key"
                >
                  <span>Passphrase</span>
                  <input
                    type="password"
                    autoComplete="off"
                    value={passphrase}
                    onChange={(event) => setPassphrase(event.target.value)}
                  />
                </label>
              )}
            </>
          )}
        </div>
        {broker !== 'mt5' && precisaPassphrase && (
          <p className="hint">
            A {ROTULO_BROKER[broker]} exige a passphrase gerada junto com a API key. Sem ela a
            corretora recusa a leitura.
          </p>
        )}
        {broker === 'mt5' && (
          <p className="hint">
            Entre na conta pelo MetaTrader 5 e deixe o terminal aberto. O aplicativo detecta a
            sessão existente, sem guardar senha, trocar contas ou controlar o EA.
          </p>
        )}
        <button
          type="button"
          className="btn primary"
          disabled={busy || pendencias.length > 0}
          onClick={() => void run(save)}
        >
          {busy ? 'Verificando…' : broker === 'mt5' ? 'Sincronizar MT5' : 'Salvar e validar API'}
        </button>

        {/*
          POR QUE O BOTÃO ESTÁ CINZA.

          A lista é o que transforma um botão morto em uma instrução. Antes o
          operador via o botão apagado e não tinha como saber o que faltava —
          e no MT5 o que faltava era um NOME que nem era obrigatório.
        */}
        {pendencias.length > 0 && (
          <ul className="hint con-pendencias">
            {pendencias.map((item) => (
              <li key={item}>{item}</li>
            ))}
          </ul>
        )}
        {/*
          Botão desabilitado sem nome é melhor do que erro depois do clique:
          `saveExchange` recusa conexão sem nome, e a recusa chegava como
          exceção em vez de o campo simplesmente não estar pronto.
        */}
      </fieldset>
      <p role="status" aria-live="polite">
        {status}
      </p>
      <div className="table-scroll">
        <div className="table-scroll-wrapper"><table className="tbl compact-table tabela-conexoes">
          <thead>
            <tr>
              <th>Conexão</th>
              <th>Corretora</th>
              <th>Mercado</th>
              <th>Estado</th>
              <th>Ações</th>
            </tr>
          </thead>
          <tbody>
            {gruposMt5.map(([conta, linhas]) => {
              const atual = linhas.find((l) => l.market === market) ?? linhas[0];
              const uso = linhas.some((l) => emUso(l));
              return (
                <tr key={`mt5:${conta}`}>
                  <td data-label="Conexão">{conta}</td>
                  <td data-label="Corretora">MT5</td>
                  <td data-label="Mercado">
                    <span className="mercados-chips">
                      {linhas.map((l) => (
                        <button
                          key={l.id}
                          type="button"
                          className={`chip chip-mercado${l.market === atual.market ? ' ok' : ''}`}
                          onClick={() => setMarket(l.market)}
                          title={
                            emUso(l)
                              ? `${l.market} (em uso pelo app)`
                              : `Escolher o mercado ${l.market}`
                          }
                        >
                          {l.market}
                        </button>
                      ))}
                    </span>
                  </td>
                  <td data-label="Estado">
                    {uso
                      ? 'Em uso'
                      : atual.active === false
                        ? 'Desativada'
                        : (verified[atual.id] ?? 'Salva · não verificada')}
                  </td>
                  <td data-label="Ações">
                    <div className="conexao-acoes">
                      <button
                        disabled={busy}
                        className="btn xs ghost"
                        onClick={() => void run(() => action(atual.id, 'test'))}
                      >
                        Testar leitura
                      </button>
                      <EditarConexao linha={atual} aoTerminar={load} />
                      {emUso(atual) ? (
                        <span className="chip ok" title="A conta que o ROBÔ usa">
                          Em uso
                        </span>
                      ) : (
                        <button
                          disabled={busy}
                          className="btn xs"
                          onClick={() => escolherConta(atual)}
                          title="O ROBÔ passa a usar esta conta no mercado escolhido"
                        >
                          Usar esta conta
                        </button>
                      )}
                      <button
                        disabled={busy}
                        className="btn xs ghost"
                        onClick={() =>
                          void run(() =>
                            action(atual.id, atual.active === false ? 'activate' : 'deactivate'),
                          )
                        }
                      >
                        {atual.active === false ? 'Ativar' : 'Desativar'}
                      </button>
                    </div>
                  </td>
                </tr>
              );
            })}
            {outrasLinhas.map((row) => (
              <tr key={row.id}>
                {/*
                  ROTULO POR CELULA (25/11/2026): no celular a tabela vira
                  bloco e o `thead` some; sem `data-label` o valor fica solto
                  e o operador nao sabe qual coluna e aquela. O atributo e
                  lido por `mobile-readability.css` (`attr(data-label)`),
                  entao nao existe rotulo duplicado em CSS.
                */}
                <td data-label="Conexão">{row.id.split(':').slice(2).join(':')}</td>
                <td data-label="Corretora">{row.broker.toUpperCase()}</td>
                <td data-label="Mercado">{row.market}</td>
                <td data-label="Estado">
                  {row.active === false
                    ? 'Desativada'
                    : (verified[row.id] ?? 'Salva · não verificada')}
                </td>
                <td data-label="Ações">
                  <div className="conexao-acoes">
                  <button
                    disabled={busy}
                    className="btn xs ghost"
                    onClick={() => void run(() => action(row.id, 'test'))}
                  >
                    Testar leitura
                  </button>
                  <EditarConexao linha={row} aoTerminar={load} />
                  {emUso(row) ? (
                    <span className="chip ok" title="A conta que o ROBÔ usa">
                      Em uso
                    </span>
                  ) : (
                    <button
                      disabled={busy}
                      className="btn xs"
                      onClick={() => escolherConta(row)}
                      title="O ROBÔ passa a usar esta conta"
                    >
                      Usar esta conta
                    </button>
                  )}
                  <button
                    disabled={busy}
                    className="btn xs ghost"
                    onClick={() =>
                      void run(() =>
                        action(row.id, row.active === false ? 'activate' : 'deactivate'),
                      )
                    }
                  >
                    {row.active === false ? 'Ativar' : 'Desativar'}
                  </button>
                  <button
                    disabled={busy}
                    className="btn xs danger"
                    onClick={() => {
                      if (!window.confirm('Excluir as credenciais desta conexão do aplicativo?'))
                        return;
                      void run(async () => {
                        await requestConnection(
                          `/api/connections/${encodeURIComponent(row.id)}`,
                          'DELETE',
                        );
                        await load();
                        setStatus('Conexão excluída.');
                      });
                    }}
                  >
                    Excluir conexão
                  </button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table></div>
      </div>
    </div>
  );
}
