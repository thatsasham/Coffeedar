package com.coffeedar.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** A paleta "verde garrafa" do mockup. O app e escuro, sempre. */
object Cores {
    val Fundo = Color(0xFF15110D)
    val Cartao = Color(0xFF211A14)
    val Interno = Color(0xFF2B221A)
    val Barra = Color(0xFF1A1410)
    val Texto = Color(0xFFF3E9DC)
    val TextoSuave = Color(0xFFB3A391)
    val TextoCartao = Color(0xFFD9CBBB)
    val Verde = Color(0xFF8FA392)
    val VerdeBorda = Color(0xFF5F7562)
    val Fio = Color(0xFF34413A)
    val Bege = Color(0xFFC4A387)
    val SobreBege = Color(0xFF16120E)
    val Terracota = Color(0xFFC98B78)

    // Veredito: cores bem separadas, pra bater o olho e entender.
    val Voltaria = Color(0xFF7CC98A)
    val Talvez = Color(0xFFE8B84A)
    val NaoVoltaria = Color(0xFFE5604D)
}

fun corDoVeredito(verdict: Verdict): Color = when (verdict) {
    Verdict.VOLTARIA -> Cores.Voltaria
    Verdict.TALVEZ -> Cores.Talvez
    Verdict.NAO_VOLTARIA -> Cores.NaoVoltaria
}

val SpaceGrotesk = FontFamily(
    Font(R.font.space_grotesk_medium, FontWeight.Medium),
    Font(R.font.space_grotesk_semibold, FontWeight.SemiBold),
    Font(R.font.space_grotesk_bold, FontWeight.Bold),
)

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

private val Esquema = darkColorScheme(
    primary = Cores.Verde,
    onPrimary = Cores.SobreBege,
    primaryContainer = Cores.Bege,
    onPrimaryContainer = Cores.SobreBege,
    secondary = Cores.Bege,
    onSecondary = Cores.SobreBege,
    secondaryContainer = Cores.Fio,
    onSecondaryContainer = Cores.Texto,
    tertiary = Cores.Verde,
    onTertiary = Cores.SobreBege,
    tertiaryContainer = Cores.Fio,
    onTertiaryContainer = Cores.Texto,
    background = Cores.Fundo,
    onBackground = Cores.Texto,
    surface = Cores.Cartao,
    onSurface = Cores.Texto,
    surfaceVariant = Cores.Interno,
    onSurfaceVariant = Cores.TextoSuave,
    surfaceTint = Cores.Cartao,
    surfaceContainerLowest = Cores.Fundo,
    surfaceContainerLow = Cores.Cartao,
    surfaceContainer = Cores.Cartao,
    surfaceContainerHigh = Cores.Interno,
    surfaceContainerHighest = Cores.Interno,
    inverseSurface = Cores.Texto,
    inverseOnSurface = Cores.SobreBege,
    inversePrimary = Cores.VerdeBorda,
    outline = Cores.VerdeBorda,
    outlineVariant = Cores.Fio,
    error = Cores.Terracota,
    onError = Cores.SobreBege,
)

private fun titulo(tamanho: Int, peso: FontWeight = FontWeight.SemiBold, altura: Int = tamanho + 6) =
    TextStyle(fontFamily = SpaceGrotesk, fontWeight = peso, fontSize = tamanho.sp, lineHeight = altura.sp)

private fun corpo(tamanho: Int, peso: FontWeight = FontWeight.Normal, altura: Int = tamanho + 6) =
    TextStyle(fontFamily = Inter, fontWeight = peso, fontSize = tamanho.sp, lineHeight = altura.sp)

private val Tipografia = Typography(
    displayLarge = titulo(40, FontWeight.Bold),
    displayMedium = titulo(34, FontWeight.Bold),
    displaySmall = titulo(30, FontWeight.Bold),
    headlineLarge = titulo(30, FontWeight.Bold),
    headlineMedium = titulo(26, FontWeight.Bold),
    headlineSmall = titulo(24, FontWeight.Bold),
    titleLarge = titulo(20),
    titleMedium = titulo(17),
    titleSmall = titulo(15, FontWeight.Medium),
    bodyLarge = corpo(16, altura = 24),
    bodyMedium = corpo(14, altura = 20),
    bodySmall = corpo(12, altura = 17),
    labelLarge = corpo(14, FontWeight.Medium),
    labelMedium = corpo(12, FontWeight.Medium),
    labelSmall = corpo(11, FontWeight.Medium),
)

@Composable
fun CoffeedarTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Esquema,
        typography = Tipografia,
        content = content,
    )
}
