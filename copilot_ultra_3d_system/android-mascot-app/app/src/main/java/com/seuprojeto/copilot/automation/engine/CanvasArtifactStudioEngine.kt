package com.seuprojeto.copilot.automation.engine

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * CanvasArtifactStudioEngine — sistema completo de artefatos gerados ("Canvas").
 *
 * O tipo do artefato é inferido pelo pedido (MQL5, Python, Shell, jogo, dashboard,
 * app web, site, API, bot, planilha, documento, design) ou informado explicitamente:
 *   /canvas <tipo> <pedido>
 *
 * Nada de conteúdo fixo: o conteúdo vem do modelo ativo do roteador. Tipos e
 * provedores são descobertos em tempo real; se o modelo não responder, o comando
 * informa a falha em vez de gravar texto de erro como se fosse código.
 */
object CanvasArtifactStudioEngine {

    private const val SUBPASTA = "copilot_workspace/canvas"

    data class TipoCanvas(
        val id: String,
        val rotulo: String,
        val extensao: String,
        val palavras: List<String>,
        val prompt: String
    )

    private val REGRA_SEM_MARKDOWN = "Responda APENAS com o conteúdo final do arquivo, sem blocos markdown (```), sem comentários introdutórios e sem texto fora do código."

    private val TIPOS: List<TipoCanvas> = listOf(
        TipoCanvas(
            id = "mql5",
            rotulo = "Expert Advisor / Indicador MQL5",
            extensao = "mq5",
            palavras = listOf("metatrader", "mt5", "mql5", "mq5", "expert advisor", "expert", "ea ", "assessor", "ontick", "on tick", "indicador", "robot trader", "robô trader"),
            prompt = "Você é engenheiro MQL5 sênior para MetaTrader 5. Gere um arquivo .mq5 COMPLETO e compilável, com #property, inputs de risco (lote, stop, take, magic number), verificação de posições abertas, OnInit/OnTick/OnDeinit e gestão de risco. Regras obrigatórias: (1) nunca use sintaxe MQL4 (OrderSend antigo, MarketInfo); (2) todo identificador usado deve estar declarado — use exatamente os nomes dos inputs que você declarou, nunca abreviações (ex.: declare InpRSIPeriod e use InpRSIPeriod); (3) mantenha funções pequenas e declare variáveis locais antes de usa-las. $REGRA_SEM_MARKDOWN"
        ),
        TipoCanvas(
            id = "python",
            rotulo = "Script Python",
            extensao = "py",
            palavras = listOf("python", ".py", "pandas", "flask", "django", "scraper", "scraping", "automação", "automacao"),
            prompt = "Você é engenheiro Python sênior. Gere um script .py completo, executável, com tratamento de erros e dependências comentadas no topo. $REGRA_SEM_MARKDOWN"
        ),
        TipoCanvas(
            id = "shell",
            rotulo = "Script Shell",
            extensao = "sh",
            palavras = listOf("shell", "bash", "sh ", "terminal script", "linux", "android shell"),
            prompt = "Você é engenheiro de sistemas. Gere um script shell POSIX/bash completo, com 'set -e', validações e comentários curtos. $REGRA_SEM_MARKDOWN"
        ),
        TipoCanvas(
            id = "jogo",
            rotulo = "Jogo Web",
            extensao = "html",
            palavras = listOf("jogo", "game", "snake", "pong", "tetris", "plataforma", "arcade", "fase", "pontuação", "pontuacao"),
            prompt = "Você é game developer sênior. Gere um jogo em UM arquivo HTML5 autocontido (HTML+CSS+JS), com canvas, controles por toque e teclado, placar e tela de fim. $REGRA_SEM_MARKDOWN"
        ),
        TipoCanvas(
            id = "dashboard",
            rotulo = "Dashboard / Painel",
            extensao = "html",
            palavras = listOf("dashboard", "painel", "gráfico", "grafico", "métricas", "metricas", "kpi", "relatório", "relatorio", "monitoramento"),
            prompt = "Você é engenheiro frontend sênior. Gere um dashboard em UM arquivo HTML autocontido (HTML+CSS+JS), responsivo, com cards, gráficos reais em canvas/SVG e dados de exemplo claramente marcados. $REGRA_SEM_MARKDOWN"
        ),
        TipoCanvas(
            id = "app",
            rotulo = "Aplicativo Web",
            extensao = "html",
            palavras = listOf("app", "aplicativo", "pwa", "calculadora", "lista", "tarefas", "cronômetro", "cronometro", "formulário", "formulario", "cadastro"),
            prompt = "Você é engenheiro frontend sênior. Gere um aplicativo web em UM arquivo HTML autocontido (HTML+CSS+JS), responsivo, com estado persistido em localStorage e interface clara. $REGRA_SEM_MARKDOWN"
        ),
        TipoCanvas(
            id = "site",
            rotulo = "Site / Landing Page",
            extensao = "html",
            palavras = listOf("site", "landing", "página", "pagina", "portfólio", "portfolio", "blog", "loja", "institucional"),
            prompt = "Você é designer/frontend sênior. Gere um site em UM arquivo HTML autocontido (HTML+CSS+JS), semântico, responsivo e acessível, sem imagens externas. $REGRA_SEM_MARKDOWN"
        ),
        TipoCanvas(
            id = "api",
            rotulo = "API / Backend",
            extensao = "js",
            palavras = listOf("api", "backend", "servidor", "endpoint", "rest", "express", "webhook"),
            prompt = "Você é engenheiro backend sênior. Gere um servidor Node.js completo (Express) em um único arquivo, com rotas REST, validação e variáveis de ambiente. $REGRA_SEM_MARKDOWN"
        ),
        TipoCanvas(
            id = "bot",
            rotulo = "Bot / Automação",
            extensao = "py",
            palavras = listOf("bot", "telegram", "discord", "automação", "automacao", "webhook", "scraping"),
            prompt = "Você é engenheiro de automação sênior. Gere um bot completo em Python, com configuração por variáveis de ambiente, logs e tratamento de reconexão. $REGRA_SEM_MARKDOWN"
        ),
        TipoCanvas(
            id = "planilha",
            rotulo = "Planilha / CSV",
            extensao = "csv",
            palavras = listOf("planilha", "csv", "tabela", "excel", "orçamento", "orcamento", "controle financeiro"),
            prompt = "Você é analista de dados. Gere um CSV completo com cabeçalho e dados coerentes para o pedido. Use vírgula como separador. $REGRA_SEM_MARKDOWN"
        ),
        TipoCanvas(
            id = "design",
            rotulo = "Arte / Design vetorial",
            extensao = "svg",
            palavras = listOf("svg", "logo", "ícone", "icone", "arte", "design", "vetor", "ilustração", "ilustracao"),
            prompt = "Você é designer vetorial sênior. Gere um SVG completo, válido, com viewBox e sem dependências externas. $REGRA_SEM_MARKDOWN"
        ),
        TipoCanvas(
            id = "documento",
            rotulo = "Documento",
            extensao = "md",
            palavras = listOf("documento", "texto", "artigo", "readme", "contrato", "roteiro", "manual", "relatório", "relatorio", "plano"),
            prompt = "Você é redator técnico sênior. Gere um documento em Markdown completo, com títulos, seções e exemplos. $REGRA_SEM_MARKDOWN"
        )
    )

