import React, { useState } from 'react';
import { verificarPin } from '../auth/auth';

interface MobileBiometricLockProps {
  onUnlocked: () => void;
}

// Tela de bloqueio por PIN/Biometria. O PIN e validado pelo mesmo caminho do
// LockScreen (auth/auth -> PBKDF2-SHA256, 150k iteracoes): nunca existe PIN
// fixo no codigo.
export const MobileBiometricLock: React.FC<MobileBiometricLockProps> = ({ onUnlocked }) => {
  const [pin, setPin] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const handleBiometricAuth = async () => {
    setBusy(true);
    setError(null);
    try {
      if (typeof window !== 'undefined' && window.PublicKeyCredential) {
        const available = await PublicKeyCredential.isUserVerifyingPlatformAuthenticatorAvailable();
        if (available) {
          const challenge = new Uint8Array(32);
          crypto.getRandomValues(challenge);
          await navigator.credentials.get({
            publicKey: {
              challenge,
              timeout: 30000,
              userVerification: 'required',
              rpId: window.location.hostname || undefined,
              user: {
                id: new Uint8Array(16),
                name: 'xau-ai-pro',
                displayName: 'XAU AI PRO',
              },
              pubKeyCredParams: [{ type: 'public-key', alg: -7 }],
            } as any,
          });
          onUnlocked();
          return;
        }
      }
      setError('Biometria não configurada neste aparelho. Use o PIN.');
    } catch {
      setError('Autenticação biométrica cancelada ou indisponível. Use o PIN.');
    } finally {
      setBusy(false);
    }
  };

  const handlePinSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (busy) return;
    setBusy(true);
    setError(null);
    try {
      const ok = await verificarPin(pin).catch(() => false);
      if (ok) {
        onUnlocked();
        return;
      }
      setError('PIN incorreto.');
      setPin('');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="auth-screen">
      <form className="auth-card card" onSubmit={handlePinSubmit}>
        <div className="auth-logo">
          XAU <span>AI PRO</span>
        </div>
        <p className="auth-sub">
          O PIN protege a abertura do app e é pedido nesta tela de bloqueio.
        </p>
        <button
          type="button"
          disabled={busy}
          onClick={() => void handleBiometricAuth()}
        >
          {busy ? 'Verificando.' : 'Desbloquear com Digital / Face'}
        </button>
        <div className="field">
          <label htmlFor="pin-mobile">PIN</label>
          <input
            id="pin-mobile"
            type="password"
            inputMode="numeric"
            autoComplete="current-password"
            maxLength={8}
            value={pin}
            onChange={(e) => setPin(e.target.value.replace(/\D/g, ''))}
          />
        </div>
        {error && <span className="auth-erro">{error}</span>}
        <div className="auth-actions">
          <span className="muted">
            PIN validado com PBKDF2-SHA256 (150k iterações) e salvo apenas neste dispositivo.
          </span>
          <button className="btn primary" type="submit" disabled={busy || pin.length < 4}>
            Desbloquear
          </button>
        </div>
      </form>
    </div>
  );
};

export default MobileBiometricLock;
