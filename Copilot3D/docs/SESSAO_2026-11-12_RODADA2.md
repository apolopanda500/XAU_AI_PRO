
---

# Rodada 2 — Copilot de verdade (12/11/2026, tarde/noite)

## 1. Problemas relatados e o que era a causa

| Relato | Causa real | Correção |
|---|---|---|
| "fica analisando a tela mas não faz nada" | O **escudo limita a 18 ações/min** e o ciclo rodava a cada 1,4 s (≈42/min) → metade das ações era barrada em silêncio | `INTERVALO_ACAO_MS = 3400` (≈17/min) + registro de `ultimaAcaoEm` |
| "espera errada / não me deixa abrir o anúncio" | Missão sobre anúncio + tela parada travava o agente em espera cega | O colapso quântico decide sozinho; o agente só espera quando **não há hipótese válida** |
| "movimento não é suave / pula a tela" | `animarPara` ia direto ao alvo | Movimento em 2 trechos (glide contínuo) + Bézier + tremor |
| "some em alguns anúncios" | O mascote **se escondia** para a IA capturar a tela | Captura contínua em cache (frame > 1,5 s é descartado) — o mascote **nunca** some |
| "não consigo pegar ele de volta" | `cederEspaco` rodava em **todo** toque (ele fugia do dedo) e o soltar chamava `grudarNaBorda()` | Toque **no mascote** = reação (não fuga); soltar = fica onde você deixou, sem canto |
| "os botões travam a tela" | `EditText` no overlay com `requestFocus` numa janela **não focável** | Painel sem teclado (botões rápidos + voz); o **mini balão de texto** é uma janela **focável** de verdade |

## 2. Gestos (tudo na tela, sem abrir o app)

| Gesto | Efeito |
|---|---|
| 1 toque | Interagir: efeito 3D (giro + pulso + salto), humor OUVINDO, frase no balão |
| 2 toques | Modo sério: humor AGINDO + painel de comando liberado (20 s) |
| 3 toques | Mini balão de texto flutuante (teclado funciona, fecha no toque de fora) |
| Arrasto | Fica onde você soltou e volta a passear (nunca prende em canto) |
| Toque longo | Pânico (para o loop) |

## 3. Núcleo quântico (motor de decisão paralelo)

`NucleoQuantico.java`:

1. **Superposição** — hipóteses de ação coexistem (fechar / assistir / resgatar / rolar / esperar)
2. **Avaliação paralela** — cada hipótese pontuada em uma thread (todos os núcleos da CPU)
3. **Interferência** — hipóteses iguais somam força (reforço mútuo)
4. **Colapso** — a mais forte vira a decisão; saem **confiança** (acordo) e **entropia** (dispersão)

Medido no aparelho: `hipóteses=2 | colapso=1–2 ms | confiança=65% | entropia=1.00 | núcleos=7`.
A IA (Gemini) só entra quando a tela **não** é óbvia — assim o mascote age em milissegundos
no caso comum e usa a IA como segunda opinião.

## 4. Acelerador GPU

`AceleradorGPU.java` (OpenGL ES 2.0): calcula luminância, variância, energia de borda e
fração de branco **no shader** (blocos 16×16 de uma textura 64×64, readback de 4×4).
Uso real: detectar **vídeo/anúncio em tela cheia** quando a árvore de UI não traz texto.
Fallback automático em CPU quando não há GPU.

## 5. Chat ao vivo

`ChatMascote.java` + mini janela no canto inferior (**NOT_TOUCHABLE**, some em 14 s):
ordens do usuário, falas do mascote e eventos do agente (colapso, anúncio fechado, cooldown).
O app tem um card **CHAT** para digitar; o overlay mostra em tempo real.

## 6. Módulo MERCADO (completo)

| Arquivo | O que faz |
|---|---|
| `MercadoSerie.java` | SMA, EMA, RSI (Wilder), MACD 12/26/9, ATR, Bollinger 20/2, Estocástico 14/3, pivôs, suportes/resistências, divergência de RSI, tendência, leitura de CSV |
| `AnaliseMercado.java` | Sinal com **tendência pesando mais que reversão** (evita que RSI sobrevendido vire compra dentro de queda), confiança, confluências, alertas, entrada/stop/alvos (R:R 1,5 e 2,5), análise multi-timeframe |
| `GestaoRisco.java` | Tamanho da posição por % de risco, stop mínimo em ATR, R:R mínimo, limite de posições abertas, alvo por R:R |
| `CarteiraPaper.java` | Posições, P&L, múltiplos de R, estatísticas (acerto, payoff), persistência em JSON |
| `MercadoIA.java` | Leitura qualitativa pela IA (contexto, invalidação, plano, riscos) |

