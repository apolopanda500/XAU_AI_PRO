/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System
 * DESENVOLVEDOR & AUTOR: Henrique De Carvalho
 * CONTATO / WHATSAPP: +55 (21) 98315-8911
 * E-MAIL: rickjax123@gmail.com
 * PROPRIEDADE INTELECTUAL EXCLUSIVA - TODOS OS DIREITOS RESERVADOS
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

class SmartAudioCopilotEngine(
    private val context: Context,
    private val onCommandHeard: (String) -> Unit,
) {
    private val appContext: Context = context.applicationContext
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val localVoicePlayer = LocalVoicePlayer(appContext)

    private var isMascotSpeaking = false  // trava anti-eco absoluta
    private var isListening = false
    val isCurrentlyListening: Boolean get() = isListening

    // Hook para a animacao de fala do mascote (lip-sync)
    var onSpeakingStateChanged: ((Boolean) -> Unit)? = null

    // ---- Wake-word (ouvidos sempre atentos): escuta contínua e reage a "mascote"/"copilot" ----
    var onWakeWordDetected: (() -> Unit)? = null
    private var wakeWordMode = false
    private var wakeWordRestartAttempts = 0
    @Volatile private var commandHandledInSession = false
    // Chave de ativação: SOMENTE "mascote" (palavra única eleita pelo humano)
    private val wakeWordKeys = listOf("mascote", "ei mascote", "ok mascote", "fala mascote", "oi mascote")

    // Gatilhos plausíveis de comando (evita ativação por ruído/falsos positivos após "mascote")
    private val commandHints = listOf(
        "abr", "fech", "encerr", "sair", "volt", "minim", "inicio", "home", "recente",
        "play", "paus", "par", "proxim", "anterior", "musica", "video", "tela cheia", "volume", "mudo", "mute", "dj", "toc", "assist", "ouv", "lig", "deslig", "coloc", "tir",
        "pesquis", "busc", "procur",
        "ativ", "acord", "liber", "descans", "estacion",
        "status", "modo", "taref", "trader", "integral", "livre", "plano", "miss", "foco", "mercad", "analis", "oper",
        "clima", "tempo", "arte", "imagem", "desenh", "biblioteca", "print", "captura", "configur", "wifi", "bluetooth", "bateria", "localiz",
        "comprar", "vender", "fechar tudo", "zerar",
        "dan", "acen", "reveren", "pul", "dicionario", "comando", "silencio", "cancel"
    )

    private fun isPlausibleCommand(cmd: String): Boolean {
        val c = cmd.trim().lowercase(Locale("pt", "BR"))
        if (c.length < 2) return false
        if (commandHints.any { c.contains(it) }) return true
        // aceita frases com 2+ palavras (ex.: "abrir youtube") mesmo se variação não listada
        if (c.split("\\s+".toRegex()).filter { it.isNotBlank() }.size >= 2) return true
        return false
    }

    init {
        initTtsWithEchoLock()
    }

    private fun initTtsWithEchoLock() {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("pt", "BR")
                tts?.setSpeechRate(1.12f)
                aplicarPersona()

                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                tts?.setAudioAttributes(attrs)

                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        isMascotSpeaking = true
                        onSpeakingStateChanged?.invoke(true)
                        mainHandler.post { recognizer?.cancel() }
                        requestDuckingFocus(true)
                    }

                    override fun onDone(utteranceId: String?) {
                        onSpeakingStateChanged?.invoke(false)
                        releaseTtsAndRestoreFocus()
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        onSpeakingStateChanged?.invoke(false)
                        releaseTtsAndRestoreFocus()
                    }
                })
            }
        }
    }

    private fun releaseTtsAndRestoreFocus() {
        requestDuckingFocus(false)
        // Aguarda a reverberacao antes de liberar novo ciclo
        mainHandler.postDelayed({
            isMascotSpeaking = false
            // Wake-word: retoma a escuta contínua assim que o mascote termina de falar
            if (wakeWordMode && !isListening) scheduleWakeWordRestart(250L)
        }, 350L)
    }

    fun speak(text: String) {
        if (text.isBlank()) return
        if (!CopilotSettings.vozAtiva) return
        // Se houver mídia tocando, evita falar automaticamente por cima (TTS pode disputar áudio em alguns devices).
        try {
            if (audioManager.isMusicActive) return
        } catch (_: Exception) {}

        // Voz personalizada/local selecionada (CustomVoiceLibrary) -> tenta player local com fallback para TTS
        try {
            val selectedId = CustomVoiceLibrary.selectedId(context)
            val profile = CustomVoiceLibrary.allProfiles(context).firstOrNull { it.id == selectedId }
            if (profile != null && profile.sourceType == VoiceSourceType.LOCAL_FILE) {
                if (localVoicePlayer.validarArquivoVoz(profile.source)) {
                    isMascotSpeaking = true
                    onSpeakingStateChanged?.invoke(true)
                    mainHandler.post { try { recognizer?.cancel() } catch (_: Exception) {} }
                    localVoicePlayer.reproduzirOuFallback(
                        caminhoArquivoLocal = profile.source,
                        textoFallback = text,
                        modoLivreSilencioso = false,
                        onAcionarTtsFallback = { fallbackText ->
                            mainHandler.post {
                                // fallback mantém estado de fala e usa TTS
                                speakViaTts(fallbackText)
                            }
                        },
                        onInicioFala = { _ ->
                            mainHandler.post {
                                isMascotSpeaking = true
                                onSpeakingStateChanged?.invoke(true)
                            }
                        },
                        onFimFala = {
                            mainHandler.post { finalizarFalaNaoTts() }
                        }
                    )
                    return
                }
                // arquivo selecionado indisponível/inválido -> fallback para TTS abaixo
            }
        } catch (_: Exception) {
            // fallback seguro para TTS
        }

        speakViaTts(text)
    }

    private fun speakViaTts(text: String) {
        if (text.isBlank()) return
        try { if (audioManager.isMusicActive) { finalizarFalaNaoTts(); return } } catch (_: Exception) {}
        isMascotSpeaking = true
        onSpeakingStateChanged?.invoke(true)
        mainHandler.post { try { recognizer?.cancel() } catch (_: Exception) {} }
        val utteranceId = "utt_${System.currentTimeMillis()}"
        try {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        } catch (_: Exception) {
            onSpeakingStateChanged?.invoke(false)
            isMascotSpeaking = false
            if (wakeWordMode && !isListening) scheduleWakeWordRestart(350L)
        }
    }

    private fun finalizarFalaNaoTts() {
        onSpeakingStateChanged?.invoke(false)
        isMascotSpeaking = false
        if (wakeWordMode && !isListening) scheduleWakeWordRestart(350L)
    }

    /**
     * Aplica a personalidade de voz escolhida (Anime / Cinema / Mecha / Robotico).
     * Timbre e velocidade vem de CopilotSettings.voicePersona.
     */
    fun aplicarPersona() {
        CopilotSettings.init(appContext)
        val persona = CopilotSettings.voicePersona
        tts?.setPitch(persona.pitch)
        tts?.setSpeechRate(persona.rate)
    }

    /** Garante que uma fala em andamento não bloqueie o push-to-talk manual. */
    fun liberarParaEscutaManual() {
        try { tts?.stop() } catch (_: Exception) {}
        isMascotSpeaking = false
        onSpeakingStateChanged?.invoke(false)
    }

    /** Push-to-Talk manual: sempre abre (2 toques no mascote), sem exigir voz ligada nas configs.
     *  Força modo não-wake-word (o comando executa SEM precisar dizer "mascote" antes). */
    fun listenOnceManual() {
        if (isMascotSpeaking) return
        if (isListening) {
            stopListening()
            return
        }
        // Sessão manual: não exige prefixo "mascote" no comando
        wakeWordMode = false
        isListening = true
        mainHandler.post { startRecognizer() }
    }

    /** Todo comando reconhecido vira ação real (executa e responde). */
    private fun tratarResultadoComando(best: String) {
        val comando = best.lowercase(Locale("pt", "BR")).trim()
        if (comando.isBlank()) return
        onCommandHeard(comando)
    }

    // Push-to-Talk: abre o microfone UMA vez para uma unica frase
    fun listenOnce() {
        // Só escuta se o usuário ativou em Ajustes → Voz
        if (!CopilotSettings.vozAtiva) return
        if (isMascotSpeaking) return
        if (isListening) {
            // Em modo wake-word, "parar" apenas pausa o ciclo; o usuário pode religar via UI
            if (!wakeWordMode) stopListening() else stopWakeWord()
            return
        }
        isListening = true
        mainHandler.post { startRecognizer() }
    }

    fun stopListening() {
        isListening = false
        mainHandler.post {
            try {
                recognizer?.cancel()
                recognizer?.destroy()
                recognizer = null
            } catch (_: Exception) {
            }
        }
    }

    /** Inicia escuta contínua por wake-word ("mascote"/"copilot"). */
    fun startWakeWord() {
        // Escuta contínua apenas se o humano ativou explicitamente "Microfone contínuo".
        // vozAtiva sozinha (ex.: duplo toque) NÃO autoriza microfone automático.
        if (!CopilotSettings.wakeWordAtivo) return
        // Só escuta se o usuário ativou em Ajustes → Voz
        if (!CopilotSettings.vozAtiva) return
        wakeWordMode = true
        wakeWordRestartAttempts = 0
        if (isMascotSpeaking || isListening) return
        if (isMediaActive()) {
            scheduleWakeWordRestart(3000L)
            return
        }
        isListening = true
        mainHandler.post { startRecognizer() }
    }

    /** Para a escuta contínua por wake-word. */
    fun stopWakeWord() {
        wakeWordMode = false
        stopListening()
    }

    fun isWakeWordActive(): Boolean = wakeWordMode

    private fun scheduleWakeWordRestart(delayMs: Long = 350L) {
        if (!wakeWordMode) return
        mainHandler.postDelayed({
            if (!wakeWordMode || isMascotSpeaking || isListening) return@postDelayed
            if (isMediaActive()) {
                scheduleWakeWordRestart(3000L)
                return@postDelayed
            }
            isListening = true
            startRecognizer()
        }, delayMs)
    }

    private fun isMediaActive(): Boolean = try {
        audioManager.isMusicActive
    } catch (_: Exception) {
        false
    }

    private fun startRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            isListening = false
            return
        }
        // Nunca abrir microfone automaticamente com mídia tocando: o reconhecimento
        // rouba áudio focus e pausa YouTube/música. Escuta manual (push-to-talk) é permitida.
        if (isMediaActive() && wakeWordMode) {
            isListening = false
            scheduleWakeWordRestart(3000L)
            return
        }
        commandHandledInSession = false
        try {
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onResults(results: Bundle?) {
                        isListening = false
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val best = matches?.firstOrNull()?.lowercase(Locale("pt", "BR")).orEmpty()
                        com.seuprojeto.copilot.data.memory.CentralEventHub.registrar(
                            com.seuprojeto.copilot.data.memory.CategoriaEvento.IA_VOZ,
                            "Wake-word reconhecida",
                            best
                        )
                        try {
                            if (wakeWordMode) {
                                // Sempre processa no resultado final (comando via parcial desativado para evitar falsos positivos)
                                handleWakeWordResult(best)
                            } else {
                                if (best.isNotBlank()) {
                                    val cmd = best.removePrefix("mascote").removePrefix("copiloto").removePrefix("copilot")
                                        .trim().trimStart(',', '.', ':', ';', '-', '—')
                                    MascotOverlayService.instance?.showBubble("🎙️ \"${best.take(48)}\"")
                                    onCommandHeard(if (cmd.isEmpty()) "ativar" else cmd)
                                }
                            }
                        } catch (t: Throwable) {
                            com.seuprojeto.copilot.data.memory.CentralEventHub.registrar(
                                com.seuprojeto.copilot.data.memory.CategoriaEvento.ALERTA,
                                "Falha ao tratar a wake-word",
                                t.message ?: "erro desconhecido"
                            )
                            if (wakeWordMode) scheduleWakeWordRestart(400L)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        if (!wakeWordMode || commandHandledInSession) return
                        val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()?.lowercase(Locale("pt", "BR")).orEmpty()
                        if (partial.isBlank()) return
                        val normal = partial.trim()
                        // Apenas alerta visual quando começa com "mascote"; comando só no resultado final (evita falsos positivos)
                        val key = wakeWordKeys.firstOrNull { k ->
                            normal == k || normal.startsWith("$k ") || normal.startsWith("$k,") || normal.startsWith("$k:")
                        }
                        if (key != null) {
                            val resto = normal.removePrefix(key).trim().trimStart(',', '.', ':', ';', '-', '—')
                            if (resto.isBlank() || isPlausibleCommand(resto)) onWakeWordDetected?.invoke()
                        }
                    }

                    override fun onError(error: Int) {
                        isListening = false
                        if (wakeWordMode) {
                            // Silêncio/no-match são normais aguardando "Mascote": retoma rápido para tempo real
                            val backoff = when (error) {
                                SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                                SpeechRecognizer.ERROR_CLIENT -> 700L
                                SpeechRecognizer.ERROR_NO_MATCH,
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 250L
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> return
                                SpeechRecognizer.ERROR_NETWORK,
                                SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                                SpeechRecognizer.ERROR_SERVER -> 900L
                                else -> 400L
                            }
                            wakeWordRestartAttempts = (wakeWordRestartAttempts + 1).coerceAtMost(10)
                            scheduleWakeWordRestart(backoff)
                        }
                    }

                    override fun onReadyForSpeech(params: Bundle?) {
                        if (wakeWordMode) wakeWordRestartAttempts = 0
                    }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {
                        // Em push-to-talk aguardamos onResults/onError; em wake-word o reinício fica no handler acima
                    }
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                // Tecnologia Google: modelo livre on-line (mais preciso que offline)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "pt-BR")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                if (wakeWordMode) {
                    // Resposta rápida: detecta "Mascote ..." e finaliza sem longas esperas
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 700L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 300L)
                } else {
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 300L)
                }
            }
            recognizer?.startListening(intent)
        } catch (_: Exception) {
            isListening = false
            if (wakeWordMode) scheduleWakeWordRestart(1500L)
        }
    }

    private fun handleWakeWordResult(texto: String) {
        if (texto.isBlank()) {
            scheduleWakeWordRestart(350L)
            return
        }
        val normal = texto.lowercase(Locale("pt", "BR")).trim()
        // REGRA DE OURO: só executa se a frase COMEÇAR com "mascote" (evita ativação por ruído/áudio de fundo).
        val key = wakeWordKeys.firstOrNull { k ->
            normal == k || normal.startsWith("$k ") || normal.startsWith("$k,") || normal.startsWith("$k:") || normal.startsWith("$k-")
        }
        if (key != null) {
            val resto = normal.removePrefix(key).trim().trimStart(',', '.', ':', ';', '-', '—')
            if (resto.isNotBlank() && isPlausibleCommand(resto)) {
                onWakeWordDetected?.invoke()
                onCommandHeard(resto)
            }
            // Se disse só "mascote" ou comando implausível, ignora sem executar (evita ativação sozinha)
            scheduleWakeWordRestart(350L)
            return
        }
        // Sem "mascote" no início: ignora e volta a aguardar
        scheduleWakeWordRestart(450L)
    }

    private fun requestDuckingFocus(duck: Boolean) {
        // Não solicitar áudio focus: evita pausar/abaixar música e YouTube.
        // O anti-eco é tratado cancelando o reconhecimento durante a fala.
    }

    fun shutdown() {
        try { localVoicePlayer.parar() } catch (_: Exception) {}
        try { tts?.stop() } catch (_: Exception) {}
        stopListening()
        // Remove callbacks pendentes (reinício de wake-word) antes de destruir o TTS.
        mainHandler.removeCallbacksAndMessages(null)
        try { tts?.shutdown() } catch (_: Exception) {}
        tts = null
        recognizer = null
        isListening = false
    }
}
