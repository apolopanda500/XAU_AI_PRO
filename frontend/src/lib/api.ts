// Configuração única de API do frontend: localhost no desktop, configurável no Android.
// Prioridade: localStorage (ajuste em runtime) → variável VITE_* (build) → localhost (desktop).
//
// Android: o WebView não pode usar 127.0.0.1 (o gateway roda no PC/VPS do trader).
// Definir VITE_API_BASE/VITE_WS_URL no build (.env.production) OU ajustar em runtime
// pela tela de conexão (localStorage 'xau-api-base' / 'xau-ws-url').
//
// A PORTA do localhost desktop NÃO morre aqui: vem de `lib/portas.ts`, que a
// pergunta ao Tauri. Ver o motivo medido em `portas.ts`.
import { baseGatewayLocal, ehGatewayLocal, portaGateway, portaWsMercado } from './portas';
// CORRIGIDO 22/11/2026 ("APK nunca liga"): a leitura indireta
// `(import.meta as ViteEnv).env?.VITE_*` NAO e substituida pelo Vite em build —
// ele so injeta referencias LITERAIS `import.meta.env.VITE_*`. Resultado: no
// APK as variaveis do .env.production chegavam vazias e o app caira no
// loopback 127.0.0.1:9001 (que no Android nao e o PC).
//
// Declaracao literal para o TypeScript (sem `any`): o Vite substitui cada
// `import.meta.env.VITE_*` abaixo pelo valor do .env.production no build.
interface ImportMeta {
  readonly env: ImportMetaEnv;
}
interface ImportMetaEnv {
  readonly VITE_API_BASE?: string;
  readonly VITE_WS_URL?: string;
  readonly VITE_GATEWAY_TOKEN?: string;
}

function stored(key: string): string {
  try {
    // window.localStorage explícito: evita colisão com o localStorage experimental do Node 26 em testes.
    return typeof window !== 'undefined' ? (window.localStorage.getItem(key) ?? '') : '';
  } catch {
    return '';
  }
}

// Detecta plataforma mobile (Tauri injeta o user-agent do Android/iOS).
export function isMobileRuntime(): boolean {
  if (typeof navigator === 'undefined') return false;
  return /android|iphone|ipad|ipod/i.test(navigator.userAgent);
}

// Base HTTP do gateway.
//   Desktop: a base que o Tauri mandou no boot (ver `lib/portas.ts`) — e o
//            gateway local empacotado com o app. Sem o Tauri, 127.0.0.1:9027.
//   Android: VITE_API_BASE (servidor remoto) — fallback para o gateway padrão.
//
// MEDIDO em 09/10/2026: aqui estava `'http://127.0.0.1:9001'` escrito à mão,
// e o gateway subindo em 9011. A tela inteira ficava sem back-end — e o
// operador via "Falha ao inicializar o ambiente local seguro", sem nenhuma
// pista de que a porta era o motivo. A porta é uma MEDIDA, e quem mede é o
// Tauri (que lê `XAU_GATEWAY_PORT`). Aqui só se usa o valor que ele mandou.
export function apiBase(): string {
  const explicit = stored('xau-api-base') || import.meta.env.VITE_API_BASE;
  if (explicit) return explicit;
  const local = baseGatewayLocal();
  if (local) return local;
  // Sem configuração explícita: no desktop o gateway local é o default.
  if (isMobileRuntime()) {
    // Evita apontar para loopback no celular (o gateway não roda no dispositivo).
    console.warn('[api] Android sem VITE_API_BASE/xau-api-base: configure o gateway remoto.');
  }
  return `http://127.0.0.1:${portaGateway()}`;
}

// WebSocket de mercado.
//   Desktop: ws://127.0.0.1:<XAU_WS_PORT>/ws/market — o Tauri manda a porta.
//   Android: wss remoto via VITE_WS_URL / localStorage 'xau-ws-url'
//
// MEDIDO em 09/10/2026: aqui estava `ws://127.0.0.1:9002` escrito à mão. O Rust
// já lia `XAU_WS_PORT` — e o compilador acusava `porta_ws is never used`, com
// razão. Funcionava por ACASO, porque o padrão do Rust e o padrão do frontend
// eram o mesmo número; no dia em que a porta fosse movida, o Rust subiria na
// nova e o preço deixaria de atualizar, sem erro nenhum.
export function wsUrl(): string {
  const explicita = stored('xau-ws-url') || import.meta.env.VITE_WS_URL;
  if (explicita) return explicita;
  return `ws://127.0.0.1:${portaWsMercado()}/ws/market`;
}

