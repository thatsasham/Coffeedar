package com.coffeedar.app

import android.app.Application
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

data class UiState(
    val query: String = "",
    val filter: VerdictFilter = VerdictFilter.TODOS,
    val mensagem: String? = null,
)

class VisitViewModel(app: Application) : AndroidViewModel(app) {

    val store = VisitStore(app)

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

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
