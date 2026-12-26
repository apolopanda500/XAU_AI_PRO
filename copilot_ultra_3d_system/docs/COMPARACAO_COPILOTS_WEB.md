# Comparação de Copilots (web)

Fonte: Wikipedia + conhecimento geral. Web search indisponível (402), mas fetch funcionou.

## Principais copilots/assistentes de código

| Copilot | Pontos fortes | Ideias para nosso app |
|---|---|---|
| GitHub Copilot | Autocomplete, chat, agent mode, multi-model (GPT/Claude/Gemini), cloud coding agent | Multi-model routing no hub (já tem Gemini/Groq) |
| Microsoft Copilot | Integração Office/Windows, voz, imagem | Voz + visão multimodal (já) |
| Cursor | IDE agent, edição multi-arquivo, terminal | Ações multi-passo no dispositivo (já parcial) |
| Tabnine | Privacidade, modelos locais | Modo offline/eco (já) |
| Devin AI | Agente autônomo, PR automático | Tarefas autônomas + relatório (já parcial) |
| Replit | Deploy instantâneo, colaboração | Hub Render (já) |

## Melhores práticas a incorporar

1. Multi-model routing com fallback (já implementado no hub).
2. Agent mode: executar comandos e reportar (já parcial via flyToAndTouch).
3. Privacidade: modo eco/offline (já).
4. Feedback visual de progresso (HUD partículas — já).
5. Autocomplete de código no app (futuro: completar comandos por voz).

## Conclusão

Nosso app já cobre: voz, visão, automação, ad sweeper, RPG, 24/7, kill-switch, hub cloud. Próximos: multi-model no hub, modo agent mais autônomo, histórico persistente.