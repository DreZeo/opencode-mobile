package ai.opencode.core.sharing

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Settings › Sessions › Transcript Width: the centred transcript column's cap on wide windows. */
@Serializable
enum class TranscriptWidth {
    @SerialName("focused") Focused,
    @SerialName("comfortable") Comfortable,
    @SerialName("wide") Wide,
}
