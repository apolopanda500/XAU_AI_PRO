# Arquitetura e Módulos (Copilot Ultra 3D System)

Documento consolidado da arquitetura, fluxos, módulos e expansões do ecossistema (Android + Hub + MT5 + Scripts/Docs), com foco em robustez, segurança e evolução sem limites artificiais.

## 1. Visão geral do ecossistema

```
[Usuário]
   ⇅ toque / voz ("Mascote") / UI
[App Android: mascote flutuante + RPG + automação segura]
   ⇅ HTTPS (token sincronizado)
[Hub Nuvem (FastAPI / MCP)]
   ⇅ fila/comandos protegidos
[MT5 Adapter EA] ⇄ [MetaTrader 5 / Corretora]
```

- **Android**: overlay/mascote, voz, modos, turnos, RPG (aparências/classes/habilidades/efeitos), radar/mapa, biblioteca de vozes, memória/missões, acessibilidade assistiva e segurança local.
- **Hub (nuvem)**: orquestração, saúde, endpoints de IA/mídia/MT5, autenticação por token.
- **MT5 EA**: execução controlada com travas locais (perda diária, posições, polling).
- **Scripts/Docs**: smoke/simulações e documentação operacional/técnica.

## 2. Arquitetura Android (camadas e responsabilidades)

### 2.1 Núcleo de experiência e controle
- `MainActivity`: UI principal (abas Núcleo/Arena/Mercado/Ajustes), gerenciador de modos, turno, status, painel de aparência/RPG, radar/mapa, biblioteca de vozes.
- `CopilotDesignSystem`: componentes visuais e identidade.
- `CopilotSettings`: preferências persistidas (voz, aparência, comportamento, energia, contadores, corpo/roupa, limites).
- `CopilotCoreState`: estado de modo/execução compartilhado.
- `ModosTrabalho`: modos **Livre, Tarefas, Trader, Integral** com semântica e permissões.
- `CicloTrabalho`: turno contínuo (sem limite por padrão), pausas de segurança (modo livre, mídia, app pessoal, bateria baixa, sistema pausado), logs/status.

### 2.2 Mascote flutuante, presença e interação
- `MascotOverlayService`: serviço foreground de overlay (janela flutuante), ciclo de vida, touch/drag, wake-word, aplicação de configurações, presença 24/7 assistida.
- `MascotInteractionController`: gestos/toques/arrasto, desbloqueios, minimização/restauração.
- `MascotPresenceController`: roaming/idle/dock e comportamento de presença.
- `MascotAvatarView` + `MascoteArte` + `TiposMascote`/`GeneroMascote`: renderização canvas da aparência (tipo, paleta, gênero, tamanho, expressões).
- `MascotVisualEngine`, `MascotPose`, `MascotExpressao`, `MascotSkeletalAnimator`, `MascotParticleView`, `MascotReactionHudView`, `MascotBubbleView`: animação, efeitos e feedback visual.
- `SecretUnlockController`: gestos secretos/modos especiais (conforme build/configuração).

### 2.3 RPG, aparências, progressão e inventário
- `MascotAppearanceCatalog` (**novo/expandido**): catálogo robusto de **20 aparências** (10 masculinas + 10 femininas) com arquétipo, raridade, elemento, tipo base, classe sugerida, nível mínimo e descrição; suporte a filtros.
- `MascotCorpos`, `MascotRoupas`, `MascotWardrobe`, `MascotRpgEngine`: corpos/trajes/classes/skins 3D-RPG e evolução.
- `MascotRpgCatalog` (**novo**): classes expandidas, **habilidades**, **efeitos visuais**, metadados e filtros.
- `MascotGamerProgression`: níveis/XP/stats/rank e desbloqueios.
- `MascotInventory`: itens, bônus e missões diárias relacionadas ao inventário.
- `MascotProgressSave` (**novo**): **save unificado** do perfil RPG (gênero, aparência, classe, skills/efeitos equipados, desbloqueios, descobertas de mapa, filtros de radar, favoritos de voz, timestamp).

### 2.4 Radar, mapa e mundo do mascote
- `MascotWorldSystem` (**novo**): **mapa completo** de zonas/mundos (núcleo, tarefas, mercado, social, aprendizado, voz, radar, sistema, extensível) + **radar em tempo real** com sinais derivados de eventos, missões, tarefas/ads, plano e estado de voz.
- `PlanoMissoes`, `MissionEngine`, `ScreenEventLog`: insumos de plano, metas e eventos para radar/progresso.

### 2.5 Voz, áudio e biblioteca de vozes IA
- `SmartAudioCopilotEngine`: TTS local (personas/pitch/rate), escuta/wake-word "Mascote", anti-eco e comportamento sem roubar áudio de mídia.
- `WakeCommandDispatcher`: despacho de comandos de voz por modo/contexto.
- `CustomVoiceLibrary` (**novo**): biblioteca de vozes **built-in + personalizadas/importadas/baixadas** (URL/arquivo local/provider), seleção ativa, tags, favoritos, fontes/sites de pesquisa.
- `VoiceDownloader` (robustecido): registro de metadados e suporte a importação/download (DownloadManager quando disponível) integrado ao catálogo local.
- `MascotVozes`, `PollinationsFree`, `PuterJsBridge`: vozes/endpoints gratuitos e integrações TTS/imagem/3D suportadas.

