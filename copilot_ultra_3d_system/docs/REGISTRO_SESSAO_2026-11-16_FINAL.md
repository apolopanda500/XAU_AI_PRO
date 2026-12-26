# Registro de Sessão — 16/11/2026 (fechamento v9.6.2 / v9.7.0)

> Documento de memória da sessão: decisões, correções aplicadas, medições, estado atual e pendências.
> Complementa `ESTADO_ATUAL_PROJETO.md`, `RELATORIO_PERFORMANCE.md`, `CHECKLIST_RELEASE.md` e `DIAGNOSTICO_COMPLETO_HUB.md`.
> **Se algo aqui conflita com o código, o código manda.**

---

## 1. Objetivo da sessão
Evoluir o Copilot Ultra 3D para um produto polido e operacional: nuvem colada ao mascote, movimentos suaves e humanos, cantos unificados, gestures multi-toque, microfone apenas manual, UI limpa, dicionários íntegros e Release pública no GitHub.

---

## 2. Correções aplicadas (por frente)

### 2.1 Janela única / nuvem / cantos
- `MascotOverlayService.kt`: `LinearLayout` vertical único — nuvem (topo) + `corpoContainer` (avatar/HUD) na mesma janela; `bottomMargin = -36dp` encosta a nuvem na cabeça; compensação de altura sem pular; limites `coerceIn` aplicados.
- Cantos unificados: **um único** modo (`minimalMode` + `minimalCorner` 0..3). Removidos `modoApenasRostoEscondido`, `desenharApenasCabecaERosto`, o peek paralelo e as SpringAnimations de posição.
- Trava: `darUmPasseio`, `wakeUpAndRoam`, `flyToAndTouch`, emojis periódicos e bolhas automáticas **bloqueados quando minimizado** — só o humano solta (toque/arraste).
- `MascotPresenceController`: movimento via `onMoverSuave` → `SmoothMascotMotionController`; borda mantém ~42% visível.
- `drawMinimalFace`: recorte único preservando os olhos nos 4 cantos; halo em shader cacheado.

### 2.2 Movimento / performance
- `SmoothMascotMotionController.kt`: dono único da posição; curva **Quintic Ease-In-Out** (`interpolacaoQuinticHumana`), duração proporcional à distância em ritmo humano (3,2–6,5 s, ~140 px/s), **subpixel** via `translationX/Y` da view; `updateViewLayout` só quando o pixel inteiro muda.
- Resultado medido: **~59 → 4 chamadas de updateViewLayout em 5 s em repouso**.
- `MascotAvatarView.kt`: `LAYER_TYPE_HARDWARE`, shaders cacheados, ciclo vital com delta-time.
- `MascotReactionHudView.kt`: anel de base (oval dourada/vermelha) removido; partículas com decaimento de 3 s.
- `NextGenSilhouetteRenderer.kt` / `ExclusiveBodyVariantsFX.kt`: ovais, auras e círculo rúnico removidos.

### 2.3 Gestos do mascote (`MascotInteractionController.kt`)
Janela de **320 ms no ACTION_UP** (fora do `GestureDetector`, que suprime `onSingleTapConfirmed` no duplo toque):

| Gesto | Ação |
|---|---|
| 1 toque | Restaura do canto ou reação + `DANCINHA_VITORIA` |
| 2 toques | 🎙️ Push-to-talk (`audioEngine.listenOnceManual()` — não exige voz ativada nem prefixo "mascote") |
| 3+ toques | ⚡ `GOLPE_ESPADA` + interação especial |
| Toque longo | Minimiza no canto mais próximo |

- Gatilho secreto de 8 toques **removido**; `hopToque` virou efeito visual (sem mexer na janela).
- **Microfone**: wake-word contínuo desativado no serviço (`wakeWordAtivo = false`, `stopWakeWord()`, watchdog apenas desliga). `vozAtiva` é ligada automaticamente pelo duplo toque; `liberarParaEscutaManual()` impede que uma fala em andamento bloqueie o mic.
- Validação no aparelho: **14 s sem nenhum log de reconhecimento automático**; 2 toques → bolha "🎙️ Ouvindo você... fale agora." ✅