/**
 * INDICA SE HA SERVIDOR WS REAL CONFIGURADO (22/11/2026).
 * O gateway FastAPI declara `transport: http-polling, websocket: false`: NAO
 * tem rota /ws/market. Sem esta funcao o hook tentava `ws://127.0.0.1:9002`
 * no desktop e `ws://10.0.2.2:9002` no Android, onde nao ha servidor — o
 * resultado era loop de reconexao e aviso de Mixed Content no WebView.
 * Os dados do app vem por HTTP polling; WS e apenas o feed de preco.
 * `true` so quando o usuario/build configurou um WS explicito.
 */
export function temWsConfigurado(): boolean {
  return Boolean(stored('xau-ws-url') || import.meta.env.VITE_WS_URL);
}

// ---------------------------------------------------------------------------
// Sessão de usuário (necessária no Android)
//
// O desktop recebe XAU_GATEWAY_TOKEN do Tauri, que o injeta no fetch. O Android
// não tem esse canal: o usuário faz login e recebe um token de sessão com TTL.
// Sem isto, toda chamada do celular volta 401 mesmo com o gateway configurado.
// ---------------------------------------------------------------------------

const SESSION_KEY = 'xau-session-token';
const SESSION_EXPIRY_KEY = 'xau-session-expiry';
const LEMBRAR_KEY = 'xau-lembrar-dias';

// Sessao "Nao lembrar": token so na memoria do processo, some ao fechar o app
// e nunca fica gravado no localStorage do aparelho.
let volatileToken = '';
let volatileExpiry = 0;

export function sessionToken(): string {
  if (volatileToken) {
    if (volatileExpiry > 0 && Date.now() >= volatileExpiry) {
      volatileToken = '';
      volatileExpiry = 0;
    } else {
      return volatileToken;
    }
  }
  const sessao = stored(SESSION_KEY);
  if (sessao) {
    // Sessao lembrada vencida nao pode esconder o token fixo do build. No APK
    // configurado o token embutido nunca expira; uma data antiga no aparelho
    // faria o app pedir login de novo sem necessidade.
    if (!sessionExpirou()) return sessao;
    setSessionToken('');
  }
  // APK configurado pelo DONO: API_TOKEN fixo embutido no build (sem login/expiracao).
  return import.meta.env.VITE_GATEWAY_TOKEN || "";
}

/** O build recebeu um token fixo do gateway (APK configurado pelo dono). */
export function temTokenEmbutido(): boolean {
  return Boolean(import.meta.env.VITE_GATEWAY_TOKEN);
}

/**
 * Ha credencial para falar com o gateway sem pedir login de conta do app.
 *
 * Regra do APK: token embutido entra direto, sempre. Token lembrado so vale
 * enquanto nao venceu. Sem nenhum dos dois, a tela de conexao MT5 aparece.
 */
export function temSessaoMobile(): boolean {
  if (temTokenEmbutido()) return true;
  return sessionToken() !== '';
}

export function setSessionToken(token: string): void {
  try {
    if (typeof window === 'undefined') return;
    if (token) {
      window.localStorage.setItem(SESSION_KEY, token);
    } else {
      window.localStorage.removeItem(SESSION_KEY);
      window.localStorage.removeItem(SESSION_EXPIRY_KEY);
    }
  } catch {
    // localStorage indisponível: o app segue sem sessão persistida.
  }
}

export function clearSessionToken(): void {
  volatileToken = '';
  volatileExpiry = 0;
  setSessionToken('');
}

function gravarExpiracao(expiraEmMs: number): void {
  try {
    if (typeof window !== 'undefined') {
      window.localStorage.setItem(SESSION_EXPIRY_KEY, String(expiraEmMs));
    }
  } catch {
    // sem storage a sessao lembrada vale ate o processo atual terminar.
  }
}

export type LoginResult =
  { ok: true; userId: number; expiresIn: number } | { ok: false; error: string };

// Type guard explicito. O tsconfig roda com "strict": false, e sem
// strictNullChecks o TypeScript nao estreita a uniao discriminada por
// `if (r.ok)`. O guard resolve sem precisar mexer no strict do projeto.
export function isLoginError(r: LoginResult): r is { ok: false; error: string } {
  return r.ok === false;
}

