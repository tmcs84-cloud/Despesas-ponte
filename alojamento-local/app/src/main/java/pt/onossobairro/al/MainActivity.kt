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
        // Alertas das reservas: pede autorização para notificações (Android 13+).
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {
                Alertas.iniciar(this)
                if (vm.carregado) Alertas.depoisDeCarregar(this, vm.reservas)
            }.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            Alertas.iniciar(this)
        }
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
