# 🔍 Auditoria 10/10 — Agente C (Pesquisa & Validação)

> **Data:** 17/11/2026 · **Escopo:** app `v10.1.0` (120 arquivos Kotlin/Java, 25.372 linhas), Hub FastAPI, EA MQL5, CI.
> **Método:** análise estática somente-leitura + inspeção de build/CI + rotas do Hub. **Nenhum arquivo de produção foi alterado.**
> **Regra:** este documento aponta; quem aplica é o dono do arquivo (A = build/CI/scripts, B = UI/produto).

---

## 1. Placar honesto (visão do Agente C)

| Dimensão | Nota | Situação |
| :--- | :-: | :--- |
| Produto / experiência | **9,2** | 4 abas, onboarding, 12 corpos, voz, ciclo de vida — validado no aparelho. |
| Arquitetura / organização | **8,5** | 7 pacotes claros; porém `MainActivity` com 2.473 linhas concentra tudo. |
| Qualidade de código | **7,5** | Zero `TODO/FIXME` (ótimo), mas **129 `catch` vazios** e 9 arquivos mortos. |
| Testes automatizados | **4,0** | **Não existe `src/test` nem `src/androidTest`** — validação é manual + scripts Python. |
| Segurança | **8,5** | PBKDF2/AES-GCM/Keystore/zero-knowledge; falta Play Integrity e `EncryptedSharedPreferences`. |
| Performance / distribuição | **7,0** | `isMinifyEnabled = false` → **APK de 88,3 MB** e sem ofuscação (R8). |
| CI/CD | **8,5** | Build + Hub verdes; falta E2E automático e release por commit. |
| Documentação | **9,5** | Árvore completa, camadas, estado, coordenadas e laudos versionados. |
| **Média ponderada** | **8,3** | Falta pouco — e o que falta é objetivo e mensurável. |

---

## 2. Lacunas priorizadas (o que realmente separa de 10/10)

### 🔴 P0 — obrigatório para chamar de 10/10

| # | Lacuna | Evidência | Impacto | Correção sugerida | Dono |
| :-: | :--- | :--- | :--- | :--- | :-: |
| 1 | **Nenhum teste automatizado** | não existe `app/src/test/` nem `app/src/androidTest/` | Qualquer regressão só aparece no aparelho do usuário; CI não protege nada | Criar 3 testes JVM de unidade (`MascotLifeCycleTest`, `VoicePersonaTest`, `MarketDataParseTest`) + 1 instrumentado (abre as 4 abas). Rodar `testDebugUnitTest` no CI. | **A** |
| 2 | **R8/Minify desligado** | `app/build.gradle.kts`: `isMinifyEnabled = false`; APK **88,3 MB** | Download pesado, startup mais lento e código legível por engenharia reversa | Ligar `isMinifyEnabled = true` + `isShrinkResources = true` no `release`, com `proguard-rules.pro` preservando `MascoteArte`, `NextGenSilhouetteRenderer` e modelos de dados. Medir antes/depois. | **A** |

### 🟠 P1 — alto impacto, baixo risco

| # | Lacuna | Evidência | Impacto | Correção sugerida | Dono |
| :-: | :--- | :--- | :--- | :--- | :-: |
| 3 | **129 `catch` vazios** | varredura em 120 arquivos (ex.: `CopilotAccessibilityService.kt:55,117,153,161,237`, `AdaptiveBatteryGovernor.kt:47,73-76`) | Falha silenciosa: o mascote "não faz" e ninguém sabe por quê | Trocar os 20 mais críticos por `CentralEventHub.registrar(ALERTA, ...)`. Não precisa mudar todos de uma vez. | **A** |
| 4 | **`MainActivity.kt` com 2.473 linhas** | 9,7% de todo o código em um arquivo; também é o arquivo mais disputado entre agentes | Conflito de merge e medo de mexer | Extrair por aba: `ArenaTabBuilder`, `MercadoTabBuilder`, `AjustesTabBuilder`, `NucleoTabBuilder`. Começar por **Ajustes** (menos acoplado). | **B** |
| 5 | **9 arquivos mortos (~1.000 linhas)** | sem referência fora de si: `MascotPreviewView`, `MiniRadarHudRenderer`, `HistoryActivity`, `DashboardActivity`, `ProgressBackupManager`, `BrokerVault`, `ComportamentoMascote`, `CopilotInteligencia`, `MemoriaPorApp` | Peso morto, confusão de leitura, manutenção inútil | Decidir caso a caso: **ligar** (`MascotPreviewView` na galeria da Arena; `MiniRadarHudRenderer` no HUD) ou **remover**. Não apagar sem aval do dono do produto. | **B** |
| 6 | **Keepalive pinga rota inexistente** | `keepalive.yml` chama `/ai/health`; o Hub não tem essa rota (só `/health`, `/media/imagem-gratis`, `/neural/*`) | 404 a cada 14 min (ruído, falso alarme) | Ou criar `GET /ai/health` no Hub retornando `{status, model}`, ou remover o segundo ping. | **A** |
| 7 | **E2E fora do CI** | `validate_100_percent_e2e.py` exige `COPILOT_TOKEN` e roda só manual | Não há prova contínua de que app ↔ Hub funciona | Job noturno com o secret do Render, tolerante a cold start (retry 3x). | **A** |
| 8 | **Sem baseline profile / Macrobenchmark** | só `RELATORIO_PERFORMANCE.md` (medição pontual: jank 79,9% → 11,87%) | Não há como provar 60 FPS contínuos | Adicionar `androidx.benchmark:macrobenchmark` e gerar baseline profile do start. | **A** |

