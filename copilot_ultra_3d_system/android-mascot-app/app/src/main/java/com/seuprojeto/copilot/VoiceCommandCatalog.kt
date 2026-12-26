package com.seuprojeto.copilot

import java.text.Normalizer
import java.util.Locale

/**
 * VoiceCommandCatalog
 *
 * Catalogo COMPLETO e ensinavel de comandos de voz, igual "ensinar voz" do Google Voice.
 *
 * Requisito: comandos que nao existiam foram adicionados. Nada e inventado como "ja funciona":
 * cada comando tem `rota` para uma acao real existente (dispatcher/agente/terminal), ou fica
 * marcado `planejado=true` (honesto) quando ainda nao ha motor.
 *
 * Tambem expoe DICIONARIO DE LETRAS (A..Z): palavras e nomes por letra inicial em pt-BR,
 * usado como dica (hint) para o reconhecedor de fala e para "ensinar" o app a ouvir.
 */
object VoiceCommandCatalog {

    data class VoiceCommand(
        val letra: Char,
        val nome: String,
        val descricao: String,
        val exemplos: List<String>,
        val aliases: List<String> = emptyList(),
        val rota: String,                 // comando real enviado ao dispatcher/agente
        val planejado: Boolean = false    // honesto: ainda nao ha motor ligado
    )

    private val LETRAS = ('A'..'Z').toList()

    /** palavras + nomes por letra inicial (pt-BR). Nao exaustivo, mas amplo; o reconhecedor ainda aceita qualquer palavra. */
    val palavrasPorLetra: Map<Char, List<String>> = mapOf(
        'A' to listOf("analisa", "analise", "abre", "apaga", "ajusta", "agenda", "alerta", "ajuda", "aumenta", "adiciona", "arena", "ajustes", "André", "Ana", "Alice", "Android", "Arena"),
        'B' to listOf("busca", "botão", "backup", "bateria", "bloqueia", "braço", "balão", "Bruno", "Beatriz", "Bitcoin", "BTCUSD"),
        'C' to listOf("clica", "clique", "comando", "câmera", "captura", "compacta", "código", "cancela", "confirma", "Copilot", "Carlos", "Clara", "Caio", "Chrome", "MQL5"),
        'D' to listOf("digita", "digite", "desenha", "descansa", "dorme", "desliga", "direita", "Daniel", "Diana", "Desktop"),
        'E' to listOf("executa", "escreve", "escuta", "envia", "edita", "encerra", "Eduardo", "Ester", "ETHUSD"),
        'F' to listOf("fecha", "fala", "falar", "formata", "filtra", "frente", "Fernanda", "Felipe", "Flash"),
        'G' to listOf("git", "gráfico", "guarda", "gira", "GOLD", "Google", "Gabriel", "Giovana"),
        'H' to listOf("help", "home", "Henrique", "Hub"),
        'I' to listOf("ia", "inicia", "início", "instala", "indicador", "Internet", "Instagram"),
        'J' to listOf("João", "Julia", "Juliana"),
        'K' to listOf("kill", "Kotlin", "Kubernetes"),
        'L' to listOf("limpa", "liga", "logs", "leitura", "loja", "Letícia", "Lucas", "Linux"),
        'M' to listOf("mascote", "mascote toca", "mercado", "modelo", "menu", "mídia", "Maria", "Marcos", "MQL5", "corretora"),
        'N' to listOf("novo", "nuvem", "nota", "não", "núcleo", "NVIDIA", "Nvidia", "Natália", "Neymar"),
        'O' to listOf("abre", "online", "oculta", "Offline", "Ok"),
        'P' to listOf("pausa", "para", "pressiona", "push", "pull", "Pedro", "Paula", "Python"),
        'Q' to listOf("questiona", "QA", "QR", "que"),
        'R' to listOf("run", "roda", "repete", "reinicia", "restaura", "Rafael", "Renata"),
        'S' to listOf("salva", "scroll", "script", "sistema", "status", "Sara", "Samsung"),
        'T' to listOf("terminal", "toca", "tap", "traduz", "tema", "tela", "Thiago", "Tatiana", "Telegram"),
        'U' to listOf("um", "uma", "último", "usuário", "Ubuntu"),
        'V' to listOf("voz", "volta", "voltar", "vê", "vídeo", "Vitor", "Vitória"),
        'W' to listOf("Windows", "web", "WhatsApp"),
        'X' to listOf("XAU_AI_PRO", "XM", "X", "XML"),
        'Y' to listOf("YouTube", "YAML"),
        'Z' to listOf("zoom", "zera", "Zoom")
    )

