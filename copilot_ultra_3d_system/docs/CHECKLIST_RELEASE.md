# Checklist de Release — Copilot Ultra 3D System

> Use antes de **toda** tag `v*` que for para o GitHub Releases.
> Execute no PowerShell a partir da raiz do repositório.

## 0. Pré-requisitos (1 vez)

- [ ] `git remote -v` aponta para `apolopanda500/copilot-ultra-3d-system` (HTTPS)
- [ ] `gh auth status` mostra conta autenticada com acesso `repo`
- [ ] `local.properties` existe em `android-mascot-app/` **e** na raiz com `copilot.hub.token=<HUB_TOKEN>` (ou env `COPILOT_TOKEN`)
- [ ] JDK 17 disponível (sistema ou Gradle-provisionado)

## 1. Higiene do repositório

- [ ] `git status --short` — working tree limpo (ou itens untracked são `.idea/`, `docs/*.png`, `screenshots/`)
- [ ] `git log --oneline -1` — commit atual é o desejado para o release
- [ ] `.gitignore` cobre `local.properties`, `*.jks`, `.env`, `.idea/`
- [ ] Nenhum `TODO` / `FIXME` blocker introduzido no último commit
- [ ] `docs/ESTADO_ATUAL_PROJETO.md` atualizado com a versão nova

## 2. Build local (Windows)

```powershell
cd android-mascot-app
$env:JAVA_HOME = "C:\Users\Micro\AppData\Local\Temp\opencode\jdk17\jdk-17.0.13+11"  # reextrair jdk17.zip se a pasta sumir
.\gradlew.bat assembleRelease
```

- [ ] `BUILD SUCCESSFUL`
- [ ] APK gerado em `app\build\outputs\apk\release\app-release.apk` (~88 MB, `versionCode=3`, `versionName=1.1.0-HC`)
- [ ] Verificar `versionCode` incrementado no `app\build.gradle.kts` se for release de loja (opcional; releases de GitHub podem reusar o mesmo)

## 3. Instalar e validar no aparelho

```powershell
adb -s R9XY1016R6V install -r app\build\outputs\apk\release\app-release.apk
adb -s R9XY1016R6V shell monkey -p com.seuprojeto.copilot -c android.intent.category.LAUNCHER 1
sleep 5
```

- [ ] App abre sem crash (logcat: `adb logcat -d -s AndroidRuntime:E | Select-Object -Last 10`)
- [ ] Aparece `MODO DE TRABALHO AUTOMÁTICO` na aba Núcleo
- [ ] Botão **🎭 Mascote** liga/desliga o overlay
- [ ] **Toque 1x** no mascote → reage (não toca em nada na tela)
- [ ] **Toque 2x** no mascote → abre o mic (bolha "🎙️ Ouvindo você... fale agora."); conferir que **não** abre sozinho após 14 s sem toque
- [ ] **Toque 3+** no mascote → acrobacia/animação
- [ ] **Toque longo** → recolhe no canto (rosto espiando)
- [ ] Aba `Arena & Ajustes` → botão **ATIVAR MODO ULTRA** funciona e faz o toggle (toast/bolha "Modo Ultra ativado")
- [ ] Aba `Mercado` → `● Conectado — dispositivo e Hub sincronizados`
- [ ] Botão **Abrir MetaTrader 5** abre o app MT5 no celular
- [ ] Botão **Atualizar fila** atualiza contador de ordens

## 4. Validação funcional no Hub

```powershell
$env:COPILOT_TOKEN = "<TOKEN_DO_LOCAL.PROPERTIES>"
python scripts\validate_100_percent_e2e.py
```

- [ ] **8/8 testes aprovados** (T04 `Fila de Comando Remoto` exige `X-Copilot-Token` correto)
- [ ] `docs\RELATORIO_HOMOLOGACAO_100_E2E.md` atualizado (o script sobrescreve)

## 5. Checklist rápido de UX (5 min)

- [ ] Tela Núcleo sem duplicação de botões (cada ação existe em um só lugar)
- [ ] Nenhuma tabela técnica visível (`CONEXÕES REAIS` enxuta, sem PIN/token na tela)
- [ ] Ranking Global carrega dados reais de `/v7/ranking`
- [ ] `MODO ULTRA` só no rodapé da aba Arena (não clicável no topo)
- [ ] Aba Mercado: botão vermelho `🛑 PARADA DE EMERGÊNCIA` funciona (ou está claramente desabilitado/habilitado com confirmação)

## 6. Criar a tag e push

```powershell
cd ..   # raiz do repo
git tag -a v9.8.0 -m "Copilot Ultra 3D System v9.8 - <breve descrição>"
git push origin main
git push origin v9.8.0
```

- [ ] CI `Build Android Mascot APK & Validate Hub` passou no `v*` (ou aguardar)
- [ ] Job `build-android-release` verde
- [ ] Job `validate-hub-python` verde

## 7. Verificar a Release no GitHub

```powershell
gh release view v9.8.0 --repo apolopanda500/copilot-ultra-3d-system
gh release list --repo apolopanda500/copilot-ultra-3d-system --limit 3
```

- [ ] Release `v9.8.0` existe e está **publicada** (não draft)
- [ ] Asset `app-release.apk` anexado (upload feito por `softprops/action-gh-release@v2`)
- [ ] Autor: `github-actions[bot]`

## 8. Pós-release (opcional)

- [ ] Notificar usuários do WhatsApp/Telegram com o link da Release
- [ ] Adicionar linha no `README.md`
- [ ] Atualizar `docs/ESTADO_ATUAL_PROJETO.md` com a nova tag

---

## Notas rápidas

- **Tag duplicada?** `git tag -d v9.8.0 && git push origin :refs/tags/v9.8.0`
- **CI falhou?** Ver `gh run view <ID> --repo apolopanda500/copilot-ultra-3d-system`
- **Token errado (T04 401)?** O token do `local.properties` deve ser **exatamente o mesmo** de `COPILOT_TOKEN` nas variáveis de ambiente do Render (Environment → Environment Variables → COPILOT_TOKEN)
- **Disco C: cheio?** Faça limpeza antes: `%TEMP%`, `~/.gradle/caches/<ver>` (exceto a versão em uso), `~/.gradle/jdks/`
