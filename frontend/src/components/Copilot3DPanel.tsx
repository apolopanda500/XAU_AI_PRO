/**
 * Copilot 3D - painel do assistente 3D fundido ao XAU AI PRO.
 *
 * O assistente 3D mora no hub externo `Copilot3D/nuvem_mcp_hub/`. Este painel
 * nao simula dispositivo, fila nem historico: tudo o que aparece vem de
 * `/api/copilot3d/status` e `/api/copilot3d/snapshot`, que por sua vez falam
 * com o hub real. Sem hub/token configurado ou com o hub fora do ar, a tela
 * mostra a recusa do gateway com o motivo, nunca um dado de exemplo.
 *
 * O unico envio e `/api/copilot3d/comando`, que enfileira uma fala/acao para
 * o mascote no hub. Nao e ordem de mercado e nao movimenta dinheiro.
 */
import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react';
import { apiBase } from '../lib/api';
import './copilot3d.css';

interface StatusCopilot3D {
  ok?: boolean;
  available?: boolean;
  configured?: boolean;
  token_configured?: boolean;
  error?: string;
  hub?: Record<string, unknown>;
}

interface SnapshotCopilot3D {
  servidor_br?: string;
  dispositivos?: Record<string, Record<string, unknown>>;
  fila_pendentes?: Array<Record<string, unknown>>;
  historico?: Array<Record<string, unknown>>;
  [chave: string]: unknown;
}

interface RespostaSnapshot {
  ok?: boolean;
  configured?: boolean;
  token_configured?: boolean;
  error?: string;
  snapshot?: SnapshotCopilot3D;
}

interface RespostaComando {
  ok?: boolean;
  error?: string;
  resultado?: { enfileirado?: boolean; item?: Record<string, unknown> };
}

const INTERVALO_MS = 15000;

/** Le o JSON mesmo quando o HTTP nao e 2xx: o gateway manda o motivo no corpo. */
async function lerResposta(r: Response): Promise<Record<string, unknown>> {
  let corpo: unknown = null;
  try {
    corpo = await r.json();
  } catch {
    throw new Error(`Resposta invalida do gateway (HTTP ${r.status})`);
  }
  if (!corpo || typeof corpo !== 'object' || Array.isArray(corpo)) {
    throw new Error(`Resposta invalida do gateway (HTTP ${r.status})`);
  }
  return corpo as Record<string, unknown>;
}

/** Converte valor real em texto; ausencia vira travessao, nunca numero inventado. */
function texto(v: unknown): string {
  if (v === null || v === undefined || v === '') return '—';
  if (typeof v === 'string') return v;
  if (typeof v === 'number' || typeof v === 'boolean') return String(v);
  try {
    return JSON.stringify(v);
  } catch {
    return String(v);
  }
}

