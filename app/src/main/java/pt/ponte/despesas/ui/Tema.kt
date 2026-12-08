package pt.ponte.despesas.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Pinho = Color(0xFF1F4D3A)
val Ocre = Color(0xFFC77F1F)
val Aviso = Color(0xFFB3261E)
val Certo = Color(0xFF2E7D32)

private val Claro = lightColorScheme(
    primary = Pinho, onPrimary = Color.White,
    primaryContainer = Color(0xFFD5E8DC), onPrimaryContainer = Color(0xFF0B2A1E),
    secondary = Ocre, onSecondary = Color(0xFF1B1207),
    secondaryContainer = Color(0xFFF3E2C7), onSecondaryContainer = Color(0xFF2C1D05),
    background = Color(0xFFF4F7F4), surface = Color.White,
    surfaceVariant = Color(0xFFE6ECE7)
)

private val Escuro = darkColorScheme(
    primary = Color(0xFF8FD3AE), onPrimary = Color(0xFF00391F),
    primaryContainer = Color(0xFF1F4D3A), onPrimaryContainer = Color(0xFFD5E8DC),
    secondary = Color(0xFFE4A24C), onSecondary = Color(0xFF2C1D05),
    secondaryContainer = Color(0xFF4A3410), onSecondaryContainer = Color(0xFFF3E2C7),
    background = Color(0xFF0F1A15), surface = Color(0xFF15231C),
    surfaceVariant = Color(0xFF22332A)
)

/* Código de cores dos campos:
 *  - amarelo  = campo para preencher;
 *  - cinzento = valor automático da folha, bloqueado (carrega no lápis para alterar);
 *  - laranja  = valor automático que desbloqueaste e estás a alterar à mão. */
data class CoresCampo(val fundo: Color, val borda: Color, val texto: Color)

@Composable
fun corPreencher() = if (isSystemInDarkTheme())
    CoresCampo(Color(0xFF3A3212), Color(0xFFE4C04C), Color(0xFFFFF3C4))
else CoresCampo(Color(0xFFFFF6D6), Color(0xFFD9A400), Color(0xFF2C2205))

@Composable
fun corBloqueado() = if (isSystemInDarkTheme())
    CoresCampo(Color(0xFF2B3330), Color(0xFF5E6B66), Color(0xFFB8C4BF))
else CoresCampo(Color(0xFFE9ECEB), Color(0xFFB5BDBA), Color(0xFF4F5A56))

@Composable
fun corDesbloqueado() = if (isSystemInDarkTheme())
    CoresCampo(Color(0xFF45240F), Color(0xFFFF9A5A), Color(0xFFFFDCC6))
else CoresCampo(Color(0xFFFFE6D5), Color(0xFFE06A1B), Color(0xFF3A1B05))

/* Cor de cada tipo de despesa, para separar bem as secções. */
val CorAgua = Color(0xFF1C6FB5)
val CorLuz = Color(0xFFD08A00)
val CorInternet = Color(0xFF6B45B8)

fun corDoTipo(tipo: String): Color = when (tipo) {
    "agua" -> CorAgua
    "luz" -> CorLuz
    else -> CorInternet
}

@Composable
fun Tema(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Escuro else Claro, content = content)
}
