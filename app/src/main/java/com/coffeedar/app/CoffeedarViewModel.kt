package com.coffeedar.app

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/** Como a aba Lugares esta ordenada. */
enum class OrdemLugares(val label: String) {
    RECENTES("Recentes"),
    MAIS_VISITADOS("Mais visitados"),
    A_Z("A a Z"),
}

enum class VerdictFilter(val label: String) {
    TODOS("Todos"),
    VOLTARIA("Voltaria"),
    TALVEZ("Talvez"),
    NAO_VOLTARIA("Não voltaria"),
}

data class UiState(
    val query: String = "",
    val diarioEmGrade: Boolean = true,
    val ordem: OrdemLugares = OrdemLugares.RECENTES,
    /** O lugar do "Quero ir" que o sorteio escolheu. */
    val sorteado: String? = null,
    val filter: VerdictFilter = VerdictFilter.TODOS,
    val mensagem: String? = null,
)

data class ImportState(
    val uri: Uri,
    val autores: List<String> = emptyList(),
    val autor: String? = null,
    val candidatos: List<ImportCandidate> = emptyList(),
    val selecionados: Set<String> = emptySet(),
    val carregando: Boolean = true,
    val salvando: Boolean = false,
    val erro: String? = null,
)

class CoffeedarViewModel(app: Application) : AndroidViewModel(app) {

    private val contexto: Context = app.applicationContext

    val store = CoffeedarStore(app)

    private val preferencias = app.getSharedPreferences("coffeedar", Context.MODE_PRIVATE)

    private val _ui = MutableStateFlow(
        UiState(
            diarioEmGrade = preferencias.getBoolean("diarioEmGrade", true),
            ordem = OrdemLugares.entries.firstOrNull { it.name == preferencias.getString("ordemLugares", null) }
                ?: OrdemLugares.RECENTES,
        )
    )
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    private val _importacao = MutableStateFlow<ImportState?>(null)
    val importacao: StateFlow<ImportState?> = _importacao.asStateFlow()

    /** Mensagens cruas da conversa, pra trocar de autor sem reler o arquivo. */
    private var mensagensDaConversa: List<ChatMessage> = emptyList()

    /** Lugar que chegou compartilhado do Google Maps, esperando ser salvo. */
    private val _lugarCompartilhado = MutableStateFlow<Place?>(null)
    val lugarCompartilhado: StateFlow<Place?> = _lugarCompartilhado.asStateFlow()

