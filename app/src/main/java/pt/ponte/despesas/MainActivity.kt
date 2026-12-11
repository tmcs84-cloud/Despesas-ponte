package pt.ponte.despesas

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import pt.ponte.despesas.ui.App
import pt.ponte.despesas.ui.Tema

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) receberFatura(intent)
        setContent { Tema { App(vm) } }
        // Lembretes da leitura da luz e da água: pede autorização para notificações (Android 13+).
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {
                Lembretes.iniciar(this)
            }.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            Lembretes.iniciar(this)
        }
    }

    override fun onResume() {
        super.onResume()
        lembretesVersao++ // para o aviso no ecrã se atualizar
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receberFatura(intent)
    }

    /** Fatura (PDF ou foto) partilhada ou aberta a partir de outra aplicação. */
    private fun receberFatura(i: Intent?) {
        val uri: Uri? = when (i?.action) {
            Intent.ACTION_SEND ->
                if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else @Suppress("DEPRECATION") (i.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri)
            Intent.ACTION_VIEW -> i.data
            else -> null
        }
        if (uri != null) vm.faturaPartilhada = uri
    }
}
