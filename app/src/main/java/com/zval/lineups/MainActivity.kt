package com.zval.lineups

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Phase 3 buildable Activity shell with ACTION_VIEW / ACTION_SEND external .zip intake already wired.
 * Phase 4 (Opus 5.5) replaces the placeholder composable with ZvalTheme + ZvalNavGraph.
 */
class MainActivity : ComponentActivity() {
    private val _pendingImportUri = MutableStateFlow<Uri?>(null)
    val pendingImportUri = _pendingImportUri.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeExternalZipIntent(intent)

        val container = (application as ZvalApp).container
        setContent {
            val agents by container.database.agentDao().observeAll().collectAsState(initial = emptyList())
            val maps by container.database.mapDao().observeAll().collectAsState(initial = emptyList())
            val pendingUri by pendingImportUri.collectAsState()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0F1216))
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Zval Core Ready (Phase 3)", color = Color(0xFFF1F5F9), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Snapshot loaded: ${maps.size} maps · ${agents.size} agents",
                    color = Color(0xFFF5A623),
                    fontSize = 14.sp,
                )
                if (pendingUri != null) {
                    Text("Pending .zip URI: $pendingUri", color = Color(0xFF2ECC71), fontSize = 12.sp)
                }
                Text(
                    "Awaiting Phase 4 Compose UI (see PHASE4_HANDOFF.md)",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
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
