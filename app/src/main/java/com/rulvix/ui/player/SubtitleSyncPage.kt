package com.rulvix.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs

private val SyncGreen = Color(0xFF3DDC97)
private val SyncCard = Color(0xFF16171B)
private val SyncCardBorder = Color.White.copy(alpha = 0.08f)
private val SyncMuted = Color.White.copy(alpha = 0.45f)

/** Everything the "Sync to audio" page needs, bundled so it can be passed through the side panel. */
data class SubtitleSyncUi(
    val offsetMs: Long,
    val autoStatus: String?,
    val autoProgress: Float?,
    val autoResult: String?,
    val measureStatus: String?,
    val positionMs: Long,
    val cues: List<SubtitleCue>,
    val onStartAuto: () -> Unit,
    val onStopAuto: () -> Unit,
    val onAdjust: (Long) -> Unit,
    val onTapCue: (SubtitleCue) -> Unit,
    val onStartMeasure: () -> Unit,
    val onMeasureTap: (Boolean) -> Unit,
    val onReset: () -> Unit
)

/** "+1.25s", "-0.40s", "+1m 05.0s" */
fun formatSubtitleOffset(ms: Long): String {
    val sign = when {
        ms > 0 -> "+"
        ms < 0 -> "-"
        else -> ""
    }
    val a = abs(ms)
    return if (a >= 60_000L) {
        String.format(Locale.US, "%s%dm %04.1fs", sign, a / 60_000L, (a % 60_000L) / 1000.0)
    } else {
        String.format(Locale.US, "%s%.2fs", sign, a / 1000.0)
    }
}

private fun formatClock(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%d:%02d", total / 60L, total % 60L)
}

/** Small green row at the top of the subtitle list that opens the sync page. */
@Composable
fun SubtitleSyncEntryRow(sync: SubtitleSyncUi, onOpen: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(SyncGreen.copy(alpha = 0.12f))
            .border(BorderStroke(1.dp, SyncGreen.copy(alpha = 0.35f)), RoundedCornerShape(12.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.width(8.dp).height(8.dp).clip(RoundedCornerShape(50)).background(SyncGreen))
            Text("Sync subtitle to audio", color = SyncGreen, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        Text(
            text = sync.autoStatus?.let { "Working…" }
                ?: if (sync.offsetMs == 0L) "Auto  ›" else "${formatSubtitleOffset(sync.offsetMs)}  ›",
            color = SyncGreen,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun SyncButton(
    label: String,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    small: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(if (small) 38.dp else 46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (filled) SyncGreen else SyncCard)
            .border(BorderStroke(1.dp, if (filled) SyncGreen else SyncCardBorder), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (filled) Color(0xFF06150F) else Color.White,
            fontSize = if (small) 12.sp else 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
fun SubtitleSyncPage(sync: SubtitleSyncUi, onBack: () -> Unit) {
    val running = sync.autoStatus != null
    val effectiveMs = sync.positionMs + sync.offsetMs
    val nearby = remember(sync.cues, effectiveMs / 2000L) {
        val idx = sync.cues.indexOfFirst { it.endMs >= effectiveMs }.let { if (it < 0) sync.cues.size else it }
        sync.cues.drop((idx - 1).coerceAtLeast(0)).take(10)
    }

    LazyColumn(modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("‹", color = Color.White, fontSize = 22.sp, modifier = Modifier.clickable(onClick = onBack).padding(end = 6.dp))
                Text("SYNC TO AUDIO", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
            }
        }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(SyncCard)
                    .border(BorderStroke(1.dp, SyncCardBorder), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("SUBTITLE OFFSET", color = SyncMuted, fontSize = 10.sp, letterSpacing = 1.sp)
                    if (sync.offsetMs != 0L) {
                        Text(
                            "Reset",
                            color = SyncMuted,
                            fontSize = 11.sp,
                            textDecoration = TextDecoration.Underline,
                            modifier = Modifier.clickable(onClick = sync.onReset)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(if (sync.offsetMs == 0L) "0.00s" else formatSubtitleOffset(sync.offsetMs),
                    color = if (sync.offsetMs == 0L) Color.White else SyncGreen, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        item {
            Spacer(Modifier.height(10.dp))
            if (!running) {
                SyncButton("Start auto-sync", Modifier.fillMaxWidth().padding(horizontal = 16.dp), filled = true, onClick = sync.onStartAuto)
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(BorderStroke(1.dp, SyncGreen.copy(alpha = 0.5f)), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(sync.autoStatus ?: "", color = SyncGreen, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text("Stop", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, textDecoration = TextDecoration.Underline, modifier = Modifier.clickable(onClick = sync.onStopAuto).padding(start = 8.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f))) {
                        Box(Modifier.fillMaxWidth((sync.autoProgress ?: 0f).coerceIn(0.03f, 1f)).height(4.dp).clip(RoundedCornerShape(50)).background(SyncGreen))
                    }
                }
            }
        }
        if (!running && sync.autoResult != null) {
            item {
                Spacer(Modifier.height(8.dp))
                val ok = sync.autoResult.startsWith("Synced")
                Text(
                    sync.autoResult,
                    color = if (ok) SyncGreen else Color(0xFFFFB454),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 18.dp)
                )
            }
        }
        item {
            Spacer(Modifier.height(14.dp))
            Text("QUICK ADJUST", color = SyncMuted, fontSize = 10.sp, letterSpacing = 1.sp, modifier = Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SyncButton("‹ Heard audio", Modifier.weight(1f)) { sync.onMeasureTap(true) }
                SyncButton("Saw caption ›", Modifier.weight(1f)) { sync.onMeasureTap(false) }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SyncButton("-0.05s", Modifier.weight(1f), small = true) { sync.onAdjust(-50L) }
                SyncButton("2-Tap Measure", Modifier.weight(2f), small = true) { sync.onStartMeasure() }
                SyncButton("+0.05s", Modifier.weight(1f), small = true) { sync.onAdjust(50L) }
            }
            Spacer(Modifier.height(8.dp))
            val hint = sync.measureStatus
                ?: "Heard audio = caption came late (moves it earlier). Saw caption = caption came too early."
            Text(hint, color = if (sync.measureStatus != null) SyncGreen else SyncMuted, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 16.dp))
        }
        item {
            Spacer(Modifier.height(14.dp))
            Text("TAP LINE WHEN SPOKEN", color = SyncMuted, fontSize = 10.sp, letterSpacing = 1.sp, modifier = Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(6.dp))
        }
        items(nearby) { cue ->
            val isNow = effectiveMs in cue.startMs..cue.endMs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 3.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SyncCard)
                    .border(BorderStroke(1.dp, if (isNow) SyncGreen.copy(alpha = 0.6f) else SyncCardBorder), RoundedCornerShape(10.dp))
                    .clickable { sync.onTapCue(cue) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(cue.text.replace("\n", " "), color = Color.White, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(formatClock(cue.startMs), color = SyncMuted, fontSize = 11.sp, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}
