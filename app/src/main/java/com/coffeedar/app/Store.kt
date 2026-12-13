package com.coffeedar.app

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.util.UUID

@Serializable
data class Backup(
    val places: List<Place> = emptyList(),
    val visits: List<Visit> = emptyList(),
)

/**
 * Guarda lugares e visitas em dois arquivos JSON no armazenamento privado do app,
 * e as fotos em filesDir/fotos. Tudo offline: nada sai do celular.
 */
class CoffeedarStore(private val context: Context) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val mutex = Mutex()

    private val placesFile: File get() = File(context.filesDir, "lugares.json")
    private val visitsFile: File get() = File(context.filesDir, "visitas.json")

    val photosDir: File
        get() = File(context.filesDir, "fotos").apply { if (!exists()) mkdirs() }

    private val _places = MutableStateFlow<List<Place>>(emptyList())
    val places: StateFlow<List<Place>> = _places.asStateFlow()

    private val _visits = MutableStateFlow<List<Visit>>(emptyList())
    val visits: StateFlow<List<Visit>> = _visits.asStateFlow()

    // ------------------------------------------------------------- carregar

    suspend fun load() = withContext(Dispatchers.IO) {
        val lugares = runCatching {
            if (placesFile.exists()) json.decodeFromString<List<Place>>(placesFile.readText()) else null
        }.getOrNull()

        if (lugares != null) {
            _places.value = lugares
            _visits.value = runCatching {
                if (visitsFile.exists()) json.decodeFromString<List<Visit>>(visitsFile.readText()) else emptyList()
            }.getOrDefault(emptyList())
            return@withContext
        }

        // Sem lugares.json: ou e a primeira vez, ou os dados estao no formato antigo.
        val antigos = lerFormatoAntigo()
        if (antigos.isEmpty()) {
            _places.value = emptyList()
            _visits.value = emptyList()
            return@withContext
        }

        val (lugaresMigrados, visitasMigradas) = migrar(antigos)
        _places.value = lugaresMigrados
        _visits.value = visitasMigradas
        gravar(lugaresMigrados, visitasMigradas)
    }

    private fun lerFormatoAntigo(): List<LegacyVisit> {
        if (!visitsFile.exists()) return emptyList()
        return runCatching {
            val texto = visitsFile.readText()
            val primeiro = json.parseToJsonElement(texto).jsonArray.firstOrNull()
            if (primeiro == null || !primeiro.jsonObject.containsKey("placeName")) {
                emptyList()
            } else {
                json.decodeFromString<List<LegacyVisit>>(texto)
            }
        }.getOrDefault(emptyList())
    }

    /** Junta as visitas antigas do mesmo lugar num lugar so. */
    private fun migrar(antigos: List<LegacyVisit>): Pair<List<Place>, List<Visit>> {
        val lugaresPorChave = linkedMapOf<String, Place>()
        val visitas = mutableListOf<Visit>()

        antigos.sortedBy { it.visitedAt }.forEach { antigo ->
            val chave = chaveDoNome(antigo.placeName).ifBlank { antigo.id }
            val existente = lugaresPorChave[chave]
            val lugar = existente?.copy(
                // Completa o que faltava com o que a visita mais nova souber.
                address = existente.address.ifBlank { antigo.address },
                lat = existente.lat ?: antigo.lat,
                lng = existente.lng ?: antigo.lng,
            ) ?: Place(
                name = antigo.placeName,
                category = antigo.category,
                address = antigo.address,
                lat = antigo.lat,
                lng = antigo.lng,
                createdAt = antigo.createdAt,
            )
            lugaresPorChave[chave] = lugar

            visitas.add(
                Visit(
                    id = antigo.id,
                    placeId = lugar.id,
                    ordered = antigo.ordered,
                    rating = antigo.rating,
                    price = antigo.price,
                    notes = antigo.notes,
                    verdict = antigo.verdict,
                    photos = antigo.photos,
                    visitedAt = antigo.visitedAt,
                    createdAt = antigo.createdAt,
                )
            )
        }

        return lugaresPorChave.values.toList() to visitas
    }

    // --------------------------------------------------------------- gravar

    private suspend fun gravar(lugares: List<Place>, visitas: List<Visit>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            _places.value = lugares
            _visits.value = visitas
            escreverAtomico(placesFile, json.encodeToString(lugares))
            escreverAtomico(visitsFile, json.encodeToString(visitas))
        }
    }

    private fun escreverAtomico(destino: File, conteudo: String) {
        runCatching {
            val tmp = File(destino.parentFile, destino.name + ".tmp")
            tmp.writeText(conteudo)
            if (destino.exists()) destino.delete()
            tmp.renameTo(destino)
        }
    }

    suspend fun upsertPlace(place: Place) {
        val atuais = _places.value.toMutableList()
        val index = atuais.indexOfFirst { it.id == place.id }
        if (index >= 0) atuais[index] = place else atuais.add(place)
        gravar(atuais, _visits.value)
    }

    suspend fun upsertVisit(visit: Visit) {
        val atuais = _visits.value.toMutableList()
        val index = atuais.indexOfFirst { it.id == visit.id }
        if (index >= 0) atuais[index] = visit else atuais.add(visit)
        // Registrar uma visita tira o lugar da lista "Quero ir".
        val lugares = _places.value.map { lugar ->
            if (lugar.id == visit.placeId && lugar.wish) lugar.copy(wish = false) else lugar
        }
        gravar(lugares, atuais)
    }

    /** Grava varios de uma vez (usado pela importacao) sem reescrever o arquivo N vezes. */
    suspend fun upsertAll(lugares: List<Place>, visitas: List<Visit>) {
        val mapaLugares = _places.value.associateBy { it.id }.toMutableMap()
        lugares.forEach { mapaLugares[it.id] = it }
        val mapaVisitas = _visits.value.associateBy { it.id }.toMutableMap()
        visitas.forEach { mapaVisitas[it.id] = it }
        gravar(mapaLugares.values.toList(), mapaVisitas.values.toList())
    }

    suspend fun deleteVisit(visit: Visit) {
        withContext(Dispatchers.IO) {
            visit.photos.forEach { runCatching { File(photosDir, it).delete() } }
        }
        gravar(_places.value, _visits.value.filterNot { it.id == visit.id })
    }

    suspend fun deletePlace(place: Place) {
        val visitasDoLugar = _visits.value.filter { it.placeId == place.id }
        withContext(Dispatchers.IO) {
            visitasDoLugar.flatMap { it.photos }.forEach { runCatching { File(photosDir, it).delete() } }
        }
        gravar(
            _places.value.filterNot { it.id == place.id },
            _visits.value.filterNot { it.placeId == place.id },
        )
    }

    // ---------------------------------------------------------------- fotos

    fun photoFile(name: String): File = File(photosDir, name)

    fun newPhotoName(): String =
        "foto_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg"

    suspend fun importPhoto(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val name = newPhotoName()
            context.contentResolver.openInputStream(uri)?.use { input ->
                photoFile(name).outputStream().use { output -> input.copyTo(output) }
            } ?: return@runCatching null
            name
        }.getOrNull()
    }

    suspend fun deleteOrphanPhoto(name: String) = withContext(Dispatchers.IO) {
        runCatching { photoFile(name).delete() }
        Unit
    }

    // --------------------------------------------------------------- backup

    suspend fun exportBackup(): File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "backups").apply { if (!exists()) mkdirs() }
            val file = File(dir, "coffeedar-backup.json")
            file.writeText(json.encodeToString(Backup(_places.value, _visits.value)))
            file
        }.getOrNull()
    }

    /** Aceita o backup novo (lugares + visitas) e tambem o formato antigo. */
    suspend fun importBackup(uri: Uri): Int {
        val texto = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
            }.getOrNull()
        } ?: return 0

        val backup = runCatching { json.decodeFromString<Backup>(texto) }.getOrNull()
            ?: runCatching {
                val antigos = json.decodeFromString<List<LegacyVisit>>(texto)
                val (lugares, visitas) = migrar(antigos)
                Backup(lugares, visitas)
            }.getOrNull()
            ?: return 0

        val idsLugares = _places.value.map { it.id }.toSet()
        val idsVisitas = _visits.value.map { it.id }.toSet()
        val novosLugares = backup.places.filterNot { it.id in idsLugares }
        val novasVisitas = backup.visits.filterNot { it.id in idsVisitas }

        if (novosLugares.isEmpty() && novasVisitas.isEmpty()) return 0
        upsertAll(novosLugares, novasVisitas)
        return novosLugares.size
    }
}
