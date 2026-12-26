# Copilot Ultra 3D - ciclo de melhorias (2026-11-13)

## Entregue nesta rodada
- **Mascote menor e personalizável**: tamanhos Pequeno/Padrão/Grande, tipos (Robô, Gata, Dragão, Alien, Astronauta, Coruja, Fênix, Pirata, Coelho) e paletas de cor. Gênero/sexo configurável (masculino/feminino).
- **Voz personalizada**: personas Anime, Cinema, Mecha e Robótico (pitch/velocidade) + ligar/silenciar voz.
- **Auto-inteligência**: chave "inteligência automática" (IA na nuvem quando ligada; modo local/regras quando desligada).
- **Fechar anúncios chatos**: varredura segura só em contexto de anúncio (SDK/ad), nunca toca CTA de anunciante (Instalar/Continuar/Buy/Play) nem apps pessoais; prioriza X/Fechar/Skip.
- **Tela limpa e respeito ao humano**: registra presença humana (toques/rolagens em outros apps) e **espera** enquanto há uso. Após **10+ minutos sem toque humano**, passa a **passear livre por toda a tela** com falas/interações ao vivo periódicas.
- **Mais realidade/robótico**: arte 2D Canvas com aura, anel de energia e respiração (sem quadrado preto), arrasto livre pela tela inteira (clamp corrigido para rotação real), cancelamento de voo automático ao segurar.
- **Modo ULTRA**: persistente, visual reforçado (anel/escala) e restauração ao reiniciar; gatilho secreto preservado (canto + toques progressivos).
- **Mais botões/configurações**: Voz, Mascote (tamanho, IA, fechar anúncios, passeio ocioso/total), Aparência (tipo/paleta/gênero) e Bateria/Eco.

## Validação executada
- Build release: `:app:assembleRelease` **BUILD SUCCESSFUL** (assinada com `copilot-release-2026.jks`).
- Ciclo limpo no aparelho `R9XY1016R6V`: uninstall -> install -> onboarding concluído -> permissões (overlay, áudio, notificação, acessibilidade) -> invocar mascote.
- **Arrasto livre validado** (portrait): janela overlay `340x440` moveu de `(80,260)` para `(430,1280)` e permaneceu (sem "travado no canto", sem voltar à borda).
- **Bateria de simulação** (`scripts/bateria_simulacao.py`): **15/15 aprovados** (indicadores, risco, filtro seguro de anúncios 200 cenários, ociosidade 50, mercado 80). Relatório: `docs/ultimo_relatorio_bateria.json`.
- **Hub/nuvem 24/7**: `GET /health` de `https://copilot-ultra-3d-hub.onrender.com` → **200** `{"status":"online"...}`.

## Segurança / limites
- Nunca executa ordem financeira automaticamente; escudo financeiro e kill-switch permanecem.
- Fechador de anúncios só atua em contexto de anúncio e evita CTAs perigosos.
- `ULTRA_UNLIMITED_TRADING` não usado. Repo deve permanecer **privado** (contém token/URL operacionais).

## Pendências de painel (manual)
- Render: Health Check Path `/healthz` -> `/health`.
- UptimeRobot: monitor em `/health`, intervalo 5 min.
