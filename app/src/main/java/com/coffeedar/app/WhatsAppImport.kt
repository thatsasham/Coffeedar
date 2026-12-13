package com.coffeedar.app

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStream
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

/** Um candidato a virar visita: as mensagens de um "post" agrupadas. */
data class ImportCandidate(
    val key: String = UUID.randomUUID().toString(),
    val sender: String,
    val rawText: String,
    /** Nomes dos arquivos de imagem dentro do zip. */
    val attachments: List<String>,
    val suggestion: Visit,
)

object WhatsAppImport {

    private const val MARCAS = "‎‏‪‬ "

    // 06/09/2026 20:31 - Fulano: mensagem   (Android)
    private val LINHA_ANDROID = Regex(
        """^(\d{1,2}/\d{1,2}/\d{2,4}),?\s+(\d{1,2}:\d{2}(?::\d{2})?)(?:\s?([APap])\.?[Mm]\.?)?\s+-\s+(.*)$"""
    )

    // [06/09/2026 20:31:05] Fulano: mensagem   (iOS)
    private val LINHA_IOS = Regex(
        """^\[(\d{1,2}/\d{1,2}/\d{2,4}),?\s+(\d{1,2}:\d{2}(?::\d{2})?)(?:\s?([APap])\.?[Mm]\.?)?\]\s+(.*)$"""
    )

    private val ANEXO_ANDROID = Regex(
        """^(.+?)\s*\((?:arquivo anexado|file attached|anexado|attached)\)\s*$""",
        RegexOption.IGNORE_CASE,
    )

