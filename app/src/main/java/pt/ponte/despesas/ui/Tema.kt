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

@Composable
fun Tema(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Escuro else Claro, content = content)
}
