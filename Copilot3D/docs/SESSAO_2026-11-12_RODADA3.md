# Rodada 3 — Copilot de verdade (12/11/2026, fim de tarde)

## Bugs críticos corrigidos (relatados pelo usuário)

| Relato | Causa real | Correção |
|---|---|---|
| "abre sozinho e invoca o mascote" | `WatchdogReceiver` religava o mascote **a cada minuto**, ignorando o PARAR | `EstadoMascote` (fonte única): parado = watchdog **desarmado**, flag off, overlay derrubado, loop parado. O boot e o app também respeitam |
| "fecha tudo que eu abro (WhatsApp, Telegram…)" | (a) detecção de vídeo em tela cheia via GPU tratava **qualquer vídeo** como anúncio; (b) apps pessoais entravam na lista de "armadilha" e o agente apertava **VOLTAR**; (c) o detector de anúncios varria **qualquer** tela e clicava em "X"/"Fechar" | `AmbientesSensiveis.ehPessoal()` (de mãos dadas), detecção de ad **exige marcador de texto**, detector só age em **contexto de anúncio**, **nunca mais** VOLTAR/HOME automático, oferta não fecha por posição |
| "sombra da notificação esconde o mascote" | janela `TYPE_APPLICATION_OVERLAY` fica abaixo da system UI | janela `TYPE_SYSTEM_ERROR` (acima da sombra), corpo **transparente** (alpha 0,92) e **menor** (×0,86) |
| "arrastar trava nos cantos" | soltar não limitava a posição | arrasto **limitado à tela** e solta 100% visível; **nunca** prende em canto |

## Novidades

- **Nível/XP congelados** → o progresso passou a ser o **contador de aprendizados**
  (validados / pendentes / invalidados), com histórico do que o mascote aprendeu.
- **Validação de aprendizado em tempo real**: cada passo repetido do roteiro humano
  é conferido (a tela mudou?) → `VALIDADO` ou `INVALIDADO` na hora; o que falha
  não é repetido.
- **Motor de evolução**: estratégia que funcionou pesa mais no colapso; a que falhou
  perde força; habilidades se liberam por aprendizado validado.
- **Biblioteca de IA**: 11 provedores (Groq/Cerebras/OpenRouter/Ollama local/grátis
  primeiro) com fallback automático quando o Gemini não responde.
- **Cotações reais ao vivo** (Binance/Coinbase/Yahoo) alimentando o módulo MERCADO,
  com o botão **AO VIVO** e o comando do próprio mascote ("cotar BTCUSDT").
- **Arsenal completo**: abrir/fechar, tocar, digitar, rolar, copiar/colar, volume,
  brilho, wifi, bluetooth, busca, link, print — e tarefas compostas ("abre o telegram
  e digita olá") executadas passo a passo, com o mascote visível a cada etapa.
- **Setores e metas**: jogos, sites de tarefa, anúncios, social, produtividade e
  finanças — detecta a tela, extrai a meta, rastreia o progresso e dá o próximo passo.
- **Vozes por arquétipo em português** (Sasuke, Goku, Sakura, Coach, Mestre,
  Narrador…) com **modificador de voz local** (TTS → WAV → mudança de tom/formantes
  offline, sem app pago).
- **Menu de comandos no toque longo** (COTAR, MERCADO, TEXTO, VOZ, PAUSA).

## Validação

- **43/43 testes** no aparelho (celular).
- **23/23** no simulador do PC (`apk/tools/SimuladorPC.java`, mesmo código do APK).
- Emulador: bloqueado por falta de virtualização/SLAT nesta máquina (documentado).
