# Guia de Personalização (Copilot Ultra 3D System)

Guia prático para expandir e personalizar o mascote, RPG, radar/mapa, vozes e modos de trabalho sem limitar o crescimento do projeto.

## 1. Aparências (10 por gênero) e filtros

### Onde editar
- Catálogo principal: `android-mascot-app/app/src/main/java/com/seuprojeto/copilot/MascotAppearanceCatalog.kt`
- UI/seleção/filtros: `MainActivity.kt` → `buildAparenciaClassesCard(...)`
- Persistência de perfil: `MascotProgressSave.kt` (`appearanceId`, `unlockedAppearances`, `gender`)
- Aplicação visual: `MascotOverlayService.aplicarConfiguracoes()`, `MascotAvatarView`, `MascoteArte`, `TiposMascote`

### Como adicionar novas aparências
1. Em `MascotAppearanceCatalog`, adicione itens em `masculino` e/ou `feminino` (manter balanceado 10/10 por gênero quando desejado).
2. Defina: `id`, `gender`, `name`, `archetype`, `rarity`, `element`, `baseTipo`, `suggestedClassId`, `levelReq`, `description`.
3. O card de seleção e filtros (raridade, elemento, desbloqueio, busca) passam a refletir automaticamente.
4. A seleção sincroniza `tipoIndex`/classe sugerida e salva no perfil.

### Filtros disponíveis na UI
- **Gênero**: Masculino/Feminino (10 aparências por gênero)
- **Raridade**: Comum → Mítico
- **Elemento**: Neutro, Fogo, Água, Terra, Ar, Luz, Sombra, Elétrico, Gelo, Tecno
- **Somente desbloqueadas**: por nível/desbloqueio
- **Busca**: nome, arquétipo, descrição, raridade, elemento
- **Salvar perfil**: persiste estado completo

## 2. Classes, habilidades e efeitos

### Onde editar
- Catálogo RPG: `MascotRpgCatalog.kt`
  - `classes`: id, nome, função, emblema, cor, descrição, atributos base, tags
  - `skills`: id, nome, classe (ou geral), nível req., cooldown, descrição, efeito
  - `effects`: id, nome, tipo (aura/trail/burst/shield/scan/heal/buff), raridade, descrição
- Save/equipar: `MascotProgressSave.kt` (`classId`, `equippedSkills`, `equippedEffects`, `unlockedEffects`)
- UI: `MainActivity.kt` (seções de classes, habilidades e efeitos)

### Regras atuais (ajustáveis)
- Habilidades equipadas: limite de 4
- Efeitos equipados: limite de 3
- Desbloqueio por nível/regras simples no save (expansível)

## 3. Radar e mapa completo

### Onde editar
- Sistema de mundo: `MascotWorldSystem.kt`
  - `defaultZones()`: zonas base do mapa (id, nome, tipo, descrição, posição x/y, cor)
  - `zones(ctx)`: zonas base + zonas custom salvas (expansível)
  - `scanRadar(ctx)`: geração de sinais em tempo real (eventos, missões, tarefas/ads, plano, voz)
- UI: `MainActivity.kt` → `buildRadarMapCard(...)`

### Como expandir
- Adicionar novas zonas em `defaultZones()` para ampliar o mapa.
- Persistir zonas custom em `custom_zones_json` (`PREFS copilot_world_map`).
- Enriquecer `scanRadar` com novas fontes (apps, mercado, alertas, IA, sensores) mantendo tipos/severidades consistentes.

## 4. Vozes, personas e vozes personalizadas/baixadas

### 4.1 Personas built-in (TTS local)
- Configuração/persistência: `CopilotSettings.voicePersona`, `VoicePersona`
- Aplicação: `SmartAudioCopilotEngine.aplicarPersona()` e `MascotOverlayService.aplicarConfiguracoes()`
- UI: cards de vozes/personas na seção de aparência e biblioteca de vozes

### 4.2 Biblioteca de vozes (catálogo unificado)
- `CustomVoiceLibrary.kt`
  - Perfis built-in + custom (`URL`, `LOCAL_FILE`, `PROVIDER`)
  - Seleção ativa persistida
  - Importação de voz por URL e registro de arquivo local/baixado
  - Lista curada de fontes/sites de vozes IA (pesquisa)

### 4.3 Download/registro de vozes
- `VoiceDownloader.kt`
  - Registro de metadados no catálogo local
  - Suporte a agendamento via `DownloadManager` (quando disponível)
  - Registro de arquivos locais/URLs como perfis selecionáveis
- `MainActivity.kt` → `buildVoiceLibraryCard(...)`
  - "Adicionar URL", "Adicionar local", "Sites IA", seleção/remoção de perfis custom

### 4.4 Integrações gratuitas existentes
- `PollinationsFree.kt`: URLs de TTS/imagem/3D (endpoints gratuitos)
- `PuterJsBridge.kt`: ponte WebView/JS para TTS/imagem via Puter.js (client-side)
- `MascotVozes.kt`: mapeamentos/vozes por provedor e sugestões

