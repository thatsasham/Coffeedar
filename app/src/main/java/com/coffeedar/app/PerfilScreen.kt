package com.coffeedar.app

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Scaffold
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider

@Composable
fun PerfilScreen(
    todos: List<PlaceWithVisits>,
    onConfiguracoes: () -> Unit,
) {
    val visitados = remember(todos) { todos.filter { it.visitCount > 0 } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, top = 18.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Perfil",
                style = MaterialTheme.typography.headlineMedium,
                color = Cores.Texto,
                modifier = Modifier.weight(1f),
            )
            BotaoDeIcone(Icons.Filled.Settings, "Configurações", onClick = onConfiguracoes)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Cores.Cartao)
                .padding(vertical = 18.dp),
        ) {
            Contador(visitados.size, "Lugares")
            Contador(visitados.sumOf { it.visitCount }, "Visitas")
            Contador(visitados.count { it.vereditoAtual == Verdict.VOLTARIA }, "Voltaria")
            Contador(todos.count { it.place.wish && it.visitCount == 0 }, "Quero ir")
        }

        Spacer(Modifier.height(16.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Cores.Cartao),
        ) {
            LinhaDeAcao(
                icone = Icons.Filled.Settings,
                titulo = "Configurações",
                detalhe = "Backup, importar conversa e suas tags.",
                onClick = onConfiguracoes,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** Configuracoes: os dados (backup, importar conversa), as tags e a versao do app. */
@Composable
fun ConfigScreen(
    viewModel: CoffeedarViewModel,
    onVoltar: () -> Unit,
    onImportarConversa: () -> Unit,
) {
    val context = LocalContext.current
    val todos by viewModel.lugares.collectAsStateWithLifecycle()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val tags by viewModel.tags.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var criando by remember { mutableStateOf(false) }
    var editando by remember { mutableStateOf<String?>(null) }
    var excluindo by remember { mutableStateOf<String?>(null) }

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

    val usos = remember(todos) {
        todos.flatMap { it.visits }.flatMap { it.tags }.groupingBy { it }.eachCount()
    }
    val semTag = remember(todos) { todos.sumOf { lugar -> lugar.visits.count { it.tags.isEmpty() } } }
    val versao = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull().orEmpty()
    }

    Scaffold(
        containerColor = Cores.Fundo,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BotaoDeIcone(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", onClick = onVoltar)
                Spacer(Modifier.width(12.dp))
                Text("Configurações", style = MaterialTheme.typography.headlineSmall, color = Cores.Texto)
            }

            Spacer(Modifier.height(8.dp))
            Rotulo("Seus dados", modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Cores.Cartao),
            ) {
                LinhaDeAcao(
                    icone = Icons.Filled.Upload,
                    titulo = "Exportar backup",
                    detalhe = "Um .zip com tudo, fotos inclusive. Guarde fora do celular.",
                ) {
                    viewModel.exportarBackup { file ->
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/zip"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(intent, "Enviar backup do Coffeedar"))
                        }
                    }
                }
                Fio()
                LinhaDeAcao(
                    icone = Icons.Filled.Download,
                    titulo = "Importar backup",
                    detalhe = "Traz de volta um backup exportado daqui.",
                ) {
                    runCatching { backupLauncher.launch(arrayOf("application/zip", "application/json", "*/*")) }
                }
                Fio()
                LinhaDeAcao(
                    icone = Icons.Filled.Forum,
                    titulo = "Importar conversa do WhatsApp",
                    detalhe = "O .zip ou .txt exportado do grupo.",
                ) {
                    runCatching { conversaLauncher.launch(arrayOf("application/zip", "text/plain", "*/*")) }
                }
            }

            Spacer(Modifier.height(26.dp))
            Rotulo("Tags de pedido", modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
            Text(
                text = "Toque numa tag pra renomear ou excluir. Renomear pra um nome que já existe junta as duas.",
                style = MaterialTheme.typography.bodySmall,
                color = Cores.TextoSuave,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 10.dp),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Cores.Cartao),
            ) {
                tags.forEach { tag ->
                    val quantos = usos[tag] ?: 0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editando = tag }
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.titleSmall,
                            color = Cores.Texto,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = when (quantos) {
                                0 -> "sem uso"
                                1 -> "1 log"
                                else -> "$quantos logs"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Cores.TextoSuave,
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Cores.TextoSuave,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Fio()
                }
                LinhaDeAcao(
                    icone = Icons.Filled.Add,
                    titulo = "Nova tag",
                    detalhe = "Cria uma tag pra usar nos próximos logs.",
                    onClick = { criando = true },
                )
                Fio()
                LinhaDeAcao(
                    icone = Icons.Filled.AutoFixHigh,
                    titulo = "Preencher tags pelos textos",
                    detalhe = if (semTag == 1) {
                        "1 log está sem tag. O app lê o pedido e a anotação e dá o palpite."
                    } else {
                        "$semTag logs estão sem tag. O app lê o pedido e a anotação e dá o palpite."
                    },
                    onClick = { viewModel.preencherTags() },
                )
            }

            Spacer(Modifier.height(28.dp))
            Text(
                text = if (versao.isNotBlank()) "Coffeedar $versao" else "Coffeedar",
                style = MaterialTheme.typography.labelSmall,
                color = Cores.TextoSuave,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    if (criando) {
        DialogoDeTag(
            titulo = "Nova tag",
            inicial = "",
            confirmar = "Criar",
            onConfirmar = { nome ->
                criando = false
                viewModel.criarTag(nome)
            },
            onFechar = { criando = false },
        )
    }

    editando?.let { tag ->
        DialogoDeTag(
            titulo = "Editar tag",
            inicial = tag,
            confirmar = "Salvar",
            onConfirmar = { nome ->
                editando = null
                viewModel.renomearTag(tag, nome)
            },
            onFechar = { editando = null },
            onExcluir = {
                editando = null
                excluindo = tag
            },
            ajuda = "A mudança vale pra todos os logs que usam essa tag.",
        )
    }

    excluindo?.let { tag ->
        val quantos = usos[tag] ?: 0
        AlertDialog(
            onDismissRequest = { excluindo = null },
            title = { Text("Excluir a tag \"$tag\"?") },
            text = {
                Text(
                    if (quantos > 0) {
                        "Ela sai de $quantos log(s). O texto do pedido e as anotações continuam iguais."
                    } else {
                        "Nenhum log usa essa tag."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    excluindo = null
                    viewModel.excluirTag(tag)
                }) { Text("Excluir") }
            },
            dismissButton = {
                TextButton(onClick = { excluindo = null }) { Text("Cancelar") }
            },
        )
    }
}

@Composable
private fun RowScope.Contador(numero: Int, rotulo: String) {
    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = numero.toString(),
            style = MaterialTheme.typography.headlineMedium,
            color = Cores.Texto,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = rotulo,
            style = MaterialTheme.typography.labelSmall,
            color = Cores.TextoSuave,
        )
    }
}

@Composable
private fun Fio() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(1.dp)
            .background(Cores.Fio.copy(alpha = 0.6f)),
    )
}

@Composable
private fun LinhaDeAcao(icone: ImageVector, titulo: String, detalhe: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icone, contentDescription = null, tint = Cores.Verde, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.titleSmall, color = Cores.Texto)
            Text(detalhe, style = MaterialTheme.typography.bodySmall, color = Cores.TextoSuave)
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Cores.TextoSuave,
            modifier = Modifier.size(20.dp),
        )
    }
}