    /** Comandos de voz por letra inicial. A..Z sempre presentes (vazio se nao ha comando). */
    val comandosPorLetra: Map<Char, List<VoiceCommand>> = buildMap {
        put('A', listOf(
            cmd('A', "Ajuda", "Abre a lista de comandos", listOf("ajuda", "help", "comandos de voz"), rota = "/help"),
            cmd('A', "Analisar mercado", "Análise real do mercado sem abrir ordem", listOf("analise mercado", "analisa mercado", "o que tem no mercado"), rota = "analise mercado"),
            cmd('A', "Abrir Terminal", "Vai para a aba Terminal", listOf("abre terminal", "abrir terminal"), rota = "abrir terminal"),
            cmd('A', "Abrir Núcleo", "Vai para a aba Núcleo", listOf("abre nucleo", "abrir nucleo"), rota = "abrir nucleo"),
            cmd('A', "Abrir Arena", "Vai para a aba Arena", listOf("abre arena", "abrir arena"), rota = "abrir arena"),
            cmd('A', "Abrir Mercado", "Vai para a aba Mercado", listOf("abre mercado", "abrir mercado"), rota = "abrir mercado"),
            cmd('A', "Abrir Ajustes", "Vai para a aba Ajustes", listOf("abre ajustes", "abrir ajustes", "configuracoes"), rota = "abrir ajustes"),
            cmd('A', "Adicionar", "Adiciona item/nota", listOf("adiciona", "adicionar"), rota = "adicionar", planejado = true)
        ))
        put('B', listOf(
            cmd('B', "Buscar", "Busca texto na tela", listOf("busca", "procurar", "acha"), rota = "buscar"),
            cmd('B', "Backup", "Salva backup seguro", listOf("backup", "faça backup"), rota = "/backup"),
            cmd('B', "Bateria/Economia", "Ativa modo economia", listOf("economia", "modo economia", "bateria"), rota = "economia"),
            cmd('B', "Botão", "Toca um botão na tela por nome", listOf("aperta botao", "clica botao"), rota = "apertar botao")
        ))
        put('C', listOf(
            cmd('C', "Clicar", "Toca em algo na tela por nome", listOf("clica", "clique", "toca em"), rota = "clicar"),
            cmd('C', "Clicar por tag", "Clica no elemento [id]", listOf("clica tag", "aperta tag"), rota = "CLICK_TAG"),
            cmd('C', "Comando no Terminal", "Mascote digita e executa no Terminal", listOf("no terminal", "executa no terminal", "digite no terminal"), rota = "TERMINAL"),
            cmd('C', "Código", "Ações de código/agente", listOf("codigo", "melhora codigo", "corrige codigo"), rota = "codigo"),
            cmd('C', "Compactar", "Compacta contexto", listOf("/compact", "compacta"), rota = "/compact"),
            cmd('C', "Cancelar", "Cancela ação atual", listOf("cancela", "cancelar", "para"), rota = "cancelar"),
            cmd('C', "Copiar", "Copia saída", listOf("copia", "copiar"), rota = "copiar")
        ))
        put('D', listOf(
            cmd('D', "Digitar", "Digita texto no campo em foco / tag", listOf("digita", "digite", "escreve"), rota = "TYPE_TAG"),
            cmd('D', "Descansar", "Mascote descansa (3 toques)", listOf("descansa", "dorme", "descanso"), rota = "descansar"),
            cmd('D', "Desfazer", "Desfaz última ação", listOf("desfaz", "/undo", "volta"), rota = "/undo"),
            cmd('D', "Desligar", "Para o mascote", listOf("desliga", "stop", "/stop"), rota = "/stop")
        ))
        put('E', listOf(
            cmd('E', "Executar", "Executa comando/agente", listOf("executa", "executar", "roda", "run"), rota = "executar"),
            cmd('E', "Escrever", "Escreve texto", listOf("escreve", "escreva"), rota = "TYPE_TAG"),
            cmd('E', "Escutar", "Ativa escuta", listOf("escuta", "me escuta"), rota = "escutar"),
            cmd('E', "Enviar", "Envia comando", listOf("envia", "manda"), rota = "enviar"),
            cmd('E', "Encerrar", "Encerra", listOf("encerra", "fechar"), rota = "encerrar")
        ))
        put('F', listOf(
            cmd('F', "Fechar", "Fecha tela/aba", listOf("fecha", "fechar", "/close"), rota = "/close"),
            cmd('F', "Falar", "Fala agora", listOf("falar agora", "fala"), rota = "falar agora"),
            cmd('F', "Formato gráfico", "Candles/Heikin/Área/Barras", listOf("formato candles", "formato heikin", "formato area", "formato barras"), rota = "formato grafico"),
            cmd('F', "Filtrar", "Filtra", listOf("filtra", "filtrar"), rota = "filtrar", planejado = true)
        ))
        put('G', listOf(
            cmd('G', "Git status", "Mostra git status", listOf("git status", "status git"), rota = "git status"),
            cmd('G', "Gráfico", "Comandos de gráfico", listOf("grafico", "setup grafico", "script grafico"), rota = "grafico"),
            cmd('G', "Guardar/Salvar", "Salva", listOf("guarda", "salva", "/save"), rota = "/save"),
            cmd('G', "Giro/Pirueta", "Animação mascote", listOf("gira", "pirueta"), rota = "animacao mascote", planejado = true)
        ))
        put('H', listOf(
            cmd('H', "Help", "Ajuda", listOf("help", "/help", "ajuda"), rota = "/help")
        ))
        put('I', listOf(
            cmd('I', "Iniciar", "Inicia", listOf("inicia", "começar", "começar agora"), rota = "iniciar"),
            cmd('I', "Início/Home", "Volta ao início", listOf("inicio", "home"), rota = "inicio"),
            cmd('I', "Indicador", "Adiciona indicador técnico", listOf("indicador", "rsi", "bollinger", "media movel"), rota = "indicador")
        ))
        put('J', emptyList())
        put('K', emptyList())
        put('L', listOf(
            cmd('L', "Limpar", "Limpa saída", listOf("limpa", "limpar", "/clean"), rota = "/clean"),
            cmd('L', "Logs", "Mostra logs", listOf("logs", "ver logs"), rota = "logs"),
            cmd('L', "Ligar mascote", "Acorda mascote (1 toque)", listOf("acorda", "liga mascote"), rota = "acordar mascote")
        ))
        put('M', listOf(
            cmd('M', "Mascote toca e digita", "Mascote toca, digita e valida no Terminal", listOf("mascote no terminal", "mascote toca", "mascote digita"), rota = "TERMINAL"),
            cmd('M', "Mercado", "Abre Mercado", listOf("mercado", "abrir mercado"), rota = "abrir mercado"),
            cmd('M', "Modelo", "Lista modelos", listOf("/models", "modelos"), rota = "/models"),
            cmd('M', "MCP", "Status MCP", listOf("/mcp", "mcp"), rota = "/mcp"),
            cmd('M', "Mídia pausar/próxima", "Controle de mídia", listOf("pausa musica", "proxima faixa", "musica"), rota = "midia")
        ))
        put('N', listOf(
            cmd('N', "Novo", "Nova aba/nota", listOf("novo", "/new", "nova aba"), rota = "/new"),
            cmd('N', "Nuvem", "Cloud save/load", listOf("nuvem", "salvar na nuvem", "carregar da nuvem"), rota = "nuvem"),
            cmd('N', "Não", "Nega", listOf("nao", "não"), rota = "nao"),
            cmd('N', "Núcleo", "Abre Núcleo", listOf("nucleo", "abrir nucleo"), rota = "abrir nucleo")
        ))
        put('O', listOf(
            cmd('O', "Online", "Status online", listOf("online"), rota = "status", planejado = true)
        ))
        put('P', listOf(
            cmd('P', "Pausar", "Pausa", listOf("pausa", "pausar"), rota = "pausar"),
            cmd('P', "Parar", "Para tudo", listOf("para", "stop", "/stop"), rota = "/stop"),
            cmd('P', "Push", "git push (autorizado)", listOf("/push", "push"), rota = "/push"),
            cmd('P', "Pull", "git pull", listOf("pull"), rota = "pull", planejado = true),
            cmd('P', "Palavra por letra", "Soletrar palavra letra a letra", listOf("soletrar", "letra por letra"), rota = "soletrar", planejado = true)
        ))
        put('Q', emptyList())
        put('R', listOf(
            cmd('R', "Run", "Executa no Terminal", listOf("run", "roda", "executa"), rota = "executar"),
            cmd('R', "Reiniciar", "Reinicia", listOf("reinicia", "restart"), rota = "reiniciar", planejado = true),
            cmd('R', "Restaurar/Desfazer", "Desfaz", listOf("restaura", "/undo"), rota = "/undo"),
            cmd('R', "Regras", "Mostra regras", listOf("/rules", "regras"), rota = "/rules"),
            cmd('R', "Rolar", "Scroll", listOf("rola", "scroll", "rola pra baixo"), rota = "SCROLL_DOWN")
        ))
        put('S', listOf(
            cmd('S', "Salvar", "Salva", listOf("salva", "/save", "salvar"), rota = "/save"),
            cmd('S', "Scroll", "Rola tela", listOf("scroll", "rola", "SCROLL_DOWN"), rota = "SCROLL_DOWN"),
            cmd('S', "Script", "Script gráfico", listOf("/script", "script", "script grafico"), rota = "/script"),
            cmd('S', "Setup gráfico", "Setup gráfico", listOf("/setup", "setup", "setup grafico"), rota = "/setup"),
            cmd('S', "Sistema", "Info do sistema", listOf("/sys", "sistema"), rota = "/sys"),
            cmd('S', "Status", "Status", listOf("status"), rota = "status"),
            cmd('S', "Stop", "Para", listOf("/stop", "stop", "para"), rota = "/stop"),
            cmd('S', "Sair/Home", "Volta pra home", listOf("sair", "home"), rota = "sair")
        ))
        put('T', listOf(
            cmd('T', "Terminal", "Abre Terminal", listOf("terminal", "abrir terminal"), rota = "abrir terminal"),
            cmd('T', "Tocar", "Toque físico por coordenada/tag", listOf("toca", "tap", "TAP"), rota = "TAP"),
            cmd('T', "Tema", "Troca tema", listOf("/theme", "tema"), rota = "/theme"),
            cmd('T', "Traduzir", "Traduz", listOf("traduz", "traduzir"), rota = "traduzir", planejado = true),
            cmd('T', "Tela cheia", "Tela cheia", listOf("tela cheia", "tela inteira"), rota = "tela cheia")
        ))
        put('U', listOf(
            cmd('U', "Desfazer (undo)", "Desfaz", listOf("/undo", "desfaz"), rota = "/undo")
        ))
        put('V', listOf(
            cmd('V', "Voz", "Comandos de voz", listOf("voz", "comandos de voz", "ensina voz"), rota = "ensinar voz"),
            cmd('V', "Voltar", "Volta", listOf("volta", "voltar", "volta pra tras"), rota = "voltar"),
            cmd('V', "Vídeo", "Controle de vídeo", listOf("video", "tela cheia"), rota = "video"),
            cmd('V', "Ver", "Mostra", listOf("ve", "mostra"), rota = "mostrar", planejado = true)
        ))
        put('W', emptyList())
        put('X', emptyList())
        put('Y', emptyList())
        put('Z', listOf(
            cmd('Z', "Zoom", "Zoom gráfico", listOf("zoom", "zoom in", "zoom out", "aproxima", "afasta"), rota = "zoom grafico"),
            cmd('Z', "Zerar", "Reset", listOf("zera", "reset", "zerar"), rota = "reset", planejado = true)
        ))
    }.let { built -> LETRAS.associateWith { it2 -> built[it2].orEmpty() } }

