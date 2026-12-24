// Worker proxy fixo (100% gratuito) do gateway XAU_AI_PRO.
//
// Arquitetura:
//   APK (HTTPS) -> xau-gw-proxy.rickjax123.workers.dev -> quick tunnel atual
//                                                        (*.trycloudflare.com)
//
// A URL do quick tunnel fica no KV (XAU_KV -> CURRENT_TUNNEL_URL) e e
// atualizada pela propria VM Oracle em POST /_internal/update-tunnel quando o
// servico xau-quick-tunnel sobe com uma URL nova.
//
// Bindings esperados no Worker:
//   - KV namespace : XAU_KV
//   - Secret       : TUNNEL_SYNC_SECRET
//   - Variavel opc.: FALLBACK_TUNNEL_URL
const UPDATE_PATH = "/_internal/update-tunnel";
const KV_KEY = "CURRENT_TUNNEL_URL";
const TUNNEL_RE = /^https:\/\/[a-z0-9-]+\.trycloudflare\.com$/;

function json(data, status) {
  return new Response(JSON.stringify(data), {
    status: status || 200,
    headers: { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store" },
  });
}

async function safeEqual(a, b) {
  if (typeof a !== "string" || typeof b !== "string" || !a || !b) return false;
  const enc = new TextEncoder();
  const [ha, hb] = await Promise.all([
    crypto.subtle.digest("SHA-256", enc.encode(a)),
    crypto.subtle.digest("SHA-256", enc.encode(b)),
  ]);
  const ua = new Uint8Array(ha);
  const ub = new Uint8Array(hb);
  let diff = 0;
  for (let i = 0; i < ua.length; i++) diff |= ua[i] ^ ub[i];
  return diff === 0;
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    // 1. Rota interna protegida para a VM registrar a URL atual do tunel.
    if (url.pathname === UPDATE_PATH && request.method === "POST") {
      const provided = request.headers.get("X-Sync-Secret") || "";
      if (!(await safeEqual(provided, env.TUNNEL_SYNC_SECRET))) {
        return json({ ok: false, error: "unauthorized" }, 401);
      }
      let body;
      try {
        body = await request.json();
      } catch {
        return json({ ok: false, error: "invalid_json" }, 400);
      }
      const target = String((body && body.tunnel_url) || "").trim().replace(/\/+$/, "");
      if (!TUNNEL_RE.test(target)) return json({ ok: false, error: "invalid_url" }, 400);
      await env.XAU_KV.put(KV_KEY, target);
      return json({ ok: true, updated: target }, 200);
    }

    // 2. CORS preflight para o WebView do APK.
    if (request.method === "OPTIONS") {
      return new Response(null, {
        status: 204,
        headers: {
          "Access-Control-Allow-Origin": "*",
          "Access-Control-Allow-Methods": "GET, POST, PUT, PATCH, DELETE, OPTIONS",
          "Access-Control-Allow-Headers": "Authorization, Content-Type, Accept, X-Requested-With",
          "Access-Control-Max-Age": "86400",
        },
      });
    }

    // 3. URL ativa do tunel no KV.
    const targetBase = ((await env.XAU_KV.get(KV_KEY)) || env.FALLBACK_TUNNEL_URL || "").replace(/\/+$/, "");
    if (!targetBase) return json({ ok: false, error: "tunnel_not_configured" }, 503);

    let dest;
    try {
      dest = new URL(url.pathname + url.search, targetBase);
    } catch {
      return json({ ok: false, error: "invalid_tunnel" }, 503);
    }
    if (dest.origin !== new URL(targetBase).origin) {
      return json({ ok: false, error: "invalid_destination" }, 400);
    }

    // 4. Encaminha preservando metodo, corpo e Authorization (Bearer).
    const headers = new Headers(request.headers);
    headers.set("Host", dest.host);
    for (const h of [
      "cf-connecting-ip",
      "cf-ipcountry",
      "cf-ray",
      "cf-visitor",
      "x-forwarded-proto",
      "x-real-ip",
    ]) {
      headers.delete(h);
    }

    const init = { method: request.method, headers, redirect: "manual" };
    if (request.method !== "GET" && request.method !== "HEAD") init.body = request.body;

    let upstream;
    try {
      upstream = await fetch(dest.toString(), init);
    } catch {
      return json({ ok: false, error: "gateway_unavailable" }, 502);
    }

    const responseHeaders = new Headers(upstream.headers);
    responseHeaders.delete("content-encoding");
    responseHeaders.delete("content-length");
    responseHeaders.delete("transfer-encoding");
    responseHeaders.delete("connection");
    responseHeaders.set("Access-Control-Allow-Origin", "*");
    responseHeaders.set("Cache-Control", "no-store");

    return new Response(upstream.body, {
      status: upstream.status,
      statusText: upstream.statusText,
      headers: responseHeaders,
    });
  },
};
