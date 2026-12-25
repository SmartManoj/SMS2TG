package com.papputech.sms2tg

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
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
    val rules = remember { loadRules(sharedPreferences).toMutableStateList() }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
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

        Text(
            text = "Rules",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .width(OutlinedTextFieldDefaults.MinWidth)
                .padding(top = 24.dp)
        )
        Text(
            text = "An SMS that matches the regex of a rule also goes to the chat of that rule.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.width(OutlinedTextFieldDefaults.MinWidth)
        )
        rules.forEachIndexed { i, rule ->
            Row(
                modifier = Modifier
                    .width(OutlinedTextFieldDefaults.MinWidth)
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Rule ${i + 1}")
                TextButton(onClick = { rules.removeAt(i) }) {
                    Text("Remove")
                }
            }
            // rules[i], not rule: a change can come before this row is composed again.
            OutlinedTextField(
                value = rule.name,
                onValueChange = { rules[i] = rules[i].copy(name = it) },
                label = { Text("Rule Name (optional)") },
                singleLine = true
            )
            OutlinedTextField(
                value = rule.regex,
                onValueChange = { rules[i] = rules[i].copy(regex = it) },
                label = { Text("Rule Regex") },
                singleLine = true
            )
            OutlinedTextField(
                value = rule.chatId,
                onValueChange = { rules[i] = rules[i].copy(chatId = it) },
                label = { Text("Rule Chat ID") },
                singleLine = true
            )
        }
        TextButton(onClick = { rules.add(Rule(name = "", regex = "", chatId = "")) }) {
            Text("Add Rule")
        }

        Button(onClick = {
            val error = settingsError(regex, rules)
            if (error != null) {
                android.widget.Toast.makeText(context, error, android.widget.Toast.LENGTH_LONG).show()
            } else with(sharedPreferences.edit()) {
                putString("bot_token", botToken)
                putString("chat_id", chatId)
                putString("regex", regex)
                putRules(rules.map { it.copy(name = it.name.trim(), chatId = it.chatId.trim()) })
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