### 2.4 UI limpa
- Gerenciador de modos duplicado removido; restou `MODO DE TRABALHO AUTOMÁTICO` (10 modos com 🎮 Gamer).
- Card manual `CONFIGURAR APPS POR MODO` removido (detecção automática).
- `ActivityCenterCard` substitui o terminal de logs.
- Servidor MCP/tokens ocultos (Ultra Secret); `CONEXÕES REAIS` oculto na Mercado.
- Botões duplicados da Núcleo removidos (só `CONTROLE RÁPIDO`).
- Botão do Modo Ultra no **rodapé da Arena & Ajustes**, com debounce de 600 ms; `uiModePill` virou indicador (sem clique).
- `LoginActivity` padronizada com `CopilotDesignSystem.createButton`.
- Mascote nasce no canto inferior direito (não cobre a grade de modos).

### 2.5 Textos / dicionários
- Mojibake (UTF-8 lido como cp1252) reparado em `MascotOverlayService.kt`, `MascotVisualEngine.kt` e `MascotWardrobe.kt` (oval/restauração).
- `validar_dicionarios.py`: 63 entradas, 126 chaves, 0 corrompidos/duplicados/vazios.
- `validar_cantos_e_tempos.py`: **15/15 OK** (aceita `interpolacaoQuinticHumana` como smootherstep).

---

## 3. Medições (R9XY1016R6V)

| Métrica | Antes | Depois |
|---|---|---|
| `updateViewLayout` em 5 s (repouso) | ~59 | **4** |
| Janky frames (`gfxinfo framestats`) | 79,90% | **15,70%** (152/968) |
| 90th percentile | 73 ms | **44 ms** |
| 95th percentile | 81 ms | **69 ms** |
| GPU frame time | 3–5 ms | 2–3 ms (saudável) |
| RAM (Doctor360) | 132,6 MB | **~99–115 MB** |
| Doctor360 | — | **7 OK / 0 avisos / 0 falhas** |
| Mic automático em 14 s | acontecia | **0 ocorrências** |

**Meta ainda não atingida:** jank < 10% e p90 < 16 ms. Gargalo restante é UI thread/CPU (backup PQC periódico + reconstrução de abas), não GPU.

---

## 4. Estado atual do repositório

- **HEAD:** `19bc4a3` — `fix(mic): desativa wake-word automatico; microfone apenas por duplo toque`
- **origin/main:** sincronizado.
- **Tags:** `v9.7.0-silk-motion` (remote, **sem Release publicada**), `v9.6.2` (**Latest**), `v9.6.0`, `v9.5.0`, `v9.3.0-auto-apps`, `v9.2.0-unified-window`, `v9.1.0-smart-modes`, `v8.1.0-living-soul`, `v7.0.0`, v6.x.
- **Releases:** Latest = `v9.6.2` (APK anexado, 88,3 MB, SHA-256 `05712865…221048a`).
- **CI:** workflow `Build Android Mascot APK & Validate Hub` — últimos runs em `main` concluídos com sucesso.
- **Working tree:** limpa (somente `.idea/` e screenshots `docs/*.png` untracked, preservados).

---

## 5. Pendências / próximos passos

1. **Publicar Release da tag `v9.7.0-silk-motion`** (tag já no remoto, mas `gh release view` retorna "release not found") — disparar o workflow ou criar a Release manualmente com o APK final.
2. **FPS:** reduzir jank de 15,7% para < 10% e p90 de 44 ms para < 16 ms. Causa provável: backup PQC a cada ~5 min e reconstrução de abas (`recarregarAba*`).
3. **Peek/cantos ao vivo:** código validado estaticamente (15/15) e por captura parcial; falta	teste manual completo dos 4 cantos no aparelho.
4. **E2E 8/8:** última homologação antes das v9.x; rodar `validate_100_percent_e2e.py` com `COPILOT_TOKEN` do Render.
5. **Refactor de dívida:** `MascotOverlayService.kt` >1300 linhas e `MainActivity.kt` ~2800 linhas; dividir em módulos.
6. **120 Hz:** não desbloqueado (`preferredRefreshRate`/`setFrameRate` da proposta v10 não aplicado); hoje o alvo é 60 FPS estável.
7. **Telas legadas** (Dashboard/History/Onboarding) fora do padrão visual.
8. **Disco C:** já chegou a 0 bytes livres no passado — monitorar antes de builds longos.

---

## 6. Comandos úteis

