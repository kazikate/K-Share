package com.kshare.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.wear.compose.material3.MaterialTheme
import com.kshare.core.KShareViewModel

class MainActivity : ComponentActivity() {
    private val vm: KShareViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Wear Compose Material 3 (1.5+) is the Material 3 Expressive design system for Wear OS.
        setContent { MaterialTheme { WearApp(vm) } }
    }
}
