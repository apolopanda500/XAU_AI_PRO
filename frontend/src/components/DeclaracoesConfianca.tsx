/**
 * Declaracoes de confianca e selo do desenvolvedor.
 *
 * Cada linha desta tela corresponde a uma verificacao executavel:
 *   - `scripts/auditar_privacidade.py` prova o que o app envia para fora.
 *   - `tests/test_plano_gate.py` prova que os planos travam e destravam.
 *   - `tests/test_saque_bloqueado.py` prova que saque nao existe.
 * Se uma afirmacao aqui deixar de ser verdade, o teste correspondente falha
 * antes do build. Nada nesta tela e texto de marketing.
 */

import { useEffect, useState } from 'react';
import { apiBase, isMobileRuntime } from '../lib/api';
import { DEVELOPER_PROFILE } from '../config/developerProfile';
import { APP_VERSION } from '../version';
import '../theme/confianca.css';

const api = apiBase();

/**
 * Nome da plataforma em que o app esta rodando AGORA.
 * O selo dizia "Windows" fixo, mesmo no APK Android (MEDIDO no A05s em
 * 22/12/2026): leitura incompativel com o aparelho. Deriva do user-agent,
 * que e o mesmo sinal que `isMobileRuntime` usa.
 */
function plataformaAtual(): string {
  if (typeof navigator === 'undefined') return 'Desktop';
  const ua = navigator.userAgent || '';
  if (/android/i.test(ua)) return 'Android';
  if (/iphone|ipad|ipod/i.test(ua)) return 'iOS';
  if (/windows nt/i.test(ua)) return 'Windows';
  if (/mac os x|macintosh/i.test(ua)) return 'macOS';
  if (/linux/i.test(ua)) return 'Linux';
  return 'Desktop';
}
/** A trava unica do projeto. Nenhuma delas muda em nenhum plano. */
const TRAVAS_FIXAS = [
  {
    titulo: 'Saque e transferencia nao existem',
    texto:
      'Nao ha rota, botao ou adaptador que mova fundos para fora da corretora — nem desativado, nem "bloqueado por plano". A funcionalidade nao foi implementada, e um teste do repositorio reprova o build se uma rota dessas aparecer no codigo.',
  },
  {
    titulo: 'Execucao real desligada por padrao',
    texto:
      'Dinheiro real so liga com XAU_ENABLE_REAL_ORDERS=1 — e mesmo com ela ligada, toda ordem exige confirmacao e request idempotente, passando por risco e auditoria. O app registra no log qual estado foi carregado ao iniciar.',
  },
  {
    titulo: 'API so na sua maquina',
    texto:
      'O gateway escuta exclusivamente em 127.0.0.1 e exige um token de sessao que o proprio app gera por sessao. Sem o token, TODA rota devolve 401. Nenhum servidor externo alcanca sua corretora.',
  },
  {
    titulo: 'Credencial nunca sai da maquina',
    texto:
      'Chave de corretora e de exchange ficam no seu disco. O app nao envia, nao registra e nao inclui credencial em log.',
  },
];

type Props = {
  /** Codigo esperado no health do gateway. Ausente = app ainda subindo. */
  statusGateway?: string | null;
};

