package app.uncomplace.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.uncomplace.R
import app.uncomplace.perf.FrameStats
import app.uncomplace.perf.StartupTiming
import java.util.Locale

/**
 * The numbers, on the device, so "it feels laggy" becomes a measurement. Everything here is
 * measured on the phone that is running it: cold start from process start to first frame, and
 * a rolling window of the last 180 frames for average, p95 and jank.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PerfSheet(
    stats: FrameStats,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            ListItem(
                supportingContent = {
                    Text(
                        text = stringResource(R.string.perf_body),
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
            ) {
                Text(stringResource(R.string.perf_title), style = MaterialTheme.typography.titleLarge)
            }
            HorizontalDivider()
            PerfRow(stringResource(R.string.perf_cold_start), coldStart())
            PerfRow(stringResource(R.string.perf_average), ms(stats.averageFrameMs))
            PerfRow(stringResource(R.string.perf_p95), ms(stats.p95FrameMs))
            PerfRow(stringResource(R.string.perf_jank), percent(stats.jankPercent))
            PerfRow(stringResource(R.string.perf_frames), "${stats.frames} / ${stats.jankyFrames}")
            PerfRow(stringResource(R.string.perf_refresh), "${stats.refreshHz} Hz")
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PerfRow(label: String, value: String) {
    ListItem(
        supportingContent = { Text(value, style = MaterialTheme.typography.bodyLarge) },
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall)
    }
}

private fun coldStart(): String =
    if (StartupTiming.firstFrameMs < 0.0) "-" else ms(StartupTiming.firstFrameMs)

private fun ms(value: Double): String = String.format(Locale.US, "%.1f ms", value)

private fun percent(value: Double): String = String.format(Locale.US, "%.1f%%", value)
