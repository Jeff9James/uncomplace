package app.uncomplace.ui.crash

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

/**
 * The last crash, on the screen, instead of a launcher that will not open.
 *
 * It replaces the home screen for exactly one launch: the trace is here, selectable and copyable
 * in one tap, and the second button clears it and goes on into the launcher. A launcher that dies
 * before its first frame otherwise gives nothing to work with, which is where the last two
 * releases went.
 */
@Composable
fun CrashReportScreen(
    report: String,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }

    Scaffold(modifier = modifier.fillMaxSize()) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "The launcher closed on the last launch",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "This is what it threw. Copy it and send it on, then clear it and carry on.",
                style = MaterialTheme.typography.bodySmall,
            )
            // A trace is a column of names, and wrapping it breaks them in the middle: the reader
            // then has to guess where HomeViewModel ends and HomeViewModel.kt begins. So the text
            // never wraps; the pane scrolls sideways instead, and every line stays whole.
            SelectionContainer(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                Box(Modifier.horizontalScroll(rememberScrollState())) {
                    Text(
                        text = report,
                        softWrap = false,
                        style = MaterialTheme.typography.bodySmall.copy(
                            // The one place the platform monospace stays: this is a crash log,
                            // shell output rather than UI type, and a log set in a display face
                            // is harder to read, not more of the theme. Documented in TYPE-SCALE.md.
                            fontFamily = FontFamily.Monospace,
                        ),
                    )
                }
            }
            Button(shape = MaterialTheme.shapes.small, onClick = {
                    copyToClipboard(context, report)
                    copied = true
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (copied) "Copied" else "Copy the trace")
            }
            TextButton(shape = MaterialTheme.shapes.small, onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
                Text("Clear it and open the launcher")
            }
        }
    }
}

private fun copyToClipboard(context: Context, report: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("uncomplace crash", report))
}
