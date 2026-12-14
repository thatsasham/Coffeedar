package com.coffeedar.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun DiarioScreen(
    viewModel: CoffeedarViewModel,
    todos: List<PlaceWithVisits>,
    ui: UiState,
    onAbrirLog: (Visit) -> Unit,
) {
    val diario = remember(todos, ui.query, ui.filter) { viewModel.diarioVisivel(todos, ui) }
    val porMes = remember(diario) { diario.groupBy { it.visit.visitedAt.asMes() }.toList() }
    // Revisita = qualquer ida que nao seja a primeira naquele lugar.
    val revisitas = remember(todos) {
        todos.flatMap { lugar ->
            lugar.visits.sortedBy { it.visitedAt }.drop(1).map { it.id }
        }.toSet()
    }
    val totalVisitas = remember(todos) { todos.sumOf { it.visitCount } }
    val filtrando = ui.query.isNotBlank() || ui.filter != VerdictFilter.TODOS

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 16.dp, top = 18.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Diário",
                style = MaterialTheme.typography.headlineMedium,
                color = Cores.Texto,
                modifier = Modifier.weight(1f),
            )
            // Alternador grade / lista (o app lembra a escolha).
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Cores.Cartao)
                    .padding(3.dp),
            ) {
                LadoDoAlternador(Icons.Filled.GridView, "Ver em grade", ui.diarioEmGrade) {
                    viewModel.onModoDoDiario(true)
                }
                LadoDoAlternador(Icons.Filled.ViewAgenda, "Ver em lista", !ui.diarioEmGrade) {
                    viewModel.onModoDoDiario(false)
                }
            }
        }

        CampoDeBusca(
            valor = ui.query,
            onChange = viewModel::onQueryChange,
            dica = "Buscar lugar, pedido ou anotação",
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VerdictFilter.entries.forEach { filtro ->
                Pilula(
                    texto = filtro.label,
                    selecionada = ui.filter == filtro,
                    onClick = { viewModel.onFilterChange(filtro) },
                    ponto = when (filtro) {
                        VerdictFilter.TODOS -> null
                        VerdictFilter.VOLTARIA -> Cores.Verde
                        VerdictFilter.TALVEZ -> Cores.Bege
                        VerdictFilter.NAO_VOLTARIA -> Cores.Terracota
                    },
                )
            }
        }

        if (totalVisitas > 0) {
            Text(
                text = if (filtrando) {
                    "${diario.size} de $totalVisitas ${if (totalVisitas == 1) "visita" else "visitas"}"
                } else {
                    val lugares = todos.count { it.visitCount > 0 }
                    "$totalVisitas ${if (totalVisitas == 1) "visita" else "visitas"} em " +
                        "$lugares ${if (lugares == 1) "lugar" else "lugares"}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = Cores.TextoSuave,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
            )
        }

        if (diario.isEmpty()) {
            if (filtrando) {
                Vazio("Nada encontrado", "Tente outra busca ou volte pro filtro Todos.")
            } else {
                Vazio(
                    "Seu diário está vazio",
                    "Toque em Registrar pra guardar uma ida: o que você pediu, o que achou e as fotos.",
                )
            }
        } else if (ui.diarioEmGrade) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                porMes.forEach { (mes, logs) ->
                    item(key = "mes-$mes", span = { GridItemSpan(maxLineSpan) }) {
                        CabecalhoDoMes(mes, logs.size)
                    }
                    items(logs, key = { it.visit.id }) { log ->
                        QuadroDoLog(log, viewModel.store, onClick = { onAbrirLog(log.visit) })
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                porMes.forEach { (mes, logs) ->
                    item(key = "mes-$mes") { CabecalhoDoMes(mes, logs.size) }
                    items(logs, key = { it.visit.id }) { log ->
                        LinhaDoLog(
                            log = log,
                            store = viewModel.store,
                            revisita = log.visit.id in revisitas,
                            onClick = { onAbrirLog(log.visit) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LadoDoAlternador(
    icone: androidx.compose.ui.graphics.vector.ImageVector,
    descricao: String,
    ativo: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(width = 40.dp, height = 32.dp)
            .clip(RoundedCornerShape(50))
            .background(if (ativo) Cores.Verde else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icone,
            contentDescription = descricao,
            tint = if (ativo) Cores.SobreBege else Cores.TextoSuave,
            modifier = Modifier.size(17.dp),
        )
    }
}

@Composable
private fun CabecalhoDoMes(mes: String, quantos: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 14.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Rotulo(mes, cor = Cores.Verde, modifier = Modifier.weight(1f))
        Text(
            text = if (quantos == 1) "1 visita" else "$quantos visitas",
            style = MaterialTheme.typography.labelSmall,
            color = Cores.TextoSuave,
        )
    }
}

/** Um log na grade: a foto (ou montagem), o dia no canto e a bolinha do veredito. */
@Composable
private fun QuadroDoLog(log: Log, store: CoffeedarStore, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp)),
        ) {
            Montagem(log.visit.photos, store, Modifier.fillMaxSize())
            Text(
                text = log.visit.visitedAt.asDia(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = Cores.Texto,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Cores.Fundo.copy(alpha = 0.78f))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(7.dp)
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(Cores.Fundo.copy(alpha = 0.78f)),
                contentAlignment = Alignment.Center,
            ) {
                PontoDoVeredito(log.visit.verdictEnum, tamanho = 8)
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = log.place.name.ifBlank { "Sem nome" },
            style = MaterialTheme.typography.labelMedium,
            color = Cores.Texto,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

/** Um log na lista: o dia num quadradinho, a miniatura e o resumo. */
@Composable
private fun LinhaDoLog(log: Log, store: CoffeedarStore, revisita: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Cores.Cartao)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Cores.Interno),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = log.visit.visitedAt.asDia(),
                style = MaterialTheme.typography.titleMedium,
                color = Cores.Texto,
            )
            Text(
                text = log.visit.visitedAt.asDiaDaSemana(),
                style = MaterialTheme.typography.labelSmall,
                color = Cores.TextoSuave,
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(12.dp)),
        ) {
            Montagem(log.visit.photos, store, Modifier.fillMaxSize(), icone = 20)
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = log.place.name.ifBlank { "Sem nome" },
                    style = MaterialTheme.typography.titleSmall,
                    color = Cores.Texto,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (revisita) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.Filled.Replay,
                        contentDescription = "Revisita",
                        tint = Cores.Verde,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            val resumo = log.visit.ordered.ifBlank { log.visit.notes }.replace("\n", " ")
            if (resumo.isNotBlank()) {
                Text(
                    text = resumo,
                    style = MaterialTheme.typography.bodySmall,
                    color = Cores.TextoSuave,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (log.visit.rating > 0) {
                Spacer(Modifier.height(3.dp))
                StarRating(rating = log.visit.rating, starSize = 12)
            }
        }
        Spacer(Modifier.width(10.dp))
        PontoDoVeredito(log.visit.verdictEnum, tamanho = 9)
    }
}
