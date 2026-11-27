package id.my.firzi.ngefilm

/**
 * Unpacker JS packer (Dean Edwards) versi base-36, dipakai embed vidhide/morencius.
 */
object Packer {

    private val PACKER = Regex(
        """eval\(function\(p,a,c,k,e,d\)\{.*?\}\('((?:\\.|[^'\\])*)',(\d+),(\d+),'(.*?)'\.split\('\|'\)\)""",
        RegexOption.DOT_MATCHES_ALL
    )

    private val TOKEN = Regex("[a-z0-9]+")

    fun unpack(html: String): String {
        val m = PACKER.find(html) ?: return html
        val payload = m.groupValues[1]
        val base = m.groupValues[2].toIntOrNull() ?: 36
        val keys = m.groupValues[4].split("|")

        return TOKEN.replace(payload) { match ->
            val word = match.value
            val v = word.toIntOrNull(base)
            if (v == null) word else keys.getOrNull(v)?.takeIf { it.isNotEmpty() } ?: word
        }
    }
}
