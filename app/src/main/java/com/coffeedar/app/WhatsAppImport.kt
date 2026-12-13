package com.coffeedar.app

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream

/** Uma linha da conversa exportada. */
data class ChatMessage(
    val timestamp: Long,
    val sender: String,
    val text: String,
    val attachment: String?,
)

/** Um "post" da conversa, ja dividido em lugar + visita. */
data class ImportCandidate(
    val key: String = UUID.randomUUID().toString(),
    val sender: String,
    val rawText: String,
    /** Nomes dos arquivos de imagem dentro do zip. */
    val attachments: List<String>,
    val place: Place,
    val visit: Visit,
)

object WhatsAppImport {

    private const val MARCAS = "‎‏‪‬ "

    // 06/09/2026 20:31 - Fulano: mensagem   (Android)
    private val LINHA_ANDROID = Regex(
        """^(\d{1,2}/\d{1,2}/\d{2,4}),?\s+(\d{1,2}:\d{2}(?::\d{2})?)(?:\s?([APap])\.?[Mm]\.?)?\s+-\s+(.*)$"""
    )

    // [06/09/2026 20:31:05] Fulano: mensagem   (iOS)
    private val LINHA_IOS = Regex(
        """^\[(\d{1,2}/\d{1,2}/\d{2,4}),?\s+(\d{1,2}:\d{2}(?::\d{2})?)(?:\s?([APap])\.?[Mm]\.?)?\]\s+(.*)$"""
    )

    private val ANEXO_ANDROID = Regex(
        """(.+?)\s*\((?:arquivo anexado|file attached|anexado|attached)\)""",
        RegexOption.IGNORE_CASE,
    )

    private val ANEXO_IOS = Regex(
        """<(?:anexado|attached):\s*(.+?)>""",
        RegexOption.IGNORE_CASE,
    )

    private val EDITADA = Regex(
        """<\s*(?:mensagem editada|this message was edited)\s*>""",
        RegexOption.IGNORE_CASE,
    )

    private val EXTENSOES_IMAGEM = listOf(".jpg", ".jpeg", ".png", ".webp", ".heic")

    private val FORMATOS = listOf(
        "dd/MM/yyyy HH:mm:ss",
        "dd/MM/yyyy HH:mm",
        "dd/MM/yy HH:mm:ss",
        "dd/MM/yy HH:mm",
    )

    // ---------------------------------------------------------------- leitura

