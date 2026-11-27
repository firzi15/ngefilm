package id.my.firzi.ngefilm

data class Movie(
    val title: String,
    val url: String,
    val quality: String = "",
    val poster: String? = null,
)

data class ServerInfo(
    val name: String,
    val url: String,
)

data class StreamOption(
    val label: String,
    val url: String,
    val size: Long = 0L,
    val partial: Boolean = false,
)

data class ProbeResult(
    val server: ServerInfo,
    val online: Boolean = false,
    val embed: String? = null,
    val type: String? = null,
    val options: List<StreamOption> = emptyList(),
    val error: String? = null,
)