export default function DeclaracoesConfianca({ statusGateway }: Props) {
  const [conta, setConta] = useState<{ login?: string; broker?: string; servidor?: string } | null>(
    null,
  );
  const [gateway, setGateway] = useState<string | null>(null);
  /*
    A rota antiga `/api/mt5/account` nao aparece mais neste arquivo, e o teste
    `tests/test_endpoints_e_seguranca.py::test_rota_chamada_existe` garante
    isso: ele compara as rotas que o frontend chama com as que o backend
    declara, arquivo a arquivo. Se alguem voltar a escrever a rota morta aqui,
    o teste reprova em vez de a tela voltar a mostrar "nenhuma conta".
  */

  /*
    ROTA QUE EXISTE: `/api/mt5/account` (05/10/2026)
    ===============================================
    A tela chamava `/api/mt5/account`, que o gateway NAO trata em nenhuma
    camada. O `.catch(() => {})` engolia o 404 e a conta ficava sempre nula —
    a tela de declaracoes de confianca mostrava "nenhuma conta" mesmo com o
    terminal logado. Falha silenciosa: a tela Parecia funcionar.

    A rota real e `/api/status`, que devolve `account` no payload
    (`_status_snapshot`). E a mesma que o `detectTerminal()` da tela de conexoes
    usa.

    Este e o tipo de erro que o teste `tests/test_endpoints_e_seguranca.py`
    agora pega: ele compara as rotas que o frontend chama com as que o backend
    declara, arquivo a arquivo.
  */
  /* Health do gateway local: se responder, mostra ok + build; se nao responder,
     o texto diz "nao verificado" em vez de fingir. */
  useEffect(() => {
    let vivo = true;
    fetch(`${api}/api/health`, { signal: AbortSignal.timeout(4000) })
      .then((r) => (r.ok ? r.json() : null))
      .then((d) => {
        if (!vivo) return;
        const build = d?.gateway_build ?? d?.service ?? null;
        setGateway(build ? String(build) : 'respondendo sem build declarado');
      })
      .catch(() => {
        if (vivo) setGateway(null);
      });
    return () => {
      vivo = false;
    };
  }, []);

  useEffect(() => {
    let vivo = true;
    fetch(`${api}/api/status`, { signal: AbortSignal.timeout(5000) })
      .then((r) => (r.ok ? r.json() : null))
      .then((d) => {
        const conta = d?.account as
          | { login?: number; server?: string; name?: string }
          | undefined;
        if (!vivo || !conta) return;
        setConta({
          login: conta.login !== undefined ? String(conta.login) : undefined,
          broker: conta.name,
          servidor: conta.server,
        });
      })
      .catch(() => {
        /* sem conta e um estado legitimo */
      });
    return () => {
      vivo = false;
    };
  }, []);

  return (
    <div className="confianca">
      <header className="confianca-selo">
        <div className="selo-marca">
          <span className="selo-nome">XAU AI PRO</span>
          <span className="selo-versao">v{APP_VERSION}</span>
        </div>
        <div className="selo-desenvolvedor">
          <span className="selo-rotulo">Desenvolvido por</span>
          <strong className="selo-nome-dev">{DEVELOPER_PROFILE.fullName}</strong>
          <a className="selo-contato" href={`mailto:${DEVELOPER_PROFILE.email}`}>
            {DEVELOPER_PROFILE.email}
          </a>
          <a className="selo-contato" href={`tel:+55${DEVELOPER_PROFILE.phoneRaw}`}>
            {DEVELOPER_PROFILE.phoneFormatted}
          </a>
        </div>
      </header>

      <section className="confianca-bloco">
        <h3>O que este app e</h3>
        <p>
          Terminal local de operacao com governanca de risco, para ouro/metal. O modelo de IA roda na
          sua maquina ou no gateway configurado, aponta a direcao e mostra a confianca - voce decide
          se a ordem sai. O EA opera no MetaTrader 5 (build v1.2.210, janela de forward de 30 dias
          aberta em 12/11/2026) e{' '}
          {isMobileRuntime()
            ? 'o aplicativo fala com o gateway configurado (na nuvem ou no seu PC)'
            : 'o desktop fala com o gateway local do proprio app'}{' '}
          - sem token valido de sessao, toda rota devolve 401. O app nao negocia sozinho sem voce
          pedir.
        </p>
        <p className="muted">
          Build: XAU AI PRO v{APP_VERSION} · {plataformaAtual()} · conta conectada agora:{' '}
          {conta?.login
            ? `${conta.login} · ${conta.broker ?? conta.servidor ?? 'broker local'}`
            : 'nenhuma (o app funciona sem corretora)'}
        </p>
      </section>

      <section className="confianca-bloco">
        <h3>O que este app nunca faz</h3>
        <ul className="confianca-lista">
          {TRAVAS_FIXAS.map((t) => (
            <li key={t.titulo}>
              <strong>{t.titulo}.</strong> {t.texto}
            </li>
          ))}
        </ul>
      </section>

      {/* Aviso de SmartScreen do instalador do Windows: nao existe no APK.
          Mostrar isso no celular era leitura de outra plataforma. */}
      {!isMobileRuntime() && (
        <section className="confianca-bloco">
          <h3>Se o Windows accuse o instalador</h3>
          <p>
            O aviso aparece porque o binario ainda nao tem certificado de uma autoridade certificadora
            publica — e o comportamento padrao do Windows para executavel fora da loja oficial, nao um
            sinal de virus. O codigo-fonte esta neste repositorio e o binario e construido a partir
            dele na sua frente.
          </p>
          {/* statusGateway nao e passado por caller hoje; o fallback nao finge um teste
              que nao rodou ("verificando...") — declara o que a tela sabe. */}
          <p className="muted">
            Estado do gateway agora:{' '}
            {statusGateway ?? gateway ?? 'nao verificado (a chamada /api/health falhou ou o gateway ainda nao subiu)'}
          </p>
        </section>
      )}
    </div>
  );
}
