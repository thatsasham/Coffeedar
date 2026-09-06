package com.coffeedar.app

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
fun DetailScreen(
    viewModel: VisitViewModel,
    visitId: String?,
    onVoltar: () -> Unit,
    onEditar: () -> Unit,
) {
    val context = LocalContext.current
    val todas by viewModel.visits.collectAsStateWithLifecycle()
    val visita = remember(todas, visitId) { todas.firstOrNull { it.id == visitId } }
    var confirmarExclusao by remember { mutableStateOf(false) }

    if (visita == null) {
        LaunchedVoltar(onVoltar)
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(visita.placeName.ifBlank { "Sem nome" }) },
                navigationIcon = {
                    IconButton(onClick = onVoltar) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                actions = {
                    IconButton(onClick = { compartilhar(context, visita, viewModel.store) }) {
                        Icon(Icons.Filled.Share, contentDescription = "Compartilhar")
                    }
                    IconButton(onClick = { confirmarExclusao = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Excluir")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onEditar,
                icon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                text = { Text("Editar") },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            if (visita.photos.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    visita.photos.forEach { nome ->
                        AsyncImage(
                            model = viewModel.store.photoFile(nome),
                            contentDescription = "Foto de ${visita.placeName}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .height(220.dp)
                                .width(if (visita.photos.size == 1) 320.dp else 240.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                VerdictBadge(visita.verdictEnum)
                Spacer(Modifier.width(10.dp))
                if (visita.rating > 0) StarRating(rating = visita.rating, starSize = 20)
            }

            Spacer(Modifier.height(14.dp))

            Linha("Tipo", visita.category)
            Linha("Quando", visita.visitedAt.asLongDate())
            if (visita.ordered.isNotBlank()) Linha("O que eu pedi", visita.ordered)
            if (visita.price.isNotBlank()) Linha("Quanto custou", visita.price)
            if (visita.address.isNotBlank()) Linha("Endereco", visita.address)

            if (visita.notes.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider()
                Spacer(Modifier.height(10.dp))
                Text("O que eu achei", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(visita.notes, style = MaterialTheme.typography.bodyMedium)
            }

            if (visita.hasLocation || visita.address.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                OutlinedButton(onClick = { LocationUtils.openInMaps(context, visita) }) {
                    Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Abrir no mapa")
                }
            }

            Spacer(Modifier.height(96.dp))
        }
    }

    if (confirmarExclusao) {
        AlertDialog(
            onDismissRequest = { confirmarExclusao = false },
            title = { Text("Excluir essa visita?") },
            text = { Text("As fotos guardadas nela tambem serao apagadas.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmarExclusao = false
                    viewModel.excluir(visita) { onVoltar() }
                }) { Text("Excluir") }
            },
            dismissButton = {
                TextButton(onClick = { confirmarExclusao = false }) { Text("Cancelar") }
            },
        )
    }
}

@Composable
private fun Linha(rotulo: String, valor: String) {
    Column(modifier = Modifier.padding(vertical = 6.dp)) {
        Text(
            text = rotulo,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = valor, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun LaunchedVoltar(onVoltar: () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(Unit) { onVoltar() }
    Box(modifier = Modifier.fillMaxSize())
}

private fun compartilhar(context: Context, visita: Visit, store: VisitStore) {
    val texto = buildString {
        append("☕ ${visita.placeName.ifBlank { "Sem nome" }}")
        append(" (${visita.category})\n")
        append("${visita.visitedAt.asShortDate()}\n")
        if (visita.ordered.isNotBlank()) append("Pedi: ${visita.ordered}\n")
        if (visita.price.isNotBlank()) append("Preco: ${visita.price}\n")
        if (visita.rating > 0) append("Nota: ${"★".repeat(visita.rating)}${"☆".repeat(5 - visita.rating)}\n")
        append("${visita.verdictEnum.emoji} ${visita.verdictEnum.label}\n")
        if (visita.notes.isNotBlank()) append("\n${visita.notes}\n")
        if (visita.address.isNotBlank()) append("\n📍 ${visita.address}")
    }

    val capa = visita.photos.firstOrNull()?.let { store.photoFile(it) }?.takeIf { it.exists() }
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
