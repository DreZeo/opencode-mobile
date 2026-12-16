package ai.opencode.feature.transcript.rows

import ai.opencode.core.R as CoreR
import ai.opencode.core.ui.OpenCodeFonts
import ai.opencode.core.ui.OpenCodeTextStyles
import ai.opencode.core.ui.OpenCodeTheme
import ai.opencode.feature.media.DiffPreview
import ai.opencode.feature.media.DiffPreviewLines
import ai.opencode.feature.media.TranscriptMetrics
import ai.opencode.feature.transcript.R
import ai.opencode.feature.transcript.TurnDiffUiState
import ai.opencode.server.model.OpenCodeTurnDiffFile
import ai.opencode.server.model.OpenCodeTurnDiffStatus
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private const val TURN_DIFF_FILE_LIMIT = 5

/** One completed turn's changed files: header, per-file rows, expandable inline diffs and states. */
@Composable
fun TurnDiffCard(
    from: String,
    state: TurnDiffUiState?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        null, TurnDiffUiState.Loading -> TurnDiffLoadingCard(modifier)
        TurnDiffUiState.Failed -> TurnDiffFailedCard(onRetry, modifier)
        is TurnDiffUiState.Loaded -> if (state.files.isNotEmpty()) TurnDiffLoadedCard(from, state.files, modifier)
    }
}

@Composable
private fun TurnDiffLoadingCard(modifier: Modifier = Modifier) {
    val colors = OpenCodeTheme.colors
    val shape = RoundedCornerShape(TranscriptMetrics.cardCornerRadius)
    Row(
        modifier
            .fillMaxWidth()
            .padding(vertical = TranscriptMetrics.flowHalf)
            .clip(shape)
            .background(colors.groupedCard)
            .border(0.5.dp, colors.border, shape)
            .heightIn(min = 48.dp)
            .padding(horizontal = TranscriptMetrics.standard),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TranscriptMetrics.clustered),
    ) {
        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.secondaryText)
        Text(
            stringResource(R.string.transcript_turn_diff_loading),
            style = OpenCodeTextStyles.footnote,
            color = colors.secondaryText,
        )
    }
}

@Composable
private fun TurnDiffFailedCard(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val colors = OpenCodeTheme.colors
    val shape = RoundedCornerShape(TranscriptMetrics.cardCornerRadius)
    Row(
        modifier
            .fillMaxWidth()
            .padding(vertical = TranscriptMetrics.flowHalf)
            .clip(shape)
            .background(colors.groupedCard)
            .border(0.5.dp, colors.border, shape)
            .padding(start = TranscriptMetrics.standard, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TranscriptMetrics.clustered),
    ) {
        Text(
            stringResource(R.string.transcript_turn_diff_unavailable),
            style = OpenCodeTextStyles.footnote,
            color = colors.secondaryText,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = onRetry,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(stringResource(CoreR.string.common_retry), style = OpenCodeTextStyles.footnote)
        }
    }
}

