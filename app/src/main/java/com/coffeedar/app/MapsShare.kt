package com.coffeedar.app

import java.util.Locale

/**
 * Entende o texto que o Google Maps manda quando voce toca em "Compartilhar"
 * e escolhe o Coffeedar. Costuma vir assim:
 *
 *     Cafe do Ze
 *     R. Exemplo, 123 - Centro, Sao Paulo - SP
 *     https://maps.app.goo.gl/XXXX
 */
object MapsShare {

    private val URL = Regex("""https?://\S+""")

    private val DOMINIOS_MAPA = listOf(
        "maps.app.goo.gl", "goo.gl/maps", "google.com/maps", "maps.google",
    )

    fun parse(texto: String?, assunto: String?): Place? {
        val bruto = texto?.trim().orEmpty()
        if (bruto.isBlank() && assunto.isNullOrBlank()) return null

        val url = URL.find(bruto)?.value.orEmpty()
        val linhas = bruto
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("http") }
            .toList()

        val nome = linhas.firstOrNull()
            ?: assunto?.trim().orEmpty().ifBlank { "" }

        val endereco = linhas.drop(1)
            .filterNot { it.equals(nome, ignoreCase = true) }
            .joinToString(", ")
            .ifBlank { if (linhas.size == 1 && pareceEndereco(linhas[0])) linhas[0] else "" }

        // Compartilhamento sem nada util (so um link curto sem texto).
        if (nome.isBlank() && url.isBlank()) return null

        val (lat, lng) = coordenadas(bruto)

        return Place(
            name = if (nome.isBlank()) "Lugar do Maps" else nome.take(80),
            address = endereco.take(160),
            lat = lat,
            lng = lng,
            mapsUrl = url,
            wish = true,
        )
    }

    fun ehLinkDeMapa(texto: String?): Boolean {
        val t = texto?.lowercase(Locale.ROOT).orEmpty()
        return DOMINIOS_MAPA.any { t.contains(it) }
    }

    /** Alguns links trazem as coordenadas no proprio endereco (.../@-23.55,-46.63,17z). */
    private fun coordenadas(texto: String): Pair<Double?, Double?> {
        val casamento = Regex("""@(-?\d{1,3}\.\d+),(-?\d{1,3}\.\d+)""").find(texto)
            ?: Regex("""(?:q|query|ll)=(-?\d{1,3}\.\d+),(-?\d{1,3}\.\d+)""").find(texto)
            ?: return null to null
        val lat = casamento.groupValues[1].toDoubleOrNull()
        val lng = casamento.groupValues[2].toDoubleOrNull()
        return lat to lng
    }

    private fun pareceEndereco(linha: String): Boolean {
        val l = linha.lowercase(Locale.getDefault())
        return Regex("""\d""").containsMatchIn(l) &&
            listOf("rua", "r.", "av", "alameda", "travessa", "praca", "praça", "rod", "estrada")
                .any { l.contains(it) }
    }
}
