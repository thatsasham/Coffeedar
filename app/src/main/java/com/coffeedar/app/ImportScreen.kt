package com.coffeedar.app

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Revisao do que o app entendeu da conversa do WhatsApp antes de salvar.
 * Nada e gravado sem passar por aqui.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(
    viewModel: CoffeedarViewModel,
    onVoltar: () -> Unit,
) {
    val estado by viewModel.importacao.collectAsStateWithLifecycle()

    if (estado == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val atual = estado!!
    val marcados = atual.selecionados.size

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Importar do WhatsApp") },
                navigationIcon = {
                    IconButton(onClick = {
                        viewModel.cancelarImportacao()
                        onVoltar()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                actions = {
                    if (atual.candidatos.isNotEmpty()) {
                        TextButton(onClick = { viewModel.marcarTodos(marcados != atual.candidatos.size) }) {
                            Text(if (marcados == atual.candidatos.size) "Nenhum" else "Todos")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            if (atual.candidatos.isNotEmpty() && !atual.carregando) {
                ExtendedFloatingActionButton(
                    onClick = { if (!atual.salvando) viewModel.confirmarImportacao { onVoltar() } },
                    icon = {
                        if (atual.salvando) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        } else {
                            Icon(Icons.Filled.Check, contentDescription = null)
                        }
                    },
                    text = { Text(if (atual.salvando) "Importando..." else "Importar $marcados") },
                )
            }
        },
    ) { innerPadding ->
        when {
            atual.carregando -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Lendo a conversa...", style = MaterialTheme.typography.bodyMedium)
                }
            }

            atual.erro != null -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(atual.erro, style = MaterialTheme.typography.bodyMedium)
            }

            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (atual.autores.size > 1) {
                    Text(
                        text = "Mensagens de quem?",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        atual.autores.forEach { autor ->
                            FilterChip(
                                selected = atual.autor == autor,
                                onClick = { viewModel.trocarAutor(autor) },
                                label = { Text(autor, maxLines = 1) },
                            )
                        }
                        FilterChip(
                            selected = atual.autor == null,
                            onClick = { viewModel.trocarAutor(null) },
                            label = { Text("Todo mundo") },
                        )
                    }
                }

                Text(
                    text = "Achei ${atual.candidatos.size} lugar(es). Confira o nome e desmarque o que nao for cafe — depois da pra editar cada um normalmente.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )

                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(atual.candidatos, key = { it.key }) { candidato ->
                        CandidatoCard(
                            candidato = candidato,
                            marcado = candidato.key in atual.selecionados,
                            onAlternar = { viewModel.alternarCandidato(candidato.key) },
                            onRenomear = { viewModel.renomearCandidato(candidato.key, it) },
                            onAlternarDesejo = { viewModel.alternarDesejoCandidato(candidato.key) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CandidatoCard(
    candidato: ImportCandidate,
    marcado: Boolean,
    onAlternar: () -> Unit,
    onRenomear: (String) -> Unit,
    onAlternarDesejo: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp)),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
    ) {
        Row(modifier = Modifier.padding(start = 4.dp, top = 8.dp, end = 12.dp, bottom = 12.dp)) {
            Checkbox(checked = marcado, onCheckedChange = { onAlternar() })

            Column(modifier = Modifier.weight(1f)) {
                OutlinedTextField(
                    value = candidato.place.name,
                    onValueChange = onRenomear,
                    label = { Text("Nome do lugar") },
                    placeholder = { Text("Nao consegui achar o nome") },
                    supportingText = if (candidato.place.name.isBlank()) {
                        { Text("Escreve o nome aqui — ou desmarca esse") }
                    } else {
                        null
                    },
                    isError = candidato.place.name.isBlank(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(6.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = candidato.visit.visitedAt.asShortDate(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (candidato.attachments.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            Icons.Filled.Photo,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.outline,
                        )
                        Text(
                            text = " ${candidato.attachments.size}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    if (candidato.visit.rating > 0) {
                        StarRating(rating = candidato.visit.rating, starSize = 14)
                        Spacer(Modifier.width(6.dp))
                    }
                    if (!candidato.place.wish) VerdictBadge(candidato.visit.verdictEnum)
                }

                Spacer(Modifier.height(6.dp))
                FilterChip(
                    selected = candidato.place.wish,
                    onClick = onAlternarDesejo,
                    label = { Text(if (candidato.place.wish) "Quero ir" else "Ja fui") },
                )

                if (candidato.rawText.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = candidato.rawText,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
