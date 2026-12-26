# 🏁 Plano Definitivo v11.0.0-master — Fechamento 10/10 (3 Agentes)

> **Status:** AUTORIZADO · 17/11/2026 · documento travado pelo **Agente C**.
> **Base:** auditoria `docs/AUDITORIA_10_10_AGENTE_C.md` (placar 8,3/10) + estado real do repositório.
> **Regra:** um dono por arquivo · commit seletivo · **uma** build por rodada (só A).

---

## 0. Correções obrigatórias ao plano (achadas antes de começar)

| # | Problema no plano original | Correção | Dono |
| :-: | :--- | :--- | :-: |
| 1 | Tag `v11.0.0-master` com APK ainda em `10.1.0` (versionCode 11) | Antes da build final: `versionCode = 12`, `versionName = "11.0.0"` em `app/build.gradle.kts` | **A** |
| 2 | O plano manda criar `.github/workflows/ci.yml` — **esse arquivo não existe**; o build real é `build_android_apk.yml` | Adicionar os passos de teste/validação **dentro** de `build_android_apk.yml` (criar um segundo workflow duplicaria a build e poderia rodar em paralelo) | **A** |
| 3 | `GenderSystemRealTest` em JVM puro — `GenderSystemReal` usa `Context`/`SharedPreferences` | Adicionar `Robolectric` (`testImplementation`) + `testOptions { unitTests.isIncludeAndroidResources = true }`, **ou** extrair a regra pura. `MasterProgressionTest` e `SafeReadingGuardTest` são JVM puro e não têm esse problema | **A** |
| 4 | Regra `-keep` para **ML Kit** — ML Kit **não é dependência** do projeto | Não existe `ScreenVisionAnalyzer.kt`/ML Kit; a visão é **árvore de acessibilidade + `SoMVisualTagger`**. Remover essa regra; corrigir a documentação (feito neste commit) | **A** (código) / **C** (docs) |
| 5 | `proguard-rules.pro` já existe, mas **não está referenciado** no Gradle | Além de `isMinifyEnabled=true`, adicionar `proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")` — sem isso o R8 ignora os `-keep` de Filament/MediaPipe e o mascote some | **A** |
| 6 | **Segurança:** `CLOUD_HUB_TOKEN` é embutido no APK via `buildConfigField` (`DynamicEndpointManager`, `SessaoManager` leem `BuildConfig.CLOUD_HUB_TOKEN`) | Para release: **não** embutir token de produção (registro por dispositivo) ou rotacionar após publicar. Token dentro de APK é extraível por qualquer pessoa | **A** |
| 7 | Falta o teste de regressão do bug real encontrado | Incluir `MainActivitySmokeTest` **instrumentado**: abrir o app e tocar as 4 abas (Arena foi onde houve o crash `child already has a parent`, corrigido na v10.1.0) | **A** |

---

## 1. Fase 1 — Agente B (Produto, UI & Modularização)

**Domínio:** `MainActivity.kt`, `AjustesTabBuilder.kt`, `LoginActivity.kt`, `ui/design/*`

1. **Extrair `ui/design/AjustesTabBuilder.kt`** — mover a 4ª aba (⚙️ AJUSTES: Voz & Personalidade, Backup PQC, Mascote/tamanho, Bateria 24/7, Modo Ultra). Meta: `MainActivity` ≤ 1.500 linhas.
2. **`LoginActivity` no design system** — trocar `Button` legado por `createButton`/`createChoiceChip`, mesma estética das abas.
3. **`catch` de UI → `CentralEventHub`** — nenhuma ação do usuário falha em silêncio.
4. **Critério de pronto:** app abre, 4 abas funcionam e a extração não muda nada visualmente.

```powershell
git add android-mascot-app/app/src/main/java/com/seuprojeto/copilot/MainActivity.kt `
        android-mascot-app/app/src/main/java/com/seuprojeto/copilot/LoginActivity.kt `
        android-mascot-app/app/src/main/java/com/seuprojeto/copilot/ui/design/
git commit -m "refactor(ui): extrai AjustesTabBuilder e unifica LoginActivity no design system"
```

> ⚠️ **Pré-requisito atendido:** a voz personalizada já está commitada (`29d61a5`), então B parte de árvore limpa.

---

## 2. Fase 2 — Agente A (Testes, R8, /ai/health, CI)

**Domínio:** `app/build.gradle.kts`, `app/proguard-rules.pro`, `app/src/test/*`, `app/src/androidTest/*`, `nuvem_mcp_hub/cloud_copilot_hub.py`, `.github/workflows/*`, `scripts/*`

1. **Testes JVM** (`app/src/test/java/com/seuprojeto/copilot/`):
   - `MasterProgressionTest` — curva dos 25 níveis, títulos e limite de 3 habilidades (JVM puro).
   - `SafeReadingGuardTest` — `parseJsonSeguro` contra HTML de hibernação (502/503) e texto corrompido (JVM puro).
   - `GenderSystemRealTest` — alternância Masculino ⇄ Feminino **com Robolectric**.
   - `MascotLifeCycleTest` — fases + renascimento/legado (JVM puro).
