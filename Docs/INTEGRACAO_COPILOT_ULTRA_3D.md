# Integração: XAU AI PRO + Copilot Ultra 3D System

Este repositório passou a conter os dois projetos em uma base única:

- **XAU AI PRO** (raiz): gateway/backend, frontend Tauri, EA MQL5, núcleo Rust e operação de trading.
- **Copilot Ultra 3D System** (`copilot_ultra_3d_system/`): app Android mascote 3D, hub MCP/nuvem, adapter MT5 e scripts/docs do ecossistema Copilot.

## Objetivo da fusão

- Manter o XAU AI PRO como produto principal de operação/trading.
- Incorporar o Copilot Ultra 3D como módulo integrado no mesmo repositório (código, docs e componentes).
- Permitir evolução conjunta (UI/mascote 3D, automação, MCP/hub e integrações MT5).

## Estrutura adicionada

- `copilot_ultra_3d_system/android-mascot-app/` — app Android (mascote 3D)
- `copilot_ultra_3d_system/nuvem_mcp_hub/` — hub/serviços MCP em nuvem
- `copilot_ultra_3d_system/mt5-adapter-ea/` — adapter EA/MT5
- `copilot_ultra_3d_system/docs/` e `scripts/` — documentação e automações

## Regras de segurança (mantidas)

- Não alterar `.ex5` de produção sem validação explícita.
- Não expor tokens/senhas/`.env`.
- Não alterar porta 9027 nem parâmetros de risco sem autorização.
- Nenhuma ordem real sem confirmação explícita.