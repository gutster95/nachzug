package app.nachzug

import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import app.nachzug.core.t
import app.nachzug.ui.App

class MainActivity : ComponentActivity() {
    private val model by viewModels<AppModel>()
    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(model::importUri) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) receive(intent)
        setContent { App(model, onPaste = ::paste, onOpenFile = { picker.launch(arrayOf("*/*")) }) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    private fun paste() {
        val clip = getSystemService(ClipboardManager::class.java).primaryClip
        val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
        if (text.isNullOrBlank()) model.message = t("Die Zwischenablage ist leer. Kopiere zuerst das PGN deiner Partie.", "The clipboard is empty. Copy the PGN of your game first.")
        else model.importText(text)
    }

    private fun receive(intent: Intent) {
        // Relaunched from the recent apps: do not run the old import again
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                if (uri != null) model.importUri(uri) else model.importText(intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString())
            }
            Intent.ACTION_VIEW -> intent.data?.let(model::importUri)
        }
    }
}
