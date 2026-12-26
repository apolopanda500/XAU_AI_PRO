# Mapa de Caminhos (Copilot Ultra 3D System)

Mapa prático da árvore do projeto, responsabilidades por diretório e arquivos-chave.

> Árvore completa (excluindo `.git`, `.gradle`, `build`, `.venv`, `__pycache__`): ver `docs/PROJECT_TREE_FULL.txt`.

## 1. Raiz do repositório

| Caminho | Responsabilidade |
|---|---|
| `README.md` | Visão geral, uso rápido, validação e links |
| `SECURITY.md` | Política de segurança, kill-switch e boas práticas |
| `CHECKLIST_VALIDACAO.md` | Checklist de validação operacional |
| `AUTHOR_COPYRIGHT.md` | Autoria e propriedade intelectual |
| `render.yaml` | Configuração de deploy (hub/nuvem, conforme ambiente) |
| `.github/workflows/` | CI/CD (build Android, keepalive, etc.) |
| `docs/` | Documentação técnica e operacional |
| `scripts/` | Smoke tests e simulações de invariantes |
| `nuvem_mcp_hub/` | Hub FastAPI/MCP, roteadores e integrações |
| `mt5-adapter-ea/` | Expert Advisor MQL5 (adaptador MT5) |
| `android-mascot-app/` | Aplicativo Android (mascote, RPG, automação, UI) |

## 2. Documentação (`docs/`)

| Arquivo | Conteúdo |
|---|---|
| `ARQUITETURA_E_MODULOS.md` | Arquitetura ponta-a-ponta, módulos e fluxos |
| `MAPA_DE_CAMINHOS.md` | Mapa de diretórios e arquivos-chave (este arquivo) |
| `GUIA_DE_PERSONALIZACAO.md` | Como personalizar aparências, classes, habilidades, efeitos, vozes e modos |
| `MODOS_E_USO.md` | Guia de uso humano (modos, turno, voz, energia) |
| `PROJECT_TREE_FULL.txt` | Árvore completa de arquivos do projeto (gerada) |

## 3. Scripts (`scripts/`)

| Arquivo | Função |
|---|---|
| `smoke.py` | Smoke test do hub (`/health`, `/`, `/mt5/status`) com saída JSON |
| `bateria_simulacao.py` | Simulação de regras/invariantes locais (energia, anúncios, modos, turno, risco, etc.) |
| `README.md` | Instruções de execução dos scripts |

## 4. Hub na nuvem (`nuvem_mcp_hub/`)

| Caminho | Função |
|---|---|
| `cloud_copilot_hub.py` | API principal (FastAPI), endpoints, auth e orquestração |
| `multi_broker_router.py` | Roteamento multi-broker |
| `quantum_hybrid_engine.py` | Módulo de engine/híbrido (conforme integração) |
| `puter_bridge.py` | Ponte/integração Puter |
| `requirements.txt`, `requirements-heavy.txt` | Dependências |
| `Dockerfile` | Containerização |
| `mt5_adapter_mc/` | Componentes auxiliares/adaptadores e runtime (REST/MCP/piloto) |
| `tests/` | Baterias e suítes de teste do hub |

## 5. Adaptador MT5 (`mt5-adapter-ea/`)

| Caminho | Função |
|---|---|
| `AdaptadorCopilot.mq5` | EA que consome fila do hub e executa com travas de segurança |
| `README.md` | Configuração (WebRequest, token, inputs) e fluxo |

## 6. App Android (`android-mascot-app/`)

### 6.1 Build e configuração
| Caminho | Função |
|---|---|
| `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties` | Build/config Gradle |
| `app/build.gradle.kts` | Config do módulo app (SDK, versão, dependências) |
| `app/src/main/AndroidManifest.xml` | Manifest, permissões e componentes |
| `app/src/main/res/` | Recursos (layouts, drawables, strings, xml de serviços/acessibilidade) |

### 6.2 Código-fonte principal (`app/src/main/java/com/seuprojeto/copilot/`)

#### Núcleo/UI/estado
- `MainActivity.kt`: UI, abas, gerenciador de modos, turno, cards de aparência/RPG/radar/mapa/vozes
- `CopilotDesignSystem.kt`, `CopilotCoreState.kt`, `CopilotSettings.kt`, `ModosTrabalho.kt`, `CicloTrabalho.kt`

