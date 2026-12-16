package ai.opencode.server.live

import ai.opencode.server.OpenCodeClientError
import ai.opencode.server.OpenCodeServer
import ai.opencode.server.internal.arr
import ai.opencode.server.internal.int
import ai.opencode.server.internal.lenient
import ai.opencode.server.internal.obj
import ai.opencode.server.internal.req
import ai.opencode.server.internal.str
import ai.opencode.server.model.OpenCodeTurnDiffFile
import ai.opencode.server.model.OpenCodeTurnDiffStatus

/**
 * A session turn's changed files from `from` onward (`GET /api/session/{id}/diff?from=…`). The
 * server resolves the location from the session, so no location query is sent.
 */
internal suspend fun requestSessionDiff(
    server: OpenCodeServer,
    sessionID: String,
    from: String,
): List<OpenCodeTurnDiffFile> {
    val response = try {
        perform(
            "/api/session/$sessionID/diff",
            query = listOf("from" to from),
            server = server,
        )
    } catch (error: OpenCodeClientError) {
        if (error.isBareRouteMiss) {
            throw OpenCodeClientError.sessionDiffUnsupported.copy(statusCode = error.statusCode)
        }
        throw error
    }
    return decodeTurnDiffs(response.data)
}

/** Lenient `{ data: FileDiff.Info[] }` decoding: missing or malformed fields take safe defaults. */
internal fun decodeTurnDiffs(data: ByteArray): List<OpenCodeTurnDiffFile> = decoded(data) { root ->
    root.obj().req("data") { it.arr() }.map { item ->
        val obj = item.obj()
        OpenCodeTurnDiffFile(
            file = obj.lenient("file") { it.str() } ?: "",
            patch = obj.lenient("patch") { it.str() } ?: "",
            additions = obj.lenient("additions") { it.int() } ?: 0,
            deletions = obj.lenient("deletions") { it.int() } ?: 0,
            status = when (obj.lenient("status") { it.str() }?.lowercase()) {
                "added" -> OpenCodeTurnDiffStatus.Added
                "deleted" -> OpenCodeTurnDiffStatus.Deleted
                "modified" -> OpenCodeTurnDiffStatus.Modified
                else -> OpenCodeTurnDiffStatus.Other
            },
        )
    }
}
