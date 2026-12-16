package ai.opencode.server.model

/** One changed file in a session turn's diff (`FileDiff.Info`). */
data class OpenCodeTurnDiffFile(
    val file: String,
    val patch: String,
    val additions: Int,
    val deletions: Int,
    val status: OpenCodeTurnDiffStatus,
)

/** A changed file's status; unknown server values degrade to [Other]. */
enum class OpenCodeTurnDiffStatus {
    Added,
    Deleted,
    Modified,
    Other,
}
