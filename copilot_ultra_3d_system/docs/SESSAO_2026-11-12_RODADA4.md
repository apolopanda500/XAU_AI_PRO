# Rodada 4 — Habilidades universais + Missão de site (12/11/2026, noite)

## Pedido

"O mascote sabendo entrar em sites, fechar anúncios e concluir tarefas online e
jogos com metas e recompensas — habilidades para tudo, em qualquer setor."

## O que entrou

### 1. `BibliotecaHabilidades` (playbooks universais)

Catálogo de habilidades por objetivo (não por app):

| Habilidade | Setor | Passos |
|---|---|---|
| `ad_fechar` | Anúncios | espera contador → X/pular → confere |
| `tarefa_fazer` | Tarefas | iniciar → rolar → concluir |
| `tarefa_video` | Tarefas | play → espera → fecha e recolhe |
| `tarefa_resgatar` | Tarefas | coleta recompensa da MISSÃO (nunca de oferta) |
| `jogo_meta` | Jogos | missão → rolar → coletar recompensa |
| `jogo_energia` | Jogos | jogar/avançar → procura próximo nível |
| `social_engajar` | Social | curtir → seguir |
| `prod_responder` | Produtividade | abrir → ler → enviar |
| `site_navegar` | qualquer | aceitar cookies → rolar → seguir conteúdo |

Como funciona:

- **Ativação**: marcador no texto da tela vence; senão, o setor (`MotorSetores`).
- **Passos viram hipóteses** no colapso quântico (origem `habilidade:<id>`);
  o passo "esperar" não clica (deixa o contador agir).
- **Validação em tempo real**: a tela mudou? → avança o passo e valida o
  aprendizado (`ValidadorAprendizado`); não mudou → **volta um passo** e
  enfraquece (`MotorEvolucao`). Completou todos → **conquista** (contador de
  objetivos cumpridos) e zera para recomeçar.
- **Invalidada** (muitos erros) sai de circulação até ser revalidada.

### 2. Missão de site (entrar em sites de verdade)

Conflito encontrado: navegador estava em `PESSOAIS` e `ARMADILHAS_TELAS` → o
mascote nunca poderia entrar num site. Solução cirúrgica:

- `AmbientesSensiveis.ehNavegador()` + `ehMissaoDeSite()` + `bloqueadoComoPessoal()`
  / `bloqueadoComoArmadilha()`.
- **Padrão**: navegador continua bloqueado (de mãos dadas).
- **Com missão explícita** ("entra no site X", "faz a tarefa no site X") o
  navegador é liberado para o loop E para o detector de anúncios (fechar o ad
  da própria página).
- **Travas que continuam de pé, mesmo com missão**: WhatsApp/Telegram/social
  **nunca**; loja **nunca**; VOLTAR/HOME **nunca**; fechar o navegador **nunca**;
  ordem financeira bloqueada pelo escudo.
- Comandos novos: `entra no site <url>` (chat/balão) e passo `link` no
  `ExecutorTarefas` ("abre o link https://...").

### 3. Comando via ADB (ferramenta de teste)

`AcaoValidacao` ganhou o extra `cmd`: executa um comando humano direto ou vira
missão — permitindo testar o fluxo de site sem tocar na tela.

## Validação

- **45/45 testes** no aparelho (`BateriaTestes` +2: biblioteca de habilidades,
  missão de site).
- Ao vivo: `entra no site example.com` → abriu o site + missão definida; loop
  rodando **dentro do navegador** (3 hipóteses, colapso 1–7 ms, sem
  APP PESSOAL); WhatsApp seguiu bloqueado (`APP PESSOAL -> nao mexo`) mesmo
  com a missão ativa.
