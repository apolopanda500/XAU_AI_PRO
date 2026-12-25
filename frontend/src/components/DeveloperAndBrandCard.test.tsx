// @vitest-environment jsdom
// Identidade oficial: fonte unica e cartao da aba Sistema.
import { afterEach, describe, expect, it } from 'vitest';
import { cleanup, render } from '@testing-library/react';
import DeveloperAndBrandCard from './DeveloperAndBrandCard';
import { DEVELOPER_PROFILE } from '../config/developerProfile';

describe('DeveloperAndBrandCard e fonte unica de autoria', () => {
  afterEach(() => cleanup());

  it('mantem o telefone e os canais oficiais corrigidos no perfil', () => {
    expect(DEVELOPER_PROFILE.fullName).toBe('Henrique de Carvalho');
    expect(DEVELOPER_PROFILE.username).toBe('apolopanda500');
    expect(DEVELOPER_PROFILE.email).toBe('rickjax1234@gmail.com');
    expect(DEVELOPER_PROFILE.phoneRaw).toBe('21983158911');
    expect(DEVELOPER_PROFILE.phoneFormatted).toBe('(21) 98315-8911');
    const telefone = DEVELOPER_PROFILE.channels.find((c) => c.id === 'phone');
    expect(telefone?.href).toBe('tel:+5521983158911');
    expect(telefone?.value).toBe('(21) 98315-8911');
    const texto = JSON.stringify(DEVELOPER_PROFILE);
    expect(texto).not.toContain('98158');
  });

  it('exibe nome, contatos, selos e links oficiais no cartao', () => {
    const { container } = render(<DeveloperAndBrandCard />);
    const texto = container.textContent || '';
    for (const esperado of [
      'Henrique de Carvalho',
      '@apolopanda500',
      'rickjax1234@gmail.com',
      '(21) 98315-8911',
      'LOCAL-FIRST',
      'FAIL-CLOSED',
      'ZERO-CUSTÓDIA',
      'MULTI-ATIVO',
    ]) {
      expect(texto).toContain(esperado);
    }
    const hrefs = Array.from(container.querySelectorAll('a')).map((a) => a.getAttribute('href'));
    expect(hrefs).toContain('mailto:rickjax1234@gmail.com');
    expect(hrefs).toContain('tel:+5521983158911');
    expect(hrefs).toContain('https://github.com/apolopanda500/XAU_AI_PRO');
    expect(hrefs).toContain('https://github.com/apolopanda500/XAU_AI_PRO/releases');
    expect(hrefs).toContain('https://apolopanda500.github.io/XAU_AI_PRO/');
  });
});
