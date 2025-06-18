package com.papputech.sms2tg

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.papputech.sms2tg.ui.theme.SMS2TGTheme

class MainActivity : ComponentActivity() {
    private val SMS_PERMISSION_CODE = 101
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECEIVE_SMS), SMS_PERMISSION_CODE)
        }
        setContent {
            SMS2TGTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    ConfigScreen(modifier = Modifier.padding(innerPadding))
                }
            }
        }
    }
}

@Composable
fun ConfigScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val sharedPreferences = context.getSharedPreferences("sms2tg_prefs", Context.MODE_PRIVATE)
    var botToken by remember { mutableStateOf(sharedPreferences.getString("bot_token", "") ?: "") }
    var chatId by remember { mutableStateOf(sharedPreferences.getString("chat_id", "") ?: "") }
    var regex by remember { mutableStateOf(sharedPreferences.getString("regex", "") ?: "") }

    Column(
        modifier = modifier.padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OutlinedTextField(
            value = botToken,
            onValueChange = { botToken = it },
            label = { Text("Bot Token") }
        )
        OutlinedTextField(
            value = chatId,
            onValueChange = { chatId = it },
            label = { Text("Chat ID") }
        )
        OutlinedTextField(
            value = regex,
            onValueChange = { regex = it },
            label = { Text("Regex Filter (optional)") }
        )
        Button(onClick = {
            with(sharedPreferences.edit()) {
                putString("bot_token", botToken)
                putString("chat_id", chatId)
                putString("regex", regex)
                apply()
                android.widget.Toast.makeText(context, "Saved!", android.widget.Toast.LENGTH_SHORT).show()
            }
        }) {
            Text("Save")
        }
    }
}

@Preview(showBackground = true)
@Composable
fun ConfigScreenPreview() {
    SMS2TGTheme {
        ConfigScreen()
    }
}