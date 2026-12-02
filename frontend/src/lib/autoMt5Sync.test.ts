// @vitest-environment jsdom
// Deteccao automatica de conta MT5 — o dono trocou de conta no terminal e o
// app nao acompanhava. Aqui a prova exercita o caminho INTEIRO: status ->
// comparacao de identidade -> sincronizarMercadosMt5 -> escopo ativo.
import { beforeEach, describe, expect, it, vi } from 'vitest';

const M = vi.hoisted(() => ({
  status: null as Record<string, unknown> | null,
  mercados: ['forex', 'metals', 'crypto-spot'],
  salvas: [] as Array<{ broker: string; market: string; nome: string }>,
  recusarGravacao: false,
}));

function sessao(login: number, server: string, mode: string, name = 'Michele') {
  return {
    terminal_connected: true,
    account: { login, server, mode, name },
  };
}

vi.mock('./connections', () => ({
  requestConnection: async () => {
    if (!M.status) throw new Error('gateway fora do ar');
    return M.status;
  },
  detectTerminal: async () => {
    const conta = (M.status as { account?: Record<string, unknown> } | null)?.account;
    if (!conta) throw new Error('sem sessao');
    return {
      login: conta.login,
      server: conta.server,
      name: conta.name,
      mode: conta.mode,
    };
  },
  marketsFor: () => M.mercados,
  saveExchange: async (broker: string, market: string, nome: string) => {
    if (M.recusarGravacao) throw new Error(`gravacao ${market} recusada`);
    M.salvas.push({ broker, market, nome });
    return `mt5:${market}:${nome}`;
  },
  connectionAction: async () => undefined,
}));

import {
  CHAVE_IDENTIDADE_MT5,
  chaveIdentidadeMt5,
  identidadeMt5Salva,
  rotuloUnicoMt5,
  sincronizarAutomaticamenteMt5,
  textoUltimaDeteccao,
} from './autoMt5Sync';
import { CHAVE_CONTA_ATIVA, CHAVE_CONTA_ID } from './escopoAtivo';

const conta = (login: number, server: string, mode: string) => ({
  login,
  server,
  mode,
  name: 'Michele',
});

beforeEach(() => {
  window.localStorage.clear();
  M.status = null;
  M.mercados = ['forex', 'metals', 'crypto-spot'];
  M.salvas = [];
  M.recusarGravacao = false;
});

describe('sincronizarAutomaticamenteMt5', () => {
  it('sem conta logada nao registra nada nem inventa identidade', async () => {
    M.status = { terminal_connected: false, account: null };
    const resultado = await sincronizarAutomaticamenteMt5();
    expect(resultado.acao).toBe('sem-sessao');
    expect(M.salvas).toEqual([]);
    expect(identidadeMt5Salva()).toBe('');
    expect(window.localStorage.getItem(CHAVE_CONTA_ATIVA)).toBeNull();
  });

  it('primeira abertura detecta a conta, grava todos os mercados e assume o escopo MT5', async () => {
    M.status = sessao(420750145, 'XMGlobal-MT5 17', 'REAL');
    const resultado = await sincronizarAutomaticamenteMt5();

    expect(resultado.acao).toBe('sincronizado');
    expect(M.salvas).toHaveLength(M.mercados.length);
    expect(M.salvas.map((linha) => linha.market)).toEqual(M.mercados);
    expect(M.salvas.every((linha) => linha.nome.includes('420750145'))).toBe(true);
    expect(identidadeMt5Salva()).toBe('420750145@XMGlobal-MT5 17');
    expect(window.localStorage.getItem(CHAVE_CONTA_ATIVA)).toBe('mt5:forex');
    expect(window.localStorage.getItem(CHAVE_CONTA_ID)).toContain('420750145');
    expect(resultado.mensagem).toContain('Nenhuma ordem foi enviada.');
  });

  it('a mesma conta nao sincroniza de novo', async () => {
    M.status = sessao(420750145, 'XMGlobal-MT5 17', 'REAL');
    await sincronizarAutomaticamenteMt5();
    const depois = await sincronizarAutomaticamenteMt5();
    expect(depois.acao).toBe('inalterado');
    expect(M.salvas).toHaveLength(M.mercados.length);
  });

  it('trocar real por demo (ou por outra real) sincroniza e troca a identidade', async () => {
    M.status = sessao(111, 'XMGlobal-MT5 17', 'REAL');
    await sincronizarAutomaticamenteMt5();

    M.status = sessao(222, 'XMGlobal-Demo', 'DEMO');
    const resultado = await sincronizarAutomaticamenteMt5();

    expect(resultado.acao).toBe('sincronizado');
    expect(resultado.identidade?.mode).toBe('DEMO');
    expect(identidadeMt5Salva()).toBe('222@XMGlobal-Demo');
    expect(M.salvas.filter((linha) => linha.nome.includes('111'))).toHaveLength(M.mercados.length);
    expect(M.salvas.filter((linha) => linha.nome.includes('222'))).toHaveLength(M.mercados.length);
    expect(window.localStorage.getItem(CHAVE_CONTA_ID)).toContain('222');
  });

  it('duas contas no MESMO servidor tem rotulos diferentes (sem colisao de ID)', () => {
    const a = conta(111, 'XMGlobal-MT5 17', 'REAL');
    const b = conta(222, 'XMGlobal-MT5 17', 'REAL');
    expect(rotuloUnicoMt5(a)).not.toBe(rotuloUnicoMt5(b));
    expect(chaveIdentidadeMt5(a)).not.toBe(chaveIdentidadeMt5(b));
    expect(textoUltimaDeteccao(conta(222, 'S', 'DEMO'))).toContain('DEMO');
  });

  it('escolha explicita de OUTRA corretora nao e sobrescrita', async () => {
    window.localStorage.setItem(CHAVE_CONTA_ATIVA, 'binance:spot');
    M.status = sessao(333, 'XMGlobal-MT5 17', 'REAL');
    await sincronizarAutomaticamenteMt5();
    expect(window.localStorage.getItem(CHAVE_CONTA_ATIVA)).toBe('binance:spot');
    // A identificacao da conta ainda avanca: so o escopo visivel e respeitado.
    expect(identidadeMt5Salva()).toBe('333@XMGlobal-MT5 17');
  });

  it('PROVA NEGATIVA: falha na gravacao nao marca a conta como sincronizada', async () => {
    M.status = sessao(444, 'XMGlobal-MT5 17', 'REAL');
    M.recusarGravacao = true;
    await expect(sincronizarAutomaticamenteMt5()).rejects.toThrow(/Nenhum mercado MT5/);
    expect(identidadeMt5Salva()).toBe('');

    // O proximo tick tenta de novo — nao fica preso ao erro anterior.
    M.recusarGravacao = false;
    const tentativa = await sincronizarAutomaticamenteMt5();
    expect(tentativa.acao).toBe('sincronizado');
    expect(identidadeMt5Salva()).toBe('444@XMGlobal-MT5 17');
  });

  it('PROVA NEGATIVA: erro de rede nao apaga a identidade gravada', async () => {
    M.status = sessao(555, 'XMGlobal-MT5 17', 'REAL');
    await sincronizarAutomaticamenteMt5();
    M.status = null;
    await expect(sincronizarAutomaticamenteMt5()).rejects.toThrow(/gateway fora do ar/);
    expect(window.localStorage.getItem(CHAVE_IDENTIDADE_MT5)).toBe('555@XMGlobal-MT5 17');
  });
});