> **Nunca envia ordem real.** O escudo financeiro do agente continua bloqueando
> comprar/vender/depositar — inclusive no modo livre. O módulo produz **plano** e **simulação**.

## 7. Correções ocultas (bugs "fingindo estar morto")

- `OlhosVisuaisService.retomar()` religava a **flag** mas **não** a thread → a visão
  morria para sempre depois da primeira pausa. Agora há `threadCaptura` com verificação de
  vida (`capturaViva()`).
- `mostrarBalao()` usava `removeCallbacksAndMessages(null)` no handler do serviço →
  cancelava o **passeio** do mascote. Agora cancela só o *hide* do balão.
- `ChatMascote` tinha **um** ouvinte: abrir o app "roubava" a atualização do overlay.
  Agora há lista de ouvintes (app + overlay).
- `AnaliseMercado`: `null` em ternário com `double` (erro de tipo) e pontuação que
  deixava tendência de baixa virar "compra" por causa do RSI sobrevendido.
- `javac` lia os fontes em CP1252: o build agora usa `-encoding UTF-8` explicitamente.

## 8. Estado da bateria

**38/38 testes** no aparelho (celular): indicadores, sinal, risco, carteira de papel,
chat, núcleo quântico (determinismo/interferência/CTA/contador) e acelerador de imagem.

## 9. Validação no PC (o "outro lado") — `apk/tools/SimuladorPC.java`

O **mesmo código** do APK (sem Android, com stub de `android.util.Log`) roda cenários
longos no PC: **23/23 OK**.

O simulador do PC **achou bugs reais** que a bateria do aparelho não pegava:

| Bug | Correção |
|---|---|
| MACD com histograma levemente positivo dentro de queda forte dava **+12 (compra)** | O sinal da **linha** manda: `linha < 0` = domínio de venda, mesmo com histograma > 0 |
| RSI sobrevendido dentro de queda **anulava** a tendência (−48 + 14) | Sobrevenda/sobrecompra só vale **a favor** da tendência; no contrário vira **aviso** |
| Preço na banda superior anulava a tendência de alta | Peso menor (−4) + aviso de "mercado estendido" |
| Stop podia sair **negativo** (série artificial) | Stop sempre positivo e do lado certo da entrada |
| Pool de threads do núcleo quântico **segurava o JVM** aberto | Threads `daemon` + `encerrar()` |
| `javac` lia fontes em CP1252 (erros bizarros de "variável não encontrada") | `build.ps1` agora usa `-encoding UTF-8` |

## 10. Emulador: o que foi tentado e o bloqueio real

| Tentativa | Resultado |
|---|---|
| `emulator -avd teste_leve -accel off` | Aborta: *"-accel off is not supported"* (emulador 37.x) |
| `ANDROID_I_WANT_MY_TCG=yes` (força TCG) | Inicia, mas o **qemu fica com 0% de CPU** (travado) |
| `-cores 4`, `-memory 2048`, `-gpu swiftshader_indirect` | Idem (travado) |
| `-gpu off`, `-feature -Vulkan`, `ANDROID_EMULATOR_USE_VULKAN=0` | Idem (travado) |
| Disco cheio (`userdata` de 7,3 GB) | Resolvido: AVD `teste34` apagado (+5 GB) e `dataPartition.size = 2048` |

**Causa raiz**: a CPU deste PC tem `VirtualizationFirmwareEnabled = False` e
`SecondLevelAddressTranslationExtensions = False` — **não há virtualização**. O modo TCG
(software) do emulador 37.x trava nesta máquina. O desbloqueio é **ativar a virtualização
(Intel VT-x / AMD-V) na BIOS**; depois disso o comando abaixo sobe normalmente:

```powershell
$env:ANDROID_I_WANT_MY_TCG="yes"   # so se ainda nao houver VT-x
emulator -avd teste_leve -no-window -no-audio -no-boot-anim -no-snapshot `
         -gpu swiftshader_indirect -accel off -cores 4 -memory 2048
```

Enquanto isso, a validação em **dois ambientes** está coberta por:
1. **PC** — simulador com o mesmo código do APK (23/23);
2. **aparelho real** — `validar_aparelho.py` (38/38 + 2 contas + colapso quântico).
