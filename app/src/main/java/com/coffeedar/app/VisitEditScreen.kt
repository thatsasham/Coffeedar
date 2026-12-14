package com.coffeedar.app

import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Surface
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
    var lugarEscolhido by remember(lugarFixo?.id) { mutableStateOf(lugarFixo) }
    var nomeNovo by remember { mutableStateOf("") }
    var categoria by remember(lugarFixo?.id) { mutableStateOf(lugarFixo?.category ?: "Cafeteria") }
    var erroNome by remember { mutableStateOf(false) }
    var escolhendoLugar by remember { mutableStateOf(false) }
    var mostrarCalendario by remember { mutableStateOf(false) }
    var fotoPendente by remember { mutableStateOf<String?>(null) }
    val catalogoDeTags by viewModel.tags.collectAsStateWithLifecycle()
    var criandoTag by remember { mutableStateOf(false) }
    val escopo = rememberCoroutineScope()
    var localAqui by remember { mutableStateOf<LocalAtual?>(null) }
    var buscandoLocal by remember { mutableStateOf(false) }

    fun buscarLocalizacao() {
        buscandoLocal = true
        escopo.launch {
            val local = LocationUtils.currentPlace(context)
            buscandoLocal = false
            if (local != null) localAqui = local
            else viewModel.mostrarMensagem("Não consegui pegar a localização agora")
        }
    }

    val permissaoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { concedidas ->
        if (concedidas.values.any { it }) buscarLocalizacao()
        else viewModel.mostrarMensagem("Sem permissão de localização")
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
        // Log novo sem nenhuma tag marcada: o app da o palpite pelo que foi escrito no pedido.
        if (original == null && rascunho.tags.isEmpty()) {
            rascunho = rascunho.copy(tags = Tags.sugerir(rascunho.ordered, catalogoDeTags))
        }
        val escolhido = lugarEscolhido
        if (escolhido != null) {
            viewModel.salvarVisita(
                visit = rascunho.copy(placeId = escolhido.id),
                lugarAnterior = original?.placeId,
                local = localAqui,
            ) { onVoltar() }
            return
        }
        if (nomeNovo.isBlank()) {
            erroNome = true
            escolhendoLugar = true
            viewModel.mostrarMensagem("Escolhe o lugar primeiro")
            return
        }
        viewModel.salvarVisitaNoLugarChamado(
            nome = nomeNovo.trim(),
            categoria = categoria,
            visit = rascunho,
            lugarAnterior = original?.placeId,
            local = localAqui,
        ) { onVoltar() }
    }

    if (criandoTag) {
        DialogoDeTag(
            titulo = "Nova tag",
            inicial = "",
            confirmar = "Criar",
            onConfirmar = { nome ->
                criandoTag = false
                viewModel.criarTag(nome) { criada ->
                    if (criada !in rascunho.tags) rascunho = rascunho.copy(tags = rascunho.tags + criada)
                }
            },
            onFechar = { criandoTag = false },
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when {
                            original != null -> "Editar log"
                            lugarFixo != null -> lugarFixo.name.ifBlank { "Novo log" }
                            else -> "Novo log"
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
            // O seletor aparece sempre: da pra trocar o lugar de um log que ja existe.
            run {
                Text("Lugar", style = MaterialTheme.typography.labelLarge)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { escolhendoLugar = true },
                    color = if (erroNome) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null)
                        Spacer(Modifier.height(0.dp))
                        Text(
                            text = lugarEscolhido?.name?.ifBlank { "Sem nome · toque pra escolher" }
                                ?: nomeNovo.ifBlank { "Escolher ou criar um lugar" },
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                }

                // Lugar novo: so aqui o tipo e escolhido, porque o tipo e do lugar.
                if (lugarEscolhido == null && nomeNovo.isNotBlank()) {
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

                // "Estou aqui agora": lugar novo, ou lugar que ainda nao tem localizacao.
                val lugarSemLocal = lugarEscolhido?.let { !it.hasLocation } ?: nomeNovo.isNotBlank()
                if (lugarSemLocal) {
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
                                    Icon(
                                        Icons.Filled.MyLocation,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            },
                            label = { Text(if (buscandoLocal) "Buscando..." else "Estou aqui agora") },
                        )
                        val achado = localAqui
                        if (achado != null) {
                            Text(
                                text = achado.address.ifBlank { "Localização salva" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                modifier = Modifier.padding(start = 10.dp),
                            )
                        }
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

            Text("Tags do pedido", style = MaterialTheme.typography.labelLarge)
            SeletorDeTags(
                catalogo = catalogoDeTags,
                selecionadas = rascunho.tags,
                onTrocar = { tag ->
                    rascunho = rascunho.copy(
                        tags = if (tag in rascunho.tags) rascunho.tags - tag else rascunho.tags + tag
                    )
                },
                onNova = { criandoTag = true },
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
                        label = { Text(opcao.label) },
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

    if (escolhendoLugar) {
        SeletorDeLugar(
            lugares = todos.map { it.place },
            onEscolher = { lugar ->
                lugarEscolhido = lugar
                nomeNovo = ""
                erroNome = false
                escolhendoLugar = false
            },
            onCriar = { nome ->
                lugarEscolhido = null
                nomeNovo = nome
                erroNome = false
                escolhendoLugar = false
            },
            onFechar = { escolhendoLugar = false },
        )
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

/**
 * Escolher o lugar do log, como no Letterboxd: busca entre os que voce ja tem e,
 * se nao existir, a primeira linha cria um novo. E assim que nao nasce duplicata.
 */
@Composable
private fun SeletorDeLugar(
    lugares: List<Place>,
    onEscolher: (Place) -> Unit,
    onCriar: (String) -> Unit,
    onFechar: () -> Unit,
) {
    var busca by remember { mutableStateOf("") }

    val encontrados = remember(lugares, busca) {
        val chave = chaveDoNome(busca)
        lugares
            .filter { chave.isBlank() || chaveDoNome(it.name).contains(chave) }
            .sortedBy { it.name.lowercase() }
    }
    val jaExisteIgual = remember(encontrados, busca) {
        encontrados.any { chaveDoNome(it.name) == chaveDoNome(busca) }
    }

    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text("Qual lugar?") },
        text = {
            Column {
                OutlinedTextField(
                    value = busca,
                    onValueChange = { busca = it },
                    placeholder = { Text("Buscar ou escrever um novo") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )

                Spacer(Modifier.height(10.dp))

                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    if (busca.isNotBlank() && !jaExisteIgual) {
                        item {
                            LinhaDoSeletor(
                                titulo = "Criar \"${busca.trim()}\"",
                                detalhe = "Um lugar novo, com pagina propria",
                                destaque = true,
                                onClick = { onCriar(busca.trim()) },
                            )
                        }
                    }
                    items(encontrados, key = { it.id }) { lugar ->
                        LinhaDoSeletor(
                            titulo = lugar.name.ifBlank { "Sem nome" },
                            detalhe = listOfNotNull(
                                lugar.category.takeIf { it.isNotBlank() },
                                lugar.address.takeIf { it.isNotBlank() },
                            ).joinToString(" · "),
                            destaque = false,
                            onClick = { onEscolher(lugar) },
                        )
                    }
                    if (encontrados.isEmpty() && busca.isBlank()) {
                        item {
                            Text(
                                "Voce ainda nao tem nenhum lugar. Escreve o nome ai em cima.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onFechar) { Text("Fechar") }
        },
    )
}

@Composable
private fun LinhaDoSeletor(
    titulo: String,
    detalhe: String,
    destaque: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
    ) {
        Text(
            text = titulo,
            style = MaterialTheme.typography.bodyLarge,
            color = if (destaque) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
        if (detalhe.isNotBlank()) {
            Text(
                text = detalhe,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
