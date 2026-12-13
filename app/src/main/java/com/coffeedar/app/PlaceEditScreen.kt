package com.coffeedar.app

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

/**
 * O cadastro do lugar em si: nome, tipo e onde fica.
 * E tambem a tela do "Quero ir", quando [comoDesejo] e true ou quando o lugar
 * chega compartilhado do Google Maps.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceEditScreen(
    viewModel: CoffeedarViewModel,
    placeId: String?,
    comoDesejo: Boolean,
    onVoltar: () -> Unit,
) {
    val context = LocalContext.current
    val escopo = rememberCoroutineScope()
    val todos by viewModel.lugares.collectAsStateWithLifecycle()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val compartilhado by viewModel.lugarCompartilhado.collectAsStateWithLifecycle()
    val completando by viewModel.completandoLugarExistente.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val original = remember(todos, placeId) { viewModel.lugarPorId(placeId)?.place }

    var rascunho by remember(original?.id, compartilhado?.id) {
        mutableStateOf(original ?: compartilhado ?: Place(wish = comoDesejo))
    }
    var erroNome by remember { mutableStateOf(false) }
    var buscandoLocal by remember { mutableStateOf(false) }

    fun buscarLocalizacao() {
        buscandoLocal = true
        escopo.launch {
            val local = LocationUtils.currentPlace(context)
            buscandoLocal = false
            if (local != null) {
                rascunho = rascunho.copy(
                    lat = local.lat,
                    lng = local.lng,
                    address = if (local.address.isNotBlank()) local.address else rascunho.address,
                )
            } else {
                viewModel.mostrarMensagem("Nao consegui pegar a localizacao agora")
            }
        }
    }

    val permissaoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { concedidas ->
        if (concedidas.values.any { it }) buscarLocalizacao()
        else viewModel.mostrarMensagem("Sem permissao de localizacao")
    }

    LaunchedEffect(ui.mensagem) {
        val texto = ui.mensagem
        if (texto != null) {
            snackbarHostState.showSnackbar(texto)
            viewModel.mostrarMensagem(null)
        }
    }

    val titulo = when {
        original != null -> "Editar lugar"
        compartilhado != null -> "Veio do mapa"
        rascunho.wish -> "Quero ir"
        else -> "Novo lugar"
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(titulo) },
                navigationIcon = {
                    IconButton(onClick = {
                        viewModel.limparCompartilhamento()
                        onVoltar()
                    }) {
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
                    if (rascunho.name.isBlank()) {
                        erroNome = true
                        viewModel.mostrarMensagem("Da um nome pro lugar")
                    } else {
                        viewModel.salvarLugar(rascunho) {
                            viewModel.limparCompartilhamento()
                            onVoltar()
                        }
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
            if (compartilhado != null && original == null) {
                Text(
                    text = if (completando) {
                        "Esse lugar voce ja tem. Vou completar o endereco dele em vez de " +
                            "criar outro — e so salvar."
                    } else {
                        "Peguei o que o Google Maps mandou. Confere o nome e salva."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = rascunho.name,
                onValueChange = {
                    erroNome = false
                    rascunho = rascunho.copy(name = it)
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
                CATEGORIAS.forEach { opcao ->
                    FilterChip(
                        selected = rascunho.category == opcao,
                        onClick = { rascunho = rascunho.copy(category = opcao) },
                        label = { Text(opcao) },
                    )
                }
            }

            OutlinedTextField(
                value = rascunho.description,
                onValueChange = { rascunho = rascunho.copy(description = it) },
                label = { Text("Sobre o lugar") },
                placeholder = { Text("Cafeteria pequena da Savassi, torra propria...") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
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
                            Icon(
                                Icons.Filled.MyLocation,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                    label = { Text(if (buscandoLocal) "Buscando..." else "Estou aqui agora") },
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.width(240.dp)) {
                    Text("Ainda quero ir", style = MaterialTheme.typography.labelLarge)
                    Text(
                        "Fica na aba Quero ir ate voce registrar a primeira visita.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = rascunho.wish,
                    onCheckedChange = { rascunho = rascunho.copy(wish = it) },
                )
            }

            if (rascunho.wish) {
                OutlinedTextField(
                    value = rascunho.recommendedBy,
                    onValueChange = { rascunho = rascunho.copy(recommendedBy = it) },
                    label = { Text("Quem indicou") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                OutlinedTextField(
                    value = rascunho.wishNote,
                    onValueChange = { rascunho = rascunho.copy(wishNote = it) },
                    label = { Text("Por que eu quero ir") },
                    placeholder = { Text("Ex: falaram do cold brew") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            }

            if (rascunho.mapsUrl.isNotBlank()) {
                Text(
                    "Link do mapa: ${rascunho.mapsUrl}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(96.dp))
        }
    }
}