    val lugares: StateFlow<List<PlaceWithVisits>> =
        combine(store.places, store.visits) { places, visits ->
            val porLugar = visits.groupBy { it.placeId }
            places.map { place ->
                PlaceWithVisits(
                    place = place,
                    visits = porLugar[place.id].orEmpty().sortedByDescending { it.visitedAt },
                )
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch {
            store.load()
            // Primeira vez com tags: cria o catalogo e da o palpite nos logs que ja existem.
            if (!store.loadTags()) {
                store.setTags(Tags.PADRAO)
                store.mudarVisitas { visita ->
                    if (visita.tags.isEmpty()) visita.copy(tags = Tags.sugerirPara(visita, Tags.PADRAO)) else visita
                }
            }
        }
    }

    // ------------------------------------------------------------- consultas

    fun lugarPorId(id: String?): PlaceWithVisits? = lugares.value.firstOrNull { it.place.id == id }

    fun visitaPorId(id: String?): Visit? = store.visits.value.firstOrNull { it.id == id }

    /** O diario: cada visita sua, da mais nova pra mais velha. */
    fun diarioVisivel(todos: List<PlaceWithVisits>, state: UiState): List<Log> =
        todos.flatMap { lugar -> lugar.visits.map { Log(visit = it, place = lugar.place) } }
            .filter { it.matches(state.query) }
            .filter { log ->
                when (state.filter) {
                    VerdictFilter.TODOS -> true
                    VerdictFilter.VOLTARIA -> log.visit.verdictEnum == Verdict.VOLTARIA
                    VerdictFilter.TALVEZ -> log.visit.verdictEnum == Verdict.TALVEZ
                    VerdictFilter.NAO_VOLTARIA -> log.visit.verdictEnum == Verdict.NAO_VOLTARIA
                }
            }
            .sortedByDescending { it.visit.visitedAt }

    /** Lugares onde eu ja fui (ou que nao sao so um desejo), na ordem escolhida. */
    fun lugaresVisitados(todos: List<PlaceWithVisits>, ordem: OrdemLugares, busca: String): List<PlaceWithVisits> {
        val lista = todos.filter { it.visitCount > 0 || !it.place.wish }.filter { it.matches(busca) }
        return when (ordem) {
            OrdemLugares.RECENTES -> lista.sortedByDescending { it.ultimaVisita?.visitedAt ?: it.place.createdAt }
            OrdemLugares.MAIS_VISITADOS -> lista.sortedWith(
                compareByDescending<PlaceWithVisits> { it.visitCount }
                    .thenByDescending { it.ultimaVisita?.visitedAt ?: it.place.createdAt }
            )
            OrdemLugares.A_Z -> lista.sortedBy { chaveDoNome(it.place.name).ifBlank { "zzzz" } }
        }
    }

    /** A lista "Quero ir": lugares marcados e ainda sem nenhuma visita. */
    fun queroIr(todos: List<PlaceWithVisits>, busca: String = ""): List<PlaceWithVisits> =
        todos.filter { it.place.wish && it.visitCount == 0 }
            .filter { it.matches(busca) }
            .sortedByDescending { it.place.createdAt }

    /**
     * Sorteia um lugar do Quero ir. Os mais antigos na lista pesam mais,
     * e nunca repete o que acabou de sair (se houver outro).
     */
    fun sortear() {
        val candidatos = queroIr(lugares.value).map { it.place }
        if (candidatos.isEmpty()) {
            _ui.value = _ui.value.copy(sorteado = null)
            return
        }
        val atual = _ui.value.sorteado
        val opcoes = candidatos.filter { it.id != atual }.ifEmpty { candidatos }
        val agora = System.currentTimeMillis()
        val pesos = opcoes.map { 1.0 + ((agora - it.createdAt).coerceAtLeast(0L) / 86_400_000.0) / 14.0 }
        var alvo = Math.random() * pesos.sum()
        var escolhido = opcoes.last()
        for (i in opcoes.indices) {
            alvo -= pesos[i]
            if (alvo <= 0) {
                escolhido = opcoes[i]
                break
            }
        }
        _ui.value = _ui.value.copy(sorteado = escolhido.id)
    }

    /** Lugares que ja existem, pra escolher na hora de registrar uma visita. */
    fun lugaresParaEscolher(): List<Place> = lugares.value.map { it.place }.sortedBy { it.name }

    // --------------------------------------------------------------- filtros

    fun onQueryChange(value: String) {
        _ui.value = _ui.value.copy(query = value)
    }

    fun onModoDoDiario(emGrade: Boolean) {
        preferencias.edit().putBoolean("diarioEmGrade", emGrade).apply()
        _ui.value = _ui.value.copy(diarioEmGrade = emGrade)
    }

    fun onOrdemChange(ordem: OrdemLugares) {
        preferencias.edit().putString("ordemLugares", ordem.name).apply()
        _ui.value = _ui.value.copy(ordem = ordem)
    }

    fun onFilterChange(value: VerdictFilter) {
        _ui.value = _ui.value.copy(filter = value)
    }

    fun mostrarMensagem(texto: String?) {
        _ui.value = _ui.value.copy(mensagem = texto)
    }

    // ------------------------------------------------------------------ tags

    val tags: StateFlow<List<String>> get() = store.tags

    /** Cria a tag (se ainda nao existir) e devolve o nome que ficou valendo. */
    fun criarTag(nome: String, onDone: (String) -> Unit = {}) {
        val limpo = nome.trim().replace(Regex("\\s+"), " ")
        if (limpo.isBlank()) return
        viewModelScope.launch {
            val existente = store.tags.value.firstOrNull { Tags.mesma(it, limpo) }
            if (existente == null) store.setTags(store.tags.value + limpo)
            onDone(existente ?: limpo)
        }
    }

    /** Renomeia. Se o nome novo ja for de outra tag, as duas viram uma so. */
    fun renomearTag(antiga: String, nova: String) {
        val limpo = nova.trim().replace(Regex("\\s+"), " ")
        if (limpo.isBlank() || limpo == antiga) return
        viewModelScope.launch {
            val outra = store.tags.value.firstOrNull { it != antiga && Tags.mesma(it, limpo) }
            val destino = outra ?: limpo
            val catalogo = if (outra != null) {
                store.tags.value.filterNot { it == antiga }
            } else {
                store.tags.value.map { if (it == antiga) limpo else it }
            }
            store.setTags(catalogo)
            store.mudarVisitas { visita ->
                if (antiga in visita.tags) {
                    visita.copy(tags = visita.tags.map { if (it == antiga) destino else it }.distinct())
                } else {
                    visita
                }
            }
            mostrarMensagem(if (outra != null) "\"$antiga\" foi juntada com \"$destino\"" else "Tag renomeada")
        }
    }

    fun excluirTag(nome: String) {
        viewModelScope.launch {
            store.setTags(store.tags.value.filterNot { it == nome })
            store.mudarVisitas { visita ->
                if (nome in visita.tags) visita.copy(tags = visita.tags - nome) else visita
            }
            mostrarMensagem("Tag \"$nome\" excluída")
        }
    }

    /** Da o palpite de tags pros logs que ainda nao tem nenhuma. */
    fun preencherTags() {
        viewModelScope.launch {
            val catalogo = store.tags.value
            val quantos = store.mudarVisitas { visita ->
                if (visita.tags.isEmpty()) visita.copy(tags = Tags.sugerirPara(visita, catalogo)) else visita
            }
            mostrarMensagem(
                if (quantos > 0) "$quantos log(s) ganharam tags" else "Nenhum log sem tag pra preencher"
            )
        }
    }

    // ---------------------------------------------------------------- gravar

    fun salvarLugar(place: Place, onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            store.upsertPlace(place)
            onDone(place.id)
        }
    }

