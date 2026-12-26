# Validação longa — plano de duração e provas reais

> Regra deste documento: **nada é "aprovado" sem número medido, arquivo salvo e data.**
> Quem roda é `validar_longa.py`; o que ele grava é a prova.

---

## 1. Níveis (segundos → minutos → horas → dia)

| Nível | Nome | Duração | Amostra a cada | Prints | Para que serve |
|---|---|---|---|---|---|
| **T0** | fumaça | 10 s | 2 s | — | o app está de pé: serviço vivo, acessibilidade, tela acesa |
| **T1** | curto | 1 min | 5 s | — | primeira leitura estável de memória/CPU |
| **T2** | médio | 15 min | 30 s | — | ciclo normal do agente (memória e CPU sob uso) |
| **T3** | longo | 2 h | 60 s | 30 min | vazamento de memória, aquecimento, consumo de bateria |
| **T4** | noturno | 8 h | 2 min | 1 h | **noite inteira com a tela ligada** (o pedido) |
| **T5** | maratona | 24 h | 5 min | 2 h | resistência total: watchdog, doze, memória |

Comandos:

```powershell
.\.venv\Scripts\python.exe validar_longa.py --listar
.\.venv\Scripts\python.exe validar_longa.py --tier T0 --serial R9XY1016R6V
.\.venv\Scripts\python.exe validar_longa.py --tier T4 --serial R9XY1016R6V
# customizado (ex.: 12 h, amostra a cada 3 min, print a cada 2 h)
.\.venv\Scripts\python.exe validar_longa.py --minutos 720 --intervalo 180 --prints 7200
```

---

## 2. Critérios de aprovação (todos obrigatórios)

| Critério | Limite | Por que |
|---|---|---|
| Serviço de acessibilidade vivo | **100%** das amostras | se o serviço morre, o mascote "some" |
| Acessibilidade ligada | **100%** | atualização de pacote desliga o serviço |
| Tela acesa | **≥ 95%** | prova do `KEEP_SCREEN_ON` |
| Memória máxima (PSS) | **≤ 300 MB** | evita OOM em aparelho de 4 GB |
| Crescimento de memória na rodada | **≤ 60 MB** | vazamento |
| CPU média do app | **≤ 30%** | não pode esquentar/derreter bateria |
| Travamentos (FATAL/ANR) | **0** | estabilidade |
| Amostras lidas sem erro | **≥ 95%** | a medição em si tem que ser confiável |

Resultado do relatório: `APROVADO` somente com **8/8**.

---

## 3. O que é medido em cada amostra

- `pss_mb` / `heap_mb` / `native_mb` — `dumpsys meminfo`
- `cpu_pct` — `dumpsys cpuinfo`
- `bateria_pct`, `bateria_temp_c`, `carregando` — `dumpsys battery`
- `tela_ligada`, `doze` — `dumpsys power`
- `acessibilidade`, `servico_listado` — `settings get secure ...`
- `pid`, `servico_record` — app vivo e serviço registrado
- `frames_total`, `frames_janky`, `frame_p50/p90/p99_ms` — `dumpsys gfxinfo`
- `uptime_min` — `/proc/uptime`

---

## 4. Evidências (pasta por rodada)

```
relatorios/AAAAMMDD-HHMMSS/
  aparelho.txt        modelo, Android/API, resolução, versão do APK
  medicoes.csv        uma linha por amostra (Excel/planilha)
  medicoes.json       tudo, inclusive critérios
  resumo.md           relatório legível com APROVADO/REPROVADO
  logcat_erros.txt    FATAL/ANR/erros do app no período
  idle.txt            sinal de tela parada que o PC usa
  tela_00000.png ...  prints (quando configurado)
```

> **Sem `resumo.md` não existe aprovação.** É o arquivo que se anexa na conversa.

---

## 5. Ordem do ciclo completo (o "pipeline" da casa)

1. **validar estático** — XML bem formado, símbolos, guardas de API
2. **simular no PC** — `.\rodar_tudo.ps1` (23/23)
3. **build** — `.\apk\build.ps1` (aborta se `javac` falhar)
4. **instalar** — `adb install -r apk\out\mascote-copilot.apk`
5. **esperar 10 s** → religar acessibilidade → confirmar `accessibility_enabled=1`
6. **bateria in-app** — `am broadcast ... --ez bateria true` (47/47)
7. **soak** — `validar_longa.py --tier T1` → `T2` → `T3/T4` (noite)

