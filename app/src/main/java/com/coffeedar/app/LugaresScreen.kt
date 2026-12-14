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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun LugaresScreen(
    viewModel: CoffeedarViewModel,
    todos: List<PlaceWithVisits>,
    ui: UiState,
    noQueroIr: Boolean,
    onTrocar: (Boolean) -> Unit,
    onAbrirLugar: (Place) -> Unit,
    onNovoDesejo: () -> Unit,
) {
    var busca by rememberSaveable { mutableStateOf("") }
    val visitados = remember(todos, ui.ordem, busca) { viewModel.lugaresVisitados(todos, ui.ordem, busca) }
    val desejos = remember(todos, busca) { viewModel.queroIr(todos, busca) }
    val totalVisitados = remember(todos) { todos.count { it.visitCount > 0 || !it.place.wish } }
    val totalDesejos = remember(todos) { todos.count { it.place.wish && it.visitCount == 0 } }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 16.dp, top = 18.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Lugares",
                style = MaterialTheme.typography.headlineMedium,
                color = Cores.Texto,
                modifier = Modifier.weight(1f),
            )
            if (noQueroIr) {
                BotaoDeIcone(Icons.Filled.Add, "Adicionar lugar no Quero ir", onClick = onNovoDesejo, cor = Cores.Bege)
            }
        }

        Row(modifier = Modifier.padding(horizontal = 12.dp)) {
            AbaDeTexto("Lugares ($totalVisitados)", !noQueroIr) { onTrocar(false) }
            AbaDeTexto("Quero ir ($totalDesejos)", noQueroIr) { onTrocar(true) }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Cores.Fio),
        )

        Spacer(Modifier.height(12.dp))
        CampoDeBusca(
            valor = busca,
            onChange = { busca = it },
            dica = if (noQueroIr) "Buscar no Quero ir" else "Buscar lugar",
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        if (!noQueroIr) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OrdemLugares.entries.forEach { ordem ->
                    Pilula(
                        texto = ordem.label,
                        selecionada = ui.ordem == ordem,
                        onClick = { viewModel.onOrdemChange(ordem) },
                    )
                }
            }
        }

        if (noQueroIr) {
            if (desejos.isEmpty()) {
                if (busca.isNotBlank()) {
                    Vazio("Nada encontrado", "Nenhum lugar do Quero ir bate com essa busca.")
                } else {
                    Vazio(
                        titulo = "Zerou o jogo.",
                        detalhe = "Seu Quero ir está vazio. Bora achar a próxima fase?",
                        acao = { BotaoBege("Adicionar lugar", onClick = onNovoDesejo, icone = Icons.Filled.Add) },
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(desejos, key = { it.place.id }) { lugar ->
                        LinhaDoDesejo(lugar.place, onClick = { onAbrirLugar(lugar.place) })
                    }
                    item(key = "adicionar") {
                        Spacer(Modifier.height(6.dp))
                        BotaoContorno(
                            texto = "Adicionar lugar",
                            onClick = onNovoDesejo,
                            icone = Icons.Filled.Add,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        } else if (visitados.isEmpty()) {
            if (busca.isNotBlank()) {
                Vazio("Nada encontrado", "Nenhum lugar bate com essa busca.")
            } else {
                Vazio(
                    "Nenhum lugar ainda",
                    "Cada lugar ganha uma página com as fotos e todas as suas visitas. Comece pelo Registrar.",
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(visitados, key = { it.place.id }) { lugar ->
                    LinhaDoLugar(lugar, viewModel.store, onClick = { onAbrirLugar(lugar.place) })
                }
            }
        }
    }
}

@Composable
private fun AbaDeTexto(texto: String, ativa: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = texto,
            style = MaterialTheme.typography.titleSmall,
            color = if (ativa) Cores.Texto else Cores.TextoSuave,
            modifier = Modifier.padding(top = 10.dp, bottom = 8.dp),
        )
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(2.dp)
                .clip(RoundedCornerShape(50))
                .background(if (ativa) Cores.Verde else androidx.compose.ui.graphics.Color.Transparent),
        )
    }
}

@Composable
private fun LinhaDoLugar(lugar: PlaceWithVisits, store: CoffeedarStore, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Cores.Cartao)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(12.dp)),
        ) {
            Montagem(listOfNotNull(lugar.capa), store, Modifier.fillMaxSize(), icone = 22)
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = lugar.place.name.ifBlank { "Sem nome" },
                style = MaterialTheme.typography.titleSmall,
                color = Cores.Texto,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val ultima = lugar.ultimaVisita
            Text(
                text = when {
                    ultima == null -> "${lugar.place.category} · sem visita ainda"
                    lugar.visitCount == 1 -> "1 visita · em ${ultima.visitedAt.asDiaMes()}"
                    else -> "${lugar.visitCount} visitas · última em ${ultima.visitedAt.asDiaMes()}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = Cores.TextoSuave,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val veredito = lugar.vereditoAtual
            if (veredito != null) {
                Spacer(Modifier.height(6.dp))
                VerdictBadge(veredito)
            }
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Cores.TextoSuave,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Quero ir: so texto, sem foto. */
@Composable
private fun LinhaDoDesejo(place: Place, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Cores.Cartao)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = place.name.ifBlank { "Sem nome" },
                style = MaterialTheme.typography.titleSmall,
                color = Cores.Texto,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val detalhe = listOfNotNull(
                place.category.takeIf { it.isNotBlank() },
                place.recommendedBy.takeIf { it.isNotBlank() }?.let { "indicação de $it" },
                "salvo ${place.createdAt.haQuantoTempo()}",
            ).joinToString(" · ")
            Text(
                text = detalhe,
                style = MaterialTheme.typography.bodySmall,
                color = Cores.TextoSuave,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (place.wishNote.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = place.wishNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = Cores.TextoCartao,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Cores.TextoSuave,
            modifier = Modifier.size(20.dp),
        )
    }
}
