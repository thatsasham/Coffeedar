package com.coffeedar.app

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import java.io.File

/** Uma foto dentro do visualizador, com o que aparece escrito embaixo dela. */
data class FotoAberta(
    val arquivo: String,
    val titulo: String,
    val legenda: String = "",
)

/** O que o visualizador esta mostrando: as fotos e em qual delas comecar. */
data class Visualizacao(
    val fotos: List<FotoAberta>,
    val inicio: Int = 0,
)

/** As fotos de um log, prontas pro visualizador. */
fun fotosDoLog(visit: Visit, place: Place): List<FotoAberta> {
    val legenda = buildString {
        append(visit.visitedAt.asLongDate())
        if (visit.ordered.isNotBlank()) append(" · ${visit.ordered}")
    }
    return visit.photos.map { arquivo ->
        FotoAberta(arquivo = arquivo, titulo = place.name.ifBlank { "Sem nome" }, legenda = legenda)
    }
}

/**
 * Foto em tela cheia: desliza pro lado pra ver as outras, pinca ou toque duplo
 * pra dar zoom. Com [onUsarComoCapa], aparece o botao de capa do lugar
 * (recebe o arquivo, ou "" pra voltar a usar a foto mais recente).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VisualizadorDeFotos(
    visualizacao: Visualizacao,
    store: CoffeedarStore,
    onFechar: () -> Unit,
    capaAtual: String = "",
    onUsarComoCapa: ((String) -> Unit)? = null,
) {
    val fotos = visualizacao.fotos
    if (fotos.isEmpty()) {
        LaunchedEffect(Unit) { onFechar() }
        return
    }

    Dialog(
        onDismissRequest = onFechar,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val pager = rememberPagerState(
            initialPage = visualizacao.inicio.coerceIn(0, fotos.lastIndex),
        ) { fotos.size }
        var comZoom by remember { mutableStateOf(false) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            HorizontalPager(
                state = pager,
                userScrollEnabled = !comZoom,
                modifier = Modifier.fillMaxSize(),
            ) { pagina ->
                FotoComZoom(
                    arquivo = store.photoFile(fotos[pagina].arquivo),
                    ativa = pager.currentPage == pagina,
                    onZoom = { comZoom = it },
                )
            }

            IconButton(
                onClick = onFechar,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Fechar", tint = Color.White)
            }

            val atual = fotos[pager.currentPage.coerceIn(0, fotos.lastIndex)]
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                Text(
                    text = atual.titulo,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (atual.legenda.isNotBlank()) {
                    Text(
                        text = atual.legenda,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.8f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (fotos.size > 1) {
                    Text(
                        text = "${pager.currentPage + 1} de ${fotos.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.6f),
                    )
                }
                if (onUsarComoCapa != null) {
                    Spacer(Modifier.height(8.dp))
                    val ehACapa = capaAtual.isNotBlank() && capaAtual == atual.arquivo
                    OutlinedButton(
                        onClick = { onUsarComoCapa(if (ehACapa) "" else atual.arquivo) },
                    ) {
                        Text(
                            text = if (ehACapa) "É a capa · voltar pra mais recente" else "Usar como capa",
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FotoComZoom(
    arquivo: File,
    ativa: Boolean,
    onZoom: (Boolean) -> Unit,
) {
    var escala by remember { mutableFloatStateOf(1f) }
    var deslocamento by remember { mutableStateOf(Offset.Zero) }
    var tamanho by remember { mutableStateOf(IntSize.Zero) }
    val avisarZoom by rememberUpdatedState(onZoom)

    // Saiu da foto: ela volta ao tamanho normal.
    LaunchedEffect(ativa) {
        if (!ativa) {
            escala = 1f
            deslocamento = Offset.Zero
        }
    }

    fun limitar(ponto: Offset, zoom: Float): Offset {
        val maxX = tamanho.width * (zoom - 1f) / 2f
        val maxY = tamanho.height * (zoom - 1f) / 2f
        return Offset(ponto.x.coerceIn(-maxX, maxX), ponto.y.coerceIn(-maxY, maxY))
    }

    AsyncImage(
        model = arquivo,
        contentDescription = "Foto",
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { tamanho = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        if (escala > 1f) {
                            escala = 1f
                            deslocamento = Offset.Zero
                            avisarZoom(false)
                        } else {
                            escala = 2.5f
                            avisarZoom(true)
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val evento = awaitPointerEvent()
                        val doisDedos = evento.changes.count { it.pressed } > 1
                        // Com um dedo e sem zoom, deixo o gesto passar: e o deslizar entre fotos.
                        if (doisDedos || escala > 1f) {
                            val novaEscala = (escala * evento.calculateZoom()).coerceIn(1f, 5f)
                            escala = novaEscala
                            deslocamento = if (novaEscala > 1f) {
                                limitar(deslocamento + evento.calculatePan(), novaEscala)
                            } else {
                                Offset.Zero
                            }
                            avisarZoom(novaEscala > 1f)
                            evento.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (evento.changes.any { it.pressed })
                }
            }
            .graphicsLayer {
                scaleX = escala
                scaleY = escala
                translationX = deslocamento.x
                translationY = deslocamento.y
            },
    )
}
