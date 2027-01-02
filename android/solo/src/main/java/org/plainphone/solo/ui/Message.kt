// SPDX-License-Identifier: Apache-2.0
// Copyright 2027 The Plainphone authors
package org.plainphone.solo.ui

import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.plainphone.solo.BuildConfig
import org.plainphone.solo.R

fun mailIntent(idea: Boolean, body: String): Intent {
    val subject = if (idea) "Plainphone: idea" else "Plainphone: bug"
    val address = "mailto:support@plainphone.org?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}"
    return Intent(Intent.ACTION_SENDTO, address.toUri())
        .putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, body)
}

@Composable
fun Message() {
    val context = LocalContext.current
    var idea by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    val info = stringResource(R.string.device, BuildConfig.VERSION_NAME, Build.VERSION.RELEASE, Build.MODEL)
    val canMail = remember { mailIntent(false, "").resolveActivity(context.packageManager) != null }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FilterChip(!idea, { idea = false }, { Text(stringResource(R.string.bug)) })
        FilterChip(idea, { idea = true }, { Text(stringResource(R.string.idea)) })
    }
    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 4,
        label = { Text(stringResource(R.string.your_message)) })
    Text(stringResource(R.string.included), style = MaterialTheme.typography.titleLarge)
    Text(info)
    Primary(stringResource(if (canMail) R.string.mail else R.string.share), text.isNotBlank()) {
        val body = "${text.trim()}\n\n$info"
        val mail = mailIntent(idea, body)
        if (!canMail || runCatching { context.startActivity(mail) }.isFailure) {
            val share = Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, mail.getStringExtra(Intent.EXTRA_SUBJECT))
                .putExtra(Intent.EXTRA_TEXT, body)
            context.tryStart(Intent.createChooser(share, null))
        }
    }
}
