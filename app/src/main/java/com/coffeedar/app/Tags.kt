package com.coffeedar.app

import java.text.Normalizer
import java.util.Locale

/** As tags de pedido: o catalogo inicial e o palpite a partir do texto do log. */
object Tags {

    val PADRAO = listOf(
        "Espresso", "Coado", "Espresso tônica", "Cold brew", "Cappuccino", "Latte", "Gelado", "Drink",
        "Pão de queijo", "Bolo", "Croissant", "Tostada", "Brownie", "Cookie", "Cinnamon roll",
        "Sanduíche", "Cheesecake",
    )

    /** Outros jeitos de escrever (ja sem acento) as tags do catalogo inicial. */
    private val SINONIMOS = mapOf(
        "espresso" to listOf("expresso", "espesso", "esspresso", "expreso", "espreso"),
        "espresso tonica" to listOf("expresso tonica", "espesso tonica", "tonica"),
        "cold brew" to listOf("cold", "coldbrew"),
        "cappuccino" to listOf("capuccino", "cappucino", "capucino"),
        "gelado" to listOf("gelada"),
        "drink" to listOf("cachaca", "kahlua", "gin"),
        "tostada" to listOf("toast", "torrada"),
        "sanduiche" to listOf("sanduba", "misto quente"),
        "cookie" to listOf("cookies"),
        "bolo" to listOf("bolinho"),
        "pao de queijo" to listOf("paes de queijo", "pdq"),
    )

    /** Minusculo, sem acento, so letras e numeros separados por um espaco. */
    fun normal(texto: String): String =
        Normalizer.normalize(texto.lowercase(Locale.getDefault()), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    fun mesma(a: String, b: String): Boolean = normal(a) == normal(b)

    /**
     * Quais tags do [catalogo] aparecem no [texto]. O termo mais comprido vence:
     * "espresso tonica" vira so Espresso tonica, sem marcar Espresso junto.
     */
    fun sugerir(texto: String, catalogo: List<String>): List<String> {
        var resto = " " + normal(texto) + " "
        if (resto.isBlank()) return emptyList()

        val termos = catalogo.flatMap { tag ->
            val base = normal(tag)
            (listOf(base) + SINONIMOS[base].orEmpty()).filter { it.isNotBlank() }.map { it to tag }
        }.sortedByDescending { it.first.length }

        val achadas = linkedSetOf<String>()
        termos.forEach { (termo, tag) ->
            val alvo = " $termo "
            if (resto.contains(alvo)) {
                achadas.add(tag)
                resto = resto.replace(alvo, "  ")
            }
        }
        // Na ordem do catalogo, pra ficar sempre igual.
        return catalogo.filter { it in achadas }
    }

    fun sugerirPara(visit: Visit, catalogo: List<String>): List<String> =
        sugerir(visit.ordered + " . " + visit.notes, catalogo)
}