### 2.6 Memória, conhecimento e missões
- `LivingMemory`, `NeuralMemoryDatabase`, `MemoriaPorApp`, `BibliotecaConhecimento`: memória viva, histórico e conhecimento.
- `MissionEngine`, `PlanoMissoes`, `MascotInventory`: metas/missões (dia/semana/mês), progresso real e recompensas.
- `ScreenEventLog`: telemetria local de eventos para UI/radar.

### 2.7 Automação, acessibilidade e segurança operacional
- `CopilotAccessibilityService`, `AdSweeper`, `AutopilotEngine`, `Supervisor24h`, `AutoRevive`, `BootReceiver`, `RealTimeSelfHealing`: suporte a automação assistida, recuperação, continuidade e supervisão (respeitando limites de segurança).
- `CicloTrabalho`/`ModosTrabalho`: enforcement de contexto seguro (modo Livre sem ações autônomas na tela; pausas por mídia/app pessoal/bateria/sistema).

### 2.8 Energia e resiliência
- `AdaptiveBatteryGovernor`: economia automática/manual, resumo de energia e ajuste de custo visual.
- Notificações/foreground, otimizações de bateria e watchdogs conforme módulos existentes.

### 2.9 Mercado e integrações
- `MarketData`, `TechnicalAnalysis`, `BrokerVault`, `CryptoVault`, `DynamicEndpointManager`: dados/utilidades e conectividade (sem expor segredos na UI).

### 2.10 Busca e descoberta
- `GlobalSearchEngine` (robustecido): indexação em memória de aparências, classes, habilidades, efeitos, vozes, mapa, radar, missões e tópicos com busca/filtro.

## 3. Hub, MT5 e scripts

### 3.1 `nuvem_mcp_hub/`
- `cloud_copilot_hub.py`: FastAPI (health, neural/mídia, MT5 queue/status, etc.), autenticação por token, fallback de provedores.
- `multi_broker_router.py`, `quantum_hybrid_engine.py`, `puter_bridge.py`: roteamento e extensões.
- Testes/simulações em `nuvem_mcp_hub/tests/`.

### 3.2 `mt5-adapter-ea/`
- `AdaptadorCopilot.mq5`: polling da fila do hub, execução de comandos e travas locais (perda diária, posições simultâneas, polling).

### 3.3 `scripts/`
- `smoke.py`: valida `/health`, `/`, `/mt5/status` (inclui 401/403 como endpoint vivo/protegido).
- `bateria_simulacao.py`: invariantes de lógica (indicadores, risco, anúncios, modo livre, bateria/eco, turno, ociosidade).
- `scripts/README.md`: uso.

## 4. Fluxos críticos

- **Modo + Turno + Segurança**: seleção humana define foco; turno contínuo executa no contexto permitido; pausas automáticas protegem usuário, mídia e bateria.
- **Voz + Overlay**: wake-word "Mascote" (quando voz ativa e sem mídia) → despacho de comandos permitidos; sem fala automática intrusiva sobre mídia.
- **RPG + Save**: seleção de gênero/aparência/classe/habilidades/efeitos/voz → persistência em `CopilotSettings` + `MascotProgressSave` → aplicação visual/comportamental imediata.
- **Radar/Mapa**: `MascotWorldSystem` agrega zonas e sinais locais (eventos, missões, plano, tarefas/ads, voz) para visualização e priorização.
- **App ↔ Hub ↔ MT5**: token compartilhado, endpoints protegidos, sem rotação automática de segredos.

## 5. Segurança e permissões (Android)

- Sobreposição: `SYSTEM_ALERT_WINDOW` para mascote flutuante.
- Acessibilidade: `BIND_ACCESSIBILITY_SERVICE` para automação assistiva (quando habilitada).
- Foreground/microfone/notificações conforme recursos ativos.
- Otimização de bateria: recomendável exceção para operação contínua (respeitando escolha do usuário).
- Kill-switch/travas e princípios definidos em `SECURITY.md`.

## 6. Extensibilidade (sem limitar)

- Catálogos data-driven (`MascotAppearanceCatalog`, `MascotRpgCatalog`, `MascotWorldSystem`, `CustomVoiceLibrary`) permitem adicionar aparências, classes, skills, efeitos, zonas e vozes sem reescrever UI base.
- Save unificado (`MascotProgressSave`) preparado para evolução de perfil/inventário/mapa/radar.
- Integrações de voz: personas locais, endpoints gratuitos (Pollinations/Puter) e perfis personalizados por URL/arquivo local.