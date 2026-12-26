# COPILOTOS — o que existe no mercado e cabe no MASCOTE COPILOT

> Pesquisa rápida (out/2026) para o MASCOTE COPILOT escolher seu "cérebro".
> Ordem de adequação ao projeto: **offline-first**, sem vazar dados do celular,
> sem permissão financeira, humano sempre confirma.

## Compatíveis de verdade (Android, local-first)

| Copiloto/ferramenta | Tipo | Por que cabe | Limite |
|---|---|---|---|
| **CerebroIA (este app)** | offline, embutido | zero rede, zero custo, latência 0, já fala/executa em qualquer app | só entende os comandos ensinados |
| **Google AI Edge / Gemini Nano (Play AI libraries)** | on-device | ML no próprio aparelho (sem nuvem), API Java | aparelho restrito; APK exige Play Services com o nano |
| **Ollama (local HTTP)** | on-device via servidor local | modelos Qwen/Llama; REST simples em qualquer tela | precisa PC/servidor Ollama rodando junto |
| **llama.cpp / Qwen2.5-1.5B GGUF** | on-device, próprio | total controle/offline total | APK pesado, precisa validação de hardware |

## Compatíveis, mas nuvem (usar com chave própria e humano conferindo)

| Serviço | Como usar | Nota |
|---|---|---|
| **Google Gemini API** | HttpURLConnection direto (já há INTERNET) | free tier generoso; nunca de dinheiro |
| **OpenAI / DeepSeek / Groq** | mesma chamada REST | latency ok, custo baixo |
| **CopilotKit (AG-UI)** | framework TS para UI generativa | ótimo pro front-end do app; não substitui o núcleo do robô |

## Ferramentas de agente (para estudar / futura integração)

- **opencx-labs/copilot** (5.1k ⭐) — copilot open-source em TypeScript, bom para a parte de UI/orquestração.
- **YourGPT Copilot SDK** (65 ⭐) — SDK embarcável para copilots com o seu LLM; bom para a camada de "falar com LLM".
- **gaia-workflow-engine** (220 ⭐) — orquestrador visual de fluxos de agentes; inspiração para o modo Trader (setup → autorização → execução).
- **Open-Cluely** (195 ⭐) — alternativa open-source ao cluely; leitura de tela + respostas; cuidado: coleta a tela (não é o nosso foco; privacy-first).

## Decisão para o MASCOTE COPILOT

1. **Continuar offline-first** com o CerebroIA atual (rápido, privado, sem chave).
2. **Adicionar um modo "ONLINE" opcional** no app: campo para chave Gemini/OpenAI/DeepSeek + o mesmo fluxo voz → cérebro → ação. NUNCA no modo "trading auto"; humano sempre confirma ordens.
3. **Pipeline já pronto**: Android SpeechRecognizer (ouve) → CerebroIA (entende/raciocina) → TTS + overlay (fala/executa).
4. **Evolução natural**: trocar/augmentar o CerebroIA por um SLM via AI Edge ou Ollama quando o celular/PC suportar — o resto do código fica igual.

## O que NÃO fazer

- Não mandar plano/ordem financeira sem confirmação do humano.
- Não usar chave da corretora em cima — executar só pelo app oficial com o humano na tela.
- Não gravar pessoal na pipeline (mantido offline por padrão).