```powershell
# Build / instalação
cd android-mascot-app
$env:JAVA_HOME = "C:\Users\Micro\AppData\Local\Temp\opencode\jdk17\jdk-17.0.13+11"
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
.\gradlew.bat assembleRelease
adb -s R9XY1016R6V install -r app\build\outputs\apk\release\app-release.apk
adb -s R9XY1016R6V shell monkey -p com.seuprojeto.copilot -c android.intent.category.LAUNCHER 1

# Validadores
python scripts\validar_cantos_e_tempos.py
python scripts\validar_dicionarios.py
python scripts\doctor_copilot_360.py
adb -s R9XY1016R6V shell dumpsys gfxinfo com.seuprojeto.copilot framestats

# Release (só tags v* publicam APK)
git tag -a v9.7.1 -m "Copilot Ultra 3D System v9.7.1"
git push origin v9.7.1
gh run list --limit 3
gh release list --limit 5
```

**Hub:** `https://copilot-ultra-3d-hub.onrender.com` (Render Free — dorme, acorda em ~50 s na primeira requisição).
**Token:** manter `COPILOT_TOKEN` = Hub ApiToken = Android `CLOUD_HUB_TOKEN`; **nunca commitar**.

---

## 10. Atualização final — Play de vídeos e comandos de voz (commit `2d2946d`)

**Causa raiz do "não apertava o Play":**
1. `WatchToEarnEngine.isPermitido()` tinha `"play"` na lista de botões **proibidos** — qualquer botão Play era ignorado.
2. `WatchToEarnEngine.isContextoAlvo()` só aceitava uma lista fixa de 5 pacotes.
3. `CopilotAccessibilityService` só chamava `tryAdvance()` quando o turno estava **parado** (`!CicloTrabalho.ativo`).
4. `ModosTrabalho.permiteTarefas()`/`podeAgirNaTela()` ignoravam o `SmartWorkModesEngine` (modo 1-toque "Executor"), então com o modo clássico em LIVRE nenhuma ação de tela acontecia.

**Correções aplicadas:**
- `play`, `reproduzir`, `play agora` passaram para a lista de botões **permitidos** (mantidos bloqueados: instalar/baixar/comprar/jogar/play store).
- Contexto-alvo ampliado: apps de vídeo/recompensa detectados por `TarefasAutomaticas.appAlvo()` ou por heurística de pacote.
- Automação de recompensas agora roda **também com o turno ativo**.
- `ModosTrabalho` consulta `SmartWorkModesEngine.modoAtivo` — selecionar **Executor / Piloto Integral / Gamer** habilita ações de tela.
- `WakeCommandDispatcher.tapPlayNaTela()`: comando de voz "play/assistir/tocar música" **aperta o botão Play visível** via acessibilidade (ACTION_CLICK ou toque físico no centro do botão), com fallback para tecla de mídia.
- Frases de mídia ampliadas: `tocar`, `ouvir música`, `colocar música`, `iniciar música`, `ver vídeo`, etc.
- Push-to-talk mostra a frase reconhecida na bolha (`🎙️ "..."`), facilitando diagnosticar comandos não executados.

**Validação:** build `:app:assembleRelease` OK, instalado no `R9XY1016R6V` sem crash, validadores 15/15 e Doctor360 7/7. A execução da fala real depende do usuário falar no aparelho (não automatizável via ADB).

---

## 11. Correção final do Play ao vivo (commit `9c9edfd`)

Teste real no YouTube (`app.morphe.android.youtube`) com modo **Executor** ativo:
- **Causa do clique inútil:** o motor encontrava o nó **"Player de vídeo"** (container do player, `content-desc`) e achava que era o botão Play, porque o matcher aceitava `contains("play")`.
- **Correção:** matcher exige **verbo de ação** (`play` exato / `play ...`, `reproduzir...`, `assistir...`, `ver vídeo`), rejeitando containers como "Player de vídeo".
- **Loop dedicado de 3 s** no `CopilotAccessibilityService` (`tarefasLoop`) garante varredura mesmo sem eventos de acessibilidade (pausar por tecla de mídia não gera `WINDOW_CONTENT_CHANGED`).
- Instrumentação via `Log.d("TAREFAS_LOOP", ...)` permite diagnosticar `permite`, `pkg`, `pausa`, `claim`, `tarefa` e `tryAdvance`.
- **Validação no aparelho:** vídeo pausado → em segundos o Copilot apertou o Play e a reprodução voltou (captura `play_final.png` / `volta_play.png`). 15/15 validadores e Doctor360 7/7.

**Atenção operacional:** o `am force-stop` do app desliga a acessibilidade no Android (`accessibility_enabled=0`); reativar com:
```
adb shell settings put secure enabled_accessibility_services com.seuprojeto.copilot/.CopilotAccessibilityService
adb shell settings put secure accessibility_enabled 1
```
