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
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * Guarda as visitas num unico arquivo JSON dentro do armazenamento privado do app,
 * e as fotos em filesDir/fotos. Tudo offline: nada sai do celular.
 */
class VisitStore(private val context: Context) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val mutex = Mutex()

    private val dataFile: File get() = File(context.filesDir, "visitas.json")

    val photosDir: File
        get() = File(context.filesDir, "fotos").apply { if (!exists()) mkdirs() }

    private val _visits = MutableStateFlow<List<Visit>>(emptyList())
    val visits: StateFlow<List<Visit>> = _visits.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        val loaded = runCatching {
            if (dataFile.exists()) json.decodeFromString<List<Visit>>(dataFile.readText()) else emptyList()
        }.getOrDefault(emptyList())
        _visits.value = loaded.sortedByDescending { it.visitedAt }
    }

    private suspend fun persist(list: List<Visit>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val sorted = list.sortedByDescending { it.visitedAt }
            _visits.value = sorted
            runCatching {
                val tmp = File(context.filesDir, "visitas.json.tmp")
                tmp.writeText(json.encodeToString(sorted))
                if (dataFile.exists()) dataFile.delete()
                tmp.renameTo(dataFile)
            }
        }
    }

    suspend fun upsert(visit: Visit) {
        val current = _visits.value.toMutableList()
        val index = current.indexOfFirst { it.id == visit.id }
        if (index >= 0) current[index] = visit else current.add(visit)
        persist(current)
    }

    suspend fun delete(visit: Visit) {
        withContext(Dispatchers.IO) {
            visit.photos.forEach { runCatching { File(photosDir, it).delete() } }
        }
        persist(_visits.value.filterNot { it.id == visit.id })
    }

    fun photoFile(name: String): File = File(photosDir, name)

    /** Novo arquivo vazio para a camera escrever. Devolve o nome dele. */
    fun newPhotoName(): String = "foto_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg"

    /** Copia uma imagem da galeria para dentro do app. */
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

    /** Gera um arquivo de backup (JSON) pronto para compartilhar. */
    suspend fun exportBackup(): File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "backups").apply { if (!exists()) mkdirs() }
            val file = File(dir, "coffeedar-backup.json")
            file.writeText(json.encodeToString(_visits.value))
            file
        }.getOrNull()
    }

    /** Importa um backup, mantendo o que ja existe (sem duplicar ids). */
    suspend fun importBackup(uri: Uri): Int = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                ?: return@runCatching 0
            val incoming = json.decodeFromString<List<Visit>>(text)
            val existing = _visits.value
            val existingIds = existing.map { it.id }.toSet()
            val novos = incoming.filterNot { it.id in existingIds }
            if (novos.isNotEmpty()) persist(existing + novos)
            novos.size
        }.getOrDefault(0)
    }
}
