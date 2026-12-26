# Plano Final 10/10 — Copilot Ultra 3D System

> Data: 17/11/2026 · Responsável: sessão atual + 2 agentes IA paralelos
> Regra: **build somente no final**. Commits/push/deploy só após todas as validações.

---

## 1. Fases (ordem obrigatória)

| # | Fase | Ação | Critério de saída |
|---|---|---|---|
| 1 | Planejar | Auditar 4 abas, gênero, logs, segurança | Relatos dos 2 agentes anexados |
| 2 | Anotar | Registrar bugs e pendências neste documento + `REGISTRO_SESSAO_2026-11-16_FINAL.md` | Tudo listado com arquivo:linha |
| 3 | Corrigir | Gênero real, limpeza de textos, botões por aba, logs únicos | Código alterado, sem build |
| 4 | Validar | Bateria exaustiva (funcional/UI/voz/MT5/Hub/perf/regressão) | 100% dos checks verdes |
| 5 | Build | `assembleRelease` forçado uma vez | BUILD SUCCESSFUL |
| 6 | Instalar | APK no `R9XY1016R6V` + capturas das 4 abas | 4 telas limpas |
| 7 | Commit/push | Commits atômicos + tag final | `origin/main` sincronizado |
| 8 | Deploy | GitHub Actions gera Release com APK | Release Latest publicada |
| 9 | Documentar | Segurança, limpeza, laudo 10/10 | Docs atualizados |

---

## 2. Desk de bugs confirmados (auditoria visual 22/11→17/11)

### 2.1 Gênero "fingindo estar vivo"
- Botões Masculino/Feminino mudam cor/seleção visual, mas a aparência real do mascote não acompanha de forma confiável.
- Investigação a cargo do **Agente 1** (causa raiz + correção exata).

### 2.2 Textos genéricos/técnicos por aba
| Aba | Problema | Ação |
|---|---|---|
| Todas | Subtítulo `v1.1.0-HC • Sistema Autônomo` | Remover/encurtar (parece app de sistema, não jogo) |
| Núcleo | `TAREFAS AUTÔNOMAS` com parágrafo longo "Estuda a tela, aprende as seções…" | Texto curto ou remover |
| Núcleo | Botão 🔥 Ultra no Controle Rápido | Mover para Ajustes (único lugar de potência) |
| Núcleo | Falta `🎙️ Falar Agora` no Controle Rápido | Adicionar |
| Arena | `CORPOS & PALETAS` + `CORPOS & FORMAS` duplicados | Um único título |
| Arena | "Toque para aplicar/equipar" repetido | Substituir por "Equipar"/vazio |
| Mercado | "Velas OHLC + volume · arraste… pinça…" | Instrução curta ou remover |
| Mercado | `SETUP DA IA (TEMPO REAL)` | Renomear "ANÁLISE" ou remover |
| Ajustes | `SISTEMA, CONTA & VOZ` + parágrafo | Simplificar |
| Ajustes | Card `OPERAR MT5` duplicado (já existe em Mercado) | Remover daqui |
| Ajustes | `Excluir conta` / `Esquecer sessão` | Reduzir para Salvar/Alterar senha/Sair |
| Ajustes | "Voz ativa: Anime · pitch 1.35 (33 disponíveis)" | Simplificar |

### 2.3 Logs/mensagens
- `ActivityCenterCard` é o único lugar de atividades — verificar se não sobraram cards de log/aviso/mensagem soltos em outras abas (Agente 2).

---

## 3. Bateria de validação (harness)

Executar `python scripts/validacao_final_10_10.py` — agrupa:
1. `validar_cantos_e_tempos.py` (15 checks)
2. `validar_dicionarios.py` (mojibake/chaves)
3. `doctor_copilot_360.py` (Hub/CPU/RAM/crashes)
4. Varredura de textos técnicos e botões duplicados por aba
5. Verificação de tokens/secretos vazando em código
6. Checagem de integridade do repositório (working tree, untracked preservados)

Critério: **todos os checks verdes** antes do build.

---

## 4. Segurança e ambiente
- `COPILOT_TOKEN` = Hub ApiToken = Android `CLOUD_HUB_TOKEN` — nunca commitar.
- `local.properties` protegido por `.gitignore`.
- Preservar `.idea/` e screenshots `docs/*.png` (não rastreados, por decisão do usuário).
- Limpar somente arquivos temporários óbvios gerados por esta sessão, com autorização.

---

## 5. Status
- [x] Auditoria visual das 4 abas
- [x] 2 agentes paralelos iniciados
- [ ] Relatos consolidados
- [ ] Correções aplicadas
- [ ] Validação exaustiva
- [ ] Build único final
- [ ] Deploy + tag
