# Auditoria Full 10/10 - XAU_AI_PRO (cloud-free)

Data: 2026-12-23 (execucao local)
Branch: `cloud-free` (clone `C:\Users\Micro\xau-runtime/src/xau-cloud-free`)
Escopo: Blocos 0-4 conforme autorizacao "full" (sem tocar `.ex5` de producao, porta 9027, inputs de risco, tokens `.env`)

## Resumo executivo

| Bloco | Escopo | Resultado | Commit/Push |
|---|---|---|---|
| 0 | Lote pendente (PriceChart/main.tsx/componentes app/data_pipeline) | APROVADO | `4bbd89c` pushed |
| 1 | `app/tabs/charts.py` + `market.py` (ChartCanvas) | APROVADO | `09d3bfa` pushed |
| 2 | Backend critico (`fastapi_gateway.py`, `auto_engine.py`, `mt5_bridge.py`, `remote_auth.py`) | AUDITADO - sem alteracao de codigo necessaria | sem commit (nenhuma mudanca) |
| 3 | Pipeline Python (`train.py`, `predict.py`, `pipeline.py`, `model_registry.py`, `auto_retrain.py`) | AUDITADO - sem alteracao de codigo necessaria | sem commit (nenhuma mudanca) |
| 4 | Frontend/core/MQL5 auditoria | VALIDADO com ressalvas de ambiente/checkout | este relatorio |

## Bloco 0 - Fechado

Alteracoes:
- `frontend/src/components/charts/PriceChart.tsx`: roda do mouse faz zoom direto (sem Shift/Ctrl), ancorado no cursor; `deltaX` (touchpad) mantem rolagem horizontal do tempo.
- `frontend/src/components/charts/PriceChart.deslocamento.test.tsx`: teste atualizado para o novo comportamento de zoom direto.
- `frontend/src/main.tsx`: bloqueio global de `contextmenu` em areas nao editaveis (nao bloqueia INPUT/TEXTAREA/contentEditable).
- `app/components/button.py`: `_refresh_theme()` para reconstruir cores no runtime.
- `app/components/banner.py`: constantes `TICK_MS`/`IDLE_TICK_MS`.
- `app/components/cards.py`: remove duplicata de `BuyButton/SellButton` (reexporta fonte unica de `app.components.button`).
- `app/components/sidebar.py`: versao dinamica lida de `Docs/version.json`/`VERSION` (sem hardcode).
- `Python/data/data_pipeline.py`: `remove_duplicates()` inclui `Symbol` no subset (evita colisao entre ativos no mesmo timestamp/OHLC).

Validacao:
- `npx tsc --noEmit` (frontend): EXIT=0.
- `npx vitest run` (frontend): 100 arquivos de teste, 1110 testes passados, 0 falhas.
- `pytest tests/test_app_core.py tests/test_table_diff.py tests/test_trading_mcp.py -q`: 42 passed, 1 skipped.

## Bloco 1 - Fechado

Alteracoes:
- `app/tabs/charts.py` (`ChartCanvas`): zoom direto por roda (`MouseWheel`) sem Shift; suporte Linux `Button-4`/`Button-5`; menu de contexto profissional no botao direito (`Button-3`) com Aumentar/Diminuir zoom, Centralizar/Resetar, Alternar grade, Alternar volume, Limpar desenhos. `market.py` usa o mesmo `ChartCanvas`, portanto coberto.

Validacao:
- `python -m py_compile app/tabs/charts.py app/tabs/market.py`: OK.
- `pytest tests/test_app_core.py tests/test_table_diff.py tests/test_trading_mcp.py -q`: 42 passed, 1 skipped.

## Bloco 2 - Backend critico (auditoria)

Arquivos auditados: `backend/fastapi_gateway.py`, `backend/auto_engine.py`, `backend/mt5_bridge.py`, `backend/remote_auth.py`.

