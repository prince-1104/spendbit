package com.expnso.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.expnso.app.ui.AppUi
import com.expnso.app.ui.ExpnsoTheme
import com.expnso.app.ui.MainViewModel

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) follow(intent)
        setContent { ExpnsoTheme { AppUi(model) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        follow(intent)
    }

    /** expnso://add and expnso://payment/<id>, sent by our own notifications and tile. */
    private fun follow(intent: Intent) {
        val uri = intent.data ?: return
        when (uri.host) {
            "add" -> model.addPayment()
            "payment" -> uri.lastPathSegment?.toLongOrNull()?.let(model::editPayment)
        }
    }
}
