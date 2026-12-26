# ARQUITETURA E MÓDULOS — COPILOT ULTRA 3D SYSTEM

## 1. Visão Geral da Arquitetura
O **Copilot Ultra 3D System** utiliza uma arquitetura modular híbrida (Kotlin + Java) projetada para operar de forma autônoma 24/7 no Android sem depender de servidores pagos ou chaves de API proprietárias. O projeto consiste em 75 arquivos organizados em 11 categorias lógicas, totalizando aproximadamente 40,000 linhas de código.

## 2. Pilares de Execução

### 2.1 Camada de Sobrevivência (`AutopilotEngine` + `Supervisor24h`)
Esta camada garante que o sistema continue rodando mesmo diante das restrições de bateria do Android. Funciona através de:
- **Foreground Service** com notificação persistente ("Copilot ativo")
- **tick()** executado a cada 2 segundos, verificando condições de pausa
- **Supervisor24h** — watchdog que monitora saúde do ciclo e dispara *Auto-Revive* se o ciclo parar inesperadamente
- Previne encerramento pelo modo *Doze* do Android, garantindo continuidade 24/7

### 2.2 Camada Visual Flutuante (`MascotOverlayService`)
Responsável pela janela flutuante sobre outros aplicativos, gerenciando:
- **SYSTEM_ALERT_WINDOW** — permissão de "aparecer sobre outros apps"
- Alternância dinâmica entre **captura de gestos** (`MascotInteractionController`) e **touch pass-through** (modo LIVRE, onde toques passam por cima para apps de música/vídeo)
- Evita que a janela do mascote bloqueie cliques em YouTube, música, navegador

### 2.3 Motor Gráfico Leve (`MascotAvatarView` + `MascotParticleView`)
Renderização nativa em `Canvas` Android com:
- Curvas de Bézier para movimento suave do mascote
- Partículas 2D (estrelas, corações, fogo, confete)
- Integração externa gratuita via `PollinationsFree` (imagens/vozes/3D sem chave de API)
- Motor visual leve — sem dependência de Unity/Unreal, consome pouca RAM

### 2.4 Cofre de Segurança (`CryptoVault`)
Derivação de chaves via **PBKDF2** combinada com criptografia autenticada **AES-256/GCM** para proteção de:
- Credenciais de login (AccountManager)
- Dados de corretoras (BrokerVault)
- Sessão persistente e memória local
- Arquivos de backup criptografado

## 3. Ciclo de Vida e Resets

### 3.1 Fuso Horário Oficial
- **America/Sao_Paulo** (Horário de Brasília)
- Todos os contadores e resets seguem este fuso oficial

### 3.2 Reset Diário (`00:00` — Fuso America/Sao_Paulo)
- Reinicia metas diárias no `MissionEngine`
- Consolida o progresso dos 7 domínios no `CicloVida`
- Contadores de ações/recompensas/fechamento de anúncios zeram
- Missões se renovam sozinhas automaticamente

### 3.3 Modo Secreto Ultra
- **Ativação:** Sequência temporizada de **8 toques (1.4s cada)** no canto inferior esquerdo
- **Controller:** `SecretUnlockController` — detecta o padrão e alterna entre `Normal` e `Ultra_SECRET`
- **Efeitos visuais:** Animação de transformação no mascote
- **Efeitos de áudio:** Voz "Modo Ultra ativado"
- **Configuração:** `CopilotSettings.modoUltra = true/false`

## 4. Dependências entre Módulos

```
Camada Base (core.security, configuracoes, arquivos.java)
    ↓ — pode ser importada por todo o projeto
Camada de Domínio (domain.rpg, data.memory)
    ↓ — consome apenas a Camada Base
Camada de Execução (automation.engine, services.external)
    ↓ — orquestra tarefas em segundo plano
Camada de Apresentação (overlay.mascot, ui.design)
    ↓ — apenas observa estados e renderiza alterações visuais
```

## 5. Mapa de Pacotes (Hierarquia de Compilação)

| Pacote | Responsabilidade | Arquivos-Chave |
|--------|------------------|----------------|
| `core.security` | Criptografia, cofre, sessão e desbloqueio secreto | `CryptoVault.kt`, `AccountManager.kt`, `SecretUnlockController.kt`, `SessaoManager.kt` |
| `overlay.mascot` | Janela flutuante, física Bézier, estados e partículas | `MascotOverlayService.kt`, `MascotVisualEngine.kt`, `MascotPresenceController.kt` |
| `domain.rpg` | Progressão, classes, inventário e tipos de corpo | `MascotRpgEngine.kt`, `MascotWardrobe.kt`, `TiposMascote.java`, `GeneroMascote.java` |
| `automation.engine` | Ciclos 24/7, watchdog, accessibility e modos de trabalho | `AutopilotEngine.kt`, `Supervisor24h.kt`, `CopilotAccessibilityService.kt`, `CicloTrabalho.kt` |
| `data.memory` | Persistência de conhecimento, missões e histórico | `LivingMemory.kt`, `MissionEngine.kt`, `MemoriaPorApp.kt`, `BibliotecaConhecimento.kt` |
| `services.external` | APIs de clima, mercado financeiro, TTS e IA gratuita | `ClimaTempo.kt`, `MarketData.kt`, `TechnicalAnalysis.kt`, `PollinationsFree.kt` |
| `ui.design` | Design System, gráficos e renderização do avatar | `CopilotDesignSystem.kt`, `MascotAvatarView.kt`, `MiniChartView.kt`, `MascotArte.java` |
| `configuracoes` | Todas as preferências do usuário | `CopilotSettings.kt`, `ConfiguracaoApps.kt`, `ModosTrabalho.kt` |
| `arquivos.java` | Dados estruturados de apoio | `GeneroMascote.java`, `TiposMascote.java`, `MascoteArte.java` |

