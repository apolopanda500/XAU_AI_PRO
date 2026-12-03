import { describe, expect, it } from 'vitest';
import { formatTimeMs } from './marketFormat';

describe('formatTimeMs', () => {
  it('mantem os MILISSEGUNDOS que a cotacao trouxe', () => {
    const iso = '2026-12-02T20:01:24.137Z';
    expect(formatTimeMs(iso)).toMatch(/\.137$/);
  });

  it('PROVA NEGATIVA: nao fabrica ms com Date.now()', () => {
    // Um carimbo sem ms deve mostrar .000 (da propria origem), nunca o ms
    // do relogio da maquina no instante do render.
    expect(formatTimeMs('2026-12-02T20:01:24.000Z')).toMatch(/\.000$/);
    expect(formatTimeMs('2026-12-02T20:01:24Z')).toMatch(/\.000$/);
  });

  it('ausencia de carimbo e declarada, nunca vira agora', () => {
    expect(formatTimeMs(null)).toBe('—');
    expect(formatTimeMs('')).toBe('—');
    expect(formatTimeMs('nao-e-data')).toBe('—');
  });
});
