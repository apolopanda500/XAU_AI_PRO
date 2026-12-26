# 🌳 Árvore Completa do Projeto — Copilot Ultra 3D System

> Gerada automaticamente a partir do código-fonte (cada arquivo com seu objetivo).
> Para entender o "porquê" das camadas, veja `docs/ARQUITETURA_CAMADAS.md`.

## Como ler
- Cada arquivo lista: pacote/módulo · objetivo (do cabeçalho) · tipos principais.
- Ordem por pasta, igual ao disco.


## 📱 Aplicativo Android (Kotlin + Java)

_166 arquivos_


### `android-mascot-app/./`
- `build.gradle.kts` (0 KB) — (sem cabeçalho) [~5 linhas]
- `settings.gradle.kts` (0 KB) — (sem cabeçalho) [~15 linhas]

### `android-mascot-app/app/`
- `build.gradle.kts` (5 KB) — (sem cabeçalho) [~116 linhas]

### `android-mascot-app/app/src/main/`
- `AndroidManifest.xml` (6 KB) — (sem cabeçalho) [~128 linhas]

### `android-mascot-app/app/src/main/res/drawable/`
- `ic_copilot_mascot_robot.xml` (2 KB) — (sem cabeçalho) [~22 linhas]
- `ic_copilot_seal_robot.xml` (4 KB) — (sem cabeçalho) [~65 linhas]
- `ic_launcher_custom.xml` (3 KB) — (sem cabeçalho) [~96 linhas]

### `android-mascot-app/app/src/main/res/xml/`
- `accessibility_service_config.xml` (0 KB) — (sem cabeçalho) [~9 linhas]
- `network_security_config.xml` (1 KB) — (sem cabeçalho) [~13 linhas]

### `android-mascot-app/app/src/androidTest/java/com/seuprojeto/copilot/`
- `MainActivitySmokeTest.kt` (4 KB) — `com.seuprojeto.copilot` — Smoke test instrumentado — regressao do crash historico da Arena — tipos: MainActivitySmokeTest [~95 linhas]

