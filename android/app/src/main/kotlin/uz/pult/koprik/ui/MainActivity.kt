package uz.pult.koprik.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import uz.pult.koprik.PultApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as PultApp).container
        val factory = viewModelFactory { initializer { MainViewModel(container) } }
        setContent {
            KoprikTheme {
                MainScreen(viewModel(factory = factory))
            }
        }
    }
}
