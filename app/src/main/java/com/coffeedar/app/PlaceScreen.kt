package com.coffeedar.app

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage

/** A pagina do lugar: a capa, as infos dele, a galeria e todas as visitas. */
@Composable
fun PlaceScreen(
    viewModel: CoffeedarViewModel,
    placeId: String?,
    onVoltar: () -> Unit,
    onEditarLugar: () -> Unit,
    onNovaVisita: () -> Unit,
    onAbrirLog: (Visit) -> Unit,
) {
    val context = LocalContext.current
    val todos by viewModel.lugares.collectAsStateWithLifecycle()
    val lugar = remember(todos, placeId) { todos.firstOrNull { it.place.id == placeId } }
    var confirmarExclusao by remember { mutableStateOf(false) }
    var menuAberto by remember { mutableStateOf(false) }
    var fotosAbertas by remember { mutableStateOf<Visualizacao?>(null) }
    var abertasPelaGaleria by remember { mutableStateOf(false) }

    if (lugar == null) {
        LaunchedEffect(Unit) { onVoltar() }
        Box(modifier = Modifier.fillMaxSize().background(Cores.Fundo))
        return
    }

    val place = lugar.place
    // Todas as fotos do lugar, da visita mais nova pra mais velha.
    val galeria = remember(lugar) {
        lugar.visits.sortedByDescending { it.visitedAt }.flatMap { fotosDoLog(it, lugar.place) }
    }
    val total = lugar.visitCount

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
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                color = Cores.Verde,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Cores.Cartao)
                    .clickable(onClick = onEditarLugar)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box {
                BotaoDeIcone(Icons.Filled.MoreVert, "Mais", onClick = { menuAberto = true })
                DropdownMenu(expanded = menuAberto, onDismissRequest = { menuAberto = false }) {
                    DropdownMenuItem(
                        text = { Text("Compartilhar") },
                        leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                        onClick = {
                            menuAberto = false
                            compartilhar(context, lugar, viewModel.store)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Excluir lugar") },
                        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                        onClick = {
                            menuAberto = false
                            confirmarExclusao = true
                        },
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
        ) {
            item(key = "topo") {
                Column {
                    val capa = lugar.capa
                    if (capa != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(240.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(Cores.Interno)
                                .clickable {
                                    abertasPelaGaleria = true
                                    fotosAbertas = Visualizacao(
                                        fotos = galeria,
                                        inicio = galeria.indexOfFirst { it.arquivo == capa }.coerceAtLeast(0),
                                    )
                                },
                        ) {
                            AsyncImage(
                                model = viewModel.store.photoFile(capa),
                                contentDescription = "Capa de ${place.name}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (galeria.size > 1) {
                                Text(
                                    text = "${galeria.size} fotos",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Cores.Texto,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(12.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Cores.Fundo.copy(alpha = 0.78f))
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                    }

                    Text(
                        text = place.name.ifBlank { "Sem nome" },
                        style = MaterialTheme.typography.headlineLarge,
                        color = Cores.Texto,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            append(place.category)
                            when {
                                total == 1 -> append(" · 1 visita")
                                total > 1 -> append(" · $total visitas")
                                place.wish -> append(" · no Quero ir")
                            }
                            lugar.ultimaVisita?.let { append(" · última ${it.visitedAt.haQuantoTempo()}") }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Cores.TextoSuave,
                    )

                    val nota = lugar.notaMedia
                    val veredito = lugar.vereditoAtual
                    if (nota != null || veredito != null) {
                        Spacer(Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (veredito != null) {
                                VerdictBadge(veredito)
                                Spacer(Modifier.width(12.dp))
                            }
                            if (nota != null) {
                                StarRating(rating = Math.round(nota).toInt(), starSize = 18)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = String.format(java.util.Locale.getDefault(), "%.1f", nota),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Cores.TextoSuave,
                                )
                            }
                        }
                    }

                    val temSobre = place.description.isNotBlank() || place.address.isNotBlank()
                    if (temSobre) {
                        Spacer(Modifier.height(18.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(Cores.Cartao)
                                .padding(18.dp),
                        ) {
                            if (place.description.isNotBlank()) {
                                Rotulo("Sobre", cor = Cores.Verde)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    place.description,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Cores.TextoCartao,
                                )
                            }
                            if (place.description.isNotBlank() && place.address.isNotBlank()) {
                                Spacer(Modifier.height(14.dp))
                            }
                            if (place.address.isNotBlank()) {
                                Rotulo("Endereço", cor = Cores.Verde)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    place.address,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Cores.TextoCartao,
                                )
                            }
                        }
                    }

                    if (place.wishNote.isNotBlank() || (place.wish && place.recommendedBy.isNotBlank())) {
                        Spacer(Modifier.height(12.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(Cores.Cartao)
                                .padding(18.dp),
                        ) {
                            Rotulo(
                                if (place.recommendedBy.isNotBlank()) {
                                    "Indicação de ${place.recommendedBy}"
                                } else {
                                    "Por que eu quero ir"
                                },
                                cor = Cores.Verde,
                            )
                            if (place.wishNote.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    place.wishNote,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Cores.TextoCartao,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (place.temComoAbrirNoMapa) {
                            BotaoContorno(
                                texto = if (place.hasLocation) "Abrir no mapa" else "Procurar no mapa",
                                onClick = { LocationUtils.openInMaps(context, place) },
                                icone = Icons.Filled.Map,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        BotaoBege(
                            texto = if (total == 0) "Já fui aqui" else "Fui de novo",
                            onClick = onNovaVisita,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (galeria.size > 1) {
                        Spacer(Modifier.height(28.dp))
                        TituloDeSecao("Fotos")
                        Text(
                            text = "Toque pra abrir. Lá dentro dá pra escolher a capa.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Cores.TextoSuave,
                        )
                        Spacer(Modifier.height(10.dp))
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
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Cores.Interno)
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

                    if (total > 0) {
                        Spacer(Modifier.height(24.dp))
                        TituloDeSecao(if (total == 1) "Visita" else "Visitas")
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }

            items(lugar.visits, key = { it.id }) { visita ->
                VisitaCard(visita = visita, store = viewModel.store, onAbrir = { onAbrirLog(visita) })
                Spacer(Modifier.height(8.dp))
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

/** Uma visita na pagina do lugar: toca pra abrir o log. */
@Composable
private fun VisitaCard(visita: Visit, store: CoffeedarStore, onAbrir: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Cores.Cartao)
            .faixaDoVeredito(visita.verdictEnum)
            .clickable(onClick = onAbrir)
            .padding(start = 16.dp, top = 10.dp, end = 12.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(RoundedCornerShape(12.dp)),
        ) {
            Montagem(visita.photos, store, Modifier.fillMaxSize(), icone = 22)
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = visita.visitedAt.asSelo(),
                    style = MaterialTheme.typography.titleSmall,
                    color = Cores.Texto,
                    modifier = Modifier.weight(1f),
                )
            }
            if (visita.rating > 0 || visita.price.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (visita.rating > 0) {
                        StarRating(rating = visita.rating, starSize = 13)
                        Spacer(Modifier.width(8.dp))
                    }
                    if (visita.price.isNotBlank()) {
                        Text(
                            text = visita.price,
                            style = MaterialTheme.typography.bodySmall,
                            color = Cores.TextoSuave,
                        )
                    }
                }
            }
            if (visita.ordered.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = visita.ordered,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Cores.Texto,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (visita.notes.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = visita.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = Cores.TextoSuave,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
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
