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
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class Backup(
    val places: List<Place> = emptyList(),
    val visits: List<Visit> = emptyList(),
    /** O catalogo de tags. Nulo = backup de antes das tags existirem. */
    val tags: List<String>? = null,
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
    private val tagsFile: File get() = File(context.filesDir, "tags.json")

    val photosDir: File
        get() = File(context.filesDir, "fotos").apply { if (!exists()) mkdirs() }

    private val _places = MutableStateFlow<List<Place>>(emptyList())
    val places: StateFlow<List<Place>> = _places.asStateFlow()

    private val _visits = MutableStateFlow<List<Visit>>(emptyList())
    val visits: StateFlow<List<Visit>> = _visits.asStateFlow()

    private val _tags = MutableStateFlow<List<String>>(emptyList())
    val tags: StateFlow<List<String>> = _tags.asStateFlow()

    /** Le o catalogo de tags. Devolve false se ele ainda nao existe (primeira vez). */
    suspend fun loadTags(): Boolean = withContext(Dispatchers.IO) {
        val lidas = runCatching {
            if (tagsFile.exists()) json.decodeFromString<List<String>>(tagsFile.readText()) else null
        }.getOrNull()
        if (lidas != null) _tags.value = lidas
        lidas != null
    }

    suspend fun setTags(tags: List<String>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            _tags.value = tags
            escreverAtomico(tagsFile, json.encodeToString(tags))
        }
    }

    /** Passa todas as visitas por [mudar] e grava so se alguma mudou. Devolve quantas mudaram. */
    suspend fun mudarVisitas(mudar: (Visit) -> Visit): Int {
        var mudadas = 0
        val novas = _visits.value.map { antiga ->
            val nova = mudar(antiga)
            if (nova != antiga) mudadas++
            nova
        }
        if (mudadas > 0) gravar(_places.value, novas)
        return mudadas
    }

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

    /** Troca [nova] no lugar e tira [removerId] da lista, sem apagar foto nenhuma. */
    suspend fun juntarVisitas(nova: Visit, removerId: String) {
        gravar(
            _places.value,
            _visits.value.filterNot { it.id == removerId }.map { if (it.id == nova.id) nova else it },
        )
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

    /**
     * O backup e um .zip com o JSON e a pasta de fotos dentro.
     * (A versao antiga exportava so o JSON, sem as fotos — e por isso que
     * reinstalar o app custava as imagens. Agora vai tudo junto.)
     */
    suspend fun exportBackup(): File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "backups").apply { if (!exists()) mkdirs() }
            val file = File(dir, "coffeedar-backup.zip")
            val dados = json.encodeToString(Backup(_places.value, _visits.value, _tags.value))

            ZipOutputStream(file.outputStream().buffered()).use { zip ->
                zip.putNextEntry(ZipEntry(NOME_DO_JSON))
                zip.write(dados.toByteArray())
                zip.closeEntry()

                val usadas = _visits.value.flatMap { it.photos }.toSet() +
                    _places.value.map { it.cover }.filter { it.isNotBlank() }
                usadas.forEach { nome ->
                    val foto = photoFile(nome)
                    if (foto.exists()) {
                        zip.putNextEntry(ZipEntry("fotos/$nome"))
                        foto.inputStream().use { entrada -> entrada.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }
            file
        }.getOrNull()
    }

    /** Aceita o .zip novo (com fotos), o JSON novo e tambem o formato antigo. */
    suspend fun importBackup(uri: Uri): Int {
        val bytes = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()
        } ?: return 0

        val texto = if (pareceZip(bytes)) {
            withContext(Dispatchers.IO) { extrairDoZip(bytes) }
        } else {
            runCatching { bytes.decodeToString() }.getOrNull()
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
        val tagsDoBackup = backup.tags
        if (tagsDoBackup != null) {
            // Junta o catalogo do backup com o daqui, sem repetir.
            val juntas = _tags.value + tagsDoBackup.filter { nova -> _tags.value.none { Tags.mesma(it, nova) } }
            if (juntas != _tags.value) setTags(juntas)
        }
        val novasVisitas = backup.visits.filterNot { it.id in idsVisitas }.map { visita ->
            // Backup de antes das tags: o app da o palpite pelo texto.
            if (tagsDoBackup == null && visita.tags.isEmpty()) {
                visita.copy(tags = Tags.sugerirPara(visita, _tags.value))
            } else {
                visita
            }
        }

        if (novosLugares.isEmpty() && novasVisitas.isEmpty()) return 0
        upsertAll(novosLugares, novasVisitas)
        return novosLugares.size
    }

    private fun pareceZip(bytes: ByteArray): Boolean =
        bytes.size > 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()

    /** Tira o JSON do zip e devolve as fotos pra pasta do app, no caminho. */
    private fun extrairDoZip(bytes: ByteArray): String? {
        var dados: String? = null
        runCatching {
            ZipInputStream(bytes.inputStream().buffered()).use { zip ->
                var entrada = zip.nextEntry
                while (entrada != null) {
                    val nome = entrada.name
                    when {
                        entrada.isDirectory -> Unit
                        nome.endsWith(NOME_DO_JSON) -> dados = zip.readBytes().decodeToString()
                        nome.substringBeforeLast('/', "").endsWith("fotos") -> {
                            val simples = nome.substringAfterLast('/')
                            val destino = photoFile(simples)
                            if (simples.isNotBlank() && !destino.exists()) {
                                destino.outputStream().use { saida -> zip.copyTo(saida) }
                            }
                        }
                    }
                    zip.closeEntry()
                    entrada = zip.nextEntry
                }
            }
        }
        return dados
    }

    private companion object {
        const val NOME_DO_JSON = "coffeedar.json"
    }
}
