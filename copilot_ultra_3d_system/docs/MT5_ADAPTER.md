# ADAPTADOR MT5 COPILOT — ponte entre os dois projetos

> Documento partilhado pelos projetos `mascote-copilot` (C:\Users\Micro\mascote-copilot)
> e `XAU_AI_PRO` (MQL5\Experts\XAU_AI_PRO). Descreve o estado medido do adaptador
> criado em 12/11/2026 e como cada lado deve usá-lo.

## O que é

`mt5_adapter/` (em `mascote-copilot`) é um adaptador local que permite a um
**Copilot externo** operar o MetaTrader 5 deste PC: ler conta/posições/ordens/
histórico/ticks/barras, enviar e fechar ordens, compilar o EA e fazer deploy do
`.ex5` para a pasta Experts do terminal.

Duas portas de entrada, mesmo núcleo (`mt5_core.py`):

| Porta | Ficheiro | Para quem |
|---|---|---|
| REST local `http://127.0.0.1:9870` | `rest_server.py` | qualquer cliente HTTP (scripts, dashboards, bots) |
| MCP stdio | `mcp_server.py` | clientes MCP (Copilot, OpenCode, etc.) |

Não depende do robô Android; é um módulo independente.

## Estado medido em 12/11/2026 (não presumido)

- Python 3.13.18 do venv do mascote-copilot; `MetaTrader5==5.0.6231`, `mcp==2.3.0`,
  `fastapi==0.162.5`, `uvicorn==0.54.0` instalados.
- `rest_server` arrancou: `/health` → `{ok:true, armed:false, stop_switch:false, max_lot:1.0}`;
  sem token → 401; com token → `/account` devolveu a conta demo real
  (`113568614 @ MetaQuotes-Demo`, balance 12.733,64).
- Ordem sem `armed` → `dry_run` corretamente (**nada enviado**).
- `mcp_server` importa; tools `mt5_*` listadas.
- Terminal MT5 ativo; o adaptador faz **attach** ao terminal já aberto.
- Nada commitado em nenhum dos repositórios.

## Segurança (o que vale para ambos os lados)

1. **Token Bearer** obrigatório (`mt5_adapter/token.local` ou env `MT5_ADAPTER_TOKEN`).
2. **Escrita é dry-run por omissão.** Executar ordens só com `MT5_ADAPTER_ARM=1`
   ou `"armed": true`.
3. **Caps:** `MT5_ADAPTER_MAX_LOT` (padrão 1.0), slippage máx `MT5_ADAPTER_MAX_SLIPPAGE` (padrão 30).
4. **Kill-switch:** ficheiro `mt5_adapter/STOP_MT5.txt` bloqueia toda a escrita na hora.
5. **Log:** `mt5_adapter/logs/mt5_adapter.log` (JSONL) — cada escrita fica registada.
6. **Token e logs não são versionados** (`.gitignore`: `mt5_adapter/token.local`,
   `STOP_MT5.txt`, `logs/`).

## O que o adaptador NÃO faz (limites honestos)

- **Gráficos/perfis/F7/reattach** e o bit "Permitir negociação algorítmica": a API
  Python do MT5 não controla a GUI — continua manual no terminal.
- **Compilar** exige o MetaEditor (`metaeditor64.exe`, configurável via
  `MT5_ADAPTER_METAEDITOR`).
- **Não valida estratégia nem lucro.** Executa o que o Copilot mandar — a
  responsabilidade de gestão de risco é de quem chama.
- Conta atual: **demo**. Mudar para real é decisão do dono, fora do código.

## O que o lado XAU_AI_PRO deve saber

- O forward de 30 dias (janela `12/11/2026 21:01 servidor`, v1.2.210) **não é
  tocado** por este adaptador; o adaptador não altera o EA nem os gráficos.
- Se o Copilot usar `/compile` + `/deploy` para `XAU_AI_PRO`, o MD5 do `.ex5`
  muda e o `forward-gate.ps1` reportará `divergente=True` — é esperado e é o
  sinal para re-declarar via `Tools\declarar-forward.ps1`, nunca à mão.
- **Não usar** o adaptador para alterar ordens/posições da frota de 15 gráficos
  sem ordem explícita do dono — a janela de medição está em curso.

## O que o lado mascote-copilot deve saber

- O adaptador não usa OpenCV/pyautogui/uiautomator; é HTTP+MCP sobre a API
  oficial `MetaTrader5`.
- `requirements.txt` do projeto foi atualizado com as 4 dependências novas.
- O token está em `mt5_adapter/token.local` — nunca o imprimir em logs/chats.

## Arranque rápido (qualquer um dos lados)

```powershell
cd C:\Users\Micro\mascote-copilot
.\.venv\Scripts\python.exe -m uvicorn mt5_adapter.rest_server:app --host 127.0.0.1 --port 9870
.\.venv\Scripts\python.exe -m mt5_adapter.mcp_server   # para clientes MCP
```
