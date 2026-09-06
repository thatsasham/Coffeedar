package com.coffeedar.app

import android.Manifest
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditScreen(
    viewModel: VisitViewModel,
    visitId: String?,
    onVoltar: () -> Unit,
) {
    val context = LocalContext.current
    val escopo = rememberCoroutineScope()
    val todas by viewModel.visits.collectAsStateWithLifecycle()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val original = remember(todas, visitId) { todas.firstOrNull { it.id == visitId } }

    var rascunho by remember(original?.id) { mutableStateOf(original ?: Visit()) }
    var buscandoLocal by remember { mutableStateOf(false) }
    var mostrarCalendario by remember { mutableStateOf(false) }
    var fotoPendente by remember { mutableStateOf<String?>(null) }
    var erroNome by remember { mutableStateOf(false) }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { sucesso ->
        val nome = fotoPendente
        fotoPendente = null
        if (nome != null) {
            if (sucesso) {
                rascunho = rascunho.copy(photos = rascunho.photos + nome)
            } else {
                viewModel.descartarFoto(nome)
            }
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

    fun buscarLocalizacao() {
        buscandoLocal = true
        escopo.launch {
            val place = LocationUtils.currentPlace(context)
            buscandoLocal = false
            if (place != null) {
                rascunho = rascunho.copy(
                    lat = place.lat,
                    lng = place.lng,
                    address = if (place.address.isNotBlank()) place.address else rascunho.address,
                )
            } else {
                viewModel.mostrarMensagem("Nao consegui pegar a localizacao agora")
            }
        }
    }

    val permissaoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { concedidas ->
        if (concedidas.values.any { it }) buscarLocalizacao() else {
            viewModel.mostrarMensagem("Sem permissao de localizacao")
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
            TopAppBar(
                title = { Text(if (original == null) "Novo cafe" else "Editar") },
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
                onClick = {
                    if (rascunho.placeName.isBlank()) {
                        erroNome = true
                        viewModel.mostrarMensagem("Da um nome pro lugar")
                    } else {
                        viewModel.salvar(rascunho) { onVoltar() }
                    }
                },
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
            OutlinedTextField(
                value = rascunho.placeName,
                onValueChange = {
                    erroNome = false
                    rascunho = rascunho.copy(placeName = it)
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

            Text("Tipo", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CATEGORIAS.forEach { categoria ->
                    FilterChip(
                        selected = rascunho.category == categoria,
                        onClick = { rascunho = rascunho.copy(category = categoria) },
                        label = { Text(categoria) },
                    )
                }
            }

            OutlinedTextField(
                value = rascunho.ordered,
                onValueChange = { rascunho = rascunho.copy(ordered = it) },
                label = { Text("O que eu pedi") },
                placeholder = { Text("Ex: capuccino + pao de queijo") },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            OutlinedTextField(
                value = rascunho.notes,
                onValueChange = { rascunho = rascunho.copy(notes = it) },
                label = { Text("O que eu achei") },
                placeholder = { Text("Cafe forte, atendimento otimo, meio caro...") },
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

            Text("Onde", style = MaterialTheme.typography.labelLarge)
            OutlinedTextField(
                value = rascunho.address,
                onValueChange = { rascunho = rascunho.copy(address = it) },
                label = { Text("Endereco ou bairro") },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                AssistChip(
                    onClick = {
                        if (LocationUtils.hasPermission(context)) {
                            buscarLocalizacao()
                        } else {
                            permissaoLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                )
                            )
                        }
                    },
                    enabled = !buscandoLocal,
                    leadingIcon = {
                        if (buscandoLocal) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    },
                    label = { Text(if (buscandoLocal) "Buscando..." else "Usar minha localizacao") },
                )
                if (rascunho.hasLocation) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "GPS salvo",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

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
                                    .background(
                                        MaterialTheme.colorScheme.primary,
                                        RoundedCornerShape(50),
                                    )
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
private fun BotaoFoto(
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
