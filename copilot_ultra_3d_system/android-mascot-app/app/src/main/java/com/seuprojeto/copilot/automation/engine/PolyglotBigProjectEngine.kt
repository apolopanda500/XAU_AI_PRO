package com.seuprojeto.copilot.automation.engine

import android.content.Context
import java.io.File
import java.util.Locale

data class PerfilLinguagem(
    val nome: String,
    val extensoes: List<String>,
    val guiaEstiloCurto: String,
    val exigeChavesBalanceadas: Boolean = true
)

object PolyglotBigProjectEngine {

    val LINGUAGENS_SUPORTADAS = listOf(
        PerfilLinguagem("Kotlin / Android", listOf("kt", "kts"), "Kotlin idiomático, null-safety, coroutines Dispatchers.IO.", true),
        PerfilLinguagem("Python", listOf("py"), "Python 3.11+ type hints, exceções explícitas, PEP8.", false),
        PerfilLinguagem("MQL5 / Plataforma", listOf("mq5", "mqh"), "MQL5 #property strict, CTrade, gestão de risco.", true),
        PerfilLinguagem("TypeScript / React / Node", listOf("ts", "tsx", "js", "jsx"), "TS moderno tipado, async/await, ESNext.", true),
        PerfilLinguagem("C / C++", listOf("c", "cpp", "h", "hpp"), "C++20 seguro, RAII, smart pointers.", true),
        PerfilLinguagem("Rust", listOf("rs"), "Rust seguro, ownership/borrowing, Result/Option.", true),
        PerfilLinguagem("Go (Golang)", listOf("go"), "Go idiomático, err != nil, concorrência segura.", true),
        PerfilLinguagem("Java", listOf("java"), "Java 17+ limpo, Streams, try-with-resources.", true),
        PerfilLinguagem("C# / .NET", listOf("cs"), "C# moderno async/await, LINQ, tipagem forte.", true),
        PerfilLinguagem("SQL", listOf("sql"), "SQL parametrizado seguro, índices otimizados.", false),
        PerfilLinguagem("Web (HTML/CSS)", listOf("html", "css", "scss"), "HTML5 semântico responsivo, CSS flex/grid.", false),
        PerfilLinguagem("Shell / PowerShell", listOf("sh", "ps1", "bat"), "Scripts idempotentes, verificação de erro.", false),
        PerfilLinguagem("Config / Dados", listOf("json", "yaml", "yml", "toml", "xml"), "Estrutura válida, indentação exata.", false)
    )

    private val IGNORAR_PASTAS = setOf(".git", ".gradle", "build", "node_modules", "__pycache__", ".venv", ".idea", ".lixeira")

    fun detectarPerfilPorArquivo(caminhoArquivo: String): PerfilLinguagem {
        val ext = caminhoArquivo.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return LINGUAGENS_SUPORTADAS.firstOrNull { ext in it.extensoes }
            ?: PerfilLinguagem("Texto / Código Geral", listOf(ext), "Código limpo, legível e bem estruturado.", false)
    }

    private fun resolverArquivoSeguroNoWorkspace(context: Context, caminhoRelativo: String): File? {
        val limpo = caminhoRelativo.replace('\\', '/').trim().trimStart('/')
        if (limpo.isEmpty()) return null
        val ws = File(context.applicationContext.filesDir, "copilot_workspace").apply { mkdirs() }
        val alvo = File(ws, limpo)
        val wsCanon = ws.canonicalPath
        val alvoCanon = alvo.canonicalPath
        return if (alvoCanon == wsCanon || alvoCanon.startsWith(wsCanon + File.separator)) alvo else null
    }

    fun gerarMapaEstruturalProjetoGrande(context: Context, maxLinhasMapa: Int = 120): String {
        val root = File(context.applicationContext.filesDir, "copilot_workspace")
        if (!root.exists()) return "Workspace vazio."

        val regexAssinatura = Regex(
            "^\\s*(public|private|internal|protected|export|async|suspend|open|abstract|data|enum|sealed)?\\s*" +
                "(class|object|interface|struct|enum|fun|def|void|int|double|bool|string|function|const|fn|func)\\s+([A-Za-z0-9_]+)"
        )
        val linhasMapa = mutableListOf<String>()

        root.walkTopDown()
            .onEnter { dir -> dir.name !in IGNORAR_PASTAS }
            .filter { it.isFile && !it.name.endsWith(".bak") }
            .forEach { file ->
                if (linhasMapa.size >= maxLinhasMapa) return@forEach
                val rel = file.relativeTo(root).path.replace('\\', '/')
                if (file.length() > 512_000L) {
                    linhasMapa.add("• $rel → [arquivo extenso: ${file.length() / 1024} KB]")
                    return@forEach
                }
                val simbolos = mutableListOf<String>()
                runCatching {
                    file.bufferedReader(Charsets.UTF_8).useLines { seq ->
                        for (linha in seq) {
                            val match = regexAssinatura.find(linha)
                            if (match != null) {
                                simbolos.add("${match.groupValues[2]} ${match.groupValues[3]}")
                                if (simbolos.size >= 12) break
                            }
                        }
                    }
                }
                val resumoSimbolos = if (simbolos.isEmpty()) "arquivo de dados/script" else simbolos.joinToString(", ")
                linhasMapa.add("• $rel → [$resumoSimbolos]")
            }

        return if (linhasMapa.isEmpty()) "Nenhum arquivo indexado." else linhasMapa.joinToString("\n")
    }

