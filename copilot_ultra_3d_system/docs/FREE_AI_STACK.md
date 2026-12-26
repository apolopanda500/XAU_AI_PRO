# 🆓 Stack 100% Gratuita e Autônoma — Copilot Ultra 3D System

Este documento descreve **todos os componentes gratuitos** usados no projeto,
sem cartão de crédito, sem API key paga, e como manter o sistema rodando
**24/7 online sempre gratuito**.

---

## 1. Visão Geral

| Camada | Componente | Custo | API Key? | Limite |
|--------|-----------|-------|----------|--------|
| IA Texto/LLM | Groq + Gemini + Pollinations | Grátis | Opcional | Rate limits generosos |
| IA Imagens | Pollinations.ai + Puter.ai (txt2img) | Grátis | Não | Ilimitado (Puter) |
| IA Voz/TTS | Pollinations.ai + Puter.ai (txt2speech) | Grátis | Não | Ilimitado (Puter) |
| IA 3D | Pollinations.ai + Microsoft Trellis | Grátis | Não | Grátis |
| Backend/Hospedagem | Render (free tier) | Grátis | Não | Dorme após 15 min → veja Keepalive |
| Android | Kotlin + Canvas 2D + WebView (Puter.js) | Grátis | Não | APK assinado grátis |
| CI/CD | GitHub Actions | Grátis | Não | 2000 min/mês |
| MT5 | EA `.mq5` nativo (demo/real) | Grátis | Não | Depende da corretora |

**Custo total: R$ 0,00 por mês.**

---

## 2. Provedores de IA Gratuitos (sem cartão de crédito)

### 2.1 Pollinations.ai (já integrado no app)
- Imagens: `https://gen.pollinations.ai/image/{prompt}`
- Áudio/TTS: `https://gen.pollinations.ai/audio/{texto}?voice={voz}`
- 3D: `https://gen.pollinations.ai/3d/{texto}?model=microsoft/trellis-2`
- Texto: `https://text.pollinations.ai/{prompt}`
- Chave gratuita opcional: https://enter.pollinations.ai/keys

### 2.2 Puter.ai / Puter.js (NOVO — ilimitado, sem API key)
- TTS: `puter.ai.txt2speech()` — vozes AWS Polly, Gemini, xAI Grok, Speechify
- Imagens: `puter.ai.txt2img()` — Stable Diffusion XL
- Incluído via `PuterJsBridge.kt` (WebView no Android)
- Endpoints server-side: `/ai/imagem`, `/ai/voz`, `/ai/texto`, `/ai/3d/modelo`

### 2.3 Groq (LLM — já integrado no hub)
- Modelos: `llama-3.x`, `qwen`, `mixtral`, etc.
- Rate limit: generous free tier
- Chave: https://console.groq.com/

### 2.4 Google Gemini (LLM — já integrado no hub)
- Modelos: `gemini-*.flash`
- Rate limit: generous free tier
- Chave: https://aistudio.google.com/

---

## 3. Arquivos Novos (aditivos, nada substituído)

### Backend — `nuvem_mcp_hub/`
| Arquivo | Função |
|---------|--------|
| `puter_bridge.py` | Endpoints `/ai/*` para imagens, voz, texto e 3D gratuitos |
| `cloud_copilot_hub.py` | Registra `puter_bridge.router` (linhas 699-702) |

### Android — `android-mascot-app/.../copilot/`
| Arquivo | Função |
|---------|--------|
| `MascotCorpos.kt` | 12 variantes de corpos (Robô, Gata, Dragão, Alienígena, Astronauta, Anjo, Ninja, Ciborgue, Fada, Samurai, Demônio, Mago Cósmico) com níveis de desbloqueio |
| `MascotRoupas.kt` | 12 trajes (Aventureiro, Piloto, Cozinheiro, Cavaleiro, Bruxo, Pirata, Super-Herói, Senhor do Tempo, Reina do Gelo, Reina Élfica, Imperador, Deus Cósmico) |
| `MascotVozes.kt` | 5 provedores de voz grátis (Pollinations, Puter Polly/Gemini/xAI/Speechify) + ~45 vozes |
| `PuterJsBridge.kt` | Bridge WebView para Puter.js (TTS + imagens ilimitados client-side) |

### CI/CD — `.github/workflows/`
| Arquivo | Função |
|---------|--------|
| `keepalive.yml` | Cron a cada 14 min fazendo ping ao `/health` e `/ai/health` do Render para **não dormir nunca** |

---

## 4. Manter o Render Acordado 24/7 (Grátis)

O **Render free tier** coloca o serviço para dormir após 15 minutos sem tráfego.
Para evitar isso, o workflow `.github/workflows/keepalive.yml` faz um `GET /health`
e `GET /ai/health` a cada **14 minutos** via GitHub Actions (grátis).

### Como ativar:

1. No GitHub, vá em **Settings → Secrets and variables → Actions**
2. Adicione:
   - `CLOUD_HUB_URL` = `https://copilot-ultra-3d-hub.onrender.com`
   - `CLOUD_HUB_TOKEN` = seu token secreto (mesmo do `COPILOT_TOKEN`)
3. O workflow roda automaticamente a cada 14 min. Também pode ser disparado manualmente
   via **Actions → Keepalive 24/7 → Run workflow**.

