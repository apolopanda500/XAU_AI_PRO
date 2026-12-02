import { useEffect, useRef } from 'react';
import { sincronizarAutomaticamenteMt5 } from '../lib/autoMt5Sync';

/**
 * Vigia a conta logada no MT5 e sincroniza o app quando ela troca.
 *
 * Montado no `App`, nao dentro da tela de conexoes: o dono troca de conta no
 * computador enquanto esta em qualquer aba do celular, e nao deve precisar
 * entrar em Configuracoes para o app acompanhar.
 *
 * Falha de rede engole o erro de proposito e tenta de novo no proximo tick —
 * a cached de identidade so avanca depois de gravacao+leitura bem sucedidas.
 */
export function useAutoMt5Sync(intervalMs = 10000): void {
  const ocupado = useRef(false);

  useEffect(() => {
    let vivo = true;

    const rodar = async () => {
      if (ocupado.current) return;
      ocupado.current = true;
      try {
        await sincronizarAutomaticamenteMt5();
      } catch {
        // Sem logged de segredo e sem mudar estado: o proximo tick tenta.
      } finally {
        ocupado.current = false;
      }
    };

    void rodar();

    const timer = window.setInterval(() => {
      if (vivo && document.visibilityState === 'visible' && navigator.onLine) void rodar();
    }, intervalMs);

    const aoVoltar = () => {
      if (vivo && document.visibilityState === 'visible' && navigator.onLine) void rodar();
    };
    document.addEventListener('visibilitychange', aoVoltar);
    window.addEventListener('online', aoVoltar);
    window.addEventListener('focus', aoVoltar);

    return () => {
      vivo = false;
      window.clearInterval(timer);
      document.removeEventListener('visibilitychange', aoVoltar);
      window.removeEventListener('online', aoVoltar);
      window.removeEventListener('focus', aoVoltar);
    };
  }, [intervalMs]);
}

export default useAutoMt5Sync;
