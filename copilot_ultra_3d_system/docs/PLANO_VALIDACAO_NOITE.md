# Plano de validação de longa duração — noite de 12→13/11/2026

Objetivo: validar o MASCOTE COPILOT **de verdade**, fase a fase, com provas
reais (logcat, dumpsys, conta demo, notas), corrigir o que falhar e rodar
ciclos novos até estabilizar.

## Arquitetura em jogo

| Peça | Onde | Papel |
|---|---|---|
| Mascote (APK) | `apk/src/.../MascoteCorpoVivoService.java` | corpo vivo, overlay fullscreen, gestos, ULTRA, sinal de idle |
| Agente (APK) | `apk/src/.../AutoAgentAccessibilityService.java` | loop IA, branches de contexto, auto-cura do corpo |
| StatusIdle (APK) | `apk/src/.../StatusIdle.java` | escreve `idle.txt` (último toque humano) para o PC |
| Piloto (PC) | `mt5_adapter/auto_operator.py` | decide e age na conta demo quando a tela está parada ≥10 min |
| Aprendizado (PC) | `mt5_adapter/learning_loop.py` | lê, aprende, grava memória artificial, pede ajustes à IA |
| Cérebro IA (PC) | `mt5_adapter/ai_brain.py` | Gemini (chave só no PC) |
| Piloto contínuo | `mt5_adapter/piloto_continuo.py` | corre o loop de 60 em 60 s |
| Bateria de perfis | `validacao/bateria_perfis.py` + `perfis.json` | 10 humanos diferentes, notas 0–10 |
| Validação completa | `validacao/validar_completo.py` | F1 estática · F2 leitura · F3 escrita demo · F4 Android · F5 endurance |

## Fases e resultados (1ª execução)

### F1 — Estática (PC)
- Testes unitários (`bateria/rodar.py --unitarios`), imports, ciclo simulado.
- Build do APK (`apk/build.ps1`): **OK**.

### F2 — Adaptador (leitura)
- Conta demo real (login 113568614), posições, ordens, deals, ticks (EURUSD/GBPUSD/XAUUSD), barras H1, memória artificial: **tudo OK**.

### F3 — Adaptador (escrita, conta demo) — **11/11 OK**
Abrir → verificar → mexer TP/SL (reverter) → fechar → verificar, mais caps, kill-switch e dry_run.

### F4 — Android (aparelho real)
- Acessibilidade, serviço registado, overlay `ty=2038` vivo, sem `BadTokenException`.
- **Bateria no aparelho: 47/47 testes passaram.**
- Comandos do arsenal por ADB (`abrir mt5` → ✅ abri MetaTrader 5).
- Rotação: `nova tela 2400x1080` ↔ `1080x2400`, mascote sempre dentro da tela.
- Sinal de idle legível pelo PC (com fallback `run-as`).

### Bateria de 10 perfis (aparelho real)
- 1º ciclo: **95/100 (9,5/10)**.
- 2º ciclo (depois de robustecer a medição): a medir.

### Bateria de 10 perfis (emulador, com apps AOSP substitutos)
- 1º ciclo: **65/100 (6,5/10)** — as falhas são ambiente (apps substituídos,
  scoped storage), não comportamento.

### ULTRA (modo oculto) — validado
- `modo ultra` (voz/comando) → `modo ULTRA ativado` ✅
- `modo normal` → `voltou ao MODO NORMAL` ✅
- Painel DEV + ritmo máximo + aparência ULTRA; escudo financeiro intacto.

### Piloto automático — validado em conta demo
- `standby` com humano ativo; `atuou` com tela parada ≥10 min.
- Abriu **2 posições `copilot auto`** (EURUSD 0.01, SL/TP) e parou no teto do plano.
- Proteção de lucro (SL no break-even) e corte de perda implementados.
- Limites: `MAX_LOT=1.0`, plano `max_posicoes=2`, perda diária, kill-switch `STOP_MT5.txt`.

## Correções feitas durante a validação (ciclo 1 → 2)

1. **Mascote "some" em tela cheia** — a janela encolhia (`redimensionarJanela`)
   e a rotação não era tratada. Corrigido: janela sempre fullscreen +
   `onConfigurationChanged` + `configChanges` no manifesto + auto-correção a cada 3 s.
2. **Acessibilidade resetada após `install -r`** — o Android desabilita serviços de
   acessibilidade ao atualizar o pacote. Ordem correta: instalar → **esperar ~10 s** → religar.
3. **Corpo do mascote morto sem watchdog** — o alarme era cancelado na reinstalação.
   Corrigido: auto-cura (`garantirVivo`) no `onServiceConnected` e em cada ciclo do agente.
4. **`position_close` em conta hedge** — enviar ordem oposta ABRIA nova posição.
   Corrigido: DEAL com o campo `position` (fecha pelo ticket).
5. **`position_modify` rejeitado pelo terminal** (`retcode 10013`) — implementado o
   caminho **reverter** (fecha e reabre com os novos níveis).
6. **Teto de posições do piloto contava as do EA** — passa a contar só as do copilot.
7. **`modo ultra` caía no arsenal** — o comando de voz/ADB agora liga/desliga o ULTRA.
8. **Comandos ADB com espaços** (`abrir mt5`) partiam-se no shell do aparelho —
   aspas internas.
9. **Dois dispositivos ligados** — a bateria/piloto passam a usar `--serial`.
10. **Leitura do idle** — fallback `run-as` quando `/sdcard/Android/data/...` não é legível.

## Como reproduzir

```powershell
# 1) build + instalar (ordem correta!)
.\apk\build.ps1
adb -s R9XY1016R6V install -r apk\out\mascote-copilot.apk
# esperar ~10 s...
adb -s R9XY1016R6V shell settings put secure enabled_accessibility_services com.mascotecopilot/.AutoAgentAccessibilityService
adb -s R9XY1016R6V shell settings put secure accessibility_enabled 1

# 2) REST armado
$env:MT5_ADAPTER_ARM = "1"
.\.venv\Scripts\python.exe -m uvicorn mt5_adapter.rest_server:app --host 127.0.0.1 --port 9870

# 3) piloto contínuo (abre operações na demo quando a tela para 10 min)
.\.venv\Scripts\python.exe -m mt5_adapter.piloto_continuo

# 4) validação completa
.\.venv\Scripts\python.exe validacao\validar_completo.py --fases 1,2,3,4 --armar --serial R9XY1016R6V
.\.venv\Scripts\python.exe validacao\validar_completo.py --fases 5 --minutos 60 --armar --serial R9XY1016R6V

# 5) bateria de perfis (10 humanos, notas 0-10)
.\.venv\Scripts\python.exe validacao\bateria_perfis.py --ciclos 2 --serial R9XY1016R6V

# 6) ULTRA por voz/comando
adb -s R9XY1016R6V shell "am broadcast -a com.mascotecopilot.VALIDAR --es cmd 'modo ultra' -n com.mascotecopilot/.AcaoValidacao"
adb -s R9XY1016R6V shell "am broadcast -a com.mascotecopilot.VALIDAR --es cmd 'modo normal' -n com.mascotecopilot/.AcaoValidacao"
```

## Notas de segurança (inalteradas)
- Escudo financeiro: ordens financeiras continuam bloqueadas no APK.
- Ambientes sensíveis: mascote esconde.
- "Parou, não volta sozinho".
- O piloto só age na **conta demo**, com caps, teto de posições e kill-switch.
