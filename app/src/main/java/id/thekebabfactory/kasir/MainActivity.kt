package id.thekebabfactory.kasir

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import id.thekebabfactory.kasir.ui.KFKasirRoot
import id.thekebabfactory.kasir.ui.theme.KFKasirTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KFKasirTheme {
                KFKasirRoot()
            }
        }
    }
}
