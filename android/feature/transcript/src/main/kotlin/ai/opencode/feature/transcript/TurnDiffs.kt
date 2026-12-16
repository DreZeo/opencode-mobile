package ai.opencode.feature.transcript

import ai.opencode.feature.transcript.rows.TranscriptTimeStamps
import ai.opencode.feature.transcript.user.TranscriptUserMessage
import ai.opencode.server.model.OpenCodeTranscriptItem
import ai.opencode.server.model.OpenCodeTurnDiffFile
import androidx.compose.runtime.Immutable

/** A turn diff card's loaded state. Missing from a session's map means it has not been requested yet. */
@Immutable
sealed interface TurnDiffUiState {
    data object Loading : TurnDiffUiState
    data class Loaded(val files: List<OpenCodeTurnDiffFile>) : TurnDiffUiState
    data object Failed : TurnDiffUiState
}

/** A completed turn's card: request from [from], placed after the entry [afterEntryID]. */
@Immutable
data class TurnDiffPlacement(val from: String, val afterEntryID: String)

/** Derives completed-turn diff cards and their first user-message IDs from transcript entries. */
object TurnDiffs {
    /**
     * One placement after each settled turn that has a plain user message. A turn is settled once a
     * later turn begins, or when the session is no longer running and the turn has content after its
     * prompt. Prompts sent while the run was busy map to their turn's origin in [steerOrigins], so
     * they join that turn instead of starting another card.
     */
    fun placements(
        entries: List<TranscriptEntry>,
        isRunning: Boolean,
        steerOrigins: Map<String, String> = emptyMap(),
    ): List<TurnDiffPlacement> {
        val starts = turnStarts(entries, steerOrigins)
        return starts.mapIndexedNotNull { index, (startIndex, from) ->
            val nextStart = starts.getOrNull(index + 1)?.first
            val endIndex = (nextStart?.minus(1) ?: entries.lastIndex).coerceAtLeast(startIndex)
            val settled = nextStart != null || (!isRunning && hasContentAfterPrompt(entries, startIndex, endIndex))
            if (!settled) return@mapIndexedNotNull null
            val afterIndex = (startIndex..endIndex).lastOrNull { !isTimestamp(entries[it]) } ?: startIndex
            TurnDiffPlacement(from = from, afterEntryID = entries[afterIndex].id)
        }
    }

    /** The first user-message ID of the active (last) turn, for recording a steer sent while busy. */
    fun currentTurnOrigin(
        items: List<OpenCodeTranscriptItem>,
        isRunning: Boolean,
        steerOrigins: Map<String, String> = emptyMap(),
    ): String? {
        val entries = TranscriptEntry.build(items, isRunning = isRunning)
        return turnStarts(entries, steerOrigins).lastOrNull()?.second
    }

    private fun turnStarts(entries: List<TranscriptEntry>, steerOrigins: Map<String, String>): List<Pair<Int, String>> {
        val prompts = entries.mapIndexedNotNull { index, entry ->
            val message = TranscriptUserMessage.from(entry) ?: return@mapIndexedNotNull null
            if (message.isGoal || message.isFromAgent) null else index to message.id
        }
        val promptIDs = prompts.map { it.second }.toSet()
        if (steerOrigins.isEmpty()) return prompts
        val starts = ArrayList<Pair<Int, String>>()
        for ((index, id) in prompts) {
            var origin = id
            var steps = 0
            while (steps++ < 32) {
                val next = steerOrigins[origin] ?: break
                if (next == origin) break
                origin = next
            }
            if (origin != id && origin in promptIDs) continue
            starts += index to id
        }
        return starts
    }

    private fun hasContentAfterPrompt(entries: List<TranscriptEntry>, startIndex: Int, endIndex: Int): Boolean {
        if (endIndex <= startIndex) return false
        return entries.subList(startIndex + 1, endIndex + 1).any { !isTimestamp(it) }
    }

    private fun isTimestamp(entry: TranscriptEntry): Boolean {
        val item = (entry as? TranscriptEntry.Single)?.item as? OpenCodeTranscriptItem.Info ?: return false
        return item.id.startsWith(TranscriptTimeStamps.PREFIX)
    }
}
