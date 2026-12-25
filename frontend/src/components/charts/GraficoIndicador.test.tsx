import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';

/*
  O PAINEL DE INDICADOR TEM CONSUMIDOR? (05/10/2026)
  ===================================================
  Função pura sem consumidor é controle morto: a regra do projeto trata isso
  como pior que a ausência. Este arquivo prova que o painel LIGA, que some
  quando ninguem liga, e que sem candles suficientes ele DIZ QUANTOS FALTAM em
  vez de mostrar eixo vazio (eixo vazio parece "o indicador nao achou nada").

  `lightweight-charts` e mockado porque o jsdom nao tem canvas: createChart
  real lancaria. O mock registra o que a biblioteca receberia — que e o que
  interessa: as series e os valores.
*/

const seriesSetData = vi.fn();
const createLineSeries = vi.fn(() => ({ setData: seriesSetData, createPriceLine: vi.fn() }));
const createHistogramSeries = vi.fn(() => ({ setData: seriesSetData }));
let fitContent = vi.fn();
let timeScaleApi: Record<string, any> | null = null;
const rangeHandlers: Array<(r: { from: number; to: number }) => void> = [];

vi.mock('lightweight-charts', () => {
  // v5: `addLineSeries`/`addHistogramSeries` nao existem. O duble recebe a
  // DEFINICAO e so devolve a serie correta se ela for a esperada — passar a
  // definicao errada reprova com erro, em vez de desenhar outra coisa calado.
  const LineSeries = { id: 'line' };
  const HistogramSeries = { id: 'histogram' };
  return {
    LineSeries,
    HistogramSeries,
    // O enum real: Magnet = 0, Normal = 1. O componente usa `CrosshairMode.Normal`
    // (mouse livre, 12/10/2026) - sem esta exportacao o mock quebra na importacao.
    CrosshairMode: { Normal: 1, Magnet: 0, Hidden: 2, MagnetOHLC: 3 },
    createChart: vi.fn(() => ({
      addSeries: vi.fn((definicao: unknown) => {
        if (definicao === LineSeries) return createLineSeries();
        if (definicao === HistogramSeries) return createHistogramSeries();
        throw new Error(`definicao de serie inesperada: ${String(definicao)}`);
      }),
      timeScale: () => {
        if (!timeScaleApi) {
          timeScaleApi = {
            fitContent: () => fitContent(),
            setVisibleLogicalRange: vi.fn(),
            subscribeVisibleLogicalRangeChange: vi.fn((handler: (r: { from: number; to: number }) => void) => {
              rangeHandlers.push(handler);
            }),
            unsubscribeVisibleLogicalRangeChange: vi.fn(),
          };
        }
        return timeScaleApi;
      },
      remove: vi.fn(),
    })),
  };
});

import { GraficoIndicador } from './GraficoIndicador';
import type { MarketCandle } from '../../lib/marketApi';

function candle(i: number, close: number): MarketCandle {
  return {
    time: 1767225600 + i * 3600,
    open: close,
    high: close + 1,
    low: close - 1,
    close,
    volume: 1000,
  } as MarketCandle;
}

const candles = (n: number) => Array.from({ length: n }, (_, i) => candle(i, 100 + i));

