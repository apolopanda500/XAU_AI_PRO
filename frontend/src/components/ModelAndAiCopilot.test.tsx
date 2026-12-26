// @vitest-environment jsdom
import React from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { ModelCards3DGrid, type DynamicAssetModelProfile } from './ModelCards3DGrid';

afterEach(() => {
  cleanup();
  document.querySelectorAll('[data-xau-command-center-mounted="true"]').forEach((n) => n.remove());
});

const perfil: DynamicAssetModelProfile = {
  symbol: 'ATIVO_TESTE_01', assetClass: 'METALS', timeframe: 'M5', modelId: 'modelo_teste',
  rocAuc: 0.685, precisionPct: 64.2, featureCount: 18,
  requirements: { minAtrPoints: 110, maxSpreadPoints: 45, minAdx: 22, preferredSession: 'Londres / Nova York' },
  liveStatus: 'READY',
};

describe('ModelCards3DGrid — 100% dinâmico', () => {
  it('renderiza perfil do catálogo e dispara seleção para o gráfico', () => {
    const onSelect = vi.fn();
    render(<ModelCards3DGrid profiles={[perfil]} onSelectSymbol={onSelect} />);
    expect(screen.getByText('ATIVO_TESTE_01')).toBeTruthy();
    expect(screen.getByText(/APTO PARA OPERAR/i)).toBeTruthy();
    expect(screen.getByText('0.685')).toBeTruthy();
    expect(screen.getByText('64.2%')).toBeTruthy();
    expect(screen.getByText('18D')).toBeTruthy();
    fireEvent.click(screen.getByText(/Abrir ATIVO_TESTE_01 no Gráfico/i));
    expect(onSelect).toHaveBeenCalledWith('ATIVO_TESTE_01');
  });
  it('PROVA NEGATIVA: catálogo vazio não inventa símbolo', () => {
    render(<ModelCards3DGrid profiles={[]} onSelectSymbol={vi.fn()} />);
    expect(screen.getByText(/Aguardando catálogo dinâmico/i)).toBeTruthy();
  });
});
