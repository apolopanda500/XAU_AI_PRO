# Pesquisa de melhorias — renderização, robótica visual e desempenho (2026-11-12)

> Objetivo: elevar o Mascote Copilot a **10/10** em *aparência realista*, *eficiência* e
> *comprovação por teste* — sem adicionar biblioteca externa, sem quebrar as travas de
> segurança e sem inflar o APK.
>
> Cada item tem: **o que a fonte diz**, **o que já fizemos** e **o que fica no backlog**.

---

## 1. Fontes consultadas (documentação oficial, lida hoje)

| Fonte | O que foi extraído |
|---|---|
| Android — *Rendering overview* (`developer.android.com/topic/performance/rendering`) | foco em *overdraw*, hierarquia de views e Profile GPU |
| Android — *Reduce overdraw* | transparência custa caro; reduzir camadas e backgrounds invisíveis |
| Android — *Performance and view hierarchies* | hierarquia rasa, `FrameLayout` > aninhamento, custo de `layout/measure` na main thread |
| Android — *Shrink, obfuscate and optimize with R8* | R8 full mode: tree shaking, inlining, merging, obfuscação, resource shrinking |
| Android — *Preserve battery* | rádio (Wi-Fi/celular) é o maior consumidor; trabalho em lote, não em rajadas |

Conclusão transversal: **o gargalo real de um overlay animado não é o desenho, é a
frequência + alocação por quadro + leitura de estado persistente na main thread.**
Foi exatamente ali que aplicamos as correções deste ciclo.

### 1.1 Robótica / 3D / 4D / 5D (estado da arte, resumo técnico)

Conceitos consolidados que dá para aplicar em um mascote desenhado em Canvas (sem engine):

| Nível | Ideia | Como aplicar aqui |
|---|---|---|
| **3D** | volume, luz especular, oclusão, *yaw/pitch* | já aplicado em `Mascote3D` (sombra, especular, oclusão, cabeça que vira) |
| **4D** | 3D + **tempo** (animação contínua e expressão) | já aplicado: respiração, *bob*, piscada, expressões por humor, gesto 3D no toque |
| **5D** | 4D + **contexto/comportamento** (o corpo reage ao estado do agente) | já aplicado: aura por humor, braço que aponta, festa por nível, modo ULTRA |
| **LOD** (*level of detail*) | menos detalhe quando pequeno/longe/parado | **aplicado agora**: 30 fps em atividade, 10 fps em repouso |
| **Instancing / batching** | 1 chamada de desenho para N objetos | **aplicado agora** na GPU: 16 *quads* → 1 `glDrawArrays` |
| **Occlusion culling** | não desenhar o que está coberto | aplicável no backlog (mascote atrás de painel) |
| **Gaussian Splatting / NeRF** | reconstrução fotorrealista em tempo real | **fora de escopo**: exige modelo/asset e GPU; contraria "APK sem libs externas" |
| **Motion matching** | animação escolhida por contexto | aplicável no backlog (biblioteca de poses por setor) |
| **Compressão de textura (ETC2/ASTC)** | reduz banda de memória | **não se aplica**: o mascote é vetorial (Canvas), não usa textura |

---

## 2. Correções aplicadas neste ciclo (com prova)

### 2.1 A GPU nunca funcionava (bug real, provado)

`AceleradorGPU` usava `GLSurfaceView`, que **só cria superfície quando está anexado a uma
janela**. Como o acelerador roda dentro de um *service* de acessibilidade, não havia janela:
`pronto` nunca virava `true` e **100% das análises caíam no CPU**.
Além disso o campo `ctxContexto` jamais era atribuído (o `processar()` retornava
`fallbackCpu` na primeira linha).

**Correção**: contexto **EGL14 offscreen (pbuffer 4×4)** — funciona sem janela e sem Activity.

- Fim das alocações por quadro: buffers reaproveitados, bitmap 64×64 reutilizado, posições de
  atributo/uniforme em cache.
- 16 blocos em **1 draw call** (antes: 16 `glDrawArrays` + 16 `FloatBuffer` novos por quadro).
- Saída de 16 bytes lida direto de um `ByteBuffer` fixo.

