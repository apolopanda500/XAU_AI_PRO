/**
 * Deteccao automatica da conta logada no MetaTrader 5.
 *
 * O DEFEITO (26/11/2026)
 * ======================
 * O app so lia a sessao corrente em `/api/status` e exigia um clique em
 * `Sincronizar MT5`. Trocar de conta no terminal — real A, real B ou demo —
 * deixava o app mostrando a conta antiga: nao havia watcher e o registro de
 * conexao nao guardava `login/server`, entao nada comparava uma coisa com a
 * outra.
 *
 * O QUE ESTE MODULO FAZ
 * =====================
 * Le `/api/status`, monta uma identidade `{login, server}` e, QUANDO ELA MUDA
 * (ou na primeira abertura), registra todos os mercados e escolhe o escopo
 * ativo. Nenhuma ordem, nenhum `/activate`, nenhuma escrita em `/api/auto/*`.
 * O motor continua desligado ate o dono ligar; aqui so muda o que o app MOSTRA.
 *
 * DUAS CONTAS NO MESMO SERVIDOR
 * =============================
 * O rotulo automatico inclui o login. Sem isso, duas contas reais do mesmo
 * servidor geravam o mesmo ID `mt5:<mercado>:<nome>` e a segunda sobrescrevia
 * a primeira — exatamente o recebido pelo dono.
 */
import { requestConnection, type TerminalAccount } from './connections';
import { definirEscopoAtivo, escopoAtivo } from './escopoAtivo';
import {
  mercadoDoIdMt5,
  resumoSincronizacaoMt5,
  sincronizarMercadosMt5,
} from './sincronizarMt5';

/** Chave separada: nao mexer em `xau-active-account` (contrato travado). */
export const CHAVE_IDENTIDADE_MT5 = 'xau-mt5-identidade-sincronizada';
export const EVENTO_AUTO_SYNC_MT5 = 'xau-mt5-auto-sync';

export type IdentidadeMt5 = {
  login: number;
  server: string;
  name: string;
  /** `REAL`, `DEMO`, etc. Vem da corretora; nunca e adivinhado pelo nome. */
  mode: string;
};

export type ResultadoAutoSync = {
  acao: 'sincronizado' | 'inalterado' | 'sem-sessao';
  identidade?: IdentidadeMt5;
  mensagem?: string;
};

/** A identidade e login+servidor. Nome/modo podem mudar sem trocar de conta. */
export function chaveIdentidadeMt5(identidade: IdentidadeMt5): string {
  return `${identidade.login}@${identidade.server}`;
}

export function identidadeMt5Salva(): string {
  try {
    return (window.localStorage.getItem(CHAVE_IDENTIDADE_MT5) || '').trim();
  } catch {
    return '';
  }
}

function salvarIdentidadeMt5(identidade: IdentidadeMt5): void {
  try {
    window.localStorage.setItem(CHAVE_IDENTIDADE_MT5, chaveIdentidadeMt5(identidade));
  } catch {
    // Sem localStorage, a proxima verificacao sincroniza de novo. Seguro:
    // sincronizar duas vezes so gravacoes sem segredo e leituras.
  }
}

/**
 * Le a sessao corrente. `null` significa "terminal sem conta logada".
 * Erro de rede PROPAGA: isso evita apagar a identidade gravada so porque o
 * gateway piscou, e faz o proximo tick tentar de novo.
 */
export async function identidadeDaSessaoMt5(): Promise<IdentidadeMt5 | null> {
  const dados = await requestConnection('/api/status');
  if (dados.terminal_connected !== true || !dados.account?.login || !dados.account?.server) {
    return null;
  }
  return {
    login: Number(dados.account.login),
    server: String(dados.account.server),
    name: String(dados.account.name || ''),
    mode: String(dados.account.mode || ''),
  };
}

/** Rotulo unico por conta: nome + servidor + login, sem segredo nenhum. */
export function rotuloUnicoMt5(identidade: IdentidadeMt5): string {
  const base = [identidade.name, identidade.server].filter(Boolean).join(' @ ');
  return `${base || `conta ${identidade.login}`} · ${identidade.login}`;
}

function avisarTela(identidade: IdentidadeMt5, mensagem: string): void {
  if (typeof window === 'undefined') return;
  window.dispatchEvent(
    new CustomEvent(EVENTO_AUTO_SYNC_MT5, {
      detail: { identidade, mensagem },
    }),
  );
}

/**
 * Compara a sessao com a ultima identidade sincronizada. Só registra quando
 * mudou. Em caso de falha a identidade NAO e salva — prova negativa inclusa:
 * o proximo tick tenta de novo em vez de acreditar que deu certo.
 */
export async function sincronizarAutomaticamenteMt5(): Promise<ResultadoAutoSync> {
  const identidade = await identidadeDaSessaoMt5();
  if (!identidade) return { acao: 'sem-sessao' };
  if (identidadeMt5Salva() === chaveIdentidadeMt5(identidade)) {
    return { acao: 'inalterado', identidade };
  }

  const relatorio = await sincronizarMercadosMt5({ nome: rotuloUnicoMt5(identidade) });
  const idAtivo = Object.values(relatorio.ids)[0];
  if (idAtivo) {
    const mercado = mercadoDoIdMt5(relatorio, idAtivo) ?? relatorio.mercados[0];
    const escopo = escopoAtivo();
    // Respeita escolha explicita de OUTRA corretora. Só assume MT5 quando nao
    // ha escolha ou quando o escopo ja era MT5.
    if (!escopo.broker || escopo.broker === 'mt5') {
      definirEscopoAtivo('mt5', mercado, idAtivo);
    }
  }
  salvarIdentidadeMt5(identidade);
  const mensagem = `Conta MT5 detectada automaticamente: ${identidade.login} @ ${identidade.server}${
    identidade.mode ? ` · ${identidade.mode}` : ''
  }. ${resumoSincronizacaoMt5(relatorio)}`;
  avisarTela(identidade, mensagem);
  return { acao: 'sincronizado', identidade, mensagem };
}

/** Texto para o painel, sem prometer que o motor foi ligado. */
export function textoUltimaDeteccao(identidade: IdentidadeMt5): string {
  return `${identidade.login} @ ${identidade.server}${identidade.name ? ` · ${identidade.name}` : ''}${
    identidade.mode ? ` · ${identidade.mode}` : ''
  }`;
}

/** Reaproveita o tipo compartilhado sem criar uma segunda definicao. */
export type ContaMt5Detectada = TerminalAccount;
