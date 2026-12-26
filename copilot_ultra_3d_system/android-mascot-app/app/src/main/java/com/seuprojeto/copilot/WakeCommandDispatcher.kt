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
import android.net.Uri

object WakeCommandDispatcher {

    @Volatile @JvmStatic var VOZ_ULTIMO_CATALOGO: String = ""
        private set

    /** Ordem preparada por voz aguardando "confirmar ordem" (modo único, sem Modo Ultra). */
    @Volatile private var ordemPendente: String? = null

    /** Cliente HTTP único e reutilizável (pool de conexões) para chamadas do dispatcher. */
    private val sharedClient: okhttp3.OkHttpClient by lazy {
        okhttp3.OkHttpClient.Builder()
            .callTimeout(12, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    fun ultimoCatalogoVoz(): String = VOZ_ULTIMO_CATALOGO

    /** Acha e aperta um botão PLAY/REPRODUZIR/ASSISTIR visível na tela (ação real). */
    private fun tapPlayNaTela(): Boolean {
        val svc = CopilotAccessibilityService.instance ?: return false
        val root = svc.rootInActiveWindow ?: return false
        val fila = ArrayDeque<android.view.accessibility.AccessibilityNodeInfo>()
        fila.add(root)
        var visitados = 0
        try {
            while (fila.isNotEmpty() && visitados < 400) {
                val n = fila.removeFirst()
                visitados++
                for (i in 0 until n.childCount) n.getChild(i)?.let { fila.add(it) }
                val label = (n.text?.toString() ?: n.contentDescription?.toString() ?: "")
                    .trim().lowercase(java.util.Locale("pt", "BR"))
                val acao = label == "play" || label.startsWith("play ") || label.startsWith("reproduzir") ||
                    label.startsWith("assistir") || label == "ver" || label.startsWith("ver video") ||
                    label.startsWith("ver vídeo")
                if (label.length <= 160 && acao) {
                    var alvo: android.view.accessibility.AccessibilityNodeInfo? = n
                    var depth = 0
                    while (alvo != null && depth < 5 && !alvo.isClickable) {
                        alvo = alvo.parent
                        depth++
                    }
                    if (alvo != null) {
                        if (alvo.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)) return true
                        val r = android.graphics.Rect()
                        alvo.getBoundsInScreen(r)
                        if (r.width() > 0 && r.height() > 0) {
                            svc.performPhysicalTap(r.exactCenterX(), r.exactCenterY())
                            return true
                        }
                    }
                }
                if (n !== root) try { n.recycle() } catch (_: Exception) {}
            }
            return false
        } finally {
            // Recicla o que sobrou na fila (nunca o root, que pertence ao serviço).
            while (fila.isNotEmpty()) {
                val resto = fila.removeFirst()
                if (resto !== root) try { resto.recycle() } catch (_: Exception) {}
            }
        }
    }

    fun dispatch(
        context: Context,
        comando: String,
        voiceEngine: SmartAudioCopilotEngine,
        onSendToCloud: (String, Boolean) -> Unit
    ) {
        // Comando sem acentos e em minúsculas — casa mesmo com fala imperfeita do reconhecedor
        DjController.init(context)
        fun semAcento(s: String): String =            java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
                .lowercase(java.util.Locale("pt", "BR"))
                .trim()
        com.seuprojeto.copilot.data.memory.CentralEventHub.registrar(
            com.seuprojeto.copilot.data.memory.CategoriaEvento.IA_VOZ,
            "Comando de voz reconhecido",
            comando
        )
        val cmd = semAcento(comando)

        // MASCOTE NO TERMINAL: toca, digita o comando escrito e aperta Run + valida.
        run {
            val gatilho = cmd.startsWith("mascote no terminal") || cmd.startsWith("mascote terminal") ||
                cmd.startsWith("digite no terminal") || cmd.startsWith("executa no terminal") ||
                cmd.startsWith("executar no terminal") || cmd.startsWith("rode no terminal") ||
                cmd.startsWith("comando no terminal") || cmd.startsWith("no terminal") ||
                cmd.startsWith("digita no terminal")
            if (gatilho) {
                var alvo = cmd
                    .removePrefix("mascote no terminal").removePrefix("mascote terminal")
                    .removePrefix("digite no terminal").removePrefix("executa no terminal")
                    .removePrefix("executar no terminal").removePrefix("rode no terminal")
                    .removePrefix("comando no terminal").removePrefix("no terminal")
                    .removePrefix("digita no terminal").trim()
                // remover verbos iniciais de digitacao
                alvo = alvo.removePrefix("digite").removePrefix("digita").removePrefix("escreve").removePrefix("escreva")
                    .removePrefix("execute").removePrefix("executa").removePrefix("rode").removePrefix("mande").trim()
                val comandoFinal = alvo.ifBlank { "/help" }
                MascotOverlayService.instance?.showBubble("Mascote no Terminal...")
                voiceEngine.speak("Abrindo Terminal, digitando e validando.")
                Thread {
                    try {
                        val r = com.seuprojeto.copilot.automation.engine.MascotTerminalCommander.executarDetalhado(
                            comando = comandoFinal,
                            falar = { fala -> try { voiceEngine.speak(fala) } catch (_: Exception) {} },
                            bubble = { b -> try { MascotOverlayService.instance?.showBubble(b) } catch (_: Exception) {} }
                        )
                        try { MascotOverlayService.instance?.showBubble(if (r.ok) "Validado" else "Confira o Terminal") } catch (_: Exception) {}
                    } catch (_: Exception) {}
                }.start()
                return
            }
        }

        //         // ===== NAVEGACAO DE ABAS (novos comandos de voz; indices reais 0..4) =====
        run {
            val alvo = cmd
                .removePrefix("abrir").removePrefix("abre").removePrefix("ir para").removePrefix("vai para").removePrefix("vai")
                .removePrefix("mostra").removePrefix("mostre").trim()
            fun idx(nome: String): Int? = when (nome) {
                "nucleo", "inicio", "home" -> 0
                "arena" -> 1
                "mercado" -> 2
                "terminal" -> 3
                "ajustes", "configuracoes", "configuracao", "settings" -> 4
                else -> null
            }
            val navGatilho = cmd.startsWith("abrir") || cmd.startsWith("abre ") || cmd.startsWith("ir para") || cmd.startsWith("vai para")
            val i = idx(alvo)
            if (navGatilho && i != null) {
                com.seuprojeto.copilot.MainActivity.bridgeSelecionarAba(i)
                voiceEngine.speak("Abrindo " + alvo + ".")
                return
            }
        }

        // ===== ENSINAR VOZ (igual Google Voice): catalogo A-Z + palavras/nomes por letra =====
        if (cmd == "ensinar voz" || cmd == "ensina voz" || cmd == "comandos de voz" || cmd == "comando de voz" ||
            cmd == "lista de comandos" || cmd == "quais comandos" || cmd == "que comandos existem" || cmd.startsWith("ensina voz")) {
            val texto = VoiceCommandCatalog.ensinarVoz()
            com.seuprojeto.copilot.data.memory.CentralEventHub.registrar(
                com.seuprojeto.copilot.data.memory.CategoriaEvento.SISTEMA, "Ensinar voz", "catalogo A-Z comandos + palavras"
            )
            // fala um resumo (nao le as ~200 linhas) + deixa catalogo no Terminal
            voiceEngine.speak("Catalogo de voz A ate Z pronto. Fale qualquer comando. Disse ensinar voz para ver tudo.")
            try { com.seuprojeto.copilot.MascotOverlayService.instance?.showBubble("Ensinar voz: A-Z") } catch (_: Exception) {}
            try { com.seuprojeto.copilot.CopilotAccessibilityService.instance } catch (_: Exception) {}
            VOZ_ULTIMO_CATALOGO = texto
            return
        }

        // LETRA X / palavras por letra A..Z
        run {
            val m = Regex("(letra|comandos da letra|palavras da letra|nomes da letra|comandos de|palavras de)\\s+([a-zA-Z])\\b").find(cmd)
            val unica = Regex("^([a-zA-Z])$").find(cmd)
            if (m != null || unica != null || cmd.startsWith("letra")) {
                val letra = (m?.groupValues?.get(2) ?: unica?.groupValues?.get(1) ?: cmd.removePrefix("letra").trim().take(1)).firstOrNull()?.uppercaseChar() ?: 'A'
                val cartao = VoiceCommandCatalog.cartaoLetra(letra)
                voiceEngine.speak(cartao.take(280))
                VOZ_ULTIMO_CATALOGO = cartao
                return
            }
        }

        // fallback: tenta resolver pelo catalogo de voz (comandos novos + aliases) sem duplicar acao perigosa
        run {
            val resolvido = VoiceCommandCatalog.resolver(comando)
            if (resolvido != null && !resolvido.planejado) {
                when {
                    resolvido.rota.startsWith("TERMINAL:") -> {
                        val comandoTerm = resolvido.rota.removePrefix("TERMINAL:").trim().ifBlank { "/help" }
                        com.seuprojeto.copilot.automation.engine.MascotTerminalCommander.executarDetalhado(
                            comando = comandoTerm,
                            falar = { f -> try { voiceEngine.speak(f) } catch (_: Exception) {} },
                            bubble = { b -> try { com.seuprojeto.copilot.MascotOverlayService.instance?.showBubble(b) } catch (_: Exception) {} }
                        )
                        return
                    }
                    // nao re-dispatchar para evitar loop; so informar a rota real quando ja nao casou acima
                }
            } else if (resolvido != null && resolvido.planejado) {
                voiceEngine.speak("${resolvido.nome} esta planejado, ainda nao tem motor.")
                return
            }
        }

        // Meta real: todo comando executado conta para as missões do dia.
        MissionEngine.registrar(context, "cmds", 1)
        try {
            com.seuprojeto.copilot.domain.rpg.ProgressionMissionsAndPlansEngine
                .registrarProgressoMissaoReal(context, "D_VOZ", 1)
        } catch (_: Exception) {}

        // 0.4 CONTROLE DO VÍDEO/MÚSICA COM VOZ — IGNORA frases com negação ("não pausa", "sem parar", "nem próxima")
        val negated = cmd.contains("nao ") || cmd.contains("não ") || cmd.contains("nem ") || cmd.contains("sem ")
        if (!negated && (cmd.contains("video") || cmd.contains("vídeo") || cmd.contains("musica") || cmd.contains("música") || cmd.contains("faixa") || cmd.contains("som") || cmd.contains("clip") || cmd.contains("clipe") || cmd.contains("audio") || cmd.contains("áudio"))) {
            when {
                cmd.contains("parar") || cmd.contains("pausa") || cmd.contains("pausar") || cmd.contains("para de") || cmd.contains("travar") -> {
                    if (!DjController.permitirTeclaMidiaAgora()) return
                    DjController.playPause(context)
                    voiceEngine.speak("Pausando."); MascotOverlayService.instance?.showBubble("⏸️ Pausado")
                    return
                }
                cmd.contains("proximo") || cmd.contains("próxima") || cmd.contains("avancar") || cmd.contains("pula") -> {
                    if (!DjController.permitirTeclaMidiaAgora()) return
                    DjController.proxima(context)
                    voiceEngine.speak("Próxima."); MascotOverlayService.instance?.showBubble("⏭️ Próxima")
                    return
                }
                cmd.contains("anterior") || cmd.contains("voltar a") || cmd.contains("faixa anterior") || cmd.contains("retrocede") -> {
                    if (!DjController.permitirTeclaMidiaAgora()) return
                    DjController.anterior(context)
                    voiceEngine.speak("Anterior."); MascotOverlayService.instance?.showBubble("⏮️ Anterior")
                    return
                }
            }
        }
        // Navegação: SAIR = home · FECHAR = voltar · VOLTAR = voltar
        // 0.3.5 "MASCOTE TELA CHEIA" — duplo toque no vídeo (YouTube alterna fullscreen; Kwai já é fullscreen)
        if (cmd.contains("tela cheia") || cmd.contains("tela inteira") || cmd.contains("fullscreen") || cmd.contains("full screen")) {
            val svc = CopilotAccessibilityService.instance
            if (svc != null) {
                val dm = context.resources.displayMetrics
                val cx = dm.widthPixels / 2f
                val cy = dm.heightPixels * 0.3f
                svc.performPhysicalTap(cx, cy)
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ svc.performPhysicalTap(cx, cy) }, 90L)
                voiceEngine.speak("Tela cheia.")
                MascotOverlayService.instance?.showBubble("⛶ Tela cheia")
            } else {
                voiceEngine.speak("Serviço de acessibilidade não está ativo.")
            }
            return
        }

