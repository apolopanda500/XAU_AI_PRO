# XAU AI PRO & Copilot Ultra 3D Ecosystem

<div align="center">

### Engenharia Quantitativa, Automação MetaTrader 5, IA Local-First & Auditoria de Segurança

**Desenvolvido por Henrique de Carvalho (`@apolopanda500`) · Rio de Janeiro, Brasil**

[![CI](https://github.com/apolopanda500/XAU_AI_PRO/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/apolopanda500/XAU_AI_PRO/actions/workflows/ci.yml)
[![Security Checks](https://github.com/apolopanda500/XAU_AI_PRO/actions/workflows/security.yml/badge.svg?branch=main)](https://github.com/apolopanda500/XAU_AI_PRO/actions/workflows/security.yml)
[![Pylint](https://github.com/apolopanda500/XAU_AI_PRO/actions/workflows/pylint.yml/badge.svg?branch=main)](https://github.com/apolopanda500/XAU_AI_PRO/actions/workflows/pylint.yml)
[![Rust](https://github.com/apolopanda500/XAU_AI_PRO/actions/workflows/rust.yml/badge.svg?branch=main)](https://github.com/apolopanda500/XAU_AI_PRO/actions/workflows/rust.yml)

<<<<<<< HEAD
**Versão:** `1.2.360` · **Página:** <https://apolopanda500.github.io/XAU_AI_PRO/> · **Plataforma:** Windows
=======
[![Skill MT5 Audit](https://img.shields.io/badge/Agensi-MT5_EA_Risk_%26_Compile_Audit_%244.99-10b981?style=for-the-badge)](https://www.agensi.io/skills/mt5-ea-risk-compile-audit-xau-ai-pro)
[![Skill Android Audit](https://img.shields.io/badge/Agensi-Android_AI_Companion_Audit_%244.99-38bdf8?style=for-the-badge)](https://www.agensi.io/skills/android-ai-companion-audit-copilot-ultra-3d)
[![Releases](https://img.shields.io/badge/GitHub-Releases_Oficiais-f59e0b?style=for-the-badge&logo=github)](https://github.com/apolopanda500/XAU_AI_PRO/releases)
>>>>>>> 152e746 (docs: atualiza vitrine comercial, links Agensi e site 10/10)

</div>

**Versão:** `1.2.360` · **Portal:** <https://apolopanda500.github.io/XAU_AI_PRO/> · **Plataforma:** Windows + Android (companion)

Plataforma de operação para MetaTrader 5 e múltiplas corretoras: gateway local em Python, interface desktop em React/TypeScript (Tauri), núcleo em Rust, aplicação legada em Tkinter e Expert Advisor em MQL5. Arquitetura **Local-First** e **Fail-Closed**.

> **Aviso de risco.** Trading envolve risco de perda. Nada aqui é promessa de lucro. Valide qualquer estratégia primeiro em backtest e conta demo. O módulo *Subgraph* é somente leitura e não envia ordens.

## Vitrine Comercial

| Produto | O que entrega | Acesso |
| --- | --- | --- |
| **XAU AI PRO** | Terminal institucional PC + Android, Supergráfico (VWAP + Radar de Liquidez), IA calibrada por classe, Copiloto 3D com voz pt-BR. | [Releases & Downloads](https://github.com/apolopanda500/XAU_AI_PRO/releases) |
| **MT5 EA Risk & Compile Audit** | Skill de auditoria de robôs MQL5 (`.mq5`/`.mqh`) para stop loss obrigatório, `OrderSend`/retcode, risco diário e drawdown, gateway *fail-closed*. | [Comprar na Agensi ($4.99)](https://www.agensi.io/skills/mt5-ea-risk-compile-audit-xau-ai-pro) |
| **Android AI Companion Audit** | Skill de auditoria de apps Android: manifest, permissões, assinatura APK, R8/ProGuard, segredos e IA offline. | [Comprar na Agensi ($4.99)](https://www.agensi.io/skills/android-ai-companion-audit-copilot-ultra-3d) |
| **Copilot Ultra 3D System** | Assistente 3D Android (online/offline), visão de tela, Hub MCP FastAPI e ponte MT5. | [Repositório](https://github.com/apolopanda500/copilot-ultra-3d-system) |

Links oficiais: portal <https://apolopanda500.github.io/XAU_AI_PRO/> · GitHub <https://github.com/apolopanda500> · Contato <rickjax1234@gmail.com>.

---

## Produtos & Soluções Disponíveis

| Produto / Skill | Plataforma | O que entrega | Acesso / Aquisição |
| :--- | :--- | :--- | :--- |
| **XAU AI PRO (Desktop + Mobile)** | Windows (`.msi/.exe`) & Android (`.apk`) | Terminal multi-ativo *Local-First*, Supergráfico com VWAP/Liquidez, IA calibrada por classe, Cofre AES-256/GCM e ponte nativa MT5 (`< 5 ms`). | [Baixar Release Oficial](https://github.com/apolopanda500/XAU_AI_PRO/releases) |
| **MT5 EA Risk & Compile Audit** | Claude Code, Cursor, Codex, Gemini, Copilot | Skill profissional que audita código `.mq5`/`.mqh`, trava de perda diária, stop obrigatório, *retcodes* e gateway *fail-closed* antes de ir para conta real. | [Adquirir na Agensi ($4.99)](https://www.agensi.io/skills/mt5-ea-risk-compile-audit-xau-ai-pro) |
| **Android AI Companion Audit** | Claude Code, Cursor, Codex, Gemini, Copilot | Skill que audita privacidade de manifesto, permissões perigosas, assinatura Gradle v1/v2/v3, R8 e segurança de fallback offline para apps Android com IA. | [Adquirir na Agensi ($4.99)](https://www.agensi.io/skills/android-ai-companion-audit-copilot-ultra-3d) |

---

## Por que escolher esta arquitetura?

- **100% Zero-Custódia & Fail-Closed:** seu capital e suas chaves permanecem na sua máquina e na sua corretora. O gateway exige token de sessão e recusa requisições não autorizadas.
- **Zero códigos fixos:** compatível com qualquer corretora, par de moedas, metais, índices ou criptoativos (configuração por símbolo/ambiente).
- **Auditável:** suíte automatizada de testes, verificação SHA-256 em modelos de IA, trilha de auditoria e scan de segurança.
- **Sem promessa de lucro:** foco em controle de risco, execução segura e transparência operacional.

## O que é

Três caminhos independentes operam a mesma conta. O dono escolhe qual usar.

```
MOTOR -> IA -> decide ativo, timeframe e limites -> opera   (backend Python)
EA    -> IA -> decide sinal                             -> opera   (MT5)
MESA  -> você -> monta a ordem                          -> opera   (gráfico)
```

Não existe confirmação por ordem. A decisão é da IA ou do dono, conforme o caminho escolhido; a responsabilidade de operar é sempre do dono.

## Módulo integrado: Copilot Ultra 3D System

O projeto **Copilot Ultra 3D System** foi incorporado neste repositório em `copilot_ultra_3d_system/` (app Android mascote 3D + hub MCP + adapter MT5 + docs/scripts). Veja `Docs/INTEGRACAO_COPILOT_ULTRA_3D.md`.

## Componentes

| Pasta | Responsabilidade |
|---|---|
| `backend/` | gateway local, adaptadores de corretora, risco, auditoria, fila, MCP de trading |
| `frontend/` | interface React/TypeScript empacotada por Tauri |
| `core/` | componentes Rust |
| `MQL5/Experts/XAU_AI_PRO/` | Expert Advisor, compilado no MetaEditor |
| `app/` | interface Tkinter legada, memória e configuração |
| `tests/` | suíte Python do gateway e da lógica de aplicação |
| `scripts/` | build, instalador, preflight, auditorias e ferramentas de prova |
| `Docs/` | decisões, levantamentos e o estado medido de cada ciclo |
| `mcp/` | catálogo interno de servidores MCP |

O mapa detalhado está em [`Docs/ARCHITECTURE.md`](Docs/ARCHITECTURE.md) e o índice completo de documentos em [`Docs/INDICE.md`](Docs/INDICE.md).

## Requisitos

| Item | Versão |
|---|---|
| Windows | 10/11 (x64) |
| Python | 3.11 |
| Node.js | 22 |
| Rust | stable (`rust-toolchain.toml`) |
| MetaTrader 5 | terminal oficial, para o EA e para os dados de mercado |

## Começar

```powershell
git clone https://github.com/apolopanda500/XAU_AI_PRO.git
Set-Location XAU_AI_PRO

python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt -r requirements-dev.txt
```

O produto distribuído é o **aplicativo desktop** (Tauri, `frontend/`). O instalador NSIS (e a alternativa MSI) é gerado por `scripts\build_app.bat` e instala em `%LOCALAPPDATA%\XAU AI PRO`, sem privilégios de administrador.

Para desenvolver o frontend localmente: `cd frontend; npm ci; npm run dev`. A aplicação Tkinter legada (`app/main.py`) continua disponível no código, mas não é o produto.

## Testes

```powershell
.\.venv\Scripts\python.exe -m pip install -r requirements-ci.txt
.\.venv\Scripts\python.exe -m pytest -q tests
```

## Expert Advisor

O EA vive em `MQL5/Experts/XAU_AI_PRO/`. A compilação é manual, no MetaEditor, sobre `XAU_AI_PRO.mqproj`; o binário `.ex5` não é versionado. O contrato entre o EA e o gateway está em [`Docs/EA_APP_CONTRACT.md`](Docs/EA_APP_CONTRACT.md).

Regras de operação real, nesta ordem: validação completa em **demo**, forward test aprovado, endurance test e autorização explícita do dono. Toda ordem exige `confirm=true` e `request_id` idempotente, e passa por `risk_gate`, `intent_log` e `audit_log`.

## Segurança

- Nenhum saque, transferência ou movimentação de fundos para fora da corretora - em nenhum adaptador, rota, cliente ou tela. Há teste que reprova se aparecer.
- O gateway é *fail-closed*: sem token de sessão, recusa tudo com `401`.
- Tokens, senhas e DSNs não são versionados; use `.env` local e os segredos do repositório/CI.
- Para reportar uma vulnerabilidade, siga [`SECURITY.md`](SECURITY.md).
- Termos de uso em [`EULA.txt`](EULA.txt) e privacidade em [`PRIVACIDADE.txt`](PRIVACIDADE.txt).

## Contato comercial, licenciamento & suporte

<<<<<<< HEAD
O projeto é local-first. Não existe deploy hospedado do produto: os jobs de
Vercel/Nitro foram removidos em 04/10/2026. Os deployments `dev` que aparecem no
histórico do GitHub são anteriores a essa remoção e **permanecem como registro
histórico** — eles não representam o estado atual.

As únicas publicações automáticas hoje são os artefatos de CI e o site desta
página, em GitHub Pages.

## Documentação

| Documento | Conteúdo |
|---|---|
| [`Docs/README.md`](Docs/README.md) | visão geral e desenvolvimento local |
| [`Docs/INDICE.md`](Docs/INDICE.md) | índice de todos os ciclos e decisões |
| [`Docs/ARCHITECTURE.md`](Docs/ARCHITECTURE.md) | arquitetura e fronteiras entre módulos |
| [`Docs/STATUS_ATUAL.md`](Docs/STATUS_ATUAL.md) | estado medido mais recente |
| [`Docs/MATRIZ_CAPABILIDADES.md`](Docs/MATRIZ_CAPABILIDADES.md) | capacidades por camada |
| [`AGENTS.md`](AGENTS.md) | regras de trabalho para agentes e contribuidores |
| [`CHANGELOG.md`](CHANGELOG.md) | histórico de versões |

## Desenvolvedor

**Henrique de Carvalho (@apolopanda500)** — Desenvolvedor Principal · Engenharia
Quantitativa & Sistemas · Rio de Janeiro, RJ — Brasil

| Canal | Contato |
|---|---|
| GitHub Oficial | <https://github.com/apolopanda500> |
| Repositório Principal | <https://github.com/apolopanda500/XAU_AI_PRO> |
| Downloads & Releases | <https://github.com/apolopanda500/XAU_AI_PRO/releases> |
| Portal Web Oficial | <https://apolopanda500.github.io/XAU_AI_PRO/> |
| E-mail Técnico | <rickjax1234@gmail.com> |
| Contato Direto | (21) 98315-8911 · <tel:+5521983158911> |

Os mesmos dados vivem em `frontend/src/config/developerProfile.ts` e alimentam o
cartão institucional da aba Sistema, o instalador e a documentação pública.

## Licença

Copyright 2026, Henrique de Carvalho (@apolopanda500). Todos os direitos reservados. O uso é regido por
[`EULA.txt`](EULA.txt); este repositório não é software de código aberto.


---
**Desenvolvedor:** Henrique de Carvalho (@apolopanda500) · rickjax1234@gmail.com · (21) 98315-8911 · https://github.com/apolopanda500/XAU_AI_PRO
=======
- **Desenvolvedor:** Henrique de Carvalho (`@apolopanda500`)
- **Portal Web:** https://apolopanda500.github.io/XAU_AI_PRO/
- **E-mail:** rickjax1234@gmail.com
- **WhatsApp / Telefone:** +55 (21) 98315-8911
- **Skills Agensi:** [MT5 EA Risk & Compile Audit](https://www.agensi.io/skills/mt5-ea-risk-compile-audit-xau-ai-pro) · [Android AI Companion Audit](https://www.agensi.io/skills/android-ai-companion-audit-copilot-ultra-3d)
>>>>>>> efe15bfe (docs: atualiza vitrine comercial, links Agensi e site 10/10)
