# MT5 Adapter EA (Copilot Ultra 3D)

Adaptador Expert Advisor (MQL5) que consome a fila de ordens do Hub e executa no MetaTrader 5 com controles básicos de segurança.

## Arquivos
- `AdaptadorCopilot.mq5`: EA principal (polling do hub, execução de ordens/comandos, proteções).

## Configuração
1. Compile/instale o EA no MetaTrader 5.
2. Em **Ferramentas > Opções > Expert Advisors**, permita WebRequest para a URL do hub (ex.: `https://copilot-ultra-3d-hub.onrender.com`).
3. Defina os inputs do EA:
   - `HubURL`: URL base do hub (sem `/mt5/pull`)
   - `ApiToken`: mesmo `COPILOT_TOKEN` do hub
   - `PerdaMaximaDiariaReais`, `MaxPosicoesSimultaneas`, `PollMs`

## Fluxo
- Consulta periódica: `GET /mt5/pull` com header `x-token`.
- Executa comandos suportados pelo EA (ex.: abertura/fechamento conforme payload).
- Respeita travas locais (limite de perda diária, limite de posições, etc., conforme implementação do EA).

## Segurança
- **Não** use token de fallback em produção.
- Mantenha `COPILOT_TOKEN` sincronizado entre Hub, MT5 e Android.
- Use kill-switch/circuit breakers conforme política do projeto (`SECURITY.md`).