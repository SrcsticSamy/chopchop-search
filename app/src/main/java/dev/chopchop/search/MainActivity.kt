package dev.chopchop.search

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Text

/**
 * Main launcher activity for ChopChop Search.
 *
 * FE Analogy: Analogous to the root App component or index route in a Single Page App.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Text("ChopChop Search")
        }
    }
}
