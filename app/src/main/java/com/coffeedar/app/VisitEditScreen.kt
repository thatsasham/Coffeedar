package com.coffeedar.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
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
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage

/**
 * Registrar uma ida: o que eu pedi dessa vez e o que eu achei.
 * O lugar vem pronto ([placeId]) ou eu escrevo o nome aqui — se ja existir
 * um lugar com esse nome, a visita entra nele em vez de criar outro.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VisitEditScreen(
    viewModel: CoffeedarViewModel,
    placeId: String?,
    visitId: String?,
    onVoltar: () -> Unit,
) {
    val context = LocalContext.current
    val todos by viewModel.lugares.collectAsStateWithLifecycle()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val original = remember(visitId, todos) { viewModel.visitaPorId(visitId) }
    val lugarFixo = remember(todos, placeId, original) {
        viewModel.lugarPorId(original?.placeId ?: placeId)?.place
    }

    var rascunho by remember(original?.id, lugarFixo?.id) {
        mutableStateOf(original ?: Visit(placeId = lugarFixo?.id.orEmpty()))
    }
    var nomeDigitado by remember(lugarFixo?.id) { mutableStateOf(lugarFixo?.name.orEmpty()) }
    var categoria by remember(lugarFixo?.id) { mutableStateOf(lugarFixo?.category ?: "Cafeteria") }
    var erroNome by remember { mutableStateOf(false) }
    var mostrarCalendario by remember { mutableStateOf(false) }
    var fotoPendente by remember { mutableStateOf<String?>(null) }

    val sugestoes = remember(todos, nomeDigitado) {
        if (lugarFixo != null || nomeDigitado.length < 2) {
            emptyList()
        } else {
            val chave = chaveDoNome(nomeDigitado)
            todos.map { it.place }
                .filter { chave.isNotBlank() && chaveDoNome(it.name).contains(chave) }
                .take(4)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { sucesso ->
        val nome = fotoPendente
        fotoPendente = null
        if (nome != null) {
            if (sucesso) rascunho = rascunho.copy(photos = rascunho.photos + nome)
            else viewModel.descartarFoto(nome)
        }
    }

    val galeriaLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(6)
    ) { uris ->
        uris.forEach { uri ->
            viewModel.importarFoto(uri) { nome ->
                rascunho = rascunho.copy(photos = rascunho.photos + nome)
            }
        }
    }

    LaunchedEffect(ui.mensagem) {
        val texto = ui.mensagem
        if (texto != null) {
            snackbarHostState.showSnackbar(texto)
            viewModel.mostrarMensagem(null)
        }
    }

    fun salvar() {
        if (lugarFixo != null) {
            viewModel.salvarVisita(rascunho.copy(placeId = lugarFixo.id)) { onVoltar() }
            return
        }
        if (nomeDigitado.isBlank()) {
            erroNome = true
            viewModel.mostrarMensagem("Da um nome pro lugar")
            return
        }
        viewModel.salvarVisitaNoLugarChamado(nomeDigitado.trim(), categoria, rascunho) { onVoltar() }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when {
                            original != null -> "Editar visita"
                            lugarFixo != null -> lugarFixo.name.ifBlank { "Nova visita" }
                            else -> "Nova visita"
                        }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onVoltar) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { salvar() },
                icon = { Icon(Icons.Filled.Check, contentDescription = null) },
                text = { Text("Salvar") },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (lugarFixo == null) {
                OutlinedTextField(
                    value = nomeDigitado,
                    onValueChange = {
                        erroNome = false
                        nomeDigitado = it
                    },
                    label = { Text("Nome do lugar") },
                    isError = erroNome,
                    supportingText = if (erroNome) {
                        { Text("Escreve o nome do lugar pra eu conseguir salvar") }
                    } else {
                        null
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next,
                    ),
                )

                if (sugestoes.isNotEmpty()) {
                    Text(
                        "Ja tem esses na sua lista:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        sugestoes.forEach { lugar ->
                            SuggestionChip(
                                onClick = {
                                    nomeDigitado = lugar.name
                                    categoria = lugar.category
                                },
                                label = { Text(lugar.name) },
                            )
                        }
                    }
                }

                Text("Tipo", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CATEGORIAS.forEach { opcao ->
                        FilterChip(
                            selected = categoria == opcao,
                            onClick = { categoria = opcao },
                            label = { Text(opcao) },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = rascunho.ordered,
                onValueChange = { rascunho = rascunho.copy(ordered = it) },
                label = { Text("O que eu pedi") },
                placeholder = { Text("Ex: espresso tonica + pao de queijo") },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            OutlinedTextField(
                value = rascunho.notes,
                onValueChange = { rascunho = rascunho.copy(notes = it) },
                label = { Text("O que eu achei") },
                placeholder = { Text("Cafe queimado, croissant otimo, meio caro...") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            Text("Nota", style = MaterialTheme.typography.labelLarge)
            StarRating(
                rating = rascunho.rating,
                starSize = 34,
                onRatingChange = { rascunho = rascunho.copy(rating = it) },
            )

            Text("Eu voltaria?", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Verdict.entries.forEach { opcao ->
                    FilterChip(
                        selected = rascunho.verdictEnum == opcao,
                        onClick = { rascunho = rascunho.copy(verdict = opcao.name) },
                        label = { Text("${opcao.emoji} ${opcao.label}") },
                    )
                }
            }

            OutlinedTextField(
                value = rascunho.price,
                onValueChange = { rascunho = rascunho.copy(price = it) },
                label = { Text("Quanto custou (opcional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Quando", style = MaterialTheme.typography.labelLarge)
            AssistChip(
                onClick = { mostrarCalendario = true },
                label = { Text(rascunho.visitedAt.asLongDate()) },
            )

            Text("Fotos", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rascunho.photos.forEach { nome ->
                    Box {
                        AsyncImage(
                            model = viewModel.store.photoFile(nome),
                            contentDescription = "Foto",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(110.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                        IconButton(
                            onClick = {
                                rascunho = rascunho.copy(photos = rascunho.photos - nome)
                                viewModel.descartarFoto(nome)
                            },
                            modifier = Modifier.align(Alignment.TopEnd),
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Remover foto",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(50))
                                    .padding(2.dp)
                                    .size(16.dp),
                            )
                        }
                    }
                }

                BotaoFoto(
                    icone = Icons.Filled.AddAPhoto,
                    texto = "Camera",
                    onClick = {
                        val nome = viewModel.store.newPhotoName()
                        val arquivo = viewModel.store.photoFile(nome)
                        val criado = runCatching {
                            arquivo.parentFile?.mkdirs()
                            arquivo.createNewFile()
                            FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                arquivo,
                            )
                        }.getOrNull()
                        if (criado == null) {
                            viewModel.mostrarMensagem("Nao consegui abrir a camera")
                        } else {
                            fotoPendente = nome
                            runCatching { cameraLauncher.launch(criado) }.onFailure {
                                fotoPendente = null
                                viewModel.mostrarMensagem("Nenhum app de camera encontrado")
                            }
                        }
                    },
                )

                BotaoFoto(
                    icone = Icons.Filled.PhotoLibrary,
                    texto = "Galeria",
                    onClick = {
                        runCatching {
                            galeriaLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    },
                )
            }

            Spacer(Modifier.height(96.dp))
        }
    }

    if (mostrarCalendario) {
        val estado = rememberDatePickerState(initialSelectedDateMillis = rascunho.visitedAt)
        DatePickerDialog(
            onDismissRequest = { mostrarCalendario = false },
            confirmButton = {
                TextButton(onClick = {
                    estado.selectedDateMillis?.let { rascunho = rascunho.copy(visitedAt = it) }
                    mostrarCalendario = false
                }) { Text("Ok") }
            },
            dismissButton = {
                TextButton(onClick = { mostrarCalendario = false }) { Text("Cancelar") }
            },
        ) {
            DatePicker(state = estado)
        }
    }
}

@Composable
fun BotaoFoto(
    icone: androidx.compose.ui.graphics.vector.ImageVector,
    texto: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .size(110.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icone, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Text(texto, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
