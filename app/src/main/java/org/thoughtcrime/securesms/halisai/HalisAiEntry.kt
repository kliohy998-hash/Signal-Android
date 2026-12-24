/*
 * Halis Mensagens contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package org.thoughtcrime.securesms.halisai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.signal.core.ui.compose.Scaffolds
import org.signal.core.ui.compose.SignalIcons
import org.thoughtcrime.securesms.R

/**
 * Separate Halis AI conversation screen (chat separado com a IA).
 *
 * This is intentionally disconnected from Signal conversations: nothing here
 * reads chats and nothing is sent to the AI provider except what the user
 * types in this screen, after an adult configured the provider on the device.
 */
@Composable
fun HalisAiEntry(onBack: () -> Unit) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val initialConfig = remember { HalisAiRepository.loadConfig(context) }
  var providerName by remember { mutableStateOf(initialConfig.providerName) }
  var baseUrl by remember { mutableStateOf(initialConfig.baseUrl) }
  var model by remember { mutableStateOf(initialConfig.model) }
  var apiKey by remember { mutableStateOf(initialConfig.apiKey) }

  val messages = remember { mutableStateListOf<HalisAiMessage>() }
  var input by remember { mutableStateOf("") }
  var sending by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf<String?>(null) }
  var savedNotice by remember { mutableStateOf(false) }

  val notConfiguredText = stringResource(R.string.HalisAi__not_configured)
  val requestFailedText = stringResource(R.string.HalisAi__request_failed)

  fun currentConfig(): HalisAiConfig = HalisAiConfig(
    providerName = providerName,
    baseUrl = baseUrl,
    model = model,
    apiKey = apiKey
  )

  fun send() {
    val text = input.trim()
    if (text.isEmpty() || sending) return
    val config = currentConfig()
    if (!HalisAiRepository.isConfigured(config)) {
      errorText = notConfiguredText
      return
    }
    errorText = null
    messages.add(HalisAiMessage(role = "user", content = text))
    input = ""
    sending = true
    val historySnapshot = messages.toList()
    scope.launch {
      try {
        val reply = withContext(Dispatchers.IO) {
          HalisAiRepository.sendChat(config, historySnapshot)
        }
        messages.add(HalisAiMessage(role = "assistant", content = reply))
      } catch (e: HalisAiException) {
        errorText = requestFailedText.format(e.message ?: "")
      } catch (e: Exception) {
        errorText = requestFailedText.format(e.message ?: "")
      } finally {
        sending = false
      }
    }
  }

  Scaffolds.Settings(
    title = stringResource(R.string.HalisAi__title),
    navigationContentDescription = stringResource(R.string.HalisAi__back),
    navigationIcon = SignalIcons.ArrowStart.imageVector,
    onNavigationClick = onBack
  ) { contentPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(contentPadding)
        .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Text(
        text = stringResource(R.string.HalisAi__subtitle),
        style = MaterialTheme.typography.bodyMedium
      )

      OutlinedTextField(
        value = providerName,
        onValueChange = { providerName = it },
        label = { Text(stringResource(R.string.HalisAi__provider_label)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )
      OutlinedTextField(
        value = baseUrl,
        onValueChange = { baseUrl = it },
        label = { Text(stringResource(R.string.HalisAi__base_url_label)) },
        placeholder = { Text("https://api.example.com/v1") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        modifier = Modifier.fillMaxWidth()
      )
      OutlinedTextField(
        value = model,
        onValueChange = { model = it },
        label = { Text(stringResource(R.string.HalisAi__model_label)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )
      OutlinedTextField(
        value = apiKey,
        onValueChange = { apiKey = it },
        label = { Text(stringResource(R.string.HalisAi__api_key_label)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth()
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {
          HalisAiRepository.saveConfig(context, currentConfig())
          savedNotice = true
        }) {
          Text(stringResource(R.string.HalisAi__save_config))
        }
        if (messages.isNotEmpty()) {
          TextButton(onClick = {
            messages.clear()
            errorText = null
          }) {
            Text(stringResource(R.string.HalisAi__clear))
          }
        }
      }
      if (savedNotice) {
        Text(
          text = stringResource(R.string.HalisAi__saved),
          style = MaterialTheme.typography.bodySmall
        )
      }

      LazyColumn(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        if (messages.isEmpty()) {
          item {
            Text(
              text = stringResource(R.string.HalisAi__empty_history),
              style = MaterialTheme.typography.bodyMedium
            )
          }
        }
        items(messages) { message ->
          Column {
            Text(
              text = if (message.role == "user") {
                stringResource(R.string.HalisAi__you)
              } else {
                stringResource(R.string.HalisAi__title)
              },
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary
            )
            Text(text = message.content, style = MaterialTheme.typography.bodyLarge)
          }
        }
      }

      if (errorText != null) {
        Text(
          text = errorText ?: "",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.error
        )
      }
      if (sending) {
        Text(
          text = stringResource(R.string.HalisAi__waiting),
          style = MaterialTheme.typography.bodyMedium
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        OutlinedTextField(
          value = input,
          onValueChange = { input = it },
          placeholder = { Text(stringResource(R.string.HalisAi__message_hint)) },
          modifier = Modifier.weight(1f)
        )
        Button(
          onClick = { send() },
          enabled = !sending && input.isNotBlank()
        ) {
          Text(stringResource(R.string.HalisAi__send))
        }
      }
    }
  }
}