    private val ANEXO_IOS = Regex(
        """<(?:anexado|attached):\s*(.+?)>""",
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
            input.read(assinatura) == 2 && assinatura[0] == 'P'.code.toByte() && assinatura[1] == 'K'.code.toByte()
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
        store: VisitStore,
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
            val linha = linhaCrua.trim(*MARCAS.toCharArray()).trimEnd('\r')
            val casamento = LINHA_ANDROID.matchEntire(linha) ?: LINHA_IOS.matchEntire(linha)

            if (casamento == null) {
                // Continuacao da mensagem anterior (mensagem de varias linhas).
                if (atual != null && linha.isNotBlank()) {
                    atual = atual!!.copy(text = (atual!!.text + "\n" + linha).trim())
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
                text = textoLimpo,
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
            return casamento.groupValues[1].trim() to limpo
        }
        ANEXO_IOS.find(texto)?.let { casamento ->
            val limpo = texto.removeRange(casamento.range).trim()
            return casamento.groupValues[1].trim() to limpo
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
     * Agrupa as mensagens de [autor] em posts: uma foto (ou um texto depois de uma
     * pausa) comeca um post, e o que vem logo em seguida entra no mesmo post.
     */
    fun candidatos(mensagens: List<ChatMessage>, autor: String?): List<ImportCandidate> {
        val doAutor = mensagens.filter { autor == null || it.sender == autor }
        val grupos = mutableListOf<MutableList<ChatMessage>>()

        doAutor.forEach { msg ->
            val ultimo = grupos.lastOrNull()
            val ultimaMsg = ultimo?.lastOrNull()
            val novoPost = ultimaMsg == null ||
                msg.timestamp - ultimaMsg.timestamp > JANELA_MS ||
                (msg.attachment != null && ultimo!!.any { it.attachment != null } && ultimo.any { it.text.isNotBlank() })

            if (ultimo == null || novoPost) {
                grupos.add(mutableListOf(msg))
            } else {
                ultimo.add(msg)
            }
        }

        return grupos.mapNotNull { grupo ->
            val anexos = grupo.mapNotNull { it.attachment }
            val texto = grupo.mapNotNull { it.text.takeIf { t -> t.isNotBlank() && !ehRuido(t) } }
                .joinToString("\n")
                .trim()

            if (anexos.isEmpty() && texto.length < 4) return@mapNotNull null

            ImportCandidate(
                sender = grupo.first().sender,
                rawText = texto,
                attachments = anexos,
                suggestion = montarVisita(texto, grupo.first().timestamp),
            )
        }
    }

    private val RUIDOS = listOf(
        "mensagem apagada", "message deleted", "midia oculta", "mídia oculta",
        "media omitted", "esta mensagem foi apagada", "figurinha omitida",
        "audio ocultado", "áudio ocultado", "null",
    )

    private fun ehRuido(texto: String): Boolean {
        val t = texto.lowercase(Locale.getDefault()).trim(*"<>‎ ".toCharArray())
        return RUIDOS.any { t == it || t.contains(it) } || t.startsWith("http") && t.length < 40
    }

    // ------------------------------------------------------------ heuristicas

    private val PEDIDO = Regex(
        """(?:pedi|pedimos|tomei|tomamos|comi|comemos|provei|mandei ver)\s*:?\s*(.{3,80}?)(?:[.!?\n]|$)""",
        RegexOption.IGNORE_CASE,
    )
    private val NOTA_BARRA = Regex("""\b(\d{1,2})\s*/\s*(5|10)\b""")
    private val NOTA_PALAVRA = Regex("""\bnota\s*:?\s*(\d{1,2})""", RegexOption.IGNORE_CASE)
    private val PRECO = Regex("""R\$\s?\d{1,4}(?:[.,]\d{2})?""", RegexOption.IGNORE_CASE)

    private val NAO_VOLTO = listOf(
        "não volto", "nao volto", "não voltaria", "nao voltaria", "nunca mais",
        "não vale", "nao vale", "não recomendo", "nao recomendo", "decepção", "decepcao",
    )
    private val VOLTO = listOf(
        "volto sempre", "voltaria", "vou voltar", "quero voltar", "virei fã", "virei fa",
        "melhor café", "melhor cafe", "amei", "apaixonada", "recomendo", "favorito", "favorita",
    )

    private val CATEGORIAS_PALAVRAS = mapOf(
        "padaria" to "Padaria",
        "panificadora" to "Padaria",
        "confeitaria" to "Doceria",
        "doceria" to "Doceria",
        "docer" to "Doceria",
        "restaurante" to "Restaurante",
        "bistr" to "Restaurante",
        "bar " to "Bar",
        "boteco" to "Bar",
        "cafeteria" to "Cafeteria",
        "coffee" to "Cafeteria",
        "café" to "Cafeteria",
        "cafe" to "Cafeteria",
    )

    fun montarVisita(texto: String, timestamp: Long): Visit {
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

        val categoria = CATEGORIAS_PALAVRAS.entries
            .firstOrNull { minusculo.contains(it.key) }
            ?.value
            ?: "Cafeteria"

        return Visit(
            placeName = nomeProvavel(texto),
            category = categoria,
            ordered = PEDIDO.find(texto)?.groupValues?.get(1)?.trim()?.trim(',', '.', ';')?.take(80).orEmpty(),
            rating = nota.coerceIn(0, 5),
            price = PRECO.find(texto)?.value.orEmpty(),
            notes = texto,
            verdict = veredito.name,
            visitedAt = timestamp,
        )
    }

    /** O nome do lugar costuma ser a primeira linha curta do post. */
    fun nomeProvavel(texto: String): String {
        val primeira = texto.lineSequence()
            .map { it.trim().trim(*"-–—•*: ".toCharArray()) }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
            .let { semEmoji(it) }

        if (primeira.isBlank()) return ""
        if (primeira.length <= 48) return primeira

        // Linha longa: fica com o comeco ate a primeira pontuacao.
        val corte = primeira.indexOfFirst { it in charArrayOf('.', ',', '!', '?', '-', ':', ';') }
        val pedaco = if (corte in 3..48) primeira.substring(0, corte) else primeira.take(48)
        return pedaco.trim()
    }

    private fun semEmoji(texto: String): String =
        texto.filter { it.isLetterOrDigit() || it.isWhitespace() || it in "&'’.,-_/()#+ºª" }
            .replace(Regex("\\s+"), " ")
            .trim()

    fun lerTexto(input: InputStream): String =
        BufferedReader(input.reader()).use { it.readText() }
}