### 🟡 P2 — polimento de excelência

| # | Lacuna | Evidência | Correção sugerida | Dono |
| :-: | :--- | :--- | :--- | :-: |
| 9 | Logs de release | 14 `Log.d/i/v` em `CicloTrabalho`, `CicloVida`, `CopilotAccessibilityService`, `GlobalSearchEngine`, `Supervisor24h`, `WatchToEarnEngine`, `QuantumCoreV4Integration` | Trocar por `CentralEventHub` (o usuário já tem a Central de Atividades) ou remover. | A |
| 10 | `println` em produção | `ui/design/ProceduralGlbGenerator.kt:67,187,189` | Remover ou `BuildConfig.DEBUG` guard. | B |
| 11 | `!!` (9) | `CopilotSettings:95` (protegido), `LocalVoicePlayer:55`, `MainActivity:557`, `MascotOverlayService:1286-1287`, `MascotPresenceController:135`, `WatchToEarnEngine:226-227`, `AlwaysOnlineLiveEngine:84` | Trocar por `?: return` / `requireNotNull` com mensagem. | A/B |
| 12 | `Thread.sleep(90)` | `WakeCommandDispatcher.kt:111` | Verificar se está em thread de background; se sim, documentar; se não, `postDelayed`. | A |
| 13 | Três catálogos de aparência | `MascoteArte`, `MascotCorpos`, `MascotAppearanceCatalog` (e `MascotRpgCatalog`) | Consolidar em um único `AppearanceRepository` para não divergirem. | B |
| 14 | Tokens em prefs | `CryptoVault` já existe, mas a sessão usa prefs com valor cifrado | Migrar para `EncryptedSharedPreferences` + **Play Integrity**. | A |
| 15 | Cold start do Hub | Render Free dorme; ~30–50 s | UX: mostrar "acordando o copiloto…" no app em vez de erro. | A/B |
| 16 | `runBlocking` em `MainActivity:2126,2146` | dentro de `Thread {}` — funciona, mas é frágil | Trocar por `lifecycleScope.launch(Dispatchers.IO)`. | B |

---

## 3. O que já está em nível máximo (não mexer)

- ✅ **Zero `TODO/FIXME`** em 25.372 linhas — disciplina rara.
- ✅ **Zero HTTP em texto puro** e **zero chave hardcoded** (varredura confirmou).
- ✅ **129 pontos de falha tratados** (o lado bom dos `catch`: o app não quebra em campo).
- ✅ **Ciclo de vida com renascimento**, 12 corpos sem círculos, gênero real, vozes personalizadas.
- ✅ **Backup zero-knowledge**, PBKDF2 120k, AES-GCM no Keystore, `allowBackup=false`.
- ✅ **Documentação de entrega** completa (esta + `ARVORE_COMPLETA_PROJETO.md` + `ARQUITETURA_CAMADAS.md`).
- ✅ **Validação real no aparelho** `R9XY1016R6V` com evidência visual versionada.

---

## 4. Ordem de execução sugerida (sem quebrar build)

```
Rodada 1 (A)  → testes JVM + R8 ligado + proguard  → validar + assembleRelease + instalar
Rodada 2 (A)  → catch→CentralEventHub (20 críticos) + /ai/health + logs de release
Rodada 3 (B)  → extrair AjustesTabBuilder do MainActivity + decidir arquivos mortos
Rodada 4 (A)  → baseline profile + E2E noturno no CI
Rodada 5 (C)  → reauditar (mesmo método) e atualizar este placar
Rodada 6 (A+B)→ build final, aparelho, tag v10.1.0
```

