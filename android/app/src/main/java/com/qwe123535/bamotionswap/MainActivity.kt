package com.qwe123535.bamotionswap

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import com.qwe123535.bamotionswap.ui.BAMotionSwapTheme
import com.qwe123535.bamotionswap.ui.ViewerScreen
import com.qwe123535.bamotionswap.ui.ViewerViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: ViewerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Diagnostics.log("ui", "MainActivity.onCreate")
        enableEdgeToEdge()
        if (savedInstanceState == null) viewModel.openFromLink(intent?.data)
        setContent {
            BAMotionSwapTheme(theme = viewModel.theme) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ViewerScreen(vm = viewModel)
                }
            }
        }
    }
}
