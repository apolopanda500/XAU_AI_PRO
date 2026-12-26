# PROGRESSO — Robô de Vídeos Android (o app-alvo)

> Atualizado em 2026-11-11. Fonte única do estado real do projeto.

## O que é
- **Robô Python (PC)** controlando um Android real via ADB → `executar_20min.py` / `robo_24h.py`
- **APK nativo** `com.mascotecopilot`: mascote interativo, painel flutuante, interruptor ON/OFF na notificação
- **Um robô, um app**: só UM atua por vez; o APK nunca roda o RoboService sozinho.

## Estado atual (2026-11-11)
- App **zerado como primeiro acesso** (contadores 0, robô DESLIGADO, botão LIGAR)
- Robô **não sai da tela de vídeos** - só coleta tudo quando a meta do dia é batida
  (coleta final única por dia via `logs/coleta_AAAA-MM-DD.done`)
- **Motores de IA (ensemble)** em `motores.py`: ui_tree (1.0) > template/heuristica (0.85) — log mostra qual motor decidiu
- **Conquistas** só abrindo quando `metas.batida()` (evita ficar preso na tela)
- **Loop blindado**: exceção em um ciclo loga e segue; supervisor 24/7 reinicia sozinho
- **Escape de app externo**: fora do app-alvo por 3 ciclos → HOME + monkey relaunch
- **dump_ui com lock global** (MonitorUI + executor não brigam mais pelo uiautomator)
- **x_cinza.png** template criado; detecção multi-escala com guarda de tela uniforme

## APK (com.mascotecopilot) - estado
- `RoboOverlayService`: painel SEM quadrado de fundo; só o mascote solto
- **Controles ocultos**: toque longo no mascote revela/esconde botões 👁 ↺ ⚙ ⏻ + contadores
- **Mascote "vivo"** (`MiniRoboView`): orelhinhas, cauda, piscar, olhos passeando, respiração,
  sem rosto de tela/visor, modo dormido (Zzz) quando desligado
- **Interação**: toque = carinho/pular/cócegas por região (cabeça/corpo/barriga) + haptics;
  corações soltos em volta do corpo (partículas APERTADAS juntas); fala miúda flutuante (sem balão/caixa)
- **Toques visíveis**: ondulação (`RippleView` no Service) + o mascote **voa até o botão de fechar** (`irAteBotao`)
  ao fechar um anúncio, aperta visualmente, ondulação dupla, e volta para casa
- **PERMISSÃO de saída da tela**: app nunca trava por permissão — `permissoesOk()` nunca retorna false;
  sem "Sobre outros apps" ele só registra botão/fecho; overlay só inicia com permissão (sem BadTokenException)
- Banner/notificação ON/OFF: `NotificacaoRobo` (+ flag compartilhada `/sdcard/Android/data/com.mascotecopilot/files/robo_ligado.txt`)

## Regras operacionais consagradas
1. **Sempre desinstalar o APK antigo antes de instalar** (`adb uninstall com.mascotecopilot` → `adb install`)
   — prefs/flag são zerados; a flag `robo_ligado.txt` é RECREADA pelo PC (chave.py ligar())
2. Permissões: conceder via `pm grant POST_NOTIFICATIONS` + `appops set ... SYSTEM_ALERT_WINDOW allow` (dev)
3. Nunca commitar: `logs/`, `metas.json`, `eventos.log`, `supervisor*.txt`, `*.pid`, `robo.lock`, `bateria/saida/`
4. `bateria/` deve estar rastreada (a suíte de testes) — só `bateria/saida/` ignora
5. CI (`ci.yml`): `test_imports.py` + `py_compile` em todos os módulos

## Comandos essenciais
```powershell
# Testes (seguros, não tocam no celular)
.\.venv\Scripts\python.exe bateria\rodar.py --unitarios --telas   # 28+14 ok
.\.venv\Scripts\python.exe test_ciclo.py

# Robô no ar
.\.venv\Scripts\python.exe robo_24h.py                          # 24/7 (re-liga sozinho)
.\.venv\Scripts\python.exe robo_24h.py --parar                  # parar
# STOP de emergência: criar STOP_ROBO.txt

# APK
cd apk; .\build.ps1                                              # compilar+assinar
adb uninstall com.mascotecopilot; adb install out\mascote-copilot.apk    # instalar limpo
```

## Árvore (resumo)
```
mascote-copilot/
├── executar_20min.py      # executor (fluxo principal blindado)
├── robo_24h.py            # supervisor 24/7
├── motores.py             # ENSEMBLE IA: ui_tree > template (novo)
├── metas.py / eventos.py / guarda_x.py / aprendizado.py / trava.py / chave.py
├── monitor_ui.py          # thread de fundo (árvore de UI fresquinha)
├── ui_tree.py / ad_closer.py / vision.py / estado.py / navigator.py
├── bateria/               # suíte de testes (unitários, telas reais, UI, aprendizado)
├── assets/templates/      # templates de botões calibrados
├── apk/                   # APK nativo: MainActivity + RoboOverlayService + MiniRoboView
└── docs/                  # PROJETO.md · LEGAL.md · CONQUISTAS.md · PROGRESSO.md (este)
```

## Pendente / próximos passos
- Validação end-to-end com o usuário: ligar→confirmar→"Confirmar" tocar app, observar o mascote
  voando até o botão nos próximos anúncios reais
- Mover o texto do diálogo de confirmação (cita "permissão de armazenamento" — desatualizado)
- Possibilidade de tela de "primeiro acesso" (onboarding NOVO) — solicitada, ainda não implementada

