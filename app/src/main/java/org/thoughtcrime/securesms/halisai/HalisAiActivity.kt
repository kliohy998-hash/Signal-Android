/*
 * Halis Mensagens contributors
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package org.thoughtcrime.securesms.halisai

import android.os.Bundle
import androidx.activity.compose.setContent
import org.signal.core.ui.compose.theme.SignalTheme
import org.thoughtcrime.securesms.PassphraseRequiredActivity
import org.thoughtcrime.securesms.util.DynamicNoActionBarTheme
import org.thoughtcrime.securesms.util.DynamicTheme

/**
 * Hosts the separate Halis AI chat. Opened from App Settings; like every
 * other screen in the app it sits behind the app passphrase lock.
 */
class HalisAiActivity : PassphraseRequiredActivity() {

  private val dynamicTheme: DynamicTheme = DynamicNoActionBarTheme()

  override fun onCreate(savedInstanceState: Bundle?, ready: Boolean) {
    dynamicTheme.onCreate(this)
    super.onCreate(savedInstanceState, ready)
    setContent {
      SignalTheme {
        HalisAiEntry(onBack = ::finish)
      }
    }
  }

  override fun onResume() {
    super.onResume()
    dynamicTheme.onResume(this)
  }
}
