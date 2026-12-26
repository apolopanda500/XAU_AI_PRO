package com.seuprojeto.copilot

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.text.Normalizer
import java.util.Locale

/**
 * Corretora / plataforma de negociação instalada no aparelho do usuário.
 * O rótulo exibido é sempre o nome REAL do app instalado — nada de nomes
 * oficiais fixos na interface.
 */
data class CorretoraInstalada(
    val pacote: String,
    val nome: String,
    /** true quando o pacote é de uma plataforma de negociação amplamente conhecida. */
    val destaque: Boolean = false
)

/**
 * Descobre automaticamente os apps de corretora/negociação instalados no
 * celular, sem depender de uma marca específica. O botão "Corretora" usa essa
 * lista para abrir o app escolhido pelo usuário e tentar aplicar o cenário.
 */
object BrokerAppsDetector {

    /**
     * Pacotes de plataformas de negociação e corretoras populares. Não são
     * exibidos na interface: servem só para priorizar/destacar a detecção.
     */
    private val PACOTES_CONHECIDOS = setOf(
        "net.metaquotes.metatrader5",
        "net.metaquotes.metatrader4",
        "com.metaquotes.metatrader5",
        "com.metaquotes.metatrader4",
        "com.exness.android",
        "com.exness.trade",
        "com.xm.xmglobal",
        "com.xm.global",
        "com.xm.webapp",
        "com.xm.webapp.debug",
        "com.iqoption.app",
        "com.iqoption",
        "com.tradingview.tradingview",
        "com.binance.dev",
        "com.binance.us",
        "com.bybit.app",
        "com.bybit.trade",
        "com.okx.app",
        "com.okinc.okex",
        "com.kucoin.android",
        "com.bitget.app",
        "com.mexc.app",
        "com.profit.profito",
        "com.profito.android",
        "com.avatrade.android",
        "com.avatrade.trade",
        "com.capital.trade",
        "com.ctrader.android",
        "com.spotware.ctrader",
        "com.tradelize.mobile",
        "com.xmglobal.trade",
        "com.roboforex.android",
        "com.admirals.trade",
        "com.fxpro.trade",
        "com.tickmill.trade",
        "com.hotforex.trade",
        "com.thinkmarkets.trade",
        "com.octafx.trade",
        "com.fbs.trade",
        "com.alpari.trade",
        "com.instaforex.trade",
        "com.forextime.trade",
        "com.pepperstone.trade",
        "com.icmarkets.trade",
        "com.oanda.trade",
        "com.fxcm.trade",
        "com.cmcmarkets.trade",
        "com.etoro.android",
        "com.plus500.app",
        "com.fxpro.android",
        "com.litefinance.android",
        "com.stormgain.android"
    )

    /** Palavras que identificam apps de mercado/negociação pelo rótulo ou pacote. */
    private val PALAVRAS_CHAVE = listOf(
        "metatrader",
        "meta trader",
        "forex",
        "corretora",
        "broker",
        "trading",
        "trader",
        "markets",
        "investimento",
        "investimentos",
        "exness",
        "xm global",
        "iq option",
        "ctrader",
        "c trader",
        "avatrade",
        "pepperstone",
        "ic markets",
        "thinkmarkets",
        "hotforex",
        "instaforex",
        "roboforex",
        "octafx",
        "fbs trade",
        "litefinance",
        "stormgain",
        "profit",
        "negociacao",
        "negociação"
    )

    /** Lista as corretoras instaladas (ordenada, sem duplicatas e sem o próprio app). */
    fun detectar(context: Context): List<CorretoraInstalada> {
        val pm = context.packageManager
        val nossoPacote = context.packageName
        val encontrados = LinkedHashMap<String, CorretoraInstalada>()

        val intentPrincipal = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolvidos = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intentPrincipal, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intentPrincipal, 0)
            }
        }.getOrElse { emptyList() }

        for (ri in resolvidos) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg == nossoPacote) continue
            val rotulo = runCatching { ri.loadLabel(pm).toString().orEmpty() }.getOrDefault("").trim()
            if (rotulo.contains("copilot", ignoreCase = true)) continue
            val alvo = normalizar("$rotulo $pkg")
            val conhecido = PACOTES_CONHECIDOS.contains(pkg)
            val porPalavra = PALAVRAS_CHAVE.any { alvo.contains(it) }
            if (!conhecido && !porPalavra) continue
            if (!encontrados.containsKey(pkg)) {
                encontrados[pkg] = CorretoraInstalada(
                    pacote = pkg,
                    nome = rotulo.ifBlank { "Corretora" },
                    destaque = conhecido
                )
            }
        }

        // Fallback: pacotes conhecidos instalados que não responderam ao launcher query.
        for (pkg in PACOTES_CONHECIDOS) {
            if (pkg == nossoPacote || encontrados.containsKey(pkg)) continue
            val instalado = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
            }.isSuccess
            if (!instalado) continue
            val rotulo = runCatching {
                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getApplicationInfo(pkg, 0)
                }
                pm.getApplicationLabel(info).toString().orEmpty()
            }.getOrDefault("")
            encontrados[pkg] = CorretoraInstalada(pkg, rotulo.ifBlank { "Corretora" }, destaque = true)
        }

        return encontrados.values.sortedWith(
            compareByDescending<CorretoraInstalada> { it.destaque }
                .thenBy { normalizar(it.nome) }
        )
    }

    /** Abre o app da corretora pelo pacote; devolve false se ele não puder ser aberto. */
    fun abrir(context: Context, pacote: String): Boolean {
        return runCatching {
            val launch = context.packageManager.getLaunchIntentForPackage(pacote) ?: return false
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            true
        }.getOrDefault(false)
    }

    private fun normalizar(texto: String): String {
        val semAcento = Normalizer.normalize(texto.lowercase(Locale("pt", "BR")), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
        return semAcento.replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
    }
}
