package ai.opencode.feature.session

import ai.opencode.core.diagnostics.PerfTimeline
import ai.opencode.core.log.AppLog
import ai.opencode.core.store.Effect
import ai.opencode.core.store.Reduced
import ai.opencode.core.store.cancellable
import ai.opencode.core.strings.localized
import ai.opencode.core.tuning.AnimationTimeScale
import ai.opencode.feature.session.SessionFeature.Action
import ai.opencode.feature.session.SessionFeature.CancelID
import ai.opencode.feature.session.SessionFeature.State.EarlierHistory
import ai.opencode.feature.transcript.TranscriptEntry
import ai.opencode.server.OpenCodeClientError
import ai.opencode.server.model.OpenCodeTranscriptItem
import ai.opencode.server.model.OpenCodeTranscriptPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.milliseconds

/** The New divider, earlier history, and transcript reads. Null: the action passes on. */
internal fun SessionFeature.reduceHistory(
    state: SessionFeature.State,
    action: Action,
): Reduced<SessionFeature.State, Action>? = when (action) {
    is Action.NewMessagesPassed -> Reduced(
        if (state.newMessages?.generation == action.generation) {
            state.copy(newMessages = null, newMessagesEarlierBaseline = null)
        } else {
            state
        },
    )


    is Action.NewMessagesFit -> {
        val mark = state.newMessages
        if (mark == null || mark.generation != action.generation) {
            Reduced(state)
        } else {
            var s = state.copy(
                newMessages = null,
                newMessagesEarlierBaseline = null,
                newMessagesFitThrough = mark.lastItemID ?: state.items.lastOrNull()?.id,
            )
            if (s.watchesTranscript) s = s.absorbFittingNewMessages()
            Reduced(s)
        }
    }

    is Action.TranscriptBrowsingChanged ->
        if (action.isBrowsing) {
            val s = when {
                state.browsingWindowStartID == null -> {
                    val visible = state.visibleItems
                    state.copy(
                        browsingWindowStartID = visible.firstOrNull()?.id ?: state.firstVisibleItemID,
                        browsingWindowEndID = visible.lastOrNull()?.id,
                    )
                }
                state.browsingWindowEndID == null -> state.copy(browsingWindowEndID = state.visibleItems.lastOrNull()?.id)
                else -> state
            }
            Reduced(s, Effect.cancel(CancelID.WindowReset))
        } else {
            val previousFirstID = state.visibleItems.firstOrNull()?.id
            val s = state.copy(browsingWindowStartID = null, browsingWindowEndID = null).retainRenderedWindowStart(previousFirstID)
            Reduced(s, scheduleWindowReset(s))
        }

    is Action.RenderedWindowSettled -> {
        if (state.browsingWindowStartID != null || !state.hasRenderedFirstContentFrame || state.isLoadingEarlier) {
            Reduced(state)
        } else {
            val limit = state.settledVisibleLimit
            val next = if (limit < state.visibleLimit) state.copy(visibleLimit = limit, browsingWindowEndID = null) else state
            Reduced(next)
        }
    }

    is Action.ShowEarlierTapped -> showEarlierHistory(state, manual = true)

    is Action.PrefetchEarlierHistory -> prefetchEarlierHistory(state)

    is Action.ShowLaterTapped -> Reduced(state.showLaterWindow(), Effect.cancel(CancelID.WindowReset))

    is Action.FillEarlierHistory -> loadEarlierHistory(state)

    Action.SessionMediaLoadEarlierTapped -> sessionMediaLoadEarlier(state)

    is Action.EarlierHistoryResponse -> followSessionMediaEarlier(earlierHistoryResponse(state, action))

    is Action.TranscriptResponse -> transcriptResponse(state, action)

    // Every other action matched a case earlier in the chain.
    else -> null
}

/**
 * Session Media lists every loaded row, so its Load Earlier always reads an older page: the
 * transcript's window first takes in every loaded row (only then does [loadEarlierHistory] read).
 */
