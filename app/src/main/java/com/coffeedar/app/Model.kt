package com.coffeedar.app

import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** O veredito: eu volto nesse lugar ou nao? */
enum class Verdict(val label: String, val emoji: String) {
    VOLTARIA("Voltaria", "💚"),
    TALVEZ("Talvez", "💛"),
    NAO_VOLTARIA("Nao voltaria", "❤️");

    companion object {
        fun from(name: String?): Verdict =
            entries.firstOrNull { it.name == name } ?: TALVEZ
    }
}

val CATEGORIAS = listOf("Cafeteria", "Padaria", "Restaurante", "Bar", "Doceria", "Outro")

@Serializable
data class Visit(
    val id: String = UUID.randomUUID().toString(),
    val placeName: String = "",
    val category: String = "Cafeteria",
    val address: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
    /** O que eu pedi. */
    val ordered: String = "",
    /** Nota de 1 a 5; 0 = sem nota. */
    val rating: Int = 0,
    val price: String = "",
    /** O que eu achei. */
    val notes: String = "",
    val verdict: String = Verdict.TALVEZ.name,
    /** Nomes de arquivo dentro de filesDir/fotos. */
    val photos: List<String> = emptyList(),
    val visitedAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
) {
    val verdictEnum: Verdict get() = Verdict.from(verdict)

    val hasLocation: Boolean get() = lat != null && lng != null

    fun matches(query: String): Boolean {
        if (query.isBlank()) return true
        val q = query.trim().lowercase(Locale.getDefault())
        return listOf(placeName, category, address, ordered, notes)
            .any { it.lowercase(Locale.getDefault()).contains(q) }
    }
}

private val dayFormat = SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR"))
private val longFormat = SimpleDateFormat("dd 'de' MMMM 'de' yyyy", Locale("pt", "BR"))

fun Long.asShortDate(): String = dayFormat.format(Date(this))

fun Long.asLongDate(): String = longFormat.format(Date(this))
