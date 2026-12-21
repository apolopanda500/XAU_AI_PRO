import { useState } from 'react';
import LoginScreen from './LoginScreen';
import { isMobileRuntime, temSessaoMobile } from '../../lib/api';

interface Props {
  children: React.ReactNode;
}

// Portão de sessão de usuário.
//
// Desktop: sem sessão de usuário; o token vem do Tauri (installGatewayAuth).
//
// Mobile (APK): entra direto quando existe credencial no aparelho — token
// embutido no build (VITE_GATEWAY_TOKEN) ou sessão válida salva pelo login.
// Sem credencial, mostra a tela de login: antes daqui o APK ia direto ao app
// sem token nenhum, e o gateway (fail-closed) respondia 401 em TODA rota.
// O login também traz o painel de configuração do endereço do gateway, que é
// onde se corrige a URL quando o túnel da VM muda.
export default function UserSessionGate({ children }: Props) {
  const [autenticado, setAutenticado] = useState(
    () => !isMobileRuntime() || temSessaoMobile(),
  );

  if (!autenticado) {
    return <LoginScreen onAutenticado={() => setAutenticado(true)} />;
  }
  return <>{children}</>;
}
