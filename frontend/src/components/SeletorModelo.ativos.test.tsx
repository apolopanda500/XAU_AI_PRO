// @vitest-environment jsdom
// ===========================================================================
// SELECAO DE ATIVOS FORA DE FOREX (25/11/2026)
// ===========================================================================
// MEDIDO no aparelho: o campo "Par para operar" mostrava SÓ forex. A causa
// nao era o catalogo (1644 ativos, 7 classes) nem o gateway: era o default
// `mostrarTodos=false`, que intersectava o catalogo com os 5 pares que tem
// modelo treinado — todos forex. Metal, indice e cripto existiam, mas so
// apareciam depois de um botao pequeno.
//
// Estes testes exercitam o CAMINHO DO COMPONENTE: o catalogo entra pelo hook,
// as opcoes saem do `<select>` de verdade e a escolha grava no store.
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, waitFor } from '@testing-library/react';

const M = vi.hoisted(() => ({
  simbolo: '',
  catalogo: [] as Array<{
    symbol: string;
    assetClass?: string | null;
    displayName?: string | null;
    modelSymbol?: string | null;
    hasModel?: boolean;
  }>,
}));

vi.mock('../lib/api', () => ({ apiBase: () => 'http://127.0.0.1:9000' }));
vi.mock('../hooks/useAppStore', () => ({
  useAppStore: (s: (x: unknown) => unknown) =>
    s({
      selectedSymbol: M.simbolo,
      setSelectedSymbol: (v: string) => {
        M.simbolo = v;
      },
    }),
}));
vi.mock('../hooks/queries', () => ({
  useAutoState: () => ({ data: { simbolo: '', timeframe: 'H1' } }),
}));
vi.mock('../hooks/useCatalogoAtivos', () => ({
  useCatalogoAtivos: () => M.catalogo,
}));

const { default: SeletorModelo } = await import('./SeletorModelo');

const MODELOS = [
  { id: 'EURUSD_H1', symbol: 'EURUSD', timeframe: 'H1', accuracy: 0.5, edge: 0.1, pkl_present: true, publicable: true },
  { id: 'BTCUSD_H1', symbol: 'BTCUSD', timeframe: 'H1', accuracy: 0.5, edge: 0.1, pkl_present: true, publicable: true },
];

const CATALOGO = [
  { symbol: 'EURUSD', assetClass: 'forex', displayName: 'Euro / Dolar' },
  { symbol: 'GOLD', assetClass: 'metal', displayName: 'Ouro spot' },
  { symbol: 'US30', assetClass: 'index', displayName: 'Dow Jones' },
  { symbol: 'BTCUSD', assetClass: 'crypto', displayName: 'Bitcoin' },
];

const opcoes = () => {
  const seletor = document.querySelector('[aria-label="Par para operar"]') as HTMLSelectElement | null;
  return seletor ? Array.from(seletor.options).map((o) => o.value) : [];
};

beforeEach(() => {
  M.simbolo = '';
  M.catalogo = CATALOGO.map((a) => ({ ...a }));
  window.localStorage.setItem('xau-active-account', 'mt5:forex');
  vi.stubGlobal('fetch', async (url: string) => {
    if (String(url).includes('/api/ai/trained')) {
      return { ok: true, json: async () => ({ models: MODELOS }) };
    }
    return { ok: true, json: async () => ({ ok: true }) };
  });
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe('SeletorModelo — qualquer classe da corretora e selecionavel', () => {
  it('PROVA: metal e indice aparecem no default, sem depender de modelo', async () => {
    render(<SeletorModelo />);
    await waitFor(() => expect(opcoes()).toContain('EURUSD'));

    expect(opcoes()).toContain('GOLD');
    expect(opcoes()).toContain('US30');
    expect(opcoes()).toContain('BTCUSD');
  });

  it('PROVA: escolher GOLD grava o simbolo do metal no store', async () => {
    render(<SeletorModelo />);
    await waitFor(() => expect(opcoes()).toContain('GOLD'));

    fireEvent.change(document.querySelector('[aria-label="Par para operar"]') as HTMLSelectElement, {
      target: { value: 'GOLD' },
    });

    expect(M.simbolo).toBe('GOLD');
  });

  it('PROVA: filtro por classe mostra so os metais', async () => {
    render(<SeletorModelo />);
    await waitFor(() => expect(opcoes()).toContain('GOLD'));

    fireEvent.click(
      Array.from(document.querySelectorAll('.robo-par-classe')).find(
        (b) => b.textContent === 'METAL',
      ) as HTMLButtonElement,
    );

    const visiveis = opcoes();
    expect(visiveis).toContain('GOLD');
    expect(visiveis).not.toContain('EURUSD');
    expect(visiveis).not.toContain('US30');
  });

  it('PROVA: busca por descricao da corretora encontra o indice', async () => {
    render(<SeletorModelo />);
    await waitFor(() => expect(opcoes()).toContain('US30'));

    fireEvent.change(document.querySelector('[aria-label="Buscar par no catalogo"]') as HTMLInputElement, {
      target: { value: 'dow' },
    });

    const visiveis = opcoes();
    expect(visiveis).toContain('US30');
    expect(visiveis).not.toContain('GOLD');
  });

  it('PROVA NEGATIVA: sem catalogo nenhum ativo e inventado', async () => {
    M.catalogo = [];
    render(<SeletorModelo />);
    await waitFor(() =>
      expect(document.querySelector('[aria-label="Par para operar"]')).toBeTruthy(),
    );
    // Os unicos pares possiveis vem dos modelos declarados — nada de padrao.
    expect(opcoes().filter((s) => s && s !== 'EURUSD' && s !== 'BTCUSD')).toEqual([]);
  });
});
