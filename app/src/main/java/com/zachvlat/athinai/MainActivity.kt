package com.zachvlat.athinai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.zachvlat.athinai.ui.AthinaiAppRoot
import com.zachvlat.athinai.ui.theme.AthinaiTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AthinaiTheme {
                AthinaiAppRoot()
            }
        }
    }
}