## 6. Fluxos de Dados Principais

### Fluxo 1: Login e Persistência
```
LoginActivity → AccountManager → CryptoVault → SharedPreferences
│                                       │
│                                       └→ Sessão persistente salva
│
└→ Verifica credenciais → Sessão válida → MainActivity carregada
```

### Fluxo 2: Auto-Ciclo 24/7
```
AutopilotEngine → CicloTrabalho.tick() (2s)
│                                       │
│                                       └→ Verifica condições (pausa, modo, missões)
│                                       │
│                                       └→ Supervisor24h verifica saúde
│                                       │
│                                       └→ Auto-Revive se ciclo parado
│                                       │
│                                       └→ Notificação foreground service
```

### Fluxo 3: Modo Secreto (8 toques)
```
Usuário toca canto inferior esquerdo 8x (1.4s cada)
│
│                                       │
│                                       └→ SecretUnlockController.registerTouch()
│                                       │
│                                       └→ Alterna Normal ↔ Ultra_SECRET
│                                       │
│                                       └→ Visual: animação transformação
│                                       │
│                                       └→ Audio: voz "Modo Ultra ativado"
│                                       │
│                                       └→ Config: CopilotSettings.modoUltra = true/false
```

### Fluxo 4: Modo Livre (pass-through)
```
Modo LIVRE ativado
│
│                                       │
│                                       └→ MascotOverlayService.setTouchPassThrough(true)
│                                       │
│                                       └→ Toques passam por cima para app de baixo
│                                       │
│                                       └→ Mascote observa sem tocar
│                                       │
│                                       └→ TTS calado, wake-word desativado
```

### Fluxo 5: Missões e Progresso
```
MissionEngine registrar missão
│                                       │
│                                       └→ LivingMemory acumulado
│                                       │
│                                       └→ MemoriaPorApp atualizado
│                                       │
│                                       └→ MainActivity card de progresso atualizado
│                                       │
│                                       └→ XP computado no MascotGamerProgression
│                                       │
│                                       └→ Nível sobe → Skin troca → Atributos sobem
```

### Fluxo 6: Áudio, Comandos de Voz e Dados Externos
```
WakeCommandDispatcher ──► SmartAudioCopilotEngine ──► CopilotVozes (60+ personas)
                                     │
                 ┌───────────────────┼───────────────────┐
                 ▼                   ▼                   ▼
           ClimaTempo.kt       MarketData.kt      PollinationsFree
           (Open-Meteo)     (Binance/Yahoo/FX)   (IA Imagens/Voz/3D)
                                     │
                                     ▼
                            TechnicalAnalysis.kt
                            (suportes/resistências)
```

## 7. Pontos Críticos de Estabilidade Android

### 7.1 Sobrevivência em Segundo Plano (Doze Mode)
Os módulos **AutopilotEngine.kt** e **Supervisor24h.kt** necessitam rodar via **Foreground Service com notificação persistente**. Caso contrário, o sistema operacional encerrará os ciclos 24/7 em poucos minutos para economizar bateria.

**Solução:** O `CicloTrabalho.kt` utiliza `startForegroundService()` com notificação de "Copilot ativo" que permanece visível mas não intrusiva.

### 7.2 Gerenciamento de Toques no Overlay
No **MascotOverlayService.kt**, a alternância entre `FLAG_NOT_TOUCHABLE` (touch pass-through) e a captura de gestos (`MascotInteractionController.kt`) deve ser feita dinamicamente. Isso evita que a janela transparente do mascote bloqueie cliques em outros aplicativos da tela (YouTube, música, navegador).

**Solução:** O sistema verifica o modo atual - em LIVRE, os toques passam por cima; em outros modos, o mascote captura os toques.

### 7.3 Nomenclatura Padronizada
Arquivos devem manter a extensão correspondente (.kt para Kotlin, .java para Java) para organização dos pacotes e leitura de erros de compilação.

### 7.4 Interoperabilidade Kotlin e Java
Os arquivos base em Java (`GeneroMascote.java`, `TiposMascote.java`, `MascoteArte.java`) funcionam nativamente com Kotlin. Recomenda-se usar anotações como `@JvmStatic` ou manter os Enums simples para evitar excesso de código de conversão.

## 8. Próximos Passos Recomendados
1. Configurar `AndroidManifest.xml` e Permissões (SYSTEM_ALERT_WINDOW, BIND_ACCESSIBILITY_SERVICE, FOREGROUND_SERVICE, REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
2. Construir a Base de Segurança e Dados (implementar `CryptoVault.kt` e `CopilotSettings.kt` primeiro)
3. Levantar o Overlay Básico (`MascotOverlayService.kt` exibindo apenas `MascotAvatarView.kt` com arraste simples)