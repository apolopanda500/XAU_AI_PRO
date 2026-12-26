# 🤝 Coordenadas entre os Agentes — Copilot Ultra 3D System

Divisão de trabalho, ownership e regras para zero conflito. Complementa o `ESTADO_ATUAL_PROJETO.md`.

## Papéis

| Agente | Nome interno | O que faz (principal) | O que NÃO faz |
|---|---|---|---|
| **Agente A** | Build & Release Engineer | Build verde, CI/CD, testes (stress/doctor/validators), commits limpos, tags, release no GitHub | Não mexe em UI/textos sem necessidade |
| **Agente B** | Engenheiro de Produto | UI, telas, textos, onboarding, redesign, app no aparelho | Não mexe em CI/scripts de release |
| **Agente C** | Pesquisador & Validador | Pesquisa/comparação, validação de APIs/hub, laudos, documentação | Não edita código-fonte do app |

## Ownership de arquivos

| Área | Dono | Arquivos |
|---|---|---|
| CI/CD | **A** | `.github/workflows/*`, `render.yaml` |
| Scripts de teste/validação | **A** | `scripts/*` |
| Build/gradle | **A** | `build.gradle.kts`, `settings.gradle.kts` |
| App (UI, abas, telas, textos) | **B** | `MainActivity.kt`, `*Activity.kt`, `ui/design/*`, `CopilotDesignSystem.kt`, `OnboardingWizardActivity.kt` |
| Motor de gênero | **Compartilhado A+B** | `GenderSystemReal.kt`, `NextGenSilhouetteRenderer.kt` |
| Pesquisa, benchmarks, laudos | **C** | `docs/PESQUISA_*.md`, `docs/RELATORIO_*.json` |
| Hub na nuvem (FastAPI) | **A+C** | `nuvem_mcp_hub/*` |
| Docs gerais & árvores | **Compartilhado** | `docs/*` (combinar antes) |

## Regras de convivência
1. Antes de editar arquivo do outro, olhar `git diff` — risco de sobrescrever trabalho alheio. Se houver alteração não commitada de outro agente, **nunca descartar** — adaptar por cima ou perguntar.
2. `git add` seletivo (nunca `git add -A` cego). Commits pequenos, escopo claro.
3. **Build único compartilhado**: uma `assembleRelease` por rodada; quem roda instala no `R9XY1016R6V` com `adb install -r`.
4. Release (tag `v*`) só com: build verde + app testado no aparelho + validators verdes.
5. Se dois agentes precisam do mesmo arquivo ao mesmo tempo, dividir por seções e registrar o acordo no commit.
6. Nenhum agente desinstala/reinstala o app sem avisar — mexe no estado do aparelho (e do usuário).

## Estado atual (17/11 · pós-v10.0.2)
- ✅ Gênero real (GenderSystemReal) funcionando no aparelho (troca masc ⇄ fem)
- ✅ Onboarding premium + gestos corretos
- ✅ 4 abas organizadas por setor; zero texto técnico; logs só na Central de Atividades
- ✅ Notificação imortal reconstruída; barras/topbar/pill restauradas
- ✅ Build `assembleRelease` verde; CI verde em `main`; release v10.0.2 pública (APK anexado)
- ✅ `stress_test_2000_cycles.py` → APROVADO_10_10 · `doctor_copilot_360.py` → 7/7 OK
- ✅ Hub quantum: **5/5** (testes com token local padrão — não usar o token de produção nos testes)
- ✅ `ARVORE_DO_PROJETO.md` (254 linhas, sem lixo de `.venv/`) + `ARQUITETURA_CAMADAS.md`
- 🔧 Agente B em andamento: `MainActivity.kt` (prévia ao vivo na Arena / catálogo 12 corpos)
- 🔧 Agente C em andamento: `_collect_urls.py` (coleta de URLs para validação/comparação)

## Definition of Done (10/10)
- [ ] Build verde no CI em `main`
- [ ] App aberto e percorrido 100% (4 abas) no R9XY1016R6V sem crash
- [ ] Doctor360 7/7 OK · Validadores de UI 15/15 OK · Stress 2000 APROVADO
- [ ] Release publicada com APK anexado e tags em ordem
- [ ] README e docs sincronizados com o estado real