### `android-mascot-app/app/src/main/java/com/seuprojeto/copilot/`
- `AccountManager.kt` (4 KB) — PROJETO: Copilot Ultra 3D System (Conta do app - segurança padrão) — tipos: AccountManager [~82 linhas]
- `AdSweeper.kt` (16 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System — tipos: AdSweeper [~348 linhas]
- `AdaptiveBatteryGovernor.kt` (5 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System (Battery Governor & Modo Economia) — tipos: AdaptiveBatteryGovernor [~143 linhas]
- `Anuncios.kt` (9 KB) — PROJETO: Copilot Ultra 3D System (Inteligência de anúncios) — tipos: Anuncios [~203 linhas]
- `AutoRevive.kt` (3 KB) — PROJETO: Copilot Ultra 3D System (Auto-reviver 24/7) — tipos: AutoRevive, ReviveReceiver [~99 linhas]
- `AutopilotEngine.kt` (3 KB) — PROJETO: Copilot Ultra 3D System (Autopilot 24/7) — tipos: AutopilotEngine [~73 linhas]
- `BibliotecaConhecimento.kt` (21 KB) — PROJETO: Copilot Ultra 3D System (Biblioteca de Conhecimento) — tipos: BibliotecaConhecimento [~131 linhas]
- `BootReceiver.kt` (1 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System — tipos: BootReceiver [~24 linhas]
- `BrokerVault.kt` (8 KB) — PROJETO: Copilot Ultra 3D System (Cofre de corretoras - 100% no celular) — tipos: BrokerVault [~166 linhas]
- `CicloTrabalho.kt` (15 KB) — PROJETO: Copilot Ultra 3D System (Ciclo de trabalho autônomo) — tipos: CicloTrabalho [~344 linhas]
- `CicloVida.kt` (3 KB) — PROJETO: Copilot Ultra 3D System — tipos: CicloVida [~78 linhas]
- `ClimaTempo.kt` (3 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System — tipos: ClimaTempo [~77 linhas]
- `ComportamentoMascote.kt` (2 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System — tipos: EstadoMascote, ComportamentoMascote [~42 linhas]
- `ConfiguracaoApps.kt` (3 KB) — PROJETO: Copilot Ultra 3D System — tipos: ConfiguracaoApps [~64 linhas]
- `CopilotAccessibilityService.kt` (25 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System — tipos: CopilotAccessibilityService [~507 linhas]
- `CopilotCoreState.kt` (1 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System — tipos: CopilotMode, CopilotCoreState [~43 linhas]
- `CopilotDesignSystem.kt` (16 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System (Design System Unificado 2026/2027) — tipos: CopilotDesignSystem [~398 linhas]
- `CopilotInteligencia.kt` (2 KB) — PROJETO: Copilot Ultra 3D System (Camada de Inteligência do ciclo) — tipos: CopilotInteligencia [~59 linhas]
- `CopilotInteractionGuard.kt` (2 KB) — PROJETO: Copilot Ultra 3D System — tipos: CopilotInteractionGuard [~42 linhas]
- `CopilotSettings.kt` (13 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System — tipos: VoicePersona, MascotSize, CopilotSettings [~309 linhas]
- `CryptoVault.kt` (3 KB) — PROJETO: Copilot Ultra 3D System (Cofre criptográfico - Android Keystore) — tipos: CryptoVault [~72 linhas]
- `CustomVoiceLibrary.kt` (6 KB) — `com.seuprojeto.copilot` — Biblioteca de vozes (built-in + personalizadas/baixadas/importadas). — tipos: VoiceSourceType, CustomVoiceProfile, CustomVoiceLibrary [~132 linhas]
- `DashboardActivity.kt` (1 KB) — `com.seuprojeto.copilot` — tipos: DashboardActivity [~23 linhas]
- `DjController.kt` (5 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System (Controle de MP3 / DJ / Mídia por voz) — tipos: DjController [~127 linhas]
- `DynamicEndpointManager.kt` (4 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System — tipos: DynamicEndpointManager [~99 linhas]
- `GeneroMascote.java` (1 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System [~39 linhas]
- `GlobalSearchEngine.kt` (8 KB) — `com.seuprojeto.copilot` — Motor de busca global (indexação leve em memória). — tipos: SearchResult, TipoItem, SearchItem, GlobalSearchEngine [~182 linhas]
- `HistoryActivity.kt` (1 KB) — `com.seuprojeto.copilot` — tipos: HistoryActivity [~19 linhas]
- `HumanIdleWatcher.kt` (3 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System — tipos: HumanIdleWatcher [~82 linhas]
- `LivingMemory.kt` (4 KB) — PROJETO: Copilot Ultra 3D System (Memória viva real) — tipos: LivingMemory [~87 linhas]
- `LocalVoicePlayer.kt` (3 KB) — `com.seuprojeto.copilot` — Player local para vozes personalizadas/baixadas (arquivos). — tipos: LocalVoicePlayer [~101 linhas]
- `LoginActivity.kt` (14 KB) — PROJETO: Copilot Ultra 3D System (Tela inicial - login e criação de conta) — tipos: LoginActivity [~328 linhas]
- `MainActivity.kt` (139 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System (Dashboard AAA 2026/2027 - 4 Abas) — tipos: MainActivity [~2596 linhas]
- `MarketData.kt` (30 KB) — PROJETO: Copilot Ultra 3D System (Cotações REAIS de mercado) — tipos: MarketData [~585 linhas]
- `MascotAppearanceCatalog.kt` (6 KB) — `com.seuprojeto.copilot` — Catálogo expandido de aparências/skins do mascote flutuante. — tipos: Rarity, ElementTag, MascotAppearance, MascotAppearanceCatalog [~77 linhas]
- `MascotAvatarView.kt` (27 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System — tipos: MascotAvatarView [~649 linhas]
- `MascotBrain.kt` (11 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System (Cerebra Local) — tipos: MascotBrain [~260 linhas]
- `MascotBubbleView.kt` (3 KB) — PROJETO: Copilot Ultra 3D System (Pensamentos e falas flutuantes) — tipos: MascotBubbleView [~78 linhas]
- `MascotCorpos.kt` (4 KB) — PROJETO: Copilot Ultra 3D System (Corpos e Variantes do Mascote) — tipos: MascotCorpo, MascotCorpos [~78 linhas]
- `MascotExpressao.kt` (1 KB) — PROJETO: Copilot Ultra 3D System (Expressão facial em tempo real) — tipos: MascotExpressao [~25 linhas]
- `MascotGamerProgression.kt` (5 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System (RPG Levels, Skills & Trader Academy) — tipos: MascotStats, MascotGamerProgression [~148 linhas]
- `MascotInteractionController.kt` (8 KB) — `com.seuprojeto.copilot` — 2 toques: abre microfone manual (push-to-talk). — tipos: MascotInteractionController [~190 linhas]
- `MascotInventory.kt` (7 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System (Inventário RPG + Missões Diárias) — tipos: InventarioItem, MissaoDiaria, MascotInventory [~165 linhas]
- `MascotOverlayService.kt` (77 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System — tipos: MascotOverlayService [~1642 linhas]
- `MascotParticleView.kt` (4 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System — tipos: MascotParticleView [~123 linhas]
- `MascotPose.kt` (1 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System — tipos: MascotPose [~41 linhas]
- `MascotPresenceController.kt` (6 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System — tipos: PresenceState, MascotPresenceController [~169 linhas]
- `MascotPreviewView.kt` (2 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System (Pré-visualização de trajes) — tipos: MascotPreviewView [~73 linhas]
- `MascotProgressSave.kt` (7 KB) — `com.seuprojeto.copilot` — Persistência completa/robusta do perfil RPG do mascote (save unificado). — tipos: MascotProfileState, MascotProgressSave [~153 linhas]
- `MascotReactionHudView.kt` (3 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System — tipos: MascotReactionHudView [~105 linhas]
- `MascotRoupas.kt` (3 KB) — PROJETO: Copilot Ultra 3D System (Roupas e Guarda-roupa do Mascote) — tipos: MascotRoupa, MascotRoupas [~57 linhas]
- `MascotRpgCatalog.kt` (5 KB) — `com.seuprojeto.copilot` — Catálogo RPG expandido: classes, habilidades, efeitos e filtros. — tipos: RpgClassDef, RpgSkillDef, RpgEffectDef, RpgFilterState [~83 linhas]
- `MascotRpgEngine.kt` (9 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System (RPG Character & Wardrobe Engine) — tipos: MascotGender, SkinTier, RpgMascotSkin, MascotRpgEngine [~176 linhas]
- `MascotSkeletalAnimator.kt` (4 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System — tipos: MascotSkeletalAnimator [~98 linhas]
- `MascotVisualEngine.kt` (15 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System — tipos: MascotVisualEngine [~351 linhas]
- `MascotVozes.kt` (5 KB) — PROJETO: Copilot Ultra 3D System (Vozes IA Gratuitas do Mascote) — tipos: ProvedorVozGratis, MascotVozes [~115 linhas]
- `MascotWardrobe.kt` (2 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System (Guarda-roupa / Classes RPG) — tipos: MascotClass, MascotWardrobe [~33 linhas]
- `MascotWorldSystem.kt` (7 KB) — `com.seuprojeto.copilot` — Sistema de Radar e Mapa (mundos/zonas) para o mascote flutuante. — tipos: MapZone, RadarPing, MascotWorldSystem [~156 linhas]
- `MascoteArte.java` (35 KB) — `com.seuprojeto.copilot` — ARTE DO MASCOTE (desenho do personagem no Canvas). [~796 linhas]
- `MemoriaPorApp.kt` (3 KB) — PROJETO: Copilot Ultra 3D System — tipos: MemoriaPorApp [~69 linhas]
- `MiniChartView.kt` (47 KB) — PROJETO: Copilot Ultra 3D System (Gráfico de CANDLES operacional - OHLC real) — tipos: MiniChartView [~1004 linhas]
- `MiniRadarHudRenderer.kt` (4 KB) — `com.seuprojeto.copilot` — HUD de mini-radar desenhado no canvas do mascote (overlay). — tipos: MiniRadarHudRenderer [~109 linhas]
- `MissionEngine.kt` (11 KB) — PROJETO: Copilot Ultra 3D System (Missões diárias, semanais e mensais) — tipos: MissionPeriodo, Missao, MissionEngine [~276 linhas]
- `ModosTrabalho.kt` (7 KB) — PROJETO: Copilot Ultra 3D System — tipos: ModoTrabalho, ModosTrabalho [~161 linhas]
- `NeuralMemoryDatabase.kt` (3 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System — tipos: NeuralMemoryDatabase [~92 linhas]
- `NextGenSilhouetteRenderer.kt` (40 KB) — PROJETO: Copilot Ultra 3D System - NextGenSilhouetteRenderer (v2.0) — tipos: NextGenSilhouetteRenderer [~938 linhas]
- `OnboardingWizardActivity.kt` (26 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System (Onboarding Humano & Wizard de Permissoes) — tipos: OnboardingWizardActivity [~680 linhas]
- `PlanoMissoes.kt` (6 KB) — PROJETO: Copilot Ultra 3D System (Mini-plano ao vivo de missões) — tipos: PlanoMissoes [~143 linhas]
- `PollinationsFree.kt` (2 KB) — PROJETO: Copilot Ultra 3D System — tipos: PollinationsFree [~47 linhas]
- `ProgressBackupManager.kt` (6 KB) — `com.seuprojeto.copilot` — Exporta/importa MascotProgressSave criptografado via CryptoVault, — tipos: BackupImportResult, ProgressBackupManager [~137 linhas]
- `PuterJsBridge.kt` (4 KB) — PROJETO: Copilot Ultra 3D System (Puter.js Bridge para Android) — tipos: PuterJsBridge [~138 linhas]
- `RealTimeSelfHealing.kt` (3 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System (Auto-Cura & Telemetria em Tempo Real) — tipos: RealTimeSelfHealing [~79 linhas]
- `ScreenEventLog.kt` (2 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System (Log de eventos da tela em tempo real) — tipos: ScreenEventLog [~44 linhas]
- `SecretUnlockController.kt` (5 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System — tipos: SecretUnlockController [~132 linhas]
- `SessaoManager.kt` (9 KB) — PROJETO: Copilot Ultra 3D System (Camada de login local + nuvem) — tipos: SessaoManager [~213 linhas]
- `SmartAudioCopilotEngine.kt` (21 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System — tipos: SmartAudioCopilotEngine [~459 linhas]
- `SmoothMascotMotionController.kt` (12 KB) — `com.seuprojeto.copilot` — Controlador de posição do mascote: movimento 100% GPU via translationX/Y, — tipos: SmoothMascotMotionController [~273 linhas]
- `SoMVisualTagger.kt` (3 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System (Set-of-Mark Visual Grounding 2026) — tipos: SoMVisualTagger [~92 linhas]
- `StableScrollView.kt` (2 KB) — PROJETO: Copilot Ultra 3D System — tipos: StableScrollView [~40 linhas]
- `Supervisor24h.kt` (2 KB) — PROJETO: Copilot Ultra 3D System — tipos: Supervisor24h [~60 linhas]
- `TarefasAutomaticas.kt` (6 KB) — PROJETO: Copilot Ultra 3D System (Primeiras tarefas reais) — tipos: TarefasAutomaticas [~127 linhas]
- `TechnicalAnalysis.kt` (11 KB) — PROJETO: Copilot Ultra 3D System (Motor de análise técnica REAL) — tipos: TechnicalAnalysis [~228 linhas]
- `TiposMascote.java` (1 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System [~46 linhas]
- `VoiceCommandCatalog.kt` (18 KB) — `com.seuprojeto.copilot` — VoiceCommandCatalog — tipos: VoiceCommandCatalog [~274 linhas]
- `VoiceDownloader.kt` (6 KB) — `com.seuprojeto.copilot` — Gerenciador de vozes baixadas/importadas (registro local e metadados). — tipos: StatusDownload, BaixadoVoceMetadata, VoiceDownloader, VoiceDownloaderInstance [~136 linhas]
- `WakeCommandDispatcher.kt` (62 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System — tipos: WakeCommandDispatcher [~1061 linhas]
- `WatchToEarnEngine.kt` (10 KB) — `com.seuprojeto.copilot` — PROJETO: Copilot Ultra 3D System (WatchToEarn + Metas + Energia) — tipos: WatchToEarnEngine [~247 linhas]

### `android-mascot-app/app/src/main/java/com/seuprojeto/copilot/configuracoes/`
- `AutoBootstrapConfig.kt` (2 KB) — `com.seuprojeto.copilot.configuracoes` — tipos: AutoBootstrapConfig [~40 linhas]
- `GlobalLocalizationEngine.kt` (2 KB) — `com.seuprojeto.copilot.configuracoes` — PROJETO: Copilot Ultra 3D System - GlobalLocalizationEngine — tipos: GlobalLocalizationEngine [~60 linhas]

### `android-mascot-app/app/src/main/java/com/seuprojeto/copilot/automation/engine/`
- `AlwaysOnlineLiveEngine.kt` (8 KB) — PROJETO: Copilot Ultra 3D System - AlwaysOnlineLiveEngine — tipos: LiveCloudStatus, AlwaysOnlineLiveEngine [~193 linhas]
- `ApexMultiAgentOrchestrator.kt` (6 KB) — `com.seuprojeto.copilot.automation.engine` — tipos: ApexMultiAgentOrchestrator [~130 linhas]
- `AutoAppModeMatcher.kt` (6 KB) — `com.seuprojeto.copilot.automation.engine` — Detector Automático de Apps por Modo — zero configuração manual. — tipos: AutoAppModeMatcher [~131 linhas]
- `AutonomousSoulAndStorageGuard.kt` (7 KB) — `com.seuprojeto.copilot.automation.engine` — tipos: HumorCausalMascote, AutonomousSoulAndStorageGuard [~131 linhas]
- `BackgroundLivingAndXpEngine.kt` (5 KB) — `com.seuprojeto.copilot.automation.engine` — tipos: BackgroundLivingAndXpEngine [~104 linhas]
- `BrazilianTemporalChronosEngine.kt` (7 KB) — `com.seuprojeto.copilot.automation.engine` — tipos: SnapshotTemporalBrasil, BrazilianTemporalChronosEngine [~147 linhas]
- `CopilotIdeProFeatures.kt` (5 KB) — `com.seuprojeto.copilot.automation.engine` — tipos: CopilotIdeProFeatures [~107 linhas]
- `CopilotMasterStopController.kt` (3 KB) — `com.seuprojeto.copilot.automation.engine` — tipos: CopilotMasterStopController [~58 linhas]
- `CopilotProAgentCore.kt` (33 KB) — `com.seuprojeto.copilot.automation.engine` — tipos: CopilotProAgentCore [~610 linhas]
- `DailyAutoUpdaterAndHardwareMonitor.kt` (8 KB) — `com.seuprojeto.copilot.automation.engine` — tipos: TemaTerminalIde, DailyAutoUpdaterAndHardwareMonitor [~172 linhas]
- `DocumentEditorEngine.kt` (2 KB) — `com.seuprojeto.copilot.automation.engine` — tipos: DocumentEditorEngine [~45 linhas]
- `FreeModels2026Router.kt` (8 KB) — `com.seuprojeto.copilot.automation.engine` — tipos: StatusContextoAgente, FreeModels2026Router [~195 linhas]
- `FullBody3DController.kt` (4 KB) — PROJETO: Copilot Ultra 3D System - FullBody3DController (v3.0) — tipos: FullBodyPoseState, FullBody3DController [~88 linhas]
- `GamePlayAndLearnEngine.kt` (7 KB) — `com.seuprojeto.copilot.automation.engine` — Motor de Visão & Execução Gamer. — tipos: GamePlayAndLearnEngine [~173 linhas]
- `GitHubApiDirectEngine.kt` (3 KB) — `com.seuprojeto.copilot.automation.engine` — tipos: GitHubApiDirectEngine [~75 linhas]
- `GitHubCopilotInlineEngine.kt` (3 KB) — `com.seuprojeto.copilot.automation.engine` — tipos: GitHubCopilotInlineEngine [~68 linhas]
- `LiveMascotAutonomyLoop.kt` (4 KB) — `com.seuprojeto.copilot.automation.engine` — PROJETO: Copilot Ultra 3D System (Autonomia Viva do Mascote) — tipos: LiveMascotAutonomyLoop [~93 linhas]
- `LivingCompanionCycle.kt` (7 KB) — `com.seuprojeto.copilot.automation.engine` — Motor de Ciclo Vital 24h do mascote (horario de Brasilia): — tipos: EstadoVitalMascote, LivingCompanionCycle [~176 linhas]
- `LivingEcosystem247Daemon.kt` (5 KB) — `com.seuprojeto.copilot.automation.engine` — tipos: LivingEcosystem247Daemon [~102 linhas]
- `LocalOfflineLlmRunner.kt` (5 KB) — PROJETO: Copilot Ultra 3D System - LocalOfflineLlmRunner (v3.0) — tipos: LocalOfflineLlmRunner [~117 linhas]
- `MascotTerminalCommander.kt` (14 KB) — `com.seuprojeto.copilot.automation.engine` — MascotTerminalCommander — tipos: MascotTerminalCommander [~344 linhas]
- `MultimodalStudioCreatorEngine.kt` (13 KB) — `com.seuprojeto.copilot.automation.engine` — tipos: MultimodalStudioCreatorEngine [~297 linhas]
- `NotificationAndBatteryOptimizer.kt` (8 KB) — `com.seuprojeto.copilot.automation.engine` — tipos: NotificationAndBatteryOptimizer [~167 linhas]
- `PolyglotBigProjectEngine.kt` (6 KB) — `com.seuprojeto.copilot.automation.engine` — tipos: PerfilLinguagem, PolyglotBigProjectEngine [~109 linhas]
- `QuantumCoreV4Integration.kt` (2 KB) — `com.seuprojeto.copilot.automation.engine` — Stub compilável de integração v4.0. — tipos: V4State, PowerProfile, QuantumCoreV4Integration [~54 linhas]
- `RealActionAndThoughtEngine.kt` (12 KB) — `com.seuprojeto.copilot.automation.engine` — Motor de Pensamentos & Ações Reais (Anti-Repetição): — tipos: RealActionAndThoughtEngine [~264 linhas]
- `ScreenActionAgent.kt` (1 KB) — `com.seuprojeto.copilot.automation.engine` — Agente Autonomo de Fluxo em Tela (Screen-Action Loop). — tipos: ScreenActionAgent [~37 linhas]
- `ScreenAutomationEngine.kt` (2 KB) — `com.seuprojeto.copilot.automation.engine` — tipos: ScreenAutomationEngine [~63 linhas]
- `SmartConnectivityBrain.kt` (5 KB) — `com.seuprojeto.copilot.automation.engine` — Detector real de internet viva + IA online prioritária. — tipos: SmartConnectivityBrain [~110 linhas]
- `SmartWorkModesEngine.kt` (12 KB) — `com.seuprojeto.copilot.automation.engine` — Motor dos Modos de Trabalho Automáticos (1 toque = ativa tudo): — tipos: ModoTrabalhoUltra, SmartWorkModesEngine [~322 linhas]
- `SystemAppAndAlarmController.kt` (4 KB) — `com.seuprojeto.copilot.automation.engine` — tipos: SystemAppAndAlarmController [~76 linhas]
- `UnifiedEcosystemRouter.kt` (4 KB) — `com.seuprojeto.copilot.automation.engine` — PROJETO: Copilot Ultra 3D System - UnifiedEcosystemRouter — tipos: UnifiedEcosystemRouter [~109 linhas]
- `UniversalAndroidAppPilot.kt` (9 KB) — `com.seuprojeto.copilot.automation.engine` — tipos: UniversalAndroidAppPilot [~172 linhas]
- `V7HyperModules.kt` (6 KB) — `com.seuprojeto.copilot.automation.engine` — Módulos da Geracao v7.0 (Global Network & MT5 Shield): — tipos: V7HyperModules [~150 linhas]

### `android-mascot-app/app/src/main/java/com/seuprojeto/copilot/data/memory/`
- `CentralEventHub.kt` (2 KB) — `com.seuprojeto.copilot.data.memory` — Central unica de logs, mensagens e avisos de todo o app. — tipos: CategoriaEvento, EventoCentralizado, CentralEventHub [~71 linhas]
- `CloudProgressSyncEngine.kt` (10 KB) — `com.seuprojeto.copilot.data.memory` — tipos: CloudProgressSyncEngine [~207 linhas]
- `HumanMirroringEngine.kt` (3 KB) — `com.seuprojeto.copilot.data.memory` — PROJETO: Copilot Ultra 3D System (Espelhamento Comportamental Humano) — tipos: HumanMirroringEngine [~79 linhas]
- `MultiUserVaultAndProfileManager.kt` (2 KB) — `com.seuprojeto.copilot.data.memory` — tipos: MultiUserVaultAndProfileManager [~48 linhas]
- `SafeReadingGuard.kt` (4 KB) — `com.seuprojeto.copilot.data.memory` — Blindagem única contra erros de leitura: — tipos: SafeReadingGuard [~111 linhas]

### `android-mascot-app/app/src/main/java/com/seuprojeto/copilot/domain/rpg/`
- `MascotLifeCycle.kt` (4 KB) — `com.seuprojeto.copilot.domain.rpg` — Fases da vida do mascote — começo, meio e fim, com renascimento. — tipos: FaseVida, CicloVida, MascotLifeCycle [~142 linhas]
- `MasterProgressionSystem.kt` (12 KB) — PROJETO: Copilot Ultra 3D System - MasterProgressionSystem — tipos: PatenteNivel, ConquistaMestre, HabilidadeSistema, MasterProgressionSystem [~214 linhas]
- `ProgressionMissionsAndPlansEngine.kt` (6 KB) — `com.seuprojeto.copilot.domain.rpg` — tipos: CicloMissao, HabilidadePassivaNivel, MissaoTemporalReal, PlanoJornada [~126 linhas]
- `RealProgressionEngine.kt` (6 KB) — `com.seuprojeto.copilot.domain.rpg` — PROJETO: Copilot Ultra 3D System - RealProgressionEngine — tipos: ObjetivoNivel, RegistroXpReal, RealProgressionEngine [~150 linhas]

### `android-mascot-app/app/src/main/java/com/seuprojeto/copilot/services/external/`
- `SocialMultiverseBridge.kt` (4 KB) — `com.seuprojeto.copilot.services.external` — PROJETO: Copilot Ultra 3D System - SocialMultiverseBridge — tipos: SocialMultiverseBridge [~100 linhas]

### `android-mascot-app/app/src/main/java/com/seuprojeto/copilot/ui/design/`
- `ActivityCenterCard.kt` (8 KB) — `com.seuprojeto.copilot.ui.design` — PROJETO: Copilot Ultra 3D System — tipos: ActivityCenterCard [~197 linhas]
- `AjustesTabBuilder.kt` (23 KB) — `com.seuprojeto.copilot.ui.design` — Aba AJUSTES — configuração e permissões em um só lugar. — tipos: AjustesTabBuilder [~445 linhas]
- `AppThemeAndBadgesRenderer.kt` (8 KB) — PROJETO: Copilot Ultra 3D System — tipos: AppThemeAndBadgesRenderer [~211 linhas]
- `ChartScriptAndDrawingEngine.kt` (14 KB) — `com.seuprojeto.copilot.ui.design` — tipos: ModoDesenhoChart, LinhaTendenciaChart, SimulacaoOrdemChart, IndicadorScriptCustom [~304 linhas]
- `CopilotProPolishSystem.kt` (10 KB) — `com.seuprojeto.copilot.ui.design` — Acabamento visual global do Copilot: — tipos: CopilotProPolishSystem [~266 linhas]
- `DailyLifeActionsFX.kt` (8 KB) — `com.seuprojeto.copilot.ui.design` — Acoes cotidianas do mascote desenhadas ancoradas ao corpo no mesmo canvas — tipos: AcaoCotidianaMascote, DailyLifeActionsFX [~201 linhas]
- `ExclusiveBodyVariantsFX.kt` (19 KB) — PROJETO: Copilot Ultra 3D System - ExclusiveBodyVariantsFX — tipos: ExclusiveBodyVariantsFX [~438 linhas]
- `FullBodyFilamentView.kt` (8 KB) — PROJETO: Copilot Ultra 3D System - FullBodyFilamentView (v3.0) — tipos: FullBodyFilamentView [~181 linhas]
- `GenderSystemReal.kt` (3 KB) — `com.seuprojeto.copilot.ui.design` — GenderSystemReal — fachada única de verdade para o gênero do mascote. — tipos: GenderSystemReal [~93 linhas]
- `GlobalArenaSocialCard.kt` (11 KB) — `com.seuprojeto.copilot.ui.design` — Card da Aba Nucleo: Ranking Global ao vivo, Criar/Entrar em Cla, — tipos: GlobalArenaSocialCard [~254 linhas]
- `LiveTelemetryCard.kt` (3 KB) — `com.seuprojeto.copilot.ui.design` — tipos: LiveTelemetryCard [~82 linhas]
- `MascotWeaponsAndMovesFX.kt` (10 KB) — `com.seuprojeto.copilot.ui.design` — PROJETO: Copilot Ultra 3D System (Armas Equipadas & Movimentos Divertidos) — tipos: MascotWeaponsAndMovesFX [~249 linhas]
- `MasterProgressionCard.kt` (5 KB) — `com.seuprojeto.copilot.ui.design` — PROJETO: Copilot Ultra 3D System - MasterProgressionCard — tipos: MasterProgressionCard [~129 linhas]
- `MultiTabTerminalManager.kt` (5 KB) — `com.seuprojeto.copilot.ui.design` — tipos: SessaoAbaTerminal, MultiTabTerminalManager [~148 linhas]
- `OutfitAndArmorRenderer.kt` (10 KB) — `com.seuprojeto.copilot.ui.design` — Trajes reais desenhados sobre o tronco/ombros/peitoral do mascote. — tipos: TrajeMascote, OutfitAndArmorRenderer [~212 linhas]
- `ProceduralGlbGenerator.kt` (8 KB) — PROJETO: Copilot Ultra 3D System - ProceduralGlbGenerator (v3.0) — tipos: ProceduralGlbGenerator [~196 linhas]
- `SocialCommunityCard.kt` (9 KB) — `com.seuprojeto.copilot.ui.design` — PROJETO: Copilot Ultra 3D System - SocialCommunityCard — tipos: SocialCommunityCard [~216 linhas]
- `TerminalUserHelper.kt` (5 KB) — `com.seuprojeto.copilot.ui.design` — tipos: AtalhoTerminalUsuario, TerminalUserHelper [~112 linhas]
- `TradingViewProFeaturesEngine.kt` (5 KB) — `com.seuprojeto.copilot.ui.design` — tipos: TimeframeTv, FormatoGraficoTv, OhlcSerie, TradingViewProFeaturesEngine [~96 linhas]
- `WorkModesSelectorCard.kt` (3 KB) — `com.seuprojeto.copilot.ui.design` — Modo único "Copilot Vivo": sem liga/desliga, sem grade de modos. — tipos: WorkModesSelectorCard [~79 linhas]

### `android-mascot-app/app/src/test/java/com/seuprojeto/copilot/data/memory/`
- `SafeReadingGuardTest.kt` (2 KB) — `com.seuprojeto.copilot.data.memory` — Blindagem de leitura: HTML de erro do Render/servidor ou JSON corrompido — tipos: SafeReadingGuardTest [~62 linhas]

### `android-mascot-app/app/src/test/java/com/seuprojeto/copilot/domain/rpg/`
- `MasterProgressionTest.kt` (3 KB) — `com.seuprojeto.copilot.domain.rpg` — Valida a curva de progressao de 25 niveis, o limite tatico de 3 habilidades — tipos: MasterProgressionTest [~75 linhas]

### `android-mascot-app/app/src/test/java/com/seuprojeto/copilot/ui/design/`
- `GenderSystemRealTest.kt` (2 KB) — `com.seuprojeto.copilot.ui.design` — Testes reais do sistema de genero do mascote (Plano v11.0.0-master - Fase 2, Agente A). — tipos: GenderSystemRealTest [~56 linhas]

## ☁️ Hub na nuvem (FastAPI · Render)

_16 arquivos_


### `nuvem_mcp_hub/./`
- `cloud_copilot_hub.py` (54 KB) — tipos: AndroidRequest, AutoHealReport, SessaoConta, HeartbeatPayload [~1347 linhas] | ENDPOINTS: post /neural/executar, post /neural/auto-heal, post /mt5/clear, get /health, get /ai/free-catalog, get /ai/health, get /media/imagem-gratis, get /mt5/status, post /conta/sessao, get /conta/sessao, delete /conta/sessao/{conta}, get /system/version, get /mt5/pull, post /emergency/kill, get /emergency/kill, post /emergency/reset, get /emergency/reset, get /api/live-snapshot, post /heartbeat, post /comando, get /mascote/fila, post /social/enviar, get /social/feed/{usuario_id}, get /, post /v7/backup/salvar, get /v7/backup/restaurar/{usuario_id}, get /v7/ranking, post /v7/cla/criar, get /v7/cla/listar, post /v7/duelo/desafiar, get /v7/duelo/listar, post /v7/mt5/escudo, get /v7/mt5/escudo, post /v7/pqc-backup, get /v7/pqc-backup/{user_id}
- `multi_broker_router.py` (7 KB) — (sem cabeçalho) [~187 linhas]
- `puter_bridge.py` (7 KB) — tipos: ImagemRequest, VozRequest, TextoRequest [~185 linhas] | ENDPOINTS: get /health, post /imagem, post /voz, post /texto, get /vozes/disponiveis, get /imagens/modelos, get /3d/modelo
- `quantum_hybrid_engine.py` (3 KB) — (sem cabeçalho) [~101 linhas]

### `nuvem_mcp_hub/mt5_adapter_mc/`
- `README.md` (3 KB) — (sem cabeçalho) [~82 linhas]
- `__init__.py` (0 KB) — (sem cabeçalho) [~0 linhas]
- `ai_brain.py` (3 KB) — (sem cabeçalho) [~112 linhas]
- `auto_operator.py` (13 KB) — tipos: AutoOperator [~316 linhas]
- `learning_loop.py` (12 KB) — (sem cabeçalho) [~311 linhas]
- `mcp_server.py` (5 KB) — (sem cabeçalho) [~158 linhas]
- `mt5_core.py` (13 KB) — tipos: AdapterError [~334 linhas]
- `piloto_continuo.py` (2 KB) — (sem cabeçalho) [~83 linhas]
- `rest_server.py` (6 KB) — tipos: OrderIn, CloseIn, DeleteIn, CompileIn [~190 linhas] | ENDPOINTS: get /health, get /terminal, get /account, get /positions, get /orders, get /deals, get /symbol/{symbol}, get /tick/{symbol}, get /bars/{symbol}, post /order, post /close, post /order/delete, get /idle, get /autopilot/status, post /autopilot/start, post /autopilot/stop, post /autopilot/tick, get /learning/status, post /learning/cycle, post /compile, post /deploy

### `nuvem_mcp_hub/tests/`
- `mega_bateria_15_cenarios.py` (12 KB) — (sem cabeçalho) [~277 linhas]
- `test_quantum_e_bateria.py` (4 KB) — (sem cabeçalho) [~96 linhas]
- `test_suite_caos_real.py` (6 KB) — (sem cabeçalho) [~164 linhas]

## 📈 Expert Advisor (MQL5 · MetaTrader 5)

_3 arquivos_


### `mt5-adapter-ea/./`
- `AdaptadorCopilot.mq5` (7 KB) — (sem cabeçalho) [~219 linhas]
- `CopilotLiveBridge.mq5` (3 KB) — (sem cabeçalho) [~81 linhas]
- `README.md` (1 KB) — (sem cabeçalho) [~24 linhas]

## 🧪 Scripts de teste & validação

_9 arquivos_


### `scripts/./`
- `README.md` (1 KB) — (sem cabeçalho) [~25 linhas]
- `bateria_simulacao.py` (6 KB) — (sem cabeçalho) [~165 linhas]
- `doctor_copilot_360.py` (10 KB) — tipos: CopilotDoctor360 [~216 linhas]
- `gerar_arvore_projeto.py` (5 KB) — (sem cabeçalho) [~102 linhas]
- `smoke.py` (3 KB) — (sem cabeçalho) [~86 linhas]
- `stress_test_2000_cycles.py` (6 KB) — (sem cabeçalho) [~152 linhas]
- `validar_cantos_e_tempos.py` (4 KB) — (sem cabeçalho) [~82 linhas]
- `validar_dicionarios.py` (2 KB) — (sem cabeçalho) [~61 linhas]
- `validate_100_percent_e2e.py` (6 KB) — (sem cabeçalho) [~139 linhas]

## 🔁 CI/CD (GitHub Actions)

_4 arquivos_


### `.github/./`
- `dependabot.yml` (1 KB) — (sem cabeçalho) [~42 linhas]

### `.github/workflows/`
- `build_android_apk.yml` (3 KB) — (sem cabeçalho) [~90 linhas]
- `daily_catalog_sync.yml` (0 KB) — (sem cabeçalho) [~16 linhas]
- `keepalive.yml` (1 KB) — (sem cabeçalho) [~29 linhas]

## 🚀 Blueprint de deploy (Render)

- `render.yaml` — (sem cabeçalho) [~39 linhas]

---

## Arquivos-raiz

- `.gitignore` — exclui `local.properties` (token secreto), builds e caches.
- `README.md` — porta de entrada do repositório: visão geral, releases, status do CI, instalação rápida.
- `render.yaml` — Blueprint Render: sobe o Hub `cloud_copilot_hub.py` com as variáveis de ambiente seguras.
