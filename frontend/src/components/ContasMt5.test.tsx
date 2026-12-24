// @vitest-environment jsdom
// CONTAS FANTASMA (23/12/2026)
// ============================
// MEDIDO no app 1.2.191: uma unica sessao MT5 (login 1302510369) aparecia como
// NOVE contas para escolher em Configuracoes, porque o gateway registra uma
// conexao por mercado (`mt5:forex:...`, `mt5:metals:...`, ...) e a tela
// listava todas como contas distintas. O operador via "opcoes fantasma de
// contas". A trava abaixo exercita a tela real: nove conexoes da mesma conta
// tem de virar UMA linha e UM botao "Usar esta conta".
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, render, screen, waitFor } from '@testing-library/react';
import {
  agruparContasMt5,
  idPreferidoDaLinha,
  linhaEmUso,
  linhasDeConexao,
  rotuloDaConexao,
} from '../lib/contasMt5';
import type { Connection } from '../lib/connections';

const ROTULO = 'Demo Account @ XMGlobal-MT5 6 · 1302510369';
const MERCADOS = [
  'forex',
  'metals',
  'indices',
  'stocks',
  'commodities',
  'bonds',
  'crypto-spot',
  'crypto-futures',
  'other',
];
const noveDaMesmaConta = (): Connection[] =>
  MERCADOS.map((market) => ({
    id: `mt5:${market}:${ROTULO}`,
    broker: 'mt5',
    market,
    configured: false,
    active: true,
    credential_source: 'session' as const,
  }));

describe('contasMt5 - agrupamento', () => {
  it('nove conexoes da mesma sessao MT5 viram UMA conta com nove mercados', () => {
    const conexoes = noveDaMesmaConta();
    const grupos = agruparContasMt5(conexoes);
    expect(grupos).toHaveLength(1);
    expect(grupos[0].conexoes).toHaveLength(9);
    expect(grupos[0].mercados).toEqual(MERCADOS);
    expect(grupos[0].chave).toBe(ROTULO);
  });

  it('contas MT5 diferentes continuam contas diferentes', () => {
    const conexoes = [
      ...noveDaMesmaConta().slice(0, 2),
      { id: 'mt5:forex:Outra Conta @ XMGlobal-MT5 14', broker: 'mt5', market: 'forex', active: true, credential_source: 'session' as const },
    ];
    const grupos = agruparContasMt5(conexoes);
    expect(grupos).toHaveLength(2);
  });

  it('exchange com API key nunca e agrupada com MT5 nem entre si', () => {
    const conexoes: Connection[] = [
      { id: 'binance:crypto-spot:principal', broker: 'binance', market: 'crypto-spot', active: true, credential_source: 'api_key' },
      { id: 'binance:crypto-futures:principal', broker: 'binance', market: 'crypto-futures', active: true, credential_source: 'api_key' },
    ];
    expect(agruparContasMt5(conexoes)).toHaveLength(0);
    expect(linhasDeConexao(conexoes)).toHaveLength(2);
  });

  it('a linha agrupada carrega todos os ids e um mercado legivel', () => {
    const linhas = linhasDeConexao(noveDaMesmaConta());
    expect(linhas).toHaveLength(1);
    expect(linhas[0].agrupada).toBe(true);
    expect(linhas[0].ids).toHaveLength(9);
    expect(linhas[0].mercados).toEqual(MERCADOS);
    expect(linhas[0].rotulo).toBe(ROTULO);
    expect(rotuloDaConexao(linhas[0].id)).toBe(ROTULO);
  });

  it('escolher a conta grava o ID do mercado ativo quando ele existe no grupo', () => {
    const linha = linhasDeConexao(noveDaMesmaConta())[0];
    expect(idPreferidoDaLinha(linha, { broker: 'mt5', market: 'metals' }, '')).toBe(
      `mt5:metals:${ROTULO}`,
    );
    expect(idPreferidoDaLinha(linha, { broker: 'binance', market: 'crypto-spot' }, '')).toBe(
      `mt5:forex:${ROTULO}`,
    );
    expect(linhaEmUso(linha, { broker: 'mt5', market: 'metals' }, '')).toBe(true);
    expect(linhaEmUso(linha, { broker: 'mt5', market: 'metals' }, `mt5:forex:${ROTULO}`)).toBe(true);
    expect(linhaEmUso(linha, { broker: 'binance', market: 'crypto-spot' }, '')).toBe(false);
  });
});

// ---------------------------------------------------------------------------
// Tela real de Configuracoes
// ---------------------------------------------------------------------------
const M = vi.hoisted(() => ({
  conexoes: [] as Connection[],
  acoes: [] as Array<{ id: string; comando: string }>,
}));

vi.mock('../lib/connections', async (importOriginal) => {
  const real = await importOriginal<typeof import('../lib/connections')>();
  return {
    ...real,
    requestConnection: async () => ({ connections: M.conexoes }),
    detectTerminal: async () => ({ login: '1302510369', server: 'XMGlobal-MT5 6', name: 'Demo Account' }),
    saveExchange: async (broker: string, market: string, label: string) =>
      `mt5:${market}:${label}`,
    connectionAction: async (id: string, comando: string) => {
      M.acoes.push({ id, comando });
    },
  };
});

const { default: ConnectionSettings } = await import('./ConnectionSettings');

beforeEach(() => {
  M.conexoes = noveDaMesmaConta();
  M.acoes = [];
  window.localStorage.removeItem('xau-active-account');
  window.localStorage.removeItem('xau-active-account-id');
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe('ConnectionSettings - contas fantasma', () => {
  it('nove conexoes MT5 da mesma conta mostram UMA linha, nao nove', async () => {
    const { container } = render(<ConnectionSettings />);
    await waitFor(() =>
      expect(container.querySelectorAll('.tabela-conexoes tbody tr')).toHaveLength(1),
    );
    // Um unico botao de escolha para uma unica conta logada.
    expect(screen.getAllByRole('button', { name: 'Usar esta conta' })).toHaveLength(1);
    // Os nove mercados aparecem juntos na coluna Mercado.
    expect(container.textContent).toContain('todos (');
    expect(container.querySelectorAll('.tabela-conexoes tbody tr td')).toHaveLength(5);
    // Nao existe botao de "Trocar chave" para sessao MT5 (nao ha chave).
    expect(screen.queryByRole('button', { name: 'Trocar chave' })).toBeNull();
  });

  it('"Testar leitura" da linha agrupada testa as nove conexoes da conta', async () => {
    render(<ConnectionSettings />);
    const testar = await screen.findByRole('button', { name: 'Testar leitura' });
    testar.click();
    await waitFor(() => expect(M.acoes.filter((a) => a.comando === 'test')).toHaveLength(9));
    expect(new Set(M.acoes.map((a) => a.id)).size).toBe(9);
  });

  it('"Usar esta conta" grava o ID de uma das conexoes da conta', async () => {
    render(<ConnectionSettings />);
    const usar = await screen.findByRole('button', { name: 'Usar esta conta' });
    usar.click();
    await waitFor(() =>
      expect(window.localStorage.getItem('xau-active-account-id')).toBe(`mt5:forex:${ROTULO}`),
    );
    expect(window.localStorage.getItem('xau-active-account')).toBe('mt5:forex');
  });
});
