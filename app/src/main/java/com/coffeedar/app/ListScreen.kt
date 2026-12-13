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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
    viewModel: VisitViewModel,
    onAdicionar: () -> Unit,
    onAbrir: (Visit) -> Unit,
    onImportarConversa: () -> Unit,
) {
    val context = LocalContext.current
    val todas by viewModel.visits.collectAsStateWithLifecycle()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var menuAberto by remember { mutableStateOf(false) }

    val lista = remember(todas, ui.query, ui.filter) { viewModel.visitasFiltradas(todas, ui) }

    val importLauncher = rememberLauncherForActivityResult(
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
                                    conversaLauncher.launch(
                                        arrayOf("application/zip", "text/plain", "*/*")
                                    )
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
                                        type = "application/json"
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
                                    importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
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
            ExtendedFloatingActionButton(
                onClick = onAdicionar,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Novo cafe") },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            OutlinedTextField(
                value = ui.query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                placeholder = { Text("Buscar lugar, pedido ou anotacao") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions.Default,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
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

            if (todas.isNotEmpty()) {
                Resumo(todas, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }

            if (lista.isEmpty()) {
                EstadoVazio(
                    temVisitas = todas.isNotEmpty(),
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(lista, key = { it.id }) { visita ->
                        VisitCard(visita = visita, store = viewModel.store, onClick = { onAbrir(visita) })
                    }
                }
            }
        }
    }
}

@Composable
private fun Resumo(todas: List<Visit>, modifier: Modifier = Modifier) {
    val voltaria = todas.count { it.verdictEnum == Verdict.VOLTARIA }
    val comNota = todas.filter { it.rating > 0 }
    val media = if (comNota.isEmpty()) 0.0 else comNota.sumOf { it.rating }.toDouble() / comNota.size

    Text(
        text = buildString {
            append("${todas.size} ${if (todas.size == 1) "lugar" else "lugares"}")
            append(" · $voltaria que eu voltaria")
            if (media > 0) append(" · media ${String.format(java.util.Locale.getDefault(), "%.1f", media)}")
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
private fun VisitCard(visita: Visit, store: VisitStore, onClick: () -> Unit) {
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
                val capa = visita.photos.firstOrNull()
                if (capa != null) {
                    AsyncImage(
                        model = store.photoFile(capa),
                        contentDescription = visita.placeName,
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
                    text = visita.placeName.ifBlank { "Sem nome" },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${visita.category} · ${visita.visitedAt.asShortDate()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (visita.ordered.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Pedi: ${visita.ordered}",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (visita.rating > 0) {
                        StarRating(rating = visita.rating, starSize = 16)
                        Spacer(Modifier.width(8.dp))
                    }
                    VerdictBadge(visita.verdictEnum)
                    if (visita.hasLocation || visita.address.isNotBlank()) {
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
private fun EstadoVazio(temVisitas: Boolean, modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp),
        ) {
            Icon(
                Icons.Filled.Coffee,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.outline,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (temVisitas) "Nada encontrado com esse filtro" else "Seu diario de cafe esta vazio",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (temVisitas) {
                    "Tente outra busca ou volte pro filtro Todos."
                } else {
                    "Toque em Novo cafe pra registrar o primeiro lugar: foto, o que voce pediu e o que achou."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