Alternativas gratuitas de ping externo (se preferir não usar GitHub Actions):
- https://cron-job.org (grátis, ping a cada X minutos)
- https://uptimerobot.com (grátis, monitores de HTTP)
- https://betterstack.com (grátis, heartbeat)

---

## 5. Endpoints de IA Gratuitos (Hub)

Todos exigem header `x-token: COPILOT_TOKEN`.

| Endpoint | Método | Descrição |
|----------|--------|-----------|
| `/ai/health` | GET | Health check da ponte de IA gratuita |
| `/ai/imagem` | POST | Gera URL de imagem gratuita (prompt → Pollinations + Puter fallback) |
| `/ai/voz` | POST | Gera URL de áudio TTS gratuito (texto → voz) |
| `/ai/texto` | POST | Resposta de texto gratuita via Pollinations |
| `/ai/vozes/disponiveis` | GET | Lista ~45 vozes gratuitas (Pollinations + Puter) |
| `/ai/imagens/modelos` | GET | Lista modelos de imagem gratuitos |
| `/ai/3d/modelo` | GET | Gera URL de modelo 3D gratuito (Trellis) |

### Exemplo — gerar imagem do mascote com roupa:

```bash
curl -X POST https://copilot-ultra-3d-hub.onrender.com/ai/imagem \
  -H "x-token: SEU_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"prompt":"cute 3D mascot, ninja outfit, black and red, full body","width":512,"height":512}'
```

### Exemplo — gerar voz do mascote:

```bash
curl -X POST https://copilot-ultra-3d-hub.onrender.com/ai/voz \
  -H "x-token: SEU_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"texto":"Olha eu aqui! Sou o mascote Copilot Ultra.","voz":"nova"}'
```

---

## 6. Como Usar no Android (aditivo)

O app Android já possui `PollinationsFree.kt`. Para usar também o Puter.js:

1. Adicione um `WebView` em qualquer activity/fragmento do mascote.
2. Chame `configurarWebViewPuter(webView, bridge)` para inicializar.
3. Use `chamarGerarImagemPuter(webView, prompt)` para gerar imagens ilimitadas.
4. Use `chamarGerarAudioPuter(webView, texto, voz, engine)` para TTS ilimitado.
5. Combine `MascotCorpos` + `MascotRoupas` + `MascotVozes` para criar milhares
   de variantes visuais e sonoras do mascote, tudo gerado por IA gratuita.

### Exemplo de combinação (Kotlin):

```kotlin
val corpo = MascotCorpo.NINJA_SOMBRA   // nível 7+
val roupa = MascotRoupa.SUPER_HEROI    // nível 5+
val voz = MascotVozes.vozParaCorpo(corpo) // "ash"

val prompt = MascotRoupas.promptComCorpo(roupa, corpo)
// → "cute 3D mascot character, Ninja da Sombra, wearing capa e maiô escalonado com emblema, ..."

// Gerar imagem via hub (server-side) ou Puter.js (client-side)
```

---

## 7. Variantes Possíveis do Mascote

Com 12 corpos × 12 roupas × 45 vozes = **6.480 combinações únicas**,
todas geradas com IA 100% gratuita. Cada combinação pode ser desbloqueada
por nível RPG (1 a 10) via `MascotGamerProgression`.

---

## 8. Checklist de Deploy 100% Gratuito

- [ ] Repositório no GitHub (público ou privado, grátis)
- [ ] Hub deployado no Render (free tier) com variáveis `COPILOT_TOKEN`, `GEMINI_API_KEY`, `GROQ_API_KEY`
- [ ] Secrets do GitHub Actions: `CLOUD_HUB_URL`, `CLOUD_HUB_TOKEN`, `RELEASE_KEYSTORE_B64`, etc.
- [ ] Workflow `keepalive.yml` ativo (ping a cada 14 min)
- [ ] Build Android via GitHub Actions (`build_android_apk.yml`)
- [ ] APK assinado disponível na aba Actions para download
- [ ] Testar `adb install -r` no celular físico para validar 120 FPS reais
- [ ] Testar Kill-Switch físico (Volume - 3x) em conta Demo

---

## 9. Limites Honestos (transparência)

| Serviço | Limite Gratuito | Solução se exceder |
|---------|----------------|-------------------|
| Render | Dorme após 15 min sem tráfego | Keepalive cron (já configurado) |
| Groq | Rate limit por minuto/dia | Fallback para Gemini ou Pollinations |
| Gemini | Rate limit por minuto/dia | Fallback para Groq ou Pollinations |
| Pollinations | Rate limit suave | Fallback para Puter.js client-side |
| Puter.js | Client-side, ilimitado | Depende do navegador do usuário |
| GitHub Actions | 2000 min/mês grátis | Suficiente para keepalive + CI |

---

## 10. Créditos e Autoria

**Desenvolvedor & Autor:** Henrique De Carvalho  
**WhatsApp:** +55 (21) 98315-8911  
**E-mail:** rickjax123@gmail.com  
**Repositório:** https://github.com/apolopanda500/copilot-ultra-3d-system

Todos os direitos reservados. Projeto 100% gratuito e autônomo.
