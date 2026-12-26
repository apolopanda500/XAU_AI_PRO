# Modos e Uso (Copilot Ultra 3D)

Guia simples para operar o app no dia a dia, com foco em segurança, clareza e baixo consumo de energia.

## 1) Gerenciador de modos (1 toque)

No card **Gerenciador de modos**:

- **Livre**: mascote visível e interativo, sem ações automáticas na tela. Ideal para uso normal do celular.
- **Tarefas**: foco em tarefas/recompensas (execução apenas em contextos permitidos e com segurança).
- **Trader**: foco em acompanhamento de mercado/trading (monitoramento e apoio; sem ordens reais automáticas).
- **Integral**: modo completo (estudo, criativo, social em leitura, saúde e vigilância).

> Dica: toque no modo desejado para ativar imediatamente. O status mostra o modo atual e o estado de energia.

## 2) Turno de trabalho (sem limite de tempo)

- **Iniciar turno (sem limite):** inicia trabalho contínuo até você parar (ou até uma condição de segurança pausar).
- **Parar turno:** encerra o turno atual.
- O status exibe progresso/contadores e motivo de pausa quando aplicável (ex.: bateria baixa, mídia ativa, app pessoal, modo livre).

## 3) Voz e comandos ("Mascote")

- Ative a voz nas configurações/permissões do app.
- Use comandos começando com: **"Mascote, ..."** (ex.: "Mascote abrir YouTube", "Mascote voltar", "Mascote pesquisar clima").
- Para evitar interferência com mídia, a escuta por palavra-chave não roda enquanto houver música/vídeo ativo.
- Se houver falso positivo, ajuste o ambiente/microfone e reporte o texto reconhecido para refinamento.

## 4) Energia e bateria (gerenciamento)

- O sistema pode **ativar economia automaticamente** quando a bateria estiver baixa (sem carregamento) e **relaxar** ao carregar/recuperar carga.
- Em economia, o mascote reduz custo visual/processamento (ex.: FPS/render) para preservar autonomia.
- Recomendações:
  - Mantenha otimizações de bateria configuradas conforme seu uso 24/7.
  - Em bateria crítica, prefira **Modo Livre** e evite turnos longos.

## 5) Boas práticas de segurança

- Não compartilhe nem rotacione segredos no código; mantenha tokens sincronizados entre Hub, MT5 e Android conforme configuração do ambiente.
- O app não deve agir em apps pessoais/sensíveis fora do contexto permitido; use comandos explícitos e modos adequados.
- Automação de cliques/gestos pode estar limitada por builds de segurança; valide o comportamento no seu dispositivo.

## 6) Estrutura do projeto (resumo)

- `android-mascot-app/`: app Android (mascote/overlay, modos, voz, acessibilidade, energia).
- `nuvem_mcp_hub/`: hub/cérebro na nuvem (FastAPI).
- `mt5-adapter-ea/`: adaptador MetaTrader 5 (MQL5).
- `docs/`: documentação e checklists.
- `scripts/`: utilitários e smoke tests.
