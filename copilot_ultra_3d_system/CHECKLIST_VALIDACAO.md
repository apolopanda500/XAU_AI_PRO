# Checklist de Validacao Final (10/10) - Copilot Ultra 3D System

Data de auditoria: 2026-11-14 (atualizado apos integracao da engine Canvas + segredos via BuildConfig).

## 1. Compilacao & Qualidade (ZERO erros, ZERO avisos)
- [x] `validate-hub-python` (CI) -> success
- [x] `build-android-release` (CI) -> success, APK assinado CN=Henrique De Carvalho
- [x] applicationId = `com.seuprojeto.copilot` (preservado)
- [x] Sem codigo generico: permissoes declaradas == usadas; enums Java corrigidos (UTF-8); sem placeholders TOKEN_SECRETO em codigo
- [x] Segredos via BuildConfig (local.properties / env), nunca no git

## 2. Interface & Primeiro Acesso
- [x] OnboardingWizardActivity em 4 etapas
- [x] Dashboard 4 abas (Nucleo, Arena RPG, Mercado, Ajustes)
- [x] Zero textos tecnicos poluindo a tela inicial

## 3. Graficos & Renderizacao
- [x] Mascote em Canvas (MascotAvatarView) - sem quadrado preto, sem SurfaceView
- [x] preferredRefreshRate = maxHz do display (ate 120Hz)
- [x] setTargetFps: 120 (voo/toque), 60 (ativo), 30 (estacionado), 15 (eco)
- [x] Indicador de FPS ao vivo na aba Ajustes

## 4. Evolucao RPG (Level 01 a 10)
- [x] MascotGamerProgression com MIN=1 / MAX=10 (XP trava no maximo)
- [x] Aparencia evolui com o nivel (tipo + paleta) quando tipoIndex < 0 (auto)
- [x] +15 XP por anuncio fechado; level-up anuncia por voz + reaplica aparencia
- [x] Modo Normal vs Ultra com guardas-roupas distintos

## 5. Inteligencia Quantica & Multi-Corretora
- [x] PennyLane 4 Qubits (quantum_hybrid_engine.py)
- [x] Roteador multi-corretora (MT5, CCXT, Alpaca, Webhooks) sem bloqueio em ULTRA_SECRET
- [x] Bloqueio estrito no Modo NORMAL
- [x] Cloud Save / restore (/savegame/backup, /savegame/restore)
- [x] Auto-Heal + OTA (/neural/auto-heal, /system/version)

## 6. Blindagem & Energia
- [x] Permissao de otimizacao de bateria 24/7
- [x] Watchdog de auto-ressurreicao (WorkManager + BootReceiver)
- [x] Kill-Switch fisico (Volume Menos 3x) + remoto /emergency/kill
- [x] AdaptiveBatteryGovernor: reduz para 15 FPS abaixo de 15% de bateria

## 7. Permissoes & Notificacoes (real-time)
- [x] Apenas permissoes usadas de fato (RECORD_AUDIO, POST_NOTIFICATIONS, FGS, etc.)
- [x] POST_NOTIFICATIONS solicitado em runtime (MainActivity + Onboarding)
- [x] FGS com tipo specialUse|microphone (Android 14+) quando mic concedido
- [x] Notificacao permanente com PendingIntent (abrir app) + acao "Parar"
- [x] startForeground com ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE/MICROPHONE

## 8. Acessos em Tempo Real
- [x] Hub em producao: https://copilot-ultra-3d-hub.onrender.com (health 200 OK)
- [x] DynamicEndpointManager com defaults saneados (Render) e token via BuildConfig
- [x] MT5 EA adapter restaurado (AdaptadorCopilot.mq5) com semantica Ultra (0 = desativado)

## 9. Documentacao & Repositorio
- [x] README.md atualizado (engine Canvas, permissoes, BuildConfig, checklist)
- [x] SECURITY.md mantido
- [x] .gitignore inclui err.txt/out.txt e segredos
- [x] Commit + push + CI verde

## 10. Pendencias do Operador (fora do agente)
- [ ] adb install -r no celular (R9XY1016R6V) para validar 120 FPS reais
- [ ] Adicionar HC_CLOUD_HUB_TOKEN em local.properties / GitHub Secret para APK funcional
- [ ] Desativar Dependency Graph (opcional) em Settings -> Code security
- [ ] Teste Kill-Switch fisico (Volume - 3x) em conta Demo

## 11. Stack 100% Gratuita e Autonoma (NOVO)
- [ ] Pollinations.ai integrado (imagens, voz TTS, 3D, texto sem cartao)
- [ ] Puter.ai / Puter.js integrado (TTS e imagens ILIMITADOS, sem API key)
- [ ] `puter_bridge.py` criado com endpoints /ai/* no hub
- [ ] `MascotCorpos.kt` — 12 variantes de corpos com nivel de desbloqueio
- [ ] `MascotRoupas.kt` — 12 trajes para o mascote
- [ ] `MascotVozes.kt` — ~45 vozes gratuitas em 5 provedores
- [ ] `PuterJsBridge.kt` — bridge WebView para Puter.js client-side
- [ ] `.github/workflows/keepalive.yml` — cron ping a cada 14 min (Render 24/7)
- [ ] `docs/FREE_AI_STACK.md` — documentacao completa da stack gratuita
- [ ] Secrets GitHub: CLOUD_HUB_URL, CLOUD_HUB_TOKEN configurados
- [ ] Hub rodando online 24/7 via Render + keepalive