#### Overlay/mascote/interação
- `MascotOverlayService.kt`, `MascotInteractionController.kt`, `MascotPresenceController.kt`
- `MascotAvatarView.kt`, `MascotVisualEngine.kt`, `MascotPose.kt`, `MascotExpressao.kt`, `MascotSkeletalAnimator.kt`
- `MascotParticleView.kt`, `MascotReactionHudView.kt`, `MascotBubbleView.kt`, `MascotPreviewView.kt`
- `MascoteArte.java`, `TiposMascote.java`, `GeneroMascote.java`, `MascotBrain.kt`

#### RPG/aparências/progressão/save
- `MascotAppearanceCatalog.kt`: 10 aparências por gênero + metadados/filtros
- `MascotRpgCatalog.kt`: classes, habilidades, efeitos
- `MascotRpgEngine.kt`, `MascotGamerProgression.kt`, `MascotInventory.kt`, `MascotWardrobe.kt`
- `MascotCorpos.kt`, `MascotRoupas.kt`, `MascotProgressSave.kt` (save unificado)

#### Radar/mapa/mundo
- `MascotWorldSystem.kt`: zonas do mapa e radar em tempo real
- `PlanoMissoes.kt`, `MissionEngine.kt`, `ScreenEventLog.kt`

#### Voz/áudio/IA de voz
- `SmartAudioCopilotEngine.kt`, `WakeCommandDispatcher.kt`, `DjController.kt`
- `CustomVoiceLibrary.kt`: biblioteca built-in + personalizadas (URL/arquivo/local/provider)
- `VoiceDownloader.kt`: registro/download de vozes (quando disponível)
- `MascotVozes.kt`, `CopilotVozes.kt` (se presente), `PollinationsFree.kt`, `PuterJsBridge.kt`

#### Memória/missões/conhecimento
- `LivingMemory.kt`, `NeuralMemoryDatabase.kt`, `MemoriaPorApp.kt`, `BibliotecaConhecimento.kt`
- `MissionEngine.kt`, `PlanoMissoes.kt`, `WatchToEarnEngine.kt`

#### Automação/continuidade/segurança
- `CopilotAccessibilityService.kt`, `AdSweeper.kt`, `AutopilotEngine.kt`, `Supervisor24h.kt`
- `AutoRevive.kt`, `BootReceiver.kt`, `RealTimeSelfHealing.kt`, `SoMVisualTagger.kt`
- `SecretUnlockController.kt`, `CryptoVault.kt`, `AccountManager.kt`, `SessaoManager.kt`, `BrokerVault.kt`

#### Mercado/dados/integrações
- `MarketData.kt`, `TechnicalAnalysis.kt`, `DynamicEndpointManager.kt`, `ConfiguracaoApps.kt`, `ClimaTempo.kt`, `Anuncios.kt`

#### Busca e utilitários
- `GlobalSearchEngine.kt` (indexação/busca em catálogos e sinais)
- `ComportamentoMascote.kt`, `HumanIdleWatcher.kt`, `CicloVida.kt`

#### Telas/atividades adicionais
- `LoginActivity.kt`, `OnboardingWizardActivity.kt`, `DashboardActivity.kt`, `HistoryActivity.kt`

## 7. Onde alterar o quê (atalhos)

- **Aparências (10 por gênero), raridade/elementos/filtros**: `MascotAppearanceCatalog.kt`, `MainActivity.kt` (`buildAparenciaClassesCard`)
- **Classes/habilidades/efeitos**: `MascotRpgCatalog.kt`, `MascotProgressSave.kt`, `MainActivity.kt`
- **Radar/mapa/zonas**: `MascotWorldSystem.kt`, `MainActivity.kt` (`buildRadarMapCard`)
- **Vozes e fontes IA/downloads**: `CustomVoiceLibrary.kt`, `VoiceDownloader.kt`, `SmartAudioCopilotEngine.kt`, `PollinationsFree.kt`, `PuterJsBridge.kt`
- **Modos/turno/segurança**: `ModosTrabalho.kt`, `CicloTrabalho.kt`, `WakeCommandDispatcher.kt`
- **Persistência geral**: `CopilotSettings.kt`, `MascotProgressSave.kt`, `MascotGamerProgression.kt`