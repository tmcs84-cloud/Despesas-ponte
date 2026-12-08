package pt.onossobairro.al.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/* Cores do O Nosso Bairro: vinho, papel e ocre. */
val Vinho = Color(0xFF7A2430)
val Ocre = Color(0xFFC77F1F)
val Aviso = Color(0xFFB3261E)
val Certo = Color(0xFF2E7D32)
val CorBooking = Color(0xFF003B95)
val CorAirbnb = Color(0xFFE0565B)
val CorPessoal = Color(0xFF4B5D45)

fun corPlataforma(p: String): Color = when (p) {
    "Booking" -> CorBooking
    "Airbnb" -> CorAirbnb
    else -> CorPessoal
}

private val Claro = lightColorScheme(
    primary = Vinho, onPrimary = Color.White,
    primaryContainer = Color(0xFFF6DADD), onPrimaryContainer = Color(0xFF3B0A12),
    secondary = Ocre, onSecondary = Color(0xFF1B1207),
    secondaryContainer = Color(0xFFF3E2C7), onSecondaryContainer = Color(0xFF2C1D05),
    background = Color(0xFFF7F4ED), surface = Color.White,
    surfaceVariant = Color(0xFFEFEAE1)
)

private val Escuro = darkColorScheme(
    primary = Color(0xFFF2A7B0), onPrimary = Color(0xFF4A0E18),
    primaryContainer = Color(0xFF5C1B24), onPrimaryContainer = Color(0xFFF6DADD),
    secondary = Color(0xFFE4A24C), onSecondary = Color(0xFF2C1D05),
    secondaryContainer = Color(0xFF4A3410), onSecondaryContainer = Color(0xFFF3E2C7),
    background = Color(0xFF1A1413), surface = Color(0xFF241C1B),
    surfaceVariant = Color(0xFF332926)
)

@Composable
fun Tema(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Escuro else Claro, content = content)
}