export default function Copilot3DPanel() {
  const [status, setStatus] = useState<StatusCopilot3D | null>(null);
  const [respostaSnapshot, setRespostaSnapshot] = useState<RespostaSnapshot | null>(null);
  const [erroConsulta, setErroConsulta] = useState('');
  const [carregando, setCarregando] = useState(false);
  const [comando, setComando] = useState('');
  const [payload, setPayload] = useState('');
  const [enviando, setEnviando] = useState(false);
  const [retorno, setRetorno] = useState('');

  const carregar = useCallback(async (signal?: AbortSignal) => {
    setCarregando(true);
    try {
      const [rStatus, rSnapshot] = await Promise.all([
        fetch(`${apiBase()}/api/copilot3d/status`, { signal }),
        fetch(`${apiBase()}/api/copilot3d/snapshot`, { signal }),
      ]);
      const dStatus = (await lerResposta(rStatus)) as StatusCopilot3D;
      const dSnapshot = (await lerResposta(rSnapshot)) as RespostaSnapshot;
      if (signal?.aborted) return;
      setStatus(dStatus);
      setRespostaSnapshot(dSnapshot);
      setErroConsulta('');
    } catch (e) {
      if (signal?.aborted) return;
      setErroConsulta(
        `Bridge do Copilot 3D inacessivel: ${e instanceof Error ? e.message : 'erro'}. O gateway precisa estar rodando.`,
      );
    } finally {
      if (!signal?.aborted) setCarregando(false);
    }
  }, []);

  useEffect(() => {
    const ctrl = new AbortController();
    void carregar(ctrl.signal);
    const id = window.setInterval(() => void carregar(ctrl.signal), INTERVALO_MS);
    return () => {
      ctrl.abort();
      window.clearInterval(id);
    };
  }, [carregar]);

  const snapshot = respostaSnapshot?.ok ? respostaSnapshot.snapshot : undefined;
  const erroSnapshot = respostaSnapshot && respostaSnapshot.ok !== true
    ? respostaSnapshot.error || 'Leitura ao vivo indisponivel.'
    : '';
  const erroStatus = status && status.ok !== true && status.configured ? status.error || '' : '';
  const motivo =
    erroConsulta ||
    erroSnapshot ||
    erroStatus ||
    (status && status.configured === false ? status.error || '' : '');

  const dispositivos = useMemo(
    () => Object.entries(snapshot?.dispositivos ?? {}),
    [snapshot],
  );
  const online = useMemo(
    () =>
      dispositivos.filter(([, info]) => Boolean(info && info.online_real === true)).length,
    [dispositivos],
  );
  const fila = Array.isArray(snapshot?.fila_pendentes) ? snapshot.fila_pendentes : [];
  const historico = Array.isArray(snapshot?.historico) ? snapshot.historico : [];

  const rotuloHub = !status
    ? 'Consultando hub…'
    : status.configured === false
      ? 'Hub nao configurado'
      : status.available
        ? 'Hub online'
        : 'Hub indisponivel';
  const classeHub = !status ? 'c3d-neutro' : status.ok ? 'c3d-ok' : 'c3d-erro';
  const tokenPresente = Boolean(status?.token_configured ?? respostaSnapshot?.token_configured);
  const podeEnviar = Boolean(status?.configured && status?.token_configured) && !enviando;

  const enviar = async (e: FormEvent) => {
    e.preventDefault();
    const cmd = comando.trim();
    if (!cmd || !podeEnviar) return;
    setEnviando(true);
    setRetorno('');
    try {
      const r = await fetch(`${apiBase()}/api/copilot3d/comando`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ comando: cmd, payload }),
        signal: AbortSignal.timeout(15000),
      });
      const d = (await lerResposta(r)) as RespostaComando;
      if (d.ok) {
        const item = d.resultado?.item ?? {};
        setComando('');
        setPayload('');
        setRetorno(
          `Comando enfileirado no hub: ${texto(item.comando)}${item.payload ? ` — ${texto(item.payload)}` : ''}`,
        );
        await carregar();
      } else {
        setRetorno(d.error || `Gateway recusou o comando (HTTP ${r.status}).`);
      }
    } catch (err) {
      setRetorno(`Falha ao enviar comando: ${err instanceof Error ? err.message : 'erro'}`);
    } finally {
      setEnviando(false);
    }
  };

  return (
    <section className="c3d-panel" aria-label="Copilot 3D">
      <header className="c3d-head">
        <div className="c3d-identidade">
          <div className="c3d-avatar" aria-hidden="true">
            <span className="c3d-anel c3d-anel-a" />
            <span className="c3d-anel c3d-anel-b" />
            <span className="c3d-nucleo" />
          </div>
          <div>
            <h4>Copilot 3D</h4>
            <p className="c3d-sub">
              Assistente 3D do hub externo: dispositivos, fila de comandos e historico ao vivo.
            </p>
          </div>
        </div>
        <div className="c3d-selos">
          <span className={`c3d-selo ${classeHub}`}>{rotuloHub}</span>
          <span className={`c3d-selo ${tokenPresente ? 'c3d-ok' : 'c3d-erro'}`}>
            {tokenPresente ? 'Token presente' : 'Token ausente'}
          </span>
          <button
            type="button"
            className="c3d-botao c3d-botao-sec"
            onClick={() => void carregar()}
            disabled={carregando}
          >
            {carregando ? 'Atualizando…' : 'Atualizar'}
          </button>
        </div>
      </header>

      {motivo && (
        <div className="c3d-aviso" role="status">
          <strong>Recusa com motivo:</strong> {motivo}
          {status?.configured === false && (
            <div className="c3d-dica">
              No ambiente do gateway, defina <code>XAU_COPILOT3D_HUB_URL</code> e{' '}
              <code>XAU_COPILOT3D_TOKEN</code> (ou <code>COPILOT_TOKEN</code>). Nenhuma URL
              ou token sao presumidos aqui.
            </div>
          )}
        </div>
      )}

      {snapshot && (
        <>
          <div className="c3d-resumo">
            <div className="c3d-metrica">
              <span>Dispositivos</span>
              <strong>{dispositivos.length}</strong>
              <small>{online} online agora</small>
            </div>
            <div className="c3d-metrica">
              <span>Fila pendente</span>
              <strong>{fila.length}</strong>
              <small>comandos aguardando o mascote</small>
            </div>
            <div className="c3d-metrica">
              <span>Eventos recentes</span>
              <strong>{historico.length}</strong>
              <small>servidor: {texto(snapshot.servidor_br)}</small>
            </div>
          </div>

          <div className="c3d-grade">
            <div className="c3d-bloco">
              <h5>Dispositivos</h5>
              {dispositivos.length === 0 ? (
                <p className="c3d-vazio">Nenhum dispositivo registrou heartbeat no hub.</p>
              ) : (
                <ul className="c3d-lista">
                  {dispositivos.map(([id, info]) => (
                    <li key={id} className="c3d-item">
                      <div className="c3d-item-topo">
                        <strong>{id}</strong>
                        <span className={info?.online_real ? 'c3d-selo c3d-ok' : 'c3d-selo c3d-neutro'}>
                          {info?.online_real ? 'online' : 'offline'}
                        </span>
                      </div>
                      <p className="c3d-linha">
                        status: {texto(info?.status)} · ultimo pulso: {texto(info?.ultimo_pulso_br)}
                      </p>
                      <p className="c3d-linha">
                        atraso: {texto(info?.segundos_atras)}s · telemetria:{' '}
                        {texto(info?.telemetria)}
                      </p>
                    </li>
                  ))}
                </ul>
              )}
            </div>

            <div className="c3d-bloco">
              <h5>Fila de comandos</h5>
              {fila.length === 0 ? (
                <p className="c3d-vazio">Nenhum comando pendente na fila do hub.</p>
              ) : (
                <ul className="c3d-lista">
                  {fila.map((item, i) => (
                    <li key={`${texto(item.criado_em)}-${i}`} className="c3d-item">
                      <div className="c3d-item-topo">
                        <strong>{texto(item.comando)}</strong>
                        <span className="c3d-linha">via {texto(item.origem)}</span>
                      </div>
                      <p className="c3d-linha">payload: {texto(item.payload)}</p>
                      <p className="c3d-linha">criado em: {texto(item.criado_em)}</p>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </div>

          <div className="c3d-bloco">
            <h5>Historico do hub</h5>
            {historico.length === 0 ? (
              <p className="c3d-vazio">O hub ainda nao informou eventos.</p>
            ) : (
              <ul className="c3d-lista c3d-historico">
                {historico.map((ev, i) => (
                  <li key={`${texto(ev.hora)}-${i}`} className="c3d-item c3d-item-linha">
                    <span className="c3d-hora">{texto(ev.hora)}</span>
                    <span className="c3d-tipo">{texto(ev.tipo)}</span>
                    <span className="c3d-detalhe">{texto(ev.detalhe)}</span>
                  </li>
                ))}
              </ul>
            )}
          </div>
        </>
      )}

      <form className="c3d-form" onSubmit={(e) => void enviar(e)}>
        <h5>Enviar comando ao mascote 3D</h5>
        <div className="c3d-campos">
          <label>
            Comando
            <input
              type="text"
              value={comando}
              maxLength={40}
              onChange={(e) => setComando(e.target.value)}
              placeholder="ex.: FALAR"
              disabled={!podeEnviar}
            />
          </label>
          <label>
            Payload
            <input
              type="text"
              value={payload}
              maxLength={500}
              onChange={(e) => setPayload(e.target.value)}
              placeholder="texto ou dados do comando"
              disabled={!podeEnviar}
            />
          </label>
        </div>
        <div className="c3d-acoes">
          <button type="submit" className="c3d-botao" disabled={!podeEnviar || !comando.trim()}>
            {enviando ? 'Enviando…' : 'Enviar comando'}
          </button>
          {!podeEnviar && (
            <span className="c3d-linha">
              Disponivel quando o hub estiver configurado e com token presente.
            </span>
          )}
        </div>
        {retorno && (
          <p className="c3d-retorno" role="status">
            {retorno}
          </p>
        )}
      </form>
    </section>
  );
}
