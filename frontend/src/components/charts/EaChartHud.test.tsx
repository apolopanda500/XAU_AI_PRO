// @vitest-environment jsdom
import React from 'react';
import { describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import { EaChartHud } from './EaChartHud';

describe('EaChartHud - HUD estilo MT5 (dinâmico)', () => {
  it('renderiza estado ao vivo sem valores fixos', () => {
    render(
      <EaChartHud
        state={{
          symbol: 'ATIVO_T',
          timeframe: 'M5',
          digits: 3,
          eaActive: true,
          signal: 'BUY',
          confidencePct: 71.2,
          spreadPoints: 12,
          positionSide: 'BUY',
          positionVolume: 0.1,
          floatingPnl: 5.5,
          currency: 'USD',
          entryPrice: 100.123,
          stopLoss: 99.5,
          takeProfit: 101.0,
        }}
      />,
    );
    expect(screen.getByText(/ATIVO_T M5/)).toBeTruthy();
    expect(screen.getByText(/OPERANDO/)).toBeTruthy();
    expect(screen.getByText(/BUY \(71.2%\)/)).toBeTruthy();
    expect(screen.getByText(/Spread: 12 pts/)).toBeTruthy();
    expect(screen.getByText(/IN: 100.123/)).toBeTruthy();
  });

  it('PROVA NEGATIVA: sem símbolo não renderiza HUD', () => {
    const { container } = render(<EaChartHud state={null} />);
    expect(container.textContent).toBe('');
  });
});
