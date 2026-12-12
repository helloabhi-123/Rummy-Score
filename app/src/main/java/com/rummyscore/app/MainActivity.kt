package com.rummyscore.app

import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.rummyscore.app.ui.RummyScoreApp
import com.rummyscore.app.online.OnlineViewModel

class MainActivity : ComponentActivity() {
    private val onlineModel: OnlineViewModel by viewModels()
    private val model: RummyScoreViewModel by viewModels { RummyScoreViewModel.Factory(application as RummyScoreApplication) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { RummyScoreApp(model, onlineModel) }
        intent.dataString?.let(onlineModel::receiveInvitation)
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.dataString?.let(onlineModel::receiveInvitation)
    }
}