**Prova (bateria in-app, aparelho SM-A057M / Android 15):**

```
OK | Acelerador de imagem (GPU offscreen + fallback CPU) |
     luma=true borda=true variancia=true gpuOk=true
     difLuma=0.000  modo=GPU  frio=147ms  quente=~1-5ms
```

`difLuma=0.000` = **GPU e CPU concordam exatamente** na mesma imagem.
Frio = primeira chamada (cria contexto + compila shader). Quente = uso real no loop.

### 2.2 Estado persistente lido a 30 fps (bug de desempenho)

O `onDraw` do corpo criava `new ForjaMascotes(ctx).obterAtivo()` **a cada quadro** — e a
migração de heróis regravava o JSON do grimório em toda chamada. Resultado: ~30 leituras de
`SharedPreferences` + até 30 gravações de JSON **por segundo**, na main thread.

**Correção dupla:**

1. `ForjaMascotes.VERSAO_FORJA` — a migração só roda quando a versão de definição muda
   (antes: `alterou = true` em toda passada).
2. `nivelCache` no avatar — o nível é relido no máximo a cada 5 s.

### 2.3 Animação sem LOD (bateria da noite)

O loop era fixo em **33 ms (30 fps) para sempre**, mesmo com o mascote parado.
Agora é adaptativo: **33 ms** por 1,5 s após qualquer atividade (andar, festa, braço,
expressão) e **100 ms (10 fps)** em repouso — o suficiente para respiração/piscada.
Em uma noite de 8 h isso corta ~2/3 dos quadros quando ele está quieto.

### 2.4 Tela sempre ligada e voz sem a janela do Google

- `FLAG_KEEP_SCREEN_ON` nas três janelas do mascote (corpo, handle e painel), com
  `manterTelaLigada(boolean)` para alternar em tempo real pelo comando "manter tela".
- `VozActivity` passou a ouvir pelo **`SpeechRecognizer` direto** (sem UI). O
  `RecognizerIntent` do Google virou **último recurso**, usado só se o caminho invisível
  falhar — a janela do Google não aparece mais no fluxo normal.

---

## 3. Backlog priorizado (o que ainda vale a pena)

| # | Item | Ganho esperado | Risco |
|---|---|---|---|
| 1 | **Pool de `Paint`** em `Mascote3D` (85 alocações por quadro) | menos GC, jank menor | visual (médio) — precisa de comparação de prints |
| 2 | **Occlusion/dormência**: parar o desenho quando o mascote está atrás de painel ou tela apagada | bateria | baixo |
| 3 | **R8 full mode** no build manual (`d8 --release` + shrinking de recursos) | APK menor, startup mais rápido | baixo, mas o build é sem Gradle |
| 4 | **`gfxinfo` como critério de aceite** no soak (já coletado em `validar_longa.py`) | prova objetiva de jank | nenhum |
| 5 | **Motion matching**: poses por setor (jogo/anúncio/finanças) | percepção de "vida" | baixo |
| 6 | **Cache de `Path`** por forma (as formas são fixas) | menos alocação | baixo |
| 7 | **`HardwareRenderer` de camada** (`setLayerType`) só durante o gesto 3D | menos overdraw no efeito | médio |

---

## 4. O que **não** vamos fazer (e por quê)

- **Gaussian Splatting / NeRF / modelo 3D importado**: exige asset pesado e GPU dedicada,
  contraria a regra "APK sem libs externas" e aumentaria o download em dezenas de MB.
- **Renderização em thread separada com `RenderThread` customizado**: ganho marginal para um
  personagem vetorial pequeno; alto risco de *tearing* no overlay.
- **Qualquer atalho que desligue o escudo financeiro, acesse banco ou capture senha**:
  linha vermelha do projeto (`docs/LEGAL.md`).

---

## 5. Como isso será provado

Ver `docs/VALIDACAO_LONGA.md` — níveis T0…T5, critérios numéricos e pasta de evidências
(`relatorios/<data-hora>/`: `medicoes.csv`, `medicoes.json`, `resumo.md`, `logcat_erros.txt`,
prints de tela).