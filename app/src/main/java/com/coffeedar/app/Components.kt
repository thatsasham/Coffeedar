package com.coffeedar.app

import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

/**
 * Estrelinhas da nota: contorno verde quando vazia, tom de cafe quando cheia.
 * Se [onRatingChange] for nulo, e so leitura.
 */
@Composable
fun StarRating(
    rating: Int,
    modifier: Modifier = Modifier,
    starSize: Int = 20,
    onRatingChange: ((Int) -> Unit)? = null,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        (1..5).forEach { index ->
            val marcada = index <= rating
            Icon(
                imageVector = if (marcada) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = "Nota $index",
                tint = if (marcada) Cores.Bege else Cores.VerdeBorda,
                modifier = Modifier
                    .size(starSize.dp)
                    .then(
                        if (onRatingChange != null) {
                            Modifier.clickable { onRatingChange(if (rating == index) 0 else index) }
                        } else {
                            Modifier
                        }
                    ),
            )
        }
    }
}

/** Faixa na borda esquerda do card, na cor do veredito. Vai depois do clip e do fundo. */
fun Modifier.faixaDoVeredito(verdict: Verdict): Modifier = drawBehind {
    drawRect(color = corDoVeredito(verdict), size = Size(5.dp.toPx(), size.height))
}

/** A bolinha do veredito, sozinha. */
@Composable
fun PontoDoVeredito(verdict: Verdict, modifier: Modifier = Modifier, tamanho: Int = 8) {
    Box(
        modifier = modifier
            .size(tamanho.dp)
            .clip(CircleShape)
            .background(corDoVeredito(verdict)),
    )
}

/** Pilula do veredito: bolinha + nome, na cor dele. */
@Composable
fun VerdictBadge(verdict: Verdict, modifier: Modifier = Modifier) {
    val cor = corDoVeredito(verdict)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .border(1.dp, cor.copy(alpha = 0.45f), RoundedCornerShape(50))
            .background(cor.copy(alpha = 0.10f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PontoDoVeredito(verdict, tamanho = 7)
        Text(
            text = verdict.label,
            style = MaterialTheme.typography.labelMedium,
            color = cor,
            maxLines = 1,
        )
    }
}

/** Quadro pra quando o log nao tem foto: a xicara apagadinha. */
@Composable
fun SemFoto(modifier: Modifier = Modifier, icone: Int = 28) {
    Box(
        modifier = modifier.background(Cores.Interno),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Coffee,
            contentDescription = null,
            tint = Cores.TextoSuave.copy(alpha = 0.35f),
            modifier = Modifier.size(icone.dp),
        )
    }
}

@Composable
private fun Foto(nome: String, store: CoffeedarStore, modifier: Modifier) {
    AsyncImage(
        model = store.photoFile(nome),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.background(Cores.Interno),
    )
}

/**
 * Ate 3 fotos montadas como se fossem uma so: 1 inteira; 2 lado a lado;
 * 3 ou mais = uma grande a esquerda e duas empilhadas a direita.
 * Ocupa o tamanho que o [modifier] der (quem chama recorta os cantos).
 */
@Composable
fun Montagem(
    fotos: List<String>,
    store: CoffeedarStore,
    modifier: Modifier = Modifier,
    icone: Int = 28,
) {
    val fresta = 2.dp
    when {
        fotos.isEmpty() -> SemFoto(modifier, icone)
        fotos.size == 1 -> Foto(fotos[0], store, modifier)
        fotos.size == 2 -> Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(fresta)) {
            Foto(fotos[0], store, Modifier.weight(1f).fillMaxHeight())
            Foto(fotos[1], store, Modifier.weight(1f).fillMaxHeight())
        }
        else -> Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(fresta)) {
            Foto(fotos[0], store, Modifier.weight(1.6f).fillMaxHeight())
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(fresta),
            ) {
                Foto(fotos[1], store, Modifier.weight(1f).fillMaxWidth())
                Foto(fotos[2], store, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

/** Pilula de filtro / ordenacao. */
@Composable
fun Pilula(
    texto: String,
    selecionada: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    ponto: Color? = null,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (selecionada) Cores.Verde else Color.Transparent)
            .border(1.dp, if (selecionada) Cores.Verde else Cores.Fio, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (ponto != null && !selecionada) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(ponto))
        }
        Text(
            text = texto,
            style = MaterialTheme.typography.labelMedium,
            color = if (selecionada) Cores.SobreBege else Cores.TextoSuave,
            maxLines = 1,
        )
    }
}