    private fun cmd(
        letra: Char, nome: String, descricao: String, exemplos: List<String>, rota: String, planejado: Boolean = false
    ): VoiceCommand = VoiceCommand(letra, nome, descricao, exemplos, aliases = exemplos.drop(1), rota = rota, planejado = planejado)

    // ----------------------- API -----------------------

    fun letras(): List<Char> = LETRAS

    /** Cache imutável de todos os comandos (evita reconstruir a lista a cada consulta). */
    private val comandosCache: List<VoiceCommand> by lazy {
        LETRAS.flatMap { comandosPorLetra[it].orEmpty() }
    }

    private data class EntradaNormalizada(val cmd: VoiceCommand, val frases: List<String>)

    /** Frases (nome/exemplos/aliases) já normalizadas uma única vez, para match O(n). */
    private val entradasNormalizadas: List<EntradaNormalizada> by lazy {
        comandosCache.map { c ->
            EntradaNormalizada(
                c,
                (listOf(c.nome) + c.exemplos + c.aliases)
                    .map { normalizar(it) }
                    .filter { it.isNotEmpty() }
                    .distinct()
            )
        }
    }

    fun comandos(): List<VoiceCommand> = comandosCache

    fun comandosDe(letra: Char): List<VoiceCommand> =
        comandosPorLetra[letra.uppercaseChar()].orEmpty()