@Composable
private fun TurnDiffLoadedCard(from: String, files: List<OpenCodeTurnDiffFile>, modifier: Modifier = Modifier) {
    val colors = OpenCodeTheme.colors
    val shape = RoundedCornerShape(TranscriptMetrics.cardCornerRadius)
    val count = files.size
    val additions = remember(files) { files.sumOf { it.additions.toLong() } }
    val deletions = remember(files) { files.sumOf { it.deletions.toLong() } }
    val title = pluralStringResource(R.plurals.transcript_turn_diff_changed_files, count, count)
    val totalsDescription = stringResource(R.string.transcript_turn_diff_totals_description, additions, deletions)
    val headerDescription = stringResource(R.string.transcript_turn_diff_header_description, title, totalsDescription)
    var showAll by rememberSaveable(from) { mutableStateOf(false) }
    var expandedPaths by remember(from) { mutableStateOf(emptyList<String>()) }
    val shown = if (showAll) files else files.take(TURN_DIFF_FILE_LIMIT)

    Column(
        modifier
            .fillMaxWidth()
            .padding(vertical = TranscriptMetrics.flowHalf)
            .clip(shape)
            .background(colors.groupedCard)
            .border(0.5.dp, colors.border, shape)
            .padding(TranscriptMetrics.standard),
        verticalArrangement = Arrangement.spacedBy(TranscriptMetrics.clustered),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clearAndSetSemantics { contentDescription = headerDescription },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TranscriptMetrics.clustered),
        ) {
            Text(
                title,
                style = OpenCodeTextStyles.subheadline.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                color = colors.text,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(R.string.transcript_turn_diff_totals, additions, deletions),
                style = OpenCodeTextStyles.footnote.copy(fontFeatureSettings = "tnum"),
                color = colors.secondaryText,
            )
        }
        for ((index, file) in shown.withIndex()) {
            if (index > 0) HorizontalDivider(thickness = 0.5.dp, color = colors.rowDivider)
            TurnDiffFileRow(
                file = file,
                expanded = file.file in expandedPaths,
                onToggle = {
                    expandedPaths = if (file.file in expandedPaths) expandedPaths - file.file else expandedPaths + file.file
                },
            )
        }
        if (files.size > TURN_DIFF_FILE_LIMIT) {
            TextButton(
                onClick = { showAll = !showAll },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    stringResource(if (showAll) R.string.transcript_turn_diff_show_less else R.string.transcript_turn_diff_show_all),
                    style = OpenCodeTextStyles.footnote,
                )
            }
        }
    }
}

@Composable
private fun TurnDiffFileRow(file: OpenCodeTurnDiffFile, expanded: Boolean, onToggle: () -> Unit) {
    val colors = OpenCodeTheme.colors
    val status = when (file.status) {
        OpenCodeTurnDiffStatus.Added -> stringResource(R.string.transcript_turn_diff_file_added)
        OpenCodeTurnDiffStatus.Deleted -> stringResource(R.string.transcript_turn_diff_file_deleted)
        OpenCodeTurnDiffStatus.Modified -> stringResource(R.string.transcript_turn_diff_file_modified)
        OpenCodeTurnDiffStatus.Other -> stringResource(R.string.transcript_turn_diff_file_changed)
    }
    val statusColor = when (file.status) {
        OpenCodeTurnDiffStatus.Added -> colors.diffAddedText
        OpenCodeTurnDiffStatus.Deleted -> colors.diffRemovedText
        OpenCodeTurnDiffStatus.Modified, OpenCodeTurnDiffStatus.Other -> colors.secondaryText
    }
    val fileDescription = stringResource(
        R.string.transcript_turn_diff_file_description,
        status,
        file.file,
        file.additions,
        file.deletions,
    )
    val expandedLabel = stringResource(R.string.transcript_expanded)
    val collapsedLabel = stringResource(R.string.transcript_collapsed)
    val toggle: () -> Unit = onToggle
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = TranscriptMetrics.minimumHitSide)
                .rowClickable(onClick = toggle)
                .clearAndSetSemantics {
                    contentDescription = fileDescription
                    stateDescription = if (expanded) expandedLabel else collapsedLabel
                    role = Role.Button
                    onClick { toggle(); true }
                }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TranscriptMetrics.clustered),
        ) {
            Text(
                status,
                style = OpenCodeTextStyles.caption1.copy(fontWeight = FontWeight.Medium),
                color = statusColor,
            )
            Text(
                file.file,
                style = OpenCodeTextStyles.footnote.copy(fontFamily = OpenCodeFonts.monospace),
                color = colors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "+${file.additions}",
                    style = OpenCodeTextStyles.footnote.copy(fontFeatureSettings = "tnum"),
                    color = colors.diffAddedText,
                )
                Text(
                    "−${file.deletions}",
                    style = OpenCodeTextStyles.footnote.copy(fontFeatureSettings = "tnum"),
                    color = colors.diffRemovedText,
                )
            }
        }
        if (expanded) {
            val lines = remember(file.patch) { DiffPreviewLines.lines(file.patch, limit = Int.MAX_VALUE) }
            if (lines.isNotEmpty()) {
                DiffPreview(
                    lines,
                    modifier = Modifier.fillMaxWidth().padding(bottom = TranscriptMetrics.clustered),
                    wraps = true,
                )
            }
        }
    }
}
