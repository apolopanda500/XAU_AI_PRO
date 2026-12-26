// @vitest-environment jsdom
// Painel Copilot 3D: tudo na tela vem da bridge real; recusa aparece com motivo.
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';

const STATUS_OK = {
  ok: true,
  available: true,
  configured: true,
  token_configured: true,
  hub: { status: 'ok' },
};

const SNAPSHOT_OK = {
  ok: true,
  configured: true,
  token_configured: true,
  snapshot: {
    servidor_br: '25/12/2026 12:00:00',
    dispositivos: {
      'DEV-TESTE': {
        status: 'VIVO_ONLINE',
        online_real: true,
        segundos_atras: 3,
        ultimo_pulso_br: '25/12/2026 12:00:00',
        telemetria: { bateria: 87 },
      },
    },
    fila_pendentes: [
      { comando: 'FALAR', payload: 'ola', origem: 'XAU_AI_PRO', criado_em: '25/12/2026 11:59:00' },
    ],
    historico: [{ hora: '25/12/2026 11:58:00', tipo: 'BOOT', detalhe: 'hub iniciado' }],
  },
};

const chamadas: Array<{ url: string; metodo: string; body: Record<string, unknown> | null }> = [];
let respostas: Record<string, unknown> = {};

function resposta(body: Record<string, unknown>, status = 200) {
  return { ok: status >= 200 && status < 300, status, json: async () => body };
}

const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
  const u = String(url);
  const metodo = (init?.method ?? 'GET').toUpperCase();
  const body = init?.body ? (JSON.parse(String(init.body)) as Record<string, unknown>) : null;
  chamadas.push({ url: u, metodo, body });
  if (u.includes('/api/copilot3d/status')) return resposta(respostas.status as Record<string, unknown>);
  if (u.includes('/api/copilot3d/snapshot')) {
    return resposta(
      respostas.snapshot as Record<string, unknown>,
      (respostas.snapshotStatus as number) ?? 200,
    );
  }
  if (u.includes('/api/copilot3d/comando')) {
    return resposta(
      (respostas.comando as Record<string, unknown>) ?? {
        ok: true,
        resultado: { enfileirado: true, item: { comando: 'FALAR', payload: 'ola' } },
      },
      (respostas.comandoStatus as number) ?? 200,
    );
  }
  return resposta({ ok: false, error: 'rota inesperada' }, 404);
});

const { default: Copilot3DPanel } = await import('./Copilot3DPanel');

describe('Copilot3DPanel', () => {
  beforeEach(() => {
    chamadas.length = 0;
    fetchMock.mockClear();
    respostas = { status: STATUS_OK, snapshot: SNAPSHOT_OK };
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
  });

  it('mostra dispositivos, fila e historico vindos do snapshot real', async () => {
    render(<Copilot3DPanel />);
    expect(await screen.findByText('DEV-TESTE')).toBeTruthy();
    expect(screen.getByText('Hub online')).toBeTruthy();
    expect(screen.getByText('Token presente')).toBeTruthy();
    expect(screen.getByText(/1 online agora/)).toBeTruthy();
    expect(screen.getByText('FALAR')).toBeTruthy();
    expect(screen.getByText(/payload: ola/)).toBeTruthy();
    expect(screen.getByText(/BOOT/)).toBeTruthy();
    expect(screen.getByText(/hub iniciado/)).toBeTruthy();
    expect(chamadas.some((c) => c.url.endsWith('/api/copilot3d/status'))).toBe(true);
    expect(chamadas.some((c) => c.url.endsWith('/api/copilot3d/snapshot'))).toBe(true);
  });

  it('sem hub configurado exibe a recusa com motivo e desabilita o envio', async () => {
    respostas = {
      status: {
        ok: false,
        available: false,
        configured: false,
        token_configured: false,
        error: 'Hub Copilot 3D nao configurado: defina XAU_COPILOT3D_HUB_URL com a URL do hub.',
      },
      snapshot: {
        ok: false,
        configured: false,
        error: 'Hub Copilot 3D nao configurado: defina XAU_COPILOT3D_HUB_URL com a URL do hub.',
      },
      snapshotStatus: 503,
    };
    render(<Copilot3DPanel />);
    expect(await screen.findByText(/defina XAU_COPILOT3D_HUB_URL/)).toBeTruthy();
    expect(screen.getByText('Hub nao configurado')).toBeTruthy();
    expect(screen.getByText('Token ausente')).toBeTruthy();
    expect((screen.getByLabelText('Comando') as HTMLInputElement).disabled).toBe(true);
    expect(screen.queryByText('DEV-TESTE')).toBeNull();
    // Nenhum dado de exemplo no lugar do snapshot recusado.
    expect(screen.queryByText('Dispositivos')).toBeNull();
  });

  it('envia comando ao hub pelo POST da bridge e recarrega o snapshot', async () => {
    render(<Copilot3DPanel />);
    await screen.findByText('DEV-TESTE');
    const campoComando = screen.getByLabelText('Comando') as HTMLInputElement;
    const campoPayload = screen.getByLabelText('Payload') as HTMLInputElement;
    fireEvent.change(campoComando, { target: { value: 'falar' } });
    fireEvent.change(campoPayload, { target: { value: 'teste do painel' } });
    fireEvent.click(screen.getByRole('button', { name: 'Enviar comando' }));

    await waitFor(() => {
      expect(chamadas.some((c) => c.url.endsWith('/api/copilot3d/comando') && c.metodo === 'POST')).toBe(true);
    });
    const post = chamadas.find((c) => c.url.endsWith('/api/copilot3d/comando'));
    expect(post?.body).toEqual({ comando: 'falar', payload: 'teste do painel' });
    expect(await screen.findByText(/Comando enfileirado no hub: FALAR/)).toBeTruthy();
    await waitFor(() => {
      expect(chamadas.filter((c) => c.url.endsWith('/api/copilot3d/snapshot')).length).toBeGreaterThan(1);
    });
  });

  it('mostra o motivo quando a bridge recusa o comando', async () => {
    respostas = {
      status: STATUS_OK,
      snapshot: SNAPSHOT_OK,
      comando: {
        ok: false,
        error: 'Hub Copilot 3D recusou a autenticacao (token invalido ou ausente no hub).',
      },
      comandoStatus: 503,
    };
    render(<Copilot3DPanel />);
    await screen.findByText('DEV-TESTE');
    fireEvent.change(screen.getByLabelText('Comando'), { target: { value: 'FALAR' } });
    fireEvent.click(screen.getByRole('button', { name: 'Enviar comando' }));
    expect(await screen.findByText(/recusou a autenticacao/)).toBeTruthy();
  });
});
