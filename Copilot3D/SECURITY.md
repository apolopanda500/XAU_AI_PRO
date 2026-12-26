# Security Policy • Copilot Ultra 3D System

**Proprietário & Desenvolvedor Oficial:** Henrique De Carvalho  
**Contato Direto / WhatsApp:** +55 (21) 98315-8911  
**E-mail de Segurança:** rickjax123@gmail.com  
**Repositório:** `apolopanda500/copilot-ultra-3d-system`

---

## Versões Suportadas

Apenas a versão oficial mais recente compilada e assinada com o certificado privado do desenvolvedor (`CN=Henrique De Carvalho`) recebe atualizações de segurança e suporte ativo.

| Versão | Status de Suporte | Assinatura Criptográfica |
| :--- | :--- | :--- |
| **1.0.x-HC (Main / Release)** | :white_check_mark: Suportada | Oficial (`copilot_hc`) |
| **< 1.0.0 (Builds Debug)** | :x: Descontinuada | Efêmera (Não usar em produção) |

---

## Arquitetura de Segurança e Travas de Emergência (Kill-Switch)

Este sistema opera com controle de interface no Android e execução autônoma no MetaTrader 5 (Modo Ultra). As seguintes camadas de proteção são obrigatórias e auditadas:

1. **Camada Física Android (Hardware Kill-Switch):** Pressionar o botão **Volume Menos 3 vezes seguidas** desarma imediatamente o Modo Ultra, rebaixa o assistente para o Modo Normal, pausa gestos automáticos e envia sinal de fechamento total (`CLOSE_ALL`) para a nuvem.
2. **Camada Nuvem MCP (Circuit Breaker & Autenticação):** Todas as rotas da API exigem validação estrita via cabeçalho `x-token` (`COPILOT_TOKEN`). O disjuntor interno bloqueia automaticamente o sistema caso o limite de ordens por minuto seja excedido.
3. **Camada MetaTrader 5 (Disjuntor de Equity):** O adaptador `.mq5` monitora o resultado financeiro diário e remove a si mesmo do gráfico (`ExpertRemove()`) caso o limite máximo de perda diária ou número máximo de posições seja atingido.
4. **Proteção de Credenciais:** Chaves de API (`GEMINI_API_KEY`, `GROQ_API_KEY`, `GITHUB_TOKEN`, `COPILOT_TOKEN`) e certificados privados (`.jks`) nunca são armazenados no código-fonte, sendo injetados exclusivamente via *GitHub Secrets* e variáveis de ambiente isoladas.

---

## Como Reportar uma Vulnerabilidade

Por se tratar de um sistema privado com integração de execução financeira, **não abra Issues públicas** para relatar falhas de segurança, vazamento de tokens ou bugs críticos no motor de execução.

1. Envie os detalhes técnicos, logs ou passos para reproduzir a falha diretamente para o e-mail **rickjax123@gmail.com** com o assunto `[SECURITY] Copilot Ultra 3D`.
2. Para emergências operacionais críticas, entre em contato direto via **+55 (21) 98315-8911**.
3. Você receberá uma confirmação de recebimento em até **24 horas** e uma correção prioritária será aplicada na branch `main`.
Use o código com cuidado.
