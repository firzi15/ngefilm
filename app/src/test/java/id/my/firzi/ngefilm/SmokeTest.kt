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

        val servers = NgefilmClient.servers(movie!!.url)
        assertTrue("server kosong", servers.isNotEmpty())

        var anyOnline = false
        for (srv in servers) {
            val probe = NgefilmClient.probe(srv)
            println("PROBE ${srv.name}: online=${probe.online} type=${probe.type} " +
                "options=${probe.options.size} error=${probe.error}")
            if (probe.online) {
                anyOnline = true
                assertTrue("opsi kosong padahal online", probe.options.isNotEmpty())
                assertTrue("url kosong", probe.options.first().url.startsWith("http"))
            }
        }
        assertTrue("semua server offline saat smoke test", anyOnline)
    }
}
