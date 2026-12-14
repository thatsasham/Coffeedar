package com.coffeedar.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private const val DOIS_MESES = 60L * 86_400_000L

@Composable
fun InicioScreen(
    viewModel: CoffeedarViewModel,
    todos: List<PlaceWithVisits>,
    ui: UiState,
    onBuscar: () -> Unit,
    onVerDiario: () -> Unit,
    onVerLugares: () -> Unit,
    onVerQueroIr: () -> Unit,
    onRegistrarEm: (Place) -> Unit,
    onNovoDesejo: () -> Unit,
    onAbrirLugar: (Place) -> Unit,
    onAbrirLog: (Visit) -> Unit,
) {
    val desejos = remember(todos) { viewModel.queroIr(todos) }
    val sorteado = desejos.firstOrNull { it.place.id == ui.sorteado }

    // Sem sorteado valido (primeira vez, ou o lugar saiu da lista): sorteia.
    LaunchedEffect(desejos.map { it.place.id }, ui.sorteado) {
        if (desejos.isNotEmpty() && sorteado == null) viewModel.sortear()
    }

    val recentes = remember(todos) {
        todos.flatMap { lugar -> lugar.visits.map { Log(it, lugar.place) } }
            .sortedByDescending { it.visit.visitedAt }
            .take(12)
    }
    val voltaria = remember(todos) {
        todos.filter { it.vereditoAtual == Verdict.VOLTARIA }
            .sortedByDescending { it.ultimaVisita?.visitedAt ?: 0L }
            .take(12)
    }
    val fazTempo = remember(todos) {
        val agora = System.currentTimeMillis()
        todos.filter { lugar ->
            val ultima = lugar.ultimaVisita
            ultima != null && lugar.vereditoAtual != Verdict.NAO_VOLTARIA && agora - ultima.visitedAt > DOIS_MESES
        }
            .sortedBy { it.ultimaVisita?.visitedAt ?: 0L }
            .take(12)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 16.dp, top = 18.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Coffee, contentDescription = null, tint = Cores.Verde, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Coffeedar",
                style = MaterialTheme.typography.headlineSmall,
                color = Cores.Texto,
                modifier = Modifier.weight(1f),
            )
            BotaoDeIcone(Icons.Filled.Search, "Buscar no diário", onClick = onBuscar)
        }

        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
            if (sorteado != null) {
                CartaoDoSorteio(
                    lugar = sorteado.place,
                    quantos = desejos.size,
                    onSortear = { viewModel.sortear() },
                    onFui = { onRegistrarEm(sorteado.place) },
                    onAbrir = { onAbrirLugar(sorteado.place) },
                    onVerTodos = onVerQueroIr,
                )
            } else if (desejos.isEmpty()) {
                QueroIrVazio(primeiraVez = todos.isEmpty(), onNovoDesejo = onNovoDesejo)
            }
        }

        if (recentes.isNotEmpty()) {
            Spacer(Modifier.height(26.dp))
            TituloDeSecao(
                texto = "Visitas recentes",
                atalho = "Ver diário",
                onAtalho = onVerDiario,
                modifier = Modifier.padding(start = 20.dp, end = 12.dp),
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(recentes, key = { it.visit.id }) { log ->
                    Azulejo(
                        fotos = log.visit.photos,
                        store = viewModel.store,
                        titulo = log.place.name.ifBlank { "Sem nome" },
                        detalhe = "${log.visit.visitedAt.asDiaMes()} · ${log.visit.verdictEnum.label}",
                        veredito = log.visit.verdictEnum,
                        onClick = { onAbrirLog(log.visit) },
                    )
                }
            }
        }

        if (voltaria.isNotEmpty()) {
            Spacer(Modifier.height(26.dp))
            TituloDeSecao(
                texto = "Os que eu voltaria",
                atalho = "Ver lugares",
                onAtalho = onVerLugares,
                modifier = Modifier.padding(start = 20.dp, end = 12.dp),
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(voltaria, key = { it.place.id }) { lugar ->
                    Azulejo(
                        fotos = listOfNotNull(lugar.capa),
                        store = viewModel.store,
                        titulo = lugar.place.name.ifBlank { "Sem nome" },
                        detalhe = if (lugar.visitCount == 1) "1 visita" else "${lugar.visitCount} visitas",
                        veredito = null,
                        onClick = { onAbrirLugar(lugar.place) },
                    )
                }
            }
        }

        if (fazTempo.isNotEmpty()) {
            Spacer(Modifier.height(26.dp))
            TituloDeSecao(
                texto = "Faz tempo que não vou",
                modifier = Modifier.padding(start = 20.dp, end = 12.dp),
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(fazTempo, key = { it.place.id }) { lugar ->
                    Azulejo(
                        fotos = listOfNotNull(lugar.capa),
                        store = viewModel.store,
                        titulo = lugar.place.name.ifBlank { "Sem nome" },
                        detalhe = lugar.ultimaVisita?.visitedAt?.haQuantoTempo().orEmpty(),
                        veredito = null,
                        onClick = { onAbrirLugar(lugar.place) },
                    )
                }
            }
        }

        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun CartaoDoSorteio(
    lugar: Place,
    quantos: Int,
    onSortear: () -> Unit,
    onFui: () -> Unit,
    onAbrir: () -> Unit,
    onVerTodos: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Cores.Cartao)
            .border(1.dp, Cores.Fio, RoundedCornerShape(20.dp))
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Casino, contentDescription = null, tint = Cores.Verde, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Rotulo("Hoje o sorteio deu", cor = Cores.Verde, modifier = Modifier.weight(1f))
            Text(
                text = if (quantos == 1) "1 no Quero ir" else "$quantos no Quero ir",
                style = MaterialTheme.typography.labelSmall,
                color = Cores.TextoSuave,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onVerTodos)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }

        Spacer(Modifier.height(12.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onAbrir),
        ) {
            Text(
                text = lugar.name.ifBlank { "Sem nome" },
                style = MaterialTheme.typography.headlineMedium,
                color = Cores.Texto,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${lugar.category} · salvo ${lugar.createdAt.haQuantoTempo()}",
                style = MaterialTheme.typography.bodyMedium,
                color = Cores.TextoSuave,
            )
        }

        val nota = lugar.wishNote.trim()
        val indicou = lugar.recommendedBy.trim()
        if (nota.isNotEmpty() || indicou.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Cores.Interno)
                    .padding(12.dp),
            ) {
                if (indicou.isNotEmpty()) {
                    Rotulo("Indicação de $indicou")
                    if (nota.isNotEmpty()) Spacer(Modifier.height(4.dp))
                }
                if (nota.isNotEmpty()) {
                    Text(
                        text = nota,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Cores.TextoCartao,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (quantos > 1) {
                BotaoContorno("Sortear outro", onClick = onSortear, modifier = Modifier.weight(1f))
            }
            BotaoBege("Fui! Registrar", onClick = onFui, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun QueroIrVazio(primeiraVez: Boolean, onNovoDesejo: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Cores.Cartao)
            .border(1.dp, Cores.Fio, RoundedCornerShape(20.dp))
            .padding(20.dp),
    ) {
        Icon(Icons.Filled.Bookmark, contentDescription = null, tint = Cores.Verde, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(12.dp))
        Text(
            text = if (primeiraVez) "Por onde a gente começa?" else "Xícara vazia!",
            style = MaterialTheme.typography.headlineSmall,
            color = Cores.Texto,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (primeiraVez) {
                "Anote um lugar que você quer conhecer, ou registre o café de hoje no Registrar."
            } else {
                "Adicione mais no seu radar"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = Cores.TextoSuave,
        )
        Spacer(Modifier.height(16.dp))
        BotaoBege("Adicionar lugar", onClick = onNovoDesejo, icone = Icons.Filled.Add)
    }
}

/** Quadradinho de 108 com nome e uma linha embaixo. */
@Composable
private fun Azulejo(
    fotos: List<String>,
    store: CoffeedarStore,
    titulo: String,
    detalhe: String,
    veredito: Verdict?,
    onClick: () -> Unit,
) {
    // Sem recorte aqui: recortar o bloco inteiro comia o comeco do texto.
    Column(
        modifier = Modifier
            .width(108.dp)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .size(108.dp)
                .clip(RoundedCornerShape(12.dp)),
        ) {
            Montagem(fotos, store, Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = titulo,
            style = MaterialTheme.typography.labelMedium,
            color = Cores.Texto,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (veredito != null) {
                PontoDoVeredito(veredito, tamanho = 6)
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = detalhe,
                style = MaterialTheme.typography.labelSmall,
                color = Cores.TextoSuave,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