    private val ALIASES: Map<String, String> = mapOf(
        "mq5" to "mql5", "mt5" to "mql5", "metatrader" to "mql5", "ea" to "mql5",
        "py" to "python",
        "bash" to "shell", "sh" to "shell",
        "game" to "jogo",
        "dash" to "dashboard", "painel" to "dashboard",
        "webapp" to "app", "aplicativo" to "app",
        "landing" to "site", "web" to "site",
        "backend" to "api", "server" to "api",
        "automacao" to "bot", "automação" to "bot",
        "tabela" to "planilha", "csv" to "planilha",
        "arte" to "design", "svg" to "design",
        "doc" to "documento", "texto" to "documento", "md" to "documento"
    )

    fun diretorio(context: Context): File =
        File(context.filesDir, SUBPASTA).apply { mkdirs() }

    // ------------------------------------------------------------------ API

    suspend fun processar(
        context: Context,
        argRaw: String,
        chamarIa: suspend (systemPrompt: String, userPrompt: String) -> String
    ): String = withContext(Dispatchers.IO) {
        val arg = argRaw.trim()
        val low = arg.lowercase()
        when {
            arg.isEmpty() || low == "listar" || low == "ls" || low == "lista" -> listar(context)
            low == "tipos" || low == "type" || low == "ajuda" || low == "help" || low == "?" -> ajuda()
            low.startsWith("abrir ") || low.startsWith("open ") -> abrir(context, arg.substringAfter(" "))
            low.startsWith("apagar ") || low.startsWith("excluir ") || low.startsWith("remover ") || low.startsWith("rm ") ->
                apagar(context, arg.substringAfter(" "))
            low.startsWith("compartilhar ") || low.startsWith("enviar ") || low.startsWith("share ") ->
                compartilhar(context, arg.substringAfter(" "))
            else -> {
                val (tipo, pedido) = separarTipo(arg)
                gerar(context, tipo, pedido, chamarIa)
            }
        }
    }

