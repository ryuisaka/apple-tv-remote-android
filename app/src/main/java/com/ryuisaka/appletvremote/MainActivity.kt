package com.ryuisaka.appletvremote

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import com.ryuisaka.appletvremote.protocol.HidCommand
import com.ryuisaka.appletvremote.ui.ConnectionState
import com.ryuisaka.appletvremote.ui.RemoteScreen
import com.ryuisaka.appletvremote.ui.RemoteViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: RemoteViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val colorScheme = darkColorScheme(
            primary = Color(0xFF3B82F6),
            secondary = Color(0xFF10B981),
            background = Color(0xFF0E1015),
            surface = Color(0xFF181C26)
        )

        setContent {
            MaterialTheme(colorScheme = colorScheme) {
                RemoteScreen(viewModel = viewModel)
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val state = viewModel.uiState.value
        if (state.connectionState == ConnectionState.CONNECTED && state.useHardwareVolumeKeys) {
            when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    viewModel.sendButton(HidCommand.VolumeUp)
                    return true
                }
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    viewModel.sendButton(HidCommand.VolumeDown)
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}
