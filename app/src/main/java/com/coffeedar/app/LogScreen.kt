package com.coffeedar.app

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage

/**
 * A pagina de um log: as fotos, o que eu pedi e o que eu achei, so pra ler.
 * Daqui da pra ir pro lugar, registrar outra ida, editar, excluir ou juntar com outro log.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LogScreen(
    viewModel: CoffeedarViewModel,
    visitId: String?,
    onVoltar: () -> Unit,
    onEditar: () -> Unit,
    onAbrirLugar: (Place) -> Unit,
    onFuiDeNovo: (Place) -> Unit,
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
        Box(modifier = Modifier.fillMaxSize().background(Cores.Fundo))
        return
    }

    val place = lugar.place
    val outrosLogs = lugar.visits.filter { it.id != visita.id }.sortedByDescending { it.visitedAt }
    // "2a visita": a posicao desse log na ordem em que as idas aconteceram.
    val qualVisita = lugar.visits.sortedBy { it.visitedAt }.indexOfFirst { it.id == visita.id } + 1

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Cores.Fundo),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BotaoDeIcone(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", onClick = onVoltar)
            Spacer(Modifier.weight(1f))
            Text(
                text = "Editar",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Cores.Verde,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Cores.Cartao)
                    .clickable(onClick = onEditar)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box {
                BotaoDeIcone(Icons.Filled.MoreVert, "Mais", onClick = { menuAberto = true })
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
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            // As fotos: desliza de lado; tocar abre em tela cheia. O selo da data fica por cima.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (visita.photos.isEmpty()) 150.dp else 300.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Cores.Interno),
            ) {
                if (visita.photos.isEmpty()) {
                    SemFoto(Modifier.fillMaxSize(), icone = 40)
                } else {
                    val pager = rememberPagerState(pageCount = { visita.photos.size })
                    HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { pagina ->
                        AsyncImage(
                            model = viewModel.store.photoFile(visita.photos[pagina]),
                            contentDescription = "Foto ${pagina + 1}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable {
                                    fotosAbertas = Visualizacao(fotosDoLog(visita, place), pagina)
                                },
                        )
                    }
                    if (visita.photos.size > 1) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Cores.Fundo.copy(alpha = 0.6f))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            visita.photos.indices.forEach { indice ->
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (indice == pager.currentPage) Cores.Texto
                                            else Cores.Texto.copy(alpha = 0.35f)
                                        ),
                                )
                            }
                        }
                    }
                }
                Text(
                    text = visita.visitedAt.asSelo(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Cores.Texto,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Cores.Fundo.copy(alpha = 0.78f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = place.name.ifBlank { "Sem nome" },
                style = MaterialTheme.typography.headlineLarge,
                color = Cores.Texto,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onAbrirLugar(place) },
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${place.category} · ${qualVisita}ª visita",
                style = MaterialTheme.typography.bodyMedium,
                color = Cores.TextoSuave,
            )

            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                VerdictBadge(visita.verdictEnum)
                if (visita.rating > 0) {
                    Spacer(Modifier.width(12.dp))
                    StarRating(rating = visita.rating, starSize = 18)
                }
                if (visita.price.isNotBlank()) {
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = visita.price,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Cores.TextoSuave,
                    )
                }
            }

            val temPedido = visita.ordered.isNotBlank() || visita.tags.isNotEmpty()
            if (temPedido || visita.notes.isNotBlank()) {
                Spacer(Modifier.height(18.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Cores.Cartao)
                        .padding(18.dp),
                ) {
                    if (temPedido) {
                        Rotulo("Pedido", cor = Cores.Verde)
                        if (visita.ordered.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(visita.ordered, style = MaterialTheme.typography.bodyLarge, color = Cores.Texto)
                        }
                        if (visita.tags.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            TagsDoLog(visita.tags)
                        }
                    }
                    if (temPedido && visita.notes.isNotBlank()) {
                        Spacer(Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(Cores.Fio),
                        )
                        Spacer(Modifier.height(14.dp))
                    }
                    if (visita.notes.isNotBlank()) {
                        Rotulo("Anotação", cor = Cores.Verde)
                        Spacer(Modifier.height(6.dp))
                        Text(visita.notes, style = MaterialTheme.typography.bodyLarge, color = Cores.TextoCartao)
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BotaoContorno("Ver lugar", onClick = { onAbrirLugar(place) }, modifier = Modifier.weight(1f))
                BotaoBege("Fui de novo", onClick = { onFuiDeNovo(place) }, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(32.dp))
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
