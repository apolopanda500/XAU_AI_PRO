# 🗺️ Árvore Completa do Projeto — Copilot Ultra 3D System

> **Versão do documento:** 1.0 · 17/11/2026 · app `v10.1.0` (versionCode 11) · Hub `v10.1`
> **Para quem é:** qualquer pessoa — do usuário final ao investidor, do estagiário ao CTO.
> **Objetivo:** explicar *o que é cada arquivo*, *para que serve*, *qual camada já está em nível máximo*
> e *o que ainda pode melhorar* — o documento de entrega do projeto.

---

## Como ler este documento

1. **Quer entender o produto em 1 minuto?** → Seção 1.
2. **Quer ver onde tudo mora no disco?** → Seção 2 (árvore de diretórios).
3. **Quer saber o que cada arquivo faz?** → Seção 3 (Android), 4 (nuvem), 5 (MT5), 6 (testes).
4. **Quer saber o nível tecnológico de cada camada?** → Seção 9 (tabela de maturidade).
5. **Quer apresentar o projeto para alguém?** → Seção 11 (roteiros de 30s, 3min e técnico).

> Documentos irmãos: `docs/ARVORE_DO_PROJETO.md` (inventário automático arquivo-a-arquivo),
> `docs/ARQUITETURA_CAMADAS.md` (as 18 camadas em detalhe) e `docs/ESTADO_ATUAL_PROJETO.md` (estado vivo).

---

## 1. O projeto em 1 minuto (sem termos técnicos)

O **Copilot Ultra 3D** é um **companheiro de IA que mora na tela do seu celular Android**.

| Ele... | Na prática... |
| :--- | :--- |
| **Flutua por cima de tudo** | Fica como um bichinho virtual sobre qualquer app, arrastável, sem atrapalhar. |
| **Trabalha por você** | Em 10 modos (Gamer, Trader, Foco, Tarefas…) ele abre apps, aperta "play", coleta recompensas e fecha anúncios — com regras de segurança. |
| **Conversa e ouve** | Dois toques nele abrem o microfone; ele responde por voz (34 vozes hoje) e por texto. |
| **Evolui como RPG** | 25 níveis, patentes, 12 corpos, 20 skins, 10 classes, 8 trajes, armas, missões e conquistas reais. |
| **Tem vida própria** | Acorda, almoça, trabalha, descansa e dorme em ciclo de 24h — e renasce quando fica velho. |
| **Lembra de você** | Memória local (SQLite) + resumo diário + espelho do seu jeito de falar. Nunca sobe sua tela para a nuvem. |
| **Olha o mercado** | Cotações ao vivo e ponte real com o MetaTrader 5 (ordens via EA no PC). |
| **Não morre** | Se o Android matar, ele volta; se travar, se cura; se reiniciar o celular, ele religa. |

**Em uma frase:** *um "Tamagotchi + assistente + copiloto de trabalho" para Android, com renderização própria, autonomia real, gamificação RPG e ponte com a nuvem e o mercado — sem custo de API.*

**Números do código (medidos):**

| Métrica | Valor |
| :--- | ---: |
| Arquivos Kotlin/Java do app | **120** |
| Linhas de código do app | **25.372** |
| Motores de automação | **14** |
| Camadas arquiteturais | **7 pacotes** (+ raiz) |
| Scripts de qualidade | **7** |
| Documentos em `docs/` | **40 `.md`** + evidências `.png` |
| APK release | ~88 MB |

---

## 2. A árvore do projeto (visão macro)

```
copilot-ultra-3d-system/
│
├── 📱 android-mascot-app/              ← O APLICATIVO (Kotlin + Java)
│   ├── build.gradle.kts                ← versão 10.1.0 (versionCode 11), assinatura
│   ├── settings.gradle.kts
│   ├── gradle/                         ← wrapper (Gradle 8.7)
│   └── app/
│       ├── build.gradle.kts            ← dependências: Filament 1.52, MediaPipe GenAI,
│       │                                  SceneView, OkHttp, Coroutines
│       └── src/main/
│           ├── AndroidManifest.xml     ← 14 permissões, 2 serviços, 2 receivers
│           ├── assets/                 ← 8 modelos .glb (corpo 3D)
│           ├── res/
│           │   ├── drawable/ic_launcher_custom.xml   ← ícone vetorial próprio
│           │   └── xml/                ← acessibilidade + network security (HTTPS-only)
│           └── java/com/seuprojeto/copilot/   ← 120 arquivos, 25.372 linhas
│               ├── (raiz) 85 arquivos  ← telas, mascote, voz, mercado, segurança
│               ├── automation/engine/ 14 ← motores de autonomia/IA
│               ├── domain/rpg/         3 ← ciclo de vida + progressão
│               ├── data/memory/        3 ← memória, eventos, leitura segura
│               ├── ui/design/         13 ← design system, silhuetas, armas, cards
│               ├── configuracoes/      1 ← idioma/região
│               └── services/external/  1 ← ponte social multiusuário
│
├── ☁️ nuvem_mcp_hub/                   ← HUB NA NUVEM (FastAPI · Render)
│   ├── cloud_copilot_hub.py            ← API + Command Center (52 KB)
│   ├── multi_broker_router.py          ← roteador de corretoras
│   ├── puter_bridge.py                 ← TTS/imagem grátis (Puter.js)
│   ├── quantum_hybrid_engine.py        ← raciocínio híbrido
│   ├── Dockerfile + requirements*.txt
│   └── .dockerignore
│
├── 📈 mt5-adapter-ea/                  ← PONTE METATRADER 5 (MQL5)
│   ├── CopilotLiveBridge.mq5           ← EA que executa as ordens da fila
│   ├── AdaptadorCopilot.mq5            ← adaptador de mercado
│   └── README.md
│
├── 🧪 scripts/                         ← QUALIDADE (Python)
│   ├── stress_test_2000_cycles.py      ← 2000 ciclos de vida (APROVADO_10_10)
│   ├── doctor_copilot_360.py           ← 7 checagens de saúde
│   ├── validar_cantos_e_tempos.py      ← 15/15 regras de UI
│   ├── validar_dicionarios.py          ← encoding e chaves
│   ├── validate_100_percent_e2e.py     ← E2E com o Hub
│   ├── bateria_simulacao.py + smoke.py
│   └── gerar_arvore_projeto.py         ← gera o inventário automático
│
├── 🔁 .github/workflows/
│   ├── build_android_apk.yml           ← valida Hub + compila APK + release por tag
│   └── keepalive.yml                   ← ping a cada 14 min (Render free)
│
├── 📚 docs/                            ← 40 documentos + evidências visuais
├── 🚀 render.yaml                      ← deploy do Hub no Render
├── 📄 README.md                        ← vitrine do repositório
├── 🔐 SECURITY.md · AUTHOR_COPYRIGHT.md · LEGAL.md
└── 📜 ARQUITETURA_E_MODULOS.md · GUIA_DE_PERSONALIZACAO.md · CHECKLIST_VALIDACAO.md
```

