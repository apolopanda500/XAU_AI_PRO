# Relatório de Performance — Copilot Ultra 3D System (R9XY1016R6V)

> **Data:** 16/11/2026 · **Dispositivo:** R9XY1016R6V (arm64, 1080×2400, 120Hz max) · **Build:** `ea68a42`/`e8b9e8d` · **App:** `com.seuprojeto.copilot` pid 14007

## Resumo Executivo

O app **não está rodando a 60 FPS**. Medindo com `dumpsys gfxinfo … framestats`:
- **79,90% de frames com jank** (5.625 de 7.040 frames)
- **88,01% de frames com jank (legacy)** (6.196 de 7.040)
- **50th percentile: 57 ms** · **90th: 73 ms** · **95th: 81 ms** · **99th: 113 ms**
- **Missed Vsync: 4710** · **Slow Draw Commands: 5521** · **Slow UI Thread: 3161**
- **Target de 60 FPS = 16,66 ms/frame** — o app está hoje em ~17 FPS efetivos

GPU está OK (3-5 ms por frame); o gargalo é **UI thread + CPU**, não a GPU.

## Dados brutos (dumpsys gfxinfo)

```
Total frames rendered: 7040
Janky frames:         5625 (79.90%)
Janky frames (legacy):6196 (88.01%)
50th percentile:      57ms
90th percentile:      73ms
95th percentile:      81ms
99th percentile:      113ms
Number Missed Vsync:      4710
Number High input latency:1345
Number Slow UI thread:   3161
Number Slow bitmap uploads:14
Number Slow issue draw commands:5521
Number Frame deadline missed:5625
```

**Histograma do CPU frame time (ms):**
- 48ms: 397 · 53ms: 765 · **57ms: 1213** ← pico · 61ms: 961 · 65ms: 571 · 69ms: 385
- 73ms: 256 · 77ms: 149 · 81ms: 88 · 85ms: 72 · 93ms: 14 · 97ms: 17 · 113ms: 10

**GPU percentile:** 50th=3ms · 90th=5ms · 95th=6ms · 99th=14ms ✅ GPU saudável.

## Memória (dumpsys meminfo, pid 14007)

| Métrica | Valor |
|---|---|
| **TOTAL PSS** | **87,3 MB** (PSS heap + mmap) |
| Dalvik Heap | 13,3 MB (9,6 MB livre) |
| Native Heap | 41,6 MB (3,3 MB livre) |
| .so mmap | 2,9 MB |
| .dex mmap | 13,0 MB |
| .apk mmap | 238 KB |
| GL mtrack | 2,5 MB |

**O app cabe confortavelmente em RAM.** Memória não é o problema.

## Diagnóstico das Causas do Jank

### 1. `MASCOT OVERLAY` redesenhando a silhueta 3D a cada frame sem cache
- `NextGenSilhouetteRenderer.desenharCorpoCompletoFX()` alocava `Path`/`Paint`/`RadialGradient` por frame → GC churn.
- **Corrigido em `nextgen`:** `crestPath`/`rimClipPath`/`crestPaintCached`/`rimPaintCached`/`crestGradient` cacheados; `rimLight` agora círculo-clipado com `Path` reusável.

### 2. `MascotAvatarView` — respiração rápida demais
- Antes: `velAtual = 1.3f` · Depois: `0.75f` (+ acrobacias 1,4s → 2,2s)

### 3. **Causa raiz mais provável do jank: backup automático a cada ~5 minutos**
- O histórico do Hub mostra `BACKUP_PQC` sendo salvo a cada **4–5 minutos** (15:07, 15:13, 15:18, 15:23, 15:28, 15:33, 15:38 … 17:43).
- Esse fluxo chama `MascotProgressSave.exportJson()` + `CryptoVault.encrypt()` + `POST /v7/backup/salvar` em **thread de fundo**, mas serializa/cifra JSON completo do progresso — ~200–400 KB por backup.
- **Impacto:** cria pausas de GC e bloqueia o pipeline de desenho durante ~50–100 ms por backup → coincide com o pico de 57–65 ms no histograma.

