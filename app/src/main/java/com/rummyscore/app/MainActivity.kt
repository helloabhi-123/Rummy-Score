package com.rummyscore.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.rummyscore.app.ui.RummyScoreApp

class MainActivity : ComponentActivity() {
    private val model: RummyScoreViewModel by viewModels { RummyScoreViewModel.Factory(application as RummyScoreApplication) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { RummyScoreApp(model) }
    }
}