**Regra de ouro:** cada rodada termina com **uma** build e **um** install. Nada de duas builds em paralelo.

---

## 5. Metas mensuráveis para declarar 10/10

| Métrica | Hoje | Meta |
| :--- | ---: | ---: |
| Testes automatizados | 0 | ≥ 12 (10 JVM + 2 instrumentados) |
| Cobertura das regras de domínio | 0% | ≥ 60% (`domain/rpg` + `MarketData`) |
| Tamanho do APK | 88,3 MB | ≤ 45 MB (com R8 + shrink) |
| `catch` silenciosos | 129 | ≤ 30 (restantes documentados) |
| Arquivos mortos | 9 | 0 (usados ou removidos) |
| Maior arquivo | 2.473 linhas | ≤ 900 linhas |
| E2E no CI | não | sim (noturno) |
| Jank | 11,87% (medição única) | ≤ 8% medido por Macrobenchmark |

---

*Auditoria do Agente C — somente leitura. Nenhum código de produção foi alterado nesta rodada.*

---

## 6. Evidência de runtime (aparelho real R9XY1016R6V, 17/11)

| Item | Resultado |
| :--- | :--- |
| Versão instalada | `10.1.0` (versionCode **11**), minSdk 26, targetSdk 35 |
| Serviço do mascote | `MascotOverlayService` **em foreground** (`isForeground=true`, notificação `copilot_24_7`) |
| Acessibilidade | `CopilotAccessibilityService` ativo |
| Processo vivo | PID presente no momento da auditoria |
| **Crash buffer** | **9 crashes entre 21:09 e 21:20 de 16/11**, todos em `MainActivity.buildAparenciaClassesCard` (`MainActivity.kt:2074/2081`): `IllegalStateException: The specified child already has a parent`. **Nenhum crash depois da instalação das 23:51** → corrigido na v10.1.0. |
| ANRs | Arquivos de `15/10` no sistema (anteriores ao app atual); nenhum do nosso pacote nesta janela. |

**Leitura do Agente C:** o bug existiu e foi corrigido, mas **nada impede que volte** — é exatamente
o tipo de regressão que só um teste instrumentado pega. Reforça o item **P0 #1**: um teste que abre
a aba **Arena** (`buildTabArenaRpgContent` → `buildAparenciaClassesCard`) no CI transformaria
"aconteceu uma vez e consertamos" em "nunca mais acontece".


---

## Anexo — patches prontos (para o Agente A aplicar)

### A1. Ligar R8 + shrink no release

```kotlin
// android-mascot-app/app/build.gradle.kts (bloco release)
isMinifyEnabled = true
isShrinkResources = true
proguardFiles(
    getDefaultProguardFile("proguard-android-optimize.txt"),
    "proguard-rules.pro"
)
```

```proguard
# android-mascot-app/app/proguard-rules.pro
-keep class com.seuprojeto.copilot.MascoteArte { *; }
-keep class com.seuprojeto.copilot.TiposMascote { *; }
-keep class com.seuprojeto.copilot.GeneroMascote { *; }
-keep class com.seuprojeto.copilot.NextGenSilhouetteRenderer { *; }
-keep class com.google.android.filament.** { *; }
-keep class com.google.mediapipe.** { *; }
-dontwarn com.google.**
```

### A2. Primeiro teste de unidade (regra de ciclo de vida)

```kotlin
// android-mascot-app/app/src/test/java/com/seuprojeto/copilot/domain/rpg/MascotLifeCycleTest.kt
package com.seuprojeto.copilot.domain.rpg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MascotLifeCycleTest {
    @Test fun `comeca como filhote`() {
        val ciclo = MascotLifeCycle()
        assertEquals(FaseVida.FILHOTE, ciclo.faseAtual)
    }

    @Test fun `renasce mantendo legado`() {
        val ciclo = MascotLifeCycle()
        repeat(40) { ciclo.avancarDia() }
        assertTrue(ciclo.geracao >= 1)
    }
}
```

> Ajustar os nomes ao construtor real de `MascotLifeCycle` (o teste acima é o esqueleto; o Agente A confere a API).

### A3. Rota `/ai/health` no Hub (resolve o keepalive)

```python
@app.get("/ai/health")
def ai_health():
    return {
        "status": "ONLINE",
        "model": os.getenv("GEMINI_MODEL", "offline-fallback"),
        "provedores": [p for p in ("GEMINI_API_KEY", "GROQ_API_KEY") if os.getenv(p)],
    }
```

