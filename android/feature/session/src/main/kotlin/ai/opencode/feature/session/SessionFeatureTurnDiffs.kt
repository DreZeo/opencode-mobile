package ai.opencode.feature.session

import ai.opencode.core.sharing.SharedKeys
import ai.opencode.core.sharing.shared
import ai.opencode.core.store.Effect
import ai.opencode.core.store.Reduced
import ai.opencode.core.store.cancellable
import ai.opencode.feature.session.SessionFeature.Action
import ai.opencode.feature.session.SessionFeature.CancelID
import ai.opencode.feature.transcript.TurnDiffUiState
import ai.opencode.feature.transcript.TurnDiffs
import ai.opencode.server.OpenCodeClientError
import ai.opencode.server.model.OpenCodeTurnDiffFile
import kotlinx.coroutines.CancellationException

private const val TURN_DIFF_CACHE_ENTRIES = 16
private const val TURN_DIFF_CACHE_BYTES = 2L * 1024 * 1024
private const val TURN_DIFF_STEER_ORIGIN_LIMIT = 128

/** Completed-turn changed-file diffs: lazy fetch, bounded cache, retry and route-miss fallback. */
internal fun SessionFeature.reduceTurnDiffs(
    state: SessionFeature.State,
    action: Action,
): Reduced<SessionFeature.State, Action>? = when (action) {
    is Action.TurnDiffAppeared -> turnDiffAppeared(state, action.from)
    is Action.RetryTurnDiffTapped -> turnDiffRetry(state, action.from)
    is Action.TurnDiffResponse -> turnDiffResponse(state, action)
    else -> null
}

private fun SessionFeature.turnDiffEnabled(): Boolean = shared(SharedKeys.showTurnDiffs).value

private fun SessionFeature.turnDiffAppeared(state: SessionFeature.State, from: String): Reduced<SessionFeature.State, Action> {
    val session = state.session ?: return Reduced(state)
    if (!turnDiffEnabled() || state.turnDiffUnsupported) return Reduced(state)
    if (state.turnDiffs.containsKey(from)) return Reduced(state)
    val next = state.withTurnDiffEntry(from, TurnDiffUiState.Loading)
    return Reduced(next, fetchTurnDiff(state.server, session.id, from))
}

private fun SessionFeature.turnDiffRetry(state: SessionFeature.State, from: String): Reduced<SessionFeature.State, Action> {
    val session = state.session ?: return Reduced(state)
    if (!turnDiffEnabled() || state.turnDiffUnsupported) return Reduced(state)
    if (state.turnDiffs[from] !is TurnDiffUiState.Failed) return Reduced(state)
    val next = state.withTurnDiffEntry(from, TurnDiffUiState.Loading)
    return Reduced(next, fetchTurnDiff(state.server, session.id, from))
}

private fun SessionFeature.turnDiffResponse(
    state: SessionFeature.State,
    action: Action.TurnDiffResponse,
): Reduced<SessionFeature.State, Action> {
    val session = state.session ?: return Reduced(state)
    if (action.sessionID != session.id || state.turnDiffUnsupported) return Reduced(state)
    if (state.turnDiffs[action.from] is TurnDiffUiState.Loaded) return Reduced(state)
    val files = action.result.getOrNull()
    if (files != null) {
        return Reduced(state.withTurnDiffEntry(action.from, TurnDiffUiState.Loaded(files)))
    }
    val error = action.result.exceptionOrNull() as? OpenCodeClientError
    val bareMiss = error != null && (
        error.isUnsupported ||
            (error.isBareRouteMiss && (error.statusCode == 404 || error.statusCode == 405))
        )
    if (bareMiss) {
        return Reduced(
            state.copy(
                turnDiffUnsupported = true,
                turnDiffs = emptyMap(),
                turnDiffOrder = emptyList(),
            ),
        )
    }
    return Reduced(state.withTurnDiffEntry(action.from, TurnDiffUiState.Failed))
}

private fun SessionFeature.State.withTurnDiffEntry(from: String, entry: TurnDiffUiState): SessionFeature.State {
    var cache = turnDiffs + (from to entry)
    val baseOrder = turnDiffOrder.filter { it != from && it in cache }
    val order = (baseOrder + from).toMutableList()
    fun cacheBytes(): Long = cache.values.sumOf { value ->
        when (value) {
            is TurnDiffUiState.Loaded -> value.files.sumOf { file ->
                file.patch.length.toLong() + file.file.length + 64
            }
            TurnDiffUiState.Loading, TurnDiffUiState.Failed -> 0L
        }
    }
    while (order.size > TURN_DIFF_CACHE_ENTRIES || cacheBytes() > TURN_DIFF_CACHE_BYTES) {
        val victim = order.firstOrNull { it != from } ?: break
        order.remove(victim)
        cache = cache - victim
    }
    return copy(turnDiffs = cache, turnDiffOrder = order)
}

private fun SessionFeature.fetchTurnDiff(
    server: ai.opencode.server.OpenCodeServer,
    sessionID: String,
    from: String,
): Effect<Action> {
    val client = openCodeClient
    return Effect.run<Action> { send ->
        val result: Result<List<OpenCodeTurnDiffFile>> = try {
            Result.success(client.sessionDiff(server, sessionID, from))
        } catch (error: CancellationException) {
            throw error
        } catch (error: OpenCodeClientError) {
            Result.failure(error)
        } catch (error: Exception) {
            Result.failure(OpenCodeClientError(error.message ?: ""))
        }
        send(Action.TurnDiffResponse(sessionID, from, result))
    }.cancellable(CancelID.TurnDiff(sessionID, from), cancelInFlight = true)
}

/** Records a steering prompt against the current turn's first user message so it shares one card. */
internal fun SessionFeature.State.recordingSteerOrigin(messageID: String): SessionFeature.State {
    if (turnDiffSteerOrigins.containsKey(messageID)) return this
    val origin = TurnDiffs.currentTurnOrigin(items, isRunning, turnDiffSteerOrigins) ?: return this
    if (origin == messageID) return this
    var updated = turnDiffSteerOrigins + (messageID to origin)
    if (updated.size > TURN_DIFF_STEER_ORIGIN_LIMIT) {
        updated = updated.entries.drop(updated.size - TURN_DIFF_STEER_ORIGIN_LIMIT).associate { it.key to it.value }
    }
    return copy(turnDiffSteerOrigins = updated)
}
