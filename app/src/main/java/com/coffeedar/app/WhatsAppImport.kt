package com.coffeedar.app

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Normalizer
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

    private const val MINUTO_MS = 60L * 1000L
    private const val JANELA_MS = 90L * MINUTO_MS

    /** Um post ainda em montagem, antes de virar lugar + visita. */
    private class Rascunho(
        val grupo: List<ChatMessage>,
        val linhas: MutableList<String>,
        val anexos: List<String>,
        var nome: String,
        val nomeOriginal: String,
        val pedidoExplicito: String,
        val marcaQueroIr: Boolean,
        var fim: Long,
    )

    /**
     * Transforma a conversa em posts, cada um com seu lugar e sua visita.
     *
     * 1. Agrupa as mensagens de [autor] em posts.
     * 2. Aprende os nomes de lugar pelas legendas das fotos.
     * 3. Da nome a cada post usando o que aprendeu ("Kahlua cappuccino" + "urulu"
     *    na linha de baixo = pedido + lugar).
     * 4. Junta as grafias do mesmo lugar ("Dona", "donna", "Dona cafes especiais").
     */
    fun candidatos(mensagens: List<ChatMessage>, autor: String?): List<ImportCandidate> {
        val grupos = agrupar(mensagens.filter { autor == null || it.sender == autor })
        val conhecidos = nomesConhecidos(grupos)
        val rascunhos = mutableListOf<Rascunho>()

        grupos.forEach { grupo ->
            val linhas = falas(grupo)
            val anexos = grupo.mapNotNull { it.attachment }
            if (anexos.isEmpty() && linhas.joinToString("\n").length < 4) return@forEach

            val (nome, pedidoExplicito) = nomear(grupo, conhecidos)
            val texto = linhas.joinToString("\n").lowercase(Locale.getDefault())
            val marca = QUERO_IR.any { texto.contains(it) } || linhas.any { linha ->
                val min = linha.lowercase(Locale.getDefault())
                min == "ir" || min.endsWith(" ir")
            }

            // Comentario solto, sem foto e sem nome, pouco depois de um post:
            // e continuacao dele ("ok" / "voltar pros vinhos!!!").
            val anterior = rascunhos.lastOrNull()
            if (anexos.isEmpty() && nome.isBlank() && !marca && anterior != null &&
                grupo.first().timestamp - anterior.fim <= 180L * MINUTO_MS
            ) {
                anterior.linhas.addAll(linhas)
                anterior.fim = grupo.last().timestamp
                return@forEach
            }

            rascunhos.add(
                Rascunho(
                    grupo = grupo,
                    linhas = linhas.toMutableList(),
                    anexos = anexos,
                    nome = nome,
                    nomeOriginal = nome,
                    pedidoExplicito = pedidoExplicito,
                    marcaQueroIr = marca,
                    fim = grupo.last().timestamp,
                )
            )
        }

        unificarNomes(rascunhos)
        return rascunhos.map { montarCandidato(it) }
    }

    /**
     * Uma foto nova comeca um post novo quando o post de agora ja tem foto e ja tem
     * comentario (ou ja passou um tempo). Um "ir" sozinho fecha a indicacao.
     * Fora isso, tudo que vem na sequencia (ate 90 min) entra no mesmo post.
     */
    private fun agrupar(doAutor: List<ChatMessage>): List<List<ChatMessage>> {
        val grupos = mutableListOf<MutableList<ChatMessage>>()

        doAutor.forEach { msg ->
            val ultimo = grupos.lastOrNull()
            val ultimaMsg = ultimo?.lastOrNull()
            val novoPost = if (ultimo == null || ultimaMsg == null) {
                true
            } else {
                val intervalo = msg.timestamp - ultimaMsg.timestamp
                val temFoto = ultimo.any { it.attachment != null }
                val temTexto = ultimo.any { it.text.isNotBlank() }
                intervalo > JANELA_MS ||
                    ultimaMsg.text.trim().lowercase(Locale.getDefault()) == "ir" ||
                    (msg.attachment != null && temFoto && (temTexto || intervalo > 10L * MINUTO_MS))
            }

            if (ultimo == null || novoPost) {
                grupos.add(mutableListOf(msg))
            } else {
                ultimo.add(msg)
            }
        }
        return grupos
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
        "tá", "ta", "tava", "fraco", "forte", "macio", "bao", "bom", "boa", "pao",
        "pão", "espresso", "expresso", "espesso", "expressi", "cold", "coado",
        "cafezinho", "grao", "grão", "croissant", "cookie", "brownie", "torrada", "broa",
        "voltaria", "voltar", "podia", "puta", "bizzarro", "levemente", "meio", "orange",
        "cage", "notas", "castanha", "jack", "laranja", "no", "na", "do", "da", "de", "ir",
    )

    /** Comida e bebida: serve pra reconhecer o pedido. */
    private val VOCABULARIO_PEDIDO = listOf(
        "espresso", "expresso", "espesso", "expressi", "cafe", "café", "cafezinho", "coado",
        "cold", "brew", "cappuccino", "capuccino", "latte", "macchiato", "americano", "v60",
        "chemex", "aeropress", "moka", "tônica", "tonica", "gelado", "iced", "grão", "grao",
        "pão", "pao", "queijo", "croissant", "bolo", "cookie", "brownie", "torrada", "tostada",
        "sanduiche", "sanduíche", "broa", "sorvete", "chocolate", "suco", "chá", "cha",
        "empada", "misto", "danish", "cachaça", "cachaca", "bombom", "biscoito", "pastel",
        "cinnamon", "cheesecake", "tortinha", "salada",
    )

    /**
     * Bebidas: se a LEGENDA da foto tem uma dessas, ela e o pedido e nao o nome
     * do lugar ("cold limao bobom de uva", "Kahlua cappuccino"). "cafe" fica de
     * fora de proposito, porque metade dos lugares tem cafe no nome.
     */
    private val BEBIDAS = setOf(
        "espresso", "expresso", "espesso", "expressi", "coado", "cappuccino", "capuccino",
        "latte", "mocha", "macchiato", "cold", "brew", "tonica", "gelado", "iced", "limao",
        "bombom", "bobom", "cafezinho", "v60", "prensa", "cachaca", "kahlua", "americano",
    )

    /** Se aparece, a frase e opiniao — nao e o pedido. */
    private val JULGAMENTO = listOf(
        "bom", "boa", "bao", "ruim", "gostos", "gostoz", "muito", "mto", "demais", "dms",
        "caro", "barato", "melhor", "pior", "amargo", "queimad", "enjoativ", "péssimo",
        "pessimo", "ótimo", "otimo", "achei", "fraco", "sem gosto", "vale", "parece",
        "combin", "delicios", "macio", "decente",
    )

    /** Linha que comeca assim e comentario, nao pedido ("o bolo macio e delicioso"). */
    private val NAO_COMECA_PEDIDO = setOf(
        "o", "a", "os", "as", "nao", "não", "n", "acho", "mas", "aqui", "esse", "essa",
        "tem", "se", "e", "é", "ainda", "voltaria", "pra", "podia", "talvez", "nem", "no",
        "na", "traz", "vem", "tava", "ta", "poderia", "combinam", "so", "lembrete",
    )

    /** Palavras que nao distinguem um lugar do outro. */
    private val PALAVRAS_GENERICAS = setOf(
        "cafe", "cafes", "cafeteria", "coffee", "coffe", "especiais",
        "de", "do", "da", "das", "dos", "com", "e", "o", "a",
    )

    private val PEDI_NO_COMECO = Regex("""^\s*pedi(?:mos)?\s+""", RegexOption.IGNORE_CASE)
    private val MARCA_DE_IR = Regex(
        """^(?:lembrete\s*:?\s*)?(?:ir\s+(?:n[oa]s?|em|a|à|ao|pra|para)\s+)?(.*?)(?:\s+ir)?$""",
        RegexOption.IGNORE_CASE,
    )
    private val LETRA_REPETIDA = Regex("""(.)\1+""")
    private val NAO_ALFANUMERICO = Regex("""[^a-z0-9]+""")
    private val ACENTOS = Regex("""\p{Mn}+""")

    private fun palavras(texto: String): List<String> =
        texto.trim().split(Regex("\\s+")).filter { it.isNotBlank() }

    private fun primeiraPalavra(texto: String): String =
        palavras(texto).firstOrNull().orEmpty()
            .lowercase(Locale.getDefault())
            .trim(*".,;:!?()\"'*".toCharArray())

    /** Minusculas, sem acento, so letras e numeros, uma palavra por item. */
    private fun fichas(texto: String): List<String> {
        val semAcento = ACENTOS.replace(
            Normalizer.normalize(texto.lowercase(Locale.ROOT), Normalizer.Form.NFD),
            "",
        )
        return semAcento.split(NAO_ALFANUMERICO).filter { it.isNotBlank() }
    }

    /**
     * O "miolo" do nome, pra comparar grafias: sem acento, sem letra dobrada e sem
     * as palavras genericas. "Dona cafes especiais", "donna" e "Dona" dao "dona".
     */
    private fun nucleo(texto: String): String {
        val todas = fichas(texto).map { LETRA_REPETIDA.replace(it, "$1") }
        val miolo = todas.filter { it !in PALAVRAS_GENERICAS }
        return (if (miolo.isEmpty()) todas else miolo).joinToString(" ")
    }

    private fun ehPedido(texto: String): Boolean = fichas(texto).any { it in BEBIDAS }

    private fun temJulgamento(texto: String): Boolean {
        val min = texto.lowercase(Locale.getDefault())
        return JULGAMENTO.any { min.contains(it) }
    }

    /** Tira o "ir" das anotacoes: "dona lurdes ir", "lembrete: ir no cafe nice". */
    private fun tirarIr(texto: String): String {
        val miolo = MARCA_DE_IR.matchEntire(texto.trim())?.groupValues?.get(1)?.trim().orEmpty()
        return if (miolo.isBlank()) texto else miolo
    }

    /** No maximo um erro de digitacao de diferenca. */
    private fun umaLetraDeDiferenca(a: String, b: String): Boolean {
        if (a == b) return true
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        if (a.length == b.length) return a.indices.count { a[it] != b[it] } == 1
        val curta = if (a.length < b.length) a else b
        val longa = if (a.length < b.length) b else a
        return longa.indices.any { longa.removeRange(it, it + 1) == curta }
    }

    private fun mesmoNucleo(a: String, b: String): Boolean {
        if (a == b) return true
        // Nome curto demais ("dona", "ffv") so junta se for identico.
        if (minOf(a.length, b.length) < 5) return false
        if (umaLetraDeDiferenca(a, b)) return true
        // Letras trocadas de lugar: "uluru" / "urulu".
        if (a.length == b.length && a[0] == b[0] && a.toList().sorted() == b.toList().sorted()) {
            return true
        }
        // Um e o comeco do outro: "grumo" / "grumo cafeteria" ja caem no mesmo
        // nucleo; aqui entram "laure" / "laure stand".
        val curto = if (a.length < b.length) a else b
        val longo = if (a.length < b.length) b else a
        return longo.startsWith("$curto ")
    }

    private fun nucleosParecidos(a: String, b: String): Boolean {
        if (a.isBlank() || b.isBlank()) return false
        if (mesmoNucleo(a, b)) return true
        val pa = a.split(" ")
        val pb = b.split(" ")
        // "urulu savassi" e o "uluru" com o bairro junto.
        if (pa.size > 1 && pb.size == 1 && pa[0].length >= 5 && mesmoNucleo(pa[0], b)) return true
        if (pb.size > 1 && pa.size == 1 && pb[0].length >= 5 && mesmoNucleo(pb[0], a)) return true
        return false
    }

    /** Dois nomes sao o mesmo lugar? Usado tambem na hora de gravar a importacao. */
    fun mesmoLugar(a: String, b: String): Boolean {
        if (a.isBlank() || b.isBlank()) return false
        return chaveDoNome(a) == chaveDoNome(b) || nucleosParecidos(nucleo(a), nucleo(b))
    }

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
        // "9 reais", "os 2 sao 21"
        if (limpo.any { it.isDigit() }) return false
        return primeiraPalavra(limpo) !in COMECO_DE_RESENHA
    }

    /** A primeira legenda de foto do post (a linha sem data colada na foto). */
    private fun legendaDoGrupo(grupo: List<ChatMessage>): Pair<Int, String>? {
        grupo.forEachIndexed { indice, msg ->
            if (msg.attachment != null) {
                val linha = msg.text.split("\n").map { it.trim() }
                    .firstOrNull { it.isNotBlank() && !ehRuido(it) }
                if (linha != null) return indice to linha
            }
        }
        return null
    }

    private fun legendaValida(legenda: String): Boolean =
        legenda.length <= 48 && palavras(legenda).size <= 8

    /** Nucleo -> quantas vezes apareceu como legenda. E o "dicionario" de lugares dela. */
    private fun nomesConhecidos(grupos: List<List<ChatMessage>>): Map<String, Int> {
        val contagem = mutableMapOf<String, Int>()
        grupos.forEach { grupo ->
            val legenda = legendaDoGrupo(grupo)?.second ?: return@forEach
            if (legendaValida(legenda) && !ehPedido(legenda)) {
                val chave = nucleo(legenda)
                if (chave.isNotBlank()) contagem[chave] = (contagem[chave] ?: 0) + 1
            }
        }
        return contagem
    }

    private fun vezesVisto(texto: String, conhecidos: Map<String, Int>): Int {
        val chave = nucleo(texto)
        if (chave.isBlank()) return 0
        return conhecidos.entries.filter { nucleosParecidos(chave, it.key) }.sumOf { it.value }
    }

    /**
     * Nome do lugar + pedido que veio grudado nele (se veio).
     *
     * Com foto, a legenda manda — menos quando ela e o pedido:
     *  - "Donna bombom de uva"            -> lugar conhecido + pedido
     *  - "Kahlua cappuccino" / "urulu"    -> pedido na legenda, lugar na linha de baixo
     *  - "frv" / "ffv"                    -> corrigiu o nome na linha de baixo
     *  - "passeli" / foto "cachaca..."    -> lugar antes da foto, pedido na legenda
     * Sem legenda: antes da foto, logo depois, um lugar conhecido em qualquer
     * linha, ou a ultima linha ("Cafe du centre", "laco").
     * Nao achou? Fica vazio — e so ela escolher na tela de revisao.
     */
    private fun nomear(grupo: List<ChatMessage>, conhecidos: Map<String, Int>): Pair<String, String> {
        val temFoto = grupo.any { it.attachment != null }

        if (!temFoto) {
            val todas = falas(grupo)
            // "Brownie tudibom" / "ir": a linha antes do "ir" e o lugar.
            todas.forEachIndexed { indice, linha ->
                if (indice > 0 && linha.lowercase(Locale.getDefault()) == "ir" &&
                    palavras(todas[indice - 1]).size <= 6
                ) {
                    return limparNome(todas[indice - 1]) to ""
                }
            }
            todas.map { tirarIr(it) }
                .firstOrNull { palavras(it).size <= 6 && vezesVisto(it, conhecidos) > 0 }
                ?.let { return limparNome(it) to "" }
            todas.map { tirarIr(it) }
                .firstOrNull { pareceNome(it, maxPalavras = 6) && !ehPedido(it) }
                ?.let { return limparNome(it) to "" }
            return "" to ""
        }

        val legendaAchada = legendaDoGrupo(grupo)
        val indiceDaFoto = legendaAchada?.first ?: grupo.indexOfFirst { it.attachment != null }
        val legenda = legendaAchada?.second
        val antes = falas(grupo.take(indiceDaFoto))
        val depois = falas(grupo.drop(indiceDaFoto + 1))

        if (legenda != null && legendaValida(legenda)) {
            val partes = palavras(legenda)
            for (corte in 1 until partes.size) {
                val comeco = partes.take(corte).joinToString(" ")
                val resto = partes.drop(corte).joinToString(" ")
                if (vezesVisto(comeco, conhecidos) > 0 && ehPedido(resto)) {
                    return limparNome(comeco) to resto
                }
            }

            val logoDepois = depois.firstOrNull()
            if (logoDepois != null && pareceNome(logoDepois, maxPalavras = 4) &&
                vezesVisto(logoDepois, conhecidos) > 0 &&
                !nucleosParecidos(nucleo(logoDepois), nucleo(legenda)) &&
                (ehPedido(legenda) || vezesVisto(logoDepois, conhecidos) > vezesVisto(legenda, conhecidos))
            ) {
                return limparNome(logoDepois) to (if (ehPedido(legenda)) legenda else "")
            }

            if (ehPedido(legenda)) {
                val lugar = antes.lastOrNull { pareceNome(it, maxPalavras = 4) && !ehPedido(it) }
                return (lugar?.let { limparNome(it) }.orEmpty()) to legenda
            }

            return limparNome(legenda) to ""
        }

        antes.firstOrNull { pareceNome(it, maxPalavras = 5) && !ehPedido(it) }
            ?.let { return limparNome(it) to "" }

        depois.firstOrNull()
            ?.takeIf { pareceNome(it, maxPalavras = 5) && !ehPedido(it) }
            ?.let { return limparNome(it) to "" }

        val todas = falas(grupo)
        todas.firstOrNull { palavras(it).size <= 5 && vezesVisto(it, conhecidos) > 0 }
            ?.let { return limparNome(it) to "" }

        todas.lastOrNull()
            ?.takeIf { pareceNome(it, maxPalavras = 3) && !ehPedido(it) && !temJulgamento(it) }
            ?.let { return limparNome(it) to "" }

        return "" to ""
    }

    /**
     * Junta as grafias do mesmo lugar e escolhe uma pra todas: a mais completa,
     * depois a mais usada, depois a que comeca com maiuscula.
     */
    private fun unificarNomes(rascunhos: List<Rascunho>) {
        val comNome = rascunhos.filter { it.nome.isNotBlank() }
        val turmas = mutableListOf<MutableList<Rascunho>>()
        val nucleosDaTurma = mutableListOf<MutableSet<String>>()

        comNome.forEach { rascunho ->
            val chave = nucleo(rascunho.nome)
            val indice = nucleosDaTurma.indexOfFirst { turma ->
                turma.any { nucleosParecidos(chave, it) }
            }
            if (indice >= 0) {
                turmas[indice].add(rascunho)
                nucleosDaTurma[indice].add(chave)
            } else {
                turmas.add(mutableListOf(rascunho))
                nucleosDaTurma.add(mutableSetOf(chave))
            }
        }

        turmas.forEach { turma ->
            val usos = turma.groupingBy { it.nome.lowercase(Locale.getDefault()) }.eachCount()
            val escolhido = turma.sortedWith(
                compareByDescending<Rascunho> { palavras(it.nome).size }
                    .thenByDescending { usos[it.nome.lowercase(Locale.getDefault())] ?: 0 }
                    .thenByDescending { it.nome.first().isUpperCase() }
                    .thenBy { it.grupo.first().timestamp }
            ).first().nome
            turma.forEach { it.nome = escolhido }
        }
    }

    /** O que ela pediu: "pedi ...", o pedido da legenda, e linhas curtas de comida/bebida. */
    private fun pedidoDoPost(rascunho: Rascunho): String {
        val achados = mutableListOf<String>()
        if (rascunho.pedidoExplicito.isNotBlank()) achados.add(rascunho.pedidoExplicito)

        rascunho.linhas.forEach { linha ->
            if (linha == rascunho.pedidoExplicito || ehLinhaDoNome(linha, rascunho)) return@forEach
            val min = linha.lowercase(Locale.getDefault())
            val comeco = primeiraPalavra(linha)
            if (comeco == "pedi" || comeco == "pedimos") {
                achados.add(PEDI_NO_COMECO.replace(linha, "").trim())
                return@forEach
            }
            if (palavras(linha).size <= 6 && linha.length <= 60 &&
                VOCABULARIO_PEDIDO.any { min.contains(it) } &&
                !temJulgamento(linha) && comeco !in NAO_COMECA_PEDIDO
            ) {
                achados.add(linha)
            }
        }
        return achados.filter { it.isNotBlank() }.take(3).joinToString(", ").take(120)
    }

    private fun ehLinhaDoNome(linha: String, rascunho: Rascunho): Boolean =
        rascunho.nomeOriginal.isNotBlank() && limparNome(tirarIr(linha)) == rascunho.nomeOriginal

    private fun montarCandidato(rascunho: Rascunho): ImportCandidate {
        val linhas = rascunho.linhas
        val texto = linhas.joinToString("\n").trim()
        val timestamp = rascunho.grupo.first().timestamp
        val temFoto = rascunho.anexos.isNotEmpty()
        val minusculo = texto.lowercase(Locale.getDefault())
        val nome = rascunho.nome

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

        val categoria = CATEGORIAS_PALAVRAS.entries
            .firstOrNull { nome.lowercase(Locale.getDefault()).contains(it.key) }
            ?.value
            ?: CATEGORIAS_PALAVRAS.entries.firstOrNull { minusculo.contains(it.key) }?.value
            ?: "Cafeteria"

        val semONome = linhas.filterNot { ehLinhaDoNome(it, rascunho) }

        // Foto quer dizer "eu estive la". Sem foto: "ir"/"lembrete" e indicacao;
        // comentario sem nome e visita; nome sozinho ("tereza cafe") e indicacao,
        // a nao ser que venha com opiniao ("esse tava bom").
        val querIr = when {
            temFoto -> false
            rascunho.marcaQueroIr -> true
            nome.isBlank() -> false
            else -> {
                val jaFui = JA_FUI.any { Regex("\\b" + it + "\\b").containsMatchIn(minusculo) }
                !(jaFui || semONome.any { temJulgamento(it) })
            }
        }

        val lugar = Place(
            name = nome,
            category = categoria,
            wish = querIr,
            wishNote = if (querIr) semONome.joinToString("\n").take(300) else "",
            createdAt = timestamp,
        )

        val visita = Visit(
            ordered = pedidoDoPost(rascunho),
            rating = nota.coerceIn(0, 5),
            price = (PRECO_REAIS.find(texto)?.value ?: PRECO_SOLTO.find(texto)?.value).orEmpty(),
            notes = semONome.joinToString("\n").trim(),
            verdict = veredito.name,
            visitedAt = timestamp,
            createdAt = timestamp,
        )

        return ImportCandidate(
            sender = rascunho.grupo.first().sender,
            rawText = texto,
            attachments = rascunho.anexos,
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
