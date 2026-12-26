/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Inteligência de anúncios — 10/10)
 * ============================================================================
 */

package com.seuprojeto.copilot

import android.content.Context
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import com.seuprojeto.copilot.data.memory.SafeReadingGuard
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

object Anuncios {

    enum class Formato(val rotulo: String) {
        VIDEO_RECOMPENSADO("vídeo recompensado"),
        INTERSTICIAL("tela cheia (intersticial)"),
        NATIVO("nativo no feed"),
        BANNER("banner"),
        JOGAVEL("anúncio jogável"),
        PESQUISA("pesquisa/anúncio de loja"),
        DESCONHECIDO("formato não identificado")
    }

    private const val PREFS = "copilot_anuncios"

    private val PISTAS_JOGAVEL = listOf("jogar", "play", "jogo", "mini game", "minigame", "toque para jogar")
    private val PISTAS_PESQUISA = listOf("responda", "pesquisa", "survey", "avaliação", "quantas")
    private val PISTAS_VIDEO = listOf("seja recompensado", "recompensado após", "assista", "watch", "rewarded", "vídeo")
    private val PISTAS_INTERSTICIAL = listOf("pular", "skip", "fechar", "anúncio", "anuncio", "advertisement", "publicidade")
    private val PISTAS_NATIVO = listOf("patrocinado", "publicidade", "sponsored", "ad")
    private val PISTAS_LOJA = listOf("instalar", "install", "abrir app", "google play", "app store", "baixar", "download")

    val ARMADILHAS = listOf(
        "instalar", "install", "baixar", "download", "abrir", "open", "continuar", "continue",
        "saiba mais", "learn more", "visitar", "visit", "comprar", "buy", "assinar", "subscribe",
        "jogar", "play", "grátis", "free", "resgatar", "claim", "get", "ganhar", "receber",
        "toque para", "tap to", "deslize", "swipe", "girar", "roleta", "sorteio"
    )

    private val CONTAGEM_RE = Regex("""(\d{1,3})\s*(s\b|seg\b|segundos?\b)""", RegexOption.IGNORE_CASE)

    private fun reciclar(node: AccessibilityNodeInfo?, root: AccessibilityNodeInfo) {
        if (node != null && node !== root && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            @Suppress("DEPRECATION")
            runCatching { node.recycle() }
        }
    }

    // ------------------------------------------------------------------
    // LEITURA SEGURA DA TELA (COM RECICLAGEM BFS)
    // ------------------------------------------------------------------
    private fun textos(root: AccessibilityNodeInfo, limite: Int = 160): List<String> {
        val out = ArrayList<String>(limite)
        val fila = ArrayDeque<AccessibilityNodeInfo>()
        fila.add(root)
        var v = 0
        while (fila.isNotEmpty() && v < 400) {
            val n = fila.removeFirst()
            v++
            if (out.size < limite) {
                val t = n.text?.toString()?.trim().orEmpty()
                val d = n.contentDescription?.toString()?.trim().orEmpty()
                if (t.isNotEmpty()) out.add(t)
                if (d.isNotEmpty() && out.size < limite) out.add(d)
            }
            for (i in 0 until n.childCount) {
                runCatching { n.getChild(i) }.getOrNull()?.let { fila.add(it) }
            }
            reciclar(n, root)
        }
        return out
    }

    /** Segundos de contagem que o anúncio impõe (o maior número com "s"). */
    fun segundosDeEspera(root: AccessibilityNodeInfo?): Int {
        if (root == null) return 0
        var maior = 0
        textos(root).forEach { texto ->
            CONTAGEM_RE.findAll(texto.lowercase(Locale.ROOT)).forEach { m ->
                val n = m.groupValues[1].toIntOrNull() ?: 0
                if (n in 1..90 && n > maior) maior = n
            }
        }
        return maior
    }

    fun classificar(root: AccessibilityNodeInfo?, pkg: String?, cls: String?): Formato {
        val alvo = listOf(pkg.orEmpty(), cls.orEmpty()).joinToString(" ").lowercase(Locale.ROOT)
        val juntos = if (root != null) textos(root).joinToString(" ").lowercase(Locale.ROOT) else alvo
        val tudo = "$alvo $juntos"
        if (PISTAS_JOGAVEL.any { tudo.contains(it) } && contemContagem(juntos)) return Formato.JOGAVEL
        if (PISTAS_PESQUISA.any { tudo.contains(it) }) return Formato.PESQUISA
        if (PISTAS_LOJA.any { tudo.contains(it) } && contemContagem(juntos)) return Formato.PESQUISA
        if (PISTAS_VIDEO.any { juntos.contains(it) }) return Formato.VIDEO_RECOMPENSADO
        if (contemContagem(juntos) && PISTAS_INTERSTICIAL.any { tudo.contains(it) }) return Formato.INTERSTICIAL
        if (PISTAS_NATIVO.any { tudo.contains(it) }) return Formato.NATIVO
        if (alvo.contains("ad") || alvo.contains("reward")) return Formato.INTERSTICIAL
        return Formato.DESCONHECIDO
    }

