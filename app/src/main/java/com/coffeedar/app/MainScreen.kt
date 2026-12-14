package com.coffeedar.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

enum class AbaPrincipal { INICIO, DIARIO, LUGARES, PERFIL }

/** A casca do app: as quatro abas e a barra de baixo com o Registrar no meio. */
@Composable
fun MainScreen(
    viewModel: CoffeedarViewModel,
    onNovaVisita: (String?) -> Unit,
    onNovoDesejo: () -> Unit,
    onAbrirLugar: (Place) -> Unit,
    onAbrirLog: (Visit) -> Unit,
    onImportarConversa: () -> Unit,
) {
    val todos by viewModel.lugares.collectAsStateWithLifecycle()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var aba by rememberSaveable { mutableStateOf(AbaPrincipal.INICIO) }
    var lugaresNoQueroIr by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(ui.mensagem) {
        val texto = ui.mensagem
        if (texto != null) {
            snackbarHostState.showSnackbar(texto)
            viewModel.mostrarMensagem(null)
        }
    }

    BackHandler(enabled = aba != AbaPrincipal.INICIO) { aba = AbaPrincipal.INICIO }

    Scaffold(
        containerColor = Cores.Fundo,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            BarraDeBaixo(
                aba = aba,
                onAba = { aba = it },
                onRegistrar = { onNovaVisita(null) },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (aba) {
                AbaPrincipal.INICIO -> InicioScreen(
                    viewModel = viewModel,
                    todos = todos,
                    ui = ui,
                    onBuscar = { aba = AbaPrincipal.DIARIO },
                    onVerDiario = { aba = AbaPrincipal.DIARIO },
                    onVerLugares = {
                        lugaresNoQueroIr = false
                        aba = AbaPrincipal.LUGARES
                    },
                    onVerQueroIr = {
                        lugaresNoQueroIr = true
                        aba = AbaPrincipal.LUGARES
                    },
                    onRegistrarEm = { lugar -> onNovaVisita(lugar.id) },
                    onNovoDesejo = onNovoDesejo,
                    onAbrirLugar = onAbrirLugar,
                    onAbrirLog = onAbrirLog,
                )
                AbaPrincipal.DIARIO -> DiarioScreen(
                    viewModel = viewModel,
                    todos = todos,
                    ui = ui,
                    onAbrirLog = onAbrirLog,
                )
                AbaPrincipal.LUGARES -> LugaresScreen(
                    viewModel = viewModel,
                    todos = todos,
                    ui = ui,
                    noQueroIr = lugaresNoQueroIr,
                    onTrocar = { lugaresNoQueroIr = it },
                    onAbrirLugar = onAbrirLugar,
                    onNovoDesejo = onNovoDesejo,
                )
                AbaPrincipal.PERFIL -> PerfilScreen(
                    viewModel = viewModel,
                    todos = todos,
                    onImportarConversa = onImportarConversa,
                )
            }
        }
    }
}

@Composable
private fun BarraDeBaixo(
    aba: AbaPrincipal,
    onAba: (AbaPrincipal) -> Unit,
    onRegistrar: () -> Unit,
) {
    Column(modifier = Modifier.background(Cores.Barra)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Cores.Fio.copy(alpha = 0.6f)),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ItemDaBarra(Icons.Filled.Home, "Início", aba == AbaPrincipal.INICIO) { onAba(AbaPrincipal.INICIO) }
            ItemDaBarra(Icons.Filled.AutoStories, "Diário", aba == AbaPrincipal.DIARIO) { onAba(AbaPrincipal.DIARIO) }
            ItemDaBarra(Icons.Filled.Add, "Registrar", false, cor = Cores.Bege, destaque = true, onClick = onRegistrar)
            ItemDaBarra(Icons.Filled.LocationOn, "Lugares", aba == AbaPrincipal.LUGARES) { onAba(AbaPrincipal.LUGARES) }
            ItemDaBarra(Icons.Filled.Person, "Perfil", aba == AbaPrincipal.PERFIL) { onAba(AbaPrincipal.PERFIL) }
        }
    }
}

@Composable
private fun RowScope.ItemDaBarra(
    icone: ImageVector,
    texto: String,
    ativo: Boolean,
    cor: Color? = null,
    destaque: Boolean = false,
    onClick: () -> Unit,
) {
    val tinta = cor ?: if (ativo) Cores.Verde else Cores.TextoSuave
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icone, contentDescription = null, tint = tinta, modifier = Modifier.size(if (destaque) 26.dp else 22.dp))
        Spacer(Modifier.height(4.dp))
        Text(
            text = texto,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (ativo || destaque) FontWeight.SemiBold else FontWeight.Medium,
            color = tinta,
            maxLines = 1,
        )
    }
}
