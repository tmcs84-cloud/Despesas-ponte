package pt.onossobairro.al

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import pt.onossobairro.al.ui.App
import pt.onossobairro.al.ui.Tema

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Tema { App(vm) } }
    }

    override fun onRestart() {
        super.onRestart()
        // Ao voltar à aplicação, atualiza e volta a mostrar a próxima reserva.
        if (vm.configurado && vm.emEdicao == null) {
            vm.mostrarAlerta = true
            vm.carregar()
        }
    }
}