    /**
     * Salva o log. Se ele mudou de lugar, [lugarAnterior] e de onde ele saiu:
     * um lugar sem nome que ficar vazio some sozinho.
     */
    fun salvarVisita(
        visit: Visit,
        lugarAnterior: String? = null,
        local: LocalAtual? = null,
        onDone: () -> Unit = {},
    ) {
        viewModelScope.launch {
            store.upsertVisit(visit)
            marcarLocal(visit.placeId, local)
            arrumarLugarDeOndeSaiu(lugarAnterior, visit)
            onDone()
        }
    }

    /** O "Estou aqui agora" do log: so preenche lugar que ainda nao tem localizacao. */
    private suspend fun marcarLocal(placeId: String, local: LocalAtual?) {
        if (local == null) return
        val lugar = store.places.value.firstOrNull { it.id == placeId } ?: return
        if (lugar.hasLocation) return
        store.upsertPlace(
            lugar.copy(
                lat = local.lat,
                lng = local.lng,
                address = lugar.address.ifBlank { local.address },
            )
        )
    }

    private suspend fun arrumarLugarDeOndeSaiu(lugarAnterior: String?, visit: Visit) {
        if (lugarAnterior.isNullOrBlank() || lugarAnterior == visit.placeId) return
        val antigo = store.places.value.firstOrNull { it.id == lugarAnterior } ?: return
        val sobrou = store.visits.value.any { it.placeId == antigo.id }
        when {
            // So some sozinho se estiver sem nome, vazio e fora do Quero ir.
            antigo.name.isBlank() && !sobrou && !antigo.wish -> store.deletePlace(antigo)
            // A capa era uma foto do log que foi embora.
            antigo.cover.isNotBlank() && antigo.cover in visit.photos ->
                store.upsertPlace(antigo.copy(cover = ""))
        }
    }

