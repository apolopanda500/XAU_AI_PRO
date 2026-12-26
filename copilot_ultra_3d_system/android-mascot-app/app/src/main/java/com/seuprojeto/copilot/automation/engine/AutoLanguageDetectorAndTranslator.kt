package com.seuprojeto.copilot.automation.engine

import android.content.Context
import java.util.concurrent.ConcurrentHashMap

/**
 * Camada 1 (0ms, 100% offline): glossário financeiro/técnico + avisos de sistema.
 * Camada 2: detecta idioma estrangeiro (EN/ES) para sinalizar tradução neural posterior.
 */
object AutoLanguageDetectorAndTranslator {

    private val cacheTraducoes = ConcurrentHashMap<String, String>()

    private val GLOSSARIO_MACRO_E_SISTEMA = listOf(
        "Non-Farm Employment Change" to "Variação de Empregos Não-Agrícolas (Payroll)",
        "Non-Farm Payrolls" to "Folha de Pagamento Não-Agrícola (Payroll)",
        "Unemployment Rate" to "Taxa de Desemprego",
        "Federal Funds Rate" to "Taxa Básica de Juros (Fed)",
        "Interest Rate Decision" to "Decisão da Taxa de Juros",
        "FOMC Statement" to "Comunicado do Comitê de Política Monetária (FOMC)",
        "FOMC Press Conference" to "Coletiva de Imprensa do FOMC",
        "CPI m/m" to "Inflação ao Consumidor - IPC (Mensal)",
        "CPI y/y" to "Inflação ao Consumidor - IPC (Anual)",
        "Core CPI m/m" to "Núcleo da Inflação - IPC (Mensal)",
        "PPI m/m" to "Inflação ao Produtor - IPP (Mensal)",
        "Core Retail Sales m/m" to "Núcleo das Vendas no Varejo (Mensal)",
        "Retail Sales m/m" to "Vendas no Varejo (Mensal)",
        "GDP q/q" to "Produto Interno Bruto - PIB (Trimestral)",
        "Prelim GDP q/q" to "PIB Preliminar (Trimestral)",
        "Final GDP q/q" to "PIB Final (Trimestral)",
        "ISM Manufacturing PMI" to "PMI Industrial ISM",
        "ISM Services PMI" to "PMI de Serviços ISM",
        "Flash Manufacturing PMI" to "PMI Industrial Prévia",
        "Flash Services PMI" to "PMI de Serviços Prévia",
        "Unemployment Claims" to "Pedidos de Seguro-Desemprego",
        "Trade Balance" to "Balança Comercial",
        "Consumer Confidence" to "Confiança do Consumidor",
        "Prelim UoM Consumer Sentiment" to "Sentimento do Consumidor (Michigan)",
        "Building Permits" to "Licenças de Construção",
        "Crude Oil Inventories" to "Estoques de Petróleo Bruto",
        "Monetary Policy Statement" to "Declaração de Política Monetária",
        "ECB Press Conference" to "Coletiva de Imprensa do BCE",
        "BOE Gov" to "Discurso do Presidente do Banco da Inglaterra",
        "Fed Chair" to "Discurso do Presidente do Fed",
        "Speaks" to "Discursa",
        "Bank Holiday" to "Feriado Bancário",
        "Employment Change" to "Variação de Empregos",
        "Average Hourly Earnings m/m" to "Ganho Médio por Hora (Mensal)",
        "Industrial Production m/m" to "Produção Industrial (Mensal)",
        "Manufacturing Production m/m" to "Produção Manufatureira (Mensal)",
        "Rate Statement" to "Comunicado da Taxa de Juros",
        "Non Farm Payrolls" to "Folha de Pagamento Não-Agrícola (Payroll)",
        "Nonfarm Payrolls Private" to "Folha de Pagamento Privada (ADP/NFP)",
        "Government Payrolls" to "Folha de Pagamento do Setor Público",
        "Manufacturing Payrolls" to "Folha de Pagamento Industrial",
        "Participation Rate" to "Taxa de Participação no Mercado de Trabalho",
        "Average Weekly Hours" to "Média de Horas Trabalhadas Semanais",
        "Average Hourly Earnings YoY" to "Ganho Médio por Hora (Anual)",
        "Average Hourly Earnings MoM" to "Ganho Médio por Hora (Mensal)",
        "Retail Sales YoY" to "Vendas no Varejo (Anual)",
        "Balance of Trade" to "Balança Comercial",
        "Michigan Consumer Sentiment Prel" to "Sentimento do Consumidor Michigan (Prévia)",
        "Michigan Consumer Expectations Prel" to "Expectativas do Consumidor Michigan (Prévia)",
        "Michigan Current Conditions Prel" to "Condições Atuais Michigan (Prévia)",
        "Michigan Inflation Expectations Prel" to "Expectativa de Inflação Michigan (1 Ano)",
        "Michigan 5 Year Inflation Expectations Prel" to "Expectativa de Inflação Michigan (5 Anos)",
        "Baker Hughes Oil Rig Count" to "Contagem de Sondas de Petróleo (Baker Hughes)",
        "Baker Hughes Gas Rig Count" to "Contagem de Sondas de Gás (Baker Hughes)",
        "U6 Taxa de Desemprego" to "Taxa de Desemprego Ampla (U6)"
    )

    private val MARCADORES_INGLES = setOf(
        "the", "and", "rate", "change", "statement", "speech", "index", "sales",
        "manufacturing", "services", "claims", "inventories", "balance", "error",
        "failed", "timeout", "connected", "disconnected", "loading", "warning"
    )

    fun traduzirAutomaticamenteParaPtBr(textoOriginal: String): String {
        val limpo = textoOriginal.trim()
        if (limpo.isEmpty()) return limpo

        cacheTraducoes[limpo]?.let { return it }

        var resultado = limpo
        // Substitui termos mais específicos primeiro para evitar sobreposição parcial
        for ((en, pt) in GLOSSARIO_MACRO_E_SISTEMA.sortedByDescending { it.first.length }) {
            if (resultado.contains(en, ignoreCase = true)) {
                resultado = resultado.replace(en, pt, ignoreCase = true)
            }
        }

        val substituicoesGerais = listOf(
            "Connection timed out" to "Tempo limite de conexão esgotado",
            "Network unreachable" to "Rede indisponível no momento",
            "Unable to resolve host" to "Sem conexão com o servidor",
            "High Impact" to "Alto Impacto",
            "Medium Impact" to "Médio Impacto",
            "Low Impact" to "Baixo Impacto",
            "Forecast" to "Previsão",
            "Previous" to "Anterior",
            "Actual" to "Atual"
        )
        for ((src, dst) in substituicoesGerais) {
            if (resultado.contains(src, ignoreCase = true)) {
                resultado = resultado.replace(src, dst, ignoreCase = true)
            }
        }

        if (cacheTraducoes.size > 400) cacheTraducoes.clear()
        cacheTraducoes[limpo] = resultado
        return resultado
    }

    fun detectarIdiomaEstrangeiro(texto: String): Boolean {
        val palavras = texto.lowercase().split(Regex("[^a-zA-Z]+")).filter { it.length >= 3 }
        if (palavras.isEmpty()) return false
        val hits = palavras.count { it in MARCADORES_INGLES }
        return hits >= 2 || (palavras.size <= 4 && hits >= 1)
    }
}
