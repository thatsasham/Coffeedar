package com.coffeedar.app

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

enum class VerdictFilter(val label: String) {
    TODOS("Todos"),
    VOLTARIA("Voltaria"),
    TALVEZ("Talvez"),
    NAO_VOLTARIA("Nao voltaria"),
}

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

data class UiState(
    val query: String = "",
    val filter: VerdictFilter = VerdictFilter.TODOS,
    val mensagem: String? = null,
)

class VisitViewModel(app: Application) : AndroidViewModel(app) {

    private val contexto: Context = app.applicationContext

    val store = VisitStore(app)

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    private val _importacao = MutableStateFlow<ImportState?>(null)
    val importacao: StateFlow<ImportState?> = _importacao.asStateFlow()

    /** Mensagens cruas da conversa, guardadas pra poder trocar de autor sem reler o arquivo. */
    private var mensagensDaConversa: List<ChatMessage> = emptyList()

    val visits: StateFlow<List<Visit>> = store.visits

    init {
        viewModelScope.launch { store.load() }
    }

    fun visitasFiltradas(todas: List<Visit>, state: UiState): List<Visit> =
        todas.filter { it.matches(state.query) }
            .filter { visit ->
                when (state.filter) {
                    VerdictFilter.TODOS -> true
                    VerdictFilter.VOLTARIA -> visit.verdictEnum == Verdict.VOLTARIA
                    VerdictFilter.TALVEZ -> visit.verdictEnum == Verdict.TALVEZ
                    VerdictFilter.NAO_VOLTARIA -> visit.verdictEnum == Verdict.NAO_VOLTARIA
                }
            }

    fun onQueryChange(value: String) {
        _ui.value = _ui.value.copy(query = value)
    }

    fun onFilterChange(value: VerdictFilter) {
        _ui.value = _ui.value.copy(filter = value)
    }

    fun mostrarMensagem(texto: String?) {
        _ui.value = _ui.value.copy(mensagem = texto)
    }

    fun visitById(id: String?): Visit? = visits.value.firstOrNull { it.id == id }

    fun salvar(visit: Visit, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            store.upsert(visit)
            onDone()
        }
    }

    fun excluir(visit: Visit, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            store.delete(visit)
            mostrarMensagem("Visita excluida")
            onDone()
        }
    }

    fun importarFoto(uri: Uri, onSaved: (String) -> Unit) {
        viewModelScope.launch {
            val nome = store.importPhoto(uri)
            if (nome != null) onSaved(nome) else mostrarMensagem("Nao consegui salvar essa foto")
        }
    }

    fun descartarFoto(nome: String) {
        viewModelScope.launch { store.deleteOrphanPhoto(nome) }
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
                    erro = "Nao achei a conversa nesse arquivo. Exporte de novo pelo WhatsApp (Exportar conversa > Incluir midia) e escolha o .zip ou o .txt.",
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
        val atual = _importacao.value ?: return
        _importacao.value = atual.copy(
            candidatos = atual.candidatos.map { candidato ->
                if (candidato.key == key) {
                    candidato.copy(suggestion = candidato.suggestion.copy(placeName = nome))
                } else {
                    candidato
                }
            },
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

            escolhidos.sortedBy { it.suggestion.visitedAt }.forEach { candidato ->
                val fotos = candidato.attachments.mapNotNull { fotosSalvas[it] }
                store.upsert(candidato.suggestion.copy(photos = fotos))
            }

            val semFoto = escolhidos.count { candidato ->
                candidato.attachments.isNotEmpty() && candidato.attachments.none { it in fotosSalvas }
            }
            _importacao.value = null
            mensagensDaConversa = emptyList()
            mostrarMensagem(
                buildString {
                    append("${escolhidos.size} lugar(es) importado(s)")
                    if (semFoto > 0) append(" - $semFoto sem foto (exporte com midia)")
                }
            )
            onDone()
        }
    }

    fun cancelarImportacao() {
        _importacao.value = null
        mensagensDaConversa = emptyList()
    }

    // ------------------------------------------------------------- backup

    fun exportarBackup(onReady: (File) -> Unit) {
        viewModelScope.launch {
            val file = store.exportBackup()
            if (file != null) onReady(file) else mostrarMensagem("Nao consegui gerar o backup")
        }
    }

    fun importarBackup(uri: Uri) {
        viewModelScope.launch {
            val total = store.importBackup(uri)
            mostrarMensagem(if (total > 0) "$total visita(s) importada(s)" else "Nenhuma visita nova no arquivo")
        }
    }
}
