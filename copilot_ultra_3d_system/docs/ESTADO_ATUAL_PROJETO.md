# Copilot Ultra 3D System — Estado Atual do Projeto (16/11/2026)

> Documento vivo. Atualizado a cada release. **Se algo aqui conflita com o código, o código manda.**
> Última atualização: **v10.1.0** (4 abas · ciclo de vida com renascimento · onboarding premium · 12 aparências sem círculos · hub v10.1).

---

## 1. Visão geral

**Copilot Ultra 3D System** é um ecossistema composto por:
- **Android 3D overlay** (`android-mascot-app`, Kotlin, Package `com.seuprojeto.copilot`) — mascote flutuante, overlay always-on-top, Filament/3D (legado), Canvas custom renderer, IA offline/online híbrida.
- **Cloud MCP Hub** (`nuvem_mcp_hub/cloud_copilot_hub.py`, FastAPI, Render Free) — `/health`, `/api/live-snapshot`, `/mascote/fila`, `/comando`, `/social/*`, `/v7/*` (ranking/clãs/duelos/backup PQC/escudo MT5).
- **MetaTrader 5 EA** (`mt5-adapter-ea/CopilotLiveBridge.mq5`) — ponte de ordens (app → Hub → EA → MT5).
- **Command Center Web** em `https://copilot-ultra-3d-hub.onrender.com`.

**Dev / autor:** Henrique De Carvalho — `rickjax123@gmail.com` · WhatsApp +55 (21) 98315-8911

---

## 2. Mapa rápido das telas (4 abas + login + overlay)

| Tela | Conteúdo |
|---|---|
| **LoginActivity** | ENTRAR / CRIAR CONTA · chips "Salvar login por N dias" · "Manter conectado" · botão ENTRAR · sessão salva aparece quando existe (session restore) |
| **Aba ⚡ NÚCLEO** | Modos de Trabalho · Controle Rápido (🎭 Mascote · ▶/⏸ Turno · 🎙️ Falar) · Jornada do Piloto (1–25) · Tarefas Autônomas · Detecção Automática de Apps · Central de Atividades · Chat com Copilot · Comunidade · Arena Global |
| **Aba ⚔️ ARENA** | Sexo & Gênero · 12 Corpos (aplicação direta por toque) · 9 Paletas · 10 Classes · 8 Trajes · Voz & Personalidade · Missões & Metas · Memória Viva |
| **Aba 📈 MERCADO** | OPERAÇÃO MT5 · OPERADOR & HUB · COTAÇÕES UNIVERSAIS · GRÁFICO OPERACIONAL · CALENDÁRIO ECONÔMICO · NOTÍCIAS · SETUP DA IA · 🛑 EMERGÊNCIA GLOBAL |
| **Aba ⚙️ AJUSTES** | MASCOTE (chips Pequeno/Padrão/Grande + card de vida do mascote) · CONTA & SEGURANÇA · VOZ & BACKUP · BATERIA & 24/7 · MODO TESTE · PRIMEIRO ACESSO (refazer onboarding) · MODO ULTRA |
| **Onboarding (4 passos)** | Boas-vindas com prévia ao vivo do mascote → Gestos → Permissões (5 itens com status ao vivo) → Concluir → ENTRA NO COPILOT |
| **Overlay** | Mascote flutuante (12 aparências, ciclo de vida, arma, acenos) · nuvem de pensamento na mesma janela · HUD de partículas · ciclo vital 24h |

---

## 3. Gestos do mascote (MascotInteractionController.kt)

| Gesto | Ação |
|---|---|
| **1 toque** | Restaura da borda (se minimizado) ou reação rápida (DANCINHA_VITORIA) |
| **2 toques** | 🎙️ **Push-to-Talk** — abre o microfone UMA vez (`listenOnce()`) |
| **3+ toques** | ⚡ Interação especial (GOLPE_ESPADA + `onInteracaoEspecial`) |
| **Toque longo** | Minimiza no canto mais próximo (rosto espiando) |
| **Arrastar** | Move o mascote livremente; soltar encostado na borda 25dp → minimiza no canto |

**Regra de ouro do microfone (final):** ele **só** abre com **2 toques no mascote** (push-to-talk), ouve **uma vez**, executa e fecha. **Nunca** aparece sozinho. O duplo toque habilita `vozAtiva` automaticamente e chama `liberarParaEscutaManual()`. O wake-word contínuo foi **desativado no serviço** (`wakeWordAtivo = false`, `stopWakeWord()`, watchdog só desliga) — validado: **14 s sem nenhum reconhecimento automático**. Voz desligada por default no app (`vozAtiva = false`).

