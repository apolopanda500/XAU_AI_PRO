# Comparativo Institucional 2026 — XAU AI PRO

Autor: **Henrique de Carvalho (@apolopanda500)** · `rickjax1234@gmail.com` · (21) 98315-8911
Repositório oficial: <https://github.com/apolopanda500/XAU_AI_PRO> · Portal: <https://apolopanda500.github.io/XAU_AI_PRO/>

Este quadro posiciona o XAU AI PRO frente às três categorias de soluções
existentes no mercado em 2026, sem citar marcas de terceiros.

| Critério de Engenharia | Terminais Desktop Legados | Bots 100% em Nuvem | Apps Mobile Comuns | XAU AI PRO (10/10) |
|---|---|---|---|---|
| Latência de Execução | Baixa (local), mas sem IA nativa | Alta (150–600 ms via internet) | Alta (depende de servidor externo) | < 5 ms (Núcleo Rust + Execução Nativa) |
| Custódia & Privacidade | Sem custódia | Exige chaves API em servidor terceiro | Dados centralizados | 100% Zero-Custódia & Local-First |
| Inteligência Artificial | Nenhuma ou indicadores simples | Caixas-pretas sem auditoria | Apenas alertas básicos | Walk-Forward Purgado + Calibração + SHA-256 |
| Proteção de Capital | Stop manual | Limites básicos | Sem trava pré-ordem | Fail-Closed + Trava USD + Guardian Ao Vivo |
| Multiplataforma Real | Apenas PC Windows | Apenas navegador | Apenas celular | PC Windows + Android Nativos Sincronizados |
| Agnosticismo de Ativos | Depende de scripts isolados | Restrito a poucas classes | Restrito ao catálogo do app | 100% Livre (Câmbio, Metais, Índices, Cripto) |

## Selos de engenharia

- **LOCAL-FIRST** — execução local com leitura direta da corretora; o gateway
  escuta apenas em `127.0.0.1` e exige token de sessão (fail-closed).
- **FAIL-CLOSED** — sem token válido, sem limite configurado ou com risco
  estourado, a ordem é recusada com motivo; nunca há fallback silencioso.
- **ZERO-CUSTÓDIA** — o capital permanece na conta da corretora; nenhuma rota,
  adaptador ou tela movimenta fundos para fora dela.
- **MULTI-ATIVO** — símbolos, casas decimais, lotes e classes vêm do catálogo
  real da corretora, sem ativo fixo no código-fonte.

## Assinatura oficial

© 2026 Henrique de Carvalho (@apolopanda500) · XAU AI PRO
