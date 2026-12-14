package com.coffeedar.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

/** O texto que o Google Maps (ou qualquer app) compartilhou com o Coffeedar. */
data class TextoCompartilhado(val texto: String?, val assunto: String?)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val compartilhado = lerCompartilhamento(intent)
        setContent {
            CoffeedarTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    CoffeedarApp(compartilhado = compartilhado)
                }
            }
        }
    }

    private fun lerCompartilhamento(intent: Intent?): TextoCompartilhado? {
        if (intent?.action != Intent.ACTION_SEND) return null
        if (intent.type?.startsWith("text/") != true) return null
        return TextoCompartilhado(
            texto = intent.getStringExtra(Intent.EXTRA_TEXT),
            assunto = intent.getStringExtra(Intent.EXTRA_SUBJECT),
        )
    }
}

object Rotas {
    const val LISTA = "lista"
    const val LUGAR = "lugar/{id}"
    const val IMPORTAR = "importar"
    const val CONFIG = "config"
    const val LOG = "log/{id}"
    const val EDITAR_LUGAR = "lugarEdit?id={id}&wish={wish}"
    const val EDITAR_VISITA = "visita?placeId={placeId}&visitId={visitId}"

    fun lugar(id: String) = "lugar/$id"

    fun log(id: String) = "log/$id"

    fun editarLugar(id: String? = null, wish: Boolean = false) =
        "lugarEdit?id=${id.orEmpty()}&wish=$wish"

    fun editarVisita(placeId: String? = null, visitId: String? = null) =
        "visita?placeId=${placeId.orEmpty()}&visitId=${visitId.orEmpty()}"
}

@Composable
fun CoffeedarApp(
    viewModel: CoffeedarViewModel = viewModel(),
    compartilhado: TextoCompartilhado? = null,
) {
    val navController = rememberNavController()
    val lugarCompartilhado by viewModel.lugarCompartilhado.collectAsStateWithLifecycle()

    // Chegou um lugar compartilhado do mapa: abre o cadastro ja preenchido.
    LaunchedEffect(compartilhado) {
        if (compartilhado != null) {
            viewModel.receberCompartilhamento(compartilhado.texto, compartilhado.assunto)
        }
    }

    LaunchedEffect(lugarCompartilhado?.id) {
        if (lugarCompartilhado != null) {
            navController.navigate(Rotas.editarLugar(id = null, wish = true))
        }
    }

    NavHost(navController = navController, startDestination = Rotas.LISTA) {
        composable(Rotas.LISTA) {
            MainScreen(
                viewModel = viewModel,
                onNovaVisita = { placeId -> navController.navigate(Rotas.editarVisita(placeId = placeId)) },
                onNovoDesejo = { navController.navigate(Rotas.editarLugar(id = null, wish = true)) },
                onAbrirLugar = { lugar -> navController.navigate(Rotas.lugar(lugar.id)) },
                onAbrirLog = { visita -> navController.navigate(Rotas.log(visita.id)) },
                onConfiguracoes = { navController.navigate(Rotas.CONFIG) },
            )
        }

        composable(Rotas.CONFIG) {
            ConfigScreen(
                viewModel = viewModel,
                onVoltar = { voltar(navController) },
                onImportarConversa = { navController.navigate(Rotas.IMPORTAR) },
            )
        }

        composable(Rotas.IMPORTAR) {
            ImportScreen(
                viewModel = viewModel,
                onVoltar = { voltar(navController) },
            )
        }

        composable(
            route = Rotas.LUGAR,
            arguments = listOf(navArgument("id") { type = NavType.StringType }),
        ) { entry ->
            val id = entry.arguments?.getString("id")
            PlaceScreen(
                viewModel = viewModel,
                placeId = id,
                onVoltar = { voltar(navController) },
                onEditarLugar = { navController.navigate(Rotas.editarLugar(id = id)) },
                onNovaVisita = { navController.navigate(Rotas.editarVisita(placeId = id)) },
                onAbrirLog = { visita -> navController.navigate(Rotas.log(visita.id)) },
            )
        }

        composable(
            route = Rotas.LOG,
            arguments = listOf(navArgument("id") { type = NavType.StringType }),
        ) { entry ->
            val id = entry.arguments?.getString("id")
            LogScreen(
                viewModel = viewModel,
                visitId = id,
                onVoltar = { voltar(navController) },
                onEditar = { navController.navigate(Rotas.editarVisita(visitId = id)) },
                onAbrirLugar = { lugar -> navController.navigate(Rotas.lugar(lugar.id)) },
                onFuiDeNovo = { lugar -> navController.navigate(Rotas.editarVisita(placeId = lugar.id)) },
            )
        }

        composable(
            route = Rotas.EDITAR_LUGAR,
            arguments = listOf(
                navArgument("id") {
                    type = NavType.StringType
                    defaultValue = ""
                    nullable = true
                },
                navArgument("wish") {
                    type = NavType.BoolType
                    defaultValue = false
                },
            ),
        ) { entry ->
            PlaceEditScreen(
                viewModel = viewModel,
                placeId = entry.arguments?.getString("id").orEmpty().ifBlank { null },
                comoDesejo = entry.arguments?.getBoolean("wish") ?: false,
                onVoltar = { voltar(navController) },
            )
        }

        composable(
            route = Rotas.EDITAR_VISITA,
            arguments = listOf(
                navArgument("placeId") {
                    type = NavType.StringType
                    defaultValue = ""
                    nullable = true
                },
                navArgument("visitId") {
                    type = NavType.StringType
                    defaultValue = ""
                    nullable = true
                },
            ),
        ) { entry ->
            VisitEditScreen(
                viewModel = viewModel,
                placeId = entry.arguments?.getString("placeId").orEmpty().ifBlank { null },
                visitId = entry.arguments?.getString("visitId").orEmpty().ifBlank { null },
                onVoltar = { voltar(navController) },
            )
        }
    }
}

/** Volta uma tela, mas nunca tira a lista de baixo (isso deixava a tela preta). */
private fun voltar(navController: androidx.navigation.NavController) {
    if (navController.previousBackStackEntry != null) navController.popBackStack()
}
