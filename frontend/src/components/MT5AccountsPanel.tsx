import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  detectTerminal,
  marketsFor,
  requestConnection,
  type Connection,
  type TerminalAccount,
} from '../lib/connections';
import { contaAtivaId, definirEscopoAtivo } from '../lib/escopoAtivo';
import { agruparContasMt5, reconciliarRotulosDeSessao, type ContaMt5Agrupada } from '../lib/contasMt5';
import {
  EVENTO_AUTO_SYNC_MT5,
  identidadeDaSessaoMt5,
  textoUltimaDeteccao,
} from '../lib/autoMt5Sync';
import {
  mercadoDoIdMt5,
  resumoSincronizacaoMt5,
  sincronizarMercadosMt5,
} from '../lib/sincronizarMt5';

/*
  CONTA MT5 — O UNICO PASSO QUE SOBRA PARA O USUARIO DO APK
  ========================================================
  O APK ja nasce apontando para o gateway (VITE_API_BASE) e autenticado
  (VITE_GATEWAY_TOKEN). Nao existe login de conta do app, nem campo de URL,
  nem senha: a credencial do MT5 e a SESSAO ABERTA NO PC, e o gateway a le.

  Este painel usa EXATAMENTE o caminho ja usado pelo ConnectionSettings —
  as mesmas funcoes de `lib/connections`, reunidas em `sincronizarMt5`:

    detectTerminal()  -> GET  /api/status        (conta logada no terminal)
    saveExchange()    -> POST /api/connections   (registra CADA mercado, sem segredo)
    connectionAction()-> POST /api/connections/{id}/test  (leitura, sem ordem)

  UM CLIQUE, TODOS OS MERCADOS (25/11/2026): antes so `marketsFor('mt5')[0]`
  era registrado e o operador via uma linha (forex) e achava que era so isso.
  O catalogo da corretora tem nove mercados — forex, metais, indices, acoes,
  commodities, titulos, cripto spot, cripto futuros e outros — e a sessao MT5
  serve todos eles (`connection_store.resolve_connection`).

  MT5 e uma corretora de SESSAO: `connection_service._gravar` grava a conexao
  sem API key e devolve `credential_source: "session"`. Por isso nao ha campo
  de senha aqui — pedir senha no celular seria pedir um segredo que o gateway
  nunca usa e que a tela nao deve transportar.
*/

const MERCADO_MT5 = marketsFor('mt5')[0] ?? 'forex';