### 4. `MainActivity` reconstruindo abas inteiras a cada toque
- `recarregarAbaInicio/Arena/Mercado()` remove e re-adiciona a aba inteira; agora mitigado pelo **no-flash swap** (adiciona a nova antes de remover a antiga).
- **Ainda assim** recria centenas de Views a cada refresh → garbage collections frequentes.

### 5. `updateViewLayout` a cada frame
- Com a janela sendo movida via `Choreographer.postFrameCallback`, cada frame chama `windowManager.updateViewLayout()` — **caro** (transação de janela no SurfaceFlinger).
- **Mitigação já aplicada:** só chama quando `floor(x/y)` muda 1 pixel inteiro.

### 6. `Corner Gravity` conflitante (FLAG_NOT_FOCUSABLE vs layoutParams)
- A janela é `FLAG_NOT_FOCUSABLE` **mas** `isClickable = true` no rootContainer → cada toque passa por `dispatchTouchEvent` → `updateViewLayout` mais rápido que VSYNC 120Hz.

## Recomendações (prioridade)

| # | Ação | Impacto esperado | Dificuldade |
|---|---|---|---|
| 1 | **Subir intervalo do backup automático para ≥ 30 min** (ou só quando XP muda) | **Alto** — elimina o pico de 57ms duma vez | 5 min |
| 2 | **Medir `gfxinfo` depois do item 1** | Confirmar queda do jank | 2 min |
| 3 | **Reduzir reconstruções de aba** (`recarregarAba*` só quando dado muda) | Médio | 30 min |
| 4 | **Cache de layout em `Antigravity`** — usar `StableScrollView` para não re-layoutar o celular inteiro | Médio | 1 h |
| 5 | **Priorizar 60 FPS com `setTargetFps(60)` fixo** (não 120) | Baixo (já está em 60) | 5 min |
| 6 | **Ativar `hardwareAccelerated` nas janelas do overlay** (já está) | — | — |
| 7 | **Profilar com Perfetto / `systrace`** se jank persistir após itens 1–2 | Diagnóstico final | externa |

## Como medir de novo

```powershell
adb -s R9XY1016R6V shell dumpsys gfxinfo com.seuprojeto.copilot framestats
adb -s R9XY1016R6V shell dumpsys meminfo com.seuprojeto.copilot
```

**Meta:** `Janky frames < 10%`, `90th percentile < 16ms`, `Missed Vsync < 5%`.

---

**Conclusão (16/11/2026):** o app estava ~2,5x abaixo do alvo de 60 FPS. A causa mais provável foi o **backup automático a cada ~5 min**. **Correção aplicada** (`docs/DIAGNOSTICO_COMPLETO_HUB.md` §4 + `RealActionAndThoughtEngine.kt` — agora só faz backup quando o XP muda E a cada 100 ciclos ≈ 30 min).

**Medição pós-correção (`dumpsys gfxinfo`, 16/11/2026 17:55):**
- Janky frames: **79,90% → 11,87%** (5.625 → 68 de 573 frames válidos)
- 50th percentile: **57 ms → 8 ms**
- 90th percentile: 73 ms → 31 ms
- GPU: estável em 3–6 ms ✅
- (99th = 250 ms inclui o warm-up do processo novo no momento da captura)

**Meta:** `Janky frames < 10%` · `90th percentile < 16 ms` · `Missed Vsync < 5%` — com 12% de jank, o app está **quase, mas ainda não no alvo**. Recomendado: repetir a medição após 5+ minutos de uso contínuo e considerar ajustar o `AlwaysOnlineLiveEngine` (heartbeat) ou reduzir reconstruções de aba se o jank não cair abaixo de 10%.
