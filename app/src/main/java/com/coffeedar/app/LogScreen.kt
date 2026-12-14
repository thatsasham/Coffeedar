package com.coffeedar.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage

/**
 * A pagina de um log: as fotos, o que eu pedi e o que eu achei, so pra ler.
 * Daqui da pra ir pro lugar, editar, excluir ou juntar com outro log.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogScreen(
    viewModel: CoffeedarViewModel,
    visitId: String?,
    onVoltar: () -> Unit,
    onEditar: () -> Unit,
    onAbrirLugar: (Place) -> Unit,
) {
    val todos by viewModel.lugares.collectAsStateWithLifecycle()
    val lugar = remember(todos, visitId) { todos.firstOrNull { l -> l.visits.any { it.id == visitId } } }
    val visita = lugar?.visits?.firstOrNull { it.id == visitId }

    var menuAberto by remember { mutableStateOf(false) }
    var confirmarExclusao by remember { mutableStateOf(false) }
    var escolhendoParaJuntar by remember { mutableStateOf(false) }
    var juntarCom by remember { mutableStateOf<Visit?>(null) }
    var fotosAbertas by remember { mutableStateOf<Visualizacao?>(null) }

    if (lugar == null || visita == null) {
        LaunchedEffect(Unit) { onVoltar() }
        Box(modifier = Modifier.fillMaxSize())
        return
    }

    val place = lugar.place
    val outrosLogs = lugar.visits.filter { it.id != visita.id }.sortedByDescending { it.visitedAt }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(visita.visitedAt.asLongDate()) },
                navigationIcon = {
                    IconButton(onClick = onVoltar) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                actions = {
                    IconButton(onClick = onEditar) {
                        Icon(Icons.Filled.Edit, contentDescription = "Editar log")
                    }
                    IconButton(onClick = { menuAberto = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Mais")
                    }
                    DropdownMenu(expanded = menuAberto, onDismissRequest = { menuAberto = false }) {
                        if (outrosLogs.isNotEmpty()) {
                            DropdownMenuItem(
                                text = { Text("Juntar com outro log") },
                                onClick = {
                                    menuAberto = false
                                    escolhendoParaJuntar = true
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Excluir log") },
                            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                            onClick = {
                                menuAberto = false
                                confirmarExclusao = true
                            },
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
        ) {
            // Fotos: uma grande, ou varias numa fileira. Tocar abre em tela cheia.
            if (visita.photos.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    visita.photos.forEachIndexed { indice, foto ->
                        AsyncImage(
                            model = viewModel.store.photoFile(foto),
                            contentDescription = "Foto ${indice + 1}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .height(300.dp)
                                .width(if (visita.photos.size == 1) 328.dp else 240.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable {
                                    fotosAbertas = Visualizacao(fotosDoLog(visita, place), indice)
                                },
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                // O lugar: toca pra ir pra pagina dele.
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onAbrirLugar(place) },
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.LocationOn, contentDescription = null)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = place.name.ifBlank { "Sem nome" },
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = buildString {
                                    append(place.category)
                                    append(" · ${lugar.visitCount} ")
                                    append(if (lugar.visitCount == 1) "visita" else "visitas")
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Abrir o lugar",
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    VerdictBadge(visita.verdictEnum)
                    if (visita.rating > 0) {
                        Spacer(Modifier.width(10.dp))
                        StarRating(rating = visita.rating, starSize = 18)
                    }
                    if (visita.price.isNotBlank()) {
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = visita.price,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (visita.ordered.isNotBlank()) {
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = "O que eu pedi",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(visita.ordered, style = MaterialTheme.typography.bodyLarge)
                }

                if (visita.notes.isNotBlank()) {
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = "O que eu achei",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(visita.notes, style = MaterialTheme.typography.bodyLarge)
                }

                Spacer(Modifier.height(40.dp))
            }
        }
    }

    fotosAbertas?.let { aberta ->
        VisualizadorDeFotos(
            visualizacao = aberta,
            store = viewModel.store,
            onFechar = { fotosAbertas = null },
        )
    }

    if (escolhendoParaJuntar) {
        AlertDialog(
            onDismissRequest = { escolhendoParaJuntar = false },
            title = { Text("Juntar com qual log?") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = "Outros logs de ${place.name.ifBlank { "esse lugar" }}. " +
                            "As fotos e os textos do escolhido vem pra este aqui.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    outrosLogs.forEach { outro ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    escolhendoParaJuntar = false
                                    juntarCom = outro
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val foto = outro.photos.firstOrNull()
                            if (foto != null) {
                                AsyncImage(
                                    model = viewModel.store.photoFile(foto),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = outro.visitedAt.asLongDate(),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                val resumo = outro.ordered.ifBlank { outro.notes }
                                if (resumo.isNotBlank()) {
                                    Text(
                                        text = resumo,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { escolhendoParaJuntar = false }) { Text("Cancelar") }
            },
        )
    }

    juntarCom?.let { outro ->
        AlertDialog(
            onDismissRequest = { juntarCom = null },
            title = { Text("Juntar os dois logs?") },
            text = {
                Text(
                    "O log de ${outro.visitedAt.asLongDate()} some e tudo dele (fotos, pedido e " +
                        "anotacoes) passa pra este. Fica valendo a data mais antiga. Nao da pra desfazer."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    juntarCom = null
                    viewModel.juntarLogs(fica = visita, some = outro)
                }) { Text("Juntar") }
            },
            dismissButton = {
                TextButton(onClick = { juntarCom = null }) { Text("Cancelar") }
            },
        )
    }

    if (confirmarExclusao) {
        AlertDialog(
            onDismissRequest = { confirmarExclusao = false },
            title = { Text("Excluir esse log?") },
            text = { Text("As fotos dele tambem serao apagadas. O lugar continua na lista.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmarExclusao = false
                    // Sem onVoltar: quando o log some, o bloco la em cima ja volta.
                    viewModel.excluirVisita(visita)
                }) { Text("Excluir") }
            },
            dismissButton = {
                TextButton(onClick = { confirmarExclusao = false }) { Text("Cancelar") }
            },
        )
    }
}
