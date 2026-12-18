package com.zval.lineups

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.zval.lineups.ui.navigation.ZvalNavGraph
import com.zval.lineups.ui.theme.ZvalTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single-Activity Compose host with dark Edge-to-Edge bars and ACTION_VIEW / ACTION_SEND .zip intake.
 */
class MainActivity : ComponentActivity() {
    private val _pendingImportUri = MutableStateFlow<Uri?>(null)
    val pendingImportUri = _pendingImportUri.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        consumeExternalZipIntent(intent)

        val container = (application as ZvalApp).container
        setContent {
            ZvalTheme {
                ZvalNavGraph(
                    container = container,
                    pendingImportUri = pendingImportUri,
                    onClearPendingImportUri = ::clearPendingImportUri,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeExternalZipIntent(intent)
    }

    fun clearPendingImportUri() {
        _pendingImportUri.value = null
    }

    private fun consumeExternalZipIntent(incoming: Intent?) {
        if (incoming == null) return
        val uri: Uri? = when (incoming.action) {
            Intent.ACTION_VIEW -> incoming.data
            Intent.ACTION_SEND -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    incoming.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    incoming.getParcelableExtra(Intent.EXTRA_STREAM)
                }
            }
            else -> null
        }
        if (uri != null) {
            _pendingImportUri.value = uri
            // Clear consumed intent data so configuration changes never replay the import dialog.
            setIntent(Intent(Intent.ACTION_MAIN))
        }
    }
}
