// O GRAFICO NAO PODE CRESCER SEM FIM E NAO PODE SER RECORTADO (23/12/2026)
// ======================================================================
// MEDIDO no app 1.2.191:
// 1) o canvas do lightweight-charts chegou a 894x742176 px (subindo ~30 mil
//    px/s) porque o container do grafico nao tinha altura definida;
// 2) com o viewport em `height: calc(100vh - 330px)` + `overflow: hidden`, o
//    cabecalho/ferramentas do PriceChart (que vivem DENTRO do viewport)
//    ficavam recortados em 1024/1366/1440.
//
// Modelo atual: o `.grafico-viewport` e um bloco normal (sem altura fixa e sem
// overflow hidden) e quem tem altura DEFINIDA e o canvas/container do chart,
// via `--grafico-altura` (market.css + reading_modes.css). O `ResizeObserver`
// do PriceChart mede um container com altura resolvida (sem loop) e mantem o
// freio `MAX_ALTURA_GRAFICO` como segunda barreira.

import { describe, expect, it } from 'vitest';

async function lerArquivo(caminhoRelativo: string): Promise<string> {
  // @ts-expect-error `node:fs` nao tem tipagem neste projeto (sem @types/node)
  const { readFileSync } = await import('node:fs');
  // @ts-expect-error `node:url` nao tem tipagem neste projeto (sem @types/node)
  const { fileURLToPath } = await import('node:url');
  const aqui = fileURLToPath(import.meta.url).replace(/\\/g, '/');
  const src = aqui.slice(0, aqui.lastIndexOf('/'));
  return String(readFileSync(`${src}/${caminhoRelativo}`, 'utf-8'));
}

function blocoDaRegra(folha: string, seletor: string): string {
  const inicio = folha.search(new RegExp(`${seletor.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}\\s*\\{`));
  expect(inicio, `regra ${seletor} ausente na folha`).toBeGreaterThan(-1);
  const fim = folha.indexOf('}', inicio);
  return folha.slice(inicio, fim + 1);
}

describe('viewport do grafico - altura definida no canvas, sem recorte e sem loop', () => {
  it('o grafico-viewport e bloco normal: sem altura fixa nem overflow hidden', async () => {
    const folha = await lerArquivo('market.css');
    const bloco = blocoDaRegra(folha, '.grafico-viewport');
    expect(bloco).toMatch(/display:\s*block/);
    expect(bloco).not.toMatch(/height\s*:/);
    expect(bloco).not.toMatch(/overflow\s*:\s*hidden/);
  });

  it('o canvas do grafico tem altura definida via --grafico-altura (clamp)', async () => {
    const market = await lerArquivo('market.css');
    const canvas = blocoDaRegra(market, '.grafico-viewport .market-chart-canvas');
    expect(canvas).toMatch(/height:\s*var\(--grafico-altura/);
    expect(canvas).toMatch(/min-height:\s*240px/);

    const reading = await lerArquivo('reading_modes.css');
    expect(reading).toMatch(/--grafico-altura:\s*clamp\(/);
    expect(reading).toMatch(/html\[data-leitura='compacto'\][\s\S]*--grafico-altura:\s*clamp\(/);
    expect(reading).toMatch(/html\[data-leitura='auditoria'\][\s\S]*--grafico-altura:\s*clamp\(/);
  });

  it('o card do grafico nao esconde o proprio cabecalho/ferramentas (sem overflow hidden)', async () => {
    const folha = await lerArquivo('market.css');
    const bloco = blocoDaRegra(folha, '.price-chart.compact-card');
    expect(bloco).toMatch(/overflow:\s*visible/);
  });

  it('o PriceChart recebe a altura do CSS em vez de um 100% sem pai definido', async () => {
    const fonte = await lerArquivo('../components/AcompanharModelos.tsx');
    expect(fonte).toMatch(/height="var\(--grafico-altura/);
  });

  it('prova negativa: o formato antigo (height fixa + overflow hidden) reprova o contrato', () => {
    const blocoAntigo = `.grafico-viewport {\n  display: flex;\n  height: calc(100vh - 330px);\n  overflow: hidden;\n}`;
    expect(viewportSemAlturaFixaNemRecorte(blocoAntigo)).toBe(false);
  });

  it('o bloco atual de .grafico-viewport passa o mesmo contrato', async () => {
    const folha = await lerArquivo('market.css');
    expect(viewportSemAlturaFixaNemRecorte(blocoDaRegra(folha, '.grafico-viewport'))).toBe(true);
  });

  it('o ResizeObserver do PriceChart usa o freio de altura', async () => {
    const fonte = await lerArquivo('../components/charts/PriceChart.tsx');
    expect(fonte).toMatch(/const MAX_ALTURA_GRAFICO = \d+/);
    expect(fonte).toMatch(/Math\.min\(el\.clientHeight,\s*MAX_ALTURA_GRAFICO\)/);
    expect(fonte).toMatch(/Math\.min\(containerRef\.current\.clientHeight,\s*MAX_ALTURA_GRAFICO\)/);
  });
});

function viewportSemAlturaFixaNemRecorte(bloco: string): boolean {
  const limpo = bloco.replace(/\/\*[\s\S]*?\*\//g, '');
  const temAlturaFixa = /(^|[;{\s])height\s*:\s*(?!auto\b|0\b)/.test(limpo);
  const temOverflowHidden = /overflow(-x|-y)?\s*:\s*hidden/.test(limpo);
  return /display\s*:\s*block/.test(limpo) && !temAlturaFixa && !temOverflowHidden;
}

describe('modos de leitura montados globalmente (data-leitura)', () => {
  it('App monta a ReadingModeBar dentro do conteudo (todas as abas)', async () => {
    const app = await lerArquivo('../App.tsx');
    expect(app).toMatch(/import ReadingModeBar from '\.\/components\/ReadingModeBar'/);
    expect(app).toMatch(/<ReadingModeBar[\s\S]*\/>/);
    expect(app).toMatch(/websocket=\{estadoAoVivo\.websocket\}/);
    expect(app).toMatch(/atualizadoEm=\{estadoAoVivo\.ultimaSincronizacao\}/);
    expect(app).toMatch(/onRessincronizar=\{ressincronizar\}/);
  });

  it('a barra grava html[data-leitura] e o CSS consome os tres modos', async () => {
    const barra = await lerArquivo('../components/ReadingModeBar.tsx');
    expect(barra).toMatch(/document\.documentElement\.setAttribute\('data-leitura',\s*modo\)/);
    const css = await lerArquivo('reading_modes.css');
    expect(css).toMatch(/html\[data-leitura='compacto'\]/);
    expect(css).toMatch(/html\[data-leitura='auditoria'\]/);
    expect(css).toMatch(/html\[data-leitura\]\s+\.content\s+\.card/);
    expect(css).toMatch(/html\[data-leitura\]\s+\.content\s+\.tbl\s+th/);
  });
});