private fun SessionFeature.sessionMediaLoadEarlier(state: SessionFeature.State): Reduced<SessionFeature.State, Action> {
    val filter = state.sessionMediaFilter
    if (filter == null || state.session == null || state.isLoadingEarlier || state.earlierHistory == EarlierHistory.Exhausted) {
        AppLog.app.debug { "Session Media: load earlier ignored (open ${filter != null}, loading ${state.isLoadingEarlier}, phase ${earlierPhase(state)})" }
        return Reduced(state)
    }
    val baseline = SessionMedia.count(state, filter)
    val widened = state.copy(
        visibleLimit = maxOf(state.visibleLimit, state.items.size),
        earlierHistoryError = null,
        earlierHistoryRetriesOnReconnect = false,
        sessionMediaNothingNew = false,
    ).pinBrowsingWindowIfNeeded()
    val loaded = loadEarlierHistory(widened)
    if (!loaded.state.isLoadingEarlier) {
        AppLog.app.debug { "Session Media: load earlier sent nothing (rows ${state.items.size}, phase ${earlierPhase(state)})" }
        return Reduced(loaded.state)
    }
    AppLog.app.debug { "Session Media: load earlier ${filter.id} from ${state.items.size} rows, $baseline items" }
    return Reduced(
        loaded.state.copy(sessionMediaEarlier = SessionMedia.EarlierSearch(filter, baseline, SessionMedia.EARLIER_PAGES_PER_TAP - 1)),
        Effect.merge(Effect.cancel(CancelID.WindowReset), loaded.effect),
    )
}

/**
 * After an older page lands for Session Media: done once its tab gained an item, history is
 * exhausted, or the page failed; otherwise the next page, up to [SessionMedia.EARLIER_PAGES_PER_TAP]
 * per tap, then it says nothing new turned up rather than looking like a tap that did nothing.
 */
private fun SessionFeature.followSessionMediaEarlier(reduced: Reduced<SessionFeature.State, Action>): Reduced<SessionFeature.State, Action> {
    val search = reduced.state.sessionMediaEarlier ?: return reduced
    val s = reduced.state
    if (s.isLoadingEarlier) return reduced
    fun done(nothingNew: Boolean) = Reduced(s.copy(sessionMediaEarlier = null, sessionMediaNothingNew = nothingNew), reduced.effect)
    if (s.sessionMediaFilter != search.filter) return done(false)
    if (s.earlierHistoryError != null || s.earlierHistoryRetriesOnReconnect) {
        AppLog.app.debug { "Session Media: load earlier failed (status ${if (s.earlierHistoryRetriesOnReconnect) "none" else "http"})" }
        return done(false)
    }
    val count = SessionMedia.count(s, search.filter)
    val exhausted = s.earlierHistory == EarlierHistory.Exhausted
    AppLog.app.debug { "Session Media: page landed, rows ${s.items.size}, ${search.filter.id} $count (was ${search.baseline}), pages left ${search.pagesLeft}, exhausted $exhausted" }
    if (count > search.baseline || exhausted) return done(false)
    if (search.pagesLeft <= 0) return done(true)
    val next = loadEarlierHistory(s.copy(visibleLimit = maxOf(s.visibleLimit, s.items.size), sessionMediaEarlier = search.copy(pagesLeft = search.pagesLeft - 1)))
    if (!next.state.isLoadingEarlier) return done(true)
    return Reduced(next.state, Effect.merge(reduced.effect, next.effect))
}

private fun earlierPhase(state: SessionFeature.State): String = when (state.earlierHistory) {
    EarlierHistory.UnknownEdge -> "unknown-edge"
    is EarlierHistory.SeekingOverlap -> "seeking"
    is EarlierHistory.Paging -> "paging"
    is EarlierHistory.Loading -> "loading"
    EarlierHistory.Exhausted -> "exhausted"
}