    fun ajuda(): String = buildString {
        appendLine("🎨 CANVAS STUDIO — artefatos reais gerados por IA")
        appendLine()
        appendLine("Uso:")
        appendLine("  /canvas <pedido>             → detecta o tipo automaticamente")
        appendLine("  /canvas <tipo> <pedido>      → força um tipo")
        appendLine("  /canvas listar               → lista os artefatos salvos")
        appendLine("  /canvas abrir <nome>         → prévia (HTML) ou abre com app padrão")
        appendLine("  /canvas compartilhar <nome>  → envia para outro app")
        appendLine("  /canvas apagar <nome>        → remove o artefato")
        appendLine("  /canvas tipos                → esta lista de tipos")
        appendLine()
        appendLine("Tipos disponíveis:")
        TIPOS.forEach { appendLine("  • ${it.id} → ${it.rotulo} (.${it.extensao})") }
        append("O conteúdo é sempre gerado pelo modelo ativo (veja /modelo). Nada de template fixo.")
    }

    fun listar(context: Context): String {
        val arquivos = diretorio(context).listFiles()
            ?.filter { it.isFile && it.length() > 0 }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        if (arquivos.isEmpty()) {
            return "🎨 Nenhum Canvas criado ainda.\nUse: /canvas <pedido>   (ex.: /canvas dashboard de vendas)\nOu:  /canvas tipos"
        }
        val fmt = SimpleDateFormat("dd/MM HH:mm", Locale("pt", "BR"))
        return buildString {
            appendLine("🎨 CANVAS SALVOS (${arquivos.size})")
            arquivos.take(30).forEach { f ->
                val tipo = TIPOS.firstOrNull { f.nameWithoutExtension.startsWith("${it.id}_") }?.id ?: "arquivo"
                appendLine("• [${tipo}] ${f.name} · ${f.length() / 1024} KB · ${fmt.format(Date(f.lastModified()))}")
            }
            appendLine()
            append("Abra com: /canvas abrir <nome>")
        }
    }

