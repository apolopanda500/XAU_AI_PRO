package com.seuprojeto.copilot.automation.engine

import java.text.Normalizer
import java.util.Locale

data class SugestaoProximoPasso(val tituloBotao: String, val comandoExecutar: String)

/** UniversalEasyCommandAssistant (10/10): atalhos voz+texto, correção ortográfica e próximos passos contextuais. */
object UniversalEasyCommandAssistant {

    fun normalizarEFacilitarEntrada(entradaBruta: String): String {
        val limpo = entradaBruta.trim()
        if (limpo.isEmpty()) return ""
        val norm = Normalizer.normalize(limpo.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .trim()

        return when (norm) {
            "btc", "bitcoin", "btcusd" -> "analise BTCUSD no gráfico com contexto atual"
            "ouro", "gold", "xau", "xauusd" -> "analise XAUUSD no gráfico com contexto atual"
            "eth", "ethereum", "ethusd" -> "analise ETHUSD no gráfico com contexto atual"
            "clima", "tempo", "chuva" -> "clima agora na minha região"
            "hora", "horas", "data", "dia" -> "/time"
            "salvar", "backup", "guardar" -> "/save"
            "restaurar", "recuperar", "carregar" -> "/load"
            "limpar", "faxina", "memoria" -> "/clean"
            "economia", "bateria" -> "/battery"
            "parar", "desligar", "sair", "parar tudo agora" -> "/stop"
            "oi", "ola", "bom dia", "boa tarde", "boa noite" ->
                "cumprimente o usuário em uma frase curta e pergunte o objetivo agora"
            "ajuda", "help", "comandos", "me ajuda", "o que voce faz" -> "/help"
            "sistema", "celular", "cpu", "ram", "status" -> "/status"
            "modelos", "ia" -> "/modelos"
            "processos", "tarefas" -> "/ps"
            "janela", "dividir" -> "/window"
            "liquidacao", "liquidacoes", "liqs" -> "analise o fluxo de liquidações e zonas supply/demand do ativo atual"
            "dom", "orderbook", "livro" -> "mostre o DOM e o fluxo institucional do ativo atual"
            else -> corrigirErrosComunsDigitacao(limpo)
        }
    }

    fun sugerirProximosPassosContextuais(ultimaAcao: String): List<SugestaoProximoPasso> {
        val low = ultimaAcao.lowercase(Locale.ROOT)
        return when {
            low.contains("btc") || low.contains("eth") || low.contains("xau") || low.contains("gold") ||
                low.contains("setup") || low.contains("grafico") || low.contains("gráfico") || low.contains("mercado") ||
                low.contains("liquida") || low.contains("dom") -> listOf(
                SugestaoProximoPasso("Analisar liquidações", "analise o fluxo de liquidações e zonas supply/demand do ativo atual"),
                SugestaoProximoPasso("Desenhar tendência", "desenhe linha de tendência no gráfico"),
                SugestaoProximoPasso("Limpar gráfico", "limpar desenhos do gráfico")
            )
            low.contains("foto") || low.contains("video") || low.contains("vídeo") || low.contains("audio") || low.contains("áudio") || low.contains("pdf") -> listOf(
                SugestaoProximoPasso("Gerar áudio", "/audio Resumo pronto"),
                SugestaoProximoPasso("Criar arquivo", "crie um arquivo com o resumo"),
                SugestaoProximoPasso("Salvar", "/save")
            )
            low.contains("codigo") || low.contains("código") || low.contains("arquivo") || low.contains("workspace") || low.contains("repo") -> listOf(
                SugestaoProximoPasso("Desfazer", "/undo"),
                SugestaoProximoPasso("Exportar ZIP", "/zip"),
                SugestaoProximoPasso("Build APK", "/build-apk")
            )
            else -> listOf(
                SugestaoProximoPasso("Analisar mercado", "analise mercado"),
                SugestaoProximoPasso("Clima atual", "clima agora"),
                SugestaoProximoPasso("Salvar progresso", "/save")
            )
        }
    }

    fun gerarCartaoBoasVindasFacil(): String = """
        Comandos fáceis (fala ou texto):
        • Mercado: "analise mercado", "analise XAUUSD", "/alerta BTCUSD 98500"
        • Criação: "crie uma foto de...", "/canvas painel.html ...", "/audio texto"
        • Código: "crie um script...", "/clone usuario/repo", "/build-apk"
        • Sistema: "/status", "/battery", "/ps", "/limpar"
        • Controle: "/save", "/load", "/stop", "/ajuda"
    """.trimIndent()

    private fun corrigirErrosComunsDigitacao(texto: String): String = texto
        .replace(Regex("\\bbiticoin\\b", RegexOption.IGNORE_CASE), "BTCUSD")
        .replace(Regex("\\bfotu\\b", RegexOption.IGNORE_CASE), "foto")
        .replace(Regex("\\bvidio\\b", RegexOption.IGNORE_CASE), "vídeo")
        .replace(Regex("\\baudeo\\b", RegexOption.IGNORE_CASE), "áudio")
        .replace(Regex("\\banalize\\b", RegexOption.IGNORE_CASE), "analise")
        .replace(Regex("\\bsalv\\b", RegexOption.IGNORE_CASE), "salvar")
}