private fun SessionFeature.earlierHistoryResponse(
    state: SessionFeature.State,
    action: Action.EarlierHistoryResponse,
): Reduced<SessionFeature.State, Action> {
    val sessionID = action.sessionID
    val cursor = action.cursor
    val loading = state.earlierHistory as? EarlierHistory.Loading
    if (state.session?.id != sessionID || state.earlierHistoryGeneration != action.generation ||
        loading == null || loading.cursor != cursor
    ) {
        return Reduced(state)
    }
    val reachedLoadedItems = loading.reachedLoadedItems
    val retryPhase: EarlierHistory = if (reachedLoadedItems) EarlierHistory.Paging(cursor) else EarlierHistory.SeekingOverlap(cursor)
    var s = state.copy(earlierHistory = retryPhase)
    val previousStartID = s.browsingWindowStartID
    val previousEndID = s.browsingWindowEndID
    // Home caches the newest rows and the read watermark; an older page changes neither unless it
    // lands among them or moves the divider.
    val cachedTail = SessionFeature.cacheTailIDs(s)
    val previousMark = s.newMessages
    // A divider at the top of the window: the page puts seen rows above it, which moves Home's
    // seen watermark.
    val markWasFirst = previousMark != null && previousMark.itemID == s.items.firstOrNull()?.id
    // Only rows this page added can link sessions not looked up yet.
    var added: List<OpenCodeTranscriptItem> = emptyList()
    val page: OpenCodeTranscriptPage? = action.result.getOrNull()
    if (page == null) {
        val error = action.result.exceptionOrNull()?.asClientError() ?: OpenCodeClientError(localized(R.string.session_something_went_wrong))
        s = s.copy(
            earlierHistoryError = localized(R.string.session_load_earlier_failed),
            earlierHistoryRetriesOnReconnect = error.statusCode == null,
        )
    } else {
        if (page.next != null && page.next == cursor) {
            return Reduced(s.copy(earlierHistoryError = localized(R.string.session_load_earlier_failed)))
        }
        val merged = SessionFeature.mergeOlderPage(
            page.items, s.items, before = s.earlierHistoryInsertionID, reachedLoadedItems = reachedLoadedItems,
        ) { it.id }
        if (merged != null) {
            if (merged != s.items) {
                added = page.items
                s = s.copy(items = merged).syncShellToolStatuses(page.items)
                if (previousStartID != null && previousEndID != null && s.sessionMediaEarlier == null) {
                    s = s.adjustWindowAfterPrepend(previousStartID, previousEndID)
                }
            }
            s = s.copy(
                earlierHistoryInsertionID = page.items.firstOrNull()?.id ?: s.earlierHistoryInsertionID,
                earlierHistory = page.next?.let { EarlierHistory.Paging(it) } ?: EarlierHistory.Exhausted,
            )
            if (added.isNotEmpty()) {
                s = s.recomputeNewMessagesAfterEarlierHistory()
            } else if (s.earlierHistory == EarlierHistory.Exhausted) {
                s = s.copy(newMessagesEarlierBaseline = null)
            }
        } else {
            // A busy session can advance past the initial window while paging starts. Walk back to
            // an overlap before treating unknown rows as older content.
            if (page.next == null && page.items.isNotEmpty()) {
                return Reduced(
                    s.copy(
                        earlierHistory = EarlierHistory.SeekingOverlap(null),
                        earlierHistoryError = localized(R.string.session_load_earlier_failed),
                    ),
                )
            }
            s = s.copy(earlierHistory = page.next?.let { EarlierHistory.SeekingOverlap(it) } ?: EarlierHistory.Exhausted)
        }
        s = s.copy(
            earlierHistoryError = null,
            earlierHistoryRetriesOnReconnect = false,
        ).pinBrowsingWindowIfNeeded()
    }
    // The first cursor page mostly overlaps the newest REST window. For legacy tail windows keep
    // filling the visible limit; for the bounded browsing window only continue automatically when
    // the page added no new rows, so a reader near the old edge is not flooded with pages ahead.
    PerfTimeline.olderPageApplied(sessionID, exhausted = s.earlierHistory == EarlierHistory.Exhausted, failed = page == null)
    if (page == null) return Reduced(s)
    val mark = s.newMessages
    val publishes = mark != previousMark || SessionFeature.cacheTailIDs(s) != cachedTail ||
        (markWasFirst && mark != null && mark.itemID != s.items.firstOrNull()?.id)
    val shouldFill = s.earlierHistory != EarlierHistory.Exhausted && when {
        s.browsingWindowEndID != null -> added.isEmpty() && s.windowStart == 0
        else -> s.visibleLimit >= s.items.size
    }
    return Reduced(
        s,
        Effect.merge(
            sessionLinksIn(added),
            if (publishes) Effect.send(Action.AcceptedTranscriptUpdated(sessionID = sessionID, items = s.cacheableItems)) else Effect.none(),
            if (shouldFill) Effect.send(Action.FillEarlierHistory) else Effect.none(),
        ),
    )
}