/** Botao principal: pilula bege. */
@Composable
fun BotaoBege(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icone: ImageVector? = null,
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(50))
            .background(Cores.Bege)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icone != null) {
            Icon(icone, contentDescription = null, tint = Cores.SobreBege, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = texto,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = Cores.SobreBege,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Botao secundario: pilula so com o contorno verde. */
@Composable
fun BotaoContorno(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icone: ImageVector? = null,
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(50))
            .border(BorderStroke(1.dp, Cores.VerdeBorda), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icone != null) {
            Icon(icone, contentDescription = null, tint = Cores.Verde, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = texto,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = Cores.Verde,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Rotulo pequeno, em caixa alta e espacado: "DEZEMBRO 2026", "PEDIDO"... */
@Composable
fun Rotulo(texto: String, modifier: Modifier = Modifier, cor: Color = Cores.TextoSuave) {
    Text(
        text = texto.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        letterSpacing = 1.4.sp,
        color = cor,
        modifier = modifier,
    )
}

/** Titulo de secao, com um atalho opcional a direita ("Ver diario"). */
@Composable
fun TituloDeSecao(
    texto: String,
    modifier: Modifier = Modifier,
    atalho: String? = null,
    onAtalho: () -> Unit = {},
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = texto,
            style = MaterialTheme.typography.titleMedium,
            color = Cores.Texto,
            modifier = Modifier.weight(1f),
        )
        if (atalho != null) {
            Text(
                text = atalho,
                style = MaterialTheme.typography.labelMedium,
                color = Cores.Verde,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onAtalho)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }
}

/** Campo de busca em pilula. */
@Composable
fun CampoDeBusca(
    valor: String,
    onChange: (String) -> Unit,
    dica: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(50))
            .background(Cores.Cartao)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, contentDescription = null, tint = Cores.TextoSuave, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (valor.isEmpty()) {
                Text(
                    text = dica,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Cores.TextoSuave,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = valor,
                onValueChange = onChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = Cores.Texto),
                cursorBrush = SolidColor(Cores.Verde),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (valor.isNotEmpty()) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Limpar busca",
                tint = Cores.TextoSuave,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable { onChange("") }
                    .padding(4.dp),
            )
        }
    }
}

/** Botao redondo de icone, pros cabecalhos. */
@Composable
fun BotaoDeIcone(
    icone: ImageVector,
    descricao: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cor: Color = Cores.Texto,
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Cores.Cartao)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icone, contentDescription = descricao, tint = cor, modifier = Modifier.size(20.dp))
    }
}

/** Aviso de lista vazia, centralizado. */
@Composable
fun Vazio(
    titulo: String,
    detalhe: String,
    modifier: Modifier = Modifier,
    acao: (@Composable () -> Unit)? = null,
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            Icon(
                Icons.Filled.Coffee,
                contentDescription = null,
                tint = Cores.VerdeBorda,
                modifier = Modifier.size(44.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text(titulo, style = MaterialTheme.typography.titleMedium, color = Cores.Texto)
            Spacer(Modifier.height(6.dp))
            Text(
                text = detalhe,
                style = MaterialTheme.typography.bodyMedium,
                color = Cores.TextoSuave,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            if (acao != null) {
                Spacer(Modifier.height(18.dp))
                acao()
            }
        }
    }
}

/** As tags de um log, so pra ler. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagsDoLog(tags: List<String>, modifier: Modifier = Modifier) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        tags.forEach { tag ->
            Text(
                text = tag,
                style = MaterialTheme.typography.labelMedium,
                color = Cores.Verde,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Cores.Fio.copy(alpha = 0.55f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}

/** Escolher as tags do pedido: toca pra marcar/desmarcar, e "+ Nova" cria outra. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SeletorDeTags(
    catalogo: List<String>,
    selecionadas: List<String>,
    onTrocar: (String) -> Unit,
    onNova: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Uma tag do log que saiu do catalogo continua aparecendo, pra dar pra desmarcar.
    val todas = catalogo + selecionadas.filter { it !in catalogo }
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        todas.forEach { tag ->
            Pilula(texto = tag, selecionada = tag in selecionadas, onClick = { onTrocar(tag) })
        }
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .border(1.dp, Cores.Bege.copy(alpha = 0.6f), RoundedCornerShape(50))
                .clickable(onClick = onNova)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("+ Nova", style = MaterialTheme.typography.labelMedium, color = Cores.Bege)
        }
    }
}

/** Dialogo de um campo so: criar ou renomear uma tag. */
@Composable
fun DialogoDeTag(
    titulo: String,
    inicial: String,
    confirmar: String,
    onConfirmar: (String) -> Unit,
    onFechar: () -> Unit,
    onExcluir: (() -> Unit)? = null,
    ajuda: String? = null,
) {
    var texto by remember { mutableStateOf(inicial) }
    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text(titulo) },
        text = {
            Column {
                OutlinedTextField(
                    value = texto,
                    onValueChange = { texto = it },
                    singleLine = true,
                    label = { Text("Nome da tag") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                if (ajuda != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(ajuda, style = MaterialTheme.typography.bodySmall, color = Cores.TextoSuave)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (texto.isNotBlank()) onConfirmar(texto) }) { Text(confirmar) }
        },
        dismissButton = {
            Row {
                if (onExcluir != null) {
                    TextButton(onClick = onExcluir) { Text("Excluir", color = Cores.NaoVoltaria) }
                }
                TextButton(onClick = onFechar) { Text("Cancelar") }
            }
        },
    )
}