    fun lerFatiaArquivoGrande(context: Context, caminhoRelativo: String, linhaInicio: Int, linhaFim: Int): String {
        val f = resolverArquivoSeguroNoWorkspace(context, caminhoRelativo)
            ?: return "Caminho inválido ou fora do workspace: $caminhoRelativo"
        if (!f.exists() || !f.isFile) return "Arquivo não encontrado: $caminhoRelativo"

        val start = linhaInicio.coerceAtLeast(1)
        val end = linhaFim.coerceAtLeast(start).coerceAtMost(start + 400)
        val out = mutableListOf<String>()

        runCatching {
            f.bufferedReader(Charsets.UTF_8).useLines { seq ->
                seq.forEachIndexed { idx, linha ->
                    val numLinha = idx + 1
                    if (numLinha in start..end) {
                        out.add("${numLinha.toString().padStart(4, ' ')} | $linha")
                    }
                }
            }
        }
        return if (out.isEmpty()) "Intervalo vazio ou fim do arquivo atingido." else out.joinToString("\n")
    }

    fun aplicarPatchCirurgico(context: Context, caminhoRelativo: String, blocoAntigo: String, blocoNovo: String): Result<String> {
        if (blocoAntigo.isEmpty()) {
            return Result.failure(Exception("O trecho original (blocoAntigo) não pode estar vazio."))
        }
        val f = resolverArquivoSeguroNoWorkspace(context, caminhoRelativo)
            ?: return Result.failure(Exception("Caminho inválido ou fora do workspace: $caminhoRelativo"))
        if (!f.exists() || !f.isFile) return Result.failure(Exception("Arquivo não encontrado: $caminhoRelativo"))

        val conteudoAtual = f.readText(Charsets.UTF_8)
        if (!conteudoAtual.contains(blocoAntigo)) {
            return Result.failure(Exception("Trecho original não localizado para patch em $caminhoRelativo."))
        }

        val atualizado = conteudoAtual.replaceFirst(blocoAntigo, blocoNovo)
        val erroSintaxe = validarSintaxeBasica(caminhoRelativo, atualizado)
        if (erroSintaxe != null) return Result.failure(Exception("Patch bloqueado: $erroSintaxe"))

        val backup = File(f.parentFile, "${f.name}.bak")
        if (!backup.exists()) backup.writeText(conteudoAtual, Charsets.UTF_8)
        f.writeText(atualizado, Charsets.UTF_8)
        return Result.success("✅ Patch aplicado com sucesso em $caminhoRelativo")
    }

    /**
     * Validador léxico de delimitadores (10/10): ignora strings simples, aspas duplas,
     * strings multilinhas ("""), comentários de linha (//) e bloco.
     */
    fun validarSintaxeBasica(caminhoArquivo: String, codigo: String): String? {
        val perfil = detectarPerfilPorArquivo(caminhoArquivo)
        if (!perfil.exigeChavesBalanceadas) return null

        var chaves = 0
        var parenteses = 0
        var colchetes = 0

        var emStringDupla = false
        var emStringSimples = false
        var emTripleQuote = false
        var emComentarioLinha = false
        var emComentarioBloco = false
        var i = 0
        val n = codigo.length

        while (i < n) {
            val ch = codigo[i]
            val prox = if (i + 1 < n) codigo[i + 1] else '\u0000'
            val prox2 = if (i + 2 < n) codigo[i + 2] else '\u0000'

            if (emComentarioLinha) {
                if (ch == '\n') emComentarioLinha = false
                i++
                continue
            }
            if (emComentarioBloco) {
                if (ch == '*' && prox == '/') {
                    emComentarioBloco = false
                    i += 2
                } else i++
                continue
            }
            if (emTripleQuote) {
                if (ch == '"' && prox == '"' && prox2 == '"') {
                    emTripleQuote = false
                    i += 3
                } else i++
                continue
            }
            if (emStringDupla) {
                if (ch == '\\') { i += 2; continue }
                if (ch == '"') emStringDupla = false
                i++
                continue
            }
            if (emStringSimples) {
                if (ch == '\\') { i += 2; continue }
                if (ch == '\'') emStringSimples = false
                i++
                continue
            }

            if (ch == '/' && prox == '/') { emComentarioLinha = true; i += 2; continue }
            if (ch == '/' && prox == '*') { emComentarioBloco = true; i += 2; continue }
            if (ch == '"' && prox == '"' && prox2 == '"') { emTripleQuote = true; i += 3; continue }
            if (ch == '"') { emStringDupla = true; i++; continue }
            if (ch == '\'') { emStringSimples = true; i++; continue }

            when (ch) {
                '{' -> chaves++
                '}' -> chaves--
                '(' -> parenteses++
                ')' -> parenteses--
                '[' -> colchetes++
                ']' -> colchetes--
            }
            if (chaves < 0) return "Chave '}' fechada sem abertura correspondente."
            if (parenteses < 0) return "Parêntese ')' fechado sem abertura correspondente."
            if (colchetes < 0) return "Colchete ']' fechado sem abertura correspondente."
            i++
        }

        if (chaves != 0) return "Faltam $chaves chave(s) '}' de fechamento."
        if (parenteses != 0) return "Faltam $parenteses parêntese(s) ')' de fechamento."
        if (colchetes != 0) return "Faltam $colchetes colchete(s) ']' de fechamento."
        return null
    }
}