/** Reveal the next chunk of older already-loaded rows in a bounded browsing window. */
private fun SessionFeature.State.revealWindowOlder(): SessionFeature.State {
    val startID = browsingWindowStartID
    val endID = browsingWindowEndID
    if (startID == null || endID == null) {
        return copy(visibleLimit = visibleLimit + SessionFeature.windowChunk).pinBrowsingWindowIfNeeded()
    }
    val start = windowStart
    val end = browsingWindowEndIndex ?: return this
    if (items.isEmpty() || start <= 0) return this
    val newStart = maxOf(0, start - SessionFeature.windowChunk)
    val newEnd = minOf(end, newStart + SessionFeature.browsingWindowCap - 1).coerceAtLeast(newStart)
    val safeStart = TranscriptEntry.entryStart(newStart, items)
    return copy(
        browsingWindowStartID = items.getOrNull(safeStart)?.id ?: startID,
        browsingWindowEndID = items.getOrNull(newEnd)?.id ?: endID,
        visibleLimit = minOf(SessionFeature.browsingWindowCap, maxOf(visibleLimit, newEnd - safeStart + 1)),
    )
}

/** Shift a bounded browsing window toward newer rows when the reader scrolls back down. */
private fun SessionFeature.State.showLaterWindow(): SessionFeature.State {
    val startID = browsingWindowStartID ?: return this
    val endID = browsingWindowEndID ?: return this
    if (!hasLaterItems) return this
    val start = windowStart
    val end = browsingWindowEndIndex ?: return this
    val size = end - start + 1
    val shift = minOf(SessionFeature.windowChunk, maxOf(1, size / 2))
    val newStart = (start + shift).coerceAtMost(items.lastIndex)
    val newEnd = minOf(items.lastIndex, end + shift).coerceAtLeast(newStart)
    return copy(
        browsingWindowStartID = items.getOrNull(newStart)?.id ?: startID,
        browsingWindowEndID = items.getOrNull(newEnd)?.id ?: endID,
        visibleLimit = minOf(SessionFeature.browsingWindowCap, maxOf(visibleLimit, newEnd - newStart + 1)),
    )
}

/** Keep the reader's old viewport rows in view after an older page is prepended into a bounded window. */
private fun SessionFeature.State.adjustWindowAfterPrepend(previousStartID: String, previousEndID: String): SessionFeature.State {
    if (items.isEmpty()) return this
    val oldStart = items.indexOfItemId(previousStartID) ?: return this
    val oldEnd = items.indexOfItemId(previousEndID)?.coerceAtLeast(oldStart) ?: items.lastIndex
    val startTarget = if (oldStart < SessionFeature.browsingWindowCap) 0 else oldStart - SessionFeature.browsingWindowCap / 2
    val newStart = startTarget.coerceIn(0, items.lastIndex)
    val newEnd = minOf(oldEnd, newStart + SessionFeature.browsingWindowCap - 1).coerceAtLeast(newStart)
    return copy(
        browsingWindowStartID = items.getOrNull(newStart)?.id ?: previousStartID,
        browsingWindowEndID = items.getOrNull(newEnd)?.id ?: previousEndID,
        visibleLimit = minOf(SessionFeature.browsingWindowCap, maxOf(visibleLimit, newEnd - newStart + 1)),
    )
}

