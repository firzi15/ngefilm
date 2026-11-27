package id.my.firzi.ngefilm

/**
 * Unpacker JS packer (Dean Edwards) versi base-36, dipakai embed vidhide/morencius.
 *
 * Sengaja memakai parser manual (bukan regex DOTALL) karena pola regex
 * `.*?` + `(?:\\.|[^'\\])*` menyebabkan StackOverflow/catastrophic
 * backtracking pada HTML embed yang besar.
 */
object Packer {

    private const val PREFIX = "eval(function(p,a,c,k,e,d){"
    private val TOKEN = Regex("[a-z0-9]+")

    fun unpack(html: String): String {
        val start = html.indexOf(PREFIX)
        if (start < 0) return html

        var i = html.indexOf("}('", start)
        if (i < 0) return html
        i += 3

        // payload (single-quoted, dengan escape)
        val payload = StringBuilder()
        while (i < html.length) {
            val c = html[i]
            if (c == '\\' && i + 1 < html.length) {
                payload.append(c).append(html[i + 1])
                i += 2
                continue
            }
            if (c == '\'') break
            payload.append(c)
            i++
        }
        if (i >= html.length) return html
        i++ // lewati kutip penutup

        // ,base,count,'keys'
        i = skipTo(html, i, ',')
        if (i < 0) return html
        i++
        val base = readInt(html, i) ?: 36
        i = skipTo(html, i, ',')
        if (i < 0) return html
        i++
        i = skipTo(html, i, ',') // count, tidak dipakai
        if (i < 0) return html
        i++
        i = skipTo(html, i, '\'')
        if (i < 0) return html
        i++

        val keys = StringBuilder()
        while (i < html.length) {
            val c = html[i]
            if (c == '\\' && i + 1 < html.length) {
                keys.append(html[i + 1])
                i += 2
                continue
            }
            if (c == '\'') break
            keys.append(c)
            i++
        }

        val table = keys.toString().split("|")
        return TOKEN.replace(payload.toString()) { match ->
            val word = match.value
            val v = word.toIntOrNull(base)
            if (v == null) word else table.getOrNull(v)?.takeIf { it.isNotEmpty() } ?: word
        }
    }

    private fun skipTo(s: String, from: Int, ch: Char): Int {
        for (k in from until s.length) if (s[k] == ch) return k
        return -1
    }

    private fun readInt(s: String, from: Int): Int? {
        var k = from
        val sb = StringBuilder()
        while (k < s.length && s[k].isDigit()) {
            sb.append(s[k])
            k++
        }
        return sb.toString().toIntOrNull()
    }
}
