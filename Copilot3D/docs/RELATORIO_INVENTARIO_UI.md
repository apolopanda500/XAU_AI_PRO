# Inventário Completo da UI — Copilot Ultra 3D System (pós-faxina, estado atual)

Gerado a partir do código-fonte real (MainActivity.kt, ui/design/*, LoginActivity.kt). Após a faxina estrutural (056db88) todas as tabelas técnicas/diagnóstico foram removidas — 0 `createStructuredTable` no código.

## 0. Telas / Abas

| Tela | Conteúdo |
|---|---|
| `LoginActivity` | COPILOT ULTRA 3D — **ENTRAR / CRIAR CONTA**, chips de "Salvar login por N dias", checkbox "Manter conectado", botão **ENTRAR** |
| `MainActivity` → **Núcleo** | Controle rápido + Modos + Jornada + Social + Arena + Central de Atividades |
| `MainActivity` → **Arena & Ajustes** | Personagem (visual), Trajes/Classes, Conquistas, Voz & Backup, Conta, MT5, Modo Teste |
| `MainActivity` → **Mercado** | Ponte MT5 (status simples), Cotações, Gráfico, Calendário, Notícias, IA, Emergência |
| Overlay (`MascotOverlayService`) | Mascote + bolha/nuvem unificada + emojis + HUD |

## Aba 1: NÚCLEO

1. **MODO DE TRABALHO AUTOMÁTICO** — botão **● ATIVO / ⏸ PAUSADO** + grade 3×3 **ou 4×3 com 10 modos** (Companhia Livre, Executor de Tarefas, Analista de Mercado, Piloto Integral 24/7, Foco & Estudo, Conexão Social, Bem-Estar & Pausas, Inspiração Criativa, Sentinela de Tela, 🎮 Gamer) — 1 toque ativa (traje automático do mascote + ciclo real + contador de apps vinculados)
2. **CONTROLE RÁPIDO** (novo) — 3 botões: **🎭 Mascote** · **▶ / ⏸ Turno** · **🔥 Ultra / 🛡️ Normal**
3. **JORNADA DO PILOTO** (novo) — barra 1–25 com nível, patente e XP
4. **TAREFAS AUTÔNOMAS** — **▶ INICIAR TURNO (SEM LIMITE)** / **⏹ PARAR TURNO**
5. **DETECÇÃO AUTOMÁTICA DE APPS** — **🔄 Re-escanear Apps Instalados** (93 vínculos detectados no aparelho)
6. **CONFIGURAR APPS POR MODO (OPCIONAL)** — **⚙️ Escolher app para modo atual** · **🗑️ Limpar configuração**
7. **Central de Atividades** (`ActivityCenterCard`) — cards visuais com ícones (sem aspecto de terminal), filtros por categoria
7. **💬 FALAR COM O COPILOT** — campo de texto + enviar
8. **Herói & Jornada das missões** (`MISSÕES & METAS`) — chips HOJE/SEMANA/MÊS + **Coletar +X XP** por missão concluída
9. **Progressão Social** (`SocialCommunityCard`) — **💾 Salvar apelido** · **📲 Compartilhar app** · **🚀 Enviar mensagem global**
10. **Arena Global** (`GlobalArenaSocialCard`) — **Atualizar Ranking** · **Criar/Entrar Clã** · **Lançar Desafio PvP** · **💾 Salvar backup PQC** · **📥 Restaurar da nuvem**

## Aba 2: ARENA & AJUSTES

1. **CORPOS & PALETAS** — 12 corpos (grid) + 9 paletas
2. **CLASSES & EMBLEMAS** — 12 classes
3. **ROUPAS & TRAJES** — 12 trajes (**troca visual real** via `OutfitAndArmorRenderer`)
4. **VOZ & PERSONALIDADE** — **Trocar voz** (lista de personas) · nota sobre tamanho
5. **VOZ & BACKUP** (renomeado) — **Escolher voz** · **Microfone contínuo** · **💾 SALVAR BACKUP NA NUVEM** · **📥 RESTAURAR BACKUP** (pede só o ID do piloto antigo)
6. **HERÓI & JORNADA** — removida (virou JORNADA na aba Núcleo)
7. **OPERAÇÃO MT5** — **Abrir MetaTrader 5** · **Atualizar fila**
8. **SELOS & TÍTULOS** — grade 3×3, toque equipa título desbloqueado
9. **Missões & Metas** — chips HOJE/SEMANA/MÊS + coletar XP
10. **MEMÓRIA VIVA** — estatísticas (texto)
11. **MASTER PROGRESSION** — Títulos (chips) · Habilidades ativas (máx. 3, chips) · Conquistas
12. **CONTA & SEGURANÇA** — só texto "Sessão ativa/encerrada" + **Salvar login / Alterar senha / Senha sem sessão ON/OFF / Esquecer sessão / Sair / Excluir conta**
13. **OPERAR MT5** — **Abrir MetaTrader 5** · **Atualizar status**
14. **PRIMEIRO ACESSO** — **Refazer tutorial**
15. **MODO TESTE** — **Ativar tudo / Desativar**
16. **MASCOTE** — chips **P / M / G** de tamanho (+ texto de presença)
17. **BATERIA & 24/7** — texto único + **Liberar otimização / Ativar economia**
18. ~~CONEXÕES~~ · ~~SERVIDOR MCP~~ · ~~DESENVOLVEDOR~~ — **removidos**

## Aba 3: MERCADO

1. **PONTE MT5** (novo) — apenas **● Conectado** / **⏳ Aguardando** (sem fila/PID/técnica)
2. **COTAÇÕES UNIVERSAIS** — cards ao vivo (cripto + FX + índices)
3. **GRÁFICO OPERACIONAL** — candles interativos + **↻ ATUALIZAR GRÁFICO E IA**
4. **CALENDÁRIO ECONÔMICO** — filtro por impacto/touros
5. **NOTÍCIAS DO MERCADO**
6. **SETUP DA IA (TEMPO REAL)** — **↻ RECALCULAR IA**
7. **EMERGÊNCIA GLOBAL** — **🛑 PARADA DE EMERGÊNCIA (KILL-SWITCH)**

## Tabelas estruturadas
**Nenhuma** (0 chamadas `createStructuredTable`). Conteúdos que eram tabelas agora são linhas únicas ou barras.

## Overlay / Mascote
- Bolha/nuvem unificada na janela do mascote (sincronizada 100%)
- Emojis 46f + wobble, anti-repetição (fila de 8)
- Armas equipáveis + acrobacias (`MascotWeaponsAndMovesFX`, ancoradas ao corpo)
- Traje real sobre o corpo (`OutfitAndArmorRenderer`)
- Ciclo vital 24h + clima + cotações (`LivingCompanionCycle`) + Autonomia de ações/pensamentos reais (`RealActionAndThoughtEngine`, 18s)