private fun SessionFeature.showEarlierHistory(
    state: SessionFeature.State,
    manual: Boolean,
): Reduced<SessionFeature.State, Action> {
    if (state.isLoadingEarlier || state.session == null) return Reduced(state)
    val hadError = state.earlierHistoryError != null
    if (!manual && hadError) return Reduced(state)
    if (state.earlierHistoryError == null && !state.hasEarlierItems) return Reduced(state)
    var s = if (hadError && manual) state.copy(earlierHistoryError = null) else state
    s = s.revealWindowOlder()
    val loaded = loadEarlierHistory(s, force = manual && hadError)
    // Paging back in is browsing: the window mustn't settle under it.
    return Reduced(loaded.state, Effect.merge(Effect.cancel(CancelID.WindowReset), loaded.effect))
}

private fun SessionFeature.prefetchEarlierHistory(state: SessionFeature.State): Reduced<SessionFeature.State, Action> {
    if (state.isLoadingEarlier || state.session == null || state.earlierHistoryError != null) {
        return Reduced(state)
    }
    if (!state.hasEarlierItems) return Reduced(state)
    val hasRange = state.browsingWindowStartID != null && state.browsingWindowEndID != null
    if (!hasRange) {
        val s = state.revealWindowOlder()
        if (s.windowStart > SessionFeature.windowChunk && s.visibleLimit < s.items.size) {
            return Reduced(s, Effect.cancel(CancelID.WindowReset))
        }
        val loaded = loadEarlierHistory(s, force = false)
        return Reduced(loaded.state, Effect.merge(Effect.cancel(CancelID.WindowReset), loaded.effect))
    }
    val start = state.windowStart
    if (start > 0) {
        val shifted = state.revealWindowOlder()
        if (shifted.windowStart > SessionFeature.windowChunk) {
            return Reduced(shifted, Effect.cancel(CancelID.WindowReset))
        }
        val loaded = loadEarlierHistory(shifted, force = false)
        return Reduced(loaded.state, Effect.merge(Effect.cancel(CancelID.WindowReset), loaded.effect))
    }
    val loaded = loadEarlierHistory(state, force = false)
    return Reduced(loaded.state, Effect.merge(Effect.cancel(CancelID.WindowReset), loaded.effect))
}

private fun SessionFeature.transcriptResponse(
    state: SessionFeature.State,
    action: Action.TranscriptResponse,
): Reduced<SessionFeature.State, Action> {
    val sessionID = action.sessionID
    if (state.session?.id != sessionID) return Reduced(state)
    val items = action.result.getOrNull()
    if (items == null) {
        val error = action.result.exceptionOrNull()?.asClientError() ?: OpenCodeClientError(localized(R.string.session_something_went_wrong))
        var s = state.copy(initialTranscriptRequestIsExternal = false, isLoading = false)
        if (s.cacheableItems.isEmpty() && !s.initialTranscriptIsFresh) s = s.copy(loadError = error.message)
        return Reduced(s, if (s.items.isEmpty()) Effect.send(Action.FirstContentFrameRendered) else Effect.none())
    }
    val completedInitialRequest = state.initialTranscriptRequestIsExternal
    var s = if (completedInitialRequest) state.copy(initialTranscriptIsFresh = true) else state
    s = acceptWindow(items, action.pageCursor, s)
    s = s.updateNewMessagesMark(settles = s.isVisible)
    return Reduced(
        s,
        Effect.merge(
            sessionLinksIn(items),
            Effect.send(Action.AcceptedTranscriptUpdated(sessionID = sessionID, items = s.cacheableItems)),
            // An empty transcript never renders a content frame of its own.
            if (completedInitialRequest && s.items.isEmpty()) Effect.send(Action.FirstContentFrameRendered) else Effect.none(),
        ),
    )
}

/**
 * O(loaded + page) reconciliation. Index IDs once, splice through integer links, then materialize
 * once. Older values never replace newer ones, and unknown rows after the last known anchor remain
 * ignored. Indexing newly inserted nodes also preserves the reverse-scan rule for repeated page
 * IDs. `null` means a disjoint page must keep seeking overlap.
 */