**Removido nesta sessão:** gatilho secreto de 8 toques (eliminava a possibilidade de ativar Ultra por acidente).

---

## 4. Releases publicadas (GitHub Releases)

| Tag | Conteúdo |
|---|---|
| v1.0.0 → v2.0.0 | Base histórica |
| v6.0.0-global / v6.0.1-global | Hub v5.0, Android v6, auto-release |
| v6.1.0 | Polimento UI (loops de animação, bolha 6s, toggle Ultra) |
| v7.0.0 | Escudo MT5, backup PQC, ranking, clãs, duelos, Wear OS, endpoints `/v7/*` |
| v8.1.0-living-soul | Ciclo vital 24h + clima/cotações + animações ancoradas |
| v9.1.0-smart-modes | 9 modos de trabalho em 1 toque |
| v9.2.0-unified-window | Nuvem e mascote irmãos na mesma janela |
| v9.3.0-auto-apps | Detecção e aprendizado automático de apps por modo (PackageManager) |
| v9.5.0 | Ranking em tabela real, MT5 completo na aba Mercado, logs → CentralEventHub |
| v9.6.0 | (Cantos únicos + trava de passeio) |
| v9.6.2 | Gestos 1/2/3 toques + Modo Ultra no rodapé da Arena + debounce 600ms |
| v9.7.0-silk-motion | Curva Quintic Ease-In-Out, velocidade 140px/s, VSYNC Choreographer |
| v10.0.0 / v10.0.0-final | 4 abas, gênero real, IA online sempre viva |
| v10.0.1 / v10.0.2 | Onboarding premium, ciclo vital com almoço/jantar, hardening de manifesto |
| v10.1.0 | Ciclo de vida com renascimento, 12 aparências sem círculos, hub v10.1 |

**Pipeline:** push em `main` → CI `Build Android Mascot APK & Validate Hub` (validate-hub-python + build-android-release) → **Release só com tag `v*`** (workflow `softprops/action-gh-release` com `contents: write`).

---

## 5. O que funciona (validado no aparelho R9XY1016R6V)

- App abre e renderiza as **4 abas** (Núcleo / Arena / Mercado / Ajustes)
- Onboarding em 4 passos com prévia ao vivo do mascote e checklist de permissões (percorrido do início ao fim no aparelho)
- Troca de gênero real nos dois sentidos (Masculino ↔ Feminino) com mudança visual do mascote
- 12 aparências aplicadas por toque, sem círculos/ovais em volta do corpo
- Ciclo de vida do mascote (filhote → jovem → adulto → maduro → sábio) com renascimento e legado, resumo visível em Ajustes
- Mascote flutua com ciclo vital 24h (acordar, trabalhar, descansar, dormir)
- Controle Rápido (🎭 Mascote / Turno / 🎙️ Falar) e Central de Atividades recebendo todos os avisos
- Jornada do Piloto (barra 1–25) e XP real
- Ranking Global ao vivo (`/v7/ranking`) e Operação MT5 (● Conectado — fila 0)
- Cotações UNIVERSAIS ao vivo, calendário/notícias/setup colapsáveis
- Missões com XP real, backup PQC, detecção automática de apps
- Voz: 2 toques → microfone abre **uma vez** (`listenOnce()`); "play" por voz em apps de vídeo/música
- Chips Pequeno/Padrão/Grande com fundo próprio e sem sobreposição (Ajustes)

---

## 6. PENDÊNCIAS / O QUE NÃO ESTÁ VALIDADO