/**
 * Troca email+senha por um token de sessão. Não lança em erro de credencial.
 *
 * `rememberDays`: 0 = sessão só em memória (some ao fechar o app) e validade
 * padrão do servidor (1 h); >0 = grava token + expiração no aparelho e pede ao
 * gateway validade em dias (limitada no servidor).
 */
export async function loginUser(
  email: string,
  password: string,
  rememberDays = 0,
): Promise<LoginResult> {
  // trim defensivo: espaço em branco colado pelo teclado do celular é causa
  // clássica de login recusado, e o gateway normaliza mas a UX fica ruim.
  const emailLimpo = email.trim();
  const dias = Number.isFinite(Number(rememberDays)) ? Math.max(0, Math.floor(Number(rememberDays))) : 0;
  const corpo =
    dias > 0
      ? JSON.stringify({ email: emailLimpo, password, remember_days: dias })
      : JSON.stringify({ email: emailLimpo, password });
  try {
    const res = await fetch(`${apiBase()}/api/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: corpo,
      signal: AbortSignal.timeout(10_000),
    });
    const data = (await res.json().catch(() => ({}))) as {
      ok?: boolean;
      token?: string;
      user_id?: number;
      expires_in?: number;
      error?: string;
    };
    if (!res.ok || !data.ok || !data.token) {
      return { ok: false, error: data.error ?? `login recusado (${res.status})` };
    }
    const expiresIn = Number(data.expires_in ?? 0);
    if (dias > 0) {
      volatileToken = '';
      volatileExpiry = 0;
      setSessionToken(data.token);
      const validadeSec = expiresIn > 0 ? expiresIn : dias * 86400;
      gravarExpiracao(Date.now() + validadeSec * 1000);
    } else {
      // "Nao lembrar": descarta qualquer token persistido anterior e mantem a
      // sessao apenas na memoria RAM do app.
      setSessionToken('');
      volatileToken = data.token;
      volatileExpiry = expiresIn > 0 ? Date.now() + expiresIn * 1000 : 0;
    }
    return {
      ok: true,
      userId: Number(data.user_id ?? 0),
      expiresIn,
    };
  } catch (err) {
    return { ok: false, error: err instanceof Error ? err.message : 'falha de rede' };
  }
}

/** Encerra a sessão no gateway e descarta o token local. */
export async function logoutUser(): Promise<void> {
  const token = sessionToken();
  if (token) {
    try {
      await fetch(`${apiBase()}/api/auth/logout`, {
        method: 'POST',
        headers: { Authorization: `Bearer ${token}` },
        signal: AbortSignal.timeout(5_000),
      });
    } catch {
      // Mesmo sem resposta do gateway, o token local é descartado.
    }
  }
  clearSessionToken();
}

/** Verdadeiro quando a requisição é para o gateway, local ou remoto. */
export function isGatewayRequest(input: unknown): boolean {
  const raw =
    typeof Request !== 'undefined' && input instanceof Request ? input.url : String(input);
  if (!/^https?:\/\//i.test(raw)) return false;
  try {
    const url = new URL(raw);
    /*
      Era `url.port === '9001' && loopback`. Com o gateway em 9011 isso dava
      `false` para a própria requisição do app, e o token de sessão deixava de
      ser injetado — o gateway responderia 401 em tudo e o sintoma seria "o app
      perdeu a sessão". `ehGatewayLocal` compara com a base RESOLVIDA.
    */
    return ehGatewayLocal(url) || url.origin === new URL(apiBase()).origin;
  } catch {
    return false;
  }
}


// Exportacoes usadas por UserSessionGate/LoginScreen (perdidas no conflito 24/11).
export function sessionExpirou(): boolean {
  if (volatileToken && volatileExpiry > 0 && Date.now() >= volatileExpiry) return true;
  try {
    const exp = typeof window !== "undefined" ? window.localStorage.getItem(SESSION_EXPIRY_KEY) : null;
    if (!exp) return false; // token fixo embutido no APK nunca expira
    const ms = Number(exp);
    return Number.isFinite(ms) && Date.now() >= ms;
  } catch { return false; }
}

export function lembrarSessao(dias: number): void {
  try {
    if (typeof window !== "undefined") window.localStorage.setItem(LEMBRAR_KEY, String(Math.max(0, dias)));
  } catch {}
}