    /** Le o .txt da conversa, seja ele solto ou dentro do zip exportado. */
    suspend fun readChatText(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            if (pareceZip(context, uri)) {
                lerTxtDoZip(context, uri)
            } else {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
            }
        }.getOrNull()
    }

    private fun pareceZip(context: Context, uri: Uri): Boolean = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val assinatura = ByteArray(2)
            input.read(assinatura) == 2 &&
                assinatura[0] == 'P'.code.toByte() && assinatura[1] == 'K'.code.toByte()
        } ?: false
    }.getOrDefault(false)

    private fun lerTxtDoZip(context: Context, uri: Uri): String? =
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input.buffered()).use { zip ->
                var entrada = zip.nextEntry
                while (entrada != null) {
                    if (!entrada.isDirectory && entrada.name.lowercase(Locale.ROOT).endsWith(".txt")) {
                        return@use zip.readBytes().decodeToString()
                    }
                    zip.closeEntry()
                    entrada = zip.nextEntry
                }
                null
            }
        }

    /**
     * Copia as imagens pedidas de dentro do zip para filesDir/fotos.
     * Devolve: nome dentro do zip -> nome do arquivo salvo.
     */
    suspend fun extrairFotos(
        context: Context,
        uri: Uri,
        desejadas: Set<String>,
        store: CoffeedarStore,
    ): Map<String, String> = withContext(Dispatchers.IO) {
        if (desejadas.isEmpty()) return@withContext emptyMap()
        val porNomeSimples = desejadas.associateBy { it.substringAfterLast('/') }
        val salvas = mutableMapOf<String, String>()

        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                ZipInputStream(input.buffered()).use { zip ->
                    var entrada = zip.nextEntry
                    while (entrada != null) {
                        val simples = entrada.name.substringAfterLast('/')
                        val alvo = porNomeSimples[simples]
                        if (!entrada.isDirectory && alvo != null && alvo !in salvas) {
                            val nome = store.newPhotoName()
                            store.photoFile(nome).outputStream().use { saida -> zip.copyTo(saida) }
                            salvas[alvo] = nome
                        }
                        zip.closeEntry()
                        entrada = zip.nextEntry
                    }
                }
            }
        }
        salvas
    }

    // ----------------------------------------------------------------- parser

    fun parse(conteudo: String): List<ChatMessage> {
        val mensagens = mutableListOf<ChatMessage>()
        var atual: ChatMessage? = null

        conteudo.lineSequence().forEach { linhaCrua ->
            val linha = linhaCrua.trimEnd('\r').trim(*MARCAS.toCharArray())
            val casamento = LINHA_ANDROID.matchEntire(linha) ?: LINHA_IOS.matchEntire(linha)

            if (casamento == null) {
                // Linha sem data: e continuacao da mensagem anterior.
                // No export da Sam, e exatamente ai que mora a legenda da foto.
                val anterior = atual
                if (anterior != null && linha.isNotBlank()) {
                    atual = anterior.copy(text = (anterior.text + "\n" + linha).trim())
                }
                return@forEach
            }

            atual?.let { mensagens.add(it) }

            val (data, hora, meridiano, resto) = casamento.destructured
            val timestamp = parseData(data, hora, meridiano)
            val corpo = resto.trim(*MARCAS.toCharArray())

            val separador = corpo.indexOf(": ")
            val remetente: String
            val texto: String
            if (separador in 1..60) {
                remetente = corpo.substring(0, separador).trim()
                texto = corpo.substring(separador + 2).trim(*MARCAS.toCharArray())
            } else {
                // Mensagem de sistema ("Fulano entrou no grupo"), sem remetente.
                remetente = ""
                texto = corpo
            }

            val (anexo, textoLimpo) = extrairAnexo(texto)
            atual = ChatMessage(
                timestamp = timestamp,
                sender = remetente,
                text = EDITADA.replace(textoLimpo, "").trim(),
                attachment = anexo?.takeIf { nome ->
                    EXTENSOES_IMAGEM.any { nome.lowercase(Locale.ROOT).endsWith(it) }
                },
            )
        }

        atual?.let { mensagens.add(it) }
        return mensagens.filter { it.sender.isNotBlank() }
    }

    /** Devolve o nome do arquivo anexado e o texto ja sem a marcacao do anexo. */
    private fun extrairAnexo(texto: String): Pair<String?, String> {
        ANEXO_ANDROID.find(texto)?.let { casamento ->
            val limpo = texto.removeRange(casamento.range).trim()
            return casamento.groupValues[1].trim(*MARCAS.toCharArray()) to limpo
        }
        ANEXO_IOS.find(texto)?.let { casamento ->
            val limpo = texto.removeRange(casamento.range).trim()
            return casamento.groupValues[1].trim(*MARCAS.toCharArray()) to limpo
        }
        return null to texto
    }

    private fun parseData(data: String, hora: String, meridiano: String): Long {
        val horaNormalizada = if (meridiano.isNotBlank()) {
            val partes = hora.split(":")
            val h = partes[0].toIntOrNull() ?: 0
            val ajustada = when {
                meridiano.equals("p", true) && h < 12 -> h + 12
                meridiano.equals("a", true) && h == 12 -> 0
                else -> h
            }
            (listOf(ajustada.toString().padStart(2, '0')) + partes.drop(1)).joinToString(":")
        } else {
            hora
        }

        FORMATOS.forEach { padrao ->
            runCatching {
                val formato = SimpleDateFormat(padrao, Locale("pt", "BR")).apply { isLenient = true }
                return formato.parse("$data $horaNormalizada")!!.time
            }
        }
        return System.currentTimeMillis()
    }

    // ------------------------------------------------------------- candidatos

    /** Quem mais mandou foto no grupo — quase certamente a dona do diario. */
    fun autorProvavel(mensagens: List<ChatMessage>): String? =
        mensagens.filter { it.attachment != null }
            .groupingBy { it.sender }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
            ?: mensagens.groupingBy { it.sender }.eachCount().maxByOrNull { it.value }?.key

    fun autores(mensagens: List<ChatMessage>): List<String> =
        mensagens.groupingBy { it.sender }.eachCount()
            .entries.sortedByDescending { it.value }
            .map { it.key }

    private const val JANELA_MS = 90L * 60L * 1000L

    /**
     * Agrupa as mensagens de [autor] em posts. Uma foto nova comeca um post novo
     * quando o post de agora ja tem foto e ja tem comentario; fora isso, tudo que
     * vem na sequencia (ate 90 min) entra no mesmo post.
     */
    fun candidatos(mensagens: List<ChatMessage>, autor: String?): List<ImportCandidate> {
        val doAutor = mensagens.filter { autor == null || it.sender == autor }
        val grupos = mutableListOf<MutableList<ChatMessage>>()

        doAutor.forEach { msg ->
            val ultimo = grupos.lastOrNull()
            val ultimaMsg = ultimo?.lastOrNull()
            val novoPost = ultimaMsg == null ||
                msg.timestamp - ultimaMsg.timestamp > JANELA_MS ||
                (
                    msg.attachment != null &&
                        ultimo != null &&
                        ultimo.any { it.attachment != null } &&
                        ultimo.any { it.text.isNotBlank() }
                    )

            if (ultimo == null || novoPost) {
                grupos.add(mutableListOf(msg))
            } else {
                ultimo.add(msg)
            }
        }

        return grupos.mapNotNull { grupo -> montarCandidato(grupo) }
    }

    private val RUIDOS = listOf(
        "mensagem apagada", "message deleted", "midia oculta", "mídia oculta",
        "media omitted", "esta mensagem foi apagada", "figurinha omitida",
        "audio ocultado", "áudio ocultado", "null",
    )

    private fun ehRuido(texto: String): Boolean {
        val t = texto.lowercase(Locale.getDefault()).trim(*"<>‎ .".toCharArray())
        if (t.isBlank()) return true
        return RUIDOS.any { t == it || t.contains(it) } || (t.startsWith("http") && t.length < 40)
    }

    /**
     * As linhas uteis do post, uma por "fala" dela: a legenda da foto entra
     * separada da mensagem seguinte, que e o que faz o nome do lugar aparecer.
     */
    private fun falas(grupo: List<ChatMessage>): List<String> =
        grupo.flatMap { msg -> msg.text.split("\n") }
            .map { it.trim() }
            .filter { it.isNotBlank() && !ehRuido(it) }

    // ------------------------------------------------------------ heuristicas

    private val NOTA_BARRA = Regex("""\b(\d{1,2})\s*/\s*(5|10)\b""")
    private val NOTA_PALAVRA = Regex("""\bnota\s*:?\s*(\d{1,2})""", RegexOption.IGNORE_CASE)
    private val PRECO_REAIS = Regex("""R\$\s?\d{1,4}(?:[.,]\d{2})?""", RegexOption.IGNORE_CASE)
    // "9 reais", "os 2 sao 21", "21 conto"
    private val PRECO_SOLTO = Regex(
        """\b(\d{1,4}(?:[.,]\d{2})?)\s*(?:reais|real|conto|contos|pila)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val NAO_VOLTO = listOf(
        "não volto", "nao volto", "não voltaria", "nao voltaria", "nunca mais",
        "não vale", "nao vale", "n vale", "não recomendo", "nao recomendo",
        "não pediria", "nao pediria", "decepç", "decepc", "péssimo", "pessimo",
        "ruim", "horrível", "horrivel", "não é bom", "nao é bom", "nao e bom", "enjoativ",
    )
    private val VOLTO = listOf(
        "volto sempre", "voltaria", "vou voltar", "quero voltar", "virei fã", "virei fa",
        "vale a pena", "vale o preço", "vale o preco", "melhor café", "melhor cafe",
        "amei", "apaixonada", "recomendo", "favorito", "favorita", "delicios",
        "muito bom", "muito boa", "mto bom", "mto boa", "miito bom", "bom dms", "bao dms",
        "surpreendeu", "surpeendeu",
    )

    private val CATEGORIAS_PALAVRAS = mapOf(
        "padaria" to "Padaria",
        "panificadora" to "Padaria",
        "confeitaria" to "Doceria",
        "doceria" to "Doceria",
        "sorvete" to "Doceria",
        "brownie" to "Doceria",
        "restaurante" to "Restaurante",
        "bistr" to "Restaurante",
        "cozinha" to "Restaurante",
        "boteco" to "Bar",
        "vinho" to "Bar",
        "cafeteria" to "Cafeteria",
        "coffee" to "Cafeteria",
        "café" to "Cafeteria",
        "cafe" to "Cafeteria",
    )

    /** Palavras que mostram que ela ja esteve la. */
    private val JA_FUI = listOf(
        "fui", "fomos", "pedi", "pedimos", "tomei", "tomamos", "comi", "comemos",
        "provei", "sentei", "passei", "cheguei", "voltei", "conheci",
    )

    /** Indicacao: alguem falou do lugar, ou ela anotou pra ir depois. */
    private val QUERO_IR = listOf(
        "indic", "recomend", "tenho que ir", "temos que ir", "preciso ir", "quero ir",
        "queria ir", "vamos nesse", "vamos nessa", "bora nesse", "anota ai", "anota aí",
        "me falaram", "ouvi falar", "dizem que", "ta na lista", "tá na lista", "lembrete",
    )

    /**
     * Primeira palavra que entrega que a frase e opiniao, nao nome de lugar.
     * Tirada do vocabulario real dela.
     */
    private val COMECO_DE_RESENHA = setOf(
        "não", "nao", "n", "mas", "muito", "mto", "miito", "bem", "pedi", "achei", "talvez",
        "ainda", "nem", "sem", "tem", "é", "e", "eh", "foi", "era", "parece", "queimado",
        "queimadao", "queimada", "péssimo", "pessimo", "gostoso", "gostosa", "gostozinho",
        "gostosinho", "ok", "vale", "acidez", "amargo", "amarg9", "amargou", "doce", "ruim",
        "esse", "essa", "este", "aqui", "aquele", "o", "a", "os", "as", "um", "uma", "to",
        "tá", "ta", "tava", "fraco", "forte", "macio", "bao", "bom", "boa", "oop", "pao",
        "pão", "espresso", "expresso", "espresso", "espesso", "expressi", "cold", "coado",
        "cafezinho", "grao", "grão", "croissant", "cookie", "brownie", "torrada", "broa",
        "voltaria", "voltar", "podia", "puta", "bizzarro", "levemente", "meio", "orange",
        "cage", "notas", "castanha", "jack", "laranja", "no", "na", "do", "da", "de",
    )

    /** Comida e bebida: serve pra reconhecer o pedido. */
    private val VOCABULARIO_PEDIDO = listOf(
        "espresso", "expresso", "espesso", "expressi", "cafe", "café", "cafezinho", "coado",
        "cold", "brew", "cappuccino", "capuccino", "latte", "macchiato", "americano", "v60",
        "chemex", "aeropress", "moka", "tônica", "tonica", "gelado", "iced", "grão", "grao",
        "pão", "pao", "queijo", "croissant", "bolo", "cookie", "brownie", "torrada", "tostada",
        "sanduiche", "sanduíche", "broa", "sorvete", "chocolate", "suco", "chá", "cha",
        "empada", "misto", "danish", "cachaça", "cachaca", "bombom", "biscoito", "pastel",
    )

    /** Se aparece, a frase e opiniao — nao e o pedido. */
    private val JULGAMENTO = listOf(
        "bom", "boa", "bao", "ruim", "gostos", "muito", "mto", "demais", "dms", "caro",
        "barato", "melhor", "pior", "amargo", "queimado", "enjoativ", "péssimo", "pessimo",
        "ótimo", "otimo", "achei", "fraco", "sem gosto", "vale", "parece", "combinou",
    )

    private fun palavras(texto: String): List<String> =
        texto.trim().split(Regex("\\s+")).filter { it.isNotBlank() }

    private fun primeiraPalavra(texto: String): String =
        palavras(texto).firstOrNull().orEmpty()
            .lowercase(Locale.getDefault())
            .trim(*".,;:!?()\"'".toCharArray())

    /**
     * Parece nome de lugar? Curta, sem cara de resenha. E deliberadamente
     * conservadora: na duvida prefiro deixar o nome vazio pra ela preencher.
     */
    private fun pareceNome(texto: String, maxPalavras: Int): Boolean {
        val limpo = texto.trim()
        if (limpo.isBlank() || limpo.length > 48) return false
        if (limpo.startsWith("http")) return false
        val n = palavras(limpo).size
        if (n > maxPalavras) return false
        // "cafe muito bom, coado" tem virgula e e longa: e resenha.
        if (limpo.contains(',') && n > 3) return false
        return primeiraPalavra(limpo) !in COMECO_DE_RESENHA
    }

    /**
     * O nome do lugar, na ordem em que ela costuma escrever:
     * 1) legenda da foto;  2) mensagem logo antes da foto;  3) logo depois dela.
     * Nao achou nos tres? Fica vazio — e so ela digitar na tela de revisao.
     */
    fun nomeDoGrupo(grupo: List<ChatMessage>): String {
        val indiceDaFoto = grupo.indexOfFirst { it.attachment != null }

        if (indiceDaFoto >= 0) {
            // 1. Legenda: vem colada na mensagem da foto, numa linha sem data.
            val legenda = grupo[indiceDaFoto].text
                .split("\n").map { it.trim() }
                .firstOrNull { it.isNotBlank() && !ehRuido(it) }
            // Legenda e quase sempre o nome, entao aceito pontuacao ("EST! EST!! EST!!!").
            if (legenda != null && legenda.length <= 48 && palavras(legenda).size <= 8) {
                return limparNome(legenda)
            }

            // 2. Mensagem antes da foto ("Confeitaria Rebobina" e depois a foto).
            grupo.take(indiceDaFoto)
                .flatMap { it.text.split("\n") }
                .map { it.trim() }
                .firstOrNull { !ehRuido(it) && pareceNome(it, maxPalavras = 5) }
                ?.let { return limparNome(it) }

            // 3. Mensagem logo depois da foto ("vello ville", "Copa Cozinha").
            grupo.drop(indiceDaFoto + 1)
                .flatMap { it.text.split("\n") }
                .map { it.trim() }
                .firstOrNull { !ehRuido(it) }
                ?.takeIf { pareceNome(it, maxPalavras = 5) }
                ?.let { return limparNome(it) }

            return ""
        }

        // Post sem foto: so uma indicacao escrita ("Laure café", "tereza cafe").
        return falas(grupo).firstOrNull { pareceNome(it, maxPalavras = 6) }
            ?.let { limparNome(it) }
            .orEmpty()
    }

    /** O que ela pediu: linha curta, com comida ou bebida, e sem opiniao junto. */
    fun pedidoDoGrupo(grupo: List<ChatMessage>, nome: String): String {
        val candidatas = falas(grupo).filter { it != nome }
        return candidatas.firstOrNull { linha ->
            val min = linha.lowercase(Locale.getDefault())
            palavras(linha).size <= 6 &&
                linha.length <= 60 &&
                VOCABULARIO_PEDIDO.any { min.contains(it) } &&
                JULGAMENTO.none { min.contains(it) }
        }?.take(80).orEmpty()
    }

    private fun montarCandidato(grupo: List<ChatMessage>): ImportCandidate? {
        val anexos = grupo.mapNotNull { it.attachment }
        val linhas = falas(grupo)
        val texto = linhas.joinToString("\n").trim()
        if (anexos.isEmpty() && texto.length < 4) return null

        val timestamp = grupo.first().timestamp
        val temFoto = anexos.isNotEmpty()
        val minusculo = texto.lowercase(Locale.getDefault())

        val nota = NOTA_BARRA.find(texto)?.let { casamento ->
            val valor = casamento.groupValues[1].toIntOrNull() ?: 0
            val base = casamento.groupValues[2].toIntOrNull() ?: 5
            if (base == 10) Math.round(valor / 2.0).toInt() else valor
        } ?: NOTA_PALAVRA.find(texto)?.let { casamento ->
            val valor = casamento.groupValues[1].toIntOrNull() ?: 0
            if (valor > 5) Math.round(valor / 2.0).toInt() else valor
        } ?: texto.count { it == '⭐' || it == '★' }

        val veredito = when {
            NAO_VOLTO.any { minusculo.contains(it) } -> Verdict.NAO_VOLTARIA
            VOLTO.any { minusculo.contains(it) } -> Verdict.VOLTARIA
            nota >= 4 -> Verdict.VOLTARIA
            nota in 1..2 -> Verdict.NAO_VOLTARIA
            else -> Verdict.TALVEZ
        }

        val nome = nomeDoGrupo(grupo)
        val categoria = CATEGORIAS_PALAVRAS.entries
            .firstOrNull { nome.lowercase(Locale.getDefault()).contains(it.key) }
            ?.value
            ?: CATEGORIAS_PALAVRAS.entries.firstOrNull { minusculo.contains(it.key) }?.value
            ?: "Cafeteria"

        // Foto quase sempre quer dizer "eu estive la". Sem foto, o texto decide.
        val palavrasJaFui = JA_FUI.any { Regex("\\b" + it + "\\b").containsMatchIn(minusculo) }
        val palavrasQueroIr = QUERO_IR.any { minusculo.contains(it) } ||
            linhas.any { it.trim().lowercase(Locale.getDefault()) == "ir" }
        val querIr = when {
            temFoto -> false
            palavrasQueroIr && !palavrasJaFui -> true
            palavrasJaFui -> false
            else -> true
        }

        val lugar = Place(
            name = nome,
            category = categoria,
            wish = querIr,
            wishNote = if (querIr) texto.take(300) else "",
            createdAt = timestamp,
        )

        val visita = Visit(
            ordered = pedidoDoGrupo(grupo, nome),
            rating = nota.coerceIn(0, 5),
            price = (PRECO_REAIS.find(texto)?.value ?: PRECO_SOLTO.find(texto)?.value).orEmpty(),
            notes = linhas.filter { it != nome }.joinToString("\n").trim(),
            verdict = veredito.name,
            visitedAt = timestamp,
            createdAt = timestamp,
        )

        return ImportCandidate(
            sender = grupo.first().sender,
            rawText = texto,
            attachments = anexos,
            place = lugar,
            visit = visita,
        )
    }

    /** Tira emoji e espaco sobrando, mas mantem a pontuacao do nome. */
    private fun limparNome(texto: String): String =
        texto.filter { it.isLetterOrDigit() || it.isWhitespace() || it in "&'’.,-_/()#+!?ºª" }
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim(*"-–—•*: ".toCharArray())
}
