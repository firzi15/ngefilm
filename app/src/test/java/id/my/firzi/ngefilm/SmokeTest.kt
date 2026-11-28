package id.my.firzi.ngefilm

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Smoke test: memanggil situs asli untuk memastikan scraper, unpacker,
 * dan dekripsi masih bekerja. Dijalankan di CI (butuh internet).
 */
class SmokeTest {

    @Test
    fun base64DecoderWorks() {
        val text = "hello world"
        val encoded = java.util.Base64.getEncoder().encodeToString(text.toByteArray())
        assertEquals(text, String(Abyss.decodeBase64(encoded)))
    }

    @Test
    fun packerUnpacksRealEmbed() = runBlocking {
        val movie = NgefilmClient.recommendations().firstOrNull()
        assertTrue("rekomendasi kosong", movie != null)
        println("FILM ${movie!!.title} -> ${movie.url}")

        val servers = NgefilmClient.servers(movie.url)
        assertTrue("server kosong", servers.isNotEmpty())
        println("SERVERS ${servers.map { it.name }}")

        var anyOnline = false
        for (srv in servers) {
            val probe = NgefilmClient.probe(srv)
            println(
                "PROBE ${srv.name}: online=${probe.online} type=${probe.type} " +
                    "options=${probe.options.size} embed=${probe.embed} error=${probe.error}"
            )
            probe.embed?.let { em ->
                runCatching { NgefilmClient.get(em, referer = NgefilmClient.BASE) }
                    .onSuccess { html ->
                        println(
                            "  EMBED len=${html.length} abyss=${html.contains("const datas")} " +
                                "packer=${html.contains("eval(function")} " +
                                "m3u8=${html.contains(".m3u8")} txt=${html.contains(".txt")}"
                        )
                    }
                    .onFailure { println("  EMBED gagal: ${it.message}") }
            }
            if (probe.online) {
                anyOnline = true
                assertTrue("opsi kosong padahal online", probe.options.isNotEmpty())
                assertTrue("url kosong", probe.options.first().url.startsWith("http"))
            }
        }
        assertTrue("semua server offline saat smoke test", anyOnline)
    }
}
