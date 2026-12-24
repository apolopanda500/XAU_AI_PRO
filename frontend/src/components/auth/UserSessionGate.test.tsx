import { afterEach, describe, expect, it, vi } from 'vitest';
import React from 'react';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';

const mobile = { valor: true };
const sessao = { valor: false };

vi.mock('../../lib/api', () => ({
  isMobileRuntime: () => mobile.valor,
  temSessaoMobile: () => sessao.valor,
  clearSessionToken: vi.fn(),
}));

vi.mock('./LoginScreen', () => ({
  default: ({ onAutenticado }: { onAutenticado: () => void }) => (
    <button data-testid="login" onClick={onAutenticado}>
      entrar
    </button>
  ),
}));

import UserSessionGate from './UserSessionGate';

afterEach(() => {
  cleanup();
  mobile.valor = true;
  sessao.valor = false;
});

describe('UserSessionGate', () => {
  it('mobile COM sessao entra direto no app', () => {
    mobile.valor = true;
    sessao.valor = true;
    render(
      <UserSessionGate>
        <div data-testid="app">app</div>
      </UserSessionGate>,
    );
    expect(screen.getByTestId('app')).toBeTruthy();
    expect(screen.queryByTestId('login')).toBeNull();
  });

  it('mobile SEM sessao mostra a tela de login (era o 401 em tudo)', () => {
    mobile.valor = true;
    sessao.valor = false;
    render(
      <UserSessionGate>
        <div data-testid="app">app</div>
      </UserSessionGate>,
    );
    expect(screen.getByTestId('login')).toBeTruthy();
    expect(screen.queryByTestId('app')).toBeNull();
  });

  it('desktop nunca pede login (token vem do Tauri)', () => {
    mobile.valor = false;
    sessao.valor = false;
    render(
      <UserSessionGate>
        <div data-testid="app">app</div>
      </UserSessionGate>,
    );
    expect(screen.getByTestId('app')).toBeTruthy();
  });

  it('depois do login o app e liberado na hora, sem recarregar', () => {
    mobile.valor = true;
    sessao.valor = false;
    render(
      <UserSessionGate>
        <div data-testid="app">app</div>
      </UserSessionGate>,
    );
    fireEvent.click(screen.getByTestId('login'));
    expect(screen.getByTestId('app')).toBeTruthy();
  });
});
