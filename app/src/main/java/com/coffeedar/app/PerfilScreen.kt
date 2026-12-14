package com.coffeedar.app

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
    viewModel: CoffeedarViewModel,
    todos: List<PlaceWithVisits>,
    onImportarConversa: () -> Unit,
) {
    val context = LocalContext.current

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

    val visitados = remember(todos) { todos.filter { it.visitCount > 0 } }
    val versao = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull().orEmpty()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Text(
            text = "Perfil",
            style = MaterialTheme.typography.headlineMedium,
            color = Cores.Texto,
            modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 14.dp),
        )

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

        Spacer(Modifier.height(26.dp))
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
