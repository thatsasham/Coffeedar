package com.coffeedar.app

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListScreen(
    viewModel: CoffeedarViewModel,
    onNovaVisita: () -> Unit,
    onNovoDesejo: () -> Unit,
    onAbrirLugar: (Place) -> Unit,
    onEditarLog: (Visit) -> Unit,
    onImportarConversa: () -> Unit,
) {
    val context = LocalContext.current
    val todos by viewModel.lugares.collectAsStateWithLifecycle()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var menuAberto by remember { mutableStateOf(false) }
    var fotosAbertas by remember { mutableStateOf<Visualizacao?>(null) }

    val lista = remember(todos, ui) { viewModel.listaVisivel(todos, ui) }
    val diario = remember(todos, ui) { viewModel.diarioVisivel(todos, ui) }

    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.importarBackup(uri) }

    val conversaLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.abrirConversa(uri)
            onImportarConversa()
        }
    }

    LaunchedEffect(ui.mensagem) {
        val texto = ui.mensagem
        if (texto != null) {
            snackbarHostState.showSnackbar(texto)
            viewModel.mostrarMensagem(null)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Coffee, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Coffeedar", style = MaterialTheme.typography.titleLarge)
                    }
                },
                actions = {
                    IconButton(onClick = { menuAberto = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Mais opcoes")
                    }
                    DropdownMenu(expanded = menuAberto, onDismissRequest = { menuAberto = false }) {
                        DropdownMenuItem(
                            text = { Text("Importar conversa do WhatsApp") },
                            onClick = {
                                menuAberto = false
                                runCatching {
                                    conversaLauncher.launch(arrayOf("application/zip", "text/plain", "*/*"))
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Exportar backup") },
                            onClick = {
                                menuAberto = false
                                viewModel.exportarBackup { file ->
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file,
                                    )
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/zip"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    runCatching {
                                        context.startActivity(
                                            Intent.createChooser(intent, "Enviar backup do Coffeedar")
                                        )
                                    }
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Importar backup") },
                            onClick = {
                                menuAberto = false
                                runCatching {
                                    backupLauncher.launch(arrayOf("application/zip", "application/json", "*/*"))
                                }
                            },
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            if (ui.aba != Aba.QUERO_IR) {
                ExtendedFloatingActionButton(
                    onClick = onNovaVisita,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("Novo log") },
                )
            } else {
                ExtendedFloatingActionButton(
                    onClick = onNovoDesejo,
                    icon = { Icon(Icons.Filled.BookmarkAdd, contentDescription = null) },
                    text = { Text("Quero ir") },
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            TabRow(
                selectedTabIndex = ui.aba.ordinal,
                containerColor = MaterialTheme.colorScheme.background,
            ) {
                Aba.entries.forEach { aba ->
                    val quantos = when (aba) {
                        Aba.DIARIO -> todos.sumOf { it.visitCount }
                        Aba.LUGARES -> todos.count { it.visitCount > 0 || !it.place.wish }
                        Aba.QUERO_IR -> todos.count { it.place.wish && it.visitCount == 0 }
                    }
                    Tab(
                        selected = ui.aba == aba,
                        onClick = { viewModel.onAbaChange(aba) },
                        text = { Text(if (quantos > 0) "${aba.label} ($quantos)" else aba.label) },
                    )
                }
            }

            OutlinedTextField(
                value = ui.query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("Buscar lugar, pedido ou anotacao") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
            )

            if (ui.aba != Aba.QUERO_IR) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VerdictFilter.entries.forEach { filtro ->
                        FilterChip(
                            selected = ui.filter == filtro,
                            onClick = { viewModel.onFilterChange(filtro) },
                            label = { Text(filtro.label) },
                        )
                    }
                }
                Resumo(todos, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }

            val vazio = if (ui.aba == Aba.DIARIO) diario.isEmpty() else lista.isEmpty()
            if (vazio) {
                EstadoVazio(
                    aba = ui.aba,
                    filtrando = ui.query.isNotBlank() || ui.filter != VerdictFilter.TODOS,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (ui.aba == Aba.DIARIO) {
                        items(diario, key = { it.visit.id }) { log ->
                            LogCard(
                                log = log,
                                store = viewModel.store,
                                onClick = { onEditarLog(log.visit) },
                                onAbrirLugar = { onAbrirLugar(log.place) },
                                onAbrirFoto = { indice ->
                                    fotosAbertas = Visualizacao(fotosDoLog(log.visit, log.place), indice)
                                },
                            )
                        }
                    } else {
                        items(lista, key = { it.place.id }) { lugar ->
                            if (lugar.place.wish && lugar.visitCount == 0) {
                                DesejoCard(lugar = lugar, onClick = { onAbrirLugar(lugar.place) })
                            } else {
                                LugarCard(
                                    lugar = lugar,
                                    store = viewModel.store,
                                    onClick = { onAbrirLugar(lugar.place) },
                                )
                            }
                        }
                    }
                }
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
}

@Composable
private fun Resumo(todos: List<PlaceWithVisits>, modifier: Modifier = Modifier) {
    val visitados = todos.filter { it.visitCount > 0 }
    if (visitados.isEmpty()) return

    val visitas = visitados.sumOf { it.visitCount }
    val voltaria = visitados.count { it.vereditoAtual == Verdict.VOLTARIA }
    val comNota = visitados.mapNotNull { it.notaMedia }
    val media = if (comNota.isEmpty()) 0.0 else comNota.average()

    Text(
        text = buildString {
            append("${visitados.size} ${if (visitados.size == 1) "lugar" else "lugares"}")
            append(" · $visitas ${if (visitas == 1) "visita" else "visitas"}")
            append(" · $voltaria que eu voltaria")
            if (media > 0) append(" · media ${String.format(java.util.Locale.getDefault(), "%.1f", media)}")
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** Uma entrada do Diario: a ida, nao o lugar. */
@Composable
private fun LogCard(
    log: Log,
    store: CoffeedarStore,
    onClick: () -> Unit,
    onAbrirLugar: () -> Unit,
    onAbrirFoto: (Int) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
    ) {
      Column {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .then(
                        if (log.visit.photos.isNotEmpty()) {
                            Modifier.clickable { onAbrirFoto(0) }
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val foto = log.visit.photos.firstOrNull()
                if (foto != null) {
                    AsyncImage(
                        model = store.photoFile(foto),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        Icons.Filled.Coffee,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = log.place.name.ifBlank { "Sem nome" },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(onClick = onAbrirLugar),
                )
                Text(
                    text = log.visit.visitedAt.asShortDate(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (log.visit.ordered.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Pedi: ${log.visit.ordered}",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (log.visit.notes.isNotBlank()) {
                    Text(
                        text = log.visit.notes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (log.visit.rating > 0) {
                        StarRating(rating = log.visit.rating, starSize = 16)
                        Spacer(Modifier.width(8.dp))
                    }
                    VerdictBadge(log.visit.verdictEnum)
                }
            }
        }

        // Mais de uma foto: todas numa fileira, cada uma abre em tela cheia.
        if (log.visit.photos.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                log.visit.photos.forEachIndexed { indice, foto ->
                    AsyncImage(
                        model = store.photoFile(foto),
                        contentDescription = "Foto ${indice + 1}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onAbrirFoto(indice) },
                    )
                }
            }
        }
      }
    }
}

@Composable
private fun LugarCard(lugar: PlaceWithVisits, store: CoffeedarStore, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                val capa = lugar.capa
                if (capa != null) {
                    AsyncImage(
                        model = store.photoFile(capa),
                        contentDescription = lugar.place.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        Icons.Filled.Coffee,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = lugar.place.name.ifBlank { "Sem nome" },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append(lugar.place.category)
                        val ultima = lugar.ultimaVisita
                        if (ultima != null) append(" · ${ultima.visitedAt.asShortDate()}")
                        if (lugar.visitCount > 1) append(" · ${lugar.visitCount} visitas")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                val pedido = lugar.ultimaVisita?.ordered.orEmpty()
                if (pedido.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Pedi: $pedido",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val nota = lugar.notaMedia
                    if (nota != null) {
                        StarRating(rating = Math.round(nota).toInt(), starSize = 16)
                        Spacer(Modifier.width(8.dp))
                    }
                    lugar.vereditoAtual?.let { VerdictBadge(it) }
                    if (lugar.place.hasLocation || lugar.place.address.isNotBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Filled.LocationOn,
                            contentDescription = "Tem localizacao",
                            tint = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DesejoCard(lugar: PlaceWithVisits, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Icon(
                Icons.Filled.BookmarkAdd,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = lugar.place.name.ifBlank { "Sem nome" },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val detalhe = listOfNotNull(
                    lugar.place.category.takeIf { it.isNotBlank() },
                    lugar.place.recommendedBy.takeIf { it.isNotBlank() }?.let { "indicou: $it" },
                    lugar.place.address.takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (detalhe.isNotBlank()) {
                    Text(
                        text = detalhe,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (lugar.place.wishNote.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = lugar.place.wishNote,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun EstadoVazio(aba: Aba, filtrando: Boolean, modifier: Modifier = Modifier) {
    val (titulo, detalhe) = when {
        filtrando -> "Nada encontrado" to "Tente outra busca ou volte pro filtro Todos."
        aba == Aba.DIARIO -> "Seu diario esta vazio" to
            "Toque em Novo log pra registrar uma ida: o que voce pediu, o que achou e a foto."
        aba == Aba.LUGARES -> "Nenhum lugar ainda" to
            "Cada lugar ganha uma pagina com as infos dele e todos os seus logs. Comece registrando um log."
        else -> "Nenhum lugar na lista ainda" to
            "Toque em Quero ir pra anotar uma indicacao, ou compartilhe um lugar do Google Maps direto pro Coffeedar."
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp),
        ) {
            Icon(
                if (aba == Aba.QUERO_IR) Icons.Filled.BookmarkAdd else Icons.Filled.Coffee,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.outline,
            )
            Spacer(Modifier.height(12.dp))
            Text(titulo, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                text = detalhe,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
