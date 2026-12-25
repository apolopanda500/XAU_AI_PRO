// @vitest-environment jsdom
// Confianca: a tela nao pode exibir leitura de OUTRA plataforma.
//
// MEDIDO no A05s (22/12/2026): o selo dizia "Build: ... · Windows ·" fixo e
// ainda mostrava o bloco "Se o Windows accuse o instalador" dentro do APK
// Android. Este teste trava a correcao: no celular, nada de Windows.
import React from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, render } from '@testing-library/react';

vi.mock('../lib/api', () => ({
  apiBase: () => 'http://127.0.0.1:9000',
  isMobileRuntime: () => true,
}));

const { default: DeclaracoesConfianca } = await import('./DeclaracoesConfianca');

describe('DeclaracoesConfianca no celular', () => {
  afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
  });

  it('nao mostra o aviso de instalador do Windows nem rotulo Windows', () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => ({ ok: false, json: async () => ({}) })),
    );
    const { container } = render(<DeclaracoesConfianca />);
    expect(container.textContent).not.toContain('Se o Windows accuse o instalador');
    expect(container.textContent).not.toContain('· Windows ·');
  });

  it('continua mostrando as travas reais e o selo do desenvolvedor', () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => ({ ok: false, json: async () => ({}) })),
    );
    const { container } = render(<DeclaracoesConfianca />);
    expect(container.textContent).toContain('Saque e transferencia nao existem');
    expect(container.textContent).toContain('Henrique de Carvalho');
  });
});
