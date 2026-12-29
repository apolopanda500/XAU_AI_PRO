// ===========================================================================
//  CONTAS MT5: UMA CONTA, VARIOS MERCADOS - UMA LINHA SO NA TELA
//  (23/12/2026)
// ===========================================================================
//  MEDIDO no app 1.2.191, Configuracoes > Conexoes & Corretoras: a sessao do
//  MT5 (uma unica conta logada) aparecia como NOVE conexoes - uma por mercado
//  (`mt5:forex:...`, `mt5:metals:...`, ...). O painel "Contas MT5 vinculadas"
//  listava as nove com "Usar esta conta" cada uma, e a tabela repetia as
//  mesmas nove linhas com acoes. O operador via 9 "contas" para escolher
//  quando so existe UMA conta logada no terminal.
//
//  O backend continua guardando/registrando uma conexao por mercado (e o
//  contrato do motor, que resolve a conta por ID e mercado). A apresentacao
//  e que agrupa: o rotulo depois de `mt5:<market>:` e a identidade da conta
//  (nome/servidor/login lidos do terminal). Agrupamos por essa identidade.
// ===========================================================================
import type { Connection } from './connections';

export type ContaMt5Agrupada = {
  /** Identidade da conta (rotulo sem o prefixo `mt5:<market>:`). */
  chave: string;
  /** Nome legivel da conta. */
  rotulo: string;
  /** Conexoes (uma por mercado) que pertencem a esta conta. */
  conexoes: Connection[];
  /** Mercados registrados para a conta, sem repeticao. */
  mercados: string[];
  /** Alguma conexao da conta esta ativa no gateway. */
  ativa: boolean;
};

/** Extrai o rotulo da conta de um id `broker:market:rotulo`. */
export function rotuloDaConexao(id: string): string {
  const partes = String(id || '').split(':');
  return partes.length > 2 ? partes.slice(2).join(':') : String(id || '');
}

/**
 * Identidade canonica da conta MT5: `nome @ servidor`, SEM o sufixo ` · login`.
 *
 * MEDIDO em 29/12/2026: o gateway gravou duas linhas para a MESMA conta logada
 * (`Demo Account @ XMGlobal-MT5 6 · 1302510369` e `Demo Account @ XMGlobal-MT5 6`),
 * e `agruparContasMt5` as tratava como duas contas diferentes - o operador via
 * duas linhas "EM USO"/"Usar esta conta" para uma unica sessao do terminal.
 * A chave de agrupamento e nome+servidor; o login e apenas um detalhe exibido.
 */
export function chaveDaContaMt5(rotulo: string): string {
  return String(rotulo || '')
    .replace(/\s*[·•]\s*\d{4,}\s*$/, '')
    .replace(/\s+/g, ' ')
    .trim()
    .toLowerCase();
}

/** Rotulo de exibicao: preferir a variante que traz o login da sessao. */
export function rotuloPreferido(rotulos: readonly string[]): string {
  const comLogin = rotulos.find((r) => /\s*[·•]\s*\d{4,}\s*$/.test(r));
  return comLogin || rotulos[0] || '';
}

/** Conexao MT5 vive de sessao do terminal (sem API key). */
export function conexaoMt5DeSessao(linha: Connection): boolean {
  return linha.broker === 'mt5' && linha.credential_source !== 'api_key';
}

/**
 * Agrupa as conexoes MT5 de sessao por conta logada. Conexoes de exchanges
 * (API key) e de outras corretoras seguem individuais - cada uma e uma conta
 * de verdade, com credencial propria.
 */
export function agruparContasMt5(conexoes: readonly Connection[]): ContaMt5Agrupada[] {
  const grupos = new Map<string, ContaMt5Agrupada>();
  for (const linha of conexoes) {
    if (!conexaoMt5DeSessao(linha)) continue;
    const rotulo = rotuloDaConexao(linha.id) || linha.id;
    const chave = rotulo;
    let grupo = grupos.get(chave);
    if (!grupo) {
      grupo = { chave, rotulo, conexoes: [], mercados: [], ativa: false };
      grupos.set(chave, grupo);
    }
    grupo.conexoes.push(linha);
    if (linha.market && !grupo.mercados.includes(linha.market)) grupo.mercados.push(linha.market);
    if (linha.active !== false) grupo.ativa = true;
  }
  for (const grupo of grupos.values()) {
    const rotulos = grupo.conexoes.map((c) => rotuloDaConexao(c.id) || c.id);
    grupo.rotulo = rotuloPreferido(rotulos);
  }
  return [...grupos.values()];
}