    /** Cria o lugar e a primeira visita de uma vez. */
    fun salvarLugarComVisita(place: Place, visit: Visit, onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            store.upsertPlace(place.copy(wish = false))
            store.upsertVisit(visit.copy(placeId = place.id))
            onDone(place.id)
        }
    }

    /** Salva uma visita num lugar escolhido pelo nome: cria o lugar se ele nao existir. */
    fun salvarVisitaNoLugarChamado(
        nome: String,
        categoria: String,
        visit: Visit,
        lugarAnterior: String? = null,
        local: LocalAtual? = null,
        onDone: (String) -> Unit = {},
    ) {
        viewModelScope.launch {
            val id = garantirLugar(nome, categoria)
            val salva = visit.copy(placeId = id)
            store.upsertVisit(salva)
            marcarLocal(id, local)
            arrumarLugarDeOndeSaiu(lugarAnterior, salva)
            onDone(id)
        }
    }

    /**
     * Dois logs que sao a mesma ida viram um so: [fica] recebe as fotos, o pedido
     * e as anotacoes de [some], na ordem em que aconteceram.
     */
    fun juntarLogs(fica: Visit, some: Visit) {
        viewModelScope.launch {
            val (primeiro, segundo) = if (fica.visitedAt <= some.visitedAt) fica to some else some to fica
            fun juntar(a: String, b: String, separador: String): String =
                listOf(a.trim(), b.trim()).filter { it.isNotBlank() }.distinct().joinToString(separador)

            val junto = fica.copy(
                ordered = juntar(primeiro.ordered, segundo.ordered, ", "),
                notes = juntar(primeiro.notes, segundo.notes, "\n"),
                photos = (primeiro.photos + segundo.photos).distinct(),
                rating = maxOf(fica.rating, some.rating),
                price = fica.price.ifBlank { some.price },
                tags = (primeiro.tags + segundo.tags).distinct(),
                visitedAt = primeiro.visitedAt,
                createdAt = minOf(fica.createdAt, some.createdAt),
            )
            store.juntarVisitas(nova = junto, removerId = some.id)
            mostrarMensagem("Logs juntados")
        }
    }

    fun excluirLugar(place: Place, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            store.deletePlace(place)
            mostrarMensagem("Lugar excluido")
            onDone()
        }
    }

    fun excluirVisita(visit: Visit, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            store.deleteVisit(visit)
            mostrarMensagem("Visita excluida")
            onDone()
        }
    }

    /** Procura um lugar pelo nome; se nao achar, cria. Devolve o id. */
    suspend fun garantirLugar(nome: String, categoria: String = "Cafeteria"): String {
        val chave = chaveDoNome(nome)
        val existente = store.places.value.firstOrNull { chaveDoNome(it.name) == chave && chave.isNotBlank() }
        if (existente != null) return existente.id
        val novo = Place(name = nome, category = categoria)
        store.upsertPlace(novo)
        return novo.id
    }

    // ----------------------------------------------------------------- fotos

    fun importarFoto(uri: Uri, onSaved: (String) -> Unit) {
        viewModelScope.launch {
            val nome = store.importPhoto(uri)
            if (nome != null) onSaved(nome) else mostrarMensagem("Nao consegui salvar essa foto")
        }
    }

    fun descartarFoto(nome: String) {
        viewModelScope.launch { store.deleteOrphanPhoto(nome) }
    }

    // --------------------------------------------- lugar vindo do Google Maps

    /** Recebe o texto compartilhado pelo Google Maps e deixa um lugar pronto pra salvar. */
    fun receberCompartilhamento(texto: String?, assunto: String?) {
        val lugar = MapsShare.parse(texto, assunto) ?: return
        // Se eu ja tenho um lugar com esse nome, completo ele em vez de criar
        // um segundo "Dona" so porque veio do mapa.
        val chave = chaveDoNome(lugar.name)
        val existente = store.places.value
            .firstOrNull { chave.isNotBlank() && chaveDoNome(it.name) == chave }

        _lugarCompartilhado.value = if (existente == null) {
            lugar
        } else {
            existente.copy(
                address = lugar.address.ifBlank { existente.address },
                lat = lugar.lat ?: existente.lat,
                lng = lugar.lng ?: existente.lng,
                mapsUrl = lugar.mapsUrl.ifBlank { existente.mapsUrl },
            )
        }
        _completandoLugarExistente.value = existente != null
    }

    private val _completandoLugarExistente = MutableStateFlow(false)
    val completandoLugarExistente: StateFlow<Boolean> = _completandoLugarExistente.asStateFlow()

    fun limparCompartilhamento() {
        _lugarCompartilhado.value = null
        _completandoLugarExistente.value = false
    }

    // ----------------------------------------------- importar conversa do zap

    fun abrirConversa(uri: Uri) {
        _importacao.value = ImportState(uri = uri)
        viewModelScope.launch {
            val conteudo = WhatsAppImport.readChatText(contexto, uri)
            if (conteudo.isNullOrBlank()) {
                _importacao.value = ImportState(
                    uri = uri,
                    carregando = false,
                    erro = "Nao achei a conversa nesse arquivo. Exporte de novo pelo WhatsApp " +
                        "(Exportar conversa > Incluir midia) e escolha o .zip ou o .txt.",
                )
                return@launch
            }

            val mensagens = WhatsAppImport.parse(conteudo)
            mensagensDaConversa = mensagens

            if (mensagens.isEmpty()) {
                _importacao.value = ImportState(
                    uri = uri,
                    carregando = false,
                    erro = "Esse arquivo nao parece uma conversa exportada do WhatsApp.",
                )
                return@launch
            }

            val autor = WhatsAppImport.autorProvavel(mensagens)
            val candidatos = WhatsAppImport.candidatos(mensagens, autor)
            _importacao.value = ImportState(
                uri = uri,
                autores = WhatsAppImport.autores(mensagens),
                autor = autor,
                candidatos = candidatos,
                selecionados = candidatos.map { it.key }.toSet(),
                carregando = false,
            )
        }
    }

    fun trocarAutor(autor: String?) {
        val atual = _importacao.value ?: return
        val candidatos = WhatsAppImport.candidatos(mensagensDaConversa, autor)
        _importacao.value = atual.copy(
            autor = autor,
            candidatos = candidatos,
            selecionados = candidatos.map { it.key }.toSet(),
        )
    }

    fun alternarCandidato(key: String) {
        val atual = _importacao.value ?: return
        val novos = if (key in atual.selecionados) atual.selecionados - key else atual.selecionados + key
        _importacao.value = atual.copy(selecionados = novos)
    }

    fun marcarTodos(marcar: Boolean) {
        val atual = _importacao.value ?: return
        _importacao.value = atual.copy(
            selecionados = if (marcar) atual.candidatos.map { it.key }.toSet() else emptySet(),
        )
    }

    fun renomearCandidato(key: String, nome: String) {
        atualizarCandidato(key) { it.copy(place = it.place.copy(name = nome)) }
    }

    /** Alterna entre "ja fui" e "quero ir" direto na tela de revisao. */
    fun alternarDesejoCandidato(key: String) {
        atualizarCandidato(key) { it.copy(place = it.place.copy(wish = !it.place.wish)) }
    }

    private fun atualizarCandidato(key: String, bloco: (ImportCandidate) -> ImportCandidate) {
        val atual = _importacao.value ?: return
        _importacao.value = atual.copy(
            candidatos = atual.candidatos.map { if (it.key == key) bloco(it) else it },
        )
    }

    fun confirmarImportacao(onDone: () -> Unit) {
        val atual = _importacao.value ?: return
        val escolhidos = atual.candidatos.filter { it.key in atual.selecionados }
        if (escolhidos.isEmpty()) {
            mostrarMensagem("Marque pelo menos um lugar")
            return
        }

        _importacao.value = atual.copy(salvando = true)
        viewModelScope.launch {
            val fotosSalvas = WhatsAppImport.extrairFotos(
                context = contexto,
                uri = atual.uri,
                desejadas = escolhidos.flatMap { it.attachments }.toSet(),
                store = store,
            )

            // Mesmo lugar, mesmo com grafia diferente ("Dona" / "donna"): varios posts
            // viram varios logs da mesma pagina.
            val lugaresConhecidos = store.places.value.toMutableList()
            // Logs que eu ja tenho, pela data e hora exatas do post.
            val visitasPorMomento = store.visits.value.associateBy { it.visitedAt }
            val novosLugares = mutableListOf<Place>()
            val novasVisitas = mutableListOf<Visit>()
            var completados = 0

            escolhidos.sortedBy { it.visit.visitedAt }.forEach { candidato ->
                val indice = lugaresConhecidos.indexOfFirst {
                    WhatsAppImport.mesmoLugar(it.name, candidato.place.name)
                }
                val existente = lugaresConhecidos.getOrNull(indice)

                val lugar = when {
                    existente == null -> candidato.place.also {
                        // Sem nome nao da pra reaproveitar: cada um vira um lugar a parte.
                        lugaresConhecidos.add(it)
                        novosLugares.add(it)
                    }
                    // Ja conheco o lugar: se eu fui agora, ele sai do "quero ir".
                    existente.wish && !candidato.place.wish -> existente.copy(wish = false).also {
                        lugaresConhecidos[indice] = it
                        novosLugares.removeAll { antigo -> antigo.id == it.id }
                        novosLugares.add(it)
                    }
                    else -> existente
                }

                if (!candidato.place.wish) {
                    val fotos = candidato.attachments.mapNotNull { fotosSalvas[it] }
                    val jaRegistrado = visitasPorMomento[candidato.visit.visitedAt]
                    when {
                        // Post novo: vira um log novo.
                        jaRegistrado == null ->
                            novasVisitas.add(
                                candidato.visit.copy(
                                    placeId = lugar.id,
                                    photos = fotos,
                                    tags = Tags.sugerirPara(candidato.visit, store.tags.value),
                                )
                            )
                        // Eu ja tenho esse log (veio de um backup sem fotos, por exemplo):
                        // completo as fotos dele e nao encosto no que voce escreveu.
                        jaRegistrado.photos.isEmpty() && fotos.isNotEmpty() -> {
                            novasVisitas.add(jaRegistrado.copy(photos = fotos))
                            completados++
                        }
                        // Ja importei isso antes: nao duplica.
                        else -> Unit
                    }
                }
            }

            store.upsertAll(novosLugares, novasVisitas)

            // Fotos extraidas que nao foram usadas (posts pulados) nao ficam ocupando espaco.
            val usadas = novasVisitas.flatMap { it.photos }.toSet()
            fotosSalvas.values.filterNot { it in usadas }.forEach { store.deleteOrphanPhoto(it) }

            val querIr = escolhidos.count { it.place.wish }
            _importacao.value = null
            mensagensDaConversa = emptyList()
            val novos = novasVisitas.size - completados
            mostrarMensagem(
                buildString {
                    append("$novos log(s) importado(s)")
                    if (completados > 0) append(", $completados ganharam as fotos de volta")
                    if (querIr > 0) append(" e $querIr na lista Quero ir")
                }
            )
            onDone()
        }
    }

    fun cancelarImportacao() {
        _importacao.value = null
        mensagensDaConversa = emptyList()
    }

    // --------------------------------------------------------------- backup

    fun exportarBackup(onReady: (File) -> Unit) {
        viewModelScope.launch {
            val file = store.exportBackup()
            if (file != null) onReady(file) else mostrarMensagem("Nao consegui gerar o backup")
        }
    }

    fun importarBackup(uri: Uri) {
        viewModelScope.launch {
            val total = store.importBackup(uri)
            mostrarMensagem(if (total > 0) "$total lugar(es) importado(s)" else "Nada novo nesse arquivo")
        }
    }
}