Achados:
- Auth fail-closed presente no middleware do gateway (`sem token configurado` => 401; Bearer invalido => 401; sessao remota validada por hash). `remote_auth.authenticate` converte erro de SQLite em negacao (PermissionError) - fail-closed.
- Rotas publicas limitadas a `/api/auth/login|register|ping` e docs.
- `mt5_bridge` mantem allowlist de leitura GET/HEAD e escrita segura restrita (`POST /api/auto/config`, `POST /api/connections/<id>/test`); `HTTPError` tratado como resposta HTTP.
- Referencias a XAUUSD/GOLD/Binance/MEXC no backend sao de mapeamento de alias/integracao real (nao hardcode de credencial/risco); nao removidas para nao quebrar compatibilidade.

Validacao:
- `pytest -k "backend or gateway or auto_engine or mt5_bridge or remote_auth" -q`: 244 passed, 11 skipped, 1470 deselected.

## Bloco 3 - Pipeline Python (auditoria)

Arquivos auditados: `Python/train.py`, `Python/predict.py`, `Python/pipeline.py`, `Python/model_registry.py`, `Python/auto_retrain.py`.

Achados:
- `data_pipeline.remove_duplicates` corrigido no Bloco 0 para incluir `Symbol` (neutralidade multi-ativo).
- Nao foram encontrados `eval/exec` ou segredos hardcoded nos arquivos auditados.
- `model_registry` contem XAUUSD apenas em exemplo de `__main__` (nao caminho de runtime).
- Nao houve mudanca de contrato de features/treino neste bloco (sem evidencia de defeito seguro para corrigir sem risco).

Validacao:
- `pytest -k "pipeline or train or predict or model_registry or auto_retrain or ai_inference" -q`: 116 passed, 25 skipped, 1584 deselected.

## Bloco 4 - Frontend / Core / MQL5

Frontend:
- `tsc --noEmit`: OK.
- `vitest run`: 100 passed (1110 tests).

Core (Rust/Tauri):
- `cargo --version`: cargo 1.98.1.
- `cargo test --locked` (core): FALHOU antes dos testes por lockfile desatualizado (`Cargo.lock` precisa atualizacao para --locked). Nenhuma alteracao feita no core/lockfile.

MQL5 (somente leitura):
- Comando: `python Tools/audit_project.py "MQL5\Experts\XAU_AI_PRO"`
- Resultado: **NOTA 6.0/10** (ERROS=23, AVISOS=0, INFO=6).
- Causa principal dos erros: includes nao resolvidos neste checkout (`Trade/Trade.mqh` da biblioteca padrao MT5 e `KCI\*.mqh`) e copia `Release/v1.2.0/EA/*` com os mesmos includes; alem de `C003` binario `.ex5` mais velho que fonte e `C002` `.ex5` sem `.mq5` ao lado.
- Importante: nao houve edicao de logica MQL5 neste ciclo (apenas leitura/auditoria). O `.ex5` de producao nao foi modificado.

## Nao feito / bloqueios

- APK 1.2.198 nao instalado (celular A05s desconectado) - pendente operacional.
- Gateway do PC ainda roda do checkout antigo (`Files\XAU_AI_PRO`); para valer correcoes backend no PC e preciso reiniciar pelo clone atualizado com o mesmo `.env` e `XAU_MODELOS_DIR`.
- `api_server.py` citado em auditorias externas nao existe neste clone (nome real: `backend/fastapi_gateway.py`; leitor de eventos: `app/event_reader.py`).
- Nao foram removidos `.ex5`/artefatos/Release nem alterado MQL5 para "forcar" nota 10; isso exigiria decisao separada por afetar producao/estrutura.

## Arquivos alterados por este ciclo

- `frontend/src/components/charts/PriceChart.tsx`
- `frontend/src/components/charts/PriceChart.deslocamento.test.tsx`
- `frontend/src/main.tsx`
- `app/components/banner.py`
- `app/components/button.py`
- `app/components/cards.py`
- `app/components/sidebar.py`
- `app/tabs/charts.py`
- `Python/data/data_pipeline.py`
- `Docs/AUDITORIA_FULL_10_10.md` (este relatorio)