---

## 6. Resultados já registrados

| Data | Ambiente | Nível | Resultado | Pasta |
|---|---|---|---|---|
| 2026-11-12 | R9XY1016R6V (real) | T0 fumaça (10 s) | **APROVADO 8/8** (PSS 61→64 MB, tela ON, serviço OK) | `relatorios/20261112-234257` |
| 2026-11-12 | R9XY1016R6V (real) | T1 curto (1 min) | **APROVADO 8/8** (PSS 55–69 MB, CPU 2,3%, tela ON) | `relatorios/20261112-235149` |
| 2026-11-12 | R9XY1016R6V (real) | Bateria in-app | **47/47** (GPU offscreen: `modo=GPU quente=5.3ms frio=27ms`) | logcat `Bateria` |
| 2026-11-13 | emulator-5554 (API 30, WHPX) | Bateria in-app | **47/47** (GPU offscreen: `modo=GPU quente=210.0ms frio=417ms`, swiftshader) | logcat `Bateria` |
| 2026-11-13 | emulator-5554 (API 30, WHPX) | T1 curto (1 min) | **APROVADO 8/8** (PSS 27–50 MB, CPU 0%, tela ON, serviço OK) | `relatorios/20261113-011017` |
| 2026-11-13 | emulator-5554 (API 30, WHPX) | Vida completa (baixar/instalar/abrir/ler/tocar/desinstalar) | **6/6** (HTTP + adb reverse, PackageInstaller confirmado pelo mascote) | `relatorios/vida_completa_20261113-010828` |
| 2026-11-12/13 | PC (simulador) | SimuladorPC + SimuladorHumanos | **23/23** e **12/12 personas (10/10)** | `rodar_tudo.ps1` |
| 2026-11-13 | R9XY1016R6V (real, SM-A057M Android 15) | T2 médio (15 min) | **REPROVADO 7/8** (falha: CPU média 41-42% > 30%; PSS 57-68 MB estável, 0 crash, serviço/tela 100%) | `relatorios/20261113-012451` |
| 2026-11-13 | emulator-5554 (API 30, WHPX) | T2 médio (15 min) | **REPROVADO 7/8** (falha: CPU média 54-62% > 30%; PSS ~30-32 MB estável, 0 crash, serviço/tela 100%) | `relatorios/20261113-012455` |

**Leitura do T2:** nos dois ambientes memória, estabilidade, acessibilidade e tela passaram; o único critério reprovado foi CPU média sob loop autônomo ativo (overlay + animação + ciclos). Isso é um achado real de otimização (não vazamento, não crash). Próximo passo técnico: medir perfil com loop em idle vs ativo e reduzir custo do ciclo/animação para ficar ≤ 30% no aparelho real.

T4 (noturno, 8 h) no celular real: só lançar quando não houver outro teste no aparelho. Ex.: `.\.venv\Scripts\python.exe validar_longa.py --tier T4 --serial R9XY1016R6V` (executar em janela dedicada; não sobrepor com T2/T3).

---

## 7. Como repetir depois de mudar código

```powershell
# 1) PC puro (não toca no celular)
.\rodar_tudo.ps1

# 2) aparelho
.\apk\build.ps1
adb -s R9XY1016R6V install -r apk\out\mascote-copilot.apk
# espere ~10 s
adb -s R9XY1016R6V shell settings put secure enabled_accessibility_services com.mascotecopilot/.AutoAgentAccessibilityService
adb -s R9XY1016R6V shell settings put secure accessibility_enabled 1
adb -s R9XY1016R6V shell am broadcast -a com.mascotecopilot.VALIDAR --ez bateria true -n com.mascotecopilot/.AcaoValidacao
adb -s R9XY1016R6V logcat -d -s Bateria

# 3) soak (não envia toque nenhum, só observa)
.\.venv\Scripts\python.exe validar_longa.py --tier T2 --serial R9XY1016R6V
```

---

## 8. Limites explícitos

- O soak **não toca na tela** e **não age** em app nenhum — é observação pura.
- Se o celular estiver em app pessoal (WhatsApp etc.), o mascote continua em
  "mãos dadas" (não mexe), e isso **não** conta como falha do teste.
- Nenhum teste deste plano envia ordem financeira: o escudo continua bloqueando,
  e isso é verificado pela bateria in-app (teste `Escudo: bloqueia ordem`).