internal fun <Item, ID> SessionFeature.Companion.mergeOlderPage(
    page: List<Item>,
    existing: List<Item>,
    before: ID?,
    reachedLoadedItems: Boolean,
    id: (Item) -> ID,
): List<Item>? {
    if (page.isEmpty()) return existing
    if (existing.isEmpty()) {
        if (!reachedLoadedItems) return null
        return page
    }
    val pageIDs = page.map(id)
    // Only page IDs and the insertion anchor need positions in the existing list, so the common
    // disjoint/overlap-boundary cases build a page-sized index and one linear existing pass.
    val positions = HashMap<ID, Int>(pageIDs.size * 2)
    for ((index, pageID) in pageIDs.withIndex()) positions.putIfAbsent(pageID, index)
    val overlap = HashMap<ID, Int>(minOf(existing.size, pageIDs.size))
    var beforeIndex: Int? = null
    for ((index, item) in existing.withIndex()) {
        val existingID = id(item)
        if (before != null && existingID == before && beforeIndex == null) beforeIndex = index
        if (existingID in positions) overlap.putIfAbsent(existingID, index)
    }
    if (overlap.isEmpty()) {
        if (!reachedLoadedItems) return null
        val insertion = beforeIndex ?: 0
        return existing.subList(0, insertion) + page + existing.subList(insertion, existing.size)
    }
    if (pageIDs.all { it in overlap }) return existing
    val values = ArrayList(existing)
    val previous = ArrayList<Int>(existing.size + page.size).apply { for (index in existing.indices) add(index - 1) }
    val next = ArrayList<Int>(existing.size + page.size).apply { for (index in existing.indices) add(if (index + 1 < existing.size) index + 1 else -1) }
    var first = 0
    var insertion: Int? = before?.let { overlap[it] ?: beforeIndex }
    for (index in page.indices.reversed()) {
        val known = overlap[pageIDs[index]]
        if (known != null) {
            insertion = known
        } else {
            val anchor = insertion ?: continue
            val node = values.size
            val predecessor = previous[anchor]
            values += page[index]
            previous += predecessor
            next += anchor
            if (predecessor < 0) first = node else next[predecessor] = node
            previous[anchor] = node
            overlap[pageIDs[index]] = node
            // The old reverse loop inserted at the same numeric index, so the next unknown row
            // belongs immediately before this inserted row.
            insertion = node
        }
    }
    if (values.size == existing.size) return existing
    val result = ArrayList<Item>(values.size)
    var node = first
    while (node >= 0) {
        result += values[node]
        node = next[node]
    }
    return result
}

private fun SessionFeature.loadEarlierHistory(
    state: SessionFeature.State,
    force: Boolean = false,
): Reduced<SessionFeature.State, Action> {
    val sessionID = state.session?.id
    if (state.isLoadingEarlier || sessionID == null || state.earlierHistory == EarlierHistory.Exhausted ||
        state.earlierHistoryError != null || (!force && !state.hasEarlierItems) ||
        (!force && state.browsingWindowEndID == null && state.visibleLimit < state.items.size)
    ) {
        return Reduced(state)
    }
    val (cursor, reachedLoadedItems) = when (val phase = state.earlierHistory) {
        EarlierHistory.UnknownEdge -> null to false
        is EarlierHistory.SeekingOverlap -> phase.cursor to false
        is EarlierHistory.Paging -> phase.cursor to true
        is EarlierHistory.Loading, EarlierHistory.Exhausted -> return Reduced(state)
    }
    val s = state.copy(
        earlierHistory = EarlierHistory.Loading(cursor = cursor, reachedLoadedItems = reachedLoadedItems),
        earlierHistoryError = null,
    )
    PerfTimeline.olderPageRequested(sessionID)
    val server = s.server
    val generation = s.earlierHistoryGeneration
    val client = openCodeClient
    return Reduced(
        s,
        Effect.run<Action> { send ->
            val result = try {
                Result.success(client.historyPage(server, sessionID, cursor))
            } catch (error: OpenCodeClientError) {
                Result.failure(error)
            }
            if (!currentCoroutineContext().isActive) return@run
            send(Action.EarlierHistoryResponse(sessionID = sessionID, generation = generation, cursor = cursor, result = result))
        }.cancellable(CancelID.EarlierHistory, cancelInFlight = true),
    )
}