        // 0.3 FECHAR / ENCERRAR = matar a janela do app (processo morto), não só minimizar
        if ((cmd.contains("fechar") || cmd.contains("fecha") || cmd.contains("encerrar") || cmd.contains("encerra"))
            && !cmd.contains("minimizar")) {
            // Extrai o nome do app (o que vem depois de fechar/encerrar, ou o app em foco)
            val nomeApp = cmd.replace(Regex("(?i)(fechar|fecha|encerrar|encerra)\\s*(o|a|as|os)?\\s*"), "").trim()
            val svc = CopilotAccessibilityService.instance
            // 1) BACK para fechar a tela atual do app
            svc?.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
            // 2) Se mencionou app pelo nome, mata também o processo dele
            if (nomeApp.isNotBlank()) {
                val pkg = resolverPacote(context, nomeApp)
                if (pkg != null) {
                    try {
                        (context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager)
                            .killBackgroundProcesses(pkg)
                    } catch (_: Exception) {}
                    // 3) HOME para sair de cena por completo
                    svc?.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME)
                    voiceEngine.speak("Fechei $nomeApp.")
                    MascotOverlayService.instance?.showBubble("❌ $nomeApp fechado")
                    return
                }
            }
            voiceEngine.speak("Fechando.")
            MascotOverlayService.instance?.showBubble("⬅️ Fechou a janela")
            return
        }

        // 0.4.0 SAIR / MINIMIZAR = home (YouTube/Kwai entram em Picture-in-Picture se ativado)
        if (cmd == "sair" || cmd.startsWith("sair do") || cmd.startsWith("sair da") || cmd == "voltar para o inicio" || cmd.startsWith("ir embora") ||
            cmd.contains("minimizar") || cmd.contains("minimize") || cmd == "minimize" || cmd == "minimiza" || cmd == "minimizar") {
            CopilotAccessibilityService.instance?.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME)
            voiceEngine.speak("Minimizado."); MascotOverlayService.instance?.showBubble("⛶ Minimizado")
            return
        }
        // 0.4.1 VOLTAR = só volta uma tela (não fecha o app)
        if (cmd == "voltar" || cmd == "volta" || cmd == "back" || cmd.startsWith("voltar para")) {
            CopilotAccessibilityService.instance?.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
            voiceEngine.speak("Voltando."); MascotOverlayService.instance?.showBubble("⬅️ Voltou")
            return
        }

        // 0.5 TRAVA TOTAL por voz: "PARAR COPILOT" / "PARAR TUDO AGORA" encerra
        // subprocessos, servicos e notificacao — mesmo efeito do botao de emergencia.
        if (cmd.contains("parar copilot") || cmd.contains("pare o copilot") || cmd.contains("parar tudo agora") ||
            cmd.contains("pare tudo agora") || cmd == "parar tudo" || cmd == "pare tudo" || cmd == "para tudo" ||
            cmd == "/stop" || cmd.contains("kill all")) {
            try {
                com.seuprojeto.copilot.automation.engine.CopilotMasterStopController
                    .pararCopilotCompletamente(context, false)
            } catch (_: Exception) {}
            voiceEngine.speak("Copilot parado completamente. Processos e servicos encerrados.")
            MascotOverlayService.instance?.showBubble("🛑 Copilot parado")
            return
        }

        // 0.5 Comando soberano de parada leve: pausa midia / volta ao modo livre.
        if (cmd == "parar" || cmd == "pare" || cmd == "pode parar" || cmd == "chega" || cmd == "cancela" || cmd == "cancelar" || cmd == "silencio" || cmd == "silêncio") {
            // Se há música/vídeo tocando, "parar" também pausa a mídia (play/pause)
            val amCtx = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
            if (amCtx.isMusicActive) {
                DjController.playPause(context)
                voiceEngine.speak("Pausando."); MascotOverlayService.instance?.showBubble("⏸️ Pausado")
                return
            }
            ModosTrabalho.setModo(context, ModoTrabalho.LIVRE)
            CicloTrabalho.parar(context, "mascote parar (voz)")
            voiceEngine.speak("Parado. Modo livre ativado: sem ações automáticas na tela.")
            MascotOverlayService.instance?.showBubble("⏹️ Parado · modo livre")
            return
        }

        // 0. SALVAR CONTA / OPERADOR: "conta rickjax123@gmail.com" — persiste e reporta
        val emailRegex = Regex("""\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b""")
        if (cmd.contains("conta ") || cmd.contains("operador ") || cmd.contains("email ")) {
            val match = emailRegex.find(comando)?.value
            if (match != null) {
                context.getSharedPreferences("copilot_operator_auth", Context.MODE_PRIVATE)
                    .edit().putString("operator_id", match).apply()
                voiceEngine.speak("Conta salva: $match")
                MascotOverlayService.instance?.showBubble("💾 $match")
                return
            }
        }

        // 1. "mascote ativar" / "acordar" / "liberar" -> sai da borda
        if (cmd.contains("ativar") || cmd.contains("acordar") || cmd.contains("liberar")) {
            MascotOverlayService.instance?.wakeUpAndRoam()
            voiceEngine.speak("Estou pronto. Pode falar.")
            MascotOverlayService.instance?.showBubble("Tô aqui! 👀")
            return
        }

        // 2. "mascote descansar" / "estacionar" / "parar" -> vai para a borda
        if (cmd.contains("descansar") || cmd.contains("estacionar") || cmd.contains("parar")) {
            MascotOverlayService.instance?.dockToEdge()
            voiceEngine.speak("Estacionado na borda.")
            MascotOverlayService.instance?.showBubble("Boa noite 🌙")
            return
        }

        // 3.2 "MASCOTE APERTE O PLAY": media key — 1 toque exato por comando, sem tocar na tela
        if (cmd.contains("play") || cmd.contains("reproduzir") || cmd.contains("assistir") ||
            cmd.contains("tocar") || cmd.contains("iniciar video") || cmd.contains("iniciar vídeos") ||
            cmd.contains("iniciar musica") || cmd.contains("iniciar música") || cmd.contains("ouvir musica") ||
            cmd.contains("ouvir música") || cmd.contains("colocar musica") || cmd.contains("colocar música") ||
            cmd.contains("iniciar o video") || cmd.contains("iniciar o vídeo") || cmd.contains("ver video") ||
            cmd.contains("ver vídeos") || cmd.contains("video") && cmd.contains("iniciar") ||
            cmd.contains("vídeo") && cmd.contains("iniciar") || cmd.contains("musica") && cmd.contains("iniciar")) {
            // 1) Aperta o botão PLAY visível na tela (vídeo/música de QUALQUER app).
            if (tapPlayNaTela()) {
                voiceEngine.speak("Apertei o play.")
                MascotOverlayService.instance?.showBubble("▶️ Play apertado")
                return
            }
            // 2) Sem botão visível: tecla de mídia do Android.
            if (!DjController.permitirTeclaMidiaAgora()) return
            DjController.playPause(context)
            voiceEngine.speak("Ok.")
            MascotOverlayService.instance?.showBubble("⏯️ Play")
            return
        }

        // 3.4 MODO DJ / MP3 / CONTROLE DE MÍDIA (Spotify, YouTube, MP3...)
        if (cmd.contains("modo dj") || cmd.contains("dj mode") || cmd.contains("iniciar dj") || cmd.contains("ativa dj") || cmd.contains("dj na area")) {
            DjController.modoDjAtivo = true
            MascotOverlayService.instance?.wakeUpAndRoam()
            MascotOverlayService.instance?.showBubble("🎧 MODO DJ")
            voiceEngine.speak(DjController.vinheta() + " Modo DJ ativado! Pode pedir: próxima música, DJ na área, mais alto!")
            return
        }
        if (cmd.contains("desligar dj") || cmd.contains("desativar dj") || cmd.contains("sair do dj") || cmd.contains("fim do dj")) {
            DjController.modoDjAtivo = false
            MascotOverlayService.instance?.showBubble("🎧 DJ off")
            voiceEngine.speak("DJ off. Voltei para o modo normal.")
            return
        }
        if (DjController.modoDjAtivo && (cmd.contains("dj") || cmd.contains("hype") || cmd.contains("anima"))) {
            voiceEngine.speak(DjController.fraseDj(cmd))
            MascotOverlayService.instance?.showBubble("🎧 " + DjController.fraseDj(cmd).take(28))
            return
        }
        if (cmd.contains("proxima musica") || cmd.contains("proxima faixa") || cmd.contains("proxima") ||
            cmd.contains("passa a musica") || cmd.contains("avancar") || cmd.contains("pula a musica") ||
            cmd.contains("próxima") || cmd.contains("próxima música") || cmd.contains("troca a musica") || cmd.contains("troca a música")) {
            DjController.proxima(context)
            voiceEngine.speak("Próxima!")
            MascotOverlayService.instance?.showBubble("⏭️ Próxima")
            return
        }
        if (cmd.contains("musica anterior") || cmd.contains("anterior") || cmd.contains("volta a musica") ||
            cmd.contains("musica passada") || cmd.contains("faixa anterior") || cmd.contains("volta a faixa")) {
            DjController.anterior(context)
            voiceEngine.speak("Voltei a faixa anterior.")
            MascotOverlayService.instance?.showBubble("⏮️ Anterior")
            return
        }
        if (cmd.contains("pausar") || cmd.contains("pausa") || cmd.contains("pausar musica") ||
            cmd.contains("para a musica") || cmd.contains("parar a musica") || cmd.contains("continua a musica") ||
            cmd.contains("continuar a musica") || cmd.contains("retomar") || cmd.contains("musica continua")) {
            DjController.playPause(context)
            voiceEngine.speak("Play/pause.")
            MascotOverlayService.instance?.showBubble("⏯️ Play/Pause")
            return
        }
        if (cmd.contains("aumentar volume") || cmd.contains("mais alto") || cmd.contains("volume mais alto") ||
            cmd.contains("aumenta o volume") || cmd.contains("som mais alto") || cmd.contains("volume pra cima") ||
            cmd.contains("subir volume") || cmd.contains("subir o volume")) {
            DjController.volumeMais(context)
            return
        }
        if (cmd.contains("diminuir volume") || cmd.contains("menos alto") || cmd.contains("volume mais baixo") ||
            cmd.contains("diminuir o volume") || cmd.contains("abaixar o volume") || cmd.contains("abaixa o volume") ||
            cmd.contains("volume pra baixo") || cmd.contains("descer volume")) {
            DjController.volumeMenos(context)
            return
        }
        if (cmd.contains("volume maximo") || cmd.contains("volume máximo") || cmd.contains("aloca o volume") ||
            cmd.contains("no talo") || cmd.contains("no maximo") || cmd.contains("no máximo") || cmd.contains("explodir o volume")) {
            DjController.volumeMaximo(context)
            voiceEngine.speak("No talo!")
            return
        }
        if (cmd.contains("volume minimo") || cmd.contains("volume mínimo") || cmd.contains("volume zero") ||
            cmd.contains("quase mudo") || cmd.contains("baixar tudo")) {
            DjController.volumeMinimo(context)
            return
        }
        if (cmd.contains("mute") || cmd.contains("mudo") || cmd.contains("silencio") || cmd.contains("silêncio") ||
            cmd.contains("sem som") || cmd.contains("cala o som")) {
            DjController.volumeMudo(context)
            voiceEngine.speak("Mudo.")
            return
        }
        // "volume 50", "volume para 80", "volume em 30"
        Regex("volume (?:para |em |de )?(\\d{1,3})").find(cmd)?.let { m ->
            val pct = m.groupValues[1].toIntOrNull()
            if (pct != null) {
                DjController.volumeDefinirPercentual(context, pct.coerceIn(0, 100))
                voiceEngine.speak("Volume em $pct por cento.")
                return
            }
        }
        if (cmd.contains("qual o volume") || cmd.contains("volume atual") || cmd.contains("quanto de volume")) {
            voiceEngine.speak("Volume em ${DjController.volumeNivel(context)} por cento.")
            return
        }

        // 3.1 "mascote fechar [app]": aperta VOLTAR (sai do app) / HOME (se sair não bastar)
        if (cmd.startsWith("fechar ") || cmd.startsWith("fecha ") || cmd.startsWith("sair do ") || cmd.startsWith("sair da ") || cmd == "voltar" || cmd == "back") {
            val svc = CopilotAccessibilityService.instance
            if (svc != null) {
                svc.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
                voiceEngine.speak("Fechando.")
                MascotOverlayService.instance?.showBubble("⬅️ Voltar")
            } else {
                voiceEngine.speak("O serviço de acessibilidade não está ativo.")
            }
            return
        }

        if (cmd.startsWith("inicio") || cmd.startsWith("home") || cmd == "ir para inicio" || cmd == "ir para o inicio") {
            val svc = CopilotAccessibilityService.instance
            if (svc != null) {
                svc.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME)
                voiceEngine.speak("Voltando para a tela inicial.")
            }
            return
        }

        if (cmd == "appswitch" || cmd.contains("aplicativos recentes") || cmd.contains("aba aberta") || cmd.contains("apps abertos")) {
            val svc = CopilotAccessibilityService.instance
            if (svc != null) {
                svc.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS)
                voiceEngine.speak("Mostrando os apps recentes.")
            }
            return
        }

        // 3. "mascote abrir apps X" -> abre o APP INSTALADO (nunca o navegador)
        val prefixosAbrir = listOf(
            "abrir o ", "abrir a ", "abrir os ", "abrir as ", "abrir app ", "abrir aplicativo ",
            "abrir ", "abre o ", "abre a ", "abre ", "lança o ", "lanca o ", "lança ", "lanca ", "iniciar o ", "inicia o "
        )
        val prefixoUsado = prefixosAbrir.firstOrNull { cmd.startsWith(it) }
        if (prefixoUsado != null) {
            val appName = cmd.removePrefix(prefixoUsado).trim().removePrefix("app ").removePrefix("o ").trim()
            if (launchAppByName(context, appName)) {
                voiceEngine.speak("Abrindo $appName.")
                MascotOverlayService.instance?.showBubble("Abrindo $appName...")
                return
            }
            voiceEngine.speak("Não achei o app '$appName' instalado no celular.")
            MascotOverlayService.instance?.showBubble("App '$appName' não instalado")
            return
        }

        // 3.5 PESQUISAR / BUSCAR na web
        val prefixosBusca = listOf("pesquisar ", "pesquisa ", "buscar ", "busca ", "procurar ", "procura ", "pesquisar por ", "buscar por ", "procurar por ")
        val prefixoBusca = prefixosBusca.firstOrNull { cmd.startsWith(it) }
        if (prefixoBusca != null) {
            val termo = cmd.removePrefix(prefixoBusca).trim()
            if (termo.isNotBlank()) {
                try {
                    val intent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                        putExtra("query", termo)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    voiceEngine.speak("Pesquisando $termo.")
                    MascotOverlayService.instance?.showBubble("🔎 $termo")
                } catch (_: Exception) {
                    try {
                        val uri = android.net.Uri.parse("https://www.google.com/search?q=" + java.net.URLEncoder.encode(termo, "UTF-8"))
                        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        voiceEngine.speak("Pesquisando $termo.")
                    } catch (_: Exception) {
                        voiceEngine.speak("Não consegui pesquisar agora.")
                    }
                }
                return
            }
        }

        // X. COMANDOS DE SISTEMA NO CELULAR: configurações, wifi, bluetooth, print
        fun abrirConfig(acao: String, rotulo: String) {
            try {
                context.startActivity(Intent(acao).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
                voiceEngine.speak("Abrindo $rotulo.")
                MascotOverlayService.instance?.showBubble("$rotulo")
            } catch (_: Exception) {
                voiceEngine.speak("Não consegui abrir $rotulo.")
            }
        }
        if (cmd.contains("configuraç") || cmd.contains("configurac") || cmd.contains("ajustes gerais")) {
            abrirConfig(android.provider.Settings.ACTION_SETTINGS, "Configurações"); return
        }
        if (cmd.contains("wifi") || cmd.contains("wi-fi")) {
            abrirConfig(android.provider.Settings.ACTION_WIFI_SETTINGS, "Wi-Fi"); return
        }
        if (cmd.contains("bluetooth")) {
            abrirConfig(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth"); return
        }
        if (cmd.contains("dados móveis") || cmd.contains("dados moveis") || cmd.contains("rede celular")) {
            abrirConfig(android.provider.Settings.ACTION_DATA_ROAMING_SETTINGS, "Dados móveis"); return
        }
        if (cmd.contains("bateria") || cmd.contains("economia de energia")) {
            abrirConfig(android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS, "Bateria"); return
        }
        if (cmd.contains("localiz")) {
            abrirConfig(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS, "Localização"); return
        }
        if (cmd.contains("print") || cmd.contains("captura de tela") || cmd.contains("screenshot")) {
            val ok = CopilotAccessibilityService.instance?.tirarScreenshot() == true
            voiceEngine.speak(if (ok) "Captura de tela salva." else "Não consegui tirar a captura de tela.")
            MascotOverlayService.instance?.showBubble(if (ok) "📸 Print salvo" else "❌ Sem permissão")
            return
        }

        // 4. STATUS do sistema (sem trocar aparencia): nivel, XP, modo, posicao
        if (cmd.contains("status modo") || cmd.contains("modo atual") || cmd.contains("status trabalho") || cmd.contains("status do trabalho")) {
            val msg = ModosTrabalho.resumo(context) + " · " + CicloTrabalho.status(context)
            voiceEngine.speak(msg.take(350))
            MascotOverlayService.instance?.showBubble(ModosTrabalho.modoAtual(context).rotulo)
            return
        }
        if (cmd.contains("status") || cmd.contains("relatório") || cmd.contains("relatorio") || cmd.contains("como vão as coisas") ||
            cmd.contains("situacao") || cmd.contains("situação") || cmd.contains("como esta") || cmd.contains("como tá") || cmd.contains("como ta") || cmd.contains("resumo")) {
            MascotOverlayService.instance?.announceStatus()
            voiceEngine.speak(ModosTrabalho.resumo(context).take(180))
            MascotOverlayService.instance?.showBubble("📊 Status atualizado")
            return
        }

        // 4.2 PLANO AO VIVO / MISSÕES: fala qual a melhor oferta agora
        if (cmd.contains("plano") || cmd.contains("missoes de hoje") || cmd.contains("tarefas de hoje") ||
            cmd.contains("o que temos") || cmd.contains("melhor oferta") || cmd.contains("pendencias") || cmd.contains("pendências")) {
            val resumo = PlanoMissoes.resumo(context)
            val falas = resumo.lineSequence().take(3).joinToString(". ").take(350)
            voiceEngine.speak("Plano ao vivo. $falas")
            MascotOverlayService.instance?.showBubble("📋 Plano ao vivo")
            return
        }
        if (cmd.contains("missao prioritaria") || cmd.contains("missao agora") || cmd.contains("missao agora") ||
            cmd.contains("proximo passo") || cmd.contains("foco") || cmd.contains("melhor missao")) {
            val passo = PlanoMissoes.passoAtual(context)
            voiceEngine.speak("Melhor retorno agora: $passo")
            MascotOverlayService.instance?.showBubble("🎯 ${passo.take(34)}")
            return
        }

        // 4.1 MODOS DE TRABALHO (gerenciador simples: Livre, Tarefas, Trader, Integral)
        if (cmd.contains("modo livre") || cmd.contains("ativar livre") || cmd == "livre") {
            ModosTrabalho.setModo(context, ModoTrabalho.LIVRE)
            CicloTrabalho.parar(context, "modo livre ativado pelo humano")
            voiceEngine.speak("Modo livre ativado. Mascote visível e observando, sem ações automáticas na tela.")
            MascotOverlayService.instance?.showBubble("🚶 Modo: Livre")
            return
        }
        if ((cmd.contains("modo tarefas") || cmd.contains("ativar tarefas") || cmd.contains("iniciar tarefas") || cmd.contains("trabalhador de tarefas")) && !cmd.contains("status tarefas")) {
            ModosTrabalho.setModo(context, ModoTrabalho.TAREFAS)
            CopilotSettings.tarefasAuto = true
            if (runCatching { CopilotInteractionGuard.podeAgirNaTela(context) }.getOrDefault(false)) {
                try { TarefasAutomaticas.iniciar(context) } catch (_: Exception) {}
            } else {
                voiceEngine.speak("Toques automáticos estão desligados. Libere em Ajustes para o modo tarefas agir na tela.")
                MascotOverlayService.instance?.showBubble("⚠️ Libere toques automáticos em Ajustes")
            }
            voiceEngine.speak("Modo tarefas ativado. Foco em tarefas e recompensas com segurança.")
            MascotOverlayService.instance?.showBubble("🎯 Modo: Tarefas")
            return
        }
        if (cmd.contains("modo trader") || cmd.contains("ativar trader") || cmd.contains("trabalhador trader") || cmd.contains("trabalhador traders")) {
            ModosTrabalho.setModo(context, ModoTrabalho.TRADERS)
            voiceEngine.speak("Modo trader ativado. Foco em mercado e acompanhamento, sem agir sozinho na tela.")
            MascotOverlayService.instance?.showBubble("📈 Modo: Trader")
            return
        }
        if (cmd.contains("modo integral") || cmd.contains("ativar integral") ||
            cmd.contains("modo estudo") || cmd.contains("modo criativo") || cmd.contains("modo social") ||
            cmd.contains("modo saude") || cmd.contains("modo saúde") || cmd.contains("modo vigilancia") || cmd.contains("modo vigilância")
        ) {
            ModosTrabalho.setModo(context, ModoTrabalho.INTEGRAL)
            voiceEngine.speak("Modo integral ativado. Estudo, criativo, social, saúde e vigilância em um único modo.")
            MascotOverlayService.instance?.showBubble("🧠 Modo: Integral")
            return
        }

        // 5.0 ANÁLISE DE MERCADO / OPERAR JUNTOS: abre a corretora e explica como será
        if (cmd.contains("analisar mercado") || cmd.contains("analise de mercado") || cmd.contains("analise o mercado") ||
            cmd.contains("vamos operar") || cmd.contains("operar junto") || cmd.contains("operar juntos") || cmd.contains("operar na tela juntos")) {
            MascotOverlayService.instance?.wakeUpAndRoam()
            if (launchAppByName(context, "corretora")) {
                voiceEngine.speak(
                    "Abrindo a corretora. Vamos operar juntos na tela: você manda comprar, vender, " +
                    "fechar ou analisar — eu monto e você confirma. Aba Mercado do copilot tem cotações e " +
                    "análises reais. Só me diga: analisar, comprar, vender ou fechar."
                )
            } else {
                voiceEngine.speak("Não achei a corretora instalada. Instale o app da sua plataforma de negociação e eu analiso o mercado com você.")
            }
            MascotOverlayService.instance?.showBubble("📈 Vamos operar")
            return
        }

        // 5.4 BIBLIOTECA DE CONHECIMENTO HUMANO E ROBÓTICO
        if (cmd.contains("biblioteca")) {
            voiceEngine.speak("Biblioteca de conhecimento. Me pergunte: o que você sabe sobre saúde, dinheiro, tecnologia, robótica, história, ciência, relacionamentos, produtividade, casa ou filosofia.")
            MascotOverlayService.instance?.showBubble("📚 Temas: " + BibliotecaConhecimento.listarTemas().take(80))
            return
        }
        val prefixosBiblioteca = listOf(
            "o que voce sabe sobre ", "o que sabe sobre ", "explica ", "explique ",
            "definicao de ", "definição de ", "conceito de ", "conta sobre ", "fale sobre "
        )
        val prefixoB = prefixosBiblioteca.firstOrNull { cmd.startsWith(it) }
        if (prefixoB != null) {
            val tema = cmd.removePrefix(prefixoB).trim()
            val resp = BibliotecaConhecimento.buscar(tema)
            if (resp != null) {
                voiceEngine.speak("Sobre $tema. $resp")
                MascotOverlayService.instance?.showBubble("📚 $tema".take(70))
            } else {
                voiceEngine.speak("Ainda não tenho '$tema' na minha biblioteca. Sou bom em: saúde, dinheiro, tecnologia, robótica, história, ciência, relacionamentos, produtividade, casa e filosofia.")
                MascotOverlayService.instance?.showBubble("📚 Hmm… tema novo")
            }
            return
        }

        // 5.6 DICIONÁRIO DE COMANDOS: lista rápida por voz (o "A a Z" do que existe hoje)
        if (cmd.contains("dicionario") || cmd.contains("dicionário") || cmd.contains("lista de comandos") ||
            cmd.contains("quais comandos") || cmd.contains("o que voce entende") || cmd == "comandos") {
            val lista = "Abrir apps, fechar apps, início, recentes, play, pausar, próxima e anterior música, volume máximo, mínimo e mute, DJ ligar e desligar, tarefas, traders, modo integral (estudo+criativo+social+saúde+vigilância), modo livre, status, plano, foco, missão, mercado, analisar mercado, clima, arte, print, biblioteca, parar e ativar modo - posso ativar, analisar e operar com você."
            voiceEngine.speak("Dicionário do mascote. $lista")
            MascotOverlayService.instance?.showBubble("📖 Dicionário de comandos")
            return
        }

        // 5. MERCADO & HUB: fala fila MT5 e status da nuvem (sem consumir a fila)
        if (cmd.contains("mercado") || cmd.contains("fila mt5") || cmd.contains("cotação") || cmd.contains("cotacao") || cmd.contains("nuvem")) {
            MascotOverlayService.instance?.wakeUpAndRoam()
            MascotOverlayService.instance?.announceConnectionStatus()
            MascotOverlayService.instance?.showBubble("📈 Mercado")
            return
        }

        // 5.1 CLIMA / DIA A DIA / BRIEFING (grátis, sem chave): ajuda no ciclo sair/voltar
        if (cmd.contains("clima") || cmd.contains("tempo agora") || cmd.contains("previs") || cmd.contains("vai chover") ||
            cmd.contains("como est") || cmd.contains("como ta o dia") || cmd.contains("como tá o dia") ||
            cmd.contains("sair de casa") || cmd.contains("voltar pra casa") || cmd.contains("briefing do dia") || cmd.contains("rotina do dia")) {
            MascotOverlayService.instance?.showBubble("🌤️ Clima e dia")
            falarBriefingDia(context, comando, voiceEngine)
            return
        }

        // 5.2 ARTE 2D/3D (grátis): gera imagem IA ao vivo via hub/Pollinations
        if (cmd.contains("criar arte") || cmd.contains("gerar arte") || cmd.contains("desenhar") || cmd.contains("criar imagem") || cmd.contains("gerar imagem") || cmd.contains("arte 3d") || cmd.contains("arte 2d")) {
            val prompt = comando.replace(Regex("(?i)copilot|criar arte|gerar arte|desenhar|criar imagem|gerar imagem|arte 3d|arte 2d|por favor|pra mim|para mim"), "").trim().ifBlank { "mascote cyberpunk fofo 3d render colorido animado divertido" }
            MascotOverlayService.instance?.showBubble("🎨 Criando arte...")
            voiceEngine.speak("Gerando arte gratuita agora.")
            gerarArteGratis(context, prompt, voiceEngine)
            return
        }

        // 6. TAREFAS: compatibilidade - ativa/desativa modo trabalhador de tarefas
        if ((cmd.contains("tarefas") || cmd.contains("automático") || cmd.contains("auto tarefas") ||
            cmd.contains("vai trabalhar") || cmd.contains("comeca as tarefas") || cmd.contains("começa as tarefas")) && !cmd.contains("status tarefas")) {
            val novoModo = if (ModosTrabalho.permiteTarefas(context)) ModoTrabalho.LIVRE else ModoTrabalho.TAREFAS
            ModosTrabalho.setModo(context, novoModo)
            if (novoModo == ModoTrabalho.TAREFAS) {
                CopilotSettings.tarefasAuto = true
                if (runCatching { CopilotInteractionGuard.podeAgirNaTela(context) }.getOrDefault(false)) {
                    TarefasAutomaticas.iniciar(context)
                    voiceEngine.speak("Trabalhador de tarefas ativado. Executo tarefas apenas neste modo.")
                    MascotOverlayService.instance?.showBubble("✅ Modo: Tarefas")
                } else {
                    voiceEngine.speak("Toques automáticos estão desligados. Libere em Ajustes para executar tarefas.")
                    MascotOverlayService.instance?.showBubble("⚠️ Libere toques automáticos em Ajustes")
                }
            } else {
                CicloTrabalho.parar(context, "modo livre")
                voiceEngine.speak("Modo livre ativado. Não vou tocar na tela sozinho.")
                MascotOverlayService.instance?.showBubble("✅ Modo: Livre")
            }
            return
        }
        if (cmd.contains("status tarefas") || cmd.contains("tarefas feito") || cmd.contains("relatório tarefas") || cmd.contains("relatorio tarefas")) {
            val w = WatchToEarnEngine.statusDetalhado(context)
            val c = CicloTrabalho.status(context)
            val fala = "Trabalhos: $w. Ciclo: $c"
            voiceEngine.speak(fala.take(350))
            MascotOverlayService.instance?.showBubble("📋 ${WatchToEarnEngine.coletadas()} recomp. hoje")
            ScreenEventLog.registrar("TAREFA", fala.take(120))
            return
        }

        // 7. VARREDURA DE ANUNCIAS / VISÃO DA TELA: manda a nuvem analisar a tela (com screenshot)
        if (cmd.contains("varrer anúncios") || cmd.contains("varrer anuncios") ||
            cmd.contains("fechar anúncios") || cmd.contains("fechar anuncios") ||
            cmd.contains("limpar tela")
        ) {
            voiceEngine.speak("Analisando a tela e fechando os anuncios chatos.")
            onSendToCloud("Analise a tela e feche todos os anuncios chatos com seguranca", true)
            return
        }
        if (cmd.contains("o que você vê") || cmd.contains("o que voce ve") ||
            cmd.contains("ver a tela") || cmd.contains("ver tela") ||
            cmd.contains("analise a tela") || cmd.contains("analisar a tela") ||
            cmd.contains("olha a tela") || cmd.contains("enxergar a tela")
        ) {
            voiceEngine.speak("Estou olhando a sua tela agora.")
            MascotOverlayService.instance?.showBubble("👀 Vendo a tela...")
            onSendToCloud("Descreva o que você vê na tela agora e sugira a próxima ação útil.", true)
            return
        }

        // 8. TRADING (modo único): toda ordem passa por confirmação por voz
        fun parseAtivo(txt: String): String {
            val raw = txt.uppercase(java.util.Locale("pt", "BR"))
            val conhecidos = listOf("XAUUSD","BTCUSD","ETHUSD","EURUSD","GBPUSD","USDJPY","US30","NAS100","US500","WTI","XAGUSD")
            for (a in conhecidos) if (raw.contains(a)) return a
            // tenta pegar token tipo WINZ25 / PETR4 / símbolo após "ativo"
            val mAtivo = Regex("""\bATIVO\s+([A-Z0-9._-]{3,12})\b""").find(raw)?.groupValues?.get(1)
            if (mAtivo != null) return mAtivo
            val token = Regex("""\b([A-Z]{3,6}\d{0,3}(?:USD|USDT|BRL)?)\b""").find(raw)?.groupValues?.get(1)
            return token ?: "XAUUSD"
        }
        fun parseNumero(txt: String, chave: String, padrao: Double): Double {
            val raw = txt.lowercase(java.util.Locale("pt", "BR")).replace(",", ".")
            val m = Regex("""$chave\s*([0-9]+(?:\.[0-9]+)?)""").find(raw)
            return m?.groupValues?.get(1)?.toDoubleOrNull() ?: padrao
        }
        fun parsePontos(txt: String, chaves: List<String>, padrao: Int): Int {
            val raw = txt.lowercase(java.util.Locale("pt", "BR"))
            for (c in chaves) {
                val m = Regex("""$c\s*(\d{1,5})""").find(raw)
                val v = m?.groupValues?.get(1)?.toIntOrNull()
                if (v != null) return v.coerceIn(0, 10000)
            }
            return padrao
        }
        fun loteSeguro(l: Double): Double = when {
            l.isNaN() || l <= 0.0 -> 0.01
            l > 5.0 -> 5.0 // trava de segurança por voz
            else -> kotlin.math.round(l * 100.0) / 100.0
        }

        // Confirmação da ordem preparada por voz (substitui o antigo Modo Ultra).
        if (cmd.contains("confirmar ordem") || cmd.contains("confirma ordem") || cmd.contains("confirmar a ordem")) {
            val pendente = ordemPendente
            ordemPendente = null
            if (pendente == null) {
                voiceEngine.speak("Não há ordem pendente para confirmar.")
                return
            }
            voiceEngine.speak("Ordem confirmada. Enviando agora.")
            MascotOverlayService.instance?.showBubble("✅ ENVIANDO ORDEM")
            onSendToCloud(pendente, false)
            return
        }
        if (cmd.contains("cancelar ordem") || cmd.contains("cancela ordem")) {
            ordemPendente = null
            voiceEngine.speak("Ordem cancelada. Nada foi enviado.")
            MascotOverlayService.instance?.showBubble("✖ Ordem cancelada")
            return
        }

        val pedeFecharTudo = cmd.contains("fechar tudo") || cmd.contains("fechar todas") ||
            cmd.contains("zerar posições") || cmd.contains("zerar posicoes") || cmd.contains("zerar tudo") ||
            cmd.contains("close all") || cmd.contains("encerrar posições") || cmd.contains("encerrar posicoes")
        if (pedeFecharTudo) {
            ordemPendente = "CLOSE_ALL"
            voiceEngine.speak("Preparei fechar todas as posições. Diga confirmar ordem para enviar.")
            MascotOverlayService.instance?.showBubble("🛑 CLOSE_ALL pendente · diga CONFIRMAR ORDEM")
            return
        }

        val ehCompra = cmd.contains("comprar") || cmd.contains("compra") || cmd.contains("abrir compra") || cmd.contains("buy")
        val ehVenda = cmd.contains("vender") || cmd.contains("venda") || cmd.contains("abrir venda") || cmd.contains("sell")
        if (ehCompra || ehVenda) {
            val acao = if (ehCompra) "BUY" else "SELL"
            val ativo = parseAtivo(cmd)
            val lote = loteSeguro(parseNumero(cmd, "lote", 0.01))
            val sl = parsePontos(cmd, listOf("sl", "stop", "stop loss", "perda"), 150)
            val tp = parsePontos(cmd, listOf("tp", "alvo", "take", "take profit", "lucro"), 150)
            val resumo = "$acao $ativo lote $lote SL ${sl}pts TP ${tp}pts"
            ordemPendente = "ABRIR ORDEM $acao ativo $ativo lote $lote slpts $sl tppts $tp"
            voiceEngine.speak("Preparei ${if (ehCompra) "compra" else "venda"} de $ativo, lote $lote. Diga confirmar ordem para enviar.")
            MascotOverlayService.instance?.showBubble("📈 $resumo · diga CONFIRMAR ORDEM")
            return
        }

        // 9. CÉREBRO LOCAL: movimentos e comandos domésticos (offline, sem nuvem)
        val intencao = MascotBrain.detectar(cmd)
        when (intencao) {
            MascotBrain.Intencao.DANCAR -> {
                MascotOverlayService.instance?.dance()
                voiceEngine.speak("Dançando!")
                MascotOverlayService.instance?.showBubble("🕺 Dançando!")
                return
            }
            MascotBrain.Intencao.ACENAR -> {
                MascotOverlayService.instance?.wave()
                voiceEngine.speak("Acenando!")
                MascotOverlayService.instance?.showBubble("👋 Ola!")
                return
            }
            MascotBrain.Intencao.REVERENCIA -> {
                MascotOverlayService.instance?.bow()
                voiceEngine.speak("Reverência.")
                MascotOverlayService.instance?.showBubble("🙇 Sempre a seu serviço.")
                return
            }
            MascotBrain.Intencao.PULAR -> {
                MascotOverlayService.instance?.jump()
                voiceEngine.speak("Pulei!")
                MascotOverlayService.instance?.showBubble("🦘 Hop!")
                return
            }
            else -> {
                if (MascotBrain.executar(context, cmd, intencao, voiceEngine)) return
            }
        }

        // 9. Sem intenção local: acorda e envia para o Cérebro MCP na nuvem
        MascotOverlayService.instance?.wakeUpAndRoam()
        // ESTAGIO 2 (fallback semantico universal): qualquer frase livre do A ao Z vira acao real;
        // nunca responde 'nao sei fazer' por falta de palavra-chave. Honesto: nao inventa, nao faz ordem real.
        try {
            // runBlocking fora da main thread: a interpretação faz I/O de rede.
            Thread {
                try {
                    kotlinx.coroutines.runBlocking {
                        com.seuprojeto.copilot.automation.engine.UniversalVoiceIntentBridge.interpretarEExecutarFalaLivre(
                            context = context,
                            falaOriginal = comando,
                            falarResposta = { resposta -> try { voiceEngine.speak(resposta) } catch (_: Exception) {} }
                        )
                    }
                } catch (_: Exception) {
                    onSendToCloud(cmd, false) // fallback direto sem hub
                }
            }.start()
        } catch (_: Exception) {
            onSendToCloud(cmd, false) // fallback direto sem hub
        }
    }

    /**
     * Abre um app INSTALADO no celular — nunca o navegador.
     * 1) mapa de aliases conhecidos (ex.: "mt5")
     * 2) busca universal entre os apps instalados pelo nome ou pacote
     */
    private fun launchAppByName(context: Context, name: String): Boolean {
        val pkg = resolverPacote(context, name) ?: return false
        return lancarPacote(context, pkg)
    }

    /** Resolve um nome de voz para o pacote instalado (aliases + fuzzy search). */
    private fun resolverPacote(context: Context, name: String): String? {
        val query = normalizar(name)

        // 0) Corretora / plataforma de negociação em geral: abre QUALQUER app
        //    de trading instalado no aparelho, sem nome de marca fixo.
        val pedidoCorretora = listOf(
            "corretora", "bolsa", "trade", "trader", "trading", "forex",
            "metatrader", "mt5", "mt 5", "metatrader 5", "mt 4", "mt4", "mercado financeiro"
        ).any { query.contains(it) }
        if (pedidoCorretora) {
            val detectadas = BrokerAppsDetector.detectar(context)
            if (detectadas.isNotEmpty()) return detectadas.first().pacote
        }

        // 1) Aliases conhecidos (nome de voz -> pacote). Só usados se INSTALADOS.
        val aliases = mapOf(
            "youtube" to "com.google.android.youtube",
            "yt" to "com.google.android.youtube",
            "whatsapp" to "com.whatsapp",
            "zap" to "com.whatsapp",
            "instagram" to "com.instagram.android",
            "insta" to "com.instagram.android",
            "tiktok" to "com.zhiliaoapp.musically",
            "tik tok" to "com.zhiliaoapp.musically",
            "telegram" to "org.telegram.messenger",
            "chrome" to "com.android.chrome",
            "navegador" to "com.android.chrome",
            "spotify" to "com.spotify.music",
            "gmail" to "com.google.android.gm",
            "email" to "com.google.android.gm",
            "mapas" to "com.google.android.apps.maps",
            "maps" to "com.google.android.apps.maps",
            "facebook" to "com.facebook.katana",
            "twitter" to "com.twitter.android",
            "x" to "com.twitter.android",
            "netflix" to "com.netflix.mediaclient",
            "uber" to "com.ubercab",
            "shopee" to "com.shopee.br",
            "mercado livre" to "com.mercadolibre",
            "mercadolivre" to "com.mercadolibre",
            "nubank" to "com.nu.production",
            "banco do brasil" to "com.bb.android",
            "itau" to "com.itau.card",
            "bradesco" to "com.bradesco",
            "caixa" to "com.caixa.gov.caixa",
            "santander" to "com.santander.app"
        )
        val pkgAlias = aliases.entries.firstOrNull { (k, _) -> query.contains(k) }?.value
        if (pkgAlias != null && lancarPacote(context, pkgAlias)) return pkgAlias

        // 2) Busca universal nos apps instalados (launcher): nome ou pacote contém a consulta
        try {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = pm.queryIntentActivities(intent, 0)
            data class Match(val pkg: String, val placar: Int)
            val matches = mutableListOf<Match>()
            for (ri in apps) {
                val pkg = ri.activityInfo.packageName
                val label = normalizar(ri.loadLabel(pm)?.toString() ?: "")
                if (label.isEmpty()) continue
                val idxLabel = label.indexOf(query)
                val idxPkg = normalizar(pkg).indexOf(query.replace(" ", ""))
                var placar = -1
                if (label == query) placar = 100
                else if (label.startsWith(query)) placar = 90
                else if (idxLabel >= 0) placar = 70 - idxLabel
                else if (idxPkg >= 0) placar = 50 - idxPkg
                if (placar >= 0) matches.add(Match(pkg, placar))
            }
            return matches.sortedByDescending { it.placar }.firstOrNull()?.pkg
        } catch (_: Exception) {
            return null
        }
    }

    /** Remove acentos e pontuacao para busca tolerante ("Zapzap", "Instágram"). */
    private fun normalizar(texto: String): String {
        val semAcentos = java.text.Normalizer.normalize(texto.lowercase(java.util.Locale("pt", "BR")), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
        return semAcentos.replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
    }

    private fun lancarPacote(context: Context, pkg: String): Boolean {
        return try {
            val launch = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun falarBriefingDia(context: Context, comando: String, voiceEngine: SmartAudioCopilotEngine) {
        Thread {
            try {
                val cidade = extrairCidadeBriefing(comando)
                val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=" + java.net.URLEncoder.encode(cidade, "UTF-8") + "&count=1&language=pt&format=json"
                val client = sharedClient
                fun get(url: String): String = client.newCall(okhttp3.Request.Builder().url(url).build()).execute().use { it.body?.string().orEmpty() }
                val geo = org.json.JSONObject(get(geoUrl))
                val results = geo.optJSONArray("results")
                if (results == null || results.length() == 0) {
                    voiceEngine.speak("Não encontrei a cidade $cidade. Diga por exemplo: clima em São Paulo.")
                    return@Thread
                }
                val r = results.getJSONObject(0)
                val nome = r.optString("name", cidade)
                val lat = r.optDouble("latitude")
                val lon = r.optDouble("longitude")
                val wxUrl = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,apparent_temperature,precipitation,weather_code,wind_speed_10m&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto"
                val wx = org.json.JSONObject(get(wxUrl))
                val cur = wx.optJSONObject("current")
                val daily = wx.optJSONObject("daily")
                val temp = cur?.optDouble("temperature_2m") ?: Double.NaN
                val sens = cur?.optDouble("apparent_temperature") ?: Double.NaN
                val chuva = cur?.optDouble("precipitation") ?: 0.0
                val vento = cur?.optDouble("wind_speed_10m") ?: 0.0
                val code = cur?.optInt("weather_code") ?: -1
                val probArr = daily?.optJSONArray("precipitation_probability_max")
                val prob = if (probArr != null && probArr.length() > 0) probArr.optInt(0) else -1
                val cond = when (code) {
                    0 -> "céu limpo"; 1,2 -> "parcialmente nublado"; 3 -> "nublado"
                    45,48 -> "névoa"; 51,53,55,56,57 -> "garoa"; 61,63,65,66,67 -> "chuva"
                    71,73,75,77 -> "neve"; 80,81,82 -> "pancadas de chuva"; 95,96,99 -> "tempestade"
                    else -> "condição variável"
                }
                val agora = java.text.SimpleDateFormat("HH:mm 'de' dd/MM", java.util.Locale("pt", "BR")).format(java.util.Date())
                val partes = mutableListOf<String>()
                partes.add("Agora em $nome são $agora, $cond.")
                if (!temp.isNaN()) partes.add("Temperatura ${"%.0f".format(temp)} graus, sensação ${"%.0f".format(sens)}.")
                if (prob >= 0) partes.add("Chance de chuva hoje ${prob} por cento.")
                if (chuva > 0.0) partes.add("Precipitação agora ${"%.1f".format(chuva)} milímetros.")
                if (vento >= 25.0) partes.add("Vento forte de ${"%.0f".format(vento)} km por hora.")
                partes.add(if (prob >= 50 || chuva > 0.0) "Para sair de casa, leve guarda-chuva ou capa." else "Bom momento para suas atividades, fique atento ao horário de volta.")
                val fala = partes.joinToString(" ")
                voiceEngine.speak(fala.take(420))
                MascotOverlayService.instance?.showBubble("${"%.0f".format(temp)}°C · $cond")
                ScreenEventLog.registrar("CLIMA", "$nome $cond ${"%.0f".format(if (temp.isNaN()) 0.0 else temp)}°C")
            } catch (_: Exception) {
                voiceEngine.speak("Não consegui consultar o clima agora. Verifique a conexão e tente dizer o nome da cidade.")
            }
        }.start()
    }

    private fun extrairCidadeBriefing(comando: String): String {
        val c = comando.replace(Regex("(?i).*\\b(em|de|para|no|na)\\b"), " ").trim()
        val limpa = c.replace(Regex("(?i)clima|tempo|previs[aã]o|agora|hoje|como est[aá]|como t[aá] o dia|vai chover|sair de casa|voltar pra casa|briefing do dia|rotina do dia|copilot"), "").trim()
        return if (limpa.length >= 3) limpa.take(40) else "São Paulo"
    }

    private fun gerarArteGratis(context: Context, prompt: String, voiceEngine: SmartAudioCopilotEngine) {
        Thread {
            try {
                val base = DynamicEndpointManager.getUrl(context).trimEnd('/')
                val url = "$base/media/imagem-gratis?prompt=" + java.net.URLEncoder.encode(prompt, "UTF-8") + "&largura=768&altura=768&modelo=flux"
                val client = sharedClient
                val body = client.newCall(okhttp3.Request.Builder().url(url).addHeader("x-token", DynamicEndpointManager.getToken(context)).build()).execute().use { it.body?.string().orEmpty() }
                val json = org.json.JSONObject(body)
                val imgUrl = json.optString("url", "")
                if (imgUrl.isNotBlank()) {
                    MascotOverlayService.instance?.showBubble("🎨 Arte pronta")
                    voiceEngine.speak("Arte criada. Posso gerar variações se você pedir.")
                    ScreenEventLog.registrar("ARTE", "Imagem gerada: ${prompt.take(60)}")
                    LivingMemory.registrar(context, "ARTE", "Arte gerada (grátis): ${prompt.take(80)}")
                    // abre no navegador para visualização/render ao vivo sem depender de libs extras
                    try {
                        val i = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(imgUrl))
                        i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(i)
                    } catch (_: Exception) {}
                } else {
                    // fallback direto sem hub
                    val direct = "https://image.pollinations.ai/prompt/" + java.net.URLEncoder.encode(prompt, "UTF-8") + "?width=768&height=768&model=flux&nologo=true"
                    try {
                        val i = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(direct))
                        i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(i)
                        voiceEngine.speak("Arte criada pelo gerador gratuito.")
                    } catch (_: Exception) {
                        voiceEngine.speak("Gerei o link da arte, mas não consegui abrir agora.")
                    }
                }
            } catch (_: Exception) {
                try {
                    val direct = "https://image.pollinations.ai/prompt/" + java.net.URLEncoder.encode(prompt, "UTF-8") + "?width=768&height=768&model=flux&nologo=true"
                    val i = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(direct))
                    i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(i)
                    voiceEngine.speak("Arte criada pelo gerador gratuito.")
                } catch (_: Exception) {
                    voiceEngine.speak("Não consegui gerar a arte agora.")
                }
            }
        }.start()
    }

}