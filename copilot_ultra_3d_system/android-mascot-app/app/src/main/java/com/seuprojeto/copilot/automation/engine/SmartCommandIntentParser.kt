package com.seuprojeto.copilot.automation.engine

import java.text.Normalizer
import java.util.Locale

object SmartCommandIntentParser {

    /**
     * Normaliza comandos naturais e apelidos em português para ações reais imediatas,
     * preservando argumentos limpos sem depender de caixa alta/baixa.
     */
    fun normalizarComandoNatural(entradaRaw: String): String {
        val txt = entradaRaw.trim()
        if (txt.isEmpty()) return ""
        val low = txt.lowercase(Locale.US)

        return when {
            // 1. Ajuda & Guia completo
            low in setOf("/ajuda", "ajuda", "comandos", "menu", "o que voce faz", "o que você faz") -> "/ajuda"

            // 2. Repositórios & GitHub
            low == "/repositorio" || low == "/repo" || low.contains("meu repositorio") ||
                low.contains("meus repositorios") || low.contains("meu repositório") || low.contains("meus repositórios") ->
                "/git status"
            low.startsWith("/repositorio ") || low.startsWith("/repo ") ->
                "/clone " + txt.substringAfter(" ").trim()

            // 3. Geração de Fotos / Imagens HD
            low.startsWith("criar foto") || low.startsWith("crie uma foto") || low.startsWith("crie foto") ||
                low.startsWith("gerar foto") || low.startsWith("gerar imagem") ||
                low.startsWith("criar imagem") || low.startsWith("crie uma imagem") || low.startsWith("crie imagem") ||
                low.startsWith("desenhe ") -> {
                val desc = txt.replaceFirst(
                    Regex(
                        "^(criar|crie|gerar|desenhe)\\s+(uma\\s+|um\\s+)?(foto|imagem)?\\s*" +
                            "(de\\s+(um\\s+|uma\\s+)?|do\\s+|da\\s+)?",
                        RegexOption.IGNORE_CASE
                    ),
                    ""
                ).trim()
                if (desc.isEmpty()) "/img" else "/img $desc"
            }

            // 4. Artefatos reais (Canvas Studio)
            low in setOf("canvas", "meus canvas", "ver canvas", "listar canvas") -> "/canvas listar"
            low.startsWith("criar script") || low.startsWith("crie um script") || low.startsWith("gerar script") ||
                low.startsWith("criar um script") || low.startsWith("crie script") ->
                "/canvas script $txt"
            low.startsWith("criar jogo") || low.startsWith("crie um jogo") || low.startsWith("criar game") || low.startsWith("crie jogo") ->
                "/canvas jogo $txt"
            low.startsWith("criar dashboard") || low.startsWith("criar painel") || low.startsWith("crie um dashboard") ||
                low.startsWith("criar um dashboard") || low.startsWith("crie dashboard") || low.startsWith("crie um painel") ->
                "/canvas dashboard $txt"
            low.startsWith("criar site") || low.startsWith("crie um site") || low.startsWith("criar landing") || low.startsWith("crie site") ->
                "/canvas site $txt"
            low.startsWith("criar documento") || low.startsWith("crie um documento") || low.startsWith("crie documento") || low.startsWith("gerar documento") ->
                "/canvas documento $txt"
            low.startsWith("criar planilha") || low.startsWith("crie uma planilha") || low.startsWith("crie planilha") ->
                "/canvas planilha $txt"
            low.startsWith("criar api") || low.startsWith("crie uma api") || low.startsWith("crie api") ->
                "/canvas api $txt"
            low.startsWith("criar bot") || low.startsWith("crie um bot") || low.startsWith("crie bot") ->
                "/canvas bot $txt"
            low.startsWith("criar app web") || low.startsWith("criar aplicativo") || low.startsWith("crie um app web") || low.startsWith("crie um aplicativo") ->
                "/canvas app $txt"
            low.startsWith("canvas ") -> "/canvas " + txt.substringAfter(" ").trim()

            low.startsWith("criar app") || low.startsWith("crie um app") || low.startsWith("crie app") -> {
                val desc = txt.replaceFirst(
                    Regex("^(criar|crie)\\s+(um\\s+)?app\\s*(de\\s+|para\\s+)?", RegexOption.IGNORE_CASE),
                    ""
                ).trim()
                val slug = desc.split(Regex("\\s+"))
                    .firstOrNull { it.length >= 3 }
                    ?.let { slugSeguro(it) }
                    .orEmpty()
                    .ifEmpty { "app_${System.currentTimeMillis() / 1000}" }
                if (desc.isEmpty()) "/criarapp" else "/criarapp $slug $desc"
            }
            low.startsWith("criar projeto") || low.startsWith("crie um projeto") || low.startsWith("crie projeto") ->
                "/newproject projeto_${System.currentTimeMillis() / 1000} $txt"

            // 5. Pesquisas & Atalhos de Sistema
            low.startsWith("pesquise ") || low.startsWith("pesquisar ") || low.startsWith("busque ") ||
                low.startsWith("o que e ") || low.startsWith("o que é ") || low.startsWith("quem e ") || low.startsWith("quem é ") -> {
                val query = txt.replaceFirst(
                    Regex("^(pesquise|pesquisar|busque|o que e|o que é|quem e|quem é)\\s+", RegexOption.IGNORE_CASE),
                    ""
                ).trim()
                if (query.isEmpty()) "/search" else "/search $query"
            }

            low.startsWith("calcule ") || low.startsWith("quanto e ") || low.startsWith("quanto é ") -> {
                val expr = txt.replaceFirst(Regex("^(calcule|quanto\\s+[eé])\\s+", RegexOption.IGNORE_CASE), "").trim()
                if (expr.isEmpty()) "/calc" else "/calc $expr"
            }

            low in setOf("apps", "meus apps", "listar apps", "aplicativos") -> "/apps"
            low in setOf("modelos", "listar modelos", "trocar modelo") -> "/modelos"
            low in setOf("mcp", "meus mcp", "servidores mcp") -> "/mcp"
            low in setOf("backup", "fazer backup", "salvar backup") -> "/backup"
            low in setOf("restaurar", "restaurar backup") -> "/restaurar"
            low.contains("status do celular") || low.contains("temperatura") || low.contains("uso de ram") -> "/hw"
            low.contains("limpar memoria") || low.contains("limpar memória") || low.contains("otimizar tudo") -> "/turbo"
            low.contains("testar internet") || low.contains("velocidade rede") -> "/net"

            else -> txt
        }
    }

    private fun slugSeguro(valor: String): String {
        val semAcentos = Normalizer.normalize(valor.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        return semAcentos.replace(Regex("[^a-z0-9_]"), "").trim('_')
    }
}
