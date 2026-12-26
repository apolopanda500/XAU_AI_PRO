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

import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.math.abs

/**
 * FECHADOR DE ANÚNCIOS CHATOS ("sweeper").
 *
 * Regras de segurança (nunca quebrar):
 *  1. Só age quando a tela É de anúncio (pacote/classe/título com assinatura de ad SDK).
 *  2. Nunca toca em CTA de anunciante (Instalar/Abrir/Continuar/Free/Claim/...).
 *  3. Prefere o X nos cantos e pequeno; ignora "Fechar app" e botões grandes.
 *  4. Se o mesmo ponto falhar 2x, fica bloqueado por 120 s (X mentiroso).
 *  5. Apps pessoais (WhatsApp, YouTube, banco...) nunca entram.
 */
object AdSweeper {

    /** Recicla nós nativos em APIs antigas (<33) para evitar vazamento nos BFS de tela. */
    private fun reciclarSeguro(node: AccessibilityNodeInfo?) {
        if (node == null || Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
        @Suppress("DEPRECATION")
        runCatching { node.recycle() }
    }

    /** Drena a fila de BFS reciclando o que sobrou (nunca o root, que é do serviço). */
    private fun esvaziar(fila: ArrayDeque<AccessibilityNodeInfo>, root: AccessibilityNodeInfo?) {
        while (fila.isNotEmpty()) {
            val n = fila.removeFirst()
            if (n !== root) reciclarSeguro(n)
        }
    }

    private val MARCAS_DE_AD = listOf(
        "unityads", "vungle", "applovin", "pangle", "adcolony", "ironsource",
        "chartboost", "inmobi", "startapp", "mintegral", "mopub", "fyber",
        "tapjoy", "supersonic", "admost", "openadsdk", "adsdk", "adactivity",
        "interstitial", "rewarded", "admob", "ads."
    )

    private val ROTULOS_FECHAR = listOf(
        "fechar anúncio", "fechar anuncio", "fechar", "close ad", "close",
        "pular anúncio", "pular anuncio", "pular", "skip", "no thanks", "não, obrigado",
        "nao, obrigado", "agora não", "agora nao", "depois", "✕", "×", "✖"
    )

    private val ROTULOS_ARMADILHA = listOf(
        "instalar", "install", "abrir", "open", "continuar", "continue", "free",
        "grátis", "gratis", "claim", "get", "reward", "resgatar", "baixar",
        "download", "jogar", "play", "google play", "saiba mais", "learn more",
        "visitar", "visit", "comprar", "buy", "assinar", "subscribe", "depositar"
    )

    private val PESSOAIS = listOf(
        "com.whatsapp", "org.telegram", "com.instagram.android", "com.facebook",
        "com.google.android.youtube", "app.morphe.android.youtube", "com.netflix",
        "com.spotify.music", "com.android.chrome", "com.google.android.apps.photos",
        "com.termux", "com.anydesk.anydeskandroid"
    )

    /** Chave "rotulo|x|y" -> instante em que falhou. */
    private val falhas = HashMap<String, Long>()
    private var ultimoToqueMs = 0L

    // ---- Espera obrigatória: o X do anúncio costuma só aparecer depois ----
    private var chaveAnuncio = ""
    private var inicioAnuncioMs = 0L
    private var deteccaoNova = false
    private var esperaExtraMs = 0L
    private var formatoAtual = Anuncios.Formato.DESCONHECIDO
    private var segundosAtual = 0

    /** Formato/tempo do anúncio que está na tela agora (para o painel). */
    fun formatoEmCena(): String = if (chaveAnuncio.isEmpty()) "" else formatoAtual.rotulo +
        if (segundosAtual > 0) " · ${segundosAtual}s" else ""

    fun reset() {
        falhas.clear()
        ultimoToqueMs = 0L
        resetarEspera()
    }

    /** Zera a contagem (quando fecha ou quando o anúncio sai da tela). */
    fun resetarEspera() {
        chaveAnuncio = ""
        inicioAnuncioMs = 0L
        deteccaoNova = false
        esperaExtraMs = 0L
        formatoAtual = Anuncios.Formato.DESCONHECIDO
        segundosAtual = 0
    }

    /** Segundos restantes até poder tentar fechar (0 = já pode). */
    fun segundosRestantes(): Int {
        if (chaveAnuncio.isEmpty()) return 0
        val espera = maxOf(CopilotSettings.segundosEsperaAnuncio * 1000L, esperaExtraMs)
        val falta = (inicioAnuncioMs + espera) - System.currentTimeMillis()
        return (falta / 1000L).toInt().coerceAtLeast(0)
    }

    /** Enquanto verdadeiro, o serviço continua rechecando a tela sozinho. */
    fun emEspera(): Boolean {
        if (chaveAnuncio.isEmpty()) return false
        val limite = maxOf(CopilotSettings.segundosEsperaAnuncio * 1000L, esperaExtraMs) + 15_000L
        return System.currentTimeMillis() - inicioAnuncioMs < limite
    }

    /** Primeira vez que este anúncio foi detectado (para logar uma única vez). */
    fun consumirDeteccaoNova(): Boolean {
        val v = deteccaoNova
        deteccaoNova = false
        return v
    }

    fun ehContextoDeAnuncio(pkg: String?, cls: String?, titulo: CharSequence? = null): Boolean {
        val alvo = listOf(pkg.orEmpty(), cls.orEmpty(), titulo?.toString().orEmpty())
            .joinToString(" ").lowercase()
        return MARCAS_DE_AD.any { alvo.contains(it) }
    }

    fun ehAppPessoal(pkg: String?): Boolean {
        val p = pkg.orEmpty()
        return PESSOAIS.any { p.startsWith(it) }
    }

    /** Detecta ids/textos típicos de anúncio na própria árvore da tela. */
    private fun anuncioNaArvore(root: AccessibilityNodeInfo): Boolean {
        val fila = ArrayDeque<AccessibilityNodeInfo>()
        fila.add(root)
        var visitados = 0
        while (fila.isNotEmpty() && visitados < 250) {
            val n = fila.removeFirst()
            visitados++
            try {
                val viewId = n.viewIdResourceName?.lowercase().orEmpty()
                if (viewId.contains("ad_container") || viewId.contains("adview") ||
                    viewId.contains("ad_frame") || viewId.contains("interstitial") ||
                    viewId.contains("rewarded_ad") || viewId.contains("native_ad")
                ) {
                    esvaziar(fila, root)
                    return true
                }
                val txt = (n.text?.toString().orEmpty() + " " + n.contentDescription?.toString().orEmpty()).lowercase()
                if (txt.contains("patrocinado") || txt.contains("publicidade") ||
                    txt.contains("anúncio") || txt.contains("anuncio") ||
                    txt.contains("advertisement") || txt.contains("skip in") ||
                    // Interstitiais de oferta/cassino que fingem ser recompensa:
                    txt.contains("jogo responsável") || txt.contains("jogo responsavel") ||
                    txt.contains("cadastre-se agora") || txt.contains("cadastre se agora") ||
                    txt.contains("bônus grátis") || txt.contains("bonus gratis") ||
                    txt.contains("baixe agora") || txt.contains("baixar agora")
                ) {
                    esvaziar(fila, root)
                    return true
                }
                for (i in 0 until n.childCount) n.getChild(i)?.let { fila.add(it) }
            } finally {
                if (n !== root) reciclarSeguro(n)
            }
        }
        return false
    }

    /** Marcadores de janela de INFORMAÇÃO (recompensa disponível, missão concluída, avisos). */
    private val MARCADORES_INFO = listOf(
        "informação", "informacao", "info", "detalhes", "saiba mais",
        "parabéns", "parabens", "completou", "concluída", "concluida", "finalizada",
        "recebeu", "recompensa dispon", "recompensa recebida", "coleta", "coletado",
        "resgate", "resgatado", "aviso", "notice", "dica:", "missão concluída",
        "missao concluida", "meta atingida", "bônus liberado", "bonus liberado"
    )

    /** Última tentativa de toque no X (para julgar sucesso/armadilha na próxima checagem). */
    private var ultimaTentativaPkg: String? = null
    private var ultimaTentativaX = 0
    private var ultimaTentativaY = 0
    private var ultimaTentativaMs = 0L

    private fun prefsAd(ctx: android.content.Context) =
        ctx.getSharedPreferences("copilot_ad_learn", android.content.Context.MODE_PRIVATE)

    /** Verdadeiro se a tela tem sinais de janela de informação/popup de recompensa. */
    private fun ehJanelaDeInfo(root: AccessibilityNodeInfo): Boolean {
        val fila = ArrayDeque<AccessibilityNodeInfo>()
        fila.add(root)
        var visitados = 0
        var achados = 0
        while (fila.isNotEmpty() && visitados < 250) {
            val n = fila.removeFirst()
            visitados++
            try {
                for (i in 0 until n.childCount) n.getChild(i)?.let { fila.add(it) }
                val txt = (n.text?.toString().orEmpty() + " " + n.contentDescription?.toString().orEmpty()).lowercase()
                if (MARCADORES_INFO.any { txt.contains(it) }) achados++
            } finally {
                if (n !== root) reciclarSeguro(n)
            }
        }
        return achados >= 1
    }

    private fun coordAprendida(ctx: android.content.Context, pkg: String?): Pair<Int, Int>? {
        val raw = prefsAd(ctx).getString("aprendido:${pkg.orEmpty()}", null) ?: return null
        val parts = raw.split(",")
        val x = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val y = parts.getOrNull(1)?.toIntOrNull() ?: return null
        return x to y
    }

    /** Chamado na próxima checagem: julga a tentativa anterior (sucesso ou X-armadilha). */
    private fun julgarTentativaAnterior(ctx: android.content.Context?, aindaTemPopup: Boolean) {
        val agora = System.currentTimeMillis()
        val pkg = ultimaTentativaPkg ?: return
        if (agora - ultimaTentativaMs < 4_000L) return // ainda cedo para julgar
        if (ctx == null) { ultimaTentativaPkg = null; return }
        val key = "armadilha:$pkg|x|$ultimaTentativaX|$ultimaTentativaY"
        if (aindaTemPopup) {
            // Tela não mudou após o toque → X-armadilha. Memoriza para sempre (2+ = bloqueado).
            val n = prefsAd(ctx).getInt(key, 0) + 1
            prefsAd(ctx).edit().putInt(key, n).apply()
            registrarFalha("x", ultimaTentativaX, ultimaTentativaY)
        } else {
            // Popup sumiu → X verdadeiro: aprende a posição para este app.
            prefsAd(ctx).edit().putString("aprendido:$pkg", "$ultimaTentativaX,$ultimaTentativaY").apply()
        }
        ultimaTentativaPkg = null
    }

    /** chave = "rotulo|x|y" — mesma estrutura gravada como "armadilha:<pkg>|<chave>". */
    private fun bloqueado(chave: String, ctx: android.content.Context? = null, pkg: String? = null): Boolean {
        val agora = System.currentTimeMillis()
        val quando = falhas[chave]
        if (quando != null) {
            if (agora - quando < 120_000L) return true
            falhas.remove(chave)
        }
        if (ctx != null && pkg != null) {
            if (prefsAd(ctx).getInt("armadilha:$pkg|$chave", 0) >= 2) return true
        }
        return false
    }

    private fun ehArmadilha(texto: String): Boolean {
        val t = texto.lowercase()
        return ROTULOS_ARMADILHA.any { t == it || t.startsWith(it) }
    }

    private fun ehFechar(texto: String): Boolean {
        val t = texto.lowercase().trim()
        return ROTULOS_FECHAR.any { t == it || t.startsWith(it) }
    }

    /**
     * Procura e toca um botão de fechar SEGURO.
     * @return rótulo do botão tocado, ou null se nada foi feito.
     */
    fun tentarFechar(
        root: AccessibilityNodeInfo?,
        pkg: String?,
        cls: String?,
        titulo: CharSequence?,
        larguraTela: Int,
        alturaTela: Int,
        ctx: android.content.Context? = null,
        tap: (Float, Float) -> Unit
    ): String? {
        if (!CopilotSettings.fecharAnuncios) return null
        if (root == null) return null
        if (CopilotCoreState.isSystemPaused) return null
        if (ctx != null && com.seuprojeto.copilot.automation.engine.CopilotMasterStopController
                .foiParadoManualmente(ctx.applicationContext)
        ) return null
        // Escudo total: nunca atua em apps pessoais nem em bancos/financeiros/ajustes.
        if (ehAppPessoal(pkg) || ehAmbienteSensivel(pkg)) {
            resetarEspera()
            return null
        }
        val contextoDeAd = ehContextoDeAnuncio(pkg, cls, titulo) || anuncioNaArvore(root)
        // Janela de informação/recompensa (não-ad) também é fechável — com as mesmas travas.
        val contextoInfo = !contextoDeAd && ctx != null && ehJanelaDeInfo(root)
        // Julga a tentativa anterior (sucesso → aprende o X; armadilha → memoriza e nunca repete)
        julgarTentativaAnterior(ctx, contextoDeAd || contextoInfo)
        if (!contextoDeAd && !contextoInfo) {
            resetarEspera()
            return null
        }

        // Detecção e tentativa imediata (automática), sem espera manual.
        val agora = System.currentTimeMillis()
        val chave = "${pkg.orEmpty()}|${cls.orEmpty()}"
        if (contextoDeAd && chave != chaveAnuncio) {
            chaveAnuncio = chave
            inicioAnuncioMs = agora
            deteccaoNova = true
            formatoAtual = Anuncios.classificar(root, pkg, cls)
            segundosAtual = Anuncios.segundosDeEspera(root)
            esperaExtraMs = 0L
            if (ctx != null) Anuncios.registrar(ctx, formatoAtual, segundosAtual, pkg)
        }

        // economia: no máximo um toque a cada 1,2 s
        if (agora - ultimoToqueMs < 1_200L) return null

        data class Candidato(val texto: String, val rect: Rect, val nota: Int)

        val candidatos = ArrayList<Candidato>()
        val fila = ArrayDeque<AccessibilityNodeInfo>()
        fila.add(root)
        var visitados = 0
        while (fila.isNotEmpty() && visitados < 400) {
            val n = fila.removeFirst()
            visitados++
            try {
                for (i in 0 until n.childCount) n.getChild(i)?.let { fila.add(it) }
                val txt = n.text?.toString()?.trim().orEmpty()
                val desc = n.contentDescription?.toString()?.trim().orEmpty()
                val rotulo = txt.ifEmpty { desc }
                if (rotulo.isEmpty() || ehArmadilha(rotulo)) continue
                if (!ehFechar(rotulo) && rotulo.length > 2) continue
                if (!ehFechar(rotulo) && !(rotulo == "x" || rotulo == "✕" || rotulo == "×" || rotulo == "✖" || rotulo == "⨉" || rotulo == "╳")) continue
                if (!n.isClickable && n.parent?.isClickable != true) continue

                val r = Rect()
                n.getBoundsInScreen(r)
                if (r.width() <= 0 || r.height() <= 0) continue
                if (r.width() > larguraTela * 0.22f || r.height() > alturaTela * 0.22f) continue

                val chave = "${rotulo.lowercase()}|${r.centerX()}|${r.centerY()}"
                if (bloqueado(chave, ctx, pkg)) continue

            // nota: canto + pequeno + no topo = melhor
            val centroX = r.centerX()
            val centroY = r.centerY()
            val canto = (abs(centroX - larguraTela / 2f) / (larguraTela / 2f)) +
                (abs(centroY - alturaTela / 2f) / (alturaTela / 2f))
            var nota = (canto * 10).toInt() + if (rotulo.lowercase().contains("fechar")) 6 else 0
            // X já aprendido para este app: confiança total
            val aprendida = if (ctx != null) coordAprendida(ctx, pkg) else null
            if (aprendida != null) {
                val d = Math.hypot((centroX - aprendida.first).toDouble(), (centroY - aprendida.second).toDouble())
                if (d < 80.0) nota += 40
            }
                candidatos.add(Candidato(rotulo, r, nota))
            } finally {
                if (n !== root) reciclarSeguro(n)
            }
        }

        val melhor = candidatos.maxByOrNull { it.nota } ?: return null
        ultimoToqueMs = agora
        // Memoriza a tentativa para julgar depois (sucesso → aprende; sem mudança → armadilha)
        ultimaTentativaPkg = pkg
        ultimaTentativaX = melhor.rect.centerX()
        ultimaTentativaY = melhor.rect.centerY()
        ultimaTentativaMs = agora
        tap(melhor.rect.centerX().toFloat(), melhor.rect.centerY().toFloat())
        return melhor.texto
    }

    // Escudo financeiro (importado do mascote-copilot): nunca age em ambientes sensiveis.
    private val SENSIVEIS = listOf(
        "com.android.settings", "com.google.android.apps.walletnfcrel",
        "com.nu.production", "com.itau", "com.bradesco", "com.santander",
        "com.bb.android", "com.caixa", "com.mercadopago", "com.picpay"
    )
    fun ehAmbienteSensivel(pkg: String?): Boolean =
        SENSIVEIS.any { pkg.orEmpty().startsWith(it) }

    /** Chamado quando a tela NÃO mudou depois do toque: X mentiroso. */
    fun registrarFalha(rotulo: String, x: Int, y: Int) {
        if (falhas.size > 120) falhas.clear()
        falhas["${rotulo.lowercase()}|$x|$y"] = System.currentTimeMillis()
    }

    fun limparFalhas() = falhas.clear()
}