export default function MT5AccountsPanel() {
  const [contas, setContas] = useState<Connection[]>([]);
  const [detectada, setDetectada] = useState<TerminalAccount | null>(null);
  const [ativa, setAtiva] = useState('');
  const [status, setStatus] = useState('');
  const [erro, setErro] = useState('');
  const [ocupado, setOcupado] = useState(false);
  const [autoMsg, setAutoMsg] = useState('');

  const carregar = useCallback(async () => {
    setErro('');
    try {
      const [dados, sessao] = await Promise.all([
        requestConnection('/api/connections'),
        detectTerminal().catch(() => null),
      ]);
      setContas(
        (dados.connections ?? []).filter(
          (conta: Connection) => conta.broker === 'mt5',
        ),
      );
      setDetectada(sessao);
      setAtiva(contaAtivaId());
    } catch {
      setErro('Nao foi possivel falar com o gateway. Verifique a conexao e tente de novo.');
    }
  }, []);

  useEffect(() => {
    void carregar();
  }, [carregar]);

  // O watcher global avisa quando a conta logada troca. Aqui so mostramos o
  // resultado; nenhum clique e necessario para a tela acompanhar o terminal.
  useEffect(() => {
    const aoSincronizar = (evento: Event) => {
      const detalhe = (evento as CustomEvent<{ mensagem?: string }>).detail;
      if (detalhe?.mensagem) setAutoMsg(detalhe.mensagem);
      void carregar();
    };
    window.addEventListener(EVENTO_AUTO_SYNC_MT5, aoSincronizar);
    void identidadeDaSessaoMt5()
      .then((identidade) => {
        if (identidade) setAutoMsg(`Deteccao automatica ativa: ${textoUltimaDeteccao(identidade)}.`);
      })
      .catch(() => undefined);
    return () => window.removeEventListener(EVENTO_AUTO_SYNC_MT5, aoSincronizar);
  }, [carregar]);

  const sincronizar = async () => {
    if (ocupado) return;
    setOcupado(true);
    setErro('');
    setStatus('');
    try {
      // Preserva a escolha anterior quando ela ainda existe: sincronizar nao
      // pode trocar o mercado ativo do motor sem o operador pedir.
      const escolhidaAntes = contaAtivaId();
      const relatorio = await sincronizarMercadosMt5();
      const idAtivo = Object.values(relatorio.ids).includes(escolhidaAntes)
        ? escolhidaAntes
        : relatorio.ids[relatorio.mercados[0]];
      const mercadoAtivo = mercadoDoIdMt5(relatorio, idAtivo) ?? relatorio.mercados[0];
      definirEscopoAtivo('mt5', mercadoAtivo, idAtivo);
      setDetectada(relatorio.conta);
      setAtiva(idAtivo);
      setAutoMsg(`Conta vinculada manualmente: ${textoUltimaDeteccao({
        login: relatorio.conta.login,
        server: relatorio.conta.server,
        name: relatorio.conta.name || '',
        mode: relatorio.conta.mode || '',
      })}.`);
      setStatus(resumoSincronizacaoMt5(relatorio));
      await carregar();
    } catch (exc) {
      setErro(exc instanceof Error ? exc.message : 'Falha ao sincronizar a conta MT5.');
    } finally {
      setOcupado(false);
    }
  };

  /*
    UMA CONTA LOGADA = UMA LINHA (23/12/2026)
    =========================================
    O gateway registra uma conexao por mercado (contrato do motor). A tela
    mostrava as nove como nove contas com "Usar esta conta" cada - "opcoes
    fantasma de contas". Aqui a identidade e o rotulo da conta; os mercados
    viram uma lista unica e ha UM botao por conta de verdade.
  */
  const grupos = useMemo(() => {
    const permitidos = new Set(reconciliarRotulosDeSessao(contas.map((c) => c.id.split(':').slice(2).join(':'))));
    return agruparContasMt5(contas.filter((c) => permitidos.has(c.id.split(':').slice(2).join(':'))));
  }, [contas]);

  const usar = (grupo: ContaMt5Agrupada, id: string) => {
    const conexao = grupo.conexoes.find((item) => item.id === id);
    if (!conexao) return;
    definirEscopoAtivo('mt5', conexao.market || MERCADO_MT5, conexao.id);
    setAtiva(conexao.id);
    setStatus(`${grupo.rotulo} passa a ser a conta usada pelo app.`);
  };

  return (
    <div className="card compact-card connection-manager">
      <h2>Conta MT5</h2>
      <p className="muted">
        Um clique vincula a conta aberta no MetaTrader 5 a TODOS os mercados do
        terminal — forex, metais, indices, cripto e os demais — e mostra todos
        juntos abaixo. Nenhuma senha e enviada pelo celular e nenhuma ordem e
        enviada por esta tela.
      </p>

      {erro && <p className="auth-erro" role="alert">{erro}</p>}
      {autoMsg && <p className="hint con-ok" role="status">{autoMsg}</p>}
      {status && <p className="hint" role="status">{status}</p>}

      <h3>Sessao detectada no terminal</h3>
      {detectada ? (
        <p className="hint con-ok">
          {detectada.login} · {detectada.server}
          {detectada.name ? ` · ${detectada.name}` : ''}
          {detectada.mode ? ` · ${detectada.mode}` : ''}
        </p>
      ) : (
        <p className="hint con-aviso">
          Nenhuma conta logada no terminal. Abra o MetaTrader 5 no computador e entre
          na conta: o app detecta e vincula automaticamente. O botao abaixo continua
          disponivel como fallback manual.
        </p>
      )}

      <div className="btn-row">
        <button
          type="button"
          className="btn primary"
          disabled={ocupado || !detectada}
          onClick={() => void sincronizar()}
        >
          {ocupado ? 'Sincronizando…' : 'Sincronizar MT5 (todos os mercados)'}
        </button>
        <button type="button" className="btn ghost" disabled={ocupado} onClick={() => void carregar()}>
          Atualizar
        </button>
      </div>

      <h3>Contas MT5 vinculadas · todos os mercados</h3>
      {grupos.length === 0 ? (
        <p className="hint">Nenhuma conta MT5 registrada ainda.</p>
      ) : (
        <ul className="hint lista-contas-mt5">
          {grupos.map((grupo) => {
            const idEscolhido = ativa || contaAtivaId();
            const id =
              (idEscolhido && grupo.conexoes.find((item) => item.id === idEscolhido)?.id) ||
              grupo.conexoes[0]?.id ||
              '';
            const emUso = Boolean(idEscolhido && grupo.conexoes.some((item) => item.id === idEscolhido));
            return (
              <li key={grupo.chave} data-conta-mt5={grupo.chave}>
                {grupo.rotulo} · {grupo.mercados.length} mercado
                {grupo.mercados.length === 1 ? '' : 's'} ({grupo.mercados.join(', ')})
                {!grupo.ativa ? ' · desativada' : ''}
                {emUso ? ' · EM USO' : ''}
                {!emUso && id && (
                  <button type="button" className="btn ghost" onClick={() => usar(grupo, id)}>
                    Usar esta conta
                  </button>
                )}
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}