2. **Teste instrumentado** `MainActivitySmokeTest` — abre e percorre as 4 abas (regressão do crash da Arena).
3. **R8 ligado** com `proguardFiles` (ver correção #5) + `isShrinkResources = true`. Meta: APK ≤ 48 MB.
4. **`GET /ai/health`** no Hub: status, versão, fila MT5, provedores de IA disponíveis (resolve o 404 do keepalive).
5. **CI** em `build_android_apk.yml`: `testReleaseUnitTest` + `python scripts/validar_dicionarios.py` em todo push na `main`; E2E noturno tolerante a cold start.
6. **Versão** para 12 / `11.0.0` (correção #1).

> ✅ **Fase 2 concluída em 27/11/2026.** Evidências medidas: `testReleaseUnitTest` com **12 testes / 0 falhas**; `connectedDebugAndroidTest` com **1/1 verde** no R9XY1016R6V (`MainActivitySmokeTest.smokeNavegacaoEArena` — 5 abas percorridas + Arena reaberta 3×, sem crash). O smoke test concede o `SYSTEM_ALERT_WINDOW` e marca o onboarding antes da launch, e usa `View.performClick()` na main thread: UiAutomator conflita com o `UiAutomationService` do `am instrument` neste aparelho, e o Espresso exige main thread idle. A suíte instrumentada é validação local; o CI continua com `testReleaseUnitTest` (runner sem dispositivo).

```powershell
git add android-mascot-app/app/build.gradle.kts android-mascot-app/app/proguard-rules.pro `
        android-mascot-app/app/src/test/ android-mascot-app/app/src/androidTest/ `
        nuvem_mcp_hub/cloud_copilot_hub.py .github/workflows/ scripts/
git commit -m "build(test+sec): testes JVM/instrumentados, R8+shrink com proguard, /ai/health e CI com validacao"
```

---

## 3. Fase 3 — Agente C (Auditoria final & docs)

**Domínio:** `docs/*`, `README.md`

1. `python scripts/gerar_arvore_projeto.py` → árvore com a contagem nova (após o split de B e os testes de A).
2. Atualizar `docs/ARQUITETURA_CAMADAS.md` e `README.md` com o fechamento dos P0/P1.
3. Reauditar com o mesmo método (`auditoria.py`) e emitir laudo final com números medidos (APK, testes, arquivos, linhas).
4. Corrigir o que já foi achado nesta rodada: **visão não é ML Kit** (é acessibilidade + SoM) e **vozes são 33 embutidas** (não 60+).

```powershell
git add docs/ README.md
git commit -m "docs(v11.0): arvore final, laudo de maturidade 10/10 e README sincronizado"
```

---

## 4. Fase 4 — Portão Final (Agente A)

```powershell
cd android-mascot-app
$env:JAVA_HOME="C:/Users/Micro/AppData/Local/Temp/opencode/jdk17/jdk-17.0.13+11"
$env:PATH="$env:JAVA_HOME/bin;$env:PATH"
.\gradlew.bat testReleaseUnitTest assembleRelease
cd ..
python scripts\stress_test_2000_cycles.py
python scripts\validar_dicionarios.py
python scripts\validar_cantos_e_tempos.py

adb -s R9XY1016R6V install -r android-mascot-app\app\build\outputs\apk\release\app-release.apk
adb -s R9XY1016R6V shell appops set com.seuprojeto.copilot SYSTEM_ALERT_WINDOW allow
adb -s R9XY1016R6V shell settings put secure enabled_accessibility_services com.seuprojeto.copilot/.CopilotAccessibilityService
adb -s R9XY1016R6V shell settings put secure accessibility_enabled 1
adb -s R9XY1016R6V shell monkey -p com.seuprojeto.copilot -c android.intent.category.LAUNCHER 1
python scripts\doctor_copilot_360.py

# só com tudo verde:
git push origin main
git tag -a v11.0.0-master -m "Copilot Ultra 3D System v11.0 - Master 10/10 Edition"
git push origin v11.0.0-master
```

---

## 5. Critério de encerramento (o que será verificado)

| # | Critério | Como provar |
| :-: | :--- | :--- |
| 1 | `testReleaseUnitTest` + `assembleRelease` | `BUILD SUCCESSFUL` no log e CI |
| 2 | R8 ativo e APK menor | `isMinifyEnabled=true` + tamanho do APK no artifact |
| 3 | 2000 ciclos | `APROVADO_10_10` no laudo JSON |
| 4 | Doctor360 | `7 OK / 0 FALHAS` |
| 5 | App no aparelho | 4 abas percorridas no `R9XY1016R6V` sem crash |
| 6 | `/ai/health` | HTTP 200 com JSON |
| 7 | Release | tag `v11.0.0-master` com APK anexado |

> **Nota:** 10/10 aqui significa **fechar as lacunas objetivas da auditoria**. O "teto absoluto"
> (Compose, DataStore, embeddings on-device, Play Integrity) é evolução pós-v11, não pendência de release.

---

## 6. Quadro de status

| Fase | Dono | Estado |
| :--- | :-: | :--- |
| Voz personalizada (pré-requisito) | B/C | ✅ `29d61a5` |
| 1 · UI + modularização | B | ✅ `f50bdd3` — aprovada com 3 ressalvas → **Fase 1.1** |
| 2 · Testes + R8 + Hub + CI | A | ✅ `27/11/2026` — 12 JVM + smoke instrumentado 1/1; R8, `/ai/health` e CI verdes |
| 3 · Auditoria final + docs | C | ✅ `27/11/2026` — árvore regenerada (164 arquivos), README/docs sincronizados, laudo em `docs/LAUDO_FINAL_V11_0_MASTER.md` |
| 4 · Portão + tag | A | ⏳ |

---

## 7. Revisão do Agente C — entrega da Fase 1 (commit `f50bdd3`)

**Veredito:** entrega válida e sem regressão visível, mas **incompleta em 3 pontos do próprio roteiro**.

### ✅ O que está certo

| Item | Evidência |
| :--- | :--- |
| `AjustesTabBuilder` criado em `ui/design/` e efetivamente usado | `MainActivity.kt:1920` instancia o builder; `buildTabAjustesContent()` (linha 1919) apenas delega |
| `MainActivity` reduziu de 2.473 → **1.981 linhas** | −492 linhas (−19,9%) |
| `LoginActivity` no design system | `createButton` nas linhas 130, 133, 225 e `createChoiceChip` na 185 — nada de `Button` legado |
| Escopo respeitado | commit tocou só `MainActivity.kt` + `AjustesTabBuilder.kt` |
| Zero mudança funcional | as 6 seções da aba (Conta, Primeiro Acesso, Voz, Mascote, Bateria, Ultra) foram movidas, não reescritas |

### ⚠️ Ressalvas (viram a Fase 1.1, ainda do B)

| # | Ressalva | Evidência | Correção |
| :-: | :--- | :--- | :--- |
| B1 | **Cards sem colapsável.** O roteiro pedia `CollapsibleSectionWrapper` em cada card da aba. O builder monta os 6 cards soltos (`createCard` × 6) e **não tem nenhum agrupador**. | `AjustesTabBuilder.kt` inteiro: 0 ocorrências de `CollapsibleSection`/`collapsibleOf` | O `collapsibleOf` é **privado do `MainActivity`** (linhas 356 e 1867, duas sobrecargas duplicadas). Promover **uma** versão pública para `ui/design` (ex.: `CollapsibleSection.of(...)`) e envolver cada card do builder. Depois disso, `MainActivity` usa a versão pública e as duas cópias privadas somem — ganho real de linhas. |
| B2 | **`catch` de UI não vai para o `CentralEventHub`.** Item 3 da Fase 1 não foi feito nesta aba: o único tratamento de falha é um `runCatching` que engole o resultado. | `AjustesTabBuilder.kt:316` (`runCatching` sem ramo de erro) | No ramo de falha: `CentralEventHub.registrar(ALERTA, "Não foi possível carregar o ciclo de vida", ...)`. Mesmo padrão do `MainActivity:835` e `MainActivity:1993`. |
| B3 | **Meta de linhas não atingida.** Alvo do plano: ≤ 1.500; entregue: **1.981**. | `MainActivity.kt` | Faltam ~480 linhas. Candidatos naturais: `buildTabArenaRpgContent()` (linha 580, a maior aba) e o bloco de Mercado (`collapsibleOf` nas linhas 1365/1376/1442). Extrair `ArenaTabBuilder` repetindo exatamente o padrão do Ajustes. |

### 🚨 Observação de coordenação (importante)

A árvore de trabalho tem **`ui/design/AjustesTabBuilder.kt` modificado pelo Agente A** (fora do domínio dele).
A mudança é **segura em compilação** — `VoicePersona.porId()` retorna **não-nulo** (`CopilotSettings.kt:63`),
então trocar `?.let { }` por `.let { }` não quebra tipo —, mas:
- sobrou `import android.os.Build` sem uso (só warning, não falha);
- e, principalmente, **dois donos no mesmo arquivo** é exatamente o risco que o plano quer evitar.

**Regra reforçada:** `ui/design/AjustesTabBuilder.kt` é do **B**. Se o A precisar mexer, manda o diff (ou aplica só depois do commit do B, avisando).

### 🚦 Bloqueio encontrado

`f50bdd3` **existe só localmente** — `origin/main` ainda está em `5705cd5`.
Consequência: **o CI nunca compilou a Fase 1**. Antes da Fase 2, o B precisa fazer `git push origin main`
(ou o A commita/builda por cima e o B empurra os dois commits juntos). Sem isso, a release sairia de uma base não validada.
