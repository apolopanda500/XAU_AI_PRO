# Comparação: copilot-ultra-3d-system × mascote-copilot

> Objetivo: identificar ideias/códigos do `mascote-copilot` (C:\Users\Micro\mascote-copilot) que podem ser **copiados/adaptados** para `copilot-ultra-3d-system` **sem substituir nem apagar** o que já existe.

## Visão geral

| Aspecto | copilot-ultra-3d-system (atual) | mascote-copilot (referência) |
|---|---|---|
| Arquitetura | Android (Kotlin/Canvas 2D) + Hub MCP (FastAPI) + MT5 EA (MQL5) | Android (Kotlin) + Robô PC (Python/ADB/OpenCV) |
| Visão | Árvore UI + Gemini/Groq multimodal via hub | Árvore UI (`uiautomator dump`) + MediaProjection → Gemini |
| Decisão | IA remota (hub) + núcleo quântico local | IA (Gemini) nota 0–10 + núcleo quântico local (colapso 1–2 ms) |
| Movimento | Canvas 2D arrastável, modo ultra persistente | Curva de Bézier, tremor, sway, mascote 3D voa e aponta braço |
| Anúncios | AdSweeper (detector multi-formato) | Detector multi-formato (texto/SDK/WebView), verificação pós-clique, X mentiroso bloqueado |
| Segurança | Kill-switch (vol- 3x, /emergency/kill) | Nunca toca ordem financeira, recusa loja/oferta/banco, esconde em ambientes sensíveis |
| Aprendizado | NeuralMemoryDatabase, RPG engine | Lições por app, XP/nível, Forja de heróis, validação em tempo real |
| Controle | Notificação FGS, chat, mini balão, relatório de turno | Notificação LIGADO/DESLIGADO, chat, mini balão, relatório de turno |
| PC/Cloud | Hub na nuvem (Render) | Robô PC via ADB (OpenCV templates, supervisor 24/7) |
| Trading | Adaptador MT5 (MQL5) | mt5_adapter (Python: rest_server, mcp_server, ai_brain, auto_operator, learning_loop, piloto_continuo) |

## Ideias a copiar (sem substituir)

1. **Curva de Bézier + tremor/sway no movimento** — `mascote-copilot` tem movimento vivo. Adaptar em `MascotOverlayService.kt` / `MascotVisualEngine.kt` como modo opcional.
2. **Verificação pós-clique e X mentiroso bloqueado** — reforçar `AdSweeper.kt` com memória de cliques errados por coordenada.
3. **Escudo financeiro explícito** — bloquear toques em contextos de ordem financeira/loja/banco (já parcial; formalizar lista de pacotes sensíveis).
4. **Forja de heróis / XP-nível validado** — estender `MascotGamerProgression.kt` com validação em tempo real (contador de aprendizados validados).
5. **mt5_adapter Python completo** — `mascote-copilot/mt5_adapter/` (rest_server, mcp_server, ai_brain, auto_operator, learning_loop, piloto_continuo) pode ser portado para `nuvem_mcp_hub/` como módulo opcional, mantendo o EA MQL5 atual.
6. **Supervisor 24/7 com watchdog desarmável** — padrão `robo_24h.py` (parar = desarma watchdog) para o FGS Android.
7. **Interruptor ON/OFF compartilhado celular↔PC** — flag no celular liga/desliga robô; aplicável ao hub.
8. **Memória de lições por app** — `aprendizado.py`/`memory.jsonl` → portar para `NeuralMemoryDatabase.kt`.

## Status de implantação

- [x] Fase 1: mt5_adapter Python copiado para `nuvem_mcp_hub/mt5_adapter_mc/`
- [x] Fase 2: método `moveToBezier` adicionado em `MascotVisualEngine.kt` (modo opcional)
- [x] Fase 3: AdSweeper reforçado — `ehAmbienteSensivel` + lista SENSIVEIS adicionados
- [x] Fase 4: progressão/XP validado — `addValidatedXp` adicionado (só concede com validação)
- [x] Fase 5: watchdog desarmável + interruptor compartilhado — flag `watchdogArmed` + `disarmWatchdog()`/`armWatchdog()` adicionados

## Plano de implantação (incremental, sem apagar)

- Fase 1: copiar `mt5_adapter/` Python para `nuvem_mcp_hub/mt5_adapter/` (novo diretório), adicionar testes.
- Fase 2: portar curvas de Bézier/tremor para `MascotVisualEngine` (flag `motionStyle`).
- Fase 3: reforçar AdSweeper (pós-clique + X mentiroso) e escudo financeiro.
- Fase 4: evoluir progressão (XP validado) e memória por app.
- Fase 5: watchdog desarmável no FGS + interruptor compartilhado.

## Regras

- Nunca sobrescrever arquivos existentes do `copilot-ultra-3d-system`.
- Copiar para novos arquivos/pastas com sufixo `_mc` quando necessário.
- Manter CI verde após cada fase.

## Próximos passos sugeridos

1. Revisar `mascote-copilot/mt5_adapter/` e escolher módulos a portar.
2. Criar branch `feat/import-mascote-copilot` e aplicar Fase 1.
3. Rodar `scripts/smoke.py` e testes após cada mudança.
