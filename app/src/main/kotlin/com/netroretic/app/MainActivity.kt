package com.netroretic.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.netroretic.app.ui.NetroReticApp
import com.netroretic.app.ui.theme.NetroReticTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NetroReticTheme {
                NetroReticApp()
            }
        }
    }
}