describe('GraficoIndicador — o painel', () => {
  beforeEach(() => {
    seriesSetData.mockClear();
    createLineSeries.mockClear();
    createHistogramSeries.mockClear();
  });

  it('com candles suficientes, monta o canvas do indicador', () => {
    const { container } = render(<GraficoIndicador candles={candles(60)} indicador="rsi" />);
    expect(container.querySelector('[data-indicador="rsi"]')).toBeTruthy();
    expect(container.querySelector('.market-subchart-canvas')).toBeTruthy();
    expect(screen.queryByText(/precisa de/)).toBeNull();
  });

  it('PROVA NEGATIVA: sem candles suficientes, DIZ quantos faltam', () => {
    const { container } = render(<GraficoIndicador candles={candles(10)} indicador="rsi" />);
    expect(container.querySelector('.market-subchart-canvas')).toBeNull();
    // RSI(14) precisa de 15 candles: o texto tem que dizer isso, com o numero.
    expect(screen.getByText(/RSI \(14\) precisa de 15 candles; h\u00e1 10\./)).toBeTruthy();
  });

  it('PROVA NEGATIVA: sem candles nenhum, nao inventa grafico', () => {
    const { container } = render(<GraficoIndicador candles={[]} indicador="macd" />);
    expect(container.querySelector('.market-subchart-canvas')).toBeNull();
    // O requisito e uma CONSTANTE do indicador. A primeira versao imprimia
    // "precisa de -35 candles" (candles.length - 35) e este teste gravou esse
    // numero negativo como esperado. Numero negativo em texto de interface e
    // defeito, nao formato.
    expect(screen.getByText(/MACD \(12, 26, 9\) precisa de 35 candles; h\u00e1 0\./)).toBeTruthy();
    expect(screen.queryByText(/-\d+ candles/)).toBeNull();
  });

  it('MACD incompleto tambem diz o que falta, com o total certo', () => {
    // MACD 12/26/9 precisa de 26 + 9 = 35 candles.
    render(<GraficoIndicador candles={candles(20)} indicador="macd" />);
    expect(screen.getByText(/precisa de 35 candles; h\u00e1 20\./)).toBeTruthy();
  });

  it('RSI manda a serie COM VALORES e sem null no meio', () => {
    render(<GraficoIndicador candles={candles(60)} indicador="rsi" />);
    expect(createLineSeries).toHaveBeenCalled();
    const dados = seriesSetData.mock.calls[0][0] as Array<{ value: number }>;
    expect(dados.length).toBeGreaterThan(0);
    for (const p of dados) expect(p.value).not.toBeNull();
  });

  it('MACD desenha as tres series: histograma, macd e sinal', () => {
    // PROVA NEGATIVA embutida no duble: se o componente pedir `LineSeries`
    // para o histograma, o mock lanca e a contagem nao fecha. Nao basta o
    // `addSeries` existir — tem de receber a definicao certa.
    render(<GraficoIndicador candles={candles(80)} indicador="macd" />);
    expect(createHistogramSeries).toHaveBeenCalledTimes(1);
    expect(createLineSeries).toHaveBeenCalledTimes(2);
    // 1a serie = macd, 2a = sinal, e o histograma ja foi montado antes.
    expect(seriesSetData).toHaveBeenCalledTimes(3);
  });

  it('o rotulo do RSI diz o periodo', () => {
    const { container } = render(<GraficoIndicador candles={candles(60)} indicador="rsi" />);
    expect(container.querySelector('.market-subchart-head')?.textContent).toContain('RSI (14)');
  });

  it('o rotulo do MACD diz os tres periodos, porque o numero muda com eles', () => {
    const { container } = render(<GraficoIndicador candles={candles(80)} indicador="macd" />);
    const head = container.querySelector('.market-subchart-head')?.textContent ?? '';
    expect(head).toContain('MACD (12, 26, 9)');
    // e nomeia as tres series, senao tres linhas coloridas nao dizem nada
    expect(head).toContain('macd');
    expect(head).toContain('sinal');
    expect(head).toContain('histograma');
  });

  it('Stochastic desenha as duas series: %K e %D, com faixas 80/20', () => {
    const { container } = render(<GraficoIndicador candles={candles(60)} indicador="stoch" />);
    expect(container.querySelector('[data-indicador="stoch"]')).toBeTruthy();
    // 2a serie (K) + 2a serie (D): duas linhas com a propria leitura.
    expect(createLineSeries).toHaveBeenCalledTimes(2);
    expect(seriesSetData).toHaveBeenCalledTimes(2);
    const head = container.querySelector('.market-subchart-head')?.textContent ?? '';
    expect(head).toContain('Stochastic (14, 3, 3)');
    expect(head).toContain('%K');
    expect(head).toContain('%D');
  });

  it('Stochastic incompleto tambem diz o que falta, com o total certo', () => {
    // Stochastic (14, 3, 3): %K com 14 candles e %D com 3 — o requisito e a
    // CONSTANTE do indicador, nao um numero que muda com o que chegou.
    render(<GraficoIndicador candles={candles(10)} indicador="stoch" />);
    expect(screen.getByText(/Stochastic \(14, 3, 3\) precisa de 16 candles; há 10\./)).toBeTruthy();
  });

  it('PROVA NEGATIVA: Stochastic sem candles nenhum, nao inventa grafico', () => {
    const { container } = render(<GraficoIndicador candles={[]} indicador="stoch" />);
    expect(container.querySelector('.market-subchart-canvas')).toBeNull();
    expect(screen.getByText(/Stochastic \(14, 3, 3\) precisa de 16 candles; há 0\./)).toBeTruthy();
    expect(screen.queryByText(/precisa de -\d+ candles/)).toBeNull();
  });

  it('Aplica a janela visivel do grafico principal (sync do pan/zoom)', () => {
    const faixa = { from: 10, to: 20 };
    render(
      <GraficoIndicador
        candles={candles(60)}
        indicador="rsi"
        visibleRange={faixa}
        onVisibleRangeChange={vi.fn()}
      />,
    );
    expect(timeScaleApi?.setVisibleLogicalRange).toHaveBeenCalledWith(faixa);
  });

  it('Devolve o pan/zoom do subpainel ao grafico principal', () => {
    const onRangeChange = vi.fn();
    render(
      <GraficoIndicador
        candles={candles(60)}
        indicador="rsi"
        onVisibleRangeChange={onRangeChange}
      />,
    );
    expect(rangeHandlers.length).toBeGreaterThan(0);
    const handler = rangeHandlers[rangeHandlers.length - 1];
    handler({ from: 1, to: 2 });
    expect(onRangeChange).toHaveBeenCalledWith({ from: 1, to: 2 });
  });
});