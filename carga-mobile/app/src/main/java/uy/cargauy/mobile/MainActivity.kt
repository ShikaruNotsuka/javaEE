package uy.cargauy.mobile

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import uy.cargauy.mobile.navigation.CargaUyNavHost
import uy.cargauy.mobile.ui.theme.CargaUyTheme

class MainActivity : ComponentActivity() {

    private var deepLinkUri by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        deepLinkUri = extractGubUyDeepLink(intent)
        enableEdgeToEdge()
        setContent {
            CargaUyTheme {
                CargaUyNavHost(
                    deepLinkUri = deepLinkUri,
                    onDeepLinkConsumed = { deepLinkUri = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractGubUyDeepLink(intent)?.let { deepLinkUri = it }
    }

    private fun extractGubUyDeepLink(intent: Intent?): String? {
        val data = intent?.data ?: return null
        return if (data.scheme == "cargauy" && data.host == "login") {
            data.toString()
        } else {
            null
        }
    }
}
