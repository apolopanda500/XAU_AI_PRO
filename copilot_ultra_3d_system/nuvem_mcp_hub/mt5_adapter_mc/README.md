# mt5_adapter — adaptador local para Copilots operarem o MT5

Módulo **independente** dentro do `mascote-copilot`. Não toca no robô de Android.
Objetivo: um Copilot externo (MCP ou HTTP) poder **ler e operar** o MetaTrader 5
deste PC, com autenticação e limites de segurança.

## Componentes

| Ficheiro | Papel |
|---|---|
| `mt5_core.py` | Núcleo: ligação ao terminal MT5 aberto, leitura, ordens, compile, deploy, logs |
| `rest_server.py` | API REST local (FastAPI) em `127.0.0.1:9870` |
| `mcp_server.py` | Servidor MCP (stdio) para clientes MCP (Copilot etc.) |
| `token.local` | Token Bearer (não versionado) |
| `STOP_MT5.txt` | Kill-switch: a presença do ficheiro bloqueia toda a escrita/ordens |
| `logs/mt5_adapter.log` | Registo JSONL de cada operação de escrita |

## Arranque

```powershell
cd C:\Users\Micro\mascote-copilot
# REST
.\.venv\Scripts\python.exe -m uvicorn mt5_adapter.rest_server:app --host 127.0.0.1 --port 9870
# MCP (stdio)
.\.venv\Scripts\python.exe -m mt5_adapter.mcp_server
```

## Exemplo de config MCP (Copilot / .mcp.json)

```json
{
  "mcpServers": {
    "mt5-adapter": {
      "command": "C:\\Users\\Micro\\mascote-copilot\\.venv\\Scripts\\python.exe",
      "args": ["-m", "mt5_adapter.mcp_server"],
      "cwd": "C:\\Users\\Micro\\mascote-copilot"
    }
  }
}
```

## REST (token em `mt5_adapter/token.local` ou env `MT5_ADAPTER_TOKEN`)

```
Authorization: Bearer <token>
GET  /health                (sem auth — estado do adaptador)
GET  /terminal /account /positions /orders /deals?days=7
GET  /symbol/{s} /tick/{s} /bars/{s}?timeframe=H1&count=100
POST /order          {"symbol":"EURUSD","side":"BUY","volume":0.01,"sl":...,"tp":...}
POST /close          {"ticket":123}
POST /order/delete   {"ticket":123}
POST /compile        {"source":"C:\\...\\XAU_AI_PRO.mq5"}
POST /deploy         {"ex5":"C:\\...\\XAU_AI_PRO.ex5","dest_relative":"XAU_AI_PRO"}
```

## Segurança e limites (obrigatórios)

- **Leitura**: exige token, sem outras restrições.
- **Escrita (ordem/fecho/delete)**: por omissão devolve `dry_run` — **nada é enviado**.
  Para executar de verdade: `MT5_ADAPTER_ARM=1` no ambiente, ou `"armed": true` no pedido.
- **Caps hard-coded**: `MT5_ADAPTER_MAX_LOT` (padrão 1.0) — volume acima é recusado.
  Desvio máximo `MT5_ADAPTER_MAX_SLIPPAGE` (padrão 30 pontos).
- **Kill-switch**: `echo x > mt5_adapter\STOP_MT5.txt` bloqueia toda a escrita na hora.
- Tudo fica registado em `logs/mt5_adapter.log`.

## Honestidade — o que o adaptador NÃO consegue fazer

- **Gráficos/perfis MT5** (reattach, F7, "Permitir negociação algorítmica"): a API Python
  do MT5 **não** controla a GUI. Isso continua manual no terminal.
- **Compilar sem MetaEditor**: `/compile` usa o `metaeditor64.exe` (caminho configurável
  via `MT5_ADAPTER_METAEDITOR`).
- **Garantir lucro**: o adaptador executa o que o Copilot mandar — não valida estratégia.
- **Conta real**: está ligado à conta demo `113568614 @ MetaQuotes-Demo`. Trocar para real
  é decisão sua, fora deste código.

## Estado validado em 12/11/2026 (medido)

- `rest_server` arrancou, `/health` ok, `/account` devolveu a conta demo real
  (balance 12.733,64), ordem sem ARM devolveu `dry_run` corretamente, sem token → 401.
- `mcp_server` importa e lista as tools `mt5_*` (account, positions, orders, deals,
  symbol, tick, bars, order, close, delete, compile, deploy).
- Nada commitado no repositório.
