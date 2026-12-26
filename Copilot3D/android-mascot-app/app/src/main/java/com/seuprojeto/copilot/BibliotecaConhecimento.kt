/**
 * ============================================================================
 * PROJETO: Copilot Ultra 3D System (Biblioteca de Conhecimento — 10/10)
 * ============================================================================
 * Biblioteca compacta e pronta para voz: busca exata por borda de palavra
 * (evita colisões como "ia" dentro de "hidratacao") + fallback por relevância.
 * ============================================================================
 */

package com.seuprojeto.copilot

import java.text.Normalizer
import java.util.Locale

object BibliotecaConhecimento {

    data class Entrada(val chaves: List<String>, val resposta: String)

    private fun norm(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private val ENTRADAS = listOf(
        // ---------- SAÚDE & BEM-ESTAR ----------
        Entrada(listOf("agua", "hidratacao"), "Água: o corpo perde água o tempo todo (suor, respiração, urina). Uma referência simples são 2 litros por dia, mas o melhor sinal é a sede e a cor da urina (clara = bem hidratado). Em dias quentes ou com exercício, 2,5 a 3 litros fazem sentido."),
        Entrada(listOf("dormir", "sono", "acordar cedo"), "Sono: o adulto médio precisa de 7 a 9 horas. Dormir pouco derruba atenção, humor e memória. Dica prática: mesmo horário de dormir e acordar, celular longe da cama, quarto escuro e fresco. Soneca de 20 minutos rende sem roubar sono noturno."),
        Entrada(listOf("preguica", "procrastinacao", "procrastinar"), "Procrastinação é falta de clareza + medo do desconforto, quase nunca 'preguiça'. Técnica útil: regra dos 2 minutos (se leva menos que 2 minutos, faça agora) e dividir a tarefa em passos bem fáceis; começar é a parte mais difícil."),
        Entrada(listOf("estresse", "ansiedade"), "Estresse e ansiedade: o corpo reage como se houvesse perigo real (adrenalina, coração acelerado). Técnicas rápidas: respiração 4-7-8 (inspira 4, segura 7, solta 8), nomear 5 coisas que você vê e alongar. Se for persistente, buscar um médico ou psicólogo é cuidado, não fraqueza."),
        Entrada(listOf("cafe", "cafeina"), "Café: a cafeína bloqueia a adenosina (química do sono). Efeito máximo em 30-60 min, meia-vida de ~5 horas. Corte o café depois das 15h se o sono estiver ruim. Uma dose de 50-400mg/dia é segura para a maioria dos adultos."),
        Entrada(listOf("exercicio", "academia", "treino"), "O corpo humano é feito para se mover. O mínimo que muda tudo: 150 min por semana de caminhada/cardio + 2 sessões de força (pode ser em casa). Constância vence intensidade — melhor 20 min todo dia do que 2h no sábado."),
        Entrada(listOf("alimentacao", "dieta", "comida"), "Regra 80/20: 80% de comida de verdade (arroz, feijão, legumes, frutas, ovos, carne, peixe, integrais), 20% de prazer sem culpa. Fibra antes de carboidrato simples, proteína em toda refeição e água antes de comer."),
        Entrada(listOf("banco de horas", "sono polifasico"), "Sono polifásico não engana o corpo a longo prazo — o cérebro paga a conta (memória, humor, risco cardiovascular). Dormir o suficiente e tirar sonecas curtas (até 30 min) é a estratégia real para quem acorda cedo."),

        // ---------- DINHEIRO & TRABALHO ----------
        Entrada(listOf("juros compostos", "juros"), "Juros compostos = dinheiro gerando dinheiro. Quanto antes começar, mais trabalha por você; quanto mais tira no começo para consumir, menos sobra. Regra prática: 10%+ da renda investida todo mês, automático."),
        Entrada(listOf("reserva de emergencia", "emergencia"), "Reserva de emergência: 3 a 6 meses do custo de vida, guardados em aplicação fácil de resgatar (Tesouro Selic, CDB de liquidez diária). É o que transforma 'perdeu o emprego' de tragédia em inconveniência."),
        Entrada(listOf("dividas", "divida", "financiamento"), "Dívidas com juros altos (cartão, cheque especial, crediário) são o inimigo nº 1. Prioridade: quitar os juros maiores primeiro, renegociar o resto e nunca rolar fatura do cartão para o mês seguinte."),
        Entrada(listOf("cartao de credito", "cartao"), "Cartão de crédito é ferramenta, não renda extra. Trate a fatura como dinheiro que já saiu: controle gastos por categoria, pague o total no vencimento e negocie isenção de anuidade."),
        Entrada(listOf("negociar", "negociacao"), "Negociação básica: quem fala primeiro da condição perde força. Pergunte, escute, questionar o custo total e ofereça à vista com desconto; tudo é negociável — do plano de celular à prestação. Silêncio estratégico funciona."),
        Entrada(listOf("imposto de renda", "irpf"), "Imposto de Renda: quem tem renda até o limite de isenção do ano é dispensado; acima, declara dentro do prazo. Guarde comprovantes de saúde, educação e previdência — eles reduzem o imposto devido."),
        Entrada(listOf("aposentadoria", "previdencia"), "Aposentadoria: a Previdência oficial ajuda, mas não basta. Previdência privada com taxa abaixo de 1,5% e tabela regressiva, ou Tesouro/CDBs, compõem o longo prazo com segurança. Comece cedo, mesmo com pouco."),
        Entrada(listOf("carreira", "salario", "promocao"), "Carreira se constrói com: ser difícil de substituir (habilidade rara), visibilidade (suas entregas conhecidas pelas pessoas certas) e negociação na hora certa após resultados fortes."),
        Entrada(listOf("curriculo", "entrevista"), "Currículo: 1 página, resultados concretos ('reduzi 20% dos custos', 'atendia 50 clientes/mês'), não só tarefas. Entrevista: estudar a empresa e preparar 3 histórias de conquistas (método STAR: situação, tarefa, ação, resultado)."),
        Entrada(listOf("freela", "freelancer", "renda extra"), "Renda extra: venda o que você já sabe (aulas, design, edição, manutenção, consultoria) antes de aprender algo novo. Monte portfólio com 2-3 projetos reais e depois cobre com consistência."),

        // ---------- TECNOLOGIA & INTERNET ----------
        Entrada(listOf("senha", "seguranca digital", "senhas fortes"), "Senhas: uma frase longa e única por site (ex.: cafe-terra-cobra-azul), nunca repetida, com 2FA ativo. Um gerenciador de senhas (Bitwarden, 1Password) elimina o risco de esquecer."),
        Entrada(listOf("phishing", "golpes", "golpe por email"), "Phishing: desconfie de pressa + pedido de senha/PIX/código ou link estranho. Segure o link para ver o domínio real antes de tocar. Na dúvida, não clique — acesse direto pelo aplicativo oficial."),
        Entrada(listOf("wifi", "wi-fi"), "Wi-Fi caindo? Roteador no alto e no centro, longe de micro-ondas e espelhos; 2,4GHz atravessa melhor paredes, 5GHz é mais rápido perto; troque a senha padrão do roteador. Reiniciar resolve metade das travadas."),
        Entrada(listOf("vpn"), "VPN: criptografa seu tráfego e protege seus dados contra interceptação na rede local. Muito útil em Wi-Fi público (aeroporto, café). Não deixa você invisível na internet — protege a viagem do dado."),
        Entrada(listOf("backup", "backup de arquivos"), "Backup: regra 3-2-1 — 3 cópias, 2 mídias diferentes, 1 fora do aparelho. Celular: nuvem ativa; computador: disco externo + nuvem. Backup que nunca foi testado não existe."),
        Entrada(listOf("nova pasta", "organizacao digital"), "Organização digital: uma pasta-mãe por ano (2026/), subpastas por projeto, nomes com data (2026-12-07-orcamento) e revisão mensal de 10 minutos. Se não acha em 30 segundos, vale simplificar."),

        // ---------- ROBÓTICA & IA ----------
        Entrada(listOf("robo", "robotica"), "Robô: máquina que percebe o ambiente (sensores), decide (controle/IA) e age (atuadores). O maior desafio é percepção em ambientes imprevisíveis e autonomia de bateria."),
        Entrada(listOf("ia", "inteligencia artificial"), "IA: sistemas que aprendem padrões a partir de exemplos em vez de regras fixas. Principais frentes hoje: linguagem (texto/código), visão (imagens), previsão (séries temporais) e decisão. Sempre valide fatos críticos."),
        Entrada(listOf("chatgpt", "llm", "modelo de linguagem"), "Modelos de linguagem (LLMs): preveem o próximo token com base em bilhões de exemplos; brilham em código, resumo e estruturação, mas podem errar fatos recentes. Contexto claro + exemplos multiplicam a precisão."),
        Entrada(listOf("prompt"), "Prompt eficaz: defina papel, contexto, objetivo, formato e um exemplo do resultado esperado. Instruções específicas rendem muito mais do que pedidos genéricos."),
        Entrada(listOf("automacao", "rotinas"), "Automação: tudo que você repete igual 3 vezes por semana é candidato. Comece com gatilhos simples (evento → ação → confirmação) e monitore falhas."),
        Entrada(listOf("algoritmo"), "Algoritmo é uma receita de passos finitos e sem ambiguidade. Todo app, jogo e sistema operacional funciona executando algoritmos em sequência ou paralelo."),
        Entrada(listOf("drone"), "Drones: aeronaves controladas remotamente com giroscópios, acelerômetros e GPS. Exigem respeito às regras de altura (máx. 120m), distância de aeroportos e gestão de bateria (15-30 min reais)."),
        Entrada(listOf("automata", "automacao residencial", "casa inteligente"), "Casa inteligente: começa por iluminação e tomadas inteligentes com rotinas de horário. Automatize o que economiza energia ou tempo todo dia."),

        // ---------- HISTÓRIA & MUNDO ----------
        Entrada(listOf("segunda guerra mundial", "segunda guerra"), "Segunda Guerra Mundial (1939-1945): maior conflito da história, envolvendo mais de 70 países. Terminou com a rendição da Alemanha e do Japão, dando origem à ONU e à Guerra Fria."),
        Entrada(listOf("revolucao francesa"), "Revolução Francesa (1789-1799): derrubou a monarquia absolutista na França, aboliu privilégios feudais e difundiu os ideais de liberdade, igualdade e fraternidade."),
        Entrada(listOf("independencia do brasil", "independencia brasil"), "Independência do Brasil: proclamada em 7 de setembro de 1822 por Dom Pedro às margens do rio Ipiranga, rompendo o vínculo colonial com Portugal."),
        Entrada(listOf("guerra fria"), "Guerra Fria (1947-1991): disputa geopolítica, tecnológica e espacial entre EUA e URSS sem confronto militar direto entre ambos, encerrada com a queda do Muro de Berlim (1989) e o fim da URSS."),
        Entrada(listOf("revolucao industrial"), "Revolução Industrial (séculos 18-19): substituiu o trabalho artesanal pela máquina a vapor e fábricas, transformando cidades, transportes e relações de trabalho."),
        Entrada(listOf("renascimento"), "Renascimento (séculos 14-16): movimento cultural e científico europeu marcado pelo humanismo, artes (Leonardo, Michelangelo) e pelo nascimento da ciência moderna."),

        // ---------- CIÊNCIA & NATUREZA ----------
        Entrada(listOf("buraco negro"), "Buraco negro: região do espaço onde a gravidade é tão intensa que nem a luz escapa após o horizonte de eventos. Forma-se do colapso de estrelas muito massivas."),
        Entrada(listOf("gravidade"), "Gravidade: curvatura do espaço-tempo causada pela massa e energia (Relatividade Geral). Na superfície da Terra acelera corpos a ~9,8 m/s² e mantém planetas e luas em órbita."),
        Entrada(listOf("dna", "genoma"), "DNA: molécula que guarda o código genético usando 4 bases (A, T, C, G) em sequência, orientando a produção de proteínas e o funcionamento das células."),
        Entrada(listOf("evolucao"), "Evolução: mudança das espécies ao longo das gerações por seleção natural (Darwin), onde características mais adaptadas ao ambiente se tornam mais frequentes."),
        Entrada(listOf("fotossintese"), "Fotossíntese: processo em que plantas e algas usam luz solar, água e gás carbônico para produzir glicose e liberar oxigênio na atmosfera."),
        Entrada(listOf("agua fervendo", "altitude"), "Ao nível do mar a água ferve a 100°C; em grandes altitudes (menor pressão atmosférica) ferve abaixo de 100°C. A panela de pressão eleva o ponto de ebulição e cozinha mais rápido."),
        Entrada(listOf("virus", "bacteria", "gripe"), "Bactéria: ser vivo unicelular tratável com antibiótico. Vírus: parasita intracelular que não responde a antibióticos; o tratamento foca em repouso, hidratação ou antivirais específicos."),

        // ---------- RELACIONAMENTOS & COMUNICAÇÃO ----------
        Entrada(listOf("conflito", "briga", "discussao"), "Conflitos: foque no problema e não na pessoa; fale em primeira pessoa ('eu sinto/preciso') e evite discutir no auge da raiva ou cansaço."),
        Entrada(listOf("escuta ativa", "ouvir"), "Escuta ativa: ouvir sem interromper, resumir com suas palavras o que o outro disse para confirmar entendimento e manter atenção total."),
        Entrada(listOf("desculpa", "perdao"), "Pedido de desculpas real: reconhecer o erro específico sem justificativas ('mas...'), assumir responsabilidade e ajustar a atitude."),
        Entrada(listOf("feedback"), "Feedback objetivo: método SBI — Situação (quando/onde), Comportamento (o que foi feito) e Impacto (consequência observada), sem julgamento pessoal."),
        Entrada(listOf("publico", "falar em publico"), "Falar em público: abra com a ideia central, ensaie em voz alta, respire pausadamente e lembre-se de que a plateia quer entender sua mensagem."),

        // ---------- APRENDIZADO & PRODUTIVIDADE ----------
        Entrada(listOf("pomodoro"), "Técnica Pomodoro: 25 min de foco total + 5 min de pausa; a cada 4 ciclos, faça uma pausa maior de 15-30 min para manter a mente fresca."),
        Entrada(listOf("memoria", "memorizar"), "Memorização eficaz: recordação ativa (testar a si mesmo sem olhar) + revisão espaçada (1 dia, 7 dias, 30 dias) superam qualquer releitura passiva."),
        Entrada(listOf("leitura rapida", "ler"), "Leitura eficiente: use um guia visual (dedo ou cursor), leia blocos de palavras, faça perguntas ao texto e resuma os pontos-chave ao final."),
        Entrada(listOf("meta", "metas smart"), "Meta SMART: Específica, Mensurável, Atingível, Relevante e com Prazo definido. Exemplo: 'poupar R$ 500 por mês durante 6 meses'."),
        Entrada(listOf("foco", "concentracao"), "Foco profundo: silencie notificações, defina apenas 3 prioridades inegociáveis no dia e trabalhe em blocos fechados de 50 minutos."),
        Entrada(listOf("ingles", "idiomas"), "Aprender idiomas: 15-20 min diários de escuta ativa + vocabulário em contexto + prática de fala semanal geram fluência sólida em poucos meses."),

        // ---------- CASA & VIDA DIÁRIA ----------
        Entrada(listOf("limpeza", "arrumar casa", "faxina"), "Manutenção da casa: 10 minutos por dia guardando o que saiu do lugar + 1 cômodo por semana evitam faxinas exaustivas."),
        Entrada(listOf("cozinhar", "receita"), "Cozinhar bem: domine técnicas base (refogar, grelhar, assar) e temperos simples (alho, cebola, sal, limão, ervas); o resto são variações."),
        Entrada(listOf("compra mercado", "lista de compras"), "Compras inteligentes: faça lista por corredor, não vá com fome e compare o preço por quilo ou litro em vez do tamanho da embalagem."),
        Entrada(listOf("economizar energia", "conta de luz"), "Economia de energia: reduza o tempo e a potência do chuveiro elétrico, use iluminação LED, evite abrir a geladeira sem necessidade e desligue aparelhos em standby."),

        // ---------- VISÃO DE MUNDO & FILOSOFIA ----------
        Entrada(listOf("filosofia", "estoicismo"), "Estoicismo: diferencie o que está sob seu controle (suas escolhas, atitudes e esforço) do que não está (clima, passado, opinião alheia) e concentre energia apenas no primeiro."),
        Entrada(listOf("sentido da vida", "proposito"), "Propósito: costuma nascer da interseção entre o que você ama, o que faz bem e o que ajuda outras pessoas no dia a dia."),
        Entrada(listOf("habito", "disciplina"), "Hábitos duradouros: reduza o atrito do bom hábito (deixe tudo pronto à vista) e aumente o atrito do mau hábito.")
    )

    private fun contemPalavraOuFraseExata(textoNorm: String, chaveNorm: String): Boolean {
        if (textoNorm == chaveNorm) return true
        // Verificação por bordas sem compilar Regex a cada chamada (texto já normalizado).
        var inicio = 0
        while (true) {
            val idx = textoNorm.indexOf(chaveNorm, inicio)
            if (idx < 0) return false
            val antesOk = idx == 0 || textoNorm[idx - 1] == ' '
            val fim = idx + chaveNorm.length
            val depoisOk = fim >= textoNorm.length || textoNorm[fim] == ' '
            if (antesOk && depoisOk) return true
            inicio = idx + 1
        }
    }

    /** Busca por tema livre sem falso positivo de substring (ex.: "ia" não casa com "hidratacao"). */
    fun buscar(tema: String): String? {
        val t = norm(tema)
        if (t.isBlank()) return null
        // 1. Match exato por palavra ou frase inteira
        ENTRADAS.firstOrNull { e ->
            e.chaves.any { chave -> contemPalavraOuFraseExata(t, chave) }
        }?.let { return it.resposta }
        // 2. Match parcial seguro apenas para termos longos (>= 5 letras)
        if (t.length >= 5) {
            ENTRADAS.firstOrNull { e ->
                e.chaves.any { chave -> chave.length >= 5 && (t.contains(chave) || chave.contains(t)) }
            }?.let { return it.resposta }
        }
        // 3. Busca por palavras-chave relevantes (> 3 letras) com borda de palavra
        val palavras = t.split(" ").filter { it.length > 3 }
        for (p in palavras) {
            ENTRADAS.firstOrNull { e ->
                e.chaves.any { chave -> contemPalavraOuFraseExata(chave, p) }
            }?.let { return it.resposta }
        }
        return null
    }

    /** Lista os temas cobertos (para voz/painel). */
    fun listarTemas(): String =
        "Saúde e bem-estar · Dinheiro e trabalho · Tecnologia e internet · Robótica e IA · História e mundo · Ciência e natureza · Relacionamentos e comunicação · Aprendizado e produtividade · Casa e dia a dia · Filosofia e visão de mundo"
}