/** Drops the in-flight read and its resync cue. A late response no longer matches `refresh` and is rejected as stale. */
internal fun SessionFeature.abandonRefresh(state: SessionFeature.State): Reduced<SessionFeature.State, Action> = Reduced(
    state.copy(refresh = null, resync = null),
    Effect.cancel(listOf(CancelID.Freshness, CancelID.ResyncDelay, CancelID.ResyncMinimum)),
)

/** Bar drafts are keyed by request or "request/field" (`answerTarget`). */
internal fun SessionFeature.Companion.pruneAnswerDrafts(drafts: Map<String, String>, live: Set<String>): Map<String, String> {
    fun isLive(key: String): Boolean = key in live || key.indexOf('/').let { it >= 0 && key.substring(0, it) in live }
    return if (drafts.keys.any { !isLive(it) }) drafts.filterKeys(::isLive) else drafts
}

/** Drops entries whose keys are no longer in [live]. */
internal fun <V> SessionFeature.Companion.prune(values: Map<String, V>, live: Set<String>): Map<String, V> =
    if (values.keys.any { it !in live }) values.filterKeys { it in live } else values

/** A quick read never shows the cue; once shown it holds long enough to read as one breath rather than a flicker. */
internal val SessionFeature.Companion.resyncCueDelay get() = 350.milliseconds
internal val SessionFeature.Companion.resyncCueMinimum get() = 900.milliseconds

internal fun SessionFeature.beginResync(state: SessionFeature.State, refreshID: Int): Reduced<SessionFeature.State, Action> {
    if (state.session == null) return Reduced(state)
    // A read starting while the title breathes keeps it breathing: it now waits on this read, and
    // its minimum still counts from when it showed.
    val resync = state.resync
    if (resync != null && resync.isShown) {
        return Reduced(state.copy(resync = resync.copy(refreshID = refreshID, responseReceived = false)))
    }
    val clock = clock
    return Reduced(
        state.copy(resync = SessionFeature.State.ResyncState(refreshID = refreshID)),
        Effect.run<Action> { send ->
            clock.sleep(SessionFeature.resyncCueDelay)
            send(Action.ResyncDelayElapsed(refreshID = refreshID))
        }.cancellable(CancelID.ResyncDelay, cancelInFlight = true),
    )
}

internal fun SessionFeature.settleResync(state: SessionFeature.State, refreshID: Int): Reduced<SessionFeature.State, Action> {
    val resync = state.resync
    if (resync == null || resync.refreshID != refreshID) return Reduced(state)
    return if (!resync.isShown || resync.minimumElapsed) {
        Reduced(state.copy(resync = null), Effect.cancel(listOf(CancelID.ResyncDelay, CancelID.ResyncMinimum)))
    } else {
        Reduced(state.copy(resync = resync.copy(responseReceived = true)))
    }
}

/** The newest rows Home caches, past the prompts it leaves out. */
internal fun SessionFeature.Companion.cacheTailIDs(state: SessionFeature.State): List<String> {
    val excluded = state.optimisticPromptIDs.size + state.failedSends.size
    val count = SessionFeature.initialFetchLimit + 3 * excluded
    val start = maxOf(0, state.items.size - count)
    val ids = ArrayList<String>()
    for (index in start until state.items.size) ids += state.items[index].id
    return ids
}

/**
 * The window keeps the rows a returning reader glides past; once they've been at the end a moment
 * it lets go of the history paged in above (`RenderedWindowSettled`), so every later update works
 * on a screen or two of rows rather than everything they paged through. The wait runs on the clock
 * the glide runs on: slowed with animation slow motion.
 */
internal fun SessionFeature.scheduleWindowReset(state: SessionFeature.State): Effect<Action> {
    if (!sessionTimers.windowReset || state.visibleLimit <= SessionFeature.baseVisibleLimit) return Effect.none()
    val virtualSeconds = SessionFeature.windowResetDelay.inWholeMilliseconds / 1000.0
    val delay = (AnimationTimeScale.shared.wallSeconds(virtualSeconds) * 1000).roundToLong().milliseconds
    val clock = clock
    return Effect.run<Action> { send ->
        clock.sleep(delay)
        send(Action.RenderedWindowSettled)
    }.cancellable(CancelID.WindowReset, cancelInFlight = true)
}
