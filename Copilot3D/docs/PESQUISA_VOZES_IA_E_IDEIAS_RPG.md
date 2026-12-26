# Pesquisa: Vozes IA e Ideias RPG (Copilot Ultra 3D)

Compilado de pesquisa/curadoria para evolução do mascote flutuante (voz, RPG, radar/mapa, UI).

> Nota: a busca web automatizada do ambiente retornou indisponibilidade (HTTP 402) durante esta execução; este documento consolida fontes conhecidas/relevantes e ideias compatíveis para implementação imediata no projeto.

## 1. Sites e ferramentas de voz IA (TTS, personagens, customização)

### 1.1 Plataformas comerciais / APIs
- **ElevenLabs** — https://elevenlabs.io/
  - Vozes naturais, clonagem, estilos, APIs para apps.
  - Útil para: vozes premium personalizadas e personagens.
- **PlayHT** — https://play.ht/
  - TTS multilíngue, vozes realistas, streaming/API.
- **Murf AI** — https://murf.ai/
  - Narração e vozes para conteúdo; biblioteca ampla.
- **LOVO (Genny)** — https://lovo.ai/
  - Vozes criativas/personagens e produção de áudio.
- **WellSaid Labs** — https://www.wellsaid.io/
  - Vozes corporativas/naturais (foco profissional).

### 1.2 Vozes divertidas / comunidade / personagens
- **Uberduck** — https://www.uberduck.ai/
  - Vozes de personagens, efeitos e TTS comunitário (ver termos/licença).
- **FakeYou** — https://fakeyou.com/
  - TTS comunitário estilo personagens (atenção a direitos de uso).
- **Voice.ai** — https://voice.ai/
  - Voz em tempo real e biblioteca (verificar licenças/uso).

### 1.3 Open-source / local (baixável, personalizável)
- **Piper (rhasspy)** — https://github.com/rhasspy/piper
  - TTS local rápido, modelos ONNX, ótimo para offline/mobile/desktop.
- **Coqui TTS** — https://github.com/coqui-ai/TTS
  - Toolkit open-source com múltiplos modelos e treinamento/fine-tuning.
- **Bark (Suno)** — https://github.com/suno-ai/bark
  - Voz expressiva, risos/efeitos; mais pesado.
- **Tortoise TTS** — https://github.com/neonbjb/tortoise-tts
  - Alta qualidade, geração mais lenta.
- **OpenVoice (MyShell)** — https://github.com/myshell-ai/OpenVoice
  - Controle de timbre/clonagem e estilo (pipeline técnico).
- **AllTalk TTS** — https://github.com/erew123/alltalk_tts
  - Hub/servidor para múltiplos engines locais.
- **XTTS (Coqui ecosystem)** — modelos de voz multilíngue com clonagem (ver repositórios/model cards associados).

### 1.4 Integrações gratuitas já referenciadas no projeto
- **Pollinations** — https://pollinations.ai/
  - Endpoints gratuitos (TTS/imagem/3D) usados/referenciados.
- **Puter** — https://puter.com/
  - Integrações client-side (TTS/imagem via bridge JS/WebView).

### 1.5 Recomendações de implementação (app Android)
- **Curto prazo (já implantado em base):** catálogo unificado de vozes (built-in + URL + arquivo local), seleção e persistência.
- **Médio prazo:** player dedicado para arquivos locais (`.wav/.mp3/.ogg`) e perfis com metadados (idioma, estilo, tags).
- **Médio prazo:** suporte a TTS por provider plugável (Pollinations/Puter/API externa) com fallback para TTS local Android.
- **Longo prazo (offline avançado):** integração com engines locais (ex.: Piper/ONNX via runtime compatível) e cache seguro de modelos.
- **Sempre:** respeitar licenças, direitos autorais e termos de uso das vozes/modelos.

## 2. Ideias de jogos RPG para mascote flutuante (compatíveis)

### 2.1 Sistemas de progressão
- Níveis 1–10+ com marcos visuais (aura, tamanho, partículas, efeitos).
- Raridades: Comum, Incomum, Raro, Épico, Lendário, Mítico.
- Afinidades/elementos: fogo, água, terra, ar, luz, sombra, elétrico, gelo, tecno.
- Patentes/títulos e conquistas (diárias, semanais, mensais).

### 2.2 Classes e papéis (companions flutuantes)
- **Guerreiro**: execução rápida, burst, foco em tarefas.
- **Arcano**: análise, buffs, previsão/insights.
- **Sombra**: precisão, ações discretas, redução de interferência.
- **Guardião**: defesa, estabilidade, segurança operacional.
- **Caçador**: radar, rastreamento, descoberta de oportunidades.
- **Médico/Suporte**: recuperação, manutenção, buffs de suporte.
- **Engenheiro**: automação, otimização, utilitários.
- **Bardo**: motivação, feedback e interação divertida.

### 2.3 Habilidades e efeitos
- **Ativas (cooldown):** pulso de radar, barreira, cura, overclock, salto seguro, destaque de mapa.
- **Passivas:** bônus de XP, redução de cooldown, aumento de alcance do radar, eficiência energética.
- **Efeitos visuais:** aura, trilha, escudo, partículas, scan circular, burst elemental.

### 2.4 Mapa e radar (tático)
- **Mapa por zonas:** Núcleo, Tarefas, Mercado, Social, Aprendizado, Voz, Radar, Sistema (expansível).
- **Radar:** pings com tipo, severidade, distância e ângulo (tarefas, alertas, eventos, mercado, voz).
- **Filtros de radar:** por categoria/severidade/prioridade.

### 2.5 UI/UX para seleção (sem limitar)
- Cards e grids com seleção direta (sem botão único de ciclo).
- Filtros combináveis: gênero, classe, raridade, elemento, desbloqueado, busca textual.
- Pré-visualização de aparência/efeitos e estado equipado.
- Salvamento automático e botão explícito de "Salvar perfil".

## 3. Aplicação no projeto (status)

- **Implementado (base robusta):** 10 aparências por gênero, catálogo de classes/habilidades/efeitos, filtros de aparência, radar/mapa completo (zonas + sinais), biblioteca de vozes com importação por URL/arquivo local, fontes de voz IA listadas, save unificado de perfil RPG.
- **Próximas evoluções sugeridas:** player dedicado para vozes locais, provedores TTS plugáveis, árvore de habilidades com custos/upgrades, inventário/equipamentos expandidos, editor de mapa/zonas custom, missões vinculadas ao mapa/radar.