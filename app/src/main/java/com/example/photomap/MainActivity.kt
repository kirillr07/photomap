package com.example.photomap

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.photomap.ui.permissions.PermissionStatusScreen
import com.example.photomap.ui.theme.PhotomapTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PhotomapTheme {
                PermissionStatusScreen()
            }
        }
    }
}