    fun abrir(context: Context, alvoRaw: String): String {
        val arquivo = resolverArquivo(context, alvoRaw)
            ?: return "⚠️ Canvas '$alvoRaw' não encontrado. Use /canvas listar."
        if (arquivo.extension.equals("html", true)) {
            abrirPreviewHtml(context, arquivo)
            return "🖥️ Abrindo prévia de ${arquivo.name}..."
        }
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", arquivo)
            val mime = android.webkit.MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(arquivo.extension.lowercase()) ?: "*/*"
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "📂 Abrindo ${arquivo.name} com o app padrão do aparelho..."
        } catch (e: Exception) {
            // FileProvider pode falhar p/ paths fora dos roots mapeados: opener espelha no cache.
            runCatching { UniversalArchiveAndFileOpener.abrirComAplicativoExterno(context, arquivo) }
                .getOrElse { "⚠️ Não foi possível abrir ${arquivo.name}: ${e.message}\nUse /canvas compartilhar ${arquivo.name}." }
        }
    }

    fun compartilhar(context: Context, alvoRaw: String): String {
        val arquivo = resolverArquivo(context, alvoRaw)
            ?: return "⚠️ Canvas '$alvoRaw' não encontrado. Use /canvas listar."
        return CopilotCanvasAndDeployEngine.compartilharArquivoCriado(context, arquivo.absolutePath)
    }

    fun apagar(context: Context, alvoRaw: String): String {
        val arquivo = resolverArquivo(context, alvoRaw)
            ?: return "⚠️ Canvas '$alvoRaw' não encontrado. Use /canvas listar."
        return if (arquivo.delete()) "🗑️ Canvas removido: ${arquivo.name}" else "⚠️ Não foi possível remover ${arquivo.name}."
    }

    fun resolverArquivo(context: Context, alvoRaw: String): File? {
        val alvo = alvoRaw.trim().trim('"', '\'')
        if (alvo.isEmpty()) return null
        val arquivos = diretorio(context).listFiles()?.filter { it.isFile }.orEmpty()
        return arquivos.firstOrNull { it.name.equals(alvo, true) }
            ?: arquivos.firstOrNull { it.nameWithoutExtension.equals(alvo, true) }
            ?: arquivos.filter { it.name.contains(alvo, true) }.maxByOrNull { it.lastModified() }
    }

    // ------------------------------------------------------------ GERAÇÃO

    private suspend fun gerar(
        context: Context,
        tipo: TipoCanvas,
        pedidoRaw: String,
        chamarIa: suspend (String, String) -> String
    ): String {
        val pedido = pedidoRaw.trim()
        if (pedido.isEmpty()) return ajuda()

        val systemPrompt = buildString {
            appendLine(tipo.prompt)
            appendLine()
            appendLine("Tipo solicitado: ${tipo.rotulo}. Extensão do arquivo: .${tipo.extensao}.")
            appendLine("Pedido do usuário: $pedido")
            if (tipo.id == "mql5") {
                appendLine("Segurança: não envie ordens reais automaticamente; o código deve apenas preparar/gerenciar ordens dentro do EA quando o usuário anexar ao gráfico.")
            }
        }

        val bruto = chamarIa(systemPrompt, pedido)
        if (!respostaValida(bruto)) {
            return "⚠️ O modelo ativo não retornou conteúdo válido para este Canvas.\n" +
                "Troque de modelo com /modelo groq (ou /modelo qwen) e repita:\n" +
                "/canvas ${tipo.id} $pedido"
        }

        var conteudo = limparMarkdown(bruto)
        // Provedores truncam respostas longas: continua de onde parou até fechar o arquivo.
        var rodada = 0
        while (rodada < 3 && codigoTruncado(conteudo)) {
            val cauda = conteudo.lines().takeLast(50).joinToString("\n")
            val sys2 = "Continue EXATAMENTE o arquivo .${tipo.extensao} abaixo, do ponto onde parou. " +
                "Não repita o que já foi escrito, não adicione markdown, retorne apenas a continuação."
            val usr2 = "Tipo: ${tipo.rotulo}\nPedido original: $pedido\n\nTrecho final já escrito:\n$cauda"
            val cont = chamarIa(sys2, usr2)
            if (!respostaValida(cont)) break
            val pedaco = limparMarkdown(cont)
            if (pedaco.isBlank()) break
            conteudo = conteudo.trimEnd() + "\n" + pedaco
            rodada++
        }
        if (codigoTruncado(conteudo)) {
            return "⚠️ O modelo ativo devolveu um arquivo incompleto (fechamento de blocos ausente) mesmo após continuar.\n" +
                "Tente novamente com outro modelo: /modelo qwen  ou  /modelo gpt-oss"
        }
        if (tipo.extensao == "html" && !pareceHtml(conteudo)) {
            // O modelo devolveu texto: entrega um documento HTML legível, sem inventar conteúdo.
            conteudo = "<!DOCTYPE html><html lang=\"pt-BR\"><head><meta charset=\"utf-8\">" +
                "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">" +
                "<title>${escaparHtml(pedido.take(60))}</title>" +
                "<style>body{font-family:system-ui,sans-serif;margin:0;padding:24px;background:#0b1220;color:#e5e7eb;line-height:1.55}pre{white-space:pre-wrap}</style>" +
                "</head><body><h1>${escaparHtml(pedido.take(80))}</h1><pre>${escaparHtml(conteudo)}</pre></body></html>"
        }

        val slug = pedido.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(28)
            .ifBlank { "artefato" }
        val carimbo = SimpleDateFormat("yyMMdd_HHmmss", Locale.US).format(Date())
        val nome = "${tipo.id}_${slug}_$carimbo.${tipo.extensao}"
        val arquivo = File(diretorio(context), nome)
        arquivo.writeText(conteudo + "\n", Charsets.UTF_8)
        if (!UniversalFilePersistenceManager.verificarArquivo(arquivo)) {
            return "⚠️ Falha ao gravar o Canvas no armazenamento do app."
        }

        return buildString {
            appendLine("🎨 Canvas criado: ${arquivo.name}")
            appendLine("• Tipo: ${tipo.rotulo} (.${tipo.extensao})")
            appendLine("• Tamanho: ${arquivo.length() / 1024} KB · ${conteudo.lines().size} linhas")
            appendLine("• Caminho: ${arquivo.absolutePath}")
            appendLine()
            if (tipo.extensao == "html") appendLine("Prévia: /canvas abrir ${arquivo.name}")
            appendLine("Compartilhar: /canvas compartilhar ${arquivo.name}")
            if (tipo.id == "mql5") {
                appendLine()
                appendLine("Para usar no MetaTrader 5: /canvas compartilhar ${arquivo.name} → salve em MQL5/Experts e compile no MetaEditor.")
            }
        }.trim()
    }

    /** Separa "tipo" do pedido. Sem tipo explícito, detecta por palavras-chave. */
    private fun separarTipo(arg: String): Pair<TipoCanvas, String> {
        val primeira = arg.substringBefore(" ").lowercase()
        val resto = arg.substringAfter(" ", "").trim()
        val id = TIPOS.firstOrNull { it.id == primeira }?.id ?: ALIASES[primeira]
        if (id != null && resto.isNotBlank()) {
            return TIPOS.first { it.id == id } to resto
        }
        return detectarTipo(arg) to arg
    }

    private fun detectarTipo(pedido: String): TipoCanvas {
        val low = " ${pedido.lowercase()} "
        var melhor: TipoCanvas? = null
        var melhorScore = 0
        for (tipo in TIPOS) {
            val score = tipo.palavras.count { low.contains(it) }
            if (score > melhorScore) {
                melhorScore = score
                melhor = tipo
            }
        }
        if (melhor != null) return melhor
        // Sem pistas: se parece visual, app web; caso contrário, documento.
        val visual = listOf("tela", "interface", "visual", "html", "css", "botão", "botao", "layout", "design")
            .any { low.contains(it) }
        return TIPOS.first { it.id == if (visual) "app" else "documento" }
    }

    // ------------------------------------------------------------- PRÉVIA

    @SuppressLint("SetJavaScriptEnabled")
    private fun abrirPreviewHtml(context: Context, arquivo: File) {
        Handler(Looper.getMainLooper()).post {
            try {
                val web = WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = true
                    settings.cacheMode = WebSettings.LOAD_NO_CACHE
                    loadUrl(Uri.fromFile(arquivo).toString())
                }
                AlertDialog.Builder(context)
                    .setTitle("Canvas · ${arquivo.name}")
                    .setView(web)
                    .setPositiveButton("Fechar") { d, _ -> d.dismiss() }
                    .setOnDismissListener { try { web.destroy() } catch (_: Exception) {} }
                    .show()
            } catch (_: Exception) {
                // contexto sem janela: cai no app externo
            }
        }
    }

    // ------------------------------------------------------------- HELPERS

    private fun pareceHtml(t: String): Boolean =
        t.contains("<html", true) || t.contains("<!doctype", true) || t.contains("<body", true) || t.contains("<div", true)

    /** Heurística de truncamento: blocos/parênteses abertos sem fechamento. */
    private fun codigoTruncado(t: String): Boolean {
        if (t.isBlank()) return false
        val abreChaves = t.count { it == '{' }
        val fechaChaves = t.count { it == '}' }
        val abreParen = t.count { it == '(' }
        val fechaParen = t.count { it == ')' }
        return abreChaves > fechaChaves || abreParen > fechaParen
    }

    private fun respostaValida(texto: String?): Boolean {
        val t = texto?.trim().orEmpty()
        if (t.length < 2) return false
        if (t.length > 800) return true
        val baixo = t.lowercase()
        val marcadores = listOf(
            "sem resposta dos provedores", "verifique sua conexão", "verifique sua conexao",
            "nenhum provedor", "nenhuma chave", "erro de rede", "falha na chamada",
            "não foi possível", "nao foi possivel", "tente novamente",
            "serviço indisponível", "servico indisponivel"
        )
        return marcadores.none { baixo.contains(it) }
    }

    private fun limparMarkdown(raw: String): String =
        raw.trim().lines().filterNot { it.trim().startsWith("```") }.joinToString("\n").trim()

    private fun escaparHtml(t: String): String =
        t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
