package app.hush.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.hush.net.FailKind
import app.hush.net.PlayFailure

/** Plain steps for when YouTube blocks this connection. */
@Composable
fun BlockedFixDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Dusk.Surface,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got it") } },
        title = { Text("How to fix it", color = Dusk.Text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "YouTube sometimes blocks a connection for a while. It is not caused by Hush or your phone. Try these, in order:",
                    fontSize = 14.sp,
                    color = Dusk.Text
                )
                Text("1. Switch between Wi-Fi and mobile data.", fontSize = 14.sp, color = Dusk.Text)
                Text("2. Turn airplane mode on for 30 seconds, then off.", fontSize = 14.sp, color = Dusk.Text)
                Text("3. Wait an hour. These blocks usually clear on their own.", fontSize = 14.sp, color = Dusk.Text)
                Text("4. Restart your router.", fontSize = 14.sp, color = Dusk.Text)
                Text(
                    "Hush tests the connection every few minutes and goes back to normal by itself.",
                    fontSize = 12.sp,
                    color = Dusk.Muted
                )
            }
        }
    )
}

/** The message under the player controls when a song could not be played. */
@Composable
fun PlayFailureBanner(failure: PlayFailure, onRetry: () -> Unit, onSkip: () -> Unit) {
    var showFix by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .background(Dusk.Surface, RoundedCornerShape(16.dp))
            .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 2.dp)
    ) {
        Text(failure.message, fontSize = 13.sp, color = Dusk.Text, modifier = Modifier.padding(end = 12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            when (failure.kind) {
                FailKind.BLOCKED -> {
                    TextButton(onClick = { showFix = true }) { Text("How to fix") }
                    TextButton(onClick = onRetry) { Text("Retry") }
                }
                FailKind.OTHER -> {
                    TextButton(onClick = { clipboard.setText(AnnotatedString(failure.details)) }) { Text("Copy details") }
                    TextButton(onClick = onRetry) { Text("Retry") }
                    TextButton(onClick = onSkip) { Text("Skip") }
                }
                else -> {
                    TextButton(onClick = onRetry) { Text("Retry") }
                    TextButton(onClick = onSkip) { Text("Skip") }
                }
            }
        }
    }
    if (showFix) BlockedFixDialog { showFix = false }
}

/** A thin notice at the top of Home while YouTube is blocking this connection. */
@Composable
fun BlockBanner() {
    var showFix by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .background(Dusk.Surface, RoundedCornerShape(16.dp))
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "YouTube is temporarily blocking this connection.",
            fontSize = 13.sp,
            color = Dusk.Text,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = { showFix = true }) { Text("How to fix") }
    }
    if (showFix) BlockedFixDialog { showFix = false }
}