| Item | Status | Notas |
|---|---|---|
| **FPS real / 60 FPS** | ⚠️ Não medido | Shaders e paths cacheados no `NextGenSilhouetteRenderer`; falta medir com `dumpsys gfxinfo` |
| **Peek / rosto espiando na borda** | ⚠️ Código existe, não validado ao vivo | `MascotOverlayService.alternarMinimizarNaBorda()` |
| **E2E 8/8 com token do Render** | ⚠️ Depende de `COPILOT_TOKEN` | Rodar `python scripts\validate_100_percent_e2e.py` com o token do Render no ambiente |
| **Release automática por commit em `main`** | ❌ Não existe | Só tag `v*` gera release; commits em main geram artifact |
| **Aba Núcleo ainda longa** | ⚠️ | Modos + controle + jornada + tarefas + detecção + chat + social + arena |
| **Colapsáveis na aba Núcleo** | ❌ Não feito | Arena e Mercado já têm colapsáveis |
| **Colapsáveis na aba Arena** | ✅ Feito | `collapsibleOf(...)` em Voz, Conta, Mascote, Bateria, Modo Teste, Primeiro Acesso |
| **Circulos/ovais nos mascotes** | ✅ Resolvido (v10.1) | Oval do astronauta → visor, anel planetário removido, arco do samurai 140°, `desenharCirculoRunicoOuPortal` não é mais chamado |
| **Gênero real** | ✅ Resolvido | `GenderSystemReal` troca corpo/visual nos dois sentidos |
| **Onboarding premium** | ✅ Resolvido | 4 passos com prévia ao vivo; percorrido no aparelho |
| **Chips Pequeno/Padrão/Grande** | ✅ Resolvido | `createChoiceChip` força fundo próprio (`backgroundTintList = null`, sem elevação) |
| **Ciclo de vida com renascimento** | ✅ Resolvido | `MascotLifeCycle` (5 fases + geração + legado) |
| **Armas (MascotWeaponsAndMovesFX)** | ✅ Redesenhada | Lâmina de plasma fina; arma só renderiza com raio ≥ 34f |
| **Mojibake residual** | ✅ Verificado 0 | Varredura por U+FFFD em docs e hub |
| **Dupla ativação de voz** | ✅ Corrigido | `vozAtiva` default OFF; escuta só no duplo toque |
| **`SmartAudioCopilotEngine` fora do commit** | ✅ Commitado | Guard de `wakeWordAtivo` já versionado |
| **Backup/Restaurar PQC com conta nova** | ⚠️ Código pronto | Falta testar salvar num aparelho limpo e restaurar em outro |

---

## 7. Problemas conhecidos / dívidas técnicas

1. **Disco C: quase cheio** — já chegou a **0 bytes livres** (quebrou o build e apagou `MarketData.kt`). Hoje ~7,7 GB livres. **Atenção**: `git` e builds podem corromper arquivo aberto se o disco encher de novo.
2. **Mascote sobrepõe cards** — o overlay é sempre por cima; em algumas posições cobre texto da aba Núcleo. **Parcialmente mitigado** (spawn no canto inferior direito), mas o mascote passeia pelo centro.
3. **`MascotOverlayService.kt` cresceu demais** (>1300 linhas) — lógica de áudio, overlay, nuvem, MT5, social, ciclo vital, autonomia tudo junto. **Refactor recomendado** em módulos.
4. **`MainActivity.kt` ~2800 linhas** — abas e lógica de UI misturadas; difícil manter.
5. **Dead code** — `txtStatus*`, `atualizarStatusPainel`, `atualizarAppsELogs`, `telaRefresher` parcialmente podados; ainda há referências órfãs.
6. **Duplicação** — `PROCESSAMENTO PQC` existe em 3 lugares (`GlobalArenaSocialCard`, `VOZ & BACKUP`, `V7HyperModules`).
7. **`DashboardActivity.kt` / `HistoryActivity.kt`** — inativos/sem rota clara.
8. **`.idea/`** — pasta local não commitada (correto), mas presente.
9. **`Feed` de mensagens diretas** (`novas_mensagens_diretas`) — existe no Hub mas a UI do mural só mostra global; não há tela dedicada de DM.
10. **`AutoAppModeMatcher`** aprende apps, mas o usuário ainda precisa abrir o app com o modo ativo uma vez para ele "aprender".

---

## 8. Comandos essenciais (Windows + PowerShell)

```powershell
# Build de release
cd android-mascot-app
$env:JAVA_HOME = "C:\Users\Micro\AppData\Local\Temp\opencode\jdk17\jdk-17.0.13+11"
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
.\gradlew.bat :app:assembleRelease

# Instalar no aparelho
adb -s R9XY1016R6V install -r app\build\outputs\apk\release\app-release.apk
adb -s R9XY1016R6V shell monkey -p com.seuprojeto.copilot -c android.intent.category.LAUNCHER 1

# E2E (token do local.properties = local.properties na raiz, NÃO o do Render — use o do RENDER para o T04)
$env:COPILOT_TOKEN = "<TOKEN_DO_RENDER>"
python scripts\validate_100_percent_e2e.py

# CI / Release (só tags disparam release)
git tag -a v9.8.0 -m "v9.8.0 - notas"
git push origin v9.8.0

# Ver CI
gh run list --repo apolopanda500/copilot-ultra-3d-system --limit 3
gh release view v9.7.0-silk-motion --repo apolopanda500/copilot-ultra-3d-system
```

**Device:** `R9XY1016R6V` (ADB) · **App:** `com.seuprojeto.copilot` · **Hub:** `https://copilot-ultra-3d-hub.onrender.com` (Render Free — dorme, ~50s p/ acordar)

