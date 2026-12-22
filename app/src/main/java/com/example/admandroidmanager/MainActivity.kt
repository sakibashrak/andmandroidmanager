package com.example.admandroidmanager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.admandroidmanager.ui.AppRoot
import com.example.admandroidmanager.ui.theme.AdmandroidmanagerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as MdmApp
        setContent {
            AdmandroidmanagerTheme {
                AppRoot(app)
            }
        }
    }
}
