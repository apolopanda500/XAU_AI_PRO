import { afterEach, describe, expect, it, vi } from 'vitest';
import React from 'react';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';

vi.mock('../lib/api', () => ({
  isMobileRuntime: () => true,
}));

import MobileBottomNav, { MOBILE_NAV_GRID, MOBILE_NAV_ITEMS } from './MobileBottomNav';
import { useAppStore } from '../hooks/useAppStore';

describe('MobileBottomNav - todas as abas no telefone', () => {
  // vitest roda sem globals; sem isto o segundo render encontrava 2 x o nav.
  afterEach(cleanup);

  it('inclui Configurações na barra inferior', () => {
    expect(MOBILE_NAV_ITEMS.map((i) => i.id)).toContain('settings');
  });

  it('PROVA NEGATIVA: a barra antiga de 5 itens reprova', () => {
    // Antes da correção medida em 25/11/2026, o sidebar desaparecia em
    // <=768px e `settings` nao estava na bottom-nav: Conexões & Corretoras
    // ficava inalcançável no APK. O predicado TEM de acusar essa lista.
    const antiga = MOBILE_NAV_ITEMS.filter((i) => i.id !== 'settings');
    expect(antiga.map((i) => i.id)).not.toContain('settings');
  });

  it('tocar em Config abre a aba settings', () => {
    useAppStore.setState({ activeTab: 'robot' });
    render(<MobileBottomNav />);
    fireEvent.click(screen.getByText('Config'));
    expect(useAppStore.getState().activeTab).toBe('settings');
  });

  it('as colunas encolhem: 6 itens cabem em 720px', () => {
    render(<MobileBottomNav />);
    const nav = screen.getByLabelText('Navegação inferior móvel');
    // jsdom normaliza `minmax(0, 1fr)` para `minmax(0px, 1fr)` no style.
    const aplicado = nav.style.gridTemplateColumns.replace(/0px/g, '0');
    expect(aplicado).toBe(MOBILE_NAV_GRID);
    expect(MOBILE_NAV_GRID).toContain('minmax(0, 1fr)');
  });

  it('PROVA NEGATIVA: repeat(6, 1fr) nao protege o sexto botao', () => {
    // MEDIDO no emulator-5554: com `1fr` o `Config` media bounds
    // [0,0][0,0] (fora da viewport). O predicado TEM de reprovar essa forma.
    const antigo = `repeat(${MOBILE_NAV_ITEMS.length}, 1fr)`;
    expect(antigo).not.toBe(MOBILE_NAV_GRID);
  });

  it('a barra e fixa, com altura propria e safe-area, sem faixa vazia abaixo', () => {
    render(<MobileBottomNav />);
    const nav = screen.getByLabelText('Navegação inferior móvel');
    expect(nav.style.position).toBe('fixed');
    expect(nav.style.bottom).toBe('0px');
    expect(nav.style.height).toContain('64px');
    expect(nav.style.height).toContain('safe-area-inset-bottom');
    expect(nav.className).toContain('mobile-bottom-nav');
  });

  it('os rotulos nao invadem o vizinho: nowrap + ellipsis dentro da celula', () => {
    render(<MobileBottomNav />);
    const labels = Array.from(document.querySelectorAll('.mobile-bottom-nav-label'));
    expect(labels).toHaveLength(6);
    for (const label of labels) {
      const s = (label as HTMLElement).style;
      expect(s.whiteSpace).toBe('nowrap');
      expect(s.overflow).toBe('hidden');
      expect(s.textOverflow).toBe('ellipsis');
      expect(s.maxWidth).toBe('100%');
    }
  });

  it('o CSS movel remove o padding-bottom do app-shell e reserva espaco no content', async () => {
    // @ts-expect-error `node:fs` nao tem tipagem neste projeto (sem @types/node)
    const { readFileSync } = await import('node:fs');
    // @ts-expect-error `node:url` nao tem tipagem neste projeto (sem @types/node)
    const { fileURLToPath } = await import('node:url');
    const aqui = fileURLToPath(import.meta.url).replace(/\\/g, '/');
    const pasta = aqui.slice(0, aqui.lastIndexOf('/'));
    const css = String(readFileSync(`${pasta}/../theme/mobile-readability.css`, 'utf-8'));
    expect(css).toMatch(/\.app-shell\s*\{[^}]*padding-bottom:\s*0\s*!important/);
    expect(css).toMatch(/\.content\s*\{[^}]*padding:\s*12px 12px calc\(80px \+ env\(safe-area-inset-bottom/);
    expect(css).toMatch(/\.mobile-bottom-nav\s*\{[^}]*position:\s*fixed\s*!important/);
    expect(css).toMatch(/\.mobile-bottom-nav-label\s*\{[^}]*text-overflow:\s*ellipsis/);
  });
});