### 4.5 Fontes/sites de vozes IA (pesquisa e importação)

> Observação: disponibilidade, licenças e termos variam por provedor. Verifique sempre direitos de uso/redistribuição antes de baixar ou usar vozes em produção.

| Fonte | Tipo | Link | Uso sugerido |
|---|---|---|---|
| ElevenLabs | Comercial/API | https://elevenlabs.io/ | Vozes realistas, personagens, clonagem (conforme plano/licença) |
| PlayHT | Comercial/API | https://play.ht/ | TTS multilíngue e vozes naturais |
| Murf AI | Comercial | https://murf.ai/ | Narração e vozes de personagens |
| LOVO / Genny | Comercial | https://lovo.ai/ | Vozes criativas e personagens |
| Uberduck | Comunidade/API | https://www.uberduck.ai/ | Vozes divertidas/personagens (respeitar termos) |
| FakeYou | Comunidade | https://fakeyou.com/ | Vozes estilo personagem (uso sujeito a termos/licenças) |
| Coqui TTS | Open-source | https://github.com/coqui-ai/TTS | Modelos locais/baixáveis, customização |
| Piper | Open-source | https://github.com/rhasspy/piper | TTS rápido local (ONNX), ideal para offline |
| Bark | Open-source | https://github.com/suno-ai/bark | Voz e efeitos expressivos (local, pesado) |
| Tortoise TTS | Open-source | https://github.com/neonbjb/tortoise-tts | Alta qualidade local (mais lento) |
| AllTalk TTS | Open-source | https://github.com/erew123/alltalk_tts | Servidor local com múltiplos backends |
| OpenVoice | Open-source | https://github.com/myshell-ai/OpenVoice | Controle/clonagem de timbre (pesquisa/uso técnico) |
| Voice.ai | Comercial/app | https://voice.ai/ | Voz em tempo real e biblioteca (ver licença) |
| Pollinations | Gratuito/endpoint | https://pollinations.ai/ | TTS/imagem/3D gratuitos (já referenciado no projeto) |
| Puter | Plataforma/web APIs | https://puter.com/ | Integrações client-side (já referenciado no projeto) |

## 5. Modos de trabalho e comandos de voz

### Onde editar
- Modelo/semântica: `ModosTrabalho.kt`
- UI gerenciador: `MainActivity.kt` (card "Gerenciador de modos")
- Voz/comandos: `WakeCommandDispatcher.kt`
- Execução/turno: `CicloTrabalho.kt`

### Modos principais
- **Livre**: mascote visível/observando, sem ações automáticas na tela.
- **Tarefas**: foco em tarefas/recompensas com segurança.
- **Trader**: foco em mercado/acompanhamento (sem agir sozinho na tela).
- **Integral**: modo unificado/abrangente.

## 6. Níveis, progressão e desbloqueios

- `MascotGamerProgression.kt`: XP, níveis (1..10), stats e ranking.
- `MascotInventory.kt` e `MissionEngine.kt`: recompensas, metas e contadores.
- `MascotAppearanceCatalog.kt`: `levelReq` por aparência.
- `MascotRpgCatalog.kt`: `levelReq` por habilidade.
- `MascotProgressSave.kt`: desbloqueios e estado do perfil.

## 7. Save, exportação e robustez

- **Perfil RPG unificado**: `copilot_mascot_profile_v2` (`MascotProgressSave`)
- **Preferências gerais**: `copilot_settings` (`CopilotSettings`)
- **Mundo/radar custom**: `copilot_world_map` (`MascotWorldSystem`)
- **Biblioteca de vozes custom**: `copilot_voice_library` (`CustomVoiceLibrary`)

Boas práticas:
- Manter IDs estáveis ao evoluir catálogos.
- Adicionar novos campos com defaults seguros.
- Validar build (`:app:assembleRelease`) após cada expansão de dados/UI.

## 8. Ideias de jogos RPG (compatíveis com mascote flutuante)

Inspirações aplicáveis ao projeto (companions flutuantes, HUD leve, progressão e automação assistida):
- **Companion/Pet RPG**: evolução por nível, raridade, afinidade elemental, skins sazonais.
- **Classes híbridas**: suporte + radar, engenheiro + automação, bardo + feedback/motivação.
- **Árvore de habilidades**: ativas (cooldown) e passivas (buffs de eficiência/segurança).
- **Efeitos visuais**: aura, trilha, escudo, pulso de radar, burst, cura.
- **Mapa por zonas**: base/núcleo, missões, mercado, social, academia, sistema, estúdio de voz.
- **Radar tático**: pings por prioridade/severidade (tarefas, alertas, mercado, eventos, voz).
- **Filtros avançados**: gênero, classe, raridade, elemento, desbloqueado, tags, busca textual.
- **Coleção/Diário**: galeria de aparências, conquistas, histórico e metas diárias/semanais/mensais.