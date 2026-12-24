# GUIA NUVEM GRATIS 24/7 — XAU AI PRO (R$ 0,00/mes)

Arquitetura gratuita para rodar o Gateway 24/7 com HTTPS fixo e usar o APK no
celular pelo 4G/5G com o PC de casa desligado — sem comprar dominio.

## Arquitetura

| Camada | Servico gratuito | Papel |
|---|---|---|
| Servidor 24/7 | Oracle Cloud Always Free | VM Ubuntu `168.75.68.22` rodando Gateway FastAPI + Core Rust (porta interna 9027) |
| HTTPS fixo | Cloudflare Worker `xau-gw-proxy.rickjax123.workers.dev` | Proxy reverso com CORS; busca a URL ativa do tunel no KV `XAU_KV` (`CURRENT_TUNNEL_URL`) |
| Tunel dinamico | cloudflared quick tunnel (`*.trycloudflare.com`) | Servico systemd `xau-quick-tunnel` na VM; a URL muda quando o container reinicia |
| Auto-sincronizacao | `/usr/local/bin/xau_sync_tunnel_to_worker.sh` | Chamado pelo `xau-quick-tunnel` a cada nova URL; faz `POST /_internal/update-tunnel` com `X-Sync-Secret` |
| App no celular | APK `XAU_AI_PRO` 1.2.191 | `VITE_API_BASE=https://xau-gw-proxy.rickjax123.workers.dev`, login por e-mail/senha, sem token mestre embutido |

Fluxo:

```
APK -> https://xau-gw-proxy.rickjax123.workers.dev -> KV (CURRENT_TUNNEL_URL)
    -> https://<atual>.trycloudflare.com -> http://127.0.0.1:9027 (VM) -> MT5/gateway
```

## Arquivos deste pacote

- `deploy/cloud_free/worker_proxy.js` — codigo do Worker (proxy + CORS + rota interna).
- `deploy/cloud_free/sync_tunnel_to_worker.sh` — script instalado na VM como
  `/usr/local/bin/xau_sync_tunnel_to_worker.sh`.
- `deploy/cloud_free/Dockerfile`, `docker-compose.yml`, `.env.cloud.example` — stack da VM.

## Configuracao do Worker (Cloudflare)

- Nome: `xau-gw-proxy` (`https://xau-gw-proxy.rickjax123.workers.dev`)
- KV: `XAU_KV` (namespace `xau_gateway_locator`), chave `CURRENT_TUNNEL_URL`
- Segredo: `TUNNEL_SYNC_SECRET` (o mesmo valor fica em
  `/home/ubuntu/.config/xau/worker_update.env` na VM, chmod 600)
- Rota interna: `POST /_internal/update-tunnel` com header `X-Sync-Secret` e
  corpo `{"tunnel_url":"https://...trycloudflare.com"}`
- `xau-ai-pro.rickjax123.workers.dev` permanece livre para o portal estatico.

## Configuracao da VM Oracle

```bash
# servico do quick tunnel (enabled + Restart=always)
systemctl status xau-quick-tunnel.service

# arquivo com a URL atual
cat /home/ubuntu/xau_quick_tunnel_url.txt

# configuracao do sync (sem imprimir o segredo)
grep WORKER_ENDPOINT /home/ubuntu/.config/xau/worker_update.env

# teste manual do sync
/usr/local/bin/xau_sync_tunnel_to_worker.sh
```

O `/usr/local/bin/xau_quick_tunnel.sh` inicia o cloudflared, grava a URL em
`/home/ubuntu/xau_quick_tunnel_url.txt` e executa o sync em segundo plano. Se a
VM reiniciar ou o servico cair, o systemd sobe de novo e o Worker e atualizado
automaticamente.

## APK

- Endereco fixo: `VITE_API_BASE=https://xau-gw-proxy.rickjax123.workers.dev`
- `VITE_GATEWAY_TOKEN` vazio: o app autentica em `POST /api/auth/login` com
  e-mail/senha e recebe o Bearer da sessao.
- Se o celular estiver com APK antigo apontando para um `trycloudflare.com`
  vencido, use **Configurar gateway** na tela de login e cole a URL do Worker.

## Operacao

- Para usar o MT5 do PC sob demanda: suba um quick tunnel do PC apontando para
  `http://127.0.0.1:9027`, rode o sync apontando para ele e, ao terminar,
  reinicie o `xau-quick-tunnel` na VM (ou rode o sync da VM) para voltar ao 24/7.
- O gateway de producao nao expoe WebSocket (`/ws/market`); o app usa polling HTTP.
- `ALLOW_SELF_REGISTER=0` por padrao.
- Troque a senha da conta e o `XAU_GATEWAY_TOKEN` caso algum segredo tenha
  aparecido em conversa/log.
