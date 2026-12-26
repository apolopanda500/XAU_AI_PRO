# COPILOT ULTRA 3D — Ciclo de Trabalho Autônomo (Registro Real)

> Registro vivo do ciclo em execução no celular real (Android, acessibilidade).

## Como o ciclo trabalha (não é simulação)

1. **Estudo**: `CicloTrabalho.tick()` varre a árvore de acessibilidade (até 400 nós) e
   monta o mapa da plataforma de vídeos/recompensas.
2. **Aprendizado de missões**: identifica missões com valor (R$ ou moedas) e progresso
   ("3/10" ou "30%") e guarda num catálogo persistido.
3. **Prioridade**: escolhe a missão com maior retorno estimado
   (`score = valor * (1 - progresso) * perto`) e a leva até **100%** clicando na ação
   certa (assistir vídeo, continuar, etc.).
4. **Execução**: coleta recompensas seguras (nunca CTA de loja/convite) → entra em seção
   → assiste vídeo (swipe no feed) → espera e fecha anúncios.
5. **Travas**: nunca clica em instalar/comprar/pagar/sacar/login/convite/link; respeita
   a espera dos anúncios; volta de telas sem saída; pausa por emergência (botão vol-down x3).
6. **Persistência**: memoria viva + eventos de tela + HUD + logcat tag `CopilotTask`.

## Tipos de anúncio e tratamento real

| Formato | Comportamento |
|---|---|
| Vídeo recompensado com contagem (`15s`, `35s`) | NUNCA toca na tela; espera `máx(5s configurado, (contagem + 2)s)`; só então tenta fechar o X seguro. |
| Intersticial / tela cheia | Detecta por texto/pacote; espera configada; fecha X no canto. |
| Native / banner no feed | Ignora; feed avança normalmente. |
| Anúncio jogável | Detecta (`jogar`, contagem) e não toca (evita abrir jogo). |
| Pesquisa/loja (Instalar/Abrir) | Armadilha detectada → nunca toca; volta/cierra. |

**Armadilhas registradas**: `instalar`, `continuar`, `abrir`, `jogar`, `saiba mais`,
`comprar`, `convite`, `link`, `enviar`.

## Evidências de execução (coleta em tempo real)

- Logcat: `adb logcat -s CopilotTask:I` → `work_long.log` / `C:\Users\Micro\AppData\Local\Temp\opencode\work_long.log`
- Tela: screenshots `run2\*.png`
- Top do app: `adb shell dumpsys activity activities | findstr topResumedActivity`

## Estado atual (pós-correções desta rodada)

- ✅ `TarefasAutomaticas.appAlvo` → `com.kwai.video` (dependia de `<queries>` no manifest).
- ✅ Ciclo roda a cada 2s com batida a cada 60s (evidência de vida).
- ✅ AdSweeper com contagem real do anúncio (`Anuncios.kt`).
- ✅ Missões com prioridade por retorno e foco até 100%.
- ✅ Blocos de armadilhas (convite/link/send), telas de anúncio e lista de tarefas.
- ✅ Mascote (overlay) reinicia junto com o serviço de acessibilidade.
- ✅ Contadores resetam na chegada de uma nova versão de build (medição limpa).
- ⚠️ Cloud (`Render /conta/sessao`) ainda não publicada; in-app fica em modo local.

## Métricas esperadas

- vídeos assistidos (swipes) · recompensas coletadas · anúncios fechados · missões em 100%.
- Nada é inventado: cada número vem de evento real do toque/coleta/fechamento.