    fun palavrasDe(letra: Char): List<String> =
        palavrasPorLetra[letra.uppercaseChar()].orEmpty()

    /** Dicas para o reconhecedor de fala (palavras + nomes + exemplos de comando). */
    fun dicasDeFala(): List<String> =
        (palavrasPorLetra.values.flatten() + comandos().flatMap { it.exemplos } + comandos().map { it.nome })
            .map { it.trim() }.filter { it.isNotEmpty() }.distinct().sorted()

    fun dicasDeFalaPorLetra(letra: Char): List<String> =
        (palavrasDe(letra) + comandosDe(letra).flatMap { it.exemplos })
            .distinct().sorted()

    /** Texto "ensinar voz" estilo Google Voice. */
    fun ensinarVoz(): String = buildString {
        appendLine("COMANDOS DE VOZ (A-Z) - fale naturalmente, sem precisar de 'Copilot'.")
        appendLine("Toque 2x no mascote para falar. Palavras e nomes tambem sao aceitos; veja letra por letra.")
        for (l in LETRAS) {
            appendLine()
            appendLine("== $l ==")
            val cs = comandosDe(l)
            if (cs.isEmpty()) appendLine("(nenhum comando; palavras aceitas: ${palavrasDe(l).take(8).joinToString(", ").ifBlank { "-" }})")
            for (c in cs) {
                val tag = if (c.planejado) " [planejado]" else ""
                appendLine("- ${c.nome}$tag: ${c.descricao}. Ex: \"${c.exemplos.firstOrNull().orEmpty()}\"")
            }
            val extraPalavras = palavrasDe(l).take(10)
            if (extraPalavras.isNotEmpty()) appendLine("palavras/nomes $l: ${extraPalavras.joinToString(", ")}")
        }
    }