/**
 * Linhas exibidas na tabela de conexoes: uma por conta MT5 de sessao e uma
 * por conexao de exchange. `ids` guarda todas as conexoes que a linha
 * representa; para exchanges tem um unico id.
 */
export type LinhaConexaoExibida = {
  id: string;
  ids: string[];
  broker: string;
  market: string;
  mercados: string[];
  active: boolean;
  configured: boolean;
  credential_source: 'api_key' | 'session';
  /** Agrupada: mais de uma conexao por tras da mesma conta. */
  agrupada: boolean;
  rotulo?: string;
};

export function linhasDeConexao(conexoes: readonly Connection[]): LinhaConexaoExibida[] {
  const resultado: LinhaConexaoExibida[] = [];
  const grupos = agruparContasMt5(conexoes);
  const porChave = new Map(grupos.map((grupo) => [grupo.chave, grupo]));
  const emitidos = new Set<string>();
  for (const linha of conexoes) {
    if (conexaoMt5DeSessao(linha)) {
      const rotulo = rotuloDaConexao(linha.id) || linha.id;
      if (emitidos.has(rotulo)) continue;
      emitidos.add(rotulo);
      const grupo = porChave.get(rotulo);
      const conexoesDoGrupo = grupo?.conexoes ?? [linha];
      const mercados = grupo?.mercados ?? [linha.market];
      const ativa = grupo?.ativa ?? linha.active !== false;
      resultado.push({
        id: conexoesDoGrupo[0].id,
        ids: conexoesDoGrupo.map((item) => item.id),
        broker: 'mt5',
        market: mercados[0] ?? linha.market,
        mercados,
        active: ativa,
        configured: conexoesDoGrupo.some((item) => item.configured === true),
        credential_source: 'session',
        agrupada: conexoesDoGrupo.length > 1,
        rotulo: grupo?.rotulo ?? rotulo,
      });
      continue;
    }
    resultado.push({
      id: linha.id,
      ids: [linha.id],
      broker: linha.broker,
      market: linha.market,
      mercados: [linha.market],
      active: linha.active !== false,
      configured: linha.configured === true,
      credential_source: linha.credential_source === 'api_key' ? 'api_key' : 'session',
      agrupada: false,
    });
  }
  return resultado;
}

/**
 * Remove duplicatas de sessao: se existe um rotulo com login (`... · 1302510369`)
 * para a mesma identidade `nome @ servidor`, o rotulo sem login e o mesmo
 * registro incompleto gravado antes da deteccao e nao e uma conta distinta.
 */
export function reconciliarRotulosDeSessao(rotulos: readonly string[]): string[] {
  const comLogin = rotulos.filter((r) => /\s*[·•]\s*\d{4,}\s*$/.test(r));
  const chavesComLogin = new Set(comLogin.map((r) => chaveDaContaMt5(r)));
  const semLoginDuplicado = rotulos.filter(
    (r) => !/\s*[·•]\s*\d{4,}\s*$/.test(r) && !chavesComLogin.has(chaveDaContaMt5(r)),
  );
  return [...comLogin, ...semLoginDuplicado];
}

/** Escolhe, dentro da linha/grupo, qual conexao fica ativa no app. */
export function idPreferidoDaLinha(
  linha: LinhaConexaoExibida,
  escopo: { broker: string; market: string },
  idEscolhido: string,
): string | undefined {
  if (linha.ids.length <= 1) return linha.ids[0];
  if (idEscolhido && linha.ids.includes(idEscolhido)) return idEscolhido;
  const mesmaCorretora = escopo.broker === linha.broker;
  const candidata = linha.ids.find((id) => id.split(':')[1] === escopo.market);
  if (mesmaCorretora && candidata) return candidata;
  return linha.ids[0];
}

/** A linha representa a conta que o app esta usando agora? */
export function linhaEmUso(
  linha: LinhaConexaoExibida,
  escopo: { broker: string; market: string },
  idEscolhido: string,
): boolean {
  if (!escopo.broker || linha.broker !== escopo.broker) return false;
  if (idEscolhido) return linha.ids.includes(idEscolhido);
  return linha.mercados.includes(escopo.market);
}
