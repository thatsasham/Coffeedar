package com.coffeedar.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CoffeedarTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    CoffeedarApp()
                }
            }
        }
    }
}

object Rotas {
    const val LISTA = "lista"
    const val DETALHE = "detalhe/{id}"
    const val EDITAR = "editar?id={id}"
    const val IMPORTAR = "importar"

    fun detalhe(id: String) = "detalhe/$id"
    fun editar(id: String? = null) = if (id == null) "editar?id=" else "editar?id=$id"
}

@Composable
fun CoffeedarApp(viewModel: VisitViewModel = viewModel()) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = Rotas.LISTA) {
        composable(Rotas.LISTA) {
            ListScreen(
                viewModel = viewModel,
                onAdicionar = { navController.navigate(Rotas.editar(null)) },
                onAbrir = { visita -> navController.navigate(Rotas.detalhe(visita.id)) },
                onImportarConversa = { navController.navigate(Rotas.IMPORTAR) },
            )
        }

        composable(Rotas.IMPORTAR) {
            ImportScreen(
                viewModel = viewModel,
                onVoltar = { navController.popBackStack() },
            )
        }

        composable(
            route = Rotas.DETALHE,
            arguments = listOf(navArgument("id") { type = NavType.StringType }),
        ) { entry ->
            val id = entry.arguments?.getString("id")
            DetailScreen(
                viewModel = viewModel,
                visitId = id,
                onVoltar = { navController.popBackStack() },
                onEditar = { navController.navigate(Rotas.editar(id)) },
            )
        }

        composable(
            route = Rotas.EDITAR,
            arguments = listOf(
                navArgument("id") {
                    type = NavType.StringType
                    defaultValue = ""
                    nullable = true
                }
            ),
        ) { entry ->
            val id = entry.arguments?.getString("id").orEmpty().ifBlank { null }
            EditScreen(
                viewModel = viewModel,
                visitId = id,
                onVoltar = { navController.popBackStack() },
            )
        }
    }
}