    private fun contemContagem(texto: String) = CONTAGEM_RE.containsMatchIn(texto)

    /** Armadilhas presentes na tela agora (para nunca tocar nelas). */
    fun armadilhasNaTela(root: AccessibilityNodeInfo?): List<String> {
        if (root == null) return emptyList()
        val juntos = textos(root).joinToString(" ").lowercase(Locale.ROOT)
        return ARMADILHAS.filter { juntos.contains(it) }
    }

    // ------------------------------------------------------------------
    // CATÁLOGO APRENDIDO (persistente)
    // ------------------------------------------------------------------
    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun registrar(ctx: Context, formato: Formato, segundos: Int, pkg: String?) {
        val appCtx = ctx.applicationContext
        val pref = p(appCtx)
        val cat = SafeReadingGuard.parseJsonSeguro(pref.getString("catalogo", "{}").orEmpty()) ?: JSONObject()
        val chave = formato.name
        val item = cat.optJSONObject(chave) ?: JSONObject()
        item.put("vezes", item.optInt("vezes", 0) + 1)
        if (segundos > 0) {
            val lista = item.optJSONArray("segundos") ?: JSONArray()
            if (lista.length() < 40) lista.put(segundos)
            item.put("segundos", lista)
            val maior = item.optInt("maior_espera", 0)
            if (segundos > maior) item.put("maior_espera", segundos)
        }
        item.put("ultimo_pacote", pkg.orEmpty())
        item.put("ultimo_em", System.currentTimeMillis())
        cat.put(chave, item)
        pref.edit().putString("catalogo", cat.toString()).apply()

        ScreenEventLog.registrar(
            "ADS",
            "${formato.rotulo} · ${if (segundos > 0) "${segundos}s" else "sem contagem"}"
        )
        LivingMemory.registrar(
            appCtx, "ANÚNCIO",
            "Formato aprendido: ${formato.rotulo}${if (segundos > 0) " (${segundos}s)" else ""}."
        )
    }

    @Synchronized
    fun registrarArmadilha(ctx: Context, rotulo: String) {
        val pref = p(ctx)
        val mapa = SafeReadingGuard.parseJsonSeguro(pref.getString("armadilhas", "{}").orEmpty()) ?: JSONObject()
        val key = rotulo.lowercase(Locale.ROOT).take(30)
        mapa.put(key, mapa.optInt(key, 0) + 1)
        pref.edit().putString("armadilhas", mapa.toString()).apply()
    }

    fun resumo(ctx: Context): String {
        val pref = p(ctx)
        val cat = SafeReadingGuard.parseJsonSeguro(pref.getString("catalogo", "{}").orEmpty()) ?: JSONObject()
        if (cat.length() == 0) return "Nenhum anúncio estudado ainda."
        val linhas = ArrayList<String>()
        cat.keys().forEach { chave ->
            val item = cat.optJSONObject(chave) ?: return@forEach
            val formato = runCatching { Formato.valueOf(chave).rotulo }.getOrDefault(chave.lowercase(Locale.ROOT))
            val vezes = item.optInt("vezes", 0)
            val maior = item.optInt("maior_espera", 0)
            linhas.add("• $formato · $vezes× ${if (maior > 0) "· até ${maior}s" else ""}".trim())
        }
        val arm = SafeReadingGuard.parseJsonSeguro(pref.getString("armadilhas", "{}").orEmpty()) ?: JSONObject()
        if (arm.length() > 0) {
            val total = arm.keys().asSequence().sumOf { arm.optInt(it, 0) }
            val piores = arm.keys().asSequence().sortedByDescending { arm.optInt(it, 0) }
                .take(4).joinToString(", ") { "$it (${arm.optInt(it, 0)})" }
            linhas.add("⚠ armadilhas evitadas: $total · $piores")
        }
        return linhas.joinToString("\n")
    }

    fun esperaConhecida(ctx: Context, formato: Formato): Int {
        val cat = SafeReadingGuard.parseJsonSeguro(p(ctx).getString("catalogo", "{}").orEmpty()) ?: return 0
        return cat.optJSONObject(formato.name)?.optInt("maior_espera", 0) ?: 0
    }
}