    /** Cartao curto por letra. */
    fun cartaoLetra(letra: Char): String {
        val l = letra.uppercaseChar()
        val cs = comandosDe(l)
        val pw = palavrasDe(l)
        return buildString {
            appendLine("== $l ==")
            if (cs.isEmpty()) appendLine("nenhum comando nesta letra")
            cs.forEach { appendLine("- ${it.nome}${if (it.planejado) " [planejado]" else ""}: ${it.exemplos.firstOrNull().orEmpty()}") }
            if (pw.isNotEmpty()) appendLine("palavras/nomes: ${pw.take(14).joinToString(", ")}")
        }
    }

    fun normalizar(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
            .lowercase(Locale("pt", "BR")).trim()

    /** Resolve um comando falado para uma rota real (ou null). Nao inventa. */
    fun resolver(falado: String): VoiceCommand? {
        val cmd = normalizar(falado)
        if (cmd.isEmpty()) return null
        // 1) match exato em exemplo/alias/nome
        entradasNormalizadas.firstOrNull { e -> e.frases.any { it == cmd } }?.let { return it.cmd }
        // 2) match pela frase mais longa contida na fala (evita "para" vencer "parar tudo")
        var melhor: VoiceCommand? = null
        var melhorTamanho = 0
        for (e in entradasNormalizadas) {
            for (frase in e.frases) {
                if (frase.length > melhorTamanho && cmd.contains(frase)) {
                    melhor = e.cmd
                    melhorTamanho = frase.length
                }
            }
        }
        if (melhor != null) return melhor
        // 3) comando no terminal: "no terminal X", "mascote no terminal X", "executa no terminal X"
        val term = Regex("(no terminal|terminal:?|mascote terminal|mascote no terminal)\\s+(.+)").find(cmd)
        if (term != null) return VoiceCommand('M', "Comando no Terminal", "digita e executa", listOf(term.groupValues[2]), rota = "TERMINAL:" + term.groupValues[2])
        return null
    }
}