**Token do Hub (Render env `COPILOT_TOKEN`):** o mesmo valor configurado em `local.properties` (chave `copilot.hub.token`) — **não commitar** (`.gitignore` protege `local.properties`). Nunca registrar o valor real em documentação.

---

## 9. Working tree (final da sessão)

```
?? .idea/          ← pasta local (correto não commitar)
```

Screenshots de validação (`docs/*.png`) agora estão versionados como evidência. Todas as correções de código são commitadas em conjunto pelos dois agentes. Último trabalho: ciclo de vida, onboarding premium 2026, 12 aparências sem círculos e chips de tamanho com fundo próprio (`d84d691`), seguido de releases v10.0.x.

---

## 10. Mapa de dependências / pontos sensíveis

| Componente | Arquivo | Risco |
|---|---|---|
| Overlay 24/7 | `MascotOverlayService.kt` | Crash derruba mascote; timeout no Render derruba Hub |
| Mascote 3D | `MascotAvatarView.kt` + `NextGenSilhouetteRenderer.kt` | Alocação por frame → GC stutter; shaders cacheados hoje |
| Voz | `SmartAudioCopilotEngine.kt` | Wake-word sempre ativo se mal configurado |
| IA offline | `LocalOfflineLlmRunner.kt` | Modelo não baixado → fallback simbólico (ok) |
| Comandos | `WakeCommandDispatcher.kt` | Executa ações reais (instalar apps) — supervisionar |
| Hub | `nuvem_mcp_hub/cloud_copilot_hub.py` | FastAPI + persistência em disco (`hub_persistent_state.json`) |
| MT5 | `mt5-adapter-ea/CopilotLiveBridge.mq5` | EA no terminal — órbita externa ao app |

---

## 11. Próximos passos sugeridos (ordem de impacto)

1. **Medir FPS real** (`adb shell dumpsys gfxinfo com.seuprojeto.copilot framestats`) — confirmar se a otimização de ponteiros/shaders resolveu o "picotado".
2. **Commitar o guard `wakeWordAtivo`** (alinhado à correção do mic).
3. **E2E 8/8** — revalidar após as v9.6/v9.7 (especialmente T04 `/comando`).
4. **Colapsáveis na aba Núcleo** (grandes demais hoje).
5. **Unificar `LoginActivity`** ao `CopilotDesignSystem` (remover botões legados).
6. **`.gitignore` dos `.idea/`** — garantir que nunca entra no repo.
7. **Tag v9.8.0** quando houver polimento acumulado.
8. **`Backup PQC`** — testar salvar num celular "limpo" e restaurar em outro (único jeito de garantir Zero-Knowledge de verdade).
9. **`ls` dos logs do Hub no Render** — ver se `/heartbeat` e `/comando` estão com latência aceitável.
10. **Remover `DashboardActivity` / `HistoryActivity`** se não forem usados (ou migrar).

---

## 12. Segurança / Segredos

- `local.properties` (token do Hub) → no `.gitignore` (raiz e `android-mascot-app/`)
- `.env` do Render → não commitado; `COPILOT_TOKEN` vive nas env vars do serviço
- GitHub Actions secrets: `RELEASE_KEYSTORE_*` (keystore do APK release), `CLOUD_HUB_TOKEN` (não obrigatório; mascarado no log)
- **Regra**: nunca commitar chave/keystore; nunca logar o token (hoje `Log.d` foi removido dos fluxos de auth)

---

## 13. Notas de versão rápidas (últimas 5)

| Versão | Data | Destaque |
|---|---|---|
| v10.1.0 | hoje | Ciclo de vida com renascimento, 12 aparências sem círculos, hub v10.1 |
| v10.0.2 | hoje | Onboarding premium, ciclo vital com almoço/jantar, hardening de manifesto |
| v10.0.0-final | hoje | 4 abas, gênero real, IA online sempre viva |
| v9.7.0-silk-motion | hoje | Curva Quintic, 140px/s, VSYNC, Choreographer, pausas 16s |
| v9.6.2 | hoje | Gestos 1/2/3 toques, Ultra no rodapé, debounce 600ms |

---

## 14. Links úteis

- Repositório: `https://github.com/apolopanda500/copilot-ultra-3d-system`
- Releases: `https://github.com/apolopanda500/copilot-ultra-3d-system/releases`
- Hub: `https://copilot-ultra-3d-hub.onrender.com`
- CI: `https://github.com/apolopanda500/copilot-ultra-3d-system/actions`

---

*Fim do documento. Manter atualizado após cada release.*
