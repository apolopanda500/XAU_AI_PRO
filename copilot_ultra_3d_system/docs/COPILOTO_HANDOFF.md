# RESUMO DE SESSÃO — MASCOTE COPILOT (para reinício limpo)

> Atualizado em 2026-11-11 · commit HEAD `8f057c5` · repo: `https://github.com/apolopanda500/mascote-copilot`

## Estado do projeto neste commit

**Raiz:** `C:\Users\Micro\mascote-copilot\` (sessão anterior estava em `robo_android_videos`, agora excluída).
**Trabalhar sempre** neste diretório. O `.venv` está recriado com Python 3.13 + `numpy>=2`.
**APK:** `apk\out\mascote-copilot.apk` · pacote `com.mascotecopilot` · app_label "Mascote Copilot".
**Testes:** `bateria/rodar.py --unitarios` e `--telas` → **28 + 14 verdes**.

## Decisões tomadas nesta sessão

- Projeto renomeado: `robo-android-videos` → **`mascote-copilot`** (pacote `com.mascotecopilot`)
- Mascote só responde a ações reais (spam de sugestões removido); modo fantasma anti-interferência; migrado para fora dos caminhos de esconderijo; tamanho único, 3 opções PEQUENO/MÉDIO/GRANDE.
- Núcleo IA: `CerebroOnline` (Gemini), `CerebroIA` (PT-BR razoá local), `VozIA` (STT+TTS), `MascoteAcoes` (20+ ações de sistema), `MascoteProgress` (RPG: XP, nível 1–50, títulos, habilidades, `mascote_progress.json` em `/sdcard/Android/data/com.mascotecopilot/files/`), `Escaneador` de apps e corretoras (finance keywords).
- Config in-app: perfil do mascote (nome, sexo, cor corpo/olhos/antena, tipo antena, frente de trabalho, modo de fala, ferramentas, SUPER IA: 0=offline, 1=Wiki, 2=Gemini c/ chave).

## Pendente / em aberto

1. **Acessibilidade**: o APK abre `Máscaras/Serviço › Acessibilidade › Mascote Copilot (serviço de automação)` e pede "Permitir". Usuario precisa liberar manualmente (é permissão sistema-level, não dá para dar via adb e não deve ser dada à força).
2. **Supervisão PC**: pare/inicie `robo_24h.py` após confirmar; a meta do dia está zerada. Ver `logs\robo_AAAA-MM-DD.log`.
3. **Robô trader e appalvo**: hoje só `o pacote do app-alvo (foco.json)` é confirmado como alvo. O appalvo deve ser incluído no perfil do usuário antes de ligar o robô.
4. **Antigravity/CLI**: nada instalado global — tudo roda via `.\.venv\Scripts\python.exe`.
5. **`cmd/pwsh` PID 15576/4444** ficaram com cwd na pasta antiga `robo_android_videos` e impedem `Remove-Item`. Nova sessão pros trabalhos futuros.

## Comandos de retomada

```powershell
# estado da sessão
git log --oneline -3
git status

# testes
.\.venv\Scripts\python.exe bateria\rodar.py --unitarios
.\.venv\Scripts\python.exe bateria\rodar.py --telas

# robô
.\.venv\Scripts\python.exe robo_24h.py              # 24/7 estavel
.\.venv\Scripts\python.exe robo_24h.py --parar     # parar
New-Item STOP_ROBO.txt -ItemType File               # emergencia

# APK (precisa desinstalar antes de instalar)
cd apk
.\build.ps1
adb uninstall com.mascotecopilot
adb install out\mascote-copilot.apk
```

## Como reabrir num cmd limpo

```powershell
cd C:\Users\Micro\mascote-copilot
# se precisar recriar ambiente:
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe -m pip install "numpy>=2"
```

**Próximo passo recomendado (pós-reboot):**
1. Apague `STOP_ROBO.txt` se existir. 2. Ligue o app no celular. 3. Conceda Acessibilidade. 4. Ligue o robô pelo botão. 5. Verifique `logs\` dentro de 5 minutos.
