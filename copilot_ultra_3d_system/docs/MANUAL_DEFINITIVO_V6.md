# MANUAL DEFINITIVO E ARQUITETURA — COPILOT ULTRA 3D SYSTEM (V6.0 GLOBAL)

## 1. Visão Geral do Ecossistema Sincronizado
O **Copilot Ultra 3D System v6.0** integra quatro frentes operando em tempo real sem custo recorrente de APIs:

1. **Aplicativo Android Nativo (`android-mascot-app/`):** Mascote 3D/2.5D persistente, voz TTS com Lip-Sync, leitura de tela offline por árvore de acessibilidade + `SoMVisualTagger` (sem ML Kit), LLM embarcado (MediaPipe GenAI), memória vetorial 128D e governança térmica.
2. **Sistema de Progressão Difícil & Real (`MasterProgressionSystem.kt`):** Curva exponencial de **25 Níveis** (250 XP até 150.000 XP), **7 Conquistas Auditáveis**, **Títulos Equipáveis** e **5 Habilidades Funcionais** (máximo 3 equipadas simultaneamente).
3. **Nuvem & Command Center (`nuvem_mcp_hub/cloud_copilot_hub.py`):** Servidor FastAPI hospedado no Render.com (`https://copilot-ultra-3d-hub.onrender.com`) com painel interativo sem reload, persistência em disco, fuso horário de Brasília (GMT-3) e canais sociais multiusuário.
4. **Ponte MetaTrader 5 (`mt5-adapter-ea/CopilotLiveBridge.mq5`):** Envia execuções de ordens e alertas de mercado diretamente para a fila do mascote no celular.

## 2. Mapa de Endpoints Ativos no Hub Nuvem

| Método | Rota | Descrição |
|--------|------|-----------|
| `GET` | `/` | Command Center v5.0 (painel interativo ao vivo com botões de ação rápida e mural social) |
| `GET` | `/health` | Health-check com estado do hub (`ONLINE`) e contadores de dispositivos |
| `GET` | `/api/live-snapshot` | Snapshot JSON completo para auditoria e telemetria externa |
| `POST` | `/heartbeat` | Recebe telemetria real do celular a cada 10s e entrega comandos pendentes |
| `POST` | `/comando` | Enfileira comandos (`FALAR`, `ALERTA`, `MODO`, `RADAR`) |
| `GET` | `/mascote/fila` | Retorna snapshot real dos dispositivos e fila pendente |
| `POST` | `/social/enviar` | Envia mensagem/presente/emoji para outro piloto ou mural global |
| `GET` | `/social/feed/{usuario_id}` | Retorna pilotos online, inbox direto e mural global |

## 3. Módulos de Progressão e Comportamento

### 3.1 MasterProgressionSystem (25 Níveis)
- **Níveis 1–25** com curva exponencial: 250 XP (Nvl 1) → 150.000 XP (Nvl 25).
- **7 Conquistas Auditáveis:** Contagem real persistida em `copilot_master_progression_v6` (SharedPreferences).
- **5 Habilidades:** Ativáveis/desativáveis (máx. 3 ativas simultaneamente).
- **Títulos Equipáveis:** Desbloqueados por nível ou por conquistas; exibidos no mascote e enviados ao Hub.

### 3.2 AlwaysOnlineLiveEngine
- **Heartbeat a cada 10 segundos** para o endpoint `/heartbeat` do Hub.
- **Persistente** com WifiLock para impedir suspensão do Android em repouso.
- **Unique Device ID** gerado automaticamente por instalação (`PILOT-XXXX`), permitindo multiusuário no Hub.

### 3.3 SocialMultiverseBridge
- Envia mensagens, presentes de XP e emojis entre dispositivos conectados.
- Feed social com ID único, apelido, nível RPG, skin e modo atual.

### 3.4 RealProgressionEngine
- 10 níveis simplificados (legado); usado em paralelo ao MasterProgressionSystem.

## 4. Como Gerar e Distribuir Atualizações do APK

```powershell
# 1. Rodar testes unitários
cd android-mascot-app && .\gradlew.bat testReleaseUnitTest

# 2. Gerar APK Release
.\gradlew.bat assembleRelease

# 3. Instalar no aparelho físico
adb -s R9XY1016R6V install -r app\build\outputs\apk\release\app-release.apk

# 4. Validar 100% E2E
python scripts\validate_100_percent_e2e.py
```

## 5. Variáveis de Ambiente no Render.com

| Chave | Descrição | Obrigatória |
|-------|-----------|-------------|
| `COPILOT_TOKEN` | Token de segurança para `/comando` | Recomendado |
| `GEMINI_API_KEY` | Chave para Gemini fallback | Opcional |
| `GROQ_API_KEY` | Chave para Groq fallback | Opcional |
| `BINANCE_API_KEY` | Chave da API Binance | Opcional (sem ela = modo paper) |
| `BINANCE_API_SECRET` | Secret da API Binance | Opcional |

## 6. Estrutura de Arquivos de Telemetria

O Hub armazena estado em disco (`hub_persistent_state.json`) quando disponível, para resistir a reinicializações no plano gratuito.

## 7. Como Homologar o Sistema Completo

```powershell
python scripts\validate_100_percent_e2e.py
```

Resultados esperados:
- **T01** ADB conectado + PID vivo ✅
- **T02** `/health` retorna `ONLINE` ✅
- **T03** Telemetria real (dispositivos ativos no Hub) ✅
- **T04** Fila de comando `/comando` processada ✅
- **T05** Consumo do comando pelo Heartbeat do celular ✅
- **T06** Rede social multiusuário `/social/enviar` + `/social/feed` ✅
- **T07** Processo do mascote persistente ✅
- **T08** Screenshot do app salvo em `docs/homologacao_v6_final.png` ✅