---

## 3. Aplicativo Android — cada arquivo, por pacote

> **Como o app se organiza:** a raiz guarda o que o usuário toca (telas, mascote, voz, mercado);
> os subpacotes guardam os motores (`automation`), as regras de jogo (`domain`), a memória (`data`),
> o visual (`ui/design`) e integrações externas (`services`). Nada de arquivo solto sem dono.

### 3.1 Raiz do pacote — telas, mascote, voz, mercado e segurança
Estes 85 arquivos são o "corpo" do app: cada tela, cada desenho do mascote, cada motor de voz,
cada acesso a mercado e cada trava de segurança.

### 📦 Raiz — `com.seuprojeto.copilot`

Comece por aqui: `MainActivity` (as 4 abas) e `MascotOverlayService` (o mascote flutuante).

| Arquivo | Linhas | O que faz (em português claro) |
| :--- | ---: | :--- |
| `AccountManager.kt` | 82 | Conta local: senha com PBKDF2-HMAC-SHA256 (120k iterações) + sal de 16 bytes; nunca em texto puro. |
| `AdSweeper.kt` | 348 | FECHADOR DE ANÚNCIOS CHATOS ("sweeper"). Regras de segurança (nunca quebrar): 1. Só age quando a tela É de anúncio (pacote/classe/título com assinatura de ad SDK). |
| `AdaptiveBatteryGovernor.kt` | 143 | Avalia automaticamente o modo economia: - ativa abaixo de 20% sem carregamento (proteção) - desativa quando >= 35% ou carregando (se foi auto). |
| `Anuncios.kt` | 203 | Conhece TODOS os formatos de anúncio que aparecem no caminho e trata cada um do jeito certo: espera os segundos reais de cada um, reconhece as armadilhas (X falso, botão gigante, "instalar",. |
| `AutoRevive.kt` | 99 | Se o Android matar o mascote, um alarme periódico o traz de volta. Também fecha o dia (00:00 de São Paulo) e grava a memória do dia anterior. |
| `AutopilotEngine.kt` | 73 | Ciclo autônomo e honesto: só faz o que o Android permitir (acessibilidade e sobreposição já concedidas). |
| `BibliotecaConhecimento.kt` | 131 | Biblioteca compacta e pronta para voz: cada entrada tem palavras-chave (sem acentos) + uma frase útil de até ~280 caracteres, como um bom amigo explicaria. |
| `BootReceiver.kt` | 24 | Religa mascote/serviços depois que o celular reinicia (protegido por permissão). |
| `BrokerVault.kt` | 166 | Chaves de API salvas CRIPTOGRAFADAS (AES-256/GCM no Android Keystore). As chaves NUNCA saem do aparelho por aqui — testes de conexão são diretos. |
| `CicloTrabalho.kt` | 344 | Trabalha de verdade dentro de apps de vídeos/recompensas instalados: 1) ESTUDA a árvore de acessibilidade e monta o mapa da plataforma; 2) aprende as seções (missões, tarefas, ganhos, baús,. |
| `CicloVida.kt` | 78 | CICLO VIDA — cadeia completa de vida real, infinita e renovável. |
| `ClimaTempo.kt` | 77 | CLIMA & TEMPO — 100% grátis (Open-Meteo, sem chave). Mantém o humano informado com tudo que precisa para sair de casa e voltar. |
| `ComportamentoMascote.kt` | 42 | COMPORTAMENTO DO MASCOTE — sabe quando ficar quieto, quando andar, quando interagir. Baseado em presença humana, hora do dia e clima. |
| `ConfiguracaoApps.kt` | 64 | CONFIGURAÇÃO DE APPS POR MODO DE TRABALHO. O humano configura qual app o copilot vai executar/interagir em cada modo. |
| `CopilotAccessibilityService.kt` | 489 | Varre a tela a cada 3 s para apertar PLAY/coletar mesmo sem eventos de acessibilidade. |
| `CopilotCoreState.kt` | 44 | Estado global em memória: modo atual do app e chave do Modo Ultra secreto. |
| `CopilotDesignSystem.kt` | 398 | Design system do app: cards, títulos, chips, botões, cores e espaçamentos. |
| `CopilotInteligencia.kt` | 59 | Raciocínio local do assistente para decidir o próximo passo do ciclo: coleta > missão prioritária > seção > assistir > avançar feed > pausa. |
| `CopilotSettings.kt` | 292 | PERSONALIDADE DE VOZ do copilot. Cada persona muda o timbre (pitch), a velocidade e o jeito de falar. |
| `CryptoVault.kt` | 72 | AES-256/GCM com chave no Android Keystore: segredos nunca ficam em texto puro. |
| `CustomVoiceLibrary.kt` | 132 | Biblioteca de vozes (built-in + personalizadas/baixadas/importadas). Guarda metadados e seleção; integração com TTS local e provedores suportados. |
| `DashboardActivity.kt` | 23 | Tela legada de dashboard (fora da navegação atual de 4 abas). |
| `DjController.kt` | 127 | Controla playback e volume via Android (AudioManager + teclas de mídia enviadas para a sessão ativa — funciona no YouTube, Spotify, Kwai e reprodutores de MP3/stream). |
| `DynamicEndpointManager.kt` | 99 | Reescreve os padroes uma vez, para a tela de Ajustes ja exibir os valores corretos. |
| `GeneroMascote.java` | 39 | GÊNERO DO MASCOTE. Influencia o timbre da voz, o nome sugerido e pequenos detalhes visuais (laço, cílios, bigode) desenhados no Canvas. |
| `GlobalSearchEngine.kt` | 182 | Motor de busca global (indexação leve em memória). |
| `HistoryActivity.kt` | 19 | Tela legada de histórico (fora da navegação atual de 4 abas). |
| `HumanIdleWatcher.kt` | 82 | RELÓGIO DE PRESENÇA HUMANA. Marca a última vez que o HUMANO interagiu com o aparelho (toque, rolagem, troca de tela). |
| `LivingMemory.kt` | 87 | Grava aprendizados reais em SQLite (NeuralMemoryDatabase) e fecha o dia com um resumo do que aconteceu de verdade, no horário de São Paulo. |
| `LocalVoicePlayer.kt` | 101 | Player local para vozes personalizadas/baixadas (arquivos). Fallback para TTS é responsabilidade do chamador. |
| `LoginActivity.kt` | 328 | Tela inicial padrão: se já existe conta e a sessão expirou, pede a senha. Caso contrário, permite criar a conta (nome, e-mail, senha) na hora. |
| `MainActivity.kt` | 2473 | Coração da UI: 4 abas (Núcleo · Arena · Mercado · Ajustes), prévia ao vivo, voz e MT5. |
| `MarketData.kt` | 585 | Fontes públicas, sem chave, dados reais de mercado: - Cripto : Binance ticker/24hr (tempo real, inclui variação %) - FX/Com/Índices : Yahoo Finance v8/finance/chart (preço + fechamento anter. |
| `MascotAppearanceCatalog.kt` | 77 | Catálogo expandido de aparências/skins do mascote flutuante. 10 aparências por gênero (masculino/feminino) + metadados para filtros. |
| `MascotAvatarView.kt` | 649 | Renderiza o mascote em Canvas: 12 corpos, gênero, ações do dia e fases da vida. |
| `MascotBrain.kt` | 260 | CÉREBRO LOCAL do Copilot — intenção em PT-BR com: - Normalização (acentos/pontuação) e pontuação por palavras-chave/frases - Cálculo aritmético offline - Geração de ideias - Relógio/data e s. |
| `MascotBubbleView.kt` | 78 | Mini balão flutuante com o texto de pensamento/fala do mascote. Fica legível por ~6 s e só depois sobe + fade-out (tempo de ler). |
| `MascotCorpos.kt` | 78 | VARIANTES DE CORPOS do mascote - aditivo ao TiposMascote existente. Cada corpo pode ser combinado com roupas (MascotRoupas) e vozes (MascotVozes). |
| `MascotExpressao.kt` | 25 | Estado de expressão usado pelo desenho do mascote: - olharX / olharY .... para onde os olhos apontam (-1..1) - bocaAbertura. |
| `MascotGamerProgression.kt` | 148 | Níveis, XP, habilidades e Trader Academy do mascote (progressão real). |
| `MascotInteractionController.kt` | 254 | 2 toques: abre microfone manual (push-to-talk). |
| `MascotInventory.kt` | 165 | Catálogo de equipamentos (tiers, stats, unlock por nível). |
| `MascotOverlayService.kt` | 1426 | Serviço do overlay 24/7: janela flutuante, arrasto, ciclo vital, voz e notificação imortal. |
| `MascotParticleView.kt` | 123 | MOTOR DE PARTÍCULAS — efeitos visuais ao vivo (explosões, estrelas, corações, chamas, confete) renderizados em Canvas sobre o mascote. |
| `MascotPose.kt` | 41 | Pose 2D do mascote (rotação/escala/animação) com a mesma interface dos controladores. |
| `MascotPresenceController.kt` | 169 | Presença e movimento do mascote com curva humana (smootherstep), sem tremor. |
| `MascotPreviewView.kt` | 73 | Mini prévia do mascote desenhada ao vivo (galeria de trajes/classes). |
| `MascotProgressSave.kt` | 153 | Persistência completa/robusta do perfil RPG do mascote (save unificado). Complementa CopilotSettings/MascotGamerProgression com estado expandido. |
| `MascotReactionHudView.kt` | 112 | HUD de partículas e reação desenhado por cima do mascote (explosões, corações, estrelas). |
| `MascotRoupas.kt` | 57 | ROUPAS e TRAJES do mascote - aditivo ao MascotWardrobe existente. Cada traje tem um prompt para geracao de imagem IA gratuita (Pollinations/Puter). |
| `MascotRpgCatalog.kt` | 83 | Catálogo RPG expandido: classes, habilidades, efeitos e filtros. Compatível com mascote flutuante e progressão do app. |
| `MascotRpgEngine.kt` | 176 | SISTEMA DE SKINS/RPG COMPLETO 20 APARÊNCIAS (10 MASCULINO + 10 FEMININO) Níveis 01 a 10 com Tiers Normal e Ultra. |
| `MascotSkeletalAnimator.kt` | 98 | Animador de esqueleto: respiração, equilíbrio e micro-movimentos do corpo. |
| `MascotVisualEngine.kt` | 351 | Motor visual do mascote. O personagem e desenhado em Canvas (MascotAvatarView) - sem Filament, sem SurfaceView e sem o "quadrado preto" que aparecia atras do modelo 3D. |
| `MascotVozes.kt` | 115 | VOZES gratuitas para o mascote - aditivo ao PollinationsFree existente. Integra Puter.js (TTS ilimitado, sem API key) + Pollinations.ai (TTS gratuito). |
| `MascotWardrobe.kt` | 33 | CLASSES RPG do mascote — cada classe tem cor própria e um emblema desenhado no peito. As escolhas ficam persistidas em CopilotSettings.classe. |
| `MascotWorldSystem.kt` | 156 | Sistema de Radar e Mapa (mundos/zonas) para o mascote flutuante. Fornece estrutura completa e dados em tempo real/local para UI e lógica. |
| `MascoteArte.java` | 796 | ARTE DO MASCOTE (desenho do personagem no Canvas). nonapenas cores — cada tipo tem uma silhueta única (asas, cauda, rodas, aura integrada). |
| `MemoriaPorApp.kt` | 69 | MEMÓRIA POR APP — aprendizado e lições por aplicativo (portado do mascote-copilot/aprendizado.py). |
| `MiniChartView.kt` | 895 | Gráfico reconstruído para uso operacional (estilo terminal de mercado): - Cabeçalho com ativo, preço vivo, variação % e OHLC do candle em foco - Eixo de preço à direita + etiqueta de preço v. |
| `MiniRadarHudRenderer.kt` | 109 | HUD de mini-radar desenhado no canvas do mascote (overlay). Leve, translúcido e não interfere no touch pass-through (apenas desenho). |
| `MissionEngine.kt` | 276 | Metas reais, contadas a partir de eventos reais do aparelho: anúncios fechados, recompensas coletadas, apps usados e comandos executados. |
| `ModosTrabalho.kt` | 164 | MODOS DE TRABALHO — simples, por intenção do humano. LIVRE → mascote visível/observa, não executa ações autônomas na tela. |
| `NeuralMemoryDatabase.kt` | 92 | Banco SQLite da memória neural: eventos, lições por app e resumo do dia. |
| `NextGenSilhouetteRenderer.kt` | 938 | Motor de renderização de silhuetas Next-Gen (v2.0): 12 geometrias corporais fundamentalmente distintas, nonapenas variações de cor. |
| `OnboardingWizardActivity.kt` | 680 | Onboarding humano em 4 passos (boas-vindas com prévia → gestos → permissões 5/5 → concluir). |
| `PlanoMissoes.kt` | 143 | Monta, a cada leitura da tela, um mini-plano ordenado das missões: 1) lê tudo que foi detectado (valor, progresso, score); 2) ordena pelas melhores ofertas (retorno esperado); 3) persiste o. |
| `PollinationsFree.kt` | 47 | INTEGRAÇÃO GRATUITA — Pollinations.ai (100% grátis, sem cartão). Imagens (mascote, avatares, roupas, corpos): GET https://gen.pollinations.ai/image/{prompt}?model=. |
| `ProgressBackupManager.kt` | 137 | Exporta/importa MascotProgressSave criptografado via CryptoVault, com sanitização, schema/versionamento e checksum de integridade. |
| `PuterJsBridge.kt` | 138 | Bridge para usar Puter.js (https://js.puter.com/v2/) dentro do Android via WebView. Puter.js oferece TTS e geracao de imagens ILIMITADOS e 100% GRATUITOS, sem API key. |
| `RealTimeSelfHealing.kt` | 79 | Crash shield global + telemetria: o app se recupera sozinho sem fechar. |
| `ScreenEventLog.kt` | 44 | Registro global de eventos reais da tela/apps (thread-safe). |
| `SecretUnlockController.kt` | 132 | Desbloqueio do Modo Ultra secreto por sequência de toques. |
| `SessaoManager.kt` | 213 | Depois do primeiro acesso humano, o login fica guardado: - LOCAL: token aleatório criptografado com AES-256/GCM (Android Keystore). |
| `SmartAudioCopilotEngine.kt` | 459 | Aplica a personalidade de voz escolhida (Anime / Cinema / Mecha / Robotico). Timbre e velocidade vem de CopilotSettings.voicePersona. |
| `SmoothMascotMotionController.kt` | 130 | Controlador único de posição do mascote: curva humana (smootherstep), subpixel na view e WindowManager atualizado só quando o pixel inteiro muda. |
| `SoMVisualTagger.kt` | 92 | Grounding visual (Set-of-Mark): marca os elementos da tela para a IA clicar no lugar certo. |
| `StableScrollView.kt` | 40 | ScrollView que NÃO sobe a tela quando o usuário toca em um botão/card. O ScrollView padrão rola até o filho focado (requestChildFocus). |
| `Supervisor24h.kt` | 60 | SUPERVISOR 24/7 — watchdog desarmável (portado do mascote-copilot/robo_24h.py). - Armado por padrão; desarma quando o humano pede parada. |
| `TarefasAutomaticas.kt` | 127 | Abre um app de vídeos/recompensas INSTALADO no aparelho e inicia o turno automático (o watchdog de acessibilidade avança e coleta o que aparecer). |
| `TechnicalAnalysis.kt` | 228 | Indicadores calculados sobre candles REAIS (Yahoo Finance): - EMA 20/100 (tendência) · RSI 14 (momentum) · ADX 14 (força) · ATR 14 (volatilidade) Gera um setup DINÂMICO por cenário: nunca o. |
| `TiposMascote.java` | 46 | TIPOS DE MASCOTE (silhuetas desenhadas no Canvas). Cada tipo tem seu "cenário" desenhado no Canvas - sem imagens externas, sem peso extra no APK. |
| `VoiceDownloader.kt` | 136 | Gerenciador de vozes baixadas/importadas (registro local e metadados). Implementação segura/compilável: registra vozes personalizadas no catálogo local. |
| `WakeCommandDispatcher.kt` | 916 | Acha e aperta um botão PLAY/REPRODUZIR/ASSISTIR visível na tela (ação real). |
| `WatchToEarnEngine.kt` | 247 | Motor de TAREFAS watch-to-earn com METAS DIÁRIAS e ENERGIA. Travas de segurança e economia: 1. |

**85 arquivos · 19.838 linhas.**

### 3.2 Motores de automação — `automation/engine`
O "cérebro executivo": quem decide o que fazer, quando fazer e como se recuperar.

### ⚙️ Motores — `automation.engine`

São 14 motores independentes; se um falha, os outros continuam (o Auto-Revive assume).

| Arquivo | Linhas | O que faz (em português claro) |
| :--- | ---: | :--- |
| `AlwaysOnlineLiveEngine.kt` | 193 | Motor de Presenca Continua 100% Online e Viva (24/7): 1) Monitor de Rede Reativo (NetworkCallback) — detecta troca/recuperacao de Wi-Fi/4G/5G no milissegundo e dispara sincronia imediata. |
| `AutoAppModeMatcher.kt` | 131 | Detector Automático de Apps por Modo — zero configuração manual. 1. Varre os pacotes instalados e classifica por modo (PackageManager). |
| `FullBody3DController.kt` | 88 | Controlador de corpo inteiro articulado: respiração, equilíbrio e gestos de mãos/pernas. |
| `GamePlayAndLearnEngine.kt` | 173 | Motor de Visão & Execução Gamer. |
| `LiveMascotAutonomyLoop.kt` | 93 | Loop autonomo: a cada 8-14s escolhe um movimento divertido e, esporadicamente, gera um pensamento espontaneo (injetando o perfil de espelhamento humano). |
| `LivingCompanionCycle.kt` | 176 | Motor de Ciclo Vital 24h do mascote (horario de Brasilia): acorda, ajuda o dono, alterna vida individual/social, descanca, dorme. |
| `LocalOfflineLlmRunner.kt` | 117 | Motor de inferência LLM 100% offline no dispositivo Android. |
| `QuantumCoreV4Integration.kt` | 54 | Stub compilável do núcleo quântico v4 (compatibilidade de build). |
| `RealActionAndThoughtEngine.kt` | 264 | Motor de Pensamentos & Ações Reais (Anti-Repetição): - Filas embaralhadas sem reposição (gestos só repetem após esgotar os outros) - Últimas 25 frases bloqueadas (nenhum pensamento parecido. |
| `ScreenActionAgent.kt` | 36 | Agente Autonomo de Fluxo em Tela (Screen-Action Loop). Guarda de seguranca absoluta: Modo LIVRE nunca toca na tela sozinho. |
| `SmartConnectivityBrain.kt` | 110 | Detector real de internet viva + IA online prioritária. Verifica em tempo real se há Wi-Fi, Dados Móveis (4G/5G) ou Ethernet ativos. |
| `SmartWorkModesEngine.kt` | 317 | Motor dos Modos de Trabalho Automáticos (1 toque = ativa tudo): ajusta traje, ciclo de execução e comportamento real do sistema na hora. |
| `UnifiedEcosystemRouter.kt` | 106 | Ponto único para registrar qualquer conquista real, evoluir nível e avisar o mascote. Retorna true se houve subida de nível. |
| `V7HyperModules.kt` | 150 | Módulos da Geracao v7.0 (Global Network & MT5 Shield): 1. Escudo Economico MT5 (calendario economico -> Hub -> Expert Advisor) 2. |

**14 arquivos · 2.008 linhas.**

### 3.3 Regras de jogo e ciclo de vida — `domain/rpg`
As regras "de RPG" ficam isoladas da tela: vida, níveis, XP e conquistas.

### 🎮 Domínio RPG — `domain.rpg`

Aqui mora o `MascotLifeCycle` (filhote → sábio, com renascimento) e a progressão de 25 níveis.

| Arquivo | Linhas | O que faz (em português claro) |
| :--- | ---: | :--- |
| `MascotLifeCycle.kt` | 142 | Fases da vida do mascote — começo, meio e fim, com renascimento. |
| `MasterProgressionSystem.kt` | 214 | Sistema de progressao mestre: curva exponencial de 25 niveis, conquistas auditaveis, titulos equipaveis e habilidades funcionais (max. |
| `RealProgressionEngine.kt` | 150 | Registra XP real de uma ação comprovada, sobe de nível se atingir a meta e grava no histórico. |

**3 arquivos · 506 linhas.**

### 3.4 Memória e eventos — `data/memory`
O que o mascote lembra e como o app conversa com o usuário sem encher a tela de logs.

### 🧠 Memória — `data.memory`

A Central de Atividades (`CentralEventHub`) é a única voz do app para avisos: tudo passa por aqui.

| Arquivo | Linhas | O que faz (em português claro) |
| :--- | ---: | :--- |
| `CentralEventHub.kt` | 71 | Central unica de logs, mensagens e avisos de todo o app. |
| `HumanMirroringEngine.kt` | 79 | Aprende vocabulario, ritmo e horarios do dono humano (localmente, sem nuvem) para o mascote pensar e falar cada vez mais parecido com ele. |
| `SafeReadingGuard.kt` | 111 | Blindagem única contra erros de leitura: - Mutex: apenas UMA leitura de tela por vez (zero colisão entre serviços) - Árvore de acessibilidade com proteção contra nós nulos/expirados - Último. |

**3 arquivos · 261 linhas.**

### 3.5 Design system e efeitos — `ui/design`
Tudo que é visual e reutilizável: cards, chips, silhuetas, armas, trajes e efeitos.

### 🎨 Design System — `ui.design`

Mudar um card aqui muda o app inteiro — é o que mantém o visual coerente de app 2026.

| Arquivo | Linhas | O que faz (em português claro) |
| :--- | ---: | :--- |
| `ActivityCenterCard.kt` | 198 | CENTRAL DE ATIVIDADES — eventos reais em linguagem humana, sem cara de terminal. |
| `DailyLifeActionsFX.kt` | 201 | Acoes cotidianas do mascote desenhadas ancoradas ao corpo no mesmo canvas (mesmas coordenadas cx/cy/raio apos o translate do MascotAvatarView). |
| `ExclusiveBodyVariantsFX.kt` | 438 | Variacoes Exclusivas por Arquetipo (12 tipos) — cada mascote ganha apendices articulados e efeitos elementais proprios, sincronizados com a fase de respiracao/movimento (fase, em radianos, 0. |
| `FullBodyFilamentView.kt` | 181 | Visualizador de corpo completo 3D usando Google Filament com um modelo .glb humanoide articulado. |
| `GenderSystemReal.kt` | 93 | GenderSystemReal — fachada única de verdade para o gênero do mascote. |
| `GlobalArenaSocialCard.kt` | 254 | Card da Aba Nucleo: Ranking Global ao vivo, Criar/Entrar em Cla, Desafio PvP assincrono e Backup Zero-Knowledge na nuvem. |
| `LiveTelemetryCard.kt` | 82 | Card de telemetria ao vivo (FPS, memória, estado dos motores). |
| `MascotWeaponsAndMovesFX.kt` | 232 | O mascote SACa suas armas equipadas na mao e executa acrobacias espontaneas (pirueta, golpe de espada, disparo de energia, dança, malabarismo). |
| `MasterProgressionCard.kt` | 129 | Card de progressão: nível, patente, XP e conquistas auditáveis. |
| `OutfitAndArmorRenderer.kt` | 212 | Trajes reais desenhados sobre o tronco/ombros/peitoral do mascote. |
| `ProceduralGlbGenerator.kt` | 196 | Gerador de malha .glb procedimental em tempo de execução. |
| `SocialCommunityCard.kt` | 216 | Card da comunidade: mural, ranking e interação entre pilotos. |
| `WorkModesSelectorCard.kt` | 167 | Painel dos 9 Modos de Trabalho em 1 Toque: Ligar/Pausar + grade 3x3 (tocou, ativou na hora sem piscar). |

**13 arquivos · 2.599 linhas.**

### 3.6 Idioma — `configuracoes`

### 🌎 Configurações — `configuracoes`

Ponto único de textos e formatos por região.

| Arquivo | Linhas | O que faz (em português claro) |
| :--- | ---: | :--- |
| `GlobalLocalizationEngine.kt` | 60 | Textos e formatação por idioma/região (pt-BR como padrão). |

**1 arquivo · 60 linhas.**

### 3.7 Integrações externas — `services/external`

### 🔌 Serviços — `services.external`

Pontes com a nuvem/social; o app continua funcionando (offline) se a nuvem cair.

| Arquivo | Linhas | O que faz (em português claro) |
| :--- | ---: | :--- |
| `SocialMultiverseBridge.kt` | 100 | Gera ou recupera um ID único por aparelho (ex: PILOT-4F9A) para permitir multiusuários. |

**1 arquivo · 100 linhas.**

### 3.8 Recursos (fora do código)

| Recurso | Papel |
| :--- | :--- |
| `res/drawable/ic_launcher_custom.xml` | Ícone do app desenhado em vetor (nítido em qualquer tela, sem PNG borrado). |
| `res/xml/accessibility_service_config.xml` | Declara o serviço de acessibilidade (os "olhos e mãos" do mascote). |
| `res/xml/network_security_config.xml` | Trava de rede: HTTPS obrigatório; texto puro só em localhost. |
| `assets/*.glb` (8 modelos) | Corpos 3D reais (masculino/feminino × normal/ultra) usados pelo Filament. |
| `AndroidManifest.xml` | 14 permissões explícitas, 2 serviços, 2 receivers; `allowBackup=false`. |

---

## 4. Hub na nuvem — `nuvem_mcp_hub/`

O Hub é o "servidor de encontro": mantém o app vivo, guarda ranking/social, distribui comandos
para o EA do MetaTrader e serve o **Command Center** (painel web).

| Arquivo | O que faz |
| :--- | :--- |
| `cloud_copilot_hub.py` | API FastAPI completa: `/health`, `/api/live-snapshot`, `/mascote/fila`, `/comando`, `/social/*`, `/v7/*` (ranking, clãs, duelos, backup PQC, escudo MT5) + página do **Command Center v10.1**. |
| `multi_broker_router.py` | Roteia ordens/cotações entre corretoras e normaliza o formato para o app. |
| `puter_bridge.py` | Ponte com Puter.js: TTS e geração de imagem ilimitados e grátis (sem API key). |
| `quantum_hybrid_engine.py` | Raciocínio híbrido (superposição/paralelismo) usado nas respostas do Hub. |
| `Dockerfile` | Empacota o Hub para o Render (porta dinâmica, healthcheck). |
| `requirements.txt` / `requirements-heavy.txt` | Dependências leves (API) e pesadas (IA/quantum) separadas para o CI não ficar lento. |
| `.dockerignore` | Mantém a imagem enxuta (sem docs/builds). |

**Endpoints que o app usa de verdade:** `/health` (status + versão), `/api/live-snapshot`
(telemetria), `/mascote/fila` (comandos), `/comando` (ordens), `/v7/ranking` (ranking global).
**Painel:** `https://copilot-ultra-3d-hub.onrender.com` (Render Free — acorda em ~30–50 s).

---

## 5. Ponte MetaTrader 5 — `mt5-adapter-ea/`

| Arquivo | O que faz |
| :--- | :--- |
| `CopilotLiveBridge.mq5` | Expert Advisor que fica no terminal MT5 do PC: puxa a fila do Hub (`/heartbeat`, `/comando`) e executa as ordens enviadas pelo app. |
| `AdaptadorCopilot.mq5` | Adaptador de mercado: leitura de preços/volatilidade e normalização de símbolos. |
| `AdaptadorCopilot.log` | Log real de execução (evidência de teste). |
| `README.md` | Passo a passo de instalação do EA no MetaTrader. |

**Fluxo:** app → Hub (fila) → EA no PC → corretora → resultado volta ao Hub → app mostra.
**Escudo Econômico:** o calendário econômico gera aviso → Hub → EA reduz/fecha exposição.

---

## 6. Scripts de qualidade — `scripts/`

| Script | O que valida | Resultado atual |
| :--- | :--- | :--- |
| `stress_test_2000_cycles.py` | 2000 ciclos de vida sem estouro, corrupção ou travamento | **APROVADO_10_10** (6,9 s) |
| `doctor_copilot_360.py` | 7 checagens: instalação, serviço, RAM, resiliência e Hub | **7 OK · 0 avisos · 0 falhas** |
| `validar_cantos_e_tempos.py` | 15 regras de animação/cantos/tempos de UI | **15/15 OK** |
| `validar_dicionarios.py` | Textos, chaves e encoding (anti-mojibake) | **OK** (117 arquivos, 0 corrompidos) |
| `validate_100_percent_e2e.py` | E2E real contra o Hub (8 etapas) | requer `COPILOT_TOKEN` |
| `bateria_simulacao.py` / `smoke.py` | Simulação de uso e fumaça rápida | OK |
| `gerar_arvore_projeto.py` | Regenera o inventário `docs/ARVORE_DO_PROJETO.md` | OK |

**Portão de qualidade (antes de cada release):** rodar os 4 primeiros → `assembleRelease` →
instalar no aparelho → religar acessibilidade → validar no olho. Só então `git tag v*`.

---

## 7. CI/CD e deploy — `.github/workflows/`

| Workflow | O que faz |
| :--- | :--- |
| `build_android_apk.yml` | Em cada push em `main`: (1) instala deps do Hub e valida `import cloud_copilot_hub`; (2) compila APK release com JDK 17 + Gradle 8.7; (3) publica artifact; (4) se for tag `v*`, anexa o APK na Release com `softprops/action-gh-release`. |
| `keepalive.yml` | Pinga `/health` (e `/ai/health`) a cada 14 min para o Render Free não dormir. |

**Segredos usados:** `RELEASE_KEYSTORE_B64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`,
`CLOUD_HUB_TOKEN`, `CLOUD_HUB_URL`. Nenhum token fica no código ou em documentos.

---

## 8. Documentação — `docs/`

| Documento | Para que serve |
| :--- | :--- |
| `ARVORE_DO_PROJETO.md` | Inventário automático: **todo** arquivo com pacote, objetivo e tipos. |
| `ARQUITETURA_CAMADAS.md` | As 18 camadas tecnológicas com nível alcançado e o que melhorar. |
| `ESTADO_ATUAL_PROJETO.md` | Fonte da verdade do produto: o que funciona, o que falta, como buildar. |
| `COORDENADAS_AGENTES.md` | Divisão de trabalho entre os agentes (sem conflito de arquivos). |
| `CHECKLIST_RELEASE.md` | Passo a passo do release (build, instalação, tag). |
| `MANUAL_DEFINITIVO_V6.md` | Manual de uso completo. |
| `RELATORIO_PERFORMANCE.md` | Jank 79,9% → 11,87% e medições. |
| `SECURITY.md` (raiz) | Modelo de segurança e privacidade. |
| `RELATORIO_STRESS_2000_CICLOS.json` / `DIAGNOSTICO_DOCTOR_360.json` | Laudos versionados das baterias. |
| `CATALOGO_12_APARENCIAS.png` / `arena_previa_ao_vivo.png` | Evidência visual dos 12 corpos e da prévia ao vivo. |

---

## 9. Segurança — o que existe hoje

| Camada | Implementação real |
| :--- | :--- |
| **Senha da conta** | `PBKDF2WithHmacSHA256`, 120.000 iterações, sal aleatório de 16 bytes. Nunca texto puro. |
| **Cofre de segredos** | `CryptoVault` + `BrokerVault`: AES-256/GCM com chave no **Android Keystore**. |
| **Sessão** | `SessaoManager`: token aleatório criptografado (AES-256/GCM). |
| **Backup na nuvem** | **Zero-Knowledge**: o servidor recebe apenas o bloco cifrado (não consegue ler). |
| **Rede** | `network_security_config`: HTTPS obrigatório; cleartext só em `localhost`. |
| **Superfície do app** | `allowBackup="false"`; activities internas `exported="false"`; `BootReceiver` protegido por permissão. |
| **Backdoor** | `xp_debug` (porta de XP para terceiros) **removida**. |
| **Permissões** | 14 declaradas, todas justificadas por função real. |
| **Tokens** | Só em `local.properties`/variáveis de ambiente/Secrets do GitHub. Nunca em docs. |

*Pode melhorar:* `EncryptedSharedPreferences` para tokens, `StrictMode` em debug e **Play Integrity API**.

---

## 10. Maturidade por camada — onde já estamos no topo e onde dá para subir

> Legenda: **1–3** básico · **4–6** intermediário · **7–8** avançado · **9–10** estado da arte prático.

| # | Camada | Nível hoje | Teto com este projeto | O que falta para o topo |
| :-: | :--- | :-: | :-: | :--- |
| 1 | Interface (UI) | 7/10 | 10/10 | Migrar para **Jetpack Compose**; hoje é View nativa + design system. |
| 2 | Navegação & setores | **9/10** | 10/10 | Colapsáveis na aba Núcleo (Arena/Mercado já têm). |
| 3 | Estado & dados locais | 6/10 | 9/10 | **DataStore + StateFlow** (fonte única de verdade). |
| 4 | Renderização 3D híbrida | **9/10** | 10/10 | LOD dinâmico e pipeline único GLB. |
| 5 | Avatares & customização | **9/10** | 10/10 | Editor de traje/arma por peça. |
| 6 | Ciclo vital & autonomia | 8/10 | 9/10 | Aprendizado de rotina on-device. |
| 7 | Cérebro híbrido (IA) | 8/10 | 10/10 | **Modelo offline embarcado** (gemma-2b int4). |
| 8 | Voz & áudio | 8/10 | 10/10 | STT offline sempre disponível + wake word real. |
| 9 | Visão computacional | 6/10 | 8/10 | OCR estruturado por app e classificação visual de anúncio. |
| 10 | Memória & aprendizado | 7/10 | 10/10 | Embeddings on-device (TFLite + SentencePiece). |
| 11 | Progressão RPG | **9/10** | 10/10 | Eventos sazonais e histórico visual. |
| 12 | Social & multiplayer | 6/10 | 9/10 | Fila + retry/backoff e cache local com merge. |
| 13 | Mercado & MT5 | 8/10 | 10/10 | WebSocket de cotações + reconciliação EA ↔ app. |
| 14 | Segurança | **9/10** | 10/10 | Play Integrity + Keystore em tudo. |
| 15 | Resiliência | **9/10** | 10/10 | Teste de caos automatizado no CI. |
| 16 | Performance | 8/10 | 10/10 | Macrobenchmark, startup < 1 s, baseline profiles. |
| 17 | CI/CD & release | **9/10** | 10/10 | Release automática por commit em `main` (hoje só tag `v*`). |
| 18 | Qualidade & auditoria | **9/10** | 10/10 | E2E 8/8 rodando no CI com token. |

**Resumo honesto:** **8 camadas já estão em 9/10** (topo prático), 7 estão em 7–8/10 e 4 estão em 6/10.
O que separa o projeto de "10/10 absoluto" é **engenharia de plataforma** (Compose/DataStore/embeddings/Play Integrity),
não falta de produto.

---

## 11. Como explicar para qualquer pessoa

**30 segundos (usuário):**
> "É um mascote de IA que vive na tela do seu Android. Ele trabalha por você em 10 modos,
> sobe de nível como um RPG, te ouve pela voz, lembra do seu jeito e se conecta ao mercado.
> Funciona sem internet e volta sozinho se algo der errado."

**3 minutos (investidor/gestor):**
> "Temos um app Android nativo com 25 mil linhas, 120 arquivos, 14 motores de autonomia e
> renderização própria em Canvas + Filament. Ele resolve três dores: **produtividade** (automação
> assistida e segura), **engajamento** (RPG com progressão real) e **mercado** (MT5 ao vivo).
> A nuvem é opcional: o app funciona offline e a arquitetura é multiusuário. O CI compila e
> valida tudo a cada push, e temos 2000 ciclos de estresse aprovados + 7 checagens de saúde verdes."

**Técnico (CTO):**
> "Kotlin/Java, minSdk moderno, Filament 1.52 + MediaPipe GenAI + SceneView, design system próprio,
> overlay via `WindowManager` com serviço em foreground, acessibilidade para automação com guardas,
> Hub FastAPI no Render com fila de comandos, EA MQL5 para MT5. Segurança com PBKDF2/AES-GCM/Keystore,
> backup zero-knowledge. CI/CD com GitHub Actions e release por tag."

---

## 12. Glossário (para quem não é da área)

| Termo | Tradução simples |
| :--- | :--- |
| **Overlay** | Uma janelinha que flutua por cima dos outros apps. |
| **Serviço em foreground** | Programa do app que continua rodando com um aviso fixo na barra. |
| **Acessibilidade** | Recurso do Android que permite "ler a tela" e "tocar" por você — o app pede permissão. |
| **TTS** | Voz do celular que fala um texto. |
| **LLM** | Modelo de linguagem (a "inteligência" que conversa). |
| **Filament** | Motor 3D do Google usado para o corpo do mascote. |
| **EA (Expert Advisor)** | Robô que roda dentro do MetaTrader 5. |
| **Zero-Knowledge** | O servidor guarda seu backup, mas não consegue ler. |
| **CI** | Robô que compila e testa o projeto a cada alteração. |
| **APK** | O arquivo que você instala no celular. |

---

## 13. Checklist de entrega do projeto

- [x] Código organizado em 7 camadas, com nomes claros.
- [x] 4 abas sem duplicação de função (Núcleo · Arena · Mercado · Ajustes).
- [x] Onboarding em 4 passos com prévia ao vivo.
- [x] 12 corpos distintos, sem círculos/ovais (evidência em `docs/CATALOGO_12_APARENCIAS.png`).
- [x] Gênero real nos dois sentidos.
- [x] Ciclo de vida com renascimento e legado.
- [x] Vozes embutidas + personalizadas na UI (34 disponíveis no teste).
- [x] Hub v10.1 online e CI verde.
- [x] 2000 ciclos de estresse + Doctor360 7/7 + 15/15 + dicionários OK.
- [x] Documentação de entrega (este arquivo + `ARVORE_DO_PROJETO.md` + `ARQUITETURA_CAMADAS.md`).
- [ ] Modelo offline embarcado (roadmap #1 de IA).
- [ ] Release automática por commit em `main` (hoje só por tag).
- [ ] E2E 8/8 automático no CI.

---

*Documento de entrega do Copilot Ultra 3D System. Se algo aqui divergir do código, o código manda.*
