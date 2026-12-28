import { useState } from 'react';
import { apiBase } from '../lib/api';

type ExecResult = {
  ok?: boolean;
  intent?: string;
  requires_confirmation?: boolean;
  message?: string;
  error?: string;
  resposta?: string;
  [k: string]: unknown;
};

function tokenLocal(): string {
  try {
    return (localStorage.getItem('xau-session-token') || '').trim();
  } catch {
    return '';
  }
}

export default function CopilotCommandBar() {
  const [comando, setComando] = useState('');
  const [busy, setBusy] = useState(false);
  const [resultado, setResultado] = useState<ExecResult | null>(null);
  const [confirmar, setConfirmar] = useState(false);

  const enviar = async (forcarConfirmacao = false) => {
    const texto = comando.trim();
    if (!texto) return;
    setBusy(true);
    try {
      const headers: Record<string, string> = { 'Content-Type': 'application/json' };
      const tok = tokenLocal();
      if (tok) headers.Authorization = `Bearer ${tok}`;
      const r = await fetch(`${apiBase()}/api/copilot/executar`, {
        method: 'POST',
        headers,
        body: JSON.stringify({ comando: texto, confirm: forcarConfirmacao }),
      });
      const data = (await r.json().catch(() => ({}))) as ExecResult;

      // Comandos de acao usam /executar. Perguntas livres caem no /perguntar (contexto vivo).
      if (!forcarConfirmacao && (data.intent === 'DESCONHECIDO' || (!data.ok && !data.requires_confirmation))) {
        const rp = await fetch(`${apiBase()}/api/copilot/perguntar`, {
          method: 'POST',
          headers,
          body: JSON.stringify({ pergunta: texto }),
        });
        const dp = (await rp.json().catch(() => ({}))) as ExecResult;
        if (dp && (dp.ok || dp.resposta)) {
          setResultado({ ...dp, origem: 'perguntar', fallback_de: data.intent || 'executar' });
          setConfirmar(false);
          return;
        }
      }

      setResultado(data);
      setConfirmar(Boolean(data.requires_confirmation && !data.ok));
    } catch (e) {
      setResultado({ ok: false, error: e instanceof Error ? e.message : 'erro ao executar comando' });
      setConfirmar(false);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="card" style={{ marginTop: 12 }}>
      <div className="section-head">
        <div>
          <h3 style={{ margin: 0 }}>Copiloto (EA + IA)</h3>
          <span className="muted">Comandos: status, analisar mercado, sugerir limites, ligar/pausar auto, emergencia</span>
        </div>
      </div>
      <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
        <input
          value={comando}
          onChange={(e) => setComando(e.target.value)}
          placeholder="Digite um comando para o copiloto..."
          style={{ flex: 1, minWidth: 220 }}
          aria-label="Comando do copiloto"
        />
        <button type="button" className="btn" onClick={() => void enviar(false)} disabled={busy || !comando.trim()}>
          {busy ? 'Enviando…' : 'Enviar'}
        </button>
        {confirmar && (
          <button type="button" className="btn danger" onClick={() => void enviar(true)} disabled={busy}>
            Confirmar ação
          </button>
        )}
      </div>
      {resultado && (
        <pre style={{ marginTop: 10, whiteSpace: 'pre-wrap', fontSize: 12, maxHeight: 220, overflow: 'auto' }}>
          {JSON.stringify(resultado, null, 2)}
        </pre>
      )}
    </div>
  );
}
