package com.coffeedar.app

import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** O veredito de uma visita: eu volto nesse lugar ou nao? */
enum class Verdict(val label: String, val emoji: String) {
    VOLTARIA("Voltaria", "💚"),
    TALVEZ("Talvez", "💛"),
    NAO_VOLTARIA("Não voltaria", "❤️");

    companion object {
        fun from(name: String?): Verdict = entries.firstOrNull { it.name == name } ?: TALVEZ
    }
}

val CATEGORIAS = listOf("Cafeteria", "Padaria", "Restaurante", "Bar", "Doceria", "Outro")

/**
 * Um lugar. Existe uma vez so, mesmo que voce va nele dez vezes.
 * Com [wish] = true ele esta na lista "Quero ir" e ainda nao tem visita nenhuma.
 */
@Serializable
data class Place(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val category: String = "Cafeteria",
    val address: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
    /** Link do Google Maps, quando o lugar chega compartilhado de la. */
    val mapsUrl: String = "",
    /** Texto livre sobre o lugar em si (nao sobre uma visita). */
    val description: String = "",
    /** Foto de capa escolhida a mao; vazio = a mais recente das visitas. */
    val cover: String = "",
    val wish: Boolean = false,
    /** Quem indicou o lugar. */
    val recommendedBy: String = "",
    /** Por que eu quero ir / o que falaram dele. */
    val wishNote: String = "",
    val createdAt: Long = System.currentTimeMillis(),
) {
    val hasLocation: Boolean get() = lat != null && lng != null

    val temComoAbrirNoMapa: Boolean
        get() = hasLocation || address.isNotBlank() || mapsUrl.isNotBlank() || name.isNotBlank()
}

/** Uma ida ao lugar: o que eu pedi dessa vez e o que eu achei. */
@Serializable
data class Visit(
    val id: String = UUID.randomUUID().toString(),
    val placeId: String = "",
    val ordered: String = "",
    /** Nota de 1 a 5; 0 = sem nota. */
    val rating: Int = 0,
    val price: String = "",
    val notes: String = "",
    val verdict: String = "TALVEZ",
    /** Nomes de arquivo dentro de filesDir/fotos. */
    val photos: List<String> = emptyList(),
    /** Tags do pedido ("Espresso", "Bolo"...), alem do texto livre. */
    val tags: List<String> = emptyList(),
    val visitedAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
) {
    val verdictEnum: Verdict get() = Verdict.from(verdict)
}

/** Um lugar junto das suas visitas, que e como as telas enxergam as coisas. */
data class PlaceWithVisits(
    val place: Place,
    val visits: List<Visit>,
) {
    val visitCount: Int get() = visits.size

    val ultimaVisita: Visit? get() = visits.maxByOrNull { it.visitedAt }

    val notaMedia: Double?
        get() = visits.filter { it.rating > 0 }
            .takeIf { it.isNotEmpty() }
            ?.let { comNota -> comNota.sumOf { it.rating }.toDouble() / comNota.size }

    /** O veredito que vale e o da visita mais recente — opiniao muda. */
    val vereditoAtual: Verdict? get() = ultimaVisita?.verdictEnum

    /** A capa escolhida a mao vence; senao, a foto mais recente das visitas. */
    val capa: String?
        get() = place.cover.takeIf { it.isNotBlank() }
            ?: visits.sortedByDescending { it.visitedAt }
                .firstNotNullOfOrNull { it.photos.firstOrNull() }

    /** Todas as fotos, da mais nova pra mais velha — pra escolher a capa. */
    val todasAsFotos: List<String>
        get() = visits.sortedByDescending { it.visitedAt }.flatMap { it.photos }

    val totalFotos: Int get() = visits.sumOf { it.photos.size }

    fun matches(query: String): Boolean {
        if (query.isBlank()) return true
        val q = query.trim().lowercase(Locale.getDefault())
        val campos = listOf(
            place.name, place.category, place.address, place.recommendedBy,
            place.wishNote, place.description,
        ) + visits.flatMap { listOf(it.ordered, it.notes) + it.tags }
        return campos.any { it.lowercase(Locale.getDefault()).contains(q) }
    }
}

/** Uma visita junto do lugar dela: e assim que o Diario enxerga as coisas. */
data class Log(
    val visit: Visit,
    val place: Place,
) {
    fun matches(query: String): Boolean {
        if (query.isBlank()) return true
        val q = query.trim().lowercase(Locale.getDefault())
        return (listOf(place.name, place.category, visit.ordered, visit.notes) + visit.tags)
            .any { it.lowercase(Locale.getDefault()).contains(q) }
    }
}

/** Formato antigo (v1), quando lugar e visita eram a mesma coisa. */
@Serializable
data class LegacyVisit(
    val id: String = UUID.randomUUID().toString(),
    val placeName: String = "",
    val category: String = "Cafeteria",
    val address: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
    val ordered: String = "",
    val rating: Int = 0,
    val price: String = "",
    val notes: String = "",
    val verdict: String = "TALVEZ",
    val photos: List<String> = emptyList(),
    val visitedAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
)

/** Nome normalizado, pra nao criar dois lugares por causa de acento ou caixa. */
fun chaveDoNome(nome: String): String =
    nome.lowercase(Locale.getDefault())
        .replace(Regex("[àáâãä]"), "a")
        .replace(Regex("[èéêë]"), "e")
        .replace(Regex("[ìíîï]"), "i")
        .replace(Regex("[òóôõö]"), "o")
        .replace(Regex("[ùúûü]"), "u")
        .replace("ç", "c")
        .replace(Regex("[^a-z0-9]"), "")

private val dayFormat = SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR"))
private val longFormat = SimpleDateFormat("dd 'de' MMMM 'de' yyyy", Locale("pt", "BR"))

fun Long.asShortDate(): String = dayFormat.format(Date(this))

fun Long.asLongDate(): String = longFormat.format(Date(this))

private val mesFormat = SimpleDateFormat("MMMM yyyy", Locale("pt", "BR"))
private val diaFormat = SimpleDateFormat("dd", Locale("pt", "BR"))
private val diaMesFormat = SimpleDateFormat("dd/MM", Locale("pt", "BR"))
private val semanaFormat = SimpleDateFormat("EEE", Locale("pt", "BR"))
private val seloFormat = SimpleDateFormat("dd MMM yyyy", Locale("pt", "BR"))

/** "dezembro 2026" — o cabecalho de mes do diario. */
fun Long.asMes(): String = mesFormat.format(Date(this))

fun Long.asDia(): String = diaFormat.format(Date(this))

fun Long.asDiaMes(): String = diaMesFormat.format(Date(this))

fun Long.asDiaDaSemana(): String = semanaFormat.format(Date(this)).replace(".", "")

/** "12 dez 2026" — o selo de data em cima da foto. */
fun Long.asSelo(): String = seloFormat.format(Date(this)).replace(".", "")

/** "há 3 dias", "há 2 meses"... */
fun Long.haQuantoTempo(agora: Long = System.currentTimeMillis()): String {
    val dias = ((agora - this) / 86_400_000L).coerceAtLeast(0L)
    return when {
        dias == 0L -> "hoje"
        dias == 1L -> "ontem"
        dias < 30 -> "há $dias dias"
        dias < 60 -> "há 1 mês"
        dias < 365 -> "há ${dias / 30} meses"
        dias < 730 -> "há 1 ano"
        else -> "há ${dias / 365} anos"
    }
}
