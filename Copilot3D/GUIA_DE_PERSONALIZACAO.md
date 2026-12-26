# GUIA DE PERSONALIZACAO — COPILOT ULTRA 3D SYSTEM

## 1. Como Adicionar Novas Skins e Corpos
Para expandir além dos 12 corpos e 20 skins atuais, atualize os 3 arquivos abaixo em conjunto:

### Passo 1: TiposMascote.java
Adicione o novo identificador no `enum TiposMascote`:
```java
public enum TiposMascote {
    // ... existentes ...
    NOVO_TIPO("Novo Tipo", "descritivo"),
    // ... 
}
```

### Passo 2: MascotCorpos.kt
Registre os atributos base e multiplicadores de XP:
```kotlin
data class MascotCorpo(
    val id: String,
    val rotulo: String,
    val inteligencia: Int,
    val agilidade: Int,
    val precisao: Int,
    val fatorXp: Float
)
// Adicionar instância do novo tipo
```

### Passo 3: MascoteArte.java
Adicione a paleta de cores e primitivas de desenho correspondentes ao novo tipo.

### Skin Manual
Utilize `MascotRpgEngine.setSkinOverride("NOME_DA_SKIN")` para fixar uma aparência ou `resetSkinPrefs()` para voltar ao padrão automático por nível.

## 2. Como Configurar os 9 Modos de Trabalho
No módulo `configuracoes` (`ConfiguracaoApps.kt` e `ModosTrabalho.kt`), associe o pacote Android desejado para cada modo:

| Modo | Comportamento | App Padrão |
|------|--------------|------------|
| **LIVRE** | Mascote observa sem tocar, touch pass-through ativo | Sem app fixo (passeio livre) |
| **TAREFAS** | Execução automática via AccessibilityService | App configurado pelo usuário |
| **TRADERS** | Ativa leitura de MarketData e TechnicalAnalysis | App de análise financeira |
| **AUTO_COMPLETAR** | Auto-completar tarefas/videos/recompensas | App de recompensas (Kwai/etc) |
| **ESTUDO** | Modo foco sem distrações | App de estudo/leitura |
| **SOCIAL** | Interações sociais limitadas | App de mensagens |
| **SAUDE** | Monitoramento de saúde | App de saúde/conexão |
| **CRIATIVO** | Modo criativo livre | App de criatividade |
| **VIGILANCIA** | Modo de vigilância/atendimento | App de monitoramento |

### Passo 2: Testar mudança de modo
1. Ir em Núcleo → Ajustes → Modos de Trabalho
2. Selecionar um modo
3. O mascote comportará segundo as regras daquele modo

## 3. Como Expandir Vozes IA

### 3.1 Vozes Nativas
Escolha entre as 60+ opções do enum `VoicePersona` no `CopilotVozes.kt` e ajuste timbre/velocidade em `CopilotSettings.kt`:

```kotlin
// No CopilotSettings.kt, a voz é selecionada assim:
val voice = VoicePersona.porId(PreferenceManager.getString("voice_persona", "anime"))
```

### 3.2 Vozes Baixadas (Download)
Utilize `VoiceDownloader.baixarPacoteVoz()` para salvar novos pacotes na pasta `filesDir/voices/`. Eles são carregados automaticamente via `custom_voices.json`.

**Exemplo de download:**
```kotlin
// Baixar nova voz da internet
baixarNovaVoce(context, "minha_voz", "https://exemplo.com/voz.onnx", "Minha Voz Personalizada")
```

**Depois de baixado:**
1. O arquivo `.onnx` será salvo em `context.filesDir/voices/minha_voz.onnx`
2. O JSON `custom_voices.json` registrará o ID, nome, timbre e velocidade
3. A voz aparecerá imediatamente no seletor de Ajustes → Voz
4. Funciona tanto em modo livre quanto em modos de trabalho

## 4. Permissões Críticas no Android (OneUI / Samsung)

Para funcionamento 24/7 sem interrupções, garantir que:

### 4.1 Aparecer sobre outros apps
- **Configuração:** Settings → Apps → Copilot → "Aparecer sobre outros apps" (SYSTEM_ALERT_WINDOW)
- **ADB alternate:** `adb shell appops set com.seuprojeto.copilot SYSTEM_ALERT_WINDOW allow`

### 4.2 Serviço de Acessibilidade
- **Configuração:** Settings → Accessibility → CopilotAccessibilityService → Ligado
- **ADB alternate:** `adb shell pm grant com.seuprojeto.copilot android.permission.BIND_ACCESSIBILITY_SERVICE`

### 4.3 Bateria não restrita
- **Configuração:** Settings → Battery → Copilot → "Não otimizar" / "Isento de suspensão"
- Isso impede que o Android pare o serviço em modo de economia extrema

### 4.4 Notificações persistentes
- O serviço foreground mantém uma notificação mínima na barra de status
- Não pode ser descartada sem encerrar o serviço

## 5. Atalhos Rápidos

| Ação | Atalho | Descrição |
|------|--------|-----------|
| Trocar skin | Botão "Trocar Traje" no Núcleo | Avança para próxima skin da fila |
| Modo secreto | 8 toques canto inferior esq | Alterna Normal ↔ Ultra_SECRET |
| Modo livre | Botão LIVRE no Núcleo | Mascote observa sem atrapalhar |
| Mudar voz | Ajustes → Voz | Seleciona voz na lista VoicePersona |
| Resetar configurações | Ajustes → Sistema → Resetar Skin | Retorna ao estado padrão (nível 1, masculino) |
| Iniciar/parar turno | Botão ▶️/⏸️ no Núcleo | Lancia/para o ciclo autônomo de 60min |