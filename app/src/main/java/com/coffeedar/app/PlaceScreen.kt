package com.coffeedar.app

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceScreen(
    viewModel: CoffeedarViewModel,
    placeId: String?,
    onVoltar: () -> Unit,
    onEditarLugar: () -> Unit,
    onNovaVisita: () -> Unit,
    onEditarVisita: (Visit) -> Unit,
    onAbrirLog: (Visit) -> Unit,
) {
    val context = LocalContext.current
    val todos by viewModel.lugares.collectAsStateWithLifecycle()
    val lugar = remember(todos, placeId) { todos.firstOrNull { it.place.id == placeId } }
    var confirmarExclusao by remember { mutableStateOf(false) }
    var fotosAbertas by remember { mutableStateOf<Visualizacao?>(null) }
    var abertasPelaGaleria by remember { mutableStateOf(false) }

    if (lugar == null) {
        LaunchedEffect(Unit) { onVoltar() }
        Box(modifier = Modifier.fillMaxSize())
        return
    }

    val place = lugar.place
    // Todas as fotos do lugar, da visita mais nova pra mais velha.
    val galeria = remember(lugar) {
        lugar.visits.sortedByDescending { it.visitedAt }.flatMap { fotosDoLog(it, lugar.place) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(place.name.ifBlank { "Sem nome" }) },
                navigationIcon = {
                    IconButton(onClick = onVoltar) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                actions = {
                    IconButton(onClick = { compartilhar(context, lugar, viewModel.store) }) {
                        Icon(Icons.Filled.Share, contentDescription = "Compartilhar")
                    }
                    IconButton(onClick = onEditarLugar) {
                        Icon(Icons.Filled.Edit, contentDescription = "Editar lugar")
                    }
                    IconButton(onClick = { confirmarExclusao = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Excluir lugar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNovaVisita,
                icon = {
                    Icon(
                        if (lugar.visitCount == 0) Icons.Filled.Check else Icons.Filled.Edit,
                        contentDescription = null,
                    )
                },
                text = { Text(if (lugar.visitCount == 0) "Ja fui aqui" else "Nova visita") },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
        ) {
            item {
                Column {
                    val capa = lugar.capa
                    if (capa != null) {
                        AsyncImage(
                            model = viewModel.store.photoFile(capa),
                            contentDescription = "Capa de ${place.name}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable {
                                    abertasPelaGaleria = true
                                    fotosAbertas = Visualizacao(
                                        fotos = galeria,
                                        inicio = galeria.indexOfFirst { it.arquivo == capa }.coerceAtLeast(0),
                                    )
                                },
                        )
                        Spacer(Modifier.height(10.dp))
                    }

                    Text(
                        text = buildString {
                            append(place.category)
                            if (lugar.visitCount > 0) {
                                append(" · ${lugar.visitCount} ")
                                append(if (lugar.visitCount == 1) "visita" else "visitas")
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (place.description.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(place.description, style = MaterialTheme.typography.bodyMedium)
                    }

                    if (place.address.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = place.address,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    val nota = lugar.notaMedia
                    if (nota != null) {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StarRating(rating = Math.round(nota).toInt(), starSize = 20)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = String.format(java.util.Locale.getDefault(), "%.1f", nota),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            lugar.vereditoAtual?.let {
                                Spacer(Modifier.width(10.dp))
                                VerdictBadge(it)
                            }
                        }
                    }

                    if (place.wish && place.wishNote.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = if (place.recommendedBy.isNotBlank()) {
                                        "Indicação de ${place.recommendedBy}"
                                    } else {
                                        "Por que eu quero ir"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = place.wishNote,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                    }

                    if (place.temComoAbrirNoMapa) {
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(onClick = { LocationUtils.openInMaps(context, place) }) {
                            Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (place.hasLocation) "Abrir no mapa" else "Procurar no mapa")
                        }
                    }

                    if (galeria.size > 1) {
                        Spacer(Modifier.height(20.dp))
                        Text("Fotos", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Toque pra abrir. La dentro da pra escolher a capa.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        galeria.indices.chunked(3).forEach { linha ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                linha.forEach { indice ->
                                    AsyncImage(
                                        model = viewModel.store.photoFile(galeria[indice].arquivo),
                                        contentDescription = "Foto ${indice + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .clickable {
                                                abertasPelaGaleria = true
                                                fotosAbertas = Visualizacao(galeria, indice)
                                            },
                                    )
                                }
                                // Linha incompleta: mantem os quadrados do mesmo tamanho.
                                repeat(3 - linha.size) { Spacer(Modifier.weight(1f)) }
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                    }

                    if (lugar.visitCount > 0) {
                        Spacer(Modifier.height(20.dp))
                        Text("Logs", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                    } else {
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }

            items(lugar.visits, key = { it.id }) { visita ->
                VisitaCard(
                    visita = visita,
                    store = viewModel.store,
                    onAbrir = { onAbrirLog(visita) },
                    onEditar = { onEditarVisita(visita) },
                    onExcluir = { viewModel.excluirVisita(visita) },
                    onAbrirFoto = { indice ->
                        abertasPelaGaleria = false
                        fotosAbertas = Visualizacao(fotosDoLog(visita, place), indice)
                    },
                )
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    fotosAbertas?.let { aberta ->
        VisualizadorDeFotos(
            visualizacao = aberta,
            store = viewModel.store,
            onFechar = { fotosAbertas = null },
            capaAtual = place.cover,
            onUsarComoCapa = if (abertasPelaGaleria) {
                { arquivo -> viewModel.salvarLugar(place.copy(cover = arquivo)) }
            } else {
                null
            },
        )
    }

    if (confirmarExclusao) {
        AlertDialog(
            onDismissRequest = { confirmarExclusao = false },
            title = { Text("Excluir ${place.name.ifBlank { "esse lugar" }}?") },
            text = {
                Text(
                    if (lugar.visitCount > 0) {
                        "As ${lugar.visitCount} visita(s) e as fotos guardadas nelas tambem serao apagadas."
                    } else {
                        "O lugar sai da sua lista."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmarExclusao = false
                    // Sem onVoltar aqui: quando o lugar some, o bloco "lugar == null"
                    // la em cima ja volta. Voltar duas vezes esvaziava a navegacao (tela preta).
                    viewModel.excluirLugar(place)
                }) { Text("Excluir") }
            },
            dismissButton = {
                TextButton(onClick = { confirmarExclusao = false }) { Text("Cancelar") }
            },
        )
    }
}

@Composable
private fun VisitaCard(
    visita: Visit,
    store: CoffeedarStore,
    onAbrir: () -> Unit,
    onEditar: () -> Unit,
    onExcluir: () -> Unit,
    onAbrirFoto: (Int) -> Unit,
) {
    var confirmar by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onAbrir),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = visita.visitedAt.asLongDate(),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onEditar, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Filled.Edit,
                        contentDescription = "Editar visita",
                        modifier = Modifier.size(17.dp),
                        tint = MaterialTheme.colorScheme.outline,
                    )
                }
                IconButton(onClick = { confirmar = true }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Excluir visita",
                        modifier = Modifier.size(17.dp),
                        tint = MaterialTheme.colorScheme.outline,
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (visita.rating > 0) {
                    StarRating(rating = visita.rating, starSize = 16)
                    Spacer(Modifier.width(8.dp))
                }
                VerdictBadge(visita.verdictEnum)
                if (visita.price.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = visita.price,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (visita.ordered.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Pedi: ${visita.ordered}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            if (visita.notes.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(visita.notes, style = MaterialTheme.typography.bodyMedium)
            }

            if (visita.photos.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    visita.photos.forEachIndexed { indice, nome ->
                        AsyncImage(
                            model = store.photoFile(nome),
                            contentDescription = "Foto da visita",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .height(170.dp)
                                .width(if (visita.photos.size == 1) 260.dp else 190.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { onAbrirFoto(indice) },
                        )
                    }
                }
            }
        }
    }

    if (confirmar) {
        AlertDialog(
            onDismissRequest = { confirmar = false },
            title = { Text("Excluir essa visita?") },
            text = { Text("As fotos dela tambem serao apagadas. O lugar continua na lista.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmar = false
                    onExcluir()
                }) { Text("Excluir") }
            },
            dismissButton = {
                TextButton(onClick = { confirmar = false }) { Text("Cancelar") }
            },
        )
    }
}

private fun compartilhar(context: Context, lugar: PlaceWithVisits, store: CoffeedarStore) {
    val place = lugar.place
    val ultima = lugar.ultimaVisita

    val texto = buildString {
        append("☕ ${place.name.ifBlank { "Sem nome" }} (${place.category})\n")
        if (ultima != null) {
            append("${ultima.visitedAt.asShortDate()}\n")
            if (ultima.ordered.isNotBlank()) append("Pedi: ${ultima.ordered}\n")
            if (ultima.price.isNotBlank()) append("Preco: ${ultima.price}\n")
            if (ultima.rating > 0) {
                append("Nota: ${"★".repeat(ultima.rating)}${"☆".repeat(5 - ultima.rating)}\n")
            }
            append("${ultima.verdictEnum.emoji} ${ultima.verdictEnum.label}\n")
            if (lugar.visitCount > 1) append("(${lugar.visitCount} visitas)\n")
            if (ultima.notes.isNotBlank()) append("\n${ultima.notes}\n")
        } else if (place.wishNote.isNotBlank()) {
            append("Quero ir: ${place.wishNote}\n")
        }
        if (place.address.isNotBlank()) append("\n📍 ${place.address}")
        if (place.mapsUrl.isNotBlank()) append("\n${place.mapsUrl}")
    }

    val capa = lugar.capa?.let { store.photoFile(it) }?.takeIf { it.exists() }
    val intent = Intent(Intent.ACTION_SEND).apply {
        if (capa != null) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", capa)
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } else {
            type = "text/plain"
        }
        putExtra(Intent.EXTRA_TEXT, texto)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Compartilhar")) }
}
