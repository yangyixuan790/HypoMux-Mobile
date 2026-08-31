package com.hypostasis.cat.hypomux.mobile

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.hypostasis.cat.hypomux.mobile.ui.navigation.HypoMuxApp
import com.hypostasis.cat.hypomux.mobile.ui.state.EngineViewModel
import com.hypostasis.cat.hypomux.mobile.ui.theme.HypoMuxTheme

class MainActivity : ComponentActivity() {

    private val viewModel: EngineViewModel by viewModels()

    private val notifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* result ignored; notification is best-effort */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            val dark by viewModel.darkTheme.collectAsState()
            val dynamic by viewModel.dynamicColor.collectAsState()
            HypoMuxTheme(darkTheme = dark, dynamicColor = dynamic) {
                HypoMuxApp(viewModel = viewModel)
            }
        }
    }
}
